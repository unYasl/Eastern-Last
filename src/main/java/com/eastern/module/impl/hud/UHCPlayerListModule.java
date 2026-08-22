package com.eastern.module.impl.hud;

import com.eastern.event.EventBus;
import com.eastern.event.impl.RenderSkiaEvent;
import com.eastern.module.value.impl.NumberValue;
import com.eastern.util.render.NitroTheme;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;

import java.util.function.Consumer;

/**
 * UHCPlayerList —— Nitro ui/widget/impl/UHCPlayerList.java 1:1 移植（作者 ByteBreaker）。
 * <p>
 * Nitro 原渲染（全部逻辑）：
 * {@code SkiaRenderEngine.drawSquircle(getX(), getY(), getWidth(), getHeight(), 7.0F, Theme.BG_COLOR)}
 * —— 纯背景 squircle（r=7，BG_COLOR），宽高由 Widget 外部设置（Nitro 正源码未内置内容渲染）。
 * <p>
 * Eastern 适配：
 * - Widget → HUDModule（EditHUD 拖动；Nitro Widget 宽高为公开可设字段 → Width/Height 设置项）
 * - BG_COLOR = Nitro Theme.BG_COLOR（0x78000000，NitroTheme 常量）
 */
public class UHCPlayerListModule extends HUDModule {

    /** Nitro UHCPlayerList.render：squircle 圆角 7.0F */
    private static final float RADIUS = 7.0f;

    // Nitro Widget 宽高可设语义 → 设置项
    public final NumberValue widthValue = new NumberValue("Width", 120F, 40F, 400F, 1F);
    public final NumberValue heightValue = new NumberValue("Height", 60F, 20F, 400F, 1F);

    private final Consumer<RenderSkiaEvent> renderListener = this::onRender;

    public UHCPlayerListModule() {
        super("UHCPlayerList", "Nitro UHCPlayerList widget: squircle background panel.", 0.30f, 0.60f);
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
        if (client.currentScreen != null) {
            if (client.currentScreen instanceof com.eastern.ui.hud.HUDDesignerScreen) return;
            if (!(client.currentScreen instanceof net.minecraft.client.gui.screen.ChatScreen)
                    && !(client.currentScreen instanceof com.eastern.ui.clickgui.ClickGuiScreen)
                    && !(client.currentScreen instanceof com.eastern.ui.oneconfig.OneConfigStyleGuiScreen)) return;
        }

        float windowScale = (float) client.getWindow().getScaleFactor();
        float hudScale = getScale();
        float originX = getX(client.getWindow().getScaledWidth());
        float originY = getY(client.getWindow().getScaledHeight());
        float w = widthValue.getValue();
        float h = heightValue.getValue();

        // Nitro render 1:1：drawSquircle(getX(), getY(), getWidth(), getHeight(), 7.0F, BG_COLOR)
        SkiaRenderer.render(canvas -> {
            canvas.save();
            canvas.scale(windowScale, windowScale);
            canvas.translate(originX, originY);
            canvas.scale(hudScale, hudScale);
            // bottom-anchor → 内容 [-H, 0]（Nitro y = 顶边）
            SkiaRenderer.drawSquircle(canvas, 0f, -h, w, h, RADIUS, NitroTheme.BG_COLOR);
            canvas.restore();
        });
    }

    @Override
    public boolean renderDesignerPreview(Canvas canvas, float slotX, float slotY, float slotW, float slotH, float alpha) {
        canvas.save();
        canvas.translate(slotX, slotY);
        canvas.scale(getScale(), getScale());
        // preview 的 slotY 是模块顶边 → 内容画 [0, h]
        SkiaRenderer.drawSquircle(canvas, 0f, 0f,
                widthValue.getValue(), heightValue.getValue(), RADIUS,
                SkiaRenderer.multiplyAlpha(NitroTheme.BG_COLOR, alpha));
        canvas.restore();
        return true;
    }
}
