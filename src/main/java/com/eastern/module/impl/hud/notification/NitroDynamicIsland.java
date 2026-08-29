package com.eastern.module.impl.hud.notification;

import com.eastern.util.animation.anime.Animation;
import com.eastern.util.animation.anime.Easings;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.render.NitroTheme;
import com.eastern.util.skia.BlurUtil;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.Image;

import java.util.PriorityQueue;

/// Skid by Yasl
// Nitro 灵动岛通知：收起小岛→展开显示队列，按类型优先级排队
public final class NitroDynamicIsland {


    private static final float COLLAPSED_WIDTH = 80f;
    private static final float COLLAPSED_HEIGHT = 25f;
    private static final float BASE_WIDTH = 180f;
    private static final float ISLAND_R = 13f;
    private static final float PAD_Y = 6f;
    private static final float PAD_X = 8f;
    private static final float ROW_H = 30f;
    private static final float ROW_ICON = 22f;
    private static final float ROW_ICON_R = 11f;
    private static final float MAX_ROWS = 5f;
    private static final float LOGO_H = 20f;
    private static final float LOGO_R = 6f;

    private long displayMs = 3000L;
    private static final long WAIT_MS = 400L;


    private static final float LOGO_ICON_SIZE = 26f * 0.5f;
    private static final float MAIN_SIZE = 18f * 0.5f;
    private static final float TITLE_SIZE = 16f * 0.5f;
    private static final float SUBTITLE_SIZE = 16f * 0.5f;
    private static final float WILD_SIZE = 18f * 0.5f;


    private static final int ISLAND_BG = 0x80090909;


    private final Animation widthAnimation = new Animation(Easings.CIRC_OUT, 300);
    private final Animation heightAnimation = new Animation(Easings.CIRC_OUT, 300);
    private final Animation contentFadeAnimation = new Animation(Easings.CIRC_OUT, 300);
    private final Animation bounceAnimation = new Animation(Easings.CIRC_OUT, 300);
    private final Animation switchAnimation = new Animation(Easings.CIRC_OUT, 300);

    private final Animation heightAnim = new Animation(Easings.CIRC_OUT, 300);


    private final PriorityQueue<Notification> notificationQueue = new PriorityQueue<>(
            (a, b) -> Integer.compare(getPriority(a.getType()), getPriority(b.getType())));

    private final java.util.List<Notification> currentList = new java.util.ArrayList<>();

    private final java.util.List<Long> rowTimes = new java.util.ArrayList<>();
    private long displayTime;
    private boolean shouldExpand;
    private boolean isWaitingToExpand;
    private boolean isProcessingQueue;
    private boolean isSwitching;
    private long waitStartTime;


    private float x, y, width, height;




    public synchronized void send(Notification notification) {
        if (shouldExpand && !currentList.isEmpty()) {
            if (currentList.size() < MAX_ROWS) {
                currentList.add(notification);
                rowTimes.add(System.currentTimeMillis());
            }

        } else if (currentList.isEmpty() && notificationQueue.isEmpty()) {
            currentList.add(notification);
            rowTimes.add(System.currentTimeMillis());
            displayTime = System.currentTimeMillis();
            shouldExpand = true;
            isSwitching = false;
        } else {
            notificationQueue.offer(notification);
        }
    }


    public synchronized boolean isIdle() {
        return currentList.isEmpty() && notificationQueue.isEmpty();
    }


    public synchronized void setDisplayMs(long displayMs) {
        this.displayMs = Math.max(100L, displayMs);
    }



