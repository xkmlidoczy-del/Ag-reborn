package cn.academy.port.arsenal.client;

import cn.academy.port.arsenal.ArsenalCatalog;
import cn.academy.port.arsenal.ArsenalPayloads;
import cn.academy.port.arsenal.ArsenalRegistries;
import cn.academy.port.arsenal.ArsenalSpec;
import cn.academy.port.arsenal.ArsenalTrack;
import cn.academy.port.arsenal.crafting.ArsenalRecipeRegistry;
import cn.academy.port.arsenal.menu.ArsenalStationMenu;
import cn.academy.port.arsenal.menu.SpatialStorageMenu;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.List;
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
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Phase-1 Bespoke Art-Backed Interactive UIs for Arsenal-999:
 * 1. {@link StationScreen}:
 *    - Science Theme (384x256 @ 2x HiDPI Nano Banana CAD Blueprint Bay):
 *      Central 360-degree mouse-draggable 3D holographic chamber, 4 flanking hexagonal PCB-wired satellite ingredient pods
 *      with flowing energy pulses, vertical oscilloscope IF telemetry column, bottom horizontal 9-card blueprint dock carousel,
 *      and chamfered launch actuator.
 *    - Magic Theme (384x256 @ 2x HiDPI Nano Banana Open Grimoire x Brass Astrolabe):
 *      Left antique parchment index with dark sepia ink & book pagination, right obsidian-and-brass astrolabe chamber with
 *      central 360-degree draggable 3D summoning focus, 4 orbital brass diamond ingredient star-nodes with converging golden
 *      starlight motes, and an embossed crimson wax-seal chant trigger button.
 * 2. {@link SpatialScreen}:
 *    - Chamfered glass 54x4 (216-slot) Quantum Spatial Case & Dimensional Pocket UI with integrated capsule page tabs.
 */
public final class ArsenalScreens {
    private static final ResourceLocation UI_SCIENCE_BAY =
            ResourceLocation.fromNamespaceAndPath("academy", "textures/gui/arsenal_ui_science_bay.png");
    private static final ResourceLocation UI_MAGIC_GRIMOIRE =
            ResourceLocation.fromNamespaceAndPath("academy", "textures/gui/arsenal_ui_magic_grimoire.png");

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

    public static final class StationScreen extends AbstractContainerScreen<ArsenalStationMenu> {
        private List<ArsenalRecipeRegistry.StationRecipe> recipes = List.of();
        private int selectedIndex = 0;
        private int scrollOffset = 0;

        // Interactive 360° 3D Turntable Inspector state
        private float previewYaw = -32.0f;
        private float previewPitch = 14.0f;
        private float previewZoom = 1.0f;
        private boolean dragging3d = false;
        private boolean autoSpin = true;

        // Exact measured coordinates on 384x256 Science Bay backdrop
        private static final int SCI_CHAMBER_X = 192, SCI_CHAMBER_Y = 114, SCI_CHAMBER_R = 47;
        private static final int[][] SCI_PODS = {{84, 72}, {84, 155}, {300, 72}, {300, 155}};
        private static final int SCI_DOCK_VISIBLE = 9;
        private static final int SCI_DOCK_X = 76, SCI_DOCK_Y = 204, SCI_DOCK_STEP = 26;
        private static final int SCI_LAUNCH_X = 142, SCI_LAUNCH_Y = 175, SCI_LAUNCH_W = 100, SCI_LAUNCH_H = 18;
        private static final int SCI_BUILD_X = 20, SCI_BUILD_Y = 206, SCI_BUILD_W = 38, SCI_BUILD_H = 18;

        // Exact measured coordinates on 384x256 Magic Grimoire & Astrolabe backdrop
        private static final int MAG_VISIBLE_ROWS = 7;
        private static final int MAG_LIST_X = 40, MAG_LIST_Y = 48, MAG_LIST_W = 112, MAG_ROW_H = 22;
        private static final int MAG_CHAMBER_X = 275, MAG_CHAMBER_Y = 126, MAG_CHAMBER_R = 32;
        private static final int[][] MAG_NODES = {{228, 76}, {322, 76}, {228, 176}, {322, 176}};
        private static final int MAG_SEAL_X = 275, MAG_SEAL_Y = 204, MAG_SEAL_R = 18;
        private static final int MAG_BUILD_X = 40, MAG_BUILD_Y = 207, MAG_BUILD_W = 46, MAG_BUILD_H = 16;

