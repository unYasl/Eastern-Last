package com.eastern.ui.staraingui.components;

import com.eastern.ui.staraingui.GlassmorphismColors;
import com.eastern.ui.staraingui.StarainDraw;
import com.eastern.ui.staraingui.StarainFonts;
import com.eastern.ui.staraingui.StarainTimer;
import io.github.humbleui.skija.Font;

import java.util.Locale;
import java.util.function.Consumer;


public class Slider extends Component {
    private final float minValue;
    private final float maxValue;
    private final StarainTimer fillAnimation = new StarainTimer(0.0f);
    private final StarainTimer hoverAnimation = new StarainTimer(0.0f);
    private final float trackHeight = 3.0f;
    private final float thumbSize = 8.0f;
    private final float cornerRadius = 1.5f;
    private final float trackHorizontalPadding = 5.0f;
    private final float fontSize = 0.24f;
    private float currentValue;
    private float step;
    private Consumer<Float> onValueChanged;
    private boolean dragging = false;
    private int displayPrecision = 2;
    private String label;
    private boolean showValue = true;

    public Slider(float x, float y, float width, float minValue, float maxValue, float initialValue) {
        super(x, y, width, 24.0f);
        this.minValue = minValue;
        this.maxValue = maxValue;
        this.currentValue = Math.max(minValue, Math.min(maxValue, initialValue));
        this.step = 0.01f;
        float trackWidth = getTrackWidth();
        float progressWidth = getProgress() * trackWidth;
        this.fillAnimation.value = progressWidth;
        this.fillAnimation.target = progressWidth;
        updateDisplayPrecision();
    }

    public Slider(float x, float y, float width, float minValue, float maxValue, float initialValue, Consumer<Float> onValueChanged) {
        this(x, y, width, minValue, maxValue, initialValue);
        this.onValueChanged = onValueChanged;
    }

    private float getProgress() {
        if (maxValue == minValue) return 0.0f;
        return (currentValue - minValue) / (maxValue - minValue);
    }

    @Override
    public void render(int mouseX, int mouseY, float partialTick) {
        if (!visible) return;

        boolean hovered = isHovered(mouseX, mouseY);

        hoverAnimation.target = hovered ? 255.0f : 0.0f;
        hoverAnimation.update(true);
        fillAnimation.update(true);

        float hoverProgress = hoverAnimation.value / 255.0f;
        float trackWidth = getTrackWidth();
        fillAnimation.value = Math.max(0.0f, Math.min(trackWidth, fillAnimation.value));

        Font f = StarainFonts.getRegular(fontSize * 32.0f);
        float labelHeight = (label != null && !label.isEmpty()) ? StarainDraw.getTextBounds(label, f).getHeight() : 0.0f;
        float labelOffset = (labelHeight > 0) ? labelHeight + 2.0f : 0.0f;
        float trackX = x + trackHorizontalPadding;
        float trackY = y + labelOffset + 6.0f;

        float computedHeight = labelOffset + 6.0f + trackHeight + 4.0f;
        this.height = Math.max(computedHeight, thumbSize + 6.0f);

        if (label != null && !label.isEmpty()) {
            float maxLabelWidth = width - 60.0f;
            String displayLabel = label;
            float labelWidth = StarainDraw.getTextBounds(label, f).getWidth();
            if (labelWidth > maxLabelWidth && maxLabelWidth > 0) {
                while (labelWidth > maxLabelWidth && displayLabel.length() > 0) {
                    displayLabel = displayLabel.substring(0, displayLabel.length() - 1);
                    labelWidth = StarainDraw.getTextBounds(displayLabel + "...", f).getWidth();
                }
                displayLabel = displayLabel + "...";
            }
            StarainDraw.drawText(displayLabel, x + 3.0f, y, GlassmorphismColors.TEXT_PRIMARY, f);
        }

        if (showValue) {
            String valueText = formatValue(currentValue);
            float textWidth = StarainDraw.getTextBounds(valueText, f).getWidth();
            float textX = x + width - textWidth - 4.0f;
            float textY = (labelHeight > 0) ? y : y + (18.0f - StarainDraw.getTextBounds("0", f).getHeight()) / 2.0f;
            StarainDraw.drawText(valueText, textX, textY, GlassmorphismColors.TEXT_SECONDARY, f);
        }

        StarainDraw.drawRoundedRect(trackX, trackY, trackWidth, trackHeight, cornerRadius,
                GlassmorphismColors.SLIDER_TRACK_BG);

        float fillWidth = fillAnimation.value;
        if (fillWidth > 0.1f) {
            StarainDraw.drawRoundedRect(trackX, trackY, fillWidth, trackHeight, cornerRadius,
                    GlassmorphismColors.accent());
        }

        float thumbX = trackX + fillAnimation.value - thumbSize / 2.0f;
        float thumbY = trackY + (trackHeight - thumbSize) / 2.0f;

        float thumbScale = 1.0f + (hoverProgress + (dragging ? 0.2f : 0.0f)) * 0.1f;
        float thumbDrawSize = thumbSize * thumbScale;
        float thumbOffset = (thumbDrawSize - thumbSize) / 2.0f;

        StarainDraw.drawRoundedRect(
                thumbX - thumbOffset, thumbY - thumbOffset,
                thumbDrawSize, thumbDrawSize,
                thumbDrawSize / 2.0f, GlassmorphismColors.SLIDER_THUMB_BG);
    }

