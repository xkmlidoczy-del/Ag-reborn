package cn.academy.biohum;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import com.mojang.math.Transformation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Unified server-authoritative runtime contract for large combat domains (radius >= 12).
 *
 * Provides:
 * 1. Stage anchor, tether origin, occlusion counter, and vulnerable-stagger window queries for AI.
 * 2. Locating triad: ServerBossEvent, continuous energy tether + sky beacon particles, and auto GLOWING.
 * 3. Ground-accessible attackable resonance cores (using vanilla IronGolem + BlockDisplay with zero
 *    new EntityType registrations) relaying 70% damage to the caster and collapsing/staggering on break.
 * 4. Boss-specific integrations (Othinus phase lamps + nt10_after fairy halo, High Priest tablets +
 *    main pillar, Fiamma star pylons + fortress descent, Aleister external supply nodes + chamber release,
 *    and generic fallback for other large domains).
 */
@EventBusSubscriber(modid = BioHum.ID)
public final class CombatDomainContext {
    public static final float CORE_DAMAGE_RELAY_RATIO = 0.70f;
    public static final float FAIRY_HALO_RELAY_RATIO = 1.00f;
    public static final float VULNERABLE_DAMAGE_MULTIPLIER = 1.25f;
    public static final int VULNERABLE_DURATION_TICKS = 80;
    public static final int OCCLUDED_GLOW_THRESHOLD = 20;
    public static final int OCCLUDED_REPOSITION_THRESHOLD = 40;
    public static final int CORE_RELAY_COOLDOWN_TICKS = 8;
    public static final double GLOW_DISTANCE_THRESHOLD = 14.0;
    public static final String CORE_TAG = "acabiohum_domain_core";
    public static final String NBT_VULNERABLE_UNTIL = "BioHumDomainVulnerableUntil";

    public static final String ROLE_PHASE_LAMP = "phase_lamp";
    public static final String ROLE_FAIRY_HALO = "fairy_halo";
    public static final String ROLE_STONE_TABLET = "stone_tablet";
    public static final String ROLE_MAIN_PILLAR = "main_pillar";
    public static final String ROLE_STAR_PYLON = "star_pylon";
    public static final String ROLE_SUPPLY_NODE = "supply_node";
    public static final String ROLE_RESONANCE_CORE = "resonance_core";

    public static final String KIND_OTHINUS = EncounterDomainManager.KIND_OTHINUS;
    public static final String KIND_PRIEST = EncounterDomainManager.KIND_PRIEST;
    public static final String KIND_FIAMMA = "fiamma_fortress";
    public static final String KIND_ALEISTER = "aleister_windowless";
    public static final String KIND_GENERIC = "generic_domain";

    private static final Map<ServerLevel, LevelState> BY_LEVEL = new WeakHashMap<>();

    public record CoreSpec(String role, String label, Vec3 position, float width, float height,
                           float maxHealth, BlockState displayBlock, int accentRgb) {}

    public record CoreHandle(
            UUID id,
            UUID entityId,
            String role,
            Vec3 position,
            float width,
            float height,
            float maxHealth,
            float health,
            boolean alive
    ) {}

    @FunctionalInterface
    interface CoreBreakHandler {
        void onCoreBroken(ServerLevel level, CombatDomainContext ctx, CoreState broken, int remainingCores, HumNpc caster);
    }

    static final class CoreState {
        final UUID id = UUID.randomUUID();
        final UUID domainId;
        final UUID casterId;
        final String role;
        final String label;
        final float width;
        final float height;
        final float maxHealth;
        final float relayRatio;
        final BlockState displayBlock;
        final int accentRgb;
        final boolean persistentHalo;
        Vec3 position;
        float health;
        boolean alive = true;
        UUID entityId;
        UUID displayId;
        long lastHitTick = -20;

        CoreState(UUID domainId, UUID casterId, CoreSpec spec, float relayRatio, boolean persistentHalo) {
            this.domainId = domainId;
            this.casterId = casterId;
            this.role = spec.role();
            this.label = spec.label();
            this.position = spec.position();
            this.width = spec.width();
            this.height = spec.height();
            this.maxHealth = Math.max(12f, spec.maxHealth());
            this.health = this.maxHealth;
            this.relayRatio = relayRatio;
            this.displayBlock = spec.displayBlock();
            this.accentRgb = spec.accentRgb();
            this.persistentHalo = persistentHalo;
        }

        String role() { return role; }
        Vec3 position() { return position; }

        CoreHandle toHandle() {
            return new CoreHandle(id, entityId, role, position, width, height, maxHealth, health, alive);
        }
    }

    private static final class LevelState {
        final Map<UUID, CombatDomainContext> byDomain = new LinkedHashMap<>();
        final Map<UUID, UUID> casterToDomain = new HashMap<>();
        final Map<UUID, CoreState> coreByEntityId = new HashMap<>();
        final Map<UUID, UUID> displayToCoreEntity = new HashMap<>();
        final Map<UUID, CoreState> fairyHalosByCaster = new HashMap<>();
        final Set<UUID> trackedOthinus = new HashSet<>();
        final Map<UUID, Long> haloIdleTicks = new HashMap<>();
        final Set<UUID> pendingOrphanSweep = new HashSet<>();
        final Map<String, Long> relayCooldowns = new HashMap<>();
    }

    private final UUID domainId;
    private final UUID casterId;
    private final String kind;
    private final String displayName;
    private final Vec3 origin;
    private Vec3 stageAnchor;
    private Vec3 tetherOrigin;
    private final int radius;
    private final BossEvent.BossBarColor barColor;
    private final int accentRgb;
    private final List<CoreState> cores = new ArrayList<>();
    private final ServerBossEvent bossEvent;
    private final CoreBreakHandler onBreak;
    private int occludedTicks;
    private long vulnerableUntilTick;
    private boolean appliedGlowing;
    private boolean ended;
    private long expiresAtTick; // 0 = managed explicitly by domain owner
    private long lastRepositionTick = -100;
    private int idleTicksNoCaster;
    private int idleTicksNoPlayers;
    private boolean haloActive;

    private CombatDomainContext(UUID domainId, UUID casterId, String kind, String displayName,
                                Vec3 origin, Vec3 stageAnchor, Vec3 tetherOrigin, int radius,
                                BossEvent.BossBarColor barColor, int accentRgb,
                                long expiresAtTick, CoreBreakHandler onBreak) {
        this.domainId = domainId;
        this.casterId = casterId;
        this.kind = kind;
        this.displayName = displayName;
        this.origin = origin;
        this.stageAnchor = stageAnchor;
        this.tetherOrigin = tetherOrigin;
        this.radius = Math.max(12, radius);
        this.barColor = barColor;
        this.accentRgb = accentRgb;
        this.expiresAtTick = expiresAtTick;
        this.onBreak = onBreak;
        this.bossEvent = new ServerBossEvent(Component.literal(displayName), barColor, BossEvent.BossBarOverlay.NOTCHED_10);
        this.bossEvent.setProgress(1.0f);
    }

    // -------------------------------------------------------------------------
    // Public Instance API (consumed by @ranged / CombatTactics / HumNpc / Abilities)
    // -------------------------------------------------------------------------

    public UUID domainId() { return domainId; }
    public UUID casterId() { return casterId; }
    public String kind() { return kind; }
    public String displayName() { return displayName; }
    public Vec3 origin() { return origin; }
    public Vec3 stageAnchor() { return stageAnchor; }
    public Vec3 tetherOrigin() { return tetherOrigin; }
    public int radius() { return radius; }
    public int occludedTicks() { return occludedTicks; }
    public long vulnerableUntilTick() { return vulnerableUntilTick; }
    public boolean isVulnerable(long gameTime) { return gameTime < vulnerableUntilTick; }

