package com.eastern.module.impl.hud;

import com.eastern.event.EventBus;
import com.eastern.event.impl.RenderSkiaEvent;
import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.module.value.impl.NumberValue;
import com.eastern.util.MathUtil;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.skia.BlurUtil;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.*;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

// KeyBinds v3：Eastern 玻璃面板 + 键帽胶囊设计
// 设计要点：
//  - 每个按键渲染成真实"键帽"：深色底 + 顶部高光边 + 圆角，开启时键帽亮 accent
//  - 模块名左对齐，开白/关灰；行开启时左侧有 accent 指示条 + 行底微亮
//  - 竖分隔线回归：上下渐隐的细腻分隔（不再是突兀的实线）
//  - 标题居中，下方一条渐隐分隔；面板宽高各自平滑动画
public class KeyBindsModule extends HUDModule {

    public final BoolValue onlyEnabled = new BoolValue("Only Enabled", false);
    public final BoolValue showTitle = new BoolValue("Show Title", true);
    public final BoolValue showDivider = new BoolValue("Divider", true);
    public final BoolValue keycapStyle = new BoolValue("Keycap Style", true);
    public final NumberValue round = new NumberValue("Round", 4F, 0F, 10F, 1F);
    public final NumberValue bgAlpha = new NumberValue("Background Alpha", 48F, 0F, 100F, 1F);

    // 4pt 间距体系
    private static final float ROW_H = 12f;
    private static final float TITLE_H = 15f;
    private static final float PAD_X = 8f;
    private static final float PAD_TOP = 5f;
    private static final float PAD_BOTTOM = 6f;
    private static final float NAME_KEY_GAP = 10f;

    // 键帽
    private static final float CAP_H = 8.5f;
    private static final float CAP_PAD_X = 3.5f;
    private static final float DIVIDER_W = 0.8f;

    private float vAnimation = 0f, hAnimation = 0f;

    private final Consumer<RenderSkiaEvent> renderListener = this::onRender;

    public KeyBindsModule() {
        super("KeyBinds", "Keybinds list with keycap design.", 0.03f, 0.35f);
    }

    @Override
    public void onEnable() {
        EventBus.INSTANCE.subscribe(RenderSkiaEvent.class, renderListener);
    }

    @Override
    public void onDisable() {
        EventBus.INSTANCE.unsubscribe(RenderSkiaEvent.class, renderListener);
    }

    private record BindRow(Module module, String name, String keyName,
                           float nameW, float keyW, boolean on) {
    }

    private List<BindRow> collectRows(Font font) {
        List<BindRow> rows = new ArrayList<>();
        if (font == null) return rows;
        for (Module m : instance.getModuleManager().getModuleMap().values()) {
            if (m == this || m.getKey() <= 0) continue;
            if (onlyEnabled.getValue() && !m.isEnabled()) continue;
            if (m.getCategory() == Category.Render && m.getName().equals("ClickGui")) continue;

            String keyName = shortKeyName(m.getKey());
            rows.add(new BindRow(m, m.getName(), keyName,
                    font.measureTextWidth(m.getName()),
                    font.measureTextWidth(keyName),
                    m.isEnabled()));
        }
        rows.sort((a, b) -> a.name().compareToIgnoreCase(b.name()));
        return rows;
    }

    private static String shortKeyName(int key) {
        return switch (key) {
            case GLFW.GLFW_KEY_LEFT_CONTROL -> "LCtrl";
            case GLFW.GLFW_KEY_RIGHT_CONTROL -> "RCtrl";
            case GLFW.GLFW_KEY_LEFT_SHIFT -> "LShift";
            case GLFW.GLFW_KEY_RIGHT_SHIFT -> "RShift";
            case GLFW.GLFW_KEY_LEFT_ALT -> "LAlt";
            case GLFW.GLFW_KEY_RIGHT_ALT -> "RAlt";
            case GLFW.GLFW_KEY_CAPS_LOCK -> "Caps";
            case GLFW.GLFW_KEY_TAB -> "Tab";
            case GLFW.GLFW_KEY_SPACE -> "Space";
            case GLFW.GLFW_KEY_UP -> "Up";
            case GLFW.GLFW_KEY_DOWN -> "Down";
            case GLFW.GLFW_KEY_LEFT -> "Left";
            case GLFW.GLFW_KEY_RIGHT -> "Right";
            case GLFW.GLFW_KEY_PAGE_UP -> "PgUp";
            case GLFW.GLFW_KEY_PAGE_DOWN -> "PgDn";
            case GLFW.GLFW_KEY_BACKSPACE -> "Bksp";
            case GLFW.GLFW_KEY_DELETE -> "Del";
            case GLFW.GLFW_KEY_INSERT -> "Ins";
            case GLFW.GLFW_KEY_HOME -> "Home";
            case GLFW.GLFW_KEY_END -> "End";
            default -> {
                String name = GLFW.glfwGetKeyName(key, 0);
                if (name != null && !name.isEmpty()) yield name.toUpperCase();
                yield "K" + key;
            }
        };
    }

