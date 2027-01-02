package cn.academy.port.story;

import cn.academy.port.AcademyNetwork;
import cn.academy.port.city.portal.CityPortalTravel;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Full Phase 1 + Phase 2 story tracker (Stages 0..7 -> 8 complete):
 * - Act 1 (linear): PROLOGUE(0) -> BROADCAST(1) -> STUDENT(2) -> PROTOCOL(3) -> CALIBRATOR(4)
 * - Act 2 (Stage 5, 3 open theaters): d17_mugino, d21_titan, d20_tournament (any order)
 * - Act 3 (Stages 6..7): WINDOWLESS_ALEISTER(6) -> MAGIC_GODS(7)
 * Compatible with legacy UrbanStoryProgress saves and pushes primary + branch markers to CityMap V2.
 */
@EventBusSubscriber(modid = "academy")
public final class StoryTracker {
    public static final String KEY = "academy:story_phase1";
    public static final String CITY_DIMENSION = "academy:story_city_map";
    public static final int ACT1_STAGE_COUNT = 5;
    public static final int TOTAL_STAGE_COUNT = 8;

    public static final BlockPos D7_PLAZA = new BlockPos(-76, 0, -78);

    public enum Stage {
        PROLOGUE(0, "prologue", new BlockPos(-227, 0, -97), "D7"),
        BROADCAST(1, "broadcast", new BlockPos(-76, 0, 433), "Central"),
        STUDENT(2, "student", new BlockPos(111, 0, 1085), "D15"),
        PROTOCOL(3, "protocol", new BlockPos(-225, 0, -1045), "D3"),
        CALIBRATOR(4, "calibrator", new BlockPos(-225, 0, -1843), "D3-Core"),
        // Act 2 theaters (all selectable when stage == 5; direct encounter IDs used below)
        ACT2_THEATERS(5, "act2", new BlockPos(1375, 0, -1042), "D17/D21/D20"),
        WINDOWLESS_ALEISTER(6, "aleister", new BlockPos(-134, 0, -152), "D7-Tower"),
        MAGIC_GODS(7, "magic_gods", new BlockPos(1607, 0, -1820), "D23");

        public final int index;
        public final String id;
        public final BlockPos target;
        public final String districtTag;

        Stage(int index, String id, BlockPos target, String districtTag) {
            this.index = index;
            this.id = id;
            this.target = target;
            this.districtTag = districtTag;
        }

        public Component title() {
            return Component.translatable("academy.story.stage." + id + ".title");
        }

        public Component briefing() {
            return Component.translatable("academy.story.stage." + id + ".briefing");
        }

        public Component rewardSummary() {
            return Component.translatable("academy.story.stage." + id + ".reward");
        }

        public static Stage byIndex(int index) {
            for (Stage s : values()) if (s.index == index) return s;
            return null;
        }
    }

    /** Individual playable encounters (covers all Act 1, Act 2 branches, and Act 3 finales). */
    public enum Encounter {
        PROLOGUE("prologue", Stage.PROLOGUE, new BlockPos(-227, 0, -97)),
        BROADCAST("broadcast", Stage.BROADCAST, new BlockPos(-76, 0, 433)),
        STUDENT("student", Stage.STUDENT, new BlockPos(111, 0, 1085)),
        PROTOCOL("protocol", Stage.PROTOCOL, new BlockPos(-225, 0, -1045)),
        CALIBRATOR("calibrator", Stage.CALIBRATOR, new BlockPos(-225, 0, -1843)),
        // Act 2 open branches
        D17_MUGINO("d17_mugino", Stage.ACT2_THEATERS, new BlockPos(1375, 0, -1042)),
        D21_TITAN("d21_titan", Stage.ACT2_THEATERS, new BlockPos(-1312, 9, -820)),
        D20_TOURNAMENT("d20_tournament", Stage.ACT2_THEATERS, new BlockPos(-1825, 0, -244)),
        // Act 3 finales
        ALEISTER("aleister", Stage.WINDOWLESS_ALEISTER, new BlockPos(-134, 0, -152)),
        MAGIC_GODS("magic_gods", Stage.MAGIC_GODS, new BlockPos(1607, 0, -1820));

        public final String id;
        public final Stage stage;
        public final BlockPos target;

        Encounter(String id, Stage stage, BlockPos target) {
            this.id = id;
            this.stage = stage;
            this.target = target;
        }

