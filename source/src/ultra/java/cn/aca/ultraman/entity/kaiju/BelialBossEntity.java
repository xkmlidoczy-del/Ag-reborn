package cn.aca.ultraman.entity.kaiju;

import cn.aca.ultraman.academy.UltraAcademyBridge;

import cn.aca.ultraman.registry.ModEntities;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import cn.aca.ultraman.registry.ModSounds;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;

/**
 * 怪兽墓场终极 Boss：贝利亚奥特曼（终极战斗仪横扫 + 帝斯修姆光线 + 低血量召唤EX雷德王护卫）。
 */
public class BelialBossEntity extends KaijuEntity {
    private boolean summonedGuards = false;

    public BelialBossEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level, "belial_boss", 2.4f, 0xFFBA142B, true);
    }

    @Override
    protected void onEnterPhaseTwo() {
        super.onEnterPhaseTwo();
        if (!summonedGuards && level() instanceof ServerLevel sl) {
            summonedGuards = true;
            for (int i = 0; i < 2; i++) {
                KaijuEntity guard = new KaijuEntity(ModEntities.EX_RED_KING.get(), level(), "ex_red_king", 2.1f, 0xFFFF551F, false);
                guard.setPos(getX() + (i == 0 ? -5.0 : 5.0), getY(), getZ() + 4.0);
                if (getTarget() != null) guard.setTarget(getTarget());
                sl.addFreshEntity(guard);
            }
            sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, getX(), getY() + 2.0, getZ(), 40, 2.5, 1.5, 2.5, 0.1);
            sl.playSound(null, blockPosition(), ModSounds.ROAR_BELIAL_BOSS.get(), SoundSource.HOSTILE, 1.5f, 1.0f);
        }
    }

    @Override
    protected void performSpecialSkill(LivingEntity target) {
        if (distanceTo(target) <= 10.0) {
            UltraAcademyBridge.hurt(target, damageSources().mobAttack(this), 16.0f);
            target.push((target.getX() - getX()) * 0.45, 0.7, (target.getZ() - getZ()) * 0.45);
        }
    }
}
