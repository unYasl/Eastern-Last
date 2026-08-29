package com.eastern.mixin;

import com.eastern.gui.startup.StartupOverlayManager;
import net.minecraft.client.Mouse;
import net.minecraft.client.input.MouseInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// 鼠标事件钩子：启动欢迎页开着时抢走点击/滚轮，原版逻辑先靠边
@Mixin(Mouse.class)
public abstract class MixinMouse {
    @Shadow
    private double x;

    @Shadow
    private double y;

    @Inject(method = "onMouseButton", at = @At("HEAD"), cancellable = true)
    private void onMouseButton(long window, MouseInput mouseInput, int action, CallbackInfo ci) {
        if (!StartupOverlayManager.shouldCaptureInput()) {
            return;
        }

        if (mouseInput == null) {
            return;
        }

        if (StartupOverlayManager.handleMouseClick(this.x, this.y, mouseInput.button(), action)) {
            ci.cancel();
        }
    }

    @Inject(method = "onMouseScroll", at = @At("HEAD"), cancellable = true)
    private void onMouseScroll(long window, double horizontal, double vertical, CallbackInfo ci) {
        if (!StartupOverlayManager.shouldCaptureInput()) {
            return;
        }

        StartupOverlayManager.handleMouseScroll(vertical);
        ci.cancel();
    }
}
