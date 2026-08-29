package com.eastern.module.impl.hud;

import com.eastern.event.EventBus;
import com.eastern.event.impl.RenderSkiaEvent;
import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.module.value.impl.NumberValue;
import com.eastern.util.MathUtil;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Font;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

// ThunderHack 风格 KeyBinds（Eastern 适配版）：圆角玻璃底板 + 标题 + 行列表
// 行布局：模块名（左）…… 键名（右对齐小字），开启白/关闭灰；面板宽高平滑动画
public class KeyBindsModule extends HUDModule {

    public final BoolValue onlyEnabled = new BoolValue("Only Enabled", false);
    public final BoolValue showTitle = new BoolValue("Show Title", true);
    public final NumberValue round = new NumberValue("Round", 4F, 0F, 10F, 1F);
    public final NumberValue bgAlpha = new NumberValue("Background Alpha", 48F, 0F, 100F, 1F);

    private static final float ROW_H = 11f;
    private static final float TITLE_H = 16f;
    private static final float PAD_X = 8f;
    private static final float PAD_Y = 6f;
    private static final float KEY_GAP = 12f;

    // 宽高平滑动画
    private float vAnimation = 0f, hAnimation = 0f;
    private float animSpeed = 0.2f;

    private final Consumer<RenderSkiaEvent> renderListener = this::onRender;

    public KeyBindsModule() {
        super("KeyBinds", "ThunderHack style keybinds list.", 0.03f, 0.35f);
    }

    @Override
    public void onEnable() {
        EventBus.INSTANCE.subscribe(RenderSkiaEvent.class, renderListener);
    }

    @Override
    public void onDisable() {
        EventBus.INSTANCE.unsubscribe(RenderSkiaEvent.class, renderListener);
    }

