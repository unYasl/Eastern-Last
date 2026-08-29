package com.eastern.util;

import com.eastern.Eastern;
import com.eastern.module.impl.render.ClickGui;

// 全局主题色都从这拿，GUI 没初始化好就退回默认紫色
public final class ThemeColorUtil {
    public static final int DEFAULT_THEME_COLOR = 0xFFBB86FC;

    private ThemeColorUtil() {
    }


    public static int getThemeColor() {
        try {
            if (Eastern.instance != null && Eastern.instance.getModuleManager() != null) {
                final ClickGui clickGui = Eastern.instance.getModuleManager().getModule(ClickGui.class);
                if (clickGui != null) {
                    return clickGui.getThemeColor();
                }
            }
        } catch (final Exception ignored) {
        }
        return DEFAULT_THEME_COLOR;
    }
}
