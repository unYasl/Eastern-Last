package com.eastern.gui.mainmenu;

import com.eastern.Eastern;
import com.eastern.gui.startup.StartupOverlayManager;
import com.eastern.ui.staraingui.StarainColors;
import com.eastern.ui.staraingui.StarainFonts;
import com.eastern.ui.staraingui.StarainIcon;
import com.eastern.util.ColorUtils;
import com.eastern.util.MathUtil;
import com.eastern.util.ThemeColorUtil;
import com.eastern.util.font.Icon;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.*;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;
import net.minecraft.client.MinecraftClient;

import java.awt.Color;
import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;

import static com.eastern.util.UiMathUtil.easeOutCubic;

// Starain 视觉语言的主菜单：居中 Logo + 玻璃按钮列
// 背景走 MenuBackground.shared() 共享单例——返回主菜单不再重新读盘/模糊/预缩放（曾是返回卡顿的根因）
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

    private final MenuBackground background = MenuBackground.shared();

    private Image avatarImage;
    private Image logoImage;

    private final Rect[] buttonRects = new Rect[BUTTON_TYPES.length];
    private final float[] hoverProgress = new float[BUTTON_TYPES.length];
    private Rect userCardRect;
    private Rect backgroundBtnRect;
    private float userCardHover = 0f;
    private float bgBtnHover = 0f;
    private long lastFrameTime = System.currentTimeMillis();

    private Font titleFont;
    private Font subtitleFont;
    private Font logoFont;
    private Font labelFont;
    private Font btnIconFont;
    private Font chipNameFont;
    private Font chipSubFont;
    private Font smallIconFont;
    private Font avatarIconFont;
    private float fontUi = -1f;

    private float[] btnIconWidths;
    private float[] btnLabelWidths;
    private float btnIconCapHeight;
    private float labelCapHeight;

    private float fbWCur = 0f, fbHCur = 0f;

    private final Paint fillPaint = new Paint();
    private final Paint strokePaint = new Paint();
    private final Paint shadowPaint = new Paint();

    private static final int TEXT_PRIMARY = 0xFFE9F9FF;
    private static final int TEXT_TERTIARY = 0x7DE9F9FF;
    private static final int GLASS_BG = 0x960A0A12;

    private boolean bgLoaded;

    public void init() {
        background.init();
        if (!bgLoaded) {
            updateAvatar();
            loadLogo();
            bgLoaded = true;
        }

        strokePaint.setMode(PaintMode.STROKE);
        strokePaint.setStrokeWidth(1.2f);
        shadowPaint.setAntiAlias(true);

        fontUi = -1f;
        lastFrameTime = System.currentTimeMillis();
    }

    // 供背景选择 overlay 调用：换背景后重载
    public void reloadBackground() {
        background.reload();
    }

    private void refreshFonts(float ui) {
        titleFont = fontOr(StarainFonts.getMedium(46f * ui), SkiaFontManager.getMedium(46f * ui));
        subtitleFont = fontOr(StarainFonts.getRegular(15f * ui), SkiaFontManager.getRegular(15f * ui));
        logoFont = fontOr(StarainFonts.getIcon(46f * ui), SkiaFontManager.getIcon(46f * ui));
        labelFont = fontOr(StarainFonts.getMedium(17f * ui), SkiaFontManager.getMedium(17f * ui));
        btnIconFont = fontOr(SkiaFontManager.getIcon(20f * ui), StarainFonts.getIcon(20f * ui));
        chipNameFont = fontOr(StarainFonts.getMedium(16f * ui), SkiaFontManager.getMedium(16f * ui));
        chipSubFont = fontOr(StarainFonts.getRegular(13f * ui), SkiaFontManager.getRegular(13f * ui));
        smallIconFont = fontOr(SkiaFontManager.getIcon(24f * ui), StarainFonts.getIcon(24f * ui));
        avatarIconFont = fontOr(SkiaFontManager.getIcon(30f * ui), StarainFonts.getIcon(30f * ui));
        fontUi = ui;

        if (btnIconFont != null && labelFont != null) {
            btnIconWidths = new float[BUTTON_TYPES.length];
            btnLabelWidths = new float[BUTTON_TYPES.length];
            for (int i = 0; i < BUTTON_TYPES.length; i++) {
                btnIconWidths[i] = btnIconFont.measureTextWidth(BUTTON_TYPES[i].icon);
                btnLabelWidths[i] = labelFont.measureTextWidth(BUTTON_TYPES[i].label);
            }
            btnIconCapHeight = btnIconFont.getMetrics().getCapHeight();
            labelCapHeight = labelFont.getMetrics().getCapHeight();
        }
    }

    private static Font fontOr(Font primary, Font fallback) {
        return primary != null ? primary : fallback;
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

    private void loadLogo() {
        try {
            if (logoImage != null) logoImage.close();
            try (InputStream is = TitleRenderer.class.getResourceAsStream("/assets/eastern/icon.png")) {
                logoImage = is != null ? Image.makeDeferredFromEncodedBytes(is.readAllBytes()) : null;
            }
        } catch (Exception e) {
            logoImage = null;
        }
    }

    private boolean firstDrawLogged;

    public void draw(Canvas canvas, float w, float h, float anim, double mouseX, double mouseY, float uiAlpha) {
        long now = System.currentTimeMillis();
        float delta = Math.min((now - lastFrameTime) / 1000f, 0.1f);
        lastFrameTime = now;

        if (!firstDrawLogged) {
            Eastern.logger.info("[TitleRenderer] draw() first frame: sharedBackground videoActive={}",
                    background.isVideoBackgroundActive());
            firstDrawLogged = true;
        }

        canvas.clear(0xFF000000);

        fbWCur = w;
        fbHCur = h;

        // 共享背景（0.714 × 内部 0.35 ≈ 0.25，与主菜单原暗化强度一致）
        background.draw(canvas, w, h, mouseX, mouseY, 0.714f * anim);

        // 背景选择 overlay 打开时叠加全屏模糊
        float blurAlpha = 1f - uiAlpha;
        if (blurAlpha > 0.01f) {
            background.drawBackdropBlurLayer(canvas, blurAlpha, background.getDx(), background.getDy(), w, h);
        }

        if (uiAlpha <= 0.01f) return;

        float ui = Math.max(0.65f, Math.min(1.8f, h / 1080f));
        if (fontUi < 0f || Math.abs(ui - fontUi) > 0.02f) {
            refreshFonts(ui);
        }

        float combinedAnim = anim * uiAlpha;
        float ease = easeOutCubic(anim);
        boolean hoverable = anim > 0.9f && uiAlpha > 0.9f;

        // ===== 居中主区块：Logo + 标题 + 按钮列 =====
        float btnW = 280f * ui;
        float btnH = 48f * ui;
        float btnSp = 10f * ui;
        float quitExtraGap = 14f * ui;
        float buttonsH = BUTTON_TYPES.length * btnH
                + (BUTTON_TYPES.length - 1) * btnSp + quitExtraGap;
        float logoBlockH = 172f * ui;
        float gapLogoButtons = 42f * ui;
        float totalH = logoBlockH + gapLogoButtons + buttonsH;
        float topY = (h - totalH) * 0.44f;
        float enterY = (1f - ease) * 60f * ui;
        float cx = w / 2f;

        drawLogoBlock(canvas, cx, topY + enterY, ui, combinedAnim);

        float by = topY + logoBlockH + gapLogoButtons + enterY;
        for (int i = 0; i < BUTTON_TYPES.length; i++) {
            float stagger = Math.max(0f, Math.min(1f, (anim - 0.08f - i * 0.07f) / 0.45f));
            float sEase = easeOutCubic(stagger);
            float y = by + i * (btnH + btnSp) + (i == BUTTON_TYPES.length - 1 ? quitExtraGap : 0f)
                    + (1f - sEase) * 34f * ui;
            float bAlpha = combinedAnim * sEase;

            Rect rect = Rect.makeXYWH(cx - btnW / 2f, y, btnW, btnH);
            buttonRects[i] = rect;

            boolean hov = hoverable && rect.contains((float) mouseX, (float) mouseY);
            hoverProgress[i] = MathUtil.lerp(delta * 15f, hoverProgress[i], hov ? 1f : 0f);

            drawMenuButton(canvas, i, rect, hoverProgress[i], bAlpha);
        }

        // ===== 左下角用户卡片 =====
        float chipW = 264f * ui;
        float chipH = 64f * ui;
        float chipX = 36f * ui - (1f - ease) * 120f * ui;
        float chipY = h - chipH - 36f * ui;
        drawUserCard(canvas, chipX, chipY, chipW, chipH, ui, combinedAnim, delta, mouseX, mouseY);

        // ===== 右上角背景选择按钮 =====
        float ibSize = 48f * ui;
        float ibX = w - ibSize - 36f * ui + (1f - ease) * 120f * ui;
        float ibY = 36f * ui;
        backgroundBtnRect = Rect.makeXYWH(ibX, ibY, ibSize, ibSize);
        boolean ibHover = hoverable && backgroundBtnRect.contains((float) mouseX, (float) mouseY);
        bgBtnHover = MathUtil.lerp(delta * 12f, bgBtnHover, ibHover ? 1f : 0f);
        drawIconButton(canvas, ibX, ibY, ibSize, Icon.PALETTE, combinedAnim, bgBtnHover);

        // ===== 右下角版权文字 =====
        if (subtitleFont != null) {
            String footer = "Eastern Client · Beta";
            float fw = subtitleFont.measureTextWidth(footer);
            SkiaRenderer.drawString(canvas, footer, w - 36f * ui - fw, h - 30f * ui,
                    subtitleFont, ColorUtils.applyAlpha(TEXT_TERTIARY, combinedAnim));
        }
    }

    private void drawLogoBlock(Canvas canvas, float cx, float y, float ui, float alpha) {
        if (titleFont == null) return;

        // 客户端 icon：accent 呼吸渐变光晕 + icon.png
        float logoSize = 96f * ui;
        float logoX = cx - logoSize / 2f;
        float logoY = y;

        Color grad = StarainColors.interpolateColorsBackAndForth(20, 1,
                new Color(getAccentColor(), true), Color.WHITE, false);
        shadowPaint.reset();
        shadowPaint.setAntiAlias(true);
        shadowPaint.setColor(ColorUtils.applyAlpha(grad.getRGB(), Math.min(1f, alpha * 0.55f)));
        shadowPaint.setMaskFilter(MaskFilter.makeBlur(FilterBlurMode.NORMAL, 14f));
        canvas.drawCircle(cx, logoY + logoSize / 2f, logoSize * 0.42f, shadowPaint);
        shadowPaint.setMaskFilter(null);

        if (logoImage != null) {
            try (Paint p = new Paint()) {
                p.setAlphaf(alpha);
                canvas.drawImageRect(logoImage,
                        Rect.makeWH(logoImage.getWidth(), logoImage.getHeight()),
                        Rect.makeXYWH(logoX, logoY, logoSize, logoSize),
                        SamplingMode.LINEAR, p, true);
            }
        } else if (logoFont != null) {
            // icon.png 加载失败时回退到字体图标
            float logoW = logoFont.measureTextWidth(StarainIcon.LOGO);
            float logoBaseline = logoY + (logoSize + logoFont.getMetrics().getCapHeight()) / 2f;
            SkiaRenderer.drawString(canvas, StarainIcon.LOGO, cx - logoW / 2f, logoBaseline, logoFont,
                    ColorUtils.applyAlpha(0xFFFFFFFF, alpha));
        }

        // 标题
        float titleW = titleFont.measureTextWidth("EASTERN");
        float titleBaseline = y + logoSize + 26f * ui + titleFont.getMetrics().getCapHeight();
        SkiaRenderer.drawString(canvas, "EASTERN", cx - titleW / 2f, titleBaseline, titleFont,
                ColorUtils.applyAlpha(TEXT_PRIMARY, alpha));
    }

    private void drawMenuButton(Canvas canvas, int index, Rect rect, float hoverP, float alpha) {
        if (alpha <= 0.01f || btnIconFont == null || labelFont == null) return;

        ButtonType type = BUTTON_TYPES[index];
        int accent = getAccentColor();
        float x = rect.getLeft(), y = rect.getTop();
        float bw = rect.getWidth(), bh = rect.getHeight();
        float radius = 10f;

        // 阴影（Starain 手法：裁掉内部，外圈模糊）
        RRect rr = RRect.makeXYWH(x, y, bw, bh, radius);
        shadowPaint.reset();
        shadowPaint.setAntiAlias(true);
        shadowPaint.setColor(ColorUtils.applyAlpha(0xB4000000, alpha));
        shadowPaint.setMaskFilter(MaskFilter.makeBlur(FilterBlurMode.NORMAL, 2.5f));
        canvas.save();
        canvas.clipRRect(rr, ClipMode.DIFFERENCE, true);
        canvas.drawRRect(rr, shadowPaint);
        canvas.restore();
        shadowPaint.setMaskFilter(null);

        // 玻璃底：深色 → hover 混入 accent
        int bg = ColorUtils.interpolate(GLASS_BG, ColorUtils.applyAlpha(accent, 0.16f), hoverP);
        canvas.save();
        canvas.clipRRect(rr, true);
        fillPaint.setColor(ColorUtils.applyAlpha(bg, alpha));
        canvas.drawRRect(rr, fillPaint);
        canvas.restore();

        // hover accent 描边
        if (hoverP > 0.01f) {
            strokePaint.setColor(ColorUtils.applyAlpha(accent, Math.min(1f, 0.6f * hoverP * alpha)));
            strokePaint.setStrokeWidth(1.2f);
            canvas.drawRRect(RRect.makeXYWH(x + 0.6f, y + 0.6f, bw - 1.2f, bh - 1.2f, radius - 0.6f), strokePaint);
        }

        // icon + label，垂直居中用 capHeight 公式，hover 时 icon 微滑 + 染色
        float iconX = x + 20f + 3f * hoverP;
        float cy = y + bh / 2f;
        int iconColor = ColorUtils.interpolate(0xFFE9F9FF, accent, hoverP);
        SkiaRenderer.drawString(canvas, type.icon, iconX, cy + btnIconCapHeight / 2f, btnIconFont,
                ColorUtils.applyAlpha(iconColor, alpha));

        float labelX = iconX + btnIconWidths[index] + 14f;
        SkiaRenderer.drawString(canvas, type.label, labelX, cy + labelCapHeight / 2f, labelFont,
                ColorUtils.applyAlpha(TEXT_PRIMARY, alpha));
    }

    private void drawUserCard(Canvas canvas, float x, float y, float cw, float ch, float ui,
                              float anim, float delta, double mx, double my) {
        userCardRect = Rect.makeXYWH(x, y, cw, ch);
        boolean hovered = userCardRect.contains((float) mx, (float) my);
        userCardHover = MathUtil.lerp(delta * 12f, userCardHover, hovered ? 1f : 0f);
        float p = userCardHover;

        drawGlassRect(canvas, x, y, cw, ch, 16f, GLASS_BG, anim);

        if (p > 0.01f) {
            strokePaint.setColor(ColorUtils.applyAlpha(getAccentColor(), Math.min(1f, 0.55f * p * anim)));
            strokePaint.setStrokeWidth(1.2f);
            canvas.drawRRect(RRect.makeXYWH(x + 0.6f, y + 0.6f, cw - 1.2f, ch - 1.2f, 15.4f), strokePaint);
        }

        float avSize = 42f * ui;
        float avX = x + 12f * ui;
        float avY = y + (ch - avSize) / 2f;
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
            SkiaRenderer.drawRect(canvas, avX, avY, avSize, avSize, ColorUtils.applyAlpha(0xFF26304A, anim));
            if (avatarIconFont != null) {
                SkiaRenderer.drawCenteredString(canvas, StarainIcon.PERSON,
                        avX + avSize / 2f, avY + avSize / 2f, avatarIconFont,
                        ColorUtils.applyAlpha(0xFFFFFFFF, anim));
            }
        }
        canvas.restore();

        if (chipNameFont != null && chipSubFont != null) {
            float tX = avX + avSize + 14f * ui;
            float cy = y + ch / 2f;
            SkiaRenderer.drawString(canvas, StartupOverlayManager.getUserName(),
                    tX, cy - 4f, chipNameFont, ColorUtils.applyAlpha(TEXT_PRIMARY, anim));
            String label = hovered ? "Click to Logout" : "Welcome back";
            SkiaRenderer.drawString(canvas, label, tX, cy + 16f * ui, chipSubFont,
                    ColorUtils.applyAlpha(hovered ? getAccentColor() : TEXT_TERTIARY, anim));
        }
    }

    private void drawIconButton(Canvas canvas, float x, float y, float size, String icon,
                                float alpha, float hoverP) {
        if (alpha <= 0.01f) return;

        float r = size / 2f;
        RRect circle = RRect.makeXYWH(x, y, size, size, r);

        canvas.save();
        canvas.clipRRect(circle, true);
        fillPaint.setColor(ColorUtils.applyAlpha(GLASS_BG, alpha));
        canvas.drawRRect(circle, fillPaint);
        canvas.restore();

        if (hoverP > 0.01f) {
            strokePaint.setColor(ColorUtils.applyAlpha(getAccentColor(), Math.min(1f, 0.6f * hoverP * alpha)));
            strokePaint.setStrokeWidth(1.2f);
            canvas.drawRRect(RRect.makeXYWH(x + 0.6f, y + 0.6f, size - 1.2f, size - 1.2f, r - 0.6f), strokePaint);
        }

        if (smallIconFont != null) {
            int iconCol = ColorUtils.interpolate(0xFFE9F9FF, getAccentColor(), hoverP);
            SkiaRenderer.drawCenteredString(canvas, icon, x + size / 2f, y + size / 2f, smallIconFont,
                    ColorUtils.applyAlpha(iconCol, alpha));
        }
    }

    // 供背景选择 overlay 调用：圆角区域内画背景模糊
    public void drawOverlayBackdropBlur(Canvas canvas, float x, float y, float w, float h, float radius,
                                        float alpha, double mouseX, double mouseY, float fbW, float fbH) {
        if (canvas == null || alpha <= 0.01f || w <= 0f || h <= 0f || fbW <= 0f || fbH <= 0f) {
            return;
        }
        background.drawBackdropBlurClipped(canvas, x, y, w, h, radius, alpha, mouseX, mouseY, fbW, fbH);
    }

    public boolean isVideoBackgroundActive() {
        return background.isVideoBackgroundActive();
    }

    private void drawGlassRect(Canvas canvas, float x, float y, float w, float h, float r, int color, float alpha) {
        canvas.save();
        RRect rr = RRect.makeXYWH(x, y, w, h, r);
        canvas.clipRRect(rr, true);
        background.drawBackdropBlurLayer(canvas, alpha * 0.5f, background.getDx(), background.getDy(), fbWCur, fbHCur);
        fillPaint.setColor(ColorUtils.applyAlpha(color, alpha));
        canvas.drawRRect(rr, fillPaint);
        canvas.restore();
    }

    private int getAccentColor() {
        return ThemeColorUtil.getThemeColor();
    }

    public void dispose() {
        // 共享背景不在此释放（由 MainMenu.removed 统一 release）
        if (avatarImage != null) {
            avatarImage.close();
            avatarImage = null;
        }
        if (logoImage != null) {
            logoImage.close();
            logoImage = null;
        }
        bgLoaded = false;
        firstDrawLogged = false;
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
