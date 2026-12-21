package cn.aca.ultraman.entity.kaiju;

import cn.aca.ultraman.entity.UltraBeamEntity;
import cn.aca.ultraman.registry.ModEntities;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import cn.aca.ultraman.registry.ModSounds;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 宇宙恐龙杰顿：瞬移闪避 + 一兆度火球 + 光波吸收护盾（直接反弹玩家奥特曼光线）。
 */
public class ZettonEntity extends KaijuEntity {
    private int shieldCooldown = 0;

    public ZettonEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level, "zetton", 2.2f, 0xFFFFD93B, true);
    }

    @Override
    public void tick() {
        super.tick();
        if (shieldCooldown > 0) shieldCooldown--;
    }

    public boolean tryAbsorbAndReflect(UltraBeamEntity incoming, LivingEntity attacker) {
        if (shieldCooldown > 0 || !incoming.isHeroTeam()) return false;
        shieldCooldown = 55;

        if (level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 2.0, getZ(), 24, 1.2, 1.4, 1.2, 0.12);
        }
        level().playSound(null, blockPosition(), ModSounds.BARRIER_REFLECT.get(), SoundSource.HOSTILE, 1.35f, 1.0f);

        // 吸收并向攻击者方向反弹一兆度波纹光线
        UltraBeamEntity reflected = new UltraBeamEntity(ModEntities.ULTRA_BEAM.get(), level());
        Vec3 dir = attacker != null
                ? attacker.getEyePosition().subtract(getEyePosition()).normalize()
                : incoming.direction().scale(-1);
        reflected.configure(this, false, 0xFFFFFFFF, 0xFFFF8826, 9.5f, 0.70f, 38.0f, 22, 0);
        reflected.setPos(getEyePosition().add(dir.scale(1.5)));
        reflected.setDirection(dir);
        level().addFreshEntity(reflected);
        return true;
    }

    @Override
    protected void performSpecialSkill(LivingEntity target) {
        // 杰顿高频短距瞬移到目标侧面
        if (random.nextFloat() < 0.65f) {
            double ang = random.nextDouble() * Math.PI * 2;
            double nx = target.getX() + Math.cos(ang) * 7.5;
            double nz = target.getZ() + Math.sin(ang) * 7.5;
            if (level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.PORTAL, getX(), getY() + 1.5, getZ(), 20, 0.6, 1.2, 0.6, 0.1);
            }
            teleportTo(nx, target.getY(), nz);
            level().playSound(null, blockPosition(), ModSounds.ZETTON_TELEPORT.get(), SoundSource.HOSTILE, 1.2f, 1.0f);
        }
    }
}
