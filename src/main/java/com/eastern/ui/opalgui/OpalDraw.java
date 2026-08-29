package com.eastern.ui.opalgui;

import com.eastern.util.ColorUtils;
import com.eastern.util.font.SkiaFontManager;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.Shader;
import io.github.humbleui.types.Point;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;


// Opal 全家共用的绘制原语：圆角矩形/渐变/文字/图标都在这，canvas 靠 begin() 注入
public final class OpalDraw {

    private static Canvas canvas;

    private OpalDraw() {
    }

    public static void begin(Canvas c) {
        canvas = c;
    }

    public static Canvas canvas() {
        return canvas;
    }

    public static java.awt.Color color(int argb) {
        return new java.awt.Color(argb, true);
    }

    public static int opacity(int argb, float opacity) {
        return ColorUtils.applyAlpha(argb, clamp01(opacity));
    }

    public static int darker(int argb, float factor) {
        return ColorUtils.darker(argb, 1 - clamp01(factor));
    }

    public static int interpolate(int argb1, int argb2, float progress) {
        return ColorUtils.interpolate(argb1, argb2, clamp01(progress));
    }



    public static void drawRect(float x, float y, float width, float height, int argb) {
        try (Paint paint = new Paint()) {
            paint.setColor(argb);
            canvas.drawRect(Rect.makeXYWH(x, y, width, height), paint);
        }
    }

    public static void drawRoundedRect(float x, float y, float width, float height, float radius, int argb) {
        try (Paint paint = new Paint()) {
            paint.setAntiAlias(true);
            paint.setColor(argb);
            canvas.drawRRect(RRect.makeXYWH(x, y, width, height, radius), paint);
        }
    }


    public static void drawRoundedRectVarying(float x, float y, float width, float height,
                                              float topLeft, float topRight, float bottomRight, float bottomLeft,
                                              int argb) {
        float[] corners = {topLeft, topLeft, topRight, topRight, bottomRight, bottomRight, bottomLeft, bottomLeft};
        try (Paint paint = new Paint()) {
            paint.setAntiAlias(true);
            paint.setColor(argb);
            canvas.drawRRect(RRect.makeComplexXYWH(x, y, width, height, corners), paint);
        }
    }

    public static void drawOutline(float x, float y, float width, float height, float radius, float strokeWidth, java.awt.Color argb) {

        float halfStroke = strokeWidth / 2;
        try (Paint paint = new Paint()) {
            paint.setAntiAlias(true);
            paint.setColor(argb.getRGB());
            paint.setStroke(true);
            paint.setStrokeWidth(strokeWidth);
            canvas.drawRRect(RRect.makeXYWH(x + halfStroke, y + halfStroke,
                    width - strokeWidth, height - strokeWidth, radius - halfStroke), paint);
        }
    }



    public static void gradientRoundedRect(float x, float y, float width, float height, float radius,
                                           int color1, int color2, float angleDegrees) {
        drawGradient(RRect.makeXYWH(x, y, width, height, radius), x, y, width, height, color1, color2, angleDegrees);
    }

    public static void gradientRect(float x, float y, float width, float height, int color1, int color2, float angleDegrees) {
        drawGradient(RRect.makeXYWH(x, y, width, height, 0), x, y, width, height, color1, color2, angleDegrees);
    }

    public static void gradientRoundedRectVarying(float x, float y, float width, float height,
                                                  float topLeft, float topRight, float bottomRight, float bottomLeft,
                                                  int color1, int color2, float angleDegrees) {
        float[] corners = {topLeft, topLeft, topRight, topRight, bottomRight, bottomRight, bottomLeft, bottomLeft};
        drawGradient(RRect.makeComplexXYWH(x, y, width, height, corners), x, y, width, height, color1, color2, angleDegrees);
    }

    private static void drawGradient(RRect rrect, float x, float y, float width, float height,
                                     int color1, int color2, float angleDegrees) {
        float angleRadians = (float) Math.toRadians(angleDegrees);
        float dx = (float) Math.cos(angleRadians);
        float dy = (float) Math.sin(angleRadians);

        float startX = x + width * 0.5f - dx * width * 0.5f;
        float startY = y + height * 0.5f - dy * height * 0.5f;
        float endX = x + width * 0.5f + dx * width * 0.5f;
        float endY = y + height * 0.5f + dy * height * 0.5f;

        try (Shader shader = Shader.makeLinearGradient(new Point(startX, startY), new Point(endX, endY),
                new int[]{color1, color2});
             Paint paint = new Paint().setAntiAlias(true)) {
            paint.setShader(shader);
            canvas.drawRRect(rrect, paint);
        }
    }

    public static void rainbowRect(float x, float y, float width, float height) {
        for (float i = y; i < y + height; i += 0.5f) {
            float hue = (i - y) / height;
            float segmentHeight = Math.min(0.5f, y + height - i);
            drawRect(x, i, width, segmentHeight, java.awt.Color.HSBtoRGB(hue, 1, 1) | 0xFF000000);
        }
    }



    public static void text(String str, float x, float baselineY, float size, int argb, boolean bold) {
        Font font = font(str, size, bold);
        if (font == null) return;
        try (Paint paint = new Paint()) {
            paint.setColor(argb);
            canvas.drawString(str, x, baselineY, font, paint);
        }
    }

