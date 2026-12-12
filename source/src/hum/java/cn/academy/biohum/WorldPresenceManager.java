package cn.academy.biohum;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * Server-authoritative manager for T4-T7 passive World Presence:
 * - Tracks alive high-tier HumNpc instances per dimension and syncs compact sky snapshots & clash pairs.
 * - Triggers non-destructive, fully reversible physical laws (gravity shift, undead freeze, windup pressure,
 *   projectile slow/drift, spawn suppression, aggression calm) that cease the instant the entity leaves/dies.
 * - Emits short-lived visual AftermathScars on T5-T7 signature skill impacts.
 */
public final class WorldPresenceManager {
    private static final class LevelState {
        List<Payloads.PresenceEntry> entries = List.of();
        List<Payloads.ClashPair> clashes = List.of();
        final Set<UUID> announced = new HashSet<>();
        final Map<UUID, Long> lastScarTick = new HashMap<>();
        long lastBroadcastTick = -100L;
        boolean dirty = true;
    }

    private static final Map<ServerLevel, LevelState> STATES = new WeakHashMap<>();

    private static LevelState state(ServerLevel level) {
        return STATES.computeIfAbsent(level, k -> new LevelState());
    }

    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (!(event.getEntity() instanceof HumNpc npc) || !npc.isAlive()) return;
        var profile = WorldPresenceProfile.resolve(npc);
        if (profile == null) return;

