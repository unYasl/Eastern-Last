package com.eastern.ui.opalgui.component.property;

import com.eastern.module.value.Value;
import com.eastern.ui.opalgui.component.OpalComponent;

public abstract class PropertyPanel extends OpalComponent {

    protected static final int DEFAULT_HEIGHT = 17;

    protected final Value value;
    protected boolean lastProperty;

    public PropertyPanel(Value value) {
        this.value = value;
        setHeight(DEFAULT_HEIGHT);
    }

    @Override
    public void render(int mouseX, int mouseY, float delta) {


    }

    public void setLastProperty(boolean lastProperty) {
        this.lastProperty = lastProperty;
    }

    public boolean isHidden() {
        return !value.isVisible();
    }
}
