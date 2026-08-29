package com.eastern.ui.staraingui.components;

import com.eastern.module.Module;
import com.eastern.module.value.Value;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.module.value.impl.ColorValue;
import com.eastern.module.value.impl.ModeValue;
import com.eastern.module.value.impl.NumberValue;
import com.eastern.ui.staraingui.GlassmorphismColors;
import com.eastern.ui.staraingui.StarainDraw;
import com.eastern.ui.staraingui.StarainFonts;
import io.github.humbleui.skija.Font;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static com.eastern.ui.staraingui.GlassmorphismColors.BACKGROUND;


public class ModulePanel extends Component {
    private static final float SLIDER_MAX_WIDTH = 88.0f;
    private static final float DROPDOWN_MAX_WIDTH = 72.0f;
    private final Module module;
    private final List<Value> values;
    private final List<SettingItem> settingItems = new ArrayList<>();
    private final List<Runnable> syncTasks = new ArrayList<>();
    private final float titleFontSize = 0.3f;
    private final float titleSpacing = 2.0f;
    private final float blockCornerRadius = 7.0f;
    private final float blockPadding = 4.0f;
    private final float itemSpacing = 1.0f;
    private float bodyHeight = 0.0f;
    private boolean layoutDirty = true;

    public ModulePanel(float x, float y, float width, Module module, List<Value> values) {
        super(x, y, width, 0.0f);
        this.module = module;
        this.values = values != null ? values : Collections.emptyList();
        buildItems();
    }

    @Override
    public void setWidth(float width) {
        super.setWidth(width);
        buildItems();
    }

    @Override
    public void setX(float x) {
        super.setX(x);
        markLayoutDirty();
    }

    @Override
    public void setY(float y) {
        super.setY(y);
        markLayoutDirty();
    }

    private void buildItems() {
        settingItems.clear();
        syncTasks.clear();

        float innerWidth = Math.max(80.0f, width - blockPadding * 2.0f);


        Toggle moduleToggle = new Toggle(0.0f, 0.0f, module.isEnabled(), module::setEnabled);
        SettingItem enabledItem = new SettingItem(0.0f, 0.0f, innerWidth, "Enabled", moduleToggle);
        float enabledLabelWidth = Math.min(innerWidth * 0.43f, 112.0f);
        enabledItem.setLabelWidth(enabledLabelWidth);
        enabledItem.setControlWidth(Math.max(innerWidth - enabledLabelWidth - 8.0f, 80.0f));
        settingItems.add(enabledItem);
        syncTasks.add(() -> moduleToggle.setValue(module.isEnabled()));

        for (Value value : values) {
            if (value == null || !value.isVisible()) continue;

            Component control = createControl(innerWidth, value);
            if (control == null) continue;

            SettingItem item = new SettingItem(0.0f, 0.0f, innerWidth,
                    (control instanceof Slider || control instanceof ColorPicker) ? "" : value.getName(), control);
            float computedLabelWidth = Math.min(innerWidth * 0.42f, 110.0f);
            item.setLabelWidth(computedLabelWidth);
            float available = Math.max(innerWidth - computedLabelWidth - 8.0f, 72.0f);
            if (control instanceof Slider || control instanceof ColorPicker) {
                item.setFullWidthControl(true);
                item.setControlWidth(innerWidth);
            } else if (control instanceof Dropdown) {
                item.setControlWidth(Math.min(available, DROPDOWN_MAX_WIDTH));
            } else {
                item.setControlWidth(available);
            }
            settingItems.add(item);
        }

        bodyHeight = blockPadding * 2.0f;
        for (int i = 0; i < settingItems.size(); i++) {
            bodyHeight += settingItems.get(i).getItemHeight();
            if (i < settingItems.size() - 1) {
                bodyHeight += itemSpacing;
            }
        }

        height = getTitleHeight() + titleSpacing + bodyHeight;
        markLayoutDirty();
    }

