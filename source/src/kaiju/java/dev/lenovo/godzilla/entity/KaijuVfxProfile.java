package dev.lenovo.godzilla.entity;

import dev.lenovo.godzilla.academy.KaijuAcademyBridge;
import dev.lenovo.godzilla.sound.KaijuSounds;
import java.util.List;
import java.util.Map;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * v9.9 Canon-Faithful Per-Species Combat, Dynamic ATTACK_DAMAGE Scaling, Multi-Warhead Salvo & Terrain Impact Catalog.
 * - Fixes all 7 CHARGE_AURA zero-damage signature skills and wires Godzilla/Kong active charge states.
 * - Implements 8 independent 3D warhead impact explosions for Kiryu (`kiryu:signature`), 9 corrosive acid globules
 *   for Biollante (`biollante:special_attack`), 5 sludge boulders for Hedorah (`hedorah:heavy_attack`), and
 *   4 geothermal napalm shells for Megalon (`megalon:signature`).
 * - Scales all skill damages dynamically by entity ATTACK_DAMAGE ratio and species elemental counters.
 */
public final class KaijuVfxProfile {
    public enum Style {
        NONE,
        BEAM,
        TRIPLE_BEAM,
        CONVERGING_BEAM,
        CROOKED_BEAM,
        PARABOLIC_STREAM,
        SONIC_WAKE,
        DIVINE_POLLEN,
        PHYSICAL_SLAM,
        SHOCKWAVE_RING,
        EMP_DOME,
        SLASH_ARC,
        CLOUD_SURGE,
        CHARGE_AURA
    }

    public record Spec(
            Style style,
            int startTick,
            int endTick,
            int totalTicks,
            float originHeightRatio,
            float forwardOffset,
            float range,
            float radius,
            int coreRgb,
            int outerRgb,
            boolean jagged,
            float damage,
            float knockback,
            String statusEffect
    ) {
        public static final Spec EMPTY = new Spec(
                Style.NONE, 0, 0, 1, 0.75F, 1.0F, 0.0F, 0.0F, 0xFFFFFF, 0xFFFFFF, false, 0.0F, 0.0F, "");
    }

    private static final float[][] KIRYU_MISSILE_CFG = {
            // {fromRight(0/1), launchDelay, lateralSpread, apexBoost, targetRange}
            {0.0F, 0.00F,  2.2F, 6.8F, 17.5F},
            {1.0F, 0.04F, -2.2F, 7.1F, 18.2F},
            {0.0F, 0.14F,  3.8F, 8.2F, 21.5F},
            {1.0F, 0.18F, -3.8F, 8.5F, 22.2F},
            {0.0F, 0.28F,  1.5F, 7.4F, 24.8F},
            {1.0F, 0.32F, -1.5F, 7.6F, 25.4F},
            {0.0F, 0.40F,  3.0F, 8.8F, 19.8F},
            {1.0F, 0.44F, -3.0F, 9.0F, 20.5F}
    };

    private static final Map<String, Spec> SPECIAL_SPECS = Map.ofEntries(
            // Godzilla v9.9 Canon 13-clip specs
            Map.entry("godzilla:atomic_breath", new Spec(Style.BEAM, 28, 72, 88, 0.88F, 6.2F, 52.0F, 1.35F, 0xECFEFF, 0x16B6FF, false, 10.5F, 1.6F, "fire")),
            Map.entry("godzilla:nuclear_pulse", new Spec(Style.EMP_DOME, 24, 54, 64, 0.56F, 0.0F, 21.0F, 19.5F, 0xFFF4AF, 0xFF4C0A, false, 38.0F, 2.8F, "fire")),
            Map.entry("godzilla:charge",        new Spec(Style.CHARGE_AURA, 4, 62, 68, 0.65F, 0.0F, 14.0F, 5.5F, 0xE8FDFF, 0x14B2FF, false, 8.0F, 1.2F, "")),
            Map.entry("godzilla:claw_combo",    new Spec(Style.PHYSICAL_SLAM, 12, 30, 42, 0.58F, 4.8F, 13.5F, 6.2F, 0xD8D0C4, 0x7A6E60, false, 28.0F, 2.2F, "")),
            Map.entry("godzilla:stomp",         new Spec(Style.PHYSICAL_SLAM, 18, 34, 44, 0.04F, 2.2F, 13.5F, 9.5F, 0xD8CCB8, 0x786854, false, 26.0F, 2.3F, "slow")),
            Map.entry("godzilla:tail_sweep",    new Spec(Style.PHYSICAL_SLAM, 16, 36, 50, 0.22F, 2.5F, 15.0F, 8.8F, 0xD8D0C4, 0x7A6E60, false, 26.0F, 2.8F, "")),
            Map.entry("godzilla:roar",          new Spec(Style.SHOCKWAVE_RING, 10, 44, 52, 0.86F, 4.8F, 18.0F, 16.0F, 0xE4ECF2, 0x9AA8B4, false, 6.0F, 1.8F, "weak")),
            Map.entry("godzilla:taunt",         new Spec(Style.SHOCKWAVE_RING, 14, 38, 48, 0.72F, 2.5F, 14.0F, 12.0F, 0xE4ECF2, 0x9AA8B4, false, 4.0F, 1.4F, "weak")),
            Map.entry("godzilla:bite_lunge",    new Spec(Style.PHYSICAL_SLAM,  15, 28, 38, 0.55F, 6.0F, 15.0F, 7.5F, 0xD8CFC2, 0x7E7060, false, 30.0F, 2.2F, "")),

            // 15 Kaiju v9.9 Canon special_attack profiles
            Map.entry("king_ghidorah:special_attack", new Spec(Style.TRIPLE_BEAM, 18, 62, 76, 0.84F, 22.0F, 56.0F, 0.92F, 0xFFFFFF, 0xFFB800, true, 11.0F, 1.5F, "fire")),
            Map.entry("rodan:special_attack",         new Spec(Style.SONIC_WAKE, 12, 58, 68, 0.62F, 6.5F, 28.0F, 14.0F, 0xFFE6B0, 0xFF4C10, false, 32.0F, 2.6F, "fire")),
            Map.entry("mothra:special_attack",        new Spec(Style.DIVINE_POLLEN, 16, 56, 68, 0.72F, 2.0F, 26.0F, 14.0F, 0xF4FEFF, 0xFFC656, false, 8.5F, 1.1F, "glow")),
            Map.entry("kong:special_attack",          new Spec(Style.SLASH_ARC, 16, 44, 56, 0.65F, 4.2F, 16.0F, 5.8F, 0xECFEFF, 0x16C4FF, false, 38.0F, 2.8F, "")),
            Map.entry("gigan:special_attack",         new Spec(Style.BEAM, 16, 48, 56, 0.92F, 6.8F, 42.0F, 0.65F, 0xFFE0E0, 0xEA162E, false, 9.5F, 1.2F, "fire")),
            Map.entry("biollante:special_attack",     new Spec(Style.PARABOLIC_STREAM, 15, 56, 72, 0.65F, 11.5F, 32.0F, 1.45F, 0xD8FF8A, 0x38C824, false, 9.5F, 1.2F, "poison")),
            Map.entry("destoroyah:special_attack",    new Spec(Style.BEAM, 16, 50, 60, 0.86F, 8.8F, 46.0F, 1.10F, 0xFFE4F8, 0xE41892, false, 11.5F, 1.5F, "wither")),
            Map.entry("hedorah:special_attack",       new Spec(Style.BEAM, 16, 54, 72, 0.92F, 4.8F, 40.0F, 0.58F, 0xFFE8D6, 0xF21622, false, 10.5F, 1.1F, "poison")),
            Map.entry("megalon:special_attack",       new Spec(Style.BEAM, 16, 54, 68, 0.98F, 4.5F, 42.0F, 0.85F, 0xFFFFFF, 0xFFA80E, true, 10.5F, 1.5F, "fire")),
            Map.entry("spacegodzilla:special_attack", new Spec(Style.CROOKED_BEAM, 19, 64, 80, 0.85F, 16.5F, 50.0F, 1.15F, 0xFFF6B6, 0xFF3612, true, 11.5F, 1.6F, "fire")),
            Map.entry("battra:special_attack",        new Spec(Style.TRIPLE_BEAM, 16, 54, 68, 0.88F, 7.8F, 44.0F, 0.72F, 0xFFFFFF, 0xBC18FF, true, 10.5F, 1.3F, "fire")),
            Map.entry("kiryu:special_attack",         new Spec(Style.CONVERGING_BEAM, 18, 56, 64, 0.62F, 7.5F, 50.0F, 1.45F, 0xF4FFFF, 0x48DAFF, false, 13.5F, 1.8F, "freeze")),
            Map.entry("shimo:special_attack",         new Spec(Style.BEAM, 19, 64, 80, 0.84F, 16.5F, 50.0F, 1.42F, 0xF2FFFF, 0x4CDEFF, false, 11.5F, 1.5F, "freeze")),
            Map.entry("muto:special_attack",          new Spec(Style.EMP_DOME, 20, 52, 72, 0.35F, 5.2F, 24.0F, 20.0F, 0xFFF2CC, 0xFF2A0C, true, 26.0F, 2.2F, "emp")),
            Map.entry("anguirus:special_attack",      new Spec(Style.PHYSICAL_SLAM, 14, 64, 76, 0.32F, 5.5F, 20.0F, 11.5F, 0xD8CCB8, 0x7A6852, false, 34.0F, 2.9F, "slow"))
    );

