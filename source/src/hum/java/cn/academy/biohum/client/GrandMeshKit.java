package cn.academy.biohum.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Procedural 3D geometric primitive toolkit for Grand VFX 5.0 (inspired by AAAParticles, Photon 2 Model Mode,
 * and Zoltraak Cinematic volumetric geometry).
 *
 * Every primitive emits true 3D closed/open triangle meshes with analytical surface normals and Iris-safe
 * opaque cores, avoiding flat 2D cookie-cutter magic-circle billboards.
 */
public final class GrandMeshKit {

    /**
     * 3D Supersonic Mach Shockwave Cone / Frustum (used for Mikoto's 80m Railgun Mach sheath & Saten's air-burst).
     */
    public static void machShockCone(MultiBufferSource buffers, PoseStack.Pose pose,
                                     Vec3 apexCamRel, Vec3 axis, double length, double rNear, double rFar,
                                     int segments, int solidRimRgb, int sheathRgb, int coreRgb, float alpha) {
        if (alpha <= 0.01f || length <= 0.02) return;
        Vec3 fwd = axis.normalize();
        Vec3 u = orthoA(fwd);
        Vec3 w = fwd.cross(u).normalize();
        Vec3 baseCenter = apexCamRel.add(fwd.scale(length));

        var solid = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);
        var sheath = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        var core = BioGrandMaterial.glowEnabled() ? buffers.getBuffer(BioGrandMaterial.HDR_BRIGHT_CORE) : null;

