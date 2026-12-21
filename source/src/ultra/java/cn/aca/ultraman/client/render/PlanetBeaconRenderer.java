package cn.aca.ultraman.client.render;

import cn.aca.ultraman.entity.PlanetBeaconEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

/**
 * 深空五大巨型星球现已全部升级由 {@link CosmicSkyRenderer} 在相机相对远视距空间以 64×48 4层 Core Shader 统一渲染，
 * 彻底摆脱实体视距裁剪与双面加法过曝；此处保留轻量级空渲染器以兼容服务端信标实体注册。
 */
public class PlanetBeaconRenderer extends EntityRenderer<PlanetBeaconEntity> {
    public PlanetBeaconRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(PlanetBeaconEntity entity, float yaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int packedLight) {
        // 交由 CosmicSkyRenderer 无视距裁剪渲染
    }

    @Override
    public ResourceLocation getTextureLocation(PlanetBeaconEntity entity) {
        return ResourceLocation.fromNamespaceAndPath("aca_ultraman", "textures/planet/" + entity.planetId() + ".png");
    }
}
