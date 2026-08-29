package com.eastern.config.impl;

import com.eastern.Eastern;
import com.eastern.config.Config;
import com.eastern.module.impl.hud.HUDModule;
import com.eastern.module.impl.render.ClickGui;
import com.eastern.module.Module;
import com.eastern.module.value.Value;
import com.eastern.module.value.impl.*;
import com.google.gson.*;

// 模块配置的 JSON 格式：开关/按键/数值/HUD 位置全序列化进来，读的时候逐个还原
public final class ModuleConfig extends Config {
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();

    public ModuleConfig() {
        this("Default");
    }

    public ModuleConfig(final String name) {
        super(name);
    }

    @Override
    public void save() {
        try {
            final JsonObject jsonObject = new JsonObject();

            for (Module module : instance.getModuleManager().getModuleMap().values()) {
                final JsonObject moduleObject = new JsonObject();
                moduleObject.addProperty("enabled", module.isEnabled());
                moduleObject.addProperty("key", module.getKey());

                if (module instanceof HUDModule hudMod) {
                    moduleObject.addProperty("percentX", hudMod.getXRatio());
                    moduleObject.addProperty("percentY", hudMod.getYRatio());
                    moduleObject.addProperty("scale", hudMod.getScale());
                }


                if (module instanceof ClickGui clickGuiMod
                        && clickGuiMod.getLayoutData() != null
                        && !clickGuiMod.getLayoutData().isBlank()) {
                    moduleObject.addProperty("layout", clickGuiMod.getLayoutData());
                }

                if (!module.getValues().isEmpty()) {
                    moduleObject.add("values", this.serializeValues(module));
                }
                jsonObject.add(module.getName(), moduleObject);
            }

            this.writeJsonUtf8(this.gson.toJson(jsonObject));
        } catch (final Exception exception) {
            Eastern.logger.debug("Failed to save config: {}. Error: {}", this.getName(), exception.getMessage());
        }
    }

    @Override
    public void load() {
        final String content = this.readJsonUtf8();
        if (content == null) return;

        try {
            final JsonElement jsonElement = JsonParser.parseString(content);
            if (jsonElement == null || !jsonElement.isJsonObject()) {
                return;
            }
            final JsonObject jsonObject = jsonElement.getAsJsonObject();

            for (final Module module : instance.getModuleManager().getModuleMap().values()) {
                if (!jsonObject.has(module.getName())) {
                    continue;
                }

                final JsonObject moduleObject = jsonObject.getAsJsonObject(module.getName());
                this.deserializeModule(module, moduleObject);
            }
        } catch (final Exception exception) {
            Eastern.logger.debug("Failed to load config: {}. Error: {}", this.getName(), exception.getMessage());
        }
    }

    private JsonObject serializeValues(final Module module) {
        final JsonObject valuesObject = new JsonObject();
        for (final Value value : module.getValues()) {
            switch (value) {
                case BoolValue bool -> valuesObject.addProperty(bool.getName(), bool.getValue());
                case NumberValue num -> valuesObject.addProperty(num.getName(), num.getValue());
                case ModeValue mode -> valuesObject.addProperty(mode.getName(), mode.getValue());
                case ColorValue color -> valuesObject.addProperty(color.getName(), color.getValue().getRGB());
                case StringValue str -> valuesObject.addProperty(str.getName(), str.getValue());
                case MultiBoolValue multi -> {
                    final JsonObject multiObject = new JsonObject();
                    for (final BoolValue child : multi.getValues()) {
                        multiObject.addProperty(child.getName(), child.getValue());
                    }
                    valuesObject.add(multi.getName(), multiObject);
                }
                default -> {}
            }
        }
        return valuesObject;
    }

    private void deserializeModule(final Module module, final JsonObject moduleObject) {
        if (moduleObject.has("enabled")) {
            final boolean shouldEnable = moduleObject.get("enabled").getAsBoolean();
            if (shouldEnable != module.isEnabled()) {
                module.toggle();
            }
        }

        if (moduleObject.has("key")) {
            module.setKey(moduleObject.get("key").getAsInt());
        }

        if (module instanceof HUDModule hudMod) {
            if (moduleObject.has("percentX")) {
                hudMod.setPositionRatio(
                    moduleObject.get("percentX").getAsFloat(),
                    hudMod.getYRatio()
                );
            }
            if (moduleObject.has("percentY")) {
                hudMod.setPositionRatio(
                    hudMod.getXRatio(),
                    moduleObject.get("percentY").getAsFloat()
                );
            }
            if (moduleObject.has("scale")) {
                hudMod.setScale(moduleObject.get("scale").getAsFloat());
            }
        }


        if (module instanceof ClickGui clickGuiMod && moduleObject.has("layout")) {
            try {
                final String layout = moduleObject.get("layout").getAsString();
                if (layout != null && !layout.isBlank()) {
                    clickGuiMod.setLayoutData(layout);
                }
            } catch (final Exception ignored) {
            }
        }

        if (moduleObject.has("values") && !module.getValues().isEmpty()) {
            final JsonObject valuesObject = moduleObject.getAsJsonObject("values");
            for (final Value value : module.getValues()) {
                if (!valuesObject.has(value.getName())) {
                    continue;
                }
                final JsonElement element = valuesObject.get(value.getName());
                try {
                    switch (value) {
                        case BoolValue bool -> bool.setValue(element.getAsBoolean());
                        case NumberValue num -> num.setValue(element.getAsFloat());
                        case ModeValue mode -> mode.setValue(element.getAsString());
                        case ColorValue color -> color.setValue(new java.awt.Color(element.getAsInt()));
                        case StringValue str -> str.setValue(element.getAsString());
                        case MultiBoolValue multi when element.isJsonObject() -> {
                            final JsonObject multiObject = element.getAsJsonObject();
                            for (final BoolValue child : multi.getValues()) {
                                if (multiObject.has(child.getName())) {
                                    child.setValue(multiObject.get(child.getName()).getAsBoolean());
                                }
                            }
                        }
                        default -> {}
                    }
                } catch (final Exception exception) {
                    Eastern.logger.debug("Failed to load value {}: {}", value.getName(), exception.getMessage());
                }
            }
        }
    }
}