        public Component title() {
            return Component.translatable("academy.story.stage." + id + ".title");
        }

        public Component briefing() {
            return Component.translatable("academy.story.stage." + id + ".briefing");
        }

        public Component rewardSummary() {
            return Component.translatable("academy.story.stage." + id + ".reward");
        }

        public static Encounter byId(String id) {
            for (Encounter e : values()) if (e.id.equalsIgnoreCase(id)) return e;
            return null;
        }

        public static Encounter defaultForStage(Stage stage) {
            if (stage == null) return MAGIC_GODS;
            return switch (stage) {
                case PROLOGUE -> PROLOGUE;
                case BROADCAST -> BROADCAST;
                case STUDENT -> STUDENT;
                case PROTOCOL -> PROTOCOL;
                case CALIBRATOR -> CALIBRATOR;
                case ACT2_THEATERS -> D17_MUGINO;
                case WINDOWLESS_ALEISTER -> ALEISTER;
                case MAGIC_GODS -> MAGIC_GODS;
            };
        }
    }

    public static final List<Encounter> ACT2_BRANCHES = List.of(
            Encounter.D17_MUGINO, Encounter.D21_TITAN, Encounter.D20_TOURNAMENT);

    public record WarpTarget(Component label, BlockPos pos) {}

    private StoryTracker() {}

    public static int currentStageIndex(ServerPlayer player) {
        if (player == null) return 0;
        CompoundTag data = player.getPersistentData();
        int stored = data.contains(KEY, Tag.TAG_COMPOUND) ? data.getCompound(KEY).getInt("stage") : 0;
        int legacyFloor = legacyMinimumStage(player);
        return Math.max(0, Math.min(TOTAL_STAGE_COUNT, Math.max(stored, legacyFloor)));
    }

    public static Stage currentStage(ServerPlayer player) {
        return Stage.byIndex(currentStageIndex(player));
    }

    public static boolean isPhase1Complete(ServerPlayer player) {
        return currentStageIndex(player) >= ACT1_STAGE_COUNT;
    }

    public static boolean isAllComplete(ServerPlayer player) {
        return currentStageIndex(player) >= TOTAL_STAGE_COUNT;
    }

    public static int act2Mask(ServerPlayer player) {
        if (player == null) return 0;
        return player.getPersistentData().getCompound(KEY).getInt("act2_mask");
    }

    public static boolean isAct2BranchDone(ServerPlayer player, Encounter branch) {
        int bit = act2Bit(branch);
        return bit != 0 && (act2Mask(player) & bit) != 0;
    }

    private static int act2Bit(Encounter branch) {
        return switch (branch) {
            case D17_MUGINO -> 1;
            case D21_TITAN -> 2;
            case D20_TOURNAMENT -> 4;
            default -> 0;
        };
    }

    private static int legacyMinimumStage(ServerPlayer player) {
        var legacy = UrbanStoryStorage.read(player);
        if (legacy.isEmpty()) return 0;
        return switch (legacy.get().chapter()) {
            case BROADCAST -> 0;
            case STUDENT -> 2;
            case PROTOCOL -> 3;
            case CALIBRATOR -> 4;
            case COMPLETE -> ACT1_STAGE_COUNT;
        };
    }

    public static void setStageIndex(ServerPlayer player, int stage) {
        if (player == null) return;
        int clamped = Math.max(0, Math.min(TOTAL_STAGE_COUNT, stage));
        CompoundTag tag = player.getPersistentData().getCompound(KEY);
        tag.putInt("stage", clamped);
        tag.putInt("schema", 2);
        if (clamped < 5) tag.putInt("act2_mask", 0);
        else if (clamped >= 6) tag.putInt("act2_mask", 7);
        player.getPersistentData().put(KEY, tag);
        syncWaypoint(player);
    }

    public static void completeStage(ServerPlayer player, Stage stage) {
        if (player == null || stage == null) return;
        completeEncounter(player, Encounter.defaultForStage(stage));
    }

