package cn.academy.biohum.client;

import cn.academy.biohum.ApexArtsManager;
import cn.academy.biohum.PresentationConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Procedural 3D geometric sculpture toolkit for Grand VFX 6.1 (rc9 Follow-up Readability & Bespoke Shapes).
 *
 * Key upgrades:
 * - Automatic camera-near glare attenuation (`nearCameraFade`) so camera-adjacent geometry never blinds
 *   the player or hides caster gestures & hit points.
 * - Bespoke 3D character-exclusive geometry:
 *   1) Komoe 3D hinged white-and-red First-Aid Medical Kit (`firstAidKit3D`) & Heuristic Chalkboard (`chalkboardEasel3D`)
 *   2) Nephthys 3D Banked Volumetric Styx River Channels (`volumetricRiverChannel`) & Open-Framed Pharaonic Coffin (`sculptedPharaonicCoffin`)
 *   3) Niang-Niang 3D Tripod Eight-Trigram Alchemy Cauldron Furnace (`sculptedBaguaFurnace` — legs, 8 vent tuyeres, belly, lid)
 *   4) Alice 3D Deep-Recessed Architectural Doorframe + Threshold + Ajar Hinged Door Leaf (`sculptedArchitecturalDoor`)
 *   5) Coronzon 3D Peripheral Abyss Anchor Obelisks + Taut / Fracturing Chain Links (`sculptedAbyssPylonAndChain`)
 *   6) Sleeker, open-finger `sculptedBuddhaPalm` that frames rather than obscures caster & target.
 */
public final class GrandMeshKit {
    public enum FragmentForm {
        SPARK(.32,.12,1.00,.44),
        CHIP(.19,.53,.79,.99),
        EMBER(.11,.34,.30,-.27);

        final double length, width, forward, gravity;

        FragmentForm(double length,double width,double forward,double gravity) {
            this.length=length;
            this.width=width;
            this.forward=forward;
            this.gravity=gravity;
        }
    }

    /**
     * An open contact plane with a dark outer cut, a raised accent lip and short fragments.
     * The center stays clear so the affected actor, blade or surface remains visible.
     */
    public static void contactBurst(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 center, Vec3 normal,
                                    double radius, int darkRgb,int accentRgb,int coreRgb,
                                    float t,float alpha,int seed,int tier) {
        t=Mth.clamp(t,0,1);
        float life=1-t;
        float visible=alpha*life*nearCameraFade(center);
        if(radius<=.02||visible<.02f)return;
        Vec3 n=effectAxis(normal,center.reverse());
        Vec3 right=orthoA(n), up=n.cross(right);
        double chordRadius=radius*(.26+.74*t*(2-t));
        double width=Math.min(.22,radius*(.14+.10*life))*Math.sqrt(life);
        double lift=Math.min(.065,radius*.11)*life;
        int spans=effectBudget(tier>=5?26:18,center);
        double phase=unit(seed,0)*Math.PI*2;
        var shell=buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        for(int i=0;i<spans;i++){
            if((i+1)%4==0)continue;
            double a=phase+i*Math.PI*2/spans;
            double b=a+(Math.PI*2/spans)*(.94-.19*t);
            Vec3 d0=right.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
            Vec3 d1=right.scale(Math.cos(b)).add(up.scale(Math.sin(b)));
            double edge=width*(.69+.46*unit(seed,i+1));
            Vec3 inner0=center.add(d0.scale(chordRadius-edge));
            Vec3 inner1=center.add(d1.scale(chordRadius-edge*.75));
            Vec3 outer0=center.add(d0.scale(chordRadius+edge*.90));
            Vec3 outer1=center.add(d1.scale(chordRadius+edge*.40));
            Vec3 rim0=center.add(d0.scale(chordRadius)).add(n.scale(lift));
            Vec3 rim1=center.add(d1.scale(chordRadius)).add(n.scale(lift*.8));
            int shadow=BioGrandMaterial.argb(darkRgb,visible*.80f,outer0);
            int accent=BioGrandMaterial.argb(accentRgb,visible*.88f,rim0);
            int inside=BioGrandMaterial.argb(accentRgb,visible*.13f,inner0);
            quadGrad(shell,pose,outer0,outer1,rim1,rim0,shadow,accent);
            quadGrad(shell,pose,rim0,rim1,inner1,inner0,accent,inside);
        }
        // Thin, interrupted highlights instead of an additive filled disc.
        if(BioGrandMaterial.glowEnabled()&&t<.72f){
            var light=buffers.getBuffer(BioGrandMaterial.HDR_BRIGHT_CORE);
            for(int i=0;i<spans;i+=2){
                if((i+2)%4==0)continue;
                double a=phase+i*Math.PI*2/spans;
                double b=a+(Math.PI*2/spans)*.52;
                Vec3 d0=right.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
                Vec3 d1=right.scale(Math.cos(b)).add(up.scale(Math.sin(b)));
                Vec3 mid=center.add(n.scale(lift+.002));
                Vec3 p0=mid.add(d0.scale(chordRadius)),p1=mid.add(d1.scale(chordRadius));
                Vec3 p2=mid.add(d1.scale(chordRadius-width*.18)),p3=mid.add(d0.scale(chordRadius-width*.18));
                quadGrad(light,pose,p0,p1,p2,p3,BioGrandMaterial.emissiveArgb(coreRgb,visible*.78f,p0),
                        BioGrandMaterial.emissiveArgb(accentRgb,visible*.18f,p3));
            }
        }
        fragmentSpray(buffers,pose,center,n,radius*.84,accentRgb,coreRgb,t,alpha*.89f,seed^0x6e15b37,
                tier>=5?13:8,FragmentForm.SPARK);
    }

    /**
     * Seeded, depth-tested faceted debris. Supports fast splinters, broad chips and buoyant embers.
     * Nothing is emitted at full white and counts are bounded by the user's effects preset.
     */
    public static void fragmentSpray(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 center, Vec3 axis,
                                     double reach,int shellRgb,int coreRgb,float t,float alpha,
                                     int seed,int count,FragmentForm form) {
        t=Mth.clamp(t,0,1);
        float life=1-t;
        float visible=alpha*life*nearCameraFade(center);
        if(reach<=.02||visible<.018f||count<1)return;
        int number=effectBudget(count,center);
        Vec3 direction=effectAxis(axis,new Vec3(0,.4,1));
        Vec3 side=orthoA(direction),cross=direction.cross(side);
        double size=Math.min(1.55,reach), phase=unit(seed,1)*Math.PI*2;
        var out=buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        // Golden-angle placement keeps the center visible and maintains temporal coherence.
        for(int i=0;i<number;i++){
            double angle=phase+i*2.399963229728653, variation=unit(seed,i+2);
            Vec3 spread=side.scale(Math.cos(angle)).add(cross.scale(Math.sin(angle)));
            Vec3 fly=direction.scale((.20+.72*variation)*form.forward)
                    .add(spread.scale(.44+.57*unit(seed,i+29))).normalize();
            double distance=reach*(.09+.84*t*(2-t))*(.48+.50*variation);
            Vec3 at=center.add(fly.scale(distance)).add(0,-size*form.gravity*t*t,0);
            Vec3 travel=effectAxis(fly.add(0,-form.gravity*t*.5,0),fly);
            double length=size*form.length*(.36+.64*variation)*Math.sqrt(life);
            double width=Math.max(.005,length*form.width);
            Vec3 u=orthoA(travel), v=travel.cross(u);
            double turn=angle+t*(1.6+variation*3);
            Vec3 edge=u.scale(Math.cos(turn)).add(v.scale(Math.sin(turn))).scale(width);
            Vec3 depth=travel.cross(edge).scale(form==FragmentForm.CHIP?.57:.86);
            Vec3 tip=at.add(travel.scale(length)), tail=at.subtract(travel.scale(length*(form==FragmentForm.SPARK?.78:.45)));
            Vec3 a=at.add(edge), b=at.add(depth), c=at.subtract(edge), d=at.subtract(depth);
            float opacity=visible*(.58f+.32f*(float)variation);
            shardFacet(out,pose,tip,a,b,shellRgb,coreRgb,opacity);
            shardFacet(out,pose,tip,b,c,shellRgb,coreRgb,opacity);
            shardFacet(out,pose,tip,c,d,shellRgb,coreRgb,opacity);
            shardFacet(out,pose,tip,d,a,shellRgb,coreRgb,opacity);
            shardFacet(out,pose,tail,b,a,shellRgb,coreRgb,opacity*.68f);
            shardFacet(out,pose,tail,c,b,shellRgb,coreRgb,opacity*.68f);
            shardFacet(out,pose,tail,d,c,shellRgb,coreRgb,opacity*.68f);
            shardFacet(out,pose,tail,a,d,shellRgb,coreRgb,opacity*.68f);
        }
    }

    private static void shardFacet(VertexConsumer out,PoseStack.Pose pose,Vec3 a,Vec3 b,Vec3 c,
                                   int shell,int highlight,float alpha) {
        Vec3 plane=b.subtract(a).cross(c.subtract(a));
        if(plane.dot(a)>0)return;
        int color=BioGrandMaterial.shadeAnalytical(plane.x,plane.y,plane.z,a,shell,highlight,2,alpha);
        if((color>>>24)!=0)SkillFx.recordProceduralQuad();
        out.addVertex(pose,(float)a.x,(float)a.y,(float)a.z).setColor(color);
        out.addVertex(pose,(float)b.x,(float)b.y,(float)b.z).setColor(color);
        out.addVertex(pose,(float)c.x,(float)c.y,(float)c.z).setColor(color);
    }

    private static Vec3 effectAxis(Vec3 axis,Vec3 fallback) {
        if(axis.lengthSqr()>1e-8)return axis.normalize();
        return fallback.lengthSqr()>1e-8?fallback.normalize():new Vec3(0,1,0);
    }

    private static int effectBudget(int requested,Vec3 center) {
        var quality=PresentationConfig.quality();
        int cap=switch(quality) { case LOW -> 8; case STANDARD -> 19; case SHOWCASE -> 28; };
        if(center.lengthSqr()>quality.detailDistance*quality.detailDistance)cap=Math.max(4,cap/2);
        return Math.min(cap,requested);
    }

    private static double unit(int seed,int i) {
        int x=seed+i*0x9e3779b9;
        x=(x^(x>>>16))*0x7feb352d;
        x=(x^(x>>>15))*0x846ca68b;
        return ((x^(x>>>16))&0x00ffffff)/16777216.0;
    }

    /** Softens alpha when an effect element approaches within 2.8m of the camera so view & characters stay clear. */
    public static float nearCameraFade(Vec3 camRelPos) {
        double d2 = camRelPos.lengthSqr();
        if (d2 >= 7.84) return 1.0f;
        double d = Math.sqrt(d2);
        return (float) Mth.clamp(0.24 + 0.76 * ((d - 0.55) / 2.25), 0.24, 1.0);
    }

