package cn.academy.port.agri;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/** Academy City soilless hydroponic planter supporting all crops and optional IF/FE growth boost. */
public final class HydroponicPlanterBlock extends BaseEntityBlock {
    public static final MapCodec<HydroponicPlanterBlock> CODEC = simpleCodec(HydroponicPlanterBlock::new);
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    public HydroponicPlanterBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(LIT, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIT);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new HydroponicPlanterBlockEntity(pos, state);
    }

    @Override
    public @Nullable <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null
                : createTickerHelper(type, AgriContent.HYDROPONIC_PLANTER_BE.get(), HydroponicPlanterBlockEntity::serverTick);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("tooltip.academy.hydroponic_planter").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.academy.hydroponic_planter.power").withStyle(ChatFormatting.AQUA));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof HydroponicPlanterBlockEntity be) {
            String modeKey = state.getValue(LIT)
                    ? "academy.hydroponic_planter.status_powered"
                    : "academy.hydroponic_planter.status_passive";
            player.displayClientMessage(
                    Component.translatable(modeKey, be.storedEnergy(), HydroponicPlanterBlockEntity.MAX_ENERGY),
                    true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
