package com.eastern.module;

import com.eastern.Eastern;
import com.eastern.event.base.annotation.EventTarget;
import com.eastern.event.impl.KeyInputEvent;
import com.eastern.module.impl.combat.Aura;
import com.eastern.module.impl.combat.AutoClicker;
import com.eastern.module.impl.combat.SuperKnockback;
import com.eastern.module.impl.combat.Velocity;
import com.eastern.module.impl.exploits.Disabler;
import com.eastern.module.impl.exploits.Regen;

import com.eastern.module.impl.hud.ArrayListModule;
import com.eastern.module.impl.hud.MusicHudModule;
import com.eastern.module.impl.hud.PotionHudModule;
import com.eastern.module.impl.hud.ScaffoldCounterModule;
import com.eastern.module.impl.hud.ScoreboardModule;
import com.eastern.module.impl.hud.SessionInfoModule;
import com.eastern.module.impl.hud.SpotifyModule;
import com.eastern.module.impl.hud.TargetHudModule;
import com.eastern.module.impl.hud.UHCPlayerListModule;
import com.eastern.module.impl.hud.WatermarkModule;
import com.eastern.module.impl.hud.notification.NotificationModule;

import com.eastern.module.impl.move.*;
import com.eastern.module.impl.player.*;
import com.eastern.module.impl.render.*;

import com.eastern.module.impl.world.Scaffold;
import com.eastern.module.impl.world.WorldTweaks;
import com.eastern.module.value.Value;
import com.eastern.util.IMinecraft;
import lombok.Getter;

import java.lang.reflect.Field;
import java.util.*;

@Getter
public class ModuleManager implements IMinecraft {
    private final Map<String, Module> moduleMap = new LinkedHashMap<>();

    public ModuleManager() {
        instance.getEventManager().register(this);

        addModules(
                new HUD(),
                new ClickGui(),

                new ArrayListModule(),
                new NotificationModule(),
                new WatermarkModule(),
                new PotionHudModule(),
                new MusicHudModule(),
                new TargetHudModule(),
                new ScaffoldCounterModule(),
                new SessionInfoModule(),
                new ScoreboardModule(),
                new SpotifyModule(),
                new UHCPlayerListModule(),

                new WorldTweaks(),
                new AntiBot(),
                new Aura(),
                new AutoClicker(),
                new Velocity(),

                new SuperKnockback(),
                new Targets(),
                new Teams(),
                new Disabler(),

                new DamageTint(),

                new ChestStealer(),
                new InventoryManager(),
                new AutoArmor(),
                new LightningTracker(),
                new Regen(),


                new Brightness(),
                new NoHurtCam(),
                new GappleIndicator(),
                new ItemPhysics(),
                new KeepSprint(),
                new NoJumpDelay(),
                new NoSlow(),
                new ESP(),
                new MoreParticles(),
                new Sprint(),
                new Scaffold(),
                new MotionCamera(),
                new MotionBlur()
        );

        sortModules();
    }

    public void addModules(Module... modulesArray) {
        for (Module module : modulesArray) {
            reflectModuleValues(module);
            moduleMap.put(module.getClass().getSimpleName(), module);
        }
    }

    private void reflectModuleValues(Module module) {
        try {
            Class<?> clazz = module.getClass();
            while (clazz != null && clazz != Object.class) {
                for (Field field : clazz.getDeclaredFields()) {
                    if (Value.class.isAssignableFrom(field.getType())) {
                        field.setAccessible(true);
                        Object valueObject = field.get(module);
                        if (valueObject != null) {
                            module.getValues().add((Value) valueObject);
                        }
                    }
                }
                clazz = clazz.getSuperclass();
            }
        } catch (Exception e) {
            Eastern.logger.debug(e.getMessage());
        }
    }

    private void sortModules() {
        List<Module> moduleList = new ArrayList<>(moduleMap.values());
        moduleList.sort(Comparator.comparing(Module::getName));
        moduleMap.clear();
        for (Module module : moduleList) {
            moduleMap.put(module.getClass().getSimpleName(), module);
        }
    }

    public <T extends Module> T getModule(Class<T> clazz) {
        return clazz.cast(moduleMap.get(clazz.getSimpleName()));
    }

    /** 按分类取模块（Nitro ClickGUI PanelComponent 用，保持注册顺序） */
    public List<Module> getModulesByCategory(Category category) {
        List<Module> result = new ArrayList<>();
        for (Module module : moduleMap.values()) {
            if (module.getCategory() == category) {
                result.add(module);
            }
        }
        return result;
    }

    public Module getModuleByName(String name) {
        for (Module module : moduleMap.values()) {
            if (module.getName().equalsIgnoreCase(name)) {
                return module;
            }
        }
        return null;
    }

    @EventTarget
    private void onKeyInput(KeyInputEvent event) {
        if (event.getKey() == 0 || mc.currentScreen != null) return;

        for (Module module : moduleMap.values()) {
            if (module.getKey() == event.getKey()) {
                module.toggle();
            }
        }
    }
}