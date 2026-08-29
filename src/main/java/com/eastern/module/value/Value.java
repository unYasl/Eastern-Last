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

    @Setter
    private Supplier<Boolean> visible;

    public final boolean isVisible() {
        return Boolean.TRUE.equals(this.visible.get());
    }
}