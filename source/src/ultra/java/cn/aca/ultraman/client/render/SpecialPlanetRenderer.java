package cn.aca.ultraman.client.render;

import cn.aca.ultraman.world.CosmicTransitionMath;
import cn.aca.ultraman.world.CosmicTransitionMath.ShatterSpec;
import cn.aca.ultraman.world.SpaceTravelManager;
import cn.aca.ultraman.world.SpaceTravelManager.PlanetTarget;
import cn.aca.ultraman.world.UltraDimensions;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * 特殊与破碎星球 3D 奇观渲染器：
 * 1. 暴露内核心能量光晕（Exposed Core Plasma Shell）：为破碎星球叠加脉动核热辉光壳；
 * 2. 环绕浮空碎裂陆块（Detached Crust Shards）：确定性多棱角 3D 浮空大陆碎片，1.06R–1.55R 倾轨自转，
 *    顶面匹配星壳岩色、底面与断口呈现炽热熔核/绿氪石自发光；
 * 3. 特殊天体光环：棱镜水晶星彩虹折射薄环、安培拉黑日金环日冕、巴贝尔诺亚金色双细环；
 * 4. 红巨星「拉奥」日冕与洛希极限 3D 贝塞尔曲线吸积流（氪星向阳面持续被撕扯卷入拉奥，含熔岩/绿氪石碎屑）；
 * 5. 地表特殊天幕：末日氪星压顶 65° 巨型红巨星拉奥、那美克星三恒星永昼、L77 双星黄昏、安培拉黑日金环。
 */
public final class SpecialPlanetRenderer {
    private static final int MAX_STREAM_RIBBONS = 7;
    private static final int STREAM_SEGMENTS = 32;
    private static final int STREAM_DEBRIS_COUNT = 36;

    private record ShardDescriptor(
            float orbitRadiusRatio,
            float orbitAngle0,
            float orbitSpeed,
            float orbitInclination,
            float orbitNode,
            float tumbleSpeedX,
            float tumbleSpeedY,
            float sizeX,
            float sizeY,
            float sizeZ,
            float phase,
            boolean greenCrystalTint,
            float[] ringAngles,
            float[] ringRadii,
            float[] topJitter,
            float tipOffX,
            float tipOffZ
    ) {}

    private static final Map<String, ShardDescriptor[]> SHARD_CACHE = new HashMap<>();

    private SpecialPlanetRenderer() {}

    /** 返回 shader 用的稳定星球种子（用于控制矿脉色系与裂纹布局）。 */
    public static float shaderSeedForPlanet(String texId) {
        if (texId == null) return 0.0f;
        return switch (texId) {
            case "planet_namek" -> 1.0f;
            case "planet_krypton_doomsday" -> 2.0f;
            case "planet_empera_forge" -> 3.0f;
            case "planet_l77" -> 4.0f;
            case "monster_graveyard" -> 5.0f;
            default -> 6.0f + Math.abs(texId.hashCode() % 11) * 0.37f;
        };
    }

    /** 返回 shader 用的裂纹频率缩放。 */
    public static float crackScaleForPlanet(String texId) {
        if (texId == null) return 3.6f;
        return switch (texId) {
            case "planet_krypton_doomsday" -> 3.2f;
            case "planet_namek" -> 3.7f;
            case "planet_empera_forge" -> 4.1f;
            case "planet_l77" -> 4.4f;
            case "monster_graveyard" -> 3.9f;
            default -> 3.6f;
        };
    }

    /**
     * 在星球本体 Pass 0/1 绘制完毕后调用，叠加：
     * - 暴露内核心能量光晕壳
     * - 环绕浮空 3D 碎裂陆块
     * - 特殊天体光环（棱镜彩虹环 / 安培拉黑日金环 / 巴贝尔诺亚双金环）
     */
    public static void drawSpecialAttachments(
            Matrix4f modelViewMat,
            Matrix4f cosmicProj,
            String texId,
            Vector3f relCenter,
            float planetRadius,
            float tiltRad,
            float alphaFade,
            Vector3f sunDir,
            float timeSec
    ) {
        if (alphaFade <= 0.004f || texId == null) return;

        ShatterSpec spec = CosmicTransitionMath.shatterSpecForPlanetId(texId);
        if (spec != null && spec.shatterFactor() > 0.001f) {
            drawExposedCoreGlowShell(modelViewMat, cosmicProj, texId, relCenter, planetRadius, spec, alphaFade, timeSec);
            drawDetachedShards(modelViewMat, cosmicProj, texId, relCenter, planetRadius, tiltRad, spec, alphaFade, sunDir, timeSec);
            if ("planet_namek".equals(texId)) {
                drawNamekEruptionPlumes(modelViewMat, cosmicProj, relCenter, planetRadius, alphaFade, timeSec);
            }
        }

        switch (texId) {
            case "planet_prism_xmas" -> drawPrismRainbowRing(modelViewMat, cosmicProj, relCenter, planetRadius, tiltRad, alphaFade, timeSec);
            case "planet_empera_forge" -> drawEmperaBlackSunCoronaRing(modelViewMat, cosmicProj, relCenter, planetRadius, tiltRad, alphaFade, timeSec, true);
            case "planet_babel" -> drawBabelNoaGoldRing(modelViewMat, cosmicProj, relCenter, planetRadius, tiltRad, alphaFade, timeSec);
            case "companion_rao" -> drawRaoSupergiantCorona(modelViewMat, cosmicProj, relCenter, planetRadius, alphaFade, timeSec, true);
            default -> {}
        }
    }

    /** 破碎星球的温和核热外缘辉光（那美克星使用暗红-炽橙熔火色，杜绝整颗黄白泛光）。 */
    private static void drawExposedCoreGlowShell(
            Matrix4f modelViewMat, Matrix4f cosmicProj, String texId, Vector3f relCenter,
            float planetRadius, ShatterSpec spec, float alphaFade, float timeSec
    ) {
        boolean isNamek = "planet_namek".equals(texId);
        float pulse = 0.88f + 0.12f * Mth.sin(timeSec * 2.2f + planetRadius * 0.07f);
        float glowStrength = Mth.clamp(spec.shatterFactor() * (isNamek ? 0.22f : 0.26f) * pulse * alphaFade, 0.0f, 0.28f);
        if (glowStrength <= 0.01f) return;

        int r = isNamek ? 255 : (int) Mth.clamp(spec.coreR() * 255f, 0f, 255f);
        int g = isNamek ? 78  : (int) Mth.clamp(spec.coreG() * 255f, 0f, 255f);
        int b = isNamek ? 22  : (int) Mth.clamp(spec.coreB() * 255f, 0f, 255f);
        int a = (int) Mth.clamp(glowStrength * (isNamek ? 76f : 88f), 0f, isNamek ? 26f : 34f);

        Matrix4f prevProj = RenderSystem.getProjectionMatrix();
        RenderSystem.setProjectionMatrix(cosmicProj, VertexSorting.DISTANCE_TO_ORIGIN);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO
        );
        RenderSystem.enableCull();
        GL11.glCullFace(GL11.GL_FRONT);

        ShaderInstance shader = GameRenderer.getPositionColorShader();
        if (shader != null) {
            PoseStack pose = new PoseStack();
            pose.mulPose(modelViewMat);
            pose.translate(relCenter.x, relCenter.y, relCenter.z);
            float shellR = planetRadius * (1.035f + 0.055f * spec.shatterFactor());
            pose.scale(shellR, shellR, shellR);

            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            // Compact glowing icosphere-like multi-band shell using 16x10 rings for negligible cost
            int slices = 18;
            int stacks = 10;
            Matrix4f mat = pose.last().pose();
            for (int i = 0; i < stacks; i++) {
                float phi0 = (float) (Math.PI * i / stacks);
                float phi1 = (float) (Math.PI * (i + 1) / stacks);
                for (int j = 0; j < slices; j++) {
                    float th0 = (float) (Math.PI * 2.0 * j / slices);
                    float th1 = (float) (Math.PI * 2.0 * (j + 1) / slices);
                    addColorSphereVert(buf, mat, phi0, th0, r, g, b, a);
                    addColorSphereVert(buf, mat, phi1, th0, r, g, b, a);
                    addColorSphereVert(buf, mat, phi1, th1, r, g, b, a);
                    addColorSphereVert(buf, mat, phi0, th1, r, g, b, a);
                }
            }
            BufferUploader.drawWithShader(buf.buildOrThrow());
        }

