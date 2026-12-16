package cn.academy.port.arsenal.entity;

import cn.academy.port.arsenal.ArsenalBalanceCap;
import cn.academy.port.arsenal.ArsenalRegistries;
import cn.academy.port.arsenal.ArsenalTier;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * 3D Allied Companions:
 * - "cleaner_drone" (Academy City 24m auto-loot, crop harvest & mob-zap patrol robot)
 * - "summon_flute" (Astral Spirit Wolf mount: fast sprint, double-jump & automatic bite)
 * - "shadow_scroll" (Shadow Clone decoy drawing enemy aggro & fighting for 15s)
 */
public class ArsenalCompanionEntity extends PathfinderMob implements GeoEntity {
    private static final EntityDataAccessor<String> VISUAL_ID =
            SynchedEntityData.defineId(ArsenalCompanionEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> ROLE =
            SynchedEntityData.defineId(ArsenalCompanionEntity.class, EntityDataSerializers.STRING);

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private UUID ownerUuid;
    private BlockPos homePos;
    private int lifeLimit = 1200;
    private boolean doubleJumpUsed;

    public ArsenalCompanionEntity(EntityType<? extends ArsenalCompanionEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 240.0)
                .add(Attributes.MOVEMENT_SPEED, 0.34)
                .add(Attributes.ATTACK_DAMAGE, 45.0)
                .add(Attributes.ARMOR, 10.0)
                .add(Attributes.FOLLOW_RANGE, 32.0);
    }

    public void configure(Player owner, String visualItemId, String role, int durationTicks, float maxHp, float atk) {
        this.ownerUuid = owner.getUUID();
        this.homePos = owner.blockPosition();
        entityData.set(VISUAL_ID, visualItemId);
        entityData.set(ROLE, role);
        this.lifeLimit = durationTicks;
        var hpAttr = getAttribute(Attributes.MAX_HEALTH);
        if (hpAttr != null) hpAttr.setBaseValue(maxHp);
        setHealth(maxHp);
        var atkAttr = getAttribute(Attributes.ATTACK_DAMAGE);
        if (atkAttr != null) atkAttr.setBaseValue(atk);
        if ("shadow_scroll".equals(role)) {
            setCustomName(owner.getName());
            setItemSlot(EquipmentSlot.MAINHAND, owner.getMainHandItem().copy());
        }
    }

    public String visualItemId() {
        String id = entityData.get(VISUAL_ID);
        return id == null || id.isEmpty() ? "cleaner_drone" : id;
    }

