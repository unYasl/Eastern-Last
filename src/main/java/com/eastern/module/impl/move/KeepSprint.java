package com.eastern.module.impl.move;

import com.eastern.event.base.annotation.EventTarget;
import com.eastern.event.impl.AttackEvent;
import com.eastern.event.impl.MotionEvent;
import com.eastern.event.impl.TickEvent;
import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.module.impl.combat.Aura;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.module.value.impl.NumberValue;

// 攻击后保持冲刺不掉速，1.9+ 打人会取消冲刺，这里绕回去
///没啥卵用，Remix遗留产物
public class KeepSprint extends Module {
    public final BoolValue keepSprint = new BoolValue("Keep Sprint", true);
    public final NumberValue motion = new NumberValue("Motion", 1.0, 0.0, 1.0, 0.1);
    public final BoolValue stopSprint = new BoolValue("Stop On No Input", false);

    private boolean shouldKeepSprint = false;

    public KeepSprint() {
        super("KeepSprint", Category.Move);
    }

    @Override
    public void onDisable() {
        shouldKeepSprint = false;
    }

    @EventTarget
    public void onAttack(AttackEvent event) {
        if (mc.player == null) return;
        if (!keepSprint.getValue()) return;

        Aura aura = instance.getModuleManager().getModule(Aura.class);
        if (aura.isEnabled()) return;

        if (mc.player.isSprinting()) {
            shouldKeepSprint = true;
        }
    }

    @EventTarget
    public void onMotion(MotionEvent event) {
        if (mc.player == null) return;
        if (!event.isPre()) return;
        if (!shouldKeepSprint) return;

        Aura aura = instance.getModuleManager().getModule(Aura.class);
        if (aura.isEnabled()) {
            shouldKeepSprint = false;
            return;
        }

        if (keepSprint.getValue()) {
            float motionFactor = motion.getValue();
            if (motionFactor < 1.0f) {
                mc.player.forwardSpeed *= motionFactor;
                mc.player.sidewaysSpeed *= motionFactor;
            }

            if (stopSprint.getValue() && !mc.options.forwardKey.isPressed()) {
                shouldKeepSprint = false;
                return;
            }

            mc.player.setSprinting(true);
            mc.options.sprintKey.setPressed(true);
        }
    }

    @EventTarget
    public void onTick(TickEvent event) {
        if (mc.player == null) return;

        if (shouldKeepSprint && mc.player.horizontalCollision) {
            shouldKeepSprint = false;
        }

        if (shouldKeepSprint && mc.player.getHungerManager().getFoodLevel() <= 6) {
            shouldKeepSprint = false;
        }
    }
}