    private record BindRow(Module module, String name, String keyName, float nameW, float keyW) {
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
                    font.measureTextWidth(keyName)));
        }
        rows.sort((a, b) -> a.name().compareToIgnoreCase(b.name()));
        return rows;
    }

    // GLFW 键码 → 短键名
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
                if (name != null && !name.isEmpty()) {
                    yield name.toUpperCase();
                }
                yield "K" + key;
            }
        };
    }

    private void measureLayout(Font titleFont, Font rowFont, List<BindRow> rows,
                               float[] out) {
        float maxNameW = 0f, maxKeyW = 0f;
        for (BindRow row : rows) {
            maxNameW = Math.max(maxNameW, row.nameW());
            maxKeyW = Math.max(maxKeyW, row.keyW());
        }
        float contentW = rows.isEmpty() ? 40f : maxNameW + KEY_GAP + maxKeyW;
        float targetW = PAD_X * 2f + Math.max(contentW, 40f);
        float targetH = (showTitle.getValue() ? TITLE_H : 0f)
                + rows.size() * ROW_H + PAD_Y * 2f;
        out[0] = targetW;
        out[1] = Math.max(targetH, showTitle.getValue() ? TITLE_H + PAD_Y : 14f);
    }

    @Override
    public float getHudWidth() {
        return Math.max(hAnimation, 50f) * getScale();
    }

    @Override
    public float getHudHeight() {
        return Math.max(vAnimation, 20f) * getScale();
    }

    private void onRender(RenderSkiaEvent event) {
        MinecraftClient client = event.client();
        if (client == null || client.getWindow() == null || client.player == null || client.world == null) return;
        if (!isHudVisible(client)) return;

        float windowScale = (float) client.getWindow().getScaleFactor();
        float hudScale = getScale();
        float originX = getX(client.getWindow().getScaledWidth());
        float originY = getY(client.getWindow().getScaledHeight());

        SkiaRenderer.render(canvas -> {
            canvas.save();
            canvas.scale(windowScale, windowScale);
            canvas.translate(originX, originY);
            canvas.scale(hudScale, hudScale);
            draw(canvas, animSpeed);
            canvas.restore();
        });
    }

    // 以 (0,0) 为面板锚点（锚点是底边中心，往上展开）——与 Eastern 其他 HUD 一致
    private void draw(Canvas canvas, float animSpd) {
        Font titleFont = SkiaFontManager.getMedium(8f);
        Font rowFont = SkiaFontManager.getInterMedium(7f);
        if (titleFont == null || rowFont == null) return;

        List<BindRow> rows = collectRows(rowFont);

        float[] size = new float[2];
        measureLayout(titleFont, rowFont, rows, size);
        float targetW = size[0], targetH = size[1];

        vAnimation = MathUtil.lerp(animSpd, vAnimation, targetH);
        hAnimation = MathUtil.lerp(animSpd, hAnimation, targetW);

        float r = round.getValue();
        int bgColor = applyAlphaF(0xFF0E0E12, bgAlpha.getValue() / 100f * 0.85f + 0.05f);
        int accent = com.eastern.util.ThemeColorUtil.getThemeColor();

        float w = hAnimation, h = vAnimation;
        float panelY = -h;

        // 底板 + 顶部高光边（Eastern 玻璃质感）
        SkiaRenderer.drawRRect(canvas, 0f, panelY, w, h, r, bgColor);
        try (io.github.humbleui.skija.Paint stroke = new io.github.humbleui.skija.Paint()) {
            stroke.setAntiAlias(true);
            stroke.setMode(io.github.humbleui.skija.PaintMode.STROKE);
            stroke.setStrokeWidth(0.8f);
            stroke.setColor(applyAlphaF(0xFFFFFFFF, 0.12f));
            canvas.drawRRect(RRect.makeXYWH(0.4f, panelY + 0.4f, w - 0.8f, h - 0.8f, Math.max(0.4f, r - 0.4f)), stroke);
        }

        // ===== 标题：整词绘制不切字，"Key" accent + "Binds" 白（同色系干净渐变感）=====
        float contentTop = panelY + PAD_Y;
        if (showTitle.getValue()) {
            String full = "KeyBinds";
            float fullW = titleFont.measureTextWidth(full);
            String left = "Key";
            float leftW = titleFont.measureTextWidth(left);
            float startX = (w - fullW) / 2f;
            float titleCap = titleFont.getMetrics().getCapHeight();
            float baseline = contentTop + (TITLE_H - PAD_Y * 1.5f) / 2f + titleCap / 2f;

            SkiaRenderer.drawString(canvas, left, startX, baseline, titleFont, accent);
            SkiaRenderer.drawString(canvas, full.substring(left.length()), startX + leftW, baseline,
                    titleFont, 0xFFFFFFFF);

            // 标题下分隔：accent 短条居中（比细线精致）
            float lineW = Math.min(w - PAD_X * 2f, 24f);
            SkiaRenderer.drawRRect(canvas, (w - lineW) / 2f, panelY + TITLE_H - 3.5f,
                    lineW, 0.8f, 0.4f, applyAlphaF(accent, 0.45f));

            contentTop = panelY + TITLE_H;
        }

        // ===== 行列表：名字左对齐，键名右对齐（开白关灰，键名用次要色）=====
        int onColor = 0xFFFFFFFF;
        int offColor = applyAlphaF(0xFFE9F9FF, 0.55f);
        int keyColorOff = applyAlphaF(0xFFE9F9FF, 0.42f);

        float rowCap = rowFont.getMetrics().getCapHeight();
        float y = contentTop + ROW_H / 2f;

        canvas.save();
        canvas.clipRect(Rect.makeXYWH(0, panelY, w, h));

        for (BindRow row : rows) {
            boolean on = row.module().isEnabled();
            SkiaRenderer.drawString(canvas, row.name(), PAD_X, y + rowCap / 2f, rowFont,
                    on ? onColor : offColor);

            // 键名右对齐（开启时键名也用 accent 提示）
            float keyX = w - PAD_X - row.keyW();
            SkiaRenderer.drawString(canvas, row.keyName(), keyX, y + rowCap / 2f, rowFont,
                    on ? applyAlphaF(accent, 0.85f) : keyColorOff);

            y += ROW_H;
        }
        canvas.restore();
    }

    // EditHUD 设计师预览：直接算目标尺寸并完整绘制
    @Override
    public boolean renderDesignerPreview(Canvas canvas, float slotX, float slotY, float slotW, float slotH, float alpha) {
        // 预览时直接到位，不播动画
        float oldV = vAnimation, oldH = hAnimation;
        Font rowFont = SkiaFontManager.getInterMedium(7f);
        Font titleFont = SkiaFontManager.getMedium(8f);
        if (rowFont != null && titleFont != null) {
            float[] size = new float[2];
            measureLayout(titleFont, rowFont, collectRows(rowFont), size);
            vAnimation = size[1];
            hAnimation = size[0];
        }

        canvas.save();
        canvas.translate(slotX, slotY + slotH); // 锚点=底边
        canvas.scale(getScale(), getScale());
        draw(canvas, 1f);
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
