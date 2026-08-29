package com.eastern.gui.mainmenu;

import com.eastern.Eastern;
import com.eastern.gui.mainmenu.background.BackgroundManager;
import com.eastern.util.ColorUtils;
import com.eastern.util.skia.BlurUtil;
import com.eastern.util.video.VideoPlaybackUtil;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Image;
import io.github.humbleui.skija.ImageFilter;
import io.github.humbleui.skija.ImageInfo;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.FilterTileMode;
import io.github.humbleui.skija.SamplingMode;
import io.github.humbleui.skija.Surface;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;
import net.minecraft.client.MinecraftClient;

import java.io.File;
import java.nio.file.Files;

// 主菜单系屏幕共享的背景系统：图片/视频背景 + 鼠标视差 + 预缩放模糊层（玻璃质感取景用）
// 逻辑与 TitleRenderer 保持一致，供 EasternWorldScreen / EasternMultiplayerScreen 复用
public class MenuBackground {

    private Image bgImage;
    private Image blurredBgImage;
    private Image videoFrameImage;
    private boolean videoBackgroundActive = false;
    private final VideoPlaybackUtil videoPlayer = new VideoPlaybackUtil();

    private Image prescaledBg = null;
    private Image prescaledBlur = null;
    private int cachedFbW = -1;
    private int cachedFbH = -1;

    public static final float PARALLAX = 45f;
    private static final float PAD = 30f;
    private static final float BACKGROUND_ZOOM = 1.08f;
    public static final float GLASS_BLUR_SIGMA = 20f;

    private float lastDx = 0f, lastDy = 0f;

    // 视频性能优化：帧上传节流 + 低清模糊缓存
    private long lastFrameUploadMs = 0L;
    private Image videoBlurCache = null;
    private long videoBlurCacheMs = 0L;

    private boolean loaded = false;
    private boolean firstDrawLogged = false;

    // 跨屏幕共享的单例：避免每次切屏都重新读盘 + 模糊 + 预缩放（曾是切屏卡顿的根因）
    private static MenuBackground shared;

    public static synchronized MenuBackground shared() {
        if (shared == null) shared = new MenuBackground();
        return shared;
    }

    public static synchronized void release() {
        if (shared != null) {
            shared.dispose();
            shared = null;
        }
    }

    public void init() {
        BackgroundManager.init();
        if (!loaded) {
            reload();
            loaded = true;
        }
    }

    public void reload() {
        File bgFile = BackgroundManager.getCurrentBackground();
        closeAll();
        // 必须失效预缩放缓存尺寸：否则 prescaledBg 被清空后
        // draw() 里 cachedFbW==w 仍成立，永远不触发 rebuild → 黑屏
        cachedFbW = -1;
        cachedFbH = -1;

        Eastern.logger.info("[MenuBackground] reload: file={}, exists={}, isVideo={}",
                bgFile.getAbsolutePath(), bgFile.exists(), VideoPlaybackUtil.isVideoFile(bgFile));

        if (bgFile != null && bgFile.exists()) {
            if (VideoPlaybackUtil.isVideoFile(bgFile)) {
                videoFrameImage = VideoPlaybackUtil.loadVideoThumbnail(bgFile);
                int[] fbSize = getCurrentFramebufferSize();
                videoPlayer.play(bgFile, fbSize[0], fbSize[1]);
                videoBackgroundActive = true;
            } else {
                try {
                    byte[] data = Files.readAllBytes(bgFile.toPath());
                    bgImage = Image.makeDeferredFromEncodedBytes(data);

                    if (bgImage != null) {
                        try (Surface surf = Surface.makeRaster(
                                ImageInfo.makeN32Premul(bgImage.getWidth(), bgImage.getHeight()))) {
                            Canvas c = surf.getCanvas();
                            try (Paint p = new Paint();
                                 ImageFilter blur = ImageFilter.makeBlur(45f, 45f, FilterTileMode.CLAMP)) {
                                p.setImageFilter(blur);
                                c.drawImage(bgImage, 0, 0, p);
                            }
                            blurredBgImage = surf.makeImageSnapshot();
                        }
                    }
                } catch (Exception e) {
                    Eastern.logger.error("Failed to process background", e);
                }
            }
        }
    }

    private void closeAll() {
        if (bgImage != null) {
            bgImage.close();
            bgImage = null;
        }
        if (blurredBgImage != null) {
            blurredBgImage.close();
            blurredBgImage = null;
        }
        if (prescaledBg != null) {
            prescaledBg.close();
            prescaledBg = null;
        }
        if (prescaledBlur != null) {
            prescaledBlur.close();
            prescaledBlur = null;
        }
        if (videoFrameImage != null) {
            videoFrameImage.close();
            videoFrameImage = null;
        }
        if (videoBlurCache != null) {
            videoBlurCache.close();
            videoBlurCache = null;
        }
        videoPlayer.stop();
        videoBackgroundActive = false;
    }

