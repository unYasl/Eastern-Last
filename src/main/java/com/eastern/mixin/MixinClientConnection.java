package com.eastern.mixin;

import com.eastern.event.impl.PacketEvent;
import com.eastern.ui.screen.impl.proxy.ProxyScreen;
import com.eastern.util.IMinecraft;
import com.eastern.util.network.PacketUtil;
import io.netty.channel.Channel;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.packet.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// 客户端网络连接：发包走这（PacketEvent），内部 Proxy 类管代理注入
@Mixin(ClientConnection.class)
public abstract class MixinClientConnection implements IMinecraft {

    @Inject(method = "send(Lnet/minecraft/network/packet/Packet;)V", at = @At("HEAD"), cancellable = true)
    private void send(Packet<?> packet, CallbackInfo ci) {
        if (mc.player == null || mc.world == null) return;
        if (PacketUtil.getPackets().remove(packet)) return;

        PacketEvent event = new PacketEvent(packet, PacketEvent.Type.Send);
        instance.getEventManager().call(event);

        if (event.isCancelled()) {
            ci.cancel();
        }
    }

    @Mixin(targets = "net.minecraft.network.ClientConnection$1")
    public static class Proxy {
        @Inject(method = "initChannel", at = @At("TAIL"), remap = false)
        private void onInitChannel(Channel channel, CallbackInfo ci) {
            if (ProxyScreen.getProxy() != null) {
                channel.pipeline().addFirst("proxy", ProxyScreen.getProxy().getHandler());
            }
        }
    }
}
