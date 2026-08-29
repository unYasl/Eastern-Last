package com.eastern.ui.font;

import com.eastern.Eastern;
import com.eastern.util.IMinecraft;

import java.awt.*;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// 字体从这里取：按 字体名+字号+缩放 缓存 TrueTypeFont，没加载过的先 load
public final class FontManager implements IMinecraft {
    private final Map<String, TrueTypeFont> fontCache = new ConcurrentHashMap<>();
    private final Map<String, Font> rawCache = new ConcurrentHashMap<>();
    private final List<Font> systemFonts = new ArrayList<>();
    private String visualFont = "MiSans";

    public FontManager() {
        Collections.addAll(systemFonts, GraphicsEnvironment.getLocalGraphicsEnvironment().getAllFonts());
    }

    public String getVisualFont() {
        return visualFont;
    }

    public void setVisualFont(String visualFont) {
        this.visualFont = visualFont;
    }

    public TrueTypeFont getFont(int size) {
        return get("MiSans-Medium.ttf", size);
    }

    public TrueTypeFont getVisualFont(int size) {
        return switch (visualFont) {
            case "Verdana" -> get("verdana.ttf", size);
            case "Tahoma" -> get("Tahoma.ttf", size);
            default -> get("MiSans-Medium.ttf", size);
        };
    }

    public TrueTypeFont getTahomaFont(int fontSize) {
        return get("Tahoma.ttf", fontSize);
    }

    public TrueTypeFont getBoldFont(int size) {
        return get("MiSans-Semibold.ttf", size);
    }

    public TrueTypeFont getVisualBoldFont(int size) {
        return switch (visualFont) {
            case "Verdana" -> get("verdanabold.ttf", size);
            case "Tahoma" -> get("Tahoma.ttf", size);
            default -> get("MiSans-Semibold.ttf", size);
        };
    }

    public TrueTypeFont getVerdanaFont(int size) {
        return get("verdana.ttf", size);
    }

    public TrueTypeFont getVerdanaBoldFont(int size) {
        return get("verdanabold.ttf", size);
    }

    private TrueTypeFont get(String name, int size) {
        float scale = mc.getWindow().getScaleFactor();
        return fontCache.computeIfAbsent(name + "#" + size + "@" + scale, k -> {
            float actual = size * scale * 0.5f;
            List<Font> fallbacks = new ArrayList<>();
            fallbacks.add(new Font("Microsoft YaHei", Font.PLAIN, (int) actual));
            for (Font f : systemFonts) {
                if (!"Microsoft YaHei".equalsIgnoreCase(f.getName())) {
                    fallbacks.add(f.deriveFont(Font.PLAIN, actual));
                }
            }

            return new TrueTypeFont(rawCache.computeIfAbsent(name, this::loadRaw).deriveFont(actual), fallbacks, scale);
        });
    }

    private Font loadRaw(String name) {
        try (InputStream s = FontManager.class.getResourceAsStream("/assets/eastern/fonts/" + name)) {
            if (s != null) return Font.createFont(Font.TRUETYPE_FONT, s);
            Eastern.logger.warn("Font not found: {}", name);
        } catch (Exception e) {
            Eastern.logger.error("Failed to load font {}", name, e);
        }

        return new Font("Microsoft YaHei", Font.PLAIN, 16);
    }
}