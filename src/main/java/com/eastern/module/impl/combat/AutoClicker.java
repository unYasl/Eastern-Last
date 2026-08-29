package com.eastern.module.impl.combat;

import com.eastern.event.base.annotation.EventTarget;
import com.eastern.event.impl.TickEvent;
import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.module.value.impl.ModeValue;
import com.eastern.module.value.impl.NumberValue;
import com.eastern.util.misc.MathUtil;
import com.eastern.util.misc.TimerUtil;
import com.eastern.mixin.accessor.MinecraftClientAccessor;

// AC，间隔在 min~max 随机，jitter 抖视角防检测
public class AutoClicker extends Module {
    private final ModeValue button = new ModeValue("Button", "Left", "Left", "Right", "Both");
    private final NumberValue leftMinCps = new NumberValue("Left Min CPS", 8, 1, 20, 1, () -> isLeftEnabled());
    private final NumberValue leftMaxCps = new NumberValue("Left Max CPS", 12, 1, 20, 1, () -> isLeftEnabled());
    private final BoolValue leftJitter = new BoolValue("Left Jitter", false, () -> isLeftEnabled());
    private final NumberValue rightMinCps = new NumberValue("Right Min CPS", 8, 1, 20, 1, () -> isRightEnabled());
    private final NumberValue rightMaxCps = new NumberValue("Right Max CPS", 12, 1, 20, 1, () -> isRightEnabled());
    private final BoolValue rightJitter = new BoolValue("Right Jitter", false, () -> isRightEnabled());

    private final TimerUtil leftTimer = new TimerUtil();
    private final TimerUtil rightTimer = new TimerUtil();

    public AutoClicker() {
        super("AutoClicker", Category.Combat);
    }

    @EventTarget
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.currentScreen != null) return;

        setSuffix(button.getValue());

        if (isLeftEnabled() && mc.options.attackKey.isPressed()) {
            if (leftTimer.hasTimeElapsed(1000L / getCps(leftMinCps, leftMaxCps))) {
                ((MinecraftClientAccessor) mc).invokeDoAttack();
                if (leftJitter.getValue()) applyJitter();
                leftTimer.reset();
            }
        }

        if (isRightEnabled() && mc.options.useKey.isPressed()) {
            if (rightTimer.hasTimeElapsed(1000L / getCps(rightMinCps, rightMaxCps))) {
                ((MinecraftClientAccessor) mc).invokeDoItemUse();
                if (rightJitter.getValue()) applyJitter();
                rightTimer.reset();
            }
        }
    }

    private boolean isLeftEnabled() {
        return button.is("Left") || button.is("Both");
    }

    private boolean isRightEnabled() {
        return button.is("Right") || button.is("Both");
    }

    private long getCps(NumberValue min, NumberValue max) {
        return MathUtil.getRandomInRange(min.getValue().longValue(), max.getValue().longValue());
    }

    private void applyJitter() {
        if (mc.player == null) return;

        float yaw = mc.player.getYaw();
        float pitch = mc.player.getPitch();
        float yawJitter = (float) ((Math.random() - 0.5) * 0.5);
        float pitchJitter = (float) ((Math.random() - 0.5) * 0.5);

        mc.player.setYaw(yaw + yawJitter);
        mc.player.setPitch(Math.max(-90, Math.min(90, pitch + pitchJitter)));
    }
}
