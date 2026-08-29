package com.eastern.ui.staraingui.components;

import com.eastern.ui.staraingui.GlassmorphismColors;
import com.eastern.ui.staraingui.StarainColors;
import com.eastern.ui.staraingui.StarainDraw;
import com.eastern.ui.staraingui.StarainFonts;
import com.eastern.ui.staraingui.StarainTimer;
import io.github.humbleui.skija.Font;

import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static com.eastern.ui.staraingui.GlassmorphismColors.*;


public class Dropdown extends Component {
    private static final List<Dropdown> MENU_QUEUE = new ArrayList<>();
    private static final float OPTION_HEIGHT = 17.0f;
    private static final float MENU_GAP = 3.0f;
    private static final float TEXT_PADDING = 8.0f;
    private static Dropdown activeDropdown = null;
    private final StarainTimer openAnimation = new StarainTimer(0.0f);
    private final StarainTimer hoverAnimation = new StarainTimer(0.0f);
    private final float fontSize = 0.22f;
    private final float cornerRadius = 4.0f;
    private String selectedValue;
    private List<String> options = new ArrayList<>();
    private boolean isOpen = false;
    private Consumer<String> onValueChanged;
    private String cachedSelectedSnapshot = "";
    private String cachedDisplayText = "";
    private float cachedMaxTextWidth = -1.0f;

    public Dropdown(float x, float y, float width, float height) {
        super(x, y, width, height);
        invalidateDisplayCache();
    }

    public Dropdown(float x, float y, float width, float height, String selectedValue, List<String> options) {
        this(x, y, width, height);
        this.selectedValue = selectedValue;
        this.options = new ArrayList<>(options);
        invalidateDisplayCache();
    }

    public static void renderOpenMenus(int mouseX, int mouseY, float partialTick) {
        if (MENU_QUEUE.isEmpty()) return;
        List<Dropdown> current = new ArrayList<>(MENU_QUEUE);
        MENU_QUEUE.clear();
        for (Dropdown dropdown : current) {
            dropdown.renderMenuLayer(mouseX, mouseY, partialTick);
        }
    }

    public static boolean interceptGlobalClick(double mouseX, double mouseY, int button) {
        if (activeDropdown != null && activeDropdown.isOpen()) {
            return activeDropdown.mouseClicked(mouseX, mouseY, button);
        }
        return false;
    }

    @Override
    public void render(int mouseX, int mouseY, float partialTick) {
        if (!visible) return;

        boolean hovered = mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;

        hoverAnimation.target = hovered ? 100.0f : 0.0f;
        hoverAnimation.update(true);
        openAnimation.update(true);

        float hoverProgress = hoverAnimation.value / 100.0f;
        float openProgress = openAnimation.value / 255.0f;

        StarainDraw.drawRoundedRect(x, y, width, height, cornerRadius, BACKGROUND);
        StarainDraw.drawShadow(x, y, width, height, cornerRadius);
        if (hoverProgress > 0.001f || isOpen) {
            Color overlayColor = StarainColors.withAlpha(HOVER, HOVER.getAlpha() * hoverProgress / 255.0f);
            StarainDraw.drawRoundedRect(x, y, width, height, cornerRadius, overlayColor);
        }

        if (selectedValue != null) {
            float maxTextWidth = Math.max(width - TEXT_PADDING * 2.0f - 12.0f, 0.0f);
            String displayText = resolveDisplayText(maxTextWidth);
            Font f = StarainFonts.getRegular(fontSize * 32.0f);
            float textX = x + TEXT_PADDING;
            float textH = StarainDraw.getTextBounds(displayText, f).getHeight();
            float textY = y + height / 2.0f - textH / 2.0f;
            StarainDraw.drawText(displayText, textX, textY,
                    GlassmorphismColors.TEXT_PRIMARY, f);
        }

        if (isOpen && openProgress > 0.01f) {
            queueMenuLayer();
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!visible || !enabled || button != 0) {
            return false;
        }

        boolean overButton = mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
        if (overButton) {
            toggleOpen();
            return true;
        }

        if (isOpen) {
            if (isPointInsideMenu(mouseX, mouseY)) {
                int index = (int) ((mouseY - getMenuY()) / OPTION_HEIGHT);
                if (index >= 0 && index < options.size()) {
                    applySelection(options.get(index));
                }
                closeDropdown();
                return true;
            } else {
                closeDropdown();
                return true;
            }
        }

        return false;
    }

    @Override
    protected boolean onMouseReleased(double mouseX, double mouseY, int button) {
        return false;
    }

    @Override
    public void setWidth(float width) {
        if (this.width == width) {
            return;
        }
        super.setWidth(width);
        invalidateDisplayCache();
    }

    public String getSelectedValue() {
        return selectedValue;
    }

    public void setSelectedValue(String value) {
        if (options.contains(value)) {
            this.selectedValue = value;
            invalidateDisplayCache();
        }
    }

    public List<String> getOptions() {
        return options;
    }

    public void setOptions(List<String> options) {
        this.options = new ArrayList<>(options);
        invalidateDisplayCache();
    }

