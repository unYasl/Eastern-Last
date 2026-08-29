package com.eastern.ui.staraingui.components;

import com.eastern.ui.staraingui.GlassmorphismColors;
import com.eastern.ui.staraingui.StarainColors;
import com.eastern.ui.staraingui.StarainDraw;
import com.eastern.ui.staraingui.StarainFonts;
import io.github.humbleui.skija.Font;

import java.awt.*;
import java.util.ArrayList;
import java.util.List;


public class SettingItem extends Component {
    private static final float TOOLTIP_PADDING = 4.0f;
    private static final float TOOLTIP_OFFSET_X = 10.0f;
    private static final float TOOLTIP_OFFSET_Y = 6.0f;
    private static final List<SettingItem> TOOLTIP_QUEUE = new ArrayList<>();
    private final float fontSize = 0.25f;
    private final float labelSpacing = 3.0f;
    private final float rightPadding = 4.0f;
    private String label;
    private Component control;
    private float itemHeight = 20.0f;
    private float labelWidth = 118.0f;
    private float controlWidth = 160.0f;
    private int tooltipMouseX;
    private int tooltipMouseY;
    private String cachedLabelInput = "";
    private String cachedDisplayLabel = "";
    private float cachedMaxLabelArea = -1.0f;
    private boolean cachedLabelOverflow = false;
    private boolean fullWidthControl = false;

    public SettingItem(float x, float y, float width, String label, Component control) {
        super(x, y, width, 24.0f);
        this.label = label;
        this.control = control;
        invalidateLabelCache();
    }

    public static void renderQueuedTooltips() {
        if (TOOLTIP_QUEUE.isEmpty()) {
            return;
        }
        List<SettingItem> pending = new ArrayList<>(TOOLTIP_QUEUE);
        TOOLTIP_QUEUE.clear();
        for (SettingItem item : pending) {
            item.renderLabelTooltip();
        }
    }

    public void setFullWidthControl(boolean fullWidthControl) {
        this.fullWidthControl = fullWidthControl;
        if (fullWidthControl && control != null) {
            this.itemHeight = Math.max(24.0f, control.getHeight());
        }
    }

    @Override
    public void render(int mouseX, int mouseY, float partialTick) {
        if (!visible) return;
        this.height = itemHeight;

        float labelArea = fullWidthControl ? 0.0f : Math.min(labelWidth, width * 0.42f);
        float maxLabelArea = fullWidthControl ? 0.0f : Math.max(labelArea - 4.0f, 0.0f);
        float controlStartX = fullWidthControl ? x : x + labelArea + labelSpacing;
        float usableWidth = fullWidthControl ? width - rightPadding : Math.max(width - (controlStartX - x) - rightPadding, 56.0f);
        float effectiveControlWidth = fullWidthControl ? usableWidth : Math.min(controlWidth, usableWidth);

        if (control != null) {
            float minWidth;
            if (control instanceof Slider) {
                minWidth = 90.0f;
            } else if (control instanceof Dropdown) {
                minWidth = 54.0f;
            } else {
                minWidth = 60.0f;
            }
            if (effectiveControlWidth < minWidth) {
                effectiveControlWidth = Math.min(Math.max(minWidth, 0.0f), usableWidth);
            }

            boolean shouldStretch = fullWidthControl || !(control instanceof Toggle);
            float intrinsicWidth = control.getWidth() > 0.0f ? control.getWidth() : minWidth;
            float controlWidthToUse = shouldStretch ? effectiveControlWidth : intrinsicWidth;
            float controlX = fullWidthControl ? x : x + width - rightPadding - controlWidthToUse;
            float controlY = y + (itemHeight - control.getHeight()) / 2.0f;

            control.setX(controlX);
            control.setY(controlY);
            if (shouldStretch) {
                control.setWidth(controlWidthToUse);
            }
        }

        float labelX = x + 3.0f;
        Font f = StarainFonts.getRegular(fontSize * 32.0f);
        float labelHeight = (label != null && !label.isEmpty()) ? StarainDraw.getTextBounds(label, f).getHeight() : 0.0f;
        float labelY = y + (itemHeight - labelHeight) / 2.0f;
        String displayLabel = resolveLabelDisplay(maxLabelArea);
        if (!fullWidthControl && !displayLabel.isEmpty()) {
            StarainDraw.drawText(displayLabel, labelX, labelY,
                    GlassmorphismColors.TEXT_PRIMARY, f);
        }

        if (control != null) {
            control.render(mouseX, mouseY, partialTick);
        }

        if (cachedLabelOverflow && isMouseOverLabel(mouseX, mouseY, labelX, labelY, maxLabelArea)) {
            queueTooltip(mouseX, mouseY);
        }
    }

    @Override
    protected boolean onMouseClicked(double mouseX, double mouseY, int button) {
        return control != null && control.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!enabled || !visible) {
            return false;
        }

        boolean hovered = isHovered(mouseX, mouseY);
        if (hovered && onMouseClicked(mouseX, mouseY, button)) {
            return true;
        }

