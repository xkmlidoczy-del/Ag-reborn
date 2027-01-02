package cn.academy.port.story;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Automatically places 10 pre-mounted 3D story_beacon blocks at the real Academy City
 * story coordinates.
 *
 * IMPORTANT: Never call getDataStorage(), getBlockState(), or setBlock() inside ChunkEvent.Load
 * (which causes a re-entrant deadlock with NeoForge 1.21.1 ServerChunkCache!).
 * All events merely enqueue target anchors; placement runs safely on ServerTickEvent.Post.
 */
@EventBusSubscriber(modid = "academy")
public final class StoryWorldBeacons extends SavedData {
    private static final String DATA_ID = "academy_story_beacons_placed";
    private static final ConcurrentLinkedQueue<BlockPos> PENDING_CENTERS = new ConcurrentLinkedQueue<>();
    private final Set<Long> placed = new HashSet<>();

    private StoryWorldBeacons() {}

    private static StoryWorldBeacons load(CompoundTag tag) {
        StoryWorldBeacons data = new StoryWorldBeacons();
        if (tag.contains("coords", Tag.TAG_LIST)) {
            ListTag list = tag.getList("coords", Tag.TAG_LONG);
            for (int i = 0; i < list.size(); i++) {
                data.placed.add(((LongTag) list.get(i)).getAsLong());
            }
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider lookup) {
        ListTag list = new ListTag();
        for (Long pos : placed) list.add(LongTag.valueOf(pos));
        tag.put("coords", list);
        return tag;
    }

    public static StoryWorldBeacons get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(StoryWorldBeacons::new, (tag, lookup) -> load(tag)),
                DATA_ID);
    }

    /** Direct synchronous placement helper (only call from ServerTickEvent.Post or GameTests, never ChunkEvent.Load). */
    public static boolean ensureBeaconsNear(ServerLevel level, BlockPos center, int radiusBlocks) {
        if (level == null || !StoryTracker.CITY_DIMENSION.equals(level.dimension().location().toString())) {
            return false;
        }
        StoryWorldBeacons data = get(level);
        boolean anyPlaced = false;
        int rSqr = radiusBlocks * radiusBlocks;
        for (StoryTracker.Encounter enc : StoryTracker.Encounter.values()) {
            long key = enc.target.asLong();
            if (data.placed.contains(key)) continue;
            if (center != null && enc.target.distSqr(center) > rSqr) continue;
            // Strict non-blocking check: only proceed if chunk & neighbor chunks are already loaded!
            if (!isRegionLoaded(level, enc.target)) continue;
            BlockPos mount = findSafeMountPos(level, enc.target);
            if (mount != null && level.setBlock(mount, CityStoryItems.STORY_BEACON.get().defaultBlockState(), 3)) {
                data.placed.add(key);
                data.setDirty();
                anyPlaced = true;
            }
        }
        return anyPlaced;
    }

    private static boolean isRegionLoaded(ServerLevel level, BlockPos target) {
        var cs = level.getChunkSource();
        int cx = target.getX() >> 4;
        int cz = target.getZ() >> 4;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (cs.getChunkNow(cx + dx, cz + dz) == null) return false;
            }
        }
        return true;
    }

    /** Places beacon cleanly on open sturdy ground beside the target NPC without breaking solid walls/interiors/doorways. */
    static BlockPos findSafeMountPos(ServerLevel level, BlockPos target) {
        int[][] offsets = {{2, 0}, {-2, 0}, {0, 2}, {0, -2}, {2, 2}, {-2, 2}, {3, 0}, {0, 3}, {1, 1}};
        int[] dyOrder = {0, -1, 1, -2, 2, -3, 3, -4, 4};
        for (int[] off : offsets) {
            BlockPos base = target.offset(off[0], 0, off[1]);
            if (level.getChunkSource().getChunkNow(base.getX() >> 4, base.getZ() >> 4) == null) continue;
            for (int dy : dyOrder) {
                BlockPos feet = base.offset(0, dy, 0);
                if (isGoodBeaconSpot(level, feet, false)) {
                    return feet;
                }
            }
        }
        if (level.getChunkSource().getChunkNow(target.getX() >> 4, target.getZ() >> 4) != null
                && isGoodBeaconSpot(level, target, true)) {
            return target;
        }
        return null;
    }

    private static boolean isGoodBeaconSpot(ServerLevel level, BlockPos feet, boolean allowTight) {
        BlockPos below = feet.below();
        var belowState = level.getBlockState(below);
        if (!level.getBlockState(feet).isAir() || !level.getBlockState(feet.above()).isAir()) return false;
        if (!level.getFluidState(feet).isEmpty() || !level.getFluidState(feet.above()).isEmpty()) return false;
        if (!belowState.isFaceSturdy(level, below, Direction.UP)) return false;
        if (belowState.is(CityStoryItems.STORY_BEACON.get())
                || belowState.is(net.minecraft.tags.BlockTags.DOORS)
                || belowState.is(net.minecraft.tags.BlockTags.TRAPDOORS)
                || belowState.is(net.minecraft.tags.BlockTags.LEAVES)) {
            return false;
        }
        if (!allowTight) {
            // Avoid blocking 1-block doorways or placing flush beside an open/closed door.
            boolean solidEW = !level.getBlockState(feet.east()).getCollisionShape(level, feet.east()).isEmpty()
                    && !level.getBlockState(feet.west()).getCollisionShape(level, feet.west()).isEmpty();
            boolean solidNS = !level.getBlockState(feet.north()).getCollisionShape(level, feet.north()).isEmpty()
                    && !level.getBlockState(feet.south()).getCollisionShape(level, feet.south()).isEmpty();
            if (solidEW || solidNS) return false;
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                if (level.getBlockState(feet.relative(dir)).is(net.minecraft.tags.BlockTags.DOORS)) return false;
            }
        }
        return true;
    }

    public static int placedCount(ServerLevel level) {
        return level == null ? 0 : get(level).placed.size();
    }

    public static boolean isPlaced(ServerLevel level, StoryTracker.Encounter enc) {
        return level != null && enc != null && get(level).placed.contains(enc.target.asLong());
    }

    private static void enqueue(BlockPos pos) {
        if (pos != null && PENDING_CENTERS.size() < 64) {
            PENDING_CENTERS.add(pos.immutable());
        }
    }

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (!StoryTracker.CITY_DIMENSION.equals(level.dimension().location().toString())) return;
        var cp = event.getChunk().getPos();
        int minX = cp.getMinBlockX() - 4, maxX = cp.getMaxBlockX() + 4;
        int minZ = cp.getMinBlockZ() - 4, maxZ = cp.getMaxBlockZ() + 4;
        for (StoryTracker.Encounter enc : StoryTracker.Encounter.values()) {
            int tx = enc.target.getX(), tz = enc.target.getZ();
            if (tx >= minX && tx <= maxX && tz >= minZ && tz <= maxZ) {
                enqueue(enc.target);
            }
        }
    }

    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp
                && StoryTracker.CITY_DIMENSION.equals(sp.serverLevel().dimension().location().toString())) {
            enqueue(sp.blockPosition());
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp
                && StoryTracker.CITY_DIMENSION.equals(sp.serverLevel().dimension().location().toString())) {
            enqueue(sp.blockPosition());
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (PENDING_CENTERS.isEmpty()) return;
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % 10 != 0) return;
        ServerLevel city = server.getLevel(cn.academy.port.city.portal.CityPortalTravel.CITY);
        if (city == null) {
            PENDING_CENTERS.clear();
            return;
        }
        int processed = 0;
        BlockPos center;
        while (processed < 4 && (center = PENDING_CENTERS.poll()) != null) {
            ensureBeaconsNear(city, center, 96);
            processed++;
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        PENDING_CENTERS.clear();
    }
}
