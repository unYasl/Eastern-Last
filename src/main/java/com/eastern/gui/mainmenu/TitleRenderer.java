package com.eastern.gui.mainmenu;

import com.eastern.Eastern;
import com.eastern.gui.mainmenu.background.BackgroundManager;
import com.eastern.gui.startup.StartupOverlayManager;
import com.eastern.util.ColorUtils;
import com.eastern.util.MathUtil;
import com.eastern.util.ThemeColorUtil;
import com.eastern.util.font.Icon;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.skia.BlurUtil;
import com.eastern.util.skia.SkiaRenderer;
import com.eastern.util.video.VideoPlaybackUtil;
import io.github.humbleui.skija.*;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;
import net.minecraft.client.MinecraftClient;

import java.io.File;
import java.nio.file.Files;

import static com.eastern.util.UiMathUtil.easeOutCubic;

public class TitleRenderer {

    public enum ButtonType {
        SINGLEPLAYER("Singleplayer", Icon.PERSON),
        MULTIPLAYER("Multiplayer", Icon.GROUPS),
        STORE("Store", Icon.STORE),
        OPTIONS("Settings", Icon.SETTINGS),
        QUIT("Quit Game", Icon.POWER_SETTINGS_NEW);

        final String label;
        final String icon;

        ButtonType(String label, String icon) {
            this.label = label;
            this.icon = icon;
        }
    }

    private static final ButtonType[] BUTTON_TYPES = ButtonType.values();

    private Image bgImage;
    private Image blurredBgImage;
    private Image avatarImage;
    private Image videoFrameImage;
    private boolean videoBackgroundActive = false;
    private final VideoPlaybackUtil videoPlayer = new VideoPlaybackUtil();

    private Image prescaledBg = null;
    private Image prescaledBlur = null;
    private int cachedFbW = -1;
    private int cachedFbH = -1;

    private static final float PARALLAX = 45f;
    private static final float PAD = 30f;
    private static final float BACKGROUND_ZOOM = 1.08f;
    private static final float DYNAMIC_GLASS_BLUR_SIGMA = 20f;

    private final Rect[] buttonRects = new Rect[BUTTON_TYPES.length];
    private final float[] hoverProgress = new float[BUTTON_TYPES.length];
    private Rect userCardRect;
    private Rect backgroundBtnRect;
    private float userCardHover = 0f;
    private long lastFrameTime = System.currentTimeMillis();

    private Font titleFont;
    private Font nameFont;
    private Font subtitleFont;
    private Font iconFont;
    private Font smallIconFont;
    private Font labelFont;
    private Font avatarIconFont;

    private float[] btnIconWidths;
    private float[] btnTotalWidths;
    private float iconCapHeight;
    private float labelCapHeight;

    private final Paint fillPaint = new Paint();
    private final Paint strokePaint = new Paint();

    private static final float DOCK_WIDTH = 1320f;
    private static final float DOCK_HEIGHT = 100f;
    private static final float DOCK_LEFT_MARGIN = 40f;
    private static final float DOCK_FLOATING_Y = 60f;
    private static final float USER_CARD_W = 320f;
    private static final float USER_CARD_H = 96f;
    private static final int DOCK_BG = 0x9908080A;
    private static final int BTN_BASE = 0xE61A1A1C;

    private boolean bgLoaded;

    public void init() {
        BackgroundManager.init();
        if (!bgLoaded) {
            reloadBackground();
            updateAvatar();
            bgLoaded = true;
        }

        strokePaint.setMode(PaintMode.STROKE);
        strokePaint.setStrokeWidth(2f);

        refreshFonts();
        lastFrameTime = System.currentTimeMillis();
    }

