package cn.academy.port.arsenal.entity;

import cn.academy.port.arsenal.ArsenalBalanceCap;
import cn.academy.port.arsenal.ArsenalPayloads;
import cn.academy.port.arsenal.ArsenalRegistries;
import cn.academy.port.arsenal.ArsenalTier;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

public class ArsenalProjectileEntity extends Projectile implements GeoEntity {
    private static final EntityDataAccessor<String> VISUAL_ID =
            SynchedEntityData.defineId(ArsenalProjectileEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> BEHAVIOR =
            SynchedEntityData.defineId(ArsenalProjectileEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> LAUNCH_DELAY =
            SynchedEntityData.defineId(ArsenalProjectileEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> STUCK_TICKS =
            SynchedEntityData.defineId(ArsenalProjectileEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ELEMENT_TAG =
            SynchedEntityData.defineId(ArsenalProjectileEntity.class, EntityDataSerializers.INT);

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private final Set<UUID> hitTargets = new HashSet<>();
    private ArsenalTier tier = ArsenalTier.MK_0;
    private float baseDamage = 30.0f;
    private int maxAge = 100;
    private int bouncesLeft = 0;
    private boolean returning = false;
    private int hoverTicks = 0;
    private Vec3 storedLaunchVel = Vec3.ZERO;
    private CompoundTag capturedEntityData;

    public ArsenalProjectileEntity(EntityType<? extends ArsenalProjectileEntity> type, Level level) {
        super(type, level);
        this.noPhysics = false;
    }

    public void configure(LivingEntity owner, String visualItemId, String behavior, ArsenalTier tier,
                          float damage, int maxAgeTicks, int bounces) {
        setOwner(owner);
        entityData.set(VISUAL_ID, visualItemId);
        entityData.set(BEHAVIOR, behavior);
        this.tier = tier;
        this.baseDamage = damage;
        this.maxAge = maxAgeTicks;
        this.bouncesLeft = bounces;
    }

    public void setCapturedPayload(CompoundTag entityTag) {
        this.capturedEntityData = entityTag == null ? null : entityTag.copy();
    }

    public void configureBabylonBlade(int delayTicks, int elementTag, Vec3 launchVel) {
        entityData.set(LAUNCH_DELAY, Math.max(0, delayTicks));
        entityData.set(STUCK_TICKS, 0);
        entityData.set(ELEMENT_TAG, elementTag);
        this.storedLaunchVel = launchVel == null ? Vec3.ZERO : launchVel;
        if (delayTicks > 0) {
            this.noPhysics = true;
            setDeltaMovement(Vec3.ZERO);
        }
    }

    public int launchDelay() { return entityData.get(LAUNCH_DELAY); }
    public int stuckTicks() { return entityData.get(STUCK_TICKS); }
    public int elementTag() { return entityData.get(ELEMENT_TAG); }

    public void detonateStuckBabylonBlade(ServerLevel sl, LivingEntity owner) {
        Vec3 at = position();
        for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(4.5),
                e -> e != owner && e.isAlive() && (owner == null || !e.isAlliedTo(owner)))) {
            float dmg = ArsenalBalanceCap.clampDamage(tier, baseDamage * 1.45, owner, foe);
            foe.invulnerableTime = 0;
            hurtTarget(owner, foe, dmg);
        }
        ArsenalPayloads.broadcastVfx(sl, "BABYLON_PILLAR_BURST", at, at.add(0, 7.5, 0), 3.6f, 24, 0xFFE866, 0xFFAC28);
        cn.academy.port.arsenal.ArsenalSounds.playAt(sl, at, cn.academy.port.arsenal.ArsenalSounds.EXCALIBUR_TORRENT, 0.78f, 1.32f);
        cn.academy.port.arsenal.ArsenalSounds.playAt(sl, at, cn.academy.port.arsenal.ArsenalSounds.BABYLON_GATE_CHIME, 0.65f, 1.18f);
        discard();
    }

    public String visualItemId() {
        String id = entityData.get(VISUAL_ID);
        return id == null || id.isEmpty() ? "coil_pistol" : id;
    }

    public String behavior() {
        return entityData.get(BEHAVIOR);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(VISUAL_ID, "coil_pistol");
        builder.define(BEHAVIOR, "coil_bolt");
        builder.define(LAUNCH_DELAY, 0);
        builder.define(STUCK_TICKS, 0);
        builder.define(ELEMENT_TAG, 0);
    }

    @Override
    public void tick() {
        super.tick();
        String beh = behavior();
        Entity owner = getOwner();

        int delay = launchDelay();
        if (delay > 0) {
            if (!level().isClientSide) {
                if (delay == 1 && level() instanceof ServerLevel sl) {
                    entityData.set(LAUNCH_DELAY, 0);
                    this.noPhysics = false;
                    setDeltaMovement(storedLaunchVel);
                    hasImpulse = true;
                    tickCount = 0;
                    float elemPitch = 1.04f + (elementTag() * 0.08f) + (sl.random.nextFloat() * 0.06f);
                    cn.academy.port.arsenal.ArsenalSounds.playAt(sl, position(), cn.academy.port.arsenal.ArsenalSounds.HOLY_BLADE_SLASH, 0.56f, elemPitch);
                    if ((getId() & 1) == 0) {
                        cn.academy.port.arsenal.ArsenalSounds.playAt(sl, position(), cn.academy.port.arsenal.ArsenalSounds.BABYLON_GATE_CHIME, 0.38f, 1.24f + (elementTag() * 0.07f));
                    }
                } else {
                    entityData.set(LAUNCH_DELAY, delay - 1);
                    Vec3 slide = storedLaunchVel.lengthSqr() > 1e-5 ? storedLaunchVel.normalize().scale(0.045) : Vec3.ZERO;
                    setPos(getX() + slide.x, getY() + slide.y, getZ() + slide.z);
                }
            }
            return;
        }

        int stuck = stuckTicks();
        if (stuck > 0) {
            if (!level().isClientSide) {
                if (stuck <= 1) {
                    discard();
                } else {
                    entityData.set(STUCK_TICKS, stuck - 1);
                }
            }
            return;
        }

        if (!level().isClientSide && level() instanceof ServerLevel sl) {
            if (tickCount > maxAge) {
                finishReturnOrDiscard(sl);
                return;
            }

            if ("rebellion_spin".equals(beh) && hoverTicks > 0) {
                hoverTicks--;
                setDeltaMovement(Vec3.ZERO);
                if (hoverTicks % 5 == 0 && owner instanceof LivingEntity livingOwner) {
                    for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(2.6),
                            e -> e != owner && e.isAlive() && !e.isAlliedTo(owner))) {
                        float dmg = ArsenalBalanceCap.clampDamage(tier, baseDamage * 0.45, livingOwner, foe);
                        foe.invulnerableTime = 0;
                        hurtTarget(livingOwner, foe, dmg);
                    }
                    cn.academy.port.arsenal.ArsenalSounds.playAt(sl, position(), cn.academy.port.arsenal.ArsenalSounds.CYBER_KATANA_SLASH, 0.46f, 1.34f);
                }
                if (hoverTicks == 0) returning = true;
                return;
            }

            if ("singularity_orb".equals(beh) && tickCount % 2 == 0) {
                for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(6.0),
                        e -> e != owner && e.isAlive() && (e instanceof Enemy || !e.isAlliedTo(owner)))) {
                    Vec3 pull = position().subtract(foe.position());
                    if (pull.lengthSqr() > 0.25) {
                        Vec3 dir = pull.normalize().scale(0.28);
                        foe.push(dir.x, dir.y * 0.5, dir.z);
                        foe.hurtMarked = true;
                    }
                }
                for (Projectile ep : sl.getEntitiesOfClass(Projectile.class, getBoundingBox().inflate(6.0),
                        p -> p != this && p.getOwner() != owner)) {
                    ep.discard();
                }
            }

