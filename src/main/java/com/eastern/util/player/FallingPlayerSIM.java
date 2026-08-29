package com.eastern.util.player;

import com.eastern.util.rotation.Rotation;
import com.eastern.util.rotation.RotationUtils;
import lombok.Getter;
import lombok.Setter;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;


// 本地模拟自由落体/弹跳轨迹（纯客户端，不碰服务端），算落点、预测能不能落地用
@Getter
@Setter
public class FallingPlayerSIM {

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

    public FallingPlayerSIM(PlayerEntity player) {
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
        // 一 tick 的物理推演：先吃移动输入加速，再加重力、接地判定和 0.91/0.98 阻尼，跟服务端手感对齐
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
        Vec3d center = new Vec3d(x, y, z);
        Vec3d down = center.add(0, -0.2, 0);

        BlockHitResult result = rayTraceHit(center, down);
        if (result != null && result.getType() == HitResult.Type.BLOCK && result.getSide() == Direction.UP) {
            this.onGround = true;
        } else {
            this.onGround = false;
        }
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
        float w = mc.player != null ? mc.player.getWidth() / 2f : 0.3f;
        for (int i = 0; i < ticks; i++) {
            Vec3d start = new Vec3d(x, y, z);
            calculateForTick();
            Vec3d end = new Vec3d(x, y, z);

            BlockPos raytracedBlock;
            if ((raytracedBlock = rayTrace(start, end)) != null) return raytracedBlock;
            if ((raytracedBlock = rayTrace(start.add(w, 0, w), end.add(w, 0, w))) != null) return raytracedBlock;
            if ((raytracedBlock = rayTrace(start.add(-w, 0, w), end.add(-w, 0, w))) != null) return raytracedBlock;
            if ((raytracedBlock = rayTrace(start.add(w, 0, -w), end.add(w, 0, -w))) != null) return raytracedBlock;
            if ((raytracedBlock = rayTrace(start.add(-w, 0, -w), end.add(-w, 0, -w))) != null) return raytracedBlock;
            if ((raytracedBlock = rayTrace(start.add(w, 0, 0), end.add(w, 0, 0))) != null) return raytracedBlock;
            if ((raytracedBlock = rayTrace(start.add(-w, 0, 0), end.add(-w, 0, 0))) != null) return raytracedBlock;
            if ((raytracedBlock = rayTrace(start.add(0, 0, w), end.add(0, 0, w))) != null) return raytracedBlock;
            if ((raytracedBlock = rayTrace(start.add(0, 0, -w), end.add(0, 0, -w))) != null) return raytracedBlock;
        }
        return null;
    }


    private BlockHitResult rayTraceHit(Vec3d start, Vec3d end) {
        double distance = start.distanceTo(end);
        if (distance < 1.0E-7D) return null;

        Rotation rotation = RotationUtils.getRotationByVector(start, end, false);

        Vec3d direction = end.subtract(start).normalize();
        Vec3d endPos = start.add(direction.multiply(distance));
        return mc.world.raycast(new RaycastContext(
                start, endPos,
                RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE,
                mc.player
        ));
    }


    private BlockPos rayTrace(Vec3d start, Vec3d end) {
        BlockHitResult result = rayTraceHit(start, end);
        if (result != null && result.getType() == HitResult.Type.BLOCK && result.getSide() == Direction.UP) {
            return result.getBlockPos();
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
