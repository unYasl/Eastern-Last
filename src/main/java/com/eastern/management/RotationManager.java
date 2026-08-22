package com.eastern.management;

import com.eastern.event.base.annotation.EventPriority;
import com.eastern.event.base.annotation.EventTarget;
import com.eastern.event.impl.*;
import com.eastern.management.movement.MovementCorrection;
import com.eastern.module.impl.combat.Aura;
import com.eastern.util.IMinecraft;
import com.eastern.util.player.MovementUtil;
import com.eastern.util.player.RotationUtil;

/**
 * RotationManager
 * @author DSJ
 */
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
        // Grim AimModulo360：目标丢失瞬间从"平滑累积 yaw"跳回"玩家真实 yaw"，
        // 两者原始差值可能 >320°（lastDelta<30 时 flag）。用同余角消除跳变：
        // 选与 currentRotations 最近邻的代表角，保证 flying 包原始 delta ≤180°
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
            // Scaffold 优先（SSNG 语义：setRotation 即最终旋转，speed=180 单步到位）：
            // Aura 与 Scaffold 同开时 Scaffold 的搭路旋转必须写进 flying 包，否则
            // Grim RotationPlace 看到的旋转是玩家视角 → 射线 miss → flag。
            // （Aura 在 Scaffold 搭路时本就难以维持射线目标，让位无副作用）
            setRotations(new float[]{scaffold.getRot().yaw, scaffold.getRot().pitch}, 180.0,
                    MovementCorrection.Silent);
        } else if (aura.isEnabled() && aura.getTarget() != null && aura.getRotations() != null) {
            setRotations(aura.getRotations(), aura.getCurrentRotationSpeed(), aura.getEffectiveMovementCorrection());
        } else {
            // 无目标/Aura 关闭：完全复位并跟随真实视角。
            // 否则 enabled 保持 true → currentRotations 冻结在旧旋转 → flying 包旋转与
            // 实际移动方向（真实 yaw）脱节 → Grim 预测偏差 → Simulation 持续 flag
            resetRotations();
        }

        lastRotations = currentRotations;
        // 不归一化 yaw：vanilla 客户端 yaw 无限累积（跨 ±180 时 179.9→180.1 平滑过渡）。
        // 若 wrapDegrees 归一化，跨界时包 yaw 跳变 359.8°，Grim 用原始差值算 delta > 320
        // → AimModulo360 flag。Grim 检查前提 yaw∈(-360,360) 本就豁免累积值，平滑内部
        // delta 已 wrapDegrees 保证短方向移动，pitch 只需 clamp。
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
            // 仅 null 时初始化（不可在 enabled=false 时覆盖：
            // resetRotations 已做同余角处理，覆盖会破坏累积域）
            if (currentRotations == null || lastRotations == null || targetRotations == null) {
                currentRotations = targetRotations = lastRotations = new float[]{mc.player.getYaw(), mc.player.getPitch()};
            }

            if (canRotation()) {
                e.setYaw(currentRotations[0]);
                e.setPitch(currentRotations[1]);
            } else {
                // Silent 旋转结束（目标丢失/模块关）→ 回归真实视角的过渡：
                // 服务端上一包 yaw 在累积域（如 710），若直接用 wrapDegrees 域的
                // player.getYaw()（如 -90）→ 原始差 800 > 320 且落回 (-360,360)
                // → Grim AimModulo360 flag（打斗中目标频繁丢失/切换时偶发）。
                // 同余角最近邻：以 currentRotations[0] 为基，原始差恒 ≤ 180。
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
