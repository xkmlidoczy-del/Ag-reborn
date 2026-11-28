package cn.academy.biohum.client;

import cn.academy.biohum.Payloads;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Grand VFX 5.0 choreography renderer for the P3 four cross-tier prototype characters:
 * 1. Komoe Tsukuyomi (T0): 28m emerald sanctuary dome + 3D medical crosses + golden-chalk heuristic rings
 * 2. Ruiko Saten (T0): 28m directional chevron evacuation corridor + 150-deg 3D aluminum bat home-run arc & air-burst
 * 3. Mikoto Misaka (T3/T4): 80m 3-layer prismatic Railgun with 7 supersonic Mach cones, 38m fractal lightning spear,
 *    and 22m 130-deg magnetized iron-sand whip sweep
 * 4. Kaori Kanzaki (T4 Saint): 64m taut steel-wire spatial lattice, 18m anti-air geodesic wire dome,
 *    36m Yuisen cross-stigmata canyon slash trench, and Saint supersonic sprint slipstream
 */
public final class PrototypeGrandFx {

    public static boolean draw(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                               Vec3 from, Vec3 to, float t, float alpha) {
        return switch (cue.skill()) {
            case "komoe_first_aid", "komoe_lesson", "komoe_chalk_guard" -> drawKomoe(cue, buffers, pose, from, to, t, alpha);
            case "saten_route", "bat_home_run_deflect" -> drawSaten(cue, buffers, pose, from, to, t, alpha);
            case "railgun", "electric_shock", "iron_sand_whip_sweep" -> drawMikoto(cue, buffers, pose, from, to, t, alpha);
            case "seven_flash", "nana_wire_dome", "yuisen", "saint_intercept" -> drawKanzaki(cue, buffers, pose, from, to, t, alpha);
            default -> false;
        };
    }

