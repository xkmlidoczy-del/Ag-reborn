package cn.academy.port.agri;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

/** Fruit-bearing leaves that ripen over time and can be right-clicked at fruit_age=2 to harvest. */
public final class AcademyFruitLeavesBlock extends LeavesBlock implements BonemealableBlock {
    public static final int MAX_FRUIT_AGE = 2;
    public static final IntegerProperty FRUIT_AGE = IntegerProperty.create("fruit_age", 0, MAX_FRUIT_AGE);

    private final AgriCatalog.TreeSpec spec;
    private final List<Supplier<? extends ItemLike>> fruits;

    public AcademyFruitLeavesBlock(Properties properties, AgriCatalog.TreeSpec spec,
                                   List<Supplier<? extends ItemLike>> fruits) {
        super(properties);
        this.spec = spec;
        this.fruits = fruits;
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(DISTANCE, 7)
                .setValue(PERSISTENT, false)
                .setValue(WATERLOGGED, false)
                .setValue(FRUIT_AGE, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(FRUIT_AGE);
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return state.getValue(FRUIT_AGE) < MAX_FRUIT_AGE || super.isRandomlyTicking(state);
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        super.randomTick(state, level, pos, random);
        BlockState current = level.getBlockState(pos);
        if (!current.is(this)) {
            return;
        }
        int age = current.getValue(FRUIT_AGE);
        if (age < MAX_FRUIT_AGE && level.getRawBrightness(pos.above(), 0) >= 9 && random.nextInt(12) == 0) {
            level.setBlock(pos, current.setValue(FRUIT_AGE, age + 1), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (state.getValue(FRUIT_AGE) < MAX_FRUIT_AGE) {
            return super.useWithoutItem(state, level, pos, player, hit);
        }
        if (!level.isClientSide && !fruits.isEmpty()) {
            Supplier<? extends ItemLike> picked = fruits.get(level.random.nextInt(fruits.size()));
            int count = "osmanthus".equals(spec.id()) ? 2 + level.random.nextInt(2) : 1 + level.random.nextInt(2);
            popResource(level, pos, new ItemStack(picked.get(), count));
            level.setBlock(pos, state.setValue(FRUIT_AGE, 0), Block.UPDATE_CLIENTS);
            level.playSound(null, pos, SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES,
                    SoundSource.BLOCKS, 0.85f, 1.0f + level.random.nextFloat() * 0.15f);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        super.animateTick(state, level, pos, random);
        if ("osmanthus".equals(spec.id()) && state.getValue(FRUIT_AGE) == MAX_FRUIT_AGE && random.nextInt(14) == 0) {
            BlockPos below = pos.below();
            BlockState belowState = level.getBlockState(below);
            if (!isFaceFull(belowState.getCollisionShape(level, below), net.minecraft.core.Direction.UP)) {
                double x = pos.getX() + random.nextDouble();
                double y = pos.getY() - 0.05;
                double z = pos.getZ() + random.nextDouble();
                level.addParticle(ParticleTypes.FALLING_NECTAR, x, y, z, 0.0, 0.0, 0.0);
            }
        }
    }

    @Override
    public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState state) {
        return state.getValue(FRUIT_AGE) < MAX_FRUIT_AGE;
    }

    @Override
    public boolean isBonemealSuccess(Level level, RandomSource random, BlockPos pos, BlockState state) {
        return true;
    }

    @Override
    public void performBonemeal(ServerLevel level, RandomSource random, BlockPos pos, BlockState state) {
        int next = Math.min(MAX_FRUIT_AGE, state.getValue(FRUIT_AGE) + 1);
        level.setBlock(pos, state.setValue(FRUIT_AGE, next), Block.UPDATE_CLIENTS);
    }
}
