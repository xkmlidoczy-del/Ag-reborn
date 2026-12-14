package cn.academy.port.agri;

import cn.academy.port.machine.MachineDevelopers;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemNameBlockItem;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Registry container for all Academy City companion crops, fruit trees, and the Hydroponic Planter. */
public final class AgriContent {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks("academy");
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems("academy");
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, "academy");

    public static final Map<String, DeferredBlock<Block>> CROP_BLOCKS = new LinkedHashMap<>();
    public static final Map<String, DeferredItem<Item>> SEEDS = new LinkedHashMap<>();
    public static final Map<String, DeferredItem<Item>> PRODUCE = new LinkedHashMap<>();

    public static final Map<String, DeferredBlock<SaplingBlock>> SAPLINGS = new LinkedHashMap<>();
    public static final Map<String, DeferredItem<BlockItem>> SAPLING_ITEMS = new LinkedHashMap<>();
    public static final Map<String, DeferredBlock<AcademyFruitLeavesBlock>> FRUIT_LEAVES = new LinkedHashMap<>();
    public static final Map<String, DeferredItem<BlockItem>> FRUIT_LEAF_ITEMS = new LinkedHashMap<>();
    public static final Map<String, DeferredItem<Item>> FRUITS = new LinkedHashMap<>();

    public static final DeferredBlock<HydroponicPlanterBlock> HYDROPONIC_PLANTER = BLOCKS.register(
            AgriCatalog.HYDROPONIC_PLANTER_ID,
            () -> new HydroponicPlanterBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(2.2f, 4.0f)
                    .sound(SoundType.METAL)
                    .lightLevel(state -> state.getValue(HydroponicPlanterBlock.LIT) ? 10 : 4)
                    .noOcclusion()));

    public static final DeferredItem<BlockItem> HYDROPONIC_PLANTER_ITEM =
            ITEMS.registerSimpleBlockItem(HYDROPONIC_PLANTER);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HydroponicPlanterBlockEntity>> HYDROPONIC_PLANTER_BE =
            BLOCK_ENTITIES.register(
                    AgriCatalog.HYDROPONIC_PLANTER_ID,
                    () -> BlockEntityType.Builder.of(HydroponicPlanterBlockEntity::new, HYDROPONIC_PLANTER.get()).build(null));

    public static final DeferredBlock<PrepBoardBlock> PREP_BOARD = BLOCKS.register(
            "prep_board",
            () -> new PrepBoardBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(1.2f, 2.0f)
                    .sound(SoundType.WOOD)
                    .noOcclusion()));
    public static final DeferredItem<BlockItem> PREP_BOARD_ITEM = ITEMS.registerSimpleBlockItem(PREP_BOARD);

    public static final DeferredBlock<InductionCookerBlock> INDUCTION_COOKER = BLOCKS.register(
            "induction_cooker",
            () -> new InductionCookerBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(2.4f, 4.0f)
                    .sound(SoundType.METAL)
                    .lightLevel(state -> state.getValue(InductionCookerBlock.LIT) ? 9 : 0)
                    .noOcclusion()));
    public static final DeferredItem<BlockItem> INDUCTION_COOKER_ITEM = ITEMS.registerSimpleBlockItem(INDUCTION_COOKER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<InductionCookerBlockEntity>> INDUCTION_COOKER_BE =
            BLOCK_ENTITIES.register(
                    "induction_cooker",
                    () -> BlockEntityType.Builder.of(InductionCookerBlockEntity::new, INDUCTION_COOKER.get()).build(null));

    static {
        for (AgriCatalog.CropSpec spec : AgriCatalog.CROPS) {
            BlockBehaviour.Properties cropProps = BlockBehaviour.Properties.of()
                    .mapColor(MapColor.PLANT)
                    .noCollission()
                    .randomTicks()
                    .instabreak()
                    .sound(spec.kind() == AgriCatalog.CropKind.BUSH_REPEAT || spec.kind() == AgriCatalog.CropKind.PERENNIAL
                            ? SoundType.SWEET_BERRY_BUSH
                            : SoundType.CROP)
                    .pushReaction(PushReaction.DESTROY);

            DeferredBlock<Block> blockHolder = BLOCKS.register(spec.cropBlockId(), () -> {
                Supplier<ItemLike> seedRef = () -> SEEDS.get(spec.seedId()).get();
                Supplier<ItemLike> prodRef = () -> PRODUCE.get(spec.produceId()).get();
                return spec.kind() == AgriCatalog.CropKind.PADDY
                        ? new AcademyRiceBlock(cropProps, spec, seedRef, prodRef)
                        : new AcademyCropBlock(cropProps, spec, seedRef, prodRef);
            });
            CROP_BLOCKS.put(spec.id(), blockHolder);

            if (spec.seedIsProduce()) {
                DeferredItem<Item> rootItem = ITEMS.register(spec.seedId(), () -> {
                    Item.Properties props = new Item.Properties();
                    if (spec.edibleProduce()) {
                        props.food(new FoodProperties.Builder()
                                .nutrition(spec.nutrition())
                                .saturationModifier(spec.saturation())
                                .build());
                    }
                    return new ItemNameBlockItem(blockHolder.get(), props);
                });
                SEEDS.put(spec.seedId(), rootItem);
                PRODUCE.put(spec.produceId(), rootItem);
            } else {
                DeferredItem<Item> seedItem = ITEMS.register(spec.seedId(),
                        () -> new ItemNameBlockItem(blockHolder.get(), new Item.Properties()));
                SEEDS.put(spec.seedId(), seedItem);

                DeferredItem<Item> produceItem = ITEMS.register(spec.produceId(), () -> {
                    Item.Properties props = new Item.Properties();
                    if (spec.edibleProduce()) {
                        props.food(new FoodProperties.Builder()
                                .nutrition(spec.nutrition())
                                .saturationModifier(spec.saturation())
                                .build());
                    }
                    return new Item(props);
                });
                PRODUCE.put(spec.produceId(), produceItem);
            }
        }

        for (AgriCatalog.TreeSpec tree : AgriCatalog.TREES) {
            List<Supplier<? extends ItemLike>> fruitSuppliers = new ArrayList<>();
            for (AgriCatalog.FruitSpec fruit : tree.fruits()) {
                DeferredItem<Item> fruitItem = ITEMS.register(fruit.id(), () -> {
                    Item.Properties props = new Item.Properties();
                    if (fruit.edible()) {
                        props.food(new FoodProperties.Builder()
                                .nutrition(fruit.nutrition())
                                .saturationModifier(fruit.saturation())
                                .build());
                    }
                    return new Item(props);
                });
                FRUITS.put(fruit.id(), fruitItem);
                fruitSuppliers.add(fruitItem);
            }

            TreeGrower grower = new TreeGrower(
                    "academy:" + tree.id(),
                    Optional.empty(),
                    Optional.of(ResourceKey.create(
                            Registries.CONFIGURED_FEATURE,
                            ResourceLocation.fromNamespaceAndPath("academy", tree.featureId()))),
                    Optional.empty());

            DeferredBlock<SaplingBlock> sapling = BLOCKS.register(tree.saplingId(),
                    () -> new SaplingBlock(grower, BlockBehaviour.Properties.of()
                            .mapColor(MapColor.PLANT)
                            .noCollission()
                            .randomTicks()
                            .instabreak()
                            .sound(SoundType.GRASS)
                            .pushReaction(PushReaction.DESTROY)));
            SAPLINGS.put(tree.id(), sapling);
            SAPLING_ITEMS.put(tree.id(), ITEMS.registerSimpleBlockItem(sapling));

            DeferredBlock<AcademyFruitLeavesBlock> leaves = BLOCKS.register(tree.leavesId(),
                    () -> new AcademyFruitLeavesBlock(BlockBehaviour.Properties.of()
                            .mapColor(MapColor.PLANT)
                            .strength(0.2f)
                            .randomTicks()
                            .sound(SoundType.GRASS)
                            .noOcclusion()
                            .isValidSpawn((s, g, p, e) -> false)
                            .isSuffocating((s, g, p) -> false)
                            .isViewBlocking((s, g, p) -> false)
                            .ignitedByLava()
                            .pushReaction(PushReaction.DESTROY)
                            .isRedstoneConductor((s, g, p) -> false),
                            tree, fruitSuppliers));
            FRUIT_LEAVES.put(tree.id(), leaves);
            FRUIT_LEAF_ITEMS.put(tree.id(), ITEMS.registerSimpleBlockItem(leaves));
        }
    }

    private AgriContent() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        BLOCK_ENTITIES.register(bus);
        bus.addListener(AgriContent::creative);
        bus.addListener(AgriContent::capabilities);
    }

    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, HYDROPONIC_PLANTER_BE.get(),
                (be, side) -> be.forgeEnergy());
        event.registerBlockEntity(MachineDevelopers.IMAG_FLUX, HYDROPONIC_PLANTER_BE.get(),
                (be, side) -> be);
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, INDUCTION_COOKER_BE.get(),
                (be, side) -> be.forgeEnergy());
        event.registerBlockEntity(MachineDevelopers.IMAG_FLUX, INDUCTION_COOKER_BE.get(),
                (be, side) -> be);
    }

    private static void creative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.NATURAL_BLOCKS) {
            SEEDS.values().forEach(event::accept);
            SAPLING_ITEMS.values().forEach(event::accept);
            FRUIT_LEAF_ITEMS.values().forEach(event::accept);
            event.accept(HYDROPONIC_PLANTER_ITEM);
        } else if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(HYDROPONIC_PLANTER_ITEM);
            event.accept(PREP_BOARD_ITEM);
            event.accept(INDUCTION_COOKER_ITEM);
        } else if (event.getTabKey() == CreativeModeTabs.FOOD_AND_DRINKS) {
            for (AgriCatalog.CropSpec spec : AgriCatalog.CROPS) {
                if (spec.edibleProduce() || !spec.seedIsProduce()) {
                    event.accept(PRODUCE.get(spec.produceId()));
                }
            }
            FRUITS.values().forEach(event::accept);
        }
    }
}
