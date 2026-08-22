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










/////垃圾ai写的东西，等待修复

















/**
 * Velocity - 击退控制模块（Lyasim NextGen Alink 移植 + Grim 源码验证，1.21.11 Fabric）
 *
 * 【Grim 源码验证（Grim-2.0/KnockbackHandler.java）】
 * AntiKB 检查：服务端发 KB 时用两个 transaction 包裹（velocity sandwich），
 * prediction 完成时若 KB offset > 0.001（threshold）→ flag。
 * 结论：任何"扣押/取消 KB 包"的方案（Rise 放方块、直接 cancel）在现代 Grim 2.0 上
 * 必然 flag AntiKB——KB 必须体现在客户端后续移动里。
 *
 * 【Grim】= Lyasim GrimAC Alink 攻击削减（本模块默认与主力）
 * 1. KB 包【放行】（客户端正常应用 KB → Grim 的 AntiKB offset 合法）
 * 2. 受击后落地瞬间，对目标（Aura 目标/准星实体，距离 ≤ 3）发起连续攻击：
 *    attackEntity 完整 vanilla 路径（包序 ATTACK→ANIMATION→SPRINT→FLYING 合规）
 *    + 每次攻击本地速度 ×0.6（1.8 攻击 KB 减免语义，Grim 可能性树兼容）
 * 3. 攻击间隔 2 tick，共 AttackAmount 次 → 水平 KB 削减至 0.6^N
 *    （默认 5 次 ≈ 0.078，即 ~92% 削减；服务端接受的合法路径）
 * 4. 削减失败保护：10 tick 内无攻击机会（无目标/非冲刺）→ 放弃，吃满 KB
 * 5. 环境防护：死亡/水中/岩浆/攀爬/蛛网/NoSlow Swap 工作中 不处理（Lyasim shouldIgnore）
 *
 * 【Standard】经典百分比削减
 *   修改包内 velocity（EntityVelocityUpdateS2CPacketAccessor），会爆 Grim
 *   Simulation/AntiKB（位置与预测不符），仅适合无反作弊服务器。
 */
public class Velocity extends Module {

    // ========== 模式 ==========
    public final ModeValue mode = new ModeValue("Mode", "Grim", "Grim", "Standard");

    // ========== Grim（Lyasim Alink） ==========
    public final NumberValue attackAmount = new NumberValue("AttackAmount", 5.0F, 1.0F, 20.0F, 1.0F, () -> mode.is("Grim"));
    public final NumberValue attackRange = new NumberValue("AttackRange", 3.0F, 1.0F, 6.0F, 0.1F, () -> mode.is("Grim"));

    // ========== Standard ==========
    public final NumberValue horizontal = new NumberValue("Horizontal", 90.0F, 0.0F, 100.0F, 1.0F, () -> mode.is("Standard"));
    public final NumberValue vertical = new NumberValue("Vertical", 100.0F, 0.0F, 100.0F, 1.0F, () -> mode.is("Standard"));

    // ========== 运行时状态（Grim Alink） ==========
    private boolean awaitingReduce;    // KB 已应用，等待落地攻击削减
    private int reduceTicks;           // 等待计时（超时放弃）
    private Entity attackTarget;       // 削减攻击目标
    private int attacksRemaining;      // 剩余攻击次数
    private int attackCooldown;        // 攻击间隔（2 tick 一击）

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

