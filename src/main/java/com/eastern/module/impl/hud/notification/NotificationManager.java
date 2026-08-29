package com.eastern.module.impl.hud.notification;

import com.eastern.module.impl.render.ClickGui;
import com.eastern.ui.oneconfig.OneConfigIcon;
import com.eastern.util.ColorUtils;
import com.eastern.util.IMinecraft;
import com.eastern.util.animation.anime.Animation;
import com.eastern.util.animation.anime.Easings;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.skia.BlurUtil;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.ClipMode;
import io.github.humbleui.skija.FilterTileMode;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.Image;
import io.github.humbleui.skija.ImageFilter;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.Surface;
import io.github.humbleui.types.RRect;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;


// 通知队列 + 各风格渲染，Notification.post 都进这里排队
public final class NotificationManager implements IMinecraft {

    private static final List<Notification> notifications = new CopyOnWriteArrayList<>();


    private static final int GRAY_700 = 0x99222326;
    private static final int BORDER_LIGHT = 0x19CCCCCC;
    private static final int WHITE_80 = 0xCCFFFFFF;
    private static final int DEFAULT_ACCENT = 0xFFBB86FC;
    private static final int SHADOW_COLOR = 0x66000000;


    private static final float SCALE = 0.75f;

    private static final float FONT_SIZE = 16f * SCALE;
    private static final float INNER_H = 44f * SCALE;
    private static final float OUTER_H = INNER_H + 2f;
    private static final float RADIUS = 4f;
    private static final float BAR_H = 2f;
    private static final float BLUR_SIGMA = 14f;
    private static final float SHADOW_BLUR = 6f;
    private static final float SHADOW_SPREAD = 2f;
    private static final float ICON_SIZE = 20f * SCALE;
    private static final float PAD = 16f * SCALE;
    private static final float TEXT_X = 52f * SCALE;
    private static final float EXTRA_W = 68f * SCALE;
    private static final float GAP = 10f * SCALE;
    private static final int MAX_VISIBLE = 5;


    private static final float NAVENALPHA_FONT = 12f;
    private static final float NAVENALPHA_H = NAVENALPHA_FONT * 1.5f;
    private static final float NAVENALPHA_RADIUS = NAVENALPHA_FONT / 4f;
    private static final float TANGX_FONT_SIZE = 14f;



    private static final float NITRO_FONT = 18f * 0.5f;
    private static final float NITRO_RADIUS = 6f;
    private static final float NITRO_GAP = 5f;

    private static final float NITRO_CARD_PAD_X = 12f;
    private static final float NITRO_CARD_PAD_Y = 10f;
    private static final float NITRO_CARD_ACCENT_W = 3.5f;
    private static final float NITRO_CARD_ACCENT_GAP = 7f;
    private static final float NITRO_CARD_RADIUS = 8f;
    private static final float NITRO_CARD_MIN_WIDTH = 170f;


    private static final NitroDynamicIsland dynamicIsland = new NitroDynamicIsland();


    private static final class CardAnim {
        final Animation anim = new Animation(Easings.CIRC_OUT, 350);
        boolean exiting;
    }

    private static final java.util.Map<Notification, CardAnim> cardAnims = new java.util.concurrent.ConcurrentHashMap<>();

    private NotificationManager() {}




    static boolean isNitroGeneric(String mode) {
        return "Nitro".equals(mode);
    }


    static boolean isNitroCard(String mode) {
        return "NitroCard".equals(mode);
    }


    static boolean isIsland(String mode) {
        return "DynamicIsland".equals(mode);
    }


    public static NitroDynamicIsland island() {
        return dynamicIsland;
    }



