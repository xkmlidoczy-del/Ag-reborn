package cn.aca.ultraman.registry;

import cn.aca.ultraman.core.UltraHeroRegistry;
import cn.aca.ultraman.core.UltraHeroSpec;
import cn.aca.ultraman.item.SolarSpecialtyItem;
import cn.aca.ultraman.item.SpaceCompassItem;
import cn.aca.ultraman.item.UltraTransformerItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.LinkedHashMap;
import java.util.Map;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems("aca_ultraman");
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, "aca_ultraman");

    public static final DeferredItem<Item> LIGHT_CRYSTAL = ITEMS.register("light_crystal", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> SPACE_COMPASS = ITEMS.register("space_compass", () -> new SpaceCompassItem(new Item.Properties()));

    // V18.2 太阳系五大行星特产物品与 TPC 全域维生护目模块
    public static final DeferredItem<Item> HELIUM3_CRYSTAL_SAND = ITEMS.register("helium3_crystal_sand",
            () -> new SolarSpecialtyItem(SolarSpecialtyItem.Kind.HELIUM3_SAND, new Item.Properties()));
    public static final DeferredItem<Item> VENUS_SULFURIC_CRYSTAL = ITEMS.register("venus_sulfuric_crystal",
            () -> new SolarSpecialtyItem(SolarSpecialtyItem.Kind.VENUS_SULFUR, new Item.Properties()));
    public static final DeferredItem<Item> MARS_HEMATITE_CORE = ITEMS.register("mars_hematite_core",
            () -> new SolarSpecialtyItem(SolarSpecialtyItem.Kind.MARS_HEMATITE, new Item.Properties()));
    public static final DeferredItem<Item> EUROPA_BIOLUM_LUCIFERIN = ITEMS.register("europa_biolum_luciferin",
            () -> new SolarSpecialtyItem(SolarSpecialtyItem.Kind.EUROPA_LUCIFERIN, new Item.Properties()));
    public static final DeferredItem<Item> TITAN_HEAVY_HYDROCARBON_CELL = ITEMS.register("titan_heavy_hydrocarbon_cell",
            () -> new SolarSpecialtyItem(SolarSpecialtyItem.Kind.TITAN_HYDROCARBON, new Item.Properties()));
    public static final DeferredItem<Item> TPC_ENVIRO_REBREATHER = ITEMS.register("tpc_enviro_rebreather",
            () -> new SolarSpecialtyItem(SolarSpecialtyItem.Kind.TPC_REBREATHER, new Item.Properties()));

    // 星球传承祭坛物品
    public static final DeferredItem<BlockItem> OVERWORLD_ALTAR_ITEM = ITEMS.registerSimpleBlockItem("overworld_altar", ModBlocks.OVERWORLD_ALTAR);
    public static final DeferredItem<BlockItem> M78_ALTAR_ITEM = ITEMS.registerSimpleBlockItem("m78_altar", ModBlocks.M78_ALTAR);
    public static final DeferredItem<BlockItem> U40_ALTAR_ITEM = ITEMS.registerSimpleBlockItem("u40_altar", ModBlocks.U40_ALTAR);
    public static final DeferredItem<BlockItem> O50_ALTAR_ITEM = ITEMS.registerSimpleBlockItem("o50_altar", ModBlocks.O50_ALTAR);
    public static final DeferredItem<BlockItem> GRAVEYARD_ALTAR_ITEM = ITEMS.registerSimpleBlockItem("graveyard_altar", ModBlocks.GRAVEYARD_ALTAR);

    // V18.2 太阳系特产方块物品
    public static final DeferredItem<BlockItem> LUNAR_HELIUM3_ORE_ITEM = ITEMS.registerSimpleBlockItem("lunar_helium3_ore", ModBlocks.LUNAR_HELIUM3_ORE);
    public static final DeferredItem<BlockItem> LUNAR_SILVER_CRYSTAL_BLOCK_ITEM = ITEMS.registerSimpleBlockItem("lunar_silver_crystal_block", ModBlocks.LUNAR_SILVER_CRYSTAL_BLOCK);
    public static final DeferredItem<BlockItem> VENUS_SULFURIC_CRYSTAL_ORE_ITEM = ITEMS.registerSimpleBlockItem("venus_sulfuric_crystal_ore", ModBlocks.VENUS_SULFURIC_CRYSTAL_ORE);
    public static final DeferredItem<BlockItem> VENUS_DIAMOND_MICA_BLOCK_ITEM = ITEMS.registerSimpleBlockItem("venus_diamond_mica_block", ModBlocks.VENUS_DIAMOND_MICA_BLOCK);
    public static final DeferredItem<BlockItem> MARS_HEMATITE_CORE_ORE_ITEM = ITEMS.registerSimpleBlockItem("mars_hematite_core_ore", ModBlocks.MARS_HEMATITE_CORE_ORE);
    public static final DeferredItem<BlockItem> MARS_DORMANT_SPORE_NODULE_ITEM = ITEMS.registerSimpleBlockItem("mars_dormant_spore_nodule", ModBlocks.MARS_DORMANT_SPORE_NODULE);
    public static final DeferredItem<BlockItem> EUROPA_BIOLUM_CORAL_ITEM = ITEMS.registerSimpleBlockItem("europa_biolum_coral", ModBlocks.EUROPA_BIOLUM_CORAL);
    public static final DeferredItem<BlockItem> EUROPA_ICE_VII_BLOCK_ITEM = ITEMS.registerSimpleBlockItem("europa_ice_vii_block", ModBlocks.EUROPA_ICE_VII_BLOCK);
    public static final DeferredItem<BlockItem> TITAN_THOLIN_SHALE_ITEM = ITEMS.registerSimpleBlockItem("titan_tholin_shale", ModBlocks.TITAN_THOLIN_SHALE);
    public static final DeferredItem<BlockItem> TITAN_CRYOVOLCANIC_CORE_ITEM = ITEMS.registerSimpleBlockItem("titan_cryovolcanic_core", ModBlocks.TITAN_CRYOVOLCANIC_CORE);
    public static final DeferredItem<BlockItem> SOLAR_LIFE_SUPPORT_BEACON_ITEM = ITEMS.registerSimpleBlockItem("solar_life_support_beacon", ModBlocks.SOLAR_LIFE_SUPPORT_BEACON);

    public static final Map<String, DeferredItem<Item>> TRANSFORMERS = new LinkedHashMap<>();

    static {
        for (UltraHeroSpec hero : UltraHeroRegistry.all()) {
            TRANSFORMERS.put(hero.transformerId(),
                    ITEMS.register(hero.transformerId(), () -> new UltraTransformerItem(hero.id(), new Item.Properties())));
        }
    }

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> ULTRA_TAB = TABS.register("ultra_tab",
            () -> CreativeModeTab.builder()
                    .title(Component.literal("ACA 奥特曼"))
                    .icon(() -> new ItemStack(TRANSFORMERS.get("sparklence").get()))
                    .displayItems((params, out) -> {
                        out.accept(SPACE_COMPASS.get());
                        out.accept(LIGHT_CRYSTAL.get());
                        out.accept(TPC_ENVIRO_REBREATHER.get());
                        out.accept(SOLAR_LIFE_SUPPORT_BEACON_ITEM.get());
                        TRANSFORMERS.values().forEach(t -> out.accept(t.get()));
                        out.accept(OVERWORLD_ALTAR_ITEM.get());
                        out.accept(M78_ALTAR_ITEM.get());
                        out.accept(U40_ALTAR_ITEM.get());
                        out.accept(O50_ALTAR_ITEM.get());
                        out.accept(GRAVEYARD_ALTAR_ITEM.get());
                        out.accept(HELIUM3_CRYSTAL_SAND.get());
                        out.accept(VENUS_SULFURIC_CRYSTAL.get());
                        out.accept(MARS_HEMATITE_CORE.get());
                        out.accept(EUROPA_BIOLUM_LUCIFERIN.get());
                        out.accept(TITAN_HEAVY_HYDROCARBON_CELL.get());
                        out.accept(LUNAR_HELIUM3_ORE_ITEM.get());
                        out.accept(LUNAR_SILVER_CRYSTAL_BLOCK_ITEM.get());
                        out.accept(VENUS_SULFURIC_CRYSTAL_ORE_ITEM.get());
                        out.accept(VENUS_DIAMOND_MICA_BLOCK_ITEM.get());
                        out.accept(MARS_HEMATITE_CORE_ORE_ITEM.get());
                        out.accept(MARS_DORMANT_SPORE_NODULE_ITEM.get());
                        out.accept(EUROPA_BIOLUM_CORAL_ITEM.get());
                        out.accept(EUROPA_ICE_VII_BLOCK_ITEM.get());
                        out.accept(TITAN_THOLIN_SHALE_ITEM.get());
                        out.accept(TITAN_CRYOVOLCANIC_CORE_ITEM.get());
                    })
                    .build());

    private ModItems() {}

    public static ItemStack getTransformerStack(String transformerId) {
        DeferredItem<Item> item = TRANSFORMERS.get(transformerId);
        return item == null ? ItemStack.EMPTY : new ItemStack(item.get());
    }
}
