package cn.academy.port.arsenal.crafting;

import cn.academy.port.arsenal.ArsenalCatalog;
import cn.academy.port.arsenal.ArsenalSpec;
import cn.academy.port.arsenal.ArsenalTier;
import cn.academy.port.arsenal.ArsenalTrack;
import cn.academy.port.arsenal.block.FacilityKind;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Multi-tier crafting recipe registry for all Tier I-IV Arsenal equipment, AIM Singularities,
 * Major Arcana Crystals, Blueprint Chip backup synthesis, and bespoke per-item thematic ingredients.
 */
public final class ArsenalRecipeRegistry {
    public record IngredientCount(String itemId, int count) {
        public Item resolveItem() {
            ResourceLocation rl = ResourceLocation.tryParse(itemId);
            if (rl == null) return Items.AIR;
            return BuiltInRegistries.ITEM.get(rl);
        }
    }

    public record StationRecipe(
            String outputId,
            int outputCount,
            FacilityKind station,
            List<IngredientCount> ingredients,
            double requiredIfTotal,
            int durationTicks,
            boolean requiresBlueprint
    ) {}

    private static final Set<String> PHASE999_SCIENCE_T2 = Set.of(
            "lightsaber", "portal_gun", "gravity_gun", "small_light", "neuralyzer",
            "vibranium_shield", "gatling_buddha", "psi_blades", "pulse_rifle", "web_shooter"
    );

    private static final Set<String> PHASE999_MAGIC_T3 = Set.of(
            "gate_of_babylon", "excalibur", "mjolnir", "dark_moon_gs",
            "cloak_of_levitation", "sand_of_time", "hiraishin_kunai", "senzu_pouch"
    );

    private static final Map<String, StationRecipe> BY_OUTPUT = new LinkedHashMap<>();
    private static boolean initialized;

    private ArsenalRecipeRegistry() {}

