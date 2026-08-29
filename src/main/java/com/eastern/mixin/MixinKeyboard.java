package com.eastern.mixin;

import com.eastern.event.impl.KeyInputEvent;
import com.eastern.gui.startup.StartupOverlayManager;
import com.eastern.util.IMinecraft;
import net.minecraft.client.Keyboard;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// 键盘钩子：按键抬起时发 KeyInputEvent（模块快捷键），启动欢迎页也在这抢输入
@Mixin(Keyboard.class)
public class MixinKeyboard implements IMinecraft {

    @Inject(method = "onKey", at = @At(value = "HEAD"), cancellable = true)
    private void onKey(long window, int action, KeyInput input, CallbackInfo ci) {
        if (StartupOverlayManager.shouldCaptureInput()) {
            if (StartupOverlayManager.handleKeyInput(action, input)) {
                ci.cancel();
            }
            return;
        }

        if (action == 1) {
            KeyInputEvent event = new KeyInputEvent(input.key());
            instance.getEventManager().call(event);
        }
    }

    @Inject(method = "onChar", at = @At("HEAD"), cancellable = true)
    private void onChar(long window, CharInput input, CallbackInfo ci) {
        if (StartupOverlayManager.shouldCaptureInput()) {
            if (StartupOverlayManager.handleCharInput(input)) {
                ci.cancel();
            }
        }
    }
}
