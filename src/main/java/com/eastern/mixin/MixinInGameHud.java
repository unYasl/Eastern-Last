package com.eastern.mixin;

import com.eastern.event.impl.Render2DEvent;
import com.eastern.module.impl.render.HUD;
import com.eastern.util.IMinecraft;
import com.eastern.util.misc.TimerUtil;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InGameHud.class)
public abstract class MixinInGameHud implements IMinecraft {

    @Unique
    private final GuiRenderState cachedHudState = new GuiRenderState();

    @Unique
    private final TimerUtil timer = new TimerUtil();

    // 先画到缓存的 GuiRenderState 里按 HudFps 节流，再整帧合回屏幕，别每帧全量重画
    @Inject(method = "render", at = @At(value = "HEAD"))
    private void render(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
        if (mc.player == null || mc.world == null) return;

        if (timer.hasTimeElapsed(1000L / instance.getModuleManager().getModule(HUD.class).getHudFps().getValue())) {
            timer.reset();
            cachedHudState.clear();
            DrawContext cacheContext = new DrawContext(mc, cachedHudState, mc.getWindow().getScaledWidth(), mc.getWindow().getScaledHeight());
            instance.getEventManager().call(new Render2DEvent(cacheContext, tickCounter.getTickProgress(false)));
        }

        cachedHudState.forEachSimpleElement(context.state::addSimpleElement, GuiRenderState.LayerFilter.ALL);
    }


    // ThunderHack 风格 Hotbar：模块启用时取消原版 hotbar 渲染
    @Inject(method = "renderHotbar(Lnet/minecraft/client/gui/DrawContext;Lnet/minecraft/client/render/RenderTickCounter;)V",
            at = @At("HEAD"), cancellable = true)
    private void onRenderHotbar(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
        try {
            com.eastern.module.impl.hud.HotbarModule module =
                    instance.getModuleManager().getModule(com.eastern.module.impl.hud.HotbarModule.class);
            if (module != null && module.isEnabled()) {
                ci.cancel();
            }
        } catch (Throwable ignored) {
        }
    }

    @Inject(method = "renderScoreboardSidebar(Lnet/minecraft/client/gui/DrawContext;Lnet/minecraft/scoreboard/ScoreboardObjective;)V",
            at = @At("HEAD"), cancellable = true)
    private void onRenderScoreboardSidebar(DrawContext context,
                                           net.minecraft.scoreboard.ScoreboardObjective objective,
                                           CallbackInfo ci) {
        try {
            com.eastern.module.impl.hud.ScoreboardModule.receiveObjective(objective);
            com.eastern.module.impl.hud.ScoreboardModule module =
                    instance.getModuleManager().getModule(com.eastern.module.impl.hud.ScoreboardModule.class);
            if (module != null && module.isEnabled()) {
                ci.cancel();
            }
        } catch (Throwable ignored) {
        }
    }
}