    private void measureLayout(List<BindRow> rows, float[] out) {
        float maxNameW = 0f, maxKeyW = 0f;
        for (BindRow row : rows) {
            maxNameW = Math.max(maxNameW, row.nameW());
            maxKeyW = Math.max(maxKeyW, row.keyW());
        }
        // 键帽比纯文字宽（左右 padding）
        float keyAreaW = keycapStyle.getValue() ? maxKeyW + CAP_PAD_X * 2f : maxKeyW;
        float contentW = rows.isEmpty() ? 42f : maxNameW + NAME_KEY_GAP + keyAreaW;
        float targetW = PAD_X * 2f + Math.max(contentW, 42f);
        float targetH = (showTitle.getValue() ? TITLE_H : 0f)
                + rows.size() * ROW_H + PAD_TOP + PAD_BOTTOM;
        out[0] = targetW;
        out[1] = Math.max(targetH, 18f);
    }

    @Override
    public float getHudWidth() {
        return Math.max(hAnimation, 42f) * getScale();
    }

    @Override
    public float getHudHeight() {
        return Math.max(vAnimation, 18f) * getScale();
    }

    private void onRender(RenderSkiaEvent event) {
        MinecraftClient client = event.client();
        if (client == null || client.getWindow() == null || client.player == null || client.world == null) return;
        if (!isHudVisible(client)) return;

        float windowScale = (float) client.getWindow().getScaleFactor();
        float hudScale = getScale();
        float originX = getX(client.getWindow().getScaledWidth());
        float originY = getY(client.getWindow().getScaledHeight());

        // blur 取景（PotionHud 同款：截屏 → 面板区域画模糊）
        Surface surface = SkiaRenderer.getSurface();
        Image backdrop = isBlurEnabled() && surface != null
                ? BlurUtil.captureBackbuffer(surface.getWidth(), surface.getHeight()) : null;
        int fbW = surface != null ? surface.getWidth() : 0;
        int fbH = surface != null ? surface.getHeight() : 0;

        SkiaRenderer.render(canvas -> {
            canvas.save();
            canvas.scale(windowScale, windowScale);
            canvas.translate(originX, originY);
            canvas.scale(hudScale, hudScale);
            draw(canvas, 0.2f, backdrop, fbW, fbH);
            canvas.restore();
        });

        if (backdrop != null) backdrop.close();
    }

