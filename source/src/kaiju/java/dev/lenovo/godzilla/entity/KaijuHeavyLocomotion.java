package dev.lenovo.godzilla.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.control.LookControl;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Unified v10.0 Heavy Kaiju Locomotion, Mass-Clamped Turning & Dual-Mode Bulldozer Pursuit Engine:
 * 1. Eliminates vanilla MoveControl's 90 deg/tick (1800 deg/s) instant yaw snap and vanilla obstacle bunny-hopping.
 * 2. Enforces mass-scaled angular velocity limits (1.9 - 3.4 deg/tick) across idle, patrol, chase, and melee.
 * 3. Provides AABB surface-to-surface gap metrics so 13x13 to 16x16 Titans never misjudge diagonal melee reach.
 * 4. Automatically falls back from A* PathNavigation to direct MoveControl bulldozer advance when wide hitboxes fail A*.
 */
public final class KaijuHeavyLocomotion {

    private KaijuHeavyLocomotion() {}

    /** Mass-scaled maximum body yaw rotation rate in degrees per tick (20 ticks = 1 second). */
    public static float maxBodyYawPerTick(String species) {
        if (species == null) {
            return 2.4F;
        }
        return switch (species) {
            case "biollante", "king_ghidorah" -> 1.95F;
            case "shimo", "destoroyah", "hedorah" -> 2.15F;
            case "godzilla", "spacegodzilla" -> 2.35F;
            case "kiryu", "muto", "megalon" -> 2.65F;
            case "anguirus", "gigan" -> 2.90F;
            case "kong" -> 3.15F;
            case "rodan", "battra", "mothra" -> 3.45F;
            default -> 2.45F;
        };
    }

    /** Maximum head yaw offset ahead of body yaw before the body must pivot-step to follow. */
    public static int maxHeadLeadDeg(String species) {
        if ("biollante".equals(species) || "hedorah".equals(species)) {
            return 24;
        }
        if ("king_ghidorah".equals(species)) {
            return 34;
        }
        return 28;
    }

