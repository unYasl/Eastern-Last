package com.eastern.ui.staraingui;

import com.eastern.util.ThemeColorUtil;

import java.awt.Color;


// 主题色统一从这拿，整个 Starain GUI 只认这一个 accent
public final class StarainTheme {

    private StarainTheme() {
    }

    public static Color accent() {
        return new Color(ThemeColorUtil.getThemeColor(), true);
    }
}
