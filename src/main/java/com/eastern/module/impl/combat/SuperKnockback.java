package com.eastern.module.impl.combat;

import com.eastern.event.base.annotation.EventTarget;
import com.eastern.event.impl.AttackEvent;
import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.module.value.impl.ModeValue;
import com.eastern.module.value.impl.NumberValue;
import com.eastern.util.misc.MathUtil;
import com.eastern.util.network.PacketUtil;
import net.minecraft.entity.LivingEntity;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;

/////////////////Remix遗留啥用没有，会爆vl，建议删了或者重写//////////////////////
public class SuperKnockback extends Module {
    private final ModeValue mode = new ModeValue("Mode", "Packet", "Packet", "WTap");
    private final NumberValue chance = new NumberValue("Chance", 100, 0, 100, 1);
    private final NumberValue hurtTime = new NumberValue("Hurt Time", 10, 0, 10, 1);
    private final NumberValue reSprintTicks = new NumberValue("ReSprint Ticks", 1, 0, 5, 1, () -> mode.is("WTap"));

    private int stopSprintTicks = 0;

    public SuperKnockback() {
        super("SuperKnockback", Category.Combat);
    }

    @Override
    public void onDisable() {
        stopSprintTicks = 0;
    }

    @EventTarget
    public void onAttack(AttackEvent event) {
        if (mc.player == null || event.getEntity() == null) return;
        if (!(event.getEntity() instanceof LivingEntity target)) return;

        setSuffix(mode.getValue());

        if (target.hurtTime > hurtTime.getValue().intValue()) return;
        if (MathUtil.getRandomInRange(1, 100) > chance.getValue()) return;
        if (!mc.player.isSprinting()) return;

        switch (mode.getValue()) {
            case "Packet" -> packetBoost();
            case "WTap" -> stopSprintTicks = reSprintTicks.getValue().intValue() + 1;
        }
    }

    @EventTarget
    public void onTick(com.eastern.event.impl.TickEvent event) {
        if (stopSprintTicks > 0) {
            stopSprintTicks--;

            if (stopSprintTicks == 0 && mc.player != null) {
                PacketUtil.sendPacket(new ClientCommandC2SPacket(mc.player, ClientCommandC2SPacket.Mode.START_SPRINTING));
                mc.player.setSprinting(true);
            }
        }
    }

    private void packetBoost() {
        if (mc.player == null) return;

        // 冲刺开关包连发，骗服务器重新判定冲刺状态，把击退加成拉满
        if (mc.player.isSprinting()) {
            PacketUtil.sendPacket(new ClientCommandC2SPacket(mc.player, ClientCommandC2SPacket.Mode.STOP_SPRINTING));
        }

        PacketUtil.sendPacket(new ClientCommandC2SPacket(mc.player, ClientCommandC2SPacket.Mode.START_SPRINTING));
        PacketUtil.sendPacket(new ClientCommandC2SPacket(mc.player, ClientCommandC2SPacket.Mode.STOP_SPRINTING));
        PacketUtil.sendPacket(new ClientCommandC2SPacket(mc.player, ClientCommandC2SPacket.Mode.START_SPRINTING));

        mc.player.setSprinting(true);
    }
}
