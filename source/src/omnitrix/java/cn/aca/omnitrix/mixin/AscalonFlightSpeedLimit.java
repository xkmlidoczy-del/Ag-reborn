package cn.aca.omnitrix.mixin;

import cn.aca.omnitrix.AscalonService;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * Raises vanilla handleMovePlayer's squared per-tick speed cap (100.0f -> 2000.0f)
 * strictly while a player is actively flying in Ascalon Knight Armor, preventing
 * "moved too quickly!" rubberbanding on dedicated servers / LAN guests at 66.0x Mach (36.3 b/t).
 */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class AscalonFlightSpeedLimit {
    @Shadow public ServerPlayer player;

    @ModifyConstant(method = "handleMovePlayer", constant = @Constant(floatValue = 100.0f))
    private float omnitrix$ascalonFlightSpeedCap(float original) {
        if (this.player != null && AscalonService.isArmored(this.player) && this.player.getAbilities().flying) {
            return 2000.0f;
        }
        return original;
    }
}