    private static boolean drawKomoe(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                     Vec3 from, Vec3 to, float t, float alpha) {
        float age = BioGrandMaterial.stepFrame(t * 28.0f, 15.0f);
        boolean firstAid = cue.skill().equals("komoe_first_aid");
        boolean guard = cue.skill().equals("komoe_chalk_guard");
        double rad = Math.max(4.5, cue.size() * (0.45 + 0.55 * Math.sqrt(Mth.clamp(t * 2.2, 0.0, 1.0))));

        if (cue.cue() == Payloads.Cue.FIELD || cue.cue() == Payloads.Cue.IMPACT || cue.cue() == Payloads.Cue.RELEASE) {
            int solid = firstAid ? 0x2ebf7e : (guard ? 0x4cd6a0 : 0xd9a84e);
            int sheath = firstAid ? 0x165b3f : (guard ? 0x1d6b52 : 0x5c4318);
            int core = firstAid ? 0xb5ffdd : (guard ? 0xd8fff0 : 0xfff0b8);
            GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, to, rad, firstAid || guard, null,
                    age, solid, sheath, core, alpha);
            if (!firstAid) {
                // Inner heuristic chalkboard concentric ring
                GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, to.add(0, 0.25, 0), rad * 0.58, false, null,
                        -age * 1.3f, 0xe8b954, 0x4a3b18, 0xfff6cf, alpha * 0.85f);
            }
            return true;
        }
        return false;
    }

    private static boolean drawSaten(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                     Vec3 from, Vec3 to, float t, float alpha) {
        float age = BioGrandMaterial.stepFrame(t * 24.0f, 15.0f);
        if (cue.skill().equals("saten_route")) {
            if (cue.cue() == Payloads.Cue.MOVE || cue.cue() == Payloads.Cue.FIELD || cue.cue() == Payloads.Cue.RELEASE) {
                GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, from, 2.8, false, to,
                        age, 0x3ec8e8, 0x174d63, 0xc9f8ff, alpha);
                return true;
            }
            return false;
        }

        // bat_home_run_deflect: 150-degree 3D diamond-section metallic bat swing + forward air-burst cone
        Vec3 delta = to.subtract(from);
        Vec3 fwd = delta.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : delta.multiply(1, 0, 1).normalize();
        if (fwd.lengthSqr() < 1e-4) fwd = new Vec3(0, 0, 1);
        Vec3 side = new Vec3(-fwd.z, 0, fwd.x).normalize();
        Vec3 up = new Vec3(0, 1, 0);

        if (cue.cue() == Payloads.Cue.RELEASE || cue.cue() == Payloads.Cue.BEAM || cue.cue() == Payloads.Cue.PARRY) {
            double swingRadius = 2.65 + t * 0.85;
            double aStart = -1.35 + t * 0.45;
            double aEnd = 1.35 + t * 0.55;
            var arcPts = SplineRibbonMesh.buildSwingArc(from.add(0, 0.15, 0), fwd, side, up, swingRadius, aStart, aEnd, 9);
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, arcPts, 0.42 * (1.0 - t * 0.45), 0.14,
                    0xcfdbe6, 0x2f5373, 0xeaffff, alpha);
            GrandMeshKit.machShockCone(buffers, pose, from.add(fwd.scale(0.8)), fwd,
                    3.8 + t * 2.6, 0.38, 1.85 + t * 1.1, 16,
                    0xd7e6f5, 0x2b587a, 0xd9fbff, alpha * 0.82f);
            return true;
        }
        if (cue.cue() == Payloads.Cue.IMPACT || cue.cue() == Payloads.Cue.REFLECT) {
            GrandMeshKit.machShockCone(buffers, pose, from, to.subtract(from).lengthSqr() < 1e-4 ? fwd : to.subtract(from).normalize(),
                    2.4 + t * 3.2, 0.22, 1.45 + t * 0.9, 14,
                    0xffe299, 0x6e4715, 0xffffe0, alpha);
            return true;
        }
        return false;
    }

    private static boolean drawMikoto(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                      Vec3 from, Vec3 to, float t, float alpha) {
        float stepT = BioGrandMaterial.stepFrame(t * 20.0f, 15.0f) / 20.0f;
        if (cue.skill().equals("railgun")) {
            switch (cue.cue()) {
                case BEAM -> {
                    double dist = from.distanceTo(to);
                    if (dist < 0.1) return true;
                    Vec3 dir = to.subtract(from).scale(1.0 / dist);
                    float expand = Math.min(1.0f, t * 7.5f);
                    Vec3 tip = from.lerp(to, expand);

                    // 1. 3-Layer 80m Prismatic Railgun Tube + Helical Lorentz Coils
                    double coreR = 0.14 * (1.0 - 0.45 * t);
                    double jacketR = 0.48 * (1.0 - 0.38 * t);
                    GrandMeshKit.prismaticBeamTube(buffers, pose, from, tip, coreR, jacketR, 10,
                            0xffb347, 0x8f3908, 0xfff8dc, stepT, alpha);

                    // 2. Cascading 3D Supersonic Mach Shockwave Cones along the 80m corridor
                    int coneCount = Math.min(8, Math.max(3, (int) (dist / 9.5)));
                    for (int i = 0; i < coneCount; i++) {
                        double station = 1.2 + i * (Math.min(dist * expand, 68.0) / coneCount) + t * 3.6;
                        if (station >= dist * expand) break;
                        Vec3 apex = from.add(dir.scale(station));
                        double rNear = 0.28 + i * 0.04;
                        double rFar = 1.35 + i * 0.18 + t * 0.95;
                        GrandMeshKit.machShockCone(buffers, pose, apex, dir.scale(-1.0),
                                2.2 + i * 0.25, rNear, rFar, 18,
                                0xffc875, 0x265c9e, 0xfff4cc, alpha * (0.86f - i * 0.06f));
                    }

                    // 3. Secondary blue-white Lorentz arc discharge wrapping the muzzle & beam
                    GrandMeshKit.fractalLightningTree(buffers, pose, from, from.lerp(tip, Math.min(1.0, 18.0 / dist)),
                            0.55, 73, 0x7ec8ff, 0x18437a, 0xf2fbff, stepT * 14.0f, alpha * 0.88f);
                    return true;
                }
                case IMPACT, WALL, TERRAIN -> {
                    Vec3 axis = from.distanceToSqr(to) > 1e-4 ? to.subtract(from).normalize() : new Vec3(0, 1, 0);
                    GrandMeshKit.machShockCone(buffers, pose, to, axis.scale(-1.0),
                            1.8 + t * 2.8, 0.25, 1.9 + t * 1.6, 16,
                            0xff9a3c, 0x6b2206, 0xfff5d6, alpha);
                    for (int k = 0; k < 4; k++) {
                        double ang = k * (Math.PI * 0.5) + stepT * 2.0;
                        Vec3 sparkEnd = to.add(Math.cos(ang) * (2.2 + t * 2.5), 0.8 + (k % 2) * 0.9, Math.sin(ang) * (2.2 + t * 2.5));
                        GrandMeshKit.fractalLightningTree(buffers, pose, to, sparkEnd, 0.28, k * 19,
                                0xffb85c, 0x6e2c08, 0xffffff, stepT * 12.0f, alpha * 0.85f);
                    }
                    return true;
                }
                case RELEASE -> {
                    GrandMeshKit.machShockCone(buffers, pose, from, to.subtract(from).lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : to.subtract(from).normalize().scale(-1),
                            1.6, 0.18, 1.25 + t * 0.8, 14, 0x8cd3ff, 0x1c4875, 0xffffff, alpha);
                    return true;
                }
                default -> { return false; }
            }
        }

        if (cue.skill().equals("electric_shock")) {
            if (cue.cue() == Payloads.Cue.BEAM) {
                GrandMeshKit.fractalLightningTree(buffers, pose, from, to, 0.44, cue.step() + 11,
                        0x7ccbff, 0x163f73, 0xf5fcff, stepT * 18.0f, alpha);
                return true;
            }
            return false;
        }

        // iron_sand_whip_sweep: 22m 130-degree magnetized black iron-sand + violet-blue corona whip cleave
        if (cue.skill().equals("iron_sand_whip_sweep")) {
            Vec3 delta = to.subtract(from);
            Vec3 fwd = delta.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : delta.multiply(1, 0, 1).normalize();
            if (fwd.lengthSqr() < 1e-4) fwd = new Vec3(0, 0, 1);
            Vec3 side = new Vec3(-fwd.z, 0, fwd.x).normalize();
            Vec3 up = new Vec3(0, 1, 0);
            if (cue.cue() == Payloads.Cue.BEAM || cue.cue() == Payloads.Cue.RELEASE || cue.cue() == Payloads.Cue.FIELD) {
                double sweepR = Math.min(14.5, Math.max(5.5, delta.length())) * (0.55 + 0.45 * Math.min(1.0, t * 2.8));
                var whipArc = SplineRibbonMesh.buildSwingArc(from, fwd, side, up, sweepR, -1.15, 1.15, 11);
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, whipArc, 0.58 * (1.0 - t * 0.35), 0.22,
                        0x262930, 0x16181f, 0x88d4ff, alpha);
                // Secondary inner iron-sand strand + electric corona
                var innerArc = SplineRibbonMesh.buildSwingArc(from.add(0, 0.28, 0), fwd, side, up.scale(-1), sweepR * 0.76, -0.95, 1.05, 9);
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, innerArc, 0.34 * (1.0 - t * 0.35), 0.14,
                        0x383d47, 0x1e2942, 0xbbe8ff, alpha * 0.90f);
                GrandMeshKit.fractalLightningTree(buffers, pose, whipArc.getFirst(), whipArc.getLast(),
                        0.52, 31, 0x70c4ff, 0x1c3d6e, 0xffffff, stepT * 16.0f, alpha * 0.78f);
                return true;
            }
        }
        return false;
    }

    private static boolean drawKanzaki(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                       Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.skill().equals("seven_flash")) {
            if (cue.cue() == Payloads.Cue.BEAM) {
                // High-tension 3D steel wire + spatial cutting arc at target
                Vec3 mid = from.lerp(to, 0.5).add(0, Math.sin((cue.step() + 1) * 1.3) * 0.22, 0);
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(from, mid, to),
                        0.055, 0.045, 0xd8e4f0, 0x3b4d63, 0xffffff, alpha);
                if (cue.step() % 2 == 0) {
                    GrandMeshKit.wireCageDome(buffers, pose, to, 2.4 + (cue.step() & 3) * 0.45, 3,
                            t * 2.4f + cue.step(), 0xcfdceb, 0xffffff, alpha * 0.75f);
                }
                return true;
            }
            return false;
        }

        if (cue.skill().equals("nana_wire_dome")) {
            if (cue.cue() == Payloads.Cue.FIELD || cue.cue() == Payloads.Cue.RELEASE || cue.cue() == Payloads.Cue.PARRY) {
                double domeR = Math.max(6.0, cue.size()) * (0.48 + 0.52 * Math.min(1.0, Math.sqrt(t * 2.4)));
                GrandMeshKit.wireCageDome(buffers, pose, to, domeR, 7, t * 1.8f,
                        0xd4e2f2, 0xf5fbff, alpha);
                return true;
            }
            return false;
        }

        if (cue.skill().equals("yuisen")) {
            Vec3 delta = to.subtract(from);
            Vec3 fwd = delta.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : delta.multiply(1, 0, 1).normalize();
            if (fwd.lengthSqr() < 1e-4) fwd = new Vec3(0, 0, 1);
            Vec3 side = new Vec3(-fwd.z, 0, fwd.x).normalize();
            Vec3 up = new Vec3(0, 1, 0);

            if (cue.cue() == Payloads.Cue.BEAM || cue.cue() == Payloads.Cue.FIELD) {
                // 36m Cross-Stigmata Canyon Trench + vertical Saint cross-blade wave
                Vec3 end = from.distanceToSqr(to) > 9.0 ? to : from.add(fwd.scale(32.0));
                GrandMeshKit.canyonSlashTrench(buffers, pose, from.add(0, -0.35, 0), end.add(0, -0.35, 0),
                        0.85, 2.65 * (1.0 - t * 0.32), 0x5c5b57, 0x2b4570, 0xfff8e6, t, alpha);
                // Transverse cross-stigmata horizontal slash bar intersecting at 40% distance
                Vec3 crossMid = from.lerp(end, Math.min(0.85, 0.25 + t * 0.65)).add(0, 0.85, 0);
                var crossPts = List.of(
                        crossMid.subtract(side.scale(4.2)).add(0, -0.35, 0),
                        crossMid,
                        crossMid.add(side.scale(4.2)).add(0, 0.35, 0)
                );
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, crossPts, 0.46 * (1.0 - t * 0.4), 0.16,
                        0xe6edf7, 0x2c4a78, 0xfffdf2, alpha * 0.92f);
                return true;
            }
            if (cue.cue() == Payloads.Cue.RELEASE) {
                var iaidoArc = SplineRibbonMesh.buildSwingArc(from, fwd, side, up, 3.4, -1.45, 1.35, 10);
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, iaidoArc, 0.52 * (1.0 - t * 0.45), 0.16,
                        0xe3ecf7, 0x27436e, 0xffffff, alpha);
                return true;
            }
        }

        if (cue.skill().equals("saint_intercept") && cue.cue() == Payloads.Cue.MOVE) {
            // Saint supersonic dash ribbon + 3 posture afterimage pillars
            Vec3 mid = from.lerp(to, 0.5).add(0, 0.22, 0);
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(from.add(0, 0.7, 0), mid.add(0, 0.7, 0), to.add(0, 0.7, 0)),
                    0.48 * (1.0 - t * 0.5), 0.18, 0xcbdcf2, 0x264066, 0xf2f8ff, alpha * 0.88f);
            var sheath = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
            for (int i = 1; i <= 3; i++) {
                double q = i * 0.24;
                Vec3 ghost = from.lerp(to, q);
                int cTop = BioGrandMaterial.argb(0x9fc4f0, alpha * (0.48f - i * 0.09f), ghost);
                int cSide = BioGrandMaterial.argb(0x4b6e9e, alpha * (0.42f - i * 0.08f), ghost);
                TectonicRidgeRenderer.drawShadedBox(sheath, pose, ghost.x, ghost.y + 0.88, ghost.z,
                        0.26, 0.88, 0.18, cTop, cSide, cSide);
            }
            return true;
        }
        return false;
    }

    private PrototypeGrandFx() {}
}
