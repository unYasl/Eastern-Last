package com.eastern.util.player;

import com.eastern.util.IMinecraft;
import lombok.experimental.UtilityClass;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

@UtilityClass
public class RayCastUtil implements IMinecraft {

    public boolean overBlock(BlockPos pos, Direction side, boolean strict) {
        if (mc.player == null || mc.world == null || mc.crosshairTarget == null) return false;
        if (!(mc.crosshairTarget instanceof BlockHitResult hit)) return false;
        if (!hit.getBlockPos().equals(pos)) return false;
        return !strict || hit.getSide() == side;
    }

    public boolean overEntity(Entity target) {
        if (mc.player == null || mc.world == null || mc.crosshairTarget == null) return false;
        if (!(mc.crosshairTarget instanceof EntityHitResult hit)) return false;
        return hit.getEntity().equals(target);
    }

    /**
     * 用传入的 rotation 做真正的 raycast 验证（参考 Zen RayTraceUtil.canRayTrace）
     * 重要：Silent Rotation 模式下 mc.crosshairTarget 不等于实际旋转，必须用此方法验证
     */
    public boolean canRayTrace(float[] rotation, BlockPos pos, Direction facing, boolean strict) {
        if (mc.player == null || mc.world == null || rotation == null || rotation.length < 2) return false;
        Vec3d eyePos = mc.player.getEyePos();
        Vec3d lookVec = RotationUtil.getVectorForRotation(rotation[0], rotation[1]);
        Vec3d endPos = eyePos.add(lookVec.multiply(5.0));
        BlockHitResult result = mc.world.raycast(new RaycastContext(
                eyePos, endPos,
                RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE,
                mc.player
        ));
        if (result.getType() != HitResult.Type.BLOCK) return false;
        if (!result.getBlockPos().equals(pos)) return false;
        return !strict || result.getSide() == facing;
    }

    /**
     * 移植自 Southside RayCastUtil.rayCast（vanilla EntityRenderer.getMouseOver 复刻）。
     * 用给定旋转做标准实体射线：盒子扩 targetingMargin(0.1)、calculateIntercept、起点盒内特判、
     * 距离取最近——与 vanilla 准星判定完全一致，Grim Hitboxes/Reach 无法区分。
     *
     * @param rotation  旋转（PRE 阶段传 currentRotations = 本 tick 将发送的 R_N）
     * @param range     射线长度
     * @param throughWall true 时忽略方块遮挡（wallRange 用）
     */
    public EntityHitResult rayCastEntities(float[] rotation, double range, boolean throughWall) {
        if (mc.player == null) return null;
        return rayCastEntities(rotation, mc.player.getEyePos(), range, throughWall);
    }

    /**
     * 指定眼位版本：Grim 收到 ATTACK 时用【上一个 flying 包的位置】做眼位
     * （Reach.java InteractionData 记录 player.x/y/z = 攻击包到达时的服务端已知位置），
     * 因此 PRE 阶段攻击前的射线校验必须从 lastSentEye 发射，与 Grim 校验位置一致。
     */
    public EntityHitResult rayCastEntities(float[] rotation, Vec3d eye, double range, boolean throughWall) {
        if (mc.player == null || mc.world == null || rotation == null || eye == null) return null;

        Vec3d lookVec = RotationUtil.getVectorForRotation(rotation[0], rotation[1]);
        Vec3d end = eye.add(lookVec.multiply(range));

        // 不穿墙时：方块先截断视线（vanilla 行为，d1 边界）
        if (!throughWall) {
            BlockHitResult blockHit = mc.world.raycast(new RaycastContext(
                    eye, end,
                    RaycastContext.ShapeType.COLLIDER,
                    RaycastContext.FluidHandling.NONE,
                    mc.player
            ));
            if (blockHit.getType() == HitResult.Type.BLOCK) {
                end = blockHit.getPos();
            }
        }

        // vanilla 搜索盒：眼位盒沿视线 stretch(range) 再扩 1.0
        Box searchBox = new Box(eye, eye)
                .stretch(lookVec.multiply(range))
                .expand(1.0);

        // ProjectileUtil.raycast = vanilla 实体射线标准实现
        // （内部含 targetingMargin 0.1 扩张 + calculateIntercept + 起点盒内特判 + 最近距离）
        return ProjectileUtil.raycast(
                mc.player, eye, end, searchBox,
                entity -> !entity.isSpectator() && entity.isAlive() && entity.canHit(),
                range * range
        );
    }
}
