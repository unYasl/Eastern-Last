package com.eastern.module.impl.hud;

import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.module.value.impl.NumberValue;
import io.github.humbleui.skija.Canvas;

import java.util.function.Supplier;

public abstract class HUDModule extends Module {
    private float xRatio;
    private float yRatio;
    private float scale = 1.0f;

    /**
     * 基类通用设置（Shadow/Blur）显示开关。
     * Nitro 样式模块覆写为非 Nitro 时才显示（Nitro 设置项体系完全独立，1:1 Nitro）。
     */
    protected Supplier<Boolean> baseSettingsVisible = () -> true;

    public final BoolValue shadowEnabled = new BoolValue("Shadow", true, () -> baseSettingsVisible.get());
    public final NumberValue shadowRadius = new NumberValue("Shadow Radius", 6F, 0F, 20F, 1F, () -> baseSettingsVisible.get());
    public final BoolValue blurEnabled = new BoolValue("Blur", true, () -> baseSettingsVisible.get());
    public final NumberValue blurRadius = new NumberValue("Blur Radius", 14F, 0F, 40F, 1F, () -> baseSettingsVisible.get());

    public HUDModule(String name, String description, float defaultXRatio, float defaultYRatio) {
        super(name, Category.HUD);
        this.xRatio = defaultXRatio;
        this.yRatio = defaultYRatio;
    }

    public float getX(float screenW) {
        return xRatio * screenW;
    }

    public float getY(float screenH) {
        return yRatio * screenH;
    }

    public float getXRatio() {
        return xRatio;
    }

    public float getYRatio() {
        return yRatio;
    }

    public float getScale() {
        return scale;
    }

    public void setPositionRatio(float xRatio, float yRatio) {
        this.xRatio = Math.max(0f, Math.min(1f, xRatio));
        this.yRatio = Math.max(0f, Math.min(1f, yRatio));
    }

    public void setPositionInScreen(float anchorX, float anchorY, float screenW, float screenH) {
        this.xRatio = screenW > 0 ? anchorX / screenW : this.xRatio;
        this.yRatio = screenH > 0 ? anchorY / screenH : this.yRatio;
    }

    public void setScale(float scale) {
        this.scale = Math.max(0.3f, Math.min(3.0f, scale));
    }

    public boolean isShadowEnabled() {
        return shadowEnabled.getValue() && shadowRadius.getValue() > 0.05f;
    }

    public float getShadowRadius() {
        return shadowRadius.getValue();
    }

    public boolean isBlurEnabled() {
        return blurEnabled.getValue() && blurRadius.getValue() > 0.05f;
    }

    public float getBlurRadius() {
        return blurRadius.getValue();
    }

    public abstract float getHudWidth();

    public abstract float getHudHeight();

    public boolean renderDesignerPreview(Canvas canvas, float slotX, float slotY, float slotW, float slotH, float alpha) {
        return false;
    }

    public float getDesignerLeft(float screenW) {
        return getX(screenW);
    }

    public float getDesignerTop(float screenH) {
        return getY(screenH) - getHudHeight();
    }
}