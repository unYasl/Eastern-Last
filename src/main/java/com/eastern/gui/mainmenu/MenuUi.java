package com.eastern.gui.mainmenu;

import com.eastern.ui.staraingui.StarainFonts;
import com.eastern.util.ColorUtils;
import com.eastern.util.ThemeColorUtil;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.ClipMode;
import io.github.humbleui.skija.FilterBlurMode;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.MaskFilter;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.PaintMode;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;

// 主菜单系屏幕共享的 Starain 视觉样式助手：玻璃面板 / 玻璃按钮 / 圆形图标钮 / 输入框
// 与 TitleRenderer 的主菜单视觉完全同源（配色、圆角、capHeight 居中公式）
public final class MenuUi {

    private MenuUi() {
    }

    public static final int TEXT_PRIMARY = 0xFFE9F9FF;
    public static final int TEXT_SECONDARY = 0xB8E9F9FF;
    public static final int TEXT_TERTIARY = 0x7DE9F9FF;
    public static final int GLASS_BG = 0x960A0A12;
    public static final int DANGER = 0xFFE74C3C;

    private static final Paint FILL = new Paint();
    private static final Paint STROKE = new Paint();
    private static final Paint SHADOW = new Paint();

    public static int accent() {
        return ThemeColorUtil.getThemeColor();
    }

    // 玻璃大面板：背景模糊取景 + 深色底 + 外阴影（Starain 手法）
    public static void drawPanel(Canvas canvas, MenuBackground bg, float x, float y, float w, float h, float r) {
        RRect rr = RRect.makeXYWH(x, y, w, h, r);

        SHADOW.reset();
        SHADOW.setAntiAlias(true);
        SHADOW.setColor(0xB4000000);
        SHADOW.setMaskFilter(MaskFilter.makeBlur(FilterBlurMode.NORMAL, 3f));
        canvas.save();
        canvas.clipRRect(rr, ClipMode.DIFFERENCE, true);
        canvas.drawRRect(rr, SHADOW);
        canvas.restore();
        SHADOW.setMaskFilter(null);

        canvas.save();
        canvas.clipRRect(rr, true);
        if (bg != null) {
            bg.drawBackdropBlurLayer(canvas, 0.6f, bg.getDx(), bg.getDy(), Float.MAX_VALUE, Float.MAX_VALUE);
        }
        FILL.setColor(GLASS_BG);
        canvas.drawRRect(rr, FILL);
        canvas.restore();

        // 顶部高光细边（Starain 玻璃质感）
        STROKE.reset();
        STROKE.setAntiAlias(true);
        STROKE.setMode(PaintMode.STROKE);
        STROKE.setStrokeWidth(1f);
        STROKE.setColor(0x26FFFFFF);
        canvas.drawRRect(RRect.makeXYWH(x + 0.5f, y + 0.5f, w - 1f, h - 1f, r - 0.5f), STROKE);
    }

    // 主菜单风格玻璃按钮：icon + label，hover 时 accent 描边/染色/图标微滑
    // highlighted = 常显 accent 描边（用于主操作按钮）
    public static void drawButton(Canvas canvas, MenuBackground bg, float x, float y, float w, float h,
                                  float hoverP, boolean highlighted, boolean danger,
                                  String icon, String label, float alpha) {
        if (alpha <= 0.01f) return;
        Font iconFont = StarainFonts.getIcon(18f);
        Font labelFont = StarainFonts.getMedium(14f);
        if (iconFont == null || labelFont == null) return;

        int accent = danger ? DANGER : accent();
        float radius = 10f;
        RRect rr = RRect.makeXYWH(x, y, w, h, radius);

        // 阴影
        SHADOW.reset();
        SHADOW.setAntiAlias(true);
        SHADOW.setColor(ColorUtils.applyAlpha(0x96000000, alpha));
        SHADOW.setMaskFilter(MaskFilter.makeBlur(FilterBlurMode.NORMAL, 2f));
        canvas.save();
        canvas.clipRRect(rr, ClipMode.DIFFERENCE, true);
        canvas.drawRRect(rr, SHADOW);
        canvas.restore();
        SHADOW.setMaskFilter(null);

        // 玻璃底
        int base = danger
                ? ColorUtils.interpolate(GLASS_BG, ColorUtils.applyAlpha(DANGER, 0.14f), hoverP)
                : ColorUtils.interpolate(GLASS_BG, ColorUtils.applyAlpha(accent, 0.16f), hoverP);
        canvas.save();
        canvas.clipRRect(rr, true);
        if (bg != null && hoverP > 0.05f) {
            bg.drawBackdropBlurLayer(canvas, 0.35f * hoverP * alpha, bg.getDx(), bg.getDy(), Float.MAX_VALUE, Float.MAX_VALUE);
        }
        FILL.setColor(ColorUtils.applyAlpha(base, alpha));
        canvas.drawRRect(rr, FILL);
        canvas.restore();

        // 描边：主操作常显，普通按钮 hover 渐显
        float borderP = highlighted ? Math.max(0.45f, hoverP * 0.6f) : hoverP * 0.6f;
        if (borderP > 0.01f) {
            STROKE.reset();
            STROKE.setAntiAlias(true);
            STROKE.setMode(PaintMode.STROKE);
            STROKE.setStrokeWidth(1.2f);
            STROKE.setColor(ColorUtils.applyAlpha(accent, Math.min(1f, borderP * alpha)));
            canvas.drawRRect(RRect.makeXYWH(x + 0.6f, y + 0.6f, w - 1.2f, h - 1.2f, radius - 0.6f), STROKE);
        }

        // icon + label（capHeight 居中公式）
        float iconCap = iconFont.getMetrics().getCapHeight();
        float labelCap = labelFont.getMetrics().getCapHeight();
        float iconW = iconFont.measureTextWidth(icon);
        float labelW = labelFont.measureTextWidth(label);
        float totalW = iconW + (label.isEmpty() ? 0f : 10f) + labelW;
        float cx = x + (w - totalW) / 2f + 2f * hoverP;
        float cy = y + h / 2f;

        int iconColor = ColorUtils.interpolate(TEXT_PRIMARY, accent, Math.max(hoverP, highlighted ? 0.35f : 0f));
        SkiaRenderer.drawString(canvas, icon, cx, cy + iconCap / 2f, iconFont,
                ColorUtils.applyAlpha(iconColor, alpha));
        if (!label.isEmpty()) {
            SkiaRenderer.drawString(canvas, label, cx + iconW + 10f, cy + labelCap / 2f, labelFont,
                    ColorUtils.applyAlpha(TEXT_PRIMARY, alpha));
        }
    }

