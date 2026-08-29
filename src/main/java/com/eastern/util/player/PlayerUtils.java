package com.eastern.util.player;

import com.eastern.util.Util;
import com.eastern.util.player.MovementUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;

// 玩家状态速查：移动、速度药水等级、落地/离地计时都在这
public class PlayerUtils {
    private static final MinecraftClient mc = MinecraftClient.getInstance();

    public static int offGroundTicks = 0;
    public static int onGroundTicks = 0;
    public static double lastPitchDiff = 0;
    public static double lastPlacePitchDiff = 0;

    public static boolean isMoving() {
        return MovementUtil.isMoving();
    }

    public static float getMoveSpeedEffectAmplifier() {
        if (mc.player == null) return 0;
        if (mc.player.hasStatusEffect(StatusEffects.SPEED)) {
            return mc.player.getStatusEffect(StatusEffects.SPEED).getAmplifier() + 1;
        }
        return 0;
    }

    public static BlockPos blockRelativeToPlayer(int x, int y, int z) {
        if (mc.player == null) return BlockPos.ORIGIN;
        return new BlockPos((int) mc.player.getX() + x, (int) mc.player.getY() + y, (int) mc.player.getZ() + z);
    }

    public static void updateTicks() {
        if (mc.player == null) return;
        if (mc.player.isOnGround()) {
            onGroundTicks++;
            offGroundTicks = 0;
        } else {
            offGroundTicks++;
            onGroundTicks = 0;
        }
    }
}
