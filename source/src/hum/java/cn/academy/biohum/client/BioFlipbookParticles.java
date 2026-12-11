package cn.academy.biohum.client;

import cn.academy.biohum.BioHum;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * V6 4x4 animated flipbook soft-particle renderer backed by `bio_soft_particle` (with automatic Iris fallback).
 */
public final class BioFlipbookParticles {
    public enum Atlas {
        SHOCK_RING("fx_shock_ring"),
        CEL_ARC("fx_cel_arc"),
        SACRED_SIGIL("fx_sacred_sigil"),
        PLASMA_FLAME("fx_plasma_flame"),
        CRYSTAL_SHATTER("fx_crystal_shatter"),
        STARDUST_GLOW("fx_stardust_glow"),
        SLASH_SWEEP("fx_slash_sweep"),
        MIST_SPLASH("fx_mist_splash");

        public final ResourceLocation texture;

        Atlas(String name) {
            this.texture = ResourceLocation.fromNamespaceAndPath(BioHum.ID, "textures/vfx/" + name + ".png");
        }
    }

    private static final Map<String, RenderType> TYPES = new ConcurrentHashMap<>();
    private static final RenderType.TransparencyStateShard ADDITIVE_ALPHA = new RenderStateShard.TransparencyStateShard(
            "biohum_flipbook_additive",
            () -> {
                RenderSystem.enableBlend();
                RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            },
            () -> {
                RenderSystem.disableBlend();
                RenderSystem.defaultBlendFunc();
            }
    );

    public static void preloadTextures() {
        var mgr = Minecraft.getInstance().getTextureManager();
        for (Atlas a : Atlas.values()) {
            mgr.getTexture(a.texture);
        }
    }

