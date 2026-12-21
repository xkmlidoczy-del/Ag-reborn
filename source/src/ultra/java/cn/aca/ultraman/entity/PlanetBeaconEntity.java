package cn.aca.ultraman.entity;

import cn.aca.ultraman.world.SpaceTravelManager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * 深空星域中悬停的 3D 巨型发光星球实体信标（玩家靠近即可直观识别星球并降落）。
 */
public class PlanetBeaconEntity extends Entity {
    private static final EntityDataAccessor<String> DATA_PLANET_ID = SynchedEntityData.defineId(PlanetBeaconEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> DATA_ZH_NAME = SynchedEntityData.defineId(PlanetBeaconEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> DATA_PRIMARY = SynchedEntityData.defineId(PlanetBeaconEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_GLOW = SynchedEntityData.defineId(PlanetBeaconEntity.class, EntityDataSerializers.INT);

    public PlanetBeaconEntity(EntityType<? extends PlanetBeaconEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_PLANET_ID, "land_of_light");
        builder.define(DATA_ZH_NAME, "光之国");
        builder.define(DATA_PRIMARY, 0xFF2EFF9D);
        builder.define(DATA_GLOW, 0xFFA8FFD4);
    }

    public void configure(SpaceTravelManager.PlanetTarget target) {
        entityData.set(DATA_PLANET_ID, target.id());
        entityData.set(DATA_ZH_NAME, target.zhName());
        entityData.set(DATA_PRIMARY, target.primaryColor());
        entityData.set(DATA_GLOW, target.glowColor());
    }

    public String planetId() { return entityData.get(DATA_PLANET_ID); }
    public String zhName() { return entityData.get(DATA_ZH_NAME); }
    public int primaryColor() { return entityData.get(DATA_PRIMARY); }
    public int glowColor() { return entityData.get(DATA_GLOW); }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 600.0 * 600.0;
    }

    @Override
    protected void onBelowWorld() {
        // 深空全高度天体信标绝不因负高度触发原版虚空销毁
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(DATA_PLANET_ID, tag.getString("PlanetId"));
        entityData.set(DATA_ZH_NAME, tag.getString("ZhName"));
        entityData.set(DATA_PRIMARY, tag.getInt("PrimaryColor"));
        entityData.set(DATA_GLOW, tag.getInt("GlowColor"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putString("PlanetId", planetId());
        tag.putString("ZhName", zhName());
        tag.putInt("PrimaryColor", primaryColor());
        tag.putInt("GlowColor", glowColor());
    }
}
