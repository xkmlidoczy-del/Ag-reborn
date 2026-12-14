package cn.academy.port.arsenal.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * Secondary translucent LabPBR 1.3 glass pass for Arsenal items, wearables, and facilities with glass domes/chambers.
 * Renders only semi-transparent glass texels (0.08 <= alpha < 0.90) via per-vertex alpha marker (0xFDFFFFFF)
 * after the opaque LabPBR metal/capsule interior has already been drawn to the depth buffer.
 */
public final class ArsenalGlassLayer<T extends GeoAnimatable> extends GeoRenderLayer<T> {
    private static final int GLASS_PASS_MARKER_ARGB = 0xFDFFFFFF;

    public ArsenalGlassLayer(GeoRenderer<T> renderer) {
        super(renderer);
    }

    @Override
    public void render(PoseStack poseStack, T animatable, BakedGeoModel bakedModel, RenderType renderType,
                       MultiBufferSource bufferSource, VertexConsumer buffer, float partialTick,
                       int packedLight, int packedOverlay) {
        if (!ArsenalPbrMaterials.isPbrActive()) {
            return;
        }
        ResourceLocation baseTex = getTextureResource(animatable);
        if (baseTex == null) {
            return;
        }
        RenderType glassRt = ArsenalPbrMaterials.entityTranslucentGlass(baseTex);
        getRenderer().reRender(
                bakedModel, poseStack, bufferSource, animatable,
                glassRt, bufferSource.getBuffer(glassRt),
                partialTick, packedLight, packedOverlay,
                GLASS_PASS_MARKER_ARGB);
    }
}
