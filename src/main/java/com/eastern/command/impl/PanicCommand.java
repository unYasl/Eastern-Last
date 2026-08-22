package com.eastern.command.impl;

import com.eastern.command.Command;
import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.util.Util;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.List;

/**
 * 紧急关闭命令（参考 LiquidBounce CommandPanic）：
 * .panic [all|category] —— 一键关闭模块。默认关闭除 Render/HUD 外的全部（保视觉不炸）。
 */
public final class PanicCommand extends Command {

    public PanicCommand() {
        super(".panic [all/<category>]", "panic");
    }

    @Override
    public void execute(final String[] arguments) {
        final String type = arguments.length >= 2 ? arguments[1].toLowerCase() : "nonrender";

        int count = 0;
        switch (type) {
            case "all" -> {
                for (Module module : com.eastern.Eastern.instance.getModuleManager().getModuleMap().values()) {
                    if (module.isEnabled()) {
                        module.setEnabled(false);
                        count++;
                    }
                }
                Util.log(String.format("Disabled all %d modules.", count));
            }
            case "nonrender" -> {
                for (Module module : com.eastern.Eastern.instance.getModuleManager().getModuleMap().values()) {
                    if (module.isEnabled()
                            && module.getCategory() != Category.Render
                            && module.getCategory() != Category.HUD) {
                        module.setEnabled(false);
                        count++;
                    }
                }
                Util.log(String.format("Disabled %d non-render modules.", count));
            }
            default -> {
                Category category = null;
                for (Category c : Category.values()) {
                    if (c.getName().equalsIgnoreCase(type)) {
                        category = c;
                        break;
                    }
                }
                if (category == null) {
                    Util.log(Formatting.RED + "Unknown category: " + type);
                    return;
                }
                for (Module module : com.eastern.Eastern.instance.getModuleManager().getModuleMap().values()) {
                    if (module.isEnabled() && module.getCategory() == category) {
                        module.setEnabled(false);
                        count++;
                    }
                }
                Util.log(String.format("Disabled %d %s modules.", count, category.getName()));
            }
        }
    }

    @Override
    public List<String> getCompletions(final String[] arguments) {
        final List<String> completions = new ArrayList<>();
        if (arguments.length == 2) {
            completions.add("all");
            completions.add("nonrender");
            for (Category category : Category.values()) {
                completions.add(category.getName().toLowerCase());
            }
        }
        return completions;
    }
}
