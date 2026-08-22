package com.eastern.command.impl;

import com.eastern.Eastern;
import com.eastern.command.Command;
import com.eastern.config.Config;
import com.eastern.config.impl.ModuleConfig;
import com.eastern.util.Util;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.List;

public final class ConfigCommand extends Command {

    public ConfigCommand() {
        super(".config <load/save/list/delete> [name]", "config", "cfg");
    }

    @Override
    public void execute(final String[] arguments) {
        if (arguments.length < 2) {
            Util.log(this.getUsage());
            return;
        }

        final String action = arguments[1].toLowerCase();

        switch (action) {
            case "list" -> {
                Util.log(Formatting.BLUE + "Available configs:");
                for (final Config config : Eastern.instance.getConfigManager().getConfigs()) {
                    Util.log("- " + config.getName());
                }
            }

            case "save" -> {
                if (arguments.length < 3) {
                    final Config defaultConfig = Eastern.instance.getConfigManager().getConfig("Modules");
                    if (defaultConfig != null) {
                        defaultConfig.save();
                        Util.log("Saved default configuration.");
                    }
                    return;
                }

                final String configName = arguments[2];
                Config targetConfig = Eastern.instance.getConfigManager().getConfig(configName);

                if (targetConfig == null) {
                    targetConfig = new ModuleConfig(configName);
                    Eastern.instance.getConfigManager().addConfigs(targetConfig);
                }

                targetConfig.save();
                Util.log(String.format("Saved configuration to " + Formatting.GREEN + "%s.json", configName));
            }

            case "load" -> {
                if (arguments.length < 3) {
                    Util.log("Usage: .cfg load <name>");
                    return;
                }

                final String configName = arguments[2];
                final Config targetConfig = Eastern.instance.getConfigManager().getConfig(configName);

                if (targetConfig != null) {
                    targetConfig.load();
                    Util.log("Loaded config: " + Formatting.AQUA + targetConfig.getName());
                } else {
                    Util.log(Formatting.RED + "Config not found in memory: " + configName);
                }
            }

            case "delete" -> {
                if (arguments.length < 3) {
                    Util.log("Usage: .cfg delete <name>");
                    return;
                }

                final String configName = arguments[2];
                final Config targetConfig = Eastern.instance.getConfigManager().getConfig(configName);

                if (targetConfig == null) {
                    Util.log(Formatting.RED + "Config not found: " + configName);
                    return;
                }
                if ("Modules".equalsIgnoreCase(configName)) {
                    Util.log(Formatting.RED + "Cannot delete the default config.");
                    return;
                }

                final java.io.File file = targetConfig.getFile();
                if (file.exists() && !file.delete()) {
                    Util.log(Formatting.RED + "Failed to delete config file: " + file.getName());
                    return;
                }
                Eastern.instance.getConfigManager().getConfigs().remove(targetConfig);
                Util.log("Deleted config: " + Formatting.RED + configName);
            }
        }
    }

    @Override
    public List<String> getCompletions(final String[] arguments) {
        final List<String> completions = new ArrayList<>();
        if (arguments.length == 2) {
            completions.add("load");
            completions.add("save");
            completions.add("list");
            completions.add("delete");
        } else if (arguments.length == 3) {
            for (final Config config : Eastern.instance.getConfigManager().getConfigs()) {
                completions.add(config.getName());
            }
        }
        return completions;
    }
}