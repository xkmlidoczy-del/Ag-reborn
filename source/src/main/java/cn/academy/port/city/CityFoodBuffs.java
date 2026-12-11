package cn.academy.port.city;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Pure-Java culinary buff & Academy City Esper CP recovery definitions for all 50 city foods.
 * No Minecraft runtime imports so pure-JVM unit tests can validate catalog completeness.
 */
public final class CityFoodBuffs {
    public record BuffSpec(int cpRestore, int overloadRelief, String effectKey, int durationTicks, int amplifier) {}

    private static final BuffSpec DEFAULT = new BuffSpec(80, 10, "speed", 200, 0);
    private static final Map<String, BuffSpec> SPECS;

    static {
        Map<String, BuffSpec> m = new LinkedHashMap<>();

        // --- MEAL (12): hearty bento / rice bowls / noodles (+200..260 CP, +15..30 overload cooling) ---
        m.put("curry_chicken_rice",          new BuffSpec(240, 20, "strength",     300, 0));
        m.put("teriyaki_chicken_bento",      new BuffSpec(230, 20, "regeneration", 200, 0));
        m.put("oyakodon",                    new BuffSpec(220, 22, "regeneration", 220, 0));
        m.put("mushroom_beef_rice",          new BuffSpec(250, 20, "resistance",   360, 0));
        m.put("vegetable_tofu_rice",         new BuffSpec(210, 30, "regeneration", 240, 0));
        m.put("salted_mackerel_bento",       new BuffSpec(230, 25, "resistance",   340, 0));
        m.put("soy_sauce_ramen",             new BuffSpec(220, 20, "haste",        320, 0));
        m.put("beef_yakisoba",               new BuffSpec(250, 18, "strength",     300, 0));
        m.put("fried_dumpling_set",          new BuffSpec(220, 18, "absorption",   300, 0));
        m.put("black_pepper_beef_box",       new BuffSpec(260, 20, "strength",     340, 0));
        m.put("herb_chicken_pasta",          new BuffSpec(230, 24, "regeneration", 220, 0));
        m.put("lemon_grilled_fish_rice",     new BuffSpec(240, 28, "resistance",   360, 0));

        // --- LIGHT (15): bowls / skewers / sandwiches / wraps / salads (+105..150 CP) ---
        m.put("tomato_egg_udon",             new BuffSpec(145, 18, "regeneration", 200, 0));
        m.put("cream_corn_soup",             new BuffSpec(140, 22, "regeneration", 220, 0));
        m.put("takoyaki",                    new BuffSpec(125, 14, "haste",        240, 0));
        m.put("scallion_chicken_skewer",     new BuffSpec(135, 12, "strength",     220, 0));
        m.put("soy_grilled_corn",            new BuffSpec(120, 15, "speed",        240, 0));
        m.put("fried_tofu_rice_cake",        new BuffSpec(130, 16, "absorption",   240, 0));
        m.put("salmon_onigiri",              new BuffSpec(135, 18, "speed",        260, 0));
        m.put("ume_onigiri",                 new BuffSpec(130, 24, "haste",        260, 0));
        m.put("tamago_sandwich",             new BuffSpec(125, 15, "regeneration", 180, 0));
        m.put("chilled_soba_box",            new BuffSpec(140, 25, "speed",        280, 0));
        m.put("ham_cheese_croissant",        new BuffSpec(135, 14, "absorption",   240, 0));
        m.put("mushroom_toast",              new BuffSpec(125, 16, "haste",        220, 0));
        m.put("roast_chicken_vegetable_wrap",new BuffSpec(150, 20, "speed",        280, 0));
        m.put("chickpea_salad_box",          new BuffSpec(140, 25, "regeneration", 220, 0));
        m.put("cheese_toast",                new BuffSpec(115, 14, "absorption",   220, 0));

        // --- SNACK (13): pastries / sweets / crackers (+55..95 CP) ---
        m.put("taiyaki",                     new BuffSpec(80, 12, "speed",         200, 0));
        m.put("kinako_dango",                new BuffSpec(75, 15, "jump",          240, 0));
        m.put("nori_rice_cracker",           new BuffSpec(65, 10, "haste",         200, 0));
        m.put("butter_potato_chips",         new BuffSpec(60,  8, "speed",         180, 0));
        m.put("pudding_cup",                 new BuffSpec(85, 18, "regeneration",  160, 0));
        m.put("maglev_sandwich_biscuit",     new BuffSpec(95, 16, "speed",         260, 0));
        m.put("strawberry_shortcake",        new BuffSpec(90, 20, "regeneration",  180, 0));
        m.put("matcha_roll",                 new BuffSpec(90, 22, "haste",         240, 0));
        m.put("purple_sweet_potato_mont_blanc", new BuffSpec(95, 18, "absorption", 240, 0));
        m.put("caramel_waffle",              new BuffSpec(75, 12, "speed",         220, 0));
        m.put("windmill_cookie",             new BuffSpec(70, 15, "luck",          300, 0));
        m.put("dried_fruit_nuts",            new BuffSpec(85, 14, "haste",         240, 0));
        m.put("freeze_dried_berry",          new BuffSpec(70, 16, "jump",          220, 0));

        // --- DRINK (10): specialized CP recovery & overload cooling (+150..240 CP, -35..65 overload) ---
        m.put("campus_milk",                 new BuffSpec(150, 35, "regeneration",  180, 0));
        m.put("training_barley_tea",         new BuffSpec(175, 50, "haste",         280, 0));
        m.put("ginger_soda",                 new BuffSpec(165, 40, "haste",         260, 0));
        m.put("probiotic_drink",             new BuffSpec(160, 42, "regeneration",  200, 0));
        m.put("yuzu_soda",                   new BuffSpec(185, 52, "speed",         280, 0));
        m.put("iced_latte",                  new BuffSpec(220, 40, "speed",         320, 0));
        m.put("osmanthus_oolong",            new BuffSpec(210, 60, "regeneration",  220, 0));
        m.put("hojicha_milkshake",           new BuffSpec(195, 45, "regeneration",  200, 0));
        m.put("orange_electrolyte_water",    new BuffSpec(240, 65, "speed",         340, 0));
        m.put("cold_brew_green_tea",         new BuffSpec(220, 60, "haste",         320, 0));

        SPECS = Collections.unmodifiableMap(m);
    }

    private CityFoodBuffs() {}

    public static BuffSpec forFood(String id) {
        return SPECS.getOrDefault(id, DEFAULT);
    }

    public static Map<String, BuffSpec> all() {
        return SPECS;
    }
}