        if (control instanceof Dropdown dropdown) {
            if (dropdown.isOpen()) {
                return dropdown.mouseClicked(mouseX, mouseY, button);
            }
        }
        return false;
    }

    @Override
    protected boolean onMouseReleased(double mouseX, double mouseY, int button) {
        if (control != null) {
            return control.mouseReleased(mouseX, mouseY, button);
        }
        return false;
    }

    @Override
    protected boolean onMouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (control != null) {
            return control.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
        }
        return false;
    }

    @Override
    public void setWidth(float width) {
        if (this.width == width) {
            return;
        }
        super.setWidth(width);
        invalidateLabelCache();
    }

    public String getLabel() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label;
        invalidateLabelCache();
    }

    public Component getControl() {
        return control;
    }

    public void setControl(Component control) {
        this.control = control;
    }

    public float getItemHeight() {
        return itemHeight;
    }

    public void setItemHeight(float itemHeight) {
        this.itemHeight = itemHeight;
        this.height = itemHeight;
        invalidateLabelCache();
    }

    public float getLabelWidth() {
        return labelWidth;
    }

    public void setLabelWidth(float labelWidth) {
        this.labelWidth = labelWidth;
        invalidateLabelCache();
    }

    public float getControlWidth() {
        return controlWidth;
    }

    public void setControlWidth(float controlWidth) {
        this.controlWidth = controlWidth;
    }

    private boolean isMouseOverLabel(double mouseX, double mouseY, float labelX, float labelY, float maxLabelArea) {
        if (label == null || label.isEmpty()) return false;
        Font f = StarainFonts.getRegular(fontSize * 32.0f);
        float labelHeight = StarainDraw.getTextBounds(label, f).getHeight();
        float areaWidth = Math.max(maxLabelArea, 0.0f) + 4.0f;
        return mouseX >= labelX && mouseX <= labelX + areaWidth &&
                mouseY >= labelY && mouseY <= labelY + labelHeight;
    }

    private void queueTooltip(int mouseX, int mouseY) {
        this.tooltipMouseX = mouseX;
        this.tooltipMouseY = mouseY;
        if (!TOOLTIP_QUEUE.contains(this)) {
            TOOLTIP_QUEUE.add(this);
        }
    }

    private void invalidateLabelCache() {
        cachedLabelInput = label != null ? label : "";
        cachedDisplayLabel = cachedLabelInput;
        cachedMaxLabelArea = -1.0f;
        cachedLabelOverflow = false;
    }

    private String resolveLabelDisplay(float maxLabelArea) {
        if (label == null || label.isEmpty()) {
            cachedLabelOverflow = false;
            return "";
        }
        if (maxLabelArea <= 0.0f) {
            cachedLabelOverflow = false;
            cachedDisplayLabel = label;
            cachedMaxLabelArea = maxLabelArea;
            cachedLabelInput = label;
            return cachedDisplayLabel;
        }

        boolean cacheHit = label.equals(cachedLabelInput) &&
                Math.abs(maxLabelArea - cachedMaxLabelArea) < 0.5f;
        if (cacheHit) {
            return cachedDisplayLabel;
        }

        cachedLabelInput = label;
        cachedMaxLabelArea = maxLabelArea;
        cachedDisplayLabel = label;
        Font f = StarainFonts.getRegular(fontSize * 32.0f);
        cachedLabelOverflow = StarainDraw.getTextBounds(label, f).getWidth() > maxLabelArea;

        if (cachedLabelOverflow) {
            String truncated = label;
            while (truncated.length() > 0 && StarainDraw.getTextBounds(truncated + "...", f).getWidth() > maxLabelArea) {
                truncated = truncated.substring(0, truncated.length() - 1);
            }
            cachedDisplayLabel = truncated + "...";
        }
        return cachedDisplayLabel;
    }

    private void renderLabelTooltip() {
        if (label == null || label.isEmpty()) return;
        Font f = StarainFonts.getRegular(fontSize * 32.0f);
        float textWidth = StarainDraw.getTextBounds(label, f).getWidth();
        float textHeight = StarainDraw.getTextBounds(label, f).getHeight();
        float tooltipWidth = textWidth + TOOLTIP_PADDING * 2.0f;
        float tooltipHeight = textHeight + TOOLTIP_PADDING * 2.0f;
        float tooltipX = tooltipMouseX + TOOLTIP_OFFSET_X;
        float tooltipY = tooltipMouseY - tooltipHeight - TOOLTIP_OFFSET_Y;
        tooltipY = Math.max(tooltipY, 2.0f);

        Color bgColor = StarainColors.withAlpha(GlassmorphismColors.BACKGROUND, 0.98f);
        StarainDraw.drawRoundedRect(tooltipX, tooltipY, tooltipWidth, tooltipHeight, 4.0f, bgColor);
        StarainDraw.drawText(label, tooltipX + TOOLTIP_PADDING, tooltipY + TOOLTIP_PADDING,
                GlassmorphismColors.TEXT_PRIMARY, f);
    }
}
