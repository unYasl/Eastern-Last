package com.eastern.ui.nitrogui;

import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Font;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

import java.awt.Color;

/**
 * Nitro ui/api/textbox/TextBox.java 1:1（LEFT 对齐模式，StringValueComponent 用）。
 * <p>
 * Nitro drawString 的 y = cap-top 语义 → SkiaRenderer.drawString 前 + capHeight。
 * 光标 "|" 闪烁：sin(now/150) 呼吸；文字超宽拒绝输入；ctrl+v/backspace/左右方向键/ctrl+delete 支持。
 */
public class NitroTextBox {

    public String text = "";
    public float posX, posY;
    public boolean selected;
    public int cursor;
    public double animatedCursorPosition;
    public Font font;
    public Color color;
    private double lastTime;
    private String emptyText = "";
    public float width;
    private float textHeight;

    public NitroTextBox(String emptyText, float width) {
        this.emptyText = emptyText;
        this.width = width;
    }

    private boolean isEmpty() {
        return this.text.isEmpty() || this.text.equals(" ");
    }

    private float halfHeight() {
        return font != null ? (float) font.getMetrics().getHeight() / 2f : 0f;
    }

    /** Nitro draw()（TextAlign.LEFT：posX = position.x） */
    public void draw(io.github.humbleui.skija.Canvas canvas) {
        if (font == null) return;
        cursor = Math.min(Math.max(cursor, 0), this.text.length());
        textHeight = (float) font.getMetrics().getHeight();

        final double time = System.currentTimeMillis();
        double difference = Math.abs(time - lastTime);
        lastTime = time;
        difference = Math.min(difference, 500);

        posX = posX;   // LEFT: posX = position.x（调用方 setPosition）

        float capH = font.getMetrics().getCapHeight();
        float baseline = (float) posY + capH;

        /* Renders Text */
        if (this.isEmpty()) {
            Color c = new Color(color.getRed(), color.getGreen(), color.getBlue(),
                    (int) (color.getAlpha() * (this.selected ? 0.3F : 0.2F)));
            SkiaRenderer.drawString(canvas, emptyText, (float) posX, baseline, font, c.getRGB());
        } else {
            SkiaRenderer.drawString(canvas, this.text, (float) posX, baseline, font, color.getRGB());
        }

        /* Renders cursor */
        cursor = Math.min(Math.max(cursor, 0), this.text.length());

        StringBuilder textBeforeCursor = new StringBuilder();
        for (int i = 0; i < this.cursor; i++) {
            textBeforeCursor.append(this.text.charAt(i));
        }

        float cursorOffset = SkiaRenderer.getStringWidth(textBeforeCursor.toString(), font);

        /* Allows for cursor animations */
        final int speed = 20;
        for (int i = 0; i < difference; ++i) {
            animatedCursorPosition = (animatedCursorPosition * (speed - 1) + (cursorOffset - 2)) / speed;
        }

        /* Renders cursor */
        if (this.selected) {
            int alpha = (int) ((((Math.sin(System.currentTimeMillis() / 150D) + 1) / 2) * 255));
            int c = (color.getAlpha() == 0 ? 0 : alpha) << 24 | (color.getRGB() & 0x00FFFFFF);
            SkiaRenderer.drawString(canvas, "|", (float) (posX + animatedCursorPosition + 1), baseline, font, c);
        }
    }

    public void click(int mouseX, int mouseY, int mouseButton) {
        this.selected = mouseButton == 0
                && isHovering((float) posX, (float) posY, width, textHeight, mouseX, mouseY);
    }

    private static boolean isHovering(float x, float y, float w, float h, int mouseX, int mouseY) {
        return mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
    }

    public void keyTyped(char typedChar, int keyCode) {
        if (!this.selected) {
            return;
        }

        final String character = String.valueOf(typedChar);

        cursor = Math.min(Math.max(cursor, 0), this.text.length());

        if (InputUtil.isKeyPressed(MinecraftClient.getInstance().getWindow(), GLFW.GLFW_KEY_LEFT_CONTROL)
                && keyCode == GLFW.GLFW_KEY_V) {
            final String clipboard = MinecraftClient.getInstance().keyboard.getClipboard();
            this.addText(clipboard, cursor);
            cursor += clipboard.length();
        } else if ("abcdefghijklmnopqrstuvwxyz1234567890!@#$%^&*()-_+=[{]};:.>,</?| ".contains(character.toLowerCase())) {
            this.addText(character, cursor);
            cursor++;
        } else if (keyCode == GLFW.GLFW_KEY_DELETE && !this.text.isEmpty()) {
            this.removeText(cursor);
        } else if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !this.text.isEmpty()) {
            this.removeText(cursor);
            cursor--;

            if (InputUtil.isKeyPressed(MinecraftClient.getInstance().getWindow(), GLFW.GLFW_KEY_LEFT_CONTROL)) {
                while (!this.text.isEmpty() && 0 < cursor) {
                    this.removeText(cursor);
                    cursor--;
                }
            }
        } else if (keyCode == GLFW.GLFW_KEY_RIGHT) {
            cursor++;

            if (InputUtil.isKeyPressed(MinecraftClient.getInstance().getWindow(), GLFW.GLFW_KEY_DELETE)) {
                while (this.text.length() > cursor) {
                    cursor++;
                }
            }
        } else if (keyCode == GLFW.GLFW_KEY_LEFT) {
            cursor--;

            if (InputUtil.isKeyPressed(MinecraftClient.getInstance().getWindow(), GLFW.GLFW_KEY_LEFT_CONTROL)) {
                while (0 < cursor) {
                    cursor--;
                }
            }
        }

        cursor = Math.min(Math.max(cursor, 0), this.text.length());
    }

    private void addText(final String text, final int position) {
        if (font != null && SkiaRenderer.getStringWidth(this.text + text, font) <= width) {
            final StringBuilder newText = new StringBuilder();

            boolean append = false;
            for (int i = 0; i < this.text.length(); i++) {
                final String character = String.valueOf(this.text.charAt(i));

                if (i == position) {
                    append = true;
                    newText.append(text);
                }

                newText.append(character);
            }

            if (!append) {
                newText.append(text);
            }

            this.text = newText.toString();
        }
    }

    private void removeText(final int position) {
        final StringBuilder newText = new StringBuilder();
        for (int i = 0; i < this.text.length(); ++i) {
            final String character = String.valueOf(this.text.charAt(i));

            if (i != position - 1) {
                newText.append(character);
            }
        }

        this.text = newText.toString();
    }
}
