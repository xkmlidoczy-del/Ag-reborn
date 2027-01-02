package cn.academy.biohum;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.fml.ModList;

/** Read-only adapter to the parent mod's published combat and visible charge state. */
final class AcademyCombatBridge {
    private AcademyCombatBridge() {}

    static boolean exactSource(DamageSource source) {
        return available() && Boolean.TRUE.equals(invoke(Parent.EXACT_SOURCE, null, source));
    }

    static int abilityLevel(ServerPlayer player) {
        if (!available() || Parent.ABILITY_LEVEL == null) return 0;
        Object state = invoke(Parent.GET_ABILITY, null, player);
        if (state == null) return 0;
        try {
            return Parent.ABILITY_LEVEL.getInt(state);
        } catch (IllegalAccessException | LinkageError unavailable) {
            return 0;
        }
    }

    static int combatLevel(LivingEntity entity) {
        Object level = available() ? invoke(Parent.COMBAT_LEVEL, null, entity) : null;
        return level instanceof Number number ? number.intValue() : 0;
    }

    static double ledgerDamage(ServerPlayer player) {
        if (!available()) return 0.0;
        Object damage = invoke(Parent.SKILL_POWER, null, player);
        return damage instanceof Number number ? number.doubleValue() : 0.0;
    }

    static void installSkillPower(LivingEntity entity, double base) {
        if (!available() || entity == null || !Double.isFinite(base) || base < 0.0) return;
        invoke(Parent.INSTALL_SKILL_POWER, null, entity, BigDecimal.valueOf(base));
    }

    static void registerApexGuard(java.util.function.Predicate<LivingEntity> guard) {
        if (available() && guard != null) invoke(Parent.REGISTER_APEX_GUARD, null, guard);
    }

    /** Apex attack exit: delegates to academy's NativeCombatDamage.hurtApex (CapBreak + invulnerableTime=0). */
    static boolean hurtApex(LivingEntity target, DamageSource source, float amount) {
        if (target == null || source == null || !Float.isFinite(amount) || amount <= 0f) return false;
        if (!target.isAlive() || target.isRemoved() || target.isInvulnerable()) return false;
        if (target instanceof net.minecraft.world.entity.player.Player p && (p.isCreative() || p.isSpectator())) return false;
        if (available() && Parent.HURT_APEX != null) {
            return Boolean.TRUE.equals(invoke(Parent.HURT_APEX, null, target, source, amount));
        }
        target.invulnerableTime = 0;
        return target.hurt(source, amount);
    }

    static Skills.Skill observedCharge(ServerPlayer player) {
        if (!available()) return null;
        for (var charge : Parent.CHARGES) {
            if (Boolean.TRUE.equals(invoke(charge.active, null, player))
                    && invoke(charge.ticks, null, player) instanceof Number held && held.intValue() >= 4) {
                return Skills.get(charge.skill);
            }
        }
        // Scatter Bomb has a server-tracked tell only once a suspended orb is visible.
        if (invoke(Parent.SCATTER_BALLS, null, player) instanceof Number balls && balls.intValue() > 0) {
            return Skills.get("meltdowner_scatter");
        }
        return null;
    }

    private static boolean available() {
        return ModList.get() != null && ModList.get().isLoaded("academy");
    }

    private static Object invoke(Method method, Object receiver, Object... arguments) {
        if (method == null) return null;
        try {
            return method.invoke(receiver, arguments);
        } catch (ReflectiveOperationException | LinkageError unavailable) {
            return null;
        }
    }

    private static Method method(String name, String member, Class<?>... arguments) {
        try {
            return Class.forName("cn.academy.port." + name, false, AcademyCombatBridge.class.getClassLoader())
                    .getMethod(member, arguments);
        } catch (ReflectiveOperationException | LinkageError unavailable) {
            return null;
        }
    }

    private static Field publicLevel(Method getter) {
        if (getter == null) return null;
        try {
            return getter.getReturnType().getField("level");
        } catch (ReflectiveOperationException | LinkageError unavailable) {
            return null;
        }
    }

    private record Charge(Method active, Method ticks, String skill) {
        Charge(String ability, String skill) {
            this(method("skill." + ability, "active", ServerPlayer.class),
                    method("skill." + ability, "heldTicks", ServerPlayer.class), skill);
        }
    }

    private static final class Parent {
        private static final Method EXACT_SOURCE = method("highpower.HighPowerCombat", "isExactSkillSource", DamageSource.class);
        private static final Method COMBAT_LEVEL = method("highpower.HighPowerCombat", "level", LivingEntity.class);
        private static final Method GET_ABILITY = method("AbilityStorage", "peek", ServerPlayer.class);
        private static final Field ABILITY_LEVEL = publicLevel(GET_ABILITY);
        private static final Method SKILL_POWER = method("highpower.CombatAttributes", "skillPower", LivingEntity.class);
        private static final Method INSTALL_SKILL_POWER = method("highpower.CombatAttributes", "installSkillPower", LivingEntity.class, BigDecimal.class);
        private static final Method HURT_APEX = method("api.NativeCombatDamage", "hurtApex", LivingEntity.class, DamageSource.class, float.class);
        private static final Method REGISTER_APEX_GUARD = method("highpower.PlayerShieldArmor", "registerApexGuard", java.util.function.Predicate.class);
        private static final Method SCATTER_BALLS = method("skill.ScatterBomb", "ballCount", ServerPlayer.class);
        private static final Charge[] CHARGES = {
                new Charge("Meltdowner", "meltdowner"),
                new Charge("PlasmaCannon", "wind_plasma"),
                new Charge("ThunderClap", "electric_shock")
        };
    }
}
