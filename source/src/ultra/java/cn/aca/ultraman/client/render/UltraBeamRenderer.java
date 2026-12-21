package cn.aca.ultraman.client.render;

import cn.aca.ultraman.entity.UltraBeamEntity;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * V17.0 电影级 AgX HDR 五大必杀等离子流体 & 炮口聚能核球 & 扭曲分形电弧 & 多波次激波环渲染器：
 * 1. 配合奥特曼前 5 ticks 原著三段式起手导引（Kata Wind-up）：前 4.5 ticks 优先在手腕交汇处凝聚炽烈 3D 等离子炮口球，
 *    第 4.5 tick 交腕瞬间以超高速轰出全尺寸体积等离子光柱，最后 4 ticks 平滑收束消散；
 * 2. 24 边形三层同轴体积圆柱（炽白高密核 + 主流体层 + 柔化外冕层）+ 双层反旋 24Hz 分形闪电电弧；
 * 3. 3D 球面炮口聚能核（Mode 4）彻底消除圆柱起点平截断面，命中端/对波交汇处叠加狂暴球面爆核与双正交激波盘。
 */
public class UltraBeamRenderer extends EntityRenderer<UltraBeamEntity> {
    private static final ResourceLocation CORE_TEX = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "textures/entity/fx/beam_core.png");
    private static final int CYL_SIDES = 24;
    private static final int ARC_SIDES = 20;

    public UltraBeamRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    public static RenderType additiveBeam(ResourceLocation texture) {
        RenderType.CompositeState state = RenderType.CompositeState.builder()
                .setShaderState(RenderStateShard.POSITION_COLOR_TEX_LIGHTMAP_SHADER)
                .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                .setTransparencyState(RenderStateShard.ADDITIVE_TRANSPARENCY)
                .setCullState(RenderStateShard.NO_CULL)
                .setLightmapState(RenderStateShard.LIGHTMAP)
                .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                .createCompositeState(false);
        return RenderType.create("aca_ultra_additive_beam", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP,
                VertexFormat.Mode.QUADS, 256, false, true, state);
    }

    @Override
    public void render(UltraBeamEntity entity, float yaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int packedLight) {
        ShaderInstance shader = UltraShaders.ultraBeamPlasma();
        if (shader == null) return;

        if (buffers instanceof MultiBufferSource.BufferSource bs) {
            bs.endBatch();
        }

        Vec3 dir = entity.direction();
        float len = Math.max(0.6f, entity.beamLength());
        float baseRad = entity.beamRadius();
        float ageTicks = entity.tickCount + partialTick;
        float timeSec = ageTicks * 0.05f;
        int style = entity.beamStyle();

        // 与奥特曼 0..4.5 ticks 导引交腕动作精准咬合：蓄力聚球 -> 瞬时破空贯出 -> 尾段收束
        float kataBurst = Mth.clamp((ageTicks - 2.2f) / 2.8f, 0.06f, 1.0f);
        float endFade = Mth.clamp((32.0f - ageTicks) / 3.5f, 0.18f, 1.0f);
        float rad = baseRad * (0.35f + 0.65f * kataBurst) * endFade;
        float drawLen = Math.max(0.45f, len * kataBurst);

        int core = entity.coreColor();
        int outer = entity.outerColor();
        float cr = ((core >>> 16) & 0xFF) / 255.0f;
        float cg = ((core >>> 8) & 0xFF) / 255.0f;
        float cb = (core & 0xFF) / 255.0f;
        float or = ((outer >>> 16) & 0xFF) / 255.0f;
        float og = ((outer >>> 8) & 0xFF) / 255.0f;
        float ob = (outer & 0xFF) / 255.0f;

        pose.pushPose();
        double horiz = Math.sqrt(dir.x * dir.x + dir.z * dir.z);
        float yawDeg = (float) Math.toDegrees(Math.atan2(dir.x, dir.z));
        float pitchDeg = (float) Math.toDegrees(Math.atan2(-dir.y, horiz));
        pose.mulPose(Axis.YP.rotationDegrees(yawDeg));
        pose.mulPose(Axis.XP.rotationDegrees(pitchDeg));

        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO
        );
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);

        shader.safeGetUniform("BeamCoreColor").set(cr, cg, cb, 1.0f);
        shader.safeGetUniform("BeamOuterColor").set(or, og, ob, 1.0f);

        // ==================== Pass 0: 三层同轴 3D 体积等离子流体主束（主缓冲 + GL_RGBA16F 4级 HDR Bloom） ====================
        shader.safeGetUniform("BeamParams").set(timeSec, (float) style, 0.0f, drawLen);
        float innerR = (style == UltraBeamEntity.STYLE_EMERIUM_PULSE) ? rad * 0.34f : rad * 0.46f;
        float outerR = (style == UltraBeamEntity.STYLE_PHOTON_TORRENT) ? rad * 1.18f : rad * 0.96f;
        float coronaR = outerR * 1.42f;
        UltraHdrBloomPipeline.drawDualWithShader(
                UltraShaders::ultraBeamPlasma, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL, 1.55f,
                fluidBuf -> {
                    buildPlasmaCylinder(pose, fluidBuf, innerR, drawLen, CYL_SIDES, 0.0f, 255);
                    buildPlasmaCylinder(pose, fluidBuf, outerR, drawLen, CYL_SIDES, 0.25f, 238);
                    buildPlasmaCylinder(pose, fluidBuf, coronaR, drawLen, CYL_SIDES, 0.50f, 118);
                }
        );

        // ==================== Pass 1: 360° 螺旋缠绕 24Hz 跃迁分形闪电电弧壳 ====================
        shader.safeGetUniform("BeamParams").set(timeSec, (float) style, 1.0f, drawLen);
        UltraHdrBloomPipeline.drawDualWithShader(
                UltraShaders::ultraBeamPlasma, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL, 1.45f,
                arcBuf -> {
                    buildPlasmaCylinder(pose, arcBuf, outerR * 1.46f, drawLen, ARC_SIDES, 0.0f, 248);
                    buildPlasmaCylinder(pose, arcBuf, outerR * 1.92f, drawLen, ARC_SIDES, 0.37f, 200);
                }
        );

        // ==================== Pass 2: 十字手刀交汇处 3D 球面聚能核球 + 命中端熔岩爆核球 (Mode 4) ====================
        shader.safeGetUniform("BeamParams").set(timeSec, (float) style, 4.0f, drawLen);
        float muzzlePulse = 0.90f + 0.14f * Mth.sin(ageTicks * 1.85f);
        float muzzleR = baseRad * (ageTicks < 5.0f ? 1.55f : 1.25f) * muzzlePulse * endFade;
        float impactSphereR = rad * (entity.isClashing() ? 2.25f : 1.35f) * muzzlePulse;
        UltraHdrBloomPipeline.drawDualWithShader(
                UltraShaders::ultraBeamPlasma, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL, 1.75f,
                orbBuf -> {
                    buildPlasmaSphere(pose, orbBuf, 0.05f, muzzleR, 16, 12, 248);
                    if (kataBurst > 0.45f) {
                        buildPlasmaSphere(pose, orbBuf, drawLen, impactSphereR, 14, 10, 235);
                    }
                }
        );

        // ==================== Pass 3: 手刀起手多波次扩散能量环 + 命中/对波激波盘 (Mode 2) ====================
        shader.safeGetUniform("BeamParams").set(timeSec, (float) style, 2.0f, drawLen);
        float endScale = entity.isClashing() ? 3.45f : 2.05f;
        float endPulse = 0.88f + 0.18f * Mth.sin(ageTicks * 1.7f);
        float impactR = rad * endScale * endPulse;
        UltraHdrBloomPipeline.drawDualWithShader(
                UltraShaders::ultraBeamPlasma, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL, 1.40f,
                ringBuf -> {
                    if (ageTicks < 12.5f) {
                        float p0 = ageTicks / 12.5f;
                        float burstRad = baseRad * (1.0f + 5.4f * (1.0f - (1.0f - p0) * (1.0f - p0)));
                        int burstAlpha = (int) (255.0f * (1.0f - p0));
                        addPerpendicularDisc(pose, ringBuf, 0.08f + p0 * 0.55f, burstRad, ageTicks * 14f, burstAlpha);
                    }
                    for (int i = 0; i < 5; i++) {
                        float phase = (timeSec * 2.35f + i * 0.20f) % 1.0f;
                        float ringZ = 0.06f + phase * Math.min(3.2f, drawLen * 0.50f);
                        float ringRad = rad * (0.62f + phase * 3.05f);
                        int ringAlpha = (int) (Mth.sin(phase * (float) Math.PI) * 240.0f);
                        float spinDeg = (i % 2 == 0 ? 1f : -1f) * (ageTicks * 16f + i * 45f);
                        addPerpendicularDisc(pose, ringBuf, ringZ, ringRad, spinDeg, ringAlpha);
                    }
                    addPerpendicularDisc(pose, ringBuf, drawLen, impactR, ageTicks * 20f, 245);
                    pose.pushPose();
                    pose.translate(0f, 0f, drawLen);
                    pose.mulPose(Axis.XP.rotationDegrees(62f));
                    pose.mulPose(Axis.YP.rotationDegrees(ageTicks * 16f));
                    addPerpendicularDisc(pose, ringBuf, 0.0f, impactR * 0.94f, -ageTicks * 24f, 215);
                    pose.popPose();
                }
        );

        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        pose.popPose();
    }

    private static void buildPlasmaSphere(
            PoseStack pose, BufferBuilder buf, float zCenter, float radius, int slices, int stacks, int alpha
    ) {
        PoseStack.Pose last = pose.last();
        Matrix4f mat = last.pose();
        for (int i = 0; i < stacks; i++) {
            float v0 = (float) i / stacks;
            float v1 = (float) (i + 1) / stacks;
            double p0 = Math.PI * v0;
            double p1 = Math.PI * v1;
            for (int j = 0; j < slices; j++) {
                float u0 = (float) j / slices;
                float u1 = (float) (j + 1) / slices;
                double t0 = Math.PI * 2.0 * u0;
                double t1 = Math.PI * 2.0 * u1;
                addSphereVert(last, mat, buf, zCenter, radius, p0, t0, u0, v0, alpha);
                addSphereVert(last, mat, buf, zCenter, radius, p1, t0, u0, v1, alpha);
                addSphereVert(last, mat, buf, zCenter, radius, p1, t1, u1, v1, alpha);
                addSphereVert(last, mat, buf, zCenter, radius, p0, t1, u1, v0, alpha);
            }
        }
    }

    private static void addSphereVert(
            PoseStack.Pose last, Matrix4f mat, BufferBuilder buf, float zCenter, float r,
            double phi, double theta, float u, float v, int alpha
    ) {
        float nx = (float) (Math.sin(phi) * Math.cos(theta));
        float ny = (float) Math.cos(phi);
        float nz = (float) (Math.sin(phi) * Math.sin(theta));
        Vector3f vn = new Vector3f(nx, ny, nz).mul(last.normal());
        buf.addVertex(mat, nx * r, ny * r, zCenter + nz * r)
                .setUv(u, v)
                .setColor(255, 255, 255, alpha)
                .setNormal(vn.x, vn.y, vn.z);
    }

    private static void buildPlasmaCylinder(
            PoseStack pose, BufferBuilder buf, float radius, float length,
            int sides, float angleOffset, int alpha
    ) {
        PoseStack.Pose last = pose.last();
        Matrix4f mat = last.pose();
        int segsZ = Math.max(2, Math.min(30, (int) Math.ceil(length / 2.0f)));
        float dz = length / segsZ;

        for (int s = 0; s < sides; s++) {
            float v0 = (float) s / sides;
            float v1 = (float) (s + 1) / sides;
            float a0 = (v0 + angleOffset) * ((float) Math.PI * 2.0f);
            float a1 = (v1 + angleOffset) * ((float) Math.PI * 2.0f);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);

            Vector3f n0 = new Vector3f(c0, s0, 0f).mul(last.normal());
            Vector3f n1 = new Vector3f(c1, s1, 0f).mul(last.normal());
            float x0 = c0 * radius, y0 = s0 * radius;
            float x1 = c1 * radius, y1 = s1 * radius;

            for (int iz = 0; iz < segsZ; iz++) {
                float z0 = iz * dz;
                float z1 = z0 + dz;
                buf.addVertex(mat, x0, y0, z0).setUv(z0, v0).setColor(255, 255, 255, alpha).setNormal(n0.x, n0.y, n0.z);
                buf.addVertex(mat, x1, y1, z0).setUv(z0, v1).setColor(255, 255, 255, alpha).setNormal(n1.x, n1.y, n1.z);
                buf.addVertex(mat, x1, y1, z1).setUv(z1, v1).setColor(255, 255, 255, alpha).setNormal(n1.x, n1.y, n1.z);
                buf.addVertex(mat, x0, y0, z1).setUv(z1, v0).setColor(255, 255, 255, alpha).setNormal(n0.x, n0.y, n0.z);
            }
        }
    }

    private static void addPerpendicularDisc(
            PoseStack pose, BufferBuilder buf, float zOffset, float radius, float spinDeg, int alpha
    ) {
        if (alpha <= 4) return;
        pose.pushPose();
        pose.translate(0f, 0f, zOffset);
        if (spinDeg != 0f) {
            pose.mulPose(Axis.ZP.rotationDegrees(spinDeg));
        }
        PoseStack.Pose last = pose.last();
        Matrix4f mat = last.pose();
        Vector3f n = new Vector3f(0f, 0f, 1f).mul(last.normal());

        buf.addVertex(mat, -radius, -radius, 0f).setUv(0f, 0f).setColor(255, 255, 255, alpha).setNormal(n.x, n.y, n.z);
        buf.addVertex(mat,  radius, -radius, 0f).setUv(1f, 0f).setColor(255, 255, 255, alpha).setNormal(n.x, n.y, n.z);
        buf.addVertex(mat,  radius,  radius, 0f).setUv(1f, 1f).setColor(255, 255, 255, alpha).setNormal(n.x, n.y, n.z);
        buf.addVertex(mat, -radius,  radius, 0f).setUv(0f, 1f).setColor(255, 255, 255, alpha).setNormal(n.x, n.y, n.z);
        pose.popPose();
    }

    private static void drawMeshIfPresent(BufferBuilder buf) {
        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }

    @Override
    public ResourceLocation getTextureLocation(UltraBeamEntity entity) {
        return CORE_TEX;
    }
}
