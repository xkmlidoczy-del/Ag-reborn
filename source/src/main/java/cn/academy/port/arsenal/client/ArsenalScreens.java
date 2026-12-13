package cn.academy.port.arsenal.client;

import cn.academy.port.arsenal.ArsenalCatalog;
import cn.academy.port.arsenal.ArsenalPayloads;
import cn.academy.port.arsenal.ArsenalRegistries;
import cn.academy.port.arsenal.ArsenalSpec;
import cn.academy.port.arsenal.ArsenalTrack;
import cn.academy.port.arsenal.crafting.ArsenalRecipeRegistry;
import cn.academy.port.arsenal.menu.ArsenalStationMenu;
import cn.academy.port.arsenal.menu.SpatialStorageMenu;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Dual-theme Diegetic AAA GUI Screens for Arsenal-999:
 * 1. {@link StationScreen}:
 *    - Science Theme: Academy City Tree-Diagram / UNDER_LINE chamfered glass terminal with cyan telemetry & Nano Banana holographic reticle.
 *    - Magic Theme: Golden Dawn / Kabbalah Grimoire obsidian-and-gold astrolabe desk with Nano Banana sacred geometry watermark.
 *    - Zero vanilla gray buttons: 100% custom chamfered hover-reactive controls, 2.2x 3D preview pedestal, 2x2 WYSIWYG ingredient cards
 *      showing live owned/required counts, segmented IF energy bar, and animated laser/rune progress bar.
 * 2. {@link SpatialScreen}:
 *    - Chamfered glass 54x4 (216-slot) Quantum Spatial Case & Dimensional Pocket UI with integrated capsule page tabs.
 */
public final class ArsenalScreens {
    private static final ResourceLocation EMBLEM_SCIENCE =
            ResourceLocation.fromNamespaceAndPath("academy", "textures/gui/arsenal_emblem_science.png");
    private static final ResourceLocation EMBLEM_MAGIC =
            ResourceLocation.fromNamespaceAndPath("academy", "textures/gui/arsenal_emblem_magic.png");

    private ArsenalScreens() {}

    /** Draws a 45-degree chamfered glass panel with 1px inner border & tactical corner ticks. */
    private static void drawChamferPanel(GuiGraphics g, int x, int y, int w, int h, int cut, int fillCol, int borderCol, int accentCol) {
        // Horizontal main fill minus chamfered corners
        g.fill(x + cut, y, x + w - cut, y + h, fillCol);
        g.fill(x, y + cut, x + cut, y + h - cut, fillCol);
        g.fill(x + w - cut, y + cut, x + w, y + h - cut, fillCol);
        for (int i = 1; i < cut; i++) {
            g.fill(x + cut - i, y + i, x + w - cut + i, y + i + 1, fillCol);
            g.fill(x + cut - i, y + h - 1 - i, x + w - cut + i, y + h - i, fillCol);
        }
        // Crisp outer edges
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
        // Accent L-brackets at top-left & bottom-right
        g.fill(x + cut, y + 1, x + cut + 24, y + 2, accentCol);
        g.fill(x + w - cut - 24, y + h - 2, x + w - cut, y + h - 1, accentCol);
    }

    private static void drawTacticalGrid(GuiGraphics g, int x, int y, int w, int h, int step, int gridCol) {
        for (int gx = x + step; gx < x + w; gx += step) {
            g.fill(gx, y, gx + 1, y + h, gridCol);
        }
        for (int gy = y + step; gy < y + h; gy += step) {
            g.fill(x, gy, x + w, gy + 1, gridCol);
        }
    }

