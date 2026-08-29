package com.eastern.module.value.impl;

import com.eastern.module.value.Value;
import lombok.Getter;

import java.awt.*;
import java.util.function.Supplier;

@Getter
// 颜色值，内部存 HSB 不是 RGB，取的时候才转回 ARGB
public final class ColorValue extends Value {
    private float hue = 0.0F;
    private float saturation = 1.0F;
    private float brightness = 1.0F;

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


    public void setHSBA(float h, float s, float b, float a) {
        this.hue = h;
        this.saturation = s;
        this.brightness = b;
        this.alpha = a;
    }
}