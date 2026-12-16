package cn.academy.port.arsenal.client;

import cn.academy.port.arsenal.ArsenalPayloads;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoObjectRenderer;
import software.bernie.geckolib.util.GeckoLibUtil;
import software.bernie.geckolib.util.RenderUtil;

/**
 * V6.4 Canon Reiwa Kamen Rider Zero-One (Rising Hopper) Tokusatsu Henshin, 6-Act RISING IMPACT & Dynamic Camera Director:
 * 1. Henshin Sequence (0..26 ticks): 3D Faceted Holographic Origami Rising Hopper leaps in a 3-bounce spiral orbit,
 *    vaults onto the chest, and splits into armor plates that snap onto each limb with staggered spring timing.
 * 2. Six-Act RISING IMPACT Choreography (B-Tempo 2.20s / W-Held Combat Fast-Pursuit 1.20s):
 *    - Act 1 (Vault Launch): Smooth gravity-decelerated Hopper leap + staggered thin origami hexagonal jump pads.
 *    - Act 2 (Zea Time-Dilation Hover): 0.50s apex micro-gravity hover + Progrise Key belt push + 2.45x Faceted Origami
 *      Giant Rising Hopper co-charge + 3D Zea tactical trajectory prediction polyline.
 *    - Act 3 (Smart Adaptive Air-Ricochet): Single lateral mid-air hex-pad rebound (<=10m) or automatic Z-shaped
 *      left-right dual hex-pad rebound (>10m) with sharp angle change + 3-frame translucent skeletal optical afterimages!
 *    - Act 4 (52-deg Controlled Plasma Spear Dive): Eye-readable ~1.38 b/t homing spear dive + 3 skeletal optical ghosts
 *      + Giant Origami Hopper fusing into double-shell Fresnel & 4-blade helical plasma drill!
 *    - Act 5 (0.50s Chest-Contact Spiral Armor-Break Drill Lock): Active 10-tick boot-to-chest drill struggle shattering
 *      3 concentric hexagonal Zea armor-analysis rings one by one with high-voltage crimson/lime arcs.
 *    - Act 6 (Physical Deceleration Slide Hero Crouch / Wall-Safe 360-deg Vault Flip): Ground-skimming one-knee slide stop
 *      in front of the heavy industrial "01 // RISING IMPACT" 3D banner + 0.40s 8% Tokusatsu Cinema Letterbox + tick-4 Action-Cancel!
 */
public final class ZeroOneMorphRenderer {
    private static final int HENSHIN_DURATION_TICKS = 26;
    private static final long MAX_KICK_TOTAL_TICKS = 72L;

    private record PoseSnapshot(
            Vec3 worldPos,
            long sampleTick,
            int phase,
            float phaseAge,
            float kickYaw,
            Vec3 kickDir
    ) {}

    private static final class ClientKickState {
        final long kickStartTick;
        long phaseStartTick;
        int phase;
        int targetId;
        int flags;
        Vec3 origin;
        Vec3 targetPos;
        Vec3 auxPos;
        Vec3 kickDir;
        Vec3 kickHoriz;
        Vec3 lastFootWorldPos;
        long lastTrailTick = -1L;
        long lastGhostSampleTick = -1L;
        long climaxStartTick = -1L;
        boolean cancelPacketSent = false;
        final Deque<PoseSnapshot> ghostHistory = new ArrayDeque<>(8);

        ClientKickState(long now, ArsenalPayloads.RiderKickSync sync, Player player) {
            this.kickStartTick = now;
            this.phaseStartTick = now;
            this.phase = sync.phase();
            this.targetId = sync.targetId();
            this.flags = sync.flags();
            this.origin = sync.origin();
            this.targetPos = sync.targetPos();
            this.auxPos = sync.auxPos();
            if (isClimaxPhase(sync.phase())) {
                this.climaxStartTick = now;
            }
            updateVectors(sync.origin(), sync.targetPos(), player);
        }

        void updatePhase(long now, ArsenalPayloads.RiderKickSync sync, Player player) {
            this.phase = sync.phase();
            this.phaseStartTick = now;
            this.flags = sync.flags();
            if (sync.targetId() >= 0) {
                this.targetId = sync.targetId();
            }
            this.origin = sync.origin();
            this.targetPos = sync.targetPos();
            this.auxPos = sync.auxPos();
            if (isClimaxPhase(sync.phase()) && this.climaxStartTick < 0L) {
                this.climaxStartTick = now;
            }
            updateVectors(sync.origin(), sync.targetPos(), player);
        }

        boolean fastMode() {
            return (flags & ArsenalPayloads.RiderKickSync.FLAG_FAST_MODE) != 0;
        }

        boolean dualRicochet() {
            return (flags & ArsenalPayloads.RiderKickSync.FLAG_DUAL_RICOCHET) != 0;
        }

        boolean cinemaLetterbox() {
            return (flags & ArsenalPayloads.RiderKickSync.FLAG_CINEMA_LETTERBOX) != 0;
        }

        float recoveryDurationTicks() {
            int packed = (flags >>> 8) & 0xFF;
            if (isClimaxPhase(phase) && packed >= 4) {
                return packed + 2.0f;
            }
            return fastMode() ? 8.0f : 12.0f;
        }

        void pushGhostSnapshot(Vec3 pos, long now, float phaseAge) {
            if (!ghostHistory.isEmpty()) {
                PoseSnapshot newest = ghostHistory.peekFirst();
                if (newest != null && newest.worldPos.distanceToSqr(pos) < 0.14) {
                    return;
                }
            }
            while (ghostHistory.size() >= 6) {
                ghostHistory.removeLast();
            }
            float yaw = (float) Math.toDegrees(Math.atan2(-kickHoriz.x, kickHoriz.z));
            ghostHistory.addFirst(new PoseSnapshot(pos, now, phase, phaseAge, yaw, kickDir));
        }

        void updateVectors(Vec3 from, Vec3 to, Player player) {
            Vec3 delta = to.subtract(from);
            if (this.phase == ArsenalPayloads.RiderKickSync.PHASE_PIERCE_LAND) {
                delta = from.subtract(to);
            } else if (this.phase == ArsenalPayloads.RiderKickSync.PHASE_VAULT_LAND) {
                delta = to.subtract(from);
            }
            if (delta.lengthSqr() > 1e-4) {
                this.kickDir = delta.normalize();
            } else if (this.kickDir == null) {
                this.kickDir = player != null ? player.getLookAngle().normalize() : new Vec3(0, -0.6, 0.8).normalize();
            }
            Vec3 flat = new Vec3(delta.x, 0, delta.z);
            if (flat.lengthSqr() > 1e-4) {
                this.kickHoriz = flat.normalize();
            } else if (this.kickHoriz == null) {
                Vec3 pFlat = player != null ? player.getLookAngle().multiply(1, 0, 1) : new Vec3(0, 0, 1);
                this.kickHoriz = pFlat.lengthSqr() > 1e-4 ? pFlat.normalize() : new Vec3(0, 0, 1);
            }
        }
    }

    private static boolean isRicochetPhase(int phase) {
        return phase == ArsenalPayloads.RiderKickSync.PHASE_AIR_RICOCHET_1
                || phase == ArsenalPayloads.RiderKickSync.PHASE_AIR_RICOCHET_2;
    }

    private static boolean isClimaxPhase(int phase) {
        return phase == ArsenalPayloads.RiderKickSync.PHASE_PIERCE_LAND
                || phase == ArsenalPayloads.RiderKickSync.PHASE_VAULT_LAND;
    }

    private static final Map<Integer, Boolean> ACTIVE_FORMS = new ConcurrentHashMap<>();
    private static final Map<Integer, Long> HENSHIN_START_TICK = new ConcurrentHashMap<>();
    private static final Map<Integer, ClientKickState> ACTIVE_KICKS = new ConcurrentHashMap<>();

    // Local Player Tokusatsu Camera Director State
    private static CameraType savedCameraType = null;
    private static boolean cameraCutActive = false;
    private static boolean userOverrodePerspective = false;
    private static boolean camAnglesInitialized = false;
    private static float smoothedCamYaw = 0.0f;
    private static float smoothedCamPitch = 12.0f;
    private static float smoothedCamRoll = 0.0f;
    private static float smoothedCamDist = 4.0f;

    private static final ResourceLocation GEO_LOC =
            ResourceLocation.fromNamespaceAndPath("academy", "geo/arsenal/zeroone_rider_form.geo.json");
    private static final ResourceLocation TEX_LOC =
            ResourceLocation.fromNamespaceAndPath("academy", "textures/arsenal/phase999/zeroone_rider_form.png");
    private static final ResourceLocation ANIM_LOC =
            ResourceLocation.fromNamespaceAndPath("academy", "animations/arsenal/zeroone_rider_form.animation.json");

    private static final FormAnimatable ANIMATABLE = new FormAnimatable();
    private static ZeroOneObjectRenderer renderer;

    private ZeroOneMorphRenderer() {}

    public static void onSync(ArsenalPayloads.RiderFormSync sync) {
        onSync(sync.entityId(), sync.active());
    }

    public static void onSync(int entityId, boolean active) {
        Minecraft mc = Minecraft.getInstance();
        var level = mc.level;
        long now = level != null ? level.getGameTime() : 0L;
        if (active) {
            boolean wasActive = Boolean.TRUE.equals(ACTIVE_FORMS.put(entityId, Boolean.TRUE));
            if (!wasActive) {
                HENSHIN_START_TICK.put(entityId, now);
            }
        } else {
            ACTIVE_FORMS.remove(entityId);
            HENSHIN_START_TICK.remove(entityId);
            ACTIVE_KICKS.remove(entityId);
            if (mc.player != null && mc.player.getId() == entityId) {
                restoreOriginalCamera();
            }
        }
    }

    public static void onKickSync(ArsenalPayloads.RiderKickSync sync) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();

        if (sync.phase() == ArsenalPayloads.RiderKickSync.PHASE_CANCEL_END) {
            ACTIVE_KICKS.remove(sync.entityId());
            if (mc.player != null && mc.player.getId() == sync.entityId()) {
                restoreOriginalCamera();
            }
            return;
        }

        Entity ent = mc.level.getEntity(sync.entityId());
        Player kicker = ent instanceof Player p ? p : null;

        ClientKickState existing = ACTIVE_KICKS.get(sync.entityId());
        boolean isNewKick = (sync.phase() == ArsenalPayloads.RiderKickSync.PHASE_LAUNCH_VAULT)
                || (sync.phase() == ArsenalPayloads.RiderKickSync.PHASE_ZEA_APEX
                && (existing == null || now - existing.kickStartTick > 14L));

