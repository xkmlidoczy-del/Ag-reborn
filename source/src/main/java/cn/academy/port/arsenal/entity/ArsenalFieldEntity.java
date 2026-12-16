package cn.academy.port.arsenal.entity;

import cn.academy.port.arsenal.ArsenalBalanceCap;
import cn.academy.port.arsenal.ArsenalPayloads;
import cn.academy.port.arsenal.ArsenalRegistries;
import cn.academy.port.arsenal.PlayerArsenalData;
import cn.academy.port.arsenal.compat.BioHumArsenalBridge;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Deployed 3D tactical devices, rideable Motivated Plastic Chair, sanctuaries, portals & Flying Thunder God kunai.
 */
public class ArsenalFieldEntity extends Entity implements GeoEntity {
    private static final EntityDataAccessor<String> VISUAL_ID =
            SynchedEntityData.defineId(ArsenalFieldEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> FIELD_KIND =
            SynchedEntityData.defineId(ArsenalFieldEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> SUB_MODE =
            SynchedEntityData.defineId(ArsenalFieldEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> RADIUS =
            SynchedEntityData.defineId(ArsenalFieldEntity.class, EntityDataSerializers.FLOAT);

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private final Map<UUID, Long> portalTransferCooldown = new HashMap<>();
    private UUID ownerUuid;
    private UUID linkedEntityUuid;
    private BlockPos targetPos;
    private String targetDimension = "";
    private int durationTicks = 400;

    public ArsenalFieldEntity(EntityType<? extends ArsenalFieldEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public void configure(UUID owner, String visualItemId, String fieldKind, float radius, int duration, int subMode) {
        this.ownerUuid = owner;
        entityData.set(VISUAL_ID, visualItemId);
        entityData.set(FIELD_KIND, fieldKind);
        entityData.set(RADIUS, radius);
        entityData.set(SUB_MODE, subMode);
        this.durationTicks = duration;
    }

    public void setLinkedEntity(UUID id) {
        this.linkedEntityUuid = id;
    }

    public void setTeleportDestination(String dim, BlockPos pos) {
        this.targetDimension = dim == null ? "" : dim;
        this.targetPos = pos;
    }

    public UUID ownerUuid() {
        return ownerUuid;
    }

    public String visualItemId() {
        String id = entityData.get(VISUAL_ID);
        return id == null || id.isEmpty() ? "plastic_chair" : id;
    }

    public String fieldKind() {
        return entityData.get(FIELD_KIND);
    }

    public float radius() {
        return entityData.get(RADIUS);
    }

    public int subMode() {
        return entityData.get(SUB_MODE);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(VISUAL_ID, "plastic_chair");
        builder.define(FIELD_KIND, "plastic_chair");
        builder.define(SUB_MODE, 0);
        builder.define(RADIUS, 1.0f);
    }

    @Override
    public boolean isPickable() {
        return "plastic_chair".equals(fieldKind()) || "anywhere_door".equals(fieldKind()) || "beat_speaker".equals(fieldKind());
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        String kind = fieldKind();
        if ("plastic_chair".equals(kind)) {
            if (player.isShiftKeyDown()) {
                if (!level().isClientSide) {
                    ejectPassengers();
                    Item chair = ArsenalRegistries.item("plastic_chair");
                    if (chair != null && !player.isCreative()) {
                        level().addFreshEntity(new ItemEntity(level(), getX(), getY() + 0.3, getZ(), new ItemStack(chair)));
                    }
                    discard();
                }
                return InteractionResult.sidedSuccess(level().isClientSide);
            }
            if (!level().isClientSide && getPassengers().isEmpty()) {
                player.startRiding(this, true);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if ("anywhere_door".equals(kind)) {
            if (!level().isClientSide && player instanceof ServerPlayer sp && targetPos != null) {
                teleportThroughAnywhereDoor(sp);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        return InteractionResult.PASS;
    }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity entity, net.minecraft.world.entity.EntityDimensions dims, float partialTick) {
        if ("plastic_chair".equals(fieldKind())) {
            // In 1.21.1 Entity.getPassengerRidingPosition subtracts Player.DEFAULT_VEHICLE_ATTACHMENT (0, 0.60, 0),
            // placing sitting thighs (playerY + 0.627) at chairY + 0.50 - 0.60 + 0.627 = chairY + 0.527 (flush on the 8.3px seat pan).
            Vec3 aft = Vec3.directionFromRotation(0.0f, getYRot()).scale(-0.05);
            return new Vec3(aft.x, 0.50, aft.z);
        }
        return new Vec3(0.0, 0.48, 0.0);
    }

    @Override
    protected void addPassenger(Entity passenger) {
        super.addPassenger(passenger);
        if ("plastic_chair".equals(fieldKind())) {
            float chairYaw = getYRot();
            passenger.setYRot(chairYaw);
            passenger.yRotO = chairYaw;
            passenger.setYBodyRot(chairYaw);
            passenger.setYHeadRot(chairYaw);
        }
    }

    @Override
    protected void positionRider(Entity passenger, Entity.MoveFunction moveFunction) {
        super.positionRider(passenger, moveFunction);
        if ("plastic_chair".equals(fieldKind())) {
            clampChairPassengerRotation(passenger);
        }
    }

    @Override
    public void onPassengerTurned(Entity passenger) {
        if ("plastic_chair".equals(fieldKind())) {
            clampChairPassengerRotation(passenger);
        } else {
            super.onPassengerTurned(passenger);
        }
    }

    private void clampChairPassengerRotation(Entity passenger) {
        float chairYaw = getYRot();
        passenger.setYBodyRot(chairYaw);
        float wrapped = net.minecraft.util.Mth.wrapDegrees(passenger.getYRot() - chairYaw);
        float clamped = net.minecraft.util.Mth.clamp(wrapped, -105.0f, 105.0f);
        passenger.yRotO += clamped - wrapped;
        passenger.setYRot(passenger.getYRot() + clamped - wrapped);
        passenger.setYHeadRot(passenger.getYRot());
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel sl)) return;
        String kind = fieldKind();
        long now = sl.getGameTime();

        if (durationTicks > 0 && tickCount > durationTicks) {
            discard();
            return;
        }

        switch (kind) {
            case "plastic_chair" -> {
                for (Entity passenger : getPassengers()) {
                    // 100% immunity to knockback, storms, and T7 WorldPresence strong-gravity pull!
                    passenger.setDeltaMovement(Vec3.ZERO);
                    passenger.hurtMarked = true;
                    passenger.fallDistance = 0.0f;
                    passenger.getPersistentData().putLong("ArsenalPlasticChairSeatedUntil", now + 5L);
                }
            }
            case "shield_pylon" -> {
                double r = Math.max(3.5, radius());
                AABB box = getBoundingBox().inflate(r, 3.5, r);
                for (Projectile p : sl.getEntitiesOfClass(Projectile.class, box, pr -> pr.isAlive() && !pr.onGround())) {
                    Entity shooter = p.getOwner();
                    boolean friendly = (ownerUuid != null && shooter != null && ownerUuid.equals(shooter.getUUID()))
                            || shooter instanceof Player;
                    if (!friendly) {
                        sl.sendParticles(ParticleTypes.CRIT, p.getX(), p.getY(), p.getZ(), 4, 0.1, 0.1, 0.1, 0.04);
                        p.discard();
                    }
                }
            }
            case "aim_jammer" -> {
                double r = Math.max(16.0, radius());
                AABB box = new AABB(position(), position()).inflate(r);
                for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) {
                    if (ownerUuid != null && ownerUuid.equals(foe.getUUID())) continue;
                    if (foe.position().distanceToSqr(position()) > r * r) continue;
                    if (tickCount % 4 == 0) {
                        BioHumArsenalBridge.tryInterruptCast(foe, 4); // Directly interrupts T0-T4 enemy windups!
                    }
                    BioHumArsenalBridge.suppressShieldRegen(foe, now);
                }
            }
            case "phase_anchor" -> {
                double r = Math.max(18.0, radius());
                BioHumArsenalBridge.neutralizeWorldPresenceInDome(sl, position(), r, 1.0);
                if (tickCount % 40 == 0) {
                    AABB box = new AABB(position(), position()).inflate(r);
                    for (Player ally : sl.getEntitiesOfClass(Player.class, box, Entity::isAlive)) {
                        if (ally.position().distanceToSqr(position()) <= r * r) {
                            var data = PlayerArsenalData.get(ally);
                            if (data.maxShield > 0) {
                                data.shield = Math.min(data.maxShield, data.shield + Math.max(40.0, data.maxShield * 0.06));
                            }
                            ally.heal(4.0f);
                        }
                    }
                }
            }
            case "cathedral_choir" -> {
                double r = Math.max(16.0, radius());
                BioHumArsenalBridge.neutralizeWorldPresenceInDome(sl, position(), r, 0.80);
                AABB box = new AABB(position(), position()).inflate(r);
                for (Player ally : sl.getEntitiesOfClass(Player.class, box, Entity::isAlive)) {
                    if (ally.position().distanceToSqr(position()) <= r * r) {
                        ally.getPersistentData().putLong("ArsenalChoirBoostUntil", now + 30L);
                        if (tickCount % 20 == 0) {
                            ally.heal(6.0f);
                            ally.removeEffect(MobEffects.WEAKNESS);
                        }
                    }
                }
            }
            case "opila_seal" -> {
                double r = Math.max(14.0, radius());
                AABB box = new AABB(position(), position()).inflate(r);
                for (Monster mob : sl.getEntitiesOfClass(Monster.class, box, Entity::isAlive)) {
                    if (BioHumArsenalBridge.getTierRank(mob) > 2) continue;
                    double d2 = mob.position().distanceToSqr(position());
                    if (d2 <= r * r) {
                        mob.setTarget(null);
                        Vec3 away = mob.position().subtract(position()).multiply(1, 0, 1);
                        Vec3 dir = away.lengthSqr() > 1e-4 ? away.normalize() : new Vec3(1, 0, 0);
                        mob.setDeltaMovement(dir.x * 0.35, mob.getDeltaMovement().y, dir.z * 0.35);
                        mob.getNavigation().moveTo(mob.getX() + dir.x * 8.0, mob.getY(), mob.getZ() + dir.z * 8.0, 1.25);
                        mob.hurtMarked = true;
                    }
                }
            }
            case "rune_stylus" -> {
                int mode = subMode();
                AABB box = getBoundingBox().inflate(2.2, 1.2, 2.2);
                if (mode == 0 && tickCount % 15 == 0) {
                    sl.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 0.4, getZ(), 3, 0.8, 0.2, 0.8, 0.01);
                } else if (mode == 1) {
                    for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) {
                        if (e.getDeltaMovement().y <= 0.1) {
                            e.setDeltaMovement(e.getDeltaMovement().x, 1.15, e.getDeltaMovement().z);
                            e.hurtMarked = true;
                            e.fallDistance = 0.0f;
                            e.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 60, 0));
                        }
                    }
                } else if (mode == 2) {
                    for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, box, e -> e.isAlive() && !(e instanceof Player))) {
                        foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 2));
                    }
                }
            }
            case "beat_speaker" -> {
                double r = 12.0;
                AABB box = new AABB(position(), position()).inflate(r);
                if (tickCount % 20 == 0) {
                    for (Player ally : sl.getEntitiesOfClass(Player.class, box, Entity::isAlive)) {
                        ally.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, 1, true, false));
                        ally.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 60, 1, true, false));
                    }
                    for (Animal animal : sl.getEntitiesOfClass(Animal.class, box, a -> a.isAlive() && a.onGround())) {
                        animal.setDeltaMovement(animal.getDeltaMovement().x, 0.34, animal.getDeltaMovement().z);
                        animal.hurtMarked = true;
                    }
                    sl.sendParticles(ParticleTypes.NOTE, getX(), getY() + 1.1, getZ(), 3, 0.8, 0.4, 0.8, 0.2);
                }
            }
            case "portal_blue", "portal_orange" -> tickPortalTransfer(sl, now);
            case "anywhere_door" -> {
                if (targetPos != null && tickCount > 15) {
                    for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class, getBoundingBox().inflate(0.55, 0.9, 0.55), Entity::isAlive)) {
                        if (portalTransferCooldown.getOrDefault(sp.getUUID(), 0L) <= now) {
                            portalTransferCooldown.put(sp.getUUID(), now + 40L);
                            teleportThroughAnywhereDoor(sp);
                        }
                    }
                }
            }
            case "hiraishin_kunai" -> {
                if (linkedEntityUuid != null) {
                    Entity host = sl.getEntity(linkedEntityUuid);
                    if (host != null && host.isAlive()) {
                        setPos(host.getX(), host.getY() + host.getBbHeight() * 0.5, host.getZ());
                    } else {
                        linkedEntityUuid = null;
                    }
                }
            }
            case "cube999_bubble" -> {
                double r = Math.max(6.0, radius());
                AABB box = new AABB(position(), position()).inflate(r);
                for (Projectile p : sl.getEntitiesOfClass(Projectile.class, box, pr -> pr.isAlive() && !pr.onGround())) {
                    if (!(p.getOwner() instanceof Player)) {
                        p.discard();
                    }
                }
                for (Player ally : sl.getEntitiesOfClass(Player.class, box, Entity::isAlive)) {
                    ally.getPersistentData().putLong("Arsenal999BubbleProtectedUntil", now + 10L);
                }
            }
            case "enkidu_chains" -> {
                if (linkedEntityUuid == null) {
                    discard();
                    return;
                }
                Entity rawTarget = sl.getEntity(linkedEntityUuid);
                if (!(rawTarget instanceof LivingEntity target) || !target.isAlive()) {
                    discard();
                    return;
                }
                setPos(target.getX(), target.getY() + target.getBbHeight() * 0.4, target.getZ());
                int rank = BioHumArsenalBridge.getTierRank(target);
                if (rank <= 5) {
                    target.setDeltaMovement(0.0, Math.max(0.0, 0.04 * (target.getY() < getY() + 0.4 ? 1 : -1)), 0.0);
                    target.hurtMarked = true;
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 8));
                } else {
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                            ArsenalBalanceCap.clampControlTicksAgainstTarget(target, 20), 2));
                    if (tickCount % 4 == 0) BioHumArsenalBridge.tryInterruptCast(target, 6);
                }
                if (tickCount % 6 == 0) {
                    sl.sendParticles(ParticleTypes.END_ROD, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                            4, 0.4, 0.4, 0.4, 0.02);
                }
            }
            case "babylon_defense" -> {
                Player owner = ownerUuid == null ? null : sl.getPlayerByUUID(ownerUuid);
                if (owner == null || !owner.isAlive()) {
                    discard();
                    return;
                }
                setPos(owner.getX(), owner.getY() + 1.2, owner.getZ());
                // Intercept hostile incoming projectiles automatically with golden intercept beams!
                for (Projectile pr : sl.getEntitiesOfClass(Projectile.class, new AABB(position(), position()).inflate(5.4),
                        p -> p.isAlive() && !p.onGround() && !(p.getOwner() instanceof Player))) {
                    ArsenalPayloads.broadcastVfx(sl, "LASER_BEAM", position().add(0, 0.6, 0), pr.position(), 0.6f, 8, 0xFFE656, 0xFFFFFF);
                    sl.sendParticles(ParticleTypes.CRIT, pr.getX(), pr.getY(), pr.getZ(), 6, 0.1, 0.1, 0.1, 0.06);
                    pr.discard();
                }
                // Counter-stab close threats every 14 ticks
                if (tickCount % 14 == 0) {
                    LivingEntity foe = sl.getEntitiesOfClass(LivingEntity.class, new AABB(position(), position()).inflate(5.5),
                                    e -> e != owner && e.isAlive() && !e.isAlliedTo(owner))
                            .stream().findFirst().orElse(null);
                    if (foe != null) {
                        var sp = cn.academy.port.arsenal.ArsenalCatalog.get("gate_of_babylon");
                        float dmg = sp != null ? ArsenalBalanceCap.clampDamage(sp.tier(), sp.baseDamage() * 0.18, owner, foe) : 120.0f;
                        foe.invulnerableTime = 0;
                        foe.hurt(sl.damageSources().playerAttack(owner), dmg);
                        ArsenalPayloads.broadcastVfx(sl, "LASER_BEAM", position().add(0, 0.8, 0), foe.getBoundingBox().getCenter(), 0.7f, 10, 0xFFE856, 0xFFAC28);
                    }
                }
            }
            case "elder_lumos" -> {
                Player owner = ownerUuid == null ? null : sl.getPlayerByUUID(ownerUuid);
                if (owner == null || !owner.isAlive()) {
                    discard();
                    return;
                }
                Vec3 orb = owner.getEyePosition().add(-owner.getLookAngle().z * 0.55, 0.45, owner.getLookAngle().x * 0.55);
                setPos(orb.x, orb.y, orb.z);
                if (tickCount % 5 == 0) {
                    sl.sendParticles(ParticleTypes.END_ROD, orb.x, orb.y, orb.z, 2, 0.08, 0.08, 0.08, 0.01);
                }
                if (tickCount % 20 == 0) {
                    owner.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 260, 0, true, false));
                }
            }
            default -> {}
        }
    }

    private void tickPortalTransfer(ServerLevel sl, long now) {
        if (linkedEntityUuid == null) return;
        Entity rawExit = sl.getEntity(linkedEntityUuid);
        if (!(rawExit instanceof ArsenalFieldEntity exitPortal) || !exitPortal.isAlive()) return;

        portalTransferCooldown.values().removeIf(until -> until <= now);
        boolean exitHorizontal = exitPortal.subMode() >= 2;
        AABB aperture = subMode() >= 2
                ? getBoundingBox().inflate(0.85, 0.45, 0.85)
                : getBoundingBox().inflate(0.60, 0.95, 0.60);
        Vec3 exitDir = Vec3.directionFromRotation(0.0f, exitPortal.getYRot());
        if (exitDir.lengthSqr() < 1e-4) exitDir = new Vec3(0, 0, 1);

        for (Entity traveler : sl.getEntities(this, aperture,
                e -> e.isAlive() && !(e instanceof ArsenalFieldEntity) && !e.isSpectator())) {
            if (portalTransferCooldown.getOrDefault(traveler.getUUID(), 0L) > now) continue;
            if (exitPortal.portalTransferCooldown.getOrDefault(traveler.getUUID(), 0L) > now) continue;

            Vec3 inVel = traveler.getDeltaMovement();
            double speed = Math.min(3.4, Math.max(0.45, inVel.length() * 1.12));
            Vec3 outVel;
            Vec3 dest;
            if (exitHorizontal) {
                // Classic Portal vertical fling out of floor portal!
                outVel = new Vec3(inVel.x * 0.45, Math.max(0.85, speed), inVel.z * 0.45);
                dest = exitPortal.position().add(0.0, 0.65, 0.0);
            } else {
                // Wall portal momentum conservation along exit normal (fall fast -> shoot far!)
                double liftY = Math.max(0.18, Math.min(0.85, Math.abs(inVel.y) * 0.35));
                outVel = new Vec3(exitDir.x * speed, liftY, exitDir.z * speed);
                dest = exitPortal.position().add(exitDir.scale(1.35)).add(0, 0.15, 0);
            }

            portalTransferCooldown.put(traveler.getUUID(), now + 14L);
            exitPortal.portalTransferCooldown.put(traveler.getUUID(), now + 14L);

            if (traveler instanceof ServerPlayer sp) {
                sp.teleportTo(sl, dest.x, dest.y, dest.z, exitPortal.getYRot(), sp.getXRot());
            } else {
                traveler.moveTo(dest.x, dest.y, dest.z, exitPortal.getYRot(), traveler.getXRot());
            }
            traveler.setDeltaMovement(outVel);
            traveler.hasImpulse = true;
            traveler.hurtMarked = true;
            traveler.fallDistance = 0.0f;
            sl.sendParticles(ParticleTypes.PORTAL, dest.x, dest.y + 0.8, dest.z, 18, 0.35, 0.55, 0.35, 0.14);
            sl.playSound(null, BlockPos.containing(dest), net.minecraft.sounds.SoundEvents.CHORUS_FRUIT_TELEPORT,
                    net.minecraft.sounds.SoundSource.PLAYERS, 0.75f, exitPortal.fieldKind().equals("portal_orange") ? 1.15f : 1.45f);
        }
    }

    private void teleportThroughAnywhereDoor(ServerPlayer sp) {
        if (targetPos == null) return;
        ServerLevel destLevel = sp.serverLevel();
        if (!targetDimension.isEmpty() && sp.getServer() != null) {
            for (ServerLevel cand : sp.getServer().getAllLevels()) {
                if (cand.dimension().location().toString().equals(targetDimension)) {
                    destLevel = cand;
                    break;
                }
            }
        }
        sp.teleportTo(destLevel, targetPos.getX() + 0.5, targetPos.getY() + 0.1, targetPos.getZ() + 0.5, sp.getYRot(), sp.getXRot());
        sp.fallDistance = 0.0f;
        destLevel.sendParticles(ParticleTypes.END_ROD, targetPos.getX() + 0.5, targetPos.getY() + 1.0, targetPos.getZ() + 0.5, 18, 0.4, 0.6, 0.4, 0.05);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(VISUAL_ID, tag.getString("VisualId"));
        entityData.set(FIELD_KIND, tag.getString("FieldKind"));
        entityData.set(SUB_MODE, tag.getInt("SubMode"));
        entityData.set(RADIUS, tag.getFloat("Radius"));
        durationTicks = tag.getInt("Duration");
        if (tag.hasUUID("Owner")) ownerUuid = tag.getUUID("Owner");
        if (tag.hasUUID("Linked")) linkedEntityUuid = tag.getUUID("Linked");
        if (tag.contains("TargetPos")) targetPos = BlockPos.of(tag.getLong("TargetPos"));
        targetDimension = tag.getString("TargetDim");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putString("VisualId", visualItemId());
        tag.putString("FieldKind", fieldKind());
        tag.putInt("SubMode", subMode());
        tag.putFloat("Radius", radius());
        tag.putInt("Duration", durationTicks);
        if (ownerUuid != null) tag.putUUID("Owner", ownerUuid);
        if (linkedEntityUuid != null) tag.putUUID("Linked", linkedEntityUuid);
        if (targetPos != null) tag.putLong("TargetPos", targetPos.asLong());
        if (!targetDimension.isEmpty()) tag.putString("TargetDim", targetDimension);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "field_idle", 0,
                state -> state.setAndContinue(RawAnimation.begin().thenLoop("idle"))));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }
}
