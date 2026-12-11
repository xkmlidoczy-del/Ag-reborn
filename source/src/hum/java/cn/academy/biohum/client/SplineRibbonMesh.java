package cn.academy.biohum.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Smooth Catmull-Rom 3D volumetric spline ribbon generator & live bone-socket trail tracker
 * (inspired by Lodestone WorldVFXBuilder & Epic Fight / EpicYSM custom weapon trails).
 *
 * Extrudes lenticular/diamond 3D cross-sections (never flat 2D quads) with Dark-Sheath outer bevels,
 * Iris-safe solid central spine, and optional HDR Bright-Core cutting edge.
 */
public final class SplineRibbonMesh {
    public record TrailSample(Vec3 worldPos, long tick, float partial) {}

    private static final Map<UUID, ArrayDeque<Vec3>> BONE_TRAILS = new HashMap<>();
    private static final Map<UUID, Long> LAST_SAMPLE_TICK = new HashMap<>();

    public static void recordBonePoint(UUID entityId, long gameTime, Vec3 worldPoint, int maxSamples) {
        Long prev = LAST_SAMPLE_TICK.get(entityId);
        if (prev != null && prev == gameTime) return;
        LAST_SAMPLE_TICK.put(entityId, gameTime);
        var deque = BONE_TRAILS.computeIfAbsent(entityId, k -> new ArrayDeque<>(maxSamples + 2));
        if (!deque.isEmpty() && deque.peekLast().distanceToSqr(worldPoint) < 0.015) return;
        deque.addLast(worldPoint);
        while (deque.size() > maxSamples) deque.removeFirst();
    }

    public static List<Vec3> getTrail(UUID entityId) {
        var deque = BONE_TRAILS.get(entityId);
        return deque == null ? List.of() : List.copyOf(deque);
    }

    public static void clearExpired(long gameTime) {
        LAST_SAMPLE_TICK.entrySet().removeIf(e -> {
            boolean stale = gameTime - e.getValue() > 18;
            if (stale) BONE_TRAILS.remove(e.getKey());
            return stale;
        });
    }

    /** Evaluates uniform Catmull-Rom spline at u in [0, 1] between p1 and p2 with neighbors p0, p3. */
    public static Vec3 catmullRom(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, double u) {
        double u2 = u * u;
        double u3 = u2 * u;
        double x = 0.5 * ((2.0 * p1.x)
                + (-p0.x + p2.x) * u
                + (2.0 * p0.x - 5.0 * p1.x + 4.0 * p2.x - p3.x) * u2
                + (-p0.x + 3.0 * p1.x - 3.0 * p2.x + p3.x) * u3);
        double y = 0.5 * ((2.0 * p1.y)
                + (-p0.y + p2.y) * u
                + (2.0 * p0.y - 5.0 * p1.y + 4.0 * p2.y - p3.y) * u2
                + (-p0.y + 3.0 * p1.y - 3.0 * p2.y + p3.y) * u3);
        double z = 0.5 * ((2.0 * p1.z)
                + (-p0.z + p2.z) * u
                + (2.0 * p0.z - 5.0 * p1.z + 4.0 * p2.z - p3.z) * u2
                + (-p0.z + 3.0 * p1.z - 3.0 * p2.z + p3.z) * u3);
        return new Vec3(x, y, z);
    }

    /** Subdivides a control polyline into a smooth Catmull-Rom curve. */
    public static List<Vec3> subdivide(List<Vec3> controlPoints, int subdivisionsPerSpan) {
        int n = controlPoints.size();
        if (n < 2) return controlPoints;
        var out = new ArrayList<Vec3>((n - 1) * subdivisionsPerSpan + 1);
        for (int i = 0; i < n - 1; i++) {
            Vec3 p0 = controlPoints.get(Math.max(0, i - 1));
            Vec3 p1 = controlPoints.get(i);
            Vec3 p2 = controlPoints.get(i + 1);
            Vec3 p3 = controlPoints.get(Math.min(n - 1, i + 2));
            int steps = (i == n - 2) ? subdivisionsPerSpan : subdivisionsPerSpan - 1;
            for (int s = 0; s <= steps; s++) {
                double u = (double) s / subdivisionsPerSpan;
                out.add(catmullRom(p0, p1, p2, p3, u));
            }
        }
        return out;
    }

    /** Builds a sweeping crescent arc of control points around an origin for slashes, whips, and bat swings. */
    public static List<Vec3> buildSwingArc(Vec3 centerCamRel, Vec3 forward, Vec3 swingPlaneSide, Vec3 swingPlaneNormal,
                                           double radius, double startAngleRad, double endAngleRad, int controlCount) {
        var pts = new ArrayList<Vec3>(controlCount);
        for (int i = 0; i < controlCount; i++) {
            double q = (double) i / (controlCount - 1);
            double ang = Mth.lerp(q, startAngleRad, endAngleRad);
            double r = radius * (0.86 + 0.14 * Math.sin(q * Math.PI));
            Vec3 dir = forward.scale(Math.cos(ang)).add(swingPlaneSide.scale(Math.sin(ang)));
            Vec3 lift = swingPlaneNormal.scale(Math.sin(q * Math.PI * 2.0) * radius * 0.04);
            pts.add(centerCamRel.add(dir.scale(r)).add(lift));
        }
        return pts;
    }