    /** Exact horizontal gap between two entities' axis-aligned bounding boxes (0.0 when touching or overlapping). */
    public static double horizontalSurfaceGap(Entity a, Entity b) {
        AABB ba = a.getBoundingBox();
        AABB bb = b.getBoundingBox();
        double dx = Math.max(0.0D, Math.max(ba.minX - bb.maxX, bb.minX - ba.maxX));
        double dz = Math.max(0.0D, Math.max(ba.minZ - bb.maxZ, bb.minZ - ba.maxZ));
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** Signed yaw difference (target bearing minus current body yaw) in [-180, +180]. */
    public static float yawDiffTo(Mob mob, double targetX, double targetZ) {
        double dx = targetX - mob.getX();
        double dz = targetZ - mob.getZ();
        if (dx * dx + dz * dz < 1.0E-4D) {
            return 0.0F;
        }
        float desiredYaw = (float) (Mth.atan2(dz, dx) * (180.0D / Math.PI)) - 90.0F;
        return Mth.wrapDegrees(desiredYaw - mob.yBodyRot);
    }

    /**
     * Checks whether the direct horizontal line toward target has supporting floor (within [-4..+2] blocks,
     * including shallow/deep water) and no unbreakable Bedrock barrier (hardness < 0 or > 55).
     * Breakable obstacles (fences, walls, signs, trees, obsidian spikes) do NOT block a Kaiju bulldozer corridor!
     */
    public static boolean hasDirectBulldozerFloor(Mob mob, LivingEntity target) {
        Level level = mob.level();
        double dx = target.getX() - mob.getX();
        double dz = target.getZ() - mob.getZ();
        double horiz = Math.sqrt(dx * dx + dz * dz);
        if (horiz < 1.0D) {
            return true;
        }
        double nx = dx / horiz;
        double nz = dz / horiz;
        int footY = Mth.floor(mob.getY() + 0.05D);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        double[] probes = new double[]{2.5D, 6.0D, 10.0D};
        for (double dist : probes) {
            if (dist >= horiz) {
                break;
            }
            int sx = Mth.floor(mob.getX() + nx * dist);
            int sz = Mth.floor(mob.getZ() + nz * dist);
            if (!level.isLoaded(pos.set(sx, footY, sz))) {
                return false;
            }
            // Check for unbreakable wall (Bedrock / End Portal Frame) at body waist height
            for (int wy = footY + 1; wy <= footY + 3; wy++) {
                BlockState wst = level.getBlockState(pos.set(sx, wy, sz));
                if (!wst.isAir() && !wst.getCollisionShape(level, pos).isEmpty()) {
                    float h = wst.getDestroySpeed(level, pos);
                    if (h < 0.0F || h > 55.0F) {
                        return false;
                    }
                }
            }
            // Check for solid ground or water support within [footY - 4 .. footY + 1] (no deep chasm)
            boolean hasSupport = false;
            for (int fy = footY + 1; fy >= footY - 4; fy--) {
                BlockState fst = level.getBlockState(pos.set(sx, fy, sz));
                if (!fst.getCollisionShape(level, pos).isEmpty() || !fst.getFluidState().isEmpty()) {
                    hasSupport = true;
                    break;
                }
            }
            if (!hasSupport) {
                return false;
            }
        }
        return true;
    }

    /**
     * Dual-mode pursuit:
     * - Mode 1 (Direct Bulldozer March): Whenever supporting terrain exists ahead with no unbreakable Bedrock wall,
     *   drive MoveControl directly toward target EVERY tick so 7-16m wide Titans crush straight through fences,
     *   trees, signs, slabs, and spikes instead of detouring sideways/backwards via WalkNodeEvaluator.
     * - Mode 2 (A* Ravine/Bedrock Detour): When a >4m chasm or Bedrock barrier blocks the direct line, run
     *   PathNavigation A* around the chasm/barrier, falling back to direct MoveControl if A* returns empty.
     */
    public static void pursueTargetDualMode(Mob mob, LivingEntity target, double speedModifier, boolean allowRepath) {
        PathNavigation nav = mob.getNavigation();
        if (Math.abs(target.getY() - mob.getY()) <= 8.5D && hasDirectBulldozerFloor(mob, target)) {
            if (!nav.isDone()) {
                nav.stop();
            }
            mob.getMoveControl().setWantedPosition(target.getX(), target.getY(), target.getZ(), speedModifier);
            return;
        }
        if (allowRepath) {
            nav.moveTo(target, speedModifier);
        }
        Path path = nav.getPath();
        boolean navValid = path != null && !path.isDone();
        if (!navValid) {
            nav.stop();
            mob.getMoveControl().setWantedPosition(target.getX(), target.getY(), target.getZ(), speedModifier);
            return;
        }
        var endNode = path.getEndNode();
        if (endNode != null) {
            double ex = endNode.x + 0.5D - target.getX();
            double ez = endNode.z + 0.5D - target.getZ();
            double stopGap = Math.sqrt(ex * ex + ez * ez) - (mob.getBbWidth() + target.getBbWidth()) * 0.5D;
            if (stopGap > 10.0D) {
                nav.stop();
                mob.getMoveControl().setWantedPosition(target.getX(), target.getY(), target.getZ(), speedModifier);
            }
        }
    }

    /**
     * Mass-weighted ground MoveControl:
     * - Replaces vanilla 90 deg/tick instant yaw snap with species mass-clamped yaw velocity.
     * - Throttles forward translation when off-axis (>42 deg) so Titans visibly pivot-step into the turn first.
     * - Never triggers vanilla MoveControl jump bunny-hops against fences, trees, or walls.
     */
    public static final class HeavyGroundMoveControl extends MoveControl {
        private final String species;

        public HeavyGroundMoveControl(Mob mob, String species) {
            super(mob);
            this.species = species;
        }

        @Override
        public void tick() {
            if (this.operation == Operation.MOVE_TO) {
                this.operation = Operation.WAIT;
                double dx = this.wantedX - this.mob.getX();
                double dz = this.wantedZ - this.mob.getZ();
                double horizSq = dx * dx + dz * dz;
                if (horizSq < 0.04D) {
                    this.mob.setZza(0.0F);
                    return;
                }
                float desiredYaw = (float) (Mth.atan2(dz, dx) * (180.0D / Math.PI)) - 90.0F;
                float maxTurn = maxBodyYawPerTick(this.species);
                float nextYaw = this.rotlerp(this.mob.yBodyRot, desiredYaw, maxTurn);
                this.mob.setYRot(nextYaw);
                this.mob.yBodyRot = nextYaw;
                this.mob.yHeadRot = Mth.rotateIfNecessary(this.mob.yHeadRot, this.mob.yBodyRot, maxHeadLeadDeg(this.species));

                float remainingYaw = Math.abs(Mth.wrapDegrees(desiredYaw - nextYaw));
                float baseAttrSpeed = (float) (this.speedModifier * this.mob.getAttributeValue(Attributes.MOVEMENT_SPEED));
                // Pivot-first throttle curve: heavy pivot stomping at large angles, full momentum once aligned
                float alignFactor;
                if (remainingYaw > 75.0F) {
                    alignFactor = 0.16F;
                } else if (remainingYaw > 40.0F) {
                    alignFactor = Mth.lerp((remainingYaw - 40.0F) / 35.0F, 0.55F, 0.16F);
                } else {
                    alignFactor = Mth.lerp(remainingYaw / 40.0F, 1.0F, 0.55F);
                }
                float finalSpeed = baseAttrSpeed * alignFactor;
                this.mob.setSpeed(finalSpeed);
                // Prevent 10cm ankle-deep puddles/rivers from applying vanilla 11x swim drag to 90,000-ton Titans
                if (this.mob.isInWater() && this.mob.onGround()
                        && this.mob.getFluidHeight(FluidTags.WATER) < this.mob.getFluidJumpThreshold()) {
                    Vec3 fwd = Vec3.directionFromRotation(0.0F, nextYaw).normalize();
                    Vec3 cur = this.mob.getDeltaMovement();
                    double wadeSpd = finalSpeed * 0.86D;
                    this.mob.setDeltaMovement(
                            Mth.lerp(0.38D, cur.x, fwd.x * wadeSpd),
                            cur.y,
                            Mth.lerp(0.38D, cur.z, fwd.z * wadeSpd));
                }
            } else if (this.operation == Operation.STRAFE) {
                super.tick();
            } else {
                this.mob.setZza(0.0F);
            }
        }
    }

    /**
     * Mass-weighted aerial MoveControl for Rodan, Mothra, and Battra:
     * - Caps horizontal yaw rate to 3.45 deg/tick (eliminating vanilla FlyingMoveControl's 90 deg/tick snap).
     * - Maintains smooth 3D swoop/cruise velocity for natural banking turns.
     */
    public static final class HeavyFlyingMoveControl extends MoveControl {
        private final String species;

        public HeavyFlyingMoveControl(Mob mob, String species) {
            super(mob);
            this.species = species;
        }

        @Override
        public void tick() {
            if (this.operation != Operation.MOVE_TO) {
                this.mob.setYya(0.0F);
                this.mob.setZza(0.0F);
                return;
            }
            this.operation = Operation.WAIT;
            this.mob.setNoGravity(true);

            double dx = this.wantedX - this.mob.getX();
            double dy = this.wantedY - this.mob.getY();
            double dz = this.wantedZ - this.mob.getZ();
            double totalSq = dx * dx + dy * dy + dz * dz;
            if (totalSq < 0.06D) {
                this.mob.setYya(0.0F);
                this.mob.setZza(0.0F);
                return;
            }

            float maxYaw = maxBodyYawPerTick(this.species);
            double horiz = Math.sqrt(dx * dx + dz * dz);
            if (horiz > 0.2D) {
                float desiredYaw = (float) (Mth.atan2(dz, dx) * (180.0D / Math.PI)) - 90.0F;
                float nextYaw = this.rotlerp(this.mob.yBodyRot, desiredYaw, maxYaw);
                this.mob.setYRot(nextYaw);
                this.mob.yBodyRot = nextYaw;
                this.mob.yHeadRot = Mth.rotateIfNecessary(this.mob.yHeadRot, this.mob.yBodyRot, 30.0F);
            }

            double flyAttr = this.mob.getAttribute(Attributes.FLYING_SPEED) != null
                    ? this.mob.getAttributeValue(Attributes.FLYING_SPEED)
                    : this.mob.getAttributeValue(Attributes.MOVEMENT_SPEED) * 1.85D;
            float targetSpeed = (float) (this.speedModifier * flyAttr);
            Vec3 fwd = Vec3.directionFromRotation(0.0F, this.mob.yBodyRot).normalize();
            double desiredVx = fwd.x * targetSpeed * 0.82D;
            double desiredVz = fwd.z * targetSpeed * 0.82D;
            double desiredVy = Mth.clamp(dy * 0.14D, -0.38D, 0.42D);

            Vec3 cur = this.mob.getDeltaMovement();
            this.mob.setDeltaMovement(
                    Mth.lerp(0.26D, cur.x, desiredVx),
                    Mth.lerp(0.24D, cur.y, desiredVy),
                    Mth.lerp(0.26D, cur.z, desiredVz));

            if (horiz > 0.25D) {
                float desiredPitch = (float) (-(Mth.atan2(dy, horiz) * (180.0D / Math.PI)));
                this.mob.setXRot(this.rotlerp(this.mob.getXRot(), Mth.clamp(desiredPitch, -24.0F, 26.0F), 3.5F));
            }
        }
    }

    /**
     * Heavy BodyRotationControl:
     * Prevents vanilla BodyRotationControl from instantly snapping yBodyRot = yHeadRot when movement starts
     * or after 15 stationary head-look ticks. Body yaw ALWAYS lags and follows at species mass-clamped rate.
     */
    public static final class HeavyBodyRotationControl extends BodyRotationControl {
        private final Mob mob;
        private final String species;

        public HeavyBodyRotationControl(Mob mob, String species) {
            super(mob);
            this.mob = mob;
            this.species = species;
        }

        @Override
        public void clientTick() {
            if (!KaijuCombatSystem.activeActionOf(this.mob).isEmpty()) {
                this.mob.yHeadRot = Mth.rotateIfNecessary(this.mob.yHeadRot, this.mob.yBodyRot, maxHeadLeadDeg(this.species) + 12);
                return;
            }
            float maxStep = maxBodyYawPerTick(this.species);
            float used = Math.abs(Mth.wrapDegrees(this.mob.yBodyRot - this.mob.yBodyRotO));
            float budget = Math.max(0.0F, maxStep - used);
            if (budget <= 1.0E-4F) {
                this.mob.yHeadRot = Mth.rotateIfNecessary(this.mob.yHeadRot, this.mob.yBodyRot, maxHeadLeadDeg(this.species) + 12);
                return;
            }
            double dx = this.mob.getX() - this.mob.xo;
            double dz = this.mob.getZ() - this.mob.zo;
            if (dx * dx + dz * dz > 2.5E-4D) {
                float stepDiff = Mth.clamp(Mth.wrapDegrees(this.mob.getYRot() - this.mob.yBodyRot), -budget, budget);
                this.mob.yBodyRot += stepDiff;
                this.mob.yHeadRot = Mth.rotateIfNecessary(this.mob.yHeadRot, this.mob.yBodyRot, maxHeadLeadDeg(this.species));
                return;
            }
            float headDiff = Mth.wrapDegrees(this.mob.yHeadRot - this.mob.yBodyRot);
            int deadzone = 18;
            if (Math.abs(headDiff) > deadzone) {
                float step = Mth.clamp(headDiff * 0.25F, -budget * 0.85F, budget * 0.85F);
                this.mob.yBodyRot += step;
                this.mob.setYRot(this.mob.yBodyRot);
            }
            this.mob.yHeadRot = Mth.rotateIfNecessary(this.mob.yHeadRot, this.mob.yBodyRot, maxHeadLeadDeg(this.species) + 12);
        }
    }

    /** Heavy LookControl with damped head yaw/pitch slew rate so Kaiju heads move with massive neck inertia. */
    public static final class HeavyLookControl extends LookControl {
        private final String species;

        public HeavyLookControl(Mob mob, String species) {
            super(mob);
            this.species = species;
        }

        @Override
        public void setLookAt(double x, double y, double z, float deltaYaw, float deltaPitch) {
            float capYaw = Math.min(deltaYaw, maxBodyYawPerTick(this.species) * 2.1F);
            float capPitch = Math.min(deltaPitch, 4.0F);
            super.setLookAt(x, y, z, capYaw, capPitch);
        }
    }

    /**
     * Replaces raw LookAtPlayerGoal so Titans NEVER blankly stare at nearby creative/non-target players
     * when rival Kaiju are nearby or when the player is outside close friendly curiosity range.
     */
    public static final class DecisiveLookAtPlayerGoal extends LookAtPlayerGoal {
        private final Mob kaiju;
        private final String species;

        public DecisiveLookAtPlayerGoal(Mob kaiju, String species) {
            super(kaiju, Player.class, 16.0F, 0.015F);
            this.kaiju = kaiju;
            this.species = species;
        }

        @Override
        public boolean canUse() {
            if (this.kaiju.getTarget() != null) {
                return false;
            }
            // Only peaceful Guardians briefly glance at close friendly survival players when no rival Kaiju is nearby
            if (KaijuCombatSystem.factionOf(this.species) != KaijuCombatSystem.Faction.GUARDIAN) {
                return false;
            }
            if (KaijuCombatSystem.hasAnyOtherKaijuNearby(this.kaiju, 72.0D)) {
                return false;
            }
            if (!super.canUse()) {
                return false;
            }
            return !(this.lookAt instanceof Player p && (p.isCreative() || p.isSpectator()));
        }

        @Override
        public boolean canContinueToUse() {
            if (this.kaiju.getTarget() != null || KaijuCombatSystem.hasAnyOtherKaijuNearby(this.kaiju, 72.0D)) {
                return false;
            }
            return super.canContinueToUse();
        }
    }
}
