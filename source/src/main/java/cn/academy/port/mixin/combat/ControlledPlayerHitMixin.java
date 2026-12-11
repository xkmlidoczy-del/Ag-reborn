package cn.academy.port.mixin.combat;

import cn.academy.port.api.ControlRelations;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
abstract class ControlledPlayerHitMixin {
    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
    private void academy$friendlySource(
            DamageSource source, float amount, CallbackInfoReturnable<Boolean> ci) {
        if (ControlRelations.refuses((ServerPlayer) (Object) this, source))
            ci.setReturnValue(false);
    }

    @Inject(method = "die", at = @At("HEAD"), cancellable = true)
    private void academy$guardDeath(DamageSource source, CallbackInfo ci) {
        ServerPlayer player = (ServerPlayer) (Object) this;
        if (!cn.academy.port.api.CombatErasure.committing(player, source)
                && ControlRelations.blocksWrite(player)) ci.cancel();
    }

    @Inject(method = "die", at = @At("TAIL"))
    private void academy$markCommittedDeath(DamageSource source, CallbackInfo ci) {
        cn.academy.port.highpower.RespawnSoftlockGuard.markCommittedDeath((ServerPlayer) (Object) this);
    }
}
