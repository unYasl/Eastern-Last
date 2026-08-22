package com.eastern.command.impl;

import com.eastern.command.Command;
import com.eastern.management.FriendManager;
import com.eastern.util.Util;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.List;

/**
 * 好友命令（参考 LiquidBounce CommandFriend）：
 * .friend add <name> / remove <name> / list / clear
 */
public final class FriendCommand extends Command {

    public FriendCommand() {
        super(".friend <add/remove/list/clear> [name]", "friend", "f");
    }

    @Override
    public void execute(final String[] arguments) {
        if (arguments.length < 2) {
            Util.log(this.getUsage());
            return;
        }

        final String action = arguments[1].toLowerCase();

        switch (action) {
            case "add" -> {
                if (arguments.length < 3) {
                    Util.log("Usage: .friend add <name>");
                    return;
                }
                final String name = arguments[2];
                if (FriendManager.getFriends().contains(name)) {
                    Util.log(Formatting.YELLOW + name + " is already your friend.");
                } else {
                    FriendManager.getFriends().add(name);
                    Util.log(String.format("Added %s to friends.", Formatting.GREEN + name + Formatting.RESET));
                }
            }
            case "remove" -> {
                if (arguments.length < 3) {
                    Util.log("Usage: .friend remove <name>");
                    return;
                }
                final String name = arguments[2];
                if (FriendManager.getFriends().remove(name)) {
                    Util.log(String.format("Removed %s from friends.", Formatting.RED + name + Formatting.RESET));
                } else {
                    Util.log(Formatting.YELLOW + name + " is not your friend.");
                }
            }
            case "list" -> {
                if (FriendManager.getFriends().isEmpty()) {
                    Util.log("Your friend list is empty.");
                } else {
                    Util.log(Formatting.BLUE + String.format("Friends (%d):", FriendManager.getFriends().size()));
                    for (String friend : FriendManager.getFriends()) {
                        Util.log(Formatting.GRAY + "- " + friend);
                    }
                }
            }
            case "clear" -> {
                if (FriendManager.getFriends().isEmpty()) {
                    Util.log("Your friend list is empty.");
                } else {
                    final int size = FriendManager.getFriends().size();
                    FriendManager.getFriends().clear();
                    Util.log(String.format("Cleared %d friends.", size));
                }
            }
            default -> Util.log(this.getUsage());
        }
    }

    @Override
    public List<String> getCompletions(final String[] arguments) {
        final List<String> completions = new ArrayList<>();
        if (arguments.length == 2) {
            completions.add("add");
            completions.add("remove");
            completions.add("list");
            completions.add("clear");
        } else if (arguments.length == 3 && (arguments[1].equalsIgnoreCase("remove"))) {
            completions.addAll(FriendManager.getFriends());
        }
        return completions;
    }
}
