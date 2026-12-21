package cn.aca.ultraman.client.render;

import cn.aca.ultraman.entity.kaiju.KaijuEntity;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * 圆谷特摄微缩摄影棚“定格炸点火花 → 多级翻滚黑烟火球 + 重力抛物线金色火花雨”演出渲染器：
 * - 严格仅在被击败怪兽自身的世界空间坐标渲染，100% 不锁定、不旋转、不震动玩家相机视角！
 * - 第一幕 (0..18 ticks)：怪兽硬直定格期间，胸肩腰背依次炸开 5 组皮套微型火药炸点（Squib Sparks）与体内透射必杀光束裂纹；
 * - 第二/三幕 (18..44 ticks)：双层贴地激波尘埃环 + 8 簇按视线深度排序的 Core Shader 翻滚汽油火球（白热火芯至外缘黑灰浓烟）
 *   + 96 道受真实重力牵引并带地面弹跳的金白火药长拉丝火花雨。
 */
public final class TokusatsuExplosionRenderer {
    private static final ResourceLocation STAR_SPRITE =
            ResourceLocation.fromNamespaceAndPath("aca_ultraman", "textures/environment/star_sprite.png");

    // 5 组第一幕皮套表面炸点局部归一化坐标 (x, yRatio, z, triggerTick)
    private static final float[][] SQUIB_SOCKETS = {
            { 0.05f, 0.62f, -0.38f,  1.2f},
            {-0.36f, 0.74f, -0.26f,  4.4f},
            { 0.38f, 0.48f, -0.30f,  7.8f},
            {-0.22f, 0.56f,  0.32f, 11.2f},
            { 0.12f, 0.68f, -0.40f, 14.4f}
    };

    private TokusatsuExplosionRenderer() {}

