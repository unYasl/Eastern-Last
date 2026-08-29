package com.eastern.management.packet.impl;

import com.eastern.management.packet.SubCore;
import com.eastern.util.network.PacketUtil;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.EntityPositionS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityS2CPacket;
import net.minecraft.network.packet.s2c.play.EntitySetHeadYawS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;

// 回溯：拦下实体位置/朝向/速度包延迟处理，制造"敌人还在原地"的假象
public final class BacktrackPackets extends SubCore {

    @Override
    protected void onRelease(Packet<?> packet) {
        PacketUtil.receivePacketNoEvent(packet);
    }

    @Override
    protected boolean shouldIgnore(Packet<?> packet) {
        return !(packet instanceof EntityS2CPacket
                || packet instanceof EntityPositionS2CPacket
                || packet instanceof EntitySetHeadYawS2CPacket
                || packet instanceof EntityVelocityUpdateS2CPacket);
    }
}
