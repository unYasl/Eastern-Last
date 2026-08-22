package com.eastern.ui.hud;

import com.eastern.Eastern;
import com.eastern.module.Module;
import com.eastern.module.impl.render.ClickGui;
import com.eastern.module.value.Value;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.module.value.impl.ColorValue;
import com.eastern.module.value.impl.ModeValue;
import com.eastern.module.value.impl.MultiBoolValue;
import com.eastern.module.value.impl.NumberValue;
import com.eastern.util.animation.anime.Animation;
import com.eastern.util.animation.anime.Easings;
import com.eastern.util.ColorUtils;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.skia.BlurUtil;
import com.eastern.util.skia.SkiaRenderer;
import com.eastern.ui.oneconfig.OneConfigIcon;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.ClipMode;
import io.github.humbleui.skija.Image;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.PaintMode;
import io.github.humbleui.skija.Shader;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;

import java.awt.Color;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * EditHUD 内嵌模块设置面板（OneConfig v1 视觉语言，紧凑 340px 版）。
 * <p>
 * 交互入口：右键 HUD 拖拽框 / 点击框右上角 cog（oc1/cog）。
 * 控件规格源自 OneConfigStyleGuiScreen 同款（Switch 42x24、扁平滑条、Dropdown atom、
 * Color SV+hue），主题色阶每帧从 ClickGui.Theme Color 派生，与 ClickGUI 完全联动。
 */
public final class HUDSettingsPanel {

    /* ===== 布局 ===== */
    private static final float W = 250f;
    private static final float HEADER_H = 34f;
    private static final float ROW_H = 27f;
    private static final float VIEW_MAX_H = 243f;     // 内容视口最大高（9 行）
    private static final float PAD_X = 10f;
    private static final float RADIUS = 10f;

    /* ===== 控件尺寸（行内统一引用，避免魔法数字散落） ===== */
    private static final float SWITCH_W = 34f, SWITCH_H = 20f;   // Switch 胶囊（thumb 16）
    private static final float SLIDER_TRACK_W = 72f;             // 滑条轨道（thumb 10）
    private static final float DROP_W = 96f, DROP_H = 22f;      // 下拉框
    private static final float WELL = 22f;                       // 取色 well
    private static final float POPUP_ITEM_H = 20f;               // 下拉浮层选项高
    private static final float SV_H = 88f;                      // 取色器 SV 方块高

    /* ===== 颜色（OneConfig 同款） ===== */
    private static final int PANEL_BG = 0x99232D32;      // GRAY_900 PolyGlass 60%
    private static final int GRAY_850 = 0xFF151719;
    private static final int GRAY_700 = 0xFF222326;
    private static final int GRAY_600 = 0xFF2A2C30;
    private static final int GRAY_500 = 0xFF313338;
    private static final int GRAY_400 = 0xFF373B45;
    private static final int GRAY_300 = 0xFF494F5C;
    private static final int WHITE_60 = 0x99FFFFFF;
    private static final int WHITE_80 = 0xCCFFFFFF;
    private static final int WHITE = 0xFFFFFFFF;
    private static final float BLUR_SIGMA = 14f;

    /* ===== 状态 ===== */
    final Module module;
    private float x, y, viewH, contentH;
    private float scroll, scrollTarget;
    private boolean closing;

    private final Map<BoolValue, Animation> switchAnims = new HashMap<>();
    private final Map<ModeValue, Animation> dropdownAnims = new HashMap<>();  // 浮层展开生长
    private final Map<ColorValue, Animation> colorAnims = new HashMap<>();
    private ModeValue openDropdown;      // 展开中的下拉（null 无）
    private ColorValue openColor;        // 展开中的取色器（null 无）
    private NumberValue dragSlider;      // 拖拽中的滑条
    private int dragColorPart;           // 0=SV 1=hue（拖拽中的取色部位）
    private long lastFrame;              // 滚动帧率无关衰减用

    /** 入场方向：面板在框右侧 → 从框方向（左）滑入 -1；左侧 → +1 */
    private float entryDir = -1f;

    /** EXPO_OUT 240ms：快进缓停（Apple 流体感），+ 16px 方向滑入 + 0.96→1 缩放 */
    private final Animation openAnim = new Animation(Easings.EXPO_OUT, 240);

    /* ===== 主题色阶（每帧从 ClickGui.Theme Color 派生，v1 ThemeConfig 同思路） ===== */
    private int primary500 = 0xFF1967FF, primary600 = 0xFF1452CC, primary700 = 0xFF1247B2;

