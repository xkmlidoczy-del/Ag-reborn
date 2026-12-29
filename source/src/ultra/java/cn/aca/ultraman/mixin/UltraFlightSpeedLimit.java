package cn.aca.ultraman.mixin;

import cn.aca.ultraman.attachment.UltraAttachments;
import cn.aca.ultraman.world.UltraDimensions;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Raises vanilla handleMovePlayer's squared per-tick speed cap (100.0f -> 12000.0f)
 * strictly while a player is flying inside a Red Sphere in deep space, preventing
 * "moved too quickly!" rubberbanding up to G4 (95.0 b/t = 1900 m/s; sqrt(12000) ≈ 109.5 b/t).
 * Uses MixinExtras @ModifyExpressionValue so it chains cleanly with other speed-cap mixins (e.g. AscalonFlightSpeedLimit).
 */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class UltraFlightSpeedLimit {
    @Shadow public ServerPlayer player;

    @ModifyExpressionValue(method = "handleMovePlayer", at = @At(value = "CONSTANT", args = "floatValue=100.0F"))
    private float aca_ultraman$deepSpaceRedSphereSpeedCap(float original) {
        if (this.player != null
                && this.player.level().dimension().equals(UltraDimensions.DEEP_SPACE)
                && this.player.hasData(UltraAttachments.PLAYER_STATE)
                && this.player.getData(UltraAttachments.PLAYER_STATE).travelSphere()) {
            return Math.max(original, 12000.0f);
        }
        return original;
    }
}
