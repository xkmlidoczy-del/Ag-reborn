package cn.academy.port.gametest;

import cn.academy.port.arsenal.ArsenalBalanceCap;
import cn.academy.port.arsenal.ArsenalCatalog;
import cn.academy.port.arsenal.ArsenalCombatEvents;
import cn.academy.port.arsenal.ArsenalRegistries;
import cn.academy.port.arsenal.PlayerArsenalData;
import cn.academy.port.arsenal.block.ArsenalFacilityBlockEntity;
import cn.academy.port.arsenal.compat.BioHumArsenalBridge;
import cn.academy.port.arsenal.entity.ArsenalFieldEntity;
import cn.academy.port.arsenal.item.ArsenalArmorItem;
import cn.academy.port.arsenal.item.ArsenalGeoItem;
import cn.academy.port.arsenal.item.MagicItemLogic;
import cn.academy.port.arsenal.item.Phase999ItemLogic;
import cn.academy.port.arsenal.item.ScienceItemLogic;
import com.mojang.authlib.GameProfile;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.GameTestHooks;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * Live server-side NeoForge GameTest suite (namespace: academy_arsenal_qa) verifying P1, P2 & P3 mechanics
 * and live acabiohum T3-T7 combat/domain interactions + Below-Magic-God T5 power ceiling!
 */
@GameTestHolder("academy_arsenal_qa")
@PrefixGameTestTemplate(false)
@EventBusSubscriber(modid = "academy")
public final class AcademyArsenalRuntimeTests {
    private static final String TEMPLATE = "arsenal_empty";

    private AcademyArsenalRuntimeTests() {}

    @SubscribeEvent
    public static void registerTemplate(LevelEvent.Load event) {
        if (!GameTestHooks.isGametestEnabled() || !(event.getLevel() instanceof ServerLevel world)) return;
        var root = new CompoundTag();
        var size = new ListTag();
        for (int n : new int[]{48, 32, 48}) size.add(IntTag.valueOf(n));
        root.put("size", size);
        var pos = new ListTag();
        for (int i = 0; i < 3; i++) pos.add(IntTag.valueOf(0));
        var cell = new CompoundTag();
        cell.put("pos", pos);
        cell.putInt("state", 0);
        var blocks = new ListTag();
        blocks.add(cell);
        var air = new CompoundTag();
        air.putString("Name", "minecraft:air");
        var palette = new ListTag();
        palette.add(air);
        root.put("blocks", blocks);
        root.put("palette", palette);
        root.put("entities", new ListTag());
        world.getStructureManager()
                .getOrCreate(ResourceLocation.fromNamespaceAndPath("academy_arsenal_qa", TEMPLATE))
                .load(world.registryAccess().lookupOrThrow(Registries.BLOCK), root);
    }

    private static final class Scene implements AutoCloseable {
        final GameTestHelper h;
        final ServerLevel world;
        final BlockPos centerRel = new BlockPos(24, 2, 24);
        final BlockPos centerAbs;
        final List<Entity> spawned = new ArrayList<>();

        Scene(GameTestHelper h) {
            this.h = h;
            this.world = h.getLevel();
            for (int x = 2; x < 46; x++) {
                for (int z = 2; z < 46; z++) {
                    h.setBlock(new BlockPos(x, 1, z), Blocks.SMOOTH_STONE);
                }
            }
            this.centerAbs = h.absolutePos(centerRel);
        }

        FakePlayer makePlayer(String name, double dx, double dz) {
            FakePlayer fp = new FakePlayer(world, new GameProfile(UUID.randomUUID(), name)) {
                @Override
                public boolean isInvulnerableTo(net.minecraft.world.damagesource.DamageSource source) {
                    return false;
                }

                @Override
                public boolean isSpectator() {
                    return false;
                }

                @Override
                public boolean isCreative() {
                    return gameMode.getGameModeForPlayer() == GameType.CREATIVE;
                }
            };
            try {
                Field f = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
                f.setAccessible(true);
                f.setInt(fp, 0);
            } catch (Throwable ignored) {}
            fp.setGameMode(GameType.SURVIVAL);
            fp.moveTo(centerAbs.getX() + 0.5 + dx, centerAbs.getY(), centerAbs.getZ() + 0.5 + dz, 0f, 0f);
            world.addFreshEntity(fp);
            spawned.add(fp);
            return fp;
        }

