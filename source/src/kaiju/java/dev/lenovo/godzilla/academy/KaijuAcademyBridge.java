package dev.lenovo.godzilla.academy;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;

/**
 * 与 Ag 重生（academy）可选联动的反射桥（对标 UltraAcademyBridge）。
 * 100% 复用 ACA 本体的：
 *   - ContinuousHighPowerGrowth.protectedCapacity(q) 对数等级曲线（与 TitanProfiles 完全同源）
 *   - EsperDamageGuard / EsperDamageRules / EsperProtectionConfig 统一防抹杀守卫
 *   - NativeCombatDamage.hurt / hurtSkill（CapBreak 破限伤）+ invulnerableTime=0 破无敌帧
 *   - CombatAttributes.ABILITY_POWER、ControlRelations.allied 与 AcademyConfig.ATTACK_PLAYERS
 * 独立运行（未加载 academy）时自动降级，保持原版基础属性。
 */
public final class KaijuAcademyBridge {
    private static final boolean PRESENT = detect();
    private static final Method HURT = find("cn.academy.port.api.NativeCombatDamage", "hurt",
            LivingEntity.class, DamageSource.class, float.class);
    private static final Method HURT_SKILL = find("cn.academy.port.api.NativeCombatDamage", "hurtSkill",
            LivingEntity.class, DamageSource.class, float.class);
    private static final Method SKILL_POWER = find("cn.academy.port.highpower.CombatAttributes", "skillPower",
            LivingEntity.class);
    private static final Method INSTALL_POWER = find("cn.academy.port.highpower.CombatAttributes", "installSkillPower",
            LivingEntity.class, BigDecimal.class);
    private static final Method PROTECTED_CAPACITY = find("cn.academy.port.highpower.core.ContinuousHighPowerGrowth",
            "protectedCapacity", BigDecimal.class);
    private static final Method REGISTER_LIVING_PROTECTOR = find("cn.academy.port.highpower.EsperDamageGuard",
            "registerLivingProtector", Predicate.class, ToDoubleFunction.class);
    private static final Method REGISTER_APEX_GUARD = find("cn.academy.port.highpower.PlayerShieldArmor",
            "registerApexGuard", Predicate.class);
    private static final Method BLOCK_KILL_COMMAND = find("cn.academy.port.highpower.EsperDamageGuard", "blockKillCommand");
    private static final Method BLOCK_FORCED_DEATH = find("cn.academy.port.highpower.EsperDamageGuard", "blockForcedDeath");
    private static final Method ALLIED = find("cn.academy.port.api.ControlRelations", "allied",
            ServerPlayer.class, Entity.class);
    private static volatile boolean attackPlayersResolved;
    private static Method attackPlayersGet;
    private static Object attackPlayersConfig;

    private KaijuAcademyBridge() {}

    private static boolean detect() {
        if (!ModList.get().isLoaded("academy")) {
            return false;
        }
        try {
            Class.forName("cn.academy.port.api.NativeCombatDamage", false, KaijuAcademyBridge.class.getClassLoader());
            return true;
        } catch (Throwable unavailable) {
            return false;
        }
    }

    private static Method find(String owner, String name, Class<?>... params) {
        if (!PRESENT) {
            return null;
        }
        try {
            return Class.forName(owner).getMethod(name, params);
        } catch (Throwable unavailable) {
            return null;
        }
    }

    /** ACA 原生战斗 API 可用（已加载 academy 且具备 NativeCombatDamage）。 */
    public static boolean present() {
        return PRESENT && HURT != null;
    }

    /**
     * 调用 ACA 本体 ContinuousHighPowerGrowth.protectedCapacity(q) 获取与 TitanProfiles 同源的 damageUnit：
     * q=3.0 -> 3,162 | q=3.65 -> ~20,535 | q=3.85 -> ~36,517 | q=4.0 -> 56,234 | q=5.0 -> 1,000,000
     * 独立运行（无 academy）时返回 20.0（保持原版基础倍率 1.0x）。
     */
    public static double damageUnitForLevel(double levelPosition) {
        if (PROTECTED_CAPACITY != null) {
            try {
                Object snap = PROTECTED_CAPACITY.invoke(null, BigDecimal.valueOf(levelPosition));
                Method maxHealth = snap.getClass().getMethod("maxHealth");
                BigDecimal mh = (BigDecimal) maxHealth.invoke(snap);
                return mh.divide(BigDecimal.valueOf(20), 2, RoundingMode.HALF_UP).doubleValue();
            } catch (Throwable ignored) {
            }
        }
        return 20.0D;
    }

    /** 与 TitanProfiles.encounterHealth() 完全同公式：baseHealth * (damageUnit / 20)。 */
    public static double encounterHealth(double baseHealth, double levelPosition) {
        if (!present()) {
            return baseHealth;
        }
        double unit = damageUnitForLevel(levelPosition);
        return Math.round(baseHealth * (unit / 20.0D));
    }

    /** 与 TitanProfiles.meleeAttack() 完全同公式：baseAttack * (damageUnit / 6)。 */
    public static double meleeAttack(double baseAttack, double levelPosition) {
        if (!present()) {
            return baseAttack;
        }
        double unit = damageUnitForLevel(levelPosition);
        return Math.round(baseAttack * (unit / 6.0D));
    }

