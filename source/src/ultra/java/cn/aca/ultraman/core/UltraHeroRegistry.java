package cn.aca.ultraman.core;

import cn.aca.ultraman.core.UltraHeroSpec.*;

import java.util.*;

/**
 * 考据核验版 19 位奥特曼（46 形态）注册表（V20 M3 奈克瑟斯/麦克斯/希卡利扩编与既有阵容兼容版）：
 * - 四梯队属性全面强化（对标 120~480 HP 怪兽生态）：
 *   1. 标准均衡态（总生命 120~135 HP，攻击 +32~36，护甲 +22~24，韧性 +14）；
 *   2. 高速敏捷态（总生命 116~130 HP，攻击 +32~38，护甲 +20~23，韧性 +12，攻速 +1.45）；
 *   3. 刚力重装态（总生命 160~175 HP，攻击 +44~50，护甲 +26~28，韧性 +18，抗击退 1.00）；
 *   4. 究极/霸主态（总生命 215~260 HP，攻击 +54~66，护甲 +29~30，韧性 +22，抗击退 1.00）。
 */
public final class UltraHeroRegistry {
    private static final Map<String, UltraHeroSpec> HEROES = new LinkedHashMap<>();
    private static final Map<String, String> TRANSFORMER_TO_HERO = new LinkedHashMap<>();

