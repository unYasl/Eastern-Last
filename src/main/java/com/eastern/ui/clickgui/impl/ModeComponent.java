package com.eastern.ui.clickgui.impl;

import com.eastern.module.value.impl.ModeValue;
import com.eastern.ui.clickgui.SettingComponent;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Font;

public class ModeComponent extends SettingComponent<ModeValue> {
    public ModeComponent(ModeValue setting) {
        super(setting);
        this.height = 14f;
    }

    @Override
    public void render(Canvas canvas, float x, float y, float w, float h, double mouseX, double mouseY, float parentProgress) {
        this.x = x;
        this.y = y;
        this.width = w;
        this.height = h;

        Font font = SkiaFontManager.getRegular(9f);
        if (font != null) {
            int labelColor = SkiaRenderer.multiplyAlpha(0xFF999999, parentProgress);
            int valueColor = SkiaRenderer.multiplyAlpha(0xFFFFFFFF, parentProgress);

            float textY = y + h / 2f + font.getMetrics().getCapHeight() / 2f;
            SkiaRenderer.drawString(canvas, setting.getName(), x + 6, textY, font, labelColor);

            float valWidth = font.measureTextWidth(setting.getValue());
            SkiaRenderer.drawString(canvas, setting.getValue(), x + w - 6 - valWidth, textY, font, valueColor);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height) {
            if (button == 0 || button == 1) {
                String[] modes = setting.getModes();
                int index = 0;
                for (int i = 0; i < modes.length; i++) {
                    if (modes[i].equals(setting.getValue())) { index = i; break; }
                }
                setting.setValue(modes[(index + 1) % modes.length]);
                return true;
            }
        }
        return false;
    }
}