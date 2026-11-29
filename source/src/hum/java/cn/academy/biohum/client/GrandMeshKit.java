package cn.academy.biohum.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Procedural 3D geometric sculpture toolkit for Grand VFX 6.0 (rc9 Cosmic & 8-Tier Remake).
 *
 * Provides analytical normal-shaded 3D meshes + BioCosmicShaders GLSL passes (with automatic Iris fallback):
 * - High-subdivision 3D celestial spheres & cosmic nebula domes (Black Moon, Inverted Styx, 28-Constellation Sky)
 * - Openwork carved Dragon Jade Discs & Qiankun Trigram Rings (replacing legacy drawShadedBox cubes)
 * - 28m Sculpted 5-Finger Colossal Buddha Mudra Palm & 6m Golden Sumeru Bell
 * - Multi-facet Sculpted Dragon Skulls (cranium, snout ridges, fangs, horns, articulated lower jaw)
 * - 5-Stage Volumetric Plasma Cannons (muzzle rings -> core rod -> GLSL plasma flow -> Mach cones -> ground furrow)
 * - 3D Voronoi Concept-Shatter Glass Polyhedra (for Imagine Breaker / World Rejecter / 50-50 Phase Refraction)
 */
public final class GrandMeshKit {

    /**
     * High-subdivision 3D Sculpted Celestial Sphere (used for Othinus's 36m Black Moon, Accelerator's 24m Plasma Sun,
     * Aradia's 14m Full Moon, and CRC's 24-facet Hyacinth Diamond).
     */
    public static void sculptedSphere(MultiBufferSource buffers, PoseStack.Pose pose,
                                      Vec3 centerCamRel, double radius, int latBands, int lonSegs,
                                      int baseRgb, int rimRgb, boolean cosmicAbyss, boolean goldRelief, float alpha) {
        if (radius <= 0.05 || alpha <= 0.01f) return;
        var solid = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);

