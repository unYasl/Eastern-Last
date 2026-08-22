package com.eastern.module.value.impl;

import com.eastern.module.value.Value;
import lombok.Getter;

import java.awt.*;
import java.util.function.Supplier;

@Getter
public final class ColorValue extends Value {
    private float hue = 0.0F;
    private float saturation = 1.0F;
    private float brightness = 1.0F;
    /** alpha 通道（Nitro ColorValue 同构；默认 255，旧配置/无 alpha 输入行为不变） */
    private float alpha = 1.0F;

    public ColorValue(String name, Color color, Supplier<Boolean> visible) {
        super(name, visible);
        this.setValue(color);
    }

    public ColorValue(String name, Color color) {
        this(name, color, () -> true);
    }

    public Color getValue() {
        return new Color((Color.HSBtoRGB(this.hue, this.saturation, this.brightness) & 0x00FFFFFF)
                | ((int) (this.alpha * 255f) << 24), true);
    }

    public void setValue(Color color) {
        var hsb = Color.RGBtoHSB(color.getRed(), color.getGreen(), color.getBlue(), null);
        this.hue = hsb[0];
        this.saturation = hsb[1];
        this.brightness = hsb[2];
        this.alpha = color.getAlpha() / 255f;
    }

    public void setHSB(float h, float s, float b) {
        this.hue = h;
        this.saturation = s;
        this.brightness = b;
    }

    /** HSB + alpha 四通道设置（Nitro ClickGui 取色器用） */
    public void setHSBA(float h, float s, float b, float a) {
        this.hue = h;
        this.saturation = s;
        this.brightness = b;
        this.alpha = a;
    }
}