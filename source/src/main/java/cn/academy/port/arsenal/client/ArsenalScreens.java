package cn.academy.port.arsenal.client;

import cn.academy.port.arsenal.ArsenalPayloads;
import cn.academy.port.arsenal.ArsenalRegistries;
import cn.academy.port.arsenal.ArsenalTrack;
import cn.academy.port.arsenal.crafting.ArsenalRecipeRegistry;
import cn.academy.port.arsenal.menu.ArsenalStationMenu;
import cn.academy.port.arsenal.menu.SpatialStorageMenu;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Custom GUI Screens for:
 * 1. {@link StationScreen}: All 9 Arsenal manufacturing/ritual/endgame stations (3D item previews, ingredient status,
 *    IF wireless energy bar, multiblock formation diagnostic, and Start Manufacture / Ritual action).
 * 2. {@link SpatialScreen}: 54-slot (6x9) Paged Quantum / Dimensional Storage container with 4-page tabs.
 */
public final class ArsenalScreens {
    private ArsenalScreens() {}

    public static final class StationScreen extends AbstractContainerScreen<ArsenalStationMenu> {
        private List<ArsenalRecipeRegistry.StationRecipe> recipes = List.of();
        private int selectedIndex = 0;
        private int scrollOffset = 0;
        private static final int VISIBLE_ROWS = 6;

        public StationScreen(ArsenalStationMenu menu, Inventory inv, Component title) {
            super(menu, inv, title);
            this.imageWidth = 256;
            this.imageHeight = 186;
        }

