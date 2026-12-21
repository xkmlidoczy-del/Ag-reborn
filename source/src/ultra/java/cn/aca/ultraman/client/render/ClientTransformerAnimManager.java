package cn.aca.ultraman.client.render;

import cn.aca.ultraman.client.geo.BedrockGeoModel.BonePose;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;

import java.util.HashMap;
import java.util.Map;

/**
 * 19 件圆谷变身器 3D 机械可动状态机（V20 M3）：
 * - 100% 零玩家视角镜头控制（绝不修改玩家 yaw / pitch / FOV，仅驱动物品自身 PoseStack 与内部机械子骨骼）；
 * - 右键触发 16 tick（0.8 秒）考据级机械展开动画：
 *   贝塔魔棒按红钮弹顶盖、奥特眼镜举镜亮窗、奥特徽章星翼闪耀、梦比优斯气息拨转赤红水晶球 720°、
 *   赛罗眼镜从折叠手枪态 180° 弹开为飞翼护目镜、星之闪光举天聚星光、泰塔斯钥匙扣贴靠泰迦火花感应球、
 *   欧布圆环扣扳机双隼翼弹开、泽塔升华器青蓝滑刃扫过三枚奥特勋章、神光棒双翼展开成 V 字胸甲、
 *   蓝宝锥双光内芯高速旋转、终极战斗仪顶端恶魔双爪张开迸发暗雷、
 *   戴拿闪光器翻盖展晶、阿古茹变身器展开双刃、高斯变身器旋开月冠、杰斯提斯枪手展开双翼前探枪尖。
 */
public final class ClientTransformerAnimManager {
    private static final long ANIM_DURATION_NANOS = 820_000_000L; // 0.82s 顺滑机械展开

    private static String activeDeviceId = "";
    private static long triggerNanos = 0L;

    private ClientTransformerAnimManager() {}

    public static void trigger(String deviceId) {
        activeDeviceId = deviceId == null ? "" : deviceId;
        triggerNanos = System.nanoTime();
    }

    /**
     * 返回当前变身器机械激活进度 [0.0, 1.0]，未处于激活演出时返回 0.0f。
     */
    public static float getProgress(String deviceId) {
        if (deviceId == null || !deviceId.equals(activeDeviceId) || triggerNanos == 0L) {
            return 0.0f;
        }
        long elapsed = System.nanoTime() - triggerNanos;
        if (elapsed < 0L || elapsed > ANIM_DURATION_NANOS) {
            return 0.0f;
        }
        return Mth.clamp((float) elapsed / (float) ANIM_DURATION_NANOS, 0.0f, 1.0f);
    }

    public static boolean isAnyActive() {
        if (triggerNanos == 0L) return false;
        long elapsed = System.nanoTime() - triggerNanos;
        return elapsed >= 0L && elapsed <= ANIM_DURATION_NANOS;
    }

    public static String activeDeviceId() {
        return isAnyActive() ? activeDeviceId : "";
    }

    /**
     * 弹性机械到位曲线：前 35% 快速弹出并带轻微机械卡扣回弹，中段保持完全展开闪耀，末 20% 顺滑复位。
     */
    public static float mechanicalDeployCurve(float prog) {
        if (prog <= 0.001f) return 0.0f;
        if (prog < 0.34f) {
            float t = prog / 0.34f;
            float ease = 1.0f - (1.0f - t) * (1.0f - t) * (1.0f - t);
            return ease + 0.08f * Mth.sin(t * (float) Math.PI);
        }
        if (prog < 0.78f) {
            return 1.0f;
        }
        float t = (prog - 0.78f) / 0.22f;
        return 1.0f - t * t * (3.0f - 2.0f * t);
    }

