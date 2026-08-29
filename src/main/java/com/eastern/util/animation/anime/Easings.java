package com.eastern.util.animation.anime;

// 动画缓动函数表，GUI 进出场全靠它
public class Easings {
    public static final Easing LINEAR = t -> t;
    public static final Easing QUAD_IN = t -> t * t;
    public static final Easing QUAD_OUT = t -> t * (2 - t);
    public static final Easing CUBIC_IN = t -> t * t * t;
    public static final Easing CUBIC_OUT = t -> { float t1 = t - 1; return t1 * t1 * t1 + 1; };
    public static final Easing QUART_IN = t -> t * t * t * t;
    public static final Easing QUART_OUT = t -> { float t1 = t - 1; return 1 - t1 * t1 * t1 * t1; };
    public static final Easing EXPO_OUT = t -> t == 1 ? 1 : 1 - (float) Math.pow(2, -10 * t);
    public static final Easing IN_OUT_QUAD = t -> t < 0.5f ? 2 * t * t : 1 - (float) Math.pow(-2 * t + 2, 2) / 2f;

    public static final Easing QUINT_OUT = t -> 1 - (float) Math.pow(1 - t, 5);
    public static final Easing SINE_OUT = t -> (float) Math.sin(t * Math.PI / 2);

    public static final Easing CIRC_OUT = t -> (float) Math.sqrt(1 - (1 - t) * (1 - t));
    public static final Easing OUT_ELASTIC = t -> {
        if (t == 0) return 0f;
        if (t == 1) return 1f;
        float c4 = (float) (2 * Math.PI / 3);
        return (float) (Math.pow(2, -10 * t) * Math.sin((t * 10 - 0.75) * c4) + 1);
    };
    public static final Easing IN_BACK = t -> {
        float c1 = 1.70158f;
        float c3 = c1 + 1;
        return c3 * t * t * t - c1 * t * t;
    };

    public static final Easing BACK_OUT = t -> {
        float c1 = 1.70158f;
        float c3 = c1 + 1f;
        float u = t - 1f;
        return 1f + c3 * u * u * u + c1 * u * u;
    };

    public static final Easing CUBIC_BOTH = t -> t < 0.5f
            ? 4f * t * t * t
            : 1f - (float) Math.pow(-2f * t + 2f, 3) / 2f;

    public static final Easing DYNAMIC_ISLAND =
            t -> (float) (1 - Math.cos(t * Math.PI * (0.2 + 2.5 * Math.pow(t, 3))) * Math.exp(-t * 5));
}