        @Override
        protected void init() {
            super.init();
            this.recipes = ArsenalRecipeRegistry.forStationIncludingCompatible(menu.stationKind);
            this.selectedIndex = 0;
            this.scrollOffset = 0;

            addRenderableWidget(Button.builder(Component.literal("▲"), b -> {
                if (scrollOffset > 0) scrollOffset--;
            }).bounds(leftPos + 98, topPos + 24, 16, 14).build());

            addRenderableWidget(Button.builder(Component.literal("▼"), b -> {
                if (scrollOffset + VISIBLE_ROWS < recipes.size()) scrollOffset++;
            }).bounds(leftPos + 98, topPos + 138, 16, 14).build());

            String btnText = menu.stationKind.track == ArsenalTrack.SCIENCE ? "启动3D激光打印 / 制造" : "启动咏唱仪式 / 炼成";
            addRenderableWidget(Button.builder(Component.literal(btnText), b -> {
                if (selectedIndex >= 0 && selectedIndex < recipes.size()) {
                    var rec = recipes.get(selectedIndex);
                    PacketDistributor.sendToServer(new ArsenalPayloads.StationAction(menu.pos, "craft", rec.outputId(), 0));
                }
            }).bounds(leftPos + 122, topPos + 154, 124, 20).build());

            if (Minecraft.getInstance().player != null && Minecraft.getInstance().player.isCreative()) {
                addRenderableWidget(Button.builder(Component.literal("构筑阵列底座"), b -> {
                    PacketDistributor.sendToServer(new ArsenalPayloads.StationAction(menu.pos, "autobuild", "", 0));
                }).bounds(leftPos + 10, topPos + 156, 84, 18).build());
            }
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            int listX = leftPos + 10;
            int listY = topPos + 24;
            if (mouseX >= listX && mouseX <= listX + 86 && mouseY >= listY && mouseY <= listY + VISIBLE_ROWS * 21) {
                int idx = scrollOffset + (int) ((mouseY - listY) / 21);
                if (idx >= 0 && idx < recipes.size()) {
                    selectedIndex = idx;
                    return true;
                }
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }

        @Override
        public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
            if (scrollY < 0 && scrollOffset + VISIBLE_ROWS < recipes.size()) {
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
            int bg = sci ? 0xEC091521 : 0xEC161022;
            int border = sci ? 0xFF3CE8FF : 0xFFFFD45A;

            g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, bg);
            g.fill(leftPos, topPos, leftPos + imageWidth, topPos + 2, border);
            g.fill(leftPos, topPos + imageHeight - 2, leftPos + imageWidth, topPos + imageHeight, border);

            // Left recipe list panel
            int lx = leftPos + 10;
            int ly = topPos + 24;
            g.fill(lx - 1, ly - 1, lx + 86, ly + VISIBLE_ROWS * 21 + 1, 0x99040A10);

            for (int row = 0; row < VISIBLE_ROWS; row++) {
                int idx = scrollOffset + row;
                if (idx >= recipes.size()) break;
                var rec = recipes.get(idx);
                int ry = ly + row * 21;
                boolean sel = (idx == selectedIndex);
                g.fill(lx, ry, lx + 85, ry + 19, sel ? (sci ? 0x88246888 : 0x886E4E1C) : 0x44121E2A);
                Item outItem = ArsenalRegistries.item(rec.outputId());
                if (outItem != null) {
                    ItemStack st = new ItemStack(outItem);
                    g.renderItem(st, lx + 2, ry + 1);
                    String name = st.getHoverName().getString();
                    if (name.length() > 5) name = name.substring(0, 5);
                    g.drawString(font, name, lx + 22, ry + 6, sel ? 0xFFFFFFFF : 0xFFC8DCE8, false);
                }
            }

            // Right detail & telemetry panel
            int dx = leftPos + 122;
            int dy = topPos + 24;
            g.fill(dx, dy, leftPos + 246, topPos + 148, 0x77050B12);

            int prog = menu.data.get(0);
            int total = Math.max(1, menu.data.get(1));
            int ifPermyriad = menu.data.get(2);
            boolean mbFormed = menu.data.get(3) == 1;
            boolean bpUnlocked = menu.data.get(4) == 1;

            g.drawString(font, mbFormed ? "§a● 结构/联动完整" : "§c● 多方块或联动未就绪", dx + 4, dy + 4, 0xFFFFFFFF, false);

            if (menu.stationKind.usesIfEnergy) {
                g.drawString(font, "无线 IF 储能:", dx + 4, dy + 17, 0xFF7ADFFF, false);
                g.fill(dx + 72, dy + 18, dx + 120, dy + 24, 0xFF102230);
                int fillW = Math.round(48 * Mth.clamp(ifPermyriad / 10000.0f, 0f, 1f));
                g.fill(dx + 72, dy + 18, dx + 72 + fillW, dy + 24, 0xFF3CE8FF);
            }

            if (selectedIndex >= 0 && selectedIndex < recipes.size()) {
                var rec = recipes.get(selectedIndex);
                Item outItem = ArsenalRegistries.item(rec.outputId());
                if (outItem != null) {
                    ItemStack outStack = new ItemStack(outItem, rec.outputCount());
                    g.renderItem(outStack, dx + 4, dy + 30);
                    g.drawString(font, outStack.getHoverName(), dx + 24, dy + 34, border, false);
                }
                if (rec.requiresBlueprint()) {
                    g.drawString(font, bpUnlocked ? "§a[蓝图已载入]" : "§e[需蓝图晶片解锁]", dx + 4, dy + 49, 0xFFFFFFFF, false);
                }
                int iy = dy + 62;
                g.drawString(font, "所需材料:", dx + 4, iy, 0xFFA8C0D0, false);
                int col = 0;
                for (var ing : rec.ingredients()) {
                    Item ingItem = ing.resolveItem();
                    ItemStack ist = new ItemStack(ingItem, ing.count());
                    int ix = dx + 4 + (col % 4) * 29;
                    int iry = iy + 11 + (col / 4) * 22;
                    g.renderItem(ist, ix, iry);
                    g.renderItemDecorations(font, ist, ix, iry);
                    col++;
                }
            }

            // Active progress bar
            if (prog > 0) {
                float pf = Mth.clamp(prog / (float) total, 0f, 1f);
                g.fill(dx + 4, topPos + 136, leftPos + 242, topPos + 144, 0xFF111C28);
                g.fill(dx + 4, topPos + 136, dx + 4 + Math.round(116 * pf), topPos + 144, border);
            }
        }

