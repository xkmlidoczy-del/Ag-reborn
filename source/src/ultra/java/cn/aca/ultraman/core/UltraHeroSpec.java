package cn.aca.ultraman.core;

import net.minecraft.resources.ResourceLocation;
import java.util.List;

public record UltraHeroSpec(
        String id,
        String zhName,
        String enName,
        String era,
        String originPlanet,
        String transformerId,
        String transformerZhName,
        int primaryColor,
        int accentColor,
        List<UltraFormSpec> forms
) {
    public UltraFormSpec defaultForm() {
        return forms.get(0);
    }

    public UltraFormSpec getForm(String formId) {
        if (formId == null || formId.isEmpty()) return defaultForm();
        for (UltraFormSpec form : forms) {
            if (form.id().equals(formId)) return form;
        }
        return defaultForm();
    }

    public enum BeamPose {
        CROSS_L,
        CROSS_PLUS,
        BEAM_T,
        FOREHEAD,
        DUAL_HAND
    }

    public enum SpecialArchetype {
        RAZOR_BOOMERANG,     // 八分光轮 / 斯派利敖光轮（高速锯齿自转切割 + 折返）
        SLUGGER_CRESCENT,    // 赛文意念冰斧头镖（银白新月旋转穿刺回旋）
        TWIN_SLUGGERS,       // 赛罗双头镖 / 泽塔头镖光努（双/三发交叉螺旋回旋飞刃）
        HOMING_STAR_VOLLEY,  // 乔尼亚斯星芒连弹 / TDG伽马三杰幻象齐射（多发智能追踪星弹）
        HEAVY_FIREBALL,      // 迪拉休姆爆球 / 斯特比姆火球 / 泰塔斯重力爆球 / 炽热梦比姆炎弹（大口径高爆冲击）
        CRESCENT_WAVE_SLASH, // 迪迦切割光刃 / 盖亚光子冰刀&双极破 / 帕拉吉光剑 / 欧布四元素圣剑 / 贝利亚黄昏裂空斩
        FREEZE_BOLT_VOLLEY,  // 迪迦空中型高速冷冻连弹（三连发极寒冻结迟缓）
        DARK_SOUL_VOLLEY,    // 贝利亚千兆格斗仪·百体怪兽怨灵暗雷连射（三发追踪暗红雷球）
        METEOR_DIVE_SLASH,   // 泰罗燕式飞踢奇迹斩 / 欧布疾风三叉戟瞬斩（高速流光突进穿刺 + 剑气波）
        NOVA_SHOCKWAVE,      // 闪耀迪迦黄金环身盾冲击波（周身大范围爆发金光震退）
        LIGHT_WING_FIELD,    // 奈克瑟斯青年蓝色/诺亚：双光翼投射 + 反射净化领域
        GALAXY_SHIELD_LANCE, // 麦克斯银河武装：麦克斯银河光枪突刺 + 折射护盾
        KNIGHT_SWORD_STORM   // 猎手骑士剑/希卡利：骑士光剑连斩 + 破空剑气
    }

    public enum CombatStyle {
        BALANCED,     // 宇宙警备队正统摔角手刀流
        POWERHOUSE,   // 大地刚力崩山霸体流（360° 环形震荡抛飞 + 出招 50% 霸体减伤）
        AGILE_BLADE,  // 光之剑豪极速连斩流（顺视线瞬步切入 + 双段残影光刃）
        DARK_HALBERD, // 雷布朗多狂暴魔爪/千兆格斗仪暗雷流（撕裂爪击 + 扼喉汲血）
        MYSTIC_TRICKSTER // 高斯/雷杰多系刚柔调律、净化控场与星辉法术流
    }

    public record BeamSpec(
            String id,
            String zhName,
            BeamPose pose,
            int coreColor,
            int outerColor,
            float damagePerTick,
            float radius,
            float range,
            int energyCostPerTick
    ) {}

    public record SpecialSkillSpec(
            String id,
            String zhName,
            SpecialArchetype archetype,
            CombatStyle combatStyle,
            String barrierZhName,
            int coreColor,
            int outerColor,
            float damage,
            float radius,
            int energyCost
    ) {}

    public record UltraFormSpec(
            String id,
            String zhName,
            String enName,
            String modelName,
            String textureName,
            String glowmaskName,
            float maxHealthBonus,
            float attackDamageBonus,
            float armorBonus,
            float speedMultiplier,
            float giantScale,
            BeamSpec beam,
            SpecialSkillSpec special,
            int primaryColor,
            int eyeColor,
            int timerColor,
            boolean advanced,
            String unlockHint
    ) {
        public ResourceLocation modelLoc() {
            return ResourceLocation.fromNamespaceAndPath("aca_ultraman", "geo/ultraman/" + modelName + ".geo.json");
        }

        public ResourceLocation textureLoc() {
            return ResourceLocation.fromNamespaceAndPath("aca_ultraman", "textures/entity/ultraman/" + textureName + ".png");
        }

        public ResourceLocation specularLoc() {
            return ResourceLocation.fromNamespaceAndPath("aca_ultraman", "textures/entity/ultraman/" + textureName + "_specular.png");
        }

        public ResourceLocation glowLoc() {
            return ResourceLocation.fromNamespaceAndPath("aca_ultraman", "textures/entity/ultraman/" + glowmaskName + ".png");
        }

        /** V19.0 四梯队盔甲韧性加成（+12 ~ +22，抵抗高伤怪兽破甲） */
        public float armorToughnessBonus() {
            if (maxHealthBonus >= 190f) return 22.0f;
            CombatStyle st = special != null ? special.combatStyle() : CombatStyle.BALANCED;
            if (st == CombatStyle.POWERHOUSE) return 18.0f;
            if (st == CombatStyle.AGILE_BLADE) return 12.0f;
            return 14.0f;
        }

        /** V19.0 流派化近战攻速加成（消除原版挥拳冷却迟滞） */
        public float attackSpeedBonus() {
            CombatStyle st = special != null ? special.combatStyle() : CombatStyle.BALANCED;
            if (maxHealthBonus >= 190f) {
                return st == CombatStyle.AGILE_BLADE ? 1.55f : 1.15f;
            }
            return switch (st) {
                case AGILE_BLADE -> 1.45f;
                case POWERHOUSE -> 0.42f;
                case DARK_HALBERD -> 1.05f;
                case MYSTIC_TRICKSTER -> 1.18f;
                default -> 0.82f;
            };
        }

        /** V19.0 巨人态抗击退系数（刚力型与究极/霸主态 1.00 绝对霸体免击退） */
        public float giantKnockbackResistance() {
            if (maxHealthBonus >= 190f) return 1.00f;
            CombatStyle st = special != null ? special.combatStyle() : CombatStyle.BALANCED;
            return switch (st) {
                case POWERHOUSE, DARK_HALBERD -> 1.00f;
                case AGILE_BLADE -> 0.88f;
                case MYSTIC_TRICKSTER -> 0.94f;
                default -> 0.92f;
            };
        }
    }
}
