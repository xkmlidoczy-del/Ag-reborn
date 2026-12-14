package cn.academy.port.arsenal;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Persistent & runtime per-player Arsenal state:
 * - Unlocked Phase Replicator blueprints
 * - Up to 4 saved Coordinate Beacon anchors & Anywhere Door destination
 * - 54 x 4 (216-slot) Quantum Spatial Case storage
 * - 54-slot Dimensional Pocket storage + auto-feeder toggle
 * - 5-second (100-tick) Sand of Time rolling snapshot history
 * - Arsenal Energy Shield & cheat-death rescue cooldowns
 */
public final class PlayerArsenalData {
    public static final String NBT_KEY = "AcademyArsenalDataV1";
    public static final int SPATIAL_CASE_SLOTS = 54 * 4;
    public static final int DIMENSION_POCKET_SLOTS = 54;

    public record SavedAnchor(String dimension, BlockPos pos, String label) {}
    public record TimeSnapshot(long gameTime, String dimension, Vec3 pos, float health, double shield, float yRot, float xRot) {}

    private static final Map<UUID, PlayerArsenalData> SERVER_CACHE = new ConcurrentHashMap<>();

    public final Set<String> unlockedBlueprints = new HashSet<>();
    public final List<SavedAnchor> anchors = new ArrayList<>();
    public SavedAnchor anywhereTarget;
    public final NonNullList<ItemStack> spatialCase = NonNullList.withSize(SPATIAL_CASE_SLOTS, ItemStack.EMPTY);
    public final NonNullList<ItemStack> dimensionPocket = NonNullList.withSize(DIMENSION_POCKET_SLOTS, ItemStack.EMPTY);
    public final NonNullList<ItemStack> babylonVault = NonNullList.withSize(DIMENSION_POCKET_SLOTS, ItemStack.EMPTY);
    public boolean pocketAutoFeed = true;
    public final Deque<TimeSnapshot> timeSnapshots = new ArrayDeque<>();
    public final Map<String, Long> rescueCooldowns = new HashMap<>();
    public final Set<String> gachaCollected = new HashSet<>();
    public int gachaPity;

    public double shield;
    public double maxShield;
    public long lastHurtTick;
    public int activeAnchorIndex;
    public UUID bluePortalId;
    public UUID orangePortalId;
    public UUID heldGravityEntity;
    public UUID activeKunaiId;
    public UUID activeGrappleId;

    public static PlayerArsenalData get(Player player) {
        if (player.level().isClientSide) {
            return CLIENT_INSTANCE;
        }
        return SERVER_CACHE.computeIfAbsent(player.getUUID(), id -> {
            var data = new PlayerArsenalData();
            if (player.getPersistentData().contains(NBT_KEY, Tag.TAG_COMPOUND)) {
                data.load(player.getPersistentData().getCompound(NBT_KEY), player.registryAccess());
            }
            return data;
        });
    }

    public static final PlayerArsenalData CLIENT_INSTANCE = new PlayerArsenalData();

    public static void saveToPlayer(Player player) {
        if (player.level().isClientSide) return;
        var data = SERVER_CACHE.get(player.getUUID());
        if (data != null) {
            player.getPersistentData().put(NBT_KEY, data.save(player.registryAccess()));
        }
    }

    public static void saveAndEvict(Player player) {
        if (player.level().isClientSide) return;
        saveToPlayer(player);
        SERVER_CACHE.remove(player.getUUID());
    }

    public static void clearServerCache() {
        SERVER_CACHE.clear();
    }

    public static void copyOnClone(Player original, Player clone) {
        if (original.level().isClientSide) return;
        // Flush latest in-memory SpatialCase / DimensionPocket / Blueprints before copying!
        saveToPlayer(original);
        CompoundTag tag = original.getPersistentData().getCompound(NBT_KEY);
        if (!tag.isEmpty()) {
            clone.getPersistentData().put(NBT_KEY, tag.copy());
            var fresh = new PlayerArsenalData();
            fresh.load(tag, clone.registryAccess());
            SERVER_CACHE.put(clone.getUUID(), fresh);
        }
    }

    public boolean isRescueReady(String key, long now) {
        return rescueCooldowns.getOrDefault(key, 0L) <= now;
    }

    public void armRescueCooldown(String key, long readyAt) {
        rescueCooldowns.put(key, readyAt);
    }

    public void recordSnapshot(Player player, long now) {
        if (!player.isAlive() || player.getY() < player.level().getMinBuildHeight() + 1) return;
        String dim = player.level().dimension().location().toString();
        timeSnapshots.addLast(new TimeSnapshot(now, dim, player.position(), player.getHealth(), shield, player.getYRot(), player.getXRot()));
        while (timeSnapshots.size() > 24) {
            timeSnapshots.removeFirst();
        }
    }

