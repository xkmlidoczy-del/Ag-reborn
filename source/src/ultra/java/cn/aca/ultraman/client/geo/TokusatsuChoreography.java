package cn.aca.ultraman.client.geo;

import cn.aca.ultraman.attachment.UltraAttachments.UltraPlayerState;
import cn.aca.ultraman.client.geo.BedrockGeoModel.BonePose;
import cn.aca.ultraman.core.UltraHeroSpec;
import cn.aca.ultraman.core.UltraHeroSpec.CombatStyle;
import cn.aca.ultraman.core.UltraHeroSpec.SpecialArchetype;
import cn.aca.ultraman.entity.UltraProjectileEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

import java.util.List;
import java.util.Map;

/**
 * V19.0 圆谷原著考据特摄动作、四大流派空手连续 QTE 连招、特摄爆发疾跑与头镖取下解算内核
 * （纯几何与实体状态解算，无客户端 OpenGL 依赖，支持服务端 GameTest 精确自动化校验）：
 * 1. 六大演员流派待机战斗架势；
 * 2. 四大流派特摄爆发疾跑动作（沉腰 34°~40° 前倾、反向拧腰、68° 高抬膝蹬地、流派专属破风摆拳/流线手刀/蛮牛沉肩/拖杖利爪）；
 * 3. 四大流派 × 6 式空手连续衔接 QTE 动作（1段起手 -> 2段连击 -> 3段推进 -> 4段终结摔投/穿心闪/升龙震踏/扼喉暗雷爆 + 空中飞踢 + 疾跑破阵）及原版挥手无缝兜底；
 * 4. 七套必杀光线三段式导引前摇动作 & 头镖飞行期间 `head_crest` 真实取下隐藏判定。
 */
public final class TokusatsuChoreography {
    private TokusatsuChoreography() {}

    /**
     * 标准人形奥特曼水平高速飞行姿态（正统 *Shuwatch* 笔直平飞造型）：
     * 通过 root 整体倾转 -84° 使躯干与双腿保持同一水平直线（彻底杜绝只弯 waist 导致的“弯腰”假象），
     * 胸部微展、仰头平视前方、右臂笔直前伸握拳领航、左臂紧贴腰侧顺滑后收、双腿并拢伸直向后流线延伸。
     */
    public static void applyCanonicalHumanoidFlightPose(Map<String, BonePose> map, float headPitch, float headYaw) {
        float pitchTilt = Mth.clamp(-headPitch * 0.65f, -32f, 24f);
        map.put("root", BonePose.transRot(0f, 11.5f, 12.0f, -84f + pitchTilt, 0f, 0f));
        map.put("waist", BonePose.rot(3f, 0f, 0f));
        map.put("torso", BonePose.rot(4f, 0f, 0f));
        map.put("chest", BonePose.rot(5f, 0f, 0f));
        map.put("neck", BonePose.rot(6f, 0f, 0f));
        map.put("head", BonePose.rot(34f, Mth.clamp(-headYaw * 0.35f, -24f, 24f), 0f));

        map.put("arm_r", BonePose.transRot(0f, 1.8f, 0f, 178f, 0f, 4f));
        map.put("forearm_r", BonePose.rot(2f, 0f, 2f));
        map.put("hand_r", BonePose.rot(0f, 0f, 0f));
        applyClenchedFist(map, false, 1.0f);

        map.put("arm_l", BonePose.rot(-8f, -6f, -10f));
        map.put("forearm_l", BonePose.rot(16f, 0f, 4f));
        map.put("hand_l", BonePose.rot(4f, 0f, 0f));
        applyClenchedFist(map, true, 0.92f);

        map.put("leg_l", BonePose.rot(-2f, 0f, 1.2f));
        map.put("shin_l", BonePose.rot(-3f, 0f, 0f));
        map.put("leg_r", BonePose.rot(1f, 0f, -1.2f));
        map.put("shin_r", BonePose.rot(-2f, 0f, 0f));
    }

    public static boolean shouldDetachHeadCrest(Player player, UltraPlayerState state) {
        if (player == null || state == null || !state.isTransformed()) return false;
        String hero = state.heroId();
        String formId = state.formId();
        boolean hasDetachableSlugger = "seven".equals(hero)
                || "zero".equals(hero)
                || ("z".equals(hero) && "alpha_edge".equals(formId))
                || ("orb".equals(hero) && "hurricane_slash".equals(formId));
        if (!hasDetachableSlugger) return false;

        if (state.actionState() == UltraPlayerState.ACTION_SPECIAL && state.actionTicks() <= 13) {
            UltraHeroSpec.UltraFormSpec form = state.activeForm();
            if (form != null) {
                SpecialArchetype arch = form.special().archetype();
                if (arch == SpecialArchetype.SLUGGER_CRESCENT || arch == SpecialArchetype.TWIN_SLUGGERS) {
                    return true;
                }
            }
        }

        List<UltraProjectileEntity> inFlight = player.level().getEntitiesOfClass(
                UltraProjectileEntity.class,
                player.getBoundingBox().inflate(56.0),
                p -> p.isAlive()
                        && p.ownerEntityId() == player.getId()
                        && (p.archetype() == SpecialArchetype.SLUGGER_CRESCENT
                        || p.archetype() == SpecialArchetype.TWIN_SLUGGERS)
        );
        return !inFlight.isEmpty();
    }

    public static void applyClenchedFist(Map<String, BonePose> map, boolean isLeft, float gripAmount) {
        if (isLeft) {
            map.put("index_mid_l", BonePose.rot(0f, 0f, 82f * gripAmount));
            map.put("ring_pinky_l", BonePose.rot(0f, 0f, 85f * gripAmount));
            map.put("thumb_l", BonePose.rot(24f * gripAmount, 0f, 50f * gripAmount));
        } else {
            map.put("index_mid_r", BonePose.rot(0f, 0f, -82f * gripAmount));
            map.put("ring_pinky_r", BonePose.rot(0f, 0f, -85f * gripAmount));
            map.put("thumb_r", BonePose.rot(24f * gripAmount, 0f, -50f * gripAmount));
        }
    }

    public static void applyKnifeHand(Map<String, BonePose> map, boolean isLeft) {
        float sgn = isLeft ? -1f : 1f;
        String s = isLeft ? "l" : "r";
        map.put("index_mid_" + s, BonePose.rot(0f, 0f, 0f));
        map.put("ring_pinky_" + s, BonePose.rot(0f, 0f, 0f));
        map.put("thumb_" + s, BonePose.rot(8f, 0f, sgn * -28f));
    }

    public static void applySplayedPalm(Map<String, BonePose> map, boolean isLeft) {
        float sgn = isLeft ? -1f : 1f;
        String s = isLeft ? "l" : "r";
        map.put("index_mid_" + s, BonePose.rot(-10f, 0f, sgn * 12f));
        map.put("ring_pinky_" + s, BonePose.rot(12f, 0f, sgn * 15f));
        map.put("thumb_" + s, BonePose.rot(-24f, 0f, sgn * 18f));
    }

    public static BonePose lerpBonePose(float t, BonePose a, BonePose b) {
        BonePose safeA = (a != null) ? a : BonePose.rot(0f, 0f, 0f);
        BonePose safeB = (b != null) ? b : BonePose.rot(0f, 0f, 0f);
        float u = Mth.clamp(t, 0.0f, 1.0f);
        float s = u * u * (3.0f - 2.0f * u);
        return new BonePose(
                Mth.lerp(s, safeA.rxDeg(), safeB.rxDeg()),
                Mth.lerp(s, safeA.ryDeg(), safeB.ryDeg()),
                Mth.lerp(s, safeA.rzDeg(), safeB.rzDeg()),
                Mth.lerp(s, safeA.tx(), safeB.tx()),
                Mth.lerp(s, safeA.ty(), safeB.ty()),
                Mth.lerp(s, safeA.tz(), safeB.tz()),
                Mth.lerp(s, safeA.scale(), safeB.scale())
        );
    }