    /**
     * 应用第一人称手持变身器的特摄起手举升姿态（完全仅作用于物品自身 PoseStack，零镜头锁定！）。
     */
    public static void applyFirstPersonRaise(String deviceId, float prog, boolean isRightHand, PoseStack pose) {
        if (prog <= 0.001f) return;
        float k = mechanicalDeployCurve(prog);
        float side = isRightHand ? 1.0f : -1.0f;

        switch (deviceId) {
            case "ultra_eye", "ultra_zero_eye" -> {
                // 赛文 / 赛罗眼镜：向画面中上方眼眉侧轻抬，刻意留出准星视野不遮挡战斗观察
                pose.translate(-side * 0.16f * k, 0.17f * k, -0.10f * k);
                pose.mulPose(Axis.YP.rotationDegrees(side * 16f * k));
                pose.mulPose(Axis.XP.rotationDegrees(-10f * k));
            }
            case "beam_flasher" -> {
                // 乔尼亚斯星之闪光：前段高举吸纳星光，后段收向额前高度
                float sky = prog < 0.45f ? Mth.sin((prog / 0.45f) * (float) Math.PI * 0.5f) : 1.0f;
                float toBrow = prog >= 0.45f ? Mth.clamp((prog - 0.45f) / 0.35f, 0.0f, 1.0f) : 0.0f;
                pose.translate(-side * (0.10f * sky + 0.10f * toBrow), 0.22f * sky - 0.04f * toBrow, -0.08f * toBrow);
            }
            case "mebius_brace", "titus_badge", "max_spark", "knight_brace" -> {
                // 护腕系（梦比优斯气息 / 泰迦火花+泰塔斯钥匙扣 / 麦克斯火花 / 骑士手镯）：横置胸前展示晶核与展开翼
                pose.translate(-side * 0.18f * k, 0.12f * k, -0.06f * k);
                pose.mulPose(Axis.ZP.rotationDegrees(side * 24f * k));
                pose.mulPose(Axis.YP.rotationDegrees(side * 18f * k));
            }
            case "agulater", "just_lancer" -> {
                // 阿古茹变身器 / 杰斯提斯枪手：展刃后收向胸前，不遮挡画面中央准星
                pose.translate(-side * 0.16f * k, 0.13f * k, -0.07f * k);
                pose.mulPose(Axis.ZP.rotationDegrees(side * 20f * k));
                pose.mulPose(Axis.XP.rotationDegrees(-8f * k));
            }
            case "evoltruster" -> {
                // 进化信赖者：握柄前举、双翼在视线下方展开，核心举至胸前上方但不遮准星
                pose.translate(-side * 0.14f * k, 0.20f * k, -0.08f * k);
                pose.mulPose(Axis.XP.rotationDegrees(-14f * k));
                pose.mulPose(Axis.ZP.rotationDegrees(side * 12f * k));
            }
            default -> {
                // 魔棒 / 神光棒 / 欧布圆环 / 泽塔升华器 / 蓝宝锥 / 终极战斗仪：经典 45° 高举迎光姿态
                pose.translate(-side * 0.12f * k, 0.20f * k, -0.08f * k);
                pose.mulPose(Axis.XP.rotationDegrees(-16f * k));
                pose.mulPose(Axis.ZP.rotationDegrees(side * 10f * k));
            }
        }
    }

