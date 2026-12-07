package cn.aca.domain67;

import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Sound registry for ACA Domain 67 diner expansion, cursed logs, and Black Flash impacts. */
public final class Domain67Sounds {
    private static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, AcaDomain67.ID);

    public static final Supplier<SoundEvent> CIRCUS_FANFARE = reg("circus_fanfare");
    public static final Supplier<SoundEvent> DOMAIN_EXPAND = reg("domain_expand");
    public static final Supplier<SoundEvent> OMNI_LOG_CAST = reg("omni_log_cast");
    public static final Supplier<SoundEvent> BENTO_HEAL = reg("bento_heal");
    public static final Supplier<SoundEvent> LOG_SLAM = reg("log_slam");
    public static final Supplier<SoundEvent> LOG_HIT = reg("log_hit");
    public static final Supplier<SoundEvent> BLACK_FLASH = reg("black_flash");

    private Domain67Sounds() {}

    static void register(IEventBus modBus) {
        SOUNDS.register(modBus);
    }

    private static Supplier<SoundEvent> reg(String path) {
        return SOUNDS.register(path, () -> SoundEvent.createVariableRangeEvent(AcaDomain67.id(path)));
    }
}