    /**
     * 按物理 leg_len=0.75*scale 与摆腿幅度计算单次完整左右步态周期（2π 弧度）前进的真实世界距离（单位：blocks）。
     */
    public static float computePhysicalStrideCycleDistance(float entityScale, boolean sprinting) {
        float scale = Math.max(0.6f, entityScale);
        float fullCycleAtUnitScale = sprinting ? 2.90f : 2.12f;
        return fullCycleAtUnitScale * scale;
    }

    /**
     * V19.0 四大流派特摄爆发疾跑全身骨骼动作解算（phase 为按真实水平位移/物理步长积分的连续步态相位弧度，sprintW ∈ (0, 1]）：
     * - 步频与真实地面移动速度、当前巨人/等身体型严格 1:1 锁定，杜绝快步倒腾却慢速滑步的观感割裂；
     * - 全身前倾 34°~40° 压低重心，头部自动补偿抬起紧盯前方；
     * - 垂直步态起伏施加在 root 而非 waist，确保腰胯与双腿一体联动零脱节。
     */
    public static void applyTokusatsuSprintChoreography(
            Map<String, BonePose> map,
            String heroId,
            UltraHeroSpec.UltraFormSpec form,
            float phase,
            float sprintW,
            float headPitch,
            float headYaw,
            boolean belialHoldingBattlenizer
    ) {
        if (sprintW <= 0.01f) return;
        CombatStyle style = form.special().combatStyle();
        float strideSin = Mth.sin(phase);
        float strideCos = Mth.cos(phase);

        float leanWaist = (style == CombatStyle.AGILE_BLADE) ? -20f : (style == CombatStyle.POWERHOUSE ? -17f : -16f);
        float leanTorso = -6.5f;
        float leanChest = (style == CombatStyle.POWERHOUSE) ? -7.5f : -5.5f;
        float twist = strideCos * 12.0f;

        float legAmp = (style == CombatStyle.POWERHOUSE) ? 52f : (style == CombatStyle.AGILE_BLADE ? 58f : 55f);
        float legL = strideCos * legAmp;
        float legR = -strideCos * legAmp;
        float shinL = (strideSin < 0f) ? (-8f - (-strideSin) * 42f) : (-4f - strideSin * 12f);
        float shinR = (strideSin > 0f) ? (-8f - strideSin * 42f) : (-4f - (-strideSin) * 12f);

        // 真实逆运动学触地补偿（hip pivot=12px，大腿6px+小腿6px）：跨步劈腿时压低骨盆使支撑脚底紧贴地面 Y=0，杜绝浮空滑步；仅在换步腾空瞬态微抬 0.75px
        float dropL = 6.0f * Mth.cos(legL * Mth.DEG_TO_RAD) + 6.0f * Mth.cos((legL + shinL) * Mth.DEG_TO_RAD);
        float dropR = 6.0f * Mth.cos(legR * Mth.DEG_TO_RAD) + 6.0f * Mth.cos((legR + shinR) * Mth.DEG_TO_RAD);
        float stanceReach = Math.max(dropL, dropR);
        float plantShiftY = -(12.0f - stanceReach);
        float flightLiftY = (strideSin * strideSin) * 0.75f;
        float bounceY = (plantShiftY + flightLiftY) * sprintW;

        BonePose targetRoot = BonePose.transRot(0f, bounceY, 0f, 0f, 0f, 0f);
        BonePose targetWaist = BonePose.rot(leanWaist, -twist * 0.45f, strideCos * 2.0f);
        BonePose targetTorso = BonePose.rot(leanTorso, twist * 0.55f, 0f);
        BonePose targetChest = BonePose.rot(leanChest, twist * 0.90f, 0f);
        BonePose targetHead = BonePose.rot(25f - headPitch * 0.75f, -headYaw * 0.85f, 0f);

        map.put("root", lerpBonePose(sprintW, map.get("root"), targetRoot));
        map.put("waist", lerpBonePose(sprintW, map.get("waist"), targetWaist));
        map.put("torso", lerpBonePose(sprintW, map.get("torso"), targetTorso));
        map.put("chest", lerpBonePose(sprintW, map.get("chest"), targetChest));
        map.put("head", lerpBonePose(sprintW, map.get("head"), targetHead));
        map.put("leg_l", lerpBonePose(sprintW, map.get("leg_l"), BonePose.rot(legL, 0f, -2f)));
        map.put("shin_l", lerpBonePose(sprintW, map.get("shin_l"), BonePose.rot(shinL, 0f, 0f)));
        map.put("leg_r", lerpBonePose(sprintW, map.get("leg_r"), BonePose.rot(legR, 0f, 2f)));
        map.put("shin_r", lerpBonePose(sprintW, map.get("shin_r"), BonePose.rot(shinR, 0f, 0f)));

        if (style == CombatStyle.AGILE_BLADE) {
            // 疾风剑豪流（赛罗 / 迪迦空中 / 欧布疾风 / 泽塔阿尔法）：双臂全程流线后掠切风手刀冲刺！
            BonePose armR = BonePose.rot(-54f + strideCos * 8f, 10f, 16f);
            BonePose foreR = BonePose.rot(20f, 0f, -8f);
            BonePose armL = BonePose.rot(-54f - strideCos * 8f, -10f, -16f);
            BonePose foreL = BonePose.rot(20f, 0f, 8f);
            map.put("arm_r", lerpBonePose(sprintW, map.get("arm_r"), armR));
            map.put("forearm_r", lerpBonePose(sprintW, map.get("forearm_r"), foreR));
            map.put("arm_l", lerpBonePose(sprintW, map.get("arm_l"), armL));
            map.put("forearm_l", lerpBonePose(sprintW, map.get("forearm_l"), foreL));
            if (sprintW > 0.45f) {
                applyKnifeHand(map, false);
                applyKnifeHand(map, true);
            }
        } else if (style == CombatStyle.DARK_HALBERD) {
            // 贝利亚霸主冲锋：左魔爪前探撕风与右腿同频，右手斜拖千兆格斗仪/利爪蓄势
            BonePose armL = BonePose.rot(42f - strideCos * 18f, -12f, -14f);
            BonePose foreL = BonePose.rot(28f, 6f, 10f);
            BonePose armR = belialHoldingBattlenizer
                    ? BonePose.rot(-28f + strideCos * 14f, 16f, 20f)
                    : BonePose.rot(-18f + strideCos * 38f, 12f, 16f);
            BonePose foreR = BonePose.rot(34f, 0f, -10f);
            map.put("arm_l", lerpBonePose(sprintW, map.get("arm_l"), armL));
            map.put("forearm_l", lerpBonePose(sprintW, map.get("forearm_l"), foreL));
            map.put("arm_r", lerpBonePose(sprintW, map.get("arm_r"), armR));
            map.put("forearm_r", lerpBonePose(sprintW, map.get("forearm_r"), foreR));
            if (sprintW > 0.45f) {
                applySplayedPalm(map, true);
                if (belialHoldingBattlenizer) applyClenchedFist(map, false, 0.92f);
                else applySplayedPalm(map, false);
            }
        } else if (style == CombatStyle.POWERHOUSE) {
            // 大地刚力蛮牛冲锋跑（盖亚 / 泰塔斯 / 强力型）：对侧协调摆臂（左腿前迈配右臂前摆）
            float armDrive = strideCos * 54f;
            map.put("arm_r", lerpBonePose(sprintW, map.get("arm_r"), BonePose.rot(armDrive + 10f, 8f, 18f)));
            map.put("forearm_r", lerpBonePose(sprintW, map.get("forearm_r"), BonePose.rot(62f + Math.max(0f, armDrive * 0.20f), 0f, -14f)));
            map.put("arm_l", lerpBonePose(sprintW, map.get("arm_l"), BonePose.rot(-armDrive + 10f, -8f, -18f)));
            map.put("forearm_l", lerpBonePose(sprintW, map.get("forearm_l"), BonePose.rot(62f + Math.max(0f, -armDrive * 0.20f), 0f, 14f)));
            if (sprintW > 0.45f) {
                applyClenchedFist(map, false, 1.0f);
                applyClenchedFist(map, true, 1.0f);
            }
        } else {
            // 宇宙警备队正统高爆发冲刺：严格对侧协调交替摆拳（左腿前迈配右臂前冲 + 右肩前旋）
            float armDrive = strideCos * 60f;
            map.put("arm_r", lerpBonePose(sprintW, map.get("arm_r"), BonePose.rot(armDrive + 8f, 6f, 10f)));
            map.put("forearm_r", lerpBonePose(sprintW, map.get("forearm_r"), BonePose.rot(60f + Math.max(0f, armDrive * 0.26f), 0f, -10f)));
            map.put("arm_l", lerpBonePose(sprintW, map.get("arm_l"), BonePose.rot(-armDrive + 8f, -6f, -10f)));
            map.put("forearm_l", lerpBonePose(sprintW, map.get("forearm_l"), BonePose.rot(60f + Math.max(0f, -armDrive * 0.26f), 0f, 10f)));
            if (sprintW > 0.45f) {
                applyClenchedFist(map, false, 0.96f);
                applyClenchedFist(map, true, 0.96f);
            }
        }
    }