    public String role() {
        return entityData.get(ROLE);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(VISUAL_ID, "cleaner_drone");
        builder.define(ROLE, "cleaner_drone");
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.25, true));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.85));
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Monster.class, true));
    }

    @Override
    public boolean isAlliedTo(Entity other) {
        if (other == this) return true;
        if (ownerUuid != null && ownerUuid.equals(other.getUUID())) return true;
        if (other instanceof ArsenalCompanionEntity c && ownerUuid != null && ownerUuid.equals(c.ownerUuid)) return true;
        return super.isAlliedTo(other);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if ("cleaner_drone".equals(role()) && player.isShiftKeyDown()) {
            if (!level().isClientSide) {
                Item drone = ArsenalRegistries.item("cleaner_drone");
                if (drone != null && !player.isCreative()) {
                    level().addFreshEntity(new ItemEntity(level(), getX(), getY() + 0.3, getZ(), new ItemStack(drone)));
                }
                discard();
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if ("summon_flute".equals(role()) && !player.isShiftKeyDown()) {
            if (!level().isClientSide) {
                player.startRiding(this);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        return super.mobInteract(player, hand);
    }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity entity, net.minecraft.world.entity.EntityDimensions dims, float partialTick) {
        if ("summon_flute".equals(role())) {
            // Player VEHICLE attachment subtracts 0.60: 1.70 - 0.60 = 1.10 blocks, seating rider flush on the wolf's y=18/16 saddle!
            return new Vec3(0.0, 1.70, -0.05);
        }
        return super.getPassengerAttachmentPoint(entity, dims, partialTick);
    }

    @Override
    public LivingEntity getControllingPassenger() {
        if ("summon_flute".equals(role()) && getFirstPassenger() instanceof Player p) {
            return p;
        }
        return null;
    }

    @Override
    protected void tickRidden(Player player, Vec3 travelVector) {
        super.tickRidden(player, travelVector);
        Vec2 rot = new Vec2(player.getXRot() * 0.5f, player.getYRot());
        setRot(rot.y, rot.x);
        yRotO = yBodyRot = yHeadRot = getYRot();
        if (onGround()) {
            doubleJumpUsed = false;
        }
        if (player.getXRot() < -22.0f && player.zza > 0.1f) {
            if (onGround()) {
                setDeltaMovement(getDeltaMovement().x, 0.58, getDeltaMovement().z);
                hasImpulse = true;
            } else if (!doubleJumpUsed && getDeltaMovement().y < 0.15) {
                doubleJumpUsed = true;
                setDeltaMovement(getDeltaMovement().x, 0.54, getDeltaMovement().z);
                hasImpulse = true;
            }
        }
    }

    @Override
    protected Vec3 getRiddenInput(Player player, Vec3 travelVector) {
        float strafe = player.xxa * 0.5f;
        float forward = player.zza;
        if (forward <= 0.0f) forward *= 0.35f;
        return new Vec3(strafe, 0.0, forward);
    }

    @Override
    protected float getRiddenSpeed(Player player) {
        return 0.42f;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel sl)) return;
        fallDistance = 0.0f;

        if (lifeLimit > 0 && tickCount > lifeLimit) {
            sl.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 0.6, getZ(), 14, 0.35, 0.4, 0.35, 0.03);
            discard();
            return;
        }

        String r = role();
        if ("cleaner_drone".equals(r) && tickCount % 10 == 0) {
            tickCleanerDrone(sl);
        } else if ("shadow_scroll".equals(r) && tickCount % 15 == 0) {
            // Taunt nearby hostiles onto shadow clone!
            for (Monster m : sl.getEntitiesOfClass(Monster.class, getBoundingBox().inflate(10.0), Entity::isAlive)) {
                m.setTarget(this);
            }
        } else if ("summon_flute".equals(r) && tickCount % 12 == 0) {
            Player owner = ownerUuid == null ? null : sl.getPlayerByUUID(ownerUuid);
            for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(2.8),
                    e -> e != this && e != owner && e.isAlive() && e instanceof Enemy)) {
                float dmg = ArsenalBalanceCap.clampDamage(ArsenalTier.MK_II, 420.0, owner, foe);
                foe.hurt(damageSources().mobAttack(this), dmg);
                break;
            }
        }
    }

    private void tickCleanerDrone(ServerLevel sl) {
        BlockPos anchor = homePos != null ? homePos : blockPosition();
        Container chest = findNearbyContainer(sl, anchor, 12);

        // 1. Auto-collect dropped items within 24m into adjacent chest (or give to owner)
        List<ItemEntity> drops = sl.getEntitiesOfClass(ItemEntity.class, new AABB(anchor).inflate(24.0, 6.0, 24.0), Entity::isAlive);
        Player owner = ownerUuid == null ? null : sl.getPlayerByUUID(ownerUuid);
        for (ItemEntity item : drops) {
            ItemStack st = item.getItem();
            if (chest != null && tryInsertIntoContainer(chest, st)) {
                if (st.isEmpty()) item.discard();
                sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, item.getX(), item.getY() + 0.2, item.getZ(), 3, 0.1, 0.1, 0.1, 0.02);
            } else if (owner != null && owner.distanceToSqr(this) < 16.0 * 16.0 && owner.getInventory().add(st)) {
                if (st.isEmpty()) item.discard();
            }
        }

        // 2. Harvest mature crops & auto-replant within 8m
        BlockPos cur = blockPosition();
        for (BlockPos bp : BlockPos.betweenClosed(cur.offset(-6, -1, -6), cur.offset(6, 1, 6))) {
            BlockState bs = sl.getBlockState(bp);
            if (bs.getBlock() instanceof CropBlock crop && crop.isMaxAge(bs)) {
                List<ItemStack> harvested = Block.getDrops(bs, sl, bp, null);
                sl.setBlock(bp, crop.getStateForAge(0), 3);
                for (ItemStack drop : harvested) {
                    if (chest == null || !tryInsertIntoContainer(chest, drop)) {
                        Block.popResource(sl, bp, drop);
                    }
                }
                break; // 1 crop per 10 ticks to avoid lag
            }
        }

        // 3. Electric shock repulsion against nearby minor monsters
        for (Monster m : sl.getEntitiesOfClass(Monster.class, getBoundingBox().inflate(6.0), Entity::isAlive)) {
            float dmg = ArsenalBalanceCap.clampDamage(ArsenalTier.MK_III, 180.0, owner, m);
            m.hurt(damageSources().mobAttack(this), dmg);
            Vec3 push = m.position().subtract(position()).normalize().scale(0.65);
            m.push(push.x, 0.2, push.z);
            sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, m.getX(), m.getY() + 0.8, m.getZ(), 8, 0.2, 0.3, 0.2, 0.05);
            break;
        }
    }

    private static Container findNearbyContainer(ServerLevel sl, BlockPos center, int r) {
        for (BlockPos bp : BlockPos.betweenClosed(center.offset(-r, -2, -r), center.offset(r, 2, r))) {
            BlockEntity be = sl.getBlockEntity(bp);
            if (be instanceof Container c && c.getContainerSize() >= 9) {
                return c;
            }
        }
        return null;
    }

    private static boolean tryInsertIntoContainer(Container c, ItemStack stack) {
        boolean moved = false;
        for (int i = 0; i < c.getContainerSize() && !stack.isEmpty(); i++) {
            ItemStack slot = c.getItem(i);
            if (slot.isEmpty()) {
                c.setItem(i, stack.copy());
                stack.setCount(0);
                c.setChanged();
                return true;
            } else if (ItemStack.isSameItemSameComponents(slot, stack) && slot.getCount() < slot.getMaxStackSize()) {
                int space = slot.getMaxStackSize() - slot.getCount();
                int take = Math.min(space, stack.getCount());
                slot.grow(take);
                stack.shrink(take);
                c.setChanged();
                moved = true;
            }
        }
        return moved;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("VisualId", visualItemId());
        tag.putString("Role", role());
        tag.putInt("LifeLimit", lifeLimit);
        if (ownerUuid != null) tag.putUUID("Owner", ownerUuid);
        if (homePos != null) tag.putLong("HomePos", homePos.asLong());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(VISUAL_ID, tag.getString("VisualId"));
        entityData.set(ROLE, tag.getString("Role"));
        lifeLimit = tag.getInt("LifeLimit");
        if (tag.hasUUID("Owner")) ownerUuid = tag.getUUID("Owner");
        if (tag.contains("HomePos")) homePos = BlockPos.of(tag.getLong("HomePos"));
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "companion_idle", 0,
                state -> state.setAndContinue(RawAnimation.begin().thenLoop("idle"))));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }
}
