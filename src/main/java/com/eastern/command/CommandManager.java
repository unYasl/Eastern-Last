package com.eastern.command;

import com.eastern.command.impl.BindCommand;
import com.eastern.command.impl.ClearCommand;
import com.eastern.command.impl.ConfigCommand;
import com.eastern.command.impl.FriendCommand;
import com.eastern.command.impl.HelpCommand;
import com.eastern.command.impl.HideCommand;
import com.eastern.command.impl.PanicCommand;
import com.eastern.command.impl.PingCommand;
import com.eastern.command.impl.SayCommand;
import com.eastern.command.impl.ToggleCommand;
import com.eastern.command.impl.ValueCommand;
import com.eastern.event.base.annotation.EventTarget;
import com.eastern.event.impl.PacketEvent;
import com.eastern.util.IMinecraft;
import com.eastern.util.Util;
import lombok.Getter;
import net.minecraft.network.packet.c2s.play.ChatMessageC2SPacket;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Getter
// 命令注册表 + 聊天包拦截：看到 "." 开头的消息就截下来当命令跑
public final class CommandManager implements IMinecraft {
    private final List<Command> commands = new ArrayList<>();

    public CommandManager() {
        instance.getEventManager().register(this);

        addCommands(
                new ToggleCommand(),
                new BindCommand(),
                new ConfigCommand(),
                new HelpCommand(),
                new PanicCommand(),
                new FriendCommand(),
                new ValueCommand(),
                new HideCommand(),
                new PingCommand(),
                new SayCommand(),
                new ClearCommand()
        );
    }

    public void addCommands(Command... commandsArray) {
        this.commands.addAll(Arrays.asList(commandsArray));
    }

    public List<String> getCompletions(String input) {
        List<String> suggestions = new ArrayList<>();
        String[] split = input.substring(".".length()).split(" ", -1);
        String label = split[0];

        if (split.length == 1) {
            for (Command command : commands) {
                for (String alias : command.getAliases()) {
                    if (alias.toLowerCase().startsWith(label.toLowerCase())) {
                        suggestions.add(alias);
                    }
                }
            }
        } else {
            for (Command command : commands) {
                for (String alias : command.getAliases()) {
                    if (alias.equalsIgnoreCase(label)) {
                        List<String> commandCompletions = command.getCompletions(split);
                        String currentArg = split[split.length - 1].toLowerCase();
                        if (commandCompletions != null) {
                            for (String s : commandCompletions) {
                                if (s.toLowerCase().startsWith(currentArg)) {
                                    suggestions.add(s);
                                }
                            }
                        }
                        return suggestions;
                    }
                }
            }
        }
        return suggestions;
    }

    @EventTarget
    public void onPacket(PacketEvent event) {
        if (event.getType() == PacketEvent.Type.Send && event.getPacket() instanceof ChatMessageC2SPacket packet) {
            String message = packet.chatMessage();

            if (message.startsWith(".")) {
                event.setCancelled(true);
                String input = message.substring(".".length());

                if (input.isEmpty()) {
                    Util.log("No command entered.");
                    return;
                }

                String[] arguments = input.split(" ");
                String label = arguments[0];

                for (Command command : commands) {
                    for (String alias : command.getAliases()) {
                        if (alias.equalsIgnoreCase(label)) {
                            try {
                                command.execute(arguments);
                            } catch (Exception exception) {
                                Util.log("Execution error: " + exception.getMessage());
                            }
                            return;
                        }
                    }
                }
                Util.log(String.format("'%s' is not a command. Type .help for a list of commands.", label));
            }
        }
    }
}