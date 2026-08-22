package com.eastern.command.impl;

import com.eastern.command.Command;
import com.eastern.util.IMinecraft;
import com.eastern.util.Util;
import net.minecraft.util.Formatting;

/**
 * Ping 命令（参考 LiquidBounce CommandPing）：显示当前延迟。
 */
public final class PingCommand extends Command implements IMinecraft {

    public PingCommand() {
        super(".ping", "ping");
    }

    @Override
    public void execute(final String[] arguments) {
        if (mc.player == null || mc.getNetworkHandler() == null) {
            Util.log("Not connected to a server.");
            return;
        }

        var entry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        if (entry == null) {
            Util.log("Player info not available yet.");
            return;
        }

        final int latency = entry.getLatency();
        final String quality = latency < 50 ? "excellent"
                : latency < 100 ? "good"
                : latency < 200 ? "okay"
                : "bad";

        Util.log(String.format("Your ping: %s%dms %s(%s)",
                Formatting.AQUA, latency, Formatting.GRAY, quality));
    }
}
