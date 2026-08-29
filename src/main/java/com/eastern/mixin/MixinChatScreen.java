package com.eastern.mixin;

import com.eastern.event.impl.ChatScreenEvent;
import com.eastern.ui.hud.HudEditOverlay;
import com.eastern.util.IMinecraft;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// 聊天屏钩子：ChatScreenEvent 渲染事件 + HudEditOverlay（HUD 编辑模式）开合都挂在这
@Mixin(ChatScreen.class)
public class MixinChatScreen implements IMinecraft {

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screen/Screen;render(Lnet/minecraft/client/gui/DrawContext;IIF)V", shift = At.Shift.AFTER))
    private void render(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        instance.getEventManager().call(new ChatScreenEvent(context, mouseX, mouseY));
    }



    @Inject(method = "init", at = @At("RETURN"))
    private void onInit(CallbackInfo ci) {
        HudEditOverlay.getInstance().startOpen();
    }

    @Inject(method = "removed", at = @At("HEAD"))
    private void onRemoved(CallbackInfo ci) {
        HudEditOverlay.getInstance().startClose();
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void onClose(CallbackInfo ci) {
        HudEditOverlay.getInstance().startClose();
    }

    @Inject(method = "mouseScrolled(DDDD)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void onScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount, CallbackInfoReturnable<Boolean> cir) {
        if (HudEditOverlay.getInstance().mouseScrolled(mouseX, mouseY, verticalAmount)) {
            cir.setReturnValue(true);
        }
    }
}
