package cn.academy.biohum.client;

import cn.academy.biohum.CastMotion;
import cn.academy.biohum.HumNpc;
import cn.academy.biohum.Payloads;
import cn.academy.biohum.PresentationConfig;
import cn.academy.biohum.RosterBalance;
import cn.academy.biohum.Skills;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * V6 client-only atmosphere, camera tension, and visual Hitstop director for T4-T7 performances.
 * Purely visual: never modifies server ticks, hit tests, or gameplay timing.
 */
public final class BioCinemaDirector {
    private record HitstopState(long startTick, int durationTicks, float factor) {}

    private static ClientLevel seenLevel;
    private static float trauma;
    private static float fovImpulse;
    private static float skyIntensity;
    private static float skyR = 0.08f, skyG = 0.06f, skyB = 0.16f;
    private static float cinemaDim;
    private static float cinemaTintR = 0.25f, cinemaTintG = 0.25f, cinemaTintB = 0.38f;
    private static final Map<UUID, HitstopState> HITSTOPS = new HashMap<>();
    private static final Map<UUID, Long> HIGH_CAST_UNTIL = new HashMap<>();
    private static final Map<UUID, Long> IMPULSE_READY_AT = new HashMap<>();
    private static final long IMPULSE_COOLDOWN_TICKS = 14L;

    public static void receiveCue(Payloads.SkillCue cue) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        syncWorld(mc.level);
        var skill = Skills.get(cue.skill());
        if (skill == null) return;

        int tierRank = resolveTierRank(mc.level, cue.actor(), skill);
        if (tierRank < RosterBalance.Tier.T4.rank) return;

        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        double dist = Math.sqrt(Math.min(cue.from().distanceToSqr(cam), cue.to().distanceToSqr(cam)));
        double maxDist = 28.0 + tierRank * 14.0;
        if (dist > maxDist) return;
        float falloff = (float) Math.pow(Mth.clamp(1.0 - dist / maxDist, 0.0, 1.0), 1.4);
        long now = mc.level.getGameTime();
        float tierGain = switch (tierRank) {
            case 7 -> 1.0f;
            case 6 -> 0.85f;
            case 5 -> 0.68f;
            default -> 0.52f;
        };

