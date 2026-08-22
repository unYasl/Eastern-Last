package com.eastern.module.impl.combat;

import com.eastern.event.base.annotation.EventPriority;
import com.eastern.event.base.annotation.EventTarget;
import com.eastern.event.impl.LivingUpdateEvent;
import com.eastern.event.impl.MotionEvent;
import com.eastern.event.impl.UpdateEvent;
import com.eastern.management.RotationManager;
import com.eastern.management.movement.MovementCorrection;
import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.module.value.impl.ModeValue;
import com.eastern.module.value.impl.NumberValue;
import com.eastern.util.misc.MathUtil;
import com.eastern.util.misc.TimerUtil;
import com.eastern.util.network.PacketUtil;
import com.eastern.util.player.EntityUtil;
import com.eastern.util.player.RotationUtil;
import com.eastern.util.raytrace.ClientRayTraceUtil;
import lombok.Getter;
import net.minecraft.entity.LivingEntity;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
///BY Yasl
@Getter
public class Aura extends Module {

    private final ModeValue mode = new ModeValue("Mode", "Switch", "Switch", "Single");
    private final NumberValue switchDelay = new NumberValue("Switch Delay", 500, 0, 2000, 50,
            () -> mode.is("Switch"));

    private final ModeValue attackMode = new ModeValue("CPS Mode", "Delay", "Tick", "Delay", "Hurttime");
    private final NumberValue minCps = new NumberValue("Min CPS", 8, 1, 20, 1,
            () -> attackMode.is("Delay"));
    private final NumberValue maxCps = new NumberValue("Max CPS", 12, 1, 20, 1,
            () -> attackMode.is("Delay"));

    private final ModeValue sortMode = new ModeValue("Priority", "Distance", "Distance", "Health");
    private final NumberValue minRange = new NumberValue("Min Range", 3, 3, 6, 0.05F);
    private final NumberValue maxRange = new NumberValue("Max Range", 3, 3, 6, 0.05F);
    private final NumberValue wallRange = new NumberValue("Wall Range", 3, 0, 6, 0.05F);

    private final ModeValue rotationMode = new ModeValue("Rotation Mode", "Normal", "Normal", "Smooth");
    private final NumberValue minRotationSpeed = new NumberValue("Min Rotation Speed", 180, 0, 180, 5);
    private final NumberValue maxRotationSpeed = new NumberValue("Max Rotation Speed", 180, 0, 180, 5);
    private final NumberValue discoverRange = new NumberValue("Discover Range", 5, 3, 8, 0.05F);

    private final ModeValue autoBlockMode = new ModeValue("Auto Block", "None", "None", "Vanilla");
    private final NumberValue blockRange = new NumberValue("Block Range", 5, 0, 8, 0.05F,
            () -> !autoBlockMode.is("None"));

    private final BoolValue using = new BoolValue("Attack When Using", false);
    private final NumberValue respawnCooldown = new NumberValue("Respawn Cooldown", 10, 0, 20, 1);
    private final BoolValue silentRotation = new BoolValue("Silent Rotation", true);
    private final BoolValue autoDisable = new BoolValue("Auto Disable", false);
    private final BoolValue sprint = new BoolValue("Sprint", true);
    private final BoolValue multiRaycast = new BoolValue("Multi Raycast", true);

    private final List<LivingEntity> targets = new ArrayList<>();
    private final TimerUtil switchTimer = new TimerUtil();
    private final TimerUtil cpsTimer = new TimerUtil();
    private long cpsDelay = 0;
    private LivingEntity target = null;
    private int targetIndex = -1;

    private float[] rotations = null;
    private float currentRotationSpeed = 180f;

    private Vec3d lastSentEye = null;

    private boolean blocking = false;
    private boolean shouldBlock = false;
    private int lastAttackTick = Integer.MIN_VALUE;
    private int lastReleaseTick = Integer.MIN_VALUE;

    public Aura() {
        super("KillAura", Category.Combat);
    }

    @Override
    public void onEnable() {
        reset();
    }

    @Override
    public void onDisable() {
        reset();
    }

    public void reset() {
        switchTimer.reset();
        cpsTimer.reset();
        targets.clear();
        target = null;
        targetIndex = -1;
        rotations = null;
        lastSentEye = null;
        blocking = false;
        shouldBlock = false;
        lastAttackTick = Integer.MIN_VALUE;
        lastReleaseTick = Integer.MIN_VALUE;

        unBlock();
        RotationManager.resetRotations();
    }

