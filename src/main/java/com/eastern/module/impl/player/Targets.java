package com.eastern.module.impl.player;

import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.module.value.impl.MultiBoolValue;
import lombok.Getter;

@Getter
public class Targets extends Module {
    private final MultiBoolValue target = new MultiBoolValue("Target",
            new BoolValue("Player", true),
            new BoolValue("Dead", false),
            new BoolValue("Villager", false),
            new BoolValue("Invisible", false),
            new BoolValue("Mob", false),
            new BoolValue("Animal", false)
    );

    public Targets() {
        super("Targets", Category.Player);
        setEnabled(true);
    }

    @Override
    public void onDisable() {
        setEnabled(true);
    }
}