    public void dispose() {
        closeAll();
        videoPlayer.close();
        loaded = false;
        firstDrawLogged = false;
        cachedFbW = -1;
        cachedFbH = -1;
    }

    // 绘制完整背景（含暗色蒙版），并在内部记录视差偏移供玻璃层使用
    public void draw(Canvas canvas, float w, float h, double mouseX, double mouseY, float overlayAlpha) {
        if (!firstDrawLogged) {
            Eastern.logger.info("[MenuBackground] draw() first frame: videoActive={}, frame={}, prescaled={}",
                    videoBackgroundActive, videoFrameImage != null, prescaledBg != null);
            firstDrawLogged = true;
        }

        if (videoBackgroundActive) {
            updateVideoFrame((int) w, (int) h);
            lastDx = 0f;
            lastDy = 0f;
        } else {
            if ((int) w != cachedFbW || (int) h != cachedFbH) {
                rebuildScaledImages(w, h);
            }
            lastDx = (float) -((mouseX / w - 0.5) * PARALLAX);
            lastDy = (float) -((mouseY / h - 0.5) * PARALLAX);
        }

        Paint fillPaint = new Paint();
        if (videoBackgroundActive && videoFrameImage != null) {
            drawScaledBackground(canvas, videoFrameImage, w, h, lastDx, lastDy);
            fillPaint.setColor(ColorUtils.applyAlpha(0xFF000000, 0.35f * overlayAlpha));
            canvas.drawRect(Rect.makeWH(w, h), fillPaint);
        } else if (prescaledBg != null) {
            canvas.drawImage(prescaledBg, -PAD + lastDx, -PAD + lastDy);
            fillPaint.setColor(ColorUtils.applyAlpha(0xFF000000, 0.35f * overlayAlpha));
            canvas.drawRect(Rect.makeWH(w, h), fillPaint);
        } else {
            canvas.clear(0xFF0A0A12);
        }
        fillPaint.close();
    }

    public float getDx() {
        return lastDx;
    }

    public float getDy() {
        return lastDy;
    }

    public boolean isVideoBackgroundActive() {
        return videoBackgroundActive;
    }

    // 在圆角裁剪区域内绘制背景模糊层（玻璃质感）
    public void drawBackdropBlurClipped(Canvas canvas, float x, float y, float w, float h, float radius,
                                        float alpha, double mouseX, double mouseY, float fbW, float fbH) {
        if (canvas == null || alpha <= 0.01f || w <= 0f || h <= 0f) return;

        float dx = (float) -((mouseX / fbW - 0.5) * PARALLAX);
        float dy = (float) -((mouseY / fbH - 0.5) * PARALLAX);

        canvas.save();
        canvas.clipRRect(RRect.makeXYWH(x, y, w, h, radius), true);
        drawBackdropBlurLayer(canvas, alpha, dx, dy, fbW, fbH);
        canvas.restore();
    }

    public void drawBackdropBlurLayer(Canvas canvas, float alpha, float dx, float dy, float fbW, float fbH) {
        if (alpha <= 0.01f) return;

        if (videoBackgroundActive && videoFrameImage != null) {
            // 视频模式：用低清模糊缓存（1/4 分辨率 + 250ms 刷新）
            // 之前每帧对全尺寸帧做 BlurUtil 模糊 × N 个面板/按钮，是视频壁纸巨卡的根因
            Image cache = ensureVideoBlurCache();
            if (cache == null) return;
            Rect dst = computeScaledBackgroundDestination(videoFrameImage, fbW, fbH, dx, dy);
            if (dst == null) return;
            try (Paint p = new Paint()) {
                p.setAlphaf(alpha);
                canvas.drawImageRect(cache,
                        Rect.makeWH(cache.getWidth(), cache.getHeight()),
                        dst,
                        SamplingMode.LINEAR, p, true);
            }
            return;
        }

        if (prescaledBlur != null) {
            try (Paint p = new Paint()) {
                p.setAlphaf(alpha);
                canvas.drawImage(prescaledBlur, -PAD + dx, -PAD + dy, p);
            }
        }
    }

