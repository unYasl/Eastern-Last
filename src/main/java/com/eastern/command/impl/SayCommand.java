package com.eastern.command.impl;

import com.eastern.command.Command;
import com.eastern.util.IMinecraft;
import com.eastern.util.Util;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.List;

/**
 * 聊天命令（参考 LiquidBounce CommandSay）：绕过命令前缀直接发送消息（含 / 开头原版命令）。
 */
public final class SayCommand extends Command implements IMinecraft {

    public SayCommand() {
        super(".say <message>", "say");
    }

    @Override
    public void execute(final String[] arguments) {
        if (arguments.length < 2) {
            Util.log(this.getUsage());
            return;
        }

        final StringBuilder message = new StringBuilder();
        for (int i = 1; i < arguments.length; i++) {
            message.append(arguments[i]);
            if (i < arguments.length - 1) {
                message.append(" ");
            }
        }

        if (mc.player == null || mc.getNetworkHandler() == null) {
            Util.log(Formatting.RED + "Not connected to a server.");
            return;
        }

        mc.getNetworkHandler().sendChatMessage(message.toString());
    }
}
