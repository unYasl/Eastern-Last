package com.eastern.module.impl.render;

import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.module.value.impl.NumberValue;

/**
 * 运动相机（移植自 PVPUtils MotionCamera）
 *
 * 第三人称视角下相机不直接跟随玩家，而是平滑追逐玩家位置，
 * 移动时有"甩镜头"的惯性跟拍效果；切回第一人称时相机距离平滑回收。
 */
public class MotionCamera extends Module {

    public final NumberValue followSpeed = new NumberValue("Follow Speed", 0.12f, 0.0f, 1.0f, 0.01f);
    public final NumberValue distance = new NumberValue("Camera Distance", 4.0f, 1.0f, 8.0f, 0.1f);

    public MotionCamera() {
        super("MotionCamera", Category.Render);
    }
}
