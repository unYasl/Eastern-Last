package com.eastern.management;

import com.eastern.event.base.annotation.EventPriority;
import com.eastern.event.base.annotation.EventTarget;
import com.eastern.event.impl.*;
import com.eastern.management.movement.MovementCorrection;
import com.eastern.module.impl.combat.Aura;
import com.eastern.util.IMinecraft;
import com.eastern.util.player.MovementUtil;
import com.eastern.util.player.RotationUtil;


// 全局旋转中枢：所有模块的旋转都走这，设目标角度→平滑过渡→再塞回玩家的视角事件
public class RotationManager implements IMinecraft {
    public static float[] currentRotations;
    public static float[] targetRotations;
    public static float[] lastRotations;

    public static MovementCorrection correctMovement;
    private static double rotationSpeed;
    private static boolean enabled;

    public RotationManager() {
        instance.getEventManager().register(this);
    }

    public static void setRotations(float[] rotations, double rotationSpeed, MovementCorrection correctMovement) {
        RotationManager.targetRotations = rotations;
        RotationManager.rotationSpeed = rotationSpeed;
        RotationManager.correctMovement = correctMovement;

        enabled = true;
    }

    public static void resetRotations() {
        if (mc.player == null) return;
        float yaw = mc.player.getYaw();
        float pitch = mc.player.getPitch();



        if (currentRotations != null) {
            yaw = currentRotations[0] + net.minecraft.util.math.MathHelper.wrapDegrees(yaw - currentRotations[0]);
        }
        float[] playerRot = new float[]{yaw, pitch};
        currentRotations = playerRot;
        lastRotations = playerRot;
        targetRotations = playerRot;
        enabled = false;
    }

    @EventTarget
    @EventPriority(999)
    public void onLivingUpdate(LivingUpdateEvent event) {
        if (mc.player == null) return;

        com.eastern.module.impl.world.Scaffold scaffold = instance.getModuleManager()
                .getModule(com.eastern.module.impl.world.Scaffold.class);
        Aura aura = instance.getModuleManager().getModule(Aura.class);

        if (scaffold.isEnabled() && scaffold.getRot() != null) {




            setRotations(new float[]{scaffold.getRot().yaw, scaffold.getRot().pitch}, 180.0,
                    MovementCorrection.Silent);
        } else if (aura.isEnabled() && aura.getTarget() != null && aura.getRotations() != null) {
            setRotations(aura.getRotations(), aura.getCurrentRotationSpeed(), aura.getEffectiveMovementCorrection());
        } else {



            resetRotations();
        }

        lastRotations = currentRotations;




        float[] smoothed = RotationUtil.getSmoothRotation(lastRotations, targetRotations, rotationSpeed + Math.random());
        currentRotations = new float[]{smoothed[0], net.minecraft.util.math.MathHelper.clamp(smoothed[1], -90.0f, 90.0f)};
        mc.gameRenderer.updateCrosshairTarget(1.0f);
    }

    @EventTarget
    @EventPriority(999)
    public void onLook(LookEvent e) {
        if (mc.player == null) return;

        if (canRotation()) {
            e.setRotation(currentRotations);
            e.setLastRotation(lastRotations);
        }
    }

    @EventTarget
    @EventPriority(999)
    public void onStrafe(StrafeEvent e) {
        if (mc.player == null) return;

        if (canRotation() && correctMovement != MovementCorrection.None) {
            e.setYaw(currentRotations[0]);
        }
    }

    @EventTarget
    @EventPriority(999)
    public void onJump(JumpEvent e) {
        if (mc.player == null) return;

        if (canRotation() && correctMovement != MovementCorrection.None) {
            e.setYaw(currentRotations[0]);
        }
    }

    @EventTarget
    @EventPriority(999)
    public void onMotion(MotionEvent e) {
        if (mc.player == null) return;

        if (e.isPre()) {


            if (currentRotations == null || lastRotations == null || targetRotations == null) {
                currentRotations = targetRotations = lastRotations = new float[]{mc.player.getYaw(), mc.player.getPitch()};
            }

            if (canRotation()) {
                e.setYaw(currentRotations[0]);
                e.setPitch(currentRotations[1]);
            } else {





                e.setYaw(currentRotations[0] + net.minecraft.util.math.MathHelper.wrapDegrees(mc.player.getYaw() - currentRotations[0]));
                e.setPitch(mc.player.getPitch());
            }
        }
    }

    @EventTarget
    @EventPriority(999)
    public void onMoveInput(MoveInputEvent e) {
        if (canRotation() && correctMovement == MovementCorrection.Silent) {
            MovementUtil.fixMovement(e, currentRotations[0]);
        }
    }

    @EventTarget
    @EventPriority(999)
    public void onRotation(RenderRotationEvent e) {
        if (mc.player == null) return;

        if (canRotation()) {
            e.setRotation(currentRotations);
            e.setLastRotation(lastRotations);
        }
    }

    private boolean canRotation() {
        return enabled && currentRotations != null && lastRotations != null && targetRotations != null;
    }
}