    public static synchronized void ensureInitialized() {
        if (initialized) return;
        initialized = true;

        // 0. Deterministic Blueprint Chip backup synthesis (prevents softlock in exploration/peaceful saves!)
        reg("blueprint_chip", FacilityKind.AIM_ASSEMBLY_MATRIX, 500_000, 160, false,
                ing("academy:tactical_chip", 4), ing("academy:aim_crystal", 4), ing("minecraft:diamond_block", 1));

        // 1. 6 AIM Singularities (Singularity Compressor - 256+ units + IF energy)
        reg("aim_singularity_em", FacilityKind.SINGULARITY_COMPRESSOR, 8_000_000, 200, false,
                ing("minecraft:copper_block", 32), ing("minecraft:redstone_block", 32), ing("academy:aim_crystal", 8));
        reg("aim_singularity_vector", FacilityKind.SINGULARITY_COMPRESSOR, 8_000_000, 200, false,
                ing("minecraft:iron_block", 32), ing("minecraft:obsidian", 32), ing("academy:reinforced_alloy", 12));
        reg("aim_singularity_dm", FacilityKind.SINGULARITY_COMPRESSOR, 10_000_000, 240, false,
                ing("minecraft:quartz_block", 48), ing("minecraft:amethyst_block", 32), ing("academy:aim_crystal", 12));
        reg("aim_singularity_thermo", FacilityKind.SINGULARITY_COMPRESSOR, 8_000_000, 200, false,
                ing("minecraft:magma_block", 32), ing("minecraft:blue_ice", 32), ing("academy:reinforced_alloy", 12));
        reg("aim_singularity_imag", FacilityKind.SINGULARITY_COMPRESSOR, 12_000_000, 240, false,
                ing("minecraft:ender_pearl", 16), ing("minecraft:diamond_block", 8), ing("academy:aim_crystal", 16));
        reg("aim_singularity_tree", FacilityKind.SINGULARITY_COMPRESSOR, 15_000_000, 280, false,
                ing("academy:blueprint_chip", 2), ing("academy:tactical_chip", 8), ing("minecraft:diamond_block", 12));

        // 2. 5 Major Arcana Crystals (Arcana Crucible)
        reg("arcana_crystal_fire", FacilityKind.ARCANA_CRUCIBLE, 0, 180, false,
                ing("academy:grimoire_page", 4), ing("minecraft:blaze_rod", 16), ing("minecraft:gold_block", 8));
        reg("arcana_crystal_water", FacilityKind.ARCANA_CRUCIBLE, 0, 180, false,
                ing("academy:grimoire_page", 4), ing("minecraft:prismarine_crystals", 16), ing("minecraft:lapis_block", 8));
        reg("arcana_crystal_wind", FacilityKind.ARCANA_CRUCIBLE, 0, 180, false,
                ing("academy:grimoire_page", 4), ing("minecraft:emerald_block", 6), ing("minecraft:feather", 32));
        reg("arcana_crystal_earth", FacilityKind.ARCANA_CRUCIBLE, 0, 180, false,
                ing("academy:grimoire_page", 4), ing("minecraft:obsidian", 24), ing("minecraft:gold_block", 8));
        reg("arcana_crystal_aether", FacilityKind.ARCANA_CRUCIBLE, 0, 220, false,
                ing("academy:grimoire_page", 8), ing("minecraft:nether_star", 1), ing("minecraft:amethyst_block", 16));

        // 3. Bespoke thematic recipes for all Tier I-IV Equipment across the 3 tracks!
        for (ArsenalSpec spec : ArsenalCatalog.all().values()) {
            if (spec.kind() == ArsenalSpec.Kind.FACILITY || spec.kind() == ArsenalSpec.Kind.MATERIAL) continue;
            if (spec.tier() == ArsenalTier.MK_0) continue;

            String id = spec.id();
            ArsenalTrack tr = spec.track();
            int tier = spec.tier().level;
            IngredientCount anchor = thematicAnchor(id, tr);

            if (tier == 1) {
                if (tr == ArsenalTrack.SCIENCE) {
                    reg(id, FacilityKind.AIM_ASSEMBLY_MATRIX, 40_000, 60, false,
                            ing("academy:reinforced_alloy", 3), ing("academy:aim_crystal", 2),
                            ing("minecraft:redstone", 6), anchor);
                } else if (tr == ArsenalTrack.MAGIC) {
                    reg(id, FacilityKind.RUNE_SCRIBE_DESK, 0, 50, false,
                            ing("academy:grimoire_page", 1), ing("minecraft:gold_ingot", 4),
                            ing("minecraft:amethyst_shard", 4), anchor);
                } else {
                    reg(id, FacilityKind.RUNE_SCRIBE_DESK, 0, 50, false,
                            ing("academy:phase999_shard", 1), ing("minecraft:iron_ingot", 4),
                            ing("minecraft:gold_ingot", 2), anchor);
                }
            } else if (tier == 2) {
                if (tr == ArsenalTrack.SCIENCE) {
                    reg(id, FacilityKind.AIM_ASSEMBLY_MATRIX, 240_000, 120, false,
                            ing("academy:reinforced_alloy", 6), ing("academy:aim_crystal", 4),
                            ing("academy:tactical_chip", 2), anchor);
                } else if (tr == ArsenalTrack.MAGIC) {
                    reg(id, FacilityKind.ALCHEMY_ASTROLABE, 0, 120, false,
                            ing("academy:grimoire_page", 3), ing("minecraft:gold_block", 2),
                            ing("minecraft:amethyst_shard", 8), anchor);
                } else {
                    boolean sci = PHASE999_SCIENCE_T2.contains(id);
                    FacilityKind st = sci ? FacilityKind.AIM_ASSEMBLY_MATRIX : FacilityKind.ALCHEMY_ASTROLABE;
                    double ifCost = sci ? 200_000 : 0;
                    reg(id, st, ifCost, 100, false,
                            ing("academy:phase999_shard", 3), ing("academy:reinforced_alloy", 3),
                            ing("minecraft:diamond", 2), anchor);
                }
            } else if (tier == 3) {
                if (tr == ArsenalTrack.SCIENCE) {
                    reg(id, FacilityKind.PHASE_REPLICATOR, 8_000_000, 600, true,
                            ing("academy:reinforced_alloy", 12), ing("academy:aim_crystal", 8),
                            ing("academy:tactical_chip", 4), ing("minecraft:netherite_ingot", 1), anchor);
                } else if (tr == ArsenalTrack.MAGIC) {
                    reg(id, FacilityKind.ASTRAL_RITUAL_ALTAR, 0, 600, false,
                            ing("academy:grimoire_page", 8), ing("minecraft:gold_block", 4),
                            ing("minecraft:emerald_block", 2), ing("minecraft:netherite_ingot", 1), anchor);
                } else {
                    FacilityKind st = PHASE999_MAGIC_T3.contains(id)
                            ? FacilityKind.ASTRAL_RITUAL_ALTAR : FacilityKind.PHASE_REPLICATOR;
                    double ifCost = st == FacilityKind.PHASE_REPLICATOR ? 10_000_000 : 0;
                    reg(id, st, ifCost, 600, st == FacilityKind.PHASE_REPLICATOR,
                            ing("academy:phase999_shard", 8), ing("academy:grimoire_page", 4),
                            ing("academy:reinforced_alloy", 8), ing("minecraft:netherite_ingot", 1), anchor);
                }
            } else { // Tier 4 (MK-IV Apex - T5 Capped!)
                if (tr == ArsenalTrack.SCIENCE) {
                    reg(id, FacilityKind.TREE_DIAGRAM_FORGE, 35_000_000, 2400, true,
                            ing("academy:aim_singularity_em", 1), ing("academy:aim_singularity_vector", 1),
                            ing("academy:aim_singularity_dm", 1), ing("academy:aim_singularity_thermo", 1),
                            ing("academy:aim_singularity_imag", 1), ing("academy:aim_singularity_tree", 1),
                            ing("minecraft:netherite_ingot", 4), anchor);
                } else if (tr == ArsenalTrack.MAGIC) {
                    reg(id, FacilityKind.SEPHIROTH_FORGE, 0, 2400, false,
                            ing("academy:arcana_crystal_fire", 1), ing("academy:arcana_crystal_water", 1),
                            ing("academy:arcana_crystal_wind", 1), ing("academy:arcana_crystal_earth", 1),
                            ing("academy:arcana_crystal_aether", 1), ing("academy:grimoire_page", 12),
                            ing("minecraft:netherite_ingot", 4), anchor);
                } else { // cube_999
                    reg(id, FacilityKind.SEPHIROTH_FORGE, 0, 2400, false,
                            ing("academy:phase999_shard", 24), ing("academy:aim_singularity_imag", 1),
                            ing("academy:aim_singularity_tree", 1), ing("academy:arcana_crystal_aether", 1),
                            ing("minecraft:nether_star", 2));
                }
            }
        }
    }

