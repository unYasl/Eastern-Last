package com.eastern.util.skia;

import io.github.humbleui.skija.*;
import io.github.humbleui.types.Rect;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public final class BlurUtil {
    private static int backbufferCopyTextureId;
    private static int backbufferCopyWidth = -1;
    private static int backbufferCopyHeight = -1;

    private static int captureFbo;
    private static int captureTex;
    private static int captureFboW = -1;
    private static int captureFboH = -1;
    private static ByteBuffer pixelBuffer;
    private static int pixelBufferSize;

    private BlurUtil() {
    }

    public static void drawBlurredImage(Canvas canvas, Image image, Rect src, Rect dst, float blurSigma, float alpha) {
        if (canvas == null || image == null || src == null || dst == null) return;
        if (dst.getWidth() <= 0f || dst.getHeight() <= 0f) return;

        float clampedAlpha = Math.max(0f, Math.min(1f, alpha));
        if (clampedAlpha <= 0.001f) return;

        try (Paint paint = new Paint()) {
            paint.setAlphaf(clampedAlpha);
            if (blurSigma > 0.01f) {
                try (ImageFilter blur = ImageFilter.makeBlur(blurSigma, blurSigma, FilterTileMode.CLAMP)) {
                    paint.setImageFilter(blur);
                    canvas.drawImageRect(image, src, dst, SamplingMode.LINEAR, paint, true);
                }
            } else {
                canvas.drawImageRect(image, src, dst, SamplingMode.LINEAR, paint, true);
            }
        }
    }

    public static void drawBlurredSurfaceSnapshot(Canvas canvas, Surface sourceSurface, Rect dst, float blurSigma, float alpha) {
        if (canvas == null || sourceSurface == null || dst == null) return;

        int copyWidth = Math.max(1, Math.round(dst.getWidth()));
        int copyHeight = Math.max(1, Math.round(dst.getHeight()));
        Rect copyDst = Rect.makeXYWH(0f, 0f, copyWidth, copyHeight);

        try (Image sourceSnapshot = sourceSurface.makeImageSnapshot();
             Surface copySurface = Surface.makeRaster(ImageInfo.makeN32Premul(copyWidth, copyHeight))) {
            if (sourceSnapshot == null || sourceSnapshot.isClosed() || copySurface == null) return;

            Rect sourceRect = Rect.makeWH(sourceSnapshot.getWidth(), sourceSnapshot.getHeight());
            copySurface.getCanvas().drawImageRect(sourceSnapshot, sourceRect, copyDst, SamplingMode.LINEAR, null, true);

            try (Image detachedSnapshot = copySurface.makeImageSnapshot()) {
                if (detachedSnapshot == null || detachedSnapshot.isClosed()) return;
                Rect detachedSrc = Rect.makeWH(detachedSnapshot.getWidth(), detachedSnapshot.getHeight());
                drawBlurredImage(canvas, detachedSnapshot, detachedSrc, dst, blurSigma, alpha);
            }
        }
    }

    public static void drawBlurredBackbuffer(Canvas canvas, int width, int height, float blurSigma, float alpha) {
        if (canvas == null || width <= 0 || height <= 0) return;
        if (alpha <= 0.001f) return;

        try (Image captured = captureBackbuffer(width, height)) {
            drawCapturedBackbuffer(canvas, captured, width, height, blurSigma, alpha);
        }
    }

    /**
     * 捕获当前 backbuffer（半分辨率 GL 快照，BGRA→RGBA / 行序为 GL 底朝上）。
     * 同一帧内可多处复用（一次 glReadPixels），调用方负责 close。
     */
    public static Image captureBackbuffer(int width, int height) {
        if (width <= 0 || height <= 0) return null;

        int capW = Math.max(1, width / 2);
        int capH = Math.max(1, height / 2);

        if (!ensureCaptureFbo(capW, capH)) return null;

        int prevReadFbo = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int prevDrawFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);

        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, 0);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, captureFbo);
        GL30.glBlitFramebuffer(0, 0, width, height, 0, 0, capW, capH, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);

        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, captureFbo);
        GL11.glReadBuffer(GL30.GL_COLOR_ATTACHMENT0);

        int needed = capW * capH * 4;
        if (pixelBuffer == null || pixelBufferSize < needed) {
            pixelBuffer = ByteBuffer.allocateDirect(needed).order(ByteOrder.LITTLE_ENDIAN);
            pixelBufferSize = needed;
        }
        pixelBuffer.clear();
        GL11.glReadPixels(0, 0, capW, capH, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixelBuffer);

        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevReadFbo);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDrawFbo);

        ImageInfo info = ImageInfo.makeN32Premul(capW, capH);
        byte[] pixels = new byte[needed];
        pixelBuffer.rewind();
        pixelBuffer.get(pixels);
        for (int i = 0; i < pixels.length; i += 4) {
            byte r = pixels[i];
            pixels[i] = pixels[i + 2];
            pixels[i + 2] = r;
            pixels[i + 3] = (byte) 255;
        }
        try {
            return Image.makeRasterFromBytes(info, pixels, (long) capW * 4);
        } catch (Exception ignored) {
            return null;
        }
    }

    /**
     * 绘制 {@link #captureBackbuffer} 的快照：物理坐标全屏铺满（内部 Y 翻转 + blur filter）。
     * 调用方可先 clip 圆角/矩形区域实现局部 backdrop blur；clip 在 device 空间跨 resetMatrix 生效。
     */
    public static void drawCapturedBackbuffer(Canvas canvas, Image captured, int width, int height,
                                              float blurSigma, float alpha) {
        if (canvas == null || captured == null || captured.isClosed() || width <= 0 || height <= 0) return;

        float halfSigma = Math.max(0.5f, blurSigma * 0.5f);
        try (ImageFilter blurFilter = ImageFilter.makeBlur(halfSigma, halfSigma, FilterTileMode.CLAMP);
             Paint paint = new Paint()) {
            paint.setImageFilter(blurFilter);
            paint.setAlphaf(Math.min(1f, Math.max(0f, alpha)));

            canvas.save();
            canvas.resetMatrix();
            canvas.translate(0f, height);
            canvas.scale(1f, -1f);
            Rect src = Rect.makeXYWH(0, 0, captured.getWidth(), captured.getHeight());
            Rect dst = Rect.makeXYWH(0, 0, width, height);
            canvas.drawImageRect(captured, src, dst, SamplingMode.LINEAR, paint, true);
            canvas.restore();
        } catch (Exception ignored) {
        }
    }

    private static boolean ensureCaptureFbo(int w, int h) {
        if (captureFboW == w && captureFboH == h && captureFbo != 0) return true;

        if (captureFbo != 0) {
            GL30.glDeleteFramebuffers(captureFbo);
            captureFbo = 0;
        }
        if (captureTex != 0) {
            GL11.glDeleteTextures(captureTex);
            captureTex = 0;
        }

        try {
            captureTex = GL11.glGenTextures();
            int prevTex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, captureTex);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0,
                    GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex);

            captureFbo = GL30.glGenFramebuffers();
            int prevFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, captureFbo);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
                    GL11.GL_TEXTURE_2D, captureTex, 0);
            boolean ok = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) == GL30.GL_FRAMEBUFFER_COMPLETE;
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, prevFbo);
            if (!ok) return false;
        } catch (Exception ignored) {
            return false;
        }

        captureFboW = w;
        captureFboH = h;
        return true;
    }

    private static void ensureBackbufferCopyTexture(int width, int height) {
        if (backbufferCopyTextureId == 0) backbufferCopyTextureId = GL11.glGenTextures();
        if (backbufferCopyTextureId == 0) return;
        if (width == backbufferCopyWidth && height == backbufferCopyHeight) return;

        GL11.glBindTexture(GL11.GL_TEXTURE_2D, backbufferCopyTextureId);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, width, height, 0,
                GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);

        backbufferCopyWidth = width;
        backbufferCopyHeight = height;
    }
}
