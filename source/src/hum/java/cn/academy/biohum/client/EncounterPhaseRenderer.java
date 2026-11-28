package cn.academy.biohum.client;

import cn.academy.biohum.EncounterDomainManager;
import cn.academy.biohum.Payloads;
import cn.academy.biohum.PresentationConfig;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Client renderer for Othinus's 5-beat local encounter phase domain and coordinator
 * for High Priest's TectonicRidgeRenderer.
 *
 * Strictly avoids any floating semi-transparent sky dome or global time/weather hijack.
 * Renders depth-occluded architectural cross-sections, far-to-near windup cues,
 * 64-96m parallax alternate skyline visible through street gaps & facade apertures,
 * building-occluded Black Moon, and 3D shaded low-gravity lifting street debris with contact shadows.
 */
public final class EncounterPhaseRenderer {
    private static final RenderType SOLID_PHASE = RenderType.create(
            "biohum_phase_solid",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.TRIANGLES,
            65536,
            false,
            false,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionColorShader))
                    .setTransparencyState(RenderStateShard.NO_TRANSPARENCY)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_DEPTH_WRITE)
                    .createCompositeState(false)
    );

    private static final RenderType PHASE_TRANSLUCENT = RenderType.create(
            "biohum_phase_translucent",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.TRIANGLES,
            65536,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionColorShader))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false)
    );

    private static ClientLevel seenLevel;
    private static final Map<UUID, Payloads.DomainState> ACTIVE = new LinkedHashMap<>();

    public static void receive(Payloads.DomainState state) {
        var mc = Minecraft.getInstance();
        if (mc.level != seenLevel) {
            seenLevel = mc.level;
            ACTIVE.clear();
        }
        if (state.kind() == null || state.kind().isEmpty()) {
            ACTIVE.remove(state.id());
        } else {
            BioGrandMaterial.setGlowEnabled(state.glowEnabled());
            ACTIVE.put(state.id(), state);
        }
    }

    public static int activeCount() { return ACTIVE.size(); }

    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (mc.level != seenLevel) {
            seenLevel = mc.level;
            ACTIVE.clear();
            return;
        }
        if (ACTIVE.isEmpty()) return;

        Vec3 camera = event.getCamera().getPosition();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        PoseStack stack = event.getPoseStack();

        // 1. Render High Priest's shared-heightfield tectonic mountains (opaque depth-writing)
        TectonicRidgeRenderer.renderAll(ACTIVE.values(), stack, camera, partial);

        // 2. Render Othinus's 5-beat local encounter phase domains
        long now = mc.level.getGameTime();
        var buffers = mc.renderBuffers().bufferSource();
        var pose = stack.last();

        for (var d : ACTIVE.values()) {
            if (!EncounterDomainManager.KIND_OTHINUS.equals(d.kind())) continue;
            Vec3 origin = Vec3.atBottomCenterOf(d.origin());
            if (camera.distanceTo(origin) > 116.0) continue;

            float age = (now - d.started()) + partial;
            Vec3 anchor = Vec3.atBottomCenterOf(d.anchor());
            double fx = d.dirX(), fz = d.dirZ();
            double rx = -fz, rz = fx;
            boolean glow = d.glowEnabled();

            var solid = buffers.getBuffer(SOLID_PHASE);
            var trans = buffers.getBuffer(PHASE_TRANSLUCENT);

            if (d.restoring()) {
                float rAge = (now - d.restoreStarted()) + partial;
                float rT = Mth.clamp(rAge / 36.0f, 0f, 1f);
                renderRestoreWave(trans, pose, anchor, camera, d.radius(), rT, glow);
            } else {
                // Beat 1: Windup (0..26t ~ 1.3s) — 3 far-to-near environmental cues
                if (age < EncounterDomainManager.OTHINUS_WINDUP + 10) {
                    float wT = Mth.clamp(age / (float) EncounterDomainManager.OTHINUS_WINDUP, 0f, 1f);
                    renderWindupCues(trans, pose, origin, anchor, camera, fx, fz, rx, rz, wT);
                }

                // Beat 2: Takeover (26..96t) — Sweeping oblique phase boundary plane with architectural cross-section
                if (age >= EncounterDomainManager.OTHINUS_WINDUP && age <= 105) {
                    float sweepT = Mth.clamp((age - EncounterDomainManager.OTHINUS_WINDUP) / 56.0f, 0f, 1f);
                    double waveDist = Mth.lerp(sweepT, -d.radius(), d.radius() + 2.0);
                    renderObliqueBoundaryPlane(solid, trans, pose, origin, camera, fx, fz, rx, rz, d.radius(), waveDist, glow);
                }

                // Beat 3 & 4: Rewrite + Climax (50..226t) — Depth-occluded 64-96m parallax skyline behind apertures & roofs
                if (age >= 48) {
                    float skyIn = Mth.clamp((age - 48f) / 28f, 0f, 1f);
                    renderParallaxHorizon(solid, trans, pose, origin, camera, fx, fz, rx, rz, skyIn, glow);
                }

                // Beat 4: Climax (146..226t) — Building-occluded Black Moon + 3D shaded lifting debris with contact shadows
                if (age >= EncounterDomainManager.OTHINUS_REWRITE_END - 8) {
                    float cT = Mth.clamp((age - (EncounterDomainManager.OTHINUS_REWRITE_END - 8)) / 32f, 0f, 1f);
                    float cAge = Math.max(0f, age - EncounterDomainManager.OTHINUS_REWRITE_END);
                    renderOccludedBlackMoon(solid, trans, pose, origin, camera, fx, fz, rx, rz, cT, glow);
                    renderLiftingDebris(solid, trans, pose, origin, camera, fx, fz, rx, rz, cT, cAge);
                }
            }
            buffers.endBatch(SOLID_PHASE);
            buffers.endBatch(PHASE_TRANSLUCENT);
        }
    }

    /**
     * Beat 1 (Windup): 3 distinct far-to-near environmental cues so player locates caster before release:
     * 1) Distant facade window shadows rising upward (s ~ +11)
     * 2) Streetlamp shadow detaching from lamppost base & sweeping across asphalt
     * 3) Crosswalk pavement reflection lines converging toward origin
     */
    private static void renderWindupCues(VertexConsumer trans, PoseStack.Pose pose,
                                         Vec3 origin, Vec3 anchor, Vec3 camera,
                                         double fx, double fz, double rx, double rz, float t) {
        // Cue 1: Distant window shadows rising on opposite facade (t in 0.0..0.75)
        float c1 = Mth.clamp(t / 0.65f, 0f, 1f);
        int winCol = ((int) (0xB8 * (1f - 0.3f * c1)) << 24) | 0x161224;
        for (int i = -2; i <= 2; i++) {
            double cx = origin.x + fx * 11.2 + rx * (i * 2.2) - camera.x;
            double cz = origin.z + fz * 11.2 + rz * (i * 2.2) - camera.z;
            double cy = origin.y + 2.2 + c1 * 4.4 - camera.y;
            double w = 0.65, h = 1.15;
            TectonicRidgeRenderer.quad(trans, pose,
                    cx - rx * w, cy, cz - rz * w,
                    cx + rx * w, cy, cz + rz * w,
                    cx + rx * w, cy + h, cz + rz * w,
                    cx - rx * w, cy + h, cz - rz * w, winCol);
        }

        // Cue 2: Streetlamp shadow detaching from lamppost column (t in 0.25..1.0)
        if (t > 0.22f) {
            float c2 = Mth.clamp((t - 0.22f) / 0.78f, 0f, 1f);
            double angle = c2 * 1.35; // rotates away from true sun direction
            double sx = fx * Math.cos(angle) - rx * Math.sin(angle);
            double sz = fz * Math.cos(angle) - rz * Math.sin(angle);
            double ax = anchor.x - camera.x, ay = anchor.y + 0.04 - camera.y, az = anchor.z - camera.z;
            double px = -sz * 0.26, pz = sx * 0.26;
            int shCol = ((int) (0xC8 * Math.min(1f, c2 * 1.4f)) << 24) | 0x0b0a14;
            TectonicRidgeRenderer.quad(trans, pose,
                    ax - px, ay, az - pz,
                    ax + px, ay, az + pz,
                    ax + sx * 6.5 + px * 1.8, ay, az + sz * 6.5 + pz * 1.8,
                    ax + sx * 6.5 - px * 1.8, ay, az + sz * 6.5 - pz * 1.8, shCol);
        }

        // Cue 3: Crosswalk edge refraction lines converging near street center (t in 0.45..1.0)
        if (t > 0.42f) {
            float c3 = Mth.clamp((t - 0.42f) / 0.58f, 0f, 1f);
            int lineCol = ((int) (0x96 * c3) << 24) | 0xc7b4e8;
            for (int i = -2; i <= 2; i++) {
                double dist = Mth.lerp(c3, 6.5, 1.4);
                double x0 = origin.x + fx * dist + rx * (i * 1.6) - camera.x;
                double z0 = origin.z + fz * dist + rz * (i * 1.6) - camera.z;
                double y0 = origin.y + 0.06 - camera.y;
                TectonicRidgeRenderer.quad(trans, pose,
                        x0 - rx * 0.14, y0, z0 - rz * 0.14,
                        x0 + rx * 0.14, y0, z0 + rz * 0.14,
                        x0 + fx * 1.9 + rx * 0.14, y0, z0 + fz * 1.9 + rz * 0.14,
                        x0 + fx * 1.9 - rx * 0.14, y0, z0 + fz * 1.9 - rz * 0.14, lineCol);
            }
        }
    }

    /**
     * Beat 2 (Takeover): Sweeping oblique phase boundary plane.
     * Matches server wavefront key (s * 0.88 + l * 0.48 = waveDist).
     * Renders crisp architectural cross-section ribbon with dark interior cut & subtle amber/violet seam.
     */
    private static void renderObliqueBoundaryPlane(VertexConsumer solid, VertexConsumer trans, PoseStack.Pose pose,
                                                   Vec3 origin, Vec3 camera,
                                                   double fx, double fz, double rx, double rz,
                                                   int radius, double waveDist, boolean glow) {
        // Plane normal in world space: n = 0.88 * f + 0.48 * r; tangent along plane: t = -0.48 * f + 0.88 * r
        double nx = fx * 0.88 + rx * 0.48;
        double nz = fz * 0.88 + rz * 0.48;
        double tx = -fx * 0.48 + rx * 0.88;
        double tz = -fz * 0.48 + rz * 0.88;

        double span = radius * 0.96;
        double cx = origin.x + nx * waveDist - camera.x;
        double cz = origin.z + nz * waveDist - camera.z;
        double yBot = origin.y - 2.0 - camera.y;
        double yTop = origin.y + 18.0 - camera.y;
        double tiltX = nx * 2.2, tiltZ = nz * 2.2; // oblique slash tilt

        // Crisp dark cross-section frame strip at the cut edge
        int cutCol = 0xAA171326;
        TectonicRidgeRenderer.quad(trans, pose,
                cx - tx * span, yBot, cz - tz * span,
                cx + tx * span, yBot, cz + tz * span,
                cx + tx * span + tiltX, yTop, cz + tz * span + tiltZ,
                cx - tx * span + tiltX, yTop, cz - tz * span + tiltZ, cutCol);

        // Sharp leading architectural cut edge (0.28m thick solid seam)
        if (glow) {
            int seamCol = 0xD8E2B46E;
            double thick = 0.22;
            TectonicRidgeRenderer.quad(trans, pose,
                    cx - tx * span - nx * thick, yBot, cz - tz * span - nz * thick,
                    cx + tx * span - nx * thick, yBot, cz + tz * span - nz * thick,
                    cx + tx * span + tiltX + nx * thick, yTop, cz + tz * span + tiltZ + nz * thick,
                    cx - tx * span + tiltX + nx * thick, yTop, cz - tz * span + tiltZ + nz * thick, seamCol);
        }
    }

    /**
     * Beat 3 & 4: Depth-occluded procedural alternate city skyline (64-96m apparent visual depth).
     * Strictly depth-tested against real street buildings so it ONLY shows through the carved
     * facade aperture and above the rewritten roofline — never a dome covering the street!
     */
    private static void renderParallaxHorizon(VertexConsumer solid, VertexConsumer trans, PoseStack.Pose pose,
                                              Vec3 origin, Vec3 camera,
                                              double fx, double fz, double rx, double rz,
                                              float fadeIn, boolean glow) {
        if (fadeIn <= 0.02f) return;
        // Place distant monolithic towers at 72..88 blocks along forward sector (64-96m scale feel)
        int[] offsets = {-36, -24, -13, -3, 7, 18, 30, 42};
        int[] widths  = {  9,   7,   8,  6, 9,  8,  7, 10};
        int[] heights = { 34,  48,  29, 54, 42, 60, 36, 46};

        int towerDark = ((int) (235 * fadeIn) << 24) | 0x100e1c;
        int towerEdge = ((int) (185 * fadeIn) << 24) | (glow ? 0x3b2c5c : 0x22202d);

        for (int i = 0; i < offsets.length; i++) {
            double dist = 74.0 + (i % 3) * 6.5;
            double cx = origin.x + fx * dist + rx * offsets[i] - camera.x;
            double cz = origin.z + fz * dist + rz * offsets[i] - camera.z;
            double y0 = origin.y - 4.0 - camera.y;
            double y1 = origin.y + heights[i] * fadeIn - camera.y;
            double hw = widths[i] * 0.5;

            TectonicRidgeRenderer.quad(trans, pose,
                    cx - rx * hw, y0, cz - rz * hw,
                    cx + rx * hw, y0, cz + rz * hw,
                    cx + rx * hw, y1, cz + rz * hw,
                    cx - rx * hw, y1, cz - rz * hw, towerDark);

            // Subtle architectural cornice rim on tower edge
            TectonicRidgeRenderer.quad(trans, pose,
                    cx + rx * (hw - 0.6), y0, cz + rz * (hw - 0.6),
                    cx + rx * hw, y0, cz + rz * hw,
                    cx + rx * hw, y1, cz + rz * hw,
                    cx + rx * (hw - 0.6), y1, cz + rz * (hw - 0.6), towerEdge);
        }
    }

    /**
     * Beat 4 (Climax): Building-occluded Black Moon pressing into the street sky gap.
     * Rendered with LEQUAL depth testing at 62m behind the opposite building so the real
     * street architecture genuinely occludes its lower arc!
     */
    private static void renderOccludedBlackMoon(VertexConsumer solid, VertexConsumer trans, PoseStack.Pose pose,
                                                Vec3 origin, Vec3 camera,
                                                double fx, double fz, double rx, double rz,
                                                float appear, boolean glow) {
        if (appear <= 0.01f) return;
        double dist = 62.0;
        // Positioned low enough behind the opposite roofline that buildings physically occlude its lower half
        double cx = origin.x + fx * dist + rx * 4.5 - camera.x;
        double cy = origin.y + Mth.lerp(appear, 38.0, 21.5) - camera.y;
        double cz = origin.z + fz * dist + rz * 4.5 - camera.z;
        double radius = 15.5 * (0.65 + 0.35 * appear);

        int segs = PresentationConfig.quality() == PresentationConfig.Quality.LOW ? 20 : 32;
        int coreCol = 0xFF06050A;
        int rimCol = glow ? ((int) (215 * appear) << 24) | 0x9b6b3a : 0xCC24202E;

        for (int i = 0; i < segs; i++) {
            double a0 = (i * Math.PI * 2.0) / segs;
            double a1 = ((i + 1) * Math.PI * 2.0) / segs;
            double x0 = cx + rx * Math.cos(a0) * radius;
            double y0 = cy + Math.sin(a0) * radius;
            double z0 = cz + rz * Math.cos(a0) * radius;
            double x1 = cx + rx * Math.cos(a1) * radius;
            double y1 = cy + Math.sin(a1) * radius;
            double z1 = cz + rz * Math.cos(a1) * radius;

            // Opaque dark eclipse core (depth-tested against real buildings!)
            TectonicRidgeRenderer.tri(solid, pose,
                    cx, cy, cz, coreCol,
                    x0, y0, z0, coreCol,
                    x1, y1, z1, coreCol);

            // Thin lunar eclipse corona crescent
            double rOut = radius * 1.07;
            double ox0 = cx + rx * Math.cos(a0) * rOut;
            double oy0 = cy + Math.sin(a0) * rOut;
            double oz0 = cz + rz * Math.cos(a0) * rOut;
            double ox1 = cx + rx * Math.cos(a1) * rOut;
            double oy1 = cy + Math.sin(a1) * rOut;
            double oz1 = cz + rz * Math.cos(a1) * rOut;
            TectonicRidgeRenderer.quad(trans, pose, x0, y0, z0, x1, y1, z1, ox1, oy1, oz1, ox0, oy0, oz0, rimCol);
        }
    }

    /**
     * Beat 4 (Climax): 3D shaded street debris chunks lifting along a unified oblique low-gravity vector,
     * with backlit dark undersides and contact shadows projected on the pavement below for clear scale.
     */
    private static void renderLiftingDebris(VertexConsumer solid, VertexConsumer trans, PoseStack.Pose pose,
                                            Vec3 origin, Vec3 camera,
                                            double fx, double fz, double rx, double rz,
                                            float appear, float climaxAge) {
        if (appear <= 0.02f) return;
        int count = PresentationConfig.quality() == PresentationConfig.Quality.LOW ? 8 : 16;
        // Unified oblique pull vector: slightly backward & upward
        double pullX = -fx * 0.35 + rx * 0.22;
        double pullZ = -fz * 0.35 + rz * 0.22;

        for (int i = 0; i < count; i++) {
            double baseS = -5.5 + (i % 4) * 3.8 + ((i / 4) % 2) * 1.4;
            double baseL = -6.5 + (i / 4) * 4.5;
            double phase = (i * 0.19) % 1.0;
            double lift = appear * (0.85 + 3.2 * ((climaxAge * 0.012 + phase) % 1.0));

            double bx = origin.x + fx * baseS + rx * baseL;
            double bz = origin.z + fz * baseS + rz * baseL;

            double wx = bx + pullX * lift - camera.x;
            double wy = origin.y + 0.45 + lift - camera.y;
            double wz = bz + pullZ * lift - camera.z;

            double sx = 0.28 + (i % 3) * 0.14;
            double sy = 0.18 + (i % 2) * 0.12;
            double sz = 0.26 + ((i + 1) % 3) * 0.13;

            // Shaded 3D chunk (lit top, mid side, dark backlit underside)
            TectonicRidgeRenderer.drawShadedBox(solid, pose, wx, wy, wz, sx, sy, sz,
                    0xff70737c, 0xff464852, 0xff1c1d24);

            // Ground contact shadow directly underneath chunk for clear spatial scale
            double shadowScale = Math.max(0.45, 1.0 - lift * 0.12);
            double shY = origin.y + 0.05 - camera.y;
            int shCol = ((int) (130 * shadowScale * appear) << 24) | 0x07070c;
            TectonicRidgeRenderer.quad(trans, pose,
                    wx - sx * shadowScale, shY, wz - sz * shadowScale,
                    wx + sx * shadowScale, shY, wz - sz * shadowScale,
                    wx + sx * shadowScale, shY, wz + sz * shadowScale,
                    wx - sx * shadowScale, shY, wz + sz * shadowScale, shCol);
        }
    }

    /**
     * Beat 5 (Restore): Outward-from-anchor restoration ring as street terraces reconnect.
     */
    private static void renderRestoreWave(VertexConsumer trans, PoseStack.Pose pose,
                                          Vec3 anchor, Vec3 camera, int radius, float t, boolean glow) {
        double r = Mth.lerp(t, 1.0, radius + 2.0);
        int segs = 28;
        float alpha = (1.0f - t) * (glow ? 0.55f : 0.30f);
        int col = ((int) (alpha * 255) << 24) | (glow ? 0xdad2be : 0x8a8c94);
        double ax = anchor.x - camera.x;
        double ay = anchor.y + 0.18 - camera.y;
        double az = anchor.z - camera.z;
        for (int i = 0; i < segs; i++) {
            double a0 = i * Math.PI * 2.0 / segs;
            double a1 = (i + 1) * Math.PI * 2.0 / segs;
            double x0 = ax + Math.cos(a0) * r, z0 = az + Math.sin(a0) * r;
            double x1 = ax + Math.cos(a1) * r, z1 = az + Math.sin(a1) * r;
            TectonicRidgeRenderer.quad(trans, pose, x0, ay, z0, x1, ay, z1, x1, ay + 1.8, z1, x0, ay + 1.8, z0, col);
        }
    }

    private EncounterPhaseRenderer() {}
}
