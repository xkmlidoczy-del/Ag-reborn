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
        if ((skill.actor().equals("kuroko") || skill.actor().equals("musujime"))
                && cue.cue()==Payloads.Cue.MOVE) {
            var layer = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
            Vec3 axis=direction(from,to), side=GrandMeshKit.orthoA(axis);
            for (int end=0;end<2;end++) {
                Vec3 pos=(end==0?from:to).add(0,.72,0);
                double extent=end==0?.38*(1-t):.38*(.45+.55*t);
                for (int i=-1;i<=1;i+=2) {
                    Vec3 edge=pos.add(side.scale(i*extent));
                    shard(layer,pose,edge.add(0,-.52,0),edge.add(0,.52,0),.034,
                            end==0?style.tint():style.accent(),style.core(),alpha);
                    shard(layer,pose,edge.add(0,.42,0),pos.add(side.scale(i*extent*.40)).add(0,.54,0),
                            .023,style.accent(),style.core(),alpha);
                }
            }
            return true;
        }
        if (skill.actor().equals("mugino") && cue.cue()==Payloads.Cue.BEAM) {
            Vec3 axis=direction(from,to), side=GrandMeshKit.orthoA(axis);
            var layer=buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
            double width=Math.min(.19,.04+from.distanceTo(to)*.012)*(1-.4*t);
            Vec3 ribbon=side.scale(width);
            GrandMeshKit.quadGrad(layer,pose,from.subtract(ribbon),from.add(ribbon),to.add(ribbon),to.subtract(ribbon),
                    BioGrandMaterial.argb(0x25896c,alpha,from),BioGrandMaterial.argb(0xbdffe0,alpha,to));
            shard(layer,pose,from,to,width*.21,0x64f1a6,0xf2ffec,alpha);
            return true;
        }
        return false;
    }

    static void close(Payloads.SkillCue cue, Skills.Skill skill, MultiBufferSource buffers,
                      PoseStack.Pose pose, Vec3 from, Vec3 to, float t, float alpha, int ink, int light) {
        var layer = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        Vec3 axis = direction(from, to);
        double scale = Math.min(1.35, .90 + .06 * cue.tier());
        switch (cue.cue()) {
            case RELEASE -> {
                if (skill.prop().contains("guard")) {
                    Vec3 across = GrandMeshKit.orthoA(axis), up = axis.cross(across);
                    arc(layer, pose, to, across, up, .22 * scale, .70, 1.15, .026, light, alpha);
                    arc(layer, pose, to, across, up, .22 * scale, 3.84, 1.15, .026, ink, alpha);
                } else if (!skill.prop().contains("evade") && !skill.id().endsWith("_flinch")) {
                    shard(layer, pose, from.lerp(to,.58), to, .032 * scale, ink, light, alpha * .7f);
                }
            }
            case MOVE -> {
                Vec3 side = GrandMeshKit.orthoA(axis).scale(.14);
                for (int i = -1; i <= 1; i += 2) {
                    Vec3 offset = side.scale(i).add(0, i * .10, 0);
                    shard(layer, pose, from.lerp(to,t * .8).add(offset), to.add(offset),
                            .025, ink, light, alpha * .8f);
                }
            }
            case BEAM, WHIFF -> {
                if (from.distanceToSqr(to) > .0001)
                    shard(layer, pose, from.lerp(to,t * .5), to, cue.cue()==Payloads.Cue.WHIFF?.018:.037,
                            ink, light, alpha * .8f);
            }
            case IMPACT, WALL, PARRY, TERRAIN -> {
                boolean flinch = skill.id().endsWith("_flinch");
                boolean parry = cue.cue() == Payloads.Cue.PARRY;
                Vec3 scatter = cue.cue()==Payloads.Cue.WALL || cue.cue()==Payloads.Cue.TERRAIN ? axis : axis.reverse();
                spray(layer, pose, to, scatter, flinch?3:parry?7:5,
                        (flinch?.23:parry?.64:.44)*scale, cue.started(), t, alpha,
                        parry?0xd89c59:ink, parry?0xffead1:light);
            }
            case CANCEL -> spray(layer,pose,from,axis,3,.22,cue.started(),1-t,alpha,ink,light);
            default -> { }
        }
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
