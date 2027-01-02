package cn.academy.biohum;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * Server-authoritative state machine for interactive T7..T0 cosmic & tactical field phenomena:
 * - High Priest ("priest_dharma"): 160m tilted Sanskrit Dharma ring imposing 2.5x strong-gravity anti-air & projectile drop
 * - Nephthys ("nephthys_tears" & "nephthys_styx"): 65m inverted Styx wave sea + 3 severable causal life-sharing streams + reverse quicksand
 * - Niang-Niang ("niang_treasures" & "niang_qiankun"): 150m 28-constellation compass + 3 Daoist treasures + 18m Qiankun furnace repulsion wall (+80% enemy windup)
 * - CRC ("crc_tomb"): 7 concentric planetary walls ("Seven-Walled Tomb") shattering sequentially in hit order (7->1)
 * - Coronzon ("coronzon_ritual"): 4 real destructible RuneAnchor ritual nodes linked to overhead 26m Qliphoth tree
 * - Alice ("alice_doors"): Dual connected Wonderland doors (Door A <-> Door B) teleporting entities/projectiles & AI routing
 * - Aiwass ("aiwass_refract"): Platinum coronet refraction zone suppressing vector reflection & bending projectiles
 * - Tactical Field Physics ("wind_deflect_zone", "smoke_occlusion_zone"): Real projectile vector deflection & AI line-of-sight blocking
 */
public final class ApexArtsManager {
    public static final String KIND_NEPHTHYS = "nephthys_tears";
    public static final String KIND_NEPHTHYS_STYX = "nephthys_styx";
    public static final String KIND_NIANG = "niang_treasures";
    public static final String KIND_NIANG_QIANKUN = "niang_qiankun";
    public static final String KIND_PRIEST_DHARMA = "priest_dharma";
    public static final String KIND_CRC_TOMB = "crc_tomb";
    public static final String KIND_CORONZON = "coronzon_ritual";
    public static final String KIND_ALICE_DOORS = "alice_doors";
    public static final String KIND_AIWASS = "aiwass_refract";
    public static final String KIND_WIND_DEFLECT = "wind_deflect_zone";
    public static final String KIND_SMOKE_OCCLUDE = "smoke_occlusion_zone";
    public static final double FURNACE_HEIGHT = 9.0;
    public static final double FURNACE_WALL_THICKNESS = 1.35;
    public static final double STYX_HEIGHT = 8.0;
    public static final int ALICE_DOOR_OPEN_TICKS = 7;
    public static final double ALICE_DOOR_HALF_WIDTH = .74;
    public static final double ALICE_DOOR_HEIGHT = 2.60;
    private static final double ALICE_EXIT_OFFSET = 1.55;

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
    private static final Map<ServerLevel, Map<UUID, Long>> DOOR_COOLDOWN = new WeakHashMap<>();

    private static Map<UUID, Phenomenon> map(ServerLevel level) {
        return BY_LEVEL.computeIfAbsent(level, k -> new LinkedHashMap<>());
    }

    public static int activeCount(ServerLevel level) {
        return map(level).size();
    }

    /** Dispels all active phenomena owned by a specific caster (triggered on Concept-Breaker shatter). */
    public static void dispelCasterPhenomena(ServerLevel level, UUID casterId) {
        var active = map(level);
        Iterator<Map.Entry<UUID, Phenomenon>> it = active.entrySet().iterator();
        while (it.hasNext()) {
            var phen = it.next().getValue();
            if (phen.caster.equals(casterId)) {
                for (UUID anchorId : phen.anchors) {
                    if (level.getEntity(anchorId) instanceof RuneAnchor r && r.isAlive()) {
                        r.discard();
                    }
                }
                Payloads.broadcastApex(level, Payloads.ApexState.remove(phen.id, phen.caster));
                it.remove();
            }
        }
    }