    private static void drawCustomButton(GuiGraphics g, net.minecraft.client.gui.Font font,
                                         int x, int y, int w, int h, String label,
                                         boolean hovered, boolean enabled, boolean sci) {
        int fill, border, textCol;
        if (!enabled) {
            fill = 0xAA161B22;
            border = 0x8844505E;
            textCol = 0xFF7D8B99;
        } else if (sci) {
            fill = hovered ? 0xDD1A5E7A : 0xCC0D364A;
            border = hovered ? 0xFF7CF4FF : 0xFF3CE8FF;
            textCol = hovered ? 0xFFFFFFFF : 0xFFDDF8FF;
        } else {
            fill = hovered ? 0xDD7A5218 : 0xCC4A3010;
            border = hovered ? 0xFFFFEA8A : 0xFFFFD258;
            textCol = hovered ? 0xFFFFFFFF : 0xFFFFF3CC;
        }
        drawChamferPanel(g, x, y, w, h, 4, fill, border, border);
        int tw = font.width(label);
        g.drawString(font, label, x + (w - tw) / 2, y + (h - 8) / 2, textCol, false);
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

    public static final class StationScreen extends AbstractContainerScreen<ArsenalStationMenu> {
        private List<ArsenalRecipeRegistry.StationRecipe> recipes = List.of();
        private int selectedIndex = 0;
        private int scrollOffset = 0;
        private static final int VISIBLE_ROWS = 7;

        // Custom button hitboxes (relative to leftPos / topPos)
        private static final int CRAFT_BTN_X = 132, CRAFT_BTN_Y = 186, CRAFT_BTN_W = 176, CRAFT_BTN_H = 22;
        private static final int BUILD_BTN_X = 12, BUILD_BTN_Y = 188, BUILD_BTN_W = 108, BUILD_BTN_H = 18;

        public StationScreen(ArsenalStationMenu menu, Inventory inv, Component title) {
            super(menu, inv, title);
            this.imageWidth = 320;
            this.imageHeight = 218;
        }

        @Override
        protected void init() {
            super.init();
            this.recipes = ArsenalRecipeRegistry.forStationIncludingCompatible(menu.stationKind);
            this.selectedIndex = 0;
            this.scrollOffset = 0;
        }

        private boolean canStartSelected(Player player) {
            if (selectedIndex < 0 || selectedIndex >= recipes.size()) return false;
            boolean mbFormed = menu.data.get(3) == 1;
            if (!mbFormed && (player == null || !player.isCreative())) return false;
            var rec = recipes.get(selectedIndex);
            boolean bpUnlocked = menu.data.get(4) == 1;
            if (rec.requiresBlueprint() && !bpUnlocked && (player == null || !player.isCreative())) return false;
            if (player != null && !player.isCreative()) {
                for (var ing : rec.ingredients()) {
                    if (countOwned(player, ing.resolveItem()) < ing.count()) return false;
                }
            }
            return true;
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button != 0) return super.mouseClicked(mouseX, mouseY, button);
            int listX = leftPos + 12;
            int listY = topPos + 30;
            // 1. Recipe list selection
            if (mouseX >= listX && mouseX <= listX + 104 && mouseY >= listY && mouseY <= listY + VISIBLE_ROWS * 22) {
                int idx = scrollOffset + (int) ((mouseY - listY) / 22);
                if (idx >= 0 && idx < recipes.size()) {
                    selectedIndex = idx;
                    playClickSound();
                    return true;
                }
            }
            // 2. Scrollbar track click
            int sbX = leftPos + 118;
            if (mouseX >= sbX && mouseX <= sbX + 8 && mouseY >= listY && mouseY <= listY + VISIBLE_ROWS * 22) {
                int maxScroll = Math.max(0, recipes.size() - VISIBLE_ROWS);
                if (maxScroll > 0) {
                    double frac = Mth.clamp((mouseY - listY) / (double) (VISIBLE_ROWS * 22), 0.0, 1.0);
                    scrollOffset = (int) Math.round(frac * maxScroll);
                    playClickSound();
                    return true;
                }
            }
            // 3. Craft / Start 3D Print button
            int cx = leftPos + CRAFT_BTN_X, cy = topPos + CRAFT_BTN_Y;
            if (mouseX >= cx && mouseX <= cx + CRAFT_BTN_W && mouseY >= cy && mouseY <= cy + CRAFT_BTN_H) {
                if (selectedIndex >= 0 && selectedIndex < recipes.size()) {
                    var rec = recipes.get(selectedIndex);
                    playClickSound();
                    PacketDistributor.sendToServer(new ArsenalPayloads.StationAction(menu.pos, "craft", rec.outputId(), 0));
                    return true;
                }
            }
            // 4. Creative Auto-Build Flush Foundation button
            Player p = Minecraft.getInstance().player;
            if (p != null && p.isCreative()) {
                int bx = leftPos + BUILD_BTN_X, by = topPos + BUILD_BTN_Y;
                if (mouseX >= bx && mouseX <= bx + BUILD_BTN_W && mouseY >= by && mouseY <= by + BUILD_BTN_H) {
                    playClickSound();
                    PacketDistributor.sendToServer(new ArsenalPayloads.StationAction(menu.pos, "autobuild", "", 0));
                    return true;
                }
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }

        @Override
        public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
            int maxScroll = Math.max(0, recipes.size() - VISIBLE_ROWS);
            if (scrollY < 0 && scrollOffset < maxScroll) {
                scrollOffset++;
                return true;
            }
            if (scrollY > 0 && scrollOffset > 0) {
                scrollOffset--;
                return true;
            }
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }

        @Override
        protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
            boolean sci = menu.stationKind.track == ArsenalTrack.SCIENCE;
            int bgFill = sci ? 0xEE07121E : 0xEE130C1C;
            int border = sci ? 0xCC38D8F8 : 0xCCE8BD54;
            int accent = sci ? 0xFF7AF4FF : 0xFFFFE078;
            int subFill = sci ? 0x99040B14 : 0x990B0712;
            int gridCol = sci ? 0x123CE8FF : 0x12FFD25A;
            Player player = Minecraft.getInstance().player;
            long ms = System.currentTimeMillis();

            // 1. Main Chamfered Glass Shell + Subtle Tactical Grid + Top Header Bar
            drawChamferPanel(g, leftPos, topPos, imageWidth, imageHeight, 7, bgFill, border, accent);
            drawTacticalGrid(g, leftPos + 6, topPos + 24, imageWidth - 12, imageHeight - 30, 16, gridCol);
            g.fill(leftPos + 8, topPos + 23, leftPos + imageWidth - 8, topPos + 24, sci ? 0x663CE8FF : 0x66FFD25A);

            // Animated horizontal micro-scanline across header
            float scanFrac = ((ms % 3200L) / 3200.0f);
            int scanX = leftPos + 12 + Math.round((imageWidth - 52) * scanFrac);
            g.fill(scanX, topPos + 23, scanX + 28, topPos + 24, accent);

            // Track badge on top right
            String badge = sci ? "ACADEMY // OVERLIMIT" : "GRIMOIRE // ASTROLABE";
            g.drawString(font, badge, leftPos + imageWidth - font.width(badge) - 12, topPos + 9, sci ? 0x886CE8FF : 0x88FFD678, false);

            // 2. Left Recipe Index Panel + Custom Scrollbar
            int lx = leftPos + 12;
            int ly = topPos + 30;
            int listH = VISIBLE_ROWS * 22;
            drawChamferPanel(g, lx - 2, ly - 2, 108, listH + 4, 3, subFill, sci ? 0x553CE8FF : 0x55E8BD54, accent);

            for (int row = 0; row < VISIBLE_ROWS; row++) {
                int idx = scrollOffset + row;
                if (idx >= recipes.size()) break;
                var rec = recipes.get(idx);
                int ry = ly + row * 22;
                boolean sel = (idx == selectedIndex);
                boolean hov = mouseX >= lx && mouseX <= lx + 104 && mouseY >= ry && mouseY <= ry + 20;
                int rowFill = sel ? (sci ? 0xAA175470 : 0xAA5E3E14) : (hov ? (sci ? 0x66123044 : 0x663A2416) : 0x440D1824);
                g.fill(lx, ry, lx + 104, ry + 20, rowFill);

                ArsenalSpec sp = ArsenalCatalog.get(rec.outputId());
                int tCol = tierAccentColor(sp != null ? sp.tier().level : 1);
                g.fill(lx, ry, lx + 2, ry + 20, tCol); // Tier color strip
                if (sel) {
                    g.fill(lx, ry, lx + 104, ry + 1, accent);
                    g.fill(lx, ry + 19, lx + 104, ry + 20, accent);
                }
                Item outItem = ArsenalRegistries.item(rec.outputId());
                if (outItem != null) {
                    ItemStack st = new ItemStack(outItem);
                    g.renderItem(st, lx + 5, ry + 2);
                    String name = st.getHoverName().getString();
                    if (name.length() > 6) name = name.substring(0, 6);
                    g.drawString(font, name, lx + 25, ry + 6, sel ? 0xFFFFFFFF : 0xFFC2D4E4, false);
                }
            }

            // Custom slim scrollbar
            int sbX = leftPos + 120;
            g.fill(sbX, ly, sbX + 4, ly + listH, 0x660B1520);
            int maxScroll = Math.max(0, recipes.size() - VISIBLE_ROWS);
            int thumbH = recipes.size() <= VISIBLE_ROWS ? listH : Math.max(18, (int) (listH * (VISIBLE_ROWS / (float) recipes.size())));
            int thumbY = ly + (maxScroll == 0 ? 0 : Math.round((listH - thumbH) * (scrollOffset / (float) maxScroll)));
            g.fill(sbX, thumbY, sbX + 4, thumbY + thumbH, accent);

            // 3. Right Top Zone: 2.2x 3D Preview Pedestal with Nano Banana Emblem Watermark + Telemetry!
            int rx = leftPos + 132;
            int ry = topPos + 30;
            int rw = 176;
            drawChamferPanel(g, rx, ry, rw, 66, 4, subFill, sci ? 0x663CE8FF : 0x66E8BD54, accent);

            // Nano Banana transparent emblem watermark behind 3D preview!
            RenderSystem.enableBlend();
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, sci ? 0.58f : 0.62f);
            g.blit(sci ? EMBLEM_SCIENCE : EMBLEM_MAGIC, rx + 5, ry + 5, 0, 0, 56, 56, 56, 56);
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

