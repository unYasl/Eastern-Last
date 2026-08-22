package com.eastern.module.value;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

import java.util.function.Supplier;

@Getter
@AllArgsConstructor(access = AccessLevel.PROTECTED)
public abstract class Value {
    private final String name;
    /** 显示条件（可后设：MultiBoolValue 子项联动组的 visible） */
    @Setter
    private Supplier<Boolean> visible;

    public final boolean isVisible() {
        return Boolean.TRUE.equals(this.visible.get());
    }
}