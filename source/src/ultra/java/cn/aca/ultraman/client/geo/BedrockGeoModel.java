package cn.aca.ultraman.client.geo;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.*;

/**
 * Bedrock 1.12.0 骨骼几何体运行时渲染模型（V17.1 伪曲面肌肉法线 + 纯外轮廓胶囊柔光晕壳升级版）：
 * 1. suitShaderMode：对每个实心方块顶点注入「56% 面法线 + 44% 局部径向肌肉曲率法线」，消除 90° 纸盒硬折棱；
 * 2. renderAuraShell：仅提取 14 根主躯干/四肢核心骨骼的首个基础体积块（完全跳过双层外头盔 outer_hat、头冠、胸肌浮雕贴片与护甲薄片），
 *    对 8 个角点执行椭球圆角收缩（Corner Spherization），并注入纯平滑径向法线与归一化面内坐标 UV [0..1]，
 *    配合 GL_FRONT 背面反转剔除与硬件深度遮挡，从根源上 100% 根除任何“透明塑料方盒双层棱线”！
 */
public final class BedrockGeoModel {
    private static final Set<String> CORE_AURA_BONES = Set.of(
            "head", "waist", "torso", "chest",
            "arm_l", "forearm_l", "hand_l",
            "arm_r", "forearm_r", "hand_r",
            "leg_l", "shin_l", "leg_r", "shin_r"
    );

    private static final int MODE_LEGACY = 0;
    private static final int MODE_SUIT_SHADER = 1;
    private static final int MODE_AURA_SHELL = 2;

    private final int textureWidth;
    private final int textureHeight;
    private final List<Bone> rootBones;
    private final Map<String, Bone> allBones;

    public BedrockGeoModel(int textureWidth, int textureHeight, List<Bone> rootBones, Map<String, Bone> allBones) {
        this.textureWidth = textureWidth;
        this.textureHeight = textureHeight;
        this.rootBones = rootBones;
        this.allBones = allBones;
    }

    public int textureWidth() {
        return textureWidth;
    }

    public int textureHeight() {
        return textureHeight;
    }

    public Map<String, Bone> allBones() {
        return Collections.unmodifiableMap(allBones);
    }

    public boolean hasBone(String name) {
        return allBones.containsKey(name);
    }

    public int totalPolyCount() {
        int count = 0;
        for (Bone b : allBones.values()) {
            if (b.polyMesh() != null) {
                count += b.polyMesh().polys().size();
            }
        }
        return count;
    }

    public int totalCubeCount() {
        int count = 0;
        for (Bone b : allBones.values()) {
            count += b.cubes().size();
        }
        return count;
    }

    public record BonePose(float rxDeg, float ryDeg, float rzDeg, float tx, float ty, float tz, float scale) {
        public BonePose(float rxDeg, float ryDeg, float rzDeg, float scale) {
            this(rxDeg, ryDeg, rzDeg, 0.0f, 0.0f, 0.0f, scale);
        }

        public static BonePose rot(float rx, float ry, float rz) {
            return new BonePose(rx, ry, rz, 0.0f, 0.0f, 0.0f, 1.0f);
        }

        public static BonePose transRot(float tx, float ty, float tz, float rx, float ry, float rz) {
            return new BonePose(rx, ry, rz, tx, ty, tz, 1.0f);
        }
    }

    public void render(
            PoseStack poseStack,
            VertexConsumer vc,
            int packedLight,
            int packedOverlay,
            int tintArgb,
            Map<String, BonePose> animPoses,
            Map<String, Integer> boneColorOverrides
    ) {
        poseStack.pushPose();
        for (Bone root : rootBones) {
            renderBone(root, 0f, 0f, 0f, poseStack, vc, packedLight, packedOverlay, tintArgb, animPoses, boneColorOverrides, MODE_LEGACY);
        }
        poseStack.popPose();
    }

