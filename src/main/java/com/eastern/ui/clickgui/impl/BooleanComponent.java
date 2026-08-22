package com.eastern.ui.clickgui.impl;

import com.eastern.Eastern;
import com.eastern.module.impl.render.ClickGui;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.ui.clickgui.SettingComponent;
import com.eastern.util.ColorUtils;
import com.eastern.util.animation.anime.Animation;
import com.eastern.util.animation.anime.Easings;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Font;

public class BooleanComponent extends SettingComponent<BoolValue> {
    private final Animation animation = new Animation(Easings.CUBIC_OUT, 200);

    public BooleanComponent(BoolValue setting) {
        super(setting);
        this.height = 16f;
        animation.setValue(setting.getValue() ? 1.0f : 0f);
    }

    @Override
    public void render(Canvas canvas, float x, float y, float w, float h, double mouseX, double mouseY, float parentProgress) {
        this.x = x;
        this.y = y;
        this.width = w;
        this.height = h;

        float target = setting.getValue() ? 1.0f : 0f;
        if (animation.getValue() != target && !animation.isRunning()) {
            animation.animate(target);
        }

        float progress = animation.getValue();

        int textColor = SkiaRenderer.multiplyAlpha(0xFF999999, parentProgress);
        Font font = SkiaFontManager.getRegular(9f);

        if (font != null) {
            SkiaRenderer.drawString(canvas, setting.getName(), x + 6, y + h / 2f + font.getMetrics().getCapHeight() / 2f, font, textColor);
        }

        float switchW = 22f;
        float switchH = 10f;
        float switchX = x + w - 6 - switchW;
        float switchY = y + (h - switchH) / 2f;

        int offColor = 0xFF2A2A2A;
        ClickGui clickGui = (ClickGui) Eastern.instance.getModuleManager().getModule(ClickGui.class);
        int onColor = clickGui != null ? clickGui.getThemeColor() : 0xFFBB86FC;

        int currentColor = ColorUtils.interpolate(offColor, onColor, progress);
        SkiaRenderer.drawRRect(canvas, switchX, switchY, switchW, switchH, switchH / 2f, SkiaRenderer.multiplyAlpha(currentColor, parentProgress));

        float knobPadding = 1.5f;
        float knobRadius = (switchH - (knobPadding * 2)) / 2f;
        float startX = switchX + knobPadding + knobRadius;
        float endX = switchX + switchW - knobPadding - knobRadius;

        float knobX = startX + (endX - startX) * progress;

        SkiaRenderer.drawCircle(canvas, knobX, switchY + switchH / 2f, knobRadius, SkiaRenderer.multiplyAlpha(0xFFFFFFFF, parentProgress));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height) {
            if (button == 0) {
                setting.toggle();
                return true;
            }
        }
        return false;
    }
}