package cn.aca.ultraman.client;

import cn.aca.ultraman.network.UltraNetwork;
import cn.aca.ultraman.world.CosmicTransitionMath;
import cn.aca.ultraman.world.SpaceTravelManager;
import cn.aca.ultraman.world.SpaceTravelManager.PlanetTarget;
import cn.aca.ultraman.world.UltraDimensions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 16 星域三环立体宇宙全息星图：
 * - 左列（内环）：地球与太阳系近邻圈（6）
 * - 中列（中环）：奥特主星域与棱镜水晶星（5）
 * - 右列（外环）：破碎与远星外环（5）
 * 显示每颗星球的环标、特殊标签（[破碎]/[双星]/[三日]/[棱镜]/[黑日]/[高重]）、重力、距离与 G4 航时 ETA。
 */
public class SpaceMapScreen extends Screen {
    private static final Set<String> INNER_RING_IDS = Set.of(
            "overworld", "solar_moon", "solar_venus", "solar_mars", "solar_europa", "solar_saturn_titan"
    );
    private static final Set<String> OUTER_RING_IDS = Set.of(
            "planet_namek", "planet_krypton_doomsday", "planet_empera_forge", "planet_l77", "planet_babel"
    );

    private int col1X, col2X, col3X, colW;

    public SpaceMapScreen() {
        super(Component.literal("宇宙全息星图"));
    }

    @Override
    protected void init() {
        clearWidgets();
        int gapX = width < 480 ? 4 : 8;
        int marginX = width < 480 ? 6 : 12;
        colW = Math.min(182, Math.max(120, (width - marginX * 2 - gapX * 2) / 3));
        int totalW = colW * 3 + gapX * 2;
        col1X = (width - totalW) / 2;
        col2X = col1X + colW + gapX;
        col3X = col2X + colW + gapX;

        int btnH = 20;
        int startY = 60;
        int rowPitch = 24;

        List<PlanetTarget> inner = new ArrayList<>();
        List<PlanetTarget> mid = new ArrayList<>();
        List<PlanetTarget> outer = new ArrayList<>();
        for (PlanetTarget p : SpaceTravelManager.PLANETS) {
            if (INNER_RING_IDS.contains(p.id())) inner.add(p);
            else if (OUTER_RING_IDS.contains(p.id())) outer.add(p);
            else mid.add(p);
        }

        Minecraft mc = Minecraft.getInstance();
        boolean inDeepSpace = mc.level != null && mc.level.dimension().equals(UltraDimensions.DEEP_SPACE);
        Vec3 refPos = (inDeepSpace && mc.player != null) ? mc.player.position() : Vec3.ZERO;
        double g4SpeedPerSec = Math.max(1.0, SpaceTravelManager.redSphereTargetSpeed(true, 4) * 20.0);

        addColumn(inner, col1X, startY, rowPitch, btnH, "内环", refPos, g4SpeedPerSec);
        addColumn(mid, col2X, startY, rowPitch, btnH, "中环", refPos, g4SpeedPerSec);
        addColumn(outer, col3X, startY, rowPitch, btnH, "外环", refPos, g4SpeedPerSec);
    }

    private void addColumn(
            List<PlanetTarget> list, int x, int startY, int rowPitch, int btnH,
            String ringLabel, Vec3 refPos, double g4SpeedPerSec
    ) {
        for (int i = 0; i < list.size(); i++) {
            PlanetTarget p = list.get(i);
            int y = startY + i * rowPitch;
            String shortTag = shortTraitTag(p.id());
            double dist = p.beaconPos().distanceTo(refPos);
            double etaSec = Math.max(0.1, Math.max(0.0, dist - p.planetRadius()) / g4SpeedPerSec);
            String label = compactButtonLabel(p, shortTag, colW);

            var shatter = CosmicTransitionMath.shatterSpecForPlanetId(p.id());
            String shatterText = (shatter != null && shatter.shatterFactor() > 0.001f)
                    ? String.format("\n§c破碎度: %d%%", Math.round(shatter.shatterFactor() * 100f))
                    : "";
            Component tooltip = Component.literal(String.format(
                    "§e%s%s\n§7[%s] 重力: §f%.2fg §7| 半径: §f%.0fm\n§7距当前: §b%.0fm §7| G4航时: §6%.1fs%s",
                    p.zhName(), shortTag.isEmpty() ? "" : " " + shortTag,
                    ringLabel, p.gravityRatio(), p.planetRadius(), dist, etaSec, shatterText
            ));

            Button btn = Button.builder(
                    Component.literal(label),
                    b -> {
                        PacketDistributor.sendToServer(new UltraNetwork.SpaceWarpPayload(p.id()));
                        onClose();
                    })
                    .bounds(x, y, colW, btnH)
                    .tooltip(Tooltip.create(tooltip))
                    .build();
            addRenderableWidget(btn);
        }
    }

    private String compactButtonLabel(PlanetTarget p, String tag, int widthPx) {
        String name = p.zhName();
        int sep = name.indexOf(" · ");
        if (widthPx < 152 && sep > 0) {
            name = name.substring(0, sep);
        }
        String suffix = widthPx >= 158
                ? String.format("%s %.1fg", tag.isEmpty() ? "" : " " + tag, p.gravityRatio())
                : (tag.isEmpty() ? String.format(" %.1fg", p.gravityRatio()) : " " + tag);
        String text = name + suffix;
        int maxPx = widthPx - 10;
        if (font.width(text) > maxPx) {
            text = font.plainSubstrByWidth(name, Math.max(24, maxPx - font.width(suffix) - 6)) + "…" + suffix;
        }
        return text;
    }

    private static String shortTraitTag(String id) {
        return switch (id) {
            case "planet_krypton_doomsday" -> "[破碎]";
            case "planet_namek" -> "[破碎]";
            case "planet_empera_forge" -> "[黑日]";
            case "planet_l77" -> "[双星]";
            case "monster_graveyard" -> "[破碎]";
            case "planet_prism_xmas" -> "[棱镜]";
            case "planet_babel" -> "[高重]";
            default -> "";
        };
    }

    @Override
    public void renderBackground(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        // Rendered explicitly in render() before titles so MC 1.21.1's super.render() does not blur the header text.
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(gg, mouseX, mouseY, partialTick);
        double g4Ms = SpaceTravelManager.redSphereTargetSpeed(true, 4) * 20.0;
        gg.drawCenteredString(font, "§d深空宇宙全息星图 · 16 大核心天体三环星域", width / 2, 16, 0xFFFFFFFF);
        gg.drawCenteredString(font,
                String.format("§7红球 G4 极速 %.0fm/s · 悬停查看距离与 ETA · 变身升空（Y≥460）无缝切入深空", g4Ms),
                width / 2, 30, 0xFFB8C7E0);

        gg.drawCenteredString(font, "§6◈ 内环 · 太阳系近邻圈", col1X + colW / 2, 46, 0xFFFFCC66);
        gg.drawCenteredString(font, "§b◈ 中环 · 奥特主星域", col2X + colW / 2, 46, 0xFF70D8FF);
        gg.drawCenteredString(font, "§c◈ 外环 · 破碎与远星", col3X + colW / 2, 46, 0xFFFF8866);
        super.render(gg, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
