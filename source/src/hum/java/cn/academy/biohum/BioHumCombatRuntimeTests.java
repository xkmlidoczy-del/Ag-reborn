package cn.academy.biohum;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.GameTestHooks;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Live server-side NeoForge GameTests verifying acabiohum roster balance, shield mechanics, bug fixes & summon scaling. */
@GameTestHolder("acabiohum_combat_qa")
@PrefixGameTestTemplate(false)
@EventBusSubscriber(modid = BioHum.ID)
public final class BioHumCombatRuntimeTests {
    private static final String TEMPLATE = "hum_empty";

    private BioHumCombatRuntimeTests() {}

    @SubscribeEvent
    public static void template(LevelEvent.Load event) {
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
                .getOrCreate(ResourceLocation.fromNamespaceAndPath("acabiohum_combat_qa", TEMPLATE))
                .load(world.registryAccess().lookupOrThrow(Registries.BLOCK), root);
    }

    private static final class TrackedScene implements AutoCloseable {
        final ServerLevel world;
        final Vec3 origin;
        final List<Entity> entities = new ArrayList<>();

        TrackedScene(GameTestHelper h) {
            this.world = h.getLevel();
            for (int x = 1; x < 47; x++) {
                for (int z = 1; z < 47; z++) {
                    h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
                }
            }
            this.origin = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(24, 2, 24)));
        }

        HumNpc npc(String actor, String phase, double dx, double dz) {
            HumNpc entity = BioHum.NPCS.get(actor).get().create(world);
            entity.setNoAi(true);
            entity.moveTo(origin.x + dx, origin.y, origin.z + dz, 0f, 0f);
            if (phase != null && !phase.isEmpty()) entity.selectPhase(phase);
            world.addFreshEntity(entity);
            entities.add(entity);
            return entity;
        }

        Husk husk(double dx, double dz, float maxHp) {
            Husk mob = EntityType.HUSK.create(world);
            mob.setNoAi(true);
            mob.moveTo(origin.x + dx, origin.y, origin.z + dz, 0f, 0f);
            mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(maxHp);
            mob.setHealth(maxHp);
            world.addFreshEntity(mob);
            entities.add(mob);
            return mob;
        }

        <T extends Entity> T track(T entity) {
            entities.add(entity);
            return entity;
        }

        @Override
        public void close() {
            for (Entity e : entities) {
                if (e != null && !e.isRemoved()) e.discard();
            }
            entities.clear();
        }
    }

    @GameTest(template = TEMPLATE, batch = "hum01", timeoutTicks = 60)
    public static void hum_multidimensional_attributes_and_ability_power_attached(GameTestHelper h) {
        RosterBalance.setMode(RosterBalance.ScaleMode.STANDARD_A387);
        try (var scene = new TrackedScene(h)) {
            HumNpc uiharu = scene.npc("uiharu", "ot08_judgment", -6, 0);
            HumNpc mikoto = scene.npc("mikoto", "ot03", -4, 0);
            HumNpc touma = scene.npc("touma", "ot03", -2, 0);
            HumNpc kuroko = scene.npc("kuroko", "ot08", 0, 0);
            HumNpc kinuhata = scene.npc("kinuhata", "ot15_item", 2, 0);
            HumNpc kanzaki = scene.npc("kanzaki", "ot16", 4, 0);
            scene.npc("othinus", "nt09_magic_god", 6, 0);

            var abAttr = BuiltInRegistries.ATTRIBUTE
                    .getHolder(ResourceLocation.fromNamespaceAndPath("academy", "ability_power"))
                    .orElse(null);
            h.assertTrue(abAttr != null, "academy:ability_power attribute registered");

            var mikotoExpected = RosterBalance.resolve("mikoto", "ot03");
            h.assertTrue(Math.abs(mikoto.getMaxHealth() - mikotoExpected.maxHealth()) < 0.01f, "mikoto maxHealth");
            h.assertTrue(Math.abs(mikoto.maxShield() - mikotoExpected.maxShield()) < 0.01f, "mikoto maxShield");
            h.assertTrue(Math.abs(mikoto.getAttributeValue(Attributes.MOVEMENT_SPEED) - mikotoExpected.movementSpeed()) < 1e-4,
                    "mikoto movement speed");
            h.assertTrue(Math.abs(mikoto.getAttributeValue(abAttr) - mikotoExpected.basePower()) < 0.01,
                    "mikoto ability_power attached");

            h.assertTrue(kanzaki.getAttributeValue(Attributes.MOVEMENT_SPEED) > mikoto.getAttributeValue(Attributes.MOVEMENT_SPEED)
                            && kuroko.getAttributeValue(Attributes.MOVEMENT_SPEED) > uiharu.getAttributeValue(Attributes.MOVEMENT_SPEED),
                    "live speed differs by archetype");
            h.assertTrue(kinuhata.getAttributeValue(Attributes.ARMOR) > mikoto.getAttributeValue(Attributes.ARMOR)
                            && kanzaki.getAttributeValue(Attributes.ARMOR_TOUGHNESS) > touma.getAttributeValue(Attributes.ARMOR_TOUGHNESS),
                    "live armor/toughness differs by archetype");
            h.assertTrue(Math.abs(kanzaki.getAttributeValue(abAttr) - kanzaki.balanceStats().basePower()) < 0.01,
                    "kanzaki ability_power matches phase");
            h.succeed();
        }
    }

    @GameTest(template = TEMPLATE, batch = "hum02", timeoutTicks = 400)
    public static void hum_shield_regen_115t_delay_and_8s_break_lockout(GameTestHelper h) {
        RosterBalance.setMode(RosterBalance.ScaleMode.STANDARD_A387);
        var scene = new TrackedScene(h);
        try {
            HumNpc mikoto = scene.npc("mikoto", "ot03", 0, 0);
            Husk attacker = scene.husk(3, 0, 500f);
            float maxSh = mikoto.maxShield(); // 1300
            h.assertTrue(mikoto.hurt(scene.world.damageSources().mobAttack(attacker), 200f), "initial hit landed");
            h.assertTrue(Math.abs(mikoto.shield() - (maxSh - 200f)) < 0.01f, "shield deducted 1:1");

            h.runAfterDelay(80, () -> {
                if (Math.abs(mikoto.shield() - (maxSh - 200f)) > 0.01f) {
                    scene.close();
                    h.fail("shield regenerated early at 80t (< 115t): " + mikoto.shield());
                }
            });

            h.runAfterDelay(135, () -> {
                float afterRegen = mikoto.shield();
                if (!(afterRegen > maxSh - 200f)) {
                    scene.close();
                    h.fail("shield failed to regenerate by 135t (>= 115t): " + afterRegen);
                    return;
                }
                mikoto.invulnerableTime = 0;
                mikoto.hurt(scene.world.damageSources().mobAttack(attacker), afterRegen + 50f);
                if (mikoto.shield() != 0f
                        || mikoto.getPersistentData().getLong(HumNpc.NBT_SHIELD_BROKEN_UNTIL) <= scene.world.getGameTime()) {
                    scene.close();
                    h.fail("shield break did not trigger lockout");
                }
            });

            h.runAfterDelay(135 + 130, () -> {
                if (mikoto.shield() != 0f) {
                    scene.close();
                    h.fail("shield regenerated before 8s (160t) lockout expired: " + mikoto.shield());
                }
            });

            h.runAfterDelay(135 + 185, () -> {
                try {
                    h.assertTrue(mikoto.shield() > 0f, "shield should resume after 160t lockout window: " + mikoto.shield());
                    h.succeed();
                } finally {
                    scene.close();
                }
            });
        } catch (Throwable error) {
            scene.close();
            throw error;
        }
    }

    @GameTest(template = TEMPLATE, batch = "hum03", timeoutTicks = 60)
    public static void t3_accelerator_reflection_drains_shield_overloads_and_tier_gap_pierces(GameTestHelper h) {
        RosterBalance.setMode(RosterBalance.ScaleMode.STANDARD_A387);
        try (var scene = new TrackedScene(h)) {
            HumNpc accel = scene.npc("accelerator", "ot05_choker", 0, 0);
            HumNpc mikoto = scene.npc("mikoto", "ot03", 3, 0);
            HumNpc fiamma = scene.npc("fiamma", "ot22_holy_right", -3, 0);
            long now = scene.world.getGameTime();
            accel.guardUntil = now + 200L;

            float accelHpBefore = accel.getHealth();
            float accelShBefore = accel.shield();
            float mikotoShBefore = mikoto.shield();
            // Same-tier (T3) attack reflects, drains 25% of 400 (=100) from Accel shield, and hurts Mikoto.
            accel.hurt(scene.world.damageSources().mobAttack(mikoto), 400f);
            h.assertTrue(accel.getHealth() == accelHpBefore, "reflected hit did not hurt accelerator HP");
            h.assertTrue(Math.abs((accelShBefore - accel.shield()) - 100f) < 0.01f,
                    "reflection drained 100 shield: " + accel.shield());
            h.assertTrue(mikoto.shield() < mikotoShBefore, "mikoto received reflected damage");

            // Depleting Accel shield via reflection triggers 8s overload and drops guardUntil.
            accel.setShield(50f);
            accel.invulnerableTime = 0;
            accel.hurt(scene.world.damageSources().mobAttack(mikoto), 400f);
            h.assertTrue(accel.shield() == 0f && accel.guardUntil == 0L && !CombatSkills.reflects(accel),
                    "depleted reflection triggers overload lockout");
            accel.invulnerableTime = 0;
            accel.hurt(scene.world.damageSources().mobAttack(mikoto), 100f);
            h.assertTrue(accel.getHealth() < accelHpBefore, "overloaded accelerator takes direct HP damage");

            // Restore shield & guard; T5 (>= T3 + 2) pierces T3 reflection 1:1 without self-reflect.
            accel.getPersistentData().remove(HumNpc.NBT_SHIELD_BROKEN_UNTIL);
            float maxAccelSh = accel.maxShield();
            accel.setShield(maxAccelSh);
            accel.guardUntil = now + 200L;
            accel.invulnerableTime = 0;
            float fiammaShBefore = fiamma.shield();
            accel.hurt(scene.world.damageSources().mobAttack(fiamma), 500f);
            h.assertTrue(fiamma.shield() == fiammaShBefore, "T5 attacker took zero reflected damage from T3 accelerator");
            h.assertTrue(Math.abs((maxAccelSh - accel.shield()) - 500f) < 0.01f,
                    "T5 attack pierced directly 1:1: " + accel.shield());
            h.succeed();
        }
    }

    @GameTest(template = TEMPLATE, batch = "hum04", timeoutTicks = 60)
    public static void fiamma_holy_right_capped_and_alice_mirror_door_has_cooldown(GameTestHelper h) {
        RosterBalance.setMode(RosterBalance.ScaleMode.STANDARD_A387);
        try (var scene = new TrackedScene(h)) {
            HumNpc fiamma = scene.npc("fiamma", "ot22_holy_right", 0, 0);
            // Use T5 fading othinus (10k HP) rather than T7 (2.6e16f) so float precision cleanly observes capped ~1k damage.
            HumNpc target = scene.npc("othinus", "nt10_fading", 4, 0);
            Skills.Skill holyRight = Skills.get("holy_right");
            float targetTotalBefore = target.getHealth() + target.shield();
            float basePower = RosterBalance.skillPower(fiamma, holyRight);

            CombatSkills.finish(fiamma, holyRight, target, target.getBoundingBox().getCenter(), null);
            float targetLost = targetTotalBefore - (target.getHealth() + target.shield());
            h.assertTrue(targetLost > 0f && targetLost <= basePower * 2.55f,
                    "holyRight damage must be capped <= 2.5x skillPower (" + basePower + "), lost=" + targetLost);
            h.assertTrue(target.getDeltaMovement().length() < 4.5,
                    "holyRight knockback must be capped: " + target.getDeltaMovement().length());

            HumNpc alice = scene.npc("alice", "gt05_anotherbible", -4, 4);
            Husk shooter = scene.husk(-4, 10, 500f);
            Arrow arrow1 = new Arrow(scene.world, shooter, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW), null);
            arrow1.setPos(alice.position().add(0, 1, 2));
            scene.world.addFreshEntity(arrow1);
            scene.track(arrow1);

            float aliceShBefore = alice.shield();
            boolean firstHurted = alice.hurt(scene.world.damageSources().arrow(arrow1, shooter), 200f);
            h.assertTrue(!firstHurted && alice.shield() == aliceShBefore, "alice mirror door blocked first arrow");
            long cd = alice.getPersistentData().getLong("BioHumSpectacleDefReadyAt");
            h.assertTrue(cd >= scene.world.getGameTime() + 18L, "mirror door armed 20t cooldown");

            Arrow arrow2 = new Arrow(scene.world, shooter, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW), null);
            arrow2.setPos(alice.position().add(0, 1, 2));
            scene.world.addFreshEntity(arrow2);
            scene.track(arrow2);
            alice.invulnerableTime = 0;
            alice.hurt(scene.world.damageSources().arrow(arrow2, shooter), 200f);
            h.assertTrue(Math.abs((aliceShBefore - alice.shield()) - 200f) < 0.01f,
                    "second arrow within 20t cooldown penetrates to alice shield: " + alice.shield());
            h.succeed();
        }
    }

    @GameTest(template = TEMPLATE, batch = "hum05", timeoutTicks = 90)
    public static void summons_and_toy_charge_scale_with_caster_tier(GameTestHelper h) {
        RosterBalance.setMode(RosterBalance.ScaleMode.STANDARD_A387);
        var scene = new TrackedScene(h);
        try {
            HumNpc stiyl = scene.npc("stiyl", "ot07", -4, 0);
            RuneAnchor anchor = scene.track(BioHum.RUNE.get().create(scene.world));
            anchor.bind(stiyl, "rune_summon");
            h.assertTrue(anchor.getMaxHealth() >= 50f && anchor.getMaxHealth() <= 240f,
                    "rune anchor scales with T3 stiyl: " + anchor.getMaxHealth());

            FlameFamiliar familiar = scene.track(BioHum.FLAME.get().create(scene.world));
            familiar.scaleToCreator(stiyl);
            double expectedAtk = Math.max(10.0, stiyl.balanceStats().basePower() * 0.42);
            double expectedHp = Math.max(40.0, stiyl.getMaxHealth() * 0.25);
            h.assertTrue(Math.abs(familiar.getMaxHealth() - expectedHp) < 0.5
                            && Math.abs(familiar.getAttributeValue(Attributes.ATTACK_DAMAGE) - expectedAtk) < 0.5,
                    "flame familiar scales with T3 stiyl: hp=" + familiar.getMaxHealth()
                            + " atk=" + familiar.getAttributeValue(Attributes.ATTACK_DAMAGE));

            HumNpc mikoto = scene.npc("mikoto", "ot03", 0, 0);
            Construct construct = scene.track(BioHum.CONSTRUCT.get().create(scene.world));
            scene.world.addFreshEntity(construct);
            construct.arm(mikoto, "iron_sand_colossus", scene.origin.add(2, 0, 0), 100f, 120);
            double expectedConstructHp = Math.max(56.0, mikoto.getMaxHealth() * 0.28);
            h.assertTrue(Math.abs(construct.getMaxHealth() - expectedConstructHp) < 0.5
                            && construct.getArmorValue() >= 6,
                    "construct scales with T3 mikoto: hp=" + construct.getMaxHealth());

            HumNpc frenda = scene.npc("frenda", "ot15_item", 6, 0);
            Husk dummy = scene.husk(6, 4, 500f);
            ToyCharge toy = scene.track(BioHum.TOY_CHARGE.get().create(scene.world));
            toy.arm(frenda, dummy.position(), Skills.get("toy_charge"), null);
            scene.world.addFreshEntity(toy);

            // toy_charge duration is 32t; wait 42t for guaranteed detonation
            h.runAfterDelay(42, () -> {
                try {
                    float lost = 500f - dummy.getHealth();
                    h.assertTrue(lost > 25f, "scaled T2 frenda toy_charge must deal > 25 dmg (got " + lost + ")");
                    h.succeed();
                } finally {
                    scene.close();
                }
            });
        } catch (Throwable error) {
            scene.close();
            throw error;
        }
    }

    @GameTest(template = TEMPLATE, batch = "hum06", timeoutTicks = 120)
    public static void world_presence_t7_laws_and_automatic_cleanup(GameTestHelper h) {
        RosterBalance.setMode(RosterBalance.ScaleMode.STANDARD_A387);
        PresentationConfig.setWorldPresenceModeOverride(PresentationConfig.WorldPresenceMode.FULL);
        var scene = new TrackedScene(h);
        try {
            HumNpc priest = scene.npc("high_priest", "nt13_magic_god", -6, 0);
            HumNpc nephthys = scene.npc("nephthys", "nt13_magic_god", 6, 0);
            HumNpc niang = scene.npc("niang_niang", "nt13_magic_god", 0, -6);
            HumNpc crc = scene.npc("crc", "gt09_rosenkreutz", 0, 6);
            HumNpc mikoto = scene.npc("mikoto", "ot03", 0, 0);

            WorldPresenceManager.forceRefresh(scene.world);
            var entries = WorldPresenceManager.activeEntries(scene.world);
            h.assertTrue(entries.size() >= 4, "expected at least 4 high-tier presence entries, got " + entries.size());
            h.assertTrue(WorldPresenceManager.isSpawnSuppressed(scene.world, scene.origin),
                    "T6/T7 world presence must suppress natural hostile spawns");
            float windupMult = WorldPresenceManager.windupMultiplier(scene.world, mikoto);
            h.assertTrue(windupMult > 1.10f, "Niang-Niang presence must increase non-ally windup: " + windupMult);

            Husk flyingHusk = scene.husk(-6, 3, 200f);
            flyingHusk.setPos(priest.getX(), priest.getY() + 10.0, priest.getZ() + 3.0);
            flyingHusk.setDeltaMovement(0.0, 0.0, 0.0);

            Husk undeadHusk = scene.husk(6, 3, 200f);

            Arrow crcArrow = new Arrow(scene.world, mikoto,
                    new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW), null);
            crcArrow.setPos(crc.getX() + 4.0, crc.getY() + 2.5, crc.getZ());
            crcArrow.setDeltaMovement(1.6, 0.0, 0.0);
            scene.world.addFreshEntity(crcArrow);
            scene.track(crcArrow);

            h.runAfterDelay(8, () -> {
                try {
                    h.assertTrue(flyingHusk.getDeltaMovement().y < -0.20,
                            "High Priest strong gravity must pull airborne foe down, vy=" + flyingHusk.getDeltaMovement().y);
                    h.assertTrue(undeadHusk.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN),
                            "Nephthys Styx presence must freeze/slow nearby undead");
                    double arrowSpeed = crcArrow.getDeltaMovement().length();
                    h.assertTrue(arrowSpeed < 1.15,
                            "CRC seven-halo presence must decelerate non-conceptual projectiles, spd=" + arrowSpeed);

                    priest.discard();
                    nephthys.discard();
                    niang.discard();
                    crc.discard();
                    mikoto.discard();
                    WorldPresenceManager.forceRefresh(scene.world);
                    h.assertTrue(WorldPresenceManager.activeEntries(scene.world).isEmpty(),
                            "WorldPresence entries must clear cleanly after high-tier NPC removal");
                    h.assertTrue(!WorldPresenceManager.isSpawnSuppressed(scene.world, scene.origin),
                            "spawn suppression must cease cleanly after removal");
                    h.succeed();
                } finally {
                    PresentationConfig.setWorldPresenceModeOverride(null);
                    scene.close();
                }
            });
        } catch (Throwable error) {
            PresentationConfig.setWorldPresenceModeOverride(null);
            scene.close();
            throw error;
        }
    }

    @GameTest(template = TEMPLATE, batch = "hum07", timeoutTicks = 100)
    public static void world_presence_phase_clash_and_config_modes(GameTestHelper h) {
        RosterBalance.setMode(RosterBalance.ScaleMode.STANDARD_A387);
        PresentationConfig.setWorldPresenceModeOverride(PresentationConfig.WorldPresenceMode.FULL);
        try (var scene = new TrackedScene(h)) {
            HumNpc othinus = scene.npc("othinus", "nt09_magic_god", -18, 0);
            HumNpc priest = scene.npc("high_priest", "nt13_magic_god", 18, 0);
            HumNpc niang = scene.npc("niang_niang", "nt13_magic_god", 0, 12);
            HumNpc mikoto = scene.npc("mikoto", "ot03", 0, 0);

            WorldPresenceManager.forceRefresh(scene.world);
            h.assertTrue(!WorldPresenceManager.activeClashes(scene.world).isEmpty(),
                    "Hostile T7/T6 entities within 128m must register a Phase Clash pair");
            h.assertTrue(othinus.isAlive() && priest.isAlive() && niang.isAlive(), "actors alive");

            PresentationConfig.setWorldPresenceModeOverride(PresentationConfig.WorldPresenceMode.VISUAL_ONLY);
            WorldPresenceManager.forceRefresh(scene.world);
            h.assertTrue(!WorldPresenceManager.activeEntries(scene.world).isEmpty(),
                    "VISUAL_ONLY must still track visual presence entries");
            h.assertTrue(Math.abs(WorldPresenceManager.windupMultiplier(scene.world, mikoto) - 1.0f) < 1e-4f,
                    "VISUAL_ONLY must disable gameplay windup slowdown");
            h.assertTrue(!WorldPresenceManager.isSpawnSuppressed(scene.world, scene.origin),
                    "VISUAL_ONLY must disable spawn suppression");

            PresentationConfig.setWorldPresenceModeOverride(PresentationConfig.WorldPresenceMode.OFF);
            WorldPresenceManager.forceRefresh(scene.world);
            h.assertTrue(WorldPresenceManager.activeEntries(scene.world).isEmpty(),
                    "OFF mode must clear active presence entries");
            h.assertTrue(WorldPresenceManager.activeClashes(scene.world).isEmpty(),
                    "OFF mode must clear active phase clashes");
            h.succeed();
        } finally {
            PresentationConfig.setWorldPresenceModeOverride(null);
        }
    }

    @GameTest(template = TEMPLATE, batch = "hum08", timeoutTicks = 60)
    public static void domain_core_relay_dedup_and_break_stagger(GameTestHelper h) {
        RosterBalance.setMode(RosterBalance.ScaleMode.STANDARD_A387);
        var scene = new TrackedScene(h);
        UUID domainId = UUID.randomUUID();
        try {
            HumNpc caster = scene.npc("mikoto", "ot03", 0, 0);
            caster.setShield(0f);
            var attacker = FakePlayerFactory.get(scene.world, new GameProfile(UUID.randomUUID(), "CoreAttacker"));
            attacker.moveTo(scene.origin.x + 3, scene.origin.y, scene.origin.z, 0f, 0f);
            Vec3 corePos = scene.origin.add(4, 0, 0);
            var spec = new CombatDomainContext.CoreSpec(
                    CombatDomainContext.ROLE_RESONANCE_CORE, "测试共鸣核",
                    corePos, 1.6f, 2.5f, 20f, Blocks.AMETHYST_BLOCK.defaultBlockState(), 0xCC66FF);
            var ctx = CombatDomainContext.registerDomain(
                    scene.world, domainId, caster.getUUID(), CombatDomainContext.KIND_GENERIC, "测试领域",
                    scene.origin, scene.origin, scene.origin.add(0, 2, 0),
                    14, BossEvent.BossBarColor.PINK, 0xCC66FF, List.of(spec), 0L, null);

            h.assertTrue(ctx.liveCoreCount() == 1, "expected 1 live core");
            UUID coreEntityId = ctx.coreEntityIds().getFirst();
            Entity coreEnt = scene.world.getEntity(coreEntityId);
            h.assertTrue(coreEnt != null && CombatDomainContext.isCoreEntity(coreEnt), "core entity spawned and tagged");

            float hpBefore = caster.getHealth();
            coreEnt.hurt(scene.world.damageSources().playerAttack(attacker), 8f);
            float afterFirst = caster.getHealth();
            float lostFirst = hpBefore - afterFirst;
            h.assertTrue(lostFirst > 0.1f && lostFirst <= 8f * CombatDomainContext.CORE_DAMAGE_RELAY_RATIO + 0.05f,
                    "first hit must relay ~70% damage to caster, lost=" + lostFirst);

            // Second immediate hit within 8-tick relay cooldown from same attacker must be deduplicated
            coreEnt.hurt(scene.world.damageSources().playerAttack(attacker), 8f);
            float afterSecond = caster.getHealth();
            h.assertTrue(Math.abs(afterSecond - afterFirst) < 0.001f,
                    "second hit within 8t must not double-dip caster HP: before=" + afterFirst + " after=" + afterSecond);

            // Final hit breaks the core and triggers 80t vulnerable stagger (+25%)
            coreEnt.hurt(scene.world.damageSources().playerAttack(attacker), 10f);
            h.assertTrue(CombatDomainContext.isVulnerable(caster), "breaking core must trigger vulnerable stagger");
            h.assertTrue(Math.abs(CombatDomainContext.vulnerableDamageMultiplier(caster) - 1.25f) < 1e-4f,
                    "vulnerable damage multiplier must be 1.25f");
            h.assertTrue(scene.world.getEntity(coreEntityId) == null || scene.world.getEntity(coreEntityId).isRemoved(),
                    "broken core entity must be discarded");
            h.succeed();
        } finally {
            CombatDomainContext.onDomainEnding(scene.world, domainId);
            scene.close();
        }
    }

    @GameTest(template = TEMPLATE, batch = "hum09", timeoutTicks = 40)
    public static void domain_los_ignores_low_slab(GameTestHelper h) {
        try (var scene = new TrackedScene(h)) {
            BlockPos slabRel = new BlockPos(24, 2, 24);
            h.setBlock(slabRel, Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
            Vec3 from = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(22, 2, 24))).add(0, 0.35, 0);
            Vec3 to = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(26, 2, 24))).add(0, 0.35, 0);
            h.assertTrue(CloseCombat.terrainSurface(scene.world, from, to).block() == null,
                    "bottom slab (< 0.6 blocks) must not block CloseCombat.terrainSurface LOS");

            h.setBlock(slabRel, Blocks.STONE.defaultBlockState());
            h.assertTrue(CloseCombat.terrainSurface(scene.world, from, to).block() != null,
                    "full stone block must block CloseCombat.terrainSurface LOS");
            h.succeed();
        }
    }

    @GameTest(template = TEMPLATE, batch = "hum10", timeoutTicks = 40)
    public static void aleister_walkby_stays_peaceful(GameTestHelper h) {
        try (var scene = new TrackedScene(h)) {
            HumNpc aleister = scene.npc("aleister", HumNpc.SUSPENDED_PHASE, 0, 0);
            var passerby = FakePlayerFactory.get(scene.world, new GameProfile(UUID.randomUUID(), "PeacefulWalker"));
            passerby.moveTo(scene.origin.x + 8, scene.origin.y, scene.origin.z, 0f, 0f);

            h.assertTrue(aleister.getTarget() == null && aleister.lastHurtGameTime == 0L,
                    "aleister starts out of combat");
            WindowlessBuilding.tickAcademyChamber(new LevelTickEvent.Post(() -> true, scene.world));
            h.assertTrue(CombatDomainContext.activeContext(aleister) == null,
                    "peaceful walk-by must not spawn an active aleister_windowless boss context");
            h.succeed();
        }
    }

    @GameTest(template = TEMPLATE, batch = "hum11", timeoutTicks = 60)
    public static void attack_token_cap_and_release(GameTestHelper h) {
        RosterBalance.setMode(RosterBalance.ScaleMode.STANDARD_A387);
        try (var scene = new TrackedScene(h)) {
            var target = FakePlayerFactory.get(scene.world, new GameProfile(UUID.randomUUID(), "TokenTarget"));
            target.moveTo(scene.origin.x, scene.origin.y, scene.origin.z, 0f, 0f);
            HumNpc a = scene.npc("mikoto", "ot03", 10, 0);
            HumNpc b = scene.npc("kuroko", "ot08", -10, 0);
            HumNpc c = scene.npc("misaka_10032", "ot03", 0, 10);
            long now = scene.world.getGameTime();
            try {
                CombatTactics.choose(a, target);
                CombatTactics.choose(b, target);
                CombatTactics.choose(c, target);
                int held = (CombatTactics.hasActiveAttackToken(a, target, now) ? 1 : 0)
                        + (CombatTactics.hasActiveAttackToken(b, target, now) ? 1 : 0)
                        + (CombatTactics.hasActiveAttackToken(c, target, now) ? 1 : 0);
                h.assertTrue(held <= 2, "at most 2 concurrent attackers may hold tokens against one player, got " + held);
                if (held == 2) {
                    HumNpc holder = CombatTactics.hasActiveAttackToken(a, target, now) ? a : b;
                    CombatTactics.releaseAttackToken(holder);
                    h.assertTrue(!CombatTactics.hasActiveAttackToken(holder, target, now),
                            "releaseAttackToken must release the attacker's token cleanly");
                }
                h.succeed();
            } finally {
                CombatTactics.releaseAttackToken(a);
                CombatTactics.releaseAttackToken(b);
                CombatTactics.releaseAttackToken(c);
            }
        }
    }

    @GameTest(template = TEMPLATE, batch = "hum12", timeoutTicks = 90)
    public static void poise_idle_regen_after_40t(GameTestHelper h) {
        RosterBalance.setMode(RosterBalance.ScaleMode.STANDARD_A387);
        var scene = new TrackedScene(h);
        try {
            HumNpc mikoto = scene.npc("mikoto", "ot03", 0, 0);
            mikoto.setShield(0f);
            Husk attacker = scene.husk(3, 0, 500f);
            float maxPoise = mikoto.maxPoise();
            mikoto.hurt(scene.world.damageSources().mobAttack(attacker), 12f);
            float afterFirst = mikoto.poise;
            h.assertTrue(afterFirst < maxPoise && afterFirst > 0f,
                    "initial light hit should reduce poise without full break: poise=" + afterFirst + "/" + maxPoise);

            h.runAfterDelay(45, () -> {
                try {
                    // Simulate interceptIncoming overwriting lastHurtGameTime on the hit tick (old bug!)
                    mikoto.lastHurtGameTime = scene.world.getGameTime();
                    mikoto.invulnerableTime = 0;
                    mikoto.hurt(scene.world.damageSources().mobAttack(attacker), 10f);
                    float afterSecond = mikoto.poise;
                    h.assertTrue(afterSecond > afterFirst,
                            "poise must regenerate after >= 40 idle ticks via lastPoiseHitTime: first=" + afterFirst + " second=" + afterSecond);
                    h.succeed();
                } finally {
                    scene.close();
                }
            });
        } catch (Throwable error) {
            scene.close();
            throw error;
        }
    }

    @GameTest(template = TEMPLATE, batch = "hum13", timeoutTicks = 60)
    public static void domain_core_ignores_monsters_lightning_and_interact(GameTestHelper h) {
        RosterBalance.setMode(RosterBalance.ScaleMode.STANDARD_A387);
        var scene = new TrackedScene(h);
        UUID domainId = UUID.randomUUID();
        try {
            HumNpc caster = scene.npc("mikoto", "ot03", 0, 0);
            caster.setShield(0f);
            Husk monster = scene.husk(3, 0, 500f);
            var player = FakePlayerFactory.get(scene.world, new GameProfile(UUID.randomUUID(), "CoreFilterPlayer"));
            player.moveTo(scene.origin.x + 3, scene.origin.y, scene.origin.z, 0f, 0f);
            Vec3 corePos = scene.origin.add(4, 0, 0);
            var spec = new CombatDomainContext.CoreSpec(
                    CombatDomainContext.ROLE_RESONANCE_CORE, "防误触共鸣核",
                    corePos, 1.6f, 2.5f, 20f, Blocks.AMETHYST_BLOCK.defaultBlockState(), 0xCC66FF);
            var ctx = CombatDomainContext.registerDomain(
                    scene.world, domainId, caster.getUUID(), CombatDomainContext.KIND_GENERIC, "防误触领域",
                    scene.origin, scene.origin, scene.origin.add(0, 2, 0),
                    14, BossEvent.BossBarColor.PINK, 0xCC66FF, List.of(spec), 0L, null);

            UUID coreEntityId = ctx.coreEntityIds().getFirst();
            Entity coreEnt = scene.world.getEntity(coreEntityId);
            h.assertTrue(coreEnt != null && CombatDomainContext.isCoreEntity(coreEnt), "core entity exists");
            float hpBefore = caster.getHealth();

            // 1. Vanilla hostile mob attack must NOT relay or damage the core
            coreEnt.hurt(scene.world.damageSources().mobAttack(monster), 10f);
            h.assertTrue(Math.abs(caster.getHealth() - hpBefore) < 0.001f, "monster must not relay damage to caster");
            h.assertTrue(Math.abs(ctx.cores().getFirst().health() - 20f) < 0.001f, "monster must not reduce core HP");

            // 2. Attacker-less lightning (e.g. EMP_DISRUPTION) must NOT relay or damage the core
            coreEnt.hurt(scene.world.damageSources().lightningBolt(), 5f);
            h.assertTrue(Math.abs(caster.getHealth() - hpBefore) < 0.001f, "attacker-less lightning must not relay damage");
            h.assertTrue(Math.abs(ctx.cores().getFirst().health() - 20f) < 0.001f, "attacker-less lightning must not reduce core HP");

            // 3. Player right-click with iron ingot / amethyst shard must be canceled by EntityInteract guard
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_INGOT));
            var interactIron = new PlayerInteractEvent.EntityInteract(player, InteractionHand.MAIN_HAND, coreEnt);
            NeoForge.EVENT_BUS.post(interactIron);
            h.assertTrue(interactIron.isCanceled(), "iron ingot right-click on core must be canceled");

            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.AMETHYST_SHARD));
            var interactShard = new PlayerInteractEvent.EntityInteract(player, InteractionHand.MAIN_HAND, coreEnt);
            NeoForge.EVENT_BUS.post(interactShard);
            h.assertTrue(interactShard.isCanceled(), "amethyst shard right-click on core must be canceled");

            // 4. Legitimate player attack MUST still relay ~70% damage and reduce core HP
            coreEnt.hurt(scene.world.damageSources().playerAttack(player), 8f);
            float lost = hpBefore - caster.getHealth();
            h.assertTrue(lost > 0.1f && lost <= 8f * CombatDomainContext.CORE_DAMAGE_RELAY_RATIO + 0.05f,
                    "player attack must relay ~70% damage, lost=" + lost);
            h.assertTrue(Math.abs(ctx.cores().getFirst().health() - 12f) < 0.001f,
                    "player attack must reduce core HP to 12, got=" + ctx.cores().getFirst().health());
            h.succeed();
        } finally {
            CombatDomainContext.onDomainEnding(scene.world, domainId);
            scene.close();
        }
    }
}
