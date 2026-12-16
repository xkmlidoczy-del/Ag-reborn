package cn.academy.port.arsenal.item;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Computes true 3D world-space weapon muzzle, blade tip, wand tip, throwing release,
 * dorsal shoulder/wing pod, and waist harness coordinates so Arsenal VFX and projectiles
 * originate from the exact 3D equipment mount rather than {@code getEyePosition()} or {@code player.position()}.
 */
public final class ArsenalMuzzleHelper {
    private ArsenalMuzzleHelper() {}

    public static boolean isRightHand(LivingEntity user, InteractionHand hand) {
        if (user instanceof Player p) {
            HumanoidArm main = p.getMainArm();
            return (hand == InteractionHand.MAIN_HAND) ? (main == HumanoidArm.RIGHT) : (main == HumanoidArm.LEFT);
        }
        return hand != InteractionHand.OFF_HAND;
    }

    public static Vec3 muzzlePos(LivingEntity user, InteractionHand hand, double forward, double sideRight, double downFromEye) {
        Vec3 eye = user.getEyePosition();
        Vec3 look = user.getLookAngle();
        if (look.lengthSqr() < 1e-6) {
            look = new Vec3(0.0, 0.0, 1.0);
        } else {
            look = look.normalize();
        }
        Vec3 upRef = Math.abs(look.y) > 0.96 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
        Vec3 right = look.cross(upRef).normalize();
        Vec3 camUp = right.cross(look).normalize();

        double sideSign = isRightHand(user, hand) ? 1.0 : -1.0;
        double sneakScale = user.isShiftKeyDown() ? 0.86 : 1.0;

        return eye
                .add(look.scale(forward))
                .add(right.scale(sideRight * sideSign))
                .subtract(camUp.scale(downFromEye * sneakScale));
    }

    /** Heavy rifles, railguns, portal/gravity guns, plasma drills, laser carbines (~1.06m forward, 0.25m right, 0.16m down). */
    public static Vec3 rifleMuzzle(LivingEntity user, InteractionHand hand) {
        return muzzlePos(user, hand, 1.06, 0.25, 0.16);
    }

    public static Vec3 rifleMuzzle(LivingEntity user) {
        return rifleMuzzle(user, InteractionHand.MAIN_HAND);
    }

    /** One-handed pistols, medgun, welder, small_light, megaphone (~0.72m forward, 0.28m right, 0.18m down). */
    public static Vec3 pistolMuzzle(LivingEntity user, InteractionHand hand) {
        return muzzlePos(user, hand, 0.72, 0.28, 0.18);
    }

    public static Vec3 pistolMuzzle(LivingEntity user) {
        return pistolMuzzle(user, InteractionHand.MAIN_HAND);
    }

    /** Wrist-mounted gauntlets & shooters (web_shooter, shinobi_arm, psi_blades: ~0.62m forward, 0.30m side, 0.22m down). */
    public static Vec3 wristEmitter(LivingEntity user, InteractionHand hand) {
        return muzzlePos(user, hand, 0.62, 0.30, 0.22);
    }

    /** Melee blades & greatswords (~0.88m forward, 0.26m side, 0.12m down). */
    public static Vec3 bladeTip(LivingEntity user, InteractionHand hand) {
        return muzzlePos(user, hand, 0.88, 0.26, 0.12);
    }

    public static Vec3 bladeTip(LivingEntity user) {
        return bladeTip(user, InteractionHand.MAIN_HAND);
    }

    /** Magic staves, wands & blasting rod (~0.80m forward, 0.25m side, 0.10m down). */
    public static Vec3 wandTip(LivingEntity user, InteractionHand hand) {
        return muzzlePos(user, hand, 0.80, 0.25, 0.10);
    }

    public static Vec3 wandTip(LivingEntity user) {
        return wandTip(user, InteractionHand.MAIN_HAND);
    }

    /** Natural overhand/sidearm throwing release point (shields, bricks, slippers, balls, bombs, chalices). */
    public static Vec3 thrownOrigin(LivingEntity user, InteractionHand hand) {
        return muzzlePos(user, hand, 0.58, 0.32, 0.12);
    }

    /** Handheld curios: herb spray nozzle, neuralyzer flash tip, dragon radar screen, rubber chicken beak. */
    public static Vec3 handEmitter(LivingEntity user, InteractionHand hand) {
        return muzzlePos(user, hand, 0.56, 0.25, 0.19);
    }

    public static Vec3 handEmitter(LivingEntity user) {
        return handEmitter(user, InteractionHand.MAIN_HAND);
    }

    /** Waist hip anchor for ODM gear dual-hip grapple launchers (sideSign = -1 left hip, +1 right hip). */
    public static Vec3 waistAnchor(LivingEntity user, double sideSign) {
        float yawRad = (float) Math.toRadians(user.getYRot());
        Vec3 fwdFlat = new Vec3(-Math.sin(yawRad), 0.0, Math.cos(yawRad));
        Vec3 rightFlat = new Vec3(-fwdFlat.z, 0.0, fwdFlat.x);
        return user.position()
                .add(0.0, user.getBbHeight() * 0.54, 0.0)
                .add(fwdFlat.scale(0.16))
                .add(rightFlat.scale(0.32 * sideSign));
    }

    /**
     * Dorsal wing/shoulder weapon pod coordinates for funnel_bits, hi_nu_shield_wing, dm_wings_rig, and aaa_exosuit.
     * Positioned slightly behind/above the shoulders so 1st-person view never gets clipped in the eyeball while
     * multi-pod salvos fan out cleanly from left and right wings!
     */
    public static Vec3 shoulderPod(LivingEntity user, int podIndex, int totalPods) {
        float yawRad = (float) Math.toRadians(user.getYRot());
        Vec3 fwdFlat = new Vec3(-Math.sin(yawRad), 0.0, Math.cos(yawRad));
        Vec3 rightFlat = new Vec3(-fwdFlat.z, 0.0, fwdFlat.x);

        int safeTotal = Math.max(1, totalPods);
        boolean rightSide = (podIndex % 2) == 0;
        int tier = podIndex / 2;
        int tiersPerSide = Math.max(1, (safeTotal + 1) / 2);
        double normTier = tiersPerSide <= 1 ? 0.5 : (tier / (double) (tiersPerSide - 1));

        double lateral = (0.52 + 0.36 * normTier) * (rightSide ? 1.0 : -1.0);
        double heightAboveEye = 0.18 + 0.30 * normTier;
        double backOffset = -0.22 - 0.10 * normTier;

        return user.getEyePosition()
                .add(fwdFlat.scale(backOffset))
                .add(rightFlat.scale(lateral))
                .add(0.0, heightAboveEye, 0.0);
    }
}
