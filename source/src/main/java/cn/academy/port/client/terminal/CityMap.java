package cn.academy.port.client.terminal;

import cn.academy.port.client.ClassicTerminalDrawing;
import cn.academy.port.client.HighPowerRecoveryHud;
import cn.academy.port.client.TerminalSkin;
import com.mojang.math.Axis;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.lwjgl.glfw.GLFW;

/**
 * Academy City Terminal Map App:
 * 1:1 elevation-shaded chunk cache, 4 zoom tiers (0.5x/1x/2x/4x), pan & waypoint creation,
 * layered entity radar, north-up / player-heading toggle, and persisted world cache.
 */
public final class CityMap {
    private static final int HUD_RES = 88;
    private static final int SCREEN_MAP_W = 238, SCREEN_MAP_H = 198;
    private static final float[] ZOOM_BPP = {0.5f, 1.0f, 2.0f, 4.0f};
    private static final String[] ZOOM_LABELS = {"0.5x", "1x", "2x", "4x"};

    static final KeyMapping KEY_OPEN_MAP = new KeyMapping("key.academy.city_map.open", GLFW.GLFW_KEY_M, "key.categories.academy");
    static final KeyMapping KEY_ADD_WAYPOINT = new KeyMapping("key.academy.city_map.waypoint", GLFW.GLFW_KEY_PERIOD, "key.categories.academy");
    static final KeyMapping KEY_ZOOM_CYCLE = new KeyMapping("key.academy.city_map.zoom", GLFW.GLFW_KEY_RIGHT_BRACKET, "key.categories.academy");

    private static final CityMapStore STORE = new CityMapStore();
    private static final CityMapWaypoints WAYPOINTS = new CityMapWaypoints();
    private record StoryWaypoint(String name, String dimension, int x, int y, int z) {}
    private static volatile StoryWaypoint storyWaypoint;
    private static volatile List<StoryWaypoint> storyBranches = List.of();

    public static void receiveStoryWaypoint(net.minecraft.nbt.CompoundTag tag) {
        if (tag == null || !tag.getBoolean("active")) {
            storyWaypoint = null;
            storyBranches = List.of();
            return;
        }
        String dim = tag.getString("dimension");
        storyWaypoint = new StoryWaypoint(
                tag.getString("name"), dim,
                tag.getInt("x"), tag.getInt("y"), tag.getInt("z"));
        if (tag.contains("branches", net.minecraft.nbt.Tag.TAG_LIST)) {
            var raw = tag.getList("branches", net.minecraft.nbt.Tag.TAG_COMPOUND);
            var list = new java.util.ArrayList<StoryWaypoint>(raw.size());
            for (int i = 0; i < raw.size(); i++) {
                var e = raw.getCompound(i);
                list.add(new StoryWaypoint(e.getString("name"), dim, e.getInt("x"), e.getInt("y"), e.getInt("z")));
            }
            storyBranches = List.copyOf(list);
        } else {
            storyBranches = List.of();
        }
    }

    private static DynamicTexture hudTexture;
    private static ResourceLocation hudTexId;
    private static boolean enabled;
    private static boolean showRadar = true;
    private static boolean showWaypoints = true;
    private static boolean rotateWithPlayer;
    private static int zoomIndex = 1; // default 1.0 bpp (88x88 blocks in HUD)
    private static int colorCycle;

    private CityMap() {}

