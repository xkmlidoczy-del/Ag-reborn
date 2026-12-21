package cn.aca.ultraman.entity.kaiju;

import cn.aca.ultraman.academy.UltraAcademyBridge;

import cn.aca.ultraman.entity.UltraBeamEntity;
import cn.aca.ultraman.registry.ModEntities;
import cn.aca.ultraman.registry.ModItems;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import cn.aca.ultraman.registry.ModSounds;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 15 只怪兽通用基类（V6.0 圆谷特摄定格火花大爆炸升级）：
 * - 当被必杀光线击败时，彻底摒弃原版僵尸式 90° 侧躺白烟死亡，进入 44 ticks 圆谷特摄三幕死亡演出：
 *   1. 第 1~18 tick：受击硬直仰头定格 + 体内透出对应必杀光线颜色裂隙 + 皮套表面连续炸开火花炸点（Squib Sparks）；
 *   2. 第 19~34 tick：怪兽剪影在白热闪光中解体，腾起多球簇翻滚汽油火球与黑灰浓烟 + 96 道重力抛物线金色火药火花雨 + 贴地激波环；
 *   3. 第 35~44 tick：浓烟升腾消散收尾（全程仅在怪兽世界坐标演出，100% 零玩家视角/镜头干扰！）。
 */
public class KaijuEntity extends Monster {
    public static final int TOKUSATSU_FREEZE_TICKS = 18;
    public static final int TOKUSATSU_TOTAL_DEATH_TICKS = 44;

    private static final EntityDataAccessor<Integer> DATA_TOKUSATSU_DEATH_TICKS =
            SynchedEntityData.defineId(KaijuEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_DEATH_BEAM_COLOR =
            SynchedEntityData.defineId(KaijuEntity.class, EntityDataSerializers.INT);

    private final String modelId;
    private final float renderScale;
    private final int beamColor;
    private final boolean hasRangedBeam;
    private int skillCooldown = 60;
    private boolean phaseTwo = false;

    private int lastBeamHitTick = -100;
    private int lastBeamColor = 0xFF5CE1FF;
    private float clientSmoothDeathTicks = 0.0f;

    public KaijuEntity(EntityType<? extends Monster> type, Level level,
                       String modelId, float renderScale, int beamColor, boolean hasRangedBeam) {
        super(type, level);
        this.modelId = modelId;
        this.renderScale = renderScale;
        this.beamColor = beamColor;
        this.hasRangedBeam = hasRangedBeam;
        this.xpReward = 45;
        // ACA 特色属性：把怪兽基础攻击力写入 academy:ability_power（无 academy 时无操作）。
        var attackAttr = this.getAttribute(Attributes.ATTACK_DAMAGE);
        if (attackAttr != null) UltraAcademyBridge.installSkillPower(this, attackAttr.getBaseValue());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_TOKUSATSU_DEATH_TICKS, 0);
        builder.define(DATA_DEATH_BEAM_COLOR, 0xFF5CE1FF);
    }

    public String modelId() { return modelId; }
    public float renderScale() { return renderScale; }
    public int beamColor() { return beamColor; }
    public boolean isPhaseTwo() { return phaseTwo; }

    public int tokusatsuDeathTicks() {
        return entityData.get(DATA_TOKUSATSU_DEATH_TICKS);
    }

    public boolean isInTokusatsuDeath() {
        return tokusatsuDeathTicks() > 0;
    }

    public int deathBeamColor() {
        return entityData.get(DATA_DEATH_BEAM_COLOR);
    }

    public float smoothTokusatsuDeathAge(float partialTick) {
        int synced = tokusatsuDeathTicks();
        if (synced <= 0) return 0.0f;
        float base = clientSmoothDeathTicks > 0.0f ? clientSmoothDeathTicks : (float) synced;
        return Math.min((float) TOKUSATSU_TOTAL_DEATH_TICKS, base + partialTick);
    }