        public StationScreen(ArsenalStationMenu menu, Inventory inv, Component title) {
            super(menu, inv, title);
            this.imageWidth = 384;
            this.imageHeight = 256;
        }

        private boolean isScience() {
            return menu.stationKind.track == ArsenalTrack.SCIENCE;
        }

        @Override
        protected void init() {
            super.init();
            this.recipes = ArsenalRecipeRegistry.forStationIncludingCompatible(menu.stationKind);
            this.selectedIndex = 0;
            this.scrollOffset = 0;
            this.previewYaw = -32.0f;
            this.previewPitch = 14.0f;
            this.previewZoom = 1.0f;
            this.autoSpin = true;
        }

        private boolean isInside3dChamber(double mx, double my) {
            double cx = leftPos + (isScience() ? SCI_CHAMBER_X : MAG_CHAMBER_X);
            double cy = topPos + (isScience() ? SCI_CHAMBER_Y : MAG_CHAMBER_Y);
            double r = isScience() ? SCI_CHAMBER_R : (MAG_CHAMBER_R + 4);
            double dx = mx - cx, dy = my - cy;
            return dx * dx + dy * dy <= r * r;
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
            Player p = Minecraft.getInstance().player;

            // 0. Interactive 360° 3D Chamber drag start (double-click resets auto-spin)
            if (isInside3dChamber(mouseX, mouseY)) {
                dragging3d = true;
                autoSpin = false;
                return true;
            }

            if (isScience()) {
                // 1a. Science Horizontal Blueprint Dock cards
                int dy = topPos + SCI_DOCK_Y;
                if (mouseY >= dy && mouseY <= dy + 22) {
                    // Left carousel arrow
                    if (mouseX >= leftPos + 63 && mouseX <= leftPos + 74) {
                        if (scrollOffset > 0) {
                            scrollOffset--;
                            playClickSound();
                        }
                        return true;
                    }
                    // Right carousel arrow
                    if (mouseX >= leftPos + 310 && mouseX <= leftPos + 321) {
                        int maxS = Math.max(0, recipes.size() - SCI_DOCK_VISIBLE);
                        if (scrollOffset < maxS) {
                            scrollOffset++;
                            playClickSound();
                        }
                        return true;
                    }
                    // 9 Horizontal Blueprint Cards
                    for (int i = 0; i < SCI_DOCK_VISIBLE; i++) {
                        int cx = leftPos + SCI_DOCK_X + i * SCI_DOCK_STEP;
                        if (mouseX >= cx && mouseX <= cx + 23) {
                            int idx = scrollOffset + i;
                            if (idx >= 0 && idx < recipes.size()) {
                                selectedIndex = idx;
                                playClickSound();
                                return true;
                            }
                        }
                    }
                }
                // 1b. Science Launch Actuator Button
                int lx = leftPos + SCI_LAUNCH_X, ly = topPos + SCI_LAUNCH_Y;
                if (mouseX >= lx && mouseX <= lx + SCI_LAUNCH_W && mouseY >= ly && mouseY <= ly + SCI_LAUNCH_H) {
                    if (selectedIndex >= 0 && selectedIndex < recipes.size()) {
                        var rec = recipes.get(selectedIndex);
                        playClickSound();
                        PacketDistributor.sendToServer(new ArsenalPayloads.StationAction(menu.pos, "craft", rec.outputId(), 0));
                        return true;
                    }
                }
                // 1c. Creative Foundation Builder
                if (p != null && p.isCreative()) {
                    int bx = leftPos + SCI_BUILD_X, by = topPos + SCI_BUILD_Y;
                    if (mouseX >= bx && mouseX <= bx + SCI_BUILD_W && mouseY >= by && mouseY <= by + SCI_BUILD_H) {
                        playClickSound();
                        PacketDistributor.sendToServer(new ArsenalPayloads.StationAction(menu.pos, "autobuild", "", 0));
                        return true;
                    }
                }
            } else {
                // 2a. Magic Parchment Book Recipe Rows
                int lx = leftPos + MAG_LIST_X, ly = topPos + MAG_LIST_Y;
                if (mouseX >= lx && mouseX <= lx + MAG_LIST_W && mouseY >= ly && mouseY <= ly + MAG_VISIBLE_ROWS * MAG_ROW_H) {
                    int idx = scrollOffset + (int) ((mouseY - ly) / MAG_ROW_H);
                    if (idx >= 0 && idx < recipes.size()) {
                        selectedIndex = idx;
                        playClickSound();
                        return true;
                    }
                }
                // 2b. Parchment Page Prev / Next buttons
                int py = topPos + 207;
                if (mouseY >= py && mouseY <= py + 16) {
                    if (mouseX >= leftPos + 92 && mouseX <= leftPos + 114) {
                        if (scrollOffset > 0) {
                            scrollOffset = Math.max(0, scrollOffset - MAG_VISIBLE_ROWS);
                            playClickSound();
                        }
                        return true;
                    }
                    if (mouseX >= leftPos + 132 && mouseX <= leftPos + 154) {
                        int maxS = Math.max(0, recipes.size() - MAG_VISIBLE_ROWS);
                        if (scrollOffset < maxS) {
                            scrollOffset = Math.min(maxS, scrollOffset + MAG_VISIBLE_ROWS);
                            playClickSound();
                        }
                        return true;
                    }
                }
                // 2c. Crimson Wax Seal Ritual Trigger Button (circular hitbox!)
                double sx = leftPos + MAG_SEAL_X, sy = topPos + MAG_SEAL_Y;
                if ((mouseX - sx) * (mouseX - sx) + (mouseY - sy) * (mouseY - sy) <= (MAG_SEAL_R + 2) * (MAG_SEAL_R + 2)) {
                    if (selectedIndex >= 0 && selectedIndex < recipes.size()) {
                        var rec = recipes.get(selectedIndex);
                        playClickSound();
                        PacketDistributor.sendToServer(new ArsenalPayloads.StationAction(menu.pos, "craft", rec.outputId(), 0));
                        return true;
                    }
                }
                // 2d. Creative Altar Pad Builder
                if (p != null && p.isCreative()) {
                    int bx = leftPos + MAG_BUILD_X, by = topPos + MAG_BUILD_Y;
                    if (mouseX >= bx && mouseX <= bx + MAG_BUILD_W && mouseY >= by && mouseY <= by + MAG_BUILD_H) {
                        playClickSound();
                        PacketDistributor.sendToServer(new ArsenalPayloads.StationAction(menu.pos, "autobuild", "", 0));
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
            // Scroll inside 3D Chamber -> Zoom 3D Model!
            if (isInside3dChamber(mouseX, mouseY)) {
                previewZoom = Mth.clamp(previewZoom + (float) scrollY * 0.12f, 0.65f, 1.65f);
                return true;
            }
            int visible = isScience() ? SCI_DOCK_VISIBLE : MAG_VISIBLE_ROWS;
            int maxScroll = Math.max(0, recipes.size() - visible);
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
            long ms = System.currentTimeMillis();
            if (autoSpin) {
                previewYaw = (ms % 14000L) / 14000.0f * 360.0f;
            }
            Player player = Minecraft.getInstance().player;

            RenderSystem.enableBlend();
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            if (isScience()) {
                renderScienceBay(g, player, ms, mouseX, mouseY);
            } else {
                renderMagicGrimoire(g, player, ms, mouseX, mouseY);
            }
        }

        private void renderScienceBay(GuiGraphics g, Player player, long ms, int mouseX, int mouseY) {
            // 1. Crisp 2x HiDPI Nano Banana Academy City CAD Blueprint Frame (768x512 -> 384x256)
            g.blit(UI_SCIENCE_BAY, leftPos, topPos, 384, 256, 0, 0, 768, 512, 768, 512);

            int prog = menu.data.get(0);
            int total = Math.max(1, menu.data.get(1));
            int ifPermyriad = menu.data.get(2);
            boolean mbFormed = menu.data.get(3) == 1;
            boolean bpUnlocked = menu.data.get(4) == 1;

            // Top-left crisp station badge + Top-center selected item hero banner
            g.drawString(font, title, leftPos + 22, topPos + 19, 0xFF9CF2FF, false);

            // 2. Central Holographic 3D Chamber (x=192, y=114, r=47)
            int chX = leftPos + SCI_CHAMBER_X;
            int chY = topPos + SCI_CHAMBER_Y;
            // Subtle animated holographic scanline sweeping vertically inside chamber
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

                    // True Interactive 360° 3D Model Render (generous hero scale inside chamber!)
                    float sc = 68.0f * previewZoom;
                    renderInteractive3dModel(g, outStack, chX, chY + 2, sc, previewYaw, previewPitch);

                    if (dragging3d) {
                        String hint = "360° 旋转检视中";
                        g.drawString(font, hint, chX - font.width(hint) / 2, chY + 38, 0xCC9AF4FF, false);
                    }
                }

                // 3. 4 Flanking Hexagonal Satellite Ingredient Pods with Animated PCB Energy Pulses!
                int idxIng = 0;
                for (var ing : rec.ingredients()) {
                    if (idxIng >= 4) break;
                    int px = leftPos + SCI_PODS[idxIng][0];
                    int py = topPos + SCI_PODS[idxIng][1];
                    Item ingItem = ing.resolveItem();
                    ItemStack ist = new ItemStack(ingItem, 1);
                    int owned = countOwned(player, ingItem);
                    boolean enough = (player != null && player.isCreative()) || owned >= ing.count();

                    // Item 3D icon centered inside hex pod
                    g.renderItem(ist, px - 8, py - 11);

                    // Crisp count pill below icon inside hex pod
                    String cntStr = (player != null && player.isCreative()) ? ("×" + ing.count()) : (owned + "/" + ing.count());
                    int cw = font.width(cntStr);
                    g.fill(px - cw / 2 - 3, py + 7, px + cw / 2 + 3, py + 17, enough ? 0xCC0A2E28 : 0xCC38101A);
                    g.drawString(font, cntStr, px - cw / 2, py + 8, enough ? 0xFF64FFB8 : 0xFFFF6C84, false);

                    // Animated PCB energy photon gliding from pod toward central 3D chamber!
                    float pulseFrac = ((ms + idxIng * 420L) % 1600L) / 1600.0f;
                    int startX = idxIng < 2 ? (px + 25) : (px - 25);
                    int endX = idxIng < 2 ? (chX - 49) : (chX + 49);
                    int dotX = Math.round(Mth.lerp(pulseFrac, startX, endX));
                    int dotY = Math.round(Mth.lerp(pulseFrac, py, chY + (idxIng % 2 == 0 ? -12 : 12)));
                    drawPulseDot(g, dotX, dotY,
                            enough ? 0xFF8CF8FF : 0xFFFF5874,
                            enough ? 0x553CE8FF : 0x55FF3050);
                    idxIng++;
                }
            }

            // 4. Upper-Right Slim Vertical Telemetry Bay (x=335..360, y=26..102)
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
            // Compact telemetry status LEDs below vertical bay (x=332..365, y=108..134)
            g.drawString(font, mbFormed ? "§a●基座" : "§c●缺基", leftPos + 332, topPos + 109, 0xFFFFFFFF, false);
            if (selectedIndex >= 0 && selectedIndex < recipes.size() && recipes.get(selectedIndex).requiresBlueprint()) {
                g.drawString(font, bpUnlocked ? "§b◆蓝图" : "§e◆需芯", leftPos + 332, topPos + 121, 0xFFFFFFFF, false);
            }

            // 5. Central Launch Actuator Button (x=142..242, y=175..193)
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

            // 6. Bottom Horizontal 9-Card Blueprint Carousel Dock (x=64..320, y=204..226)
            int dy = topPos + SCI_DOCK_Y;
            boolean canPrev = scrollOffset > 0;
            boolean canNext = scrollOffset + SCI_DOCK_VISIBLE < recipes.size();
            g.drawString(font, "‹", leftPos + 67, dy + 7, canPrev ? 0xFF7CF4FF : 0xFF365062, false);
            g.drawString(font, "›", leftPos + 313, dy + 7, canNext ? 0xFF7CF4FF : 0xFF365062, false);

            for (int i = 0; i < SCI_DOCK_VISIBLE; i++) {
                int idx = scrollOffset + i;
                if (idx >= recipes.size()) break;
                var rec = recipes.get(idx);
                int cx = leftPos + SCI_DOCK_X + i * SCI_DOCK_STEP;
                boolean sel = (idx == selectedIndex);
                boolean hov = mouseX >= cx && mouseX <= cx + 23 && mouseY >= dy && mouseY <= dy + 22;
                ArsenalSpec sp = ArsenalCatalog.get(rec.outputId());
                int tCol = tierAccentColor(sp != null ? sp.tier().level : 1);

                g.fill(cx, dy, cx + 23, dy + 22, sel ? 0xCC185A78 : (hov ? 0x99123B52 : 0x66081724));
                g.fill(cx, dy, cx + 23, dy + 2, tCol);
                if (sel) {
                    g.fill(cx, dy + 21, cx + 23, dy + 22, 0xFF88F8FF);
                    g.fill(cx, dy, cx + 1, dy + 22, 0xFF88F8FF);
                    g.fill(cx + 22, dy, cx + 23, dy + 22, 0xFF88F8FF);
                }
                Item outItem = ArsenalRegistries.item(rec.outputId());
                if (outItem != null) {
                    g.renderItem(new ItemStack(outItem), cx + 3, dy + 4);
                }
            }

            // Creative Foundation chip at bottom-left
            if (player != null && player.isCreative()) {
                int bx = leftPos + SCI_BUILD_X, by = topPos + SCI_BUILD_Y;
                boolean bh = mouseX >= bx && mouseX <= bx + SCI_BUILD_W && mouseY >= by && mouseY <= by + SCI_BUILD_H;
                drawChamferPanel(g, bx, by, SCI_BUILD_W, SCI_BUILD_H, 3, bh ? 0xDD1A5E7A : 0xBB0D3044, 0xFF3CE8FF, 0xFF7CF4FF);
                g.drawString(font, "基座", bx + (SCI_BUILD_W - font.width("基座")) / 2, by + 5, 0xFFE6FAFF, false);
            }
        }

        private void renderMagicGrimoire(GuiGraphics g, Player player, long ms, int mouseX, int mouseY) {
            // 1. Crisp 2x HiDPI Nano Banana Open Grimoire & Obsidian Brass Astrolabe (768x512 -> 384x256)
            g.blit(UI_MAGIC_GRIMOIRE, leftPos, topPos, 384, 256, 0, 0, 768, 512, 768, 512);

            int prog = menu.data.get(0);
            int total = Math.max(1, menu.data.get(1));
            boolean mbFormed = menu.data.get(3) == 1;

            // 2. Left Antique Parchment Page (Dark Sepia Ink Typography!)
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
                    g.renderItem(st, lx + 5, ry + 2);
                    String name = st.getHoverName().getString();
                    g.drawString(font, name, lx + 25, ry + 6, sel ? 0xFF28120A : 0xFF4A2E1B, false);
                    ArsenalSpec sp = ArsenalCatalog.get(rec.outputId());
                    if (sp != null) {
                        String roman = switch (sp.tier().level) {
                            case 1 -> "I";
                            case 2 -> "II";
                            case 3 -> "III";
                            case 4 -> "IV";
                            default -> "0";
                        };
                        g.drawString(font, roman, lx + MAG_LIST_W - font.width(roman) - 4, ry + 6, tierSepiaColor(sp.tier().level), false);
                    }
                }
            }

