package com.eastern.module.impl.render;

import com.eastern.module.impl.render.motionblur.MotionBlurManager;
import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.module.value.impl.ModeValue;
import com.eastern.module.value.impl.NumberValue;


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
