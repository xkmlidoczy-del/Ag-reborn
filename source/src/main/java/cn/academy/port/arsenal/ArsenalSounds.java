package cn.academy.port.arsenal;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Custom synthesized Ogg Vorbis sound events for:
 * 1. Kamen Rider Zero-One (Rising Hopper Henshin & RISING IMPACT)
 * 2. Arsenal 999 / Science / Magic legendary multi-stage weapon choreography
 * 3. All 12 Arsenal 3D Facilities (Science 4-arm laser printing, Magic cathedral chanting,
 *    5x5 / 9x9 multiblock locking, and Phase-999 Gacha Arcade multi-stage capsule reveals).
 */
public final class ArsenalSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, "academy");

    // ==================== KAMEN RIDER ZERO-ONE (RISING HOPPER) ====================
    public static final DeferredHolder<SoundEvent, SoundEvent> ZEROONE_AUTHORIZE = reg("arsenal.zeroone_authorize");
    public static final DeferredHolder<SoundEvent, SoundEvent> ZEROONE_ZEA_MATRIX = reg("arsenal.zeroone_zea_matrix");
    public static final DeferredHolder<SoundEvent, SoundEvent> ZEROONE_HOPPER_LEAP = reg("arsenal.zeroone_hopper_leap");
    public static final DeferredHolder<SoundEvent, SoundEvent> ZEROONE_ARMOR_SNAP = reg("arsenal.zeroone_armor_snap");
    public static final DeferredHolder<SoundEvent, SoundEvent> ZEROONE_HENSHIN_BURST = reg("arsenal.zeroone_henshin_burst");
    public static final DeferredHolder<SoundEvent, SoundEvent> ZEROONE_DEHENSHIN = reg("arsenal.zeroone_dehenshin");
    public static final DeferredHolder<SoundEvent, SoundEvent> ZEROONE_KICK_CHARGE = reg("arsenal.zeroone_kick_charge");
    public static final DeferredHolder<SoundEvent, SoundEvent> ZEROONE_KICK_VORTEX = reg("arsenal.zeroone_kick_vortex");
    public static final DeferredHolder<SoundEvent, SoundEvent> ZEROONE_RISING_IMPACT = reg("arsenal.zeroone_rising_impact");

    // ==================== LEGENDARY WEAPON SLASH & FIRE ====================
    public static final DeferredHolder<SoundEvent, SoundEvent> RAILGUN_COIN_FLICK = reg("arsenal.railgun_coin_flick");
    public static final DeferredHolder<SoundEvent, SoundEvent> RAILGUN_LORENTZ_FIRE = reg("arsenal.railgun_lorentz_fire");
    public static final DeferredHolder<SoundEvent, SoundEvent> HOLY_BLADE_SLASH = reg("arsenal.holy_blade_slash");
    public static final DeferredHolder<SoundEvent, SoundEvent> EXCALIBUR_TORRENT = reg("arsenal.excalibur_torrent");
    public static final DeferredHolder<SoundEvent, SoundEvent> CYBER_KATANA_SLASH = reg("arsenal.cyber_katana_slash");
    public static final DeferredHolder<SoundEvent, SoundEvent> LIGHTSABER_SWING = reg("arsenal.lightsaber_swing");
    public static final DeferredHolder<SoundEvent, SoundEvent> BABYLON_GATE_CHIME = reg("arsenal.babylon_gate_chime");
    public static final DeferredHolder<SoundEvent, SoundEvent> SPATIAL_CHRONOS_PULSE = reg("arsenal.spatial_chronos_pulse");
    public static final DeferredHolder<SoundEvent, SoundEvent> PULSE_HELIX_FIRE = reg("arsenal.pulse_helix_fire");

    // ==================== 12 ARSENAL 3D FACILITIES & PHASE-999 GACHA ARCADE ====================
    public static final DeferredHolder<SoundEvent, SoundEvent> FACILITY_SCI_BOOT = reg("arsenal.facility_sci_boot");
    public static final DeferredHolder<SoundEvent, SoundEvent> FACILITY_SCI_LASER_STEP = reg("arsenal.facility_sci_laser_step");
    public static final DeferredHolder<SoundEvent, SoundEvent> FACILITY_SCI_COMPLETE = reg("arsenal.facility_sci_complete");
    public static final DeferredHolder<SoundEvent, SoundEvent> FACILITY_MAG_BOOT = reg("arsenal.facility_mag_boot");
    public static final DeferredHolder<SoundEvent, SoundEvent> FACILITY_MAG_CHANT_PULSE = reg("arsenal.facility_mag_chant_pulse");
    public static final DeferredHolder<SoundEvent, SoundEvent> FACILITY_MAG_COMPLETE = reg("arsenal.facility_mag_complete");
    public static final DeferredHolder<SoundEvent, SoundEvent> FACILITY_MULTIBLOCK_LOCK = reg("arsenal.facility_multiblock_lock");
    public static final DeferredHolder<SoundEvent, SoundEvent> GACHA_COIN_LEVER = reg("arsenal.gacha_coin_lever");
    public static final DeferredHolder<SoundEvent, SoundEvent> GACHA_CAPSULE_SPIN = reg("arsenal.gacha_capsule_spin");
    public static final DeferredHolder<SoundEvent, SoundEvent> GACHA_REVEAL_STANDARD = reg("arsenal.gacha_reveal_standard");
    public static final DeferredHolder<SoundEvent, SoundEvent> GACHA_REVEAL_JACKPOT = reg("arsenal.gacha_reveal_jackpot");

    private static DeferredHolder<SoundEvent, SoundEvent> reg(String id) {
        return SOUNDS.register(id, () -> SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath("academy", id)));
    }

    public static void playAt(ServerLevel sl, Vec3 pos, DeferredHolder<SoundEvent, SoundEvent> sound,
                              float volume, float pitch) {
        if (sl == null || pos == null || sound == null) return;
        sl.playSound(null, pos.x, pos.y, pos.z, sound.get(), SoundSource.PLAYERS, volume, pitch);
    }

    public static void playBlockAt(ServerLevel sl, Vec3 pos, DeferredHolder<SoundEvent, SoundEvent> sound,
                                   float volume, float pitch) {
        if (sl == null || pos == null || sound == null) return;
        sl.playSound(null, pos.x, pos.y, pos.z, sound.get(), SoundSource.BLOCKS, volume, pitch);
    }

    public static void playBlockPos(ServerLevel sl, BlockPos pos, DeferredHolder<SoundEvent, SoundEvent> sound,
                                    float volume, float pitch) {
        if (sl == null || pos == null || sound == null) return;
        sl.playSound(null, pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5,
                sound.get(), SoundSource.BLOCKS, volume, pitch);
    }

    public static void playOn(ServerLevel sl, Entity entity, DeferredHolder<SoundEvent, SoundEvent> sound,
                              float volume, float pitch) {
        if (sl == null || entity == null || sound == null || entity.isSilent()) return;
        sl.playSound(null, entity.getX(), entity.getY() + entity.getBbHeight() * 0.5, entity.getZ(),
                sound.get(), SoundSource.PLAYERS, volume, pitch);
    }

    private ArsenalSounds() {}
}
