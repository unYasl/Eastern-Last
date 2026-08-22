package com.eastern.util.animation.impl;

import com.eastern.util.animation.Animation;
import com.eastern.util.animation.Direction;

public class SmoothStepAnimation extends Animation {

    public SmoothStepAnimation(int ms, double endPoint, Direction direction) {
        super(ms, endPoint, direction);
    }

    @Override
    protected double getEquation(double x) {
        return x * x * (3.0 - 2.0 * x);
    }
}
