package cn.aca.ultraman.mixin;

import cn.aca.ultraman.attachment.UltraAttachments;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 拦截变身玩家跨越星球卡门线与再入大气层时的 ReceivingLevelScreen（泥土加载界面）。
 * 由于主世界高空同心 3D 地球与深空 3D 地球在切换点实现了视场张角、自转相位、太阳方位与星海矩阵的 1:1 连续锁死，
 * 全程无需任何白屏闪光遮挡，即可达到真正的像素级零跳帧无缝升空与再入。
 */
@Mixin(Minecraft.class)
public class MinecraftScreenMixin {

    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void acaUltraman$skipReceivingLevelScreen(Screen screen, CallbackInfo ci) {
        if (screen instanceof ReceivingLevelScreen) {
            Minecraft mc = (Minecraft) (Object) this;
            if (mc.player != null && mc.player.getData(UltraAttachments.PLAYER_STATE).isTransformed()) {
                ci.cancel();
            }
        }
    }
}