            // Book pagination controls at bottom of parchment page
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

            // 3. Right Obsidian & Brass Astrolabe Chamber (center x=275, y=126)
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

                    // True Interactive 360° 3D Summoning Focus Model!
                    float sc = 52.0f * previewZoom;
                    renderInteractive3dModel(g, outStack, cx, cy + 1, sc, previewYaw, previewPitch);

                    if (dragging3d) {
                        String hint = "360° 端详中";
                        g.drawString(font, hint, cx - font.width(hint) / 2, cy + 29, 0xDDFFE28A, false);
                    }
                }

                // 4. 4 Orbital Brass Diamond Star-Nodes with Converging Golden Starlight Motes!
                int idxIng = 0;
                for (var ing : rec.ingredients()) {
                    if (idxIng >= 4) break;
                    int nx = leftPos + MAG_NODES[idxIng][0];
                    int ny = topPos + MAG_NODES[idxIng][1];
                    Item ingItem = ing.resolveItem();
                    ItemStack ist = new ItemStack(ingItem, 1);
                    int owned = countOwned(player, ingItem);
                    boolean enough = (player != null && player.isCreative()) || owned >= ing.count();

                    // Recessed obsidian circular jewel backing on the brass node
                    g.fill(nx - 11, ny - 11, nx + 11, ny + 11, enough ? 0xCC1C1428 : 0xCC301018);
                    g.fill(nx - 11, ny - 11, nx + 11, ny - 10, enough ? 0xFFE6B84C : 0xFFFF5268);
                    g.fill(nx - 11, ny + 10, nx + 11, ny + 11, enough ? 0xFFE6B84C : 0xFFFF5268);
                    g.renderItem(ist, nx - 8, ny - 8);

                    String cntStr = (player != null && player.isCreative()) ? ("×" + ing.count()) : (owned + "/" + ing.count());
                    int cw = font.width(cntStr);
                    g.fill(nx - cw / 2 - 2, ny + 12, nx + cw / 2 + 2, ny + 22, 0xCC120A18);
                    g.drawString(font, cntStr, nx - cw / 2, ny + 13, enough ? 0xFFFFDF7A : 0xFFFF687C, false);

                    // Golden starlight mote gliding radially along the astrolabe diagonal into central focus!
                    float f = ((ms + idxIng * 480L) % 1800L) / 1800.0f;
                    int mx = Math.round(Mth.lerp(f, nx, cx));
                    int my = Math.round(Mth.lerp(f, ny, cy));
                    drawPulseDot(g, mx, my,
                            enough ? 0xFFFFEA98 : 0xFFFF5872,
                            enough ? 0x55E6B03C : 0x55C82840);
                    idxIng++;
                }
            }

            // 5. Bottom-Center Embossed Crimson Wax Seal Ritual Trigger (x=275, y=204, r=18)
            int sx = leftPos + MAG_SEAL_X, sy = topPos + MAG_SEAL_Y;
            boolean canStart = canStartSelected(player);
            boolean sealHov = (mouseX - sx) * (mouseX - sx) + (mouseY - sy) * (mouseY - sy) <= MAG_SEAL_R * MAG_SEAL_R;
            if (sealHov && canStart) {
                g.fill(sx - 12, sy - 12, sx + 12, sy + 12, 0x38FFD866);
            }
            if (prog > 0) {
                // Golden circular progress halo dots around wax seal!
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
            // Custom typography rendered inside renderBg aligned to Nano Banana artwork
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            super.render(g, mouseX, mouseY, partialTick);
            renderTooltip(g, mouseX, mouseY);
            if (selectedIndex < 0 || selectedIndex >= recipes.size()) return;
            Player player = Minecraft.getInstance().player;

            // Hover tooltips on 4 satellite ingredient pods/nodes
            var rec = recipes.get(selectedIndex);
            int[][] coords = isScience() ? SCI_PODS : MAG_NODES;
            int hitR = isScience() ? 20 : 14;
            int idxIng = 0;
            for (var ing : rec.ingredients()) {
                if (idxIng >= 4) break;
                int px = leftPos + coords[idxIng][0];
                int py = topPos + coords[idxIng][1];
                if (Math.abs(mouseX - px) <= hitR && Math.abs(mouseY - py) <= hitR) {
                    Item ingItem = ing.resolveItem();
                    ItemStack ist = new ItemStack(ingItem, ing.count());
                    int owned = countOwned(player, ingItem);
                    boolean enough = (player != null && player.isCreative()) || owned >= ing.count();
                    String status = enough
                            ? ("§a背包持有: " + owned + " / " + ing.count())
                            : ("§c背包持有: " + owned + " / " + ing.count() + " (材料不足)");
                    g.renderComponentTooltip(font, List.of(ist.getHoverName(), Component.literal(status)), mouseX, mouseY);
                    return;
                }
                idxIng++;
            }

            // Science bottom horizontal blueprint dock hover tooltips
            if (isScience()) {
                int dy = topPos + SCI_DOCK_Y;
                if (mouseY >= dy && mouseY <= dy + 22) {
                    for (int i = 0; i < SCI_DOCK_VISIBLE; i++) {
                        int idx = scrollOffset + i;
                        if (idx >= recipes.size()) break;
                        int cx = leftPos + SCI_DOCK_X + i * SCI_DOCK_STEP;
                        if (mouseX >= cx && mouseX <= cx + 23) {
                            var dRec = recipes.get(idx);
                            Item outItem = ArsenalRegistries.item(dRec.outputId());
                            if (outItem != null) {
                                ItemStack st = new ItemStack(outItem);
                                g.renderComponentTooltip(font, List.of(
                                        st.getHoverName(),
                                        Component.translatable("tooltip.academy.arsenal." + dRec.outputId())
                                ), mouseX, mouseY);
                            }
                            return;
                        }
                    }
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

            for (int row = 0; row < 6; row++) {
                for (int col = 0; col < 9; col++) {
                    int sx = leftPos + 7 + col * 18;
                    int sy = topPos + 17 + row * 18;
                    g.fill(sx, sy, sx + 18, sy + 18, 0x9915293D);
                    g.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0xCC060E18);
                }
            }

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
