package cn.academy.port.city;

import cn.academy.port.agri.AgriCatalog;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;

/**
 * Pure-JVM regression gate for:
 * - Zero half-sliced buildings around D7 plaza, D15 CitySampleRoute, grand_complex, and CityTransit concourses;
 * - D7/D20 template diversity (>4 variants);
 * - All 14 new furniture asset pipelines (textures, models, blockstates, loot tables, lang);
 * - All 10 L1-L4 city chest loot tables and CityLootTables sparsity/tier assignment.
 */
public final class CityArchitectureLootRegressionTest {
    private static int checks;

    private static void check(boolean cond, String msg) {
        checks++;
        if (!cond) throw new AssertionError(msg);
    }

    private static boolean overlaps(int ax, int az, int aw, int ad, int bx, int bz, int bw, int bd) {
        return ax < bx + bw && ax + aw > bx && az < bz + bd && az + ad > bz;
    }

    public static void main(String[] args) throws Exception {
        long seed = 20261103L;

        // 1. Zero sliced half-buildings around D7 plaza, D15 plaza/walk, grand_complex, and station concourses
        for (int row = 0; row < 5; row++) for (int col = 0; col < 5; col++) {
            int left = -CityPlan.HALF + col * CityPlan.CELL;
            int north = -CityPlan.HALF + row * CityPlan.CELL;
            int d = CityPlan.district(left + 400, north + 400);
            if (d < 1 || d > 20) continue;
            for (int bx = 0; bx < 12; bx++) for (int bz = 0; bz < 12; bz++) {
                int ox = left + 24 + bx * 64, oz = north + 24 + bz * 64;
                boolean reservedZone = (d == 7 && overlaps(ox, oz, 48, 48, -96, -96, 192, 192))
                        || overlaps(ox, oz, 48, 48, -97, 548, 65, 44)
                        || overlaps(ox, oz, 48, 48, CityTemplateSites.COMPLEX_X, CityTemplateSites.COMPLEX_Z,
                                CityTemplateSites.COMPLEX_WIDTH, CityTemplateSites.COMPLEX_DEPTH)
                        || CityTransit.overlapsLot(ox, oz, 48, 48);
                if (!reservedZone) continue;
                for (int dx = 0; dx < 48; dx += 4) for (int dz = 0; dz < 48; dz += 4) {
                    var s = CityPlan.sample(seed, ox + dx, oz + dz);
                    check(s.kind() != CityPlan.Kind.BUILDING,
                            "Half-sliced BUILDING inside reserved lot D" + d + " at " + (ox + dx) + "," + (oz + dz));
                }
            }
        }

        // 2. D7 and D20 template sites must unlock >4 distinct variants
        Set<String> d7Variants = new HashSet<>();
        Set<String> d20Variants = new HashSet<>();
        for (int z = -400; z < 400; z += 16) for (int x = -2000; x < 400; x += 16) {
            var site = CityTemplateSites.at(seed, x, z);
            if (site == null || site.id().equals("grand_complex")) continue;
            int d = CityPlan.district(x, z);
            String suffix = site.id().substring(site.id().lastIndexOf('_') + 1);
            if (d == 7) d7Variants.add(suffix);
            if (d == 20) d20Variants.add(suffix);
        }
        check(d7Variants.size() > 4, "D7 must exceed legacy 4-variant cap, got " + d7Variants);
        check(d20Variants.size() > 4, "D20 must exceed legacy 4-variant cap, got " + d20Variants);

        // 3. Verify all 14 new furniture textures, models, blockstates, loot tables & translations
        Path res = Path.of("src/main/resources");
        if (!Files.isDirectory(res)) res = Path.of("source/src/main/resources");
        Path assets = res.resolve("assets/academy");
        Path data = res.resolve("data/academy");

        List<String> newTextures = List.of(
                "interior_vending", "interior_fridge", "interior_safe", "interior_biopod",
                "interior_holo", "interior_server", "interior_blackboard", "interior_foliage", "interior_warm_wood"
        );
        for (String tex : newTextures) {
            Path p = assets.resolve("textures/blocks/city/" + tex + ".png");
            check(Files.isRegularFile(p), "Missing furniture texture: " + p);
            var img = ImageIO.read(p.toFile());
            check(img != null && img.getWidth() == 64 && img.getHeight() == 64, "Expected 64x64 texture at " + p);
        }

        JsonObject zhCn = JsonParser.parseString(Files.readString(assets.resolve("lang/zh_cn.json"))).getAsJsonObject();
        JsonObject enUs = JsonParser.parseString(Files.readString(assets.resolve("lang/en_us.json"))).getAsJsonObject();

        List<String> newFurniture = List.of(
                "vending_machine", "display_fridge", "retail_shelf", "security_safe", "bio_pod", "holo_table",
                "server_cabinet", "blackboard", "kitchen_hood", "wall_shelf", "cafe_counter", "bar_stool",
                "tall_potted_plant", "room_divider", "wall_sconce", "bollard_light"
        );
        for (String id : newFurniture) {
            String full = "city_" + id;
            check(Files.isRegularFile(assets.resolve("blockstates/" + full + ".json")), "Missing blockstate " + full);
            JsonObject bm = JsonParser.parseString(Files.readString(assets.resolve("models/block/" + full + ".json"))).getAsJsonObject();
            check(bm.has("elements") && bm.getAsJsonArray("elements").size() > 0, "Invalid block model " + full);
            check(Files.isRegularFile(assets.resolve("models/item/" + full + ".json")), "Missing item model " + full);
            check(Files.isRegularFile(data.resolve("loot_table/blocks/" + full + ".json")), "Missing block loot " + full);
            check(zhCn.has("block.academy." + full), "zh_cn missing " + full);
            check(enUs.has("block.academy." + full), "en_us missing " + full);
        }

        // 4. Validate all 10 chest loot tables, nested armor set tables, over-level enchants & ultra-rare mythic odds
        Set<String> validItems = buildValidItemRegistry(assets);
        List<String> allTables = new java.util.ArrayList<>(CityLootTables.ALL_IDS);
        allTables.add("sets/black_gold_armor_set");
        allTables.add("sets/special_police_armor_set");
        Set<String> highEnchTables = new HashSet<>();
        for (String tableId : allTables) {
            Path p = data.resolve("loot_table/chests/city/" + tableId + ".json");
            check(Files.isRegularFile(p), "Missing loot table: " + p);
            JsonObject lt = JsonParser.parseString(Files.readString(p)).getAsJsonObject();
            check("minecraft:chest".equals(lt.get("type").getAsString()), "Loot table type must be minecraft:chest: " + tableId);
            boolean hasOverLevel = false;
            boolean hasMythicPool = false;
            for (JsonElement poolEl : lt.getAsJsonArray("pools")) {
                long poolTotalWeight = 0;
                long poolNonEmptyWeight = 0;
                boolean sawAscalon = false;
                for (JsonElement entryEl : poolEl.getAsJsonObject().getAsJsonArray("entries")) {
                    JsonObject entry = entryEl.getAsJsonObject();
                    String type = entry.get("type").getAsString();
                    int w = entry.has("weight") ? entry.get("weight").getAsInt() : 1;
                    poolTotalWeight += w;
                    if (!"minecraft:empty".equals(type)) poolNonEmptyWeight += w;
                    if ("minecraft:item".equals(type)) {
                        String itemId = entry.get("name").getAsString();
                        check(validItems.contains(itemId), "Unknown item ID in " + tableId + ": " + itemId);
                        if ("aca_omnitrix:ascalon".equals(itemId)) sawAscalon = true;
                        if (entry.has("functions")) {
                            for (JsonElement fnEl : entry.getAsJsonArray("functions")) {
                                JsonObject fn = fnEl.getAsJsonObject();
                                if ("minecraft:set_enchantments".equals(fn.get("function").getAsString())) {
                                    JsonObject enchs = fn.getAsJsonObject("enchantments");
                                    for (var me : enchs.entrySet()) {
                                        int lvl = me.getValue().getAsInt();
                                        if (lvl >= 6) hasOverLevel = true;
                                        if ("minecraft:quick_charge".equals(me.getKey())) check(lvl <= 4, "quick_charge must stay <= 4 in " + tableId);
                                        if ("minecraft:wind_burst".equals(me.getKey())) check(lvl <= 3, "wind_burst must stay <= 3 in " + tableId);
                                        if ("minecraft:swift_sneak".equals(me.getKey())) check(lvl <= 4, "swift_sneak must stay <= 4 in " + tableId);
                                    }
                                }
                            }
                        }
                    } else if ("minecraft:loot_table".equals(type)) {
                        String ref = entry.get("value").getAsString();
                        check(ref.startsWith("academy:"), "Nested loot table must stay under academy namespace: " + ref);
                        Path nestedPath = data.resolve("loot_table/" + ref.substring("academy:".length()) + ".json");
                        check(Files.isRegularFile(nestedPath), "Missing nested loot table " + ref + " from " + tableId);
                    }
                }
                if (sawAscalon) {
                    double rate = poolTotalWeight > 0 ? (double) poolNonEmptyWeight / poolTotalWeight : 1.0;
                    check(rate > 0.0 && rate < 0.02, "Mythic pool drop rate must stay < 2% in " + tableId + ", got " + rate);
                    hasMythicPool = true;
                }
            }
            if (hasOverLevel) highEnchTables.add(tableId);
            if ("elite_safe_lab".equals(tableId) || "elite_safe_hangar".equals(tableId) || "landmark_treasure".equals(tableId)) {
                check(hasMythicPool, "High-tier safe/treasure table missing ultra-rare mythic pool: " + tableId);
            }
        }
        check(highEnchTables.containsAll(List.of("school_library", "elite_safe_lab", "elite_safe_hangar", "landmark_treasure")),
                "Missing over-level enchantments in expected tables: " + highEnchTables);

        // 5. Verify CityLootTables sparsity & L3/L4 targeting
        int l1Filled = 0;
        for (int i = 0; i < 500; i++) {
            var resLoot = CityLootTables.assign("procedural:100:100", "residential", "卧室 / BEDROOM",
                    "bedside", 0, 4, new BlockPos(100 + i, 0, 100 + (i * 3)), seed);
            if (resLoot.isPresent()) {
                check(resLoot.get().equals(CityLootTables.DAILY_RESIDENTIAL), "Residential bedside must map to DAILY_RESIDENTIAL");
                l1Filled++;
            }
        }
        check(l1Filled >= 140 && l1Filled <= 260, "Expected ~40% L1 fill rate across 500 boxes, got " + l1Filled);

        check(CityLootTables.assign("procedural:100:100", "lab", "实验室 / LABORATORY",
                "security_safe", 3, 4, new BlockPos(110, 12, 110), seed)
                .map(CityLootTables.ELITE_SAFE_LAB::equals).orElse(false), "Lab safe must bind ELITE_SAFE_LAB");
        check(CityLootTables.assign("special:mech_hangar:100:100", "hangar", "整备库 / HANGAR",
                "security_safe", 1, 2, new BlockPos(120, 5, 120), seed)
                .map(CityLootTables.ELITE_SAFE_HANGAR::equals).orElse(false), "Hangar safe must bind ELITE_SAFE_HANGAR");
        check(CityLootTables.assign("special:dark_abandoned:100:100", "lab", "暗部遗址 / ARCHIVE",
                "security_safe", 2, 3, new BlockPos(130, 10, 130), seed)
                .map(CityLootTables.LANDMARK_TREASURE::equals).orElse(false), "Dark-side safe must bind LANDMARK_TREASURE");

        // 6. Verify emissive 3D light models, angled furniture geometry, connected variants & corner streetlamps
        for (String emissiveModel : List.of(
                "city_interior_lamp", "city_wall_light", "city_wall_sconce", "city_bollard_light",
                "ceiling_light", "neon_cyan", "lit_window", "city_wall_monitor", "city_kitchen_hood")) {
            String json = Files.readString(assets.resolve("models/block/" + emissiveModel + ".json"));
            check(json.contains("\"neoforge_data\"") && json.contains("\"block_light\""),
                    "Emissive model missing neoforge_data block_light: " + emissiveModel);
        }
        int rotatedModels = 0;
        for (String modelName : List.of("city_chair", "city_sofa", "city_bench", "city_study_desk", "city_lab_bench",
                "city_security_safe", "city_bio_pod", "city_holo_table", "city_kitchen_hood", "city_wall_shelf")) {
            String json = Files.readString(assets.resolve("models/block/" + modelName + ".json"));
            if (json.contains("\"rotation\"")) rotatedModels++;
        }
        check(rotatedModels >= 6, "Expected >= 6 sculpted furniture models with angled geometry, got " + rotatedModels);
        for (String connId : List.of("cafe_counter", "counter", "sofa", "blackboard", "retail_shelf", "room_divider")) {
            String bs = Files.readString(assets.resolve("blockstates/city_" + connId + ".json"));
            check(bs.contains("part=single") && bs.contains("part=left") && bs.contains("part=middle") && bs.contains("part=right"),
                    "Connectable blockstate missing PART variants: " + connId);
            for (String suffix : List.of("_left", "_middle", "_right")) {
                check(Files.isRegularFile(assets.resolve("models/block/city_" + connId + suffix + ".json")),
                        "Missing connected furniture model: city_" + connId + suffix);
            }
        }
        int cornerArms = 0;
        for (int row = 0; row < 5; row++) for (int col = 0; col < 5; col++) {
            int left = -CityPlan.HALF + col * CityPlan.CELL, north = -CityPlan.HALF + row * CityPlan.CELL;
            int d = CityPlan.district(left + 400, north + 400);
            if (d < 1 || d > 20 || d == 15) continue;
            for (int bx = 0; bx < 12; bx++) for (int bz = 0; bz < 12; bz++) {
                int xArm = left + 12 + bx * 64 + 9, zArm = north + 12 + bz * 64 + 13;
                var arm = CityNeighborhoodProps.at(seed, xArm, zArm);
                if (arm != null && "academy:ceiling_light".equals(arm.block(4))) {
                    check(arm.block(0) == null && arm.block(1) == null && arm.block(2) == null,
                            "Corner lamp arm must keep sidewalk headroom clear at " + xArm + "," + zArm);
                    check(CityNeighborhoodProps.at(seed, xArm - 1, zArm) == null,
                            "Outer sidewalk lane must remain clear next to corner arm at " + xArm + "," + zArm);
                    cornerArms++;
                }
            }
        }
        check(cornerArms > 100, "Expected corner streetlamp arms across D1-D20, got " + cornerArms);

        System.out.println("PASS CityArchitectureLootRegressionTest (" + checks + " checks; d7Variants="
                + d7Variants.size() + " d20Variants=" + d20Variants.size() + " l1Fill=" + l1Filled + "/500 cornerArms=" + cornerArms + ")");
    }