    HUDSettingsPanel(Module module) {
        this.module = module;
        openAnim.setValue(0f);
        openAnim.animate(1f);
    }

    /** 面板出现位置：框右侧 12px，放不下则左侧；垂直 clamp 屏内 */
    void layout(float boxX, float boxY, float boxW, float sw, float sh) {
        float rightX = boxX + boxW + 12f;
        boolean toRight = rightX + W <= sw;
        x = toRight ? rightX : boxX - W - 12f;
        entryDir = toRight ? -1f : 1f;   // 从框的方向滑入
        contentH = visibleValues().size() * ROW_H;
        viewH = Math.min(contentH, VIEW_MAX_H);
        float h = HEADER_H + viewH + 12f;
        y = Math.max(8f, Math.min(sh - h - 8f, boxY));
    }

    private List<Value> visibleValues() {
        List<Value> out = new ArrayList<>();
        for (Value v : module.getValues()) {
            if (!v.isVisible()) continue;
            if (v instanceof MultiBoolValue mbv) {
                // 多选布尔组（Nitro BooleanListValue 同构）：子项展开为独立 Bool 行
                for (BoolValue b : mbv.getValues()) {
                    if (b.isVisible()) out.add(b);
                }
            } else {
                out.add(v);
            }
        }
        return out;
    }

    boolean contains(float mx, float my) {
        return mx >= x && mx <= x + W && my >= y && my <= y + HEADER_H + viewH + 12f;
    }

    // ==================== 渲染 ====================

    void render(Canvas canvas, float sw, float sh, double dmx, double dmy, Image backdrop, int fbW, int fbH) {
        updateTheme();
        float alpha = openAnim.getValue();

        // 滚动帧率无关指数衰减（~100ms 收敛，低帧率不卡高帧率不飘）
        long now = System.currentTimeMillis();
        float dt = Math.min(50f, now - lastFrame);
        lastFrame = now;
        float k = dt <= 0f ? 0f : 1f - (float) Math.pow(0.0001f, dt / 100f);
        scroll += (scrollTarget - scroll) * k;
        if (Math.abs(scrollTarget - scroll) < 0.1f) scroll = scrollTarget;

        float panelH = HEADER_H + viewH + 12f;
        // 入场：从框方向滑入 16px + 0.96→1 缩放（EXPO_OUT 快进缓停）
        float slide = (1f - alpha) * 16f * entryDir;
        float scale = 0.96f + 0.04f * alpha;

        canvas.save();
        canvas.translate(x + slide, y);
        canvas.scale(scale, scale);
        canvas.translate(-x, -y);

        // 1. backdrop blur + PolyGlass 底（无 shadow —— 用户要求，保持面板轻薄）
        canvas.save();
        SkiaRenderer.clipRRect(canvas, x, y, W, panelH, RADIUS, ClipMode.INTERSECT);
        if (backdrop != null && fbW > 0 && fbH > 0 && alpha > 0.06f) {
            BlurUtil.drawCapturedBackbuffer(canvas, backdrop, fbW, fbH, BLUR_SIGMA, alpha);
        }
        SkiaRenderer.drawRRect(canvas, x, y, W, panelH, RADIUS, SkiaRenderer.multiplyAlpha(PANEL_BG, alpha));
        canvas.restore();

        // 3. 标题栏：模块名 + close
        var titleF = SkiaFontManager.getInterSemiBold(11.5f);
        if (titleF != null) {
            SkiaRenderer.drawString(canvas, module.getName(), x + PAD_X, y + HEADER_H / 2f + titleF.getMetrics().getCapHeight() / 2f,
                    titleF, SkiaRenderer.multiplyAlpha(WHITE, alpha));
        }
        float closeX = x + W - PAD_X - 14f, closeY = y + (HEADER_H - 14f) / 2f;
        boolean closeHover = dmx >= closeX && dmx <= closeX + 14f && dmy >= closeY && dmy <= closeY + 14f;
        if (closeHover) {
            SkiaRenderer.drawRRect(canvas, closeX - 3f, closeY - 3f, 20f, 20f, 6f, SkiaRenderer.multiplyAlpha(GRAY_600, alpha));
        }
        OneConfigIcon.draw(canvas, OneConfigIcon.X_CLOSE, closeX, closeY, 14f, 14f, SkiaRenderer.multiplyAlpha(WHITE_80, alpha));

        // 4. 内容行（clip 视口）
        List<Value> values = visibleValues();
        float viewTop = y + HEADER_H;
        canvas.save();
        canvas.clipRect(Rect.makeXYWH(x, viewTop, W, viewH));
        float rowY = viewTop - scroll;
        for (Value v : values) {
            if (rowY + ROW_H >= viewTop && rowY <= viewTop + viewH) {
                if (v instanceof BoolValue bv) drawBoolRow(canvas, x, rowY, bv, dmx, dmy, alpha);
                else if (v instanceof NumberValue nv) drawNumberRow(canvas, x, rowY, nv, alpha);
                else if (v instanceof ModeValue mv) drawModeRow(canvas, x, rowY, mv, dmx, dmy, alpha);
                else if (v instanceof ColorValue cv) drawColorRow(canvas, x, rowY, cv, alpha);
            }
            rowY += ROW_H;
        }
        canvas.restore();

        // 5. 浮层（dropdown / 取色器）：高度生长 + 淡入，画在内容之上不被视口裁剪；
        //    关闭中的浮层继续播放收起动画至 0 再消失（不闪断）
        for (Map.Entry<ModeValue, Animation> e : dropdownAnims.entrySet()) {
            Animation a = e.getValue();
            a.animate(openDropdown == e.getKey() ? 1f : 0f);
            float t = a.getValue();
            if (t > 0.01f) {
                drawDropdownPopup(canvas, x, rowYOf(e.getKey()) + ROW_H, e.getKey(), dmx, dmy,
                        alpha * Math.min(1f, t * 1.4f), t);
            }
        }
        for (Map.Entry<ColorValue, Animation> e : colorAnims.entrySet()) {
            Animation a = e.getValue();
            a.animate(openColor == e.getKey() ? 1f : 0f);
            float t = a.getValue();
            if (t > 0.01f) {
                drawColorPopup(canvas, x, rowYOf(e.getKey()) + ROW_H, e.getKey(),
                        alpha * Math.min(1f, t * 1.4f), t);
            }
        }

        canvas.restore();
    }

