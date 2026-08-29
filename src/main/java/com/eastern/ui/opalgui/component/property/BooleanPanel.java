package com.eastern.ui.opalgui.component.property;

import com.eastern.module.value.impl.BoolValue;
import com.eastern.ui.opalgui.OpalTheme;
import com.eastern.ui.opalgui.component.ToggleSwitch;
import com.eastern.ui.opalgui.OpalDraw;

public final class BooleanPanel extends PropertyPanel {

    private final BoolValue boolValue;
    private final ToggleSwitch toggleSwitch;

    public BooleanPanel(BoolValue value) {
        super(value);
        this.boolValue = value;
        this.toggleSwitch = new ToggleSwitch(boolValue::toggle, boolValue::getValue);
    }

    @Override
    public void init() {
        toggleSwitch.reset();
    }

    @Override
    public void render(int mouseX, int mouseY, float delta) {
        super.render(mouseX, mouseY, delta);

        OpalDraw.text(boolValue.getName(), x + 5, y + 10.5F, 7, 0xffffffff, false);

        toggleSwitch.setBoxColors(OpalTheme.first(), 0xff3c3c3c);
        toggleSwitch.render(x + width - 22, y + 3.8F, 0.85F);
    }

    @Override
    public void mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            toggleSwitch.mouseClicked(x, y, width, height, mouseX, mouseY);
        }
    }
}
