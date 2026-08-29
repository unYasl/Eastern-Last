package com.eastern.command.impl;

import com.eastern.command.Command;
import com.eastern.util.IMinecraft;
import com.eastern.util.Util;


// .clear：清空聊天栏
public final class ClearCommand extends Command implements IMinecraft {

    public ClearCommand() {
        super(".clear", "clear");
    }

    @Override
    public void execute(final String[] arguments) {
        if (mc.player == null || mc.inGameHud == null || mc.inGameHud.getChatHud() == null) {
            Util.log("Not in game.");
            return;
        }
        mc.inGameHud.getChatHud().clear(true);
        Util.log("Chat cleared.");
    }
}
