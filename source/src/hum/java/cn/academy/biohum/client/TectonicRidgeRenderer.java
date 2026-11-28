package cn.academy.biohum.client;

import cn.academy.biohum.Payloads;
import cn.academy.biohum.PresentationConfig;
import cn.academy.biohum.TectonicRidgeField;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.Collection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Procedural opaque triangle-mesh renderer for High Priest's tectonic mountain ridge.
 * Samples the exact same TectonicRidgeField heightfield that drives server collision.
 * Writes depth and shades via analytical surface normals + geological strata bands so the
 * main peaks, branching spurs, saddle, dip slopes, and fault scarps read unmistakably
 * even with all glow, particles, and sky effects disabled.
 */
public final class TectonicRidgeRenderer {
    private static final RenderType SOLID_ROCK = RenderType.create(
            "biohum_tectonic_rock",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.TRIANGLES,
            131072,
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

    private static final RenderType DUST_PLUME = RenderType.create(
            "biohum_tectonic_dust",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.TRIANGLES,
            16384,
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

    // Directional sun & bounce vectors for crisp geological form readability
    private static final double SUN_X = 0.52, SUN_Y = 0.76, SUN_Z = 0.39;

    public static void renderAll(Collection<Payloads.DomainState> domains, PoseStack stack, Vec3 camera, float partial) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long gameTime = mc.level.getGameTime();
        var buffers = mc.renderBuffers().bufferSource();
        var pose = stack.last();

        for (var d : domains) {
            if (!"priest_ridge".equals(d.kind())) continue;
            Vec3 origin = Vec3.atBottomCenterOf(d.origin());
            double dist = camera.distanceTo(origin);
            if (dist > 118.0) continue;

            float age = (gameTime - d.started()) + partial;
            double progress;
            if (d.restoring()) {
                float rAge = (gameTime - d.restoreStarted()) + partial;
                progress = Mth.clamp(1.0 - rAge / 28.0, 0.0, 1.0);
            } else {
                progress = Mth.clamp(age / 44.0, 0.0, 1.0);
            }
            if (progress <= 0.02) continue;

            var field = new TectonicRidgeField(origin.x, origin.y, origin.z, d.dirX(), d.dirZ());

            // Adaptive LOD step: 0.5m near, 0.8m standard/mid, 1.4m far (preserves identical silhouette)
            var quality = PresentationConfig.quality();
            double step;
            if (dist > 64.0 || quality == PresentationConfig.Quality.LOW) step = 1.25;
            else if (dist > 34.0 || quality == PresentationConfig.Quality.STANDARD) step = 0.75;
            else step = 0.55;

            var rockBuf = buffers.getBuffer(SOLID_ROCK);
            renderHeightfieldMesh(rockBuf, pose, field, camera, progress, step);
            renderDetachedSlabs(rockBuf, pose, field, camera, progress);
            buffers.endBatch(SOLID_ROCK);

            // Subtle basal fracture dust ONLY when glow/aux FX is enabled (zero particles in grey-box mode)
            if (d.glowEnabled() && !d.restoring() && progress > 0.25 && quality != PresentationConfig.Quality.LOW) {
                var dustBuf = buffers.getBuffer(DUST_PLUME);
                renderFaultDust(dustBuf, pose, field, camera, progress, age);
                buffers.endBatch(DUST_PLUME);
            }
        }
    }

    private static void renderHeightfieldMesh(VertexConsumer v, PoseStack.Pose pose, TectonicRidgeField field,
                                              Vec3 camera, double progress, double step) {
        int sCount = (int) Math.ceil((TectonicRidgeField.LENGTH_MAX - TectonicRidgeField.LENGTH_MIN) / step);
        int lCount = (int) Math.ceil((2.0 * TectonicRidgeField.HALF_SPAN_X) / step);

        // Pre-sample grid once to share vertex positions, normals, and strata colors across triangles
        double[][] hx = new double[sCount + 1][lCount + 1];
        double[][] hy = new double[sCount + 1][lCount + 1];
        double[][] hz = new double[sCount + 1][lCount + 1];
        int[][] col = new int[sCount + 1][lCount + 1];
        boolean[][] active = new boolean[sCount + 1][lCount + 1];

        for (int i = 0; i <= sCount; i++) {
            double s = TectonicRidgeField.LENGTH_MIN + i * step;
            for (int j = 0; j <= lCount; j++) {
                double l = -TectonicRidgeField.HALF_SPAN_X + j * step;
                var sample = field.sampleLocal(s, l, progress);
                double wx = field.toWorldX(s, l) - camera.x;
                double wz = field.toWorldZ(s, l) - camera.z;
                // Slight +0.05 lift keeps sculpted strata mesh crisp above voxel collision blocks
                double wy = (field.originY() + sample.height() + (sample.height() > 0.04 ? 0.05 : -0.02)) - camera.y;
                hx[i][j] = wx;
                hy[i][j] = wy;
                hz[i][j] = wz;
                active[i][j] = sample.height() > 0.06;
                col[i][j] = shadeStrata(sample, s, l);
            }
        }

        for (int i = 0; i < sCount; i++) {
            for (int j = 0; j < lCount; j++) {
                if (!active[i][j] && !active[i + 1][j] && !active[i][j + 1] && !active[i + 1][j + 1]) continue;
                // Two triangles per grid cell
                tri(v, pose,
                        hx[i][j], hy[i][j], hz[i][j], col[i][j],
                        hx[i + 1][j], hy[i + 1][j], hz[i + 1][j], col[i + 1][j],
                        hx[i + 1][j + 1], hy[i + 1][j + 1], hz[i + 1][j + 1], col[i + 1][j + 1]);
                tri(v, pose,
                        hx[i][j], hy[i][j], hz[i][j], col[i][j],
                        hx[i + 1][j + 1], hy[i + 1][j + 1], hz[i + 1][j + 1], col[i + 1][j + 1],
                        hx[i][j + 1], hy[i][j + 1], hz[i][j + 1], col[i][j + 1]);
            }
        }
    }

    /**
     * Pure procedural geological strata shading (NO emissive glow):
     * - Sedimentary horizontal/tilted bedding bands (slate, tuff, basalt, compressed andesite, ochre seam)
     * - Directional sun diffuse + hemisphere sky ambient + downward-facing dark scarp shadow + basal AO
     */
    private static int shadeStrata(TectonicRidgeField.Sample s, double localS, double localL) {
        if (s.height() <= 0.02) return 0xff3b3e42;

        // Base geological albedo by strata band + tilted bedding modulation
        double tiltCoord = s.height() * 1.45 + localS * 0.14 - localL * 0.18;
        double bandWave = Math.sin(tiltCoord * 3.14159);
        double fineLayer = Math.sin(tiltCoord * 9.2 + Math.cos(localS * 0.6));

        float r, g, b;
        if (s.faultScarp()) {
            // Freshly sheared dark basalt / slate cliff face with crisp thin strata lines
            r = 0.24f + (float) (0.05 * bandWave);
            g = 0.25f + (float) (0.05 * bandWave);
            b = 0.28f + (float) (0.05 * bandWave);
        } else {
            switch (s.strataBand()) {
                case 0 -> { r = 0.34f; g = 0.34f; b = 0.36f; } // basal deepslate / talus
                case 1 -> { r = 0.48f; g = 0.46f; b = 0.42f; } // warm tuff / shale
                case 2 -> { r = 0.56f; g = 0.55f; b = 0.52f; } // compressed andesite
                default -> { r = 0.64f; g = 0.63f; b = 0.59f; } // exposed pale crest rock
            }
            // Subtle ochre/iron sedimentary vein
            if (bandWave > 0.68) {
                r += 0.07f;
                g += 0.04f;
                b -= 0.02f;
            }
            float layerMod = (float) (fineLayer * 0.045);
            r += layerMod;
            g += layerMod;
            b += layerMod;
        }

        // Analytical directional lighting + dark underside / scarp shadow + basal AO
        double ndotl = s.nx() * SUN_X + s.ny() * SUN_Y + s.nz() * SUN_Z;
        double sun = Mth.clamp(ndotl, 0.0, 1.0);
        double skyBounce = 0.32 + 0.24 * Mth.clamp(s.ny(), 0.0, 1.0);
        // Basal & saddle ambient occlusion so ground contact and ridge creases read sharply
        double ao = Mth.clamp(0.68 + 0.32 * Math.min(1.0, s.height() / 2.6), 0.55, 1.0);
        double fissureDark = 1.0 - 0.24 * s.fractureIntensity();
        double light = (skyBounce + 0.72 * sun) * ao * fissureDark;

        int ir = Mth.clamp((int) (r * light * 255.0), 18, 245);
        int ig = Mth.clamp((int) (g * light * 255.0), 18, 245);
        int ib = Mth.clamp((int) (b * light * 255.0), 20, 248);
        return (0xFF << 24) | (ir << 16) | (ig << 8) | ib;
    }

    private static void renderDetachedSlabs(VertexConsumer v, PoseStack.Pose pose, TectonicRidgeField field,
                                            Vec3 camera, double progress) {
        var slabs = field.debrisSlabs(progress);
        for (var slab : slabs) {
            if (slab.detachProgress() <= 0.01) continue;
            double wx = field.toWorldX(slab.localX(), slab.localZ()) - camera.x;
            double wy = field.originY() + slab.localY() - camera.y;
            double wz = field.toWorldZ(slab.localX(), slab.localZ()) - camera.z;
            drawShadedBox(v, pose, wx, wy, wz, slab.sizeX(), slab.sizeY(), slab.sizeZ(),
                    0xff6b6963, 0xff4c4b49, 0xff28292c);
        }
    }

    private static void renderFaultDust(VertexConsumer v, PoseStack.Pose pose, TectonicRidgeField field,
                                        Vec3 camera, double progress, float age) {
        // Low basal dust puffs hugging the freshly fractured footwall (keeps summit silhouette clean)
        for (int i = 0; i < 10; i++) {
            double s = -1.5 + i * 1.9;
            double mainL = 2.05 * Math.sin(0.24 * s) + 0.72 * Math.cos(0.11 * s);
            double side = (i % 2 == 0) ? -2.4 : 2.4;
            double cycle = ((age * 0.035 + i * 0.17) % 1.0);
            double wx = field.toWorldX(s, mainL + side) - camera.x;
            double wy = field.originY() + 0.35 + cycle * 1.35 - camera.y;
            double wz = field.toWorldZ(s, mainL + side) - camera.z;
            float alpha = (float) (Math.sin(cycle * Math.PI) * 0.28 * progress);
            int c = ((int) (alpha * 255) << 24) | 0x9b9589;
            double r = 0.55 + cycle * 0.75;
            tri(v, pose, wx - r, wy, wz, c, wx + r, wy, wz, c, wx, wy + r * 0.9, wz, c);
            tri(v, pose, wx, wy, wz - r, c, wx, wy, wz + r, c, wx, wy + r * 0.9, wz, c);
        }
    }

    static void drawShadedBox(VertexConsumer v, PoseStack.Pose pose,
                              double cx, double cy, double cz,
                              double hx, double hy, double hz,
                              int topCol, int sideCol, int bottomCol) {
        double x0 = cx - hx, x1 = cx + hx;
        double y0 = cy - hy, y1 = cy + hy;
        double z0 = cz - hz, z1 = cz + hz;
        // Top
        quad(v, pose, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, topCol);
        // Bottom (dark underside shadow)
        quad(v, pose, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, bottomCol);
        // 4 Sides
        quad(v, pose, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, sideCol);
        quad(v, pose, x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1, sideCol);
        quad(v, pose, x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1, sideCol);
        quad(v, pose, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, sideCol);
    }

    static void quad(VertexConsumer v, PoseStack.Pose pose,
                     double x0, double y0, double z0,
                     double x1, double y1, double z1,
                     double x2, double y2, double z2,
                     double x3, double y3, double z3, int color) {
        tri(v, pose, x0, y0, z0, color, x1, y1, z1, color, x2, y2, z2, color);
        tri(v, pose, x0, y0, z0, color, x2, y2, z2, color, x3, y3, z3, color);
    }

    static void tri(VertexConsumer v, PoseStack.Pose pose,
                    double x0, double y0, double z0, int c0,
                    double x1, double y1, double z1, int c1,
                    double x2, double y2, double z2, int c2) {
        v.addVertex(pose, (float) x0, (float) y0, (float) z0).setColor(c0);
        v.addVertex(pose, (float) x1, (float) y1, (float) z1).setColor(c1);
        v.addVertex(pose, (float) x2, (float) y2, (float) z2).setColor(c2);
    }

    private TectonicRidgeRenderer() {}
}
