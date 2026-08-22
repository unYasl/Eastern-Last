package com.eastern.gui.startup;

import com.eastern.util.ColorUtils;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.*;

final class StartupLoadingRenderer {
    private static final float SPINNER_ROTATIONS_PER_SECOND = 0.75f;
    private static final float WELCOME_FONT_SIZE = 56f;
    private static final float SUBTITLE_FONT_SIZE = 16f;

    private static final Paint TRACK_PAINT = new Paint();
    private static final Paint ARC_PAINT = new Paint();
    private static final Paint INNER_PAINT = new Paint();

    static {
        TRACK_PAINT.setAntiAlias(true);
        TRACK_PAINT.setMode(PaintMode.STROKE);

        ARC_PAINT.setAntiAlias(true);
        ARC_PAINT.setMode(PaintMode.STROKE);
        ARC_PAINT.setStrokeCap(PaintStrokeCap.ROUND);

        INNER_PAINT.setAntiAlias(true);
        INNER_PAINT.setMode(PaintMode.STROKE);
        INNER_PAINT.setStrokeCap(PaintStrokeCap.ROUND);
    }

    private StartupLoadingRenderer() {
    }

    static int getAccentColor() {
        return 0xFFBB86FC;
    }

    static void drawSpinner(Canvas canvas, float centerX, float centerY,
                            float radius, float thickness,
                            int accentColor, float alpha,
                            long now, long overlayStartTimeMs) {
        float elapsedSeconds = (now - overlayStartTimeMs) / 1000f;

        TRACK_PAINT.setStrokeWidth(thickness);
        TRACK_PAINT.setColor(ColorUtils.applyAlpha(accentColor, 0.08f * alpha));
        canvas.drawCircle(centerX, centerY, radius, TRACK_PAINT);

        float mainRotation = (elapsedSeconds * 360f * SPINNER_ROTATIONS_PER_SECOND) % 360f;
        float sweepAngle = 160f + (float) Math.sin(elapsedSeconds * Math.PI) * 60f;

        ARC_PAINT.setStrokeWidth(thickness);
        ARC_PAINT.setColor(ColorUtils.applyAlpha(accentColor, alpha));
        canvas.drawArc(centerX - radius, centerY - radius,
                centerX + radius, centerY + radius,
                mainRotation, sweepAngle, false, ARC_PAINT);

        float innerRadius = radius - thickness * 2.2f;
        float innerRotation = -(elapsedSeconds * 360f * (SPINNER_ROTATIONS_PER_SECOND * 1.25f)) % 360f;

        INNER_PAINT.setStrokeWidth(thickness * 0.4f);
        INNER_PAINT.setColor(ColorUtils.applyAlpha(accentColor, alpha * 0.75f));
        canvas.drawArc(centerX - innerRadius, centerY - innerRadius,
                centerX + innerRadius, centerY + innerRadius,
                innerRotation, 60f, false, INNER_PAINT);
        canvas.drawArc(centerX - innerRadius, centerY - innerRadius,
                centerX + innerRadius, centerY + innerRadius,
                innerRotation + 180f, 60f, false, INNER_PAINT);
    }

    static void drawWelcome(Canvas canvas, float centerX, float centerY, float alpha) {
        Font titleFont = SkiaFontManager.getMedium(WELCOME_FONT_SIZE);
        if (titleFont == null) titleFont = SkiaFontManager.getRegular(WELCOME_FONT_SIZE);
        if (titleFont == null) return;

        int shadowColor = ColorUtils.applyAlpha(0x40000000, alpha);
        SkiaRenderer.drawCenteredString(canvas, "Welcome", centerX, centerY + 3f, titleFont, shadowColor);

        int textColor = ColorUtils.applyAlpha(0xFFFFFFFF, alpha);
        SkiaRenderer.drawCenteredString(canvas, "Welcome", centerX, centerY, titleFont, textColor);

        Font subFont = SkiaFontManager.getRegular(SUBTITLE_FONT_SIZE);
        if (subFont != null) {
            int subColor = ColorUtils.applyAlpha(0xFF94A3B8, alpha);
            float subY = centerY + WELCOME_FONT_SIZE * 0.75f;
            SkiaRenderer.drawCenteredString(canvas, "Preparing your workspace...", centerX, subY, subFont, subColor);
        }
    }
}
