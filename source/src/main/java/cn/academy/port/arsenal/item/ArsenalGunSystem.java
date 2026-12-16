package cn.academy.port.arsenal.item;

import cn.academy.port.arsenal.ArsenalPayloads;
import cn.academy.port.arsenal.ArsenalSpec;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Unified Mechanical Firearm System for Arsenal-999:
 * - Replaces magic-wand single-click spell cooldowns & equip-drop animations with true firearm cadence,
 *   hold-right-click continuous automatic/burst fire, high-velocity ballistic rounds, directional muzzle flash,
 *   and 60+ FPS critically-damped 1st/3rd-person axial kickback + muzzle-climb recoil.
 * - Pure common-safe implementation (zero client-only imports) so dedicated server classloading stays 100% clean.
 */
public final class ArsenalGunSystem {
    public record GunProfile(
            String id,
            int fireIntervalTicks,
            boolean automatic,
            float recoilKickZ,
            float recoilPitchDeg,
            float spreadPx,
            float muzzleSpeed,
            int flashPrimaryRgb,
            int flashAccentRgb,
            boolean pistolGrip,
            boolean emitMuzzleFlash
    ) {}

    private static final Map<String, GunProfile> PROFILES = Map.ofEntries(
            Map.entry("coil_pistol", new GunProfile("coil_pistol", 5, true, 0.075f, 4.4f, 3.2f, 4.2f, 0x58DCFF, 0xEFFCFF, true, true)),
            Map.entry("pulse_rifle", new GunProfile("pulse_rifle", 3, true, 0.058f, 2.5f, 4.0f, 4.5f, 0x42E2FF, 0xE8FCFF, false, true)),
            Map.entry("gatling_buddha", new GunProfile("gatling_buddha", 2, true, 0.048f, 1.7f, 6.2f, 4.6f, 0xFFD24C, 0xFFF8D2, false, true)),
            Map.entry("wire_netgun", new GunProfile("wire_netgun", 10, false, 0.095f, 4.8f, 2.6f, 3.3f, 0x72ECFF, 0xFFFFFF, true, true)),
            Map.entry("nano_medgun", new GunProfile("nano_medgun", 7, true, 0.028f, 1.1f, 2.0f, 3.2f, 0x48F5A0, 0xE4FFF0, true, false)),
            Map.entry("five_over_rail", new GunProfile("five_over_rail", 18, false, 0.165f, 8.2f, 5.5f, 6.0f, 0x52DCFF, 0xFF9A3C, false, true)),
            Map.entry("singularity_cannon", new GunProfile("singularity_cannon", 22, false, 0.185f, 9.0f, 6.5f, 2.65f, 0xA85CFF, 0x58E8FF, false, true)),
            Map.entry("portal_gun", new GunProfile("portal_gun", 9, false, 0.082f, 3.6f, 2.8f, 4.4f, 0x38D6FF, 0xFF9428, false, true)),
            Map.entry("gravity_gun", new GunProfile("gravity_gun", 7, false, 0.092f, 4.2f, 3.0f, 3.8f, 0xFF982C, 0xFFE89C, false, true)),
            Map.entry("rocket_jumper", new GunProfile("rocket_jumper", 12, false, 0.175f, 8.8f, 5.2f, 3.6f, 0xFF8C2A, 0xFFF0A8, false, true)),
            Map.entry("small_light", new GunProfile("small_light", 9, true, 0.024f, 0.9f, 1.6f, 4.0f, 0xFFD84A, 0xFFF8C8, true, false)),
            Map.entry("web_shooter", new GunProfile("web_shooter", 6, true, 0.045f, 2.1f, 2.4f, 3.6f, 0xF2FAFF, 0x9CE8FF, true, false)),
            Map.entry("mag_grapple", new GunProfile("mag_grapple", 10, false, 0.085f, 4.0f, 2.5f, 3.6f, 0x58E0FF, 0xFFFFFF, true, true)),
            Map.entry("bat_grapple", new GunProfile("bat_grapple", 10, false, 0.085f, 4.0f, 2.5f, 3.8f, 0xFFD042, 0xFFF4B8, true, true)),
            Map.entry("phase_deconstructor", new GunProfile("phase_deconstructor", 5, true, 0.046f, 1.8f, 2.2f, 4.2f, 0x5CE2FF, 0xFFE07A, false, true)),
            Map.entry("mag_picker", new GunProfile("mag_picker", 8, true, 0.032f, 1.2f, 1.8f, 3.8f, 0x48D8FF, 0xFFFFFF, false, false)),
            Map.entry("agr_beam", new GunProfile("agr_beam", 8, true, 0.034f, 1.3f, 1.8f, 3.8f, 0x44F598, 0xC8FFE0, false, false)),
            Map.entry("engineer_welder", new GunProfile("engineer_welder", 6, true, 0.035f, 1.5f, 1.8f, 3.6f, 0xFFA438, 0x64EAFF, true, true)),
            Map.entry("megaphone", new GunProfile("megaphone", 12, false, 0.090f, 4.5f, 3.6f, 3.6f, 0xFF6262, 0x62ECFF, true, false))
    );

    private static final class RecoilState {
        float kickZ;
        float pitchDeg;
        float rollDeg;
        float spreadPx;
        int shotParity;
        long lastNs;
    }

    private static final Map<String, RecoilState> CLIENT_RECOIL = new ConcurrentHashMap<>();

    private ArsenalGunSystem() {}