    /** 注册非玩家泰坦进入 ACA 唯一权威的 EsperDamageGuard（复用 EsperDamageRules 与配置开关）。 */
    public static void registerLivingProtector(Predicate<LivingEntity> protects, ToDoubleFunction<LivingEntity> damageUnit) {
        if (REGISTER_LIVING_PROTECTOR == null) {
            return;
        }
        try {
            REGISTER_LIVING_PROTECTOR.invoke(null, protects, damageUnit);
        } catch (Throwable ignored) {
        }
    }

    /** 注册非玩家巨兽进入 ACA 唯一权威的 PlayerShieldArmor.registerApexGuard（仅免纯环境伤，保留直伤/击退/药水）。 */
    public static void registerApexGuard(Predicate<LivingEntity> guard) {
        if (REGISTER_APEX_GUARD == null || guard == null) {
            return;
        }
        try {
            REGISTER_APEX_GUARD.invoke(null, guard);
        } catch (Throwable ignored) {
        }
    }

    /** 查询 ACA EsperProtectionConfig.policy().blockKillCommand()。 */
    public static boolean blocksKillCommand() {
        if (BLOCK_KILL_COMMAND != null) {
            try {
                return Boolean.TRUE.equals(BLOCK_KILL_COMMAND.invoke(null));
            } catch (Throwable ignored) {
            }
        }
        return true;
    }

    /** 查询 ACA EsperProtectionConfig.policy().blockForcedDeath()。 */
    public static boolean blocksForcedDeath() {
        if (BLOCK_FORCED_DEATH != null) {
            try {
                return Boolean.TRUE.equals(BLOCK_FORCED_DEATH.invoke(null));
            } catch (Throwable ignored) {
            }
        }
        return true;
    }

    /** bypasses_invulnerability（/kill、虚空等绝对来源）。 */
    public static boolean absoluteDamage(DamageSource source) {
        return source != null && source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
    }

    /** 泰坦技能/射线伤害：强制破除无敌帧并通过 ACA 原生账本入口（CapBreak.hurtSkill）破除目标限伤。 */
    public static boolean hurtSkill(LivingEntity target, DamageSource source, float amount) {
        if (target == null || !Float.isFinite(amount) || amount <= 0.0F) {
            return false;
        }
        target.invulnerableTime = 0;
        if (HURT_SKILL != null && target.level() instanceof ServerLevel level && level.getServer().isSameThread()) {
            try {
                return Boolean.TRUE.equals(HURT_SKILL.invoke(null, target, source, amount));
            } catch (Throwable ignored) {
            }
        }
        return hurt(target, source, amount);
    }

    /** 非技能原生伤害入口（近战、践踏、反伤等）：强制破除无敌帧并走 ACA NativeCombatDamage.hurt（CapBreak）。 */
    public static boolean hurt(LivingEntity target, DamageSource source, float amount) {
        if (target == null || !Float.isFinite(amount) || amount <= 0.0F) {
            return false;
        }
        target.invulnerableTime = 0;
        if (HURT != null && target.level() instanceof ServerLevel level && level.getServer().isSameThread()) {
            try {
                return Boolean.TRUE.equals(HURT.invoke(null, target, source, amount));
            } catch (Throwable ignored) {
            }
        }
        return target.hurt(source, amount);
    }

    /** 读取 godzilla 实体的 academy:ability_power；无 ACA 时返回 fallback。 */
    public static double skillPower(LivingEntity entity, double fallback) {
        if (SKILL_POWER == null || entity == null) {
            return fallback;
        }
        try {
            Object result = SKILL_POWER.invoke(null, entity);
            if (result instanceof BigDecimal value) {
                return value.doubleValue();
            }
        } catch (Throwable ignored) {
        }
        return fallback;
    }

    /** 为泰坦写入 academy:ability_power 基础值（即该物种等级对应的 damageUnit）；无 ACA 时无操作。 */
    public static void installSkillPower(LivingEntity entity, double value) {
        if (INSTALL_POWER == null || entity == null) {
            return;
        }
        try {
            INSTALL_POWER.invoke(null, entity, BigDecimal.valueOf(value));
        } catch (Throwable ignored) {
        }
    }

    private static boolean attackPlayersAllowed() {
        if (!attackPlayersResolved) {
            synchronized (KaijuAcademyBridge.class) {
                if (!attackPlayersResolved) {
                    try {
                        attackPlayersConfig = Class.forName("cn.academy.port.AcademyConfig").getField("ATTACK_PLAYERS").get(null);
                        attackPlayersGet = attackPlayersConfig.getClass().getMethod("get");
                    } catch (Throwable ignored) {
                        attackPlayersGet = null;
                        attackPlayersConfig = null;
                    }
                    attackPlayersResolved = true;
                }
            }
        }
        if (attackPlayersGet == null) {
            return true;
        }
        try {
            return Boolean.TRUE.equals(attackPlayersGet.invoke(attackPlayersConfig));
        } catch (Throwable ignored) {
            return true;
        }
    }

    /** 目标策略：遵循 AcademyConfig.ATTACK_PLAYERS（允许正当防卫反击）与 ControlRelations.allied。 */
    public static boolean canHarmPlayer(LivingEntity attacker, Player target) {
        if (target == null) {
            return false;
        }
        if (ALLIED != null && target instanceof ServerPlayer sp && attacker != null) {
            try {
                if (Boolean.TRUE.equals(ALLIED.invoke(null, sp, attacker))) {
                    return false;
                }
            } catch (Throwable ignored) {
            }
        }
        if (!attackPlayersAllowed()) {
            return attacker instanceof Mob m && m.getLastHurtByMob() == target;
        }
        return true;
    }
}
