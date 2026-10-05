package com.eastern.util.skia;

import io.github.humbleui.skija.*;
import io.github.humbleui.types.Rect;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

// 背景模糊：先把屏幕/后缓冲抓成快照，再套高斯滤镜画回，磨砂玻璃效果都靠它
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

    private static Data sharedCaptureData;
    private static int sharedCapW = -1;
    private static int sharedCapH = -1;
    private static int sharedFrameW = -1;
    private static int sharedFrameH = -1;
    private static boolean sharedCaptureValid = false;
    private static byte[] readbackPixels;

    private static final java.util.Map<Float, ImageFilter> BLUR_FILTER_CACHE = new java.util.HashMap<>();

    private BlurUtil() {
    }

    public static void beginFrame() {
        sharedCaptureValid = false;
    }

    public static void drawBlurredImage(Canvas canvas, Image image, Rect src, Rect dst,
                                        float blurSigma, float alpha) {
        if (canvas == null || image == null || src == null || dst == null) return;
        if (dst.getWidth() <= 0f || dst.getHeight() <= 0f) return;

        float clampedAlpha = Math.max(0f, Math.min(1f, alpha));
        if (clampedAlpha <= 0.001f) return;

        try (Paint paint = new Paint()) {
            paint.setAlphaf(clampedAlpha);
            if (blurSigma > 0.01f) {
                ImageFilter blur = BLUR_FILTER_CACHE.computeIfAbsent(blurSigma, s -> {
                    try {
                        return ImageFilter.makeBlur(s, s, FilterTileMode.CLAMP);
                    } catch (Exception e) {
                        return null;
                    }
                });
                if (blur != null) {
                    paint.setImageFilter(blur);
                }
                canvas.drawImageRect(image, src, dst, SamplingMode.LINEAR, paint, true);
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


    public static Image captureBackbuffer(int width, int height) {
        if (width <= 0 || height <= 0) return null;

        if (sharedCaptureValid && sharedCaptureData != null && sharedFrameW == width && sharedFrameH == height) {
            return makeSharedImage();
        }

        int capW = Math.max(1, width / 4);
        int capH = Math.max(1, height / 4);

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

        GL11.glReadPixels(0, 0, capW, capH, GL12.GL_BGRA, GL11.GL_UNSIGNED_BYTE, pixelBuffer);

        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevReadFbo);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDrawFbo);

        if (readbackPixels == null || readbackPixels.length < needed) {
            readbackPixels = new byte[needed];
        }
        byte[] pixels = readbackPixels;
        pixelBuffer.rewind();
        pixelBuffer.get(pixels, 0, needed);

        for (int i = 3; i < needed; i += 4) {
            pixels[i] = (byte) 255;
        }

        Data newData;
        try {
            newData = Data.makeFromBytes(pixels, 0, needed);
        } catch (Exception ignored) {
            return null;
        }
        if (sharedCaptureData != null) {
            sharedCaptureData.close();
        }
        sharedCaptureData = newData;
        sharedCapW = capW;
        sharedCapH = capH;
        sharedFrameW = width;
        sharedFrameH = height;
        sharedCaptureValid = true;
        return makeSharedImage();
    }

    private static Image makeSharedImage() {
        if (sharedCaptureData == null) return null;
        try {
            ImageInfo info = ImageInfo.makeN32Premul(sharedCapW, sharedCapH);
            return Image.makeRasterFromData(info, sharedCaptureData, (long) sharedCapW * 4);
        } catch (Exception ignored) {
            return null;
        }
    }

    public static void drawCapturedBackbuffer(Canvas canvas, Image captured, int width, int height,
                                              float blurSigma, float alpha) {
        if (canvas == null || captured == null || captured.isClosed() || width <= 0 || height <= 0) return;

        float scaledSigma = Math.max(0.5f, blurSigma * 0.25f);
        try (ImageFilter blurFilter = ImageFilter.makeBlur(scaledSigma, scaledSigma, FilterTileMode.CLAMP);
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