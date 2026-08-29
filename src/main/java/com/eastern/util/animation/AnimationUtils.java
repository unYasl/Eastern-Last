package com.eastern.util.animation;

// 按帧间隔推进的数值缓动，适合每帧调用（记得先给 delta 赋值）
public class AnimationUtils {
    public static int delta;

    public static float getAnimationState(float animation, float finalState, float speed) {
        float add = (float) delta * (speed / 1000.0F);
        if (animation < finalState) {
            if (animation + add < finalState) {
                animation += add;
            } else {
                animation = finalState;
            }
        } else if (animation - add > finalState) {
            animation -= add;
        } else {
            animation = finalState;
        }
        return animation;
    }
}