    /**
     * V19.0 四大流派 × 6 式空手连续衔接 QTE 全身骨骼动作解算（prog ∈ [0, 1]）：
     * 每式均包含「蓄力拧腰前摇 (0..0.28) -> 爆发打击极值定格 (0.28..0.68) -> 顺滑衔接余势 (0.68..1.0)」三拍特摄节奏！
     */
    public static void applyQteComboChoreography(
            Map<String, BonePose> map,
            String heroId,
            UltraHeroSpec.UltraFormSpec form,
            int actionState,
            float prog,
            boolean branch
    ) {
        CombatStyle style = form.special().combatStyle();
        float strike = (prog < 0.30f)
                ? (prog / 0.30f)
                : ((prog < 0.72f) ? 1.0f : (1.0f - (prog - 0.72f) / 0.28f * 0.35f));
        strike = Mth.clamp(strike, 0.0f, 1.0f);

        if (actionState == UltraPlayerState.ACTION_QTE_AIR) {
            if (style == CombatStyle.POWERHOUSE) {
                // 空中刚力双拳合抱陨石坠砸
                map.put("waist", BonePose.rot(-24f * strike, 0f, 0f));
                map.put("chest", BonePose.rot(-18f * strike, 0f, 0f));
                map.put("arm_r", lerpBonePose(strike, BonePose.rot(164f, 12f, -8f), BonePose.rot(62f, 18f, -14f)));
                map.put("forearm_r", BonePose.rot(24f, 0f, -14f));
                map.put("arm_l", lerpBonePose(strike, BonePose.rot(164f, -12f, 8f), BonePose.rot(62f, -18f, 14f)));
                map.put("forearm_l", BonePose.rot(24f, 0f, 14f));
                map.put("leg_r", BonePose.rot(28f, 0f, 4f));
                map.put("shin_r", BonePose.rot(-38f, 0f, 0f));
                map.put("leg_l", BonePose.rot(-18f, 0f, -4f));
                map.put("shin_l", BonePose.rot(-42f, 0f, 0f));
                applyClenchedFist(map, false, 1.0f);
                applyClenchedFist(map, true, 1.0f);
            } else {
                // 圆谷经典凌空双脚/单脚雷霆飞踢
                map.put("waist", BonePose.rot(42f * strike, -12f, 8f));
                map.put("chest", BonePose.rot(-10f, 14f * strike, 0f));
                map.put("leg_r", BonePose.rot(84f * strike, -4f, 4f));
                map.put("shin_r", BonePose.rot(0f, 0f, 0f));
                map.put("leg_l", BonePose.rot(style == CombatStyle.BALANCED ? 76f * strike : -28f, 8f, -6f));
                map.put("shin_l", BonePose.rot(style == CombatStyle.BALANCED ? -4f : -66f, 0f, 0f));
                map.put("arm_r", BonePose.rot(-34f, 22f, 20f));
                map.put("forearm_r", BonePose.rot(32f, 0f, -8f));
                map.put("arm_l", BonePose.rot(68f, -16f, -16f));
                map.put("forearm_l", BonePose.rot(24f, 0f, 10f));
                applyKnifeHand(map, true);
                applyClenchedFist(map, false, 0.95f);
            }
            return;
        }

        if (actionState == UltraPlayerState.ACTION_QTE_SPRINT) {
            if (style == CombatStyle.AGILE_BLADE) {
                // 超音速滑步拔刀冲刺斩
                map.put("waist", BonePose.rot(-22f, Mth.lerp(strike, -28f, 34f), 0f));
                map.put("chest", BonePose.rot(-14f, Mth.lerp(strike, -32f, 42f), 0f));
                map.put("arm_r", lerpBonePose(strike, BonePose.rot(42f, 48f, -18f), BonePose.rot(88f, -44f, 24f)));
                map.put("forearm_r", BonePose.rot(10f, 0f, -8f));
                map.put("arm_l", BonePose.rot(-34f, -18f, -16f));
                map.put("forearm_l", BonePose.rot(46f, 0f, 12f));
                applyKnifeHand(map, false);
                applyKnifeHand(map, true);
            } else if (style == CombatStyle.POWERHOUSE) {
                // 霸体铁山靠顶肩破阵冲撞
                map.put("waist", BonePose.rot(-18f, -26f * strike, -6f * strike));
                map.put("torso", BonePose.rot(-12f, -18f * strike, 0f));
                map.put("chest", BonePose.rot(-14f, -24f * strike, 0f));
                map.put("arm_r", BonePose.rot(36f, 28f, 18f));
                map.put("forearm_r", BonePose.rot(88f, 0f, -24f));
                map.put("arm_l", BonePose.rot(-24f, -16f, -18f));
                map.put("forearm_l", BonePose.rot(64f, 0f, 16f));
                map.put("leg_r", BonePose.rot(46f * strike, 0f, 6f));
                map.put("shin_r", BonePose.rot(-28f, 0f, 0f));
                applyClenchedFist(map, false, 1.0f);
                applyClenchedFist(map, true, 1.0f);
            } else {
                // 冲刺腾空飞膝破阵撞
                map.put("waist", new BonePose(-14f, 16f * strike, 0f, 0f, 2.2f * strike, 0f, 1.0f));
                map.put("chest", BonePose.rot(-12f, 22f * strike, 0f));
                map.put("leg_r", BonePose.rot(92f * strike, -6f, 4f));
                map.put("shin_r", BonePose.rot(-86f * strike, 0f, 0f));
                map.put("leg_l", BonePose.rot(-34f * strike, 4f, -4f));
                map.put("shin_l", BonePose.rot(-14f, 0f, 0f));
                map.put("arm_r", BonePose.rot(-28f, 18f, 16f));
                map.put("forearm_r", BonePose.rot(62f, 0f, -12f));
                map.put("arm_l", BonePose.rot(76f * strike, -12f, -12f));
                map.put("forearm_l", BonePose.rot(32f, 0f, 10f));
                applyClenchedFist(map, false, 1.0f);
                applySplayedPalm(map, true);
            }
            return;
        }

        switch (actionState) {
            case UltraPlayerState.ACTION_QTE_1 -> {
                // 第 1 段：左刺拳破防 / 左瞬步反手刀 / 刚力沉腰左摆拳 / 贝利亚右撕裂魔爪
                if (style == CombatStyle.DARK_HALBERD) {
                    map.put("waist", BonePose.rot(-10f, 16f * strike, 0f));
                    map.put("chest", BonePose.rot(-10f, 28f * strike, 0f));
                    map.put("arm_r", lerpBonePose(strike, BonePose.rot(118f, -26f, 22f), BonePose.rot(66f, 34f, -24f)));
                    map.put("forearm_r", BonePose.rot(22f, 0f, -12f));
                    map.put("arm_l", BonePose.rot(-18f, -18f, -16f));
                    map.put("forearm_l", BonePose.rot(52f, 0f, 14f));
                    applySplayedPalm(map, false);
                    applySplayedPalm(map, true);
                } else {
                    map.put("waist", BonePose.rot(-8f, -16f * strike, 0f));
                    map.put("torso", BonePose.rot(-6f, -18f * strike, 0f));
                    map.put("chest", BonePose.rot(-8f, -28f * strike, 0f));
                    BonePose startL = BonePose.rot(18f, -18f, -14f);
                    BonePose endL = (style == CombatStyle.AGILE_BLADE)
                            ? BonePose.rot(86f, -34f, 22f)
                            : BonePose.rot(92f, -10f, -4f);
                    map.put("arm_l", lerpBonePose(strike, startL, endL));
                    map.put("forearm_l", BonePose.rot(10f, 0f, 6f));
                    map.put("arm_r", BonePose.rot(-22f, 16f, 16f));
                    map.put("forearm_r", BonePose.rot(68f, 0f, -14f));
                    if (style == CombatStyle.AGILE_BLADE) applyKnifeHand(map, true);
                    else applyClenchedFist(map, true, 1.0f);
                    applyClenchedFist(map, false, 0.96f);
                }
            }
            case UltraPlayerState.ACTION_QTE_2 -> {
                // 第 2 段：拧腰右手刀水平劈斩 / 十字双掌光刃切 / 双拳泰山压顶重锤 / 暗雷反手裂空抽击
                if (style == CombatStyle.POWERHOUSE) {
                    map.put("waist", BonePose.rot(Mth.lerp(strike, 12f, -20f), 0f, 0f));
                    map.put("chest", BonePose.rot(Mth.lerp(strike, 14f, -18f), 0f, 0f));
                    map.put("arm_r", lerpBonePose(strike, BonePose.rot(158f, 12f, -8f), BonePose.rot(58f, 16f, -12f)));
                    map.put("forearm_r", BonePose.rot(22f, 0f, -12f));
                    map.put("arm_l", lerpBonePose(strike, BonePose.rot(158f, -12f, 8f), BonePose.rot(58f, -16f, 12f)));
                    map.put("forearm_l", BonePose.rot(22f, 0f, 12f));
                    applyClenchedFist(map, false, 1.0f);
                    applyClenchedFist(map, true, 1.0f);
                } else if (style == CombatStyle.AGILE_BLADE) {
                    map.put("waist", BonePose.rot(-8f, Mth.lerp(strike, -24f, 28f), 0f));
                    map.put("chest", BonePose.rot(-8f, Mth.lerp(strike, -28f, 36f), 0f));
                    map.put("arm_r", lerpBonePose(strike, BonePose.rot(112f, -38f, 24f), BonePose.rot(76f, 36f, -26f)));
                    map.put("forearm_r", BonePose.rot(14f, 0f, -10f));
                    map.put("arm_l", lerpBonePose(strike, BonePose.rot(68f, -28f, 18f), BonePose.rot(92f, 22f, -18f)));
                    map.put("forearm_l", BonePose.rot(16f, 0f, 10f));
                    applyKnifeHand(map, false);
                    applyKnifeHand(map, true);
                } else {
                    map.put("waist", BonePose.rot(-8f, Mth.lerp(strike, -20f, 22f), 0f));
                    map.put("torso", BonePose.rot(-6f, Mth.lerp(strike, -18f, 24f), 0f));
                    map.put("chest", BonePose.rot(-8f, Mth.lerp(strike, -24f, 34f), 0f));
                    map.put("arm_r", lerpBonePose(strike, BonePose.rot(106f, -44f, 24f), BonePose.rot(84f, 36f, -24f)));
                    map.put("forearm_r", BonePose.rot(12f, 0f, -8f));
                    map.put("arm_l", BonePose.rot(-24f, -16f, -16f));
                    map.put("forearm_l", BonePose.rot(62f, 0f, 14f));
                    if (style == CombatStyle.DARK_HALBERD) applySplayedPalm(map, false);
                    else applyKnifeHand(map, false);
                    applyClenchedFist(map, true, 0.95f);
                }
            }
            case UltraPlayerState.ACTION_QTE_3 -> {
                // 第 3 段：腾空回旋高侧踢 / 剪刀脚旋风踢 / 顶肩铁山靠 / 霸主碎胸正踹
                if (style == CombatStyle.POWERHOUSE) {
                    map.put("waist", BonePose.rot(-16f, 28f * strike, 6f * strike));
                    map.put("chest", BonePose.rot(-14f, 34f * strike, 0f));
                    map.put("arm_l", BonePose.rot(38f, -28f, -18f));
                    map.put("forearm_l", BonePose.rot(88f, 0f, 24f));
                    map.put("arm_r", BonePose.rot(-26f, 16f, 18f));
                    map.put("forearm_r", BonePose.rot(62f, 0f, -16f));
                    map.put("leg_l", BonePose.rot(42f * strike, 0f, -6f));
                    map.put("shin_l", BonePose.rot(-26f, 0f, 0f));
                    applyClenchedFist(map, true, 1.0f);
                    applyClenchedFist(map, false, 1.0f);
                } else if (style == CombatStyle.DARK_HALBERD) {
                    // 霸主踏步碎胸正踹
                    map.put("waist", BonePose.rot(14f * strike, -8f, 0f));
                    map.put("chest", BonePose.rot(8f * strike, 0f, 0f));
                    map.put("leg_r", BonePose.rot(98f * strike, 0f, 4f));
                    map.put("shin_r", BonePose.rot(Mth.lerp(strike, -68f, -4f), 0f, 0f));
                    map.put("leg_l", BonePose.rot(-12f, 6f, -4f));
                    map.put("shin_l", BonePose.rot(-16f, 0f, 0f));
                    map.put("arm_r", BonePose.rot(44f, 18f, 18f));
                    map.put("forearm_r", BonePose.rot(42f, 0f, -12f));
                    map.put("arm_l", BonePose.rot(44f, -18f, -18f));
                    map.put("forearm_l", BonePose.rot(42f, 0f, 12f));
                    applySplayedPalm(map, false);
                    applySplayedPalm(map, true);
                } else {
                    // 腾空回旋侧踢 / 二段旋风踢
                    map.put("waist", new BonePose(-16f, -28f * strike, 14f * strike, 0f, 2.4f * strike, 0f, 1.0f));
                    map.put("torso", BonePose.rot(-8f, -16f * strike, 4f));
                    map.put("chest", BonePose.rot(-6f, -10f * strike, 0f));
                    map.put("leg_r", BonePose.rot(102f * strike, -18f, 18f));
                    map.put("shin_r", BonePose.rot(-6f, 0f, 0f));
                    map.put("leg_l", BonePose.rot(-18f, 12f, -6f));
                    map.put("shin_l", BonePose.rot(-32f, 0f, 0f));
                    map.put("arm_r", BonePose.rot(54f, 20f, 16f));
                    map.put("forearm_r", BonePose.rot(54f, 0f, -16f));
                    map.put("arm_l", BonePose.rot(-28f, -16f, -22f));
                    map.put("forearm_l", BonePose.rot(48f, 0f, 14f));
                    applyClenchedFist(map, false, 1.0f);
                    applyKnifeHand(map, true);
                }
            }
            default -> { // ACTION_QTE_4: 四大流派终结技！
                if (style == CombatStyle.POWERHOUSE) {
                    // 大地崩裂升龙勾拳 -> 震天霸气定格
                    map.put("waist", new BonePose(Mth.lerp(strike, -18f, 10f), 22f * strike, 0f, 0f, 1.8f * strike, 0f, 1.0f));
                    map.put("torso", BonePose.rot(8f * strike, 18f * strike, 0f));
                    map.put("chest", BonePose.rot(12f * strike, 26f * strike, 0f));
                    map.put("arm_r", lerpBonePose(strike, BonePose.rot(-22f, 18f, 18f), BonePose.rot(148f, 10f, 6f)));
                    map.put("forearm_r", lerpBonePose(strike, BonePose.rot(76f, 0f, -14f), BonePose.rot(26f, 0f, -8f)));
                    map.put("arm_l", BonePose.rot(-24f, -18f, -20f));
                    map.put("forearm_l", BonePose.rot(66f, 0f, 16f));
                    applyClenchedFist(map, false, 1.0f);
                    applyClenchedFist(map, true, 1.0f);
                } else if (style == CombatStyle.AGILE_BLADE) {
                    // 零距离穿心十字双掌光刃闪（双臂先交叉胸前再向两侧凌厉斩开！）
                    map.put("waist", BonePose.rot(-12f, 0f, 0f));
                    map.put("chest", BonePose.rot(-10f, 0f, 0f));
                    map.put("arm_r", lerpBonePose(strike, BonePose.rot(78f, 38f, -18f), BonePose.rot(88f, -54f, 28f)));
                    map.put("forearm_r", BonePose.rot(12f, 0f, -8f));
                    map.put("arm_l", lerpBonePose(strike, BonePose.rot(78f, -38f, 18f), BonePose.rot(88f, 54f, -28f)));
                    map.put("forearm_l", BonePose.rot(12f, 0f, 8f));
                    applyKnifeHand(map, false);
                    applyKnifeHand(map, true);
                } else if (style == CombatStyle.DARK_HALBERD) {
                    // 帝斯修姆零距离单爪扼喉暗雷引爆！
                    map.put("waist", BonePose.rot(-8f, -14f * strike, 0f));
                    map.put("chest", BonePose.rot(-6f, -22f * strike, 0f));
                    map.put("head", BonePose.rot(6f, 10f * strike, 9f));
                    map.put("arm_l", lerpBonePose(strike, BonePose.rot(38f, -18f, -14f), BonePose.rot(104f, -6f, -6f)));
                    map.put("forearm_l", BonePose.rot(16f, 0f, 8f));
                    map.put("arm_r", BonePose.rot(-22f, 18f, 22f));
                    map.put("forearm_r", BonePose.rot(46f, 0f, -12f));
                    applySplayedPalm(map, true);
                    applySplayedPalm(map, false);
                } else {
                    // 圆谷经典过肩震地摔投 / 双掌零距奥特冲击破
                    if (branch) {
                        map.put("waist", BonePose.rot(-12f * strike, 0f, 0f));
                        map.put("chest", BonePose.rot(-10f * strike, 0f, 0f));
                        map.put("arm_r", lerpBonePose(strike, BonePose.rot(-18f, 18f, 18f), BonePose.rot(88f, 12f, -6f)));
                        map.put("forearm_r", BonePose.rot(14f, 0f, -8f));
                        map.put("arm_l", lerpBonePose(strike, BonePose.rot(-18f, -18f, -18f), BonePose.rot(88f, -12f, 6f)));
                        map.put("forearm_l", BonePose.rot(14f, 0f, 8f));
                        applySplayedPalm(map, false);
                        applySplayedPalm(map, true);
                    } else {
                        // 过肩抱摔：高举过肩 -> 猛然俯腰砸向地面！
                        float slamPhase = Mth.clamp((prog - 0.22f) / 0.45f, 0.0f, 1.0f);
                        map.put("waist", BonePose.rot(Mth.lerp(slamPhase, 14f, -26f), Mth.lerp(slamPhase, -22f, 18f), 0f));
                        map.put("chest", BonePose.rot(Mth.lerp(slamPhase, 16f, -22f), Mth.lerp(slamPhase, -26f, 24f), 0f));
                        map.put("arm_r", lerpBonePose(slamPhase, BonePose.rot(148f, -18f, 12f), BonePose.rot(52f, 18f, -12f)));
                        map.put("forearm_r", BonePose.rot(28f, 0f, -12f));
                        map.put("arm_l", lerpBonePose(slamPhase, BonePose.rot(142f, 18f, -12f), BonePose.rot(48f, -18f, 12f)));
                        map.put("forearm_l", BonePose.rot(28f, 0f, 12f));
                        applyClenchedFist(map, false, 0.95f);
                        applyClenchedFist(map, true, 0.95f);
                    }
                }
            }
        }
    }