    public static Spec resolve(String entityId, String action) {
        if (entityId == null || action == null || action.isEmpty()) {
            return Spec.EMPTY;
        }
        Spec direct = SPECIAL_SPECS.get(entityId + ":" + action);
        if (direct != null) {
            return direct;
        }
        if (action.equals("turn")) {
            return new Spec(Style.PHYSICAL_SLAM, 17, 36, 40, 0.08F, 1.8F, 8.0F, 6.0F, 0xD4C8B4, 0x786854, false, 0.0F, 0.0F, "");
        }
        if (action.equals("react")) {
            return new Spec(Style.PHYSICAL_SLAM, 5, 22, 34, 0.25F, 1.2F, 6.0F, 4.5F, 0xD4C8B4, 0x786854, false, 0.0F, 0.0F, "");
        }
        if (action.equals("attack")) {
            return switch (entityId) {
                case "kiryu" -> new Spec(Style.SLASH_ARC, 11, 25, 34, 0.54F, 4.0F, 11.5F, 2.2F, 0xF0FEFF, 0x30D4FF, false, 26.0F, 1.9F, "");
                case "king_ghidorah" -> new Spec(Style.PHYSICAL_SLAM, 10, 30, 42, 0.72F, 5.5F, 15.0F, 7.5F, 0xDBD2C2, 0x82725C, false, 25.0F, 2.0F, "");
                case "kong" -> new Spec(Style.PHYSICAL_SLAM, 14, 28, 36, 0.12F, 4.8F, 13.0F, 7.2F, 0xD8C8B2, 0x7A6650, false, 26.0F, 2.3F, "");
                case "shimo" -> new Spec(Style.PHYSICAL_SLAM, 13, 30, 38, 0.22F, 4.8F, 13.5F, 7.5F, 0xE4F4FA, 0x8CB4C8, false, 24.0F, 1.9F, "freeze");
                case "biollante" -> new Spec(Style.PHYSICAL_SLAM, 11, 29, 38, 0.45F, 6.5F, 15.5F, 7.5F, 0x98B868, 0x4E5E38, false, 25.0F, 1.9F, "poison");
                case "hedorah" -> new Spec(Style.PHYSICAL_SLAM, 12, 29, 40, 0.40F, 4.4F, 13.5F, 6.8F, 0x4A443C, 0x26221E, false, 21.0F, 1.8F, "poison");
                default -> new Spec(Style.PHYSICAL_SLAM, 12, 28, 38, 0.36F, 4.4F, 13.0F, 6.8F, 0xD6C8B4, 0x7C6B56, false, 24.0F, 2.0F, "");
            };
        }
        if (action.equals("heavy_attack")) {
            return switch (entityId) {
                case "kong" -> new Spec(Style.PHYSICAL_SLAM, 15, 38, 44, 0.14F, 5.2F, 18.0F, 9.8F, 0xD6C4AC, 0x78644C, false, 36.0F, 2.8F, "slow");
                case "gigan" -> new Spec(Style.PHYSICAL_SLAM, 13, 32, 42, 0.48F, 3.8F, 12.5F, 6.5F, 0xFFF4C4, 0xD8681C, false, 35.0F, 2.2F, "");
                case "destoroyah" -> new Spec(Style.SLASH_ARC, 14, 34, 44, 0.85F, 5.5F, 18.5F, 4.8F, 0xFFFA9B, 0xFF840C, false, 38.0F, 2.6F, "wither");
                case "kiryu" -> new Spec(Style.SLASH_ARC, 10, 36, 42, 0.52F, 4.6F, 14.5F, 2.5F, 0xF0FEFF, 0x30D4FF, false, 36.0F, 2.6F, "");
                case "shimo" -> new Spec(Style.PHYSICAL_SLAM, 17, 36, 46, 0.18F, 5.6F, 16.5F, 9.5F, 0xE6F6FC, 0x7EB8D0, false, 34.0F, 2.4F, "freeze");
                case "rodan" -> new Spec(Style.SONIC_WAKE, 15, 36, 50, 0.58F, 4.8F, 19.5F, 11.0F, 0xD6C4B0, 0x6E5A4A, false, 28.0F, 2.5F, "");
                case "mothra" -> new Spec(Style.PARABOLIC_STREAM, 14, 40, 52, 0.54F, 2.8F, 26.0F, 1.05F, 0xF6F8FA, 0xC4CED8, false, 10.5F, 0.5F, "slow");
                case "battra" -> new Spec(Style.PHYSICAL_SLAM, 15, 36, 50, 0.36F, 4.6F, 16.0F, 8.8F, 0xFFFFFF, 0xBC18FF, true, 30.0F, 2.1F, "weak");
                case "hedorah" -> new Spec(Style.PARABOLIC_STREAM, 14, 39, 48, 0.52F, 4.8F, 24.0F, 1.45F, 0x3E3830, 0x1E1B18, false, 15.0F, 1.9F, "poison");
                default -> new Spec(Style.PHYSICAL_SLAM, 16, 35, 48, 0.26F, 5.0F, 16.0F, 9.0F, 0xD6C6B0, 0x7A6852, false, 32.0F, 2.5F, "");
            };
        }
        if (action.equals("sweep_attack")) {
            return switch (entityId) {
                case "destoroyah" -> new Spec(Style.PHYSICAL_SLAM, 14, 34, 44, 0.38F, 4.5F, 16.5F, 7.5F, 0xD8CCE2, 0x7E6884, false, 28.0F, 2.6F, "wither");
                case "rodan" -> new Spec(Style.SONIC_WAKE, 10, 38, 52, 0.65F, 3.0F, 20.0F, 14.0F, 0xE6DCD2, 0x7E6A5C, false, 26.0F, 2.5F, "");
                case "mothra" -> new Spec(Style.DIVINE_POLLEN, 14, 36, 50, 0.62F, 2.5F, 18.0F, 12.0F, 0xFFF6BC, 0xE2A638, false, 20.0F, 2.0F, "");
                case "shimo" -> new Spec(Style.PHYSICAL_SLAM, 15, 36, 48, 0.24F, 3.0F, 16.5F, 8.5F, 0xE4F4FA, 0x86B4C8, false, 27.0F, 2.8F, "freeze");
                case "hedorah" -> new Spec(Style.PHYSICAL_SLAM, 14, 34, 46, 0.28F, 3.2F, 15.5F, 8.2F, 0x464038, 0x24201C, false, 25.0F, 2.4F, "poison");
                default -> new Spec(Style.PHYSICAL_SLAM, 14, 34, 46, 0.28F, 3.2F, 15.5F, 8.2F, 0xD8CAB6, 0x7C6A54, false, 26.0F, 2.7F, "");
            };
        }
        if (action.equals("roar")) {
            return new Spec(Style.SHOCKWAVE_RING, 11, 44, 54, 0.80F, 3.0F, 19.0F, 16.0F, 0xE4ECF2, 0x98A4AE, false, 6.0F, 1.9F, "weak");
        }
        if (action.equals("taunt")) {
            return new Spec(Style.SHOCKWAVE_RING, 15, 37, 48, 0.66F, 2.5F, 14.0F, 11.0F, 0xE4ECF2, 0x98A4AE, false, 4.0F, 1.2F, "weak");
        }
        if (action.equals("signature")) {
            return switch (entityId) {
                case "kong" -> new Spec(Style.CHARGE_AURA, 6, 48, 56, 0.68F, 2.6F, 15.0F, 5.2F, 0xEBFEFF, 0x18C6FF, false, 16.0F, 2.0F, "");
                case "destoroyah" -> new Spec(Style.BEAM, 16, 48, 58, 0.64F, 5.6F, 36.0F, 1.25F, 0xFFF6A8, 0xF0267A, false, 10.5F, 1.7F, "wither");
                case "gigan" -> new Spec(Style.PHYSICAL_SLAM, 10, 44, 52, 0.52F, 3.6F, 16.5F, 7.5F, 0xE8EEF4, 0x8E9AA6, false, 26.0F, 2.1F, "");
                case "kiryu" -> new Spec(Style.PARABOLIC_STREAM, 10, 56, 64, 0.78F, 1.5F, 30.0F, 1.85F, 0xFFF4C2, 0xFF5A14, false, 13.5F, 1.8F, "fire");
                case "king_ghidorah" -> new Spec(Style.SONIC_WAKE, 12, 54, 64, 0.82F, 2.0F, 24.0F, 16.0F, 0xFFFFFF, 0xFFB800, true, 18.0F, 2.0F, "fire");
                case "shimo" -> new Spec(Style.CHARGE_AURA, 8, 52, 60, 0.62F, 1.0F, 18.0F, 12.0F, 0xF2FFFF, 0x5CE0FF, false, 15.0F, 1.6F, "freeze");
                case "spacegodzilla" -> new Spec(Style.CHARGE_AURA, 8, 54, 62, 0.78F, 1.5F, 17.0F, 11.0F, 0xFFF4D0, 0xFF3820, true, 16.0F, 1.8F, "weak");
                case "biollante" -> new Spec(Style.CHARGE_AURA, 8, 58, 66, 0.48F, 1.5F, 19.0F, 13.0F, 0xFFF4A8, 0x54E632, false, 13.5F, 1.5F, "poison");
                case "rodan" -> new Spec(Style.SONIC_WAKE, 12, 50, 64, 0.68F, 3.0F, 20.0F, 14.0F, 0xFFF4B2, 0xFF4E0C, false, 18.0F, 1.9F, "fire");
                case "mothra" -> new Spec(Style.DIVINE_POLLEN, 12, 50, 64, 0.78F, 2.0F, 22.0F, 13.0F, 0xE8FEFF, 0xFFBC3E, false, 8.0F, 1.0F, "glow");
                case "battra" -> new Spec(Style.CHARGE_AURA, 10, 50, 64, 0.56F, 1.5F, 17.5F, 11.0F, 0xFFFFFF, 0xF2183A, true, 15.5F, 1.7F, "fire");
                case "hedorah" -> new Spec(Style.CHARGE_AURA, 10, 50, 62, 0.58F, 1.2F, 17.5F, 11.0F, 0xFFF27C, 0xEE201A, false, 14.5F, 1.5F, "poison");
                case "megalon" -> new Spec(Style.PARABOLIC_STREAM, 14, 52, 64, 0.80F, 4.2F, 26.0F, 1.45F, 0xFFF6B2, 0xFF480C, false, 15.5F, 2.0F, "fire");
                case "muto" -> new Spec(Style.CHARGE_AURA, 8, 48, 60, 0.52F, 1.5F, 18.0F, 10.5F, 0xFFF2CC, 0xFF2A0C, true, 15.0F, 1.6F, "emp");
                case "anguirus" -> new Spec(Style.PHYSICAL_SLAM, 12, 48, 58, 0.26F, 4.2F, 16.0F, 9.5F, 0xD8CCB8, 0x7A6852, false, 26.0F, 2.5F, "");
                default -> Spec.EMPTY;
            };
        }
        if (action.equals("leap_slam")) {
            return switch (entityId) {
                case "kong" -> new Spec(Style.PHYSICAL_SLAM, 22, 35, 40, 0.15F, 5.0F, 16.0F, 9.5F, 0xD6C6B0, 0x7A6650, false, 30.0F, 2.5F, "slow");
                case "destoroyah" -> new Spec(Style.PHYSICAL_SLAM, 24, 37, 44, 0.18F, 5.2F, 17.0F, 10.0F, 0xD4C6CE, 0x7A6470, false, 32.0F, 2.5F, "wither");
                case "gigan" -> new Spec(Style.PHYSICAL_SLAM, 22, 35, 40, 0.18F, 5.4F, 15.5F, 9.0F, 0xD6C8B4, 0x7C6B56, false, 29.0F, 2.4F, "");
                case "kiryu" -> new Spec(Style.PHYSICAL_SLAM, 8, 35, 42, 0.15F, 5.2F, 16.0F, 9.5F, 0xD8D4CC, 0x7C7870, false, 30.0F, 2.5F, "");
                case "king_ghidorah" -> new Spec(Style.PHYSICAL_SLAM, 26, 44, 52, 0.18F, 5.5F, 18.0F, 11.0F, 0xD8CCB8, 0x7E6E58, false, 34.0F, 2.7F, "");
                case "shimo" -> new Spec(Style.PHYSICAL_SLAM, 25, 40, 46, 0.16F, 5.2F, 16.5F, 9.5F, 0xE6F6FC, 0x82B6CC, false, 31.0F, 2.4F, "freeze");
                case "spacegodzilla" -> new Spec(Style.PHYSICAL_SLAM, 26, 44, 50, 0.18F, 4.5F, 17.5F, 10.5F, 0xDEC8E4, 0x84688E, false, 33.0F, 2.6F, "");
                case "biollante" -> new Spec(Style.PHYSICAL_SLAM, 25, 40, 48, 0.18F, 5.0F, 16.5F, 9.5F, 0x8EA464, 0x4E5C38, false, 30.0F, 2.4F, "poison");
                case "rodan" -> new Spec(Style.PHYSICAL_SLAM, 25, 42, 52, 0.20F, 5.5F, 17.5F, 10.0F, 0x584E46, 0x2E2824, false, 31.0F, 2.5F, "fire");
                case "mothra" -> new Spec(Style.PHYSICAL_SLAM, 19, 38, 52, 0.48F, 5.5F, 16.0F, 8.0F, 0xECE8DC, 0x9C8E74, false, 29.0F, 2.1F, "poison");
                case "battra" -> new Spec(Style.PHYSICAL_SLAM, 23, 40, 50, 0.26F, 5.8F, 17.0F, 9.0F, 0x5C5058, 0x30282E, false, 30.0F, 2.3F, "");
                case "megalon" -> new Spec(Style.PHYSICAL_SLAM, 28, 44, 52, 0.16F, 4.8F, 16.0F, 9.5F, 0xD6C6B0, 0x7A6650, false, 31.0F, 2.5F, "slow");
                case "muto" -> new Spec(Style.PHYSICAL_SLAM, 21, 36, 46, 0.16F, 5.4F, 16.5F, 9.2F, 0xD4C6B2, 0x786854, false, 31.0F, 2.5F, "");
                case "hedorah" -> new Spec(Style.PHYSICAL_SLAM, 21, 38, 48, 0.16F, 4.8F, 16.0F, 9.2F, 0x423C34, 0x221E1A, false, 29.0F, 2.3F, "poison");
                default -> new Spec(Style.PHYSICAL_SLAM, 19, 38, 48, 0.22F, 5.6F, 16.5F, 9.5F, 0xD8CCB8, 0x7A6852, false, 31.0F, 2.6F, "slow");
            };
        }
        return Spec.EMPTY;
    }