        @Override
        protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
            g.drawString(font, title, 10, 8, 0xFFEAF8FF, false);
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            super.render(g, mouseX, mouseY, partialTick);
            renderTooltip(g, mouseX, mouseY);
            // Ingredient hover tooltips with item name & player's live inventory count!
            if (selectedIndex >= 0 && selectedIndex < recipes.size()) {
                var rec = recipes.get(selectedIndex);
                int dx = leftPos + 122;
                int dy = topPos + 24;
                int iy = dy + 62;
                int col = 0;
                var player = Minecraft.getInstance().player;
                for (var ing : rec.ingredients()) {
                    int ix = dx + 4 + (col % 4) * 29;
                    int iry = iy + 11 + (col / 4) * 22;
                    if (mouseX >= ix && mouseX < ix + 18 && mouseY >= iry && mouseY < iry + 18) {
                        Item ingItem = ing.resolveItem();
                        ItemStack ist = new ItemStack(ingItem, ing.count());
                        int owned = 0;
                        if (player != null) {
                            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                                ItemStack ps = player.getInventory().getItem(i);
                                if (ps.is(ingItem)) owned += ps.getCount();
                            }
                        }
                        boolean enough = (player != null && player.isCreative()) || owned >= ing.count();
                        String status = enough
                                ? ("§a持有: " + owned + " / " + ing.count())
                                : ("§c持有: " + owned + " / " + ing.count() + " (不足)");
                        g.renderComponentTooltip(font, List.of(
                                ist.getHoverName(),
                                Component.literal(status)
                        ), mouseX, mouseY);
                        break;
                    }
                    col++;
                }
            }
        }
    }

    public static final class SpatialScreen extends AbstractContainerScreen<SpatialStorageMenu> {
        public SpatialScreen(SpatialStorageMenu menu, Inventory inv, Component title) {
            super(menu, inv, title);
            this.imageWidth = 176;
            this.imageHeight = 222;
            this.inventoryLabelY = this.imageHeight - 94;
        }

        @Override
        protected void init() {
            super.init();
            if (menu.isSpatialCase) {
                for (int p = 0; p < 4; p++) {
                    final int targetPage = p;
                    Button tab = Button.builder(Component.literal("P" + (p + 1)), b -> {
                        PacketDistributor.sendToServer(new ArsenalPayloads.StationAction(BlockPos.ZERO, "spatial_page", "", targetPage));
                    }).bounds(leftPos + 100 + p * 18, topPos + 3, 17, 13).build();
                    tab.active = (p != menu.page);
                    addRenderableWidget(tab);
                }
            }
        }

        @Override
        protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
            int accent = menu.isSpatialCase ? 0xFF3CE8FF : 0xFFC86BFF;
            g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xEE0B1420);
            g.fill(leftPos, topPos, leftPos + imageWidth, topPos + 2, accent);

            // 54 storage slots grid
            for (int row = 0; row < 6; row++) {
                for (int col = 0; col < 9; col++) {
                    int sx = leftPos + 7 + col * 18;
                    int sy = topPos + 17 + row * 18;
                    g.fill(sx, sy, sx + 18, sy + 18, 0xAA162638);
                    g.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0xCC09121C);
                }
            }

            // Player inventory grid
            int invY = topPos + 139;
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    int sx = leftPos + 7 + col * 18;
                    int sy = invY + row * 18;
                    g.fill(sx, sy, sx + 18, sy + 18, 0xAA162638);
                    g.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0xCC09121C);
                }
            }
            for (int col = 0; col < 9; col++) {
                int sx = leftPos + 7 + col * 18;
                int sy = invY + 58;
                g.fill(sx, sy, sx + 18, sy + 18, 0xAA162638);
                g.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0xCC09121C);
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
