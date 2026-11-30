package cn.academy.biohum.client;

import cn.academy.biohum.CastMotion;
import cn.academy.biohum.Payloads;
import cn.academy.biohum.Skills;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Procedural shapes for cues that have no dedicated character renderer. */
public final class TieredGrandFx {

    public static boolean draw(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                               Vec3 from, Vec3 to, CastMotion.Style style, float t, float alpha, int layers) {
        var skill = Skills.get(cue.skill());
        if (skill == null) return false;

        int rank = cue.tier();

        // L0/L1 cel-stepped 12-15fps timing vs L4..L7 smooth volumetric fluid motion
        float stepAge = rank <= 1
                ? BioGrandMaterial.stepFrame(t * 20.0f, 12.0f)
                : BioGrandMaterial.stepFrame(t * 24.0f, 24.0f);

        int solidRgb = skill.tint() != 0 ? skill.tint() : style.tint();
        int coreRgb = style.core() != 0 ? style.core() : 0xffffff;
        int sheathRgb = darken(solidRgb, 0.34f);

        // Special bespoke legacy upgrades first:
        switch (skill.id()) {
            case "vector_guard", "choker_calculate" -> {
                // Accelerator Hexagonal Chromatic Dispersion Reflection Plane!
                GrandMeshKit.voronoiConceptShatter(buffers, pose, from, 1.45 + t * 0.9, 6, 0xe8f4ff, t, alpha);
                if (from.distanceToSqr(to) > 0.09) {
                    GrandMeshKit.prismaticBeamTube(buffers, pose, from, to, 0.10, 0.32, 6,
                            0xcadcff, 0x264066, 0xffffff, t * 5f, alpha);
                }
                return true;
            }
            case "iron_sand_colossus", "iron_sand_lash", "iron_sand_intercept", "iron_sand_deconstruct", "magnetism", "electro_magnetic_dash" -> {
                if (from.distanceToSqr(to) > 0.25 && cue.cue() != Payloads.Cue.FIELD) {
                    GrandMeshKit.prismaticBeamTube(buffers, pose, from, to, 0.14, 0.44, 8,
                            0x383d47, 0x1e2942, 0x88d4ff, t * 6f, alpha);
                    GrandMeshKit.fractalLightningTree(buffers, pose, from, to, 0.38, 23,
                            0x70c4ff, 0x183c6e, 0xffffff, stepAge, alpha * 0.85f);
                } else {
                    GrandMeshKit.wireCageDome(buffers, pose, to.add(0, 1.2, 0), Math.max(2.6, cue.size() * 0.75),
                            6, stepAge * 0.12f, 0x383d47, 0x88d4ff, alpha);
                }
                return true;
            }
            case "vector_building_throw" -> {
                // Rotating 3D reinforced concrete monolith trajectory + dust shockwave!
                Vec3 mid = from.lerp(to, Mth.clamp(t * 1.6f, 0f, 1f)).add(0, Math.sin(t * Math.PI) * 2.5, 0);
                GrandMeshKit.sculptedSphere(buffers, pose, mid, 1.85, 4, 6, 0x8d99ae, 0xedf2f4, false, false, alpha);
                GrandMeshKit.machShockCone(buffers, pose, to, new Vec3(0, 1, 0), 3.4, 0.6, 3.6 + t * 2.2,
                        16, 0xadb5bd, 0x343a40, 0xffffff, alpha);
                return true;
            }
            case "ars_magna", "ars_magna_shape", "ars_magna_mute", "aurum_needle_volley" -> {
                if (from.distanceToSqr(to) > 0.35 && cue.cue() == Payloads.Cue.BEAM) {
                    GrandMeshKit.prismaticBeamTube(buffers, pose, from, to, 0.15, 0.46, 8,
                            0xffd700, 0x6e4f0c, 0xfffff0, t * 5f, alpha);
                } else {
                    GrandMeshKit.cosmicPlanetaryRing(buffers, pose, to.add(0, 0.5, 0), new Vec3(0, 1, 0),
                            Math.max(1.2, cue.size() * 0.35), Math.max(2.4, cue.size() * 0.65), 0.35,
                            20, stepAge * 0.08f, 0xffd700, 0xfffff0, true, alpha);
                }
                return true;
            }
            case "apostles_cross", "apostles_cross_align", "constellation_ray" -> {
                Vec3 sky = to.add(0, 18.0, 0);
                GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky, new Vec3(0, 1, 0),
                        3.5, 8.5, 0.5, 16, stepAge * 0.05f, 0xffe680, 0xffffff, true, alpha);
                GrandMeshKit.prismaticBeamTube(buffers, pose, sky, to, 0.20, 0.62, 8,
                        0xffe680, 0x5c4712, 0xffffff, t * 4f, alpha);
                return true;
            }
            case "carbon_form", "carbon_barrier", "diamond_shard_volley", "charcoal_spear_forest" -> {
                GrandMeshKit.voronoiConceptShatter(buffers, pose, to.add(0, 0.9, 0),
                        Math.max(2.2, cue.size() * 0.55), 10, 0x48cae4, t, alpha);
                if (from.distanceToSqr(to) > 0.35 && cue.cue() == Payloads.Cue.BEAM) {
                    GrandMeshKit.prismaticBeamTube(buffers, pose, from, to, 0.14, 0.42, 6,
                            0x2b2d42, 0x141622, 0x90e0ef, t * 6f, alpha);
                }
                return true;
            }
        }

