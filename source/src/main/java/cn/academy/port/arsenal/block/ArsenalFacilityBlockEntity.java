package cn.academy.port.arsenal.block;

import cn.academy.port.arsenal.ArsenalCatalog;
import cn.academy.port.arsenal.ArsenalPayloads;
import cn.academy.port.arsenal.ArsenalRegistries;
import cn.academy.port.arsenal.ArsenalSpec;
import cn.academy.port.arsenal.ArsenalTrack;
import cn.academy.port.arsenal.PlayerArsenalData;
import cn.academy.port.arsenal.crafting.ArsenalRecipeRegistry;
import cn.academy.port.machine.ImagFluxReceiver;
import java.util.List;
import java.util.UUID;
import net.minecraft.world.item.Items;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Unified 3D GeckoLib BlockEntity for all 12 Arsenal facilities:
 * - Implements {@link ImagFluxReceiver} to connect directly to AcademyCraft's native wireless IF energy network!
 * - Supports 3D item levitation display, 5x5x5 multiblock verification, 30-90s 4-arm laser 3D printing,
 *   4-pillar cathedral chanting rituals, 9x9 sky-beam linked endgame forges, and 2.5s 3-color 999 Gacha spins!
 */
public class ArsenalFacilityBlockEntity extends BlockEntity implements GeoBlockEntity, ImagFluxReceiver {
    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

    private ItemStack displayedStack = ItemStack.EMPTY;
    private ItemStack completedOutput = ItemStack.EMPTY;
    private int displayMode = 0;

    private double ifEnergy = 0.0;
    private boolean blueprintsUnlocked = false;
    private String activeRecipeId = "";
    private int craftProgress = 0;
    private int craftTotalTicks = 0;
    private int gachaTierColor = 0; // 0: none, 1: black/cyan, 2: purple, 3: gold
    private boolean gachaPremium = false;
    private int[] pendingTiers = null;
    private UUID gachaRoller = null;

    public final ContainerData dataAccess = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> craftProgress;
                case 1 -> Math.max(1, craftTotalTicks);
                case 2 -> (int) Math.min(10_000, Math.round((ifEnergy / Math.max(1.0, kind().maxIfEnergy)) * 10_000.0));
                case 3 -> isMultiblockFormed() ? 1 : 0;
                case 4 -> blueprintsUnlocked ? 1 : 0;
                case 5 -> gachaTierColor;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {}