    private static Set<String> buildValidItemRegistry(Path assets) throws Exception {
        Set<String> ids = new HashSet<>(Set.of(
                "minecraft:paper", "minecraft:book", "minecraft:bone_meal", "minecraft:honey_bottle",
                "minecraft:golden_apple", "minecraft:enchanted_golden_apple", "minecraft:totem_of_undying",
                "minecraft:experience_bottle", "minecraft:bread", "minecraft:cooked_beef",
                "minecraft:cooked_porkchop", "minecraft:baked_potato", "minecraft:cooked_salmon",
                "minecraft:pumpkin_pie", "minecraft:cake", "minecraft:sweet_berries",
                "minecraft:golden_carrot", "minecraft:glistering_melon_slice", "minecraft:torch",
                "minecraft:iron_ingot", "minecraft:gold_ingot", "minecraft:copper_ingot",
                "minecraft:coal", "minecraft:redstone", "minecraft:lapis_lazuli", "minecraft:amethyst_shard",
                "minecraft:bucket", "minecraft:milk_bucket", "minecraft:clock", "minecraft:compass",
                "minecraft:spyglass", "minecraft:name_tag", "minecraft:lead", "minecraft:shears",
                "minecraft:saddle", "minecraft:ender_pearl", "minecraft:firework_rocket",
                "minecraft:emerald", "minecraft:diamond", "minecraft:netherite_scrap",
                "minecraft:netherite_ingot", "minecraft:obsidian", "minecraft:ender_chest",
                "minecraft:netherite_sword", "minecraft:netherite_pickaxe", "minecraft:netherite_axe",
                "minecraft:netherite_helmet", "minecraft:netherite_chestplate",
                "minecraft:netherite_leggings", "minecraft:netherite_boots",
                "minecraft:bow", "minecraft:crossbow", "minecraft:mace", "minecraft:trident", "minecraft:elytra",
                "academy:city_coin", "academy:portable_developer", "academy:induction_factor",
                "academy:magnetic_coil", "academy:coin", "academy:needle", "academy:iron_sand",
                "academy:silbarn", "academy:fish_computer", "academy:energy_unit",
                "academy:crystal_low", "academy:crystal_normal", "academy:crystal_pure",
                "academy:constraint_ingot", "academy:constraint_plate", "academy:imag_silicon_ingot",
                "academy:wafer", "academy:reso_crystal", "academy:calc_chip", "academy:data_chip",
                "academy:brain_component", "academy:energy_convert_component", "academy:reinforced_iron_plate",
                "academy:matrix_core_0", "academy:matrix_core_1", "academy:matrix_core_2",
                "academy:wireless_node_basic", "academy:wireless_node_standard",
                "academy:light_cell", "academy:heavy_cell",
                "academy:g01_energy_magazine", "academy:g02_energy_magazine", "academy:g03_energy_magazine",
                "academy:v03_campus_scooter_crate", "academy:v04_patrol_suv_crate",
                "academy:hydroponic_planter", "academy:prep_board", "academy:induction_cooker",
                "academy:black_gold_helmet", "academy:black_gold_chestplate",
                "academy:black_gold_leggings", "academy:black_gold_boots",
                "academy:special_police_helmet", "academy:special_police_chestplate",
                "academy:special_police_leggings", "academy:special_police_boots",
                "aca_omnitrix:ascalon", "aca_omnitrix:omnitrix", "aca_omnitrix:alien_x_watch",
                "aca_infinity:sanctuary_beacon",
                "acamech:atlas_crate", "acamech:aether_crate", "acamech:seraph_crate"
        ));
        for (var crop : AgriCatalog.CROPS) {
            ids.add("academy:" + crop.seedId());
            ids.add("academy:" + crop.produceId());
        }
        for (var tree : AgriCatalog.TREES) {
            ids.add("academy:" + tree.saplingId());
            for (var fruit : tree.fruits()) ids.add("academy:" + fruit.id());
        }
        JsonObject catalog = JsonParser.parseString(Files.readString(assets.resolve("city/catalog.json"))).getAsJsonObject();
        for (JsonElement el : catalog.getAsJsonArray("goods")) {
            ids.add("academy:" + el.getAsJsonObject().get("id").getAsString());
        }
        return ids;
    }
}
