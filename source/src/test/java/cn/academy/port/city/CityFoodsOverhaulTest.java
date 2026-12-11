package cn.academy.port.city;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;

/** Pure JVM structural & asset integrity tests for Stage 3 50 city foods overhaul and kitchen stations. */
public final class CityFoodsOverhaulTest {
    private static int checks;

    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError("FAIL: " + msg);
        checks++;
    }

    private static JsonObject readJson(Path path) throws Exception {
        check(Files.isRegularFile(path), "Missing JSON: " + path);
        return JsonParser.parseString(Files.readString(path)).getAsJsonObject();
    }

    private static void checkPng16(Path path) throws Exception {
        check(Files.isRegularFile(path), "Missing PNG: " + path);
        var img = ImageIO.read(path.toFile());
        check(img != null && img.getWidth() == 16 && img.getHeight() == 16,
                "Expected 16x16 PNG at " + path);
    }

    public static void main(String[] args) throws Exception {
        Path res = Path.of("src/main/resources");
        if (!Files.isDirectory(res)) {
            res = Path.of("source/src/main/resources");
        }
        Path assets = res.resolve("assets/academy");
        Path dataAcademy = res.resolve("data/academy");

        JsonObject catalog = readJson(assets.resolve("city/catalog.json"));
        List<String> foodIds = new ArrayList<>();
        for (JsonElement el : catalog.getAsJsonArray("goods")) {
            JsonObject g = el.getAsJsonObject();
            if (g.has("tier")) {
                foodIds.add(g.get("id").getAsString());
            }
        }
        check(foodIds.size() == 50, "Expected 50 foods in catalog.json, found " + foodIds.size());
        check(CityFoodBuffs.all().size() == 50, "Expected 50 entries in CityFoodBuffs");

        for (String fid : foodIds) {
            check(CityFoodBuffs.all().containsKey(fid), "CityFoodBuffs missing food: " + fid);
            var buff = CityFoodBuffs.forFood(fid);
            check(buff.cpRestore() > 0 && buff.durationTicks() > 0, "Positive buff for " + fid);

            checkPng16(assets.resolve("textures/items/city/" + fid + ".png"));
            JsonObject recipe = readJson(dataAcademy.resolve("recipe/city_food_" + fid + ".json"));
            check(("academy:" + fid).equals(recipe.getAsJsonObject("result").get("id").getAsString()),
                    "Recipe result matches academy:" + fid);
        }

        // Kitchen stations
        readJson(assets.resolve("blockstates/prep_board.json"));
        readJson(assets.resolve("models/block/prep_board.json"));
        readJson(assets.resolve("models/item/prep_board.json"));
        checkPng16(assets.resolve("textures/block/prep_board_top.png"));
        checkPng16(assets.resolve("textures/block/prep_board_side.png"));
        readJson(dataAcademy.resolve("loot_table/blocks/prep_board.json"));
        readJson(dataAcademy.resolve("recipe/prep_board.json"));

        readJson(assets.resolve("blockstates/induction_cooker.json"));
        readJson(assets.resolve("models/block/induction_cooker.json"));
        readJson(assets.resolve("models/block/induction_cooker_lit.json"));
        readJson(assets.resolve("models/item/induction_cooker.json"));
        for (String sfx : new String[]{"top", "top_lit", "front", "front_lit", "side", "bottom"}) {
            checkPng16(assets.resolve("textures/block/induction_cooker_" + sfx + ".png"));
        }
        readJson(dataAcademy.resolve("loot_table/blocks/induction_cooker.json"));
        readJson(dataAcademy.resolve("recipe/induction_cooker.json"));

        JsonObject zhCn = readJson(assets.resolve("lang/zh_cn.json"));
        JsonObject enUs = readJson(assets.resolve("lang/en_us.json"));
        for (String k : new String[]{
                "block.academy.prep_board",
                "block.academy.induction_cooker",
                "academy.city_food.tip.cp",
                "academy.city_food.tip.overload"
        }) {
            check(zhCn.has(k), "zh_cn missing " + k);
            check(enUs.has(k), "en_us missing " + k);
        }

        System.out.println("CityFoodsOverhaulTest PASS (" + checks + " checks)");
    }
}