    public void renderSuitShader(
            PoseStack poseStack,
            VertexConsumer suitBuf,
            Map<String, BonePose> animPoses
    ) {
        renderSuitShader(poseStack, suitBuf, animPoses, null);
    }

    public void renderSuitShader(
            PoseStack poseStack,
            VertexConsumer suitBuf,
            Map<String, BonePose> animPoses,
            Map<String, Integer> boneColorOverrides
    ) {
        poseStack.pushPose();
        for (Bone root : rootBones) {
            renderBone(root, 0f, 0f, 0f, poseStack, suitBuf, 0, 0, 0xFFFFFFFF, animPoses, boneColorOverrides, MODE_SUIT_SHADER);
        }
        poseStack.popPose();
    }

    /**
     * 纯外轮廓胶囊气场壳渲染：仅输出核心体积骨骼的基础体块并执行角点椭球圆化，彻底杜绝双层头盔与浮雕薄片产生透明方盒内棱线！
     */
    public void renderAuraShell(
            PoseStack poseStack,
            VertexConsumer auraBuf,
            Map<String, BonePose> animPoses
    ) {
        poseStack.pushPose();
        for (Bone root : rootBones) {
            renderBone(root, 0f, 0f, 0f, poseStack, auraBuf, 0, 0, 0xFFFFFFFF, animPoses, null, MODE_AURA_SHELL);
        }
        poseStack.popPose();
    }

    public void renderSingleBone(String boneName, PoseStack poseStack, VertexConsumer vc,
                                 int packedLight, int packedOverlay, int tintArgb) {
        Bone bone = allBones.get(boneName);
        if (bone == null) return;
        float px = bone.pivot()[0] / 16f;
        float py = bone.pivot()[1] / 16f;
        float pz = bone.pivot()[2] / 16f;
        renderBone(bone, px, py, pz, poseStack, vc, packedLight, packedOverlay, tintArgb, null, null, MODE_LEGACY);
    }

    public void renderSingleBoneSuitShader(String boneName, PoseStack poseStack, VertexConsumer suitBuf) {
        renderSingleBoneSuitShader(boneName, poseStack, suitBuf, null);
    }

    public void renderSingleBoneSuitShader(String boneName, PoseStack poseStack, VertexConsumer suitBuf,
                                           Map<String, BonePose> animPoses) {
        Bone bone = allBones.get(boneName);
        if (bone == null) return;
        float px = bone.pivot()[0] / 16f;
        float py = bone.pivot()[1] / 16f;
        float pz = bone.pivot()[2] / 16f;
        renderBone(bone, px, py, pz, poseStack, suitBuf, 0, 0, 0xFFFFFFFF, animPoses, null, MODE_SUIT_SHADER);
    }

    public void renderSingleBoneAuraShell(String boneName, PoseStack poseStack, VertexConsumer auraBuf,
                                          Map<String, BonePose> animPoses) {
        Bone bone = allBones.get(boneName);
        if (bone == null) return;
        float px = bone.pivot()[0] / 16f;
        float py = bone.pivot()[1] / 16f;
        float pz = bone.pivot()[2] / 16f;
        renderBone(bone, px, py, pz, poseStack, auraBuf, 0, 0, 0xFFFFFFFF, animPoses, null, MODE_AURA_SHELL);
    }

