package cn.academy.port.arsenal;

import cn.academy.port.arsenal.compat.BioHumArsenalBridge;
import cn.academy.port.arsenal.entity.ArsenalEntities;
import cn.academy.port.arsenal.item.ArsenalGeoItem;
import cn.academy.port.arsenal.item.ArsenalMuzzleHelper;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * Server-authoritative tick-accurate multi-stage audio & delayed-action choreographer for:
 * 1. Kamen Rider Zero-One (Rising Hopper) 26-tick Henshin & De-Henshin sequences.
 * 2. V6.4 Canon Reiwa Zero-One Six-Act RISING IMPACT Tokusatsu Finisher (B-Tempo 2.20s / W-Fast 1.20s):
 *    Act 1 (7t/4t Vault Launch) -> Act 2 (10t/4t Zea Time-Dilation Hover + 4.5m 75% Slow Field + Prediction Polyline) ->
 *    Act 3 (4t Single or >10m 8t Z-Shaped Dual Mid-Air Hex-Pad Ricochet) -> Act 4 (~1.38 b/t Controlled 52-deg Spear Dive) ->
 *    Act 5 (10t/5t Chest-Contact Spiral Armor-Break Drill Lock + 3 Shattering Hex Rings & Staggered Sub-Hits) ->
 *    Act 6 (10t/6t Physical Deceleration Slide Hero Crouch or Wall-Safe 360-deg Vault Flip + "01 // RISING IMPACT" Banner + Action-Cancel).
 * 3. Staggered dorsal pod salvos (Hi-Nu 6-Funnel Fin beams, A.A.A. 4-pod ripple missiles) & 3-tick pre-chant Grand Grimoire strikes.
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

    private record ScheduledTask(
            long triggerTick,
            String group,
            BiConsumer<ServerLevel, Player> action
    ) {}

    private static final int KICK_STATE_VAULT = 0;
    private static final int KICK_STATE_ZEA_HOVER = 1;
    private static final int KICK_STATE_RICOCHET_1 = 2;
    private static final int KICK_STATE_RICOCHET_2 = 3;
    private static final int KICK_STATE_DIVING = 4;
    private static final int KICK_STATE_DRILL_LOCK = 5;
    private static final int KICK_STATE_LANDING_RECOVERY = 6;

    private static final class RiderKickSession {
        final long startTick;
        final ArsenalSpec spec;
        final UUID lockedTargetId;
        final int lockedTargetEntityId;
        final boolean needsVault;
        final boolean fastMode;
        final Set<UUID> hitTargets = new HashSet<>();

        final int vaultTicks;
        final int hoverTicks;
        final int ricochetLegTicks;
        final int drillTicks;
        final int recoveryTicks;

        int state;
        long phaseStartTick;
        boolean apexAnnounced = false;
        boolean dualRicochet = false;
        boolean piercedLanding = true;

        Vec3 apexPos;
        Vec3 pad1Pos;
        Vec3 pad2Pos;
        Vec3 lastAimPos;
        Vec3 kickHoriz;
        Vec3 diveDir;
        Vec3 slideVel = Vec3.ZERO;
        UUID primaryVictimId;
        Vec3 impactPos;

        RiderKickSession(long startTick, ArsenalSpec spec, UUID lockedTargetId, int lockedTargetEntityId,
                         Vec3 initialOrigin, Vec3 initialAimPos, Vec3 kickHoriz, boolean needsVault, boolean fastMode) {
            this.startTick = startTick;
            this.phaseStartTick = startTick;
            this.spec = spec;
            this.lockedTargetId = lockedTargetId;
            this.lockedTargetEntityId = lockedTargetEntityId;
            this.needsVault = needsVault;
            this.fastMode = fastMode;

            this.vaultTicks = needsVault ? (fastMode ? 4 : 7) : 0;
            this.hoverTicks = fastMode ? 4 : 10;
            this.ricochetLegTicks = fastMode ? 2 : 4;
            this.drillTicks = fastMode ? 5 : 10;
            this.recoveryTicks = fastMode ? 6 : 10;

            this.state = needsVault ? KICK_STATE_VAULT : KICK_STATE_ZEA_HOVER;
            this.apexPos = initialOrigin;
            this.lastAimPos = initialAimPos;
            this.kickHoriz = kickHoriz.lengthSqr() > 1e-4 ? kickHoriz.normalize() : new Vec3(0, 0, 1);
            this.diveDir = new Vec3(this.kickHoriz.x * 0.62, -0.78, this.kickHoriz.z * 0.62).normalize();
            this.impactPos = initialAimPos;
            this.pad1Pos = initialOrigin;
            this.pad2Pos = initialOrigin;
        }
    }

    private static final Map<UUID, List<ScheduledCue>> PLAYER_CUES = new ConcurrentHashMap<>();
    private static final Map<UUID, List<ScheduledTask>> PLAYER_TASKS = new ConcurrentHashMap<>();
    private static final Map<UUID, RiderKickSession> ACTIVE_KICKS = new ConcurrentHashMap<>();

    private ArsenalSoundChoreographer() {}

    public static boolean isRiderKickActive(UUID playerId) {
        return playerId != null && ACTIVE_KICKS.containsKey(playerId);
    }

    /** Action-Cancel hook for Act 6 recovery (cancelable from tick >= 4 in B-tempo, >= 2 in W-fast mode). */
    public static boolean tryCancelRiderKickRecovery(ServerLevel sl, Player player) {
        RiderKickSession kick = ACTIVE_KICKS.get(player.getUUID());
        if (kick == null || kick.state != KICK_STATE_LANDING_RECOVERY) {
            return false;
        }
        long now = sl.getGameTime();
        long recAge = now - kick.phaseStartTick;
        int cancelMinTick = kick.fastMode ? 2 : 4;
        if (recAge < cancelMinTick) {
            return false;
        }
        alignFacingToSurvivingTarget(sl, player, kick);
        ACTIVE_KICKS.remove(player.getUUID());
        ArsenalPayloads.broadcastRiderKick(sl, player, kick.lockedTargetEntityId,
                ArsenalPayloads.RiderKickSync.PHASE_CANCEL_END, player.position(), kick.impactPos);
        return true;
    }

    public static void clearPlayer(UUID playerId) {
        if (playerId == null) return;
        PLAYER_CUES.remove(playerId);
        PLAYER_TASKS.remove(playerId);
        ACTIVE_KICKS.remove(playerId);
    }

    public static void clearAll() {
        PLAYER_CUES.clear();
        PLAYER_TASKS.clear();
        ACTIVE_KICKS.clear();
    }

    private static void cancelGroup(UUID playerId, String group) {
        List<ScheduledCue> list = PLAYER_CUES.get(playerId);
        if (list != null) {
            list.removeIf(c -> group.equals(c.group()));
        }
        List<ScheduledTask> tasks = PLAYER_TASKS.get(playerId);
        if (tasks != null) {
            tasks.removeIf(t -> group.equals(t.group()));
        }
    }

    private static void enqueue(Player player, ScheduledCue cue) {
        PLAYER_CUES.computeIfAbsent(player.getUUID(), k -> new ArrayList<>()).add(cue);
    }

    public static void scheduleTask(ServerLevel sl, Player player, int delayTicks, String group,
                                    BiConsumer<ServerLevel, Player> action) {
        if (delayTicks <= 0) {
            action.accept(sl, player);
            return;
        }
        PLAYER_TASKS.computeIfAbsent(player.getUUID(), k -> new ArrayList<>())
                .add(new ScheduledTask(sl.getGameTime() + delayTicks, group, action));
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

        // 2. Process scheduled staggered projectile salvos & pre-chant strikes
        List<ScheduledTask> tasks = PLAYER_TASKS.get(uid);
        if (tasks != null && !tasks.isEmpty()) {
            if (!player.isAlive()) {
                PLAYER_TASKS.remove(uid);
            } else {
                Iterator<ScheduledTask> tit = tasks.iterator();
                while (tit.hasNext()) {
                    ScheduledTask st = tit.next();
                    if (now >= st.triggerTick()) {
                        tit.remove();
                        st.action().accept(sl, player);
                    }
                }
                if (tasks.isEmpty()) {
                    PLAYER_TASKS.remove(uid);
                }
            }
        }

        // 3. Process V6.4 Six-Act Canon Reiwa Zero-One RISING IMPACT State Machine
        RiderKickSession kick = ACTIVE_KICKS.get(uid);
        if (kick != null) {
            tickSixActRiderKick(sl, player, kick, now);
        }
    }

    private static void tickSixActRiderKick(ServerLevel sl, Player player, RiderKickSession kick, long now) {
        long totalAge = now - kick.startTick;
        if (!player.isAlive() || !player.getPersistentData().getBoolean("ArsenalZeroOneActive") || totalAge > 68L) {
            ACTIVE_KICKS.remove(player.getUUID());
            return;
        }
        player.fallDistance = 0.0f;
        player.invulnerableTime = Math.max(player.invulnerableTime, 12);

        LivingEntity lockedFoe = resolveLiveTarget(sl, kick.lockedTargetId);
        if (lockedFoe != null && kick.state <= KICK_STATE_DIVING) {
            kick.lastAimPos = lockedFoe.getBoundingBox().getCenter();
            Vec3 flat = kick.lastAimPos.subtract(player.position()).multiply(1, 0, 1);
            if (flat.lengthSqr() > 0.04 && kick.state <= KICK_STATE_ZEA_HOVER) {
                kick.kickHoriz = flat.normalize();
            }
        }

        // Apply Zea 4.5m Tactical Time-Dilation Field (75% slow on locked enemy, nearby hostiles, & hostile projectiles)
        if (kick.state >= KICK_STATE_ZEA_HOVER && kick.state <= KICK_STATE_DRILL_LOCK) {
            applyZeaTimeDilationField(sl, player, lockedFoe, kick.lastAimPos, now);
        }

        // ==================== ACT 1: VAULT LAUNCH (7 ticks B-tempo / 4 ticks Fast) ====================
        if (kick.state == KICK_STATE_VAULT) {
            long phaseAge = now - kick.phaseStartTick;
            float lockYaw = (float) Math.toDegrees(Math.atan2(-kick.kickHoriz.x, kick.kickHoriz.z));
            player.setYRot(lockYaw);
            player.setYHeadRot(lockYaw);

            // Controlled Hopper parabolic deceleration curve so Zero-One climbs smoothly to ~4.6m..5.0m apex
            float frac = Mth.clamp((float) phaseAge / Math.max(1.0f, (float) kick.vaultTicks), 0.0f, 1.0f);
            double vy = Mth.lerp(frac, kick.fastMode ? 0.98 : 0.90, 0.14);
            double vh = kick.fastMode ? 0.26 : 0.18;
            player.setDeltaMovement(kick.kickHoriz.x * vh, vy, kick.kickHoriz.z * vh);
            player.hurtMarked = true;

            int midPadTick = kick.fastMode ? 2 : 3;
            if (phaseAge == midPadTick) {
                Vec3 pad2 = player.position().add(0, 0.04, 0);
                ArsenalPayloads.broadcastVfx(sl, "ZEROONE_HOPPER_PAD", pad2,
                        pad2.add(-kick.kickHoriz.x * 0.22, 0.97, -kick.kickHoriz.z * 0.22),
                        1.28f, 12, 0xD8FF18, 0x16E0B8);
                ArsenalSounds.playOn(sl, player, ArsenalSounds.ZEROONE_HOPPER_LEAP, 0.88f, 1.28f);
            }

            if (phaseAge >= kick.vaultTicks) {
                enterZeaHoverAct(sl, player, kick, now);
            }
            return;
        }

        // ==================== ACT 2: ZEA TIME-DILATION HOVER (10 ticks = 0.50s / 4 ticks = 0.20s) ====================
        if (kick.state == KICK_STATE_ZEA_HOVER) {
            if (!kick.apexAnnounced) {
                enterZeaHoverAct(sl, player, kick, now);
            }
            long phaseAge = now - kick.phaseStartTick;
            float lockYaw = (float) Math.toDegrees(Math.atan2(-kick.kickHoriz.x, kick.kickHoriz.z));
            player.setYRot(lockYaw);
            player.setYHeadRot(lockYaw);

            // Weightless micro-gravity apex suspension
            double hoverVy = 0.024 * Math.cos(phaseAge * 0.45);
            Vec3 cur = player.getDeltaMovement();
            player.setDeltaMovement(cur.x * 0.12, hoverVy, cur.z * 0.12);
            player.hurtMarked = true;

            // Progrise Key push mechanical click right as Zero-One slaps the belt!
            if (phaseAge == (kick.fastMode ? 1L : 3L)) {
                ArsenalSounds.playOn(sl, player, ArsenalSounds.ZEROONE_ARMOR_SNAP, 0.92f, 1.34f);
            }

            if (phaseAge >= kick.hoverTicks) {
                enterAirRicochetAct1(sl, player, kick, now);
            }
            return;
        }

        // ==================== ACT 3A: FIRST MID-AIR HEX-PAD RICOCHET ====================
        if (kick.state == KICK_STATE_RICOCHET_1) {
            long phaseAge = now - kick.phaseStartTick;
            // Recompute pad1 tracking slightly if target moved
            Vec3 toPad1 = kick.pad1Pos.subtract(player.position());
            int rem = Math.max(1, (int) (kick.ricochetLegTicks - phaseAge));
            Vec3 stepVel = toPad1.scale(1.0 / rem);
            player.setDeltaMovement(stepVel);
            player.hurtMarked = true;

            Vec3 flatStep = new Vec3(stepVel.x, 0, stepVel.z);
            if (flatStep.lengthSqr() > 1e-4) {
                float yaw = (float) Math.toDegrees(Math.atan2(-flatStep.x, flatStep.z));
                player.setYRot(yaw);
                player.setYHeadRot(yaw);
            }

            if (phaseAge + 1 >= kick.ricochetLegTicks) {
                if (kick.dualRicochet) {
                    enterAirRicochetAct2(sl, player, kick, now);
                } else {
                    stampRicochetPadAndEnterDive(sl, player, kick, kick.pad1Pos, now);
                }
            }
            return;
        }

        // ==================== ACT 3B: Z-SHAPED SECOND MID-AIR HEX-PAD RICOCHET (> 10.0m) ====================
        if (kick.state == KICK_STATE_RICOCHET_2) {
            long phaseAge = now - kick.phaseStartTick;
            Vec3 toPad2 = kick.pad2Pos.subtract(player.position());
            int rem = Math.max(1, (int) (kick.ricochetLegTicks - phaseAge));
            Vec3 stepVel = toPad2.scale(1.0 / rem);
            player.setDeltaMovement(stepVel);
            player.hurtMarked = true;

            Vec3 flatStep = new Vec3(stepVel.x, 0, stepVel.z);
            if (flatStep.lengthSqr() > 1e-4) {
                float yaw = (float) Math.toDegrees(Math.atan2(-flatStep.x, flatStep.z));
                player.setYRot(yaw);
                player.setYHeadRot(yaw);
            }

            if (phaseAge + 1 >= kick.ricochetLegTicks) {
                stampRicochetPadAndEnterDive(sl, player, kick, kick.pad2Pos, now);
            }
            return;
        }

        // ==================== ACT 4: CONTROLLED 52-DEG PLASMA SPEAR DIVE (~1.38 b/t) ====================
        if (kick.state == KICK_STATE_DIVING) {
            long diveAge = now - kick.phaseStartTick;
            double targetSpeed = kick.fastMode ? 1.74 : 1.38;
            Vec3 toAim = kick.lastAimPos.subtract(player.position().add(0, 0.45, 0));
            double dist = toAim.length();
            if (dist > 0.25 && dist <= 36.0) {
                double stepSpeed = Math.min(targetSpeed, Math.max(0.75, dist * 0.92));
                Vec3 desired = toAim.scale(1.0 / dist).scale(stepSpeed);
                Vec3 guided = player.getDeltaMovement().lerp(desired, 0.84);
                if (guided.lengthSqr() > 0.04) {
                    kick.diveDir = guided.normalize();
                    Vec3 flat = new Vec3(guided.x, 0, guided.z);
                    if (flat.lengthSqr() > 1e-4) {
                        kick.kickHoriz = flat.normalize();
                    }
                }
                player.setDeltaMovement(guided);
                player.hurtMarked = true;
            }
            float diveYaw = (float) Math.toDegrees(Math.atan2(-kick.kickHoriz.x, kick.kickHoriz.z));
            player.setYRot(diveYaw);
            player.setYHeadRot(diveYaw);

            // Sweep along kicking right boot cone for primary victim
            Vec3 vel = player.getDeltaMovement();
            AABB sweep = player.getBoundingBox().inflate(1.55).expandTowards(vel.scale(1.25));
            List<LivingEntity> candidates = sl.getEntitiesOfClass(LivingEntity.class, sweep,
                    e -> e != player && e.isAlive() && !e.isAlliedTo(player) && !e.isSpectator());

            LivingEntity primaryHit = null;
            if (lockedFoe != null && (candidates.contains(lockedFoe) || player.distanceTo(lockedFoe) <= 2.15)) {
                primaryHit = lockedFoe;
            } else if (!candidates.isEmpty()) {
                primaryHit = candidates.stream()
                        .min(Comparator.comparingDouble(player::distanceToSqr))
                        .orElse(null);
            }

            if (primaryHit != null) {
                enterChestDrillLockAct(sl, player, kick, primaryHit, now);
                return;
            }

            if ((diveAge >= 2L && (player.onGround() || player.verticalCollision || player.horizontalCollision))
                    || diveAge >= 14L) {
                kick.impactPos = player.position().add(kick.kickHoriz.scale(1.25)).add(0, 0.45, 0);
                executeRiderKickClimax(sl, player, kick, null, now);
            }
            return;
        }

        // ==================== ACT 5: CHEST-CONTACT SPIRAL ARMOR-BREAK DRILL LOCK (10t = 0.50s / 5t = 0.25s) ====================
        if (kick.state == KICK_STATE_DRILL_LOCK) {
            long drillAge = now - kick.phaseStartTick;
            LivingEntity victim = resolveLiveTarget(sl, kick.primaryVictimId);
            if (victim != null) {
                // Slight forward drill pressure pushing enemy 0.045 blocks/tick while pinned on Zero-One's spinning boot!
                Vec3 pushStep = new Vec3(kick.kickHoriz.x * 0.045, 0.008, kick.kickHoriz.z * 0.045);
                victim.setDeltaMovement(pushStep);
                victim.hurtMarked = true;
                kick.impactPos = victim.getBoundingBox().getCenter();

                Vec3 pinSpot = victim.position().subtract(kick.kickHoriz.scale(1.22)).add(0, 0.68, 0);
                AABB pinBox = player.getDimensions(player.getPose()).makeBoundingBox(pinSpot).deflate(0.05);
                if (sl.noCollision(player, pinBox)) {
                    player.teleportTo(pinSpot.x, pinSpot.y, pinSpot.z);
                }
            }
            player.setDeltaMovement(kick.diveDir.scale(0.035));
            player.hurtMarked = true;

            int ringTick1 = kick.fastMode ? 2 : 3;
            int ringTick2 = kick.fastMode ? 4 : 6;
            if (drillAge == ringTick1) {
                triggerDrillArmorRingShatter(sl, player, kick, victim, 1);
            } else if (drillAge == ringTick2) {
                triggerDrillArmorRingShatter(sl, player, kick, victim, 2);
            }

            if (drillAge + 1 >= kick.drillTicks) {
                executeRiderKickClimax(sl, player, kick, victim, now);
            }
            return;
        }

        // ==================== ACT 6: PHYSICAL DECELERATION SLIDE CROUCH & ACTION-CANCELABLE RECOVERY ====================
        if (kick.state == KICK_STATE_LANDING_RECOVERY) {
            long recAge = now - kick.phaseStartTick;
            if (kick.piercedLanding && recAge <= 5L && kick.slideVel.lengthSqr() > 1e-4) {
                // Smooth friction deceleration slide across the floor into Zero-One's one-knee hero stop!
                kick.slideVel = kick.slideVel.scale(0.68);
                player.setDeltaMovement(kick.slideVel.x, Math.min(player.getDeltaMovement().y, -0.08), kick.slideVel.z);
                player.hurtMarked = true;
            }
            // Server-side automatic input cancel check from tick >= 4 (or >= 2 in fast mode)
            int cancelMin = kick.fastMode ? 2 : 4;
            if (recAge >= cancelMin && (Math.abs(player.xxa) > 0.15f || Math.abs(player.zza) > 0.15f)) {
                tryCancelRiderKickRecovery(sl, player);
                return;
            }
            if (recAge >= kick.recoveryTicks) {
                alignFacingToSurvivingTarget(sl, player, kick);
                ACTIVE_KICKS.remove(player.getUUID());
            }
        }
    }

    private static void enterZeaHoverAct(ServerLevel sl, Player player, RiderKickSession kick, long now) {
        kick.state = KICK_STATE_ZEA_HOVER;
        kick.phaseStartTick = now;
        kick.apexAnnounced = true;
        kick.apexPos = player.position();

        // Compute Smart Adaptive Ricochet Waypoints: <= 10.0m Single Pad vs > 10.0m Z-Shaped Dual Pads!
        computeAdaptiveRicochetWaypoints(sl, player, kick);

        int flags = ArsenalPayloads.RiderKickSync.packFlags(kick.fastMode, kick.dualRicochet, false, kick.hoverTicks);
        ArsenalPayloads.broadcastRiderKick(sl, player, kick.lockedTargetEntityId,
                ArsenalPayloads.RiderKickSync.PHASE_ZEA_APEX, kick.apexPos, kick.lastAimPos, kick.pad1Pos, flags);

        // Thin Origami Hexagonal Suspension Pad beneath Zero-One's feet
        Vec3 apexPad = kick.apexPos.subtract(0, 0.12, 0);
        ArsenalPayloads.broadcastVfx(sl, "ZEROONE_HOPPER_PAD", apexPad, apexPad.add(0, 1.0, 0),
                1.68f, kick.hoverTicks + 6, 0xD8FF18, 0x16E0B8);

        // 3D Satellite Zea Tactical Prediction Polyline & Target Analysis Rings!
        int lineDur = kick.hoverTicks + kick.ricochetLegTicks * (kick.dualRicochet ? 2 : 1) + 4;
        Vec3 startNode = kick.apexPos.add(0, 0.55, 0);
        if (kick.dualRicochet) {
            ArsenalPayloads.broadcastVfx(sl, "ZEROONE_ZEA_SEGMENT", startNode, kick.pad1Pos, 0.95f, lineDur, 0x16E0B8, 0xD8FF18);
            ArsenalPayloads.broadcastVfx(sl, "ZEROONE_ZEA_SEGMENT", kick.pad1Pos, kick.pad2Pos, 0.95f, lineDur, 0xD8FF18, 0xFF183C);
            ArsenalPayloads.broadcastVfx(sl, "ZEROONE_ZEA_SEGMENT", kick.pad2Pos, kick.lastAimPos, 1.05f, lineDur, 0xD8FF18, 0xF8FFF0);
        } else {
            ArsenalPayloads.broadcastVfx(sl, "ZEROONE_ZEA_SEGMENT", startNode, kick.pad1Pos, 0.95f, lineDur, 0x16E0B8, 0xD8FF18);
            ArsenalPayloads.broadcastVfx(sl, "ZEROONE_ZEA_SEGMENT", kick.pad1Pos, kick.lastAimPos, 1.05f, lineDur, 0xD8FF18, 0xFF183C);
        }
        ArsenalPayloads.broadcastVfx(sl, "ZEROONE_ZEA_LOCK_RINGS", kick.lastAimPos,
                kick.lastAimPos.subtract(kick.kickHoriz), 1.45f, lineDur + 4, 0xD8FF18, 0xFF183C);

        ArsenalSounds.playOn(sl, player, ArsenalSounds.ZEROONE_ZEA_MATRIX, 0.98f, 1.06f);
        ArsenalSounds.playOn(sl, player, ArsenalSounds.ZEROONE_KICK_CHARGE, 1.06f, kick.fastMode ? 1.18f : 1.00f);
    }

    private static void computeAdaptiveRicochetWaypoints(ServerLevel sl, Player player, RiderKickSession kick) {
        Vec3 start = kick.apexPos.add(0, 0.45, 0);
        Vec3 end = kick.lastAimPos;
        Vec3 flatDelta = new Vec3(end.x - start.x, 0, end.z - start.z);
        double horizDist = flatDelta.length();
        Vec3 fwd = horizDist > 1e-3 ? flatDelta.scale(1.0 / horizDist) : kick.kickHoriz;
        Vec3 right = new Vec3(-fwd.z, 0, fwd.x);

        kick.dualRicochet = horizDist > 10.0;
        var dims = player.getDimensions(player.getPose());

        if (!kick.dualRicochet) {
            double lat = Mth.clamp(horizDist * 0.24, 1.25, 1.95);
            Vec3 cand = start.lerp(end, 0.34).add(right.scale(lat)).add(0, 0.42, 0);
            if (!sl.noCollision(player, dims.makeBoundingBox(cand).deflate(0.05))) {
                cand = start.lerp(end, 0.34).subtract(right.scale(lat)).add(0, 0.42, 0);
            }
            if (!sl.noCollision(player, dims.makeBoundingBox(cand).deflate(0.05))) {
                cand = start.lerp(end, 0.34).add(0, 0.35, 0);
            }
            kick.pad1Pos = cand;
            kick.pad2Pos = cand;
        } else {
            double lat1 = Mth.clamp(horizDist * 0.18, 1.85, 2.55);
            double lat2 = -Mth.clamp(horizDist * 0.17, 1.75, 2.45);
            Vec3 cand1 = start.lerp(end, 0.30).add(right.scale(lat1)).add(0, 0.55, 0);
            Vec3 cand2 = start.lerp(end, 0.63).add(right.scale(lat2)).add(0, 0.32, 0);
            if (!sl.noCollision(player, dims.makeBoundingBox(cand1).deflate(0.05))) {
                cand1 = start.lerp(end, 0.30).add(0, 0.45, 0);
            }
            if (!sl.noCollision(player, dims.makeBoundingBox(cand2).deflate(0.05))) {
                cand2 = start.lerp(end, 0.63).add(0, 0.25, 0);
            }
            kick.pad1Pos = cand1;
            kick.pad2Pos = cand2;
        }
    }

    private static void enterAirRicochetAct1(ServerLevel sl, Player player, RiderKickSession kick, long now) {
        kick.state = KICK_STATE_RICOCHET_1;
        kick.phaseStartTick = now;

        Vec3 step = kick.pad1Pos.subtract(player.position()).scale(1.0 / Math.max(1, kick.ricochetLegTicks));
        player.setDeltaMovement(step);
        player.hurtMarked = true;

        // Apex kick-off pad angled opposite the first ricochet vector
        Vec3 launchNormal = step.lengthSqr() > 1e-4 ? step.normalize().scale(-1.0) : new Vec3(0, 1, 0);
        Vec3 launchPad = player.position().add(0, 0.35, 0);
        ArsenalPayloads.broadcastVfx(sl, "ZEROONE_HOPPER_PAD", launchPad, launchPad.add(launchNormal),
                1.45f, 11, 0xD8FF18, 0x16E0B8);
        ArsenalSounds.playOn(sl, player, ArsenalSounds.ZEROONE_HOPPER_LEAP, 0.94f, 1.18f);

        int flags = ArsenalPayloads.RiderKickSync.packFlags(kick.fastMode, kick.dualRicochet, false, kick.ricochetLegTicks);
        ArsenalPayloads.broadcastRiderKick(sl, player, kick.lockedTargetEntityId,
                ArsenalPayloads.RiderKickSync.PHASE_AIR_RICOCHET_1, player.position(), kick.pad1Pos, kick.lastAimPos, flags);
    }

    private static void enterAirRicochetAct2(ServerLevel sl, Player player, RiderKickSession kick, long now) {
        Vec3 incoming = kick.pad1Pos.subtract(kick.apexPos);
        kick.state = KICK_STATE_RICOCHET_2;
        kick.phaseStartTick = now;

        Vec3 outgoing = kick.pad2Pos.subtract(player.position());
        Vec3 step = outgoing.scale(1.0 / Math.max(1, kick.ricochetLegTicks));
        player.setDeltaMovement(step);
        player.hurtMarked = true;

        // Mid-air Hexagonal Rebound Pad #1 oriented along reflection bisector!
        Vec3 inDir = incoming.lengthSqr() > 1e-4 ? incoming.normalize() : kick.kickHoriz;
        Vec3 outDir = outgoing.lengthSqr() > 1e-4 ? outgoing.normalize() : kick.kickHoriz;
        Vec3 normal = outDir.subtract(inDir);
        normal = normal.lengthSqr() > 1e-4 ? normal.normalize() : new Vec3(-kick.kickHoriz.z, 0.35, kick.kickHoriz.x).normalize();

        ArsenalPayloads.broadcastVfx(sl, "ZEROONE_HOPPER_PAD", kick.pad1Pos, kick.pad1Pos.add(normal),
                1.62f, 13, 0xD8FF18, 0xFF183C);
        ArsenalSounds.playAt(sl, kick.pad1Pos, ArsenalSounds.ZEROONE_HOPPER_LEAP, 0.98f, 1.34f);
        ArsenalSounds.playAt(sl, kick.pad1Pos, ArsenalSounds.ZEROONE_ARMOR_SNAP, 0.78f, 1.42f);

        int flags = ArsenalPayloads.RiderKickSync.packFlags(kick.fastMode, true, false, kick.ricochetLegTicks);
        ArsenalPayloads.broadcastRiderKick(sl, player, kick.lockedTargetEntityId,
                ArsenalPayloads.RiderKickSync.PHASE_AIR_RICOCHET_2, player.position(), kick.pad2Pos, kick.lastAimPos, flags);
    }

    private static void stampRicochetPadAndEnterDive(ServerLevel sl, Player player, RiderKickSession kick,
                                                     Vec3 padPos, long now) {
        kick.state = KICK_STATE_DIVING;
        kick.phaseStartTick = now;

        Vec3 toAim = kick.lastAimPos.subtract(player.position().add(0, 0.45, 0));
        kick.diveDir = toAim.lengthSqr() > 0.04
                ? toAim.normalize()
                : new Vec3(kick.kickHoriz.x * 0.62, -0.78, kick.kickHoriz.z * 0.62).normalize();
        Vec3 flat = new Vec3(kick.diveDir.x, 0, kick.diveDir.z);
        if (flat.lengthSqr() > 1e-4) {
            kick.kickHoriz = flat.normalize();
        }

        double diveSpeed = kick.fastMode ? 1.74 : 1.38;
        player.setDeltaMovement(kick.diveDir.scale(diveSpeed));
        player.hurtMarked = true;
        player.invulnerableTime = Math.max(player.invulnerableTime, 20);

        // Stamp crisp angled Hexagonal Rebound Pad at the final mid-air ricochet pivot!
        ArsenalPayloads.broadcastVfx(sl, "ZEROONE_HOPPER_PAD", padPos, padPos.subtract(kick.diveDir),
                1.78f, 14, 0xD8FF18, 0xFF183C);
        ArsenalSounds.playAt(sl, padPos, ArsenalSounds.ZEROONE_HOPPER_LEAP, 1.00f, 1.44f);
        ArsenalSounds.playOn(sl, player, ArsenalSounds.ZEROONE_KICK_VORTEX, 0.98f, 1.06f);
        schedulePlayerCue(sl, player, 3, "zeroone_kick", ArsenalSounds.ZEROONE_KICK_VORTEX, 1.00f, 1.22f);

        int estDiveTicks = Math.max(3, Math.min(10, (int) Math.round(toAim.length() / diveSpeed)));
        int flags = ArsenalPayloads.RiderKickSync.packFlags(kick.fastMode, kick.dualRicochet, false, estDiveTicks);
        ArsenalPayloads.broadcastRiderKick(sl, player, kick.lockedTargetEntityId,
                ArsenalPayloads.RiderKickSync.PHASE_SPEAR_DIVE, player.position(), kick.lastAimPos, padPos, flags);
    }

    private static void enterChestDrillLockAct(ServerLevel sl, Player player, RiderKickSession kick,
                                               LivingEntity primaryHit, long now) {
        kick.state = KICK_STATE_DRILL_LOCK;
        kick.phaseStartTick = now;
        kick.primaryVictimId = primaryHit.getUUID();
        kick.impactPos = primaryHit.getBoundingBox().getCenter();

        Vec3 contactSpot = primaryHit.position().subtract(kick.kickHoriz.scale(1.22)).add(0, 0.68, 0);
        AABB contactBox = player.getDimensions(player.getPose()).makeBoundingBox(contactSpot).deflate(0.05);
        if (sl.noCollision(player, contactBox)) {
            player.teleportTo(contactSpot.x, contactSpot.y, contactSpot.z);
        }
        player.setDeltaMovement(kick.diveDir.scale(0.035));
        player.hurtMarked = true;
        player.invulnerableTime = Math.max(player.invulnerableTime, 22);

        primaryHit.setDeltaMovement(Vec3.ZERO);
        primaryHit.hurtMarked = true;

        int flags = ArsenalPayloads.RiderKickSync.packFlags(kick.fastMode, kick.dualRicochet, false, kick.drillTicks);
        ArsenalPayloads.broadcastRiderKick(sl, player, primaryHit.getId(),
                ArsenalPayloads.RiderKickSync.PHASE_DRILL_LOCK, player.position(), kick.impactPos, kick.diveDir, flags);

        // Shatter Ring #1 immediately on boot-to-chest contact!
        triggerDrillArmorRingShatter(sl, player, kick, primaryHit, 0);
    }

    private static void triggerDrillArmorRingShatter(ServerLevel sl, Player player, RiderKickSession kick,
                                                     LivingEntity victim, int stage) {
        float ringR = switch (stage) { case 0 -> 1.65f; case 1 -> 1.28f; default -> 0.96f; };
        int c1 = switch (stage) { case 0 -> 0x16E0B8; case 1 -> 0xD8FF18; default -> 0xFF183C; };
        int c2 = switch (stage) { case 0 -> 0xD8FF18; case 1 -> 0xFF183C; default -> 0xF8FFF0; };

        ArsenalPayloads.broadcastVfx(sl, "ZEROONE_ARMOR_BREAK_RING", kick.impactPos,
                kick.impactPos.add(kick.diveDir), ringR, 9, c1, c2);
        ArsenalPayloads.broadcastVfx(sl, "ZEROONE_HITSTOP_SPARKS", kick.impactPos,
                kick.impactPos.add(kick.diveDir), 1.55f + stage * 0.25f, 5, 0xD8FF18, 0xFF183C);

        ArsenalSounds.playAt(sl, kick.impactPos, ArsenalSounds.RAILGUN_COIN_FLICK, 0.88f, 0.72f + stage * 0.22f);
        ArsenalSounds.playAt(sl, kick.impactPos, ArsenalSounds.ZEROONE_KICK_VORTEX, 0.94f, 1.26f + stage * 0.14f);

        // Deal staggered shield-shredding armor-break sub-hit!
        if (victim != null && victim.isAlive()) {
            float subDmg = ArsenalBalanceCap.clampDamage(kick.spec.tier(), kick.spec.baseDamage() * 0.12, player, victim);
            float sh = BioHumArsenalBridge.getHumShield(victim);
            if (sh > 0.0f) {
                BioHumArsenalBridge.setHumShield(victim, Math.max(0.0f, sh - subDmg * 1.45f));
            }
            victim.invulnerableTime = 0;
            victim.hurt(sl.damageSources().playerAttack(player), subDmg);
            victim.setDeltaMovement(kick.kickHoriz.x * 0.04, 0.01, kick.kickHoriz.z * 0.04);
            victim.hurtMarked = true;
        }
    }

    /** Zea 4.5m Tactical Time-Dilation Field: slows locked target, nearby hostiles, & hostile projectiles by 75%! */
    private static void applyZeaTimeDilationField(ServerLevel sl, Player player, LivingEntity lockedFoe,
                                                  Vec3 targetCenter, long now) {
        double r = 4.5;
        AABB boxAroundPlayer = player.getBoundingBox().inflate(r);
        AABB boxAroundTarget = new AABB(targetCenter, targetCenter).inflate(r);

        Set<Integer> processed = new HashSet<>();
        for (AABB zone : new AABB[]{boxAroundPlayer, boxAroundTarget}) {
            for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, zone,
                    e -> e != player && e.isAlive() && !e.isAlliedTo(player) && !e.isSpectator())) {
                if (!processed.add(foe.getId())) continue;
                // 75% velocity damping + short 4-tick Movement Slowdown III (~-60..75% walk speed)
                Vec3 v = foe.getDeltaMovement();
                foe.setDeltaMovement(v.x * 0.25, v.y > 0 ? v.y * 0.25 : Math.max(v.y, -0.18), v.z * 0.25);
                foe.hurtMarked = true;
                if (BioHumArsenalBridge.getTierRank(foe) <= 6) {
                    foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 5, 3, true, false));
                }
            }
            for (Projectile proj : sl.getEntitiesOfClass(Projectile.class, zone,
                    p -> p.isAlive() && p.getOwner() != player)) {
                if (!processed.add(proj.getId())) continue;
                long slowStamp = proj.getPersistentData().getLong("ArsenalZeaSlowStamp");
                if (now - slowStamp > 30L) {
                    Vec3 orig = proj.getDeltaMovement();
                    proj.getPersistentData().putDouble("ArsenalZeaOrigVx", orig.x);
                    proj.getPersistentData().putDouble("ArsenalZeaOrigVy", orig.y);
                    proj.getPersistentData().putDouble("ArsenalZeaOrigVz", orig.z);
                }
                proj.getPersistentData().putLong("ArsenalZeaSlowStamp", now);
                Vec3 baseVel = new Vec3(
                        proj.getPersistentData().getDouble("ArsenalZeaOrigVx"),
                        proj.getPersistentData().getDouble("ArsenalZeaOrigVy"),
                        proj.getPersistentData().getDouble("ArsenalZeaOrigVz")
                );
                if (baseVel.lengthSqr() > 1e-5) {
                    proj.setDeltaMovement(baseVel.scale(0.25));
                } else {
                    proj.setDeltaMovement(proj.getDeltaMovement().scale(0.25));
                }
                proj.hasImpulse = true;
            }
        }
    }

    private static void executeRiderKickClimax(ServerLevel sl, Player player, RiderKickSession kick,
                                               LivingEntity primaryVictim, long now) {
        kick.state = KICK_STATE_LANDING_RECOVERY;
        kick.phaseStartTick = now;
        player.invulnerableTime = Math.max(player.invulnerableTime, 22);
        player.fallDistance = 0.0f;

        // 1. Climax Pierce-Through Detonation Damage (combines with the 3x 12% drill sub-hits for ~115% finisher total!)
        AABB blastBox = new AABB(kick.impactPos, kick.impactPos).inflate(3.45);
        List<LivingEntity> victims = new ArrayList<>(sl.getEntitiesOfClass(LivingEntity.class, blastBox,
                e -> e != player && e.isAlive() && !e.isAlliedTo(player) && !e.isSpectator()));
        if (primaryVictim != null && primaryVictim.isAlive() && !victims.contains(primaryVictim)) {
            victims.add(primaryVictim);
        }

        for (LivingEntity foe : victims) {
            if (!kick.hitTargets.add(foe.getUUID())) continue;
            boolean isPrimary = (foe == primaryVictim) || (kick.lockedTargetId != null && kick.lockedTargetId.equals(foe.getUUID()));
            double raw = isPrimary ? kick.spec.baseDamage() * 0.82 : kick.spec.baseDamage() * 0.76;
            float dmg = ArsenalBalanceCap.clampDamage(kick.spec.tier(), raw, player, foe);
            float sh = BioHumArsenalBridge.getHumShield(foe);
            if (sh > 0.0f) {
                BioHumArsenalBridge.setHumShield(foe, Math.max(0.0f, sh - dmg * 0.70f));
            }
            foe.invulnerableTime = 0;
            foe.igniteForSeconds(5);
            foe.hurt(sl.damageSources().playerAttack(player), dmg);
            Vec3 kb = foe.position().subtract(kick.impactPos).multiply(1, 0, 1);
            kb = kb.lengthSqr() > 1e-4 ? kb.normalize().scale(0.58) : kick.kickHoriz.scale(0.42);
            foe.push(kb.x, 0.34, kb.z);
            foe.hurtMarked = true;
        }

        // 2. Physical Deceleration Slide Pierce-Through Crouch vs. Wall-Safe 360-Deg Acrobatic Vault Flip!
        float heroYaw = (float) Math.toDegrees(Math.atan2(-kick.kickHoriz.x, kick.kickHoriz.z));
        int targetEntId = primaryVictim != null ? primaryVictim.getId() : kick.lockedTargetEntityId;
        int flags = ArsenalPayloads.RiderKickSync.packFlags(kick.fastMode, kick.dualRicochet, true, kick.recoveryTicks);

        if (primaryVictim != null) {
            Vec3 slideEntry = findSafePierceSlideEntry(sl, player, primaryVictim.position(), kick.kickHoriz);
            if (slideEntry != null) {
                kick.piercedLanding = true;
                player.teleportTo(slideEntry.x, slideEntry.y, slideEntry.z);
                player.setYRot(heroYaw);
                player.setYHeadRot(heroYaw);
                // Physical deceleration slide velocity (skims forward ~1.55m across ticks 0..5!)
                kick.slideVel = kick.kickHoriz.scale(kick.fastMode ? 0.48 : 0.58);
                player.setDeltaMovement(kick.slideVel.x, -0.22, kick.slideVel.z);
                player.hurtMarked = true;
                ArsenalPayloads.broadcastRiderKick(sl, player, targetEntId,
                        ArsenalPayloads.RiderKickSync.PHASE_PIERCE_LAND, slideEntry, kick.impactPos, kick.kickHoriz, flags);
            } else {
                kick.piercedLanding = false;
                kick.slideVel = Vec3.ZERO;
                Vec3 away = kick.kickHoriz.scale(-1.0);
                player.setYRot(heroYaw);
                player.setYHeadRot(heroYaw);
                player.setDeltaMovement(away.x * 0.46, 0.56, away.z * 0.46);
                player.hurtMarked = true;
                ArsenalPayloads.broadcastRiderKick(sl, player, targetEntId,
                        ArsenalPayloads.RiderKickSync.PHASE_VAULT_LAND, player.position(), kick.impactPos, kick.kickHoriz, flags);
            }
        } else {
            kick.piercedLanding = true;
            kick.slideVel = kick.kickHoriz.scale(0.42);
            player.setYRot(heroYaw);
            player.setYHeadRot(heroYaw);
            player.setDeltaMovement(kick.slideVel.x, -0.18, kick.slideVel.z);
            player.hurtMarked = true;
            ArsenalPayloads.broadcastRiderKick(sl, player, -1,
                    ArsenalPayloads.RiderKickSync.PHASE_PIERCE_LAND, player.position(), kick.impactPos, kick.kickHoriz, flags);
        }

        // 3. Erupt 3D World-Space Heavy Industrial "01 // RISING IMPACT" Banner + Clean 3-Tier Blackbody Plasma Column!
        double groundY = primaryVictim != null ? primaryVictim.getY() : Math.max(sl.getMinBuildHeight(), kick.impactPos.y - 0.45);
        Vec3 bannerGround = new Vec3(kick.impactPos.x, groundY, kick.impactPos.z);
        ArsenalPayloads.broadcastVfx(sl, "ZEROONE_IMPACT_BANNER", bannerGround,
                bannerGround.add(kick.kickHoriz), 3.35f, 26, 0xD8FF18, 0xFF183C);
        ArsenalPayloads.broadcastVfx(sl, "ELECTRIC_SPARK_BURST", kick.impactPos,
                kick.impactPos.add(0, 0.70, 0), 2.85f, 14, 0xD8FF18, 0xFF183C);

        ArsenalSounds.playAt(sl, kick.impactPos, ArsenalSounds.ZEROONE_RISING_IMPACT, 1.24f, 1.00f);
        scheduleWorldCue(sl, player, 4, "zeroone_kick", kick.impactPos, ArsenalSounds.RAILGUN_LORENTZ_FIRE, 0.54f, 0.78f);
        schedulePlayerCue(sl, player, 7, "zeroone_kick", ArsenalSounds.ZEROONE_ARMOR_SNAP, 0.80f, 0.92f);
    }

    /** Aligns player yaw toward surviving boss/primary target on recovery completion so player never loses sight of the boss! */
    private static void alignFacingToSurvivingTarget(ServerLevel sl, Player player, RiderKickSession kick) {
        if (!kick.piercedLanding) return;
        LivingEntity surviving = resolveLiveTarget(sl, kick.primaryVictimId != null ? kick.primaryVictimId : kick.lockedTargetId);
        if (surviving != null && surviving.distanceToSqr(player) <= 36.0 * 36.0) {
            Vec3 toBoss = surviving.position().subtract(player.position());
            if (toBoss.horizontalDistanceSqr() > 0.09) {
                float bossYaw = (float) Math.toDegrees(Math.atan2(-toBoss.x, toBoss.z));
                player.setYRot(bossYaw);
                player.setYHeadRot(bossYaw);
            }
        }
    }

    /** Verifies both the immediate pierce entry (1.55m behind victim) and slide runway (3.10m behind victim) are safe! */
    private static Vec3 findSafePierceSlideEntry(ServerLevel sl, Player player, Vec3 victimBase, Vec3 horizDir) {
        var dims = player.getDimensions(player.getPose());
        Vec3 midPass = victimBase.add(horizDir.scale(1.10)).add(0, 0.22, 0);
        if (!sl.noCollision(player, dims.makeBoundingBox(midPass).deflate(0.14))) {
            return null;
        }
        double[] entryDists = {1.65, 2.15, 2.75};
        double[] dys = {0.0, 0.55, -0.55, 1.05};
        for (double d : entryDists) {
            for (double dy : dys) {
                Vec3 entry = victimBase.add(horizDir.scale(d)).add(0, dy, 0);
                Vec3 slideEnd = victimBase.add(horizDir.scale(d + 1.35)).add(0, dy, 0);
                if (!sl.noCollision(player, dims.makeBoundingBox(entry).deflate(0.03))) continue;
                if (!sl.noCollision(player, dims.makeBoundingBox(slideEnd).deflate(0.04))) continue;
                if (hasSafeGroundBelow(sl, entry) && hasSafeGroundBelow(sl, slideEnd)) {
                    return entry;
                }
            }
        }
        return null;
    }

    private static boolean hasSafeGroundBelow(ServerLevel sl, Vec3 pos) {
        int bx = Mth.floor(pos.x);
        int bz = Mth.floor(pos.z);
        int startY = Mth.floor(pos.y);
        for (int y = startY; y >= Math.max(sl.getMinBuildHeight(), startY - 4); y--) {
            BlockPos bp = new BlockPos(bx, y, bz);
            if (sl.getFluidState(bp).is(FluidTags.LAVA)) {
                return false;
            }
            BlockState st = sl.getBlockState(bp);
            if (!st.getCollisionShape(sl, bp).isEmpty() || !sl.getFluidState(bp).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private static LivingEntity resolveLiveTarget(ServerLevel sl, UUID id) {
        if (id == null) return null;
        Entity e = sl.getEntity(id);
        return (e instanceof LivingEntity le && le.isAlive()) ? le : null;
    }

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

        ArsenalSounds.playOn(sl, player, ArsenalSounds.ZEROONE_AUTHORIZE, 1.00f, 1.00f);
        enqueue(player, new ScheduledCue(now + 2, "zeroone_henshin", Anchor.HOPPER_ORBIT, 2.0f, Vec3.ZERO,
                ArsenalSounds.ZEROONE_HOPPER_LEAP, 0.84f, 0.95f));
        enqueue(player, new ScheduledCue(now + 3, "zeroone_henshin", Anchor.PLAYER_OVERHEAD, 0f, Vec3.ZERO,
                ArsenalSounds.ZEROONE_ZEA_MATRIX, 0.92f, 1.00f));
        enqueue(player, new ScheduledCue(now + 6, "zeroone_henshin", Anchor.PLAYER_CENTER, 0f, Vec3.ZERO,
                ArsenalSounds.ZEROONE_ARMOR_SNAP, 0.80f, 0.92f));
        enqueue(player, new ScheduledCue(now + 6, "zeroone_henshin", Anchor.HOPPER_ORBIT, 6.2f, Vec3.ZERO,
                ArsenalSounds.ZEROONE_HOPPER_LEAP, 0.86f, 1.05f));
        enqueue(player, new ScheduledCue(now + 10, "zeroone_henshin", Anchor.PLAYER_CENTER, 0f, Vec3.ZERO,
                ArsenalSounds.ZEROONE_ARMOR_SNAP, 0.85f, 1.04f));
        enqueue(player, new ScheduledCue(now + 12, "zeroone_henshin", Anchor.HOPPER_ORBIT, 12.0f, Vec3.ZERO,
                ArsenalSounds.ZEROONE_HOPPER_LEAP, 0.90f, 1.14f));
        enqueue(player, new ScheduledCue(now + 15, "zeroone_henshin", Anchor.PLAYER_CENTER, 0f, Vec3.ZERO,
                ArsenalSounds.ZEROONE_ARMOR_SNAP, 0.88f, 1.16f));
        enqueue(player, new ScheduledCue(now + 17, "zeroone_henshin", Anchor.HOPPER_ORBIT, 17.0f, Vec3.ZERO,
                ArsenalSounds.ZEROONE_HOPPER_LEAP, 0.94f, 1.24f));
        enqueue(player, new ScheduledCue(now + 19, "zeroone_henshin", Anchor.PLAYER_EYE, 0f, Vec3.ZERO,
                ArsenalSounds.ZEROONE_ARMOR_SNAP, 0.96f, 1.28f));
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

    // ==================== 2. V6.4 CANON REIWA ZERO-ONE SIX-ACT RISING IMPACT ====================
    public static void scheduleSixActRiderKick(ServerLevel sl, Player player, ArsenalSpec spec,
                                               LivingEntity lockedTarget, Vec3 initialAimPos,
                                               Vec3 kickHoriz, boolean needsVault, boolean fastMode) {
        long now = sl.getGameTime();
        UUID uid = player.getUUID();
        cancelGroup(uid, "zeroone_kick");

        UUID lockUuid = lockedTarget != null ? lockedTarget.getUUID() : null;
        int lockEntId = lockedTarget != null ? lockedTarget.getId() : -1;
        RiderKickSession session = new RiderKickSession(
                now, spec, lockUuid, lockEntId, player.position(), initialAimPos, kickHoriz, needsVault, fastMode);
        ACTIVE_KICKS.put(uid, session);

        if (needsVault) {
            ArsenalSounds.playOn(sl, player, ArsenalSounds.ZEROONE_HOPPER_LEAP, 0.96f, 1.06f);
            ArsenalSounds.playOn(sl, player, ArsenalSounds.ZEROONE_ARMOR_SNAP, 0.74f, 1.20f);
            double horizDist = new Vec3(initialAimPos.x - player.getX(), 0, initialAimPos.z - player.getZ()).length();
            int flags = ArsenalPayloads.RiderKickSync.packFlags(fastMode, horizDist > 10.0, false, session.vaultTicks);
            ArsenalPayloads.broadcastRiderKick(sl, player, lockEntId,
                    ArsenalPayloads.RiderKickSync.PHASE_LAUNCH_VAULT, player.position(), initialAimPos, initialAimPos, flags);
        } else {
            enterZeaHoverAct(sl, player, session, now);
        }
    }

    public static void scheduleFiveActRiderKick(ServerLevel sl, Player player, ArsenalSpec spec,
                                                LivingEntity lockedTarget, Vec3 initialAimPos,
                                                Vec3 kickHoriz, boolean needsVault) {
        scheduleSixActRiderKick(sl, player, spec, lockedTarget, initialAimPos, kickHoriz, needsVault, false);
    }

    public static void scheduleRiderKick(ServerLevel sl, Player player, ArsenalSpec spec, Set<UUID> initialHits) {
        Vec3 fwd = player.getLookAngle().multiply(1, 0, 1);
        fwd = fwd.lengthSqr() > 1e-4 ? fwd.normalize() : new Vec3(0, 0, 1);
        scheduleSixActRiderKick(sl, player, spec, null, player.position().add(fwd.scale(6.5)), fwd, player.onGround(), false);
    }

    // ==================== 3. STAGGERED DORSAL POD SALVOS & PRE-CHANT GRAND SPELLS ====================

    /** Staggered 6-Funnel Fin Salvo (t = 0..5): launches each beam from dorsal wing pod i in sync with sound! */
    public static void scheduleHiNuFunnelSalvo(ServerLevel sl, Player player, ArsenalSpec spec) {
        cancelGroup(player.getUUID(), "hinu_funnels");
        for (int i = 0; i < 6; i++) {
            final int podIdx = i;
            scheduleTask(sl, player, i, "hinu_funnels", (level, p) -> {
                Vec3 podPos = ArsenalMuzzleHelper.shoulderPod(p, podIdx, 6);
                Vec3 aimTarget = p.getEyePosition().add(p.getLookAngle().normalize().scale(28.0));
                Vec3 dir = aimTarget.subtract(podPos).normalize();
                var proj = ArsenalEntities.PROJECTILE.get().create(level);
                if (proj != null) {
                    proj.moveTo(podPos.x, podPos.y, podPos.z, p.getYRot(), p.getXRot());
                    proj.configure(p, "hi_nu_shield_wing", "coil_bolt", spec.tier(), (float) (spec.baseDamage() * 0.25), 55, 0);
                    proj.setDeltaMovement(dir.scale(3.6));
                    level.addFreshEntity(proj);
                }
                ArsenalPayloads.broadcastVfx(level, "MUZZLE_FLASH", podPos, podPos.add(dir.scale(0.65)),
                        0.32f, 4, 0x4EEBFF, 0xFFFFFF);
                ArsenalSounds.playAt(level, podPos, ArsenalSounds.PULSE_HELIX_FIRE, 0.72f, 1.08f + podIdx * 0.05f);
            });
        }
    }

    /** Staggered 4-Pod Ripple Missile Salvo (t = 3, 5, 7, 9) from dorsal A.A.A. shoulder pods! */
    public static void scheduleAaaMissileSalvo(ServerLevel sl, Player player, ArsenalSpec spec) {
        cancelGroup(player.getUUID(), "aaa_salvo");
        int[] yawOffsets = {-9, 9, -5, 5};
        for (int i = 0; i < 4; i++) {
            final int podIdx = i;
            final int yawSpread = yawOffsets[i];
            scheduleTask(sl, player, 3 + i * 2, "aaa_salvo", (level, p) -> {
                Vec3 podPos = ArsenalMuzzleHelper.shoulderPod(p, podIdx, 4);
                Vec3 dir = Vec3.directionFromRotation(p.getXRot() - 2.0f, p.getYRot() + yawSpread);
                var proj = ArsenalEntities.PROJECTILE.get().create(level);
                if (proj != null) {
                    proj.moveTo(podPos.x, podPos.y, podPos.z, p.getYRot(), p.getXRot());
                    proj.configure(p, "aaa_exosuit", "pulse_missile", spec.tier(), (float) (spec.baseDamage() * 0.35), 70, 0);
                    proj.setDeltaMovement(dir.scale(2.85));
                    level.addFreshEntity(proj);
                }
                ArsenalPayloads.broadcastVfx(level, "MUZZLE_FLASH", podPos, podPos.add(dir.scale(0.70)),
                        0.38f, 4, 0xFF9638, 0x7AD8F0);
                ArsenalSounds.playAt(level, podPos, ArsenalSounds.PULSE_HELIX_FIRE, 0.74f, 0.96f + podIdx * 0.08f);
            });
        }
    }

    /**
     * Multi-stage Original Grimoire Grand Cathedral Spell:
     * - t = 0: Chant chime + chapter-distinct warning seal at target ground.
     * - t = 3: Synchronized thunderous strike detonation + distinct 3D chapter VFX!
     */
    public static void scheduleOriginalGrimoireStrike(ServerLevel sl, Player player, Vec3 target, int mode, ArsenalSpec spec) {
        ArsenalSounds.playOn(sl, player, ArsenalSounds.BABYLON_GATE_CHIME, 0.92f, 1.05f + mode * 0.10f);
        double radius = mode == 2 ? 7.5 : 5.5;
        if (mode == 0) {
            ArsenalPayloads.broadcastVfx(sl, "HOLY_CROSS", target, target.add(0, 1.8, 0), 3.6f, 18, 0xFFF09E, 0x8AE0FF);
        } else if (mode == 1) {
            ArsenalPayloads.broadcastVfx(sl, "BAGUA_FLASH", target, target.add(0, 1.2, 0), 3.8f, 18, 0xFF5832, 0xFFD25A);
        } else {
            ArsenalPayloads.broadcastVfx(sl, "ROSE_WINDOW_ARRAY", target, target.add(0, 0.4, 0), 5.2f, 22, 0x8AC8FF, 0xE6A8FF);
        }

        float pillarPitch = mode == 0 ? 1.04f : (mode == 1 ? 0.88f : 1.16f);
        scheduleTask(sl, player, 3, "grimoire_strike", (level, p) -> {
            ArsenalSounds.playAt(level, target, ArsenalSounds.EXCALIBUR_TORRENT, 1.12f, pillarPitch);
            for (LivingEntity foe : level.getEntitiesOfClass(LivingEntity.class, new AABB(target, target).inflate(radius),
                    e -> e != p && e.isAlive() && !e.isAlliedTo(p))) {
                float dmg = ArsenalBalanceCap.clampDamage(spec.tier(), spec.baseDamage(), p, foe);
                if (mode == 1) foe.igniteForSeconds(6);
                float sh = BioHumArsenalBridge.getHumShield(foe);
                if (sh > 0) BioHumArsenalBridge.setHumShield(foe, Math.max(0, sh - dmg * 0.6f));
                foe.invulnerableTime = 0;
                foe.hurt(level.damageSources().indirectMagic(p, p), dmg);
            }
            if (mode == 0) {
                ArsenalPayloads.broadcastVfx(level, "GRIMOIRE_PILLAR", target.add(0, 14.0, 0), target, (float) radius, 28, 0xFFF09E, 0x8AE0FF);
            } else if (mode == 1) {
                ArsenalPayloads.broadcastVfx(level, "BABYLON_PILLAR_BURST", target, target.add(0, 9.5, 0), 4.2f, 26, 0xFF4824, 0xFFD25A);
                ArsenalPayloads.broadcastVfx(level, "RUNE_BURST", target.add(0, 1.4, 0), target.add(0, 3.0, 0), 3.2f, 22, 0xFF5832, 0xFFE680);
            } else {
                ArsenalPayloads.broadcastVfx(level, "GRIMOIRE_STARFALL", target.add(0, 12.0, 0), target, (float) radius, 30, 0x8AC8FF, 0xFFF2B8);
            }
        });
        scheduleWorldCue(sl, player, 14, "grimoire", target.add(0, 3.0, 0), ArsenalSounds.BABYLON_GATE_CHIME, 0.70f, 0.88f);
    }

    // ==================== 4. LEGENDARY WEAPONS: LEFT-CLICK SWING, MELEE HIT & ACTIVE FIRE ====================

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

    public static void scheduleExcaliburTorrent(ServerLevel sl, Player player, Vec3 start, Vec3 look) {
        ArsenalSounds.playOn(sl, player, ArsenalSounds.HOLY_BLADE_SLASH, 1.00f, 1.18f);
        ArsenalSounds.playOn(sl, player, ArsenalSounds.BABYLON_GATE_CHIME, 0.85f, 1.22f);
        scheduleWorldCue(sl, player, 3, "excalibur", start.add(look.scale(3.0)), ArsenalSounds.EXCALIBUR_TORRENT, 1.18f, 1.00f);
        scheduleWorldCue(sl, player, 10, "excalibur", start.add(look.scale(14.0)), ArsenalSounds.EXCALIBUR_TORRENT, 0.75f, 1.16f);
        scheduleWorldCue(sl, player, 18, "excalibur", start.add(look.scale(26.0)), ArsenalSounds.EXCALIBUR_TORRENT, 0.62f, 1.28f);
        schedulePlayerCue(sl, player, 24, "excalibur", ArsenalSounds.BABYLON_GATE_CHIME, 0.65f, 0.92f);
    }

    public static void scheduleFiveOverRailgun(ServerLevel sl, Player player, Vec3 start, Vec3 look) {
        ArsenalSounds.playOn(sl, player, ArsenalSounds.RAILGUN_COIN_FLICK, 0.96f, 1.05f);
        scheduleWorldCue(sl, player, 2, "railgun", start.add(look.scale(1.2)), ArsenalSounds.RAILGUN_LORENTZ_FIRE, 1.15f, 1.00f);
        scheduleWorldCue(sl, player, 6, "railgun", start.add(look.scale(14.0)), ArsenalSounds.RAILGUN_LORENTZ_FIRE, 0.80f, 0.82f);
        schedulePlayerCue(sl, player, 12, "railgun", ArsenalSounds.ZEROONE_ZEA_MATRIX, 0.48f, 1.62f);
    }

    public static void scheduleBabylonPortalArray(ServerLevel sl, Player player, Vec3 backArrayCenter) {
        ArsenalSounds.playAt(sl, backArrayCenter, ArsenalSounds.BABYLON_GATE_CHIME, 1.00f, 0.95f);
        scheduleWorldCue(sl, player, 2, "babylon", backArrayCenter, ArsenalSounds.BABYLON_GATE_CHIME, 0.82f, 1.24f);
        scheduleWorldCue(sl, player, 5, "babylon", backArrayCenter, ArsenalSounds.BABYLON_GATE_CHIME, 0.65f, 1.48f);
    }

    public static void scheduleTimeStopWatch(ServerLevel sl, Player player) {
        Vec3 center = player.position().add(0, 1.1, 0);
        int[] tickDelays = {0, 1, 2, 4};
        float[] tickPitches = {1.68f, 1.44f, 1.18f, 0.90f};
        for (int i = 0; i < tickDelays.length; i++) {
            scheduleWorldCue(sl, player, tickDelays[i], "chronos", center,
                    ArsenalSounds.RAILGUN_COIN_FLICK, 0.62f, tickPitches[i]);
        }
        scheduleWorldCue(sl, player, 5, "chronos", center, ArsenalSounds.SPATIAL_CHRONOS_PULSE, 1.12f, 0.78f);
        schedulePlayerCue(sl, player, 62, "chronos", ArsenalSounds.RAILGUN_COIN_FLICK, 0.52f, 0.95f);
        schedulePlayerCue(sl, player, 65, "chronos", ArsenalSounds.RAILGUN_COIN_FLICK, 0.56f, 1.22f);
        schedulePlayerCue(sl, player, 68, "chronos", ArsenalSounds.RAILGUN_COIN_FLICK, 0.62f, 1.52f);
        schedulePlayerCue(sl, player, 70, "chronos", ArsenalSounds.BABYLON_GATE_CHIME, 0.86f, 1.18f);
    }

    public static void schedulePhaseCleaverSlash(ServerLevel sl, LivingEntity attacker, Vec3 scarMid) {
        ArsenalSounds.playOn(sl, attacker, ArsenalSounds.HOLY_BLADE_SLASH, 0.92f, 0.74f);
        ArsenalSounds.playAt(sl, scarMid, ArsenalSounds.SPATIAL_CHRONOS_PULSE, 0.95f, 1.16f);
        if (attacker instanceof Player p) {
            scheduleWorldCue(sl, p, 5, "phase_cleaver", scarMid, ArsenalSounds.BABYLON_GATE_CHIME, 0.58f, 1.55f);
            scheduleWorldCue(sl, p, 12, "phase_cleaver", scarMid, ArsenalSounds.SPATIAL_CHRONOS_PULSE, 0.52f, 0.68f);
        }
    }

    public static void scheduleNanasenSlash(ServerLevel sl, Player player) {
        ArsenalSounds.playOn(sl, player, ArsenalSounds.CYBER_KATANA_SLASH, 0.96f, 1.14f);
        schedulePlayerCue(sl, player, 2, "nanasen", ArsenalSounds.CYBER_KATANA_SLASH, 0.68f, 1.44f);
        schedulePlayerCue(sl, player, 4, "nanasen", ArsenalSounds.CYBER_KATANA_SLASH, 0.64f, 1.62f);
        schedulePlayerCue(sl, player, 6, "nanasen", ArsenalSounds.CYBER_KATANA_SLASH, 0.58f, 1.78f);
        schedulePlayerCue(sl, player, 11, "nanasen", ArsenalSounds.RAILGUN_COIN_FLICK, 0.58f, 0.72f);
    }

    public static void scheduleOriginalGrimoireSpell(ServerLevel sl, Player player, Vec3 target, int mode) {
        ArsenalSounds.playOn(sl, player, ArsenalSounds.BABYLON_GATE_CHIME, 0.92f, 1.05f + mode * 0.10f);
        float pillarPitch = mode == 0 ? 1.04f : (mode == 1 ? 0.88f : 1.16f);
        scheduleWorldCue(sl, player, 3, "grimoire", target, ArsenalSounds.EXCALIBUR_TORRENT, 1.12f, pillarPitch);
        scheduleWorldCue(sl, player, 14, "grimoire", target.add(0, 3.0, 0), ArsenalSounds.BABYLON_GATE_CHIME, 0.70f, 0.88f);
    }
}