    public static void centeredText(String str, float centerX, float baselineY, float size, int argb, boolean bold) {
        Font font = font(str, size, bold);
        if (font == null) return;
        float width = font.measureTextWidth(str);
        try (Paint paint = new Paint()) {
            paint.setColor(argb);
            canvas.drawString(str, centerX - width / 2f, baselineY, font, paint);
        }
    }

    public static float textWidth(String str, float size, boolean bold) {
        Font font = font(str, size, bold);
        return font != null ? font.measureTextWidth(str) : 0f;
    }




    private static Font iconFont(String glyph, float size) {
        Font opal = SkiaFontManager.getOpalIcon(size);
        if (opal != null && glyph != null && !glyph.isEmpty()) {
            try {
                short[] glyphs = opal.getStringGlyphs(glyph);
                if (glyphs != null && glyphs.length > 0 && glyphs[0] != 0) {
                    return opal;
                }
            } catch (Exception ignored) {
            }
        }
        return SkiaFontManager.getIcon(size);
    }

    public static void icon(String glyph, float x, float baselineY, float size, int argb) {
        Font font = iconFont(glyph, size);
        if (font == null) return;
        try (Paint paint = new Paint()) {
            paint.setColor(argb);
            canvas.drawString(glyph, x, baselineY, font, paint);
        }
    }

    public static void centeredIcon(String glyph, float centerX, float centerY, float size, int argb) {
        Font font = iconFont(glyph, size);
        if (font == null) return;
        float width = font.measureTextWidth(glyph);
        float capHeight = font.getMetrics().getCapHeight();
        try (Paint paint = new Paint()) {
            paint.setColor(argb);
            canvas.drawString(glyph, centerX - width / 2f, centerY + capHeight / 2f, font, paint);
        }
    }

    public static float iconWidth(String glyph, float size) {
        Font font = iconFont(glyph, size);
        return font != null ? font.measureTextWidth(glyph) : 0f;
    }



    public static void navenIcon(String glyph, float x, float baselineY, float size, int argb) {
        Font font = SkiaFontManager.getNavenIcon(size);
        if (font == null) {
            icon(glyph, x, baselineY, size, argb);
            return;
        }
        try (Paint paint = new Paint()) {
            paint.setColor(argb);
            canvas.drawString(glyph, x, baselineY, font, paint);
        }
    }

    public static float navenIconWidth(String glyph, float size) {
        Font font = SkiaFontManager.getNavenIcon(size);
        return font != null ? font.measureTextWidth(glyph) : iconWidth(glyph, size);
    }



    public static void navenText(String str, float x, float baselineY, float size, int argb) {
        Font font = SkiaFontManager.getNavenMisans(size);
        if (font == null) {
            text(str, x, baselineY, size, argb, false);
            return;
        }
        try (Paint paint = new Paint()) {
            paint.setColor(argb);
            canvas.drawString(str, x, baselineY, font, paint);
        }
    }

    public static float navenTextWidth(String str, float size) {
        Font font = SkiaFontManager.getNavenMisans(size);
        return font != null ? font.measureTextWidth(str) : textWidth(str, size, false);
    }


    public static float navenTextCapHeight(float size) {
        return capHeightOf(SkiaFontManager.getNavenMisans(size), size);
    }




    public static float textCapHeight(float size, boolean bold) {
        Font font = bold ? SkiaFontManager.getMedium(size) : SkiaFontManager.getRegular(size);
        return capHeightOf(font, size);
    }


    public static float iconCapHeight(String glyph, float size) {
        return capHeightOf(iconFont(glyph, size), size);
    }


    public static float navenIconCapHeight(float size) {
        Font font = SkiaFontManager.getNavenIcon(size);
        if (font == null) {
            return iconCapHeight("\ue900", size);
        }
        return capHeightOf(font, size);
    }

    private static float capHeightOf(Font font, float size) {
        if (font != null) {
            try {
                float cap = font.getMetrics().getCapHeight();
                if (cap > 0.01f) {
                    return cap;
                }
            } catch (Exception ignored) {
            }
        }

        return size * 0.72f;
    }

    private static Font font(String str, float size, boolean bold) {
        return bold ? SkiaFontManager.getMedium(size) : SkiaFontManager.getRegular(size);
    }



    public static void scissor(float x, float y, float width, float height, Runnable content) {
        canvas.save();
        canvas.clipRect(Rect.makeXYWH(x, y, width, height));
        content.run();
        canvas.restore();
    }

    public static void rotate(float pivotX, float pivotY, float degrees, Runnable content) {
        canvas.save();
        canvas.translate(pivotX - 0.5f, pivotY - 0.5f);
        canvas.rotate(degrees);
        canvas.translate(-(pivotX - 0.5f), -(pivotY - 0.5f));
        content.run();
        canvas.restore();
    }


    public static void scaleAround(float x, float y, float scale, Runnable content) {
        canvas.save();
        canvas.translate(x, y);
        canvas.scale(scale, scale);
        canvas.translate(-x, -y);
        content.run();
        canvas.restore();
    }

    public static void alpha(float alpha, Runnable content) {
        if (alpha >= 1f) {
            content.run();
            return;
        }
        try (Paint paint = new Paint().setAlphaf(clamp01(alpha))) {
            canvas.saveLayer((Rect) null, paint);
        }
        content.run();
        canvas.restore();
    }

    public static float clamp01(float value) {
        return Math.max(0f, Math.min(1f, value));
    }
}