    /**
     * 原版 `player.getAttackAnim(partial)` 挥手无缝兜底：即使在纯客户端本地挥击或挖掘工具交互时，也展现利落的奥特手刀/冲拳动作。
     */
    public static void applyRawSwingChoreography(
            Map<String, BonePose> map,
            UltraHeroSpec.UltraFormSpec form,
            float attackAnim
    ) {
        if (attackAnim <= 0.01f) return;
        float swing = Mth.sin(Mth.sqrt(attackAnim) * (float) Math.PI);
        boolean blade = form.special().combatStyle() == CombatStyle.AGILE_BLADE;
        map.put("torso", BonePose.rot(-6f * swing, 18f * swing, 0f));
        map.put("chest", BonePose.rot(-8f * swing, 26f * swing, 0f));
        map.put("arm_r", lerpBonePose(swing, map.get("arm_r"),
                blade ? BonePose.rot(86f, 32f, -22f) : BonePose.rot(94f, 12f, 4f)));
        map.put("forearm_r", lerpBonePose(swing, map.get("forearm_r"), BonePose.rot(12f, 0f, -8f)));
        if (blade) applyKnifeHand(map, false);
        else applyClenchedFist(map, false, 1.0f);
    }

    public static void applyHeroCanonicalIdleStance(
            Map<String, BonePose> map,
            String heroId,
            UltraHeroSpec.UltraFormSpec form,
            float age,
            float breath,
            float w,
            float headPitch,
            float headYaw,
            boolean belialHoldingBattlenizer
    ) {
        BonePose curArmR = map.getOrDefault("arm_r", BonePose.rot(0f, 0f, 0f));
        BonePose curForeR = map.getOrDefault("forearm_r", BonePose.rot(0f, 0f, 0f));
        BonePose curArmL = map.getOrDefault("arm_l", BonePose.rot(0f, 0f, 0f));
        BonePose curForeL = map.getOrDefault("forearm_l", BonePose.rot(0f, 0f, 0f));

        boolean isPowerBuild = "titus".equals(heroId) || "gaia".equals(heroId)
                || ("tiga".equals(heroId) && "power".equals(form.id()))
                || ("orb".equals(heroId) && "burnmite".equals(form.id()))
                || ("z".equals(heroId) && "beta_smash".equals(form.id()));

        if ("ultraman".equals(heroId)) {
            map.put("waist", BonePose.rot(-7.5f * w, 5f * w, 0f));
            map.put("torso", BonePose.rot(-5.5f * w, 4f * w, 0f));
            map.put("chest", BonePose.rot((-6.5f + breath * 0.6f) * w, 6f * w, 0f));
            map.put("leg_l", lerpBonePose(w, map.get("leg_l"), BonePose.rot(10f, -4f, -3f)));
            map.put("shin_l", lerpBonePose(w, map.get("shin_l"), BonePose.rot(-14f, 0f, 0f)));
            map.put("leg_r", lerpBonePose(w, map.get("leg_r"), BonePose.rot(-8f, 6f, 3f)));
            map.put("shin_r", lerpBonePose(w, map.get("shin_r"), BonePose.rot(-10f, 0f, 0f)));
            map.put("arm_l", lerpBonePose(w, curArmL, BonePose.rot(38f + breath, -8f, -10f)));
            map.put("forearm_l", lerpBonePose(w, curForeL, BonePose.rot(44f, 6f, 12f)));
            map.put("arm_r", lerpBonePose(w, curArmR, BonePose.rot(26f - breath, 10f, 10f)));
            map.put("forearm_r", lerpBonePose(w, curForeR, BonePose.rot(52f, -6f, -12f)));
            if (w > 0.5f) {
                applyKnifeHand(map, true);
                applyKnifeHand(map, false);
            }
        } else if ("tiga".equals(heroId)) {
            map.put("waist", BonePose.rot(-3f * w, -8f * w, 0f));
            map.put("torso", BonePose.rot(-2f * w, -10f * w, 0f));
            map.put("chest", BonePose.rot((-3f + breath * 0.5f) * w, -14f * w, 0f));
            map.put("leg_l", lerpBonePose(w, map.get("leg_l"), BonePose.rot(11f, -6f, -3f)));
            map.put("shin_l", lerpBonePose(w, map.get("shin_l"), BonePose.rot(-11f, 0f, 0f)));
            map.put("arm_l", lerpBonePose(w, curArmL, BonePose.rot(48f + breath * 0.8f, -10f, -9f)));
            map.put("forearm_l", lerpBonePose(w, curForeL, BonePose.rot(26f, 8f, 10f)));
            map.put("arm_r", lerpBonePose(w, curArmR, BonePose.rot(-8f, 14f, 12f)));
            map.put("forearm_r", lerpBonePose(w, curForeR, BonePose.rot(68f, 0f, -14f)));
            if (w > 0.5f) {
                applySplayedPalm(map, true);
                applyClenchedFist(map, false, 0.92f);
            }
        } else if ("zero".equals(heroId) || ("z".equals(heroId) && "alpha_edge".equals(form.id()))) {
            float tauntCycle = age % 150.0f;
            float noseBrush = (tauntCycle > 118.0f && tauntCycle < 142.0f)
                    ? Mth.sin(((tauntCycle - 118.0f) / 24.0f) * (float) Math.PI)
                    : 0.0f;
            map.put("waist", BonePose.rot(-3f * w, -10f * w, 0f));
            map.put("chest", BonePose.rot((-4f + breath * 0.6f) * w, -16f * w, 0f));
            map.put("arm_l", lerpBonePose(w, curArmL, BonePose.rot(54f + breath, -12f, -10f)));
            map.put("forearm_l", lerpBonePose(w, curForeL, BonePose.rot(22f, 4f, 8f)));
            BonePose baseR = BonePose.rot(16f, 12f, 12f);
            BonePose brushR = BonePose.rot(76f, 26f, -8f);
            BonePose baseForeR = BonePose.rot(62f, 0f, -12f);
            BonePose brushForeR = BonePose.rot(84f, 10f, -26f);
            map.put("arm_r", lerpBonePose(w, curArmR, lerpBonePose(noseBrush, baseR, brushR)));
            map.put("forearm_r", lerpBonePose(w, curForeR, lerpBonePose(noseBrush, baseForeR, brushForeR)));
            if (w > 0.5f) {
                applySplayedPalm(map, true);
                if (noseBrush > 0.35f) applyKnifeHand(map, false);
                else applyClenchedFist(map, false, 0.9f);
            }
        } else if ("belial".equals(heroId)) {
            map.put("waist", BonePose.rot(-8f * w, -8f * w, 2f * w));
            map.put("chest", BonePose.rot((-9f + breath * 0.8f) * w, -12f * w, 0f));
            map.put("head", BonePose.rot(-headPitch * 0.85f + 4f * w, -headYaw, 8.5f * w));
            map.put("arm_l", lerpBonePose(w, curArmL, BonePose.rot(52f + breath * 1.2f, -8f, -16f)));
            map.put("forearm_l", lerpBonePose(w, curForeL, BonePose.rot(26f, 6f, 10f)));
            if (belialHoldingBattlenizer) {
                map.put("arm_r", lerpBonePose(w, curArmR, BonePose.rot(34f, 8f, 10f)));
                map.put("forearm_r", lerpBonePose(w, curForeR, BonePose.rot(32f, 0f, -8f)));
                if (w > 0.5f) applyClenchedFist(map, false, 0.88f);
            } else {
                map.put("arm_r", lerpBonePose(w, curArmR, BonePose.rot(24f, 10f, 18f)));
                map.put("forearm_r", lerpBonePose(w, curForeR, BonePose.rot(36f, 0f, -12f)));
                if (w > 0.5f) applySplayedPalm(map, false);
            }
            if (w > 0.5f) applySplayedPalm(map, true);
        } else if (isPowerBuild) {
            map.put("waist", BonePose.rot(-6f * w, 0f, 0f));
            map.put("chest", BonePose.rot((-4f + breath * 0.7f) * w, 0f, 0f));
            map.put("leg_l", lerpBonePose(w, map.get("leg_l"), BonePose.rot(8f, -6f, -5.5f)));
            map.put("shin_l", lerpBonePose(w, map.get("shin_l"), BonePose.rot(-12f, 0f, 0f)));
            map.put("leg_r", lerpBonePose(w, map.get("leg_r"), BonePose.rot(-4f, 6f, 5.5f)));
            map.put("shin_r", lerpBonePose(w, map.get("shin_r"), BonePose.rot(-10f, 0f, 0f)));
            map.put("arm_l", lerpBonePose(w, curArmL, BonePose.rot(28f + breath * 0.6f, -6f, -16f)));
            map.put("forearm_l", lerpBonePose(w, curForeL, BonePose.rot(56f, 0f, 14f)));
            map.put("arm_r", lerpBonePose(w, curArmR, BonePose.rot(28f + breath * 0.6f, 6f, 16f)));
            map.put("forearm_r", lerpBonePose(w, curForeR, BonePose.rot(56f, 0f, -14f)));
            if (w > 0.5f) {
                applyClenchedFist(map, true, 0.95f);
                applyClenchedFist(map, false, 0.95f);
            }
        } else {
            map.put("waist", BonePose.rot(-4f * w, -7f * w, 0f));
            map.put("chest", BonePose.rot((-4f + breath * 0.6f) * w, -11f * w, 0f));
            map.put("arm_l", lerpBonePose(w, curArmL, BonePose.rot(42f + breath * 0.8f, -10f, -8f)));
            map.put("forearm_l", lerpBonePose(w, curForeL, BonePose.rot(48f, 6f, 12f)));
            map.put("arm_r", lerpBonePose(w, curArmR, BonePose.rot(16f, 12f, 10f)));
            map.put("forearm_r", lerpBonePose(w, curForeR, BonePose.rot(62f, 0f, -14f)));
            if (w > 0.5f) {
                applyClenchedFist(map, true, 0.88f);
                applyClenchedFist(map, false, 0.92f);
            }
        }
    }

