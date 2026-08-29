package com.eastern.module.impl.render;

import com.eastern.event.EventBus;
import com.eastern.event.base.annotation.EventTarget;
import com.eastern.event.impl.PacketEvent;
import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.module.impl.combat.Aura;
import com.eastern.module.value.impl.ModeValue;
import com.eastern.util.IMinecraft;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LightningEntity;
import net.minecraft.network.packet.s2c.play.EntityDamageS2CPacket;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;


// 命中特效：Aura 打中目标瞬间触发粒子/音效/闪电
public class HitEffectModule extends Module implements IMinecraft {

    private final ModeValue mode = new ModeValue("Mode", "Totem", "Totem", "Lightning", "Fire");

    public HitEffectModule() {
        super("HitEffect", Category.Render);
    }

    @Override
    public void onEnable() {
        EventBus.INSTANCE.subscribe(PacketEvent.class, this::onPacket);
    }

    @Override
    public void onDisable() {
        EventBus.INSTANCE.unsubscribe(PacketEvent.class, this::onPacket);
    }

    @EventTarget
    public void onPacket(PacketEvent event) {
        if (event.getType() != PacketEvent.Type.Received) return;
        if (!(event.getPacket() instanceof EntityDamageS2CPacket packet)) return;
        if (mc.world == null || mc.player == null) return;

        triggerEffect(packet);
    }


    private void triggerEffect(EntityDamageS2CPacket packet) {
        Entity entity = mc.world.getEntityById(packet.entityId());

        Aura aura = instance.getModuleManager().getModule(Aura.class);

        if (entity == null || aura == null || entity != aura.getTarget()) return;

        switch (mode.getValue()) {
            case "Totem" -> {

                mc.particleManager.addEmitter(entity, ParticleTypes.TOTEM_OF_UNDYING, 30);
                mc.world.playSoundClient(entity.getX(), entity.getY(), entity.getZ(),
                        SoundEvents.ITEM_TOTEM_USE, entity.getSoundCategory(), 1.0F, 1.0F, false);
            }
            case "Lightning" -> {

                LightningEntity lightning = EntityType.LIGHTNING_BOLT.create(mc.world,
                        net.minecraft.entity.SpawnReason.TRIGGERED);
                if (lightning != null) {
                    lightning.refreshPositionAfterTeleport(Vec3d.ofBottomCenter(entity.getBlockPos()));
                    mc.world.spawnEntity(lightning);
                }
            }
            case "Fire" -> {
                if (mc.player.age % 2 == 0) {

                    BlockPos pos = new BlockPos(entity.getBlockX(), entity.getBlockY(), entity.getBlockZ());
                    var effect = new net.minecraft.particle.BlockStateParticleEffect(
                            ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.getDefaultState());
                    for (int i = 0; i < 12; i++) {
                        mc.particleManager.addParticle(effect,
                                entity.getX() + (mc.player.getRandom().nextDouble() - 0.5),
                                entity.getY() + mc.player.getRandom().nextDouble(),
                                entity.getZ() + (mc.player.getRandom().nextDouble() - 0.5),
                                0, 0.2, 0);
                    }
                    mc.particleManager.addEmitter(entity, ParticleTypes.LAVA, 5);
                    mc.world.playSoundClient(entity.getX(), entity.getY(), entity.getZ(),
                            SoundEvents.ENTITY_BLAZE_BURN, entity.getSoundCategory(), 1.0F, 1.0F, false);
                }
            }
        }
    }
}