    private void updateAnimations() {
        long currentTime = System.currentTimeMillis();


        for (int i = currentList.size() - 1; i >= 0; i--) {
            if (currentTime - rowTimes.get(i) > displayMs) {
                currentList.remove(i);
                rowTimes.remove(i);
            }
        }


        if (currentList.isEmpty() && notificationQueue.isEmpty()) {
            if (shouldExpand) {
                shouldExpand = false;
            }
        } else {
            shouldExpand = true;
            displayTime = currentTime;
        }


        float rows = Math.max(1, currentList.size());
        float targetW = shouldExpand ? Math.max(BASE_WIDTH, contentWidth()) : COLLAPSED_WIDTH;
        float targetH = shouldExpand ? PAD_Y * 2f + rows * ROW_H : COLLAPSED_HEIGHT;
        widthAnimation.animate(targetW);
        heightAnimation.animate(targetH);
        heightAnim.animate(rows);
        contentFadeAnimation.animate(shouldExpand ? 1f : 0f);
        bounceAnimation.animate(!shouldExpand && widthAnimation.getValue() < COLLAPSED_WIDTH + 15f ? 1f : 0f);
        switchAnimation.animate(!currentList.isEmpty() ? 1f : 0f);


        if (!shouldExpand && widthAnimation.getValue() < COLLAPSED_WIDTH + 15f) {
            if (!isProcessingQueue) {
                if (!isWaitingToExpand) {
                    isWaitingToExpand = true;
                    waitStartTime = System.currentTimeMillis();
                } else if (System.currentTimeMillis() - waitStartTime > WAIT_MS) {
                    isWaitingToExpand = false;
                    if (!notificationQueue.isEmpty()) {
                        processQueue();
                    }
                }
            }
        }
    }


    private void processQueue() {
        if (notificationQueue.isEmpty()) return;

        isProcessingQueue = true;
        Notification next = notificationQueue.poll();
        if (next != null) {
            isSwitching = true;
            switchAnimation.setValue(1f);
            currentList.clear();
            rowTimes.clear();
            currentList.add(next);
            rowTimes.add(System.currentTimeMillis());
            displayTime = System.currentTimeMillis();
            shouldExpand = true;
        }
        isProcessingQueue = false;
    }


    private float contentWidth() {
        Font titleFont = SkiaFontManager.getFont("nitro-misans-bold", TITLE_SIZE);
        Font subtitleFont = SkiaFontManager.getFont("nitro-nunito", SUBTITLE_SIZE);
        if (titleFont == null || subtitleFont == null) return BASE_WIDTH;

        float max = 0f;
        for (Notification n : currentList) {
            float w = PAD_X + ROW_ICON + 6f
                    + SkiaRenderer.getStringWidth(n.nitroTitle(), titleFont)
                    + 5f + SkiaRenderer.getStringWidth(n.getMessage(), subtitleFont) + 12f;
            max = Math.max(max, w);
        }
        return max;
    }




