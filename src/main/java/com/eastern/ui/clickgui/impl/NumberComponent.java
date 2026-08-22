package com.eastern.ui.clickgui.impl;

import com.eastern.Eastern;
import com.eastern.module.impl.render.ClickGui;
import com.eastern.module.value.impl.NumberValue;
import com.eastern.ui.clickgui.SettingComponent;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Font;

public class NumberComponent extends SettingComponent<NumberValue> {
    private boolean dragging;

    public NumberComponent(NumberValue setting) {
        super(setting);
        this.height = 24f;
    }

    @Override
    public void render(Canvas canvas, float x, float y, float w, float h, double mouseX, double mouseY, float parentProgress) {
        this.x = x;
        this.y = y;
        this.width = w;
        this.height = h;

        float sliderMargin = 6f;
        float sliderWidth = w - (sliderMargin * 2f);
        float sliderX = x + sliderMargin;
        float sliderY = y + 18f;

        if (dragging) {
            double diff = setting.getMax() - setting.getMin();
            double val = setting.getMin() + (Math.min(sliderWidth, Math.max(0, mouseX - sliderX)) / sliderWidth) * diff;
            setting.setValue(val);
        }

        Font font = SkiaFontManager.getRegular(8.5f);
        if (font != null) {
            int textColor = SkiaRenderer.multiplyAlpha(0xFFCCCCCC, parentProgress);
            float textY = y + 9f;

            SkiaRenderer.drawString(canvas, setting.getName(), x + 6, textY, font, textColor);

            String valText = String.valueOf(setting.getValue());
            float valWidth = font.measureTextWidth(valText);
            SkiaRenderer.drawString(canvas, valText, x + w - 6 - valWidth, textY, font, textColor);
        }

        int barBgColor = SkiaRenderer.multiplyAlpha(0xFF333333, parentProgress);
        SkiaRenderer.drawRect(canvas, sliderX, sliderY - 0.5f, sliderWidth, 1f, barBgColor);

        float renderProgress = (float) ((setting.getValue() - setting.getMin()) / (setting.getMax() - setting.getMin()));
        ClickGui clickGui = (ClickGui) Eastern.instance.getModuleManager().getModule(ClickGui.class);
        int themeColor = clickGui != null ? clickGui.getThemeColor() : 0xFFBB86FC;
        int barColor = SkiaRenderer.multiplyAlpha(themeColor, parentProgress);

        SkiaRenderer.drawRect(canvas, sliderX, sliderY - 0.5f, sliderWidth * renderProgress, 1f, barColor);
        SkiaRenderer.drawCircle(canvas, sliderX + sliderWidth * renderProgress, sliderY, 2f, barColor);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        float sliderMargin = 6f;
        float sliderWidth = width - (sliderMargin * 2f);
        float sliderX = x + sliderMargin;
        if (mouseX >= sliderX - 2 && mouseX <= sliderX + sliderWidth + 2 && mouseY >= y + 10 && mouseY <= y + height) {
            if (button == 0) {
                dragging = true;
                return true;
            }
        }
        return false;
    }

    @Override
    public void mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) dragging = false;
    }
}