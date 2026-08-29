package com.eastern.ui.staraingui.components;

import com.eastern.ui.staraingui.GlassmorphismColors;
import com.eastern.ui.staraingui.StarainDraw;
import com.eastern.ui.staraingui.StarainFonts;
import io.github.humbleui.skija.Font;

import java.awt.*;
import java.util.function.Consumer;

public class ColorPicker extends Component {
    private final Consumer<Color> onValueChanged;
    private final float fontSize = 0.24f;
    private final float trackHeight = 4.0f;
    private final float knobSize = 8.0f;
    private final String label;
    private Color currentColor;
    private boolean dragging = false;
    private int draggingChannel = -1;

    public ColorPicker(float x, float y, float width, String label, Color initialColor, Consumer<Color> onValueChanged) {
        super(x, y, width, 24.0f);
        this.label = label;
        this.currentColor = initialColor != null ? initialColor : new Color(255, 255, 255, 255);
        this.onValueChanged = onValueChanged;
        updateHeight();
    }

    public void setColor(Color color) {
        if (color != null && !this.currentColor.equals(color)) {
            this.currentColor = color;
        }
    }

    private void updateHeight() {
        Font f = StarainFonts.getRegular(fontSize * 32.0f);
        float labelHeight = (label != null && !label.isEmpty()) ? StarainDraw.getTextBounds(label, f).getHeight() : 0.0f;
        float headerOffset = (labelHeight > 0) ? labelHeight + 16.0f : 16.0f;

        this.height = headerOffset + (4 * 14.0f) + 4.0f;
    }

    @Override
    public void render(int mouseX, int mouseY, float partialTick) {
        if (!visible) return;
        updateHeight();

        Font f = StarainFonts.getRegular(fontSize * 32.0f);
        float labelHeight = (label != null && !label.isEmpty()) ? StarainDraw.getTextBounds(label, f).getHeight() : 0.0f;


        float previewWidth = 30.0f;
        float previewHeight = 14.0f;
        float previewX = x + width - previewWidth - 4.0f;
        float previewY = (labelHeight > 0) ? y : y + 2.0f;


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
            StarainDraw.drawHeightCenteredText(displayLabel, x + 3.0f, previewY + previewHeight / 2.0f, GlassmorphismColors.TEXT_PRIMARY, f);
        }

        StarainDraw.drawRoundedRect(previewX, previewY, previewWidth, previewHeight, 4.0f, new Color(0, 0, 0, 50).getRGB());
        StarainDraw.drawRoundedRect(previewX, previewY, previewWidth, previewHeight, 4.0f, currentColor.getRGB());

        float headerOffset = (labelHeight > 0) ? labelHeight + 16.0f : 16.0f;


        int[] channels = {currentColor.getRed(), currentColor.getGreen(), currentColor.getBlue(), currentColor.getAlpha()};
        int[] channelColors = {
                new Color(242, 100, 100, 255).getRGB(),
                new Color(100, 232, 100, 255).getRGB(),
                new Color(100, 150, 239, 255).getRGB(),
                new Color(200, 200, 200, 255).getRGB()
        };
        String[] labels = {"R", "G", "B", "A"};

        for (int i = 0; i < 4; i++) {
            float rowY = y + headerOffset + i * 14.0f;
            float trackX = x + 20.0f;
            float trackWidth = width - 48.0f;


            StarainDraw.drawText(labels[i], x + 6.0f, rowY, GlassmorphismColors.TEXT_SECONDARY, f);


            float trackY = rowY + (StarainDraw.getTextBounds("A", f).getHeight() - trackHeight) / 2.0f;
            StarainDraw.drawRoundedRect(trackX, trackY, trackWidth, trackHeight, trackHeight / 2.0f, GlassmorphismColors.SLIDER_TRACK_BG);


            float progress = channels[i] / 255.0f;
            float fillWidth = progress * trackWidth;
            if (fillWidth > 0.1f) {
                StarainDraw.drawRoundedRect(trackX, trackY, fillWidth, trackHeight, trackHeight / 2.0f, channelColors[i]);
            }

            float knobX = trackX + fillWidth;
            float knobY = trackY + trackHeight / 2.0f;
            StarainDraw.drawCircle(knobX, knobY, knobSize / 2.0f, GlassmorphismColors.SLIDER_THUMB_BG);


            String valText = String.valueOf(channels[i]);
            float valWidth = StarainDraw.getTextBounds(valText, f).getWidth();
            StarainDraw.drawText(valText, x + width - valWidth - 4.0f, rowY, GlassmorphismColors.TEXT_SECONDARY, f);
        }
    }

    @Override
    protected boolean onMouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            updateDraggingChannel(mouseX, mouseY);
            if (draggingChannel != -1) {
                dragging = true;
                updateColorFromMouse(mouseX);
                return true;
            }
        }
        return false;
    }

    @Override
    protected boolean onMouseReleased(double mouseX, double mouseY, int button) {
        if (dragging && button == 0) {
            dragging = false;
            draggingChannel = -1;
            return true;
        }
        return false;
    }

    @Override
    protected boolean onMouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (dragging && button == 0 && draggingChannel != -1) {
            updateColorFromMouse(mouseX);
            return true;
        }
        return false;
    }

    private void updateDraggingChannel(double mouseX, double mouseY) {
        Font f = StarainFonts.getRegular(fontSize * 32.0f);
        float labelHeight = (label != null && !label.isEmpty()) ? StarainDraw.getTextBounds(label, f).getHeight() : 0.0f;
        float headerOffset = (labelHeight > 0) ? labelHeight + 16.0f : 16.0f;

        for (int i = 0; i < 4; i++) {
            float rowY = y + headerOffset + i * 14.0f;
            float rowBottom = rowY + 14.0f;
            if (mouseY >= rowY && mouseY <= rowBottom) {
                draggingChannel = i;
                return;
            }
        }
        draggingChannel = -1;
    }

    private void updateColorFromMouse(double mouseX) {
        if (draggingChannel < 0 || draggingChannel > 3) return;

        float trackX = x + 20.0f;
        float trackWidth = width - 48.0f;
        if (trackWidth <= 0.0f) return;

        float relativeX = (float) (mouseX - trackX);
        float progress = Math.max(0.0f, Math.min(1.0f, relativeX / trackWidth));
        int val = Math.round(progress * 255.0f);

        int r = currentColor.getRed();
        int g = currentColor.getGreen();
        int b = currentColor.getBlue();
        int a = currentColor.getAlpha();

        if (draggingChannel == 0) r = val;
        else if (draggingChannel == 1) g = val;
        else if (draggingChannel == 2) b = val;
        else if (draggingChannel == 3) a = val;

        Color newColor = new Color(r, g, b, a);
        if (!newColor.equals(currentColor)) {
            currentColor = newColor;
            if (onValueChanged != null) {
                onValueChanged.accept(currentColor);
            }
        }
    }
}
