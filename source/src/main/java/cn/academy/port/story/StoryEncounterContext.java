package cn.academy.port.story;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * Tracks active Phase 1 story encounters and exempts participants from CityDefense / O5 dispatch.
 * Pure server-side state; no client classes referenced.
 */
@EventBusSubscriber(modid = "academy")
public final class StoryEncounterContext {
    public static final String STORY_ENEMY_TAG = "academy:story_enemy";
    public static final String STORY_SESSION_TAG = "academy:story_session";
    public static final String STORY_OWNER_TAG = "academy:story_owner";

    private static final Map<UUID, UUID> ENEMY_TO_SESSION = new ConcurrentHashMap<>();
    private static final Map<UUID, UUID> PLAYER_TO_SESSION = new ConcurrentHashMap<>();
    private static final Map<UUID, Set<UUID>> SESSION_ENEMIES = new ConcurrentHashMap<>();

    private StoryEncounterContext() {}

    public static void registerEncounter(UUID playerId, UUID sessionId, Collection<UUID> enemyIds) {
        if (playerId == null || sessionId == null) return;
        PLAYER_TO_SESSION.put(playerId, sessionId);
        Set<UUID> set = SESSION_ENEMIES.computeIfAbsent(sessionId, ignored -> ConcurrentHashMap.newKeySet());
        if (enemyIds != null) {
            for (UUID id : enemyIds) {
                if (id != null) {
                    set.add(id);
                    ENEMY_TO_SESSION.put(id, sessionId);
                }
            }
        }
    }

    public static void addEnemy(UUID sessionId, UUID enemyId) {
        if (sessionId == null || enemyId == null) return;
        SESSION_ENEMIES.computeIfAbsent(sessionId, ignored -> ConcurrentHashMap.newKeySet()).add(enemyId);
        ENEMY_TO_SESSION.put(enemyId, sessionId);
    }

    public static void removeEnemy(UUID sessionId, UUID enemyId) {
        if (enemyId != null) ENEMY_TO_SESSION.remove(enemyId);
        if (sessionId != null && enemyId != null) {
            Set<UUID> set = SESSION_ENEMIES.get(sessionId);
            if (set != null) set.remove(enemyId);
        }
    }

    public static void endEncounter(UUID playerId, UUID sessionId) {
        if (playerId != null) PLAYER_TO_SESSION.remove(playerId, sessionId);
        if (sessionId != null) {
            Set<UUID> removed = SESSION_ENEMIES.remove(sessionId);
            if (removed != null) {
                for (UUID enemyId : removed) ENEMY_TO_SESSION.remove(enemyId, sessionId);
            }
        }
    }

    public static boolean isStoryEnemy(Entity entity) {
        if (entity == null) return false;
        return ENEMY_TO_SESSION.containsKey(entity.getUUID())
                || entity.getPersistentData().getBoolean(STORY_ENEMY_TAG);
    }

    public static boolean isPlayerInEncounter(UUID playerId) {
        return playerId != null && PLAYER_TO_SESSION.containsKey(playerId);
    }

    public static boolean isExempt(Entity entity) {
        if (entity == null) return false;
        return isStoryEnemy(entity) || PLAYER_TO_SESSION.containsKey(entity.getUUID());
    }

    /** True when either combatant belongs to an active story encounter; CityDefense/O5 must stand aside. */
    public static boolean isEncounterCombat(LivingEntity victim, LivingEntity attacker) {
        return isExempt(victim) || isExempt(attacker);
    }

    public static void clear() {
        ENEMY_TO_SESSION.clear();
        PLAYER_TO_SESSION.clear();
        SESSION_ENEMIES.clear();
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        clear();
    }
}