    private static IngredientCount thematicAnchor(String id, ArsenalTrack track) {
        return switch (id) {
            // Science
            case "plasma_drill" -> ing("minecraft:golden_pickaxe", 1);
            case "laser_multitool" -> ing("minecraft:blaze_rod", 4);
            case "terrain_leveler" -> ing("minecraft:piston", 4);
            case "phase_deconstructor" -> ing("minecraft:end_crystal", 2);
            case "agr_beam" -> ing("minecraft:bone_block", 4);
            case "bio_capsule" -> ing("minecraft:glass", 8);
            case "cleaner_drone" -> ing("minecraft:hopper", 4);
            case "holo_builder" -> ing("minecraft:scaffolding", 16);
            case "under_line" -> ing("minecraft:spyglass", 2);
            case "coord_beacon" -> ing("minecraft:compass", 2);
            case "spatial_case" -> ing("minecraft:shulker_shell", 2);
            case "grav_board" -> ing("minecraft:phantom_membrane", 4);
            case "optic_cloak" -> ing("minecraft:tinted_glass", 4);
            case "vector_pack" -> ing("minecraft:firework_rocket", 16);
            case "shield_pylon" -> ing("minecraft:shield", 1);
            case "body_crystal" -> ing("minecraft:amethyst_cluster", 2);
            case "aim_jammer" -> ing("minecraft:observer", 4);
            case "phase_anchor" -> ing("minecraft:respawn_anchor", 1);
            case "nitrogen_bomb" -> ing("minecraft:blue_ice", 8);
            case "five_over_rail" -> ing("minecraft:lightning_rod", 4);
            case "singularity_cannon" -> ing("minecraft:nether_star", 1);
            case "kihara_gauntlet" -> ing("minecraft:heavy_weighted_pressure_plate", 2);
            case "hf_katana" -> ing("minecraft:iron_sword", 1);
            case "phase_cleaver" -> ing("minecraft:diamond_sword", 1);
            case "funnel_bits" -> ing("minecraft:dispenser", 4);
            case "powered_suit" -> ing("minecraft:iron_chestplate", 1);
            case "dm_wings_rig" -> ing("minecraft:elytra", 1);
            case "aaa_exosuit" -> ing("minecraft:netherite_chestplate", 1);
            // Magic
            case "gale_sickle" -> ing("minecraft:feather", 12);
            case "opila_seal" -> ing("minecraft:bell", 1);
            case "lotus_wand" -> ing("minecraft:lily_pad", 4);
            case "shichiten_blade" -> ing("minecraft:string", 16);
            case "blasting_rod" -> ing("minecraft:blaze_powder", 12);
            case "ground_shrink_talisman" -> ing("minecraft:ender_pearl", 4);
            case "rune_ward_cards" -> ing("minecraft:paper", 16);
            case "alchemy_architect" -> ing("minecraft:quartz_block", 8);
            case "cathedral_choir" -> ing("minecraft:jukebox", 1);
            case "ascalon_sword" -> ing("minecraft:diamond_sword", 1);
            case "original_grimoire" -> ing("minecraft:enchanted_book", 2);
            case "saint_regalia" -> ing("minecraft:golden_chestplate", 1);
            // Phase-999
            case "ident_disc" -> ing("minecraft:glow_ink_sac", 4);
            case "odm_gear" -> ing("minecraft:chain", 8);
            case "alchemy_watch" -> ing("minecraft:clock", 1);
            case "bamboo_copter" -> ing("minecraft:bamboo", 8);
            case "dragon_radar" -> ing("minecraft:compass", 1);
            case "shinobi_arm" -> ing("minecraft:flint_and_steel", 1);
            case "megaphone" -> ing("minecraft:note_block", 2);
            case "slacker_pillow" -> ing("minecraft:white_wool", 6);
            case "funny_shield" -> ing("minecraft:shield", 1);
            case "slippers" -> ing("minecraft:leather_boots", 1);
            case "beat_speaker" -> ing("minecraft:jukebox", 1);
            case "bat_grapple" -> ing("minecraft:fishing_rod", 1);
            case "rocket_jumper" -> ing("minecraft:tnt", 2);
            case "invis_cloak" -> ing("minecraft:phantom_membrane", 4);
            case "capture_ball" -> ing("minecraft:ender_pearl", 2);
            case "sonic_shoes" -> ing("minecraft:sugar", 16);
            case "lightsaber" -> ing("minecraft:end_rod", 2);
            case "portal_gun" -> ing("minecraft:ender_eye", 4);
            case "gravity_gun" -> ing("minecraft:sticky_piston", 2);
            case "zanpakuto" -> ing("minecraft:iron_sword", 1);
            case "elder_wand" -> ing("minecraft:stick", 4);
            case "one_ring" -> ing("minecraft:gold_block", 1);
            case "chaos_blades" -> ing("minecraft:magma_cream", 4);
            case "master_sword" -> ing("minecraft:diamond_sword", 1);
            case "anywhere_door" -> ing("minecraft:cherry_door", 1);
            case "small_light" -> ing("minecraft:redstone_lamp", 2);
            case "neuralyzer" -> ing("minecraft:spyglass", 1);
            case "vibranium_shield" -> ing("minecraft:shield", 1);
            case "sage_mirror" -> ing("minecraft:glass_pane", 8);
            case "summon_flute" -> ing("minecraft:goat_horn", 1);
            case "gatling_buddha" -> ing("minecraft:crossbow", 2);
            case "rebellion_sword" -> ing("minecraft:iron_sword", 2);
            case "psi_blades" -> ing("minecraft:prismarine_shard", 8);
            case "pulse_rifle" -> ing("minecraft:repeater", 4);
            case "ice_wand" -> ing("minecraft:packed_ice", 8);
            case "shadow_scroll" -> ing("minecraft:paper", 12);
            case "mirage_mirror" -> ing("minecraft:amethyst_shard", 8);
            case "web_shooter" -> ing("minecraft:cobweb", 4);
            case "gate_of_babylon" -> ing("minecraft:gold_block", 6);
            case "time_stop_watch" -> ing("minecraft:clock", 2);
            case "cloak_of_levitation" -> ing("minecraft:red_wool", 8);
            case "hi_nu_shield_wing" -> ing("minecraft:elytra", 1);
            case "senzu_pouch" -> ing("minecraft:golden_apple", 4);
            case "mjolnir" -> ing("minecraft:lightning_rod", 4);
            case "kamen_belt" -> ing("minecraft:redstone_block", 4);
            case "dark_moon_gs" -> ing("minecraft:blue_ice", 12);
            case "sand_of_time" -> ing("minecraft:sand", 16);
            case "hiraishin_kunai" -> ing("minecraft:ender_eye", 4);
            case "excalibur" -> ing("minecraft:golden_sword", 1);
            case "dimension_pocket" -> ing("minecraft:ender_chest", 1);
            default -> track == ArsenalTrack.SCIENCE ? ing("minecraft:redstone_block", 1) : ing("minecraft:lapis_block", 1);
        };
    }

