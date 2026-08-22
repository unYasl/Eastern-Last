package com.eastern.ui.nitrogui;

import io.github.humbleui.skija.Canvas;
import io.github.humbleui.types.RRect;

import java.awt.Color;

/**
 * Nitro ui/api/scroll/ScrollComponent.java 1:1。
 * <p>
 * SimpleAnimation（Nitro util）语义：每帧 value += (target - value) / speed —— 这里内联实现。
 */
public class NitroScroll {

    public float target, scroll, max = 25;
    /** SimpleAnimation speed = 20 */
    private float animValue;
    public boolean scrollingIsAllowed;

    public void onScroll(int wheel) {
        if (wheel != 0) {
            if (wheel > 0) {
                target += 15;
            } else target -= 15;
        }

        target = -Math.max(0, Math.min(-target, -max));
    }

    public void renderScrollBar(Canvas canvas, float x, float y, float maxHeight) {
        float percentage = getScroll() / getMax();
        float scrollBarHeight = maxHeight - ((getMax() / (getMax() - maxHeight)) * maxHeight);

        scrollingIsAllowed = scrollBarHeight < maxHeight;
        if (!scrollingIsAllowed) return;

        float scrollY = y + maxHeight * percentage - scrollBarHeight * percentage;

        NitroGuiUtil.renderShadow(canvas, x, scrollY, 1, scrollBarHeight, 1f, 4);
        // SkiaRenderEngine.drawRoundRect(x, scrollY, 1, scrollBarHeight, 1f, new Color(220,220,220,60))
        try (io.github.humbleui.skija.Paint paint = new io.github.humbleui.skija.Paint()) {
            paint.setAntiAlias(true);
            paint.setColor(new Color(220, 220, 220, 60).getRGB());
            canvas.drawRRect(RRect.makeXYWH(x, scrollY, 1, scrollBarHeight, 1f), paint);
        }
    }

    public void animate() {
        animValue += (target - animValue) / 20f;   // SimpleAnimation.setAnimation(target, 20)
        scroll = animValue;
    }

    public float getScroll() {
        return scroll;
    }

    public float getMax() {
        return max;
    }

    public void setMax(float max) {
        this.max = max;
    }
}
