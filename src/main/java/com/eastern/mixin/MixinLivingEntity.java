package com.eastern.mixin;

import com.eastern.event.impl.EatFoodEvent;
import com.eastern.event.impl.JumpEvent;
import com.eastern.event.impl.MoveMathEvent;
import com.eastern.event.impl.RenderRotationEvent;
import com.eastern.util.IMinecraft;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// 生物通用逻辑：吃东西、travel 移动计算、跳跃朝向都在这拦（只拦本地玩家）
@Mixin(LivingEntity.class)
public abstract class MixinLivingEntity implements IMinecraft {

    @Inject(method = "consumeItem", at = @At("HEAD"))
    private void onConsumeItem(CallbackInfo ci) {
        if (mc.player == null) return;
        if (((Object) this) != mc.player) return;
        ItemStack active = mc.player.getActiveItem();
        if (active == null || active.isEmpty()) return;
        instance.getEventManager().call(new EatFoodEvent(active));
    }

    @Inject(method = "travel", at = @At("HEAD"), cancellable = true)
    private void travel(Vec3d movementInput, CallbackInfo ci) {
        if (mc.player == null || mc.world == null) return;

        if (((Object) this) instanceof ClientPlayerEntity) {
            MoveMathEvent event = new MoveMathEvent();
            instance.getEventManager().call(event);

            if (event.isCancelled()) {
                ci.cancel();
            }
        }
    }

    @Redirect(method = "jump", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/LivingEntity;getYaw()F"))
    private float jump(LivingEntity entity) {
        if (mc.player == null || mc.world == null) return entity.getYaw();

        if (entity == mc.player) {
            JumpEvent event = new JumpEvent(entity.getYaw());
            instance.getEventManager().call(event);
            return event.getYaw();
        }

        return entity.getYaw();
    }

    @Redirect(method = "turnHead", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/LivingEntity;getYaw()F"))
    private float turnHead(LivingEntity entity) {
        if (entity == mc.player && mc.player != null) {
            float prevYaw = entity.lastYaw;
            float prevPitch = entity.lastPitch;
            RenderRotationEvent event = new RenderRotationEvent(
                    new float[]{entity.getYaw(), entity.getPitch()},
                    new float[]{prevYaw, prevPitch});
            instance.getEventManager().call(event);
            return event.getRotation()[0];
        }

        return entity.getYaw();
    }
}