    public void markBeamHit(int beamOuterColor) {
        this.lastBeamHitTick = this.tickCount;
        this.lastBeamColor = beamOuterColor;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        AABB base = super.getBoundingBoxForCulling();
        return isInTokusatsuDeath() ? base.inflate(14.0) : base.inflate(2.5);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.15, true));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.85));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 24.0f));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));

        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    public static AttributeSupplier.Builder createKaijuAttributes(double hp, double atk, double armor, double speed) {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, hp)
                .add(Attributes.ATTACK_DAMAGE, atk)
                .add(Attributes.ARMOR, armor)
                .add(Attributes.MOVEMENT_SPEED, speed)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.7)
                .add(Attributes.FOLLOW_RANGE, 48.0);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            int synced = tokusatsuDeathTicks();
            if (synced > 0) {
                if (clientSmoothDeathTicks <= 0.0f) {
                    clientSmoothDeathTicks = (float) synced;
                } else {
                    clientSmoothDeathTicks += 1.0f;
                    if (Math.abs(clientSmoothDeathTicks - synced) > 3.5f) {
                        clientSmoothDeathTicks = (float) synced;
                    }
                }
            }
            return;
        }

        if (isInTokusatsuDeath() || isDeadOrDying()) return;

        if (!phaseTwo && getHealth() <= getMaxHealth() * 0.45f) {
            phaseTwo = true;
            onEnterPhaseTwo();
        }

        if (skillCooldown > 0) skillCooldown--;
        LivingEntity target = getTarget();
        if (target != null && target.isAlive() && skillCooldown <= 0) {
            double dist = distanceTo(target);
            if (hasRangedBeam && dist >= 7.0 && dist <= 38.0 && hasLineOfSight(target)) {
                fireKaijuBeam(target);
                skillCooldown = phaseTwo ? 75 : 110;
            } else {
                performSpecialSkill(target);
                skillCooldown = phaseTwo ? 70 : 100;
            }
        }
    }

    @Override
    public void die(DamageSource source) {
        if (!level().isClientSide && tokusatsuDeathTicks() == 0) {
            boolean beamKill = (source.getDirectEntity() instanceof UltraBeamEntity)
                    || (lastBeamHitTick >= 0 && (this.tickCount - lastBeamHitTick) <= 30);
            if (beamKill) {
                if (source.getDirectEntity() instanceof UltraBeamEntity ub) {
                    lastBeamColor = ub.outerColor();
                }
                entityData.set(DATA_DEATH_BEAM_COLOR, lastBeamColor);
                entityData.set(DATA_TOKUSATSU_DEATH_TICKS, 1);
                setDeltaMovement(Vec3.ZERO);
                setNoGravity(true);
                level().playSound(null, blockPosition(), ModSounds.KAIJU_DEATH_SPARK.get(), SoundSource.HOSTILE, 1.4f, 1.0f);
            }
        }
        super.die(source);
    }

    @Override
    protected void tickDeath() {
        int dt = tokusatsuDeathTicks();
        if (dt <= 0) {
            super.tickDeath();
            return;
        }

        // 锁定原版 deathTime=1，阻止原版 90° 侧倒翻转与 20 tick 白烟提前消失
        this.deathTime = 1;
        this.hurtTime = 0;
        setDeltaMovement(Vec3.ZERO);

        if (!level().isClientSide) {
            if (dt == 3 || dt == 7 || dt == 11 || dt == 15) {
                // 第一幕：皮套表面连续微型火药炸点声
                float pitch = 1.25f + (dt * 0.025f);
                level().playSound(null, blockPosition(), ModSounds.KAIJU_DEATH_SPARK.get(), SoundSource.HOSTILE, 1.35f, 0.92f + (dt * 0.015f));
            } else if (dt == TOKUSATSU_FREEZE_TICKS + 1) {
                // 第二幕：圆谷微缩摄影棚复合重型汽油火球大爆炸轰鸣
                level().playSound(null, blockPosition(), ModSounds.KAIJU_DEATH_BOOM.get(), SoundSource.HOSTILE, 2.2f, 1.0f);
            }

            if (dt >= TOKUSATSU_TOTAL_DEATH_TICKS) {
                remove(RemovalReason.KILLED);
            } else {
                entityData.set(DATA_TOKUSATSU_DEATH_TICKS, dt + 1);
            }
        }
    }

    protected void onEnterPhaseTwo() {
        if (level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.ANGRY_VILLAGER, getX(), getY() + 2.0, getZ(), 12, 1.0, 1.0, 1.0, 0.1);
        }
        level().playSound(null, blockPosition(), ModSounds.roarFor(this.modelId), SoundSource.HOSTILE, 1.35f, 1.0f);
    }

    protected void performSpecialSkill(LivingEntity target) {
        if (distanceTo(target) < 8.0 && onGround()) {
            UltraAcademyBridge.hurt(target, damageSources().mobAttack(this), 10.0f);
            target.push(0, 0.55, 0);
            if (level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.EXPLOSION, getX(), getY() + 0.5, getZ(), 4, 1.8, 0.3, 1.8, 0.1);
            }
        }
    }

    protected void fireKaijuBeam(LivingEntity target) {
        UltraBeamEntity beam = new UltraBeamEntity(ModEntities.ULTRA_BEAM.get(), level());
        Vec3 start = getEyePosition();
        Vec3 dir = target.getEyePosition().subtract(start).normalize();
        beam.configure(this, false, 0xFFFFE6C2, beamColor, phaseTwo ? 8.5f : 6.0f, 0.58f, 36.0f, 24, 0, UltraBeamEntity.STYLE_SPACIUM_L);
        beam.setPos(start.add(dir.scale(1.2)));
        beam.setDirection(dir);
        level().addFreshEntity(beam);
        level().playSound(null, blockPosition(), ModSounds.KAIJU_BEAM_FIRE.get(), SoundSource.HOSTILE, 1.3f, 1.0f);
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        spawnAtLocation(new ItemStack(ModItems.LIGHT_CRYSTAL.get(), 1 + random.nextInt(2)));
        if (source.getEntity() instanceof net.minecraft.server.level.ServerPlayer sp) {
            cn.aca.ultraman.core.UltraTransformManager.onKaijuKilledByPlayer(sp, modelId);
        }
    }
}