    static {
        // ==================== M78 光之国谱系 (5位) ====================
        register(new UltraHeroSpec(
                "ultraman", "初代奥特曼", "Ultraman", "昭和", "land_of_light",
                "beta_capsule", "贝塔魔棒", 0xFFD92B2B, 0xFFE6ECF5,
                List.of(form("type_c", "C型经典态", "Type-C", "ultraman", "ultraman",
                        100f, 34f, 22f, 1.34f, 4.5f,
                        beam("spacium", "斯派修姆光线", BeamPose.CROSS_L, 0xFFFFFFFF, 0xFF5CE1FF, 11.5f, 0.58f, 50f, 4),
                        special("ultra_slash", "八分光轮", SpecialArchetype.RAZOR_BOOMERANG, CombatStyle.BALANCED, "矩形奥特屏障",
                                0xFFFFFFFF, 0xFF88ECFF, 28.0f, 1.05f, 28),
                        0xFFD92B2B, 0xFFFFF28A, 0xFF38D4FF, false, ""))
        ));

        register(new UltraHeroSpec(
                "seven", "赛文奥特曼", "Ultraman Seven", "昭和", "land_of_light",
                "ultra_eye", "奥特眼镜", 0xFFC81E2B, 0xFFDDE3EB,
                List.of(form("base", "赛文常态", "Seven", "seven", "seven",
                        102f, 34f, 22f, 1.38f, 4.5f,
                        beam("emerium", "艾梅利姆光线", BeamPose.FOREHEAD, 0xFFFFFFFF, 0xFF3BFF85, 11.0f, 0.45f, 54f, 3),
                        special("eye_slugger", "意念冰斧头镖", SpecialArchetype.SLUGGER_CRESCENT, CombatStyle.AGILE_BLADE, "奥特念力屏障",
                                0xFFFFFFFF, 0xFF5CFFB2, 32.0f, 1.12f, 26),
                        0xFFC81E2B, 0xFFFFEB70, 0xFF3BFF85, false, ""))
        ));

        register(new UltraHeroSpec(
                "taro", "泰罗奥特曼", "Ultraman Taro", "昭和", "land_of_light",
                "ultra_badge", "奥特徽章", 0xFFE02424, 0xFFF2D26B,
                List.of(form("base", "泰罗常态", "Taro", "taro", "taro",
                        112f, 36f, 24f, 1.38f, 4.6f,
                        beam("storium", "斯特利姆光线", BeamPose.BEAM_T, 0xFFFFFFFF, 0xFFFF8838, 13.5f, 0.68f, 54f, 4),
                        special("swallow_cosmo_kick", "燕式飞踢·奇迹斩", SpecialArchetype.METEOR_DIVE_SLASH, CombatStyle.BALANCED, "奥特炸弹·烈焰再生",
                                0xFFFFF4C2, 0xFFFF5E24, 35.0f, 1.28f, 32),
                        0xFFE02424, 0xFFFFF08A, 0xFF38D4FF, false, ""))
        ));

        register(new UltraHeroSpec(
                "mebius", "梦比优斯奥特曼", "Ultraman Mebius", "平成/M78", "land_of_light",
                "mebius_brace", "梦比优斯气息", 0xFFE83333, 0xFFFFD86B,
                List.of(
                        form("base", "梦比优斯常态", "Mebius", "mebius", "mebius",
                                105f, 34f, 22f, 1.42f, 4.5f,
                                beam("mebium_shoot", "梦比姆射线", BeamPose.CROSS_PLUS, 0xFFFFFFFF, 0xFFFFC14D, 12.2f, 0.60f, 52f, 4),
                                special("mebium_blade", "梦比姆光剑斩波", SpecialArchetype.CRESCENT_WAVE_SLASH, CombatStyle.AGILE_BLADE, "梦比姆防御阵",
                                        0xFFFFFAE0, 0xFFFFB830, 30.0f, 1.38f, 26),
                                0xFFE83333, 0xFFFFF499, 0xFF42E3FF, false, ""),
                        form("brave", "炽热勇气形态", "Burning Brave", "mebius_brave", "mebius_brave",
                                142f, 45f, 26f, 1.46f, 4.6f,
                                beam("mebium_burst", "梦比姆爆裂", BeamPose.CROSS_PLUS, 0xFFFFF5D1, 0xFFFF4D2E, 15.2f, 0.74f, 56f, 5),
                                special("burning_dynamite_ball", "梦比姆烈焰爆球", SpecialArchetype.HEAVY_FIREBALL, CombatStyle.POWERHOUSE, "炽热羁绊炎盾",
                                        0xFFFFF2B8, 0xFFFF3818, 42.0f, 1.48f, 34),
                                0xFFFF4D2E, 0xFFFFF075, 0xFF42E3FF, true, "变身梦比优斯击败 3 只怪兽攒满羁绊之炎觉醒")
                )
        ));

        register(new UltraHeroSpec(
                "zero", "赛罗奥特曼", "Ultraman Zero", "新世代/M78", "land_of_light",
                "ultra_zero_eye", "赛罗眼镜", 0xFF2B6CE6, 0xFFE63232,
                List.of(
                        form("base", "赛罗常态", "Zero", "zero", "zero",
                                110f, 38f, 23f, 1.48f, 4.5f,
                                beam("wide_zero", "赛罗集束射线", BeamPose.CROSS_L, 0xFFFFFFFF, 0xFF4CA6FF, 13.8f, 0.66f, 58f, 4),
                                special("twin_zero_sluggers", "赛罗双头镖螺旋斩", SpecialArchetype.TWIN_SLUGGERS, CombatStyle.AGILE_BLADE, "奥特赛罗防御壁",
                                        0xFFFFFFFF, 0xFF38F2A6, 34.0f, 1.18f, 28),
                                0xFF2B6CE6, 0xFFFFF275, 0xFF45D9FF, false, ""),
                        form("ultimate", "究极赛罗", "Ultimate Zero", "zero_ultimate", "zero_ultimate",
                                210f, 58f, 30f, 1.64f, 4.7f,
                                beam("ultimate_aegis", "究极神盾光箭", BeamPose.DUAL_HAND, 0xFFFFFFFF, 0xFF9DF2FF, 18.5f, 0.82f, 70f, 5),
                                special("final_ultimate_zero", "帕拉吉究极次元斩", SpecialArchetype.CRESCENT_WAVE_SLASH, CombatStyle.AGILE_BLADE, "帕拉吉次元镜盾",
                                        0xFFFFFFFF, 0xFF7BE8FF, 48.0f, 1.90f, 36),
                                0xFFB8D8FF, 0xFFFFF8A3, 0xFF7BF2FF, true, "击败杰顿或贝利亚并持有光之结晶唤醒帕拉吉之盾")
                )
        ));

        // ==================== U40 贤者之星谱系 (2位) ====================
        register(new UltraHeroSpec(
                "joneus", "乔尼亚斯奥特曼", "Ultraman Joneus", "昭和/U40", "planet_u40",
                "beam_flasher", "星之闪光", 0xFFD92638, 0xFFF2F5FA,
                List.of(form("base", "U40战士态", "Joneus", "joneus", "joneus",
                        115f, 36f, 24f, 1.38f, 4.8f,
                        beam("planium", "普兰尼姆光线", BeamPose.CROSS_L, 0xFFFFFFFF, 0xFF66FFE0, 13.2f, 0.64f, 56f, 4),
                        special("astro_star_sparks", "U40追踪星芒连弹", SpecialArchetype.HOMING_STAR_VOLLEY, CombatStyle.BALANCED, "U40星体光盾",
                                0xFFF2FFE0, 0xFF2EE878, 31.0f, 0.88f, 28),
                        0xFFD92638, 0xFFFFF080, 0xFF8CFF52, false, ""))
        ));

        register(new UltraHeroSpec(
                "titus", "泰塔斯奥特曼", "Ultraman Titus", "令和/U40", "planet_u40",
                "titus_badge", "贤者之星徽章", 0xFF242B38, 0xFFD92B38,
                List.of(form("base", "力之贤者态", "Titus", "titus", "titus",
                        155f, 50f, 28f, 1.28f, 4.7f,
                        beam("planium_buster", "普兰尼姆爆裂炮", BeamPose.DUAL_HAND, 0xFFFFFFFF, 0xFFFFB240, 15.8f, 0.80f, 50f, 5),
                        special("astro_wrecking_ball", "阿斯特拉尔重力爆球", SpecialArchetype.HEAVY_FIREBALL, CombatStyle.POWERHOUSE, "力之贤者钢铁肌盾",
                                0xFFFFF0B8, 0xFFFF981A, 44.0f, 1.58f, 32),
                        0xFFD92B38, 0xFFFFEC75, 0xFF42E8FF, false, ""))
        ));

        // ==================== O-50 战士之巅谱系 (2位) ====================
        register(new UltraHeroSpec(
                "orb", "欧布奥特曼", "Ultraman Orb", "新世代/O-50", "planet_o50",
                "orb_ring", "欧布圆环", 0xFFE03131, 0xFF2B2E3B,
                List.of(
                        form("spacium_zeperion", "重光形态", "Spacium Zeperion", "orb_spacium", "orb_spacium",
                                110f, 35f, 23f, 1.40f, 4.5f,
                                beam("sperion_ray", "斯派利敖光线", BeamPose.CROSS_PLUS, 0xFFFFFFFF, 0xFF70D6FF, 13.5f, 0.65f, 56f, 4),
                                special("sperion_light_ring", "斯派利敖紫青光轮", SpecialArchetype.RAZOR_BOOMERANG, CombatStyle.BALANCED, "斯派利敖光盾",
                                        0xFFFFFFFF, 0xFFA86BFF, 31.0f, 1.18f, 28),
                                0xFF3888FF, 0xFFFFF285, 0xFF45DBFF, false, ""),
                        form("burnmite", "爆炎形态", "Burnmite", "orb_burnmite", "orb_burnmite",
                                145f, 46f, 27f, 1.35f, 4.6f,
                                beam("stobium_dynamite", "斯特比姆爆轰", BeamPose.BEAM_T, 0xFFFFE4A3, 0xFFFF3824, 15.6f, 0.78f, 48f, 5),
                                special("stobium_fireball", "斯特比姆熔岩火球", SpecialArchetype.HEAVY_FIREBALL, CombatStyle.POWERHOUSE, "斯特比姆爆炎再生阵",
                                        0xFFFFEEAA, 0xFFFF3314, 42.0f, 1.50f, 32),
                                0xFFFF4224, 0xFFFFEB70, 0xFF45DBFF, false, ""),
                        form("hurricane_slash", "疾风形态", "Hurricane Slash", "orb_hurricane", "orb_hurricane",
                                98f, 34f, 20f, 1.62f, 4.4f,
                                beam("big_bang_thrust", "三叉戟光斩", BeamPose.DUAL_HAND, 0xFFFFFFFF, 0xFF4AE8FF, 13.8f, 0.52f, 60f, 4),
                                special("trident_slash_dash", "欧布三叉戟瞬身穿斩", SpecialArchetype.METEOR_DIVE_SLASH, CombatStyle.AGILE_BLADE, "飓风残影障壁",
                                        0xFFFFFFFF, 0xFF32F2FF, 34.0f, 1.28f, 26),
                                0xFF2CE6FF, 0xFFFFF599, 0xFF45DBFF, false, ""),
                        form("origin", "欧布原生", "Orb Origin", "orb_origin", "orb_origin",
                                195f, 54f, 29f, 1.52f, 4.6f,
                                beam("orb_supreme_calibur", "欧布至高圣剑", BeamPose.CROSS_PLUS, 0xFFFFFFFF, 0xFFFF7A3B, 17.8f, 0.80f, 64f, 5),
                                special("orb_elemental_calibur", "欧布圣剑·四元素剑气", SpecialArchetype.CRESCENT_WAVE_SLASH, CombatStyle.BALANCED, "元素四圣守护轮",
                                        0xFFFFFFFF, 0xFFFF9824, 46.0f, 1.85f, 34),
                                0xFFD92B2B, 0xFFFFF499, 0xFF45DBFF, true, "前往 O-50 战士之巅祭坛唤醒欧布圣剑解锁")
                )
        ));

        register(new UltraHeroSpec(
                "z", "泽塔奥特曼", "Ultraman Z", "令和/O-50", "planet_o50",
                "z_riser", "泽塔升华器", 0xFF2980FF, 0xFFDDE8F8,
                List.of(
                        form("alpha_edge", "阿尔法装甲", "Alpha Edge", "z_alpha", "z_alpha",
                                106f, 36f, 22f, 1.52f, 4.5f,
                                beam("zestium_kousen", "泽斯蒂姆光线", BeamPose.CROSS_PLUS, 0xFFFFFFFF, 0xFF42F0FF, 13.6f, 0.64f, 56f, 4),
                                special("alpha_slugger_lance", "阿尔法连环头镖光努", SpecialArchetype.TWIN_SLUGGERS, CombatStyle.AGILE_BLADE, "师承赛罗回旋壁",
                                        0xFFFFFFFF, 0xFF38D8FF, 33.0f, 1.15f, 26),
                                0xFF2980FF, 0xFFFFF08A, 0xFF38EAFF, false, ""),
                        form("beta_smash", "贝塔冲击", "Beta Smash", "z_beta", "z_beta",
                                152f, 48f, 28f, 1.30f, 4.6f,
                                beam("zestium_upper", "泽斯蒂姆炽炎波", BeamPose.DUAL_HAND, 0xFFFFDF99, 0xFFFF4026, 15.8f, 0.76f, 50f, 5),
                                special("beta_crescent_meteor", "贝塔重装流星爆拳", SpecialArchetype.HEAVY_FIREBALL, CombatStyle.POWERHOUSE, "赤红摔角刚体盾",
                                        0xFFFFEEB0, 0xFFFF2A1E, 41.0f, 1.48f, 30),
                                0xFFE82E2E, 0xFFFFEC75, 0xFF38EAFF, false, ""),
                        form("gamma_future", "伽马未来", "Gamma Future", "z_gamma", "z_gamma",
                                112f, 36f, 23f, 1.44f, 4.5f,
                                beam("gamma_illusion", "伽马幻象光线", BeamPose.CROSS_L, 0xFFFFFFFF, 0xFFC47BFF, 14.6f, 0.68f, 60f, 4),
                                special("tdg_gamma_illusion", "TDG三杰伽马幻象齐射", SpecialArchetype.HOMING_STAR_VOLLEY, CombatStyle.BALANCED, "伽马魔术幻影阵",
                                        0xFFFFFFFF, 0xFFD472FF, 36.0f, 0.98f, 30),
                                0xFF9C4DFF, 0xFFFFF499, 0xFF38EAFF, false, ""),
                        form("delta_rise_claw", "德尔塔天爪", "Delta Rise Claw", "z_delta", "z_delta",
                                205f, 58f, 29f, 1.58f, 4.7f,
                                beam("deathcium_fang", "贝利亚黄昏斩波", BeamPose.DUAL_HAND, 0xFFFFE6FF, 0xFFBA4DFF, 18.8f, 0.82f, 66f, 5),
                                special("beliarok_deathcium_slash", "贝利亚黄昏·帝斯修姆裂空斩", SpecialArchetype.CRESCENT_WAVE_SLASH, CombatStyle.AGILE_BLADE, "德尔塔金紫次元壁",
                                        0xFFFFF2B0, 0xFFB833FF, 48.0f, 1.92f, 36),
                                0xFFFFD84D, 0xFFFFF9A8, 0xFF4DFFFF, true, "在怪兽墓场或 O-50 击败强敌集齐勋章核心唤醒")
                )
        ));

        // ==================== 地球超古代谱系 (2位) ====================
        register(new UltraHeroSpec(
                "tiga", "迪迦奥特曼", "Ultraman Tiga", "平成/超古代", "overworld",
                "sparklence", "神光棒", 0xFF6B3FA0, 0xFFE63946,
                List.of(
                        form("multi", "复合型", "Multi Type", "tiga", "tiga_multi",
                                110f, 35f, 23f, 1.40f, 4.5f,
                                beam("zeperion", "哉佩利敖光线", BeamPose.CROSS_L, 0xFFFFFFFF, 0xFF9CE8FF, 13.6f, 0.64f, 56f, 4),
                                special("tiga_slicer", "迪迦手刀切割光刃", SpecialArchetype.CRESCENT_WAVE_SLASH, CombatStyle.BALANCED, "奥特复合光盾",
                                        0xFFFFFFFF, 0xFF7BE0FF, 32.0f, 1.35f, 26),
                                0xFF6B3FA0, 0xFFFFF499, 0xFF42E3FF, false, ""),
                        form("power", "强力型", "Power Type", "tiga_power", "tiga_power",
                                150f, 48f, 27f, 1.28f, 4.6f,
                                beam("deracium", "迪拉休姆光流", BeamPose.DUAL_HAND, 0xFFFFE8A6, 0xFFFF4D26, 16.2f, 0.84f, 48f, 5),
                                special("deracium_fireball", "迪拉休姆高热爆裂球", SpecialArchetype.HEAVY_FIREBALL, CombatStyle.POWERHOUSE, "赤红刚力震地盾",
                                        0xFFFFF2B8, 0xFFFF481C, 44.0f, 1.58f, 32),
                                0xFFD92B2B, 0xFFFFEB70, 0xFF42E3FF, false, ""),
                        form("sky", "空中型", "Sky Type", "tiga", "tiga_sky",
                                96f, 34f, 20f, 1.64f, 4.4f,
                                beam("ranbalt", "兰帕尔特光弹", BeamPose.FOREHEAD, 0xFFFFFFFF, 0xFF6B8CFF, 12.8f, 0.52f, 64f, 3),
                                special("tiga_freezer", "极速冷冻光弹三连射", SpecialArchetype.FREEZE_BOLT_VOLLEY, CombatStyle.AGILE_BLADE, "极寒冰晶旋风壁",
                                        0xFFFFFFFF, 0xFF4CA8FF, 30.0f, 0.90f, 24),
                                0xFF4E6BFF, 0xFFFFF499, 0xFF42E3FF, false, ""),
                        form("glitter", "闪耀迪迦", "Glitter Tiga", "tiga", "tiga_glitter",
                                240f, 66f, 30f, 1.60f, 5.2f,
                                beam("glitter_zeperion", "闪耀哉佩利敖光线", BeamPose.CROSS_L, 0xFFFFFFFF, 0xFFFFDF4D, 22.0f, 0.96f, 72f, 5),
                                special("glitter_shield_burst", "闪耀环身盾·希望光爆", SpecialArchetype.NOVA_SHOCKWAVE, CombatStyle.POWERHOUSE, "闪耀黄金无敌环身盾",
                                        0xFFFFFFFF, 0xFFFFD83B, 54.0f, 2.30f, 36),
                                0xFFFFD84D, 0xFFFFFFFF, 0xFFFFF285, true, "生命值低于 25% 危机时刻或超古代祭坛唤醒希望之光")
                )
        ));

        register(new UltraHeroSpec(
                "gaia", "盖亚奥特曼", "Ultraman Gaia", "平成/大地", "overworld",
                "esplender", "蓝宝锥", 0xFFD92626, 0xFF2B2E38,
                List.of(
                        form("v2", "盖亚 V2", "Gaia V2", "gaia", "gaia_v2",
                                140f, 44f, 26f, 1.38f, 4.5f,
                                beam("quantum_stream", "量子流线", BeamPose.DUAL_HAND, 0xFFFFFFFF, 0xFFFF7A38, 14.5f, 0.68f, 54f, 4),
                                special("photon_edge", "额头光子冰刀斩", SpecialArchetype.CRESCENT_WAVE_SLASH, CombatStyle.POWERHOUSE, "大地之光震波盾",
                                        0xFFFFF5CC, 0xFFFF4224, 35.0f, 1.45f, 28),
                                0xFFD92626, 0xFFFFEE85, 0xFF42E3FF, false, ""),
                        form("supreme", "至高型", "Supreme Version", "gaia_supreme", "gaia_supreme",
                                205f, 56f, 30f, 1.38f, 4.8f,
                                beam("photon_stream", "光子流线", BeamPose.DUAL_HAND, 0xFFFFFFFF, 0xFFFFC13B, 18.2f, 0.86f, 60f, 5),
                                special("shining_blade_dual", "闪光冰刀·天地红蓝双极破", SpecialArchetype.CRESCENT_WAVE_SLASH, CombatStyle.POWERHOUSE, "至高大地海洋双极盾",
                                        0xFF8CE8FF, 0xFFFF3B24, 47.0f, 1.95f, 35),
                                0xFF2848B8, 0xFFFFF285, 0xFF42E3FF, true, "击败地球精英怪获取阿古茹海之光融合觉醒")
                )
        ));

        // ==================== 平成 TDG 与宇宙秩序谱系 (4位 / 14形态) ====================
        register(new UltraHeroSpec(
                "dyna", "戴拿奥特曼", "Ultraman Dyna", "平成/新领域", "overworld",
                "reflasher", "戴拿闪光器", 0xFFD63032, 0xFF2F6CD8,
                List.of(
                        form("flash", "闪亮型", "Flash Type", "dyna_flash", "dyna_flash",
                                110f, 36f, 23f, 1.42f, 4.5f,
                                beam("solgent_beam", "索尔捷特光线", BeamPose.CROSS_PLUS, 0xFFFFFFFF, 0xFF57B8FF, 13.8f, 0.65f, 58f, 4),
                                special("flash_kick", "闪亮型·流星飞踢", SpecialArchetype.METEOR_DIVE_SLASH, CombatStyle.BALANCED, "闪亮奥特护盾",
                                        0xFFFFFFFF, 0xFF7DD4FF, 33.0f, 1.18f, 28),
                                0xFFD63032, 0xFFFFF28A, 0xFF42D8FF, false, ""),
                        form("strong", "强壮型", "Strong Type", "dyna_strong", "dyna_strong",
                                154f, 49f, 28f, 1.30f, 4.6f,
                                beam("garnate_bomber", "加尔奈特轰炸·射击型", BeamPose.DUAL_HAND, 0xFFFFE8B0, 0xFFFF4B24, 16.4f, 0.82f, 50f, 5),
                                special("strong_burst_lariat", "强壮型·爆发套索突进", SpecialArchetype.METEOR_DIVE_SLASH, CombatStyle.POWERHOUSE, "强壮刚力反击盾",
                                        0xFFFFF2C0, 0xFFFF5428, 44.0f, 1.62f, 32),
                                0xFFB92325, 0xFFFFE975, 0xFF42D8FF, false, ""),
                        form("miracle", "奇迹型", "Miracle Type", "dyna_miracle", "dyna_miracle",
                                98f, 35f, 20f, 1.66f, 4.4f,
                                beam("revolium_wave", "立波留姆光波", BeamPose.DUAL_HAND, 0xFFE9FAFF, 0xFF3E7DFF, 13.3f, 0.54f, 66f, 3),
                                special("miracle_teleport_volley", "奇迹型·超能星弹", SpecialArchetype.HOMING_STAR_VOLLEY, CombatStyle.AGILE_BLADE, "立波留姆反射壁",
                                        0xFFE9FBFF, 0xFF4E72FF, 31.0f, 0.90f, 24),
                                0xFF3C62D8, 0xFFFFF07A, 0xFF42D8FF, false, "")
                )
        ));

        register(new UltraHeroSpec(
                "agul", "阿古茹奥特曼", "Ultraman Agul", "平成/海洋", "overworld",
                "agulater", "阿古茹变身器", 0xFF1B4FB8, 0xFF40C8FF,
                List.of(
                        form("v1", "阿古茹 V1", "Agul V1", "agul_v1", "agul_v1",
                                112f, 36f, 23f, 1.44f, 4.5f,
                                beam("photon_crusher", "光子粉碎者", BeamPose.FOREHEAD, 0xFFFFFFFF, 0xFF45CFFF, 13.4f, 0.56f, 60f, 4),
                                special("agul_blade", "阿古茹之刃·苍海斩", SpecialArchetype.CRESCENT_WAVE_SLASH, CombatStyle.AGILE_BLADE, "阿古茹潮汐屏障",
                                        0xFFE8FBFF, 0xFF2F8FFF, 32.0f, 1.18f, 26),
                                0xFF1F57C6, 0xFFFFF078, 0xFF42D8FF, false, ""),
                        form("v2", "阿古茹 V2", "Agul V2", "agul_v2", "agul_v2",
                                148f, 47f, 27f, 1.52f, 4.6f,
                                beam("agul_stream", "阿古茹流线", BeamPose.CROSS_L, 0xFFFFFFFF, 0xFF4CD8FF, 15.5f, 0.68f, 60f, 4),
                                special("agul_saber", "阿古茹光剑·潮汐断海", SpecialArchetype.CRESCENT_WAVE_SLASH, CombatStyle.AGILE_BLADE, "阿古茹圣剑反射潮",
                                        0xFFF0FDFF, 0xFF35B8FF, 39.0f, 1.42f, 30),
                                0xFF1664D2, 0xFFFFF47A, 0xFF4CE2FF, true, "使用阿古茹击败哥尔赞、基里艾洛德人、杰顿或哥莫拉后唤醒海之光 V2"),
                        form("supreme", "阿古茹至高型", "Agul Supreme Version", "agul_supreme", "agul_supreme",
                                202f, 56f, 29f, 1.44f, 4.7f,
                                beam("photon_stream", "阿古茹·光子流线", BeamPose.DUAL_HAND, 0xFFFFFFFF, 0xFF42B8FF, 18.2f, 0.86f, 62f, 5),
                                special("agul_supreme_saber", "至高圣剑·双极海啸", SpecialArchetype.NOVA_SHOCKWAVE, CombatStyle.AGILE_BLADE, "至高海洋圣剑领域",
                                        0xFFE8FCFF, 0xFF2F86FF, 48.0f, 1.92f, 36),
                                0xFF1747A8, 0xFFFFF27A, 0xFF4CE2FF, true, "在阿古茹 V2 状态下击败 EX 雷德王、芝庞顿、玛伽大蛇或贝利亚后与大地之光共鸣")
                )
        ));

        register(new UltraHeroSpec(
                "cosmos", "高斯奥特曼", "Ultraman Cosmos", "平成/宇宙秩序", "overworld",
                "cosmo_pluck", "高斯变身器", 0xFF2C7ADF, 0xFFF2C85B,
                List.of(
                        form("luna", "月神模式", "Luna Mode", "cosmos_luna", "cosmos_luna",
                                108f, 34f, 22f, 1.45f, 4.5f,
                                beam("full_moon_rect", "满月引导", BeamPose.DUAL_HAND, 0xFFF9FCFF, 0xFF68B8FF, 11.6f, 0.56f, 60f, 3),
                                special("luna_soothe_bolts", "月神·柔光安抚连弹", SpecialArchetype.FREEZE_BOLT_VOLLEY, CombatStyle.MYSTIC_TRICKSTER, "满月净化屏障",
                                        0xFFF5FAFF, 0xFF73C6FF, 28.0f, 0.88f, 24),
                                0xFF3478DD, 0xFFFFF07B, 0xFF4EDFFF, false, ""),
                        form("corona", "日冕模式", "Corona Mode", "cosmos_corona", "cosmos_corona",
                                150f, 48f, 27f, 1.33f, 4.6f,
                                beam("naybuster_beam", "内巴斯特光线", BeamPose.CROSS_PLUS, 0xFFFFFFFF, 0xFFFF8438, 16.0f, 0.78f, 50f, 5),
                                special("blazing_wave", "炽热波动·日冕爆炎", SpecialArchetype.HEAVY_FIREBALL, CombatStyle.POWERHOUSE, "日冕炽焰反震盾",
                                        0xFFFFF1B8, 0xFFFF4D20, 43.0f, 1.56f, 32),
                                0xFFD8322E, 0xFFFFEE78, 0xFF4EDFFF, false, ""),
                        form("eclipse", "日蚀模式", "Eclipse Mode", "cosmos_eclipse", "cosmos_eclipse",
                                176f, 52f, 28f, 1.50f, 4.6f,
                                beam("cosmium_beam", "科斯缪姆光线", BeamPose.CROSS_PLUS, 0xFFFFFBE0, 0xFFFFBC45, 17.3f, 0.78f, 62f, 5),
                                special("eclipse_blade", "日蚀之刃·黄金净域", SpecialArchetype.CRESCENT_WAVE_SLASH, CombatStyle.MYSTIC_TRICKSTER, "黄金之光反射盾",
                                        0xFFFFFAE0, 0xFFFFB62E, 42.0f, 1.46f, 32),
                                0xFFF0B83A, 0xFFFFF59A, 0xFFFFDF4E, true, "使用高斯击败基里艾洛德人或芝庞顿后，在日蚀之下觉醒温柔与刚强合一之力"),
                        form("space_corona", "空间日冕", "Space Corona Mode", "cosmos_space_corona", "cosmos_space_corona",
                                142f, 48f, 25f, 1.66f, 4.5f,
                                beam("over_loop_beam", "超环光线", BeamPose.DUAL_HAND, 0xFFE9FBFF, 0xFF6A8BFF, 16.8f, 0.68f, 64f, 4),
                                special("space_corona_struck", "空间日冕·超能震击弹", SpecialArchetype.HOMING_STAR_VOLLEY, CombatStyle.MYSTIC_TRICKSTER, "宇宙日冕偏转力场",
                                        0xFFF2FBFF, 0xFF617CFF, 38.0f, 1.06f, 30),
                                0xFF5B58D8, 0xFFFFF184, 0xFF4EDFFF, true, "使用高斯击败玛伽大蛇或贝利亚，唤醒适应深空高速战斗的空间日冕"),
                        form("future", "未来模式", "Future Mode", "cosmos_future", "cosmos_future",
                                222f, 60f, 30f, 1.58f, 4.8f,
                                beam("cosmo_strike", "宇宙突击光线", BeamPose.CROSS_PLUS, 0xFFFFFCE8, 0xFFFFC94A, 20.2f, 0.90f, 68f, 5),
                                special("future_eclipse_spark", "未来·希望星爆", SpecialArchetype.NOVA_SHOCKWAVE, CombatStyle.MYSTIC_TRICKSTER, "未来希望光域",
                                        0xFFFFFAE0, 0xFFFFD14E, 52.0f, 2.16f, 38),
                                0xFFF3C345, 0xFFFFFFFF, 0xFFFFE45A, true, "兼具月神、日冕、日蚀与空间日冕之光，或击败贝利亚后觉醒未来希望"),
                        form("legend", "雷杰多奥特曼", "Ultraman Legend", "cosmos_legend", "cosmos_legend",
                                250f, 68f, 30f, 1.64f, 4.9f,
                                beam("spark_legend", "火花传说", BeamPose.CROSS_PLUS, 0xFFFFFFFF, 0xFF7FD8FF, 23.0f, 0.98f, 74f, 6),
                                special("legend_aurora", "极光之力·宇宙净化", SpecialArchetype.NOVA_SHOCKWAVE, CombatStyle.MYSTIC_TRICKSTER, "雷杰多宇宙极光圣域",
                                        0xFFFFFFFF, 0xFFFFD45A, 58.0f, 2.35f, 42),
                                0xFF5A8AF0, 0xFFFFFFFF, 0xFFFFE66A, true, "解锁高斯任一进阶形态并与杰斯提斯的羁绊共鸣；联机时附近有杰斯提斯可直接共鸣")
                )
        ));

        register(new UltraHeroSpec(
                "justice", "杰斯提斯奥特曼", "Ultraman Justice", "平成/宇宙秩序", "overworld",
                "just_lancer", "杰斯提斯枪手", 0xFFE8EDF5, 0xFFFF8A32,
                List.of(
                        form("standard", "标准模式", "Standard Mode", "justice_standard", "justice_standard",
                                114f, 37f, 24f, 1.42f, 4.5f,
                                beam("dagrium_beam", "达格流姆光线", BeamPose.CROSS_PLUS, 0xFFFFFFFF, 0xFFFF9A45, 13.8f, 0.64f, 58f, 4),
                                special("justice_punch", "正义冲拳·光速突进", SpecialArchetype.METEOR_DIVE_SLASH, CombatStyle.BALANCED, "正义屏障",
                                        0xFFFFFFFF, 0xFFFF9A42, 34.0f, 1.22f, 28),
                                0xFFF0F3FA, 0xFFFFF07A, 0xFF4EDFFF, false, ""),
                        form("crusher", "粉碎模式", "Crusher Mode", "justice_crusher", "justice_crusher",
                                166f, 52f, 29f, 1.34f, 4.7f,
                                beam("dagrium_crusher", "达格流姆光线·粉碎", BeamPose.CROSS_PLUS, 0xFFFFFCE0, 0xFFFF7A2A, 16.8f, 0.82f, 56f, 5),
                                special("justice_crusher_fist", "正义之拳·粉碎爆裂", SpecialArchetype.HEAVY_FIREBALL, CombatStyle.POWERHOUSE, "粉碎刚力反击盾",
                                        0xFFFFF1B8, 0xFFFF6A20, 46.0f, 1.72f, 34),
                                0xFF242A38, 0xFFFFE56C, 0xFF4EDFFF, false, "")
                )
        ));

        // ==================== 光之羁绊与 M78 骑士谱系 (3位 / 8形态) ====================
        register(new UltraHeroSpec(
                "nexus", "奈克瑟斯奥特曼", "Ultraman Nexus", "平成/光之羁绊", "overworld",
                "evoltruster", "进化信赖者", 0xFFB82E32, 0xFF5AC8FF,
                List.of(
                        form("anphans", "幼年形态", "Anphans", "nexus_anphans", "nexus_anphans",
                                108f, 35f, 22f, 1.42f, 4.5f,
                                beam("cross_ray_schtrom", "十字风暴光线", BeamPose.CROSS_L, 0xFFFFFFFF, 0xFF58C8FF, 12.8f, 0.60f, 58f, 4),
                                special("particle_feather", "粒子之羽·光刃斩", SpecialArchetype.CRESCENT_WAVE_SLASH, CombatStyle.AGILE_BLADE, "幼年·光之壁垒",
                                        0xFFFFFFFF, 0xFF54C6FF, 31.0f, 1.25f, 26),
                                0xFFC83232, 0xFFFFF3C2, 0xFF42D8FF, false, ""),
                        form("junis", "青年形态", "Junis", "nexus_junis", "nexus_junis",
                                148f, 46f, 27f, 1.48f, 4.6f,
                                beam("over_ray_schtrom", "终极光线·风暴", BeamPose.CROSS_L, 0xFFE9FAFF, 0xFF2F9CFF, 15.0f, 0.70f, 60f, 4),
                                special("layer_storm_blade", "层叠风暴光刃", SpecialArchetype.CRESCENT_WAVE_SLASH, CombatStyle.AGILE_BLADE, "青年·层叠光盾",
                                        0xFFF7FDFF, 0xFF3FA9FF, 39.0f, 1.42f, 30),
                                0xFFB92B32, 0xFFFFE98A, 0xFF42D8FF, true, "以奈克瑟斯累计击败 3 只怪兽后觉醒青年形态"),
                        form("junis_blue", "蓝色青年形态", "Junis Blue", "nexus_junis_blue", "nexus_junis_blue",
                                168f, 51f, 27f, 1.62f, 4.6f,
                                beam("over_arrow_schtrom", "终极光线·光矢", BeamPose.CROSS_PLUS, 0xFFF7FCFF, 0xFF3A78FF, 17.2f, 0.72f, 64f, 5),
                                special("arrow_light_wing", "光翼·光矢领域", SpecialArchetype.LIGHT_WING_FIELD, CombatStyle.AGILE_BLADE, "蓝色青年·光翼净化领域",
                                        0xFFFFFFFF, 0xFF3F8CFF, 40.0f, 1.45f, 32),
                                0xFF2F78E8, 0xFFFFF7C8, 0xFF42D8FF, true, "以奈克瑟斯累计击败 6 只怪兽并击败至少 1 只精英怪兽后觉醒蓝色青年形态"),
                        form("noa", "诺亚奥特曼", "Ultraman Noa", "nexus_noa", "nexus_noa",
                                245f, 66f, 30f, 1.66f, 4.9f,
                                beam("lightning_noa", "闪电·诺亚", BeamPose.CROSS_L, 0xFFFFFFFF, 0xFF62B8FF, 22.0f, 0.92f, 72f, 6),
                                special("noa_aegis_field", "诺亚神盾·闪电领域", SpecialArchetype.LIGHT_WING_FIELD, CombatStyle.AGILE_BLADE, "诺亚神盾·跨层光翼圣域",
                                        0xFFFFFFFF, 0xFF6BC8FF, 54.0f, 2.25f, 40),
                                0xFFE8EEF8, 0xFFFFFFFF, 0xFFFFEE9A, true, "同时解锁青年与蓝色青年，并以奈克瑟斯累计击败 9 只怪兽及 2 只精英怪兽后觉醒诺亚")
                )
        ));

        register(new UltraHeroSpec(
                "max", "麦克斯奥特曼", "Ultraman Max", "平成/M78", "land_of_light",
                "max_spark", "麦克斯火花", 0xFFD82E2E, 0xFF3584FF,
                List.of(
                        form("base", "麦克斯常态", "Max", "max_base", "max_base",
                                112f, 38f, 23f, 1.58f, 4.5f,
                                beam("maxium_cannon", "马库修姆加农", BeamPose.CROSS_L, 0xFFFFFFFF, 0xFF4CA6FF, 14.4f, 0.66f, 60f, 4),
                                special("maxium_sluggers", "麦克斯头镖·双刃回旋", SpecialArchetype.TWIN_SLUGGERS, CombatStyle.BALANCED, "马库修姆反射壁",
                                        0xFFFFFFFF, 0xFFFFC43A, 34.0f, 1.18f, 28),
                                0xFFD82E2E, 0xFFFFF0A0, 0xFF42D8FF, false, ""),
                        form("galaxy", "麦克斯银河武装", "Max Galaxy Armament", "max_galaxy", "max_galaxy",
                                158f, 49f, 27f, 1.52f, 5.8f,
                                beam("max_galaxy_cannon", "麦克斯银河加农", BeamPose.CROSS_PLUS, 0xFFFFFFFF, 0xFF56D8FF, 17.8f, 0.82f, 68f, 5),
                                special("galaxy_shield_lance", "麦克斯银河·光枪盾击", SpecialArchetype.GALAXY_SHIELD_LANCE, CombatStyle.BALANCED, "麦克斯银河镜盾",
                                        0xFFFFFFFF, 0xFF56D8FF, 46.0f, 1.72f, 34),
                                0xFFD82E2E, 0xFFFFF08A, 0xFF42D8FF, true, "以麦克斯累计击败 3 只怪兽或击败任意精英怪兽后唤醒麦克斯银河武装")
                )
        ));

        register(new UltraHeroSpec(
                "hikari", "希卡利奥特曼", "Ultraman Hikari", "平成/M78", "land_of_light",
                "knight_brace", "骑士手镯", 0xFF315FD2, 0xFFF2F6FF,
                List.of(
                        form("hunter_knight", "猎手骑士剑", "Hunter Knight Tsurugi", "hunter_knight", "hunter_knight",
                                150f, 47f, 27f, 1.40f, 4.6f,
                                beam("knight_beam", "骑士射线·猎手", BeamPose.CROSS_PLUS, 0xFFF0F4FF, 0xFF5578E8, 15.4f, 0.70f, 56f, 4),
                                special("hunter_knight_blade_storm", "猎手骑士剑·暗影连斩", SpecialArchetype.KNIGHT_SWORD_STORM, CombatStyle.AGILE_BLADE, "猎手暗盾·反击剑域",
                                        0xFFE8ECFF, 0xFF6B7CFF, 38.0f, 1.35f, 30),
                                0xFF222938, 0xFFE6EDFF, 0xFF42D8FF, false, ""),
                        form("hikari", "希卡利光之骑士", "Ultraman Hikari", "hikari", "hikari",
                                205f, 58f, 29f, 1.52f, 4.7f,
                                beam("knight_shoot", "骑士射线", BeamPose.CROSS_PLUS, 0xFFFFFFFF, 0xFF7AC8FF, 18.4f, 0.84f, 66f, 5),
                                special("knight_light_sword", "骑士光剑·星辉连斩", SpecialArchetype.KNIGHT_SWORD_STORM, CombatStyle.AGILE_BLADE, "骑士光剑·星辉领域",
                                        0xFFFFFFFF, 0xFF8BD8FF, 48.0f, 1.68f, 36),
                                0xFF2E6AE0, 0xFFFFF4A0, 0xFF42D8FF, true, "以猎手骑士剑累计击败 3 只怪兽或击败任意精英怪兽后重拾光之骑士之名")
                )
        ));

        // ==================== 怪兽墓场黑暗谱系 (1位) ====================
        register(new UltraHeroSpec(
                "belial", "贝利亚奥特曼", "Ultraman Belial", "黑暗/墓场", "monster_graveyard",
                "giga_battlenizer", "终极战斗仪", 0xFF1F1B24, 0xFFD91E2A,
                List.of(form("base", "黑红霸主态", "Dark Belial", "belial", "belial",
                        210f, 58f, 29f, 1.48f, 4.8f,
                        beam("deathcium", "帝斯修姆光线", BeamPose.CROSS_L, 0xFFFFC2C2, 0xFFB8142B, 18.5f, 0.84f, 62f, 5),
                        special("giga_hundred_souls", "千兆百体怪兽怨灵暗雷弹", SpecialArchetype.DARK_SOUL_VOLLEY, CombatStyle.DARK_HALBERD, "雷布朗多暗雷汲血盾",
                                0xFFFF5C7A, 0xFF8C14FF, 42.0f, 1.20f, 32),
                        0xFFD91E2A, 0xFFFF3848, 0xFFBA2EFF, false, ""))
        ));
    }

