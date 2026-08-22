package com.eastern.mixin;

import com.eastern.event.impl.EatFoodEvent;
import com.eastern.event.impl.JumpEvent;
import com.eastern.event.impl.MoveMathEvent;
import com.eastern.event.impl.RenderRotationEvent;
import com.eastern.util.IMinecraft;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.component.type.FoodComponent;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class MixinLivingEntity implements IMinecraft {
    /**
     * Nitro EatFoodEvent 语义：本地玩家吃下食物时触发（GappleIndicator 金苹果动画用）。
     */
    @Inject(method = "eatFood", at = @At("HEAD"))
    private void onEatFood(World world, ItemStack stack, FoodComponent foodComponent, CallbackInfo ci) {
        if (mc.player == null || stack == null || stack.isEmpty()) return;
        if (((Object) this) != mc.player) return;
        instance.getEventManager().call(new EatFoodEvent(stack));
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
