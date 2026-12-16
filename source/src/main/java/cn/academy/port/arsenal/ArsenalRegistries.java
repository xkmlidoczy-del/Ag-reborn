package cn.academy.port.arsenal;

import cn.academy.port.arsenal.block.ArsenalFacilityBlock;
import cn.academy.port.arsenal.block.ArsenalFacilityBlockEntity;
import cn.academy.port.arsenal.block.FacilityKind;
import cn.academy.port.arsenal.block.FacilityKind;
import cn.academy.port.arsenal.crafting.ArsenalRecipeRegistry;
import cn.academy.port.arsenal.entity.ArsenalEntities;
import cn.academy.port.arsenal.item.ArsenalArmorItem;
import cn.academy.port.arsenal.item.ArsenalGeoBlockItem;
import cn.academy.port.arsenal.item.ArsenalGeoItem;
import cn.academy.port.arsenal.menu.ArsenalStationMenu;
import cn.academy.port.arsenal.menu.SpatialStorageMenu;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Central registration hub for all 12 facilities, 17 materials, 118 items, 4 entity types, 2 menus, and 3 CreativeModeTabs.
 */
public final class ArsenalRegistries {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks("academy");
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems("academy");
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, "academy");
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, "academy");
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, "academy");

    private static final Map<String, DeferredBlock<Block>> BLOCK_MAP = new LinkedHashMap<>();
    private static final Map<String, DeferredItem<Item>> ITEM_MAP = new LinkedHashMap<>();

    static {
        for (ArsenalSpec spec : ArsenalCatalog.all().values()) {
            if (spec.kind() == ArsenalSpec.Kind.FACILITY) {
                FacilityKind fk = FacilityKind.byId(spec.id());
                DeferredBlock<Block> db = BLOCKS.register(spec.id(), () -> new ArsenalFacilityBlock(fk,
                        BlockBehaviour.Properties.of()
                                .mapColor(MapColor.METAL)
                                .strength(3.5f, 12.0f)
                                .sound(SoundType.METAL)
                                .noOcclusion()
                                .lightLevel(s -> fk.isDisplay ? 7 : 10)));
                BLOCK_MAP.put(spec.id(), db);
                ITEM_MAP.put(spec.id(), ITEMS.register(spec.id(),
                        () -> new ArsenalGeoBlockItem(db.get(), new Item.Properties(), spec)));
            } else if (spec.kind() == ArsenalSpec.Kind.ARMOR) {
                ITEM_MAP.put(spec.id(), ITEMS.register(spec.id(),
                        () -> new ArsenalArmorItem(new Item.Properties(), spec)));
            } else {
                ITEM_MAP.put(spec.id(), ITEMS.register(spec.id(),
                        () -> new ArsenalGeoItem(new Item.Properties(), spec)));
            }
        }
    }

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ArsenalFacilityBlockEntity>> FACILITY_BE =
            BLOCK_ENTITIES.register("arsenal_facility", () -> {
                Block[] allFacilityBlocks = BLOCK_MAP.values().stream().map(Supplier::get).toArray(Block[]::new);
                return BlockEntityType.Builder.of(ArsenalFacilityBlockEntity::new, allFacilityBlocks).build(null);
            });

    public static final DeferredHolder<MenuType<?>, MenuType<ArsenalStationMenu>> STATION_MENU =
            MENUS.register("arsenal_station", () -> IMenuTypeExtension.create(ArsenalStationMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<SpatialStorageMenu>> SPATIAL_MENU =
            MENUS.register("arsenal_spatial", () -> IMenuTypeExtension.create(SpatialStorageMenu::new));

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB_SCIENCE =
            TABS.register("arsenal_science", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.academy.arsenal_science"))
                    .icon(() -> new ItemStack(item("five_over_rail")))
                    .displayItems((params, output) -> populateTab(ArsenalTrack.SCIENCE, output))
                    .build());

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB_MAGIC =
            TABS.register("arsenal_magic", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.academy.arsenal_magic"))
                    .icon(() -> new ItemStack(item("original_grimoire")))
                    .displayItems((params, output) -> populateTab(ArsenalTrack.MAGIC, output))
                    .build());

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB_999 =
            TABS.register("arsenal_999", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.academy.arsenal_999"))
                    .icon(() -> new ItemStack(item("cube_999")))
                    .displayItems((params, output) -> populateTab(ArsenalTrack.PHASE999, output))
                    .build());

    private static void populateTab(ArsenalTrack track, CreativeModeTab.Output output) {
        for (ArsenalSpec spec : ArsenalCatalog.byTrack(track)) {
            Item item = item(spec.id());
            if (item != null) output.accept(item);
        }
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        MENUS.register(modBus);
        TABS.register(modBus);
        ArsenalSounds.SOUNDS.register(modBus);
        ArsenalEntities.register(modBus);
        modBus.addListener(ArsenalPayloads::register);

        ArsenalPayloads.SERVER_ACTION_HANDLER = (player, action) -> {
            if ("rider_kick_cancel".equals(action.action())) {
                if (player.level() instanceof ServerLevel sl) {
                    ArsenalSoundChoreographer.tryCancelRiderKickRecovery(sl, player);
                }
                return;
            }
            if ("exosuit_skill".equals(action.action())) {
                if (!(player.level() instanceof ServerLevel sl)) return;
                for (var slot : new net.minecraft.world.entity.EquipmentSlot[]{
                        net.minecraft.world.entity.EquipmentSlot.CHEST,
                        net.minecraft.world.entity.EquipmentSlot.LEGS,
                        net.minecraft.world.entity.EquipmentSlot.HEAD,
                        net.minecraft.world.entity.EquipmentSlot.FEET}) {
                    ItemStack eq = player.getItemBySlot(slot);
                    if (eq.getItem() instanceof ArsenalArmorItem armor) {
                        if (player.getCooldowns().isOnCooldown(armor)) continue;
                        if (armor.triggerActiveExosuitSkill(sl, player, eq)) {
                            player.getCooldowns().addCooldown(armor, armor.spec().cooldownTicks());
                            return;
                        }
                    }
                }
                if (player.getPersistentData().getBoolean("ArsenalZeroOneActive")
                        && ArsenalCombatEvents.hasItemInInventory(player, "kamen_belt")) {
                    Item kb = item("kamen_belt");
                    ArsenalSpec kbSpec = ArsenalCatalog.get("kamen_belt");
                    if (kb != null && kbSpec != null && !player.getCooldowns().isOnCooldown(kb)) {
                        boolean fastMode = "fast".equals(action.arg()) || player.zza > 0.12f || player.isSprinting();
                        if (cn.academy.port.arsenal.item.Phase999ItemLogic.triggerRiderKick(sl, player, kbSpec, fastMode)) {
                            player.getCooldowns().addCooldown(kb, Math.max(kbSpec.cooldownTicks(), fastMode ? 28 : 42));
                        }
                    }
                }
                return;
            }
            if ("spatial_page".equals(action.action())) {
                if (!(player.containerMenu instanceof SpatialStorageMenu curMenu) || !curMenu.isSpatialCase) return;
                Item sc = item("spatial_case");
                boolean ownsCase = player.isCreative() || (sc != null && (player.getMainHandItem().is(sc)
                        || player.getOffhandItem().is(sc) || player.getInventory().contains(new ItemStack(sc))));
                if (!ownsCase) return;
                int nextPage = Math.max(0, Math.min(3, action.page()));
                if (nextPage == curMenu.page) return;
                player.openMenu(new SimpleMenuProvider(
                        (cid, inv, p) -> new SpatialStorageMenu(cid, inv, true, nextPage),
                        Component.literal("量子空间箱 (" + (nextPage + 1) + "/4)")
                ), buf -> {
                    buf.writeBoolean(true);
                    buf.writeVarInt(nextPage);
                });
                return;
            }
            if (!(player.level() instanceof ServerLevel sl)) return;
            if (!(player.containerMenu instanceof ArsenalStationMenu stationMenu) || !stationMenu.pos.equals(action.pos())) return;
            if (!sl.isLoaded(action.pos())) return;
            if (player.distanceToSqr(action.pos().getX() + 0.5, action.pos().getY() + 0.5, action.pos().getZ() + 0.5) > 64.0) return;
            if (sl.getBlockEntity(action.pos()) instanceof ArsenalFacilityBlockEntity be) {
                if ("craft".equals(action.action())) {
                    be.startCrafting(sl, player, action.arg(), false);
                } else if ("autobuild".equals(action.action()) && player.isCreative()) {
                    be.autoBuildMultiblockForTestOrCreative(sl);
                } else if ("gacha".equals(action.action()) && be.kind() == FacilityKind.PHASE999_GACHA) {
                    String mode = action.arg();
                    boolean premium = "premium".equals(mode);
                    int pulls = "ten".equals(mode) ? 10 : 1;
                    if (be.activeRecipeId().isEmpty() && be.tryConsumeGachaTokens(player, mode)) {
                        be.startGachaRoll(sl, player, premium, pulls);
                    }
                }
            }
        };

        ArsenalRecipeRegistry.ensureInitialized();
        NeoForge.EVENT_BUS.register(ArsenalCombatEvents.class);
    }

    public static Block block(String id) {
        var holder = BLOCK_MAP.get(id);
        return holder == null ? null : holder.get();
    }

    public static Item item(String id) {
        var holder = ITEM_MAP.get(id);
        return holder == null ? null : holder.get();
    }

    public static Map<String, DeferredItem<Item>> items() {
        return Collections.unmodifiableMap(ITEM_MAP);
    }

    public static Map<String, DeferredBlock<Block>> blocks() {
        return Collections.unmodifiableMap(BLOCK_MAP);
    }

    private ArsenalRegistries() {}
}
