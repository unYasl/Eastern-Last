package com.eastern.util.animation.impl;

import com.eastern.util.animation.Animation;
import com.eastern.util.animation.Direction;

public class EaseOutExpo extends Animation {

    public EaseOutExpo(int ms, double endPoint) {
        super(ms, endPoint);
    }

    public EaseOutExpo(int ms, double endPoint, Direction direction) {
        super(ms, endPoint, direction);
    }

    @Override
    protected double getEquation(double x) {
        return x >= 1.0 ? 1.0 : 1.0 - Math.pow(2, -10 * x);
    }
}
