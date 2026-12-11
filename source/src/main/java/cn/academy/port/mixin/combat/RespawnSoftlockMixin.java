package cn.academy.port.mixin.combat;

import cn.academy.port.highpower.RespawnSoftlockGuard;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.logging.LogUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Allows PERFORM_RESPAWN when the current ServerPlayer already committed a kill packet even if health recovered later. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class RespawnSoftlockMixin {
    @Unique
    private static final Logger ACADEMY$LOGGER = LogUtils.getLogger();

    @WrapOperation(
            method = "handleClientCommand",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;getHealth()F"),
            require = 1,
            expect = 1,
            allow = 1)
    private float academy$allowCommittedDeathRespawn(ServerPlayer player, Operation<Float> original) {
        float health = original.call(player);
        if (health > 0.0F && RespawnSoftlockGuard.consumePendingDeath(player)) {
            ACADEMY$LOGGER.warn("Allowing PERFORM_RESPAWN for {} despite positive server health={} (deathTime={})",
                    player.getGameProfile().getName(), health, player.deathTime);
            return 0.0F;
        }
        return health;
    }
}
