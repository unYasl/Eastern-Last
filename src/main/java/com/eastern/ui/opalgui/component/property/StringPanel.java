package com.eastern.ui.opalgui.component.property;

import com.eastern.module.value.impl.StringValue;
import com.eastern.ui.opalgui.OpalDraw;
import com.eastern.util.IMinecraft;

public final class StringPanel extends PropertyPanel implements IMinecraft {

    private final StringValue stringValue;
    private boolean focused;
    private int cursor;

    public StringPanel(StringValue value) {
        super(value);
        this.stringValue = value;
    }

    @Override
    public void render(int mouseX, int mouseY, float delta) {
        setHeight(26);
        super.render(mouseX, mouseY, delta);

        OpalDraw.text(stringValue.getName(), x + 5, y + 8.5F, 7, 0xffffffff, false);

        OpalDraw.drawRoundedRect(x + 5, y + 13, width - 10, 10, 2.5F, 0xff191919);
        OpalDraw.drawOutline(x + 5, y + 13, width - 10, 10, 2.5F, 1.5F, OpalDraw.color(0xff505050));

        String value = stringValue.getValue() == null ? "" : stringValue.getValue();
        cursor = Math.min(cursor, value.length());

        OpalDraw.scissor(x + 6, y + 13, width - 12, 10, () -> {
            if (!value.isEmpty()) {
                OpalDraw.text(value, x + 7, y + 20, 7, OpalDraw.opacity(0xffffffff, 0.75F), false);
            }
            if (focused && mc.player != null && mc.player.age % 20 > 8) {
                float caretX = x + 7.5F + OpalDraw.textWidth(value.substring(0, cursor), 7, false);
                OpalDraw.drawRect(caretX, y + 20 - 5.5F, 0.5F, 7, 0xffffffff);
            }
        });
    }

    @Override
    public void mouseClicked(double mouseX, double mouseY, int button) {
        focused = button == 0 && isHovering(mouseX, mouseY);
        if (focused) {
            cursor = stringValue.getValue() == null ? 0 : stringValue.getValue().length();
        }
    }

    @Override
    public void keyPressed(int key) {
        if (!focused) return;
        String value = stringValue.getValue() == null ? "" : stringValue.getValue();
        switch (key) {
            case 259 -> {
                if (cursor > 0) {
                    stringValue.setValue(value.substring(0, cursor - 1) + value.substring(cursor));
                    cursor--;
                }
            }
            case 261 -> {
                if (cursor < value.length()) {
                    stringValue.setValue(value.substring(0, cursor) + value.substring(cursor + 1));
                }
            }
            case 263 -> cursor = Math.max(0, cursor - 1);
            case 262 -> cursor = Math.min(value.length(), cursor + 1);
            case 256, 257 -> focused = false;
        }
    }

    @Override
    public void charTyped(int codepoint) {
        if (!focused || codepoint < 32) return;
        String value = stringValue.getValue() == null ? "" : stringValue.getValue();
        cursor = Math.min(cursor, value.length());
        stringValue.setValue(value.substring(0, cursor) + Character.toString(codepoint) + value.substring(cursor));
        cursor++;
    }
}