    public static void completeEncounter(ServerPlayer player, Encounter encounter) {
        if (player == null || encounter == null) return;
        int cur = currentStageIndex(player);
        if (encounter.stage == Stage.ACT2_THEATERS) {
            CompoundTag tag = player.getPersistentData().getCompound(KEY);
            int mask = tag.getInt("act2_mask") | act2Bit(encounter);
            tag.putInt("act2_mask", mask);
            tag.putInt("schema", 2);
            int nextStage = Math.max(cur, mask == 7 ? 6 : 5);
            tag.putInt("stage", Math.min(TOTAL_STAGE_COUNT, nextStage));
            player.getPersistentData().put(KEY, tag);
            syncWaypoint(player);
            if (mask == 7 && cur <= 5) {
                notifyNext(player, Stage.WINDOWLESS_ALEISTER);
            } else if (mask != 7) {
                int remaining = Integer.bitCount(7 ^ mask);
                player.sendSystemMessage(Component.translatable("academy.story.tracker.act2_branch_done",
                        encounter.title(), remaining).withStyle(ChatFormatting.AQUA));
            }
            return;
        }

        if (encounter.stage.index >= cur) {
            setStageIndex(player, encounter.stage.index + 1);
        } else {
            syncWaypoint(player);
        }
        Stage next = currentStage(player);
        if (next == Stage.ACT2_THEATERS) {
            player.sendSystemMessage(Component.translatable("academy.story.tracker.phase1_complete")
                    .withStyle(ChatFormatting.GOLD));
            player.sendSystemMessage(Component.translatable("academy.story.tracker.act2_unlocked")
                    .withStyle(ChatFormatting.AQUA));
        } else if (next != null) {
            notifyNext(player, next);
        } else {
            player.sendSystemMessage(Component.translatable("academy.story.tracker.all_complete")
                    .withStyle(ChatFormatting.GOLD));
        }
    }

    private static void notifyNext(ServerPlayer player, Stage next) {
        int dist = (int) Math.round(Math.hypot(next.target.getX() - player.getX(), next.target.getZ() - player.getZ()));
        player.sendSystemMessage(Component.translatable("academy.story.tracker.next",
                next.title(), next.target.getX(), next.target.getZ(), dist).withStyle(ChatFormatting.AQUA));
    }

    public static Encounter nextRecommendedEncounter(ServerPlayer player) {
        Stage stage = currentStage(player);
        if (stage == null) return Encounter.MAGIC_GODS;
        if (stage == Stage.ACT2_THEATERS) {
            for (Encounter branch : ACT2_BRANCHES) {
                if (!isAct2BranchDone(player, branch)) return branch;
            }
            return Encounter.ALEISTER;
        }
        return Encounter.defaultForStage(stage);
    }

    public static List<WarpTarget> phaseKeyTargets(ServerPlayer player) {
        List<WarpTarget> list = new ArrayList<>();
        list.add(new WarpTarget(Component.translatable("academy.story.warp.d7"), D7_PLAZA));
        int stage = currentStageIndex(player);
        if (stage >= 5 || CityStoryItems.hasMagicGodCrest(player)) {
            list.add(new WarpTarget(Encounter.D17_MUGINO.title(), Encounter.D17_MUGINO.target));
            list.add(new WarpTarget(Encounter.D21_TITAN.title(), Encounter.D21_TITAN.target));
            list.add(new WarpTarget(Encounter.D20_TOURNAMENT.title(), Encounter.D20_TOURNAMENT.target));
        }
        if (stage >= 6 || CityStoryItems.hasPhaseKey(player) || CityStoryItems.hasMagicGodCrest(player)) {
            list.add(new WarpTarget(Encounter.ALEISTER.title(), Encounter.ALEISTER.target));
        }
        if (stage >= 7 || CityStoryItems.hasPhaseKey(player) || CityStoryItems.hasMagicGodCrest(player)) {
            list.add(new WarpTarget(Encounter.MAGIC_GODS.title(), Encounter.MAGIC_GODS.target));
        }
        return list;
    }

    /** Called when interacting with a story_beacon block. */
    public static boolean interactBeacon(ServerPlayer player, BlockPos pos) {
        if (player == null || pos == null) return false;
        Encounter target = nextRecommendedEncounter(player);
        return StoryWaveSpawner.startEncounter(player, target, pos);
    }

