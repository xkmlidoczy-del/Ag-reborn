package cn.aca.ultraman.registry;

import cn.aca.ultraman.block.HeritageAltarBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks("aca_ultraman");

    public static final DeferredBlock<Block> OVERWORLD_ALTAR = altar("overworld_altar", "overworld");
    public static final DeferredBlock<Block> M78_ALTAR = altar("m78_altar", "land_of_light");
    public static final DeferredBlock<Block> U40_ALTAR = altar("u40_altar", "planet_u40");
    public static final DeferredBlock<Block> O50_ALTAR = altar("o50_altar", "planet_o50");
    public static final DeferredBlock<Block> GRAVEYARD_ALTAR = altar("graveyard_altar", "monster_graveyard");

    // ==================== V18.2 太阳系五大行星环境特产方块与维生信标 ====================

    // EX-01 月球：氦-3月壤晶砂矿 & 月华银辉晶块
    public static final DeferredBlock<Block> LUNAR_HELIUM3_ORE = solarBlock("lunar_helium3_ore", 2.4f, 8.0f, 7, SoundType.TUFF);
    public static final DeferredBlock<Block> LUNAR_SILVER_CRYSTAL_BLOCK = solarBlock("lunar_silver_crystal_block", 3.2f, 16.0f, 14, SoundType.AMETHYST);

    // EX-02 金星：金星浓硫酸晶脉 & 高压金刚石云母矿
    public static final DeferredBlock<Block> VENUS_SULFURIC_CRYSTAL_ORE = solarBlock("venus_sulfuric_crystal_ore", 3.0f, 12.0f, 9, SoundType.BASALT);
    public static final DeferredBlock<Block> VENUS_DIAMOND_MICA_BLOCK = solarBlock("venus_diamond_mica_block", 4.5f, 40.0f, 11, SoundType.AMETHYST);

    // EX-03 火星：火星赤铁星核矿 & 远古休眠火星孢子结核
    public static final DeferredBlock<Block> MARS_HEMATITE_CORE_ORE = solarBlock("mars_hematite_core_ore", 3.0f, 12.0f, 8, SoundType.NETHER_ORE);
    public static final DeferredBlock<Block> MARS_DORMANT_SPORE_NODULE = solarBlock("mars_dormant_spore_nodule", 2.2f, 9.0f, 10, SoundType.CORAL_BLOCK);

    // EX-04 木卫二欧罗巴：欧罗巴生物冷光菌簇 & 高压冰晶VII号
    public static final DeferredBlock<Block> EUROPA_BIOLUM_CORAL = solarBlock("europa_biolum_coral", 1.8f, 8.0f, 15, SoundType.AMETHYST_CLUSTER);
    public static final DeferredBlock<Block> EUROPA_ICE_VII_BLOCK = BLOCKS.register("europa_ice_vii_block",
            () -> new Block(BlockBehaviour.Properties.of()
                    .strength(3.6f, 24.0f)
                    .friction(0.96f)
                    .lightLevel(s -> 12)
                    .sound(SoundType.GLASS)));

    // EX-05 土星环与泰坦星：泰坦重烃托林油页岩 & 泰坦氨水冰火山晶核
    public static final DeferredBlock<Block> TITAN_THOLIN_SHALE = solarBlock("titan_tholin_shale", 2.6f, 10.0f, 6, SoundType.DEEPSLATE);
    public static final DeferredBlock<Block> TITAN_CRYOVOLCANIC_CORE = solarBlock("titan_cryovolcanic_core", 3.4f, 18.0f, 13, SoundType.GLASS);

    // TPC 行星维生力场信标（展开半径 14 格氧气、恒温与防酸护盾场）
    public static final DeferredBlock<Block> SOLAR_LIFE_SUPPORT_BEACON = solarBlock("solar_life_support_beacon", 3.8f, 1200.0f, 15, SoundType.METAL);

    private ModBlocks() {}

    private static DeferredBlock<Block> altar(String id, String planetId) {
        return BLOCKS.register(id, () -> new HeritageAltarBlock(planetId,
                BlockBehaviour.Properties.of()
                        .strength(4.0f, 1200.0f)
                        .lightLevel(s -> 13)
                        .sound(SoundType.AMETHYST)));
    }

    private static DeferredBlock<Block> solarBlock(String id, float destroyTime, float explosionRes, int light, SoundType sound) {
        return BLOCKS.register(id, () -> new Block(BlockBehaviour.Properties.of()
                .strength(destroyTime, explosionRes)
                .lightLevel(s -> light)
                .sound(sound)));
    }
}
