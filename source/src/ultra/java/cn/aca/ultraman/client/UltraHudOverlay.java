package cn.aca.ultraman.client;

import cn.aca.ultraman.attachment.UltraAttachments;
import cn.aca.ultraman.attachment.UltraAttachments.UltraPlayerState;
import cn.aca.ultraman.core.UltraHeroSpec;
import cn.aca.ultraman.world.SolarEnvironmentManager;
import cn.aca.ultraman.world.SpaceTravelManager;
import cn.aca.ultraman.world.UltraDimensions;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

/**
 * 原版质感 6 槽全技能 + 准星黄金 QTE 连招节拍器 + 跨宇宙超级红球与太阳系行星重力/环境遥测 HUD（V19.0）：
 * 1. 准星下方黄金 QTE 节拍条：4 段连击节点指示 + 黄金 QTE 共鸣窗口高亮带 [8..16 ticks] + 游标实时滑动提示；
 * 2. 快捷栏右侧 6 枚紧凑技能槽：[G]必杀光线 | [C]专属绝技 | [Z]QTE终结/重格斗 | [X]专属屏障 | [R]超级红球 | [V]巨人化；
 * 3. 顶部宇宙与行星环境遥测栏：实时显示三档红球实际秒速（深空 3 档 440m/s / 大气 3 档 150m/s）与当前星球重力环境！
 */
