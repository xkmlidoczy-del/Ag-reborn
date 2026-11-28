package cn.academy.biohum;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * Server-authoritative state machine for P4 interactive T5/T4 high-tier phenomena:
 * - Nephthys ("nephthys_tears"): 3 multi-elevation reverse-flow water tributaries toward beneficiary;
 *   hostiles/projectiles crossing a stream sever that tributary (reducing final heal/shield restore).
 * - Niang-Niang ("niang_treasures"): 3 spatial Daoist treasures (front Jade Shield intercepting projectiles,
 *   ground Dragon-Binding Rope immobilizing enemy, high Whip/Fan breaking spell nodes & interrupting casts),
 *   each with independent hit-flash feedback.
 * - CRC ("crc_tomb"): 7 concentric planetary walls ("Seven-Walled Tomb") shattering sequentially in hit order (7->1).
 * - Coronzon ("coronzon_ritual"): 3-4 real destructible RuneAnchor ritual nodes linked to overhead Qliphoth tree;
 *   destroying a node disables its ritual branch & lightning sector.
 * - Alice ("alice_doors"): Two connected spatial Wonderland doors (Door A <-> Door B) actually teleporting
 *   entities/projectiles and rerouting allied AI navigation.
 * - Aiwass ("aiwass_refract"): Platinum refraction zone suppressing vector reflection and emitting visible
 *   reflection-snap break cues at exact failure coordinates.
 */
public final class ApexArtsManager {
    public static final String KIND_NEPHTHYS = "nephthys_tears";
    public static final String KIND_NIANG = "niang_treasures";
    public static final String KIND_CRC_TOMB = "crc_tomb";
    public static final String KIND_CORONZON = "coronzon_ritual";
    public static final String KIND_ALICE_DOORS = "alice_doors";
    public static final String KIND_AIWASS = "aiwass_refract";

    public static final class Phenomenon {
        public final UUID id;
        public final String kind;
        public final UUID caster;
        public final UUID subject;
        public Vec3 primary;
        public Vec3 secondary;
        public final float radius;
        public final long started;
        public final int duration;
        public int stateMask;
        public int auxData;
        public final List<UUID> anchors = new ArrayList<>();
        public boolean dirty = true;

        Phenomenon(UUID id, String kind, UUID caster, UUID subject, Vec3 primary, Vec3 secondary,
                   float radius, long started, int duration, int stateMask, int auxData) {
            this.id = id;
            this.kind = kind;
            this.caster = caster;
            this.subject = subject;
            this.primary = primary;
            this.secondary = secondary;
            this.radius = radius;
            this.started = started;
            this.duration = duration;
            this.stateMask = stateMask;
            this.auxData = auxData;
        }

        Payloads.ApexState toPayload() {
            return new Payloads.ApexState(id, kind, caster, subject, primary, secondary,
                    radius, started, duration, stateMask, auxData);
        }
    }

    private static final Map<ServerLevel, Map<UUID, Phenomenon>> BY_LEVEL = new HashMap<>();
    private static final Map<UUID, Long> DOOR_COOLDOWN = new HashMap<>();

    private static Map<UUID, Phenomenon> map(ServerLevel level) {
        return BY_LEVEL.computeIfAbsent(level, k -> new LinkedHashMap<>());
    }

    public static int activeCount(ServerLevel level) {
        return map(level).size();
    }

    /** Computes the start point of Nephthys's i-th tributary (0: low street, 1: mid curb/wall, 2: high facade ledge). */
    public static Vec3 nephthysTributaryStart(Vec3 targetPos, float baseYawDeg, int index) {
        double angle = Math.toRadians(baseYawDeg) + index * (2.0 * Math.PI / 3.0) + 0.42;
        double dist = switch (index) {
            case 0 -> 15.5;
            case 1 -> 18.0;
            default -> 20.5;
        };
        double heightOffset = switch (index) {
            case 0 -> 0.12;  // street gutter reverse stream
            case 1 -> 2.35;  // mid-wall / streetlamp reverse stream
            default -> 5.40; // upper building facade reverse stream
        };
        return targetPos.add(Math.cos(angle) * dist, heightOffset, Math.sin(angle) * dist);
    }