    public static boolean isFirearm(String itemId) {
        return itemId != null && PROFILES.containsKey(itemId);
    }

    public static GunProfile profile(String itemId) {
        return itemId == null ? null : PROFILES.get(itemId);
    }

    public static float muzzleSpeedOrDefault(String itemId, float fallback) {
        GunProfile p = profile(itemId);
        return p != null ? p.muzzleSpeed() : fallback;
    }

    public static boolean canFireNow(Player player, ArsenalSpec spec) {
        GunProfile p = profile(spec.id());
        if (p == null) return true;
        long now = player.level().getGameTime();
        long nextTick = player.getPersistentData().getLong("ArsenalNextGunTick_" + spec.id());
        return now >= nextTick;
    }

    public static boolean tryFire(Level level, Player player, ItemStack stack, InteractionHand hand,
                                  ArsenalSpec spec, ArsenalGeoItem geoItem, boolean initialPress) {
        GunProfile p = profile(spec.id());
        if (p == null) return false;
        if (!initialPress && !p.automatic()) return false;
        if (!canFireNow(player, spec)) return false;

        long now = level.getGameTime();
        player.getPersistentData().putLong("ArsenalNextGunTick_" + spec.id(), now + p.fireIntervalTicks());

        if (level.isClientSide) {
            notifyClientShot(spec.id());
            return true;
        }

        if (!(level instanceof ServerLevel sl)) return false;

        boolean fired = switch (spec.track()) {
            case SCIENCE -> ScienceItemLogic.onRightClick(sl, player, stack, hand, spec);
            case MAGIC -> MagicItemLogic.onRightClick(sl, player, stack, hand, spec);
            case PHASE999 -> Phase999ItemLogic.onRightClick(sl, player, stack, hand, spec);
        };

        if (fired) {
            geoItem.triggerActiveAnim(sl, player, stack);
            if (p.emitMuzzleFlash()) {
                Vec3 muz = p.pistolGrip()
                        ? ArsenalMuzzleHelper.pistolMuzzle(player, hand)
                        : ArsenalMuzzleHelper.rifleMuzzle(player, hand);
                Vec3 flashTip = muz.add(player.getLookAngle().normalize().scale(p.pistolGrip() ? 0.55 : 0.82));
                ArsenalPayloads.broadcastVfx(sl, "MUZZLE_FLASH", muz, flashTip,
                        p.pistolGrip() ? 0.34f : 0.48f, 4, p.flashPrimaryRgb(), p.flashAccentRgb());
            }
            // Only heavy single-shot cannons show a short chamber-cycle indicator; rapid firearms stay 100% fluid
            if (!p.automatic() && p.fireIntervalTicks() >= 14 && !player.getCooldowns().isOnCooldown(geoItem)) {
                player.getCooldowns().addCooldown(geoItem, p.fireIntervalTicks());
            }
        }
        return fired;
    }

    public static void notifyClientShot(String itemId) {
        GunProfile p = profile(itemId);
        if (p == null) return;
        RecoilState st = CLIENT_RECOIL.computeIfAbsent(itemId, k -> new RecoilState());
        advanceSpring(st);
        st.shotParity = (st.shotParity + 1) & 1;
        st.kickZ = Math.min(0.24f, st.kickZ + p.recoilKickZ());
        st.pitchDeg = Math.min(13.5f, st.pitchDeg + p.recoilPitchDeg());
        st.rollDeg = Mth.clamp(st.rollDeg + (st.shotParity == 0 ? 1.35f : -1.35f), -3.5f, 3.5f);
        st.spreadPx = Math.min(11.0f, st.spreadPx + p.spreadPx());
    }

    /**
     * Returns smooth spring-damped [kickBackZ, riseY, pitchUpDeg, rollDeg] in item-model space,
     * or null when at rest.
     */
    public static float[] sampleRecoilOffsets(String itemId) {
        RecoilState st = CLIENT_RECOIL.get(itemId);
        if (st == null) return null;
        advanceSpring(st);
        if (st.kickZ < 0.0008f && st.pitchDeg < 0.04f && Math.abs(st.rollDeg) < 0.04f) {
            return null;
        }
        return new float[]{st.kickZ, st.kickZ * 0.24f, st.pitchDeg, st.rollDeg};
    }

    /** Returns live dynamic crosshair expansion in GUI pixels [0..11] for firearm reticle ticks. */
    public static float sampleCrosshairSpreadPx(String itemId) {
        RecoilState st = CLIENT_RECOIL.get(itemId);
        if (st == null) return 0.0f;
        advanceSpring(st);
        return st.spreadPx < 0.08f ? 0.0f : st.spreadPx;
    }

    private static void advanceSpring(RecoilState st) {
        long nowNs = System.nanoTime();
        if (st.lastNs == 0L) {
            st.lastNs = nowNs;
            return;
        }
        float dt = Math.min(0.10f, Math.max(0.0f, (nowNs - st.lastNs) * 1.0e-9f));
        st.lastNs = nowNs;
        if (dt <= 1.0e-5f) return;

        float decayFast = (float) Math.exp(-24.0f * dt);
        float decayPitch = (float) Math.exp(-19.5f * dt);
        float decaySpread = (float) Math.exp(-14.0f * dt);
        st.kickZ *= decayFast;
        st.pitchDeg *= decayPitch;
        st.rollDeg *= decayFast;
        st.spreadPx *= decaySpread;
    }
}
