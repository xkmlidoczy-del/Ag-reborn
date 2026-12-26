package cn.academy.biohum.client;

import cn.academy.biohum.CastMotion;
import cn.academy.biohum.HumNpc;
import cn.academy.biohum.Payloads;
import cn.academy.biohum.Skills;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** A small deformation around the casting anchor hints at the action without impersonating a hit. */
final class AnticipationFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final Vec3 NORTH = new Vec3(0, 0, 1);

    static void draw(Payloads.SkillCue cue, Skills.Skill skill, CastMotion.Style style, HumNpc caster,
                     MultiBufferSource buffers, PoseStack.Pose pose, Vec3 camera, float partial, float age, int detail) {
        int duration = cue.step() > 0 ? cue.step() : 6;
        if (age < 0 || age >= duration) return;
        float progress = age / duration;
        float remaining = duration - age;
        float rise = Mth.clamp(progress * 1.8f, 0, 1);
        rise = rise * rise * (3 - 2 * rise);
        float lock = Mth.clamp(Math.max((progress - 0.55f) / 0.45f, remaining <= 6f ? (6f - remaining) / 6f : 0f), 0f, 1f);
        float opacity = rise * Math.min(1f, (duration - age) * .72f);
        Vec3 at = cue.from().subtract(camera);
        Vec3 target = cue.to().subtract(camera);
        Vec3 heading = NORTH;
        boolean hasLine = cue.from().distanceToSqr(cue.to()) > .50;
        if (caster != null && caster.technique().equals(skill.id()) && caster.techniqueStarted() == cue.started()) {
            float sample = caster.motionTick(caster.signatureAge() + partial);
            at = CastMotion.world(caster, skill, CastMotion.aimed(caster, skill, sample), caster.castYaw())
                    .add(caster.getPosition(partial).subtract(caster.position())).subtract(camera);
            heading = Vec3.directionFromRotation(caster.castPitch(), caster.castYaw());
        } else if (hasLine) {
            Vec3 delta = target.subtract(at);
            if (delta.lengthSqr() > 1.0e-6) heading = delta.normalize();
        }
        double visibility = Mth.clamp((at.length() - .48) * .80, 0, 1);
        opacity *= (float)visibility;
        if (opacity < .02f) return;
        float weight = Mth.clamp(.16f + .055f * cue.tier() + style.scale() * .10f, .25f, .88f);
        var shell = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        int dark = shade(style.tint());
        int vivid = lock > 0.01f ? lerpRgb(style.accent(), 0xff6b52, lock * 0.80f) : style.accent();
        int core = lock > 0.01f ? lerpRgb(style.core(), 0xfff5ec, lock * 0.75f) : style.core();
        boolean aimedPoint = hasLine && skill.target() == Skills.Target.POINT;
        if (aimedPoint && cue.to().distanceToSqr(camera) < 55 * 55) {
            pointBracket(shell, pose, target, weight, rise, lock, opacity, dark, vivid);
        }

        boolean isRail = skill.id().equals("railgun");
        switch (skill.shape()) {
            case BEAM -> {
                rails(shell, pose, at, heading, weight, rise, lock, opacity, dark, vivid, core, detail);
                if (hasLine) {
                    double lockWidth = Math.max(.014, weight * (.072 - .042 * lock));
                    ContactFx.shard(shell, pose, at, target, lockWidth, vivid, core,
                            Mth.clamp(opacity * (0.48f + 0.50f * lock), 0f, 1f));
                }
            }
            case SIGIL, FIELD, GUARD -> facets(shell, pose, at, heading, weight, progress, opacity, dark, vivid, core,
                    skill.shape() == Skills.Shape.GUARD);
            default -> {
                if (isRail) {
                    rails(shell, pose, at, heading, weight * 1.15f, rise, lock, opacity, dark, vivid, core, detail);
                    if (hasLine) {
                        double lockWidth = Math.max(.016, weight * (.082 - .048 * lock));
                        ContactFx.shard(shell, pose, at, target, lockWidth, vivid, core,
                                Mth.clamp(opacity * (0.55f + 0.45f * lock), 0f, 1f));
                    }
                } else {
                    gather(shell, pose, at, heading, weight, rise, opacity * (style.quiet() ? .50f : .85f),
                            dark, vivid, core, cue.skill().hashCode());
                }
            }
        }
    }

    private static void rails(VertexConsumer mesh, PoseStack.Pose pose, Vec3 from, Vec3 axis, float weight,
                              float rise, float lock, float alpha, int dark, int vivid, int core, int detail) {
        var side = GrandMeshKit.orthoA(axis);
        var up = axis.cross(side);
        double length = weight * (1.75 + .95 * rise + .35 * lock);
        double open = weight * Math.max(.14, .63 - .33 * rise - .18 * lock);
        var a = from.add(axis.scale(weight * .24));
        var b = a.add(axis.scale(length));
        for (int sign : new int[]{-1, 1}) {
            var rim = side.scale(open * sign).add(up.scale(weight * .09));
            var outside = a.add(rim.scale(1.30));
            var middle = a.lerp(b, .44).add(rim);
            var tip = b.add(rim.scale(Math.max(.18, .43 - .20 * lock)));
            ContactFx.shard(mesh, pose, outside, middle, weight * (.055 - .012 * lock), dark, vivid, alpha * .84f);
            ContactFx.shard(mesh, pose, middle, tip, weight * (.045 - .010 * lock), vivid, core, Math.min(1f, alpha * (.92f + .08f * lock)));
            if (detail > 0)
                ContactFx.shard(mesh, pose, middle.add(up.scale(weight * .35)), tip, weight * .021, dark, vivid, alpha * .63f);
        }
    }

    private static void facets(VertexConsumer mesh, PoseStack.Pose pose, Vec3 at, Vec3 axis, float radius,
                               float progress, float alpha, int dark, int vivid, int core, boolean guard) {
        Vec3 side = GrandMeshKit.orthoA(axis), height = axis.cross(side);
        int count = guard ? 4 : 3;
        for (int i = 0; i < count; i++) {
            double angle = (i * 2 * Math.PI / count) + (.58 - progress * .48);
            Vec3 radial = side.scale(Math.cos(angle)).add(height.scale(Math.sin(angle)));
            Vec3 tangent = axis.cross(radial);
            double spread = radius * (guard ? .93 : (1.26 - progress * .53));
            var foot = at.add(radial.scale(spread));
            var a = foot.add(tangent.scale(radius * .30)).subtract(axis.scale(radius * .12));
            var b = foot.subtract(tangent.scale(radius * .27)).subtract(axis.scale(radius * .07));
            var peak = foot.add(radial.scale(radius * .24)).add(axis.scale(radius * .16));
            ContactFx.shard(mesh, pose, a, peak, radius * .057, dark, vivid, alpha);
            ContactFx.shard(mesh, pose, peak, b, radius * .045, vivid, core, alpha * .91f);
        }
    }

    private static void gather(VertexConsumer mesh, PoseStack.Pose pose, Vec3 at, Vec3 axis, float scale,
                               float rise, float alpha, int dark, int vivid, int core, int seed) {
        var x = GrandMeshKit.orthoA(axis);
        var y = axis.cross(x);
        double offset = Math.floorMod(seed, 12) * .524;
        for (int i = 0; i < 3; i++) {
            double angle = offset + i * 2.09;
            Vec3 out = x.scale(Math.cos(angle)).add(y.scale(Math.sin(angle)));
            double r = scale * (1.21 - .80 * rise);
            var base = at.add(out.scale(r)).subtract(axis.scale(scale * .15));
            var end = at.add(out.scale(r * .54)).add(axis.scale(scale * .10));
            ContactFx.shard(mesh, pose, base, end, scale * .050, dark, i == 0 ? core : vivid, alpha);
        }
    }

    private static void pointBracket(VertexConsumer mesh, PoseStack.Pose pose, Vec3 point, float scale,
                                     float rise, float lock, float alpha, int dark, int vivid) {
        Vec3 at = point.add(0, .065, 0);
        double r = Math.max(.20, scale * (.94 - rise * .36 - lock * .22));
        for (int i = 0; i < 4; i++) {
            double theta = Math.PI * .25 + i * Math.PI * .5;
            Vec3 radial = new Vec3(Math.cos(theta), 0, Math.sin(theta));
            var head = at.add(radial.scale(r));
            var tail = head.add(UP.scale(scale * .055)).add(radial.scale(scale * (.36 - .10 * lock)));
            ContactFx.shard(mesh, pose, tail, head, scale * (.063 - .014 * lock), dark, vivid,
                    Math.min(1f, alpha * (.82f + .18f * lock)));
        }
    }

    private static int lerpRgb(int a, int b, float t) {
        float k = Mth.clamp(t, 0f, 1f);
        int ar = (a >>> 16) & 255, ag = (a >>> 8) & 255, ab = a & 255;
        int br = (b >>> 16) & 255, bg = (b >>> 8) & 255, bb = b & 255;
        int r = Math.round(ar + (br - ar) * k);
        int g = Math.round(ag + (bg - ag) * k);
        int bl = Math.round(ab + (bb - ab) * k);
        return (r << 16) | (g << 8) | bl;
    }

    private static int shade(int rgb) {
        int r = 10 + ((rgb >>> 16) & 255) * 3 / 10;
        int g = 12 + ((rgb >>> 8) & 255) * 3 / 10;
        int b = 16 + (rgb & 255) * 3 / 10;
        return (r << 16) | (g << 8) | b;
    }

    private AnticipationFx() {}
}
