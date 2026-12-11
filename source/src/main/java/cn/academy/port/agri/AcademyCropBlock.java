package cn.academy.port.agri;

import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 4-stage modern crop supporting hydroponic planters, repeatable right-click harvest, and kind-specific ground rules. */
public class AcademyCropBlock extends CropBlock {
    public static final int MAX_AGE = 3;
    public static final IntegerProperty AGE = BlockStateProperties.AGE_3;

    private static final VoxelShape[] LOW_SHAPES = {
            Block.box(2, 0, 2, 14, 4, 14),
            Block.box(2, 0, 2, 14, 8, 14),
            Block.box(1, 0, 1, 15, 12, 15),
            Block.box(1, 0, 1, 15, 15, 15)
    };
    private static final VoxelShape[] TALL_SHAPES = {
            Block.box(2, 0, 2, 14, 6, 14),
            Block.box(2, 0, 2, 14, 12, 14),
            Block.box(1, 0, 1, 15, 16, 15),
            Block.box(1, 0, 1, 15, 16, 15)
    };

    private final AgriCatalog.CropSpec spec;
    private final Supplier<? extends ItemLike> seedSupplier;
    private final Supplier<? extends ItemLike> produceSupplier;

    public AcademyCropBlock(Properties properties, AgriCatalog.CropSpec spec,
                            Supplier<? extends ItemLike> seedSupplier,
                            Supplier<? extends ItemLike> produceSupplier) {
        super(properties);
        this.spec = spec;
        this.seedSupplier = seedSupplier;
        this.produceSupplier = produceSupplier;
        this.registerDefaultState(this.stateDefinition.any().setValue(AGE, 0));
    }

    public AgriCatalog.CropSpec spec() {
        return spec;
    }

    @Override
    public IntegerProperty getAgeProperty() {
        return AGE;
    }

    @Override
    public int getMaxAge() {
        return MAX_AGE;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AGE);
    }

    @Override
    protected ItemLike getBaseSeedId() {
        return seedSupplier.get();
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        int age = Math.min(MAX_AGE, getAge(state));
        return switch (spec.kind()) {
            case TALL, BUSH_REPEAT, PERENNIAL, PADDY -> TALL_SHAPES[age];
            default -> LOW_SHAPES[age];
        };
    }

    @Override
    protected boolean mayPlaceOn(BlockState floor, BlockGetter level, BlockPos pos) {
        if (floor.is(AgriContent.HYDROPONIC_PLANTER.get()) || floor.is(Blocks.FARMLAND)) {
            return true;
        }
        if (spec.kind() == AgriCatalog.CropKind.PERENNIAL || spec.kind() == AgriCatalog.CropKind.BUSH_REPEAT) {
            return floor.is(Blocks.GRASS_BLOCK) || floor.is(Blocks.DIRT)
                    || floor.is(Blocks.COARSE_DIRT) || floor.is(Blocks.PODZOL)
                    || floor.is(Blocks.ROOTED_DIRT);
        }
        return false;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (!isMaxAge(state)) {
            return super.useWithoutItem(state, level, pos, player, hit);
        }
        if (!level.isClientSide) {
            int bonus = (spec.kind() == AgriCatalog.CropKind.BUSH_REPEAT || spec.kind() == AgriCatalog.CropKind.PERENNIAL)
                    ? 2 + level.random.nextInt(2)
                    : 1 + level.random.nextInt(2);
            popResource(level, pos, new ItemStack(produceSupplier.get(), bonus));
            if (!spec.seedIsProduce() && spec.resetAge() == 0 && level.random.nextInt(3) == 0) {
                popResource(level, pos, new ItemStack(seedSupplier.get(), 1));
            }
            level.setBlock(pos, getStateForAge(spec.resetAge()), Block.UPDATE_CLIENTS);
            level.playSound(null, pos, SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES,
                    SoundSource.BLOCKS, 0.85f, 0.9f + level.random.nextFloat() * 0.2f);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
