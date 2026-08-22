package com.eastern.command.impl;

import com.eastern.Eastern;
import com.eastern.command.Command;
import com.eastern.util.Util;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.List;

/**
 * 帮助命令（参考 LiquidBounce CommandHelp）：列出所有命令 + 用法。
 */
public final class HelpCommand extends Command {

    public HelpCommand() {
        super(".help [command]", "help", "h");
    }

    @Override
    public void execute(final String[] arguments) {
        // .help <command>：显示单个命令的用法
        if (arguments.length >= 2) {
            final String label = arguments[1];
            for (Command command : Eastern.instance.getCommandManager().getCommands()) {
                for (String alias : command.getAliases()) {
                    if (alias.equalsIgnoreCase(label)) {
                        Util.log(Formatting.AQUA + "." + command.getAliases()[0]
                                + Formatting.GRAY + " (" + command.getUsage() + ")");
                        return;
                    }
                }
            }
            Util.log(Formatting.RED + "Command not found: " + label);
            return;
        }

        // .help：列出全部命令
        final List<Command> commands = Eastern.instance.getCommandManager().getCommands();
        Util.log(Formatting.BLUE + "Available commands (" + commands.size() + "):");

        commands.stream()
                .sorted((a, b) -> a.getAliases()[0].compareToIgnoreCase(b.getAliases()[0]))
                .forEach(command -> Util.log(Formatting.GRAY + "- " + Formatting.AQUA + "."
                        + command.getAliases()[0] + Formatting.DARK_GRAY + " — "
                        + Formatting.GRAY + command.getUsage()));
    }

    @Override
    public List<String> getCompletions(final String[] arguments) {
        final List<String> completions = new ArrayList<>();
        if (arguments.length == 2) {
            for (Command command : Eastern.instance.getCommandManager().getCommands()) {
                completions.add(command.getAliases()[0]);
            }
        }
        return completions;
    }
}