    // 锚点 = 面板左边中点（x=左缘，y=底边），面板往右上展开
    private void draw(Canvas canvas, float animSpd, Image backdrop, int fbW, int fbH) {
        Font titleFont = SkiaFontManager.getMedium(8f);
        Font rowFont = SkiaFontManager.getInterMedium(6.5f);
        if (titleFont == null || rowFont == null) return;

        List<BindRow> rows = collectRows(rowFont);

        float[] size = new float[2];
        measureLayout(rows, size);
        vAnimation = MathUtil.lerp(animSpd, vAnimation, size[1]);
        hAnimation = MathUtil.lerp(animSpd, hAnimation, size[0]);

        int accent = com.eastern.util.ThemeColorUtil.getThemeColor();
        float w = hAnimation, h = vAnimation;
        float top = -h;

        if (w <= 1f || h <= 1f) return; // 动画初期跳过

        float r = round.getValue();

        // ===== 阴影（PotionHud 同款：DIFFERENCE 裁剪 + DECAL 模糊外圈）=====
        if (isShadowEnabled()) {
            float sr = getShadowRadius();
//            float spread = sr * 0.6f;
//            try (Paint sp = new Paint()) {
//                sp.setColor(applyAlphaF(0xFF000000, 0.45f));
//                sp.setImageFilter(io.github.humbleui.skija.ImageFilter.makeBlur(
//                        sr, sr, io.github.humbleui.skija.FilterTileMode.DECAL));
//                canvas.save();
//                SkiaRenderer.clipRRect(canvas, -spread, top - spread,
//                        w + 2f * spread, h + 2f * spread, r + spread,
//                        io.github.humbleui.skija.ClipMode.DIFFERENCE);
//                canvas.drawRRect(RRect.makeXYWH(-spread, top - spread,
//                        w + 2f * spread, h + 2f * spread, r + spread), sp);
//                canvas.restore();
//            }
            try (PathBuilder pathBuilder = new PathBuilder()) {
                pathBuilder.addRRect(RRect.makeXYWH(0f, top, w, h, r));
                try (Path path = pathBuilder.build()) {
                    try (Paint paint = new Paint()) {
                        paint.setColor(0x55000000);
                        paint.setImageFilter(ImageFilter.makeBlur(sr, sr, FilterTileMode.DECAL));
                        canvas.save();
                        canvas.clipPath(path, ClipMode.DIFFERENCE, true);
                        canvas.drawPath(path, paint);
                        canvas.restore();
                    }
                }
            }
        }

        // ===== 面板底 + blur 取景（blur 开启时：先画背景模糊再叠深色底）=====
        if (backdrop != null && fbW > 0 && fbH > 0) {
            canvas.save();
            SkiaRenderer.clipRRect(canvas, 0f, top, w, h, r, io.github.humbleui.skija.ClipMode.INTERSECT);
            BlurUtil.drawCapturedBackbuffer(canvas, backdrop, fbW, fbH, getBlurRadius(), 1f);
            canvas.restore();
        }
        SkiaRenderer.drawRRect(canvas, 0f, top, w, h, r,
                applyAlphaF(0xFF0E0E12, bgAlpha.getValue() / 100f * 0.85f + 0.05f));
        try (Paint stroke = new Paint()) {
            stroke.setAntiAlias(true);
            stroke.setMode(PaintMode.STROKE);
            stroke.setStrokeWidth(0.8f);
            stroke.setColor(applyAlphaF(0xFFFFFFFF, 0.10f));
            canvas.drawRRect(RRect.makeXYWH(0.4f, top + 0.4f, w - 0.8f, h - 0.8f,
                    Math.max(0.4f, r - 0.4f)), stroke);
        }

        float contentTop = top + PAD_TOP;

        // ===== 标题区（图标 + 文字，整体居中，光学对齐）=====
        if (showTitle.getValue()) {
            float titleCap = titleFont.getMetrics().getCapHeight();
            String title = "KeyBinds";
            float tw = titleFont.measureTextWidth(title);

            // OneConfig 键盘图标（KEYSTROKE）与文字组合居中
            float iconSize = titleCap * 1.15f;
            float iconTextGap = 3f;
            float totalW = iconSize + iconTextGap + tw;
            float startX = (w - totalW) / 2f;
            float baseline = contentTop + (TITLE_H - PAD_TOP) / 2f;

            // 图标：垂直与文字 capHeight 光学居中
            com.eastern.ui.oneconfig.OneConfigIcon.draw(canvas,
                    com.eastern.ui.oneconfig.OneConfigIcon.KEYSTROKE,
                    startX, baseline - iconSize / 2f, iconSize, iconSize,
                    applyAlphaF(accent, 0.9f));

            SkiaRenderer.drawString(canvas, title, startX + iconSize + iconTextGap,
                    baseline + titleCap / 2f, titleFont, applyAlphaF(0xFFE9F9FF, 0.85f));

            // 标题下分隔线：左右渐隐（中间实、两端透明）
            if (showDivider.getValue()) {
                drawFadeLine(canvas, PAD_X, contentTop + TITLE_H - 3f,
                        Math.max(0f, w - PAD_X * 2f), accent);
            }
            contentTop += TITLE_H;
        }

        // ===== 行区 =====
        int onColor = 0xFFE9F9FF;
        int offColor = applyAlphaF(0xFFE9F9FF, 0.50f);
        float rowCap = rowFont.getMetrics().getCapHeight();

        // 统一键帽宽：取最长键名宽度，所有行等宽（整齐不参差）
        float maxKeyW = 0f;
        for (BindRow row : rows) maxKeyW = Math.max(maxKeyW, row.keyW());
        float capW = keycapStyle.getValue() ? maxKeyW + CAP_PAD_X * 2f : 0f;

        canvas.save();
        canvas.clipRect(Rect.makeXYWH(0, top, w, h));

        float y = contentTop;
        for (BindRow row : rows) {
            boolean on = row.module().isEnabled();

            // 开启行：左侧 accent 指示条 + 行底微亮
            if (on) {
                SkiaRenderer.drawRRect(canvas, 2f, y + 1.5f, w - 4f, ROW_H - 3f, 2.5f,
                        applyAlphaF(accent, 0.08f));
                SkiaRenderer.drawRRect(canvas, 2f, y + ROW_H / 2f - 2f, 1.2f, 4f, 0.6f,
                        applyAlphaF(accent, 0.75f));
            }

            // 模块名（左对齐）
            float nameX = on ? 6.5f : PAD_X;
            SkiaRenderer.drawString(canvas, row.name(), nameX, y + ROW_H / 2f + rowCap / 2f,
                    rowFont, on ? onColor : offColor);

            // 键名：键帽（统一宽、文字居中）or 纯文字（右对齐）
            float capX = w - PAD_X - capW;
            float capY = y + (ROW_H - CAP_H) / 2f;

            if (keycapStyle.getValue() && capW > 0f && capX >= 0f) {
                drawKeycap(canvas, row.keyName(), rowFont, capX, capY, capW, CAP_H, on, accent, row.keyW());
            } else {
                float keyX = w - PAD_X - row.keyW();
                if (keyX >= 0f) {
                    SkiaRenderer.drawString(canvas, row.keyName(), keyX, y + ROW_H / 2f + rowCap / 2f,
                            rowFont, on ? applyAlphaF(accent, 0.9f) : applyAlphaF(0xFFE9F9FF, 0.38f));
                }
            }

            y += ROW_H;
        }
        canvas.restore();
    }

