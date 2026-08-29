package com.eastern.ui.staraingui.components;

import com.eastern.ui.staraingui.GlassmorphismColors;
import com.eastern.ui.staraingui.StarainColors;
import com.eastern.ui.staraingui.StarainDraw;
import com.eastern.ui.staraingui.StarainFonts;
import com.eastern.ui.staraingui.StarainTheme;
import io.github.humbleui.skija.Font;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;


public class Sidebar extends Component {
    private final List<NavSection> sections = new ArrayList<>();
    private final float logoSize = 0.52f;
    private final float titleSize = 0.32f;
    private final float sectionTitleSize = 0.26f;
    private final float padding = 4.0f;
    private final float logoOffsetX = 7.0f;
    private final float logoOffsetY = 7.0f;
    private String logoText;
    private String title;
    private String subtitle;
    private NavItem selectedItem = null;

    public Sidebar(float x, float y, float width, float height) {
        super(x, y, width, height);
    }

    @Override
    public void render(int mouseX, int mouseY, float partialTick) {
        if (!visible) return;

        float currentY = y + padding;
        currentY = renderHeader(currentY);

        for (NavSection section : sections) {
            currentY = renderSectionTitle(section.title, currentY);

            for (NavItem item : section.items) {
                item.setX(x + padding);
                item.setY(currentY);
                item.setWidth(width - padding * 2);
                item.setHeight(20.0f);
                item.setSelected(item == selectedItem);
                item.render(mouseX, mouseY, partialTick);
                currentY += 20.0f + 1.0f;
            }

            currentY += 6.0f;
        }
    }

    private float renderHeader(float currentY) {
        if (logoText != null && !logoText.isEmpty()) {
            float logoX = x + padding + logoOffsetX;
            float logoY = currentY + logoOffsetY;

            Color color = StarainColors.interpolateColorsBackAndForth(20, 1, StarainTheme.accent(), Color.WHITE, false);

            Font logoFont = StarainFonts.getIcon(logoSize * 32.0f);
            StarainDraw.drawTextShadow(logoText, logoX, logoY, color, logoFont);
            StarainDraw.drawText(logoText, logoX, logoY, new Color(255, 255, 255, 255), logoFont);

            float titleH = 0.0f, subtitleH = 0.0f;
            if (title != null && !title.isEmpty()) {
                Font titleFont = StarainFonts.getRegular(titleSize * 32.0f);
                float titleX = logoX + StarainDraw.getTextBounds(logoText, logoFont).getWidth() + 6.0f;
                StarainDraw.drawText(title, titleX, logoY, GlassmorphismColors.TEXT_PRIMARY, titleFont);
                titleH = StarainDraw.getTextBounds(title, titleFont).getHeight();
                if (subtitle != null && !subtitle.isEmpty()) {
                    Font subFont = StarainFonts.getRegular(0.24f * 32.0f);
                    float subY = logoY + titleH + 2.0f;
                    StarainDraw.drawText(subtitle, titleX, subY, GlassmorphismColors.TEXT_SECONDARY, subFont);
                    subtitleH = StarainDraw.getTextBounds(subtitle, subFont).getHeight() + 2.0f;
                }
            }

            float logoH = StarainDraw.getTextBounds(logoText, logoFont).getHeight();
            float headerH = Math.max(logoH, titleH + subtitleH);
            return currentY + logoOffsetY + headerH + 8.0f;
        }

        if (title != null && !title.isEmpty()) {
            Font titleFont = StarainFonts.getRegular(titleSize * 32.0f);
            StarainDraw.drawText(title, x + padding, currentY, GlassmorphismColors.TEXT_PRIMARY, titleFont);
            currentY += StarainDraw.getTextBounds(title, titleFont).getHeight() + 3.0f;
        }
        if (subtitle != null && !subtitle.isEmpty()) {
            Font subFont = StarainFonts.getRegular(0.24f * 32.0f);
            StarainDraw.drawText(subtitle, x + padding, currentY, GlassmorphismColors.TEXT_SECONDARY, subFont);
            currentY += StarainDraw.getTextBounds(subtitle, subFont).getHeight() + 10.0f;
        }
        return currentY;
    }

    private float renderSectionTitle(String titleText, float currentY) {
        if (titleText == null) return currentY;
        Font sectionFont = StarainFonts.getRegular((sectionTitleSize * 0.85f) * 32.0f);
        StarainDraw.drawText(titleText, x + padding, currentY, GlassmorphismColors.TEXT_TERTIARY, sectionFont);
        return currentY + StarainDraw.getTextBounds(titleText, sectionFont).getHeight() + 4.0f;
    }

    @Override
    protected boolean onMouseClicked(double mouseX, double mouseY, int button) {
        for (NavSection section : sections) {
            for (NavItem item : section.items) {
                if (item.mouseClicked(mouseX, mouseY, button)) {
                    if (selectedItem != null) {
                        selectedItem.setSelected(false);
                    }
                    selectedItem = item;
                    item.setSelected(true);
                    return true;
                }
            }
        }
        return false;
    }

    public void addSection(String title, List<NavItem> items) {
        sections.add(new NavSection(title, items));
    }

    public void setSelectedItem(NavItem item) {
        if (selectedItem != null) {
            selectedItem.setSelected(false);
        }
        selectedItem = item;
        if (item != null) {
            item.setSelected(true);
        }
    }

    public String getLogoText() {
        return logoText;
    }

    public void setLogoText(String logoText) {
        this.logoText = logoText;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getSubtitle() {
        return subtitle;
    }

    public void setSubtitle(String subtitle) {
        this.subtitle = subtitle;
    }

    public NavItem getSelectedItem() {
        return selectedItem;
    }

    public static class NavSection {
        String title;
        List<NavItem> items;

        public NavSection(String title, List<NavItem> items) {
            this.title = title;
            this.items = items;
        }
    }
}
