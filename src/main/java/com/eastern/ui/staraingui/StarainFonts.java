package com.eastern.ui.staraingui;

import com.eastern.util.font.SkiaFontManager;
import io.github.humbleui.skija.Font;


public final class StarainFonts {

    private StarainFonts() {
    }


    public static Font getRegular(float size) {
        return SkiaFontManager.getFont("starain-noto-regular", size);
    }


    public static Font getMedium(float size) {
        return SkiaFontManager.getFont("starain-noto-medium", size);
    }


    public static Font getWaterMark(float size) {
        return SkiaFontManager.getFont("starain-urbanist", size);
    }


    public static Font getIcon(float size) {
        return SkiaFontManager.getFont("starain-symbols", size);
    }


    public static Font getIconFill(float size) {
        return SkiaFontManager.getFont("starain-symbols-fill", size);
    }


    public static Font getFallback(float size) {
        return SkiaFontManager.getFont("starain-noto-regular", size);
    }

    public static Font getProductSansMedium(float size) {
        return SkiaFontManager.getFont("starain-productsans-medium", size);
    }

    public static Font getProductSansBold(float size) {
        return SkiaFontManager.getFont("starain-productsans-bold", size);
    }
}