    // 键帽：统一宽度 + 文字水平居中；深色底 + 顶部高光；开启时 accent 亮色键帽
    private void drawKeycap(Canvas canvas, String key, Font font, float x, float y,
                            float w, float h, boolean on, int accent, float textW) {
        if (w <= 0f || h <= 0f) return;
        float r = Math.min(2.5f, Math.min(w / 2f, h / 2f));

        if (on) {
            // 亮键帽：accent 半透明底
            SkiaRenderer.drawRRect(canvas, x, y, w, h, r, applyAlphaF(accent, 0.16f));
            try (Paint stroke = new Paint()) {
                stroke.setAntiAlias(true);
                stroke.setMode(PaintMode.STROKE);
                stroke.setStrokeWidth(0.7f);
                stroke.setColor(applyAlphaF(accent, 0.55f));
                float sw = Math.max(0.1f, w - 0.7f);
                float sh = Math.max(0.1f, h - 0.7f);
                canvas.drawRRect(RRect.makeXYWH(x + 0.35f, y + 0.35f, sw, sh,
                        Math.max(0.05f, r - 0.35f)), stroke);
            }
        } else {
            // 暗键帽：深底 + 顶部高光线（键帽立体感）
            SkiaRenderer.drawRRect(canvas, x, y, w, h, r, applyAlphaF(0xFF000000, 0.38f));
            float sw = Math.max(0.1f, w - 1f);
            float sh = Math.max(0.1f, h - 1f);
            SkiaRenderer.drawRRect(canvas, x + 0.5f, y + 0.5f, sw, sh, Math.max(0.05f, r - 0.5f),
                    applyAlphaF(0xFFFFFFFF, 0.05f));
        }

        // 文字在统一宽键帽内水平居中
        float cap = font.getMetrics().getCapHeight();
        float textX = x + (w - Math.min(textW, w)) / 2f;
        SkiaRenderer.drawString(canvas, key, textX, y + h / 2f + cap / 2f, font,
                on ? applyAlphaF(accent, 0.95f) : applyAlphaF(0xFFE9F9FF, 0.55f));
    }

    // 渐隐分隔线：中间实两端透（透明度阶梯近似渐隐）
    // 注意：面板宽度动画从 0 涨起，w 可能为 0 或极小值，所有矩形必须先 clamp 非负
    private void drawFadeLine(Canvas canvas, float x, float y, float w, int color) {
        if (w <= 1f) return; // 宽度还没长出来就不画

        float half = w / 2f;
        // 中段最实
        SkiaRenderer.drawRect(canvas, x + w * 0.25f, y, w * 0.5f, 0.7f,
                applyAlphaF(color, 0.55f));
        // 左右两翼较淡（先 clamp 保证 >= 0）
        float wingW = Math.max(0f, w * 0.25f);
        SkiaRenderer.drawRect(canvas, x, y, wingW, 0.7f,
                applyAlphaF(color, 0.30f));
        SkiaRenderer.drawRect(canvas, x + w * 0.75f, y, wingW, 0.7f,
                applyAlphaF(color, 0.30f));
    }

    // EditHUD 预览：直接到位不播动画
    @Override
    public boolean renderDesignerPreview(Canvas canvas, float slotX, float slotY, float slotW, float slotH, float alpha) {
        float oldV = vAnimation, oldH = hAnimation;
        Font rowFont = SkiaFontManager.getInterMedium(6.5f);
        if (rowFont != null) {
            float[] size = new float[2];
            measureLayout(collectRows(rowFont), size);
            vAnimation = size[1];
            hAnimation = size[0];
        }

        canvas.save();
        canvas.translate(slotX, slotY + slotH);
        canvas.scale(getScale(), getScale());
        draw(canvas, 1f, null, 0, 0);
        canvas.restore();

        vAnimation = oldV;
        hAnimation = oldH;
        return true;
    }

    private static int applyAlphaF(int color, float alpha) {
        alpha = Math.max(0f, Math.min(1f, alpha));
        int a = (int) (((color >> 24) & 0xFF) * alpha);
        return (a << 24) | (color & 0x00FFFFFF);
    }
}