    private static IngredientCount ing(String id, int count) {
        return new IngredientCount(id, count);
    }

    private static void reg(String outId, FacilityKind station, double ifTotal, int ticks, boolean blueprint, IngredientCount... ings) {
        BY_OUTPUT.put(outId, new StationRecipe(outId, 1, station, List.of(ings), ifTotal, ticks, blueprint));
    }

    public static Map<String, StationRecipe> all() {
        ensureInitialized();
        return Collections.unmodifiableMap(BY_OUTPUT);
    }

    public static List<StationRecipe> forStation(FacilityKind station) {
        ensureInitialized();
        List<StationRecipe> list = new ArrayList<>();
        for (StationRecipe r : BY_OUTPUT.values()) {
            if (r.station() == station) list.add(r);
        }
        return list;
    }

    public static List<StationRecipe> forStationIncludingCompatible(FacilityKind station) {
        ensureInitialized();
        List<StationRecipe> list = new ArrayList<>();
        for (StationRecipe r : BY_OUTPUT.values()) {
            if (r.station() == station) list.add(r);
        }
        for (StationRecipe r : BY_OUTPUT.values()) {
            if (r.station() != station && canCraftAt(station, r.station())) list.add(r);
        }
        return list;
    }

    /**
     * Higher-tier multiblock stations on the same track can also execute lower-tier track recipes
     * (e.g. Phase Replicator 3D-prints AIM Assembly Matrix blueprints; Astral Altar chants Rune Desk rituals).
     */
    public static boolean canCraftAt(FacilityKind current, FacilityKind required) {
        if (current == required) return true;
        if (current == FacilityKind.PHASE_REPLICATOR && required == FacilityKind.AIM_ASSEMBLY_MATRIX) return true;
        if (current == FacilityKind.TREE_DIAGRAM_FORGE && (required == FacilityKind.PHASE_REPLICATOR || required == FacilityKind.AIM_ASSEMBLY_MATRIX)) return true;
        if (current == FacilityKind.ASTRAL_RITUAL_ALTAR && (required == FacilityKind.RUNE_SCRIBE_DESK || required == FacilityKind.ALCHEMY_ASTROLABE)) return true;
        return current == FacilityKind.SEPHIROTH_FORGE && (required == FacilityKind.ASTRAL_RITUAL_ALTAR || required == FacilityKind.ALCHEMY_ASTROLABE || required == FacilityKind.RUNE_SCRIBE_DESK);
    }

    public static StationRecipe byOutput(String outputId) {
        ensureInitialized();
        return BY_OUTPUT.get(outputId);
    }

    public static boolean hasIngredients(Player player, StationRecipe recipe) {
        if (player.isCreative()) return true;
        for (IngredientCount ic : recipe.ingredients()) {
            Item item = ic.resolveItem();
            if (item == Items.AIR) return false;
            int found = 0;
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                ItemStack st = player.getInventory().getItem(i);
                if (st.is(item)) found += st.getCount();
            }
            if (found < ic.count()) return false;
        }
        return true;
    }

    public static void consumeIngredients(Player player, StationRecipe recipe) {
        if (player.isCreative()) return;
        for (IngredientCount ic : recipe.ingredients()) {
            Item item = ic.resolveItem();
            int remaining = ic.count();
            for (int i = 0; i < player.getInventory().getContainerSize() && remaining > 0; i++) {
                ItemStack st = player.getInventory().getItem(i);
                if (st.is(item)) {
                    int take = Math.min(remaining, st.getCount());
                    st.shrink(take);
                    remaining -= take;
                }
            }
        }
    }
}