    // ==================== 行控件 ====================

    private void drawBoolRow(Canvas canvas, float px, float ry, BoolValue value, double dmx, double dmy, float alpha) {
        var font = SkiaFontManager.getInterRegular(9.5f);
        if (font != null) {
            String name = ellipsize(value.getName(), font, W - PAD_X * 2f - SWITCH_W - 12f);
            SkiaRenderer.drawString(canvas, name, px + PAD_X, ry + ROW_H / 2f + font.getMetrics().getCapHeight() / 2f,
                    font, SkiaRenderer.multiplyAlpha(WHITE_80, alpha));
        }
        // Switch：OneConfig ConfigSwitch 紧凑版（42x24/thumb18 → 34x20/thumb14，比例同源）
        // 纯色扁平——on: primary600(hover primary700) / off: GRAY_500(hover GRAY_400)
        // thumb 白色纯圆 r7，IN_OUT_QUAD 150ms（与 ClickGUI 设置页 drawSwitch 逐行同款）
        Animation anim = switchAnims.computeIfAbsent(value, k -> {
            Animation a1 = new Animation(Easings.IN_OUT_QUAD, 150);
            a1.setValue(value.getValue() ? 1f : 0f);
            return a1;
        });
        anim.animate(value.getValue() ? 1f : 0f);
        float t = anim.getValue();

        float sx = px + W - PAD_X - SWITCH_W, sy = ry + (ROW_H - SWITCH_H) / 2f;
        boolean hover = dmx >= sx && dmx <= sx + SWITCH_W && dmy >= sy - 4f && dmy <= sy + SWITCH_H + 4f;

        int bg = value.getValue() ? (hover ? primary700 : primary600) : (hover ? GRAY_400 : GRAY_500);
        SkiaRenderer.drawRRect(canvas, sx, sy, SWITCH_W, SWITCH_H, SWITCH_H / 2f,
                SkiaRenderer.multiplyAlpha(bg, alpha));

        float thumb = SWITCH_H - 6f;   // 14px（OneConfig 18px 同比例缩放）
        float travel = SWITCH_W - thumb - 6f;  // padding 3 两侧
        SkiaRenderer.drawRRect(canvas, sx + 3f + t * travel, sy + 3f, thumb, thumb, thumb / 2f,
                SkiaRenderer.multiplyAlpha(WHITE, alpha));
    }

