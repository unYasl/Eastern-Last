package com.eastern.module.impl.move;

import com.eastern.event.base.annotation.EventTarget;
import com.eastern.event.impl.MotionEvent;
import com.eastern.mixin.accessor.LivingEntityAccessor;
import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.module.value.impl.NumberValue;

public class NoJumpDelay extends Module {
    public final NumberValue delay = new NumberValue("Delay", 0, 0, 10, 1);

    public NoJumpDelay() {
        super("NoJumpDelay", Category.Move);
    }

    @EventTarget
    public void onMotion(MotionEvent event) {
        if (mc.player == null) return;
        if (!event.isPre()) return;

        int target = delay.getValue().intValue();
        LivingEntityAccessor accessor = (LivingEntityAccessor) mc.player;
        if (accessor.getJumpingCooldown() > target) {
            accessor.setJumpingCooldown(target);
        }
    }
}
