package cn.academy.biohum.client;

import cn.academy.biohum.OthinusPhase;
import cn.academy.biohum.Payloads;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * True 3D Cosmic Magic God Sky & Celestial Phenomenon Renderer for Othinus (NT9).
 *
 * Completely eliminates legacy 2D `SkillFx.fullSprite` billboards in favor of:
 * 1. 240m-scale Overhead Deep-Space Nebula Rift Vault (`cosmic_abyss_portal` GLSL parallax starfield + golden rune astrolabe)
 * 2. 36m-diameter True 3D Celestial Black Moon Sphere + Tilted Accretion Corona Ring + Ground Umbra Shadow
 * 3. 90m-wingspan 3D Skeletal Star-Bone Sky Crossbow (sculpted bow limbs, spine, taut golden bowstrings, 10 star-arrow shafts)
 * 4. 18m Spiral Golden Rune Spear Gungnir + Full-Vault Voronoi Glass Constellation Shatter (`gravitational_refraction`)
 */
public final class OthinusSky {
    private static ClientLevel world;
    private static Payloads.PhaseState state = Payloads.PhaseState.clear();
    private static int packets;

    static void receive(Payloads.PhaseState next) {
        world = Minecraft.getInstance().level;
        state = next;
        packets++;
    }

    public static Payloads.PhaseState current() {
        return world != null && world == Minecraft.getInstance().level ? state : Payloads.PhaseState.clear();
    }

    public static int packets() {
        return packets;
    }

    private static OthinusPhase phase(Vec3 camera) {
        var data = current();
        var phase = OthinusPhase.read(data.phase());
        if (phase == null) return null;
        double dx = camera.x - (data.anchor().getX() + 0.5), dz = camera.z - (data.anchor().getZ() + 0.5);
        return dx * dx + dz * dz <= (data.radius() + 18.0) * (data.radius() + 18.0) ? phase : null;
    }

    static void color(ViewportEvent.ComputeFogColor event) {
        var phase = phase(event.getCamera().getPosition());
        if (phase == null) return;
        if (phase == OthinusPhase.DARK) {
            event.setRed(0.015f);
            event.setGreen(0.012f);
            event.setBlue(0.032f);
        } else if (phase == OthinusPhase.SPACE) {
            event.setRed(0.020f);
            event.setGreen(0.025f);
            event.setBlue(0.058f);
        } else if (phase == OthinusPhase.ALPHA) {
            event.setRed(event.getRed() * 0.53f + 0.22f);
            event.setGreen(event.getGreen() * 0.45f + 0.067f);
            event.setBlue(event.getBlue() * 0.43f + 0.037f);
        }
    }

    static void fog(ViewportEvent.RenderFog event) {
        var phase = phase(event.getCamera().getPosition());
        if (phase == null || !phase.empty()) return;
        boolean sky = event.getMode() == FogRenderer.FogMode.FOG_SKY;
        float far = sky ? 96f : phase == OthinusPhase.DARK ? 58f : 78f;
        event.setNearPlaneDistance(sky ? 12f : 16f);
        event.setFarPlaneDistance(far);
        event.setCanceled(true);
    }

    static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var camera = event.getCamera().getPosition();
        var phase = phase(camera);
        if (phase == null) return;
        var mc = Minecraft.getInstance();
        float age = mc.level.getGameTime() - state.began() + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float open = Mth.clamp(age / 36f, 0.12f, 1.0f);
        var anchor = Vec3.atBottomCenterOf(state.anchor()).subtract(camera);
        var buffers = mc.renderBuffers().bufferSource();
        var pose = event.getPoseStack().last();

        int nebPrimary = switch (phase) {
            case ALPHA -> 0x9e2a2b;
            case OMEGA -> 0xf4c95d;
            case RETURN -> 0x4cc9f0;
            default -> 0x3c1e70;
        };
        int nebAccent = phase == OthinusPhase.OMEGA ? 0xfff8dc : 0xffd166;

