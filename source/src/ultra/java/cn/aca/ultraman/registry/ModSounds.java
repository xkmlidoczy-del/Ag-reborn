package cn.aca.ultraman.registry;

import cn.aca.ultraman.core.UltraHeroSpec;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * ACA-Ultraman 实录音效与语音注册表：
 * 12 位奥特曼（含多形态专属变身/光线/战吼）、15 种怪兽叫声与动作、红球与跨宇宙星际音效。
 * V20 新增角色/形态/原型没有独立录音时，由 transformFor/beamFor/kiaiFor/specialFor 回落到同系列既有音效。
 */
public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(Registries.SOUND_EVENT, "aca_ultraman");

    // === 12 位奥特曼 + 多形态专属变身音效 (22) ===
    public static final DeferredHolder<SoundEvent, SoundEvent> TRANSFORM_ULTRAMAN = reg("transform_ultraman");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRANSFORM_SEVEN = reg("transform_seven");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRANSFORM_TARO = reg("transform_taro");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRANSFORM_MEBIUS = reg("transform_mebius");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRANSFORM_MEBIUS_BRAVE = reg("transform_mebius_brave");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRANSFORM_ZERO = reg("transform_zero");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRANSFORM_ZERO_ULTIMATE = reg("transform_zero_ultimate");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRANSFORM_JONEUS = reg("transform_joneus");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRANSFORM_TITUS = reg("transform_titus");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRANSFORM_ORB = reg("transform_orb");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRANSFORM_ORB_BURNMITE = reg("transform_orb_burnmite");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRANSFORM_ORB_HURRICANE = reg("transform_orb_hurricane");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRANSFORM_ORB_ORIGIN = reg("transform_orb_origin");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRANSFORM_Z = reg("transform_z");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRANSFORM_Z_BETA = reg("transform_z_beta");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRANSFORM_Z_GAMMA = reg("transform_z_gamma");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRANSFORM_Z_DELTA = reg("transform_z_delta");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRANSFORM_TIGA = reg("transform_tiga");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRANSFORM_TIGA_GLITTER = reg("transform_tiga_glitter");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRANSFORM_GAIA = reg("transform_gaia");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRANSFORM_GAIA_SUPREME = reg("transform_gaia_supreme");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRANSFORM_BELIAL = reg("transform_belial");

    // === 12 位奥特曼必杀光线音效 (12) ===
    public static final DeferredHolder<SoundEvent, SoundEvent> BEAM_ULTRAMAN = reg("beam_ultraman");
    public static final DeferredHolder<SoundEvent, SoundEvent> BEAM_SEVEN = reg("beam_seven");
    public static final DeferredHolder<SoundEvent, SoundEvent> BEAM_TARO = reg("beam_taro");
    public static final DeferredHolder<SoundEvent, SoundEvent> BEAM_MEBIUS = reg("beam_mebius");
    public static final DeferredHolder<SoundEvent, SoundEvent> BEAM_ZERO = reg("beam_zero");
    public static final DeferredHolder<SoundEvent, SoundEvent> BEAM_JONEUS = reg("beam_joneus");
    public static final DeferredHolder<SoundEvent, SoundEvent> BEAM_TITUS = reg("beam_titus");
    public static final DeferredHolder<SoundEvent, SoundEvent> BEAM_ORB = reg("beam_orb");
    public static final DeferredHolder<SoundEvent, SoundEvent> BEAM_Z = reg("beam_z");
    public static final DeferredHolder<SoundEvent, SoundEvent> BEAM_TIGA = reg("beam_tiga");
    public static final DeferredHolder<SoundEvent, SoundEvent> BEAM_GAIA = reg("beam_gaia");
    public static final DeferredHolder<SoundEvent, SoundEvent> BEAM_BELIAL = reg("beam_belial");

    // === 奥特曼战吼/台词/专属派生 (8) ===
    public static final DeferredHolder<SoundEvent, SoundEvent> KIAI_ULTRAMAN = reg("kiai_ultraman");
    public static final DeferredHolder<SoundEvent, SoundEvent> KIAI_SEVEN = reg("kiai_seven");
    public static final DeferredHolder<SoundEvent, SoundEvent> KIAI_TARO = reg("kiai_taro");
    public static final DeferredHolder<SoundEvent, SoundEvent> KIAI_ZERO = reg("kiai_zero");
    public static final DeferredHolder<SoundEvent, SoundEvent> KIAI_TIGA = reg("kiai_tiga");
    public static final DeferredHolder<SoundEvent, SoundEvent> KIAI_GAIA = reg("kiai_gaia");
    public static final DeferredHolder<SoundEvent, SoundEvent> VOICE_ORB_KAI = reg("voice_orb_kai");
    public static final DeferredHolder<SoundEvent, SoundEvent> SPECIAL_MEBIUS_BLADE = reg("special_mebius_blade");

    // === 15 种怪兽专属咆哮 (15) ===
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_BALTAN = reg("roar_baltan");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_ZETTON = reg("roar_zetton");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_BELIAL_BOSS = reg("roar_belial_boss");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_GOMORA = reg("roar_gomora");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_ELEKING = reg("roar_eleking");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_GOLZA = reg("roar_golza");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_KYRIELOID = reg("roar_kyrieloid");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_KING_JOE = reg("roar_king_joe");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_RED_KING = reg("roar_red_king");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_HELLA_MECH = reg("roar_hella_mech");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_TWIN_TAIL = reg("roar_twin_tail");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_GUDON = reg("roar_gudon");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_MAGA_OROCHI = reg("roar_maga_orochi");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_ZEPPANDON = reg("roar_zeppandon");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR_EX_RED_KING = reg("roar_ex_red_king");

    // === 变身器/红球/宇宙跃迁/战斗/特摄爆炸 (38) ===
    public static final DeferredHolder<SoundEvent, SoundEvent> DEHENSHIN = reg("dehenshin");
    public static final DeferredHolder<SoundEvent, SoundEvent> COLOR_TIMER_BEEP = reg("color_timer_beep");
    public static final DeferredHolder<SoundEvent, SoundEvent> RED_SPHERE_ENTER = reg("red_sphere_enter");
    public static final DeferredHolder<SoundEvent, SoundEvent> RED_SPHERE_EXIT = reg("red_sphere_exit");
    public static final DeferredHolder<SoundEvent, SoundEvent> RED_SPHERE_GEAR = reg("red_sphere_gear");
    public static final DeferredHolder<SoundEvent, SoundEvent> GIANT_STOMP = reg("giant_stomp");
    public static final DeferredHolder<SoundEvent, SoundEvent> EMERGENCY_SHRINK = reg("emergency_shrink");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENERGY_RECHARGE = reg("energy_recharge");
    public static final DeferredHolder<SoundEvent, SoundEvent> COSMIC_LOCK = reg("cosmic_lock");
    public static final DeferredHolder<SoundEvent, SoundEvent> COSMIC_WARP_WHOOSH = reg("cosmic_warp_whoosh");
    public static final DeferredHolder<SoundEvent, SoundEvent> COSMIC_ARRIVAL = reg("cosmic_arrival");
    public static final DeferredHolder<SoundEvent, SoundEvent> ALTAR_UNLOCK = reg("altar_unlock");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOLAR_CRYSTAL = reg("solar_crystal");

    public static final DeferredHolder<SoundEvent, SoundEvent> QTE_RESONANCE = reg("qte_resonance");
    public static final DeferredHolder<SoundEvent, SoundEvent> MELEE_PUNCH = reg("melee_punch");
    public static final DeferredHolder<SoundEvent, SoundEvent> MELEE_SLASH = reg("melee_slash");
    public static final DeferredHolder<SoundEvent, SoundEvent> QTE_FINISHER_POWER = reg("qte_finisher_power");
    public static final DeferredHolder<SoundEvent, SoundEvent> QTE_FINISHER_BLADE = reg("qte_finisher_blade");
    public static final DeferredHolder<SoundEvent, SoundEvent> QTE_FINISHER_DARK = reg("qte_finisher_dark");
    public static final DeferredHolder<SoundEvent, SoundEvent> QTE_FINISHER_BALANCED = reg("qte_finisher_balanced");

    public static final DeferredHolder<SoundEvent, SoundEvent> SPECIAL_BOOMERANG = reg("special_boomerang");
    public static final DeferredHolder<SoundEvent, SoundEvent> SPECIAL_SLUGGER = reg("special_slugger");
    public static final DeferredHolder<SoundEvent, SoundEvent> SPECIAL_METEOR = reg("special_meteor");
    public static final DeferredHolder<SoundEvent, SoundEvent> SPECIAL_CRESCENT = reg("special_crescent");
    public static final DeferredHolder<SoundEvent, SoundEvent> SPECIAL_FIREBALL = reg("special_fireball");
    public static final DeferredHolder<SoundEvent, SoundEvent> SPECIAL_HOMING = reg("special_homing");
    public static final DeferredHolder<SoundEvent, SoundEvent> SPECIAL_FREEZE = reg("special_freeze");
    public static final DeferredHolder<SoundEvent, SoundEvent> SPECIAL_NOVA = reg("special_nova");
    public static final DeferredHolder<SoundEvent, SoundEvent> SPECIAL_DARK_VOLLEY = reg("special_dark_volley");
    public static final DeferredHolder<SoundEvent, SoundEvent> ULTRA_BARRIER = reg("ultra_barrier");
    public static final DeferredHolder<SoundEvent, SoundEvent> BARRIER_REFLECT = reg("barrier_reflect");
    public static final DeferredHolder<SoundEvent, SoundEvent> SLUGGER_CATCH = reg("slugger_catch");

    public static final DeferredHolder<SoundEvent, SoundEvent> KAIJU_BEAM_FIRE = reg("kaiju_beam_fire");
    public static final DeferredHolder<SoundEvent, SoundEvent> BEAM_IMPACT = reg("beam_impact");
    public static final DeferredHolder<SoundEvent, SoundEvent> KAIJU_DEATH_SPARK = reg("kaiju_death_spark");
    public static final DeferredHolder<SoundEvent, SoundEvent> KAIJU_DEATH_BOOM = reg("kaiju_death_boom");
    public static final DeferredHolder<SoundEvent, SoundEvent> ZETTON_TELEPORT = reg("zetton_teleport");
    public static final DeferredHolder<SoundEvent, SoundEvent> BALTAN_LAUGH = reg("baltan_laugh");

    private ModSounds() {}

    private static DeferredHolder<SoundEvent, SoundEvent> reg(String id) {
        return SOUND_EVENTS.register(id, () -> SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath("aca_ultraman", id)));
    }

    public static SoundEvent transformFor(String heroId, String formId) {
        if (heroId == null) return TRANSFORM_ULTRAMAN.get();
        String fid = formId == null ? "" : formId;
        return switch (heroId) {
            case "seven" -> TRANSFORM_SEVEN.get();
            case "taro" -> TRANSFORM_TARO.get();
            case "mebius" -> "brave".equals(fid) ? TRANSFORM_MEBIUS_BRAVE.get() : TRANSFORM_MEBIUS.get();
            case "zero" -> "ultimate".equals(fid) ? TRANSFORM_ZERO_ULTIMATE.get() : TRANSFORM_ZERO.get();
            case "joneus" -> TRANSFORM_JONEUS.get();
            case "titus" -> TRANSFORM_TITUS.get();
            case "orb" -> switch (fid) {
                case "burnmite" -> TRANSFORM_ORB_BURNMITE.get();
                case "hurricane_slash" -> TRANSFORM_ORB_HURRICANE.get();
                case "origin" -> TRANSFORM_ORB_ORIGIN.get();
                default -> TRANSFORM_ORB.get();
            };
            case "z" -> switch (fid) {
                case "beta_smash" -> TRANSFORM_Z_BETA.get();
                case "gamma_future" -> TRANSFORM_Z_GAMMA.get();
                case "delta_rise_claw" -> TRANSFORM_Z_DELTA.get();
                default -> TRANSFORM_Z.get();
            };
            case "tiga" -> "glitter".equals(fid) ? TRANSFORM_TIGA_GLITTER.get() : TRANSFORM_TIGA.get();
            case "gaia" -> "supreme".equals(fid) ? TRANSFORM_GAIA_SUPREME.get() : TRANSFORM_GAIA.get();
            case "belial" -> TRANSFORM_BELIAL.get();
            default -> TRANSFORM_ULTRAMAN.get();
        };
    }

    public static SoundEvent beamFor(String heroId) {
        if (heroId == null) return BEAM_ULTRAMAN.get();
        return switch (heroId) {
            case "seven" -> BEAM_SEVEN.get();
            case "taro" -> BEAM_TARO.get();
            case "mebius" -> BEAM_MEBIUS.get();
            case "zero" -> BEAM_ZERO.get();
            case "joneus" -> BEAM_JONEUS.get();
            case "titus" -> BEAM_TITUS.get();
            case "orb" -> BEAM_ORB.get();
            case "z" -> BEAM_Z.get();
            case "tiga" -> BEAM_TIGA.get();
            case "gaia" -> BEAM_GAIA.get();
            case "belial" -> BEAM_BELIAL.get();
            default -> BEAM_ULTRAMAN.get();
        };
    }

    public static SoundEvent kiaiFor(String heroId) {
        // 无专属战吼录音的角色（mebius/joneus/titus/orb/z/belial 及 V20 新增 7 位）
        // 统一回落到初代战吼，绝不能落到 MELEE_PUNCH 这种打击音上。
        if (heroId == null) return KIAI_ULTRAMAN.get();
        return switch (heroId) {
            case "ultraman" -> KIAI_ULTRAMAN.get();
            case "seven" -> KIAI_SEVEN.get();
            case "taro" -> KIAI_TARO.get();
            case "zero" -> KIAI_ZERO.get();
            case "tiga" -> KIAI_TIGA.get();
            case "gaia" -> KIAI_GAIA.get();
            default -> KIAI_ULTRAMAN.get();
        };
    }

    public static SoundEvent specialFor(UltraHeroSpec.UltraFormSpec form) {
        if (form == null) return SPECIAL_CRESCENT.get();
        if ("mebium_blade".equals(form.special().id())) {
            return SPECIAL_MEBIUS_BLADE.get();
        }
        return switch (form.special().archetype()) {
            case RAZOR_BOOMERANG -> SPECIAL_BOOMERANG.get();
            case SLUGGER_CRESCENT, TWIN_SLUGGERS -> SPECIAL_SLUGGER.get();
            case METEOR_DIVE_SLASH, GALAXY_SHIELD_LANCE -> SPECIAL_METEOR.get();
            case CRESCENT_WAVE_SLASH, KNIGHT_SWORD_STORM -> SPECIAL_CRESCENT.get();
            case HEAVY_FIREBALL -> SPECIAL_FIREBALL.get();
            case HOMING_STAR_VOLLEY -> SPECIAL_HOMING.get();
            case FREEZE_BOLT_VOLLEY -> SPECIAL_FREEZE.get();
            case NOVA_SHOCKWAVE, LIGHT_WING_FIELD -> SPECIAL_NOVA.get();
            case DARK_SOUL_VOLLEY -> SPECIAL_DARK_VOLLEY.get();
        };
    }

    public static SoundEvent roarFor(String modelId) {
        if (modelId == null) return ROAR_GOMORA.get();
        return switch (modelId) {
            case "baltan" -> ROAR_BALTAN.get();
            case "zetton" -> ROAR_ZETTON.get();
            case "belial_boss" -> ROAR_BELIAL_BOSS.get();
            case "eleking" -> ROAR_ELEKING.get();
            case "golza" -> ROAR_GOLZA.get();
            case "kyrieloid" -> ROAR_KYRIELOID.get();
            case "king_joe" -> ROAR_KING_JOE.get();
            case "red_king" -> ROAR_RED_KING.get();
            case "hella_mech" -> ROAR_HELLA_MECH.get();
            case "twin_tail" -> ROAR_TWIN_TAIL.get();
            case "gudon" -> ROAR_GUDON.get();
            case "maga_orochi" -> ROAR_MAGA_OROCHI.get();
            case "zeppandon" -> ROAR_ZEPPANDON.get();
            case "ex_red_king" -> ROAR_EX_RED_KING.get();
            default -> ROAR_GOMORA.get();
        };
    }
}
