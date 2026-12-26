package cn.academy.biohum.client;

import cn.academy.biohum.Payloads;
import cn.academy.biohum.Skills;
import cn.academy.biohum.CastMotion;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;

/** Small, world-oriented contact marks and trails. Coordinates are relative to the camera. */
final class ContactFx {
    static final Vec3 UP = new Vec3(0, 1, 0);
    private static final Vec3 FORWARD = new Vec3(0, 0, 1);
    private enum Form { FIST, COUNTER, DRAW, THRUST, HEAVY, STAFF }

    static Vec3 direction(Vec3 from, Vec3 to) {
        Vec3 axis = to.subtract(from);
        return axis.lengthSqr() < 1.0e-8 ? FORWARD : axis.normalize();
    }

    static boolean characterCue(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                Vec3 from, Vec3 to, CastMotion.Style style, float t, float alpha) {
        var skill = Skills.get(cue.skill());
        if (skill == null) return false;
        if (skill.id().startsWith("close_")) {
            close(cue,skill,buffers,pose,from,to,t,alpha,style.tint(),style.core());
            return true;
        }
        if (skill.id().equals("imagine_breaker") && cue.tier() == 1) {
            var layer = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
            if (cue.cue()==Payloads.Cue.RELEASE) {
                shard(layer,pose,from.lerp(to,.65),to,.045,0x869ab3,0xebf5ff,alpha);
            } else if (cue.cue()==Payloads.Cue.CANCEL || cue.cue()==Payloads.Cue.IMPACT) {
                Vec3 axis=direction(from,to), u=GrandMeshKit.orthoA(axis), v=axis.cross(u);
                for(int i=0;i<3;i++)
                    arc(layer,pose,to,u,v,.21+.16*t,i*2.1+t,.92*(1-t),.03,0xcbe1f3,alpha);
                spray(layer,pose,to,axis,4,.40,cue.started(),t,alpha,0x667d9d,0xf1f7ff);
            }
            return true;
        }
        return false;
    }

