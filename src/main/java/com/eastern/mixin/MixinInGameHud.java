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

    /**
     * Nitro Scoreboard widget：取消原生侧边栏渲染（ScoreboardRenderEvent.cancel 等价），
     * 把 objective 转交给 ScoreboardModule（Nitro onRenderScoreboard setObjective 语义）
     */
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