package com.eastern.ui.nitrogui;

import com.eastern.util.animation.anime.Animation;
import com.eastern.util.animation.anime.Easings;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.types.Rect;

import java.util.ArrayList;
import java.util.List;

/**
 * Nitro ui/effect/RippleOverlay.java 1:1（模块行点击涟漪，speed = 1 默认）。
 * <p>
 * Ripple 动画：opacity（fading ? 0 : 1，0.22s CUBIC_OUT）、expand（目标 1，pressing ? 5.20s : 1.26s QUART_OUT）。
 * 半径 = max(w,h) × 2 × expand；alpha = opacity × 0.22。
 */
public class NitroRipple {

    private Ripple lastRipple;
    private boolean pressing;
    private final List<Ripple> ripples = new ArrayList<>();

    private static final class Ripple {
        final float x, y;
        final Animation opacity = new Animation(Easings.CUBIC_OUT, 220);   // 0.22s / speed(1)
        final Animation expand = new Animation(Easings.QUART_OUT, 1260);   // 1.26s / speed(1)
        boolean fading;

        Ripple(float x, float y) {
            this.x = x;
            this.y = y;
            opacity.setValue(0f);
            expand.setValue(0f);
        }
    }

    /** OverlayShape.RECT clip（模块行无圆角） */
    public void render(Canvas canvas, float x, float y, float width, float height,
                       float radius, float mouseX, float mouseY, float partialTicks, int color) {
        canvas.save();
        canvas.clipRect(Rect.makeXYWH(x, y, width, height), true);

        ripples.removeIf(r -> r.fading && r.opacity.getValue() <= 0.001f);

        try (Paint paint = new Paint()) {
            paint.setAntiAlias(true);
            paint.setColor(color);
            for (Ripple ripple : ripples) {
                ripple.opacity.animate(ripple.fading ? 0f : 1f);
                // pressing 时扩散变慢（5.20s），释放后 1.26s
                ripple.expand.setDuration(pressing ? 5200L : 1260L);
                ripple.expand.animate(1f);

                float percent = ripple.opacity.getValue();
                float radiusOut = Math.max(width, height) * 2f * ripple.expand.getValue();

                paint.setAlphaf(percent * 0.22f);
                canvas.drawCircle(ripple.x, ripple.y, radiusOut, paint);
            }
        }

        canvas.restore();
    }

    public void handleMouseClick(float mouseX, float mouseY, boolean hovered, int button) {
        // Nitro：pressing 期间不新增涟漪
        if (this.pressing) {
            return;
        }

        if (hovered) {
            this.lastRipple = new Ripple(mouseX, mouseY);
            this.ripples.add(this.lastRipple);
        }

        if (!this.pressing) {
            this.pressing = true;
        }
    }

    public void handleMouseRelease(int button) {
        this.pressing = false;

        if (this.lastRipple != null && !this.lastRipple.fading) {
            this.lastRipple.fading = true;
        }
    }
}
