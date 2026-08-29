package com.eastern.util.math;

import com.eastern.util.misc.MathUtil;

public class MathUtils {
    public static double getRandomInRange(double max, double min) {
        return MathUtil.getRandomInRange((float) min, (float) max);
    }
}
