package cn.aca.ultraman.client;

import cn.aca.ultraman.network.UltraNetwork;
import cn.aca.ultraman.world.SpaceTravelManager;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

public class SpaceMapScreen extends Screen {
    public SpaceMapScreen() {
        super(Component.literal("宇宙全息星图"));
    }

    @Override
    protected void init() {
        clearWidgets();
        int btnW = 196;
        int btnH = 21;
        int gapX = 12;
        int leftX = width / 2 - btnW - gapX / 2;
        int rightX = width / 2 + gapX / 2;
        int startY = 58;
        int rowPitch = 25;

        var planets = SpaceTravelManager.PLANETS;
        for (int i = 0; i < planets.size(); i++) {
            var p = planets.get(i);
            boolean rightCol = i >= 5;
            int x = rightCol ? rightX : leftX;
            int row = rightCol ? (i - 5) : i;
            int y = startY + row * rowPitch;
            String label = String.format("%s [%.2fg]", p.zhName(), p.gravityRatio());
            addRenderableWidget(Button.builder(
                    Component.literal(label),
                    btn -> {
                        PacketDistributor.sendToServer(new UltraNetwork.SpaceWarpPayload(p.id()));
                        onClose();
                    })
                    .bounds(x, y, btnW, btnH)
                    .build());
        }
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        renderBackground(gg, mouseX, mouseY, partialTick);
        gg.drawCenteredString(font, "§d深空宇宙全息星图 · 地球 / 奥特星域 / 太阳系近邻圈十大天体", width / 2, 18, 0xFFFFFFFF);
        gg.drawCenteredString(font, "§7变身状态下穿云升空（Y≥460）无缝切入深空轨道；左侧为奥特主星系，右侧为太阳系五大天体",
                width / 2, 33, 0xFFB8C7E0);
        gg.drawCenteredString(font, "§b◈ 地球与奥特主星域", width / 2 - 104, 46, 0xFF70D8FF);
        gg.drawCenteredString(font, "§6◈ 第一环 · 太阳系近邻圈", width / 2 + 104, 46, 0xFFFFCC66);
        super.render(gg, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
