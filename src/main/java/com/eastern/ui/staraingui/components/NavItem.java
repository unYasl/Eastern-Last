package com.eastern.ui.staraingui.components;

import com.eastern.ui.staraingui.GlassmorphismColors;
import com.eastern.ui.staraingui.StarainColors;
import com.eastern.ui.staraingui.StarainDraw;
import com.eastern.ui.staraingui.StarainFonts;
import com.eastern.ui.staraingui.StarainTimer;
import io.github.humbleui.skija.Font;

import java.awt.Color;
import java.util.function.Consumer;


public class NavItem extends Component {
    private final StarainTimer hoverAnimation = new StarainTimer(0.0f);
    private final StarainTimer selectAnimation = new StarainTimer(0.0f);
    private final float fontSize = 0.26f;
    private final float iconSize = 0.28f;
    private String text;
    private String icon;
    private boolean selected = false;
    private Consumer<NavItem> onClick;

    public NavItem(float x, float y, float width, float height, String text) {
        super(x, y, width, height);
        this.text = text;
    }

    public NavItem(float x, float y, float width, float height, String text, String icon) {
        this(x, y, width, height, text);
        this.icon = icon;
    }

    public NavItem(float x, float y, float width, float height, String text, String icon, Consumer<NavItem> onClick) {
        this(x, y, width, height, text, icon);
        this.onClick = onClick;
    }

    @Override
    public void render(int mouseX, int mouseY, float partialTick) {
        if (!visible) return;

        boolean hovered = isHovered(mouseX, mouseY);

        hoverAnimation.target = hovered ? 255.0f : 0.0f;
        hoverAnimation.update(true);
        selectAnimation.target = selected ? 255.0f : 0.0f;
        selectAnimation.update(true);

        float hoverProgress = hoverAnimation.value / 255.0f;
        float selectProgress = selectAnimation.value / 255.0f;

        float finalHoverAlpha = hoverProgress * (1.0f - selectProgress * 0.7f);
        float finalSelectAlpha = selectProgress;

        if (finalSelectAlpha > 0.01f) {
            Color selectedBgColor = StarainColors.withAlpha(
                    GlassmorphismColors.TEXT_PRIMARY, finalSelectAlpha * 0.08f);
            StarainDraw.drawRoundedRect(x, y, width, height, 6.0f, selectedBgColor);
        }

        if (finalHoverAlpha > 0.01f) {
            Color hoverBgColor = StarainColors.withAlpha(
                    GlassmorphismColors.TEXT_PRIMARY, finalHoverAlpha * 0.04f);
            StarainDraw.drawRoundedRect(x, y, width, height, 6.0f, hoverBgColor);
        }

        if (icon != null && !icon.isEmpty()) {
            Font iconFont = StarainFonts.getIcon(iconSize * 32.0f);
            float iconX = x + 8.0f;
            float iconH = StarainDraw.getTextBounds(icon, iconFont).getHeight();
            float iconY = y + height / 2.0f - iconH / 2.0f;

            Color iconColor = StarainColors.blendColors(
                    GlassmorphismColors.TEXT_TERTIARY,
                    GlassmorphismColors.TEXT_PRIMARY,
                    selectProgress
            );
            StarainDraw.drawText(icon, iconX, iconY, iconColor, iconFont);
        }

        if (text != null && !text.isEmpty()) {
            Font textFont = StarainFonts.getRegular(fontSize * 32.0f);
            float textX = x + (icon != null ? 28.0f : 8.0f);
            float textH = StarainDraw.getTextBounds(text, textFont).getHeight();
            float textY = y + height / 2.0f - textH / 2.0f;

            Color textColor = StarainColors.blendColors(
                    GlassmorphismColors.TEXT_TERTIARY,
                    GlassmorphismColors.TEXT_PRIMARY,
                    selectProgress
            );
            StarainDraw.drawText(text, textX, textY, textColor, textFont);
        }
    }

    @Override
    protected boolean onMouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && onClick != null) {
            onClick.accept(this);
            return true;
        }
        return false;
    }

    public boolean isSelected() {
        return selected;
    }

    public void setSelected(boolean selected) {
        this.selected = selected;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public String getIcon() {
        return icon;
    }

    public void setIcon(String icon) {
        this.icon = icon;
    }

    public Consumer<NavItem> getOnClick() {
        return onClick;
    }

    public void setOnClick(Consumer<NavItem> onClick) {
        this.onClick = onClick;
    }
}
