package com.eastern.module.impl.render;

import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.module.value.impl.ColorValue;
import com.eastern.module.value.impl.ModeValue;
import com.eastern.module.value.impl.NumberValue;
import com.eastern.ui.clickgui.ClickGuiScreen;
import com.eastern.ui.nitrogui.NitroClickGuiScreen;
import com.eastern.ui.oneconfig.OneConfigStyleGuiScreen;
import org.lwjgl.glfw.GLFW;

import java.awt.*;

public final class ClickGui extends Module {

    /** GUI 风格：Eastern = 原生 ClickGUI，OneConfig = OneConfig 风格 UI，Nitro = Nitro Dropdown（源码 1:1 移植） */
    private final ModeValue guiStyle = new ModeValue("GUI Style", "Nitro", "Eastern", "OneConfig", "Nitro");
    /** 自定义主题色（单色 accent） */
    private final ColorValue themeColor = new ColorValue("Theme Color", new Color(187, 134, 252));
    private final BoolValue blur = new BoolValue("Blur", true);
    private final NumberValue blurRadius = new NumberValue("Blur Radius", 50, 1, 130, 1);
    private final BoolValue shadow = new BoolValue("Shadow", true);
    private final NumberValue shadowStrength = new NumberValue("Shadow Strength", 50, 0, 100, 1);

    private String layoutData = "";

    public ClickGui() {
        super("ClickGui", Category.Render);
        setKey(GLFW.GLFW_KEY_RIGHT_SHIFT);
    }

    public boolean isOneConfigStyle() {
        return guiStyle.is("OneConfig");
    }

    public boolean isNitroStyle() {
        return guiStyle.is("Nitro");
    }

    @Override
    public void onEnable() {
        if (isOneConfigStyle()) {
            if (!(mc.currentScreen instanceof OneConfigStyleGuiScreen)) {
                mc.setScreen(new OneConfigStyleGuiScreen());
            }
            return;
        }

        if (isNitroStyle()) {
            if (!(mc.currentScreen instanceof NitroClickGuiScreen)) {
                mc.setScreen(new NitroClickGuiScreen());
            }
            return;
        }

        if (!(mc.currentScreen instanceof ClickGuiScreen)) {
            mc.setScreen(new ClickGuiScreen());
        }
    }

    public int getThemeColor() {
        return themeColor.getValue().getRGB();
    }

    public boolean isBlurEnabled() {
        return blur.getValue();
    }

    public int getBlurRadius() {
        return blurRadius.getValue().intValue();
    }

    public boolean isShadowEnabled() {
        return shadow.getValue();
    }

    /** 窗口投影强度 0~100：映射浓度（alpha）与扩散（sigma），50 = OneConfig 原版规格 */
    public int getShadowStrength() {
        return shadowStrength.getValue().intValue();
    }

    public String getLayoutData() {
        return layoutData;
    }

    public void setLayoutData(String data) {
        this.layoutData = data;
    }
}
