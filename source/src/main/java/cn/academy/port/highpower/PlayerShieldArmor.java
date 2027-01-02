package cn.academy.port.highpower;

import java.util.function.Predicate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.level.ExplosionKnockbackEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;

/** Super armor follows the live shield balance, including DNA and temporary defenses. */
@EventBusSubscriber(modid = "academy")
public final class PlayerShieldArmor {
    public static final TagKey<DamageType> ABILITY_ATTACK = TagKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath("academy", "ability_attack"));
    private static final java.util.List<Predicate<ServerPlayer>> wristShields = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static final java.util.List<Predicate<LivingEntity>> apexGuards = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static volatile boolean defaultsRegistered;

    private static final StackWalker STACK = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);
    private record Contact(long tick, StackTraceElement caller) {}
    private static final java.util.Map<ServerPlayer,Contact> BROKEN = new java.util.WeakHashMap<>();
    private PlayerShieldArmor() {}

    /** Preserve super armor for the attack that exhausted the last shield, including its follow-up impulse. */
    public static void finishContact(net.minecraft.world.entity.LivingEntity entity, DamageSource source) {
        if (!(entity instanceof ServerPlayer player) || !HighPowerCombat.armoredOnContact(player)
                || holding(player) || !isAttack(source)) return;
        var frame = cn.academy.port.api.ControlRelations.attackingMethod(source.getEntity());
        if (frame == null) frame = cn.academy.port.api.ControlRelations.attackingMethod(source.getDirectEntity());
        if (frame == null && source.is(DamageTypeTags.IS_EXPLOSION))
            frame = STACK.walk(frames -> frames.filter(f -> f.getDeclaringClass() == net.minecraft.world.level.Explosion.class
                    && f.getMethodName().equals("explode")).findFirst().map(StackWalker.StackFrame::toStackTraceElement).orElse(null));
        if (frame != null) BROKEN.put(player,new Contact(player.level().getGameTime(),frame));
    }

    public static boolean contacting(ServerPlayer player) {
        if (HighPowerCombat.armoredOnContact(player)) return true;
        var contact = BROKEN.get(player);
        if (contact == null) return false;
        if (contact.tick == player.level().getGameTime() && cn.academy.port.api.ControlRelations.stillAttacking(contact.caller)) return true;
        BROKEN.remove(player);
        return false;
    }

    @SubscribeEvent public static void stop(net.neoforged.neoforge.event.server.ServerStoppedEvent event) { BROKEN.clear(); }

    public static boolean ignoresControl(Entity entity) {
        return entity instanceof ServerPlayer player && player.server != null && player.server.isSameThread()
                && (holding(player) || contacting(player));
    }

    public static boolean rejectsEffect(LivingEntity entity, MobEffectInstance effect) {
        return effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL && ignoresControl(entity);
    }

    /** Providers are additive so several modules (Omnitrix wrist barrier, Ultraman barrier/red sphere... ) can compose. */
    public static void registerWristShield(Predicate<ServerPlayer> shield) {
        if (shield != null) wristShields.add(shield);
    }

    /**
     * Registers strong/boss entities as immune ONLY to pure indirect environmental damage (!isAttack).
     * Never register ordinary mobs (vanilla monsters, titanecology, aca_fauna).
     * Does not alter knockback or mob-effect application for non-player entities.
     */
    public static void registerApexGuard(Predicate<LivingEntity> guard) {
        if (guard != null) apexGuards.add(guard);
    }

    /** Registers core Academy Apex guards once at mod construction (single source of truth). */
    public static void registerDefaultApexGuards() {
        if (defaultsRegistered) return;
        defaultsRegistered = true;
        registerApexGuard(e -> e instanceof cn.academy.port.titan.TitanEntity);
        registerApexGuard(e -> e instanceof cn.academy.port.worldboss.WorldBossContent.Boss);
        registerApexGuard(e -> (e instanceof cn.academy.port.story.UrbanCalibrator.Boss
                || e instanceof cn.academy.port.city.defense.GuardianEntity)
                && HighPowerCombat.shield(e).signum() > 0);
    }

    public static boolean isApexGuarded(Entity entity) {
        if (!(entity instanceof LivingEntity living) || living.level().isClientSide()
                || living.getServer() == null || !living.getServer().isSameThread() || !living.isAlive()) {
            return false;
        }
        if (entity instanceof ServerPlayer) return holding(entity);
        return apexGuards.stream().anyMatch(guard -> guard.test(living));
    }

    public static boolean holding(Entity entity) {
        if (!(entity instanceof ServerPlayer player) || player.server == null || !player.server.isSameThread() || !player.isAlive()) return false;
        return wristShields.stream().anyMatch(shield -> shield.test(player)) || HighPowerCombat.hasArmorShield(player);
    }

    private static boolean isAttack(DamageSource source) {
        return source.is(ABILITY_ATTACK) || CapBreak.originOnly(source) || source.getEntity() != null || source.getDirectEntity() != null
                || source.is(DamageTypeTags.IS_EXPLOSION) || source.is(DamageTypeTags.IS_PROJECTILE);
    }

    /**
     * Explicit pure-environment filter for non-player Apex entities.
     * Deliberately excludes BYPASSES_INVULNERABILITY (genericKill / /kill / void) and DamageTypes.MAGIC
     * (which shares its type with unattributed direct magic hits & zero-cap tests) so only true
     * environmental hazards are suppressed.
     */
    private static boolean isPureEnvironment(DamageSource source) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || isAttack(source)) return false;
        return source.is(DamageTypeTags.IS_FALL)
                || source.is(DamageTypeTags.IS_FIRE)
                || source.is(DamageTypeTags.IS_DROWNING)
                || source.is(DamageTypeTags.IS_FREEZING)
                || source.is(DamageTypes.FALL)
                || source.is(DamageTypes.STALAGMITE)
                || source.is(DamageTypes.FALLING_STALACTITE)
                || source.is(DamageTypes.IN_FIRE)
                || source.is(DamageTypes.ON_FIRE)
                || source.is(DamageTypes.LAVA)
                || source.is(DamageTypes.HOT_FLOOR)
                || source.is(DamageTypes.DROWN)
                || source.is(DamageTypes.IN_WALL)
                || source.is(DamageTypes.CRAMMING)
                || source.is(DamageTypes.CACTUS)
                || source.is(DamageTypes.SWEET_BERRY_BUSH)
                || source.is(DamageTypes.STARVE)
                || source.is(DamageTypes.FREEZE)
                || source.is(DamageTypes.DRY_OUT)
                || source.is(DamageTypes.FLY_INTO_WALL)
                || source.is(DamageTypes.WITHER)
                || source.is(DamageTypes.LIGHTNING_BOLT);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void damage(LivingIncomingDamageEvent event) {
        if (event.isCanceled()) return;
        DamageSource source = event.getSource();
        LivingEntity entity = event.getEntity();
        if (entity instanceof ServerPlayer) {
            if (!isAttack(source) && holding(entity)) event.setCanceled(true);
        } else if (isPureEnvironment(source) && isApexGuarded(entity)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void knockback(LivingKnockBackEvent event) {
        if (ignoresControl(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void controlEffect(MobEffectEvent.Applicable event) {
        if (rejectsEffect(event.getEntity(), event.getEffectInstance()))
            event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void explosion(ExplosionKnockbackEvent event) {
        if (ignoresControl(event.getAffectedEntity())) event.setKnockbackVelocity(Vec3.ZERO);
    }

    @SubscribeEvent
    public static void clearExisting(PlayerTickEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !holding(player)) return;
        if (player.getTicksFrozen() > 0) player.setTicksFrozen(0);
        var effects = player.getActiveEffects();
        if (!effects.isEmpty())
            java.util.List.copyOf(effects).stream().filter(effect -> rejectsEffect(player, effect))
                    .forEach(effect -> player.removeEffect(effect.getEffect()));
    }
}