    private void renderBone(
            Bone bone,
            float parentPx, float parentPy, float parentPz,
            PoseStack poseStack,
            VertexConsumer vc,
            int packedLight,
            int packedOverlay,
            int tintArgb,
            Map<String, BonePose> animPoses,
            Map<String, Integer> boneColorOverrides,
            int mode
    ) {
        BonePose dyn = animPoses == null ? null : animPoses.get(bone.name());
        if (dyn != null && dyn.scale() <= 0.01f) {
            return;
        }

        poseStack.pushPose();
        float px = bone.pivot()[0] / 16f;
        float py = bone.pivot()[1] / 16f;
        float pz = bone.pivot()[2] / 16f;

        poseStack.translate(px - parentPx, py - parentPy, pz - parentPz);

        if (dyn != null && (dyn.tx() != 0f || dyn.ty() != 0f || dyn.tz() != 0f)) {
            poseStack.translate(dyn.tx() / 16f, dyn.ty() / 16f, dyn.tz() / 16f);
        }

        if (bone.rotation()[2] != 0) poseStack.mulPose(Axis.ZP.rotationDegrees(bone.rotation()[2]));
        if (bone.rotation()[1] != 0) poseStack.mulPose(Axis.YP.rotationDegrees(bone.rotation()[1]));
        if (bone.rotation()[0] != 0) poseStack.mulPose(Axis.XP.rotationDegrees(bone.rotation()[0]));

        if (dyn != null) {
            if (dyn.rzDeg() != 0) poseStack.mulPose(Axis.ZP.rotationDegrees(dyn.rzDeg()));
            if (dyn.ryDeg() != 0) poseStack.mulPose(Axis.YP.rotationDegrees(dyn.ryDeg()));
            if (dyn.rxDeg() != 0) poseStack.mulPose(Axis.XP.rotationDegrees(dyn.rxDeg()));
            if (dyn.scale() != 1.0f) poseStack.scale(dyn.scale(), dyn.scale(), dyn.scale());
        }

        int boneTint = tintArgb;
        if (mode == MODE_SUIT_SHADER && "color_timer".equals(bone.name())) {
            boneTint = 0x80FFFFFF;
        } else if (boneColorOverrides != null && boneColorOverrides.containsKey(bone.name())) {
            boneTint = boneColorOverrides.get(bone.name());
        }

        if (mode == MODE_AURA_SHELL) {
            if (CORE_AURA_BONES.contains(bone.name()) && !bone.cubes().isEmpty()) {
                renderAuraCapsuleCube(bone.cubes().get(0), bone.pivot(), poseStack, vc, boneTint);
            }
        } else {
            for (Cube cube : bone.cubes()) {
                renderCube(cube, bone.pivot(), poseStack, vc, packedLight, packedOverlay, boneTint, mode == MODE_SUIT_SHADER);
            }
            if (bone.polyMesh() != null) {
                renderPolyMesh(bone.polyMesh(), bone.pivot(), poseStack, vc, packedLight, packedOverlay, boneTint, mode == MODE_SUIT_SHADER);
            }
        }

        for (Bone child : bone.children()) {
            renderBone(child, px, py, pz, poseStack, vc, packedLight, packedOverlay, tintArgb, animPoses, boneColorOverrides, mode);
        }
        poseStack.popPose();
    }

