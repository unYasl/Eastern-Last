package com.eastern.util.render;

import com.eastern.module.impl.render.HUD;
import com.eastern.util.IMinecraft;

import java.awt.Color;


// 全局主题色配置：主色/阴影/彩虹色都从这取
public final class NitroTheme implements IMinecraft {


    public static final int BG_COLOR = 0x78000000;


    public static final int SHADOW_COLOR = 0xA0000000;

    private NitroTheme() {
    }


    public static int getClientColor(int index) {
        HUD hud = instance.getModuleManager().getModule(HUD.class);
        return hud != null ? hud.getColor(index) : ColorUtil.interpolate(0xFF1FA2FF, 0xFFA6FFCB,
                fadeProgress(index * 100L));
    }


    public static float fadeProgress(long offset) {
        double progress = ((System.currentTimeMillis() + offset) % 4000L) / 2000.0;
        if (progress > 1) progress = 1 - progress % 1;
        return (float) progress;
    }


    public static Color rainbow(int speed, int index) {
        int angle = (int) ((System.currentTimeMillis() / speed + index) % 360);
        float hue = angle / 360f;
        return new Color(Color.HSBtoRGB(hue, 0.7f, 1));
    }
}
