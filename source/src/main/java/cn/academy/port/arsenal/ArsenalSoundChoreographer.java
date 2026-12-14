package cn.academy.port.arsenal;

import cn.academy.port.arsenal.item.ArsenalGeoItem;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * Server-authoritative tick-accurate multi-stage audio choreographer for:
 * 1. Kamen Rider Zero-One (Rising Hopper) 26-tick Henshin & De-Henshin sequences (synchronized 1:1 with
 *    ZeroOneMorphRenderer's 3-bounce 3D Mechanical Hopper spiral orbit and per-bone staggered armor snap-on).
 * 2. Kamen Rider Zero-One 22-tick RISING IMPACT airborne 46-deg Rider Kick (continuous dive hitbox sweep +
 *    frame-locked charge -> helical plasma drill vortex -> crest pierce & dual-stage explosion impact).
 * 3. Legendary Science / Magic / Phase-999 multi-stage melee slashes, empty-air swings, charges, and heavy discharges.
 */
public final class ArsenalSoundChoreographer {
    private enum Anchor {
        PLAYER_CENTER,
        PLAYER_EYE,
        PLAYER_OVERHEAD,
        HOPPER_ORBIT,
        WORLD_FIXED
    }

    private record ScheduledCue(
            long triggerTick,
            String group,
            Anchor anchor,
            float hopperAge,
            Vec3 worldPos,
            DeferredHolder<SoundEvent, SoundEvent> sound,
            float volume,
            float pitch
    ) {}

    private static final class RiderKickSession {
        final long startTick;
        final ArsenalSpec spec;
        final Set<UUID> hitTargets = new HashSet<>();
        boolean climaxFired = false;

        RiderKickSession(long startTick, ArsenalSpec spec, Set<UUID> initialHits) {
            this.startTick = startTick;
            this.spec = spec;
            if (initialHits != null) {
                this.hitTargets.addAll(initialHits);
            }
        }
    }

    private static final Map<UUID, List<ScheduledCue>> PLAYER_CUES = new ConcurrentHashMap<>();
    private static final Map<UUID, RiderKickSession> ACTIVE_KICKS = new ConcurrentHashMap<>();

    private ArsenalSoundChoreographer() {}

    public static void clearPlayer(UUID playerId) {
        if (playerId == null) return;
        PLAYER_CUES.remove(playerId);
        ACTIVE_KICKS.remove(playerId);
    }

    public static void clearAll() {
        PLAYER_CUES.clear();
        ACTIVE_KICKS.clear();
    }

    private static void cancelGroup(UUID playerId, String group) {
        List<ScheduledCue> list = PLAYER_CUES.get(playerId);
        if (list != null) {
            list.removeIf(c -> group.equals(c.group()));
        }
    }

    private static void enqueue(Player player, ScheduledCue cue) {
        PLAYER_CUES.computeIfAbsent(player.getUUID(), k -> new ArrayList<>()).add(cue);
    }

    public static void schedulePlayerCue(ServerLevel sl, Player player, int delayTicks, String group,
                                         DeferredHolder<SoundEvent, SoundEvent> sound, float vol, float pitch) {
        if (delayTicks <= 0) {
            ArsenalSounds.playOn(sl, player, sound, vol, pitch);
            return;
        }
        enqueue(player, new ScheduledCue(sl.getGameTime() + delayTicks, group, Anchor.PLAYER_CENTER,
                0f, Vec3.ZERO, sound, vol, pitch));
    }

    public static void scheduleWorldCue(ServerLevel sl, Player owner, int delayTicks, String group, Vec3 pos,
                                        DeferredHolder<SoundEvent, SoundEvent> sound, float vol, float pitch) {
        if (delayTicks <= 0) {
            ArsenalSounds.playAt(sl, pos, sound, vol, pitch);
            return;
        }
        enqueue(owner, new ScheduledCue(sl.getGameTime() + delayTicks, group, Anchor.WORLD_FIXED,
                0f, pos, sound, vol, pitch));
    }

    /** Ticked every server tick from ArsenalCombatEvents.onPlayerTick(PlayerTickEvent.Post). */
    public static void tickPlayer(ServerLevel sl, Player player) {
        long now = sl.getGameTime();
        UUID uid = player.getUUID();

        // 1. Process scheduled multi-stage audio cues
        List<ScheduledCue> cues = PLAYER_CUES.get(uid);
        if (cues != null && !cues.isEmpty()) {
            boolean zeroOneActive = player.getPersistentData().getBoolean("ArsenalZeroOneActive");
            Iterator<ScheduledCue> it = cues.iterator();
            while (it.hasNext()) {
                ScheduledCue c = it.next();
                if (!zeroOneActive && ("zeroone_henshin".equals(c.group()) || "zeroone_kick".equals(c.group()))) {
                    it.remove();
                    continue;
                }
                if (now >= c.triggerTick()) {
                    Vec3 pos = switch (c.anchor()) {
                        case PLAYER_CENTER -> player.position().add(0.0, player.getBbHeight() * 0.5, 0.0);
                        case PLAYER_EYE -> player.getEyePosition();
                        case PLAYER_OVERHEAD -> player.position().add(0.0, 2.35, 0.0);
                        case HOPPER_ORBIT -> computeHopperWorldPos(player, c.hopperAge());
                        case WORLD_FIXED -> c.worldPos();
                    };
                    ArsenalSounds.playAt(sl, pos, c.sound(), c.volume(), c.pitch());
                    it.remove();
                }
            }
            if (cues.isEmpty()) {
                PLAYER_CUES.remove(uid);
            }
        }

        // 2. Process active RISING IMPACT airborne dive hitbox & dynamic impact climax
        RiderKickSession kick = ACTIVE_KICKS.get(uid);
        if (kick != null) {
            long age = now - kick.startTick;
            if (!player.isAlive() || !player.getPersistentData().getBoolean("ArsenalZeroOneActive") || age > 18L) {
                ACTIVE_KICKS.remove(uid);
                return;
            }
            player.fallDistance = 0.0f;
            if (age <= 15L) {
                Vec3 vel = player.getDeltaMovement();
                AABB sweep = player.getBoundingBox().inflate(1.85).expandTowards(vel.scale(1.45));
                Vec3 firstImpactPos = null;
                for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, sweep,
                        e -> e != player && e.isAlive() && !e.isAlliedTo(player) && !kick.hitTargets.contains(e.getUUID()))) {
                    kick.hitTargets.add(foe.getUUID());
                    float dmg = ArsenalBalanceCap.clampDamage(kick.spec.tier(), kick.spec.baseDamage(), player, foe);
                    foe.invulnerableTime = 0;
                    foe.igniteForSeconds(4);
                    foe.hurt(sl.damageSources().playerAttack(player), dmg);
                    ArsenalPayloads.broadcastVfx(sl, "SHOCKWAVE_RING", foe.position(),
                            foe.position().add(0, 0.45, 0), 3.2f, 20, 0xD8F624, 0xFF2838);
                    if (firstImpactPos == null) {
                        firstImpactPos = foe.position().add(0, 0.6, 0);
                    }
                }
                if (!kick.climaxFired) {
                    if (firstImpactPos != null) {
                        triggerKickImpactClimax(sl, player, kick, firstImpactPos);
                    } else if (age == 11L || (age >= 5L && player.onGround())) {
                        Vec3 burstAt = player.position().add(player.getLookAngle().scale(1.4)).add(0, 0.55, 0);
                        triggerKickImpactClimax(sl, player, kick, burstAt);
                    }
                }
            }
        }
    }

    /** Matches ZeroOneMorphRenderer.renderMechanicalRisingHopper 3D orbit coordinates in world space. */
    private static Vec3 computeHopperWorldPos(Player player, float age) {
        double orbitAng;
        double rad;
        double y;
        if (age < 16.5f) {
            float hopPhase = age / 5.5f;
            float sub = hopPhase - Mth.floor(hopPhase);
            float legSpring = Mth.sin(sub * (float) Math.PI);
            orbitAng = age * 0.42;
            rad = Mth.lerp(age / 16.5f, 1.85f, 0.95f);
            y = 0.25 + legSpring * 1.35 + (age / 16.5f) * 0.55;
        } else {
            float p = Mth.clamp((age - 16.5f) / 5.0f, 0.0f, 1.0f);
            orbitAng = 16.5 * 0.42 * (1.0 - p);
            rad = Mth.lerp(p, 0.95f, 0.25f);
            y = Mth.lerp(p, 1.45f, 1.25f);
        }
        double lx = Math.sin(orbitAng) * rad;
        double lz = -Math.cos(orbitAng) * rad;
        float yawRad = (180.0f - player.getYRot()) * Mth.DEG_TO_RAD;
        double cos = Math.cos(yawRad);
        double sin = Math.sin(yawRad);
        double wx = lx * cos + lz * sin;
        double wz = -lx * sin + lz * cos;
        return new Vec3(player.getX() + wx, player.getY() + y, player.getZ() + wz);
    }

    // ==================== 1. KAMEN RIDER 01 RISING HOPPER HENSHIN (0..26 TICKS) ====================
    public static void scheduleZeroOneHenshin(ServerLevel sl, Player player) {
        long now = sl.getGameTime();
        UUID uid = player.getUUID();
        cancelGroup(uid, "zeroone_henshin");
        cancelGroup(uid, "zeroone_dehenshin");

        // t=0: Progrise Key magnetic Authorize scan + E5..G#6 cyber arpeggio + titanium hinge flip-open
        ArsenalSounds.playOn(sl, player, ArsenalSounds.ZEROONE_AUTHORIZE, 1.00f, 1.00f);

        // t=2: Mechanical Rising Hopper Bounce #1 launch (spatial 3D orbit)
        enqueue(player, new ScheduledCue(now + 2, "zeroone_henshin", Anchor.HOPPER_ORBIT, 2.0f, Vec3.ZERO,
                ArsenalSounds.ZEROONE_HOPPER_LEAP, 0.84f, 0.95f));

        // t=3: Satellite Zea overhead iris aperture & holographic matrix projection (matches `body` start at 3.0t)
        enqueue(player, new ScheduledCue(now + 3, "zeroone_henshin", Anchor.PLAYER_OVERHEAD, 0f, Vec3.ZERO,
                ArsenalSounds.ZEROONE_ZEA_MATRIX, 0.92f, 1.00f));

        // t=6: Chest armor (`body`, 3.0..9.5t) locks onto torso + Hopper Bounce #2 ricochet (5.5t)
        enqueue(player, new ScheduledCue(now + 6, "zeroone_henshin", Anchor.PLAYER_CENTER, 0f, Vec3.ZERO,
                ArsenalSounds.ZEROONE_ARMOR_SNAP, 0.80f, 0.92f));
        enqueue(player, new ScheduledCue(now + 6, "zeroone_henshin", Anchor.HOPPER_ORBIT, 6.2f, Vec3.ZERO,
                ArsenalSounds.ZEROONE_HOPPER_LEAP, 0.86f, 1.05f));

        // t=10: Leg greaves (`rightLeg` 7.5..14.0t, `leftLeg` 8.5..15.0t) pneumatic clamp-lock
        enqueue(player, new ScheduledCue(now + 10, "zeroone_henshin", Anchor.PLAYER_CENTER, 0f, Vec3.ZERO,
                ArsenalSounds.ZEROONE_ARMOR_SNAP, 0.85f, 1.04f));

        // t=12: Hopper Bounce #3 tightening spiral leap (11.5t)
        enqueue(player, new ScheduledCue(now + 12, "zeroone_henshin", Anchor.HOPPER_ORBIT, 12.0f, Vec3.ZERO,
                ArsenalSounds.ZEROONE_HOPPER_LEAP, 0.90f, 1.14f));

        // t=15: Forearm gauntlets (`rightArm` 12.0..18.5t, `leftArm` 13.0..19.5t) carbon-lime lock
        enqueue(player, new ScheduledCue(now + 15, "zeroone_henshin", Anchor.PLAYER_CENTER, 0f, Vec3.ZERO,
                ArsenalSounds.ZEROONE_ARMOR_SNAP, 0.88f, 1.16f));

        // t=17: Hopper final chest vault (16.5..21.5t) before splitting into breastplate & visor
        enqueue(player, new ScheduledCue(now + 17, "zeroone_henshin", Anchor.HOPPER_ORBIT, 17.0f, Vec3.ZERO,
                ArsenalSounds.ZEROONE_HOPPER_LEAP, 0.94f, 1.24f));

        // t=19: Rising Hopper helmet & crimson compound-eye visor snap-lock (`head` 16.5..23.5t, skin handoff 19.0t)
        enqueue(player, new ScheduledCue(now + 19, "zeroone_henshin", Anchor.PLAYER_EYE, 0f, Vec3.ZERO,
                ArsenalSounds.ZEROONE_ARMOR_SNAP, 0.96f, 1.28f));

        // t=23: Full Rising Hopper suit lock-in Tokusatsu fanfare burst ("A jump to the sky turns to a Rider Kick!")
        enqueue(player, new ScheduledCue(now + 23, "zeroone_henshin", Anchor.PLAYER_CENTER, 0f, Vec3.ZERO,
                ArsenalSounds.ZEROONE_HENSHIN_BURST, 1.08f, 1.00f));
    }

    public static void scheduleZeroOneDeactivate(ServerLevel sl, Player player) {
        UUID uid = player.getUUID();
        cancelGroup(uid, "zeroone_henshin");
        cancelGroup(uid, "zeroone_kick");
        ACTIVE_KICKS.remove(uid);

        ArsenalSounds.playOn(sl, player, ArsenalSounds.ZEROONE_DEHENSHIN, 0.92f, 1.00f);
        schedulePlayerCue(sl, player, 5, "zeroone_dehenshin", ArsenalSounds.ZEROONE_ARMOR_SNAP, 0.55f, 0.76f);
    }

    // ==================== 2. KAMEN RIDER 01 RISING IMPACT RIDER KICK (0..22 TICKS) ====================
    public static void scheduleRiderKick(ServerLevel sl, Player player, ArsenalSpec spec, Set<UUID> initialHits) {
        long now = sl.getGameTime();
        UUID uid = player.getUUID();
        cancelGroup(uid, "zeroone_kick");

        // Stage 1 (t=0): Belt slap trigger + high-RPM Progrise turbine charge + cyber-hopper leap boost
        ArsenalSounds.playOn(sl, player, ArsenalSounds.ZEROONE_KICK_CHARGE, 1.02f, 1.00f);
        ArsenalSounds.playOn(sl, player, ArsenalSounds.ZEROONE_HOPPER_LEAP, 0.82f, 1.15f);

        // Stage 2 (t=4, t=8): Helical hopper bio-electric plasma drill vortex around extended right kicking leg
        schedulePlayerCue(sl, player, 4, "zeroone_kick", ArsenalSounds.ZEROONE_KICK_VORTEX, 0.86f, 1.02f);
        schedulePlayerCue(sl, player, 8, "zeroone_kick", ArsenalSounds.ZEROONE_KICK_VORTEX, 0.92f, 1.16f);

        RiderKickSession session = new RiderKickSession(now, spec, initialHits);
        ACTIVE_KICKS.put(uid, session);

        // If an enemy was already point-blank at t=0, schedule the crest pierce & dual-stage explosion right as the 46-deg kick pose locks (t=3)!
        if (initialHits != null && !initialHits.isEmpty()) {
            session.climaxFired = true;
            Vec3 impactPos = player.position().add(player.getLookAngle().scale(1.8)).add(0, 0.8, 0);
            scheduleWorldCue(sl, player, 3, "zeroone_kick", impactPos, ArsenalSounds.ZEROONE_RISING_IMPACT, 1.15f, 1.00f);
            schedulePlayerCue(sl, player, 9, "zeroone_kick", ArsenalSounds.RAILGUN_LORENTZ_FIRE, 0.48f, 0.76f);
            schedulePlayerCue(sl, player, 14, "zeroone_kick", ArsenalSounds.ZEROONE_ARMOR_SNAP, 0.72f, 0.88f);
        }
    }

    private static void triggerKickImpactClimax(ServerLevel sl, Player player, RiderKickSession session, Vec3 impactPos) {
        session.climaxFired = true;
        // Stage 3: Tokusatsu RISING IMPACT cyber-crest pierce + sub-bass detonation
        ArsenalSounds.playAt(sl, impactPos, ArsenalSounds.ZEROONE_RISING_IMPACT, 1.15f, 1.00f);
        // Stage 4 (+5t & +10t): Dual-explosion thunder aftershock & hydraulic landing brace
        scheduleWorldCue(sl, player, 5, "zeroone_kick", impactPos, ArsenalSounds.RAILGUN_LORENTZ_FIRE, 0.48f, 0.76f);
        schedulePlayerCue(sl, player, 9, "zeroone_kick", ArsenalSounds.ZEROONE_ARMOR_SNAP, 0.72f, 0.88f);
    }

    // ==================== 3. LEGENDARY WEAPONS: LEFT-CLICK SWING, MELEE HIT & ACTIVE FIRE ====================

    /** Called from ArsenalGeoItem.onEntitySwing when swinging a melee weapon (throttled against mining spam). */
    public static void onWeaponSwing(ServerLevel sl, LivingEntity entity, ItemStack stack, ArsenalSpec spec) {
        long now = sl.getGameTime();
        long last = entity.getPersistentData().getLong("ArsenalLastSwingSfxTick");
        if (now - last < 5L) return;
        entity.getPersistentData().putLong("ArsenalLastSwingSfxTick", now);

        float jitter = 0.97f + sl.random.nextFloat() * 0.06f;
        switch (spec.id()) {
            case "lightsaber" -> {
                CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
                boolean ignited = cd == null || !cd.copyTag().contains("ArsenalIgnited") || cd.copyTag().getBoolean("ArsenalIgnited");
                if (ignited) {
                    int mode = ArsenalGeoItem.getMode(stack, 4);
                    float modePitch = switch (mode) { case 1 -> 1.06f; case 2 -> 0.90f; case 3 -> 0.96f; default -> 1.00f; };
                    ArsenalSounds.playOn(sl, entity, ArsenalSounds.LIGHTSABER_SWING, 0.82f, modePitch * jitter);
                }
            }
            case "excalibur" -> ArsenalSounds.playOn(sl, entity, ArsenalSounds.HOLY_BLADE_SLASH, 0.78f, 1.04f * jitter);
            case "master_sword" -> ArsenalSounds.playOn(sl, entity, ArsenalSounds.HOLY_BLADE_SLASH, 0.74f, 1.14f * jitter);
            case "ascalon_sword" -> ArsenalSounds.playOn(sl, entity, ArsenalSounds.HOLY_BLADE_SLASH, 0.84f, 0.78f * jitter);
            case "dark_moon_gs" -> ArsenalSounds.playOn(sl, entity, ArsenalSounds.HOLY_BLADE_SLASH, 0.80f, 0.84f * jitter);
            case "phase_cleaver" -> ArsenalSounds.playOn(sl, entity, ArsenalSounds.HOLY_BLADE_SLASH, 0.82f, 0.74f * jitter);
            case "hf_katana" -> ArsenalSounds.playOn(sl, entity, ArsenalSounds.CYBER_KATANA_SLASH, 0.78f, 1.24f * jitter);
            case "shichiten_blade" -> ArsenalSounds.playOn(sl, entity, ArsenalSounds.CYBER_KATANA_SLASH, 0.78f, 1.16f * jitter);
            case "zanpakuto" -> ArsenalSounds.playOn(sl, entity, ArsenalSounds.CYBER_KATANA_SLASH, 0.78f, 0.98f * jitter);
            case "rebellion_sword" -> ArsenalSounds.playOn(sl, entity, ArsenalSounds.CYBER_KATANA_SLASH, 0.80f, 0.84f * jitter);
            case "chaos_blades" -> ArsenalSounds.playOn(sl, entity, ArsenalSounds.CYBER_KATANA_SLASH, 0.76f, 1.06f * jitter);
            case "psi_blades" -> ArsenalSounds.playOn(sl, entity, ArsenalSounds.CYBER_KATANA_SLASH, 0.74f, 1.36f * jitter);
            case "hiraishin_kunai", "gale_sickle" -> ArsenalSounds.playOn(sl, entity, ArsenalSounds.CYBER_KATANA_SLASH, 0.68f, 1.32f * jitter);
            case "mjolnir" -> ArsenalSounds.playOn(sl, entity, ArsenalSounds.HOLY_BLADE_SLASH, 0.76f, 0.70f * jitter);
            case "kihara_gauntlet" -> ArsenalSounds.playOn(sl, entity, ArsenalSounds.ZEROONE_ARMOR_SNAP, 0.65f, 0.88f * jitter);
            case "arc_baton" -> ArsenalSounds.playOn(sl, entity, ArsenalSounds.PULSE_HELIX_FIRE, 0.55f, 1.42f * jitter);
            default -> {}
        }
    }

    /** Multi-stage Excalibur 40m Promised Victory Torrent (0..34 ticks). */
    public static void scheduleExcaliburTorrent(ServerLevel sl, Player player, Vec3 start, Vec3 look) {
        // t=0: Wind King invisible-air seal decompression + golden hilt chime
        ArsenalSounds.playOn(sl, player, ArsenalSounds.HOLY_BLADE_SLASH, 1.00f, 1.18f);
        ArsenalSounds.playOn(sl, player, ArsenalSounds.BABYLON_GATE_CHIME, 0.85f, 1.22f);
        // t=3: Main solar torrent roar erupting forward
        scheduleWorldCue(sl, player, 3, "excalibur", start.add(look.scale(3.0)), ArsenalSounds.EXCALIBUR_TORRENT, 1.18f, 1.00f);
        // t=11 & t=21: Traveling golden mana pillar resonance downrange (14m & 26m)
        scheduleWorldCue(sl, player, 11, "excalibur", start.add(look.scale(14.0)), ArsenalSounds.EXCALIBUR_TORRENT, 0.75f, 1.16f);
        scheduleWorldCue(sl, player, 21, "excalibur", start.add(look.scale(26.0)), ArsenalSounds.EXCALIBUR_TORRENT, 0.62f, 1.28f);
        // t=34: Sacred cathedral harmonic shimmer fade
        schedulePlayerCue(sl, player, 34, "excalibur", ArsenalSounds.BABYLON_GATE_CHIME, 0.65f, 0.92f);
    }

    /** Multi-stage Level-5 Arcade Coin Railgun (0..13 ticks): Coin Flick -> Lorentz Crack -> Mach Cone Boom -> Cooling Hiss. */
    public static void scheduleFiveOverRailgun(ServerLevel sl, Player player, Vec3 start, Vec3 look) {
        // t=0: Crisp silver arcade coin thumb-flick
        ArsenalSounds.playOn(sl, player, ArsenalSounds.RAILGUN_COIN_FLICK, 0.96f, 1.05f);
        // t=2: Coin meets Lorentz rails -> electromagnetic snap & Mach-7 N-wave sonic crack!
        scheduleWorldCue(sl, player, 2, "railgun", start.add(look.scale(1.2)), ArsenalSounds.RAILGUN_LORENTZ_FIRE, 1.15f, 1.00f);
        // t=6: Downrange triple Mach shock-cone thunderous roll
        scheduleWorldCue(sl, player, 6, "railgun", start.add(look.scale(14.0)), ArsenalSounds.RAILGUN_LORENTZ_FIRE, 0.80f, 0.82f);
        // t=12: Barrel static ozone discharge & capacitor recharge hum
        schedulePlayerCue(sl, player, 12, "railgun", ArsenalSounds.ZEROONE_ZEA_MATRIX, 0.48f, 1.62f);
    }

    /** Multi-stage Anti-Art Attachment (A.A.A.) Heavy Railgun + 4-Pod Ripple Missile Salvo (0..10 ticks). */
    public static void scheduleAaaHeavySalvo(ServerLevel sl, Player player, Vec3 start, Vec3 look) {
        ArsenalSounds.playOn(sl, player, ArsenalSounds.ZEROONE_ARMOR_SNAP, 0.95f, 0.82f);
        scheduleFiveOverRailgun(sl, player, start, look);
        for (int i = 0; i < 4; i++) {
            schedulePlayerCue(sl, player, 3 + i * 2, "aaa_salvo",
                    ArsenalSounds.PULSE_HELIX_FIRE, 0.74f, 0.96f + i * 0.08f);
        }
    }

    /** Multi-stage Gate of Babylon 14-Portal Manifestation (t=0..4; individual blades fire at t=3..16 in ArsenalProjectileEntity). */
    public static void scheduleBabylonPortalArray(ServerLevel sl, Player player, Vec3 backArrayCenter) {
        ArsenalSounds.playAt(sl, backArrayCenter, ArsenalSounds.BABYLON_GATE_CHIME, 1.00f, 0.95f);
        scheduleWorldCue(sl, player, 2, "babylon", backArrayCenter, ArsenalSounds.BABYLON_GATE_CHIME, 0.82f, 1.24f);
        scheduleWorldCue(sl, player, 5, "babylon", backArrayCenter, ArsenalSounds.BABYLON_GATE_CHIME, 0.65f, 1.48f);
    }

    /** Multi-stage Chronos Time-Stop Pocket Watch (0..70 ticks): Escapement Gear Ticks -> Bass Freeze -> Wind-Up -> Resume Chime. */
    public static void scheduleTimeStopWatch(ServerLevel sl, Player player) {
        Vec3 center = player.position().add(0, 1.1, 0);
        // t=0, 1, 2, 4: Decelerating brass escapement gear ticks
        int[] tickDelays = {0, 1, 2, 4};
        float[] tickPitches = {1.68f, 1.44f, 1.18f, 0.90f};
        for (int i = 0; i < tickDelays.length; i++) {
            scheduleWorldCue(sl, player, tickDelays[i], "chronos", center,
                    ArsenalSounds.RAILGUN_COIN_FLICK, 0.62f, tickPitches[i]);
        }
        // t=5: Deep Chronos spatial time-stop bass drop
        scheduleWorldCue(sl, player, 5, "chronos", center, ArsenalSounds.SPATIAL_CHRONOS_PULSE, 1.12f, 0.78f);
        // t=62, 65, 68: Accelerating resume gear ticks warning before 70-tick sphere expires
        schedulePlayerCue(sl, player, 62, "chronos", ArsenalSounds.RAILGUN_COIN_FLICK, 0.52f, 0.95f);
        schedulePlayerCue(sl, player, 65, "chronos", ArsenalSounds.RAILGUN_COIN_FLICK, 0.56f, 1.22f);
        schedulePlayerCue(sl, player, 68, "chronos", ArsenalSounds.RAILGUN_COIN_FLICK, 0.62f, 1.52f);
        // t=70: Time-flow restoration chime
        schedulePlayerCue(sl, player, 70, "chronos", ArsenalSounds.BABYLON_GATE_CHIME, 0.86f, 1.18f);
    }

    /** Multi-stage Phase Cleaver Dimensional Scar (0..14 ticks): Heavy Blade Cleave -> Dimensional Glass Fracture -> Sub-Space Hum. */
    public static void schedulePhaseCleaverSlash(ServerLevel sl, LivingEntity attacker, Vec3 scarMid) {
        ArsenalSounds.playOn(sl, attacker, ArsenalSounds.HOLY_BLADE_SLASH, 0.92f, 0.74f);
        ArsenalSounds.playAt(sl, scarMid, ArsenalSounds.SPATIAL_CHRONOS_PULSE, 0.95f, 1.16f);
        if (attacker instanceof Player p) {
            scheduleWorldCue(sl, p, 5, "phase_cleaver", scarMid, ArsenalSounds.BABYLON_GATE_CHIME, 0.58f, 1.55f);
            scheduleWorldCue(sl, p, 13, "phase_cleaver", scarMid, ArsenalSounds.SPATIAL_CHRONOS_PULSE, 0.52f, 0.68f);
        }
    }

    /** Multi-stage Shichiten Shichitou (Nanasen 6-Wire Instantaneous Cut + Koiguchi Sheathe Click, 0..11 ticks). */
    public static void scheduleNanasenSlash(ServerLevel sl, Player player) {
        ArsenalSounds.playOn(sl, player, ArsenalSounds.CYBER_KATANA_SLASH, 0.96f, 1.14f);
        schedulePlayerCue(sl, player, 2, "nanasen", ArsenalSounds.CYBER_KATANA_SLASH, 0.68f, 1.44f);
        schedulePlayerCue(sl, player, 4, "nanasen", ArsenalSounds.CYBER_KATANA_SLASH, 0.64f, 1.62f);
        schedulePlayerCue(sl, player, 6, "nanasen", ArsenalSounds.CYBER_KATANA_SLASH, 0.58f, 1.78f);
        // t=11: Crisp tsuba / koiguchi katana sheathe lock click!
        schedulePlayerCue(sl, player, 11, "nanasen", ArsenalSounds.RAILGUN_COIN_FLICK, 0.58f, 0.72f);
    }

    /** Multi-stage Original Grimoire Grand Cathedral Spell (0..18 ticks): Chant Chime -> Skyward Pillar Roar -> Sacred Echo. */
    public static void scheduleOriginalGrimoireSpell(ServerLevel sl, Player player, Vec3 target, int mode) {
        ArsenalSounds.playOn(sl, player, ArsenalSounds.BABYLON_GATE_CHIME, 0.92f, 1.05f + mode * 0.10f);
        float pillarPitch = mode == 0 ? 1.04f : (mode == 1 ? 0.88f : 1.16f);
        scheduleWorldCue(sl, player, 3, "grimoire", target, ArsenalSounds.EXCALIBUR_TORRENT, 1.12f, pillarPitch);
        scheduleWorldCue(sl, player, 14, "grimoire", target.add(0, 3.0, 0), ArsenalSounds.BABYLON_GATE_CHIME, 0.70f, 0.88f);
    }
}
