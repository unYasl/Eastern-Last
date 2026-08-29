package com.eastern.module.impl.hud;

import com.eastern.event.EventBus;
import com.eastern.event.impl.RenderSkiaEvent;
import com.eastern.module.value.impl.NumberValue;
import com.eastern.util.render.NitroTheme;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;

import java.util.function.Consumer;

///没写好这就是大粪/////////////
public class UHCPlayerListModule extends HUDModule {


    private static final float RADIUS = 7.0f;


    public final NumberValue widthValue = new NumberValue("Width", 120F, 40F, 400F, 1F);
    public final NumberValue heightValue = new NumberValue("Height", 60F, 20F, 400F, 1F);

    private final Consumer<RenderSkiaEvent> renderListener = this::onRender;

    public UHCPlayerListModule() {
        super("UHCPlayerList", "Nitro UHCPlayerList.", 0.30f, 0.60f);
        baseSettingsVisible = () -> false;
    }

    @Override
    public void onEnable() {
        EventBus.INSTANCE.subscribe(RenderSkiaEvent.class, renderListener);
    }

    @Override
    public void onDisable() {
        EventBus.INSTANCE.unsubscribe(RenderSkiaEvent.class, renderListener);
    }

    @Override
    public float getHudWidth() {
        return widthValue.getValue() * getScale();
    }

    @Override
    public float getHudHeight() {
        return heightValue.getValue() * getScale();
    }

    private void onRender(RenderSkiaEvent event) {
        var client = event.client();
        if (client == null || client.getWindow() == null || client.player == null || client.world == null) return;
        if (!isHudVisible(client)) return;

        float windowScale = (float) client.getWindow().getScaleFactor();
        float hudScale = getScale();
        float originX = getX(client.getWindow().getScaledWidth());
        float originY = getY(client.getWindow().getScaledHeight());
        float w = widthValue.getValue();
        float h = heightValue.getValue();


        SkiaRenderer.render(canvas -> {
            canvas.save();
            canvas.scale(windowScale, windowScale);
            canvas.translate(originX, originY);
            canvas.scale(hudScale, hudScale);

            SkiaRenderer.drawSquircle(canvas, 0f, -h, w, h, RADIUS, NitroTheme.BG_COLOR);
            canvas.restore();
        });
    }

    @Override
    public boolean renderDesignerPreview(Canvas canvas, float slotX, float slotY, float slotW, float slotH, float alpha) {
        canvas.save();
        canvas.translate(slotX, slotY);
        canvas.scale(getScale(), getScale());

        SkiaRenderer.drawSquircle(canvas, 0f, 0f,
                widthValue.getValue(), heightValue.getValue(), RADIUS,
                SkiaRenderer.multiplyAlpha(NitroTheme.BG_COLOR, alpha));
        canvas.restore();
        return true;
    }
}
