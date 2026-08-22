package com.eastern.ui.clickgui.impl;

import com.eastern.module.value.Value;
import com.eastern.ui.clickgui.SettingComponent;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Font;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import org.lwjgl.glfw.GLFW;

public class StringComponent extends SettingComponent<Value> {
    private boolean editing;
    private String text = "";

    public StringComponent(String name) {
        super(new Value(name, () -> true) {
            @Override public String getName() { return name; }
        });
        this.height = 22f;
    }

    @Override
    public void render(Canvas canvas, float x, float y, float w, float h, double mouseX, double mouseY, float parentProgress) {
        this.x = x;
        this.y = y;
        this.width = w;
        this.height = h;

        Font font = SkiaFontManager.getRegular(8.8f);
        if (font == null) return;

        int labelColor = SkiaRenderer.multiplyAlpha(0xFF999999, parentProgress);
        int boxColor = SkiaRenderer.multiplyAlpha(editing ? 0xFF2F2F2F : 0xFF262626, parentProgress);
        int textColor = SkiaRenderer.multiplyAlpha(0xFFEAEAEA, parentProgress);
        int placeholderColor = SkiaRenderer.multiplyAlpha(0xFF888888, parentProgress);

        float labelY = y + 8f;
        SkiaRenderer.drawString(canvas, setting.getName(), x + 6f, labelY, font, labelColor);

        float boxX = x + 6f;
        float boxY = y + 10f;
        float boxW = w - 12f;
        float boxH = 10f;
        SkiaRenderer.drawRRect(canvas, boxX, boxY, boxW, boxH, 3f, boxColor);

        if (text.isEmpty()) {
            SkiaRenderer.drawString(canvas, "Type message...", boxX + 4f, boxY + 7.8f, font, placeholderColor);
        } else {
            String display = trimToWidth(font, text, boxW - 8f);
            if (editing && shouldShowCaret()) display += "|";
            SkiaRenderer.drawString(canvas, display, boxX + 4f, boxY + 7.8f, font, textColor);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return false;
        boolean inside = mouseX >= x + 6f && mouseX <= x + width - 6f
                && mouseY >= y + 10f && mouseY <= y + 20f;
        editing = inside;
        return inside;
    }

    public boolean keyPressed(KeyInput input) {
        if (!editing) return false;
        int key = input.key();
        if (key == GLFW.GLFW_KEY_ESCAPE) { editing = false; return true; }
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) return false;
        if (key == GLFW.GLFW_KEY_BACKSPACE) {
            if (!text.isEmpty()) text = text.substring(0, text.length() - 1);
            return true;
        }
        if (key == GLFW.GLFW_KEY_V && (input.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0) {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client != null && client.keyboard != null) {
                String clipboard = client.keyboard.getClipboard();
                if (clipboard != null && !clipboard.isEmpty()) text += clipboard;
            }
            return true;
        }
        return false;
    }

    public boolean charTyped(CharInput input) {
        if (!editing) return false;
        int codepoint = input.codepoint();
        if (codepoint == 0 || !input.isValidChar()) return false;
        if (codepoint >= Character.MIN_SURROGATE && codepoint <= Character.MAX_SURROGATE) return false;
        text += Character.toString(codepoint);
        return true;
    }

    public String getText() { return text; }
    public void setText(String v) { text = v != null ? v : ""; }

    private boolean shouldShowCaret() { return (System.currentTimeMillis() / 450L) % 2L == 0L; }

    private String trimToWidth(Font font, String source, float maxWidth) {
        if (font.measureTextWidth(source) <= maxWidth) return source;
        int index = source.length();
        while (index > 0) {
            index = source.offsetByCodePoints(0, source.codePointCount(0, index) - 1);
            String candidate = "..." + source.substring(index);
            if (font.measureTextWidth(candidate) <= maxWidth) return candidate;
        }
        return "...";
    }
}