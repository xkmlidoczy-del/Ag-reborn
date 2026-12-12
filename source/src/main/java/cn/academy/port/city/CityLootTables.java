package cn.academy.port.city;

import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.loot.LootTable;

/**
 * Four-tier (L1–L4) deterministic environmental loot assignment for Academy City containers.
 * Keeps ordinary residential/office storage sparse (~40%) while rewarding themed buildings
 * and top-floor / landmark safes with progression, culinary, agricultural, and tech gear.
 */
public final class CityLootTables {
    public static final ResourceKey<LootTable> DAILY_RESIDENTIAL = key("daily_residential");
    public static final ResourceKey<LootTable> DAILY_OFFICE = key("daily_office");
    public static final ResourceKey<LootTable> KITCHEN_CAFE = key("kitchen_cafe");
    public static final ResourceKey<LootTable> GREENHOUSE_AGRI = key("greenhouse_agri");
    public static final ResourceKey<LootTable> CLINIC_MED = key("clinic_med");
    public static final ResourceKey<LootTable> SCHOOL_LIBRARY = key("school_library");
    public static final ResourceKey<LootTable> SHOP_RETAIL = key("shop_retail");
    public static final ResourceKey<LootTable> ELITE_SAFE_LAB = key("elite_safe_lab");
    public static final ResourceKey<LootTable> ELITE_SAFE_HANGAR = key("elite_safe_hangar");
    public static final ResourceKey<LootTable> LANDMARK_TREASURE = key("landmark_treasure");

    public static final List<String> ALL_IDS = List.of(
            "daily_residential", "daily_office", "kitchen_cafe", "greenhouse_agri", "clinic_med",
            "school_library", "shop_retail", "elite_safe_lab", "elite_safe_hangar", "landmark_treasure"
    );

    private CityLootTables() {}

    private static ResourceKey<LootTable> key(String name) {
        return ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.fromNamespaceAndPath("academy", "chests/city/" + name));
    }

    public static long deterministicSeed(long worldSeed, BlockPos pos) {
        long h = worldSeed ^ (pos.getX() * 0x9E3779B97F4A7C15L)
                ^ (pos.getZ() * 0xC2B2AE3D27D4EB4FL)
                ^ (pos.getY() * 0x165667B19E3779F9L);
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        return h ^ (h >>> 31);
    }

    public static Optional<ResourceKey<LootTable>> assign(
            String groupId, String roomTheme, String roomUse, String containerBlockId,
            int floorIndex, int totalFloors, BlockPos pos, long worldSeed) {
        String id = groupId == null ? "" : groupId;
        String theme = roomTheme == null ? "" : roomTheme;
        String use = roomUse == null ? "" : roomUse;
        String box = containerBlockId == null ? "" : containerBlockId;

        if ("security_safe".equals(box)) {
            if (id.startsWith("landmark:") || id.startsWith("special:dark_abandoned:")) {
                return Optional.of(LANDMARK_TREASURE);
            }
            if ("hangar".equals(theme) || "industrial".equals(theme) || id.startsWith("special:mech_hangar:")) {
                return Optional.of(ELITE_SAFE_HANGAR);
            }
            return Optional.of(ELITE_SAFE_LAB);
        }

        int roll = (int) Long.remainderUnsigned(deterministicSeed(worldSeed, pos), 100L);
        if ("display_fridge".equals(box)) {
            return roll < 75 ? Optional.of(KITCHEN_CAFE) : Optional.empty();
        }
        if ("retail_shelf".equals(box)) {
            return roll < 75 ? Optional.of(SHOP_RETAIL) : Optional.empty();
        }

        if ("greenhouse".equals(theme) || use.contains("温室") || use.contains("水培")
                || id.startsWith("special:hydroponic_tower:")) {
            return roll < 75 ? Optional.of(GREENHOUSE_AGRI) : Optional.empty();
        }
        if ("culinary".equals(theme) || use.contains("厨房") || use.contains("餐") || use.contains("咖啡")) {
            return roll < 75 ? Optional.of(KITCHEN_CAFE) : Optional.empty();
        }
        if ("clinic".equals(theme) || use.contains("医") || use.contains("病床") || use.contains("诊")) {
            return roll < 75 ? Optional.of(CLINIC_MED) : Optional.empty();
        }
        if ("library".equals(theme) || "academic".equals(theme)
                || use.contains("资料") || use.contains("阅览") || use.contains("教室")) {
            return roll < 75 ? Optional.of(SCHOOL_LIBRARY) : Optional.empty();
        }
        if (use.contains("商铺") || "commercial".equals(theme)) {
            return roll < 75 ? Optional.of(SHOP_RETAIL) : Optional.empty();
        }

        if (roll >= 40) return Optional.empty();
        if ("residential".equals(theme) || use.contains("卧室") || use.contains("起居") || "bedside".equals(box)) {
            return Optional.of(DAILY_RESIDENTIAL);
        }
        return Optional.of(DAILY_OFFICE);
    }
}
