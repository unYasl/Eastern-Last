package com.eastern.module.impl.render;

import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.module.value.impl.NumberValue;

///运动相机
/// BY YASL
public class MotionCamera extends Module {

    public final NumberValue followSpeed = new NumberValue("Follow Speed", 0.12f, 0.0f, 1.0f, 0.01f);
    public final NumberValue distance = new NumberValue("Camera Distance", 4.0f, 1.0f, 8.0f, 0.1f);

    public MotionCamera() {
        super("MotionCamera", Category.Render);
    }
}
