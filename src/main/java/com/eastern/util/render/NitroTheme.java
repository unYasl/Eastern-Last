package com.eastern.util.render;

import com.eastern.module.impl.render.HUD;
import com.eastern.util.IMinecraft;

import java.awt.Color;

/**
 * Nitro 主题系统移植（Nitro utlis/client/Theme.java 1:1）。
 * <p>
 * Nitro 原版通过 HUD 模块的 BEGIN_COLOR/END_COLOR 双色驱动全局渐变：
 * getClientColor(index) = fadeBetween(BEGIN, END, index * 100L) —— 4000ms 往返循环，
 * 每个索引偏移 100ms 形成流动彩虹效果。
 * <p>
 * Eastern 落地：颜色源委托 HUD 模块（Fade 模式 = Nitro fadeBetween 语义，
 * 默认色已对齐 Nitro 规格 BEGIN(31,162,255) → END(166,255,203)），
 * 并保留 Rainbow/Double/Custom 扩展模式。
 */
public final class NitroTheme implements IMinecraft {

    /** Nitro Theme.BG_COLOR = new Color(0, 0, 0, 120) */
    public static final int BG_COLOR = 0x78000000;

    /** Nitro Theme.SHADOW_COLOR = new Color(0, 0, 0, 160) */
    public static final int SHADOW_COLOR = 0xA0000000;

    private NitroTheme() {
    }

    /**
     * Nitro Theme.getClientColor(index)：主题流动色。
     * Nitro: fadeBetween(BEGIN, END, index * 100L)；Eastern: HUD.getColor(index)（Fade 模式等价）
     */
    public static int getClientColor(int index) {
        HUD hud = instance.getModuleManager().getModule(HUD.class);
        return hud != null ? hud.getColor(index) : ColorUtil.interpolate(0xFF1FA2FF, 0xFFA6FFCB,
                fadeProgress(index * 100L));
    }

    /** Nitro ColorUtil.fadeBetween(start, end, offset)：((now + offset) % 4000) / 2000 → >1 折返的往返渐变进度 */
    public static float fadeProgress(long offset) {
        double progress = ((System.currentTimeMillis() + offset) % 4000L) / 2000.0;
        if (progress > 1) progress = 1 - progress % 1;
        return (float) progress;
    }

    /** Nitro Theme.rainbow(speed, index)：HSB 彩虹（饱和度 0.7） */
    public static Color rainbow(int speed, int index) {
        int angle = (int) ((System.currentTimeMillis() / speed + index) % 360);
        float hue = angle / 360f;
        return new Color(Color.HSBtoRGB(hue, 0.7f, 1));
    }
}