    public static void tickServerAttack(LivingEntity attacker, String entityId, String action, int tick) {
        if (!(attacker.level() instanceof ServerLevel level)) {
            return;
        }
        Spec spec = resolve(entityId, action);
        if (spec.style() == Style.NONE || tick < 1 || tick > spec.totalTicks()) {
            return;
        }
        if (spec.damage() <= 0.0F && !"charge".equals(action)) {
            return;
        }
        float aimPitch = 0.0F;
        if (attacker instanceof GodzillaEntity gz) {
            aimPitch = gz.activeAimPitch();
        } else if (attacker instanceof KaijuEntity kj) {
            aimPitch = kj.activeAimPitch();
        }
        float yawRad = (float) Math.toRadians(attacker.yBodyRot);
        Vec3 horizFwd = new Vec3(-Math.sin(yawRad), 0.0D, Math.cos(yawRad));
        Vec3 horizRight = new Vec3(Math.cos(yawRad), 0.0D, Math.sin(yawRad));
        Vec3 forward = Vec3.directionFromRotation(aimPitch, attacker.yBodyRot).normalize();
        Vec3 origin = attacker.position()
                .add(0.0D, attacker.getBbHeight() * spec.originHeightRatio(), 0.0D)
                .add(forward.scale(spec.forwardOffset()));

        if (tick == 2) {
            if ("roar".equals(action)) {
                level.playSound(null, attacker.getX(), attacker.getY() + 6.0D, attacker.getZ(),
                        KaijuSounds.roarFor(entityId), SoundSource.HOSTILE, 4.2F, 0.96F + level.random.nextFloat() * 0.08F);
            } else if (spec.style() == Style.BEAM || spec.style() == Style.TRIPLE_BEAM
                    || spec.style() == Style.CONVERGING_BEAM || spec.style() == Style.CROOKED_BEAM
                    || spec.style() == Style.EMP_DOME || spec.style() == Style.CHARGE_AURA) {
                level.playSound(null, attacker.getX(), attacker.getY() + 6.0D, attacker.getZ(),
                        KaijuSounds.chargeFor(entityId), SoundSource.HOSTILE, 3.6F, 1.0F);
            } else if ("signature".equals(action) || "heavy_attack".equals(action)) {
                level.playSound(null, attacker.getX(), attacker.getY() + 6.0D, attacker.getZ(),
                        KaijuSounds.roarFor(entityId), SoundSource.HOSTILE, 3.4F, 1.02F);
            }
        } else if (tick == spec.startTick()) {
            SoundEvent fireSound;
            if ("gigan".equals(entityId) && "heavy_attack".equals(action)) {
                fireSound = KaijuSounds.GIGAN_SAW.get();
            } else if ("roar".equals(action)) {
                fireSound = KaijuSounds.EARTHQUAKE_SLAM.get();
            } else if ("sweep_attack".equals(action)) {
                fireSound = KaijuSounds.TAIL_WHIP_WHOOSH.get();
            } else {
                fireSound = switch (spec.style()) {
                    case BEAM, TRIPLE_BEAM, CONVERGING_BEAM, CROOKED_BEAM, DIVINE_POLLEN ->
                            KaijuSounds.beamFor(entityId, spec.style());
                    case EMP_DOME -> KaijuSounds.EMP_PULSE.get();
                    case SLASH_ARC -> KaijuSounds.SLASH_HEAVY.get();
                    case PARABOLIC_STREAM, SHOCKWAVE_RING, PHYSICAL_SLAM, SONIC_WAKE -> KaijuSounds.EARTHQUAKE_SLAM.get();
                    default -> KaijuSounds.roarFor(entityId);
                };
            }
            level.playSound(null, origin.x, origin.y, origin.z,
                    fireSound, SoundSource.HOSTILE, 4.4F, 0.95F + level.random.nextFloat() * 0.10F);
        }

        if (tick < spec.startTick() && tick % 2 == 0) {
            spawnChargeParticles(level, origin, spec);
            return;
        }
        if (tick < spec.startTick() || tick > spec.endTick()) {
            return;
        }

        switch (spec.style()) {
            case BEAM, TRIPLE_BEAM, CONVERGING_BEAM, CROOKED_BEAM, CLOUD_SURGE -> {
                BlockHitResult hit = level.clip(new ClipContext(
                        origin, origin.add(forward.scale(spec.range())),
                        ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, attacker));
                double clampedRange = hit.getType() != HitResult.Type.MISS
                        ? Math.max(2.5D, hit.getLocation().distanceTo(origin)) : spec.range();
                if ((tick - spec.startTick()) % 3 == 0) {
                    applyBeamDamage(level, attacker, entityId, action, origin, forward, spec, clampedRange);
                }
                if (hit.getType() != HitResult.Type.MISS && (tick - spec.startTick()) % 6 == 0) {
                    KaijuTerrainEffects.beamTerrainImpact(level, attacker, hit.getLocation(), entityId, forward);
                }
                spawnBeamParticles(level, origin, forward, spec, clampedRange);
            }
            case PARABOLIC_STREAM -> {
                tickBallisticSalvo(level, attacker, entityId, action, tick, spec, origin, forward, horizFwd, horizRight);
            }
            case SONIC_WAKE -> {
                if (tick == spec.startTick() + 2) {
                    applyRadialDamage(level, attacker, entityId, action, attacker.position().add(forward.scale(5.0D)), spec);
                    if ("rodan".equals(entityId)) {
                        KaijuTerrainEffects.rodanSonicStrip(level, attacker, attacker.position(), Math.max(18.0D, spec.range()));
                    } else {
                        KaijuTerrainEffects.upheavalBurst(level, attacker, attacker.position().add(forward.scale(4.0D)),
                                12.0D, 14, 1.25D, "king_ghidorah".equals(entityId));
                    }
                }
            }
            case DIVINE_POLLEN -> {
                if (tick == spec.startTick() + 2) {
                    applyRadialDamage(level, attacker, entityId, action, attacker.position(), spec);
                    KaijuTerrainEffects.mothraDivineWake(level, attacker, attacker.position(), Math.max(24.0D, spec.range()));
                }
            }
            case PHYSICAL_SLAM -> {
                // Anguirus double spiked-boulder ricochet blitz (`anguirus:special_attack`) hits on BOTH bounce 1 & bounce 2!
                boolean secondHit = "anguirus".equals(entityId) && "special_attack".equals(action) && tick == spec.startTick() + 28;
                if (tick == spec.startTick() + 2 || secondHit) {
                    Vec3 slamCenter = attacker.position().add(horizFwd.scale(secondHit ? spec.forwardOffset() + 4.5D : spec.forwardOffset()));
                    applyConeDamage(level, attacker, entityId, action, slamCenter, horizFwd, spec);
                    if ("spacegodzilla".equals(entityId)) {
                        KaijuTerrainEffects.upheavalBurst(level, attacker, attacker.position(), 11.0D, 12, 1.20D, false);
                        KaijuTerrainEffects.sproutCrystalPillars(level, attacker.position(), 14.0D, 7);
                    } else if ("megalon".equals(entityId)) {
                        if ("leap_slam".equals(action)) {
                            KaijuTerrainEffects.megalonGeothermalBurst(level, attacker, slamCenter, 10.5D);
                        } else {
                            KaijuTerrainEffects.shatterNearbyCrystals(level, attacker, slamCenter, 10.0D);
                        }
                        KaijuTerrainEffects.upheavalBurst(level, attacker, slamCenter,
                                Math.max(8.5D, spec.radius() * 1.05D), 12, 1.18D, "leap_slam".equals(action));
                    } else {
                        if ("kong".equals(entityId) && ("heavy_attack".equals(action) || "leap_slam".equals(action))) {
                            KaijuTerrainEffects.shatterNearbyCrystals(level, attacker, slamCenter, 9.5D);
                        }
                        KaijuTerrainEffects.upheavalBurst(level, attacker, slamCenter,
                                Math.max(8.5D, spec.radius() * 1.05D),
                                "special_attack".equals(action) ? 16 : 10,
                                "special_attack".equals(action) ? 1.35D : 1.12D,
                                false);
                    }
                }
            }
            case SHOCKWAVE_RING -> {
                if (tick == spec.startTick() + 2) {
                    applyRadialDamage(level, attacker, entityId, action, origin, spec);
                }
            }
            case EMP_DOME -> {
                if (tick == spec.startTick() + 2) {
                    applyRadialDamage(level, attacker, entityId, action, origin, spec);
                    if ("muto".equals(entityId)) {
                        KaijuTerrainEffects.empExtinguishAndShatter(level, attacker, attacker.position(), Math.max(24.0D, spec.range() * 1.45D));
                    } else if ("godzilla".equals(entityId)) {
                        KaijuTerrainEffects.upheavalBurst(level, attacker, attacker.position(), 15.0D, 18, 1.35D, true);
                    }
                }
            }
            case SLASH_ARC -> {
                if (tick == spec.startTick() + 2) {
                    applyConeDamage(level, attacker, entityId, action, origin, horizFwd, spec);
                    Vec3 cutPos = attacker.position().add(horizFwd.scale(Math.min(9.0D, spec.range() * 0.55D)));
                    if ("kong".equals(entityId)) {
                        KaijuTerrainEffects.shatterNearbyCrystals(level, attacker, cutPos, 11.0D);
                    }
                    KaijuTerrainEffects.upheavalBurst(level, attacker, cutPos, 10.0D, 12, 1.25D, false);
                }
                spawnSlashParticles(level, origin, forward, spec);
            }
            case CHARGE_AURA -> {
                tickChargeAuraPayoff(level, attacker, entityId, action, tick, spec, origin);
            }
            default -> {}
        }
    }