    public Consumer<String> getOnValueChanged() {
        return onValueChanged;
    }

    public void setOnValueChanged(Consumer<String> onValueChanged) {
        this.onValueChanged = onValueChanged;
    }

    public boolean isOpen() {
        return isOpen;
    }

    public void setOpen(boolean open) {
        if (open) {
            openDropdown();
        } else {
            closeDropdown();
        }
    }

    private void toggleOpen() {
        if (isOpen) {
            closeDropdown();
        } else {
            openDropdown();
        }
    }

    private void openDropdown() {
        if (activeDropdown != null && activeDropdown != this) {
            activeDropdown.closeDropdown();
        }
        isOpen = true;
        activeDropdown = this;
        openAnimation.target = 255.0f;
    }

    private void closeDropdown() {
        isOpen = false;
        if (activeDropdown == this) {
            activeDropdown = null;
        }
        openAnimation.target = 0.0f;
    }

    private boolean isPointInsideMenu(double mouseX, double mouseY) {
        if (!isOpen || options.isEmpty()) return false;
        float menuY = getMenuY();
        float menuHeight = OPTION_HEIGHT * options.size();
        return mouseX >= x && mouseX <= x + width && mouseY >= menuY && mouseY <= menuY + menuHeight;
    }

    private float getMenuY() {
        return y + height + MENU_GAP;
    }

    private void applySelection(String newValue) {
        if (newValue == null || newValue.equals(selectedValue)) return;
        selectedValue = newValue;
        invalidateDisplayCache();
        if (onValueChanged != null) {
            onValueChanged.accept(newValue);
        }
    }

    private void invalidateDisplayCache() {
        cachedSelectedSnapshot = selectedValue != null ? selectedValue : "";
        cachedDisplayText = cachedSelectedSnapshot;
        cachedMaxTextWidth = -1.0f;
    }

    private String resolveDisplayText(float maxTextWidth) {
        if (selectedValue == null) {
            return "";
        }

        if (maxTextWidth <= 0.0f) {
            cachedDisplayText = selectedValue;
            cachedMaxTextWidth = maxTextWidth;
            cachedSelectedSnapshot = selectedValue;
            return cachedDisplayText;
        }

        boolean cacheHit = selectedValue.equals(cachedSelectedSnapshot) &&
                Math.abs(maxTextWidth - cachedMaxTextWidth) < 0.5f;
        if (cacheHit) {
            return cachedDisplayText;
        }

        cachedSelectedSnapshot = selectedValue;
        cachedMaxTextWidth = maxTextWidth;
        cachedDisplayText = selectedValue;

        Font f = StarainFonts.getRegular(fontSize * 32.0f);
        float textWidth = StarainDraw.getTextBounds(selectedValue, f).getWidth();
        if (textWidth > maxTextWidth) {
            String truncated = selectedValue;
            while (truncated.length() > 0 && StarainDraw.getTextBounds(truncated + "...", f).getWidth() > maxTextWidth) {
                truncated = truncated.substring(0, truncated.length() - 1);
            }
            cachedDisplayText = truncated + "...";
        }

        return cachedDisplayText;
    }

    private void queueMenuLayer() {
        if (!MENU_QUEUE.contains(this)) {
            MENU_QUEUE.add(this);
        }
    }

    private void renderMenuLayer(int mouseX, int mouseY, float partialTick) {
        if (!isOpen || options.isEmpty()) return;
        float openProgress = openAnimation.value / 255.0f;
        float menuY = getMenuY();
        float menuHeight = OPTION_HEIGHT * options.size();

        StarainDraw.drawRoundedRect(x, menuY, width, menuHeight, cornerRadius, DROPDOWN_BACKGROUND);
        StarainDraw.drawShadow(x, menuY, width, menuHeight, cornerRadius);

        for (int i = 0; i < options.size(); i++) {
            float optionY = menuY + i * OPTION_HEIGHT;
            boolean hovered = mouseX >= x && mouseX <= x + width &&
                    mouseY >= optionY && mouseY <= optionY + OPTION_HEIGHT;
            boolean selected = options.get(i).equals(selectedValue);

            if (selected || hovered) {
                float highlightRadius = Math.max(cornerRadius - 2.0f, 1.0f);
                StarainDraw.drawRoundedRect(x + 2, optionY + 2, width - 4, OPTION_HEIGHT - 4,
                        highlightRadius, HOVER);
                StarainDraw.drawShadow(x + 2, optionY + 2, width - 4, OPTION_HEIGHT - 4,
                        highlightRadius, HOVER);
            }

            Font f = StarainFonts.getRegular(fontSize * 32.0f);
            float textH = StarainDraw.getTextBounds(options.get(i), f).getHeight();
            float textY = optionY + OPTION_HEIGHT / 2.0f - textH / 2.0f;
            Color c = StarainColors.withAlpha(GlassmorphismColors.TEXT_PRIMARY, openProgress);
            StarainDraw.drawText(options.get(i), x + TEXT_PADDING, textY, c, f);
        }
    }
}
