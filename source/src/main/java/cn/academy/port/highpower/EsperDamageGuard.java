package cn.academy.port.highpower;

import cn.academy.port.highpower.core.EsperDamageRules;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Erasure defence for enrolled espers. Damage of every kind is accounted by the ledger; this refuses only what is not damage:
 * the kill command, invalid amounts, and any death or native-health collapse that the exact ledger did not cause. Runs just after the
 * combat code's own first look at the hit so its bookkeeping sees a normal cancelled hit; exact skill damage is never touched.
 */
@EventBusSubscriber(modid = "academy")
public final class EsperDamageGuard {
    /** A module-provided protected ability user (e.g. a transformed Ultraman) that is not enrolled in the exact ledger. */
    public record Protector(Predicate<ServerPlayer> protects, ToDoubleFunction<ServerPlayer> damageUnit) {}
    /** A module-provided protected non-player Titan/boss (e.g. Godzilla / Kaiju) reusing the exact same rules & config. */
    public record LivingProtector(Predicate<LivingEntity> protects, ToDoubleFunction<LivingEntity> damageUnit) {}
    private static final List<Protector> PROTECTORS = new CopyOnWriteArrayList<>();
    private static final List<LivingProtector> LIVING_PROTECTORS = new CopyOnWriteArrayList<>();

    private EsperDamageGuard() {}

    /**
     * Registers an extra class of protected ability users. It receives the same kill-command / invalid-amount /
     * environmental-scaling policy as enrolled espers; ordinary damage still flows through the native hit as-is.
     * @param damageUnit the form's ability-power unit D used for {@link EsperDamageRules#environmentalAmount}; &lt;= 0 skips scaling.
     */
    public static void registerProtector(Predicate<ServerPlayer> protects, ToDoubleFunction<ServerPlayer> damageUnit) {
        if (protects != null) PROTECTORS.add(new Protector(protects, damageUnit == null ? p -> 0.0 : damageUnit));
    }

    /** Registers non-player LivingEntities (e.g. Kaiju Titans) into the single canonical EsperDamageGuard policy. */
    public static void registerLivingProtector(Predicate<LivingEntity> protects, ToDoubleFunction<LivingEntity> damageUnit) {
        if (protects != null) LIVING_PROTECTORS.add(new LivingProtector(protects, damageUnit == null ? e -> 0.0 : damageUnit));
    }

    public static boolean blockKillCommand() {
        var policy = EsperProtectionConfig.policy();
        return policy.enabled() && policy.blockKillCommand();
    }

    public static boolean blockForcedDeath() {
        var policy = EsperProtectionConfig.policy();
        return policy.enabled() && policy.blockForcedDeath();
    }

    private static Protector protectorFor(ServerPlayer player) {
        for (Protector protector : PROTECTORS) {
            try { if (protector.protects().test(player)) return protector; } catch (RuntimeException ignored) { }
        }
        return null;
    }

