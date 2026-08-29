package com.eastern.ui.risegui;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Arrays;


public final class RiseThemes {


    public enum KeyColors {
        RED(new Color(255, 50, 50)),
        ORANGE(new Color(255, 128, 50)),
        YELLOW(new Color(255, 255, 50)),
        LIME(new Color(128, 255, 50)),
        DARK_GREEN(new Color(50, 128, 50)),
        AQUA(new Color(50, 200, 255)),
        DARK_BLUE(new Color(50, 100, 200)),
        PURPLE(new Color(128, 50, 255)),
        PINK(new Color(255, 128, 255)),
        GRAY(new Color(100, 100, 110));

        private final Color color;

        KeyColors(Color color) {
            this.color = color;
        }

        public Color getColor() {
            return color;
        }
    }


    public enum Theme {
        AUBERGINE("Aubergine", new Color(170, 7, 107), new Color(97, 4, 95), KeyColors.PURPLE, KeyColors.RED),
        AQUA("Aqua", new Color(185, 250, 255), new Color(79, 199, 200), KeyColors.AQUA),
        BANANA("Banana", new Color(253, 236, 177), new Color(255, 255, 255), KeyColors.YELLOW),
        BLEND("Blend", new Color(71, 148, 253), new Color(71, 253, 160), KeyColors.AQUA, KeyColors.LIME),
        BLOSSOM("Blossom", new Color(226, 208, 249), new Color(49, 119, 115), KeyColors.PINK, KeyColors.GRAY),
        BUBBLEGUM("Bubblegum", new Color(243, 145, 216), new Color(152, 165, 243), KeyColors.PINK, KeyColors.PURPLE),
        CANDY_CANE("Candy Cane", new Color(255, 0, 0), new Color(255, 255, 255), KeyColors.RED),
        CHERRY("Cherry", new Color(187, 55, 125), new Color(251, 211, 233), KeyColors.RED, KeyColors.PURPLE, KeyColors.PINK),
        CHRISTMAS("Christmas", new Color(255, 64, 64), new Color(255, 255, 255), new Color(64, 255, 64), KeyColors.RED, KeyColors.LIME),
        CORAL("Coral", new Color(244, 168, 150), new Color(52, 133, 151), KeyColors.PINK, KeyColors.ORANGE, KeyColors.DARK_BLUE),
        DIGITAL_HORIZON("Digital Horizon", new Color(95, 195, 228), new Color(229, 93, 135), KeyColors.AQUA, KeyColors.RED, KeyColors.PINK),
        EXPRESS("Express", new Color(173, 83, 137), new Color(60, 16, 83), KeyColors.PURPLE, KeyColors.PINK),
        LIME_WATER("Lime Water", new Color(18, 255, 247), new Color(179, 255, 171), KeyColors.AQUA, KeyColors.LIME),
        LUSH("Lush", new Color(168, 224, 99), new Color(86, 171, 47), KeyColors.LIME, KeyColors.DARK_GREEN),
        HALOGEN("Halogen", new Color(255, 65, 108), new Color(255, 75, 43), KeyColors.RED, KeyColors.ORANGE),
        HYPER("Hyper", new Color(236, 110, 173), new Color(52, 148, 230), KeyColors.PINK, KeyColors.DARK_BLUE, KeyColors.AQUA),
        MAGIC("Magic", new Color(74, 0, 224), new Color(142, 45, 226), KeyColors.DARK_BLUE, KeyColors.PURPLE),
        MAY("May", new Color(238, 79, 238), new Color(253, 219, 245), KeyColors.PINK, KeyColors.PURPLE),
        ORANGE_JUICE("Orange Juice", new Color(252, 74, 26), new Color(247, 183, 51), KeyColors.ORANGE, KeyColors.YELLOW),
        PASTEL("Pastel", new Color(243, 155, 178), new Color(207, 196, 243), KeyColors.PINK),
        PUMPKIN("Pumpkin", new Color(241, 166, 98), new Color(255, 216, 169), new Color(227, 139, 42), KeyColors.ORANGE),
        SATIN("Satin", new Color(215, 60, 67), new Color(140, 23, 39), KeyColors.RED),
        SNOWY_SKY("Snowy Sky", new Color(1, 171, 179), new Color(234, 234, 234), new Color(18, 232, 232), KeyColors.AQUA, KeyColors.GRAY),
        STEEL_FADE("Steel Fade", new Color(66, 134, 244), new Color(55, 59, 68), KeyColors.DARK_BLUE, KeyColors.GRAY),
        SUNDAE("Sundae", new Color(206, 74, 126), new Color(122, 44, 77), KeyColors.PINK, KeyColors.PURPLE, KeyColors.RED),
        SUNKIST("Sunkist", new Color(242, 201, 76), new Color(242, 153, 74), KeyColors.YELLOW, KeyColors.ORANGE),
        WATER("Water", new Color(12, 232, 199), new Color(12, 163, 232), KeyColors.AQUA, KeyColors.DARK_BLUE),
        LEGACY("Legacy", new Color(7393023), new Color(7393023), KeyColors.AQUA, KeyColors.DARK_BLUE),
        WINTER("Winter", Color.WHITE, Color.WHITE, KeyColors.GRAY, KeyColors.GRAY),
        PEONY("Peony", new Color(226, 208, 249), new Color(207, 171, 255), KeyColors.PINK, KeyColors.GRAY),
        SHADOW("Shadow", new Color(97, 131, 255), new Color(206, 212, 255), KeyColors.AQUA),
        WOOD("Wood", new Color(79, 109, 81), new Color(170, 139, 87), new Color(240, 235, 206), KeyColors.DARK_GREEN),
        CREIDA("Creida", new Color(-11644304).brighter().brighter(), new Color(-11644304).darker(), KeyColors.GRAY),
        CREIDA_TWO("Creida Two", new Color(-6632725), new Color(-8406042).darker(), KeyColors.GRAY),
        GOTHIC("Gothic", new Color(31, 30, 30), new Color(196, 190, 190), KeyColors.GRAY),
        SEN("Rue", new Color(234, 118, 176), new Color(31, 30, 30), KeyColors.PINK),
        PURPLE("Purple", new Color(5391249), new Color(5391249).brighter()),
        TEST("Rainbow", null, null, KeyColors.RED),
        NORD("Nord", new Color(143, 188, 187), new Color(163, 190, 140), new Color(236, 239, 244), KeyColors.AQUA, KeyColors.GRAY);

