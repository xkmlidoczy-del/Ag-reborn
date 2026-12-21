package cn.aca.ultraman.client.render;

import cn.aca.ultraman.core.UltraHeroSpec.SpecialArchetype;
import cn.aca.ultraman.entity.UltraProjectileEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * 19 奥特曼 46 形态专属切割技 / 远程特技 3D 多层高动态体积特效渲染器（V20 M3 扩展版）：
 * - 八分光轮 / 斯派利敖光轮：24 齿高速自转双层激光锯盘 + 外缘电离日冕光晕环 + 双螺旋流光拖尾带；
 * - 赛文冰斧头镖 / 赛罗双头镖：立体铂银弯刃 + 翠绿意念光焰外鞘 + 360° 超高速旋斩残影刀轮盘；
 * - 迪迦光刃 / 帕拉吉次元斩 / 欧布圣剑 / 光子冰刀 / 贝利亚黄昏：三层炽白-主色-流火新月剑气 + 破空螺旋冲击环；
 * - 高爆火球 / 星芒追踪弹 / 极寒冰棱 / 千兆怨灵暗雷球：多层反旋等离子核与长彗尾流光。
 */
public class UltraProjectileRenderer extends EntityRenderer<UltraProjectileEntity> {
    private static final ResourceLocation CORE_TEX =
            ResourceLocation.fromNamespaceAndPath("aca_ultraman", "textures/entity/fx/beam_core.png");

