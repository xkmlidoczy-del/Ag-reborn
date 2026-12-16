package cn.academy.port.arsenal;

import cn.academy.port.arsenal.compat.BioHumArsenalBridge;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class ArsenalPayloads {
    public static Consumer<VfxCue> CLIENT_VFX_HANDLER = cue -> {};
    public static Consumer<RadarSync> CLIENT_RADAR_HANDLER = sync -> {};
    public static Consumer<ShieldSync> CLIENT_SHIELD_HANDLER = sync -> {};
    public static Consumer<RiderFormSync> CLIENT_RIDER_FORM_HANDLER = sync -> {};
    public static Consumer<RiderKickSync> CLIENT_RIDER_KICK_HANDLER = sync -> {};
    public static ServerActionHandler SERVER_ACTION_HANDLER = (player, action) -> {};

    @FunctionalInterface
    public interface ServerActionHandler {
        void handle(ServerPlayer player, StationAction action);
    }

    public record VfxCue(String kind, Vec3 from, Vec3 to, float radius, int durationTicks, int primaryRgb, int accentRgb)
            implements CustomPacketPayload {
        public static final Type<VfxCue> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("academy", "arsenal_vfx"));
        public static final StreamCodec<RegistryFriendlyByteBuf, VfxCue> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeUtf(p.kind, 48);
                    buf.writeDouble(p.from.x); buf.writeDouble(p.from.y); buf.writeDouble(p.from.z);
                    buf.writeDouble(p.to.x); buf.writeDouble(p.to.y); buf.writeDouble(p.to.z);
                    buf.writeFloat(p.radius);
                    buf.writeVarInt(p.durationTicks);
                    buf.writeInt(p.primaryRgb);
                    buf.writeInt(p.accentRgb);
                },
                buf -> new VfxCue(
                        buf.readUtf(48),
                        new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
                        new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
                        buf.readFloat(),
                        buf.readVarInt(),
                        buf.readInt(),
                        buf.readInt()
                )
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record RadarSync(List<BioHumArsenalBridge.RadarTarget> targets) implements CustomPacketPayload {
        public static final Type<RadarSync> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("academy", "arsenal_radar"));
        public static final StreamCodec<RegistryFriendlyByteBuf, RadarSync> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.targets.size());
                    for (var t : p.targets) {
                        buf.writeVarInt(t.entityId());
                        buf.writeUtf(t.name(), 64);
                        buf.writeVarInt(t.tierRank());
                        buf.writeFloat(t.healthFrac());
                        buf.writeFloat(t.shieldFrac());
                        buf.writeBoolean(t.windupActive());
                        buf.writeUtf(t.castingId(), 48);
                        buf.writeDouble(t.x()); buf.writeDouble(t.y()); buf.writeDouble(t.z());
                    }
                },
                buf -> {
                    int n = buf.readVarInt();
                    List<BioHumArsenalBridge.RadarTarget> list = new ArrayList<>(Math.min(n, 16));
                    for (int i = 0; i < n; i++) {
                        list.add(new BioHumArsenalBridge.RadarTarget(
                                buf.readVarInt(), buf.readUtf(64), buf.readVarInt(),
                                buf.readFloat(), buf.readFloat(), buf.readBoolean(),
                                buf.readUtf(48), buf.readDouble(), buf.readDouble(), buf.readDouble()
                        ));
                    }
                    return new RadarSync(list);
                }
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record ShieldSync(double shield, double maxShield, int drPercent, String suitId, int skillCooldownTicks)
            implements CustomPacketPayload {
        public ShieldSync(double shield, double maxShield) {
            this(shield, maxShield, 0, "", 0);
        }

        public static final Type<ShieldSync> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("academy", "arsenal_shield"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ShieldSync> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeDouble(p.shield);
                    buf.writeDouble(p.maxShield);
                    buf.writeVarInt(p.drPercent);
                    buf.writeUtf(p.suitId == null ? "" : p.suitId, 48);
                    buf.writeVarInt(p.skillCooldownTicks);
                },
                buf -> new ShieldSync(buf.readDouble(), buf.readDouble(), buf.readVarInt(), buf.readUtf(48), buf.readVarInt())
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record StationAction(BlockPos pos, String action, String arg, int page) implements CustomPacketPayload {
        public static final Type<StationAction> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("academy", "arsenal_action"));
        public static final StreamCodec<RegistryFriendlyByteBuf, StationAction> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeBlockPos(p.pos);
                    buf.writeUtf(p.action, 32);
                    buf.writeUtf(p.arg, 64);
                    buf.writeVarInt(p.page);
                },
                buf -> new StationAction(buf.readBlockPos(), buf.readUtf(32), buf.readUtf(64), buf.readVarInt())
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record RiderFormSync(int entityId, boolean active) implements CustomPacketPayload {
        public static final Type<RiderFormSync> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("academy", "arsenal_rider_form"));
        public static final StreamCodec<RegistryFriendlyByteBuf, RiderFormSync> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.entityId);
                    buf.writeBoolean(p.active);
                },
                buf -> new RiderFormSync(buf.readVarInt(), buf.readBoolean())
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /**
     * V6.4 Six-Act Canon Reiwa Zero-One RISING IMPACT Tokusatsu Choreography Sync:
     * phase:
     *   0 = ACT1_LAUNCH_VAULT
     *   1 = ACT2_ZEA_APEX (0.50s hover + Progrise Key push + Zea trajectory polyline + faceted origami Giant Hopper)
     *   2 = ACT3A_AIR_RICOCHET_1 (First lateral mid-air hexagonal pad kick-off)
     *   3 = ACT3B_AIR_RICOCHET_2 (Z-shaped second mid-air hexagonal pad kick-off when distance > 10.0m)
     *   4 = ACT4_SPEAR_DIVE (52-deg controlled homing spear dive + 3-frame optical skeletal afterimages)
     *   5 = ACT5_DRILL_LOCK (0.50s chest-contact spiral armor-break drill lock + 3 shattering hex rings)
     *   6 = ACT6A_PIERCE_LAND (Deceleration slide one-knee crouch + heavy industrial "01 // RISING IMPACT" banner + 8% letterbox)
     *   7 = ACT6B_VAULT_LAND (Terrain-safe 360-deg backward acrobatic vault flip + crouch landing)
     *   8 = PHASE_CANCEL_END (Early combat action-cancel during Act 6 recovery)
     */
    public record RiderKickSync(
            int entityId,
            int targetId,
            int phase,
            Vec3 origin,
            Vec3 targetPos,
            Vec3 auxPos,
            int flags
    ) implements CustomPacketPayload {
        public static final int PHASE_LAUNCH_VAULT = 0;
        public static final int PHASE_ZEA_APEX = 1;
        public static final int PHASE_AIR_RICOCHET_1 = 2;
        public static final int PHASE_AIR_RICOCHET_2 = 3;
        public static final int PHASE_SPEAR_DIVE = 4;
        public static final int PHASE_DRILL_LOCK = 5;
        public static final int PHASE_HIT_STOP = PHASE_DRILL_LOCK;
        public static final int PHASE_PIERCE_LAND = 6;
        public static final int PHASE_VAULT_LAND = 7;
        public static final int PHASE_CANCEL_END = 8;

        public static final int FLAG_FAST_MODE = 1;
        public static final int FLAG_DUAL_RICOCHET = 2;
        public static final int FLAG_CINEMA_LETTERBOX = 4;

        public RiderKickSync(int entityId, int targetId, int phase, Vec3 origin, Vec3 targetPos) {
            this(entityId, targetId, phase, origin, targetPos, targetPos, 0);
        }

        public boolean fastMode() {
            return (flags & FLAG_FAST_MODE) != 0;
        }

        public boolean dualRicochet() {
            return (flags & FLAG_DUAL_RICOCHET) != 0;
        }

        public boolean cinemaLetterbox() {
            return (flags & FLAG_CINEMA_LETTERBOX) != 0;
        }

        public int phaseDurationTicks() {
            return (flags >>> 8) & 0xFF;
        }

        public static int packFlags(boolean fastMode, boolean dualRicochet, boolean cinemaLetterbox, int phaseDurationTicks) {
            int f = 0;
            if (fastMode) f |= FLAG_FAST_MODE;
            if (dualRicochet) f |= FLAG_DUAL_RICOCHET;
            if (cinemaLetterbox) f |= FLAG_CINEMA_LETTERBOX;
            f |= ((Math.max(0, Math.min(255, phaseDurationTicks))) << 8);
            return f;
        }

        public static final Type<RiderKickSync> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath("academy", "arsenal_rider_kick"));
        public static final StreamCodec<RegistryFriendlyByteBuf, RiderKickSync> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.entityId);
                    buf.writeVarInt(p.targetId);
                    buf.writeVarInt(p.phase);
                    buf.writeDouble(p.origin.x); buf.writeDouble(p.origin.y); buf.writeDouble(p.origin.z);
                    buf.writeDouble(p.targetPos.x); buf.writeDouble(p.targetPos.y); buf.writeDouble(p.targetPos.z);
                    buf.writeDouble(p.auxPos.x); buf.writeDouble(p.auxPos.y); buf.writeDouble(p.auxPos.z);
                    buf.writeVarInt(p.flags);
                },
                buf -> new RiderKickSync(
                        buf.readVarInt(),
                        buf.readVarInt(),
                        buf.readVarInt(),
                        new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
                        new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
                        new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
                        buf.readVarInt()
                )
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var reg = event.registrar("1");
        reg.playToClient(VfxCue.TYPE, VfxCue.CODEC, (payload, ctx) -> CLIENT_VFX_HANDLER.accept(payload));
        reg.playToClient(RadarSync.TYPE, RadarSync.CODEC, (payload, ctx) -> CLIENT_RADAR_HANDLER.accept(payload));
        reg.playToClient(ShieldSync.TYPE, ShieldSync.CODEC, (payload, ctx) -> CLIENT_SHIELD_HANDLER.accept(payload));
        reg.playToClient(RiderFormSync.TYPE, RiderFormSync.CODEC, (payload, ctx) -> CLIENT_RIDER_FORM_HANDLER.accept(payload));
        reg.playToClient(RiderKickSync.TYPE, RiderKickSync.CODEC, (payload, ctx) -> CLIENT_RIDER_KICK_HANDLER.accept(payload));
        reg.playToServer(StationAction.TYPE, StationAction.CODEC, (payload, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) {
                SERVER_ACTION_HANDLER.handle(sp, payload);
            }
        });
    }

    public static void broadcastRiderKick(ServerLevel level, net.minecraft.world.entity.Entity kicker,
                                          int targetId, int phase, Vec3 origin, Vec3 targetPos) {
        broadcastRiderKick(level, kicker, targetId, phase, origin, targetPos, targetPos, 0);
    }

    public static void broadcastRiderKick(ServerLevel level, net.minecraft.world.entity.Entity kicker,
                                          int targetId, int phase, Vec3 origin, Vec3 targetPos,
                                          Vec3 auxPos, int flags) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(kicker,
                new RiderKickSync(kicker.getId(), targetId, phase, origin, targetPos, auxPos, flags));
    }

    public static void broadcastVfx(ServerLevel level, String kind, Vec3 from, Vec3 to, float radius, int duration, int primaryRgb, int accentRgb) {
        PacketDistributor.sendToPlayersNear(level, null, from.x, from.y, from.z, Math.max(48.0, radius + 36.0),
                new VfxCue(kind, from, to, radius, duration, primaryRgb, accentRgb));
    }

    public static void sendVfxToPlayer(ServerPlayer player, String kind, Vec3 from, Vec3 to, float radius, int duration, int primaryRgb, int accentRgb) {
        PacketDistributor.sendToPlayer(player, new VfxCue(kind, from, to, radius, duration, primaryRgb, accentRgb));
    }

    private ArsenalPayloads() {}
}
