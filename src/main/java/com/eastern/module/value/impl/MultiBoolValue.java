package com.eastern.module.value.impl;

import com.eastern.module.value.Value;
import lombok.Getter;

import java.util.List;
import java.util.function.Supplier;

@Getter
public final class MultiBoolValue extends Value {
    private final List<BoolValue> values;

    public MultiBoolValue(String name, Supplier<Boolean> visible, BoolValue... values) {
        super(name, visible);
        this.values = List.of(values);
        // 子项 visible 联动组（样式切换时整组隐藏，UI 展开子项后无需逐项判断）
        for (BoolValue v : values) v.setVisible(visible);
    }

    public MultiBoolValue(String name, BoolValue... values) {
        this(name, () -> true, values);
    }

    public boolean isEnabled(String name) {
        return this.values.stream()
                .anyMatch(bool -> bool.getName().equalsIgnoreCase(name) && bool.getValue());
    }

    public void setValue(String name, boolean state) {
        this.values.stream()
                .filter(bool -> bool.getName().equalsIgnoreCase(name))
                .findFirst()
                .ifPresent(bool -> bool.setValue(state));
    }
}