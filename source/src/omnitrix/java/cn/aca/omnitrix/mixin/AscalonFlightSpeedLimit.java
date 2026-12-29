package cn.aca.omnitrix.mixin;

import cn.aca.omnitrix.AscalonService;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Raises vanilla handleMovePlayer's squared per-tick speed cap (100.0f -> 2000.0f)
 * strictly while a player is actively flying in Ascalon Knight Armor, preventing
 * "moved too quickly!" rubberbanding on dedicated servers / LAN guests at 66.0x Mach (36.3 b/t).
 * Uses MixinExtras @ModifyExpressionValue so it chains cleanly with other speed-cap mixins (e.g. UltraFlightSpeedLimit).
 */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class AscalonFlightSpeedLimit {
    @Shadow public ServerPlayer player;

    @ModifyExpressionValue(method = "handleMovePlayer", at = @At(value = "CONSTANT", args = "floatValue=100.0F"))
    private float omnitrix$ascalonFlightSpeedCap(float original) {
        if (this.player != null && AscalonService.isArmored(this.player) && this.player.getAbilities().flying) {
            return Math.max(original, 2000.0f);
        }
        return original;
    }
}
