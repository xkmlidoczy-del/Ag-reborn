package cn.academy.port.arsenal.entity;

import cn.academy.port.arsenal.item.ArsenalMuzzleHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 3D Cable Grapple Anchor supporting mag_grapple, odm_gear, bat_grapple, shinobi_arm, and web_shooter.
 * Tracks exact launch anchor style (pistol muzzle, wrist shooter, or dual waist ODM harness) so cables
 * never clip out of the player's eyeball or float detached from the held launcher.
 */
public class ArsenalGrappleEntity extends Projectile {
    public static final int STYLE_RIGHT_PISTOL = 0;
    public static final int STYLE_LEFT_PISTOL = 1;
    public static final int STYLE_RIGHT_WRIST = 2;
    public static final int STYLE_LEFT_WRIST = 3;
    public static final int STYLE_ODM_WAIST = 4;

    private static final EntityDataAccessor<Integer> CABLE_RGB =
            SynchedEntityData.defineId(ArsenalGrappleEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> ANCHORED =
            SynchedEntityData.defineId(ArsenalGrappleEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> ANCHOR_STYLE =
            SynchedEntityData.defineId(ArsenalGrappleEntity.class, EntityDataSerializers.INT);

    private double pullSpeed = 1.35;
    private boolean batGlideAfter;
    private boolean webSnareOnMob;
    private int anchoredTicks;

    public ArsenalGrappleEntity(EntityType<? extends ArsenalGrappleEntity> type, Level level) {
        super(type, level);
    }

    public void configure(LivingEntity owner, int cableRgb, double pullSpeed, boolean batGlide, boolean webSnare) {
        configure(owner, cableRgb, pullSpeed, batGlide, webSnare, STYLE_RIGHT_PISTOL);
    }

    public void configure(LivingEntity owner, int cableRgb, double pullSpeed, boolean batGlide, boolean webSnare, int anchorStyle) {
        setOwner(owner);
        entityData.set(CABLE_RGB, cableRgb);
        entityData.set(ANCHOR_STYLE, anchorStyle);
        this.pullSpeed = pullSpeed;
        this.batGlideAfter = batGlide;
        this.webSnareOnMob = webSnare;
    }

    public int cableRgb() {
        return entityData.get(CABLE_RGB);
    }

    public boolean anchored() {
        return entityData.get(ANCHORED);
    }

    public int anchorStyle() {
        return entityData.get(ANCHOR_STYLE);
    }

    /** Computes world-space cable attachment point(s) on the owner matching the exact equipment mount. */
    public Vec3 resolveOwnerAnchor(LivingEntity owner, float partialTick, int subStrand) {
        Vec3 lerpedBase = owner.getPosition(partialTick);
        Vec3 delta = lerpedBase.subtract(owner.position());
        int style = anchorStyle();
        if (style == STYLE_ODM_WAIST) {
            double side = (subStrand == 1) ? -1.0 : 1.0;
            return ArsenalMuzzleHelper.waistAnchor(owner, side).add(delta);
        }
        boolean wantRight = (style == STYLE_RIGHT_PISTOL || style == STYLE_RIGHT_WRIST);
        boolean mainIsRight = ArsenalMuzzleHelper.isRightHand(owner, InteractionHand.MAIN_HAND);
        InteractionHand hand = (wantRight == mainIsRight) ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        Vec3 local = (style == STYLE_RIGHT_WRIST || style == STYLE_LEFT_WRIST)
                ? ArsenalMuzzleHelper.wristEmitter(owner, hand)
                : ArsenalMuzzleHelper.pistolMuzzle(owner, hand);
        return local.add(delta);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(CABLE_RGB, 0x44D6FF);
        builder.define(ANCHORED, false);
        builder.define(ANCHOR_STYLE, STYLE_RIGHT_PISTOL);
    }

    @Override
    public void tick() {
        super.tick();
        Entity owner = getOwner();
        if (!(owner instanceof LivingEntity livingOwner) || !livingOwner.isAlive() || tickCount > 50 || owner.distanceToSqr(this) > 42.0 * 42.0) {
            if (!level().isClientSide) discard();
            return;
        }

        if (anchored()) {
            setDeltaMovement(Vec3.ZERO);
            anchoredTicks++;
            Vec3 toAnchor = position().subtract(livingOwner.position().add(0, 0.8, 0));
            double dist = toAnchor.length();
            if (dist < 2.8 || anchoredTicks > 16 || livingOwner.isShiftKeyDown()) {
                if (batGlideAfter && !level().isClientSide) {
                    livingOwner.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 100, 0, true, false));
                }
                Vec3 curVel = livingOwner.getDeltaMovement();
                livingOwner.setDeltaMovement(curVel.x * 0.28, Math.min(0.26, curVel.y * 0.65), curVel.z * 0.28);
                livingOwner.hurtMarked = true;
                livingOwner.fallDistance = 0.0f;
                if (!level().isClientSide) discard();
                return;
            }
            Vec3 pull = toAnchor.normalize().scale(pullSpeed);
            livingOwner.setDeltaMovement(
                    livingOwner.getDeltaMovement().scale(0.25).add(pull.x, Math.max(pull.y + 0.12, 0.22), pull.z)
            );
            livingOwner.hurtMarked = true;
            livingOwner.fallDistance = 0.0f;
            return;
        }

        HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
        if (hit.getType() != HitResult.Type.MISS) {
            onHit(hit);
        }
        if (!anchored()) {
            Vec3 v = getDeltaMovement();
            setPos(getX() + v.x, getY() + v.y, getZ() + v.z);
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        setPos(result.getLocation());
        setDeltaMovement(Vec3.ZERO);
        entityData.set(ANCHORED, true);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        if (result.getEntity() instanceof LivingEntity target && target != getOwner()) {
            if (webSnareOnMob) {
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 5));
            } else if (getOwner() instanceof Player player) {
                Vec3 pull = position().subtract(player.position()).normalize().scale(pullSpeed);
                player.setDeltaMovement(pull.x, Math.max(0.32, pull.y), pull.z);
                player.hurtMarked = true;
                player.fallDistance = 0.0f;
            }
        }
        if (!level().isClientSide) discard();
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(CABLE_RGB, tag.getInt("CableRgb"));
        entityData.set(ANCHORED, tag.getBoolean("Anchored"));
        entityData.set(ANCHOR_STYLE, tag.getInt("AnchorStyle"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("CableRgb", cableRgb());
        tag.putBoolean("Anchored", anchored());
        tag.putInt("AnchorStyle", anchorStyle());
    }
}
