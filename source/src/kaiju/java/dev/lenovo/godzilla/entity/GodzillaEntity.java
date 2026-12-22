package dev.lenovo.godzilla.entity;

import dev.lenovo.godzilla.academy.KaijuAcademyBridge;
import dev.lenovo.godzilla.sound.KaijuSounds;
import java.util.EnumSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

public final class GodzillaEntity extends Monster implements GeoEntity {
    public static final double BASE_HEALTH = 800.0D;
    public static final double BASE_ATTACK = 28.0D;
    public static final double ACA_LEVEL = 4.0D;

    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.godzilla.idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.godzilla.walk");
    private static final Set<String> ACTIONS = Set.of(
            "turn", "react", "roar", "taunt", "bite_lunge", "claw_combo",
            "stomp", "tail_sweep", "charge", "atomic_breath", "nuclear_pulse");

    private static final EntityDataAccessor<String> DATA_VFX_ACTION =
            SynchedEntityData.defineId(GodzillaEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> DATA_VFX_TICK =
            SynchedEntityData.defineId(GodzillaEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_AIM_PITCH =
            SynchedEntityData.defineId(GodzillaEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_TURN_SIGN =
            SynchedEntityData.defineId(GodzillaEntity.class, EntityDataSerializers.FLOAT);

    private final AnimatableInstanceCache animationCache = GeckoLibUtil.createInstanceCache(this);
    private int nextActionTick;
    private int reactCooldown;
    private float turnSign = 1.0F;
    private float turnTargetDegrees = 55.0F;
    private double stuckCheckX;
    private double stuckCheckZ;
    private int stuckTicks = 0;
    private boolean committingDamage = false;

    public GodzillaEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 240;
        // Anti-pop: 1.15F climbs natural 1-block hills cleanly while never vaulting +2.8m onto fences/trees/spikes
        this.moveControl = new KaijuHeavyLocomotion.HeavyGroundMoveControl(this, "godzilla");
        this.lookControl = new KaijuHeavyLocomotion.HeavyLookControl(this, "godzilla");
        KaijuAcademyBridge.installSkillPower(this, KaijuAcademyBridge.damageUnitForLevel(ACA_LEVEL));
    }

    @Override
    public float maxUpStep() {
        return 1.15F;
    }

    @Override
    protected BodyRotationControl createBodyControl() {
        return new KaijuHeavyLocomotion.HeavyBodyRotationControl(this, "godzilla");
    }

    @Override
    public int getMaxHeadYRot() {
        return KaijuHeavyLocomotion.maxHeadLeadDeg("godzilla");
    }

    @Override
    public int getHeadRotSpeed() {
        return 3;
    }

    @Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_VFX_ACTION, "");
        builder.define(DATA_VFX_TICK, 0);
        builder.define(DATA_AIM_PITCH, 24.0F);
        builder.define(DATA_TURN_SIGN, 1.0F);
    }

    public String activeVfxAction() {
        return this.entityData.get(DATA_VFX_ACTION);
    }

    public int activeVfxTick() {
        return this.entityData.get(DATA_VFX_TICK);
    }

    public float activeAimPitch() {
        return this.entityData.get(DATA_AIM_PITCH);
    }