    private void renderAuraCapsuleCube(
            Cube cube, float[] bonePivot, PoseStack poseStack, VertexConsumer vc, int argb
    ) {
        float bpx = bonePivot[0] / 16f;
        float bpy = bonePivot[1] / 16f;
        float bpz = bonePivot[2] / 16f;

        float inf = cube.inflate() / 16f;
        float x0 = cube.origin()[0] / 16f - bpx - inf;
        float y0 = cube.origin()[1] / 16f - bpy - inf;
        float z0 = cube.origin()[2] / 16f - bpz - inf;
        float sx = cube.size()[0] / 16f + inf * 2f;
        float sy = cube.size()[1] / 16f + inf * 2f;
        float sz = cube.size()[2] / 16f + inf * 2f;

        float cx = x0 + sx * 0.5f;
        float cy = y0 + sy * 0.5f;
        float cz = z0 + sz * 0.5f;
        float rx = Math.max(sx * 0.5f, 0.004f) * 1.035f;
        float ry = Math.max(sy * 0.5f, 0.004f) * 1.025f;
        float rz = Math.max(sz * 0.5f, 0.004f) * 1.035f;

        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;

        PoseStack.Pose pose = poseStack.last();
        Matrix4f mat = pose.pose();

        // 16x10 连续曲面超椭球胶囊壳（严格向外 GL_CCW 绕序 + C1 连续解析法线）：
        // 配合 GL_CULL_FACE = GL_FRONT 背面反转渲染，360° 任意视角下外轮廓处 dot(-N, V) 严格连续收敛至 0.000，100% 根除任何直线方盒棱边！
        final int slices = 16;
        final int stacks = 10;
        for (int i = 0; i < stacks; i++) {
            float v0 = (float) i / stacks;
            float v1 = (float) (i + 1) / stacks;
            double phi0 = Math.PI * v0;
            double phi1 = Math.PI * v1;
            for (int j = 0; j < slices; j++) {
                float u0 = (float) j / slices;
                float u1 = (float) (j + 1) / slices;
                double th0 = Math.PI * 2.0 * u0;
                double th1 = Math.PI * 2.0 * u1;

                emitSuperEllipsoidAuraVert(pose, mat, vc, phi0, th0, u0, v0, cx, cy, cz, rx, ry, rz, r, g, b, a);
                emitSuperEllipsoidAuraVert(pose, mat, vc, phi0, th1, u1, v0, cx, cy, cz, rx, ry, rz, r, g, b, a);
                emitSuperEllipsoidAuraVert(pose, mat, vc, phi1, th1, u1, v1, cx, cy, cz, rx, ry, rz, r, g, b, a);
                emitSuperEllipsoidAuraVert(pose, mat, vc, phi1, th0, u0, v1, cx, cy, cz, rx, ry, rz, r, g, b, a);
            }
        }
    }

    private static float spow(double val, double exp) {
        if (val == 0.0) return 0.0f;
        return (float) (Math.copySign(Math.pow(Math.abs(val), exp), val));
    }

    private static void emitSuperEllipsoidAuraVert(
            PoseStack.Pose pose, Matrix4f mat, VertexConsumer vc,
            double phi, double theta, float u, float v,
            float cx, float cy, float cz,
            float rx, float ry, float rz,
            int r, int g, int b, int a
    ) {
        final double e1 = 0.68;
        final double e2 = 0.68;
        double sinPhi = Math.sin(phi);
        double cosPhi = Math.cos(phi);
        double cosTh = Math.cos(theta);
        double sinTh = Math.sin(theta);

        float ux = spow(sinPhi, e1) * spow(cosTh, e2);
        float uy = spow(cosPhi, e1);
        float uz = spow(sinPhi, e1) * spow(sinTh, e2);

        float vx = cx + ux * rx;
        float vy = cy + uy * ry;
        float vz = cz + uz * rz;

        float nx = (spow(sinPhi, 2.0 - e1) * spow(cosTh, 2.0 - e2)) / rx;
        float ny = spow(cosPhi, 2.0 - e1) / ry;
        float nz = (spow(sinPhi, 2.0 - e1) * spow(sinTh, 2.0 - e2)) / rz;
        float nLen = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (nLen > 1.0e-5f) {
            nx /= nLen;
            ny /= nLen;
            nz /= nLen;
        } else {
            nx = 0f;
            ny = (cosPhi >= 0.0) ? 1f : -1f;
            nz = 0f;
        }

        Vector3f wn = new Vector3f(nx, ny, nz).mul(pose.normal());
        float wLen = wn.length();
        if (wLen > 1.0e-5f) {
            wn.div(wLen);
        }
        vc.addVertex(mat, vx, vy, vz).setUv(u, v).setColor(r, g, b, a).setNormal(wn.x, wn.y, wn.z);
    }

