package com.eastern.module.impl.render;

import com.eastern.module.impl.render.motionblur.MotionBlurManager;
import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.module.value.impl.ModeValue;
import com.eastern.module.value.impl.NumberValue;

/**
 * 动态模糊（移植自 PVPUtils DynamicMotionBlur）
 *
 * - Velocity：运动速度向量模糊（默认，效果最好）
 * - Frame Blending / Hybrid：历史帧加权混合
 * - Accum Max / Accum Mix：累积残影
 */
public class MotionBlur extends Module {
    public final NumberValue strength = new NumberValue("Strength", 1.0f, 0.0f, 3.0f, 0.1f);
    public final BoolValue refreshRateScaling = new BoolValue("Refresh Rate Scaling", true);
    public final ModeValue algorithm = new ModeValue("Algorithm", "Velocity", "Velocity", "Frame Blending", "Hybrid", "Accum Max", "Accum Mix");

    public MotionBlur() {
        super("MotionBlur", Category.Render);
    }

    @Override
    public void onDisable() {
        MotionBlurManager.invalidate();
    }
}