    public float activeTurnSign() {
        return this.entityData.get(DATA_TURN_SIGN);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, KaijuAcademyBridge.encounterHealth(BASE_HEALTH, ACA_LEVEL))
                .add(Attributes.ATTACK_DAMAGE, KaijuAcademyBridge.meleeAttack(BASE_ATTACK, ACA_LEVEL))
                .add(Attributes.ARMOR, 28.0D)
                .add(Attributes.ARMOR_TOUGHNESS, 20.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.22D)
                .add(Attributes.FOLLOW_RANGE, 64.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D);
    }

    @Override
    public boolean doHurtTarget(net.minecraft.world.entity.Entity target) {
        if (target instanceof LivingEntity living && !this.level().isClientSide) {
            float dmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE);
            return KaijuAcademyBridge.hurt(living, this.damageSources().mobAttack(this), dmg);
        }
        return super.doHurtTarget(target);
    }

    @Override
    public double getFluidJumpThreshold() {
        return Math.max(4.5D, this.getBbHeight() * 0.58D);
    }

    @Override
    public boolean isPushedByFluid(net.neoforged.neoforge.fluids.FluidType type) {
        return false;
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new GodzillaCombatBrainGoal(this));
        this.goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.55D));
        this.goalSelector.addGoal(7, new KaijuHeavyLocomotion.DecisiveLookAtPlayerGoal(this, "godzilla"));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        KaijuCombatSystem.registerFactionTargets(this, "godzilla");
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "locomotion", 8, state -> {
            boolean pivotingOnGround = !this.isNoAi() && this.onGround()
                    && Math.abs(Mth.wrapDegrees(this.yBodyRot - this.yBodyRotO)) > 0.42F;
            return state.setAndContinue((state.isMoving() || pivotingOnGround) ? WALK : IDLE);
        }));

        AnimationController<GodzillaEntity> actions = new AnimationController<>(this, "actions", 9, state -> PlayState.STOP);
        actions.triggerableAnim("turn", RawAnimation.begin().thenPlay("animation.godzilla.turn"));
        actions.triggerableAnim("react", RawAnimation.begin().thenPlay("animation.godzilla.react"));
        actions.triggerableAnim("roar", RawAnimation.begin().thenPlay("animation.godzilla.roar"));
        actions.triggerableAnim("taunt", RawAnimation.begin().thenPlay("animation.godzilla.taunt"));
        actions.triggerableAnim("bite_lunge", RawAnimation.begin().thenPlay("animation.godzilla.bite_lunge"));
        actions.triggerableAnim("claw_combo", RawAnimation.begin().thenPlay("animation.godzilla.claw_combo"));
        actions.triggerableAnim("stomp", RawAnimation.begin().thenPlay("animation.godzilla.stomp"));
        actions.triggerableAnim("tail_sweep", RawAnimation.begin().thenPlay("animation.godzilla.tail_sweep"));
        actions.triggerableAnim("charge", RawAnimation.begin().thenPlay("animation.godzilla.charge"));
        actions.triggerableAnim("atomic_breath", RawAnimation.begin().thenPlay("animation.godzilla.atomic_breath"));
        actions.triggerableAnim("nuclear_pulse", RawAnimation.begin().thenPlay("animation.godzilla.nuclear_pulse"));
        controllers.add(actions);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.animationCache;
    }

    /** Called by the in-game command, AI, or other server-side mod code. */
    public boolean playAction(String action) {
        if (this.level().isClientSide || !ACTIONS.contains(action)) return false;
        this.turnSign = 1.0F;
        this.turnTargetDegrees = 55.0F;
        this.entityData.set(DATA_TURN_SIGN, 1.0F);
        this.triggerAnim("actions", action);
        this.entityData.set(DATA_VFX_ACTION, action);
        this.entityData.set(DATA_VFX_TICK, 1);
        return true;
    }

    /** Plays the heavy 40-tick pivot-step turn signed toward the target bearing. */
    public boolean playTurn(float signedAngleOrSign) {
        if (this.level().isClientSide) return false;
        this.turnSign = signedAngleOrSign < 0.0F ? -1.0F : 1.0F;
        float mag = Math.abs(signedAngleOrSign);
        this.turnTargetDegrees = mag <= 2.0F ? 50.0F : Mth.clamp(mag, 34.0F, 54.0F);
        this.entityData.set(DATA_TURN_SIGN, this.turnSign);
        this.triggerAnim("actions", "turn");
        this.entityData.set(DATA_VFX_ACTION, "turn");
        this.entityData.set(DATA_VFX_TICK, 1);
        return true;
    }

    /** Cleanly stops any active triggered animation and VFX timer for back-to-back multi-angle capture replays. */
    public void resetActionState() {
        if (this.level().isClientSide) return;
        this.turnSign = 1.0F;
        this.turnTargetDegrees = 55.0F;
        this.entityData.set(DATA_TURN_SIGN, 1.0F);
        String prev = this.entityData.get(DATA_VFX_ACTION);
        if (!prev.isEmpty()) {
            this.stopTriggeredAnim("actions", prev);
        }
        for (String act : ACTIONS) {
            this.stopTriggeredAnim("actions", act);
        }
        this.entityData.set(DATA_VFX_ACTION, "");
        this.entityData.set(DATA_VFX_TICK, 0);
    }

    @Override
    public void tick() {
        if (!this.level().isClientSide) {
            // Pre-movement bulldozer pass: crush trees, fences, waterlogged clutter & spikes BEFORE Entity.move() runs
            String preActive = this.entityData.get(DATA_VFX_ACTION);
            boolean preCasting = !preActive.isEmpty() && this.entityData.get(DATA_VFX_TICK) > 0 && !"turn".equals(preActive);
            boolean tryingToMove = !this.isNoAi() && !preCasting
                    && (this.getMoveControl().hasWanted() || !this.getNavigation().isDone() || this.getTarget() != null);
            boolean forceUnstuck = false;
            if (tryingToMove) {
                double dx = this.getX() - this.stuckCheckX;
                double dz = this.getZ() - this.stuckCheckZ;
                if (dx * dx + dz * dz < 0.28D * 0.28D) {
                    this.stuckTicks++;
                    if (this.stuckTicks >= 12) {
                        forceUnstuck = true;
                        if (this.stuckTicks >= 26) {
                            this.stuckTicks = 0;
                            this.stuckCheckX = this.getX();
                            this.stuckCheckZ = this.getZ();
                        }
                    }
                } else {
                    this.stuckTicks = 0;
                    this.stuckCheckX = this.getX();
                    this.stuckCheckZ = this.getZ();
                }
            } else {
                this.stuckTicks = 0;
                this.stuckCheckX = this.getX();
                this.stuckCheckZ = this.getZ();
            }
            boolean heavyLocomotion = "charge".equals(preActive) || "stomp".equals(preActive);
            KaijuTerrainEffects.tickLocomotionTrampleAndBreak(
                    this, "godzilla", this.tickCount, heavyLocomotion, forceUnstuck, tryingToMove);
        }

        super.tick();
        if (this.level().isClientSide) return;
        if (this.reactCooldown > 0) this.reactCooldown--;

        KaijuCombatSystem.tickSpeciesPassivesAndHabitat(this, "godzilla");
        KaijuTerrainEffects.tickAmbientEnvironment(this, "godzilla", this.tickCount);

        // Rhythmic seismic stomp sound during continuous MoveControl heavy pivoting on the ground
        if (!this.isNoAi() && this.onGround() && this.activeVfxAction().isEmpty()
                && this.getDeltaMovement().horizontalDistanceSqr() < 0.0035D
                && Math.abs(Mth.wrapDegrees(this.yBodyRot - this.yBodyRotO)) > 0.85F
                && this.tickCount % 18 == 0) {
            this.playSound(KaijuSounds.STOMP_HEAVY.get(), 1.9F, 0.84F + this.getRandom().nextFloat() * 0.10F);
        }

        String active = this.entityData.get(DATA_VFX_ACTION);
        int elapsed = this.entityData.get(DATA_VFX_TICK);
        if (!active.isEmpty() && elapsed > 0) {
            if ("turn".equals(active)) {
                var vel = this.getDeltaMovement();
                double keepMom = this.getTarget() != null ? 0.30D : 0.15D;
                this.setDeltaMovement(vel.x * keepMom, vel.y, vel.z * keepMom);
                float u0 = Mth.clamp(((elapsed - 1) / 40.0F - 0.06F) / 0.88F, 0.0F, 1.0F);
                float u1 = Mth.clamp((elapsed / 40.0F - 0.06F) / 0.88F, 0.0F, 1.0F);
                float s0 = u0 * u0 * u0 * (u0 * (u0 * 6.0F - 15.0F) + 10.0F);
                float s1 = u1 * u1 * u1 * (u1 * (u1 * 6.0F - 15.0F) + 10.0F);
                float usedTurn = Math.abs(Mth.wrapDegrees(this.yBodyRot - this.yBodyRotO));
                float remTurn = Math.max(0.0F, 3.10F - usedTurn);
                float stepTurn = Mth.clamp((s1 - s0) * this.turnTargetDegrees * this.turnSign, -remTurn, remTurn);
                this.yBodyRot += stepTurn;
                this.setYRot(this.yBodyRot);
                this.yHeadRot = Mth.rotateIfNecessary(this.yHeadRot, this.yBodyRot, getMaxHeadYRot());
                if (elapsed == 19 || elapsed == 33) {
                    this.playSound(KaijuSounds.STOMP_HEAVY.get(), 2.9F, 0.82F + this.getRandom().nextFloat() * 0.08F);
                }
            } else {
                var vel = this.getDeltaMovement();
                LivingEntity aimTarget = this.getTarget();
                boolean stationaryPosture = "roar".equals(active) || "taunt".equals(active)
                        || "charge".equals(active) || "react".equals(active) || "nuclear_pulse".equals(active);
                if ("roar".equals(active) && aimTarget != null && aimTarget.isAlive() && this.onGround()) {
                    float yd = Math.abs(KaijuHeavyLocomotion.yawDiffTo(this, aimTarget.getX(), aimTarget.getZ()));
                    if (yd < 38.0F) {
                        Vec3 fwd = Vec3.directionFromRotation(0.0F, this.yBodyRot).normalize();
                        this.setDeltaMovement(Mth.lerp(0.25D, vel.x, fwd.x * 0.07D), vel.y, Mth.lerp(0.25D, vel.z, fwd.z * 0.07D));
                    } else {
                        this.setDeltaMovement(vel.x * 0.15D, vel.y, vel.z * 0.15D);
                    }
                } else {
                    this.setDeltaMovement(vel.x * 0.15D, vel.y, vel.z * 0.15D);
                }

                if (aimTarget != null && aimTarget.isAlive()) {
                    double dx = aimTarget.getX() - this.getX();
                    double dz = aimTarget.getZ() - this.getZ();
                    double horiz = Math.sqrt(dx * dx + dz * dz);
                    // Never rotate yBodyRot silently while feet are planted in roar/taunt/charge/react/nuclear_pulse
                    if (!stationaryPosture && horiz > 0.5D) {
                        float targetYaw = (float) (Mth.atan2(dz, dx) * (180.0D / Math.PI)) - 90.0F;
                        float maxTickRate = KaijuHeavyLocomotion.maxBodyYawPerTick("godzilla");
                        float usedYaw = Math.abs(Mth.wrapDegrees(this.yBodyRot - this.yBodyRotO));
                        float maxAimRate = Math.max(0.0F, Math.min(maxTickRate * 0.78F, maxTickRate - usedYaw));
                        float deltaYaw = Mth.clamp(Mth.wrapDegrees(targetYaw - this.yBodyRot), -maxAimRate, maxAimRate);
                        this.yBodyRot += deltaYaw;
                        this.setYRot(this.yBodyRot);
                        this.yHeadRot = Mth.rotateIfNecessary(this.yHeadRot, this.yBodyRot, getMaxHeadYRot());
                    }
                    double mouthY = this.getY() + this.getBbHeight() * 0.85D;
                    double targetY = aimTarget.getY() + aimTarget.getBbHeight() * 0.55D;
                    float pitch = (float) Math.toDegrees(-Math.atan2(targetY - mouthY, Math.max(1.0D, horiz)));
                    this.entityData.set(DATA_AIM_PITCH, Mth.clamp(pitch, -48.0F, 52.0F));
                } else {
                    this.entityData.set(DATA_AIM_PITCH, 24.0F);
                }
            }
            KaijuVfxProfile.Spec spec = KaijuVfxProfile.resolve("godzilla", active);
            KaijuVfxProfile.tickServerAttack(this, "godzilla", active, elapsed);
            if (elapsed >= Math.max(20, spec.totalTicks())) {
                this.entityData.set(DATA_VFX_ACTION, "");
                this.entityData.set(DATA_VFX_TICK, 0);
                this.entityData.set(DATA_AIM_PITCH, 24.0F);
            } else {
                this.entityData.set(DATA_VFX_TICK, elapsed + 1);
            }
        }
    }

    /** Telegraph-first combat brain for Godzilla with surface-gap reach, dual-mode bulldozer pursuit & heavy pivot turns. */
    private static final class GodzillaCombatBrainGoal extends Goal {
        private final GodzillaEntity mob;
        private int repathCooldown;
        private int meleeCooldown;
        private int skillCooldown;
        private int turnCooldown;
        private int meleeIndex;
        private boolean hasRoaredAggro;
        private boolean hasRoaredLowHp;
        private boolean pendingAtomicBreath;

        private GodzillaCombatBrainGoal(GodzillaEntity mob) {
            this.mob = mob;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public boolean canUse() {
            LivingEntity target = mob.getTarget();
            return target != null && target.isAlive() && !mob.isNoAi();
        }

        @Override
        public void start() {
            this.repathCooldown = 0;
            this.meleeCooldown = 8;
            if (!hasRoaredAggro && mob.activeVfxAction().isEmpty()) {
                hasRoaredAggro = true;
                mob.playAction("roar");
                this.skillCooldown = 115;
            }
        }

        @Override
        public void tick() {
            LivingEntity target = mob.getTarget();
            if (target == null || !target.isAlive()) {
                return;
            }
            mob.getLookControl().setLookAt(target, 16.0F, 14.0F);
            if (repathCooldown > 0) repathCooldown--;
            if (meleeCooldown > 0) meleeCooldown--;
            if (turnCooldown > 0) turnCooldown--;
            skillCooldown = KaijuCombatSystem.decrementSkillCooldown(mob, "godzilla", skillCooldown);

            boolean empLocked = KaijuCombatSystem.isRangedSkillLocked(mob);
            double surfaceGap = KaijuHeavyLocomotion.horizontalSurfaceGap(mob, target);

            if (mob.activeVfxAction().isEmpty()) {
                if (pendingAtomicBreath) {
                    pendingAtomicBreath = false;
                    if (!empLocked) {
                        mob.playAction("atomic_breath");
                        skillCooldown = 125;
                        mob.nextActionTick = mob.tickCount + 95;
                        return;
                    }
                }
                if (surfaceGap > 3.2D) {
                    boolean allowRepath = repathCooldown <= 0;
                    KaijuHeavyLocomotion.pursueTargetDualMode(mob, target, 0.92D, allowRepath);
                    if (allowRepath) {
                        repathCooldown = 10;
                    }
                } else {
                    mob.getNavigation().stop();
                }
            } else {
                return;
            }

            if (!hasRoaredLowHp && !empLocked && mob.getHealth() <= mob.getMaxHealth() * 0.50F
                    && mob.tickCount >= mob.nextActionTick) {
                hasRoaredLowHp = true;
                pendingAtomicBreath = true;
                mob.playAction("charge");
                mob.nextActionTick = mob.tickCount + 72;
                skillCooldown = 115;
                return;
            }

            Vec3 toTarget = target.position().subtract(mob.position());
            Vec3 fwd = Vec3.directionFromRotation(0.0F, mob.yBodyRot).normalize();
            double centerDist = Math.max(0.001D, toTarget.horizontalDistance());
            double facingDot = toTarget.horizontalDistanceSqr() > 1.0E-4D
                    ? (toTarget.x * fwd.x + toTarget.z * fwd.z) / centerDist : 1.0D;

            // Close-range rear ambush: whip tail sweep
            if (surfaceGap <= 7.5D && facingDot < -0.15D && meleeCooldown <= 0) {
                mob.playAction("tail_sweep");
                meleeCooldown = 54;
                mob.nextActionTick = mob.tickCount + 52;
                return;
            }

            // Large angle reorientation (>46 deg at ANY range, including close flanking): weighted pivot-step turn
            if (turnCooldown <= 0 && mob.tickCount >= mob.nextActionTick) {
                float yawDiff = KaijuHeavyLocomotion.yawDiffTo(mob, target.getX(), target.getZ());
                if (Math.abs(yawDiff) > 46.0F) {
                    mob.getNavigation().stop();
                    mob.playTurn(yawDiff);
                    turnCooldown = 56;
                    mob.nextActionTick = mob.tickCount + 40;
                    return;
                }
            }

            if (surfaceGap <= 6.2D && meleeCooldown <= 0) {
                if (!empLocked && skillCooldown <= 0 && mob.getHealth() <= mob.getMaxHealth() * 0.65F
                        && mob.getRandom().nextInt(3) == 0) {
                    mob.playAction("nuclear_pulse");
                    meleeCooldown = 68;
                    skillCooldown = 120;
                    mob.nextActionTick = mob.tickCount + 68;
                    return;
                }
                int slot = meleeIndex % 4;
                if (slot == 1) {
                    mob.playAction("claw_combo");
                    meleeCooldown = 46;
                } else if (slot == 2) {
                    mob.playAction("bite_lunge");
                    meleeCooldown = 46;
                } else if (slot == 3) {
                    mob.playAction("tail_sweep");
                    meleeCooldown = 56;
                } else {
                    mob.playAction("stomp");
                    meleeCooldown = 50;
                }
                meleeIndex++;
                mob.nextActionTick = mob.tickCount + meleeCooldown;
                return;
            }

            if (!empLocked && skillCooldown <= 0 && mob.tickCount >= mob.nextActionTick && surfaceGap <= 44.0D) {
                if (surfaceGap <= 11.5D && mob.getRandom().nextInt(4) == 0) {
                    mob.playAction("nuclear_pulse");
                    mob.nextActionTick = mob.tickCount + 68;
                    skillCooldown = 120;
                } else if (mob.getRandom().nextInt(3) == 0) {
                    pendingAtomicBreath = true;
                    mob.playAction("charge");
                    mob.nextActionTick = mob.tickCount + 72;
                    skillCooldown = 115;
                } else {
                    mob.playAction("atomic_breath");
                    mob.nextActionTick = mob.tickCount + 95;
                    skillCooldown = 115;
                }
            }
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        float adjusted = KaijuCombatSystem.modifyIncomingDamage(this, "godzilla", source, amount);
        if (adjusted <= 0.0F && amount > 0.0F) {
            return false;
        }
        boolean applied;
        this.committingDamage = true;
        try {
            applied = super.hurt(source, adjusted);
        } finally {
            this.committingDamage = false;
        }
        if (applied && !this.level().isClientSide && adjusted >= 10.0F
                && this.reactCooldown <= 0 && this.activeVfxAction().isEmpty()) {
            this.reactCooldown = 50;
            this.playAction("react");
        }
        return applied;
    }

    @Override
    public void setHealth(float health) {
        if (!this.level().isClientSide && this.tickCount > 0 && !this.committingDamage
                && health < this.getHealth() && KaijuAcademyBridge.blocksForcedDeath()) {
            return;
        }
        super.setHealth(health);
    }

    @Override
    public void die(DamageSource source) {
        if (!this.level().isClientSide && this.getHealth() > 0.0F && KaijuAcademyBridge.blocksForcedDeath()) {
            return;
        }
        super.die(source);
    }

    @Override
    public void kill() {
        if (KaijuAcademyBridge.blocksKillCommand()) {
            return; // Policy owned by ACA EsperDamageGuard; use /godzilla kaiju clear for cleanup.
        }
        super.kill();
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        this.playSound(KaijuSounds.STOMP_HEAVY.get(), 2.6F, 0.88F + this.getRandom().nextFloat() * 0.14F);
    }

    @Override
    public int getAmbientSoundInterval() {
        return 320;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return KaijuSounds.ROAR_GODZILLA.get();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return KaijuSounds.KAIJU_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return KaijuSounds.ROAR_GODZILLA.get();
    }

    @Override
    protected net.minecraft.world.entity.EntityDimensions getDefaultDimensions(net.minecraft.world.entity.Pose pose) {
        net.minecraft.world.entity.EntityDimensions base = super.getDefaultDimensions(pose);
        return base.withEyeHeight(base.height() * 0.83F);
    }
}