    /** Safe cross-dimension warp into academy:story_city_map for both phase key and /academy story tp. */
    public static boolean teleportToCitySpot(ServerPlayer player, BlockPos approx) {
        if (player == null || approx == null || player.server == null) return false;
        ServerLevel city = player.server.getLevel(CityPortalTravel.CITY);
        if (city == null) {
            player.sendSystemMessage(Component.translatable("academy.city.portal.unavailable")
                    .withStyle(ChatFormatting.RED));
            return false;
        }
        city.getChunkAt(approx);
        BlockPos safe = approx;
        for (int dy = 6; dy >= -6; dy--) {
            BlockPos probe = approx.offset(0, dy, 0);
            if (city.getBlockState(probe.below()).isFaceSturdy(city, probe.below(), Direction.UP)
                    && city.getBlockState(probe).getCollisionShape(city, probe).isEmpty()
                    && city.getBlockState(probe.above()).getCollisionShape(city, probe.above()).isEmpty()) {
                safe = probe;
                break;
            }
        }
        player.teleportTo(city, safe.getX() + 0.5, safe.getY() + 0.05, safe.getZ() + 0.5,
                Set.of(), player.getYRot(), player.getXRot());
        syncWaypoint(player);
        return true;
    }

    public static void syncWaypoint(ServerPlayer player) {
        if (player == null || player.connection == null) return;
        Stage stage = currentStage(player);
        CompoundTag tag = new CompoundTag();
        tag.putString("kind", "story_waypoint");
        if (stage == null) {
            tag.putBoolean("active", false);
        } else {
            Encounter primary = nextRecommendedEncounter(player);
            tag.putBoolean("active", true);
            tag.putInt("stage", stage.index);
            tag.putString("id", primary.id);
            tag.putString("name", primary.title().getString());
            tag.putString("dimension", CITY_DIMENSION);
            tag.putInt("x", primary.target.getX());
            tag.putInt("y", primary.target.getY());
            tag.putInt("z", primary.target.getZ());

            if (stage == Stage.ACT2_THEATERS) {
                ListTag extras = new ListTag();
                for (Encounter b : ACT2_BRANCHES) {
                    if (b == primary || isAct2BranchDone(player, b)) continue;
                    CompoundTag e = new CompoundTag();
                    e.putString("id", b.id);
                    e.putString("name", b.title().getString());
                    e.putInt("x", b.target.getX());
                    e.putInt("y", b.target.getY());
                    e.putInt("z", b.target.getZ());
                    extras.add(e);
                }
                tag.put("branches", extras);
            }
        }
        PacketDistributor.sendToPlayer(player, new AcademyNetwork.ClientData(tag));
    }

