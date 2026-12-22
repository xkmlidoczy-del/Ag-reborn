package dev.lenovo.godzilla.entity;

import dev.lenovo.godzilla.effect.KaijuEffects;
import dev.lenovo.godzilla.academy.KaijuAcademyBridge;
import dev.lenovo.godzilla.sound.KaijuSounds;
import java.util.EnumSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

/** One animation-driven runtime shared by all 15 reference-built kaiju, with heavy turning, bulldozer physics & faction AI. */
public final class KaijuEntity extends Monster implements GeoEntity {
    private static final Set<String> TRIGGERABLE_ACTIONS = Set.copyOf(KaijuDefinition.ACTIONS);

    private static final EntityDataAccessor<String> DATA_VFX_ACTION =
            SynchedEntityData.defineId(KaijuEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> DATA_VFX_TICK =
            SynchedEntityData.defineId(KaijuEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_AIM_PITCH =
            SynchedEntityData.defineId(KaijuEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_TURN_SIGN =
            SynchedEntityData.defineId(KaijuEntity.class, EntityDataSerializers.FLOAT);

    private final KaijuDefinition definition;
    private final AnimatableInstanceCache animationCache = GeckoLibUtil.createInstanceCache(this);
    private int nextActionTick;
    private int airborneTicks = 0;
    private int semiAerialFlightTicks = 0;
    private float turnSign = 1.0F;
    private float turnTargetDegrees = 55.0F;
    private double stuckCheckX;
    private double stuckCheckZ;
    private int stuckTicks = 0;
    private boolean committingDamage = false;

    public KaijuEntity(EntityType<? extends Monster> type, Level level, KaijuDefinition definition) {
        super(type, level);
        this.definition = definition;
        this.xpReward = (int) Math.max(45.0D, definition.health() / 8.0D);
        this.lookControl = new KaijuHeavyLocomotion.HeavyLookControl(this, definition.id());
        if (definition.isFlyer()) {
            this.moveControl = new KaijuHeavyLocomotion.HeavyFlyingMoveControl(this, definition.id());
        } else {
            this.moveControl = new KaijuHeavyLocomotion.HeavyGroundMoveControl(this, definition.id());
        }
        KaijuAcademyBridge.installSkillPower(this, definition.effectiveDamageUnit());
    }

    private KaijuDefinition resolveDefinition() {
        if (this.definition != null) {
            return this.definition;
        }
        var key = BuiltInRegistries.ENTITY_TYPE.getKey(this.getType());
        return key == null ? null : KaijuDefinition.byId(key.getPath());
    }

    private String resolveSpeciesId() {
        KaijuDefinition def = resolveDefinition();
        if (def != null) {
            return def.id();
        }
        var key = BuiltInRegistries.ENTITY_TYPE.getKey(this.getType());
        return key != null ? key.getPath() : "kong";
    }

    @Override
    public float maxUpStep() {
        return definition != null && definition.isFlyer() ? 1.6F : 1.15F;
    }

    @Override
    protected BodyRotationControl createBodyControl() {
        return new KaijuHeavyLocomotion.HeavyBodyRotationControl(this, resolveSpeciesId());
    }

    @Override
    public int getMaxHeadYRot() {
        return KaijuHeavyLocomotion.maxHeadLeadDeg(resolveSpeciesId());
    }

    @Override
    public int getHeadRotSpeed() {
        return Math.max(2, Math.round(KaijuHeavyLocomotion.maxBodyYawPerTick(resolveSpeciesId())));
    }

    private boolean isFlyerSpecies() {
        KaijuDefinition def = resolveDefinition();
        return def != null && def.isFlyer();
    }

    private float defaultAimPitch() {
        KaijuDefinition def = resolveDefinition();
        return def == null ? 16.0F : Mth.clamp(def.height() * 1.35F, 10.0F, 24.0F);
    }

    @Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_VFX_ACTION, "");
        builder.define(DATA_VFX_TICK, 0);
        builder.define(DATA_AIM_PITCH, 10.5F);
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

    public int airborneTicks() {
        return this.airborneTicks;
    }

    public static AttributeSupplier.Builder createAttributes(KaijuDefinition definition) {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, definition.effectiveHealth())
                .add(Attributes.ATTACK_DAMAGE, definition.effectiveAttack())
                .add(Attributes.ARMOR, definition.effectiveArmor())
                .add(Attributes.ARMOR_TOUGHNESS, definition.armorToughness())
                .add(Attributes.MOVEMENT_SPEED, definition.movementSpeed())
                .add(Attributes.FLYING_SPEED, definition.movementSpeed() * 1.85D)
                .add(Attributes.FOLLOW_RANGE, definition.followRange())
                .add(Attributes.KNOCKBACK_RESISTANCE, definition.knockbackResistance());
    }

    public KaijuDefinition definition() {
        return definition;
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        if (isFlyerSpecies()) {
            FlyingPathNavigation nav = new FlyingPathNavigation(this, level);
            nav.setCanOpenDoors(false);
            nav.setCanFloat(true);
            nav.setCanPassDoors(true);
            return nav;
        }
        return super.createNavigation(level);
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        KaijuDefinition def = resolveDefinition();
        if (def != null && (def.isFlyer() || def.isSemiAerial())) {
            return false;
        }
        return super.causeFallDamage(fallDistance, multiplier, source);
    }

    @Override
    protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) {
        KaijuDefinition def = resolveDefinition();
        if (def == null || (!def.isFlyer() && !def.isSemiAerial())) {
            super.checkFallDamage(y, onGround, state, pos);
        }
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
        if (isFlyerSpecies()) {
            this.goalSelector.addGoal(2, new KaijuAerialCombatGoal(this));
            this.goalSelector.addGoal(5, new KaijuAerialPatrolGoal(this));
        } else {
            this.goalSelector.addGoal(2, new KaijuCombatBrainGoal(this));
            this.goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.55D));
        }
        String spId = resolveSpeciesId();
        this.goalSelector.addGoal(7, new KaijuHeavyLocomotion.DecisiveLookAtPlayerGoal(this, spId));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        KaijuCombatSystem.registerFactionTargets(this, spId);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        RawAnimation idle = RawAnimation.begin().thenLoop(KaijuDefinition.animation(definition.id(), "idle"));
        RawAnimation walk = RawAnimation.begin().thenLoop(KaijuDefinition.animation(definition.id(), "walk"));
        if (definition.isSemiAerial()) {
            RawAnimation walkGround = RawAnimation.begin().thenLoop(KaijuDefinition.animation(definition.id(), "walk_ground"));
            controllers.add(new AnimationController<>(this, "locomotion", 8, state -> {
                boolean airborne = this.airborneTicks >= 6 || (this.isNoGravity() && !this.onGround());
                if (airborne) {
                    return state.setAndContinue(walk);
                }
                boolean pivotingOnGround = !this.isNoAi()
                        && Math.abs(Mth.wrapDegrees(this.yBodyRot - this.yBodyRotO)) > 0.42F;
                return state.setAndContinue((state.isMoving() || pivotingOnGround) ? walkGround : idle);
            }));
        } else {
            controllers.add(new AnimationController<>(this, "locomotion", 8, state -> {
                boolean activeRotation = !this.isNoAi()
                        && (definition.isFlyer() ? !this.onGround() : this.onGround())
                        && Math.abs(Mth.wrapDegrees(this.yBodyRot - this.yBodyRotO)) > 0.42F;
                return state.setAndContinue((state.isMoving() || activeRotation) ? walk : idle);
            }));
        }

        AnimationController<KaijuEntity> actions = new AnimationController<>(this, "kaiju_actions", 9,
                state -> PlayState.STOP);
        for (String action : KaijuDefinition.ACTIONS) {
            String animation = KaijuDefinition.animation(definition.id(), action);
            actions.triggerableAnim(action, RawAnimation.begin().thenPlay(animation));
        }
        controllers.add(actions);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return animationCache;
    }

    /** Trigger names are stable across species and map directly to animation.<id>.<action>. */
    public boolean playAction(String action) {
        if (this.level().isClientSide || !TRIGGERABLE_ACTIONS.contains(action)) {
            return false;
        }
        this.turnSign = 1.0F;
        this.turnTargetDegrees = 55.0F;
        this.entityData.set(DATA_TURN_SIGN, 1.0F);
        this.triggerAnim("kaiju_actions", action);
        this.entityData.set(DATA_VFX_ACTION, action);
        this.entityData.set(DATA_VFX_TICK, 1);
        if (this.getTarget() == null) {
            this.entityData.set(DATA_AIM_PITCH, defaultAimPitch());
        }
        return true;
    }

    /** Plays the heavy 40-tick pivot-step turn signed toward the target bearing. */
    public boolean playTurn(float signedAngleOrSign) {
        if (this.level().isClientSide) {
            return false;
        }
        this.turnSign = signedAngleOrSign < 0.0F ? -1.0F : 1.0F;
        float mag = Math.abs(signedAngleOrSign);
        this.turnTargetDegrees = mag <= 2.0F ? 50.0F : Mth.clamp(mag, 34.0F, 54.0F);
        this.entityData.set(DATA_TURN_SIGN, this.turnSign);
        this.triggerAnim("kaiju_actions", "turn");
        this.entityData.set(DATA_VFX_ACTION, "turn");
        this.entityData.set(DATA_VFX_TICK, 1);
        if (this.getTarget() == null) {
            this.entityData.set(DATA_AIM_PITCH, defaultAimPitch());
        }
        return true;
    }

    /** Cleanly stops any active triggered animation and VFX timer for back-to-back multi-angle capture replays. */
    public void resetActionState() {
        if (this.level().isClientSide) {
            return;
        }
        this.turnSign = 1.0F;
        this.turnTargetDegrees = 55.0F;
        this.entityData.set(DATA_TURN_SIGN, 1.0F);
        this.semiAerialFlightTicks = 0;
        String prev = this.entityData.get(DATA_VFX_ACTION);
        if (!prev.isEmpty()) {
            this.stopTriggeredAnim("kaiju_actions", prev);
        }
        for (String act : TRIGGERABLE_ACTIONS) {
            this.stopTriggeredAnim("kaiju_actions", act);
        }
        this.entityData.set(DATA_VFX_ACTION, "");
        this.entityData.set(DATA_VFX_TICK, 0);
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean hit;
        if (target instanceof LivingEntity living && !this.level().isClientSide) {
            float dmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE);
            hit = KaijuAcademyBridge.hurt(living, this.damageSources().mobAttack(this), dmg);
        } else {
            hit = super.doHurtTarget(target);
        }
        if (hit && !this.level().isClientSide && this.tickCount >= this.nextActionTick && this.activeVfxAction().isEmpty()) {
            this.playAction("attack");
            this.nextActionTick = this.tickCount + 28;
        }
        return hit;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        float adjusted = KaijuCombatSystem.modifyIncomingDamage(this, definition.id(), source, amount);
        if (adjusted <= 0.0F && amount > 0.0F) {
            return false;
        }
        boolean hurt;
        this.committingDamage = true;
        try {
            hurt = super.hurt(source, adjusted);
        } finally {
            this.committingDamage = false;
        }
        if (hurt && !this.level().isClientSide && adjusted >= 8.0F
                && this.tickCount >= this.nextActionTick && this.activeVfxAction().isEmpty()) {
            this.playAction("react");
            this.nextActionTick = this.tickCount + 18;
        }
        return hurt;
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
        if (!this.level().isClientSide) {
            KaijuCombatSystem.onKaijuDeath(this, definition.id(), source);
        }
    }

    @Override
    public void kill() {
        if (KaijuAcademyBridge.blocksKillCommand()) {
            return; // Policy owned by ACA EsperDamageGuard; use /godzilla kaiju clear for cleanup.
        }
        super.kill();
    }

    @Override
    public void tick() {
        if (!this.level().isClientSide) {
            if (definition.isFlyer()) {
                this.setNoGravity(!this.isNoAi());
            } else if (definition.isSemiAerial()) {
                if (!this.isNoAi()) {
                    LivingEntity tgt = this.getTarget();
                    if (tgt != null && tgt.isAlive()) {
                        double sGap = KaijuHeavyLocomotion.horizontalSurfaceGap(this, tgt);
                        if (sGap > 20.0D || tgt.getY() > this.getY() + 6.0D) {
                            this.semiAerialFlightTicks = Math.max(this.semiAerialFlightTicks, 50);
                        } else if (sGap <= 8.5D && tgt.getY() <= this.getY() + 3.5D) {
                            this.semiAerialFlightTicks = Math.max(0, this.semiAerialFlightTicks - 2);
                        }
                    }
                    if (this.semiAerialFlightTicks > 0) {
                        this.semiAerialFlightTicks--;
                    }
                }
                boolean wantsAir = this.semiAerialFlightTicks > 0
                        || (!this.onGround()
                                && (this.getDeltaMovement().horizontalDistanceSqr() > 1.0E-4D
                                        || (this.getMoveControl().hasWanted() && this.getMoveControl().getWantedY() > this.getY() + 1.5D)));
                this.setNoGravity(wantsAir && !this.isNoAi());
            }

            // Pre-movement bulldozer pass: pulverize trees, fences, waterlogged clutter & spikes BEFORE Entity.move() runs
            String preActive = this.entityData.get(DATA_VFX_ACTION);
            boolean preCasting = !preActive.isEmpty() && this.entityData.get(DATA_VFX_TICK) > 0 && !"turn".equals(preActive);
            boolean tryingToMove = !this.isNoAi() && !preCasting
                    && (this.getMoveControl().hasWanted() || !this.getNavigation().isDone() || this.getTarget() != null);
            boolean forceUnstuck = false;
            if (tryingToMove && !definition.isFlyer()) {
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
            boolean heavyLocomotion = "heavy_attack".equals(preActive) || "sweep_attack".equals(preActive);
            KaijuTerrainEffects.tickLocomotionTrampleAndBreak(
                    this, definition.id(), this.tickCount, heavyLocomotion, forceUnstuck, tryingToMove);
        }

        super.tick();
        if (definition.isSemiAerial()) {
            boolean highAboveGround = !this.onGround()
                    && this.level().noCollision(this.getBoundingBox().move(0.0D, -1.5D, 0.0D));
            if (this.onGround() && this.semiAerialFlightTicks <= 0) {
                this.airborneTicks = 0;
            } else if (highAboveGround || this.isNoGravity() || this.semiAerialFlightTicks > 0) {
                this.airborneTicks = Math.min(40, this.airborneTicks + 1);
            } else {
                this.airborneTicks = Math.max(0, this.airborneTicks - 1);
            }
        }
        if (this.level().isClientSide) {
            return;
        }

        KaijuCombatSystem.tickSpeciesPassivesAndHabitat(this, definition.id());

        // Autonomous King Ghidorah semi-aerial takeoff & banking swoop chase when engaging distant or flying targets
        if (definition.isSemiAerial() && this.semiAerialFlightTicks > 0 && !this.isNoAi() && this.activeVfxAction().isEmpty()) {
            LivingEntity airTarget = this.getTarget();
            if (airTarget != null && airTarget.isAlive()) {
                this.getNavigation().stop();
                int groundY = this.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        this.blockPosition().getX(), this.blockPosition().getZ());
                double desiredY = Math.max(airTarget.getY() + 8.5D, groundY + 9.5D);
                Vec3 toT = new Vec3(airTarget.getX() - this.getX(), desiredY - this.getY(), airTarget.getZ() - this.getZ());
                double hLen = Math.sqrt(toT.x * toT.x + toT.z * toT.z);
                if (hLen > 0.5D) {
                    float tYaw = (float) (Mth.atan2(toT.z, toT.x) * (180.0D / Math.PI)) - 90.0F;
                    float maxAirYaw = KaijuHeavyLocomotion.maxBodyYawPerTick(definition.id()) * 1.45F;
                    this.yBodyRot += Mth.clamp(Mth.wrapDegrees(tYaw - this.yBodyRot), -maxAirYaw, maxAirYaw);
                    this.setYRot(this.yBodyRot);
                    this.yHeadRot = Mth.rotateIfNecessary(this.yHeadRot, this.yBodyRot, getMaxHeadYRot());
                }
                Vec3 fwd = Vec3.directionFromRotation(0.0F, this.yBodyRot).normalize();
                double vx = hLen > 0.5D ? fwd.x * 0.46D : 0.0D;
                double vz = hLen > 0.5D ? fwd.z * 0.46D : 0.0D;
                double vy = Mth.clamp(toT.y * 0.14D, -0.26D, 0.38D);
                Vec3 curV = this.getDeltaMovement();
                this.setDeltaMovement(Mth.lerp(0.32D, curV.x, vx), Mth.lerp(0.32D, curV.y, vy), Mth.lerp(0.32D, curV.z, vz));
            }
        }

        // Rhythmic stomp sound during continuous MoveControl heavy pivoting on the ground
        if (!definition.isFlyer() && !this.isNoAi() && this.onGround() && this.activeVfxAction().isEmpty()
                && this.getDeltaMovement().horizontalDistanceSqr() < 0.0035D
                && Math.abs(Mth.wrapDegrees(this.yBodyRot - this.yBodyRotO)) > 0.85F
                && this.tickCount % 18 == 0) {
            this.playSound(KaijuSounds.stompFor(definition.id()), 1.85F, 0.86F + this.getRandom().nextFloat() * 0.12F);
        }

        if ((definition.isFlyer() || this.airborneTicks >= 6) && !this.isNoAi()
                && this.tickCount % 32 == 0 && this.getDeltaMovement().horizontalDistanceSqr() > 0.001D) {
            this.playSound(KaijuSounds.wingFlapFor(definition.id()), 2.0F, 0.92F + this.getRandom().nextFloat() * 0.16F);
        }
        KaijuTerrainEffects.tickAmbientEnvironment(this, definition.id(), this.tickCount);

        String active = this.entityData.get(DATA_VFX_ACTION);
        int elapsed = this.entityData.get(DATA_VFX_TICK);
        if (!active.isEmpty() && elapsed > 0) {
            KaijuVfxProfile.Spec spec = KaijuVfxProfile.resolve(definition.id(), active);
            LivingEntity aimTarget = this.getTarget();

            if ("roar".equals(active) || "taunt".equals(active)) {
                var vel = this.getDeltaMovement();
                boolean holdAir = definition.isFlyer() || (definition.isSemiAerial() && this.airborneTicks >= 6);
                if ("roar".equals(active) && !holdAir && aimTarget != null && aimTarget.isAlive() && this.onGround()) {
                    float yd = Math.abs(KaijuHeavyLocomotion.yawDiffTo(this, aimTarget.getX(), aimTarget.getZ()));
                    if (yd < 38.0F) {
                        Vec3 fwd = Vec3.directionFromRotation(0.0F, this.yBodyRot).normalize();
                        this.setDeltaMovement(Mth.lerp(0.25D, vel.x, fwd.x * 0.07D), vel.y, Mth.lerp(0.25D, vel.z, fwd.z * 0.07D));
                    } else {
                        this.setDeltaMovement(vel.x * 0.18D, vel.y, vel.z * 0.18D);
                    }
                } else {
                    this.setDeltaMovement(vel.x * 0.18D, holdAir ? vel.y * 0.18D : vel.y, vel.z * 0.18D);
                }
            } else if ("special_attack".equals(active) || "signature".equals(active) || "sweep_attack".equals(active)) {
                var vel = this.getDeltaMovement();
                boolean holdAir = definition.isFlyer() || (definition.isSemiAerial() && this.airborneTicks >= 6);
                this.setDeltaMovement(vel.x * 0.18D, holdAir ? vel.y * 0.18D : vel.y, vel.z * 0.18D);
            } else if ("heavy_attack".equals(active) || "attack".equals(active)) {
                var vel = this.getDeltaMovement();
                if ("heavy_attack".equals(active) && elapsed == spec.startTick() && !definition.isFlyer()) {
                    Vec3 fwd = Vec3.directionFromRotation(0.0F, this.yBodyRot).normalize();
                    this.setDeltaMovement(fwd.x * 0.55D, vel.y, fwd.z * 0.55D);
                } else if (elapsed < spec.startTick()) {
                    this.setDeltaMovement(vel.x * 0.45D, vel.y, vel.z * 0.45D);
                }
            }

            if ("turn".equals(active)) {
                var vel = this.getDeltaMovement();
                double keepMom = aimTarget != null ? 0.30D : 0.15D;
                this.setDeltaMovement(vel.x * keepMom, definition.isFlyer() ? vel.y * keepMom : vel.y, vel.z * keepMom);
                float u0 = Mth.clamp(((elapsed - 1) / 40.0F - 0.06F) / 0.88F, 0.0F, 1.0F);
                float u1 = Mth.clamp((elapsed / 40.0F - 0.06F) / 0.88F, 0.0F, 1.0F);
                float s0 = u0 * u0 * u0 * (u0 * (u0 * 6.0F - 15.0F) + 10.0F);
                float s1 = u1 * u1 * u1 * (u1 * (u1 * 6.0F - 15.0F) + 10.0F);
                float usedTurn = Math.abs(Mth.wrapDegrees(this.yBodyRot - this.yBodyRotO));
                float remTurn = Math.max(0.0F, 3.30F - usedTurn);
                float stepTurn = Mth.clamp((s1 - s0) * this.turnTargetDegrees * this.turnSign, -remTurn, remTurn);
                this.yBodyRot += stepTurn;
                this.setYRot(this.yBodyRot);
                this.yHeadRot = Mth.rotateIfNecessary(this.yHeadRot, this.yBodyRot, getMaxHeadYRot());
                if (definition.isFlyer()) {
                    if (elapsed == 14 || elapsed == 28) {
                        this.playSound(KaijuSounds.wingFlapFor(definition.id()), 2.4F, 0.90F + this.getRandom().nextFloat() * 0.12F);
                    }
                } else if (elapsed == 19 || elapsed == 33) {
                    this.playSound(KaijuSounds.stompFor(definition.id()), 2.7F, 0.84F + this.getRandom().nextFloat() * 0.10F);
                }
            } else if (!"react".equals(active)) {
                boolean stationaryPosture = "roar".equals(active) || "taunt".equals(active);
                if (aimTarget != null && aimTarget.isAlive()) {
                    double dx = aimTarget.getX() - this.getX();
                    double dz = aimTarget.getZ() - this.getZ();
                    double horiz = Math.sqrt(dx * dx + dz * dz);
                    if (!stationaryPosture && horiz > 0.5D) {
                        float targetYaw = (float) (Mth.atan2(dz, dx) * (180.0D / Math.PI)) - 90.0F;
                        float maxTickRate = KaijuHeavyLocomotion.maxBodyYawPerTick(definition.id());
                        float usedYaw = Math.abs(Mth.wrapDegrees(this.yBodyRot - this.yBodyRotO));
                        float maxAimRate = Math.max(0.0F, Math.min(maxTickRate * 0.78F, maxTickRate - usedYaw));
                        float deltaYaw = Mth.clamp(Mth.wrapDegrees(targetYaw - this.yBodyRot), -maxAimRate, maxAimRate);
                        this.yBodyRot += deltaYaw;
                        this.setYRot(this.yBodyRot);
                        this.yHeadRot = Mth.rotateIfNecessary(this.yHeadRot, this.yBodyRot, getMaxHeadYRot());
                    }
                    double mouthY = this.getY() + this.getBbHeight() * spec.originHeightRatio();
                    double targetY = aimTarget.getY() + aimTarget.getBbHeight() * 0.55D;
                    float pitch = (float) Math.toDegrees(-Math.atan2(targetY - mouthY, Math.max(1.0D, horiz)));
                    this.entityData.set(DATA_AIM_PITCH, Mth.clamp(pitch, -48.0F, 52.0F));
                } else {
                    this.entityData.set(DATA_AIM_PITCH, defaultAimPitch());
                }
            }
            KaijuVfxProfile.tickServerAttack(this, definition.id(), active, elapsed);
            if (elapsed >= Math.max(20, spec.totalTicks())) {
                this.entityData.set(DATA_VFX_ACTION, "");
                this.entityData.set(DATA_VFX_TICK, 0);
                this.entityData.set(DATA_AIM_PITCH, defaultAimPitch());
            } else {
                this.entityData.set(DATA_VFX_TICK, elapsed + 1);
            }
        }
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        this.playSound(KaijuSounds.stompFor(definition.id()), 2.3F, 0.88F + this.getRandom().nextFloat() * 0.18F);
    }

    @Override
    public int getAmbientSoundInterval() {
        return 320;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return KaijuSounds.roarFor(definition.id());
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return KaijuSounds.KAIJU_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return KaijuSounds.roarFor(definition.id());
    }

    @Override
    protected net.minecraft.world.entity.EntityDimensions getDefaultDimensions(net.minecraft.world.entity.Pose pose) {
        net.minecraft.world.entity.EntityDimensions base = super.getDefaultDimensions(pose);
        return base.withEyeHeight(base.height() * 0.82F);
    }

    private static final class KaijuAerialPatrolGoal extends Goal {
        private final KaijuEntity mob;
        private double tx, ty, tz;
        private int repathTicks;

        private KaijuAerialPatrolGoal(KaijuEntity mob) {
            this.mob = mob;
            this.setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return mob.getTarget() == null && mob.activeVfxAction().isEmpty() && !mob.isNoAi();
        }

        @Override
        public void start() {
            pickWaypoint();
        }

        @Override
        public void tick() {
            if (--repathTicks <= 0 || mob.distanceToSqr(tx, ty, tz) < 36.0D) {
                pickWaypoint();
            }
            mob.getMoveControl().setWantedPosition(tx, ty, tz, 1.05D);
        }

        private void pickWaypoint() {
            repathTicks = 65;
            double ang = mob.getRandom().nextDouble() * Math.PI * 2.0D;
            double dist = 20.0D + mob.getRandom().nextDouble() * 26.0D;
            double wx = mob.getX() + Math.cos(ang) * dist;
            double wz = mob.getZ() + Math.sin(ang) * dist;
            int ground = mob.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(wx), Mth.floor(wz));
            double wy = ground + 10.0D + mob.getRandom().nextDouble() * 12.0D;
            this.tx = wx;
            this.ty = wy;
            this.tz = wz;
        }
    }

    /** Ground / semi-aerial context-aware combat brain with surface-gap reach, dual-mode bulldozer pursuit & heavy pivot turns. */
    private static final class KaijuCombatBrainGoal extends Goal {
        private final KaijuEntity mob;
        private int repathCooldown;
        private int meleeCooldown;
        private int skillCooldown;
        private int turnCooldown;
        private int meleeIndex;
        private boolean hasRoaredAggro;
        private boolean hasRoaredLowHp;

        private KaijuCombatBrainGoal(KaijuEntity mob) {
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
            String sp = mob.definition().id();
            mob.getLookControl().setLookAt(target, 16.0F, 14.0F);
            if (repathCooldown > 0) repathCooldown--;
            if (meleeCooldown > 0) meleeCooldown--;
            if (turnCooldown > 0) turnCooldown--;
            skillCooldown = KaijuCombatSystem.decrementSkillCooldown(mob, sp, skillCooldown);

            double surfaceGap = KaijuHeavyLocomotion.horizontalSurfaceGap(mob, target);
            double meleeGap = Math.max(4.8D, Math.min(7.5D, mob.definition().width() * 0.35D + 2.2D));
            double sweepGap = meleeGap + 3.2D;
            double specialGap = Math.max(28.0D, mob.definition().width() * 1.4D + 20.0D);

            if (mob.activeVfxAction().isEmpty()) {
                if (!mob.definition().isSemiAerial() || mob.semiAerialFlightTicks <= 0) {
                    if (surfaceGap > meleeGap * 0.52D) {
                        boolean allowRepath = repathCooldown <= 0;
                        KaijuHeavyLocomotion.pursueTargetDualMode(mob, target, 0.96D, allowRepath);
                        if (allowRepath) {
                            repathCooldown = 10;
                        }
                    } else {
                        mob.getNavigation().stop();
                    }
                }
            } else {
                return;
            }

            if (!hasRoaredLowHp && mob.getHealth() <= mob.getMaxHealth() * 0.50F && mob.tickCount >= mob.nextActionTick) {
                hasRoaredLowHp = true;
                if ("kong".equals(sp)) {
                    mob.playAction("signature"); // Kong beats chest & charges battle-axe on Phase-2!
                } else {
                    mob.playAction("roar");
                }
                mob.nextActionTick = mob.tickCount + 70;
                skillCooldown = 75;
                return;
            }

            Vec3 toTarget = target.position().subtract(mob.position());
            Vec3 fwd = Vec3.directionFromRotation(0.0F, mob.yBodyRot).normalize();
            double centerDist = Math.max(0.001D, toTarget.horizontalDistance());
            double facingDot = toTarget.horizontalDistanceSqr() > 1.0E-4D
                    ? (toTarget.x * fwd.x + toTarget.z * fwd.z) / centerDist : 1.0D;

            if (surfaceGap <= sweepGap && facingDot < -0.15D && meleeCooldown <= 0) {
                mob.playAction("sweep_attack");
                meleeCooldown = applyKongMeleeHaste(sp, 52);
                mob.nextActionTick = mob.tickCount + meleeCooldown;
                return;
            }

            // Ground Titan bidirectional heavy pivot-step turn when target is off-axis (>46 deg at ANY distance)
            if (mob.onGround() && turnCooldown <= 0 && mob.tickCount >= mob.nextActionTick) {
                float yawDiff = KaijuHeavyLocomotion.yawDiffTo(mob, target.getX(), target.getZ());
                if (Math.abs(yawDiff) > 46.0F) {
                    mob.getNavigation().stop();
                    mob.playTurn(yawDiff);
                    turnCooldown = 56;
                    mob.nextActionTick = mob.tickCount + 40;
                    return;
                }
            }

            if (surfaceGap <= meleeGap && meleeCooldown <= 0) {
                int nearbyHostiles = mob.level().getEntitiesOfClass(LivingEntity.class,
                        mob.getBoundingBox().inflate(sweepGap * 0.85D, 4.0D, sweepGap * 0.85D),
                        e -> e != mob && e.isAlive() && !KaijuCombatSystem.areAllied(mob, e)
                                && !(e instanceof Player p && (p.isCreative() || p.isSpectator()))).size();
                if (nearbyHostiles >= 2 && (meleeIndex % 4 == 2)) {
                    mob.playAction("sweep_attack");
                    meleeCooldown = applyKongMeleeHaste(sp, 54);
                } else if (meleeIndex % 4 == 3) {
                    mob.playAction("leap_slam");
                    meleeCooldown = applyKongMeleeHaste(sp, 50);
                } else if (meleeIndex % 2 == 1) {
                    mob.playAction("heavy_attack");
                    meleeCooldown = applyKongMeleeHaste(sp, 58);
                } else {
                    mob.playAction("attack");
                    meleeCooldown = applyKongMeleeHaste(sp, 44);
                }
                meleeIndex++;
                mob.nextActionTick = mob.tickCount + meleeCooldown;
                return;
            }

            boolean empLocked = KaijuCombatSystem.isRangedSkillLocked(mob);
            if (skillCooldown <= 0 && mob.tickCount >= mob.nextActionTick && surfaceGap <= specialGap) {
                boolean preferSig = (surfaceGap <= sweepGap * 1.35D && mob.getRandom().nextInt(3) == 0)
                        || ("kong".equals(sp) && !mob.hasEffect(KaijuEffects.NUCLEAR_OVERLOAD) && mob.getRandom().nextInt(2) == 0)
                        || ("kiryu".equals(sp) && mob.getRandom().nextInt(2) == 0);
                if (preferSig) {
                    if (empLocked && "kiryu".equals(sp)) {
                        return; // Kiryu missile rack jammed by MUTO EMP lock
                    }
                    mob.playAction("signature");
                    skillCooldown = 95;
                } else {
                    if (empLocked && ("kiryu".equals(sp) || "gigan".equals(sp))) {
                        if ("gigan".equals(sp) && surfaceGap <= sweepGap * 1.50D) {
                            mob.playAction("signature"); // Gigan falls back to physical dual-hook rush when laser is EMP-jammed!
                            skillCooldown = 85;
                            mob.nextActionTick = mob.tickCount + 85;
                        }
                        return;
                    }
                    mob.playAction("special_attack");
                    skillCooldown = 115;
                }
                mob.nextActionTick = mob.tickCount + 92;
            }
        }

        private int applyKongMeleeHaste(String species, int baseCd) {
            if ("kong".equals(species) && mob.hasEffect(KaijuEffects.HABITAT_RESONANCE)) {
                return Math.max(24, Math.round(baseCd * 0.80F));
            }
            return baseCd;
        }
    }

    private static final class KaijuAerialCombatGoal extends Goal {
        private final KaijuEntity mob;
        private double orbitAngle;
        private int swoopCooldown;
        private int aerialIdx;

        private KaijuAerialCombatGoal(KaijuEntity mob) {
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
        public void tick() {
            LivingEntity target = mob.getTarget();
            if (target == null || !target.isAlive()) return;
            mob.getLookControl().setLookAt(target, 18.0F, 16.0F);
            orbitAngle += 0.036D;
            swoopCooldown = KaijuCombatSystem.decrementSkillCooldown(mob, mob.definition().id(), swoopCooldown);
            double surfaceGap = KaijuHeavyLocomotion.horizontalSurfaceGap(mob, target);
            if (swoopCooldown <= 0 && surfaceGap <= 26.0D && mob.activeVfxAction().isEmpty()) {
                String clip = switch (aerialIdx % 6) {
                    case 1 -> "heavy_attack";
                    case 2 -> "signature";
                    case 3 -> "sweep_attack";
                    case 4 -> "special_attack";
                    case 5 -> "leap_slam";
                    default -> "attack";
                };
                aerialIdx++;
                mob.playAction(clip);
                swoopCooldown = 60;
            }
            String active = mob.activeVfxAction();
            boolean divingStrike = "attack".equals(active) || "heavy_attack".equals(active)
                    || "leap_slam".equals(active) || "sweep_attack".equals(active);
            double r = divingStrike ? 5.0D : 16.5D;
            double desiredX = target.getX() + Math.cos(orbitAngle) * r;
            double desiredZ = target.getZ() + Math.sin(orbitAngle) * r;
            double desiredY = target.getY() + target.getBbHeight() * 0.60D + (divingStrike ? 2.2D : 7.5D);
            mob.getMoveControl().setWantedPosition(desiredX, desiredY, desiredZ, divingStrike ? 1.32D : 1.18D);
        }
    }
}