    // ========== 收包（netty 线程：KB 到达标记，不扣押不取消） ==========
    @EventTarget
    public void onPacket(PacketEvent event) {
        if (event.getType() != PacketEvent.Type.Received) return;
        if (mc.player == null || mc.world == null) return;
        if (!mode.is("Grim")) {
            // Standard：百分比改包（netty 线程改字段安全，包尚未 apply）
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

        // Grim 模式：KB 包放行应用（AntiKB 合规），仅标记待削减
        if (event.getPacket() instanceof EntityVelocityUpdateS2CPacket velocity
                && velocity.getEntityId() == mc.player.getId()) {
            Vec3d kb = velocity.getVelocity();
            boolean rising = kb.y > 0.0;
            double strength = Math.sqrt(kb.x * kb.x + kb.z * kb.z);

            // 有效击退：上升 + 水平强度 > 0.1 + 环境安全（Lyasim 条件）
            if (rising && strength > 0.1 && !shouldIgnore()) {
                awaitingReduce = true;
                reduceTicks = 0;
            }
        }
    }

    // ========== 主线程 tick（攻击削减状态机） ==========
    @EventTarget
    public void onUpdate(UpdateEvent event) {
        if (mc.player == null || mc.world == null) return;
        setSuffix(mode.getValue());
        if (!mode.is("Grim")) return;

        // 攻击间隔冷却
        if (attackCooldown > 0) {
            attackCooldown--;
        }

        // 攻击序列进行中
        if (attacksRemaining > 0 && attackTarget != null) {
            // 不检查 isSprinting：attackEntity 完整路径会 setSprinting(false)（w-tap 语义），
            // 第一击后 sprint 必然 false → 带 sprint 前置会卡死后续攻击
            if (attackCooldown <= 0) {
                doReduceAttack(attackTarget);
            }
            return;
        }

        // 等待削减：KB 动量最大时削减才有效（等落地/等太久动量都被摩擦消耗 → 无效果）
        if (awaitingReduce) {
            if (shouldIgnore() || ++reduceTicks > 10) {
                // 超时/环境恶化 → 放弃（吃满 KB，宁可不削减也不冒险）
                awaitingReduce = false;
                return;
            }

            // 延迟 2 tick：KB 包标记在 netty 线程，serverVelocity 缓存到下一 tick baseTick
            // 才真正加进 velocity —— 第 2 tick 攻击时 KB 动量已在 client velocity 里 ✓
            if (reduceTicks < 2) return;

            Entity target = findAttackTarget();
            if (target != null) {
                attackTarget = target;
                attacksRemaining = attackAmount.getValue().intValue();
                attackCooldown = 0;
                awaitingReduce = false;
                doReduceAttack(target); // 立即第一击
            }
        }
    }

    // ========== 削减攻击（Lyasim doAttack：vanilla 攻击路径 + 本地 0.6x） ==========
    private void doReduceAttack(Entity target) {
        if (mc.player == null || mc.interactionManager == null || !target.isAlive()) {
            resetState();
            return;
        }

        // 完整 vanilla 路径（包序 ATTACK→ANIMATION→SPRINT→FLYING 由事件时序保证，
        // 本地 sprint reset = vanilla w-tap 语义，服务端 metadata 自动同步）
        mc.interactionManager.attackEntity(mc.player, target);
        mc.player.swingHand(net.minecraft.util.Hand.MAIN_HAND);

        // 1.8 攻击 KB 减免语义：本地速度 ×0.6（Lyasim 同款）
        mc.player.setVelocity(mc.player.getVelocity().multiply(0.6D, 1.0D, 0.6D));

        attacksRemaining--;
        attackCooldown = 2; // Lyasim：每 2 tick 一击

        if (attacksRemaining <= 0) {
            attackTarget = null;
        }
    }

    // ========== 目标查找（Lyasim getAttackTarget：Aura 目标 → 准星实体） ==========
    private Entity findAttackTarget() {
        // Aura 当前目标优先
        Aura aura = getModule(Aura.class);
        if (aura != null && aura.isEnabled()) {
            LivingEntity auraTarget = currentAuraTarget(aura);
            if (auraTarget != null && isTargetValid(auraTarget)) {
                return auraTarget;
            }
        }

        // 准星实体（crosshairTarget）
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

    /** AABB 最近点距离（Lyasim getAABBDistance） */
    private double getAABBDistance(Entity entity) {
        if (mc.player == null) return Double.MAX_VALUE;
        Vec3d eyePos = mc.player.getEyePos();
        Box box = entity.getBoundingBox();
        double clampedX = Math.max(box.minX, Math.min(eyePos.x, box.maxX));
        double clampedY = Math.max(box.minY, Math.min(eyePos.y, box.maxY));
        double clampedZ = Math.max(box.minZ, Math.min(eyePos.z, box.maxZ));
        return eyePos.distanceTo(new Vec3d(clampedX, clampedY, clampedZ));
    }

    // ========== 环境防护（Lyasim shouldIgnore 简化） ==========
    private boolean shouldIgnore() {
        if (mc.player == null || mc.world == null) return true;
        if (mc.player.isDead() || !mc.player.isAlive() || mc.player.getHealth() <= 0.0F) return true;
        if (mc.player.isSpectator() || mc.player.getAbilities().flying) return true;
        if (mc.player.isInLava() || mc.player.isTouchingWater() || mc.player.isClimbing()) return true;
        if (mc.world.getBlockState(mc.player.getBlockPos()).getBlock()
                instanceof net.minecraft.block.CobwebBlock) return true;

        // NoSlow Swap 流程进行中（Lyasim：避免状态机互相干扰）
        NoSlow noSlow = getModule(NoSlow.class);
        return noSlow != null && noSlow.isEnabled() && noSlow.isWorking();
    }
}
