package com.eastern.util.camera;

import com.eastern.module.impl.render.MotionCamera;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;

///BY YASL
public final class MotionCameraManager {
    private static final double STILL_EPSILON_SQR = 0.000004;
    private static final double MAX_FRAME_TIME_SECONDS = 0.05;
    private static final float DISTANCE_EPSILON = 0.001f;
    private static final float PULL_DISTANCE_SPEED = 0.015f;

    private static Vec3d anchor;
    private static Entity trackedEntity;
    private static long lastUpdateNanos;
    private static float currentCameraDistance;

    private MotionCameraManager() {}

    public static boolean active(MotionCamera module, boolean detached, Entity entity) {
        return module != null && module.isEnabled() && detached && entity instanceof ClientPlayerEntity;
    }

    public static boolean transitioning(MotionCamera module) {
        return module != null && module.isEnabled() && currentCameraDistance > DISTANCE_EPSILON;
    }

    public static Vec3d updateAnchor(MotionCamera module, Entity entity, float partialTick) {
        Vec3d target = entity.getEyePos();
        if (trackedEntity != entity || anchor == null) {
            trackedEntity = entity;
            anchor = target;
            lastUpdateNanos = System.nanoTime();
            return anchor;
        }

        Vec3d delta = target.subtract(anchor);
        double distanceSqr = delta.lengthSquared();
        if (distanceSqr < STILL_EPSILON_SQR) {
            return anchor;
        }

        double dt = frameTimeSeconds();
        double distance = Math.sqrt(distanceSqr);
        double slider = clamp(module.followSpeed.getValue(), 0.0f, 1.0f);
        double curved = slider * slider * slider;
        double baseRate = 0.18 + curved * 14.0;
        double distanceRate = Math.min(distance, 6.0) * (0.35 + curved * 4.5);
        double factor = 1.0 - Math.exp(-(baseRate + distanceRate) * dt);
        anchor = anchor.add(delta.multiply(factor));
        return anchor;
    }

    public static float cameraDistance(MotionCamera module) {
        return clamp(module.distance.getValue(), 1.0f, 8.0f);
    }

    public static float smoothDistance(MotionCamera module, float partialTick, boolean detached) {
        float target = (module != null && module.isEnabled() && detached) ? cameraDistance(module) : 0.0f;
        float speed = PULL_DISTANCE_SPEED * Math.max(0.0f, partialTick) * 10.0f;
        currentCameraDistance += (target - currentCameraDistance) * speed;
        if (Math.abs(currentCameraDistance - target) < DISTANCE_EPSILON) {
            currentCameraDistance = target;
        }
        return currentCameraDistance;
    }

    public static void reset() {
        anchor = null;
        trackedEntity = null;
        lastUpdateNanos = 0L;
        currentCameraDistance = 0.0f;
    }

    private static double frameTimeSeconds() {
        long now = System.nanoTime();
        if (lastUpdateNanos == 0L) {
            lastUpdateNanos = now;
            return 1.0 / 60.0;
        }
        double dt = (now - lastUpdateNanos) / 1_000_000_000.0;
        lastUpdateNanos = now;
        return Math.max(0.0, Math.min(MAX_FRAME_TIME_SECONDS, dt));
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
