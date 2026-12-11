package cn.academy.biohum.client;

import cn.academy.biohum.BioHum;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.IOException;
import java.lang.reflect.Method;
import java.util.function.Consumer;
import com.mojang.logging.LogUtils;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

/**
 * Four native GLSL 150 core shaders for rc9 Cosmic & Tiered 3D VFX, with automatic Iris shaderpack
 * compatibility detection and high-subdivision faceted fallback:
 *
 * 1. cosmic_abyss_portal      : Ray-marched FBM deep-space nebula + 3-layer parallax starfield + accretion redshift ring
 * 2. gravitational_refraction : Fresnel RGB chromatic dispersion + 3D animated Voronoi phase-glass fractures & shatter
 * 3. volumetric_plasma_flow   : Dual-frequency scrolling anisotropic turbulent plasma core-to-corona ionization
 * 4. celestial_gold_relief    : GGX microfacet metallic gold/jade specular + procedural sacred Sanskrit/Daoist/Norse relief
 */
public final class BioCosmicShaders {
    private static ShaderInstance cosmicAbyssShader;
    private static ShaderInstance gravitationalRefractionShader;
    private static ShaderInstance volumetricPlasmaShader;
    private static ShaderInstance celestialGoldShader;
    private static ShaderInstance ridgeStrataShader;
    private static ShaderInstance softParticleShader;
    private static ShaderInstance kawaseBlurShader;
    private static ShaderInstance bloomCompositeShader;
    private static ShaderInstance cinemaGradeShader;

    private static Boolean irisPresent;
    private static Object irisApiInstance;
    private static Method irisPackInUseMethod;

