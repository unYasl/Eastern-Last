package com.eastern.command.impl;

import com.eastern.Eastern;
import com.eastern.command.Command;
import com.eastern.module.Module;
import com.eastern.util.Util;
import com.eastern.util.misc.KeyUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// .bind：给模块绑按键，绑 0 就是解绑
public final class BindCommand extends Command {

    public BindCommand() {
        super(".bind <module> <key/none> | .bind list", "bind", "b");
    }

    @Override
    public void execute(final String[] arguments) {

        if (arguments.length >= 2 && arguments[1].equalsIgnoreCase("list")) {
            final List<Module> bound = new ArrayList<>();
            for (Module module : Eastern.instance.getModuleManager().getModuleMap().values()) {
                if (module.getKey() > 0) {
                    bound.add(module);
                }
            }
            if (bound.isEmpty()) {
                Util.log("No modules are bound.");
            } else {
                Util.log(net.minecraft.util.Formatting.BLUE + String.format("Binds (%d):", bound.size()));
                for (Module module : bound) {
                    Util.log(String.format("%s %s-> %s", module.getName(),
                            net.minecraft.util.Formatting.DARK_GRAY,
                            net.minecraft.util.Formatting.AQUA + KeyUtil.getKeyName(module.getKey())));
                }
            }
            return;
        }

        if (arguments.length < 3) {
            Util.log(this.getUsage());
            return;
        }

        final String moduleName = arguments[1].replace(" ", "");
        final String keyName = arguments[2].toUpperCase(Locale.ROOT);
        boolean found = false;

        for (Module module : Eastern.instance.getModuleManager().getModuleMap().values()) {
            if (module.getName().replace(" ", "").equalsIgnoreCase(moduleName)) {
                int keyCode = KeyUtil.getKeyCode(keyName);
                module.setKey(keyCode);
                Util.log(keyCode == 0 ? String.format("Removed bind for %s.", module.getName()) : String.format("Bound %s to %s.", module.getName(), KeyUtil.getKeyName(keyCode)));

                Eastern.instance.getConfigManager().saveAll();
                found = true;
                break;
            }
        }

        if (!found) {
            Util.log("Module not found.");
        }
    }

    @Override
    public List<String> getCompletions(final String[] arguments) {
        List<String> completions = new ArrayList<>();

        if (arguments.length == 2) {
            completions.add("list");
            for (Module module : Eastern.instance.getModuleManager().getModuleMap().values()) {
                completions.add(module.getName().replace(" ", ""));
            }
        } else if (arguments.length == 3) {
            completions.add("none");
        }

        return completions;
    }
}