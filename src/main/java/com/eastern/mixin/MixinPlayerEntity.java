package com.eastern.mixin;

import com.eastern.module.impl.combat.Aura;
import com.eastern.module.impl.move.KeepSprint;
import com.eastern.util.IMinecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerEntity.class)
public class MixinPlayerEntity implements IMinecraft {

    @Inject(method = "knockbackTarget", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/player/PlayerEntity;setSprinting(Z)V", shift = At.Shift.AFTER))
    public void onKnockbackTarget(Entity target, float strength, Vec3d playerTargetVelocity, CallbackInfo callbackInfo) {
        if (mc.player == null || mc.world == null || instance.getModuleManager() == null) return;

        Aura aura = instance.getModuleManager().getModule(Aura.class);
        if (aura.isEnabled()) {
            // Grim Simulation：本地 attack() 后 setSprinting(false) 并同步状态，
            // 强制保持 sprint 且不发 STOP 会导致 Grim 双通道 sprint 状态失配 → Simulation 爆。
            // Aura 为纯包攻击（不触发本地 attack），此 hook 仅手动攻击路径触达：
            // 统一不干预，让 vanilla 断 sprint 生效，下一 tick sendSprintingPacket 自动同步。
            return;
        }

        KeepSprint ks = instance.getModuleManager().getModule(KeepSprint.class);
        if (ks.isEnabled()) {
            final float multiplier = 0.6f + 0.4f * ks.motion.getValue();
            mc.player.setVelocity(mc.player.getVelocity().x / 0.6 * multiplier, mc.player.getVelocity().y, mc.player.getVelocity().z / 0.6 * multiplier);
            mc.player.setSprinting(true);
        }
    }
}
