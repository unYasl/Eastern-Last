package com.eastern.ui.opalgui.component;

import com.eastern.Eastern;
import com.eastern.module.Category;
import com.eastern.ui.opalgui.OpalDraw;
import com.eastern.ui.opalgui.OpalTheme;
import com.eastern.util.animation.anime.Animation;
import com.eastern.util.animation.anime.Easings;
import com.eastern.util.font.SkiaFontManager;
import net.minecraft.client.MinecraftClient;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class CategoryPanel extends OpalComponent {

    private final Scroller scroller = new Scroller();
    private final Category category;
    private final int panelIndex;
    private final boolean lastPanel;
    private final List<ModulePanel> modulePanels = new ArrayList<>();
    private String searchQuery = "";
    private Animation openAnimation;
    private boolean closing;

    public CategoryPanel(Category category, int panelIndex, int panelCount) {
        this.category = category;
        this.panelIndex = panelIndex;
        this.lastPanel = panelIndex == panelCount - 1;
    }

    @Override
    public void render(int mouseX, int mouseY, float delta) {
        openAnimation.setDuration(OpalTheme.animOpen(panelIndex));
        openAnimation.animate(closing ? 0f : 1f);

        float[] currentY = {y + height};
        float totalHeight = getTotalHeight();
        float openValue = openAnimation.getValue();
        float scaledHeight = MinecraftClient.getInstance().getWindow().getScaledHeight();
        float scissorHeight = Math.min(scaledHeight - y, totalHeight * openValue);
        float scrollOffset = scroller.getAnimation().getValue();
        float r = OpalTheme.radius();

        OpalDraw.alpha(openValue, () -> OpalDraw.scissor(x, y, width, scissorHeight, () -> {
            OpalDraw.drawRoundedRectVarying(x, y + scrollOffset, width, height, r, r, 0, 0,
                    OpalDraw.opacity(OpalTheme.HEADER_BG, OpalTheme.headerBgOpacity()));

            OpalDraw.text(category.getName(), x + 5, y + scrollOffset + 13, OpalTheme.FONT_HEADER, OpalTheme.TEXT, true);
            OpalDraw.icon(category.getIcon(), x + width - 15.5F, y + scrollOffset + 15, OpalTheme.ICON_HEADER, OpalTheme.TEXT);

            for (int i = 0; i < modulePanels.size(); i++) {
                ModulePanel panel = modulePanels.get(i);
                float sv = panel.getSearchVisible().getValue();
                float baseHeight = height + (panel.getExpandAnimation().getValue() * panel.getAddedHeight());
                float panelHeight = baseHeight * sv;

                panel.setDimensions(x, currentY[0] + scrollOffset, width, baseHeight);
                panel.setLastModule(i == modulePanels.size() - 1);
                panel.setModuleIndex(i);

                if (sv > 0.001f) {
                    float clipY = currentY[0] + scrollOffset;
                    OpalDraw.alpha(sv, () -> OpalDraw.scissor(x, clipY, width, panelHeight,
                            () -> panel.render(mouseX, mouseY, delta)));
                }

                currentY[0] += panelHeight;
            }
        }));

        scroller.onScroll(getMaxOffset(totalHeight));
    }

    @Override
    public void mouseClicked(double mouseX, double mouseY, int button) {
        for (ModulePanel panel : modulePanels) {
            if (matches(panel)) {
                panel.mouseClicked(mouseX, mouseY, button);
            }
        }
    }

    @Override
    public void mouseReleased(double mouseX, double mouseY, int button) {
        for (ModulePanel panel : modulePanels) {
            if (matches(panel)) {
                panel.mouseReleased(mouseX, mouseY, button);
            }
        }
    }

    @Override
    public void keyPressed(int key) {
        modulePanels.forEach(panel -> panel.keyPressed(key));
    }

    @Override
    public void charTyped(int codepoint) {
        modulePanels.forEach(panel -> panel.charTyped(codepoint));
    }

    @Override
    public void mouseScrolled(double mouseX, double mouseY, double verticalAmount) {
        float totalHeight = getTotalHeight();
        if (isHovering(x, y, width, totalHeight, mouseX, mouseY)) {
            scroller.addScroll(verticalAmount, getMaxOffset(totalHeight));
        }
        for (ModulePanel panel : modulePanels) {
            if (matches(panel)) {
                panel.mouseScrolled(mouseX, mouseY, verticalAmount);
            }
        }
    }

    @Override
    public void init() {
        if (modulePanels.isEmpty()) {
            Eastern.instance.getModuleManager().getModulesByCategory(category)
                    .forEach(module -> modulePanels.add(new ModulePanel(module)));
            modulePanels.sort(Comparator.comparing(panel -> panel.getModule().getName()));
        }
        this.openAnimation = new Animation(Easings.SINE_OUT, OpalTheme.animOpen(panelIndex));
        this.openAnimation.setValue(0f);
        this.closing = false;
        modulePanels.forEach(ModulePanel::init);
    }

    @Override
    public void close() {
        closing = true;
        modulePanels.forEach(ModulePanel::close);
    }

    @Override
    public void setSearchQuery(String query) {
        this.searchQuery = query == null ? "" : query;
    }

    private boolean matches(ModulePanel panel) {
        if (searchQuery.isEmpty()) {
            return true;
        }
        String q = searchQuery.toLowerCase();
        return panel.getModule().getName().toLowerCase().contains(q);
    }

    private float getTotalHeight() {
        float totalHeight = this.height;
        for (ModulePanel panel : modulePanels) {
            panel.getExpandAnimation().animate(panel.isExpanded() ? 1f : 0f);
            panel.getSearchVisible().animate(matches(panel) ? 1f : 0f);
            float sv = panel.getSearchVisible().getValue();
            totalHeight += (this.height + (panel.getExpandAnimation().getValue() * panel.getAddedHeight())) * sv;
        }
        return totalHeight;
    }

    private float getMaxOffset(float totalHeight) {
        float relativeScreenHeight = MinecraftClient.getInstance().getWindow().getScaledHeight() - y;
        float scissorHeight = Math.min(relativeScreenHeight, totalHeight * openAnimation.getValue());
        float overflowPadding = scissorHeight == relativeScreenHeight ? y : 0;
        return Math.max(0, totalHeight - scissorHeight + overflowPadding);
    }
}
