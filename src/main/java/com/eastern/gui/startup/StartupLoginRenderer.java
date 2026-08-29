package com.eastern.gui.startup;

import com.eastern.Eastern;
import com.eastern.util.ColorUtils;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.*;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;

import java.io.InputStream;

import static com.eastern.util.ColorUtils.brighter;
import static com.eastern.util.ColorUtils.darker;
import static com.eastern.util.UiMathUtil.*;

final class StartupLoginRenderer {
    record RenderResult(float inputBoxX, float inputBoxY, float inputBoxW, float inputBoxH,
                        float nextButtonX, float nextButtonY, float nextButtonW, float nextButtonH) {
    }

    private static final float LOGIN_CARD_HEIGHT = 460f;
    private static final float LOGIN_CARD_WIDTH = 800f;
    private static final float LOGIN_THUMBNAIL_WIDTH = 340f;
    private static final float LOGIN_CARD_RADIUS = 24f;
    private static final float LOGIN_LAYOUT_MARGIN = 40f;
    private static final float LOGIN_BG_BLUR_SIGMA = 40.0f;

    private static final String LOGIN_BACKGROUND_PATH = "/assets/eastern/Image/Login.png";
    private static final String LOGIN_THUMBNAIL_PATH = "/assets/eastern/Image/Login_thumbnail.png";

    private Image loginBackgroundImage;
    private Image loginThumbnailImage;
    private boolean imagesLoaded;

    private final Paint solidFillPaint = new Paint();
    private final Paint strokePaint = new Paint();
    private final Paint imagePaint = new Paint();

    {
        strokePaint.setMode(PaintMode.STROKE);
        strokePaint.setAntiAlias(true);
        imagePaint.setAntiAlias(true);
    }

    void reset() {
        imagesLoaded = false;
        loginBackgroundImage = null;
        loginThumbnailImage = null;
    }

    void drawBackground(Canvas canvas, float width, float height, float imageAlpha) {
        ensureImagesLoaded();
        SkiaRenderer.drawRect(canvas, 0, 0, width, height, 0xFF08080A);
        if (imageAlpha <= 0.001f || loginBackgroundImage == null) return;
        drawImageCover(canvas, loginBackgroundImage, -50f, -50f, width + 100f, height + 100f, imageAlpha * 0.6f, LOGIN_BG_BLUR_SIGMA);
        int dimColor = ColorUtils.applyAlpha(0xFF000000, 0.3f + 0.3f * imageAlpha);
        SkiaRenderer.drawRect(canvas, 0, 0, width, height, dimColor);
    }

