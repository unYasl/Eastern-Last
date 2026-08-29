package com.eastern.util.network;

import com.eastern.util.network.PacketUtil;
import net.minecraft.network.packet.Packet;

public class PacketUtils {
    public static void sendPacket(Packet<?> packet) {
        PacketUtil.sendPacket(packet);
    }
}
