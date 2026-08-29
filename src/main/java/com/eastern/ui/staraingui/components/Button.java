package com.eastern.ui.staraingui.components;

import com.eastern.ui.staraingui.GlassmorphismColors;
import com.eastern.ui.staraingui.StarainColors;
import com.eastern.ui.staraingui.StarainDraw;
import com.eastern.ui.staraingui.StarainFonts;
import com.eastern.ui.staraingui.StarainTimer;
import io.github.humbleui.skija.Font;
import lombok.Getter;
import lombok.Setter;

import java.awt.*;
import java.util.function.Consumer;


public class Button extends Component {
    private final StarainTimer hoverAnimation = new StarainTimer(0.0f);
    private final StarainTimer clickAnimation = new StarainTimer(0.0f);
    @Setter
    @Getter
    private String text;
    @Setter
    @Getter
    private float fontSize = 0.22f;
    @Setter
    @Getter
    private Consumer<Button> onClick;
    @Setter
    @Getter
    private float cornerRadius = 10.0f;

    public Button(float x, float y, float width, float height, String text) {
        super(x, y, width, height);
        this.text = text;
        this.cornerRadius = 6.0f;
    }

    public Button(float x, float y, float width, float height, String text, Consumer<Button> onClick) {
        this(x, y, width, height, text);
        this.onClick = onClick;
    }

    @Override
    public void render(int mouseX, int mouseY, float partialTick) {
        if (!visible) return;

        boolean hovered = isHovered(mouseX, mouseY);

        hoverAnimation.target = hovered ? 255.0f : 0.0f;
        hoverAnimation.update(true);
        clickAnimation.update(true);

        float hoverProgress = hoverAnimation.value / 255.0f;
        float clickProgress = clickAnimation.value / 255.0f;

        float scale = 1.0f + hoverProgress * 0.03f;
        float scaledWidth = width * scale;
        float scaledHeight = height * scale;
        float offsetX = (scaledWidth - width) / 2.0f;
        float offsetY = (scaledHeight - height) / 2.0f;

        Color bgColor = GlassmorphismColors.buttonBg();
        if (hoverProgress > 0.01f) {
            Color glowColor = StarainColors.withAlpha(GlassmorphismColors.buttonHoverGlow(), hoverProgress);
            StarainDraw.drawRoundedRect(
                    x - offsetX - 2, y - offsetY - 2,
                    scaledWidth + 4, scaledHeight + 4,
                    cornerRadius + 2, glowColor);
        }

        StarainDraw.drawRoundedRect(x - offsetX, y - offsetY, scaledWidth, scaledHeight, cornerRadius, bgColor);
        StarainDraw.drawShadow(x - offsetX, y - offsetY, scaledWidth, scaledHeight, cornerRadius, bgColor);

        if (text != null) {
            float maxTextWidth = width - 20.0f;
            Font f = StarainFonts.getRegular(fontSize * 32.0f);
            String displayText = text;
            float textWidth = StarainDraw.getTextBounds(text, f).getWidth();
            while (textWidth > maxTextWidth && displayText.length() > 0) {
                displayText = displayText.substring(0, displayText.length() - 1);
                textWidth = StarainDraw.getTextBounds(displayText + "...", f).getWidth();
            }
            if (!displayText.equals(text)) {
                displayText = displayText + "...";
            }

            float displayWidth = StarainDraw.getTextBounds(displayText, f).getWidth();
            float displayHeight = StarainDraw.getTextBounds(displayText, f).getHeight();
            float textX = x + width / 2.0f - displayWidth / 2.0f;
            float textY = y + height / 2.0f - displayHeight / 2.0f;
            textY += clickProgress;

            Color textColor = StarainColors.withAlpha(GlassmorphismColors.BUTTON_TEXT, 1.0f - clickProgress * 0.2f);
            StarainDraw.drawText(displayText, textX, textY, textColor, f);
        }
    }

    @Override
    protected boolean onMouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && onClick != null) {
            clickAnimation.target = 255.0f;
            clickAnimation.value = 255.0f;
            onClick.accept(this);
            return true;
        }
        return false;
    }

    @Override
    protected boolean onMouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) {
            clickAnimation.target = 0.0f;
            return true;
        }
        return false;
    }
}