    public static void applyCanonicalBeamChoreography(
            Map<String, BonePose> map,
            String heroId,
            UltraHeroSpec.UltraFormSpec form,
            float elapsed,
            float age
    ) {
        float recoil = (elapsed >= 5.2f) ? (Mth.sin(age * 1.85f) * 1.1f) : 0.0f;
        UltraHeroSpec.BeamPose beamPose = form.beam().pose();

        BonePose endChest, endArmR, endForeR, endArmL, endForeL;
        switch (beamPose) {
            case CROSS_L -> {
                endChest = BonePose.rot(-3f + recoil * 0.5f, 5f, 0f);
                endArmR = BonePose.rot(28f, 22f, -13f);
                endForeR = BonePose.rot(126f, 0f, 10f);
                endArmL = BonePose.rot(42f, -22f, 13f);
                endForeL = BonePose.rot(26f, 16f, 80f);
                applyKnifeHand(map, false);
                applyKnifeHand(map, true);
            }
            case CROSS_PLUS -> {
                endChest = BonePose.rot(-4f + recoil * 0.5f, 0f, 0f);
                endArmR = BonePose.rot(34f, 26f, -12f);
                endForeR = BonePose.rot(114f, 0f, -22f);
                endArmL = BonePose.rot(44f, -26f, 12f);
                endForeL = BonePose.rot(38f, 10f, 58f);
                applyKnifeHand(map, false);
                applyKnifeHand(map, true);
            }
            case BEAM_T -> {
                endChest = BonePose.rot(-3f + recoil * 0.5f, 0f, 0f);
                endArmR = BonePose.rot(30f, 24f, -10f);
                endForeR = BonePose.rot(120f, 0f, 4f);
                endArmL = BonePose.rot(48f, -26f, 14f);
                endForeL = BonePose.rot(18f, 14f, 84f);
                applyKnifeHand(map, false);
                applyKnifeHand(map, true);
            }
            case FOREHEAD -> {
                endChest = BonePose.rot(-4f + recoil * 0.4f, 0f, 0f);
                endArmR = BonePose.rot(76f, 24f, 10f);
                endForeR = BonePose.rot(68f, 12f, -36f);
                endArmL = BonePose.rot(72f, -24f, -10f);
                endForeL = BonePose.rot(64f, -12f, 36f);
                applyKnifeHand(map, false);
                applyKnifeHand(map, true);
            }
            default -> {
                endChest = BonePose.rot(-7f + recoil * 0.6f, 0f, 0f);
                endArmR = BonePose.rot(76f, 18f, -8f);
                endForeR = BonePose.rot(18f, 6f, -10f);
                endArmL = BonePose.rot(76f, -18f, 8f);
                endForeL = BonePose.rot(18f, -6f, 10f);
                applySplayedPalm(map, true);
                applySplayedPalm(map, false);
            }
        }

        if (elapsed < 5.5f) {
            if ("tiga".equals(heroId) && beamPose == UltraHeroSpec.BeamPose.CROSS_L) {
                if (elapsed < 2.4f) {
                    float p = elapsed / 2.4f;
                    map.put("chest", BonePose.rot(6f * p, 0f, 0f));
                    map.put("arm_r", lerpBonePose(p, BonePose.rot(65f, 35f, 0f), BonePose.rot(82f, -62f, 24f)));
                    map.put("forearm_r", BonePose.rot(10f, 0f, 0f));
                    map.put("arm_l", lerpBonePose(p, BonePose.rot(65f, -35f, 0f), BonePose.rot(82f, 62f, -24f)));
                    map.put("forearm_l", BonePose.rot(10f, 0f, 0f));
                } else if (elapsed < 4.2f) {
                    float p = (elapsed - 2.4f) / 1.8f;
                    map.put("chest", BonePose.rot(8f, 0f, 0f));
                    map.put("arm_r", lerpBonePose(p, BonePose.rot(82f, -62f, 24f), BonePose.rot(160f, 14f, -8f)));
                    map.put("forearm_r", BonePose.rot(14f, 0f, 0f));
                    map.put("arm_l", lerpBonePose(p, BonePose.rot(82f, 62f, -24f), BonePose.rot(160f, -14f, 8f)));
                    map.put("forearm_l", BonePose.rot(14f, 0f, 0f));
                } else {
                    float p = (elapsed - 4.2f) / 1.3f;
                    map.put("chest", lerpBonePose(p, BonePose.rot(8f, 0f, 0f), endChest));
                    map.put("arm_r", lerpBonePose(p, BonePose.rot(160f, 14f, -8f), endArmR));
                    map.put("forearm_r", lerpBonePose(p, BonePose.rot(14f, 0f, 0f), endForeR));
                    map.put("arm_l", lerpBonePose(p, BonePose.rot(160f, -14f, 8f), endArmL));
                    map.put("forearm_l", lerpBonePose(p, BonePose.rot(14f, 0f, 0f), endForeL));
                }
                return;
            } else if ("z".equals(heroId) && (beamPose == UltraHeroSpec.BeamPose.CROSS_PLUS || beamPose == UltraHeroSpec.BeamPose.CROSS_L)) {
                if (elapsed < 3.8f) {
                    float zPhase = elapsed / 3.8f;
                    float swingY = (zPhase < 0.5f) ? Mth.lerp(zPhase * 2f, -34f, 34f) : Mth.lerp((zPhase - 0.5f) * 2f, 34f, -28f);
                    float swingX = Mth.lerp(zPhase, 118f, 52f);
                    map.put("chest", BonePose.rot(-2f, swingY * 0.25f, 0f));
                    map.put("arm_r", BonePose.rot(swingX, swingY, -10f));
                    map.put("forearm_r", BonePose.rot(24f, 0f, -8f));
                    map.put("arm_l", BonePose.rot(26f, -18f, -14f));
                    map.put("forearm_l", BonePose.rot(58f, 0f, 18f));
                } else {
                    float p = (elapsed - 3.8f) / 1.7f;
                    map.put("chest", endChest);
                    map.put("arm_r", lerpBonePose(p, BonePose.rot(52f, -28f, -10f), endArmR));
                    map.put("forearm_r", lerpBonePose(p, BonePose.rot(24f, 0f, -8f), endForeR));
                    map.put("arm_l", lerpBonePose(p, BonePose.rot(26f, -18f, -14f), endArmL));
                    map.put("forearm_l", lerpBonePose(p, BonePose.rot(58f, 0f, 18f), endForeL));
                }
                return;
            } else if ("mebius".equals(heroId)) {
                if (elapsed < 3.4f) {
                    float p = elapsed / 3.4f;
                    map.put("chest", BonePose.rot(4f * p, -10f * (1f - p), 0f));
                    map.put("arm_l", lerpBonePose(p, BonePose.rot(48f, -20f, 12f), BonePose.rot(154f, -10f, 6f)));
                    map.put("forearm_l", BonePose.rot(34f * (1f - p) + 12f, 0f, 24f));
                    map.put("arm_r", lerpBonePose(p, BonePose.rot(52f, 34f, -16f), BonePose.rot(72f, -24f, 18f)));
                    map.put("forearm_r", BonePose.rot(42f, 0f, -18f));
                } else {
                    float p = (elapsed - 3.4f) / 2.1f;
                    map.put("chest", endChest);
                    map.put("arm_l", lerpBonePose(p, BonePose.rot(154f, -10f, 6f), endArmL));
                    map.put("forearm_l", lerpBonePose(p, BonePose.rot(12f, 0f, 24f), endForeL));
                    map.put("arm_r", lerpBonePose(p, BonePose.rot(72f, -24f, 18f), endArmR));
                    map.put("forearm_r", lerpBonePose(p, BonePose.rot(42f, 0f, -18f), endForeR));
                }
                return;
            } else if ("taro".equals(heroId) || beamPose == UltraHeroSpec.BeamPose.BEAM_T) {
                if (elapsed < 3.5f) {
                    float p = elapsed / 3.5f;
                    map.put("chest", BonePose.rot(10f * (1f - p) - 6f * p, 0f, 0f));
                    map.put("arm_r", lerpBonePose(p, BonePose.rot(146f, -34f, 26f), BonePose.rot(28f, 32f, -18f)));
                    map.put("forearm_r", lerpBonePose(p, BonePose.rot(12f, 0f, 0f), BonePose.rot(68f, 0f, -28f)));
                    map.put("arm_l", lerpBonePose(p, BonePose.rot(146f, 34f, -26f), BonePose.rot(28f, -32f, 18f)));
                    map.put("forearm_l", lerpBonePose(p, BonePose.rot(12f, 0f, 0f), BonePose.rot(68f, 0f, 28f)));
                    applyClenchedFist(map, false, 1.0f);
                    applyClenchedFist(map, true, 1.0f);
                } else {
                    float p = (elapsed - 3.5f) / 2.0f;
                    map.put("chest", endChest);
                    map.put("arm_r", lerpBonePose(p, BonePose.rot(28f, 32f, -18f), endArmR));
                    map.put("forearm_r", lerpBonePose(p, BonePose.rot(68f, 0f, -28f), endForeR));
                    map.put("arm_l", lerpBonePose(p, BonePose.rot(28f, -32f, 18f), endArmL));
                    map.put("forearm_l", lerpBonePose(p, BonePose.rot(68f, 0f, 28f), endForeL));
                }
                return;
            } else if (beamPose == UltraHeroSpec.BeamPose.DUAL_HAND) {
                float p = Mth.clamp((elapsed - 2.6f) / 2.6f, 0.0f, 1.0f);
                BonePose pullChest = BonePose.rot(8f, -14f, 0f);
                BonePose pullArmR = ("zero".equals(heroId)) ? BonePose.rot(88f, -12f, 14f) : BonePose.rot(-18f, -16f, 22f);
                BonePose pullForeR = BonePose.rot(76f, 0f, -16f);
                BonePose pullArmL = ("gaia".equals(heroId)) ? BonePose.rot(96f, -16f, -10f) : BonePose.rot(-18f, 16f, -22f);
                BonePose pullForeL = BonePose.rot(76f, 0f, 16f);
                map.put("waist", BonePose.rot(-10f * (1f - p * 0.4f), 0f, 0f));
                map.put("chest", lerpBonePose(p, pullChest, endChest));
                map.put("arm_r", lerpBonePose(p, pullArmR, endArmR));
                map.put("forearm_r", lerpBonePose(p, pullForeR, endForeR));
                map.put("arm_l", lerpBonePose(p, pullArmL, endArmL));
                map.put("forearm_l", lerpBonePose(p, pullForeL, endForeL));
                return;
            } else {
                float p = Mth.clamp(elapsed / 4.6f, 0.0f, 1.0f);
                map.put("chest", lerpBonePose(p, BonePose.rot(6f, -8f, 0f), endChest));
                map.put("arm_r", lerpBonePose(p, BonePose.rot(58f, -54f, 28f), endArmR));
                map.put("forearm_r", lerpBonePose(p, BonePose.rot(22f, 0f, 0f), endForeR));
                map.put("arm_l", lerpBonePose(p, BonePose.rot(58f, 48f, -28f), endArmL));
                map.put("forearm_l", lerpBonePose(p, BonePose.rot(22f, 0f, 0f), endForeL));
                return;
            }
        }

        map.put("torso", BonePose.rot(-2f + recoil * 0.4f, (beamPose == UltraHeroSpec.BeamPose.CROSS_L ? 4f : 0f), 0f));
        map.put("chest", endChest);
        map.put("arm_r", endArmR);
        map.put("forearm_r", endForeR);
        map.put("hand_r", BonePose.rot(-6f, 0f, 0f));
        map.put("arm_l", endArmL);
        map.put("forearm_l", endForeL);
        map.put("hand_l", BonePose.rot(-6f, 0f, 0f));
    }