        switch (cue.cue()) {
            case WINDUP -> {
                HIGH_CAST_UNTIL.put(cue.actor(), now + Math.max(8, skill.windup() + 4));
                if (canImpulse(cue.actor(), now)) {
                    triggerSkyPulse(CastMotion.style(skill).accent(), 0.24f * tierGain * falloff);
                    if (tierRank >= 5 && (skill.signature() || cue.size() >= 2.0f)) {
                        float anticipationDim = switch (tierRank) {
                            case 7 -> 0.24f;
                            case 6 -> 0.20f;
                            default -> 0.16f;
                        };
                        triggerCinemaDim(CastMotion.style(skill).tint(), tierRank, falloff * (anticipationDim / 0.24f));
                    }
                }
            }
            case RELEASE, BEAM -> {
                HIGH_CAST_UNTIL.put(cue.actor(), now + 10);
                if (canImpulse(cue.actor(), now)) {
                    trauma = Math.min(0.55f, trauma + 0.28f * tierGain * falloff);
                    fovImpulse = Math.min(3.0f, Math.max(fovImpulse, 2.2f * tierGain * falloff));
                    triggerSkyPulse(CastMotion.style(skill).tint(), 0.36f * tierGain * falloff);
                    triggerCinemaDim(CastMotion.style(skill).tint(), tierRank, falloff * 0.85f);
                }
                applyHitstop(cue.actor(), now, tierRank >= 6 ? 3 : 2, 0.14f);
            }
            case IMPACT -> {
                if (canImpulse(cue.actor(), now)) {
                    trauma = Math.min(0.55f, trauma + 0.36f * tierGain * falloff);
                    fovImpulse = Math.min(3.0f, Math.max(fovImpulse, 2.8f * tierGain * falloff));
                    triggerSkyPulse(CastMotion.style(skill).core(), 0.30f * tierGain * falloff);
                    triggerCinemaDim(CastMotion.style(skill).tint(), tierRank, falloff);
                }
                applyHitstop(cue.actor(), now, tierRank >= 6 ? 3 : 2, 0.12f);
                if (cue.subject() != null) {
                    applyHitstop(cue.subject(), now, tierRank >= 6 ? 4 : 2, 0.10f);
                }
            }
            case FIELD -> {
                if (canImpulse(cue.actor(), now)) {
                    triggerSkyPulse(CastMotion.style(skill).tint(), 0.42f * tierGain * falloff);
                    triggerCinemaDim(CastMotion.style(skill).tint(), tierRank, falloff * 0.90f);
                    trauma = Math.min(0.55f, trauma + 0.20f * tierGain * falloff);
                }
            }
            default -> {}
        }
    }

    public static void tick(Minecraft mc) {
        if (mc.level == null) {
            clear();
            return;
        }
        syncWorld(mc.level);
        trauma = Math.max(0f, trauma - 0.075f);
        fovImpulse *= 0.72f;
        if (fovImpulse < 0.04f) fovImpulse = 0f;
        skyIntensity = Math.max(0f, skyIntensity - 0.032f);
        cinemaDim = Math.max(0f, cinemaDim - 0.036f);
        long now = mc.level.getGameTime();
        if (!HITSTOPS.isEmpty()) {
            HITSTOPS.values().removeIf(st -> now - st.startTick > st.durationTicks + 2);
        }
        if (!HIGH_CAST_UNTIL.isEmpty()) {
            HIGH_CAST_UNTIL.values().removeIf(until -> now > until);
        }
        if (!IMPULSE_READY_AT.isEmpty()) {
            IMPULSE_READY_AT.values().removeIf(until -> now >= until);
        }
    }

    public static float hitstopFactor(UUID entityId, float partialTick) {
        if (entityId == null || seenLevel == null) return 1.0f;
        var st = HITSTOPS.get(entityId);
        if (st == null) return 1.0f;
        float elapsed = (seenLevel.getGameTime() - st.startTick) + partialTick;
        if (elapsed < 0 || elapsed >= st.durationTicks) return 1.0f;
        float u = elapsed / Math.max(1f, st.durationTicks);
        return Mth.lerp(u * u, st.factor, 1.0f);
    }

    public static float highCastWeight(UUID entityId) {
        if (entityId == null || seenLevel == null) return 0f;
        Long until = HIGH_CAST_UNTIL.get(entityId);
        if (until == null || seenLevel.getGameTime() > until) return 0f;
        return Mth.clamp((until - seenLevel.getGameTime()) / 8.0f, 0.25f, 1.0f);
    }

    public static void cameraAngles(ViewportEvent.ComputeCameraAngles event) {
        float scale = PresentationConfig.cameraShakeScale();
        if (scale <= 0.001f || trauma <= 0.002f || seenLevel == null) return;
        float shake = trauma * trauma * scale;
        double t = (seenLevel.getGameTime() + event.getPartialTick()) * 1.85;
        event.setYaw((float) (event.getYaw() + Math.sin(t * 2.7) * shake * 1.35));
        event.setPitch((float) (event.getPitch() + Math.cos(t * 3.3 + 0.8) * shake * 1.15));
        event.setRoll((float) (event.getRoll() + Math.sin(t * 2.1 + 1.9) * shake * 0.95));
    }

    public static void fov(ViewportEvent.ComputeFov event) {
        float scale = PresentationConfig.cameraShakeScale();
        if (scale <= 0.001f || fovImpulse <= 0.05f) return;
        event.setFOV(event.getFOV() + fovImpulse * scale);
    }

    public static void fogColor(ViewportEvent.ComputeFogColor event) {
        if (!PresentationConfig.skyAtmosphereFx() || skyIntensity <= 0.01f) return;
        if (OthinusSky.current().phase() != null && !OthinusSky.current().phase().isEmpty()) return;
        float blend = Mth.clamp(skyIntensity * 0.62f, 0f, 0.62f);
        event.setRed(Mth.lerp(blend, event.getRed(), skyR));
        event.setGreen(Mth.lerp(blend, event.getGreen(), skyG));
        event.setBlue(Mth.lerp(blend, event.getBlue(), skyB));
    }

    private static void triggerSkyPulse(int rgb, float strength) {
        if (!PresentationConfig.skyAtmosphereFx() || strength <= 0.01f) return;
        float r = ((rgb >> 16) & 0xFF) / 255f;
        float g = ((rgb >> 8) & 0xFF) / 255f;
        float b = (rgb & 0xFF) / 255f;
        // Darken atmosphere slightly so bright HDR cores pop against the sky
        skyR = r * 0.24f;
        skyG = g * 0.24f;
        skyB = b * 0.28f;
        skyIntensity = Math.min(1.0f, Math.max(skyIntensity, strength));
    }

    private static void triggerCinemaDim(int rgb, int tierRank, float falloff) {
        if (!PresentationConfig.skyAtmosphereFx() || tierRank < 4 || falloff <= 0.02f) return;
        float cap = switch (tierRank) {
            case 7 -> 0.24f;
            case 6 -> 0.20f;
            case 5 -> 0.16f;
            default -> 0.12f;
        };
        float target = cap * Mth.clamp(falloff, 0f, 1f);
        float r = ((rgb >> 16) & 0xFF) / 255f;
        float g = ((rgb >> 8) & 0xFF) / 255f;
        float b = (rgb & 0xFF) / 255f;
        cinemaTintR = 0.14f + r * 0.36f;
        cinemaTintG = 0.14f + g * 0.36f;
        cinemaTintB = 0.18f + b * 0.38f;
        cinemaDim = Math.min(0.24f, Math.max(cinemaDim, target));
    }

    public static void triggerArrivalPulse(int rgb, int tierRank) {
        if (!PresentationConfig.skyAtmosphereFx()) return;
        float gain = tierRank >= 7 ? 0.55f : tierRank == 6 ? 0.42f : 0.28f;
        trauma = Math.min(0.55f, Math.max(trauma, gain * 0.45f));
        fovImpulse = Math.min(3.0f, Math.max(fovImpulse, gain * 3.0f));
        triggerSkyPulse(rgb, gain);
        triggerCinemaDim(rgb, Math.max(4, tierRank), 0.72f);
    }

    private static boolean canImpulse(UUID actorId, long now) {
        if (actorId == null) return true;
        if (now < IMPULSE_READY_AT.getOrDefault(actorId, 0L)) return false;
        IMPULSE_READY_AT.put(actorId, now + IMPULSE_COOLDOWN_TICKS);
        return true;
    }

    public static float cinemaDim() { return cinemaDim; }
    public static float cinemaTintR() { return cinemaTintR; }
    public static float cinemaTintG() { return cinemaTintG; }
    public static float cinemaTintB() { return cinemaTintB; }

    private static void applyHitstop(UUID id, long now, int duration, float factor) {
        HITSTOPS.put(id, new HitstopState(now, duration, factor));
    }

    private static int resolveTierRank(ClientLevel level, UUID actorId, Skills.Skill skill) {
        if (actorId != null) {
            for (var e : level.entitiesForRendering()) {
                if (e instanceof HumNpc npc && actorId.equals(npc.getUUID())) {
                    return RosterBalance.raw(npc.profile().id(), npc.phase().id()).tier().rank;
                }
            }
        }
        return RosterBalance.raw(skill.actor(), "").tier().rank;
    }

    private static void syncWorld(ClientLevel level) {
        if (level != seenLevel) {
            seenLevel = level;
            clear();
        }
    }

    private static void clear() {
        trauma = 0f;
        fovImpulse = 0f;
        skyIntensity = 0f;
        cinemaDim = 0f;
        HITSTOPS.clear();
        HIGH_CAST_UNTIL.clear();
        IMPULSE_READY_AT.clear();
    }

    private BioCinemaDirector() {}
}
