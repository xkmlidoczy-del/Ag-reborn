package cn.academy.biohum;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Independent, recoverable server-authoritative encounter domains for Magic Gods:
 * 1. Othinus local encounter phase domain (24-block radius, 15s duration, 90s cooldown,
 *    zero global time/weather mutation, preserves anchor lamppost & anchor exit lane,
 *    rewrites street into staggered platforms + corner occlusion + detour + facade aperture + gravity zone).
 * 2. High Priest tectonic ridge domain (shared TectonicRidgeField heightfield driving real
 *    stratified collision blocks & smooth dip-slope slabs + identical client triangle mesh).
 */
public final class EncounterDomainManager extends SavedData {
    private static final Factory<EncounterDomainManager> FACTORY =
            new Factory<>(EncounterDomainManager::new, EncounterDomainManager::read);
    private static final String DATA_NAME = "acabiohum_encounter_domains";
    private static final int EDITS_PER_TICK = 480;
    private static final int SET_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    public static final String KIND_OTHINUS = "othinus_phase";
    public static final String KIND_PRIEST = "priest_ridge";

    public static final int OTHINUS_RADIUS = 24;
    public static final int OTHINUS_DURATION = 300; // 15s
    public static final int OTHINUS_WINDUP = 26;    // 1.3s
    public static final int OTHINUS_TAKEOVER_END = 66;  // +2.0s
    public static final int OTHINUS_REWRITE_END = 146;  // +4.0s
    public static final int OTHINUS_CLIMAX_END = 226;   // +4.0s
    public static final int OTHINUS_COOLDOWN = 1800;    // 90s

    public static final int PRIEST_DURATION = 260;  // 13s
    public static final int PRIEST_GROWTH_TICKS = 44;

    private record Lease(BlockState original, BlockState applied, UUID owner) {}
    private record PendingEdit(BlockPos pos, BlockState target, double sortKey) {}

    public static final class DomainInstance {
        public final UUID id;
        public final String kind;
        public final UUID casterId;
        public final UUID issuerId;
        public final BlockPos origin;
        public final BlockPos anchor;
        public final float dirX, dirZ;
        public final int radius;
        public final long started;
        public final int duration;
        public boolean restoring;
        public long restoreStarted;
        public boolean planBuilt;
        public int lastWaveBucket = -1;
        public final List<PendingEdit> pending = new ArrayList<>();
        public final List<BlockPos> restoreQueue = new ArrayList<>();

        public DomainInstance(UUID id, String kind, UUID casterId, UUID issuerId,
                              BlockPos origin, BlockPos anchor, float dirX, float dirZ,
                              int radius, long started, int duration) {
            this.id = id;
            this.kind = kind;
            this.casterId = casterId;
            this.issuerId = issuerId;
            this.origin = origin;
            this.anchor = anchor;
            double len = Math.hypot(dirX, dirZ);
            this.dirX = len < 1e-4 ? 1f : (float) (dirX / len);
            this.dirZ = len < 1e-4 ? 0f : (float) (dirZ / len);
            this.radius = radius;
            this.started = started;
            this.duration = duration;
        }

        public Payloads.DomainState toPayload(boolean glowEnabled) {
            return new Payloads.DomainState(id, kind, origin, anchor, dirX, dirZ, radius,
                    started, duration, restoring, restoreStarted, glowEnabled);
        }
    }

    private final Map<UUID, DomainInstance> domains = new LinkedHashMap<>();
    private final Map<Long, LinkedHashMap<BlockPos, Lease>> leasesByChunk = new HashMap<>();
    private final Map<Long, Set<BlockPos>> playerExemptByChunk = new HashMap<>();
    private final Set<BlockPos> suppressDrops = new HashSet<>();
    private final Map<UUID, Long> cooldowns = new HashMap<>();
    private final Map<UUID, Map<UUID, Payloads.DomainState>> synced = new HashMap<>();
    private boolean glowEnabled = true;
    private boolean changing = false;

