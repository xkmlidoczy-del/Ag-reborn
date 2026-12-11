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
        // The space exile owns the sky above the server's phase footprint.
        if (phase != OthinusPhase.SPACE || !state.ready()) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float age = mc.level.getGameTime() - state.began() + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float open = Mth.clamp(age / 36f, .12f, 1f);
        var anchor = Vec3.atBottomCenterOf(state.anchor()).subtract(camera);
        var buffers = mc.renderBuffers().bufferSource();
        var pose = event.getPoseStack().last();

        drawSpaceExile(buffers, pose, anchor, Math.max(42, state.radius() * 1.30), open, age);

        buffers.endBatch(BioGrandMaterial.IRIS_SOLID_SCULPT);
        buffers.endBatch(BioGrandMaterial.DARK_SHEATH);
        if (BioGrandMaterial.glowEnabled()) {
            buffers.endBatch(BioGrandMaterial.HDR_BRIGHT_CORE);
        }
        BioCosmicShaders.endCosmicBatches(buffers);
    }

    private static void drawSpaceExile(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                        double radius, float open, float age) {
        var ink = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        Vec3 zenith = anchor.add(0, 70, 0);
        for (int k = 0; k < 5; k++) {
            double angle = k * 2.39996 + .36;
            Vec3 axis = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            Vec3 side = new Vec3(-axis.z, 0, axis.x);
            Vec3 center = zenith.add(axis.scale(radius * (.28 + k * .095))).add(0, k * 5.0 - 10, 0);
            double span = radius * (.48 + k * .07) * open;
            Vec3 hinge0 = center.subtract(side.scale(span)).add(0, -8.5 + k * 1.1, 0);
            Vec3 hinge1 = center.add(side.scale(span * .88)).add(0, 6.5 - k * 1.45, 0);
            Vec3 drop = axis.scale((8.0 + k * 2.2) * open).add(0, -12.0 + k, 0);
            int seam = BioGrandMaterial.argb(k % 2 == 0 ? 0xa39ddb : 0xc0bbef, .55f * open, center);
            int shadow = BioGrandMaterial.argb(0x403768, .22f * open, center);
            Vec3 ridge = hinge0.lerp(hinge1, .50).subtract(drop.scale(.17));
            GrandMeshKit.quadGrad(ink, pose, hinge0, hinge1, hinge1.add(drop), hinge0.add(drop),
                    shadow, BioGrandMaterial.argb(0x26203f, 0, center));
            GrandMeshKit.quad(ink, pose, hinge0, ridge, ridge.add(0, .37, 0), hinge0.add(0, .16, 0), seam);
            GrandMeshKit.quad(ink, pose, ridge, hinge1, hinge1.add(0, .13, 0), ridge.add(0, .37, 0), seam);
        }
        for (int k = 0; k < 46; k++) {
            double a = k * 2.39996;
            double reach = radius * (.19 + (k % 13) / 10.5);
            Vec3 star = zenith.add(Math.cos(a) * reach, -27 + (k % 17) * 2.5, Math.sin(a) * reach);
            float shimmer = (.62f + .16f * Mth.sin(k * 2.1f + age * .039f)) * open;
            int starColor = BioGrandMaterial.argb(k % 4 == 0 ? 0xd6d5ff : 0xa2b9d9, shimmer, star);
            double d = k % 7 == 0 ? .36 : .15;
            GrandMeshKit.quad(ink, pose, star.add(-d, 0, .06), star.add(0, d, 0),
                    star.add(d, 0, -.06), star.add(0, -d, 0), starColor);
        }
    }

    private static void drawPhaseFold(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 center, Vec3 line,
                                       int oldRgb, int nextRgb, double span, float time, float alpha) {
        var ink = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        Vec3 normal = line.multiply(1, 0, 1).normalize();
        if (normal.lengthSqr() < 1e-6) normal = new Vec3(.632, 0, .775);
        Vec3 side = new Vec3(-normal.z, 0, normal.x);
        double spread = span * (.23 + time * .55);
        for (int i = 0; i < 5; i++) {
            double q = (i - 2) / 2.0;
            Vec3 footing = center.add(side.scale(q * spread)).add(normal.scale(q * q * time * 1.6));
            Vec3 hinge = footing.add(0, .66 + span * (.13 + .12 * (1 - Math.abs(q))), 0);
            Vec3 oldEdge = hinge.add(side.scale(-span * .16)).add(normal.scale(span * .13 * time));
            Vec3 newEdge = hinge.add(side.scale(span * .10)).subtract(normal.scale(span * .18 * time));
            float fade = alpha * BioGrandMaterial.nearCameraFade(hinge);
            int previous = BioGrandMaterial.argb(oldRgb, fade * .54f, oldEdge);
            int next = BioGrandMaterial.argb(nextRgb, fade * .73f, newEdge);
            Vec3 cut = normal.scale(.065 + .025 * time);
            GrandMeshKit.quadGrad(ink, pose, footing, hinge, oldEdge, footing.subtract(side.scale(span * .13)),
                    next, previous);
            GrandMeshKit.quadGrad(ink, pose, footing.add(cut), hinge.add(cut), newEdge,
                    footing.add(side.scale(span * .085)), previous, next);
            GrandMeshKit.quad(ink, pose, footing, hinge, hinge.add(cut), footing.add(cut), next);
        }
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
            // V6: Gravitational lens refraction halo around the descending Black Moon + ground pressure wave
            Vec3 lensSide = new Vec3(radius * 1.15, 0, 0);
            Vec3 lensUp = new Vec3(0, radius * 1.15, 0);
            BioCosmicShaders.quadRefraction(buffers, pose,
                    at.subtract(lensSide).subtract(lensUp), at.add(lensSide).subtract(lensUp),
                    at.add(lensSide).add(lensUp), at.subtract(lensSide).add(lensUp),
                    0f, 0f, 1f, 1f, 0xc8b6ff, 0.62f * alpha);
            BioFlipbookParticles.ring(buffers, pose, to.add(0, 0.16, 0), new Vec3(0, 1, 0),
                    radius * (0.75 + drop * 0.65), BioFlipbookParticles.Atlas.SHOCK_RING, drop, 0f,
                    0xd4a238, 0.80f * alpha, true);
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
            BioFlipbookParticles.ring(buffers, pose, center.add(0, 0.5, 0), new Vec3(0, 1, 0),
                    wingSpan * 0.48, BioFlipbookParticles.Atlas.SACRED_SIGIL, time, -time * 1.5f,
                    0xffe082, alpha * 0.76f, true);
            return true;
        }

        // 3. Sky Crossbow 10 Celestial Bolts (1.5x thicker crisp shafts)
        if (cue.skill().equals("othinus_sky_crossbow") && cue.step() >= 0
                && (cue.cue() == Payloads.Cue.BEAM || cue.cue() == Payloads.Cue.REFLECT)) {
            boolean tenth = cue.step() == 9;
            GrandMeshKit.prismaticBeamTube(buffers, pose, from.lerp(to, time * 0.45), to,
                    tenth ? 0.34 : 0.20, tenth ? 0.96 : 0.58, 10,
                    tenth ? 0xffbe42 : 0xc8b6ff, 0x2d1e59, 0xffffff, time * 6f, alpha * 0.92f);
            GrandMeshKit.machShockCone(buffers, pose, to, from.subtract(to).normalize(),
                    tenth ? 4.4 : 2.5, 0.28, tenth ? 3.4 : 1.9, 16,
                    0xffd166, 0x3b2366, 0xffffff, alpha * 0.84f);
            BioFlipbookParticles.billboard(buffers, pose, to, to,
                    tenth ? 3.2 : 1.8, time * 2.4f, BioFlipbookParticles.Atlas.STARDUST_GLOW, time,
                    tenth ? 0xffe48f : 0xd8c8ff, alpha * 0.88f, true);
            return true;
        }

        // 4. Spiral Golden Rune Spear Gungnir (V6.5: Full MOVE/BEAM/IMPACT/FIELD + Heaven-Shattering Pillar & Sigils)
        if (cue.skill().equals("gungnir") && (cue.cue() == Payloads.Cue.MOVE || cue.cue() == Payloads.Cue.BEAM
                || cue.cue() == Payloads.Cue.IMPACT || cue.cue() == Payloads.Cue.FIELD)) {
            Vec3 origin = cue.cue() == Payloads.Cue.IMPACT || cue.cue() == Payloads.Cue.FIELD
                    ? to.add(0, 18.0, 0) : from;
            Vec3 delta = to.subtract(origin);
            double dist = Math.max(4.0, delta.length());
            Vec3 dir = delta.scale(1.0 / dist);
            Vec3 tip = cue.cue() == Payloads.Cue.MOVE ? origin.lerp(to, Math.min(1f, 0.18f + time * 0.82f)) : to;
            Vec3 tail = tip.subtract(dir.scale(Math.min(20.0, dist * 0.88)));

            // Act I: Triple counter-rotating celestial rune circles (caster, mid-sky & ground impact)
            BioFlipbookParticles.ring(buffers, pose, origin.add(dir.scale(0.9)), dir,
                    3.4 + time * 1.8, BioFlipbookParticles.Atlas.SACRED_SIGIL, time, time * 2.6f,
                    0xffd166, alpha * 0.90f, true);
            BioFlipbookParticles.ring(buffers, pose, to.add(0, 11.5, 0), new Vec3(0, 1, 0),
                    7.2 + time * 2.8, BioFlipbookParticles.Atlas.SACRED_SIGIL, (time + 0.5f) % 1.0f, -time * 1.8f,
                    0xc8b6ff, alpha * 0.80f, true);
            BioFlipbookParticles.ring(buffers, pose, to.add(0, 0.20, 0), new Vec3(0, 1, 0),
                    4.2 + time * 5.2, BioFlipbookParticles.Atlas.SACRED_SIGIL, time, time * 2.0f,
                    0xffb703, alpha * 0.86f, true);

            // Act II: Massive dual-core spear pillar + feathered volumetric plasma column + spatial tear sheath
            GrandMeshKit.prismaticBeamTube(buffers, pose, tail, tip, 0.42, 1.25, 12,
                    0xf4b942, 0x4b1d70, 0xfffff4, time * 8f, alpha * 0.95f);
            Vec3 perpA = GrandMeshKit.orthoA(dir);
            Vec3 perpB = dir.cross(perpA).normalize();
            Vec3 pSpan = perpA.scale(1.55);
            BioCosmicShaders.quadVolumetricPlasma(buffers, pose, tail.subtract(pSpan), tail.add(pSpan),
                    tip.add(pSpan), tip.subtract(pSpan), 0f, 0f, 2.5f, 1f, 0xfff3c2, 0xb87dff, alpha * 0.78f);
            for (int r = 0; r < 2; r++) {
                double ang = time * 6.0 + r * Math.PI * 0.5;
                Vec3 offset = perpA.scale(Math.cos(ang) * 1.35).add(perpB.scale(Math.sin(ang) * 1.35));
                BioCosmicShaders.quadRefraction(buffers, pose,
                        tail.subtract(offset), tail.add(offset),
                        tip.add(offset), tip.subtract(offset),
                        0f, 0f, 1f, 1f, 0xe8d5ff, alpha * 0.72f);
            }
            GrandMeshKit.machShockCone(buffers, pose, tip, dir.scale(-1.0),
                    5.2, 0.25, 3.4 + time * 2.2, 18, 0xffd166, 0x421963, 0xffffff, alpha * 0.88f);
            GrandMeshKit.voronoiConceptShatter(buffers, pose, to.add(0, 1.4, 0), 5.6 + time * 4.2, 14,
                    0xffe699, time, alpha * 0.80f);

            // Act III: Ground shockwaves & starburst flare
            BioFlipbookParticles.ring(buffers, pose, to.add(0, 0.22, 0), new Vec3(0, 1, 0),
                    2.6 + time * 7.8, BioFlipbookParticles.Atlas.SHOCK_RING, time, 0f,
                    0xffe08a, alpha * 0.90f, true);
            BioFlipbookParticles.billboard(buffers, pose, to.add(0, 1.2, 0), to,
                    3.2 + time * 2.4, time * 1.4f, BioFlipbookParticles.Atlas.STARDUST_GLOW, time,
                    0xffffff, alpha * 0.88f, true);
            return true;
        }

        if (cue.skill().startsWith("othinus_world_") || cue.skill().equals("othinus_duel_reset")) {
            if (cue.cue() != Payloads.Cue.FIELD) return true;
            OthinusPhase outgoing = OthinusPhase.read(current().phase());
            int shade = outgoing == null ? 0xd0bca1 : outgoing.color;
            drawPhaseFold(buffers, pose, to.add(0, .14, 0), to.subtract(from),
                    shade, 0xf0d19c, Math.max(4.5, Math.min(17, cue.size() * .49)), time, alpha);
            return true;
        }
        return false;
    }

    private OthinusSky() {}
}