    RenderResult drawLoginCard(Canvas canvas, float width, float height,
                               long now, float transitionProgress, boolean canClick,
                               int accentColor, String loginName, boolean loginInputFocused,
                               double mouseX, double mouseY, float alpha, float xOffset) {
        float cardProgress = canClick ? 1f : clamp01(transitionProgress * 1.4f);
        float cardEased = easeOutQuart(cardProgress);
        float contentStart = 0.3f;
        float contentProgress = canClick ? 1f : clamp01((transitionProgress - contentStart) * (1f / (1f - contentStart)));
        float contentEased = easeOutBack(contentProgress);
        float finalAlpha = alpha * (canClick ? 1f : cardProgress);

        float maxWidth = Math.max(300f, width - LOGIN_LAYOUT_MARGIN * 2f);
        float maxHeight = Math.max(300f, height - LOGIN_LAYOUT_MARGIN * 2f);
        float uiScale = Math.min(1f, Math.min(maxWidth / LOGIN_CARD_WIDTH, maxHeight / LOGIN_CARD_HEIGHT));
        float scaledW = LOGIN_CARD_WIDTH * uiScale;
        float scaledH = LOGIN_CARD_HEIGHT * uiScale;
        float centerX = width * 0.5f + xOffset;
        float centerY = height * 0.5f;
        float cardOffsetY = (1f - cardEased) * 100f * uiScale;
        float cardTop = centerY - scaledH * 0.5f + cardOffsetY;
        float cardLeft = centerX - scaledW * 0.5f;

        if (finalAlpha > 0.01f) {
            try (Paint shadowPaint = new Paint();
                 ImageFilter blur = ImageFilter.makeBlur(50f * uiScale, 50f * uiScale, FilterTileMode.DECAL)) {
                shadowPaint.setColor(ColorUtils.applyAlpha(0xFF000000, 0.4f * finalAlpha));
                shadowPaint.setImageFilter(blur);
                canvas.drawRRect(RRect.makeXYWH(cardLeft + 20f * uiScale, cardTop + 30f * uiScale,
                        scaledW - 40f * uiScale, scaledH, LOGIN_CARD_RADIUS * uiScale), shadowPaint);
            }
        }

        RRect cardShape = RRect.makeXYWH(cardLeft, cardTop, scaledW, scaledH, LOGIN_CARD_RADIUS * uiScale);
        solidFillPaint.setColor(ColorUtils.applyAlpha(0xFFFFFFFF, finalAlpha));
        canvas.drawRRect(cardShape, solidFillPaint);

        float thumbW = LOGIN_THUMBNAIL_WIDTH * uiScale;
        canvas.save();
        RRect leftClip = RRect.makeXYWH(cardLeft, cardTop, thumbW, scaledH,
                LOGIN_CARD_RADIUS * uiScale, 0, 0, LOGIN_CARD_RADIUS * uiScale);
        canvas.clipRRect(leftClip, true);

        if (loginThumbnailImage != null) {
            drawImageCover(canvas, loginThumbnailImage, cardLeft, cardTop, thumbW, scaledH, finalAlpha, 0);
        } else {
            SkiaRenderer.drawRect(canvas, cardLeft, cardTop, thumbW, scaledH,
                    ColorUtils.applyAlpha(0xFFEEEEEE, finalAlpha));
        }

        try (Paint gradientPaint = new Paint()) {
            gradientPaint.setShader(Shader.makeLinearGradient(
                    cardLeft, cardTop, cardLeft + thumbW, cardTop + scaledH,
                    new int[]{0x20000000, 0x60000000}, new float[]{0f, 1f}));
            gradientPaint.setAlphaf(finalAlpha);
            canvas.drawRect(Rect.makeXYWH(cardLeft, cardTop, thumbW, scaledH), gradientPaint);
        }
        canvas.restore();

        float contentOffsetY = (1f - contentEased) * 40f * uiScale;
        float contentAlpha = finalAlpha * clamp01(contentProgress * 1.5f);
        if (contentAlpha <= 0.01f) return emptyResult();

        float contentAreaX = cardLeft + thumbW;
        float contentAreaW = scaledW - thumbW;
        float padding = 45f * uiScale;
        float startX = contentAreaX + padding;
        float workingWidth = contentAreaW - padding * 2f;

        Font titleFont = SkiaFontManager.getMedium(32f * uiScale);
        Font subTitleFont = SkiaFontManager.getRegular(14f * uiScale);
        Font inputFont = SkiaFontManager.getMedium(15f * uiScale);
        Font btnFont = SkiaFontManager.getMedium(14f * uiScale);
        Font footerFont = SkiaFontManager.getRegular(11f * uiScale);
        if (titleFont == null) return emptyResult();

        float currentY = cardTop + 80f * uiScale + contentOffsetY;
        SkiaRenderer.drawString(canvas, "Welcome Back", startX, currentY, titleFont,
                ColorUtils.applyAlpha(0xFF1E293B, contentAlpha));

        currentY += 28f * uiScale;
        SkiaRenderer.drawString(canvas, "Please sign in to continue.",
                startX, currentY + (1f - contentEased) * 10f,
                subTitleFont, ColorUtils.applyAlpha(0xFF64748B, contentAlpha));

        float inputH = 55f * uiScale;
        float inputY = cardTop + scaledH * 0.42f + contentOffsetY * 1.5f;
        float inputRadius = 12f * uiScale;

        int inputBgColor = loginInputFocused ? 0xFFFFFFFF : 0xFFF1F5F9;
        solidFillPaint.setColor(ColorUtils.applyAlpha(inputBgColor, contentAlpha));
        canvas.drawRRect(RRect.makeXYWH(startX, inputY, workingWidth, inputH, inputRadius), solidFillPaint);

        if (loginInputFocused) {
            strokePaint.setStrokeWidth(2f * uiScale);
            strokePaint.setColor(ColorUtils.applyAlpha(accentColor, contentAlpha));
            canvas.drawRRect(RRect.makeXYWH(startX, inputY, workingWidth, inputH, inputRadius), strokePaint);

            try (Paint glowPaint = new Paint();
                 ImageFilter glow = ImageFilter.makeBlur(8f * uiScale, 8f * uiScale, FilterTileMode.DECAL)) {
                glowPaint.setColor(ColorUtils.applyAlpha(accentColor, 0.15f * contentAlpha));
                glowPaint.setImageFilter(glow);
                canvas.drawRRect(RRect.makeXYWH(startX, inputY, workingWidth, inputH, inputRadius), glowPaint);
            }
        } else {
            strokePaint.setStrokeWidth(uiScale);
            strokePaint.setColor(ColorUtils.applyAlpha(0xFFE2E8F0, contentAlpha));
            canvas.drawRRect(RRect.makeXYWH(startX, inputY, workingWidth, inputH, inputRadius), strokePaint);
        }

        String display = (loginName == null || loginName.isEmpty())
                ? "Username"
                : trimLeftToWidth(inputFont, loginName, workingWidth - 30f * uiScale);
        if (loginInputFocused && shouldShowCaret(now)) display += "|";

        float textY = inputY + inputH * 0.5f + inputFont.getMetrics().getCapHeight() * 0.5f;
        int textColor = (loginName == null || loginName.isEmpty()) ? 0xFF94A3B8 : 0xFF334155;
        SkiaRenderer.drawString(canvas, display, startX + 16f * uiScale, textY, inputFont,
                ColorUtils.applyAlpha(textColor, contentAlpha));

        float btnH = 50f * uiScale;
        float btnY = inputY + inputH + 25f * uiScale + contentOffsetY * 0.5f;
        boolean hover = canClick && isInsidePositiveRect(mouseX, mouseY, startX, btnY, workingWidth, btnH);

        if (canClick) {
            try (Paint shadowPaint = new Paint();
                 ImageFilter blur = ImageFilter.makeBlur(12f * uiScale, 12f * uiScale, FilterTileMode.DECAL)) {
                int shadowColor = hover ? accentColor : 0xFF000000;
                shadowPaint.setColor(ColorUtils.applyAlpha(shadowColor, (hover ? 0.4f : 0.1f) * contentAlpha));
                shadowPaint.setImageFilter(blur);
                canvas.drawRRect(RRect.makeXYWH(startX + 4f, btnY + 6f, workingWidth - 8f, btnH - 4f, inputRadius), shadowPaint);
            }
        }

        try (Paint btnPaint = new Paint()) {
            if (!canClick) {
                btnPaint.setColor(ColorUtils.applyAlpha(0xFFCBD5E1, contentAlpha));
            } else {
                int col1 = hover ? brighter(accentColor, 1.1f) : accentColor;
                int col2 = hover ? accentColor : darker(accentColor, 0.9f);
                btnPaint.setShader(Shader.makeLinearGradient(
                        startX, btnY, startX, btnY + btnH,
                        new int[]{col1, col2}, new float[]{0f, 1f}));
                btnPaint.setAlphaf(contentAlpha);
            }
            canvas.drawRRect(RRect.makeXYWH(startX, btnY, workingWidth, btnH, inputRadius), btnPaint);
        }

        SkiaRenderer.drawCenteredString(canvas, "Get Started",
                startX + workingWidth * 0.5f,
                btnY + btnH * 0.5f + btnFont.getMetrics().getCapHeight() * 0.5f,
                btnFont, ColorUtils.applyAlpha(0xFFFFFFFF, contentAlpha));

        float footerY = cardTop + scaledH - 25f * uiScale;
        SkiaRenderer.drawCenteredString(canvas,
                "Eastern Client v" + Eastern.version + " | Eastern Team",
                contentAreaX + contentAreaW * 0.5f, footerY, footerFont,
                ColorUtils.applyAlpha(0xFF94A3B8, contentAlpha));

        return new RenderResult(startX, inputY, workingWidth, inputH, startX, btnY, workingWidth, btnH);
    }

