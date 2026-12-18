package cn.academy.port.client.city.o5;

import cn.academy.port.city.defense.O5OperativeEntity;
import it.unimi.dsi.fastutil.ints.Int2LongMap;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import net.minecraft.client.Minecraft;

public final class O5CombatVisuals {
    private static final Int2LongMap LAST_CONTACT = new Int2LongOpenHashMap();

    static {
        LAST_CONTACT.defaultReturnValue(-1000L);
    }

    private O5CombatVisuals() {}

    public static void recordContact(int ownerId, long tick) {
        LAST_CONTACT.put(ownerId, tick);
    }

    public static void clear() {
        LAST_CONTACT.clear();
    }

    public static float contactAge(int owner, double now) {
        var level = Minecraft.getInstance().level;
        if (level != null && level.getEntity(owner) instanceof O5OperativeEntity e) {
            return (float) (now - e.contactTick());
        }
        long recorded = LAST_CONTACT.get(owner);
        return recorded < 0 ? 100f : (float) (now - recorded);
    }
}
