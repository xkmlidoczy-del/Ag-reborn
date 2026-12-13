package cn.academy.port.arsenal.entity;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Physical Arsenal EntityType registrations.
 * Strictly follows EntityRendererRegistrationRegressionTest bytecode conventions.
 */
public final class ArsenalEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, "academy");

    public static final DeferredHolder<EntityType<?>, EntityType<ArsenalProjectileEntity>> PROJECTILE =
            ENTITIES.register("arsenal_projectile", () -> EntityType.Builder.<ArsenalProjectileEntity>of(
                            ArsenalProjectileEntity::new, MobCategory.MISC)
                    .sized(0.55f, 0.55f)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build("academy:arsenal_projectile"));

    public static final DeferredHolder<EntityType<?>, EntityType<ArsenalFieldEntity>> FIELD =
            ENTITIES.register("arsenal_field", () -> EntityType.Builder.<ArsenalFieldEntity>of(
                            ArsenalFieldEntity::new, MobCategory.MISC)
                    .sized(0.95f, 1.15f)
                    .clientTrackingRange(10)
                    .updateInterval(2)
                    .fireImmune()
                    .build("academy:arsenal_field"));

    public static final DeferredHolder<EntityType<?>, EntityType<ArsenalCompanionEntity>> COMPANION =
            ENTITIES.register("arsenal_companion", () -> EntityType.Builder.<ArsenalCompanionEntity>of(
                            ArsenalCompanionEntity::new, MobCategory.CREATURE)
                    .sized(0.85f, 1.15f)
                    .clientTrackingRange(10)
                    .updateInterval(2)
                    .fireImmune()
                    .build("academy:arsenal_companion"));

    public static final DeferredHolder<EntityType<?>, EntityType<ArsenalGrappleEntity>> GRAPPLE =
            ENTITIES.register("arsenal_grapple", () -> EntityType.Builder.<ArsenalGrappleEntity>of(
                            ArsenalGrappleEntity::new, MobCategory.MISC)
                    .sized(0.35f, 0.35f)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build("academy:arsenal_grapple"));

    public static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener(ArsenalEntities::registerAttributes);
    }

    private static void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(COMPANION.get(), ArsenalCompanionEntity.createAttributes().build());
    }

    private ArsenalEntities() {}
}