    public List<CoreHandle> cores() {
        if (cores.isEmpty()) return List.of();
        List<CoreHandle> out = new ArrayList<>(cores.size());
        for (CoreState c : cores) out.add(c.toHandle());
        return Collections.unmodifiableList(out);
    }

    public List<UUID> coreEntityIds() {
        if (cores.isEmpty()) return List.of();
        List<UUID> out = new ArrayList<>(cores.size());
        for (CoreState c : cores) {
            if (c.alive && c.entityId != null) out.add(c.entityId);
        }
        return Collections.unmodifiableList(out);
    }

    public int liveCoreCount() {
        int n = 0;
        for (CoreState c : cores) if (c.alive) n++;
        return n;
    }

    public boolean hasHaloProjection() {
        return haloActive;
    }

    void setHaloActive(boolean active) {
        this.haloActive = active;
    }

    void updateStageAnchor(Vec3 newAnchor) {
        if (newAnchor != null) this.stageAnchor = newAnchor;
    }

    void updateTetherOrigin(Vec3 newOrigin) {
        if (newOrigin != null) this.tetherOrigin = newOrigin;
    }

    void extendExpiry(long newExpiry) {
        this.expiresAtTick = Math.max(this.expiresAtTick, newExpiry);
    }

    // -------------------------------------------------------------------------
    // Public Static Query & Control API (strictly null-safe & server-safe)
    // -------------------------------------------------------------------------

    public static CombatDomainContext activeContext(HumNpc npc) {
        if (npc == null || !(npc.level() instanceof ServerLevel level)) return null;
        LevelState state = BY_LEVEL.get(level);
        if (state == null) return null;
        UUID domainId = state.casterToDomain.get(npc.getUUID());
        if (domainId == null) return null;
        CombatDomainContext ctx = state.byDomain.get(domainId);
        return (ctx == null || ctx.ended) ? null : ctx;
    }

    public static Vec3 stageAnchor(HumNpc npc) {
        CombatDomainContext ctx = activeContext(npc);
        return ctx == null ? null : ctx.stageAnchor;
    }

    public static int occludedTicks(HumNpc npc) {
        CombatDomainContext ctx = activeContext(npc);
        return ctx == null ? 0 : ctx.occludedTicks;
    }

    public static boolean isVulnerable(HumNpc npc) {
        if (npc == null || !(npc.level() instanceof ServerLevel level)) return false;
        long now = level.getGameTime();
        if (npc.getPersistentData().getLong(NBT_VULNERABLE_UNTIL) > now) return true;
        CombatDomainContext ctx = activeContext(npc);
        return ctx != null && ctx.isVulnerable(now);
    }

    public static float vulnerableDamageMultiplier(HumNpc npc) {
        return isVulnerable(npc) ? VULNERABLE_DAMAGE_MULTIPLIER : 1.0f;
    }

    public static boolean isCoreEntity(Entity entity) {
        if (entity == null) return false;
        if (entity.getTags().contains(CORE_TAG)) return true;
        if (entity.level() instanceof ServerLevel level) {
            LevelState state = BY_LEVEL.get(level);
            if (state != null) {
                return state.coreByEntityId.containsKey(entity.getUUID())
                        || state.displayToCoreEntity.containsKey(entity.getUUID());
            }
        }
        return false;
    }

    public static UUID coreOwnerCaster(Entity entity) {
        if (entity == null || !(entity.level() instanceof ServerLevel level)) return null;
        LevelState state = BY_LEVEL.get(level);
        if (state == null) return null;
        CoreState cs = state.coreByEntityId.get(entity.getUUID());
        if (cs != null) return cs.casterId;
        UUID coreEnt = state.displayToCoreEntity.get(entity.getUUID());
        if (coreEnt != null) {
            CoreState owner = state.coreByEntityId.get(coreEnt);
            return owner == null ? null : owner.casterId;
        }
        return null;
    }

    public static boolean hasActiveHalo(HumNpc npc) {
        if (npc == null || !(npc.level() instanceof ServerLevel level)) return false;
        LevelState state = BY_LEVEL.get(level);
        return state != null && state.fairyHalosByCaster.containsKey(npc.getUUID());
    }

    /**
     * Enforces anti-wall-camping: if occludedTicks >= 40, repositions/leaps caster out to
     * stageAnchor or an open sightline point facing the current target, resetting occludedTicks.
     */
    public static boolean forceRepositionIfOccluded(HumNpc npc) {
        if (npc == null || !(npc.level() instanceof ServerLevel level)) return false;
        if (!npc.isAlive() || npc.suspended()) return false;
        CombatDomainContext ctx = activeContext(npc);
        if (ctx == null || ctx.occludedTicks < OCCLUDED_REPOSITION_THRESHOLD) return false;
        long now = level.getGameTime();
        if (now - ctx.lastRepositionTick < 24) return false;

        LivingEntity target = npc.getTarget();
        if (target == null || !target.isAlive() || target.level() != level) {
            target = nearestPlayer(level, npc.position(), ctx.radius + 16.0);
        }
        Vec3 dest = findOpenSightlineSpot(level, npc, ctx, target);
        if (dest == null) return false;

        Vec3 from = npc.position().add(0, npc.getBbHeight() * 0.6, 0);
        npc.getNavigation().stop();
        npc.teleportTo(dest.x, dest.y, dest.z);
        npc.setDeltaMovement(Vec3.ZERO);
        npc.fallDistance = 0f;
        npc.hurtMarked = true;
        if (target != null) {
            npc.getLookControl().setLookAt(target, 45f, 45f);
        }
        ctx.occludedTicks = 0;
        ctx.lastRepositionTick = now;
        if (ctx.appliedGlowing) {
            npc.removeEffect(MobEffects.GLOWING);
            ctx.appliedGlowing = false;
        }
        emitBeamParticles(level, from, dest.add(0, 1.0, 0), new DustParticleOptions(rgbToVec(ctx.accentRgb), 1.35f), 16);
        level.sendParticles(ParticleTypes.END_ROD, dest.x, dest.y + 1.0, dest.z, 14, 0.35, 0.7, 0.35, 0.06);
        level.playSound(null, BlockPos.containing(dest), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 0.9f, 1.15f);
        return true;
    }

    // -------------------------------------------------------------------------
    // Registration & Lifecycle API (called by EncounterDomainManager, WorldEffects, WindowlessBuilding)
    // -------------------------------------------------------------------------

    static CombatDomainContext registerDomain(ServerLevel level, UUID domainId, UUID casterId,
                                              String kind, String displayName,
                                              Vec3 origin, Vec3 stageAnchor, Vec3 tetherOrigin,
                                              int radius, BossEvent.BossBarColor barColor, int accentRgb,
                                              List<CoreSpec> coreSpecs, long expiresAtTick,
                                              CoreBreakHandler onBreak) {
        LevelState state = levelState(level);

        // Replace any existing context for the same domainId or casterId of the same kind
        CombatDomainContext oldById = state.byDomain.remove(domainId);
        if (oldById != null) oldById.teardown(level, state);

        UUID existingDomainId = state.casterToDomain.get(casterId);
        if (existingDomainId != null) {
            CombatDomainContext old = state.byDomain.get(existingDomainId);
            if (old != null && (old.kind.equals(kind) || old.kind.equals(KIND_GENERIC))) {
                state.byDomain.remove(existingDomainId);
                old.teardown(level, state);
            } else if (old != null && KIND_GENERIC.equals(kind)) {
                // Do not let a generic region overwrite a specialized boss domain context!
                return old;
            }
        }

        CombatDomainContext ctx = new CombatDomainContext(
                domainId, casterId, kind, displayName,
                origin, stageAnchor, tetherOrigin, radius,
                barColor, accentRgb, expiresAtTick, onBreak);
        state.byDomain.put(domainId, ctx);
        state.casterToDomain.put(casterId, domainId);

        if (coreSpecs != null) {
            for (CoreSpec spec : coreSpecs) {
                CoreState cs = new CoreState(domainId, casterId, spec, CORE_DAMAGE_RELAY_RATIO, false);
                ctx.cores.add(cs);
                spawnCoreEntities(level, state, cs);
            }
        }

        ctx.refreshBossBarTitle(level.getGameTime(), findCaster(level, casterId));
        return ctx;
    }

