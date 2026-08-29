package com.eastern.util;

// 界面用的数学小工具，插值缓动和点选判断都扔这
public final class UiMathUtil {
    private UiMathUtil() {
    }

    public static float clamp01(float value) {
        return Math.max(0f, Math.min(1f, value));
    }

    public static float easeOutCubic(float t) {
        return 1f - (float) Math.pow(1f - t, 3f);
    }

    public static float easeOutQuart(float t) {
        return 1f - (float) Math.pow(1f - t, 4f);
    }

    public static boolean isInside(double x, double y, float rx, float ry, float rw, float rh) {
        return x >= rx && x <= rx + rw && y >= ry && y <= ry + rh;
    }

    public static boolean isInsidePositiveRect(double x, double y, float rx, float ry, float rw, float rh) {
        return rw > 0f && rh > 0f && isInside(x, y, rx, ry, rw, rh);
    }
}
