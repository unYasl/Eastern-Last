package com.eastern.mixin;

import com.eastern.module.impl.render.motionblur.MotionBlurManager;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 动态模糊：世界渲染完成后应用帧混合/累积算法并释放帧分配器
 * （移植自 PVPUtils MotionBlurGameRendererMixin）
 */
@Mixin(GameRenderer.class)
public class MixinMotionBlurGameRenderer {
    @Inject(method = "renderWorld(Lnet/minecraft/client/render/RenderTickCounter;)V", at = @At("TAIL"))
    private void afterRenderWorld(RenderTickCounter tickCounter, CallbackInfo ci) {
        MotionBlurManager.applyTemporalBlur();
        MotionBlurManager.clearFrameAllocator();
    }
}