    private static LivingProtector livingProtectorFor(LivingEntity entity) {
        for (LivingProtector protector : LIVING_PROTECTORS) {
            try { if (protector.protects().test(entity)) return protector; } catch (RuntimeException ignored) { }
        }
        return null;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void guard(LivingIncomingDamageEvent event) {
        if (EsperLegacyBypass.standAside() || event.isCanceled()) return;
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide || entity.getServer() == null || !entity.getServer().isSameThread()) return;
        if (!(entity instanceof ServerPlayer player)) {
            LivingProtector lp = livingProtectorFor(entity);
            if (lp == null) return;
            var source = event.getSource();
            String type = source.typeHolder().unwrapKey().map(key -> key.location().toString()).orElse("");
            var policy = EsperProtectionConfig.policy();
            var decision = EsperDamageRules.decide(policy, type, event.getAmount(), false);
            if (decision != EsperDamageRules.Decision.ALLOW) { event.setCanceled(true); return; }
            if (Float.isInfinite(event.getAmount()) && event.getAmount() > 0) event.setAmount(Float.MAX_VALUE);
            if (EsperDamageRules.environmental(type)) {
                double d = lp.damageUnit().applyAsDouble(entity);
                if (Double.isFinite(d) && d > 0) {
                    double scaled = EsperDamageRules.environmentalAmount(policy, type, event.getAmount(), BigDecimal.valueOf(d));
                    if (scaled != event.getAmount() && Float.isFinite((float) scaled)) event.setAmount((float) scaled);
                }
            }
            return;
        }
        boolean ledgered = HighPowerCombat.enabled(player);
        Protector protector = ledgered ? null : protectorFor(player);
        if (!ledgered && protector == null) return;
        var source = event.getSource();
        String type = source.typeHolder().unwrapKey().map(key -> key.location().toString()).orElse("");
        var policy = EsperProtectionConfig.policy();
        boolean exactSkill = ledgered && HighPowerCombat.isExactSkillSource(source);
        var decision = EsperDamageRules.decide(policy, type, event.getAmount(), exactSkill);
        if (decision != EsperDamageRules.Decision.ALLOW) { event.setCanceled(true); return; }
        // An infinite hit becomes the largest finite one, so armour arithmetic cannot turn it into NaN (and thus into an ignored hit).
        if (Float.isInfinite(event.getAmount()) && event.getAmount() > 0) event.setAmount(Float.MAX_VALUE);
        if (EsperDamageRules.environmental(type) && !exactSkill) {
            BigDecimal unit = null;
            try {
                if (ledgered) unit = HighPowerGrowth.values(player).damage();
                else {
                    double d = protector.damageUnit().applyAsDouble(player);
                    if (Double.isFinite(d) && d > 0) unit = BigDecimal.valueOf(d);
                }
            } catch (IllegalStateException | IllegalArgumentException unavailable) { /* no admitted growth: leave the native amount */ }
            if (unit != null) {
                double scaled = EsperDamageRules.environmentalAmount(policy, type, event.getAmount(), unit);
                if (scaled != event.getAmount() && Float.isFinite((float) scaled)) event.setAmount((float) scaled);
            }
        }
    }

    /** A death while the ledger still has health is an erasure attempt (direct die(), forced setHealth(0)); the ledger is authoritative. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void death(LivingDeathEvent event) {
        if (EsperLegacyBypass.standAside() || event.isCanceled()) return;
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide || entity.getServer() == null || !entity.getServer().isSameThread()) return;
        var policy = EsperProtectionConfig.policy();
        if (!(entity instanceof ServerPlayer player)) {
            if (livingProtectorFor(entity) != null
                    && policy.enabled() && policy.blockForcedDeath()
                    && entity.getHealth() > 0.0F
                    && !cn.academy.port.api.CombatErasure.committing(entity, event.getSource())) {
                event.setCanceled(true);
                entity.deathTime = 0;
            }
            return;
        }
        var ledger = HighPowerCombat.exactState(player);
        boolean positiveHealthForcedDie = policy.enabled() && policy.blockForcedDeath()
                && player.getHealth() > 0.0F
                && !cn.academy.port.api.CombatErasure.committing(player, event.getSource());
        if (positiveHealthForcedDie || EsperDamageRules.forcedDeath(policy, ledger.isPresent(), ledger.map(state -> state.isDead()).orElse(true))) {
            event.setCanceled(true);
            player.deathTime = 0;
            HighPowerCombat.resynchronizeExact(player);
        }
    }

    /** Native health forced to zero (or the death animation started) behind a living ledger is repaired before vanilla can act on it. */
    @SubscribeEvent
    public static void tick(PlayerTickEvent.Pre event) {
        if (EsperLegacyBypass.standAside() || !(event.getEntity() instanceof ServerPlayer player) || !player.server.isSameThread() || !EsperProtectionConfig.policy().enabled()) return;
        if (player.getHealth() > 0 && !player.isDeadOrDying()) return;
        var ledger = HighPowerCombat.exactState(player);
        if (EsperDamageRules.forcedDeath(EsperProtectionConfig.policy(), ledger.isPresent(), ledger.map(state -> state.isDead()).orElse(true))) {
            player.deathTime = 0;
            HighPowerCombat.resynchronizeExact(player);
        }
    }
}