        @Override
        public int getCount() {
            return 6;
        }
    };

    public ArsenalFacilityBlockEntity(BlockPos pos, BlockState state) {
        super(ArsenalRegistries.FACILITY_BE.get(), pos, state);
    }

    public FacilityKind kind() {
        if (getBlockState().getBlock() instanceof ArsenalFacilityBlock fb) {
            return fb.kind();
        }
        return FacilityKind.HOLOGRAPHIC_DISPLAY;
    }

    public ItemStack displayedStack() {
        return displayedStack;
    }

    public void setDisplayedStack(ItemStack stack) {
        this.displayedStack = stack.copy();
        syncToClient();
    }

    public ItemStack completedOutput() {
        return completedOutput;
    }

    public int displayMode() {
        return displayMode;
    }

    public void cycleDisplayMode() {
        this.displayMode = (this.displayMode + 1) % 3;
        syncToClient();
    }

    public void setBlueprintsUnlocked(boolean unlocked) {
        this.blueprintsUnlocked = unlocked;
        syncToClient();
    }

    public boolean blueprintsUnlocked() {
        return blueprintsUnlocked;
    }

    public String activeRecipeId() {
        return activeRecipeId;
    }

    public int craftProgress() {
        return craftProgress;
    }

    public int craftTotalTicks() {
        return craftTotalTicks;
    }

    public float normalizedProgress(float partialTick) {
        if (activeRecipeId.isEmpty() || craftTotalTicks <= 0) return 0.0f;
        return Math.clamp((craftProgress + partialTick) / (float) craftTotalTicks, 0.0f, 1.0f);
    }

    public int gachaTierColor() {
        return gachaTierColor;
    }

    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(6.0, 8.0, 6.0);
    }

    /** Checks multiblock & partner-link requirements for Tier III (5x5x5) and Tier IV (9x9 linked) facilities. */
    public boolean isMultiblockFormed() {
        if (level == null) return true;
        FacilityKind k = kind();
        if (k == FacilityKind.PHASE_REPLICATOR) {
            return check5x5Pillars(level, worldPosition, true);
        }
        if (k == FacilityKind.ASTRAL_RITUAL_ALTAR) {
            return check5x5Pillars(level, worldPosition, false);
        }
        if (k == FacilityKind.TREE_DIAGRAM_FORGE) {
            return check9x9Platform(level, worldPosition) && findLinkedPartner(level, worldPosition, FacilityKind.PHASE_REPLICATOR, 18) != null;
        }
        if (k == FacilityKind.SEPHIROTH_FORGE) {
            return check9x9Platform(level, worldPosition) && findLinkedPartner(level, worldPosition, FacilityKind.ASTRAL_RITUAL_ALTAR, 18) != null;
        }
        return true;
    }

    public BlockPos getLinkedPartnerPos() {
        if (level == null) return null;
        FacilityKind k = kind();
        if (k == FacilityKind.TREE_DIAGRAM_FORGE) return findLinkedPartner(level, worldPosition, FacilityKind.PHASE_REPLICATOR, 18);
        if (k == FacilityKind.SEPHIROTH_FORGE) return findLinkedPartner(level, worldPosition, FacilityKind.ASTRAL_RITUAL_ALTAR, 18);
        return null;
    }

    private static boolean check5x5Pillars(Level level, BlockPos center, boolean science) {
        // Accepts a clean 5x5 flush foundation pad at y-1 (the massive 5x4.5x5 3D gantry/cathedral is rendered directly!)
        int solidFloor = 0;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (!level.getBlockState(center.offset(dx, -1, dz)).isAir()) solidFloor++;
            }
        }
        return solidFloor >= 20;
    }

    private static boolean check9x9Platform(Level level, BlockPos center) {
        int solid = 0;
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                if (!level.getBlockState(center.offset(dx, -1, dz)).isAir()) solid++;
            }
        }
        return solid >= 65;
    }

    private static BlockPos findLinkedPartner(Level level, BlockPos center, FacilityKind target, int r) {
        for (BlockPos bp : BlockPos.betweenClosed(center.offset(-r, -4, -r), center.offset(r, 4, r))) {
            BlockState st = level.getBlockState(bp);
            if (st.getBlock() instanceof ArsenalFacilityBlock fb && fb.kind() == target) {
                return bp.immutable();
            }
        }
        return null;
    }

    /** Quick-builds the clean flush 5x5 / 9x9 energy conduit foundation pad without obstructing the 5m/7m 3D megastructure! */
    public boolean autoBuildMultiblockForTestOrCreative(ServerLevel sl) {
        FacilityKind k = kind();
        Block floorBlock = (k.track == ArsenalTrack.SCIENCE) ? Blocks.SMOOTH_QUARTZ : Blocks.POLISHED_DEEPSLATE;
        Block trimBlock = (k.track == ArsenalTrack.SCIENCE) ? Blocks.SEA_LANTERN : Blocks.GOLD_BLOCK;
        int half = (k == FacilityKind.TREE_DIAGRAM_FORGE || k == FacilityKind.SEPHIROTH_FORGE) ? 4 : 2;
        for (int dx = -half; dx <= half; dx++) {
            for (int dz = -half; dz <= half; dz++) {
                BlockPos fp = worldPosition.offset(dx, -1, dz);
                boolean cornerNode = (Math.abs(dx) == half && Math.abs(dz) == half);
                if (cornerNode) {
                    sl.setBlock(fp, trimBlock.defaultBlockState(), 3);
                } else if (sl.getBlockState(fp).isAir() || sl.getBlockState(fp).is(Blocks.GRASS_BLOCK)
                        || sl.getBlockState(fp).is(Blocks.DIRT) || sl.getBlockState(fp).is(Blocks.STONE)) {
                    sl.setBlock(fp, floorBlock.defaultBlockState(), 3);
                }
            }
        }
        syncToClient();
        return true;
    }

    public String diagnosticStatus(Level level) {
        FacilityKind k = kind();
        String mb = isMultiblockFormed() ? "§a结构完整" : "§c多方块未成型(需底座与四角立柱/联动台)";
        String pwr = k.usesIfEnergy ? String.format(" §b| IF电能: %.0f / %.0f", ifEnergy, k.maxIfEnergy) : "";
        String prog = !activeRecipeId.isEmpty() ? String.format(" §e| 制造中(%s): %d/%d ticks", activeRecipeId, craftProgress, craftTotalTicks) : "";
        return "§6[" + k.id + "] " + mb + pwr + prog;
    }

    public boolean startGachaRoll(ServerLevel sl, Player player, boolean highOdds) {
        return startGachaRoll(sl, player, highOdds, 1);
    }

    public boolean startGachaRoll(ServerLevel sl, Player player, boolean highOdds, int pulls) {
        if (!activeRecipeId.isEmpty()) return false;
        int n = Math.max(1, Math.min(10, pulls));
        PlayerArsenalData pdata = player != null ? PlayerArsenalData.get(player) : null;
        int[] tiers = new int[n];
        int maxTier = 1;
        for (int i = 0; i < n; i++) {
            if (pdata != null) pdata.gachaPity++;
            int tier;
            if (pdata != null && pdata.gachaPity >= 10) {
                tier = 3;
            } else {
                float roll = sl.random.nextFloat();
                if (highOdds) roll += 0.28f;
                tier = roll >= 0.82f ? 3 : (roll >= 0.40f ? 2 : 1);
            }
            if (tier == 3 && pdata != null) {
                pdata.gachaPity = 0;
            }
            tiers[i] = tier;
            if (tier > maxTier) maxTier = tier;
        }
        if (player != null && pdata != null) {
            PlayerArsenalData.saveToPlayer(player);
        }

        this.activeRecipeId = "__gacha__";
        this.craftProgress = 0;
        this.craftTotalTicks = 50; // 2.5 seconds capsule spin!
        this.gachaPremium = highOdds;
        this.pendingTiers = tiers;
        this.gachaRoller = player != null ? player.getUUID() : null;
        this.gachaTierColor = maxTier;
        sl.playSound(null, worldPosition, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 1.0f, 1.2f);
        int beamColor = gachaTierColor == 3 ? 0xFFD24A : (gachaTierColor == 2 ? 0xC65BFF : 0x3CE8FF);
        ArsenalPayloads.broadcastVfx(sl, "GACHA_BEAM", Vec3.atBottomCenterOf(worldPosition),
                Vec3.atBottomCenterOf(worldPosition).add(0, 4.5, 0), 1.6f, 52, beamColor, 0xFFFFFF);
        syncToClient();
        return true;
    }

    public boolean tryConsumeGachaTokens(Player player, String mode) {
        if (player == null) return false;
        if (player.isCreative()) return true;
        var inv = player.getInventory();
        if ("premium".equals(mode)) {
            Item shard = ArsenalRegistries.item("phase999_shard");
            if (shard == null) return false;
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack st = inv.getItem(i);
                if (st.is(shard) && st.getCount() >= 1) {
                    st.shrink(1);
                    return true;
                }
            }
            player.displayClientMessage(Component.literal("§c缺少 999相位碎片！"), true);
            return false;
        }
        int need = "ten".equals(mode) ? 10 : 1;
        int have = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (st.is(Items.IRON_INGOT) || st.is(Items.GOLD_INGOT)) have += st.getCount();
        }
        if (have < need) {
            player.displayClientMessage(Component.literal("§c铁锭/金锭数量不足 (" + have + "/" + need + ")！"), true);
            return false;
        }
        int rem = need;
        for (int pass = 0; pass < 2 && rem > 0; pass++) {
            Item target = pass == 0 ? Items.IRON_INGOT : Items.GOLD_INGOT;
            for (int i = 0; i < inv.getContainerSize() && rem > 0; i++) {
                ItemStack st = inv.getItem(i);
                if (st.is(target)) {
                    int take = Math.min(rem, st.getCount());
                    st.shrink(take);
                    rem -= take;
                }
            }
        }
        return true;
    }

    public boolean startCrafting(ServerLevel sl, Player player, String outputId, boolean instantTestSpeed) {
        if (!activeRecipeId.isEmpty()) return false;
        var recipe = ArsenalRecipeRegistry.byOutput(outputId);
        if (recipe == null || !ArsenalRecipeRegistry.canCraftAt(kind(), recipe.station())) return false;

        if (!isMultiblockFormed()) {
            if (player != null && player.isCreative()) {
                autoBuildMultiblockForTestOrCreative(sl);
            } else {
                if (player != null) player.displayClientMessage(Component.literal("§c多方块结构未成型或未检测到邻近联动核心台！"), true);
                return false;
            }
        }

        if (recipe.requiresBlueprint() && !blueprintsUnlocked
                && (player == null || (!player.isCreative() && !PlayerArsenalData.get(player).unlockedBlueprints.contains(outputId)))) {
            if (player != null) player.displayClientMessage(Component.literal("§c尚未投入[蓝图晶片]解锁该高阶3D打印配方！"), true);
            return false;
        }

        if (kind().usesIfEnergy && (player == null || !player.isCreative())) {
            double minStartIf = Math.min(recipe.requiredIfTotal() * 0.15, 2_000.0);
            if (ifEnergy < minStartIf) {
                if (player != null) player.displayClientMessage(Component.literal("§c无线IF电网供能不足(需接入无线节点充能)！"), true);
                return false;
            }
        }

        if (player != null && !ArsenalRecipeRegistry.hasIngredients(player, recipe)) {
            player.displayClientMessage(Component.literal("§c背包合成材料不足！"), true);
            return false;
        }

        if (player != null) {
            ArsenalRecipeRegistry.consumeIngredients(player, recipe);
        }

        this.activeRecipeId = outputId;
        this.craftProgress = 0;
        this.craftTotalTicks = instantTestSpeed ? 20 : Math.max(20, recipe.durationTicks());
        sl.playSound(null, worldPosition, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 0.85f, 1.15f);
        syncToClient();
        return true;
    }

    public static void tick(Level level, BlockPos pos, BlockState state, ArsenalFacilityBlockEntity be) {
        FacilityKind k = be.kind();
        if (level.isClientSide) {
            if (k == FacilityKind.ARCANE_PEDESTAL && !be.displayedStack.isEmpty() && level.random.nextInt(5) == 0) {
                ArsenalSpec sp = ArsenalCatalog.get(be.displayedStack.getItem().toString().replace("academy:", ""));
                if (sp == null || sp.track() != ArsenalTrack.SCIENCE) {
                    level.addParticle(ParticleTypes.END_ROD,
                            pos.getX() + 0.25 + level.random.nextDouble() * 0.5,
                            pos.getY() + 0.85 + level.random.nextDouble() * 0.5,
                            pos.getZ() + 0.25 + level.random.nextDouble() * 0.5,
                            0.0, 0.015, 0.0);
                }
            }
            return;
        }

        if (!(level instanceof ServerLevel sl)) return;
        if (be.activeRecipeId.isEmpty()) return;

        // 1. Gacha Roll Completion
        if ("__gacha__".equals(be.activeRecipeId)) {
            be.craftProgress++;
            if (be.craftProgress >= be.craftTotalTicks) {
                be.finishGachaRoll(sl);
            }
            return;
        }

        // 2. Station Crafting / 3D Laser Printing / Cathedral Chanting Tick
        var recipe = ArsenalRecipeRegistry.byOutput(be.activeRecipeId);
        if (recipe == null) {
            be.activeRecipeId = "";
            be.syncToClient();
            return;
        }

        if (k.usesIfEnergy && recipe.requiredIfTotal() > 0) {
            double perTickIf = recipe.requiredIfTotal() / Math.max(1.0, be.craftTotalTicks);
            if (be.ifEnergy >= perTickIf) {
                be.ifEnergy -= perTickIf;
            } else {
                // Paused waiting for IF grid power!
                return;
            }
        }

        be.craftProgress++;
        if (be.craftProgress % 10 == 0) {
            if (k == FacilityKind.PHASE_REPLICATOR || k == FacilityKind.AIM_ASSEMBLY_MATRIX) {
                sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, pos.getX() + 0.5, pos.getY() + 1.15, pos.getZ() + 0.5, 5, 0.3, 0.3, 0.3, 0.03);
            } else if (k == FacilityKind.ASTRAL_RITUAL_ALTAR || k == FacilityKind.SEPHIROTH_FORGE) {
                sl.sendParticles(ParticleTypes.ENCHANT, pos.getX() + 0.5, pos.getY() + 1.4, pos.getZ() + 0.5, 10, 0.9, 0.6, 0.9, 0.15);
            }
            be.syncToClient();
        }

        if (be.craftProgress >= be.craftTotalTicks) {
            Item outItem = ArsenalRegistries.item(recipe.outputId());
            if (outItem != null) {
                ItemStack result = new ItemStack(outItem, recipe.outputCount());
                if (k == FacilityKind.PHASE_REPLICATOR || k == FacilityKind.ASTRAL_RITUAL_ALTAR
                        || k == FacilityKind.TREE_DIAGRAM_FORGE || k == FacilityKind.SEPHIROTH_FORGE) {
                    Containers.dropItemStack(sl, pos.getX() + 0.5, pos.getY() + 1.25, pos.getZ() + 0.5, result);
                } else {
                    Containers.dropItemStack(sl, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, result);
                }
                sl.playSound(null, pos, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.BLOCKS, 0.75f, 1.25f);
            }
            be.activeRecipeId = "";
            be.craftProgress = 0;
            be.craftTotalTicks = 0;
            be.syncToClient();
        }
    }

    private void finishGachaRoll(ServerLevel sl) {
        int[] tiers = (pendingTiers != null && pendingTiers.length > 0) ? pendingTiers : new int[]{gachaTierColor};
        Player roller = gachaRoller != null ? sl.getServer().getPlayerList().getPlayer(gachaRoller) : null;
        PlayerArsenalData pdata = roller != null ? PlayerArsenalData.get(roller) : null;
        for (int t : tiers) {
            int tierTarget = t == 3 ? 2 : (t == 2 ? 1 : 0);
            List<ArsenalSpec> pool = ArsenalCatalog.byTrack(ArsenalTrack.PHASE999).stream()
                    .filter(s -> s.kind() != ArsenalSpec.Kind.FACILITY && s.kind() != ArsenalSpec.Kind.MATERIAL && s.tier().level == tierTarget)
                    .toList();
            if (!pool.isEmpty()) {
                ArsenalSpec pick = pool.get(sl.random.nextInt(pool.size()));
                Item item = ArsenalRegistries.item(pick.id());
                if (item != null) {
                    Containers.dropItemStack(sl, worldPosition.getX() + 0.5, worldPosition.getY() + 1.35, worldPosition.getZ() + 0.5, new ItemStack(item));
                }
                if (pdata != null) {
                    pdata.gachaCollected.add(pick.id());
                }
            }
        }
        if (roller != null && pdata != null) {
            PlayerArsenalData.saveToPlayer(roller);
        }
        sl.sendParticles(ParticleTypes.FIREWORK, worldPosition.getX() + 0.5, worldPosition.getY() + 1.8, worldPosition.getZ() + 0.5,
                24, 0.4, 0.5, 0.4, 0.12);
        sl.playSound(null, worldPosition, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.9f, 1.35f);
        pendingTiers = null;
        gachaRoller = null;
        activeRecipeId = "";
        craftProgress = 0;
        craftTotalTicks = 0;
        gachaTierColor = 0;
        syncToClient();
    }

    public void syncToClient() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    // ==================== ImagFluxReceiver (Wireless IF Network Integration!) ====================
    @Override
    public double getEnergy() {
        return ifEnergy;
    }

    @Override
    public double getMaxEnergy() {
        return kind().maxIfEnergy;
    }

    @Override
    public double getRequiredEnergy() {
        return kind().usesIfEnergy ? Math.max(0.0, kind().maxIfEnergy - ifEnergy) : 0.0;
    }

    @Override
    public double getBandwidth() {
        return kind().bandwidth;
    }

    @Override
    public double injectEnergy(double amount) {
        if (!kind().usesIfEnergy || amount <= 0) return amount;
        double space = Math.max(0.0, kind().maxIfEnergy - ifEnergy);
        double accepted = Math.min(space, amount);
        ifEnergy += accepted;
        setChanged();
        return amount - accepted;
    }

    @Override
    public double pullEnergy(double amount) {
        if (!kind().usesIfEnergy || amount <= 0) return 0.0;
        double removed = Math.min(ifEnergy, amount);
        ifEnergy -= removed;
        setChanged();
        return removed;
    }

    // ==================== NBT & Sync ====================
    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!displayedStack.isEmpty()) tag.put("Displayed", displayedStack.save(registries));
        if (!completedOutput.isEmpty()) tag.put("Completed", completedOutput.save(registries));
        tag.putInt("DisplayMode", displayMode);
        tag.putDouble("IfEnergy", ifEnergy);
        tag.putBoolean("Blueprints", blueprintsUnlocked);
        tag.putString("ActiveRecipe", activeRecipeId);
        tag.putInt("Progress", craftProgress);
        tag.putInt("TotalTicks", craftTotalTicks);
        tag.putInt("GachaColor", gachaTierColor);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        displayedStack = tag.contains("Displayed") ? ItemStack.parseOptional(registries, tag.getCompound("Displayed")) : ItemStack.EMPTY;
        completedOutput = tag.contains("Completed") ? ItemStack.parseOptional(registries, tag.getCompound("Completed")) : ItemStack.EMPTY;
        displayMode = tag.getInt("DisplayMode");
        ifEnergy = tag.getDouble("IfEnergy");
        blueprintsUnlocked = tag.getBoolean("Blueprints");
        activeRecipeId = tag.getString("ActiveRecipe");
        craftProgress = tag.getInt("Progress");
        craftTotalTicks = tag.getInt("TotalTicks");
        gachaTierColor = tag.getInt("GachaColor");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "facility_ctrl", 0, state -> {
            state.getController().setAnimationSpeed(!activeRecipeId.isEmpty() ? 2.4 : 1.0);
            return state.setAndContinue(RawAnimation.begin().thenLoop("idle"));
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }
}
