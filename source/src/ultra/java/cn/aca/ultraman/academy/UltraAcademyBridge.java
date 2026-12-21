package cn.aca.ultraman.academy;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.fml.ModList;

/**
 * 与 Ag 重生（academy）可选联动的反射桥。独立运行（未加载 academy）时全部无操作并回退到原版 hurt；
 * 仅在 1.21.1 / NeoForge 21.1.252 的 ACA 本体环境中启用账本伤害、ability_power、esper 保护与护盾霸体接入。
 */
public final class UltraAcademyBridge {
    private static final boolean PRESENT = detect();
    private static final Method HURT = find("cn.academy.port.api.NativeCombatDamage", "hurt", LivingEntity.class, DamageSource.class, float.class);
    private static final Method HURT_SKILL = find("cn.academy.port.api.NativeCombatDamage", "hurtSkill", LivingEntity.class, DamageSource.class, float.class);
    private static final Method SKILL_POWER = find("cn.academy.port.highpower.CombatAttributes", "skillPower", LivingEntity.class);
    private static final Method INSTALL_POWER = find("cn.academy.port.highpower.CombatAttributes", "installSkillPower", LivingEntity.class, BigDecimal.class);
    private static final Method ADD_FORM_POWER = find("cn.academy.port.highpower.CombatAttributes", "addTransientSkillPower", LivingEntity.class, ResourceLocation.class, double.class);
    private static final Method REMOVE_FORM_POWER = find("cn.academy.port.highpower.CombatAttributes", "removeTransientSkillPower", LivingEntity.class, ResourceLocation.class);
    private static final Method REGISTER_PROTECTOR = find("cn.academy.port.highpower.EsperDamageGuard", "registerProtector", Predicate.class, ToDoubleFunction.class);
    private static final Method REGISTER_SHIELD = find("cn.academy.port.highpower.PlayerShieldArmor", "registerWristShield", Predicate.class);
    private static final Method CHANGED_VITALS = find("cn.academy.port.highpower.CapacityProfile", "equipmentChanged", ServerPlayer.class, float.class, float.class);

    private UltraAcademyBridge() {}

    private static boolean detect() {
        if (!ModList.get().isLoaded("academy")) return false;
        try {
            Class.forName("cn.academy.port.api.NativeCombatDamage", false, UltraAcademyBridge.class.getClassLoader());
            return true;
        } catch (Throwable unavailable) {
            return false;
        }
    }

    private static Method find(String owner, String name, Class<?>... params) {
        if (!PRESENT) return null;
        try { return Class.forName(owner).getMethod(name, params); }
        catch (Throwable unavailable) { return null; }
    }

    /** ACA 原生战斗 API 可用（已加载 academy 且具备 NativeCombatDamage）。 */
    public static boolean present() { return PRESENT && HURT != null; }

    /** 与 Omnitrix 的 absoluteDamage 一致：bypasses_invulnerability（/kill、虚空等绝对来源）不参与普通减伤。 */
    public static boolean absoluteDamage(DamageSource source) {
        return source != null && source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
    }

    /** 奥特曼技能/光线伤害优先走 ACA 原生账本入口（CapBreak.hurtSkill），不可用时回退原版 hurt。 */
    public static boolean hurtSkill(LivingEntity target, DamageSource source, float amount) {
        if (HURT_SKILL != null && target.level() instanceof net.minecraft.server.level.ServerLevel level && level.getServer().isSameThread()) {
            try { return (Boolean) HURT_SKILL.invoke(null, target, source, amount); }
            catch (Throwable ignored) { }
        }
        return hurt(target, source, amount);
    }

    /** 非技能原生伤害入口（怪兽近战等），走 ACA NativeCombatDamage.hurt。 */
    public static boolean hurt(LivingEntity target, DamageSource source, float amount) {
        if (HURT != null && target.level() instanceof net.minecraft.server.level.ServerLevel level && level.getServer().isSameThread()) {
            try { return (Boolean) HURT.invoke(null, target, source, amount); }
            catch (Throwable ignored) { }
        }
        target.invulnerableTime = 0;
        return target.hurt(source, amount);
    }

    /** 读取 aca_ultraman 实体的 academy:ability_power；无 ACA 时返回 fallback。 */
    public static double skillPower(LivingEntity entity, double fallback) {
        if (SKILL_POWER == null || entity == null) return fallback;
        try {
            Object result = SKILL_POWER.invoke(null, entity);
            if (result instanceof BigDecimal value) return value.doubleValue();
        } catch (Throwable ignored) { }
        return fallback;
    }

    /** 为超兽等非玩家实体写入 ability_power 基础值；无 ACA 时无操作。 */
    public static void installSkillPower(LivingEntity entity, double value) {
        if (INSTALL_POWER == null || entity == null) return;
        try { INSTALL_POWER.invoke(null, entity, BigDecimal.valueOf(value)); } catch (Throwable ignored) { }
    }

    /** 给变身玩家添加瞬态形态强度修饰符（不覆盖已入账能力者的成长基础值）。 */
    public static void setFormPower(LivingEntity entity, ResourceLocation id, double amount) {
        if (ADD_FORM_POWER == null || entity == null) return;
        try { ADD_FORM_POWER.invoke(null, entity, id, amount); } catch (Throwable ignored) { }
    }

    public static void clearFormPower(LivingEntity entity, ResourceLocation id) {
        if (REMOVE_FORM_POWER == null || entity == null) return;
        try { REMOVE_FORM_POWER.invoke(null, entity, id); } catch (Throwable ignored) { }
    }

    /** 把变身中的玩家注册为 ACA 保护型能力者（EsperDamageGuard：/kill 命令、非法伤害、强制死亡与环境伤害缩放策略）。 */
    public static void registerProtector(Predicate<ServerPlayer> protects, ToDoubleFunction<ServerPlayer> damageUnit) {
        if (REGISTER_PROTECTOR == null) return;
        try { REGISTER_PROTECTOR.invoke(null, protects, damageUnit); } catch (Throwable ignored) { }
    }

    /** 注册追加的 PlayerShieldArmor 提供者（屏障/红球期间获得 X 天神式霸体：无击退、免疫有害效果与非攻击伤害）。 */
    public static void registerShieldArmor(Predicate<ServerPlayer> holds) {
        if (REGISTER_SHIELD == null) return;
        try { REGISTER_SHIELD.invoke(null, holds); } catch (Throwable ignored) { }
    }

    /** 变身/退变身改变最大生命后通知 ACA 容量档案。 */
    public static void changedVitals(ServerPlayer player, float oldHealth, float oldMax) {
        if (CHANGED_VITALS == null || player == null) return;
        try { CHANGED_VITALS.invoke(null, player, oldHealth, oldMax); } catch (Throwable ignored) { }
    }
}
