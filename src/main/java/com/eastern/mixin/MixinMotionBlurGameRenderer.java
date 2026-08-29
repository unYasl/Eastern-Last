package com.eastern.mixin;

import com.eastern.module.impl.render.motionblur.MotionBlurManager;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;


// 每帧世界渲染完调一次运动模糊后处理（MotionBlurManager）
@Mixin(GameRenderer.class)
public class MixinMotionBlurGameRenderer {
    @Inject(method = "renderWorld(Lnet/minecraft/client/render/RenderTickCounter;)V", at = @At("TAIL"))
    private void afterRenderWorld(RenderTickCounter tickCounter, CallbackInfo ci) {
        MotionBlurManager.applyTemporalBlur();
        MotionBlurManager.clearFrameAllocator();
    }
}
