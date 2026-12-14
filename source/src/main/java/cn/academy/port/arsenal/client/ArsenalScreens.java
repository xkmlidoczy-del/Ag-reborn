package cn.academy.port.arsenal.client;

import cn.academy.port.arsenal.ArsenalCatalog;
import cn.academy.port.arsenal.ArsenalPayloads;
import cn.academy.port.arsenal.ArsenalRegistries;
import cn.academy.port.arsenal.ArsenalSpec;
import cn.academy.port.arsenal.ArsenalTrack;
import cn.academy.port.arsenal.block.FacilityKind;
import cn.academy.port.arsenal.crafting.ArsenalRecipeRegistry;
import cn.academy.port.arsenal.menu.ArsenalStationMenu;
import cn.academy.port.arsenal.menu.SpatialStorageMenu;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Bespoke Art-Backed Interactive UIs for Arsenal-999:
 * 1. {@link StationScreen} with 5 bespoke layouts:
 *    - Science CAD Bay (AIM Assembly Matrix / Phase Replicator / Singularity Compressor) — aligned 8-slot dock & clean telemetry
 *    - Magic Open Grimoire x Brass Astrolabe (Rune Scribe Desk / Alchemy Astrolabe / Astral Ritual Altar / Arcana Crucible) — 8 orbital nodes & non-overlapping index
 *    - Apex Science Orbital Constellation Star-Map (Tree Diagram Forge) — paged non-overlapping outer ring, hover-paused orbit & node tooltips
 *    - Apex Magic Kabbalah Tree of Life 10-Sephirot x 22-Path Matrix (Sephiroth Forge) — multi-scroll pagination & full node tooltips
 *    - Phase-999 Retro-Cyber Gacha Arcade — exact 144px CRT bezel fit, lower button bay & MK-III/IV crafting guidance
 * 2. {@link SpatialScreen}:
 *    - Tactical Hard-Shell Briefcase (Spatial Case 4-Page 216 slots)
 *    - Fourth-Dimensional Cosmic Velvet Pouch (Dimension Pocket 54 slots with preserved filigree corners)
 *    - Gate of Babylon Imperial Golden Treasury (54-slot Uruk gold-and-obsidian spatial vault)
 */
public final class ArsenalScreens {
    private static final ResourceLocation UI_SCIENCE_BAY =
            ResourceLocation.fromNamespaceAndPath("academy", "textures/gui/arsenal_ui_science_bay.png");
    private static final ResourceLocation UI_MAGIC_GRIMOIRE =
            ResourceLocation.fromNamespaceAndPath("academy", "textures/gui/arsenal_ui_magic_grimoire.png");
    private static final ResourceLocation UI_APEX_SCIENCE =
            ResourceLocation.fromNamespaceAndPath("academy", "textures/gui/arsenal_ui_apex_science.png");
    private static final ResourceLocation UI_APEX_MAGIC =
            ResourceLocation.fromNamespaceAndPath("academy", "textures/gui/arsenal_ui_apex_magic.png");
    private static final ResourceLocation UI_GACHA_ARCADE =
            ResourceLocation.fromNamespaceAndPath("academy", "textures/gui/arsenal_ui_gacha_arcade.png");
    private static final ResourceLocation UI_SPATIAL_CASE =
            ResourceLocation.fromNamespaceAndPath("academy", "textures/gui/arsenal_ui_spatial_case.png");
    private static final ResourceLocation UI_DIMENSION_POCKET =
            ResourceLocation.fromNamespaceAndPath("academy", "textures/gui/arsenal_ui_dimension_pocket.png");

    private ArsenalScreens() {}

    /** Renders a true interactive 3D GeckoLib/Item model inside a GUI chamber with full yaw/pitch rotation & zoom. */
    private static void renderInteractive3dModel(GuiGraphics g, ItemStack stack,
                                                 float cx, float cy, float baseScale,
                                                 float yawDeg, float pitchDeg) {
        if (stack.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        PoseStack ps = g.pose();
        ps.pushPose();
        ps.translate(cx, cy, 180.0f);
        ps.scale(baseScale, -baseScale, baseScale);
        ps.mulPose(Axis.XP.rotationDegrees(pitchDeg));
        ps.mulPose(Axis.YP.rotationDegrees(yawDeg));
        Lighting.setupForEntityInInventory();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        mc.getItemRenderer().renderStatic(
                stack, ItemDisplayContext.FIXED, LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY, ps, buf, mc.level, 0);
        buf.endBatch();
        Lighting.setupFor3DItems();
        ps.popPose();
    }

    /** Draws a 45-degree chamfered glass panel with 1px inner border & accent ticks. */
    private static void drawChamferPanel(GuiGraphics g, int x, int y, int w, int h, int cut, int fillCol, int borderCol, int accentCol) {
        g.fill(x + cut, y, x + w - cut, y + h, fillCol);
        g.fill(x, y + cut, x + cut, y + h - cut, fillCol);
        g.fill(x + w - cut, y + cut, x + w, y + h - cut, fillCol);
        for (int i = 1; i < cut; i++) {
            g.fill(x + cut - i, y + i, x + w - cut + i, y + i + 1, fillCol);
            g.fill(x + cut - i, y + h - 1 - i, x + w - cut + i, y + h - i, fillCol);
        }
        g.fill(x + cut, y, x + w - cut, y + 1, borderCol);
        g.fill(x + cut, y + h - 1, x + w - cut, y + h, borderCol);
        g.fill(x, y + cut, x + 1, y + h - cut, borderCol);
        g.fill(x + w - 1, y + cut, x + w, y + h - cut, borderCol);
        for (int i = 0; i < cut; i++) {
            g.fill(x + cut - i, y + i, x + cut - i + 1, y + i + 1, borderCol);
            g.fill(x + w - cut + i - 1, y + i, x + w - cut + i, y + i + 1, borderCol);
            g.fill(x + cut - i, y + h - 1 - i, x + cut - i + 1, y + h - i, borderCol);
            g.fill(x + w - cut + i - 1, y + h - 1 - i, x + w - cut + i, y + h - i, borderCol);
        }
        g.fill(x + cut, y + 1, Math.min(x + w - cut, x + cut + 20), y + 2, accentCol);
        g.fill(Math.max(x + cut, x + w - cut - 20), y + h - 2, x + w - cut, y + h - 1, accentCol);
    }

    /** Bresenham 1px raster line. */
    private static void drawLine(GuiGraphics g, int x0, int y0, int x1, int y1, int col) {
        int dx = Math.abs(x1 - x0), sx = x0 < x1 ? 1 : -1;
        int dy = -Math.abs(y1 - y0), sy = y0 < y1 ? 1 : -1;
        int err = dx + dy;
        while (true) {
            g.fill(x0, y0, x0 + 1, y0 + 1, col);
            if (x0 == x1 && y0 == y1) break;
            int e2 = 2 * err;
            if (e2 >= dy) {
                err += dy;
                x0 += sx;
            }
            if (e2 <= dx) {
                err += dx;
                y0 += sy;
            }
        }
    }

    /** Outline circle via angle-sampled Bresenham segments. */
    private static void drawCircle(GuiGraphics g, int cx, int cy, int r, int segments, int col) {
        int px = cx + r, py = cy;
        for (int i = 1; i <= segments; i++) {
            double ang = (2.0 * Math.PI * i) / segments;
            int nx = cx + (int) Math.round(Math.cos(ang) * r);
            int ny = cy + (int) Math.round(Math.sin(ang) * r);
            drawLine(g, px, py, nx, ny, col);
            px = nx;
            py = ny;
        }
    }

    /** Solid filled disc via horizontal scanlines. */
    private static void drawDisc(GuiGraphics g, int cx, int cy, int r, int col) {
        for (int dy = -r; dy <= r; dy++) {
            int dx = (int) Math.sqrt(Math.max(0, r * r - dy * dy));
            g.fill(cx - dx, cy + dy, cx + dx + 1, cy + dy + 1, col);
        }
    }

    /** Two-tone gacha capsule: colored upper dome, white resin lower dome, tiny glint. */
    private static void drawGachaCapsule(GuiGraphics g, int cx, int cy, int r, int topRgb) {
        int topCol = 0xFF000000 | topRgb;
        int botCol = 0xFFECEEF4;
        for (int dy = -r; dy <= r; dy++) {
            int dx = (int) Math.sqrt(Math.max(0, r * r - dy * dy));
            int col = dy < 0 ? topCol : (dy == 0 ? 0xFF282436 : botCol);
            g.fill(cx - dx, cy + dy, cx + dx + 1, cy + dy + 1, col);
        }
        g.fill(cx - r / 2, cy - r + 2, cx - r / 2 + 2, cy - r + 4, 0xEEFFFFFF);
    }

    private static int tierAccentColor(int tierLevel) {
        return switch (tierLevel) {
            case 1 -> 0xFF56D8FF;
            case 2 -> 0xFFC26BFF;
            case 3 -> 0xFFFFD24A;
            case 4 -> 0xFFFF4E78;
            default -> 0xFFA8B8C8;
        };
    }

    private static int tierSepiaColor(int tierLevel) {
        return switch (tierLevel) {
            case 1 -> 0xFF1F5D78;
            case 2 -> 0xFF6B2D8A;
            case 3 -> 0xFF9E6410;
            case 4 -> 0xFF9C1B2A;
            default -> 0xFF5E4C3E;
        };
    }

    private static int countOwned(Player player, Item item) {
        if (player == null) return 0;
        int owned = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack ps = player.getInventory().getItem(i);
            if (ps.is(item)) owned += ps.getCount();
        }
        return owned;
    }