    /**
     * Multi-point 3D ballistic projectile detonation handler:
     * - `kiryu:signature`: 8 explicit 3D finned warheads landing at their exact 8 staggered trajectory points!
     * - `biollante:special_attack`: 9 staggered emerald corrosive acid globules!
     * - `hedorah:heavy_attack`: 5 staggered black-tar sludge boulders!
     * - `megalon:signature`: 4 staggered burning geothermal napalm shells!
     */
    private static void tickBallisticSalvo(ServerLevel level, LivingEntity attacker, String entityId, String action,
                                           int tick, Spec spec, Vec3 origin, Vec3 forward, Vec3 horizFwd, Vec3 horizRight) {
        int span = Math.max(1, spec.endTick() - spec.startTick());
        double targetDistScale = 1.0D;
        if (attacker instanceof Mob mob && mob.getTarget() != null && mob.getTarget().isAlive()) {
            double td = attacker.position().distanceTo(mob.getTarget().position());
            if ("kiryu".equals(entityId) && "signature".equals(action)) {
                targetDistScale = Mth.clamp(td / 21.0D, 0.45D, 1.35D);
            } else {
                targetDistScale = Mth.clamp(td / 18.0D, 0.45D, 1.30D);
            }
        }

        if ("kiryu".equals(entityId) && "signature".equals(action)) {
            for (int m = 0; m < KIRYU_MISSILE_CFG.length; m++) {
                float impactProgress = KIRYU_MISSILE_CFG[m][1] + 0.50F;
                int impactTick = spec.startTick() + Math.round(impactProgress * span);
                if (tick == impactTick) {
                    double dist = KIRYU_MISSILE_CFG[m][4] * targetDistScale;
                    double lat = KIRYU_MISSILE_CFG[m][2] * 1.35D;
                    Vec3 warheadHit = attacker.position()
                            .add(horizFwd.scale(dist))
                            .add(horizRight.scale(lat));
                    Spec warheadSpec = new Spec(spec.style(), spec.startTick(), spec.endTick(), spec.totalTicks(),
                            spec.originHeightRatio(), spec.forwardOffset(), 6.8F, spec.radius(),
                            spec.coreRgb(), spec.outerRgb(), false, spec.damage(), spec.knockback(), spec.statusEffect());
                    applyRadialDamage(level, attacker, entityId, action, warheadHit, warheadSpec);
                    KaijuTerrainEffects.upheavalBurst(level, attacker, warheadHit, 5.2D, 5, 1.08D, true);
                    level.sendParticles(ParticleTypes.EXPLOSION, warheadHit.x, warheadHit.y + 0.8D, warheadHit.z,
                            3, 1.2D, 0.6D, 1.2D, 0.02D);
                    level.playSound(null, warheadHit.x, warheadHit.y, warheadHit.z,
                            KaijuSounds.EARTHQUAKE_SLAM.get(), SoundSource.HOSTILE, 3.0F, 1.08F + (m % 3) * 0.05F);
                }
            }
            return;
        }

        int count = "biollante".equals(entityId) ? 9
                : ("hedorah".equals(entityId) ? 5
                : ("megalon".equals(entityId) ? 4 : 0));
        if (count > 0) {
            float maxRange = "biollante".equals(entityId) ? 25.0F
                    : ("hedorah".equals(entityId) ? 22.0F : 23.0F);
            for (int i = 0; i < count; i++) {
                float delay = (i / (float) count) * 0.52F;
                int impactTick = spec.startTick() + Math.round((delay + 0.46F) * span);
                if (tick == impactTick) {
                    double lat = ((i % 5) - 2.0D) * 0.95D;
                    double dist = maxRange * (0.62D + 0.36D * ((i * 3) % 4) / 3.0D) * targetDistScale;
                    Vec3 hitPos = attacker.position()
                            .add(horizFwd.scale(spec.forwardOffset() * 0.35D + dist))
                            .add(horizRight.scale(lat));
                    Spec globSpec = new Spec(spec.style(), spec.startTick(), spec.endTick(), spec.totalTicks(),
                            spec.originHeightRatio(), spec.forwardOffset(), 6.5F, spec.radius(),
                            spec.coreRgb(), spec.outerRgb(), false, spec.damage(), spec.knockback(), spec.statusEffect());
                    applyRadialDamage(level, attacker, entityId, action, hitPos, globSpec);
                    KaijuTerrainEffects.beamTerrainImpact(level, attacker, hitPos, entityId, horizFwd);
                }
            }
            return;
        }

        // Mothra silk web & fallback parabolic stream
        double maxDist = Math.min(spec.range(), 26.0D);
        Vec3 impact = estimateParabolicHit(level, origin, forward, maxDist, attacker);
        if ((tick - spec.startTick()) % 4 == 0) {
            applyRadialDamage(level, attacker, entityId, action, impact, new Spec(
                    spec.style(), spec.startTick(), spec.endTick(), spec.totalTicks(),
                    spec.originHeightRatio(), spec.forwardOffset(), 6.2F, spec.radius(),
                    spec.coreRgb(), spec.outerRgb(), spec.jagged(), spec.damage(), spec.knockback(), spec.statusEffect()));
        }
        if ((tick - spec.startTick()) % 6 == 0 && !"mothra".equals(entityId)) {
            KaijuTerrainEffects.beamTerrainImpact(level, attacker, impact, entityId, forward);
        }
    }

