package dev.lenovo.godzilla.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.lenovo.godzilla.GodzillaMod;
import dev.lenovo.godzilla.KaijuResources;
import dev.lenovo.godzilla.entity.GodzillaEntity;
import dev.lenovo.godzilla.entity.KaijuCombatSystem;
import dev.lenovo.godzilla.entity.KaijuDefinition;
import dev.lenovo.godzilla.entity.KaijuEntity;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = GodzillaMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class GodzillaCommands {
    private static final List<String> ACTIONS = List.of(
            "turn", "react", "roar", "taunt", "bite_lunge", "claw_combo",
            "stomp", "tail_sweep", "charge", "atomic_breath", "nuclear_pulse");
    private static final SuggestionProvider<CommandSourceStack> ACTION_SUGGESTIONS =
            (context, builder) -> SharedSuggestionProvider.suggest(ACTIONS, builder);
    private static final SuggestionProvider<CommandSourceStack> KAIJU_SUGGESTIONS =
            (context, builder) -> SharedSuggestionProvider.suggest(readyKaijuIds(), builder);
    private static final SuggestionProvider<CommandSourceStack> ALL_TITAN_SUGGESTIONS =
            (context, builder) -> SharedSuggestionProvider.suggest(allReadyTitanIds(), builder);
    private static final SuggestionProvider<CommandSourceStack> KAIJU_ACTION_SUGGESTIONS =
            (context, builder) -> SharedSuggestionProvider.suggest(KaijuDefinition.ACTIONS, builder);

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("godzilla")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("action")
                        .then(Commands.argument("target", EntityArgument.entity())
                                .then(Commands.argument("name", StringArgumentType.word())
                                        .suggests(ACTION_SUGGESTIONS)
                                        .executes(context -> {
                                            Entity target = EntityArgument.getEntity(context, "target");
                                            String action = StringArgumentType.getString(context, "name");
                                            if (!(target instanceof GodzillaEntity godzilla) || !godzilla.playAction(action)) {
                                                context.getSource().sendFailure(Component.literal("Target must be a Godzilla entity and action must be valid."));
                                                return 0;
                                            }
                                            context.getSource().sendSuccess(() -> Component.literal("Played Godzilla action: " + action), false);
                                            return 1;
                                        }))))
                .then(Commands.literal("kaiju")
                        .then(Commands.literal("list")
                                .executes(context -> listKaiju(context.getSource())))
                        .then(Commands.literal("clear")
                                .requires(source -> source.hasPermission(2))
                                .executes(context -> clearAllKaiju(context.getSource())))
                        .then(Commands.literal("preview")
                                .then(Commands.argument("id", StringArgumentType.word())
                                        .suggests(KAIJU_SUGGESTIONS)
                                        .executes(context -> previewKaiju(context.getSource(),
                                                StringArgumentType.getString(context, "id"), null))
                                        .then(Commands.argument("action", StringArgumentType.word())
                                                .suggests(KAIJU_ACTION_SUGGESTIONS)
                                                .executes(context -> previewKaiju(context.getSource(),
                                                        StringArgumentType.getString(context, "id"),
                                                        StringArgumentType.getString(context, "action"))))))
                        .then(Commands.literal("duel")
                                .then(Commands.argument("id1", StringArgumentType.word())
                                        .suggests(ALL_TITAN_SUGGESTIONS)
                                        .then(Commands.argument("id2", StringArgumentType.word())
                                                .suggests(ALL_TITAN_SUGGESTIONS)
                                                .executes(context -> startKaijuDuel(
                                                        context.getSource(),
                                                        StringArgumentType.getString(context, "id1"),
                                                        StringArgumentType.getString(context, "id2"))))))
                        .then(Commands.literal("status")
                                .executes(context -> inspectNearestKaijuStatus(context.getSource()))
                                .then(Commands.argument("target", EntityArgument.entity())
                                        .executes(context -> inspectKaijuStatus(
                                                context.getSource(),
                                                EntityArgument.getEntity(context, "target")))))
                        .then(Commands.literal("action")
                                .then(Commands.argument("target", EntityArgument.entity())
                                        .then(Commands.argument("name", StringArgumentType.word())
                                                .suggests(KAIJU_ACTION_SUGGESTIONS)
                                                .executes(context -> {
                                                    Entity target = EntityArgument.getEntity(context, "target");
                                                    String action = StringArgumentType.getString(context, "name");
                                                    if (!(target instanceof KaijuEntity kaiju) || !kaiju.playAction(action)) {
                                                        context.getSource().sendFailure(Component.literal(
                                                                "Target must be a kaiju entity and action must be one of: " + String.join(", ", KaijuDefinition.ACTIONS)));
                                                        return 0;
                                                    }
                                                    context.getSource().sendSuccess(() -> Component.literal(
                                                            "Played " + kaiju.definition().id() + " action: " + action), false);
                                                    return 1;
                                                }))))));
    }

    private static int clearAllKaiju(CommandSourceStack source) {
        int removed = 0;
        var level = source.getLevel();
        List<Entity> targets = new ArrayList<>();
        for (Entity entity : level.getAllEntities()) {
            if (entity instanceof GodzillaEntity || entity instanceof KaijuEntity) {
                targets.add(entity);
            }
        }
        for (Entity entity : targets) {
            entity.discard();
            removed++;
        }
        final int count = removed;
        source.sendSuccess(() -> Component.literal("Cleared " + count + " Godzilla/Kaiju entities."), true);
        return count;
    }

    private static int listKaiju(CommandSourceStack source) {
        List<String> ready = readyKaijuIds();
        List<String> missing = new ArrayList<>();
        for (KaijuDefinition definition : KaijuDefinition.all()) {
            if (!ready.contains(definition.id())) {
                missing.add(definition.id());
            }
        }
        source.sendSuccess(() -> Component.literal("Kaiju assets ready (" + ready.size() + "/"
                + KaijuDefinition.all().size() + "): " + (ready.isEmpty() ? "none" : String.join(", ", ready))
                + "; waiting for assets: " + (missing.isEmpty() ? "none" : String.join(", ", missing))), false);
        return 1;
    }

    private static int previewKaiju(CommandSourceStack source, String id, String action) {
        KaijuDefinition definition = KaijuDefinition.byId(id);
        if (definition == null) {
            source.sendFailure(Component.literal("Unknown kaiju id: " + id));
            return 0;
        }
        List<String> missing = KaijuResources.missingFromMod(definition);
        if (!missing.isEmpty()) {
            source.sendFailure(Component.literal("Cannot preview " + id + "; its mod package is missing: "
                    + String.join(", ", missing)));
            return 0;
        }
        if (action != null && !KaijuDefinition.ACTIONS.contains(action)) {
            source.sendFailure(Component.literal("Unknown kaiju action: " + action));
            return 0;
        }

        var registeredType = GodzillaMod.KAIJU_TYPES.get(id);
        if (registeredType == null) {
            source.sendFailure(Component.literal("Kaiju entity is not registered: " + id));
            return 0;
        }
        ServerLevel level = source.getLevel();
        KaijuEntity entity = registeredType.get().create(level);
        if (entity == null) {
            source.sendFailure(Component.literal("Could not create kaiju entity: " + id));
            return 0;
        }
        var position = source.getPosition();
        entity.moveTo(position.x, position.y, position.z, source.getRotation().y, 0.0F);
        entity.setNoAi(true);
        entity.setPersistenceRequired();
        if (!level.addFreshEntity(entity)) {
            source.sendFailure(Component.literal("Could not add kaiju to this level: " + id));
            return 0;
        }
        if (action != null && !entity.playAction(action)) {
            entity.discard();
            source.sendFailure(Component.literal("Could not play kaiju action: " + action));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Previewed " + id
                + (action == null ? "" : " with action " + action)), false);
        return 1;
    }

    private static Mob createTitanById(ServerLevel level, String id) {
        if ("godzilla".equals(id)) {
            return GodzillaMod.GODZILLA.get().create(level);
        }
        KaijuDefinition def = KaijuDefinition.byId(id);
        if (def == null || !KaijuResources.isPackaged(def)) {
            return null;
        }
        var reg = GodzillaMod.KAIJU_TYPES.get(id);
        return reg == null ? null : reg.get().create(level);
    }

    private static int startKaijuDuel(CommandSourceStack source, String id1, String id2) {
        ServerLevel level = source.getLevel();
        Mob t1 = createTitanById(level, id1);
        if (t1 == null) {
            source.sendFailure(Component.literal("Unknown or unpackaged Titan id1: " + id1));
            return 0;
        }
        Mob t2 = createTitanById(level, id2);
        if (t2 == null) {
            t1.discard();
            source.sendFailure(Component.literal("Unknown or unpackaged Titan id2: " + id2));
            return 0;
        }

        Vec3 center = source.getPosition();
        float baseYaw = source.getRotation().y;
        double rad = Math.toRadians(baseYaw);
        Vec3 right = new Vec3(Math.cos(rad), 0.0D, Math.sin(rad));
        Vec3 forward = new Vec3(-Math.sin(rad), 0.0D, Math.cos(rad));
        Vec3 stageCenter = center.add(forward.scale(22.0D));

        Vec3 p1 = stageCenter.subtract(right.scale(14.0D));
        Vec3 p2 = stageCenter.add(right.scale(14.0D));
        double y1 = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(p1.x), (int) Math.floor(p1.z));
        double y2 = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(p2.x), (int) Math.floor(p2.z));
        if (t1 instanceof KaijuEntity kj1 && kj1.definition().isFlyer()) {
            y1 += 8.0D;
        }
        if (t2 instanceof KaijuEntity kj2 && kj2.definition().isFlyer()) {
            y2 += 8.0D;
        }

        float yaw1To2 = (float) (Math.atan2(p2.z - p1.z, p2.x - p1.x) * (180.0D / Math.PI)) - 90.0F;
        float yaw2To1 = (float) (Math.atan2(p1.z - p2.z, p1.x - p2.x) * (180.0D / Math.PI)) - 90.0F;

        t1.moveTo(p1.x, y1, p1.z, yaw1To2, 0.0F);
        t1.setYBodyRot(yaw1To2);
        t1.setYHeadRot(yaw1To2);
        t1.setNoAi(false);
        t1.setPersistenceRequired();

        t2.moveTo(p2.x, y2, p2.z, yaw2To1, 0.0F);
        t2.setYBodyRot(yaw2To1);
        t2.setYHeadRot(yaw2To1);
        t2.setNoAi(false);
        t2.setPersistenceRequired();

        if (!level.addFreshEntity(t1) || !level.addFreshEntity(t2)) {
            t1.discard();
            t2.discard();
            source.sendFailure(Component.literal("Failed to spawn duel Titans in world."));
            return 0;
        }

        // Lock active duel targets immediately so even same-faction exhibition matches engage cleanly
        t1.setTarget(t2);
        t2.setTarget(t1);
        KaijuCombatSystem.tickSpeciesPassivesAndHabitat(t1, id1);
        KaijuCombatSystem.tickSpeciesPassivesAndHabitat(t2, id2);

        String msg = String.format(
                "[Kaiju Duel] %s (%s, %.0fHP, %.1fATK, %.1fARM) VS %s (%s, %.0fHP, %.1fATK, %.1fARM) — 28m 实机对战已启动！",
                id1, KaijuCombatSystem.factionOf(id1).cnName(), t1.getMaxHealth(),
                t1.getAttributeValue(Attributes.ATTACK_DAMAGE), t1.getAttributeValue(Attributes.ARMOR),
                id2, KaijuCombatSystem.factionOf(id2).cnName(), t2.getMaxHealth(),
                t2.getAttributeValue(Attributes.ATTACK_DAMAGE), t2.getAttributeValue(Attributes.ARMOR));
        source.sendSuccess(() -> Component.literal(msg), true);
        return 1;
    }

    private static int inspectNearestKaijuStatus(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        Vec3 pos = source.getPosition();
        AABB search = new AABB(pos, pos).inflate(96.0D);
        List<Mob> titans = level.getEntitiesOfClass(Mob.class, search,
                m -> m.isAlive() && KaijuCombatSystem.isKaiju(m));
        if (titans.isEmpty()) {
            source.sendFailure(Component.literal("96m 内未找到存活的怪兽实体。"));
            return 0;
        }
        titans.sort(Comparator.comparingDouble(m -> m.distanceToSqr(pos)));
        return inspectKaijuStatus(source, titans.get(0));
    }

    private static int inspectKaijuStatus(CommandSourceStack source, Entity raw) {
        if (!(raw instanceof Mob mob) || !KaijuCombatSystem.isKaiju(mob)) {
            source.sendFailure(Component.literal("目标不是哥斯拉或怪兽实体。"));
            return 0;
        }
        String sp = KaijuCombatSystem.speciesOf(mob);
        KaijuCombatSystem.Faction faction = KaijuCombatSystem.factionOf(sp);
        String habitat = mob.getPersistentData().getString(KaijuCombatSystem.TAG_HABITAT_DESC);
        float crystalDr = mob.getPersistentData().getFloat(KaijuCombatSystem.TAG_CRYSTAL_DR);
        long empRemain = Math.max(0L, mob.getPersistentData().getLong(KaijuCombatSystem.TAG_EMP_LOCK_UNTIL) - mob.level().getGameTime());
        LivingEntity tgt = mob.getTarget();
        String tgtStr = tgt == null ? "无" : (KaijuCombatSystem.speciesOf(tgt) != null
                ? KaijuCombatSystem.speciesOf(tgt) : tgt.getName().getString());

        String effects = mob.getActiveEffects().isEmpty()
                ? "无"
                : mob.getActiveEffects().stream()
                        .map(GodzillaCommands::formatEffect)
                        .collect(Collectors.joining(", "));

        StringBuilder sb = new StringBuilder();
        sb.append(String.format(
                "[%s | %s] HP: %.1f/%.0f | ATK: %.1f (基础 %.1f) | ARM: %.1f | SPD: %.3f | 动作: %s",
                sp, faction.cnName(),
                mob.getHealth(), mob.getMaxHealth(),
                mob.getAttributeValue(Attributes.ATTACK_DAMAGE), KaijuCombatSystem.baseSpeciesAttack(sp),
                mob.getAttributeValue(Attributes.ARMOR),
                mob.getAttributeValue(Attributes.MOVEMENT_SPEED),
                KaijuCombatSystem.activeActionOf(mob).isEmpty() ? "idle/walk" : KaijuCombatSystem.activeActionOf(mob)));
        sb.append(" | 栖息地共鸣: ").append(habitat.isEmpty() ? "未触发" : habitat);
        if ("spacegodzilla".equals(sp)) {
            sb.append(String.format(" | 晶塔护盾减伤: %.0f%%", crystalDr * 100.0F));
        }
        if (empRemain > 0L) {
            sb.append(String.format(" | EMP远程封锁: %.1fs", empRemain / 20.0F));
        }
        sb.append(" | 当前仇恨目标: ").append(tgtStr);
        sb.append(" | 状态效果: ").append(effects);

        String report = sb.toString();
        source.sendSuccess(() -> Component.literal(report), false);
        return 1;
    }

    private static String formatEffect(MobEffectInstance inst) {
        return String.format("%s(Lv.%d, %.1fs)",
                inst.getEffect().value().getDisplayName().getString(),
                inst.getAmplifier() + 1,
                inst.getDuration() / 20.0F);
    }

    private static List<String> readyKaijuIds() {
        return KaijuDefinition.all().stream()
                .filter(KaijuResources::isPackaged)
                .map(KaijuDefinition::id)
                .toList();
    }

    private static List<String> allReadyTitanIds() {
        List<String> all = new ArrayList<>();
        all.add("godzilla");
        all.addAll(readyKaijuIds());
        return all;
    }

    private GodzillaCommands() {}
}
