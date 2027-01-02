package cn.academy.port.story;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityMobGriefingEvent;

/**
 * Protects Academy City (academy:story_city_map) and active story encounters from
 * titanecology terrain spread:
 * 1) Mob entities go through EventHooks.canEntityGrief -> blocked via EntityMobGriefingEvent;
 * 2) Non-Mob EcoColonyNodeEntity bypasses canEntityGrief and reads RULE_MOBGRIEFING directly ->
 *    prevented from spawning/spreading inside academy:story_city_map via EntityJoinLevelEvent.
 */
@EventBusSubscriber(modid = "academy")
public final class CitySpreadGuard {
    public static final String CITY_DIM = "academy:story_city_map";

    private CitySpreadGuard() {}

    public static boolean isProtectedDimension(Level level) {
        return level != null && CITY_DIM.equals(level.dimension().location().toString());
    }

    public static boolean isTitanEcologyEntity(Entity entity) {
        if (entity == null) return false;
        String cls = entity.getClass().getName();
        return cls.startsWith("dev.titanecology.");
    }

    public static boolean isColonyNode(Entity entity) {
        if (entity == null) return false;
        return entity.getClass().getName().equals("dev.titanecology.EcoColonyNodeEntity");
    }

    public static boolean shouldBlockGrief(Level level, Entity entity) {
        if (entity == null || !isTitanEcologyEntity(entity)) return false;
        return isProtectedDimension(level) || StoryEncounterContext.isExempt(entity);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMobGriefing(EntityMobGriefingEvent event) {
        if (shouldBlockGrief(event.getEntity() == null ? null : event.getEntity().level(), event.getEntity())) {
            event.setCanGrief(false);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        Entity entity = event.getEntity();
        if (entity == null || event.getLevel().isClientSide()) return;
        if (isProtectedDimension(event.getLevel()) && isColonyNode(entity) && !(entity instanceof Mob)) {
            event.setCanceled(true);
        }
    }
}