    private void drawNumberRow(Canvas canvas, float px, float ry, NumberValue value, float alpha) {
        var font = SkiaFontManager.getInterRegular(9.5f);
        String valText = formatNumber(value.getValue());
        float valW = font != null ? SkiaRenderer.getStringWidth(valText, font) : 22f;

        // 滑条右端 = 值文字左侧 - 8，宽 84（面板紧凑布局）
        float valX = px + W - PAD_X - valW;
        float trackR = valX - 8f;
        float trackW = SLIDER_TRACK_W;
        float trackL = trackR - trackW;
        float cy = ry + ROW_H / 2f;

        if (font != null) {
            String name = ellipsize(value.getName(), font, trackL - (px + PAD_X) - 8f);
            SkiaRenderer.drawString(canvas, name, px + PAD_X, cy + font.getMetrics().getCapHeight() / 2f,
                    font, SkiaRenderer.multiplyAlpha(WHITE_80, alpha));
            SkiaRenderer.drawString(canvas, valText, valX, cy + font.getMetrics().getCapHeight() / 2f,
                    font, SkiaRenderer.multiplyAlpha(WHITE_60, alpha));
        }
        // 扁平滑条：6px 轨道 r3 + 主题色填充 + 12px 白圆点（OneConfig drawSliderRow 紧凑版）
        float min = value.getMin(), max = value.getMax();
        float ratio = (value.getValue() - min) / Math.max(1e-6f, max - min);
        ratio = Math.min(1f, Math.max(0f, ratio));
        SkiaRenderer.drawRRect(canvas, trackL, cy - 3f, trackW, 6f, 3f, SkiaRenderer.multiplyAlpha(GRAY_300, alpha));
        SkiaRenderer.drawRRect(canvas, trackL, cy - 3f, Math.max(6f, trackW * ratio), 6f, 3f, SkiaRenderer.multiplyAlpha(primary500, alpha));
        SkiaRenderer.drawRRect(canvas, trackL + trackW * ratio - 6f, cy - 6f, 12f, 12f, 6f, SkiaRenderer.multiplyAlpha(WHITE, alpha));
    }

    private void drawModeRow(Canvas canvas, float px, float ry, ModeValue value, double dmx, double dmy, float alpha) {
        var font = SkiaFontManager.getInterRegular(9.5f);
        if (font != null) {
            String name = ellipsize(value.getName(), font, W - PAD_X * 2f - DROP_W - 12f);
            SkiaRenderer.drawString(canvas, name, px + PAD_X, ry + ROW_H / 2f + font.getMetrics().getCapHeight() / 2f,
                    font, SkiaRenderer.multiplyAlpha(WHITE_80, alpha));
        }
        // 下拉：106x24 r7（OneConfig drawDropdownRow 紧凑版）
        float dx = px + W - PAD_X - DROP_W, dy = ry + (ROW_H - DROP_H) / 2f;
        boolean open = openDropdown == value;
        boolean hover = !open && dmx >= dx && dmx <= dx + DROP_W && dmy >= dy && dmy <= dy + DROP_H;
        SkiaRenderer.drawRRect(canvas, dx, dy, DROP_W, DROP_H, 7f, SkiaRenderer.multiplyAlpha(hover ? GRAY_400 : GRAY_500, alpha));

        var vf = SkiaFontManager.getInterMedium(9.5f);
        if (vf != null) {
            String text = ellipsize(value.getValue(), vf, DROP_W - 30f);
            SkiaRenderer.drawString(canvas, text, dx + 9f, dy + DROP_H / 2f + vf.getMetrics().getCapHeight() / 2f,
                    vf, SkiaRenderer.multiplyAlpha(WHITE_80, alpha));
        }
        // atom 箭头（展开时向上）
        float ax = dx + DROP_W - 19f, ay = dy + 7.5f;
        String icon = open ? OneConfigIcon.CHEVRON_UP : OneConfigIcon.CHEVRON_DOWN;
        OneConfigIcon.draw(canvas, icon, ax, ay, 9f, 9f, SkiaRenderer.multiplyAlpha(WHITE_60, alpha));
    }