            int prog = menu.data.get(0);
            int total = Math.max(1, menu.data.get(1));
            int ifPermyriad = menu.data.get(2);
            boolean mbFormed = menu.data.get(3) == 1;
            boolean bpUnlocked = menu.data.get(4) == 1;

            if (selectedIndex >= 0 && selectedIndex < recipes.size()) {
                var rec = recipes.get(selectedIndex);
                Item outItem = ArsenalRegistries.item(rec.outputId());
                if (outItem != null) {
                    ItemStack outStack = new ItemStack(outItem, rec.outputCount());
                    // 2.2x Hero 3D Item Preview centered inside the emblem halo!
                    g.pose().pushPose();
                    g.pose().translate(rx + 15.5f, ry + 15.5f, 50.0f);
                    g.pose().scale(2.2f, 2.2f, 1.0f);
                    g.renderItem(outStack, 0, 0);
                    g.pose().popPose();

                    ArsenalSpec sp = ArsenalCatalog.get(rec.outputId());
                    String titleStr = outStack.getHoverName().getString();
                    g.drawString(font, titleStr, rx + 66, ry + 7, accent, false);
                    if (sp != null) {
                        String shortTrack = switch (sp.track()) {
                            case SCIENCE -> "科学侧";
                            case MAGIC -> "魔法侧";
                            case PHASE999 -> "魔神999";
                        };
                        String tierTxt = sp.tier().badge + " · " + shortTrack;
                        g.drawString(font, tierTxt, rx + 66, ry + 19, tierAccentColor(sp.tier().level), false);
                    }
                }
                // Status capsules
                g.drawString(font, mbFormed ? "§a● 结构就绪" : "§c● 缺基座/联动", rx + 66, ry + 32, 0xFFFFFFFF, false);
                if (rec.requiresBlueprint()) {
                    g.drawString(font, bpUnlocked ? "§b◆ 蓝图已解" : "§e◆ 需蓝图晶片", rx + 66, ry + 43, 0xFFFFFFFF, false);
                }
                // Segmented 12-cell Wireless IF Energy Gauge
                if (menu.stationKind.usesIfEnergy) {
                    int segs = 12;
                    int lit = Math.round(segs * Mth.clamp(ifPermyriad / 10000.0f, 0f, 1f));
                    g.drawString(font, "IF", rx + 66, ry + 54, 0xFF6CE8FF, false);
                    for (int s = 0; s < segs; s++) {
                        int sx = rx + 80 + s * 7;
                        g.fill(sx, ry + 55, sx + 5, ry + 61, s < lit ? 0xFF3CE8FF : 0xFF132636);
                    }
                }

                // 4. Right Middle Zone: 2x2 WYSIWYG Ingredient Cards (Icon + Name + Live Owned/Required!)
                int my = ry + 70;
                drawChamferPanel(g, rx, my, rw, 76, 4, subFill, sci ? 0x553CE8FF : 0x55E8BD54, accent);
                g.drawString(font, "合成材料清单", rx + 6, my + 5, 0xFFB0C8DC, false);

                int idxIng = 0;
                for (var ing : rec.ingredients()) {
                    if (idxIng >= 4) break;
                    int col = idxIng % 2;
                    int row = idxIng / 2;
                    int cx = rx + 5 + col * 84;
                    int cy = my + 17 + row * 28;
                    Item ingItem = ing.resolveItem();
                    ItemStack ist = new ItemStack(ingItem, 1);
                    int owned = countOwned(player, ingItem);
                    boolean enough = (player != null && player.isCreative()) || owned >= ing.count();

                    g.fill(cx, cy, cx + 81, cy + 25, enough ? 0x55102B24 : 0x552E1018);
                    g.fill(cx, cy, cx + 2, cy + 25, enough ? 0xFF3CE89A : 0xFFFF4868);
                    g.renderItem(ist, cx + 4, cy + 4);
                    String iname = ist.getHoverName().getString();
                    if (iname.length() > 5) iname = iname.substring(0, 5);
                    g.drawString(font, iname, cx + 22, cy + 3, 0xFFE4F0FA, false);
                    String cntStr = (player != null && player.isCreative()) ? ("×" + ing.count()) : (owned + "/" + ing.count());
                    g.drawString(font, cntStr, cx + 22, cy + 14, enough ? 0xFF56F5A8 : 0xFFFF647C, false);
                    idxIng++;
                }
            }

