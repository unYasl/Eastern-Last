package com.eastern.ui.opalgui;

import com.eastern.Eastern;
import com.eastern.module.impl.render.ClickGui;


// Opal 的尺寸、颜色、动画参数统一从这拿，实际值来自 ClickGui 模块的设置
public final class OpalTheme {


    public static final int HEADER_BG = 0xff0f0f0f;
    public static final int ROW_BG = 0xff1e1e2d;


    public static final int TEXT = 0xffffffff;
    public static final int TEXT_MUTED = 0xff9a9a9a;


    public static final float PANEL_SPACING = 10f;
    public static final float PANEL_TOP = 25f;
    public static final float ROW_HEIGHT = 20f;


    public static final float FONT_HEADER = 9f;
    public static final float FONT_ROW = 8f;
    public static final float FONT_BIND = 7f;
    public static final float ICON_HEADER = 10f;
    public static final float ICON_EXPAND = 12f;

    private OpalTheme() {
    }

    private static ClickGui gui() {
        return Eastern.instance != null && Eastern.instance.getModuleManager() != null
                ? (ClickGui) Eastern.instance.getModuleManager().getModule(ClickGui.class)
                : null;
    }


    public static float radius() {
        ClickGui g = gui();
        return g != null ? g.getOpalRadius() : 5.0f;
    }

    public static float panelWidth() {
        ClickGui g = gui();
        return g != null ? g.getOpalPanelWidth() : 110.0f;
    }

    public static float rowBgOpacity() {
        ClickGui g = gui();
        return g != null ? g.getOpalBgOpacity() / 100.0f : 0.7f;
    }

    public static float headerBgOpacity() {
        ClickGui g = gui();
        return g != null ? Math.min(1.0f, g.getOpalBgOpacity() / 100.0f + 0.15f) : 0.85f;
    }

    public static float hoverOpacity() {
        ClickGui g = gui();
        return g != null ? g.getOpalHoverIntensity() / 100.0f : 0.10f;
    }

    public static float toggleTint() {
        ClickGui g = gui();
        return g != null ? g.getOpalAccentIntensity() / 100.0f : 0.40f;
    }


    public static long animHover() {
        return animations() ? (long) (150 / animSpeed()) : 0L;
    }

    public static long animToggle() {
        return animations() ? (long) (150 / animSpeed()) : 0L;
    }

    public static long animExpand() {
        return animations() ? (long) (125 / animSpeed()) : 0L;
    }

    public static long animOpen(int index) {
        return animations() ? (long) ((100 + index * 80L) / animSpeed()) : 0L;
    }

    private static boolean animations() {
        ClickGui g = gui();
        return g == null || g.isOpalAnimations();
    }

    private static float animSpeed() {
        ClickGui g = gui();
        return g != null ? Math.max(0.05f, g.getOpalAnimSpeed()) : 1.0f;
    }


    public static int first() {
        return accent(0);
    }

    public static int second() {
        return accent(1);
    }

    public static int accent(int index) {
        ClickGui g = gui();
        return g != null ? g.getThemeColor() : 0xFFBB86FC;
    }
}
