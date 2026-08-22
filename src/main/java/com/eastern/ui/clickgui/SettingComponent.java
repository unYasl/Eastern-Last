package com.eastern.ui.clickgui;

import com.eastern.module.value.Value;
import io.github.humbleui.skija.Canvas;

public abstract class SettingComponent<T extends Value> {
    protected final T setting;
    protected float x, y, width, height;

    public SettingComponent(T setting) {
        this.setting = setting;
    }

    public abstract void render(Canvas canvas, float x, float y, float w, float h, double mouseX, double mouseY, float parentProgress);

    public abstract boolean mouseClicked(double mouseX, double mouseY, int button);

    public void mouseReleased(double mouseX, double mouseY, int button) {}

    public float getHeight() {
        return height;
    }
}