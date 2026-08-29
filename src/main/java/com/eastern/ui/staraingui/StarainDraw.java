package com.eastern.ui.staraingui;

import com.eastern.util.font.SkiaFontManager;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.ClipMode;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.FontMetrics;
import io.github.humbleui.skija.Image;
import io.github.humbleui.skija.MaskFilter;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.PaintMode;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.GlTextureView;
import net.minecraft.util.Identifier;
import org.lwjgl.opengl.GL11;

import java.awt.Color;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;


// Starain 全家共用的绘制工具箱，矩形/阴影/文字/头像全在这，canvas 靠 begin() 注入
public final class StarainDraw {

    private static final Paint SHARED_PAINT = new Paint();
    private static final MaskFilter SHADOW_MASK = MaskFilter.makeBlur(io.github.humbleui.skija.FilterBlurMode.NORMAL, 2.5F);

    private static Canvas canvas;
    private static Image playerHeadImage;
    private static Identifier playerHeadId;

    private StarainDraw() {
    }

    public static void begin(Canvas c) {
        canvas = c;
    }

    public static Canvas getCanvas() {
        return canvas;
    }

    private static Paint getPaint(Color color) {
        SHARED_PAINT.reset();
        SHARED_PAINT.setAntiAlias(true);
        SHARED_PAINT.setColor(color.getRGB());
        return SHARED_PAINT;
    }

    private static Paint getPaint(int argb) {
        SHARED_PAINT.reset();
        SHARED_PAINT.setAntiAlias(true);
        SHARED_PAINT.setColor(argb);
        return SHARED_PAINT;
    }



    public static void drawRect(float x, float y, float width, float height, Color color) {
        canvas.drawRect(Rect.makeXYWH(x, y, width, height), getPaint(color));
    }

    public static void drawRect(float x, float y, float width, float height, int color) {
        canvas.drawRect(Rect.makeXYWH(x, y, width, height), getPaint(color));
    }

    public static void drawCircle(float x, float y, float radius, Color color) {
        canvas.drawCircle(x, y, radius, getPaint(color));
    }

    public static void drawCircle(float x, float y, float radius, int color) {
        canvas.drawCircle(x, y, radius, getPaint(color));
    }

    public static void drawRoundedRect(float x, float y, float width, float height, float radius, Color color) {
        if (radius <= 0.0F) {
            drawRect(x, y, width, height, color);
            return;
        }
        canvas.drawRRect(RRect.makeXYWH(x, y, width, height, radius), getPaint(color));
    }

    public static void drawRoundedRect(float x, float y, float width, float height, float radius, int color) {
        if (radius <= 0.0F) {
            drawRect(x, y, width, height, color);
            return;
        }
        canvas.drawRRect(RRect.makeXYWH(x, y, width, height, radius), getPaint(color));
    }



    public static void drawShadow(float x, float y, float width, float height, float radius) {
        drawShadow(x, y, width, height, radius, new Color(0, 0, 0, 180));
    }

    public static void drawShadow(float x, float y, float width, float height, float radius, Color color) {
        RRect rrect = RRect.makeXYWH(x, y, width, height, radius);
        Paint paint = getPaint(color);
        paint.setMaskFilter(SHADOW_MASK);
        canvas.save();
        canvas.clipRRect(rrect, ClipMode.DIFFERENCE, true);
        canvas.drawRRect(rrect, paint);
        canvas.restore();
    }

    public static void drawOutline(float x, float y, float width, float height, float radius, float strokeWidth, Color color) {
        float halfStroke = strokeWidth / 2;
        RRect rrect = RRect.makeXYWH(x + halfStroke, y + halfStroke, width - strokeWidth, height - strokeWidth,
                radius - halfStroke);
        Paint paint = getPaint(color);
        paint.setStrokeWidth(strokeWidth);
        paint.setMode(PaintMode.STROKE);
        canvas.drawRRect(rrect, paint);
    }



    public static void drawText(String text, float x, float y, Color color, Font font) {
        if (font == null || text == null || text.isEmpty()) return;
        String stripped = stripColorCodes(text);
        Rect bounds = font.measureText(stripped);
        float baseX = x - bounds.getLeft();
        float baseY = y - bounds.getTop();
        drawFallback(stripped, baseX, baseY, getPaint(color), font);
    }

    public static void drawTextShadow(String text, float x, float y, Color color, Font font) {
        if (font == null || text == null || text.isEmpty()) return;
        String stripped = stripColorCodes(text);
        Paint paint = getPaint(color);
        paint.setMaskFilter(SHADOW_MASK);
        Rect bounds = font.measureText(stripped);
        drawFallback(stripped, x - bounds.getLeft(), y - bounds.getTop(), paint, font);
    }

    public static void drawHeightCenteredText(String text, float x, float y, Color color, Font font) {
        if (font == null || text == null || text.isEmpty()) return;
        String stripped = stripColorCodes(text);
        FontMetrics metrics = font.getMetrics();
        Rect bounds = font.measureText(stripped);
        float textCenterY = y + (metrics.getAscent() - metrics.getDescent()) / 2 - metrics.getAscent();
        float baseX = x - bounds.getLeft();
        drawFallback(stripped, baseX, textCenterY, getPaint(color), font);
    }

