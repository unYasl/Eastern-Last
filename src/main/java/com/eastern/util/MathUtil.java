package com.eastern.util;

// 通用数学工具，clamp/lerp 就这么几个，别到处重复写了
public final class MathUtil {
    private MathUtil() {
    }

    public static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    public static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    public static double lerp(double delta, double start, double end) {
        return start + delta * (end - start);
    }

    public static float lerp(float delta, float start, float end) {
        return start + delta * (end - start);
    }

    public static double toRadians(double degrees) {
        return Math.toRadians(degrees);
    }
}