        GL11.glCullFace(GL11.GL_BACK);
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.setProjectionMatrix(prevProj, VertexSorting.DISTANCE_TO_ORIGIN);
    }

    /** 绕轨缓旋的有真实厚度的 3D 不规则锯齿状断裂地壳岩块（7 边起伏顶面 + 分层岩崖侧壁 + 发光撕裂龙骨，法线明暗 + 闭合绕序）。 */
    private static void drawDetachedShards(
            Matrix4f modelViewMat, Matrix4f cosmicProj, String texId,
            Vector3f relCenter, float planetRadius, float tiltRad,
            ShatterSpec spec, float alphaFade, Vector3f sunDir, float timeSec
    ) {
        int count = Mth.clamp(spec.shardCount(), 0, 36);
        if (count <= 0) return;

        ShardDescriptor[] shards = SHARD_CACHE.computeIfAbsent(texId + ":v3:" + count, k -> generateShards(texId, count));
        int[] topRgb = shardTopColor(texId);
        int[] strataRgb = shardStrataColor(texId);
        boolean isNamek = "planet_namek".equals(texId);
        int coreR = isNamek ? 255 : (int) Mth.clamp(spec.coreR() * 255f, 0f, 255f);
        int coreG = isNamek ? 84  : (int) Mth.clamp(spec.coreG() * 255f, 0f, 255f);
        int coreB = isNamek ? 20  : (int) Mth.clamp(spec.coreB() * 255f, 0f, 255f);
        int alpha = (int) Mth.clamp(alphaFade * 255f, 0f, 255f);

        Matrix4f prevProj = RenderSystem.getProjectionMatrix();
        RenderSystem.setProjectionMatrix(cosmicProj, VertexSorting.DISTANCE_TO_ORIGIN);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        GL11.glCullFace(GL11.GL_BACK);
        if (alphaFade < 0.995f) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
        } else {
            RenderSystem.disableBlend();
        }
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Vector3f shardWorldDir = new Vector3f();
        Vector3f localLight = new Vector3f();

        for (ShardDescriptor s : shards) {
            float orbitAng = s.orbitAngle0 + timeSec * s.orbitSpeed;
            float rOrb = planetRadius * s.orbitRadiusRatio;
            float lx = Mth.cos(orbitAng) * rOrb;
            float lz = Mth.sin(orbitAng) * rOrb;
            float ly = Mth.sin(orbitAng * 1.15f + s.phase) * rOrb * s.orbitInclination;

            // Global sun side shade keeps far-side boulders moody while lit-side cliffs pop
            shardWorldDir.set(lx, ly, lz).normalize();
            float globalSun = 0.42f + 0.58f * Mth.clamp(shardWorldDir.dot(sunDir) * 0.5f + 0.5f, 0.0f, 1.0f);

            float pulse = 0.78f + 0.22f * Mth.sin(timeSec * 2.6f + s.phase);
            int er, eg, eb;
            if (s.greenCrystalTint) {
                er = (int) (36 * pulse);
                eg = (int) (245 * pulse);
                eb = (int) (108 * pulse);
            } else {
                er = (int) Mth.clamp(coreR * pulse * 0.95f, 0f, 255f);
                eg = (int) Mth.clamp(coreG * pulse * 0.95f, 0f, 255f);
                eb = (int) Mth.clamp(coreB * pulse * 0.95f, 0f, 255f);
            }

            PoseStack pose = new PoseStack();
            pose.mulPose(modelViewMat);
            pose.translate(relCenter.x, relCenter.y, relCenter.z);
            pose.mulPose(Axis.ZP.rotation(tiltRad));
            pose.mulPose(Axis.YP.rotation(s.orbitNode));
            pose.translate(lx, ly, lz);
            pose.mulPose(Axis.YP.rotation(-orbitAng + timeSec * s.tumbleSpeedY));
            pose.mulPose(Axis.XP.rotation(timeSec * s.tumbleSpeedX + s.phase));

            // Approximate light vector in chunk-local space so every bevel & cliff catches real directional light
            localLight.set(sunDir).rotateX(-(timeSec * s.tumbleSpeedX + s.phase)).rotateY(orbitAng - timeSec * s.tumbleSpeedY).normalize();

            float sx = planetRadius * s.sizeX;
            float sy = planetRadius * s.sizeY;
            float sz = planetRadius * s.sizeZ;
            emitVolumetricCrustChunk(buf, pose.last().pose(), s, sx, sy, sz,
                    topRgb, strataRgb, er, eg, eb, localLight, globalSun, alpha);
        }

        BufferUploader.drawWithShader(buf.buildOrThrow());

        GL11.glCullFace(GL11.GL_BACK);
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.setProjectionMatrix(prevProj, VertexSorting.DISTANCE_TO_ORIGIN);
    }

    /**
     * 闭合 3D 不规则锯齿状断裂地壳岩块（7 边）：
     * 顶面起伏岩冠 -> 宽肩斜坡 -> 厚实分层断崖侧壁 -> 内收焦黑下沿 -> 偏心撕裂熔核龙骨底锥。
     * 所有四边形自动按外法线校准绕序，配合 GL_BACK 剔除无缺面无纸片感。
     */
    private static void emitVolumetricCrustChunk(
            BufferBuilder buf, Matrix4f mat, ShardDescriptor s,
            float sx, float sy, float sz,
            int[] topRgb, int[] strataRgb,
            int er, int eg, int eb,
            Vector3f localLight, float globalSun, int alpha
    ) {
        int n = s.ringAngles.length;
        Vector3f[] top = new Vector3f[n];
        Vector3f[] shoulder = new Vector3f[n];
        Vector3f[] lower = new Vector3f[n];

        Vector3f topCenter = new Vector3f(0f, sy * 0.62f, 0f);
        Vector3f botTip = new Vector3f(sx * s.tipOffX, -sy * 1.08f, sz * s.tipOffZ);

        for (int i = 0; i < n; i++) {
            float ang = s.ringAngles[i];
            float rad = s.ringRadii[i];
            float c = Mth.cos(ang), sn = Mth.sin(ang);
            float hJit = s.topJitter[i];

            top[i] = new Vector3f(c * sx * rad * 0.78f, sy * (0.44f + 0.22f * hJit), sn * sz * rad * 0.78f);
            shoulder[i] = new Vector3f(c * sx * rad * 1.04f, sy * (0.14f + 0.14f * hJit), sn * sz * rad * 1.04f);
            lower[i] = new Vector3f(c * sx * rad * 0.70f, sy * (-0.36f - 0.16f * (1f - hJit)), sn * sz * rad * 0.70f);
        }

        Vector3f volCenter = new Vector3f(0f, -sy * 0.08f, 0f);
        Vector3f e1 = new Vector3f(), e2 = new Vector3f(), fNorm = new Vector3f(), fCenter = new Vector3f();

        // Reusable rock-to-core blended color helper values
        int crRim = (int) Mth.lerp(0.32f, strataRgb[0], er);
        int cgRim = (int) Mth.lerp(0.32f, strataRgb[1], eg);
        int cbRim = (int) Mth.lerp(0.32f, strataRgb[2], eb);

        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;

            // 1. Irregular top crust facet (continental plateau)
            emitLitOrientedQuad(buf, mat, topCenter, top[i], top[j], topCenter, volCenter, localLight, globalSun,
                    topRgb[0], topRgb[1], topRgb[2], topRgb[0], topRgb[1], topRgb[2], alpha, e1, e2, fNorm, fCenter, 0.0f);

            // 2. Upper rocky bevel (top crust -> cliff shoulder)
            emitLitOrientedQuad(buf, mat, top[i], shoulder[i], shoulder[j], top[j], volCenter, localLight, globalSun,
                    topRgb[0], topRgb[1], topRgb[2], strataRgb[0], strataRgb[1], strataRgb[2], alpha, e1, e2, fNorm, fCenter, 0.04f);

            // 3. Thick stratified cliff wall (shoulder -> lower scorched rim with subtle magma seam)
            emitLitOrientedQuad(buf, mat, shoulder[i], lower[i], lower[j], shoulder[j], volCenter, localLight, globalSun,
                    strataRgb[0], strataRgb[1], strataRgb[2], crRim, cgRim, cbRim, alpha, e1, e2, fNorm, fCenter, 0.14f);

            // 4. Tapered jagged glowing underside keel (lower rim -> deep core root tip)
            emitLitOrientedQuad(buf, mat, lower[i], botTip, botTip, lower[j], volCenter, localLight, globalSun,
                    crRim, cgRim, cbRim, er, eg, eb, alpha, e1, e2, fNorm, fCenter, 0.58f);
        }
    }

    private static void emitLitOrientedQuad(
            BufferBuilder buf, Matrix4f mat,
            Vector3f p0, Vector3f p1, Vector3f p2, Vector3f p3,
            Vector3f volCenter, Vector3f localLight, float globalSun,
            int rA, int gA, int bA,
            int rB, int gB, int bB,
            int alpha,
            Vector3f e1, Vector3f e2, Vector3f fNorm, Vector3f fCenter, float emissiveBoost
    ) {
        // Compute face normal using non-degenerate edge pair
        e1.set(p1).sub(p0);
        if (p2.distanceSquared(p1) > 1.0e-8f) e2.set(p2).sub(p0);
        else e2.set(p3).sub(p0);
        fNorm.set(e1).cross(e2);
        if (fNorm.lengthSquared() < 1.0e-10f) return;
        fNorm.normalize();

        fCenter.set(p0).add(p1).add(p2).add(p3).mul(0.25f).sub(volCenter);
        boolean flip = fNorm.dot(fCenter) < 0.0f;
        if (flip) fNorm.negate();

        float ndl = Mth.clamp(fNorm.dot(localLight) * 0.5f + 0.5f, 0.0f, 1.0f);
        float shade = Mth.clamp(Math.max(emissiveBoost, (0.28f + 0.72f * ndl) * globalSun), 0.16f, 1.0f);
        int srA = (int) Mth.clamp(rA * shade, 0f, 255f);
        int sgA = (int) Mth.clamp(gA * shade, 0f, 255f);
        int sbA = (int) Mth.clamp(bA * shade, 0f, 255f);
        float botShade = Math.max(shade, emissiveBoost * 1.18f);
        int srB = (int) Mth.clamp(rB * botShade, 0f, 255f);
        int sgB = (int) Mth.clamp(gB * botShade, 0f, 255f);
        int sbB = (int) Mth.clamp(bB * botShade, 0f, 255f);

        if (!flip) {
            buf.addVertex(mat, p0.x, p0.y, p0.z).setColor(srA, sgA, sbA, alpha);
            buf.addVertex(mat, p1.x, p1.y, p1.z).setColor(srB, sgB, sbB, alpha);
            buf.addVertex(mat, p2.x, p2.y, p2.z).setColor(srB, sgB, sbB, alpha);
            buf.addVertex(mat, p3.x, p3.y, p3.z).setColor(srA, sgA, sbA, alpha);
        } else {
            buf.addVertex(mat, p3.x, p3.y, p3.z).setColor(srA, sgA, sbA, alpha);
            buf.addVertex(mat, p2.x, p2.y, p2.z).setColor(srB, sgB, sbB, alpha);
            buf.addVertex(mat, p1.x, p1.y, p1.z).setColor(srB, sgB, sbB, alpha);
            buf.addVertex(mat, p0.x, p0.y, p0.z).setColor(srA, sgA, sbA, alpha);
        }
    }

    /** 简版小碎片（供洛希极限吸积流内翻滚熔岩/绿氪石碎屑复用）。 */
    private static void emitFacetedShard(
            BufferBuilder buf, Matrix4f mat,
            float sx, float sy, float sz,
            int tr, int tg, int tb,
            int er, int eg, int eb,
            int alpha
    ) {
        float t0x = -sx * 0.78f, t0z = -sz * 0.62f, t1x = sx * 0.88f, t1z = -sz * 0.48f;
        float t2x = sx * 0.66f, t2z = sz * 0.82f, t3x = -sx * 0.68f, t3z = sz * 0.68f;
        float topY = sy * 0.65f, botY = -sy * 0.95f;
        emitQuad(buf, mat, t0x, topY, t0z, t1x, topY, t1z, t2x, topY, t2z, t3x, topY, t3z, tr, tg, tb, tr, tg, tb, alpha);
        emitQuad(buf, mat, t0x, topY, t0z, t1x, topY, t1z, 0f, botY, 0f, 0f, botY, 0f, tr, tg, tb, er, eg, eb, alpha);
        emitQuad(buf, mat, t1x, topY, t1z, t2x, topY, t2z, 0f, botY, 0f, 0f, botY, 0f, tr, tg, tb, er, eg, eb, alpha);
        emitQuad(buf, mat, t2x, topY, t2z, t3x, topY, t3z, 0f, botY, 0f, 0f, botY, 0f, tr, tg, tb, er, eg, eb, alpha);
        emitQuad(buf, mat, t3x, topY, t3z, t0x, topY, t0z, 0f, botY, 0f, 0f, botY, 0f, tr, tg, tb, er, eg, eb, alpha);
    }

    private static void emitQuad(
            BufferBuilder buf, Matrix4f mat,
            float x0, float y0, float z0, float x1, float y1, float z1,
            float x2, float y2, float z2, float x3, float y3, float z3,
            int rTop, int gTop, int bTop,
            int rBot, int gBot, int bBot,
            int alpha
    ) {
        buf.addVertex(mat, x0, y0, z0).setColor(rTop, gTop, bTop, alpha);
        buf.addVertex(mat, x1, y1, z1).setColor(rTop, gTop, bTop, alpha);
        buf.addVertex(mat, x2, y2, z2).setColor(rBot, gBot, bBot, alpha);
        buf.addVertex(mat, x3, y3, z3).setColor(rBot, gBot, bBot, alpha);
    }

    private static int[] shardTopColor(String texId) {
        return switch (texId) {
            case "planet_namek" -> new int[]{24, 134, 86};
            case "planet_krypton_doomsday" -> new int[]{64, 58, 68};
            case "planet_empera_forge" -> new int[]{42, 34, 48};
            case "planet_l77" -> new int[]{162, 86, 52};
            case "monster_graveyard" -> new int[]{84, 62, 66};
            default -> new int[]{118, 122, 134};
        };
    }

    private static int[] shardStrataColor(String texId) {
        return switch (texId) {
            case "planet_namek" -> new int[]{44, 32, 34};
            case "planet_krypton_doomsday" -> new int[]{92, 78, 84};
            case "planet_empera_forge" -> new int[]{68, 44, 52};
            case "planet_l77" -> new int[]{122, 60, 42};
            case "monster_graveyard" -> new int[]{62, 46, 50};
            default -> new int[]{86, 88, 98};
        };
    }

    private static ShardDescriptor[] generateShards(String texId, int count) {
        Random rng = new Random(texId.hashCode() * 31L + 20261229L);
        boolean isKrypton = "planet_krypton_doomsday".equals(texId);
        boolean isNamek = "planet_namek".equals(texId);
        ShardDescriptor[] out = new ShardDescriptor[count];
        for (int i = 0; i < count; i++) {
            float angle0, orbitR, speed, inc, node;
            if (isNamek) {
                // DBZ Namek: two dramatic explosive blowout ejecta fans blasting outward from the twin grand rift wounds!
                boolean fanA = (i % 2 == 0);
                float baseAng = fanA ? -0.82f : 2.32f;
                angle0 = baseAng + (rng.nextFloat() - 0.5f) * 1.15f;
                orbitR = 1.07f + rng.nextFloat() * 0.64f;
                speed = 0.025f + rng.nextFloat() * 0.045f;
                inc = (fanA ? 0.22f : -0.24f) + (rng.nextFloat() - 0.5f) * 0.42f;
                node = (rng.nextFloat() - 0.5f) * 0.35f;
            } else {
                int band = i % 2;
                float baseCluster = band == 0 ? 0.0f : (float) Math.PI * 0.55f;
                angle0 = baseCluster + (i / (float) count) * (float) (Math.PI * 2.0) + (rng.nextFloat() - 0.5f) * 0.65f;
                orbitR = 1.09f + rng.nextFloat() * 0.42f;
                speed = (0.040f + rng.nextFloat() * 0.075f) * (band == 0 ? 1f : 0.72f);
                inc = (band == 0 ? 0.24f : -0.44f) + (rng.nextFloat() - 0.5f) * 0.34f;
                node = (band == 0 ? 0.15f : -0.62f) + (rng.nextFloat() - 0.5f) * 0.45f;
            }
            float tx = (rng.nextFloat() - 0.5f) * 0.30f;
            float ty = (rng.nextFloat() - 0.5f) * 0.38f;

            // Clear large / medium / small hierarchy with real 3D rock thickness (sy >= 0.65 * size)
            float tierRoll = rng.nextFloat();
            float sizeBase;
            if (isNamek && i < 6) {
                sizeBase = 0.095f + rng.nextFloat() * 0.045f; // Huge ripped Namek emerald continents
            } else if (tierRoll < 0.22f) {
                sizeBase = 0.078f + rng.nextFloat() * 0.036f; // Major continental chunk
            } else if (tierRoll < 0.64f) {
                sizeBase = 0.046f + rng.nextFloat() * 0.030f; // Medium boulder
            } else {
                sizeBase = 0.024f + rng.nextFloat() * 0.020f; // Fine debris chip
            }
            float sx = sizeBase * (0.85f + rng.nextFloat() * 0.55f);
            float sy = sizeBase * (0.68f + rng.nextFloat() * 0.46f);
            float sz = sizeBase * (0.80f + rng.nextFloat() * 0.50f);
            float phase = rng.nextFloat() * ((float) Math.PI * 2.0f);
            boolean greenCrystal = isKrypton && (i % 3 == 0);

            int verts = 7;
            float[] ringAngles = new float[verts];
            float[] ringRadii = new float[verts];
            float[] topJitter = new float[verts];
            for (int v = 0; v < verts; v++) {
                ringAngles[v] = (float) (v * Math.PI * 2.0 / verts) + (rng.nextFloat() - 0.5f) * 0.28f;
                ringRadii[v] = 0.62f + rng.nextFloat() * 0.60f;
                topJitter[v] = rng.nextFloat();
            }
            float tipOffX = (rng.nextFloat() - 0.5f) * 0.38f;
            float tipOffZ = (rng.nextFloat() - 0.5f) * 0.38f;

            out[i] = new ShardDescriptor(
                    orbitR, angle0, speed, inc, node, tx, ty, sx, sy, sz, phase, greenCrystal,
                    ringAngles, ringRadii, topJitter, tipOffX, tipOffZ
            );
        }
        return out;
    }

    /**
     * 共享截面顶点的无缝连续丝滑等离子条带发射器（彻底杜绝梳齿/百叶窗分段间隙与扭转翻面）。
     * 基于相邻切线与视线叉乘求侧向向量，并与上一截面保持同向 dot >= 0，所有相邻四边形严格共用 (prevL, prevR)。
     */
    private static void emitContinuousRibbon(
            BufferBuilder buf, Matrix4f mat,
            Vector3f[] pts, float[] widths,
            int[][] cols
    ) {
        int count = pts.length;
        if (count < 2) return;

        Vector3f tang = new Vector3f();
        Vector3f toCam = new Vector3f();
        Vector3f side = new Vector3f();
        Vector3f prevSide = new Vector3f();
        Vector3f prevL = new Vector3f();
        Vector3f prevR = new Vector3f();
        Vector3f curL = new Vector3f();
        Vector3f curR = new Vector3f();

        for (int i = 0; i < count; i++) {
            if (i == 0) tang.set(pts[1]).sub(pts[0]);
            else if (i == count - 1) tang.set(pts[count - 1]).sub(pts[count - 2]);
            else tang.set(pts[i + 1]).sub(pts[i - 1]);

            if (tang.lengthSquared() < 1.0e-7f) tang.set(0f, 1f, 0f);
            else tang.normalize();

            toCam.set(-pts[i].x, -pts[i].y, -pts[i].z);
            if (toCam.lengthSquared() < 1.0e-7f) toCam.set(0f, 0f, 1f);
            else toCam.normalize();

            side.set(tang).cross(toCam);
            if (side.lengthSquared() < 1.0e-6f) {
                side.set(Math.abs(tang.y) > 0.9f ? 1f : 0f, Math.abs(tang.y) > 0.9f ? 0f : 1f, 0f).cross(tang);
            }
            if (side.lengthSquared() < 1.0e-6f) side.set(1f, 0f, 0f);
            else side.normalize();

            if (i > 0 && side.dot(prevSide) < 0.0f) {
                side.negate();
            }
            prevSide.set(side);

            float w = widths[i];
            curL.set(pts[i]).sub(side.x * w, side.y * w, side.z * w);
            curR.set(pts[i]).add(side.x * w, side.y * w, side.z * w);

            if (i > 0) {
                int[] c0 = cols[i - 1];
                int[] c1 = cols[i];
                buf.addVertex(mat, prevL.x, prevL.y, prevL.z).setColor(c0[0], c0[1], c0[2], c0[3]);
                buf.addVertex(mat, prevR.x, prevR.y, prevR.z).setColor(c0[0], c0[1], c0[2], c0[3]);
                buf.addVertex(mat, curR.x, curR.y, curR.z).setColor(c1[0], c1[1], c1[2], c1[3]);
                buf.addVertex(mat, curL.x, curL.y, curL.z).setColor(c1[0], c1[1], c1[2], c1[3]);
            }
            prevL.set(curL);
            prevR.set(curR);
        }
    }

    /** 以 3 层连续丝滑叠画发射一条高温磁力拱/日珥/喷流（暗红宽外鞘 → 炽橙中层 → 白金细芯）。 */
    private static void emitTripleLayerPlasmaArc(
            BufferBuilder buf, Matrix4f mat,
            Vector3f[] pts, float baseWidth, float timeSec, float phase, float alphaScale, boolean taperStart
    ) {
        int n = pts.length;
        float[] wOuter = new float[n], wMid = new float[n], wCore = new float[n];
        int[][] cOuter = new int[n][4], cMid = new int[n][4], cCore = new int[n][4];

        for (int i = 0; i < n; i++) {
            float u = i / (float) (n - 1);
            float archShape = 0.62f + 0.58f * Mth.sin(u * (float) Math.PI);
            float pulse = 0.80f + 0.20f * Mth.sin(u * 10.0f - timeSec * 4.2f + phase);
            float endFade = taperStart
                    ? Mth.clamp(Mth.sin(u * (float) Math.PI) * 1.45f, 0.0f, 1.0f)
                    : Mth.clamp((1.0f - u) * 1.35f, 0.0f, 1.0f) * Mth.clamp(u * 5.0f, 0.25f, 1.0f);

            wOuter[i] = baseWidth * 2.15f * archShape;
            wMid[i]   = baseWidth * 1.12f * archShape;
            wCore[i]  = baseWidth * 0.44f * archShape;

            float f = endFade * pulse * alphaScale;
            cOuter[i][0] = 212; cOuter[i][1] = 34;  cOuter[i][2] = 10;  cOuter[i][3] = (int) Mth.clamp(68f * f, 0f, 120f);
            cMid[i][0]   = 255; cMid[i][1]   = (int) Mth.lerp(u, 152f, 78f); cMid[i][2] = (int) Mth.lerp(u, 36f, 14f);
            cMid[i][3]   = (int) Mth.clamp(128f * f, 0f, 185f);
            cCore[i][0]  = 255; cCore[i][1]  = (int) Mth.lerp(u, 238f, 186f); cCore[i][2] = (int) Mth.lerp(u, 156f, 68f);
            cCore[i][3]  = (int) Mth.clamp(168f * f, 0f, 220f);
        }

        emitContinuousRibbon(buf, mat, pts, wOuter, cOuter);
        emitContinuousRibbon(buf, mat, pts, wMid, cMid);
        emitContinuousRibbon(buf, mat, pts, wCore, cCore);
    }

    /**
     * 龙珠 Z 濒临爆裂那美克星熔火喷流弧（连续共享顶点无断缝，3 层暗红→炽橙→金白丝滑火柱）。
     */
    private static void drawNamekEruptionPlumes(
            Matrix4f modelViewMat, Matrix4f cosmicProj, Vector3f center,
            float planetRadius, float alphaFade, float timeSec
    ) {
        Vector3f[] dirs = {
                new Vector3f(0.66f, 0.16f, -0.73f).normalize(),
                new Vector3f(0.48f, 0.52f, -0.70f).normalize(),
                new Vector3f(-0.64f, -0.18f, 0.74f).normalize(),
                new Vector3f(-0.42f, 0.48f, 0.77f).normalize()
        };

        Matrix4f prevProj = RenderSystem.getProjectionMatrix();
        RenderSystem.setProjectionMatrix(cosmicProj, VertexSorting.DISTANCE_TO_ORIGIN);
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO
        );
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Vector3f p0 = new Vector3f(), p1 = new Vector3f(), p2 = new Vector3f(), p3 = new Vector3f();
        Vector3f refUp = new Vector3f(), bend = new Vector3f();

        int ptsCount = 19;
        Vector3f[] pts = new Vector3f[ptsCount];
        for (int i = 0; i < ptsCount; i++) pts[i] = new Vector3f();

        for (int p = 0; p < dirs.length; p++) {
            Vector3f d = dirs[p];
            refUp.set(Math.abs(d.y) > 0.9f ? 1f : 0f, Math.abs(d.y) > 0.9f ? 0f : 1f, 0f);
            bend.set(d).cross(refUp).normalize();
            float sway = Mth.sin(timeSec * 1.6f + p * 1.9f);
            float reach = planetRadius * (p % 2 == 0 ? 1.62f : 1.44f);

            p0.set(center).add(d.x * planetRadius * 0.94f, d.y * planetRadius * 0.94f, d.z * planetRadius * 0.94f);
            p3.set(center).add(d.x * reach + bend.x * planetRadius * 0.24f * (p % 2 == 0 ? 1f : -1f),
                               d.y * reach + planetRadius * 0.16f * sway,
                               d.z * reach + bend.z * planetRadius * 0.24f);
            p1.set(p0).lerp(p3, 0.35f).add(bend.x * planetRadius * 0.14f, planetRadius * 0.10f * sway, bend.z * planetRadius * 0.14f);
            p2.set(p0).lerp(p3, 0.72f).add(-bend.x * planetRadius * 0.08f, planetRadius * 0.05f, -bend.z * planetRadius * 0.08f);

            for (int i = 0; i < ptsCount; i++) {
                evalCubicBezier(p0, p1, p2, p3, i / (float) (ptsCount - 1), pts[i]);
            }
            float baseW = planetRadius * (p % 2 == 0 ? 0.068f : 0.048f);
            emitTripleLayerPlasmaArc(buf, modelViewMat, pts, baseW, timeSec, p * 1.5f, alphaFade * 0.92f, false);
        }

        BufferUploader.drawWithShader(buf.buildOrThrow());
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.setProjectionMatrix(prevProj, VertexSorting.DISTANCE_TO_ORIGIN);
    }

    /** 棱镜水晶星：彩虹折射薄晶环 + 绕环闪烁棱镜节点。 */
    private static void drawPrismRainbowRing(
            Matrix4f modelViewMat, Matrix4f cosmicProj, Vector3f center,
            float planetRadius, float tiltRad, float alphaFade, float timeSec
    ) {
        PoseStack pose = new PoseStack();
        pose.mulPose(modelViewMat);
        pose.translate(center.x, center.y, center.z);
        pose.mulPose(Axis.ZP.rotation(tiltRad + 0.16f));
        pose.mulPose(Axis.XP.rotationDegrees(21f));
        pose.mulPose(Axis.YP.rotationDegrees(-(timeSec * 5.2f) % 360f));

        Matrix4f prevProj = RenderSystem.getProjectionMatrix();
        RenderSystem.setProjectionMatrix(cosmicProj, VertexSorting.DISTANCE_TO_ORIGIN);
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO
        );
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f mat = pose.last().pose();
        int segs = 72;
        float r0 = planetRadius * 1.28f;
        float r1 = planetRadius * 1.62f;
        float r2 = planetRadius * 1.66f;
        float r3 = planetRadius * 1.94f;
        int alphaInner = (int) (138 * alphaFade);
        int alphaOuter = (int) (92 * alphaFade);

        for (int i = 0; i < segs; i++) {
            float a0 = (float) (i * Math.PI * 2.0 / segs);
            float a1 = (float) ((i + 1) * Math.PI * 2.0 / segs);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);

            float hue0 = (i / (float) segs + timeSec * 0.04f) % 1.0f;
            float hue1 = ((i + 1) / (float) segs + timeSec * 0.04f) % 1.0f;
            int rgb0 = Mth.hsvToRgb(hue0, 0.72f, 1.0f);
            int rgb1 = Mth.hsvToRgb(hue1, 0.72f, 1.0f);
            int rA = (rgb0 >>> 16) & 0xFF, gA = (rgb0 >>> 8) & 0xFF, bA = rgb0 & 0xFF;
            int rB = (rgb1 >>> 16) & 0xFF, gB = (rgb1 >>> 8) & 0xFF, bB = rgb1 & 0xFF;

            buf.addVertex(mat, c0 * r0, 0f, s0 * r0).setColor(rA, gA, bA, (int) (24 * alphaFade));
            buf.addVertex(mat, c0 * r1, 0f, s0 * r1).setColor(rA, gA, bA, alphaInner);
            buf.addVertex(mat, c1 * r1, 0f, s1 * r1).setColor(rB, gB, bB, alphaInner);
            buf.addVertex(mat, c1 * r0, 0f, s1 * r0).setColor(rB, gB, bB, (int) (24 * alphaFade));

            buf.addVertex(mat, c0 * r2, 0f, s0 * r2).setColor(255, 255, 255, alphaOuter);
            buf.addVertex(mat, c0 * r3, 0f, s0 * r3).setColor(rA, gA, bA, 0);
            buf.addVertex(mat, c1 * r3, 0f, s1 * r3).setColor(rB, gB, bB, 0);
            buf.addVertex(mat, c1 * r2, 0f, s1 * r2).setColor(255, 255, 255, alphaOuter);
        }

        BufferUploader.drawWithShader(buf.buildOrThrow());
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.setProjectionMatrix(prevProj, VertexSorting.DISTANCE_TO_ORIGIN);
    }

    /** 安培拉熔岩星：暗黑日冕与灼热金色脉冲双环。 */
    private static void drawEmperaBlackSunCoronaRing(
            Matrix4f modelViewMat, Matrix4f cosmicProj, Vector3f center,
            float planetRadius, float tiltRad, float alphaFade, float timeSec, boolean depthTest
    ) {
        drawSimpleEmissiveRing(modelViewMat, cosmicProj, center, planetRadius, tiltRad,
                1.30f, 1.56f, 255, 168, 42, (int) (175 * alphaFade), 12, timeSec * 4.0f,
                255, 64, 24, (int) (125 * alphaFade), depthTest);
        drawSimpleEmissiveRing(modelViewMat, cosmicProj, center, planetRadius, tiltRad + 0.25f,
                1.62f, 2.02f, 168, 32, 18, (int) (110 * alphaFade), 0, -timeSec * 3.0f,
                255, 198, 72, 0, depthTest);
    }

    /** 行星巴贝尔：诺亚神圣银白与炽金双细精准光环。 */
    private static void drawBabelNoaGoldRing(
            Matrix4f modelViewMat, Matrix4f cosmicProj, Vector3f center,
            float planetRadius, float tiltRad, float alphaFade, float timeSec
    ) {
        drawSimpleEmissiveRing(modelViewMat, cosmicProj, center, planetRadius, tiltRad,
                1.36f, 1.43f, 255, 236, 168, (int) (190 * alphaFade), (int) (160 * alphaFade), timeSec * 3.2f,
                255, 248, 224, (int) (175 * alphaFade), true);
        drawSimpleEmissiveRing(modelViewMat, cosmicProj, center, planetRadius, tiltRad - 0.14f,
                1.62f, 1.67f, 248, 214, 128, (int) (145 * alphaFade), (int) (95 * alphaFade), -timeSec * 2.4f,
                255, 242, 198, (int) (135 * alphaFade), true);
    }

    /**
     * 红巨星「拉奥」球对称柔光日冕（面向摄像机多层连续渐消光环，内径贴合球体内部 0.85R 杜绝任何黑圈缝隙与硬切线）。
     */
    private static void drawRaoSupergiantCorona(
            Matrix4f modelViewMat, Matrix4f cosmicProj, Vector3f center,
            float radius, float alphaFade, float timeSec, boolean depthTest
    ) {
        float dist = center.length();
        if (dist < 1.0f || radius < 1.0f) return;
        Vector3f toCam = new Vector3f(-center.x, -center.y, -center.z).div(dist);
        Vector3f refUp = Math.abs(toCam.y) > 0.92f ? new Vector3f(1f, 0f, 0f) : new Vector3f(0f, 1f, 0f);
        Vector3f right = new Vector3f(refUp).cross(toCam).normalize();
        Vector3f up = new Vector3f(toCam).cross(right).normalize();

        // Push corona slightly behind star center along view axis and fade inner edge smoothly from alpha=0 so zero hard ring can ever appear.
        Vector3f backCenter = new Vector3f(center).sub(new Vector3f(toCam).mul(radius * 0.42f));
        float pulse = 0.97f + 0.03f * Mth.sin(timeSec * 1.4f);

        Matrix4f prevProj = RenderSystem.getProjectionMatrix();
        RenderSystem.setProjectionMatrix(cosmicProj, VertexSorting.DISTANCE_TO_ORIGIN);
        RenderSystem.disableCull();
        if (depthTest) {
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
        } else {
            RenderSystem.disableDepthTest();
        }
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO
        );
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int segs = 64;
        float[] radii = { radius * 0.94f, radius * 1.04f * pulse, radius * 1.24f * pulse, radius * 1.56f * pulse, radius * 1.94f * pulse };
        int[][] cols = {
                { 255, 112, 34, 0 },
                { 255, 102, 28, (int) (102 * alphaFade) },
                { 232,  60, 16, (int) (62  * alphaFade) },
                { 182,  26,  8, (int) (24  * alphaFade) },
                { 120,  12,  4, 0 }
        };

        for (int band = 0; band < radii.length - 1; band++) {
            float r0 = radii[band];
            float r1 = radii[band + 1];
            int[] cIn = cols[band];
            int[] cOut = cols[band + 1];
            for (int i = 0; i < segs; i++) {
                float a0 = (float) (i * Math.PI * 2.0 / segs);
                float a1 = (float) ((i + 1) * Math.PI * 2.0 / segs);
                float x0 = Mth.cos(a0), y0 = Mth.sin(a0);
                float x1 = Mth.cos(a1), y1 = Mth.sin(a1);
                addDiscVert(buf, modelViewMat, backCenter, right, up, x0 * r0, y0 * r0, cIn[0], cIn[1], cIn[2], cIn[3]);
                addDiscVert(buf, modelViewMat, backCenter, right, up, x0 * r1, y0 * r1, cOut[0], cOut[1], cOut[2], cOut[3]);
                addDiscVert(buf, modelViewMat, backCenter, right, up, x1 * r1, y1 * r1, cOut[0], cOut[1], cOut[2], cOut[3]);
                addDiscVert(buf, modelViewMat, backCenter, right, up, x1 * r0, y1 * r0, cIn[0], cIn[1], cIn[2], cIn[3]);
            }
        }

        BufferUploader.drawWithShader(buf.buildOrThrow());
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.setProjectionMatrix(prevProj, VertexSorting.DISTANCE_TO_ORIGIN);
    }

    private static void drawSimpleEmissiveRing(
            Matrix4f modelViewMat, Matrix4f cosmicProj, Vector3f center,
            float planetRadius, float tiltRad,
            float innerMult, float outerMult,
            int rIn, int gIn, int bIn, int aIn, int aOut, float spinDeg,
            int rOut, int gOut, int bOut, int aMid, boolean depthTest
    ) {
        PoseStack pose = new PoseStack();
        pose.mulPose(modelViewMat);
        pose.translate(center.x, center.y, center.z);
        pose.mulPose(Axis.ZP.rotation(tiltRad));
        pose.mulPose(Axis.XP.rotationDegrees(16f));
        pose.mulPose(Axis.YP.rotationDegrees(spinDeg % 360f));

        Matrix4f prevProj = RenderSystem.getProjectionMatrix();
        RenderSystem.setProjectionMatrix(cosmicProj, VertexSorting.DISTANCE_TO_ORIGIN);
        RenderSystem.disableCull();
        if (depthTest) RenderSystem.enableDepthTest();
        else RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO
        );
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f mat = pose.last().pose();
        int segs = 64;
        float r0 = planetRadius * innerMult;
        float r1 = planetRadius * outerMult;
        int outerA = Math.max(aOut, aMid);

        for (int i = 0; i < segs; i++) {
            float ang0 = (float) (i * Math.PI * 2.0 / segs);
            float ang1 = (float) ((i + 1) * Math.PI * 2.0 / segs);
            float c0 = Mth.cos(ang0), s0 = Mth.sin(ang0);
            float c1 = Mth.cos(ang1), s1 = Mth.sin(ang1);
            buf.addVertex(mat, c0 * r0, 0f, s0 * r0).setColor(rIn, gIn, bIn, aIn);
            buf.addVertex(mat, c0 * r1, 0f, s0 * r1).setColor(rOut, gOut, bOut, outerA);
            buf.addVertex(mat, c1 * r1, 0f, s1 * r1).setColor(rOut, gOut, bOut, outerA);
            buf.addVertex(mat, c1 * r0, 0f, s1 * r0).setColor(rIn, gIn, bIn, aIn);
        }
        BufferUploader.drawWithShader(buf.buildOrThrow());

        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.setProjectionMatrix(prevProj, VertexSorting.DISTANCE_TO_ORIGIN);
    }

    /**
     * 深空洛希极限 3D 吞噬虹吸漏斗 + 6 条巨型拱形磁力日珥（全共享顶点连续无缝带状渲染，零梳齿缝隙！）：
     * 1. 围绕拉奥轮廓伸出 6 条巨型拱形磁力日珥环（1.28R_rao – 1.56R_rao，3 层暗红→炽橙→白金叠画，漆黑星海极具压迫剪影）；
     * 2. 7 条分层螺旋交织的洛希极限等离子吞噬漏斗带 + 3 条反扑扑向氪星侧翼的巨型火舌；
     * 3. 拉奥表面撞击点柔和脉动高能热斑/涡旋晕；
     * 4. 36 块真实闭合 3D 多面体碎岩/绿氪石残骸（沿漏斗曲线受热加速并逐渐烧红熔化）。
     */
    public static void drawRaoAccretionStream(
            Matrix4f modelViewMat,
            Matrix4f cosmicProj,
            Vec3 camPos,
            PlanetTarget krypton,
            float timeSec
    ) {
        if (krypton == null) return;
        Vec3 kRelTrue = krypton.beaconPos().subtract(camPos);
        Vec3 rRelTrue = CosmicTransitionMath.DEEP_SPACE_RAO_POS.subtract(camPos);
        double kDist = kRelTrue.length();
        double rDist = rRelTrue.length();
        if (kDist < 0.01 || rDist < 0.01) return;

        double kScale = CosmicTransitionMath.logarithmicRenderDistance(kDist) / kDist;
        double rScale = CosmicTransitionMath.logarithmicRenderDistance(rDist) / rDist;

        Vector3f pK = new Vector3f((float) (kRelTrue.x * kScale), (float) (kRelTrue.y * kScale), (float) (kRelTrue.z * kScale));
        Vector3f pR = new Vector3f((float) (rRelTrue.x * rScale), (float) (rRelTrue.y * rScale), (float) (rRelTrue.z * rScale));
        float radK = (float) (krypton.planetRadius() * kScale);
        float radR = (float) (CosmicTransitionMath.DEEP_SPACE_RAO_RADIUS * rScale);

        Vector3f axisKR = new Vector3f(pR).sub(pK);
        float span = axisKR.length();
        if (span < 1.0f) return;
        Vector3f dir = new Vector3f(axisKR).div(span);
        Vector3f refUp = Math.abs(dir.y) > 0.9f ? new Vector3f(1f, 0f, 0f) : new Vector3f(0f, 1f, 0f);
        Vector3f sideA = new Vector3f(dir).cross(refUp).normalize();
        Vector3f sideB = new Vector3f(dir).cross(sideA).normalize();

        Matrix4f prevProj = RenderSystem.getProjectionMatrix();
        RenderSystem.setProjectionMatrix(cosmicProj, VertexSorting.DISTANCE_TO_ORIGIN);

        // === Pass A: 6 giant Rao limb solar prominences + 7 spiral siphon ribbons + 3 grabbing flare tongues ===
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO
        );
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

        // 1. 6 Giant Arching Magnetic Solar Prominences silhouetted around Rao's limb (1.28R - 1.56R)
        Vector3f rToCam = new Vector3f(-pR.x, -pR.y, -pR.z).normalize();
        Vector3f limbUpRef = Math.abs(rToCam.y) > 0.92f ? new Vector3f(1f, 0f, 0f) : new Vector3f(0f, 1f, 0f);
        Vector3f limbR = new Vector3f(limbUpRef).cross(rToCam).normalize();
        Vector3f limbU = new Vector3f(rToCam).cross(limbR).normalize();
        Vector3f c0 = new Vector3f(), c1 = new Vector3f(), c2 = new Vector3f(), c3 = new Vector3f();
        int loopPtsCount = 29;
        Vector3f[] loopPts = new Vector3f[loopPtsCount];
        for (int i = 0; i < loopPtsCount; i++) loopPts[i] = new Vector3f();

        float[] loopBaseDeg = { 18f, 78f, 134f, 188f, 246f, 312f };
        float[] loopSpanDeg = { 34f, 42f, 38f, 48f, 36f, 40f };
        float[] loopReach   = { 1.48f, 1.38f, 1.54f, 1.42f, 1.32f, 1.56f };
        for (int lp = 0; lp < loopBaseDeg.length; lp++) {
            float sway = Mth.sin(timeSec * 0.55f + lp * 1.4f) * 0.06f;
            float aStart = (float) Math.toRadians(loopBaseDeg[lp] - loopSpanDeg[lp] * 0.5f);
            float aEnd   = (float) Math.toRadians(loopBaseDeg[lp] + loopSpanDeg[lp] * 0.5f);
            float aMid1  = Mth.lerp(0.32f, aStart, aEnd);
            float aMid2  = Mth.lerp(0.68f, aStart, aEnd);
            float peakR  = radR * (loopReach[lp] + sway);

            // Feet planted slightly inside Rao's photosphere (0.94R) along the back limb plane for crisp silhouette
            Vector3f baseBack = new Vector3f(pR).sub(rToCam.x * radR * 0.14f, rToCam.y * radR * 0.14f, rToCam.z * radR * 0.14f);
            setLimbPoint(c0, baseBack, limbR, limbU, aStart, radR * 0.93f);
            setLimbPoint(c1, baseBack, limbR, limbU, aMid1, peakR);
            setLimbPoint(c2, baseBack, limbR, limbU, aMid2, peakR * 0.96f);
            setLimbPoint(c3, baseBack, limbR, limbU, aEnd, radR * 0.93f);

            for (int i = 0; i < loopPtsCount; i++) {
                evalCubicBezier(c0, c1, c2, c3, i / (float) (loopPtsCount - 1), loopPts[i]);
            }
            emitTripleLayerPlasmaArc(buf, modelViewMat, loopPts, radR * 0.044f, timeSec, lp * 1.3f, 0.98f, true);
        }

        // 2. 7 Continuous Braided Spiral Roche-Lobe Siphon Ribbons
        int ribPtsCount = STREAM_SEGMENTS + 1;
        Vector3f[] ribPts = new Vector3f[ribPtsCount];
        float[] ribW = new float[ribPtsCount];
        int[][] ribCols = new int[ribPtsCount][4];
        for (int i = 0; i < ribPtsCount; i++) ribPts[i] = new Vector3f();

        for (int rib = 0; rib < MAX_STREAM_RIBBONS; rib++) {
            int layer = (rib < 2) ? 0 : (rib < 5 ? 1 : 2);
            float ribPhase = rib * 0.8976f;
            float startFlankR = radK * (layer == 0 ? 0.72f : (layer == 1 ? 0.48f : 0.18f));
            float startInset = radK * (layer == 0 ? 0.52f : (layer == 1 ? 0.70f : 0.84f));
            float endSpreadR = radR * (layer == 0 ? 0.36f : (layer == 1 ? 0.24f : 0.11f));
            float twistTurns = layer == 0 ? 0.95f : (layer == 1 ? 1.55f : 2.15f);
            float baseWidth = radK * (layer == 0 ? 0.28f : (layer == 1 ? 0.14f : 0.064f));
            float spinDir = (rib % 2 == 0) ? 1.0f : -1.0f;

            for (int s = 0; s < ribPtsCount; s++) {
                float t = s / (float) STREAM_SEGMENTS;
                evalSiphonPoint(pK, pR, dir, sideA, sideB, radK, radR, startInset, startFlankR, endSpreadR,
                        ribPhase, twistTurns, spinDir, timeSec, t, ribPts[s]);
                float env = (layer == 0) ? Mth.lerp(t, 1.12f, 0.76f) : (0.72f + 0.62f * Mth.sin(t * (float) Math.PI));
                ribW[s] = baseWidth * env;
                float pulse = 0.72f + 0.28f * Mth.sin(t * 14.0f - timeSec * 5.0f + ribPhase);
                int[] col = siphonRibbonColor(t, layer, rib == 6, pulse);
                ribCols[s][0] = col[0];
                ribCols[s][1] = col[1];
                ribCols[s][2] = col[2];
                ribCols[s][3] = col[3];
            }
            emitContinuousRibbon(buf, modelViewMat, ribPts, ribW, ribCols);
        }

        // 3. 3 Huge Grabbing Solar Flare Tongues arching OUT from Rao straight around Krypton's flanks (seamless 3-layer)
        int tonguePtsCount = 25;
        Vector3f[] tonguePts = new Vector3f[tonguePtsCount];
        for (int i = 0; i < tonguePtsCount; i++) tonguePts[i] = new Vector3f();

        for (int p = 0; p < 3; p++) {
            float pAng = p * 2.094395f + 0.52f + Mth.sin(timeSec * 0.42f + p) * 0.12f;
            float sx = Mth.cos(pAng), sy = Mth.sin(pAng);
            c0.set(pR).sub(new Vector3f(dir).mul(radR * 0.78f))
                    .add(new Vector3f(sideA).mul(radR * 0.52f * sx))
                    .add(new Vector3f(sideB).mul(radR * 0.52f * sy));
            c1.set(pR).sub(new Vector3f(dir).mul(radR * 1.18f))
                    .add(new Vector3f(sideA).mul((radR * 0.58f + span * 0.14f) * sx))
                    .add(new Vector3f(sideB).mul((radR * 0.58f + span * 0.14f) * sy));
            c2.set(pK).add(new Vector3f(dir).mul(radK * 1.48f))
                    .add(new Vector3f(sideA).mul(radK * 1.28f * sx))
                    .add(new Vector3f(sideB).mul(radK * 1.28f * sy));
            c3.set(pK).add(new Vector3f(dir).mul(radK * 0.35f))
                    .add(new Vector3f(sideA).mul(radK * 0.88f * sx))
                    .add(new Vector3f(sideB).mul(radK * 0.88f * sy));

            for (int s = 0; s < tonguePtsCount; s++) {
                evalCubicBezier(c0, c1, c2, c3, s / (float) (tonguePtsCount - 1), tonguePts[s]);
            }
            emitTripleLayerPlasmaArc(buf, modelViewMat, tonguePts, radR * 0.046f, timeSec, p * 2.1f, 0.96f, false);
        }

        // Soft pulsing high-energy impact vortex halo right where the funnel plunges into Rao's surface
        Vector3f impactPos = new Vector3f(pR).sub(new Vector3f(dir).mul(radR * 0.94f));
        emitSoftImpactHotspot(buf, modelViewMat, impactPos, radR * 0.42f, timeSec);

        BufferUploader.drawWithShader(buf.buildOrThrow());

        // === Pass B: 36 true volumetric 3D polyhedral debris chunks torn off Krypton and heated into magma ===
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        GL11.glCullFace(GL11.GL_BACK);
        BufferBuilder rockBuf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Random rng = new Random(774411L);
        Vector3f rockPos = new Vector3f();
        for (int d = 0; d < STREAM_DEBRIS_COUNT; d++) {
            float basePhase = rng.nextFloat();
            float speed = 0.14f + rng.nextFloat() * 0.11f;
            float u = (basePhase + timeSec * speed) % 1.0f;
            float ribAng = rng.nextFloat() * ((float) Math.PI * 2.0f);
            float radialSpread = 0.14f + rng.nextFloat() * 0.42f;
            float spinD = (d % 2 == 0) ? 1.0f : -1.0f;

            evalSiphonPoint(pK, pR, dir, sideA, sideB, radK, radR,
                    radK * 0.80f, radK * radialSpread, radR * (0.12f + radialSpread * 0.36f),
                    ribAng, 1.35f + rng.nextFloat() * 0.8f, spinD, timeSec, u, rockPos);

            float baseSz = radK * (0.028f + rng.nextFloat() * 0.044f) * Mth.lerp(u, 1.15f, 0.62f);
            boolean greenShard = (d % 3 == 0) && u < 0.72f;
            float heat = Mth.clamp((u - 0.18f) / 0.65f, 0.0f, 1.0f);

            int topR = (int) Mth.lerp(heat, greenShard ? 52f : 62f, 255f);
            int topG = (int) Mth.lerp(heat, greenShard ? 215f : 56f, 128f);
            int topB = (int) Mth.lerp(heat, greenShard ? 96f : 64f, 36f);
            int hotR = greenShard && u < 0.50f ? 62 : 255;
            int hotG = greenShard && u < 0.50f ? 255 : (int) Mth.lerp(u, 168f, 224f);
            int hotB = greenShard && u < 0.50f ? 124 : (int) Mth.lerp(u, 44f, 118f);

            PoseStack dp = new PoseStack();
            dp.mulPose(modelViewMat);
            dp.translate(rockPos.x, rockPos.y, rockPos.z);
            dp.mulPose(Axis.YP.rotation(timeSec * (1.2f + (d % 4) * 0.35f) + d * 1.1f));
            dp.mulPose(Axis.XP.rotation(timeSec * (0.9f + (d % 3) * 0.4f) + d * 0.7f));
            emitSmallPolyBoulder(rockBuf, dp.last().pose(),
                    baseSz * (0.85f + (d % 3) * 0.22f),
                    baseSz * (0.68f + (d % 2) * 0.25f),
                    baseSz * (0.78f + ((d + 1) % 3) * 0.20f),
                    topR, topG, topB, hotR, hotG, hotB, 255);
        }
        BufferUploader.drawWithShader(rockBuf.buildOrThrow());

        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.setProjectionMatrix(prevProj, VertexSorting.DISTANCE_TO_ORIGIN);
    }

    private static void setLimbPoint(Vector3f out, Vector3f center, Vector3f right, Vector3f up, float ang, float r) {
        float c = Mth.cos(ang) * r;
        float s = Mth.sin(ang) * r;
        out.set(center.x + right.x * c + up.x * s,
                center.y + right.y * c + up.y * s,
                center.z + right.z * c + up.z * s);
    }

    private static void evalSiphonPoint(
            Vector3f pK, Vector3f pR, Vector3f dir, Vector3f sideA, Vector3f sideB,
            float radK, float radR, float startInset, float startFlankR, float endSpreadR,
            float phase, float twistTurns, float spinDir, float timeSec, float t, Vector3f out
    ) {
        // Deeply embedded endpoints: wraps Krypton's torn front/flanks and plunges deep inside Rao (0.82R_rao)
        float sx = pK.x + dir.x * startInset;
        float sy = pK.y + dir.y * startInset;
        float sz = pK.z + dir.z * startInset;
        float ex = pR.x - dir.x * (radR * 0.82f);
        float ey = pR.y - dir.y * (radR * 0.82f);
        float ez = pR.z - dir.z * (radR * 0.82f);

        float ax = Mth.lerp(t, sx, ex);
        float ay = Mth.lerp(t, sy, ey);
        float az = Mth.lerp(t, sz, ez);

        // Funnel profile: broad wrap around Krypton -> pinched tidal neck -> gently flares inside Rao
        float neck = Mth.lerp(t, startFlankR, endSpreadR) * (0.82f + 0.34f * (1.0f - Mth.sin(t * (float) Math.PI) * 0.65f));
        float swirl = phase + spinDir * (t * twistTurns * (float) Math.PI - timeSec * 1.15f);
        float ca = Mth.cos(swirl), sa = Mth.sin(swirl);
        float gravitySag = Mth.sin(t * (float) Math.PI) * radK * 0.14f;

        out.set(
                ax + (sideA.x * ca + sideB.x * sa) * neck,
                ay + (sideA.y * ca + sideB.y * sa) * neck + gravitySag,
                az + (sideA.z * ca + sideB.z * sa) * neck
        );
    }

    private static int[] siphonRibbonColor(float t, int layer, boolean greenThread, float pulse) {
        int r, g, b;
        float alphaBase;
        if (layer == 0) {
            // Outer dark crimson-orange gas sheath
            r = (int) Mth.lerp(t, 198f, 255f);
            g = (int) Mth.lerp(t, 36f, 84f);
            b = (int) Mth.lerp(t, 14f, 18f);
            alphaBase = 72f;
        } else if (layer == 1) {
            // Mid blazing orange-gold siphon stream
            r = 255;
            g = (int) Mth.lerp(t, 178f, 92f);
            b = (int) Mth.lerp(t, 52f, 22f);
            alphaBase = 112f;
        } else if (greenThread && t < 0.62f) {
            // Inner glowing emerald kryptonite strand torn straight out of Krypton
            float m = t / 0.62f;
            r = (int) Mth.lerp(m, 52f, 255f);
            g = (int) Mth.lerp(m, 255f, 188f);
            b = (int) Mth.lerp(m, 122f, 56f);
            alphaBase = 158f;
        } else {
            // Core incandescent white-gold filament
            r = 255;
            g = (int) Mth.lerp(t, 240f, 182f);
            b = (int) Mth.lerp(t, 168f, 78f);
            alphaBase = 148f;
        }
        float edgeFade = Mth.clamp(Mth.sin(t * (float) Math.PI) * 1.35f, 0.0f, 1.0f);
        int a = (int) Mth.clamp((alphaBase * (0.72f + 0.28f * pulse)) * edgeFade, 0f, 210f);
        return new int[]{r, g, b, a};
    }

    private static void emitSoftImpactHotspot(
            BufferBuilder buf, Matrix4f mat, Vector3f impactPos, float maxRadius, float timeSec
    ) {
        float dist = impactPos.length();
        if (dist < 1.0f) return;
        Vector3f toCam = new Vector3f(-impactPos.x, -impactPos.y, -impactPos.z).div(dist);
        Vector3f refUp = Math.abs(toCam.y) > 0.92f ? new Vector3f(1f, 0f, 0f) : new Vector3f(0f, 1f, 0f);
        Vector3f right = new Vector3f(refUp).cross(toCam).normalize();
        Vector3f up = new Vector3f(toCam).cross(right).normalize();

        float pulse = 0.90f + 0.10f * Mth.sin(timeSec * 3.8f);
        float rMid = maxRadius * 0.42f * pulse;
        float rOut = maxRadius * pulse;
        int segs = 32;
        for (int i = 0; i < segs; i++) {
            float a0 = (float) (i * Math.PI * 2.0 / segs);
            float a1 = (float) ((i + 1) * Math.PI * 2.0 / segs);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);

            addDiscVert(buf, mat, impactPos, right, up, 0f, 0f, 255, 240, 178, 165);
            addDiscVert(buf, mat, impactPos, right, up, c0 * rMid, s0 * rMid, 255, 138, 36, 98);
            addDiscVert(buf, mat, impactPos, right, up, c1 * rMid, s1 * rMid, 255, 138, 36, 98);
            addDiscVert(buf, mat, impactPos, right, up, 0f, 0f, 255, 240, 178, 165);

            addDiscVert(buf, mat, impactPos, right, up, c0 * rMid, s0 * rMid, 255, 138, 36, 98);
            addDiscVert(buf, mat, impactPos, right, up, c0 * rOut, s0 * rOut, 210, 46, 12, 0);
            addDiscVert(buf, mat, impactPos, right, up, c1 * rOut, s1 * rOut, 210, 46, 12, 0);
            addDiscVert(buf, mat, impactPos, right, up, c1 * rMid, s1 * rMid, 255, 138, 36, 98);
        }
    }

    /** 闭合 6 边厚实 3D 多面体碎岩块（用于虹吸漏斗内 36 块受热演化的真 3D 残骸）。 */
    private static void emitSmallPolyBoulder(
            BufferBuilder buf, Matrix4f mat,
            float sx, float sy, float sz,
            int tr, int tg, int tb,
            int er, int eg, int eb,
            int alpha
    ) {
        int n = 6;
        float[] angs = { 0.0f, 0.98f, 2.08f, 3.12f, 4.18f, 5.26f };
        float[] rads = { 1.05f, 0.82f, 1.12f, 0.78f, 1.06f, 0.88f };
        Vector3f[] up = new Vector3f[n];
        Vector3f[] lo = new Vector3f[n];
        Vector3f topC = new Vector3f(0f, sy * 0.92f, 0f);
        Vector3f botC = new Vector3f(sx * 0.10f, -sy * 1.05f, -sz * 0.08f);
        for (int i = 0; i < n; i++) {
            float c = Mth.cos(angs[i]) * rads[i], s = Mth.sin(angs[i]) * rads[i];
            up[i] = new Vector3f(c * sx * 0.86f, sy * (0.28f + (i % 2) * 0.16f), s * sz * 0.86f);
            lo[i] = new Vector3f(c * sx * 0.96f, sy * (-0.34f - ((i + 1) % 2) * 0.14f), s * sz * 0.96f);
        }
        Vector3f vc = new Vector3f(0f, 0f, 0f);
        Vector3f lDir = new Vector3f(0.6f, 0.6f, -0.5f).normalize();
        Vector3f e1 = new Vector3f(), e2 = new Vector3f(), fn = new Vector3f(), fc = new Vector3f();
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            emitLitOrientedQuad(buf, mat, topC, up[i], up[j], topC, vc, lDir, 0.95f, tr, tg, tb, tr, tg, tb, alpha, e1, e2, fn, fc, 0.15f);
            emitLitOrientedQuad(buf, mat, up[i], lo[i], lo[j], up[j], vc, lDir, 0.95f, tr, tg, tb, er, eg, eb, alpha, e1, e2, fn, fc, 0.42f);
            emitLitOrientedQuad(buf, mat, lo[i], botC, botC, lo[j], vc, lDir, 0.95f, er, eg, eb, er, eg, eb, alpha, e1, e2, fn, fc, 0.78f);
        }
    }

    private static int[] streamColor(float t, boolean greenThread, float pulse) {
        return siphonRibbonColor(t, greenThread ? 2 : 1, greenThread, pulse);
    }

    private static void evalCubicBezier(Vector3f p0, Vector3f p1, Vector3f p2, Vector3f p3, float t, Vector3f out) {
        float u = 1.0f - t;
        float b0 = u * u * u;
        float b1 = 3.0f * u * u * t;
        float b2 = 3.0f * u * t * t;
        float b3 = t * t * t;
        out.set(
                p0.x * b0 + p1.x * b1 + p2.x * b2 + p3.x * b3,
                p0.y * b0 + p1.y * b1 + p2.y * b2 + p3.y * b3,
                p0.z * b0 + p1.z * b1 + p2.z * b2 + p3.z * b3
        );
    }

    /**
     * 行星地表伴星增强层（不重复绘制球体，与 CosmicTransitionMath.companionsForDimension 单一事实源对齐）：
     * - 末日氪星：在压顶巨型红巨星拉奥方向叠加柔光日冕与斜掠高空的橙红/绿氪石吸积流带；
     * - 碎裂那美克星 / 狮子座 L77 星：为 3 恒星 / 双星补充柔化光球日晕；
     * - 安培拉熔岩星：在伴星位置覆盖深黑日盘 + 脉冲金环日冕。
     */
    public static void renderSurfaceCompanionOverlay(
            Matrix4f modelViewMat, Matrix4f cosmicProj, ResourceKey<Level> dim,
            Vector3f compCenter, Vector3f compDir, float compRadius,
            int glowColor, String compName, float compAlpha, float timeSec
    ) {
        if (dim == null || compAlpha <= 0.01f) return;

        if (dim.equals(UltraDimensions.PLANET_KRYPTON_DOOMSDAY)) {
            drawRaoSupergiantCorona(modelViewMat, cosmicProj, compCenter, compRadius * 1.05f, compAlpha * 0.90f, timeSec, false);
            drawSurfaceKryptonAccretionArc(modelViewMat, cosmicProj, compCenter, compAlpha, timeSec);
        } else if (dim.equals(UltraDimensions.PLANET_NAMEK) || dim.equals(UltraDimensions.PLANET_L77)) {
            int gr = (glowColor >>> 16) & 0xFF;
            int gg = (glowColor >>> 8) & 0xFF;
            int gb = glowColor & 0xFF;
            drawSurfaceSunDisc(modelViewMat, cosmicProj, compCenter, compDir, compRadius * 1.15f,
                    gr, gg, gb, 255, 255, 245, compAlpha * 0.85f, timeSec);
        } else if (dim.equals(UltraDimensions.PLANET_EMPERA_FORGE) && compName != null && compName.contains("黑日")) {
            drawEmperaBlackSunCoronaRing(modelViewMat, cosmicProj, compCenter, compRadius * 1.08f, 0.14f, compAlpha, timeSec, false);
            drawBlackSunDisc(modelViewMat, cosmicProj, compCenter, compDir, compRadius * 1.01f, compAlpha);
        }
    }

    private static void drawSurfaceKryptonAccretionArc(
            Matrix4f modelViewMat, Matrix4f cosmicProj, Vector3f raoCenter, float alpha, float timeSec
    ) {
        Matrix4f prevProj = RenderSystem.getProjectionMatrix();
        RenderSystem.setProjectionMatrix(cosmicProj, VertexSorting.DISTANCE_TO_ORIGIN);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO
        );
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Vector3f p0 = new Vector3f(0f, -12f, -140f);
        Vector3f p3 = new Vector3f(raoCenter).mul(0.92f);
        Vector3f p1 = new Vector3f(-35f, 38f, -110f);
        Vector3f p2 = new Vector3f(raoCenter.x * 0.4f + 22f, raoCenter.y * 0.6f, raoCenter.z * 0.6f);
        Vector3f a = new Vector3f(), b = new Vector3f(), t = new Vector3f(), side = new Vector3f();
        for (int rib = 0; rib < 2; rib++) {
            float off = (rib == 0) ? -1.0f : 1.0f;
            Vector3f cp1 = new Vector3f(p1).add(off * 18f, off * 8f, 0f);
            Vector3f cp2 = new Vector3f(p2).add(-off * 16f, 0f, off * 14f);
            for (int i = 0; i < 20; i++) {
                float u0 = i / 20f, u1 = (i + 1) / 20f;
                evalCubicBezier(p0, cp1, cp2, p3, u0, a);
                evalCubicBezier(p0, cp1, cp2, p3, u1, b);
                t.set(b).sub(a);
                if (t.lengthSquared() < 1.0e-5f) continue;
                t.normalize();
                side.set(a).cross(t);
                if (side.lengthSquared() < 1.0e-5f) side.set(1f, 0f, 0f);
                else side.normalize();
                float w0 = (2.8f + 4.5f * Mth.sin(u0 * (float) Math.PI));
                float w1 = (2.8f + 4.5f * Mth.sin(u1 * (float) Math.PI));
                float pulse = 0.65f + 0.35f * Mth.sin(u0 * 10f - timeSec * 3.5f + rib);
                int[] c0 = streamColor(u0, rib == 1, pulse);
                int[] c1 = streamColor(u1, rib == 1, pulse);
                int a0 = (int) (c0[3] * alpha * 0.55f);
                int a1 = (int) (c1[3] * alpha * 0.55f);
                buf.addVertex(modelViewMat, a.x - side.x * w0, a.y - side.y * w0, a.z - side.z * w0).setColor(c0[0], c0[1], c0[2], a0);
                buf.addVertex(modelViewMat, a.x + side.x * w0, a.y + side.y * w0, a.z + side.z * w0).setColor(c0[0], c0[1], c0[2], a0);
                buf.addVertex(modelViewMat, b.x + side.x * w1, b.y + side.y * w1, b.z + side.z * w1).setColor(c1[0], c1[1], c1[2], a1);
                buf.addVertex(modelViewMat, b.x - side.x * w1, b.y - side.y * w1, b.z - side.z * w1).setColor(c1[0], c1[1], c1[2], a1);
            }
        }
        BufferUploader.drawWithShader(buf.buildOrThrow());
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setProjectionMatrix(prevProj, VertexSorting.DISTANCE_TO_ORIGIN);
    }

    private static void drawSurfaceSunDisc(
            Matrix4f modelViewMat, Matrix4f cosmicProj, Vector3f center, Vector3f dir,
            float radius, int rOuter, int gOuter, int bOuter,
            int rCore, int gCore, int bCore, float alpha, float timeSec
    ) {
        Vector3f refUp = Math.abs(dir.y) > 0.92f ? new Vector3f(1f, 0f, 0f) : new Vector3f(0f, 1f, 0f);
        Vector3f right = new Vector3f(refUp).cross(dir).normalize();
        Vector3f up = new Vector3f(dir).cross(right).normalize();

        Matrix4f prevProj = RenderSystem.getProjectionMatrix();
        RenderSystem.setProjectionMatrix(cosmicProj, VertexSorting.DISTANCE_TO_ORIGIN);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO
        );
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int segs = 40;
        float pulse = 0.94f + 0.06f * Mth.sin(timeSec * 1.9f);
        float rHalo = radius * 1.55f * pulse;
        int aCore = (int) Mth.clamp(250 * alpha, 0f, 255f);
        int aMid = (int) Mth.clamp(190 * alpha, 0f, 255f);

        for (int i = 0; i < segs; i++) {
            float a0 = (float) (i * Math.PI * 2.0 / segs);
            float a1 = (float) ((i + 1) * Math.PI * 2.0 / segs);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);

            // Inner glowing disc
            addDiscVert(buf, modelViewMat, center, right, up, 0f, 0f, rCore, gCore, bCore, aCore);
            addDiscVert(buf, modelViewMat, center, right, up, c0 * radius, s0 * radius, rOuter, gOuter, bOuter, aMid);
            addDiscVert(buf, modelViewMat, center, right, up, c1 * radius, s1 * radius, rOuter, gOuter, bOuter, aMid);
            addDiscVert(buf, modelViewMat, center, right, up, 0f, 0f, rCore, gCore, bCore, aCore);

            // Outer soft boiling halo
            addDiscVert(buf, modelViewMat, center, right, up, c0 * radius, s0 * radius, rOuter, gOuter, bOuter, (int) (aMid * 0.65f));
            addDiscVert(buf, modelViewMat, center, right, up, c0 * rHalo, s0 * rHalo, rOuter, gOuter, bOuter, 0);
            addDiscVert(buf, modelViewMat, center, right, up, c1 * rHalo, s1 * rHalo, rOuter, gOuter, bOuter, 0);
            addDiscVert(buf, modelViewMat, center, right, up, c1 * radius, s1 * radius, rOuter, gOuter, bOuter, (int) (aMid * 0.65f));
        }

        BufferUploader.drawWithShader(buf.buildOrThrow());
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setProjectionMatrix(prevProj, VertexSorting.DISTANCE_TO_ORIGIN);
    }

    private static void drawBlackSunDisc(
            Matrix4f modelViewMat, Matrix4f cosmicProj, Vector3f center, Vector3f dir, float radius, float alpha
    ) {
        Vector3f refUp = Math.abs(dir.y) > 0.92f ? new Vector3f(1f, 0f, 0f) : new Vector3f(0f, 1f, 0f);
        Vector3f right = new Vector3f(refUp).cross(dir).normalize();
        Vector3f up = new Vector3f(dir).cross(right).normalize();

        Matrix4f prevProj = RenderSystem.getProjectionMatrix();
        RenderSystem.setProjectionMatrix(cosmicProj, VertexSorting.DISTANCE_TO_ORIGIN);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int segs = 36;
        int a = (int) Mth.clamp(alpha * 252f, 0f, 255f);
        for (int i = 0; i < segs; i++) {
            float a0 = (float) (i * Math.PI * 2.0 / segs);
            float a1 = (float) ((i + 1) * Math.PI * 2.0 / segs);
            float c0 = Mth.cos(a0) * radius, s0 = Mth.sin(a0) * radius;
            float c1 = Mth.cos(a1) * radius, s1 = Mth.sin(a1) * radius;
            addDiscVert(buf, modelViewMat, center, right, up, 0f, 0f, 6, 4, 10, a);
            addDiscVert(buf, modelViewMat, center, right, up, c0, s0, 12, 6, 16, a);
            addDiscVert(buf, modelViewMat, center, right, up, c1, s1, 12, 6, 16, a);
            addDiscVert(buf, modelViewMat, center, right, up, 0f, 0f, 6, 4, 10, a);
        }
        BufferUploader.drawWithShader(buf.buildOrThrow());
        RenderSystem.enableCull();
        RenderSystem.setProjectionMatrix(prevProj, VertexSorting.DISTANCE_TO_ORIGIN);
    }

    private static void addDiscVert(
            BufferBuilder buf, Matrix4f mat, Vector3f center, Vector3f right, Vector3f up,
            float rx, float ry, int r, int g, int b, int a
    ) {
        buf.addVertex(mat,
                center.x + right.x * rx + up.x * ry,
                center.y + right.y * rx + up.y * ry,
                center.z + right.z * rx + up.z * ry
        ).setColor(r, g, b, a);
    }

    private static void addColorSphereVert(
            BufferBuilder buf, Matrix4f mat, float phi, float theta, int r, int g, int b, int a
    ) {
        float x = Mth.sin(phi) * Mth.cos(theta);
        float y = Mth.cos(phi);
        float z = Mth.sin(phi) * Mth.sin(theta);
        buf.addVertex(mat, x, y, z).setColor(r, g, b, a);
    }
}