        // General Tier-Aware 3D Sculpted Dispatch by Cue & Shape (Zero 2D Sprite Fallbacks!)
        Vec3 delta = to.subtract(from);
        double dist = delta.length();
        Vec3 fwd = dist < 1e-4 ? new Vec3(0, 0, 1) : delta.scale(1.0 / dist);
        Vec3 side = new Vec3(-fwd.z, 0, fwd.x).lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : new Vec3(-fwd.z, 0, fwd.x).normalize();

        double tierScale = 0.64 + rank * 0.14;
        var surface = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);

        switch (cue.cue()) {
            case BEAM, REFLECT -> {
                if (dist < 0.08) return true;
                if (skill.shape() == Skills.Shape.ARC || skill.prop().equals("sword") || skill.prop().equals("blade")) {
                    double r = Math.clamp(dist * 0.65, 2.2, 5.5 + rank * 1.4);
                    var arc = SplineRibbonMesh.buildSwingArc(from.add(0, 0.2, 0), fwd, side, new Vec3(0, 1, 0),
                            r, -1.28, 1.28, 10);
                    SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, arc, 0.34 * tierScale * (1 - 0.35 * t),
                            0.14 * tierScale, solidRgb, sheathRgb, coreRgb, alpha);
                    if (rank >= 4 && layers > 0) {
                        GrandMeshKit.canyonSlashTrench(buffers, pose, from, to, 0.65 * tierScale,
                                1.6 * tierScale * (1 - 0.3 * t), 0x4a4e58, sheathRgb, coreRgb, t, alpha * 0.8f);
                    }
                } else {
                    // 5-Stage 3D Volumetric Cannon / Beam Tube + Muzzle Shock Cones
                    GrandMeshKit.prismaticBeamTube(buffers, pose, from, to,
                            0.09 * tierScale * (1 - 0.35 * t), 0.28 * tierScale * (1 - 0.3 * t),
                            Math.max(6, 6 + rank), solidRgb, sheathRgb, coreRgb, t * 5f, alpha);
                    if (rank >= 3 && layers > 0 && dist > 3.0) {
                        GrandMeshKit.machShockCone(buffers, pose, from.add(fwd.scale(0.9)), fwd.scale(-1),
                                1.4 * tierScale, 0.18 * tierScale, 1.15 * tierScale + t * 0.6,
                                14, solidRgb, sheathRgb, coreRgb, alpha * 0.82f);
                    }
                }
                return true;
            }
            case FIELD -> {
                double radius=Math.max(.20,cue.size());
                if (skill.shape()==Skills.Shape.MARK || skill.target()==Skills.Target.LIVING && radius<2.0) {
                    Vec3 pin=to.add(0,.55+.10*t,0);
                    ContactFx.shard(surface,pose,pin.add(0,.35,0),pin,.08,solidRgb,coreRgb,alpha);
                } else if (skill.action()==Skills.Action.HEAL || skill.action()==Skills.Action.SUPPLY) {
                    double arm=Math.min(radius,.30)*(.85+.15*t);
                    Vec3 center=to.add(0,.38+.38*t,0);
                    ContactFx.shard(surface,pose,center.add(-arm,0,0),center.add(arm,0,0),.055,solidRgb,coreRgb,alpha);
                    ContactFx.shard(surface,pose,center.add(0,-arm,0),center.add(0,arm,0),.055,solidRgb,coreRgb,alpha);
                } else {
                    Vec3 x=new Vec3(1,0,0), z=new Vec3(0,0,1);
                    boolean ward=skill.shape()==Skills.Shape.GUARD;
                    int marks=4+Math.min(rank,4);
                    for (int i=0;i<marks;i++) {
                        double angle=i*2*Math.PI/marks;
                        Vec3 rim=to.add(Math.cos(angle)*radius,.055,Math.sin(angle)*radius);
                        ContactFx.arc(surface,pose,to.add(0,.055,0),x,z,radius,angle,
                                Math.PI/marks,Math.min(.11,radius*.07),solidRgb,alpha);
                        if (ward || rank>=4 && layers>0) {
                            double height=ward?Math.min(1.8,.55*radius):.27*tierScale;
                            ContactFx.shard(surface,pose,rim,rim.add(0,height,0),.045*tierScale,solidRgb,coreRgb,alpha);
                        }
                    }
                }
                return true;
            }
            case MOVE -> {
                if (dist>.03) {
                    Vec3 mid=from.lerp(to,.5).add(0,Math.min(.30,dist*.10),0);
                    SplineRibbonMesh.drawVolumetricRibbon(buffers,pose,List.of(from.lerp(mid,t),mid,to),
                            .10*tierScale*(1-.45*t),.045*tierScale,solidRgb,sheathRgb,coreRgb,alpha);
                }
                return true;
            }
            case RELEASE -> {
                // The beam, hit and field events supply their own evidence at the destination.
                if (dist>.08) ContactFx.shard(surface,pose,from,from.add(fwd.scale(Math.min(dist,.26*tierScale))),
                        .044*tierScale*(1-t),solidRgb,coreRgb,alpha*.78f);
                return true;
            }
            case IMPACT, WALL, PARRY, TERRAIN -> {
                Vec3 axis=cue.cue()==Payloads.Cue.TERRAIN?(dist>.0001?fwd:ContactFx.UP):
                        cue.cue()==Payloads.Cue.WALL?fwd:fwd.reverse();
                ContactFx.spray(surface,pose,to,axis,3+Math.min(rank,4)+layers,
                        Math.min(1.5,.40*cue.size()+.21)*tierScale,cue.started()+cue.step(),t,alpha,solidRgb,coreRgb);
                return true;
            }
            case CANCEL -> {
                ContactFx.spray(surface,pose,from,fwd,3,.29*tierScale,cue.started(),1-t,alpha,sheathRgb,solidRgb);
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    private static int darken(int rgb, float factor) {
        int r = Math.clamp(Math.round(((rgb >> 16) & 0xFF) * factor), 0, 255);
        int g = Math.clamp(Math.round(((rgb >> 8) & 0xFF) * factor), 0, 255);
        int b = Math.clamp(Math.round((rgb & 0xFF) * factor), 0, 255);
        return (r << 16) | (g << 8) | b;
    }

    private TieredGrandFx() {}
}
