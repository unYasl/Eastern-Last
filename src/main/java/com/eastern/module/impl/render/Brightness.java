package com.eastern.module.impl.render;

import com.eastern.event.base.annotation.EventTarget;
import com.eastern.event.impl.UpdateEvent;
import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.module.value.impl.ModeValue;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;

// 亮屏：Effects 模式给自己续夜视 + 拉伽马，关掉时清掉夜视
public class Brightness extends Module {
    private final ModeValue mode = new ModeValue("Mode", "Effects", "Effects", "Gamma");

    public Brightness() {
        super("Brightness", Category.Render);
    }

    @Override
    public void onDisable() {
        if (mc.player == null) return;

        if (mc.player.hasStatusEffect(StatusEffects.NIGHT_VISION)) {
            mc.player.removeStatusEffect(StatusEffects.NIGHT_VISION);
        }

        if (mode.is("Gamma")) {
            mc.options.getGamma().setValue(0.5);
        }
    }

    @EventTarget
    public void onUpdate(UpdateEvent event) {
        if (mc.player == null) return;

        setSuffix(mode.getValue());
        switch (mode.getValue()) {
            case "Effects" -> {
                mc.options.getGamma().setValue(0.5);
                mc.player.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 1000000000, 0, false, false, false));
            }

            case "Gamma" -> {
                if (mc.player.hasStatusEffect(StatusEffects.NIGHT_VISION)) {
                    mc.player.removeStatusEffect(StatusEffects.NIGHT_VISION);
                }

                if (mc.options.getGamma().getValue() < 1.0) {
                    mc.options.getGamma().setValue(1.0);
                }
            }
        }
    }
}