    @EventTarget
    public void onUpdate(UpdateEvent event) {
        if (mc.player == null || mc.world == null) return;

        if (!mc.player.isAlive()) {
            if (autoDisable.getValue()) {
                setEnabled(false);
            }
            clearTargetState();
            return;
        }

        if (check()) {
            clearTargetState();
            return;
        }

        shouldBlock = !autoBlockMode.is("None")
                && !getTargets(blockRange.getValue()).isEmpty();
        if (!shouldBlock) {
            unBlock();
        }

        if (!canAttack()) {
            clearTargetState();
            return;
        }

        float range = MathUtil.getRandomInRange(minRange.getValue(), maxRange.getValue());
        targets.clear();
        targets.addAll(getTargets(Math.max(range + 1F, discoverRange.getValue())));

        if (targets.isEmpty()) {
            clearTargetState();
            return;
        }

        if (target != null && !EntityUtil.isSelected(target)) {
            target = null;
        }
        if (mode.is("Switch")) {
            if (target == null || !targets.contains(target)) {
                targetIndex = 0;
                target = targets.getFirst();
                switchTimer.reset();
            } else {
                targetIndex = targets.indexOf(target);
            }

            boolean result = false;
            float wallR = wallRange.getValue();
            if (calculate(target, range, wallR) == null
                    || switchTimer.hasTimeElapsed(switchDelay.getValue().longValue())) {
                switchTimer.reset();
                int trial = 0;
                while (trial < targets.size()) {
                    targetIndex += 1;
                    trial++;
                    if (targetIndex == targets.size()) {
                        targetIndex = 0;
                    }
                    if (targets.get(targetIndex) == target) continue;
                    if (rotateTo(targets.get(targetIndex), range, wallR)) {
                        target = targets.get(targetIndex);
                        result = true;
                        break;
                    }
                }
            }
            if (!result) {
                rotateTo(target, range, wallR);
            }
        } else {
            targetIndex = -1;
            target = null;
            float wallR = wallRange.getValue();
            for (int i = 0; i < targets.size(); i++) {
                if (rotateTo(targets.get(i), range, wallR)) {
                    targetIndex = i;
                    target = targets.get(i);
                    break;
                }
            }
        }

        // 这里Sprint 关闭时无目标不冲刺，不然可能simulation
        if (!sprint.getValue() && target == null) {
            mc.player.setSprinting(false);
        }

        setSuffix(multiRaycast.getValue() ? "Multi" : mode.getValue());
    }


    @EventTarget
    @EventPriority(1000)
    public void onLivingUpdate(LivingUpdateEvent event) {
        if (mc.player == null || mc.world == null || check()) return;
        if (!canAttack()) return;
        if (target == null && !(multiRaycast.getValue() && !targets.isEmpty())) return;

        float range = MathUtil.getRandomInRange(minRange.getValue(), maxRange.getValue());
        tryAttack(range, wallRange.getValue());
    }

    @EventTarget
    public void onMotion(MotionEvent event) {
        if (mc.player == null || mc.world == null || check()) return;

        if (event.isPre()) {
            if (mc.player.isUsingItem() && !blocking) {
                unBlock();
                return;
            }

            int tick = mc.player.age;
            if (tick == lastAttackTick || tick == lastReleaseTick) return;

            if (shouldBlock && canBlock()) {
                doBlock();
            } else if (blocking) {
                unBlock();
            }
        } else {
            lastSentEye = new Vec3d(
                    event.getX(),
                    event.getY() + mc.player.getEyeHeight(mc.player.getPose()),
                    event.getZ());
        }
    }

    private boolean canAttack() {
        return (!mc.player.isUsingItem() || using.getValue())
                && mc.player.age >= respawnCooldown.getValue();
    }

    private void tryAttack(float range, float wallRange) {
        if (multiRaycast.getValue()) {
            for (LivingEntity entity : new ArrayList<>(targets)) {
                if (isRayCastValid(entity, range, wallRange)) {
                    attack(entity);
                    return;
                }
            }
            return;
        }

        if (target == null) return;

        // 双射线,抄袭南方的
        if (isRayCastValid(target, range, wallRange)) {
            attack(target);
        }
    }

    private boolean isRayCastValid(LivingEntity entity, float range, float wallRange) {
        if (entity == null || mc.player == null || mc.world == null) return false;
        if (!canHit(entity, range)) return false;

        float[] serverRot = RotationManager.currentRotations;
        if (serverRot == null) return false;

        Vec3d eye = lastSentEye != null ? lastSentEye : mc.player.getEyePos();
        Box box = entity.getBoundingBox();


        if (wallRange > 0 && ClientRayTraceUtil.overBox(serverRot[0], serverRot[1], eye, wallRange, box, false)) {
            return true;
        }
        return ClientRayTraceUtil.overBox(serverRot[0], serverRot[1], eye, range, box, true);
    }


    private boolean canHit(LivingEntity entity, float range) {
        if (entity == null) return false;
        if (entity.isDead() || !entity.isAlive() || entity.getHealth() <= 0) return false;
        return !(RotationUtil.getDistanceToEntity(entity) > range);
    }