    private void drawColorRow(Canvas canvas, float px, float ry, ColorValue value, float alpha) {
        var font = SkiaFontManager.getInterRegular(9.5f);
        if (font != null) {
            String name = ellipsize(value.getName(), font, W - PAD_X * 2f - WELL - 12f);
            SkiaRenderer.drawString(canvas, name, px + PAD_X, ry + ROW_H / 2f + font.getMetrics().getCapHeight() / 2f,
                    font, SkiaRenderer.multiplyAlpha(WHITE_80, alpha));
        }
        // 色块 well：26x26 r6 + GRAY_700 边
        float wx = px + W - PAD_X - WELL, wy = ry + (ROW_H - WELL) / 2f;
        Color c = value.getValue();
        int argb = 0xFF000000 | (c.getRed() << 16) | (c.getGreen() << 8) | c.getBlue();
        SkiaRenderer.drawRRect(canvas, wx, wy, WELL, WELL, 6f, SkiaRenderer.multiplyAlpha(argb, alpha));
        strokeRRect(canvas, wx, wy, WELL, WELL, 6f, SkiaRenderer.multiplyAlpha(GRAY_700, alpha), 1f);
    }

    // ==================== 展开浮层 ====================

    /** @param grow 展开进度（0→1，clip 高度生长） */
    private void drawDropdownPopup(Canvas canvas, float px, float py, ModeValue value, double dmx, double dmy,
                                   float alpha, float grow) {
        String[] modes = value.getModes();
        float w = DROP_W, itemH = POPUP_ITEM_H;
        float ph = modes.length * itemH + 8f;
        float dx = px + W - PAD_X - w;

        canvas.save();
        canvas.clipRect(Rect.makeXYWH(dx - 2f, py - 2f, w + 4f, (ph + 4f) * grow));
        SkiaRenderer.drawRRect(canvas, dx - 1f, py - 1f, w + 2f, ph + 2f, 9f, SkiaRenderer.multiplyAlpha(0x33000000, alpha));
        SkiaRenderer.drawRRect(canvas, dx, py, w, ph, 8f, SkiaRenderer.multiplyAlpha(GRAY_850, alpha));
        strokeRRect(canvas, dx, py, w, ph, 8f, SkiaRenderer.multiplyAlpha(GRAY_700, alpha), 1f);

        var font = SkiaFontManager.getInterRegular(9.5f);
        for (int i = 0; i < modes.length; i++) {
            float iy = py + 4f + i * itemH;
            boolean sel = modes[i].equals(value.getValue());
            boolean hov = dmx >= dx + 4f && dmx <= dx + w - 4f && dmy >= iy && dmy <= iy + itemH;
            if (sel || hov) {
                SkiaRenderer.drawRRect(canvas, dx + 4f, iy, w - 8f, itemH, 5f,
                        SkiaRenderer.multiplyAlpha(sel ? primary600 : GRAY_600, alpha));
            }
            if (font != null) {
                SkiaRenderer.drawString(canvas, modes[i], dx + 11f, iy + itemH / 2f + font.getMetrics().getCapHeight() / 2f,
                        font, SkiaRenderer.multiplyAlpha(sel ? WHITE : WHITE_80, alpha));
            }
        }
        canvas.restore();
    }

