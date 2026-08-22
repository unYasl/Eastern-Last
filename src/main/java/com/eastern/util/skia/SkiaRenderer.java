package com.eastern.util.skia;

import com.mojang.blaze3d.opengl.GlStateManager;
import io.github.humbleui.skija.*;
import io.github.humbleui.skija.ClipMode;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.opengl.GL11;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Color;
import java.util.function.Consumer;

public class SkiaRenderer {
    private static final Logger LOGGER = LoggerFactory.getLogger("SkiaRenderer");
    private static DirectContext context;
    private static Surface surface;
    private static BackendRenderTarget renderTarget;
    private static int lastWidth = -1;
    private static int lastHeight = -1;

    public static Surface getSurface() {
        return surface;
    }

    public static DirectContext getContext() {
        return context;
    }

    public static void render(Consumer<Canvas> renderer) {
        MinecraftClient client = MinecraftClient.getInstance();
        int width = client.getWindow().getFramebufferWidth();
        int height = client.getWindow().getFramebufferHeight();

        updateSize(width, height);
        if (surface == null || context == null) return;

        GLStateHelper.push();
        try {
            GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
            GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
            GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
            GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);

            context.resetAll();

            Canvas canvas = surface.getCanvas();
            canvas.save();
            try {
                renderer.accept(canvas);
            } finally {
                canvas.restore();
            }

            context.flushAndSubmit(surface);
        } finally {
            GLStateHelper.pop();
        }
    }

    public static void updateSize(int width, int height) {
        if (width <= 0 || height <= 0) return;

        GLStateHelper.push();
        try {
            if (width == lastWidth && height == lastHeight && surface != null) return;

            LOGGER.info("Resizing Skia Surface: {}x{}", width, height);
            if (context == null) context = DirectContext.makeGL();

            if (surface != null) surface.close();
            if (renderTarget != null) renderTarget.close();

            renderTarget = BackendRenderTarget.makeGL(width, height, 0, 8, 0, FramebufferFormat.GR_GL_RGBA8);
            surface = Surface.wrapBackendRenderTarget(context, renderTarget, SurfaceOrigin.BOTTOM_LEFT, ColorType.RGBA_8888, ColorSpace.getSRGB());

            lastWidth = width;
            lastHeight = height;
        } finally {
            GLStateHelper.pop();
        }
    }

    public static void drawRect(Canvas canvas, float x, float y, float w, float h, int color) {
        try (Paint paint = new Paint()) {
            paint.setColor(color);
            canvas.drawRect(Rect.makeXYWH(x, y, w, h), paint);
        }
    }

    public static void drawRRect(Canvas canvas, float x, float y, float w, float h, float r, int color) {
        try (Paint paint = new Paint()) {
            paint.setAntiAlias(true);
            paint.setColor(color);
            canvas.drawRRect(RRect.makeXYWH(x, y, w, h, r), paint);
        }
    }

    public static void drawTopRoundedSquircle(Canvas canvas, float x, float y, float w, float h, float r, int color) {
        r = Math.min(w / 3.2f, Math.min(h / 3.2f, r));
        try (PathBuilder pb = new PathBuilder(); Paint paint = new Paint()) {
            paint.setAntiAlias(true);
            paint.setColor(color);

            pb.moveTo(x, y + h);
            pb.lineTo(x, y + 1.6f * r);
            pb.cubicTo(x, y + 1.04f * r, x, y + 0.76f * r, x + 0.109f * r, y + 0.546f * r);
            pb.cubicTo(x + 0.205f * r, y + 0.358f * r, x + 0.358f * r, y + 0.205f * r, x + 0.546f * r, y + 0.109f * r);
            pb.cubicTo(x + 0.76f * r, y, x + 1.04f * r, y, x + 1.6f * r, y);
            pb.lineTo(x + w - 1.6f * r, y);
            pb.cubicTo(x + w - 1.04f * r, y, x + w - 0.76f * r, y, x + w - 0.546f * r, y + 0.109f * r);
            pb.cubicTo(x + w - 0.358f * r, y + 0.205f * r, x + w - 0.205f * r, y + 0.358f * r, x + w - 0.109f * r, y + 0.546f * r);
            pb.cubicTo(x + w, y + 0.76f * r, x + w, y + 1.04f * r, x + w, y + 1.6f * r);
            pb.lineTo(x + w, y + h);

            try (Path p = pb.build()) {
                canvas.drawPath(p, paint);
            }
        }
    }

    public static void drawBottomRoundedSquircle(Canvas canvas, float x, float y, float w, float h, float r, int color) {
        r = Math.min(w / 3.2f, Math.min(h / 3.2f, r));
        try (PathBuilder pb = new PathBuilder(); Paint paint = new Paint()) {
            paint.setAntiAlias(true);
            paint.setColor(color);

            pb.moveTo(x, y);
            pb.lineTo(x + w, y);
            pb.lineTo(x + w, y + h - 1.6f * r);
            pb.cubicTo(x + w, y + h - 1.04f * r, x + w, y + h - 0.76f * r, x + w - 0.109f * r, y + h - 0.546f * r);
            pb.cubicTo(x + w - 0.205f * r, y + h - 0.358f * r, x + w - 0.358f * r, y + h - 0.205f * r, x + w - 0.546f * r, y + h - 0.109f * r);
            pb.cubicTo(x + w - 0.76f * r, y + h, x + w - 1.04f * r, y + h, x + w - 1.6f * r, y + h);
            pb.lineTo(x + 1.6f * r, y + h);
            pb.cubicTo(x + 1.04f * r, y + h, x + 0.76f * r, y + h, x + 0.546f * r, y + h - 0.109f * r);
            pb.cubicTo(x + 0.358f * r, y + h - 0.205f * r, x + 0.205f * r, y + h - 0.358f * r, x + 0.109f * r, y + h - 0.546f * r);
            pb.cubicTo(x, y + h - 0.76f * r, x, y + h - 1.04f * r, x, y + h - 1.6f * r);
            pb.closePath();

            try (Path p = pb.build()) {
                canvas.drawPath(p, paint);
            }
        }
    }

    public static void drawCircle(Canvas canvas, float x, float y, float r, int color) {
        try (Paint paint = new Paint()) {
            paint.setAntiAlias(true);
            paint.setColor(color);
            canvas.drawCircle(x, y, r, paint);
        }
    }

    /**
     * 四角 squircle（超椭圆/连续圆角矩形，Nitro SkiaRenderEngine.drawSquircle 等价）。
     * 曲线系数与 drawTopRoundedSquircle/drawBottomRoundedSquircle 一致（iOS 连续圆角）。
     */
    public static void drawSquircle(Canvas canvas, float x, float y, float w, float h, float r, int color) {
        try (Path p = squirclePath(x, y, w, h, r); Paint paint = new Paint()) {
            paint.setAntiAlias(true);
            paint.setColor(color);
            canvas.drawPath(p, paint);
        }
    }

    /** 四角 squircle + Paint 定制（阴影/发光等，Nitro drawSquircle(x,y,w,h,r,color,paintConsumer) 等价） */
    public static void drawSquircle(Canvas canvas, float x, float y, float w, float h, float r, int color,
                                    java.util.function.Consumer<Paint> paintCustomizer) {
        try (Path p = squirclePath(x, y, w, h, r); Paint paint = new Paint()) {
            paint.setAntiAlias(true);
            paint.setColor(color);
            if (paintCustomizer != null) paintCustomizer.accept(paint);
            canvas.drawPath(p, paint);
        }
    }

    /** 构建 squircle Path（调用方负责 close；r 上限 = min(w,h)/3.2） */
    public static Path squirclePath(float x, float y, float w, float h, float r) {
        r = Math.min(w / 3.2f, Math.min(h / 3.2f, r));
        try (PathBuilder pb = new PathBuilder()) {
            // 左边
            pb.moveTo(x, y + 1.6f * r);
            pb.lineTo(x, y + h - 1.6f * r);
            // 左下角
            pb.cubicTo(x, y + h - 1.04f * r, x, y + h - 0.76f * r, x + 0.109f * r, y + h - 0.546f * r);
            pb.cubicTo(x + 0.205f * r, y + h - 0.358f * r, x + 0.358f * r, y + h - 0.205f * r, x + 0.546f * r, y + h - 0.109f * r);
            pb.cubicTo(x + 0.76f * r, y + h, x + 1.04f * r, y + h, x + 1.6f * r, y + h);
            // 下边
            pb.lineTo(x + w - 1.6f * r, y + h);
            // 右下角
            pb.cubicTo(x + w - 1.04f * r, y + h, x + w - 0.76f * r, y + h, x + w - 0.546f * r, y + h - 0.109f * r);
            pb.cubicTo(x + w - 0.358f * r, y + h - 0.205f * r, x + w - 0.205f * r, y + h - 0.358f * r, x + w - 0.109f * r, y + h - 0.546f * r);
            pb.cubicTo(x + w, y + h - 0.76f * r, x + w, y + h - 1.04f * r, x + w, y + h - 1.6f * r);
            // 右边
            pb.lineTo(x + w, y + 1.6f * r);
            // 右上角
            pb.cubicTo(x + w, y + 1.04f * r, x + w, y + 0.76f * r, x + w - 0.109f * r, y + 0.546f * r);
            pb.cubicTo(x + w - 0.205f * r, y + 0.358f * r, x + w - 0.358f * r, y + 0.205f * r, x + w - 0.546f * r, y + 0.109f * r);
            pb.cubicTo(x + w - 0.76f * r, y, x + w - 1.04f * r, y, x + w - 1.6f * r, y);
            // 上边
            pb.lineTo(x + 1.6f * r, y);
            // 左上角
            pb.cubicTo(x + 1.04f * r, y, x + 0.76f * r, y, x + 0.546f * r, y + 0.109f * r);
            pb.cubicTo(x + 0.358f * r, y + 0.205f * r, x + 0.205f * r, y + 0.358f * r, x + 0.109f * r, y + 0.546f * r);
            pb.cubicTo(x, y + 0.76f * r, x, y + 1.04f * r, x, y + 1.6f * r);
            pb.closePath();
            return pb.build();
        }
    }

    /** squircle clip（Nitro Watermark Anby clipPath(drawSquircle(...)) 用法等价） */
    public static void clipSquircle(Canvas canvas, float x, float y, float w, float h, float r, ClipMode mode) {
        try (Path p = squirclePath(x, y, w, h, r)) {
            canvas.clipPath(p, mode, true);
        }
    }

    public static void drawString(Canvas canvas, String text, float x, float y, Font font, int color) {
        if (font == null) return;
        try (Paint paint = new Paint()) {
            paint.setColor(color);
            canvas.drawString(text, x, y, font, paint);
        }
    }

    public static void drawCenteredString(Canvas canvas, String text, float x, float y, Font font, int color) {
        if (font == null) return;
        float width = font.measureTextWidth(text);
        float textHeight = font.getMetrics().getCapHeight();
        drawString(canvas, text, x - width / 2f, y + textHeight / 2f, font, color);
    }

    public static void drawRRect(Canvas canvas, float x, float y, float w, float h, float r, Color color) {
        drawRRect(canvas, x, y, w, h, r, color.getRGB());
    }

    public static void drawShadow(Canvas canvas, float x, float y, float w, float h, float r) {
        try (Paint paint = new Paint()) {
            paint.setColor(new Color(0, 0, 0, 120).getRGB());
            paint.setImageFilter(ImageFilter.makeBlur(2.5f, 2.5f, FilterTileMode.DECAL));
            canvas.save();
            clipRRect(canvas, x, y, w, h, r, ClipMode.DIFFERENCE, false);
            canvas.drawRRect(RRect.makeXYWH(x, y, w, h, r), paint);
            canvas.restore();
        }
    }

    public static void clipRRect(Canvas canvas, float x, float y, float w, float h, float r, ClipMode mode) {
        clipRRect(canvas, x, y, w, h, r, mode, true);
    }

    /**
     * @param antialias AA clip。注意：AA clip + ImageFilter（柔影挖空等）会走离屏合成，
     *                  在挖空边缘产生 1px 白色亮边（fringe）——阴影光晕用途必须传 false
     *                  （光晕本身经过模糊，关 AA 无可见差异）。
     */
    public static void clipRRect(Canvas canvas, float x, float y, float w, float h, float r, ClipMode mode, boolean antialias) {
        try (PathBuilder pb = new PathBuilder(); Path path = pb.addRRect(RRect.makeXYWH(x, y, w, h, r)).build()) {
            canvas.clipPath(path, mode, antialias);
        }
    }

    public static float getStringWidth(String text, Font font) {
        if (text == null || text.isEmpty()) return 0;
        StringBuilder cleanText = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '§' && i + 1 < text.length()) {
                i++;
            } else {
                cleanText.append(c);
            }
        }
        return font.measureTextWidth(cleanText.toString());
    }

    public static int multiplyAlpha(int color, float alpha) {
        return com.eastern.util.ColorUtils.applyAlpha(color, alpha);
    }
}