        if (isNewKick || existing == null) {
            ClientKickState fresh = new ClientKickState(now, sync, kicker);
            ACTIVE_KICKS.put(sync.entityId(), fresh);
            if (mc.player != null && mc.player.getId() == sync.entityId()) {
                beginTokusatsuCameraCut(mc, fresh);
            }
        } else {
            if (kicker != null && (isRicochetPhase(existing.phase)
                    || existing.phase == ArsenalPayloads.RiderKickSync.PHASE_SPEAR_DIVE)) {
                existing.pushGhostSnapshot(kicker.position(), now, (float) (now - existing.phaseStartTick));
            }
            existing.updatePhase(now, sync, kicker);
            if (mc.player != null && mc.player.getId() == sync.entityId() && cameraCutActive && !userOverrodePerspective) {
                float baseYaw = (float) Math.toDegrees(Math.atan2(-existing.kickHoriz.x, existing.kickHoriz.z));
                // Editorial Tokusatsu Impact Cut right on Act 6 detonation!
                if (sync.phase() == ArsenalPayloads.RiderKickSync.PHASE_PIERCE_LAND) {
                    smoothedCamYaw = baseYaw + 156.0f;
                    smoothedCamPitch = 6.6f;
                    smoothedCamRoll = 1.6f;
                    smoothedCamDist = 4.30f;
                } else if (sync.phase() == ArsenalPayloads.RiderKickSync.PHASE_VAULT_LAND) {
                    smoothedCamYaw = baseYaw + 24.0f;
                    smoothedCamPitch = 12.2f;
                    smoothedCamRoll = 0.0f;
                    smoothedCamDist = 4.25f;
                }
            }
        }
    }

    public static void notifyHenshinCue(Vec3 pos, long gameTime) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        for (Player p : level.players()) {
            if (p.position().distanceToSqr(pos) < 4.5) {
                HENSHIN_START_TICK.put(p.getId(), gameTime);
            }
        }
    }

    public static void notifyRiderKickCue(Vec3 from, Vec3 to, long gameTime) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        for (Player p : level.players()) {
            if (isActive(p.getId()) && p.position().add(0, 1.0, 0).distanceToSqr(from) < 9.0
                    && !ACTIVE_KICKS.containsKey(p.getId())) {
                var synth = new ArsenalPayloads.RiderKickSync(
                        p.getId(), -1, ArsenalPayloads.RiderKickSync.PHASE_SPEAR_DIVE, from, to);
                ACTIVE_KICKS.put(p.getId(), new ClientKickState(gameTime, synth, p));
            }
        }
    }

    public static boolean isActive(int entityId) {
        return Boolean.TRUE.equals(ACTIVE_FORMS.get(entityId));
    }

    public static boolean isKickInProgress(int entityId) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return false;
        ClientKickState ks = ACTIVE_KICKS.get(entityId);
        return ks != null && !isKickExpired(ks, mc.level.getGameTime(), 0.0f);
    }

    /**
     * Returns 0.0..1.0 animation progress for the Act 6 0.40s (8-tick) Tokusatsu 8% Cinema Letterbox cut-in!
     */
    public static float getLocalCinemaLetterboxFrac(float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return 0.0f;
        ClientKickState ks = ACTIVE_KICKS.get(mc.player.getId());
        if (ks == null || !isClimaxPhase(ks.phase) || !ks.cinemaLetterbox() || ks.climaxStartTick < 0L) {
            return 0.0f;
        }
        float age = (mc.level.getGameTime() - ks.climaxStartTick) + partialTick;
        if (age < 0.0f || age >= 8.6f) return 0.0f;
        if (age < 1.2f) {
            float t = age / 1.2f;
            return t * t * (3.0f - 2.0f * t);
        }
        if (age <= 6.2f) {
            return 1.0f;
        }
        float out = 1.0f - (age - 6.2f) / 2.4f;
        return Mth.clamp(out * out * (3.0f - 2.0f * out), 0.0f, 1.0f);
    }

    /** Checks if local player is in the cancelable Act 6 recovery window and pressed move/jump/attack. */
    public static boolean shouldSendLocalRecoveryCancel(Minecraft mc) {
        if (mc.player == null || mc.level == null) return false;
        ClientKickState ks = ACTIVE_KICKS.get(mc.player.getId());
        if (ks == null || ks.cancelPacketSent || !isClimaxPhase(ks.phase)) return false;
        long recAge = mc.level.getGameTime() - ks.phaseStartTick;
        int minCancel = ks.fastMode() ? 2 : 4;
        if (recAge < minCancel) return false;
        var in = mc.player.input;
        boolean moveOrJump = in != null && (in.up || in.down || in.left || in.right || in.jumping);
        boolean attackOrUse = mc.options.keyAttack.isDown();
        if (moveOrJump || attackOrUse) {
            ks.cancelPacketSent = true;
            return true;
        }
        return false;
    }

    public static void clearAll() {
        restoreOriginalCamera();
        ACTIVE_FORMS.clear();
        HENSHIN_START_TICK.clear();
        ACTIVE_KICKS.clear();
    }

    private static boolean isKickExpired(ClientKickState ks, long now, float partial) {
        float totalAge = (now - ks.kickStartTick) + partial;
        if (totalAge > MAX_KICK_TOTAL_TICKS || totalAge < -5.0f) {
            return true;
        }
        if (isClimaxPhase(ks.phase)) {
            float postAge = (now - ks.phaseStartTick) + partial;
            return postAge >= ks.recoveryDurationTicks();
        }
        return false;
    }

    // ==================== AUTOMATIC 3RD-PERSON 6-ACT TOKUSATSU CAMERA DIRECTOR ====================

    private static void beginTokusatsuCameraCut(Minecraft mc, ClientKickState ks) {
        if (mc.player == null || mc.options == null) return;
        userOverrodePerspective = false;
        if (!cameraCutActive) {
            savedCameraType = mc.options.getCameraType();
            cameraCutActive = true;
            camAnglesInitialized = false;
        }
        if (mc.options.getCameraType() != CameraType.THIRD_PERSON_BACK) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        float baseYaw = (float) Math.toDegrees(Math.atan2(-ks.kickHoriz.x, ks.kickHoriz.z));
        smoothedCamYaw = baseYaw + 30.0f;
        smoothedCamPitch = 10.5f;
        smoothedCamRoll = -2.2f;
        smoothedCamDist = savedCameraType == CameraType.FIRST_PERSON ? 2.0f : 3.9f;
        camAnglesInitialized = true;
    }

    public static void restoreOriginalCamera() {
        Minecraft mc = Minecraft.getInstance();
        if (cameraCutActive && savedCameraType != null && mc.options != null) {
            mc.options.setCameraType(savedCameraType);
        }
        cameraCutActive = false;
        savedCameraType = null;
        userOverrodePerspective = false;
        camAnglesInitialized = false;
    }

    /** Ticked every client tick from ArsenalClientInit for perspective restoration, afterimage sampling & wake trail. */
    public static void tickClient() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            if (cameraCutActive) {
                restoreOriginalCamera();
            }
            return;
        }
        long now = mc.level.getGameTime();

        for (var entry : ACTIVE_KICKS.entrySet()) {
            ClientKickState ks = entry.getValue();
            if (isKickExpired(ks, now, 0.0f)) {
                ACTIVE_KICKS.remove(entry.getKey());
                if (entry.getKey() == mc.player.getId()) {
                    restoreOriginalCamera();
                }
                continue;
            }
            Entity e = mc.level.getEntity(entry.getKey());
            if (!(e instanceof Player p) || !p.isAlive() || !isActive(p.getId())) {
                ACTIVE_KICKS.remove(entry.getKey());
                if (entry.getKey() == mc.player.getId()) {
                    restoreOriginalCamera();
                }
                continue;
            }
            // Refresh live target tracking during Act 2 & Act 4 dive
            if (ks.targetId >= 0 && ks.phase == ArsenalPayloads.RiderKickSync.PHASE_SPEAR_DIVE) {
                Entity tgt = mc.level.getEntity(ks.targetId);
                if (tgt != null && tgt.isAlive()) {
                    ks.targetPos = tgt.getBoundingBox().getCenter();
                    ks.updateVectors(p.position(), ks.targetPos, p);
                }
            }

            // Record 3-frame translucent skeletal optical afterimage poses throughout Act 3 Ricochet & Act 4 Dive!
            if ((isRicochetPhase(ks.phase) || ks.phase == ArsenalPayloads.RiderKickSync.PHASE_SPEAR_DIVE)
                    && ks.lastGhostSampleTick != now) {
                ks.lastGhostSampleTick = now;
                ks.pushGhostSnapshot(p.position(), now, (float) (now - ks.phaseStartTick));
            }

            // Emit live 20Hz foot-tracked 3-tier plasma wake during Act 3 Ricochet & Act 4 Spear Dive
            if ((isRicochetPhase(ks.phase) || ks.phase == ArsenalPayloads.RiderKickSync.PHASE_SPEAR_DIVE)
                    && ks.lastTrailTick != now) {
                ks.lastTrailTick = now;
                Vec3 curFoot = p.position().add(0, 0.62, 0).add(ks.kickHoriz.scale(0.94));
                if (ks.lastFootWorldPos != null && ks.lastFootWorldPos.distanceToSqr(curFoot) > 0.04) {
                    ArsenalWorldVfxRenderer.enqueueLocal("ZEROONE_KICK_TRAIL",
                            ks.lastFootWorldPos, curFoot, isRicochetPhase(ks.phase) ? 0.24f : 0.34f,
                            9, 0xD8FF18, 0xFF183C);
                }
                ks.lastFootWorldPos = curFoot;
            }
        }

        if (cameraCutActive) {
            ClientKickState localKs = ACTIVE_KICKS.get(mc.player.getId());
            if (localKs == null || !mc.player.isAlive() || !isActive(mc.player.getId())
                    || isKickExpired(localKs, now, 0.0f)) {
                restoreOriginalCamera();
                return;
            }
            if (mc.options.getCameraType() != CameraType.THIRD_PERSON_BACK) {
                userOverrodePerspective = true;
                cameraCutActive = false;
                savedCameraType = null;
            }
        }
    }

    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        ClientKickState ks = ACTIVE_KICKS.get(mc.player.getId());
        if (ks == null) return;

        long now = mc.level.getGameTime();
        float partial = (float) event.getPartialTick();
        if (isKickExpired(ks, now, partial)) return;

        float phaseAge = Math.max(0.0f, (now - ks.phaseStartTick) + partial);

        if (!cameraCutActive || userOverrodePerspective || mc.options.getCameraType().isFirstPerson()) {
            if (ks.phase == ArsenalPayloads.RiderKickSync.PHASE_SPEAR_DIVE) {
                event.setRoll(event.getRoll() - 4.0f);
            } else if (ks.phase == ArsenalPayloads.RiderKickSync.PHASE_DRILL_LOCK) {
                float shake = Mth.sin(phaseAge * 9.5f) * 0.65f;
                event.setPitch(event.getPitch() + shake);
                event.setRoll(event.getRoll() + shake * 0.7f);
            }
            return;
        }

        float baseYaw = (float) Math.toDegrees(Math.atan2(-ks.kickHoriz.x, ks.kickHoriz.z));
        float targetYaw;
        float targetPitch;
        float targetRoll;
        float targetDist;
        float lerpFactor = 0.25f;

        switch (ks.phase) {
            case ArsenalPayloads.RiderKickSync.PHASE_LAUNCH_VAULT -> {
                // Act 1: Rising side-elevation Hopper jump tracking shot
                float dur = ks.fastMode() ? 4.0f : 7.0f;
                float p = Mth.clamp(phaseAge / dur, 0.0f, 1.0f);
                targetYaw = baseYaw + Mth.lerp(p, 30.0f, 64.0f);
                targetPitch = Mth.lerp(p, 9.5f, 16.5f);
                targetRoll = -3.0f * p;
                targetDist = Mth.lerp(p, 3.6f, 5.05f);
            }
            case ArsenalPayloads.RiderKickSync.PHASE_ZEA_APEX -> {
                // Act 2 (0.50s): Majestic 66-deg Side-3/4 Zea Time-Dilation Hover + Origami Giant Hopper + Trajectory Frame!
                float hoverDrift = Mth.sin(phaseAge * 0.35f) * 1.8f;
                targetYaw = baseYaw + 66.0f + hoverDrift;
                targetPitch = 16.8f;
                targetRoll = -3.4f;
                targetDist = 5.25f;
                lerpFactor = 0.22f;
            }
            case ArsenalPayloads.RiderKickSync.PHASE_AIR_RICOCHET_1 -> {
                // Act 3A: Dynamic whip-pan tracking first lateral mid-air hex-pad rebound!
                targetYaw = baseYaw + 46.0f;
                targetPitch = 18.5f;
                targetRoll = -4.8f;
                targetDist = 4.65f;
                lerpFactor = 0.32f;
            }
            case ArsenalPayloads.RiderKickSync.PHASE_AIR_RICOCHET_2 -> {
                // Act 3B: Opposite banking whip-pan framing Z-shaped second mid-air hex-pad rebound!
                targetYaw = baseYaw - 42.0f;
                targetPitch = 19.5f;
                targetRoll = 4.8f;
                targetDist = 4.60f;
                lerpFactor = 0.32f;
            }
            case ArsenalPayloads.RiderKickSync.PHASE_SPEAR_DIVE -> {
                // Act 4: Authentic TV Tokusatsu 74..88-deg Side-Profile Diagonal Spear-Dive Tracking Cam!
                // Zero foreshortening: frames the full 56-deg diagonal side-kick silhouette, front Driver armor, & 3 trailing ghosts!
                float whip = Mth.clamp(phaseAge / 2.6f, 0.0f, 1.0f);
                float divePitch = (float) -Math.toDegrees(Math.asin(Mth.clamp(ks.kickDir.y, -0.95, 0.95)));
                targetYaw = baseYaw + Mth.lerp(whip, 74.0f, 88.0f);
                targetPitch = Mth.clamp(divePitch * 0.36f, 9.5f, 17.5f);
                targetRoll = -4.2f;
                targetDist = 3.85f;
                lerpFactor = 0.38f;
            }
            case ArsenalPayloads.RiderKickSync.PHASE_DRILL_LOCK -> {
                // Act 5 (0.50s): Side/Front-3/4 (90..102-deg) Impact Profile Zoom framing boot-to-chest spiral drill & 3 shattering hex rings!
                float drillDur = ks.fastMode() ? 5.0f : 10.0f;
                float prog = Mth.clamp(phaseAge / drillDur, 0.0f, 1.0f);
                float beatEnv = (float) Math.abs(Math.sin(prog * Math.PI * 3.0));
                float shake = Mth.sin(phaseAge * 10.5f) * (0.45f + 0.45f * beatEnv);
                targetYaw = baseYaw + Mth.lerp(prog, 90.0f, 102.0f) + shake;
                targetPitch = 9.2f - shake * 0.40f;
                targetRoll = -1.8f + shake * 0.5f;
                targetDist = Mth.lerp(prog, 3.35f, 2.82f);
                lerpFactor = 0.42f;
            }
            default -> {
                // Act 6: Low-Angle Front-3/4 Deceleration Slide Hero Crouch + "01 // RISING IMPACT" Banner -> Smooth Glide Return
                boolean pierced = ks.phase == ArsenalPayloads.RiderKickSync.PHASE_PIERCE_LAND;
                float recDur = ks.recoveryDurationTicks();
                float holdEnd = recDur * 0.64f;
                float boomShake = (float) Math.exp(-phaseAge * 1.10f) * Mth.sin(phaseAge * 11.5f) * 0.95f;
                float heroCamYaw = pierced ? (baseYaw + 156.0f) : (baseYaw + 24.0f);
                float heroCamPitch = pierced ? 6.6f : 12.2f;

                if (phaseAge < holdEnd) {
                    targetYaw = heroCamYaw + boomShake;
                    targetPitch = heroCamPitch + Math.abs(boomShake) * 0.30f;
                    targetRoll = pierced ? 1.5f * (1.0f - phaseAge / Math.max(1.0f, holdEnd)) : 0.0f;
                    targetDist = 4.30f;
                    lerpFactor = 0.34f;
                } else {
                    float ret = Mth.clamp((phaseAge - holdEnd) / Math.max(1.5f, recDur - holdEnd), 0.0f, 1.0f);
                    float s = ret * ret * (3.0f - 2.0f * ret);
                    float playerYaw = mc.player.getViewYRot(partial);
                    float playerPitch = mc.player.getViewXRot(partial);
                    targetYaw = Mth.rotLerp(s, heroCamYaw, playerYaw);
                    targetPitch = Mth.lerp(s, heroCamPitch, playerPitch);
                    targetRoll = 0.0f;
                    float endDist = (savedCameraType == CameraType.FIRST_PERSON) ? 0.28f : 4.0f;
                    targetDist = Mth.lerp(s, 4.30f, endDist);
                    lerpFactor = 0.50f;
                }
            }
        }

        if (!camAnglesInitialized) {
            smoothedCamYaw = targetYaw;
            smoothedCamPitch = targetPitch;
            smoothedCamRoll = targetRoll;
            smoothedCamDist = targetDist;
            camAnglesInitialized = true;
        } else {
            smoothedCamYaw = Mth.rotLerp(lerpFactor, smoothedCamYaw, targetYaw);
            smoothedCamPitch = Mth.lerp(lerpFactor, smoothedCamPitch, targetPitch);
            smoothedCamRoll = Mth.lerp(lerpFactor, smoothedCamRoll, targetRoll);
            smoothedCamDist = Mth.lerp(lerpFactor, smoothedCamDist, targetDist);
        }

        event.setYaw(smoothedCamYaw);
        event.setPitch(smoothedCamPitch);
        event.setRoll(smoothedCamRoll);
    }

    public static void onCalculateCameraDistance(CalculateDetachedCameraDistanceEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (!cameraCutActive || userOverrodePerspective || mc.player == null || mc.level == null) return;
        ClientKickState ks = ACTIVE_KICKS.get(mc.player.getId());
        if (ks == null || isKickExpired(ks, mc.level.getGameTime(), event.getCamera().getPartialTickTime())) return;
        event.setDistance(Math.max(0.22f, smoothedCamDist));
    }

    public static void onComputeFov(ViewportEvent.ComputeFov event) {
        if (!event.usedConfiguredFov()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        ClientKickState ks = ACTIVE_KICKS.get(mc.player.getId());
        if (ks == null) return;
        long now = mc.level.getGameTime();
        float partial = (float) event.getPartialTick();
        if (isKickExpired(ks, now, partial)) return;

        float phaseAge = Math.max(0.0f, (now - ks.phaseStartTick) + partial);
        float mult = switch (ks.phase) {
            case ArsenalPayloads.RiderKickSync.PHASE_LAUNCH_VAULT -> 1.02f;
            case ArsenalPayloads.RiderKickSync.PHASE_ZEA_APEX -> 0.92f;
            case ArsenalPayloads.RiderKickSync.PHASE_AIR_RICOCHET_1,
                 ArsenalPayloads.RiderKickSync.PHASE_AIR_RICOCHET_2 -> 1.04f;
            case ArsenalPayloads.RiderKickSync.PHASE_SPEAR_DIVE ->
                    Mth.lerp(Mth.clamp(phaseAge / 3.2f, 0.0f, 1.0f), 0.95f, 1.13f);
            case ArsenalPayloads.RiderKickSync.PHASE_DRILL_LOCK -> 0.89f;
            default -> {
                float p = Mth.clamp(phaseAge / ks.recoveryDurationTicks(), 0.0f, 1.0f);
                yield Mth.lerp(p, 1.04f, 1.00f);
            }
        };
        event.setFOV(Mth.clamp(event.getFOV() * mult, 30.0, 135.0));
    }

    private static ZeroOneObjectRenderer ensureRenderer() {
        if (renderer == null) {
            renderer = new ZeroOneObjectRenderer();
        }
        return renderer;
    }

    // ==================== FIRST-PERSON ZERO-ONE ARMORED HAND (& MANUAL-FP KICKING LEG) ====================
    public static void onRenderHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        AbstractClientPlayer player = mc.player;
        if (player == null || !isActive(player.getId()) || player.isSpectator() || player.isInvisible()) {
            return;
        }
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }

        float partial = event.getPartialTick();
        long now = player.level().getGameTime();
        ClientKickState ks = ACTIVE_KICKS.get(player.getId());
        boolean activelyKickingInFp = ks != null && !isKickExpired(ks, now, partial)
                && (ks.phase == ArsenalPayloads.RiderKickSync.PHASE_SPEAR_DIVE
                || ks.phase == ArsenalPayloads.RiderKickSync.PHASE_DRILL_LOCK);

        if (activelyKickingInFp) {
            ZeroOneObjectRenderer r = ensureRenderer();
            PoseStack ps = event.getPoseStack();
            MultiBufferSource buffers = event.getMultiBufferSource();
            int light = LightTexture.FULL_BRIGHT;
            float phaseAge = (now - ks.phaseStartTick) + partial;
            float jitter = ks.phase == ArsenalPayloads.RiderKickSync.PHASE_DRILL_LOCK
                    ? Mth.sin(phaseAge * 11.5f) * 0.024f : 0.0f;

            ps.pushPose();
            ps.translate(0.24f + jitter, -0.46f - jitter * 0.5f, -0.82f);
            ps.mulPose(Axis.YP.rotationDegrees(16.0f));
            ps.mulPose(Axis.ZP.rotationDegrees(-14.0f));
            ps.mulPose(Axis.XP.rotationDegrees(-76.0f));
            ps.scale(0.90f, 0.90f, 0.90f);
            ps.translate(2.0f / 16.0f, -0.75f, 0.0f);

            ANIMATABLE.currentTick = player.tickCount + partial;
            r.firstPersonBoneFilter = "rightLeg";
            r.henshinAge = 999.0f;
            r.ghostPass = false;
            r.currentPlayerModel = null;
            r.currentOverlay = OverlayTexture.NO_OVERLAY;

            RenderType rt = r.getRenderType(ANIMATABLE, TEX_LOC, buffers, partial);
            r.render(ps, ANIMATABLE, buffers, rt, buffers.getBuffer(rt), light, partial);
            r.firstPersonBoneFilter = null;

            Matrix4f mat = ps.last().pose();
            Vec3 shin = new Vec3(-0.12, 0.62, 0.0);
            Vec3 tip = new Vec3(-0.12, -0.38, 0.0);
            ArsenalWorldVfxRenderer.emitFlowCylinder(buffers.getBuffer(ArsenalWorldVfxRenderer.pureTranslucentLayer()),
                    mat, shin, tip, 0.25f, 0.02f, 12, 0x16E0B8, 0.56f);
            ArsenalWorldVfxRenderer.emitHelicalRibbon(buffers.getBuffer(ArsenalWorldVfxRenderer.pureAdditiveLayer()),
                    mat, shin, tip, 0.22f, 0.048f, 2.4f, 18, (player.tickCount + partial) * 0.95f, 0xD8FF18, 0.90f);
            ArsenalWorldVfxRenderer.emitHelicalRibbon(buffers.getBuffer(ArsenalWorldVfxRenderer.pureAdditiveLayer()),
                    mat, shin, tip, 0.17f, 0.036f, -2.2f, 16, -(player.tickCount + partial) * 1.05f, 0xFF183C, 0.86f);
            ps.popPose();
            event.setCanceled(true);
            return;
        }

        if (!event.getItemStack().isEmpty()) {
            return;
        }

        ZeroOneObjectRenderer r = ensureRenderer();
        boolean rightMain = player.getMainArm() == HumanoidArm.RIGHT;
        float swing = event.getSwingProgress();
        float equip = event.getEquipProgress();
        float side = rightMain ? 1.0f : -1.0f;

        PoseStack ps = event.getPoseStack();
        MultiBufferSource buffers = event.getMultiBufferSource();
        int light = event.getPackedLight();

        float sqrtSwing = Mth.sqrt(swing);
        float swingSin = Mth.sin(swing * (float) Math.PI);
        float swingSqrtSin = Mth.sin(sqrtSwing * (float) Math.PI);

        ps.pushPose();
        ps.translate(side * (0.56f - 0.18f * swingSqrtSin), -0.54f - 0.45f * equip + 0.16f * swingSin, -0.74f - 0.18f * swingSqrtSin);
        ps.mulPose(Axis.YP.rotationDegrees(side * (42.0f - 24.0f * swingSqrtSin)));
        ps.mulPose(Axis.ZP.rotationDegrees(side * (-18.0f + 15.0f * swingSin)));
        ps.mulPose(Axis.XP.rotationDegrees(-62.0f - 36.0f * swingSqrtSin));
        ps.scale(0.92f, 0.92f, 0.92f);
        ps.translate(side * (5.0f / 16.0f), -1.18f, 0.0f);

        ANIMATABLE.currentTick = player.tickCount + partial;
        r.firstPersonBoneFilter = rightMain ? "rightArm" : "leftArm";
        r.henshinAge = 999.0f;
        r.ghostPass = false;
        r.currentPlayerModel = null;
        r.currentOverlay = OverlayTexture.NO_OVERLAY;

        RenderType rt = r.getRenderType(ANIMATABLE, TEX_LOC, buffers, partial);
        r.render(ps, ANIMATABLE, buffers, rt, buffers.getBuffer(rt), light, partial);
        r.firstPersonBoneFilter = null;
        ps.popPose();

        event.setCanceled(true);
    }

    // ==================== THIRD-PERSON MORPH, 3-FRAME AFTERIMAGES, ORIGAMI HOPPER & 6-ACT KICK ====================
    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        Player player = event.getEntity();
        if (!isActive(player.getId()) || player.isSpectator() || player.isInvisible()
                || !(player instanceof AbstractClientPlayer clientPlayer)) {
            return;
        }

        ZeroOneObjectRenderer r = ensureRenderer();
        float partialTick = event.getPartialTick();
        long now = player.level().getGameTime();

        Long hStart = HENSHIN_START_TICK.get(player.getId());
        float henshinAge = hStart != null ? ((now - hStart) + partialTick) : 999.0f;
        if (henshinAge < 0.0f) henshinAge = 999.0f;

        ClientKickState ks = ACTIVE_KICKS.get(player.getId());
        if (ks != null && isKickExpired(ks, now, partialTick)) {
            ACTIVE_KICKS.remove(player.getId());
            ks = null;
        }
        float phaseAge = ks != null ? Math.max(0.0f, (now - ks.phaseStartTick) + partialTick) : -1.0f;

        float bodyYaw = Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot);
        float headYaw = Mth.rotLerp(partialTick, player.yHeadRotO, player.yHeadRot);
        float netHeadYaw = Mth.wrapDegrees(headYaw - bodyYaw);
        float headPitch = Mth.lerp(partialTick, player.xRotO, player.getXRot());
        float ageInTicks = player.tickCount + partialTick;
        float walkPos = player.walkAnimation.position(partialTick);
        float walkSpeed = Math.min(1.0f, player.walkAnimation.speed(partialTick));

        PlayerModel<AbstractClientPlayer> playerModel = event.getRenderer().getModel();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource buffers = event.getMultiBufferSource();

        // Stage 0: Render 3-Frame Translucent Holographic Skeletal Optical Afterimages during Ricochet & Spear Dive!
        if (ks != null && henshinAge >= 19.0f
                && (isRicochetPhase(ks.phase) || ks.phase == ArsenalPayloads.RiderKickSync.PHASE_SPEAR_DIVE)
                && !ks.ghostHistory.isEmpty()) {
            renderThreeFrameOpticalAfterimages(poseStack, buffers, r, clientPlayer, playerModel, ks, partialTick, ageInTicks);
        }

        // Restore & evaluate live current-frame pose
        playerModel.attackTime = player.getAttackAnim(partialTick);
        playerModel.riding = player.isPassenger();
        playerModel.crouching = player.isCrouching();
        playerModel.young = false;

        HumanoidArm mainArm = clientPlayer.getMainArm();
        ItemStack rightStack = mainArm == HumanoidArm.RIGHT ? clientPlayer.getMainHandItem() : clientPlayer.getOffhandItem();
        ItemStack leftStack = mainArm == HumanoidArm.RIGHT ? clientPlayer.getOffhandItem() : clientPlayer.getMainHandItem();
        playerModel.rightArmPose = rightStack.isEmpty() ? HumanoidModel.ArmPose.EMPTY : HumanoidModel.ArmPose.ITEM;
        playerModel.leftArmPose = leftStack.isEmpty() ? HumanoidModel.ArmPose.EMPTY : HumanoidModel.ArmPose.ITEM;
        playerModel.setupAnim(clientPlayer, walkPos, walkSpeed, ageInTicks, netHeadYaw, headPitch);

        if (ks != null) {
            applySixActBodyPose(playerModel, ks, ks.phase, phaseAge);
        }

        ANIMATABLE.currentTick = ageInTicks;
        r.currentPlayerModel = playerModel;
        r.currentOverlay = LivingEntityRenderer.getOverlayCoords(player, 0.0f);
        r.henshinAge = henshinAge;
        r.ghostPass = false;
        r.firstPersonBoneFilter = null;

        int packedLight = (ks != null && (isRicochetPhase(ks.phase)
                || ks.phase == ArsenalPayloads.RiderKickSync.PHASE_SPEAR_DIVE
                || ks.phase == ArsenalPayloads.RiderKickSync.PHASE_DRILL_LOCK))
                ? LightTexture.FULL_BRIGHT : event.getPackedLight();

        float resolvedKickYaw = ks != null
                ? (float) Math.toDegrees(Math.atan2(-ks.kickHoriz.x, ks.kickHoriz.z)) : bodyYaw;

        // Stage 2 (World-Yaw Aligned): Act 2 Hover, Act 3 Ricochet & Early Act 4 Dive — 2.45x Origami Giant Rising Hopper!
        // Rendered in its own upright kickYaw frame so Zero-One's +56-deg back-pitch & -54-deg diagonal hip twist never invert the Hopper!
        if (ks != null && (ks.phase == ArsenalPayloads.RiderKickSync.PHASE_ZEA_APEX
                || isRicochetPhase(ks.phase)
                || (ks.phase == ArsenalPayloads.RiderKickSync.PHASE_SPEAR_DIVE && phaseAge < 4.8f))) {
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - resolvedKickYaw));
            poseStack.scale(0.9375f, 0.9375f, 0.9375f);
            renderGiantOrigamiPhantomHopper(poseStack, buffers, ks.phase, phaseAge, ageInTicks);
            poseStack.popPose();
        }

        poseStack.pushPose();
        applySixActRootTransform(poseStack, player, ks, ks != null ? ks.phase : -1, phaseAge, bodyYaw,
                ks != null ? ks.kickDir : Vec3.ZERO, resolvedKickYaw);
        poseStack.scale(0.9375f, 0.9375f, 0.9375f);

        RenderType renderType = r.getRenderType(ANIMATABLE, TEX_LOC, buffers, partialTick);
        r.render(poseStack, ANIMATABLE, buffers, renderType, buffers.getBuffer(renderType), packedLight, partialTick);

        // Stage 1: Henshin 3D Faceted Origami Rising Hopper leaping around player & snapping onto chest!
        if (henshinAge < 22.0f) {
            renderMechanicalRisingHopper(poseStack, buffers, henshinAge);
        }

        // Stage 3: Bone-Locked Double-Shell Fresnel + 4-Blade Spiral Plasma Spear Drill on `playerModel.rightLeg`!
        if (ks != null && (ks.phase == ArsenalPayloads.RiderKickSync.PHASE_ZEA_APEX
                || isRicochetPhase(ks.phase)
                || ks.phase == ArsenalPayloads.RiderKickSync.PHASE_SPEAR_DIVE
                || ks.phase == ArsenalPayloads.RiderKickSync.PHASE_DRILL_LOCK)) {
            renderBoneLockedKickDrill(poseStack, buffers, playerModel, ks.phase, phaseAge, ageInTicks);
        }

        boolean cancelBasePlayer = henshinAge >= 19.0f;
        if (!cancelBasePlayer && henshinAge >= 0.0f) {
            boolean hideTorso = henshinAge >= 5.5f;
            boolean hideRLeg = henshinAge >= 10.0f;
            boolean hideLLeg = henshinAge >= 11.0f;
            boolean hideRArm = henshinAge >= 14.5f;
            boolean hideLArm = henshinAge >= 15.5f;
            boolean hideHead = henshinAge >= 18.2f;
            playerModel.body.visible = !hideTorso;
            playerModel.jacket.visible = !hideTorso;
            playerModel.rightLeg.visible = !hideRLeg;
            playerModel.rightPants.visible = !hideRLeg;
            playerModel.leftLeg.visible = !hideLLeg;
            playerModel.leftPants.visible = !hideLLeg;
            playerModel.rightArm.visible = !hideRArm;
            playerModel.rightSleeve.visible = !hideRArm;
            playerModel.leftArm.visible = !hideLArm;
            playerModel.leftSleeve.visible = !hideLArm;
            playerModel.head.visible = !hideHead;
            playerModel.hat.visible = !hideHead;
        }
        if (cancelBasePlayer && ks == null && (!rightStack.isEmpty() || !leftStack.isEmpty())) {
            poseStack.pushPose();
            poseStack.scale(-1.0f, -1.0f, 1.0f);
            poseStack.translate(0.0f, -1.501f, 0.0f);
            renderHeldArmItem(player, playerModel.rightArm, HumanoidArm.RIGHT, rightStack,
                    ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, poseStack, buffers, packedLight);
            renderHeldArmItem(player, playerModel.leftArm, HumanoidArm.LEFT, leftStack,
                    ItemDisplayContext.THIRD_PERSON_LEFT_HAND, poseStack, buffers, packedLight);
            poseStack.popPose();
        }

        poseStack.popPose();
        r.currentPlayerModel = null;
        if (cancelBasePlayer) {
            event.setCanceled(true);
        }
    }

    /**
     * Renders up to 3 trailing translucent holographic skeletal optical afterimage ghosts along the Ricochet & Dive path!
     */
    private static void renderThreeFrameOpticalAfterimages(PoseStack poseStack, MultiBufferSource buffers,
                                                           ZeroOneObjectRenderer r, AbstractClientPlayer player,
                                                           PlayerModel<AbstractClientPlayer> pm, ClientKickState ks,
                                                           float partialTick, float ageInTicks) {
        double curX = Mth.lerp(partialTick, player.xo, player.getX());
        double curY = Mth.lerp(partialTick, player.yo, player.getY());
        double curZ = Mth.lerp(partialTick, player.zo, player.getZ());

        // 3-tier optical mirage palette: Cyber-Lime (46% alpha) -> Emerald-Cyan (30% alpha) -> Deep Zea Cyan (18% alpha)
        int[] ghostColours = {0x76D8FF18, 0x4C16E0B8, 0x2E20B8FF};
        RenderType ghostLayer = RenderType.entityTranslucentEmissive(TEX_LOC);

        int drawn = 0;
        for (PoseSnapshot snap : ks.ghostHistory) {
            if (drawn >= 3) break;
            double dx = snap.worldPos.x - curX;
            double dy = snap.worldPos.y - curY;
            double dz = snap.worldPos.z - curZ;
            if (dx * dx + dy * dy + dz * dz < 0.09) continue;

            pm.setupAnim(player, 0.0f, 0.0f, ageInTicks, 0.0f, 0.0f);
            applySixActBodyPose(pm, ks, snap.phase, snap.phaseAge);

            ANIMATABLE.currentTick = ageInTicks;
            r.currentPlayerModel = pm;
            r.currentOverlay = OverlayTexture.NO_OVERLAY;
            r.henshinAge = 999.0f;
            r.ghostPass = true;
            r.ghostColour = ghostColours[drawn];
            r.firstPersonBoneFilter = null;

            poseStack.pushPose();
            poseStack.translate(dx, dy, dz);
            applySixActRootTransform(poseStack, player, null, snap.phase, snap.phaseAge,
                    snap.kickYaw, snap.kickDir, snap.kickYaw);
            float ghostScale = 0.9375f * (0.985f - drawn * 0.015f);
            poseStack.scale(ghostScale, ghostScale, ghostScale);

            r.render(poseStack, ANIMATABLE, buffers, ghostLayer, buffers.getBuffer(ghostLayer),
                    LightTexture.FULL_BRIGHT, partialTick);
            poseStack.popPose();
            drawn++;
        }
        r.ghostPass = false;
    }

    private static void applySixActBodyPose(PlayerModel<AbstractClientPlayer> pm, ClientKickState ks,
                                            int phase, float phaseAge) {
        // Reset custom hip offsets so neither crouch nor previous ghost snapshots leak across frames
        pm.head.zRot = 0.0f;
        pm.body.zRot = 0.0f;
        pm.rightLeg.x = -1.9f;
        pm.rightLeg.y = 12.0f;
        pm.rightLeg.z = 0.0f;
        pm.leftLeg.x = 1.9f;
        pm.leftLeg.y = 12.0f;
        pm.leftLeg.z = 0.0f;

        switch (phase) {
            case ArsenalPayloads.RiderKickSync.PHASE_LAUNCH_VAULT -> {
                // Act 1: Rising Hopper Vertical Vault Leap
                float e = Mth.clamp(phaseAge / 2.4f, 0.0f, 1.0f);
                pm.head.xRot = Mth.lerp(e, pm.head.xRot, -0.18f);
                pm.head.yRot = Mth.lerp(e, pm.head.yRot, 0.0f);
                pm.body.xRot = Mth.lerp(e, pm.body.xRot, 0.16f);
                pm.rightLeg.xRot = Mth.lerp(e, pm.rightLeg.xRot, -1.16f);
                pm.rightLeg.y = Mth.lerp(e, 12.0f, 10.6f);
                pm.leftLeg.xRot = Mth.lerp(e, pm.leftLeg.xRot, 0.28f);
                pm.rightArm.xRot = Mth.lerp(e, pm.rightArm.xRot, 0.54f);
                pm.rightArm.zRot = Mth.lerp(e, pm.rightArm.zRot, 0.28f);
                pm.leftArm.xRot = Mth.lerp(e, pm.leftArm.xRot, -0.84f);
                pm.leftArm.zRot = Mth.lerp(e, pm.leftArm.zRot, -0.26f);
            }
            case ArsenalPayloads.RiderKickSync.PHASE_ZEA_APEX -> {
                // Act 2 (0.50s): Back-Coiled Mid-Air Hopper Suspension + Right Hand Slapping Zero-One Driver Key!
                float e = Mth.clamp(phaseAge / 2.0f, 0.0f, 1.0f);
                float keySlap = Mth.sin(Mth.clamp((phaseAge - 1.5f) / 3.0f, 0.0f, 1.0f) * (float) Math.PI);
                pm.head.xRot = Mth.lerp(e, pm.head.xRot, 0.54f);
                pm.head.yRot = Mth.lerp(e, pm.head.yRot, -0.34f);
                pm.body.xRot = Mth.lerp(e, pm.body.xRot, 0.26f);
                pm.body.yRot = Mth.lerp(e, pm.body.yRot, 0.10f + 0.08f * keySlap);
                pm.rightLeg.xRot = Mth.lerp(e, pm.rightLeg.xRot, -1.28f);
                pm.rightLeg.y = Mth.lerp(e, 12.0f, 9.8f);
                pm.leftLeg.xRot = Mth.lerp(e, pm.leftLeg.xRot, -1.12f);
                pm.leftLeg.y = Mth.lerp(e, 12.0f, 10.2f);
                pm.rightArm.xRot = Mth.lerp(e, pm.rightArm.xRot, -0.58f - 0.14f * keySlap);
                pm.rightArm.yRot = Mth.lerp(e, pm.rightArm.yRot, -0.52f - 0.16f * keySlap);
                pm.rightArm.zRot = Mth.lerp(e, pm.rightArm.zRot, -0.18f);
                pm.leftArm.xRot = Mth.lerp(e, pm.leftArm.xRot, -1.18f);
                pm.leftArm.yRot = Mth.lerp(e, pm.leftArm.yRot, 0.34f);
                pm.leftArm.zRot = Mth.lerp(e, pm.leftArm.zRot, -0.42f);
            }
            case ArsenalPayloads.RiderKickSync.PHASE_AIR_RICOCHET_1,
                 ArsenalPayloads.RiderKickSync.PHASE_AIR_RICOCHET_2 -> {
                // Act 3: Mid-Air Hexagonal Pad Kick-Off Rebound Coiling into Diagonal Side-Kick!
                boolean second = phase == ArsenalPayloads.RiderKickSync.PHASE_AIR_RICOCHET_2;
                float sgn = second ? -1.0f : 1.0f;
                pm.head.xRot = 0.62f;
                pm.head.yRot = -0.46f * sgn;
                pm.body.xRot = 0.18f;
                pm.body.yRot = 0.16f * sgn;
                pm.rightLeg.xRot = -0.78f;
                pm.rightLeg.zRot = -0.08f * sgn;
                pm.rightLeg.y = 10.8f;
                pm.leftLeg.xRot = -0.96f;
                pm.leftLeg.zRot = 0.24f;
                pm.leftLeg.y = 9.0f;
                pm.leftLeg.z = -1.6f;
                pm.rightArm.xRot = -0.54f;
                pm.rightArm.zRot = 0.38f;
                pm.leftArm.xRot = 0.44f;
                pm.leftArm.zRot = -0.62f;
            }
            case ArsenalPayloads.RiderKickSync.PHASE_SPEAR_DIVE,
                 ArsenalPayloads.RiderKickSync.PHASE_DRILL_LOCK -> {
                // Act 4 & Act 5: Authentic Canon Tokusatsu Diagonal Side-Turned Flying Rider Kick (斜身飞踢)!
                // Head, torso, right hip & extended right leg form one taut 56-deg diagonal spear line;
                // Left support leg tightly chambered & folded 0.90m behind rBoot; Head turned over leading right shoulder!
                boolean drilling = phase == ArsenalPayloads.RiderKickSync.PHASE_DRILL_LOCK;
                float e = drilling ? 1.0f : Mth.clamp(phaseAge / 1.4f, 0.0f, 1.0f);
                float drillPulse = drilling ? Mth.sin(phaseAge * 2.6f) * 0.04f : 0.0f;

                pm.head.xRot = Mth.lerp(e, pm.head.xRot, 0.24f);
                pm.head.yRot = Mth.lerp(e, pm.head.yRot, 0.72f);
                pm.head.zRot = -0.16f * e;

                pm.body.xRot = Mth.lerp(e, pm.body.xRot, 0.04f + drillPulse);
                pm.body.yRot = Mth.lerp(e, pm.body.yRot, 0.0f);

                // Leading Right Kicking Leg: locked straight & extended forward as the sole spear point!
                pm.rightLeg.xRot = Mth.lerp(e, pm.rightLeg.xRot, drilling ? -0.08f : -0.10f);
                pm.rightLeg.yRot = Mth.lerp(e, pm.rightLeg.yRot, -0.08f);
                pm.rightLeg.zRot = Mth.lerp(e, pm.rightLeg.zRot, 0.08f);
                pm.rightLeg.y = Mth.lerp(e, 12.0f, 13.6f);
                pm.rightLeg.z = Mth.lerp(e, 0.0f, -0.9f);

                // Trailing Left Support Leg: hip lifted high & shin folded back so rBoot leads lBoot by 0.90m!
                pm.leftLeg.xRot = Mth.lerp(e, pm.leftLeg.xRot, 1.04f);
                pm.leftLeg.yRot = Mth.lerp(e, pm.leftLeg.yRot, 0.26f);
                pm.leftLeg.zRot = Mth.lerp(e, pm.leftLeg.zRot, -0.36f);
                pm.leftLeg.y = Mth.lerp(e, 12.0f, 9.0f);
                pm.leftLeg.z = Mth.lerp(e, 0.0f, -3.0f);

                // Aerodynamic Counter-Balanced Rider Kick Arms (chest & Driver kept clear toward camera)
                pm.rightArm.xRot = Mth.lerp(e, pm.rightArm.xRot, -0.82f);
                pm.rightArm.yRot = Mth.lerp(e, pm.rightArm.yRot, 0.38f);
                pm.rightArm.zRot = Mth.lerp(e, pm.rightArm.zRot, 0.34f);
                pm.leftArm.xRot = Mth.lerp(e, pm.leftArm.xRot, 0.62f);
                pm.leftArm.yRot = Mth.lerp(e, pm.leftArm.yRot, -0.28f);
                pm.leftArm.zRot = Mth.lerp(e, pm.leftArm.zRot, -0.64f);
            }
            default -> {
                // Act 6: Deceleration Slide One-Knee Superhero Crouch Landing (or 360 Vault Tuck -> Hero Crouch!)
                boolean isVault = phase == ArsenalPayloads.RiderKickSync.PHASE_VAULT_LAND;
                float recDur = ks != null ? ks.recoveryDurationTicks() : 12.0f;
                if (isVault && phaseAge < 4.5f) {
                    float t = Mth.clamp(phaseAge / 1.5f, 0.0f, 1.0f);
                    pm.head.xRot = Mth.lerp(t, pm.head.xRot, 0.35f);
                    pm.body.xRot = Mth.lerp(t, pm.body.xRot, 0.45f);
                    pm.rightLeg.xRot = Mth.lerp(t, pm.rightLeg.xRot, -1.20f);
                    pm.leftLeg.xRot = Mth.lerp(t, pm.leftLeg.xRot, -1.15f);
                    pm.rightArm.xRot = Mth.lerp(t, pm.rightArm.xRot, -0.85f);
                    pm.leftArm.xRot = Mth.lerp(t, pm.leftArm.xRot, -0.85f);
                } else {
                    float crouchAge = isVault ? (phaseAge - 4.5f) : phaseAge;
                    float crouchDur = isVault ? Math.max(3.5f, recDur - 4.5f) : recDur;
                    float enter = Mth.clamp(crouchAge / 1.4f, 0.0f, 1.0f);
                    float exit = Mth.clamp((crouchDur - crouchAge) / 2.8f, 0.0f, 1.0f);
                    float cEnv = enter * exit;
                    float headLift = Mth.clamp((crouchAge - 3.0f) / 4.2f, 0.0f, 1.0f);
                    pm.head.xRot = Mth.lerp(cEnv, pm.head.xRot, Mth.lerp(headLift, 0.46f, 0.05f));
                    pm.head.yRot = Mth.lerp(cEnv, pm.head.yRot, -0.16f);
                    pm.body.xRot = Mth.lerp(cEnv, pm.body.xRot, 0.50f);
                    pm.body.yRot = Mth.lerp(cEnv, pm.body.yRot, 0.22f);
                    pm.rightLeg.xRot = Mth.lerp(cEnv, pm.rightLeg.xRot, -0.84f);
                    pm.rightLeg.yRot = Mth.lerp(cEnv, pm.rightLeg.yRot, -0.14f);
                    pm.leftLeg.xRot = Mth.lerp(cEnv, pm.leftLeg.xRot, 0.96f);
                    pm.leftLeg.yRot = Mth.lerp(cEnv, pm.leftLeg.yRot, 0.12f);
                    pm.leftArm.xRot = Mth.lerp(cEnv, pm.leftArm.xRot, -0.54f);
                    pm.leftArm.zRot = Mth.lerp(cEnv, pm.leftArm.zRot, -0.22f);
                    pm.rightArm.xRot = Mth.lerp(cEnv, pm.rightArm.xRot, 0.78f);
                    pm.rightArm.zRot = Mth.lerp(cEnv, pm.rightArm.zRot, 0.54f);
                }
            }
        }
    }

    private static void applySixActRootTransform(PoseStack poseStack, Player player, ClientKickState ks,
                                                 int phase, float phaseAge, float bodyYaw,
                                                 Vec3 dirVec, float explicitKickYaw) {
        if (phase < 0) {
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - bodyYaw));
            return;
        }

        float kickYaw = explicitKickYaw;
        Vec3 activeDir = dirVec;
        if (ks != null) {
            Vec3 liveVel = player.getDeltaMovement();
            if ((isRicochetPhase(phase) || phase == ArsenalPayloads.RiderKickSync.PHASE_SPEAR_DIVE)
                    && liveVel.lengthSqr() > 0.06) {
                ks.kickDir = liveVel.normalize();
                activeDir = ks.kickDir;
                Vec3 flat = new Vec3(liveVel.x, 0, liveVel.z);
                if (flat.lengthSqr() > 1e-4) {
                    ks.kickHoriz = flat.normalize();
                }
            }
            kickYaw = (float) Math.toDegrees(Math.atan2(-ks.kickHoriz.x, ks.kickHoriz.z));
        }

        switch (phase) {
            case ArsenalPayloads.RiderKickSync.PHASE_LAUNCH_VAULT -> {
                poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - kickYaw));
                poseStack.translate(0.0f, 0.90f, 0.0f);
                poseStack.mulPose(Axis.XP.rotationDegrees(-8.0f * Mth.clamp(phaseAge / 3.5f, 0.0f, 1.0f)));
                poseStack.translate(0.0f, -0.90f, 0.0f);
            }
            case ArsenalPayloads.RiderKickSync.PHASE_ZEA_APEX -> {
                // Positive XP (+16 deg) coils torso backward with knees high & right hip pre-bladed (+22 deg YP)!
                float hoverBob = Mth.sin(phaseAge * 0.45f) * 0.06f;
                poseStack.translate(0.0f, hoverBob, 0.0f);
                poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - kickYaw));
                poseStack.translate(0.0f, 0.90f, 0.0f);
                poseStack.mulPose(Axis.XP.rotationDegrees(16.0f));
                poseStack.mulPose(Axis.YP.rotationDegrees(22.0f));
                poseStack.translate(0.0f, -0.90f, 0.0f);
            }
            case ArsenalPayloads.RiderKickSync.PHASE_AIR_RICOCHET_1,
                 ArsenalPayloads.RiderKickSync.PHASE_AIR_RICOCHET_2 -> {
                // Positive XP (+28 deg) angles feet forward off the rebound pad while banking into the diagonal side-kick!
                boolean second = phase == ArsenalPayloads.RiderKickSync.PHASE_AIR_RICOCHET_2;
                float sgn = second ? -1.0f : 1.0f;
                poseStack.translate(0.0f, 0.90f, 0.0f);
                poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - kickYaw));
                poseStack.mulPose(Axis.XP.rotationDegrees(28.0f));
                poseStack.mulPose(Axis.YP.rotationDegrees(34.0f * sgn));
                poseStack.mulPose(Axis.ZP.rotationDegrees(12.0f * sgn));
                poseStack.translate(0.0f, -0.90f, 0.0f);
            }
            case ArsenalPayloads.RiderKickSync.PHASE_SPEAR_DIVE,
                 ArsenalPayloads.RiderKickSync.PHASE_DRILL_LOCK -> {
                // Authentic Canon Tokusatsu Diagonal Side-Turned Flying Rider Kick (斜身飞踢):
                // 1) YP(180 - kickYaw) faces model front (-Z) toward target;
                // 2) POSITIVE XP(+56 deg) pitches right boot (-Y) FORWARD-AND-DOWN toward target while head/shoulders lean HIGH-AND-BACK;
                // 3) POSITIVE YP(+52 deg) twists around the tilted spine to blade right hip (+X baked) & right leg forward and chest 52-deg sideways toward camera!
                boolean drilling = phase == ArsenalPayloads.RiderKickSync.PHASE_DRILL_LOCK;
                float kEnv = drilling ? 1.0f : Mth.clamp(phaseAge / 1.4f, 0.45f, 1.0f);
                float dynPitch = Mth.clamp(49.0f + (float) (-activeDir.y) * 12.0f, 50.0f, 60.0f);
                if (drilling) {
                    float vib = Mth.sin(phaseAge * 13.5f) * 0.032f;
                    poseStack.translate(vib, vib * 0.40f, -vib);
                }
                poseStack.translate(0.0f, 0.90f, 0.0f);
                poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - kickYaw));
                poseStack.mulPose(Axis.XP.rotationDegrees(dynPitch * kEnv));
                poseStack.mulPose(Axis.YP.rotationDegrees(52.0f * kEnv));
                poseStack.mulPose(Axis.ZP.rotationDegrees(10.0f * kEnv));
                poseStack.translate(0.0f, -0.90f, 0.0f);
            }
            default -> {
                boolean isVault = phase == ArsenalPayloads.RiderKickSync.PHASE_VAULT_LAND;
                float recDur = ks != null ? ks.recoveryDurationTicks() : 12.0f;
                if (isVault && phaseAge < 4.5f) {
                    float flipFrac = Mth.clamp(phaseAge / 4.5f, 0.0f, 1.0f);
                    poseStack.translate(0.0f, 0.95f, 0.0f);
                    poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - kickYaw));
                    poseStack.mulPose(Axis.XP.rotationDegrees(flipFrac * 360.0f));
                    poseStack.translate(0.0f, -0.95f, 0.0f);
                } else {
                    float crouchAge = isVault ? (phaseAge - 4.5f) : phaseAge;
                    float crouchDur = isVault ? Math.max(3.5f, recDur - 4.5f) : recDur;
                    float enter = Mth.clamp(crouchAge / 1.4f, 0.0f, 1.0f);
                    float exit = Mth.clamp((crouchDur - crouchAge) / 2.8f, 0.0f, 1.0f);
                    float cEnv = enter * exit;
                    poseStack.translate(0.0f, -0.33f * cEnv, 0.0f);
                    poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - Mth.rotLerp(1.0f - exit, kickYaw, bodyYaw)));
                }
            }
        }
    }

    public static void onRenderPlayerPost(RenderPlayerEvent.Post event) {
        var pm = event.getRenderer().getModel();
        pm.setAllVisible(true);
        pm.head.zRot = 0.0f;
        pm.body.zRot = 0.0f;
        pm.rightLeg.x = -1.9f;
        pm.rightLeg.y = 12.0f;
        pm.rightLeg.z = 0.0f;
        pm.leftLeg.x = 1.9f;
        pm.leftLeg.y = 12.0f;
        pm.leftLeg.z = 0.0f;
    }

    /**
     * V6.4 Act 2, Act 3 & Early Act 4: 2.45x Faceted Holographic Origami Giant Rising Hopper Construct!
     * Coils behind Zero-One during the 0.50s Zea hover, leaps alongside Zero-One during Air-Ricochet,
     * and surges forward along the dive vector to fuse directly into the extended right-leg plasma spear drill!
     */
    private static void renderGiantOrigamiPhantomHopper(PoseStack ps, MultiBufferSource buffers,
                                                        int phase, float phaseAge, float ageInTicks) {
        boolean diving = phase == ArsenalPayloads.RiderKickSync.PHASE_SPEAR_DIVE;
        boolean ricochet = isRicochetPhase(phase);
        float fuseProg = diving ? Mth.clamp(phaseAge / 4.6f, 0.0f, 1.0f) : 0.0f;
        float alpha = diving ? (1.0f - fuseProg) * 0.88f
                : (ricochet ? 0.82f : Mth.clamp(phaseAge / 2.0f, 0.22f, 1.0f) * 0.90f);
        if (alpha <= 0.03f) return;

        float legSpring = diving ? Mth.clamp(phaseAge / 1.8f, 0.35f, 1.0f)
                : (ricochet ? 0.65f : 0.06f + 0.04f * Mth.sin(phaseAge * 0.5f));
        float zOff = diving ? Mth.lerp(fuseProg, 0.88f, -1.02f) : 0.86f;
        float yOff = diving ? Mth.lerp(fuseProg, 1.52f, 0.64f) : 1.48f;
        float scale = diving ? Mth.lerp(fuseProg, 2.45f, 1.25f) : 2.45f;

        if (!diving) {
            ps.pushPose();
            ps.translate(0.0f, 1.24f, 1.18f);
            ps.mulPose(Axis.XP.rotationDegrees(90.0f));
            ArsenalWorldVfxRenderer.drawTokusatsuCrestQuad(ps, buffers, 1.85f, 0xD8FF18,
                    alpha * 0.88f, ageInTicks * 3.8f);
            ps.popPose();
        }

        ps.pushPose();
        ps.translate(0.0f, yOff, zOff);
        ps.mulPose(Axis.XP.rotationDegrees(diving ? -30.0f : (ricochet ? -12.0f : 12.0f)));
        ps.scale(scale, scale, scale);
        emitFacetedOrigamiHopperGeometry(ps, buffers, legSpring, alpha);
        ps.popPose();
    }

    private static void renderMechanicalRisingHopper(PoseStack ps, MultiBufferSource buffers, float age) {
        double orbitAng;
        double rad;
        double y;
        float legSpring;
        if (age < 16.5f) {
            float hopPhase = (age / 5.5f);
            float sub = hopPhase - Mth.floor(hopPhase);
            legSpring = Mth.sin(sub * (float) Math.PI);
            orbitAng = age * 0.42;
            rad = Mth.lerp(age / 16.5f, 1.85f, 0.95f);
            y = 0.25 + legSpring * 1.35 + (age / 16.5f) * 0.55;
        } else {
            float p = (age - 16.5f) / 5.0f;
            legSpring = 1.0f - p;
            orbitAng = 16.5 * 0.42 * (1.0 - p);
            rad = Mth.lerp(p, 0.95f, 0.22f);
            y = Mth.lerp(p, 1.45f, 1.25f);
        }

        double hx = Math.sin(orbitAng) * rad;
        double hz = -Math.cos(orbitAng) * rad;
        float facingYaw = (float) Math.toDegrees(orbitAng) + (age < 16.5f ? 75.0f : 180.0f);
        float alpha = age > 18.5f ? Mth.clamp((21.5f - age) / 3.0f, 0.05f, 1.0f) : 0.95f;
        float sc = age > 18.0f ? (1.0f + (age - 18.0f) * 0.12f) : 1.0f;

        ps.pushPose();
        ps.translate(hx, y, hz);
        ps.mulPose(Axis.YP.rotationDegrees(facingYaw));
        ps.mulPose(Axis.XP.rotationDegrees(legSpring * -22.0f));
        ps.scale(sc, sc, sc);
        emitFacetedOrigamiHopperGeometry(ps, buffers, legSpring, alpha);
        ps.popPose();
    }

    /**
     * V6.4 Faceted Holographic Origami Rising Hopper Mesh (MODE_ZEA_HOLO_ORIGAMI Mode 7):
     * Sharp angular triangular & quadrilateral armor plates with scanline Fresnel & glowing crease edges!
     * Local -Z is forward (head), +Z is backward (abdomen/tail), +Y is dorsal top.
     */
    private static void emitFacetedOrigamiHopperGeometry(PoseStack ps, MultiBufferSource buffers,
                                                         float legSpring, float alpha) {
        Matrix4f mat = ps.last().pose();
        int lime = 0xD8FF18;
        int emerald = 0x16E0B8;
        int crimson = 0xFF183C;

        VertexConsumer trVc = buffers.getBuffer(ArsenalWorldVfxRenderer.pureTranslucentLayer());

        // 1. Angular Wedge Head Visor & Crimson Compound-Eye Origami Facets
        Vec3 noseTip = new Vec3(0.0, 0.04, -0.44);
        Vec3 crownL = new Vec3(-0.11, 0.16, -0.22);
        Vec3 crownR = new Vec3( 0.11, 0.16, -0.22);
        Vec3 jawL   = new Vec3(-0.10, -0.04, -0.24);
        Vec3 jawR   = new Vec3( 0.10, -0.04, -0.24);
        ArsenalWorldVfxRenderer.emitOrigamiTri(trVc, mat, noseTip, crownR, crownL, lime, alpha);
        ArsenalWorldVfxRenderer.emitOrigamiTri(trVc, mat, noseTip, crownL, jawL, crimson, alpha * 0.96f);
        ArsenalWorldVfxRenderer.emitOrigamiTri(trVc, mat, noseTip, jawR, crownR, crimson, alpha * 0.96f);

        // Twin Swept Blade V-Antennae (razor-sharp origami triangles)
        for (int sgn : new int[]{-1, 1}) {
            Vec3 antBase1 = new Vec3(sgn * 0.05, 0.15, -0.32);
            Vec3 antBase2 = new Vec3(sgn * 0.09, 0.14, -0.26);
            Vec3 antTip   = new Vec3(sgn * 0.24, 0.46, -0.50);
            ArsenalWorldVfxRenderer.emitOrigamiTri(trVc, mat, antBase1, antBase2, antTip, lime, alpha);
        }

        // 2. Faceted Hexagonal Prothorax Saddle (-0.22 .. +0.16)
        Vec3 thTopF = new Vec3(0.0, 0.20, -0.20);
        Vec3 thTopB = new Vec3(0.0, 0.18,  0.16);
        for (int sgn : new int[]{-1, 1}) {
            Vec3 midF = new Vec3(sgn * 0.18, 0.08, -0.18);
            Vec3 midB = new Vec3(sgn * 0.17, 0.07,  0.16);
            Vec3 botF = new Vec3(sgn * 0.11, -0.06, -0.16);
            Vec3 botB = new Vec3(sgn * 0.10, -0.05,  0.16);
            ArsenalWorldVfxRenderer.emitOrigamiQuad(trVc, mat, thTopF, thTopB, midB, midF, lime, alpha);
            ArsenalWorldVfxRenderer.emitOrigamiQuad(trVc, mat, midF, midB, botB, botF, emerald, alpha * 0.88f);
        }

        // 3. Segmented Tapered Origami Abdomen (+0.16 .. +0.62)
        Vec3 abTop0 = new Vec3(0.0, 0.17, 0.16);
        Vec3 abTop1 = new Vec3(0.0, 0.11, 0.38);
        Vec3 abTip  = new Vec3(0.0, 0.01, 0.62);
        for (int sgn : new int[]{-1, 1}) {
            Vec3 abSide0 = new Vec3(sgn * 0.16, 0.04, 0.16);
            Vec3 abSide1 = new Vec3(sgn * 0.11, 0.01, 0.38);
            ArsenalWorldVfxRenderer.emitOrigamiQuad(trVc, mat, abTop0, abTop1, abSide1, abSide0, lime, alpha * 0.92f);
            ArsenalWorldVfxRenderer.emitOrigamiTri(trVc, mat, abTop1, abTip, abSide1, emerald, alpha * 0.88f);
        }

        // 4. Folded Diamond-Plate Mechanical Jumping Hindlegs + Unfurled Holographic Origami Hindwings!
        double kneeY = 0.34 - 0.16 * legSpring;
        double kneeZ = 0.22 - 0.04 * legSpring;
        double footY = -0.16 - 0.30 * legSpring;
        double footZ = 0.20 + 0.38 * legSpring;
        for (int sgn : new int[]{-1, 1}) {
            Vec3 hip = new Vec3(sgn * 0.16, 0.03, 0.04);
            Vec3 knee = new Vec3(sgn * 0.28, kneeY, kneeZ);
            Vec3 femurBelly = new Vec3(sgn * 0.23, (0.03 + kneeY) * 0.5 - 0.08, (0.04 + kneeZ) * 0.5 + 0.05);
            Vec3 femurRidge = new Vec3(sgn * 0.22, (0.03 + kneeY) * 0.5 + 0.09, (0.04 + kneeZ) * 0.5 - 0.04);
            // Faceted Locust Femur Armor Plate
            ArsenalWorldVfxRenderer.emitOrigamiQuad(trVc, mat, hip, femurRidge, knee, femurBelly, lime, alpha * 0.96f);

            // Razor-sharp Origami Tibia & Spur
            Vec3 ankle = new Vec3(sgn * 0.24, footY, footZ);
            Vec3 tibiaSpur = new Vec3(sgn * 0.27, (kneeY + footY) * 0.5, (kneeZ + footZ) * 0.5 + 0.09);
            ArsenalWorldVfxRenderer.emitOrigamiTri(trVc, mat, knee, tibiaSpur, ankle, emerald, alpha * 0.94f);

            // Foreleg origami blade
            Vec3 fHip = new Vec3(sgn * 0.13, -0.03, -0.14);
            Vec3 fKnee = new Vec3(sgn * 0.22, -0.11, -0.24);
            Vec3 fFoot = new Vec3(sgn * 0.20, -0.24, -0.28);
            ArsenalWorldVfxRenderer.emitOrigamiTri(trVc, mat, fHip, fKnee, fFoot, lime, alpha * 0.85f);

            // Holographic Origami Hindwings (partially open in Zea hover, fully unfurled on kick-off!)
            float wingOpen = 0.35f + 0.65f * legSpring;
            Vec3 wRootF = new Vec3(sgn * 0.08, 0.16, -0.06);
            Vec3 wRootB = new Vec3(sgn * 0.07, 0.15,  0.12);
            Vec3 wTipF  = new Vec3(sgn * (0.44 + 0.32 * wingOpen), 0.30 + 0.22 * wingOpen, 0.28);
            Vec3 wTipB  = new Vec3(sgn * (0.34 + 0.24 * wingOpen), 0.20 + 0.14 * wingOpen, 0.44);
            ArsenalWorldVfxRenderer.emitOrigamiQuad(trVc, mat, wRootF, wTipF, wTipB, wRootB, emerald, alpha * 0.72f);
        }

        // 5. Crisp Additive Dorsal Spine & Eye Highlights (requested AFTER translucent pass to preserve batching!)
        VertexConsumer addVc = buffers.getBuffer(ArsenalWorldVfxRenderer.pureAdditiveLayer());
        ArsenalWorldVfxRenderer.emitFlowCylinder(addVc, mat, noseTip, abTip, 0.018f, 0.010f, 6, 0xF8FFF0, alpha * 0.85f);
    }

    /**
     * V6.4 Double-Shell Fresnel + 4-Blade Spiral Armor-Break Plasma Spear Drill anchored 1:1 to `playerModel.rightLeg`!
     */
    private static void renderBoneLockedKickDrill(PoseStack poseStack, MultiBufferSource buffers,
                                                  PlayerModel<AbstractClientPlayer> playerModel,
                                                  int phase, float phaseAge, float time) {
        boolean isApex = phase == ArsenalPayloads.RiderKickSync.PHASE_ZEA_APEX;
        boolean isRicochet = isRicochetPhase(phase);
        boolean isDrilling = phase == ArsenalPayloads.RiderKickSync.PHASE_DRILL_LOCK;

        poseStack.pushPose();
        poseStack.scale(-1.0f, -1.0f, 1.0f);
        poseStack.translate(0.0f, -1.501f, 0.0f);
        playerModel.rightLeg.translateAndRotate(poseStack);

        Matrix4f mat = poseStack.last().pose();
        Vec3 shinTop = new Vec3(0.0, 0.14, 0.0);
        Vec3 bootSole = new Vec3(0.0, 0.78, 0.0);
        Vec3 spearTip = new Vec3(0.0, isApex ? 0.96 : (isRicochet ? 1.12 : (isDrilling ? 1.44 : 1.34)), 0.0);
        float flare = isDrilling ? 1.36f : (isApex ? 0.62f : (isRicochet ? 0.82f : 1.04f));

        // 1. Outer Emerald-Cyan (#16E0B8) Holographic Fresnel Cone + 6 Faceted Origami Spear Fins (Translucent Pass)
        VertexConsumer trVc = buffers.getBuffer(ArsenalWorldVfxRenderer.pureTranslucentLayer());
        ArsenalWorldVfxRenderer.emitFlowCylinder(trVc, mat, shinTop, spearTip,
                0.29f * flare, 0.020f, 14, 0x16E0B8, 0.48f);
        if (!isApex) {
            for (int f = 0; f < 4; f++) {
                double a = f * (Math.PI * 0.5) + time * (isDrilling ? 1.15 : 0.75);
                Vec3 finOut = new Vec3(Math.cos(a) * 0.28 * flare, 0.52, Math.sin(a) * 0.28 * flare);
                ArsenalWorldVfxRenderer.emitOrigamiTri(trVc, mat, shinTop.add(0, 0.12, 0), finOut, spearTip,
                        (f % 2 == 0) ? 0xD8FF18 : 0x16E0B8, 0.76f);
            }
        }

        // 2. Inner Incandescent Hot-White (#F8FFF0) Lance Core + 4-Blade Cyber-Lime & Crimson Spiral Helices (Additive Pass)
        VertexConsumer addVc = buffers.getBuffer(ArsenalWorldVfxRenderer.pureAdditiveLayer());
        ArsenalWorldVfxRenderer.emitFlowCylinder(addVc, mat, shinTop.add(0, 0.06, 0), spearTip,
                0.105f * flare, 0.012f, 12, 0xF8FFF0, 0.96f);
        float spinRate = isDrilling ? 1.45f : 0.95f;
        ArsenalWorldVfxRenderer.emitHelicalRibbon(addVc, mat, shinTop, spearTip,
                0.27f * flare, 0.064f, 2.7f, 22, time * spinRate, 0xD8FF18, 0.94f);
        ArsenalWorldVfxRenderer.emitHelicalRibbon(addVc, mat, shinTop, spearTip,
                0.27f * flare, 0.052f, 2.7f, 22, time * spinRate + (float) Math.PI, 0x16E0B8, 0.86f);
        ArsenalWorldVfxRenderer.emitHelicalRibbon(addVc, mat, shinTop, spearTip,
                0.20f * flare, 0.046f, -2.5f, 20, -time * (spinRate * 1.12f), 0xFF183C, 0.90f);

        // High-voltage crimson & cyber-lime lightning arcs flaring off boot sole during Dive & 0.50s Chest Drill Lock!
        if (!isApex && !isRicochet) {
            int bolts = isDrilling ? 8 : 4;
            for (int b = 0; b < bolts; b++) {
                double a = b * (Math.PI * 2.0 / bolts) + time * (isDrilling ? 1.15 : 0.75);
                double r = (isDrilling ? 0.62 : 0.30);
                Vec3 mid = bootSole.add(Math.cos(a) * r * 0.58, -0.10 + (b % 2) * 0.18, Math.sin(a) * r * 0.58);
                Vec3 end = bootSole.add(Math.cos(a + 0.45) * r, -0.26 + (b % 3) * 0.22, Math.sin(a + 0.45) * r);
                int col = (b % 2 == 0) ? 0xFF183C : 0xD8FF18;
                ArsenalWorldVfxRenderer.emitFlowCylinder(addVc, mat, bootSole, mid, 0.032f, 0.022f, 6, col, 0.96f);
                ArsenalWorldVfxRenderer.emitFlowCylinder(addVc, mat, mid, end, 0.022f, 0.006f, 6, 0xF8FFF0, 0.92f);
            }

            poseStack.pushPose();
            poseStack.translate(0.0f, 0.74f, 0.0f);
            ArsenalWorldVfxRenderer.drawDissolveShockRing(poseStack, buffers, ArsenalWorldVfxRenderer.pureAdditiveLayer(),
                    0.12f * flare, 0.44f * flare, 0.06f, 20, isDrilling ? 0xFF183C : 0xD8FF18, 0.88f, time * 14.0f);
            poseStack.popPose();
        }

        poseStack.popPose();
    }

    private static void renderHeldArmItem(Player player, ModelPart armPart, HumanoidArm arm, ItemStack stack,
                                          ItemDisplayContext ctx, PoseStack poseStack,
                                          MultiBufferSource buffers, int packedLight) {
        if (stack.isEmpty()) return;
        poseStack.pushPose();
        armPart.translateAndRotate(poseStack);
        poseStack.mulPose(Axis.XP.rotationDegrees(-90.0f));
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0f));
        boolean isLeft = arm == HumanoidArm.LEFT;
        poseStack.translate((isLeft ? -1.0f : 1.0f) / 16.0f, 0.125f, -0.625f);
        Minecraft.getInstance().getEntityRenderDispatcher().getItemInHandRenderer()
                .renderItem(player, stack, ctx, isLeft, poseStack, buffers, packedLight);
        poseStack.popPose();
    }

    private static final class FormAnimatable implements GeoAnimatable {
        private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
        private double currentTick;

        @Override
        public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
            controllers.add(new AnimationController<>(this, "idle", 0, state ->
                    state.setAndContinue(RawAnimation.begin().thenLoop("idle"))));
        }

        @Override
        public AnimatableInstanceCache getAnimatableInstanceCache() {
            return cache;
        }

        @Override
        public double getTick(Object object) {
            return currentTick;
        }
    }

    private static final class ZeroOneGeoModel extends GeoModel<FormAnimatable> {
        @Override
        public ResourceLocation getModelResource(FormAnimatable animatable) {
            return GEO_LOC;
        }

        @Override
        public ResourceLocation getTextureResource(FormAnimatable animatable) {
            return TEX_LOC;
        }

        @Override
        public ResourceLocation getAnimationResource(FormAnimatable animatable) {
            return ANIM_LOC;
        }
    }

    private static final class ZeroOneObjectRenderer extends GeoObjectRenderer<FormAnimatable> {
        private PlayerModel<AbstractClientPlayer> currentPlayerModel;
        private int currentOverlay = OverlayTexture.NO_OVERLAY;
        private float henshinAge = 999.0f;
        private String firstPersonBoneFilter = null;
        private boolean ghostPass = false;
        private int ghostColour = 0x76D8FF18;

        private ZeroOneObjectRenderer() {
            super(new ZeroOneGeoModel());
            addRenderLayer(new ArsenalGlassLayer<>(this));
            addRenderLayer(new ArsenalGlowingLayer<>(this));
        }

        @Override
        public RenderType getRenderType(FormAnimatable animatable, ResourceLocation texture,
                                        MultiBufferSource bufferSource, float partialTick) {
            if (ghostPass) {
                return RenderType.entityTranslucentEmissive(texture);
            }
            return ArsenalPbrMaterials.entityCutout(texture);
        }

        @Override
        public int getPackedOverlay(FormAnimatable animatable, float u, float partialTick) {
            return ghostPass ? OverlayTexture.NO_OVERLAY : currentOverlay;
        }

        @Override
        public void applyRenderLayers(PoseStack poseStack, FormAnimatable animatable, BakedGeoModel model,
                                      RenderType renderType, MultiBufferSource bufferSource,
                                      VertexConsumer buffer, float partialTick, int packedLight, int packedOverlay) {
            if (ghostPass) {
                return;
            }
            super.applyRenderLayers(poseStack, animatable, model, renderType, bufferSource, buffer,
                    partialTick, packedLight, packedOverlay);
        }

        @Override
        public void preRender(PoseStack poseStack, FormAnimatable animatable, BakedGeoModel model,
                              MultiBufferSource bufferSource, VertexConsumer buffer, boolean isReRender,
                              float partialTick, int packedLight, int packedOverlay, int colour) {
            this.animatable = animatable;
            this.objectRenderTranslations = new Matrix4f(poseStack.last().pose());
            if (!isReRender) {
                scaleModelForRender(this.scaleWidth, this.scaleHeight, poseStack, animatable, model,
                        false, partialTick, packedLight, packedOverlay);
            }
        }

        @Override
        public void renderRecursively(PoseStack poseStack, FormAnimatable animatable, GeoBone bone,
                                      RenderType renderType, MultiBufferSource bufferSource,
                                      VertexConsumer buffer, boolean isReRender, float partialTick,
                                      int packedLight, int packedOverlay, int colour) {
            String bname = bone.getName();

            if (firstPersonBoneFilter != null) {
                boolean isRoot = "root".equals(bname);
                if (!isRoot && !firstPersonBoneFilter.equals(bname) && !isDescendantOf(bone, firstPersonBoneFilter)) {
                    return;
                }
                bone.setRotX(0f);
                bone.setRotY(0f);
                bone.setRotZ(0f);
                bone.updatePosition(0f, 0f, 0f);
                bone.updateScale(1f, 1f, 1f);
            } else if (currentPlayerModel != null) {
                applyBoneFromPlayerModel(currentPlayerModel, bone);
            }

            int renderLight = ghostPass ? LightTexture.FULL_BRIGHT : packedLight;
            int renderColour = ghostPass ? ghostColour : colour;
            if (!ghostPass && firstPersonBoneFilter == null && henshinAge < HENSHIN_DURATION_TICKS) {
                float[] snap = computeBoneSnapProgress(bname, henshinAge);
                if (snap != null) {
                    float prog = snap[0];
                    if (prog <= 0.01f) {
                        return;
                    }
                    float inv = (1.0f - prog) * (1.0f - prog);
                    bone.updatePosition(
                            bone.getPosX() + snap[1] * inv,
                            bone.getPosY() + snap[2] * inv,
                            bone.getPosZ() + snap[3] * inv
                    );
                    float sc = prog < 0.85f ? (0.72f + 0.34f * (prog / 0.85f)) : (1.06f - 0.06f * ((prog - 0.85f) / 0.15f));
                    bone.updateScale(sc, sc, sc);
                    if (prog < 0.92f) {
                        renderLight = LightTexture.FULL_BRIGHT;
                        renderColour = 0xFFE8FF98;
                    }
                }
            } else {
                bone.updateScale(1f, 1f, 1f);
            }

            super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer,
                    isReRender, partialTick, renderLight, packedOverlay, renderColour);
        }

        private static boolean isDescendantOf(GeoBone bone, String targetParent) {
            GeoBone p = bone.getParent();
            while (p != null) {
                if (targetParent.equals(p.getName())) return true;
                p = p.getParent();
            }
            return false;
        }

        private static float[] computeBoneSnapProgress(String boneName, float age) {
            return switch (boneName) {
                case "body" -> new float[]{Mth.clamp((age - 3.0f) / 6.5f, 0f, 1f), 0f, 0f, -6.5f};
                case "rightLeg" -> new float[]{Mth.clamp((age - 7.5f) / 6.5f, 0f, 1f), -5.5f, -3.0f, -4.0f};
                case "leftLeg" -> new float[]{Mth.clamp((age - 8.5f) / 6.5f, 0f, 1f), 5.5f, -3.0f, -4.0f};
                case "rightArm" -> new float[]{Mth.clamp((age - 12.0f) / 6.5f, 0f, 1f), -7.5f, 3.5f, -3.5f};
                case "leftArm" -> new float[]{Mth.clamp((age - 13.0f) / 6.5f, 0f, 1f), 7.5f, 3.5f, -3.5f};
                case "head" -> new float[]{Mth.clamp((age - 16.5f) / 7.0f, 0f, 1f), 0f, 9.5f, -5.0f};
                default -> null;
            };
        }

        private static void applyBoneFromPlayerModel(PlayerModel<AbstractClientPlayer> pm, GeoBone bone) {
            switch (bone.getName()) {
                case "head" -> {
                    RenderUtil.matchModelPartRot(pm.head, bone);
                    bone.updatePosition(pm.head.x, -pm.head.y, pm.head.z);
                }
                case "body" -> {
                    RenderUtil.matchModelPartRot(pm.body, bone);
                    bone.updatePosition(pm.body.x, -pm.body.y, pm.body.z);
                }
                case "rightArm" -> {
                    RenderUtil.matchModelPartRot(pm.rightArm, bone);
                    bone.updatePosition(pm.rightArm.x + 5.0f, 2.0f - pm.rightArm.y, pm.rightArm.z);
                }
                case "leftArm" -> {
                    RenderUtil.matchModelPartRot(pm.leftArm, bone);
                    bone.updatePosition(pm.leftArm.x - 5.0f, 2.0f - pm.leftArm.y, pm.leftArm.z);
                }
                case "rightLeg" -> {
                    RenderUtil.matchModelPartRot(pm.rightLeg, bone);
                    bone.updatePosition(pm.rightLeg.x + 2.0f, 12.0f - pm.rightLeg.y, pm.rightLeg.z);
                }
                case "leftLeg" -> {
                    RenderUtil.matchModelPartRot(pm.leftLeg, bone);
                    bone.updatePosition(pm.leftLeg.x - 2.0f, 12.0f - pm.leftLeg.y, pm.leftLeg.z);
                }
                default -> {}
            }
        }
    }
}
