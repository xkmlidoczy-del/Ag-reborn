package cn.academy.biohum.client;

import cn.academy.biohum.Payloads;
import cn.academy.biohum.PresentationConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Stage 4 visual aftermath scars for T5-T7 high-tier skills: glowing ground fissures, hovering prism shards,
 * Styx river ripples, Wonderland portal afterimages, and spacetime void seams with < 4m near-camera fade.
 */
public final class AftermathScarFx {
    private static ClientLevel seenLevel;
    private static final Map<UUID, Payloads.AftermathScar> SCARS = new LinkedHashMap<>();

    public static void receive(Payloads.AftermathScar scar) {
        var mc = Minecraft.getInstance();
        if (mc.level != seenLevel) {
            seenLevel = mc.level;
            SCARS.clear();
        }
        if (scar != null && scar.duration() > 0) {
            SCARS.put(scar.id(), scar);
            if (SCARS.size() > 36) {
                var oldest = SCARS.keySet().iterator().next();
                SCARS.remove(oldest);
            }
        }
    }

    public static void clear() {
        seenLevel = null;
        SCARS.clear();
    }

    private static float scarFade(Vec3 camRel) {
        double dist = camRel.length();
        if (dist >= 4.0) return 1.0f;
        if (dist <= 1.0) return 0.0f;
        float u = (float) ((dist - 1.0) / 3.0);
        return u * u * (3.0f - 2.0f * u);
    }

    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (PresentationConfig.worldPresenceMode() == PresentationConfig.WorldPresenceMode.OFF) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (mc.level != seenLevel) {
            seenLevel = mc.level;
            SCARS.clear();
            return;
        }
        if (SCARS.isEmpty()) return;

        long now = mc.level.getGameTime();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        SCARS.values().removeIf(s -> now - s.started() > s.duration());
        if (SCARS.isEmpty()) return;

        Vec3 cam = event.getCamera().getPosition();
        var buffers = mc.renderBuffers().bufferSource();
        var pose = event.getPoseStack().last();

        for (var scar : SCARS.values()) {
            Vec3 centerRel = scar.center().subtract(cam);
            if (centerRel.lengthSqr() > 160.0 * 160.0) continue;
            float age = (now - scar.started()) + partial;
            float u = Mth.clamp(age / Math.max(1f, scar.duration()), 0f, 1f);
            float lifeAlpha = u < 0.70f ? 1.0f : 1.0f - ((u - 0.70f) / 0.30f);
            float alpha = lifeAlpha * scarFade(centerRel);
            if (alpha <= 0.02f) continue;

            drawScar(buffers, pose, scar, centerRel, age, alpha);
        }

        buffers.endBatch(BioGrandMaterial.IRIS_SOLID_SCULPT);
        buffers.endBatch(BioGrandMaterial.DARK_SHEATH);
        if (BioGrandMaterial.glowEnabled()) {
            buffers.endBatch(BioGrandMaterial.HDR_BRIGHT_CORE);
        }
        BioCosmicShaders.endCosmicBatches(buffers);
    }

    private static void drawScar(MultiBufferSource buffers, PoseStack.Pose pose, Payloads.AftermathScar scar,
                                 Vec3 c, float age, float alpha) {
        double r = Math.max(3.5, scar.radius());
        int pRgb = scar.primaryRgb();
        int aRgb = scar.accentRgb();
        switch (scar.kind()) {
            case "dharma_fissure" -> {
                GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, c.add(0, 0.14, 0), r * 0.78,
                        false, null, age, pRgb, 0x241505, aRgb, alpha * 0.72f);
                BioFlipbookParticles.ring(buffers, pose, c.add(0, 0.22, 0), new Vec3(0, 1, 0),
                        r * 0.85, BioFlipbookParticles.Atlas.SACRED_SIGIL, (age * 0.02f) % 1f, age * 0.015f, pRgb, alpha * 0.75f, true);
            }
            case "prism_shards" -> {
                GrandMeshKit.cosmicPlanetaryRing(buffers, pose, c.add(0, 0.55, 0), new Vec3(0, 1, 0),
                        r * 0.45, r * 0.65, 0.25, 18, age * 0.04f, pRgb, aRgb, false, alpha * 0.75f);
                var hdr = BioGrandMaterial.glowEnabled() ? buffers.getBuffer(BioGrandMaterial.HDR_BRIGHT_CORE) : null;
                var solid = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);
                for (int i = 0; i < 6; i++) {
                    double ang = i * (Math.PI / 3.0) + age * 0.025f;
                    Vec3 p = c.add(Math.cos(ang) * r * 0.55, 0.8 + Math.sin(age * 0.12 + i) * 0.45, Math.sin(ang) * r * 0.55);
                    int col = BioGrandMaterial.argb(i % 2 == 0 ? pRgb : aRgb, alpha * 0.85f, p);
                    GrandMeshKit.quad(hdr != null ? hdr : solid, pose,
                            p.add(-0.35, -0.5, 0), p.add(0.35, -0.2, 0), p.add(0.15, 0.65, 0), p.add(-0.25, 0.45, 0), col);
                }
            }
            case "styx_ripple" -> {
                BioFlipbookParticles.ring(buffers, pose, c.add(0, 0.16, 0), new Vec3(0, 1, 0),
                        r * (0.65 + 0.15 * Mth.sin(age * 0.08f)), BioFlipbookParticles.Atlas.SHOCK_RING,
                        (age * 0.02f) % 1f, -age * 0.02f, pRgb, alpha * 0.72f, true);
                GrandMeshKit.cosmicPlanetaryRing(buffers, pose, c.add(0, 0.45, 0), new Vec3(0, 1, 0),
                        r * 0.35, r * 0.48, 0.18, 20, -age * 0.03f, pRgb, aRgb, false, alpha * 0.68f);
            }
            case "portal_shimmer" -> {
                Vec3 right = new Vec3(1.1, 0, 0), up = new Vec3(0, 2.4, 0);
                BioCosmicShaders.quadCosmicPortal(buffers, pose,
                        c.subtract(right), c.add(right), c.add(right).add(up), c.subtract(right).add(up),
                        0f, 0f, 1f, 1f, pRgb, aRgb, alpha * 0.68f);
            }
            case "void_seam" -> {
                Vec3 dir = scar.axis().multiply(1, 0, 1);
                if (dir.lengthSqr() < 1e-4) dir = new Vec3(1, 0, 0);
                dir = dir.normalize();
                Vec3 side = new Vec3(-dir.z, 0, dir.x).scale(1.1);
                Vec3 p0 = c.subtract(dir.scale(r * 0.55)).add(0, 1.1, 0);
                Vec3 p1 = c.add(dir.scale(r * 0.55)).add(0, 2.4, 0);
                BioCosmicShaders.quadRefraction(buffers, pose, p0.subtract(side), p1.subtract(side),
                        p1.add(side), p0.add(side), 0f, 0f, 1f, 1f, pRgb, alpha * 0.64f);
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, java.util.List.of(p0, p1),
                        0.32, 0.18, pRgb, 0x160c26, aRgb, alpha * 0.80f);
            }
            default -> {
                BioFlipbookParticles.ring(buffers, pose, c.add(0, 0.14, 0), new Vec3(0, 1, 0),
                        r * 0.72, BioFlipbookParticles.Atlas.SHOCK_RING, (age * 0.015f) % 1f, 0f, pRgb, alpha * 0.68f, true);
                GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, c.add(0, 0.12, 0), r * 0.55,
                        false, null, age, pRgb, 0x1c120d, aRgb, alpha * 0.58f);
            }
        }
    }

    private AftermathScarFx() {}
}
