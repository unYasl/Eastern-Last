package com.eastern.util.rotation;

import com.eastern.util.player.RotationUtil;
import net.minecraft.util.math.MathHelper;

public class Rotation {
    public float yaw;
    public float pitch;

    public Rotation(float yaw, float pitch) {
        this.yaw = yaw;
        this.pitch = pitch;
    }

    public Rotation(double yaw, double pitch) {
        this((float) yaw, (float) pitch);
    }

    public float getYaw() {
        return yaw;
    }

    public float getPitch() {
        return pitch;
    }

    public void fixedSensitivity(float sensitivity) {
        float[] patched = RotationUtil.applySensitivityPatch(new float[]{yaw, pitch});
        this.yaw = patched[0];
        this.pitch = patched[1];
    }

    public Rotation clampPitch() {
        this.pitch = MathHelper.clamp(this.pitch, -90f, 90f);
        return this;
    }
}
