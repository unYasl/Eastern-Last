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

// 基于玩家视角的射线检测：准星对准了方块/实体，指定角度能不能打中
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


    public EntityHitResult rayCastEntities(float[] rotation, double range, boolean throughWall) {
        if (mc.player == null) return null;
        return rayCastEntities(rotation, mc.player.getEyePos(), range, throughWall);
    }


    public EntityHitResult rayCastEntities(float[] rotation, Vec3d eye, double range, boolean throughWall) {
        if (mc.player == null || mc.world == null || rotation == null || eye == null) return null;

        Vec3d lookVec = RotationUtil.getVectorForRotation(rotation[0], rotation[1]);
        Vec3d end = eye.add(lookVec.multiply(range));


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


        Box searchBox = new Box(eye, eye)
                .stretch(lookVec.multiply(range))
                .expand(1.0);



        return ProjectileUtil.raycast(
                mc.player, eye, end, searchBox,
                entity -> !entity.isSpectator() && entity.isAlive() && entity.canHit(),
                range * range
        );
    }
}
