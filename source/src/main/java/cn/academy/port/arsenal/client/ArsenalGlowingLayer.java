package cn.academy.port.arsenal.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Safe GeckoLib 4.7 AutoGlowing layer for Arsenal-999:
 * Only renders the _glowmask emissive pass when a matching *_glowmask.png resource actually exists.
 * Prevents zero-emissive mundane/meme items (plastic_chair, frying_pan, stealth_box, etc.) from
 * triggering empty glowmask exceptions or unloadable zero-texture blackouts on Apple Metal/OpenGL.
 */
public final class ArsenalGlowingLayer<T extends GeoAnimatable> extends AutoGlowingGeoLayer<T> {
    private static final Map<ResourceLocation, Boolean> GLOWMASK_PRESENT = new ConcurrentHashMap<>();

    public ArsenalGlowingLayer(GeoRenderer<T> renderer) {
        super(renderer);
    }

    public static void clearCache() {
        GLOWMASK_PRESENT.clear();
    }

    private static boolean hasGlowmask(ResourceLocation baseTexture) {
        return GLOWMASK_PRESENT.computeIfAbsent(baseTexture, tex -> {
            String path = tex.getPath();
            String glowPath = path.endsWith(".png")
                    ? path.substring(0, path.length() - 4) + "_glowmask.png"
                    : path + "_glowmask.png";
            ResourceLocation glowLoc = ResourceLocation.fromNamespaceAndPath(tex.getNamespace(), glowPath);
            Minecraft mc = Minecraft.getInstance();
            return mc != null && mc.getResourceManager().getResource(glowLoc).isPresent();
        });
    }

    @Override
    public void render(PoseStack poseStack, T animatable, BakedGeoModel bakedModel, RenderType renderType,
                       MultiBufferSource bufferSource, VertexConsumer buffer, float partialTick,
                       int packedLight, int packedOverlay) {
        ResourceLocation baseTex = getTextureResource(animatable);
        if (baseTex == null || !hasGlowmask(baseTex)) {
            return;
        }
        super.render(poseStack, animatable, bakedModel, renderType, bufferSource, buffer,
                partialTick, packedLight, packedOverlay);
    }
}
