package com.eastern.util.network;

import com.eastern.util.IMinecraft;
import com.eastern.mixin.accessor.ClientWorldAccessor;
import lombok.Getter;
import lombok.experimental.UtilityClass;
import net.minecraft.client.network.PendingUpdateManager;
import net.minecraft.client.network.SequencedPacketCreator;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;

import java.util.ArrayList;

// 发包/收包统一入口，NoEvent 系列会把包记进 packets 再发，拦截过滤就靠这个列表
@UtilityClass
public class PacketUtil implements IMinecraft {
    @Getter
    private final ArrayList<Packet<?>> packets = new ArrayList<>();

    public void sendPacket(Packet<?> packet) {
        if (mc.getNetworkHandler() == null) return;

        mc.getNetworkHandler().sendPacket(packet);
    }

    public void sendPacketNoEvent(Packet<?> packet) {
        // 包先记进列表供事件系统统一过滤，想绕过拦截就直接走 sendPacket
        packets.add(packet);
        sendPacket(packet);
    }

    public void sendSequencedPacket(SequencedPacketCreator packetCreator) {
        if (mc.getNetworkHandler() == null || mc.world == null) return;

        try (PendingUpdateManager pendingUpdateManager = ((ClientWorldAccessor) mc.world).getPendingUpdateManagerField().incrementSequence()) {
            int sequence = pendingUpdateManager.getSequence();
            Packet<?> packet = packetCreator.predict(sequence);
            mc.getNetworkHandler().sendPacket(packet);
        }
    }

    public void sendSequencedPacketNoEvent(SequencedPacketCreator packetCreator) {
        if (mc.getNetworkHandler() == null || mc.world == null) return;

        try (PendingUpdateManager pendingUpdateManager = ((ClientWorldAccessor) mc.world).getPendingUpdateManagerField().incrementSequence()) {
            int sequence = pendingUpdateManager.getSequence();
            Packet<?> packet = packetCreator.predict(sequence);
            packets.add(packet);
            mc.getNetworkHandler().sendPacket(packet);
        }
    }

    @SuppressWarnings("unchecked")
    public void receivePacket(Packet<?> packet) {
        if (mc.getNetworkHandler() == null) return;
        ((Packet<ClientPlayPacketListener>) packet).apply(mc.getNetworkHandler());
    }

    public void receivePacketNoEvent(Packet<?> packet) {
        packets.add(packet);
        receivePacket(packet);
    }
}
