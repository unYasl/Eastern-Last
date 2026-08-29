package com.eastern.config;

import com.eastern.config.impl.ModuleConfig;
import com.eastern.Eastern;
import com.eastern.util.IMinecraft;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import lombok.Getter;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public final class ConfigManager implements IMinecraft {
    public static final String DEFAULT_CONFIG_NAME = "Default";
    private static final String POINTER_FILE = "client.json";

    @Getter
    private final List<Config> configs = new ArrayList<>();


    @Getter
    private Config currentProfile;

    public ConfigManager() {
        instance.getEventManager().register(this);

        final ModuleConfig defaultConfig = new ModuleConfig();
        addConfigs(defaultConfig);
        currentProfile = defaultConfig;

        loadAll();
    }

    public Config getConfig(final String name) {
        return this.configs.stream()
                .filter(config -> config.getName().equalsIgnoreCase(name))
                .findFirst()
                .orElse(null);
    }

    public void addConfigs(final Config... configsArray) {
        configs.addAll(Arrays.asList(configsArray));
    }


    public void saveAll() {
        if (currentProfile != null) {
            currentProfile.save();
        }
        savePointer();
    }


    public void loadAll() {
        final String pointed = readPointer();
        if (pointed != null && !pointed.equalsIgnoreCase(DEFAULT_CONFIG_NAME)) {
            final ModuleConfig profile = new ModuleConfig(pointed);
            if (profile.getFile().isFile()) {
                addConfigs(profile);
                currentProfile = profile;
            }
        }
        currentProfile.load();
    }


    public void setCurrentProfile(final Config config) {
        this.currentProfile = config;
        savePointer();
    }


    public static List<String> listConfigFiles() {
        final List<String> names = new ArrayList<>();
        names.add(DEFAULT_CONFIG_NAME);
        final File dir = new File(Eastern.name, "configs");
        final File[] files = dir.listFiles((d, n) -> n.toLowerCase(Locale.ROOT).endsWith(".json"));
        if (files != null) {
            for (final File file : files) {
                final String name = file.getName().substring(0, file.getName().length() - 5);
                if (!name.equalsIgnoreCase(DEFAULT_CONFIG_NAME)) {
                    names.add(name);
                }
            }
        }
        return names;
    }



    private static File pointerFile() {
        return new File(Eastern.name, POINTER_FILE);
    }

    private void savePointer() {
        try {
            final JsonObject json = new JsonObject();
            json.addProperty("current-config", currentProfile != null
                    ? currentProfile.getName() : DEFAULT_CONFIG_NAME);
            final byte[] bytes = json.toString().getBytes(StandardCharsets.UTF_8);
            Files.write(pointerFile().toPath(), bytes);
        } catch (final Exception exception) {
            Eastern.logger.debug("Failed to save config pointer: {}", exception.getMessage());
        }
    }

    private static String readPointer() {
        try {
            final File file = pointerFile();
            if (!file.isFile()) return null;
            final JsonObject json = JsonParser.parseString(
                    Files.readString(file.toPath(), StandardCharsets.UTF_8)).getAsJsonObject();
            return json.has("current-config") ? json.get("current-config").getAsString() : null;
        } catch (final Exception exception) {
            return null;
        }
    }
}