    private void renderPolyMesh(
            PolyMesh mesh, float[] bonePivot, PoseStack poseStack, VertexConsumer vc,
            int packedLight, int packedOverlay, int argb, boolean suitShaderMode
    ) {
        float bpx = bonePivot[0] / 16f;
        float bpy = bonePivot[1] / 16f;
        float bpz = bonePivot[2] / 16f;

        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;

        Matrix4f mat = poseStack.last().pose();
        PoseStack.Pose pose = poseStack.last();
        float[][] positions = mesh.positions();
        float[][] normals = mesh.normals();
        float[][] uvs = mesh.uvs();
        boolean normUv = mesh.normalizedUvs();

        Vector3f tmpN = new Vector3f();
        for (int[][] poly : mesh.polys()) {
            int nVerts = poly.length;
            if (nVerts < 3) continue;
            for (int k = 0; k < 4; k++) {
                int[] idx = poly[Math.min(k, nVerts - 1)];
                float[] p = positions[idx[0]];
                float[] nrm = normals[idx[1]];
                float[] uv = uvs[idx[2]];

                float vx = p[0] / 16f - bpx;
                float vy = p[1] / 16f - bpy;
                float vz = p[2] / 16f - bpz;

                float u = normUv ? uv[0] : (uv[0] / textureWidth);
                float v = normUv ? uv[1] : (uv[1] / textureHeight);

                tmpN.set(nrm[0], nrm[1], nrm[2]).mul(pose.normal());
                float nLen = tmpN.length();
                if (nLen > 1.0e-5f) {
                    tmpN.div(nLen);
                }
                if (suitShaderMode) {
                    vc.addVertex(mat, vx, vy, vz).setUv(u, v).setColor(r, g, b, a).setNormal(tmpN.x, tmpN.y, tmpN.z);
                } else {
                    vc.addVertex(mat, vx, vy, vz).setColor(r, g, b, a).setUv(u, v)
                            .setOverlay(packedOverlay).setLight(packedLight).setNormal(tmpN.x, tmpN.y, tmpN.z);
                }
            }
        }
    }

