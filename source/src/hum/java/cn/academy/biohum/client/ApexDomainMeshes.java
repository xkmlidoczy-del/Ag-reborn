package cn.academy.biohum.client;

import cn.academy.biohum.ApexArtsManager;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Camera-relative meshes for the rules represented by the persistent apex state. */
final class ApexDomainMeshes {
    private static final Vec3 UP = new Vec3(0, 1, 0);

    static void styxWater(MultiBufferSource buffers, PoseStack.Pose pose, List<Vec3> path, float age,
                          boolean active, int currentTint) {
        var water = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        List<Vec3> curve = SplineRibbonMesh.subdivide(path, 4);
        for (int i = 0; i + 1 < curve.size(); i++) {
            Vec3 p = curve.get(i), q = curve.get(i + 1);
            Vec3 direction = q.subtract(p);
            Vec3 across = new Vec3(-direction.z, 0, direction.x).normalize();
            if (across.lengthSqr() < 1e-6) continue;
            float fade = BioGrandMaterial.nearCameraFade(p.lerp(q, .5)) * (active ? 1f : .47f);
            flowSection(water, pose, p, q, across, (double) i / (curve.size() - 1),
                    (double) (i + 1) / (curve.size() - 1), age, fade, active, currentTint);
        }
    }

    private static void flowSection(VertexConsumer water, PoseStack.Pose pose, Vec3 p, Vec3 q, Vec3 across,
                                    double u, double v, float age, float fade, boolean active, int currentTint) {
        double w0 = width(u, active), w1 = width(v, active);
        double a = .49 + Math.sin(u * 35 - age * .83) * .17;
        double b = .49 + Math.sin(v * 35 - age * .83) * .17;
        Vec3 middle0 = p.add(0, a, 0), middle1 = q.add(0, b, 0);
        int deep = BioGrandMaterial.argb(0x102e45, fade * .70f, p);
        int shear = BioGrandMaterial.argb(active ? 0x378496 : 0x627781, fade * .63f, p);
        int surface = BioGrandMaterial.argb(active ? 0x9dccd0 : 0x647178, fade * .70f, middle0);
        for (int side : new int[]{-1, 1}) {
            Vec3 bank0 = p.add(across.scale(side * w0)).add(0, .16, 0);
            Vec3 bank1 = q.add(across.scale(side * w1)).add(0, .16, 0);
            Vec3 shoulder0 = p.add(across.scale(side * w0 * .55)).add(0, a * .78, 0);
            Vec3 shoulder1 = q.add(across.scale(side * w1 * .55)).add(0, b * .78, 0);
            GrandMeshKit.quadGrad(water, pose, bank0.add(0, -.31, 0), bank1.add(0, -.31, 0), bank1, bank0, deep, shear);
            GrandMeshKit.quadGrad(water, pose, bank0, bank1, shoulder1, shoulder0, shear, surface);
            GrandMeshKit.quadGrad(water, pose, shoulder0, shoulder1, middle1, middle0, surface, shear);
            if (!active) continue;
            double whitecap = Math.max(0, Math.sin((u + v) * 17.5 - age * .83 + side * .55));
            if (whitecap < .47) continue;
            Vec3 stroke0 = shoulder0.lerp(middle0, .29).add(0, .012, 0);
            Vec3 stroke1 = shoulder1.lerp(middle1, .29).add(0, .012, 0);
            Vec3 shimmer = across.scale(side * (.018 + .11 * whitecap));
            int foam = BioGrandMaterial.argb(currentTint, fade * (float) (whitecap * .80), stroke0);
            GrandMeshKit.quadGrad(water, pose, stroke0, stroke1, stroke1.add(shimmer), stroke0.add(shimmer),
                    foam, BioGrandMaterial.argb(0xe5f4ea, fade * .12f, stroke0));
        }
    }

    private static double width(double q, boolean active) {
        return active ? .59 + .64 * Math.sin(Math.PI * q) : .33;
    }

