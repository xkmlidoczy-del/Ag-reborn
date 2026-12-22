package dev.lenovo.godzilla.academy;

import java.lang.reflect.Method;
import java.math.BigDecimal;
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
 * 独立运行（未加载 academy）时自动降级为无操作并回退至原版 hurt；
 * 在 1.21.1 / NeoForge 21.1.252 的 ACA 本体环境中启用账本伤害、ability_power、PvP/同盟策略。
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

    /** bypasses_invulnerability（/kill、虚空等绝对来源）不参与泰坦单次上限与普通减伤。 */
    public static boolean absoluteDamage(DamageSource source) {
        return source != null && source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
    }

    /** 泰坦技能/射线伤害优先走 ACA 原生账本入口（CapBreak.hurtSkill），不可用时回退 hurt。 */
    public static boolean hurtSkill(LivingEntity target, DamageSource source, float amount) {
        if (HURT_SKILL != null && target.level() instanceof ServerLevel level && level.getServer().isSameThread()) {
            try {
                return Boolean.TRUE.equals(HURT_SKILL.invoke(null, target, source, amount));
            } catch (Throwable ignored) {
            }
        }
        return hurt(target, source, amount);
    }

    /** 非技能原生伤害入口（近战、践踏、反伤等），走 ACA NativeCombatDamage.hurt。 */
    public static boolean hurt(LivingEntity target, DamageSource source, float amount) {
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

    /** 为泰坦写入 academy:ability_power 基础值；无 ACA 时无操作。 */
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