    /**
     * High-subdivision 3D Sculpted Celestial Sphere (used for Othinus's 36m Black Moon, Accelerator's Plasma Sun,
     * Aradia's Full Moon, and CRC's 24-facet Hyacinth Diamond).
     */
    public static void sculptedSphere(MultiBufferSource buffers, PoseStack.Pose pose,
                                      Vec3 centerCamRel, double radius, int latBands, int lonSegs,
                                      int baseRgb, int rimRgb, boolean cosmicAbyss, boolean goldRelief, float alpha) {
        float effAlpha = alpha * nearCameraFade(centerCamRel);
        if (radius <= 0.05 || effAlpha <= 0.01f) return;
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
                            (float) u0, (float) v0, (float) u1, (float) v1, baseRgb, rimRgb, effAlpha);
                } else if (goldRelief) {
                    BioCosmicShaders.quadCelestialGold(buffers, pose, p00, p10, p11, p01, n00,
                            (float) u0, (float) v0, (float) u1, (float) v1, baseRgb, rimRgb);
                } else {
                    int c0 = BioGrandMaterial.shadeAnalytical(n00.x, n00.y, n00.z, p00, baseRgb, rimRgb, 2.2, effAlpha);
                    int c1 = BioGrandMaterial.shadeAnalytical(n11.x, n11.y, n11.z, p11, baseRgb, rimRgb, 2.2, effAlpha);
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
        float effAlpha = alpha * nearCameraFade(centerCamRel);
        if (outerR <= innerR || effAlpha <= 0.01f) return;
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
                float panelAlpha = alpha * nearCameraFade(in0.lerp(out1, 0.5));
                BioCosmicShaders.quadCelestialGoldVeil(buffers, pose,
                        in0.add(lift), in1.add(lift), out1.add(lift), out0.add(lift), n,
                        (float) (u0 * 6.0), 0f, (float) (u1 * 6.0), 1f, primaryRgb, accentRgb, panelAlpha);
                BioCosmicShaders.quadCelestialGoldVeil(buffers, pose,
                        out0.subtract(lift), out1.subtract(lift), out1.add(lift), out0.add(lift), r0,
                        (float) (u0 * 6.0), 0f, (float) (u1 * 6.0), 1f, primaryRgb, accentRgb, panelAlpha);
            } else {
                BioCosmicShaders.quadCosmicPortal(buffers, pose,
                        in0, in1, out1, out0, (float) u0, 0.1f, (float) u1, 0.9f, primaryRgb, accentRgb, effAlpha);
            }
        }
    }

    /**
     * Komoe Tsukuyomi (T0): 3D Hinged White-and-Red First-Aid Medical Kit (`急救箱`) that opens beside her hand,
     * showing red cross badge, chrome clasp, hinged lid swinging open, and emerald recovery ampoules inside.
     */
    public static void firstAidKit3D(MultiBufferSource buffers, PoseStack.Pose pose,
                                     Vec3 baseCamRel, Vec3 facing, float openFrac) {
        Vec3 fwd = facing.multiply(1, 0, 1);
        if (fwd.lengthSqr() < 1e-4) fwd = new Vec3(0, 0, 1);
        else fwd = fwd.normalize();
        Vec3 right = new Vec3(-fwd.z, 0, fwd.x).normalize();
        Vec3 up = new Vec3(0, 1, 0);

        var solid = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);
        int whiteTop = BioGrandMaterial.shadeAnalytical(0, 1, 0, baseCamRel, 0xf4f7fa, 0xffffff, 1.8, 1.0f);
        int whiteFront = BioGrandMaterial.shadeAnalytical(fwd.x, 0.35, fwd.z, baseCamRel, 0xe8eef5, 0xffffff, 1.8, 1.0f);
        int whiteSide = BioGrandMaterial.shadeAnalytical(right.x, 0.25, right.z, baseCamRel, 0xd5dfe8, 0xf5f9fc, 1.8, 1.0f);
        int trayDark = BioGrandMaterial.shadeAnalytical(0, 1, 0, baseCamRel, 0x2b3640, 0x4b5d6e, 1.5, 1.0f);
        int redCross = BioGrandMaterial.shadeAnalytical(fwd.x, 0.45, fwd.z, baseCamRel, 0xe63946, 0xff8fa3, 2.0, 1.0f);
        int ampouleCol = BioGrandMaterial.shadeAnalytical(0, 1, 0, baseCamRel, 0x2ed48f, 0xd8fff0, 2.2, 1.0f);

        double hw = 0.21, hd = 0.14, hh = 0.11;
        // Lower enameled medical case body
        drawOrientedSlab(solid, pose, baseCamRel, fwd, right, up, hw, hh, hd, whiteFront, whiteSide, trayDark);

        // Front red medical cross emblem on white case
        Vec3 frontFace = baseCamRel.add(fwd.scale(hd + 0.008));
        drawOrientedSlab(solid, pose, frontFace, fwd, right, up, 0.068, 0.022, 0.006, redCross, redCross, redCross);
        drawOrientedSlab(solid, pose, frontFace, fwd, right, up, 0.022, 0.068, 0.006, redCross, redCross, redCross);

        // 3 emerald recovery vials inside open medical tray
        if (openFrac > 0.15f) {
            for (int k = -1; k <= 1; k++) {
                Vec3 vial = baseCamRel.add(right.scale(k * 0.095)).add(up.scale(hh + 0.035 * openFrac));
                drawOrientedSlab(solid, pose, vial, fwd, right, up, 0.024, 0.045, 0.024, ampouleCol, ampouleCol, whiteTop);
            }
        }

        // Hinged top lid pivoting along back top edge (-fwd * hd, +up * hh) by 0..102 degrees
        double openAngle = Mth.clamp(openFrac, 0f, 1f) * 1.78;
        Vec3 hinge = baseCamRel.subtract(fwd.scale(hd)).add(up.scale(hh));
        Vec3 lidFwd = fwd.scale(Math.cos(openAngle)).add(up.scale(Math.sin(openAngle)));
        Vec3 lidUp = up.scale(Math.cos(openAngle)).subtract(fwd.scale(Math.sin(openAngle)));
        Vec3 lidCenter = hinge.add(lidFwd.scale(hd)).add(lidUp.scale(0.028));
        drawOrientedSlab(solid, pose, lidCenter, lidFwd, right, lidUp, hw, 0.028, hd, whiteFront, whiteSide, whiteTop);
        // Red cross on top of lid
        Vec3 lidBadge = lidCenter.add(lidUp.scale(0.033));
        drawOrientedSlab(solid, pose, lidBadge, lidFwd, right, lidUp, 0.072, 0.005, 0.024, redCross, redCross, redCross);
        drawOrientedSlab(solid, pose, lidBadge, lidFwd, right, lidUp, 0.024, 0.005, 0.072, redCross, redCross, redCross);
    }

    /** Komoe Tsukuyomi (T0): Compact 3D Classroom Chalkboard Easel for `komoe_lesson`. */
    public static void chalkboardEasel3D(MultiBufferSource buffers, PoseStack.Pose pose,
                                         Vec3 baseCamRel, Vec3 facing, float alpha) {
        if (alpha <= 0.02f) return;
        Vec3 fwd = facing.multiply(1, 0, 1);
        if (fwd.lengthSqr() < 1e-4) fwd = new Vec3(0, 0, 1);
        else fwd = fwd.normalize();
        Vec3 right = new Vec3(-fwd.z, 0, fwd.x).normalize();
        Vec3 up = new Vec3(0, 1, 0);

        var solid = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);
        int wood = BioGrandMaterial.shadeAnalytical(fwd.x, 0.4, fwd.z, baseCamRel, 0xb07d48, 0xffe6b8, 1.6, alpha);
        int slate = BioGrandMaterial.shadeAnalytical(fwd.x, 0.3, fwd.z, baseCamRel, 0x244a3b, 0x52826e, 1.4, alpha);
        int chalk = BioGrandMaterial.shadeAnalytical(fwd.x, 0.6, fwd.z, baseCamRel, 0xfff3c4, 0xffffff, 2.0, alpha);

        drawOrientedSlab(solid, pose, baseCamRel, fwd, right, up, 0.56, 0.38, 0.032, wood, wood, wood);
        drawOrientedSlab(solid, pose, baseCamRel.add(fwd.scale(0.012)), fwd, right, up, 0.49, 0.31, 0.026, slate, slate, slate);
        // Chalk diagram lines on green board
        drawOrientedSlab(solid, pose, baseCamRel.add(fwd.scale(0.042)).add(up.scale(0.10)), fwd, right, up, 0.32, 0.014, 0.005, chalk, chalk, chalk);
        drawOrientedSlab(solid, pose, baseCamRel.add(fwd.scale(0.042)).subtract(up.scale(0.06)).subtract(right.scale(0.08)), fwd, right, up, 0.20, 0.014, 0.005, chalk, chalk, chalk);
    }

    /** Public 3D Medical Cross badge for beneficiary recovery status feedback. */
    public static void medicalCrossBadge3D(MultiBufferSource buffers, PoseStack.Pose pose,
                                           Vec3 centerCamRel, double armHalfLen, double thickness,
                                           int baseRgb, int rimRgb) {
        var solid = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);
        draw3DCross(solid, pose, centerCamRel, armHalfLen, thickness, baseRgb, rimRgb);
    }

    public static void styxBoundaryAndConfluence(MultiBufferSource buffers, PoseStack.Pose pose,
                                                 Vec3 center, double radius, float age, float flow, int liveBranches) {
        var ink = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        for (int i = 0; i < 96; i++) {
            if (i % 4 == 3) continue;
            double a = i * Math.PI / 48;
            double b = (i + 1) * Math.PI / 48;
            Vec3 d0 = new Vec3(Math.cos(a), 0, Math.sin(a));
            Vec3 d1 = new Vec3(Math.cos(b), 0, Math.sin(b));
            Vec3 p0 = center.add(d0.scale(radius)).add(0, .10, 0);
            Vec3 p1 = center.add(d1.scale(radius)).add(0, .10, 0);
            float fade = .52f * nearCameraFade(p0.lerp(p1, .5));
            int rim = BioGrandMaterial.argb(0x89d6d9, fade, p0);
            quad(ink, pose, p0.subtract(d0.scale(.14)), p1.subtract(d1.scale(.14)), p1, p0, rim);
            if (i % 8 == 0) {
                quadGrad(ink, pose, p0, p1, p1.add(0, .62, 0), p0.add(0, .62, 0), rim,
                        BioGrandMaterial.argb(0x267780, 0, p0));
            }
        }

        // The joined current sends low ripples through the basin once a tributary reaches it.
        if (flow < 1f || liveBranches == 0) return;
        for (int ripple = 0; ripple < 2; ripple++) {
            double cycle = Math.max(0, age - 60) * .055 + ripple * .5;
            double q = cycle - Math.floor(cycle);
            double outside = 1.05 + q * 2.03;
            float alpha = (float) Math.sin(q * Math.PI) * (.26f + liveBranches * .13f);
            cosmicPlanetaryRing(buffers, pose, center.add(0, .19 + .06 * ripple, 0), new Vec3(0, 1, 0),
                    outside - .13, outside, .09, 24, -age * .05f, 0x2b749b, 0xc4f0ea, false, alpha);
        }
    }

    public static void styxCurrentCrest(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 tail, Vec3 nose,
                                         double halfSpan, int currentRgb, float alpha) {
        Vec3 heading = nose.subtract(tail);
        Vec3 side = new Vec3(-heading.z, 0, heading.x).normalize();
        if (side.lengthSqr() < 1e-6) return;
        var ink = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        Vec3 crest = nose.add(0, .19, 0);
        Vec3 left = tail.subtract(side.scale(halfSpan));
        Vec3 right = tail.add(side.scale(halfSpan));
        Vec3 inner = tail.lerp(nose, .72).add(0, .069, 0);
        float fade = nearCameraFade(inner) * alpha;
        int bright = BioGrandMaterial.argb(0xebfff3, fade, crest);
        int water = BioGrandMaterial.argb(currentRgb, fade * .48f, tail);
        quadGrad(ink, pose, left, crest, right, inner, water, bright);
        quadGrad(ink, pose, left, inner, right, tail.add(0, -.19, 0), water,
                BioGrandMaterial.argb(currentRgb, 0, tail));
    }

    /**
     * Nephthys (T7): 3D Banked Volumetric Styx River Channel (`逆流冥河厚水体`) with raised dark-lapis silt banks,
     * thick translucent river water volume, and upstream-scrolling white-gold reverse-current wave crests!
     */
    public static void volumetricRiverChannel(MultiBufferSource buffers, PoseStack.Pose pose,
                                              List<Vec3> centerlineCamRel, double halfWidth, double waterDepth,
                                              float scrollAge, boolean intact, float alpha, int currentRgb) {
        if (centerlineCamRel.size() < 2 || alpha <= 0.01f) return;
        List<Vec3> curve = SplineRibbonMesh.subdivide(centerlineCamRel, 3);
        int m = curve.size();
        if (m < 2) return;

        var solid = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);
        var sheath = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        Vec3 up = new Vec3(0, 1, 0);

        for (int i = 0; i < m - 1; i++) {
            double q0 = (double) i / (m - 1);
            double q1 = (double) (i + 1) / (m - 1);
            Vec3 p0 = curve.get(i);
            Vec3 p1 = curve.get(i + 1);
            Vec3 seg = p1.subtract(p0);
            if (seg.lengthSqr() < 1e-6) continue;
            Vec3 side = new Vec3(-seg.z, 0, seg.x);
            if (side.lengthSqr() < 1e-6) side = new Vec3(1, 0, 0);
            else side = side.normalize();

            // Channel widens gracefully as tributaries converge into the central Styx basin
            double w0 = halfWidth * (.72 + .37 * Math.sin(q0 * Math.PI));
            double w1 = halfWidth * (.72 + .37 * Math.sin(q1 * Math.PI));
            double crest0 = waterDepth * (0.82 + 0.26 * Math.sin(q0 * 14.0 - scrollAge * 0.42));
            double crest1 = waterDepth * (0.82 + 0.26 * Math.sin(q1 * 14.0 - scrollAge * 0.42));

            Vec3 lBed0 = p0.subtract(side.scale(w0)), rBed0 = p0.add(side.scale(w0));
            Vec3 lBed1 = p1.subtract(side.scale(w1)), rBed1 = p1.add(side.scale(w1));
            Vec3 lTop0 = lBed0.add(up.scale(crest0 * 0.72)), rTop0 = rBed0.add(up.scale(crest0 * 0.72));
            Vec3 lTop1 = lBed1.add(up.scale(crest1 * 0.72)), rTop1 = rBed1.add(up.scale(crest1 * 0.72));
            Vec3 mTop0 = p0.add(up.scale(crest0)), mTop1 = p1.add(up.scale(crest1));

            float fade = nearCameraFade(p0) * alpha;
            int bedRgb = intact ? 0x133c55 : 0x2b3036;
            int surfRgb = intact ? currentRgb : 0x56616b;
            int foamRgb = intact ? 0xfff3c4 : 0x9aa6b2;

            // Raised dark silt/lapis riverbanks & opaque riverbed spine so channel volume reads in all modes
            int bankCol = BioGrandMaterial.shadeAnalytical(0, 0.85, 0.2, p0, bedRgb, surfRgb, 1.7, 1.0f);
            var bed = p0.lengthSqr() < 9.0 ? sheath : solid;
            if (bed == sheath) bankCol = BioGrandMaterial.argb(bedRgb, fade * .65f, p0);
            quad(bed, pose, lBed0, p0.add(up.scale(waterDepth * 0.32)), p1.add(up.scale(waterDepth * 0.32)), lBed1, bankCol);
            quad(bed, pose, p0.add(up.scale(waterDepth * 0.32)), rBed0, rBed1, p1.add(up.scale(waterDepth * 0.32)), bankCol);

            // Thick arched 3D water surface body + side water walls
            int waterCol = BioGrandMaterial.argb(surfRgb, fade * (intact ? 0.68f : 0.34f), mTop0);
            int deepCol = BioGrandMaterial.argb(bedRgb, fade * (intact ? 0.76f : 0.38f), lBed0);
            quadGrad(sheath, pose, lTop0, mTop0, mTop1, lTop1, deepCol, waterCol);
            quadGrad(sheath, pose, mTop0, rTop0, rTop1, mTop1, waterCol, deepCol);
            quad(sheath, pose, lBed0, lTop0, lTop1, lBed1, deepCol);
            quad(sheath, pose, rTop0, rBed0, rBed1, rTop1, deepCol);

            // Reverse-current upstream foam crest chevron every 3rd span
            if (intact && ((i + (int) (scrollAge * 0.6f)) % 3 == 0)) {
                Vec3 foamBackL = p0.subtract(side.scale(w0 * 0.58)).add(up.scale(crest0 + 0.03));
                Vec3 foamBackR = p0.add(side.scale(w0 * 0.58)).add(up.scale(crest0 + 0.03));
                Vec3 foamNose = mTop1.add(up.scale(0.04));
                int fCol = BioGrandMaterial.shadeAnalytical(0, 1, 0, foamNose, foamRgb, 0xffffff, 2.2, 1.0f);
                quad(solid, pose, foamBackL, foamNose, foamBackR, p0.add(up.scale(crest0 + 0.02)), fCol);
            }
        }
    }

    /**
     * Nephthys (T7): Open-Front Parted Two-Half 3D Pharaonic Sarcophagus (`王家金棺`) that frames the target
     * from left/right/back without hiding the sealed character's silhouette!
     */
    public static void sculptedPharaonicCoffin(MultiBufferSource buffers, PoseStack.Pose pose,
                                               Vec3 footCamRel, Vec3 facing, float clampFrac, float alpha) {
        float effAlpha = alpha * nearCameraFade(footCamRel);
        if (effAlpha <= 0.02f) return;
        Vec3 fwd = facing.multiply(1, 0, 1);
        if (fwd.lengthSqr() < 1e-4) fwd = new Vec3(0, 0, 1);
        else fwd = fwd.normalize();
        Vec3 right = new Vec3(-fwd.z, 0, fwd.x).normalize();
        Vec3 up = new Vec3(0, 1, 0);

        var solid = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);
        int goldCol = BioGrandMaterial.shadeAnalytical(fwd.x, 0.55, fwd.z, footCamRel, 0xe0ad36, 0xfff6cc, 2.3, 1.0f);
        int lapisCol = BioGrandMaterial.shadeAnalytical(right.x, 0.35, right.z, footCamRel, 0x1b4965, 0x62b6cb, 1.9, 1.0f);
        int innerDark = BioGrandMaterial.shadeAnalytical(-fwd.x, 0.2, -fwd.z, footCamRel, 0x1a1426, 0x3d2c5e, 1.5, 1.0f);

        // Two sculpted sarcophagus halves closing inward from ±1.25m to ±0.62m (leaving front viewing slit open!)
        double gap = Mth.lerp(Mth.clamp(clampFrac, 0f, 1f), 1.25, 0.58);
        for (int sign : new int[]{-1, 1}) {
            Vec3 halfCenter = footCamRel.add(right.scale(sign * gap)).add(up.scale(1.12)).subtract(fwd.scale(0.18));
            // Tapered pharaonic side wing + nemes shoulder crest
            drawOrientedSlab(solid, pose, halfCenter, fwd, right, up, 0.16, 1.08, 0.42, goldCol, lapisCol, innerDark);
            // Horizontal lapis-and-gold royal stripes
            for (int band = -1; band <= 1; band++) {
                Vec3 stripe = halfCenter.add(up.scale(band * 0.48)).add(right.scale(sign * 0.03));
                drawOrientedSlab(solid, pose, stripe, fwd, right, up, 0.18, 0.07, 0.44, lapisCol, goldCol, lapisCol);
            }
            // Nemes royal crown crest at top
            Vec3 crown = halfCenter.add(up.scale(1.18)).subtract(right.scale(sign * 0.12));
            drawOrientedSlab(solid, pose, crown, fwd, right, up, 0.26, 0.16, 0.36, goldCol, lapisCol, goldCol);
        }
    }

    /**
     * Niang-Niang (T7): Recognizable 3D Eight-Trigram Alchemy Cauldron Furnace (`乾坤八卦丹炉`):
     * - 3 heavy bronze tripod cauldron legs (`三足`),
     * - 8 beveled lower furnace belly walls with 8 glowing Bagua fire-vent tuyeres (`八门风火眼`),
     * - Open eye-level viewing window between 4 upper handles/struts so characters inside stay 100% readable,
     * - Crowned tiered octagonal furnace rim & floating lid (`炉盖`) overhead!
     */
    public static void sculptedBaguaFurnace(MultiBufferSource buffers, PoseStack.Pose pose,
                                            Vec3 groundCenterCamRel, double radius, float age, float alpha) {
        if (radius <= 0.5) return;
        var solid = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);
        var sheath = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        Vec3 up = new Vec3(0, 1, 0);

        double bellyR = Math.max(2.2, radius * 0.67);
        double lidHeight = Math.min(ApexArtsManager.FURNACE_HEIGHT - .8, 4.4 + radius * 0.24);
        boolean inside = groundCenterCamRel.horizontalDistance() < radius + .6 && -groundCenterCamRel.y < lidHeight;
        double inner = Math.max(0, radius - ApexArtsManager.FURNACE_WALL_THICKNESS);
        for (int i = 0; i < 64; i++) {
            double a0 = i * (Math.PI / 32.0), a1 = (i + 1) * (Math.PI / 32.0);
            Vec3 d0 = new Vec3(Math.cos(a0), 0, Math.sin(a0));
            Vec3 d1 = new Vec3(Math.cos(a1), 0, Math.sin(a1));
            Vec3 outer0 = groundCenterCamRel.add(d0.scale(radius)).add(0, .09, 0);
            Vec3 outer1 = groundCenterCamRel.add(d1.scale(radius)).add(0, .09, 0);
            Vec3 inner0 = groundCenterCamRel.add(d0.scale(inner)).add(0, .08, 0);
            Vec3 inner1 = groundCenterCamRel.add(d1.scale(inner)).add(0, .08, 0);
            float edge = alpha * nearCameraFade(outer0.lerp(outer1, .5));
            float heat = .50f + .11f * Mth.sin(age * .24f + i * .57f);
            quadGrad(sheath, pose, inner0, inner1, outer1, outer0,
                    BioGrandMaterial.argb(0x803867, edge * .08f, inner0),
                    BioGrandMaterial.argb(0xe07832, edge * .28f, outer0));
            quad(sheath, pose, outer0.subtract(d0.scale(.10)), outer1.subtract(d1.scale(.10)), outer1, outer0,
                    BioGrandMaterial.argb(0xffcc72, heat * edge, outer0));
            if (i % 4 < 2) {
                quad(sheath, pose, inner0, inner1, inner1.add(d1.scale(.065)), inner0.add(d0.scale(.065)),
                        BioGrandMaterial.argb(0xf09869, edge * .44f, inner0));
            }
            if (i % 8 == 0) {
                Vec3 tip = outer0.lerp(inner0, .73).add(0, .12, 0);
                Vec3 across = new Vec3(-d0.z, 0, d0.x).scale(.26);
                Vec3 heel = outer0.lerp(inner0, .24).add(0, .12, 0);
                int gold = BioGrandMaterial.argb(0xffc17b, edge * heat, tip);
                quadGrad(sheath, pose, heel.add(across), tip, heel.subtract(across), heel.lerp(tip, .28),
                        gold, BioGrandMaterial.argb(0xda702c, 0, heel));
            }
        }

        // The three bronze feet carry the silhouette even when the belly is open in the interior view.
        for (int leg = 0; leg < 3; leg++) {
            double ang = leg * (2.0 * Math.PI / 3.0) + .52;
            Vec3 radial = new Vec3(Math.cos(ang), 0, Math.sin(ang));
            Vec3 tang = new Vec3(-radial.z, 0, radial.x);
            Vec3 foot = groundCenterCamRel.add(radial.scale(bellyR * 1.13)).add(0, .28, 0);
            Vec3 knee = groundCenterCamRel.add(radial.scale(bellyR * 1.09)).add(0, .98, 0);
            Vec3 root = groundCenterCamRel.add(radial.scale(bellyR * .94)).add(0, 1.59, 0);
            float clearance = nearCameraFade(knee);
            boolean openFoot = knee.lengthSqr() < 10.24;
            var bronzeBuffer = openFoot ? sheath : solid;
            int bronze = BioGrandMaterial.shadeAnalytical(radial.x, .55, radial.z, knee, 0xaf7749, 0xf2cc86, 1.82,
                    openFoot ? .42f * clearance : 1f);
            int dark = BioGrandMaterial.shadeAnalytical(-radial.x, .22, -radial.z, knee, 0x412b27, 0x765340, 1.22,
                    openFoot ? .31f * clearance : 1f);
            Vec3 shin = knee.subtract(foot).normalize();
            Vec3 thigh = root.subtract(knee).normalize();
            double scale = Mth.clamp(bellyR * .074, .28, inside ? .63 : .92);
            drawOrientedSlab(bronzeBuffer, pose, foot.add(0, -.08, 0), radial, tang, up,
                    scale * .84, .18, scale * .94, bronze, dark, dark);
            drawOrientedSlab(bronzeBuffer, pose, foot.lerp(knee, .5), shin, tang, shin.cross(tang),
                    scale * .54, scale * .40, foot.distanceTo(knee) * .5 + .08, bronze, dark, dark);
            drawOrientedSlab(bronzeBuffer, pose, knee.lerp(root, .5), thigh, tang, thigh.cross(tang),
                    scale * .64, scale * .52, knee.distanceTo(root) * .5 + .08, bronze, bronze, dark);
        }

        Vec3 neck = groundCenterCamRel.add(0, lidHeight - .35, 0);
        Vec3 lid = groundCenterCamRel.add(0, lidHeight + .67 + .16 * Math.sin(age * .12), 0);
        Vec3 crown = lid.add(0, .54, 0);
        for (int i = 0; i < 8; i++) {
            double a0 = i * Math.PI * .25, a1 = (i + 1) * Math.PI * .25;
            Vec3 d0 = new Vec3(Math.cos(a0), 0, Math.sin(a0));
            Vec3 d1 = new Vec3(Math.cos(a1), 0, Math.sin(a1));
            Vec3 radial = d0.add(d1).normalize();
            Vec3 b0 = groundCenterCamRel.add(d0.scale(bellyR * .94)).add(0, .41, 0);
            Vec3 b1 = groundCenterCamRel.add(d1.scale(bellyR * .94)).add(0, .41, 0);
            Vec3 m0 = groundCenterCamRel.add(d0.scale(bellyR)).add(0, 1.07, 0);
            Vec3 m1 = groundCenterCamRel.add(d1.scale(bellyR)).add(0, 1.07, 0);
            Vec3 vent = m0.lerp(m1, .5);
            float aperture = alpha * nearCameraFade(vent);
            int trim = BioGrandMaterial.argb(0xf5af67, aperture * .84f, vent);
            if (!inside && vent.lengthSqr() > 10.24) {
                int bronze = BioGrandMaterial.shadeAnalytical(radial.x, .42, radial.z, vent, 0x54332b, 0xb47955, 1.43, 1f);
                quad(solid, pose, b0, b1, m1, m0, bronze);
            }
            quad(sheath, pose, b0, b1, b1.add(0, .055, 0), b0.add(0, .055, 0), trim);
            quad(sheath, pose, m0, m1, m1.add(0, .068, 0), m0.add(0, .068, 0), trim);
            Vec3 vL = m0.lerp(m1, .42).add(radial.scale(.055)).add(0, -.22, 0);
            Vec3 vR = m0.lerp(m1, .58).add(radial.scale(.055)).add(0, -.22, 0);
            BioCosmicShaders.quadVolumetricPlasma(buffers, pose,
                    vL, vR, vR.add(0, .32, 0), vL.add(0, .32, 0), 0f, 0f, 1f, 1f,
                    0xffbd65, 0xa95537, aperture * .78f);

            // The narrow lip and the raised roof have a real open space between them.
            Vec3 rim0 = neck.add(d0.scale(bellyR * .93));
            Vec3 rim1 = neck.add(d1.scale(bellyR * .93));
            Vec3 roof0 = lid.add(d0.scale(bellyR * .63));
            Vec3 roof1 = lid.add(d1.scale(bellyR * .63));
            int mouth = BioGrandMaterial.argb(0xffd188, .84f * alpha * nearCameraFade(rim0.lerp(rim1, .5)), rim0);
            quad(sheath, pose, rim0, rim1, rim1.add(0, .072, 0), rim0.add(0, .072, 0), mouth);
            quad(sheath, pose, rim0, rim1, rim1.subtract(d1.scale(.16)), rim0.subtract(d0.scale(.16)), mouth);
            int roof = BioGrandMaterial.shadeAnalytical(radial.x, .72, radial.z, roof0, 0x684457, 0xc68668, 1.55,
                    inside ? .20f * alpha : 1f);
            quad(inside ? sheath : solid, pose, roof0, roof1, crown, crown, roof);
            Vec3 eave = roof0.lerp(roof1, .5);
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(roof0, eave, roof1),
                    .065, .034, 0xbb723c, 0x472337, 0xffd395, .73f * alpha);
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(roof0, roof0.lerp(crown, .50), crown),
                    .063, .039, 0xa65b3b, 0x452639, 0xfccd91, .68f * alpha);
        }

        for (int handle : new int[]{0, 1}) {
            Vec3 radial = new Vec3(0, 0, handle == 0 ? 1 : -1);
            Vec3 tang = new Vec3(radial.z, 0, 0);
            Vec3 base = groundCenterCamRel.add(radial.scale(bellyR * .95)).add(0, 1.08, 0);
            Vec3 hoop = base.add(radial.scale(.50)).add(0, .77, 0);
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose,
                    List.of(base.add(tang.scale(.7)), hoop.add(tang.scale(.46)), hoop.subtract(tang.scale(.46)), base.subtract(tang.scale(.7))),
                    .067, .053, 0xa2633f, 0x512934, 0xe1a46c, alpha * .79f);
        }
        sculptedSphere(buffers, pose, crown.add(0, .11, 0), .26, 4, 8, 0xad6c51, 0xffd08e, false, false, alpha);
    }

    /**
     * Alice Anotherbible (T6): Deep-Recessed 3D Architectural Doorframe (`0.54m` jamb & lintel depth,
     * molded entablature crown, stepped threshold sill, hinged door leaf, and spatial portal).
     */
    public static void sculptedArchitecturalDoor(MultiBufferSource buffers, PoseStack.Pose pose,
                                                 Vec3 baseCamRel, Vec3 towardOther, float opening,
                                                 boolean passable, int frameRgb, int portalRgb, float alpha) {
        float effAlpha = alpha * nearCameraFade(baseCamRel);
        if (effAlpha <= 0.02f) return;

        Vec3 fwd = towardOther.multiply(1, 0, 1);
        if (fwd.lengthSqr() < 1e-4) fwd = new Vec3(0, 0, 1);
        else fwd = fwd.normalize();
        Vec3 right = new Vec3(-fwd.z, 0, fwd.x).normalize();
        Vec3 up = new Vec3(0, 1, 0);

        var solid = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);
        int frameLit = BioGrandMaterial.shadeAnalytical(fwd.x, 0.55, fwd.z, baseCamRel, frameRgb, 0xffffff, 2.1, 1.0f);
        int frameSide = BioGrandMaterial.shadeAnalytical(right.x, 0.35, right.z, baseCamRel, frameRgb, 0x2b1e14, 1.8, 1.0f);
        int revealDark = BioGrandMaterial.shadeAnalytical(-fwd.x, 0.2, -fwd.z, baseCamRel, 0x1c1529, frameRgb, 1.5, 1.0f);
        int sillCol = BioGrandMaterial.shadeAnalytical(0, 1, 0, baseCamRel, 0xd8d2c5, 0xffffff, 1.7, 1.0f);

        double innerHalfW = ApexArtsManager.ALICE_DOOR_HALF_WIDTH;
        double jambThick = 0.16;
        double jambDepth = 0.27; // 0.54m total 3D architectural thickness!
        double doorH = ApexArtsManager.ALICE_DOOR_HEIGHT;

        // 1. Stepped Stone/Brass Threshold Sill anchored to ground
        drawOrientedSlab(solid, pose, baseCamRel.add(up.scale(0.06)), fwd, right, up,
                innerHalfW + jambThick * 2.3, 0.06, jambDepth * 1.25, sillCol, frameSide, revealDark);

        // 2. Deep Left & Right 3D Jamb Pillars (`门框立柱`)
        for (int sign : new int[]{-1, 1}) {
            Vec3 jambCenter = baseCamRel.add(right.scale(sign * (innerHalfW + jambThick))).add(up.scale(doorH * 0.5 + 0.06));
            drawOrientedSlab(solid, pose, jambCenter, fwd, right, up,
                    jambThick, doorH * 0.5, jambDepth, frameLit, frameSide, revealDark);
        }

        // 3. Molded Lintel & Pediment Entablature Crown (`门楣挑檐`)
        Vec3 lintel = baseCamRel.add(up.scale(doorH + 0.20));
        drawOrientedSlab(solid, pose, lintel, fwd, right, up,
                innerHalfW + jambThick * 2.4, 0.15, jambDepth * 1.18, frameLit, frameSide, revealDark);
        drawOrientedSlab(solid, pose, lintel.add(up.scale(0.20)), fwd, right, up,
                innerHalfW + jambThick * 2.7, 0.06, jambDepth * 1.32, sillCol, frameLit, frameSide);

        // The threshold's light turns on with the server transfer window and its per-door exit bit.
        var veil = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        Vec3 threshold = baseCamRel.add(0, .13, 0);
        Vec3 left = threshold.subtract(right.scale(innerHalfW));
        Vec3 lowerRight = threshold.add(right.scale(innerHalfW));
        int thresholdColor = BioGrandMaterial.argb(passable ? 0xffebbd : 0xaf745c,
                effAlpha * (passable ? .89f : .30f), threshold);
        quad(veil, pose, left.subtract(fwd.scale(.12)), lowerRight.subtract(fwd.scale(.12)),
                lowerRight.add(fwd.scale(.12)), left.add(fwd.scale(.12)), thresholdColor);
        if (passable) {
            Vec3 portalTop = up.scale(doorH - .13);
            BioCosmicShaders.quadCosmicPortal(buffers, pose,
                    left, lowerRight, lowerRight.add(portalTop), left.add(portalTop),
                    0f, 0f, 1f, 1f, portalRgb, frameRgb, effAlpha * .29f);
            for (int side : new int[]{-1, 1}) {
                Vec3 jamb = threshold.add(right.scale(side * (innerHalfW - .028)));
                Vec3 span = right.scale(.036);
                quad(veil, pose, jamb.subtract(span), jamb.add(span), jamb.add(portalTop).add(span),
                        jamb.add(portalTop).subtract(span), thresholdColor);
            }
        }

        // Retain a clear doorway at the server's trigger width when the leaf reaches its open pose.
        double ajar = Mth.clamp(opening, 0f, 1f) * (Math.PI * .53);
        Vec3 hinge = baseCamRel.subtract(right.scale(innerHalfW)).add(fwd.scale(jambDepth * 0.65)).add(up.scale(0.12));
        Vec3 leafRight = right.scale(Math.cos(ajar)).add(fwd.scale(Math.sin(ajar)));
        Vec3 leafNormal = fwd.scale(Math.cos(ajar)).subtract(right.scale(Math.sin(ajar)));
        double leafHalfW = innerHalfW * 0.974;
        Vec3 leafCenter = hinge.add(leafRight.scale(leafHalfW)).add(up.scale((doorH - 0.12) * 0.5));
        int leafCol = BioGrandMaterial.shadeAnalytical(leafNormal.x, 0.35, leafNormal.z, leafCenter, frameRgb, 0xfff5d6, 2.0, 1.0f);
        drawOrientedSlab(solid, pose, leafCenter, leafNormal, leafRight, up,
                leafHalfW, (doorH - 0.12) * 0.5, 0.045, leafCol, frameSide, revealDark);
        // Brass doorknob on ajar leaf
        Vec3 knob = hinge.add(leafRight.scale(leafHalfW * 1.72)).add(up.scale(1.05)).add(leafNormal.scale(0.07));
        drawOrientedSlab(solid, pose, knob, leafNormal, leafRight, up, 0.045, 0.045, 0.055, sillCol, sillCol, sillCol);
    }

    public static void coronzonAnchorBreak(MultiBufferSource buffers, PoseStack.Pose pose,
                                            Vec3 ground, int seed, float t, float alpha) {
        Vec3 up = new Vec3(0, 1, 0);
        Vec3 foot = ground.add(0, .12, 0);
        double radius = .46 + 1.85 * Math.sqrt(t);
        cosmicPlanetaryRing(buffers, pose, foot, up, radius * .82, radius, .05,
                20, t * .70f, 0x7b1939, 0xffb786, false, alpha * .88f);
        var ink = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        float flash = 1f - Mth.clamp(t * 2.9f, 0f, 1f);
        if (flash > .01f) {
            Vec3 point = ground.add(0, 2.35, 0);
            fractalLightningTree(buffers, pose, foot, point, .29, seed, 0xff6290, 0x532552, 0xffdeb0,
                    t * 8f, flash * .92f);
        }
        for (int i = 0; i < 9; i++) {
            double angle = seed * .013 + i * (2.0 * Math.PI / 9);
            Vec3 radial = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            Vec3 tangent = new Vec3(-radial.z, 0, radial.x);
            double rise = Math.max(.05, .33 + i * .13 + t * 2.4 - 3.9 * t * t);
            Vec3 center = ground.add(radial.scale(.18 + t * (1.2 + i % 3 * .38))).add(0, rise, 0);
            Vec3 axis = up.scale(.60).add(radial.scale(i % 2 == 0 ? .48 : -.48)).normalize();
            Vec3 top = center.add(axis.scale(.26));
            Vec3 bottom = center.subtract(axis.scale(.23));
            int hot = BioGrandMaterial.argb(0xffbd94, alpha * nearCameraFade(center), top);
            int ash = BioGrandMaterial.argb(0x571d38, alpha * .79f * nearCameraFade(center), center);
            quadGrad(ink, pose, bottom, center.subtract(tangent.scale(.12)), top, center.add(tangent.scale(.12)),
                    ash, hot);
        }
    }

    /**
     * Coronzon (T6): 3D Peripheral Abyss Anchor Obelisk Pylon + Taut or Fracturing Segmented Chain
     * (`深渊锚柱与分段崩解锁链`, zero camera-blocking center discs!).
     */
    public static void sculptedAbyssPylonAndChain(MultiBufferSource buffers, PoseStack.Pose pose,
                                                  Vec3 pylonGroundCamRel, Vec3 crownAnchorCamRel,
                                                  float age, float alpha) {
        float effAlpha = alpha * nearCameraFade(pylonGroundCamRel);
        if (effAlpha <= 0.02f) return;

        var solid = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);
        Vec3 up = new Vec3(0, 1, 0);
        Vec3 fwd = new Vec3(1, 0, 0);
        Vec3 right = new Vec3(0, 0, 1);

        int obCol = BioGrandMaterial.shadeAnalytical(0.4, 0.7, 0.3, pylonGroundCamRel, 0x2b123a, 0xd05674, 1.65, 1.0f);
        int crimsonEdge = BioGrandMaterial.shadeAnalytical(0.6, 0.5, 0.2, pylonGroundCamRel,
                0x8c2d44, 0xc68e68, 1.62, 1.0f);

        // 1. 3D Tapered Obsidian-Crimson Abyss Anchor Obelisk at perimeter node
        drawOrientedSlab(solid, pose, pylonGroundCamRel.add(0, 0.35, 0), fwd, right, up, 0.52, 0.35, 0.52, obCol, obCol, obCol);
        double shaftH = 1.45;
        drawOrientedSlab(solid, pose, pylonGroundCamRel.add(0, 0.70 + shaftH, 0), fwd, right, up, 0.28, shaftH, 0.28, obCol, crimsonEdge, obCol);
        cosmicPlanetaryRing(buffers, pose, pylonGroundCamRel.add(0, 0.12, 0), up,
                1.06, 1.34, 0.10, 12, age * 0.04f, 0x771b3b, 0xcc8a63, true, effAlpha * .74f);

        // 2. Segmented 3D Chain Links from Obelisk Tip to High-Altitude Qliphoth Seal Ring
        Vec3 start = pylonGroundCamRel.add(0, 0.70 + shaftH * 2.0, 0);
        Vec3 delta = crownAnchorCamRel.subtract(start);
        double len = delta.length();
        if (len < 0.8) return;
        Vec3 dir = delta.scale(1.0 / len);
        Vec3 u = orthoA(dir);
        Vec3 w = dir.cross(u).normalize();

        int links = Math.max(6, Math.min(18, (int) (len / 1.35)));
        var transparent = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);

        for (int k = 0; k < links; k++) {
            double q0 = (double) k / links;
            double q1 = (double) (k + 0.82) / links;
            Vec3 mid = start.lerp(crownAnchorCamRel, 0.5 * (q0 + q1));
            Vec3 crossAxis = (k % 2 == 0) ? u : w;
            float opacity = nearCameraFade(mid);
            VertexConsumer link = opacity > .99f ? solid : transparent;
            int linkMetal = BioGrandMaterial.shadeAnalytical(u.x, 0.6, u.z, mid, 0x984156, 0xc2876e, 1.52, opacity);
            int linkDark = BioGrandMaterial.shadeAnalytical(-u.x, 0.2, -u.z, mid, 0x260c1a, 0x713448, 1.32, opacity);
            Vec3 thickAxis = dir.cross(crossAxis).normalize();
            double length = Math.min(.54, len / links * .37);
            for (int side : new int[]{-1, 1}) {
                drawOrientedSlab(link, pose, mid.add(crossAxis.scale(side * 0.10)), dir, crossAxis, thickAxis,
                        0.030, 0.034, length, linkMetal, linkDark, linkDark);
                drawOrientedSlab(link, pose, mid.add(dir.scale(side * length)), crossAxis, dir, thickAxis,
                        0.029, 0.034, 0.10, linkMetal, linkDark, linkDark);
            }
        }
    }

    /** Oriented 3D box helper (half-extents along right, up, fwd). */
    public static void drawOrientedSlab(VertexConsumer solid, PoseStack.Pose pose,
                                        Vec3 center, Vec3 fwd, Vec3 right, Vec3 up,
                                        double hr, double hu, double hf,
                                        int frontBackCol, int sideCol, int topBotCol) {
        Vec3 r = right.scale(hr), u = up.scale(hu), f = fwd.scale(hf);
        Vec3 p000 = center.subtract(r).subtract(u).subtract(f);
        Vec3 p100 = center.add(r).subtract(u).subtract(f);
        Vec3 p110 = center.add(r).add(u).subtract(f);
        Vec3 p010 = center.subtract(r).add(u).subtract(f);

        Vec3 p001 = center.subtract(r).subtract(u).add(f);
        Vec3 p101 = center.add(r).subtract(u).add(f);
        Vec3 p111 = center.add(r).add(u).add(f);
        Vec3 p011 = center.subtract(r).add(u).add(f);

        quad(solid, pose, p001, p101, p111, p011, frontBackCol);
        quad(solid, pose, p100, p000, p010, p110, frontBackCol);
        quad(solid, pose, p000, p001, p011, p010, sideCol);
        quad(solid, pose, p101, p100, p110, p111, sideCol);
        quad(solid, pose, p011, p111, p110, p010, topBotCol);
        quad(solid, pose, p000, p100, p101, p001, topBotCol);
    }

    /**
     * 3D Openwork Carved Dragon Jade Disc ("镂空蟠龙玉璧") with octagonal outer jade ring, central aperture,
     * and 4 diagonal carved dragon bridge spokes.
     */
    public static void openworkJadeDisc(MultiBufferSource buffers, PoseStack.Pose pose,
                                        Vec3 centerCamRel, Vec3 facing, double radius, float spinRad,
                                        int jadeRgb, int goldRimRgb) {
        float fade = nearCameraFade(centerCamRel);
        if (fade <= 0.05f) return;
        Vec3 n = facing.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : facing.normalize();
        Vec3 e1 = orthoA(n);
        Vec3 e2 = n.cross(e1).normalize();
        cosmicPlanetaryRing(buffers, pose, centerCamRel, n, radius * 0.46, radius, radius * 0.14,
                16, spinRad, jadeRgb, goldRimRgb, true, fade);
        cosmicPlanetaryRing(buffers, pose, centerCamRel, n, radius * 0.20, radius * 0.30, radius * 0.16,
                12, -spinRad, goldRimRgb, 0xffffff, true, fade);
        var solid = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);
        int spokeCol = BioGrandMaterial.shadeAnalytical(n.x, n.y, n.z, centerCamRel, goldRimRgb, 0xffffff, 2.4, fade);
        for (int k = 0; k < 4; k++) {
            double ang = spinRad + k * (Math.PI * 0.5);
            Vec3 dir = e1.scale(Math.cos(ang)).add(e2.scale(Math.sin(ang)));
            Vec3 perp = e1.scale(-Math.sin(ang)).add(e2.scale(Math.cos(ang))).scale(radius * 0.055);
            Vec3 a = centerCamRel.add(dir.scale(radius * 0.26));
            Vec3 b = centerCamRel.add(dir.scale(radius * 0.48));
            quad(solid, pose, a.subtract(perp), a.add(perp), b.add(perp), b.subtract(perp), spokeCol);
        }
    }

    /**
     * Sleek, Open-Framed 3D Sculpted 5-Finger Buddha Mudra Palm + Wrist Lotus Cuff.
     * Uses an open lotus-ring palm center & spaced 3-joint fingers so it never turns into a camera-blocking blob!
     */
    public static void sculptedBuddhaPalm(MultiBufferSource buffers, PoseStack.Pose pose,
                                          Vec3 palmCenterCamRel, Vec3 strikeDir, double palmScale,
                                          int bronzeGoldRgb, int highlightRgb) {
        if (palmCenterCamRel.lengthSqr() < 3.6) return; // Never smother near-camera view!
        float fade = nearCameraFade(palmCenterCamRel);
        Vec3 fwd = strikeDir.lengthSqr() < 1e-4 ? new Vec3(0, -1, 0) : strikeDir.normalize();
        Vec3 right = orthoA(fwd);
        Vec3 dorsal = fwd.cross(right).normalize();

        // Open lotus wrist cuff & hollow mudra palm ring (preserves sightlines right through the palm!)
        cosmicPlanetaryRing(buffers, pose, palmCenterCamRel.subtract(fwd.scale(palmScale * 0.42)),
                fwd, palmScale * 0.30, palmScale * 0.50, palmScale * 0.12,
                16, 0f, bronzeGoldRgb, highlightRgb, true, fade);
        cosmicPlanetaryRing(buffers, pose, palmCenterCamRel,
                dorsal, palmScale * 0.16, palmScale * 0.38, palmScale * 0.14,
                12, 0f, bronzeGoldRgb, highlightRgb, true, fade);

        // 5 distinctly spaced, slender 3-jointed sculpted mudra fingers
        for (int f = -2; f <= 2; f++) {
            double spread = f * 0.30;
            Vec3 fDir = fwd.add(right.scale(spread)).add(dorsal.scale(f == 0 ? 0.14 : (f == -2 ? 0.22 : -0.04))).normalize();
            Vec3 base = palmCenterCamRel.add(right.scale(f * palmScale * 0.21)).add(fwd.scale(palmScale * 0.28));
            Vec3 mid = base.add(fDir.scale(palmScale * 0.34));
            Vec3 tip = mid.add(fDir.add(dorsal.scale(-0.14)).normalize().scale(palmScale * 0.28));
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(base, mid, tip),
                    palmScale * 0.075, palmScale * 0.065, bronzeGoldRgb, 0x5c3811, highlightRgb, fade);
        }
    }

    /**
     * Sculpted Multi-Facet 3D Dragon Skull (cranium, tapered snout, twin horns, and open lower fang jaw).
     */
    public static void sculptedDragonHead(MultiBufferSource buffers, PoseStack.Pose pose,
                                          Vec3 headBaseCamRel, Vec3 heading, Vec3 upVec, double scale,
                                          int scaleRgb, int hornRgb) {
        float fade = nearCameraFade(headBaseCamRel);
        Vec3 fwd = heading.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : heading.normalize();
        Vec3 right = fwd.cross(upVec).lengthSqr() < 1e-4 ? orthoA(fwd) : fwd.cross(upVec).normalize();
        Vec3 up = right.cross(fwd).normalize();

        Vec3 cranium = headBaseCamRel.add(up.scale(0.18 * scale));
        Vec3 snoutMid = cranium.add(fwd.scale(0.65 * scale)).add(up.scale(0.06 * scale));
        Vec3 snoutTip = snoutMid.add(fwd.scale(0.55 * scale)).subtract(up.scale(0.08 * scale));
        SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(cranium, snoutMid, snoutTip),
                0.40 * scale, 0.26 * scale, scaleRgb, 0x1a1d2b, hornRgb, fade);

        Vec3 jawHinge = headBaseCamRel.subtract(up.scale(0.12 * scale));
        Vec3 jawTip = jawHinge.add(fwd.scale(0.96 * scale)).subtract(up.scale(0.38 * scale));
        SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(jawHinge, jawHinge.lerp(jawTip, 0.55), jawTip),
                0.28 * scale, 0.16 * scale, scaleRgb, 0x141622, hornRgb, fade * 0.96f);

        for (int s : new int[]{-1, 1}) {
            Vec3 hornRoot = cranium.add(right.scale(s * 0.24 * scale)).add(up.scale(0.14 * scale));
            Vec3 hornTip = hornRoot.subtract(fwd.scale(0.72 * scale)).add(right.scale(s * 0.36 * scale)).add(up.scale(0.52 * scale));
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(hornRoot, hornRoot.lerp(hornTip, 0.5), hornTip),
                    0.10 * scale, 0.08 * scale, hornRgb, scaleRgb, 0xffffff, fade);
        }
    }

    public static void voronoiConceptShatter(MultiBufferSource buffers, PoseStack.Pose pose,
                                             Vec3 centerCamRel, double radius, int shardCount,
                                             int refractionRgb, float t, float alpha) {
        voronoiConceptShatter(buffers, pose, centerCamRel, radius, shardCount, refractionRgb, t, alpha, false);
    }

    public static void voronoiConceptShatter(MultiBufferSource buffers, PoseStack.Pose pose,
                                             Vec3 centerCamRel, double radius, int shardCount,
                                             int refractionRgb, float t, float alpha, boolean conceptInverse) {
        float effAlpha = alpha * nearCameraFade(centerCamRel) * 0.78f;
        if (effAlpha <= 0.01f) return;
        float vBias = conceptInverse ? 2.0f : 0.0f;
        double expandR = radius * (0.42 + 0.78 * Math.sqrt(Mth.clamp(t * 1.8, 0.0, 1.0)));
        int bands = 4, segs = 10;
        for (int i = 0; i < bands; i++) {
            double v0 = (double) i / bands, v1 = (double) (i + 1) / bands;
            double p0 = (v0 - 0.5) * Math.PI, p1 = (v1 - 0.5) * Math.PI;
            for (int j = 0; j < segs; j++) {
                if ((i + j) % 3 != 0) continue; // Sparse faceted shards so hit character stays crisp inside!
                double u0 = (double) j / segs, u1 = (double) (j + 1) / segs;
                double a0 = u0 * 2.0 * Math.PI + t * 1.4, a1 = u1 * 2.0 * Math.PI + t * 1.4;
                Vec3 q00 = centerCamRel.add(Math.cos(p0) * Math.cos(a0) * expandR, Math.sin(p0) * expandR, Math.cos(p0) * Math.sin(a0) * expandR);
                Vec3 q10 = centerCamRel.add(Math.cos(p0) * Math.cos(a1) * expandR, Math.sin(p0) * expandR, Math.cos(p0) * Math.sin(a1) * expandR);
                Vec3 q11 = centerCamRel.add(Math.cos(p1) * Math.cos(a1) * expandR, Math.sin(p1) * expandR, Math.cos(p1) * Math.sin(a1) * expandR);
                Vec3 q01 = centerCamRel.add(Math.cos(p1) * Math.cos(a0) * expandR, Math.sin(p1) * expandR, Math.cos(p1) * Math.sin(a0) * expandR);
                BioCosmicShaders.quadRefraction(buffers, pose, q00, q10, q11, q01,
                        (float) u0, (float) v0 + vBias, (float) u1, (float) v1 + vBias, refractionRgb, effAlpha * 0.72f);
            }
        }
        for (int k = 0; k < shardCount; k++) {
            double az = k * 2.399963 + t * 2.1;
            double el = ((k % 5) - 2) * 0.32;
            Vec3 dir = new Vec3(Math.cos(el) * Math.cos(az), Math.sin(el), Math.cos(el) * Math.sin(az));
            Vec3 pos = centerCamRel.add(dir.scale(expandR * (0.72 + (k % 3) * 0.22)));
            Vec3 u = orthoA(dir).scale(0.24 * (1.0 - t * 0.45));
            Vec3 w = dir.cross(u).normalize().scale(0.18 * (1.0 - t * 0.45));
            BioCosmicShaders.quadRefraction(buffers, pose,
                    pos.subtract(u), pos.add(w), pos.add(u), pos.subtract(w),
                    0f, vBias, 1f, 1f + vBias, 0xffffff, effAlpha);
        }
    }

    /** 3D Supersonic Mach Shockwave Cone / Frustum (toned-down near-camera glare). */
    public static void machShockCone(MultiBufferSource buffers, PoseStack.Pose pose,
                                     Vec3 apexCamRel, Vec3 axis, double length, double rNear, double rFar,
                                     int segments, int solidRimRgb, int sheathRgb, int coreRgb, float alpha) {
        float effAlpha = alpha * nearCameraFade(apexCamRel);
        if (effAlpha <= 0.01f || length <= 0.02) return;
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

            Vec3 lip0 = apexCamRel.lerp(f0, 0.12);
            Vec3 lip1 = apexCamRel.lerp(f1, 0.12);
            int cLip = BioGrandMaterial.shadeAnalytical(radial0.x, radial0.y, radial0.z, n0, solidRimRgb, coreRgb, 2.0, 1.0f);
            quad(solid, pose, n0, n1, lip1, lip0, cLip);

            int cFront = BioGrandMaterial.argb(sheathRgb, effAlpha * 0.56f, n0);
            int cBack = BioGrandMaterial.argb(sheathRgb, effAlpha * 0.05f, f0);
            quadGrad(sheath, pose, n0, n1, f1, f0, cFront, cBack);

            if (core != null) {
                int cCoreFront = BioGrandMaterial.argb(coreRgb, effAlpha * 0.62f, n0);
                int cCoreBack = BioGrandMaterial.argb(coreRgb, 0.0f, f0);
                Vec3 mid0 = n0.lerp(f0, 0.42), mid1 = n1.lerp(f1, 0.42);
                quadGrad(core, pose, n0, n1, mid1, mid0, cCoreFront, cCoreBack);
            }
        }
    }

    public static void railgunFocusCoils(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 hand,
                                         Vec3 axis, double scale, float charge, float age) {
        // Opaque machined arcs provide the readable edge even at low quality, with open space around the coin.
        boolean close = hand.lengthSqr() < 2.56;
        var metal = buffers.getBuffer(close ? BioGrandMaterial.DARK_SHEATH : BioGrandMaterial.IRIS_SOLID_SCULPT);
        Vec3 side = orthoA(axis);
        Vec3 up = axis.cross(side).normalize();
        float opacity = close ? .64f * nearCameraFade(hand) : 1f;
        for (int coil = 0; coil < 3; coil++) {
            float power = Mth.clamp((charge - (.11f + coil * .105f)) / .29f, 0f, 1f);
            if (power <= .06f) continue;
            Vec3 center = hand.add(axis.scale((.23 + coil * .66 + charge * .12) * scale));
            double radius = (.65 - coil * .06 - charge * .085) * scale;
            double width = (.052 + .058 * power) * scale;
            Vec3 depth = axis.scale((.055 + .095 * power) * scale);
            double spin = age * (coil % 2 == 0 ? .26 : -.31) + coil * .70;
            int core = BioGrandMaterial.argb(coil == 2 ? 0x90dfff : 0x68b9ef, opacity, center);
            int edge = BioGrandMaterial.argb(0x254d88, opacity, center);
            int span = 24 / (coil + 2);
            for (int segment = 0; segment < 24; segment++) {
                if (segment % span >= span - 2) continue;
                double a = spin + segment * Math.PI / 12;
                double b = spin + (segment + 1) * Math.PI / 12;
                Vec3 radial0 = side.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
                Vec3 radial1 = side.scale(Math.cos(b)).add(up.scale(Math.sin(b)));
                Vec3 r0 = center.add(radial0.scale(radius));
                Vec3 r1 = center.add(radial1.scale(radius));
                quadGrad(metal, pose, r0.subtract(radial0.scale(width)), r1.subtract(radial1.scale(width)),
                        r1, r0, core, edge);
                quadGrad(metal, pose, r0, r1, r1.subtract(depth), r0.subtract(depth), edge, core);
            }
        }
    }

    public static void railgunWakeFins(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 origin,
                                       Vec3 axis, double distance, float t, float alpha) {
        if (distance < .45 || t >= .72f) return;
        var ink = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        Vec3 side = orthoA(axis);
        Vec3 up = axis.cross(side).normalize();
        double front = Math.min(distance, 10.0 + t * 6.0);
        double lift = .82 + t * .46;
        for (int i = 0; i < 4; i++) {
            double angle = i * Math.PI / 2 + .48 + t * .25;
            Vec3 radial = side.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
            Vec3 p0 = origin.add(axis.scale(front * .03)).add(radial.scale(.17));
            Vec3 p1 = origin.add(axis.scale(front * .24)).add(radial.scale(lift));
            Vec3 p2 = origin.add(axis.scale(front * .64)).add(radial.scale(lift * .67));
            Vec3 p3 = origin.add(axis.scale(front)).add(radial.scale(.13));
            Vec3 inward = radial.scale(.14);
            int core = BioGrandMaterial.argb(0xb6e8ff, alpha * .83f * nearCameraFade(p1), p1);
            int edge = BioGrandMaterial.argb(0x3769c4, alpha * .48f * nearCameraFade(p1), p1);
            quadGrad(ink, pose, p0, p0, p1, p1.subtract(inward), core, edge);
            quadGrad(ink, pose, p1.subtract(inward), p2.subtract(inward.scale(.55)), p2, p1, core, edge);
            quadGrad(ink, pose, p2.subtract(inward.scale(.55)), p2, p3, p3, core,
                    BioGrandMaterial.argb(0x6d92cc, 0, p3));
        }
    }

    /** 3D Multi-Sided Volumetric Energy Beam Tube with camera-safe muzzle attenuation. */
    public static void prismaticBeamTube(MultiBufferSource buffers, PoseStack.Pose pose,
                                         Vec3 fromCamRel, Vec3 toCamRel, double coreRadius, double jacketRadius,
                                         int sides, int solidRgb, int sheathRgb, int coreRgb, float phase, float alpha) {
        Vec3 delta = toCamRel.subtract(fromCamRel);
        double len = delta.length();
        if (len < 0.05 || alpha <= 0.01f) return;
        Vec3 fwd = delta.scale(1.0 / len);
        Vec3 u = orthoA(fwd);
        Vec3 w = fwd.cross(u).normalize();
        Vec3 nearest=fromCamRel.add(fwd.scale(Mth.clamp(-fromCamRel.dot(fwd),0,len)));
        int facets=Math.max(6,effectBudget(sides,nearest));
        double solidScale=.37+.63*Math.sqrt(Mth.clamp(alpha,0,1));

        var solid = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);
        var sheath = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        boolean glow = BioGrandMaterial.glowEnabled();
        double coreRad = (glow ? 0.68 : 1.0) * coreRadius * solidScale;

        int spanSlices = Math.max(1, Math.min(24, (int) Math.ceil(len / 4.0)));
        for (int s = 0; s < spanSlices; s++) {
            double q0 = (double) s / spanSlices;
            double q1 = (double) (s + 1) / spanSlices;
            Vec3 c0 = fromCamRel.lerp(toCamRel, q0);
            Vec3 c1 = fromCamRel.lerp(toCamRel, q1);
            Vec3 mid=c0.lerp(c1,.5);
            float sliceAlpha = alpha * Math.min(nearCameraFade(c0), nearCameraFade(c1));
            for (int i = 0; i < facets; i++) {
                double a0 = (i * 2.0 * Math.PI) / facets;
                double a1 = ((i + 1) * 2.0 * Math.PI) / facets;
                Vec3 r0 = u.scale(Math.cos(a0)).add(w.scale(Math.sin(a0)));
                Vec3 r1 = u.scale(Math.cos(a1)).add(w.scale(Math.sin(a1)));

                int colSolid = glow
                        ? BioGrandMaterial.shadeAnalytical(r0.x, r0.y, r0.z, c0, coreRgb, 0xffffff, 1.4, 1.0f)
                        : BioGrandMaterial.shadeAnalytical(r0.x, r0.y, r0.z, c0, solidRgb, coreRgb, 1.8, 1.0f);
                quad(solid, pose, c0.add(r0.scale(coreRad)), c0.add(r1.scale(coreRad)),
                        c1.add(r1.scale(coreRad)), c1.add(r0.scale(coreRad)), colSolid);

                // The opaque core provides thickness. Only near-facing energy panels need blending.
                if(r0.add(r1).dot(mid)>.05)continue;
                int colSh0 = BioGrandMaterial.argb(sheathRgb, sliceAlpha * 0.28f, c0);
                int colSh1 = BioGrandMaterial.argb(sheathRgb, sliceAlpha * 0.28f, c1);
                quadGrad(sheath, pose, c0.add(r0.scale(jacketRadius)), c0.add(r1.scale(jacketRadius)),
                        c1.add(r1.scale(jacketRadius)), c1.add(r0.scale(jacketRadius)), colSh0, colSh1);

                double hr = coreRadius * 1.55;
                BioCosmicShaders.quadVolumetricPlasma(buffers, pose,
                        c0.add(r0.scale(hr)), c1.add(r0.scale(hr)),
                        c1.add(r1.scale(hr)), c0.add(r1.scale(hr)),
                        (float) (q0 * 3.0), (float) i / facets, (float) (q1 * 3.0), (float) (i + 1) / facets,
                        coreRgb, solidRgb, sliceAlpha * 0.78f);
            }
        }
        // Crossed volumetric plasma sheaths + camera-aligned soft glow spine so beams have smooth outer halo at any angle
        if (glow) {
            double haloR = jacketRadius * 1.42;
            Vec3 pu = u.scale(haloR);
            Vec3 pw = w.scale(haloR);
            BioCosmicShaders.quadVolumetricPlasma(buffers, pose,
                    fromCamRel.subtract(pu), fromCamRel.add(pu), toCamRel.add(pu), toCamRel.subtract(pu),
                    0f, 0f, (float) Math.max(1.0, len * 0.25), 1f, coreRgb, solidRgb, alpha * 0.64f);
            BioCosmicShaders.quadVolumetricPlasma(buffers, pose,
                    fromCamRel.subtract(pw), fromCamRel.add(pw), toCamRel.add(pw), toCamRel.subtract(pw),
                    0f, 0f, (float) Math.max(1.0, len * 0.25), 1f, coreRgb, solidRgb, alpha * 0.64f);
            BioFlipbookParticles.axialQuad(buffers, pose, fromCamRel, toCamRel, jacketRadius * 1.35,
                    BioFlipbookParticles.Atlas.STARDUST_GLOW, (phase * 0.25f) % 1.0f, solidRgb, alpha * 0.42f, true);
        }

        int coilPts = Math.max(8, Math.min(40, (int) (len * 1.3)));
        for (int strand = 0; strand < 2; strand++) {
            var pts = new ArrayList<Vec3>(coilPts + 1);
            double offset = strand * Math.PI;
            for (int i = 0; i <= coilPts; i++) {
                double q = (double) i / coilPts;
                double ang = q * len * 0.85 - phase * 6.0 + offset;
                double rad = jacketRadius * (1.10 + 0.22 * Math.sin(q * Math.PI));
                Vec3 p = fromCamRel.lerp(toCamRel, q)
                        .add(u.scale(Math.cos(ang) * rad))
                        .add(w.scale(Math.sin(ang) * rad));
                pts.add(p);
            }
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, pts, jacketRadius * 0.18, jacketRadius * 0.10,
                    solidRgb, sheathRgb, coreRgb, alpha * 0.68f);
        }
    }

    /** 3D Geodesic / Intersecting Steel-Wire Spatial Cutting Lattice with open sightline gaps. */
    public static void wireCageDome(MultiBufferSource buffers, PoseStack.Pose pose,
                                    Vec3 centerCamRel, double radius, int greatCircles, float spinPhase,
                                    int steelRgb, int glintRgb, float alpha) {
        float effAlpha = alpha * nearCameraFade(centerCamRel);
        if (radius <= 0.2 || effAlpha <= 0.01f) return;
        var solid = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);
        var hdr = BioGrandMaterial.glowEnabled() ? buffers.getBuffer(BioGrandMaterial.HDR_BRIGHT_CORE) : null;
        double wireHalf = Math.clamp(radius * 0.007, 0.015, 0.042);

        for (int c = 0; c < greatCircles; c++) {
            double tilt = 0.34 + (c * 1.18) % 1.30;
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
                if (p0.y < centerCamRel.y - radius * 0.12 && p1.y < centerCamRel.y - radius * 0.12) continue;

                Vec3 off = normal.scale(wireHalf);
                int col = BioGrandMaterial.shadeAnalytical(normal.x, normal.y, normal.z, p0, steelRgb, glintRgb, 2.6, 1.0f);
                quad(solid, pose, p0.subtract(off), p0.add(off), p1.add(off), p1.subtract(off), col);
                if (hdr != null && (i + c) % 4 == 0) {
                    int cGlint = BioGrandMaterial.argb(glintRgb, effAlpha * 0.58f, p0);
                    quad(hdr, pose, p0.subtract(off.scale(1.3)), p0.add(off.scale(1.3)),
                            p1.add(off.scale(1.3)), p1.subtract(off.scale(1.3)), cGlint);
                }
            }
        }
    }

    /** 3D Cross-Stigmata Canyon Slash Trench + Upturned Stone Shard Prisms (low profile at target for hit clarity). */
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
            float sliceFade = nearCameraFade(p0) * alpha;

            for (int sign : new int[]{-1, 1}) {
                Vec3 inner0 = p0.add(side.scale(sign * trenchHalfWidth * 0.25));
                Vec3 ridge0 = p0.add(side.scale(sign * trenchHalfWidth)).add(up.scale(crestHeight * 0.34 * env0));
                Vec3 outer0 = p0.add(side.scale(sign * trenchHalfWidth * 1.55));

                Vec3 inner1 = p1.add(side.scale(sign * trenchHalfWidth * 0.25));
                Vec3 ridge1 = p1.add(side.scale(sign * trenchHalfWidth)).add(up.scale(crestHeight * 0.34 * env1));
                Vec3 outer1 = p1.add(side.scale(sign * trenchHalfWidth * 1.55));

                int cIn = BioGrandMaterial.shadeAnalytical(-sign * side.x, 0.55, -sign * side.z, ridge0, 0x2c3038, bladeCoreRgb, 2.0, 1.0f);
                int cOut = BioGrandMaterial.shadeAnalytical(sign * side.x, 0.78, sign * side.z, ridge0, rockRgb, sheathRgb, 1.6, 1.0f);
                quad(solid, pose, inner0, ridge0, ridge1, inner1, cIn);
                quad(solid, pose, ridge0, outer0, outer1, ridge1, cOut);
            }

            Vec3 crest0 = p0.add(up.scale(crestHeight * (0.28 + 0.55 * env0)));
            Vec3 crest1 = p1.add(up.scale(crestHeight * (0.28 + 0.55 * env1)));
            int cSheath = BioGrandMaterial.argb(sheathRgb, sliceFade * 0.52f, crest0);
            quad(sheath, pose, p0, p1, crest1, crest0, cSheath);
            Vec3 core0 = p0.add(up.scale(crestHeight * 0.48 * env0));
            Vec3 core1 = p1.add(up.scale(crestHeight * 0.48 * env1));
            BioCosmicShaders.quadVolumetricPlasma(buffers, pose, p0, p1, core1, core0,
                    (float) i / slices, 0f, (float) (i + 1) / slices, 1f, bladeCoreRgb, sheathRgb, sliceFade * 0.70f);
        }
    }

    /** 3D Fractal Branching Lightning Spear / Arc Tree. */
    public static void fractalLightningTree(MultiBufferSource buffers, PoseStack.Pose pose,
                                            Vec3 fromCamRel, Vec3 toCamRel, double jitterAmp, int seed,
                                            int solidRgb, int sheathRgb, int coreRgb, float stepTime, float alpha) {
        Vec3 delta = toCamRel.subtract(fromCamRel);
        double len = delta.length();
        if (len < 0.15 || alpha <= 0.01f) return;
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
                double forkLen = Math.min(5.0, len * 0.24);
                for (int f = 1; f <= 4; f++) {
                    double fq = f / 4.0;
                    fork.add(pt.add(forkDir.scale(forkLen * fq))
                            .add(u.scale(Math.sin(f * 4.3 + stepTime) * jitterAmp * 0.42)));
                }
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, fork, 0.08, 0.045,
                        solidRgb, sheathRgb, coreRgb, alpha * 0.72f);
            }
        }
        SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, trunk, 0.14, 0.08,
                solidRgb, sheathRgb, coreRgb, alpha);
    }

    /** 3D Low-Profile Sanctuary Ring & Ground-Following Directional Route Chevrons. */
    public static void sanctuaryRingAndChevrons(MultiBufferSource buffers, PoseStack.Pose pose,
                                                Vec3 centerCamRel, double radius, boolean medicalCrosses,
                                                Vec3 routeEndCamRel, float age, int solidRgb, int sheathRgb,
                                                int coreRgb, float alpha) {
        float effAlpha = alpha * nearCameraFade(centerCamRel);
        if (effAlpha <= 0.01f) return;
        var solid = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);
        var sheath = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        var hdr = BioGrandMaterial.glowEnabled() ? buffers.getBuffer(BioGrandMaterial.HDR_BRIGHT_CORE) : null;

        int segs = 28;
        double wallH = Math.min(0.95, 0.35 + radius * 0.032); // Kept below waist height so characters stay crisp!
        for (int i = 0; i < segs; i++) {
            double a0 = (i * 2.0 * Math.PI) / segs + age * 0.03;
            double a1 = ((i + 1) * 2.0 * Math.PI) / segs + age * 0.03;
            Vec3 p0 = centerCamRel.add(Math.cos(a0) * radius, 0.05, Math.sin(a0) * radius);
            Vec3 p1 = centerCamRel.add(Math.cos(a1) * radius, 0.05, Math.sin(a1) * radius);

            if (i % 2 == 0) {
                int cRim = BioGrandMaterial.shadeAnalytical(Math.cos(a0), 0.65, Math.sin(a0), p0, solidRgb, coreRgb, 1.8, 1.0f);
                quad(solid, pose, p0, p1, p1.add(0, 0.11, 0), p0.add(0, 0.11, 0), cRim);
            }
            int cBot = BioGrandMaterial.argb(sheathRgb, effAlpha * 0.42f, p0);
            int cTop = BioGrandMaterial.argb(sheathRgb, 0.0f, p0.add(0, wallH, 0));
            quadGrad(sheath, pose, p0, p1, p1.add(0, wallH, 0), p0.add(0, wallH, 0), cBot, cTop);
            if (hdr != null && i % 4 == 0) {
                quad(hdr, pose, p0.add(0, 0.14, 0), p1.add(0, 0.14, 0),
                        p1.add(0, 0.21, 0), p0.add(0, 0.21, 0), BioGrandMaterial.argb(coreRgb, effAlpha * 0.62f, p0));
            }
        }

        if (medicalCrosses) {
            for (int k = 0; k < 5; k++) {
                double ang = k * (2.0 * Math.PI / 5.0) + age * 0.07;
                double r = Math.max(0.85, radius * 0.62);
                double bob = 0.55 + 0.18 * Math.sin(age * 0.18 + k);
                Vec3 c = centerCamRel.add(Math.cos(ang) * r, bob, Math.sin(ang) * r);
                draw3DCross(solid, pose, c, 0.20, 0.065, solidRgb, coreRgb);
            }
        }

        if (routeEndCamRel != null && routeEndCamRel.distanceToSqr(centerCamRel) > 0.64) {
            drawGroundRouteChevrons(buffers, pose, List.of(centerCamRel, routeEndCamRel), age, solidRgb, coreRgb, effAlpha);
        }
    }

    /** Renders directional 3D ground chevrons & low guide posts along an arbitrary multi-point walkable route! */
    public static void drawGroundRouteChevrons(MultiBufferSource buffers, PoseStack.Pose pose,
                                               List<Vec3> waypointsCamRel, float age,
                                               int solidRgb, int coreRgb, float alpha) {
        if (waypointsCamRel.size() < 2 || alpha <= 0.01f) return;
        var solid = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);
        var hdr = BioGrandMaterial.glowEnabled() ? buffers.getBuffer(BioGrandMaterial.HDR_BRIGHT_CORE) : null;

        for (int seg = 0; seg < waypointsCamRel.size() - 1; seg++) {
            Vec3 a = waypointsCamRel.get(seg);
            Vec3 b = waypointsCamRel.get(seg + 1);
            Vec3 delta = b.subtract(a);
            double dist = delta.length();
            if (dist < 0.35) continue;
            Vec3 fwd = delta.scale(1.0 / dist);
            Vec3 side = new Vec3(-fwd.z, 0, fwd.x);
            if (side.lengthSqr() < 1e-4) side = new Vec3(1, 0, 0);
            else side = side.normalize();

            int count = Math.max(2, Math.min(10, (int) Math.ceil(dist / 1.55)));
            for (int i = 0; i < count; i++) {
                double q = ((i + (age * 0.14) % 1.0) / count);
                if (q > 1.0) continue;
                Vec3 tip = a.lerp(b, q).add(0, 0.14, 0);
                Vec3 leftWing = tip.subtract(fwd.scale(0.48)).subtract(side.scale(0.44));
                Vec3 rightWing = tip.subtract(fwd.scale(0.48)).add(side.scale(0.44));
                int col = BioGrandMaterial.shadeAnalytical(0, 1, 0, tip, solidRgb, coreRgb, 1.7, 1.0f);
                quad(solid, pose, leftWing, tip, tip.add(0, 0.08, 0), leftWing.add(0, 0.08, 0), col);
                quad(solid, pose, tip, rightWing, rightWing.add(0, 0.08, 0), tip.add(0, 0.08, 0), col);
                if (hdr != null) {
                    int cGlow = BioGrandMaterial.argb(coreRgb, alpha * 0.68f, tip);
                    quad(hdr, pose, leftWing.add(0, 0.09, 0), tip.add(0, 0.09, 0),
                            rightWing.add(0, 0.09, 0), tip.subtract(fwd.scale(0.20)).add(0, 0.09, 0), cGlow);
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
        if((col>>>24)!=0)SkillFx.recordProceduralQuad();
        v.addVertex(pose, (float) a.x, (float) a.y, (float) a.z).setColor(col);
        v.addVertex(pose, (float) b.x, (float) b.y, (float) b.z).setColor(col);
        v.addVertex(pose, (float) c.x, (float) c.y, (float) c.z).setColor(col);

        v.addVertex(pose, (float) a.x, (float) a.y, (float) a.z).setColor(col);
        v.addVertex(pose, (float) c.x, (float) c.y, (float) c.z).setColor(col);
        v.addVertex(pose, (float) d.x, (float) d.y, (float) d.z).setColor(col);
    }

    public static void quadGrad(VertexConsumer v, PoseStack.Pose pose, Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                                int colAB, int colCD) {
        if(((colAB|colCD)>>>24)!=0)SkillFx.recordProceduralQuad();
        v.addVertex(pose, (float) a.x, (float) a.y, (float) a.z).setColor(colAB);
        v.addVertex(pose, (float) b.x, (float) b.y, (float) b.z).setColor(colAB);
        v.addVertex(pose, (float) c.x, (float) c.y, (float) c.z).setColor(colCD);

        v.addVertex(pose, (float) a.x, (float) a.y, (float) a.z).setColor(colAB);
        v.addVertex(pose, (float) c.x, (float) c.y, (float) c.z).setColor(colCD);
        v.addVertex(pose, (float) d.x, (float) d.y, (float) d.z).setColor(colCD);
    }

    private GrandMeshKit() {}
}