    /**
     * Real gameplay payoff for all CHARGE_AURA skills (fixes 7 zero-damage signatures & enables Godzilla/Kong active charge buffs!).
     */
    private static void tickChargeAuraPayoff(ServerLevel level, LivingEntity attacker, String entityId, String action,
                                             int tick, Spec spec, Vec3 origin) {
        if (tick % 2 == 0) {
            spawnChargeParticles(level, origin, spec);
        }
        // Grant active self-overload buff on Godzilla `charge` & Kong `signature`
        if (tick == spec.startTick() + 4) {
            KaijuCombatSystem.triggerSelfChargeState(attacker, entityId, action);
        }

        int midTick = (spec.startTick() + spec.endTick()) / 2;
        if ("biollante".equals(entityId) || "hedorah".equals(entityId)) {
            // 3 radial corrosive spore / boiling sulfuric sludge pulses across the active boil window!
            int step = Math.max(8, (spec.endTick() - spec.startTick()) / 3);
            if ((tick - spec.startTick()) % step == 2) {
                applyRadialDamage(level, attacker, entityId, action, attacker.position(), spec);
                if ("biollante".equals(entityId)) {
                    KaijuTerrainEffects.paintContiguousPatch(level, attacker.position(), 12.0D, 1.0F, 3.8D,
                            Blocks.MOSS_BLOCK, Blocks.MUD, Blocks.FLOWERING_AZALEA, false);
                } else {
                    KaijuTerrainEffects.paintContiguousPatch(level, attacker.position(), 12.0D, 1.0F, 3.8D,
                            Blocks.SOUL_SOIL, Blocks.MUD, null, false);
                }
            }
            return;
        }

        // Dual discharge pulses (early burst + peak burst) for Kong, Shimo, SpaceGodzilla, Battra, MUTO & Godzilla charge surge
        if (tick == spec.startTick() + 6 || tick == midTick) {
            applyRadialDamage(level, attacker, entityId, action, attacker.position(), spec);
            switch (entityId) {
                case "spacegodzilla" -> {
                    if (tick == midTick) {
                        KaijuTerrainEffects.sproutCrystalPillars(level, attacker.position(), 15.0D, 5);
                    }
                }
                case "shimo" -> KaijuTerrainEffects.chillPatch(level, attacker.position(), 16.0D, 18, true);
                case "muto" -> {
                    if (tick == midTick) {
                        KaijuTerrainEffects.empExtinguishAndShatter(level, attacker, attacker.position(), 24.0D);
                    }
                }
                default -> {}
            }
        }
    }