    public static EncounterDomainManager get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, DATA_NAME);
    }

    public boolean isGlowEnabled() { return glowEnabled; }

    public void setGlowEnabled(ServerLevel level, boolean enabled) {
        this.glowEnabled = enabled;
        setDirty();
        syncPlayers(level, true);
    }

    public boolean hasActiveDomain(String kind) {
        return domains.values().stream().anyMatch(d -> d.kind.equals(kind) && !d.restoring);
    }

    public int activeCount() { return domains.size(); }

    public int leasedBlockCount() {
        return leasesByChunk.values().stream().mapToInt(Map::size).sum();
    }

    public boolean canCastOthinus(ServerLevel level, HumNpc npc, boolean ignoreCooldown) {
        if (!npc.characterId.equals("othinus") || !npc.phaseId().equals("nt09_magic_god")) return false;
        if (!ignoreCooldown && cooldowns.getOrDefault(npc.getUUID(), 0L) > level.getGameTime()) return false;
        return domains.values().stream().noneMatch(d -> d.casterId.equals(npc.getUUID()) && !d.restoring);
    }

    public DomainInstance startOthinusDomain(ServerLevel level, UUID casterId, UUID issuerId,
                                             BlockPos origin, BlockPos anchor, Vec3 forward) {
        long now = level.getGameTime();
        // Cancel any prior domain by same caster
        for (var d : domains.values()) {
            if (d.casterId.equals(casterId) && !d.restoring) beginRestore(level, d, now);
        }
        float dx = (float) forward.x, dz = (float) forward.z;
        if (Math.hypot(dx, dz) < 1e-4) { dx = 0f; dz = 1f; }
        var domain = new DomainInstance(UUID.randomUUID(), KIND_OTHINUS, casterId, issuerId,
                origin.immutable(), anchor.immutable(), dx, dz, OTHINUS_RADIUS, now, OTHINUS_DURATION);
        domains.put(domain.id, domain);
        cooldowns.put(casterId, now + OTHINUS_COOLDOWN);
        level.playSound(null, origin, SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 1.4f, 0.55f);
        setDirty();
        syncPlayers(level, true);
        return domain;
    }

    public DomainInstance startPriestRidge(ServerLevel level, UUID casterId, UUID issuerId,
                                           BlockPos origin, Vec3 ridgeForward) {
        long now = level.getGameTime();
        for (var d : domains.values()) {
            if (d.casterId.equals(casterId) && !d.restoring) beginRestore(level, d, now);
        }
        float dx = (float) ridgeForward.x, dz = (float) ridgeForward.z;
        if (Math.hypot(dx, dz) < 1e-4) { dx = 1f; dz = 0f; }
        var domain = new DomainInstance(UUID.randomUUID(), KIND_PRIEST, casterId, issuerId,
                origin.immutable(), origin.immutable(), dx, dz, 22, now, PRIEST_DURATION);
        domains.put(domain.id, domain);
        level.playSound(null, origin, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 1.3f, 0.45f);
        setDirty();
        syncPlayers(level, true);
        return domain;
    }

    /** Interrupt or dispel an active domain (Imagine Breaker contact, caster death, or command). */
    public int dispelNear(ServerLevel level, Vec3 pos, double radius) {
        long now = level.getGameTime();
        int count = 0;
        for (var d : domains.values()) {
            if (d.restoring) continue;
            Vec3 center = Vec3.atCenterOf(d.anchor);
            if (center.distanceToSqr(pos) <= radius * radius
                    || Vec3.atCenterOf(d.origin).distanceToSqr(pos) <= radius * radius) {
                beginRestore(level, d, now);
                level.playSound(null, BlockPos.containing(pos), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.5f, 0.72f);
                count++;
            }
        }
        if (count > 0) syncPlayers(level, true);
        return count;
    }

    public int dispelAll(ServerLevel level) {
        long now = level.getGameTime();
        int count = 0;
        for (var d : domains.values()) {
            if (!d.restoring) {
                beginRestore(level, d, now);
                count++;
            }
        }
        if (count > 0) syncPlayers(level, true);
        return count;
    }

    public boolean interruptCasterWindup(ServerLevel level, UUID casterId) {
        long now = level.getGameTime();
        boolean interrupted = false;
        for (var d : domains.values()) {
            if (!d.restoring && d.casterId.equals(casterId)
                    && d.kind.equals(KIND_OTHINUS) && (now - d.started) < OTHINUS_WINDUP) {
                beginRestore(level, d, now);
                interrupted = true;
            }
        }
        if (interrupted) syncPlayers(level, true);
        return interrupted;
    }

    private void beginRestore(ServerLevel level, DomainInstance d, long now) {
        if (d.restoring) return;
        d.restoring = true;
        d.restoreStarted = now;
        d.pending.clear();
        d.restoreQueue.clear();
        // Collect all leased positions owned by this domain, sorted outward from anchor
        Vec3 anchorVec = Vec3.atCenterOf(d.anchor);
        for (var chunkMap : leasesByChunk.values()) {
            for (var entry : chunkMap.entrySet()) {
                if (entry.getValue().owner.equals(d.id)) {
                    d.restoreQueue.add(entry.getKey());
                }
            }
        }
        // Sort ascending by distance from anchor: anchor street reconnects first, distant facade last!
        d.restoreQueue.sort(Comparator.comparingDouble(p -> Vec3.atCenterOf(p).distanceToSqr(anchorVec)));
        setDirty();
    }

    public static void tick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level) {
            get(level).advance(level);
        }
    }

    private void advance(ServerLevel level) {
        if (domains.isEmpty()) return;
        long now = level.getGameTime();
        suppressDrops.clear();
        int budget = EDITS_PER_TICK;

        var iter = domains.values().iterator();
        while (iter.hasNext()) {
            var d = iter.next();
            long age = now - d.started;

            // Check caster death if caster entity exists in loaded chunks
            if (!d.restoring && d.casterId != null && level.getChunkSource().hasChunk(d.origin.getX() >> 4, d.origin.getZ() >> 4)) {
                var entity = level.getEntity(d.casterId);
                if (entity instanceof LivingEntity living && !living.isAlive()) {
                    beginRestore(level, d, now);
                }
            }

            // Auto-trigger Imagine Breaker contact if Touma is within 4.5 blocks of anchor during Othinus domain
            if (!d.restoring && d.kind.equals(KIND_OTHINUS) && age > 10 && now % 5 == 0) {
                var box = new AABB(d.anchor).inflate(4.5, 3.0, 4.5);
                boolean breakerPresent = !level.getEntitiesOfClass(HumNpc.class, box,
                        n -> n.isAlive() && n.characterId.equals("touma")
                                && (n.technique().equals("imagine_breaker") || n.guardUntil > now)).isEmpty();
                if (breakerPresent) {
                    beginRestore(level, d, now);
                }
            }

            // Duration expiry triggers restoration
            if (!d.restoring && age >= (d.kind.equals(KIND_OTHINUS) ? OTHINUS_CLIMAX_END : d.duration - 40)) {
                beginRestore(level, d, now);
            }

            if (d.restoring) {
                budget = stepRestore(level, d, budget);
                if (d.restoreQueue.isEmpty() && !hasRemainingLeases(d.id) && (now - d.restoreStarted) >= 24) {
                    iter.remove();
                    setDirty();
                }
            } else if (d.kind.equals(KIND_OTHINUS)) {
                budget = stepOthinus(level, d, age, budget);
            } else if (d.kind.equals(KIND_PRIEST)) {
                budget = stepPriest(level, d, age, budget);
            }
        }

        if (now % 10 == 0) {
            syncPlayers(level, false);
        }
    }

    /**
     * Othinus 5-beat server-authoritative spatial rewrite:
     * - Windup (0..26t): no block edits yet, players can read cues & interrupt.
     * - Takeover (26..66t) + Rewrite (66..146t): edits apply strictly behind the sweeping oblique wavefront!
     * - Climax (146..226t): directional low-gravity anomaly sub-zone alters player fall/jump physics!
     */
    private int stepOthinus(ServerLevel level, DomainInstance d, long age, int budget) {
        if (age < OTHINUS_WINDUP) return budget;

        if (!d.planBuilt) {
            buildOthinusPlan(level, d);
            d.planBuilt = true;
            setDirty();
        }

        // Compute sweeping oblique wavefront distance from -24 to +24 across ticks 26..100
        double sweepT = Mth.clamp((age - OTHINUS_WINDUP) / 56.0, 0.0, 1.0);
        double wavefrontDist = Mth.lerp(sweepT, -d.radius - 1.0, d.radius + 4.0);

        int applied = 0;
        var it = d.pending.iterator();
        while (it.hasNext() && budget > 0 && applied < 260) {
            var edit = it.next();
            if (edit.sortKey > wavefrontDist) break; // sorted by oblique wavefront projection!
            if (!level.hasChunkAt(edit.pos)) {
                continue;
            }
            applyBlock(level, d, edit.pos, edit.target);
            it.remove();
            budget--;
            applied++;
        }

        // Beat 4 (Climax): Directional low-gravity anomaly zone (distinct falling behavior inside vs outside)
        if (age >= OTHINUS_REWRITE_END && age <= OTHINUS_CLIMAX_END) {
            double rx = -d.dirZ, rz = d.dirX;
            Vec3 anomalyCenter = Vec3.atCenterOf(d.origin).add(d.dirX * 5.0 + rx * 4.5, 2.0, d.dirZ * 5.0 + rz * 4.5);
            double anomalyR = 10.5;
            var box = new AABB(anomalyCenter, anomalyCenter).inflate(anomalyR, 9.0, anomalyR);
            for (var entity : level.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) {
                double distSqr = entity.position().subtract(anomalyCenter).horizontalDistanceSqr();
                if (distSqr <= anomalyR * anomalyR) {
                    Vec3 vel = entity.getDeltaMovement();
                    // Distinct buoyant low-gravity fall + subtle unified oblique drift
                    if (!entity.onGround() && vel.y < -0.06) {
                        entity.setDeltaMovement(vel.x * 0.96 - d.dirX * 0.015, Math.max(vel.y * 0.62, -0.14), vel.z * 0.96 - d.dirZ * 0.015);
                        entity.fallDistance = 0f;
                        entity.hurtMarked = true;
                    }
                }
            }
        }
        return budget;
    }

    /**
     * Constructs the spatial rewrite plan for Othinus's 24-block encounter street:
     * 1. Preserves anchor lamppost column (anchorPos +/- 1.5) and open anchor exit lane.
     * 2. Splits street into staggered elevation platforms:
     *    - Elevated phase terrace/overpass (+2..+3 blocks) with real stair ramps & stepped curb ledges.
     *    - Sunken low-road bypass trench (-1..-2 blocks) with real floor & step-out stairs.
     * 3. Creates a solid corner sightline-occluding phase monolith wall turning a direct corner into a detour.
     * 4. Carves a framed deep window aperture on the opposite facade opening onto the alternate phase skyline.
     */
    private void buildOthinusPlan(ServerLevel level, DomainInstance d) {
        d.pending.clear();
        double fx = d.dirX, fz = d.dirZ;
        double rx = -fz, rz = fx;
        int ox = d.origin.getX(), oy = d.origin.getY(), oz = d.origin.getZ();
        int ax = d.anchor.getX(), az = d.anchor.getZ();

        BlockState darkTerrace = Blocks.DEEPSLATE_TILES.defaultBlockState();
        BlockState terraceTrim = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
        BlockState terraceSlab = Blocks.DEEPSLATE_TILE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
        BlockState faultWall = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        BlockState faultCap = Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState();
        BlockState lowFloor = Blocks.CRACKED_DEEPSLATE_TILES.defaultBlockState();
        BlockState apertureFrame = Blocks.OBSIDIAN.defaultBlockState();

        for (int dx = -d.radius; dx <= d.radius; dx++) {
            for (int dz = -d.radius; dz <= d.radius; dz++) {
                if (dx * dx + dz * dz > d.radius * d.radius) continue;
                int wx = ox + dx, wz = oz + dz;
                // Local street coordinates: s along forward, l along right
                double s = dx * fx + dz * fz;
                double l = dx * rx + dz * rz;

                // Protect anchor lamppost & its immediate 2-block halo + continuous anchor lane (l in [-2.4, +1.8] near anchor)
                double anchorDist = Math.hypot(wx - ax, wz - az);
                if (anchorDist < 2.15) continue;
                boolean inAnchorLane = Math.abs(l + 0.5) <= 1.85 && s >= -14.0 && s <= 14.0;
                if (inAnchorLane) continue;

                // Oblique wavefront projection key (so boundary slices diagonally across lamppost -> building!)
                double waveKey = s * 0.88 + l * 0.48;

                // A) Elevated Staggered Overpass Platform (right-forward sector: l in [3.2, 10.2], s in [-7.5, 9.5])
                if (l >= 3.0 && l <= 10.2 && s >= -8.0 && s <= 10.0) {
                    int targetY;
                    boolean isRamp = (s < -4.5 || s > 6.5);
                    if (s >= -7.8 && s < -6.2) targetY = oy + 1;
                    else if (s >= -6.2 && s < -4.5) targetY = oy + 2;
                    else if (s > 6.5 && s <= 8.2) targetY = oy + 2;
                    else if (s > 8.2 && s <= 9.8) targetY = oy + 1;
                    else targetY = oy + 3; // full 3-block elevated vantage platform

                    // Thick solid cross-section support down to street level (never paper-thin!)
                    for (int y = oy; y < targetY; y++) {
                        boolean edge = (l < 3.9 || l > 9.3 || s < -7.0 || s > 9.0);
                        d.pending.add(new PendingEdit(new BlockPos(wx, y, wz), edge ? faultWall : darkTerrace, waveKey + y * 0.05));
                    }
                    // Top walking surface (slab transition on ramp ends for smooth walking)
                    BlockState topState = (isRamp && ((int) Math.floor(Math.abs(s)) % 2 == 1))
                            ? terraceSlab
                            : ((l < 3.9 || l > 9.3) ? terraceTrim : darkTerrace);
                    d.pending.add(new PendingEdit(new BlockPos(wx, targetY, wz), topState, waveKey + 0.2));
                    // Ensure headroom above the platform
                    for (int y = targetY + 1; y <= targetY + 3; y++) {
                        BlockPos head = new BlockPos(wx, y, wz);
                        if (level.hasChunkAt(head) && !level.getBlockState(head).isAir()) {
                            d.pending.add(new PendingEdit(head, Blocks.AIR.defaultBlockState(), waveKey + 0.3));
                        }
                    }
                }

                // B) Sunken Low-Road Bypass Trench (left sector: l in [-9.2, -3.2], s in [-8.5, 9.5])
                if (l >= -9.2 && l <= -3.2 && s >= -8.5 && s <= 9.5) {
                    int depth = (s < -6.2 || s > 7.2) ? 1 : 2;
                    int floorY = oy - depth;
                    // Solid new sunken road bed
                    d.pending.add(new PendingEdit(new BlockPos(wx, floorY - 1, wz), lowFloor, waveKey));
                    // Carve out sunken passage so player genuinely descends into the low road
                    for (int y = floorY; y <= oy + 1; y++) {
                        d.pending.add(new PendingEdit(new BlockPos(wx, y, wz), Blocks.AIR.defaultBlockState(), waveKey + 0.1));
                    }
                    // Thick retaining fault-curb along outer trench lip
                    if (l <= -8.3 && s >= -6.0 && s <= 7.0) {
                        for (int y = oy; y <= oy + 2; y++) {
                            d.pending.add(new PendingEdit(new BlockPos(wx, y, wz), y == oy + 2 ? faultCap : faultWall, waveKey + 0.15));
                        }
                    }
                }

                // C) Corner Sightline-Occluding Monolith & Side-Lane Detour Wall
                // Blocks direct sightline at corner (s in [1.5, 4.5], l in [-3.0, -1.9] and [1.9, 3.2])
                if (s >= 2.0 && s <= 5.2 && l >= 1.9 && l <= 3.1) {
                    for (int y = oy; y <= oy + 5; y++) {
                        BlockState wallState = (y == oy + 5) ? faultCap : ((y - oy) % 2 == 0 ? faultWall : terraceTrim);
                        d.pending.add(new PendingEdit(new BlockPos(wx, y, wz), wallState, waveKey + 0.08 * (y - oy)));
                    }
                }

                // D) Opposite Building Deep Parallax Window Aperture (carves recessed opening in facade at s in [11, 16])
                if (s >= 10.5 && s <= 15.5 && l >= -3.5 && l <= 3.5) {
                    for (int y = oy + 2; y <= oy + 6; y++) {
                        BlockPos p = new BlockPos(wx, y, wz);
                        if (!level.hasChunkAt(p)) continue;
                        BlockState cur = level.getBlockState(p);
                        if (cur.isAir()) continue;
                        boolean frame = (y == oy + 2 || y == oy + 6 || l < -2.4 || l > 2.4);
                        d.pending.add(new PendingEdit(p, frame ? apertureFrame : Blocks.AIR.defaultBlockState(), waveKey + 0.25));
                    }
                }
            }
        }
        d.pending.sort(Comparator.comparingDouble(PendingEdit::sortKey));
    }

    /**
     * High Priest shared-heightfield tectonic ridge step:
     * Uses the exact same TectonicRidgeField.sampleLocal() as the client triangle mesh
     * to build real stratified solid collision blocks + walkable dip-slope slabs!
     */
    private int stepPriest(ServerLevel level, DomainInstance d, long age, int budget) {
        double progress = Mth.clamp(age / (double) PRIEST_GROWTH_TICKS, 0.0, 1.0);
        int waveBucket = (int) Math.floor(progress * 8.0);
        if (waveBucket > d.lastWaveBucket) {
            d.lastWaveBucket = waveBucket;
            enqueuePriestStage(level, d, progress);
        }

        int applied = 0;
        var it = d.pending.iterator();
        while (it.hasNext() && budget > 0 && applied < 320) {
            var edit = it.next();
            if (!level.hasChunkAt(edit.pos)) continue;
            applyBlock(level, d, edit.pos, edit.target);
            it.remove();
            budget--;
            applied++;
        }
        return budget;
    }

    private void enqueuePriestStage(ServerLevel level, DomainInstance d, double progress) {
        var field = new TectonicRidgeField(d.origin.getX() + 0.5, d.origin.getY(), d.origin.getZ() + 0.5, d.dirX, d.dirZ);
        int ox = d.origin.getX(), oy = d.origin.getY(), oz = d.origin.getZ();

        BlockState basal = Blocks.COBBLED_DEEPSLATE.defaultBlockState();
        BlockState shale = Blocks.TUFF.defaultBlockState();
        BlockState midRock = Blocks.ANDESITE.defaultBlockState();
        BlockState scarp = Blocks.DEEPSLATE.defaultBlockState();
        BlockState crest = Blocks.STONE.defaultBlockState();
        BlockState dipSlab = Blocks.ANDESITE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
        BlockState basalSlab = Blocks.COBBLED_DEEPSLATE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);

        for (int dx = -20; dx <= 20; dx++) {
            for (int dz = -20; dz <= 20; dz++) {
                int wx = ox + dx, wz = oz + dz;
                var sample = field.sampleWorld(wx + 0.5, wz + 0.5, progress);
                if (sample.height() < 0.42) continue;

                int fullBlocks = (int) Math.floor(sample.height());
                double frac = sample.height() - fullBlocks;
                double sLocal = field.toLocalS(wx + 0.5, wz + 0.5);

                for (int y = 0; y < fullBlocks; y++) {
                    BlockPos pos = new BlockPos(wx, oy + y, wz);
                    if (!level.hasChunkAt(pos)) continue;
                    BlockState state;
                    if (sample.faultScarp()) {
                        state = (y % 2 == 0) ? scarp : Blocks.BLACKSTONE.defaultBlockState();
                    } else if (y < 2) {
                        state = basal;
                    } else if (y < 4) {
                        state = shale;
                    } else if (y < 6) {
                        state = midRock;
                    } else {
                        state = crest;
                    }
                    if (!level.getBlockState(pos).equals(state)) {
                        d.pending.add(new PendingEdit(pos, state, sLocal + y * 0.1));
                    }
                }
                // Walkable half-slab cap on gentle dip slopes so players climb smoothly to the summit
                if (frac >= 0.35 && !sample.faultScarp()) {
                    BlockPos capPos = new BlockPos(wx, oy + fullBlocks, wz);
                    if (level.hasChunkAt(capPos)) {
                        BlockState slab = fullBlocks < 2 ? basalSlab : dipSlab;
                        if (!level.getBlockState(capPos).equals(slab)) {
                            d.pending.add(new PendingEdit(capPos, slab, sLocal + fullBlocks * 0.1 + 0.05));
                        }
                    }
                }
            }
        }
        d.pending.sort(Comparator.comparingDouble(PendingEdit::sortKey));
    }

    private int stepRestore(ServerLevel level, DomainInstance d, int budget) {
        int restored = 0;
        var it = d.restoreQueue.iterator();
        while (it.hasNext() && budget > 0 && restored < 280) {
            BlockPos pos = it.next();
            if (!level.hasChunkAt(pos)) continue;
            long key = ChunkPos.asLong(pos);
            var chunkLeases = leasesByChunk.get(key);
            if (chunkLeases != null) {
                var lease = chunkLeases.get(pos);
                if (lease != null && lease.owner.equals(d.id)) {
                    var exempt = playerExemptByChunk.get(key);
                    if ((exempt == null || !exempt.contains(pos))
                            && level.getBlockState(pos).equals(lease.applied)) {
                        changing = true;
                        try {
                            level.setBlock(pos, lease.original, SET_FLAGS);
                        } finally {
                            changing = false;
                        }
                    }
                    chunkLeases.remove(pos);
                    if (chunkLeases.isEmpty()) leasesByChunk.remove(key);
                }
            }
            it.remove();
            budget--;
            restored++;
            setDirty();
        }
        return budget;
    }

    private boolean hasRemainingLeases(UUID domainId) {
        for (var chunk : leasesByChunk.values()) {
            for (var lease : chunk.values()) {
                if (lease.owner.equals(domainId)) return true;
            }
        }
        return false;
    }

    private boolean applyBlock(ServerLevel level, DomainInstance d, BlockPos pos, BlockState target) {
        if (!WorldEffects.inWorld(level, pos)) return false;
        long key = ChunkPos.asLong(pos);
        var exempt = playerExemptByChunk.get(key);
        if (exempt != null && exempt.contains(pos)) return false;

        var actual = level.getBlockState(pos);
        if (actual.equals(target) || actual.hasBlockEntity() || target.hasBlockEntity()) return false;
        if (actual.getDestroySpeed(level, pos) < 0) return false;

        var chunkLeases = leasesByChunk.get(key);
        var prev = chunkLeases == null ? null : chunkLeases.get(pos);
        // Never steal a lease owned by a different active domain
        if (prev != null && !prev.owner.equals(d.id) && domains.containsKey(prev.owner)) return false;
        if (prev != null && !actual.equals(prev.applied)) {
            markPlayerExempt(key, pos);
            return false;
        }

        var source = new WorldEffects.Source(d.casterId, d.issuerId, d.kind);
        var interactor = WorldEffects.interactor(level, source, pos);
        if (interactor == null) return false;

        var snapshot = target.isAir() ? null : BlockSnapshot.create(level.dimension(), level, pos);
        changing = true;
        try {
            if (!actual.isAir() && NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, actual, interactor)).isCanceled()) {
                return false;
            }
            if (!level.setBlock(pos, target, SET_FLAGS)) return false;
            if (snapshot != null && NeoForge.EVENT_BUS.post(new BlockEvent.EntityPlaceEvent(snapshot, level.getBlockState(pos.below()), interactor)).isCanceled()) {
                snapshot.restore(SET_FLAGS);
                return false;
            }
            var original = prev == null ? actual : prev.original;
            leasesByChunk.computeIfAbsent(key, k -> new LinkedHashMap<>())
                    .put(pos.immutable(), new Lease(original, target, d.id));
            setDirty();
            return true;
        } finally {
            changing = false;
        }
    }

    private void markPlayerExempt(long chunkKey, BlockPos pos) {
        playerExemptByChunk.computeIfAbsent(chunkKey, k -> new HashSet<>()).add(pos.immutable());
        var chunk = leasesByChunk.get(chunkKey);
        if (chunk != null) {
            chunk.remove(pos);
            if (chunk.isEmpty()) leasesByChunk.remove(chunkKey);
        }
        setDirty();
    }

    public static void onPlayerPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel level)) return;
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) return;
        var mgr = get(level);
        if (mgr.changing || mgr.domains.isEmpty()) return;
        mgr.markPlayerExempt(ChunkPos.asLong(event.getPos()), event.getPos());
    }

    public static void onPlayerBreak(BlockEvent.BreakEvent event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel level)) return;
        if (event.getPlayer() instanceof FakePlayer) return;
        var mgr = get(level);
        if (mgr.changing || mgr.domains.isEmpty()) return;
        long key = ChunkPos.asLong(event.getPos());
        var chunk = mgr.leasesByChunk.get(key);
        if (chunk != null && chunk.containsKey(event.getPos())) {
            mgr.suppressDrops.add(event.getPos().immutable());
        }
        mgr.markPlayerExempt(key, event.getPos());
    }

    public static void onDrops(BlockDropsEvent event) {
        var mgr = get(event.getLevel());
        if (!mgr.changing && mgr.suppressDrops.remove(event.getPos())) {
            event.getDrops().clear();
            event.setDroppedExperience(0);
        }
    }

    public void syncPlayers(ServerLevel level, boolean force) {
        Set<UUID> online = new HashSet<>();
        for (var p : level.players()) online.add(p.getUUID());
        synced.keySet().retainAll(online);

        for (var p : level.players()) {
            var playerMap = synced.computeIfAbsent(p.getUUID(), k -> new HashMap<>());
            // Remove cleared domains
            var it = playerMap.entrySet().iterator();
            while (it.hasNext()) {
                var entry = it.next();
                if (!domains.containsKey(entry.getKey())) {
                    PacketDistributor.sendToPlayer(p, Payloads.DomainState.remove(entry.getKey()));
                    it.remove();
                }
            }
            // Send active or updated domains within 112 blocks
            for (var d : domains.values()) {
                double distSqr = p.position().distanceToSqr(Vec3.atCenterOf(d.origin));
                if (distSqr > 112.0 * 112.0) {
                    if (playerMap.remove(d.id) != null) {
                        PacketDistributor.sendToPlayer(p, Payloads.DomainState.remove(d.id));
                    }
                    continue;
                }
                var payload = d.toPayload(glowEnabled);
                if (force || !payload.equals(playerMap.get(d.id))) {
                    playerMap.put(d.id, payload);
                    PacketDistributor.sendToPlayer(p, payload);
                }
            }
        }
    }

    private static EncounterDomainManager read(CompoundTag tag, HolderLookup.Provider lookup) {
        var mgr = new EncounterDomainManager();
        mgr.glowEnabled = !tag.contains("Glow") || tag.getBoolean("Glow");
        var blocks = lookup.lookupOrThrow(Registries.BLOCK);
        for (Tag raw : tag.getList("Domains", Tag.TAG_COMPOUND)) {
            var row = (CompoundTag) raw;
            var d = new DomainInstance(
                    row.getUUID("Id"),
                    row.getString("Kind"),
                    row.hasUUID("Caster") ? row.getUUID("Caster") : new UUID(0, 0),
                    row.hasUUID("Issuer") ? row.getUUID("Issuer") : null,
                    BlockPos.of(row.getLong("Origin")),
                    BlockPos.of(row.getLong("Anchor")),
                    row.getFloat("DirX"),
                    row.getFloat("DirZ"),
                    row.getInt("Radius"),
                    row.getLong("Started"),
                    row.getInt("Duration")
            );
            d.restoring = row.getBoolean("Restoring");
            d.restoreStarted = row.getLong("RestoreStarted");
            d.planBuilt = row.getBoolean("PlanBuilt");
            mgr.domains.put(d.id, d);
        }
        for (Tag raw : tag.getList("Chunks", Tag.TAG_COMPOUND)) {
            var chunk = (CompoundTag) raw;
            long key = chunk.getLong("Chunk");
            var palette = new ArrayList<BlockState>();
            for (Tag b : chunk.getList("Palette", Tag.TAG_COMPOUND)) {
                palette.add(NbtUtils.readBlockState(blocks, (CompoundTag) b));
            }
            var owners = new ArrayList<UUID>();
            for (Tag o : chunk.getList("Owners", Tag.TAG_COMPOUND)) {
                owners.add(((CompoundTag) o).getUUID("Id"));
            }
            long[] positions = chunk.getLongArray("Positions");
            int[] states = chunk.getIntArray("States");
            int[] ownerIdx = chunk.getIntArray("OwnerIdx");
            var map = new LinkedHashMap<BlockPos, Lease>();
            for (int i = 0; i < positions.length && i * 2 + 1 < states.length && i < ownerIdx.length; i++) {
                map.put(BlockPos.of(positions[i]),
                        new Lease(palette.get(states[i * 2]), palette.get(states[i * 2 + 1]), owners.get(ownerIdx[i])));
            }
            if (!map.isEmpty()) mgr.leasesByChunk.put(key, map);
            var ex = new HashSet<BlockPos>();
            for (long p : chunk.getLongArray("Exempt")) ex.add(BlockPos.of(p));
            if (!ex.isEmpty()) mgr.playerExemptByChunk.put(key, ex);
        }
        // Rebuild restore queues for any domains mid-restoration on restart
        for (var d : mgr.domains.values()) {
            if (d.restoring) {
                Vec3 anchorVec = Vec3.atCenterOf(d.anchor);
                for (var cm : mgr.leasesByChunk.values()) {
                    for (var e : cm.entrySet()) {
                        if (e.getValue().owner.equals(d.id)) d.restoreQueue.add(e.getKey());
                    }
                }
                d.restoreQueue.sort(Comparator.comparingDouble(p -> Vec3.atCenterOf(p).distanceToSqr(anchorVec)));
            }
        }
        return mgr;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        tag.putBoolean("Glow", glowEnabled);
        var domainList = new ListTag();
        for (var d : domains.values()) {
            var row = new CompoundTag();
            row.putUUID("Id", d.id);
            row.putString("Kind", d.kind);
            if (d.casterId != null) row.putUUID("Caster", d.casterId);
            if (d.issuerId != null) row.putUUID("Issuer", d.issuerId);
            row.putLong("Origin", d.origin.asLong());
            row.putLong("Anchor", d.anchor.asLong());
            row.putFloat("DirX", d.dirX);
            row.putFloat("DirZ", d.dirZ);
            row.putInt("Radius", d.radius);
            row.putLong("Started", d.started);
            row.putInt("Duration", d.duration);
            row.putBoolean("Restoring", d.restoring);
            row.putLong("RestoreStarted", d.restoreStarted);
            row.putBoolean("PlanBuilt", d.planBuilt);
            domainList.add(row);
        }
        tag.put("Domains", domainList);

        var keys = new HashSet<>(leasesByChunk.keySet());
        keys.addAll(playerExemptByChunk.keySet());
        var chunks = new ListTag();
        for (long key : keys) {
            var chunk = new CompoundTag();
            chunk.putLong("Chunk", key);
            var map = leasesByChunk.get(key);
            if (map != null && !map.isEmpty()) {
                var paletteIdx = new LinkedHashMap<BlockState, Integer>();
                var ownerIdxMap = new LinkedHashMap<UUID, Integer>();
                long[] positions = new long[map.size()];
                int[] states = new int[map.size() * 2];
                int[] ownerIdx = new int[map.size()];
                int i = 0;
                for (var e : map.entrySet()) {
                    positions[i] = e.getKey().asLong();
                    states[i * 2] = paletteIdx.computeIfAbsent(e.getValue().original, k -> paletteIdx.size());
                    states[i * 2 + 1] = paletteIdx.computeIfAbsent(e.getValue().applied, k -> paletteIdx.size());
                    ownerIdx[i] = ownerIdxMap.computeIfAbsent(e.getValue().owner, k -> ownerIdxMap.size());
                    i++;
                }
                var palette = new ListTag();
                for (var st : paletteIdx.keySet()) palette.add(NbtUtils.writeBlockState(st));
                var owners = new ListTag();
                for (var oid : ownerIdxMap.keySet()) {
                    var o = new CompoundTag();
                    o.putUUID("Id", oid);
                    owners.add(o);
                }
                chunk.put("Palette", palette);
                chunk.put("Owners", owners);
                chunk.putLongArray("Positions", positions);
                chunk.putIntArray("States", states);
                chunk.putIntArray("OwnerIdx", ownerIdx);
            }
            var ex = playerExemptByChunk.get(key);
            if (ex != null && !ex.isEmpty()) {
                chunk.putLongArray("Exempt", ex.stream().mapToLong(BlockPos::asLong).toArray());
            }
            chunks.add(chunk);
        }
        tag.put("Chunks", chunks);
        return tag;
    }
}