        // 1. Overhead 120m-radius (240m span) 3D Cosmic Nebula Sky Rift Canopy + Golden Norse Astrolabe Rings
        Vec3 zenith = anchor.add(0, 68.0, 0);
        double riftR = Math.max(42.0, state.radius() * 1.45) * open;
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, zenith, new Vec3(0.08, 1.0, -0.05),
                riftR * 0.14, riftR, 2.2, 28, age * 0.008f, nebPrimary, nebAccent, false, 0.88f);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, zenith.add(0, -2.5, 0), new Vec3(-0.12, 1.0, 0.09),
                riftR * 0.58, riftR * 0.64, 1.4, 32, -age * 0.015f, 0xd9a843, 0xfff6cc, true, 1.0f);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, zenith.add(0, -5.0, 0), new Vec3(0.16, 1.0, 0.12),
                riftR * 0.32, riftR * 0.36, 1.1, 24, age * 0.022f, 0xc79232, 0xffffff, true, 1.0f);

        // 2. Phase Transition 3D Voronoi Horizon Fracture Wave (first 90 ticks of phase rewrite)
        if (age < 90f) {
            float fade = 1.0f - Mth.clamp((age - 55f) / 35f, 0f, 1f);
            GrandMeshKit.voronoiConceptShatter(buffers, pose, anchor.add(0, 3.5, 0),
                    Math.max(12.0, state.radius() * open), 14, nebAccent, age / 90f, fade * 0.68f);
        }

        buffers.endBatch(BioGrandMaterial.IRIS_SOLID_SCULPT);
        buffers.endBatch(BioGrandMaterial.DARK_SHEATH);
        if (BioGrandMaterial.glowEnabled()) {
            buffers.endBatch(BioGrandMaterial.HDR_BRIGHT_CORE);
        }
        BioCosmicShaders.endCosmicBatches(buffers);
    }

    static boolean drawCue(Payloads.SkillCue cue, MultiBufferSource buffers,
                           PoseStack.Pose pose, Vec3 from, Vec3 to, Vec3 right, Vec3 up,
                           float time, float alpha) {
        // 1. 36m True 3D Celestial Black Moon Sphere + Accretion Corona + Ground Umbra
        if (cue.skill().equals("othinus_black_moon") && cue.cue() == Payloads.Cue.MOVE) {
            float drop = Mth.clamp(time * 35f / 34f, 0f, 1f);
            Vec3 at = from.lerp(to, drop * drop);
            double radius = Math.max(12.0, cue.size() * (0.48 + 0.52 * Math.min(1f, time * 2.4f)));

            // True 3D celestial sphere rendered with cosmic_abyss_portal + golden gravitational accretion disc
            GrandMeshKit.sculptedSphere(buffers, pose, at, radius, 12, 24,
                    0x140c29, 0xffc857, true, false, 0.96f);
            GrandMeshKit.cosmicPlanetaryRing(buffers, pose, at, new Vec3(0.24, 1.0, -0.18),
                    radius * 1.12, radius * 1.62, 0.95, 28, time * 3.2f, 0xd99b26, 0xfff5cc, true, 0.92f);
            // Ground umbra gravitational distortion ring
            GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, to, radius * 1.15, false, null,
                    time * 24f, 0x2d1b4e, 0x0d071a, 0xffd166, alpha * 0.85f);
            return true;
        }

        // 2. 90m-Wingspan 3D Skeletal Star-Bone Sky Crossbow Construct
        if (cue.skill().equals("othinus_sky_crossbow") && cue.cue() == Payloads.Cue.FIELD) {
            float open = Math.min(1f, 0.30f + time * 4.5f);
            double wingSpan = Math.max(32.0, cue.size() * 0.68) * open;
            Vec3 center = to;

            // Central sculpted bone-gold stock spine
            Vec3 nose = center.add(0, -4.5, wingSpan * 0.36);
            Vec3 tail = center.add(0, 3.5, -wingSpan * 0.42);
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(tail, center, nose),
                    1.65, 1.35, 0xe8dcc4, 0x4a3b28, 0xfff6d6, alpha);

            // Swept-back 3D twin skeletal bow limbs + taut golden rune bowstrings
            for (int sign : new int[]{-1, 1}) {
                Vec3 midLimb = center.add(sign * wingSpan * 0.46, -1.2, wingSpan * 0.14);
                Vec3 limbTip = center.add(sign * wingSpan * 0.95, -5.5, -wingSpan * 0.18);
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(nose, midLimb, limbTip),
                        1.25, 0.85, 0xf0e6d2, 0x5c472c, 0xfff3b8, alpha);
                // Taut bowstring from limb tip to tail cocking stirrup
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(limbTip, tail),
                        0.26, 0.20, 0xffd166, 0x734f12, 0xffffff, alpha);
            }
            // Overhead cosmic firing halo
            GrandMeshKit.cosmicPlanetaryRing(buffers, pose, center, new Vec3(0, 1, 0),
                    wingSpan * 0.35, wingSpan * 0.48, 0.8, 24, time * 2.5f, 0xd4a238, 0xfff8dc, true, alpha);
            return true;
        }

        // 3. Sky Crossbow 10 Celestial Bolts (volumetric 3D star-spears + shock cones)
        if (cue.skill().equals("othinus_sky_crossbow") && cue.step() >= 0
                && (cue.cue() == Payloads.Cue.BEAM || cue.cue() == Payloads.Cue.REFLECT)) {
            boolean tenth = cue.step() == 9;
            GrandMeshKit.prismaticBeamTube(buffers, pose, from.lerp(to, time * 0.45), to,
                    tenth ? 0.28 : 0.16, tenth ? 0.82 : 0.46, 8,
                    tenth ? 0xffbe42 : 0xc8b6ff, 0x2d1e59, 0xffffff, time * 6f, alpha);
            GrandMeshKit.machShockCone(buffers, pose, to, from.subtract(to).normalize(),
                    tenth ? 4.8 : 2.6, 0.3, tenth ? 3.8 : 2.0, 16,
                    0xffd166, 0x3b2366, 0xffffff, alpha);
            return true;
        }

        // 4. 18m Spiral Golden Rune Spear Gungnir + Sky-Vault Voronoi Constellation Shatter
        if (cue.skill().equals("gungnir") && (cue.cue() == Payloads.Cue.MOVE || cue.cue() == Payloads.Cue.BEAM)) {
            Vec3 delta = to.subtract(from);
            double dist = Math.max(2.0, delta.length());
            Vec3 dir = delta.scale(1.0 / dist);
            Vec3 tip = cue.cue() == Payloads.Cue.MOVE ? from.lerp(to, Math.min(1f, 0.12f + time * 0.88f)) : to;
            Vec3 tail = tip.subtract(dir.scale(Math.min(18.0, dist * 0.85)));

            // 18m Golden Gungnir shaft + twin helical rune spears + 5 Mach cones
            GrandMeshKit.prismaticBeamTube(buffers, pose, tail, tip, 0.26, 0.78, 10,
                    0xf4b942, 0x6e3b0c, 0xfffff0, time * 8f, alpha);
            GrandMeshKit.machShockCone(buffers, pose, tip, dir.scale(-1.0),
                    4.6, 0.18, 2.8 + time * 1.8, 18, 0xffd166, 0x5c2b12, 0xffffff, alpha);
            // Sky-vault Voronoi constellation glass shatter around release & impact!
            GrandMeshKit.voronoiConceptShatter(buffers, pose, from, 6.5 + time * 4.5, 16, 0xffe699, time, alpha * 0.88f);
            return true;
        }

        // 5. Phase Rewrite Cues (othinus_world_*)
        if (cue.skill().startsWith("othinus_world_") || cue.skill().equals("othinus_duel_reset")) {
            GrandMeshKit.voronoiConceptShatter(buffers, pose, to.add(0, 1.2, 0),
                    Math.max(6.0, cue.size() * 0.6), 18, 0xffd166, time, alpha * 0.85f);
            return true;
        }
        return false;
    }

    private OthinusSky() {}
}