    // 生成/刷新视频帧的低清模糊缓存（仅 250ms 一次，成本可忽略）
    private Image ensureVideoBlurCache() {
        if (videoFrameImage == null) return null;
        long now = System.currentTimeMillis();
        if (videoBlurCache != null && now - videoBlurCacheMs < 250L) {
            return videoBlurCache;
        }

        try {
            int cacheW = Math.max(64, videoFrameImage.getWidth() / 4);
            int cacheH = Math.max(64, videoFrameImage.getHeight() / 4);
            try (Surface surf = Surface.makeRaster(ImageInfo.makeN32Premul(cacheW, cacheH));
                 ImageFilter blur = ImageFilter.makeBlur(GLASS_BLUR_SIGMA / 4f, GLASS_BLUR_SIGMA / 4f, FilterTileMode.CLAMP)) {
                Canvas c = surf.getCanvas();
                try (Paint p = new Paint()) {
                    p.setImageFilter(blur);
                    c.drawImageRect(videoFrameImage,
                            Rect.makeWH(videoFrameImage.getWidth(), videoFrameImage.getHeight()),
                            Rect.makeWH(cacheW, cacheH),
                            SamplingMode.LINEAR, p, true);
                }
                if (videoBlurCache != null) videoBlurCache.close();
                videoBlurCache = surf.makeImageSnapshot();
                videoBlurCacheMs = now;
            }
        } catch (Exception e) {
            Eastern.logger.warn("[MenuBackground] video blur cache failed: {}", e.getMessage());
        }
        return videoBlurCache;
    }

    private void updateVideoFrame(int fbW, int fbH) {
        videoPlayer.ensureDecodeSize(fbW, fbH);
        VideoPlaybackUtil.RawFrame rawFrame = videoPlayer.pollLatestFrame();
        if (rawFrame == null) return;

        // 帧上传节流至 ~30fps：跳过的帧直接丢弃，省掉每帧 3.5MB 的 Image 拷贝
        long now = System.currentTimeMillis();
        if (now - lastFrameUploadMs < 33L) return;

        Image nextFrame = VideoPlaybackUtil.toSkiaImage(rawFrame);
        if (nextFrame == null) return;

        if (videoFrameImage != null) {
            videoFrameImage.close();
        }
        videoFrameImage = nextFrame;
        lastFrameUploadMs = now;
    }

    private void rebuildScaledImages(float fbW, float fbH) {
        if (prescaledBg != null) {
            prescaledBg.close();
            prescaledBg = null;
        }
        if (prescaledBlur != null) {
            prescaledBlur.close();
            prescaledBlur = null;
        }

        int targetW = (int) (fbW + PAD * 2);
        int targetH = (int) (fbH + PAD * 2);

        prescaledBg = prescale(bgImage, fbW, fbH, targetW, targetH);
        prescaledBlur = prescale(blurredBgImage, fbW, fbH, targetW, targetH);

        cachedFbW = (int) fbW;
        cachedFbH = (int) fbH;
    }

    private Image prescale(Image src, float fbW, float fbH, int targetW, int targetH) {
        if (src == null) return null;
        try (Surface surf = Surface.makeRaster(ImageInfo.makeN32Premul(targetW, targetH))) {
            Canvas c = surf.getCanvas();
            float scale = Math.max(fbW / src.getWidth(), fbH / src.getHeight()) * BACKGROUND_ZOOM;
            float sw = src.getWidth() * scale;
            float sh = src.getHeight() * scale;
            float ox = (targetW - sw) / 2f;
            float oy = (targetH - sh) / 2f;
            c.drawImageRect(src,
                    Rect.makeWH(src.getWidth(), src.getHeight()),
                    Rect.makeXYWH(ox, oy, sw, sh),
                    SamplingMode.LINEAR, null, true);
            return surf.makeImageSnapshot();
        } catch (Exception e) {
            Eastern.logger.error("Failed to prescale image", e);
            return null;
        }
    }

    private void drawScaledBackground(Canvas canvas, Image image, float fbW, float fbH, float dx, float dy) {
        if (image == null) return;

        Rect dst = computeScaledBackgroundDestination(image, fbW, fbH, dx, dy);
        if (dst == null) return;

        canvas.drawImageRect(
                image,
                Rect.makeWH(image.getWidth(), image.getHeight()),
                dst,
                SamplingMode.LINEAR,
                null,
                true
        );
    }

    private Rect computeScaledBackgroundDestination(Image image, float fbW, float fbH, float dx, float dy) {
        if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0) return null;

        float targetW = fbW + PAD * 2f;
        float targetH = fbH + PAD * 2f;

        float scale = Math.max(fbW / image.getWidth(), fbH / image.getHeight()) * BACKGROUND_ZOOM;
        float sw = image.getWidth() * scale;
        float sh = image.getHeight() * scale;
        float ox = (targetW - sw) / 2f;
        float oy = (targetH - sh) / 2f;
        return Rect.makeXYWH(-PAD + ox + dx, -PAD + oy + dy, sw, sh);
    }

    private int[] getCurrentFramebufferSize() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null && client.getWindow() != null) {
            return new int[]{
                    Math.max(1, client.getWindow().getFramebufferWidth()),
                    Math.max(1, client.getWindow().getFramebufferHeight())
            };
        }
        return new int[]{1280, 720};
    }
}