    static void close(Payloads.SkillCue cue, Skills.Skill skill, MultiBufferSource buffers,
                      PoseStack.Pose pose, Vec3 from, Vec3 to, float t, float alpha, int ink, int light) {
        var layer = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        Vec3 axis = direction(from, to);
        Vec3 side = GrandMeshKit.orthoA(axis);
        Vec3 height = axis.cross(side);
        double scale = Math.min(1.42, .86 + .095 * cue.tier());
        Form form = form(skill);
        boolean guard = skill.prop().contains("guard");
        boolean evade = skill.prop().contains("evade");
        boolean flinch = skill.id().endsWith("_flinch");
        int edge = form == Form.HEAVY ? 0xd6a574 : form == Form.DRAW ? 0x8dcafa : ink;
        int dark = darkEdge(edge);
        int seed = cue.skill().hashCode() ^ (int) cue.started();
        switch (cue.cue()) {
            case WINDUP -> {
                if (flinch || t > .88f) return;
                double reach = (.07 + t * .19) * scale;
                var at = from.add(0, -.25, 0);
                int sign = guard || evade ? -1 : 1;
                Vec3 fold = (guard ? side : new Vec3(1, 0, 1).normalize()).scale(sign * reach);
                shard(layer, pose, at.add(fold), at.add(fold.scale(.49)).add(0, -.08, 0),
                        .031 * scale, dark, edge, alpha * t * (guard ? .64f : .41f));
            }
            case RELEASE -> {
                if (guard) {
                    double r = .29 * scale;
                    for (int i = 0; i < 2; i++) {
                        double start = .66 + i * Math.PI;
                        arc(layer, pose, to, side, height, r * 1.13, start, .97, .061, dark, alpha * .96f);
                        arc(layer, pose, to, side, height, r, start + .19, .74, .034, edge, alpha * .91f);
                    }
                } else if (!evade && !flinch) {
                    sweep(layer, pose, from, to, form, dark, edge, light, scale, t, alpha * .79f);
                }
            }
            case MOVE -> {
                Vec3 across = axis.cross(UP).normalize();
                for (int i = -1; i <= 1; i += 2) {
                    Vec3 offset = across.scale(i * .21 * scale).add(0, -.61 * scale, 0);
                    var tail = from.lerp(to, t * .75).add(offset);
                    var lead = from.lerp(to, Math.min(1,.51+t*.60)).add(offset);
                    shard(layer, pose, tail, lead, .039 * scale, dark, edge, alpha * .87f);
                }
                GrandMeshKit.fragmentSpray(buffers, pose, from.add(0, -.61 * scale, 0), axis.reverse(), .28 * scale,
                        dark, edge, t, alpha * .73f, seed, 3, GrandMeshKit.FragmentForm.CHIP);
                BioFlipbookParticles.billboard(buffers, pose, from.add(0, -0.58 * scale, 0), Vec3.ZERO,
                        0.34 * scale * (0.7 + 0.5 * t), t * 0.9f, BioFlipbookParticles.Atlas.MIST_SPLASH, t,
                        0xcbd4de, alpha * 0.36f * (1.0f - t * 0.5f), false);
            }
            case BEAM, WHIFF -> {
                if (from.distanceToSqr(to) > .0001)
                    sweep(layer, pose, from, to, form, dark, edge, light, scale, t,
                            alpha * (cue.cue()==Payloads.Cue.WHIFF ? .49f : .90f));
            }
            case IMPACT, WALL, PARRY, TERRAIN -> {
                boolean parry = cue.cue() == Payloads.Cue.PARRY;
                boolean surface = cue.cue()==Payloads.Cue.WALL || cue.cue()==Payloads.Cue.TERRAIN;
                Vec3 scatter = surface || parry ? axis.reverse() : axis;
                if (flinch) {
                    GrandMeshKit.fragmentSpray(buffers, pose, to, scatter, .42 * scale, dark, light,
                            t, Math.min(1f, alpha * .96f), seed, 6, GrandMeshKit.FragmentForm.CHIP);
                    spray(layer, pose, to, scatter, 3, .48 * scale, seed, t, alpha * .92f, edge, 0xfff0d4);
                    BioFlipbookParticles.billboard(buffers, pose, to, Vec3.ZERO,
                            0.36 * scale * (0.75 + 0.55 * t), t * 2.0f, BioFlipbookParticles.Atlas.STARDUST_GLOW, t,
                            0xffe8c2, alpha * 0.62f * (1.0f - t * 0.55f), true);
                } else {
                    double size = (parry ? .46 : form==Form.HEAVY ? .58 : .32) * scale;
                    GrandMeshKit.contactBurst(buffers, pose, to, scatter, size, dark,
                            parry ? 0xf4ab61 : edge, parry ? 0xffebcf : light, t, alpha, seed, cue.tier());
                    if (parry) {
                        BioFlipbookParticles.billboard(buffers, pose, to, Vec3.ZERO,
                                0.48 * scale * (0.65 + 0.55 * t), t * 2.4f, BioFlipbookParticles.Atlas.STARDUST_GLOW, t,
                                0xffebcf, alpha * 0.72f * (1.0f - t * 0.45f), true);
                    } else if (cue.tier() >= 2) {
                        BioFlipbookParticles.billboard(buffers, pose, to, Vec3.ZERO,
                                (form == Form.HEAVY ? 0.56 : 0.38) * scale * (0.6 + 0.5 * t), t * 1.8f,
                                BioFlipbookParticles.Atlas.STARDUST_GLOW, t, light, alpha * 0.52f * (1.0f - t * 0.5f), true);
                    }
                }
            }
            case RECOVER -> {
                if (form==Form.DRAW || form==Form.HEAVY) {
                    var heel=from.add(0,-scale*.57,0);
                    GrandMeshKit.fragmentSpray(buffers,pose,heel,UP,.28*scale,dark,edge,t,
                            alpha*.48f,seed,3,GrandMeshKit.FragmentForm.CHIP);
                    BioFlipbookParticles.billboard(buffers, pose, heel, Vec3.ZERO,
                            0.28 * scale, t * 0.6f, BioFlipbookParticles.Atlas.MIST_SPLASH, t,
                            0xc8d0d8, alpha * 0.28f * (1.0f - t * 0.6f), false);
                }
            }
            case CANCEL -> GrandMeshKit.fragmentSpray(buffers,pose,from,axis,.29*scale,dark,edge,t,alpha*.71f,
                    seed,4,GrandMeshKit.FragmentForm.CHIP);
            default -> { }
        }
    }

    private static Form form(Skills.Skill skill) {
        if (skill.actor().equals("sogiita") || skill.prop().contains("heavy")) return Form.HEAVY;
        if (skill.prop().contains("thrust")) return Form.THRUST;
        if (skill.prop().contains("staff") || skill.prop().contains("butt")) return Form.STAFF;
        if (skill.prop().contains("counter")) return Form.COUNTER;
        if (skill.prop().contains("draw") || skill.prop().contains("sabre")
                || skill.prop().contains("royal") || skill.prop().contains("flame")) return Form.DRAW;
        return Form.FIST;
    }

