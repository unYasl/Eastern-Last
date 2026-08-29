package com.eastern.mixin;

import com.eastern.Eastern;
import com.eastern.util.skia.SkiaRenderer;
import net.minecraft.client.util.Window;
import net.minecraft.client.util.tracy.TracyFrameCapturer;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// 窗口层钩子：每帧换缓冲时跑 Skia 渲染，窗口标题也强制改成 Eastern
@Mixin(Window.class)
public class MixinWindow {

    @Shadow
    @Final
    private long handle;

    @Inject(method = "swapBuffers", at = @At("HEAD"))
    private void onSwapBuffers(TracyFrameCapturer capturer, CallbackInfo ci) {
        Eastern.onRenderSkia();
    }

    @Inject(method = "onFramebufferSizeChanged", at = @At("RETURN"))
    private void onFramebufferSizeChanged(long window, int width, int height, CallbackInfo ci) {
        SkiaRenderer.updateSize(width, height);
    }

    @Inject(method = "setTitle", at = @At("HEAD"), cancellable = true)
    private void onSetTitle(String title, CallbackInfo ci) {
        GLFW.glfwSetWindowTitle(this.handle, "Eastern " + Eastern.version);
        ci.cancel();
    }
}
