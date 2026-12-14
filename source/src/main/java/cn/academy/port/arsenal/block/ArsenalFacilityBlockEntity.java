package cn.academy.port.arsenal.block;

import cn.academy.port.arsenal.ArsenalCatalog;
import cn.academy.port.arsenal.ArsenalPayloads;
import cn.academy.port.arsenal.ArsenalRegistries;
import cn.academy.port.arsenal.ArsenalSounds;
import cn.academy.port.arsenal.ArsenalSpec;
import cn.academy.port.arsenal.ArsenalTier;
import cn.academy.port.arsenal.ArsenalTrack;
import cn.academy.port.arsenal.PlayerArsenalData;
import cn.academy.port.arsenal.crafting.ArsenalRecipeRegistry;
import cn.academy.port.machine.ImagFluxReceiver;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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
 * - Tick-accurate multi-stage mechanical, ritual, multiblock lock-in, and rarity-differentiated Gacha audio choreography.
 */
public class ArsenalFacilityBlockEntity extends BlockEntity implements GeoBlockEntity, ImagFluxReceiver {
    private static final double[][] ASTRAL_SPIRES = {
            {-1.22, 2.85, -1.22}, {-1.22, 2.85, 2.22}, {2.22, 2.85, -1.22}, {2.22, 2.85, 2.22}
    };
    private static final float[] SACRED_SCALE = {0.92f, 1.03f, 1.15f, 1.29f, 1.38f, 1.54f};

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

    private ItemStack displayedStack = ItemStack.EMPTY;
    private ItemStack completedOutput = ItemStack.EMPTY;
    private int displayMode = 0;

    private double ifEnergy = 0.0;
    private boolean blueprintsUnlocked = false;
    private String activeRecipeId = "";
    private int craftProgress = 0;
    private int craftTotalTicks = 0;
    private int gachaTierColor = 0; // 0: none, 1: black/cyan (MK-0), 2: purple (MK-I), 3: gold (MK-II)
    private boolean gachaPremium = false;
    private int[] pendingTiers = null;
    private UUID gachaRoller = null;

    // Transient server-side multi-stage audio choreography state (zero NBT breakage!)
    private boolean mbStateInitialized = false;
    private boolean lastKnownMbFormed = false;
    private int mbFormationAnimTick = -1;
    private int blueprintDecodeTick = -1;
    private boolean powerStalled = false;
    private int gachaPostCascadeTick = -1;
    private int gachaPostCascadeTier = 1;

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

    public void playDisplayModeCycleSound(ServerLevel sl) {
        float pitch = 1.12f + this.displayMode * 0.14f;
        if (kind() == FacilityKind.HOLOGRAPHIC_DISPLAY) {
            ArsenalSounds.playBlockPos(sl, worldPosition, ArsenalSounds.FACILITY_SCI_LASER_STEP, 0.62f, pitch);
        } else {
            ArsenalSounds.playBlockPos(sl, worldPosition, ArsenalSounds.FACILITY_MAG_CHANT_PULSE, 0.64f, pitch);
        }
    }

    public void triggerBlueprintDecodeSequence(ServerLevel sl) {
        this.blueprintDecodeTick = 0;
        ArsenalSounds.playBlockPos(sl, worldPosition, ArsenalSounds.FACILITY_SCI_BOOT, 0.88f, 1.26f);
    }

