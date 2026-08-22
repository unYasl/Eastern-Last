package com.eastern.util.animation.anime;

public class Animation {
    private final Easing defaultEasing;
    private final long duration;

    private float startValue;
    private float targetValue;
    private long startTime;
    private boolean running;
    private long durationOverride = -1;
    private Easing easingOverride;

    public Animation(Easing easing, long duration) {
        this.defaultEasing = easing;
        this.duration = duration;
    }

    public void setValue(float value) {
        this.startValue = value;
        this.targetValue = value;
        this.running = false;
    }

    public void animate(float target) {
        if (target == targetValue && running) return;
        this.startValue = getValue();
        this.targetValue = target;
        this.startTime = System.currentTimeMillis();
        this.running = true;
    }

    public float getValue() {
        if (!running) return targetValue;
        long effectiveDuration = durationOverride > 0 ? durationOverride : duration;
        long elapsed = System.currentTimeMillis() - startTime;
        float t = (float) elapsed / effectiveDuration;
        if (t >= 1.0f) {
            running = false;
            return targetValue;
        }
        Easing easing = easingOverride != null ? easingOverride : defaultEasing;
        return startValue + (targetValue - startValue) * easing.ease(t);
    }

    public boolean isRunning() { return running; }

    public void setDuration(long duration) { this.durationOverride = duration; }

    public void setEasing(Easing easing) { this.easingOverride = easing; }
}
