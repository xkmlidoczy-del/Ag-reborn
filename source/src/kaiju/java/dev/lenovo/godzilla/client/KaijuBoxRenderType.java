package dev.lenovo.godzilla.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Batch-safe PBR-Lite RenderType for GeckoLib box-model kaiju.
 * Supports analytic 3D Capsule / Line-Segment bounce illumination during active beams, slashes, and pulse domes!
 */
public final class KaijuBoxRenderType extends RenderType {
    private static final Map<String, RenderType> CACHE = new ConcurrentHashMap<>();
    private static final Map<String, float[]> LOCAL_LIGHTS = new ConcurrentHashMap<>();

    private static final ShaderStateShard KAIJU_BOX_PBR_SHADER = new ShaderStateShard(() -> {
        ShaderInstance shader = KaijuShaders.kaijuBoxPbr();
        return shader != null ? shader : GameRenderer.getRendertypeEntityCutoutNoCullShader();
    });

    private KaijuBoxRenderType(String name, VertexFormat format, VertexFormat.Mode mode,
                               int bufferSize, boolean affectsCrumbling, boolean sortOnUpload,
                               Runnable setupState, Runnable clearState) {
        super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setupState, clearState);
    }

    public static RenderType of(String speciesId, ResourceLocation texture) {
        if (KaijuShaders.kaijuBoxPbr() == null || KaijuPostProcessor.isSoftwareGl()) {
            return RenderType.entityCutoutNoCull(texture);
        }
        String key = speciesId + "|" + texture;
        return CACHE.computeIfAbsent(key, ignored -> createFor(speciesId, texture));
    }

    public static void updateLocalLight(String speciesId, PoseStack poseStack,
                                        float localYOffset, float localZOffset, float radius) {
        if (speciesId == null) {
            return;
        }
        KaijuMaterialProfile.Material mat = KaijuMaterialProfile.of(speciesId);
        updateLocalCapsuleLight(speciesId, poseStack,
                0.0F, localYOffset, localZOffset,
                0.0F, localYOffset, localZOffset,
                radius, mat.energyRgb(), 1.65F, false);
    }

    public static void updateLocalCapsuleLight(String speciesId, PoseStack poseStack,
                                               float x0, float y0, float z0,
                                               float x1, float y1, float z1,
                                               float radius, int rgb, float intensity, boolean isCapsule) {
        if (speciesId == null) {
            return;
        }
        Matrix4f mv = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(poseStack.last().pose());
        Vector3f startView = new Vector3f(x0, y0, z0);
        Vector3f endView = new Vector3f(x1, y1, z1);
        mv.transformPosition(startView);
        mv.transformPosition(endView);
        float r = ((rgb >> 16) & 0xFF) / 255.0F;
        float g = ((rgb >> 8) & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;
        LOCAL_LIGHTS.put(speciesId, new float[]{
                startView.x, startView.y, startView.z, Math.max(4.0F, radius),
                r, g, b, intensity,
                endView.x, endView.y, endView.z, isCapsule ? 1.0F : 0.0F
        });
    }

    public static void clearLocalLight(String speciesId) {
        if (speciesId != null) {
            LOCAL_LIGHTS.remove(speciesId);
        }
    }

    private static RenderType createFor(String speciesId, ResourceLocation texture) {
        CompositeState state = CompositeState.builder()
                .setShaderState(KAIJU_BOX_PBR_SHADER)
                .setTextureState(new TextureStateShard(texture, false, false))
                .setTransparencyState(NO_TRANSPARENCY)
                .setCullState(NO_CULL)
                .setLightmapState(LIGHTMAP)
                .setOverlayState(OVERLAY)
                .setTexturingState(new TexturingStateShard(
                        "kaiju_box_pbr_uniforms_" + speciesId,
                        () -> applyUniforms(speciesId),
                        () -> {}))
                .createCompositeState(true);
        return RenderType.create(
                "kaiju_box_pbr_" + speciesId,
                DefaultVertexFormat.NEW_ENTITY,
                VertexFormat.Mode.QUADS,
                256,
                true,
                false,
                state);
    }

    private static void applyUniforms(String speciesId) {
        ShaderInstance shader = KaijuShaders.kaijuBoxPbr();
        if (shader == null) {
            return;
        }
        KaijuMaterialProfile.Material mat = KaijuMaterialProfile.of(speciesId);
        var uMat = shader.getUniform("uMaterial");
        if (uMat != null) {
            uMat.set(mat.roughness(), mat.metallic(), mat.subsurface(), mat.rimStrength());
        }
        var uRim = shader.getUniform("uRimColor");
        if (uRim != null) {
            float rr = ((mat.rimRgb() >> 16) & 0xFF) / 255.0F;
            float rg = ((mat.rimRgb() >> 8) & 0xFF) / 255.0F;
            float rb = (mat.rimRgb() & 0xFF) / 255.0F;
            uRim.set(rr, rg, rb, 1.0F);
        }
        float[] local = LOCAL_LIGHTS.get(speciesId);
        var uPos = shader.getUniform("uLocalLightPosRad");
        var uEnd = shader.getUniform("uLocalLightEnd");
        var uCol = shader.getUniform("uLocalLightCol");
        if (local != null && local.length >= 12) {
            if (uPos != null) uPos.set(local[0], local[1], local[2], local[3]);
            if (uCol != null) uCol.set(local[4], local[5], local[6], local[7]);
            if (uEnd != null) uEnd.set(local[8], local[9], local[10], local[11]);
        } else {
            if (uPos != null) uPos.set(0.0F, 0.0F, 0.0F, 1.0F);
            if (uCol != null) uCol.set(0.0F, 0.0F, 0.0F, 0.0F);
            if (uEnd != null) uEnd.set(0.0F, 0.0F, 0.0F, 0.0F);
        }
    }
}
