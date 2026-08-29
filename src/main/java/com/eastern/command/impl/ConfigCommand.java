package com.eastern.command.impl;

import com.eastern.Eastern;
import com.eastern.command.Command;
import com.eastern.config.Config;
import com.eastern.config.ConfigManager;
import com.eastern.config.impl.ModuleConfig;
import com.eastern.util.Util;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.List;

// .config：配置档案的 save/load/list/delete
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

                final List<String> names = ConfigManager.listConfigFiles();
                Util.log(Formatting.BLUE + "Available configs:");
                for (final String name : names) {
                    final Config current = Eastern.instance.getConfigManager().getConfig(name);
                    final String marker = current != null && current == Eastern.instance.getConfigManager().getCurrentProfile()
                            ? Formatting.GREEN + " (loaded)" : "";
                    Util.log("- " + name + marker);
                }
            }

            case "save" -> {
                final String configName = arguments.length >= 3
                        ? arguments[2] : ConfigManager.DEFAULT_CONFIG_NAME;

                Config targetConfig = Eastern.instance.getConfigManager().getConfig(configName);
                if (targetConfig == null) {
                    targetConfig = new ModuleConfig(configName);
                    Eastern.instance.getConfigManager().addConfigs(targetConfig);
                }

                targetConfig.save();
                Util.log(String.format("Saved configuration to " + Formatting.GREEN + "%s.json",
                        targetConfig.getName()));
            }

            case "load" -> {
                if (arguments.length < 3) {
                    Util.log("Usage: .cfg load <name>");
                    return;
                }

                final String configName = arguments[2];

                Config targetConfig = Eastern.instance.getConfigManager().getConfig(configName);
                boolean fromDisk = false;
                if (targetConfig == null) {
                    targetConfig = new ModuleConfig(configName);
                    if (!targetConfig.getFile().isFile()) {
                        Util.log(Formatting.RED + "Config not found: " + configName);
                        return;
                    }
                    Eastern.instance.getConfigManager().addConfigs(targetConfig);
                    fromDisk = true;
                } else if (!targetConfig.getFile().isFile()) {
                    Util.log(Formatting.RED + "Config file missing: " + configName);
                    return;
                }

                targetConfig.load();

                Eastern.instance.getConfigManager().setCurrentProfile(targetConfig);
                Util.log("Loaded config: " + Formatting.AQUA + targetConfig.getName()
                        + (fromDisk ? Formatting.GRAY + " (from disk)" : ""));
            }

            case "delete" -> {
                if (arguments.length < 3) {
                    Util.log("Usage: .cfg delete <name>");
                    return;
                }

                final String configName = arguments[2];
                if (ConfigManager.DEFAULT_CONFIG_NAME.equalsIgnoreCase(configName)) {
                    Util.log(Formatting.RED + "Cannot delete the default config.");
                    return;
                }

                Config targetConfig = Eastern.instance.getConfigManager().getConfig(configName);
                final java.io.File file = targetConfig != null
                        ? targetConfig.getFile()
                        : new java.io.File(new java.io.File(com.eastern.Eastern.name, "configs"),
                        Config.normalizeConfigName(configName).toLowerCase() + ".json");

                if (file.exists() && !file.delete()) {
                    Util.log(Formatting.RED + "Failed to delete config file: " + file.getName());
                    return;
                }
                if (targetConfig != null) {
                    Eastern.instance.getConfigManager().getConfigs().remove(targetConfig);
                }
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
            completions.addAll(ConfigManager.listConfigFiles());
        }
        return completions;
    }
}
