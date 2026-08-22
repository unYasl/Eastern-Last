package com.eastern.util.math;

import com.eastern.util.misc.MathUtil;

public class RandomUtils {
    public static float generateRandomFloat(float min, float max) {
        return MathUtil.getRandomInRange(min, max);
    }

    public static double nextDouble(double min, double max) {
        return MathUtil.getRandomInRange((float) min, (float) max);
    }
}