    public static void startNephthysTears(ServerLevel level, HumNpc caster, LivingEntity beneficiary) {
        var active = map(level);
        active.values().removeIf(p -> p.caster.equals(caster.getUUID()) && p.kind.equals(KIND_NEPHTHYS));
        UUID id = UUID.randomUUID();
        // stateMask bits 0..2 = intact tributaries (0b111 = all 3 intact); auxData = baseYawDeg
        int yawDeg = Math.round(caster.castYaw());
        var phen = new Phenomenon(id, KIND_NEPHTHYS, caster.getUUID(), beneficiary.getUUID(),
                caster.rightHand(), beneficiary.position(), 22.0f, level.getGameTime(), 56, 0b111, yawDeg);
        active.put(id, phen);
        Payloads.broadcastApex(level, phen.toPayload());
    }

    public static void startNiangTreasures(ServerLevel level, HumNpc caster, LivingEntity enemy) {
        var active = map(level);
        active.values().removeIf(p -> p.caster.equals(caster.getUUID()) && p.kind.equals(KIND_NIANG));
        UUID id = UUID.randomUUID();
        Vec3 targetPos = enemy != null ? enemy.position() : caster.position().add(caster.getLookAngle().scale(12.0));
        // stateMask bits 0..2 = active treasures (0: Jade Shield, 1: Binding Rope, 2: God-Striking Whip/Fan)
        // auxData bits = hit-flash timers per treasure
        var phen = new Phenomenon(id, KIND_NIANG, caster.getUUID(), enemy == null ? null : enemy.getUUID(),
                caster.position(), targetPos, 26.0f, level.getGameTime(), 130, 0b111, 0);
        active.put(id, phen);
        Payloads.broadcastApex(level, phen.toPayload());
    }

    public static void startCrcSevenWalls(ServerLevel level, HumNpc caster) {
        var active = map(level);
        active.values().removeIf(p -> p.caster.equals(caster.getUUID()) && p.kind.equals(KIND_CRC_TOMB));
        UUID id = UUID.randomUUID();
        // 7 concentric planetary walls: stateMask = 0b1111111 (127)
        var phen = new Phenomenon(id, KIND_CRC_TOMB, caster.getUUID(), caster.getUUID(),
                caster.position(), caster.position(), 6.5f, level.getGameTime(), 320, 0b1111111, 0);
        active.put(id, phen);
        Payloads.broadcastApex(level, phen.toPayload());
    }

    /** Intercepts incoming damage on CRC by breaking the outermost remaining planetary shell in order (bit 6 down to 0). */
    public static boolean absorbWithCrcWall(ServerLevel level, HumNpc crc, Entity attacker, float incomingDamage) {
        if (incomingDamage <= 0f) return false;
        for (var p : map(level).values()) {
            if (p.kind.equals(KIND_CRC_TOMB) && p.caster.equals(crc.getUUID()) && p.stateMask != 0) {
                int highestBit = 31 - Integer.numberOfLeadingZeros(p.stateMask);
                p.stateMask &= ~(1 << highestBit);
                p.auxData = highestBit + 1; // index of just-shattered wall for visual burst
                p.dirty = true;
                Payloads.broadcastApex(level, p.toPayload());
                Vec3 at = crc.getBoundingBox().getCenter();
                Payloads.cue(crc, "seven_walled_tomb", Payloads.Cue.PARRY, at, at, 1.4f + highestBit * 0.25f);
                if (attacker instanceof LivingEntity foe && crc.validTarget(foe) && foe.distanceTo(crc) <= 28.0) {
                    foe.hurt(crc.damageSources().indirectMagic(crc, crc), RosterBalance.skillPower(crc, 14.0));
                }
                return true;
            }
        }
        return false;
    }