            if (!returning && ("flame_rune".equals(beh) || "slippers".equals(beh) || "dm_feather".equals(beh) || "pulse_missile".equals(beh))) {
                LivingEntity nearest = findNearestHostile(sl, position(), 14.0, owner);
                if (nearest != null) {
                    Vec3 desired = nearest.getBoundingBox().getCenter().subtract(position()).normalize();
                    double spd = Math.max(0.85, getDeltaMovement().length());
                    setDeltaMovement(getDeltaMovement().normalize().scale(0.68).add(desired.scale(0.32)).normalize().scale(spd));
                    hasImpulse = true;
                }
            }

            if (returning) {
                if (!(owner instanceof LivingEntity liveOwner) || !liveOwner.isAlive()) {
                    finishReturnOrDiscard(sl);
                    return;
                }
                Vec3 toOwner = liveOwner.getBoundingBox().getCenter().subtract(position());
                if (toOwner.lengthSqr() < 2.25) {
                    finishReturnOrDiscard(sl);
                    return;
                }
                setDeltaMovement(toOwner.normalize().scale(1.55));
                hasImpulse = true;
            }
        }

        HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
        if (hit.getType() != HitResult.Type.MISS && !returning) {
            onHit(hit);
        }

        Vec3 v = getDeltaMovement();
        if ("nitrogen_bomb".equals(beh) || "holy_chalice".equals(beh) || "red_brick".equals(beh)
                || "glow_basketball".equals(beh) || "capture_ball".equals(beh)) {
            v = v.add(0.0, -0.04, 0.0);
            setDeltaMovement(v);
        }
        setPos(getX() + v.x, getY() + v.y, getZ() + v.z);
        ProjectileUtil.rotateTowardsMovement(this, 0.35f);
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        if (!super.canHitEntity(target)) return false;
        Entity owner = getOwner();
        if (target == owner || (owner != null && target.isAlliedTo(owner) && !"holy_chalice".equals(behavior()))) return false;
        return !hitTargets.contains(target.getUUID()) || "rebellion_spin".equals(behavior());
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        if (!(level() instanceof ServerLevel sl)) return;
        Entity raw = result.getEntity();
        LivingEntity owner = getOwner() instanceof LivingEntity l ? l : null;
        String beh = behavior();

        if ("holy_chalice".equals(beh) || "nitrogen_bomb".equals(beh) || "singularity_orb".equals(beh)) {
            detonateAreaEffect(sl, result.getLocation(), owner, beh);
            discard();
            return;
        }

        if ("capture_ball".equals(beh)) {
            handleCaptureBallHit(sl, raw, result.getLocation(), owner);
            discard();
            return;
        }

        if (raw instanceof LivingEntity target) {
            hitTargets.add(target.getUUID());
            float dmg = ArsenalBalanceCap.clampDamage(tier, baseDamage, owner, target);

            switch (beh) {
                case "wire_net" -> {
                    hurtTarget(owner, target, dmg);
                    int dur = ArsenalBalanceCap.clampControlTicksAgainstTarget(target, 80);
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, dur, 5));
                    if (owner != null) {
                        Vec3 pull = owner.position().subtract(target.position()).normalize().scale(0.55);
                        target.push(pull.x, 0.15, pull.z);
                        target.hurtMarked = true;
                    }
                    ArsenalPayloads.broadcastVfx(sl, "WIRE_NET", target.position(), target.position().add(0, 1.2, 0),
                            1.8f, 36, 0x3AD8FF, 0xFFE256);
                    discard();
                }
                case "coil_stun" -> {
                    hurtTarget(owner, target, dmg);
                    int dur = ArsenalBalanceCap.clampControlTicksAgainstTarget(target, 30);
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, dur, 6));
                    target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, dur, 1));
                    Vec3 c = target.getBoundingBox().getCenter();
                    ArsenalPayloads.broadcastVfx(sl, "ELECTRIC_SPARK_BURST", c, c.add(0, 0.5, 0), 1.45f, 10, 0xBA5CFF, 0x7AD8F0);
                    discard();
                }
                case "flame_rune" -> {
                    hurtTarget(owner, target, dmg);
                    target.igniteForSeconds(4);
                    int stacks = target.getPersistentData().getInt("ArsenalFlameRuneStacks") + 1;
                    if (stacks >= 3) {
                        target.getPersistentData().putInt("ArsenalFlameRuneStacks", 0);
                        float burst = ArsenalBalanceCap.clampDamage(tier, baseDamage * 1.45, owner, target);
                        target.invulnerableTime = 0;
                        hurtTarget(owner, target, burst);
                        ArsenalPayloads.broadcastVfx(sl, "RUNE_BURST", target.getBoundingBox().getCenter(),
                                target.getBoundingBox().getCenter().add(0, 1.2, 0), 2.4f, 18, 0xFF5A36, 0xFFD25A);
                    } else {
                        target.getPersistentData().putInt("ArsenalFlameRuneStacks", stacks);
                    }
                    discard();
                }
                case "red_brick" -> {
                    hurtTarget(owner, target, dmg);
                    int dur = ArsenalBalanceCap.clampControlTicksAgainstTarget(target, 40);
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, dur, 4));
                    target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, dur, 0));
                    sl.playSound(null, blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.55f, 1.45f);
                    returning = true;
                }
                case "glow_basketball" -> {
                    hurtTarget(owner, target, dmg);
                    Vec3 kb = getDeltaMovement().multiply(1, 0, 1).normalize().scale(0.95);
                    target.push(kb.x, 0.45, kb.z);
                    target.hurtMarked = true;
                    ArsenalPayloads.broadcastVfx(sl, "BBALL_SLAM", target.position(), target.position().add(0, 2.5, 0),
                            2.4f, 18, 0xFF9E32, 0x58E4FF);
                    returning = true;
                }
                case "ident_disc", "vibranium_shield", "slippers" -> {
                    hurtTarget(owner, target, dmg);
                    int col = "ident_disc".equals(beh) ? 0x3CE8FF : ("vibranium_shield".equals(beh) ? 0x9E6BFF : 0xFFD448);
                    Vec3 c = target.getBoundingBox().getCenter();
                    ArsenalPayloads.broadcastVfx(sl, "PRISM_REFLECT_FLASH", c, c.add(getDeltaMovement().normalize()), 1.05f, 7, col, 0xFFFFFF);
                    sl.playSound(null, blockPosition(), SoundEvents.TRIDENT_HIT, SoundSource.PLAYERS, 0.8f, 1.35f);
                    if (bouncesLeft > 0) {
                        bouncesLeft--;
                        LivingEntity next = findNextBounceTarget(sl, position(), 10.0, owner);
                        if (next != null) {
                            Vec3 dir = next.getBoundingBox().getCenter().subtract(position()).normalize();
                            setDeltaMovement(dir.scale(1.45));
                            hasImpulse = true;
                            return;
                        }
                    }
                    returning = true;
                }
                case "rebellion_spin" -> {
                    hurtTarget(owner, target, dmg);
                    hoverTicks = 45;
                    setDeltaMovement(Vec3.ZERO);
                }
                case "mjolnir_throw" -> {
                    hurtTarget(owner, target, dmg);
                    ArsenalPayloads.broadcastVfx(sl, "LIGHTNING_ARC", target.position().add(0, 8, 0), target.position(),
                            2.5f, 14, 0x70E0FF, 0xFFFFFF);
                    cn.academy.port.arsenal.ArsenalSounds.playAt(sl, target.position(), cn.academy.port.arsenal.ArsenalSounds.RAILGUN_LORENTZ_FIRE, 0.85f, 1.12f);
                    if (bouncesLeft > 0) {
                        bouncesLeft--;
                    } else {
                        returning = true;
                    }
                }
                case "lotus_bolt", "moon_wave", "zanpakuto_wave", "master_beam", "ascalon_wave" -> {
                    if ("master_beam".equals(beh) && target.getType().is(net.minecraft.tags.EntityTypeTags.UNDEAD)) {
                        dmg = ArsenalBalanceCap.clampDamage(tier, baseDamage * 1.35, owner, target);
                    }
                    if ("moon_wave".equals(beh)) {
                        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                                ArsenalBalanceCap.clampControlTicksAgainstTarget(target, 60), 2));
                    }
                    hurtTarget(owner, target, dmg);
                    if (bouncesLeft > 0) {
                        bouncesLeft--;
                    } else {
                        discard();
                    }
                }
                case "babylon_blade" -> {
                    int elem = elementTag();
                    float mult = elem == 0 ? 1.15f : 1.0f;
                    float bdmg = ArsenalBalanceCap.clampDamage(tier, baseDamage * mult, owner, target);
                    hurtTarget(owner, target, bdmg);
                    cn.academy.port.arsenal.ArsenalSounds.playAt(sl, target.position().add(0, 0.7, 0),
                            cn.academy.port.arsenal.ArsenalSounds.CYBER_KATANA_SLASH, 0.58f, 1.12f + elem * 0.08f);
                    Vec3 hitCenter = target.getBoundingBox().getCenter();
                    if (elem == 0) {
                        float sh = cn.academy.port.arsenal.compat.BioHumArsenalBridge.getHumShield(target);
                        if (sh > 0) cn.academy.port.arsenal.compat.BioHumArsenalBridge.setHumShield(target, Math.max(0f, sh - bdmg * 0.55f));
                        ArsenalPayloads.broadcastVfx(sl, "PRISM_REFLECT_FLASH", hitCenter, hitCenter.add(getDeltaMovement().normalize()), 1.4f, 10, 0xFFE856, 0xFFFFFF);
                    } else if (elem == 1) {
                        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                                ArsenalBalanceCap.clampControlTicksAgainstTarget(target, 70), 3));
                        target.setTicksFrozen(Math.max(target.getTicksFrozen(), 140));
                        ArsenalPayloads.broadcastVfx(sl, "CRYO_DOME", target.position(), target.position().add(0, 1.5, 0), 1.8f, 16, 0x62E8FF, 0xFFFFFF);
                    } else if (elem == 2) {
                        ArsenalPayloads.broadcastVfx(sl, "LIGHTNING_ARC", target.position().add(0, 7, 0), target.position(), 1.8f, 12, 0x70E0FF, 0xFFE866);
                    } else {
                        target.igniteForSeconds(5);
                        ArsenalPayloads.broadcastVfx(sl, "RUNE_BURST", hitCenter, hitCenter.add(0, 0.8, 0), 1.8f, 12, 0xFF6A28, 0xFFD858);
                    }
                    discard();
                }
                default -> {
                    hurtTarget(owner, target, dmg);
                    discard();
                }
            }
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        if (!(level() instanceof ServerLevel sl)) return;
        LivingEntity owner = getOwner() instanceof LivingEntity l ? l : null;
        String beh = behavior();

        if ("holy_chalice".equals(beh) || "nitrogen_bomb".equals(beh) || "singularity_orb".equals(beh)) {
            detonateAreaEffect(sl, result.getLocation(), owner, beh);
            discard();
        } else if ("capture_ball".equals(beh)) {
            handleCaptureBallHit(sl, null, result.getLocation(), owner);
            discard();
        } else if ("ident_disc".equals(beh) || "vibranium_shield".equals(beh) || "slippers".equals(beh)
                || "mjolnir_throw".equals(beh) || "red_brick".equals(beh) || "glow_basketball".equals(beh)) {
            returning = true;
        } else if ("rebellion_spin".equals(beh)) {
            hoverTicks = 35;
            setDeltaMovement(Vec3.ZERO);
        } else if ("babylon_blade".equals(beh)) {
            entityData.set(STUCK_TICKS, 90);
            Vec3 hitAt = result.getLocation();
            setPos(hitAt.x, hitAt.y + 0.12, hitAt.z);
            setDeltaMovement(Vec3.ZERO);
            cn.academy.port.arsenal.ArsenalSounds.playAt(sl, hitAt, cn.academy.port.arsenal.ArsenalSounds.ZEROONE_ARMOR_SNAP, 0.48f, 1.38f);
            sl.sendParticles(ParticleTypes.CRIT, hitAt.x, hitAt.y + 0.25, hitAt.z, 8, 0.2, 0.2, 0.2, 0.08);
        } else {
            discard();
        }
    }

    private void detonateAreaEffect(ServerLevel sl, Vec3 at, LivingEntity owner, String beh) {
        if ("nitrogen_bomb".equals(beh)) {
            AABB area = new AABB(at, at).inflate(4.2);
            for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, area, l -> l != owner && l.isAlive())) {
                e.clearFire();
                float dmg = ArsenalBalanceCap.clampDamage(tier, baseDamage, owner, e);
                hurtTarget(owner, e, dmg);
                int dur = ArsenalBalanceCap.clampControlTicksAgainstTarget(e, 100);
                e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, dur, 5));
                e.setTicksFrozen(Math.max(e.getTicksFrozen(), 180));
            }
            BlockPos center = BlockPos.containing(at);
            for (BlockPos bp : BlockPos.betweenClosed(center.offset(-4, -2, -4), center.offset(4, 2, 4))) {
                if (sl.getBlockState(bp).getBlock() instanceof BaseFireBlock) {
                    sl.removeBlock(bp, false);
                }
            }
            ArsenalPayloads.broadcastVfx(sl, "CRYO_DOME", at, at.add(0, 2, 0), 3.6f, 40, 0x6CECFF, 0xDCFCFF);
        } else if ("holy_chalice".equals(beh)) {
            AABB area = new AABB(at, at).inflate(5.0);
            for (LivingEntity ally : sl.getEntitiesOfClass(LivingEntity.class, area, LivingEntity::isAlive)) {
                if (owner != null && (ally == owner || ally.isAlliedTo(owner) || ally instanceof Player)) {
                    ally.heal(14.0f);
                    ally.clearFire();
                    ally.removeEffect(MobEffects.POISON);
                    ally.removeEffect(MobEffects.WITHER);
                    ally.removeEffect(MobEffects.WEAKNESS);
                    ally.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 120, 1));
                }
            }
            ArsenalPayloads.broadcastVfx(sl, "HOLY_CROSS", at, at.add(0, 1.5, 0), 4.2f, 32, 0xFFF6C4, 0x8AE0FF);
        } else if ("singularity_orb".equals(beh)) {
            AABB area = new AABB(at, at).inflate(6.5);
            for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, area, l -> l != owner && l.isAlive() && (owner == null || !l.isAlliedTo(owner)))) {
                float dmg = ArsenalBalanceCap.clampDamage(ArsenalTier.MK_IV, baseDamage, owner, foe);
                foe.invulnerableTime = 0;
                float sh = cn.academy.port.arsenal.compat.BioHumArsenalBridge.getHumShield(foe);
                if (sh > 0) {
                    float crush = Math.min(sh, dmg * 1.25f);
                    cn.academy.port.arsenal.compat.BioHumArsenalBridge.setHumShield(foe, sh - crush);
                }
                hurtTarget(owner, foe, dmg);
            }
            ArsenalPayloads.broadcastVfx(sl, "SINGULARITY_COLLAPSE", at, at.add(0, 1.5, 0), 6.5f, 42, 0x5AE0FF, 0x9C66FF);
            cn.academy.port.arsenal.ArsenalSounds.playAt(sl, at, cn.academy.port.arsenal.ArsenalSounds.SPATIAL_CHRONOS_PULSE, 1.15f, 0.65f);
            cn.academy.port.arsenal.ArsenalSounds.playAt(sl, at, cn.academy.port.arsenal.ArsenalSounds.ZEROONE_RISING_IMPACT, 0.85f, 0.72f);
        }
    }

    private void handleCaptureBallHit(ServerLevel sl, Entity hit, Vec3 at, LivingEntity owner) {
        Item ballItem = ArsenalRegistries.item("capture_ball");
        ItemStack outBall = new ItemStack(ballItem);
        if (capturedEntityData != null && !capturedEntityData.isEmpty()) {
            String typeId = capturedEntityData.getString("CapturedType");
            EntityType<?> et = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(typeId));
            Entity created = et.create(sl);
            if (created != null) {
                CompoundTag data = capturedEntityData.getCompound("EntityData").copy();
                data.remove("UUID");
                created.load(data);
                created.moveTo(at.x, at.y + 0.25, at.z, getYRot(), 0.0f);
                sl.addFreshEntity(created);
                Vec3 center = created.getBoundingBox().getCenter();
                ArsenalPayloads.broadcastVfx(sl, "BIO_CAPTURE_MATRIX", at.add(0, 0.2, 0), center,
                        1.65f, 14, 0xFF4848, 0xFFFFFF);
                cn.academy.port.arsenal.ArsenalSounds.playAt(sl, center, cn.academy.port.arsenal.ArsenalSounds.ZEROONE_ZEA_MATRIX, 0.75f, 1.28f);
            }
            giveOrDrop(sl, owner, outBall, at);
            return;
        }

        if (hit instanceof Mob mob && mob.isAlive()
                && cn.academy.port.arsenal.compat.BioHumArsenalBridge.getTierRank(mob) <= 2
                && mob.getMaxHealth() <= 300.0f
                && !cn.academy.port.arsenal.compat.BioHumArsenalBridge.isHumNpc(mob)) {
            Vec3 mobCenter = mob.getBoundingBox().getCenter();
            CompoundTag wrapper = new CompoundTag();
            wrapper.putString("CapturedType", BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString());
            wrapper.putString("CapturedName", mob.getName().getString());
            CompoundTag saved = new CompoundTag();
            mob.saveWithoutId(saved);
            wrapper.put("EntityData", saved);
            outBall.set(DataComponents.CUSTOM_DATA, CustomData.of(wrapper));
            outBall.set(DataComponents.CUSTOM_NAME, Component.literal("收服球 [" + mob.getName().getString() + "]"));
            mob.discard();
            ArsenalPayloads.broadcastVfx(sl, "BIO_CAPTURE_MATRIX", at, mobCenter,
                    1.65f, 15, 0xFF4848, 0x7AD8F0);
            cn.academy.port.arsenal.ArsenalSounds.playAt(sl, mobCenter, cn.academy.port.arsenal.ArsenalSounds.ZEROONE_ZEA_MATRIX, 0.78f, 1.46f);
        }
        giveOrDrop(sl, owner, outBall, at);
    }

    private void finishReturnOrDiscard(ServerLevel sl) {
        String beh = behavior();
        if ("red_brick".equals(beh)) {
            Item brick = ArsenalRegistries.item("red_brick");
            if (brick != null) {
                giveOrDrop(sl, getOwner() instanceof LivingEntity l ? l : null, new ItemStack(brick), position());
            }
        }
        discard();
    }

    private static void giveOrDrop(ServerLevel sl, LivingEntity owner, ItemStack stack, Vec3 at) {
        if (owner instanceof Player player) {
            if (!player.isCreative() && !player.getInventory().add(stack)) {
                sl.addFreshEntity(new ItemEntity(sl, player.getX(), player.getY() + 0.5, player.getZ(), stack));
            } else if (player.isCreative() && stack.has(DataComponents.CUSTOM_DATA)) {
                player.getInventory().add(stack);
            }
        } else {
            sl.addFreshEntity(new ItemEntity(sl, at.x, at.y + 0.3, at.z, stack));
        }
    }

    private void hurtTarget(LivingEntity owner, LivingEntity target, float dmg) {
        if (owner instanceof Player p) {
            target.hurt(damageSources().playerAttack(p), dmg);
        } else if (owner != null) {
            target.hurt(damageSources().mobProjectile(this, owner), dmg);
        } else {
            target.hurt(damageSources().magic(), dmg);
        }
    }

    private LivingEntity findNearestHostile(ServerLevel sl, Vec3 pos, double radius, Entity owner) {
        List<LivingEntity> list = sl.getEntitiesOfClass(LivingEntity.class, new AABB(pos, pos).inflate(radius),
                e -> e != owner && e.isAlive() && (e instanceof Enemy || (owner != null && e instanceof Mob m && m.getTarget() == owner)));
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity e : list) {
            double d = e.position().distanceToSqr(pos);
            if (d < bestDist) {
                bestDist = d;
                best = e;
            }
        }
        return best;
    }

    private LivingEntity findNextBounceTarget(ServerLevel sl, Vec3 pos, double radius, Entity owner) {
        List<LivingEntity> list = sl.getEntitiesOfClass(LivingEntity.class, new AABB(pos, pos).inflate(radius),
                e -> e != owner && e.isAlive() && !hitTargets.contains(e.getUUID())
                        && (e instanceof Enemy || (owner != null && !e.isAlliedTo(owner) && !(e instanceof Player))));
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity e : list) {
            double d = e.position().distanceToSqr(pos);
            if (d < bestDist) {
                bestDist = d;
                best = e;
            }
        }
        return best;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(VISUAL_ID, tag.getString("VisualId"));
        entityData.set(BEHAVIOR, tag.getString("Behavior"));
        tier = ArsenalTier.of(tag.getInt("Tier"));
        baseDamage = tag.getFloat("BaseDmg");
        maxAge = tag.getInt("MaxAge");
        bouncesLeft = tag.getInt("Bounces");
        returning = tag.getBoolean("Returning");
        if (tag.contains("Captured", 10)) capturedEntityData = tag.getCompound("Captured");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("VisualId", visualItemId());
        tag.putString("Behavior", behavior());
        tag.putInt("Tier", tier.level);
        tag.putFloat("BaseDmg", baseDamage);
        tag.putInt("MaxAge", maxAge);
        tag.putInt("Bounces", bouncesLeft);
        tag.putBoolean("Returning", returning);
        if (capturedEntityData != null) tag.put("Captured", capturedEntityData);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "idle_ctrl", 0,
                state -> state.setAndContinue(RawAnimation.begin().thenLoop("idle"))));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }
}
