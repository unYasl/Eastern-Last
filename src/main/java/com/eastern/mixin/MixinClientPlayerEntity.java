package com.eastern.mixin;

import com.eastern.Eastern;
import com.eastern.event.impl.*;
import com.eastern.util.IMinecraft;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.MovementType;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec2f;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientPlayerEntity.class)
public abstract class MixinClientPlayerEntity extends AbstractClientPlayerEntity implements IMinecraft {

    @Shadow
    protected int ticksLeftToDoubleTapSprint;

    @Shadow
    private double lastXClient;
    @Shadow
    private double lastYClient;
    @Shadow
    private double lastZClient;
    @Shadow
    private float lastYawClient;
    @Shadow
    private float lastPitchClient;

    @Shadow
    private boolean lastOnGround;
    @Shadow
    private boolean lastHorizontalCollision;
    @Shadow
    private boolean autoJumpEnabled;
    @Shadow
    private int ticksSinceLastPositionPacketSent;

    @Shadow @Final
    public ClientPlayNetworkHandler networkHandler;
    @Shadow @Final
    protected MinecraftClient client;

    @Shadow
    private void sendSprintingPacket() {}
    @Shadow
    protected abstract boolean isCamera();

    public MixinClientPlayerEntity(ClientWorld world, GameProfile profile) {
        super(world, profile);
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void tick(CallbackInfo ci) {
        Eastern.instance.getEventManager().call(new UpdateEvent());
    }

    @Inject(method = "tickMovement", at = @At("HEAD"))
    private void tickMovement(CallbackInfo ci) {
        Eastern.instance.getEventManager().call(new LivingUpdateEvent());
    }

    @Inject(method = "move", at = @At("HEAD"), cancellable = true)
    private void move(MovementType movementType, Vec3d movement, CallbackInfo ci) {
        MoveEvent event = new MoveEvent(movement.x, movement.y, movement.z);
        Eastern.instance.getEventManager().call(event);

        if (event.isCancelled()) {
            ci.cancel();
        } else if (event.getX() != movement.x || event.getY() != movement.y || event.getZ() != movement.z) {
            super.move(movementType, new Vec3d(event.getX(), event.getY(), event.getZ()));
            ci.cancel();
        }
    }

    @Redirect(method = "applyMovementSpeedFactors", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;isUsingItem()Z"))
    private boolean bypassVanillaItemSlowdown(ClientPlayerEntity player) {
        return false;
    }

    @Inject(method = "applyMovementSpeedFactors", at = @At("RETURN"), cancellable = true)
    private void applyCustomItemSlowdown(Vec2f input, CallbackInfoReturnable<Vec2f> cir) {
        if (this.isUsingItem() && !this.hasVehicle()) {
            SlowEvent event = new SlowEvent(0.2F, 0.2F);
            instance.getEventManager().call(event);

            if (!event.isCancelled()) {
                cir.setReturnValue(new Vec2f(cir.getReturnValue().x * event.getSideways(), cir.getReturnValue().y * event.getForward()));
                this.ticksLeftToDoubleTapSprint = 0;
            }
        }
    }

    @Inject(method = "sendMovementPackets", at = @At("HEAD"), cancellable = true)
    private void sendMovementPackets(final CallbackInfo ci) {
        if (this.isCamera()) {
            MotionEvent event = new MotionEvent(this.getX(), this.getY(), this.getZ(), this.getYaw(), this.getPitch(), this.isOnGround(), this.horizontalCollision);
            Eastern.instance.getEventManager().call(event);

            // Grim PacketOrderF：sprint 包必须在动作包（ATTACK/INTERACT/USE_ITEM）之后、flying 之前。
            // vanilla 时序：handleInputEvents(攻击) → tickMovement(移动) → sendSprintingPacket → flying。
            // 攻击已在 LivingUpdateEvent（tickMovement HEAD）执行，PRE 事件只做 AutoBlock，
            // 故 sprint 包必须放在 PRE 事件分发之后发送，保证 ATTACK → ANIMATION → SPRINT → FLYING。
            this.sendSprintingPacket();

            if (!event.isCancelled()) {
                // 【Grim AimModulo360 防线】发送出口同余角归一（±k*360 物理等价）：
                // 与上一实际发送 yaw（lastYawClient）保持连续域，raw delta 恒 ≤180 < 320。
                // 【必须在 g/h 计算之前】否则 Aura 输出 wrap 域恒定值 X、发送值恒定 Y 时，
                // g = X - Y ≠ 0 误判 look 变化 → 每 tick 发送完全相同的 look 包
                // → Grim AimDuplicateLook (from == to) 每 tick flag。
                // 校正后 g = 0 → isLookChanged=false → 不发 look 包，与 vanilla 语义一致。
                if (Math.abs(event.getYaw() - this.lastYawClient) > 180.0F) {
                    event.setYaw(this.lastYawClient
                            + MathHelper.wrapDegrees(event.getYaw() - this.lastYawClient));
                }

                double d = event.getX() - this.lastXClient;
                double e = event.getY() - this.lastYClient;
                double f = event.getZ() - this.lastZClient;
                double g = event.getYaw() - this.lastYawClient;
                double h = event.getPitch() - this.lastPitchClient;

                ++this.ticksSinceLastPositionPacketSent;

                boolean isPosChanged = MathHelper.squaredMagnitude(d, e, f) > MathHelper.square(2.0E-4) || this.ticksSinceLastPositionPacketSent >= 20;
                boolean isLookChanged = g != 0.0 || h != 0.0;

                if (isPosChanged && isLookChanged) {
                    this.networkHandler.sendPacket(new PlayerMoveC2SPacket.Full(new Vec3d(event.getX(), event.getY(), event.getZ()), event.getYaw(), event.getPitch(), event.isOnGround(), event.isHorizontalCollision()));
                } else if (isPosChanged) {
                    this.networkHandler.sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(new Vec3d(event.getX(), event.getY(), event.getZ()), event.isOnGround(), event.isHorizontalCollision()));
                } else if (isLookChanged) {
                    this.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(event.getYaw(), event.getPitch(), event.isOnGround(), event.isHorizontalCollision()));
                } else if (this.lastOnGround != event.isOnGround() || this.lastHorizontalCollision != event.isHorizontalCollision()) {
                    this.networkHandler.sendPacket(new PlayerMoveC2SPacket.OnGroundOnly(event.isOnGround(), event.isHorizontalCollision()));
                }

                if (isPosChanged) {
                    this.lastXClient = event.getX();
                    this.lastYClient = event.getY();
                    this.lastZClient = event.getZ();
                    this.ticksSinceLastPositionPacketSent = 0;
                }

                if (isLookChanged) {
                    this.lastYawClient = event.getYaw();
                    this.lastPitchClient = event.getPitch();
                }

                this.lastOnGround = event.isOnGround();
                this.lastHorizontalCollision = event.isHorizontalCollision();
                this.autoJumpEnabled = this.client.options.getAutoJump().getValue();
            }

            event.setPost();
            Eastern.instance.getEventManager().call(event);
        } else {
            this.sendSprintingPacket();
        }

        ci.cancel();
    }
}
