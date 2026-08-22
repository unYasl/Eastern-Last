package com.eastern.util.animation;

import lombok.experimental.UtilityClass;

@UtilityClass
public class AnimationUtil {

    public float animate(float current, float target, float speed) {
        if (current == target) return current;
        return current + (target - current) * speed;
    }

    public double animate(double current, double target, double speed) {
        if (current == target) return current;
        return current + (target - current) * speed;
    }
}
