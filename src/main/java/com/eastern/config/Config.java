package com.eastern.config;

import com.eastern.Eastern;
import com.eastern.util.IMinecraft;
import lombok.Getter;

import java.io.File;

@Getter
public abstract class Config implements IMinecraft {
    private final String name;
    private final File file;

    public Config(final String name) {
        final File directory = new File(Eastern.name, "configs");

        if (!directory.exists() && !directory.mkdirs()) {
            Eastern.logger.debug("Failed to create configs directory: {}", directory.getPath());
        }

        this.name = name;
        this.file = new File(directory, name.toLowerCase() + ".json");
    }

    public abstract void save();
    public abstract void load();
}