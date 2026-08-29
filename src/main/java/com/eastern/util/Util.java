package com.eastern.util;

import com.eastern.Eastern;
import lombok.experimental.UtilityClass;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

@UtilityClass
// 往聊天栏发消息都走这，前缀自动带客户端名字
public class Util implements IMinecraft{
    public int offGroundTicks, onGroundTicks;

    private void addChatMessage(String message) {
        if (mc.player == null) return;
        mc.player.sendMessage(Text.literal(message), false);
    }

    public void log(String message) {
        addChatMessage(Formatting.DARK_GRAY + "[" + Formatting.AQUA + Eastern.name + Formatting.DARK_GRAY + "] " + Formatting.RESET + message);
    }

    public void debug(String message) {
        addChatMessage(Formatting.DARK_GRAY + "[" + Formatting.RED + "Debug" + Formatting.DARK_GRAY + "] " + Formatting.RESET + message);
    }
}