    public TimeSnapshot snapshotFiveSecondsAgo(long now, String currentDim) {
        TimeSnapshot best = null;
        for (TimeSnapshot snap : timeSnapshots) {
            if (!snap.dimension().equals(currentDim)) continue;
            best = snap;
            if (now - snap.gameTime() <= 105L) break;
        }
        return best;
    }

    public CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag root = new CompoundTag();
        ListTag bpList = new ListTag();
        for (String bp : unlockedBlueprints) bpList.add(StringTag.valueOf(bp));
        root.put("Blueprints", bpList);

        ListTag anchorList = new ListTag();
        for (SavedAnchor a : anchors) {
            CompoundTag t = new CompoundTag();
            t.putString("Dim", a.dimension());
            t.putLong("Pos", a.pos().asLong());
            t.putString("Label", a.label());
            anchorList.add(t);
        }
        root.put("Anchors", anchorList);

        if (anywhereTarget != null) {
            CompoundTag aw = new CompoundTag();
            aw.putString("Dim", anywhereTarget.dimension());
            aw.putLong("Pos", anywhereTarget.pos().asLong());
            aw.putString("Label", anywhereTarget.label());
            root.put("Anywhere", aw);
        }

        root.put("SpatialCase", saveInventory(spatialCase, registries));
        root.put("DimensionPocket", saveInventory(dimensionPocket, registries));
        root.put("BabylonVault", saveInventory(babylonVault, registries));
        root.putBoolean("PocketAutoFeed", pocketAutoFeed);
        root.putDouble("Shield", shield);
        root.putDouble("MaxShield", maxShield);
        root.putInt("AnchorIdx", activeAnchorIndex);

        CompoundTag cds = new CompoundTag();
        rescueCooldowns.forEach(cds::putLong);
        root.put("RescueCds", cds);

        ListTag gachaList = new ListTag();
        for (String gid : gachaCollected) gachaList.add(StringTag.valueOf(gid));
        root.put("GachaCollected", gachaList);
        root.putInt("GachaPity", gachaPity);
        return root;
    }

    public void load(CompoundTag root, HolderLookup.Provider registries) {
        unlockedBlueprints.clear();
        for (Tag t : root.getList("Blueprints", Tag.TAG_STRING)) {
            unlockedBlueprints.add(t.getAsString());
        }
        anchors.clear();
        for (Tag t : root.getList("Anchors", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            anchors.add(new SavedAnchor(c.getString("Dim"), BlockPos.of(c.getLong("Pos")), c.getString("Label")));
        }
        if (root.contains("Anywhere", Tag.TAG_COMPOUND)) {
            CompoundTag aw = root.getCompound("Anywhere");
            anywhereTarget = new SavedAnchor(aw.getString("Dim"), BlockPos.of(aw.getLong("Pos")), aw.getString("Label"));
        }
        loadInventory(root.getList("SpatialCase", Tag.TAG_COMPOUND), spatialCase, registries);
        loadInventory(root.getList("DimensionPocket", Tag.TAG_COMPOUND), dimensionPocket, registries);
        loadInventory(root.getList("BabylonVault", Tag.TAG_COMPOUND), babylonVault, registries);
        pocketAutoFeed = !root.contains("PocketAutoFeed") || root.getBoolean("PocketAutoFeed");
        shield = root.getDouble("Shield");
        maxShield = root.getDouble("MaxShield");
        activeAnchorIndex = root.getInt("AnchorIdx");
        rescueCooldowns.clear();
        CompoundTag cds = root.getCompound("RescueCds");
        for (String k : cds.getAllKeys()) rescueCooldowns.put(k, cds.getLong(k));
        gachaCollected.clear();
        for (Tag t : root.getList("GachaCollected", Tag.TAG_STRING)) {
            gachaCollected.add(t.getAsString());
        }
        gachaPity = root.getInt("GachaPity");
    }

    private static ListTag saveInventory(NonNullList<ItemStack> inv, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (int i = 0; i < inv.size(); i++) {
            ItemStack st = inv.get(i);
            if (!st.isEmpty()) {
                CompoundTag slotTag = (CompoundTag) st.save(registries, new CompoundTag());
                slotTag.putInt("SlotIdx", i);
                list.add(slotTag);
            }
        }
        return list;
    }

    private static void loadInventory(ListTag list, NonNullList<ItemStack> inv, HolderLookup.Provider registries) {
        for (int i = 0; i < inv.size(); i++) inv.set(i, ItemStack.EMPTY);
        for (Tag t : list) {
            CompoundTag slotTag = (CompoundTag) t;
            int idx = slotTag.getInt("SlotIdx");
            if (idx >= 0 && idx < inv.size()) {
                inv.set(idx, ItemStack.parseOptional(registries, slotTag));
            }
        }
    }

    public static boolean matchesDimension(Player player, String dimId) {
        return player.level().dimension().location().equals(ResourceLocation.tryParse(dimId));
    }
}
