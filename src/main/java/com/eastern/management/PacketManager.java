package com.eastern.management;

import com.eastern.event.base.annotation.EventTarget;
import com.eastern.event.impl.PacketEvent;
import com.eastern.event.impl.WorldEvent;
import com.eastern.management.packet.impl.BacktrackPackets;
import com.eastern.management.packet.impl.Blink;
import com.eastern.management.packet.impl.Delay;
import com.eastern.management.packet.impl.FakeLagPackets;
import com.eastern.management.packet.impl.LagRangePackets;
import com.eastern.util.IMinecraft;
import lombok.Getter;

@Getter
// 包的总入口：收包交给 Delay/Backtrack，发包交给 Blink/FakeLag/LagRange
public class PacketManager implements IMinecraft {
    private final Delay delay = new Delay();
    private final Blink blink = new Blink();
    private final BacktrackPackets backtrack = new BacktrackPackets();
    private final FakeLagPackets fakeLag = new FakeLagPackets();
    private final LagRangePackets lagRange = new LagRangePackets();

    public PacketManager() {
        instance.getEventManager().register(this);
    }

    @EventTarget
    public void onPacket(PacketEvent event) {
        if (mc.player == null) {
            delay.clear();
            blink.clear();
            return;
        }

        if (mc.player.isDead() || mc.getNetworkHandler() == null || mc.isInSingleplayer()) {
            delay.dispatch(true);
            blink.dispatch(true);
            backtrack.dispatch(true);
            fakeLag.dispatch(true);
            lagRange.dispatch(true);
            return;
        }

        switch (event.getType()) {
            case Received -> {
                delay.handle(event);
                backtrack.handle(event);
            }
            case Send -> {
                blink.handle(event);
                fakeLag.handle(event);
                lagRange.handle(event);
            }
        }
    }

    @EventTarget
    public void onWorld(WorldEvent event) {
        delay.dispatch(true);
        blink.dispatch(true);
        backtrack.dispatch(true);
        fakeLag.dispatch(true);
        lagRange.dispatch(true);
    }
}