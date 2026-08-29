package com.eastern.module.impl.player;

import com.eastern.event.base.annotation.EventTarget;
import com.eastern.event.impl.PacketEvent;
import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.util.Util;
import net.minecraft.entity.EntityType;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.util.math.Vec3d;

///没啥卵用
public class LightningTracker extends Module {

    public LightningTracker() {
        super("LightningTracker", Category.Player);
    }

    @EventTarget
    public void onPacket(PacketEvent event) {
        if (mc.player == null) return;

        if (event.getPacket() instanceof EntitySpawnS2CPacket packet) {
            if (packet.getEntityType() == EntityType.LIGHTNING_BOLT) {
                int x = (int) packet.getX();
                int y = (int) packet.getY();
                int z = (int) packet.getZ();

                double distance = mc.player.getEntityPos().distanceTo(new Vec3d(x, y, z));
                Util.log("Lightning struck at " + x + ", " + y + ", " + z + " (" + (int) distance + " blocks away)");
            }
        }
    }
}