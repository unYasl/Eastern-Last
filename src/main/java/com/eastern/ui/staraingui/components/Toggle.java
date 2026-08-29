package com.eastern.ui.staraingui.components;

import com.eastern.ui.staraingui.GlassmorphismColors;
import com.eastern.ui.staraingui.StarainColors;
import com.eastern.ui.staraingui.StarainDraw;
import com.eastern.ui.staraingui.StarainFonts;
import com.eastern.ui.staraingui.StarainTimer;
import io.github.humbleui.skija.Font;

import java.awt.*;
import java.util.function.Consumer;


public class Toggle extends Component {
    private final StarainTimer valueAnimation = new StarainTimer(0.0f);
    private final StarainTimer hoverAnimation = new StarainTimer(0.0f);
    private final StarainTimer popAnimation = new StarainTimer(0.0f);
    private final float fontSize = 0.22f;
    private final float trackWidth = 22.0f;
    private final float trackHeight = 11.0f;
    private final float thumbSize = 9.0f;
    private final float cornerRadius = 5.5f;
    private boolean value = false;
    private Consumer<Boolean> onValueChanged;
    private String label;

    public Toggle(float x, float y) {
        super(x, y, 26.0f, 13.0f);
    }

    public Toggle(float x, float y, boolean initialValue) {
        this(x, y);
        this.value = initialValue;
        this.valueAnimation.value = initialValue ? 255.0f : 0.0f;
        this.valueAnimation.target = initialValue ? 255.0f : 0.0f;
    }

    public Toggle(float x, float y, boolean initialValue, Consumer<Boolean> onValueChanged) {
        this(x, y, initialValue);
        this.onValueChanged = onValueChanged;
    }

    @Override
    public void render(int mouseX, int mouseY, float partialTick) {
        if (!visible) return;

        boolean hovered = isHovered(mouseX, mouseY);

        hoverAnimation.target = hovered ? 255.0f : 0.0f;
        hoverAnimation.update(true);
        valueAnimation.update(true);
        popAnimation.update(true);

        float valueProgress = valueAnimation.value / 255.0f;
        float hoverProgress = hoverAnimation.value / 255.0f;
        float popProgress = popAnimation.value / 255.0f;

        float thumbX = x + 2.0f + valueProgress * (trackWidth - thumbSize - 4.0f);
        float thumbY = y + (trackHeight - thumbSize) / 2.0f;

        float popScale = 1.0f + popProgress * 0.15f;
        float popOffset = (thumbSize * popScale - thumbSize) / 2.0f;

        Color trackColorOff = StarainColors.withAlpha(GlassmorphismColors.BACKGROUND, 0.65f);
        Color trackColorOn = StarainColors.withAlpha(GlassmorphismColors.accent(), 0.95f);
        Color trackColor = StarainColors.blendColors(trackColorOff, trackColorOn, valueProgress);
        StarainDraw.drawRoundedRect(x, y, trackWidth, trackHeight, cornerRadius, trackColor);
        if (valueProgress > 0.01f) {
            Color glowColor = StarainColors.withAlpha(GlassmorphismColors.accent(), 0.25f * valueProgress);
            StarainDraw.drawRoundedRect(x - 1.0f, y - 1.0f, trackWidth + 2.0f, trackHeight + 2.0f, cornerRadius + 1.0f, glowColor);
        }

        if (hoverProgress > 0.01f) {
            Color hoverColor = StarainColors.withAlpha(GlassmorphismColors.TEXT_PRIMARY, hoverProgress * 0.1f);
            StarainDraw.drawRoundedRect(x, y, trackWidth, trackHeight, cornerRadius, hoverColor);
        }

        float thumbDrawX = thumbX - popOffset;
        float thumbDrawY = thumbY - popOffset;
        float thumbDrawSize = thumbSize * popScale;

        StarainDraw.drawRoundedRect(
                thumbDrawX + 0.5f, thumbDrawY + 1.0f,
                thumbDrawSize, thumbDrawSize,
                thumbDrawSize / 2.0f,
                StarainColors.withAlpha(StarainColors.getColor(0, 0, 0), 0.2f));

        Color thumbColor = StarainColors.getColor(255, 254, 253);
        StarainDraw.drawRoundedRect(
                thumbDrawX, thumbDrawY,
                thumbDrawSize, thumbDrawSize,
                thumbDrawSize / 2.0f, thumbColor);

        if (label != null) {
            Font f = StarainFonts.getRegular(fontSize * 32.0f);
            float labelX = x + trackWidth + 8.0f;
            float labelH = StarainDraw.getTextBounds(label, f).getHeight();
            float labelY = y + (trackHeight - labelH) / 2.0f;

            float maxLabelWidth = getWidth() - (trackWidth + 12.0f) - 10.0f;
            String displayLabel = label;
            float labelWidth = StarainDraw.getTextBounds(label, f).getWidth();
            if (labelWidth > maxLabelWidth && maxLabelWidth > 0) {
                while (labelWidth > maxLabelWidth && displayLabel.length() > 0) {
                    displayLabel = displayLabel.substring(0, displayLabel.length() - 1);
                    labelWidth = StarainDraw.getTextBounds(displayLabel + "...", f).getWidth();
                }
                displayLabel = displayLabel + "...";
            }

            StarainDraw.drawText(displayLabel, labelX, labelY,
                    GlassmorphismColors.TEXT_PRIMARY, f);
        }
    }

    @Override
    protected boolean onMouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            setValue(!value);
            return true;
        }
        return false;
    }

    public boolean getValue() {
        return value;
    }

    public void setValue(boolean newValue) {
        if (this.value != newValue) {
            this.value = newValue;
            this.valueAnimation.target = newValue ? 255.0f : 0.0f;

            this.popAnimation.value = 0.0f;
            this.popAnimation.target = 255.0f;

            if (onValueChanged != null) {
                onValueChanged.accept(newValue);
            }
        }
    }

    public Consumer<Boolean> getOnValueChanged() {
        return onValueChanged;
    }

    public void setOnValueChanged(Consumer<Boolean> onValueChanged) {
        this.onValueChanged = onValueChanged;
    }

    public String getLabel() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label;
    }
}
