package com.eastern.util;

import java.awt.*;

// 颜色按 ARGB 拆包打包，插值、调透明度、混合都在这
public class ColorUtils {

    public static int interpolate(int color1, int color2, float factor) {
        factor = Math.min(1.0f, Math.max(0.0f, factor));

        int a1 = (color1 >> 24) & 0xFF;
        int r1 = (color1 >> 16) & 0xFF;
        int g1 = (color1 >> 8) & 0xFF;
        int b1 = color1 & 0xFF;

        int a2 = (color2 >> 24) & 0xFF;
        int r2 = (color2 >> 16) & 0xFF;
        int g2 = (color2 >> 8) & 0xFF;
        int b2 = color2 & 0xFF;

        int r = (int) (r1 + (r2 - r1) * factor);
        int g = (int) (g1 + (g2 - g1) * factor);
        int b = (int) (b1 + (b2 - b1) * factor);
        int a = (int) (a1 + (a2 - a1) * factor);

        return (a << 24) | (r << 16) | (g << 8) | b;
    }


    public static int applyAlpha(int color, float alpha) {
        int a = (color >> 24) & 0xFF;
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        int newA = (int) (a * alpha);
        return (newA << 24) | (r << 16) | (g << 8) | b;
    }

    public static int blend(int baseColor, int overlayColor) {
        float oa = ((overlayColor >> 24) & 0xFF) / 255f;
        float ba = ((baseColor >> 24) & 0xFF) / 255f;

        float outA = oa + ba * (1f - oa);
        if (outA <= 0f) {
            return 0;
        }

        float br = (baseColor >> 16) & 0xFF;
        float bg = (baseColor >> 8) & 0xFF;
        float bb = baseColor & 0xFF;

        float or = (overlayColor >> 16) & 0xFF;
        float og = (overlayColor >> 8) & 0xFF;
        float ob = overlayColor & 0xFF;

        int outR = Math.max(0, Math.min(255, Math.round((or * oa + br * ba * (1f - oa)) / outA)));
        int outG = Math.max(0, Math.min(255, Math.round((og * oa + bg * ba * (1f - oa)) / outA)));
        int outB = Math.max(0, Math.min(255, Math.round((ob * oa + bb * ba * (1f - oa)) / outA)));
        int outAlpha = Math.max(0, Math.min(255, Math.round(outA * 255f)));

        return (outAlpha << 24) | (outR << 16) | (outG << 8) | outB;
    }

    public static int fromHSB(float h, float s, float b) {
        return 0xFF000000 | (Color.HSBtoRGB(h, s, b) & 0x00FFFFFF);
    }

    public static float[] getHSB(int color) {
        float[] hsb = new float[3];
        Color c = new Color(color, true);
        Color.RGBtoHSB(c.getRed(), c.getGreen(), c.getBlue(), hsb);
        return hsb;
    }

    public static int darker(int color, float factor) {
        int a = (color >> 24) & 0xFF;
        int r = Math.max(0, Math.min(255, (int) (((color >> 16) & 0xFF) * factor)));
        int g = Math.max(0, Math.min(255, (int) (((color >> 8) & 0xFF) * factor)));
        int b = Math.max(0, Math.min(255, (int) ((color & 0xFF) * factor)));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static int brighter(int color, float factor) {
        int a = (color >> 24) & 0xFF;
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        if (r == 0 && g == 0 && b == 0) return (a << 24) | (3 << 16) | (3 << 8) | 3;
        if (r > 0 && r < 3) r = 3;
        if (g > 0 && g < 3) g = 3;
        if (b > 0 && b < 3) b = 3;
        return (a << 24) |
                (Math.min(255, (int) (r * factor)) << 16) |
                (Math.min(255, (int) (g * factor)) << 8) |
                Math.min(255, (int) (b * factor));
    }

    public static int getRed(int color) {
        return (color >> 16) & 0xFF;
    }

    public static int getGreen(int color) {
        return (color >> 8) & 0xFF;
    }

    public static int getBlue(int color) {
        return color & 0xFF;
    }

    public static int getAlpha(int color) {
        return (color >> 24) & 0xFF;
    }
}
