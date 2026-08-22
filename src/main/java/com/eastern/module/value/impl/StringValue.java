package com.eastern.module.value.impl;

import com.eastern.module.value.Value;

import java.util.function.Supplier;

public class StringValue extends Value {
    private String value;

    public StringValue(String name, String value) {
        super(name, () -> true);
        this.value = value;
    }

    public StringValue(String name, String value, Supplier<Boolean> visible) {
        super(name, visible);
        this.value = value;
    }

    public String getValue() {
        return value;
    }

    public void setValue(String value) {
        this.value = value;
    }
}