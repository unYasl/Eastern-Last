package com.eastern.util.misc;

import lombok.experimental.UtilityClass;

// 鼠标命中判断：点是否落在矩形区域内
@UtilityClass
public class MouseUtil {

    public boolean isHovered(float mouseX, float mouseY, float x, float y, float width, float height) {
        return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
    }
}
