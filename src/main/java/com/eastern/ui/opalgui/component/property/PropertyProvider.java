package com.eastern.ui.opalgui.component.property;

import com.eastern.module.Module;
import com.eastern.module.value.Value;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.module.value.impl.ColorValue;
import com.eastern.module.value.impl.ModeValue;
import com.eastern.module.value.impl.NumberValue;
import com.eastern.module.value.impl.StringValue;
import com.eastern.ui.opalgui.OpalDraw;
import com.eastern.ui.opalgui.OpalTheme;
import com.eastern.ui.opalgui.component.OpalComponent;
import lombok.Getter;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

public final class PropertyProvider extends OpalComponent {

    private static final int PROPERTY_BG = 0xff000000;
    private static final float PROPERTY_BG_OPACITY = 0.25F;

    private final List<PropertyPanel> propertyPanels = new ArrayList<>();
    private final Module module;
    private final BooleanSupplier expanded;
    private final BooleanSupplier lastModule;

    @Getter
    private float extraHeight;

    public PropertyProvider(Module module, BooleanSupplier expanded, BooleanSupplier lastModule) {
        this.module = module;
        this.expanded = expanded;
        this.lastModule = lastModule;
        for (Value value : module.getValues()) {
            PropertyPanel panel = create(value);
            if (panel != null) {
                propertyPanels.add(panel);
            }
        }
    }

    public static PropertyPanel create(Value value) {
        if (value instanceof BoolValue boolValue) return new BooleanPanel(boolValue);
        if (value instanceof NumberValue numberValue) return new NumberPanel(numberValue);
        if (value instanceof ModeValue modeValue) return new ModePanel(modeValue);
        if (value instanceof ColorValue colorValue) return new ColorPanel(colorValue);
        if (value instanceof StringValue stringValue) return new StringPanel(stringValue);
        return null;
    }

    public boolean isHasProperties() {
        return module.getValues().stream().anyMatch(Value::isVisible);
    }

    private boolean isClosed() {
        return !expanded.getAsBoolean();
    }

    @Override
    public void init() {
        if (isClosed()) return;
        propertyPanels.forEach(PropertyPanel::init);
    }

    @Override
    public void close() {
        if (isClosed()) return;
        propertyPanels.forEach(PropertyPanel::close);
    }

    @Override
    public void render(int mouseX, int mouseY, float delta) {
        if (isClosed()) return;

        float total = 0f;
        int lastVisibleIndex = -1;
        for (int i = 0; i < propertyPanels.size(); i++) {
            PropertyPanel panel = propertyPanels.get(i);
            if (panel.isHidden()) continue;
            total += panel.getHeight();
            lastVisibleIndex = i;
        }


        if (total > 0f) {
            int bg = OpalDraw.opacity(PROPERTY_BG, PROPERTY_BG_OPACITY);
            boolean roundBottom = lastModule != null && lastModule.getAsBoolean();
            if (roundBottom) {
                OpalDraw.drawRoundedRectVarying(x, y, width, total, 0, 0, OpalTheme.radius(), OpalTheme.radius(), bg);
            } else {
                OpalDraw.drawRect(x, y, width, total, bg);
            }
        }

        float offset = 0;
        for (int i = 0; i < propertyPanels.size(); i++) {
            PropertyPanel panel = propertyPanels.get(i);
            if (panel.isHidden()) continue;

            panel.setX(x);
            panel.setY(y + offset);
            panel.setWidth(width);
            panel.setLastProperty(lastModule != null && lastModule.getAsBoolean() && i == lastVisibleIndex);

            panel.render(mouseX, mouseY, delta);

            offset += panel.getHeight();
        }

        this.extraHeight = offset;
    }

    @Override
    public void mouseClicked(double mouseX, double mouseY, int button) {
        if (isClosed()) return;
        for (PropertyPanel panel : propertyPanels) {
            if (!panel.isHidden()) panel.mouseClicked(mouseX, mouseY, button);
        }
    }

    @Override
    public void mouseReleased(double mouseX, double mouseY, int button) {
        if (isClosed()) return;
        for (PropertyPanel panel : propertyPanels) {
            if (!panel.isHidden()) panel.mouseReleased(mouseX, mouseY, button);
        }
    }

    @Override
    public void mouseScrolled(double mouseX, double mouseY, double verticalAmount) {
        if (isClosed()) return;
        for (PropertyPanel panel : propertyPanels) {
            if (!panel.isHidden()) panel.mouseScrolled(mouseX, mouseY, verticalAmount);
        }
    }

    @Override
    public void keyPressed(int key) {
        if (isClosed()) return;
        propertyPanels.forEach(panel -> panel.keyPressed(key));
    }

    @Override
    public void charTyped(int codepoint) {
        if (isClosed()) return;
        propertyPanels.forEach(panel -> panel.charTyped(codepoint));
    }
}
