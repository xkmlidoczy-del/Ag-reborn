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
import cn.academy.port.client.ArsenalHudFontBridge;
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
 * Bespoke Art-Backed + GPU SDF Anti-Aliased Interactive UIs 2.0 for Arsenal-999:
 * 1. {@link StationScreen} with 5 bespoke layouts upgraded with {@link ArsenalUiSdfRenderer} & {@link ArsenalHudFontBridge}:
 *    - Science CAD Bay — anti-aliased SDF chamfer cards, laser scan arc, smooth TrueType typography & 360° 3D turntable
 *    - Magic Open Grimoire x Brass Astrolabe — smooth radial seal progress arc, glowing brass node rings & crisp serif/CJK labels
 *    - Apex Science Orbital Constellation Star-Map — subpixel anti-aliased orbital rings, glowing energy beams, r=13.5 constellation discs
 *    - Apex Magic Kabbalah Tree of Life — smooth glowing 22-Path energy conduits & r=13.5 Sephirot medallions (zero icon overflow)
 *    - Phase-999 Retro-Cyber Gacha Arcade — true 3D specular acrylic gacha capsule spheres, SDF neon dome ring & crisp CRT typography
 * 2. {@link SpatialScreen}:
 *    - Tactical Hard-Shell Briefcase (Spatial Case 4-Page 216 slots)
 *    - Fourth-Dimensional Cosmic Velvet Pouch (Dimension Pocket 54 slots with preserved golden filigree corners)
 *    - Gate of Babylon Imperial Golden Ripple Treasury (54-slot Uruk gold-and-obsidian spatial vault with animated golden ripple mandala)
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

    /** Classic AcademyCraft TechUI clean 1px-hairline panel. */
    private static void drawChamferPanel(GuiGraphics g, int x, int y, int w, int h, int cut, int fillCol, int borderCol, int accentCol) {
        ArsenalUiSdfRenderer.drawHoloCard(g, x, y, w, h, Math.min(2.0f, cut), 0.0f, 0.95f, fillCol, borderCol != 0 ? borderCol : accentCol);
    }

    /** Anti-aliased GPU SDF beam/line with optional traveling energy pulse. */
    private static void drawSmoothLine(GuiGraphics g, float x0, float y0, float x1, float y1, float halfW, float pulseFrac, int col, int accentCol) {
        ArsenalUiSdfRenderer.drawSmoothBeam(g, x0, y0, x1, y1, halfW, pulseFrac, col, accentCol);
    }

    /** Anti-aliased GPU SDF circle outline. */
    private static void drawSmoothCircle(GuiGraphics g, float cx, float cy, float r, float thickness, int col) {
        ArsenalUiSdfRenderer.drawRing(g, cx, cy, Math.max(0.0f, r - thickness), r, col, col);
    }

    /** Anti-aliased GPU SDF filled medallion disc with glowing rim. */
    private static void drawMedallionNode(GuiGraphics g, float cx, float cy, float r, int fillCol, int rimCol) {
        ArsenalUiSdfRenderer.drawRing(g, cx, cy, 0.0f, r, fillCol, rimCol);
        ArsenalUiSdfRenderer.drawRing(g, cx, cy, Math.max(0.0f, r - 1.35f), r, rimCol, 0xFFFFFFFF);
    }

    private static void drawPulseMote(GuiGraphics g, float x, float y, int coreCol, int haloCol) {
        ArsenalUiSdfRenderer.drawRing(g, x, y, 0.0f, 3.2f, haloCol, coreCol);
        ArsenalUiSdfRenderer.drawRing(g, x, y, 0.0f, 1.6f, coreCol, 0xFFFFFFFF);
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

    /** Exact survival multiblock construction guide tooltip for Tier-III and Tier-IV facilities. */
    public static List<Component> multiblockGuideTooltip(FacilityKind kind, boolean formed) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal(formed ? "§a[v] 多方块基座与联动状态：已就绪" : "§c[x] 多方块基座未成型（生存建造指引）"));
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

        // Science CAD Bay measured coords (384x256)
        private static final int SCI_CHAMBER_X = 192, SCI_CHAMBER_Y = 114, SCI_CHAMBER_R = 47;
        private static final int[][] SCI_PODS = {{84, 72}, {84, 155}, {300, 72}, {300, 155}};
        private static final int SCI_EXTRA_X = 330, SCI_EXTRA_Y = 133, SCI_EXTRA_STEP = 15;
        private static final int SCI_DOCK_VISIBLE = 8;
        private static final int SCI_DOCK_X = 77, SCI_DOCK_Y = 204, SCI_DOCK_STEP = 29, SCI_DOCK_W = 25;
        private static final int SCI_LAUNCH_X = 142, SCI_LAUNCH_Y = 175, SCI_LAUNCH_W = 100, SCI_LAUNCH_H = 18;
        private static final int SCI_BUILD_X = 20, SCI_BUILD_Y = 206, SCI_BUILD_W = 38, SCI_BUILD_H = 18;

        // Magic Grimoire & Astrolabe measured coords (384x256)
        private static final int MAG_VISIBLE_ROWS = 7;
        private static final int MAG_LIST_X = 40, MAG_LIST_Y = 48, MAG_LIST_W = 112, MAG_ROW_H = 22;
        private static final int MAG_CHAMBER_X = 275, MAG_CHAMBER_Y = 126, MAG_CHAMBER_R = 32;
        private static final int[][] MAG_NODES = {
                {228, 76}, {322, 76}, {228, 176}, {322, 176},
                {205, 126}, {345, 126}, {275, 62}, {275, 168}
        };
        private static final int MAG_SEAL_X = 275, MAG_SEAL_Y = 204, MAG_SEAL_R = 18;
        private static final int MAG_BUILD_X = 40, MAG_BUILD_Y = 207, MAG_BUILD_W = 46, MAG_BUILD_H = 16;

        // Apex Science Orbital Star-Map measured coords (384x256) — node radius enlarged to 13.5 so 16x16 icons never clip!
        private static final int AP_SCI_ORBIT_X = 119, AP_SCI_ORBIT_Y = 135;
        private static final float APEX_NODE_R = 13.5f;
        private static final double APEX_NODE_HIT_R2 = 15.0 * 15.0;
        private static final int AP_SCI_OUTER_PER_PAGE = 10;
        private static final int AP_SCI_CHAMBER_X = 303, AP_SCI_CHAMBER_Y = 75, AP_SCI_CHAMBER_R = 40;
        private static final int AP_SCI_LAUNCH_X = 254, AP_SCI_LAUNCH_Y = 206, AP_SCI_LAUNCH_W = 102, AP_SCI_LAUNCH_H = 17;
        private static final int AP_SCI_BUILD_X = 20, AP_SCI_BUILD_Y = 216, AP_SCI_BUILD_W = 44, AP_SCI_BUILD_H = 16;
        private static final String[] SINGULARITIES = {
                "aim_singularity_em", "aim_singularity_vector", "aim_singularity_dm",
                "aim_singularity_thermo", "aim_singularity_imag", "aim_singularity_tree"
        };

        // Apex Magic Kabbalah Tree measured coords (384x256)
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

        // Gacha Arcade measured coords (384x256)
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
            return dx * dx + dy * dy <= 92 * 92;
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

        private int[] apexSciNodePos(int idx) {
            List<Integer> inner = apexSciInnerIndices();
            int cx = leftPos + AP_SCI_ORBIT_X;
            int cy = topPos + AP_SCI_ORBIT_Y;
            int inPos = inner.indexOf(idx);
            if (inPos >= 0) {
                double ang = (2.0 * Math.PI * inPos) / Math.max(1, inner.size()) + (orbitAnimSeconds * 0.20) - Math.PI * 0.5;
                return new int[]{cx + (int) Math.round(Math.cos(ang) * 38.0), cy + (int) Math.round(Math.sin(ang) * 38.0)};
            }
            List<Integer> outer = apexSciOuterIndices();
            int outGlobal = outer.indexOf(idx);
            if (outGlobal < 0) return null;
            int pageStart = apexOuterPage * AP_SCI_OUTER_PER_PAGE;
            int pageCount = Math.min(AP_SCI_OUTER_PER_PAGE, Math.max(0, outer.size() - pageStart));
            if (outGlobal < pageStart || outGlobal >= pageStart + pageCount) return null;
            int localPos = outGlobal - pageStart;
            double ang = (2.0 * Math.PI * localPos) / Math.max(1, pageCount) - (orbitAnimSeconds * 0.13) - Math.PI * 0.5;
            return new int[]{cx + (int) Math.round(Math.cos(ang) * 73.0), cy + (int) Math.round(Math.sin(ang) * 73.0)};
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
                        if (pt != null && (mouseX - pt[0]) * (mouseX - pt[0]) + (mouseY - pt[1]) * (mouseY - pt[1]) <= APEX_NODE_HIT_R2) {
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
                        if ((mouseX - pt[0]) * (mouseX - pt[0]) + (mouseY - pt[1]) * (mouseY - pt[1]) <= APEX_NODE_HIT_R2) {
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

            ArsenalHudFontBridge.draw(g, title.getString(), leftPos + 22, topPos + 17.5f, 10.6f, 0xFF9CF2FF, true, true);

            int chX = leftPos + SCI_CHAMBER_X;
            int chY = topPos + SCI_CHAMBER_Y;
            // Subtle anti-aliased holographic chamber ring + sweeping laser chord
            drawSmoothCircle(g, chX, chY, 44.5f, 1.1f, 0x5548ECFF);
            float scanT = ((ms % 2600L) / 2600.0f);
            float scanY = chY - 37.0f + 74.0f * scanT;
            float halfChord = (float) Math.sqrt(Math.max(0.0, 41.5 * 41.5 - (scanY - chY) * (scanY - chY)));
            if (halfChord > 6.0f) {
                drawSmoothLine(g, chX - halfChord, scanY, chX + halfChord, scanY, 1.4f, -1.0f, 0x8858F0FF, 0xFFE8FFFF);
            }

            if (selectedIndex >= 0 && selectedIndex < recipes.size()) {
                var rec = recipes.get(selectedIndex);
                Item outItem = ArsenalRegistries.item(rec.outputId());
                if (outItem != null) {
                    ItemStack outStack = new ItemStack(outItem, rec.outputCount());
                    ArsenalSpec sp = ArsenalCatalog.get(rec.outputId());
                    String nameStr = outStack.getHoverName().getString();
                    String mkStr = sp != null ? ("MK-" + tierRoman(sp.tier().level) + " · " + trackShort(sp.track())) : "MK-I";
                    float wName = ArsenalHudFontBridge.width(nameStr, 10.2f, true);
                    float wMk = ArsenalHudFontBridge.width("  " + mkStr, 9.6f, true);
                    float hw = wName + wMk;

                    ArsenalUiSdfRenderer.drawHoloCard(g, chX - hw * 0.5f - 7.0f, topPos + 23.0f, hw + 14.0f, 14.5f,
                            3.0f, -2.5f, 1.0f, 0xCC061828, 0xBB42EAFF);
                    ArsenalHudFontBridge.draw(g, nameStr, chX - hw * 0.5f, topPos + 25.0f, 10.2f, 0xFFFFFFFF, true, true);
                    ArsenalHudFontBridge.draw(g, "  " + mkStr, chX - hw * 0.5f + wName, topPos + 25.3f, 9.6f,
                            tierAccentColor(sp != null ? sp.tier().level : 1), true, true);

                    float sc = 68.0f * previewZoom;
                    renderInteractive3dModel(g, outStack, chX, chY + 2, sc, previewYaw, previewPitch);

                    if (dragging3d) {
                        ArsenalHudFontBridge.drawCentered(g, "360° 旋转检视中", chX, chY + 37.0f, 9.2f, 0xDD9AF4FF, false, true);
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
                        drawSmoothCircle(g, px, py - 3.0f, 14.0f, 1.15f, enough ? 0x8848F2B0 : 0x88FF5270);
                        g.renderItem(ist, px - 8, py - 11);
                        float cw = ArsenalHudFontBridge.width(cntStr, 9.0f, true);
                        ArsenalUiSdfRenderer.drawHoloCard(g, px - cw * 0.5f - 4.0f, py + 6.5f, cw + 8.0f, 11.0f,
                                2.0f, 0.0f, 0.85f, enough ? 0xD80A2A24 : 0xD834101A, enough ? 0xAA48F2B0 : 0xAAFF5270);
                        ArsenalHudFontBridge.drawCentered(g, cntStr, px, py + 7.2f, 9.0f,
                                enough ? 0xFF6CFFB8 : 0xFFFF728A, true, false);

                        float pulseFrac = ((ms + idxIng * 420L) % 1600L) / 1600.0f;
                        float startX = idxIng < 2 ? (px + 24.0f) : (px - 24.0f);
                        float endX = idxIng < 2 ? (chX - 48.0f) : (chX + 48.0f);
                        float endY = chY + (idxIng % 2 == 0 ? -12.0f : 12.0f);
                        drawSmoothLine(g, startX, py, endX, endY, 1.5f, pulseFrac,
                                enough ? 0x553CE8FF : 0x55FF3858, enough ? 0xFF98FFFF : 0xFFFF889C);
                    } else if (idxIng < 8) {
                        int sx = leftPos + SCI_EXTRA_X;
                        int sy = topPos + SCI_EXTRA_Y + (idxIng - 4) * SCI_EXTRA_STEP;
                        ArsenalUiSdfRenderer.drawHoloCard(g, sx, sy, 36.0f, 13.5f, 2.0f, 0.0f, 0.9f,
                                enough ? 0xCC092622 : 0xCC321018, enough ? 0xBB3CE89A : 0xBBFF4868);
                        g.pose().pushPose();
                        g.pose().translate(sx + 2, sy + 0.8f, 0);
                        g.pose().scale(0.75f, 0.75f, 1.0f);
                        g.renderItem(ist, 0, 0);
                        g.pose().popPose();
                        String shortCnt = ArsenalHudFontBridge.ellipsize(cntStr, 8.2f, 20.0f, true);
                        ArsenalHudFontBridge.draw(g, shortCnt, sx + 14.5f, sy + 2.2f, 8.2f,
                                enough ? 0xFF6CFFB8 : 0xFFFF728A, true, false);
                    }
                    idxIng++;
                }
            }

            int tx = leftPos + 339, ty = topPos + 30;
            ArsenalHudFontBridge.draw(g, "IF", tx + 3.0f, ty - 1.0f, 9.2f, 0xFF72EEFF, true, true);
            float ifFrac = menu.stationKind.usesIfEnergy ? Mth.clamp(ifPermyriad / 10000.0f, 0f, 1f) : 1.0f;
            int segs = 11;
            int lit = Math.round(segs * ifFrac);
            for (int s = 0; s < segs; s++) {
                int sy = ty + 62 - s * 5;
                boolean on = s < lit;
                int col = on ? (s >= 8 ? 0xFF8CFFFF : 0xFF34D8F8) : 0xFF102434;
                g.fill(tx + 2, sy, tx + 14, sy + 3, col);
            }
            ArsenalHudFontBridge.draw(g, mbFormed ? "§a[+]基座" : "§c[!]缺基", leftPos + 331, topPos + 106.5f, 9.0f, 0xFFFFFFFF, true, true);
            if (selectedIndex >= 0 && selectedIndex < recipes.size() && recipes.get(selectedIndex).requiresBlueprint()) {
                ArsenalHudFontBridge.draw(g, bpUnlocked ? "§b[+]蓝图" : "§e[!]需芯", leftPos + 331, topPos + 118.5f, 9.0f, 0xFFFFFFFF, true, true);
            }

            int lx = leftPos + SCI_LAUNCH_X, ly = topPos + SCI_LAUNCH_Y;
            boolean canStart = canStartSelected(player);
            boolean launchHov = mouseX >= lx && mouseX <= lx + SCI_LAUNCH_W && mouseY >= ly && mouseY <= ly + SCI_LAUNCH_H;
            int fill = prog > 0 ? 0xDD0E485C : (!canStart ? 0xBB141C26 : (launchHov ? 0xEE186B8A : 0xDD0D3E54));
            int border = prog > 0 ? 0xFF7CF8FF : (!canStart ? 0x88485A6C : (launchHov ? 0xFFA6FFFF : 0xFF3CE8FF));
            drawChamferPanel(g, lx, ly, SCI_LAUNCH_W, SCI_LAUNCH_H, 4, fill, border, border);
            if (prog > 0) {
                float pf = Mth.clamp(prog / (float) total, 0f, 1f);
                ArsenalUiSdfRenderer.drawHoloGauge(g, lx + 4, ly + SCI_LAUNCH_H - 4.0f, SCI_LAUNCH_W - 8, 2.5f,
                        1.0f, 0.0f, 0.0f, pf, 0xFF3CE8FF, 0xFFB8FFFF);
            }
            String btnLbl = prog > 0 ? String.format("激光打印 %d%%", Math.round(100f * prog / total)) : "启动 3D 打印";
            ArsenalHudFontBridge.drawCentered(g, btnLbl, lx + SCI_LAUNCH_W * 0.5f, ly + 3.8f, 10.0f,
                    (canStart || prog > 0) ? 0xFFFFFFFF : 0xFF8296A8, true, true);

            // 8 Dock Slots aligned symmetrically inside x=64..320 bottom tray
            int dy = topPos + SCI_DOCK_Y;
            boolean canPrev = scrollOffset > 0;
            boolean canNext = scrollOffset + SCI_DOCK_VISIBLE < recipes.size();
            ArsenalHudFontBridge.drawCentered(g, "‹", leftPos + 69.0f, dy + 4.5f, 12.0f, canPrev ? 0xFF7CF4FF : 0xFF365062, true, false);
            ArsenalHudFontBridge.drawCentered(g, "›", leftPos + 314.5f, dy + 4.5f, 12.0f, canNext ? 0xFF7CF4FF : 0xFF365062, true, false);

            for (int i = 0; i < SCI_DOCK_VISIBLE; i++) {
                int idx = scrollOffset + i;
                if (idx >= recipes.size()) break;
                var rec = recipes.get(idx);
                int cx = leftPos + SCI_DOCK_X + i * SCI_DOCK_STEP;
                boolean sel = (idx == selectedIndex);
                boolean hov = mouseX >= cx && mouseX <= cx + SCI_DOCK_W && mouseY >= dy && mouseY <= dy + 22;
                ArsenalSpec sp = ArsenalCatalog.get(rec.outputId());
                int tCol = tierAccentColor(sp != null ? sp.tier().level : 1);

                ArsenalUiSdfRenderer.drawHoloCard(g, cx, dy, SCI_DOCK_W, 22.0f, 2.5f, 0.0f, sel ? 1.35f : 0.9f,
                        sel ? 0xDD185A78 : (hov ? 0xAA123B52 : 0x77081724), sel ? 0xFF98FFFF : tCol);
                Item outItem = ArsenalRegistries.item(rec.outputId());
                if (outItem != null) {
                    g.renderItem(new ItemStack(outItem), cx + 4, dy + 3);
                }
            }

            if (player != null && player.isCreative()) {
                int bx = leftPos + SCI_BUILD_X, by = topPos + SCI_BUILD_Y;
                boolean bh = mouseX >= bx && mouseX <= bx + SCI_BUILD_W && mouseY >= by && mouseY <= by + SCI_BUILD_H;
                drawChamferPanel(g, bx, by, SCI_BUILD_W, SCI_BUILD_H, 3, bh ? 0xDD1A5E7A : 0xBB0D3044, 0xFF3CE8FF, 0xFF7CF4FF);
                ArsenalHudFontBridge.drawCentered(g, "基座", bx + SCI_BUILD_W * 0.5f, by + 3.8f, 9.6f, 0xFFE6FAFF, true, true);
            }
        }

        private void renderMagicGrimoire(GuiGraphics g, Player player, long ms, int mouseX, int mouseY) {
            g.blit(UI_MAGIC_GRIMOIRE, leftPos, topPos, 384, 256, 0, 0, 768, 512, 768, 512);

            int prog = menu.data.get(0);
            int total = Math.max(1, menu.data.get(1));
            boolean mbFormed = menu.data.get(3) == 1;

            int lx = leftPos + MAG_LIST_X;
            ArsenalHudFontBridge.drawCentered(g, title.getString(), lx + MAG_LIST_W * 0.5f, topPos + 28.5f, 10.4f, 0xFF381E10, true, false);
            g.fill(lx + 8, topPos + 42, lx + MAG_LIST_W - 8, topPos + 43, 0x888C6230);

            for (int row = 0; row < MAG_VISIBLE_ROWS; row++) {
                int idx = scrollOffset + row;
                if (idx >= recipes.size()) break;
                var rec = recipes.get(idx);
                int ry = topPos + MAG_LIST_Y + row * MAG_ROW_H;
                boolean sel = (idx == selectedIndex);
                boolean hov = mouseX >= lx && mouseX <= lx + MAG_LIST_W && mouseY >= ry && mouseY <= ry + 20;

                if (sel) {
                    ArsenalUiSdfRenderer.drawHoloCard(g, lx, ry, MAG_LIST_W, 20.0f, 2.5f, 0.0f, 1.0f, 0x4CA06824, 0xCC9E1E28);
                } else if (hov) {
                    g.fill(lx, ry, lx + MAG_LIST_W, ry + 20, 0x26885A24);
                }
                Item outItem = ArsenalRegistries.item(rec.outputId());
                if (outItem != null) {
                    ItemStack st = new ItemStack(outItem);
                    g.renderItem(st, lx + 4, ry + 2);
                    ArsenalSpec sp = ArsenalCatalog.get(rec.outputId());
                    String roman = sp != null ? tierRoman(sp.tier().level) : "I";
                    float romanW = ArsenalHudFontBridge.width(roman, 9.2f, true);
                    String rawName = st.getHoverName().getString();
                    String shownName = ArsenalHudFontBridge.ellipsize(rawName, 9.5f, MAG_LIST_W - 28.0f - romanW, sel);
                    ArsenalHudFontBridge.draw(g, shownName, lx + 23.0f, ry + 4.8f, 9.5f, sel ? 0xFF240F08 : 0xFF4A2E1B, sel, false);
                    ArsenalHudFontBridge.draw(g, roman, lx + MAG_LIST_W - romanW - 3.5f, ry + 5.0f, 9.2f,
                            tierSepiaColor(sp != null ? sp.tier().level : 1), true, false);
                }
            }

            int curPage = (scrollOffset / MAG_VISIBLE_ROWS) + 1;
            int totalPages = Math.max(1, (recipes.size() + MAG_VISIBLE_ROWS - 1) / MAG_VISIBLE_ROWS);
            String pgStr = curPage + "/" + totalPages;
            ArsenalHudFontBridge.drawCentered(g, "‹", leftPos + 100.0f, topPos + 209.0f, 11.5f, scrollOffset > 0 ? 0xFF5A2A14 : 0x889C8468, true, false);
            ArsenalHudFontBridge.drawCentered(g, pgStr, leftPos + 122.0f, topPos + 210.0f, 9.4f, 0xFF4A2E1B, true, false);
            ArsenalHudFontBridge.drawCentered(g, "›", leftPos + 142.0f, topPos + 209.0f, 11.5f, scrollOffset + MAG_VISIBLE_ROWS < recipes.size() ? 0xFF5A2A14 : 0x889C8468, true, false);

            if (player != null && player.isCreative()) {
                int bx = leftPos + MAG_BUILD_X, by = topPos + MAG_BUILD_Y;
                boolean bh = mouseX >= bx && mouseX <= bx + MAG_BUILD_W && mouseY >= by && mouseY <= by + MAG_BUILD_H;
                ArsenalUiSdfRenderer.drawHoloCard(g, bx, by, MAG_BUILD_W, MAG_BUILD_H, 2.5f, 0.0f, 1.0f,
                        bh ? 0x52884418 : 0x30683818, 0xAA7A441C);
                ArsenalHudFontBridge.drawCentered(g, "布设圣坛", bx + MAG_BUILD_W * 0.5f, by + 2.8f, 9.2f, 0xFF4A2210, true, false);
            }

            int cx = leftPos + MAG_CHAMBER_X;
            int cy = topPos + MAG_CHAMBER_Y;
            drawSmoothCircle(g, cx, cy, 34.0f, 1.2f, 0x66FFD66B);

            if (selectedIndex >= 0 && selectedIndex < recipes.size()) {
                var rec = recipes.get(selectedIndex);
                Item outItem = ArsenalRegistries.item(rec.outputId());
                if (outItem != null) {
                    ItemStack outStack = new ItemStack(outItem, rec.outputCount());
                    ArsenalSpec sp = ArsenalCatalog.get(rec.outputId());
                    String nameStr = outStack.getHoverName().getString();
                    String metaStr = "MK-" + tierRoman(sp != null ? sp.tier().level : 1) + (mbFormed ? " · §a圣坛就绪" : " · §c缺圣坛基座");
                    ArsenalHudFontBridge.drawCentered(g, nameStr, cx, topPos + 19.5f, 10.4f, 0xFFFFE694, true, true);
                    ArsenalHudFontBridge.drawCentered(g, metaStr, cx, topPos + 30.0f, 9.0f, 0xFFD8BE8C, false, true);

                    float sc = 52.0f * previewZoom;
                    renderInteractive3dModel(g, outStack, cx, cy + 1, sc, previewYaw, previewPitch);

                    if (dragging3d) {
                        ArsenalHudFontBridge.drawCentered(g, "360° 端详中", cx, cy + 28.0f, 9.0f, 0xDDFFE28A, false, true);
                    }
                }

                // Up to 8 Orbital Brass Medallion Star-Nodes with Smooth Starlight Conduits
                int idxIng = 0;
                for (var ing : rec.ingredients()) {
                    if (idxIng >= MAG_NODES.length) break;
                    int nx = leftPos + MAG_NODES[idxIng][0];
                    int ny = topPos + MAG_NODES[idxIng][1];
                    Item ingItem = ing.resolveItem();
                    ItemStack ist = new ItemStack(ingItem, 1);
                    int owned = countOwned(player, ingItem);
                    boolean enough = (player != null && player.isCreative()) || owned >= ing.count();

                    float f = ((ms + idxIng * 480L) % 1800L) / 1800.0f;
                    drawSmoothLine(g, nx, ny, cx, cy, 1.3f, f,
                            enough ? 0x44E6B84C : 0x44FF4E68, enough ? 0xFFFFF0A8 : 0xFFFF889C);
                    drawMedallionNode(g, nx, ny, 12.5f,
                            enough ? 0xDD1C1428 : 0xDD321018, enough ? 0xFFE6B84C : 0xFFFF5268);
                    g.renderItem(ist, nx - 8, ny - 8);

                    String cntStr = (player != null && player.isCreative()) ? ("×" + ing.count()) : (owned + "/" + ing.count());
                    float cw = ArsenalHudFontBridge.width(cntStr, 8.8f, true);
                    ArsenalUiSdfRenderer.drawHoloCard(g, nx - cw * 0.5f - 3.5f, ny + 12.0f, cw + 7.0f, 10.5f,
                            2.0f, 0.0f, 0.8f, 0xD8120A18, enough ? 0xAAFFD86B : 0xAAFF5872);
                    ArsenalHudFontBridge.drawCentered(g, cntStr, nx, ny + 12.5f, 8.8f,
                            enough ? 0xFFFFDF7A : 0xFFFF687C, true, false);
                    idxIng++;
                }
            }

            int sx = leftPos + MAG_SEAL_X, sy = topPos + MAG_SEAL_Y;
            boolean canStart = canStartSelected(player);
            boolean sealHov = (mouseX - sx) * (mouseX - sx) + (mouseY - sy) * (mouseY - sy) <= MAG_SEAL_R * MAG_SEAL_R;
            ArsenalUiSdfRenderer.drawRing(g, sx, sy, 0.0f, MAG_SEAL_R,
                    sealHov && canStart ? 0x55FFD866 : 0x22180C12, canStart ? 0xCCFFD86B : 0x6688685C);
            if (prog > 0) {
                float pf = Mth.clamp(prog / (float) total, 0f, 1f);
                ArsenalUiSdfRenderer.drawArc(g, sx, sy, MAG_SEAL_R - 1.5f, MAG_SEAL_R + 1.5f,
                        (float) (-Math.PI * 0.5), (float) (Math.PI * 2.0 * pf), 0xFFFFE884, 0xFFFFFFFF);
            }
            String sealLbl = prog > 0 ? String.format("%d%%", Math.round(100f * prog / total)) : "启印";
            ArsenalHudFontBridge.drawCentered(g, sealLbl, sx, sy - 5.2f, 10.0f,
                    (canStart || prog > 0) ? 0xFFFFF4CC : 0xFFA8847C, true, true);
        }

        // ==================== APEX SCIENCE: ORBITAL CONSTELLATION STAR-MAP ====================
        private void renderApexScience(GuiGraphics g, Player player, long ms, int mouseX, int mouseY) {
            g.blit(UI_APEX_SCIENCE, leftPos, topPos, 384, 256, 0, 0, 768, 512, 768, 512);

            int prog = menu.data.get(0);
            int total = Math.max(1, menu.data.get(1));
            int ifPermyriad = menu.data.get(2);
            boolean mbFormed = menu.data.get(3) == 1;
            boolean bpUnlocked = menu.data.get(4) == 1;

            ArsenalHudFontBridge.draw(g, title.getString(), leftPos + 20, topPos + 17.5f, 10.4f, 0xFF9CF2FF, true, true);

            // Top row of 6 AIM Singularities status bar
            for (int i = 0; i < SINGULARITIES.length; i++) {
                int sx = leftPos + 82 + i * 22;
                int sy = topPos + 24;
                Item sItem = ArsenalRegistries.item(SINGULARITIES[i]);
                if (sItem != null) {
                    boolean has = (player != null && player.isCreative()) || countOwned(player, sItem) > 0;
                    ArsenalUiSdfRenderer.drawHoloCard(g, sx - 1.5f, sy - 1.5f, 19.0f, 19.0f, 3.0f, 0.0f, 0.95f,
                            has ? 0x88103E32 : 0x8838121C, has ? 0xCC52F5A8 : 0xCCFF4868);
                    g.renderItem(new ItemStack(sItem), sx, sy);
                    ArsenalUiSdfRenderer.drawRing(g, sx + 14.5f, sy + 14.5f, 0.0f, 2.3f,
                            has ? 0xFF56F5A8 : 0xFFFF4868, 0xFFFFFFFF);
                }
            }

            // Concentric anti-aliased SDF orbital rings in left star-chart canvas
            int ox = leftPos + AP_SCI_ORBIT_X;
            int oy = topPos + AP_SCI_ORBIT_Y;
            drawSmoothCircle(g, ox, oy, 38.0f, 1.15f, 0x773CE8FF);
            drawSmoothCircle(g, ox, oy, 73.0f, 1.15f, 0x553CE8FF);
            drawMedallionNode(g, ox, oy, 13.0f, 0xDD0D364A, 0xFF7CF4FF);
            String ifPct = (ifPermyriad / 100) + "%";
            ArsenalHudFontBridge.drawCentered(g, ifPct, ox, oy - 4.8f, 8.8f, 0xFFA6FAFF, true, true);

            // Non-overlapping r=13.5 Constellation Medallion Nodes (16x16 icons sit completely inside!)
            for (int i = 0; i < recipes.size(); i++) {
                int[] pt = apexSciNodePos(i);
                if (pt == null) continue;
                var rec = recipes.get(i);
                boolean craftable = canCraftRecipe(player, rec, mbFormed, bpUnlocked);
                boolean sel = (i == selectedIndex);
                boolean hov = (mouseX - pt[0]) * (mouseX - pt[0]) + (mouseY - pt[1]) * (mouseY - pt[1]) <= APEX_NODE_HIT_R2;

                if (sel) {
                    float f = (ms % 1200L) / 1200.0f;
                    drawSmoothLine(g, pt[0], pt[1], ox, oy, 2.2f, f, 0xBB56EEFF, 0xFFFFFFFF);
                }

                int fillCol = sel ? 0xF01A6486 : (hov ? 0xE012425C : 0xD4091E30);
                int rimCol = sel ? (((ms / 260) % 2 == 0) ? 0xFFFFFFFF : 0xFF8CFFFF)
                        : (craftable ? 0xFF42F09C : 0xFFFF4C6A);
                drawMedallionNode(g, pt[0], pt[1], APEX_NODE_R, fillCol, rimCol);
                Item outItem = ArsenalRegistries.item(rec.outputId());
                if (outItem != null) {
                    g.renderItem(new ItemStack(outItem), pt[0] - 8, pt[1] - 8);
                }
            }

            // Outer Orbit Page Selector Pill
            int totPages = apexSciTotalOuterPages();
            if (totPages > 1) {
                int py = topPos + 216;
                drawChamferPanel(g, leftPos + 76, py, 100, 15, 3, 0xDD081D2C, 0xBB3CE8FF, 0xFF8CF8FF);
                String pgLbl = "星环 " + (apexOuterPage + 1) + "/" + totPages;
                ArsenalHudFontBridge.drawCentered(g, "◀", leftPos + 86.0f, py + 2.5f, 9.0f, 0xFF7CF4FF, true, false);
                ArsenalHudFontBridge.drawCentered(g, pgLbl, leftPos + 126.0f, py + 2.6f, 9.2f, 0xFFE6FAFF, true, true);
                ArsenalHudFontBridge.drawCentered(g, "▶", leftPos + 166.0f, py + 2.5f, 9.0f, 0xFF7CF4FF, true, false);
            }

            // Right Telemetry Column
            int chX = leftPos + AP_SCI_CHAMBER_X;
            int chY = topPos + AP_SCI_CHAMBER_Y;
            drawSmoothCircle(g, chX, chY, 37.5f, 1.05f, 0x5548ECFF);
            if (selectedIndex >= 0 && selectedIndex < recipes.size()) {
                var rec = recipes.get(selectedIndex);
                Item outItem = ArsenalRegistries.item(rec.outputId());
                if (outItem != null) {
                    ItemStack outStack = new ItemStack(outItem, rec.outputCount());
                    ArsenalSpec sp = ArsenalCatalog.get(rec.outputId());
                    renderInteractive3dModel(g, outStack, chX, chY + 2, 54.0f * previewZoom, previewYaw, previewPitch);

                    String nameStr = ArsenalHudFontBridge.ellipsize(outStack.getHoverName().getString(), 9.6f, 68.0f, true);
                    String mkStr = " MK-" + tierRoman(sp != null ? sp.tier().level : 4);
                    float w1 = ArsenalHudFontBridge.width(nameStr, 9.6f, true);
                    float w2 = ArsenalHudFontBridge.width(mkStr, 9.2f, true);
                    float hw = w1 + w2;
                    ArsenalUiSdfRenderer.drawHoloCard(g, chX - hw * 0.5f - 5.0f, topPos + 122.0f, hw + 10.0f, 13.5f,
                            2.5f, -2.0f, 0.95f, 0xD8061826, 0xAA42EAFF);
                    ArsenalHudFontBridge.draw(g, nameStr, chX - hw * 0.5f, topPos + 123.5f, 9.6f, 0xFFFFFFFF, true, true);
                    ArsenalHudFontBridge.draw(g, mkStr, chX - hw * 0.5f + w1, topPos + 123.8f, 9.2f,
                            tierAccentColor(sp != null ? sp.tier().level : 4), true, true);
                }

                ArsenalHudFontBridge.draw(g, mbFormed ? "§a[v] 联动复制机就绪" : "§c[x] 缺5×5打印舱联动",
                        leftPos + 254.0f, topPos + 138.0f, 8.8f, 0xFFFFFFFF, true, true);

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

                    ArsenalUiSdfRenderer.drawHoloCard(g, sx, sy, 50.0f, 12.0f, 2.0f, 0.0f, 0.85f,
                            enough ? 0xC4092622 : 0xC4321018, enough ? 0x8842F09C : 0x88FF4C6A);
                    g.pose().pushPose();
                    g.pose().translate(sx + 1.5f, sy + 0.4f, 0);
                    g.pose().scale(0.70f, 0.70f, 1.0f);
                    g.renderItem(ist, 0, 0);
                    g.pose().popPose();
                    ArsenalHudFontBridge.draw(g, cntStr, sx + 14.0f, sy + 1.5f, 8.6f,
                            enough ? 0xFF6CFFB8 : 0xFFFF728A, true, false);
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
                ArsenalUiSdfRenderer.drawHoloGauge(g, lx + 3, ly + AP_SCI_LAUNCH_H - 3.5f, AP_SCI_LAUNCH_W - 6, 2.2f,
                        1.0f, 0.0f, 0.0f, pf, 0xFF3CE8FF, 0xFFB8FFFF);
            }
            String lbl = prog > 0 ? String.format("终局锻造 %d%%", Math.round(100f * prog / total)) : "启动 终局锻造";
            ArsenalHudFontBridge.drawCentered(g, lbl, lx + AP_SCI_LAUNCH_W * 0.5f, ly + 3.2f, 9.8f,
                    (canStart || prog > 0) ? 0xFFFFFFFF : 0xFF8296A8, true, true);

            if (player != null && player.isCreative()) {
                int bx = leftPos + AP_SCI_BUILD_X, by = topPos + AP_SCI_BUILD_Y;
                boolean bh = mouseX >= bx && mouseX <= bx + AP_SCI_BUILD_W && mouseY >= by && mouseY <= by + AP_SCI_BUILD_H;
                drawChamferPanel(g, bx, by, AP_SCI_BUILD_W, AP_SCI_BUILD_H, 2, bh ? 0xDD1A5E7A : 0xBB0D3044, 0xFF3CE8FF, 0xFF7CF4FF);
                ArsenalHudFontBridge.drawCentered(g, "铺设基座", bx + AP_SCI_BUILD_W * 0.5f, by + 2.8f, 9.0f, 0xFFE6FAFF, true, true);
            }
        }

        // ==================== APEX MAGIC: KABBALAH TREE OF LIFE ====================
        private void renderApexMagic(GuiGraphics g, Player player, long ms, int mouseX, int mouseY) {
            g.blit(UI_APEX_MAGIC, leftPos, topPos, 384, 256, 0, 0, 768, 512, 768, 512);

            int prog = menu.data.get(0);
            int total = Math.max(1, menu.data.get(1));
            boolean mbFormed = menu.data.get(3) == 1;
            boolean bpUnlocked = menu.data.get(4) == 1;

            ArsenalHudFontBridge.draw(g, title.getString(), leftPos + 20, topPos + 17.5f, 10.4f, 0xFFFFE494, true, true);

            int baseIdx = apexMagPage * SEPH_COORDS.length;

            // 22 Sacred Kabbalah Connecting Paths rendered as smooth anti-aliased golden SDF energy conduits
            for (int[] path : SEPH_PATHS) {
                int a = path[0], b = path[1];
                int recA = baseIdx + a, recB = baseIdx + b;
                int[] p0 = apexMagNodePos(a);
                int[] p1 = apexMagNodePos(b);
                boolean touchesSel = (recA == selectedIndex || recB == selectedIndex);
                boolean bothReady = recA < recipes.size() && recB < recipes.size()
                        && canCraftRecipe(player, recipes.get(recA), mbFormed, bpUnlocked)
                        && canCraftRecipe(player, recipes.get(recB), mbFormed, bpUnlocked);
                int lineCol = touchesSel ? 0xEEFFC848 : (bothReady ? 0xBBD89C28 : 0x66584E68);
                float pulse = touchesSel ? (((ms + a * 200L) % 1400L) / 1400.0f) : -1.0f;
                drawSmoothLine(g, p0[0], p0[1], p1[0], p1[1], touchesSel ? 2.1f : 1.35f, pulse, lineCol, 0xFFFFF6B8);
            }

            // 10 Sephirot + Da'at r=13.5 Medallions for current Kabbalah page (zero 16x16 icon clipping!)
            for (int slot = 0; slot < SEPH_COORDS.length; slot++) {
                int[] pt = apexMagNodePos(slot);
                int recIdx = baseIdx + slot;
                if (recIdx < recipes.size()) {
                    var rec = recipes.get(recIdx);
                    boolean craftable = canCraftRecipe(player, rec, mbFormed, bpUnlocked);
                    boolean sel = (recIdx == selectedIndex);
                    boolean hov = (mouseX - pt[0]) * (mouseX - pt[0]) + (mouseY - pt[1]) * (mouseY - pt[1]) <= APEX_NODE_HIT_R2;
                    int fillCol = sel ? 0xF24E2C12 : (hov ? 0xE2361F14 : 0xD81A1224);
                    int rimCol = sel ? (((ms / 260) % 2 == 0) ? 0xFFFFF6B0 : 0xFFFFB830)
                            : (craftable ? 0xFFFFD65A : 0xFFFF4E68);
                    drawMedallionNode(g, pt[0], pt[1], APEX_NODE_R, fillCol, rimCol);
                    Item outItem = ArsenalRegistries.item(rec.outputId());
                    if (outItem != null) {
                        g.renderItem(new ItemStack(outItem), pt[0] - 8, pt[1] - 8);
                    }
                } else {
                    drawMedallionNode(g, pt[0], pt[1], 6.5f, 0xCC1B1424, 0x88846438);
                }
            }

            // Kabbalah Chapter Page Selector Pill
            int totPages = apexMagTotalPages();
            if (totPages > 1) {
                int py = topPos + 216;
                drawChamferPanel(g, leftPos + 76, py, 100, 15, 3, 0xDD241610, 0xBBD4A048, 0xFFFFDC74);
                String pgLbl = "圣树卷 " + (apexMagPage + 1) + "/" + totPages;
                ArsenalHudFontBridge.drawCentered(g, "◀", leftPos + 86.0f, py + 2.5f, 9.0f, 0xFFFFDC74, true, false);
                ArsenalHudFontBridge.drawCentered(g, pgLbl, leftPos + 126.0f, py + 2.6f, 9.2f, 0xFFFFF0C4, true, true);
                ArsenalHudFontBridge.drawCentered(g, "▶", leftPos + 166.0f, py + 2.5f, 9.0f, 0xFFFFDC74, true, false);
            }

            // Right Obsidian-Brass Instrument Column
            int chX = leftPos + AP_MAG_CHAMBER_X;
            int chY = topPos + AP_MAG_CHAMBER_Y;
            drawSmoothCircle(g, chX, chY, 36.5f, 1.15f, 0x66FFD264);
            if (selectedIndex >= 0 && selectedIndex < recipes.size()) {
                var rec = recipes.get(selectedIndex);
                Item outItem = ArsenalRegistries.item(rec.outputId());
                if (outItem != null) {
                    ItemStack outStack = new ItemStack(outItem, rec.outputCount());
                    ArsenalSpec sp = ArsenalCatalog.get(rec.outputId());
                    renderInteractive3dModel(g, outStack, chX, chY + 2, 52.0f * previewZoom, previewYaw, previewPitch);

                    String nameStr = ArsenalHudFontBridge.ellipsize(outStack.getHoverName().getString(), 9.6f, 70.0f, true);
                    String hdr = nameStr + " · MK-" + tierRoman(sp != null ? sp.tier().level : 4);
                    float hw = ArsenalHudFontBridge.width(hdr, 9.6f, true);
                    ArsenalUiSdfRenderer.drawHoloCard(g, chX - hw * 0.5f - 5.0f, topPos + 138.0f, hw + 10.0f, 13.5f,
                            2.5f, 0.0f, 0.95f, 0xD8160F1C, 0xBBE6B84C);
                    ArsenalHudFontBridge.drawCentered(g, hdr, chX, topPos + 139.5f, 9.6f, 0xFFFFE694, true, true);
                }

                ArsenalHudFontBridge.draw(g, mbFormed ? "§a[v] 联动星坛就绪" : "§c[x] 缺星象祭坛联动",
                        leftPos + 252.0f, topPos + 155.5f, 8.8f, 0xFFFFFFFF, true, true);

                int idxIng = 0;
                for (var ing : rec.ingredients()) {
                    if (idxIng >= 8) break;
                    int col = idxIng % 2;
                    int row = idxIng / 2;
                    int sx = leftPos + 251 + col * 52;
                    int sy = topPos + 167 + row * 12;
                    Item ingItem = ing.resolveItem();
                    ItemStack ist = new ItemStack(ingItem, 1);
                    int owned = countOwned(player, ingItem);
                    boolean enough = (player != null && player.isCreative()) || owned >= ing.count();
                    String cntStr = (player != null && player.isCreative()) ? ("×" + ing.count()) : (owned + "/" + ing.count());

                    ArsenalUiSdfRenderer.drawHoloCard(g, sx, sy, 50.0f, 11.2f, 2.0f, 0.0f, 0.85f,
                            enough ? 0xC4241A10 : 0xC4341016, enough ? 0x99FFD65A : 0x99FF4E68);
                    g.pose().pushPose();
                    g.pose().translate(sx + 1.2f, sy + 0.2f, 0);
                    g.pose().scale(0.68f, 0.68f, 1.0f);
                    g.renderItem(ist, 0, 0);
                    g.pose().popPose();
                    ArsenalHudFontBridge.draw(g, cntStr, sx + 13.5f, sy + 1.0f, 8.4f,
                            enough ? 0xFFFFDF7A : 0xFFFF728A, true, false);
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
                ArsenalUiSdfRenderer.drawHoloGauge(g, lx + 3, ly + AP_MAG_LAUNCH_H - 3.2f, AP_MAG_LAUNCH_W - 6, 2.0f,
                        1.0f, 0.0f, 0.0f, pf, 0xFFFFB830, 0xFFFFF6B0);
            }
            String lbl = prog > 0 ? String.format("炼成 %d%%", Math.round(100f * prog / total)) : "启印 · 终局炼成";
            ArsenalHudFontBridge.drawCentered(g, lbl, lx + AP_MAG_LAUNCH_W * 0.5f, ly + 2.8f, 9.6f,
                    (canStart || prog > 0) ? 0xFFFFF4CC : 0xFFA88C84, true, true);

            if (player != null && player.isCreative()) {
                int bx = leftPos + AP_MAG_BUILD_X, by = topPos + AP_MAG_BUILD_Y;
                boolean bh = mouseX >= bx && mouseX <= bx + AP_MAG_BUILD_W && mouseY >= by && mouseY <= by + AP_MAG_BUILD_H;
                drawChamferPanel(g, bx, by, AP_MAG_BUILD_W, AP_MAG_BUILD_H, 2, bh ? 0xDD684018 : 0xBB3A2412, 0xFFD4A048, 0xFFFFDC74);
                ArsenalHudFontBridge.drawCentered(g, "布设圣坛", bx + AP_MAG_BUILD_W * 0.5f, by + 2.8f, 9.0f, 0xFFFFE8AA, true, true);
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

            // 1. Left Glass Dome with 18 true 3D Specular SDF Acrylic Gacha Capsules!
            int dx = leftPos + GACHA_DOME_X;
            int dy = topPos + GACHA_DOME_Y;
            if (tierColIdx > 0 || rolling) {
                int flashCol = tierColIdx == 3 ? 0xFFFFD24A : (tierColIdx == 2 ? 0xFFC65BFF : 0xFF3CE8FF);
                float pulseA = 0.55f + 0.45f * Mth.sin(ms * 0.014f);
                int rimArgb = (Math.round(230 * pulseA) << 24) | (flashCol & 0xFFFFFF);
                drawSmoothCircle(g, dx, dy, GACHA_DOME_R + 2.5f, 2.2f, rimArgb);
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
                ArsenalUiSdfRenderer.drawGachaCapsule3d(g, cxF, cyF, 7.6f, cRgb);
            }

            // 2. Right Neon Arcade CRT Screen (strictly inside x=176..320 [144px], y=50..172)
            int sx = leftPos + GACHA_SCR_X;
            int sy = topPos + GACHA_SCR_Y;
            ArsenalHudFontBridge.drawCentered(g, "魔神999 · 异相位扭蛋", sx + GACHA_SCR_W * 0.5f, sy + 1.8f, 9.8f, 0xFFFF8EFB, true, true);

            String[] tabLabels = {"蓝·MK-0", "紫·MK-I", "金·MK-II"};
            int[] tabCols = {0xFF3CE8FF, 0xFFC65BFF, 0xFFFFD24A};
            for (int t = 0; t < 3; t++) {
                int tx = sx + 3 + t * 46;
                int ty = sy + 14;
                boolean act = (t == gachaTab);
                ArsenalUiSdfRenderer.drawHoloCard(g, tx, ty, 44.0f, 13.0f, 2.0f, 0.0f, act ? 1.15f : 0.8f,
                        act ? 0xEE341458 : 0xAA120A22, act ? tabCols[t] : 0x66684498);
                ArsenalHudFontBridge.drawCentered(g, tabLabels[t], tx + 22.0f, ty + 2.0f, 8.6f,
                        act ? tabCols[t] : 0xFFB09CD4, act, false);
            }

            // 7-column prize pool grid (3 visible rows)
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
                ArsenalUiSdfRenderer.drawHoloCard(g, ix - 1, iy - 1, 18.0f, 18.0f, 2.0f, 0.0f, 0.85f,
                        0xB8140E28, (0xAA000000 | (tierCol & 0xFFFFFF)));
                Item item = ArsenalRegistries.item(pool.get(idx).id());
                if (item != null) {
                    g.renderItem(new ItemStack(item), ix, iy);
                }
            }

            int poolTotal = Math.max(1, totalGachaPoolCount);
            String colTxt = "图鉴 " + collected + "/" + poolTotal;
            String pitTxt = "保底 " + pity + "/10";
            ArsenalHudFontBridge.draw(g, colTxt, sx + 5.0f, sy + 88.0f, 8.6f, 0xFF8CF0FF, true, true);
            float pw = ArsenalHudFontBridge.width(pitTxt, 8.6f, true);
            ArsenalHudFontBridge.draw(g, pitTxt, sx + 139.0f - pw, sy + 88.0f, 8.6f, 0xFFFFD86A, true, true);

            ArsenalUiSdfRenderer.drawHoloGauge(g, sx + 5, sy + 99, 64.0f, 4.0f, 1.0f, 0.0f, 0.0f,
                    Mth.clamp(collected / (float) poolTotal, 0f, 1f), 0xFF1E9EE8, 0xFF7CF8FF);
            ArsenalUiSdfRenderer.drawHoloGauge(g, sx + 75, sy + 99, 64.0f, 4.0f, 1.0f, 0.0f, 0.0f,
                    Mth.clamp(pity / 10.0f, 0f, 1f), 0xFFE69824, 0xFFFFEE84);

            ArsenalHudFontBridge.drawCentered(g, "MK-III/IV 奇物于高阶工作台锻造", sx + 72.0f, sy + 106.5f, 8.0f, 0xDDC4B2EC, false, false);

            // 3. Lower Cabinet Action Buttons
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

            // 4. Far-Right Animated 3D Mechanical Lever Handle
            float pullFrac = 0.0f;
            long dt = ms - gachaLeverAnimMs;
            if (dt < 550L) {
                pullFrac = (float) Math.sin((dt / 550.0) * Math.PI);
            } else if (rolling) {
                pullFrac = 0.65f;
            }
            float kx = leftPos + 354.0f;
            float ky = topPos + 76.0f + pullFrac * 86.0f;
            drawSmoothLine(g, kx, topPos + 124.0f, kx, ky, 2.4f, -1.0f, 0xFFD0DCE8, 0xFFFFFFFF);
            ArsenalUiSdfRenderer.drawGachaCapsule3d(g, kx, ky, 7.6f, 0xFF2B5C);
        }

        private void drawGachaBtn(GuiGraphics g, int x, int y, int w, int h, String label, int mx, int my, boolean enabled, int accent) {
            boolean hov = mx >= x && mx <= x + w && my >= y && my <= y + h;
            int fill = !enabled ? 0xBB161224 : (hov ? 0xEE4A1E72 : 0xD4281042);
            int border = !enabled ? 0x77524068 : (hov ? 0xFFFFFFFF : accent);
            drawChamferPanel(g, x, y, w, h, 3, fill, border, accent);
            float size = 9.4f;
            if (ArsenalHudFontBridge.width(label, size, true) > w - 8.0f) {
                size = 8.2f;
            }
            ArsenalHudFontBridge.drawCentered(g, label, x + w * 0.5f, y + (h - size) * 0.5f - 0.5f, size,
                    enabled ? 0xFFFFFFFF : 0xFF8C7CA0, true, true);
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
            // Typography rendered cleanly aligned via ArsenalHudFontBridge inside each bespoke layout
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
            tip.add(Component.literal(ready ? "§a[v] 材料与条件齐备，点击选中锻造" : "§e• 点击检视详细配方与 3D 模型"));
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
                    && mouseY >= topPos + 154 && mouseY <= topPos + 166) {
                g.renderComponentTooltip(font, multiblockGuideTooltip(menu.stationKind, mbFormed), mouseX, mouseY);
                return;
            }

            if (m == UiMode.APEX_SCIENCE) {
                for (int i = 0; i < recipes.size(); i++) {
                    int[] pt = apexSciNodePos(i);
                    if (pt != null && (mouseX - pt[0]) * (mouseX - pt[0]) + (mouseY - pt[1]) * (mouseY - pt[1]) <= APEX_NODE_HIT_R2) {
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
                    if ((mouseX - pt[0]) * (mouseX - pt[0]) + (mouseY - pt[1]) * (mouseY - pt[1]) <= APEX_NODE_HIT_R2) {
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
                            hit = mouseX >= sx && mouseX <= sx + 36 && mouseY >= sy && mouseY <= sy + 13;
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
                int baseY = m == UiMode.APEX_SCIENCE ? 150 : 167;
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
                    int ty = topPos + 3;
                    if (mouseX >= tx && mouseX <= tx + 16 && mouseY >= ty && mouseY <= ty + 13) {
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
                // Imperial Uruk Gold-and-Obsidian Spatial Treasury Panel + Animated Golden Ripple Mandala!
                ArsenalUiSdfRenderer.drawHoloCard(g, leftPos, topPos, 176.0f, 224.0f, 6.0f, 0.0f, 1.4f, 0xF4120C05, 0xFFFFD44C);
                ArsenalUiSdfRenderer.drawHoloCard(g, leftPos + 3.0f, topPos + 3.0f, 170.0f, 218.0f, 4.0f, 0.0f, 0.9f, 0xD8191106, 0xBBAA7820);
                ArsenalUiSdfRenderer.drawBabylonMandala(g, leftPos + 88.0f, topPos + 71.0f, 162.0f, 114.0f, 0x66FFB824, 0xAAFFF0A4);
                drawSmoothLine(g, leftPos + 8.0f, topPos + 15.5f, leftPos + 168.0f, topPos + 15.5f, 1.1f, -1.0f, 0xCCFFD24A, 0xFFFFFFFF);
                drawSmoothLine(g, leftPos + 8.0f, topPos + 127.0f, leftPos + 168.0f, topPos + 127.0f, 1.0f, -1.0f, 0x99D49E32, 0xFFFFE684);
            } else {
                g.blit(sc ? UI_SPATIAL_CASE : UI_DIMENSION_POCKET, leftPos, topPos, 176, 224, 0, 0, 352, 448, 352, 448);
            }

            int accent = sc ? 0xFF7AF4FF : (babylon ? 0xFFFFD858 : 0xFFE29CFF);
            if (sc) {
                for (int p = 0; p < 4; p++) {
                    int tx = leftPos + 96 + p * 18;
                    int ty = topPos + 3;
                    boolean active = (p == menu.page);
                    boolean hov = mouseX >= tx && mouseX <= tx + 16 && mouseY >= ty && mouseY <= ty + 12;
                    int fill = active ? 0xEE1A6280 : (hov ? 0xB4123A4E : 0x880B1824);
                    int bCol = active ? accent : 0x663CE8FF;
                    ArsenalUiSdfRenderer.drawHoloCard(g, tx, ty, 16.0f, 12.5f, 2.0f, 0.0f, active ? 1.1f : 0.8f, fill, bCol);
                    ArsenalHudFontBridge.drawCentered(g, "P" + (p + 1), tx + 8.0f, ty + 1.5f, 8.6f,
                            active ? 0xFFFFFFFF : 0xFFA4CCE0, active, false);
                }
            } else if (babylon) {
                String badge = "URUK TREASURY";
                float bw = ArsenalHudFontBridge.width(badge, 7.8f, true);
                ArsenalHudFontBridge.draw(g, badge, leftPos + 167.0f - bw, topPos + 5.2f, 7.8f, 0xDDFFD86C, true, true);
            }

            // Beveled recessed slot cells (preserving Dimension Pocket's golden filigree corners!)
            int topBevel = sc ? 0x88244860 : (babylon ? 0xAAE8B23C : 0x509E7638);
            int botBevel = sc ? 0x5558A8CC : (babylon ? 0x66FFF0A8 : 0x38D8B068);
            int innerCol = sc ? 0xA8060E18 : (babylon ? 0xB80E0903 : 0x6C120A1E);
            for (int row = 0; row < 6; row++) {
                for (int col = 0; col < 9; col++) {
                    int sx = leftPos + 7 + col * 18;
                    int sy = topPos + 17 + row * 18;
                    boolean outerCorner = !sc && !babylon && ((row == 0 || row == 5) && (col == 0 || col == 8));
                    drawBeveledSlot(g, sx, sy, outerCorner, topBevel, botBevel, innerCol);
                }
            }

            int invY = topPos + 139;
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    drawBeveledSlot(g, leftPos + 7 + col * 18, invY + row * 18, false, topBevel, botBevel, innerCol);
                }
            }
            int hotbarTop = sc ? 0x994C88AA : (babylon ? 0xDDFFE066 : 0x77C89844);
            for (int col = 0; col < 9; col++) {
                drawBeveledSlot(g, leftPos + 7 + col * 18, invY + 58, false, hotbarTop, botBevel, innerCol);
            }
        }

        private static void drawBeveledSlot(GuiGraphics g, int sx, int sy, boolean insetCorner,
                                            int topBevel, int botBevel, int innerCol) {
            int pad = insetCorner ? 1 : 0;
            int x0 = sx + pad, y0 = sy + pad, x1 = sx + 18 - pad, y1 = sy + 18 - pad;
            g.fill(x0, y0, x1, y0 + 1, topBevel);
            g.fill(x0, y0 + 1, x0 + 1, y1 - 1, topBevel);
            g.fill(x0, y1 - 1, x1, y1, botBevel);
            g.fill(x1 - 1, y0 + 1, x1, y1 - 1, botBevel);
            g.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, innerCol);
        }

        @Override
        protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
            boolean sc = menu.isSpatialCase;
            boolean babylon = menu.isBabylonVault;
            int titleCol = sc ? 0xFFEAF8FF : (babylon ? 0xFFFFE684 : 0xFFFFEEC8);
            int invCol = sc ? 0xFFB8D2E8 : (babylon ? 0xFFE8CA7A : 0xFFE6D4AE);
            String titleStr = ArsenalHudFontBridge.ellipsize(title.getString(), 9.6f, sc ? 86.0f : (babylon ? 112.0f : 158.0f), true);
            ArsenalHudFontBridge.draw(g, titleStr, 8.0f, 4.0f, 9.6f, titleCol, true, true);
            ArsenalHudFontBridge.draw(g, playerInventoryTitle.getString(), 8.0f, inventoryLabelY - 0.5f, 9.2f, invCol, true, true);
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            super.render(g, mouseX, mouseY, partialTick);
            renderTooltip(g, mouseX, mouseY);
        }
    }
}
