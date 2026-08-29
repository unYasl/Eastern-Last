package com.eastern.ui.staraingui;


public final class StarainTimer {


    private static float delta;
    private static long lastFrame = System.nanoTime();

    public float target;
    public float speed = 0.4F;
    public float value;

    public StarainTimer(float target) {
        this.target = target;
        this.value = target;
    }

    public StarainTimer(float target, float value) {
        this.target = target;
        this.value = value;
    }

    public StarainTimer(float target, float value, float speed) {
        this.target = target;
        this.value = value;
        this.speed = speed;
    }

    public static void updateDelta() {
        long now = System.nanoTime();
        delta = Math.min(100.0F, Math.max(0.0F, (now - lastFrame) / 1_000_000.0F));
        lastFrame = now;
    }

    public void update(boolean increment) {
        float goal = increment ? this.target : 0.0F;
        float distance = Math.abs(this.value - goal);
        if (distance < 0.5F) {
            this.value = goal;
            return;
        }
        this.value = getAnimationState(this.value, goal, Math.max(10.0F, distance * 40.0F) * this.speed);
    }

    public boolean isAnimationDone(boolean increment) {
        return increment ? this.value == this.target : this.value == 0.0F;
    }

    private static float getAnimationState(float animation, float finalState, float speed) {
        float add = delta * (speed / 1000.0F);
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