    static CombatDomainContext getByDomainId(ServerLevel level, UUID domainId) {
        LevelState state = BY_LEVEL.get(level);
        return state == null ? null : state.byDomain.get(domainId);
    }

    static CombatDomainContext getByCaster(ServerLevel level, UUID casterId) {
        LevelState state = BY_LEVEL.get(level);
        if (state == null) return null;
        UUID domainId = state.casterToDomain.get(casterId);
        return domainId == null ? null : state.byDomain.get(domainId);
    }

    static void onDomainEnding(ServerLevel level, UUID domainId) {
        LevelState state = BY_LEVEL.get(level);
        if (state == null) return;
        CombatDomainContext ctx = state.byDomain.remove(domainId);
        if (ctx != null) ctx.teardown(level, state);
    }

    static void onCasterDomainsEnding(ServerLevel level, UUID casterId) {
        LevelState state = BY_LEVEL.get(level);
        if (state == null) return;
        UUID domainId = state.casterToDomain.remove(casterId);
        if (domainId != null) {
            CombatDomainContext ctx = state.byDomain.remove(domainId);
            if (ctx != null) ctx.teardown(level, state);
        }
    }

    static void onCasterGenericDomainEnding(ServerLevel level, UUID casterId) {
        CombatDomainContext ctx = getByCaster(level, casterId);
        if (ctx != null && KIND_GENERIC.equals(ctx.kind())) {
            onDomainEnding(level, ctx.domainId());
        }
    }

    /** Called every server level tick from EncounterDomainManager::tick. */
    static void tick(ServerLevel level) {
        LevelState state = BY_LEVEL.get(level);
        if (state == null) return;
        long now = level.getGameTime();

        // 1. Clean up any orphaned core entities discovered on chunk load
        if (!state.pendingOrphanSweep.isEmpty()) {
            Iterator<UUID> it = state.pendingOrphanSweep.iterator();
            while (it.hasNext()) {
                UUID uid = it.next();
                if (!state.coreByEntityId.containsKey(uid) && !state.displayToCoreEntity.containsKey(uid)) {
                    Entity e = level.getEntity(uid);
                    if (e != null && e.getTags().contains(CORE_TAG)) {
                        e.discard();
                    }
                }
                it.remove();
            }
        }

        // 2. Tick active large domain contexts
        if (!state.byDomain.isEmpty()) {
            List<UUID> toRemove = null;
            for (CombatDomainContext ctx : new ArrayList<>(state.byDomain.values())) {
                if (ctx.ended || (ctx.expiresAtTick > 0 && now >= ctx.expiresAtTick)) {
                    if (toRemove == null) toRemove = new ArrayList<>();
                    toRemove.add(ctx.domainId);
                    continue;
                }
                boolean alive = ctx.tickContext(level, state, now);
                if (!alive) {
                    if (toRemove == null) toRemove = new ArrayList<>();
                    toRemove.add(ctx.domainId);
                }
            }
            if (toRemove != null) {
                for (UUID id : toRemove) {
                    CombatDomainContext ctx = state.byDomain.remove(id);
                    if (ctx != null) ctx.teardown(level, state);
                }
            }
        }

        // 3. Tick Othinus nt10_after fairy-scale combat halo projections
        tickOthinusFairyHalos(level, state, now);
    }

