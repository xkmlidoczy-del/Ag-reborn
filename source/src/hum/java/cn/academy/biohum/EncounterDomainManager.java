package cn.academy.biohum;

import java.util.*;
import net.minecraft.core.BlockPos;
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
 *    zero global time/weather mutation, unified streetlamp + crosswalk landmark lock across AI & commands,
 *    visibly sheared crosswalk stripes across elevated +3m high road & sunken -2m low road,
 *    walkable through-facade archway opening onto 3D phase city & occluded Black Moon).
 * 2. High Priest tectonic ridge domain (shared TectonicRidgeField heightfield driving real
 *    stratified collision blocks & walkable foothill/dip-slope slabs, syncing exact applied uplifted
 *    columns to client so procedural strata render strictly on real uplifted cells).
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
    public static final int OTHINUS_SWEEP_TICKS = 56;
    public static final int OTHINUS_TAKEOVER_END = 66;  // +2.0s
    public static final int OTHINUS_REWRITE_END = 146;  // +4.0s
    public static final int OTHINUS_CLIMAX_END = 226;   // +4.0s
    public static final int OTHINUS_COOLDOWN = 1800;    // 90s

    public static final int PRIEST_DURATION = 260;  // 13s
    public static final int PRIEST_GROWTH_TICKS = 44;

    public static final int CELL_FLAG_SCARP = 1;
    public static final int CELL_FLAG_CROSSWALK = 2;
    public static final int CELL_FLAG_APERTURE = 4;

    /** Unified street corner landmark bundle shared by manual commands and CombatTactics AI. */
    public record StreetLandmarks(BlockPos origin, BlockPos lampAnchor, BlockPos crosswalk, Vec3 forward) {}

    private record Lease(BlockState original, BlockState applied, UUID owner) {}
    private record PendingEdit(BlockPos pos, BlockState target, double sortKey, int columnFlags) {}

    public static final class DomainInstance {
        public final UUID id;
        public final String kind;
        public final UUID casterId;
        public final UUID issuerId;
        public final BlockPos origin;
        public final BlockPos anchor;
        public final BlockPos crosswalk;
        public final float dirX, dirZ;
        public final int radius;
        public final long started;
        public final int duration;
        public boolean restoring;
        public long restoreStarted;
        public boolean planBuilt;
        public int lastWaveBucket = -1;
        public int totalPlannedEdits = 0;
        public int appliedEdits = 0;
        public int initialRestoreCount = 0;
        public int restoredEdits = 0;
        public float waveProgress = 0f;
        public int terrainRevision = 1;
        public final List<PendingEdit> pending = new ArrayList<>();
        public final List<BlockPos> restoreQueue = new ArrayList<>();
        public final Map<Integer, Integer> columnCells = new LinkedHashMap<>();
        public final Map<Integer, Integer> columnFlags = new HashMap<>();
        private int[] cachedColumnArray = new int[0];
        private int cachedArrayRevision = -1;

        public DomainInstance(UUID id, String kind, UUID casterId, UUID issuerId,
                              BlockPos origin, BlockPos anchor, BlockPos crosswalk, float dirX, float dirZ,
                              int radius, long started, int duration) {
            this.id = id;
            this.kind = kind;
            this.casterId = casterId;
            this.issuerId = issuerId;
            this.origin = origin;
            this.anchor = anchor;
            this.crosswalk = crosswalk != null ? crosswalk : origin;
            double len = Math.hypot(dirX, dirZ);
            this.dirX = len < 1e-4 ? 0f : (float) (dirX / len);
            this.dirZ = len < 1e-4 ? 1f : (float) (dirZ / len);
            this.radius = radius;
            this.started = started;
            this.duration = duration;
        }

        public int[] packedColumns() {
            if (cachedArrayRevision != terrainRevision) {
                int[] arr = new int[columnCells.size()];
                int idx = 0;
                for (int packed : columnCells.values()) arr[idx++] = packed;
                cachedColumnArray = arr;
                cachedArrayRevision = terrainRevision;
            }
            return cachedColumnArray;
        }

        public Payloads.DomainState toPayload(boolean glowEnabled) {
            return new Payloads.DomainState(id, kind, origin, anchor, crosswalk, dirX, dirZ, radius,
                    started, duration, restoring, restoreStarted, glowEnabled,
                    waveProgress, terrainRevision, packedColumns());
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
    private boolean dirtyColumns = false;

    public static EncounterDomainManager get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, DATA_NAME);
    }

    /**
     * Deterministically resolves the same streetlamp & crosswalk pair on a street intersection
     * whether triggered by `/biohum domain othinus` or by Othinus's autonomous CombatTactics AI.
     * Falls back cleanly to a deterministic corner anchor & crosswalk offset on open ground.
     */
    public static StreetLandmarks resolveLandmarks(ServerLevel level, BlockPos center, Vec3 preferredForward) {
        int groundY = findSurfaceFloorY(level, center);
        BlockPos streetOrigin = new BlockPos(center.getX(), groundY + 1, center.getZ());

        // 1. Scan for nearby crosswalk stripe blocks (WHITE_CONCRETE / QUARTZ / CALCITE)
        long sumCwX = 0, sumCwZ = 0;
        int cwCount = 0;
        for (int dx = -14; dx <= 14; dx++) {
            for (int dz = -14; dz <= 14; dz++) {
                for (int dy = -2; dy <= 1; dy++) {
                    BlockPos p = streetOrigin.offset(dx, dy, dz);
                    if (!level.hasChunkAt(p)) continue;
                    BlockState st = level.getBlockState(p);
                    if (isCrosswalkStripeBlock(st)) {
                        sumCwX += p.getX();
                        sumCwZ += p.getZ();
                        cwCount++;
                        break;
                    }
                }
            }
        }
        BlockPos detectedCrosswalk = cwCount >= 4
                ? new BlockPos((int) Math.round(sumCwX / (double) cwCount), streetOrigin.getY(), (int) Math.round(sumCwZ / (double) cwCount))
                : null;

        // 2. Scan for nearby streetlamp light blocks (SEA_LANTERN / LANTERN / GLOWSTONE / END_ROD / FROGLIGHT)
        BlockPos refForLamp = detectedCrosswalk != null ? detectedCrosswalk : streetOrigin;
        BlockPos bestLamp = null;
        double bestLampScore = Double.MAX_VALUE;
        for (int dx = -16; dx <= 16; dx++) {
            for (int dz = -16; dz <= 16; dz++) {
                BlockPos colBase = streetOrigin.offset(dx, 0, dz);
                if (!level.hasChunkAt(colBase)) continue;
                for (int dy = 2; dy <= 7; dy++) {
                    BlockState st = level.getBlockState(colBase.above(dy));
                    if (isLampLightBlock(st)) {
                        // Trace 1 block horizontally in case lantern hangs off an arm (as in buildTestStreet!)
                        BlockPos postBase = findLampPostBase(level, colBase);
                        double distToCw = postBase.distSqr(refForLamp);
                        // Tie-break deterministically toward negative X / negative Z corner so AI & command pick the exact same lamp!
                        double score = distToCw + (postBase.getX() - refForLamp.getX()) * 0.35 + (postBase.getZ() - refForLamp.getZ()) * 0.15;
                        if (score < bestLampScore) {
                            bestLampScore = score;
                            bestLamp = postBase;
                        }
                        break;
                    }
                }
            }
        }

        // 3. Determine forward axis: if a building facade stands near the intersection, face the facade!
        Vec3 forward = new Vec3(preferredForward.x, 0, preferredForward.z);
        if (forward.lengthSqr() < 1e-4) forward = new Vec3(0, 0, 1);
        else forward = forward.normalize();

        BlockPos pivot = detectedCrosswalk != null
                ? new BlockPos(detectedCrosswalk.getX(), streetOrigin.getY(), detectedCrosswalk.getZ() - 3)
                : streetOrigin;
        Vec3 facadeDir = detectFacadeDirection(level, pivot, forward);
        if (facadeDir != null) {
            forward = facadeDir;
            if (detectedCrosswalk != null) {
                // Center origin cleanly on the intersection just behind the crosswalk facing the building facade
                streetOrigin = BlockPos.containing(
                        detectedCrosswalk.getX() - forward.x * 3.5,
                        streetOrigin.getY(),
                        detectedCrosswalk.getZ() - forward.z * 3.5
                );
            }
        }

        double fx = forward.x, fz = forward.z;
        double rx = -fz, rz = fx;
        BlockPos finalLamp = bestLamp != null
                ? new BlockPos(bestLamp.getX(), streetOrigin.getY(), bestLamp.getZ())
                : BlockPos.containing(
                        streetOrigin.getX() + fx * 1.0 - rx * 8.0,
                        streetOrigin.getY(),
                        streetOrigin.getZ() + fz * 1.0 - rz * 8.0);
        BlockPos finalCrosswalk = detectedCrosswalk != null
                ? new BlockPos(detectedCrosswalk.getX(), streetOrigin.getY(), detectedCrosswalk.getZ())
                : BlockPos.containing(
                        streetOrigin.getX() + fx * 4.0,
                        streetOrigin.getY(),
                        streetOrigin.getZ() + fz * 4.0);

        return new StreetLandmarks(streetOrigin.immutable(), finalLamp.immutable(), finalCrosswalk.immutable(), forward);
    }

    private static int findSurfaceFloorY(ServerLevel level, BlockPos around) {
        for (int dy = 2; dy >= -4; dy--) {
            BlockPos floor = around.offset(0, dy, 0);
            if (!level.hasChunkAt(floor)) continue;
            BlockState st = level.getBlockState(floor);
            BlockState above = level.getBlockState(floor.above());
            if (!st.isAir() && !st.getCollisionShape(level, floor).isEmpty()
                    && (above.isAir() || above.getCollisionShape(level, floor.above()).isEmpty())) {
                return floor.getY();
            }
        }
        return around.getY() - 1;
    }

    private static boolean isCrosswalkStripeBlock(BlockState st) {
        return st.is(Blocks.WHITE_CONCRETE) || st.is(Blocks.QUARTZ_BLOCK)
                || st.is(Blocks.SMOOTH_QUARTZ) || st.is(Blocks.CALCITE);
    }

    private static boolean isLampLightBlock(BlockState st) {
        return st.is(Blocks.SEA_LANTERN) || st.is(Blocks.LANTERN) || st.is(Blocks.SOUL_LANTERN)
                || st.is(Blocks.GLOWSTONE) || st.is(Blocks.END_ROD)
                || st.is(Blocks.OCHRE_FROGLIGHT) || st.is(Blocks.VERDANT_FROGLIGHT) || st.is(Blocks.PEARLESCENT_FROGLIGHT);
    }

    private static BlockPos findLampPostBase(ServerLevel level, BlockPos lightColBase) {
        for (int ox = -1; ox <= 1; ox++) {
            for (int oz = -1; oz <= 1; oz++) {
                BlockPos c = lightColBase.offset(ox, 0, oz);
                BlockState p1 = level.getBlockState(c.above(1));
                BlockState p2 = level.getBlockState(c.above(2));
                if (p1.is(Blocks.IRON_BARS) || p2.is(Blocks.IRON_BARS)
                        || p1.is(Blocks.COBBLESTONE_WALL) || p1.is(Blocks.STONE_BRICK_WALL)
                        || p1.is(Blocks.NETHER_BRICK_FENCE) || p1.is(Blocks.OAK_FENCE)) {
                    return c;
                }
            }
        }
        return lightColBase;
    }

    private static Vec3 detectFacadeDirection(ServerLevel level, BlockPos center, Vec3 preferred) {
        Vec3[] cardinals = {
                new Vec3(0, 0, 1), new Vec3(0, 0, -1),
                new Vec3(1, 0, 0), new Vec3(-1, 0, 0)
        };
        Vec3 bestDir = null;
        double bestScore = 8.0;
        for (Vec3 dir : cardinals) {
            int wallColumns = 0;
            for (int dist = 8; dist <= 18; dist++) {
                for (int lat = -6; lat <= 6; lat += 2) {
                    int wx = (int) Math.round(center.getX() + dir.x * dist - dir.z * lat);
                    int wz = (int) Math.round(center.getZ() + dir.z * dist + dir.x * lat);
                    int solidH = 0;
                    for (int dy = 1; dy <= 8; dy++) {
                        BlockPos p = new BlockPos(wx, center.getY() + dy, wz);
                        if (level.hasChunkAt(p) && !level.getBlockState(p).isAir()) solidH++;
                    }
                    if (solidH >= 5) wallColumns++;
                }
            }
            double alignBonus = (dir.dot(preferred) + 1.0) * 2.5;
            double score = wallColumns + alignBonus;
            if (wallColumns >= 5 && score > bestScore) {
                bestScore = score;
                bestDir = dir;
            }
        }
        return bestDir;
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

    public DomainInstance startOthinusDomain(ServerLevel level, UUID casterId, UUID issuerId, StreetLandmarks landmarks) {
        return startOthinusDomain(level, casterId, issuerId,
                landmarks.origin(), landmarks.lampAnchor(), landmarks.crosswalk(), landmarks.forward());
    }

    public DomainInstance startOthinusDomain(ServerLevel level, UUID casterId, UUID issuerId,
                                             BlockPos origin, BlockPos anchor, Vec3 forward) {
        var resolved = resolveLandmarks(level, origin, forward);
        BlockPos useAnchor = anchor != null ? anchor : resolved.lampAnchor();
        return startOthinusDomain(level, casterId, issuerId, resolved.origin(), useAnchor, resolved.crosswalk(), resolved.forward());
    }

    public DomainInstance startOthinusDomain(ServerLevel level, UUID casterId, UUID issuerId,
                                             BlockPos origin, BlockPos anchor, BlockPos crosswalk, Vec3 forward) {
        long now = level.getGameTime();
        for (var d : domains.values()) {
            if (d.casterId.equals(casterId) && !d.restoring) beginRestore(level, d, now);
        }
        float dx = (float) forward.x, dz = (float) forward.z;
        if (Math.hypot(dx, dz) < 1e-4) { dx = 0f; dz = 1f; }
        var domain = new DomainInstance(UUID.randomUUID(), KIND_OTHINUS, casterId, issuerId,
                origin.immutable(), anchor.immutable(), crosswalk.immutable(), dx, dz, OTHINUS_RADIUS, now, OTHINUS_DURATION);
        domains.put(domain.id, domain);
        cooldowns.put(casterId, now + OTHINUS_COOLDOWN);
        Vec3 stageAnchor = new Vec3(domain.anchor.getX() + 0.5, domain.anchor.getY() + 2.5, domain.anchor.getZ() + 0.5);
        Vec3 tetherOrigin = Vec3.atCenterOf(domain.crosswalk).add(0, 1.5, 0);
        var cores = CombatDomainContext.buildOthinusCores(level, domain.anchor, domain.crosswalk, dx, dz);
        CombatDomainContext.registerDomain(
                level, domain.id, casterId, KIND_OTHINUS, "相位断裂街区",
                Vec3.atCenterOf(domain.origin), stageAnchor, tetherOrigin,
                OTHINUS_RADIUS, net.minecraft.world.BossEvent.BossBarColor.PURPLE, 0xAA55FF,
                cores, 0L,
                (lvl, ctx, broken, remaining, caster) -> {
                    if (remaining <= 0) {
                        beginRestore(lvl, domain, lvl.getGameTime());
                        syncPlayers(lvl, true);
                    }
                });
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
        int groundY = findSurfaceFloorY(level, origin);
        BlockPos groundedOrigin = new BlockPos(origin.getX(), groundY + 1, origin.getZ());
        float dx = (float) ridgeForward.x, dz = (float) ridgeForward.z;
        if (Math.hypot(dx, dz) < 1e-4) { dx = 1f; dz = 0f; }
        var domain = new DomainInstance(UUID.randomUUID(), KIND_PRIEST, casterId, issuerId,
                groundedOrigin.immutable(), groundedOrigin.immutable(), groundedOrigin.immutable(),
                dx, dz, 22, now, PRIEST_DURATION);
        domains.put(domain.id, domain);
        var field = new TectonicRidgeField(groundedOrigin.getX() + 0.5, groundedOrigin.getY(), groundedOrigin.getZ() + 0.5, dx, dz);
        Vec3 peakAnchor = new Vec3(field.peakWorldX(), field.peakWorldTopY(1.0) + 0.5, field.peakWorldZ());
        Vec3 tetherOrigin = new Vec3(field.peakWorldX(), groundedOrigin.getY() + 2.0, field.peakWorldZ());
        var cores = CombatDomainContext.buildPriestCores(level, groundedOrigin, dx, dz);
        CombatDomainContext.registerDomain(
                level, domain.id, casterId, KIND_PRIEST, "构造山脊·法经笼",
                Vec3.atCenterOf(groundedOrigin), peakAnchor, tetherOrigin,
                22, net.minecraft.world.BossEvent.BossBarColor.YELLOW, 0xFF9933,
                cores, 0L,
                (lvl, ctx, broken, remaining, caster) -> {
                    if (CombatDomainContext.ROLE_MAIN_PILLAR.equals(broken.role())) {
                        ApexArtsManager.dispelCasterPhenomena(lvl, domain.casterId);
                        WorldEffects.get(lvl).collapseOwnerLeases(lvl, domain.casterId);
                        beginRestore(lvl, domain, lvl.getGameTime());
                        syncPlayers(lvl, true);
                    } else if (remaining <= 0) {
                        beginRestore(lvl, domain, lvl.getGameTime());
                        syncPlayers(lvl, true);
                    }
                });
        level.playSound(null, groundedOrigin, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 1.3f, 0.45f);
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
        CombatDomainContext.onDomainEnding(level, d.id);
        Vec3 anchorVec = Vec3.atCenterOf(d.anchor);
        for (var chunkMap : leasesByChunk.values()) {
            for (var entry : chunkMap.entrySet()) {
                if (entry.getValue().owner.equals(d.id)) {
                    d.restoreQueue.add(entry.getKey());
                }
            }
        }
        // Sort ascending from streetlamp anchor so intersection & crosswalk reconnect first, distant facade last!
        d.restoreQueue.sort(Comparator.comparingDouble(p -> Vec3.atCenterOf(p).distanceToSqr(anchorVec)));
        d.initialRestoreCount = Math.max(1, d.restoreQueue.size());
        d.restoredEdits = 0;
        d.waveProgress = 0f;
        d.terrainRevision++;
        dirtyColumns = true;
        setDirty();
    }

    public static void tick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level) {
            get(level).advance(level);
            CombatDomainContext.tick(level);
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

            if (!d.restoring && d.casterId != null && level.getChunkSource().hasChunk(d.origin.getX() >> 4, d.origin.getZ() >> 4)) {
                var entity = level.getEntity(d.casterId);
                if (entity instanceof LivingEntity living && !living.isAlive()) {
                    beginRestore(level, d, now);
                }
            }

            // Imagine Breaker contact near streetlamp anchor or crosswalk triggers restoration
            if (!d.restoring && d.kind.equals(KIND_OTHINUS) && age > 10 && now % 5 == 0) {
                var boxA = new AABB(d.anchor).inflate(4.5, 3.0, 4.5);
                var boxC = new AABB(d.crosswalk).inflate(4.5, 3.0, 4.5);
                boolean breakerPresent = !level.getEntitiesOfClass(HumNpc.class, boxA.minmax(boxC),
                        n -> n.isAlive() && n.characterId.equals("touma")
                                && (n.technique().equals("imagine_breaker") || n.guardUntil > now)
                                && (n.position().distanceToSqr(Vec3.atCenterOf(d.anchor)) <= 20.25
                                    || n.position().distanceToSqr(Vec3.atCenterOf(d.crosswalk)) <= 20.25)).isEmpty();
                if (breakerPresent) {
                    beginRestore(level, d, now);
                }
            }

            if (!d.restoring && age >= (d.kind.equals(KIND_OTHINUS) ? OTHINUS_CLIMAX_END : d.duration - 40)) {
                beginRestore(level, d, now);
            }

            if (d.restoring) {
                budget = stepRestore(level, d, budget);
                if (d.restoreQueue.isEmpty() && !hasRemainingLeases(d.id) && (now - d.restoreStarted) >= 18) {
                    iter.remove();
                    dirtyColumns = true;
                    setDirty();
                }
            } else {
                ensureDomainContext(level, d);
                if (d.kind.equals(KIND_OTHINUS)) {
                    budget = stepOthinus(level, d, age, budget);
                } else if (d.kind.equals(KIND_PRIEST)) {
                    budget = stepPriest(level, d, age, budget);
                }
            }
        }

        if ((dirtyColumns && now % 2 == 0) || now % 8 == 0) {
            dirtyColumns = false;
            syncPlayers(level, false);
        }
    }

    private void ensureDomainContext(ServerLevel level, DomainInstance d) {
        if (d.restoring || d.casterId == null || CombatDomainContext.getByDomainId(level, d.id) != null) return;
        if (KIND_OTHINUS.equals(d.kind)) {
            Vec3 stageAnchor = new Vec3(d.anchor.getX() + 0.5, d.anchor.getY() + 2.5, d.anchor.getZ() + 0.5);
            Vec3 tetherOrigin = Vec3.atCenterOf(d.crosswalk).add(0, 1.5, 0);
            var cores = CombatDomainContext.buildOthinusCores(level, d.anchor, d.crosswalk, d.dirX, d.dirZ);
            CombatDomainContext.registerDomain(
                    level, d.id, d.casterId, KIND_OTHINUS, "相位断裂街区",
                    Vec3.atCenterOf(d.origin), stageAnchor, tetherOrigin,
                    d.radius, net.minecraft.world.BossEvent.BossBarColor.PURPLE, 0xAA55FF,
                    cores, 0L,
                    (lvl, ctx, broken, remaining, caster) -> {
                        if (remaining <= 0) {
                            beginRestore(lvl, d, lvl.getGameTime());
                            syncPlayers(lvl, true);
                        }
                    });
        } else if (KIND_PRIEST.equals(d.kind)) {
            var field = new TectonicRidgeField(d.origin.getX() + 0.5, d.origin.getY(), d.origin.getZ() + 0.5, d.dirX, d.dirZ);
            Vec3 peakAnchor = new Vec3(field.peakWorldX(), field.peakWorldTopY(Math.max(0.2, d.waveProgress)) + 0.5, field.peakWorldZ());
            Vec3 tetherOrigin = new Vec3(field.peakWorldX(), d.origin.getY() + 2.0, field.peakWorldZ());
            var cores = CombatDomainContext.buildPriestCores(level, d.origin, d.dirX, d.dirZ);
            CombatDomainContext.registerDomain(
                    level, d.id, d.casterId, KIND_PRIEST, "构造山脊·法经笼",
                    Vec3.atCenterOf(d.origin), peakAnchor, tetherOrigin,
                    d.radius, net.minecraft.world.BossEvent.BossBarColor.YELLOW, 0xFF9933,
                    cores, 0L,
                    (lvl, ctx, broken, remaining, caster) -> {
                        if (CombatDomainContext.ROLE_MAIN_PILLAR.equals(broken.role()) || remaining <= 0) {
                            if (CombatDomainContext.ROLE_MAIN_PILLAR.equals(broken.role())) {
                                ApexArtsManager.dispelCasterPhenomena(lvl, d.casterId);
                                WorldEffects.get(lvl).collapseOwnerLeases(lvl, d.casterId);
                            }
                            beginRestore(lvl, d, lvl.getGameTime());
                            syncPlayers(lvl, true);
                        }
                    });
        }
    }

    private int stepOthinus(ServerLevel level, DomainInstance d, long age, int budget) {
        if (age < OTHINUS_WINDUP) {
            d.waveProgress = 0f;
            return budget;
        }

        if (!d.planBuilt) {
            buildOthinusPlan(level, d);
            d.planBuilt = true;
            d.totalPlannedEdits = Math.max(1, d.pending.size());
            d.appliedEdits = 0;
            setDirty();
        }

        double wavefrontDist = othinusPreviewDistance(d.radius, age);

        int applied = 0;
        Set<Integer> touchedCols = new HashSet<>();
        var it = d.pending.iterator();
        while (it.hasNext() && budget > 0 && applied < 260) {
            var edit = it.next();
            if (edit.sortKey > wavefrontDist) break;
            if (!level.hasChunkAt(edit.pos)) continue;
            int dx = edit.pos.getX() - d.origin.getX();
            int dz = edit.pos.getZ() - d.origin.getZ();
            int colKey = colKey(dx, dz);
            if (edit.columnFlags != 0) {
                d.columnFlags.merge(colKey, edit.columnFlags, (a, b) -> a | b);
            }
            if (applyBlock(level, d, edit.pos, edit.target)) {
                touchedCols.add(colKey);
            }
            d.appliedEdits++;
            it.remove();
            budget--;
            applied++;
        }

        // This fraction describes finished edit work. Only the leased columns describe what
        // actually changed; a claim can veto an edit, and an unloaded chunk can delay one.
        float nextWave = d.pending.isEmpty() ? 1.0f
                : Math.min(.999f, d.appliedEdits / (float) d.totalPlannedEdits);
        if (Math.abs(nextWave - d.waveProgress) > 0.012f || nextWave == 1.0f && d.waveProgress < 1.0f) {
            d.waveProgress = nextWave;
            dirtyColumns = true;
        }
        if (!touchedCols.isEmpty()) {
            for (int ck : touchedCols) recomputeColumnCell(level, d, keyDx(ck), keyDz(ck));
            d.terrainRevision++;
            dirtyColumns = true;
        }

        // Beat 4 (Climax): Directional low-gravity anomaly sub-zone over elevated high-road & intersection
        if (age >= OTHINUS_REWRITE_END && age <= OTHINUS_CLIMAX_END) {
            double rx = -d.dirZ, rz = d.dirX;
            Vec3 anomalyCenter = Vec3.atCenterOf(d.origin).add(d.dirX * 4.5 + rx * 4.0, 2.0, d.dirZ * 4.5 + rz * 4.0);
            double anomalyR = 10.5;
            var box = new AABB(anomalyCenter, anomalyCenter).inflate(anomalyR, 9.0, anomalyR);
            for (var entity : level.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) {
                double distSqr = entity.position().subtract(anomalyCenter).horizontalDistanceSqr();
                if (distSqr <= anomalyR * anomalyR) {
                    Vec3 vel = entity.getDeltaMovement();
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

    /** Time-driven sweep request. The client uses it only for the prewarning. */
    public static double othinusPreviewDistance(int radius, double age) {
        double sweep = Mth.clamp((age - OTHINUS_WINDUP) / OTHINUS_SWEEP_TICKS, 0.0, 1.0);
        return Mth.lerp(sweep, -radius - 1.0, radius + 4.0);
    }

    /**
     * Constructs the spatial rewrite plan for Othinus's 24-block encounter street:
     * 1. Preserves streetlamp anchor AND untouched reference crosswalk lane right beside it.
     * 2. Visibly shears & displaces crosswalk white stripes onto:
     *    - Right Elevated High Road (+3m deck with smooth half-slab ramps at both ends, stripes shifted +2.2m forward)
     *    - Left Sunken Low Road (-2m roadbed with smooth half-slab ramps at both ends, stripes shifted -2.0m backward)
     * 3. Replaces intersection-blocking blackstone walls with clean architectural retaining sides & a sleek corner pier.
     * 4. Carves a full walkable ground-level archway through ALL walls of the opposite facade (z=12..19) so players
     *    walk straight through and see the 3D phase city & building-occluded Black Moon.
     */
    private void buildOthinusPlan(ServerLevel level, DomainInstance d) {
        d.pending.clear();
        d.columnFlags.clear();
        double fx = d.dirX, fz = d.dirZ;
        double rx = -fz, rz = fx;
        int ox = d.origin.getX(), oy = d.origin.getY(), oz = d.origin.getZ();
        int ax = d.anchor.getX(), az = d.anchor.getZ();

        double cwS = (d.crosswalk.getX() - ox) * fx + (d.crosswalk.getZ() - oz) * fz;
        if (Math.abs(cwS) > 12.0) cwS = 4.0;

        BlockState highRoad = Blocks.DEEPSLATE_TILES.defaultBlockState();
        BlockState highRoadSlab = Blocks.DEEPSLATE_TILE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
        BlockState highCurb = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
        BlockState curbSlab = Blocks.POLISHED_DEEPSLATE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
        BlockState supportWall = Blocks.SMOOTH_BASALT.defaultBlockState();
        BlockState stripeBlock = Blocks.WHITE_CONCRETE.defaultBlockState();
        BlockState stripeSlab = Blocks.SMOOTH_QUARTZ_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
        BlockState lowRoad = Blocks.CRACKED_DEEPSLATE_TILES.defaultBlockState();
        BlockState lowSlab = Blocks.COBBLED_DEEPSLATE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
        BlockState portalFloor = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
        BlockState portalFrame = Blocks.QUARTZ_BRICKS.defaultBlockState();

        for (int dx = -d.radius; dx <= d.radius; dx++) {
            for (int dz = -d.radius; dz <= d.radius; dz++) {
                if (dx * dx + dz * dz > d.radius * d.radius) continue;
                int wx = ox + dx, wz = oz + dz;
                double s = dx * fx + dz * fz;
                double l = dx * rx + dz * rz;

                // 1. Protect streetlamp anchor halo AND untouched reference crosswalk strip (l in [-2.6, -0.4])
                if (Math.hypot(wx - ax, wz - az) < 2.35) continue;
                if (l >= -2.6 && l <= -0.4 && s >= -14.0 && s <= 10.2) continue;

                double waveKey = s * 0.88 + l * 0.48;
                int wallTopAboveOrigin = measureExistingWallTop(level, wx, oy, wz);
                int baseWallBits = (Math.clamp(wallTopAboveOrigin, 0, 31) << 3);

                int zebraBand = Math.floorMod((int) Math.floor(l + 24.0), 3);
                boolean isStripeLane = (zebraBand == 0 || zebraBand == 1);

                // A) Right-Side Walkable Elevated High Road (+0.5m..+3.0m above oy-1 road) with sheared crosswalk (+2.2m forward)
                if (l >= 1.8 && l <= 9.4 && s >= -8.8 && s <= 11.4) {
                    int halfLift; // half-blocks above original road floor (oy - 1), from 1 (+0.5m) to 6 (+3.0m)
                    if (s < -2.4) {
                        halfLift = Mth.clamp((int) Math.ceil((s + 8.8) / 1.05), 1, 6);
                    } else if (s > 7.4) {
                        halfLift = Mth.clamp((int) Math.ceil((11.4 - s) / 0.68), 1, 6);
                    } else {
                        halfLift = 6; // +3.0m elevated deck (surface block at oy + 2)
                    }

                    boolean edgeCurb = (l < 2.55 || l > 8.65);
                    boolean shearedZebra = !edgeCurb && isStripeLane && Math.abs(s - (cwS + 2.2)) <= 2.15;
                    int colFlags = baseWallBits | (shearedZebra ? CELL_FLAG_CROSSWALK : 0);

                    int fullBlocksAboveFloor = halfLift / 2;
                    boolean topHalfSlab = (halfLift % 2) == 1;
                    int topFullY = (oy - 1) + fullBlocksAboveFloor;

                    for (int y = oy - 1; y <= topFullY; y++) {
                        BlockState st;
                        if (y == topFullY && !topHalfSlab) {
                            st = shearedZebra ? stripeBlock : (edgeCurb ? highCurb : highRoad);
                        } else {
                            st = edgeCurb ? highCurb : supportWall;
                        }
                        d.pending.add(new PendingEdit(new BlockPos(wx, y, wz), st, waveKey + (y - oy) * 0.04, colFlags));
                    }
                    if (topHalfSlab) {
                        BlockState slab = shearedZebra ? stripeSlab : (edgeCurb ? curbSlab : highRoadSlab);
                        d.pending.add(new PendingEdit(new BlockPos(wx, topFullY + 1, wz), slab, waveKey + 0.16, colFlags));
                    }
                    int clearBaseY = topHalfSlab ? topFullY + 2 : topFullY + 1;
                    for (int y = clearBaseY; y <= clearBaseY + 2; y++) {
                        BlockPos head = new BlockPos(wx, y, wz);
                        if (level.hasChunkAt(head) && !level.getBlockState(head).isAir() && s < 10.8) {
                            d.pending.add(new PendingEdit(head, Blocks.AIR.defaultBlockState(), waveKey + 0.22, colFlags));
                        }
                    }
                }

                // B) Left-Side Walkable Sunken Low Road (-0.5m..-2.0m below oy-1 road) with sheared crosswalk (-2.0m backward)
                if (l >= -9.0 && l <= -2.8 && s >= -8.6 && s <= 10.4) {
                    int halfDrop; // half-blocks below original road floor (oy - 1), from 1 (-0.5m) to 4 (-2.0m)
                    if (s < -5.0) {
                        halfDrop = Mth.clamp((int) Math.ceil((s + 8.6) / 0.9), 1, 4);
                    } else if (s > 6.8) {
                        halfDrop = Mth.clamp((int) Math.ceil((10.4 - s) / 0.9), 1, 4);
                    } else {
                        halfDrop = 4; // -2.0m sunken bypass road
                    }

                    boolean outerLip = (l <= -8.25);
                    if (outerLip) {
                        // Clean 1-block street curb along outer sidewalk edge (never a sightline-blocking blackstone wall!)
                        d.pending.add(new PendingEdit(new BlockPos(wx, oy, wz), curbSlab, waveKey + 0.08, baseWallBits));
                    } else {
                        boolean shearedZebra = isStripeLane && Math.abs(s - (cwS - 2.0)) <= 2.15;
                        int colFlags = baseWallBits | (shearedZebra ? CELL_FLAG_CROSSWALK : 0);
                        int fullDrop = (halfDrop + 1) / 2;
                        boolean stepSlab = (halfDrop % 2) == 1;
                        int bedY = (oy - 1) - fullDrop;

                        d.pending.add(new PendingEdit(new BlockPos(wx, bedY, wz),
                                shearedZebra && !stepSlab ? stripeBlock : lowRoad, waveKey, colFlags));
                        if (stepSlab) {
                            d.pending.add(new PendingEdit(new BlockPos(wx, bedY + 1, wz),
                                    shearedZebra ? stripeSlab : lowSlab, waveKey + 0.05, colFlags));
                        }
                        int airFrom = stepSlab ? bedY + 2 : bedY + 1;
                        for (int y = airFrom; y <= oy + 1; y++) {
                            d.pending.add(new PendingEdit(new BlockPos(wx, y, wz), Blocks.AIR.defaultBlockState(), waveKey + 0.10, colFlags));
                        }
                    }
                }

                // C) Sleek Corner Sightline Pier near facade approach (creates tactical fork without cluttering crosswalk)
                if (s >= 8.2 && s <= 9.8 && l >= -0.2 && l <= 1.4) {
                    for (int y = oy; y <= oy + 2; y++) {
                        BlockState st = (y == oy + 2) ? curbSlab : highCurb;
                        d.pending.add(new PendingEdit(new BlockPos(wx, y, wz), st, waveKey + 0.06 * (y - oy), baseWallBits | CELL_FLAG_SCARP));
                    }
                }

                // D) Genuinely Walkable Through-Facade Portal Archway (cuts through front AND back walls z=12..19!)
                if (s >= 10.2 && s <= 21.0 && l >= -3.5 && l <= 3.5) {
                    boolean buildingShellHere = wallTopAboveOrigin >= 4;
                    boolean absInnerArch = Math.abs(l) <= 2.45;
                    if (absInnerArch && s >= 11.2 && s <= 20.2) {
                        // Continuous paved walkway floor through the building interior
                        d.pending.add(new PendingEdit(new BlockPos(wx, oy - 1, wz), portalFloor, waveKey + 0.18, baseWallBits));
                    }
                    if (buildingShellHere) {
                        for (int y = oy; y <= oy + 7; y++) {
                            BlockPos p = new BlockPos(wx, y, wz);
                            if (!level.hasChunkAt(p)) continue;
                            BlockState cur = level.getBlockState(p);
                            if (cur.isAir()) continue;
                            int dy = y - oy;
                            double archHalfW = dy <= 4 ? 2.45 : (dy == 5 ? 2.05 : (dy == 6 ? 1.45 : 0.0));
                            if (dy <= 6 && Math.abs(l) <= archHalfW) {
                                d.pending.add(new PendingEdit(p, Blocks.AIR.defaultBlockState(), waveKey + 0.22, baseWallBits | CELL_FLAG_APERTURE));
                            } else if (Math.abs(l) <= archHalfW + 1.05 && dy <= 7) {
                                d.pending.add(new PendingEdit(p, dy == 7 ? portalFrame : highCurb, waveKey + 0.20, baseWallBits));
                            }
                        }
                    }
                }
            }
        }
        d.pending.sort(Comparator.comparingDouble(PendingEdit::sortKey));
    }

    private static int measureExistingWallTop(ServerLevel level, int wx, int oy, int wz) {
        int maxDy = 0;
        for (int dy = 1; dy <= 14; dy++) {
            BlockPos p = new BlockPos(wx, oy + dy, wz);
            if (level.hasChunkAt(p) && !level.getBlockState(p).isAir()) {
                maxDy = dy;
            }
        }
        return maxDy;
    }

    private int stepPriest(ServerLevel level, DomainInstance d, long age, int budget) {
        double progress = Mth.clamp(age / (double) PRIEST_GROWTH_TICKS, 0.0, 1.0);
        int waveBucket = (int) Math.floor(progress * 10.0);
        if (waveBucket > d.lastWaveBucket) {
            d.lastWaveBucket = waveBucket;
            enqueuePriestStage(level, d, progress);
        }

        int applied = 0;
        Set<Integer> touchedCols = new HashSet<>();
        var it = d.pending.iterator();
        while (it.hasNext() && budget > 0 && applied < 340) {
            var edit = it.next();
            if (!level.hasChunkAt(edit.pos)) continue;
            int dx = edit.pos.getX() - d.origin.getX();
            int dz = edit.pos.getZ() - d.origin.getZ();
            int ck = colKey(dx, dz);
            if (edit.columnFlags != 0) {
                d.columnFlags.merge(ck, edit.columnFlags, (a, b) -> a | b);
            }
            if (applyBlock(level, d, edit.pos, edit.target)) {
                touchedCols.add(ck);
            }
            it.remove();
            budget--;
            applied++;
        }

        float nextWave = (float) progress;
        if (Math.abs(nextWave - d.waveProgress) > 0.015f) {
            d.waveProgress = nextWave;
            dirtyColumns = true;
        }
        CombatDomainContext ctx = CombatDomainContext.getByDomainId(level, d.id);
        if (ctx != null && progress > 0.1) {
            var field = new TectonicRidgeField(d.origin.getX() + 0.5, d.origin.getY(), d.origin.getZ() + 0.5, d.dirX, d.dirZ);
            ctx.updateStageAnchor(new Vec3(field.peakWorldX(), field.peakWorldTopY(progress) + 0.5, field.peakWorldZ()));
        }
        if (!touchedCols.isEmpty()) {
            for (int ck : touchedCols) recomputeColumnCell(level, d, keyDx(ck), keyDz(ck));
            d.terrainRevision++;
            dirtyColumns = true;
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
        BlockState basalSlab = Blocks.COBBLED_DEEPSLATE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
        BlockState tuffSlab = Blocks.TUFF_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
        BlockState dipSlab = Blocks.ANDESITE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
        BlockState crestSlab = Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);

        for (int dx = -20; dx <= 20; dx++) {
            for (int dz = -20; dz <= 20; dz++) {
                int wx = ox + dx, wz = oz + dz;
                var sample = field.sampleWorld(wx + 0.5, wz + 0.5, progress);
                // Walkable half-slab foothills start at 0.28m (1 half-step = 0.5m); below 0.28m street remains 100% untouched!
                int halfSteps = (int) Math.round(sample.height() * 2.0);
                if (halfSteps < 1) continue;

                int fullBlocks = halfSteps / 2;
                boolean topSlab = (halfSteps % 2) == 1 && (!sample.faultScarp() || fullBlocks == 0);
                if (!topSlab && fullBlocks == 0) continue;

                double sLocal = field.toLocalS(wx + 0.5, wz + 0.5);
                int flags = sample.faultScarp() ? CELL_FLAG_SCARP : 0;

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
                        d.pending.add(new PendingEdit(pos, state, sLocal + y * 0.08, flags));
                    }
                }
                if (topSlab) {
                    BlockPos capPos = new BlockPos(wx, oy + fullBlocks, wz);
                    if (level.hasChunkAt(capPos)) {
                        BlockState slab = fullBlocks == 0 ? basalSlab
                                : (fullBlocks < 3 ? tuffSlab : (fullBlocks < 6 ? dipSlab : crestSlab));
                        if (!level.getBlockState(capPos).equals(slab)) {
                            d.pending.add(new PendingEdit(capPos, slab, sLocal + fullBlocks * 0.08 + 0.04, flags));
                        }
                    }
                }
            }
        }
        d.pending.sort(Comparator.comparingDouble(PendingEdit::sortKey));
    }

    private int stepRestore(ServerLevel level, DomainInstance d, int budget) {
        int restored = 0;
        Set<Integer> touchedCols = new HashSet<>();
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
                    var actual = level.getBlockState(pos);
                    if ((exempt == null || !exempt.contains(pos))
                            && !WorldEffects.get(level).expireUnderlyingDomain(pos, lease.applied, lease.original, actual)
                            && actual.equals(lease.applied)) {
                        changing = true;
                        try {
                            level.setBlock(pos, lease.original, SET_FLAGS);
                        } finally {
                            changing = false;
                        }
                    }
                    chunkLeases.remove(pos);
                    if (chunkLeases.isEmpty()) leasesByChunk.remove(key);
                    int dx = pos.getX() - d.origin.getX();
                    int dz = pos.getZ() - d.origin.getZ();
                    if (Math.abs(dx) <= 31 && Math.abs(dz) <= 31) {
                        touchedCols.add(colKey(dx, dz));
                    }
                }
            }
            it.remove();
            d.restoredEdits++;
            budget--;
            restored++;
            setDirty();
        }
        float nextProgress = d.restoreQueue.isEmpty()
                ? 1.0f
                : Mth.clamp(d.restoredEdits / (float) Math.max(1, d.initialRestoreCount), 0f, 1f);
        if (Math.abs(nextProgress - d.waveProgress) > 0.012f) {
            d.waveProgress = nextProgress;
            dirtyColumns = true;
        }
        if (!touchedCols.isEmpty()) {
            for (int ck : touchedCols) recomputeColumnCell(level, d, keyDx(ck), keyDz(ck));
            d.terrainRevision++;
            dirtyColumns = true;
        }
        return budget;
    }

    /**
     * Recomputes the exact server-leased half-step height for column (dx, dz) of domain d.
     * Guarantees client procedural meshes ONLY exist on columns with active server block leases!
     */
    private void recomputeColumnCell(ServerLevel level, DomainInstance d, int dx, int dz) {
        if (Math.abs(dx) > 31 || Math.abs(dz) > 31) return;
        int wx = d.origin.getX() + dx;
        int wz = d.origin.getZ() + dz;
        int oy = d.origin.getY();
        long chunkKey = ChunkPos.asLong(wx >> 4, wz >> 4);
        var chunkMap = leasesByChunk.get(chunkKey);
        int ck = colKey(dx, dz);

        if (chunkMap == null || chunkMap.isEmpty()) {
            d.columnCells.remove(ck);
            return;
        }

        if (KIND_PRIEST.equals(d.kind)) {
            int maxHalfSteps = 0;
            for (int dy = 0; dy <= 14; dy++) {
                BlockPos p = new BlockPos(wx, oy + dy, wz);
                Lease lease = chunkMap.get(p);
                if (lease == null || !lease.owner.equals(d.id)) continue;
                BlockState st = lease.applied;
                if (st.isAir()) continue;
                int hs = (st.getBlock() instanceof SlabBlock && st.getValue(SlabBlock.TYPE) == SlabType.BOTTOM)
                        ? dy * 2 + 1 : (dy + 1) * 2;
                if (hs > maxHalfSteps) maxHalfSteps = hs;
            }
            if (maxHalfSteps <= 0) {
                d.columnCells.remove(ck);
            } else {
                int flags = d.columnFlags.getOrDefault(ck, 0);
                d.columnCells.put(ck, Payloads.DomainState.packCell(dx, dz, maxHalfSteps, flags));
            }
        } else {
            boolean anyOwned = false;
            boolean hasClearedDoorway = false;
            int surfaceHalfOffset = 0;
            for (int dy = -4; dy <= 8; dy++) {
                BlockPos p = new BlockPos(wx, oy + dy, wz);
                Lease lease = chunkMap.get(p);
                if (lease == null || !lease.owner.equals(d.id)) continue;
                anyOwned = true;
                if (dy >= 0 && dy <= 2 && lease.applied.isAir() && !lease.original.isAir()) hasClearedDoorway = true;
                BlockState st = lease.applied;
                if (!st.isAir() && dy <= 4) {
                    int hs = (st.getBlock() instanceof SlabBlock && st.getValue(SlabBlock.TYPE) == SlabType.BOTTOM)
                            ? (dy + 1) * 2 - 1 : (dy + 1) * 2;
                    surfaceHalfOffset = hs;
                }
            }
            if (!anyOwned) {
                d.columnCells.remove(ck);
            } else {
                int flags = d.columnFlags.getOrDefault(ck, 0);
                if (!hasClearedDoorway) flags &= ~CELL_FLAG_APERTURE;
                d.columnCells.put(ck, Payloads.DomainState.packCell(dx, dz, Mth.clamp(surfaceHalfOffset, -12, 24), flags));
            }
        }
    }

    private void rebuildAllDomainColumns(ServerLevel level) {
        for (var d : domains.values()) {
            d.columnCells.clear();
            Set<Integer> cols = new HashSet<>();
            for (var cm : leasesByChunk.values()) {
                for (var entry : cm.entrySet()) {
                    if (entry.getValue().owner.equals(d.id)) {
                        int dx = entry.getKey().getX() - d.origin.getX();
                        int dz = entry.getKey().getZ() - d.origin.getZ();
                        if (Math.abs(dx) <= 31 && Math.abs(dz) <= 31) cols.add(colKey(dx, dz));
                    }
                }
            }
            for (int ck : cols) recomputeColumnCell(level, d, keyDx(ck), keyDz(ck));
            d.terrainRevision++;
        }
    }

    private static int colKey(int dx, int dz) {
        return ((dx + 64) & 0xFF) | (((dz + 64) & 0xFF) << 8);
    }

    private static int keyDx(int key) { return (key & 0xFF) - 64; }
    private static int keyDz(int key) { return ((key >>> 8) & 0xFF) - 64; }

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
        if (actual.equals(target) || actual.hasBlockEntity() || target.hasBlockEntity()
                || WorldEffects.get(level).covers(pos, actual)) return false;
        if (actual.getDestroySpeed(level, pos) < 0) return false;

        var chunkLeases = leasesByChunk.get(key);
        var prev = chunkLeases == null ? null : chunkLeases.get(pos);
        DomainInstance handedOffFrom = null;
        if (prev != null && !prev.owner.equals(d.id)) {
            DomainInstance prevDom = domains.get(prev.owner);
            if (prevDom != null && !prevDom.restoring) return false;
            handedOffFrom = prevDom;
        }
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
            if (handedOffFrom != null) {
                recomputeColumnCell(level, handedOffFrom, pos.getX() - handedOffFrom.origin.getX(), pos.getZ() - handedOffFrom.origin.getZ());
                handedOffFrom.terrainRevision++;
                dirtyColumns = true;
            }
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
            Lease removed = chunk.remove(pos);
            if (chunk.isEmpty()) leasesByChunk.remove(chunkKey);
            if (removed != null) {
                DomainInstance d = domains.get(removed.owner);
                if (d != null) {
                    recomputeColumnCell(null, d, pos.getX() - d.origin.getX(), pos.getZ() - d.origin.getZ());
                    d.terrainRevision++;
                    dirtyColumns = true;
                }
            }
        }
        setDirty();
    }

    public static void onPlayerPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel level)) return;
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) return;
        var mgr = get(level);
        if (mgr.changing || mgr.domains.isEmpty() || WorldEffects.get(level).editingTerrain()) return;
        mgr.markPlayerExempt(ChunkPos.asLong(event.getPos()), event.getPos());
    }

    public static void onPlayerBreak(BlockEvent.BreakEvent event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel level)) return;
        if (event.getPlayer() instanceof FakePlayer) return;
        var mgr = get(level);
        if (mgr.changing || mgr.domains.isEmpty() || WorldEffects.get(level).editingTerrain()) return;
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
            var it = playerMap.entrySet().iterator();
            while (it.hasNext()) {
                var entry = it.next();
                if (!domains.containsKey(entry.getKey())) {
                    PacketDistributor.sendToPlayer(p, Payloads.DomainState.remove(entry.getKey()));
                    it.remove();
                }
            }
            for (var d : domains.values()) {
                double distSqr = p.position().distanceToSqr(Vec3.atCenterOf(d.origin));
                if (distSqr > 116.0 * 116.0) {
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
            BlockPos origin = BlockPos.of(row.getLong("Origin"));
            BlockPos anchor = BlockPos.of(row.getLong("Anchor"));
            BlockPos crosswalk = row.contains("Crosswalk") ? BlockPos.of(row.getLong("Crosswalk")) : origin;
            var d = new DomainInstance(
                    row.getUUID("Id"),
                    row.getString("Kind"),
                    row.hasUUID("Caster") ? row.getUUID("Caster") : new UUID(0, 0),
                    row.hasUUID("Issuer") ? row.getUUID("Issuer") : null,
                    origin,
                    anchor,
                    crosswalk,
                    row.getFloat("DirX"),
                    row.getFloat("DirZ"),
                    row.getInt("Radius"),
                    row.getLong("Started"),
                    row.getInt("Duration")
            );
            d.restoring = row.getBoolean("Restoring");
            d.restoreStarted = row.getLong("RestoreStarted");
            d.planBuilt = row.getBoolean("PlanBuilt");
            d.waveProgress = row.contains("WaveProgress") ? row.getFloat("WaveProgress") : 1.0f;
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
        mgr.rebuildAllDomainColumns(null);
        for (var d : mgr.domains.values()) {
            if (d.restoring) {
                Vec3 anchorVec = Vec3.atCenterOf(d.anchor);
                for (var cm : mgr.leasesByChunk.values()) {
                    for (var e : cm.entrySet()) {
                        if (e.getValue().owner.equals(d.id)) d.restoreQueue.add(e.getKey());
                    }
                }
                d.restoreQueue.sort(Comparator.comparingDouble(p -> Vec3.atCenterOf(p).distanceToSqr(anchorVec)));
                d.initialRestoreCount = Math.max(1, d.restoreQueue.size());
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
            row.putLong("Crosswalk", d.crosswalk.asLong());
            row.putFloat("DirX", d.dirX);
            row.putFloat("DirZ", d.dirZ);
            row.putInt("Radius", d.radius);
            row.putLong("Started", d.started);
            row.putInt("Duration", d.duration);
            row.putBoolean("Restoring", d.restoring);
            row.putLong("RestoreStarted", d.restoreStarted);
            row.putBoolean("PlanBuilt", d.planBuilt);
            row.putFloat("WaveProgress", d.waveProgress);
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