    private static RenderType renderType(Atlas atlas, boolean additive) {
        var shader = BioCosmicShaders.softParticleShader();
        if (shader == null || BioCosmicShaders.isIrisShaderPackActive()) {
            return SkillRenderType.material(atlas.texture, additive);
        }
        String key = atlas.name() + (additive ? "_add" : "_alpha");
        return TYPES.computeIfAbsent(key, ignored -> RenderType.create(
                "biohum_soft_" + key.toLowerCase(java.util.Locale.ROOT),
                DefaultVertexFormat.POSITION_TEX_COLOR,
                VertexFormat.Mode.QUADS,
                32768,
                false,
                !additive,
                RenderType.CompositeState.builder()
                        .setShaderState(new RenderStateShard.ShaderStateShard(BioCosmicShaders::softParticleShader))
                        .setTextureState(new RenderStateShard.TextureStateShard(atlas.texture, true, false))
                        .setTransparencyState(additive ? ADDITIVE_ALPHA : RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                        .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                        .setCullState(RenderStateShard.NO_CULL)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .setOutputState(RenderStateShard.PARTICLES_TARGET)
                        .createCompositeState(false)
        ));
    }

    public static void ring(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 center, Vec3 normal,
                            double radius, float frame01, int rgb, float alpha, boolean additive) {
        ring(buffers, pose, center, normal, radius, Atlas.SHOCK_RING, frame01, 0f, rgb, alpha, additive);
    }

    public static void ring(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 center, Vec3 normal,
                            double radius, Atlas atlas, float frame01, float spinRad, int rgb, float alpha, boolean additive) {
        if (radius <= 0.02 || alpha <= 0.01f) return;
        Vec3 n = normal.lengthSqr() < 1e-6 ? new Vec3(0, 1, 0) : normal.normalize();
        Vec3 u = GrandMeshKit.orthoA(n);
        Vec3 v = n.cross(u).normalize();
        if (Math.abs(spinRad) > 1e-4f) {
            float c = Mth.cos(spinRad), s = Mth.sin(spinRad);
            Vec3 ru = u.scale(c).add(v.scale(s));
            Vec3 rv = v.scale(c).subtract(u.scale(s));
            u = ru;
            v = rv;
        }
        emitQuad(buffers, pose, center, u.scale(radius), v.scale(radius), atlas, frame01, rgb, alpha, additive);
    }

    public static void billboard(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 center, Vec3 cameraPosRelOrigin,
                                 double halfSize, float rollRad, Atlas atlas, float frame01,
                                 int rgb, float alpha, boolean additive) {
        if (halfSize <= 0.01 || alpha <= 0.01f) return;
        Vec3 toCam = center.lengthSqr() > 1e-5 ? center.scale(-1).normalize() : new Vec3(0, 0, 1);
        Vec3 right = new Vec3(0, 1, 0).cross(toCam);
        if (right.lengthSqr() < 1e-5) right = new Vec3(1, 0, 0).cross(toCam);
        right = right.normalize();
        Vec3 up = toCam.cross(right).normalize();
        if (Math.abs(rollRad) > 1e-4f) {
            float c = Mth.cos(rollRad), s = Mth.sin(rollRad);
            Vec3 rr = right.scale(c).add(up.scale(s));
            Vec3 ru = up.scale(c).subtract(right.scale(s));
            right = rr;
            up = ru;
        }
        emitQuad(buffers, pose, center, right.scale(halfSize), up.scale(halfSize), atlas, frame01, rgb, alpha, additive);
    }

    public static void axialQuad(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 from, Vec3 to, double halfWidth,
                                 Atlas atlas, float frame01, int rgb, float alpha, boolean additive) {
        Vec3 delta = to.subtract(from);
        if (delta.lengthSqr() < 1e-5 || halfWidth <= 0.01 || alpha <= 0.01f) return;
        Vec3 mid = from.lerp(to, 0.5);
        Vec3 axis = delta.normalize();
        Vec3 side = axis.cross(mid);
        if (side.lengthSqr() < 1e-6) side = GrandMeshKit.orthoA(axis);
        side = side.normalize().scale(halfWidth);

        int idx = Mth.clamp((int) (Mth.clamp(frame01, 0f, 0.999f) * 16f), 0, 15);
        int col = idx % 4, row = idx / 4;
        float u0 = col * 0.25f, u1 = u0 + 0.25f;
        float v0 = row * 0.25f, v1 = v0 + 0.25f;
        int color = additive
                ? BioGrandMaterial.emissiveArgb(rgb, alpha, mid)
                : BioGrandMaterial.argb(rgb, alpha, mid);
        if ((color >>> 24) == 0) return;
        if (additive) BioPostEffects.markEmissiveActivity();

        VertexConsumer vc = buffers.getBuffer(renderType(atlas, additive));
        SkillFx.recordProceduralQuad();
        Vec3 p0 = from.subtract(side);
        Vec3 p1 = to.subtract(side);
        Vec3 p2 = to.add(side);
        Vec3 p3 = from.add(side);
        vc.addVertex(pose, (float) p0.x, (float) p0.y, (float) p0.z).setUv(u0, v0).setColor(color);
        vc.addVertex(pose, (float) p1.x, (float) p1.y, (float) p1.z).setUv(u1, v0).setColor(color);
        vc.addVertex(pose, (float) p2.x, (float) p2.y, (float) p2.z).setUv(u1, v1).setColor(color);
        vc.addVertex(pose, (float) p3.x, (float) p3.y, (float) p3.z).setUv(u0, v1).setColor(color);
    }

    private static void emitQuad(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 center, Vec3 u, Vec3 v,
                                 Atlas atlas, float frame01, int rgb, float alpha, boolean additive) {
        int idx = Mth.clamp((int) (Mth.clamp(frame01, 0f, 0.999f) * 16f), 0, 15);
        int col = idx % 4, row = idx / 4;
        float u0 = col * 0.25f, u1 = u0 + 0.25f;
        float v0 = row * 0.25f, v1 = v0 + 0.25f;

        int color = additive
                ? BioGrandMaterial.emissiveArgb(rgb, alpha, center)
                : BioGrandMaterial.argb(rgb, alpha, center);
        if ((color >>> 24) == 0) return;
        if (additive) BioPostEffects.markEmissiveActivity();

        VertexConsumer vc = buffers.getBuffer(renderType(atlas, additive));
        SkillFx.recordProceduralQuad();
        Vec3 p0 = center.subtract(u).subtract(v);
        Vec3 p1 = center.add(u).subtract(v);
        Vec3 p2 = center.add(u).add(v);
        Vec3 p3 = center.subtract(u).add(v);
        vc.addVertex(pose, (float) p0.x, (float) p0.y, (float) p0.z).setUv(u0, v0).setColor(color);
        vc.addVertex(pose, (float) p1.x, (float) p1.y, (float) p1.z).setUv(u1, v0).setColor(color);
        vc.addVertex(pose, (float) p2.x, (float) p2.y, (float) p2.z).setUv(u1, v1).setColor(color);
        vc.addVertex(pose, (float) p3.x, (float) p3.y, (float) p3.z).setUv(u0, v1).setColor(color);
    }

    public static void endBatches(MultiBufferSource.BufferSource buffers) {
        for (RenderType rt : TYPES.values()) {
            buffers.endBatch(rt);
        }
    }

    private BioFlipbookParticles() {}
}