    private boolean tickContext(ServerLevel level, LevelState state, long now) {
        HumNpc caster = findCaster(level, casterId);
        if (caster != null && !caster.isAlive()) {
            return false;
        }
        if (caster == null) {
            idleTicksNoCaster++;
            if (idleTicksNoCaster > 200) return false; // Prevent leak if caster unloaded/removed permanently
        } else {
            idleTicksNoCaster = 0;
        }

        // Keep boss bar players synced within radius + 16
        double trackRadius = radius + 16.0;
        double trackRadiusSqr = trackRadius * trackRadius;
        Vec3 barCenter = caster != null ? caster.position() : origin;
        Set<ServerPlayer> keepPlayers = new HashSet<>();
        for (ServerPlayer sp : level.players()) {
            if (!sp.isSpectator()
                    && (sp.position().distanceToSqr(barCenter) <= trackRadiusSqr
                        || sp.position().distanceToSqr(origin) <= trackRadiusSqr)) {
                keepPlayers.add(sp);
                if (!bossEvent.getPlayers().contains(sp)) {
                    bossEvent.addPlayer(sp);
                }
            }
        }
        for (ServerPlayer sp : new ArrayList<>(bossEvent.getPlayers())) {
            if (!keepPlayers.contains(sp)) {
                bossEvent.removePlayer(sp);
            }
        }

        // Idle cleanup: tear down stale contexts (including aleister_windowless) when no player is nearby and caster is idle
        double idleRadius = radius + 32.0;
        double idleRadiusSqr = idleRadius * idleRadius;
        boolean anyPlayerNearIdle = false;
        for (ServerPlayer sp : level.players()) {
            if (!sp.isSpectator()
                    && (sp.position().distanceToSqr(barCenter) <= idleRadiusSqr
                        || sp.position().distanceToSqr(origin) <= idleRadiusSqr)) {
                anyPlayerNearIdle = true;
                break;
            }
        }
        boolean casterInCombat = caster != null && caster.getTarget() != null && caster.getTarget().isAlive();
        if (!anyPlayerNearIdle && !casterInCombat) {
            idleTicksNoPlayers++;
            if (idleTicksNoPlayers > 200) return false;
        } else {
            idleTicksNoPlayers = 0;
        }

        // Update boss bar progress & title
        if (caster != null) {
            float frac = Mth.clamp(caster.getHealth() / Math.max(1f, caster.getMaxHealth()), 0f, 1f);
            bossEvent.setProgress(frac);
        }
        if (now % 5 == 0) {
            refreshBossBarTitle(now, caster);
        }

        // Sync/ensure core entities remain loaded & animate block displays
        for (CoreState cs : cores) {
            if (!cs.alive) continue;
            Entity coreEnt = cs.entityId == null ? null : level.getEntity(cs.entityId);
            if (coreEnt == null && level.hasChunkAt(BlockPos.containing(cs.position))) {
                spawnCoreEntities(level, state, cs);
                coreEnt = cs.entityId == null ? null : level.getEntity(cs.entityId);
            }
            if (coreEnt instanceof LivingEntity living && living.isAlive()) {
                // Keep core anchored firmly in place with mirrored HP
                if (living.position().distanceToSqr(cs.position) > 0.04) {
                    living.teleportTo(cs.position.x, cs.position.y, cs.position.z);
                }
                living.setDeltaMovement(Vec3.ZERO);
                if (now % 10 == 0) {
                    living.setCustomName(Component.literal("§e" + cs.label + " §f" + Math.ceil(cs.health) + "/" + Math.round(cs.maxHealth)));
                }
            }
            Entity dispEnt = cs.displayId == null ? null : level.getEntity(cs.displayId);
            if (dispEnt instanceof Display.BlockDisplay bd) {
                float bob = Mth.sin((now + cs.hashCode()) * 0.10f) * 0.14f;
                float spin = (now * 4.0f) % 360f;
                bd.setPos(cs.position.x, cs.position.y + cs.height * 0.45 + bob, cs.position.z);
                bd.setYRot(spin);
            }
            // Ground core ring particles every 6 ticks
            if (now % 6 == 0 && !keepPlayers.isEmpty()) {
                DustParticleOptions dust = new DustParticleOptions(rgbToVec(cs.accentRgb), 1.15f);
                for (int i = 0; i < 6; i++) {
                    double a = (now * 0.08) + i * (Math.PI / 3.0);
                    double r = cs.width * 0.62;
                    level.sendParticles(dust,
                            cs.position.x + Math.cos(a) * r,
                            cs.position.y + 0.3 + (i % 2) * (cs.height * 0.55),
                            cs.position.z + Math.sin(a) * r,
                            1, 0, 0, 0, 0);
                }
                if (KIND_FIAMMA.equals(kind) && ROLE_STAR_PYLON.equals(cs.role)) {
                    // Golden tether chains from ground star pylon up to floating Bethlehem fortress heart
                    emitBeamParticles(level, cs.position.add(0, cs.height * 0.85, 0), tetherOrigin,
                            new DustParticleOptions(new Vector3f(1.0f, 0.84f, 0.25f), 1.3f), 10);
                }
            }
        }

        if (caster == null) return true;

        // Occlusion tracking & auto GLOWING (locating triad #3)
        ServerPlayer nearest = nearestPlayerFrom(keepPlayers, caster.position());
        if (nearest != null) {
            double dist = caster.distanceTo(nearest);
            boolean clearLos = hasClearLos(level, nearest, caster)
                    && !ApexArtsManager.isSightOccluded(level, nearest, caster);
            if (!clearLos) {
                occludedTicks++;
            } else {
                occludedTicks = 0;
            }
            boolean shouldGlow = occludedTicks > OCCLUDED_GLOW_THRESHOLD || dist > GLOW_DISTANCE_THRESHOLD;
            if (shouldGlow) {
                caster.addEffect(new MobEffectInstance(MobEffects.GLOWING, 16, 0, false, false, false));
                appliedGlowing = true;
            } else if (appliedGlowing) {
                caster.removeEffect(MobEffects.GLOWING);
                appliedGlowing = false;
            }
        } else {
            occludedTicks = 0;
            if (appliedGlowing) {
                caster.removeEffect(MobEffects.GLOWING);
                appliedGlowing = false;
            }
        }

        // Continuous energy tether & vertical sky beacon column (locating triad #2)
        if (now % 3 == 0 && !keepPlayers.isEmpty()) {
            Vec3 casterChest = caster.position().add(0, caster.getBbHeight() * 0.6, 0);
            DustParticleOptions tetherDust = new DustParticleOptions(rgbToVec(accentRgb), 1.2f);
            emitBeamParticles(level, tetherOrigin, casterChest, tetherDust, 8);

            // Soft vertical beacon column rising above caster
            Vec3 head = caster.position().add(0, caster.getBbHeight() + 0.4, 0);
            for (int y = 0; y <= 18; y += 2) {
                level.sendParticles(ParticleTypes.END_ROD, head.x, head.y + y, head.z, 1, 0.08, 0.12, 0.08, 0.0);
            }
            if (now % 6 == 0) {
                for (CoreState cs : cores) {
                    if (cs.alive) {
                        emitBeamParticles(level, cs.position.add(0, cs.height * 0.6, 0), casterChest, tetherDust, 5);
                    }
                }
            }
        }

        // Also enforce passive reposition if caster stays occluded too long even without external AI call
        if (occludedTicks >= OCCLUDED_REPOSITION_THRESHOLD + 12 && !caster.suspended()) {
            forceRepositionIfOccluded(caster);
        }

        return true;
    }

    private void refreshBossBarTitle(long now, HumNpc caster) {
        String casterName = caster != null ? caster.getName().getString() : "";
        String prefix = casterName.isEmpty() ? displayName : casterName + " · " + displayName;
        if (isVulnerable(now)) {
            float secs = Math.max(0f, (vulnerableUntilTick - now) / 20.0f);
            bossEvent.setName(Component.literal("§c" + prefix + String.format(" [破防! %.1fs]", secs)));
            bossEvent.setColor(BossEvent.BossBarColor.WHITE);
        } else if (!cores.isEmpty()) {
            int live = liveCoreCount();
            bossEvent.setName(Component.literal(prefix + " [核心 " + live + "/" + cores.size() + "]"));
            bossEvent.setColor(barColor);
        } else {
            bossEvent.setName(Component.literal(prefix));
            bossEvent.setColor(barColor);
        }
    }

    private void teardown(ServerLevel level, LevelState state) {
        if (ended) return;
        ended = true;
        bossEvent.removeAllPlayers();
        if (state.casterToDomain.get(casterId) != null && state.casterToDomain.get(casterId).equals(domainId)) {
            state.casterToDomain.remove(casterId);
        }
        for (CoreState cs : cores) {
            cs.alive = false;
            despawnCoreEntities(level, state, cs);
        }
        // Clean up relay cooldown entries belonging to this caster
        String casterPrefix = casterId + ":";
        state.relayCooldowns.keySet().removeIf(k -> k.startsWith(casterPrefix));
        if (appliedGlowing) {
            HumNpc caster = findCaster(level, casterId);
            if (caster != null) caster.removeEffect(MobEffects.GLOWING);
            appliedGlowing = false;
        }
    }

    // -------------------------------------------------------------------------
    // Core Entity Spawning, Damage Relay & Break Cascade
    // -------------------------------------------------------------------------