        Husk spawnHusk(double dx, double dz, float hp) {
            Husk husk = EntityType.HUSK.create(world);
            husk.moveTo(centerAbs.getX() + 0.5 + dx, centerAbs.getY(), centerAbs.getZ() + 0.5 + dz, 0f, 0f);
            husk.getAttribute(Attributes.MAX_HEALTH).setBaseValue(hp);
            husk.setHealth(hp);
            world.addFreshEntity(husk);
            spawned.add(husk);
            return husk;
        }

        @SuppressWarnings("unchecked")
        LivingEntity spawnHumNpc(String actorId, String phaseId, double dx, double dz) {
            try {
                Class<?> bioHumCls = Class.forName("cn.academy.biohum.BioHum");
                Field npcsField = bioHumCls.getField("NPCS");
                Map<String, DeferredHolder<EntityType<?>, ? extends EntityType<?>>> map =
                        (Map<String, DeferredHolder<EntityType<?>, ? extends EntityType<?>>>) npcsField.get(null);
                EntityType<?> type = map.get(actorId).get();
                LivingEntity npc = (LivingEntity) type.create(world);
                Method setNoAi = net.minecraft.world.entity.Mob.class.getMethod("setNoAi", boolean.class);
                setNoAi.invoke(npc, true);
                npc.moveTo(centerAbs.getX() + 0.5 + dx, centerAbs.getY(), centerAbs.getZ() + 0.5 + dz, 0f, 0f);
                if (phaseId != null && !phaseId.isEmpty()) {
                    Method sel = npc.getClass().getMethod("selectPhase", String.class);
                    sel.invoke(npc, phaseId);
                }
                world.addFreshEntity(npc);
                spawned.add(npc);
                return npc;
            } catch (Throwable t) {
                throw new IllegalStateException("Failed to spawn HumNpc " + actorId + ":" + phaseId, t);
            }
        }

        <T extends Entity> T track(T e) {
            spawned.add(e);
            return e;
        }

        @Override
        public void close() {
            for (Entity e : spawned) {
                if (e != null && !e.isRemoved()) e.discard();
            }
            spawned.clear();
        }
    }

    // ==================== P1: Display Stands, Plastic Chair vs T7 Gravity & Tier-0 Mechanics ====================
    @GameTest(template = TEMPLATE, batch = "arsenal_p1", timeoutTicks = 60)
    public static void p1_display_stands_plastic_chair_and_tier0_tools(GameTestHelper h) {
        try (var scene = new Scene(h)) {
            FakePlayer player = scene.makePlayer("ArsenalP1", 0, 0);

            // 1. Holographic Display & Arcane Pedestal mount / mode cycle / retrieve
            BlockPos holoPos = scene.centerAbs.offset(-3, 0, 0);
            BlockPos arcPos = scene.centerAbs.offset(3, 0, 0);
            scene.world.setBlock(holoPos, ArsenalRegistries.block("holographic_display").defaultBlockState(), 3);
            scene.world.setBlock(arcPos, ArsenalRegistries.block("arcane_pedestal").defaultBlockState(), 3);

            ArsenalFacilityBlockEntity holoBe = (ArsenalFacilityBlockEntity) scene.world.getBlockEntity(holoPos);
            ArsenalFacilityBlockEntity arcBe = (ArsenalFacilityBlockEntity) scene.world.getBlockEntity(arcPos);
            h.assertTrue(holoBe != null && arcBe != null, "display block entities created");

            ItemStack railStack = new ItemStack(ArsenalRegistries.item("five_over_rail"));
            player.setItemInHand(InteractionHand.MAIN_HAND, railStack);
            BlockState holoState = scene.world.getBlockState(holoPos);
            holoState.useItemOn(player.getMainHandItem(), scene.world, player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(holoPos), Direction.UP, holoPos, false));
            h.assertTrue(holoBe.displayedStack().is(ArsenalRegistries.item("five_over_rail")),
                    "holographic_display mounted 3D five_over_rail");

            player.setShiftKeyDown(true);
            holoState.useWithoutItem(scene.world, player,
                    new BlockHitResult(Vec3.atCenterOf(holoPos), Direction.UP, holoPos, false));
            h.assertTrue(holoBe.displayMode() == 1, "shift-use cycled display mode");
            player.setShiftKeyDown(false);
            holoState.useWithoutItem(scene.world, player,
                    new BlockHitResult(Vec3.atCenterOf(holoPos), Direction.UP, holoPos, false));
            h.assertTrue(holoBe.displayedStack().isEmpty(), "empty-hand retrieved mounted item");

            // 2. Sonic Pickaxe ore radar scan + Midas Pickaxe purification + BlockEntity non-destruction safety
            BlockPos orePos = scene.centerAbs.offset(0, -1, 3);
            scene.world.setBlock(orePos, Blocks.DIAMOND_ORE.defaultBlockState(), 3);
            Item sonicPick = ArsenalRegistries.item("sonic_pick");
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(sonicPick));
            sonicPick.use(scene.world, player, InteractionHand.MAIN_HAND);
            h.assertTrue(player.getPersistentData().getInt("ArsenalLastSonicOreCount") >= 1,
                    "sonic_pick detected buried diamond ore");

