package cn.academy.port.agri;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import javax.imageio.ImageIO;

/** Pure JVM structural & asset integrity tests for Stage 2 companion crops, fruit trees, and Hydroponic Planter. */
public final class AgriCatalogTest {
    private static int checks;

    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError("FAIL: " + msg);
        checks++;
    }

    private static JsonObject readJson(Path path) throws Exception {
        check(Files.isRegularFile(path), "Missing JSON file: " + path);
        return JsonParser.parseString(Files.readString(path)).getAsJsonObject();
    }

    private static void checkPng16(Path path) throws Exception {
        checkPngSize(path, 16);
    }

    private static void checkPng32(Path path) throws Exception {
        checkPngSize(path, 32);
    }

    private static void checkPngSize(Path path, int expected) throws Exception {
        check(Files.isRegularFile(path), "Missing PNG texture: " + path);
        var img = ImageIO.read(path.toFile());
        check(img != null && img.getWidth() == expected && img.getHeight() == expected,
                "Expected " + expected + "x" + expected + " PNG at " + path);
    }

    public static void main(String[] args) throws Exception {
        Path res = Path.of("src/main/resources");
        if (!Files.isDirectory(res)) {
            res = Path.of("source/src/main/resources");
        }
        check(Files.isDirectory(res), "Located resources dir: " + res);

        Path assets = res.resolve("assets/academy");
        Path dataAcademy = res.resolve("data/academy");

        check(AgriCatalog.CROPS.size() == 12, "Must define 12 core crops");
        check(AgriCatalog.TREES.size() == 3, "Must define 3 fruit trees");

        JsonObject zhCn = readJson(assets.resolve("lang/zh_cn.json"));
        JsonObject enUs = readJson(assets.resolve("lang/en_us.json"));

        Set<String> seenCropIds = new HashSet<>();
        Set<String> seenItemIds = new HashSet<>();

        for (var c : AgriCatalog.CROPS) {
            check(seenCropIds.add(c.id()), "Duplicate crop id: " + c.id());
            seenItemIds.add(c.seedId());
            seenItemIds.add(c.produceId());

            String cblock = c.cropBlockId();
            var bs = readJson(assets.resolve("blockstates/" + cblock + ".json"));
            check(bs.has("variants") && bs.getAsJsonObject("variants").size() == 4,
                    "4 age variants in blockstate for " + cblock);

            for (int st = 0; st < 4; st++) {
                readJson(assets.resolve("models/block/" + c.id() + "_stage" + st + ".json"));
                checkPng16(assets.resolve("textures/block/" + c.id() + "_stage" + st + ".png"));
            }

            readJson(assets.resolve("models/item/" + c.seedId() + ".json"));
            checkPng16(assets.resolve("textures/item/" + c.seedId() + ".png"));
            if (!c.seedIsProduce()) {
                readJson(assets.resolve("models/item/" + c.produceId() + ".json"));
                checkPng16(assets.resolve("textures/item/" + c.produceId() + ".png"));
            }

            readJson(dataAcademy.resolve("loot_table/blocks/" + cblock + ".json"));
            readJson(res.resolve("data/c/tags/item/crops/" + c.id() + ".json"));

            check(zhCn.has("block.academy." + cblock), "zh_cn key block.academy." + cblock);
            check(enUs.has("block.academy." + cblock), "en_us key block.academy." + cblock);
            check(zhCn.has("item.academy." + c.seedId()), "zh_cn key item.academy." + c.seedId());
            check(enUs.has("item.academy." + c.produceId()), "en_us key item.academy." + c.produceId());
        }
        check(seenItemIds.size() >= 22, "Distinct crop seeds/produce items registered");

        for (var t : AgriCatalog.TREES) {
            readJson(assets.resolve("blockstates/" + t.saplingId() + ".json"));
            readJson(assets.resolve("models/block/" + t.saplingId() + ".json"));
            readJson(assets.resolve("models/item/" + t.saplingId() + ".json"));
            checkPng16(assets.resolve("textures/block/" + t.saplingId() + ".png"));
            checkPng16(assets.resolve("textures/item/" + t.saplingId() + ".png"));
            readJson(dataAcademy.resolve("loot_table/blocks/" + t.saplingId() + ".json"));

            var leafBs = readJson(assets.resolve("blockstates/" + t.leavesId() + ".json"));
            check(leafBs.has("variants") && leafBs.getAsJsonObject("variants").size() == 3,
                    "3 fruit_age variants for " + t.leavesId());
            for (int st = 0; st < 3; st++) {
                readJson(assets.resolve("models/block/" + t.leavesId() + "_stage" + st + ".json"));
                checkPng16(assets.resolve("textures/block/" + t.leavesId() + "_stage" + st + ".png"));
            }
            readJson(assets.resolve("models/item/" + t.leavesId() + ".json"));
            readJson(dataAcademy.resolve("loot_table/blocks/" + t.leavesId() + ".json"));

            readJson(dataAcademy.resolve("worldgen/configured_feature/" + t.featureId() + ".json"));
            readJson(dataAcademy.resolve("worldgen/placed_feature/" + t.featureId() + ".json"));

            for (var f : t.fruits()) {
                readJson(assets.resolve("models/item/" + f.id() + ".json"));
                checkPng16(assets.resolve("textures/item/" + f.id() + ".png"));
                check(zhCn.has("item.academy." + f.id()), "zh_cn key item.academy." + f.id());
                check(enUs.has("item.academy." + f.id()), "en_us key item.academy." + f.id());
            }
        }

        // Hydroponic Planter & shared data checks
        readJson(assets.resolve("blockstates/hydroponic_planter.json"));
        readJson(assets.resolve("models/block/hydroponic_planter.json"));
        readJson(assets.resolve("models/block/hydroponic_planter_lit.json"));
        readJson(assets.resolve("models/item/hydroponic_planter.json"));
        for (String sfx : new String[]{"top", "top_lit", "side", "side_lit", "bottom"}) {
            checkPng32(assets.resolve("textures/block/hydroponic_planter_" + sfx + ".png"));
        }
        readJson(dataAcademy.resolve("loot_table/blocks/hydroponic_planter.json"));
        readJson(dataAcademy.resolve("recipe/hydroponic_planter.json"));
        readJson(dataAcademy.resolve("neoforge/biome_modifier/agri_worldgen.json"));

        for (String wf : new String[]{"wild_temperate_crops", "wild_warm_crops", "wild_wetland_rice"}) {
            readJson(dataAcademy.resolve("worldgen/configured_feature/" + wf + ".json"));
            readJson(dataAcademy.resolve("worldgen/placed_feature/" + wf + ".json"));
        }

        for (String tag : new String[]{
                "data/c/tags/item/seeds.json",
                "data/c/tags/item/crops.json",
                "data/c/tags/item/foods.json",
                "data/c/tags/item/foods/fruit.json",
                "data/c/tags/item/foods/vegetable.json",
                "data/c/tags/item/foods/grain.json",
                "data/minecraft/tags/block/crops.json",
                "data/minecraft/tags/block/saplings.json",
                "data/minecraft/tags/block/leaves.json",
                "data/minecraft/tags/item/saplings.json",
                "data/minecraft/tags/item/leaves.json"
        }) {
            readJson(res.resolve(tag));
        }

        System.out.println("AgriCatalogTest PASS (" + checks + " checks)");
    }
}
