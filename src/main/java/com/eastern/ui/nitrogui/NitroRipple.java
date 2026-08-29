package com.eastern.ui.nitrogui;

import com.eastern.util.animation.anime.Animation;
import com.eastern.util.animation.anime.Easings;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.types.Rect;

import java.util.ArrayList;
import java.util.List;


public class NitroRipple {

    private Ripple lastRipple;
    private boolean pressing;
    private final List<Ripple> ripples = new ArrayList<>();

    private static final class Ripple {
        final float x, y;
        final Animation opacity = new Animation(Easings.CUBIC_OUT, 220);
        final Animation expand = new Animation(Easings.QUART_OUT, 1260);
        boolean fading;

        Ripple(float x, float y) {
            this.x = x;
            this.y = y;
            opacity.setValue(0f);
            expand.setValue(0f);
        }
    }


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
