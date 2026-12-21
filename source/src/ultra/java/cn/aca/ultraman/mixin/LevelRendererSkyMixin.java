package cn.aca.ultraman.mixin;

import cn.aca.ultraman.attachment.UltraAttachments;
import cn.aca.ultraman.client.render.CosmicSkyRenderer;
import cn.aca.ultraman.world.CosmicTransitionMath;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.level.Level;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 在主世界（Overworld）飞升越过 Y > 135 时平滑接管原版顶天球与太阳/星空渲染，
 * 按物理大气标高指数衰减天顶瑞利蓝光并渐显 4500 颗球面恒星、银河尘埃带与主恒星日冕。
 */
@Mixin(LevelRenderer.class)
public class LevelRendererSkyMixin {

    @Inject(method = "renderSky", at = @At("HEAD"), cancellable = true)
    private void acaUltraman$renderSeamlessOverworldToSpaceSky(
            Matrix4f modelViewMatrix,
            Matrix4f projectionMatrix,
            float partialTick,
            Camera camera,
            boolean isFoggy,
            Runnable setupFog,
            CallbackInfo ci
    ) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || !level.dimension().equals(Level.OVERWORLD)) {
            return;
        }
        if (mc.player == null || !mc.player.getData(UltraAttachments.PLAYER_STATE).isTransformed()) {
            return;
        }
        if (camera.getPosition().y <= CosmicTransitionMath.ATMO_TAKEOVER_Y) {
            return;
        }
        setupFog.run();
        if (!isFoggy) {
            CosmicSkyRenderer.renderCosmicSky(level, partialTick, modelViewMatrix, projectionMatrix, camera, setupFog);
        }
        ci.cancel();
    }
}