    static void furnaceHeat(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 center, double radius, float age) {
        var haze = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        float start = Mth.clamp(age / 14f, 0f, 1f);
        for (int vent = 0; vent < 8; vent++) {
            double angle = vent * Math.PI / 4;
            Vec3 ray = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            Vec3 wing = new Vec3(-ray.z, 0, ray.x);
            Vec3 seam = center.add(ray.scale(radius - .08));
            float fade = BioGrandMaterial.nearCameraFade(seam.add(0, 1.4, 0)) * start;
            // Heat is kept to the true repulsion band and eight short grounded vents.
            double h = 1.65 + Math.sin(age * .21 + vent * .77) * .43;
            for (int sheet = 0; sheet < 2; sheet++) {
                Vec3 mouth = seam.subtract(ray.scale(.25 + sheet * .42)).add(0, .17, 0);
                Vec3 tip = mouth.subtract(ray.scale(.3)).add(wing.scale(Math.sin(age * .13 + vent) * .28)).add(0, h, 0);
                Vec3 heel = mouth.add(0, h * .34, 0);
                int dark = BioGrandMaterial.argb(0x4e2140, fade * .46f, heel);
                int ember = BioGrandMaterial.argb(0xf9a353, fade * .71f, mouth);
                int clear = BioGrandMaterial.argb(0xcf6c61, 0, tip);
                GrandMeshKit.quadGrad(haze, pose, mouth.add(wing.scale(.46)), mouth.subtract(wing.scale(.46)),
                        heel.subtract(wing.scale(.24)), heel.add(wing.scale(.24)), ember, dark);
                GrandMeshKit.quadGrad(haze, pose, heel.add(wing.scale(.24)), heel.subtract(wing.scale(.24)), tip, tip, dark, clear);
            }
            Vec3 low = seam.add(0, .067, 0);
            Vec3 inner = center.add(ray.scale(radius - ApexArtsManager.FURNACE_WALL_THICKNESS)).add(0, .067, 0);
            GrandMeshKit.quadGrad(haze, pose, low.add(wing.scale(.57)), low.subtract(wing.scale(.57)),
                    inner.subtract(wing.scale(.2)), inner.add(wing.scale(.2)),
                    BioGrandMaterial.argb(0xff9f58, fade * .58f, low), BioGrandMaterial.argb(0xf42e52, 0, inner));
        }
    }

    static void anchorLock(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 hook, Vec3 ground, boolean closed, float age) {
        var ink = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        Vec3 down = ground.subtract(hook).normalize();
        Vec3 side = GrandMeshKit.orthoA(down);
        Vec3 forward = down.cross(side).normalize();
        float fade = BioGrandMaterial.nearCameraFade(hook);
        int metal = BioGrandMaterial.argb(closed ? 0x683258 : 0x2d243a, fade * (closed ? .94f : .55f), hook);
        int edge = BioGrandMaterial.argb(closed ? 0xff9d70 : 0x675266, fade * (closed ? .88f : .43f), hook);
        double gap = closed ? .24 : .71;
        for (int jaw : new int[]{-1, 1}) {
            Vec3 root = hook.add(side.scale(jaw * .69)).subtract(down.scale(.93));
            Vec3 tip = hook.add(side.scale(jaw * gap)).add(down.scale(.42));
            Vec3 outer = hook.add(side.scale(jaw * (gap + .34))).subtract(down.scale(.31));
            Vec3 bevel = forward.scale(.24);
            GrandMeshKit.quadGrad(ink, pose, root.add(bevel), root.subtract(bevel),
                    outer.subtract(bevel), outer.add(bevel), metal, edge);
            GrandMeshKit.quadGrad(ink, pose, outer.add(bevel), outer.subtract(bevel),
                    tip.subtract(bevel.scale(.36)), tip.add(bevel.scale(.36)), edge, metal);
        }
        if (!closed) return;
        double q = (age * .047) % 1;
        Vec3 packet = ground.lerp(hook, q);
        int pulse = BioGrandMaterial.argb(0xff945c, .62f, packet);
        Vec3 ridge = packet.add(side.scale(.18));
        GrandMeshKit.quad(ink, pose, packet.subtract(side.scale(.18)), packet.subtract(down.scale(.45)),
                ridge, packet.add(down.scale(.45)), pulse);
    }