    /**
     * 构建每件变身器专属的 3D 机械子骨骼实时姿态（常态呼吸 + 右键激活机械联动）。
     */
    public static Map<String, BonePose> buildDeviceBonePoses(String deviceId, float ageTicks, float prog) {
        Map<String, BonePose> poses = new HashMap<>();
        float k = mechanicalDeployCurve(prog);
        float idleFloat = Mth.sin(ageTicks * 0.08f);

        switch (deviceId) {
            case "beta_capsule" -> {
                // 圆红钮按入凹槽 + 顶端镀铬透明闪光头弹出点亮等离子灯芯
                if (k > 0.001f) {
                    poses.put("red_button", BonePose.transRot(0f, 0f, 0.18f * k, 0f, 0f, 0f));
                    poses.put("top_cap", BonePose.transRot(0f, 1.05f * k, 0f, 0f, prog * 360f, 0f));
                }
            }
            case "ultra_eye" -> {
                // 常态微收 16° 猫眼便携折角，激活时展平贴合眼眉
                float fold = Mth.lerp(k, 16f, -3f);
                poses.put("wing_frame_l", BonePose.rot(0f, fold, -2f * k));
                poses.put("wing_frame_r", BonePose.rot(0f, -fold, 2f * k));
            }
            case "ultra_badge" -> {
                poses.put("star_wing_l", BonePose.rot(0f, -5f * k, -6f * k));
                poses.put("star_wing_r", BonePose.rot(0f, 5f * k, 6f * k));
                poses.put("core_jewel", BonePose.rot(0f, 0f, k * 90f));
            }
            case "mebius_brace" -> {
                // 梦比优斯气息：深酒红 5 层 3D 真圆水晶球常态微转，激活时高速拨转 720°！
                float spin = ageTicks * 2.5f + prog * 720f;
                poses.put("crystal_globe", BonePose.rot(16f * k, spin, 0f));
                poses.put("gold_bezel", BonePose.rot(0f, 0f, 22f * k));
            }
            case "ultra_zero_eye" -> {
                // 赛罗眼镜：常态握把后收隐藏于银框背侧；右键激活瞬间从双折赛罗手枪态 115° 啪地弹开锁定为 0° 飞翼护目镜！
                if (prog > 0.001f) {
                    float gunFold = (1.0f - k) * 115f;
                    poses.put("visor_wing_l", BonePose.rot(0f, 0f, gunFold));
                    poses.put("gun_grip", BonePose.transRot(0.45f * k, 1.45f * k, 0.65f * k, -82f * k, 0f, 14f * k));
                } else {
                    poses.put("gun_grip", BonePose.transRot(0.45f, 1.45f, 0.65f, -82f, 0f, 14f));
                }
            }
            case "beam_flasher" -> {
                // 乔尼亚斯无手柄纯翠绿五角星额章：外层黑银五角星框与星体严丝合缝对齐，内部星晶核心高速闪耀！
                poses.put("astro_crystal", BonePose.rot(0f, 0f, ageTicks * 1.8f + prog * 180f));
                poses.put("halo_ring", BonePose.rot(0f, 0f, 0f));
            }
            case "titus_badge" -> {
                // 带 U 型扣环的泰塔斯蓝晶光饰钥匙扣向下 -4.25u 精准贴靠泰迦火花乳白水晶感应盘，黑金火焰角同步张开！
                float hover = (1.0f - k) * 0.30f * idleFloat;
                poses.put("titas_key_holder", BonePose.transRot(0f, -4.25f * k + hover, 0.15f * k, 8f * k, 0f, 0f));
                poses.put("spark_wing_l", BonePose.rot(0f, 0f, -16f * k));
                poses.put("spark_wing_r", BonePose.rot(0f, 0f, 16f * k));
            }
            case "orb_ring" -> {
                // 欧布圆环：常态圆腹银红双翼微收护住银色中枢台，扣动侧红扳机后双翼向两侧饱满展开！
                float wingZ = Mth.lerp(k, -18f, 6f);
                poses.put("trigger_btn", BonePose.transRot(0.42f * k, 0f, 0f, 0f, 0f, 0f));
                poses.put("falcon_wing_l", BonePose.rot(0f, 0f, wingZ));
                poses.put("falcon_wing_r", BonePose.rot(0f, 0f, -wingZ));
            }
            case "z_riser" -> {
                // 泽塔升华器：右侧冰青光导滑刃（-X）横向扫过左侧天蓝翼板（+X）上的三枚正圆赤红奥特勋章！
                float sweep = prog > 0.001f ? Mth.sin(Mth.clamp(prog / 0.65f, 0f, 1f) * (float) Math.PI) : 0f;
                poses.put("slide_blade", BonePose.transRot(5.15f * sweep - 0.35f * k, 0f, -0.25f * sweep, 0f, 0f, 8f * k));
                poses.put("medal_rack", BonePose.transRot(0.35f * k, 0f, 0f, 0f, 0f, -5f * k));
                poses.put("trigger_btn", BonePose.transRot(0.42f * k, 0f, 0f, 0f, 0f, 0f));
            }
            case "sparklence" -> {
                // 迪迦火花棱镜：0° 常态双厚翼严丝合缝包裹水晶尖冠与圆网孔扬声器，按动金钮后展开 ±34° 化作 V 字胸甲！
                float wingAngle = Mth.lerp(k, 0f, 34f);
                poses.put("gold_button", BonePose.transRot(0f, 0f, 0.34f * k, 0f, 0f, 0f));
                poses.put("wing_l", BonePose.rot(0f, 0f, wingAngle));
                poses.put("wing_r", BonePose.rot(0f, 0f, -wingAngle));
                poses.put("crystal_core", BonePose.rot(0f, 0f, 0f));
            }
            case "esplender" -> {
                // 盖亚蓝宝锥：一体纯金 V 型胸甲块微震，倒梯形海蓝大晶面深处的红蓝双光芯高速旋转共振！
                poses.put("inner_core", BonePose.rot(0f, ageTicks * 2.2f + prog * 540f, 25f * k));
                poses.put("breastar_wing_l", BonePose.rot(0f, -5f * k, 7f * k));
                poses.put("breastar_wing_r", BonePose.rot(0f, 5f * k, -7f * k));
            }
            case "giga_battlenizer" -> {
                // 贝利亚千兆格斗仪（两头粗对称黑曜长杵）：上下两端长方重锤末端的机械短三齿爪口同步张开迸发暗雷！
                float breathe = 1.5f * (0.5f + 0.5f * idleFloat);
                float open = breathe + 16f * k;
                poses.put("top_claw_l", BonePose.rot(0f, 0f, open));
                poses.put("top_claw_r", BonePose.rot(0f, 0f, -open));
                poses.put("bot_claw_l", BonePose.rot(0f, 0f, -open * 0.9f));
                poses.put("bot_claw_r", BonePose.rot(0f, 0f, open * 0.9f));
            }
            case "reflasher" -> {
                // 戴拿闪光器：手腕扣动侧扳机，紫晶上盖沿 180° 铰链翻开并旋转聚光
                poses.put("wrist_trigger", BonePose.transRot(0.32f * k, 0f, 0f, 0f, 0f, 0f));
                poses.put("jewel_hinge", BonePose.rot(-168f * k, 0f, 0f));
                poses.put("jewel_lens", BonePose.rot(0f, 0f, ageTicks * 2.2f + 180f * k));
                poses.put("top_clasp", BonePose.transRot(0f, 0.24f * k, -0.16f * k, 0f, 0f, 0f));
            }
            case "agulater" -> {
                // 阿古茹变身器：海蓝核心外环旋转，两片刻纹长刃向左右展开后向上翻转
                poses.put("azure_crystal", BonePose.rot(0f, ageTicks * 2.4f + prog * 360f, 0f));
                poses.put("pivot_ring", BonePose.rot(0f, 0f, 18f * k));
                poses.put("blade_l", BonePose.rot(0f, 0f, -34f * k));
                poses.put("blade_r", BonePose.rot(0f, 0f, 34f * k));
            }
            case "cosmo_pluck" -> {
                // 高斯变身器：顶端月冠沿铰链展开，月核旋转，手柄扳机扣合后释放柔光
                poses.put("trigger_latch", BonePose.transRot(0.26f * k, 0f, 0f, 0f, 0f, 0f));
                poses.put("pluck_hinge", BonePose.rot(-146f * k, 0f, 0f));
                poses.put("moon_crown", BonePose.rot(0f, 0f, 180f * k));
                poses.put("luna_core", BonePose.rot(0f, ageTicks * 1.8f + 360f * k, 0f));
            }
            case "just_lancer" -> {
                // 杰斯提斯枪手：双翼完全展开，长枪式中轴前探，橙金核心旋转
                poses.put("wing_l", BonePose.rot(0f, 0f, -38f * k));
                poses.put("wing_r", BonePose.rot(0f, 0f, 38f * k));
                poses.put("lance", BonePose.transRot(0f, 1.15f * k, 0f, 0f, 0f, 0f));
                poses.put("justice_core", BonePose.rot(0f, 0f, ageTicks * 2.0f + 180f * k));
            }
            case "evoltruster" -> {
                // 进化信赖者：银翼手柄展开，蓝翼与扳机联动，光之核心自转并蓄能
                poses.put("wing_l", BonePose.rot(0f, 0f, -30f * k));
                poses.put("wing_r", BonePose.rot(0f, 0f, 30f * k));
                poses.put("trigger_lever", BonePose.transRot(0f, 0f, -0.24f * k, 0f, 0f, 0f));
                poses.put("core_orb", BonePose.rot(0f, ageTicks * 2.2f + 320f * k, 0f));
            }
            case "max_spark" -> {
                // 麦克斯火花：护腕双翼展开，红金晶核高速旋转并扣动侧按钮
                poses.put("spark_wing_l", BonePose.rot(0f, 0f, -34f * k));
                poses.put("spark_wing_r", BonePose.rot(0f, 0f, 34f * k));
                poses.put("spark_core", BonePose.rot(0f, 0f, ageTicks * 2.4f + 420f * k));
                poses.put("trigger_btn", BonePose.transRot(0.22f * k, 0f, 0f, 0f, 0f, 0f));
            }
            case "knight_brace" -> {
                // 骑士手镯：蓝银剑翼沿铰链展开，骑士晶核旋转，锁扣压合
                poses.put("blade_l", BonePose.rot(0f, 0f, -32f * k));
                poses.put("blade_r", BonePose.rot(0f, 0f, 32f * k));
                poses.put("core_jewel", BonePose.rot(0f, 0f, ageTicks * 2.1f + 360f * k));
                poses.put("latch", BonePose.transRot(0f, 0f, -0.20f * k, 0f, 0f, 0f));
            }
        }
        return poses;
    }
}