    private static void sweep(VertexConsumer mesh, PoseStack.Pose pose, Vec3 from, Vec3 to, Form form,
                              int dark, int accent, int core, double scale, float t, float alpha) {
        if (from.distanceToSqr(to) < .0001) return;
        double width = switch (form) {
            case FIST -> .048;
            case THRUST, COUNTER -> .058;
            case STAFF -> .084;
            case DRAW -> .104;
            case HEAVY -> .132;
        } * scale * (1 - .57 * t);
        Vec3 tail = from.lerp(to, t * .55);
        shard(mesh, pose, tail, to, width, dark, accent, alpha);
        if (form != Form.FIST) {
            Vec3 foil = direction(from,to).cross(UP).scale(width * 1.29);
            shard(mesh, pose, tail.lerp(to,.33).add(foil), to, width * .41, accent, core, alpha * .84f);
        }
    }

    private static int darkEdge(int rgb) {
        int r=16+((rgb>>>16)&255)/4;
        int g=21+((rgb>>>8)&255)/4;
        int b=30+(rgb&255)/4;
        return (r<<16)|(g<<8)|b;
    }

    static void spray(VertexConsumer layer, PoseStack.Pose pose, Vec3 at, Vec3 axis,
                      int count, double length, long seed, float t, float alpha, int ink, int light) {
        Vec3 u = GrandMeshKit.orthoA(axis), v = axis.cross(u);
        double spin = Math.floorMod(seed, 31) * .203;
        for (int i = 0; i < count; i++) {
            double angle = spin + i * 2.39996;
            double spread = .43 + .18 * (i % 3);
            Vec3 ray = axis.scale(.70 + .11 * (i % 2))
                    .add(u.scale(spread * Math.cos(angle))).add(v.scale(spread * Math.sin(angle)));
            double reach = length * (.65 + .15 * (i % 4));
            Vec3 base = at.add(ray.scale(reach * t * .83));
            Vec3 tip = at.add(ray.scale(reach * (.35 + t * .82))).add(0,-reach * .12 * t * t,0);
            shard(layer,pose,base,tip,Math.max(.012, length * .045) * (1-.6*t),ink,light,alpha);
        }
    }

    static void arc(VertexConsumer layer, PoseStack.Pose pose, Vec3 center, Vec3 x, Vec3 y,
                    double radius, double start, double sweep, double width, int rgb, float alpha) {
        int segments = Math.max(3, (int)Math.ceil(Math.abs(sweep) * 5));
        Vec3 radial = x.scale(Math.cos(start)).add(y.scale(Math.sin(start)));
        for (int i = 1; i <= segments; i++) {
            double angle = start + sweep * i / segments;
            Vec3 next = x.scale(Math.cos(angle)).add(y.scale(Math.sin(angle)));
            GrandMeshKit.quadGrad(layer,pose,center.add(radial.scale(radius-width)),center.add(radial.scale(radius)),
                    center.add(next.scale(radius)),center.add(next.scale(radius-width)),
                    BioGrandMaterial.argb(rgb,alpha*.48f,center),BioGrandMaterial.argb(rgb,alpha,center));
            radial = next;
        }
    }

    static void shard(VertexConsumer layer, PoseStack.Pose pose, Vec3 base, Vec3 tip,
                      double width, int ink, int light, float alpha) {
        if (tip.distanceToSqr(base)<1.0e-8) return;
        Vec3 axis = direction(base,tip);
        Vec3 lateral = GrandMeshKit.orthoA(axis).scale(width);
        Vec3 normal = axis.cross(lateral);
        Vec3 middle = base.lerp(tip,.38);
        Vec3 a = middle.add(lateral), b = middle.subtract(lateral.scale(.5)).add(normal.scale(.866));
        Vec3 c = middle.subtract(lateral.scale(.5)).subtract(normal.scale(.866));
        int edge = BioGrandMaterial.argb(ink,alpha,middle);
        int highlight = BioGrandMaterial.argb(light,alpha,middle);
        GrandMeshKit.quadGrad(layer,pose,base,a,tip,b,edge,highlight);
        GrandMeshKit.quadGrad(layer,pose,base,b,tip,c,highlight,edge);
        GrandMeshKit.quadGrad(layer,pose,base,c,tip,a,edge,edge);
    }

    private ContactFx() {}
}