    public static Rect getTextBounds(String text, Font font) {
        if (font == null || text == null || text.isEmpty()) return Rect.makeWH(0, 0);
        String stripped = stripColorCodes(text);
        Rect fbBounds = font.measureText(stripped);
        float fbW = fallbackWidth(stripped, font);
        return Rect.makeLTRB(fbBounds.getLeft(), fbBounds.getTop(), fbBounds.getLeft() + fbW, fbBounds.getBottom());
    }



    private static void drawFallback(String text, float baseX, float baseY, Paint paint, Font font) {
        if (text == null || text.isEmpty()) return;
        Font fb = null;
        float cx = baseX;
        int i = 0, n = text.length();
        while (i < n) {
            int cp = text.codePointAt(i);
            boolean primary = fontHasGlyph(cp);
            int j = i + Character.charCount(cp);
            while (j < n) {
                int cp2 = text.codePointAt(j);
                if (fontHasGlyph(cp2) != primary) break;
                j += Character.charCount(cp2);
            }
            String run = text.substring(i, j);
            Font use = font;
            if (!primary) {
                if (fb == null) fb = StarainFonts.getFallback(font.getSize());
                use = fb;
            }
            if (use != null) {
                canvas.drawString(run, cx, baseY, use, paint);
                cx += use.measureTextWidth(run);
            }
            i = j;
        }
    }

    private static float fallbackWidth(String text, Font font) {
        if (text == null || text.isEmpty()) return 0F;
        Font fb = null;
        float w = 0F;
        int i = 0, n = text.length();
        while (i < n) {
            int cp = text.codePointAt(i);
            boolean primary = fontHasGlyph(cp);
            int j = i + Character.charCount(cp);
            while (j < n) {
                int cp2 = text.codePointAt(j);
                if (fontHasGlyph(cp2) != primary) break;
                j += Character.charCount(cp2);
            }
            String run = text.substring(i, j);
            Font use = font;
            if (!primary) {
                if (fb == null) fb = StarainFonts.getFallback(font.getSize());
                use = fb;
            }
            w += use != null ? use.measureTextWidth(run) : 0F;
            i = j;
        }
        return w;
    }

    private static boolean fontHasGlyph(int codepoint) {
        boolean cjk = (codepoint >= 0x2E80 && codepoint <= 0xDFFF)
                || (codepoint >= 0xF900 && codepoint <= 0xFAFF)
                || (codepoint >= 0xFF00 && codepoint <= 0xFFEF)
                || (codepoint >= 0x20000 && codepoint <= 0x2FA1F);
        return !cjk;
    }

    private static String stripColorCodes(String text) {
        if (text.indexOf('§') < 0) return text;
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '§' && i + 1 < text.length()) {
                i++;
            } else {
                sb.append(text.charAt(i));
            }
        }
        return sb.toString();
    }



    public static void save() {
        canvas.save();
    }

    public static void restore() {
        canvas.restore();
    }

    public static void clipRect(float x, float y, float width, float height) {
        canvas.clipRect(Rect.makeXYWH(x, y, width, height), ClipMode.INTERSECT, true);
    }




    public static void warmPlayerHead(AbstractClientPlayerEntity player) {
        if (player == null) return;
        try {
            Identifier skinId = player.getSkin().body().texturePath();
            if (skinId.equals(playerHeadId) && playerHeadImage != null && !playerHeadImage.isClosed()) return;
            AbstractTexture texture = net.minecraft.client.MinecraftClient.getInstance().getTextureManager().getTexture(skinId);
            if (texture == null) return;
            if (!(texture.getGlTextureView() instanceof GlTextureView glView)) return;
            int glId = glView.texture().getGlId();
            if (glId == 0) return;

            int prevBinding = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, glId);
            try {
                int w = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
                int h = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
                if (w <= 0 || h <= 0 || w > 1024 || h > 1024) return;
                ByteBuffer buffer = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.LITTLE_ENDIAN);
                GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer);
                buffer.rewind();
                byte[] pixels = new byte[w * h * 4];
                buffer.get(pixels);
                for (int i = 0; i < pixels.length; i += 4) {
                    byte r = pixels[i];
                    pixels[i] = pixels[i + 2];
                    pixels[i + 2] = r;
                }
                if (playerHeadImage != null) playerHeadImage.close();
                playerHeadImage = Image.makeRasterFromBytes(
                        io.github.humbleui.skija.ImageInfo.makeN32Premul(w, h), pixels, (long) w * 4);
                playerHeadId = skinId;
            } finally {
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevBinding);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void drawPlayerHead(float x, float y, float width, float height, float radius) {
        Image img = playerHeadImage;
        if (img == null || img.isClosed()) return;
        Rect srcRect = Rect.makeXYWH(8, 8, 8, 8);
        Rect srcRect1 = Rect.makeXYWH(40, 8, 8, 8);
        Rect dstRect = Rect.makeXYWH(x, y, width, height);
        canvas.save();
        canvas.clipRRect(RRect.makeXYWH(x, y, width, height, radius), ClipMode.INTERSECT, true);
        canvas.drawImageRect(img, srcRect, dstRect, io.github.humbleui.skija.SamplingMode.DEFAULT, null, false);
        canvas.drawImageRect(img, srcRect1, dstRect, io.github.humbleui.skija.SamplingMode.DEFAULT, null, false);
        canvas.restore();
    }

    public static Font regular(float size) {
        return SkiaFontManager.getFont("starain-noto-regular", size);
    }
}
