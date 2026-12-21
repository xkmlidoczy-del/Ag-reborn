package cn.aca.ultraman.mixin;

import com.mojang.blaze3d.platform.Window;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 仅在 `-Dacaultraman.qa=true` 后端自动录制/核验模式下启用：
 * 保持 GLFW OpenGL 离屏 FBO 正常初始化与渲染，同时强制隐藏桌面窗口且禁止抢占焦点，
 * 避免 macOS 后端录制时弹出游戏前端窗口。正常玩家启动不受任何影响。
 */
@Mixin(Window.class)
public abstract class WindowMixin {
    @Shadow
    private long window;

    @Inject(
            method = "<init>",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/neoforged/fml/loading/ImmediateWindowHandler;setupMinecraftWindow(Ljava/util/function/IntSupplier;Ljava/util/function/IntSupplier;Ljava/util/function/Supplier;Ljava/util/function/LongSupplier;)J"
            )
    )
    private void acaUltraman$hintHiddenQaWindow(CallbackInfo ci) {
        if (Boolean.getBoolean("acaultraman.qa")) {
            GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
            GLFW.glfwWindowHint(GLFW.GLFW_FOCUSED, GLFW.GLFW_FALSE);
            GLFW.glfwWindowHint(GLFW.GLFW_FOCUS_ON_SHOW, GLFW.GLFW_FALSE);
        }
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void acaUltraman$ensureHiddenQaWindow(CallbackInfo ci) {
        if (Boolean.getBoolean("acaultraman.qa") && this.window != 0L) {
            GLFW.glfwHideWindow(this.window);
        }
    }
}
