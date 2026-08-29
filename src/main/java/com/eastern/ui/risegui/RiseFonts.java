package com.eastern.ui.risegui;

import com.eastern.util.font.SkiaFontManager;
import io.github.humbleui.skija.Font;

///每个ClickGUI相互独立，使用不同的Font以及设置项
public final class RiseFonts {

    private RiseFonts() {
    }
    public static Font getMain(float size) {
        return SkiaFontManager.getFont("rise-productsans-regular", size);
    }

    public static Font getMainMedium(float size) {
        return SkiaFontManager.getFont("rise-productsans-medium", size);
    }

    public static Font getMainBold(float size) {
        return SkiaFontManager.getFont("rise-productsans-bold", size);
    }

    public static Font getHarmony(float size) {
        return SkiaFontManager.getFont("rise-harmonyos-regular", size);
    }

    public static Font getHarmonyMedium(float size) {
        return SkiaFontManager.getFont("rise-harmonyos-medium", size);
    }

    public static Font getIcon1(float size) {
        return SkiaFontManager.getFont("rise-icon-1", size);
    }

    public static Font getIcon3(float size) {
        return SkiaFontManager.getFont("rise-icon-3", size);
    }
}