        private final String themeName;
        private final Color first;
        private final Color second;
        private final Color third;
        private final ArrayList<KeyColors> keyColors;
        private final boolean triColor;

        Theme(String themeName, Color first, Color second, KeyColors... keyColors) {
            this(themeName, first, second, first, false, keyColors);
        }

        Theme(String themeName, Color first, Color second, Color third, KeyColors... keyColors) {
            this(themeName, first, second, third, true, keyColors);
        }

        Theme(String themeName, Color first, Color second, Color third, boolean triColor, KeyColors... keyColors) {
            this.themeName = themeName;
            this.first = first;
            this.second = second;
            this.third = third;
            this.triColor = triColor;
            this.keyColors = new ArrayList<>(Arrays.asList(keyColors));
        }

        public Color getFirst() {
            return first;
        }

        public Color getSecond() {
            return second;
        }

        public Color getThird() {
            return third;
        }

        public String getThemeName() {
            return themeName;
        }

        public ArrayList<KeyColors> getKeyColors() {
            return keyColors;
        }

        public boolean isTriColor() {
            return triColor;
        }


        public boolean isDynamic() {
            return this == TEST;
        }


        public Color getAccentColor(double x, double y) {
            if (isDynamic()) {
                return rainbow(x, y);
            }
            if (triColor) {
                double factor = getBlendFactor(x, y);
                return factor <= 0.5
                        ? blend(second, first, factor * 2.0)
                        : blend(third, second, (factor - 0.5) * 2.0);
            }
            return blend(first, second, getBlendFactor(x, y));
        }


        private static Color rainbow(double x, double y) {
            float hue = (float) (((x + y) * 10.0) % 360.0) / 360.0F;
            return new Color(Color.HSBtoRGB(hue, 0.7F, 1.0F));
        }


        private static double getBlendFactor(double x, double y) {
            return Math.sin(System.currentTimeMillis() / 600.0 + x * 0.005 + y * 0.06) * 0.5 + 0.5;
        }
    }


    public static double breatheFactor() {
        return Math.sin(System.currentTimeMillis() / 600.0) * 0.5 + 0.5;
    }


    public static Color blend(Color from, Color to, double factor) {
        factor = Math.max(0.0, Math.min(1.0, factor));
        int r = (int) (from.getRed() + (to.getRed() - from.getRed()) * factor);
        int g = (int) (from.getGreen() + (to.getGreen() - from.getGreen()) * factor);
        int b = (int) (from.getBlue() + (to.getBlue() - from.getBlue()) * factor);
        int a = (int) (from.getAlpha() + (to.getAlpha() - from.getAlpha()) * factor);
        return new Color(r, g, b, a);
    }



    private static Theme currentTheme = Theme.BLEND;

    private RiseThemes() {
    }

    public static Theme getCurrentTheme() {
        return currentTheme;
    }

    public static void setCurrentTheme(Theme theme) {
        if (theme != null) {
            currentTheme = theme;
        }
    }


    public static boolean setThemeByName(String name) {
        for (Theme theme : Theme.values()) {
            if (theme.name().equalsIgnoreCase(name) || theme.getThemeName().equalsIgnoreCase(name)) {
                currentTheme = theme;
                return true;
            }
        }
        return false;
    }


    public static Color getAccent() {
        return currentTheme.getFirst() != null ? currentTheme.getFirst() : currentTheme.getAccentColor(0, 0);
    }
}
