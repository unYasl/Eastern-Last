package com.eastern.ui.staraingui;

import java.awt.Color;


public final class StarainColors {

    private StarainColors() {
    }

    public static Color getColor(int brightness) {
        return getColor(brightness, brightness, brightness, 255);
    }

    public static Color getColor(int brightness, int alpha) {
        return getColor(brightness, brightness, brightness, alpha);
    }

    public static Color getColor(int red, int green, int blue) {
        return getColor(red, green, blue, 255);
    }

    public static Color getColor(int red, int green, int blue, int alpha) {
        return new Color(red, green, blue, alpha);
    }

    public static Color withAlpha(Color color, float alpha) {
        int a = (int) (alpha * 255);
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), a);
    }

    public static Color blendColors(Color c1, Color c2, float ratio) {
        ratio = Math.max(0.0f, Math.min(1.0f, ratio));
        int r = (int) (c1.getRed() + (c2.getRed() - c1.getRed()) * ratio);
        int g = (int) (c1.getGreen() + (c2.getGreen() - c1.getGreen()) * ratio);
        int b = (int) (c1.getBlue() + (c2.getBlue() - c1.getBlue()) * ratio);
        int a = (int) (c1.getAlpha() + (c2.getAlpha() - c1.getAlpha()) * ratio);
        return new Color(r, g, b, a);
    }


    public static Color interpolateColorsBackAndForth(int speed, int index, Color start, Color end, boolean trueColor) {
        int angle = (int) ((System.currentTimeMillis() / speed + index) % 360);
        angle = (angle >= 180 ? 360 - angle : angle) * 2;
        return trueColor ? interpolateColorHue(start, end, angle / 360f) : blendColors(start, end, angle / 360f);
    }

    private static Color interpolateColorHue(Color color1, Color color2, float amount) {
        amount = Math.min(1, Math.max(0, amount));
        float[] color1HSB = Color.RGBtoHSB(color1.getRed(), color1.getGreen(), color1.getBlue(), null);
        float[] color2HSB = Color.RGBtoHSB(color2.getRed(), color2.getGreen(), color2.getBlue(), null);
        float h = color1HSB[0] + (color2HSB[0] - color1HSB[0]) * amount;
        float s = color1HSB[1] + (color2HSB[1] - color1HSB[1]) * amount;
        float b = color1HSB[2] + (color2HSB[2] - color1HSB[2]) * amount;
        Color result = Color.getHSBColor(h, s, b);
        int a = Math.round(color1.getAlpha() + (color2.getAlpha() - color1.getAlpha()) * amount);
        return new Color(result.getRed(), result.getGreen(), result.getBlue(), Math.max(0, Math.min(255, a)));
    }
}
