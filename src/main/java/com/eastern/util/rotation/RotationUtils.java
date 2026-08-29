package com.eastern.util.rotation;

import com.eastern.util.player.RotationUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

// 旋转状态单例：记住服务端当前/上一帧角度，发包和预测都从这里取
public class RotationUtils {
    public static Rotation rotation;
    public static Rotation lastRotation;
    public static MoveFixMode strafeFixMode = MoveFixMode.None;

    private static final MinecraftClient mc = MinecraftClient.getInstance();

    public static Rotation getClosestToBlockFace(BlockPos pos, Direction face, float currentYaw, float currentPitch) {
        Vec3d center = new Vec3d(
                pos.getX() + 0.5 + face.getOffsetX() * 0.5,
                pos.getY() + 0.5 + face.getOffsetY() * 0.5,
                pos.getZ() + 0.5 + face.getOffsetZ() * 0.5
        );

        List<Rotation> candidates = new ArrayList<>();
        float baseYaw = (float) Math.toDegrees(Math.atan2(center.z - mc.player.getZ(), center.x - mc.player.getX())) - 90f;
        float basePitch = (float) -Math.toDegrees(Math.atan2(center.y - (mc.player.getY() + mc.player.getEyeHeight(mc.player.getPose())), Math.hypot(center.x - mc.player.getX(), center.z - mc.player.getZ())));

        for (int yawOffset = -360; yawOffset <= 360; yawOffset += 360) {
            candidates.add(new Rotation(baseYaw + yawOffset, basePitch));
        }

        Rotation closest = candidates.get(0);
        double minDiff = Double.MAX_VALUE;
        for (Rotation candidate : candidates) {
            double diff = Math.abs(normalizeYawDiff(candidate.yaw, currentYaw)) + Math.abs(candidate.pitch - currentPitch);
            if (diff < minDiff) {
                minDiff = diff;
                closest = candidate;
            }
        }

        // 套灵敏度补丁，不然服务端收到的角度会偏，转身越转越歪
        float[] patched = RotationUtil.applySensitivityPatch(new float[]{closest.yaw, closest.pitch});
        closest.yaw = patched[0];
        closest.pitch = patched[1];

        return closest;
    }

    public static Rotation getServerRotation() {
        if (rotation != null) return rotation;
        if (mc.player == null) return new Rotation(0, 0);
        return new Rotation(mc.player.getYaw(), mc.player.getPitch());
    }

    public static Rotation getRotation() {
        return rotation;
    }

    public static Rotation getLastRotation() {
        return lastRotation;
    }

    public static float normalizeYawDiff(float yaw1, float yaw2) {
        float diff = yaw1 - yaw2;
        while (diff > 180) diff -= 360;
        while (diff < -180) diff += 360;
        return diff;
    }

    public static double yawDiffDirectly(float yaw1, float yaw2) {
        double diff = Math.abs(yaw1 - yaw2) % 360;
        return diff > 180 ? 360 - diff : diff;
    }

    public static float smooth(float angle, float step) {
        if (angle > step) return step;
        if (angle < -step) return -step;
        return angle;
    }

    public static Rotation getRotationByVector(Vec3d from, Vec3d to, boolean predict) {
        double diffX = to.x - from.x;
        double diffY = to.y - from.y;
        double diffZ = to.z - from.z;
        double distXZ = Math.sqrt(diffX * diffX + diffZ * diffZ);

        float yaw = (float) Math.toDegrees(Math.atan2(diffZ, diffX)) - 90f;
        float pitch = (float) -Math.toDegrees(Math.atan2(diffY, distXZ));
        return new Rotation(yaw, pitch);
    }

    public static void setRotation(Rotation rot, int priority, MoveFixMode mode) {
        rotation = rot;
        strafeFixMode = mode;
    }

    public static void setRotationDirectly(Rotation rot, MoveFixMode mode) {
        rotation = rot;
        strafeFixMode = mode;
    }

    public static boolean accepted(int priority) {
        return true;
    }

    public static float[] toFloatArray(Rotation rot) {
        if (rot == null) return null;
        return new float[]{rot.yaw, rot.pitch};
    }

    public static Rotation clampPitch(Rotation rotation) {
        rotation.pitch = MathHelper.clamp(rotation.pitch, -90f, 90f);
        return rotation;
    }
}
