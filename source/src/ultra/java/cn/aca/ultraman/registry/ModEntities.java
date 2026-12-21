package cn.aca.ultraman.registry;

import cn.aca.ultraman.entity.PlanetBeaconEntity;
import cn.aca.ultraman.entity.UltraBeamEntity;
import cn.aca.ultraman.entity.UltraProjectileEntity;
import cn.aca.ultraman.entity.kaiju.BaltanEntity;
import cn.aca.ultraman.entity.kaiju.BelialBossEntity;
import cn.aca.ultraman.entity.kaiju.KaijuEntity;
import cn.aca.ultraman.entity.kaiju.ZettonEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;

public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, "aca_ultraman");

    public static final DeferredHolder<EntityType<?>, EntityType<UltraBeamEntity>> ULTRA_BEAM =
            ENTITIES.register("ultra_beam", () -> EntityType.Builder.of(UltraBeamEntity::new, MobCategory.MISC)
                    .sized(0.8f, 0.8f).clientTrackingRange(12).updateInterval(1).build("ultra_beam"));

    public static final DeferredHolder<EntityType<?>, EntityType<UltraProjectileEntity>> ULTRA_PROJECTILE =
            ENTITIES.register("ultra_projectile", () -> EntityType.Builder.<UltraProjectileEntity>of(UltraProjectileEntity::new, MobCategory.MISC)
                    .sized(0.9f, 0.9f).clientTrackingRange(10).updateInterval(1).build("ultra_projectile"));

    public static final DeferredHolder<EntityType<?>, EntityType<PlanetBeaconEntity>> PLANET_BEACON =
            ENTITIES.register("planet_beacon", () -> EntityType.Builder.of(PlanetBeaconEntity::new, MobCategory.MISC)
                    .sized(16.0f, 16.0f).clientTrackingRange(48).updateInterval(20).build("planet_beacon"));

    // 15 只 M1 怪兽
    public static final DeferredHolder<EntityType<?>, EntityType<BaltanEntity>> BALTAN =
            ENTITIES.register("baltan", () -> EntityType.Builder.of(BaltanEntity::new, MobCategory.MONSTER)
                    .sized(2.2f, 4.6f).clientTrackingRange(12).build("baltan"));

    public static final DeferredHolder<EntityType<?>, EntityType<ZettonEntity>> ZETTON =
            ENTITIES.register("zetton", () -> EntityType.Builder.of(ZettonEntity::new, MobCategory.MONSTER)
                    .sized(2.5f, 5.2f).clientTrackingRange(12).build("zetton"));

    public static final DeferredHolder<EntityType<?>, EntityType<BelialBossEntity>> BELIAL_BOSS =
            ENTITIES.register("belial_boss", () -> EntityType.Builder.of(BelialBossEntity::new, MobCategory.MONSTER)
                    .sized(2.6f, 5.6f).clientTrackingRange(14).build("belial_boss"));

    public static final DeferredHolder<EntityType<?>, EntityType<KaijuEntity>> GOMORA = simpleKaiju("gomora", 2.8f, 5.4f, 0xFFFFD64D, true);
    public static final DeferredHolder<EntityType<?>, EntityType<KaijuEntity>> ELEKING = simpleKaiju("eleking", 2.4f, 5.0f, 0xFF66F7FF, true);
    public static final DeferredHolder<EntityType<?>, EntityType<KaijuEntity>> GOLZA = simpleKaiju("golza", 2.8f, 5.4f, 0xFFDD4DFF, true);
    public static final DeferredHolder<EntityType<?>, EntityType<KaijuEntity>> KYRIELOID = simpleKaiju("kyrieloid", 2.2f, 4.6f, 0xFFFF5533, true);
    public static final DeferredHolder<EntityType<?>, EntityType<KaijuEntity>> KING_JOE = simpleKaiju("king_joe", 2.8f, 5.2f, 0xFFFF8833, true);
    public static final DeferredHolder<EntityType<?>, EntityType<KaijuEntity>> RED_KING = simpleKaiju("red_king", 2.9f, 5.4f, 0xFFFFAA33, false);
    public static final DeferredHolder<EntityType<?>, EntityType<KaijuEntity>> HELLA_MECH = simpleKaiju("hella_mech", 2.6f, 5.0f, 0xFFFF4D4D, true);
    public static final DeferredHolder<EntityType<?>, EntityType<KaijuEntity>> TWIN_TAIL = simpleKaiju("twin_tail", 2.4f, 4.4f, 0xFFEEFF55, false);
    public static final DeferredHolder<EntityType<?>, EntityType<KaijuEntity>> GUDON = simpleKaiju("gudon", 2.6f, 5.0f, 0xFFFF9944, false);
    public static final DeferredHolder<EntityType<?>, EntityType<KaijuEntity>> MAGA_OROCHI = simpleKaiju("maga_orochi", 3.2f, 6.2f, 0xFFFF3BFF, true);
    public static final DeferredHolder<EntityType<?>, EntityType<KaijuEntity>> ZEPPANDON = simpleKaiju("zeppandon", 2.9f, 5.6f, 0xFFFF6626, true);
    public static final DeferredHolder<EntityType<?>, EntityType<KaijuEntity>> EX_RED_KING = simpleKaiju("ex_red_king", 3.0f, 5.6f, 0xFFFF481F, false);

    private ModEntities() {}

    private static DeferredHolder<EntityType<?>, EntityType<KaijuEntity>> simpleKaiju(
            String id, float w, float h, int beamColor, boolean ranged
    ) {
        return ENTITIES.register(id, () -> EntityType.Builder.<KaijuEntity>of(
                        (type, lvl) -> new KaijuEntity(type, lvl, id, 2.2f, beamColor, ranged),
                        MobCategory.MONSTER)
                .sized(w, h).clientTrackingRange(12).build(id));
    }

    public static List<DeferredHolder<EntityType<?>, ? extends EntityType<? extends KaijuEntity>>> allKaijuTypes() {
        return List.of(BALTAN, ZETTON, GOMORA, ELEKING, GOLZA, KYRIELOID, KING_JOE, RED_KING,
                HELLA_MECH, TWIN_TAIL, GUDON, MAGA_OROCHI, ZEPPANDON, EX_RED_KING, BELIAL_BOSS);
    }

    public static void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(BALTAN.get(), KaijuEntity.createKaijuAttributes(120, 12, 6, 0.34).build());
        event.put(ZETTON.get(), KaijuEntity.createKaijuAttributes(240, 18, 12, 0.32).build());
        event.put(BELIAL_BOSS.get(), KaijuEntity.createKaijuAttributes(480, 26, 16, 0.36).build());
        event.put(GOMORA.get(), KaijuEntity.createKaijuAttributes(180, 16, 10, 0.28).build());
        event.put(ELEKING.get(), KaijuEntity.createKaijuAttributes(150, 14, 8, 0.30).build());
        event.put(GOLZA.get(), KaijuEntity.createKaijuAttributes(170, 15, 9, 0.29).build());
        event.put(KYRIELOID.get(), KaijuEntity.createKaijuAttributes(145, 15, 7, 0.35).build());
        event.put(KING_JOE.get(), KaijuEntity.createKaijuAttributes(220, 17, 16, 0.26).build());
        event.put(RED_KING.get(), KaijuEntity.createKaijuAttributes(190, 18, 10, 0.28).build());
        event.put(HELLA_MECH.get(), KaijuEntity.createKaijuAttributes(165, 14, 12, 0.29).build());
        event.put(TWIN_TAIL.get(), KaijuEntity.createKaijuAttributes(130, 12, 6, 0.31).build());
        event.put(GUDON.get(), KaijuEntity.createKaijuAttributes(160, 15, 8, 0.30).build());
        event.put(MAGA_OROCHI.get(), KaijuEntity.createKaijuAttributes(320, 22, 14, 0.30).build());
        event.put(ZEPPANDON.get(), KaijuEntity.createKaijuAttributes(260, 19, 13, 0.32).build());
        event.put(EX_RED_KING.get(), KaijuEntity.createKaijuAttributes(240, 21, 12, 0.31).build());
    }

    public static void registerSpawnPlacements(RegisterSpawnPlacementsEvent event) {
        for (var holder : allKaijuTypes()) {
            event.register(holder.get(), SpawnPlacementTypes.ON_GROUND,
                    Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    Monster::checkAnyLightMonsterSpawnRules,
                    RegisterSpawnPlacementsEvent.Operation.REPLACE);
        }
    }
}