    public void triggerMultiblockFormationSequence(ServerLevel sl) {
        FacilityKind k = kind();
        boolean apex9x9 = (k == FacilityKind.TREE_DIAGRAM_FORGE || k == FacilityKind.SEPHIROTH_FORGE);
        this.mbFormationAnimTick = 0;
        ArsenalSounds.playBlockPos(sl, worldPosition, ArsenalSounds.FACILITY_MULTIBLOCK_LOCK,
                1.05f, apex9x9 ? 0.86f : 0.98f);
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

    private static boolean requiresMultiblockStructure(FacilityKind k) {
        return k == FacilityKind.PHASE_REPLICATOR
                || k == FacilityKind.ASTRAL_RITUAL_ALTAR
                || k == FacilityKind.TREE_DIAGRAM_FORGE
                || k == FacilityKind.SEPHIROTH_FORGE;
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
        this.mbStateInitialized = true;
        this.lastKnownMbFormed = isMultiblockFormed();
        triggerMultiblockFormationSequence(sl);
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

        // Stage 1 (t=0): Coin / 999 Phase Shard slot clink-drop + spring-ratchet mechanical lever crank!
        ArsenalSounds.playBlockPos(sl, worldPosition, ArsenalSounds.GACHA_COIN_LEVER,
                1.02f, highOdds ? 1.10f : 1.00f);
        if (highOdds || n >= 10) {
            ArsenalSounds.playBlockAt(sl, Vec3.atCenterOf(worldPosition).add(0, 0.75, 0),
                    ArsenalSounds.BABYLON_GATE_CHIME, 0.70f, highOdds ? 1.38f : 1.22f);
        }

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
        this.powerStalled = false;
        emitCraftingStartSound(sl, kind());
        syncToClient();
        return true;
    }

    /** Stage 1 (t=0): Track- and station-differentiated mechanical clamp / sacred ritual seal ignition! */
    private void emitCraftingStartSound(ServerLevel sl, FacilityKind k) {
        Vec3 base = Vec3.atBottomCenterOf(worldPosition);
        switch (k) {
            case AIM_ASSEMBLY_MATRIX ->
                    ArsenalSounds.playBlockPos(sl, worldPosition, ArsenalSounds.FACILITY_SCI_BOOT, 0.88f, 1.14f);
            case PHASE_REPLICATOR -> {
                ArsenalSounds.playBlockPos(sl, worldPosition, ArsenalSounds.FACILITY_SCI_BOOT, 0.96f, 1.00f);
                ArsenalSounds.playBlockAt(sl, base.add(0, 2.1, 0), ArsenalSounds.ZEROONE_ZEA_MATRIX, 0.58f, 1.28f);
            }
            case SINGULARITY_COMPRESSOR -> {
                ArsenalSounds.playBlockPos(sl, worldPosition, ArsenalSounds.FACILITY_SCI_BOOT, 0.95f, 0.86f);
                ArsenalSounds.playBlockAt(sl, base.add(0, 1.2, 0), ArsenalSounds.SPATIAL_CHRONOS_PULSE, 0.64f, 1.18f);
            }
            case TREE_DIAGRAM_FORGE -> {
                ArsenalSounds.playBlockPos(sl, worldPosition, ArsenalSounds.FACILITY_MULTIBLOCK_LOCK, 0.92f, 1.10f);
                ArsenalSounds.playBlockAt(sl, base.add(0, 3.2, 0), ArsenalSounds.FACILITY_SCI_BOOT, 1.00f, 0.92f);
            }
            case RUNE_SCRIBE_DESK ->
                    ArsenalSounds.playBlockPos(sl, worldPosition, ArsenalSounds.FACILITY_MAG_BOOT, 0.85f, 1.22f);
            case ALCHEMY_ASTROLABE ->
                    ArsenalSounds.playBlockPos(sl, worldPosition, ArsenalSounds.FACILITY_MAG_BOOT, 0.90f, 1.06f);
            case ASTRAL_RITUAL_ALTAR -> {
                ArsenalSounds.playBlockPos(sl, worldPosition, ArsenalSounds.FACILITY_MAG_BOOT, 0.98f, 0.96f);
                ArsenalSounds.playBlockAt(sl, base.add(0, 2.4, 0), ArsenalSounds.BABYLON_GATE_CHIME, 0.68f, 0.94f);
            }
            case ARCANA_CRUCIBLE -> {
                ArsenalSounds.playBlockPos(sl, worldPosition, ArsenalSounds.FACILITY_MAG_BOOT, 0.95f, 0.86f);
                ArsenalSounds.playBlockAt(sl, base.add(0, 1.3, 0), ArsenalSounds.EXCALIBUR_TORRENT, 0.48f, 1.45f);
            }
            case SEPHIROTH_FORGE -> {
                ArsenalSounds.playBlockPos(sl, worldPosition, ArsenalSounds.FACILITY_MULTIBLOCK_LOCK, 0.92f, 0.96f);
                ArsenalSounds.playBlockAt(sl, base.add(0, 3.5, 0), ArsenalSounds.FACILITY_MAG_BOOT, 1.05f, 0.88f);
            }
            default ->
                    ArsenalSounds.playBlockPos(sl, worldPosition, ArsenalSounds.FACILITY_SCI_BOOT, 0.85f, 1.05f);
        }
    }

    /** Stage 2 & Stage 3: Rhythmic mid-craft mechanical/ritual cadence + -12t pre-climax convergence! */
    private void emitCraftingProgressAudio(ServerLevel sl, BlockPos pos, FacilityKind k) {
        if (craftTotalTicks <= 0) return;
        float frac = Math.clamp(craftProgress / (float) craftTotalTicks, 0.0f, 1.0f);
        Vec3 base = Vec3.atBottomCenterOf(pos);

        // Pre-climax convergence cue 12 ticks (0.6s) before item materialization on medium/long crafts
        if (craftTotalTicks >= 60 && craftProgress == craftTotalTicks - 12) {
            if (k.track == ArsenalTrack.SCIENCE) {
                ArsenalSounds.playBlockAt(sl, base.add(0, 1.6, 0), ArsenalSounds.ZEROONE_ZEA_MATRIX, 0.72f, 1.38f);
            } else {
                ArsenalSounds.playBlockAt(sl, base.add(0, 1.8, 0), ArsenalSounds.BABYLON_GATE_CHIME, 0.76f, 1.32f);
            }
            return;
        }

        int cadence = craftTotalTicks <= 60 ? 12
                : (craftTotalTicks <= 220 ? 20
                : (craftTotalTicks <= 700 ? 30 : 40));
        if (craftProgress <= 2 || craftProgress >= craftTotalTicks - 6 || (craftProgress % cadence) != 0) {
            return;
        }
        int stepIdx = craftProgress / cadence;

        switch (k) {
            case AIM_ASSEMBLY_MATRIX ->
                    ArsenalSounds.playBlockAt(sl, base.add(0, 1.05, 0), ArsenalSounds.FACILITY_SCI_LASER_STEP,
                            0.54f, 1.10f + 0.24f * frac + ((stepIdx & 1) * 0.06f));
            case PHASE_REPLICATOR -> {
                // Emitted right at the rising 4-arm holographic 3D-print slice plane (Y + 1.05 .. 2.20)!
                Vec3 sliceAt = base.add(0, 1.05 + 1.15 * frac, 0);
                ArsenalSounds.playBlockAt(sl, sliceAt, ArsenalSounds.FACILITY_SCI_LASER_STEP,
                        0.62f, 0.94f + 0.36f * frac);
            }
            case SINGULARITY_COMPRESSOR -> {
                ArsenalSounds.playBlockAt(sl, base.add(0, 1.15, 0), ArsenalSounds.FACILITY_SCI_LASER_STEP,
                        0.58f, 0.76f + 0.28f * frac);
                if ((stepIdx & 1) == 0) {
                    ArsenalSounds.playBlockAt(sl, base.add(0, 1.15, 0), ArsenalSounds.SPATIAL_CHRONOS_PULSE,
                            0.44f, 0.94f + 0.34f * frac);
                }
            }
            case TREE_DIAGRAM_FORGE -> {
                ArsenalSounds.playBlockAt(sl, base.add(0, 3.20, 0), ArsenalSounds.FACILITY_SCI_LASER_STEP,
                        0.60f, 0.90f + 0.38f * frac);
                if (stepIdx % 3 == 0) {
                    ArsenalSounds.playBlockAt(sl, base.add(0, 3.20, 0), ArsenalSounds.ZEROONE_ZEA_MATRIX,
                            0.48f, 1.06f + 0.26f * frac);
                }
            }
            case RUNE_SCRIBE_DESK, ALCHEMY_ASTROLABE -> {
                float scalePitch = SACRED_SCALE[stepIdx % SACRED_SCALE.length];
                ArsenalSounds.playBlockAt(sl, base.add(0, 1.05, 0), ArsenalSounds.FACILITY_MAG_CHANT_PULSE,
                        0.55f, scalePitch);
            }
            case ASTRAL_RITUAL_ALTAR -> {
                // Orbits spatially around the 4 Gothic amethyst cathedral spires, converging toward the apex!
                double[] sp = ASTRAL_SPIRES[stepIdx % ASTRAL_SPIRES.length];
                double shrink = 1.0 - 0.65 * frac;
                Vec3 spirePos = new Vec3(pos.getX() + 0.5 + (sp[0] - 0.5) * shrink,
                        pos.getY() + 1.45 + 1.25 * frac,
                        pos.getZ() + 0.5 + (sp[2] - 0.5) * shrink);
                ArsenalSounds.playBlockAt(sl, spirePos, ArsenalSounds.FACILITY_MAG_CHANT_PULSE,
                        0.64f, 0.92f + 0.34f * frac);
            }
            case ARCANA_CRUCIBLE, SEPHIROTH_FORGE -> {
                double yOff = (k == FacilityKind.SEPHIROTH_FORGE) ? 3.55 : 1.35;
                ArsenalSounds.playBlockAt(sl, base.add(0, yOff, 0), ArsenalSounds.FACILITY_MAG_CHANT_PULSE,
                        0.62f, 0.86f + 0.48f * frac);
                if (stepIdx % 3 == 0) {
                    ArsenalSounds.playBlockAt(sl, base.add(0, yOff, 0), ArsenalSounds.BABYLON_GATE_CHIME,
                            0.46f, 0.95f + 0.35f * frac);
                }
            }
            default -> {}
        }
    }

    /** Stage 4: Track- & tier-differentiated fabrication completion fanfare! */
    private void emitCraftingCompleteSound(ServerLevel sl, BlockPos pos, FacilityKind k) {
        Vec3 base = Vec3.atBottomCenterOf(pos);
        if (k.track == ArsenalTrack.SCIENCE) {
            ArsenalSounds.playBlockPos(sl, pos, ArsenalSounds.FACILITY_SCI_COMPLETE, 0.96f,
                    k.tier == ArsenalTier.MK_IV ? 0.96f : 1.04f);
            if (k.tier == ArsenalTier.MK_IV) {
                ArsenalSounds.playBlockAt(sl, base.add(0, 2.2, 0), ArsenalSounds.SPATIAL_CHRONOS_PULSE, 0.68f, 1.24f);
                ArsenalPayloads.broadcastVfx(sl, "SONIC_RING", base.add(0, 1.5, 0), base.add(0, 1.5, 0),
                        3.6f, 20, 0x48E4FF, 0xFFFFFF);
            }
        } else {
            ArsenalSounds.playBlockPos(sl, pos, ArsenalSounds.FACILITY_MAG_COMPLETE, 0.98f,
                    k.tier == ArsenalTier.MK_IV ? 0.95f : 1.02f);
            if (k.tier == ArsenalTier.MK_IV) {
                ArsenalSounds.playBlockAt(sl, base.add(0, 2.4, 0), ArsenalSounds.EXCALIBUR_TORRENT, 0.62f, 1.28f);
                ArsenalPayloads.broadcastVfx(sl, "RUNE_CIRCLE", base.add(0, 1.2, 0), base.add(0, 1.2, 0),
                        3.8f, 24, 0xFFE066, 0x8AE0FF);
            }
        }
    }

    /** Ticks non-blocking multiblock lock-in, blueprint decryption, survival multiblock detection, and 10-pull chime cascades. */
    private void tickAuxiliaryAudioSequences(ServerLevel sl, BlockPos pos, FacilityKind k) {
        Vec3 base = Vec3.atBottomCenterOf(pos);

        // A. Survival Multiblock Completion / Break Edge Detector (polled every 15 ticks, silent on initial chunk load)
        if (requiresMultiblockStructure(k)) {
            if (!mbStateInitialized) {
                lastKnownMbFormed = isMultiblockFormed();
                mbStateInitialized = true;
            } else if (((sl.getGameTime() + pos.asLong()) % 15L) == 0L) {
                boolean nowFormed = isMultiblockFormed();
                if (!lastKnownMbFormed && nowFormed) {
                    lastKnownMbFormed = true;
                    triggerMultiblockFormationSequence(sl);
                    syncToClient();
                } else if (lastKnownMbFormed && !nowFormed) {
                    lastKnownMbFormed = false;
                    if (k.track == ArsenalTrack.SCIENCE) {
                        ArsenalSounds.playBlockPos(sl, pos, ArsenalSounds.ZEROONE_DEHENSHIN, 0.65f, 0.92f);
                    } else {
                        ArsenalSounds.playBlockPos(sl, pos, ArsenalSounds.FACILITY_MAG_CHANT_PULSE, 0.58f, 0.68f);
                    }
                    syncToClient();
                }
            }
        }

        // B. 3-Stage Multiblock Lock & Partner Conduit Handshake (t=0 -> t=5 -> t=11)
        if (mbFormationAnimTick >= 0) {
            mbFormationAnimTick++;
            boolean apex = (k == FacilityKind.TREE_DIAGRAM_FORGE || k == FacilityKind.SEPHIROTH_FORGE);
            float vfxRadius = apex ? 4.6f : 2.8f;
            if (mbFormationAnimTick == 5) {
                if (k.track == ArsenalTrack.SCIENCE) {
                    ArsenalSounds.playBlockPos(sl, pos, ArsenalSounds.FACILITY_SCI_BOOT, 0.90f, 1.12f);
                    ArsenalPayloads.broadcastVfx(sl, "HEX_DOME", base, base.add(0, 2.6, 0), vfxRadius, 24, 0x3CE8FF, 0xA8FAFF);
                } else {
                    ArsenalSounds.playBlockPos(sl, pos, ArsenalSounds.FACILITY_MAG_BOOT, 0.92f, 1.08f);
                    ArsenalPayloads.broadcastVfx(sl, "RUNE_CIRCLE_GROUND", base.add(0, 0.08, 0), base.add(0, 0.5, 0),
                            vfxRadius, 28, 0xFFD858, 0xFFF2B2);
                }
            } else if (mbFormationAnimTick >= 11) {
                if (apex) {
                    BlockPos partner = getLinkedPartnerPos();
                    Vec3 linkMid = partner != null
                            ? base.add(0, 1.5, 0).lerp(Vec3.atCenterOf(partner).add(0, 1.2, 0), 0.5)
                            : base.add(0, 2.8, 0);
                    if (k == FacilityKind.TREE_DIAGRAM_FORGE) {
                        ArsenalSounds.playBlockAt(sl, linkMid, ArsenalSounds.ZEROONE_ZEA_MATRIX, 0.88f, 1.18f);
                    } else {
                        ArsenalSounds.playBlockAt(sl, linkMid, ArsenalSounds.BABYLON_GATE_CHIME, 0.90f, 1.16f);
                    }
                } else {
                    ArsenalSounds.playBlockPos(sl, pos, k.track == ArsenalTrack.SCIENCE
                            ? ArsenalSounds.FACILITY_SCI_COMPLETE : ArsenalSounds.FACILITY_MAG_COMPLETE, 0.68f, 1.24f);
                }
                mbFormationAnimTick = -1;
            }
        }

        // C. 3-Stage Blueprint Chip Decryption Sequence (t=0 -> t=4 -> t=8)
        if (blueprintDecodeTick >= 0) {
            blueprintDecodeTick++;
            if (blueprintDecodeTick == 4) {
                ArsenalSounds.playBlockPos(sl, pos, ArsenalSounds.FACILITY_SCI_LASER_STEP, 0.76f, 1.52f);
            } else if (blueprintDecodeTick >= 8) {
                ArsenalSounds.playBlockPos(sl, pos, ArsenalSounds.FACILITY_SCI_COMPLETE, 0.88f, 1.18f);
                ArsenalPayloads.broadcastVfx(sl, "SONIC_RING", base.add(0, 1.2, 0), base.add(0, 1.2, 0),
                        2.4f, 16, 0x3CE8FF, 0xFFFFFF);
                blueprintDecodeTick = -1;
            }
        }

        // D. Non-blocking 10-Pull Multi-Capsule Chute Celebration Cascade (+2, +4, +6, +8 ticks)
        if (gachaPostCascadeTick >= 0) {
            gachaPostCascadeTick++;
            if (gachaPostCascadeTick == 2 || gachaPostCascadeTick == 4 || gachaPostCascadeTick == 6 || gachaPostCascadeTick == 8) {
                int step = gachaPostCascadeTick / 2;
                ArsenalSounds.playBlockAt(sl, base.add(0, 1.1, 0), ArsenalSounds.GACHA_CAPSULE_SPIN,
                        0.62f, 1.15f + step * 0.10f);
                if (gachaPostCascadeTier >= 3 && step == 4) {
                    ArsenalSounds.playBlockAt(sl, base.add(0, 1.5, 0), ArsenalSounds.BABYLON_GATE_CHIME, 0.72f, 1.48f);
                }
            }
            if (gachaPostCascadeTick >= 9) {
                gachaPostCascadeTick = -1;
            }
        }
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
        be.tickAuxiliaryAudioSequences(sl, pos, k);

        if (be.activeRecipeId.isEmpty()) return;

        // 1. Phase-999 Gacha Roll Multi-Stage Wheel Spin -> Suspense Tease -> Reveal!
        if ("__gacha__".equals(be.activeRecipeId)) {
            be.craftProgress++;
            Vec3 domePos = Vec3.atBottomCenterOf(pos).add(0, 1.2, 0);
            // Decelerating capsule wheel ticks across t = 5, 9, 13, 18, 24, 31, 39
            float spinPitch = switch (be.craftProgress) {
                case 5 -> 0.90f;
                case 9 -> 0.96f;
                case 13 -> 1.03f;
                case 18 -> 1.10f;
                case 24 -> 1.18f;
                case 31 -> 1.27f;
                case 39 -> 1.38f;
                default -> -1.0f;
            };
            if (spinPitch > 0.0f) {
                ArsenalSounds.playBlockAt(sl, domePos, ArsenalSounds.GACHA_CAPSULE_SPIN, 0.74f, spinPitch);
            } else if (be.craftProgress == 45) {
                // Pre-reveal rarity aura suspense tease (0.25s before capsule pops out!)
                if (be.gachaTierColor >= 3) {
                    ArsenalSounds.playBlockAt(sl, domePos, ArsenalSounds.BABYLON_GATE_CHIME, 0.92f, 1.44f);
                    ArsenalPayloads.broadcastVfx(sl, "SONIC_RING", domePos, domePos, 2.2f, 12, 0xFFD24A, 0xFFFFFF);
                } else if (be.gachaTierColor == 2) {
                    ArsenalSounds.playBlockAt(sl, domePos, ArsenalSounds.ZEROONE_ZEA_MATRIX, 0.78f, 1.30f);
                } else {
                    ArsenalSounds.playBlockAt(sl, domePos, ArsenalSounds.FACILITY_SCI_LASER_STEP, 0.65f, 1.36f);
                }
            }
            if (be.craftProgress >= be.craftTotalTicks) {
                be.finishGachaRoll(sl);
            }
            return;
        }

        // 2. Station Crafting / 3D Laser Printing / Cathedral Chanting Tick
        var recipe = ArsenalRecipeRegistry.byOutput(be.activeRecipeId);
        if (recipe == null) {
            be.activeRecipeId = "";
            be.powerStalled = false;
            be.syncToClient();
            return;
        }

        if (k.usesIfEnergy && recipe.requiredIfTotal() > 0) {
            double perTickIf = recipe.requiredIfTotal() / Math.max(1.0, be.craftTotalTicks);
            if (be.ifEnergy >= perTickIf) {
                be.ifEnergy -= perTickIf;
                if (be.powerStalled) {
                    be.powerStalled = false;
                    ArsenalSounds.playBlockPos(sl, pos, ArsenalSounds.FACILITY_SCI_BOOT, 0.60f, 1.28f);
                }
            } else {
                // Paused waiting for IF grid power — play single-edge stall warning without spamming!
                if (!be.powerStalled) {
                    be.powerStalled = true;
                    ArsenalSounds.playBlockPos(sl, pos, ArsenalSounds.ZEROONE_DEHENSHIN, 0.56f, 1.32f);
                }
                return;
            }
        }

        be.craftProgress++;
        be.emitCraftingProgressAudio(sl, pos, k);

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
                be.emitCraftingCompleteSound(sl, pos, k);
            }
            be.activeRecipeId = "";
            be.craftProgress = 0;
            be.craftTotalTicks = 0;
            be.powerStalled = false;
            be.syncToClient();
        }
    }

    private void finishGachaRoll(ServerLevel sl) {
        int[] tiers = (pendingTiers != null && pendingTiers.length > 0) ? pendingTiers : new int[]{gachaTierColor};
        int maxTier = Math.max(1, gachaTierColor);
        Player roller = gachaRoller != null ? sl.getServer().getPlayerList().getPlayer(gachaRoller) : null;
        PlayerArsenalData pdata = roller != null ? PlayerArsenalData.get(roller) : null;
        for (int t : tiers) {
            if (t > maxTier) maxTier = t;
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

        Vec3 chutePos = Vec3.atBottomCenterOf(worldPosition).add(0, 1.35, 0);
        if (maxTier >= 3) {
            // GOLD / PITY JACKPOT (MK-II Curio)!
            ArsenalSounds.playBlockAt(sl, chutePos, ArsenalSounds.GACHA_REVEAL_JACKPOT, 1.15f, 1.00f);
            ArsenalSounds.playBlockAt(sl, chutePos.add(0, 0.5, 0), ArsenalSounds.BABYLON_GATE_CHIME, 0.85f, 1.12f);
            ArsenalPayloads.broadcastVfx(sl, "SHOCKWAVE_RING", chutePos, chutePos.add(0, 0.4, 0), 3.4f, 22, 0xFFD24A, 0xFFF6B8);
            sl.sendParticles(ParticleTypes.FIREWORK, chutePos.x, chutePos.y + 0.45, chutePos.z, 36, 0.5, 0.6, 0.5, 0.14);
        } else if (maxTier == 2) {
            // PURPLE (MK-I Curio)!
            ArsenalSounds.playBlockAt(sl, chutePos, ArsenalSounds.GACHA_REVEAL_STANDARD, 1.02f, 1.18f);
            ArsenalSounds.playBlockAt(sl, chutePos, ArsenalSounds.SPATIAL_CHRONOS_PULSE, 0.58f, 1.36f);
            ArsenalPayloads.broadcastVfx(sl, "SONIC_RING", chutePos, chutePos, 2.5f, 18, 0xC65BFF, 0x8CE8FF);
            sl.sendParticles(ParticleTypes.FIREWORK, chutePos.x, chutePos.y + 0.45, chutePos.z, 22, 0.4, 0.5, 0.4, 0.11);
        } else {
            // CYAN / BLUE (MK-0 Curio)
            ArsenalSounds.playBlockAt(sl, chutePos, ArsenalSounds.GACHA_REVEAL_STANDARD, 0.92f, 1.00f);
            sl.sendParticles(ParticleTypes.FIREWORK, chutePos.x, chutePos.y + 0.45, chutePos.z, 14, 0.35, 0.4, 0.35, 0.08);
        }

        if (tiers.length > 1) {
            this.gachaPostCascadeTick = 0;
            this.gachaPostCascadeTier = maxTier;
        }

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