    public UltraProjectileRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(UltraProjectileEntity entity, float entityYaw, float partialTick,
                       PoseStack pose, MultiBufferSource buffers, int packedLight) {
        SpecialArchetype arch = entity.archetype();
        int core = entity.coreColor();
        int outer = entity.outerColor();
        float rad = Math.max(0.48f, entity.radius());
        float age = entity.tickCount + partialTick;
        float yaw = Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot());
        float pitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());

        pose.pushPose();
        pose.translate(0.0f, 0.35f, 0.0f);
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        pose.mulPose(Axis.XP.rotationDegrees(pitch));
        pose.mulPose(Axis.ZP.rotationDegrees(entity.bankDeg()));

        if (buffers instanceof MultiBufferSource.BufferSource bs) {
            bs.endBatch();
        }

        UltraHdrBloomPipeline.drawDualTexturedAdditive(CORE_TEX, 1.45f, vc -> {
            switch (arch) {
                case RAZOR_BOOMERANG -> renderSerratedHaloDisc(pose, vc, rad, age, core, outer);
                case SLUGGER_CRESCENT -> renderSluggerCrescent(pose, vc, rad, age, core, outer, false);
                case TWIN_SLUGGERS -> renderSluggerCrescent(pose, vc, rad, age, core, outer, true);
                case CRESCENT_WAVE_SLASH -> renderCrescentWaveBlade(pose, vc, rad, age, core, outer);
                case HEAVY_FIREBALL -> renderMoltenPlasmaSphere(pose, vc, rad, age, core, outer);
                case HOMING_STAR_VOLLEY -> renderAstroStarPrism(pose, vc, rad, age, core, outer);
                case FREEZE_BOLT_VOLLEY -> renderCryoDiamondLance(pose, vc, rad, age, core, outer);
                case DARK_SOUL_VOLLEY -> renderDarkReionicsOrb(pose, vc, rad, age, core, outer);
                case LIGHT_WING_FIELD -> renderLightWingProjectile(pose, vc, rad, age, core, outer);
                case GALAXY_SHIELD_LANCE -> renderGalaxyShieldLance(pose, vc, rad, age, core, outer);
                case KNIGHT_SWORD_STORM -> renderKnightSwordStorm(pose, vc, rad, age, core, outer);
                default -> renderMoltenPlasmaSphere(pose, vc, rad, age, core, outer);
            }
        });

        pose.popPose();
    }

    private static void renderSerratedHaloDisc(PoseStack pose, VertexConsumer vc, float rad, float age, int core, int outer) {
        int cr = (core >>> 16) & 0xFF, cg = (core >>> 8) & 0xFF, cb = core & 0xFF;
        int or = (outer >>> 16) & 0xFF, og = (outer >>> 8) & 0xFF, ob = outer & 0xFF;

        // 1. 外层柔和电离光晕圆环 + 后掠双流光缎带
        drawFlatGradientRing(pose, vc, rad * 0.25f, rad * 1.48f, 28, or, og, ob, 130, 0);
        drawDualWakeRibbons(pose, vc, rad * 0.86f, rad * 3.2f, age, or, og, ob, 165);

        // 2. 高速自转 24 齿激光切割光轮主盘
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(age * 58.0f));
        Matrix4f mat = pose.last().pose();

        int teeth = 24;
        float rInner = rad * 0.38f;
        float rMid = rad * 0.92f;
        float rTip = rad * 1.32f;

        for (int i = 0; i < teeth; i++) {
            float a0 = (float) (i * Math.PI * 2.0 / teeth);
            float aMid = (float) ((i + 0.28) * Math.PI * 2.0 / teeth);
            float a1 = (float) ((i + 1.0) * Math.PI * 2.0 / teeth);

            float ix0 = Mth.cos(a0) * rInner, iz0 = Mth.sin(a0) * rInner;
            float ix1 = Mth.cos(a1) * rInner, iz1 = Mth.sin(a1) * rInner;
            float mx0 = Mth.cos(a0) * rMid, mz0 = Mth.sin(a0) * rMid;
            float mx1 = Mth.cos(a1) * rMid, mz1 = Mth.sin(a1) * rMid;
            float tx = Mth.cos(aMid) * rTip, tz = Mth.sin(aMid) * rTip;

            for (float yOff : new float[]{0.042f, -0.042f}) {
                addQuad(mat, vc, ix0, yOff, iz0, mx0, 0f, mz0, mx1, 0f, mz1, ix1, yOff, iz1, 255, 255, 255, 245);
            }
            addQuad(mat, vc, mx0, 0.024f, mz0, tx, 0f, tz, mx1, 0.024f, mz1, mx0, -0.024f, mz0, or, og, ob, 235);
            addQuad(mat, vc, mx0 * 0.96f, 0.01f, mz0 * 0.96f, tx * 0.92f, 0f, tz * 0.92f,
                    mx1 * 0.96f, 0.01f, mz1 * 0.96f, mx0 * 0.96f, -0.01f, mz0 * 0.96f, cr, cg, cb, 225);
        }
        drawOctaCore(pose, vc, rad * 0.30f, 255, 255, 255, 235);
        pose.popPose();
    }

    private static void renderSluggerCrescent(PoseStack pose, VertexConsumer vc, float rad, float age,
                                              int core, int outer, boolean twin) {
        int cr = (core >>> 16) & 0xFF, cg = (core >>> 8) & 0xFF, cb = core & 0xFF;
        int or = (outer >>> 16) & 0xFF, og = (outer >>> 8) & 0xFF, ob = outer & 0xFF;

        int count = twin ? 2 : 1;
        for (int idx = 0; idx < count; idx++) {
            pose.pushPose();
            if (twin) {
                float side = (idx == 0) ? -1.0f : 1.0f;
                pose.translate(side * rad * 0.42f, side * 0.09f, 0.0f);
                pose.mulPose(Axis.ZP.rotationDegrees(side * 24.0f));
                // 360° 翠青旋斩刀轮残影圆盘
                drawFlatGradientRing(pose, vc, rad * 0.45f, rad * 1.24f, 24, or, og, ob, 145, 0);
                pose.mulPose(Axis.YP.rotationDegrees(side * age * 56.0f));
            } else {
                drawFlatGradientRing(pose, vc, rad * 0.48f, rad * 1.32f, 26, or, og, ob, 160, 0);
                drawDualWakeRibbons(pose, vc, rad * 0.72f, rad * 2.8f, age, or, og, ob, 165);
                pose.mulPose(Axis.YP.rotationDegrees(age * 62.0f));
            }
            Matrix4f mat = pose.last().pose();

            int segs = 9;
            float span = 2.45f;
            for (int i = 0; i < segs; i++) {
                float t0 = (float) i / segs;
                float t1 = (float) (i + 1) / segs;
                float a0 = -span * 0.5f + span * t0;
                float a1 = -span * 0.5f + span * t1;
                float w0 = Mth.sin(t0 * (float) Math.PI);
                float w1 = Mth.sin(t1 * (float) Math.PI);

                float rOut0 = rad * (0.82f + 0.38f * w0);
                float rOut1 = rad * (0.82f + 0.38f * w1);
                float rIn0 = rad * (0.50f + 0.08f * w0);
                float rIn1 = rad * (0.50f + 0.08f * w1);

                float ox0 = Mth.cos(a0) * rOut0, oz0 = Mth.sin(a0) * rOut0;
                float ox1 = Mth.cos(a1) * rOut1, oz1 = Mth.sin(a1) * rOut1;
                float ix0 = Mth.cos(a0) * rIn0, iz0 = Mth.sin(a0) * rIn0;
                float ix1 = Mth.cos(a1) * rIn1, iz1 = Mth.sin(a1) * rIn1;

                // 铂银炽白立体冰斧主刃
                addQuad(mat, vc, ix0, 0.06f, iz0, ox0, 0f, oz0, ox1, 0f, oz1, ix1, 0.06f, iz1, 255, 255, 255, 250);
                addQuad(mat, vc, ix0, -0.06f, iz0, ox0, 0f, oz0, ox1, 0f, oz1, ix1, -0.06f, iz1, cr, cg, cb, 245);
                // 翠绿/青金奥特念力光焰刃锋外鞘
                addQuad(mat, vc, ox0 * 0.95f, 0f, oz0 * 0.95f, ox0 * 1.28f, 0f, oz0 * 1.28f,
                        ox1 * 1.28f, 0f, oz1 * 1.28f, ox1 * 0.95f, 0f, oz1 * 0.95f, or, og, ob, 210);
            }
            pose.popPose();
        }
    }

    private static void renderCrescentWaveBlade(PoseStack pose, VertexConsumer vc, float rad, float age, int core, int outer) {
        pose.pushPose();
        Matrix4f mat = pose.last().pose();
        int cr = (core >>> 16) & 0xFF, cg = (core >>> 8) & 0xFF, cb = core & 0xFF;
        int or = (outer >>> 16) & 0xFF, og = (outer >>> 8) & 0xFF, ob = outer & 0xFF;

        int segs = 16;
        float arcSpan = 2.68f;
        float rApex = rad * 1.82f;
        float rOuter = rad * 1.62f;
        float rMid = rad * 1.15f;
        float rInner = rad * 0.70f;

        for (int i = 0; i < segs; i++) {
            float t0 = (float) i / segs;
            float t1 = (float) (i + 1) / segs;
            float a0 = -arcSpan * 0.5f + arcSpan * t0;
            float a1 = -arcSpan * 0.5f + arcSpan * t1;
            float env0 = Mth.sin(t0 * (float) Math.PI);
            float env1 = Mth.sin(t1 * (float) Math.PI);

            float ax0 = Mth.sin(a0) * rApex, az0 = Mth.cos(a0) * rApex * 0.76f;
            float ax1 = Mth.sin(a1) * rApex, az1 = Mth.cos(a1) * rApex * 0.76f;
            float ox0 = Mth.sin(a0) * rOuter, oz0 = Mth.cos(a0) * rOuter * 0.72f;
            float ox1 = Mth.sin(a1) * rOuter, oz1 = Mth.cos(a1) * rOuter * 0.72f;
            float mx0 = Mth.sin(a0) * rMid, mz0 = Mth.cos(a0) * rMid * 0.60f;
            float mx1 = Mth.sin(a1) * rMid, mz1 = Mth.cos(a1) * rMid * 0.60f;
            float ix0 = Mth.sin(a0) * rInner, iz0 = Mth.cos(a0) * rInner * 0.44f;
            float ix1 = Mth.sin(a1) * rInner, iz1 = Mth.cos(a1) * rInner * 0.44f;

            float h0 = 0.14f * env0;
            float h1 = 0.14f * env1;

            // 外缘破空激波光晕层
            vc.addVertex(mat, ox0, 0f, oz0).setColor(or, og, ob, 210).setUv(0f, 0f).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, ax0, 0f, az0).setColor(or, og, ob, 0).setUv(1f, 0f).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, ax1, 0f, az1).setColor(or, og, ob, 0).setUv(1f, 1f).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, ox1, 0f, oz1).setColor(or, og, ob, 210).setUv(0f, 1f).setLight(LightTexture.FULL_BRIGHT);

            // 炽白锋刃核心层
            addQuad(mat, vc, mx0, h0, mz0, ox0, 0f, oz0, ox1, 0f, oz1, mx1, h1, mz1, 255, 255, 255, 252);
            addQuad(mat, vc, mx0, -h0, mz0, ox0, 0f, oz0, ox1, 0f, oz1, mx1, -h1, mz1, cr, cg, cb, 248);

            // 后掠等离子剑风层
            vc.addVertex(mat, ix0, 0f, iz0 - 0.55f).setColor(or, og, ob, 0).setUv(0f, 0f).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, mx0, h0, mz0).setColor(or, og, ob, 215).setUv(1f, 0f).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, mx1, h1, mz1).setColor(or, og, ob, 215).setUv(1f, 1f).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, ix1, 0f, iz1 - 0.55f).setColor(or, og, ob, 0).setUv(0f, 1f).setLight(LightTexture.FULL_BRIGHT);

            vc.addVertex(mat, ix0, 0f, iz0 - 0.55f).setColor(or, og, ob, 0).setUv(0f, 0f).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, mx0, -h0, mz0).setColor(or, og, ob, 215).setUv(1f, 0f).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, mx1, -h1, mz1).setColor(or, og, ob, 215).setUv(1f, 1f).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, ix1, 0f, iz1 - 0.55f).setColor(or, og, ob, 0).setUv(0f, 1f).setLight(LightTexture.FULL_BRIGHT);
        }
        pose.popPose();
    }

    private static void renderMoltenPlasmaSphere(PoseStack pose, VertexConsumer vc, float rad, float age, int core, int outer) {
        int cr = (core >>> 16) & 0xFF, cg = (core >>> 8) & 0xFF, cb = core & 0xFF;
        int or = (outer >>> 16) & 0xFF, og = (outer >>> 8) & 0xFF, ob = outer & 0xFF;
        float pulse = 0.92f + 0.09f * Mth.sin(age * 1.1f);

        pose.pushPose();
        drawTailCone(pose, vc, rad * 0.76f, rad * 3.1f, or, og, ob, 185);
        drawTailCone(pose, vc, rad * 0.40f, rad * 2.1f, cr, cg, cb, 215);

        pose.mulPose(Axis.YP.rotationDegrees(age * 22f));
        drawSphereMesh(pose, vc, rad * 0.52f * pulse, 14, 10, 255, 255, 255, 252);
        pose.mulPose(Axis.XP.rotationDegrees(-age * 28f));
        drawSphereMesh(pose, vc, rad * 0.88f * pulse, 16, 12, cr, cg, cb, 210);
        drawSphereMesh(pose, vc, rad * 1.16f * pulse, 14, 10, or, og, ob, 130);

        pose.pushPose();
        pose.mulPose(Axis.XP.rotationDegrees(65f));
        drawFlatGradientRing(pose, vc, rad * 0.96f, rad * 1.56f, 20, or, og, ob, 215, 0);
        pose.mulPose(Axis.YP.rotationDegrees(75f));
        drawFlatGradientRing(pose, vc, rad * 0.96f, rad * 1.46f, 20, cr, cg, cb, 180, 0);
        pose.popPose();
        pose.popPose();
    }

    private static void renderAstroStarPrism(PoseStack pose, VertexConsumer vc, float rad, float age, int core, int outer) {
        int cr = (core >>> 16) & 0xFF, cg = (core >>> 8) & 0xFF, cb = core & 0xFF;
        int or = (outer >>> 16) & 0xFF, og = (outer >>> 8) & 0xFF, ob = outer & 0xFF;

        pose.pushPose();
        pose.mulPose(Axis.ZP.rotationDegrees(age * 34f));
        Matrix4f mat = pose.last().pose();

        int pts = 5;
        for (int i = 0; i < pts; i++) {
            float a0 = (float) (i * Math.PI * 2.0 / pts);
            float aMid = (float) ((i + 0.5) * Math.PI * 2.0 / pts);
            float a1 = (float) ((i + 1.0) * Math.PI * 2.0 / pts);
            float tx = Mth.cos(a0) * rad * 1.08f, ty = Mth.sin(a0) * rad * 1.08f;
            float vx = Mth.cos(aMid) * rad * 0.40f, vy = Mth.sin(aMid) * rad * 0.40f;
            float nx = Mth.cos(a1) * rad * 1.08f, ny = Mth.sin(a1) * rad * 1.08f;

            addQuad(mat, vc, 0f, 0f, 0.48f * rad, tx, ty, 0f, vx, vy, 0f, 0f, 0f, -0.48f * rad, 255, 255, 255, 248);
            addQuad(mat, vc, 0f, 0f, 0.48f * rad, vx, vy, 0f, nx, ny, 0f, 0f, 0f, -0.48f * rad, or, og, ob, 225);
        }
        drawTailCone(pose, vc, rad * 0.42f, rad * 2.8f, or, og, ob, 195);
        drawTailCone(pose, vc, rad * 0.20f, rad * 2.0f, cr, cg, cb, 220);
        pose.popPose();
    }

    private static void renderCryoDiamondLance(PoseStack pose, VertexConsumer vc, float rad, float age, int core, int outer) {
        int cr = (core >>> 16) & 0xFF, cg = (core >>> 8) & 0xFF, cb = core & 0xFF;
        int or = (outer >>> 16) & 0xFF, og = (outer >>> 8) & 0xFF, ob = outer & 0xFF;

        pose.pushPose();
        pose.mulPose(Axis.ZP.rotationDegrees(age * 28f));
        pose.scale(0.68f, 0.68f, 2.05f);
        drawOctaCore(pose, vc, rad * 0.74f, 255, 255, 255, 250);
        drawOctaCore(pose, vc, rad * 1.12f, or, og, ob, 175);
        pose.popPose();
        drawTailCone(pose, vc, rad * 0.36f, rad * 2.4f, or, og, ob, 185);
        drawTailCone(pose, vc, rad * 0.18f, rad * 1.7f, cr, cg, cb, 215);
    }

    private static void renderDarkReionicsOrb(PoseStack pose, VertexConsumer vc, float rad, float age, int core, int outer) {
        int cr = (core >>> 16) & 0xFF, cg = (core >>> 8) & 0xFF, cb = core & 0xFF;
        int or = (outer >>> 16) & 0xFF, og = (outer >>> 8) & 0xFF, ob = outer & 0xFF;

        pose.pushPose();
        drawTailCone(pose, vc, rad * 0.56f, rad * 3.0f, cr, cg, cb, 200);
        pose.mulPose(Axis.YP.rotationDegrees(-age * 38f));
        drawSphereMesh(pose, vc, rad * 0.44f, 12, 8, 255, 225, 240, 248);
        drawSphereMesh(pose, vc, rad * 0.72f, 12, 10, or, og, ob, 215);
        pose.mulPose(Axis.ZP.rotationDegrees(age * 46f));
        drawFlatGradientRing(pose, vc, rad * 0.68f, rad * 1.42f, 12, cr, cg, cb, 225, 0);
        pose.popPose();
    }

    private static void renderLightWingProjectile(PoseStack pose, VertexConsumer vc, float rad, float age,
                                                  int core, int outer) {
        int cr = (core >>> 16) & 0xFF, cg = (core >>> 8) & 0xFF, cb = core & 0xFF;
        int or = (outer >>> 16) & 0xFF, og = (outer >>> 8) & 0xFF, ob = outer & 0xFF;
        float pulse = 0.94f + 0.08f * Mth.sin(age * 1.25f);

        pose.pushPose();
        drawDualWakeRibbons(pose, vc, rad * 0.82f, rad * 3.1f, age, or, og, ob, 175);
        pose.pushPose();
        pose.mulPose(Axis.ZP.rotationDegrees(age * 18f));
        drawHaloRingXY(pose, vc, rad * 0.42f, rad * 0.92f, 22, or, og, ob, 150);
        pose.popPose();

        for (int side : new int[]{-1, 1}) {
            for (int feather = 0; feather < 5; feather++) {
                float f = feather / 4.0f;
                float rootX = side * rad * (0.08f + f * 0.08f);
                float rootY = rad * (0.02f - f * 0.055f);
                float bendX = side * rad * (0.58f + f * 0.18f);
                float bendY = rad * (0.20f + f * 0.04f);
                float tipX = side * rad * ((1.52f - f * 0.16f) * pulse);
                float tipY = rad * (0.52f - f * 0.19f);
                float halfW = rad * (0.11f - f * 0.012f);
                Matrix4f mat = pose.last().pose();
                addQuad(mat, vc,
                        rootX, rootY - halfW, 0.04f,
                        bendX, bendY - halfW * 0.72f, 0.02f,
                        tipX, tipY, 0.0f,
                        bendX, bendY + halfW * 0.72f, -0.02f,
                        or, og, ob, 182);
                addQuad(mat, vc,
                        rootX, rootY - halfW * 0.55f, 0.07f,
                        bendX, bendY - halfW * 0.40f, 0.05f,
                        tipX * 0.93f, tipY, 0.02f,
                        bendX, bendY + halfW * 0.40f, 0.01f,
                        cr, cg, cb, 220);
                addQuad(mat, vc,
                        rootX, rootY - halfW * 0.20f, 0.09f,
                        bendX, bendY - halfW * 0.16f, 0.07f,
                        tipX * 0.82f, tipY, 0.04f,
                        bendX, bendY + halfW * 0.16f, 0.03f,
                        255, 255, 255, 235);
            }
        }
        drawOctaCore(pose, vc, rad * 0.34f * pulse, 255, 255, 255, 242);
        drawTailCone(pose, vc, rad * 0.38f, rad * 2.4f, or, og, ob, 180);
        pose.popPose();
    }

    private static void renderGalaxyShieldLance(PoseStack pose, VertexConsumer vc, float rad, float age,
                                                int core, int outer) {
        int cr = (core >>> 16) & 0xFF, cg = (core >>> 8) & 0xFF, cb = core & 0xFF;
        int or = (outer >>> 16) & 0xFF, og = (outer >>> 8) & 0xFF, ob = outer & 0xFF;
        float pulse = 0.95f + 0.06f * Mth.sin(age * 1.4f);

        pose.pushPose();
        drawDualWakeRibbons(pose, vc, rad * 0.62f, rad * 3.0f, age, or, og, ob, 165);

        pose.pushPose();
        pose.translate(0f, 0f, rad * 0.52f);
        pose.scale(0.64f * pulse, 0.64f * pulse, 2.55f);
        drawOctaCore(pose, vc, rad * 0.86f, 255, 255, 255, 246);
        pose.scale(1.30f, 1.30f, 1.06f);
        drawOctaCore(pose, vc, rad * 0.86f, or, og, ob, 150);
        pose.popPose();

        pose.pushPose();
        pose.translate(0f, 0f, -rad * 0.34f);
        drawHaloRingXY(pose, vc, rad * 0.90f, rad * 1.48f, 24, or, og, ob, 210);
        pose.mulPose(Axis.ZP.rotationDegrees(age * 26f));
        drawHaloRingXY(pose, vc, rad * 0.52f, rad * 0.84f, 18, cr, cg, cb, 195);
        pose.popPose();

        drawOctaCore(pose, vc, rad * 0.42f * pulse, 255, 255, 255, 238);
        pose.popPose();
    }

    private static void renderKnightSwordStorm(PoseStack pose, VertexConsumer vc, float rad, float age,
                                               int core, int outer) {
        int cr = (core >>> 16) & 0xFF, cg = (core >>> 8) & 0xFF, cb = core & 0xFF;
        int or = (outer >>> 16) & 0xFF, og = (outer >>> 8) & 0xFF, ob = outer & 0xFF;
        float pulse = 0.94f + 0.08f * Mth.sin(age * 1.55f);

        pose.pushPose();
        drawDualWakeRibbons(pose, vc, rad * 0.58f, rad * 2.9f, age, or, og, ob, 168);
        pose.pushPose();
        pose.mulPose(Axis.ZP.rotationDegrees(age * 82f));
        drawHaloRingXY(pose, vc, rad * 0.48f, rad * 1.12f, 18, or, og, ob, 150);
        pose.popPose();

        Matrix4f mat = pose.last().pose();
        float spin = age * 56f;
        drawSlashArcXY(mat, vc, rad * 0.28f, rad * 1.34f, 2.32f, spin, or, og, ob, 195);
        drawSlashArcXY(mat, vc, rad * 0.34f, rad * 1.22f, 2.20f, spin + 118f, cr, cg, cb, 225);
        drawSlashArcXY(mat, vc, rad * 0.20f, rad * 1.06f * pulse, 2.05f, spin + 238f, 255, 255, 255, 232);
        pose.pushPose();
        pose.translate(0f, 0f, rad * 0.42f);
        pose.mulPose(Axis.ZP.rotationDegrees(age * 34f));
        pose.scale(0.50f, 0.50f, 2.15f);
        drawOctaCore(pose, vc, rad * 0.72f, 255, 255, 255, 242);
        pose.popPose();
        pose.popPose();
    }

    private static void drawHaloRingXY(PoseStack pose, VertexConsumer vc, float rIn, float rOut, int segs,
                                       int cr, int cg, int cb, int a) {
        Matrix4f mat = pose.last().pose();
        for (int i = 0; i < segs; i++) {
            float a0 = (float) (i * Math.PI * 2.0 / segs);
            float a1 = (float) ((i + 1) * Math.PI * 2.0 / segs);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            vc.addVertex(mat, c0 * rIn, s0 * rIn, 0f).setColor(cr, cg, cb, a).setUv(0f, 0f).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, c0 * rOut, s0 * rOut, 0f).setColor(cr, cg, cb, a / 3).setUv(1f, 0f).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, c1 * rOut, s1 * rOut, 0f).setColor(cr, cg, cb, a / 3).setUv(1f, 1f).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, c1 * rIn, s1 * rIn, 0f).setColor(cr, cg, cb, a).setUv(0f, 1f).setLight(LightTexture.FULL_BRIGHT);
        }
    }

    private static void drawSlashArcXY(Matrix4f mat, VertexConsumer vc, float rIn, float rOut, float spanRad,
                                       float rotationDeg, int cr, int cg, int cb, int alpha) {
        int segs = 14;
        float baseRot = (float) Math.toRadians(rotationDeg);
        for (int i = 0; i < segs; i++) {
            float t0 = (float) i / segs;
            float t1 = (float) (i + 1) / segs;
            float a0 = baseRot - spanRad * 0.5f + spanRad * t0;
            float a1 = baseRot - spanRad * 0.5f + spanRad * t1;
            float env0 = Mth.sin(t0 * (float) Math.PI);
            float env1 = Mth.sin(t1 * (float) Math.PI);
            float ro0 = Mth.lerp(env0, rIn, rOut) * 1.04f;
            float ro1 = Mth.lerp(env1, rIn, rOut) * 1.04f;
            float ri0 = rIn * 0.84f;
            float ri1 = rIn * 0.84f;
            int a0i = (int) (alpha * env0);
            int a1i = (int) (alpha * env1);
            float xo0 = Mth.cos(a0) * ro0, yo0 = Mth.sin(a0) * ro0;
            float xo1 = Mth.cos(a1) * ro1, yo1 = Mth.sin(a1) * ro1;
            float xi0 = Mth.cos(a0) * ri0, yi0 = Mth.sin(a0) * ri0;
            float xi1 = Mth.cos(a1) * ri1, yi1 = Mth.sin(a1) * ri1;
            vc.addVertex(mat, xi0, yi0, 0f).setColor(cr, cg, cb, 18).setUv(0f, 0f).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, xo0, yo0, 0f).setColor(cr, cg, cb, a0i / 2).setUv(1f, 0f).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, xo1, yo1, 0f).setColor(cr, cg, cb, a1i / 2).setUv(1f, 1f).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, xi1, yi1, 0f).setColor(cr, cg, cb, 18).setUv(0f, 1f).setLight(LightTexture.FULL_BRIGHT);
            float rw0 = Mth.lerp(0.20f, ri0, ro0);
            float rw1 = Mth.lerp(0.20f, ri1, ro1);
            float xw0 = Mth.cos(a0) * rw0, yw0 = Mth.sin(a0) * rw0;
            float xw1 = Mth.cos(a1) * rw1, yw1 = Mth.sin(a1) * rw1;
            vc.addVertex(mat, xw0, yw0, 0.02f).setColor(255, 255, 255, a0i).setUv(0f, 0f).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, xo0, yo0, 0.02f).setColor(cr, cg, cb, a0i).setUv(1f, 0f).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, xo1, yo1, 0.02f).setColor(cr, cg, cb, a1i).setUv(1f, 1f).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, xw1, yw1, 0.02f).setColor(255, 255, 255, a1i).setUv(0f, 1f).setLight(LightTexture.FULL_BRIGHT);
        }
    }

    private static void drawDualWakeRibbons(PoseStack pose, VertexConsumer vc, float halfSpan, float len, float age,
                                            int r, int g, int b, int a) {
        Matrix4f mat = pose.last().pose();
        int segs = 6;
        for (int side : new int[]{-1, 1}) {
            for (int i = 0; i < segs; i++) {
                float t0 = (float) i / segs;
                float t1 = (float) (i + 1) / segs;
                float z0 = -t0 * len;
                float z1 = -t1 * len;
                float x0 = side * halfSpan * (1.0f - t0 * 0.45f) + Mth.sin(age * 0.7f + t0 * 4.5f) * 0.12f;
                float x1 = side * halfSpan * (1.0f - t1 * 0.45f) + Mth.sin(age * 0.7f + t1 * 4.5f) * 0.12f;
                float w0 = 0.14f * (1.0f - t0 * 0.75f);
                float w1 = 0.14f * (1.0f - t1 * 0.75f);
                int a0 = (int) (a * (1.0f - t0));
                int a1 = (int) (a * (1.0f - t1));
                vc.addVertex(mat, x0, w0, z0).setColor(r, g, b, a0).setUv(0f, 0f).setLight(LightTexture.FULL_BRIGHT);
                vc.addVertex(mat, x0, -w0, z0).setColor(r, g, b, a0).setUv(1f, 0f).setLight(LightTexture.FULL_BRIGHT);
                vc.addVertex(mat, x1, -w1, z1).setColor(r, g, b, a1).setUv(1f, 1f).setLight(LightTexture.FULL_BRIGHT);
                vc.addVertex(mat, x1, w1, z1).setColor(r, g, b, a1).setUv(0f, 1f).setLight(LightTexture.FULL_BRIGHT);
            }
        }
    }

    private static void drawFlatGradientRing(PoseStack pose, VertexConsumer vc, float rIn, float rOut, int segs,
                                             int cr, int cg, int cb, int aIn, int aOut) {
        Matrix4f mat = pose.last().pose();
        for (int i = 0; i < segs; i++) {
            float a0 = (float) (i * Math.PI * 2.0 / segs);
            float a1 = (float) ((i + 1) * Math.PI * 2.0 / segs);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            vc.addVertex(mat, c0 * rIn, 0f, s0 * rIn).setColor(cr, cg, cb, aIn).setUv(0f, 0f).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, c0 * rOut, 0f, s0 * rOut).setColor(cr, cg, cb, aOut).setUv(1f, 0f).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, c1 * rOut, 0f, s1 * rOut).setColor(cr, cg, cb, aOut).setUv(1f, 1f).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, c1 * rIn, 0f, s1 * rIn).setColor(cr, cg, cb, aIn).setUv(0f, 1f).setLight(LightTexture.FULL_BRIGHT);
        }
    }

    private static void drawOctaCore(PoseStack pose, VertexConsumer vc, float r, int cr, int cg, int cb, int a) {
        Matrix4f mat = pose.last().pose();
        addQuad(mat, vc, 0, r, 0, r, 0, 0, 0, 0, r, -r, 0, 0, cr, cg, cb, a);
        addQuad(mat, vc, 0, r, 0, -r, 0, 0, 0, 0, -r, r, 0, 0, cr, cg, cb, a);
        addQuad(mat, vc, 0, -r, 0, r, 0, 0, 0, 0, r, -r, 0, 0, cr, cg, cb, a);
        addQuad(mat, vc, 0, -r, 0, -r, 0, 0, 0, 0, -r, r, 0, 0, cr, cg, cb, a);
    }

    private static void drawSphereMesh(PoseStack pose, VertexConsumer vc, float r, int slices, int stacks,
                                       int cr, int cg, int cb, int a) {
        Matrix4f mat = pose.last().pose();
        for (int i = 0; i < stacks; i++) {
            double p0 = Math.PI * i / stacks;
            double p1 = Math.PI * (i + 1) / stacks;
            for (int j = 0; j < slices; j++) {
                double t0 = Math.PI * 2.0 * j / slices;
                double t1 = Math.PI * 2.0 * (j + 1) / slices;
                addSphereVert(mat, vc, r, p0, t0, cr, cg, cb, a);
                addSphereVert(mat, vc, r, p1, t0, cr, cg, cb, a);
                addSphereVert(mat, vc, r, p1, t1, cr, cg, cb, a);
                addSphereVert(mat, vc, r, p0, t1, cr, cg, cb, a);
            }
        }
    }

    private static void addSphereVert(Matrix4f mat, VertexConsumer vc, float r, double phi, double theta,
                                      int cr, int cg, int cb, int a) {
        float x = (float) (Math.sin(phi) * Math.cos(theta)) * r;
        float y = (float) Math.cos(phi) * r;
        float z = (float) (Math.sin(phi) * Math.sin(theta)) * r;
        vc.addVertex(mat, x, y, z).setColor(cr, cg, cb, a).setUv(0.5f, 0.5f).setLight(LightTexture.FULL_BRIGHT);
    }

    private static void drawTailCone(PoseStack pose, VertexConsumer vc, float r, float len,
                                     int cr, int cg, int cb, int a) {
        Matrix4f mat = pose.last().pose();
        int segs = 12;
        for (int i = 0; i < segs; i++) {
            float a0 = (float) (i * Math.PI * 2.0 / segs);
            float a1 = (float) ((i + 1) * Math.PI * 2.0 / segs);
            float x0 = Mth.cos(a0) * r, y0 = Mth.sin(a0) * r;
            float x1 = Mth.cos(a1) * r, y1 = Mth.sin(a1) * r;
            vc.addVertex(mat, x0, y0, 0f).setColor(cr, cg, cb, a).setUv(0f, 0f).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, x1, y1, 0f).setColor(cr, cg, cb, a).setUv(1f, 0f).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, x1 * 0.08f, y1 * 0.08f, -len).setColor(cr, cg, cb, 0).setUv(1f, 1f).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, x0 * 0.08f, y0 * 0.08f, -len).setColor(cr, cg, cb, 0).setUv(0f, 1f).setLight(LightTexture.FULL_BRIGHT);
        }
    }

    private static void addQuad(Matrix4f mat, VertexConsumer vc,
                                float x0, float y0, float z0,
                                float x1, float y1, float z1,
                                float x2, float y2, float z2,
                                float x3, float y3, float z3,
                                int cr, int cg, int cb, int a) {
        vc.addVertex(mat, x0, y0, z0).setColor(cr, cg, cb, a).setUv(0f, 0f).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(mat, x1, y1, z1).setColor(cr, cg, cb, a).setUv(1f, 0f).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(mat, x2, y2, z2).setColor(cr, cg, cb, a).setUv(1f, 1f).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(mat, x3, y3, z3).setColor(cr, cg, cb, a).setUv(0f, 1f).setLight(LightTexture.FULL_BRIGHT);
    }

    @Override
    public ResourceLocation getTextureLocation(UltraProjectileEntity entity) {
        return CORE_TEX;
    }
}
