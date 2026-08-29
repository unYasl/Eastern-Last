package com.eastern.module.impl.combat;

import com.eastern.event.base.annotation.EventTarget;
import com.eastern.event.impl.PacketEvent;
import com.eastern.event.impl.UpdateEvent;
import com.eastern.mixin.accessor.EntityVelocityUpdateS2CPacketAccessor;
import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.module.impl.move.NoSlow;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.module.value.impl.ModeValue;
import com.eastern.module.value.impl.NumberValue;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

// 我不会写，会爆vl，待修复
public class Velocity extends Module {

    public final ModeValue mode = new ModeValue("Mode", "Grim", "Grim", "Standard");
    public final NumberValue attackAmount = new NumberValue("AttackAmount", 5.0F, 1.0F, 20.0F, 1.0F, () -> mode.is("Grim"));
    public final NumberValue attackRange = new NumberValue("AttackRange", 3.0F, 1.0F, 6.0F, 0.1F, () -> mode.is("Grim"));
    public final NumberValue horizontal = new NumberValue("Horizontal", 90.0F, 0.0F, 100.0F, 1.0F, () -> mode.is("Standard"));
    public final NumberValue vertical = new NumberValue("Vertical", 100.0F, 0.0F, 100.0F, 1.0F, () -> mode.is("Standard"));

    private boolean awaitingReduce;
    private int reduceTicks;
    private Entity attackTarget;
    private int attacksRemaining;
    private int attackCooldown;

    public Velocity() {
        super("Velocity", Category.Combat);
    }

    @Override
    public void onEnable() {
        resetState();
    }

    @Override
    public void onDisable() {
        resetState();
    }

    private void resetState() {
        awaitingReduce = false;
        reduceTicks = 0;
        attackTarget = null;
        attacksRemaining = 0;
        attackCooldown = 0;
    }


    @EventTarget
    public void onPacket(PacketEvent event) {
        if (event.getType() != PacketEvent.Type.Received) return;
        if (mc.player == null || mc.world == null) return;
        if (!mode.is("Grim")) {

            if (mode.is("Standard")
                    && event.getPacket() instanceof EntityVelocityUpdateS2CPacket velocity
                    && velocity.getEntityId() == mc.player.getId()) {
                double h = horizontal.getValue() / 100.0;
                double v = vertical.getValue() / 100.0;
                Vec3d kb = velocity.getVelocity();
                ((EntityVelocityUpdateS2CPacketAccessor) velocity).setVelocity(new Vec3d(
                        kb.x * h, kb.y * v, kb.z * h));
            }
            return;
        }


        if (event.getPacket() instanceof EntityVelocityUpdateS2CPacket velocity
                && velocity.getEntityId() == mc.player.getId()) {
            Vec3d kb = velocity.getVelocity();
            boolean rising = kb.y > 0.0;
            double strength = Math.sqrt(kb.x * kb.x + kb.z * kb.z);


            if (rising && strength > 0.1 && !shouldIgnore()) {
                awaitingReduce = true;
                reduceTicks = 0;
            }
        }
    }


    @EventTarget
    public void onUpdate(UpdateEvent event) {
        if (mc.player == null || mc.world == null) return;
        setSuffix(mode.getValue());
        if (!mode.is("Grim")) return;


        if (attackCooldown > 0) {
            attackCooldown--;
        }


        if (attacksRemaining > 0 && attackTarget != null) {


            if (attackCooldown <= 0) {
                doReduceAttack(attackTarget);
            }
            return;
        }


        if (awaitingReduce) {
            if (shouldIgnore() || ++reduceTicks > 10) {

                awaitingReduce = false;
                return;
            }



            if (reduceTicks < 2) return;

            Entity target = findAttackTarget();
            if (target != null) {
                attackTarget = target;
                attacksRemaining = attackAmount.getValue().intValue();
                attackCooldown = 0;
                awaitingReduce = false;
                doReduceAttack(target);
            }
        }
    }


    private void doReduceAttack(Entity target) {
        if (mc.player == null || mc.interactionManager == null || !target.isAlive()) {
            resetState();
            return;
        }



        mc.interactionManager.attackEntity(mc.player, target);
        mc.player.swingHand(net.minecraft.util.Hand.MAIN_HAND);


        mc.player.setVelocity(mc.player.getVelocity().multiply(0.6D, 1.0D, 0.6D));

        attacksRemaining--;
        attackCooldown = 2;

        if (attacksRemaining <= 0) {
            attackTarget = null;
        }
    }


    private Entity findAttackTarget() {

        Aura aura = getModule(Aura.class);
        if (aura != null && aura.isEnabled()) {
            LivingEntity auraTarget = currentAuraTarget(aura);
            if (auraTarget != null && isTargetValid(auraTarget)) {
                return auraTarget;
            }
        }


        if (mc.crosshairTarget != null && mc.crosshairTarget.getType() == HitResult.Type.ENTITY) {
            Entity hitEntity = ((EntityHitResult) mc.crosshairTarget).getEntity();
            if (hitEntity instanceof LivingEntity living && isTargetValid(living)) {
                return living;
            }
        }
        return null;
    }

    private LivingEntity currentAuraTarget(Aura aura) {
        return aura.getTarget();
    }

    private boolean isTargetValid(Entity entity) {
        if (entity == mc.player || !entity.isAlive() || entity.isSpectator()) return false;
        return getAABBDistance(entity) <= attackRange.getValue();
    }


    private double getAABBDistance(Entity entity) {
        if (mc.player == null) return Double.MAX_VALUE;
        Vec3d eyePos = mc.player.getEyePos();
        Box box = entity.getBoundingBox();
        double clampedX = Math.max(box.minX, Math.min(eyePos.x, box.maxX));
        double clampedY = Math.max(box.minY, Math.min(eyePos.y, box.maxY));
        double clampedZ = Math.max(box.minZ, Math.min(eyePos.z, box.maxZ));
        return eyePos.distanceTo(new Vec3d(clampedX, clampedY, clampedZ));
    }


    private boolean shouldIgnore() {
        if (mc.player == null || mc.world == null) return true;
        if (mc.player.isDead() || !mc.player.isAlive() || mc.player.getHealth() <= 0.0F) return true;
        if (mc.player.isSpectator() || mc.player.getAbilities().flying) return true;
        if (mc.player.isInLava() || mc.player.isTouchingWater() || mc.player.isClimbing()) return true;
        if (mc.world.getBlockState(mc.player.getBlockPos()).getBlock()
                instanceof net.minecraft.block.CobwebBlock) return true;


        NoSlow noSlow = getModule(NoSlow.class);
        return noSlow != null && noSlow.isEnabled() && noSlow.isWorking();
    }
}