    public static void startCoronzonRitual(ServerLevel level, HumNpc caster, Vec3 center) {
        var active = map(level);
        active.values().removeIf(p -> p.caster.equals(caster.getUUID()) && p.kind.equals(KIND_CORONZON));
        UUID id = UUID.randomUUID();
        var phen = new Phenomenon(id, KIND_CORONZON, caster.getUUID(), null,
                caster.position(), center, 28.0f, level.getGameTime(), 240, 0b1111, 0);
        // Spawn 4 real destructible RuneAnchor ritual nodes around the street
        double nodeHp = Math.max(40.0, caster.getMaxHealth() * 0.015);
        for (int i = 0; i < 4; i++) {
            double ang = i * (Math.PI * 0.5) + 0.38;
            Vec3 candidate = CombatSkills.ground(level, center.add(Math.cos(ang) * 11.5, 0, Math.sin(ang) * 11.5));
            var node = BioHum.RUNE.get().create(level);
            if (node != null && WorldEffects.inWorld(level, BlockPos.containing(candidate))) {
                node.creator = caster.getUUID();
                node.expires = level.getGameTime() + 240;
                node.setPos(candidate);
                var hpAttr = node.getAttribute(Attributes.MAX_HEALTH);
                if (hpAttr != null) hpAttr.setBaseValue(nodeHp);
                node.setHealth((float) nodeHp);
                node.addTag("acabiohum.coronzon_node_" + i);
                if (level.addFreshEntity(node)) {
                    phen.anchors.add(node.getUUID());
                } else {
                    phen.anchors.add(UUID.randomUUID());
                }
            } else {
                phen.anchors.add(UUID.randomUUID());
            }
        }
        active.put(id, phen);
        Payloads.broadcastApex(level, phen.toPayload());
    }

    public static void startAliceDoors(ServerLevel level, HumNpc caster, Vec3 doorA, Vec3 doorB) {
        var active = map(level);
        active.values().removeIf(p -> p.caster.equals(caster.getUUID()) && p.kind.equals(KIND_ALICE_DOORS));
        UUID id = UUID.randomUUID();
        Vec3 floorA = CombatSkills.ground(level, doorA);
        Vec3 floorB = CombatSkills.ground(level, doorB);
        var phen = new Phenomenon(id, KIND_ALICE_DOORS, caster.getUUID(), null,
                floorA, floorB, 2.2f, level.getGameTime(), 260, 0b11, 0);
        active.put(id, phen);
        Payloads.broadcastApex(level, phen.toPayload());
    }

    /** Returns Door A if an allied NPC can save >= 8 blocks of travel toward goal by stepping through Alice's Door A -> Door B. */
    public static Vec3 findAliceShortcut(ServerLevel level, HumNpc traveler, Vec3 goal) {
        double direct = traveler.position().distanceTo(goal);
        if (direct < 10.0) return null;
        for (var p : map(level).values()) {
            if (!p.kind.equals(KIND_ALICE_DOORS)) continue;
            if (level.getEntity(p.caster) instanceof HumNpc alice && !alice.ally(traveler) && alice != traveler) continue;
            double viaAB = traveler.position().distanceTo(p.primary) + p.secondary.distanceTo(goal);
            if (viaAB + 7.5 < direct && traveler.position().distanceTo(p.primary) > 1.8) return p.primary;
            double viaBA = traveler.position().distanceTo(p.secondary) + p.primary.distanceTo(goal);
            if (viaBA + 7.5 < direct && traveler.position().distanceTo(p.secondary) > 1.8) return p.secondary;
        }
        return null;
    }

    public static void startAiwassRefraction(ServerLevel level, HumNpc caster, double radius, int duration) {
        var active = map(level);
        active.values().removeIf(p -> p.caster.equals(caster.getUUID()) && p.kind.equals(KIND_AIWASS));
        UUID id = UUID.randomUUID();
        var phen = new Phenomenon(id, KIND_AIWASS, caster.getUUID(), null,
                caster.position(), caster.position(), (float) radius, level.getGameTime(), duration, 1, 0);
        active.put(id, phen);
        Payloads.broadcastApex(level, phen.toPayload());
    }

    public static boolean insideAiwassRefraction(ServerLevel level, Vec3 pos) {
        for (var p : map(level).values()) {
            if (p.kind.equals(KIND_AIWASS) && p.primary.distanceToSqr(pos) <= p.radius * p.radius) {
                return true;
            }
        }
        return false;
    }