    private static void playClickSound() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
    }

    private static void drawPulseDot(GuiGraphics g, int x, int y, int col, int haloCol) {
        g.fill(x - 2, y - 2, x + 3, y + 3, haloCol);
        g.fill(x - 1, y - 1, x + 2, y + 2, col);
    }

    /** Exact survival multiblock construction guide tooltip for Tier-III and Tier-IV facilities. */
    public static List<Component> multiblockGuideTooltip(FacilityKind kind, boolean formed) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal(formed ? "§a✔ 多方块基座与联动状态：已就绪" : "§c✘ 多方块基座未成型（生存建造指引）"));
        switch (kind) {
            case PHASE_REPLICATOR -> {
                lines.add(Component.literal("§7• 在工作台正下方 (§fY-1§7) 铺设 §b5×5 实心基座平台 §7(至少20格非空气方块，推荐平滑石英+四角海晶灯)"));
                lines.add(Component.literal("§7• 接入学园都市无线 §bIF 虚数学能网络 §7即可驱动四臂激光 3D 打印"));
            }
            case ASTRAL_RITUAL_ALTAR -> {
                lines.add(Component.literal("§7• 在祭坛正下方 (§fY-1§7) 铺设 §65×5 实心圣坛地基 §7(至少20格非空气方块，推荐磨制深板岩+四角金块)"));
                lines.add(Component.literal("§7• 无需 IF 电能，地基完整即可开启四柱圣咏锻造仪式"));
            }
            case TREE_DIAGRAM_FORGE -> {
                lines.add(Component.literal("§7• 在主机正下方 (§fY-1§7) 铺设 §b9×9 实心演算基座 §7(至少65格实心方块)"));
                lines.add(Component.literal("§7• 水平 §b18格§7、垂直 §b±4格§7 范围内须放置一台 §e相位复制机 §7建立双台联动"));
                lines.add(Component.literal("§7• 接入无线 §bIF 虚数学能网络 §7供能"));
            }
            case SEPHIROTH_FORGE -> {
                lines.add(Component.literal("§7• 在神殿正下方 (§fY-1§7) 铺设 §69×9 实心礼拜地基 §7(至少65格实心方块)"));
                lines.add(Component.literal("§7• 水平 §618格§7、垂直 §6±4格§7 范围内须放置一座 §e星象祭坛 §7建立圣树共鸣"));
            }
            default -> lines.add(Component.literal("§7• 单方块独立工位，直接放置即可使用"));
        }
        return lines;
    }

    public static final class StationScreen extends AbstractContainerScreen<ArsenalStationMenu> {
        private enum UiMode { SCIENCE_BAY, MAGIC_GRIMOIRE, APEX_SCIENCE, APEX_MAGIC, GACHA_ARCADE }

        private List<ArsenalRecipeRegistry.StationRecipe> recipes = List.of();
        private int selectedIndex = 0;
        private int scrollOffset = 0;

        // Apex Science & Apex Magic pagination + smooth hover-freeze orbital timer
        private int apexOuterPage = 0;
        private int apexMagPage = 0;
        private double orbitAnimSeconds = 0.0;
        private long lastOrbitTickMs = 0L;

        // Interactive 360° 3D Turntable Inspector state
        private float previewYaw = -32.0f;
        private float previewPitch = 14.0f;
        private float previewZoom = 1.0f;
        private boolean dragging3d = false;
        private boolean autoSpin = true;

        // Gacha Arcade interactive state
        private int gachaTab = 0; // 0: Blue(MK-0), 1: Purple(MK-I), 2: Gold(MK-II)
        private int gachaScroll = 0;
        private long gachaLeverAnimMs = 0L;
        private final List<List<ArsenalSpec>> gachaPools = new ArrayList<>(3);
        private int totalGachaPoolCount = 0;

        // Science CAD Bay measured coords (384x256) — 8 dock bays aligned to x=64..320 inner tray!
        private static final int SCI_CHAMBER_X = 192, SCI_CHAMBER_Y = 114, SCI_CHAMBER_R = 47;
        private static final int[][] SCI_PODS = {{84, 72}, {84, 155}, {300, 72}, {300, 155}};
        private static final int SCI_EXTRA_X = 330, SCI_EXTRA_Y = 133, SCI_EXTRA_STEP = 15;
        private static final int SCI_DOCK_VISIBLE = 8;
        private static final int SCI_DOCK_X = 77, SCI_DOCK_Y = 204, SCI_DOCK_STEP = 29, SCI_DOCK_W = 25;
        private static final int SCI_LAUNCH_X = 142, SCI_LAUNCH_Y = 175, SCI_LAUNCH_W = 100, SCI_LAUNCH_H = 18;
        private static final int SCI_BUILD_X = 20, SCI_BUILD_Y = 206, SCI_BUILD_W = 38, SCI_BUILD_H = 18;

        // Magic Grimoire & Astrolabe measured coords (384x256) — 8 orbital brass nodes!
        private static final int MAG_VISIBLE_ROWS = 7;
        private static final int MAG_LIST_X = 40, MAG_LIST_Y = 48, MAG_LIST_W = 112, MAG_ROW_H = 22;
        private static final int MAG_CHAMBER_X = 275, MAG_CHAMBER_Y = 126, MAG_CHAMBER_R = 32;
        private static final int[][] MAG_NODES = {
                {228, 76}, {322, 76}, {228, 176}, {322, 176},
                {205, 126}, {345, 126}, {275, 62}, {275, 168}
        };
        private static final int MAG_SEAL_X = 275, MAG_SEAL_Y = 204, MAG_SEAL_R = 18;
        private static final int MAG_BUILD_X = 40, MAG_BUILD_Y = 207, MAG_BUILD_W = 46, MAG_BUILD_H = 16;

        // Apex Science Orbital Star-Map measured coords (384x256 on arsenal_ui_apex_science)
        private static final int AP_SCI_ORBIT_X = 119, AP_SCI_ORBIT_Y = 135;
        private static final int AP_SCI_OUTER_PER_PAGE = 12;
        private static final int AP_SCI_CHAMBER_X = 303, AP_SCI_CHAMBER_Y = 75, AP_SCI_CHAMBER_R = 40;
        private static final int AP_SCI_LAUNCH_X = 254, AP_SCI_LAUNCH_Y = 206, AP_SCI_LAUNCH_W = 102, AP_SCI_LAUNCH_H = 17;
        private static final int AP_SCI_BUILD_X = 20, AP_SCI_BUILD_Y = 216, AP_SCI_BUILD_W = 44, AP_SCI_BUILD_H = 16;
        private static final String[] SINGULARITIES = {
                "aim_singularity_em", "aim_singularity_vector", "aim_singularity_dm",
                "aim_singularity_thermo", "aim_singularity_imag", "aim_singularity_tree"
        };

        // Apex Magic Kabbalah Tree measured coords (384x256 on arsenal_ui_apex_magic)
        private static final int AP_MAG_CHAMBER_X = 303, AP_MAG_CHAMBER_Y = 83, AP_MAG_CHAMBER_R = 39;
        private static final int AP_MAG_LAUNCH_X = 252, AP_MAG_LAUNCH_Y = 217, AP_MAG_LAUNCH_W = 102, AP_MAG_LAUNCH_H = 16;
        private static final int AP_MAG_BUILD_X = 20, AP_MAG_BUILD_Y = 216, AP_MAG_BUILD_W = 44, AP_MAG_BUILD_H = 16;
        private static final float[][] SEPH_COORDS = {
                {0.50f, 0.06f}, {0.82f, 0.19f}, {0.18f, 0.19f},
                {0.82f, 0.40f}, {0.18f, 0.40f}, {0.50f, 0.50f},
                {0.82f, 0.65f}, {0.18f, 0.65f}, {0.50f, 0.77f},
                {0.50f, 0.91f}, {0.50f, 0.28f} // 10: Da'at
        };
        private static final int[][] SEPH_PATHS = {
                {0, 1}, {0, 2}, {0, 5}, {1, 2}, {1, 3}, {1, 5}, {2, 4}, {2, 5},
                {3, 4}, {3, 5}, {3, 6}, {4, 5}, {4, 7}, {5, 6}, {5, 7}, {5, 8},
                {6, 7}, {6, 8}, {6, 9}, {7, 8}, {7, 9}, {8, 9}
        };

        // Gacha Arcade measured coords (384x256 on arsenal_ui_gacha_arcade)
        // Exact CRT glass interior is x=176..320 (width=144px), y=50..174; lower button bay is y=195..234!
        private static final int GACHA_DOME_X = 84, GACHA_DOME_Y = 96, GACHA_DOME_R = 54;
        private static final int GACHA_SCR_X = 176, GACHA_SCR_Y = 50, GACHA_SCR_W = 144;
        private static final int GACHA_BTN_Y1 = 195, GACHA_BTN_Y2 = 215, GACHA_BTN_H = 17;
        private static final int GACHA_LEVER_X0 = 342, GACHA_LEVER_X1 = 366, GACHA_LEVER_Y0 = 56, GACHA_LEVER_Y1 = 190;
        private static final float[][] CAPSULE_BASE = {
                {-0.62f, 0.45f, 0}, {-0.32f, 0.56f, 1}, {0.02f, 0.60f, 2}, {0.35f, 0.54f, 3}, {0.62f, 0.42f, 4},
                {-0.68f, 0.14f, 4}, {-0.38f, 0.24f, 2}, {-0.08f, 0.28f, 0}, {0.26f, 0.25f, 1}, {0.58f, 0.16f, 3},
                {-0.52f, -0.16f, 1}, {-0.20f, -0.06f, 3}, {0.14f, -0.08f, 4}, {0.48f, -0.14f, 0},
                {-0.34f, -0.44f, 2}, {0.04f, -0.42f, 1}, {0.36f, -0.46f, 3}, {-0.02f, -0.68f, 4}
        };
        private static final int[] CAPSULE_RGB = {0x3CE8FF, 0xC65BFF, 0xFFD24A, 0xFF4E78, 0x64F5A8};

        public StationScreen(ArsenalStationMenu menu, Inventory inv, Component title) {
            super(menu, inv, title);
            this.imageWidth = 384;
            this.imageHeight = 256;
        }

        private UiMode mode() {
            if (menu.stationKind == FacilityKind.TREE_DIAGRAM_FORGE) return UiMode.APEX_SCIENCE;
            if (menu.stationKind == FacilityKind.SEPHIROTH_FORGE) return UiMode.APEX_MAGIC;
            if (menu.stationKind == FacilityKind.PHASE999_GACHA) return UiMode.GACHA_ARCADE;
            return menu.stationKind.track == ArsenalTrack.SCIENCE ? UiMode.SCIENCE_BAY : UiMode.MAGIC_GRIMOIRE;
        }

        @Override
        protected void init() {
            super.init();
            this.recipes = ArsenalRecipeRegistry.forStationIncludingCompatible(menu.stationKind);
            this.selectedIndex = 0;
            this.scrollOffset = 0;
            this.apexOuterPage = 0;
            this.apexMagPage = 0;
            this.lastOrbitTickMs = System.currentTimeMillis();
            this.previewYaw = -32.0f;
            this.previewPitch = 14.0f;
            this.previewZoom = 1.0f;
            this.autoSpin = true;

            gachaPools.clear();
            for (int t = 0; t < 3; t++) {
                final int targetTier = t;
                gachaPools.add(ArsenalCatalog.byTrack(ArsenalTrack.PHASE999).stream()
                        .filter(s -> s.kind() != ArsenalSpec.Kind.FACILITY
                                && s.kind() != ArsenalSpec.Kind.MATERIAL
                                && s.tier().level == targetTier)
                        .toList());
            }
            totalGachaPoolCount = gachaPools.stream().mapToInt(List::size).sum();
        }

        private boolean isInside3dChamber(double mx, double my) {
            int cx, cy, r;
            switch (mode()) {
                case SCIENCE_BAY -> { cx = leftPos + SCI_CHAMBER_X; cy = topPos + SCI_CHAMBER_Y; r = SCI_CHAMBER_R; }
                case MAGIC_GRIMOIRE -> { cx = leftPos + MAG_CHAMBER_X; cy = topPos + MAG_CHAMBER_Y; r = MAG_CHAMBER_R + 4; }
                case APEX_SCIENCE -> { cx = leftPos + AP_SCI_CHAMBER_X; cy = topPos + AP_SCI_CHAMBER_Y; r = AP_SCI_CHAMBER_R; }
                case APEX_MAGIC -> { cx = leftPos + AP_MAG_CHAMBER_X; cy = topPos + AP_MAG_CHAMBER_Y; r = AP_MAG_CHAMBER_R; }
                default -> { return false; }
            }
            double dx = mx - cx, dy = my - cy;
            return dx * dx + dy * dy <= r * r;
        }

        private boolean isHoveringApexOrbitCanvas(double mx, double my) {
            int dx = (int) mx - (leftPos + AP_SCI_ORBIT_X);
            int dy = (int) my - (topPos + AP_SCI_ORBIT_Y);
            return dx * dx + dy * dy <= 90 * 90;
        }

        private boolean canCraftRecipe(Player player, ArsenalRecipeRegistry.StationRecipe rec, boolean mbFormed, boolean bpUnlocked) {
            if (rec == null) return false;
            if (!mbFormed && (player == null || !player.isCreative())) return false;
            if (rec.requiresBlueprint() && !bpUnlocked && (player == null || !player.isCreative())) return false;
            if (player != null && !player.isCreative()) {
                for (var ing : rec.ingredients()) {
                    if (countOwned(player, ing.resolveItem()) < ing.count()) return false;
                }
            }
            return true;
        }

        private boolean canStartSelected(Player player) {
            if (selectedIndex < 0 || selectedIndex >= recipes.size()) return false;
            boolean mbFormed = menu.data.get(3) == 1;
            boolean bpUnlocked = menu.data.get(4) == 1;
            return canCraftRecipe(player, recipes.get(selectedIndex), mbFormed, bpUnlocked);
        }

        private List<Integer> apexSciInnerIndices() {
            List<Integer> inner = new ArrayList<>();
            for (int i = 0; i < recipes.size(); i++) {
                if (recipes.get(i).station() == menu.stationKind) inner.add(i);
            }
            return inner;
        }

        private List<Integer> apexSciOuterIndices() {
            List<Integer> outer = new ArrayList<>();
            for (int i = 0; i < recipes.size(); i++) {
                if (recipes.get(i).station() != menu.stationKind) outer.add(i);
            }
            return outer;
        }

        private int apexSciTotalOuterPages() {
            int n = apexSciOuterIndices().size();
            return Math.max(1, (n + AP_SCI_OUTER_PER_PAGE - 1) / AP_SCI_OUTER_PER_PAGE);
        }

        /** Returns visible [x, y] for recipe idx on current Apex Science star-chart page, or null if on another page. */
        private int[] apexSciNodePos(int idx) {
            List<Integer> inner = apexSciInnerIndices();
            int cx = leftPos + AP_SCI_ORBIT_X;
            int cy = topPos + AP_SCI_ORBIT_Y;
            int inPos = inner.indexOf(idx);
            if (inPos >= 0) {
                double ang = (2.0 * Math.PI * inPos) / Math.max(1, inner.size()) + (orbitAnimSeconds * 0.22) - Math.PI * 0.5;
                return new int[]{cx + (int) Math.round(Math.cos(ang) * 35.0), cy + (int) Math.round(Math.sin(ang) * 35.0)};
            }
            List<Integer> outer = apexSciOuterIndices();
            int outGlobal = outer.indexOf(idx);
            if (outGlobal < 0) return null;
            int pageStart = apexOuterPage * AP_SCI_OUTER_PER_PAGE;
            int pageCount = Math.min(AP_SCI_OUTER_PER_PAGE, Math.max(0, outer.size() - pageStart));
            if (outGlobal < pageStart || outGlobal >= pageStart + pageCount) return null;
            int localPos = outGlobal - pageStart;
            double ang = (2.0 * Math.PI * localPos) / Math.max(1, pageCount) - (orbitAnimSeconds * 0.14) - Math.PI * 0.5;
            return new int[]{cx + (int) Math.round(Math.cos(ang) * 72.0), cy + (int) Math.round(Math.sin(ang) * 72.0)};
        }

        private int apexMagTotalPages() {
            return Math.max(1, (recipes.size() + SEPH_COORDS.length - 1) / SEPH_COORDS.length);
        }

        private int[] apexMagNodePos(int slotIdx) {
            float[] norm = SEPH_COORDS[Math.min(slotIdx, SEPH_COORDS.length - 1)];
            int tx0 = leftPos + 28, ty0 = topPos + 28, tw = 182, th = 186;
            return new int[]{tx0 + Math.round(norm[0] * tw), ty0 + Math.round(norm[1] * th)};
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button != 0) return super.mouseClicked(mouseX, mouseY, button);
            Player p = Minecraft.getInstance().player;
            UiMode m = mode();

            if (isInside3dChamber(mouseX, mouseY)) {
                dragging3d = true;
                autoSpin = false;
                return true;
            }

            switch (m) {
                case SCIENCE_BAY -> {
                    int dy = topPos + SCI_DOCK_Y;
                    if (mouseY >= dy && mouseY <= dy + 22) {
                        if (mouseX >= leftPos + 63 && mouseX <= leftPos + 75) {
                            if (scrollOffset > 0) { scrollOffset--; playClickSound(); }
                            return true;
                        }
                        if (mouseX >= leftPos + 308 && mouseX <= leftPos + 321) {
                            int maxS = Math.max(0, recipes.size() - SCI_DOCK_VISIBLE);
                            if (scrollOffset < maxS) { scrollOffset++; playClickSound(); }
                            return true;
                        }
                        for (int i = 0; i < SCI_DOCK_VISIBLE; i++) {
                            int cx = leftPos + SCI_DOCK_X + i * SCI_DOCK_STEP;
                            if (mouseX >= cx && mouseX <= cx + SCI_DOCK_W) {
                                int idx = scrollOffset + i;
                                if (idx >= 0 && idx < recipes.size()) {
                                    selectedIndex = idx;
                                    playClickSound();
                                    return true;
                                }
                            }
                        }
                    }
                    int lx = leftPos + SCI_LAUNCH_X, ly = topPos + SCI_LAUNCH_Y;
                    if (mouseX >= lx && mouseX <= lx + SCI_LAUNCH_W && mouseY >= ly && mouseY <= ly + SCI_LAUNCH_H) {
                        if (selectedIndex >= 0 && selectedIndex < recipes.size()) {
                            playClickSound();
                            PacketDistributor.sendToServer(new ArsenalPayloads.StationAction(menu.pos, "craft", recipes.get(selectedIndex).outputId(), 0));
                            return true;
                        }
                    }
                    if (p != null && p.isCreative()) {
                        int bx = leftPos + SCI_BUILD_X, by = topPos + SCI_BUILD_Y;
                        if (mouseX >= bx && mouseX <= bx + SCI_BUILD_W && mouseY >= by && mouseY <= by + SCI_BUILD_H) {
                            playClickSound();
                            PacketDistributor.sendToServer(new ArsenalPayloads.StationAction(menu.pos, "autobuild", "", 0));
                            return true;
                        }
                    }
                }
                case MAGIC_GRIMOIRE -> {
                    int lx = leftPos + MAG_LIST_X, ly = topPos + MAG_LIST_Y;
                    if (mouseX >= lx && mouseX <= lx + MAG_LIST_W && mouseY >= ly && mouseY <= ly + MAG_VISIBLE_ROWS * MAG_ROW_H) {
                        int idx = scrollOffset + (int) ((mouseY - ly) / MAG_ROW_H);
                        if (idx >= 0 && idx < recipes.size()) {
                            selectedIndex = idx;
                            playClickSound();
                            return true;
                        }
                    }
                    int py = topPos + 207;
                    if (mouseY >= py && mouseY <= py + 16) {
                        if (mouseX >= leftPos + 92 && mouseX <= leftPos + 114) {
                            if (scrollOffset > 0) { scrollOffset = Math.max(0, scrollOffset - MAG_VISIBLE_ROWS); playClickSound(); }
                            return true;
                        }
                        if (mouseX >= leftPos + 132 && mouseX <= leftPos + 154) {
                            int maxS = Math.max(0, recipes.size() - MAG_VISIBLE_ROWS);
                            if (scrollOffset < maxS) { scrollOffset = Math.min(maxS, scrollOffset + MAG_VISIBLE_ROWS); playClickSound(); }
                            return true;
                        }
                    }
                    double sx = leftPos + MAG_SEAL_X, sy = topPos + MAG_SEAL_Y;
                    if ((mouseX - sx) * (mouseX - sx) + (mouseY - sy) * (mouseY - sy) <= (MAG_SEAL_R + 2) * (MAG_SEAL_R + 2)) {
                        if (selectedIndex >= 0 && selectedIndex < recipes.size()) {
                            playClickSound();
                            PacketDistributor.sendToServer(new ArsenalPayloads.StationAction(menu.pos, "craft", recipes.get(selectedIndex).outputId(), 0));
                            return true;
                        }
                    }
                    if (p != null && p.isCreative()) {
                        int bx = leftPos + MAG_BUILD_X, by = topPos + MAG_BUILD_Y;
                        if (mouseX >= bx && mouseX <= bx + MAG_BUILD_W && mouseY >= by && mouseY <= by + MAG_BUILD_H) {
                            playClickSound();
                            PacketDistributor.sendToServer(new ArsenalPayloads.StationAction(menu.pos, "autobuild", "", 0));
                            return true;
                        }
                    }
                }
                case APEX_SCIENCE -> {
                    // Outer ring pagination controls (bottom center of star-chart x=82..176, y=217..231)
                    int py = topPos + 216;
                    int totP = apexSciTotalOuterPages();
                    if (totP > 1 && mouseY >= py && mouseY <= py + 16) {
                        if (mouseX >= leftPos + 76 && mouseX <= leftPos + 100) {
                            apexOuterPage = (apexOuterPage + totP - 1) % totP;
                            playClickSound();
                            return true;
                        }
                        if (mouseX >= leftPos + 152 && mouseX <= leftPos + 176) {
                            apexOuterPage = (apexOuterPage + 1) % totP;
                            playClickSound();
                            return true;
                        }
                    }
                    for (int i = 0; i < recipes.size(); i++) {
                        int[] pt = apexSciNodePos(i);
                        if (pt != null && (mouseX - pt[0]) * (mouseX - pt[0]) + (mouseY - pt[1]) * (mouseY - pt[1]) <= 144.0) {
                            selectedIndex = i;
                            playClickSound();
                            return true;
                        }
                    }
                    int lx = leftPos + AP_SCI_LAUNCH_X, ly = topPos + AP_SCI_LAUNCH_Y;
                    if (mouseX >= lx && mouseX <= lx + AP_SCI_LAUNCH_W && mouseY >= ly && mouseY <= ly + AP_SCI_LAUNCH_H) {
                        if (selectedIndex >= 0 && selectedIndex < recipes.size()) {
                            playClickSound();
                            PacketDistributor.sendToServer(new ArsenalPayloads.StationAction(menu.pos, "craft", recipes.get(selectedIndex).outputId(), 0));
                            return true;
                        }
                    }
                    if (p != null && p.isCreative()) {
                        int bx = leftPos + AP_SCI_BUILD_X, by = topPos + AP_SCI_BUILD_Y;
                        if (mouseX >= bx && mouseX <= bx + AP_SCI_BUILD_W && mouseY >= by && mouseY <= by + AP_SCI_BUILD_H) {
                            playClickSound();
                            PacketDistributor.sendToServer(new ArsenalPayloads.StationAction(menu.pos, "autobuild", "", 0));
                            return true;
                        }
                    }
                }
                case APEX_MAGIC -> {
                    // Kabbalah page controls (bottom center of tree x=76..176, y=216..232)
                    int py = topPos + 216;
                    int totP = apexMagTotalPages();
                    if (totP > 1 && mouseY >= py && mouseY <= py + 16) {
                        if (mouseX >= leftPos + 76 && mouseX <= leftPos + 100) {
                            apexMagPage = (apexMagPage + totP - 1) % totP;
                            playClickSound();
                            return true;
                        }
                        if (mouseX >= leftPos + 152 && mouseX <= leftPos + 176) {
                            apexMagPage = (apexMagPage + 1) % totP;
                            playClickSound();
                            return true;
                        }
                    }
                    int baseIdx = apexMagPage * SEPH_COORDS.length;
                    for (int slot = 0; slot < SEPH_COORDS.length; slot++) {
                        int recIdx = baseIdx + slot;
                        if (recIdx >= recipes.size()) break;
                        int[] pt = apexMagNodePos(slot);
                        if ((mouseX - pt[0]) * (mouseX - pt[0]) + (mouseY - pt[1]) * (mouseY - pt[1]) <= 144.0) {
                            selectedIndex = recIdx;
                            playClickSound();
                            return true;
                        }
                    }
                    int lx = leftPos + AP_MAG_LAUNCH_X, ly = topPos + AP_MAG_LAUNCH_Y;
                    if (mouseX >= lx && mouseX <= lx + AP_MAG_LAUNCH_W && mouseY >= ly && mouseY <= ly + AP_MAG_LAUNCH_H) {
                        if (selectedIndex >= 0 && selectedIndex < recipes.size()) {
                            playClickSound();
                            PacketDistributor.sendToServer(new ArsenalPayloads.StationAction(menu.pos, "craft", recipes.get(selectedIndex).outputId(), 0));
                            return true;
                        }
                    }
                    if (p != null && p.isCreative()) {
                        int bx = leftPos + AP_MAG_BUILD_X, by = topPos + AP_MAG_BUILD_Y;
                        if (mouseX >= bx && mouseX <= bx + AP_MAG_BUILD_W && mouseY >= by && mouseY <= by + AP_MAG_BUILD_H) {
                            playClickSound();
                            PacketDistributor.sendToServer(new ArsenalPayloads.StationAction(menu.pos, "autobuild", "", 0));
                            return true;
                        }
                    }
                }
                case GACHA_ARCADE -> {
                    // 3 Tier tabs strictly inside 144px CRT screen (x=176..320)
                    for (int t = 0; t < 3; t++) {
                        int tx = leftPos + GACHA_SCR_X + 3 + t * 46;
                        int ty = topPos + GACHA_SCR_Y + 14;
                        if (mouseX >= tx && mouseX <= tx + 44 && mouseY >= ty && mouseY <= ty + 13) {
                            gachaTab = t;
                            gachaScroll = 0;
                            playClickSound();
                            return true;
                        }
                    }
                    // Single / Premium / Ten buttons inside lower cabinet bay (x=174..320, y=195..232)
                    int y1 = topPos + GACHA_BTN_Y1;
                    int y2 = topPos + GACHA_BTN_Y2;
                    if (mouseY >= y1 && mouseY <= y1 + GACHA_BTN_H) {
                        if (mouseX >= leftPos + 174 && mouseX <= leftPos + 245) {
                            gachaLeverAnimMs = System.currentTimeMillis();
                            playClickSound();
                            PacketDistributor.sendToServer(new ArsenalPayloads.StationAction(menu.pos, "gacha", "single", 0));
                            return true;
                        }
                        if (mouseX >= leftPos + 249 && mouseX <= leftPos + 320) {
                            gachaLeverAnimMs = System.currentTimeMillis();
                            playClickSound();
                            PacketDistributor.sendToServer(new ArsenalPayloads.StationAction(menu.pos, "gacha", "premium", 0));
                            return true;
                        }
                    }
                    if (mouseY >= y2 && mouseY <= y2 + GACHA_BTN_H && mouseX >= leftPos + 174 && mouseX <= leftPos + 320) {
                        gachaLeverAnimMs = System.currentTimeMillis();
                        playClickSound();
                        PacketDistributor.sendToServer(new ArsenalPayloads.StationAction(menu.pos, "gacha", "ten", 0));
                        return true;
                    }
                    // Far-right vertical mechanical lever pull!
                    if (mouseX >= leftPos + GACHA_LEVER_X0 && mouseX <= leftPos + GACHA_LEVER_X1
                            && mouseY >= topPos + GACHA_LEVER_Y0 && mouseY <= topPos + GACHA_LEVER_Y1) {
                        gachaLeverAnimMs = System.currentTimeMillis();
                        playClickSound();
                        PacketDistributor.sendToServer(new ArsenalPayloads.StationAction(menu.pos, "gacha", "single", 0));
                        return true;
                    }
                }
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }

        @Override
        public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
            if (dragging3d && button == 0) {
                previewYaw += (float) dragX * 1.65f;
                previewPitch = Mth.clamp(previewPitch + (float) dragY * 1.15f, -65.0f, 65.0f);
                return true;
            }
            return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        }

        @Override
        public boolean mouseReleased(double mouseX, double mouseY, int button) {
            if (button == 0 && dragging3d) {
                dragging3d = false;
                return true;
            }
            return super.mouseReleased(mouseX, mouseY, button);
        }

        @Override
        public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
            if (isInside3dChamber(mouseX, mouseY)) {
                previewZoom = Mth.clamp(previewZoom + (float) scrollY * 0.12f, 0.65f, 1.65f);
                return true;
            }
            UiMode m = mode();
            if (m == UiMode.GACHA_ARCADE) {
                List<ArsenalSpec> pool = gachaPools.isEmpty() ? List.of() : gachaPools.get(gachaTab);
                int maxRows = Math.max(0, ((pool.size() + 6) / 7) - 3);
                if (scrollY < 0 && gachaScroll < maxRows) { gachaScroll++; return true; }
                if (scrollY > 0 && gachaScroll > 0) { gachaScroll--; return true; }
                return true;
            }
            if (m == UiMode.SCIENCE_BAY || m == UiMode.MAGIC_GRIMOIRE) {
                int visible = m == UiMode.SCIENCE_BAY ? SCI_DOCK_VISIBLE : MAG_VISIBLE_ROWS;
                int maxScroll = Math.max(0, recipes.size() - visible);
                if (scrollY < 0 && scrollOffset < maxScroll) { scrollOffset++; return true; }
                if (scrollY > 0 && scrollOffset > 0) { scrollOffset--; return true; }
            }
            if (m == UiMode.APEX_SCIENCE && mouseX < leftPos + 230) {
                int totP = apexSciTotalOuterPages();
                if (totP > 1) {
                    apexOuterPage = (scrollY < 0) ? ((apexOuterPage + 1) % totP) : ((apexOuterPage + totP - 1) % totP);
                    return true;
                }
            }
            if (m == UiMode.APEX_MAGIC && mouseX < leftPos + 230) {
                int totP = apexMagTotalPages();
                if (totP > 1) {
                    apexMagPage = (scrollY < 0) ? ((apexMagPage + 1) % totP) : ((apexMagPage + totP - 1) % totP);
                    return true;
                }
            }
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }

        @Override
        protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
            long ms = System.currentTimeMillis();
            long dtOrbit = Math.max(0L, Math.min(100L, ms - lastOrbitTickMs));
            lastOrbitTickMs = ms;
            if (mode() == UiMode.APEX_SCIENCE && !isHoveringApexOrbitCanvas(mouseX, mouseY)) {
                orbitAnimSeconds += dtOrbit / 1000.0;
            }
            if (autoSpin) {
                previewYaw = (ms % 14000L) / 14000.0f * 360.0f;
            }
            Player player = Minecraft.getInstance().player;

            RenderSystem.enableBlend();
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            switch (mode()) {
                case APEX_SCIENCE -> renderApexScience(g, player, ms, mouseX, mouseY);
                case APEX_MAGIC -> renderApexMagic(g, player, ms, mouseX, mouseY);
                case GACHA_ARCADE -> renderGachaArcade(g, player, ms, mouseX, mouseY);
                case SCIENCE_BAY -> renderScienceBay(g, player, ms, mouseX, mouseY);
                case MAGIC_GRIMOIRE -> renderMagicGrimoire(g, player, ms, mouseX, mouseY);
            }
        }

        private void renderScienceBay(GuiGraphics g, Player player, long ms, int mouseX, int mouseY) {
            g.blit(UI_SCIENCE_BAY, leftPos, topPos, 384, 256, 0, 0, 768, 512, 768, 512);

            int prog = menu.data.get(0);
            int total = Math.max(1, menu.data.get(1));
            int ifPermyriad = menu.data.get(2);
            boolean mbFormed = menu.data.get(3) == 1;
            boolean bpUnlocked = menu.data.get(4) == 1;

            g.drawString(font, title, leftPos + 22, topPos + 19, 0xFF9CF2FF, false);

            int chX = leftPos + SCI_CHAMBER_X;
            int chY = topPos + SCI_CHAMBER_Y;
            float scanT = ((ms % 2600L) / 2600.0f);
            int scanY = chY - 38 + Math.round(76 * scanT);
            int halfChord = (int) Math.sqrt(Math.max(0, 42 * 42 - (scanY - chY) * (scanY - chY)));
            if (halfChord > 6) {
                g.fill(chX - halfChord, scanY, chX + halfChord, scanY + 1, 0x6658F0FF);
            }

            if (selectedIndex >= 0 && selectedIndex < recipes.size()) {
                var rec = recipes.get(selectedIndex);
                Item outItem = ArsenalRegistries.item(rec.outputId());
                if (outItem != null) {
                    ItemStack outStack = new ItemStack(outItem, rec.outputCount());
                    ArsenalSpec sp = ArsenalCatalog.get(rec.outputId());
                    String nameStr = outStack.getHoverName().getString();
                    String mkStr = sp != null ? ("MK-" + tierRoman(sp.tier().level) + " · " + trackShort(sp.track())) : "MK-I";
                    String headerLine = nameStr + "  " + mkStr;
                    int hw = font.width(headerLine);
                    g.fill(chX - hw / 2 - 6, topPos + 24, chX + hw / 2 + 6, topPos + 37, 0xBB071A2A);
                    g.fill(chX - hw / 2 - 6, topPos + 36, chX + hw / 2 + 6, topPos + 37, 0xBB3CE8FF);
                    g.drawString(font, nameStr, chX - hw / 2, topPos + 27, 0xFFFFFFFF, false);
                    g.drawString(font, "  " + mkStr, chX - hw / 2 + font.width(nameStr), topPos + 27,
                            tierAccentColor(sp != null ? sp.tier().level : 1), false);

                    float sc = 68.0f * previewZoom;
                    renderInteractive3dModel(g, outStack, chX, chY + 2, sc, previewYaw, previewPitch);

                    if (dragging3d) {
                        String hint = "360° 旋转检视中";
                        g.drawString(font, hint, chX - font.width(hint) / 2, chY + 38, 0xCC9AF4FF, false);
                    }
                }

                // 4 Flanking Hexagonal Satellite Pods + compact right-telemetry slots (5th-8th ingredients)
                int idxIng = 0;
                for (var ing : rec.ingredients()) {
                    Item ingItem = ing.resolveItem();
                    ItemStack ist = new ItemStack(ingItem, 1);
                    int owned = countOwned(player, ingItem);
                    boolean enough = (player != null && player.isCreative()) || owned >= ing.count();
                    String cntStr = (player != null && player.isCreative()) ? ("×" + ing.count()) : (owned + "/" + ing.count());

                    if (idxIng < 4) {
                        int px = leftPos + SCI_PODS[idxIng][0];
                        int py = topPos + SCI_PODS[idxIng][1];
                        g.renderItem(ist, px - 8, py - 11);
                        int cw = font.width(cntStr);
                        g.fill(px - cw / 2 - 3, py + 7, px + cw / 2 + 3, py + 17, enough ? 0xCC0A2E28 : 0xCC38101A);
                        g.drawString(font, cntStr, px - cw / 2, py + 8, enough ? 0xFF64FFB8 : 0xFFFF6C84, false);

                        float pulseFrac = ((ms + idxIng * 420L) % 1600L) / 1600.0f;
                        int startX = idxIng < 2 ? (px + 25) : (px - 25);
                        int endX = idxIng < 2 ? (chX - 49) : (chX + 49);
                        int dotX = Math.round(Mth.lerp(pulseFrac, startX, endX));
                        int dotY = Math.round(Mth.lerp(pulseFrac, py, chY + (idxIng % 2 == 0 ? -12 : 12)));
                        drawPulseDot(g, dotX, dotY,
                                enough ? 0xFF8CF8FF : 0xFFFF5874,
                                enough ? 0x553CE8FF : 0x55FF3050);
                    } else if (idxIng < 8) {
                        int sx = leftPos + SCI_EXTRA_X;
                        int sy = topPos + SCI_EXTRA_Y + (idxIng - 4) * SCI_EXTRA_STEP;
                        g.fill(sx, sy, sx + 34, sy + 13, enough ? 0xBB092622 : 0xBB321018);
                        g.fill(sx, sy, sx + 2, sy + 13, enough ? 0xFF3CE89A : 0xFFFF4868);
                        g.pose().pushPose();
                        g.pose().translate(sx + 2, sy, 0);
                        g.pose().scale(0.75f, 0.75f, 1.0f);
                        g.renderItem(ist, 0, 0);
                        g.pose().popPose();
                        String shortCnt = font.plainSubstrByWidth(cntStr, 18);
                        g.drawString(font, shortCnt, sx + 15, sy + 3, enough ? 0xFF64FFB8 : 0xFFFF6C84, false);
                    }
                    idxIng++;
                }
            }

            int tx = leftPos + 339, ty = topPos + 30;
            g.drawString(font, "IF", tx + 3, ty, 0xFF6CE8FF, false);
            int segs = 11;
            int lit = menu.stationKind.usesIfEnergy ? Math.round(segs * Mth.clamp(ifPermyriad / 10000.0f, 0f, 1f)) : segs;
            for (int s = 0; s < segs; s++) {
                int sy = ty + 62 - s * 5;
                boolean on = s < lit;
                int col = on ? (s >= 8 ? 0xFF8CFFFF : 0xFF34D8F8) : 0xFF102434;
                g.fill(tx + 2, sy, tx + 14, sy + 3, col);
            }
            g.drawString(font, mbFormed ? "§a●基座" : "§c●缺基", leftPos + 331, topPos + 107, 0xFFFFFFFF, false);
            if (selectedIndex >= 0 && selectedIndex < recipes.size() && recipes.get(selectedIndex).requiresBlueprint()) {
                g.drawString(font, bpUnlocked ? "§b◆蓝图" : "§e◆需芯", leftPos + 331, topPos + 119, 0xFFFFFFFF, false);
            }

            int lx = leftPos + SCI_LAUNCH_X, ly = topPos + SCI_LAUNCH_Y;
            boolean canStart = canStartSelected(player);
            boolean launchHov = mouseX >= lx && mouseX <= lx + SCI_LAUNCH_W && mouseY >= ly && mouseY <= ly + SCI_LAUNCH_H;
            int fill = prog > 0 ? 0xDD0E485C : (!canStart ? 0xBB141C26 : (launchHov ? 0xEE186B8A : 0xDD0D3E54));
            int border = prog > 0 ? 0xFF7CF8FF : (!canStart ? 0x88485A6C : (launchHov ? 0xFFA6FFFF : 0xFF3CE8FF));
            drawChamferPanel(g, lx, ly, SCI_LAUNCH_W, SCI_LAUNCH_H, 4, fill, border, border);
            if (prog > 0) {
                float pf = Mth.clamp(prog / (float) total, 0f, 1f);
                g.fill(lx + 4, ly + SCI_LAUNCH_H - 3, lx + 4 + Math.round((SCI_LAUNCH_W - 8) * pf), ly + SCI_LAUNCH_H - 1, 0xFF98FFFF);
            }
            String btnLbl = prog > 0 ? String.format("激光打印 %d%%", Math.round(100f * prog / total)) : "启动 3D 打印";
            g.drawString(font, btnLbl, lx + (SCI_LAUNCH_W - font.width(btnLbl)) / 2, ly + 5,
                    (canStart || prog > 0) ? 0xFFFFFFFF : 0xFF7E90A0, false);

            // 8 Dock Slots aligned symmetrically inside x=64..320 bottom tray!
            int dy = topPos + SCI_DOCK_Y;
            boolean canPrev = scrollOffset > 0;
            boolean canNext = scrollOffset + SCI_DOCK_VISIBLE < recipes.size();
            g.drawString(font, "‹", leftPos + 67, dy + 7, canPrev ? 0xFF7CF4FF : 0xFF365062, false);
            g.drawString(font, "›", leftPos + 312, dy + 7, canNext ? 0xFF7CF4FF : 0xFF365062, false);

            for (int i = 0; i < SCI_DOCK_VISIBLE; i++) {
                int idx = scrollOffset + i;
                if (idx >= recipes.size()) break;
                var rec = recipes.get(idx);
                int cx = leftPos + SCI_DOCK_X + i * SCI_DOCK_STEP;
                boolean sel = (idx == selectedIndex);
                boolean hov = mouseX >= cx && mouseX <= cx + SCI_DOCK_W && mouseY >= dy && mouseY <= dy + 22;
                ArsenalSpec sp = ArsenalCatalog.get(rec.outputId());
                int tCol = tierAccentColor(sp != null ? sp.tier().level : 1);

                g.fill(cx, dy, cx + SCI_DOCK_W, dy + 22, sel ? 0xCC185A78 : (hov ? 0x99123B52 : 0x66081724));
                g.fill(cx, dy, cx + SCI_DOCK_W, dy + 2, tCol);
                if (sel) {
                    g.fill(cx, dy + 21, cx + SCI_DOCK_W, dy + 22, 0xFF88F8FF);
                    g.fill(cx, dy, cx + 1, dy + 22, 0xFF88F8FF);
                    g.fill(cx + SCI_DOCK_W - 1, dy, cx + SCI_DOCK_W, dy + 22, 0xFF88F8FF);
                }
                Item outItem = ArsenalRegistries.item(rec.outputId());
                if (outItem != null) {
                    g.renderItem(new ItemStack(outItem), cx + 4, dy + 4);
                }
            }

            if (player != null && player.isCreative()) {
                int bx = leftPos + SCI_BUILD_X, by = topPos + SCI_BUILD_Y;
                boolean bh = mouseX >= bx && mouseX <= bx + SCI_BUILD_W && mouseY >= by && mouseY <= by + SCI_BUILD_H;
                drawChamferPanel(g, bx, by, SCI_BUILD_W, SCI_BUILD_H, 3, bh ? 0xDD1A5E7A : 0xBB0D3044, 0xFF3CE8FF, 0xFF7CF4FF);
                g.drawString(font, "基座", bx + (SCI_BUILD_W - font.width("基座")) / 2, by + 5, 0xFFE6FAFF, false);
            }
        }

        private void renderMagicGrimoire(GuiGraphics g, Player player, long ms, int mouseX, int mouseY) {
            g.blit(UI_MAGIC_GRIMOIRE, leftPos, topPos, 384, 256, 0, 0, 768, 512, 768, 512);

            int prog = menu.data.get(0);
            int total = Math.max(1, menu.data.get(1));
            boolean mbFormed = menu.data.get(3) == 1;

            int lx = leftPos + MAG_LIST_X;
            int titleW = font.width(title);
            g.drawString(font, title, lx + (MAG_LIST_W - titleW) / 2, topPos + 30, 0xFF382012, false);
            g.fill(lx + 8, topPos + 42, lx + MAG_LIST_W - 8, topPos + 43, 0x888C6230);

            for (int row = 0; row < MAG_VISIBLE_ROWS; row++) {
                int idx = scrollOffset + row;
                if (idx >= recipes.size()) break;
                var rec = recipes.get(idx);
                int ry = topPos + MAG_LIST_Y + row * MAG_ROW_H;
                boolean sel = (idx == selectedIndex);
                boolean hov = mouseX >= lx && mouseX <= lx + MAG_LIST_W && mouseY >= ry && mouseY <= ry + 20;

                if (sel) {
                    g.fill(lx, ry, lx + MAG_LIST_W, ry + 20, 0x44A06824);
                    g.fill(lx, ry, lx + 3, ry + 20, 0xFF9E1E28);
                    g.fill(lx, ry + 19, lx + MAG_LIST_W, ry + 20, 0x88A06824);
                } else if (hov) {
                    g.fill(lx, ry, lx + MAG_LIST_W, ry + 20, 0x26885A24);
                }
                Item outItem = ArsenalRegistries.item(rec.outputId());
                if (outItem != null) {
                    ItemStack st = new ItemStack(outItem);
                    g.renderItem(st, lx + 4, ry + 2);
                    ArsenalSpec sp = ArsenalCatalog.get(rec.outputId());
                    String roman = sp != null ? tierRoman(sp.tier().level) : "I";
                    int romanW = font.width(roman);
                    String rawName = st.getHoverName().getString();
                    int maxNameW = MAG_LIST_W - 28 - romanW;
                    String shownName = font.width(rawName) > maxNameW
                            ? (font.plainSubstrByWidth(rawName, Math.max(12, maxNameW - 6)) + "·")
                            : rawName;
                    g.drawString(font, shownName, lx + 23, ry + 6, sel ? 0xFF28120A : 0xFF4A2E1B, false);
                    g.drawString(font, roman, lx + MAG_LIST_W - romanW - 3, ry + 6,
                            tierSepiaColor(sp != null ? sp.tier().level : 1), false);
                }
            }

            int curPage = (scrollOffset / MAG_VISIBLE_ROWS) + 1;
            int totalPages = Math.max(1, (recipes.size() + MAG_VISIBLE_ROWS - 1) / MAG_VISIBLE_ROWS);
            String pgStr = curPage + "/" + totalPages;
            g.drawString(font, "‹", leftPos + 98, topPos + 211, scrollOffset > 0 ? 0xFF5A2A14 : 0x889C8468, false);
            g.drawString(font, pgStr, leftPos + 122 - font.width(pgStr) / 2, topPos + 211, 0xFF4A2E1B, false);
            g.drawString(font, "›", leftPos + 140, topPos + 211, scrollOffset + MAG_VISIBLE_ROWS < recipes.size() ? 0xFF5A2A14 : 0x889C8468, false);

            if (player != null && player.isCreative()) {
                int bx = leftPos + MAG_BUILD_X, by = topPos + MAG_BUILD_Y;
                boolean bh = mouseX >= bx && mouseX <= bx + MAG_BUILD_W && mouseY >= by && mouseY <= by + MAG_BUILD_H;
                g.fill(bx, by, bx + MAG_BUILD_W, by + MAG_BUILD_H, bh ? 0x44884418 : 0x26683818);
                g.fill(bx, by + MAG_BUILD_H - 1, bx + MAG_BUILD_W, by + MAG_BUILD_H, 0xAA7A441C);
                g.drawString(font, "布设圣坛", bx + 4, by + 4, 0xFF4A2210, false);
            }

            int cx = leftPos + MAG_CHAMBER_X;
            int cy = topPos + MAG_CHAMBER_Y;

            if (selectedIndex >= 0 && selectedIndex < recipes.size()) {
                var rec = recipes.get(selectedIndex);
                Item outItem = ArsenalRegistries.item(rec.outputId());
                if (outItem != null) {
                    ItemStack outStack = new ItemStack(outItem, rec.outputCount());
                    ArsenalSpec sp = ArsenalCatalog.get(rec.outputId());
                    String nameStr = outStack.getHoverName().getString();
                    String metaStr = "MK-" + tierRoman(sp != null ? sp.tier().level : 1) + (mbFormed ? " · §a圣坛就绪" : " · §c缺圣坛基座");
                    int nw = font.width(nameStr);
                    g.drawString(font, nameStr, cx - nw / 2, topPos + 21, 0xFFFFE694, false);
                    g.drawString(font, metaStr, cx - font.width(metaStr) / 2, topPos + 31, 0xFFD8BE8C, false);

                    float sc = 52.0f * previewZoom;
                    renderInteractive3dModel(g, outStack, cx, cy + 1, sc, previewYaw, previewPitch);

                    if (dragging3d) {
                        String hint = "360° 端详中";
                        g.drawString(font, hint, cx - font.width(hint) / 2, cy + 29, 0xDDFFE28A, false);
                    }
                }

                // Up to 8 Orbital Brass Diamond Star-Nodes with Starlight Motes!
                int idxIng = 0;
                for (var ing : rec.ingredients()) {
                    if (idxIng >= MAG_NODES.length) break;
                    int nx = leftPos + MAG_NODES[idxIng][0];
                    int ny = topPos + MAG_NODES[idxIng][1];
                    Item ingItem = ing.resolveItem();
                    ItemStack ist = new ItemStack(ingItem, 1);
                    int owned = countOwned(player, ingItem);
                    boolean enough = (player != null && player.isCreative()) || owned >= ing.count();

                    g.fill(nx - 10, ny - 10, nx + 10, ny + 10, enough ? 0xCC1C1428 : 0xCC301018);
                    g.fill(nx - 10, ny - 10, nx + 10, ny - 9, enough ? 0xFFE6B84C : 0xFFFF5268);
                    g.fill(nx - 10, ny + 9, nx + 10, ny + 10, enough ? 0xFFE6B84C : 0xFFFF5268);
                    g.renderItem(ist, nx - 8, ny - 8);

                    String cntStr = (player != null && player.isCreative()) ? ("×" + ing.count()) : (owned + "/" + ing.count());
                    int cw = font.width(cntStr);
                    g.fill(nx - cw / 2 - 2, ny + 11, nx + cw / 2 + 2, ny + 20, 0xCC120A18);
                    g.drawString(font, cntStr, nx - cw / 2, ny + 12, enough ? 0xFFFFDF7A : 0xFFFF687C, false);

                    float f = ((ms + idxIng * 480L) % 1800L) / 1800.0f;
                    int mx = Math.round(Mth.lerp(f, nx, cx));
                    int my = Math.round(Mth.lerp(f, ny, cy));
                    drawPulseDot(g, mx, my,
                            enough ? 0xFFFFEA98 : 0xFFFF5872,
                            enough ? 0x55E6B03C : 0x55C82840);
                    idxIng++;
                }
            }

            int sx = leftPos + MAG_SEAL_X, sy = topPos + MAG_SEAL_Y;
            boolean canStart = canStartSelected(player);
            boolean sealHov = (mouseX - sx) * (mouseX - sx) + (mouseY - sy) * (mouseY - sy) <= MAG_SEAL_R * MAG_SEAL_R;
            if (sealHov && canStart) {
                g.fill(sx - 12, sy - 12, sx + 12, sy + 12, 0x38FFD866);
            }
            if (prog > 0) {
                float pf = Mth.clamp(prog / (float) total, 0f, 1f);
                int steps = Math.round(24 * pf);
                for (int k = 0; k < steps; k++) {
                    double ang = -Math.PI * 0.5 + (2.0 * Math.PI * k) / 24.0;
                    int gx = sx + (int) Math.round(Math.cos(ang) * 19.0);
                    int gy = sy + (int) Math.round(Math.sin(ang) * 19.0);
                    g.fill(gx - 1, gy - 1, gx + 2, gy + 2, 0xFFFFE884);
                }
            }
            String sealLbl = prog > 0 ? String.format("%d%%", Math.round(100f * prog / total)) : "启印";
            g.drawString(font, sealLbl, sx - font.width(sealLbl) / 2, sy - 4,
                    (canStart || prog > 0) ? 0xFFFFF4CC : 0xFFA8847C, false);
        }

        // ==================== APEX SCIENCE: ORBITAL CONSTELLATION STAR-MAP ====================
        private void renderApexScience(GuiGraphics g, Player player, long ms, int mouseX, int mouseY) {
            g.blit(UI_APEX_SCIENCE, leftPos, topPos, 384, 256, 0, 0, 768, 512, 768, 512);

            int prog = menu.data.get(0);
            int total = Math.max(1, menu.data.get(1));
            int ifPermyriad = menu.data.get(2);
            boolean mbFormed = menu.data.get(3) == 1;
            boolean bpUnlocked = menu.data.get(4) == 1;

            g.drawString(font, title, leftPos + 20, topPos + 19, 0xFF9CF2FF, false);

            // Top row of 6 AIM Singularities status bar
            for (int i = 0; i < SINGULARITIES.length; i++) {
                int sx = leftPos + 82 + i * 22;
                int sy = topPos + 24;
                Item sItem = ArsenalRegistries.item(SINGULARITIES[i]);
                if (sItem != null) {
                    boolean has = (player != null && player.isCreative()) || countOwned(player, sItem) > 0;
                    g.fill(sx - 1, sy - 1, sx + 17, sy + 17, has ? 0x66104838 : 0x663A121C);
                    g.renderItem(new ItemStack(sItem), sx, sy);
                    g.fill(sx + 12, sy + 12, sx + 16, sy + 16, has ? 0xFF56F5A8 : 0xFFFF4868);
                }
            }

            // Concentric rotating orbital rings in left star-chart canvas (hover pauses rotation cleanly!)
            int ox = leftPos + AP_SCI_ORBIT_X;
            int oy = topPos + AP_SCI_ORBIT_Y;
            drawCircle(g, ox, oy, 35, 48, 0x663CE8FF);
            drawCircle(g, ox, oy, 72, 64, 0x443CE8FF);
            drawDisc(g, ox, oy, 11, 0xCC0D364A);
            drawCircle(g, ox, oy, 11, 24, 0xFF7CF4FF);
            String ifPct = (ifPermyriad / 100) + "%";
            g.drawString(font, ifPct, ox - font.width(ifPct) / 2, oy - 4, 0xFF9CF8FF, false);

            // Non-overlapping Constellation Nodes (Inner MK-IV ring + Paged 12-node Outer ring)
            for (int i = 0; i < recipes.size(); i++) {
                int[] pt = apexSciNodePos(i);
                if (pt == null) continue;
                var rec = recipes.get(i);
                boolean craftable = canCraftRecipe(player, rec, mbFormed, bpUnlocked);
                boolean sel = (i == selectedIndex);
                boolean hov = (mouseX - pt[0]) * (mouseX - pt[0]) + (mouseY - pt[1]) * (mouseY - pt[1]) <= 144.0;

                if (sel) {
                    drawLine(g, ox, oy, pt[0], pt[1], 0xAA68F4FF);
                    float f = (ms % 1200L) / 1200.0f;
                    int px = Math.round(Mth.lerp(f, pt[0], ox));
                    int py = Math.round(Mth.lerp(f, pt[1], oy));
                    drawPulseDot(g, px, py, 0xFFFFFFFF, 0x663CE8FF);
                }

                drawDisc(g, pt[0], pt[1], 11, sel ? 0xEE185E7E : (hov ? 0xDD114058 : 0xCC091E30));
                int ringCol = sel ? (((ms / 240) % 2 == 0) ? 0xFFFFFFFF : 0xFF8CFFFF)
                        : (craftable ? 0xFF42F09C : 0xFFFF4868);
                drawCircle(g, pt[0], pt[1], 11, 20, ringCol);
                Item outItem = ArsenalRegistries.item(rec.outputId());
                if (outItem != null) {
                    g.renderItem(new ItemStack(outItem), pt[0] - 8, pt[1] - 8);
                }
            }

            // Outer Orbit Page Selector Pill
            int totPages = apexSciTotalOuterPages();
            if (totPages > 1) {
                int py = topPos + 216;
                drawChamferPanel(g, leftPos + 76, py, 100, 15, 2, 0xCC081D2C, 0xAA3CE8FF, 0xFF8CF8FF);
                String pgLbl = "星环 " + (apexOuterPage + 1) + "/" + totPages;
                g.drawString(font, "◀", leftPos + 82, py + 4, 0xFF7CF4FF, false);
                g.drawString(font, pgLbl, leftPos + 126 - font.width(pgLbl) / 2, py + 4, 0xFFE6FAFF, false);
                g.drawString(font, "▶", leftPos + 164, py + 4, 0xFF7CF4FF, false);
            }

            // Right Telemetry Column
            int chX = leftPos + AP_SCI_CHAMBER_X;
            int chY = topPos + AP_SCI_CHAMBER_Y;
            if (selectedIndex >= 0 && selectedIndex < recipes.size()) {
                var rec = recipes.get(selectedIndex);
                Item outItem = ArsenalRegistries.item(rec.outputId());
                if (outItem != null) {
                    ItemStack outStack = new ItemStack(outItem, rec.outputCount());
                    ArsenalSpec sp = ArsenalCatalog.get(rec.outputId());
                    renderInteractive3dModel(g, outStack, chX, chY + 2, 54.0f * previewZoom, previewYaw, previewPitch);

                    String nameStr = outStack.getHoverName().getString();
                    String mkStr = "MK-" + tierRoman(sp != null ? sp.tier().level : 4) + " · 科学";
                    String hdr = nameStr + " " + mkStr;
                    int hw = font.width(hdr);
                    g.fill(chX - hw / 2 - 4, topPos + 123, chX + hw / 2 + 4, topPos + 134, 0xCC061826);
                    g.drawString(font, nameStr, chX - hw / 2, topPos + 125, 0xFFFFFFFF, false);
                    g.drawString(font, " " + mkStr, chX - hw / 2 + font.width(nameStr), topPos + 125,
                            tierAccentColor(sp != null ? sp.tier().level : 4), false);
                }

                g.drawString(font, mbFormed ? "§a✔ 联动复制机就绪" : "§c✘ 缺5×5打印舱联动", leftPos + 255, topPos + 139, 0xFFFFFFFF, false);

                int idxIng = 0;
                for (var ing : rec.ingredients()) {
                    if (idxIng >= 8) break;
                    int col = idxIng % 2;
                    int row = idxIng / 2;
                    int sx = leftPos + 253 + col * 52;
                    int sy = topPos + 150 + row * 13;
                    Item ingItem = ing.resolveItem();
                    ItemStack ist = new ItemStack(ingItem, 1);
                    int owned = countOwned(player, ingItem);
                    boolean enough = (player != null && player.isCreative()) || owned >= ing.count();
                    String cntStr = (player != null && player.isCreative()) ? ("×" + ing.count()) : (owned + "/" + ing.count());

                    g.fill(sx, sy, sx + 50, sy + 12, enough ? 0xAA092622 : 0xAA321018);
                    g.pose().pushPose();
                    g.pose().translate(sx + 1, sy, 0);
                    g.pose().scale(0.72f, 0.72f, 1.0f);
                    g.renderItem(ist, 0, 0);
                    g.pose().popPose();
                    g.drawString(font, cntStr, sx + 14, sy + 2, enough ? 0xFF64FFB8 : 0xFFFF6C84, false);
                    idxIng++;
                }
            }

            int lx = leftPos + AP_SCI_LAUNCH_X, ly = topPos + AP_SCI_LAUNCH_Y;
            boolean canStart = canStartSelected(player);
            boolean hov = mouseX >= lx && mouseX <= lx + AP_SCI_LAUNCH_W && mouseY >= ly && mouseY <= ly + AP_SCI_LAUNCH_H;
            int fill = prog > 0 ? 0xDD0E485C : (!canStart ? 0xBB141C26 : (hov ? 0xEE186B8A : 0xDD0D3E54));
            int border = prog > 0 ? 0xFF7CF8FF : (!canStart ? 0x88485A6C : (hov ? 0xFFA6FFFF : 0xFF3CE8FF));
            drawChamferPanel(g, lx, ly, AP_SCI_LAUNCH_W, AP_SCI_LAUNCH_H, 3, fill, border, border);
            if (prog > 0) {
                float pf = Mth.clamp(prog / (float) total, 0f, 1f);
                g.fill(lx + 3, ly + AP_SCI_LAUNCH_H - 3, lx + 3 + Math.round((AP_SCI_LAUNCH_W - 6) * pf), ly + AP_SCI_LAUNCH_H - 1, 0xFF98FFFF);
            }
            String lbl = prog > 0 ? String.format("终局锻造 %d%%", Math.round(100f * prog / total)) : "启动 终局锻造";
            g.drawString(font, lbl, lx + (AP_SCI_LAUNCH_W - font.width(lbl)) / 2, ly + 4, (canStart || prog > 0) ? 0xFFFFFFFF : 0xFF7E90A0, false);

            if (player != null && player.isCreative()) {
                int bx = leftPos + AP_SCI_BUILD_X, by = topPos + AP_SCI_BUILD_Y;
                boolean bh = mouseX >= bx && mouseX <= bx + AP_SCI_BUILD_W && mouseY >= by && mouseY <= by + AP_SCI_BUILD_H;
                drawChamferPanel(g, bx, by, AP_SCI_BUILD_W, AP_SCI_BUILD_H, 2, bh ? 0xDD1A5E7A : 0xBB0D3044, 0xFF3CE8FF, 0xFF7CF4FF);
                g.drawString(font, "铺设基座", bx + (AP_SCI_BUILD_W - font.width("铺设基座")) / 2, by + 4, 0xFFE6FAFF, false);
            }
        }

        // ==================== APEX MAGIC: KABBALAH TREE OF LIFE (PAGINATED 11 SEPHIROT x 22 PATHS) ====================
        private void renderApexMagic(GuiGraphics g, Player player, long ms, int mouseX, int mouseY) {
            g.blit(UI_APEX_MAGIC, leftPos, topPos, 384, 256, 0, 0, 768, 512, 768, 512);

            int prog = menu.data.get(0);
            int total = Math.max(1, menu.data.get(1));
            boolean mbFormed = menu.data.get(3) == 1;
            boolean bpUnlocked = menu.data.get(4) == 1;

            g.drawString(font, title, leftPos + 20, topPos + 19, 0xFFFFE494, false);

            int baseIdx = apexMagPage * SEPH_COORDS.length;

            // 22 Sacred Kabbalah Connecting Paths
            for (int[] path : SEPH_PATHS) {
                int a = path[0], b = path[1];
                int recA = baseIdx + a, recB = baseIdx + b;
                int[] p0 = apexMagNodePos(a);
                int[] p1 = apexMagNodePos(b);
                boolean touchesSel = (recA == selectedIndex || recB == selectedIndex);
                boolean bothReady = recA < recipes.size() && recB < recipes.size()
                        && canCraftRecipe(player, recipes.get(recA), mbFormed, bpUnlocked)
                        && canCraftRecipe(player, recipes.get(recB), mbFormed, bpUnlocked);
                int lineCol = touchesSel ? 0xFFFFC848 : (bothReady ? 0xCCD89C28 : 0x664A4256);
                drawLine(g, p0[0], p0[1], p1[0], p1[1], lineCol);
                if (touchesSel) {
                    float f = ((ms + a * 200L) % 1400L) / 1400.0f;
                    int mx = Math.round(Mth.lerp(f, p0[0], p1[0]));
                    int my = Math.round(Mth.lerp(f, p0[1], p1[1]));
                    drawPulseDot(g, mx, my, 0xFFFFF0A0, 0x66E68820);
                }
            }

            // 10 Sephirot + Da'at Nodes for current Kabbalah page
            for (int slot = 0; slot < SEPH_COORDS.length; slot++) {
                int[] pt = apexMagNodePos(slot);
                int recIdx = baseIdx + slot;
                if (recIdx < recipes.size()) {
                    var rec = recipes.get(recIdx);
                    boolean craftable = canCraftRecipe(player, rec, mbFormed, bpUnlocked);
                    boolean sel = (recIdx == selectedIndex);
                    boolean hov = (mouseX - pt[0]) * (mouseX - pt[0]) + (mouseY - pt[1]) * (mouseY - pt[1]) <= 144.0;
                    drawDisc(g, pt[0], pt[1], 11, sel ? 0xEE4A2A12 : (hov ? 0xDD341E14 : 0xCC1A1224));
                    int rimCol = sel ? (((ms / 240) % 2 == 0) ? 0xFFFFF6B0 : 0xFFFFB830)
                            : (craftable ? 0xFFFFD65A : 0xFFFF4E68);
                    drawCircle(g, pt[0], pt[1], 11, 20, rimCol);
                    Item outItem = ArsenalRegistries.item(rec.outputId());
                    if (outItem != null) {
                        g.renderItem(new ItemStack(outItem), pt[0] - 8, pt[1] - 8);
                    }
                } else {
                    drawDisc(g, pt[0], pt[1], 6, 0xCC1B1424);
                    drawCircle(g, pt[0], pt[1], 6, 14, 0x88846438);
                }
            }

            // Kabbalah Chapter Page Selector Pill
            int totPages = apexMagTotalPages();
            if (totPages > 1) {
                int py = topPos + 216;
                drawChamferPanel(g, leftPos + 76, py, 100, 15, 2, 0xCC241610, 0xAAD4A048, 0xFFFFDC74);
                String pgLbl = "圣树卷 " + (apexMagPage + 1) + "/" + totPages;
                g.drawString(font, "◀", leftPos + 82, py + 4, 0xFFFFDC74, false);
                g.drawString(font, pgLbl, leftPos + 126 - font.width(pgLbl) / 2, py + 4, 0xFFFFF0C4, false);
                g.drawString(font, "▶", leftPos + 164, py + 4, 0xFFFFDC74, false);
            }

            // Right Obsidian-Brass Instrument Column
            int chX = leftPos + AP_MAG_CHAMBER_X;
            int chY = topPos + AP_MAG_CHAMBER_Y;
            if (selectedIndex >= 0 && selectedIndex < recipes.size()) {
                var rec = recipes.get(selectedIndex);
                Item outItem = ArsenalRegistries.item(rec.outputId());
                if (outItem != null) {
                    ItemStack outStack = new ItemStack(outItem, rec.outputCount());
                    ArsenalSpec sp = ArsenalCatalog.get(rec.outputId());
                    renderInteractive3dModel(g, outStack, chX, chY + 2, 52.0f * previewZoom, previewYaw, previewPitch);

                    String nameStr = outStack.getHoverName().getString();
                    String mkStr = "MK-" + tierRoman(sp != null ? sp.tier().level : 4);
                    String hdr = nameStr + " · " + mkStr;
                    int hw = font.width(hdr);
                    g.fill(chX - hw / 2 - 4, topPos + 139, chX + hw / 2 + 4, topPos + 150, 0xCC160F1C);
                    g.drawString(font, hdr, chX - hw / 2, topPos + 141, 0xFFFFE694, false);
                }

                g.drawString(font, mbFormed ? "§a✔ 联动星坛就绪" : "§c✘ 缺星象祭坛联动", leftPos + 252, topPos + 158, 0xFFFFFFFF, false);

                int idxIng = 0;
                for (var ing : rec.ingredients()) {
                    if (idxIng >= 8) break;
                    int col = idxIng % 2;
                    int row = idxIng / 2;
                    int sx = leftPos + 251 + col * 52;
                    int sy = topPos + 168 + row * 12;
                    Item ingItem = ing.resolveItem();
                    ItemStack ist = new ItemStack(ingItem, 1);
                    int owned = countOwned(player, ingItem);
                    boolean enough = (player != null && player.isCreative()) || owned >= ing.count();
                    String cntStr = (player != null && player.isCreative()) ? ("×" + ing.count()) : (owned + "/" + ing.count());

                    g.fill(sx, sy, sx + 50, sy + 11, enough ? 0xAA241A10 : 0xAA341016);
                    g.pose().pushPose();
                    g.pose().translate(sx + 1, sy, 0);
                    g.pose().scale(0.68f, 0.68f, 1.0f);
                    g.renderItem(ist, 0, 0);
                    g.pose().popPose();
                    g.drawString(font, cntStr, sx + 13, sy + 1, enough ? 0xFFFFDF7A : 0xFFFF6C84, false);
                    idxIng++;
                }
            }

            int lx = leftPos + AP_MAG_LAUNCH_X, ly = topPos + AP_MAG_LAUNCH_Y;
            boolean canStart = canStartSelected(player);
            boolean hov = mouseX >= lx && mouseX <= lx + AP_MAG_LAUNCH_W && mouseY >= ly && mouseY <= ly + AP_MAG_LAUNCH_H;
            int fill = prog > 0 ? 0xDD6C1820 : (!canStart ? 0xBB241418 : (hov ? 0xEE9E222C : 0xDD7C1A22));
            int border = prog > 0 ? 0xFFFFDF78 : (!canStart ? 0x886C4A40 : (hov ? 0xFFFFEA8A : 0xFFE6B84C));
            drawChamferPanel(g, lx, ly, AP_MAG_LAUNCH_W, AP_MAG_LAUNCH_H, 3, fill, border, border);
            if (prog > 0) {
                float pf = Mth.clamp(prog / (float) total, 0f, 1f);
                g.fill(lx + 3, ly + AP_MAG_LAUNCH_H - 3, lx + 3 + Math.round((AP_MAG_LAUNCH_W - 6) * pf), ly + AP_MAG_LAUNCH_H - 1, 0xFFFFE680);
            }
            String lbl = prog > 0 ? String.format("炼成 %d%%", Math.round(100f * prog / total)) : "启印 · 终局炼成";
            g.drawString(font, lbl, lx + (AP_MAG_LAUNCH_W - font.width(lbl)) / 2, ly + 4, (canStart || prog > 0) ? 0xFFFFF4CC : 0xFFA88C84, false);

            if (player != null && player.isCreative()) {
                int bx = leftPos + AP_MAG_BUILD_X, by = topPos + AP_MAG_BUILD_Y;
                boolean bh = mouseX >= bx && mouseX <= bx + AP_MAG_BUILD_W && mouseY >= by && mouseY <= by + AP_MAG_BUILD_H;
                drawChamferPanel(g, bx, by, AP_MAG_BUILD_W, AP_MAG_BUILD_H, 2, bh ? 0xDD684018 : 0xBB3A2412, 0xFFD4A048, 0xFFFFDC74);
                g.drawString(font, "布设圣坛", bx + (AP_MAG_BUILD_W - font.width("布设圣坛")) / 2, by + 4, 0xFFFFE8AA, false);
            }
        }

        // ==================== PHASE-999 RETRO-CYBER GACHA ARCADE ====================
        private void renderGachaArcade(GuiGraphics g, Player player, long ms, int mouseX, int mouseY) {
            g.blit(UI_GACHA_ARCADE, leftPos, topPos, 384, 256, 0, 0, 768, 512, 768, 512);

            int prog = menu.data.get(0);
            int tierColIdx = menu.data.get(5);
            int collected = menu.data.get(6);
            int pity = menu.data.get(7);
            boolean rolling = prog > 0;

            // 1. Left Glass Dome with 18 two-tone bouncing/churning gacha capsules!
            int dx = leftPos + GACHA_DOME_X;
            int dy = topPos + GACHA_DOME_Y;
            if (tierColIdx > 0) {
                int flashCol = tierColIdx == 3 ? 0xFFFFD24A : (tierColIdx == 2 ? 0xFFC65BFF : 0xFF3CE8FF);
                if ((ms / 110) % 2 == 0) {
                    drawCircle(g, dx, dy, GACHA_DOME_R + 3, 48, flashCol);
                    drawCircle(g, dx, dy, GACHA_DOME_R + 2, 48, flashCol);
                }
            }
            for (int i = 0; i < CAPSULE_BASE.length; i++) {
                float bx = CAPSULE_BASE[i][0];
                float by = CAPSULE_BASE[i][1];
                int cRgb = CAPSULE_RGB[(int) CAPSULE_BASE[i][2]];
                float cxF, cyF;
                if (rolling) {
                    double swirl = (ms * 0.012) + i * 0.7;
                    double jx = Math.cos(swirl * 1.9 + i) * 0.16;
                    double jy = Math.sin(swirl * 2.3 + i * 1.3) * 0.16;
                    double rot = ms * 0.005;
                    double rx = bx * Math.cos(rot) - by * Math.sin(rot) + jx;
                    double ry = bx * Math.sin(rot) + by * Math.cos(rot) + jy;
                    cxF = dx + (float) rx * 38.0f;
                    cyF = dy + (float) ry * 38.0f;
                } else {
                    cxF = dx + bx * 40.0f + (float) Math.sin(ms * 0.0018 + i) * 2.0f;
                    cyF = dy + by * 38.0f + (float) Math.cos(ms * 0.0022 + i * 1.5) * 2.2f;
                }
                drawGachaCapsule(g, Math.round(cxF), Math.round(cyF), 7, cRgb);
            }

            // 2. Right Neon Arcade CRT Screen (strictly inside x=176..320 [144px], y=50..172)
            int sx = leftPos + GACHA_SCR_X;
            int sy = topPos + GACHA_SCR_Y;
            String hdr = "魔神999 · 异相位扭蛋";
            g.drawString(font, hdr, sx + (GACHA_SCR_W - font.width(hdr)) / 2, sy + 3, 0xFFFF86F8, false);

            // 3 Pool Tier Tabs (width 44px, step 46px -> spans sx+3 .. sx+139, strictly inside 144px!)
            String[] tabLabels = {"蓝·MK-0", "紫·MK-I", "金·MK-II"};
            int[] tabCols = {0xFF3CE8FF, 0xFFC65BFF, 0xFFFFD24A};
            for (int t = 0; t < 3; t++) {
                int tx = sx + 3 + t * 46;
                int ty = sy + 14;
                boolean act = (t == gachaTab);
                g.fill(tx, ty, tx + 44, ty + 13, act ? 0xDD321452 : 0x99120A22);
                g.fill(tx, ty, tx + 44, ty + 1, act ? tabCols[t] : 0x66684498);
                g.fill(tx, ty + 12, tx + 44, ty + 13, act ? tabCols[t] : 0x44402860);
                g.drawString(font, tabLabels[t], tx + (44 - font.width(tabLabels[t])) / 2, ty + 3,
                        act ? tabCols[t] : 0xFFA490C8, false);
            }

            // 7-column prize pool grid (3 visible rows, step 19px -> spans sx+6 .. sx+137, zero bezel overflow!)
            List<ArsenalSpec> pool = gachaPools.isEmpty() ? List.of() : gachaPools.get(gachaTab);
            int tierCol = tabCols[gachaTab];
            int startIdx = gachaScroll * 7;
            for (int slot = 0; slot < 21; slot++) {
                int idx = startIdx + slot;
                if (idx >= pool.size()) break;
                int col = slot % 7;
                int row = slot / 7;
                int ix = sx + 6 + col * 19;
                int iy = sy + 30 + row * 19;
                g.fill(ix - 1, iy - 1, ix + 17, iy + 17, 0x99140E28);
                g.fill(ix - 1, iy - 1, ix + 17, iy, tierCol);
                Item item = ArsenalRegistries.item(pool.get(idx).id());
                if (item != null) {
                    g.renderItem(new ItemStack(item), ix, iy);
                }
            }

            // Collection & Pity bars + MK-III/IV crafting note inside CRT glass bottom
            int poolTotal = Math.max(1, totalGachaPoolCount);
            String colTxt = "图鉴 " + collected + "/" + poolTotal;
            String pitTxt = "保底 " + pity + "/10";
            g.drawString(font, colTxt, sx + 5, sy + 89, 0xFF8CF0FF, false);
            g.drawString(font, pitTxt, sx + 139 - font.width(pitTxt), sy + 89, 0xFFFFD86A, false);
            g.fill(sx + 5, sy + 99, sx + 69, sy + 103, 0xFF14182C);
            g.fill(sx + 5, sy + 99, sx + 5 + Math.round(64.0f * Mth.clamp(collected / (float) poolTotal, 0f, 1f)), sy + 103, 0xFF3CE8FF);
            g.fill(sx + 75, sy + 99, sx + 139, sy + 103, 0xFF281422);
            g.fill(sx + 75, sy + 99, sx + 75 + Math.round(64.0f * Mth.clamp(pity / 10.0f, 0f, 1f)), sy + 103, 0xFFFFD24A);

            String apexHint = "MK-III/IV 奇物于高阶台锻造";
            g.pose().pushPose();
            g.pose().translate(sx + 72, sy + 108, 0);
            g.pose().scale(0.82f, 0.82f, 1.0f);
            g.drawString(font, apexHint, -font.width(apexHint) / 2, 0, 0xCCB8A6E0, false);
            g.pose().popPose();

            // 3. Lower Cabinet Action Buttons cleanly inside lower recess (x=174..320, y=195..232)
            int ingotHave = countOwned(player, Items.IRON_INGOT) + countOwned(player, Items.GOLD_INGOT);
            Item shardItem = ArsenalRegistries.item("phase999_shard");
            int shardHave = shardItem != null ? countOwned(player, shardItem) : 0;
            boolean creative = player != null && player.isCreative();

            int y1 = topPos + GACHA_BTN_Y1;
            int y2 = topPos + GACHA_BTN_Y2;
            String sLbl = creative ? "单抽·免费" : ("单抽·锭(" + ingotHave + "/1)");
            String pLbl = creative ? "高爆·免费" : ("高爆·碎(" + shardHave + "/1)");
            String tLbl = creative ? "十连抽 · 免费(必金)" : ("十连扭蛋 · 锭(" + ingotHave + "/10)");

            drawGachaBtn(g, leftPos + 174, y1, 71, GACHA_BTN_H, sLbl, mouseX, mouseY, !rolling && (creative || ingotHave >= 1), 0xFF3CE8FF);
            drawGachaBtn(g, leftPos + 249, y1, 71, GACHA_BTN_H, pLbl, mouseX, mouseY, !rolling && (creative || shardHave >= 1), 0xFFC65BFF);
            drawGachaBtn(g, leftPos + 174, y2, 146, GACHA_BTN_H,
                    rolling ? "扭蛋机轰鸣抽奖中..." : tLbl, mouseX, mouseY, !rolling && (creative || ingotHave >= 10), 0xFFFFD24A);

            // 4. Far-Right Animated Mechanical Lever Handle (x=354, y=68..176)
            float pullFrac = 0.0f;
            long dt = ms - gachaLeverAnimMs;
            if (dt < 550L) {
                pullFrac = (float) Math.sin((dt / 550.0) * Math.PI);
            } else if (rolling) {
                pullFrac = 0.65f;
            }
            int kx = leftPos + 354;
            int ky = topPos + 76 + Math.round(pullFrac * 86.0f);
            g.fill(kx - 2, topPos + 124, kx + 2, ky, 0xFFD0DCE8);
            drawDisc(g, kx, ky, 7, 0xFFFF3864);
            drawDisc(g, kx - 2, ky - 2, 2, 0xEEFFFFFF);
        }

        private void drawGachaBtn(GuiGraphics g, int x, int y, int w, int h, String label, int mx, int my, boolean enabled, int accent) {
            boolean hov = mx >= x && mx <= x + w && my >= y && my <= y + h;
            int fill = !enabled ? 0xBB161224 : (hov ? 0xDD481C6E : 0xCC281042);
            int border = !enabled ? 0x77524068 : (hov ? 0xFFFFFFFF : accent);
            drawChamferPanel(g, x, y, w, h, 3, fill, border, accent);
            int tw = font.width(label);
            if (tw > w - 6) {
                float sc = (w - 6.0f) / tw;
                g.pose().pushPose();
                g.pose().translate(x + w / 2.0f, y + 5.0f, 0);
                g.pose().scale(sc, sc, 1.0f);
                g.drawString(font, label, -tw / 2, 0, enabled ? 0xFFFFFFFF : 0xFF88789C, false);
                g.pose().popPose();
            } else {
                g.drawString(font, label, x + (w - tw) / 2, y + 5, enabled ? 0xFFFFFFFF : 0xFF88789C, false);
            }
        }

        private static String tierRoman(int level) {
            return switch (level) {
                case 1 -> "I";
                case 2 -> "II";
                case 3 -> "III";
                case 4 -> "IV";
                default -> "0";
            };
        }

        private static String trackShort(ArsenalTrack track) {
            return switch (track) {
                case SCIENCE -> "科学侧";
                case MAGIC -> "魔法侧";
                case PHASE999 -> "魔神999";
            };
        }

        @Override
        protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
            // Typography rendered cleanly aligned inside each bespoke layout
        }

        private void renderRecipeNodeTooltip(GuiGraphics g, Player player, ArsenalRecipeRegistry.StationRecipe rec,
                                             boolean mbFormed, boolean bpUnlocked, int mouseX, int mouseY) {
            Item outItem = ArsenalRegistries.item(rec.outputId());
            if (outItem == null) return;
            ArsenalSpec sp = ArsenalCatalog.get(rec.outputId());
            boolean ready = canCraftRecipe(player, rec, mbFormed, bpUnlocked);
            List<Component> tip = new ArrayList<>();
            tip.add(new ItemStack(outItem).getHoverName().copy()
                    .append(Component.literal("  MK-" + tierRoman(sp != null ? sp.tier().level : 1)).withStyle(ChatFormatting.GOLD)));
            tip.add(Component.translatable("tooltip.academy.arsenal." + rec.outputId()).withStyle(ChatFormatting.GRAY));
            tip.add(Component.literal(ready ? "§a✔ 材料与条件齐备，点击选中锻造" : "§e• 点击检视详细配方与 3D 模型"));
            g.renderComponentTooltip(font, tip, mouseX, mouseY);
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            super.render(g, mouseX, mouseY, partialTick);
            renderTooltip(g, mouseX, mouseY);
            Player player = Minecraft.getInstance().player;
            UiMode m = mode();
            boolean mbFormed = menu.data.get(3) == 1;
            boolean bpUnlocked = menu.data.get(4) == 1;

            if (m == UiMode.GACHA_ARCADE) {
                int sx = leftPos + GACHA_SCR_X, sy = topPos + GACHA_SCR_Y;
                List<ArsenalSpec> pool = gachaPools.isEmpty() ? List.of() : gachaPools.get(gachaTab);
                int startIdx = gachaScroll * 7;
                for (int slot = 0; slot < 21; slot++) {
                    int idx = startIdx + slot;
                    if (idx >= pool.size()) break;
                    int ix = sx + 6 + (slot % 7) * 19;
                    int iy = sy + 30 + (slot / 7) * 19;
                    if (mouseX >= ix - 1 && mouseX <= ix + 17 && mouseY >= iy - 1 && mouseY <= iy + 17) {
                        Item item = ArsenalRegistries.item(pool.get(idx).id());
                        if (item != null) {
                            g.renderTooltip(font, new ItemStack(item), mouseX, mouseY);
                        }
                        return;
                    }
                }
                return;
            }

            // Multiblock status badge hover tooltips across all 4 crafting screens!
            if (m == UiMode.SCIENCE_BAY && mouseX >= leftPos + 329 && mouseX <= leftPos + 370
                    && mouseY >= topPos + 105 && mouseY <= topPos + 117) {
                g.renderComponentTooltip(font, multiblockGuideTooltip(menu.stationKind, mbFormed), mouseX, mouseY);
                return;
            }
            if (m == UiMode.MAGIC_GRIMOIRE && mouseX >= leftPos + 225 && mouseX <= leftPos + 325
                    && mouseY >= topPos + 29 && mouseY <= topPos + 41) {
                g.renderComponentTooltip(font, multiblockGuideTooltip(menu.stationKind, mbFormed), mouseX, mouseY);
                return;
            }
            if (m == UiMode.APEX_SCIENCE && mouseX >= leftPos + 252 && mouseX <= leftPos + 356
                    && mouseY >= topPos + 137 && mouseY <= topPos + 149) {
                g.renderComponentTooltip(font, multiblockGuideTooltip(menu.stationKind, mbFormed), mouseX, mouseY);
                return;
            }
            if (m == UiMode.APEX_MAGIC && mouseX >= leftPos + 250 && mouseX <= leftPos + 356
                    && mouseY >= topPos + 156 && mouseY <= topPos + 167) {
                g.renderComponentTooltip(font, multiblockGuideTooltip(menu.stationKind, mbFormed), mouseX, mouseY);
                return;
            }

            // Hover tooltips on Apex Science constellation nodes & Apex Magic Sephirot nodes!
            if (m == UiMode.APEX_SCIENCE) {
                for (int i = 0; i < recipes.size(); i++) {
                    int[] pt = apexSciNodePos(i);
                    if (pt != null && (mouseX - pt[0]) * (mouseX - pt[0]) + (mouseY - pt[1]) * (mouseY - pt[1]) <= 144.0) {
                        renderRecipeNodeTooltip(g, player, recipes.get(i), mbFormed, bpUnlocked, mouseX, mouseY);
                        return;
                    }
                }
            } else if (m == UiMode.APEX_MAGIC) {
                int baseIdx = apexMagPage * SEPH_COORDS.length;
                for (int slot = 0; slot < SEPH_COORDS.length; slot++) {
                    int recIdx = baseIdx + slot;
                    if (recIdx >= recipes.size()) break;
                    int[] pt = apexMagNodePos(slot);
                    if ((mouseX - pt[0]) * (mouseX - pt[0]) + (mouseY - pt[1]) * (mouseY - pt[1]) <= 144.0) {
                        renderRecipeNodeTooltip(g, player, recipes.get(recIdx), mbFormed, bpUnlocked, mouseX, mouseY);
                        return;
                    }
                }
            }

            if (selectedIndex < 0 || selectedIndex >= recipes.size()) return;
            var rec = recipes.get(selectedIndex);

            if (m == UiMode.SCIENCE_BAY || m == UiMode.MAGIC_GRIMOIRE) {
                int idxIng = 0;
                for (var ing : rec.ingredients()) {
                    boolean hit = false;
                    if (m == UiMode.SCIENCE_BAY) {
                        if (idxIng < 4) {
                            int px = leftPos + SCI_PODS[idxIng][0];
                            int py = topPos + SCI_PODS[idxIng][1];
                            hit = Math.abs(mouseX - px) <= 20 && Math.abs(mouseY - py) <= 20;
                        } else if (idxIng < 8) {
                            int sx = leftPos + SCI_EXTRA_X;
                            int sy = topPos + SCI_EXTRA_Y + (idxIng - 4) * SCI_EXTRA_STEP;
                            hit = mouseX >= sx && mouseX <= sx + 34 && mouseY >= sy && mouseY <= sy + 13;
                        }
                    } else if (idxIng < MAG_NODES.length) {
                        int px = leftPos + MAG_NODES[idxIng][0];
                        int py = topPos + MAG_NODES[idxIng][1];
                        hit = Math.abs(mouseX - px) <= 13 && Math.abs(mouseY - py) <= 13;
                    }
                    if (hit) {
                        renderIngredientTooltip(g, player, ing, mouseX, mouseY);
                        return;
                    }
                    idxIng++;
                }
                if (m == UiMode.SCIENCE_BAY) {
                    int dy = topPos + SCI_DOCK_Y;
                    if (mouseY >= dy && mouseY <= dy + 22) {
                        for (int i = 0; i < SCI_DOCK_VISIBLE; i++) {
                            int idx = scrollOffset + i;
                            if (idx >= recipes.size()) break;
                            int cx = leftPos + SCI_DOCK_X + i * SCI_DOCK_STEP;
                            if (mouseX >= cx && mouseX <= cx + SCI_DOCK_W) {
                                renderRecipeNodeTooltip(g, player, recipes.get(idx), mbFormed, bpUnlocked, mouseX, mouseY);
                                return;
                            }
                        }
                    }
                } else {
                    int lx = leftPos + MAG_LIST_X, ly = topPos + MAG_LIST_Y;
                    if (mouseX >= lx && mouseX <= lx + MAG_LIST_W && mouseY >= ly && mouseY <= ly + MAG_VISIBLE_ROWS * MAG_ROW_H) {
                        int idx = scrollOffset + (int) ((mouseY - ly) / MAG_ROW_H);
                        if (idx >= 0 && idx < recipes.size()) {
                            renderRecipeNodeTooltip(g, player, recipes.get(idx), mbFormed, bpUnlocked, mouseX, mouseY);
                            return;
                        }
                    }
                }
            } else if (m == UiMode.APEX_SCIENCE || m == UiMode.APEX_MAGIC) {
                int baseX = m == UiMode.APEX_SCIENCE ? 253 : 251;
                int baseY = m == UiMode.APEX_SCIENCE ? 150 : 168;
                int rowH = m == UiMode.APEX_SCIENCE ? 13 : 12;
                int idxIng = 0;
                for (var ing : rec.ingredients()) {
                    if (idxIng >= 8) break;
                    int sx = leftPos + baseX + (idxIng % 2) * 52;
                    int sy = topPos + baseY + (idxIng / 2) * rowH;
                    if (mouseX >= sx && mouseX <= sx + 50 && mouseY >= sy && mouseY <= sy + rowH) {
                        renderIngredientTooltip(g, player, ing, mouseX, mouseY);
                        return;
                    }
                    idxIng++;
                }
                if (m == UiMode.APEX_SCIENCE) {
                    for (int i = 0; i < SINGULARITIES.length; i++) {
                        int sx = leftPos + 82 + i * 22;
                        int sy = topPos + 24;
                        if (mouseX >= sx && mouseX <= sx + 16 && mouseY >= sy && mouseY <= sy + 16) {
                            Item sItem = ArsenalRegistries.item(SINGULARITIES[i]);
                            if (sItem != null) g.renderTooltip(font, new ItemStack(sItem), mouseX, mouseY);
                            return;
                        }
                    }
                }
            }
        }

        private void renderIngredientTooltip(GuiGraphics g, Player player, ArsenalRecipeRegistry.IngredientCount ing, int mouseX, int mouseY) {
            Item ingItem = ing.resolveItem();
            ItemStack ist = new ItemStack(ingItem, ing.count());
            int owned = countOwned(player, ingItem);
            boolean enough = (player != null && player.isCreative()) || owned >= ing.count();
            String status = enough
                    ? ("§a背包持有: " + owned + " / " + ing.count())
                    : ("§c背包持有: " + owned + " / " + ing.count() + " (材料不足)");
            g.renderComponentTooltip(font, List.of(ist.getHoverName(), Component.literal(status)), mouseX, mouseY);
        }
    }

    public static final class SpatialScreen extends AbstractContainerScreen<SpatialStorageMenu> {
        public SpatialScreen(SpatialStorageMenu menu, Inventory inv, Component title) {
            super(menu, inv, title);
            this.imageWidth = 176;
            this.imageHeight = 224;
            this.inventoryLabelY = this.imageHeight - 96;
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button == 0 && menu.isSpatialCase) {
                for (int p = 0; p < 4; p++) {
                    int tx = leftPos + 96 + p * 18;
                    int ty = topPos + 4;
                    if (mouseX >= tx && mouseX <= tx + 16 && mouseY >= ty && mouseY <= ty + 12) {
                        if (p != menu.page) {
                            playClickSound();
                            PacketDistributor.sendToServer(new ArsenalPayloads.StationAction(BlockPos.ZERO, "spatial_page", "", p));
                        }
                        return true;
                    }
                }
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }

        @Override
        protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
            boolean sc = menu.isSpatialCase;
            boolean babylon = menu.isBabylonVault;
            RenderSystem.enableBlend();
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

            if (babylon) {
                // Dedicated Imperial Uruk Gold-and-Obsidian Spatial Treasury Panel for Gate of Babylon!
                drawChamferPanel(g, leftPos, topPos, 176, 224, 6, 0xF2140E06, 0xFFFFD24A, 0xFFFFF0A8);
                drawChamferPanel(g, leftPos + 3, topPos + 3, 170, 218, 4, 0xCC1B1207, 0xAA9E6E1C, 0xFFE6B84C);
                // Subtle golden ripple crown lines behind header
                g.fill(leftPos + 7, topPos + 15, leftPos + 169, topPos + 16, 0xAAFFD24A);
                g.fill(leftPos + 7, topPos + 127, leftPos + 169, topPos + 128, 0x88D49E32);
            } else {
                g.blit(sc ? UI_SPATIAL_CASE : UI_DIMENSION_POCKET, leftPos, topPos, 176, 224, 0, 0, 352, 448, 352, 448);
            }

            int accent = sc ? 0xFF7AF4FF : (babylon ? 0xFFFFD858 : 0xFFE29CFF);
            if (sc) {
                for (int p = 0; p < 4; p++) {
                    int tx = leftPos + 96 + p * 18;
                    int ty = topPos + 4;
                    boolean active = (p == menu.page);
                    boolean hov = mouseX >= tx && mouseX <= tx + 16 && mouseY >= ty && mouseY <= ty + 12;
                    int fill = active ? 0xCC1A607D : (hov ? 0x99123A4E : 0x770B1824);
                    int bCol = active ? accent : 0x663CE8FF;
                    g.fill(tx, ty, tx + 16, ty + 12, fill);
                    g.fill(tx, ty, tx + 16, ty + 1, bCol);
                    g.fill(tx, ty + 11, tx + 16, ty + 12, bCol);
                    g.drawString(font, "P" + (p + 1), tx + 3, ty + 2, active ? 0xFFFFFFFF : 0xFF9AC4D8, false);
                }
            } else if (babylon) {
                String badge = "URUK VAULT";
                g.pose().pushPose();
                g.pose().translate(leftPos + 168, topPos + 7, 0);
                g.pose().scale(0.75f, 0.75f, 1.0f);
                g.drawString(font, badge, -font.width(badge), 0, 0xCCFFD664, false);
                g.pose().popPose();
            }

            // Use translucent inlaid slot cells on Dimension Pocket so golden filigree corners remain visible!
            int frameCol = sc ? 0x663A6888 : (babylon ? 0x99D8A234 : 0x409E7638);
            int innerCol = sc ? 0x99060E18 : (babylon ? 0xBB100B04 : 0x6E120A1E);
            for (int row = 0; row < 6; row++) {
                for (int col = 0; col < 9; col++) {
                    int sx = leftPos + 7 + col * 18;
                    int sy = topPos + 17 + row * 18;
                    boolean outerCorner = !sc && !babylon && ((row == 0 || row == 5) && (col == 0 || col == 8));
                    if (outerCorner) {
                        g.fill(sx + 1, sy + 1, sx + 17, sy + 17, frameCol);
                        g.fill(sx + 2, sy + 2, sx + 16, sy + 16, innerCol);
                    } else {
                        g.fill(sx, sy, sx + 18, sy + 18, frameCol);
                        g.fill(sx + 1, sy + 1, sx + 17, sy + 17, innerCol);
                    }
                }
            }

            int invY = topPos + 139;
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    int sx = leftPos + 7 + col * 18;
                    int sy = invY + row * 18;
                    g.fill(sx, sy, sx + 18, sy + 18, frameCol);
                    g.fill(sx + 1, sy + 1, sx + 17, sy + 17, innerCol);
                }
            }
            int hotbarFrame = sc ? 0x774C88AA : (babylon ? 0xCCFFE066 : 0x66C89844);
            for (int col = 0; col < 9; col++) {
                int sx = leftPos + 7 + col * 18;
                int sy = invY + 58;
                g.fill(sx, sy, sx + 18, sy + 18, hotbarFrame);
                g.fill(sx + 1, sy + 1, sx + 17, sy + 17, innerCol);
            }
        }

        @Override
        protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
            boolean sc = menu.isSpatialCase;
            boolean babylon = menu.isBabylonVault;
            int titleCol = sc ? 0xFFEAF8FF : (babylon ? 0xFFFFE684 : 0xFFFFEEC8);
            int invCol = sc ? 0xFFB0CAE0 : (babylon ? 0xFFE6C878 : 0xFFE2CFA8);
            g.drawString(font, title, 8, 5, titleCol, false);
            g.drawString(font, playerInventoryTitle, 8, inventoryLabelY, invCol, false);
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            super.render(g, mouseX, mouseY, partialTick);
            renderTooltip(g, mouseX, mouseY);
        }
    }
}