    /** @param grow 展开进度（0→1，clip 高度生长） */
    private void drawColorPopup(Canvas canvas, float px, float py, ColorValue value, float alpha, float grow) {
        float w = 116f;
        float dx = px + W - PAD_X - w;
        float ph = SV_H + 8f + 10f + 8f;   // SV + gap 8 + hue 10 + 底 padding 8

        canvas.save();
        canvas.clipRect(Rect.makeXYWH(dx - 2f, py - 2f, w + 4f, (ph + 4f) * grow));
        SkiaRenderer.drawRRect(canvas, dx - 1f, py - 1f, w + 2f, ph + 2f, 10f, SkiaRenderer.multiplyAlpha(0x33000000, alpha));
        SkiaRenderer.drawRRect(canvas, dx, py, w, ph, 9f, SkiaRenderer.multiplyAlpha(GRAY_850, alpha));
        strokeRRect(canvas, dx, py, w, ph, 9f, SkiaRenderer.multiplyAlpha(GRAY_700, alpha), 1f);

        float h = value.getHue(), s = value.getSaturation(), b = value.getBrightness();

        // SV 方块 (w-16)x100：底 hue 纯色 + 白水平渐变 + 黑垂直渐变
        float sx = dx + 8f, sy = py + 8f, sw2 = w - 16f, sh2 = SV_H;
        int hueRgb = Color.HSBtoRGB(h, 1f, 1f);
        SkiaRenderer.drawRect(canvas, sx, sy, sw2, sh2, SkiaRenderer.multiplyAlpha(0xFF000000 | hueRgb, alpha));
        try (Paint wp = new Paint(); Paint bp = new Paint()) {
            wp.setShader(Shader.makeLinearGradient(sx, 0, sx + sw2, 0,
                    new int[]{0xFFFFFFFF, 0x00FFFFFF}, new float[]{0f, 1f}));
            wp.setAlphaf(alpha);
            bp.setShader(Shader.makeLinearGradient(0, sy, 0, sy + sh2,
                    new int[]{0x00000000, 0xFF000000}, new float[]{0f, 1f}));
            bp.setAlphaf(alpha);
            canvas.save();
            canvas.clipRect(Rect.makeXYWH(sx, sy, sw2, sh2));
            canvas.drawRect(Rect.makeXYWH(sx, sy, sw2, sh2), wp);
            canvas.drawRect(Rect.makeXYWH(sx, sy, sw2, sh2), bp);
            canvas.restore();
        }
        // SV thumb：白圈
        float tcx = sx + s * sw2, tcy = sy + (1f - b) * sh2;
        SkiaRenderer.drawCircle(canvas, tcx, tcy, 4.5f, SkiaRenderer.multiplyAlpha(WHITE, alpha));
        SkiaRenderer.drawCircle(canvas, tcx, tcy, 3.5f, withA(0x40000000, alpha));

        // hue 条 (w-16)x8
        float hy = sy + sh2 + 8f;
        try (Paint hueP = new Paint()) {
            hueP.setShader(Shader.makeLinearGradient(sx, 0, sx + sw2, 0,
                    new int[]{0xFFFF0000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF, 0xFF0000FF, 0xFFFF00FF, 0xFFFF0000},
                    null));
            hueP.setAlphaf(alpha);
            canvas.save();
            SkiaRenderer.clipRRect(canvas, sx, hy, sw2, 8f, 4f, ClipMode.INTERSECT);
            canvas.drawRect(Rect.makeXYWH(sx, hy, sw2, 8f), hueP);
            canvas.restore();
        }
        float hx = sx + h * sw2;
        SkiaRenderer.drawCircle(canvas, hx, hy + 4f, 4.5f, SkiaRenderer.multiplyAlpha(WHITE, alpha));
        SkiaRenderer.drawCircle(canvas, hx, hy + 4f, 3.5f, withA(0x40000000, alpha));
        canvas.restore();
    }

    // ==================== 交互 ====================

    /** 点击是否落在展开中的浮层内（浮层可伸出面板底边，须一并视为面板区域） */
    private boolean inOpenPopup(float mx, float my) {
        if (openDropdown != null) {
            float[] pop = dropdownPopupRect();
            if (mx >= pop[0] && mx <= pop[0] + pop[2] && my >= pop[1] && my <= pop[1] + pop[3]) return true;
        }
        if (openColor != null) {
            float[] pop = colorPopupRect();
            if (mx >= pop[0] && mx <= pop[0] + pop[2] && my >= pop[1] && my <= pop[1] + pop[3]) return true;
        }
        return false;
    }