    private static void spawnCoreEntities(ServerLevel level, LevelState state, CoreState cs) {
        despawnCoreEntities(level, state, cs);
        if (!WorldEffects.inWorld(level, BlockPos.containing(cs.position))) return;

        IronGolem hitbox = EntityType.IRON_GOLEM.create(level);
        if (hitbox == null) return;
        hitbox.setPos(cs.position.x, cs.position.y, cs.position.z);
        hitbox.setNoAi(true);
        hitbox.setNoGravity(true);
        hitbox.setInvisible(true);
        hitbox.setSilent(true);
        hitbox.noPhysics = true;
        hitbox.setPersistenceRequired();
        hitbox.addTag(CORE_TAG);
        hitbox.setCustomName(Component.literal("§e" + cs.label + " §f" + Math.ceil(cs.health) + "/" + Math.round(cs.maxHealth)));
        hitbox.setCustomNameVisible(!cs.persistentHalo);

        // Scale IronGolem (base 1.4 x 2.7) to guarantee target hitbox width for comfortable melee strikes
        float scaleFactor = Mth.clamp(Math.max(cs.height / 2.7f, cs.width / 1.4f), 0.42f, 1.35f);
        var scaleAttr = hitbox.getAttribute(Attributes.SCALE);
        if (scaleAttr != null) scaleAttr.setBaseValue(scaleFactor);
        var hpAttr = hitbox.getAttribute(Attributes.MAX_HEALTH);
        if (hpAttr != null) hpAttr.setBaseValue(cs.maxHealth);
        var kbAttr = hitbox.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (kbAttr != null) kbAttr.setBaseValue(1.0);
        hitbox.setHealth(Math.max(1f, cs.health));

        if (!level.addFreshEntity(hitbox)) return;
        cs.entityId = hitbox.getUUID();
        state.coreByEntityId.put(cs.entityId, cs);

        // Spawn glowing BlockDisplay crystal/pillar visual (skip for fairy halo which uses crisp ring particles)
        if (!cs.persistentHalo && cs.displayBlock != null) {
            Display.BlockDisplay display = EntityType.BLOCK_DISPLAY.create(level);
            if (display != null) {
                display.setPos(cs.position.x, cs.position.y + cs.height * 0.45, cs.position.z);
                display.setGlowingTag(true);
                CompoundTag tag = display.saveWithoutId(new CompoundTag());
                tag.put("block_state", NbtUtils.writeBlockState(cs.displayBlock));
                tag.putInt("glow_color_override", cs.accentRgb);
                tag.putInt("teleport_duration", 2);
                CompoundTag brightness = new CompoundTag();
                brightness.putInt("block", 15);
                brightness.putInt("sky", 15);
                tag.put("brightness", brightness);
                float sx = Mth.clamp(cs.width * 0.56f, 0.65f, 1.15f);
                float sy = Mth.clamp(cs.height * 0.52f, 0.95f, 1.55f);
                Transformation xform = new Transformation(
                        new Vector3f(-sx * 0.5f, -sy * 0.5f, -sx * 0.5f),
                        new Quaternionf().rotateX(0.18f).rotateZ(0.12f),
                        new Vector3f(sx, sy, sx),
                        new Quaternionf()
                );
                Transformation.EXTENDED_CODEC.encodeStart(NbtOps.INSTANCE, xform)
                        .result()
                        .ifPresent(encoded -> tag.put("transformation", encoded));
                display.load(tag);
                display.setPos(cs.position.x, cs.position.y + cs.height * 0.45, cs.position.z);
                display.addTag(CORE_TAG);
                if (level.addFreshEntity(display)) {
                    cs.displayId = display.getUUID();
                    state.displayToCoreEntity.put(cs.displayId, cs.entityId);
                }
            }
        }
    }

    private static void despawnCoreEntities(ServerLevel level, LevelState state, CoreState cs) {
        if (cs.entityId != null) {
            state.coreByEntityId.remove(cs.entityId);
            Entity e = level.getEntity(cs.entityId);
            if (e != null) e.discard();
            cs.entityId = null;
        }
        if (cs.displayId != null) {
            state.displayToCoreEntity.remove(cs.displayId);
            Entity d = level.getEntity(cs.displayId);
            if (d != null) d.discard();
            cs.displayId = null;
        }
    }

    private static void handleCoreDamage(ServerLevel level, LevelState state, CoreState cs, LivingIncomingDamageEvent event) {
        event.setCanceled(true); // We manage core HP & death deterministically (zero iron golem loot!)
        if (!cs.alive) return;

        DamageSource source = event.getSource();
        // Ignore self-damage from the core's owning caster, passive environmental hazards,
        // attacker-less lightning/EMP, and non-player hostile mobs (only players & player allies may hit cores).
        Entity attacker = source.getEntity();
        if (attacker != null && attacker.getUUID().equals(cs.casterId)) return;
        if (source.is(DamageTypes.IN_WALL) || source.is(DamageTypes.CRAMMING) || source.is(DamageTypes.DROWN)
                || source.is(DamageTypes.FALL) || source.is(DamageTypes.ON_FIRE) || source.is(DamageTypes.IN_FIRE)
                || source.is(DamageTypes.LAVA) || source.is(DamageTypes.HOT_FLOOR) || source.is(DamageTypes.FREEZE)
                || source.is(DamageTypes.STARVE) || source.is(DamageTypes.SWEET_BERRY_BUSH)
                || source.is(DamageTypes.CACTUS) || source.is(DamageTypes.GENERIC_KILL)
                || (source.is(DamageTypes.LIGHTNING_BOLT) && attacker == null)) {
            return;
        }
        if (!isAllowedCoreAttacker(level, attacker)) {
            return;
        }

        float raw = event.getAmount();
        if (raw <= 0f) return;
        long now = level.getGameTime();
        cs.lastHitTick = now;

        HumNpc caster = findCaster(level, cs.casterId);
        // Relay damage straight to caster body with per-(caster, attacker) cooldown to prevent sweeping double-dips
        UUID attackerKey = attacker != null ? attacker.getUUID() : cs.id;
        String relayKey = cs.casterId + ":" + attackerKey;
        long relayReady = state.relayCooldowns.getOrDefault(relayKey, 0L);
        if (caster != null && caster.isAlive() && now >= relayReady) {
            state.relayCooldowns.put(relayKey, now + CORE_RELAY_COOLDOWN_TICKS);
            float relay = raw * cs.relayRatio;
            DamageSource relaySource = attacker instanceof LivingEntity le
                    ? level.damageSources().indirectMagic(null, le)
                    : level.damageSources().magic();
            caster.hurt(relaySource, relay);

            Vec3 from = cs.position.add(0, cs.height * 0.55, 0);
            Vec3 to = caster.position().add(0, caster.getBbHeight() * 0.6, 0);
            emitBeamParticles(level, from, to, new DustParticleOptions(rgbToVec(cs.accentRgb), 1.6f), 14);
            level.sendParticles(ParticleTypes.CRIT, from.x, from.y, from.z, 8, 0.35, 0.45, 0.35, 0.12);
            level.playSound(null, BlockPos.containing(from),
                    cs.persistentHalo ? SoundEvents.AMETHYST_BLOCK_CHIME : SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(),
                    SoundSource.HOSTILE, 0.9f, cs.persistentHalo ? 1.55f : 1.15f);
        }

        // Fairy halo projection does not shatter on its own HP pool — it stays linked while Othinus fights
        if (cs.persistentHalo) return;

        cs.health = Math.max(0f, cs.health - raw);
        Entity coreEnt = cs.entityId == null ? null : level.getEntity(cs.entityId);
        if (coreEnt instanceof LivingEntity living) {
            living.setHealth(Math.max(1f, cs.health));
            living.setCustomName(Component.literal("§e" + cs.label + " §f" + Math.ceil(cs.health) + "/" + Math.round(cs.maxHealth)));
        }

        if (cs.health <= 0f) {
            breakCore(level, state, cs, caster);
        }
    }

    private static void breakCore(ServerLevel level, LevelState state, CoreState cs, HumNpc caster) {
        if (!cs.alive) return;
        cs.alive = false;
        Vec3 brokenPos = cs.position;
        despawnCoreEntities(level, state, cs);

        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, brokenPos.x, brokenPos.y + 1.0, brokenPos.z, 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.END_ROD, brokenPos.x, brokenPos.y + 1.0, brokenPos.z, 36, 0.9, 1.0, 0.9, 0.18);
        level.playSound(null, BlockPos.containing(brokenPos), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 1.8f, 0.6f);
        level.playSound(null, BlockPos.containing(brokenPos), SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 1.5f, 0.8f);

        CombatDomainContext ctx = state.byDomain.get(cs.domainId);
        long now = level.getGameTime();
        long vulnUntil = now + VULNERABLE_DURATION_TICKS;