    public static void applyCanonicalSpecialSkillChoreography(
            Map<String, BonePose> map,
            String heroId,
            UltraHeroSpec.UltraFormSpec form,
            float elapsed
    ) {
        SpecialArchetype arch = form.special().archetype();
        if (arch == SpecialArchetype.LIGHT_WING_FIELD) {
            float deploy = Mth.clamp(elapsed / 2.8f, 0.0f, 1.0f);
            float settle = Mth.clamp((elapsed - 3.0f) / 3.0f, 0.0f, 1.0f);
            float spread = Mth.sin(deploy * (float) Math.PI * 0.5f) * (1.0f - settle * 0.12f);
            map.put("waist", BonePose.rot(-4f, 0f, 0f));
            map.put("torso", BonePose.rot(-5f, 0f, 0f));
            map.put("chest", BonePose.rot(-8f, 0f, 0f));
            map.put("head", BonePose.rot(-7f, 0f, 0f));
            map.put("arm_r", BonePose.rot(58f + 10f * spread, -34f - 12f * spread, 24f + 36f * spread));
            map.put("forearm_r", BonePose.rot(18f, 0f, 14f * spread));
            map.put("arm_l", BonePose.rot(58f + 10f * spread, 34f + 12f * spread, -24f - 36f * spread));
            map.put("forearm_l", BonePose.rot(18f, 0f, -14f * spread));
            applySplayedPalm(map, false);
            applySplayedPalm(map, true);
        } else if (arch == SpecialArchetype.GALAXY_SHIELD_LANCE) {
            float p = Mth.clamp(elapsed / 4.4f, 0.0f, 1.0f);
            map.put("waist", BonePose.rot(-5f, Mth.lerp(p, -10f, 16f), 0f));
            map.put("torso", BonePose.rot(-4f, Mth.lerp(p, -12f, 20f), 0f));
            map.put("chest", BonePose.rot(-6f, Mth.lerp(p, -18f, 28f), 0f));
            map.put("arm_l", BonePose.rot(84f, -20f, 16f));
            map.put("forearm_l", BonePose.rot(26f, 0f, 10f));
            applyClenchedFist(map, true, 0.92f);
            map.put("arm_r", lerpBonePose(p, BonePose.rot(146f, -26f, 12f), BonePose.rot(92f, 8f, -18f)));
            map.put("forearm_r", lerpBonePose(p, BonePose.rot(48f, 0f, -8f), BonePose.rot(8f, 0f, -4f)));
            applyKnifeHand(map, false);
        } else if (arch == SpecialArchetype.KNIGHT_SWORD_STORM) {
            float p = Mth.clamp(elapsed / 4.2f, 0.0f, 1.0f);
            float cut = Mth.sin(p * (float) Math.PI);
            map.put("waist", BonePose.rot(-7f, Mth.lerp(p, -22f, 26f), 2f * cut));
            map.put("torso", BonePose.rot(-6f, Mth.lerp(p, -20f, 30f), 0f));
            map.put("chest", BonePose.rot(-7f, Mth.lerp(p, -28f, 38f), 0f));
            map.put("head", BonePose.rot(-5f, Mth.lerp(p, -10f, 12f), 0f));
            map.put("arm_r", lerpBonePose(p, BonePose.rot(154f, -30f, 18f), BonePose.rot(62f, 28f, -28f)));
            map.put("forearm_r", lerpBonePose(p, BonePose.rot(54f, 0f, 12f), BonePose.rot(8f, 0f, -8f)));
            applyKnifeHand(map, false);
            map.put("arm_l", lerpBonePose(p, BonePose.rot(-20f, -20f, -14f), BonePose.rot(42f, -26f, 20f)));
            map.put("forearm_l", BonePose.rot(48f, 0f, 14f));
            applyClenchedFist(map, true, 0.92f);
        } else if (arch == SpecialArchetype.SLUGGER_CRESCENT || arch == SpecialArchetype.TWIN_SLUGGERS) {
            boolean twin = (arch == SpecialArchetype.TWIN_SLUGGERS);
            float p = Mth.clamp(elapsed / 5.5f, 0.0f, 1.0f);
            map.put("torso", BonePose.rot(-5f, Mth.lerp(p, -16f, 24f), 0f));
            map.put("chest", BonePose.rot(-6f, Mth.lerp(p, -18f, 30f), 0f));
            map.put("arm_r", lerpBonePose(p, BonePose.rot(154f, 18f, -12f), BonePose.rot(96f, -22f, -24f)));
            map.put("forearm_r", lerpBonePose(p, BonePose.rot(58f, 0f, -18f), BonePose.rot(14f, 0f, -10f)));
            applySplayedPalm(map, false);
            if (twin) {
                map.put("arm_l", lerpBonePose(p, BonePose.rot(154f, -18f, 12f), BonePose.rot(96f, 22f, 24f)));
                map.put("forearm_l", lerpBonePose(p, BonePose.rot(58f, 0f, 18f), BonePose.rot(14f, 0f, 10f)));
                applySplayedPalm(map, true);
            } else {
                map.put("arm_l", BonePose.rot(-18f, -20f, -14f));
                map.put("forearm_l", BonePose.rot(54f, 0f, 16f));
                applyClenchedFist(map, true, 0.9f);
            }
        } else if (arch == SpecialArchetype.RAZOR_BOOMERANG) {
            float p = Mth.clamp(elapsed / 5.0f, 0.0f, 1.0f);
            map.put("torso", BonePose.rot(-4f, Mth.lerp(p, -18f, 24f), 0f));
            map.put("chest", BonePose.rot(-6f, Mth.lerp(p, -22f, 30f), 0f));
            map.put("arm_r", lerpBonePose(p, BonePose.rot(138f, -24f, 18f), BonePose.rot(92f, 18f, -18f)));
            map.put("forearm_r", lerpBonePose(p, BonePose.rot(32f, 0f, 0f), BonePose.rot(12f, 0f, -10f)));
            applySplayedPalm(map, false);
            map.put("arm_l", BonePose.rot(-20f, -22f, -14f));
            map.put("forearm_l", BonePose.rot(56f, 0f, 16f));
            applyClenchedFist(map, true, 0.9f);
        } else {
            float p = Mth.clamp(elapsed / 4.8f, 0.0f, 1.0f);
            map.put("torso", BonePose.rot(-5f, Mth.lerp(p, -20f, 26f), 0f));
            map.put("chest", BonePose.rot(-7f, Mth.lerp(p, -26f, 34f), 0f));
            map.put("arm_r", lerpBonePose(p, BonePose.rot(128f, -30f, 24f), BonePose.rot(84f, 28f, -28f)));
            map.put("forearm_r", BonePose.rot(16f, 0f, -12f));
            applyKnifeHand(map, false);
            map.put("arm_l", BonePose.rot(-22f, -22f, -16f));
            map.put("forearm_l", BonePose.rot(54f, 0f, 16f));
            applyClenchedFist(map, true, 0.9f);
        }
    }
}
