package cn.acamech;

import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Sound registry for ACA Mech chassis movement, hydraulics, weapons, and maintenance. */
public final class MechSounds {
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, MechMod.ID);

    public static final Supplier<SoundEvent> DEPLOY = reg("deploy");
    public static final Supplier<SoundEvent> STEP = reg("step");
    public static final Supplier<SoundEvent> LAND = reg("land");
    public static final Supplier<SoundEvent> HURT = reg("hurt");
    public static final Supplier<SoundEvent> DEATH = reg("death");
    public static final Supplier<SoundEvent> CHARGE = reg("charge");
    public static final Supplier<SoundEvent> REPAIR = reg("repair");
    public static final Supplier<SoundEvent> SERVO_EXTEND = reg("servo_extend");
    public static final Supplier<SoundEvent> SERVO_RETRACT = reg("servo_retract");
    public static final Supplier<SoundEvent> LOCKON = reg("lockon");
    public static final Supplier<SoundEvent> ABORT = reg("abort");
    public static final Supplier<SoundEvent> HYDRAULIC_PUNCH = reg("hydraulic_punch");
    public static final Supplier<SoundEvent> HYDRAULIC_HIT = reg("hydraulic_hit");
    public static final Supplier<SoundEvent> SWEEP_SLASH = reg("sweep_slash");
    public static final Supplier<SoundEvent> SWEEP_HIT = reg("sweep_hit");
    public static final Supplier<SoundEvent> WING_GUST = reg("wing_gust");
    public static final Supplier<SoundEvent> WING_HIT = reg("wing_hit");
    public static final Supplier<SoundEvent> PULSE_FIRE = reg("pulse_fire");
    public static final Supplier<SoundEvent> PULSE_IMPACT = reg("pulse_impact");
    public static final Supplier<SoundEvent> BEAM_NEEDLE = reg("beam_needle");
    public static final Supplier<SoundEvent> BEAM_CONVERGENCE = reg("beam_convergence");
    public static final Supplier<SoundEvent> BEAM_HIT = reg("beam_hit");

    private MechSounds() {}

    static void register(IEventBus modBus) {
        SOUNDS.register(modBus);
    }

    private static Supplier<SoundEvent> reg(String path) {
        return SOUNDS.register(path, () -> SoundEvent.createVariableRangeEvent(MechMod.id(path)));
    }
}
