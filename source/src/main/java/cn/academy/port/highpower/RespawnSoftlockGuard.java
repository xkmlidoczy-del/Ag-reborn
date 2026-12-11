package cn.academy.port.highpower;

import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * Tracks exact {@link ServerPlayer} instances whose {@code die()} ran past cancellation and
 * dispatched a kill packet, so {@code PERFORM_RESPAWN} does not silently stall if health later becomes positive.
 */
@EventBusSubscriber(modid = "academy")
public final class RespawnSoftlockGuard {
    private static final Map<Object, WeakReference<Object>> PENDING_DEATH =
            Collections.synchronizedMap(new WeakHashMap<>());

    private RespawnSoftlockGuard() {}

    public static void markCommittedDeath(ServerPlayer player) {
        markIdentity(player);
    }

    public static boolean consumePendingDeath(ServerPlayer player) {
        return consumeIdentity(player);
    }

    public static void clear(ServerPlayer player) {
        clearIdentity(player);
    }

    public static void markIdentity(Object key) {
        if (key != null) PENDING_DEATH.put(key, new WeakReference<>(key));
    }

    public static boolean consumeIdentity(Object key) {
        if (key == null) return false;
        WeakReference<Object> ref = PENDING_DEATH.get(key);
        if (ref == null || ref.get() != key) return false;
        PENDING_DEATH.remove(key);
        return true;
    }

    public static void clearIdentity(Object key) {
        if (key != null) {
            WeakReference<Object> ref = PENDING_DEATH.get(key);
            if (ref != null && ref.get() == key) PENDING_DEATH.remove(key);
        }
    }

    @SubscribeEvent
    public static void clone(PlayerEvent.Clone event) {
        clearIdentity(event.getOriginal());
        clearIdentity(event.getEntity());
    }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        clearIdentity(event.getEntity());
    }

    @SubscribeEvent
    public static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        clearIdentity(event.getEntity());
    }
}