    // 圆形图标按钮（返回/刷新等小钮）
    public static void drawIconButton(Canvas canvas, MenuBackground bg, float x, float y, float size,
                                      float hoverP, String icon, float alpha) {
        if (alpha <= 0.01f) return;
        Font iconFont = StarainFonts.getIcon(18f);
        if (iconFont == null) return;

        float r = size / 2f;
        RRect circle = RRect.makeXYWH(x, y, size, size, r);

        canvas.save();
        canvas.clipRRect(circle, true);
        if (bg != null && hoverP > 0.05f) {
            bg.drawBackdropBlurLayer(canvas, 0.35f * hoverP * alpha, bg.getDx(), bg.getDy(), Float.MAX_VALUE, Float.MAX_VALUE);
        }
        FILL.setColor(ColorUtils.applyAlpha(GLASS_BG, alpha));
        canvas.drawRRect(circle, FILL);
        canvas.restore();

        if (hoverP > 0.01f) {
            STROKE.reset();
            STROKE.setAntiAlias(true);
            STROKE.setMode(PaintMode.STROKE);
            STROKE.setStrokeWidth(1.2f);
            STROKE.setColor(ColorUtils.applyAlpha(accent(), Math.min(1f, 0.6f * hoverP * alpha)));
            canvas.drawRRect(RRect.makeXYWH(x + 0.6f, y + 0.6f, size - 1.2f, size - 1.2f, r - 0.6f), STROKE);
        }

        int iconCol = ColorUtils.interpolate(TEXT_PRIMARY, accent(), hoverP);
        SkiaRenderer.drawCenteredString(canvas, icon, x + size / 2f, y + size / 2f, iconFont,
                ColorUtils.applyAlpha(iconCol, alpha));
    }

    // 文本输入框：搜索框/表单域，focused 时 accent 描边 + 闪烁光标
    public static void drawTextField(Canvas canvas, float x, float y, float w, float h,
                                     float focusP, float hoverP, String text, String placeholder,
                                     boolean caretVisible, float alpha) {
        if (alpha <= 0.01f) return;
        Font font = StarainFonts.getRegular(13f);
        if (font == null) return;

        RRect rr = RRect.makeXYWH(x, y, w, h, 8f);

        FILL.setColor(ColorUtils.applyAlpha(0x66000000, alpha));
        canvas.drawRRect(rr, FILL);

        if (hoverP > 0.01f || focusP > 0.01f) {
            STROKE.reset();
            STROKE.setAntiAlias(true);
            STROKE.setMode(PaintMode.STROKE);
            STROKE.setStrokeWidth(1f);
            int strokeCol = focusP > 0.5f ? accent() : 0x40FFFFFF;
            STROKE.setColor(ColorUtils.applyAlpha(strokeCol,
                    Math.min(1f, Math.max(focusP, hoverP * 0.5f) * alpha)));
            canvas.drawRRect(RRect.makeXYWH(x + 0.5f, y + 0.5f, w - 1f, h - 1f, 7.5f), STROKE);
        }

        float cap = font.getMetrics().getCapHeight();
        float cy = y + h / 2f;
        float padX = 12f;
        float maxW = w - padX * 2f;

        if (text.isEmpty()) {
            SkiaRenderer.drawString(canvas, placeholder, x + padX, cy + cap / 2f, font,
                    ColorUtils.applyAlpha(TEXT_TERTIARY, alpha));
        } else {
            String shown = text;
            while (font.measureTextWidth(shown) > maxW && shown.length() > 1) {
                shown = shown.substring(1);
            }
            SkiaRenderer.drawString(canvas, shown, x + padX, cy + cap / 2f, font,
                    ColorUtils.applyAlpha(TEXT_PRIMARY, alpha));
            if (caretVisible && focusP > 0.5f) {
                float textW = font.measureTextWidth(shown);
                SkiaRenderer.drawRect(canvas, x + padX + textW + 2f, y + 7f, 1f, h - 14f,
                        ColorUtils.applyAlpha(TEXT_PRIMARY, alpha));
            }
        }
    }

    public static boolean hit(Rect r, double mx, double my) {
        return r != null && r.contains((float) mx, (float) my);
    }

    public static Font medium(float size) {
        Font f = StarainFonts.getMedium(size);
        return f != null ? f : SkiaFontManager.getMedium(size);
    }

    public static Font regular(float size) {
        Font f = StarainFonts.getRegular(size);
        return f != null ? f : SkiaFontManager.getRegular(size);
    }
}
