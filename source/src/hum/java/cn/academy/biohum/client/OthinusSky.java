package cn.academy.biohum.client;

import cn.academy.biohum.OthinusPhase;
import cn.academy.biohum.Payloads;
import com.mojang.blaze3d.vertex.PoseStack;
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
 * Preserves character & hit-point visibility via near-camera attenuation and elevated celestial framing.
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
        // The empty space phase has its own celestial vault. Terrestrial scenes keep their skyline.
        if (phase != OthinusPhase.SPACE) return;
        var mc = Minecraft.getInstance();
        float age = mc.level.getGameTime() - state.began() + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float open = Mth.clamp(age / 36f, 0.12f, 1.0f);
        var anchor = Vec3.atBottomCenterOf(state.anchor()).subtract(camera);
        var buffers = mc.renderBuffers().bufferSource();
        var pose = event.getPoseStack().last();

        int nebPrimary = 0x3c1e70;
        int nebAccent = 0xffd166;

        Vec3 zenith = anchor.add(0, 72.0, 0);
        double riftR = Math.max(42.0, state.radius() * 1.45) * open;
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, zenith, new Vec3(0.08, 1.0, -0.05),
                riftR * 0.18, riftR, 2.0, 28, age * 0.008f, nebPrimary, nebAccent, false, 0.84f);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, zenith.add(0, -2.5, 0), new Vec3(-0.12, 1.0, 0.09),
                riftR * 0.58, riftR * 0.64, 1.3, 32, -age * 0.015f, 0xd9a843, 0xfff6cc, true, 0.92f);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, zenith.add(0, -5.0, 0), new Vec3(0.16, 1.0, 0.12),
                riftR * 0.32, riftR * 0.36, 1.0, 24, age * 0.022f, 0xc79232, 0xffffff, true, 0.92f);

        if (age < 90f) {
            float fade = 1.0f - Mth.clamp((age - 55f) / 35f, 0f, 1f);
            GrandMeshKit.voronoiConceptShatter(buffers, pose, anchor.add(0, 6.5, 0),
                    Math.max(12.0, state.radius() * open), 12, nebAccent, age / 90f, fade * 0.52f);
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
        // Follow the same 34-tick descent as the server's gravity center.
        if (cue.skill().equals("othinus_black_moon") && cue.cue() == Payloads.Cue.MOVE) {
            float drop = Mth.clamp(time * 35f / 34f, 0f, 1f);
            double radius = Math.max(9.5, Math.min(15.0, cue.size() * 0.42)) * (0.52 + 0.48 * Math.min(1f, time * 2.4f));
            Vec3 at = from.lerp(to, drop);

            GrandMeshKit.sculptedSphere(buffers, pose, at, radius, 14, 28,
                    0x110b22, 0xe8b454, true, false, 0.94f * alpha);
            GrandMeshKit.cosmicPlanetaryRing(buffers, pose, at, new Vec3(0.22, 1.0, -0.16),
                    radius * 1.08, radius * 1.38, 0.65, 28, time * 3.0f, 0xc98e24, 0xfff2c2, true, 0.85f * alpha);
            GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, to, radius * 1.05, false, null,
                    time * 24f, 0x2d1b4e, 0x0d071a, 0xffd166, alpha * 0.76f);
            return true;
        }

        // 2. 90m-Wingspan 3D Skeletal Star-Bone Sky Crossbow Construct
        if (cue.skill().equals("othinus_sky_crossbow") && cue.cue() == Payloads.Cue.FIELD) {
            float open = Math.min(1f, 0.30f + time * 4.5f);
            double wingSpan = Math.max(30.0, cue.size() * 0.65) * open;
            Vec3 center = to;

            Vec3 nose = center.add(0, -4.2, wingSpan * 0.36);
            Vec3 tail = center.add(0, 3.4, -wingSpan * 0.42);
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(tail, center, nose),
                    1.45, 1.15, 0xe8dcc4, 0x4a3b28, 0xfff6d6, alpha * 0.92f);

            for (int sign : new int[]{-1, 1}) {
                Vec3 midLimb = center.add(sign * wingSpan * 0.46, -1.2, wingSpan * 0.14);
                Vec3 limbTip = center.add(sign * wingSpan * 0.95, -5.2, -wingSpan * 0.18);
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(nose, midLimb, limbTip),
                        1.15, 0.78, 0xf0e6d2, 0x5c472c, 0xfff3b8, alpha * 0.92f);
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(limbTip, tail),
                        0.22, 0.18, 0xffd166, 0x734f12, 0xffffff, alpha * 0.92f);
            }
            GrandMeshKit.cosmicPlanetaryRing(buffers, pose, center, new Vec3(0, 1, 0),
                    wingSpan * 0.35, wingSpan * 0.46, 0.7, 24, time * 2.5f, 0xd4a238, 0xfff8dc, true, alpha * 0.88f);
            return true;
        }

        // 3. Sky Crossbow 10 Celestial Bolts
        if (cue.skill().equals("othinus_sky_crossbow") && cue.step() >= 0
                && (cue.cue() == Payloads.Cue.BEAM || cue.cue() == Payloads.Cue.REFLECT)) {
            boolean tenth = cue.step() == 9;
            GrandMeshKit.prismaticBeamTube(buffers, pose, from.lerp(to, time * 0.45), to,
                    tenth ? 0.22 : 0.13, tenth ? 0.64 : 0.38, 8,
                    tenth ? 0xffbe42 : 0xc8b6ff, 0x2d1e59, 0xffffff, time * 6f, alpha * 0.90f);
            GrandMeshKit.machShockCone(buffers, pose, to, from.subtract(to).normalize(),
                    tenth ? 3.8 : 2.1, 0.24, tenth ? 2.9 : 1.55, 16,
                    0xffd166, 0x3b2366, 0xffffff, alpha * 0.82f);
            return true;
        }

        // 4. Spiral Golden Rune Spear Gungnir (offset shatter behind release so Othinus's throw posture stays crisp)
        if (cue.skill().equals("gungnir") && (cue.cue() == Payloads.Cue.MOVE || cue.cue() == Payloads.Cue.BEAM)) {
            Vec3 delta = to.subtract(from);
            double dist = Math.max(2.0, delta.length());
            Vec3 dir = delta.scale(1.0 / dist);
            Vec3 tip = cue.cue() == Payloads.Cue.MOVE ? from.lerp(to, Math.min(1f, 0.12f + time * 0.88f)) : to;
            Vec3 tail = tip.subtract(dir.scale(Math.min(16.0, dist * 0.82)));

            GrandMeshKit.prismaticBeamTube(buffers, pose, tail, tip, 0.20, 0.58, 10,
                    0xf4b942, 0x6e3b0c, 0xfffff0, time * 8f, alpha * 0.92f);
            GrandMeshKit.machShockCone(buffers, pose, tip, dir.scale(-1.0),
                    3.6, 0.16, 2.2 + time * 1.4, 16, 0xffd166, 0x5c2b12, 0xffffff, alpha * 0.84f);
            GrandMeshKit.voronoiConceptShatter(buffers, pose, from.add(dir.scale(1.8)), 4.5 + time * 3.5, 12,
                    0xffe699, time, alpha * 0.72f);
            return true;
        }

        if (cue.skill().startsWith("othinus_world_") || cue.skill().equals("othinus_duel_reset")) {
            GrandMeshKit.voronoiConceptShatter(buffers, pose, to.add(0, 1.6, 0),
                    Math.max(5.0, cue.size() * 0.52), 14, 0xffd166, time, alpha * 0.72f);
            return true;
        }
        return false;
    }

    private OthinusSky() {}
}