        var st = state(level);
        st.dirty = true;
        if (PresentationConfig.worldPresenceMode() == PresentationConfig.WorldPresenceMode.OFF) return;
        if (profile.tierRank() >= 5 && profile.arrivalTitle() != null && st.announced.add(npc.getUUID())) {
            Payloads.broadcastArrival(level, new Payloads.PresenceArrival(
                    npc.getUUID(), npc.characterId, profile.phaseId(), profile.tierRank(),
                    npc.position(), profile.primaryRgb(), profile.accentRgb(), profile.arrivalTitle()),
                    profile.visualRadius());
        }
    }

    public static void onEntityLeave(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (!(event.getEntity() instanceof HumNpc npc)) return;
        var st = STATES.get(level);
        if (st == null) return;
        st.announced.remove(npc.getUUID());
        st.dirty = true;
    }

    public static void onMobSpawnCheck(MobSpawnEvent.PositionCheck event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (PresentationConfig.worldPresenceMode() != PresentationConfig.WorldPresenceMode.FULL) return;
        var spawnType = event.getSpawnType();
        if (spawnType != MobSpawnType.NATURAL && spawnType != MobSpawnType.CHUNK_GENERATION) return;
        Entity entity = event.getEntity();
        if (!(entity instanceof Enemy) || entity instanceof HumNpc) return;
        if (isSpawnSuppressed(level, entity.position())) {
            event.setResult(MobSpawnEvent.PositionCheck.Result.FAIL);
        }
    }

    public static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var mode = PresentationConfig.worldPresenceMode();
        var st = state(level);
        long now = level.getGameTime();

        if (mode == PresentationConfig.WorldPresenceMode.OFF) {
            if (!st.entries.isEmpty() || !st.clashes.isEmpty()) {
                st.entries = List.of();
                st.clashes = List.of();
                st.dirty = false;
                st.lastBroadcastTick = now;
                Payloads.broadcastWorldPresence(level, Payloads.WorldPresenceState.empty());
            }
            return;
        }

        if (st.dirty || now % 5 == 0) {
            refreshSnapshot(level, st, now);
        }

        if (st.dirty || now - st.lastBroadcastTick >= 20) {
            st.dirty = false;
            st.lastBroadcastTick = now;
            Payloads.broadcastWorldPresence(level, new Payloads.WorldPresenceState(st.entries, st.clashes));
        }

        if (now % 40 == 0 && !st.lastScarTick.isEmpty()) {
            st.lastScarTick.values().removeIf(t -> now - t > 200);
        }

        if (mode == PresentationConfig.WorldPresenceMode.FULL && !st.entries.isEmpty()) {
            applyWorldLaws(level, st.entries, now);
        }
    }

    public static void forceRefresh(ServerLevel level) {
        var mode = PresentationConfig.worldPresenceMode();
        var st = state(level);
        long now = level.getGameTime();
        if (mode == PresentationConfig.WorldPresenceMode.OFF) {
            st.entries = List.of();
            st.clashes = List.of();
            st.dirty = false;
            Payloads.broadcastWorldPresence(level, Payloads.WorldPresenceState.empty());
            return;
        }
        refreshSnapshot(level, st, now);
        st.dirty = false;
        st.lastBroadcastTick = now;
        Payloads.broadcastWorldPresence(level, new Payloads.WorldPresenceState(st.entries, st.clashes));
    }

    private static void refreshSnapshot(ServerLevel level, LevelState st, long now) {
        List<Payloads.PresenceEntry> nextEntries = new ArrayList<>();
        List<HumNpc> clashCandidates = new ArrayList<>();
        List<WorldPresenceProfile.Entry> clashProfiles = new ArrayList<>();

        for (Entity entity : level.getAllEntities()) {
            if (!(entity instanceof HumNpc npc) || !npc.isAlive()) continue;
            var prof = WorldPresenceProfile.resolve(npc);
            if (prof == null) continue;
            nextEntries.add(new Payloads.PresenceEntry(
                    npc.getUUID(), npc.characterId, prof.phaseId(), prof.tierRank(),
                    npc.getX(), npc.getY(), npc.getZ(),
                    prof.visualRadius(), prof.lawRadius(), prof.lawFlags(), now));
            if (prof.tierRank() >= 6) {
                clashCandidates.add(npc);
                clashProfiles.add(prof);
            }
        }

        List<Payloads.ClashPair> nextClashes = new ArrayList<>();
        for (int i = 0; i < clashCandidates.size(); i++) {
            HumNpc a = clashCandidates.get(i);
            var profA = clashProfiles.get(i);
            for (int j = i + 1; j < clashCandidates.size(); j++) {
                HumNpc b = clashCandidates.get(j);
                if (a.ally(b)) continue;
                double distSq = a.position().distanceToSqr(b.position());
                if (distSq > 128.0 * 128.0) continue;
                var profB = clashProfiles.get(j);
                double dist = Math.sqrt(distSq);
                Vec3 mid = a.position().lerp(b.position(), 0.5);
                Vec3 delta = b.position().subtract(a.position()).multiply(1, 0, 1);
                Vec3 bisect = delta.lengthSqr() > 1e-4 ? new Vec3(-delta.z, 0, delta.x).normalize() : new Vec3(0, 0, 1);
                float intensity = Mth.clamp((float) (1.0 - dist / 128.0), 0.18f, 1.0f);
                nextClashes.add(new Payloads.ClashPair(
                        a.getUUID(), b.getUUID(), mid.x, mid.y, mid.z,
                        (float) bisect.x, (float) bisect.z, profA.primaryRgb(), profB.primaryRgb(), intensity));
            }
        }

        boolean changed = !entriesMatch(st.entries, nextEntries) || !st.clashes.equals(nextClashes);
        st.entries = List.copyOf(nextEntries);
        st.clashes = List.copyOf(nextClashes);
        if (changed) st.dirty = true;
    }

    private static boolean entriesMatch(List<Payloads.PresenceEntry> a, List<Payloads.PresenceEntry> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            var ea = a.get(i);
            var eb = b.get(i);
            if (!ea.entityId().equals(eb.entityId()) || !ea.phase().equals(eb.phase())
                    || Math.abs(ea.x() - eb.x()) > 1.2 || Math.abs(ea.y() - eb.y()) > 1.2 || Math.abs(ea.z() - eb.z()) > 1.2) {
                return false;
            }
        }
        return true;
    }

    private static void applyWorldLaws(ServerLevel level, List<Payloads.PresenceEntry> entries, long now) {
        for (var entry : entries) {
            if (entry.lawFlags() == 0 || entry.tierRank() < 5) continue;
            Entity rawCaster = level.getEntity(entry.entityId());
            if (!(rawCaster instanceof HumNpc caster) || !caster.isAlive()) continue;

            int flags = entry.lawFlags();
            double radius = entry.lawRadius();
            Vec3 center = caster.position();

            if ((flags & WorldPresenceProfile.LAW_STRONG_GRAVITY) != 0 && now % 2 == 0) {
                AABB zone = new AABB(center, center).inflate(radius, 96.0, radius);
                for (var foe : level.getEntitiesOfClass(LivingEntity.class, zone,
                        e -> e != caster && isHostileOrNeutralFoe(caster, e) && !e.onGround())) {
                    if (foe.position().horizontalDistanceSqr() < 0) continue;
                    double d = foe.position().distanceTo(center);
                    if (d > radius) continue;
                    double falloff = 1.0 - Math.min(0.65, d / radius * 0.65);
                    Vec3 v = foe.getDeltaMovement();
                    if (v.y > -0.85) {
                        foe.setDeltaMovement(v.x * 0.90, Math.min(v.y - 0.10 * falloff, v.y - 0.05), v.z * 0.90);
                        foe.hurtMarked = true;
                        if (now % 4 == 0) {
                            level.sendParticles(ParticleTypes.WAX_ON, foe.getX(), foe.getY() + 0.8, foe.getZ(),
                                    4, 0.35, 0.5, 0.35, 0.02);
                        }
                    }
                }
                for (var pr : level.getEntitiesOfClass(Projectile.class, zone, p -> isExternalProjectile(caster, p))) {
                    Vec3 v = pr.getDeltaMovement();
                    pr.setDeltaMovement(v.x * 0.96, v.y - 0.055, v.z * 0.96);
                    pr.hasImpulse = true;
                }
            }

            if ((flags & WorldPresenceProfile.LAW_FREEZE_UNDEAD) != 0 && now % 5 == 0) {
                double r = Math.min(radius, 96.0);
                AABB zone = new AABB(center, center).inflate(r, 48.0, r);
                for (var mob : level.getEntitiesOfClass(Mob.class, zone,
                        m -> m.isAlive() && m.getType().is(EntityTypeTags.UNDEAD) && !caster.ally(m))) {
                    mob.setTarget(null);
                    mob.setDeltaMovement(0.0, Math.min(0.0, mob.getDeltaMovement().y), 0.0);
                    mob.hurtMarked = true;
                    mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 25, 5, true, false), caster);
                    level.sendParticles(ParticleTypes.SNOWFLAKE, mob.getX(), mob.getY() + 0.9, mob.getZ(),
                            6, 0.45, 0.5, 0.45, 0.01);
                    level.sendParticles(ParticleTypes.END_ROD, mob.getX(), mob.getY() + 1.1, mob.getZ(),
                            2, 0.35, 0.4, 0.35, 0.01);
                }
            }

            if ((flags & WorldPresenceProfile.LAW_FIFTY_FIFTY_DRIFT) != 0 && now % 4 == 0) {
                double r = Math.min(radius, 96.0);
                AABB zone = new AABB(center, center).inflate(r, 48.0, r);
                for (var pr : level.getEntitiesOfClass(Projectile.class, zone, p -> isExternalProjectile(caster, p))) {
                    int sign = ((pr.getId() + (int) (now / 4)) & 1) == 0 ? 1 : -1;
                    Vec3 v = pr.getDeltaMovement();
                    Vec3 side = new Vec3(-v.z, 0, v.x);
                    if (side.lengthSqr() > 1e-6) {
                        pr.setDeltaMovement(v.add(side.normalize().scale(0.032 * sign)));
                        pr.hasImpulse = true;
                    }
                }
            }

            if ((flags & WorldPresenceProfile.LAW_PROJECTILE_SLOW) != 0 && now % 2 == 0) {
                double r = Math.min(radius, 48.0);
                AABB zone = new AABB(center, center).inflate(r, 32.0, r);
                for (var pr : level.getEntitiesOfClass(Projectile.class, zone, p -> isExternalProjectile(caster, p))) {
                    if (pr.getTags().contains("BioHumConceptual")) continue;
                    Vec3 v = pr.getDeltaMovement();
                    if (v.lengthSqr() > 0.04) {
                        pr.setDeltaMovement(v.scale(0.84));
                        pr.hasImpulse = true;
                        if (now % 4 == 0) {
                            level.sendParticles(ParticleTypes.ENCHANT, pr.getX(), pr.getY(), pr.getZ(),
                                    3, 0.15, 0.15, 0.15, 0.02);
                        }
                    }
                }
            }

            if ((flags & WorldPresenceProfile.LAW_AIM_DISRUPT) != 0 && now % 3 == 0) {
                double r = Math.min(radius, 64.0);
                AABB zone = new AABB(center, center).inflate(r, 32.0, r);
                for (var pr : level.getEntitiesOfClass(Projectile.class, zone, p -> isExternalProjectile(caster, p))) {
                    Vec3 v = pr.getDeltaMovement();
                    double angle = (pr.getId() * 1.7 + now * 0.45);
                    pr.setDeltaMovement(v.add(Math.cos(angle) * 0.025, 0.0, Math.sin(angle) * 0.025));
                    pr.hasImpulse = true;
                }
            }

            if ((flags & WorldPresenceProfile.LAW_CALM_AGGRESSION) != 0 && now % 10 == 0) {
                double r = Math.min(radius, 80.0);
                AABB zone = new AABB(center, center).inflate(r, 32.0, r);
                for (var monster : level.getEntitiesOfClass(Monster.class, zone, Entity::isAlive)) {
                    monster.setTarget(null);
                    monster.setLastHurtByMob(null);
                    level.sendParticles(ParticleTypes.END_ROD, monster.getX(), monster.getY() + 1.2, monster.getZ(),
                            2, 0.3, 0.3, 0.3, 0.01);
                }
            }

            if ((flags & WorldPresenceProfile.LAW_ANIMAL_PLAYFUL_HOP) != 0 && now % 20 == 0) {
                double r = Math.min(radius, 48.0);
                AABB zone = new AABB(center, center).inflate(r, 16.0, r);
                for (var animal : level.getEntitiesOfClass(Animal.class, zone, a -> a.isAlive() && a.onGround())) {
                    if (((animal.getId() + now / 20) & 3) == 0) {
                        Vec3 v = animal.getDeltaMovement();
                        animal.setDeltaMovement(v.x, 0.28, v.z);
                        animal.hurtMarked = true;
                        level.sendParticles(ParticleTypes.NOTE, animal.getX(), animal.getY() + 1.1, animal.getZ(),
                                1, 0.2, 0.2, 0.2, 0.0);
                    }
                }
            }

            if ((flags & WorldPresenceProfile.LAW_ASH_INTIMIDATE) != 0 && now % 10 == 0) {
                double r = Math.min(radius, 64.0);
                AABB zone = new AABB(center, center).inflate(r, 24.0, r);
                for (var monster : level.getEntitiesOfClass(Monster.class, zone,
                        m -> m.isAlive() && m.getMaxHealth() <= 35f)) {
                    monster.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 25, 0, true, false), caster);
                }
            }

            if ((flags & WorldPresenceProfile.LAW_DEBRIS_LEVITATE) != 0 && now % 4 == 0) {
                double r = Math.min(radius, 32.0);
                AABB zone = new AABB(center, center).inflate(r, 16.0, r);
                for (var item : level.getEntitiesOfClass(ItemEntity.class, zone, Entity::isAlive)) {
                    Vec3 v = item.getDeltaMovement();
                    if (v.y < 0.12) {
                        item.setDeltaMovement(v.x * 0.95, Math.min(0.12, v.y + 0.032), v.z * 0.95);
                        item.hasImpulse = true;
                    }
                }
            }
        }
    }

    private static boolean isHostileOrNeutralFoe(HumNpc caster, LivingEntity entity) {
        if (!entity.isAlive() || caster.ally(entity)) return false;
        if (entity instanceof Player p && (p.isCreative() || p.isSpectator())) return false;
        return true;
    }

    private static boolean isExternalProjectile(HumNpc caster, Projectile p) {
        if (!p.isAlive() || p.onGround()) return false;
        Entity owner = p.getOwner();
        return owner != caster && (owner == null || !caster.ally(owner));
    }

    public static float windupMultiplier(ServerLevel level, HumNpc caster) {
        if (PresentationConfig.worldPresenceMode() != PresentationConfig.WorldPresenceMode.FULL) return 1.0f;
        var st = STATES.get(level);
        if (st == null || st.entries.isEmpty()) return 1.0f;
        for (var entry : st.entries) {
            if ((entry.lawFlags() & WorldPresenceProfile.LAW_WINDUP_SLOW) == 0) continue;
            if (entry.entityId().equals(caster.getUUID())) continue;
            if (level.getEntity(entry.entityId()) instanceof HumNpc owner && owner.isAlive() && !owner.ally(caster)) {
                double distSq = caster.position().distanceToSqr(entry.x(), entry.y(), entry.z());
                if (distSq <= entry.lawRadius() * (double) entry.lawRadius()) {
                    return 1.15f;
                }
            }
        }
        return 1.0f;
    }

    public static boolean isSpawnSuppressed(ServerLevel level, Vec3 pos) {
        if (PresentationConfig.worldPresenceMode() != PresentationConfig.WorldPresenceMode.FULL) return false;
        var st = STATES.get(level);
        if (st == null || st.entries.isEmpty()) return false;
        for (var entry : st.entries) {
            if ((entry.lawFlags() & WorldPresenceProfile.LAW_SUPPRESS_HOSTILE_SPAWN) == 0) continue;
            double dx = pos.x - entry.x();
            double dz = pos.z - entry.z();
            double r = entry.lawRadius();
            if (dx * dx + dz * dz <= r * r) return true;
        }
        return false;
    }

    public static boolean isAimDisrupted(ServerLevel level, LivingEntity actor) {
        if (PresentationConfig.worldPresenceMode() != PresentationConfig.WorldPresenceMode.FULL) return false;
        var st = STATES.get(level);
        if (st == null || st.entries.isEmpty()) return false;
        for (var entry : st.entries) {
            if ((entry.lawFlags() & WorldPresenceProfile.LAW_AIM_DISRUPT) == 0) continue;
            if (entry.entityId().equals(actor.getUUID())) continue;
            if (actor.position().distanceToSqr(entry.x(), entry.y(), entry.z()) <= 64.0 * 64.0) {
                return true;
            }
        }
        return false;
    }

    public static List<Payloads.PresenceEntry> activeEntries(ServerLevel level) {
        var st = STATES.get(level);
        return st == null ? List.of() : st.entries;
    }

    public static List<Payloads.ClashPair> activeClashes(ServerLevel level) {
        var st = STATES.get(level);
        return st == null ? List.of() : st.clashes;
    }

    public static void emitAftermathScar(ServerLevel level, String kind, Vec3 center, Vec3 axis,
                                        float radius, int duration, int primaryRgb, int accentRgb) {
        if (PresentationConfig.worldPresenceMode() == PresentationConfig.WorldPresenceMode.OFF) return;
        Vec3 safeAxis = axis.lengthSqr() > 1e-6 ? axis.normalize() : new Vec3(0, 1, 0);
        Payloads.broadcastScar(level, new Payloads.AftermathScar(
                UUID.randomUUID(), kind, center, safeAxis, radius,
                level.getGameTime(), duration, primaryRgb, accentRgb));
    }

    static void onSkillCue(ServerLevel level, UUID actor, String skillId, long started,
                           Payloads.Cue cue, Vec3 from, Vec3 to, float size, int tier) {
        if (tier < 5 || (cue != Payloads.Cue.IMPACT && cue != Payloads.Cue.FIELD)) return;
        if (PresentationConfig.worldPresenceMode() == PresentationConfig.WorldPresenceMode.OFF) return;
        if (size < 2.2f && !isGrandScarSkill(skillId)) return;

        var st = state(level);
        long now = level.getGameTime();
        Long last = st.lastScarTick.get(actor);
        if (last != null && now - last < 18L) return;
        st.lastScarTick.put(actor, now);

        Entity raw = level.getEntity(actor);
        WorldPresenceProfile.Entry prof = raw instanceof HumNpc npc ? WorldPresenceProfile.resolve(npc) : null;
        int primary = prof != null ? prof.primaryRgb() : 0xc8b6ff;
        int accent = prof != null ? prof.accentRgb() : 0xfff0b3;
        String kind = scarKindFor(skillId, raw instanceof HumNpc n ? n.characterId : "");
        float radius = Math.clamp(Math.max(4.5f, size * 1.45f), 4.5f, 18.0f);
        int duration = tier >= 7 ? 220 : tier == 6 ? 180 : 140;
        Vec3 axis = to.subtract(from).lengthSqr() > 0.25 ? to.subtract(from).normalize() : new Vec3(0, 1, 0);
        emitAftermathScar(level, kind, to, axis, radius, duration, primary, accent);
    }

    private static boolean isGrandScarSkill(String skill) {
        return switch (skill) {
            case "gungnir", "othinus_black_moon", "othinus_sky_crossbow", "comet_mudra_crash",
                 "tectonic_clap_convergence", "inverted_styx_deluge", "five_thunder_sky_pillar",
                 "qiankun_furnace_dome", "holy_right", "holy_right_cleave_sky", "bethlehem_star",
                 "magick_flaming_sword", "coronzon_manifest", "adikalika", "seven_walled_tomb",
                 "planetary_orbit_crush", "alice_door_bridge", "wonderland_corridor",
                 "horus_aeon_refraction", "aiwass_manifest", "dragon_strike", "white_wings",
                 "white_wing_halo_lance", "norse_throne" -> true;
            default -> false;
        };
    }

    private static String scarKindFor(String skill, String actor) {
        if ("high_priest".equals(actor) || skill.contains("mudra") || skill.contains("dharma") || skill.contains("tectonic")) {
            return "dharma_fissure";
        }
        if ("nephthys".equals(actor) || skill.contains("styx") || skill.contains("coffin")) {
            return "styx_ripple";
        }
        if ("crc".equals(actor) || skill.contains("tomb") || skill.contains("planetary") || skill.contains("prism")) {
            return "prism_shards";
        }
        if ("alice".equals(actor) || skill.contains("alice") || skill.contains("wonderland")) {
            return "portal_shimmer";
        }
        if ("othinus".equals(actor) || "laura_coronzon".equals(actor) || "aiwass".equals(actor) || "ollerus".equals(actor)) {
            return "void_seam";
        }
        return "scorch_track";
    }

    private WorldPresenceManager() {}
}