    private Component createControl(float innerWidth, Value value) {
        if (value instanceof BoolValue boolVal) {
            Toggle toggle = new Toggle(0.0f, 0.0f, boolVal.getValue(), boolVal::setValue);
            syncTasks.add(() -> toggle.setValue(boolVal.getValue()));
            return toggle;
        }

        if (value instanceof NumberValue numVal) {
            float sliderWidth = innerWidth;
            Slider slider = new Slider(0.0f, 0.0f, sliderWidth,
                    numVal.getMin(), numVal.getMax(), numVal.getValue(), numVal::setValue);
            slider.setStep(numVal.getInc());
            slider.setLabel(value.getName());
            syncTasks.add(() -> slider.setValue(numVal.getValue()));
            return slider;
        }

        if (value instanceof ModeValue modeVal) {
            List<String> options = modeVal.getModes() != null ? Arrays.asList(modeVal.getModes()) : Collections.emptyList();
            float dropdownWidth = Math.min(innerWidth * 0.28f, DROPDOWN_MAX_WIDTH);
            Dropdown dropdown = new Dropdown(0.0f, 0.0f,
                    dropdownWidth, 18.0f,
                    modeVal.getValue(),
                    options);
            dropdown.setOnValueChanged(modeVal::setValue);
            syncTasks.add(() -> dropdown.setSelectedValue(modeVal.getValue()));
            return dropdown;
        }

        if (value instanceof ColorValue colVal) {
            ColorPicker picker = new ColorPicker(0.0f, 0.0f, innerWidth, colVal.getName(), colVal.getValue(), colVal::setValue);
            syncTasks.add(() -> picker.setColor(colVal.getValue()));
            return picker;
        }

        return null;
    }

    private float getTitleHeight() {
        if (module == null) return 0.0f;
        String displayName = module.getName() != null && !module.getName().isEmpty() ? module.getName() : " ";
        Font f = StarainFonts.getRegular(titleFontSize * 32.0f);
        return StarainDraw.getTextBounds(displayName, f).getHeight();
    }

    private void layoutItems() {
        float currentY = y + getTitleHeight() + titleSpacing + blockPadding;
        float startX = x + blockPadding;
        float innerWidth = Math.max(90.0f, width - blockPadding * 2.0f);

        for (SettingItem item : settingItems) {
            item.setX(startX);
            item.setY(currentY);
            item.setWidth(innerWidth);
            currentY += item.getItemHeight() + itemSpacing;
        }
    }

    private void ensureLayout() {
        if (!layoutDirty) return;
        layoutItems();
        layoutDirty = false;
    }

    private void markLayoutDirty() {
        layoutDirty = true;
    }

    private void syncControlStates() {
        for (Runnable task : syncTasks) {
            task.run();
        }
    }

    @Override
    public void render(int mouseX, int mouseY, float partialTick) {
        if (!visible) return;

        syncControlStates();
        ensureLayout();

        float titleHeight = getTitleHeight();
        if (module != null) {
            String displayName = module.getName() != null && !module.getName().isEmpty() ? module.getName() : " ";
            Font f = StarainFonts.getRegular(titleFontSize * 32.0f);
            StarainDraw.drawText(displayName, x, y - 1, GlassmorphismColors.TEXT_PRIMARY, f);
        }

        float blockY = y + titleHeight + titleSpacing;
        StarainDraw.drawRoundedRect(x, blockY, width, bodyHeight, blockCornerRadius, BACKGROUND);
        StarainDraw.drawShadow(x, blockY, width, bodyHeight, blockCornerRadius);

        final float itemCullMargin = 24.0f;
        float visibleTop = Float.isFinite(clipTop) ? clipTop - itemCullMargin : Float.NEGATIVE_INFINITY;
        float visibleBottom = Float.isFinite(clipBottom) ? clipBottom + itemCullMargin : Float.POSITIVE_INFINITY;

        for (int i = settingItems.size() - 1; i >= 0; i--) {
            SettingItem item = settingItems.get(i);
            item.setClipBounds(clipTop, clipBottom);
            float itemTop = item.getY();
            float itemBottom = itemTop + item.getItemHeight();
            if (itemBottom < visibleTop || itemTop > visibleBottom) {
                continue;
            }
            item.render(mouseX, mouseY, partialTick);
        }
    }

    @Override
    protected boolean onMouseClicked(double mouseX, double mouseY, int button) {
        ensureLayout();

        SettingItem openDropdownItem = null;
        for (SettingItem item : settingItems) {
            if (item.getControl() instanceof Dropdown dropdown) {
                if (dropdown.isOpen()) {
                    openDropdownItem = item;
                    break;
                }
            }
        }

        if (openDropdownItem != null && openDropdownItem.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }

        for (SettingItem item : settingItems) {
            if (item == openDropdownItem) continue;
            if (item.mouseClicked(mouseX, mouseY, button)) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected boolean onMouseReleased(double mouseX, double mouseY, int button) {
        ensureLayout();
        for (SettingItem item : settingItems) {
            if (item.mouseReleased(mouseX, mouseY, button)) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected boolean onMouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        ensureLayout();
        for (SettingItem item : settingItems) {
            if (item.mouseDragged(mouseX, mouseY, button, deltaX, deltaY)) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected boolean onMouseScrolled(double mouseX, double mouseY, double delta) {
        for (SettingItem item : settingItems) {
            if (item.mouseScrolled(mouseX, mouseY, delta)) {
                return true;
            }
        }
        return false;
    }
}
