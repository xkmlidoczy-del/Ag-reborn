package cn.aca.ultraman.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Random;

/**
 * 显存常驻宇宙几何缓存（零每帧 CPU 造球开销，V16.0）：
 * 1. skyDomeVbo：32×16 全封闭 360° 天球穹顶（无任何立方体棱角接缝或漏底）；
 * 2. unitSphereVbo：64×48 高精度法线单位球（供所有 3D 行星地表与背面大气散射外层复用）；
 * 3. starfieldVbo：4500 颗 360° 球面均匀采样切平面正交星海 VBO（幂律星等 + O/B/A/F/G/K/M 普朗克黑体光谱色温）；
 * 4. 420 颗 3D 环绕超空间/大气破空流线粒子：深空呈现冷白星流隧道，行星大气层内开启超级红球（1/2/3 档）时激活赤金等离子激波拉丝！
 */
public final class CosmicStarfieldVbo {
    public static final int STAR_COUNT = 4500;
    private static final int WARP_DUST_COUNT = 420;
    private static final float WARP_BOX_SIZE = 84.0f;

    private static VertexBuffer skyDomeVbo;
    private static VertexBuffer unitSphereVbo;
    private static VertexBuffer starfieldVbo;
    private static float[][] warpSeeds;

    // O/B/A/F/G/K/M 恒星黑体光谱色温采样表
    private static final int[][] SPECTRAL_PALETTE = {
            {155, 184, 255}, // O/B 蓝巨星
            {198, 218, 255}, // B/A 蓝白星
            {246, 249, 255}, // A/F 纯白主序星
            {255, 244, 224}, // G 型黄白恒星
            {255, 214, 162}, // K 型暖橙恒星
            {255, 172, 115}  // M 型红矮/红巨星
    };

    private CosmicStarfieldVbo() {}

    public static VertexBuffer skyDome() {
        if (skyDomeVbo == null || skyDomeVbo.isInvalid()) {
            if (skyDomeVbo != null) skyDomeVbo.close();
            skyDomeVbo = buildSkyDome(160.0f, 32, 16);
        }
        return skyDomeVbo;
    }

    public static VertexBuffer unitSphere() {
        if (unitSphereVbo == null || unitSphereVbo.isInvalid()) {
            if (unitSphereVbo != null) unitSphereVbo.close();
            unitSphereVbo = buildUnitSphere(64, 48);
        }
        return unitSphereVbo;
    }

    public static VertexBuffer starfield() {
        if (starfieldVbo == null || starfieldVbo.isInvalid()) {
            if (starfieldVbo != null) starfieldVbo.close();
            starfieldVbo = buildStarfield(STAR_COUNT, 148.0f);
        }
        return starfieldVbo;
    }