public class UltraHudOverlay implements LayeredDraw.Layer {
    private static final ResourceLocation SLOT_TEX = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "textures/gui/ultra_slot.png");
    private static final ResourceLocation ICON_BEAM = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "textures/gui/skill_beam.png");
    private static final ResourceLocation ICON_SPECIAL = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "textures/gui/skill_special.png");
    private static final ResourceLocation ICON_MELEE = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "textures/gui/skill_melee.png");
    private static final ResourceLocation ICON_SHIELD = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "textures/gui/skill_shield.png");
    private static final ResourceLocation ICON_RED_SPHERE = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "textures/gui/skill_red_sphere.png");
    private static final ResourceLocation ICON_GIANT = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "textures/gui/skill_giant.png");

    private static final ResourceLocation GEM_BLUE = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "textures/gui/timer_gem_blue.png");
    private static final ResourceLocation GEM_RED = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "textures/gui/timer_gem_red.png");
    private static final ResourceLocation GEM_PURPLE = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "textures/gui/timer_gem_purple.png");
    private static final ResourceLocation GEM_GOLD = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "textures/gui/timer_gem_gold.png");

    private static final ResourceLocation PIP_ON = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "textures/gui/energy_pip_on.png");
    private static final ResourceLocation PIP_OFF = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "textures/gui/energy_pip_off.png");

    @Override
    public void render(GuiGraphics gg, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.options.hideGui) return;

        UltraClientTransition.tickClient();
        var state = player.getData(UltraAttachments.PLAYER_STATE);
        var dim = player.level().dimension();
        boolean inSolar = UltraDimensions.isSolarSystemDimension(dim);

        if (!state.isTransformed()) {
            if (inSolar) {
                var localPlanet = SpaceTravelManager.findByDimension(dim);
                float g = SolarEnvironmentManager.gravityRatioForDimension(dim);
                String envTag = buildSolarEnvBadge(player);
                gg.drawCenteredString(mc.font,
                        String.format("§b◈ %s §7| 重力 §e%.2fg%s", localPlanet.zhName(), g, envTag),
                        gg.guiWidth() / 2, 10, 0xFFFFFFFF);
            }
            return;
        }

        UltraHeroSpec hero = state.activeHero();
        UltraHeroSpec.UltraFormSpec form = state.activeForm();
        if (hero == null || form == null) return;

        int sw = gg.guiWidth();
        int sh = gg.guiHeight();

        int baseX = Math.min(sw - 132, sw / 2 + 95);
        int baseY = sh - 22;
        boolean lowBeamEnergy = !player.isCreative() && state.energy() < 60;
        boolean lowSpecEnergy = !player.isCreative() && state.energy() < form.special().energyCost();
        drawSkillSlot(gg, mc, baseX, baseY, ICON_BEAM, state.beamCd(), UltraPlayerState.BEAM_MAX_CD, "G", lowBeamEnergy, false);
        drawSkillSlot(gg, mc, baseX + 21, baseY, ICON_SPECIAL, state.specialCd(), UltraPlayerState.SPECIAL_MAX_CD, "C", lowSpecEnergy, false);
        drawSkillSlot(gg, mc, baseX + 42, baseY, ICON_MELEE, state.meleeCd(), UltraPlayerState.MELEE_MAX_CD, "Z", false, false);
        drawSkillSlot(gg, mc, baseX + 63, baseY, ICON_SHIELD, state.shieldCd(), UltraPlayerState.SHIELD_MAX_CD, "X", lowBeamEnergy, state.shieldTicks() > 0);
        drawSkillSlot(gg, mc, baseX + 84, baseY, ICON_RED_SPHERE, 0, 1, state.travelSphere() ? "球" : "R", false, state.travelSphere());
        drawSkillSlot(gg, mc, baseX + 105, baseY, ICON_GIANT, state.giantCd(), UltraPlayerState.GIANT_MAX_CD,
                state.giantMode() ? "巨" : "V", false, state.giantMode());

        if (state.shieldTicks() > 0 && state.barrierMax() > 0.0f && state.barrierCurrent() > 0.0f) {
            int barW = 122;
            int barX = baseX;
            int barY = baseY - 12;
            float ratio = Math.min(1.0f, state.barrierCurrent() / state.barrierMax());
            int fillColor = ratio <= 0.25f ? 0xFFFFB020 : 0xFF38E8FF;
            gg.fill(barX - 1, barY - 1, barX + barW + 1, barY + 5, 0xCC0D1B2A);
            gg.fill(barX, barY, barX + Math.round(barW * ratio), barY + 4, fillColor);
            gg.drawString(mc.font,
                    String.format("§b屏障 §f%d/%d", Math.round(state.barrierCurrent()), Math.round(state.barrierMax())),
                    barX, barY - 10, 0xFFFFFFFF, true);
        }

        if (state.formTicksRemaining() > 0 && state.formDurationMax() > 0) {
            int formBarW = 116;
            int formBarX = sw / 2 - formBarW / 2;
            int formBarY = sh - 104;
            float formRatio = Math.min(1.0f, state.formTicksRemaining() / (float) state.formDurationMax());
            int tint = state.formTicksRemaining() <= 100 ? 0xFFFF5A4D : 0xFFFFC857;
            gg.fill(formBarX - 1, formBarY - 1, formBarX + formBarW + 1, formBarY + 5, 0xCC111722);
            gg.fill(formBarX, formBarY, formBarX + Math.round(formBarW * formRatio), formBarY + 4, tint);
            gg.drawCenteredString(mc.font,
                    String.format("§e限时形态 %.1fs", state.formTicksRemaining() / 20.0f),
                    sw / 2, formBarY - 11, 0xFFFFFFFF);
        }

        // Lift timer gem & diamond energy pips cleanly above vanilla actionbar (sh - 68),
        // held-item tooltip (sh - 45..59), hearts (sh - 39), and hotbar (sh - 22).
        int timerX = sw / 2 - 9;
        int timerY = sh - 86;
        ResourceLocation gemTex = pickGem(hero.id(), form.id(), state, player.tickCount);
        gg.blit(gemTex, timerX, timerY, 0, 0, 18, 18, 18, 18);

        int filledPips = Math.round((state.energy() / (float) UltraPlayerState.MAX_ENERGY) * 10f);
        int pipStartX = sw / 2 - 53;
        int pipY = sh - 81;
        for (int i = 0; i < 10; i++) {
            int px = (i < 5) ? (pipStartX + i * 8) : (sw / 2 + 13 + (i - 5) * 8);
            gg.blit(i < filledPips ? PIP_ON : PIP_OFF, px, pipY, 0, 0, 9, 9, 9, 9);
        }

        // 状态 HUD 仅保留原版底部与右下角 6 槽技能图标，不在准星区叠加 QTE 节拍条与动作文字提示

        boolean inSpace = dim.equals(UltraDimensions.DEEP_SPACE);
        if (inSpace || state.travelSphere()) {
            int gear = Math.max(1, Math.min(4, state.spaceSpeedGear()));
            int speedMs = (int) Math.round(SpaceTravelManager.redSphereTargetSpeed(inSpace, gear) * 20.0);
            String gearName = switch (gear) {
                case 2 -> String.format("§cG2 超音速红球 (%dm/s)", speedMs);
                case 3 -> inSpace
                        ? String.format("§6G3 跃迁红球 (%dm/s)", speedMs)
                        : String.format("§6G3 大气破障红球 (%dm/s)", speedMs);
                case 4 -> String.format("§e* G4 跨星系极速 (%dm/s)", speedMs);
                default -> String.format("§fG1 巡航红球 (%dm/s)", speedMs);
            };
            var lockedTarget = SpaceTravelManager.PLANETS.get(
                    Math.floorMod(state.cosmicTargetIndex(), SpaceTravelManager.PLANETS.size()));
            String navLine = gearName + " §7[Ctrl] | §e" + lockedTarget.zhName() + " §7[H/Shift+H]";
            if (inSpace) {
                SpaceTravelManager.PlanetTarget nearest = SpaceTravelManager.nearestPlanet(player.position());
                if (nearest != null) {
                    double centerDist = nearest.beaconPos().distanceTo(player.position());
                    int surfDist = Math.max(0, (int) Math.round(centerDist - nearest.planetRadius()));
                    double shellDist = centerDist - nearest.captureRadius();
                    navLine += " §7| 近:§b" + nearest.zhName() + "(" + surfDist + "m)";
                    if (gear >= 3 && shellDist <= 350.0) {
                        navLine += " §e[自动减速]";
                    }
                }
            }
            gg.drawCenteredString(mc.font, navLine, sw / 2, 10, 0xFFFFFFFF);

            if (state.warpChargeTicks() > 0) {
                int barW = 140;
                int barX = sw / 2 - barW / 2;
                int barY = 23;
                float prog = Math.min(1.0f, state.warpChargeTicks() / (float) UltraPlayerState.WARP_CHARGE_TICKS_REQUIRED);
                gg.fill(barX - 1, barY - 1, barX + barW + 1, barY + 6, 0xCC160A0E);
                gg.fill(barX, barY, barX + Math.round(barW * prog), barY + 5, 0xFFFF2E36);
            }
        } else if (inSolar) {
            var localPlanet = SpaceTravelManager.findByDimension(dim);
            float g = SolarEnvironmentManager.gravityRatioForDimension(dim);
            gg.drawCenteredString(mc.font,
                    String.format("§b◈ %s §7| 重力 §e%.2fg%s", localPlanet.zhName(), g, buildSolarEnvBadge(player)),
                    sw / 2, 10, 0xFFFFFFFF);
        }
    }

    private static String buildSolarEnvBadge(Player player) {
        var dim = player.level().dimension();
        if (dim.equals(UltraDimensions.SOLAR_VENUS)) {
            return player.getY() >= SolarEnvironmentManager.VENUS_HABITABLE_CLOUD_FLOOR_Y
                    ? " §7| §a高层温和浮云宜居带"
                    : " §7| §6低层 460°C 浓硫酸火山带";
        }
        if (dim.equals(UltraDimensions.SOLAR_MARS) && SolarEnvironmentManager.isMartianDustStormActive(player.level())) {
            return " §7| §c全球赤色沙尘暴吹袭中";
        }
        if (dim.equals(UltraDimensions.SOLAR_EUROPA)) {
            return player.getY() < 90.0 ? " §7| §3冰下全黑地热深海" : " §7| §b表层裂冰壳 · 木星天幕";
        }
        if (dim.equals(UltraDimensions.SOLAR_SATURN_TITAN)) {
            return " §7| §61.45atm 浓氮有机霾 · 土星环天幕";
        }
        if (dim.equals(UltraDimensions.SOLAR_MOON)) {
            return " §7| §f零大气真空 · 蓝色地出天幕";
        }
        if (dim.equals(UltraDimensions.PLANET_NAMEK)) {
            return " §7| §a碎裂翡翠壳 · 三恒星永昼";
        }
        if (dim.equals(UltraDimensions.PLANET_KRYPTON_DOOMSDAY)) {
            return " §7| §c破碎熔核 · 65°拉奥 · 90s耀斑热浪";
        }
        if (dim.equals(UltraDimensions.PLANET_PRISM_XMAS)) {
            return " §7| §d彩虹棱镜晶环天幕";
        }
        if (dim.equals(UltraDimensions.PLANET_EMPERA_FORGE)) {
            return " §7| §6暗黑熔岩裂谷 · 黑日金环";
        }
        if (dim.equals(UltraDimensions.PLANET_L77)) {
            return " §7| §6赤漠碎壳 · 双星黄昏";
        }
        if (dim.equals(UltraDimensions.PLANET_BABEL)) {
            return " §7| §e高重银白盐沼 · 诺亚金环";
        }
        return "";
    }

    private static void drawSkillSlot(GuiGraphics gg, Minecraft mc, int x, int y, ResourceLocation icon,
                                      int cd, int maxCd, String keyTag, boolean lackEnergy, boolean activeHighlight) {
        gg.blit(SLOT_TEX, x, y, 0, 0, 22, 22, 22, 22);
        if (activeHighlight) {
            gg.fill(x + 2, y + 2, x + 20, y + 20, 0x55FF3B30);
        }
        gg.blit(icon, x + 3, y + 3, 0, 0, 16, 16, 16, 16);

        if (lackEnergy) {
            gg.fill(x + 2, y + 2, x + 20, y + 20, 0x881A2C66);
        }
        if (cd > 0 && maxCd > 0) {
            float ratio = Math.min(1.0f, cd / (float) maxCd);
            int maskH = Math.max(1, Math.round(18 * ratio));
            gg.fill(x + 2, y + 20 - maskH, x + 20, y + 20, 0xCC12141C);
            String sec = String.format("%.1f", cd / 20.0f);
            gg.pose().pushPose();
            gg.pose().translate(x + 11, y + 7, 0);
            gg.pose().scale(0.82f, 0.82f, 1.0f);
            gg.drawCenteredString(mc.font, sec, 0, 0, 0xFFFFFFFF);
            gg.pose().popPose();
        } else {
            gg.pose().pushPose();
            gg.pose().translate(x + 3, y + 13, 0);
            gg.pose().scale(0.72f, 0.72f, 1.0f);
            gg.drawString(mc.font, keyTag, 0, 0, activeHighlight ? 0xFFFFE066 : 0xFFE8EEF8, true);
            gg.pose().popPose();
        }
    }

    private static ResourceLocation pickGem(String heroId, String formId, UltraPlayerState state, int ticks) {
        if (state.isRedTimer()) {
            return ((ticks / 4) % 2 == 0) ? GEM_RED : GEM_PURPLE;
        }
        if ("tiga".equals(heroId) && "glitter".equals(formId)) return GEM_GOLD;
        if ("belial".equals(heroId)) return GEM_PURPLE;
        return GEM_BLUE;
    }
}