    public synchronized void render(Canvas canvas, float centerX, float anchorY,
                                    Image backdrop, int fbW, int fbH,
                                    float blurRadius, boolean shadowOn, float shadowSigma) {
        updateAnimations();

        float contentFade = contentFadeAnimation.getValue();
        boolean idle = currentList.isEmpty() && contentFade < 0.01f;

        if (idle) {

            drawIdleLogoBar(canvas, centerX, anchorY, backdrop, fbW, fbH,
                    blurRadius, shadowOn, shadowSigma);
            this.x = centerX;
            this.y = anchorY;
            this.width = logoBarWidth();
            this.height = LOGO_H;
            return;
        }


        float currentWidth = widthAnimation.getValue();
        float currentHeight = heightAnimation.getValue();

        float bounce = bounceAnimation.getValue();
        if (bounce > 0.01f) {
            float bounceScale = 1f + 0.15f * bounce;
            currentWidth *= bounceScale;
            currentHeight *= bounceScale;
        }

        if (isSwitching && !notificationQueue.isEmpty()) {
            float switchProgress = switchAnimation.getValue();
            if (switchProgress >= 1f) {
                isSwitching = false;
                switchAnimation.setValue(0f);
            } else {
                float switchScale = 1f + 0.15f * (1f - Math.abs(switchProgress - 0.5f) * 2f);
                currentWidth *= switchScale;
                currentHeight *= switchScale;
            }
        }

        this.x = centerX;
        this.y = anchorY;
        this.width = currentWidth;
        this.height = currentHeight;


        float ix = centerX - currentWidth / 2f;
        if (currentWidth > 1f && currentHeight > 1f) {

            if (shadowOn) {
                try (io.github.humbleui.skija.Paint sp = new io.github.humbleui.skija.Paint()) {
                    sp.setColor(0x66000000);
                    sp.setImageFilter(io.github.humbleui.skija.ImageFilter.makeBlur(
                            shadowSigma, shadowSigma, io.github.humbleui.skija.FilterTileMode.DECAL));
                    canvas.save();
                    SkiaRenderer.clipSquircle(canvas, ix - 2f, anchorY - 2f,
                            currentWidth + 4f, currentHeight + 4f, ISLAND_R + 2f,
                            io.github.humbleui.skija.ClipMode.DIFFERENCE);
                    SkiaRenderer.drawSquircle(canvas, ix - 2f, anchorY - 2f,
                            currentWidth + 4f, currentHeight + 4f, ISLAND_R + 2f, 0x66000000);
                    canvas.restore();
                }
            }
            canvas.save();
            SkiaRenderer.clipSquircle(canvas, ix, anchorY, currentWidth, currentHeight, ISLAND_R,
                    io.github.humbleui.skija.ClipMode.INTERSECT);
            if (backdrop != null && fbW > 0 && fbH > 0) {
                BlurUtil.drawCapturedBackbuffer(canvas, backdrop, fbW, fbH, blurRadius, 1f);
            }
            SkiaRenderer.drawSquircle(canvas, ix, anchorY, currentWidth, currentHeight, ISLAND_R, ISLAND_BG);
            canvas.restore();
        }
    }


    private static float logoBarWidth() {
        Font logo = SkiaFontManager.getFont("nitro-icon", LOGO_ICON_SIZE);
        Font main = SkiaFontManager.getFont("nitro-misans", MAIN_SIZE);
        if (logo == null || main == null) return 90f;
        return SkiaRenderer.getStringWidth("N", logo) + 6f
                + SkiaRenderer.getStringWidth(" | ", main)
                + SkiaRenderer.getStringWidth("Release", main) + 6f;
    }


    private void drawIdleLogoBar(Canvas canvas, float centerX, float y,
                                 Image backdrop, int fbW, int fbH,
                                 float blurRadius, boolean shadowOn, float shadowSigma) {
        Font logo = SkiaFontManager.getFont("nitro-icon", LOGO_ICON_SIZE);
        Font main = SkiaFontManager.getFont("nitro-misans", MAIN_SIZE);
        if (logo == null || main == null) return;

        String type = "Release";
        float qWidth = SkiaRenderer.getStringWidth("N", logo);
        float separatorWidth = SkiaRenderer.getStringWidth(" | ", main);
        float typeWidth = SkiaRenderer.getStringWidth(type, main);
        float logoWidth = qWidth + 6f + separatorWidth + typeWidth + 6f;
        float startX = centerX - logoWidth / 2f;


        if (shadowOn) {
            try (io.github.humbleui.skija.Paint sp = new io.github.humbleui.skija.Paint()) {
                sp.setColor(0x66000000);
                sp.setImageFilter(io.github.humbleui.skija.ImageFilter.makeBlur(
                        shadowSigma, shadowSigma, io.github.humbleui.skija.FilterTileMode.DECAL));
                canvas.save();
                SkiaRenderer.clipSquircle(canvas, startX - 2f, y - 2f,
                        logoWidth + 4f, LOGO_H + 4f, LOGO_R + 2f,
                        io.github.humbleui.skija.ClipMode.DIFFERENCE);
                SkiaRenderer.drawSquircle(canvas, startX - 2f, y - 2f,
                        logoWidth + 4f, LOGO_H + 4f, LOGO_R + 2f, 0x66000000);
                canvas.restore();
            }
        }


        canvas.save();
        SkiaRenderer.clipSquircle(canvas, startX, y, logoWidth, LOGO_H, LOGO_R,
                io.github.humbleui.skija.ClipMode.INTERSECT);
        if (backdrop != null && fbW > 0 && fbH > 0) {
            BlurUtil.drawCapturedBackbuffer(canvas, backdrop, fbW, fbH, blurRadius, 1f);
        }
        SkiaRenderer.drawSquircle(canvas, startX, y, logoWidth, LOGO_H, LOGO_R, NitroTheme.BG_COLOR);
        canvas.restore();


        float textX = startX + 6f;
        SkiaRenderer.drawString(canvas, "N", textX,
                iconBaselineCentered(logo, "N", y + LOGO_H / 2f), logo,
                NitroTheme.getClientColor(1));
        textX += qWidth;

        float textBase = capTopToBaseline(main, y + 4f + 2.5f);
        SkiaRenderer.drawString(canvas, " | ", textX, textBase, main, 0xFF808080);
        textX += separatorWidth;

        drawFadeText(canvas, type, textX, textBase, main, 1f);
    }


