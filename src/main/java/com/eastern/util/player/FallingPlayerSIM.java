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

/**
 * FallingPlayerSIM - 移植自 SSNG 的 FallingPlayer（重命名防止与 Eastern 已有的 FallingPlayer 冲突）
 *
 * 移植说明：
 * - 与 Eastern 已有的 FallingPlayer 区别：
 *   * SSNG 用 BlockHitResult + RayCastUtils.raycast 检测落地（精确）
 *   * Eastern 已有的用 BlockPos.ofFloored + BlockUtil.isPlaceable（简化）
 * - SSNG 的 findCollision 用 9 个角点 rayTrace（更精确）
 * - Eastern 已有的只检测中心点
 * - SSNG 用 eyePos + rayTraceHit 精确判断 onGround
 * - Eastern 已有的用 y - 0.1 简化判断
 *
 * 本类完整移植 SSNG 的精确版本，保留 SSNG 的所有逻辑，不做任何裁剪
 */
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

    /**
     * 每 tick 模拟玩家运动（只模拟空中）
     * 移植自 SSNG FallingPlayer.calculateForTick
     */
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

    /**
     * 更新落地状态（移植自 SSNG updateGroundState）
     * 用 rayTrace 检测脚下 0.2 格是否有方块（精确版）
     */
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

    /**
     * 更新速度（移植自 SSNG updateVelocity）
     */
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

    /**
     * 模拟指定 ticks 数（移植自 SSNG calculate）
     */
    public void calculate(int ticks) {
        for (int i = 0; i < ticks; i++) {
            calculateForTick();
        }
    }

    /**
     * 查找碰撞点（移植自 SSNG findCollision）
     * 用 9 个角点 rayTrace 检测（玩家碰撞箱的 9 个采样点）
     */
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

    /**
     * rayTrace 单点（移植自 SSNG rayTraceHit）
     * 适配 Eastern：用 mc.world.raycast 替代 SSNG 的 RayCastUtils.raycast
     */
    private BlockHitResult rayTraceHit(Vec3d start, Vec3d end) {
        double distance = start.distanceTo(end);
        if (distance < 1.0E-7D) return null;
        // 用 RotationUtils.getRotationByVector 计算 start→end 的旋转
        Rotation rotation = RotationUtils.getRotationByVector(start, end, false);
        // 用原版 raycast 替代 SSNG 的 RayCastUtils.raycast
        Vec3d direction = end.subtract(start).normalize();
        Vec3d endPos = start.add(direction.multiply(distance));
        return mc.world.raycast(new RaycastContext(
                start, endPos,
                RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE,
                mc.player
        ));
    }

    /**
     * 检查 rayTrace 是否命中 BLOCK 且面为 UP（移植自 SSNG rayTrace）
     */
    private BlockPos rayTrace(Vec3d start, Vec3d end) {
        BlockHitResult result = rayTraceHit(start, end);
        if (result != null && result.getType() == HitResult.Type.BLOCK && result.getSide() == Direction.UP) {
            return result.getBlockPos();
        }
        return null;
    }

    /**
     * 获取预测后的 eye 位置（新建对象返回，移植自 SSNG getEyePos）
     */
    public Vec3d getEyePos() {
        return eyePos.add(0);
    }

    /**
     * 获取预测后的玩家位置
     */
    public Vec3d getPos() {
        return new Vec3d(x, y, z);
    }
}
