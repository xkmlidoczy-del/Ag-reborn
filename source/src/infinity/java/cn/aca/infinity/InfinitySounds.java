package cn.aca.infinity;

import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Sound registry for ACA Infinity Gauntlet, six Infinity Stones, and Sanctuary II flagship. */
public final class InfinitySounds {
    private static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, AcaInfinity.ID);

    public static final Supplier<SoundEvent> GAUNTLET_EQUIP = reg("gauntlet_equip");
    public static final Supplier<SoundEvent> GAUNTLET_UNEQUIP = reg("gauntlet_unequip");
    public static final Supplier<SoundEvent> STONE_SOCKET = reg("stone_socket");
    public static final Supplier<SoundEvent> STONE_UNSOCKET = reg("stone_unsocket");
    public static final Supplier<SoundEvent> STONE_SELECT = reg("stone_select");
    public static final Supplier<SoundEvent> WHEEL_HOVER = reg("wheel_hover");
    public static final Supplier<SoundEvent> WHEEL_TOGGLE = reg("wheel_toggle");
    public static final Supplier<SoundEvent> SPACE_WARP = reg("space_warp");
    public static final Supplier<SoundEvent> SPACE_ESCAPE = reg("space_escape");
    public static final Supplier<SoundEvent> REALITY_WARP = reg("reality_warp");
    public static final Supplier<SoundEvent> POWER_SMASH = reg("power_smash");
    public static final Supplier<SoundEvent> POWER_WRATH = reg("power_wrath");
    public static final Supplier<SoundEvent> MIND_BEAM = reg("mind_beam");
    public static final Supplier<SoundEvent> MIND_COMMAND = reg("mind_command");
    public static final Supplier<SoundEvent> TIME_DOME = reg("time_dome");
    public static final Supplier<SoundEvent> TIME_REWIND = reg("time_rewind");
    public static final Supplier<SoundEvent> TIME_SHATTER = reg("time_shatter");
    public static final Supplier<SoundEvent> SOUL_MARK = reg("soul_mark");
    public static final Supplier<SoundEvent> SOUL_SAVE = reg("soul_save");
    public static final Supplier<SoundEvent> SNAP = reg("snap");
    public static final Supplier<SoundEvent> SHIP_DEPLOY = reg("ship_deploy");
    public static final Supplier<SoundEvent> SHIP_TOGGLE = reg("ship_toggle");
    public static final Supplier<SoundEvent> SHIP_CANNON = reg("ship_cannon");
    public static final Supplier<SoundEvent> SHIP_RAIN_FIRE = reg("ship_rain_fire");
    public static final Supplier<SoundEvent> SHIP_MISSILE = reg("ship_missile");
    public static final Supplier<SoundEvent> SHIP_ORDNANCE_EXPLODE = reg("ship_ordnance_explode");
    public static final Supplier<SoundEvent> SHIP_REPAIR = reg("ship_repair");
    public static final Supplier<SoundEvent> SHIP_HURT = reg("ship_hurt");
    public static final Supplier<SoundEvent> SHIP_EXPLODE = reg("ship_explode");

    private InfinitySounds() {}

    static void register(IEventBus modBus) {
        SOUNDS.register(modBus);
    }

    private static Supplier<SoundEvent> reg(String path) {
        return SOUNDS.register(path, () -> SoundEvent.createVariableRangeEvent(AcaInfinity.id(path)));
    }
}
