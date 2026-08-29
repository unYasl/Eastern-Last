package com.eastern.module.impl.hud.notification;

import com.eastern.event.EventBus;
import com.eastern.event.base.annotation.EventTarget;
import com.eastern.event.impl.ModuleToggleEvent;
import com.eastern.event.impl.RenderSkiaEvent;
import com.eastern.module.impl.hud.HUDModule;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.module.value.impl.ModeValue;
import com.eastern.module.value.impl.NumberValue;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import net.minecraft.client.MinecraftClient;

import java.util.function.Consumer;


// 通知模块入口：模块开关时发通知，样式由 notiMode 决定
public class NotificationModule extends HUDModule {


    public final BoolValue moduleToggleNotify = new BoolValue("Module Toggle", true);
    public final NumberValue keepTime = new NumberValue("Keep Time", 3000F, 1000F, 10000F, 100F);
    public final NumberValue scale = new NumberValue("Scale", 1.0F, 0.5F, 2.0F, 0.05F);
    public final BoolValue ignoreClickGui = new BoolValue("Ignore ClickGui", true);
    public final ModeValue notiMode = new ModeValue("Style", "OneConfig",
            "OneConfig", "NavenAlpha", "Xylitol", "Lettuce", "Naven", "Simple",
            "Nitro", "NitroCard", "DynamicIsland");


    public final NumberValue nitroCardFontSize = new NumberValue("Font Size", 17F, 12F, 24F, 1F,
            () -> notiMode.is("NitroCard"));
    public final ModeValue nitroCardAnim = new ModeValue("Animation", "Fade",
            () -> notiMode.is("NitroCard"), "Fade", "Slide", "Scale");
    public final BoolValue nitroCardBlur = new BoolValue("Blur", true, () -> notiMode.is("NitroCard"));
    public final BoolValue nitroCardShadow = new BoolValue("Shadow", true, () -> notiMode.is("NitroCard"));
    public final BoolValue nitroCardBadge = new BoolValue("Queue Badge", true, () -> notiMode.is("NitroCard"));


    private final Consumer<RenderSkiaEvent> renderListener = this::onRender;

    public NotificationModule() {
        super("Notification", "Displays toggle and custom notifications on screen.",
                0.01f, 0.15f);
        setEnabled(true);
    }

    @Override
    public void onEnable() {
        EventBus.INSTANCE.subscribe(RenderSkiaEvent.class, renderListener);
    }

    @Override
    public void onDisable() {
        EventBus.INSTANCE.unsubscribe(RenderSkiaEvent.class, renderListener);
        NotificationManager.clear();
    }



    @EventTarget
    private void onModuleToggle(ModuleToggleEvent event) {
        if (!moduleToggleNotify.getValue()) return;

        com.eastern.module.Module module = event.getModule();

        if (module == this) return;

        if (ignoreClickGui.getValue() && module.getName().equalsIgnoreCase("ClickGui")) {
            return;
        }

        NotificationType type = event.isEnabled() ? NotificationType.SUCCESS : NotificationType.ERROR;


        NotificationManager.post(type, module.getName(),
                event.isEnabled() ? "Enabled" : "Disabled", keepTime.getValue().longValue());
    }



    private void onRender(RenderSkiaEvent event) {
        MinecraftClient mc = event.client();
        if (mc == null || mc.getWindow() == null) return;

        if (mc.player == null || mc.world == null) return;
        if (!isHudVisible(mc)) return;

        float screenW = mc.getWindow().getScaledWidth();
        float screenH = mc.getWindow().getScaledHeight();

        float windowScale = (float) mc.getWindow().getScaleFactor();
        float hudScale = getScale() * scale.getValue();


        float dragX = getX(screenW);
        float dragY = getY(screenH);


        float dragW = 200f;
        float dragH = screenH - dragY;



        boolean island = notiMode.is("DynamicIsland");
        if (island) {

            NotificationManager.island().setDisplayMs(keepTime.getValue().longValue());
        }
        boolean islandBlur = island && isBlurEnabled();
        io.github.humbleui.skija.Surface surface = islandBlur ? SkiaRenderer.getSurface() : null;
        io.github.humbleui.skija.Image islandBackdrop = islandBlur && surface != null
                ? com.eastern.util.skia.BlurUtil.captureBackbuffer(surface.getWidth(), surface.getHeight()) : null;
        int fbW = surface != null ? surface.getWidth() : 0;
        int fbH = surface != null ? surface.getHeight() : 0;
        final float islandBlurRadius = islandBlur ? getBlurRadius() : 14f;
        final boolean islandShadow = island && isShadowEnabled();
        final float islandShadowSigma = islandShadow ? getShadowRadius() : 0f;

        SkiaRenderer.render(canvas -> {
            canvas.save();
            canvas.scale(windowScale, windowScale);
            canvas.translate(dragX, dragY);
            canvas.scale(hudScale, hudScale);
            canvas.translate(-dragX, -dragY);

            if (island) {

                float centerX = dragX + NotificationManager.previewWidth("DynamicIsland") / 2f;
                NotificationManager.island().render(canvas, centerX, dragY, islandBackdrop, fbW, fbH,
                        islandBlurRadius, islandShadow, islandShadowSigma);
                NotificationManager.island().renderContent(canvas, centerX);
            } else {
                NotificationManager.render(canvas, dragX, dragY, dragW, dragH, screenH, notiMode.getValue());
            }

            canvas.restore();
        });

        if (islandBackdrop != null) islandBackdrop.close();
    }



    @Override
    public float getHudWidth() {
        return NotificationManager.previewWidth(notiMode.getValue()) * getScale() * scale.getValue();
    }

    @Override
    public float getHudHeight() {
        return NotificationManager.previewHeight(notiMode.getValue()) * getScale() * scale.getValue();
    }

    @Override
    public float getDesignerLeft(float screenW) {
        return getX(screenW);
    }


    @Override
    public float getDesignerTop(float screenH) {
        float anchorY = getY(screenH);
        return anchorY < screenH / 2f ? anchorY : anchorY - getHudHeight();
    }


    @Override
    public void setPositionInScreen(float anchorX, float anchorY, float screenW, float screenH) {
        float h = getHudHeight();
        float top = anchorY - h;
        float xRatio = screenW > 0 ? anchorX / screenW : getXRatio();
        float yRatio = screenH > 0
                ? (top + h / 2f < screenH / 2f ? top : anchorY) / screenH
                : getYRatio();
        setPositionRatio(xRatio, yRatio);
    }


    @Override
    public boolean renderDesignerPreview(Canvas canvas, float slotX, float slotY, float slotW, float slotH, float alpha) {

        boolean topToBottom = getY(mc.getWindow().getScaledHeight()) < mc.getWindow().getScaledHeight() / 2.0f;
        NotificationManager.renderPreview(canvas, slotX, slotY, slotW, slotH, alpha, topToBottom, scale.getValue(), notiMode.getValue());
        return true;
    }
}