    private void renderCube(
            Cube cube, float[] bonePivot, PoseStack poseStack, VertexConsumer vc,
            int packedLight, int packedOverlay, int argb, boolean suitShaderMode
    ) {
        poseStack.pushPose();
        float bpx = bonePivot[0] / 16f;
        float bpy = bonePivot[1] / 16f;
        float bpz = bonePivot[2] / 16f;

        float cpx = cube.pivot()[0] / 16f;
        float cpy = cube.pivot()[1] / 16f;
        float cpz = cube.pivot()[2] / 16f;

        boolean hasCubeRot = cube.rotation()[0] != 0 || cube.rotation()[1] != 0 || cube.rotation()[2] != 0;
        if (hasCubeRot) {
            poseStack.translate(cpx - bpx, cpy - bpy, cpz - bpz);
            if (cube.rotation()[2] != 0) poseStack.mulPose(Axis.ZP.rotationDegrees(cube.rotation()[2]));
            if (cube.rotation()[1] != 0) poseStack.mulPose(Axis.YP.rotationDegrees(cube.rotation()[1]));
            if (cube.rotation()[0] != 0) poseStack.mulPose(Axis.XP.rotationDegrees(cube.rotation()[0]));
            poseStack.translate(-(cpx - bpx), -(cpy - bpy), -(cpz - bpz));
        }

        float inf = cube.inflate() / 16f;
        float x0 = cube.origin()[0] / 16f - bpx - inf;
        float y0 = cube.origin()[1] / 16f - bpy - inf;
        float z0 = cube.origin()[2] / 16f - bpz - inf;
        float sx = cube.size()[0] / 16f + inf * 2f;
        float sy = cube.size()[1] / 16f + inf * 2f;
        float sz = cube.size()[2] / 16f + inf * 2f;
        float x1 = x0 + sx;
        float y1 = y0 + sy;
        float z1 = z0 + sz;

        float cx = (x0 + x1) * 0.5f;
        float cy = (y0 + y1) * 0.5f;
        float cz = (z0 + z1) * 0.5f;
        float hx = Math.max(sx * 0.5f, 0.004f);
        float hy = Math.max(sy * 0.5f, 0.004f);
        float hz = Math.max(sz * 0.5f, 0.004f);

        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;

        Matrix4f mat = poseStack.last().pose();
        PoseStack.Pose pose = poseStack.last();

        float[][] pf = cube.perFaceUv();
        if (pf != null && pf.length == 6) {
            if (pf[0] != null) {
                float u0 = pf[0][0] / textureWidth, v0 = pf[0][1] / textureHeight;
                float u1 = (pf[0][0] + pf[0][2]) / textureWidth, v1 = (pf[0][1] + pf[0][3]) / textureHeight;
                emitQuad(pose, mat, vc, x1, y1, z0, x0, y1, z0, x0, y0, z0, x1, y0, z0, u0, v0, u1, v1, 0, 0, -1, cx, cy, cz, hx, hy, hz, packedLight, packedOverlay, r, g, b, a, suitShaderMode);
            }
            if (pf[1] != null) {
                float u0 = pf[1][0] / textureWidth, v0 = pf[1][1] / textureHeight;
                float u1 = (pf[1][0] + pf[1][2]) / textureWidth, v1 = (pf[1][1] + pf[1][3]) / textureHeight;
                emitQuad(pose, mat, vc, x0, y1, z1, x1, y1, z1, x1, y0, z1, x0, y0, z1, u0, v0, u1, v1, 0, 0, 1, cx, cy, cz, hx, hy, hz, packedLight, packedOverlay, r, g, b, a, suitShaderMode);
            }
            if (pf[2] != null) {
                float u0 = pf[2][0] / textureWidth, v0 = pf[2][1] / textureHeight;
                float u1 = (pf[2][0] + pf[2][2]) / textureWidth, v1 = (pf[2][1] + pf[2][3]) / textureHeight;
                emitQuad(pose, mat, vc, x1, y1, z1, x1, y1, z0, x1, y0, z0, x1, y0, z1, u0, v0, u1, v1, 1, 0, 0, cx, cy, cz, hx, hy, hz, packedLight, packedOverlay, r, g, b, a, suitShaderMode);
            }
            if (pf[3] != null) {
                float u0 = pf[3][0] / textureWidth, v0 = pf[3][1] / textureHeight;
                float u1 = (pf[3][0] + pf[3][2]) / textureWidth, v1 = (pf[3][1] + pf[3][3]) / textureHeight;
                emitQuad(pose, mat, vc, x0, y1, z0, x0, y1, z1, x0, y0, z1, x0, y0, z0, u0, v0, u1, v1, -1, 0, 0, cx, cy, cz, hx, hy, hz, packedLight, packedOverlay, r, g, b, a, suitShaderMode);
            }
            if (pf[4] != null) {
                float u0 = pf[4][0] / textureWidth, v0 = pf[4][1] / textureHeight;
                float u1 = (pf[4][0] + pf[4][2]) / textureWidth, v1 = (pf[4][1] + pf[4][3]) / textureHeight;
                emitQuad(pose, mat, vc, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, u0, v0, u1, v1, 0, 1, 0, cx, cy, cz, hx, hy, hz, packedLight, packedOverlay, r, g, b, a, suitShaderMode);
            }
            if (pf[5] != null) {
                float u0 = pf[5][0] / textureWidth, v0 = pf[5][1] / textureHeight;
                float u1 = (pf[5][0] + pf[5][2]) / textureWidth, v1 = (pf[5][1] + pf[5][3]) / textureHeight;
                emitQuad(pose, mat, vc, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, u0, v0, u1, v1, 0, -1, 0, cx, cy, cz, hx, hy, hz, packedLight, packedOverlay, r, g, b, a, suitShaderMode);
            }
            poseStack.popPose();
            return;
        }

        int w = Math.max(1, Math.round(cube.size()[0]));
        int h = Math.max(1, Math.round(cube.size()[1]));
        int d = Math.max(1, Math.round(cube.size()[2]));
        float u = cube.u();
        float v = cube.v();

        float u0, u1, v0, v1;

        u0 = (u + d) / textureWidth; u1 = (u + d + w) / textureWidth;
        v0 = (v + d) / textureHeight; v1 = (v + d + h) / textureHeight;
        if (cube.mirror()) { float t = u0; u0 = u1; u1 = t; }
        emitQuad(pose, mat, vc, x1, y1, z0, x0, y1, z0, x0, y0, z0, x1, y0, z0, u0, v0, u1, v1, 0, 0, -1, cx, cy, cz, hx, hy, hz, packedLight, packedOverlay, r, g, b, a, suitShaderMode);

        u0 = (u + d + w + d) / textureWidth; u1 = (u + d + w + d + w) / textureWidth;
        v0 = (v + d) / textureHeight; v1 = (v + d + h) / textureHeight;
        if (cube.mirror()) { float t = u0; u0 = u1; u1 = t; }
        emitQuad(pose, mat, vc, x0, y1, z1, x1, y1, z1, x1, y0, z1, x0, y0, z1, u0, v0, u1, v1, 0, 0, 1, cx, cy, cz, hx, hy, hz, packedLight, packedOverlay, r, g, b, a, suitShaderMode);

        u0 = (u + d + w) / textureWidth; u1 = (u + d + w + d) / textureWidth;
        v0 = (v + d) / textureHeight; v1 = (v + d + h) / textureHeight;
        if (cube.mirror()) { float t = u0; u0 = u1; u1 = t; }
        emitQuad(pose, mat, vc, x1, y1, z1, x1, y1, z0, x1, y0, z0, x1, y0, z1, u0, v0, u1, v1, 1, 0, 0, cx, cy, cz, hx, hy, hz, packedLight, packedOverlay, r, g, b, a, suitShaderMode);

        u0 = u / textureWidth; u1 = (u + d) / textureWidth;
        v0 = (v + d) / textureHeight; v1 = (v + d + h) / textureHeight;
        if (cube.mirror()) { float t = u0; u0 = u1; u1 = t; }
        emitQuad(pose, mat, vc, x0, y1, z0, x0, y1, z1, x0, y0, z1, x0, y0, z0, u0, v0, u1, v1, -1, 0, 0, cx, cy, cz, hx, hy, hz, packedLight, packedOverlay, r, g, b, a, suitShaderMode);

        u0 = (u + d) / textureWidth; u1 = (u + d + w) / textureWidth;
        v0 = v / textureHeight; v1 = (v + d) / textureHeight;
        if (cube.mirror()) { float t = u0; u0 = u1; u1 = t; }
        emitQuad(pose, mat, vc, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, u0, v0, u1, v1, 0, 1, 0, cx, cy, cz, hx, hy, hz, packedLight, packedOverlay, r, g, b, a, suitShaderMode);

        u0 = (u + d + w) / textureWidth; u1 = (u + d + w + w) / textureWidth;
        v0 = (v + d) / textureHeight; v1 = v / textureHeight;
        if (cube.mirror()) { float t = u0; u0 = u1; u1 = t; }
        emitQuad(pose, mat, vc, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, u0, v0, u1, v1, 0, -1, 0, cx, cy, cz, hx, hy, hz, packedLight, packedOverlay, r, g, b, a, suitShaderMode);

        poseStack.popPose();
    }