    private static void register(UltraHeroSpec spec) {
        HEROES.put(spec.id(), spec);
        TRANSFORMER_TO_HERO.put(spec.transformerId(), spec.id());
    }

    private static UltraFormSpec form(
            String id, String zhName, String enName, String modelName, String textureBase,
            float hp, float atk, float armor, float speed, float scale,
            BeamSpec beam, SpecialSkillSpec special,
            int primaryColor, int eyeColor, int timerColor, boolean advanced, String unlockHint
    ) {
        return new UltraFormSpec(
                id, zhName, enName, modelName, textureBase, textureBase + "_glowmask",
                hp, atk, armor, speed, scale, beam, special, primaryColor, eyeColor, timerColor, advanced, unlockHint
        );
    }

    private static BeamSpec beam(
            String id, String zhName, BeamPose pose, int coreColor, int outerColor,
            float damage, float radius, float range, int cost
    ) {
        return new BeamSpec(id, zhName, pose, coreColor, outerColor, damage, radius, range, cost);
    }

    private static SpecialSkillSpec special(
            String id, String zhName, SpecialArchetype archetype, CombatStyle combatStyle, String barrierZhName,
            int coreColor, int outerColor, float damage, float radius, int cost
    ) {
        return new SpecialSkillSpec(id, zhName, archetype, combatStyle, barrierZhName, coreColor, outerColor, damage, radius, cost);
    }

    public static Collection<UltraHeroSpec> all() {
        return Collections.unmodifiableCollection(HEROES.values());
    }

    public static UltraHeroSpec get(String id) {
        return HEROES.get(id);
    }

    public static UltraHeroSpec byTransformer(String transformerId) {
        String heroId = TRANSFORMER_TO_HERO.get(transformerId);
        return heroId == null ? null : HEROES.get(heroId);
    }

    public static boolean contains(String id) {
        return HEROES.containsKey(id);
    }
}
