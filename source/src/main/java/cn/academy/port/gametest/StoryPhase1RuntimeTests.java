package cn.academy.port.gametest;

import cn.academy.port.AbilityStorage;
import cn.academy.port.api.AbilityCalculationEvent;
import cn.academy.port.api.NativeShieldEvent;
import cn.academy.port.api.SkillPerformEvent;
import cn.academy.port.city.CityNpcContent;
import cn.academy.port.city.CityNpcEntity;
import cn.academy.port.city.defense.CityDefense;
import cn.academy.port.city.defense.CityDefenseData;
import cn.academy.port.story.CityStoryItems;
import cn.academy.port.story.StoryEncounterContext;
import cn.academy.port.story.StoryLootDropper;
import cn.academy.port.story.StoryTracker;
import cn.academy.port.story.StoryWaveSpawner;
import cn.academy.port.story.UrbanCalibrator;
import com.mojang.authlib.GameProfile;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.GameTestHooks;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("academy_story_phase1")
@PrefixGameTestTemplate(false)
@EventBusSubscriber(modid = "academy")
public final class StoryPhase1RuntimeTests {
    private static final String TEMPLATE = "story_p1_empty";

    @SubscribeEvent
    public static void template(LevelEvent.Load event) {
        if (!GameTestHooks.isGametestEnabled() || !(event.getLevel() instanceof ServerLevel w)) return;
        var t = new CompoundTag();
        var size = new ListTag();
        for (int n : new int[]{64, 16, 64}) size.add(IntTag.valueOf(n));
        t.put("size", size);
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
        t.put("blocks", blocks);
        t.put("palette", palette);
        t.put("entities", new ListTag());
        w.getStructureManager()
                .getOrCreate(ResourceLocation.fromNamespaceAndPath("academy_story_phase1", TEMPLATE))
                .load(w.registryAccess().lookupOrThrow(Registries.BLOCK), t);
    }

    private static BlockPos arena(GameTestHelper h) {
        for (int x = 1; x < 63; x++) {
            for (int z = 1; z < 63; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            }
        }
        return h.absolutePos(new BlockPos(32, 2, 32));
    }

