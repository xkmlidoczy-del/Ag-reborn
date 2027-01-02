package dev.lenovo.godzilla;

import dev.lenovo.godzilla.academy.KaijuAcademyBridge;
import dev.lenovo.godzilla.effect.KaijuEffects;
import dev.lenovo.godzilla.entity.GodzillaEntity;
import dev.lenovo.godzilla.entity.KaijuCombatSystem;
import dev.lenovo.godzilla.entity.KaijuDefinition;
import dev.lenovo.godzilla.entity.KaijuEntity;
import dev.lenovo.godzilla.sound.KaijuSounds;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import java.util.LinkedHashMap;
import java.util.Map;

@Mod(GodzillaMod.MOD_ID)
public final class GodzillaMod {
    public static final String MOD_ID = "godzilla";

    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, MOD_ID);
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(Registries.ITEM, MOD_ID);
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<GodzillaEntity>> GODZILLA = ENTITY_TYPES.register(
            "godzilla",
            () -> EntityType.Builder.of(GodzillaEntity::new, MobCategory.MONSTER)
                    .sized(13.0F, 24.0F)
                    .fireImmune()
                    .clientTrackingRange(32)
                    .updateInterval(2)
                    .build("godzilla:godzilla"));

    public static final DeferredHolder<Item, Item> GODZILLA_SPAWN_EGG = ITEMS.register(
            "godzilla_spawn_egg",
            () -> new DeferredSpawnEggItem(GODZILLA, 0xFFFFFF, 0xFFFFFF, new Item.Properties()));

    public static final DeferredHolder<Item, Item> KAIJU_TAB_ICON = ITEMS.register(
            "kaiju_tab_icon",
            () -> new Item(new Item.Properties()));

    /** Static registry entries; each remains safely unrendered until its complete asset set exists. */
    public static final Map<String, DeferredHolder<EntityType<?>, EntityType<KaijuEntity>>> KAIJU_TYPES = registerKaijuTypes();
    public static final Map<String, DeferredHolder<Item, Item>> KAIJU_SPAWN_EGGS = registerKaijuSpawnEggs();

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> KAIJU_EGGS_TAB = CREATIVE_MODE_TABS.register(
            "kaiju_eggs",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.godzilla.kaiju_eggs"))
                    .icon(() -> new ItemStack(KAIJU_TAB_ICON.get()))
                    .withLabelColor(0xE0F6FF)
                    .withSlotColor(0x5522D8FF)
                    .displayItems((params, output) -> {
                        output.accept(GODZILLA_SPAWN_EGG.get());
                        for (KaijuDefinition def : KaijuDefinition.all()) {
                            DeferredHolder<Item, Item> egg = KAIJU_SPAWN_EGGS.get(def.id());
                            if (egg != null) {
                                output.accept(egg.get());
                            }
                        }
                    })
                    .build());

    private static Map<String, DeferredHolder<EntityType<?>, EntityType<KaijuEntity>>> registerKaijuTypes() {
        Map<String, DeferredHolder<EntityType<?>, EntityType<KaijuEntity>>> types = new LinkedHashMap<>();
        for (KaijuDefinition definition : KaijuDefinition.all()) {
            types.put(definition.id(), ENTITY_TYPES.register(definition.id(), () -> EntityType.Builder
                    .of((EntityType<KaijuEntity> type, net.minecraft.world.level.Level level) ->
                                    new KaijuEntity(type, level, definition), MobCategory.MONSTER)
                    .sized(definition.width(), definition.height())
                    .fireImmune()
                    .clientTrackingRange(48)
                    .updateInterval(2)
                    .build(MOD_ID + ":" + definition.id())));
        }
        return Map.copyOf(types);
    }

    private static Map<String, DeferredHolder<Item, Item>> registerKaijuSpawnEggs() {
        Map<String, DeferredHolder<Item, Item>> eggs = new LinkedHashMap<>();
        for (KaijuDefinition definition : KaijuDefinition.all()) {
            String id = definition.id();
            DeferredHolder<EntityType<?>, EntityType<KaijuEntity>> entityType = KAIJU_TYPES.get(id);
            eggs.put(id, ITEMS.register(id + "_spawn_egg",
                    () -> new DeferredSpawnEggItem(entityType, 0xFFFFFF, 0xFFFFFF, new Item.Properties())));
        }
        return Map.copyOf(eggs);
    }

    public GodzillaMod(IEventBus modBus) {
        ENTITY_TYPES.register(modBus);
        ITEMS.register(modBus);
        // 嵌入 Ag 重生（academy 已加载）时不注册独立创造栏，改为追加至原版 SPAWN_EGGS 栏。
        if (!ModList.get().isLoaded("academy")) {
            CREATIVE_MODE_TABS.register(modBus);
        } else {
            modBus.addListener(this::addEggsToVanillaTab);
        }
        KaijuEffects.MOB_EFFECTS.register(modBus);
        KaijuSounds.SOUND_EVENTS.register(modBus);
        modBus.addListener(this::registerAttributes);
        KaijuAcademyBridge.registerLivingProtector(
                KaijuCombatSystem::isKaiju,
                e -> KaijuAcademyBridge.skillPower(e, 56234.0D));
        KaijuAcademyBridge.registerApexGuard(KaijuCombatSystem::isKaiju);
    }

    private void addEggsToVanillaTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
            event.accept(GODZILLA_SPAWN_EGG.get());
            for (KaijuDefinition def : KaijuDefinition.all()) {
                DeferredHolder<Item, Item> egg = KAIJU_SPAWN_EGGS.get(def.id());
                if (egg != null) {
                    event.accept(egg.get());
                }
            }
        }
    }

    private void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(GODZILLA.get(), GodzillaEntity.createAttributes().build());
        for (KaijuDefinition definition : KaijuDefinition.all()) {
            event.put(KAIJU_TYPES.get(definition.id()).get(), KaijuEntity.createAttributes(definition).build());
        }
    }
}