    public synchronized void renderContent(Canvas canvas, float centerX) {
        float contentFade = contentFadeAnimation.getValue();
        if (contentFade <= 0.01f || currentList.isEmpty()) return;

        Font titleFont = SkiaFontManager.getFont("nitro-misans-bold", TITLE_SIZE);
        Font subtitleFont = SkiaFontManager.getFont("nitro-nunito", SUBTITLE_SIZE);
        Font wildFont = SkiaFontManager.getFont("nitro-wild", WILD_SIZE);
        if (titleFont == null || subtitleFont == null) return;

        float ix = x - width / 2f;


        canvas.save();
        canvas.clipRect(io.github.humbleui.types.Rect.makeXYWH(ix, y, width, height),
                io.github.humbleui.skija.ClipMode.INTERSECT);

        float rows = heightAnim.getValue();
        for (int i = 0; i < currentList.size() && i < (int) Math.ceil(rows); i++) {
            Notification n = currentList.get(i);
            float rowCY = y + PAD_Y + i * ROW_H + ROW_H / 2f;
            float rowAlpha = contentFade;

            if (i >= (int) rows) {
                rowAlpha *= Math.max(0f, rows - (int) rows);
            }


            float iconX = ix + PAD_X;
            SkiaRenderer.drawSquircle(canvas, iconX, rowCY - ROW_ICON / 2f,
                    ROW_ICON, ROW_ICON, ROW_ICON_R,
                    SkiaRenderer.multiplyAlpha(n.getType().getNitroColor().getRGB(), rowAlpha));
            if (wildFont != null) {
                float tW = SkiaRenderer.getStringWidth("t", wildFont);
                SkiaRenderer.drawString(canvas, "t", iconX + (ROW_ICON - tW) / 2f,
                        iconBaselineCentered(wildFont, "t", rowCY), wildFont,
                        (int) (255f * rowAlpha) << 24 | 0xFFFFFF);
            }


            float textX = iconX + ROW_ICON + 6f;
            float titleCap = rowCY - titleFont.getMetrics().getCapHeight() / 2f - 1f;
            SkiaRenderer.drawString(canvas, n.nitroTitle(), textX,
                    capTopToBaseline(titleFont, titleCap), titleFont,
                    (int) (255f * rowAlpha) << 24 | 0xFFFFFF);
            float titleW = SkiaRenderer.getStringWidth(n.nitroTitle(), titleFont);
            SkiaRenderer.drawString(canvas, n.getMessage(), textX + titleW + 5f,
                    capTopToBaseline(subtitleFont,
                            rowCY - subtitleFont.getMetrics().getCapHeight() / 2f - 1f),
                    subtitleFont, (int) (200f * rowAlpha) << 24 | 0xC8C8C8);
        }

        canvas.restore();
    }




