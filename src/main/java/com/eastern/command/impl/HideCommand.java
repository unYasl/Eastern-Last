package com.eastern.command.impl;

import com.eastern.Eastern;
import com.eastern.command.Command;
import com.eastern.module.Module;
import com.eastern.util.Util;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.List;

/**
 * 隐藏模块命令（参考 LiquidBounce CommandHide）：
 * .hide <module> —— 切换模块隐藏状态（隐藏后不出现在 ArrayList）
 * .hide list —— 列出所有已隐藏模块
 */
public final class HideCommand extends Command {

    public HideCommand() {
        super(".hide <module/list>", "hide");
    }

    @Override
    public void execute(final String[] arguments) {
        if (arguments.length < 2) {
            Util.log(this.getUsage());
            return;
        }

        if (arguments[1].equalsIgnoreCase("list")) {
            final List<Module> hidden = new ArrayList<>();
            for (Module module : Eastern.instance.getModuleManager().getModuleMap().values()) {
                if (module.isHidden()) {
                    hidden.add(module);
                }
            }
            if (hidden.isEmpty()) {
                Util.log("No hidden modules.");
            } else {
                Util.log(Formatting.BLUE + String.format("Hidden modules (%d):", hidden.size()));
                for (Module module : hidden) {
                    Util.log(Formatting.GRAY + "- " + module.getName());
                }
            }
            return;
        }

        final Module module = findModule(arguments[1]);
        if (module == null) {
            Util.log(Formatting.RED + "Module not found: " + arguments[1]);
            return;
        }

        module.setHidden(!module.isHidden());
        Util.log(String.format("%s is now %s.", module.getName(),
                module.isHidden() ? Formatting.YELLOW + "hidden" : Formatting.GREEN + "visible"));
    }

    private Module findModule(final String name) {
        for (Module module : Eastern.instance.getModuleManager().getModuleMap().values()) {
            if (module.getName().replace(" ", "").equalsIgnoreCase(name.replace(" ", ""))) {
                return module;
            }
        }
        return null;
    }

    @Override
    public List<String> getCompletions(final String[] arguments) {
        final List<String> completions = new ArrayList<>();
        if (arguments.length == 2) {
            completions.add("list");
            for (Module module : Eastern.instance.getModuleManager().getModuleMap().values()) {
                completions.add(module.getName().replace(" ", ""));
            }
        }
        return completions;
    }
}