    private static NotificationModule hudModule() {
        try {
            return (NotificationModule) instance.getModuleManager().getModule(NotificationModule.class);
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean shadowOn() {
        NotificationModule m = hudModule();
        return m == null || m.isShadowEnabled();
    }

    private static float shadowRadius() {
        NotificationModule m = hudModule();
        return m != null ? m.getShadowRadius() : SHADOW_BLUR;
    }

    private static boolean blurOn() {
        NotificationModule m = hudModule();
        return m == null || m.isBlurEnabled();
    }

    private static float blurRadius() {
        NotificationModule m = hudModule();
        return m != null ? m.getBlurRadius() : BLUR_SIGMA;
    }



    private static float nitroCardFontSize() {
        NotificationModule m = hudModule();
        return m != null ? m.nitroCardFontSize.getValue() : 17f;
    }

    private static String nitroCardAnimStyle() {
        NotificationModule m = hudModule();
        return m != null ? m.nitroCardAnim.getValue() : "Fade";
    }

    private static boolean nitroCardBlurOn() {
        NotificationModule m = hudModule();
        return m == null || m.nitroCardBlur.getValue();
    }

    private static boolean nitroCardShadowOn() {
        NotificationModule m = hudModule();
        return m == null || m.nitroCardShadow.getValue();
    }

    private static boolean nitroCardBadgeOn() {
        NotificationModule m = hudModule();
        return m == null || m.nitroCardBadge.getValue();
    }


    private static CardAnim cardAnimOf(Notification n) {
        return cardAnims.computeIfAbsent(n, k -> {
            CardAnim ca = new CardAnim();
            ca.anim.setValue(0f);
            ca.anim.animate(1f);
            return ca;
        });
    }



    public static void post(NotificationType type, String message) {
        post(new Notification(type, null, message, 3000L));
    }

    public static void post(NotificationType type, String message, long maxAge) {
        post(new Notification(type, null, message, maxAge));
    }


    public static void post(NotificationType type, String title, String message, long maxAge) {
        post(new Notification(type, title, message, maxAge));
    }

    public static void post(Notification notification) {
        if (notification == null) return;

        NotificationModule m = hudModule();
        if (m != null && isIsland(m.notiMode.getValue())) {
            dynamicIsland.send(notification);
            return;
        }
        if (!notifications.contains(notification)) {
            notifications.add(notification);
        }
    }

    public static void clear() {
        notifications.clear();
    }

    public static int size() {
        return notifications.size();
    }




    private static boolean isTangx(String mode) {
        return mode != null && !mode.equals("OneConfig") && !mode.equals("NavenAlpha");
    }


    public static float itemHeight(String mode) {
        if ("NavenAlpha".equals(mode)) return NAVENALPHA_H;
        if (isNitroGeneric(mode)) {

            Font t = SkiaFontManager.getFont("nitro-misans-bold", NITRO_FONT);
            return (t != null ? t.getMetrics().getCapHeight() : 9f) + 12f;
        }
        if (isNitroCard(mode)) {

            float fs = nitroCardFontSize() * 0.5f;
            Font t = SkiaFontManager.getFont("nitro-misans-bold", fs);
            Font m = SkiaFontManager.getFont("nitro-misans", Math.max(1f, fs - 1f));
            float titleH = t != null ? t.getMetrics().getCapHeight() : 9f;
            float msgH = m != null ? m.getMetrics().getCapHeight() + 3f : 9f;
            return NITRO_CARD_PAD_Y + titleH + msgH + NITRO_CARD_PAD_Y;
        }
        if (isTangx(mode)) {
            Font xy = SkiaFontManager.getXyFont(TANGX_FONT_SIZE);
            if (xy != null) return xy.getMetrics().getHeight() + 6f;
            return 22f;
        }
        return OUTER_H;
    }


    public static float itemGap(String mode) {
        if (isNitroGeneric(mode) || isNitroCard(mode)) return NITRO_GAP;
        return isTangx(mode) || "NavenAlpha".equals(mode) ? 2f : GAP;
    }


    public static float notificationWidth(Notification n, Font font, String mode) {
        if (isNitroGeneric(mode)) {

            Font t = SkiaFontManager.getFont("nitro-misans-bold", NITRO_FONT);
            Font m = SkiaFontManager.getFont("nitro-misans", NITRO_FONT);
            if (t != null && m != null) {
                return 10f + SkiaRenderer.getStringWidth(n.nitroTitle(), t)
                        + 3f + SkiaRenderer.getStringWidth(n.getMessage(), m);
            }
            return 110f;
        }
        if (isNitroCard(mode)) {

            float fs = nitroCardFontSize() * 0.5f;
            Font t = SkiaFontManager.getFont("nitro-misans-bold", fs);
            Font m = SkiaFontManager.getFont("nitro-misans", Math.max(1f, fs - 1f));
            if (t != null && m != null) {
                float textW = Math.max(
                        SkiaRenderer.getStringWidth(n.nitroTitle(), t),
                        SkiaRenderer.getStringWidth(n.getMessage(), m));
                return Math.max(NITRO_CARD_MIN_WIDTH,
                        NITRO_CARD_PAD_X + NITRO_CARD_ACCENT_W + NITRO_CARD_ACCENT_GAP + textW + NITRO_CARD_PAD_X);
            }
            return NITRO_CARD_MIN_WIDTH;
        }
        if ("NavenAlpha".equals(mode)) {
            Font f = SkiaFontManager.getMedium(NAVENALPHA_FONT);
            if (f != null) return SkiaRenderer.getStringWidth(n.displayMessage(), f) + 12f;
            return 90f;
        }
        if (isTangx(mode)) {
            Font xyFont = SkiaFontManager.getXyFont(TANGX_FONT_SIZE);
            if (xyFont == null) return 90f;
            float textW = SkiaRenderer.getStringWidth(n.displayMessage(), xyFont);

            if (mode.equals("Naven")) return textW + 12f;

            Font iconFont = mode.equals("Simple")
                    ? SkiaFontManager.getXyMaterial(TANGX_FONT_SIZE)
                    : SkiaFontManager.getXyIcon(TANGX_FONT_SIZE);
            if (iconFont != null) {
                String icon = mode.equals("Simple") ? "\uEBF8" : n.getType().getTangxIcon();
                float iconW = SkiaRenderer.getStringWidth(icon, iconFont);
                return 5f + iconW + 5f + textW + 5f;
            }
        }
        return SkiaRenderer.getStringWidth(n.displayMessage(), font) + EXTRA_W;
    }




    public static void render(Canvas canvas, float dragX, float dragY, float dragW, float dragH, float screenH) {
        render(canvas, dragX, dragY, dragW, dragH, screenH, "OneConfig");
    }


    public static void render(Canvas canvas, float dragX, float dragY, float dragW, float dragH,
                              float screenH, String mode) {

        if (isIsland(mode)) return;
        if (notifications.isEmpty()) return;

        Font font = SkiaFontManager.getInterMedium(FONT_SIZE);
        if (font == null) return;

        boolean nitroGeneric = isNitroGeneric(mode);
        boolean nitroCard = isNitroCard(mode);
        boolean topToBottom = dragY < screenH / 2f;
        int theme = themeColor();
        float itemH = itemHeight(mode);
        float gap = itemGap(mode);



        boolean wantBlur = nitroGeneric ? false
                : nitroCard ? nitroCardBlurOn() : blurOn();
        Surface surface = SkiaRenderer.getSurface();
        Image backdrop = wantBlur && surface != null
                ? BlurUtil.captureBackbuffer(surface.getWidth(), surface.getHeight()) : null;
        int fbW = surface != null ? surface.getWidth() : 0;
        int fbH = surface != null ? surface.getHeight() : 0;

        List<Notification> toRemove = new ArrayList<>();
        float cursorY = dragY;
        int visibleStart = Math.max(0, notifications.size() - MAX_VISIBLE);
        int i = 0;

        for (Notification n : notifications) {

            boolean alive = n.tick();
            if (nitroGeneric || nitroCard) alive = !n.isNitroDone();
            if (!alive) {
                toRemove.add(n);
                i++;
                continue;
            }


            float factor;
            if (nitroGeneric) {
                factor = n.getNitroFactor();
            } else if (nitroCard) {
                CardAnim ca = cardAnimOf(n);
                if (n.isClosing() && !ca.exiting) {

                    ca.exiting = true;
                    ca.anim.setDuration(250);
                    ca.anim.setEasing(Easings.QUAD_IN);
                    ca.anim.animate(0f);
                }
                factor = ca.anim.getValue();
            } else {
                factor = n.getGrow();
            }


            boolean visible = i >= visibleStart;
            if (!visible || factor <= 0.01f) {
                i++;
                continue;
            }

            float w = notificationWidth(n, font, mode);

            float x = dragX;
            float y = topToBottom ? cursorY : cursorY - itemH;

            if (nitroGeneric) {
                drawNitroGeneric(canvas, n, x, y, w, itemH, factor);
            } else if (nitroCard) {
                drawNitroCard(canvas, n, x, y, w, itemH, factor,
                        notifications.size() - i - 1, backdrop, fbW, fbH);
            } else {
                drawNotification(canvas, n, x, y, w, itemH, font, theme, backdrop, fbW, fbH, mode);
            }


            float step = (itemH + gap) * factor;
            if (topToBottom) cursorY += step;
            else cursorY -= step;
            i++;
        }

        if (backdrop != null) backdrop.close();
        if (!toRemove.isEmpty()) {
            notifications.removeAll(toRemove);
            toRemove.forEach(cardAnims::remove);
        }
    }




    private static int themeColor() {
        try {
            ClickGui cg = instance.getModuleManager().getModule(ClickGui.class);
            return cg != null ? cg.getThemeColor() : DEFAULT_ACCENT;
        } catch (Throwable t) {
            return DEFAULT_ACCENT;
        }
    }

    private static void drawNotification(Canvas canvas, Notification n, float x, float y, float w, float itemH,
                                         Font font, int theme, Image backdrop, int fbW, int fbH, String mode) {
        if ("NavenAlpha".equals(mode)) {
            drawNavenAlpha(canvas, n, x, y, w, font);
            return;
        }
        if (isTangx(mode)) {
            drawTangxStyle(canvas, n, x, y, w, itemH, mode);
            return;
        }
        drawOneConfig(canvas, n, x, y, w, font, theme, backdrop, fbW, fbH);
    }




    private static void drawNitroGeneric(Canvas canvas, Notification n, float x, float y,
                                         float w, float itemH, float factor) {
        Font titleFont = SkiaFontManager.getFont("nitro-misans-bold", NITRO_FONT);
        Font messageFont = SkiaFontManager.getFont("nitro-misans", NITRO_FONT);
        if (titleFont == null || messageFont == null) return;


        float rectX = x + w * (1f - factor) / 2f;
        float rectW = w * factor;
        if (rectW <= 0.5f) return;
        io.github.humbleui.types.RRect rect = io.github.humbleui.types.RRect.makeXYWH(
                rectX, y, rectW, itemH, NITRO_RADIUS);


        try (Paint paint = new Paint()) {
            paint.setAntiAlias(true);
            paint.setColor(0x00000000);
            paint.setAlphaf(factor * 0.2f);
            paint.setImageFilter(ImageFilter.makeDropShadow(0, 0, 7, 7, 0xA0000000));
            canvas.drawRRect(rect, paint);
        }

        canvas.save();
        canvas.clipRRect(rect, ClipMode.INTERSECT, true);


        float centreY = y + itemH / 2f;
        String title = n.nitroTitle();
        String message = n.getMessage();
        float titleW = SkiaRenderer.getStringWidth(title, titleFont);

        int titleColor = ((int) (255f * factor * 0.8f) << 24) | 0xFFFFFF;
        int msgColor = ((int) (255f * factor * 0.6f) << 24) | 0xFFFFFF;
        int shadowColor = ((int) (255f * factor * 0.6f) << 24);

        float titleCapTop = centreY - titleFont.getMetrics().getCapHeight() / 2f;
        float titleBase = titleCapTop + titleFont.getMetrics().getCapHeight();

        SkiaRenderer.drawString(canvas, title, x + 5f + 0.5f, titleBase + 0.5f, titleFont, shadowColor);
        SkiaRenderer.drawString(canvas, title, x + 5f, titleBase, titleFont, titleColor);

        float msgCapTop = centreY - messageFont.getMetrics().getCapHeight() / 2f;
        float msgBase = msgCapTop + messageFont.getMetrics().getCapHeight();
        float msgX = x + 3f + titleW + 5f;
        SkiaRenderer.drawString(canvas, message, msgX + 0.5f, msgBase + 0.5f, messageFont, shadowColor);
        SkiaRenderer.drawString(canvas, message, msgX, msgBase, messageFont, msgColor);

        canvas.restore();
    }




    private static void drawNitroCard(Canvas canvas, Notification n, float x, float y,
                                      float w, float itemH, float alpha, int pendingCount,
                                      Image backdrop, int fbW, int fbH) {
        float fs = nitroCardFontSize() * 0.5f;
        Font titleFont = SkiaFontManager.getFont("nitro-misans-bold", fs);
        Font messageFont = SkiaFontManager.getFont("nitro-misans", Math.max(1f, fs - 1f));
        if (titleFont == null || messageFont == null) return;
        if (alpha <= 0.01f) return;

        float cardW = w;
        float cardH = itemH;


        float renderW, renderX;
        switch (nitroCardAnimStyle()) {
            case "Slide" -> {
                renderW = cardW;
                renderX = x - (1f - alpha) * 30f;
            }
            case "Scale" -> {
                renderW = cardW * alpha;
                renderX = x + (cardW - renderW) / 2f;
            }
            default -> {
                renderW = cardW;
                renderX = x;
            }
        }


        if (backdrop != null && fbW > 0 && fbH > 0) {
            canvas.save();
            canvas.clipRect(io.github.humbleui.types.Rect.makeXYWH(renderX, y, renderW, cardH), ClipMode.INTERSECT);
            BlurUtil.drawCapturedBackbuffer(canvas, backdrop, fbW, fbH, 5f, alpha);
            canvas.restore();
        }


        SkiaRenderer.drawSquircle(canvas, renderX, y, renderW, cardH, NITRO_CARD_RADIUS,
                SkiaRenderer.multiplyAlpha(0x78000000, alpha * 0.88f));


        if (nitroCardShadowOn()) {
            SkiaRenderer.drawSquircle(canvas, renderX, y, cardW, cardH, NITRO_CARD_RADIUS,
                    0, paint -> paint.setImageFilter(ImageFilter.makeDropShadowOnly(0, 0, 6, 6,
                            SkiaRenderer.multiplyAlpha(0xA0000000, alpha))));
        }


        float accentX = renderX + NITRO_CARD_PAD_X;
        float accentY = y + NITRO_CARD_PAD_Y;
        int typeColor = n.getType().getNitroColor().getRGB();
        SkiaRenderer.drawRRect(canvas, accentX, accentY, NITRO_CARD_ACCENT_W,
                cardH - NITRO_CARD_PAD_Y * 2f, NITRO_CARD_ACCENT_W / 2f,
                SkiaRenderer.multiplyAlpha(typeColor, alpha));


        float textX = accentX + NITRO_CARD_ACCENT_W + NITRO_CARD_ACCENT_GAP;
        float titleBase = y + NITRO_CARD_PAD_Y + titleFont.getMetrics().getCapHeight();
        SkiaRenderer.drawString(canvas, n.nitroTitle(), textX, titleBase, titleFont,
                ((int) (255f * alpha * 0.95f) << 24) | 0xFFFFFF);


        float msgCapTop = y + NITRO_CARD_PAD_Y + titleFont.getMetrics().getCapHeight() + 2f;
        float msgBase = msgCapTop + messageFont.getMetrics().getCapHeight();
        SkiaRenderer.drawString(canvas, n.getMessage(), textX, msgBase, messageFont,
                ((int) (255f * alpha * 0.82f) << 24) | 0xC8C8C8);


        if (nitroCardBadgeOn() && pendingCount > 0) {
            String badgeText = "+" + pendingCount;
            float badgeW = SkiaRenderer.getStringWidth(badgeText, messageFont) + 8f;
            float badgeH = messageFont.getMetrics().getCapHeight() + 4f;
            float badgeX = renderX + cardW - badgeW - 6f;
            float badgeY = y + cardH - badgeH - 5f;

            SkiaRenderer.drawRRect(canvas, badgeX, badgeY, badgeW, badgeH, badgeH / 2f,
                    SkiaRenderer.multiplyAlpha(0x78000000, alpha * 0.72f));
            float badgeBase = badgeY + 2f + messageFont.getMetrics().getCapHeight();
            SkiaRenderer.drawString(canvas, badgeText,
                    badgeX + (badgeW - SkiaRenderer.getStringWidth(badgeText, messageFont)) / 2f,
                    badgeBase, messageFont,
                    ((int) (255f * alpha * 0.85f) << 24) | 0xAAAAAA);
        }
    }


    private static void drawOneConfig(Canvas canvas, Notification n, float x, float y, float w,
                                      Font font, int theme, Image backdrop, int fbW, int fbH) {
        float grow = n.getGrow();
        float content = n.getContent();
        float drawW = w * grow;
        if (drawW <= 0.5f) return;

        int bg = SkiaRenderer.multiplyAlpha(GRAY_700, content);
        int borderLight = SkiaRenderer.multiplyAlpha(BORDER_LIGHT, content);
        int white80 = SkiaRenderer.multiplyAlpha(WHITE_80, content);
        int accent = theme;


        if (shadowOn()) {
            drawShadow(canvas, x - 1f, y - 1f, drawW + 2f, OUTER_H, RADIUS, grow);
        }


        if (backdrop != null && fbW > 0 && fbH > 0 && content > 0.01f) {
            canvas.save();
            SkiaRenderer.clipRRect(canvas, x - 1f, y - 1f, drawW + 2f, OUTER_H, RADIUS, ClipMode.INTERSECT);
            BlurUtil.drawCapturedBackbuffer(canvas, backdrop, fbW, fbH, blurRadius(), content);
            canvas.restore();
        }


        SkiaRenderer.drawRRect(canvas, x - 1f, y - 1f, drawW + 2f, OUTER_H, RADIUS, bg);
        SkiaRenderer.drawRRect(canvas, x - 1f, y - 1f, drawW + 2f, OUTER_H, RADIUS, borderLight);
        SkiaRenderer.drawRRect(canvas, x, y, drawW, INNER_H, RADIUS, bg);



        float accentH = BAR_H + (INNER_H - BAR_H) * (1f - content);
        float barW = drawW * Math.min(n.getProgress(), 1f);
        if (barW > 0.5f) {
            canvas.save();
            SkiaRenderer.clipRRect(canvas, x, y, drawW, INNER_H, RADIUS, ClipMode.INTERSECT);
            SkiaRenderer.drawRect(canvas, x, y + INNER_H - accentH, barW, accentH, accent);
            canvas.restore();
        }


        if (content > 0.01f) {
            canvas.save();
            SkiaRenderer.clipRRect(canvas, x, y, drawW, INNER_H, RADIUS, ClipMode.INTERSECT);
            float cy = y + (INNER_H - BAR_H) / 2f;
            OneConfigIcon.draw(canvas, n.getType().getIcon(),
                    x + PAD, cy - ICON_SIZE / 2f, ICON_SIZE, ICON_SIZE, white80);
            SkiaRenderer.drawString(canvas, n.displayMessage(), x + TEXT_X,
                    cy + font.getMetrics().getCapHeight() / 2f, font, white80);
            canvas.restore();
        }
    }


    private static void drawNavenAlpha(Canvas canvas, Notification n, float x, float y, float w, Font unused) {
        float alpha = n.getContent() * n.getGrow();
        if (alpha <= 0.01f) return;
        Font font = SkiaFontManager.getMedium(NAVENALPHA_FONT);
        if (font == null) return;

        if (shadowOn()) {
            drawShadow(canvas, x, y, w, NAVENALPHA_H, NAVENALPHA_RADIUS, alpha);
        }
        SkiaRenderer.drawRRect(canvas, x, y, w, NAVENALPHA_H, NAVENALPHA_RADIUS,
                ColorUtils.applyAlpha(0xFF000000, 100 / 255f * alpha));
        SkiaRenderer.drawString(canvas, n.displayMessage(), x + 6f,
                y + NAVENALPHA_H / 2f + font.getMetrics().getCapHeight() / 2f,
                font, ColorUtils.applyAlpha(0xFFFFFFFF, alpha));
    }


    private static void drawTangxStyle(Canvas canvas, Notification n, float x, float y,
                                       float w, float itemH, String mode) {
        drawTangxStyle(canvas, n, x, y, w, itemH, mode, -1f, -1f);
    }

    private static void drawTangxStyle(Canvas canvas, Notification n, float x, float y,
                                       float w, float itemH, String mode,
                                       float previewAlpha, float previewProgress) {
        Font xyFont = SkiaFontManager.getXyFont(TANGX_FONT_SIZE);
        if (xyFont == null) return;

        float grow = previewAlpha >= 0f ? 1f : n.getGrow();
        float alpha = previewAlpha >= 0f ? previewAlpha : n.getContent() * grow;
        if (alpha <= 0.01f) return;
        float drawW = w * grow;
        float h = itemH;


        float percentage = previewProgress >= 0f ? previewProgress : Math.min(1f, 1f - n.getProgress());
        String message = n.displayMessage();
        int typeColor = n.getType().getTangxColor().getRGB();
        String icon = n.getType().getTangxIcon();

        canvas.save();
        canvas.clipRect(io.github.humbleui.types.Rect.makeXYWH(x - 2f, y - 2f, drawW + 4f, h + 4f));

        switch (mode) {

            case "Lettuce" -> {
                int bg = ColorUtils.applyAlpha(0xFF000000, 70 / 255f * alpha);
                int fill = ColorUtils.applyAlpha(ColorUtils.interpolate(0xFF000000, typeColor, 0.65f), alpha);
                SkiaRenderer.drawRect(canvas, x, y, drawW, h, bg);
                SkiaRenderer.drawRect(canvas, x, y, drawW * percentage, h, fill);
                drawTangxIcon(canvas, n, x, y, h, xyFont, icon, typeColor, alpha, false);
            }

            case "Naven" -> {
                int color = ColorUtils.applyAlpha(typeColor, alpha);
                SkiaRenderer.drawRRect(canvas, x, y, drawW, h, 4f, color);

                float textY = y + h / 2f - (xyFont.getMetrics().getAscent() + xyFont.getMetrics().getDescent()) / 2f;
                SkiaRenderer.drawString(canvas, message, x + 6f, textY, xyFont,
                        ColorUtils.applyAlpha(0xFFFFFFFF, alpha));
            }

            case "Simple" -> {
                SkiaRenderer.drawRect(canvas, x, y, drawW, h, ColorUtils.applyAlpha(0xFF000000, 76 / 255f * alpha));
                SkiaRenderer.drawRect(canvas, x, y, 1f, h, ColorUtils.applyAlpha(typeColor, alpha));
                drawTangxIcon(canvas, n, x, y, h, xyFont, "\uEBF8", 0xFFFFFFFF, alpha, true);
            }

            default -> {
                SkiaRenderer.drawRect(canvas, x, y, drawW, h, ColorUtils.applyAlpha(0xFF000000, 100 / 255f * alpha));
                SkiaRenderer.drawRect(canvas, x, y + h - 1f, drawW * percentage, 1f,
                        ColorUtils.applyAlpha(typeColor, alpha));
                drawTangxIcon(canvas, n, x, y, h, xyFont, icon, typeColor, alpha, false);
            }
        }
        canvas.restore();
    }


    private static void drawTangxIcon(Canvas canvas, Notification n, float x, float y, float h,
                                      Font xyFont, String icon, int iconColor, float alpha,
                                      boolean material) {
        Font iconFont = material
                ? SkiaFontManager.getXyMaterial(TANGX_FONT_SIZE)
                : SkiaFontManager.getXyIcon(TANGX_FONT_SIZE);
        if (iconFont == null) return;



        float iconX = x + 5f;
        float iconY = y + h / 2f - (iconFont.getMetrics().getAscent() + iconFont.getMetrics().getDescent()) / 2f;
        SkiaRenderer.drawString(canvas, icon, iconX, iconY, iconFont, ColorUtils.applyAlpha(iconColor, alpha));

        float textX = iconX + SkiaRenderer.getStringWidth(icon, iconFont) + 5f;
        float textY = y + h / 2f - (xyFont.getMetrics().getAscent() + xyFont.getMetrics().getDescent()) / 2f;
        SkiaRenderer.drawString(canvas, n.displayMessage(), textX, textY, xyFont,
                ColorUtils.applyAlpha(0xFFFFFFFF, alpha));
    }


    private static void drawShadow(Canvas canvas, float x, float y, float w, float h, float r, float alpha) {
        int color = SkiaRenderer.multiplyAlpha(SHADOW_COLOR, alpha);
        float sb = shadowRadius();
        try (Paint paint = new Paint()) {
            paint.setColor(color);
            paint.setImageFilter(ImageFilter.makeBlur(sb, sb, FilterTileMode.DECAL));
            canvas.save();
            SkiaRenderer.clipRRect(canvas, x - SHADOW_SPREAD, y - SHADOW_SPREAD,
                    w + 2f * SHADOW_SPREAD, h + 2f * SHADOW_SPREAD, r + SHADOW_SPREAD, ClipMode.DIFFERENCE);
            canvas.drawRRect(RRect.makeXYWH(x - SHADOW_SPREAD, y - SHADOW_SPREAD,
                    w + 2f * SHADOW_SPREAD, h + 2f * SHADOW_SPREAD, r + SHADOW_SPREAD), paint);
            canvas.restore();
        }
    }




    public static float previewWidth() {
        return previewWidth("OneConfig");
    }

    public static float previewWidth(String mode) {
        if (isIsland(mode)) return NitroDynamicIsland.previewWidth();
        Notification probe = new Notification(NotificationType.SUCCESS, "Module Enabled", 3000L);
        Font font = SkiaFontManager.getInterMedium(FONT_SIZE);
        if (font == null) return 120f;
        float w = Math.max(notificationWidth(probe, font, mode),
                notificationWidth(new Notification(NotificationType.ERROR, "Module Disabled", 3000L), font, mode));

        if (isNitroCard(mode) && "Slide".equals(nitroCardAnimStyle())) w += 30f;

        return Math.max(w, 110f) + ("OneConfig".equals(mode) ? 2f : 0f);
    }

    public static float previewHeight() {
        return previewHeight("OneConfig");
    }

    public static float previewHeight(String mode) {
        if (isIsland(mode)) return NitroDynamicIsland.previewHeight();

        return 2f * itemHeight(mode) + itemGap(mode) + 10f;
    }


    public static void renderPreview(Canvas canvas, float x, float y, float w, float h, float alpha,
                                     boolean topToBottom, float scale) {
        renderPreview(canvas, x, y, w, h, alpha, topToBottom, scale, "OneConfig");
    }


    public static void renderPreview(Canvas canvas, float x, float y, float w, float h, float alpha,
                                     boolean topToBottom, float scale, String mode) {

        if (isIsland(mode)) {
            canvas.save();
            canvas.translate(x, y);
            canvas.scale(scale, scale);
            canvas.translate(-x, -y);
            NitroDynamicIsland.drawPreview(canvas, x, y + 5f, alpha);
            canvas.restore();
            return;
        }

        Font font = SkiaFontManager.getInterMedium(FONT_SIZE);
        if (font == null) return;

        float itemH = itemHeight(mode);
        float gap = itemGap(mode);

        canvas.save();
        canvas.translate(x, y);
        canvas.scale(scale, scale);
        canvas.translate(-x, -y);

        if (topToBottom) {
            drawPreview(canvas, x + 1f, y + 5, "Module Enabled", NotificationType.SUCCESS, alpha, font, itemH, mode);
            drawPreview(canvas, x + 1f, y + 5 + itemH + gap, "Module Disabled", NotificationType.ERROR, alpha * 0.7f, font, itemH, mode);
        } else {
            drawPreview(canvas, x + 1f, y + h - itemH - 5, "Module Enabled", NotificationType.SUCCESS, alpha, font, itemH, mode);
            drawPreview(canvas, x + 1f, y + h - 2 * itemH - gap - 5, "Module Disabled", NotificationType.ERROR, alpha * 0.7f, font, itemH, mode);
        }

        canvas.restore();
    }

    private static void drawPreview(Canvas canvas, float x, float y, String message, NotificationType type,
                                    float alpha, Font font, float itemH, String mode) {
        if (alpha <= 0.01f) return;


        if (isNitroGeneric(mode)) {
            Notification probe = new Notification(type, message, 3000L);
            drawNitroGeneric(canvas, probe, x, y, notificationWidth(probe, font, mode), itemH, 1f);
            return;
        }

        if (isNitroCard(mode)) {
            Notification probe = new Notification(type, message, 3000L);
            int pending = type == NotificationType.ERROR ? 1 : 0;
            drawNitroCard(canvas, probe, x, y, notificationWidth(probe, font, mode), itemH, alpha, pending, null, 0, 0);
            return;
        }

        if ("NavenAlpha".equals(mode)) {
            Font f = SkiaFontManager.getMedium(NAVENALPHA_FONT);
            if (f == null) return;
            if (shadowOn()) {
                drawShadow(canvas, x, y, previewWidth(mode), NAVENALPHA_H, NAVENALPHA_RADIUS, alpha);
            }
            SkiaRenderer.drawRRect(canvas, x, y, previewWidth(mode), NAVENALPHA_H, NAVENALPHA_RADIUS,
                    ColorUtils.applyAlpha(0xFF000000, 100 / 255f * alpha));
            SkiaRenderer.drawString(canvas, message, x + 6f,
                    y + NAVENALPHA_H / 2f + f.getMetrics().getCapHeight() / 2f,
                    f, ColorUtils.applyAlpha(0xFFFFFFFF, alpha));
            return;
        }
        if (isTangx(mode)) {

            Notification preview = new Notification(type, message, 3000L);
            drawTangxStyle(canvas, preview, x, y, notificationWidth(preview, font, mode), itemH, mode, alpha, 0.6f);
            return;
        }

        float w = Math.max(notificationWidth(new Notification(type, message, 3000L), font, mode), 110f);

        int bg = SkiaRenderer.multiplyAlpha(GRAY_700, alpha);
        int borderLight = SkiaRenderer.multiplyAlpha(BORDER_LIGHT, alpha);
        int white80 = SkiaRenderer.multiplyAlpha(WHITE_80, alpha);
        int accent = SkiaRenderer.multiplyAlpha(themeColor(), alpha);

        if (shadowOn()) {
            drawShadow(canvas, x - 1f, y - 1f, w + 2f, OUTER_H, RADIUS, alpha);
        }

        SkiaRenderer.drawRRect(canvas, x - 1f, y - 1f, w + 2f, OUTER_H, RADIUS, bg);
        SkiaRenderer.drawRRect(canvas, x - 1f, y - 1f, w + 2f, OUTER_H, RADIUS, borderLight);
        SkiaRenderer.drawRRect(canvas, x, y, w, INNER_H, RADIUS, bg);


        canvas.save();
        SkiaRenderer.clipRRect(canvas, x, y, w, INNER_H, RADIUS, ClipMode.INTERSECT);
        SkiaRenderer.drawRect(canvas, x, y + INNER_H - BAR_H, w * 0.6f, BAR_H, accent);
        canvas.restore();

        float cy = y + (INNER_H - BAR_H) / 2f;
        OneConfigIcon.draw(canvas, type.getIcon(),
                x + PAD, cy - ICON_SIZE / 2f, ICON_SIZE, ICON_SIZE, white80);
        SkiaRenderer.drawString(canvas, message, x + TEXT_X,
                cy + font.getMetrics().getCapHeight() / 2f, font, white80);
    }
}