    static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(KEY_OPEN_MAP);
        event.register(KEY_ADD_WAYPOINT);
        event.register(KEY_ZOOM_CYCLE);
    }

    static void open() {
        enabled = true;
        Minecraft.getInstance().setScreen(new MapScreen());
    }

    static void clear() {
        enabled = false;
        STORE.clear();
        WAYPOINTS.clear();
        storyWaypoint = null;
        storyBranches = List.of();
        if (hudTexId != null) {
            Minecraft.getInstance().getTextureManager().release(hudTexId);
        }
        hudTexture = null;
        hudTexId = null;
    }

    static void handleHotkeys(Minecraft mc, boolean appInstalled, Runnable closeTerminal) {
        while (KEY_OPEN_MAP.consumeClick()) {
            if (!appInstalled || mc.player == null || mc.level == null) continue;
            if (mc.screen instanceof MapScreen) {
                mc.setScreen(null);
            } else if (mc.screen == null) {
                if (closeTerminal != null) closeTerminal.run();
                open();
            }
        }
        while (KEY_ADD_WAYPOINT.consumeClick()) {
            if (!appInstalled || mc.player == null || mc.level == null || mc.screen != null) continue;
            int rgb = CityMapWaypoints.PALETTE[colorCycle++ % CityMapWaypoints.PALETTE.length];
            String dim = mc.level.dimension().location().toString();
            var wp = WAYPOINTS.add("", dim, mc.player.getBlockX(), mc.player.getBlockY(), mc.player.getBlockZ(), rgb);
            mc.player.displayClientMessage(Component.translatable("academy.city_map.wp_added", wp.name(), wp.x(), wp.z()), true);
        }
        while (KEY_ZOOM_CYCLE.consumeClick()) {
            if (!appInstalled || mc.player == null) continue;
            zoomIndex = (zoomIndex + 1) % ZOOM_BPP.length;
        }
    }

    static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null || mc.isPaused()) return;
        STORE.syncWorld(mc, mc.level);
        WAYPOINTS.syncWorld(mc, mc.level);
        WAYPOINTS.tickDeathCheck(mc);
        if (enabled || mc.screen instanceof MapScreen) {
            STORE.tick(mc.level, mc.player.getBlockX(), mc.player.getBlockZ(), mc.level.getGameTime());
        }
    }

    private static float blocksPerPixel() {
        return ZOOM_BPP[Mth.clamp(zoomIndex, 0, ZOOM_BPP.length - 1)];
    }

    private static void basis(boolean rotate, float yawDeg, double[] rightOut, double[] fwdOut) {
        if (!rotate) {
            rightOut[0] = 1; rightOut[1] = 0;
            fwdOut[0] = 0; fwdOut[1] = -1;
            return;
        }
        double rad = Math.toRadians(yawDeg);
        double fx = -Math.sin(rad), fz = Math.cos(rad);
        fwdOut[0] = fx; fwdOut[1] = fz;
        rightOut[0] = -fz; rightOut[1] = fx;
    }

    private static final int[][] DISTRICT_GRID = {
            {0, 22, 2, 18, 23},
            {21, 19, 3, 4, 17},
            {20, 1, 7, 6, 16},
            {8, 5, 15, 9, 10},
            {11, 12, 13, 14, 0}
    };
    private static final String[] DISTRICT_LABELS = {
            "", "D1", "D2", "D3", "D4", "D5", "D6", "D7", "D8", "D9", "D10", "D11", "D12",
            "D13", "D14", "D15", "D16", "D17", "D18", "D19", "D20", "D21", "D22", "D23"
    };

    private static int unexploredDistrictColor(int wx, int wz) {
        if (wx < -2000 || wx >= 2000 || wz < -2000 || wz >= 2000) return 0xff0a131c;
        int col = Math.floorDiv(wx + 2000, 800);
        int row = Math.floorDiv(wz + 2000, 800);
        int d = DISTRICT_GRID[row][col];
        if (d == 0) return 0xff0b1724; // coastal bay
        int lx = Math.floorMod(wx + 2000, 800);
        int lz = Math.floorMod(wz + 2000, 800);
        // Thin cyan-silver district border lines & faint arterial grid
        if (lx < 12 || lx >= 788 || lz < 12 || lz >= 788) return 0xff223d4f;
        if (Math.floorMod(lx, 128) < 2 || Math.floorMod(lz, 128) < 2) return 0xff152532;
        if (d == 7) return 0xff162c3a;  // highlight D7 Campus heart
        if (d == 15 || d == 3 || d == 17 || d == 20 || d == 21 || d == 23) return 0xff132330;
        return 0xff0f1c26;
    }

    private static void fillMapTexture(DynamicTexture tex, int texW, int texH,
                                       double centerX, double centerZ, float bpp,
                                       boolean rotate, float yawDeg) {
        var pixels = tex.getPixels();
        if (pixels == null) return;
        double[] r = new double[2], f = new double[2];
        basis(rotate, yawDeg, r, f);
        double halfW = texW * 0.5, halfH = texH * 0.5;
        boolean inCity = Minecraft.getInstance().level != null
                && "academy:story_city_map".equals(Minecraft.getInstance().level.dimension().location().toString());
        for (int py = 0; py < texH; py++) {
            double upSteps = (halfH - py - 0.5) * bpp;
            for (int px = 0; px < texW; px++) {
                double rightSteps = (px + 0.5 - halfW) * bpp;
                int wx = Mth.floor(centerX + r[0] * rightSteps + f[0] * upSteps);
                int wz = Mth.floor(centerZ + r[1] * rightSteps + f[1] * upSteps);
                int argb = STORE.getPixel(wx, wz);
                if (inCity && argb == CityMapStore.UNKNOWN_COLOR) {
                    argb = unexploredDistrictColor(wx, wz);
                } else if (bpp <= 1.0f && (Math.floorMod(wx, 64) == 0 || Math.floorMod(wz, 64) == 0)) {
                    argb = blendGrid(argb);
                }
                int abgr = 0xff000000 | ((argb & 255) << 16) | (argb & 0xff00) | ((argb >> 16) & 255);
                pixels.setPixelRGBA(px, py, abgr);
            }
        }
        tex.upload();
    }

    private static int blendGrid(int argb) {
        int r = Math.min(255, ((argb >> 16) & 255) + 12);
        int g = Math.min(255, ((argb >> 8) & 255) + 14);
        int b = Math.min(255, (argb & 255) + 16);
        return 0xff000000 | (r << 16) | (g << 8) | b;
    }

    private static void drawMarkers(GuiGraphics g, Minecraft mc, int mapX, int mapY, int mapW, int mapH,
                                    double centerX, double centerZ, float bpp, boolean rotate, float alpha) {
        if (mc.level == null || mc.player == null || alpha <= 0.02f) return;
        double[] r = new double[2], f = new double[2];
        basis(rotate, mc.player.getYRot(), r, f);
        double halfW = mapW * 0.5, halfH = mapH * 0.5;
        int aByte = Math.round(255 * alpha) << 24;

        // 0. Faint 23-district reference tags in academy:story_city_map (large map only so HUD stays clean)
        if (mapW > 120 && "academy:story_city_map".equals(mc.level.dimension().location().toString())) {
            int labelCol = ((Math.round(148 * alpha)) << 24) | 0x7AB9D4;
            var font = mc.font;
            boolean drewAnyCenter = false;
            for (int row = 0; row < 5; row++) {
                for (int col = 0; col < 5; col++) {
                    int d = DISTRICT_GRID[row][col];
                    if (d == 0) continue;
                    double cx = -2000 + col * 800 + 400;
                    double cz = -2000 + row * 800 + 400;
                    double dx = cx - centerX, dz = cz - centerZ;
                    double sx = halfW + (dx * r[0] + dz * r[1]) / bpp;
                    double sy = halfH - (dx * f[0] + dz * f[1]) / bpp;
                    if (sx < 10 || sx > mapW - 10 || sy < 8 || sy > mapH - 8) continue;
                    drewAnyCenter = true;
                    String tag = DISTRICT_LABELS[d];
                    int tw = font.width(tag);
                    g.pose().pushPose();
                    g.pose().translate(mapX + sx, mapY + sy, 0.5);
                    g.pose().scale(0.75f, 0.75f, 1.0f);
                    g.drawString(font, tag, -tw / 2, -4, labelCol, false);
                    g.pose().popPose();
                }
            }
            // At 1x/2x zoom, 800x800 district centers fall outside the viewport: show current-district badge in top-left corner.
            if (centerX >= -2000 && centerX < 2000 && centerZ >= -2000 && centerZ < 2000) {
                int col = Math.floorDiv(Mth.floor(centerX) + 2000, 800);
                int row = Math.floorDiv(Mth.floor(centerZ) + 2000, 800);
                int curD = DISTRICT_GRID[row][col];
                if (curD != 0 && (!drewAnyCenter || bpp <= 2.0f)) {
                    String badge = DISTRICT_LABELS[curD];
                    int bw = font.width(badge) + 8;
                    int bgCol = (Math.round(165 * alpha) << 24) | 0x0B1620;
                    int fgCol = (Math.round(235 * alpha) << 24) | 0x9AD8EE;
                    g.fill(mapX + 4, mapY + 4, mapX + 4 + bw, mapY + 15, bgCol);
                    g.fill(mapX + 4, mapY + 4, mapX + 4 + bw, mapY + 5, (Math.round(180 * alpha) << 24) | 0x3A748E);
                    g.drawString(font, badge, mapX + 8, mapY + 6, fgCol, false);
                }
            }
        }

        // 1. Entity radar dots
        if (showRadar) {
            for (Entity e : mc.level.entitiesForRendering()) {
                if (e == mc.player || !e.isAlive()) continue;
                int col = entityColor(e);
                if (col == 0) continue;
                double dx = e.getX() - centerX, dz = e.getZ() - centerZ;
                double sx = halfW + (dx * r[0] + dz * r[1]) / bpp;
                double sy = halfH - (dx * f[0] + dz * f[1]) / bpp;
                if (sx < 2 || sx > mapW - 3 || sy < 2 || sy > mapH - 3) continue;
                int ix = mapX + (int) Math.round(sx);
                int iy = mapY + (int) Math.round(sy);
                boolean important = (e instanceof Player) || BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace().equals("acabiohum");
                if (important) {
                    drawDiamond(g, ix, iy, 2, aByte | col, aByte | 0x181c22);
                } else {
                    g.fill(ix - 1, iy - 1, ix + 2, iy + 2, aByte | 0x101418);
                    g.fill(ix, iy, ix + 1, iy + 1, aByte | col);
                }
            }
        }

        // 2. Waypoints (clamped to border in HUD/screen so out-of-range beacons still guide direction)
        if (showWaypoints) {
            String dim = mc.level.dimension().location().toString();
            for (var wp : WAYPOINTS.listForDimension(dim)) {
                if (!wp.visible()) continue;
                double dx = (wp.x() + 0.5) - centerX, dz = (wp.z() + 0.5) - centerZ;
                double sx = halfW + (dx * r[0] + dz * r[1]) / bpp;
                double sy = halfH - (dx * f[0] + dz * f[1]) / bpp;
                boolean clamped = sx < 3 || sx > mapW - 4 || sy < 3 || sy > mapH - 4;
                int ix = mapX + (int) Mth.clamp(Math.round(sx), 3, mapW - 4);
                int iy = mapY + (int) Mth.clamp(Math.round(sy), 3, mapH - 4);
                drawDiamond(g, ix, iy, clamped ? 2 : 3, aByte | wp.rgb(), aByte | 0xffffff);
            }
            for (var bw : storyBranches) {
                if (!dim.equals(bw.dimension())) continue;
                double dx = (bw.x() + 0.5) - centerX, dz = (bw.z() + 0.5) - centerZ;
                double sx = halfW + (dx * r[0] + dz * r[1]) / bpp;
                double sy = halfH - (dx * f[0] + dz * f[1]) / bpp;
                boolean clamped = sx < 4 || sx > mapW - 5 || sy < 4 || sy > mapH - 5;
                int ix = mapX + (int) Mth.clamp(Math.round(sx), 4, mapW - 5);
                int iy = mapY + (int) Mth.clamp(Math.round(sy), 4, mapH - 5);
                drawDiamond(g, ix, iy, clamped ? 2 : 3, aByte | 0x4de2ff, aByte | 0xffffff);
            }
            StoryWaypoint sw = storyWaypoint;
            if (sw != null && dim.equals(sw.dimension())) {
                double dx = (sw.x() + 0.5) - centerX, dz = (sw.z() + 0.5) - centerZ;
                double sx = halfW + (dx * r[0] + dz * r[1]) / bpp;
                double sy = halfH - (dx * f[0] + dz * f[1]) / bpp;
                boolean clamped = sx < 4 || sx > mapW - 5 || sy < 4 || sy > mapH - 5;
                int ix = mapX + (int) Mth.clamp(Math.round(sx), 4, mapW - 5);
                int iy = mapY + (int) Mth.clamp(Math.round(sy), 4, mapH - 5);
                boolean pulse = ((System.currentTimeMillis() / 350L) & 1L) == 0L;
                drawDiamond(g, ix, iy, clamped ? 3 : 4, aByte | (pulse ? 0x4de2ff : 0xf5c841), aByte | 0xffffff);
            }
        }

        // 3. Player directional arrow
        double pdx = mc.player.getX() - centerX, pdz = mc.player.getZ() - centerZ;
        float psx = (float) (halfW + (pdx * r[0] + pdz * r[1]) / bpp);
        float psy = (float) (halfH - (pdx * f[0] + pdz * f[1]) / bpp);
        int arrowSize = mapW > 120 ? 11 : 8;
        if (psx >= 2 && psx <= mapW - 2 && psy >= 2 && psy <= mapH - 2) {
            g.pose().pushPose();
            g.pose().translate(mapX + psx, mapY + psy, 1);
            float arrowAngle = rotate ? 0f : (mc.player.getYRot() + 180f);
            g.pose().mulPose(Axis.ZP.rotationDegrees(arrowAngle));
            TerminalSkin.draw(g, TerminalSkin.ARROW, -arrowSize / 2, -arrowSize / 2, arrowSize, arrowSize, aByte | 0xffffff);
            g.pose().popPose();
        }
    }

    private static int entityColor(Entity e) {
        if (e instanceof Player) return 0x4de2ff;
        var key = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
        if (key.getNamespace().equals("acabiohum")) return 0xc28cff;
        if (key.getNamespace().equals("academy")) return 0xf5c84c;
        if (e instanceof Enemy) return 0xff5252;
        if (e instanceof Mob) return 0x6ee07a;
        return 0;
    }

    private static void drawDiamond(GuiGraphics g, int cx, int cy, int r, int fillCol, int rimCol) {
        g.fill(cx - r, cy - 1, cx + r + 1, cy + 2, rimCol);
        g.fill(cx - 1, cy - r, cx + 2, cy + r + 1, rimCol);
        g.fill(cx - Math.max(1, r - 1), cy - Math.max(1, r - 1), cx + Math.max(1, r - 1) + 1, cy + Math.max(1, r - 1) + 1, fillCol);
    }

    private static String biomeName(Level level, net.minecraft.core.BlockPos pos) {
        var opt = level.getBiome(pos).unwrapKey();
        if (opt.isEmpty()) return "?";
        var id = opt.get().location();
        return Component.translatable("biome." + id.getNamespace() + "." + id.getPath()).getString();
    }

    private static String clockText(Level level) {
        long t = ((level.getDayTime() % 24000L) + 6000L) % 24000L;
        long h = t / 1000L;
        long m = ((t % 1000L) * 60L) / 1000L;
        return String.format("%02d:%02d", h, m);
    }

    static void renderHud(GuiGraphics g, Minecraft mc) {
        if (!enabled || mc.player == null || mc.level == null || mc.options.hideGui
                || mc.screen != null || mc.getDebugOverlay().showDebugScreen()) return;
        // Avoid overlapping CockpitHud (acamech) and StoryBannerOverlay on compact 720p guiScale=3 viewports.
        if (mc.player.getVehicle() != null
                && "acamech".equals(BuiltInRegistries.ENTITY_TYPE.getKey(mc.player.getVehicle().getType()).getNamespace())) return;
        if (g.guiWidth() <= 520 && cn.academy.port.client.StoryBannerOverlay.isActive()) return;
        int w = 98, h = 128, x = 6, y = 55;
        if (g.guiWidth() < w + 12 || g.guiHeight() < y + h + 16) return;
        var box = HighPowerRecoveryHud.relayReservedBox(g.guiWidth(), g.guiHeight());
        if (box != null && x < box.x() + box.width() && x + w > box.x() && y < box.y() + box.height() && y + h > box.y()) return;

        if (hudTexture == null) {
            hudTexture = new DynamicTexture(HUD_RES, HUD_RES, false);
            hudTexId = mc.getTextureManager().register("academy_city_map_hud", hudTexture);
        }
        float bpp = blocksPerPixel();
        fillMapTexture(hudTexture, HUD_RES, HUD_RES, mc.player.getX(), mc.player.getZ(), bpp, rotateWithPlayer, mc.player.getYRot());

        TerminalSkin.draw(g, TerminalSkin.FRAME, x, y, w, h, -1);
        g.drawString(mc.font, rotateWithPlayer ? "R" : "N", x + 5, y + 3, 0xffebece8, false);
        String zoomStr = ZOOM_LABELS[zoomIndex];
        g.drawString(mc.font, zoomStr, x + w - 5 - mc.font.width(zoomStr), y + 3, 0xff9ad6e8, false);

        int mapX = x + 5, mapY = y + 13;
        g.blit(hudTexId, mapX, mapY, HUD_RES, HUD_RES, 0, 0, HUD_RES, HUD_RES, HUD_RES, HUD_RES);
        drawMarkers(g, mc, mapX, mapY, HUD_RES, HUD_RES, mc.player.getX(), mc.player.getZ(), bpp, rotateWithPlayer, 1.0f);

        // Rotate-mode floating North badge on map border
        if (rotateWithPlayer) {
            double[] r = new double[2], f = new double[2];
            basis(true, mc.player.getYRot(), r, f);
            double nx = -r[1], ny = f[1];
            int badgeX = mapX + HUD_RES / 2 + (int) Math.round(nx * (HUD_RES * 0.44)) - 2;
            int badgeY = mapY + HUD_RES / 2 + (int) Math.round(ny * (HUD_RES * 0.44)) - 4;
            g.drawString(mc.font, "N", badgeX, badgeY, 0xffffd166, true);
        }

        String posStr = mc.player.getBlockX() + " " + mc.player.getBlockY() + " " + mc.player.getBlockZ();
        String timeStr = clockText(mc.level);
        g.drawString(mc.font, posStr, x + 5, y + 104, 0xffe8ecea, false);
        String bName = biomeName(mc.level, mc.player.blockPosition());
        if (mc.font.width(bName) > 54) bName = mc.font.plainSubstrByWidth(bName, 50) + "..";
        g.drawString(mc.font, bName, x + 5, y + 115, 0xffb3c0c2, false);
        g.drawString(mc.font, timeStr, x + w - 5 - mc.font.width(timeStr), y + 115, 0xff9ec7d6, false);
    }

    private static final class MapScreen extends Screen {
        private static final int W = 382, H = 248;
        private static final int MAP_X = 9, MAP_Y = 21;
        private final ClassicTerminalDrawing drawing = TerminalSkin.FONT;
        private final long opened = TerminalClient.gameTime();

        private DynamicTexture screenTex;
        private ResourceLocation screenTexId;
        private double panX, panZ;
        private boolean followingPlayer = true;
        private boolean dragging;
        private double lastDragX, lastDragY;

        private boolean pendingCreate;
        private int pickX, pickY, pickZ;
        private int pendingColorIdx;
        private int wpPage;
        private EditBox wpNameBox;

        MapScreen() {
            super(Component.translatable("ac.app.city_map.name"));
        }

        private float fit() {
            return Math.min(1.5f, Math.min((width - 14f) / W, (height - 14f) / H));
        }

        private int left() { return Math.round((width - W * fit()) / 2); }
        private int top() { return Math.round((height - H * fit()) / 2); }

        @Override
        protected void init() {
            var mc = Minecraft.getInstance();
            if (followingPlayer && mc.player != null) {
                panX = mc.player.getX();
                panZ = mc.player.getZ();
            }
            refreshWidgets();
        }

        private void refreshWidgets() {
            clearWidgets();
            float s = fit();
            int L = left(), T = top();

            // Zoom - / + / Center
            addBtn(L, T, s, 256, 21, 32, 16, Component.literal("-"), b -> {
                if (zoomIndex < ZOOM_BPP.length - 1) zoomIndex++;
            });
            addBtn(L, T, s, 290, 21, 32, 16, Component.literal("+"), b -> {
                if (zoomIndex > 0) zoomIndex--;
            });
            addBtn(L, T, s, 324, 21, 49, 16, Component.translatable("academy.city_map.center"), b -> {
                var player = Minecraft.getInstance().player;
                if (player != null) {
                    panX = player.getX();
                    panZ = player.getZ();
                    followingPlayer = true;
                }
            });

            // Layer toggles (Radar, Waypoints, Rotate, HUD)
            addBtn(L, T, s, 256, 40, 57, 16,
                    Component.translatable("academy.city_map.radar", showRadar ? "ON" : "OFF"),
                    b -> { showRadar = !showRadar; refreshWidgets(); });
            addBtn(L, T, s, 316, 40, 57, 16,
                    Component.translatable("academy.city_map.waypoints", showWaypoints ? "ON" : "OFF"),
                    b -> { showWaypoints = !showWaypoints; refreshWidgets(); });
            addBtn(L, T, s, 256, 58, 57, 16,
                    Component.translatable("academy.city_map.rotate", rotateWithPlayer ? "R" : "N"),
                    b -> { rotateWithPlayer = !rotateWithPlayer; refreshWidgets(); });
            addBtn(L, T, s, 316, 58, 57, 16,
                    Component.translatable(enabled ? "academy.city_map.hud_on" : "academy.city_map.hud_off"),
                    b -> { enabled = !enabled; refreshWidgets(); });

            // Add waypoint at player + Page / Clear HUD hide
            addBtn(L, T, s, 256, 128, 117, 16,
                    Component.translatable("academy.city_map.add_wp"),
                    b -> {
                        var mc = Minecraft.getInstance();
                        if (mc.player != null) {
                            beginCreate(mc.player.getBlockX(), mc.player.getBlockY(), mc.player.getBlockZ());
                        }
                    });

            if (pendingCreate) {
                wpNameBox = new EditBox(font,
                        L + Math.round(256 * s), T + Math.round(147 * s),
                        Math.round(95 * s), Math.round(15 * s),
                        Component.translatable("academy.city_map.wp_name"));
                wpNameBox.setMaxLength(20);
                wpNameBox.setValue("Marker " + pickX + "," + pickZ);
                addRenderableWidget(wpNameBox);
                addBtn(L, T, s, 353, 147, 20, 15, Component.empty(), b -> {
                    pendingColorIdx = (pendingColorIdx + 1) % CityMapWaypoints.PALETTE.length;
                });
                addBtn(L, T, s, 256, 165, 57, 15, Component.translatable("academy.city_map.confirm"), b -> {
                    var mc = Minecraft.getInstance();
                    if (mc.level != null && wpNameBox != null) {
                        WAYPOINTS.add(wpNameBox.getValue(), mc.level.dimension().location().toString(),
                                pickX, pickY, pickZ, CityMapWaypoints.PALETTE[pendingColorIdx]);
                    }
                    pendingCreate = false;
                    refreshWidgets();
                });
                addBtn(L, T, s, 316, 165, 57, 15, Component.translatable("academy.city_map.cancel"), b -> {
                    pendingCreate = false;
                    refreshWidgets();
                });
            } else {
                var mc = Minecraft.getInstance();
                if (mc.level != null) {
                    List<CityMapWaypoints.Waypoint> list = WAYPOINTS.listForDimension(mc.level.dimension().location().toString());
                    int maxPage = Math.max(0, (list.size() - 1) / 4);
                    wpPage = Mth.clamp(wpPage, 0, maxPage);
                    int start = wpPage * 4;
                    for (int i = 0; i < 4 && start + i < list.size(); i++) {
                        var wp = list.get(start + i);
                        int rowY = 148 + i * 16;
                        addBtn(L, T, s, 256, rowY, 96, 14, Component.literal(wp.name()), b -> {
                            panX = wp.x() + 0.5;
                            panZ = wp.z() + 0.5;
                            followingPlayer = false;
                        });
                        addBtn(L, T, s, 354, rowY, 19, 14, Component.literal("×"), b -> {
                            WAYPOINTS.remove(wp.id());
                            refreshWidgets();
                        });
                    }
                    if (maxPage > 0) {
                        addBtn(L, T, s, 256, 213, 38, 14, Component.literal("<"), b -> {
                            wpPage = Math.max(0, wpPage - 1);
                            refreshWidgets();
                        });
                        addBtn(L, T, s, 297, 213, 38, 14, Component.literal(">"), b -> {
                            wpPage = Math.min(maxPage, wpPage + 1);
                            refreshWidgets();
                        });
                    }
                }
            }

            addBtn(L, T, s, 256, 229, 117, 14, Component.translatable("academy.city_map.hide"), b -> {
                enabled = false;
                onClose();
            });
        }

        private void beginCreate(int wx, int wy, int wz) {
            pickX = wx;
            pickY = wy;
            pickZ = wz;
            pendingColorIdx = (colorCycle++) % CityMapWaypoints.PALETTE.length;
            pendingCreate = true;
            refreshWidgets();
        }

        private void addBtn(int L, int T, float s, int x, int y, int w, int h, Component msg, Button.OnPress press) {
            addRenderableWidget(new TerminalButton(
                    L + Math.round(x * s), T + Math.round(y * s),
                    Math.max(10, Math.round(w * s)), Math.max(10, Math.round(h * s)),
                    msg, press, s, opened));
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (super.mouseClicked(mouseX, mouseY, button)) return true;
            float s = fit();
            double lx = (mouseX - left()) / s;
            double ly = (mouseY - top()) / s;
            if (lx >= MAP_X && lx < MAP_X + SCREEN_MAP_W && ly >= MAP_Y && ly < MAP_Y + SCREEN_MAP_H) {
                if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                    dragging = true;
                    lastDragX = mouseX;
                    lastDragY = mouseY;
                    return true;
                }
                if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                    var mc = Minecraft.getInstance();
                    if (mc.player != null) {
                        int[] picked = screenToWorld(lx - MAP_X, ly - MAP_Y, mc.player.getYRot());
                        beginCreate(picked[0], STORE.getHeight(picked[0], picked[1]), picked[1]);
                        return true;
                    }
                }
            }
            return false;
        }

        @Override
        public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
            if (dragging && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                float s = fit();
                double sx = (mouseX - lastDragX) / s;
                double sy = (mouseY - lastDragY) / s;
                lastDragX = mouseX;
                lastDragY = mouseY;
                float bpp = blocksPerPixel();
                double[] r = new double[2], f = new double[2];
                var player = Minecraft.getInstance().player;
                basis(rotateWithPlayer, player != null ? player.getYRot() : 180f, r, f);
                panX -= (r[0] * sx - f[0] * sy) * bpp;
                panZ -= (r[1] * sx - f[1] * sy) * bpp;
                followingPlayer = false;
                return true;
            }
            return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        }

        @Override
        public boolean mouseReleased(double mouseX, double mouseY, int button) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && dragging) {
                dragging = false;
                return true;
            }
            return super.mouseReleased(mouseX, mouseY, button);
        }

        @Override
        public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
            if (scrollY > 0 && zoomIndex > 0) {
                zoomIndex--;
                return true;
            }
            if (scrollY < 0 && zoomIndex < ZOOM_BPP.length - 1) {
                zoomIndex++;
                return true;
            }
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }

        private int[] screenToWorld(double sx, double sy, float yawDeg) {
            float bpp = blocksPerPixel();
            double[] r = new double[2], f = new double[2];
            basis(rotateWithPlayer, yawDeg, r, f);
            double rightSteps = (sx - SCREEN_MAP_W * 0.5) * bpp;
            double upSteps = (SCREEN_MAP_H * 0.5 - sy) * bpp;
            return new int[]{
                    Mth.floor(panX + r[0] * rightSteps + f[0] * upSteps),
                    Mth.floor(panZ + r[1] * rightSteps + f[1] * upSteps)
            };
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float dt) {
            renderBackground(g, mx, my, dt);
            var mc = Minecraft.getInstance();
            if (mc.player == null || mc.level == null) return;
            if (followingPlayer) {
                panX = mc.player.getX();
                panZ = mc.player.getZ();
            }

            long elapsed = TerminalClient.gameTime() - opened;
            float frame = (float) TerminalTimeline.appAlpha(elapsed, 0);
            float mapA = (float) TerminalTimeline.appAlpha(elapsed, 1);
            float info = (float) TerminalTimeline.appAlpha(elapsed, 2);

            if (screenTex == null) {
                screenTex = new DynamicTexture(SCREEN_MAP_W, SCREEN_MAP_H, false);
                screenTexId = mc.getTextureManager().register("academy_city_map_screen", screenTex);
            }
            float bpp = blocksPerPixel();
            fillMapTexture(screenTex, SCREEN_MAP_W, SCREEN_MAP_H, panX, panZ, bpp, rotateWithPlayer, mc.player.getYRot());

            float s = fit();
            g.pose().pushPose();
            g.pose().translate(left(), top(), 0);
            g.pose().scale(s, s, 1);

            TerminalSkin.draw(g, TerminalSkin.FRAME, 0, 0, W, H, (Math.round(255 * frame) << 24) | 0xffffff);
            if (mapA > 0.01f) {
                g.setColor(1, 1, 1, mapA);
                g.blit(screenTexId, MAP_X, MAP_Y, SCREEN_MAP_W, SCREEN_MAP_H, 0, 0, SCREEN_MAP_W, SCREEN_MAP_H, SCREEN_MAP_W, SCREEN_MAP_H);
                g.setColor(1, 1, 1, 1);
                drawMarkers(g, mc, MAP_X, MAP_Y, SCREEN_MAP_W, SCREEN_MAP_H, panX, panZ, bpp, rotateWithPlayer, mapA);
            }

            drawing.begin(g);
            try {
                drawing.text(title.getString() + "  [" + ZOOM_LABELS[zoomIndex] + "]", 9, 5, 10, 0xf0efeb, frame, 0);
                drawing.text(rotateWithPlayer ? "ROT" : "N↑", MAP_X + SCREEN_MAP_W - 2, 7, 8, 0xc8cccb, mapA, 2);

                // Player telemetry block (right sidebar y = 78..124)
                drawing.text("X " + mc.player.getBlockX() + "  Y " + mc.player.getBlockY() + "  Z " + mc.player.getBlockZ(),
                        256, 78, 8.5, 0xf2f2ed, info, 0);
                String facing = Component.translatable("academy.city_map." + mc.player.getDirection().getName() + "_heading").getString();
                drawing.text(facing + " · " + clockText(mc.level) + " · " + biomeName(mc.level, mc.player.blockPosition()),
                        256, 91, 8, 0xb7c6c9, info, 0);

                // Scale bar (32 px = round(32 * bpp) blocks)
                int scaleBlocks = Math.round(32 * bpp);
                drawing.fill(256, 114, 32, 1, 0xd5d7d3, info);
                drawing.fill(256, 111, 1, 3, 0xd5d7d3, info);
                drawing.fill(287, 111, 1, 3, 0xd5d7d3, info);
                drawing.text(scaleBlocks + "m", 294, 108, 8, 0xd5d7d3, info, 0);

                // Hover cursor world coordinates & nearest entity/waypoint info at bottom bar (y=224..240)
                double lx = (mx - left()) / s;
                double ly = (my - top()) / s;
                String statusLine;
                if (lx >= MAP_X && lx < MAP_X + SCREEN_MAP_W && ly >= MAP_Y && ly < MAP_Y + SCREEN_MAP_H) {
                    int[] wpos = screenToWorld(lx - MAP_X, ly - MAP_Y, mc.player.getYRot());
                    int hy = STORE.getHeight(wpos[0], wpos[1]);
                    String nearLabel = findNearestHover(mc, lx - MAP_X, ly - MAP_Y, bpp);
                    statusLine = nearLabel != null
                            ? nearLabel
                            : String.format("X %d  Y %d  Z %d   (%s)", wpos[0], hy, wpos[1],
                            Component.translatable("academy.city_map.rc_hint").getString());
                } else {
                    statusLine = Component.translatable("academy.city_map.surface").getString();
                }
                drawing.text(statusLine, 9, 224, 7.5, 0xd2d8da, info, 0);
            } finally {
                drawing.end();
            }

            g.pose().popPose();
            for (var widget : renderables) {
                widget.render(g, mx, my, dt);
            }
            if (pendingCreate) {
                int col = 0xff000000 | (CityMapWaypoints.PALETTE[pendingColorIdx] & 0x00ffffff);
                int sx = left() + Math.round(355 * s);
                int sy = top() + Math.round(149 * s);
                int sw = Math.max(4, Math.round(16 * s));
                int sh = Math.max(4, Math.round(11 * s));
                g.fill(sx, sy, sx + sw, sy + sh, col);
            }
        }

        private String findNearestHover(Minecraft mc, double sx, double sy, float bpp) {
            double[] r = new double[2], f = new double[2];
            basis(rotateWithPlayer, mc.player.getYRot(), r, f);
            double bestDist = 7.5;
            String bestText = null;
            String dim = mc.level.dimension().location().toString();
            if (showWaypoints) {
                for (var wp : WAYPOINTS.listForDimension(dim)) {
                    if (!wp.visible()) continue;
                    double dx = (wp.x() + 0.5) - panX, dz = (wp.z() + 0.5) - panZ;
                    double wx = SCREEN_MAP_W * 0.5 + (dx * r[0] + dz * r[1]) / bpp;
                    double wy = SCREEN_MAP_H * 0.5 - (dx * f[0] + dz * f[1]) / bpp;
                    double d = Math.hypot(wx - sx, wy - sy);
                    if (d < bestDist) {
                        bestDist = d;
                        int meters = (int) Math.round(Math.hypot(wp.x() - mc.player.getX(), wp.z() - mc.player.getZ()));
                        bestText = wp.name() + " (" + wp.x() + ", " + wp.z() + " · " + meters + "m)";
                    }
                }
                for (var bw : storyBranches) {
                    if (!dim.equals(bw.dimension())) continue;
                    double dx = (bw.x() + 0.5) - panX, dz = (bw.z() + 0.5) - panZ;
                    double wx = SCREEN_MAP_W * 0.5 + (dx * r[0] + dz * r[1]) / bpp;
                    double wy = SCREEN_MAP_H * 0.5 - (dx * f[0] + dz * f[1]) / bpp;
                    double d = Math.hypot(wx - sx, wy - sy);
                    if (d < bestDist + 1.5) {
                        bestDist = d;
                        int meters = (int) Math.round(Math.hypot(bw.x() - mc.player.getX(), bw.z() - mc.player.getZ()));
                        bestText = "[>] " + bw.name() + " (" + bw.x() + ", " + bw.z() + " · " + meters + "m)";
                    }
                }
                StoryWaypoint sw = storyWaypoint;
                if (sw != null && dim.equals(sw.dimension())) {
                    double dx = (sw.x() + 0.5) - panX, dz = (sw.z() + 0.5) - panZ;
                    double wx = SCREEN_MAP_W * 0.5 + (dx * r[0] + dz * r[1]) / bpp;
                    double wy = SCREEN_MAP_H * 0.5 - (dx * f[0] + dz * f[1]) / bpp;
                    double d = Math.hypot(wx - sx, wy - sy);
                    if (d < bestDist + 2.0) {
                        bestDist = d;
                        int meters = (int) Math.round(Math.hypot(sw.x() - mc.player.getX(), sw.z() - mc.player.getZ()));
                        bestText = "[*] " + sw.name() + " (" + sw.x() + ", " + sw.z() + " · " + meters + "m)";
                    }
                }
            }
            if (showRadar) {
                for (Entity e : mc.level.entitiesForRendering()) {
                    if (e == mc.player || !e.isAlive() || entityColor(e) == 0) continue;
                    double dx = e.getX() - panX, dz = e.getZ() - panZ;
                    double ex = SCREEN_MAP_W * 0.5 + (dx * r[0] + dz * r[1]) / bpp;
                    double ey = SCREEN_MAP_H * 0.5 - (dx * f[0] + dz * f[1]) / bpp;
                    double d = Math.hypot(ex - sx, ey - sy);
                    if (d < bestDist) {
                        bestDist = d;
                        int meters = (int) Math.round(mc.player.distanceTo(e));
                        bestText = e.getDisplayName().getString() + " · " + meters + "m";
                    }
                }
            }
            return bestText;
        }

        @Override
        public void removed() {
            if (screenTexId != null) {
                Minecraft.getInstance().getTextureManager().release(screenTexId);
            }
            screenTex = null;
            screenTexId = null;
            super.removed();
        }

        @Override
        public boolean isPauseScreen() { return false; }
    }

    private static final class TerminalButton extends Button {
        private final float scale;
        private final long opened;

        TerminalButton(int x, int y, int w, int h, Component msg, OnPress press, float scale, long opened) {
            super(x, y, w, h, msg, press, message -> message.get());
            this.scale = scale;
            this.opened = opened;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mx, int my, float dt) {
            float a = (float) TerminalTimeline.appAlpha(TerminalClient.gameTime() - opened, 2);
            if (a <= 0) return;
            int color = (Math.round(a * 255) << 24) | 0xffffff;
            TerminalSkin.draw(g, isHoveredOrFocused() ? TerminalSkin.SELECTED : TerminalSkin.FRAME,
                    getX(), getY(), getWidth(), getHeight(), color);
            var d = TerminalSkin.FONT;
            d.begin(g);
            try {
                String txt = getMessage().getString();
                double fontSize = Math.max(6.5, 7.5 * scale);
                d.text(txt, getX() + getWidth() * 0.5, getY() + getHeight() * 0.22, fontSize, 0xf1f1ec, a, 1);
            } finally {
                d.end();
            }
        }
    }
}