    private static Vec3 estimateParabolicHit(ServerLevel level, Vec3 origin, Vec3 forward, double maxDist, LivingEntity attacker) {
        Vec3 prev = origin;
        for (int s = 1; s <= 12; s++) {
            double d = maxDist * (s / 12.0D);
            Vec3 cur = origin.add(forward.x * d, forward.y * d - 0.022D * d * d, forward.z * d);
            BlockHitResult hit = level.clip(new ClipContext(prev, cur, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, attacker));
            if (hit.getType() != HitResult.Type.MISS) {
                return hit.getLocation();
            }
            prev = cur;
        }
        return prev;
    }

    private static boolean dealSkillDamage(ServerLevel level, LivingEntity attacker, LivingEntity target,
                                           Style style, float scaledDmg) {
        boolean isEnergy = style == Style.BEAM || style == Style.TRIPLE_BEAM || style == Style.CROOKED_BEAM
                || style == Style.CONVERGING_BEAM || style == Style.SHOCKWAVE_RING || style == Style.EMP_DOME
                || style == Style.PARABOLIC_STREAM;
        if (isEnergy) {
            boolean hit = KaijuAcademyBridge.hurtSkill(target, level.damageSources().mobAttack(attacker), scaledDmg * 0.55F);
            if (target.isAlive()) {
                target.invulnerableTime = 0;
                hit |= KaijuAcademyBridge.hurtSkill(target, level.damageSources().indirectMagic(attacker, attacker), scaledDmg * 0.45F);
            }
            return hit;
        }
        return KaijuAcademyBridge.hurtSkill(target, level.damageSources().mobAttack(attacker), scaledDmg);
    }