    private static void emitQuad(
            PoseStack.Pose pose, Matrix4f mat, VertexConsumer vc,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float u0, float v0, float u1, float v1,
            float nx, float ny, float nz,
            float cx, float cy, float cz,
            float hx, float hy, float hz,
            int light, int overlay, int r, int g, int b, int a,
            boolean suitShaderMode
    ) {
        if (suitShaderMode) {
            emitChamferedSuitVertex(pose, mat, vc, x0, y0, z0, u0, v0, nx, ny, nz, cx, cy, cz, hx, hy, hz, r, g, b, a);
            emitChamferedSuitVertex(pose, mat, vc, x1, y1, z1, u1, v0, nx, ny, nz, cx, cy, cz, hx, hy, hz, r, g, b, a);
            emitChamferedSuitVertex(pose, mat, vc, x2, y2, z2, u1, v1, nx, ny, nz, cx, cy, cz, hx, hy, hz, r, g, b, a);
            emitChamferedSuitVertex(pose, mat, vc, x3, y3, z3, u0, v1, nx, ny, nz, cx, cy, cz, hx, hy, hz, r, g, b, a);
            return;
        }
        Vector3f n = new Vector3f(nx, ny, nz).mul(pose.normal());
        vc.addVertex(mat, x0, y0, z0).setColor(r, g, b, a).setUv(u0, v0).setOverlay(overlay).setLight(light).setNormal(n.x, n.y, n.z);
        vc.addVertex(mat, x1, y1, z1).setColor(r, g, b, a).setUv(u1, v0).setOverlay(overlay).setLight(light).setNormal(n.x, n.y, n.z);
        vc.addVertex(mat, x2, y2, z2).setColor(r, g, b, a).setUv(u1, v1).setOverlay(overlay).setLight(light).setNormal(n.x, n.y, n.z);
        vc.addVertex(mat, x3, y3, z3).setColor(r, g, b, a).setUv(u0, v1).setOverlay(overlay).setLight(light).setNormal(n.x, n.y, n.z);
    }

