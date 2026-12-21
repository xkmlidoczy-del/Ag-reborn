package cn.aca.ultraman.entity;

import cn.aca.ultraman.academy.UltraAcademyBridge;

import cn.aca.ultraman.core.UltraHeroSpec.SpecialArchetype;
import cn.aca.ultraman.entity.kaiju.KaijuEntity;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import cn.aca.ultraman.registry.ModSounds;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 全奥特曼专属切割技 / 远程特技 3D 投射物实体（V17.0）：
 * - 同步施法者客户端实体 ID（DATA_OWNER_ID），使赛文投出意念冰斧头镖、赛罗/泽塔投出双头镖飞行期间，
 *   头顶对应的 head_crest 头镖组件真实取下隐藏，飞回接住瞬间无缝归位！
 */
public class UltraProjectileEntity extends Entity {
    private static final EntityDataAccessor<Integer> DATA_ARCHETYPE =
            SynchedEntityData.defineId(UltraProjectileEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_CORE_COLOR =
            SynchedEntityData.defineId(UltraProjectileEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_OUTER_COLOR =
            SynchedEntityData.defineId(UltraProjectileEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_RADIUS =
            SynchedEntityData.defineId(UltraProjectileEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_BANK_DEG =
            SynchedEntityData.defineId(UltraProjectileEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_OWNER_ID =
            SynchedEntityData.defineId(UltraProjectileEntity.class, EntityDataSerializers.INT);

    private UUID ownerUuid;
    private float damage = 24.0f;
    private int maxLifeTicks = 44;
    private boolean returning = false;
    private final Set<Integer> hitCooldownIds = new HashSet<>();

    public UltraProjectileEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_ARCHETYPE, 0);
        builder.define(DATA_CORE_COLOR, 0xFFFFFFFF);
        builder.define(DATA_OUTER_COLOR, 0xFF5CE1FF);
        builder.define(DATA_RADIUS, 1.0f);
        builder.define(DATA_BANK_DEG, 0.0f);
        builder.define(DATA_OWNER_ID, -1);
    }

    public void configure(
            LivingEntity owner,
            SpecialArchetype archetype,
            int coreColor,
            int outerColor,
            float damage,
            float radius,
            Vec3 velocity,
            float bankDeg,
            int maxLifeTicks
    ) {
        this.ownerUuid = owner != null ? owner.getUUID() : null;
        this.entityData.set(DATA_OWNER_ID, owner != null ? owner.getId() : -1);
        this.entityData.set(DATA_ARCHETYPE, archetype.ordinal());
        this.entityData.set(DATA_CORE_COLOR, coreColor);
        this.entityData.set(DATA_OUTER_COLOR, outerColor);
        this.entityData.set(DATA_RADIUS, radius);
        this.entityData.set(DATA_BANK_DEG, bankDeg);
        this.damage = damage;
        this.maxLifeTicks = maxLifeTicks;
        this.setDeltaMovement(velocity);
        updateRotationFromVelocity(velocity);
    }

    public SpecialArchetype archetype() {
        int idx = this.entityData.get(DATA_ARCHETYPE);
        SpecialArchetype[] vals = SpecialArchetype.values();
        return vals[Math.max(0, Math.min(vals.length - 1, idx))];
    }

    public int ownerEntityId() { return this.entityData.get(DATA_OWNER_ID); }
    public int coreColor() { return this.entityData.get(DATA_CORE_COLOR); }
    public int outerColor() { return this.entityData.get(DATA_OUTER_COLOR); }
    public float radius() { return this.entityData.get(DATA_RADIUS); }
    public float bankDeg() { return this.entityData.get(DATA_BANK_DEG); }

    private void updateRotationFromVelocity(Vec3 v) {
        if (v.lengthSqr() < 1e-5) return;
        double horiz = Math.sqrt(v.x * v.x + v.z * v.z);
        this.setYRot((float) Math.toDegrees(Math.atan2(-v.x, v.z)));
        this.setXRot((float) Math.toDegrees(Math.atan2(-v.y, horiz)));
    }

    @Override
    public void tick() {
        super.tick();
        Vec3 pos = this.position();
        Vec3 vel = this.getDeltaMovement();
        SpecialArchetype arch = archetype();

        if (!this.level().isClientSide && this.level() instanceof ServerLevel sl) {
            if (this.tickCount > this.maxLifeTicks) {
                this.discard();
                return;
            }
            if (this.tickCount % 8 == 0) {
                hitCooldownIds.clear();
            }

            Entity owner = this.ownerUuid != null ? sl.getEntity(this.ownerUuid) : null;
            boolean isBoomerang = (arch == SpecialArchetype.RAZOR_BOOMERANG
                    || arch == SpecialArchetype.SLUGGER_CRESCENT
                    || arch == SpecialArchetype.TWIN_SLUGGERS);

            if (isBoomerang) {
                if (this.tickCount >= 16) {
                    returning = true;
                }
                if (returning && owner != null && owner.isAlive()) {
                    Vec3 toOwner = owner.getEyePosition().subtract(0, 0.15, 0).subtract(pos);
                    if (toOwner.length() < 1.75) {
                        sl.playSound(null, owner.blockPosition(), ModSounds.SLUGGER_CATCH.get(), SoundSource.PLAYERS, 1.0f, 1.0f);
                        this.discard();
                        return;
                    }
                    double spd = Math.max(1.55, vel.length());
                    vel = vel.lerp(toOwner.normalize().scale(spd), 0.36);
                    this.setDeltaMovement(vel);
                } else {
                    LivingEntity tgt = findNearestTarget(sl, owner, pos, 20.0);
                    if (tgt != null) {
                        Vec3 toTgt = tgt.getBoundingBox().getCenter().subtract(pos).normalize().scale(vel.length());
                        vel = vel.lerp(toTgt, 0.16);
                        this.setDeltaMovement(vel);
                    }
                }
            }

            if (arch == SpecialArchetype.HOMING_STAR_VOLLEY
                    || arch == SpecialArchetype.DARK_SOUL_VOLLEY
                    || arch == SpecialArchetype.LIGHT_WING_FIELD) {
                LivingEntity tgt = findNearestTarget(sl, owner, pos, 28.0);
                if (tgt != null) {
                    double spd = Math.max(1.35, vel.length());
                    Vec3 toTgt = tgt.getBoundingBox().getCenter().subtract(pos).normalize().scale(spd);
                    vel = vel.lerp(toTgt, arch == SpecialArchetype.LIGHT_WING_FIELD ? 0.20 : 0.26);
                    this.setDeltaMovement(vel);
                }
            }

            Vec3 nextPos = pos.add(vel);
            float hitR = Math.max(0.65f, radius());
            double widen = switch (arch) {
                case CRESCENT_WAVE_SLASH, KNIGHT_SWORD_STORM -> hitR * 1.65;
                case LIGHT_WING_FIELD -> hitR * 1.48;
                case GALAXY_SHIELD_LANCE -> hitR * 1.36;
                default -> hitR;
            };
            AABB sweepBox = new AABB(pos, nextPos).inflate(widen, hitR * 0.95, widen);

            List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, sweepBox,
                    e -> e.isAlive() && e != owner && !hitCooldownIds.contains(e.getId()));

            if (!victims.isEmpty()) {
                if (arch == SpecialArchetype.HEAVY_FIREBALL) {
                    detonatePlasmaSphere(sl, owner, victims.get(0).getBoundingBox().getCenter());
                    this.discard();
                    return;
                }
                for (LivingEntity victim : victims) {
                    hitCooldownIds.add(victim.getId());
                    applyUltraSkillDamage(sl, owner, victim, this.damage);
                    if (arch == SpecialArchetype.FREEZE_BOLT_VOLLEY) {
                        victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 90, 3));
                        sl.sendParticles(ParticleTypes.SNOWFLAKE, victim.getX(), victim.getY() + victim.getBbHeight() * 0.5, victim.getZ(),
                                14, 0.4, 0.5, 0.4, 0.06);
                    } else if (arch == SpecialArchetype.DARK_SOUL_VOLLEY) {
                        victim.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 1));
                        sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, victim.getX(), victim.getY() + victim.getBbHeight() * 0.5, victim.getZ(),
                                12, 0.4, 0.5, 0.4, 0.06);
                    } else if (arch == SpecialArchetype.LIGHT_WING_FIELD) {
                        victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 90, 2));
                        victim.addEffect(new MobEffectInstance(MobEffects.GLOWING, 110, 0));
                        sl.sendParticles(ParticleTypes.END_ROD, victim.getX(), victim.getY() + victim.getBbHeight() * 0.5, victim.getZ(),
                                16, 0.42, 0.50, 0.42, 0.10);
                        sl.sendParticles(ParticleTypes.ENCHANT, victim.getX(), victim.getY() + victim.getBbHeight() * 0.5, victim.getZ(),
                                10, 0.38, 0.44, 0.38, 0.06);
                    } else if (arch == SpecialArchetype.GALAXY_SHIELD_LANCE) {
                        victim.addEffect(new MobEffectInstance(MobEffects.GLOWING, 85, 0));
                        sl.sendParticles(ParticleTypes.END_ROD, victim.getX(), victim.getY() + victim.getBbHeight() * 0.5, victim.getZ(),
                                14, 0.38, 0.45, 0.38, 0.12);
                        sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, victim.getX(), victim.getY() + victim.getBbHeight() * 0.5, victim.getZ(),
                                10, 0.34, 0.42, 0.34, 0.08);
                    } else if (arch == SpecialArchetype.KNIGHT_SWORD_STORM) {
                        victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 75, 1));
                        sl.sendParticles(ParticleTypes.SWEEP_ATTACK, victim.getX(), victim.getY() + victim.getBbHeight() * 0.5, victim.getZ(),
                                3, 0.42, 0.30, 0.42, 0.0);
                        sl.sendParticles(ParticleTypes.END_ROD, victim.getX(), victim.getY() + victim.getBbHeight() * 0.5, victim.getZ(),
                                12, 0.36, 0.42, 0.36, 0.12);
                    } else {
                        sl.sendParticles(ParticleTypes.END_ROD, victim.getX(), victim.getY() + victim.getBbHeight() * 0.5, victim.getZ(),
                                10, 0.35, 0.35, 0.35, 0.12);
                    }
                }
                if (arch == SpecialArchetype.HOMING_STAR_VOLLEY
                        || arch == SpecialArchetype.FREEZE_BOLT_VOLLEY
                        || arch == SpecialArchetype.DARK_SOUL_VOLLEY) {
                    this.discard();
                    return;
                }
            }

            BlockHitResult bhr = sl.clip(new ClipContext(pos, nextPos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            if (bhr.getType() == HitResult.Type.BLOCK) {
                if (arch == SpecialArchetype.HEAVY_FIREBALL) {
                    detonatePlasmaSphere(sl, owner, bhr.getLocation());
                    this.discard();
                    return;
                } else if (isBoomerang) {
                    returning = true;
                } else if (arch != SpecialArchetype.CRESCENT_WAVE_SLASH) {
                    this.discard();
                    return;
                }
            }
        }

        Vec3 next = pos.add(this.getDeltaMovement());
        this.setPos(next);
        updateRotationFromVelocity(this.getDeltaMovement());
    }

    private void detonatePlasmaSphere(ServerLevel sl, Entity owner, Vec3 center) {
        float blastR = Math.max(3.6f, radius() * 3.1f);
        sl.playSound(null, center.x, center.y, center.z, ModSounds.BEAM_IMPACT.get(), SoundSource.PLAYERS, 1.3f, 1.0f);
        sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, center.x, center.y, center.z, 2, 0.3, 0.3, 0.3, 0.02);
        sl.sendParticles(ParticleTypes.FLAME, center.x, center.y, center.z, 36, blastR * 0.35, blastR * 0.35, blastR * 0.35, 0.16);

        AABB blastBox = new AABB(center, center).inflate(blastR);
        List<LivingEntity> areaTargets = sl.getEntitiesOfClass(LivingEntity.class, blastBox, e -> e.isAlive() && e != owner);
        for (LivingEntity target : areaTargets) {
            double dist = Math.max(0.5, target.position().distanceTo(center));
            float falloff = (float) Math.max(0.45, 1.0 - (dist / (blastR + 1.5)) * 0.55);
            applyUltraSkillDamage(sl, owner, target, this.damage * falloff);
            Vec3 away = target.position().subtract(center).normalize();
            target.push(away.x * 1.15, 0.48, away.z * 1.15);
        }
    }

    public static void applyUltraSkillDamage(ServerLevel sl, Entity owner, LivingEntity victim, float dmg) {
        if (owner instanceof ServerPlayer sp && !UltraAcademyBridge.canHarm(sp, victim)) return;
        victim.invulnerableTime = 0;
        if (victim instanceof KaijuEntity kaiju && owner instanceof ServerPlayer sp) {
            var state = sp.getData(cn.aca.ultraman.attachment.UltraAttachments.PLAYER_STATE);
            int col = state.activeForm() != null ? state.activeForm().special().outerColor() : 0xFFFF8838;
            kaiju.markBeamHit(col);
        }
        var src = (owner instanceof ServerPlayer sp)
                ? sp.damageSources().playerAttack(sp)
                : sl.damageSources().magic();
        UltraAcademyBridge.hurtSkill(victim, src, dmg);
    }

    private static LivingEntity findNearestTarget(ServerLevel sl, Entity owner, Vec3 pos, double range) {
        AABB search = new AABB(pos, pos).inflate(range);
        return sl.getEntitiesOfClass(LivingEntity.class, search,
                        e -> e.isAlive() && e != owner && (e instanceof KaijuEntity || e instanceof net.minecraft.world.entity.monster.Enemy))
                .stream()
                .min(Comparator.comparingDouble(e -> e.distanceToSqr(pos)))
                .orElse(null);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.damage = tag.getFloat("Damage");
        this.maxLifeTicks = tag.getInt("MaxLife");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putString("V", "17.0");
        tag.putFloat("Damage", this.damage);
        tag.putInt("MaxLife", this.maxLifeTicks);
    }
}
