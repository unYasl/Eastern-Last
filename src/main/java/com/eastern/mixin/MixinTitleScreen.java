package com.eastern.mixin;

import com.eastern.gui.mainmenu.MainMenu;
import com.eastern.util.IMinecraft;
import net.minecraft.client.gui.screen.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TitleScreen.class)
public abstract class MixinTitleScreen implements IMinecraft {

    @Inject(method = "init", at = @At("HEAD"), cancellable = true)
    private void onInit(CallbackInfo ci) {
        ci.cancel();
        if (mc.currentScreen instanceof TitleScreen && !(mc.currentScreen instanceof MainMenu)) {
            mc.setScreen(new MainMenu());
        }
    }
}