    /**
     * Extrudes a 3D diamond-section volumetric blade/energy ribbon along camera-relative control points:
     * - Solid spine ridge (Iris & glow-off readable)
     * - Dark-Sheath wide blade bevel
     * - HDR Bright-Core razor edge (when glow is enabled)
     */
    public static void drawVolumetricRibbon(MultiBufferSource buffers, PoseStack.Pose pose,
                                            List<Vec3> controlCamRel, double maxWidth, double maxThickness,
                                            int solidRgb, int sheathRgb, int coreRgb, float alpha) {
        if (controlCamRel.size() < 2 || alpha <= 0.01f) return;
        List<Vec3> curve = subdivide(controlCamRel, 4);
        int m = curve.size();
        if (m < 2) return;

        var solid = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);
        var sheath = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        var core = BioGrandMaterial.glowEnabled() ? buffers.getBuffer(BioGrandMaterial.HDR_BRIGHT_CORE) : null;

        Vec3[] leftEdge = new Vec3[m];
        Vec3[] rightEdge = new Vec3[m];
        Vec3[] topSpine = new Vec3[m];
        Vec3[] botSpine = new Vec3[m];
        Vec3[] coreLeft = new Vec3[m];
        Vec3[] coreRight = new Vec3[m];
        Vec3[] normalsTop = new Vec3[m];

        for (int i = 0; i < m; i++) {
            double q = (double) i / (m - 1);
            double taper = Math.pow(Math.sin(q * Math.PI), 0.62);
            Vec3 prev = curve.get(Math.max(0, i - 1));
            Vec3 next = curve.get(Math.min(m - 1, i + 1));
            Vec3 tangent = next.subtract(prev);
            if (tangent.lengthSqr() < 1e-6) tangent = new Vec3(0, 0, 1);
            else tangent = tangent.normalize();

            // Radial outward direction from origin/camera or perpendicular side
            Vec3 side = tangent.cross(new Vec3(0, 1, 0));
            if (side.lengthSqr() < 1e-5) side = tangent.cross(new Vec3(1, 0, 0));
            side = side.normalize();
            Vec3 binormal = side.cross(tangent).normalize();

            double w = maxWidth * (0.12 + 0.88 * taper);
            double th = maxThickness * (0.16 + 0.84 * taper);
            Vec3 p = curve.get(i);

            leftEdge[i] = p.subtract(side.scale(w));
            rightEdge[i] = p.add(side.scale(w));
            topSpine[i] = p.add(binormal.scale(th));
            botSpine[i] = p.subtract(binormal.scale(th));
            coreLeft[i] = p.subtract(side.scale(w * 0.42)).add(binormal.scale(th * 0.35));
            coreRight[i] = p.add(side.scale(w * 0.42)).add(binormal.scale(th * 0.35));
            normalsTop[i] = binormal;
        }

        for (int i = 0; i < m - 1; i++) {
            Vec3 mid = curve.get(i);
            Vec3 nTop = normalsTop[i];
            boolean glow = BioGrandMaterial.glowEnabled();
            int cSolidTop = BioGrandMaterial.shadeAnalytical(nTop.x, nTop.y, nTop.z, mid, solidRgb, coreRgb, 2.2, 1.0f);
            int cSolidBot = BioGrandMaterial.shadeAnalytical(-nTop.x, -nTop.y, -nTop.z, mid, solidRgb, sheathRgb, 2.2, 1.0f);
            // Narrow solid metallic/crystalline spine (compact when glow is enabled so soft bloom leads)
            double spineSpan = glow ? 0.14 : 0.24;
            Vec3 sL0 = curve.get(i).lerp(leftEdge[i], spineSpan), sR0 = curve.get(i).lerp(rightEdge[i], spineSpan);
            Vec3 sL1 = curve.get(i + 1).lerp(leftEdge[i + 1], spineSpan), sR1 = curve.get(i + 1).lerp(rightEdge[i + 1], spineSpan);
            quad(solid, pose, sL0, topSpine[i], topSpine[i + 1], sL1, cSolidTop);
            quad(solid, pose, topSpine[i], sR0, sR1, topSpine[i + 1], cSolidTop);
            quad(solid, pose, sR0, botSpine[i], botSpine[i + 1], sR1, cSolidBot);
            quad(solid, pose, botSpine[i], sL0, sL1, botSpine[i + 1], cSolidBot);

            // Feathered Dark-Sheath diamond bevel (0 alpha at outer wings, translucent on central ridge)
            int cSpine = BioGrandMaterial.argb(sheathRgb, alpha * 0.62f, mid);
            int cEdge = BioGrandMaterial.argb(sheathRgb, 0.0f, mid);
            quadGrad(sheath, pose, leftEdge[i], leftEdge[i + 1], topSpine[i + 1], topSpine[i], cEdge, cSpine);
            quadGrad(sheath, pose, rightEdge[i], rightEdge[i + 1], topSpine[i + 1], topSpine[i], cEdge, cSpine);
            quadGrad(sheath, pose, rightEdge[i], rightEdge[i + 1], botSpine[i + 1], botSpine[i], cEdge, cSpine);
            quadGrad(sheath, pose, leftEdge[i], leftEdge[i + 1], botSpine[i + 1], botSpine[i], cEdge, cSpine);

            // Feathered HDR Bright-Core razor edge (triggers Bloom & smoothly fades to edge = 0)
            if (core != null) {
                Vec3 coreCenter0 = topSpine[i].lerp(botSpine[i], 0.5);
                Vec3 coreCenter1 = topSpine[i + 1].lerp(botSpine[i + 1], 0.5);
                int cCoreCenter = BioGrandMaterial.emissiveArgb(coreRgb, alpha * 0.92f, mid);
                int cCoreEdge = BioGrandMaterial.argb(coreRgb, 0.0f, mid);
                quadGrad(core, pose, coreLeft[i], coreLeft[i + 1], coreCenter1, coreCenter0, cCoreEdge, cCoreCenter);
                quadGrad(core, pose, coreRight[i], coreRight[i + 1], coreCenter1, coreCenter0, cCoreEdge, cCoreCenter);
            }
        }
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

    private SplineRibbonMesh() {}
}
