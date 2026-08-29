package com.eastern.util.animation;

import lombok.experimental.UtilityClass;

// 每帧向目标值逼近一小步的插值，speed 控制快慢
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
