package cn.aca.ultraman.entity;

import cn.aca.ultraman.academy.UltraAcademyBridge;

import cn.aca.ultraman.core.UltraHeroSpec;
import cn.aca.ultraman.entity.kaiju.KaijuEntity;
import cn.aca.ultraman.entity.kaiju.ZettonEntity;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import cn.aca.ultraman.registry.ModSounds;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

/**
 * V6.0 五大必杀等离子流体光线实体：
 * - 同步光线视觉流派 styleId (0=斯派修姆锯齿雷弧, 1=马赫钻石双螺旋, 2=斯特利姆七彩虹霓, 3=艾梅利姆高频脉冲环, 4=光子熔融洪流)；
 * - 命中怪兽时标记光线能量属性，以便击杀瞬间无缝触发圆谷特摄“硬直定格 → 炸点火花 → 微缩火球大爆炸”演出（零玩家视角锁定）。
 */
public class UltraBeamEntity extends Entity {
    public static final int STYLE_SPACIUM_L = 0;
    public static final int STYLE_MACH_CROSS = 1;
    public static final int STYLE_STORIUM_PRISM = 2;
    public static final int STYLE_EMERIUM_PULSE = 3;
    public static final int STYLE_PHOTON_TORRENT = 4;

    private static final EntityDataAccessor<Integer> DATA_CORE_COLOR = SynchedEntityData.defineId(UltraBeamEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_OUTER_COLOR = SynchedEntityData.defineId(UltraBeamEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_RADIUS = SynchedEntityData.defineId(UltraBeamEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_LENGTH = SynchedEntityData.defineId(UltraBeamEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_DIR_X = SynchedEntityData.defineId(UltraBeamEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_DIR_Y = SynchedEntityData.defineId(UltraBeamEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_DIR_Z = SynchedEntityData.defineId(UltraBeamEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> DATA_CLASHING = SynchedEntityData.defineId(UltraBeamEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_BEAM_STYLE = SynchedEntityData.defineId(UltraBeamEntity.class, EntityDataSerializers.INT);

    private UUID ownerUuid;
    private boolean heroTeam = true;
    private float damagePerTick = 8f;
    private float maxRange = 48f;
    private int maxLife = 32;

    public UltraBeamEntity(EntityType<? extends UltraBeamEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public static int styleFromPose(UltraHeroSpec.BeamPose pose) {
        if (pose == null) return STYLE_SPACIUM_L;
        return switch (pose) {
            case CROSS_L -> STYLE_SPACIUM_L;
            case CROSS_PLUS -> STYLE_MACH_CROSS;
            case BEAM_T -> STYLE_STORIUM_PRISM;
            case FOREHEAD -> STYLE_EMERIUM_PULSE;
            case DUAL_HAND -> STYLE_PHOTON_TORRENT;
        };
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_CORE_COLOR, 0xFFFFFFFF);
        builder.define(DATA_OUTER_COLOR, 0xFF5CE1FF);
        builder.define(DATA_RADIUS, 0.55f);
        builder.define(DATA_LENGTH, 16f);
        builder.define(DATA_DIR_X, 0f);
        builder.define(DATA_DIR_Y, 0f);
        builder.define(DATA_DIR_Z, 1f);
        builder.define(DATA_CLASHING, false);
        builder.define(DATA_BEAM_STYLE, STYLE_SPACIUM_L);
    }

    public void configure(LivingEntity owner, boolean heroTeam, int coreColor, int outerColor,
                          float damagePerTick, float radius, float maxRange, int maxLife, int cost) {
        configure(owner, heroTeam, coreColor, outerColor, damagePerTick, radius, maxRange, maxLife, cost, STYLE_SPACIUM_L);
    }

    public void configure(LivingEntity owner, boolean heroTeam, int coreColor, int outerColor,
                          float damagePerTick, float radius, float maxRange, int maxLife, int cost, int beamStyle) {
        this.ownerUuid = owner != null ? owner.getUUID() : null;
        this.heroTeam = heroTeam;
        this.damagePerTick = damagePerTick;
        this.maxRange = maxRange;
        this.maxLife = maxLife;
        entityData.set(DATA_CORE_COLOR, coreColor);
        entityData.set(DATA_OUTER_COLOR, outerColor);
        entityData.set(DATA_RADIUS, radius);
        entityData.set(DATA_LENGTH, maxRange);
        entityData.set(DATA_BEAM_STYLE, beamStyle);
    }

    public void setDirection(Vec3 dir) {
        Vec3 n = dir.normalize();
        entityData.set(DATA_DIR_X, (float) n.x);
        entityData.set(DATA_DIR_Y, (float) n.y);
        entityData.set(DATA_DIR_Z, (float) n.z);
    }

    public void setBeamStyle(int style) {
        entityData.set(DATA_BEAM_STYLE, style);
    }

    public Vec3 direction() {
        return new Vec3(entityData.get(DATA_DIR_X), entityData.get(DATA_DIR_Y), entityData.get(DATA_DIR_Z)).normalize();
    }

    public int coreColor() { return entityData.get(DATA_CORE_COLOR); }
    public int outerColor() { return entityData.get(DATA_OUTER_COLOR); }
    public float beamRadius() { return entityData.get(DATA_RADIUS); }
    public float beamLength() { return entityData.get(DATA_LENGTH); }
    public boolean isClashing() { return entityData.get(DATA_CLASHING); }
    public int beamStyle() { return entityData.get(DATA_BEAM_STYLE); }
    public boolean isHeroTeam() { return heroTeam; }
    public float powerScore() { return damagePerTick * beamRadius(); }

    @Override
    public AABB getBoundingBoxForCulling() {
        Vec3 start = position();
        Vec3 end = start.add(direction().scale(Math.max(2.0f, beamLength())));
        double pad = Math.max(3.0, beamRadius() * 4.5);
        return new AABB(start, end).inflate(pad);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 16384.0;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
        if (tickCount >= maxLife) {
            discard();
            return;
        }

        LivingEntity owner = findOwner();
        if (owner != null && owner.isAlive()) {
            Vec3 eye = owner.getEyePosition();
            Vec3 look = owner.getLookAngle().normalize();
            double sc = owner.getScale();
            if (beamStyle() == STYLE_EMERIUM_PULSE && heroTeam) {
                // 额头光束灯发射起点
                setPos(eye.add(look.scale(0.68 * sc)).add(0, 0.14 * sc, 0));
            } else {
                // 胸前十字手刀发射起点（微向右前偏移防止第三人称背部遮挡）
                Vec3 right = look.cross(new Vec3(0, 1, 0));
                if (right.lengthSqr() > 1e-4) right = right.normalize();
                setPos(eye.add(look.scale(0.88 * sc)).add(right.scale(0.22 * sc)).subtract(0, 0.24 * sc, 0));
            }
            setDirection(look);
        }

        Vec3 start = position();
        Vec3 dir = direction();
        Vec3 end = start.add(dir.scale(maxRange));

        // 1. 方块射线截断
        HitResult blockHit = level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        float actualLen = maxRange;
        if (blockHit.getType() != HitResult.Type.MISS) {
            actualLen = (float) start.distanceTo(blockHit.getLocation());
            end = blockHit.getLocation();
        }

        // 2. 对波检测（Beam Clash）
        boolean clashing = false;
        List<UltraBeamEntity> otherBeams = level().getEntitiesOfClass(UltraBeamEntity.class,
                new AABB(start, end).inflate(2.5),
                b -> b != this && b.isAlive() && b.heroTeam != this.heroTeam);
        for (UltraBeamEntity rival : otherBeams) {
            Vec3 clashPt = closestApproach(start, dir, actualLen, rival.position(), rival.direction(), rival.maxRange);
            if (clashPt != null) {
                clashing = true;
                double distToClash = start.distanceTo(clashPt);
                float ratio = this.powerScore() / Math.max(0.1f, this.powerScore() + rival.powerScore());
                actualLen = (float) Math.max(2.0, distToClash * (0.7 + ratio * 0.6));
                end = start.add(dir.scale(actualLen));

                if (level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.FLASH, end.x, end.y, end.z, 1, 0, 0, 0, 0);
                    sl.sendParticles(ParticleTypes.END_ROD, end.x, end.y, end.z, 10, 0.7, 0.7, 0.7, 0.15);
                }
                if (tickCount % 6 == 0) {
                    level().playSound(null, end.x, end.y, end.z, ModSounds.BEAM_IMPACT.get(), SoundSource.HOSTILE, 0.85f, 1.0f);
                }
                if (this.powerScore() > rival.powerScore() * 1.35f && tickCount > 10) {
                    rival.discard();
                }
                break;
            }
        }
        entityData.set(DATA_CLASHING, clashing);
        entityData.set(DATA_LENGTH, actualLen);

        // 3. 伤害结算（每 2 tick 重置 invulnerableTime 防止吞伤，并在击杀怪兽时标记特摄定格大爆炸）
        if (!clashing && tickCount % 2 == 0) {
            double r = beamRadius() + 0.65;
            AABB sweepBox = new AABB(start, end).inflate(r);
            List<LivingEntity> targets = level().getEntitiesOfClass(LivingEntity.class, sweepBox,
                    e -> e.isAlive() && (owner == null || e != owner)
                            && (!(owner instanceof net.minecraft.server.level.ServerPlayer osp) || UltraAcademyBridge.canHarm(osp, e)));
            for (LivingEntity target : targets) {
                if (distanceToSegment(target.getBoundingBox().getCenter(), start, end) <= r + target.getBbWidth() * 0.5) {
                    if (target instanceof ZettonEntity zetton && zetton.tryAbsorbAndReflect(this, owner)) {
                        discard();
                        return;
                    }
                    if (target instanceof KaijuEntity kaiju) {
                        kaiju.markBeamHit(outerColor());
                    }
                    target.invulnerableTime = 0;
                    UltraAcademyBridge.hurtSkill(target, owner != null ? damageSources().indirectMagic(this, owner) : damageSources().magic(), damagePerTick);
                    if (target.isAlive()) {
                        target.push(dir.x * 0.22, 0.06, dir.z * 0.22);
                    }
                }
            }
        }

        if (level() instanceof ServerLevel sl && tickCount % 3 == 0) {
            sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, end.x, end.y, end.z, 4, 0.25, 0.25, 0.25, 0.08);
        }
    }

    private LivingEntity findOwner() {
        if (ownerUuid == null || !(level() instanceof ServerLevel sl)) return null;
        Entity e = sl.getEntity(ownerUuid);
        return e instanceof LivingEntity le ? le : null;
    }

    private static double distanceToSegment(Vec3 p, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a);
        double len2 = ab.lengthSqr();
        if (len2 < 1e-6) return p.distanceTo(a);
        double t = Math.max(0.0, Math.min(1.0, p.subtract(a).dot(ab) / len2));
        return p.distanceTo(a.add(ab.scale(t)));
    }

    private static Vec3 closestApproach(Vec3 p1, Vec3 d1, float l1, Vec3 p2, Vec3 d2, float l2) {
        for (int i = 1; i <= 16; i++) {
            Vec3 q1 = p1.add(d1.scale(l1 * (i / 16.0)));
            for (int j = 1; j <= 16; j++) {
                Vec3 q2 = p2.add(d2.scale(l2 * (j / 16.0)));
                if (q1.distanceToSqr(q2) <= 6.25) {
                    return q1.add(q2).scale(0.5);
                }
            }
        }
        return null;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
