package com.eastern.ui.nitrogui;

import com.eastern.module.impl.render.ClickGui;
import com.eastern.Eastern;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.render.NitroTheme;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.FilterBlurMode;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.Image;
import io.github.humbleui.skija.MaskFilter;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.types.RRect;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * Nitro ClickGUI 移植基建（NewClickGui 全家桶共用）。
 * <p>
 * 字号铁律：Nitro SkiaFontRenderer 实际渲染 = 参数 × 0.5（Watermark/ArrayList 阶段实测），
 * 所以 FontSet.ROBOTO.getFont(18) → nitroFont("nitro-roboto", 18)（内部 ×0.5 = 9px）。
 * 字体文件 = Nitro assets 原版（roboto-regular/roboto-bold/clickgui-icon.ttf）。
 */
public final class NitroGuiUtil {

    private NitroGuiUtil() {}

    // ========== 字体（FontSet 语义 ×0.5）==========

    /** FontSet.ROBOTO */
    public static Font roboto(int nitroSize) {
        return SkiaFontManager.getFont("nitro-roboto", nitroSize * 0.5f);
    }

    /** FontSet.ROBOTO_BOLD */
    public static Font robotoBold(int nitroSize) {
        return SkiaFontManager.getFont("nitro-roboto-bold", nitroSize * 0.5f);
    }

    /** FontSet.CLICKGUI_ICON */
    public static Font clickguiIcon(int nitroSize) {
        return SkiaFontManager.getFont("nitro-clickgui-icon", nitroSize * 0.5f);
    }

    // ========== 主题色（ClickGui.ACCENT_COLOR = Eastern ClickGui.themeColor）==========

    public static int accentColor() {
        ClickGui clickGui = Eastern.instance != null
                ? (ClickGui) Eastern.instance.getModuleManager().getModule(ClickGui.class) : null;
        return clickGui != null ? clickGui.getThemeColor() : 0xFFBB86FC;
    }

    /** Nitro Theme.getClientColor(index)：主题流动色（NitroTheme.getClientColor 1:1） */
    public static int clientColor(int index) {
        return NitroTheme.getClientColor(index);
    }

    // ========== SkiaContext.renderShadow 语义：黑色 OUTER blur 阴影（Nitro 惯用 FilterBlurMode.OUTER） ==========

    public static void renderShadow(Canvas canvas, float x, float y, float w, float h, float r, float blur) {
        try (Paint paint = new Paint()) {
            paint.setAntiAlias(true);
            paint.setColor(0xFF000000);
            paint.setMaskFilter(MaskFilter.makeBlur(FilterBlurMode.OUTER, blur, true));
            canvas.drawRRect(RRect.makeXYWH(x, y, w, h, r), paint);
        }
    }

    // ========== 图片缓存（classpath PNG → Skia Image，anby 同模式） ==========

    private static final Map<String, Image> IMAGE_CACHE = new HashMap<>();

    /** /assets/eastern/image/nitro/ 下的 PNG 缓存加载 */
    public static Image image(String name) {
        Image cached = IMAGE_CACHE.get(name);
        if (cached != null && !cached.isClosed()) return cached;
        try (InputStream is = NitroGuiUtil.class
                .getResourceAsStream("/assets/eastern/image/nitro/" + name)) {
            if (is == null) return null;
            Image img = Image.makeFromEncoded(is.readAllBytes());
            IMAGE_CACHE.put(name, img);
            return img;
        } catch (Throwable t) {
            return null;
        }
    }
}
