package com.eastern.ui.staraingui.components;

import com.eastern.module.Module;
import com.eastern.module.value.Value;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;


public class ModuleGrid extends Component {
    private static final float MIN_DOUBLE_COLUMN_WIDTH = 128.0f;
    private final List<Module> modules = new ArrayList<>();
    private final Function<Module, List<Value>> valueProvider;
    private final List<PanelPlacement> placements = new ArrayList<>();
    private final List<Boolean> lastVisibilityState = new ArrayList<>();
    private final float columnSpacing = 6.0f;
    private final float rowSpacing = 6.0f;
    private float columnWidth;

    public ModuleGrid(float x, float y, float width, List<Module> modules, Function<Module, List<Value>> valueProvider) {
        super(x, y, width, 0.0f);
        if (modules != null) {
            this.modules.addAll(modules);
        }
        this.valueProvider = valueProvider;
        relayout();
    }

    @Override
    public void setWidth(float width) {
        super.setWidth(width);
        relayout();
    }

    private void relayout() {
        placements.clear();
        lastVisibilityState.clear();
        float availableWidth = Math.max(width, 1.0f);
        columnWidth = (availableWidth - columnSpacing) / 2.0f;
        boolean forceSingleColumn = false;

        if (columnWidth < MIN_DOUBLE_COLUMN_WIDTH) {
            columnWidth = availableWidth;
            forceSingleColumn = true;
        }

        float leftColumnHeight = 0.0f;
        float rightColumnHeight = 0.0f;

        for (Module module : modules) {
            List<Value> values = valueProvider != null
                    ? valueProvider.apply(module)
                    : Collections.emptyList();

            for (Value value : values) {
                lastVisibilityState.add(value != null && value.isVisible());
            }

            ModulePanel panel = new ModulePanel(0.0f, 0.0f, columnWidth, module, values);
            PanelPlacement placement = new PanelPlacement(panel);

            if (forceSingleColumn || leftColumnHeight <= rightColumnHeight) {
                placement.offsetX = 0.0f;
                placement.offsetY = leftColumnHeight;
                leftColumnHeight += panel.getHeight() + rowSpacing;
            } else {
                placement.offsetX = columnWidth + columnSpacing;
                placement.offsetY = rightColumnHeight;
                rightColumnHeight += panel.getHeight() + rowSpacing;
            }

            placements.add(placement);
        }

        this.height = forceSingleColumn
                ? leftColumnHeight
                : Math.max(leftColumnHeight, rightColumnHeight);

        placements.sort((a, b) -> Float.compare(a.offsetY, b.offsetY));
    }

    @Override
    public void render(int mouseX, int mouseY, float partialTick) {
        if (!visible) return;

        boolean visibilityChanged = false;
        int index = 0;
        for (Module module : modules) {
            List<Value> values = valueProvider != null ? valueProvider.apply(module) : Collections.emptyList();
            for (Value value : values) {
                boolean currentVis = value != null && value.isVisible();
                if (index >= lastVisibilityState.size() || lastVisibilityState.get(index) != currentVis) {
                    visibilityChanged = true;
                    break;
                }
                index++;
            }
            if (visibilityChanged) break;
        }

        if (visibilityChanged) {
            relayout();
        }

        final float cullingMargin = 32.0f;
        float visibleTop = Float.isFinite(clipTop) ? clipTop - cullingMargin : Float.NEGATIVE_INFINITY;
        float visibleBottom = Float.isFinite(clipBottom) ? clipBottom + cullingMargin : Float.POSITIVE_INFINITY;

        for (int i = placements.size() - 1; i >= 0; i--) {
            PanelPlacement placement = placements.get(i);
            ModulePanel panel = placement.panel;
            float panelX = x + placement.offsetX;
            float panelY = y + placement.offsetY;
            panel.setX(panelX);
            panel.setY(panelY);
            panel.setClipBounds(clipTop, clipBottom);

            float panelBottom = panelY + panel.getHeight();
            if (panelBottom < visibleTop || panelY > visibleBottom) {
                continue;
            }
            panel.render(mouseX, mouseY, partialTick);
        }
    }

    private boolean passToChildren(MouseHandler handler) {
        for (int i = 0; i < placements.size(); i++) {
            ModulePanel panel = placements.get(i).panel;
            if (handler.handle(panel)) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected boolean onMouseClicked(double mouseX, double mouseY, int button) {
        return passToChildren(panel -> panel.mouseClicked(mouseX, mouseY, button));
    }

    @Override
    protected boolean onMouseReleased(double mouseX, double mouseY, int button) {
        return passToChildren(panel -> panel.mouseReleased(mouseX, mouseY, button));
    }

    @Override
    protected boolean onMouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        return passToChildren(panel -> panel.mouseDragged(mouseX, mouseY, button, deltaX, deltaY));
    }

    @Override
    protected boolean onMouseScrolled(double mouseX, double mouseY, double delta) {
        return passToChildren(panel -> panel.mouseScrolled(mouseX, mouseY, delta));
    }

    @FunctionalInterface
    private interface MouseHandler {
        boolean handle(ModulePanel panel);
    }

    private static class PanelPlacement {
        final ModulePanel panel;
        float offsetX;
        float offsetY;

        PanelPlacement(ModulePanel panel) {
            this.panel = panel;
        }
    }
}