    private void ensureImagesLoaded() {
        if (imagesLoaded) return;
        imagesLoaded = true;
        loginBackgroundImage = loadImage(LOGIN_BACKGROUND_PATH);
        loginThumbnailImage = loadImage(LOGIN_THUMBNAIL_PATH);
    }

    private Image loadImage(String path) {
        try (InputStream stream = StartupLoginRenderer.class.getResourceAsStream(path)) {
            if (stream == null) return null;
            byte[] bytes = stream.readAllBytes();
            return bytes.length == 0 ? null : Image.makeDeferredFromEncodedBytes(bytes);
        } catch (Exception e) {
            return null;
        }
    }

    private void drawImageCover(Canvas canvas, Image image,
                                float x, float y, float width, float height,
                                float alpha, float blurSigma) {
        if (image == null || alpha <= 0.001f) return;
        Rect src = computeCoverSource(image, width, height);
        Rect dst = Rect.makeXYWH(x, y, width, height);

        imagePaint.setAlphaf(alpha);
        if (blurSigma > 0.01f) {
            try (ImageFilter filter = ImageFilter.makeBlur(blurSigma, blurSigma, FilterTileMode.DECAL)) {
                imagePaint.setImageFilter(filter);
                canvas.drawImageRect(image, src, dst, SamplingMode.LINEAR, imagePaint, true);
                imagePaint.setImageFilter(null);
            }
        } else {
            canvas.drawImageRect(image, src, dst, SamplingMode.LINEAR, imagePaint, true);
        }
    }