    public static void render(
            KaijuEntity entity,
            float deathAge,
            PoseStack pose,
            MultiBufferSource buffers
    ) {
        if (deathAge <= 0.01f) return;

        if (buffers instanceof MultiBufferSource.BufferSource bs) {
            bs.endBatch();
        }

        Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
        Quaternionf camRot = cam.rotation();
        Vec3 camPos = cam.getPosition();

        float h = Math.max(2.4f, entity.getBbHeight());
        float w = Math.max(1.6f, entity.getBbWidth());
        int beamCol = entity.deathBeamColor();
        float br = ((beamCol >>> 16) & 0xFF) / 255.0f;
        float bg = ((beamCol >>> 8) & 0xFF) / 255.0f;
        float bb = (beamCol & 0xFF) / 255.0f;

        float freezeEnd = (float) KaijuEntity.TOKUSATSU_FREEZE_TICKS;

        // ==================== 第一幕：硬直定格期皮套炸点电火花 & 体内透光能量刺芒 ====================
        if (deathAge <= freezeEnd + 1.2f) {
            renderActOneSquibsAndFissures(entity.getId(), deathAge, h, w, br, bg, bb, camRot, pose);
        }

        // ==================== 第二/三幕：圆谷微缩摄影棚火球浓烟 + 96 道抛物线金火花雨 ====================
        if (deathAge >= freezeEnd) {
            float blastTicks = deathAge - freezeEnd;
            float blastDuration = KaijuEntity.TOKUSATSU_TOTAL_DEATH_TICKS - freezeEnd;
            float progress = Mth.clamp(blastTicks / blastDuration, 0.0f, 1.0f);
            renderActTwoMiniaturePyrotechnics(entity, blastTicks, progress, h, w, br, bg, bb, camRot, camPos, pose);
        }

        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    private static void renderActOneSquibsAndFissures(
            int entityId, float deathAge, float h, float w,
            float br, float bg, float bb, Quaternionf camRot, PoseStack pose
    ) {
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO
        );

        // 1) 体内高压必杀能量透射光束芒（随定格推进愈发耀眼）
        float overload = Mth.clamp((deathAge - 4.0f) / 14.0f, 0.0f, 1.0f);
        if (overload > 0.02f) {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            BufferBuilder rayBuf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            Random rayRng = new Random(entityId * 31337L + 77L);
            int rayCount = 10;
            for (int i = 0; i < rayCount; i++) {
                float appear = i * 0.075f;
                float rayProg = Mth.clamp((overload - appear) / (1.0f - appear), 0.0f, 1.0f);
                if (rayProg <= 0.01f) continue;

                float yaw = rayRng.nextFloat() * ((float) Math.PI * 2.0f);
                float pitch = (rayRng.nextFloat() - 0.35f) * 1.35f;
                float rayLen = (w * 0.6f + h * 0.55f) * (0.4f + 0.9f * rayProg);
                float rayWidth = (0.09f + 0.14f * rayProg) * (w * 0.45f);

                pose.pushPose();
                pose.translate(0.0f, h * 0.56f, 0.0f);
                pose.mulPose(Axis.YP.rotation(yaw));
                pose.mulPose(Axis.XP.rotation(pitch));
                Matrix4f mat = pose.last().pose();
                int aCore = (int) (220 * rayProg);
                int cr = (int) (br * 255), cg = (int) (bg * 255), cb = (int) (bb * 255);

                rayBuf.addVertex(mat, -rayWidth, 0f, 0f).setColor(255, 255, 255, aCore);
                rayBuf.addVertex(mat,  rayWidth, 0f, 0f).setColor(255, 255, 255, aCore);
                rayBuf.addVertex(mat,  rayWidth * 2.6f, 0f, rayLen).setColor(cr, cg, cb, 0);
                rayBuf.addVertex(mat, -rayWidth * 2.6f, 0f, rayLen).setColor(cr, cg, cb, 0);
                pose.popPose();
            }
            drawIfPresent(rayBuf);
        }

        // 2) 皮套表面 5 组连续微型火药炸点电火花（Squib Sparks）
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder sparkBuf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f baseMat = pose.last().pose();

        for (int sIdx = 0; sIdx < SQUIB_SOCKETS.length; sIdx++) {
            float[] sock = SQUIB_SOCKETS[sIdx];
            float localAge = deathAge - sock[3];
            if (localAge < 0.0f || localAge > 9.5f) continue;

            float tau = localAge * 0.05f; // 秒
            float lifeFade = 1.0f - (localAge / 9.5f);
            float sx = sock[0] * w;
            float sy = sock[1] * h;
            float sz = sock[2] * w;

            Vector3f outNormal = new Vector3f(sock[0], 0.28f, sock[2]).normalize();
            Random rng = new Random(entityId * 9187L + sIdx * 4099L);
            for (int p = 0; p < 18; p++) {
                float speed = (3.8f + rng.nextFloat() * 5.6f) * (0.55f + w * 0.22f);
                Vector3f dir = new Vector3f(
                        outNormal.x + (rng.nextFloat() - 0.5f) * 1.45f,
                        outNormal.y + rng.nextFloat() * 1.15f,
                        outNormal.z + (rng.nextFloat() - 0.5f) * 1.45f
                ).normalize();
                emitParabolicSparkStreak(sparkBuf, baseMat, sx, sy, sz,
                        dir.x * speed, dir.y * speed, dir.z * speed,
                        tau, 0.032f, 15.5f, 0.038f, lifeFade);
            }
        }
        drawIfPresent(sparkBuf);

        // 3) 炸点瞬间白金闪光星芒
        RenderSystem.setShaderTexture(0, STAR_SPRITE);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        BufferBuilder flashBuf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (float[] sock : SQUIB_SOCKETS) {
            float localAge = deathAge - sock[3];
            if (localAge < 0.0f || localAge > 3.2f) continue;
            float fFade = 1.0f - (localAge / 3.2f);
            float fSize = (0.35f + 0.55f * (1.0f - fFade)) * (0.6f + w * 0.25f);
            addCameraBillboardTex(pose, flashBuf, camRot, sock[0] * w, sock[1] * h, sock[2] * w,
                    fSize, 255, 238, 175, (int) (255 * fFade));
        }
        drawIfPresent(flashBuf);
    }