    @Override
    protected boolean onMouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            dragging = true;
            updateValueFromMouse(mouseX);
            return true;
        }
        return false;
    }

    @Override
    protected boolean onMouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && dragging) {
            dragging = false;
            return true;
        }
        return false;
    }

    @Override
    protected boolean onMouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (dragging && button == 0) {
            updateValueFromMouse(mouseX);
            return true;
        }
        return false;
    }

    private void updateValueFromMouse(double mouseX) {
        float trackWidth = getTrackWidth();
        if (trackWidth <= 0.0f) {
            return;
        }
        float relativeX = (float) ((mouseX - (x + trackHorizontalPadding)) / trackWidth);
        float progress = Math.max(0.0f, Math.min(1.0f, relativeX));
        float newValue = minValue + progress * (maxValue - minValue);
        setValue(snapToStep(newValue));
    }

    public float getValue() {
        return currentValue;
    }

    public void setValue(float newValue) {
        newValue = Math.max(minValue, Math.min(maxValue, newValue));
        if (this.currentValue != newValue) {
            this.currentValue = newValue;
            float trackWidth = getTrackWidth();
            this.fillAnimation.target = getProgress() * trackWidth;

            if (onValueChanged != null) {
                onValueChanged.accept(newValue);
            }
        }
    }

    public String getLabel() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label;
    }

    public boolean isShowValue() {
        return showValue;
    }

    public void setShowValue(boolean showValue) {
        this.showValue = showValue;
    }

    public Consumer<Float> getOnValueChanged() {
        return onValueChanged;
    }

    public void setOnValueChanged(Consumer<Float> onValueChanged) {
        this.onValueChanged = onValueChanged;
    }

    public float getStep() {
        return step;
    }

    public void setStep(float step) {
        this.step = step > 0 ? step : 0.01f;
        updateDisplayPrecision();
        float snapped = snapToStep(currentValue);
        if (snapped != currentValue) {
            this.currentValue = snapped;
            float trackWidth = getTrackWidth();
            float progressWidth = getProgress() * trackWidth;
            this.fillAnimation.target = progressWidth;
            this.fillAnimation.value = progressWidth;
        }
    }

    private float snapToStep(float value) {
        if (step <= 0) {
            return Math.max(minValue, Math.min(maxValue, value));
        }
        float clamped = Math.max(minValue, Math.min(maxValue, value));
        float offset = clamped - minValue;
        float steps = Math.round(offset / step);
        float snapped = minValue + steps * step;
        return Math.max(minValue, Math.min(maxValue, snapped));
    }

    private void updateDisplayPrecision() {
        if (step <= 0) {
            displayPrecision = 2;
            return;
        }
        float normalized = step;
        int precision = 0;
        while (precision < 4 && Math.abs(Math.round(normalized) - normalized) > 0.00001f) {
            normalized *= 10.0f;
            precision++;
        }
        displayPrecision = precision;
    }

    private String formatValue(float value) {
        int precision = Math.max(0, Math.min(4, displayPrecision));
        return String.format(Locale.ROOT, "%." + precision + "f", value);
    }

    @Override
    public void setWidth(float width) {
        super.setWidth(width);
        float trackWidth = getTrackWidth();
        float progressWidth = getProgress() * trackWidth;
        this.fillAnimation.value = progressWidth;
        this.fillAnimation.target = progressWidth;
    }

    private float getTrackWidth() {
        return Math.max(0.0f, width - trackHorizontalPadding * 2.0f);
    }
}
