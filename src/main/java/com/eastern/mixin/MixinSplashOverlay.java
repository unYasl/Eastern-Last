package com.eastern.mixin;

import com.eastern.util.IMinecraft;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Overlay;
import net.minecraft.client.gui.screen.SplashOverlay;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SplashOverlay.class)
public abstract class MixinSplashOverlay implements IMinecraft {

    @Shadow @Final
    private MinecraftClient client;

    @Shadow
    private float progress;

    /**
     * Redirect all drawTexture calls that use the MOJANG_LOGO pipeline,
     * making them no-op so the Mojang logo doesn't render.
     */
    @Redirect(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/DrawContext;drawTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIFFIIIIIII)V"))
    private void redirectLogo(DrawContext context, RenderPipeline pipeline, Identifier texture, int x, int y, float u, float v, int width, int height, int textureWidth, int textureHeight, int uWidth, int vHeight, int color) {
        // Only suppress the MOJANG_LOGO draws; let other potential drawTexture calls pass through
        if (pipeline == RenderPipelines.MOJANG_LOGO) {
            return; // Don't draw the Mojang logo
        }
        context.drawTexture(pipeline, texture, x, y, u, v, width, height, textureWidth, textureHeight, uWidth, vHeight, color);
    }

    /**
     * After all rendering in SplashOverlay.render is done,
     * draw the "Starting Eastern" text in the center of the screen.
     */
    @Inject(method = "render", at = @At("RETURN"))
    private void onRenderEnd(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();

        String text = "Starting Eastern";

        int textWidth = client.textRenderer.getWidth(text);
        int textX = (width - textWidth) / 2;
        int textY = (int) (height * 0.45);

        // Draw text with a shadow effect for visibility
        context.drawText(client.textRenderer, text, textX, textY, 0xFFFFFFFF, true);
    }
}