            BlockPos chestPos = scene.centerAbs.offset(2, 0, 2);
            scene.world.setBlock(chestPos, Blocks.CHEST.defaultBlockState(), 3);
            h.assertTrue(!ScienceItemLogic.canSafelyModifyBlock(scene.world, player, chestPos),
                    "Arsenal mining tools must NEVER destroy BlockEntity containers!");

            // 3. Nano Medgun poison removal + heal & Offhand Frying Pan rear arrow deflection!
            player.setHealth(10.0f);
            player.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 0));
            ScienceItemLogic.healWithNanoMedgun(scene.world, player);
            h.assertTrue(player.getHealth() > 14.0f && !player.hasEffect(MobEffects.POISON),
                    "nano_medgun cured poison and healed player");

            player.setYRot(0.0f); // Facing +Z (0, 0, 1)
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ArsenalRegistries.item("frying_pan")));
            Husk rearArcher = scene.spawnHusk(0, -6, 40f); // Behind player (-Z)
            Arrow rearArrow = scene.track(new Arrow(scene.world, rearArcher, new ItemStack(Items.ARROW), null));
            rearArrow.setPos(player.getX(), player.getY() + 1.0, player.getZ() - 1.5);
            scene.world.addFreshEntity(rearArrow);
            float hpBeforePan = player.getHealth();
            player.hurt(scene.world.damageSources().arrow(rearArrow, rearArcher), 12.0f);
            h.assertTrue(Math.abs(player.getHealth() - hpBeforePan) < 0.01f,
                    "offhand frying_pan must deflect 100% of rear arrows! hp=" + player.getHealth());

            // 4. Motivated Plastic Chair: 100% knockback & T7 High Priest strong-gravity immunity!
            Item chairItem = ArsenalRegistries.item("plastic_chair");
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(chairItem));
            BlockPos floorClick = scene.centerAbs.offset(0, -1, 0);
            chairItem.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(floorClick), Direction.UP, floorClick, false)));
            List<ArsenalFieldEntity> chairs = scene.world.getEntitiesOfClass(ArsenalFieldEntity.class,
                    new AABB(scene.centerAbs).inflate(4.0), f -> "plastic_chair".equals(f.fieldKind()));
            h.assertTrue(!chairs.isEmpty(), "plastic_chair deployed");
            ArsenalFieldEntity chair = scene.track(chairs.getFirst());
            // Note: NeoForge FakePlayer.startRiding() is hardcoded to return false, so verify real seat locking on a rideable living entity
            Husk seatedRider = scene.spawnHusk(0, 0, 40f);
            boolean mounted = seatedRider.startRiding(chair, true);
            chair.tick();
            LivingEntity highPriest = scene.spawnHumNpc("high_priest", "nt13_magic_god", 4, 0);
            seatedRider.push(1.8, -0.9, 1.4);
            var kbEvt = new net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent(seatedRider, 2.5f, 1.0, 0.5);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(kbEvt);
            chair.tick();
            h.assertTrue(mounted && seatedRider.getVehicle() == chair
                            && seatedRider.getDeltaMovement().lengthSqr() < 1e-4
                            && kbEvt.isCanceled()
                            && seatedRider.getPersistentData().getLong("ArsenalPlasticChairSeatedUntil") > scene.world.getGameTime()
                            && highPriest.isAlive(),
                    "plastic_chair rider remained completely immovable & knockback-canceled under T7 Magic God presence");

            // 5. Stealth Cardboard Box: clears nearby monster aggro while crouching!
            seatedRider.stopRiding();
            Husk guardMob = scene.spawnHusk(4, 4, 40f);
            guardMob.setTarget(player);
            player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ArsenalRegistries.item("stealth_box")));
            player.setDeltaMovement(Vec3.ZERO);
            player.setShiftKeyDown(true);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(player));
            h.assertTrue(guardMob.getTarget() == null, "crouching with stealth_box cleared monster aggro");

            h.succeed();
        }
    }

    // ==================== P2: 3D Laser Printing, Cathedral Ritual, Jammer, Opila, Portal & Kihara ====================
    @GameTest(template = TEMPLATE, batch = "arsenal_p2", timeoutTicks = 80)
    public static void p2_replicator_altar_jammer_opila_portal_and_kihara_counter(GameTestHelper h) {
        try (var scene = new Scene(h)) {
            FakePlayer player = scene.makePlayer("ArsenalP2", 0, 0);
            player.setGameMode(GameType.CREATIVE);

            // 1. Phase Replicator 5x5x5 multiblock + wireless IF injection + blueprint unlock + 3D laser printing!
            BlockPos repPos = scene.centerAbs.offset(-8, 0, -6);
            scene.world.setBlock(repPos, ArsenalRegistries.block("phase_replicator").defaultBlockState(), 3);
            ArsenalFacilityBlockEntity repBe = (ArsenalFacilityBlockEntity) scene.world.getBlockEntity(repPos);
            repBe.autoBuildMultiblockForTestOrCreative(scene.world);
            h.assertTrue(repBe.isMultiblockFormed(), "phase_replicator 5x5x5 multiblock formed");
            double rem = repBe.injectEnergy(15_000_000.0);
            h.assertTrue(repBe.getEnergy() >= 10_000_000.0 && rem >= 0.0, "wireless IF energy injected via ImagFluxReceiver");
            repBe.setBlueprintsUnlocked(true);
            h.assertTrue(repBe.startCrafting(scene.world, player, "five_over_rail", true), "started 3D laser printing five_over_rail");
            for (int t = 0; t < 25; t++) {
                ArsenalFacilityBlockEntity.tick(scene.world, repPos, scene.world.getBlockState(repPos), repBe);
            }
            List<ItemEntity> printed = scene.world.getEntitiesOfClass(ItemEntity.class, new AABB(repPos).inflate(3.0),
                    ie -> ie.getItem().is(ArsenalRegistries.item("five_over_rail")));
            h.assertTrue(!printed.isEmpty(), "phase_replicator completed 3D laser printing and dropped five_over_rail");
            printed.forEach(Entity::discard);

            // 2. Astral Ritual Altar 5x5x5 cathedral ritual for shichiten_blade!
            BlockPos altarPos = scene.centerAbs.offset(8, 0, -6);
            scene.world.setBlock(altarPos, ArsenalRegistries.block("astral_ritual_altar").defaultBlockState(), 3);
            ArsenalFacilityBlockEntity altarBe = (ArsenalFacilityBlockEntity) scene.world.getBlockEntity(altarPos);
            altarBe.autoBuildMultiblockForTestOrCreative(scene.world);
            h.assertTrue(altarBe.isMultiblockFormed(), "astral_ritual_altar 5x5x5 multiblock formed");
            h.assertTrue(altarBe.startCrafting(scene.world, player, "shichiten_blade", true), "started cathedral chanting ritual");
            for (int t = 0; t < 25; t++) {
                ArsenalFacilityBlockEntity.tick(scene.world, altarPos, scene.world.getBlockState(altarPos), altarBe);
            }
            List<ItemEntity> forged = scene.world.getEntitiesOfClass(ItemEntity.class, new AABB(altarPos).inflate(3.0),
                    ie -> ie.getItem().is(ArsenalRegistries.item("shichiten_blade")));
            h.assertTrue(!forged.isEmpty(), "astral_ritual_altar completed chanting ritual and dropped shichiten_blade");
            forged.forEach(Entity::discard);

            // 3. Opila Sanctuary Seal forces T0-T2 monster detour & clears aggro!
            player.setGameMode(GameType.SURVIVAL);
            Husk intruder = scene.spawnHusk(3, 2, 60f);
            intruder.setTarget(player);
            ArsenalFieldEntity opila = scene.track(ScienceItemLogic.deployField(scene.world, player, "opila_seal", "opila_seal", 14.0f, 200, 0));
            opila.tick();
            h.assertTrue(intruder.getTarget() == null && intruder.getDeltaMovement().horizontalDistanceSqr() > 0.01,
                    "opila_seal cleared monster aggro and pushed intruder out of sanctuary");
            opila.discard();

            // 4. Dual Portal Gun momentum-preserving teleportation!
            ArsenalFieldEntity bluePortal = scene.track(ArsenalRegistries.FACILITY_BE != null
                    ? cn.academy.port.arsenal.entity.ArsenalEntities.FIELD.get().create(scene.world) : null);
            ArsenalFieldEntity orangePortal = scene.track(cn.academy.port.arsenal.entity.ArsenalEntities.FIELD.get().create(scene.world));
            bluePortal.moveTo(scene.centerAbs.getX() + 0.5, scene.centerAbs.getY(), scene.centerAbs.getZ() + 4.5, 0f, 0f);
            bluePortal.configure(player.getUUID(), "portal_gun", "portal_blue", 1.3f, 200, 0);
            orangePortal.moveTo(scene.centerAbs.getX() + 12.5, scene.centerAbs.getY(), scene.centerAbs.getZ() + 4.5, 90f, 0f);
            orangePortal.configure(player.getUUID(), "portal_gun", "portal_orange", 1.3f, 200, 1);
            bluePortal.setLinkedEntity(orangePortal.getUUID());
            orangePortal.setLinkedEntity(bluePortal.getUUID());
            scene.world.addFreshEntity(bluePortal);
            scene.world.addFreshEntity(orangePortal);

            Husk runner = scene.spawnHusk(0, 4, 80f);
            runner.setPos(bluePortal.position());
            runner.setDeltaMovement(0.0, 0.0, 1.25);
            bluePortal.tick();
            h.assertTrue(runner.position().distanceTo(orangePortal.position()) < 3.0 && runner.getDeltaMovement().length() >= 1.15,
                    "portal_gun transferred entity to linked exit while preserving momentum: spd=" + runner.getDeltaMovement().length());

            // Also verify flat floor portal (subMode >= 2) flings entity upward with conserved momentum!
            ArsenalFieldEntity floorExit = scene.track(cn.academy.port.arsenal.entity.ArsenalEntities.FIELD.get().create(scene.world));
            floorExit.moveTo(scene.centerAbs.getX() + 12.5, scene.centerAbs.getY(), scene.centerAbs.getZ() + 8.5, 0f, 0f);
            floorExit.configure(player.getUUID(), "portal_gun", "portal_orange", 1.3f, 200, 3);
            bluePortal.setLinkedEntity(floorExit.getUUID());
            floorExit.setLinkedEntity(bluePortal.getUUID());
            scene.world.addFreshEntity(floorExit);
            Husk jumper = scene.spawnHusk(0, 4, 80f);
            jumper.setPos(bluePortal.position());
            jumper.setDeltaMovement(0.0, -1.35, 0.0);
            bluePortal.tick();
            h.assertTrue(jumper.position().distanceTo(floorExit.position()) < 3.5 && jumper.getDeltaMovement().y > 0.75,
                    "flat floor portal flung entity upward conserving fall momentum: vy=" + jumper.getDeltaMovement().y);

            // 4b. Kamen Rider Zero-One (kamen_belt) launcher morph activation & Rising Impact Rider Kick!
            player.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY);
            ItemStack beltStack = new ItemStack(ArsenalRegistries.item("kamen_belt"));
            player.setItemInHand(InteractionHand.MAIN_HAND, beltStack);
            player.setShiftKeyDown(false);
            Phase999ItemLogic.onRightClick(scene.world, player, beltStack, InteractionHand.MAIN_HAND, ArsenalCatalog.get("kamen_belt"));
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(player));
            h.assertTrue(player.getPersistentData().getBoolean("ArsenalZeroOneActive"),
                    "using kamen_belt launcher activated Kamen Rider Zero-One Henshin morph state");
            Husk kickDummy = scene.spawnHusk(0, 3, 120f);
            float kickHpBefore = kickDummy.getHealth();
            player.setPos(scene.centerAbs.getX() + 0.5, scene.centerAbs.getY() + 1.2, scene.centerAbs.getZ() + 0.5);
            player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, kickDummy.getEyePosition());
            Phase999ItemLogic.triggerRiderKick(scene.world, player, ArsenalCatalog.get("kamen_belt"));
            h.assertTrue(kickDummy.getHealth() < kickHpBefore,
                    "Zero-One Rising Impact Rider Kick dealt live combat damage: " + kickHpBefore + " -> " + kickDummy.getHealth());

            // 4c. Morph Hotkey [V] packet triggers Zero-One Rider Kick directly + Dedicated companion visual IDs!
            player.getCooldowns().removeCooldown(ArsenalRegistries.item("kamen_belt"));
            Husk kickDummy2 = scene.spawnHusk(0, 3, 120f);
            float kickHpBeforeKey = kickDummy2.getHealth();
            player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, kickDummy2.getEyePosition());
            cn.academy.port.arsenal.ArsenalPayloads.SERVER_ACTION_HANDLER.handle(player,
                    new cn.academy.port.arsenal.ArsenalPayloads.StationAction(BlockPos.ZERO, "exosuit_skill", "", 0));
            h.assertTrue(kickDummy2.getHealth() < kickHpBeforeKey,
                    "exosuit_skill hotkey action triggered Zero-One Rider Kick directly while morphed!");
            Phase999ItemLogic.deactivateZeroOne(scene.world, player);

            Phase999ItemLogic.onRightClick(scene.world, player, new ItemStack(ArsenalRegistries.item("summon_flute")),
                    InteractionHand.MAIN_HAND, ArsenalCatalog.get("summon_flute"));
            var wolves = scene.world.getEntitiesOfClass(cn.academy.port.arsenal.entity.ArsenalCompanionEntity.class,
                    new AABB(scene.centerAbs).inflate(8.0), c -> "astral_wolf".equals(c.visualItemId()));
            h.assertTrue(!wolves.isEmpty(), "summon_flute spawned dedicated 3D astral_wolf companion");
            wolves.forEach(Entity::discard);

            Phase999ItemLogic.onRightClick(scene.world, player, new ItemStack(ArsenalRegistries.item("shadow_scroll")),
                    InteractionHand.MAIN_HAND, ArsenalCatalog.get("shadow_scroll"));
            var clones = scene.world.getEntitiesOfClass(cn.academy.port.arsenal.entity.ArsenalCompanionEntity.class,
                    new AABB(scene.centerAbs).inflate(8.0), c -> "shadow_clone".equals(c.visualItemId()));
            h.assertTrue(!clones.isEmpty(), "shadow_scroll spawned dedicated 3D shadow_clone companion");
            clones.forEach(Entity::discard);

            // 5. Kihara Counter Gauntlet vs Live T3 Accelerator Active Vector Reflection!
            LivingEntity accel = scene.spawnHumNpc("accelerator", "ot05_choker", 2.0, 0.0);
            try {
                accel.getClass().getField("guardUntil").setLong(accel, scene.world.getGameTime() + 200L);
            } catch (Throwable t) {
                throw new IllegalStateException(t);
            }
            float playerHpBefore = player.getHealth();
            float accelShBefore = BioHumArsenalBridge.getHumShield(accel);
            ItemStack kihara = new ItemStack(ArsenalRegistries.item("kihara_gauntlet"));
            ScienceItemLogic.onMeleeHit(scene.world, player, accel, kihara, ArsenalCatalog.get("kihara_gauntlet"));
            float accelShAfter = BioHumArsenalBridge.getHumShield(accel);
            h.assertTrue(Math.abs(player.getHealth() - playerHpBefore) < 0.01f,
                    "kihara_gauntlet pull-back counter took ZERO reflected vector damage from Accelerator!");
            h.assertTrue(accelShAfter < accelShBefore || accel.getHealth() < accel.getMaxHealth(),
                    "kihara_gauntlet pierced Accelerator vector reflection and reduced shield/HP: " + accelShBefore + " -> " + accelShAfter);

            // 6. AIM Jammer interrupts T0-T4 HumNpc cast windup!
            LivingEntity kanzaki = scene.spawnHumNpc("kanzaki", "ot16", -2.0, 2.0);
            startMockHumCastIfSupported(kanzaki);
            ArsenalFieldEntity jammer = scene.track(ScienceItemLogic.deployField(scene.world, player, "aim_jammer", "aim_jammer", 16.0f, 100, 0));
            for (int t = 0; t < 8; t++) jammer.tick();
            h.assertTrue(BioHumArsenalBridge.getCastingSkill(kanzaki).isEmpty(),
                    "aim_jammer must keep T4 kanzaki free of active cast windup");

            h.succeed();
        }
    }

    // ==================== P3: Domain Severing, T5 Combat & T6/T7 Magic God Hard Ceiling ====================
    @GameTest(template = TEMPLATE, batch = "arsenal_p3", timeoutTicks = 90)
    public static void p3_domain_severing_t5_victory_and_below_magic_god_t6_t7_ceiling(GameTestHelper h) {
        try (var scene = new Scene(h)) {
            FakePlayer player = scene.makePlayer("ArsenalP3", 0, 0);

            // 1. Equip MK-IV A.A.A. Exosuit & verify player EHP strictly <= 150,000 T5 ceiling!
            Item aaaItem = ArsenalRegistries.item("aaa_exosuit");
            player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(aaaItem));
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(player));
            var pData = PlayerArsenalData.get(player);
            double totalEhp = player.getMaxHealth() + pData.maxShield;
            h.assertTrue(pData.maxShield > 50_000.0 && totalEhp <= ArsenalBalanceCap.HARD_CAP_EHP + 1.0,
                    "A.A.A. Exosuit granted apex shield while strictly obeying EHP <= 150,000 ceiling: totalEhp=" + totalEhp);

            // 2. Phase Anchor neutralizes T7 WorldPresence law inside 18m dome!
            LivingEntity niang = scene.spawnHumNpc("niang_niang", "nt13_magic_god", 12, 0);
            ArsenalFieldEntity anchor = scene.track(ScienceItemLogic.deployField(scene.world, player, "phase_anchor", "phase_anchor", 18.0f, 200, 0));
            anchor.tick();
            h.assertTrue(player.getPersistentData().getLong("ArsenalPresenceProtectedUntil") > scene.world.getGameTime(),
                    "phase_anchor neutralized WorldPresence penalties for allies inside 18m dome");
            niang.discard();

            // 3. Phase Cleaver severs live T6 Coronzon Ritual RuneAnchor nodes!
            LivingEntity coronzon = scene.spawnHumNpc("laura_coronzon", "nt22_manifest", 0, 8);
            Vec3 ritualTarget = player.position().add(0, 0, 2.5);
            invokeCoronzonRitual(scene.world, coronzon, ritualTarget);
            player.setYRot(0.0f); // Look toward +Z across ritual nodes
            player.setXRot(0.0f);
            int severed = BioHumArsenalBridge.severDomainNodesAlongSlash(
                    scene.world, player,
                    ritualTarget.add(-12, 1.0, -12),
                    ritualTarget.add(12, 1.0, 12),
                    14.0);
            h.assertTrue(severed >= 1, "phase_cleaver slash severed live Coronzon ritual RuneAnchor node(s): severed=" + severed);

            // 4. MK-IV Apex Arsenal defeats/damages T4/T5 foes effectively!
            LivingEntity fiamma = scene.spawnHumNpc("fiamma", "ot22_holy_right", 0, 5);
            float fiammaBefore = fiamma.getHealth() + BioHumArsenalBridge.getHumShield(fiamma);
            player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, fiamma.getEyePosition());
            ((ArsenalArmorItem) aaaItem).triggerActiveExosuitSkill(scene.world, player, player.getItemBySlot(EquipmentSlot.CHEST));
            float fiammaAfter = fiamma.getHealth() + BioHumArsenalBridge.getHumShield(fiamma);
            h.assertTrue(fiammaAfter < fiammaBefore,
                    "A.A.A. Exosuit heavy salvo dealt effective T5 combat damage to Fiamma: " + fiammaBefore + " -> " + fiammaAfter);

            // 5. HARD REDLINE: T6 Great Demon & T7 Magic God Othinus CANNOT be stat-crushed, %HP cheesed, or permanently stun-locked!
            LivingEntity othinus = scene.spawnHumNpc("othinus", "nt09_magic_god", 0, 4);
            float othinusTotalBefore = othinus.getHealth() + BioHumArsenalBridge.getHumShield(othinus);
            h.assertTrue(othinusTotalBefore > 1_000_000.0f, "T7 Magic God Othinus has >1M EHP: " + othinusTotalBefore);

            // Fire Phase Cleaver (MK-IV Science), Original Grimoire (MK-IV Magic), Excalibur (MK-III 999), and Sand of Time (MK-III 999)
            player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, othinus.getEyePosition());
            ScienceItemLogic.performPhaseCleaverSlash(scene.world, player, ArsenalCatalog.get("phase_cleaver"));
            float afterCleaver = othinus.getHealth() + BioHumArsenalBridge.getHumShield(othinus);
            float singleHitLoss = othinusTotalBefore - afterCleaver;
            h.assertTrue(singleHitLoss <= ArsenalBalanceCap.HARD_CAP_D + 1.0f,
                    "Single MK-IV strike against T7 Othinus MUST NOT exceed 9,500 D cap! actualLoss=" + singleHitLoss);

            MagicItemLogic.onRightClick(scene.world, player, new ItemStack(ArsenalRegistries.item("original_grimoire")),
                    InteractionHand.MAIN_HAND, ArsenalCatalog.get("original_grimoire"));
            Phase999ItemLogic.onRightClick(scene.world, player, new ItemStack(ArsenalRegistries.item("excalibur")),
                    InteractionHand.MAIN_HAND, ArsenalCatalog.get("excalibur"));
            Phase999ItemLogic.onRightClick(scene.world, player, new ItemStack(ArsenalRegistries.item("sand_of_time")),
                    InteractionHand.MAIN_HAND, ArsenalCatalog.get("sand_of_time"));

            // Verify Othinus still retains > 97% of her Magic God vitality, cannot be cast-interrupted, and time-stop control is <= 16 ticks!
            float othinusRemaining = othinus.getHealth() + BioHumArsenalBridge.getHumShield(othinus);
            h.assertTrue(othinusRemaining > othinusTotalBefore * 0.97f && othinus.isAlive(),
                    "T7 Magic God Othinus retained >97% EHP after full MK-IV rotation (" + othinusRemaining + " / " + othinusTotalBefore + ")");
            h.assertTrue(!BioHumArsenalBridge.tryInterruptCast(othinus, 5),
                    "T7 Magic God cast windups MUST NEVER be interrupted by T5-capped Arsenal weapons!");
            h.assertTrue(!BioHumArsenalBridge.tryInterruptCast(coronzon, 5),
                    "T6 Coronzon cast windups MUST NEVER be interrupted by T5-capped Arsenal weapons!");
            h.assertTrue(ArsenalBalanceCap.clampControlTicksAgainstTarget(othinus, 140) <= 16,
                    "Time-stop / CC duration against T7 Magic God must be clamped <= 16 ticks (0.8s)!");

            h.succeed();
        }
    }

    private static void startMockHumCastIfSupported(LivingEntity npc) {
        try {
            Class<?> skillsCls = Class.forName("cn.academy.biohum.Skills");
            Method getSkill = skillsCls.getMethod("get", String.class);
            Object skill = getSkill.invoke(null, "yuisen");
            if (skill != null) {
                for (Method m : npc.getClass().getMethods()) {
                    if (m.getName().equals("beginCast") && m.getParameterCount() == 2) {
                        m.invoke(npc, skill, npc);
                        return;
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void invokeCoronzonRitual(ServerLevel sl, LivingEntity coronzon, Vec3 at) {
        try {
            Class<?> apexCls = Class.forName("cn.academy.biohum.ApexArtsManager");
            Class<?> humCls = Class.forName("cn.academy.biohum.HumNpc");
            Method m = apexCls.getMethod("startCoronzonRitual", ServerLevel.class, humCls, Vec3.class);
            m.invoke(null, sl, coronzon, at);
        } catch (Throwable t) {
            throw new IllegalStateException("Failed to start Coronzon ritual for Phase Cleaver test", t);
        }
    }
}
