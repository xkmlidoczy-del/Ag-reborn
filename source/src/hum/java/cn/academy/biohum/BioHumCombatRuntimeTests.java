package cn.academy.biohum;

import java.util.ArrayList;
import java.util.List;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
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
            float mikotoShBefore = mikoto.shield();
            // Same-tier (T3) attack reflects, drains 25% of 400 (=100) from Accel shield, and hurts Mikoto.
            accel.hurt(scene.world.damageSources().mobAttack(mikoto), 400f);
            h.assertTrue(accel.getHealth() == accelHpBefore, "reflected hit did not hurt accelerator HP");
            h.assertTrue(Math.abs(accel.shield() - 1450f) < 0.01f, "reflection drained 100 shield: " + accel.shield());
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
            accel.setShield(1550f);
            accel.guardUntil = now + 200L;
            accel.invulnerableTime = 0;
            float fiammaShBefore = fiamma.shield();
            accel.hurt(scene.world.damageSources().mobAttack(fiamma), 500f);
            h.assertTrue(fiamma.shield() == fiammaShBefore, "T5 attacker took zero reflected damage from T3 accelerator");
            h.assertTrue(Math.abs(accel.shield() - 1050f) < 0.01f, "T5 attack pierced directly 1:1: " + accel.shield());
            h.succeed();
        }
    }

    @GameTest(template = TEMPLATE, batch = "hum04", timeoutTicks = 60)
    public static void fiamma_holy_right_capped_and_alice_mirror_door_has_cooldown(GameTestHelper h) {
        RosterBalance.setMode(RosterBalance.ScaleMode.STANDARD_A387);
        try (var scene = new TrackedScene(h)) {
            HumNpc fiamma = scene.npc("fiamma", "ot22_holy_right", 0, 0);
            HumNpc othinus = scene.npc("othinus", "nt09_magic_god", 4, 0);
            Skills.Skill holyRight = Skills.get("holy_right");
            float othinusTotalBefore = othinus.getHealth() + othinus.shield();
            float basePower = RosterBalance.skillPower(fiamma, holyRight);

            CombatSkills.finish(fiamma, holyRight, othinus, othinus.getBoundingBox().getCenter(), null);
            float othinusLost = othinusTotalBefore - (othinus.getHealth() + othinus.shield());
            h.assertTrue(othinusLost > 0f && othinusLost <= basePower * 2.55f,
                    "holyRight damage must be capped <= 2.5x skillPower (" + basePower + "), lost=" + othinusLost);
            h.assertTrue(othinus.getDeltaMovement().length() < 4.5,
                    "holyRight knockback must be capped: " + othinus.getDeltaMovement().length());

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
            h.assertTrue(familiar.getMaxHealth() >= 600f && familiar.getAttributeValue(Attributes.ATTACK_DAMAGE) >= 80.0,
                    "flame familiar scales with T3 stiyl");

            HumNpc mikoto = scene.npc("mikoto", "ot03", 0, 0);
            Construct construct = scene.track(BioHum.CONSTRUCT.get().create(scene.world));
            scene.world.addFreshEntity(construct);
            construct.arm(mikoto, "iron_sand_colossus", scene.origin.add(2, 0, 0), 100f, 120);
            h.assertTrue(construct.getMaxHealth() >= 650f && construct.getArmorValue() >= 6,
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
}
