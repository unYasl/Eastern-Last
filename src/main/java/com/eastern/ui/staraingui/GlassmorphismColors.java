package com.eastern.ui.staraingui;

import java.awt.Color;


public class GlassmorphismColors {
    public static final Color PRIMARY_NEON_CYAN = StarainColors.getColor(58, 107, 255);

    public static final Color DROPDOWN_SOLID_BACKGROUND = StarainColors.getColor(28, 27, 38);

    public static final Color BACKGROUND_DARK_PURPLE = StarainColors.getColor(10, 10, 18);
    public static final Color BACKGROUND = new Color(0, 0, 0, 50);
    public static final Color MODULE_BACKGROUND = new Color(255, 255, 255, 50);
    public static final Color DROPDOWN_BACKGROUND = new Color(0, 0, 0, 255);

    public static final Color TEXT_PRIMARY = StarainColors.getColor(233, 249, 255);
    public static final Color TEXT_SECONDARY = StarainColors.getColor(233, 249, 255, 185);
    public static final Color TEXT_TERTIARY = StarainColors.getColor(233, 249, 255, 125);

    public static final Color CARD_BG_START = StarainColors.getColor(255, 255, 255, 5);
    public static final Color CARD_BG_END = StarainColors.getColor(29, 28, 40, 80);

    public static final Color BORDER_COLOR = StarainColors.getColor(58, 107, 255, 18);
    public static final Color HIGHLIGHT = StarainColors.getColor(58, 107, 255, 12);
    public static final Color SHADOW_COLOR = StarainColors.getColor(0, 0, 0, 180);

    public static final Color BUTTON_BG = StarainColors.getColor(58, 107, 255, 125);
    public static final Color BUTTON_TEXT = StarainColors.getColor(8, 16, 24);
    public static final Color BUTTON_HOVER_GLOW = StarainColors.getColor(58, 107, 255, 30);

    public static final Color TOGGLE_TRACK_OFF = StarainColors.getColor(255, 255, 255, 10);
    public static final Color TOGGLE_TRACK_ON = PRIMARY_NEON_CYAN;
    public static final Color TOGGLE_TRACK_ON_BLUE = PRIMARY_NEON_CYAN;
    public static final Color TOGGLE_THUMB_BORDER = StarainColors.getColor(0, 0, 0, 50);

    public static final Color SLIDER_TRACK_BG = StarainColors.getColor(0, 0, 0, 140);
    public static final Color SLIDER_FILL_START = PRIMARY_NEON_CYAN;
    public static final Color SLIDER_FILL_END = PRIMARY_NEON_CYAN;
    public static final Color SLIDER_THUMB_BG = StarainColors.getColor(255, 255, 255, 255);

    public static final Color HOVER = new Color(255, 255, 255, 50);

    public static final Color TAB_ACTIVE_UNDERLINE = PRIMARY_NEON_CYAN;

    public static Color accent() {
        return StarainTheme.accent();
    }

    public static Color buttonBg() {
        return StarainColors.withAlpha(StarainTheme.accent(), 125f / 255f);
    }

    public static Color buttonHoverGlow() {
        return StarainColors.withAlpha(StarainTheme.accent(), 30f / 255f);
    }
}
