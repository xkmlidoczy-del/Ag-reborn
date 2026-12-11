package cn.academy.port.agri;

import java.util.List;

/** Pure-Java catalog for Academy City companion crops and fruit trees (safe for pure-JVM tests). */
public final class AgriCatalog {
    public enum CropKind {
        STANDARD,
        PADDY,
        TALL,
        BUSH_REPEAT,
        ROOT,
        PERENNIAL
    }

    public record CropSpec(
            String id,
            String zhName,
            String enName,
            CropKind kind,
            String seedId,
            String seedZhName,
            String seedEnName,
            String produceId,
            String produceZhName,
            String produceEnName,
            int nutrition,
            float saturation,
            int resetAge,
            boolean edibleProduce,
            boolean seedIsProduce
    ) {
        public String cropBlockId() {
            return id + "_crop";
        }
    }

    public record FruitSpec(String id, String zhName, String enName, int nutrition, float saturation, boolean edible) {}

    public record TreeSpec(
            String id,
            String zhName,
            String enName,
            String saplingZhName,
            String saplingEnName,
            String leavesZhName,
            String leavesEnName,
            List<FruitSpec> fruits
    ) {
        public String saplingId() {
            return id + "_sapling";
        }

        public String leavesId() {
            return id + "_leaves";
        }

        public String featureId() {
            return id + "_tree";
        }
    }

    public static final String HYDROPONIC_PLANTER_ID = "hydroponic_planter";

    public static final List<CropSpec> CROPS = List.of(
            new CropSpec("rice", "水稻", "Rice", CropKind.PADDY,
                    "rice_seeds", "稻谷种子", "Rice Seeds",
                    "rice_panicle", "稻穗", "Rice Panicle",
                    0, 0.0f, 0, false, false),
            new CropSpec("soybean", "大豆", "Soybean", CropKind.STANDARD,
                    "soybean_seeds", "大豆种子", "Soybean Seeds",
                    "soybean", "大豆", "Soybean",
                    2, 0.3f, 0, true, false),
            new CropSpec("corn", "甜玉米", "Sweet Corn", CropKind.TALL,
                    "corn_seeds", "玉米种子", "Corn Seeds",
                    "corn", "甜玉米", "Sweet Corn",
                    3, 0.4f, 0, true, false),
            new CropSpec("tomato", "番茄", "Tomato", CropKind.BUSH_REPEAT,
                    "tomato_seeds", "番茄种子", "Tomato Seeds",
                    "tomato", "番茄", "Tomato",
                    3, 0.4f, 1, true, false),
            new CropSpec("scallion", "香葱", "Scallion", CropKind.STANDARD,
                    "scallion_seeds", "香葱种子", "Scallion Seeds",
                    "scallion", "香葱", "Scallion",
                    1, 0.2f, 0, true, false),
            new CropSpec("buckwheat", "荞麦", "Buckwheat", CropKind.STANDARD,
                    "buckwheat_seeds", "荞麦种子", "Buckwheat Seeds",
                    "buckwheat", "荞麦", "Buckwheat",
                    0, 0.0f, 0, false, false),
            new CropSpec("purple_sweet_potato", "紫薯", "Purple Sweet Potato", CropKind.ROOT,
                    "purple_sweet_potato", "紫薯", "Purple Sweet Potato",
                    "purple_sweet_potato", "紫薯", "Purple Sweet Potato",
                    3, 0.4f, 0, true, true),
            new CropSpec("chickpea", "鹰嘴豆", "Chickpea", CropKind.STANDARD,
                    "chickpea_seeds", "鹰嘴豆种子", "Chickpea Seeds",
                    "chickpea", "鹰嘴豆", "Chickpea",
                    2, 0.3f, 0, true, false),
            new CropSpec("strawberry", "草莓", "Strawberry", CropKind.BUSH_REPEAT,
                    "strawberry_seeds", "草莓种子", "Strawberry Seeds",
                    "strawberry", "草莓", "Strawberry",
                    3, 0.35f, 1, true, false),
            new CropSpec("tea_bush", "茶树", "Tea Bush", CropKind.PERENNIAL,
                    "tea_seeds", "茶树种子", "Tea Seeds",
                    "tea_leaf", "鲜茶叶", "Fresh Tea Leaves",
                    0, 0.0f, 1, false, false),
            new CropSpec("coffee_bush", "咖啡灌木", "Coffee Bush", CropKind.PERENNIAL,
                    "coffee_seeds", "咖啡种子", "Coffee Seeds",
                    "coffee_bean", "咖啡豆", "Coffee Beans",
                    0, 0.0f, 1, false, false),
            new CropSpec("ginger", "生姜", "Ginger", CropKind.ROOT,
                    "ginger", "生姜", "Ginger",
                    "ginger", "生姜", "Ginger",
                    1, 0.2f, 0, true, true)
    );

    public static final List<TreeSpec> TREES = List.of(
            new TreeSpec("citrus", "柑橘树", "Citrus Tree",
                    "柑橘树苗", "Citrus Sapling",
                    "柑橘树叶", "Citrus Leaves",
                    List.of(
                            new FruitSpec("yuzu", "柚子", "Yuzu", 3, 0.35f, true),
                            new FruitSpec("orange", "甜橙", "Sweet Orange", 3, 0.35f, true),
                            new FruitSpec("lemon", "柠檬", "Lemon", 2, 0.3f, true)
                    )),
            new TreeSpec("osmanthus", "桂花树", "Osmanthus Tree",
                    "桂花树苗", "Osmanthus Sapling",
                    "桂花树叶", "Osmanthus Leaves",
                    List.of(
                            new FruitSpec("osmanthus_blossom", "桂花", "Osmanthus Blossom", 0, 0.0f, false)
                    )),
            new TreeSpec("plum", "青梅树", "Plum Tree",
                    "青梅树苗", "Plum Sapling",
                    "青梅树叶", "Plum Leaves",
                    List.of(
                            new FruitSpec("plum", "青梅", "Green Plum", 3, 0.35f, true)
                    ))
    );

    private AgriCatalog() {}
}
