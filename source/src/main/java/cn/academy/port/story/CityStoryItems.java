package cn.academy.port.story;

import cn.academy.port.AbilityStorage;
import cn.academy.port.AcademyNetwork;
import cn.academy.port.api.AbilityCalculationEvent;
import cn.academy.port.api.ExternalShieldHooks;
import cn.academy.port.api.SkillPerformEvent;
import cn.academy.port.core.AbilityProgress;
import cn.academy.port.fleet.CoilMagazineItem;
import cn.academy.port.fleet.GunItem;
import cn.academy.port.fleet.InteractionLab;
import cn.academy.port.highpower.HighPowerCombat;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Full Phase 1 + Phase 2 practical story items (key + combat utility) and 3D story_beacon trigger block.
 */
@EventBusSubscriber(modid = "academy")
public final class CityStoryItems {
    public static final String STUDENT_ID_LEVEL_TAG = "story_id_level";
    public static final String RESERVE_SHIELD_KEY = "academy:story_reserve_shield";
    public static final int STUDENT_ID_MAX_LEVEL = 5;
    public static final int CALIBRATOR_COOLDOWN_TICKS = 900; // 45s
    private static final int CALIBRATOR_BARRIER_TICKS = 200; // 10s
    private static final int PULSE_DURATION_TICKS = 300; // 15s
    private static final double PULSE_SCAN_RADIUS = 64.0;
    private static final int MECH_DROP_COOLDOWN_TICKS = 1200; // 60s
    private static final int PHASE_KEY_COOLDOWN_TICKS = 60; // 3s

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks("academy");
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems("academy");