    public static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var active = map(level);
        if (active.isEmpty()) return;
        long now = level.getGameTime();
        DOOR_COOLDOWN.values().removeIf(until -> until <= now);

        Iterator<Map.Entry<UUID, Phenomenon>> it = active.entrySet().iterator();
        while (it.hasNext()) {
            var phen = it.next().getValue();
            long age = now - phen.started;
            Entity rawCaster = level.getEntity(phen.caster);
            HumNpc caster = rawCaster instanceof HumNpc n && n.isAlive() ? n : null;

            if (age >= phen.duration || caster == null) {
                if (phen.kind.equals(KIND_NEPHTHYS) && caster != null && age >= phen.duration && phen.stateMask != 0) {
                    completeNephthysTears(level, caster, phen);
                }
                Payloads.broadcastApex(level, Payloads.ApexState.remove(phen.id, phen.caster));
                it.remove();
                continue;
            }

            switch (phen.kind) {
                case KIND_NEPHTHYS -> tickNephthys(level, caster, phen, age);
                case KIND_NIANG -> tickNiangTreasures(level, caster, phen, age);
                case KIND_CRC_TOMB -> {
                    if (phen.stateMask == 0) {
                        Payloads.broadcastApex(level, Payloads.ApexState.remove(phen.id, phen.caster));
                        it.remove();
                        continue;
                    }
                    if (phen.primary.distanceToSqr(caster.position()) > 0.04) {
                        phen.primary = caster.position();
                        phen.secondary = caster.position();
                        phen.dirty = true;
                    }
                }
                case KIND_CORONZON -> tickCoronzon(level, caster, phen, age);
                case KIND_ALICE_DOORS -> tickAliceDoors(level, caster, phen, now);
                case KIND_AIWASS -> {
                    if (phen.primary.distanceToSqr(caster.position()) > 0.09) {
                        phen.primary = caster.position();
                        phen.dirty = true;
                    }
                }
            }

            if (phen.dirty && now % 3 == 0) {
                phen.dirty = false;
                Payloads.broadcastApex(level, phen.toPayload());
            }
        }
    }

    private static void tickNephthys(ServerLevel level, HumNpc caster, Phenomenon phen, long age) {
        Entity subj = phen.subject != null ? level.getEntity(phen.subject) : caster;
        if (!(subj instanceof LivingEntity patient) || !patient.isAlive()) {
            phen.stateMask = 0;
            phen.dirty = true;
            return;
        }
        phen.primary = caster.rightHand();
        if (phen.secondary.distanceToSqr(patient.position()) > 0.09) {
            phen.secondary = patient.position();
            phen.dirty = true;
        }
        // Beat 2 (12..54t): Hostiles or hostile projectiles crossing a tributary stream sever that stream!
        if (age >= 12 && age <= 52 && phen.stateMask != 0) {
            float progress = Mth.clamp((age - 12f) / 40f, 0.05f, 1.0f);
            for (int i = 0; i < 3; i++) {
                if ((phen.stateMask & (1 << i)) == 0) continue;
                Vec3 start = nephthysTributaryStart(phen.secondary, phen.auxData, i);
                Vec3 head = start.lerp(phen.secondary.add(0, 0.85, 0), progress);
                var segBox = ObbSweep.Box3D.alongSegment(start, head, 0.85, 1.15);
                boolean severed = !ObbSweep.collect(level, LivingEntity.class, segBox,
                        e -> e != caster && e != patient && caster.validTarget(e)).isEmpty()
                        || !ObbSweep.collect(level, Projectile.class, segBox,
                        pr -> !pr.onGround() && pr.getOwner() != caster && (pr.getOwner() == null || !caster.ally(pr.getOwner()))).isEmpty();
                if (severed) {
                    phen.stateMask &= ~(1 << i);
                    phen.dirty = true;
                    Payloads.broadcastApex(level, phen.toPayload());
                    Payloads.cue(caster, "nephthys_tears", Payloads.Cue.CANCEL, head, head, 1.35f);
                }
            }
        }
    }

    private static void completeNephthysTears(ServerLevel level, HumNpc caster, Phenomenon phen) {
        Entity subj = phen.subject != null ? level.getEntity(phen.subject) : caster;
        if (!(subj instanceof LivingEntity patient) || !patient.isAlive()) return;
        int intact = Integer.bitCount(phen.stateMask & 0b111);
        if (intact <= 0) return;
        float frac = intact * 0.28f;
        patient.heal(patient.getMaxHealth() * frac);
        patient.clearFire();
        patient.removeEffect(MobEffects.POISON);
        patient.removeEffect(MobEffects.WITHER);
        patient.removeEffect(MobEffects.WEAKNESS);
        patient.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        patient.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 2), caster);
        if (patient instanceof HumNpc allyNpc) {
            allyNpc.addShield(allyNpc.maxShield() * (0.25f * intact), 1.25f);
        }
        Payloads.cue(caster, "nephthys_tears", Payloads.Cue.IMPACT, patient.getBoundingBox().getCenter(),
                patient.getBoundingBox().getCenter(), 2.2f);
    }

    private static void tickNiangTreasures(ServerLevel level, HumNpc caster, Phenomenon phen, long age) {
        phen.primary = caster.position();
        LivingEntity target = phen.subject != null && level.getEntity(phen.subject) instanceof LivingEntity l && l.isAlive()
                ? l : caster.getTarget();
        if (target != null && caster.validTarget(target)) {
            phen.secondary = target.position();
        }
        Vec3 fwd = phen.secondary.subtract(phen.primary).multiply(1, 0, 1);
        if (fwd.lengthSqr() < 1e-4) fwd = Vec3.directionFromRotation(0, caster.getYRot());
        else fwd = fwd.normalize();

        // Treasure 0 (Front Jade Aegis Disc): intercepts projectiles in front sector
        Vec3 shieldPos = phen.primary.add(fwd.scale(2.8)).add(0, 1.15, 0);
        for (var proj : level.getEntitiesOfClass(Projectile.class, new AABB(shieldPos, shieldPos).inflate(2.8),
                p -> !p.onGround() && p.getOwner() != caster && (p.getOwner() == null || !caster.ally(p.getOwner())))) {
            Vec3 hitAt = proj.position();
            proj.discard();
            phen.auxData = (phen.auxData & ~0xF) | 0x6; // flash Jade Shield
            phen.dirty = true;
            Payloads.cue(caster, "taishang_treasure_barrage", Payloads.Cue.PARRY, hitAt, hitAt, 1.1f);
        }

        // Treasure 1 (Ground Golden Dragon-Binding Rope): sweeps along ground to immobilize target every 20t
        if (age >= 12 && age % 20 == 0 && target != null && caster.validTarget(target) && target.distanceTo(caster) <= 42.0) {
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 32, 3), caster);
            phen.auxData = (phen.auxData & ~0xF0) | 0x50;
            phen.dirty = true;
        }

        // Treasure 2 (High God-Striking Whip / Fan): destroys nearby enemy RuneAnchors & interrupts enemy casts every 25t
        if (age >= 16 && age % 25 == 0) {
            for (var rune : level.getEntitiesOfClass(RuneAnchor.class, new AABB(phen.secondary, phen.secondary).inflate(18.0),
                    r -> r.isAlive() && !caster.getUUID().equals(r.creator))) {
                Vec3 rPos = rune.position();
                rune.discard();
                Payloads.cue(caster, "taishang_treasure_barrage", Payloads.Cue.BEAM,
                        phen.secondary.add(0, 8.5, 0), rPos, 0.85f);
            }
            if (target != null && caster.validTarget(target)) {
                if (target instanceof HumNpc otherNpc && !otherNpc.casting().isEmpty()) {
                    otherNpc.interrupt();
                }
                if (target.hurt(caster.damageSources().indirectMagic(caster, caster), RosterBalance.skillPower(caster, 12.0))) {
                    Payloads.cue(caster, "taishang_treasure_barrage", Payloads.Cue.IMPACT,
                            target.getBoundingBox().getCenter(), target.getBoundingBox().getCenter(), 1.25f);
                }
            }
        }
        // Decay hit-flash nibbles
        if (phen.auxData != 0 && age % 4 == 0) {
            int n0 = Math.max(0, (phen.auxData & 0xF) - 1);
            int n1 = Math.max(0, ((phen.auxData >> 4) & 0xF) - 1);
            phen.auxData = n0 | (n1 << 4);
            phen.dirty = true;
        }
    }

    private static void tickCoronzon(ServerLevel level, HumNpc caster, Phenomenon phen, long age) {
        int mask = 0;
        for (int i = 0; i < phen.anchors.size(); i++) {
            Entity e = level.getEntity(phen.anchors.get(i));
            if (e instanceof RuneAnchor r && r.isAlive()) {
                mask |= (1 << i);
            }
        }
        if (mask != phen.stateMask) {
            phen.stateMask = mask;
            phen.dirty = true;
            Payloads.broadcastApex(level, phen.toPayload());
        }
        if (mask == 0) {
            // All ritual nodes destroyed -> ritual collapses immediately!
            phen.stateMask = 0;
            Payloads.cue(caster, "coronzon_manifest", Payloads.Cue.CANCEL, phen.secondary, phen.secondary, 2.5f);
            return;
        }
        // Active ritual sectors strike enemies every 20t scaled by surviving node count (1..4)
        if (age % 20 == 0) {
            int liveNodes = Integer.bitCount(mask);
            float strikeDmg = RosterBalance.skillPower(caster, 7.5 * liveNodes);
            caster.addShield(caster.maxShield() * 0.02f * liveNodes, 1.15f);
            for (var foe : level.getEntitiesOfClass(LivingEntity.class, new AABB(phen.secondary, phen.secondary).inflate(phen.radius),
                    e -> e != caster && caster.validTarget(e))) {
                if (foe.hurt(caster.damageSources().indirectMagic(caster, caster), strikeDmg)) {
                    Payloads.cue(caster, "coronzon_manifest", Payloads.Cue.IMPACT,
                            foe.getBoundingBox().getCenter(), foe.getBoundingBox().getCenter(), 1.2f);
                }
            }
        }
    }

    private static void tickAliceDoors(ServerLevel level, HumNpc caster, Phenomenon phen, long now) {
        Vec3 a = phen.primary;
        Vec3 b = phen.secondary;
        // Transfer LivingEntities & Projectiles stepping into Door A (< 1.45m) -> Door B, and Door B -> Door A
        transferPortal(level, caster, a, b, now);
        transferPortal(level, caster, b, a, now);
    }

    private static void transferPortal(ServerLevel level, HumNpc caster, Vec3 enter, Vec3 exit, long now) {
        var box = new AABB(enter.x - 1.1, enter.y, enter.z - 1.1, enter.x + 1.1, enter.y + 2.6, enter.z + 1.1);
        for (var entity : level.getEntities((Entity) null, box, e -> e.isAlive() && !e.isPassenger() && !e.isVehicle())) {
            if (entity instanceof RuneAnchor) continue;
            if (DOOR_COOLDOWN.getOrDefault(entity.getUUID(), 0L) > now) continue;
            Vec3 outDir = exit.subtract(enter).multiply(1, 0, 1);
            if (outDir.lengthSqr() < 1e-4) outDir = new Vec3(0, 0, 1);
            else outDir = outDir.normalize();
            Vec3 dest = exit.add(outDir.scale(1.55));
            DOOR_COOLDOWN.put(entity.getUUID(), now + 22L);
            if (entity instanceof Projectile proj) {
                proj.setPos(dest.x, dest.y + 1.1, dest.z);
                proj.hasImpulse = true;
                Payloads.cue(caster, "alice_door_bridge", Payloads.Cue.MOVE, enter.add(0, 1.1, 0), dest.add(0, 1.1, 0), 1.2f);
            } else if (Abilities.safeDestination(entity, dest)) {
                Vec3 vel = entity.getDeltaMovement();
                entity.teleportTo(dest.x, dest.y, dest.z);
                entity.setDeltaMovement(vel);
                entity.hurtMarked = true;
                Payloads.cue(caster, "alice_door_bridge", Payloads.Cue.MOVE, enter.add(0, 1.1, 0), dest.add(0, 1.1, 0), 1.45f);
            }
        }
    }

    private ApexArtsManager() {}
}