    /** @return true = 事件被面板消费（EditHUD 不再处理拖框/缩放） */
    boolean mouseClicked(double dmx, double dmy, int button) {
        float fmx = (float) dmx, fmy = (float) dmy;
        if (!contains(fmx, fmy) && !inOpenPopup(fmx, fmy)) return false;
        float mx = (float) dmx, my = (float) dmy;

        // 1. close
        if (button == 0 && isCloseClicked(dmx, dmy)) {
            close();
            return true;
        }

        // 本次点击刚收起的浮层控件：行点击须跳过它一次，否则"收起→穿透→重开"永远收不回
        ModeValue dismissedDropdown = null;
        ColorValue dismissedColor = null;

        // 2. 展开的 dropdown 选项
        if (openDropdown != null) {
            float[] pop = dropdownPopupRect();
            if (mx >= pop[0] && mx <= pop[0] + pop[2] && my >= pop[1] && my <= pop[1] + pop[3]) {
                if (button == 0) {
                    String[] modes = openDropdown.getModes();
                    int idx = (int) ((my - pop[1] - 4f) / POPUP_ITEM_H);
                    if (idx >= 0 && idx < modes.length) {
                        openDropdown.setValue(modes[idx]);
                        openDropdown = null;
                    }
                }
                return true;
            }
            if (button == 0) {
                dismissedDropdown = openDropdown;  // 记录：本次点击是收起动作
                openDropdown = null;
            }
        }

        // 3. 展开的取色器（SV / hue 命中即开始拖拽）
        if (openColor != null) {
            float[] pop = colorPopupRect();
            if (mx >= pop[0] && mx <= pop[0] + pop[2] && my >= pop[1] && my <= pop[1] + pop[3]) {
                if (button == 0) {
                    float sx = pop[0] + 8f, sy = pop[1] + 8f, sw2 = pop[2] - 16f, sh2 = SV_H;
                    float hy = sy + sh2 + 8f;
                    if (my >= sy && my <= sy + sh2) {
                        dragColorPart = 0;
                        applySV(mx, my, sx, sy, sw2, sh2, openColor);
                    } else if (my >= hy - 4f && my <= hy + 12f) {
                        dragColorPart = 1;
                        openColor.setHSB(clamp01((mx - sx) / sw2), openColor.getSaturation(), openColor.getBrightness());
                    }
                }
                return true;
            }
            if (button == 0) {
                dismissedColor = openColor;        // 记录：本次点击是收起动作
                openColor = null;
            }
        }

        // 4. 常规行控件
        float viewTop = y + HEADER_H;
        float rowY = viewTop - scroll;
        for (Value v : visibleValues()) {
            if (mx >= x && mx <= x + W && my >= rowY && my <= rowY + ROW_H) {
                if (button == 0) {
                    if (v instanceof BoolValue bv) {
                        float sx = x + W - PAD_X - SWITCH_W;
                        if (mx >= sx - 8f) { bv.toggle(); return true; }
                    } else if (v instanceof NumberValue nv) {
                        // 命中行即开始滑条拖拽（点哪跳哪）
                        dragSlider = nv;
                        applySlider(mx, nv);
                        return true;
                    } else if (v instanceof ModeValue mv) {
                        if (mv == dismissedDropdown) return true; // 刚收起的：仅收起，不重开
                        float dx = x + W - PAD_X - DROP_W;
                        if (mx >= dx) {
                            openDropdown = mv;
                            dropdownAnims.computeIfAbsent(mv, k -> {
                                Animation a = new Animation(Easings.CUBIC_OUT, 160);
                                a.setValue(0f);
                                return a;
                            });
                            ensureDropdownVisible(rowY);
                            return true;
                        }
                    } else if (v instanceof ColorValue cv) {
                        if (cv == dismissedColor) return true;   // 刚收起的：仅收起，不重开
                        float wx = x + W - PAD_X - WELL;
                        if (mx >= wx - 8f) {
                            openColor = cv;
                            colorAnims.computeIfAbsent(cv, k -> {
                                Animation a = new Animation(Easings.CUBIC_OUT, 160);
                                a.setValue(0f);
                                return a;
                            });
                            return true;
                        }
                    }
                }
                return true; // 行空白也吞掉（防穿透到框拖拽）
            }
            rowY += ROW_H;
        }
        return true; // 面板内空白
    }

    void mouseDragged(double dmx, double dmy) {
        if (dragSlider != null) applySlider((float) dmx, dragSlider);
        if (openColor != null && dragColorPart == 0) {
            float[] pop = colorPopupRect();
            float sx = pop[0] + 8f, sy = pop[1] + 8f, sw2 = pop[2] - 16f, sh2 = SV_H;
            applySV((float) dmx, (float) dmy, sx, sy, sw2, sh2, openColor);
        } else if (openColor != null && dragColorPart == 1) {
            float[] pop = colorPopupRect();
            float sx = pop[0] + 8f, sw2 = pop[2] - 16f;
            openColor.setHSB(clamp01(((float) dmx - sx) / sw2), openColor.getSaturation(), openColor.getBrightness());
        }
    }

    void mouseReleased() {
        dragSlider = null;
        dragColorPart = -1;
    }

    /** @return true = 面板消费滚轮（滚动设置列表；浮层区域内也归面板，防漏给 HUD 缩放） */
    boolean mouseScrolled(double dmx, double dmy, double verticalAmount) {
        if (!contains((float) dmx, (float) dmy) && !inOpenPopup((float) dmx, (float) dmy)) return false;
        scrollTarget = Math.max(0f, Math.min(contentH - viewH, scrollTarget - (float) verticalAmount * ROW_H));
        return true;
    }

    // ==================== 内部 ====================

    boolean isCloseClicked(double dmx, double dmy) {
        float closeX = x + W - PAD_X - 16f, closeY = y + (HEADER_H - 16f) / 2f;
        return dmx >= closeX - 3f && dmx <= closeX + 19f && dmy >= closeY - 3f && dmy <= closeY + 19f;
    }

