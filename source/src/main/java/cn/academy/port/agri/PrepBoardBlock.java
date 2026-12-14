package cn.academy.port.agri;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Academy City culinary cutting & prep board.
 * Right-click with harvested panicles, fruits, or crops to shell/slice into seeds & processed ingredients.
 */
public final class PrepBoardBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<PrepBoardBlock> CODEC = simpleCodec(PrepBoardBlock::new);
    private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 3.2, 15);

    public PrepBoardBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("tooltip.academy.prep_board").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.academy.prep_board.usage").withStyle(ChatFormatting.YELLOW));
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!"academy".equals(key.getNamespace())) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        String path = key.getPath();
        PrepOutcome outcome = resolveOutcome(path);
        if (outcome == null) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
            Item primary = BuiltInRegistries.ITEM.get(ResourceLocation.parse(outcome.primaryId));
            popResource(level, pos, new ItemStack(primary, outcome.primaryCount));
            if (outcome.bonusId != null && level.random.nextFloat() < outcome.bonusChance) {
                Item bonus = BuiltInRegistries.ITEM.get(ResourceLocation.parse(outcome.bonusId));
                popResource(level, pos, new ItemStack(bonus, outcome.bonusCount));
            }
            level.playSound(null, pos, SoundEvents.WOOD_HIT, SoundSource.BLOCKS, 0.8f, 1.15f + level.random.nextFloat() * 0.15f);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (!level.isClientSide) {
            player.displayClientMessage(Component.translatable("academy.prep_board.hint"), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private record PrepOutcome(String primaryId, int primaryCount, String bonusId, int bonusCount, float bonusChance) {}

    private static PrepOutcome resolveOutcome(String itemPath) {
        return switch (itemPath) {
            case "rice_panicle" -> new PrepOutcome("academy:rice_seeds", 2, "academy:nori_rice_cracker", 1, 0.25f);
            case "corn" -> new PrepOutcome("academy:corn_seeds", 2, "minecraft:sugar", 1, 0.3f);
            case "soybean" -> new PrepOutcome("academy:soybean_seeds", 2, null, 0, 0f);
            case "tomato" -> new PrepOutcome("academy:tomato_seeds", 2, null, 0, 0f);
            case "scallion" -> new PrepOutcome("academy:scallion_seeds", 2, null, 0, 0f);
            case "buckwheat" -> new PrepOutcome("academy:buckwheat_seeds", 2, null, 0, 0f);
            case "chickpea" -> new PrepOutcome("academy:chickpea_seeds", 2, null, 0, 0f);
            case "strawberry" -> new PrepOutcome("academy:strawberry_seeds", 2, "academy:freeze_dried_berry", 1, 0.2f);
            case "tea_leaf" -> new PrepOutcome("academy:tea_seeds", 2, "academy:cold_brew_green_tea", 1, 0.2f);
            case "coffee_bean" -> new PrepOutcome("academy:coffee_seeds", 2, null, 0, 0f);
            case "yuzu", "orange", "lemon" -> new PrepOutcome("minecraft:sugar", 2, "academy:citrus_sapling", 1, 0.35f);
            case "plum" -> new PrepOutcome("minecraft:sugar", 2, "academy:plum_sapling", 1, 0.35f);
            case "osmanthus_blossom" -> new PrepOutcome("minecraft:sugar", 2, "academy:osmanthus_sapling", 1, 0.35f);
            default -> null;
        };
    }
}
