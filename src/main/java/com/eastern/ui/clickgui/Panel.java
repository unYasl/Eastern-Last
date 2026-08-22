package com.eastern.ui.clickgui;

import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.util.IMinecraft;
import com.eastern.util.animation.anime.Animation;
import com.eastern.util.animation.anime.Easings;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.font.Icon;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Font;
import io.github.humbleui.types.Rect;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;

import java.util.ArrayList;
import java.util.List;

public class Panel implements IMinecraft {
    private final Category category;
    private float x;
    private float y;
    private final float width;
    private boolean expanded = true;
    private final List<ModuleButton> buttons = new ArrayList<>();

    private final Animation expandAnimation = new Animation(Easings.EXPO_OUT, 300);
    private final Animation arrowAnimation = new Animation(Easings.EXPO_OUT, 300);

    private boolean dragging;
    private float dragX, dragY;

    private static final float HEADER_HEIGHT = 24f;
    private static final float ITEM_HEIGHT = 16f;

    private Font iconFont;
    private Font textFont;
    private boolean fontsLoaded = false;

    private float iconCapHeight;
    private float textCapHeight;

    public Panel(Category category, float x, float y, float width) {
        this.category = category;
        this.x = x;
        this.y = y;
        this.width = width;

        for (Module module : instance.getModuleManager().getModuleMap().values()) {
            if (module.getCategory() == category && !module.isHidden()) {
                buttons.add(new ModuleButton(module));
            }
        }

        expandAnimation.setValue(1.0f);
        arrowAnimation.setValue(1.0f);
    }

    private void ensureFonts() {
        if (fontsLoaded) return;
        iconFont = SkiaFontManager.getIcon(12f);
        textFont = SkiaFontManager.getMedium(11f);
        if (iconFont != null) iconCapHeight = iconFont.getMetrics().getCapHeight();
        if (textFont != null) textCapHeight = textFont.getMetrics().getCapHeight();
        fontsLoaded = true;
    }

    public void render(Canvas canvas, double mouseX, double mouseY, int themeColor) {
        ensureFonts();

        float screenW = mc.getWindow().getScaledWidth();
        float screenH = mc.getWindow().getScaledHeight();

        if (dragging) {
            x = (float) (mouseX - dragX);
            y = (float) (mouseY - dragY);
            x = Math.max(0, Math.min(x, screenW - width));
            y = Math.max(0, Math.min(y, screenH - HEADER_HEIGHT));
        }

        float currentY = y;
        SkiaRenderer.drawTopRoundedSquircle(canvas, x, currentY, width, HEADER_HEIGHT, 5f, 0xE6121212);

        if (iconFont != null && textFont != null) {
            float iconY = currentY + (HEADER_HEIGHT / 2f) + (iconCapHeight / 2f);
            float textY = currentY + (HEADER_HEIGHT / 2f) + (textCapHeight / 2f);

            SkiaRenderer.drawString(canvas, category.getIcon(), x + 8, iconY, iconFont, 0xFFFFFFFF);
            SkiaRenderer.drawString(canvas, category.getName(), x + 24, textY, textFont, 0xFFFFFFFF);

            canvas.save();
            float arrowX = x + width - 10;
            float arrowY = currentY + HEADER_HEIGHT / 2f;
            canvas.translate(arrowX, arrowY);
            canvas.rotate(180f * (1f - arrowAnimation.getValue()));
            SkiaRenderer.drawCenteredString(canvas, Icon.KEYBOARD_ARROW_DOWN, 0, 0, iconFont, 0xFF888888);
            canvas.restore();
        }

        currentY += HEADER_HEIGHT;

        float expandProgress = expandAnimation.getValue();
        if (expandProgress > 0.01f) {
            float totalContentHeight = 0;
            for (ModuleButton b : buttons) totalContentHeight += b.getFullHeight(ITEM_HEIGHT);

            canvas.save();
            canvas.clipRect(Rect.makeXYWH(x, currentY, width, totalContentHeight * expandProgress));

            for (int i = 0; i < buttons.size(); i++) {
                ModuleButton button = buttons.get(i);
                boolean isLast = (i == buttons.size() - 1);
                button.render(canvas, x, currentY, width, ITEM_HEIGHT, mouseX, mouseY, expandProgress, isLast, themeColor);
                currentY += button.getFullHeight(ITEM_HEIGHT);
            }

            canvas.restore();
        }
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        for (ModuleButton mb : buttons) {
            if (mb.cancelBindByOutsideClick(mouseX, mouseY)) return true;
        }

        if (isHovered(mouseX, mouseY, x, y, width, HEADER_HEIGHT)) {
            if (button == 0) {
                dragging = true;
                dragX = (float) (mouseX - x);
                dragY = (float) (mouseY - y);
                return true;
            } else if (button == 1) {
                expanded = !expanded;
                expandAnimation.animate(expanded ? 1.0f : 0f);
                arrowAnimation.animate(expanded ? 1.0f : 0f);
                return true;
            }
        }

        if (expanded) {
            float currentY = y + HEADER_HEIGHT;
            for (ModuleButton mb : buttons) {
                if (mb.mouseClicked(mouseX, mouseY, x, currentY, width, ITEM_HEIGHT, button)) return true;
                currentY += mb.getFullHeight(ITEM_HEIGHT);
            }
        }
        return false;
    }

    public boolean keyPressed(KeyInput input) {
        for (ModuleButton button : buttons) {
            if (button.keyPressed(input)) return true;
        }
        return false;
    }

    public boolean charTyped(CharInput input) {
        for (ModuleButton button : buttons) {
            if (button.charTyped(input)) return true;
        }
        return false;
    }

    public void mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) dragging = false;
        for (ModuleButton mb : buttons) {
            mb.mouseReleased(mouseX, mouseY, button);
        }
    }

    private boolean isHovered(double mouseX, double mouseY, float x, float y, float w, float h) {
        return mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
    }

    public Category getCategory() { return category; }
    public float getX() { return x; }
    public float getY() { return y; }
}