        for (int i = 0; i < latBands; i++) {
            double v0 = (double) i / latBands;
            double v1 = (double) (i + 1) / latBands;
            double phi0 = (v0 - 0.5) * Math.PI;
            double phi1 = (v1 - 0.5) * Math.PI;
            double cp0 = Math.cos(phi0), sp0 = Math.sin(phi0);
            double cp1 = Math.cos(phi1), sp1 = Math.sin(phi1);

            for (int j = 0; j < lonSegs; j++) {
                double u0 = (double) j / lonSegs;
                double u1 = (double) (j + 1) / lonSegs;
                double th0 = u0 * 2.0 * Math.PI;
                double th1 = u1 * 2.0 * Math.PI;

                Vec3 n00 = new Vec3(cp0 * Math.cos(th0), sp0, cp0 * Math.sin(th0));
                Vec3 n10 = new Vec3(cp0 * Math.cos(th1), sp0, cp0 * Math.sin(th1));
                Vec3 n11 = new Vec3(cp1 * Math.cos(th1), sp1, cp1 * Math.sin(th1));
                Vec3 n01 = new Vec3(cp1 * Math.cos(th0), sp1, cp1 * Math.sin(th0));

                Vec3 p00 = centerCamRel.add(n00.scale(radius));
                Vec3 p10 = centerCamRel.add(n10.scale(radius));
                Vec3 p11 = centerCamRel.add(n11.scale(radius));
                Vec3 p01 = centerCamRel.add(n01.scale(radius));

                if (cosmicAbyss) {
                    BioCosmicShaders.quadCosmicPortal(buffers, pose, p00, p10, p11, p01,
                            (float) u0, (float) v0, (float) u1, (float) v1, baseRgb, rimRgb, alpha);
                } else if (goldRelief) {
                    BioCosmicShaders.quadCelestialGold(buffers, pose, p00, p10, p11, p01, n00,
                            (float) u0, (float) v0, (float) u1, (float) v1, baseRgb, rimRgb);
                } else {
                    int c0 = BioGrandMaterial.shadeAnalytical(n00.x, n00.y, n00.z, p00, baseRgb, rimRgb, 2.2, alpha);
                    int c1 = BioGrandMaterial.shadeAnalytical(n11.x, n11.y, n11.z, p11, baseRgb, rimRgb, 2.2, alpha);
                    quadGrad(solid, pose, p00, p10, p11, p01, c0, c1);
                }
            }
        }
    }

    /**
     * 3D Cosmic Sky Rift / Planetary Ring Torus Band driven by cosmic_abyss_portal or celestial_gold_relief.
     */
    public static void cosmicPlanetaryRing(MultiBufferSource buffers, PoseStack.Pose pose,
                                           Vec3 centerCamRel, Vec3 normal, double innerR, double outerR, double thickness,
                                           int segs, float spinRad, int primaryRgb, int accentRgb,
                                           boolean goldRelief, float alpha) {
        if (outerR <= innerR || alpha <= 0.01f) return;
        Vec3 n = normal.normalize();
        Vec3 e1 = orthoA(n);
        Vec3 e2 = n.cross(e1).normalize();

        for (int i = 0; i < segs; i++) {
            double u0 = (double) i / segs;
            double u1 = (double) (i + 1) / segs;
            double a0 = u0 * 2.0 * Math.PI + spinRad;
            double a1 = u1 * 2.0 * Math.PI + spinRad;
            Vec3 r0 = e1.scale(Math.cos(a0)).add(e2.scale(Math.sin(a0)));
            Vec3 r1 = e1.scale(Math.cos(a1)).add(e2.scale(Math.sin(a1)));

            Vec3 in0 = centerCamRel.add(r0.scale(innerR));
            Vec3 in1 = centerCamRel.add(r1.scale(innerR));
            Vec3 out1 = centerCamRel.add(r1.scale(outerR));
            Vec3 out0 = centerCamRel.add(r0.scale(outerR));
            Vec3 lift = n.scale(thickness * 0.5);

            if (goldRelief) {
                BioCosmicShaders.quadCelestialGold(buffers, pose,
                        in0.add(lift), in1.add(lift), out1.add(lift), out0.add(lift), n,
                        (float) (u0 * 6.0), 0f, (float) (u1 * 6.0), 1f, primaryRgb, accentRgb);
                // Outer beveled rim band
                BioCosmicShaders.quadCelestialGold(buffers, pose,
                        out0.subtract(lift), out1.subtract(lift), out1.add(lift), out0.add(lift), r0,
                        (float) (u0 * 6.0), 0f, (float) (u1 * 6.0), 1f, primaryRgb, accentRgb);
            } else {
                BioCosmicShaders.quadCosmicPortal(buffers, pose,
                        in0, in1, out1, out0, (float) u0, 0.1f, (float) u1, 0.9f, primaryRgb, accentRgb, alpha);
            }
        }
    }

    /**
     * 3D Openwork Carved Dragon Jade Disc ("镂空蟠龙玉璧") with octagonal outer jade ring, central aperture,
     * and 4 diagonal carved dragon bridge spokes—completely replacing any flat/box placeholder.
     */
    public static void openworkJadeDisc(MultiBufferSource buffers, PoseStack.Pose pose,
                                        Vec3 centerCamRel, Vec3 facing, double radius, float spinRad,
                                        int jadeRgb, int goldRimRgb) {
        Vec3 n = facing.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : facing.normalize();
        Vec3 e1 = orthoA(n);
        Vec3 e2 = n.cross(e1).normalize();
        cosmicPlanetaryRing(buffers, pose, centerCamRel, n, radius * 0.42, radius, radius * 0.16,
                16, spinRad, jadeRgb, goldRimRgb, true, 1.0f);
        cosmicPlanetaryRing(buffers, pose, centerCamRel, n, radius * 0.18, radius * 0.28, radius * 0.18,
                12, -spinRad, goldRimRgb, 0xffffff, true, 1.0f);
        var solid = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);
        int spokeCol = BioGrandMaterial.shadeAnalytical(n.x, n.y, n.z, centerCamRel, goldRimRgb, 0xffffff, 2.4, 1.0f);
        for (int k = 0; k < 4; k++) {
            double ang = spinRad + k * (Math.PI * 0.5);
            Vec3 dir = e1.scale(Math.cos(ang)).add(e2.scale(Math.sin(ang)));
            Vec3 perp = e1.scale(-Math.sin(ang)).add(e2.scale(Math.cos(ang))).scale(radius * 0.06);
            Vec3 a = centerCamRel.add(dir.scale(radius * 0.24));
            Vec3 b = centerCamRel.add(dir.scale(radius * 0.46));
            quad(solid, pose, a.subtract(perp), a.add(perp), b.add(perp), b.subtract(perp), spokeCol);
        }
    }

    /**
     * Colossal 3D Sculpted 5-Finger Buddha Mudra Palm + Wrist Lotus Cuff (used for High Priest's 28m Comet Mudra).
     */
    public static void sculptedBuddhaPalm(MultiBufferSource buffers, PoseStack.Pose pose,
                                          Vec3 palmCenterCamRel, Vec3 strikeDir, double palmScale,
                                          int bronzeGoldRgb, int highlightRgb) {
        Vec3 fwd = strikeDir.lengthSqr() < 1e-4 ? new Vec3(0, -1, 0) : strikeDir.normalize();
        Vec3 right = orthoA(fwd);
        Vec3 dorsal = fwd.cross(right).normalize();

        // Lotus wrist cuff ring behind palm
        cosmicPlanetaryRing(buffers, pose, palmCenterCamRel.subtract(fwd.scale(palmScale * 0.55)),
                fwd, palmScale * 0.36, palmScale * 0.62, palmScale * 0.18,
                16, 0f, bronzeGoldRgb, highlightRgb, true, 1.0f);

        // Sculpted hexagonal palm slab
        sculptedSphere(buffers, pose, palmCenterCamRel, palmScale * 0.48, 5, 10,
                bronzeGoldRgb, highlightRgb, false, true, 1.0f);

        // 5 3-jointed sculpted fingers extending along fwd + slight mudra curl
        for (int f = -2; f <= 2; f++) {
            double spread = f * 0.24;
            Vec3 fDir = fwd.add(right.scale(spread)).add(dorsal.scale(f == -2 ? 0.18 : -0.06)).normalize();
            Vec3 base = palmCenterCamRel.add(right.scale(f * palmScale * 0.19)).add(fwd.scale(palmScale * 0.32));
            Vec3 mid = base.add(fDir.scale(palmScale * 0.34));
            Vec3 tip = mid.add(fDir.add(dorsal.scale(-0.15)).normalize().scale(palmScale * 0.30));
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, java.util.List.of(base, mid, tip),
                    palmScale * 0.11, palmScale * 0.09, bronzeGoldRgb, 0x5c3811, highlightRgb, 1.0f);
        }
    }

    /**
     * Sculpted Multi-Facet 3D Dragon Skull (cranium, tapered snout, twin horns, and open lower fang jaw).
     */
    public static void sculptedDragonHead(MultiBufferSource buffers, PoseStack.Pose pose,
                                          Vec3 headBaseCamRel, Vec3 heading, Vec3 upVec, double scale,
                                          int scaleRgb, int hornRgb) {
        Vec3 fwd = heading.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : heading.normalize();
        Vec3 right = fwd.cross(upVec).lengthSqr() < 1e-4 ? orthoA(fwd) : fwd.cross(upVec).normalize();
        Vec3 up = right.cross(fwd).normalize();

        // Tapered cranium -> upper snout -> nasal crest
        Vec3 cranium = headBaseCamRel.add(up.scale(0.18 * scale));
        Vec3 snoutMid = cranium.add(fwd.scale(0.65 * scale)).add(up.scale(0.06 * scale));
        Vec3 snoutTip = snoutMid.add(fwd.scale(0.55 * scale)).subtract(up.scale(0.08 * scale));
        SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, java.util.List.of(cranium, snoutMid, snoutTip),
                0.42 * scale, 0.28 * scale, scaleRgb, 0x1a1d2b, hornRgb, 1.0f);

        // Articulated lower jaw angled open at 28 degrees
        Vec3 jawHinge = headBaseCamRel.subtract(up.scale(0.12 * scale));
        Vec3 jawTip = jawHinge.add(fwd.scale(0.96 * scale)).subtract(up.scale(0.38 * scale));
        SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, java.util.List.of(jawHinge, jawHinge.lerp(jawTip, 0.55), jawTip),
                0.30 * scale, 0.18 * scale, scaleRgb, 0x141622, hornRgb, 0.96f);

        // Twin swept-back dragon horns
        for (int s : new int[]{-1, 1}) {
            Vec3 hornRoot = cranium.add(right.scale(s * 0.24 * scale)).add(up.scale(0.14 * scale));
            Vec3 hornTip = hornRoot.subtract(fwd.scale(0.72 * scale)).add(right.scale(s * 0.36 * scale)).add(up.scale(0.52 * scale));
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, java.util.List.of(hornRoot, hornRoot.lerp(hornTip, 0.5), hornTip),
                    0.11 * scale, 0.09 * scale, hornRgb, scaleRgb, 0xffffff, 1.0f);
        }
    }

    /**
     * 3D Voronoi Concept-Shatter Shards + Gravitational Refraction Sphere (used for Touma Imagine Breaker,
     * Kamizato World Rejecter, and Othinus 50/50 Phase Refraction).
     */
    public static void voronoiConceptShatter(MultiBufferSource buffers, PoseStack.Pose pose,
                                             Vec3 centerCamRel, double radius, int shardCount,
                                             int refractionRgb, float t, float alpha) {
        voronoiConceptShatter(buffers, pose, centerCamRel, radius, shardCount, refractionRgb, t, alpha, false);
    }

    public static void voronoiConceptShatter(MultiBufferSource buffers, PoseStack.Pose pose,
                                             Vec3 centerCamRel, double radius, int shardCount,
                                             int refractionRgb, float t, float alpha, boolean conceptInverse) {
        if (alpha <= 0.01f) return;
        float vBias = conceptInverse ? 2.0f : 0.0f;
        double expandR = radius * (0.42 + 0.78 * Math.sqrt(Mth.clamp(t * 1.8, 0.0, 1.0)));
        // Outer refractive Voronoi shock shell
        int bands = 5, segs = 10;
        for (int i = 0; i < bands; i++) {
            double v0 = (double) i / bands, v1 = (double) (i + 1) / bands;
            double p0 = (v0 - 0.5) * Math.PI, p1 = (v1 - 0.5) * Math.PI;
            for (int j = 0; j < segs; j++) {
                if ((i + j) % 2 != 0) continue;
                double u0 = (double) j / segs, u1 = (double) (j + 1) / segs;
                double a0 = u0 * 2.0 * Math.PI + t * 1.4, a1 = u1 * 2.0 * Math.PI + t * 1.4;
                Vec3 q00 = centerCamRel.add(Math.cos(p0) * Math.cos(a0) * expandR, Math.sin(p0) * expandR, Math.cos(p0) * Math.sin(a0) * expandR);
                Vec3 q10 = centerCamRel.add(Math.cos(p0) * Math.cos(a1) * expandR, Math.sin(p0) * expandR, Math.cos(p0) * Math.sin(a1) * expandR);
                Vec3 q11 = centerCamRel.add(Math.cos(p1) * Math.cos(a1) * expandR, Math.sin(p1) * expandR, Math.cos(p1) * Math.sin(a1) * expandR);
                Vec3 q01 = centerCamRel.add(Math.cos(p1) * Math.cos(a0) * expandR, Math.sin(p1) * expandR, Math.cos(p1) * Math.sin(a0) * expandR);
                BioCosmicShaders.quadRefraction(buffers, pose, q00, q10, q11, q01,
                        (float) u0, (float) v0 + vBias, (float) u1, (float) v1 + vBias, refractionRgb, alpha * 0.88f);
            }
        }
        // Tumbling 3D polygonal glass shards flying outward
        for (int k = 0; k < shardCount; k++) {
            double az = k * 2.399963 + t * 2.1;
            double el = ((k % 5) - 2) * 0.32;
            Vec3 dir = new Vec3(Math.cos(el) * Math.cos(az), Math.sin(el), Math.cos(el) * Math.sin(az));
            Vec3 pos = centerCamRel.add(dir.scale(expandR * (0.65 + (k % 3) * 0.22)));
            Vec3 u = orthoA(dir).scale(0.28 * (1.0 - t * 0.45));
            Vec3 w = dir.cross(u).normalize().scale(0.22 * (1.0 - t * 0.45));
            BioCosmicShaders.quadRefraction(buffers, pose,
                    pos.subtract(u), pos.add(w), pos.add(u), pos.subtract(w),
                    0f, vBias, 1f, 1f + vBias, 0xffffff, alpha);
        }
    }

    /**
     * 3D Supersonic Mach Shockwave Cone / Frustum.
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

            Vec3 lip0 = apexCamRel.lerp(f0, 0.14);
            Vec3 lip1 = apexCamRel.lerp(f1, 0.14);
            int cLip = BioGrandMaterial.shadeAnalytical(radial0.x, radial0.y, radial0.z, n0, solidRimRgb, coreRgb, 2.0, 1.0f);
            quad(solid, pose, n0, n1, lip1, lip0, cLip);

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
     * 3D Multi-Sided Volumetric Energy Beam Tube with solid inner core rod, Dark-Sheath jacket,
     * volumetric_plasma_flow GLSL sheath, and helical coil splines.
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

                int colSolid = BioGrandMaterial.shadeAnalytical(r0.x, r0.y, r0.z, c0, solidRgb, coreRgb, 1.8, 1.0f);
                quad(solid, pose, c0.add(r0.scale(coreRadius)), c0.add(r1.scale(coreRadius)),
                        c1.add(r1.scale(coreRadius)), c1.add(r0.scale(coreRadius)), colSolid);

                int colSh0 = BioGrandMaterial.argb(sheathRgb, alpha * 0.58f, c0);
                int colSh1 = BioGrandMaterial.argb(sheathRgb, alpha * 0.58f, c1);
                quadGrad(sheath, pose, c0.add(r0.scale(jacketRadius)), c0.add(r1.scale(jacketRadius)),
                        c1.add(r1.scale(jacketRadius)), c1.add(r0.scale(jacketRadius)), colSh0, colSh1);

                double hr = coreRadius * 1.65;
                BioCosmicShaders.quadVolumetricPlasma(buffers, pose,
                        c0.add(r0.scale(hr)), c0.add(r1.scale(hr)),
                        c1.add(r1.scale(hr)), c1.add(r0.scale(hr)),
                        (float) (q0 * 3.0), (float) i / sides, (float) (q1 * 3.0), (float) (i + 1) / sides,
                        coreRgb, solidRgb, alpha * 0.90f);
            }
        }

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
     * 3D Geodesic / Intersecting Steel-Wire Spatial Cutting Lattice.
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
     * 3D Cross-Stigmata Canyon Slash Trench + Upturned Stone Shard Prisms.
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

        int slices = Math.max(6, Math.min(28, (int) (len * 0.85)));
        double activeLen = len * Mth.clamp(progress * 1.45, 0.08, 1.0);
        for (int i = 0; i < slices; i++) {
            double d0 = (i * activeLen) / slices;
            double d1 = ((i + 1) * activeLen) / slices;
            double env0 = Math.sin((d0 / Math.max(0.1, activeLen)) * Math.PI);
            double env1 = Math.sin((d1 / Math.max(0.1, activeLen)) * Math.PI);
            Vec3 p0 = startCamRel.add(fwd.scale(d0));
            Vec3 p1 = startCamRel.add(fwd.scale(d1));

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

            Vec3 crest0 = p0.add(up.scale(crestHeight * (0.45 + 0.85 * env0)));
            Vec3 crest1 = p1.add(up.scale(crestHeight * (0.45 + 0.85 * env1)));
            int cSheath = BioGrandMaterial.argb(sheathRgb, alpha * 0.72f, crest0);
            quad(sheath, pose, p0, p1, crest1, crest0, cSheath);
            Vec3 core0 = p0.add(up.scale(crestHeight * 0.72 * env0));
            Vec3 core1 = p1.add(up.scale(crestHeight * 0.72 * env1));
            BioCosmicShaders.quadVolumetricPlasma(buffers, pose, p0, p1, core1, core0,
                    (float) i / slices, 0f, (float) (i + 1) / slices, 1f, bladeCoreRgb, sheathRgb, alpha * 0.92f);
        }
    }

    /**
     * 3D Fractal Branching Lightning Spear / Arc Tree.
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
     * 3D Sanctuary / Classroom Ring & Floating Medical Cross / Route Chevron Prisms.
     */
    public static void sanctuaryRingAndChevrons(MultiBufferSource buffers, PoseStack.Pose pose,
                                                Vec3 centerCamRel, double radius, boolean medicalCrosses,
                                                Vec3 routeEndCamRel, float age, int solidRgb, int sheathRgb,
                                                int coreRgb, float alpha) {
        if (alpha <= 0.01f) return;
        var solid = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);
        var sheath = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        var hdr = BioGrandMaterial.glowEnabled() ? buffers.getBuffer(BioGrandMaterial.HDR_BRIGHT_CORE) : null;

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
            for (int k = 0; k < 6; k++) {
                double ang = k * (Math.PI / 3.0) + age * 0.08;
                double r = radius * 0.56;
                double bob = 0.65 + 0.22 * Math.sin(age * 0.18 + k);
                Vec3 c = centerCamRel.add(Math.cos(ang) * r, bob, Math.sin(ang) * r);
                draw3DCross(solid, pose, c, 0.24, 0.075, solidRgb, coreRgb);
            }
        }

        if (routeEndCamRel != null && routeEndCamRel.distanceToSqr(centerCamRel) > 1.0) {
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

    public static void quad(VertexConsumer v, PoseStack.Pose pose, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int col) {
        v.addVertex(pose, (float) a.x, (float) a.y, (float) a.z).setColor(col);
        v.addVertex(pose, (float) b.x, (float) b.y, (float) b.z).setColor(col);
        v.addVertex(pose, (float) c.x, (float) c.y, (float) c.z).setColor(col);

        v.addVertex(pose, (float) a.x, (float) a.y, (float) a.z).setColor(col);
        v.addVertex(pose, (float) c.x, (float) c.y, (float) c.z).setColor(col);
        v.addVertex(pose, (float) d.x, (float) d.y, (float) d.z).setColor(col);
    }

    public static void quadGrad(VertexConsumer v, PoseStack.Pose pose, Vec3 a, Vec3 b, Vec3 c, Vec3 d,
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