    private static void applyBeamDamage(ServerLevel level, LivingEntity attacker, String entityId, String action,
                                        Vec3 origin, Vec3 forward, Spec spec, double clampedRange) {
        if (spec.damage() <= 0.0F) {
            return;
        }
        double reach = clampedRange;
        double hitRadius = Math.max(2.4D, spec.radius() * 2.0D);
        AABB sweepBox = new AABB(origin, origin.add(forward.scale(reach))).inflate(hitRadius + 3.0D);
        List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class, sweepBox,
                e -> e != attacker && e.isAlive() && !KaijuCombatSystem.areAllied(attacker, e));
        for (LivingEntity target : candidates) {
            Vec3 toTarget = target.getBoundingBox().getCenter().subtract(origin);
            double along = toTarget.dot(forward);
            if (along < -1.5D || along > reach + target.getBbWidth() * 0.5D) {
                continue;
            }
            Vec3 closest = origin.add(forward.scale(Mth.clamp(along, 0.0D, reach)));
            if (closest.distanceTo(target.getBoundingBox().getCenter()) <= hitRadius + target.getBbWidth() * 0.55D) {
                float scaledDmg = KaijuCombatSystem.computeOutgoingSkillDamage(
                        attacker, entityId, action, spec.style(), spec.damage(), target);
                if (dealSkillDamage(level, attacker, target, spec.style(), scaledDmg)) {
                    boolean targetIsKaiju = KaijuCombatSystem.isKaiju(target);
                    double kbRes = Mth.clamp(target.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE), 0.0D, 1.0D);
                    double kbScale = (targetIsKaiju ? 0.25D : 0.45D) * (1.0D - kbRes);
                    double kbLift = targetIsKaiju ? 0.0D : (0.20D * kbScale);
                    if (kbScale > 1.0E-4D || kbLift > 1.0E-4D) {
                        target.push(forward.x * spec.knockback() * kbScale, kbLift, forward.z * spec.knockback() * kbScale);
                    }
                    applyStatus(target, spec.statusEffect());
                    KaijuCombatSystem.onSkillHitVictim(level, attacker, entityId, action, target, scaledDmg);
                }
            }
        }
    }

    private static void applyRadialDamage(ServerLevel level, LivingEntity attacker, String entityId, String action,
                                          Vec3 center, Spec spec) {
        if (spec.damage() <= 0.0F) {
            return;
        }
        double r = spec.range();
        double pad = attacker.getBbWidth() * 0.5D + 5.0D;
        AABB box = new AABB(center, center).inflate(r + pad, Math.max(8.0D, r * 0.55D), r + pad);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != attacker && e.isAlive() && !KaijuCombatSystem.areAllied(attacker, e))) {
            Vec3 delta = target.position().subtract(center);
            double dist = Math.max(0.0D, delta.horizontalDistance() - target.getBbWidth() * 0.50D);
            double surfGap = center.distanceToSqr(attacker.position()) < 36.0D
                    ? KaijuHeavyLocomotion.horizontalSurfaceGap(attacker, target)
                    : dist;
            if (Math.min(dist, surfGap) <= r) {
                float scaledDmg = KaijuCombatSystem.computeOutgoingSkillDamage(
                        attacker, entityId, action, spec.style(), spec.damage(), target);
                if (dealSkillDamage(level, attacker, target, spec.style(), scaledDmg)) {
                    Vec3 away = target.position().subtract(attacker.position());
                    double aLen = away.horizontalDistance();
                    Vec3 dir = aLen > 1e-4 ? new Vec3(away.x / aLen, 0.0D, away.z / aLen) : new Vec3(1.0D, 0.0D, 0.0D);
                    boolean targetIsKaiju = KaijuCombatSystem.isKaiju(target);
                    double kbRes = Mth.clamp(target.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE), 0.0D, 1.0D);
                    double kbScale = (targetIsKaiju ? 0.28D : 0.55D) * (1.0D - kbRes);
                    double kbLift = targetIsKaiju ? 0.0D : (0.42D * kbScale);
                    if (kbScale > 1.0E-4D || kbLift > 1.0E-4D) {
                        target.push(dir.x * spec.knockback() * kbScale, kbLift, dir.z * spec.knockback() * kbScale);
                    }
                    applyStatus(target, spec.statusEffect());
                    KaijuCombatSystem.onSkillHitVictim(level, attacker, entityId, action, target, scaledDmg);
                }
            }
        }
    }

    private static void applyConeDamage(ServerLevel level, LivingEntity attacker, String entityId, String action,
                                        Vec3 origin, Vec3 forward, Spec spec) {
        if (spec.damage() <= 0.0F) {
            return;
        }
        double r = spec.range();
        double reachPad = attacker.getBbWidth() * 0.55D + 6.0D;
        AABB box = new AABB(origin, origin).inflate(r + reachPad, 12.0D, r + reachPad);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != attacker && e.isAlive() && !KaijuCombatSystem.areAllied(attacker, e))) {
            Vec3 delta = target.position().subtract(attacker.position());
            double rawDist = delta.horizontalDistance();
            double surfGap = KaijuHeavyLocomotion.horizontalSurfaceGap(attacker, target);
            double effDist = Math.min(surfGap, Math.max(0.0D, rawDist - (attacker.getBbWidth() + target.getBbWidth()) * 0.45D));
            if (effDist <= r && (surfGap < 2.5D || rawDist < 4.5D || delta.normalize().dot(forward) > -0.25D)) {
                float scaledDmg = KaijuCombatSystem.computeOutgoingSkillDamage(
                        attacker, entityId, action, spec.style(), spec.damage(), target);
                if (dealSkillDamage(level, attacker, target, spec.style(), scaledDmg)) {
                    Vec3 dir = rawDist > 1e-4 ? delta.normalize() : forward;
                    boolean targetIsKaiju = KaijuCombatSystem.isKaiju(target);
                    double kbRes = Mth.clamp(target.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE), 0.0D, 1.0D);
                    double kbScale = (targetIsKaiju ? 0.30D : 0.65D) * (1.0D - kbRes);
                    double kbLift = targetIsKaiju ? 0.0D : (0.38D * kbScale);
                    if (kbScale > 1.0E-4D || kbLift > 1.0E-4D) {
                        target.push(dir.x * spec.knockback() * kbScale, kbLift, dir.z * spec.knockback() * kbScale);
                    }
                    applyStatus(target, spec.statusEffect());
                    KaijuCombatSystem.onSkillHitVictim(level, attacker, entityId, action, target, scaledDmg);
                }
            }
        }
    }

    private static void applyStatus(LivingEntity target, String status) {
        switch (status) {
            case "fire" -> target.igniteForSeconds(4);
            case "freeze" -> {
                target.setTicksFrozen(Math.min(target.getTicksRequiredToFreeze() + 80, target.getTicksFrozen() + 60));
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 2));
            }
            case "poison" -> {
                if (!"kiryu".equals(KaijuCombatSystem.speciesOf(target))
                        && !"hedorah".equals(KaijuCombatSystem.speciesOf(target))) {
                    target.addEffect(new MobEffectInstance(MobEffects.POISON, 120, 1));
                }
            }
            case "wither" -> {
                if (!"hedorah".equals(KaijuCombatSystem.speciesOf(target))) {
                    target.addEffect(new MobEffectInstance(MobEffects.WITHER, 100, 1));
                }
            }
            case "emp" -> {
                target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60, 0));
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 120, 1));
            }
            case "weak" -> target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 0));
            case "slow" -> target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1));
            case "glow" -> target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 120, 0));
            default -> {}
        }
    }

    private static ParticleOptions particleFor(Spec spec) {
        if (spec.style() == Style.BEAM || spec.style() == Style.TRIPLE_BEAM
                || spec.style() == Style.CONVERGING_BEAM || spec.style() == Style.CROOKED_BEAM) {
            return switch (spec.statusEffect()) {
                case "freeze" -> ParticleTypes.SNOWFLAKE;
                case "wither" -> ParticleTypes.DRAGON_BREATH;
                case "glow" -> ParticleTypes.END_ROD;
                default -> ParticleTypes.ELECTRIC_SPARK;
            };
        }
        return switch (spec.statusEffect()) {
            case "fire" -> spec.outerRgb() == 0x18B8FF ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.FLAME;
            case "freeze" -> ParticleTypes.SNOWFLAKE;
            case "poison" -> ParticleTypes.SNEEZE;
            case "wither" -> ParticleTypes.DRAGON_BREATH;
            case "emp" -> ParticleTypes.ELECTRIC_SPARK;
            case "glow" -> ParticleTypes.END_ROD;
            default -> ParticleTypes.CAMPFIRE_COSY_SMOKE;
        };
    }

    private static void spawnChargeParticles(ServerLevel level, Vec3 origin, Spec spec) {
        if (spec.style() == Style.PHYSICAL_SLAM || spec.style() == Style.SONIC_WAKE
                || spec.style() == Style.PARABOLIC_STREAM || spec.style() == Style.SHOCKWAVE_RING) {
            return;
        }
        ParticleOptions p = particleFor(spec);
        level.sendParticles(p, origin.x, origin.y, origin.z, 5, 0.7D, 0.7D, 0.7D, 0.015D);
    }

    private static void spawnBeamParticles(ServerLevel level, Vec3 origin, Vec3 forward, Spec spec, double clampedRange) {
        ParticleOptions p = particleFor(spec);
        double spread = Math.max(0.22D, spec.radius() * 0.38D);
        for (int i = 0; i < 6; i++) {
            double d = clampedRange * (0.06D + 0.90D * level.random.nextDouble());
            Vec3 pos = origin.add(forward.scale(d));
            level.sendParticles(p, pos.x, pos.y, pos.z, 1, spread, spread, spread, 0.015D);
        }
    }

    private static void spawnSlashParticles(ServerLevel level, Vec3 origin, Vec3 forward, Spec spec) {
        ParticleOptions p = particleFor(spec);
        Vec3 right = new Vec3(-forward.z, 0.0D, forward.x);
        for (int i = -3; i <= 3; i++) {
            double frac = i / 3.0D;
            Vec3 pos = origin.add(forward.scale(spec.range() * 0.45D)).add(right.scale(frac * spec.radius() * 1.1D));
            level.sendParticles(p, pos.x, pos.y, pos.z, 1, 0.2D, 0.25D, 0.2D, 0.02D);
        }
    }

    private KaijuVfxProfile() {}
}