    public static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
        var encounterIds = List.of("prologue", "broadcast", "student", "protocol", "calibrator",
                "d17_mugino", "d21_titan", "d20_tournament", "aleister", "magic_gods");
        dispatcher.register(Commands.literal("academy")
                .then(Commands.literal("story")
                        .then(Commands.literal("status").executes(ctx -> {
                            ServerPlayer sp = ctx.getSource().getPlayerOrException();
                            Stage stage = currentStage(sp);
                            if (stage == null) {
                                sp.sendSystemMessage(Component.translatable("academy.story.tracker.all_complete")
                                        .withStyle(ChatFormatting.GOLD));
                            } else {
                                Encounter enc = nextRecommendedEncounter(sp);
                                sp.sendSystemMessage(Component.translatable("academy.story.tracker.status",
                                        stage.index, enc.title(), enc.target.getX(), enc.target.getZ())
                                        .withStyle(ChatFormatting.AQUA));
                            }
                            syncWaypoint(sp);
                            return 1;
                        }))
                        .then(Commands.literal("stage")
                                .requires(src -> src.hasPermission(2))
                                .then(Commands.argument("stage", IntegerArgumentType.integer(0, TOTAL_STAGE_COUNT))
                                        .executes(ctx -> {
                                            ServerPlayer sp = ctx.getSource().getPlayerOrException();
                                            int idx = IntegerArgumentType.getInteger(ctx, "stage");
                                            setStageIndex(sp, idx);
                                            Stage st = currentStage(sp);
                                            sp.sendSystemMessage(Component.translatable("academy.story.tracker.set",
                                                    idx, st == null ? Component.translatable("academy.story.tracker.all_complete") : st.title())
                                                    .withStyle(ChatFormatting.GREEN));
                                            return 1;
                                        })))
                        .then(Commands.literal("tp")
                                .requires(src -> src.hasPermission(2))
                                .then(Commands.argument("target", StringArgumentType.word())
                                        .suggests((c, b) -> SharedSuggestionProvider.suggest(encounterIds, b))
                                        .executes(ctx -> {
                                            ServerPlayer sp = ctx.getSource().getPlayerOrException();
                                            String raw = StringArgumentType.getString(ctx, "target");
                                            Encounter enc = Encounter.byId(raw);
                                            if (enc == null) {
                                                try {
                                                    enc = Encounter.defaultForStage(Stage.byIndex(Integer.parseInt(raw)));
                                                } catch (NumberFormatException ignored) {
                                                    return 0;
                                                }
                                            }
                                            return teleportToCitySpot(sp, enc.target) ? 1 : 0;
                                        })))
                        .then(Commands.literal("start")
                                .executes(ctx -> {
                                    ServerPlayer sp = ctx.getSource().getPlayerOrException();
                                    Encounter enc = nextRecommendedEncounter(sp);
                                    return StoryWaveSpawner.startEncounter(sp, enc, sp.blockPosition()) ? 1 : 0;
                                })
                                .then(Commands.argument("target", StringArgumentType.word())
                                        .requires(src -> src.hasPermission(2))
                                        .suggests((c, b) -> SharedSuggestionProvider.suggest(encounterIds, b))
                                        .executes(ctx -> {
                                            ServerPlayer sp = ctx.getSource().getPlayerOrException();
                                            String raw = StringArgumentType.getString(ctx, "target");
                                            Encounter enc = Encounter.byId(raw);
                                            if (enc == null) {
                                                try {
                                                    Stage st = Stage.byIndex(Integer.parseInt(raw));
                                                    enc = st == null ? null : Encounter.defaultForStage(st);
                                                } catch (NumberFormatException ignored) {
                                                    return 0;
                                                }
                                            }
                                            return enc != null && StoryWaveSpawner.startEncounter(sp, enc, sp.blockPosition()) ? 1 : 0;
                                        })))
                        .then(Commands.literal("beacon")
                                .requires(src -> src.hasPermission(2))
                                .executes(ctx -> {
                                    ServerPlayer sp = ctx.getSource().getPlayerOrException();
                                    ItemStack stack = new ItemStack(CityStoryItems.STORY_BEACON_ITEM.get());
                                    if (!sp.getInventory().add(stack)) sp.drop(stack, false);
                                    sp.getInventory().setChanged();
                                    return 1;
                                }))
                        .then(Commands.literal("claim").executes(ctx -> {
                            ServerPlayer sp = ctx.getSource().getPlayerOrException();
                            return StoryLootDropper.claimMailbox(sp);
                        }))
                        .then(Commands.literal("reset")
                                .requires(src -> src.hasPermission(2))
                                .executes(ctx -> {
                                    ServerPlayer sp = ctx.getSource().getPlayerOrException();
                                    StoryWaveSpawner.abortPlayer(sp, true);
                                    setStageIndex(sp, 0);
                                    return 1;
                                }))));
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) syncWaypoint(sp);
    }

    private static final String DIED_IN_CITY_TAG = "academy:died_in_city";

    @SubscribeEvent
    public static void onDeath(net.neoforged.neoforge.event.entity.living.LivingDeathEvent event) {
        if (!event.isCanceled() && event.getEntity() instanceof ServerPlayer sp
                && CITY_DIMENSION.equals(sp.serverLevel().dimension().location().toString())) {
            sp.getPersistentData().putBoolean(DIED_IN_CITY_TAG, true);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            syncWaypoint(sp);
            if (sp.getPersistentData().getBoolean(DIED_IN_CITY_TAG)) {
                sp.getPersistentData().remove(DIED_IN_CITY_TAG);
                if (!CITY_DIMENSION.equals(sp.serverLevel().dimension().location().toString())) {
                    sp.sendSystemMessage(Component.translatable("academy.story.respawn.city_hint")
                            .withStyle(ChatFormatting.YELLOW));
                }
            }
        }
    }

    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) syncWaypoint(sp);
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        if (event.getOriginal() instanceof ServerPlayer old && event.getEntity() instanceof ServerPlayer replacement) {
            if (old.getPersistentData().contains(KEY)) {
                replacement.getPersistentData().put(KEY, old.getPersistentData().get(KEY).copy());
            }
            if (old.getPersistentData().getBoolean(DIED_IN_CITY_TAG)) {
                replacement.getPersistentData().putBoolean(DIED_IN_CITY_TAG, true);
            }
        }
    }
}
