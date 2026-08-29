package com.eastern.module.impl.render;

import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.module.value.impl.ColorValue;
import com.eastern.module.value.impl.ModeValue;
import com.eastern.module.value.impl.NumberValue;
import com.eastern.ui.clickgui.ClickGuiScreen;
import com.eastern.ui.navengui.NavenClickGuiScreen;
import com.eastern.ui.nitrogui.NitroClickGuiScreen;
import com.eastern.ui.oneconfig.OneConfigStyleGuiScreen;
import com.eastern.ui.opalgui.OpalClickGuiScreen;
import com.eastern.ui.staraingui.StarainClickGuiScreen;
import com.eastern.ui.zengui.Eastern2ClickGuiScreen;
import com.eastern.ui.zengui.ZenClickGuiScreen;
import org.lwjgl.glfw.GLFW;

import java.awt.*;

// ClickGui 入口：按选的风格打开对应 GUI 界面，默认绑右 Shift
public final class ClickGui extends Module {


    private final ModeValue guiStyle = new ModeValue("GUI Style", "Nitro", "Eastern", "OneConfig", "Nitro", "Opal", "Naven", "Starain", "Zen");

    private final ColorValue themeColor = new ColorValue("Theme Color", new Color(187, 134, 252));
    private final BoolValue blur = new BoolValue("Blur", true);
    private final NumberValue blurRadius = new NumberValue("Blur Radius", 50, 1, 130, 1);
    private final BoolValue shadow = new BoolValue("Shadow", true);
    private final NumberValue shadowStrength = new NumberValue("Shadow Strength", 50, 0, 100, 1);


    private final NumberValue opalRadius = new NumberValue("Radius", 5, 0, 12, 0.5f, this::isOpalStyle);
    private final NumberValue opalPanelWidth = new NumberValue("Panel Width", 110, 80, 160, 1, this::isOpalStyle);
    private final NumberValue opalBgOpacity = new NumberValue("Background Opacity", 70, 0, 100, 1, this::isOpalStyle);
    private final NumberValue opalHoverIntensity = new NumberValue("Hover Intensity", 10, 0, 100, 1, this::isOpalStyle);
    private final NumberValue opalAccentIntensity = new NumberValue("Accent Intensity", 40, 0, 100, 1, this::isOpalStyle);
    private final BoolValue opalAnimations = new BoolValue("Animations", true, this::isOpalStyle);
    private final NumberValue opalAnimSpeed = new NumberValue("Animation Speed", 1f, 0.25f, 3f, 0.05f,
            () -> isOpalStyle() && opalAnimations.getValue());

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

    public boolean isOpalStyle() {
        return guiStyle.is("Opal");
    }

    public boolean isNavenStyle() {
        return guiStyle.is("Naven");
    }

    public boolean isStarainStyle() {
        return guiStyle.is("Starain");
    }

    public boolean isZenStyle() {
        return guiStyle.is("Zen");
    }

    public boolean isEastern2Style() {
        return guiStyle.is("Eastern2");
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

        if (isOpalStyle()) {
            if (!(mc.currentScreen instanceof OpalClickGuiScreen)) {
                mc.setScreen(new OpalClickGuiScreen());
            }
            return;
        }

        if (isNavenStyle()) {
            if (!(mc.currentScreen instanceof NavenClickGuiScreen)) {
                mc.setScreen(new NavenClickGuiScreen());
            }
            return;
        }

        if (isStarainStyle()) {
            if (!(mc.currentScreen instanceof StarainClickGuiScreen)) {
                mc.setScreen(new StarainClickGuiScreen());
            }
            return;
        }

        if (isZenStyle()) {
            if (!(mc.currentScreen instanceof ZenClickGuiScreen)) {
                mc.setScreen(new ZenClickGuiScreen());
            }
            return;
        }

        if (isEastern2Style()) {
            if (!(mc.currentScreen instanceof Eastern2ClickGuiScreen)) {
                mc.setScreen(new Eastern2ClickGuiScreen());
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


    public int getShadowStrength() {
        return shadowStrength.getValue().intValue();
    }



    public float getOpalRadius() {
        return opalRadius.getValue();
    }

    public float getOpalPanelWidth() {
        return opalPanelWidth.getValue();
    }

    public float getOpalBgOpacity() {
        return opalBgOpacity.getValue();
    }

    public float getOpalHoverIntensity() {
        return opalHoverIntensity.getValue();
    }

    public float getOpalAccentIntensity() {
        return opalAccentIntensity.getValue();
    }

    public boolean isOpalAnimations() {
        return opalAnimations.getValue();
    }

    public float getOpalAnimSpeed() {
        return opalAnimSpeed.getValue();
    }

    public String getLayoutData() {
        return layoutData;
    }

    public void setLayoutData(String data) {
        this.layoutData = data;
    }
}
