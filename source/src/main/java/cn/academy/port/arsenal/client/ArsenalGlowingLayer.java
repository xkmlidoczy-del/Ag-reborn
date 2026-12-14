package cn.academy.port.arsenal.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Flicker-free GeckoLib 4.7 AutoGlowing layer for Arsenal-999:
 * - Only renders the _glowmask emissive pass when a matching *_glowmask.png resource actually exists.
 * - Uses {@link ArsenalPbrMaterials#emissiveGlow} with VIEW_OFFSET_Z_LAYERING so multi-pass emissive trims
 *   never Z-fight against custom PBR vertex transforms.
 */
public final class ArsenalGlowingLayer<T extends GeoAnimatable> extends AutoGlowingGeoLayer<T> {
    private static final Map<ResourceLocation, Optional<ResourceLocation>> GLOWMASK_LOC = new ConcurrentHashMap<>();

    public ArsenalGlowingLayer(GeoRenderer<T> renderer) {
        super(renderer);
    }

    public static void clearCache() {
        GLOWMASK_LOC.clear();
    }

    private static ResourceLocation resolveGlowmask(ResourceLocation baseTexture) {
        return GLOWMASK_LOC.computeIfAbsent(baseTexture, tex -> {
            String path = tex.getPath();
            String glowPath = path.endsWith(".png")
                    ? path.substring(0, path.length() - 4) + "_glowmask.png"
                    : path + "_glowmask.png";
            ResourceLocation glowLoc = ResourceLocation.fromNamespaceAndPath(tex.getNamespace(), glowPath);
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.getResourceManager().getResource(glowLoc).isPresent()) {
                return Optional.of(glowLoc);
            }
            return Optional.empty();
        }).orElse(null);
    }

    private static int breathingColor(ResourceLocation baseTex, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        float time = 0.0f;
        if (mc != null && mc.level != null) {
            time = (float) ((mc.level.getGameTime() % 24000L) + partialTick) * 0.08f;
        }
        float phase = (baseTex.hashCode() & 0xFF) * 0.025f;
        float pulse = 0.84f + 0.16f * Mth.sin(time + phase);
        int c = Mth.clamp(Math.round(pulse * 255.0f), 190, 255);
        return (0xFF << 24) | (c << 16) | (c << 8) | c;
    }

    @Override
    public void render(PoseStack poseStack, T animatable, BakedGeoModel bakedModel, RenderType renderType,
                       MultiBufferSource bufferSource, VertexConsumer buffer, float partialTick,
                       int packedLight, int packedOverlay) {
        ResourceLocation baseTex = getTextureResource(animatable);
        if (baseTex == null) {
            return;
        }
        ResourceLocation glowTex = resolveGlowmask(baseTex);
        if (glowTex == null) {
            return;
        }
        RenderType glowRenderType = ArsenalPbrMaterials.emissiveGlow(glowTex);
        if (glowRenderType == null) {
            return;
        }
        int pulseArgb = breathingColor(baseTex, partialTick);
        getRenderer().reRender(
                bakedModel, poseStack, bufferSource, animatable,
                glowRenderType, bufferSource.getBuffer(glowRenderType),
                partialTick, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                pulseArgb);
    }
}
