package cn.academy.port.agri;

import cn.academy.port.machine.ImagFluxReceiver;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;

/**
 * Academy City Hydroponic Planter block entity.
 * Accepts both FE (Forge Energy) and ACA IF (ImagFlux) to accelerate crop growth above;
 * without external power, continues soilless passive growth at a slower cadence.
 */
public final class HydroponicPlanterBlockEntity extends BlockEntity implements ImagFluxReceiver {
    public static final int MAX_ENERGY = 10000;
    public static final int BANDWIDTH = 200;
    private static final int FE_PER_CYCLE = 20;
    private static final int POWERED_INTERVAL = 35;
    private static final int PASSIVE_INTERVAL = 100;

    private int storedEnergy;
    private int tickCounter;

    private final IEnergyStorage forgeEnergy = new IEnergyStorage() {
        @Override
        public int receiveEnergy(int toReceive, boolean simulate) {
            if (toReceive <= 0) return 0;
            int accepted = Math.min(BANDWIDTH, Math.min(MAX_ENERGY - storedEnergy, toReceive));
            if (!simulate && accepted > 0) {
                storedEnergy += accepted;
                setChanged();
            }
            return accepted;
        }

        @Override
        public int extractEnergy(int toExtract, boolean simulate) {
            return 0;
        }

        @Override
        public int getEnergyStored() {
            return storedEnergy;
        }

        @Override
        public int getMaxEnergyStored() {
            return MAX_ENERGY;
        }

        @Override
        public boolean canExtract() {
            return false;
        }

        @Override
        public boolean canReceive() {
            return true;
        }
    };

    public HydroponicPlanterBlockEntity(BlockPos pos, BlockState state) {
        super(AgriContent.HYDROPONIC_PLANTER_BE.get(), pos, state);
    }

    public IEnergyStorage forgeEnergy() {
        return forgeEnergy;
    }

    public int storedEnergy() {
        return storedEnergy;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, HydroponicPlanterBlockEntity be) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        be.tickCounter++;

        BlockPos above = pos.above();
        BlockState cropState = serverLevel.getBlockState(above);
        boolean canGrow = false;
        if (cropState.getBlock() instanceof CropBlock crop) {
            canGrow = !crop.isMaxAge(cropState);
        } else if (cropState.getBlock() instanceof BonemealableBlock bonemealable) {
            canGrow = bonemealable.isValidBonemealTarget(serverLevel, above, cropState);
        }

        boolean powered = canGrow && be.storedEnergy >= FE_PER_CYCLE;
        if (state.getValue(HydroponicPlanterBlock.LIT) != powered) {
            serverLevel.setBlock(pos, state.setValue(HydroponicPlanterBlock.LIT, powered), 3);
        }
        if (!canGrow) {
            return;
        }

        if (powered && be.tickCounter % 20 == 0) {
            be.storedEnergy = Math.max(0, be.storedEnergy - FE_PER_CYCLE);
            be.setChanged();
        }

        int interval = powered ? POWERED_INTERVAL : PASSIVE_INTERVAL;
        if (be.tickCounter % interval == 0) {
            if (cropState.getBlock() instanceof BonemealableBlock bonemealable) {
                if (bonemealable.isValidBonemealTarget(serverLevel, above, cropState)) {
                    bonemealable.performBonemeal(serverLevel, serverLevel.random, above, cropState);
                    serverLevel.sendParticles(
                            powered ? ParticleTypes.HAPPY_VILLAGER : ParticleTypes.SPLASH,
                            above.getX() + 0.5, above.getY() + 0.35, above.getZ() + 0.5,
                            powered ? 4 : 2, 0.25, 0.18, 0.25, 0.02);
                }
            }
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Energy", storedEnergy);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        storedEnergy = Math.max(0, Math.min(MAX_ENERGY, tag.getInt("Energy")));
    }

    // ImagFluxReceiver bridge (IF maps 1:1 with FE budget for simple low-draw agri equipment)
    @Override
    public double getEnergy() {
        return storedEnergy;
    }

    @Override
    public double getMaxEnergy() {
        return MAX_ENERGY;
    }

    @Override
    public double getRequiredEnergy() {
        return Math.max(0, MAX_ENERGY - storedEnergy);
    }

    @Override
    public double getBandwidth() {
        return BANDWIDTH;
    }

    @Override
    public double injectEnergy(double amount) {
        if (amount <= 0) return 0;
        int want = (int) Math.floor(Math.min(amount, BANDWIDTH));
        int accepted = forgeEnergy.receiveEnergy(want, false);
        return Math.max(0, amount - accepted);
    }

    @Override
    public double pullEnergy(double amount) {
        return 0;
    }
}
