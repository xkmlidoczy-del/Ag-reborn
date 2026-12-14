package cn.academy.port.arsenal.block;

import cn.academy.port.arsenal.ArsenalRegistries;
import cn.academy.port.arsenal.ArsenalSounds;
import cn.academy.port.arsenal.PlayerArsenalData;
import cn.academy.port.arsenal.crafting.ArsenalRecipeRegistry;
import cn.academy.port.arsenal.menu.ArsenalStationMenu;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class ArsenalFacilityBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final VoxelShape DISPLAY_SHAPE = Block.box(1.0, 0.0, 1.0, 15.0, 11.0, 15.0);
    private static final VoxelShape FULL_SHAPE = Block.box(0.0, 0.0, 0.0, 16.0, 16.0, 16.0);
    private final FacilityKind kind;

    public ArsenalFacilityBlock(FacilityKind kind, Properties props) {
        super(props);
        this.kind = kind;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    public FacilityKind kind() {
        return kind;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        throw new UnsupportedOperationException("Direct codec serialization unused");
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return kind.isDisplay ? DISPLAY_SHAPE : FULL_SHAPE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ArsenalFacilityBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ArsenalRegistries.FACILITY_BE.get(), ArsenalFacilityBlockEntity::tick);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof ArsenalFacilityBlockEntity be)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        // 1. Dual Display Stands (Holographic Display & Arcane Pedestal)
        if (kind.isDisplay) {
            if (!stack.isEmpty() && !player.isShiftKeyDown()) {
                if (!level.isClientSide && level instanceof ServerLevel sl) {
                    ItemStack prev = be.displayedStack();
                    ItemStack insert = stack.copyWithCount(1);
                    be.setDisplayedStack(insert);
                    if (!player.isCreative()) stack.shrink(1);
                    if (!prev.isEmpty()) {
                        if (!player.getInventory().add(prev)) {
                            Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, prev);
                        }
                    }
                    if (kind == FacilityKind.HOLOGRAPHIC_DISPLAY) {
                        ArsenalSounds.playBlockPos(sl, pos, ArsenalSounds.FACILITY_SCI_BOOT, 0.74f, 1.32f);
                    } else {
                        ArsenalSounds.playBlockPos(sl, pos, ArsenalSounds.FACILITY_MAG_BOOT, 0.76f, 1.24f);
                    }
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        // 2. Phase-999 Gacha Arcade Machine
        if (kind == FacilityKind.PHASE999_GACHA) {
            boolean validToken = stack.is(Items.IRON_INGOT) || stack.is(Items.GOLD_INGOT)
                    || stack.is(ArsenalRegistries.item("phase999_shard"))
                    || stack.getItem().toString().contains("coin");
            if (validToken) {
                if (!level.isClientSide && level instanceof ServerLevel sl) {
                    if (be.startGachaRoll(sl, player, stack.is(ArsenalRegistries.item("phase999_shard")))) {
                        if (!player.isCreative()) stack.shrink(1);
                    }
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
        }

        // 3. Phase Replicator Blueprint Chip Decoding
        if ((kind == FacilityKind.PHASE_REPLICATOR || kind == FacilityKind.TREE_DIAGRAM_FORGE)
                && stack.is(ArsenalRegistries.item("blueprint_chip"))) {
            if (!level.isClientSide && level instanceof ServerLevel sl) {
                var data = PlayerArsenalData.get(player);
                int unlocked = 0;
                for (var r : ArsenalRecipeRegistry.all().values()) {
                    if (r.requiresBlueprint() && data.unlockedBlueprints.add(r.outputId())) {
                        unlocked++;
                    }
                }
                be.setBlueprintsUnlocked(true);
                PlayerArsenalData.saveToPlayer(player);
                if (!player.isCreative() && unlocked > 0) stack.shrink(1);
                player.displayClientMessage(Component.literal("§b[相变复制机] 加密蓝图晶片解码成功！已解锁全部高阶3D打印蓝图。"), true);
                be.triggerBlueprintDecodeSequence(sl);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof ArsenalFacilityBlockEntity be)) return InteractionResult.PASS;

        if (kind.isDisplay) {
            if (!level.isClientSide && level instanceof ServerLevel sl) {
                if (player.isShiftKeyDown()) {
                    be.cycleDisplayMode();
                    be.playDisplayModeCycleSound(sl);
                    player.displayClientMessage(Component.literal("§b陈列旋转与光环模式已切换: #" + (be.displayMode() + 1)), true);
                } else if (!be.displayedStack().isEmpty()) {
                    ItemStack taken = be.displayedStack();
                    be.setDisplayedStack(ItemStack.EMPTY);
                    if (!player.getInventory().add(taken)) {
                        Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, taken);
                    }
                    if (kind == FacilityKind.HOLOGRAPHIC_DISPLAY) {
                        ArsenalSounds.playBlockPos(sl, pos, ArsenalSounds.FACILITY_SCI_LASER_STEP, 0.62f, 0.86f);
                    } else {
                        ArsenalSounds.playBlockPos(sl, pos, ArsenalSounds.BABYLON_GATE_CHIME, 0.60f, 1.35f);
                    }
                    level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.65f, 1.2f);
                } else {
                    be.cycleDisplayMode();
                    be.playDisplayModeCycleSound(sl);
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        // Open interactive Crafting / 3D Printing / Ritual / Gacha Arcade Station UI!
        if (!level.isClientSide && player instanceof ServerPlayer sp) {
            if (player.isShiftKeyDown()) {
                String status = be.diagnosticStatus(level);
                sp.displayClientMessage(Component.literal(status), false);
            } else {
                sp.openMenu(new SimpleMenuProvider(
                        (cid, inv, p) -> new ArsenalStationMenu(cid, inv, be),
                        Component.translatable("block.academy." + kind.id)
                ), buf -> {
                    buf.writeBlockPos(pos);
                    buf.writeUtf(kind.id, 32);
                });
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())) {
            if (level.getBlockEntity(pos) instanceof ArsenalFacilityBlockEntity be) {
                if (!be.displayedStack().isEmpty()) {
                    Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5, be.displayedStack());
                }
                if (!be.completedOutput().isEmpty()) {
                    Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5, be.completedOutput());
                }
                if (!be.activeRecipeId().isEmpty() && !"__gacha__".equals(be.activeRecipeId())) {
                    var rec = ArsenalRecipeRegistry.byOutput(be.activeRecipeId());
                    if (rec != null) {
                        for (var ing : rec.ingredients()) {
                            Item ingItem = ing.resolveItem();
                            if (ingItem != Items.AIR && ing.count() > 0) {
                                int rem = ing.count();
                                while (rem > 0) {
                                    int take = Math.min(rem, ingItem.getDefaultMaxStackSize());
                                    Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.7, pos.getZ() + 0.5, new ItemStack(ingItem, take));
                                    rem -= take;
                                }
                            }
                        }
                    }
                }
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