    private void attack(LivingEntity entity) {
        switch (attackMode.getValue()) {
            case "Delay" -> {
                if (!cpsTimer.hasTimeElapsed(cpsDelay)) return;
            }
            case "Hurttime" -> {
                if (entity.hurtTime > 6 && mc.player.fallDistance < 0.2F) return;
            }
            default -> {
            }
        }


        mc.interactionManager.attackEntity(mc.player, entity);
        mc.player.swingHand(Hand.MAIN_HAND);

        if (attackMode.is("Delay")) {
            cpsDelay = (long) (1000 / Math.max(1,
                    MathUtil.getRandomInRange(minCps.getValue(), maxCps.getValue())));
            cpsTimer.reset();
        }

        lastAttackTick = mc.player.age;
    }

    private boolean rotateTo(LivingEntity entity, float range, float wallRange) {
        float[] targetRotation = calculate(entity, range, wallRange);
        if (targetRotation == null) {
            Vec3d fallback = entity.getEyePos().add(0, -0.2, 0);
            targetRotation = RotationUtil.getRotations(fallback);
            setRotations(targetRotation);
            return false;
        }

        currentRotationSpeed = MathUtil.getRandomInRange(
                minRotationSpeed.getValue(), maxRotationSpeed.getValue());
        if (rotationMode.is("Smooth")) {
            currentRotationSpeed *= 0.5F;
        }
        setRotations(targetRotation);
        return true;
    }

    private float[] calculate(LivingEntity entity, float range, float wallRange) {
        if (entity == null || mc.player == null || mc.world == null) return null;

        Box box = entity.getBoundingBox();
        float[] rot = RotationUtil.nearestRotation(box);
        if (rot == null) return null;

        Vec3d eye = lastSentEye != null ? lastSentEye : mc.player.getEyePos();
        double checkRange = Math.max(range, wallRange);

        if (ClientRayTraceUtil.overBox(rot[0], rot[1], eye, checkRange, box, false)) {
            return rot;
        }


        float[] centerRot = RotationUtil.getRotations(box.getCenter());
        if (ClientRayTraceUtil.overBox(centerRot[0], centerRot[1], eye, checkRange, box, false)) {
            return centerRot;
        }

        return null;
    }

    private void setRotations(float[] rotation) {
        rotations = rotation;
        if (!silentRotation.getValue() && mc.player != null) {
            float yaw = mc.player.getYaw()
                    + net.minecraft.util.math.MathHelper.wrapDegrees(rotation[0] - mc.player.getYaw());
            mc.player.setYaw(yaw);
            mc.player.setPitch(rotation[1]);
        }
    }

    private boolean canBlock() {
        return mc.player != null
                && mc.player.getMainHandStack().isIn(ItemTags.SWORDS)
                && !mc.player.isUsingItem()
                && target != null
                && RotationUtil.getDistanceToEntity(target) <= blockRange.getValue();
    }

    private void doBlock() {
        if (mc.player == null || mc.world == null || blocking) return;
        float yaw = RotationManager.currentRotations != null ? RotationManager.currentRotations[0] : mc.player.getYaw();
        float pitch = RotationManager.currentRotations != null ? RotationManager.currentRotations[1] : mc.player.getPitch();
        PacketUtil.sendSequencedPacket(sequence -> new PlayerInteractItemC2SPacket(Hand.MAIN_HAND, sequence, yaw, pitch));
        blocking = true;
    }

    private void releaseBlock() {
        PacketUtil.sendPacket(new PlayerActionC2SPacket(PlayerActionC2SPacket.Action.RELEASE_USE_ITEM,
                BlockPos.ORIGIN, Direction.DOWN));
        blocking = false;
    }

    private void unBlock() {
        if (blocking) {
            releaseBlock();
        }
    }

    public List<LivingEntity> getTargets(float range) {
        List<LivingEntity> result = new ArrayList<>();
        if (mc.player == null || mc.world == null) return result;

        for (LivingEntity entity : instance.getTargetManager().getTargets()) {
            if (EntityUtil.isSelected(entity)
                    && !entity.isDead() && entity.isAlive() && entity.getHealth() > 0
                    && RotationUtil.getDistanceToEntity(entity) <= range) {
                result.add(entity);
            }
        }

        result.sort(sortTargets());
        return result;
    }

    public Comparator<LivingEntity> sortTargets() {
        if (sortMode.is("Health")) {
            return Comparator.comparingDouble(entity -> entity.getHealth() + entity.getAbsorptionAmount());
        }
        return Comparator.comparingDouble(RotationUtil::getDistanceToEntity);
    }

    public MovementCorrection getEffectiveMovementCorrection() {
        return silentRotation.getValue() ? MovementCorrection.Silent : MovementCorrection.None;
    }

    private void clearTargetState() {
        target = null;
        rotations = null;
    }

    private boolean check() {
        if (mc.player == null || mc.world == null) return true;
        return mc.player.isSpectator();
    }
}
