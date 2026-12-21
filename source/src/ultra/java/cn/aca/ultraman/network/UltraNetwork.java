package cn.aca.ultraman.network;

import cn.aca.ultraman.attachment.UltraAttachments;
import cn.aca.ultraman.core.UltraCombatHandler;
import cn.aca.ultraman.core.UltraTransformManager;
import cn.aca.ultraman.world.CosmicTransitionMath;
import cn.aca.ultraman.world.SpaceTravelManager;
import net.minecraft.client.Minecraft;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class UltraNetwork {
    private UltraNetwork() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("aca_ultraman").versioned("6").optional();
        registrar.playToClient(SyncUltraStatePayload.TYPE, SyncUltraStatePayload.STREAM_CODEC, UltraNetwork::handleSyncClient);
        registrar.playToClient(SyncCosmicClockPayload.TYPE, SyncCosmicClockPayload.STREAM_CODEC, UltraNetwork::handleSyncCosmicClockClient);
        registrar.playToServer(UltraActionPayload.TYPE, UltraActionPayload.STREAM_CODEC, UltraNetwork::handleActionServer);
        registrar.playToServer(SwitchFormPayload.TYPE, SwitchFormPayload.STREAM_CODEC, UltraNetwork::handleSwitchFormServer);
        registrar.playToServer(SpaceWarpPayload.TYPE, SpaceWarpPayload.STREAM_CODEC, UltraNetwork::handleSpaceWarpServer);
        registrar.playToServer(LeftClickComboPayload.TYPE, LeftClickComboPayload.STREAM_CODEC, UltraNetwork::handleLeftClickComboServer);
    }

    public static void syncToTrackingAndSelf(ServerPlayer player) {
        if (player.connection == null || !player.connection.hasChannel(SyncUltraStatePayload.TYPE)) return;
        var state = player.getData(UltraAttachments.PLAYER_STATE);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new SyncUltraStatePayload(player.getId(), state));
    }

    public static void syncCosmicClockToPlayer(ServerPlayer player) {
        if (player.connection == null || player.server == null || !player.connection.hasChannel(SyncCosmicClockPayload.TYPE)) {
            return;
        }
        ServerLevel overworld = player.server.overworld();
        long authTicks = (overworld != null) ? overworld.getGameTime() : player.level().getGameTime();
        PacketDistributor.sendToPlayer(player, new SyncCosmicClockPayload(authTicks));
    }

    private static void handleSyncClient(SyncUltraStatePayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            var level = Minecraft.getInstance().level;
            if (level == null) return;
            Entity entity = level.getEntity(payload.entityId());
            if (entity instanceof Player player) {
                player.getData(UltraAttachments.PLAYER_STATE).copyFrom(payload.state());
            }
        });
    }

    private static void handleSyncCosmicClockClient(SyncCosmicClockPayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            var level = Minecraft.getInstance().level;
            if (level == null) return;
            CosmicTransitionMath.updateClientClockAnchor(
                    payload.authoritativeOverworldTicks(),
                    level.getGameTime(),
                    level.dimension()
            );
        });
    }

    private static void handleActionServer(UltraActionPayload payload, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer player)) return;
        ctx.enqueueWork(() -> {
            switch (payload.action()) {
                case TOGGLE_GIANT -> UltraTransformManager.toggleGiantMode(player);
                case FIRE_BEAM -> UltraCombatHandler.triggerBeam(player);
                case SPECIAL_SKILL -> UltraCombatHandler.triggerSpecialSkill(player);
                case MELEE_STRIKE -> UltraCombatHandler.triggerMelee(player);
                case ULTRA_SHIELD -> UltraCombatHandler.triggerShieldOrSpecial(player);
                case TOGGLE_RED_SPHERE -> UltraTransformManager.toggleRedTravelSphere(player);
                case CYCLE_COSMIC_TARGET -> UltraTransformManager.cycleOrTriggerCosmicWarp(player, false);
                case TRIGGER_COSMIC_BREACH -> UltraTransformManager.cycleOrTriggerCosmicWarp(player, true);
                case DETRANSFORM -> UltraTransformManager.detransform(player, false);
                case CYCLE_SPACE_GEAR -> UltraTransformManager.cycleSpaceSpeedGear(player);
            }
        });
    }

    private static void handleLeftClickComboServer(LeftClickComboPayload payload, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer player)) return;
        ctx.enqueueWork(() -> UltraCombatHandler.triggerLeftClickQteCombo(
                player, payload.branchFinisher(), payload.sprinting(), payload.airborne()));
    }

    private static void handleSwitchFormServer(SwitchFormPayload payload, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer player)) return;
        ctx.enqueueWork(() -> UltraTransformManager.switchHeroOrForm(player, payload.heroId(), payload.formId()));
    }

    private static void handleSpaceWarpServer(SpaceWarpPayload payload, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer player)) return;
        ctx.enqueueWork(() -> SpaceTravelManager.warpToPlanetById(player, payload.planetId()));
    }

    public record SyncUltraStatePayload(int entityId, UltraAttachments.UltraPlayerState state) implements CustomPacketPayload {
        public static final Type<SyncUltraStatePayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath("aca_ultraman", "sync_state"));

        public static final StreamCodec<RegistryFriendlyByteBuf, SyncUltraStatePayload> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.entityId);
                    UltraAttachments.UltraPlayerState.STREAM_CODEC.encode(buf, p.state);
                },
                buf -> new SyncUltraStatePayload(
                        buf.readVarInt(),
                        UltraAttachments.UltraPlayerState.STREAM_CODEC.decode(buf)
                )
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record SyncCosmicClockPayload(long authoritativeOverworldTicks) implements CustomPacketPayload {
        public static final Type<SyncCosmicClockPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath("aca_ultraman", "sync_cosmic_clock"));

        public static final StreamCodec<RegistryFriendlyByteBuf, SyncCosmicClockPayload> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> buf.writeVarLong(p.authoritativeOverworldTicks),
                buf -> new SyncCosmicClockPayload(buf.readVarLong())
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record LeftClickComboPayload(boolean branchFinisher, boolean sprinting, boolean airborne) implements CustomPacketPayload {
        public static final Type<LeftClickComboPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath("aca_ultraman", "left_click_combo"));

        public static final StreamCodec<RegistryFriendlyByteBuf, LeftClickComboPayload> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeBoolean(p.branchFinisher);
                    buf.writeBoolean(p.sprinting);
                    buf.writeBoolean(p.airborne);
                },
                buf -> new LeftClickComboPayload(
                        buf.readBoolean(),
                        buf.readBoolean(),
                        buf.readBoolean()
                )
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public enum ActionType {
        TOGGLE_GIANT,
        FIRE_BEAM,
        SPECIAL_SKILL,
        MELEE_STRIKE,
        ULTRA_SHIELD,
        TOGGLE_RED_SPHERE,
        CYCLE_COSMIC_TARGET,
        TRIGGER_COSMIC_BREACH,
        DETRANSFORM,
        CYCLE_SPACE_GEAR
    }

    public record UltraActionPayload(ActionType action) implements CustomPacketPayload {
        public static final Type<UltraActionPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath("aca_ultraman", "action"));

        public static final StreamCodec<RegistryFriendlyByteBuf, UltraActionPayload> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> buf.writeEnum(p.action),
                buf -> new UltraActionPayload(buf.readEnum(ActionType.class))
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record SwitchFormPayload(String heroId, String formId) implements CustomPacketPayload {
        public static final Type<SwitchFormPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath("aca_ultraman", "switch_form"));

        public static final StreamCodec<RegistryFriendlyByteBuf, SwitchFormPayload> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeUtf(p.heroId);
                    buf.writeUtf(p.formId);
                },
                buf -> new SwitchFormPayload(buf.readUtf(), buf.readUtf())
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record SpaceWarpPayload(String planetId) implements CustomPacketPayload {
        public static final Type<SpaceWarpPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath("aca_ultraman", "space_warp"));

        public static final StreamCodec<RegistryFriendlyByteBuf, SpaceWarpPayload> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> buf.writeUtf(p.planetId),
                buf -> new SpaceWarpPayload(buf.readUtf())
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
}