    public static final DeferredBlock<Block> STORY_BEACON = BLOCKS.register("story_beacon",
            () -> new StoryBeaconBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_CYAN)
                    .strength(3.0f, 12.0f)
                    .lightLevel(state -> 12)
                    .noOcclusion()
                    .sound(SoundType.METAL)));

    public static final DeferredItem<BlockItem> STORY_BEACON_ITEM = ITEMS.register("story_beacon",
            () -> new BlockItem(STORY_BEACON.get(), new Item.Properties()));

    // Phase 1 items (5)
    public static final DeferredItem<Item> STUDENT_ID = ITEMS.register("student_id",
            () -> new StudentIdItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> AIM_BOOST_CHIP = ITEMS.register("aim_boost_chip",
            () -> new AimBoostChipItem(new Item.Properties().stacksTo(16)));
    public static final DeferredItem<Item> PULSE_TRACKER = ITEMS.register("pulse_tracker",
            () -> new PulseTrackerItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> HOUND_SUPPLY_CASE = ITEMS.register("hound_supply_case",
            () -> new HoundSupplyCaseItem(new Item.Properties().stacksTo(4)));
    public static final DeferredItem<Item> CALIBRATOR_CORE = ITEMS.register("calibrator_core",
            () -> new CalibratorCoreItem(new Item.Properties().stacksTo(1)));

    // Phase 2 items (4)
    public static final DeferredItem<Item> MECH_DROP_BEACON = ITEMS.register("mech_drop_beacon",
            () -> new MechDropBeaconItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> TITAN_CORE = ITEMS.register("titan_core",
            () -> new TitanCoreItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> ALEISTER_PHASE_KEY = ITEMS.register("aleister_phase_key",
            () -> new AleisterPhaseKeyItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> MAGIC_GOD_CREST = ITEMS.register("magic_god_crest",
            () -> new MagicGodCrestItem(new Item.Properties().stacksTo(1)));

    private record EmergencyBarrier(double remaining, long expiresAt) {}

    private static final Map<UUID, Long> CALIBRATOR_COOLDOWN_UNTIL = new ConcurrentHashMap<>();
    private static final Map<UUID, EmergencyBarrier> CALIBRATOR_BARRIER = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> PULSE_LOCK_UNTIL = new ConcurrentHashMap<>();
    private static final Map<UUID, Double> PASSIVE_RESERVE_SHIELD = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> PHASE_KEY_INDEX = new ConcurrentHashMap<>();
    private static boolean shieldHookRegistered;

    private CityStoryItems() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        bus.addListener(CityStoryItems::creative);
        if (!shieldHookRegistered) {
            shieldHookRegistered = true;
            ExternalShieldHooks.register(CityStoryItems::handleExternalStoryShields);
        }
    }

    private static void creative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(STORY_BEACON_ITEM);
            for (int lv = 1; lv <= STUDENT_ID_MAX_LEVEL; lv++) {
                event.accept(createStudentId(lv));
            }
            event.accept(AIM_BOOST_CHIP);
            event.accept(PULSE_TRACKER);
            event.accept(HOUND_SUPPLY_CASE);
            event.accept(CALIBRATOR_CORE);
            event.accept(MECH_DROP_BEACON);
            event.accept(TITAN_CORE);
            event.accept(ALEISTER_PHASE_KEY);
            event.accept(MAGIC_GOD_CREST);
        }
    }

    public static ItemStack createStudentId(int level) {
        int clamped = Math.max(1, Math.min(STUDENT_ID_MAX_LEVEL, level));
        ItemStack stack = new ItemStack(STUDENT_ID.get());
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(STUDENT_ID_LEVEL_TAG, clamped));
        return stack;
    }

    public static int studentIdLevel(ItemStack stack) {
        if (stack == null || !stack.is(STUDENT_ID.get())) return 0;
        int lv = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getInt(STUDENT_ID_LEVEL_TAG);
        return lv <= 0 ? 1 : Math.min(STUDENT_ID_MAX_LEVEL, lv);
    }

    public static int highestStudentIdLevel(Player player) {
        if (player == null) return 0;
        int best = 0;
        for (ItemStack s : player.getInventory().items) best = Math.max(best, studentIdLevel(s));
        for (ItemStack s : player.getInventory().offhand) best = Math.max(best, studentIdLevel(s));
        return best;
    }

    /** Upgrades existing student_id in inventory if present; otherwise returns false so caller drops a new one. */
    public static boolean upgradeStudentIdInInventory(ServerPlayer player, int targetLevel) {
        int clamped = Math.max(1, Math.min(STUDENT_ID_MAX_LEVEL, targetLevel));
        boolean upgraded = false;
        for (ItemStack s : player.getInventory().items) {
            if (s.is(STUDENT_ID.get()) && studentIdLevel(s) < clamped) {
                CustomData.update(DataComponents.CUSTOM_DATA, s, tag -> tag.putInt(STUDENT_ID_LEVEL_TAG, clamped));
                upgraded = true;
            }
        }
        for (ItemStack s : player.getInventory().offhand) {
            if (s.is(STUDENT_ID.get()) && studentIdLevel(s) < clamped) {
                CustomData.update(DataComponents.CUSTOM_DATA, s, tag -> tag.putInt(STUDENT_ID_LEVEL_TAG, clamped));
                upgraded = true;
            }
        }
        if (upgraded) player.getInventory().setChanged();
        return upgraded;
    }

    /** CP recovery multiplier for Student ID Lv1..Lv5 (+10%, +18%, +25%, +32%, +40%). */
    public static float studentIdRecoveryMultiplier(int level) {
        return switch (level) {
            case 1 -> 1.10f;
            case 2 -> 1.18f;
            case 3 -> 1.25f;
            case 4 -> 1.32f;
            case 5 -> 1.40f;
            default -> 1.00f;
        };
    }

    /** Overload cooldown recovery multiplier for Student ID Lv1..Lv5 (+10%, +18%, +25%, +30%, +35%). */
    public static float studentIdOverloadMultiplier(int level) {
        return switch (level) {
            case 1 -> 1.10f;
            case 2 -> 1.18f;
            case 3 -> 1.25f;
            case 4 -> 1.30f;
            case 5 -> 1.35f;
            default -> 1.00f;
        };
    }

    /** Student ID 20% discount (8折) for city shops, dining, vending, repair & medical services. */
    public static int discountPrice(Player player, int basePrice) {
        if (basePrice <= 0) return 0;
        return highestStudentIdLevel(player) > 0
                ? Math.max(1, (int) Math.round(basePrice * 0.8))
                : basePrice;
    }

    public static boolean hasItem(Player player, Item item) {
        if (player == null || item == null) return false;
        for (ItemStack s : player.getInventory().items) if (s.is(item)) return true;
        for (ItemStack s : player.getInventory().offhand) if (s.is(item)) return true;
        return false;
    }

    public static boolean hasCalibratorCore(Player player) {
        return hasItem(player, CALIBRATOR_CORE.get());
    }

    public static boolean hasTitanCore(Player player) {
        return hasItem(player, TITAN_CORE.get());
    }

    public static boolean hasPhaseKey(Player player) {
        return hasItem(player, ALEISTER_PHASE_KEY.get());
    }

    public static boolean hasMagicGodCrest(Player player) {
        return hasItem(player, MAGIC_GOD_CREST.get());
    }

    private static long clockTicks(ServerPlayer player) {
        if (player == null) return 0L;
        if (player.server != null) return player.server.overworld().getGameTime();
        return player.serverLevel().getGameTime();
    }

    public static boolean isPulseLocked(ServerPlayer player) {
        if (player == null) return false;
        Long until = PULSE_LOCK_UNTIL.get(player.getUUID());
        return until != null && clockTicks(player) <= until;
    }

    public static long calibratorCooldownRemaining(ServerPlayer player) {
        if (player == null) return 0L;
        Long until = CALIBRATOR_COOLDOWN_UNTIL.get(player.getUUID());
        if (until == null) return 0L;
        return Math.max(0L, until - clockTicks(player));
    }

    public static double passiveReserveShield(UUID playerId) {
        return playerId == null ? 0.0 : PASSIVE_RESERVE_SHIELD.getOrDefault(playerId, 0.0);
    }

    private static double readOrInitReserveShield(ServerPlayer player, double cap) {
        UUID id = player.getUUID();
        Double cached = PASSIVE_RESERVE_SHIELD.get(id);
        if (cached != null) {
            double clamped = Double.isFinite(cached) ? Math.max(0.0, Math.min(cap, cached)) : 0.0;
            PASSIVE_RESERVE_SHIELD.put(id, clamped);
            return clamped;
        }
        CompoundTag pd = player.getPersistentData();
        if (pd.contains(RESERVE_SHIELD_KEY, Tag.TAG_COMPOUND)) {
            double saved = pd.getCompound(RESERVE_SHIELD_KEY).getDouble("val");
            if (Double.isFinite(saved)) {
                double clamped = Math.max(0.0, Math.min(cap, saved));
                PASSIVE_RESERVE_SHIELD.put(id, clamped);
                return clamped;
            }
        }
        saveReserveShield(player, cap);
        return cap;
    }

    private static void saveReserveShield(ServerPlayer player, double value) {
        double clean = Double.isFinite(value) ? Math.max(0.0, value) : 0.0;
        PASSIVE_RESERVE_SHIELD.put(player.getUUID(), clean);
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("init", true);
        tag.putDouble("val", clean);
        player.getPersistentData().put(RESERVE_SHIELD_KEY, tag);
    }

    public static double computePassiveReserveCap(ServerPlayer player) {
        double base = computeBaseShieldScale(player);
        double bonusFraction = 0.0;
        if (hasTitanCore(player)) bonusFraction += 0.25;
        if (hasMagicGodCrest(player)) bonusFraction += 0.25;
        return bonusFraction > 0.0 ? base * bonusFraction : 0.0;
    }

    public static void resetRuntimeState(UUID playerId) {
        if (playerId == null) return;
        CALIBRATOR_COOLDOWN_UNTIL.remove(playerId);
        CALIBRATOR_BARRIER.remove(playerId);
        PULSE_LOCK_UNTIL.remove(playerId);
        PASSIVE_RESERVE_SHIELD.remove(playerId);
        PHASE_KEY_INDEX.remove(playerId);
    }

    /** Passive student_id CP recovery bonus (+10% .. +40%). */
    @SubscribeEvent
    public static void onCpRecover(AbilityCalculationEvent.CPRecoverSpeed event) {
        int lv = highestStudentIdLevel(event.player);
        if (lv > 0) event.value *= studentIdRecoveryMultiplier(lv);
    }

    /** Passive student_id overload cooldown recovery bonus (+10% .. +35%). */
    @SubscribeEvent
    public static void onOverloadRecover(AbilityCalculationEvent.OverloadRecoverSpeed event) {
        int lv = highestStudentIdLevel(event.player);
        if (lv > 0) event.value *= studentIdOverloadMultiplier(lv);
    }

    /** Passive aleister_phase_key: all skill CP consumption -20%. */
    @SubscribeEvent
    public static void onSkillPerform(SkillPerformEvent event) {
        if (event.player != null && hasPhaseKey(event.player) && Float.isFinite(event.cp) && event.cp > 0f) {
            event.cp *= 0.80f;
        }
    }

    /** Pulse tracker (+12%) & Magic God Crest (1.25x) offensive multipliers. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onStoryDamageBonus(LivingDamageEvent.Pre event) {
        if (event.getSource().getEntity() instanceof ServerPlayer attacker) {
            float current = event.getNewDamage();
            if (!Float.isFinite(current) || current <= 0f) return;
            float mul = 1.0f;
            if (isPulseLocked(attacker)) mul *= 1.12f;
            if (hasMagicGodCrest(attacker)) mul *= 1.25f;
            if (mul > 1.0f) event.setNewDamage(current * mul);
        }
    }

    /** Passive tick: Titan Core / Magic God Crest reserve shield regen + Magic God golden aura. */
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || !sp.isAlive() || sp.isSpectator()) return;
        int tick = sp.tickCount;
        if (tick % 20 != 0) return;

        double cap = computePassiveReserveCap(sp);
        if (cap > 0.0) {
            double cur = readOrInitReserveShield(sp, cap);
            if (cur < cap) {
                double next = Math.min(cap, cur + cap * 0.05);
                saveReserveShield(sp, next);
            } else if (cur > cap) {
                saveReserveShield(sp, cap);
            }
            if (hasTitanCore(sp) && sp.getHealth() < sp.getMaxHealth()) {
                sp.heal(0.5f);
            }
        } else {
            PASSIVE_RESERVE_SHIELD.remove(sp.getUUID());
        }

        if (hasMagicGodCrest(sp)) {
            double rad = (tick * 0.15) % (Math.PI * 2.0);
            ServerLevel world = sp.serverLevel();
            world.sendParticles(ParticleTypes.END_ROD,
                    sp.getX() + Math.cos(rad) * 0.9, sp.getY() + 1.1, sp.getZ() + Math.sin(rad) * 0.9,
                    2, 0.08, 0.25, 0.08, 0.01);
            world.sendParticles(ParticleTypes.ENCHANT,
                    sp.getX(), sp.getY() + 1.3, sp.getZ(),
                    3, 0.45, 0.35, 0.45, 0.05);
        }
    }

    /**
     * ExternalShieldHooks callback:
     * 1) Absorbs from Titan Core / Magic God Crest passive reserve shield (+25% / +25% max base shield);
     * 2) On base-shield break with calibrator_core, deploys a 50% max-base-shield emergency EM barrier
     *    and clears overload to 0 (45s cooldown).
     */
    static Double handleExternalStoryShields(ServerPlayer player, Double remainingDamage) {
        if (player == null || remainingDamage == null || remainingDamage <= 0.0) return 0.0;
        double totalAbsorbed = 0.0;
        double remaining = remainingDamage;

        // Layer 1: persisted passive reserve shield from titan_core / magic_god_crest (no drop/relog reset)
        double cap = computePassiveReserveCap(player);
        if (cap > 0.0) {
            double reserve = readOrInitReserveShield(player, cap);
            if (reserve > 0.0) {
                double take = Math.min(remaining, reserve);
                saveReserveShield(player, reserve - take);
                totalAbsorbed += take;
                remaining -= take;
            }
        }

        // Layer 2: calibrator_core emergency barrier
        if (remaining > 0.0 && hasCalibratorCore(player)) {
            totalAbsorbed += handleCalibratorCoreShield(player, remaining);
        }
        return totalAbsorbed;
    }

    static Double handleCalibratorCoreShield(ServerPlayer player, Double remainingDamage) {
        if (player == null || remainingDamage == null || remainingDamage <= 0.0 || !hasCalibratorCore(player)) {
            return 0.0;
        }
        long now = clockTicks(player);
        EmergencyBarrier active = CALIBRATOR_BARRIER.get(player.getUUID());
        if (active != null && now <= active.expiresAt() && active.remaining() > 0.0) {
            double absorbed = Math.min(remainingDamage, active.remaining());
            double left = active.remaining() - absorbed;
            if (left <= 1e-6) CALIBRATOR_BARRIER.remove(player.getUUID());
            else CALIBRATOR_BARRIER.put(player.getUUID(), new EmergencyBarrier(left, active.expiresAt()));
            return absorbed;
        }
        CALIBRATOR_BARRIER.remove(player.getUUID());

        Long cdUntil = CALIBRATOR_COOLDOWN_UNTIL.get(player.getUUID());
        if (cdUntil != null && now < cdUntil) return 0.0;

        double barrierCapacity = computeBaseShieldScale(player) * 0.5;
        if (!(barrierCapacity > 0.0)) return 0.0;

        CALIBRATOR_COOLDOWN_UNTIL.put(player.getUUID(), now + CALIBRATOR_COOLDOWN_TICKS);
        double absorbed = Math.min(remainingDamage, barrierCapacity);
        double left = barrierCapacity - absorbed;
        if (left > 1e-6) {
            CALIBRATOR_BARRIER.put(player.getUUID(), new EmergencyBarrier(left, now + CALIBRATOR_BARRIER_TICKS));
        }

        AbilityProgress progress = AbilityStorage.get(player);
        if (progress != null) {
            progress.overload = 0.0;
            progress.overloadFine = true;
            AbilityStorage.save(player);
            AcademyNetwork.sync(player);
        }

        ServerLevel level = player.serverLevel();
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getY() + 1.0, player.getZ(),
                30, 0.7, 0.9, 0.7, 0.08);
        level.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.0, player.getZ(),
                14, 0.5, 0.7, 0.5, 0.03);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.9f, 1.45f);
        player.displayClientMessage(Component.translatable("academy.story.item.calibrator_core.triggered")
                .withStyle(ChatFormatting.AQUA), true);
        return absorbed;
    }

    private static double computeBaseShieldScale(ServerPlayer player) {
        if (HighPowerCombat.enabled(player)) {
            String text = HighPowerCombat.maxShieldText(player);
            try {
                BigDecimal maxShield = new BigDecimal(text);
                if (maxShield.signum() > 0) {
                    double val = maxShield.doubleValue();
                    if (Double.isFinite(val) && val > 0.0) return val;
                }
            } catch (NumberFormatException ignored) {
                // Fall through to vanilla fallback.
            }
        }
        return Math.max(20.0, player.getMaxHealth());
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (event.getOriginal() instanceof ServerPlayer old && event.getEntity() instanceof ServerPlayer replacement
                && old.getPersistentData().contains(RESERVE_SHIELD_KEY, Tag.TAG_COMPOUND)) {
            replacement.getPersistentData().put(RESERVE_SHIELD_KEY,
                    old.getPersistentData().getCompound(RESERVE_SHIELD_KEY).copy());
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        CALIBRATOR_COOLDOWN_UNTIL.clear();
        CALIBRATOR_BARRIER.clear();
        PULSE_LOCK_UNTIL.clear();
        PASSIVE_RESERVE_SHIELD.clear();
        PHASE_KEY_INDEX.clear();
    }

    // ---- Custom 3D Beacon Block & 9 Story Items ----

    public static final class StoryBeaconBlock extends Block {
        private static final VoxelShape SHAPE = Shapes.or(
                Block.box(1.0, 0.0, 1.0, 15.0, 3.0, 15.0),
                Block.box(3.0, 3.0, 3.0, 13.0, 15.0, 13.0)
        );

        public StoryBeaconBlock(Properties properties) {
            super(properties);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!level.isClientSide && player instanceof ServerPlayer sp) {
                if (StoryLootDropper.mailboxCount(sp) > 0) StoryLootDropper.claimMailbox(sp);
                StoryTracker.interactBeacon(sp, pos);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        @Override
        public void animateTick(BlockState state, Level level, BlockPos pos, net.minecraft.util.RandomSource random) {
            if (random.nextInt(3) == 0) {
                double x = pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 0.35;
                double z = pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.35;
                level.addParticle(ParticleTypes.END_ROD, x, pos.getY() + 1.05, z, 0.0, 0.035, 0.0);
            }
            if (random.nextInt(5) == 0) {
                double angle = random.nextDouble() * Math.PI * 2.0;
                level.addParticle(ParticleTypes.ELECTRIC_SPARK,
                        pos.getX() + 0.5 + Math.cos(angle) * 0.42,
                        pos.getY() + 0.55 + random.nextDouble() * 0.4,
                        pos.getZ() + 0.5 + Math.sin(angle) * 0.42,
                        0.0, 0.01, 0.0);
            }
        }
    }

    public static final class StudentIdItem extends Item {
        public StudentIdItem(Properties properties) {
            super(properties);
        }

        @Override
        public Component getName(ItemStack stack) {
            return Component.translatable("item.academy.student_id.tiered", studentIdLevel(stack));
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
            int lv = studentIdLevel(stack);
            int cpPct = Math.round((studentIdRecoveryMultiplier(lv) - 1.0f) * 100f);
            int ovPct = Math.round((studentIdOverloadMultiplier(lv) - 1.0f) * 100f);
            tooltip.add(Component.translatable("item.academy.student_id.desc_v2", lv, cpPct, ovPct)
                    .withStyle(ChatFormatting.AQUA));
        }
    }

    public static final class AimBoostChipItem extends Item {
        public AimBoostChipItem(Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!level.isClientSide && player instanceof ServerPlayer sp) {
                AbilityProgress state = AbilityStorage.get(sp);
                if (!state.hasCategory()) {
                    sp.sendSystemMessage(Component.translatable("academy.story.item.aim_boost_chip.no_ability")
                            .withStyle(ChatFormatting.YELLOW));
                    return InteractionResultHolder.fail(stack);
                }
                String targetSkill = pickTargetSkill(state);
                if (targetSkill == null) {
                    sp.sendSystemMessage(Component.translatable("academy.story.item.aim_boost_chip.no_skill")
                            .withStyle(ChatFormatting.YELLOW));
                    return InteractionResultHolder.fail(stack);
                }
                state.addExperienceRaw(targetSkill, 0.25);
                double cap = state.cpDataConfig().extraCpCap(state.level);
                state.extraCp = Math.min(cap, state.extraCp + 25.0);
                state.cp = Math.min(state.maxCp(), state.cp + 25.0);
                AbilityStorage.save(sp);
                AcademyNetwork.sync(sp);

                if (!sp.getAbilities().instabuild) stack.shrink(1);
                sp.serverLevel().sendParticles(ParticleTypes.ENCHANT, sp.getX(), sp.getY() + 1.2, sp.getZ(),
                        24, 0.5, 0.6, 0.5, 0.15);
                sp.serverLevel().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                        SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.9f, 1.3f);
                sp.sendSystemMessage(Component.translatable("academy.story.item.aim_boost_chip.used",
                        Component.translatable("ac.ability." + state.category + "." + targetSkill + ".name"))
                        .withStyle(ChatFormatting.GREEN));
                return InteractionResultHolder.consume(stack);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        private static String pickTargetSkill(AbilityProgress state) {
            int cur = state.presets.current();
            for (int slot = 0; slot < cn.academy.port.core.SkillPresets.MAX_KEYS; slot++) {
                String id = state.presets.skill(cur, slot);
                if (!id.isEmpty() && state.learned(id) && state.exp(id) < 1.0) return id;
            }
            for (var entry : state.experience.entrySet()) {
                if (entry.getValue() < 1.0) return entry.getKey();
            }
            return state.experience.isEmpty() ? null : state.experience.keySet().iterator().next();
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("item.academy.aim_boost_chip.desc").withStyle(ChatFormatting.AQUA));
        }
    }

    public static final class PulseTrackerItem extends Item {
        public PulseTrackerItem(Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!level.isClientSide && player instanceof ServerPlayer sp) {
                ServerLevel world = sp.serverLevel();
                long now = clockTicks(sp);
                PULSE_LOCK_UNTIL.put(sp.getUUID(), now + PULSE_DURATION_TICKS);
                AABB box = sp.getBoundingBox().inflate(PULSE_SCAN_RADIUS);
                int count = 0;
                for (LivingEntity target : world.getEntitiesOfClass(LivingEntity.class, box,
                        e -> e != sp && e.isAlive() && isHostileOrCore(e))) {
                    target.addEffect(new MobEffectInstance(MobEffects.GLOWING, PULSE_DURATION_TICKS, 0, false, false));
                    count++;
                }
                world.sendParticles(ParticleTypes.SONIC_BOOM, sp.getX(), sp.getY() + 1.1, sp.getZ(),
                        1, 0.0, 0.0, 0.0, 0.0);
                world.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                        SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.9f, 1.6f);
                sp.getCooldowns().addCooldown(this, 200);
                sp.sendSystemMessage(Component.translatable("academy.story.item.pulse_tracker.scanned", count)
                        .withStyle(ChatFormatting.AQUA));
                return InteractionResultHolder.success(stack);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        private static boolean isHostileOrCore(LivingEntity e) {
            return e instanceof Enemy || e instanceof UrbanCalibrator.Boss
                    || StoryEncounterContext.isStoryEnemy(e)
                    || e.getType().toShortString().contains("resonance")
                    || e.getType().toShortString().contains("core");
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("item.academy.pulse_tracker.desc").withStyle(ChatFormatting.AQUA));
        }
    }

    public static final class HoundSupplyCaseItem extends Item {
        public HoundSupplyCaseItem(Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!level.isClientSide && player instanceof ServerPlayer sp) {
                boolean hasG03 = hasItem(sp, InteractionLab.GUNS[2].get());
                int variant = hasG03 ? 3 : 2;
                ItemStack gun = new ItemStack(InteractionLab.GUNS[variant].get());
                GunItem.ammo(gun, InteractionLab.CAPS[variant]);
                GunItem.hasMagazine(gun, true);
                ItemStack mag1 = CoilMagazineItem.create(variant, InteractionLab.CAPS[variant]);
                ItemStack mag2 = CoilMagazineItem.create(variant, InteractionLab.CAPS[variant]);
                ItemStack cells = new ItemStack(InteractionLab.LIGHT_CELL.get(), 16);

                Component gunName = gun.getHoverName().copy();
                if (!sp.getAbilities().instabuild) stack.shrink(1);
                giveOrDrop(sp, gun);
                giveOrDrop(sp, mag1);
                giveOrDrop(sp, mag2);
                giveOrDrop(sp, cells);

                sp.serverLevel().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                        SoundEvents.IRON_DOOR_OPEN, SoundSource.PLAYERS, 0.9f, 1.25f);
                sp.sendSystemMessage(Component.translatable("academy.story.item.hound_supply_case.opened", gunName)
                        .withStyle(ChatFormatting.GOLD));
                return InteractionResultHolder.consume(stack);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        private static void giveOrDrop(ServerPlayer sp, ItemStack item) {
            if (!sp.getInventory().add(item)) sp.drop(item, false);
            sp.getInventory().setChanged();
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("item.academy.hound_supply_case.desc").withStyle(ChatFormatting.GOLD));
        }
    }

    public static final class CalibratorCoreItem extends Item {
        public CalibratorCoreItem(Properties properties) {
            super(properties);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("item.academy.calibrator_core.desc").withStyle(ChatFormatting.LIGHT_PURPLE));
        }
    }

    /** Phase 2: Air-drops a rideable acamech:atlas mech directly in front of the player (60s cooldown). */
    public static final class MechDropBeaconItem extends Item {
        public MechDropBeaconItem(Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!level.isClientSide && player instanceof ServerPlayer sp) {
                ServerLevel world = sp.serverLevel();
                EntityType<?> mechType = BuiltInRegistries.ENTITY_TYPE
                        .getOptional(ResourceLocation.fromNamespaceAndPath("acamech", "atlas"))
                        .orElse(null);
                if (mechType == null) {
                    sp.sendSystemMessage(Component.translatable("academy.story.item.mech_drop_beacon.unavailable")
                            .withStyle(ChatFormatting.RED));
                    return InteractionResultHolder.fail(stack);
                }
                double dist = 6.0;
                double tx = sp.getX() + sp.getLookAngle().x * dist;
                double tz = sp.getZ() + sp.getLookAngle().z * dist;
                BlockPos base = BlockPos.containing(tx, sp.getY(), tz);
                BlockPos spot = findGroundSpot(world, base, sp.blockPosition());
                Entity entity = mechType.create(world);
                if (entity == null) return InteractionResultHolder.fail(stack);
                entity.moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, sp.getYRot(), 0f);
                // Bind owner via public reflection? Avoid cross-sourceSet hard link; save tag so player can ride right away.
                if (entity instanceof Mob mob) mob.setPersistenceRequired();
                if (!world.addFreshEntity(entity)) return InteractionResultHolder.fail(stack);
                world.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, spot.getX() + 0.5, spot.getY() + 1.0, spot.getZ() + 0.5,
                        28, 1.2, 0.8, 1.2, 0.04);
                world.sendParticles(ParticleTypes.ELECTRIC_SPARK, spot.getX() + 0.5, spot.getY() + 2.0, spot.getZ() + 0.5,
                        36, 1.4, 2.2, 1.4, 0.12);
                world.playSound(null, spot.getX() + 0.5, spot.getY() + 1.0, spot.getZ() + 0.5,
                        SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.9f, 0.72f);
                sp.getCooldowns().addCooldown(this, MECH_DROP_COOLDOWN_TICKS);
                sp.sendSystemMessage(Component.translatable("academy.story.item.mech_drop_beacon.deployed")
                        .withStyle(ChatFormatting.GOLD));
                return InteractionResultHolder.success(stack);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        private static BlockPos findGroundSpot(ServerLevel world, BlockPos preferred, BlockPos fallback) {
            if (world.hasChunkAt(preferred)) {
                for (int dy = 4; dy >= -4; dy--) {
                    BlockPos p = preferred.offset(0, dy, 0);
                    if (world.getBlockState(p.below()).isFaceSturdy(world, p.below(), Direction.UP)
                            && world.getBlockState(p).getCollisionShape(world, p).isEmpty()) {
                        return p;
                    }
                }
            }
            return fallback;
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("item.academy.mech_drop_beacon.desc").withStyle(ChatFormatting.GOLD));
        }
    }

    /** Phase 2: Passive +25% max base shield reserve & gentle regeneration. */
    public static final class TitanCoreItem extends Item {
        public TitanCoreItem(Properties properties) {
            super(properties);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("item.academy.titan_core.desc").withStyle(ChatFormatting.RED));
        }
    }

    /** Phase 2: Right-click cycles warp destinations across D7 & unlocked Act 2/3 arenas; passive -20% CP cost. */
    public static final class AleisterPhaseKeyItem extends Item {
        public AleisterPhaseKeyItem(Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!level.isClientSide && player instanceof ServerPlayer sp) {
                List<StoryTracker.WarpTarget> targets = StoryTracker.phaseKeyTargets(sp);
                if (targets.isEmpty()) return InteractionResultHolder.fail(stack);
                int idx = Math.floorMod(PHASE_KEY_INDEX.getOrDefault(sp.getUUID(), 0), targets.size());
                StoryTracker.WarpTarget dest = targets.get(idx);
                PHASE_KEY_INDEX.put(sp.getUUID(), (idx + 1) % targets.size());
                if (StoryTracker.teleportToCitySpot(sp, dest.pos())) {
                    sp.getCooldowns().addCooldown(this, PHASE_KEY_COOLDOWN_TICKS);
                    sp.serverLevel().sendParticles(ParticleTypes.PORTAL, sp.getX(), sp.getY() + 1.0, sp.getZ(),
                            30, 0.6, 0.9, 0.6, 0.15);
                    sp.serverLevel().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                            SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.9f, 1.2f);
                    sp.sendSystemMessage(Component.translatable("academy.story.item.aleister_phase_key.warped", dest.label())
                            .withStyle(ChatFormatting.AQUA));
                    return InteractionResultHolder.success(stack);
                }
                return InteractionResultHolder.fail(stack);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("item.academy.aleister_phase_key.desc").withStyle(ChatFormatting.LIGHT_PURPLE));
        }
    }

    /** Phase 2 Finale: Endgame relic granting 1.25x shield/damage, golden aura & free boss replay. */
    public static final class MagicGodCrestItem extends Item {
        public MagicGodCrestItem(Properties properties) {
            super(properties);
        }

        @Override
        public boolean isFoil(ItemStack stack) {
            return true;
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("item.academy.magic_god_crest.desc").withStyle(ChatFormatting.GOLD));
        }
    }
}
