package cn.academy.port.agri;

import cn.academy.port.machine.ImagFluxReceiver;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;

/**
 * Block entity for the Academy City Induction Cooker.
 * Supports vanilla edible smelting recipes plus instant Academy specialty cooks,
 * accepting both FE and ACA IF to accelerate cooking by 2.5x.
 */
public final class InductionCookerBlockEntity extends BlockEntity implements ImagFluxReceiver {
    public static final int MAX_ENERGY = 10000;
    public static final int BANDWIDTH = 200;
    private static final int FE_PER_COOK_TICK = 4;
    private static final int POWERED_TIME = 40;
    private static final int PASSIVE_TIME = 100;

    private int storedEnergy;
    private ItemStack cookingInput = ItemStack.EMPTY;
    private ItemStack cookingOutput = ItemStack.EMPTY;
    private int cookProgress;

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
        public int extractEnergy(int toExtract, boolean simulate) { return 0; }

        @Override
        public int getEnergyStored() { return storedEnergy; }

        @Override
        public int getMaxEnergyStored() { return MAX_ENERGY; }

        @Override
        public boolean canExtract() { return false; }

        @Override
        public boolean canReceive() { return true; }
    };

    public InductionCookerBlockEntity(BlockPos pos, BlockState state) {
        super(AgriContent.INDUCTION_COOKER_BE.get(), pos, state);
    }

    public IEnergyStorage forgeEnergy() {
        return forgeEnergy;
    }

    public int storedEnergy() {
        return storedEnergy;
    }

    public boolean isBusy() {
        return !cookingInput.isEmpty();
    }

    public ItemStack cookingInput() {
        return cookingInput;
    }

    public int cookProgress() {
        return cookProgress;
    }

    public int targetCookTime() {
        return storedEnergy >= FE_PER_COOK_TICK * 10 ? POWERED_TIME : PASSIVE_TIME;
    }

    public boolean tryStartCook(Level level, ItemStack held, boolean creative) {
        if (!cookingInput.isEmpty() || held.isEmpty()) return false;
        ItemStack result = resolveCookResult(level, held);
        if (result.isEmpty()) return false;

        cookingInput = held.copyWithCount(1);
        cookingOutput = result;
        cookProgress = 0;
        if (!creative) {
            held.shrink(1);
        }
        setChanged();
        return true;
    }

    public ItemStack cancelCook() {
        if (cookingInput.isEmpty()) return ItemStack.EMPTY;
        ItemStack returned = cookingInput.copy();
        cookingInput = ItemStack.EMPTY;
        cookingOutput = ItemStack.EMPTY;
        cookProgress = 0;
        setChanged();
        return returned;
    }

    public static ItemStack resolveCookResult(Level level, ItemStack stack) {
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if ("academy".equals(key.getNamespace())) {
            String outPath = switch (key.getPath()) {
                case "corn" -> "soy_grilled_corn";
                case "purple_sweet_potato" -> "purple_sweet_potato_mont_blanc";
                case "tea_leaf" -> "training_barley_tea";
                case "coffee_bean" -> "iced_latte";
                case "ginger" -> "ginger_soda";
                case "soybean" -> "kinako_dango";
                case "buckwheat" -> "chilled_soba_box";
                case "rice_panicle" -> "nori_rice_cracker";
                default -> null;
            };
            if (outPath != null) {
                Item outItem = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("academy", outPath));
                return new ItemStack(outItem, 1);
            }
        }
        var opt = level.getRecipeManager().getRecipeFor(
                RecipeType.SMELTING, new SingleRecipeInput(stack), level);
        if (opt.isPresent()) {
            RecipeHolder<SmeltingRecipe> holder = opt.get();
            ItemStack out = holder.value().getResultItem(level.registryAccess()).copy();
            if (!out.isEmpty() && out.getFoodProperties(null) != null) {
                return out;
            }
        }
        return ItemStack.EMPTY;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, InductionCookerBlockEntity be) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        boolean cooking = !be.cookingInput.isEmpty() && !be.cookingOutput.isEmpty();
        if (state.getValue(InductionCookerBlock.LIT) != cooking) {
            serverLevel.setBlock(pos, state.setValue(InductionCookerBlock.LIT, cooking), 3);
        }
        if (!cooking) return;

        boolean powered = be.storedEnergy >= FE_PER_COOK_TICK;
        if (powered) {
            be.storedEnergy -= FE_PER_COOK_TICK;
        }
        int target = powered ? POWERED_TIME : PASSIVE_TIME;
        be.cookProgress++;

        if (be.cookProgress % 10 == 0) {
            serverLevel.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,
                    pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5,
                    1, 0.12, 0.04, 0.12, 0.01);
        }

        if (be.cookProgress >= target) {
            ItemStack done = be.cookingOutput.copy();
            be.cookingInput = ItemStack.EMPTY;
            be.cookingOutput = ItemStack.EMPTY;
            be.cookProgress = 0;
            be.setChanged();
            Block.popResource(serverLevel, pos.above(), done);
            serverLevel.playSound(null, pos, SoundEvents.EXPERIENCE_ORB_PICKUP,
                    SoundSource.BLOCKS, 0.65f, 1.25f);
            serverLevel.setBlock(pos, state.setValue(InductionCookerBlock.LIT, false), 3);
        } else if (be.cookProgress % 10 == 0) {
            be.setChanged();
        }
    }

    public void dropContents(Level level, BlockPos pos) {
        if (!cookingInput.isEmpty()) {
            Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, cookingInput);
            cookingInput = ItemStack.EMPTY;
            cookingOutput = ItemStack.EMPTY;
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Energy", storedEnergy);
        tag.putInt("CookProgress", cookProgress);
        if (!cookingInput.isEmpty()) {
            tag.put("CookingInput", cookingInput.save(registries));
        }
        if (!cookingOutput.isEmpty()) {
            tag.put("CookingOutput", cookingOutput.save(registries));
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        storedEnergy = Math.max(0, Math.min(MAX_ENERGY, tag.getInt("Energy")));
        cookProgress = Math.max(0, tag.getInt("CookProgress"));
        cookingInput = tag.contains("CookingInput")
                ? ItemStack.parseOptional(registries, tag.getCompound("CookingInput"))
                : ItemStack.EMPTY;
        cookingOutput = tag.contains("CookingOutput")
                ? ItemStack.parseOptional(registries, tag.getCompound("CookingOutput"))
                : ItemStack.EMPTY;
    }

    @Override
    public double getEnergy() { return storedEnergy; }

    @Override
    public double getMaxEnergy() { return MAX_ENERGY; }

    @Override
    public double getRequiredEnergy() { return Math.max(0, MAX_ENERGY - storedEnergy); }

    @Override
    public double getBandwidth() { return BANDWIDTH; }

    @Override
    public double injectEnergy(double amount) {
        if (amount <= 0) return 0;
        int want = (int) Math.floor(Math.min(amount, BANDWIDTH));
        int accepted = forgeEnergy.receiveEnergy(want, false);
        return Math.max(0, amount - accepted);
    }

    @Override
    public double pullEnergy(double amount) { return 0; }
}
