package cn.academy.port.gametest;

import cn.academy.port.highpower.CombatAttributes;
import cn.academy.port.highpower.EsperLegacyBypass;
import cn.academy.port.highpower.PlayerShieldArmor;
import java.lang.reflect.Method;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.server.network.CommonListenerCookie;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.gametest.GameTestHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** ACA 特色属性/保护结构接入 ACA Ultraman（嵌入式 aca_ultraman 1.7.0）的运行时验证。 */
@GameTestHolder("academy_ultraman_integration")
@PrefixGameTestTemplate(false)
@EventBusSubscriber(modid = "academy")
public final class UltraIntegrationRuntimeTests {
    private static final String TEMPLATE = "ultra_integration_empty", BATCH = "ultra_integration";
    private UltraIntegrationRuntimeTests() {}

    @SubscribeEvent
    public static void installTemplate(LevelEvent.Load event) {
        if (!GameTestHooks.isGametestEnabled() || !(event.getLevel() instanceof ServerLevel level)) return;
        CompoundTag tag = new CompoundTag(), cell = new CompoundTag(), air = new CompoundTag();
        ListTag size = new ListTag(), position = new ListTag(), blocks = new ListTag(), palette = new ListTag();
        for (int dimension : new int[] {48, 12, 48}) size.add(IntTag.valueOf(dimension));
        for (int axis = 0; axis < 3; axis++) position.add(IntTag.valueOf(0));
        cell.put("pos", position); cell.putInt("state", 0); blocks.add(cell); air.putString("Name", "minecraft:air"); palette.add(air);
        tag.put("size", size); tag.put("blocks", blocks); tag.put("palette", palette); tag.put("entities", new ListTag());
        level.getStructureManager().getOrCreate(ResourceLocation.fromNamespaceAndPath("academy_ultraman_integration", TEMPLATE))
                .load(level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BLOCK), tag);
    }

    private static Object callStatic(String owner, String name, Class<?>[] types, Object... args) {
        try {
            Class<?> type = Class.forName(owner);
            Method method = type.getMethod(name, types);
            return method.invoke(null, args);
        } catch (ReflectiveOperationException | LinkageError failure) {
            throw new IllegalStateException(owner + "." + name + " failed", failure);
        }
    }

    /** Real connected ServerPlayer fixture (same pattern as HighPowerEsperGuardTests) so login/attachment packets work. */
    private static ServerPlayer fixturePlayer(GameTestHelper h, String name, List<ServerPlayer> players, List<EmbeddedChannel> channels) {
        var server = h.getLevel().getServer();
        var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), name), false);
        ServerPlayer player = new ServerPlayer(server, h.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        EmbeddedChannel channel = new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        channel.runPendingTasks(); channel.flushOutbound(); channel.runPendingTasks();
        Object packet;
        while ((packet = channel.readOutbound()) != null) {
            if (packet instanceof ClientboundPlayerPositionPacket position && player.connection != null) {
                player.connection.handleAcceptTeleportPacket(new ServerboundAcceptTeleportationPacket(position.getId()));
            }
            ReferenceCountUtil.release(packet);
        }
        player.setGameMode(GameType.SURVIVAL);
        player.getAbilities().instabuild = false;
        player.setNoGravity(true);
        try {
            var field = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
            field.setAccessible(true);
            field.setInt(player, 0);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("could not clear spawn invulnerability", failure);
        }
        player.moveTo(4.5, 2.0, 4.5, 0.0F, 0.0F);
        players.add(player);
        channels.add(channel);
        return player;
    }

    private static void release(List<ServerPlayer> players, List<EmbeddedChannel> channels) {
        for (ServerPlayer p : players) {
            try { p.getServer().getPlayerList().remove(p); } catch (RuntimeException ignored) { }
        }
        for (EmbeddedChannel channel : channels) {
            try { channel.finishAndReleaseAll(); } catch (RuntimeException ignored) { }
        }
    }

    private static Object ultraState(ServerPlayer player) {
        try {
            Class<?> attachments = Class.forName("cn.aca.ultraman.attachment.UltraAttachments");
            Object holder = attachments.getField("PLAYER_STATE").get(null);
            Object attachmentType = holder.getClass().getMethod("get").invoke(holder);
            Class<?> attachmentClass = Class.forName("net.neoforged.neoforge.attachment.AttachmentType");
            Method getData = player.getClass().getMethod("getData", attachmentClass);
            return getData.invoke(player, attachmentType);
        } catch (ReflectiveOperationException | LinkageError failure) {
            throw new IllegalStateException("ultra state unavailable", failure);
        }
    }

    private static Object stateValue(ServerPlayer player, String accessor) {
        try { return ultraState(player).getClass().getMethod(accessor).invoke(ultraState(player)); }
        catch (ReflectiveOperationException failure) { throw new IllegalStateException(accessor, failure); }
    }

    private static ServerPlayer transformedPlayer(GameTestHelper h, List<ServerPlayer> players, List<EmbeddedChannel> channels) {
        ServerPlayer player = fixturePlayer(h, "[UltraIT]", players, channels);
        boolean ok = (Boolean) callStatic("cn.aca.ultraman.core.UltraTransformManager", "transform",
                new Class<?>[] {ServerPlayer.class, String.class, String.class, boolean.class},
                player, "ultraman", "type_c", true);
        h.assertTrue(ok, "Ultraman transform should succeed");
        return player;
    }

    @GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 100)
    public static void ultra_kaiju_carry_academy_ability_power(GameTestHelper h) {
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("aca_ultraman", "gomora"));
        h.assertTrue(type != null, "aca_ultraman:gomora must be registered");
        Entity created = type.create(h.getLevel());
        h.assertTrue(created instanceof LivingEntity, "Gomora is a living entity");
        LivingEntity kaiju = (LivingEntity) created;
        h.assertTrue(kaiju.getAttribute(CombatAttributes.ABILITY_POWER) != null,
                "academy:ability_power must be attached to aca_ultraman entities");
        double power = CombatAttributes.skillPower(kaiju).doubleValue();
        h.assertTrue(power > 0.0, "Ultra kaiju ability_power is installed from base attack, got " + power);
        h.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 140)
    public static void transformed_ultraman_is_protected_ability_user(GameTestHelper h) {
        if (EsperLegacyBypass.standAside()) {
            throw new IllegalStateException("Run with -PesperLegacyTestBypass=false to exercise the esper guard");
        }
        Object bridgePresent = callStatic("cn.aca.ultraman.academy.UltraAcademyBridge", "present", new Class<?>[0]);
        h.assertTrue(Boolean.TRUE.equals(bridgePresent), "UltraAcademyBridge must detect ACA");

        List<ServerPlayer> players = new ArrayList<>();
        List<EmbeddedChannel> channels = new ArrayList<>();
        ServerPlayer player = transformedPlayer(h, players, channels);
        double power = CombatAttributes.skillPower(player).doubleValue();
        h.assertTrue(power > 0.0, "form power must be written to academy:ability_power, got " + power);
        h.assertTrue(Math.abs(power - player.getAttributeValue(Attributes.ATTACK_DAMAGE)) < 1.0E-6,
                "form power matches form attack so QTE damage is unchanged");

        // 1) EsperDamageGuard: /kill (generic_kill) must be refused while transformed.
        boolean killed = player.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        h.assertTrue(!killed && player.isAlive() && player.getHealth() > 0.0F,
                "generic_kill must be refused for a transformed Ultraman");

        // 2) Ordinary damage is not blocked by the guarded ability-user policy.
        EntityType<?> zombieType = EntityType.ZOMBIE;
        var zombie = zombieType.create(h.getLevel());
        h.assertTrue(zombie instanceof LivingEntity, "zombie created");
        zombie.setPos(player.getX() + 2.0, player.getY(), player.getZ());
        h.getLevel().addFreshEntity(zombie);
        player.invulnerableTime = 0;
        float before = player.getHealth();
        var hitSource = h.getLevel().damageSources().mobAttack((LivingEntity) zombie);
        boolean hitAccepted = player.hurt(hitSource, 5.0F);
        h.assertTrue(hitAccepted && player.getHealth() < before, "ordinary attack damage still lands (not invulnerable): before=" + before
                + " after=" + player.getHealth() + " accepted=" + hitAccepted);

        // 3) Barrier grants ACA super armor (PlayerShieldArmor additive provider).
        h.assertTrue(!PlayerShieldArmor.holding(player), "no super armor before the barrier is raised");
        callStatic("cn.aca.ultraman.core.UltraCombatHandler", "triggerShieldOrSpecial",
                new Class<?>[] {ServerPlayer.class}, player);
        h.assertTrue(PlayerShieldArmor.holding(player), "barrier must register as an ACA shield-armor provider");

        // 3b) X-God-style numeric barrier pool absorbs damage through ACA NativeShieldEvent.
        float barrierBefore = ((Number) callStatic("cn.aca.ultraman.academy.UltraBarrier", "current",
                new Class<?>[] {ServerPlayer.class}, player)).floatValue();
        float syncedBefore = ((Number) stateValue(player, "barrierCurrent")).floatValue();
        float syncedMaxBefore = ((Number) stateValue(player, "barrierMax")).floatValue();
        h.assertTrue(barrierBefore > 0.0F, "barrier pool must be raised, got " + barrierBefore);
        h.assertTrue(Math.abs(syncedBefore - barrierBefore) < 0.01F && Math.abs(syncedMaxBefore - barrierBefore) < 0.01F,
                "barrier pool must sync into player state for HUD: " + syncedBefore + "/" + syncedMaxBefore + " vs " + barrierBefore);
        player.invulnerableTime = 0;
        float hpBeforeShieldHit = player.getHealth();
        boolean shieldHit = player.hurt(h.getLevel().damageSources().mobAttack((LivingEntity) zombie), 8.0F);
        float barrierAfter = ((Number) callStatic("cn.aca.ultraman.academy.UltraBarrier", "current",
                new Class<?>[] {ServerPlayer.class}, player)).floatValue();
        float syncedAfter = ((Number) stateValue(player, "barrierCurrent")).floatValue();
        h.assertTrue(shieldHit && player.getHealth() >= hpBeforeShieldHit - 0.01F && barrierAfter < barrierBefore - 0.5F,
                "NativeShieldEvent barrier absorbs post-armor damage without losing health: hp " + hpBeforeShieldHit + "->" + player.getHealth()
                        + " barrier " + barrierBefore + "->" + barrierAfter + " accepted=" + shieldHit);
        h.assertTrue(Math.abs(syncedAfter - barrierAfter) < 0.01F,
                "barrier state must track pool after absorb: synced=" + syncedAfter + " pool=" + barrierAfter);

        // Verify depleting the barrier clears synced HUD pool.
        callStatic("cn.aca.ultraman.academy.UltraBarrier", "absorb",
                new Class<?>[] {ServerPlayer.class, double.class}, player, (double) barrierAfter + 10.0);
        h.assertTrue(((Number) stateValue(player, "barrierCurrent")).floatValue() == 0.0F
                && ((Number) stateValue(player, "barrierMax")).floatValue() == 0.0F,
                "barrier HUD fields must reset to 0 after shield break");

        // Verify strict-mode contracts & CompatMode recognize embedded mods.
        h.assertTrue(cn.academy.port.highpower.CompatMode.foreignMods().isEmpty(),
                "CompatMode.foreignMods must be empty, got " + cn.academy.port.highpower.CompatMode.foreignMods());
        var reviewedMods = java.util.Map.ofEntries(
                java.util.Map.entry("minecraft", "1.21.1"),
                java.util.Map.entry("neoforge", "21.1.252"),
                java.util.Map.entry("academy", "0.1.0-m41-highpower.0.81.5-city-a3.87-rc4"),
                java.util.Map.entry("geckolib", "4.7"),
                java.util.Map.entry("acamech", "0.4.5"),
                java.util.Map.entry("aca_fauna", "0.1.18"),
                java.util.Map.entry("acabiohum", "0.9.1"),
                java.util.Map.entry("aca_omnitrix", "0.8.4"),
                java.util.Map.entry("aca_infinity", "0.5.6"),
                java.util.Map.entry("aca_domain67", "1.2.2"),
                java.util.Map.entry("titanecology", "0.1.0"),
                java.util.Map.entry("aca_ultraman", "1.7.0"),
                java.util.Map.entry("godzilla", "6.0.0"));
        var reviewedPacks = java.util.Set.of("vanilla", "mod_data", "mod/neoforge", "mod/academy", "bundle", "trade_rebalance",
                "mod/geckolib", "mod/acamech", "mod/aca_fauna", "mod/acabiohum", "mod/aca_omnitrix", "mod/aca_infinity",
                "mod/aca_domain67", "mod/titanecology", "mod/aca_ultraman", "mod/godzilla");
        h.assertTrue(cn.academy.port.highpower.VanillaCombatContract.runtimeReason(reviewedMods, reviewedPacks).isEmpty(),
                "VanillaCombatContract must accept reviewed embedded mod set");
        h.assertTrue(cn.academy.port.highpower.VanillaMiningContract.runtimeReason(reviewedMods, reviewedPacks).isEmpty(),
                "VanillaMiningContract must accept reviewed embedded mod set");

        // 3c) target policy bridge is live.
        Object selfHarm = callStatic("cn.aca.ultraman.academy.UltraAcademyBridge", "canHarm",
                new Class<?>[] {ServerPlayer.class, Entity.class}, player, player);
        Object zombieHarm = callStatic("cn.aca.ultraman.academy.UltraAcademyBridge", "canHarm",
                new Class<?>[] {ServerPlayer.class, Entity.class}, player, zombie);
        h.assertTrue(Boolean.FALSE.equals(selfHarm) && Boolean.TRUE.equals(zombieHarm), "canHarm policy: self=false enemy=true");

        // 4) Ultra skill damage is routed through ACA NativeCombatDamage.hurtSkill.
        float zombieBefore = ((LivingEntity) zombie).getHealth();
        Object hurtResult = callStatic("cn.aca.ultraman.entity.UltraProjectileEntity", "applyUltraSkillDamage",
                new Class<?>[] {ServerLevel.class, Entity.class, LivingEntity.class, float.class},
                h.getLevel(), player, (LivingEntity) zombie, 4.0F);
        h.assertTrue(((LivingEntity) zombie).getHealth() < zombieBefore,
                "UltraProjectileEntity.applyUltraSkillDamage must still deal damage through the ACA bridge");
        release(players, channels);
        h.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 100)
    public static void untransformed_player_is_not_guarded(GameTestHelper h) {
        if (EsperLegacyBypass.standAside()) {
            throw new IllegalStateException("Run with -PesperLegacyTestBypass=false to exercise the esper guard");
        }
        List<ServerPlayer> players = new ArrayList<>();
        List<EmbeddedChannel> channels = new ArrayList<>();
        ServerPlayer player = fixturePlayer(h, "[UltraIT-Plain]", players, channels);
        h.assertTrue(CombatAttributes.skillPower(player).doubleValue() == 0.0, "no form power before transforming");
        h.assertTrue(!PlayerShieldArmor.holding(player), "no shield armor before transforming");
        boolean killed = player.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        h.assertTrue(killed && !player.isAlive(), "generic_kill must still kill an untransformed player");
        release(players, channels);
        h.succeed();
    }
}
