package com.eastern.gui.splash;

import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.lottie.LottieSplashAnimation;
import com.eastern.util.MathUtil;
import io.github.humbleui.skija.*;
import io.github.humbleui.types.Rect;

public class SplashOverlay {

    private final LottieSplashAnimation anim;
    private boolean active;
    private boolean closing;
    private float fadeAlpha = 1f;
    private long fadeStartMs;
    private long overlayStartMs;

    private static final float HINT_FADE_IN_S = 0.6f;
    private static final float EXIT_FADE_S = 0.45f;

    public SplashOverlay() {
        this.anim = new LottieSplashAnimation();
    }

    public void activate() {
        active = true;
        closing = false;
        fadeAlpha = 1f;
        overlayStartMs = System.currentTimeMillis();
        fadeStartMs = overlayStartMs;
        anim.start();
    }

    public boolean isActive() {
        return active && !closing;
    }

    public boolean isVisible() {
        return active;
    }

    public void onClick() {
        if (closing || !active) return;
        closing = true;
        fadeStartMs = System.currentTimeMillis();
        anim.triggerSlideOut();
    }

    public void render(Canvas canvas, Image bgSnapshot, float fbW, float fbH, float animProgress, double mouseX, double mouseY) {
        if (!active) return;

        long now = System.currentTimeMillis();
        float elapsedSinceFade = (now - fadeStartMs) / 1000f;

        if (closing) {
            fadeAlpha = 1f - MathUtil.clamp(elapsedSinceFade / EXIT_FADE_S, 0f, 1f);
            if (fadeAlpha <= 0.01f && anim.isDone()) {
                active = false;
                closing = false;
                return;
            }
        }


        float dimAlpha = 0.55f * fadeAlpha;
        try (Paint dimPaint = new Paint()) {
            dimPaint.setColor(makeColor(0, 0, 0, dimAlpha));
            canvas.drawRect(Rect.makeWH(fbW, fbH), dimPaint);
        }


        float animScale = Math.min(fbW, fbH) / 500f * 0.95f;
        anim.render(canvas, fbW / 2f, fbH / 2f, fbW, fbH, animScale);


        float hintAlpha;
        if (!closing) {
            float elapsed = (now - overlayStartMs) / 1000f;
            hintAlpha = MathUtil.clamp(elapsed / HINT_FADE_IN_S, 0f, 1f) * fadeAlpha;
        } else {
            hintAlpha = fadeAlpha;
        }

        if (hintAlpha > 0.01f) {
            Font hintFont = SkiaFontManager.getRegular(18f);
            if (hintFont != null) {
                float pulse = 1f + (float) Math.sin(now / 1000.0 * Math.PI) * 0.04f;
                int color = makeColor(0xCB, 0xD5, 0xE1, hintAlpha * pulse);
                com.eastern.util.skia.SkiaRenderer.drawCenteredString(
                        canvas, "Click anywhere to enter",
                        fbW / 2f, fbH * 0.78f, hintFont, color);
            }
        }
    }

    private static int makeColor(int r, int g, int b, float a) {
        int ai = Math.round(MathUtil.clamp(a, 0f, 1f) * 255);
        return (ai << 24) | (r << 16) | (g << 8) | b;
    }
}