    public static final RenderType COSMIC_ABYSS_PORTAL = RenderType.create(
            "biohum_cosmic_abyss_portal",
            DefaultVertexFormat.POSITION_TEX_COLOR,
            VertexFormat.Mode.TRIANGLES,
            65536,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(() -> cosmicAbyssShader))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_DEPTH_WRITE)
                    .createCompositeState(false)
    );

    public static final RenderType GRAVITATIONAL_REFRACTION = RenderType.create(
            "biohum_gravitational_refraction",
            DefaultVertexFormat.POSITION_TEX_COLOR,
            VertexFormat.Mode.TRIANGLES,
            65536,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(() -> gravitationalRefractionShader))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setOutputState(RenderStateShard.PARTICLES_TARGET)
                    .createCompositeState(false)
    );

    public static final RenderType VOLUMETRIC_PLASMA_FLOW = RenderType.create(
            "biohum_volumetric_plasma_flow",
            DefaultVertexFormat.POSITION_TEX_COLOR,
            VertexFormat.Mode.TRIANGLES,
            65536,
            false,
            false,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(() -> volumetricPlasmaShader))
                    .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setOutputState(RenderStateShard.PARTICLES_TARGET)
                    .createCompositeState(false)
    );

    public static final RenderType CELESTIAL_GOLD_RELIEF = RenderType.create(
            "biohum_celestial_gold_relief",
            DefaultVertexFormat.POSITION_TEX_COLOR,
            VertexFormat.Mode.TRIANGLES,
            65536,
            false,
            false,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(() -> celestialGoldShader))
                    .setTransparencyState(RenderStateShard.NO_TRANSPARENCY)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_DEPTH_WRITE)
                    .createCompositeState(false)
    );

    public static final RenderType CELESTIAL_GOLD_VEIL = RenderType.create(
            "biohum_celestial_gold_veil",
            DefaultVertexFormat.POSITION_TEX_COLOR,
            VertexFormat.Mode.TRIANGLES,
            65536,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(() -> celestialGoldShader))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setOutputState(RenderStateShard.PARTICLES_TARGET)
                    .createCompositeState(false)
    );

    public static void registerShaders(RegisterShadersEvent event) {
        register(event, "cosmic_abyss_portal", shader -> cosmicAbyssShader = shader);
        register(event, "gravitational_refraction", shader -> gravitationalRefractionShader = shader);
        register(event, "volumetric_plasma_flow", shader -> volumetricPlasmaShader = shader);
        register(event, "celestial_gold_relief", shader -> celestialGoldShader = shader);
        register(event, "ridge_strata", DefaultVertexFormat.POSITION_COLOR, shader -> ridgeStrataShader = shader);
        register(event, "bio_soft_particle", shader -> softParticleShader = shader);
        register(event, "bio_kawase_blur", shader -> kawaseBlurShader = shader);
        register(event, "bio_bloom_composite", shader -> bloomCompositeShader = shader);
        register(event, "bio_cinema_grade", shader -> cinemaGradeShader = shader);
    }

    static ShaderInstance refractionShader() { return gravitationalRefractionShader; }
    static ShaderInstance softParticleShader() { return softParticleShader; }
    static ShaderInstance kawaseBlurShader() { return kawaseBlurShader; }
    static ShaderInstance bloomCompositeShader() { return bloomCompositeShader; }
    static ShaderInstance cinemaGradeShader() { return cinemaGradeShader; }

    private static void register(RegisterShadersEvent event, String name, Consumer<ShaderInstance> assign) {
        register(event, name, DefaultVertexFormat.POSITION_TEX_COLOR, assign);
    }

    private static void register(RegisterShadersEvent event, String name, VertexFormat format, Consumer<ShaderInstance> assign) {
        assign.accept(null);
        try {
            var id = ResourceLocation.fromNamespaceAndPath(BioHum.ID, name);
            event.registerShader(new ShaderInstance(event.getResourceProvider(), id, format), assign);
        } catch (IOException | RuntimeException error) {
            LogUtils.getLogger().warn("Using the basic ACA material for {}", name, error);
        }
    }

    static ShaderInstance ridgeMaterial() {
        return ridgeStrataShader != null && !isIrisShaderPackActive() ? ridgeStrataShader : GameRenderer.getPositionColorShader();
    }

    static void prepareRidge(Vec3 camera, PoseStack.Pose pose) {
        if (ridgeStrataShader == null || isIrisShaderPackActive()) return;
        ridgeStrataShader.safeGetUniform("CameraOffset").set((float)(camera.x % 4096), (float)(camera.y % 4096), (float)(camera.z % 4096));
        ridgeStrataShader.safeGetUniform("ToWorldAxes").set(new org.joml.Matrix4f(pose.pose()).invert());
    }

    /** Reflectively detects whether an external Iris shaderpack is actively overriding vanilla core shaders. */
    public static boolean isIrisShaderPackActive() {
        if (irisPresent == null) {
            try {
                Class<?> apiClass = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                irisApiInstance = apiClass.getMethod("getInstance").invoke(null);
                irisPackInUseMethod = apiClass.getMethod("isShaderPackInUse");
                irisPresent = Boolean.TRUE;
            } catch (Throwable ignored) {
                irisPresent = Boolean.FALSE;
            }
        }
        if (!irisPresent) return false;
        try {
            return Boolean.TRUE.equals(irisPackInUseMethod.invoke(irisApiInstance));
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean canUseCustomShaders() {
        return cosmicAbyssShader != null
                && gravitationalRefractionShader != null
                && volumetricPlasmaShader != null
                && celestialGoldShader != null
                && !isIrisShaderPackActive();
    }

    public static void endCosmicBatches(MultiBufferSource.BufferSource buffers) {
        buffers.endBatch(CELESTIAL_GOLD_RELIEF);
        buffers.endBatch(COSMIC_ABYSS_PORTAL);
        buffers.endBatch(CELESTIAL_GOLD_VEIL);
        buffers.endBatch(GRAVITATIONAL_REFRACTION);
        buffers.endBatch(VOLUMETRIC_PLASMA_FLOW);
        BioFlipbookParticles.endBatches(buffers);
    }

    /**
     * Emits a 3D quad to the requested cosmic shader pass if custom shaders are active & Iris is off,
     * otherwise seamlessly emits analytical normal-shaded geometry to the Iris-safe fallback pass.
     */
    public static void quadCosmicPortal(MultiBufferSource buffers, PoseStack.Pose pose,
                                        Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                                        float u0, float v0, float u1, float v1,
                                        int primaryRgb, int accentRgb, float alpha) {
        if (cosmicAbyssShader != null && !isIrisShaderPackActive()) {
            BioPostEffects.markEmissiveActivity();
            var vc = buffers.getBuffer(COSMIC_ABYSS_PORTAL);
            int colA = BioGrandMaterial.argb(primaryRgb, alpha, a);
            int colC = BioGrandMaterial.argb(accentRgb, alpha, c);
            putQuadUV(vc, pose, a, b, c, d, u0, v0, u1, v1, colA, colC);
        } else {
            var sheath = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
            int colA = BioGrandMaterial.argb(primaryRgb, alpha * 0.88f, a);
            int colC = BioGrandMaterial.argb(accentRgb, alpha * 0.78f, c);
            putQuadColorOnly(sheath, pose, a, b, c, d, colA, colC);
        }
    }

    public static void quadRefraction(MultiBufferSource buffers, PoseStack.Pose pose,
                                      Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                                      float u0, float v0, float u1, float v1,
                                      int tintRgb, float alpha) {
        if (gravitationalRefractionShader != null && !isIrisShaderPackActive()) {
            var vc = buffers.getBuffer(GRAVITATIONAL_REFRACTION);
            int col = BioGrandMaterial.argb(tintRgb, alpha, a);
            putQuadUV(vc, pose, a, b, c, d, u0, v0, u1, v1, col, col);
        } else {
            var sheath = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
            int col = BioGrandMaterial.argb(tintRgb, alpha * 0.65f, a);
            putQuadColorOnly(sheath, pose, a, b, c, d, col, col);
        }
    }

    public static void quadVolumetricPlasma(MultiBufferSource buffers, PoseStack.Pose pose,
                                            Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                                            float u0, float v0, float u1, float v1,
                                            int coreRgb, int coronaRgb, float alpha) {
        if (volumetricPlasmaShader != null && !isIrisShaderPackActive() && BioGrandMaterial.glowEnabled()) {
            BioPostEffects.markEmissiveActivity();
            var vc = buffers.getBuffer(VOLUMETRIC_PLASMA_FLOW);
            int col0 = BioGrandMaterial.argb(coreRgb, alpha, a);
            int col1 = BioGrandMaterial.argb(coronaRgb, alpha, c);
            putQuadUV(vc, pose, a, b, c, d, u0, v0, u1, v1, col0, col1);
        } else {
            boolean glow = BioGrandMaterial.glowEnabled();
            var target=buffers.getBuffer(glow?BioGrandMaterial.HDR_BRIGHT_CORE:BioGrandMaterial.DARK_SHEATH);
            int col0=glow?BioGrandMaterial.emissiveArgb(coreRgb,alpha*.74f,a)
                    :BioGrandMaterial.argb(coreRgb,alpha*.64f,a);
            int col1=glow?BioGrandMaterial.emissiveArgb(coronaRgb,alpha*.49f,c)
                    :BioGrandMaterial.argb(coronaRgb,alpha*.45f,c);
            putQuadColorOnly(target, pose, a, b, c, d, col0, col1);
        }
    }

    public static void quadCelestialGold(MultiBufferSource buffers, PoseStack.Pose pose,
                                         Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                                         Vec3 normal, float u0, float v0, float u1, float v1,
                                         int metalRgb, int highlightRgb) {
        int lit = BioGrandMaterial.shadeAnalytical(normal.x, normal.y, normal.z, a, metalRgb, highlightRgb, 2.2, 1.0f);
        if (celestialGoldShader != null && !isIrisShaderPackActive()) {
            var vc = buffers.getBuffer(CELESTIAL_GOLD_RELIEF);
            putQuadUV(vc, pose, a, b, c, d, u0, v0, u1, v1, lit, lit);
        } else {
            var solid = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);
            putQuadColorOnly(solid, pose, a, b, c, d, lit, lit);
        }
    }

    static void quadCelestialGoldVeil(MultiBufferSource buffers, PoseStack.Pose pose,
                                     Vec3 a, Vec3 b, Vec3 c, Vec3 d, Vec3 normal,
                                     float u0, float v0, float u1, float v1,
                                     int metalRgb, int highlightRgb, float alpha) {
        int lit = BioGrandMaterial.shadeAnalytical(normal.x, normal.y, normal.z, a, metalRgb, highlightRgb, 1.55, alpha);
        if (celestialGoldShader != null && !isIrisShaderPackActive()) {
            var veil = buffers.getBuffer(CELESTIAL_GOLD_VEIL);
            putQuadUV(veil, pose, a, b, c, d, u0, v0, u1, v1, lit, lit);
        } else {
            var veil = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
            putQuadColorOnly(veil, pose, a, b, c, d, lit, lit);
        }
    }

    private static void putQuadUV(VertexConsumer vc, PoseStack.Pose pose,
                                  Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                                  float u0, float v0, float u1, float v1,
                                  int colAB, int colCD) {
        if(((colAB|colCD)>>>24)!=0)SkillFx.recordProceduralQuad();
        vc.addVertex(pose, (float) a.x, (float) a.y, (float) a.z).setUv(u0, v0).setColor(colAB);
        vc.addVertex(pose, (float) b.x, (float) b.y, (float) b.z).setUv(u1, v0).setColor(colAB);
        vc.addVertex(pose, (float) c.x, (float) c.y, (float) c.z).setUv(u1, v1).setColor(colCD);

        vc.addVertex(pose, (float) a.x, (float) a.y, (float) a.z).setUv(u0, v0).setColor(colAB);
        vc.addVertex(pose, (float) c.x, (float) c.y, (float) c.z).setUv(u1, v1).setColor(colCD);
        vc.addVertex(pose, (float) d.x, (float) d.y, (float) d.z).setUv(u0, v1).setColor(colCD);
    }

    private static void putQuadColorOnly(VertexConsumer vc, PoseStack.Pose pose,
                                         Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                                         int colAB, int colCD) {
        if(((colAB|colCD)>>>24)!=0)SkillFx.recordProceduralQuad();
        vc.addVertex(pose, (float) a.x, (float) a.y, (float) a.z).setColor(colAB);
        vc.addVertex(pose, (float) b.x, (float) b.y, (float) b.z).setColor(colAB);
        vc.addVertex(pose, (float) c.x, (float) c.y, (float) c.z).setColor(colCD);

        vc.addVertex(pose, (float) a.x, (float) a.y, (float) a.z).setColor(colAB);
        vc.addVertex(pose, (float) c.x, (float) c.y, (float) c.z).setColor(colCD);
        vc.addVertex(pose, (float) d.x, (float) d.y, (float) d.z).setColor(colCD);
    }

    private BioCosmicShaders() {}
}