    public void reloadBackground() {
        File bgFile = BackgroundManager.getCurrentBackground();
        closeAll();

        Eastern.logger.info("[TitleRenderer] reloadBackground: file={}, exists={}, isVideo={}",
                bgFile.getAbsolutePath(), bgFile.exists(), VideoPlaybackUtil.isVideoFile(bgFile));

        if (bgFile != null && bgFile.exists()) {
            if (VideoPlaybackUtil.isVideoFile(bgFile)) {
                videoFrameImage = VideoPlaybackUtil.loadVideoThumbnail(bgFile);
                int[] fbSize = getCurrentFramebufferSize();
                Eastern.logger.info("[TitleRenderer] Starting video playback: {}x{}", fbSize[0], fbSize[1]);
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

        cachedFbW = -1;
        cachedFbH = -1;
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
        videoPlayer.stop();
        videoBackgroundActive = false;
        videoFrameLogged = false;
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
            float zoom = 1.08f;
            float scale = Math.max(fbW / src.getWidth(), fbH / src.getHeight()) * zoom;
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

    private void refreshFonts() {
        titleFont = SkiaFontManager.getMedium(76f);
        nameFont = SkiaFontManager.getMedium(22f);
        subtitleFont = SkiaFontManager.getRegular(14f);
        iconFont = SkiaFontManager.getIcon(30f);
        smallIconFont = SkiaFontManager.getIcon(24f);
        labelFont = SkiaFontManager.getMedium(24f);
        avatarIconFont = SkiaFontManager.getIcon(32f);

        if (iconFont != null && labelFont != null) {
            btnIconWidths = new float[BUTTON_TYPES.length];
            float[] btnLabelWidths = new float[BUTTON_TYPES.length];
            btnTotalWidths = new float[BUTTON_TYPES.length];
            for (int i = 0; i < BUTTON_TYPES.length; i++) {
                btnIconWidths[i] = iconFont.measureTextWidth(BUTTON_TYPES[i].icon);
                btnLabelWidths[i] = labelFont.measureTextWidth(BUTTON_TYPES[i].label);
                btnTotalWidths[i] = btnIconWidths[i] + 12f + btnLabelWidths[i];
            }
            iconCapHeight = iconFont.getMetrics().getCapHeight();
            labelCapHeight = labelFont.getMetrics().getCapHeight();
        }
    }

    public void updateAvatar() {
        try {
            if (avatarImage != null) avatarImage.close();
            String path = StartupOverlayManager.getUserAvatarPath();
            if (path != null && new File(path).exists()) {
                avatarImage = Image.makeDeferredFromEncodedBytes(
                        Files.readAllBytes(new File(path).toPath()));
            } else {
                avatarImage = null;
            }
        } catch (Exception e) {
            avatarImage = null;
        }
    }

    private boolean firstDrawLogged;

    public void draw(Canvas canvas, float w, float h, float anim, double mouseX, double mouseY, float uiAlpha) {
        long now = System.currentTimeMillis();
        float delta = Math.min((now - lastFrameTime) / 1000f, 0.1f);
        lastFrameTime = now;

        if (!firstDrawLogged) {
            Eastern.logger.info("[TitleRenderer] draw() first frame: videoActive={}, videoFrameImage={}, prescaledBg={}",
                    videoBackgroundActive, videoFrameImage != null, prescaledBg != null);
            firstDrawLogged = true;
        }

        canvas.clear(0xFF000000);

        if (videoBackgroundActive) {
            updateVideoFrame((int) w, (int) h);
        } else if ((int) w != cachedFbW || (int) h != cachedFbH) {
            rebuildScaledImages(w, h);
        }

        float dx, dy;
        if (videoBackgroundActive) {
            // skip parallax during video to avoid jitter
            dx = 0f;
            dy = 0f;
        } else {
            dx = (float) -((mouseX / w - 0.5) * PARALLAX);
            dy = (float) -((mouseY / h - 0.5) * PARALLAX);
        }

        if (videoBackgroundActive && videoFrameImage != null) {
            drawScaledBackground(canvas, videoFrameImage, w, h, dx, dy);
            fillPaint.setColor(ColorUtils.applyAlpha(0xFF000000, 0.15f * anim));
            canvas.drawRect(Rect.makeWH(w, h), fillPaint);
        } else if (prescaledBg != null) {
            canvas.drawImage(prescaledBg, -PAD + dx, -PAD + dy);

            float blurAlpha = 1f - uiAlpha;
            if (blurAlpha > 0.01f && prescaledBlur != null) {
                try (Paint p = new Paint()) {
                    p.setAlphaf(blurAlpha);
                    canvas.drawImage(prescaledBlur, -PAD + dx, -PAD + dy, p);
                }
            }

            fillPaint.setColor(ColorUtils.applyAlpha(0xFF000000, 0.15f * anim));
            canvas.drawRect(Rect.makeWH(w, h), fillPaint);
        } else {
            canvas.clear(0xFF0A0A0C);
        }

        if (uiAlpha <= 0.01f) return;

        float combinedAnim = anim * uiAlpha;

        float eased = easeOutCubic(anim);
        float dockY = MathUtil.lerp(eased, h + 50f, h - DOCK_HEIGHT - DOCK_FLOATING_Y) + (1f - uiAlpha) * 100f;
        float dockX = DOCK_LEFT_MARGIN;

        float cardX = DOCK_LEFT_MARGIN - (1f - uiAlpha) * 300f;

        drawUserCard(canvas, cardX, MathUtil.lerp(eased, -150f, 40f),
                combinedAnim, delta, dx, dy, mouseX, mouseY, w, h);

        if (titleFont != null) {
            SkiaRenderer.drawString(canvas, "EASTERN", DOCK_LEFT_MARGIN + 12f, dockY - 45f,
                    titleFont, ColorUtils.applyAlpha(0xFFFFFFFF, combinedAnim));
        }

        drawGlassRect(canvas, dockX, dockY, DOCK_WIDTH, DOCK_HEIGHT, 24f, DOCK_BG, dx, dy, uiAlpha, w, h);
        drawDockButtons(canvas, dockX, dockY, DOCK_WIDTH, DOCK_HEIGHT, combinedAnim, delta, mouseX, mouseY);

        float size = 52f;
        float btnX = w - size - 40f;
        float btnY = 40f;
        backgroundBtnRect = Rect.makeXYWH(btnX, btnY, size, size);
        boolean hover = backgroundBtnRect.contains((float) mouseX, (float) mouseY);

        drawCircularIconBtn(canvas, btnX, btnY, size, Icon.PALETTE, combinedAnim, hover, DOCK_BG, dx, dy, w, h);
    }

    private boolean videoFrameLogged;

    private void updateVideoFrame(int fbW, int fbH) {
        videoPlayer.ensureDecodeSize(fbW, fbH);
        VideoPlaybackUtil.RawFrame rawFrame = videoPlayer.pollLatestFrame();
        if (rawFrame == null) {
            if (!videoFrameLogged) {
                Eastern.logger.info("[TitleRenderer] updateVideoFrame: waiting for first frame...");
                videoFrameLogged = true;
            }
            return;
        }
        if (!videoFrameLogged) {
            Eastern.logger.info("[TitleRenderer] updateVideoFrame: got first frame {}x{}", rawFrame.width(), rawFrame.height());
            videoFrameLogged = true;
        }

        Image nextFrame = VideoPlaybackUtil.toSkiaImage(rawFrame);
        if (nextFrame == null) return;

        if (videoFrameImage != null) {
            videoFrameImage.close();
        }
        videoFrameImage = nextFrame;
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
        if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0) {
            return null;
        }

        float targetW = fbW + PAD * 2f;
        float targetH = fbH + PAD * 2f;

        float scale = Math.max(fbW / image.getWidth(), fbH / image.getHeight()) * BACKGROUND_ZOOM;
        float sw = image.getWidth() * scale;
        float sh = image.getHeight() * scale;
        float ox = (targetW - sw) / 2f;
        float oy = (targetH - sh) / 2f;
        return Rect.makeXYWH(-PAD + ox + dx, -PAD + oy + dy, sw, sh);
    }

    public void drawOverlayBackdropBlur(Canvas canvas, float x, float y, float w, float h, float radius,
                                        float alpha, double mouseX, double mouseY, float fbW, float fbH) {
        if (canvas == null || alpha <= 0.01f || w <= 0f || h <= 0f || fbW <= 0f || fbH <= 0f) {
            return;
        }

        float dx = (float) -((mouseX / fbW - 0.5) * PARALLAX);
        float dy = (float) -((mouseY / fbH - 0.5) * PARALLAX);

        canvas.save();
        canvas.clipRRect(RRect.makeXYWH(x, y, w, h, radius), true);
        drawBackdropBlurLayer(canvas, alpha, dx, dy, fbW, fbH);
        canvas.restore();
    }

    public boolean isVideoBackgroundActive() {
        return videoBackgroundActive;
    }

    private void drawBackdropBlurLayer(Canvas canvas, float alpha, float dx, float dy, float fbW, float fbH) {
        if (alpha <= 0.01f) {
            return;
        }

        if (videoBackgroundActive && videoFrameImage != null) {
            Rect dst = computeScaledBackgroundDestination(videoFrameImage, fbW, fbH, dx, dy);
            if (dst == null) {
                return;
            }
            Rect src = Rect.makeWH(videoFrameImage.getWidth(), videoFrameImage.getHeight());
            BlurUtil.drawBlurredImage(canvas, videoFrameImage, src, dst, DYNAMIC_GLASS_BLUR_SIGMA, alpha);
            return;
        }

        if (prescaledBlur != null) {
            try (Paint p = new Paint()) {
                p.setAlphaf(alpha);
                canvas.drawImage(prescaledBlur, -PAD + dx, -PAD + dy, p);
            }
        }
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

    public void drawCircularIconBtn(Canvas canvas, float x, float y, float size, String icon,
                                    float alpha, boolean hover, int baseColor, float bgDx, float bgDy, float fbW, float fbH) {
        if (alpha <= 0.01f) return;

        float r = size / 2f;

        canvas.save();
        RRect circle = RRect.makeXYWH(x, y, size, size, r);
        canvas.clipRRect(circle, true);

        drawBackdropBlurLayer(canvas, alpha, bgDx, bgDy, fbW, fbH);

        int bgCol = baseColor;
        if (hover) {
            bgCol = ColorUtils.applyAlpha(0xFF444444, 0.6f);
        }
        fillPaint.setColor(ColorUtils.applyAlpha(bgCol, alpha));
        canvas.drawRect(Rect.makeXYWH(x, y, size, size), fillPaint);

        canvas.restore();

        if (iconFont != null) {
            int iconCol = ColorUtils.applyAlpha(hover ? getAccentColor() : 0xFFFFFFFF, alpha);
            float textY = y + size / 2f;
            Font drawFont = smallIconFont != null ? smallIconFont : SkiaFontManager.getIcon(24f);
            SkiaRenderer.drawCenteredString(canvas, icon, x + size / 2f, textY, drawFont, iconCol);
        }
    }

    private void drawGlassRect(Canvas canvas, float x, float y, float w, float h, float r, int color,
                               float dx, float dy, float alpha, float fbW, float fbH) {
        canvas.save();
        RRect rr = RRect.makeXYWH(x, y, w, h, r);
        canvas.clipRRect(rr, true);
        drawBackdropBlurLayer(canvas, alpha, dx, dy, fbW, fbH);
        fillPaint.setColor(ColorUtils.applyAlpha(color, alpha));
        canvas.drawRRect(rr, fillPaint);
        canvas.restore();
    }

    private void drawUserCard(Canvas canvas, float x, float y, float anim, float delta, float dx, float dy, double mx, double my, float fbW, float fbH) {
        userCardRect = Rect.makeXYWH(x, y, USER_CARD_W, USER_CARD_H);
        boolean hovered = userCardRect.contains((float) mx, (float) my);
        userCardHover = MathUtil.lerp(delta * 12f, userCardHover, hovered ? 1f : 0f);

        drawGlassRect(canvas, x, y, USER_CARD_W, USER_CARD_H, 22f, DOCK_BG, dx, dy, 1f, fbW, fbH);

        if (userCardHover > 0.01f) {
            strokePaint.setColor(ColorUtils.applyAlpha(getAccentColor(), userCardHover * 0.7f * anim));
            canvas.drawRRect(RRect.makeXYWH(x, y, USER_CARD_W, USER_CARD_H, 22f), strokePaint);
        }

        float avSize = 64f;
        float avX = x + 16f, avY = y + (USER_CARD_H - avSize) / 2f;
        canvas.save();
        canvas.clipRRect(RRect.makeXYWH(avX, avY, avSize, avSize, avSize / 2f), true);
        if (avatarImage != null) {
            try (Paint paint = new Paint()) {
                paint.setAlphaf(anim);
                canvas.drawImageRect(avatarImage,
                        Rect.makeWH(avatarImage.getWidth(), avatarImage.getHeight()),
                        Rect.makeXYWH(avX, avY, avSize, avSize),
                        SamplingMode.LINEAR, paint, true);
            }
        } else {
            SkiaRenderer.drawRect(canvas, avX, avY, avSize, avSize, ColorUtils.applyAlpha(0xFF334155, anim));
            if (avatarIconFont != null)
                SkiaRenderer.drawCenteredString(canvas, Icon.PERSON,
                        avX + avSize / 2, avY + avSize / 2 + 10f, avatarIconFont, ColorUtils.applyAlpha(0xFFFFFFFF, anim));
        }
        canvas.restore();

        if (nameFont != null && subtitleFont != null) {
            float tX = avX + avSize + 16f, cy = y + USER_CARD_H / 2f;
            SkiaRenderer.drawString(canvas, StartupOverlayManager.getUserName(),
                    tX, cy - 2f, nameFont, ColorUtils.applyAlpha(0xFFFFFFFF, anim));
            String label = hovered ? "Click to Logout" : "Welcome back";
            SkiaRenderer.drawString(canvas, label, tX, cy + 22f, subtitleFont,
                    ColorUtils.applyAlpha(hovered ? getAccentColor() : 0xFF94A3B8, anim));
        }
    }

    private void drawDockButtons(Canvas canvas, float dx, float dy, float dw, float dh,
                                 float anim, float delta, double mx, double my) {
        if (iconFont == null || labelFont == null || btnTotalWidths == null) return;

        float px = 15f, sp = 15f;
        float bw = (dw - (px * 2) - (sp * (BUTTON_TYPES.length - 1))) / BUTTON_TYPES.length;
        float bh = dh - (px * 2);
        int accent = getAccentColor();
        float curX = dx + px;

        for (int i = 0; i < BUTTON_TYPES.length; i++) {
            ButtonType type = BUTTON_TYPES[i];
            Rect rect = Rect.makeXYWH(curX, dy + px, bw, bh);
            buttonRects[i] = rect;

            boolean hov = rect.contains((float) mx, (float) my) && anim > 0.9f;
            hoverProgress[i] = MathUtil.lerp(delta * 15f, hoverProgress[i], hov ? 1f : 0f);
            float p = hoverProgress[i];

            int bgColor = ColorUtils.interpolate(BTN_BASE, ColorUtils.applyAlpha(accent, 0.15f), p);
            SkiaRenderer.drawRRect(canvas, rect.getLeft(), rect.getTop(),
                    rect.getWidth(), rect.getHeight(), 16f,
                    ColorUtils.applyAlpha(bgColor, anim));

            float tw = btnTotalWidths[i];
            float cx = rect.getLeft() + (rect.getWidth() - tw) / 2f;
            float iy = rect.getTop() + (rect.getHeight() + iconCapHeight) / 2f;
            float ly = rect.getTop() + (rect.getHeight() + labelCapHeight) / 2f;
            int color = ColorUtils.interpolate(0xFFFFFFFF, accent, p);

            SkiaRenderer.drawString(canvas, type.icon,
                    cx, iy, iconFont, ColorUtils.applyAlpha(color, anim));
            SkiaRenderer.drawString(canvas, type.label,
                    cx + btnIconWidths[i] + 12f, ly, labelFont, ColorUtils.applyAlpha(color, anim));

            curX += bw + sp;
        }
    }

    private int getAccentColor() {
        return ThemeColorUtil.getThemeColor();
    }

    public void dispose() {
        closeAll();
        videoPlayer.close();
        if (avatarImage != null) {
            avatarImage.close();
            avatarImage = null;
        }
        bgLoaded = false;
        firstDrawLogged = false;
        cachedFbW = -1;
        cachedFbH = -1;
    }

    public ButtonType getClickedButton(double mx, double my) {
        for (int i = 0; i < buttonRects.length; i++)
            if (buttonRects[i] != null && buttonRects[i].contains((float) mx, (float) my))
                return BUTTON_TYPES[i];
        return null;
    }

    public boolean isUserCardClicked(double mx, double my) {
        return userCardRect != null && userCardRect.contains((float) mx, (float) my);
    }

    public boolean isBackgroundButtonClicked(double mx, double my) {
        return backgroundBtnRect != null && backgroundBtnRect.contains((float) mx, (float) my);
    }
}