    private static float capTopToBaseline(Font font, float capTop) {
        return capTop + font.getMetrics().getCapHeight();
    }


    private static float iconBaselineCentered(Font font, String glyph, float centerY) {
        io.github.humbleui.types.Rect b = font.measureText(glyph);
        return centerY - (b.getTop() + b.getBottom()) / 2f;
    }


    private static void drawFadeText(Canvas canvas, String text, float x, float baseline,
                                     Font font, float alpha) {
        for (int i = 0; i < text.length(); i++) {
            String ch = String.valueOf(text.charAt(i));
            SkiaRenderer.drawString(canvas, ch, x, baseline, font,
                    SkiaRenderer.multiplyAlpha(NitroTheme.getClientColor(i), alpha));
            x += SkiaRenderer.getStringWidth(ch, font);
        }
    }


    private static int getPriority(NotificationType type) {
        return switch (type) {
            case ERROR -> 3;
            case WARNING -> 2;
            case INFO -> 1;
            default -> 0;
        };
    }


    public static void drawPreview(Canvas canvas, float x, float y, float alpha) {
        Font titleFont = SkiaFontManager.getFont("nitro-misans-bold", TITLE_SIZE);
        Font subtitleFont = SkiaFontManager.getFont("nitro-nunito", SUBTITLE_SIZE);
        Font wildFont = SkiaFontManager.getFont("nitro-wild", WILD_SIZE);
        if (titleFont == null || subtitleFont == null) return;

        float w = previewWidth();
        float h = PAD_Y * 2f + 2 * ROW_H;


        SkiaRenderer.drawSquircle(canvas, x, y, w, h, ISLAND_R,
                SkiaRenderer.multiplyAlpha(ISLAND_BG, alpha));


        String[][] demo = {{"Module", "Enabled"}, {"Scaffold", "Disabled"}};
        NotificationType[] types = {NotificationType.SUCCESS, NotificationType.ERROR};
        for (int i = 0; i < 2; i++) {
            float rowCY = y + PAD_Y + i * ROW_H + ROW_H / 2f;
            float iconX = x + PAD_X;
            SkiaRenderer.drawSquircle(canvas, iconX, rowCY - ROW_ICON / 2f,
                    ROW_ICON, ROW_ICON, ROW_ICON_R,
                    SkiaRenderer.multiplyAlpha(types[i].getNitroColor().getRGB(), alpha));
            if (wildFont != null) {
                float tW = SkiaRenderer.getStringWidth("t", wildFont);
                SkiaRenderer.drawString(canvas, "t", iconX + (ROW_ICON - tW) / 2f,
                        iconBaselineCentered(wildFont, "t", rowCY), wildFont,
                        (int) (255f * alpha) << 24 | 0xFFFFFF);
            }
            float textX = iconX + ROW_ICON + 6f;
            float titleCap = rowCY - titleFont.getMetrics().getCapHeight() / 2f - 1f;
            SkiaRenderer.drawString(canvas, demo[i][0], textX,
                    capTopToBaseline(titleFont, titleCap), titleFont,
                    (int) (255f * alpha) << 24 | 0xFFFFFF);
            float titleW = SkiaRenderer.getStringWidth(demo[i][0], titleFont);
            SkiaRenderer.drawString(canvas, demo[i][1], textX + titleW + 5f,
                    capTopToBaseline(subtitleFont,
                            rowCY - subtitleFont.getMetrics().getCapHeight() / 2f - 1f),
                    subtitleFont, (int) (200f * alpha) << 24 | 0xC8C8C8);
        }
    }


    public static float previewWidth() {
        return BASE_WIDTH + 20f;
    }

    public static float previewHeight() {
        return PAD_Y * 2f + 2 * ROW_H;
    }


    public synchronized boolean isHovering(float mouseX, float mouseY) {
        return mouseX >= x - width / 2f && mouseX <= x + width / 2f
                && mouseY >= y && mouseY <= y + height;
    }
}