    private static void renderActTwoMiniaturePyrotechnics(
            KaijuEntity entity, float blastTicks, float progress, float h, float w,
            float br, float bg, float bb, Quaternionf camRot, Vec3 camPos, PoseStack pose
    ) {
        ShaderInstance shader = UltraShaders.ultraBeamPlasma();
        float timeSec = (entity.tickCount + blastTicks) * 0.05f;
        float scale = Math.max(1.0f, (h / 3.4f));

        // 1) 双层贴地高速扩散激波环 (Mode 2 Additive)
        if (shader != null && progress < 0.65f) {
            float ringProg = progress / 0.65f;
            float r1 = (0.8f + 7.8f * (1.0f - (1.0f - ringProg) * (1.0f - ringProg))) * scale;
            float r2 = r1 * 0.62f;
            int a1 = (int) (245.0f * (1.0f - ringProg));

            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(
                    GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO
            );

            shader.safeGetUniform("BeamCoreColor").set(1.0f, 0.96f, 0.82f, 1.0f);
            shader.safeGetUniform("BeamOuterColor").set(1.0f, 0.54f, 0.14f, 1.0f);
            shader.safeGetUniform("BeamParams").set(timeSec, 0.0f, 2.0f, 10.0f);
            RenderSystem.setShader(UltraShaders::ultraBeamPlasma);

            BufferBuilder ringBuf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
            addHorizontalShockDisc(pose, ringBuf, 0.10f, r1, a1);
            addHorizontalShockDisc(pose, ringBuf, 0.28f, r2, (int) (a1 * 0.75f));
            drawIfPresent(ringBuf);
        }

        // 2) 圆谷微缩摄影棚 8 簇翻滚汽油火球与黑灰浓烟边（Mode 3 标准半透明混合，由远及近深度排序！）
        if (shader != null) {
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();

            shader.safeGetUniform("BeamCoreColor").set(1.0f, 0.98f, 0.85f, 1.0f);
            shader.safeGetUniform("BeamOuterColor").set(br, bg, bb, 1.0f);
            shader.safeGetUniform("BeamParams").set(timeSec, 0.0f, 3.0f, progress);
            RenderSystem.setShader(UltraShaders::ultraBeamPlasma);

            List<FireballPuff> puffs = buildFireballCluster(entity.getId(), progress, h, w, scale, entity.position(), camPos);
            puffs.sort(Comparator.comparingDouble((FireballPuff p) -> p.camDistSq).reversed());

            BufferBuilder puffBuf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
            for (FireballPuff p : puffs) {
                addFireballBillboard(pose, puffBuf, camRot, p);
            }
            drawIfPresent(puffBuf);
        }

        // 3) 96 道受真实重力牵引并带地面弹跳的金白火药长拉丝火花雨 (Additive)
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO
        );
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder showerBuf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f baseMat = pose.last().pose();
        Random sparkRng = new Random(entity.getId() * 65537L + 1966L);
        float tau = blastTicks * 0.05f;
        float showerFade = 1.0f - Mth.clamp((progress - 0.25f) / 0.75f, 0.0f, 1.0f);

        if (showerFade > 0.02f) {
            for (int i = 0; i < 96; i++) {
                float az = sparkRng.nextFloat() * ((float) Math.PI * 2.0f);
                float elev = 0.30f + sparkRng.nextFloat() * 1.08f;
                float spd = (5.2f + sparkRng.nextFloat() * 9.8f) * (0.72f + scale * 0.35f);

                float vx = Mth.cos(elev) * Mth.cos(az) * spd;
                float vy = Mth.sin(elev) * spd + 1.8f;
                float vz = Mth.cos(elev) * Mth.sin(az) * spd;

                float ox = (sparkRng.nextFloat() - 0.5f) * w * 0.55f;
                float oy = h * (0.28f + sparkRng.nextFloat() * 0.48f);
                float oz = (sparkRng.nextFloat() - 0.5f) * w * 0.55f;

                float trailDt = 0.048f + (i % 3) * 0.012f;
                float thickness = (0.042f + (i % 4) * 0.011f) * Math.max(0.85f, scale * 0.65f);
                emitParabolicSparkStreak(showerBuf, baseMat, ox, oy, oz, vx, vy, vz,
                        tau, trailDt, 17.5f, thickness, showerFade);
            }
        }
        drawIfPresent(showerBuf);