    private static VertexBuffer buildSkyDome(float radius, int slices, int stacks) {
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < stacks; i++) {
            double phi0 = Math.PI * (i / (double) stacks);
            double phi1 = Math.PI * ((i + 1) / (double) stacks);
            for (int j = 0; j < slices; j++) {
                double th0 = Math.PI * 2.0 * (j / (double) slices);
                double th1 = Math.PI * 2.0 * ((j + 1) / (double) slices);
                addDomeVert(buf, radius, phi0, th0);
                addDomeVert(buf, radius, phi0, th1);
                addDomeVert(buf, radius, phi1, th1);
                addDomeVert(buf, radius, phi1, th0);
            }
        }
        VertexBuffer vbo = new VertexBuffer(VertexBuffer.Usage.STATIC);
        vbo.bind();
        vbo.upload(buf.buildOrThrow());
        VertexBuffer.unbind();
        return vbo;
    }

    private static void addDomeVert(BufferBuilder buf, float r, double phi, double theta) {
        float x = (float) (Math.sin(phi) * Math.cos(theta)) * r;
        float y = (float) Math.cos(phi) * r;
        float z = (float) (Math.sin(phi) * Math.sin(theta)) * r;
        buf.addVertex(x, y, z).setColor(255, 255, 255, 255);
    }

    private static VertexBuffer buildUnitSphere(int slices, int stacks) {
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
        for (int i = 0; i < stacks; i++) {
            float v0 = i / (float) stacks;
            float v1 = (i + 1) / (float) stacks;
            double phi0 = Math.PI * v0;
            double phi1 = Math.PI * v1;
            for (int j = 0; j < slices; j++) {
                float u0 = j / (float) slices;
                float u1 = (j + 1) / (float) slices;
                double th0 = Math.PI * 2.0 * u0;
                double th1 = Math.PI * 2.0 * u1;
                addUnitSphereVert(buf, phi0, th0, u0, v0);
                addUnitSphereVert(buf, phi1, th0, u0, v1);
                addUnitSphereVert(buf, phi1, th1, u1, v1);
                addUnitSphereVert(buf, phi0, th1, u1, v0);
            }
        }
        VertexBuffer vbo = new VertexBuffer(VertexBuffer.Usage.STATIC);
        vbo.bind();
        vbo.upload(buf.buildOrThrow());
        VertexBuffer.unbind();
        return vbo;
    }

    private static void addUnitSphereVert(BufferBuilder buf, double phi, double theta, float u, float v) {
        float nx = (float) (Math.sin(phi) * Math.cos(theta));
        float ny = (float) Math.cos(phi);
        float nz = (float) (Math.sin(phi) * Math.sin(theta));
        buf.addVertex(nx, ny, nz)
                .setUv(u, v)
                .setColor(255, 255, 255, 255)
                .setNormal(nx, ny, nz);
    }

    private static VertexBuffer buildStarfield(int count, float radius) {
        Random rng = new Random(20261214L);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        Vector3f galNormal = new Vector3f(0.46f, 0.85f, -0.25f).normalize();

        for (int i = 0; i < count; i++) {
            double z;
            double theta = rng.nextDouble() * Math.PI * 2.0;
            Vector3f dir;
            if (i % 5 == 0) {
                float lat = (float) (rng.nextGaussian() * 0.16);
                Vector3f uAxis = new Vector3f(galNormal).cross(0f, 0f, 1f).normalize();
                Vector3f vAxis = new Vector3f(galNormal).cross(uAxis).normalize();
                dir = new Vector3f(uAxis).mul((float) Math.cos(theta) * Mth.cos(lat))
                        .add(new Vector3f(vAxis).mul((float) Math.sin(theta) * Mth.cos(lat)))
                        .add(new Vector3f(galNormal).mul(Mth.sin(lat)))
                        .normalize();
            } else {
                z = 2.0 * rng.nextDouble() - 1.0;
                double rxy = Math.sqrt(Math.max(0.0, 1.0 - z * z));
                dir = new Vector3f((float) (rxy * Math.cos(theta)), (float) z, (float) (rxy * Math.sin(theta))).normalize();
            }

            Vector3f refUp = Math.abs(dir.y) > 0.92f ? new Vector3f(1f, 0f, 0f) : new Vector3f(0f, 1f, 0f);
            Vector3f right = new Vector3f(refUp).cross(dir).normalize();
            Vector3f up = new Vector3f(dir).cross(right).normalize();

            double magRoll = rng.nextDouble();
            float size = 0.24f + 1.55f * (float) Math.pow(magRoll, 5.2);
            float rot = (float) (rng.nextDouble() * Math.PI * 0.5);
            float cr = Mth.cos(rot), sr = Mth.sin(rot);
            Vector3f tx = new Vector3f(right).mul(cr * size).add(new Vector3f(up).mul(sr * size));
            Vector3f ty = new Vector3f(up).mul(cr * size).sub(new Vector3f(right).mul(sr * size));

            double specRoll = rng.nextDouble();
            int idx = specRoll < 0.08 ? 0 : (specRoll < 0.22 ? 1 : (specRoll < 0.54 ? 2 : (specRoll < 0.76 ? 3 : (specRoll < 0.91 ? 4 : 5))));
            int[] rgb = SPECTRAL_PALETTE[idx];
            int alpha = (int) Mth.clamp(125 + 130 * Math.pow(magRoll, 0.75), 110, 255);

            Vector3f center = new Vector3f(dir).mul(radius);
            addStarCorner(buf, center, tx, ty, -1f, -1f, 0f, 0f, rgb, alpha);
            addStarCorner(buf, center, tx, ty,  1f, -1f, 1f, 0f, rgb, alpha);
            addStarCorner(buf, center, tx, ty,  1f,  1f, 1f, 1f, rgb, alpha);
            addStarCorner(buf, center, tx, ty, -1f,  1f, 0f, 1f, rgb, alpha);
        }

        VertexBuffer vbo = new VertexBuffer(VertexBuffer.Usage.STATIC);
        vbo.bind();
        vbo.upload(buf.buildOrThrow());
        VertexBuffer.unbind();
        return vbo;
    }

    private static void addStarCorner(BufferBuilder buf, Vector3f c, Vector3f tx, Vector3f ty,
                                      float sx, float sy, float u, float v, int[] rgb, int a) {
        float x = c.x + tx.x * sx + ty.x * sy;
        float y = c.y + tx.y * sx + ty.y * sy;
        float z = c.z + tx.z * sx + ty.z * sy;
        buf.addVertex(x, y, z).setUv(u, v).setColor(rgb[0], rgb[1], rgb[2], a);
    }

    public static void renderWarpStarStreaks(Matrix4f modelViewMat, Vec3 camPos, Vec3 velocity, float spaceFactor, int speedGear) {
        renderWarpStarStreaks(modelViewMat, camPos, velocity, spaceFactor, speedGear, false);
    }

    /**
     * 3D 环绕超空间星流与大气层超级红球破空激波流线（V16.0）：
     * - 深空巡航：冷白/冰蓝超空间星尘隧道；
     * - 行星大气层内开启超级红球（1/2/3 档）：突破 spaceFactor < 0.25 限制，直接激活赤红-璀璨金等离子破空流线！
     */
    public static void renderWarpStarStreaks(
            Matrix4f modelViewMat, Vec3 camPos, Vec3 velocity, float spaceFactor, int speedGear, boolean redSphereActive
    ) {
        double speed = velocity.length();
        float redSphereBoost = switch (speedGear) {
            case 3 -> 0.96f;
            case 2 -> 0.78f;
            default -> 0.56f;
        };
        float effectiveFactor = redSphereActive ? Math.max(spaceFactor, redSphereBoost) : spaceFactor;
        if (effectiveFactor < 0.25f || speed < 0.28) return;

        if (warpSeeds == null) {
            Random rng = new Random(998877L);
            warpSeeds = new float[WARP_DUST_COUNT][4];
            for (int i = 0; i < WARP_DUST_COUNT; i++) {
                warpSeeds[i][0] = rng.nextFloat() * WARP_BOX_SIZE;
                warpSeeds[i][1] = rng.nextFloat() * WARP_BOX_SIZE;
                warpSeeds[i][2] = rng.nextFloat() * WARP_BOX_SIZE;
                warpSeeds[i][3] = rng.nextFloat();
            }
        }

        Vec3 velDir = velocity.normalize();
        float gearLenMul = speedGear >= 3 ? 3.15f : (speedGear == 2 ? 2.35f : 1.75f);
        float streakLen = (float) Mth.clamp(speed * gearLenMul, 0.35, 20.0);
        float intensity = Mth.clamp((float) ((speed - 0.25) / 2.1) * effectiveFactor, 0.0f, 1.0f);
        if (intensity <= 0.02f) return;

        boolean atmoCrimsonMode = redSphereActive && spaceFactor < 0.65f;
        float plasmaMix = atmoCrimsonMode ? (1.0f - spaceFactor / 0.65f) : 0.0f;

        RenderSystem.enableBlend();
        RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA,
                com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float half = WARP_BOX_SIZE * 0.5f;

        for (int i = 0; i < WARP_DUST_COUNT; i++) {
            float rx = wrapCoord(warpSeeds[i][0] - (float) camPos.x, WARP_BOX_SIZE) - half;
            float ry = wrapCoord(warpSeeds[i][1] - (float) camPos.y, WARP_BOX_SIZE) - half;
            float rz = wrapCoord(warpSeeds[i][2] - (float) camPos.z, WARP_BOX_SIZE) - half;

            float distSq = rx * rx + ry * ry + rz * rz;
            if (distSq < 3.2f || distSq > half * half) continue;

            Vector3f head = new Vector3f(rx, ry, rz);
            Vector3f tail = new Vector3f(
                    rx - (float) velDir.x * streakLen,
                    ry - (float) velDir.y * streakLen,
                    rz - (float) velDir.z * streakLen
            );
            Vector3f side = new Vector3f(head).cross((float) velDir.x, (float) velDir.y, (float) velDir.z);
            float sideLen = side.length();
            if (sideLen < 0.001f) continue;
            side.div(sideLen).mul(speedGear >= 3 ? 0.082f : (speedGear == 2 ? 0.064f : 0.050f));

            float distFade = 1.0f - (float) Math.sqrt(distSq) / half;
            int aHead = (int) Mth.clamp(intensity * distFade * 240f, 0f, 255f);
            if (aHead < 6) continue;

            boolean warm = warpSeeds[i][3] > 0.62f;
            int spaceR = warm ? 255 : 175;
            int spaceG = warm ? 230 : 238;
            int spaceB = 255;

            int atmoR = 255;
            int atmoG = warm ? 208 : 96;
            int atmoB = warm ? 112 : 76;

            int cr = (int) Mth.lerp(plasmaMix, spaceR, atmoR);
            int cg = (int) Mth.lerp(plasmaMix, spaceG, atmoG);
            int cb = (int) Mth.lerp(plasmaMix, spaceB, atmoB);

            int hr = 255;
            int hg = (int) Mth.lerp(plasmaMix, 255, 236);
            int hb = (int) Mth.lerp(plasmaMix, 255, 205);

            buf.addVertex(modelViewMat, head.x - side.x, head.y - side.y, head.z - side.z).setColor(hr, hg, hb, aHead);
            buf.addVertex(modelViewMat, head.x + side.x, head.y + side.y, head.z + side.z).setColor(hr, hg, hb, aHead);
            buf.addVertex(modelViewMat, tail.x + side.x, tail.y + side.y, tail.z + side.z).setColor(cr, cg, cb, 0);
            buf.addVertex(modelViewMat, tail.x - side.x, tail.y - side.y, tail.z - side.z).setColor(cr, cg, cb, 0);
        }

        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static float wrapCoord(float v, float period) {
        float m = v % period;
        return m < 0f ? m + period : m;
    }
}
