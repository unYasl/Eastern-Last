package com.eastern.util.rotation;

public enum Priority {
    Lowest(-1),
    Lower(0),
    Normal(1),
    High(2),
    Highest(3);

    public final int value;

    Priority(int value) {
        this.value = value;
    }
}