            // 5. Animated Progress Bar (above Craft button)
            int py = topPos + 178;
            g.fill(rx, py, rx + rw, py + 5, 0xAA0A121C);
            if (prog > 0) {
                float pf = Mth.clamp(prog / (float) total, 0f, 1f);
                g.fill(rx, py, rx + Math.round(rw * pf), py + 5, accent);
            }

            // 6. Custom Chamfered Launch Button (Zero vanilla gray button!)
            boolean canStart = canStartSelected(player);
            int cbx = leftPos + CRAFT_BTN_X, cby = topPos + CRAFT_BTN_Y;
            boolean craftHov = mouseX >= cbx && mouseX <= cbx + CRAFT_BTN_W && mouseY >= cby && mouseY <= cby + CRAFT_BTN_H;
            String btnLabel = prog > 0
                    ? String.format("正在运转 %d%%", Math.round(100f * prog / (float) total))
                    : (sci ? "启动 3D 激光打印 / 制造" : "启动咏唱仪式 / 炼成");
            drawCustomButton(g, font, cbx, cby, CRAFT_BTN_W, CRAFT_BTN_H, btnLabel, craftHov, canStart && prog == 0, sci);

            // Creative auto-build button
            if (player != null && player.isCreative()) {
                int bbx = leftPos + BUILD_BTN_X, bby = topPos + BUILD_BTN_Y;
                boolean buildHov = mouseX >= bbx && mouseX <= bbx + BUILD_BTN_W && mouseY >= bby && mouseY <= bby + BUILD_BTN_H;
                drawCustomButton(g, font, bbx, bby, BUILD_BTN_W, BUILD_BTN_H, "铺设嵌地能量基座", buildHov, true, sci);
            }
        }

        @Override
        protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
            g.drawString(font, title, 12, 9, 0xFFF0FAFF, false);
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            super.render(g, mouseX, mouseY, partialTick);
            renderTooltip(g, mouseX, mouseY);
            // Rich ingredient hover tooltip on the 2x2 cards
            if (selectedIndex >= 0 && selectedIndex < recipes.size()) {
                var rec = recipes.get(selectedIndex);
                int rx = leftPos + 132;
                int my = topPos + 100;
                Player player = Minecraft.getInstance().player;
                int idxIng = 0;
                for (var ing : rec.ingredients()) {
                    if (idxIng >= 4) break;
                    int cx = rx + 5 + (idxIng % 2) * 84;
                    int cy = my + 17 + (idxIng / 2) * 28;
                    if (mouseX >= cx && mouseX <= cx + 81 && mouseY >= cy && mouseY <= cy + 25) {
                        Item ingItem = ing.resolveItem();
                        ItemStack ist = new ItemStack(ingItem, ing.count());
                        int owned = countOwned(player, ingItem);
                        boolean enough = (player != null && player.isCreative()) || owned >= ing.count();
                        String status = enough
                                ? ("§a背包持有: " + owned + " / " + ing.count())
                                : ("§c背包持有: " + owned + " / " + ing.count() + " (材料不足)");
                        g.renderComponentTooltip(font, List.of(ist.getHoverName(), Component.literal(status)), mouseX, mouseY);
                        break;
                    }
                    idxIng++;
                }
            }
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
            int border = sc ? 0xCC3CE8FF : 0xCCC86BFF;
            int accent = sc ? 0xFF7AF4FF : 0xFFE29CFF;
            drawChamferPanel(g, leftPos, topPos, imageWidth, imageHeight, 5, 0xEE08121E, border, accent);
            drawTacticalGrid(g, leftPos + 4, topPos + 17, imageWidth - 8, imageHeight - 22, 18, sc ? 0x0F3CE8FF : 0x0FC86BFF);

            // Integrated custom capsule page tabs (P1-P4, zero overlap with title!)
            if (sc) {
                for (int p = 0; p < 4; p++) {
                    int tx = leftPos + 96 + p * 18;
                    int ty = topPos + 4;
                    boolean active = (p == menu.page);
                    boolean hov = mouseX >= tx && mouseX <= tx + 16 && mouseY >= ty && mouseY <= ty + 12;
                    int fill = active ? 0xDD1A607D : (hov ? 0x99123A4E : 0x660B1824);
                    int bCol = active ? accent : 0x663CE8FF;
                    g.fill(tx, ty, tx + 16, ty + 12, fill);
                    g.fill(tx, ty, tx + 16, ty + 1, bCol);
                    g.fill(tx, ty + 11, tx + 16, ty + 12, bCol);
                    g.drawString(font, "P" + (p + 1), tx + 3, ty + 2, active ? 0xFFFFFFFF : 0xFF9AC4D8, false);
                }
            }

            // 54 storage slots with recessed glass frame
            for (int row = 0; row < 6; row++) {
                for (int col = 0; col < 9; col++) {
                    int sx = leftPos + 7 + col * 18;
                    int sy = topPos + 17 + row * 18;
                    g.fill(sx, sy, sx + 18, sy + 18, 0x9915293D);
                    g.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0xCC060E18);
                }
            }

            // Player inventory grid
            int invY = topPos + 139;
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    int sx = leftPos + 7 + col * 18;
                    int sy = invY + row * 18;
                    g.fill(sx, sy, sx + 18, sy + 18, 0x8815293D);
                    g.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0xCC060E18);
                }
            }
            for (int col = 0; col < 9; col++) {
                int sx = leftPos + 7 + col * 18;
                int sy = invY + 58;
                g.fill(sx, sy, sx + 18, sy + 18, 0x991C3650);
                g.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0xCC060E18);
            }
        }

        @Override
        protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
            g.drawString(font, title, 8, 6, 0xFFEAF8FF, false);
            g.drawString(font, playerInventoryTitle, 8, inventoryLabelY, 0xFF9AB4C8, false);
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            super.render(g, mouseX, mouseY, partialTick);
            renderTooltip(g, mouseX, mouseY);
        }
    }
}