    private Rect computeCoverSource(Image image, float dstW, float dstH) {
        float iw = image.getWidth(), ih = image.getHeight();
        if (iw <= 0f || ih <= 0f) return Rect.makeXYWH(0f, 0f, 1f, 1f);
        float dstAspect = dstW / dstH, srcAspect = iw / ih;
        float srcX = 0f, srcY = 0f, srcW = iw, srcH = ih;
        if (srcAspect > dstAspect) {
            srcW = ih * dstAspect;
            srcX = (iw - srcW) * 0.5f;
        } else {
            srcH = iw / dstAspect;
            srcY = (ih - srcH) * 0.5f;
        }
        return Rect.makeXYWH(srcX, srcY, srcW, srcH);
    }

    private RenderResult emptyResult() {
        return new RenderResult(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f);
    }

    private String trimLeftToWidth(Font font, String text, float maxWidth) {
        if (text == null || text.isEmpty() || font.measureTextWidth(text) <= maxWidth)
            return text == null ? "" : text;
        int codePoints = text.codePointCount(0, text.length());
        for (int drop = 1; drop < codePoints; drop++) {
            int begin = text.offsetByCodePoints(0, drop);
            String candidate = "..." + text.substring(begin);
            if (font.measureTextWidth(candidate) <= maxWidth) return candidate;
        }
        return "...";
    }

    private static boolean shouldShowCaret(long now) {
        return (now / 460L) % 2L == 0L;
    }

    private static float easeOutBack(float x) {
        float c1 = 1.70158f, c3 = c1 + 1f;
        return 1f + c3 * (float) Math.pow(x - 1f, 3f) + c1 * (float) Math.pow(x - 1f, 2f);
    }
}