    /** Returns live destructible anchor/tributary target coordinates for Concept-Breaker AI priority targeting. */
    public static Vec3 findPriorityBreakPoint(ServerLevel level, HumNpc breaker) {
        Vec3 best = null;
        double bestDistSq = 36.0 * 36.0;
        for (var p : map(level).values()) {
            if (level.getEntity(p.caster) instanceof HumNpc owner && (owner == breaker || breaker.ally(owner))) {
                continue;
            }
            if (p.kind.equals(KIND_CORONZON)) {
                for (UUID aid : p.anchors) {
                    if (level.getEntity(aid) instanceof RuneAnchor r && r.isAlive()) {
                        double d2 = breaker.distanceToSqr(r);
                        if (d2 < bestDistSq) {
                            bestDistSq = d2;
                            best = r.position();
                        }
                    }
                }
            } else if ((p.kind.equals(KIND_NEPHTHYS) || p.kind.equals(KIND_NEPHTHYS_STYX)) && p.stateMask != 0) {
                for (int i = 0; i < 3; i++) {
                    if ((p.stateMask & (1 << i)) == 0) continue;
                    Vec3 mid = nephthysTributaryStart(p.secondary, p.auxData, i).lerp(p.secondary, 0.5);
                    double d2 = breaker.position().distanceToSqr(mid);
                    if (d2 < bestDistSq) {
                        bestDistSq = d2;
                        best = mid;
                    }
                }
            }
        }
        return best;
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
            case 0 -> 0.12;
            case 1 -> 2.35;
            default -> 5.40;
        };
        return targetPos.add(Math.cos(angle) * dist, heightOffset, Math.sin(angle) * dist);
    }

    public static Vec3 nephthysTributaryPoint(Vec3 center, int yaw, int index, double progress) {
        Vec3 start = nephthysTributaryStart(center, yaw, index);
        Vec3 aim = center.add(0, .85, 0);
        Vec3 shaft = aim.subtract(start);
        Vec3 across = shaft.cross(new Vec3(0, 1, 0)).normalize();
        double bend = Math.sin(progress * Math.PI) * (index == 1 ? -1.6 : 1.6);
        return start.lerp(aim, progress).add(across.scale(bend));
    }

    public static float nephthysTributaryProgress(double age) {
        return (float) Mth.clamp((age - 12.0) / 48.0, 0.0, 1.0);
    }

    public static void startNephthysTears(ServerLevel level, HumNpc caster, LivingEntity beneficiary) {
        var active = map(level);
        active.values().removeIf(p -> p.caster.equals(caster.getUUID()) && p.kind.equals(KIND_NEPHTHYS));
        UUID id = UUID.randomUUID();
        int yawDeg = Math.round(caster.castYaw());
        var phen = new Phenomenon(id, KIND_NEPHTHYS, caster.getUUID(), beneficiary.getUUID(),
                caster.rightHand(), beneficiary.position(), 28.0f, level.getGameTime(), 80, 0b111, yawDeg);
        active.put(id, phen);
        Payloads.broadcastApex(level, phen.toPayload());
    }

    public static void startNephthysInvertedStyx(ServerLevel level, HumNpc caster, Vec3 center, double radius, int duration) {
        var active = map(level);
        active.values().removeIf(p -> p.caster.equals(caster.getUUID()) && p.kind.equals(KIND_NEPHTHYS_STYX));
        UUID id = UUID.randomUUID();
        int yawDeg = Math.round(caster.castYaw());
        var phen = new Phenomenon(id, KIND_NEPHTHYS_STYX, caster.getUUID(), null,
                caster.position(), center, (float) radius, level.getGameTime(), Math.max(160, duration), 0b111, yawDeg);
        active.put(id, phen);
        Payloads.broadcastApex(level, phen.toPayload());
    }

    /** Nephthys Causal Life-Sharing Law: sacrifices an intact reverse-flow tributary to save an ally from fatal blow! */
    public static boolean tryShareLethalViaNephthysStyx(ServerLevel level, HumNpc victim, float fatalDmg) {
        for (var p : map(level).values()) {
            if (!p.kind.equals(KIND_NEPHTHYS) && !p.kind.equals(KIND_NEPHTHYS_STYX)) continue;
            if ((p.stateMask & 0b111) == 0) continue;
            if (!(level.getEntity(p.caster) instanceof HumNpc nephthys) || !nephthys.isAlive()) continue;
            if (victim != nephthys && !nephthys.ally(victim)) continue;
            if (p.kind.equals(KIND_NEPHTHYS) && !victim.getUUID().equals(p.subject)) continue;
            double age = level.getGameTime() - p.started;
            double progress = nephthysTributaryProgress(age);
            if (progress <= 0) continue;
            int protecting = nearestProtectingTributary(p, victim, progress);
            if (protecting < 0) continue;
            p.stateMask &= ~(1 << protecting);
            p.dirty = true;
            Payloads.broadcastApex(level, p.toPayload());
            victim.setHealth(Math.max(victim.getHealth(), victim.getMaxHealth() * 0.45f));
            victim.setShield(victim.maxShield() * 0.65f);
            Vec3 from = nephthysTributaryPoint(p.secondary, p.auxData, protecting, progress);
            Payloads.cue(nephthys, "nephthys_tears", Payloads.Cue.IMPACT,
                    from, victim.getBoundingBox().getCenter(), 2.6f, protecting, victim.getUUID());
            return true;
        }
        return false;
    }

    public static void startPriestDharmaRing(ServerLevel level, HumNpc caster, Vec3 center, int duration) {
        var active = map(level);
        active.values().removeIf(p -> p.caster.equals(caster.getUUID()) && p.kind.equals(KIND_PRIEST_DHARMA));
        UUID id = UUID.randomUUID();
        var phen = new Phenomenon(id, KIND_PRIEST_DHARMA, caster.getUUID(), null,
                caster.position(), center, 36.0f, level.getGameTime(), Math.max(180, duration), 1, 0);
        active.put(id, phen);
        Payloads.broadcastApex(level, phen.toPayload());
        WorldPresenceManager.emitAftermathScar(level, "dharma_fissure", center,
                new Vec3(0, 1, 0), 14.0f, 200, 0xd49b27, 0x8c281c);
    }

    public static void startNiangTreasures(ServerLevel level, HumNpc caster, LivingEntity enemy) {
        var active = map(level);
        active.values().removeIf(p -> p.caster.equals(caster.getUUID()) && p.kind.equals(KIND_NIANG));
        UUID id = UUID.randomUUID();
        Vec3 targetPos = enemy != null ? enemy.position() : caster.position().add(caster.getLookAngle().scale(12.0));
        var phen = new Phenomenon(id, KIND_NIANG, caster.getUUID(), enemy == null ? null : enemy.getUUID(),
                caster.position(), targetPos, 28.0f, level.getGameTime(), 150, 0b111, 0);
        active.put(id, phen);
        Payloads.broadcastApex(level, phen.toPayload());
    }

    public static void startNiangQiankunFurnace(ServerLevel level, HumNpc caster, Vec3 center, double radius, int duration) {
        var active = map(level);
        active.values().removeIf(p -> p.caster.equals(caster.getUUID()) && p.kind.equals(KIND_NIANG_QIANKUN));
        UUID id = UUID.randomUUID();
        var phen = new Phenomenon(id, KIND_NIANG_QIANKUN, caster.getUUID(), null,
                caster.position(), center, (float) radius,
                level.getGameTime(), Math.max(140, duration), 1, 0);
        active.put(id, phen);
        Payloads.broadcastApex(level, phen.toPayload());
    }

    /** Returns windup multiplier (>1.0 slows down enemy spell windups inside Niang-Niang's Qiankun Furnace!). */
    public static float enemyWindupMultiplier(ServerLevel level, HumNpc actor) {
        for (var p : map(level).values()) {
            if (p.kind.equals(KIND_NIANG_QIANKUN)
                    && insideCylinder(p.secondary, actor.position(), p.radius, FURNACE_HEIGHT)
                    && level.getEntity(p.caster) instanceof HumNpc niang
                    && niang != actor && !niang.ally(actor)) {
                return 1.80f;
            }
        }
        return 1.0f;
    }

    static boolean insideCylinder(Vec3 center, Vec3 position, double radius, double height) {
        Vec3 delta = position.subtract(center);
        return delta.y >= -.25 && delta.y <= height && delta.horizontalDistanceSqr() <= radius * radius;
    }

    public static void startWindDeflectZone(ServerLevel level, HumNpc caster, Vec3 center, double radius, int duration) {
        UUID id = UUID.randomUUID();
        var phen = new Phenomenon(id, KIND_WIND_DEFLECT, caster.getUUID(), null,
                caster.position(), center, (float) Math.max(5.0, radius), level.getGameTime(), Math.max(50, duration), 1, 0);
        map(level).put(id, phen);
    }

    public static void startSmokeOcclusionZone(ServerLevel level, HumNpc caster, Vec3 center, double radius, int duration) {
        UUID id = UUID.randomUUID();
        var phen = new Phenomenon(id, KIND_SMOKE_OCCLUDE, caster.getUUID(), null,
                caster.position(), center, (float) Math.max(4.5, radius), level.getGameTime(), Math.max(70, duration), 1, 0);
        map(level).put(id, phen);
    }

    /** Checks if line of sight from observer to target is blocked by chalk dust, medical smoke, or flashbang veil. */
    public static boolean isSightOccluded(ServerLevel level, LivingEntity observer, LivingEntity target) {
        long now = level.getGameTime();
        if (observer.getPersistentData().getLong("BioHumBlindUntil") > now
                || observer.hasEffect(MobEffects.BLINDNESS)) {
            return observer.distanceToSqr(target) > 3.2 * 3.2;
        }
        Vec3 a = observer.getEyePosition();
        Vec3 b = target.getBoundingBox().getCenter();
        for (var p : map(level).values()) {
            if (!p.kind.equals(KIND_SMOKE_OCCLUDE)) continue;
            if (level.getEntity(p.caster) instanceof HumNpc owner && (owner == observer || owner.ally(observer))) {
                continue;
            }
            var smokeBox = new AABB(p.secondary, p.secondary).inflate(p.radius);
            if (smokeBox.contains(a) || smokeBox.contains(b) || smokeBox.clip(a, b).isPresent()) {
                return true;
            }
        }
        return false;
    }

    public static void startCrcSevenWalls(ServerLevel level, HumNpc caster) {
        var active = map(level);
        active.values().removeIf(p -> p.caster.equals(caster.getUUID()) && p.kind.equals(KIND_CRC_TOMB));
        UUID id = UUID.randomUUID();
        var phen = new Phenomenon(id, KIND_CRC_TOMB, caster.getUUID(), caster.getUUID(),
                caster.position(), caster.position(), 6.8f, level.getGameTime(), 360, 0b1111111, 0);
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
                p.auxData = highestBit + 1;
                p.dirty = true;
                Payloads.broadcastApex(level, p.toPayload());
                Vec3 at = crc.getBoundingBox().getCenter();
                Payloads.cue(crc, "seven_walled_tomb", Payloads.Cue.PARRY, at, at, 1.5f + highestBit * 0.28f);
                if (attacker instanceof LivingEntity foe && crc.validTarget(foe) && foe.distanceTo(crc) <= 28.0) {
                    AcademyCombatBridge.hurtApex(foe, crc.damageSources().indirectMagic(crc, crc), RosterBalance.skillPower(crc, 14.0));
                }
                for (var foe : level.getEntitiesOfClass(LivingEntity.class, crc.getBoundingBox().inflate(10.0),
                        e -> e != crc && crc.validTarget(e))) {
                    Vec3 push = foe.position().subtract(crc.position()).multiply(1, 0, 1);
                    Vec3 dir = push.lengthSqr() > 1e-4 ? push.normalize() : new Vec3(0, 0, 1);
                    foe.push(dir.x * 0.65, 0.24, dir.z * 0.65);
                    foe.hurtMarked = true;
                }
                WorldPresenceManager.emitAftermathScar(level, "prism_shards", crc.position(),
                        new Vec3(0, 1, 0), 8.5f, 200, 0xfff0b3, 0x73b9ff);
                return true;
            }
        }
        return false;
    }

    public static void startCoronzonRitual(ServerLevel level, HumNpc caster, Vec3 center) {
        var active = map(level);
        var previous = active.values().stream().filter(p -> p.caster.equals(caster.getUUID())
                && p.kind.equals(KIND_CORONZON)).toList();
        for (var old : previous) {
            for (UUID anchor : old.anchors) {
                if (level.getEntity(anchor) instanceof RuneAnchor rune) rune.discard();
            }
            active.remove(old.id);
            Payloads.broadcastApex(level, Payloads.ApexState.remove(old.id, old.caster));
        }
        UUID id = UUID.randomUUID();
        var phen = new Phenomenon(id, KIND_CORONZON, caster.getUUID(), null,
                caster.position(), center, 28.0f, level.getGameTime(), 260, 0, 0);
        double nodeHp = Math.max(60.0, caster.getMaxHealth() * 0.012);
        for (int i = 0; i < 4; i++) {
            Vec3 candidate = CombatSkills.ground(level, coronzonAnchor(center, 0, i));
            var node = BioHum.RUNE.get().create(level);
            if (node != null && WorldEffects.inWorld(level, BlockPos.containing(candidate))) {
                node.bind(caster, caster.technique());
                node.expires = level.getGameTime() + 260;
                node.setPos(candidate);
                node.setNoGravity(true);
                var hpAttr = node.getAttribute(Attributes.MAX_HEALTH);
                if (hpAttr != null) hpAttr.setBaseValue(nodeHp);
                node.setHealth((float) nodeHp);
                node.addTag("acabiohum.coronzon_node_" + i);
                if (level.addFreshEntity(node)) {
                    phen.anchors.add(node.getUUID());
                    int offset = Mth.clamp((int) Math.round((candidate.y - center.y) * 16.0), -128, 127);
                    phen.auxData |= (offset & 0xFF) << (i * 8);
                    phen.stateMask |= 1 << i;
                } else {
                    phen.anchors.add(phen.id);
                }
            } else {
                phen.anchors.add(phen.id);
            }
        }
        if (phen.stateMask != 0) {
            active.put(id, phen);
            Payloads.broadcastApex(level, phen.toPayload());
        }
    }

    public static Vec3 coronzonAnchor(Vec3 center, int terrainOffsets, int index) {
        double angle = index * (Math.PI * .5) + .38;
        double elevation = (byte) (terrainOffsets >>> (index * 8)) / 16.0;
        return center.add(Math.cos(angle) * 11.5, elevation, Math.sin(angle) * 11.5);
    }

    public static void startAliceDoors(ServerLevel level, HumNpc caster, Vec3 doorA, Vec3 doorB) {
        var active = map(level);
        active.values().removeIf(p -> {
            if (!p.caster.equals(caster.getUUID()) || !p.kind.equals(KIND_ALICE_DOORS)) return false;
            Payloads.broadcastApex(level, Payloads.ApexState.remove(p.id, p.caster));
            return true;
        });
        UUID id = UUID.randomUUID();
        Vec3 floorA = doorFloor(level, doorA);
        Vec3 floorB = doorFloor(level, doorB);
        var phen = new Phenomenon(id, KIND_ALICE_DOORS, caster.getUUID(), null,
                floorA, floorB, 2.2f, level.getGameTime(), 280, aliceExitMask(level, floorA, floorB), 0);
        active.put(id, phen);
        Payloads.broadcastApex(level, phen.toPayload());
    }

    public static Vec3 findAliceShortcut(ServerLevel level, HumNpc traveler, Vec3 goal) {
        double direct = traveler.position().distanceTo(goal);
        if (direct < 10.0) return null;
        var cooldowns = DOOR_COOLDOWN.get(level);
        if (cooldowns != null && cooldowns.getOrDefault(traveler.getUUID(), 0L) > level.getGameTime()) return null;
        for (var p : map(level).values()) {
            if (!p.kind.equals(KIND_ALICE_DOORS)) continue;
            if (level.getGameTime() - p.started < ALICE_DOOR_OPEN_TICKS) continue;
            if (level.getEntity(p.caster) instanceof HumNpc alice && !alice.ally(traveler) && alice != traveler) continue;
            double viaAB = traveler.position().distanceTo(p.primary) + p.secondary.distanceTo(goal);
            if ((p.stateMask & 1) != 0 && viaAB + 7.5 < direct) return p.primary;
            double viaBA = traveler.position().distanceTo(p.secondary) + p.primary.distanceTo(goal);
            if ((p.stateMask & 2) != 0 && viaBA + 7.5 < direct) return p.secondary;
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
        long now = level.getGameTime();
        var cooldowns = DOOR_COOLDOWN.get(level);
        if (cooldowns != null) {
            cooldowns.values().removeIf(until -> until <= now);
            if (cooldowns.isEmpty()) DOOR_COOLDOWN.remove(level);
        }
        if (active.isEmpty()) return;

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
                if (!phen.kind.equals(KIND_WIND_DEFLECT) && !phen.kind.equals(KIND_SMOKE_OCCLUDE)) {
                    Payloads.broadcastApex(level, Payloads.ApexState.remove(phen.id, phen.caster));
                }
                it.remove();
                continue;
            }

            switch (phen.kind) {
                case KIND_NEPHTHYS -> tickNephthys(level, caster, phen, age);
                case KIND_NEPHTHYS_STYX -> tickNephthysStyx(level, caster, phen, age);
                case KIND_PRIEST_DHARMA -> tickPriestDharma(level, caster, phen, age);
                case KIND_NIANG -> tickNiangTreasures(level, caster, phen, age);
                case KIND_NIANG_QIANKUN -> tickNiangQiankun(level, caster, phen, age);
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
                case KIND_CORONZON -> {
                    if (!tickCoronzon(level, caster, phen, age)) {
                        Payloads.broadcastApex(level, Payloads.ApexState.remove(phen.id, phen.caster));
                        it.remove();
                        continue;
                    }
                }
                case KIND_ALICE_DOORS -> tickAliceDoors(level, caster, phen, now);
                case KIND_AIWASS -> {
                    if (phen.primary.distanceToSqr(caster.position()) > 0.09) {
                        phen.primary = caster.position();
                        phen.dirty = true;
                    }
                }
                case KIND_WIND_DEFLECT -> tickWindDeflect(level, caster, phen);
                default -> {}
            }

            if (phen.dirty && now % 3 == 0
                    && !phen.kind.equals(KIND_WIND_DEFLECT)
                    && !phen.kind.equals(KIND_SMOKE_OCCLUDE)) {
                phen.dirty = false;
                Payloads.broadcastApex(level, phen.toPayload());
            }
        }
    }

    /** High Priest 160m Sanskrit Dharma Planetary Ring: 2.5x strong gravity anti-air & enemy projectile drop! */
    private static void tickPriestDharma(ServerLevel level, HumNpc caster, Phenomenon phen, long age) {
        phen.primary = caster.position();
        AABB zone = new AABB(phen.secondary, phen.secondary).inflate(phen.radius, 28.0, phen.radius);
        for (var pr : level.getEntitiesOfClass(Projectile.class, zone,
                p -> !p.onGround() && p.getOwner() != caster && (p.getOwner() == null || !caster.ally(p.getOwner())))) {
            Vec3 v = pr.getDeltaMovement();
            pr.setDeltaMovement(v.x * 0.90, v.y - 0.16, v.z * 0.90);
            pr.hasImpulse = true;
        }
        if (age % 4 == 0) {
            for (var foe : level.getEntitiesOfClass(LivingEntity.class, zone, e -> e != caster && caster.validTarget(e))) {
                if (!foe.onGround()) {
                    Vec3 v = foe.getDeltaMovement();
                    foe.setDeltaMovement(v.x * 0.62, Math.min(v.y - 0.38, -0.55), v.z * 0.62);
                    foe.hurtMarked = true;
                    if (age % 20 == 0) {
                        WorldPresenceManager.emitAftermathScar(level, "dharma_fissure", foe.position(),
                                new Vec3(0, 1, 0), 6.5f, 160, 0xd49b27, 0x8c281c);
                    }
                }
            }
        }
    }

    /** Nephthys 65m Inverted Styx Celestial Wave Sea: reverse-quicksand drag on foes + severable causal tributaries! */
    private static void tickNephthysStyx(ServerLevel level, HumNpc caster, Phenomenon phen, long age) {
        if (phen.primary.distanceToSqr(caster.position()) > .09) {
            phen.primary = caster.position();
            phen.dirty = true;
        }
        if (age % 3 == 0) cutNephthysTributaries(level, caster, null, phen, age);
        if (age % 6 == 0) {
            Vec3 center = phen.secondary;
            AABB zone = new AABB(center.x - phen.radius, center.y - .25, center.z - phen.radius,
                    center.x + phen.radius, center.y + STYX_HEIGHT, center.z + phen.radius);
            for (var foe : level.getEntitiesOfClass(LivingEntity.class, zone,
                    e -> e != caster && caster.validTarget(e) && insideCylinder(center, e.position(), phen.radius, STYX_HEIGHT))) {
                Vec3 pull = phen.secondary.subtract(foe.position()).multiply(1, 0, 1);
                if (pull.lengthSqr() > 1.0) {
                    Vec3 dir = pull.normalize().scale(0.14);
                    foe.push(dir.x, -0.04, dir.z);
                    foe.hurtMarked = true;
                }
                foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 1), caster);
            }
        }
    }

    /** Niang-Niang 18m Purple-Gold Qiankun Furnace Dome: physical ring-wall repulsion bouncing escapees back to center! */
    private static void tickNiangQiankun(ServerLevel level, HumNpc caster, Phenomenon phen, long age) {
        phen.primary = caster.position();
        double r = phen.radius;
        Vec3 center = phen.secondary;
        AABB zone = new AABB(center.x - r, center.y - .25, center.z - r,
                center.x + r, center.y + FURNACE_HEIGHT, center.z + r);
        for (var foe : level.getEntitiesOfClass(LivingEntity.class, zone,
                e -> e != caster && caster.validTarget(e) && insideCylinder(center, e.position(), r, FURNACE_HEIGHT))) {
            Vec3 delta = foe.position().subtract(center).multiply(1, 0, 1);
            double dist = delta.length();
            if (dist >= r - FURNACE_WALL_THICKNESS) {
                Vec3 inward = delta.scale(-1.0 / Math.max(0.1, dist));
                foe.setDeltaMovement(inward.x * 0.95, 0.28, inward.z * 0.95);
                foe.hurtMarked = true;
                if (age % 8 == 0) {
                    AcademyCombatBridge.hurtApex(foe, caster.damageSources().indirectMagic(caster, caster), RosterBalance.skillPower(caster, 8.5));
                    Payloads.cue(caster, "qiankun_furnace_dome", Payloads.Cue.PARRY,
                            foe.getBoundingBox().getCenter(), phen.secondary.add(0, 1.0, 0), 1.6f);
                }
            }
        }
        AABB projBox = new AABB(center.x - (r + 1.5), center.y - 0.5, center.z - (r + 1.5),
                center.x + (r + 1.5), center.y + FURNACE_HEIGHT + 1.5, center.z + (r + 1.5));
        for (var pr : level.getEntitiesOfClass(Projectile.class, projBox,
                p -> p.isAlive() && !p.onGround() && !p.getTags().contains("BioHumFurnaceReflected")
                        && p.getOwner() != caster && (p.getOwner() == null || !caster.ally(p.getOwner())))) {
            Vec3 d = pr.position().subtract(center).multiply(1, 0, 1);
            double dist = d.length();
            if (dist >= r - FURNACE_WALL_THICKNESS && dist <= r + 1.5) {
                Entity shooter = pr.getOwner();
                Vec3 aim = shooter instanceof LivingEntity l && l.isAlive()
                        ? l.getBoundingBox().getCenter().subtract(pr.position())
                        : center.add(0, 1.0, 0).subtract(pr.position());
                double spd = Math.max(0.85, pr.getDeltaMovement().length() * 1.8);
                Vec3 dir = aim.lengthSqr() > 1e-4 ? aim.normalize() : new Vec3(0, 0.2, 1);
                pr.setDeltaMovement(dir.scale(spd));
                pr.setOwner(caster);
                pr.addTag("BioHumFurnaceReflected");
                pr.hasImpulse = true;
                Payloads.cue(caster, "qiankun_furnace_dome", Payloads.Cue.REFLECT,
                        pr.position(), pr.position().add(dir.scale(3.0)), 1.5f);
            }
        }
    }

    /** Real aerodynamic / magnetic vector deflection altering projectile (vx, vy, vz) mid-flight! */
    private static void tickWindDeflect(ServerLevel level, HumNpc caster, Phenomenon phen) {
        AABB zone = new AABB(phen.secondary, phen.secondary).inflate(phen.radius);
        for (var pr : level.getEntitiesOfClass(Projectile.class, zone,
                p -> !p.onGround() && p.getOwner() != caster && (p.getOwner() == null || !caster.ally(p.getOwner())))) {
            Vec3 away = pr.position().subtract(phen.secondary);
            Vec3 tangent = new Vec3(-away.z, 0.35, away.x).normalize();
            double spd = Math.max(0.65, pr.getDeltaMovement().length());
            pr.setDeltaMovement(pr.getDeltaMovement().scale(0.55).add(tangent.scale(spd * 0.65)));
            pr.hasImpulse = true;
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
        if (age % 3 == 0 && age <= 72) cutNephthysTributaries(level, caster, patient, phen, age);
    }

    private static int nearestProtectingTributary(Phenomenon phen, HumNpc victim, double progress) {
        Vec3 point = victim.getBoundingBox().getCenter();
        int best = -1;
        double nearest = 2.75 * 2.75;
        for (int i = 0; i < 3; i++) {
            if ((phen.stateMask & (1 << i)) == 0) continue;
            Vec3 from = nephthysTributaryPoint(phen.secondary, phen.auxData, i, 0);
            for (int segment = 1; segment <= 5; segment++) {
                Vec3 to = nephthysTributaryPoint(phen.secondary, phen.auxData, i, progress * segment / 5.0);
                Vec3 line = to.subtract(from);
                double t = Math.clamp(point.subtract(from).dot(line) / Math.max(1.0e-6, line.lengthSqr()), 0.0, 1.0);
                double distance = point.distanceToSqr(from.add(line.scale(t)));
                if (distance < nearest) {
                    nearest = distance;
                    best = i;
                }
                from = to;
            }
        }
        return best;
    }

    private static void cutNephthysTributaries(ServerLevel level, HumNpc caster, LivingEntity patient,
                                               Phenomenon phen, long age) {
        double progress = nephthysTributaryProgress(age);
        if (progress <= 0 || phen.stateMask == 0) return;
        int before = phen.stateMask;
        for (int i = 0; i < 3; i++) {
            if ((before & (1 << i)) == 0) continue;
            Vec3 from = nephthysTributaryPoint(phen.secondary, phen.auxData, i, 0);
            for (int segment = 1; segment <= 5; segment++) {
                Vec3 to = nephthysTributaryPoint(phen.secondary, phen.auxData, i, progress * segment / 5.0);
                var hitbox = ObbSweep.Box3D.alongSegment(from, to, .85, 1.15);
                var foes = ObbSweep.collect(level, LivingEntity.class, hitbox,
                        e -> e != caster && e != patient && caster.validTarget(e));
                var projectiles = ObbSweep.collect(level, Projectile.class, hitbox,
                        p -> !p.onGround() && p.getOwner() != caster && (p.getOwner() == null || !caster.ally(p.getOwner())));
                if (!foes.isEmpty() || !projectiles.isEmpty()) {
                    phen.stateMask &= ~(1 << i);
                    Vec3 contact = (!foes.isEmpty() ? foes.getFirst() : projectiles.getFirst()).position();
                    Payloads.cue(caster, "nephthys_tears", Payloads.Cue.CANCEL, contact, contact, 1.35f, i, null);
                    break;
                }
                from = to;
            }
        }
        if (phen.stateMask != before) Payloads.broadcastApex(level, phen.toPayload());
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
            allyNpc.addShield(allyNpc.maxShield() * (0.28f * intact), 1.30f);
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

        Vec3 shieldPos = phen.primary.add(fwd.scale(2.8)).add(0, 1.15, 0);
        for (var proj : level.getEntitiesOfClass(Projectile.class, new AABB(shieldPos, shieldPos).inflate(2.8),
                p -> !p.onGround() && p.getOwner() != caster && (p.getOwner() == null || !caster.ally(p.getOwner())))) {
            Vec3 hitAt = proj.position();
            proj.discard();
            phen.auxData = (phen.auxData & ~0xF) | 0x6;
            phen.dirty = true;
            Payloads.cue(caster, "taishang_treasure_barrage", Payloads.Cue.PARRY, hitAt, hitAt, 1.1f);
        }

        if (age >= 12 && age % 20 == 0 && target != null && caster.validTarget(target) && target.distanceTo(caster) <= 42.0) {
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 32, 3), caster);
            phen.auxData = (phen.auxData & ~0xF0) | 0x50;
            phen.dirty = true;
        }

        if (age >= 16 && age % 25 == 0) {
            for (var rune : level.getEntitiesOfClass(RuneAnchor.class, new AABB(phen.secondary, phen.secondary).inflate(18.0),
                    r -> r.isAlive() && !caster.getUUID().equals(r.creator))) {
                Vec3 rPos = rune.position();
                rune.discard();
                Payloads.cue(caster, "taishang_treasure_barrage", Payloads.Cue.BEAM,
                        phen.secondary.add(0, 8.5, 0), rPos, 0.85f);
            }
            for (var con : level.getEntitiesOfClass(Construct.class, new AABB(phen.secondary, phen.secondary).inflate(18.0),
                    c -> c.isAlive() && !c.belongsTo(caster))) {
                AcademyCombatBridge.hurtApex(con, caster.damageSources().indirectMagic(caster, caster), RosterBalance.skillPower(caster, 24.0));
            }
            if (target != null && caster.validTarget(target)) {
                if (target instanceof HumNpc otherNpc && !otherNpc.casting().isEmpty()) {
                    otherNpc.interrupt();
                }
                if (AcademyCombatBridge.hurtApex(target, caster.damageSources().indirectMagic(caster, caster), RosterBalance.skillPower(caster, 12.0))) {
                    Payloads.cue(caster, "taishang_treasure_barrage", Payloads.Cue.IMPACT,
                            target.getBoundingBox().getCenter(), target.getBoundingBox().getCenter(), 1.25f);
                }
            }
        }
        if (phen.auxData != 0 && age % 4 == 0) {
            int n0 = Math.max(0, (phen.auxData & 0xF) - 1);
            int n1 = Math.max(0, ((phen.auxData >> 4) & 0xF) - 1);
            phen.auxData = n0 | (n1 << 4);
            phen.dirty = true;
        }
    }

    private static boolean tickCoronzon(ServerLevel level, HumNpc caster, Phenomenon phen, long age) {
        int mask = 0;
        for (int i = 0; i < phen.anchors.size(); i++) {
            Entity e = level.getEntity(phen.anchors.get(i));
            if (e instanceof RuneAnchor r && r.isAlive()) {
                mask |= (1 << i);
            }
        }
        if (mask == 0) {
            Payloads.cue(caster, "coronzon_manifest", Payloads.Cue.CANCEL, phen.secondary, phen.secondary, 2.5f);
            return false;
        }
        if (mask != phen.stateMask) {
            phen.stateMask = mask;
            Payloads.broadcastApex(level, phen.toPayload());
        }
        if (age % 20 == 0) {
            int liveNodes = Integer.bitCount(mask);
            float strikeDmg = RosterBalance.skillPower(caster, 7.5 * liveNodes);
            caster.addShield(caster.maxShield() * 0.025f * liveNodes, 1.15f);
            for (var foe : level.getEntitiesOfClass(LivingEntity.class, new AABB(phen.secondary, phen.secondary).inflate(phen.radius),
                    e -> e != caster && caster.validTarget(e))) {
                if (AcademyCombatBridge.hurtApex(foe, caster.damageSources().indirectMagic(caster, caster), strikeDmg)) {
                    Payloads.cue(caster, "coronzon_manifest", Payloads.Cue.IMPACT,
                            foe.getBoundingBox().getCenter(), foe.getBoundingBox().getCenter(), 1.2f);
                }
            }
        }
        return true;
    }

    private static void tickAliceDoors(ServerLevel level, HumNpc caster, Phenomenon phen, long now) {
        Vec3 a = phen.primary;
        Vec3 b = phen.secondary;
        int mask = aliceExitMask(level, a, b);
        if (mask != phen.stateMask) {
            phen.stateMask = mask;
            phen.dirty = false;
            Payloads.broadcastApex(level, phen.toPayload());
        }
        if (now - phen.started < ALICE_DOOR_OPEN_TICKS || mask == 0) return;
        var cooldowns = DOOR_COOLDOWN.computeIfAbsent(level, key -> new HashMap<>());
        if ((mask & 1) != 0) transferPortal(level, caster, a, b, now, cooldowns);
        if ((mask & 2) != 0) transferPortal(level, caster, b, a, now, cooldowns);
    }

    private static Vec3 doorDirection(Vec3 enter, Vec3 exit) {
        Vec3 horizontal = exit.subtract(enter).multiply(1, 0, 1).normalize();
        return horizontal.lengthSqr() > 1e-4 ? horizontal : new Vec3(0, 0, 1);
    }

    private static Vec3 doorFloor(ServerLevel level, Vec3 desired) {
        Vec3 cell = Vec3.atBottomCenterOf(BlockPos.containing(desired));
        return CombatSkills.ground(level, cell);
    }

    private static int aliceExitMask(ServerLevel level, Vec3 a, Vec3 b) {
        return (clearDoorExit(level, b, doorDirection(a, b)) ? 1 : 0)
                | (clearDoorExit(level, a, doorDirection(b, a)) ? 2 : 0);
    }

    private static boolean clearDoorExit(ServerLevel level, Vec3 exit, Vec3 outward) {
        for (int i = 0; i <= 2; ++i) {
            Vec3 step = exit.add(outward.scale(ALICE_EXIT_OFFSET * i / 2.0));
            BlockPos feet = BlockPos.containing(step);
            if (!level.hasChunkAt(feet) || !level.getWorldBorder().isWithinBounds(feet)) return false;
            var aperture = new AABB(step.x - .30, step.y + .03, step.z - .30, step.x + .30, step.y + 1.86, step.z + .30);
            if (level.getBlockCollisions(null, aperture).iterator().hasNext()) return false;
        }
        BlockPos landing = BlockPos.containing(exit.add(outward.scale(ALICE_EXIT_OFFSET)));
        return level.getBlockState(landing.below()).isSolid() && level.getFluidState(landing).isEmpty();
    }

    private static void transferPortal(ServerLevel level, HumNpc caster, Vec3 enter, Vec3 exit, long now,
                                       Map<UUID, Long> cooldowns) {
        var box = new AABB(enter.x - 1.1, enter.y, enter.z - 1.1,
                enter.x + 1.1, enter.y + ALICE_DOOR_HEIGHT, enter.z + 1.1);
        Vec3 outDir = doorDirection(enter, exit);
        Vec3 across = outDir.cross(new Vec3(0, 1, 0));
        Vec3 dest = exit.add(outDir.scale(ALICE_EXIT_OFFSET));
        for (var entity : level.getEntities((Entity) null, box, e -> e.isAlive() && !e.isSpectator()
                && !e.isPassenger() && !e.isVehicle())) {
            if (entity instanceof RuneAnchor) continue;
            if (cooldowns.getOrDefault(entity.getUUID(), 0L) > now) continue;
            Vec3 delta = entity.getBoundingBox().getCenter().subtract(enter);
            if (Math.abs(delta.dot(across)) > ALICE_DOOR_HALF_WIDTH || Math.abs(delta.dot(outDir)) > .45
                    || delta.y < 0 || delta.y > ALICE_DOOR_HEIGHT) continue;
            Vec3 from = entity.position().add(0, entity.getBbHeight() * .5, 0);
            if (entity instanceof Projectile proj) {
                double height = Math.clamp(entity.getY() - enter.y, 0, ALICE_DOOR_HEIGHT);
                Vec3 landing = dest.add(0, height, 0);
                for (int step = 0; step <= 2; ++step) {
                    Vec3 check = exit.add(0, height, 0).lerp(landing, step / 2.0);
                    if (level.getBlockCollisions(proj, proj.getBoundingBox().move(check.subtract(proj.position()))).iterator().hasNext()) {
                        landing = null;
                        break;
                    }
                }
                if (landing == null) continue;
                proj.setPos(landing.x, landing.y, landing.z);
                proj.hasImpulse = true;
            } else if (Abilities.safeDestination(entity, dest)) {
                Vec3 vel = entity.getDeltaMovement();
                entity.teleportTo(dest.x, dest.y, dest.z);
                entity.setDeltaMovement(vel);
                entity.hurtMarked = true;
            } else {
                continue;
            }
            cooldowns.put(entity.getUUID(), now + 22L);
            Payloads.cue(caster, "alice_door_bridge", Payloads.Cue.MOVE, from,
                    entity.getBoundingBox().getCenter(), 1.2f, -1, entity.getUUID());
            WorldPresenceManager.emitAftermathScar(level, "portal_shimmer", exit,
                    outDir, 3.8f, 120, 0xe88bc2, 0x80d4ff);
        }
    }

    private ApexArtsManager() {}
}
