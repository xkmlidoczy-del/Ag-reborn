package cn.academy.port.arsenal;

import cn.academy.port.arsenal.compat.BioHumArsenalBridge;
import net.minecraft.world.entity.LivingEntity;

/**
 * Enforces the Master Plan's "Below-Magic-God Hard Ceiling" (T5 Cap):
 * - MK-0: D <= 80,   EHP <= 600
 * - MK-I: D <= 260,  EHP <= 4,500
 * - MK-II: D <= 1,950, EHP <= 32,000
 * - MK-III: D <= 5,500, EHP <= 90,000
 * - MK-IV: D <= 9,500, EHP <= 150,000 (Absolute T5 ceiling)
 * Never allows percentage-HP instant kills or unmitigated stat-checks against T6/T7 entities.
 */
public final class ArsenalBalanceCap {
    public static final double HARD_CAP_D = 9_500.0;
    public static final double HARD_CAP_EHP = 150_000.0;

    private ArsenalBalanceCap() {}

    public static double tierDamageCap(ArsenalTier tier) {
        return Math.min(HARD_CAP_D, tier.maxD);
    }

    public static double tierEhpCap(ArsenalTier tier) {
        return Math.min(HARD_CAP_EHP, tier.maxEhp);
    }

    public static float clampDamage(ArsenalTier tier, double rawDamage, LivingEntity attacker, LivingEntity target) {
        if (!Double.isFinite(rawDamage) || rawDamage <= 0.0) return 0.0f;
        double mult = 1.0;
        if (attacker != null) {
            long now = attacker.level().getGameTime();
            var tag = attacker.getPersistentData();
            if (tag.getLong("ArsenalBodyCrystalUntil") > now) {
                mult *= 1.45;
            }
            if (tag.getLong("ArsenalChoirBoostUntil") > now) {
                mult *= 1.20;
            }
            if (tag.getLong("ArsenalKamenRiderUntil") > now) {
                mult *= 1.35;
            }
        }
        // Allow Body Crystal (+45%) within the tier's headroom, but NEVER exceed the tier's ceiling or T5 HARD_CAP_D!
        double ceiling = tier == ArsenalTier.MK_IV ? HARD_CAP_D : Math.min(HARD_CAP_D, tier.maxD * 1.15);
        double clamped = Math.min(rawDamage * mult, Math.min(HARD_CAP_D, ceiling));
        // Strictly enforce tier cap when unbuffed
        if (mult <= 1.0001) {
            clamped = Math.min(clamped, tierDamageCap(tier));
        }
        // Extra safety vs T6/T7: forbid any single arsenal hit from exceeding HARD_CAP_D (9,500)
        if (target != null && BioHumArsenalBridge.getTierRank(target) >= 6) {
            clamped = Math.min(clamped, HARD_CAP_D);
        }
        return (float) Math.max(0.5, clamped);
    }

    public static double clampBonusShield(ArsenalTier highestTier, double currentMaxHealth, double requestedShield) {
        double maxTotalEhp = tierEhpCap(highestTier);
        double allowedShield = Math.max(0.0, maxTotalEhp - Math.max(20.0, currentMaxHealth));
        return Math.min(Math.max(0.0, requestedShield), allowedShield);
    }

    public static double clampBonusMaxHealth(ArsenalTier highestTier, double baseHealth, double requestedBonusHealth) {
        // Keep max health <= 40% of total EHP budget so the rest lives in responsive Arsenal Energy Shield
        double maxHealthPortion = Math.min(60_000.0, tierEhpCap(highestTier) * 0.42);
        return Math.max(0.0, Math.min(requestedBonusHealth, Math.max(0.0, maxHealthPortion - baseHealth)));
    }

    public static int clampControlTicksAgainstTarget(LivingEntity target, int normalTicks) {
        int tier = target == null ? 0 : BioHumArsenalBridge.getTierRank(target);
        if (tier >= 7) return Math.min(normalTicks, 16); // T7 Magic Gods: brief 0.8s slow/micro-hesitation only!
        if (tier == 6) return Math.min(normalTicks, 25); // T6 Transcendents/Aiwass/Coronzon: max 1.25s slow!
        return normalTicks;
    }
}
