package dev.lenovo.godzilla.sound;

import dev.lenovo.godzilla.GodzillaMod;
import dev.lenovo.godzilla.entity.KaijuVfxProfile;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

/** Registry and species/action resolver for all 36 custom Kaiju MONO sound events. */
public final class KaijuSounds {
    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(Registries.SOUND_EVENT, GodzillaMod.MOD_ID);

    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_GODZILLA = reg("roar_godzilla");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_KING_GHIDORAH = reg("roar_king_ghidorah");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_KONG = reg("roar_kong");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_SHIMO = reg("roar_shimo");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_RODAN = reg("roar_rodan");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_MOTHRA = reg("roar_mothra");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_BATTRA = reg("roar_battra");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_DESTOROYAH = reg("roar_destoroyah");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_KIRYU = reg("roar_kiryu");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_SPACEGODZILLA = reg("roar_spacegodzilla");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_GIGAN = reg("roar_gigan");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_MEGALON = reg("roar_megalon");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_ANGUIRUS = reg("roar_anguirus");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_MUTO = reg("roar_muto");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_BIOLLANTE = reg("roar_biollante");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_HEDORAH = reg("roar_hedorah");

    public static final DeferredHolder<SoundEvent, SoundEvent> STOMP_HEAVY = reg("stomp_heavy");
    public static final DeferredHolder<SoundEvent, SoundEvent> STOMP_MEDIUM = reg("stomp_medium");
    public static final DeferredHolder<SoundEvent, SoundEvent> EARTHQUAKE_SLAM = reg("earthquake_slam");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLOCK_COLLAPSE = reg("block_collapse");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRAMPLE_CRUSH = reg("trample_crush");
    public static final DeferredHolder<SoundEvent, SoundEvent> WING_FLAP_HEAVY = reg("wing_flap_heavy");
    public static final DeferredHolder<SoundEvent, SoundEvent> WING_FLAP_INSECT = reg("wing_flap_insect");
    public static final DeferredHolder<SoundEvent, SoundEvent> TAIL_WHIP_WHOOSH = reg("tail_whip_whoosh");

    public static final DeferredHolder<SoundEvent, SoundEvent> CHARGE_ENERGY = reg("charge_energy");
    public static final DeferredHolder<SoundEvent, SoundEvent> CHARGE_ICE = reg("charge_ice");
    public static final DeferredHolder<SoundEvent, SoundEvent> BEAM_ATOMIC = reg("beam_atomic");
    public static final DeferredHolder<SoundEvent, SoundEvent> BEAM_GRAVITY = reg("beam_gravity");
    public static final DeferredHolder<SoundEvent, SoundEvent> BEAM_FROST = reg("beam_frost");
    public static final DeferredHolder<SoundEvent, SoundEvent> BEAM_LASER = reg("beam_laser");
    public static final DeferredHolder<SoundEvent, SoundEvent> BEAM_ACID = reg("beam_acid");
    public static final DeferredHolder<SoundEvent, SoundEvent> SLASH_HEAVY = reg("slash_heavy");
    public static final DeferredHolder<SoundEvent, SoundEvent> GIGAN_SAW = reg("gigan_saw");
    public static final DeferredHolder<SoundEvent, SoundEvent> EMP_PULSE = reg("emp_pulse");
    public static final DeferredHolder<SoundEvent, SoundEvent> DIVINE_POLLEN = reg("divine_pollen");
    public static final DeferredHolder<SoundEvent, SoundEvent> KAIJU_HURT = reg("kaiju_hurt");

    private static DeferredHolder<SoundEvent, SoundEvent> reg(String name) {
        return SOUND_EVENTS.register(name,
                () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(GodzillaMod.MOD_ID, name)));
    }

    public static SoundEvent roarFor(String entityId) {
        if (entityId == null) return ROAR_GODZILLA.get();
        return switch (entityId) {
            case "king_ghidorah" -> ROAR_KING_GHIDORAH.get();
            case "kong" -> ROAR_KONG.get();
            case "shimo" -> ROAR_SHIMO.get();
            case "rodan" -> ROAR_RODAN.get();
            case "mothra" -> ROAR_MOTHRA.get();
            case "battra" -> ROAR_BATTRA.get();
            case "destoroyah" -> ROAR_DESTOROYAH.get();
            case "kiryu" -> ROAR_KIRYU.get();
            case "spacegodzilla" -> ROAR_SPACEGODZILLA.get();
            case "gigan" -> ROAR_GIGAN.get();
            case "megalon" -> ROAR_MEGALON.get();
            case "anguirus" -> ROAR_ANGUIRUS.get();
            case "muto" -> ROAR_MUTO.get();
            case "biollante" -> ROAR_BIOLLANTE.get();
            case "hedorah" -> ROAR_HEDORAH.get();
            default -> ROAR_GODZILLA.get();
        };
    }

    public static SoundEvent chargeFor(String entityId) {
        if ("shimo".equals(entityId) || "kiryu".equals(entityId)) {
            return CHARGE_ICE.get();
        }
        return CHARGE_ENERGY.get();
    }

    public static SoundEvent beamFor(String entityId, KaijuVfxProfile.Style style) {
        if (style == KaijuVfxProfile.Style.DIVINE_POLLEN) {
            return DIVINE_POLLEN.get();
        }
        if (style == KaijuVfxProfile.Style.PARABOLIC_STREAM || "biollante".equals(entityId) || "hedorah".equals(entityId)) {
            return BEAM_ACID.get();
        }
        if ("shimo".equals(entityId) || "kiryu".equals(entityId)) {
            return BEAM_FROST.get();
        }
        if ("king_ghidorah".equals(entityId) || "megalon".equals(entityId)) {
            return BEAM_GRAVITY.get();
        }
        if ("destoroyah".equals(entityId) || "spacegodzilla".equals(entityId)
                || "gigan".equals(entityId) || "battra".equals(entityId)) {
            return BEAM_LASER.get();
        }
        return BEAM_ATOMIC.get();
    }

    public static SoundEvent stompFor(String entityId) {
        return switch (entityId == null ? "" : entityId) {
            case "godzilla", "king_ghidorah", "shimo", "biollante", "destoroyah", "kiryu", "spacegodzilla" ->
                    STOMP_HEAVY.get();
            default -> STOMP_MEDIUM.get();
        };
    }

    public static SoundEvent wingFlapFor(String entityId) {
        if ("mothra".equals(entityId) || "battra".equals(entityId)) {
            return WING_FLAP_INSECT.get();
        }
        return WING_FLAP_HEAVY.get();
    }

    private KaijuSounds() {}
}