        // 3-way feedback on caster: interrupt cast/shield, pull down to open ground near core, grant 80t vulnerable stagger
        if (caster != null && caster.isAlive()) {
            caster.interrupt();
            caster.setShield(0f);
            caster.getPersistentData().putLong(HumNpc.NBT_SHIELD_BROKEN_UNTIL, vulnUntil);
            caster.getPersistentData().putLong(NBT_VULNERABLE_UNTIL, vulnUntil);
            caster.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, VULNERABLE_DURATION_TICKS, 1, false, true));
            caster.addEffect(new MobEffectInstance(MobEffects.GLOWING, VULNERABLE_DURATION_TICKS, 0, false, false, false));

            if (!caster.suspended()) {
                Vec3 pullSpot = findGroundNear(level, brokenPos, caster);
                if (pullSpot != null) {
                    caster.getNavigation().stop();
                    caster.teleportTo(pullSpot.x, pullSpot.y, pullSpot.z);
                    caster.setDeltaMovement(0, -0.35, 0);
                    caster.fallDistance = 0f;
                    caster.hurtMarked = true;
                }
            }
            if (ctx != null) {
                ctx.vulnerableUntilTick = vulnUntil;
                ctx.occludedTicks = 0;
                ctx.refreshBossBarTitle(now, caster);
            }
        }

        if (ctx != null) {
            int remaining = ctx.liveCoreCount();
            if (ctx.onBreak != null) {
                ctx.onBreak.onCoreBroken(level, ctx, cs, remaining, caster);
            } else if (remaining <= 0) {
                onDomainEnding(level, ctx.domainId);
            }
        }
    }

    // -------------------------------------------------------------------------
    // Othinus nt10_after Fairy Scale Combat Halo (< 0.3f)
    // -------------------------------------------------------------------------

    private static void tickOthinusFairyHalos(ServerLevel level, LevelState state, long now) {
        if (state.trackedOthinus.isEmpty() && state.fairyHalosByCaster.isEmpty()) return;

        for (UUID casterId : new ArrayList<>(state.trackedOthinus)) {
            HumNpc npc = findCaster(level, casterId);
            if (npc == null || !npc.isAlive() || !"othinus".equals(npc.characterId)) {
                removeFairyHalo(level, state, casterId);
                if (npc == null || !npc.isAlive()) state.trackedOthinus.remove(casterId);
                continue;
            }
            boolean fairyCombat = npc.phaseScale() < 0.3f && npc.getTarget() != null && npc.getTarget().isAlive();
            if (!fairyCombat) {
                long idle = state.haloIdleTicks.getOrDefault(casterId, 0L) + 1;
                if (idle > 40) {
                    removeFairyHalo(level, state, casterId);
                    state.haloIdleTicks.remove(casterId);
                } else {
                    state.haloIdleTicks.put(casterId, idle);
                    updateFairyHaloPosition(level, state, npc, now);
                }
                continue;
            }
            state.haloIdleTicks.remove(casterId);
            CoreState halo = state.fairyHalosByCaster.get(casterId);
            if (halo == null) {
                CoreSpec spec = new CoreSpec(
                        ROLE_FAIRY_HALO, "魔神相位光环",
                        npc.position().add(0, -0.1, 0),
                        0.85f, 1.2f, 9999f, null, 0xFFBB33
                );
                halo = new CoreState(npc.getUUID(), npc.getUUID(), spec, FAIRY_HALO_RELAY_RATIO, true);
                state.fairyHalosByCaster.put(casterId, halo);
                spawnCoreEntities(level, state, halo);
            }
            CombatDomainContext ctx = getByCaster(level, casterId);
            if (ctx != null) ctx.setHaloActive(true);
            updateFairyHaloPosition(level, state, npc, now);
        }
    }

    private static void updateFairyHaloPosition(ServerLevel level, LevelState state, HumNpc npc, long now) {
        CoreState halo = state.fairyHalosByCaster.get(npc.getUUID());
        if (halo == null) return;
        Vec3 pos = npc.position().add(0, -0.1, 0);
        halo.position = pos;
        Entity e = halo.entityId == null ? null : level.getEntity(halo.entityId);
        if (e == null && level.hasChunkAt(npc.blockPosition())) {
            spawnCoreEntities(level, state, halo);
            e = halo.entityId == null ? null : level.getEntity(halo.entityId);
        }
        if (e != null) {
            e.setPos(pos.x, pos.y, pos.z);
            e.setDeltaMovement(Vec3.ZERO);
        }
        if (now % 3 == 0) {
            DustParticleOptions gold = new DustParticleOptions(new Vector3f(1.0f, 0.78f, 0.22f), 0.9f);
            for (int i = 0; i < 6; i++) {
                double a = now * 0.22 + i * (Math.PI / 3.0);
                level.sendParticles(gold,
                        npc.getX() + Math.cos(a) * 0.55,
                        npc.getY() + 0.55 + Math.sin(a * 2.0) * 0.22,
                        npc.getZ() + Math.sin(a) * 0.55,
                        1, 0, 0, 0, 0);
            }
        }
    }

    private static void removeFairyHalo(ServerLevel level, LevelState state, UUID casterId) {
        CoreState halo = state.fairyHalosByCaster.remove(casterId);
        if (halo != null) {
            halo.alive = false;
            despawnCoreEntities(level, state, halo);
        }
        CombatDomainContext ctx = getByCaster(level, casterId);
        if (ctx != null) ctx.setHaloActive(false);
    }

    // -------------------------------------------------------------------------
    // Boss-Specific Core Spec Builders
    // -------------------------------------------------------------------------

    static List<CoreSpec> buildOthinusCores(ServerLevel level, BlockPos anchor, BlockPos crosswalk, float dirX, float dirZ) {
        Vec3 lampPos = new Vec3(anchor.getX() + 0.5, findGroundY(level, anchor.getX(), anchor.getZ(), anchor.getY()), anchor.getZ() + 0.5);
        double rx = -dirZ, rz = dirX;
        int oppX = Mth.floor(crosswalk.getX() + rx * 6.0);
        int oppZ = Mth.floor(crosswalk.getZ() + rz * 6.0);
        Vec3 secondPos = new Vec3(oppX + 0.5, findGroundY(level, oppX, oppZ, crosswalk.getY()), oppZ + 0.5);
        return List.of(
                new CoreSpec(ROLE_PHASE_LAMP, "相位路灯锚点 I", lampPos, 1.6f, 2.8f, 48f, Blocks.SEA_LANTERN.defaultBlockState(), 0xAA55FF),
                new CoreSpec(ROLE_PHASE_LAMP, "相位路灯锚点 II", secondPos, 1.6f, 2.8f, 48f, Blocks.SEA_LANTERN.defaultBlockState(), 0xAA55FF)
        );
    }

    static List<CoreSpec> buildPriestCores(ServerLevel level, BlockPos origin, float dirX, float dirZ) {
        double rx = -dirZ, rz = dirX;
        int t1x = Mth.floor(origin.getX() - dirX * 2.5 - rx * 4.5);
        int t1z = Mth.floor(origin.getZ() - dirZ * 2.5 - rz * 4.5);
        int t2x = Mth.floor(origin.getX() - dirX * 2.5 + rx * 4.5);
        int t2z = Mth.floor(origin.getZ() - dirZ * 2.5 + rz * 4.5);
        int px = Mth.floor(origin.getX() + dirX * 1.4);
        int pz = Mth.floor(origin.getZ() + dirZ * 1.4);
        Vec3 tablet1 = new Vec3(t1x + 0.5, findGroundY(level, t1x, t1z, origin.getY()), t1z + 0.5);
        Vec3 tablet2 = new Vec3(t2x + 0.5, findGroundY(level, t2x, t2z, origin.getY()), t2z + 0.5);
        Vec3 pillar = new Vec3(px + 0.5, findGroundY(level, px, pz, origin.getY() + 3), pz + 0.5);
        return List.of(
                new CoreSpec(ROLE_STONE_TABLET, "龙脉石碑核 I", tablet1, 1.6f, 2.5f, 42f, Blocks.CHISELED_TUFF_BRICKS.defaultBlockState(), 0xFF9933),
                new CoreSpec(ROLE_STONE_TABLET, "龙脉石碑核 II", tablet2, 1.6f, 2.5f, 42f, Blocks.CHISELED_TUFF_BRICKS.defaultBlockState(), 0xFF9933),
                new CoreSpec(ROLE_MAIN_PILLAR, "法经主柱", pillar, 1.6f, 2.8f, 64f, Blocks.GILDED_BLACKSTONE.defaultBlockState(), 0xFFD044)
        );
    }

    static List<CoreSpec> buildFiammaCores(ServerLevel level, Vec3 fortressCenter, double radius, Vec3 frontDir) {
        Vec3 f = frontDir.multiply(1, 0, 1);
        if (f.lengthSqr() < 1e-4) f = new Vec3(0, 0, 1);
        else f = f.normalize();
        Vec3 r = new Vec3(-f.z, 0, f.x);
        double lateral = Math.max(5.5, radius * 0.65);
        int p1x = Mth.floor(fortressCenter.x + f.x * 3.5 - r.x * lateral);
        int p1z = Mth.floor(fortressCenter.z + f.z * 3.5 - r.z * lateral);
        int p2x = Mth.floor(fortressCenter.x + f.x * 3.5 + r.x * lateral);
        int p2z = Mth.floor(fortressCenter.z + f.z * 3.5 + r.z * lateral);
        int baseSearchY = Mth.floor(fortressCenter.y) - 6;
        Vec3 pylon1 = new Vec3(p1x + 0.5, findGroundY(level, p1x, p1z, baseSearchY), p1z + 0.5);
        Vec3 pylon2 = new Vec3(p2x + 0.5, findGroundY(level, p2x, p2z, baseSearchY), p2z + 0.5);
        return List.of(
                new CoreSpec(ROLE_STAR_PYLON, "星辰牵引晶塔 I", pylon1, 1.6f, 2.5f, 52f, Blocks.GOLD_BLOCK.defaultBlockState(), 0xFFD740),
                new CoreSpec(ROLE_STAR_PYLON, "星辰牵引晶塔 II", pylon2, 1.6f, 2.5f, 52f, Blocks.GOLD_BLOCK.defaultBlockState(), 0xFFD740)
        );
    }

    static List<CoreSpec> buildAleisterCores(ServerLevel level, BlockPos towerOrigin, int halfSpan) {
        int dist = halfSpan + 3;
        int[][] offsets = {{0, dist}, {-dist, 0}, {dist, 0}};
        List<CoreSpec> list = new ArrayList<>(3);
        String[] names = {"魔术供能节点·南", "魔术供能节点·西", "魔术供能节点·东"};
        for (int i = 0; i < offsets.length; i++) {
            int nx = towerOrigin.getX() + offsets[i][0];
            int nz = towerOrigin.getZ() + offsets[i][1];
            double ny = findGroundY(level, nx, nz, towerOrigin.getY() + 2);
            list.add(new CoreSpec(ROLE_SUPPLY_NODE, names[i],
                    new Vec3(nx + 0.5, ny, nz + 0.5), 1.6f, 2.5f, 45f,
                    Blocks.WAXED_OXIDIZED_COPPER_BULB.defaultBlockState(), 0x33D6FF));
        }
        return list;
    }

    static List<CoreSpec> buildGenericCores(ServerLevel level, Vec3 center, double radius) {
        int count = radius >= 16.0 ? 2 : 1;
        List<CoreSpec> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            double ang = i * Math.PI + Math.PI * 0.25;
            double d = Math.min(7.0, Math.max(4.0, radius * 0.4));
            int cx = Mth.floor(center.x + Math.cos(ang) * d);
            int cz = Mth.floor(center.z + Math.sin(ang) * d);
            double cy = findGroundY(level, cx, cz, Mth.floor(center.y) + 1);
            list.add(new CoreSpec(ROLE_RESONANCE_CORE, "领域共鸣核" + (count > 1 ? (i == 0 ? " I" : " II") : ""),
                    new Vec3(cx + 0.5, cy, cz + 0.5), 1.6f, 2.5f, 46f,
                    Blocks.AMETHYST_BLOCK.defaultBlockState(), 0xCC66FF));
        }
        return list;
    }

    // -------------------------------------------------------------------------
    // Forge Event Bus Hooks (zero edits needed in BioHum.java)
    // -------------------------------------------------------------------------

    private static boolean isPlayerOrCompanion(ServerLevel level, UUID entityId) {
        if (entityId == null) return false;
        Entity e = level.getEntity(entityId);
        return e instanceof Player || (e instanceof HumNpc hum && hum.owner() != null);
    }

    private static boolean isAllowedCoreAttacker(ServerLevel level, Entity attacker) {
        if (attacker == null) return false;
        if (attacker instanceof Player) return true;
        if (attacker instanceof OwnableEntity own && own.getOwner() instanceof Player) return true;
        if (attacker instanceof HumNpc hum && hum.owner() != null) return true;
        if (attacker instanceof FlameFamiliar f && isPlayerOrCompanion(level, f.creator)) return true;
        if (attacker instanceof RuneAnchor r && isPlayerOrCompanion(level, r.creator)) return true;
        if (attacker instanceof Construct c && isPlayerOrCompanion(level, c.creatorId())) return true;
        return false;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (isCoreEntity(event.getTarget())) {
            event.setCancellationResult(InteractionResult.PASS);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity entity = event.getEntity();
        if (!(entity.level() instanceof ServerLevel level)) return;
        LevelState state = BY_LEVEL.get(level);
        if (state == null) return;

        CoreState core = state.coreByEntityId.get(entity.getUUID());
        if (core != null) {
            handleCoreDamage(level, state, core, event);
        }
        // Note: vulnerableDamageMultiplier(npc) (1.25f) is applied in Abilities.incoming(...)
        // to avoid double-multiplying LivingIncomingDamageEvent amount.
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (!(entity.level() instanceof ServerLevel level)) return;
        LevelState state = BY_LEVEL.get(level);
        if (state == null) return;

        CoreState core = state.coreByEntityId.get(entity.getUUID());
        if (core != null) {
            event.setCanceled(true);
            return;
        }
        if (entity instanceof HumNpc npc) {
            removeFairyHalo(level, state, npc.getUUID());
            state.trackedOthinus.remove(npc.getUUID());
            onCasterDomainsEnding(level, npc.getUUID());
        }
    }

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Entity entity = event.getEntity();
        if (entity.getTags().contains(CORE_TAG)) {
            LevelState state = levelState(level);
            if (!state.coreByEntityId.containsKey(entity.getUUID())
                    && !state.displayToCoreEntity.containsKey(entity.getUUID())) {
                state.pendingOrphanSweep.add(entity.getUUID());
            }
            return;
        }
        if (entity instanceof HumNpc npc && "othinus".equals(npc.characterId)) {
            levelState(level).trackedOthinus.add(npc.getUUID());
        }
    }

    @SubscribeEvent
    public static void onEntityLeave(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Entity entity = event.getEntity();
        LevelState state = BY_LEVEL.get(level);
        if (state == null) return;
        if (entity instanceof HumNpc npc) {
            removeFairyHalo(level, state, npc.getUUID());
            if (!npc.isAlive()) {
                state.trackedOthinus.remove(npc.getUUID());
                onCasterDomainsEnding(level, npc.getUUID());
            }
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        LevelState state = BY_LEVEL.remove(level);
        if (state == null) return;
        for (CombatDomainContext ctx : new ArrayList<>(state.byDomain.values())) {
            ctx.teardown(level, state);
        }
        state.byDomain.clear();
        state.casterToDomain.clear();
        for (UUID casterId : new ArrayList<>(state.fairyHalosByCaster.keySet())) {
            removeFairyHalo(level, state, casterId);
        }
        state.trackedOthinus.clear();
        state.haloIdleTicks.clear();
        state.pendingOrphanSweep.clear();
        state.relayCooldowns.clear();
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        for (Map.Entry<ServerLevel, LevelState> entry : new ArrayList<>(BY_LEVEL.entrySet())) {
            ServerLevel level = entry.getKey();
            LevelState state = entry.getValue();
            for (CombatDomainContext ctx : new ArrayList<>(state.byDomain.values())) {
                ctx.teardown(level, state);
            }
            state.byDomain.clear();
            state.casterToDomain.clear();
            for (UUID casterId : new ArrayList<>(state.fairyHalosByCaster.keySet())) {
                removeFairyHalo(level, state, casterId);
            }
            state.trackedOthinus.clear();
            state.relayCooldowns.clear();
        }
        BY_LEVEL.clear();
    }

    // -------------------------------------------------------------------------
    // Geometry & Visual Helpers (server-safe only)
    // -------------------------------------------------------------------------

    private static LevelState levelState(ServerLevel level) {
        return BY_LEVEL.computeIfAbsent(level, k -> new LevelState());
    }

    private static HumNpc findCaster(ServerLevel level, UUID casterId) {
        if (casterId == null) return null;
        return level.getEntity(casterId) instanceof HumNpc npc ? npc : null;
    }

    private static ServerPlayer nearestPlayer(ServerLevel level, Vec3 pos, double maxDist) {
        double best = maxDist * maxDist;
        ServerPlayer found = null;
        for (ServerPlayer sp : level.players()) {
            if (sp.isSpectator()) continue;
            double d = sp.position().distanceToSqr(pos);
            if (d <= best) {
                best = d;
                found = sp;
            }
        }
        return found;
    }

    private static ServerPlayer nearestPlayerFrom(Set<ServerPlayer> players, Vec3 pos) {
        double best = Double.MAX_VALUE;
        ServerPlayer found = null;
        for (ServerPlayer sp : players) {
            if (sp.isSpectator()) continue;
            double d = sp.position().distanceToSqr(pos);
            if (d < best) {
                best = d;
                found = sp;
            }
        }
        return found;
    }

    private static boolean hasClearLos(ServerLevel level, LivingEntity from, LivingEntity to) {
        Vec3 a = from.getEyePosition();
        Vec3 b = to.getBoundingBox().getCenter();
        return CloseCombat.terrainSurface(level, a, b).block() == null;
    }

    private static Vec3 findOpenSightlineSpot(ServerLevel level, HumNpc npc, CombatDomainContext ctx, LivingEntity target) {
        Vec3 anchor = ctx.stageAnchor;
        if (isOpenSpot(level, npc, anchor) && (target == null || hasLosFromPoint(level, anchor, target))) {
            return anchor;
        }
        if (target != null) {
            Vec3 toTarget = target.position().subtract(anchor).multiply(1, 0, 1);
            Vec3 dir = toTarget.lengthSqr() > 1e-4 ? toTarget.normalize() : new Vec3(0, 0, 1);
            Vec3 side = new Vec3(-dir.z, 0, dir.x);
            double[] forwardOffsets = {0.0, 3.0, 5.5, 8.0};
            double[] lateralOffsets = {0.0, -3.0, 3.0, -5.5, 5.5};
            for (double f : forwardOffsets) {
                for (double l : lateralOffsets) {
                    Vec3 probe = anchor.add(dir.scale(f)).add(side.scale(l));
                    double gy = findGroundY(level, Mth.floor(probe.x), Mth.floor(probe.z), Mth.floor(Math.max(anchor.y, target.getY())) + 2);
                    Vec3 cand = new Vec3(Mth.floor(probe.x) + 0.5, gy, Mth.floor(probe.z) + 0.5);
                    if (isOpenSpot(level, npc, cand) && hasLosFromPoint(level, cand, target)) {
                        return cand;
                    }
                }
            }
        }
        return findGroundNear(level, anchor, npc);
    }

    private static boolean hasLosFromPoint(ServerLevel level, Vec3 fromFeet, LivingEntity target) {
        Vec3 eye = fromFeet.add(0, 1.5, 0);
        Vec3 to = target.getBoundingBox().getCenter();
        return CloseCombat.terrainSurface(level, eye, to).block() == null;
    }

    private static boolean isOpenSpot(ServerLevel level, HumNpc npc, Vec3 feet) {
        BlockPos p = BlockPos.containing(feet);
        if (!WorldEffects.inWorld(level, p)) return false;
        AABB box = new AABB(feet.x - 0.35, feet.y, feet.z - 0.35, feet.x + 0.35, feet.y + 1.85, feet.z + 0.35);
        return level.noCollision(npc, box) && level.getFluidState(p).isEmpty();
    }

    static Vec3 findGroundNear(ServerLevel level, Vec3 around, Entity entity) {
        BlockPos base = BlockPos.containing(around);
        for (int r = 0; r <= 4; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (r > 0 && Math.abs(dx) != r && Math.abs(dz) != r) continue;
                    int wx = base.getX() + dx;
                    int wz = base.getZ() + dz;
                    double gy = findGroundY(level, wx, wz, base.getY() + 2);
                    Vec3 cand = new Vec3(wx + 0.5, gy, wz + 0.5);
                    BlockPos p = BlockPos.containing(cand);
                    if (!WorldEffects.inWorld(level, p)) continue;
                    AABB box = new AABB(cand.x - 0.35, cand.y, cand.z - 0.35, cand.x + 0.35, cand.y + 1.85, cand.z + 0.35);
                    if (level.noCollision(entity, box) && level.getFluidState(p).isEmpty()) {
                        return cand;
                    }
                }
            }
        }
        return around;
    }

    static double findGroundY(ServerLevel level, int x, int z, int startY) {
        int minY = level.getMinBuildHeight() + 1;
        int maxY = level.getMaxBuildHeight() - 3;
        int sy = Mth.clamp(startY, minY, maxY);
        for (int y = sy; y >= Math.max(minY, sy - 28); y--) {
            BlockPos floor = new BlockPos(x, y - 1, z);
            BlockPos air = new BlockPos(x, y, z);
            if (!level.hasChunkAt(floor)) return sy;
            BlockState fs = level.getBlockState(floor);
            BlockState as = level.getBlockState(air);
            boolean airClear = (as.isAir() || as.getCollisionShape(level, air).isEmpty()) && as.getFluidState().isEmpty();
            // Stop above fluid surfaces (water/lava) so cores & casters never sink to the seabed
            if (!fs.getFluidState().isEmpty() && airClear) {
                return y;
            }
            if (!fs.isAir() && !fs.getCollisionShape(level, floor).isEmpty() && airClear) {
                return y;
            }
        }
        return sy;
    }

    private static Vector3f rgbToVec(int rgb) {
        float r = ((rgb >> 16) & 0xFF) / 255f;
        float g = ((rgb >> 8) & 0xFF) / 255f;
        float b = (rgb & 0xFF) / 255f;
        return new Vector3f(r, g, b);
    }

    static void emitBeamParticles(ServerLevel level, Vec3 from, Vec3 to, ParticleOptions particle, int steps) {
        int n = Math.max(2, steps);
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n;
            double x = Mth.lerp(t, from.x, to.x);
            double y = Mth.lerp(t, from.y, to.y);
            double z = Mth.lerp(t, from.z, to.z);
            level.sendParticles(particle, x, y, z, 1, 0, 0, 0, 0);
        }
    }
}