    private static FakePlayer player(GameTestHelper h, BlockPos at) {
        var p = new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), "StoryTester"));
        p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0f, 0f);
        return p;
    }

    @GameTest(template = TEMPLATE, batch = "story_p1_01", timeoutTicks = 100)
    public static void prologue_to_calibrator_wave_spawn_and_progression(GameTestHelper h) {
        BlockPos center = arena(h);
        ServerLevel world = h.getLevel();
        FakePlayer p = player(h, center);
        try {
            StoryTracker.setStageIndex(p, 0);
            h.assertTrue(StoryWaveSpawner.startEncounter(p, StoryTracker.Stage.PROLOGUE, center),
                    "prologue encounter starts");
            var s0 = StoryWaveSpawner.activeSession(p);
            h.assertTrue(s0 != null && s0.aliveEnemies.size() == 2, "prologue spawns 2 custom mod operatives");
            boolean sawStiyl = false;
            for (UUID id : List.copyOf(s0.aliveEnemies)) {
                Entity e = world.getEntity(id);
                var key = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
                boolean validModActor = e instanceof CityNpcEntity || "acabiohum".equals(key.getNamespace());
                if ("stiyl".equals(key.getPath())) sawStiyl = true;
                h.assertTrue(validModActor, "enemy is CityNpcEntity or acabiohum HumNpc, not vanilla zombie: " + key);
                h.assertFalse(e instanceof Zombie, "vanilla zombies must never be spawned");
                h.assertFalse(e.isCustomNameVisible(), "story enemy hides always-on nameplate to prevent overlap");
                h.assertTrue(StoryEncounterContext.isStoryEnemy(e), "enemy registered in StoryEncounterContext");
            }
            h.assertTrue(sawStiyl, "prologue V2.0 includes canon Stiyl Magnus rune probe");
            StoryWaveSpawner.abortPlayer(p, true);

            // Calibrator finale boss + 2 escorts
            h.assertTrue(StoryWaveSpawner.startEncounter(p, StoryTracker.Stage.CALIBRATOR, center),
                    "calibrator encounter starts");
            var s4 = StoryWaveSpawner.activeSession(p);
            h.assertTrue(s4 != null && s4.aliveEnemies.size() == 3, "calibrator spawns boss + 2 escorts");
            boolean hasBoss = false;
            for (UUID id : List.copyOf(s4.aliveEnemies)) {
                Entity e = world.getEntity(id);
                if (e instanceof UrbanCalibrator.Boss) hasBoss = true;
                h.assertFalse(e instanceof Zombie, "calibrator wave contains no zombies");
            }
            h.assertTrue(hasBoss, "UrbanCalibrator.Boss spawned in Stage 4");
            StoryWaveSpawner.abortPlayer(p, true);

            // Stage progression & completion
            StoryTracker.completeStage(p, StoryTracker.Stage.PROLOGUE);
            h.assertTrue(StoryTracker.currentStageIndex(p) == 1, "stage advances from 0 to 1");
            StoryTracker.completeStage(p, StoryTracker.Stage.CALIBRATOR);
            h.assertTrue(StoryTracker.isPhase1Complete(p), "completing calibrator finishes Act 1");
            h.assertTrue(StoryTracker.currentStage(p) == StoryTracker.Stage.ACT2_THEATERS,
                    "Act 2 three open theaters unlocked after Calibrator");
        } finally {
            StoryWaveSpawner.abortPlayer(p, true);
            AbilityStorage.remove(p);
        }
        h.succeed();
    }

    @GameTest(template = TEMPLATE, batch = "story_p1_02", timeoutTicks = 100)
    public static void city_defense_and_o5_exempt_during_story_encounter(GameTestHelper h) {
        BlockPos center = arena(h);
        ServerLevel world = h.getLevel();
        CityDefense.allowTestWorld(world);
        CityDefenseData.get(world).teams.clear();
        FakePlayer p = player(h, center);
        CityNpcEntity bystander = CityNpcContent.NPC.get().create(world);
        try {
            bystander.moveTo(center.getX() + 3.5, center.getY(), center.getZ() + 0.5, 0, 0);
            bystander.setNoAi(true);
            bystander.setInvulnerable(false);
            world.addFreshEntity(bystander);

            h.assertTrue(StoryWaveSpawner.startEncounter(p, StoryTracker.Stage.PROLOGUE, center),
                    "encounter starts for exemption check");
            var session = StoryWaveSpawner.activeSession(p);
            UUID enemyId = session.aliveEnemies.iterator().next();
            LivingEntity enemy = (LivingEntity) world.getEntity(enemyId);

            h.assertFalse(CityDefense.civilian(enemy), "story enemy is never treated as civilian");
            h.assertTrue(StoryEncounterContext.isEncounterCombat(bystander, p), "player in encounter is exempt");
            enemy.hurt(world.damageSources().playerAttack(p), 2.0f);
            bystander.hurt(world.damageSources().playerAttack(p), 1.0f);

            h.assertTrue(CityDefenseData.get(world).teams.isEmpty(),
                    "CityDefense / O5 must not dispatch during story encounter");
        } finally {
            StoryWaveSpawner.abortPlayer(p, true);
            if (bystander != null) bystander.discard();
            CityDefenseData.get(world).teams.clear();
            AbilityStorage.remove(p);
        }
        h.succeed();
    }

    @GameTest(template = TEMPLATE, batch = "story_p1_03", timeoutTicks = 100)
    public static void calibrator_core_auto_shield_and_overload_clear(GameTestHelper h) {
        BlockPos center = arena(h);
        ServerLevel world = h.getLevel();
        FakePlayer p = player(h, center);
        try {
            CityStoryItems.resetRuntimeState(p.getUUID());
            p.getInventory().add(new ItemStack(CityStoryItems.CALIBRATOR_CORE.get()));
            var state = AbilityStorage.get(p);
            state.selectCategory("electromaster");
            state.setLevel(3);
            state.overload = 80.0;
            state.overloadFine = false;

            var shieldEvent = new NativeShieldEvent(p, world.damageSources().generic(), BigDecimal.valueOf(8.0));
            NeoForge.EVENT_BUS.post(shieldEvent);

            h.assertTrue(shieldEvent.remaining().compareTo(BigDecimal.ZERO) == 0,
                    "calibrator_core emergency barrier absorbs incoming hit");
            h.assertTrue(state.overload == 0.0 && state.overloadFine,
                    "calibrator_core clears overload and restores overloadFine");
            h.assertTrue(CityStoryItems.calibratorCooldownRemaining(p) > 0,
                    "calibrator_core starts 45s cooldown");
        } finally {
            CityStoryItems.resetRuntimeState(p.getUUID());
            AbilityStorage.remove(p);
        }
        h.succeed();
    }

    @GameTest(template = TEMPLATE, batch = "story_p1_04", timeoutTicks = 100)
    public static void aim_boost_chip_grants_proficiency_and_extra_cp(GameTestHelper h) {
        BlockPos center = arena(h);
        ServerLevel world = h.getLevel();
        FakePlayer p = player(h, center);
        try {
            var state = AbilityStorage.get(p);
            state.selectCategory("electromaster");
            state.setLevel(1);
            state.learn("arc_gen");
            state.setSkillExp("arc_gen", 0.0f);
            double beforeExtra = state.extraCp;

            ItemStack chips = new ItemStack(CityStoryItems.AIM_BOOST_CHIP.get(), 2);
            p.setItemInHand(InteractionHand.MAIN_HAND, chips);
            var res = chips.getItem().use(world, p, InteractionHand.MAIN_HAND);

            h.assertTrue(res.getResult().consumesAction(), "aim_boost_chip use succeeds");
            h.assertTrue(state.exp("arc_gen") >= 0.249, "skill proficiency boosted by +25%");
            h.assertTrue(state.extraCp > beforeExtra, "reserve extraCp increased");
            h.assertTrue(p.getMainHandItem().getCount() == 1, "1 chip consumed");
        } finally {
            AbilityStorage.remove(p);
        }
        h.succeed();
    }

    @GameTest(template = TEMPLATE, batch = "story_p1_05", timeoutTicks = 100)
    public static void student_id_passive_cp_and_overload_recovery_bonus(GameTestHelper h) {
        BlockPos center = arena(h);
        FakePlayer p = player(h, center);
        try {
            // Lv1 -> +10%
            p.getInventory().setItem(0, CityStoryItems.createStudentId(1));
            var cp1 = new AbilityCalculationEvent.CPRecoverSpeed(p, 1.0f);
            var ov1 = new AbilityCalculationEvent.OverloadRecoverSpeed(p, 1.0f);
            NeoForge.EVENT_BUS.post(cp1);
            NeoForge.EVENT_BUS.post(ov1);
            h.assertTrue(Math.abs(cp1.value - 1.10f) < 1e-4f && Math.abs(ov1.value - 1.10f) < 1e-4f,
                    "Lv1 student_id gives +10% CP and overload recovery");

            // Lv5 -> +40% CP / +35% overload
            p.getInventory().setItem(0, CityStoryItems.createStudentId(5));
            var cp5 = new AbilityCalculationEvent.CPRecoverSpeed(p, 1.0f);
            var ov5 = new AbilityCalculationEvent.OverloadRecoverSpeed(p, 1.0f);
            NeoForge.EVENT_BUS.post(cp5);
            NeoForge.EVENT_BUS.post(ov5);
            h.assertTrue(Math.abs(cp5.value - 1.40f) < 1e-4f && Math.abs(ov5.value - 1.35f) < 1e-4f,
                    "Lv5 student_id gives +40% CP and +35% overload recovery");
        } finally {
            AbilityStorage.remove(p);
        }
        h.succeed();
    }

    @GameTest(template = TEMPLATE, batch = "story_p1_06", timeoutTicks = 100)
    public static void dual_insurance_loot_drop_and_void_recovery(GameTestHelper h) {
        BlockPos center = arena(h);
        ServerLevel world = h.getLevel();
        FakePlayer p = player(h, center);
        try {
            Vec3 dropAt = Vec3.atCenterOf(center);
            List<ItemEntity> dropped = StoryLootDropper.dropGuaranteed(world, dropAt, p,
                    List.of(new ItemStack(CityStoryItems.PULSE_TRACKER.get())));
            h.assertTrue(dropped.size() == 1, "one glowing story loot entity spawned");
            ItemEntity entity = dropped.getFirst();
            h.assertTrue(entity.isCurrentlyGlowing() && entity.isInvulnerable(),
                    "dropped story loot is glowing and invulnerable");

            entity.discard();
            StoryLootDropper.checkFailsafe(world.getServer());
            for (int i = 0; i < p.getInventory().items.size(); i++) {
                p.getInventory().items.set(i, new ItemStack(Items.COBBLESTONE, 64));
            }
            StoryLootDropper.deliverDirect(p, new ItemStack(CityStoryItems.CALIBRATOR_CORE.get()));
            h.assertTrue(StoryLootDropper.mailboxCount(p) == 1, "full inventory routes loot to persistent mailbox");
            p.getInventory().items.set(0, ItemStack.EMPTY);
            h.assertTrue(StoryLootDropper.claimMailbox(p) == 1, "claimMailbox recovers item into freed slot");
            h.assertTrue(p.getInventory().items.get(0).is(CityStoryItems.CALIBRATOR_CORE.get()),
                    "recovered item matches calibrator_core");
        } finally {
            AbilityStorage.remove(p);
        }
        h.succeed();
    }

    @GameTest(template = TEMPLATE, batch = "story_p2_07", timeoutTicks = 120)
    public static void phase2_theaters_branch_completion_and_relic_effects(GameTestHelper h) {
        BlockPos center = arena(h);
        ServerLevel world = h.getLevel();
        FakePlayer p = player(h, center);
        try {
            // 1. Branch completion advances Act 2 (stage 5) -> Act 3 (stage 6) -> Complete (stage 8)
            StoryTracker.setStageIndex(p, 5);
            StoryTracker.completeEncounter(p, StoryTracker.Encounter.D17_MUGINO);
            h.assertTrue(StoryTracker.currentStageIndex(p) == 5 && StoryTracker.act2Mask(p) == 1,
                    "1/3 Act 2 branch keeps stage 5 with bitmask 1");
            StoryTracker.completeEncounter(p, StoryTracker.Encounter.D21_TITAN);
            StoryTracker.completeEncounter(p, StoryTracker.Encounter.D20_TOURNAMENT);
            h.assertTrue(StoryTracker.currentStageIndex(p) == 6,
                    "all 3 Act 2 branches unlock Stage 6 (Windowless Tower Aleister)");
            StoryTracker.completeEncounter(p, StoryTracker.Encounter.ALEISTER);
            h.assertTrue(StoryTracker.currentStageIndex(p) == 7,
                    "Aleister unlocks Stage 7 (Magic Gods)");
            StoryTracker.completeEncounter(p, StoryTracker.Encounter.MAGIC_GODS);
            h.assertTrue(StoryTracker.isAllComplete(p),
                    "Magic Gods completes the full Act 1-3 story");

            // 2. Phase Key -20% CP cost & Titan Core / Magic God Crest reserve shield
            CityStoryItems.resetRuntimeState(p.getUUID());
            p.getInventory().setItem(0, new ItemStack(CityStoryItems.ALEISTER_PHASE_KEY.get()));
            var perf = new SkillPerformEvent(p, "railgun", 10.0f, 100.0f, false, false);
            NeoForge.EVENT_BUS.post(perf);
            h.assertTrue(Math.abs(perf.cp - 80.0f) < 1e-3f,
                    "aleister_phase_key reduces skill CP cost by 20%");

            p.getInventory().setItem(1, new ItemStack(CityStoryItems.TITAN_CORE.get()));
            p.getInventory().setItem(2, new ItemStack(CityStoryItems.MAGIC_GOD_CREST.get()));
            double cap = CityStoryItems.computePassiveReserveCap(p);
            h.assertTrue(cap > 0.0, "titan_core + magic_god_crest grant positive reserve shield cap");
            var ev = new NativeShieldEvent(p, world.damageSources().generic(), BigDecimal.valueOf(5.0));
            NeoForge.EVENT_BUS.post(ev);
            h.assertTrue(ev.remaining().compareTo(BigDecimal.ZERO) == 0,
                    "passive reserve shield absorbs incoming damage");

            // 3. Verify BioHum Mugino & Titan Lava Rex spawn cleanly without vanilla zombies
            h.assertTrue(StoryWaveSpawner.startEncounter(p, StoryTracker.Encounter.D17_MUGINO, center),
                    "D17 Mugino encounter starts");
            var muginoSession = StoryWaveSpawner.activeSession(p);
            h.assertTrue(muginoSession != null && muginoSession.aliveEnemies.size() == 3,
                    "D17 spawns Mugino + 2 hound operatives");
            StoryWaveSpawner.abortPlayer(p, true);

            h.assertTrue(StoryWaveSpawner.startEncounter(p, StoryTracker.Encounter.D21_TITAN, center),
                    "D21 Titan encounter starts");
            var titanSession = StoryWaveSpawner.activeSession(p);
            h.assertTrue(titanSession != null && titanSession.aliveEnemies.size() == 1,
                    "D21 spawns Lava Rex titan boss");
            StoryWaveSpawner.abortPlayer(p, true);

            // 4. Verify V2.0 canon order & pure science D20 tournament
            var d20Ids = StoryWaveSpawner.waveEnemyIds(StoryTracker.Encounter.D20_TOURNAMENT);
            h.assertTrue(d20Ids.equals(List.of("kuroko", "misaki", "mikoto", "accelerator")),
                    "D20 tournament must be pure science-side (no Kanzaki): " + d20Ids);
            var magicGodIds = StoryWaveSpawner.waveEnemyIds(StoryTracker.Encounter.MAGIC_GODS);
            h.assertTrue(magicGodIds.equals(List.of("fiamma", "othinus", "high_priest")),
                    "Magic Gods must follow strict canon order OT22->NT09->NT13: " + magicGodIds);
            var prologueIds = StoryWaveSpawner.waveEnemyIds(StoryTracker.Encounter.PROLOGUE);
            h.assertTrue(prologueIds.contains("stiyl"), "Prologue includes Stiyl rune probe");
            var broadcastIds = StoryWaveSpawner.waveEnemyIds(StoryTracker.Encounter.BROADCAST);
            h.assertTrue(broadcastIds.contains("accelerator"), "Ch.1 Sisters Arc includes Accelerator");
            var studentIds = StoryWaveSpawner.waveEnemyIds(StoryTracker.Encounter.STUDENT);
            h.assertTrue(studentIds.contains("kihara_amata"), "Ch.2 Hound Dogs includes Amata Kihara");
            var protocolIds = StoryWaveSpawner.waveEnemyIds(StoryTracker.Encounter.PROTOCOL);
            h.assertTrue(protocolIds.contains("kakine"), "Ch.3 Darkside War includes Kakine Teitoku");

            // 5. Verify CitySpreadGuard blocks titanecology terrain spread inside Academy City
            var titanEntityType = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                    .getOptional(ResourceLocation.fromNamespaceAndPath("titanecology", "te_combiner_vanguard_wolf"))
                    .orElse(null);
            if (titanEntityType != null) {
                Entity teMob = titanEntityType.create(world);
                if (teMob != null) {
                    h.assertTrue(cn.academy.port.story.CitySpreadGuard.isTitanEcologyEntity(teMob),
                            "CitySpreadGuard detects dev.titanecology.* entities");
                    var cityLevel = world.getServer().getLevel(cn.academy.port.city.portal.CityPortalTravel.CITY);
                    if (cityLevel != null) {
                        h.assertTrue(cn.academy.port.story.CitySpreadGuard.shouldBlockGrief(cityLevel, teMob),
                                "CitySpreadGuard blocks titanecology spread in academy:story_city_map");
                        // 6. Verify StoryWorldBeacons pre-mounting helper works safely in Academy City
                        boolean mounted = cn.academy.port.story.StoryWorldBeacons.ensureBeaconsNear(
                                cityLevel, StoryTracker.Encounter.PROLOGUE.target, 32);
                        h.assertTrue(mounted || cn.academy.port.story.StoryWorldBeacons.isPlaced(cityLevel, StoryTracker.Encounter.PROLOGUE),
                                "StoryWorldBeacons ensures 3D beacon near PROLOGUE coordinate in city");
                    }
                    teMob.discard();
                }
            }
        } finally {
            StoryWaveSpawner.abortPlayer(p, true);
            CityStoryItems.resetRuntimeState(p.getUUID());
            AbilityStorage.remove(p);
        }
        h.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "story_p1_apex")
    public static void apex_combat_guard_and_pierce_contract(GameTestHelper h) {
        ServerLevel world = h.getLevel();
        BlockPos origin = h.absolutePos(new BlockPos(2, 2, 2));
        FakePlayer creative = new FakePlayer(world, new GameProfile(UUID.randomUUID(), "ApexCreative"));
        creative.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        creative.moveTo(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0f, 0f);
        FakePlayer survival = new FakePlayer(world, new GameProfile(UUID.randomUUID(), "ApexSurvival"));
        survival.moveTo(origin.getX() + 2.5, origin.getY(), origin.getZ() + 0.5, 0f, 0f);
        var created = new java.util.ArrayList<Entity>();
        try {
            // 1. Whitelisted Titan, WorldBoss, shielded UrbanCalibrator, shielded GuardianEntity block indirect env damage
            var titan = cn.academy.port.titan.TitanBlocks.TYPES.get("lava_rex").get().create(world);
            h.assertTrue(titan != null, "lava_rex created");
            titan.moveTo(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0f, 0f);
            world.addFreshEntity(titan);
            created.add(titan);

            var wb = cn.academy.port.worldboss.WorldBossContent.BOSS.get().create(world);
            h.assertTrue(wb != null, "world_boss created");
            wb.moveTo(origin.getX() + 4.5, origin.getY(), origin.getZ() + 0.5, 0f, 0f);
            world.addFreshEntity(wb);
            created.add(wb);

            var cal = UrbanCalibrator.BOSS.get().create(world);
            h.assertTrue(cal != null, "calibrator created");
            cal.moveTo(origin.getX() + 6.5, origin.getY(), origin.getZ() + 0.5, 0f, 0f);
            cn.academy.port.highpower.HighPowerCombat.enroll(cal, 5);
            world.addFreshEntity(cal);
            created.add(cal);

            var guard = cn.academy.port.city.defense.CityDefenseContent.GUARD.get().create(world);
            h.assertTrue(guard != null, "guardian created");
            guard.moveTo(origin.getX() + 8.5, origin.getY(), origin.getZ() + 0.5, 0f, 0f);
            cn.academy.port.highpower.HighPowerCombat.enroll(guard, 4);
            world.addFreshEntity(guard);
            created.add(guard);

            for (LivingEntity boss : List.of(titan, wb, cal, guard)) {
                float before = boss.getHealth();
                boss.invulnerableTime = 0;
                h.assertTrue(!boss.hurt(world.damageSources().fall(), 10f), boss.getType() + " blocks fall");
                h.assertTrue(!boss.hurt(world.damageSources().onFire(), 10f), boss.getType() + " blocks fire");
                h.assertTrue(!boss.hurt(world.damageSources().lava(), 10f), boss.getType() + " blocks lava");
                h.assertTrue(!boss.hurt(world.damageSources().drown(), 10f), boss.getType() + " blocks drown");
                h.assertTrue(!boss.hurt(world.damageSources().inWall(), 10f), boss.getType() + " blocks inWall");
                h.assertTrue(!boss.hurt(world.damageSources().cactus(), 10f), boss.getType() + " blocks cactus");
                h.assertTrue(!boss.hurt(world.damageSources().freeze(), 10f), boss.getType() + " blocks freeze");
                h.assertTrue(!boss.hurt(world.damageSources().wither(), 10f), boss.getType() + " blocks wither");
                h.assertTrue(boss.getHealth() == before, boss.getType() + " keeps full HP vs env");
            }
            // Direct player attack MUST still damage apex bosses
            float titanBeforeDirect = titan.getHealth();
            titan.invulnerableTime = 0;
            h.assertTrue(titan.hurt(world.damageSources().playerAttack(survival), 15f)
                    && titan.getHealth() < titanBeforeDirect, "lava_rex still takes direct player attack");

            // 2. BioHum shielded T7 Othinus blocks env, unshielded T0 civilian takes env
            var othinusType = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                    .getOptional(ResourceLocation.fromNamespaceAndPath("acabiohum", "othinus")).orElse(null);
            var satenType = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                    .getOptional(ResourceLocation.fromNamespaceAndPath("acabiohum", "saten")).orElse(null);
            if (othinusType != null && othinusType.create(world) instanceof LivingEntity othinus) {
                // Default spawned othinus is 15cm Understander (nt10_after, T1=150 HP); switch to True Magic God T7 phase.
                CompoundTag nbt = new CompoundTag();
                othinus.saveWithoutId(nbt);
                nbt.putString("PhaseId", "nt09_magic_god");
                othinus.load(nbt);
                othinus.setHealth(othinus.getMaxHealth());
                othinus.moveTo(origin.getX() + 10.5, origin.getY(), origin.getZ() + 0.5, 0f, 0f);
                world.addFreshEntity(othinus);
                created.add(othinus);
                h.assertTrue(othinus.getMaxHealth() >= 2.5e16f,
                        "T7 othinus maxHealth must be in 1e16 range, got " + othinus.getMaxHealth());
                h.assertTrue(cn.academy.port.highpower.PlayerShieldArmor.isApexGuarded(othinus),
                        "shielded T7 othinus must be apex-guarded");
                h.assertTrue(!othinus.hurt(world.damageSources().cactus(), 10f), "othinus blocks cactus");
                h.assertTrue(!othinus.hurt(world.damageSources().onFire(), 10f), "othinus blocks fire");
            }
            if (satenType != null && satenType.create(world) instanceof LivingEntity saten) {
                saten.moveTo(origin.getX() + 12.5, origin.getY(), origin.getZ() + 0.5, 0f, 0f);
                world.addFreshEntity(saten);
                created.add(saten);
                h.assertTrue(!cn.academy.port.highpower.PlayerShieldArmor.isApexGuarded(saten),
                        "T0 civilian saten must NOT be apex-guarded");
                saten.invulnerableTime = 0;
                h.assertTrue(saten.hurt(world.damageSources().onFire(), 4f), "T0 saten still takes fire damage");
            }

            // 3. Ordinary mobs (vanilla Zombie, optional titanecology / acafauna) remain unguarded
            Zombie z = new Zombie(world);
            z.moveTo(origin.getX() + 14.5, origin.getY(), origin.getZ() + 0.5, 0f, 0f);
            world.addFreshEntity(z);
            created.add(z);
            h.assertTrue(!cn.academy.port.highpower.PlayerShieldArmor.isApexGuarded(z),
                    "ordinary zombie must NOT be apex-guarded");
            h.assertTrue(z.hurt(world.damageSources().fall(), 5f) && z.getHealth() < z.getMaxHealth(),
                    "ordinary zombie still takes fall damage");

            var teType = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                    .getOptional(ResourceLocation.fromNamespaceAndPath("titanecology", "te_combiner_vanguard_wolf"))
                    .orElse(null);
            if (teType != null && teType.create(world) instanceof LivingEntity teMob) {
                teMob.moveTo(origin.getX() + 16.5, origin.getY(), origin.getZ() + 0.5, 0f, 0f);
                world.addFreshEntity(teMob);
                created.add(teMob);
                h.assertTrue(!cn.academy.port.highpower.PlayerShieldArmor.isApexGuarded(teMob),
                        "titanecology mob must NOT be apex-guarded");
            }

            // 4. hurtApex clears invulnerableTime=20, bypasses per-hit cap, skips creative player
            Zombie capped = new Zombie(world) {
                @Override public boolean hurt(net.minecraft.world.damagesource.DamageSource s, float amount) {
                    return super.hurt(s, Math.min(2.0f, amount));
                }
            };
            capped.moveTo(origin.getX() + 18.5, origin.getY(), origin.getZ() + 0.5, 0f, 0f);
            world.addFreshEntity(capped);
            created.add(capped);
            capped.invulnerableTime = 20;
            float beforeCap = capped.getHealth();
            h.assertTrue(cn.academy.port.api.NativeCombatDamage.hurtApex(capped, world.damageSources().mobAttack(titan), 10f),
                    "hurtApex penetrates invulnerableTime=20");
            h.assertTrue(beforeCap - capped.getHealth() > 2.5f,
                    "hurtApex bypasses per-hit 2.0 cap: lost=" + (beforeCap - capped.getHealth()));

            float creativeBefore = creative.getHealth();
            h.assertTrue(!cn.academy.port.api.NativeCombatDamage.hurtApex(creative, world.damageSources().mobAttack(titan), 10f)
                    && creative.getHealth() == creativeBefore,
                    "hurtApex never damages creative player");
        } finally {
            for (Entity e : created) e.discard();
        }
        h.succeed();
    }
}