    private void applySlider(float mx, NumberValue value) {
        String valText = formatNumber(value.getValue());
        var font = SkiaFontManager.getInterRegular(9.5f);
        float valW = font != null ? SkiaRenderer.getStringWidth(valText, font) : 22f;
        float trackR = x + W - PAD_X - valW - 8f;
        float trackW = SLIDER_TRACK_W, trackL = trackR - trackW;
        float ratio = clamp01((mx - trackL) / trackW);
        double val = value.getMin() + ratio * (value.getMax() - value.getMin());
        double step = value.getInc();
        if (step > 0) val = Math.round(val / step) * step;
        value.setValue(val);
    }

    private void applySV(float mx, float my, float sx, float sy, float sw2, float sh2, ColorValue value) {
        float s = clamp01((mx - sx) / sw2);
        float b = 1f - clamp01((my - sy) / sh2);
        value.setHSB(value.getHue(), s, b);
    }

    private void ensureDropdownVisible(float rowY) {
        float popupH = openDropdown.getModes().length * POPUP_ITEM_H + 8f;
        float needed = rowY + ROW_H + popupH - (y + HEADER_H + viewH);
        if (needed > 0f) scrollTarget = Math.min(contentH - viewH, scrollTarget + needed);
    }

    private float[] dropdownPopupRect() {
        float dx = x + W - PAD_X - DROP_W;
        float dy = rowYOf(openDropdown) + ROW_H;
        return new float[]{dx, dy, DROP_W, openDropdown.getModes().length * POPUP_ITEM_H + 8f};
    }

    private float[] colorPopupRect() {
        float w = 116f;
        float dx = x + W - PAD_X - w;
        float dy = rowYOf(openColor) + ROW_H;
        return new float[]{dx, dy, w, SV_H + 26f};
    }

    private float rowYOf(Value target) {
        float rowY = y + HEADER_H - scroll;
        for (Value v : visibleValues()) {
            if (v == target) return rowY;
            rowY += ROW_H;
        }
        return rowY;
    }

    private void updateTheme() {
        try {
            ClickGui cg = (ClickGui) Eastern.instance.getModuleManager().getModule(ClickGui.class);
            int rgb = cg != null ? cg.getThemeColor() : 0xFF1967FF;
            float[] hsb = Color.RGBtoHSB((rgb >>> 16) & 0xFF, (rgb >>> 8) & 0xFF, rgb & 0xFF, null);
            primary500 = Color.HSBtoRGB(hsb[0], hsb[1], hsb[2]);
            primary600 = Color.HSBtoRGB(hsb[0], hsb[1], hsb[2] * 0.85f);
            primary700 = Color.HSBtoRGB(hsb[0], hsb[1], hsb[2] * 0.68f);
        } catch (Throwable ignored) {
        }
    }

    /** 1px 描边圆角矩形（OneConfig strokeRRect 同款） */
    private static void strokeRRect(Canvas canvas, float x, float y, float w, float h, float r, int color, float stroke) {
        try (Paint paint = new Paint()) {
            paint.setAntiAlias(true);
            paint.setMode(PaintMode.STROKE);
            paint.setStrokeWidth(stroke);
            paint.setColor(color);
            canvas.drawRRect(RRect.makeXYWH(x, y, w, h, r), paint);
        }
    }

    private static int withA(int color, float alpha) {
        int a = (int) (((color >>> 24) & 0xFF) * Math.min(1f, Math.max(0f, alpha)));
        return (a << 24) | (color & 0x00FFFFFF);
    }

    private static float clamp01(float v) {
        return Math.min(1f, Math.max(0f, v));
    }

    private static String ellipsize(String text, io.github.humbleui.skija.Font font, float maxW) {
        if (SkiaRenderer.getStringWidth(text, font) <= maxW) return text;
        while (text.length() > 1 && SkiaRenderer.getStringWidth(text + "…", font) > maxW) {
            text = text.substring(0, text.length() - 1);
        }
        return text + "…";
    }

    private static String formatNumber(Number n) {
        double d = n.doubleValue();
        if (d == Math.floor(d) && !Double.isInfinite(d)) return String.valueOf((long) d);
        return String.format("%.2f", d).replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    void close() {
        if (!closing) {
            closing = true;
            openAnim.animate(0f);
        }
    }

    /** 退场动画是否播完（screen 据此移除引用） */
    boolean isFullyClosed() {
        return closing && !openAnim.isRunning() && openAnim.getValue() <= 0.01f;
    }
}