        for (int i = 0; i < segments; i++) {
            double a0 = (i * 2.0 * Math.PI) / segments;
            double a1 = ((i + 1) * 2.0 * Math.PI) / segments;
            Vec3 radial0 = u.scale(Math.cos(a0)).add(w.scale(Math.sin(a0)));
            Vec3 radial1 = u.scale(Math.cos(a1)).add(w.scale(Math.sin(a1)));

            Vec3 n0 = apexCamRel.add(radial0.scale(rNear));
            Vec3 n1 = apexCamRel.add(radial1.scale(rNear));
            Vec3 f0 = baseCenter.add(radial0.scale(rFar));
            Vec3 f1 = baseCenter.add(radial1.scale(rFar));

            // Solid leading compression ring lip (always visible in glow-off / Iris)
            Vec3 lip0 = apexCamRel.lerp(f0, 0.14);
            Vec3 lip1 = apexCamRel.lerp(f1, 0.14);
            int cLip = BioGrandMaterial.shadeAnalytical(radial0.x, radial0.y, radial0.z, n0, solidRimRgb, coreRgb, 2.0, 1.0f);
            quad(solid, pose, n0, n1, lip1, lip0, cLip);

            // Translucent shockwave cone sheath with gradient fade toward trailing edge
            int cFront = BioGrandMaterial.argb(sheathRgb, alpha * 0.72f, n0);
            int cBack = BioGrandMaterial.argb(sheathRgb, alpha * 0.08f, f0);
            quadGrad(sheath, pose, n0, n1, f1, f0, cFront, cBack);

            if (core != null) {
                int cCoreFront = BioGrandMaterial.argb(coreRgb, alpha * 0.85f, n0);
                int cCoreBack = BioGrandMaterial.argb(coreRgb, 0.0f, f0);
                Vec3 mid0 = n0.lerp(f0, 0.52), mid1 = n1.lerp(f1, 0.52);
                quadGrad(core, pose, n0, n1, mid1, mid0, cCoreFront, cCoreBack);
            }
        }
    }

    /**
     * 3D Multi-Sided Prismatic Energy Beam Tube with solid inner tungsten/plasma rod, Dark-Sheath plasma jacket,
     * and helical electromagnetic coil ribbons.
     */
    public static void prismaticBeamTube(MultiBufferSource buffers, PoseStack.Pose pose,
                                         Vec3 fromCamRel, Vec3 toCamRel, double coreRadius, double jacketRadius,
                                         int sides, int solidRgb, int sheathRgb, int coreRgb, float phase, float alpha) {
        Vec3 delta = toCamRel.subtract(fromCamRel);
        double len = delta.length();
        if (len < 0.05 || alpha <= 0.01f) return;
        Vec3 fwd = delta.scale(1.0 / len);
        Vec3 u = orthoA(fwd);
        Vec3 w = fwd.cross(u).normalize();

        var solid = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);
        var sheath = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        var hdr = BioGrandMaterial.glowEnabled() ? buffers.getBuffer(BioGrandMaterial.HDR_BRIGHT_CORE) : null;

        int spanSlices = Math.max(1, Math.min(24, (int) Math.ceil(len / 4.0)));
        for (int s = 0; s < spanSlices; s++) {
            double q0 = (double) s / spanSlices;
            double q1 = (double) (s + 1) / spanSlices;
            Vec3 c0 = fromCamRel.lerp(toCamRel, q0);
            Vec3 c1 = fromCamRel.lerp(toCamRel, q1);
            for (int i = 0; i < sides; i++) {
                double a0 = (i * 2.0 * Math.PI) / sides;
                double a1 = ((i + 1) * 2.0 * Math.PI) / sides;
                Vec3 r0 = u.scale(Math.cos(a0)).add(w.scale(Math.sin(a0)));
                Vec3 r1 = u.scale(Math.cos(a1)).add(w.scale(Math.sin(a1)));

                // 1. Solid inner metallic/plasma core rod
                int colSolid = BioGrandMaterial.shadeAnalytical(r0.x, r0.y, r0.z, c0, solidRgb, coreRgb, 1.8, 1.0f);
                quad(solid, pose, c0.add(r0.scale(coreRadius)), c0.add(r1.scale(coreRadius)),
                        c1.add(r1.scale(coreRadius)), c1.add(r0.scale(coreRadius)), colSolid);

                // 2. Dark-Sheath plasma jacket
                int colSh0 = BioGrandMaterial.argb(sheathRgb, alpha * 0.58f, c0);
                int colSh1 = BioGrandMaterial.argb(sheathRgb, alpha * 0.58f, c1);
                quadGrad(sheath, pose, c0.add(r0.scale(jacketRadius)), c0.add(r1.scale(jacketRadius)),
                        c1.add(r1.scale(jacketRadius)), c1.add(r0.scale(jacketRadius)), colSh0, colSh1);

                // 3. HDR overbright inner filament
                if (hdr != null) {
                    double hr = coreRadius * 1.55;
                    int colHdr0 = BioGrandMaterial.argb(coreRgb, alpha * 0.90f, c0);
                    int colHdr1 = BioGrandMaterial.argb(coreRgb, alpha * 0.90f, c1);
                    quadGrad(hdr, pose, c0.add(r0.scale(hr)), c0.add(r1.scale(hr)),
                            c1.add(r1.scale(hr)), c1.add(r0.scale(hr)), colHdr0, colHdr1);
                }
            }
        }

        // Helical 3D rail coil spline around the beam
        int coilPts = Math.max(8, Math.min(44, (int) (len * 1.4)));
        for (int strand = 0; strand < 2; strand++) {
            var pts = new ArrayList<Vec3>(coilPts + 1);
            double offset = strand * Math.PI;
            for (int i = 0; i <= coilPts; i++) {
                double q = (double) i / coilPts;
                double ang = q * len * 0.85 - phase * 6.0 + offset;
                double rad = jacketRadius * (1.15 + 0.25 * Math.sin(q * Math.PI));
                Vec3 p = fromCamRel.lerp(toCamRel, q)
                        .add(u.scale(Math.cos(ang) * rad))
                        .add(w.scale(Math.sin(ang) * rad));
                pts.add(p);
            }
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, pts, jacketRadius * 0.22, jacketRadius * 0.12,
                    solidRgb, sheathRgb, coreRgb, alpha * 0.82f);
        }
    }

    /**
     * 3D Geodesic / Intersecting Steel-Wire Spatial Cutting Lattice (used for Kanzaki's 64m Seven Flash & Nana Wire Dome).
     */
    public static void wireCageDome(MultiBufferSource buffers, PoseStack.Pose pose,
                                    Vec3 centerCamRel, double radius, int greatCircles, float spinPhase,
                                    int steelRgb, int glintRgb, float alpha) {
        if (radius <= 0.2 || alpha <= 0.01f) return;
        var solid = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);
        var hdr = BioGrandMaterial.glowEnabled() ? buffers.getBuffer(BioGrandMaterial.HDR_BRIGHT_CORE) : null;
        double wireHalf = Math.clamp(radius * 0.0085, 0.018, 0.055);

        for (int c = 0; c < greatCircles; c++) {
            double tilt = 0.32 + (c * 1.18) % 1.35;
            double yaw = (c * 2.399963) + spinPhase * (c % 2 == 0 ? 0.35 : -0.28);
            Vec3 normal = new Vec3(Math.sin(tilt) * Math.cos(yaw), Math.cos(tilt), Math.sin(tilt) * Math.sin(yaw)).normalize();
            Vec3 e1 = orthoA(normal);
            Vec3 e2 = normal.cross(e1).normalize();

            int segs = 24;
            for (int i = 0; i < segs; i++) {
                double a0 = (i * Math.PI) / (segs * 0.5);
                double a1 = ((i + 1) * Math.PI) / (segs * 0.5);
                Vec3 p0 = centerCamRel.add(e1.scale(Math.cos(a0) * radius)).add(e2.scale(Math.sin(a0) * radius));
                Vec3 p1 = centerCamRel.add(e1.scale(Math.cos(a1) * radius)).add(e2.scale(Math.sin(a1) * radius));
                if (p0.y < centerCamRel.y - radius * 0.18 && p1.y < centerCamRel.y - radius * 0.18) continue;

                Vec3 off = normal.scale(wireHalf);
                int col = BioGrandMaterial.shadeAnalytical(normal.x, normal.y, normal.z, p0, steelRgb, glintRgb, 2.6, 1.0f);
                quad(solid, pose, p0.subtract(off), p0.add(off), p1.add(off), p1.subtract(off), col);
                if (hdr != null && (i + c) % 3 == 0) {
                    int cGlint = BioGrandMaterial.argb(glintRgb, alpha * 0.78f, p0);
                    quad(hdr, pose, p0.subtract(off.scale(1.4)), p0.add(off.scale(1.4)),
                            p1.add(off.scale(1.4)), p1.subtract(off.scale(1.4)), cGlint);
                }
            }
        }
    }

    /**
     * 3D Cross-Stigmata Canyon Slash Trench + Upturned Stone Shard Prisms (used for Kanzaki's 36m Yuisen).
     */
    public static void canyonSlashTrench(MultiBufferSource buffers, PoseStack.Pose pose,
                                         Vec3 startCamRel, Vec3 endCamRel, double trenchHalfWidth, double crestHeight,
                                         int rockRgb, int sheathRgb, int bladeCoreRgb, float progress, float alpha) {
        Vec3 delta = endCamRel.subtract(startCamRel);
        double len = delta.length();
        if (len < 0.4 || alpha <= 0.01f) return;
        Vec3 fwd = delta.scale(1.0 / len);
        Vec3 side = new Vec3(-fwd.z, 0, fwd.x);
        if (side.lengthSqr() < 1e-4) side = new Vec3(1, 0, 0);
        else side = side.normalize();
        Vec3 up = new Vec3(0, 1, 0);

        var solid = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);
        var sheath = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        var hdr = BioGrandMaterial.glowEnabled() ? buffers.getBuffer(BioGrandMaterial.HDR_BRIGHT_CORE) : null;

        int slices = Math.max(6, Math.min(28, (int) (len * 0.85)));
        double activeLen = len * Mth.clamp(progress * 1.45, 0.08, 1.0);
        for (int i = 0; i < slices; i++) {
            double d0 = (i * activeLen) / slices;
            double d1 = ((i + 1) * activeLen) / slices;
            double env0 = Math.sin((d0 / Math.max(0.1, activeLen)) * Math.PI);
            double env1 = Math.sin((d1 / Math.max(0.1, activeLen)) * Math.PI);
            Vec3 p0 = startCamRel.add(fwd.scale(d0));
            Vec3 p1 = startCamRel.add(fwd.scale(d1));

            // Upturned V-berm rock shoulders on both sides of the cleaved ground groove
            for (int sign : new int[]{-1, 1}) {
                Vec3 inner0 = p0.add(side.scale(sign * trenchHalfWidth * 0.25));
                Vec3 ridge0 = p0.add(side.scale(sign * trenchHalfWidth)).add(up.scale(crestHeight * 0.42 * env0));
                Vec3 outer0 = p0.add(side.scale(sign * trenchHalfWidth * 1.65));

                Vec3 inner1 = p1.add(side.scale(sign * trenchHalfWidth * 0.25));
                Vec3 ridge1 = p1.add(side.scale(sign * trenchHalfWidth)).add(up.scale(crestHeight * 0.42 * env1));
                Vec3 outer1 = p1.add(side.scale(sign * trenchHalfWidth * 1.65));

                int cIn = BioGrandMaterial.shadeAnalytical(-sign * side.x, 0.55, -sign * side.z, ridge0, 0x2c3038, bladeCoreRgb, 2.0, 1.0f);
                int cOut = BioGrandMaterial.shadeAnalytical(sign * side.x, 0.78, sign * side.z, ridge0, rockRgb, sheathRgb, 1.6, 1.0f);
                quad(solid, pose, inner0, ridge0, ridge1, inner1, cIn);
                quad(solid, pose, ridge0, outer0, outer1, ridge1, cOut);
            }

            // Vertical Saint sword-pressure wave fin rising out of the trench
            Vec3 crest0 = p0.add(up.scale(crestHeight * (0.45 + 0.85 * env0)));
            Vec3 crest1 = p1.add(up.scale(crestHeight * (0.45 + 0.85 * env1)));
            int cSheath = BioGrandMaterial.argb(sheathRgb, alpha * 0.72f, crest0);
            quad(sheath, pose, p0, p1, crest1, crest0, cSheath);
            if (hdr != null) {
                Vec3 core0 = p0.add(up.scale(crestHeight * 0.72 * env0));
                Vec3 core1 = p1.add(up.scale(crestHeight * 0.72 * env1));
                quad(hdr, pose, p0, p1, core1, core0, BioGrandMaterial.argb(bladeCoreRgb, alpha * 0.92f, core0));
            }
        }
    }

    /**
     * 3D Fractal Branching Lightning Spear / Arc Tree (used for Mikoto's 38m Electric Shock & Railgun discharge).
     */
    public static void fractalLightningTree(MultiBufferSource buffers, PoseStack.Pose pose,
                                            Vec3 fromCamRel, Vec3 toCamRel, double jitterAmp, int seed,
                                            int solidRgb, int sheathRgb, int coreRgb, float stepTime, float alpha) {
        Vec3 delta = toCamRel.subtract(fromCamRel);
        double len = delta.length();
        if (len < 0.2 || alpha <= 0.01f) return;
        Vec3 fwd = delta.scale(1.0 / len);
        Vec3 u = orthoA(fwd);
        Vec3 w = fwd.cross(u).normalize();

        int nodes = Math.max(6, Math.min(26, (int) (len * 1.1)));
        var trunk = new ArrayList<Vec3>(nodes + 1);
        for (int i = 0; i <= nodes; i++) {
            double q = (double) i / nodes;
            double env = Math.sin(q * Math.PI);
            double h1 = Math.sin(i * 7.13 + seed * 0.37 + stepTime * 2.9);
            double h2 = Math.cos(i * 5.71 - seed * 0.53 - stepTime * 2.3);
            Vec3 pt = fromCamRel.lerp(toCamRel, q)
                    .add(u.scale(h1 * jitterAmp * env))
                    .add(w.scale(h2 * jitterAmp * 0.85 * env));
            trunk.add(pt);

            // Spawn 3D secondary forks at 1/3 and 2/3 stations
            if ((i == nodes / 3 || i == (nodes * 2) / 3) && len > 4.0) {
                var fork = new ArrayList<Vec3>(5);
                fork.add(pt);
                Vec3 forkDir = fwd.add(u.scale(h2 * 0.65)).add(w.scale(-h1 * 0.55)).normalize();
                double forkLen = Math.min(5.5, len * 0.26);
                for (int f = 1; f <= 4; f++) {
                    double fq = f / 4.0;
                    fork.add(pt.add(forkDir.scale(forkLen * fq))
                            .add(u.scale(Math.sin(f * 4.3 + stepTime) * jitterAmp * 0.45)));
                }
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, fork, 0.09, 0.05,
                        solidRgb, sheathRgb, coreRgb, alpha * 0.78f);
            }
        }
        SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, trunk, 0.16, 0.09,
                solidRgb, sheathRgb, coreRgb, alpha);
    }

    /**
     * 3D Sanctuary / Classroom Ring & Floating Medical Cross / Route Chevron Prisms
     * (used for Komoe's 28m First-Aid & Heuristic Lesson, and Saten's 28m Escape Corridor).
     */
    public static void sanctuaryRingAndChevrons(MultiBufferSource buffers, PoseStack.Pose pose,
                                                Vec3 centerCamRel, double radius, boolean medicalCrosses,
                                                Vec3 routeEndCamRel, float age, int solidRgb, int sheathRgb,
                                                int coreRgb, float alpha) {
        if (alpha <= 0.01f) return;
        var solid = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);
        var sheath = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        var hdr = BioGrandMaterial.glowEnabled() ? buffers.getBuffer(BioGrandMaterial.HDR_BRIGHT_CORE) : null;

        // 3D stepped octagonal/24-gon perimeter curb & translucent sanctuary wall
        int segs = 28;
        double wallH = Math.min(1.65, 0.55 + radius * 0.045);
        for (int i = 0; i < segs; i++) {
            double a0 = (i * 2.0 * Math.PI) / segs + age * 0.03;
            double a1 = ((i + 1) * 2.0 * Math.PI) / segs + age * 0.03;
            Vec3 p0 = centerCamRel.add(Math.cos(a0) * radius, 0.06, Math.sin(a0) * radius);
            Vec3 p1 = centerCamRel.add(Math.cos(a1) * radius, 0.06, Math.sin(a1) * radius);

            if (i % 2 == 0) {
                int cRim = BioGrandMaterial.shadeAnalytical(Math.cos(a0), 0.65, Math.sin(a0), p0, solidRgb, coreRgb, 1.8, 1.0f);
                quad(solid, pose, p0, p1, p1.add(0, 0.14, 0), p0.add(0, 0.14, 0), cRim);
            }
            int cBot = BioGrandMaterial.argb(sheathRgb, alpha * 0.52f, p0);
            int cTop = BioGrandMaterial.argb(sheathRgb, 0.0f, p0.add(0, wallH, 0));
            quadGrad(sheath, pose, p0, p1, p1.add(0, wallH, 0), p0.add(0, wallH, 0), cBot, cTop);
            if (hdr != null && i % 3 == 0) {
                quad(hdr, pose, p0.add(0, 0.18, 0), p1.add(0, 0.18, 0),
                        p1.add(0, 0.28, 0), p0.add(0, 0.28, 0), BioGrandMaterial.argb(coreRgb, alpha * 0.80f, p0));
            }
        }

        if (medicalCrosses) {
            // 6 floating 3D emerald first-aid cross prisms orbiting inside the sanctuary
            for (int k = 0; k < 6; k++) {
                double ang = k * (Math.PI / 3.0) + age * 0.08;
                double r = radius * 0.56;
                double bob = 0.65 + 0.22 * Math.sin(age * 0.18 + k);
                Vec3 c = centerCamRel.add(Math.cos(ang) * r, bob, Math.sin(ang) * r);
                draw3DCross(solid, pose, c, 0.24, 0.075, solidRgb, coreRgb);
            }
        }

        if (routeEndCamRel != null && routeEndCamRel.distanceToSqr(centerCamRel) > 1.0) {
            // 3D directional escape chevrons marching along Saten's 28m safe route
            Vec3 delta = routeEndCamRel.subtract(centerCamRel);
            double dist = delta.length();
            Vec3 fwd = delta.scale(1.0 / dist);
            Vec3 side = new Vec3(-fwd.z, 0, fwd.x);
            if (side.lengthSqr() < 1e-4) side = new Vec3(1, 0, 0);
            else side = side.normalize();
            int count = Math.max(3, Math.min(14, (int) (dist / 1.9)));
            for (int i = 0; i < count; i++) {
                double q = ((i + (age * 0.12) % 1.0) / count);
                if (q > 1.0) continue;
                Vec3 tip = centerCamRel.lerp(routeEndCamRel, q).add(0, 0.22, 0);
                Vec3 leftWing = tip.subtract(fwd.scale(0.55)).subtract(side.scale(0.52));
                Vec3 rightWing = tip.subtract(fwd.scale(0.55)).add(side.scale(0.52));
                int col = BioGrandMaterial.shadeAnalytical(0, 1, 0, tip, solidRgb, coreRgb, 1.6, 1.0f);
                quad(solid, pose, leftWing, tip, tip.add(0, 0.10, 0), leftWing.add(0, 0.10, 0), col);
                quad(solid, pose, tip, rightWing, rightWing.add(0, 0.10, 0), tip.add(0, 0.10, 0), col);
                if (hdr != null) {
                    int cGlow = BioGrandMaterial.argb(coreRgb, alpha * 0.85f, tip);
                    quad(hdr, pose, leftWing.add(0, 0.11, 0), tip.add(0, 0.11, 0),
                            rightWing.add(0, 0.11, 0), tip.subtract(fwd.scale(0.22)).add(0, 0.11, 0), cGlow);
                }
            }
        }
    }

    private static void draw3DCross(VertexConsumer solid, PoseStack.Pose pose, Vec3 c, double arm, double thick,
                                    int baseRgb, int rimRgb) {
        int top = BioGrandMaterial.shadeAnalytical(0, 1, 0, c, baseRgb, rimRgb, 1.8, 1.0f);
        int side = BioGrandMaterial.shadeAnalytical(1, 0.3, 0, c, baseRgb, rimRgb, 1.8, 1.0f);
        int bot = BioGrandMaterial.shadeAnalytical(0, -1, 0, c, baseRgb, rimRgb, 1.8, 1.0f);
        TectonicRidgeRenderer.drawShadedBox(solid, pose, c.x, c.y, c.z, arm, thick, thick, top, side, bot);
        TectonicRidgeRenderer.drawShadedBox(solid, pose, c.x, c.y, c.z, thick, arm, thick, top, side, bot);
    }

    public static Vec3 orthoA(Vec3 v) {
        Vec3 c = Math.abs(v.y) < 0.85 ? v.cross(new Vec3(0, 1, 0)) : v.cross(new Vec3(1, 0, 0));
        return c.normalize();
    }

    private static void quad(VertexConsumer v, PoseStack.Pose pose, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int col) {
        v.addVertex(pose, (float) a.x, (float) a.y, (float) a.z).setColor(col);
        v.addVertex(pose, (float) b.x, (float) b.y, (float) b.z).setColor(col);
        v.addVertex(pose, (float) c.x, (float) c.y, (float) c.z).setColor(col);

        v.addVertex(pose, (float) a.x, (float) a.y, (float) a.z).setColor(col);
        v.addVertex(pose, (float) c.x, (float) c.y, (float) c.z).setColor(col);
        v.addVertex(pose, (float) d.x, (float) d.y, (float) d.z).setColor(col);
    }

    private static void quadGrad(VertexConsumer v, PoseStack.Pose pose, Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                                 int colAB, int colCD) {
        v.addVertex(pose, (float) a.x, (float) a.y, (float) a.z).setColor(colAB);
        v.addVertex(pose, (float) b.x, (float) b.y, (float) b.z).setColor(colAB);
        v.addVertex(pose, (float) c.x, (float) c.y, (float) c.z).setColor(colCD);

        v.addVertex(pose, (float) a.x, (float) a.y, (float) a.z).setColor(colAB);
        v.addVertex(pose, (float) c.x, (float) c.y, (float) c.z).setColor(colCD);
        v.addVertex(pose, (float) d.x, (float) d.y, (float) d.z).setColor(colCD);
    }

    private GrandMeshKit() {}
}