        // 4) 起爆前 5 ticks 核心白金宽银幕闪光星芒（仅限怪兽原地，绝不遮挡全屏或晃动相机）
        if (blastTicks < 5.5f) {
            float flashFade = 1.0f - (blastTicks / 5.5f);
            float flashSize = (1.6f + 2.6f * (1.0f - flashFade)) * scale;
            RenderSystem.setShaderTexture(0, STAR_SPRITE);
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            BufferBuilder coreFlash = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            addCameraBillboardTex(pose, coreFlash, camRot, 0.0f, h * 0.52f, 0.0f,
                    flashSize, 255, 246, 210, (int) (255 * flashFade));
            drawIfPresent(coreFlash);
        }
    }

    private record FireballPuff(float x, float y, float z, float radius, int seedR, int coolingG, int alpha, double camDistSq) {}

    private static List<FireballPuff> buildFireballCluster(
            int entityId, float progress, float h, float w, float scale, Vec3 entityPos, Vec3 camPos
    ) {
        Random rng = new Random(entityId * 131071L + 7L);
        List<FireballPuff> list = new ArrayList<>(8);
        float expand = 1.0f - (float) Math.pow(1.0f - Math.min(1.0f, progress * 2.4f), 2.6);
        float fadeOut = 1.0f - Mth.clamp((progress - 0.58f) / 0.42f, 0.0f, 1.0f);

        for (int i = 0; i < 8; i++) {
            float angle = (i / 8.0f) * ((float) Math.PI * 2.0f) + rng.nextFloat() * 0.45f;
            boolean isCrown = (i < 3);
            float radialSpread = isCrown ? (0.22f + rng.nextFloat() * 0.25f) * w : (0.48f + rng.nextFloat() * 0.42f) * w;
            float baseH = isCrown ? h * (0.52f + i * 0.18f) : h * (0.22f + (i % 3) * 0.14f);
            float riseSpeed = isCrown ? (2.6f + i * 0.55f) * scale : (1.15f + (i % 3) * 0.35f) * scale;

            float px = Mth.cos(angle) * radialSpread * (0.5f + 0.7f * progress);
            float py = baseH + progress * riseSpeed;
            float pz = Mth.sin(angle) * radialSpread * (0.5f + 0.7f * progress);

            float rad = (isCrown ? 1.55f : 1.28f) * scale * (0.45f + 0.75f * expand) * (1.0f + progress * 0.25f);
            // 外围低处火球更快冷却为黑灰浓烟，中心顶部主火球保持高温橙白火核更久
            float localCool = Mth.clamp(progress * (isCrown ? 1.02f : 1.32f) + (isCrown ? 0.0f : 0.12f), 0.0f, 1.0f);

            int seedR = (int) (rng.nextFloat() * 255.0f);
            int coolG = (int) (localCool * 255.0f);
            int alpha = (int) (242.0f * fadeOut);
            double dSq = entityPos.add(px, py, pz).distanceToSqr(camPos);
            list.add(new FireballPuff(px, py, pz, rad, seedR, coolG, alpha, dSq));
        }
        return list;
    }

    private static void emitParabolicSparkStreak(
            BufferBuilder buf, Matrix4f mat,
            float ox, float oy, float oz,
            float vx, float vy, float vz,
            float tau, float trailDt, float gravity,
            float thickness, float fade
    ) {
        if (tau <= 0.002f || fade <= 0.02f) return;
        float tHead = tau;
        float tTail = Math.max(0.0f, tau - trailDt);

        Vector3f head = evalSparkPosWithBounce(ox, oy, oz, vx, vy, vz, tHead, gravity);
        Vector3f tail = evalSparkPosWithBounce(ox, oy, oz, vx, vy, vz, tTail, gravity);

        Vector3f seg = new Vector3f(head).sub(tail);
        if (seg.lengthSquared() < 1.0e-5f) return;

        // 构造两条正交切带使 3D 火花在任何视角下都饱满锐利
        Vector3f upRef = Math.abs(seg.y) > seg.length() * 0.9f ? new Vector3f(1f, 0f, 0f) : new Vector3f(0f, 1f, 0f);
        Vector3f side1 = new Vector3f(seg).cross(upRef).normalize().mul(thickness);
        Vector3f side2 = new Vector3f(seg).cross(side1).normalize().mul(thickness);

        int aHead = (int) Mth.clamp(255.0f * fade, 0.0f, 255.0f);
        addSparkRibbon(buf, mat, head, tail, side1, aHead);
        addSparkRibbon(buf, mat, head, tail, side2, aHead);
    }

    private static Vector3f evalSparkPosWithBounce(
            float ox, float oy, float oz,
            float vx, float vy, float vz,
            float t, float g
    ) {
        float x = ox + vx * t;
        float z = oz + vz * t;
        float y = oy + vy * t - 0.5f * g * t * t;
        if (y < 0.04f) {
            // 解算触地时刻并赋予 0.32 恢复系数的特摄舞台地板火星弹跳！
            float disc = vy * vy + 2.0f * g * Math.max(0.0f, oy - 0.04f);
            float tHit = (vy + Mth.sqrt(Math.max(0.0f, disc))) / g;
            float dtAfter = Math.max(0.0f, t - tHit);
            float vImpact = Math.max(0.0f, g * tHit - vy);
            float vBounce = vImpact * 0.32f;
            y = Math.max(0.03f, 0.04f + vBounce * dtAfter - 0.5f * g * dtAfter * dtAfter);
        }
        return new Vector3f(x, y, z);
    }

    private static void addSparkRibbon(
            BufferBuilder buf, Matrix4f mat,
            Vector3f head, Vector3f tail, Vector3f side, int aHead
    ) {
        buf.addVertex(mat, head.x - side.x, head.y - side.y, head.z - side.z).setColor(255, 252, 222, aHead);
        buf.addVertex(mat, head.x + side.x, head.y + side.y, head.z + side.z).setColor(255, 252, 222, aHead);
        buf.addVertex(mat, tail.x + side.x * 0.5f, tail.y + side.y * 0.5f, tail.z + side.z * 0.5f).setColor(255, 162, 36, 0);
        buf.addVertex(mat, tail.x - side.x * 0.5f, tail.y - side.y * 0.5f, tail.z - side.z * 0.5f).setColor(255, 162, 36, 0);
    }

    private static void addHorizontalShockDisc(PoseStack pose, BufferBuilder buf, float y, float radius, int alpha) {
        if (alpha <= 4) return;
        PoseStack.Pose last = pose.last();
        Matrix4f mat = last.pose();
        Vector3f n = new Vector3f(0f, 1f, 0f).mul(last.normal());
        buf.addVertex(mat, -radius, y, -radius).setUv(0f, 0f).setColor(255, 255, 255, alpha).setNormal(n.x, n.y, n.z);
        buf.addVertex(mat,  radius, y, -radius).setUv(1f, 0f).setColor(255, 255, 255, alpha).setNormal(n.x, n.y, n.z);
        buf.addVertex(mat,  radius, y,  radius).setUv(1f, 1f).setColor(255, 255, 255, alpha).setNormal(n.x, n.y, n.z);
        buf.addVertex(mat, -radius, y,  radius).setUv(0f, 1f).setColor(255, 255, 255, alpha).setNormal(n.x, n.y, n.z);
    }

    private static void addFireballBillboard(PoseStack pose, BufferBuilder buf, Quaternionf camRot, FireballPuff p) {
        if (p.alpha <= 4) return;
        pose.pushPose();
        pose.translate(p.x, p.y, p.z);
        pose.mulPose(camRot);
        PoseStack.Pose last = pose.last();
        Matrix4f mat = last.pose();
        Vector3f n = new Vector3f(0f, 0f, 1f).mul(last.normal());
        float r = p.radius;

        buf.addVertex(mat, -r, -r, 0f).setUv(0f, 1f).setColor(p.seedR, p.coolingG, 255, p.alpha).setNormal(n.x, n.y, n.z);
        buf.addVertex(mat,  r, -r, 0f).setUv(1f, 1f).setColor(p.seedR, p.coolingG, 255, p.alpha).setNormal(n.x, n.y, n.z);
        buf.addVertex(mat,  r,  r, 0f).setUv(1f, 0f).setColor(p.seedR, p.coolingG, 255, p.alpha).setNormal(n.x, n.y, n.z);
        buf.addVertex(mat, -r,  r, 0f).setUv(0f, 0f).setColor(p.seedR, p.coolingG, 255, p.alpha).setNormal(n.x, n.y, n.z);
        pose.popPose();
    }

    private static void addCameraBillboardTex(
            PoseStack pose, BufferBuilder buf, Quaternionf camRot,
            float x, float y, float z, float r,
            int cr, int cg, int cb, int ca
    ) {
        if (ca <= 4) return;
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(camRot);
        Matrix4f mat = pose.last().pose();
        buf.addVertex(mat, -r * 1.4f, -r, 0f).setUv(0f, 0f).setColor(cr, cg, cb, ca);
        buf.addVertex(mat,  r * 1.4f, -r, 0f).setUv(1f, 0f).setColor(cr, cg, cb, ca);
        buf.addVertex(mat,  r * 1.4f,  r, 0f).setUv(1f, 1f).setColor(cr, cg, cb, ca);
        buf.addVertex(mat, -r * 1.4f,  r, 0f).setUv(0f, 1f).setColor(cr, cg, cb, ca);
        pose.popPose();
    }

    private static void drawIfPresent(BufferBuilder buf) {
        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }
}