    private static void emitChamferedSuitVertex(
            PoseStack.Pose pose, Matrix4f mat, VertexConsumer vc,
            float vx, float vy, float vz, float u, float v,
            float fnx, float fny, float fnz,
            float cx, float cy, float cz,
            float hx, float hy, float hz,
            int r, int g, int b, int a
    ) {
        float rx = (vx - cx) / hx;
        float ry = ((vy - cy) / hy) * 0.42f;
        float rz = (vz - cz) / hz;
        float rLen = (float) Math.sqrt(rx * rx + ry * ry + rz * rz);
        if (rLen > 1.0e-5f) {
            rx /= rLen;
            ry /= rLen;
            rz /= rLen;
        }
        float lx = fnx * 0.56f + rx * 0.44f;
        float ly = fny * 0.56f + ry * 0.44f;
        float lz = fnz * 0.56f + rz * 0.44f;
        Vector3f n = new Vector3f(lx, ly, lz).mul(pose.normal());
        float nLen = n.length();
        if (nLen > 1.0e-5f) {
            n.div(nLen);
        }
        vc.addVertex(mat, vx, vy, vz).setUv(u, v).setColor(r, g, b, a).setNormal(n.x, n.y, n.z);
    }

    public record PolyMesh(
            boolean normalizedUvs,
            float[][] positions,
            float[][] normals,
            float[][] uvs,
            List<int[][]> polys
    ) {}

    public record Cube(
            float[] origin, float[] size, float[] pivot, float[] rotation,
            float inflate, boolean mirror, float u, float v, float[][] perFaceUv
    ) {
        public Cube(float[] origin, float[] size, float[] pivot, float[] rotation,
                    float inflate, boolean mirror, float u, float v) {
            this(origin, size, pivot, rotation, inflate, mirror, u, v, null);
        }

        public boolean hasPerFaceUv() {
            return perFaceUv != null;
        }
    }

    public record Bone(
            String name, String parent, float[] pivot, float[] rotation,
            List<Cube> cubes, PolyMesh polyMesh, List<Bone> children
    ) {
        public Bone(String name, String parent, float[] pivot, float[] rotation, List<Cube> cubes) {
            this(name, parent, pivot, rotation, cubes, null, new ArrayList<>());
        }

        public Bone(String name, String parent, float[] pivot, float[] rotation, List<Cube> cubes, PolyMesh polyMesh) {
            this(name, parent, pivot, rotation, cubes, polyMesh, new ArrayList<>());
        }
    }
}
