package com.eastern.module;

import com.eastern.event.impl.ModuleToggleEvent;
import com.eastern.module.value.Value;
import com.eastern.util.IMinecraft;
import com.eastern.util.animation.Easing;
import com.eastern.util.animation.EasingAnimation;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter

///module 基类
public abstract class Module implements IMinecraft {
    private final EasingAnimation animation = new EasingAnimation(Easing.EASE_OUT_QUART, 300);
    private final List<Value> values = new ArrayList<>();
    private final String name;
    private final Category category;
    private String suffix = "";
    private boolean enabled;
    private boolean hidden;
    private int key = -1;

    public Module(String name, Category category) {
        this.name = name;
        this.category = category;
    }

    public void toggle() {
        setEnabled(!isEnabled());
    }

    public void setEnabled(boolean enabled) {
        if (this.enabled != enabled) {
            this.enabled = enabled;
            if (enabled) {
                // 模块开关 = 挂/摘事件监听，逻辑全在事件回调里跑
                instance.getEventManager().register(this);
                onEnable();
            } else {
                instance.getEventManager().unregister(this);
                onDisable();
            }
            instance.getEventManager().call(new ModuleToggleEvent(this, enabled));
        }
    }

    public void onEnable() {}
    public void onDisable() {}

    public <T extends Module> T getModule(Class<T> clazz) {
        return instance.getModuleManager().getModule(clazz);
    }
}