    static void anchorSocket(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 ground, Vec3 towardCenter,
                              boolean intact, float age) {
        Vec3 along = towardCenter.multiply(1, 0, 1).normalize();
        if (along.lengthSqr() < 1e-6) return;
        Vec3 across = along.cross(UP);
        var ink = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        Vec3 floor = ground.add(0, .14, 0);
        float fade = BioGrandMaterial.nearCameraFade(floor);
        int socket = BioGrandMaterial.argb(intact ? 0x723342 : 0x41303f, fade * .76f, floor);
        int mark = BioGrandMaterial.argb(intact ? 0xf4a569 : 0x8c526b, fade * (intact ? .86f : .52f), floor);
        for (int side : new int[]{-1, 1}) {
            Vec3 seam = floor.add(across.scale(side * .82));
            Vec3 head = seam.add(along.scale(.48));
            Vec3 heel = seam.subtract(along.scale(.72));
            Vec3 bevel = across.scale(side * .16);
            GrandMeshKit.quadGrad(ink, pose, heel, head, head.add(bevel), heel.add(bevel), mark, socket);
            if (!intact) {
                Vec3 slash = floor.subtract(along.scale(side * .38)).add(across.scale(side * .52));
                Vec3 tail = floor.add(along.scale(side * .09)).add(across.scale(side * .10));
                GrandMeshKit.quad(ink, pose, slash, slash.add(along.scale(.08)), tail.add(along.scale(.08)), tail, mark);
            }
        }
        if (intact) {
            double y = .3 + age * .047 % 1.3;
            Vec3 rise = floor.add(0, y, 0);
            Vec3 width = across.scale(.16);
            int ember = BioGrandMaterial.argb(0xf5b77a, fade * .72f, rise);
            GrandMeshKit.quad(ink, pose, rise.subtract(width), rise.add(0, .17, 0),
                    rise.add(width), rise.add(0, -.12, 0), ember);
        }
    }

    static void doorFootprints(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 base, Vec3 toward,
                               boolean ready, boolean blocked, float age, int tint) {
        Vec3 dir = toward.multiply(1, 0, 1).normalize();
        if (dir.lengthSqr() < 1e-6) return;
        Vec3 across = new Vec3(-dir.z, 0, dir.x);
        var ink = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        double width = ApexArtsManager.ALICE_DOOR_HALF_WIDTH;
        Vec3 floor = base.add(0, .139, 0);
        int edge = BioGrandMaterial.argb(blocked ? 0xc76356 : tint, ready ? .81f : .50f, floor);
        Vec3 a = floor.add(across.scale(width)).add(dir.scale(.45));
        Vec3 b = floor.subtract(across.scale(width)).add(dir.scale(.45));
        Vec3 c = a.subtract(dir.scale(.90));
        Vec3 d = b.subtract(dir.scale(.90));
        Vec3 step = dir.scale(.066);
        GrandMeshKit.quad(ink, pose, a, b, b.subtract(step), a.subtract(step), edge);
        GrandMeshKit.quad(ink, pose, c, d, d.add(step), c.add(step), edge);
        if (blocked) {
            Vec3 margin = across.scale(.093);
            GrandMeshKit.quad(ink, pose, a, a.subtract(margin), d, d.add(margin), edge);
            GrandMeshKit.quad(ink, pose, b, b.add(margin), c, c.subtract(margin), edge);
        } else if (ready) {
            for (int i = 0; i < 3; i++) {
                double t = (age * .08 + i / 3.0) % 1;
                Vec3 tip = floor.add(dir.scale(-1.1 + t * 1.44));
                Vec3 tail = tip.subtract(dir.scale(.24));
                Vec3 spread = across.scale(width * .43);
                int light = BioGrandMaterial.argb(tint, (float) Math.sin(t * Math.PI) * .68f, tip);
                GrandMeshKit.quad(ink, pose, tail.add(spread), tip, tail.subtract(spread), tail.lerp(tip, .48), light);
            }
        }
    }

    static void doorTransit(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 center, Vec3 axis,
                            boolean arriving, float t, float alpha) {
        Vec3 normal = axis.multiply(1, 0, 1).normalize();
        if (normal.lengthSqr() < 1e-6) return;
        Vec3 across = normal.cross(UP);
        var ink = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        float fade = alpha * BioGrandMaterial.nearCameraFade(center);
        int color = arriving ? 0xa8e4ff : 0xffd28d;
        for (int i = 0; i < 5; i++) {
            double lateral = (i - 2) * (.17 + .70 * t);
            Vec3 strip = center.add(across.scale(lateral)).add(normal.scale((arriving ? .85 : -.28) * t));
            double halfHeight = (.8 - .09 * Math.abs(i - 2)) * (1.0 - .4 * t);
            Vec3 top = strip.add(UP.scale(halfHeight));
            Vec3 bottom = strip.subtract(UP.scale(halfHeight));
            Vec3 thick = across.scale(.058);
            int light = BioGrandMaterial.argb(color, fade * (.72f - .12f * Math.abs(i - 2)), strip);
            GrandMeshKit.quadGrad(ink, pose, bottom, bottom.add(thick), top.add(thick), top, light,
                    BioGrandMaterial.argb(color, 0, top));
        }
    }

    private ApexDomainMeshes() {}
}
