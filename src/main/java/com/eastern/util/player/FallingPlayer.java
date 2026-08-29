package com.eastern.util.player;

import com.eastern.util.rotation.RotationUtils;
import com.eastern.util.rotation.Rotation;
import com.eastern.util.player.BlockUtil;
import lombok.Getter;
import lombok.Setter;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

@Getter
@Setter
public class FallingPlayer {

    private double x;
    private double y;
    private double z;
    private Vec3d motion;
    private Vec3d eyePos;
    private float yaw;
    private float strafe;
    private float forward;
    private float jumpMovementFactor;
    private float movementSpeed;
    private boolean onGround;
    private final MinecraftClient mc = MinecraftClient.getInstance();

    public FallingPlayer(PlayerEntity player) {
        this.x = player.getX();
        this.y = player.getY();
        this.z = player.getZ();
        this.motion = player.getVelocity();
        Rotation serverRot = RotationUtils.getServerRotation();
        this.yaw = serverRot != null ? serverRot.yaw : player.getYaw();
        this.strafe = mc.player.input.getMovementInput().x;
        this.forward = mc.player.input.getMovementInput().y;
        this.movementSpeed = player.getMovementSpeed();
        this.onGround = player.isOnGround();
        this.jumpMovementFactor = player.isSprinting() ? 0.026f : 0.02f;
        this.eyePos = mc.player.getEyePos();
    }

    private void calculateForTick() {
        float dragX = 0.91f;
        float dragZ = dragX;
        float dragY = 0.98f;
        float acceleration = this.jumpMovementFactor;

        updateVelocity(acceleration, new Vec3d(this.strafe, 0, this.forward));
        this.x += motion.x;
        this.y += motion.y;
        this.z += motion.z;
        updateGroundState();
        double gravity = 0.08D;
        this.motion = this.motion.add(0, -gravity, 0);
        this.eyePos = new Vec3d(this.x, this.y + mc.player.getEyeHeight(mc.player.getPose()), this.z);
        this.motion = new Vec3d(
                this.motion.x * dragX,
                this.motion.y * dragY,
                this.motion.z * dragZ
        );
    }

    private void updateGroundState() {
        BlockPos pos = BlockPos.ofFloored(x, y - 0.1, z);
        this.onGround = BlockUtil.isPlaceable(mc.world.getBlockState(pos).getBlock());
    }

    private void updateVelocity(float speed, Vec3d input) {
        double lengthSquared = input.lengthSquared();
        if (lengthSquared < 1.0E-7D) {
            return;
        }

        Vec3d normalizedInput = (lengthSquared > 1.0D ? input.normalize() : input).multiply(speed);

        float f = MathHelper.sin(this.yaw * ((float) Math.PI / 180F));
        float g = MathHelper.cos(this.yaw * ((float) Math.PI / 180F));
        double inputX = normalizedInput.x * (double) g - normalizedInput.z * (double) f;
        double inputZ = normalizedInput.z * (double) g + normalizedInput.x * (double) f;

        this.motion = this.motion.add(inputX, 0, inputZ);
    }

    public void calculate(int ticks) {
        for (int i = 0; i < ticks; i++) {
            calculateForTick();
        }
    }

    public BlockPos findCollision(int ticks) {
        for (int i = 0; i < ticks; i++) {
            calculateForTick();
            BlockPos below = BlockPos.ofFloored(x, y - 0.1, z);
            if (BlockUtil.isPlaceable(mc.world.getBlockState(below).getBlock())) {
                return below;
            }
        }
        return null;
    }

    public Vec3d getEyePos() {
        return eyePos.add(0);
    }

    public Vec3d getPos() {
        return new Vec3d(x, y, z);
    }
}
