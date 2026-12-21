package cn.aca.ultraman.entity.kaiju;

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
 * 宇宙忍者巴尔坦星人：幻影分身术 + 白色冻结光线。
 */
public class BaltanEntity extends KaijuEntity {
    private boolean isClone = false;

    public BaltanEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level, "baltan", 2.0f, 0xFF9EE8FF, true);
    }

    public void markAsClone() {
        this.isClone = true;
        setHealth(24.0f);
    }

    @Override
    protected void performSpecialSkill(LivingEntity target) {
        if (isClone || !(level() instanceof ServerLevel sl)) return;
        int existing = sl.getEntitiesOfClass(BaltanEntity.class, getBoundingBox().inflate(24.0)).size();
        if (existing < 3) {
            BaltanEntity clone = new BaltanEntity(ModEntities.BALTAN.get(), level());
            clone.markAsClone();
            clone.setPos(getX() + (random.nextDouble() - 0.5) * 6.0, getY(), getZ() + (random.nextDouble() - 0.5) * 6.0);
            clone.setTarget(target);
            sl.addFreshEntity(clone);
            sl.sendParticles(ParticleTypes.CLOUD, clone.getX(), clone.getY() + 1.5, clone.getZ(), 18, 0.8, 1.2, 0.8, 0.06);
            sl.playSound(null, blockPosition(), ModSounds.BALTAN_LAUGH.get(), SoundSource.HOSTILE, 1.2f, 1.0f);
        }
    }
}
