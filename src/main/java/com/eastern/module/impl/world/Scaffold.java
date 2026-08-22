package com.eastern.module.impl.world;

import com.eastern.event.base.annotation.EventTarget;
import com.eastern.event.impl.*;
import com.eastern.management.RotationManager;
import com.eastern.management.movement.MovementCorrection;
import com.eastern.mixin.accessor.LivingEntityAccessor;
import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.module.value.impl.ModeValue;
import com.eastern.module.value.impl.NumberValue;
import com.eastern.util.block.BlockData;
import com.eastern.util.misc.MathUtil;
import com.eastern.util.network.PacketUtil;
import com.eastern.util.math.RandomUtils;
import com.eastern.util.player.FallingPlayerSIM;
import com.eastern.util.player.InventoryUtil;
import com.eastern.util.player.MovementUtil;
import com.eastern.util.player.MovementUtils;
import com.eastern.util.player.PlayerUtils;
import com.eastern.util.player.SlotUtils;
import com.eastern.util.raytrace.RayTraceSIM;
import com.eastern.util.rotation.Rotation;
import com.eastern.util.rotation.RotationUtils;
import lombok.Getter;
import net.minecraft.block.*;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.c2s.play.HandSwingC2SPacket;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.*;

import java.util.*;

import static java.lang.Math.*;

/**
 * Scaffold - 自动搭路模块（重写版：Southside NextGen 主体 + Eastern Grim 合规适配）
 *
 * 架构（SSNG 1.21.4 移植，对照 OpenSSNGScaffoldAndClutch-main/Scaffold.java）：
 * - onUpdate(UpdateEvent, tick HEAD)：目标方块搜索 + Clutch 预测 + 旋转计算（= SSNG onRotation）
 * - onMotion PRE（flying 之前）：place()（= SSNG onRotationApplied）
 *   包序 PLAYER_BLOCK_PLACEMENT → [ANIMATION] → FLYING = vanilla（Grim PacketOrderO/Post 合规）
 * - getBRot：Telly 状态机（onGroundTicks/offGroundTicks + Smoothed/SafeMode + yaw clamp 平滑）
 * - Clutch：FallingPlayerSIM 预测 2tick + safeDistance 大 KB 自救 + box.contains 普通下落自救
 *   + rotateCount<8 时 MovementUtils.cancelMove（保留 Y 速度防 Simulation）
 * - DuplicateRotPlace：pitchDiff 重复检测跳过放置 + 旋转微 jitter
 *
 * 相比 SScaffold（旧移植版）的修复：
 * 1. 补回 SSNG 遗漏的 jumpingCooldown = 2（groundTicks==1 时强制 2tick 跳跃延迟，
 *    SScaffold 完全漏掉了这句 → Telly 节奏错误）
 * 2. 移除 rotationAbuse（刷 interactItem 包：Eastern 没有 PacketOrderManager 标记，
 *    会爆 Grim PacketOrderF/O）
 * 3. 移除 blockFly（依赖 ServerPacketManager 包扣押，Eastern 没有）
 * 4. 融合老 Scaffold（Zen 系）的 SafeWalk 边缘检测 + Phase 碰撞箱检查
 *
 * Grim 合规要点（沿用 Aura 重写的结论）：
 * - place() 在 MotionEvent PRE = flying 之前（vanilla handleInputEvents 时机）
 * - sneak/sprint 包由 vanilla tickMovement + MixinClientPlayerEntity 处理（sprint 包在动作包后）
 * - 旋转经 RotationManager（yaw 同余角防 AimModulo360 + GCD 量化防 AimDuplicateLook）
 */
public class Scaffold extends Module {

    // ========== 模式（SSNG：Telly/Snap/Normal） ==========
    public final ModeValue mode = new ModeValue("Mode", "Telly", "Telly", "Snap", "Normal");

    // ========== Telly 设置（SSNG） ==========
    public final NumberValue placeTick = new NumberValue("PlaceTick", 1.0F, 1.0F, 5.0F, 1.0F, () -> mode.is("Telly"));
    public final NumberValue rotTick = new NumberValue("RotationTick", 1.0F, 1.0F, 5.0F, 1.0F, () -> mode.is("Telly"));
    public final BoolValue smoothed = new BoolValue("Smoothed", true, () -> mode.is("Telly"));
    public final BoolValue safeMode = new BoolValue("SafeMode", false, () -> mode.is("Telly") && smoothed.getValue());
    public final BoolValue testOnGround = new BoolValue("TestOnGround", false, () -> mode.is("Telly") && smoothed.getValue() && safeMode.getValue());
    public final BoolValue noUptelly = new BoolValue("NoUptelly", true, () -> mode.is("Telly"));
    public final BoolValue randomSlow = new BoolValue("SlowUpTelly", false, () -> mode.is("Telly"));
    public final BoolValue snap = new BoolValue("Snap", false, () -> mode.is("Telly"));
    public final ModeValue jumpMode = new ModeValue("JumpMode", "Normal", "Normal", "Parkour", "None");

    // ========== Eagle / SafeWalk（SSNG Eagle + 老 Scaffold SafeWalk） ==========
    public final BoolValue eagle = new BoolValue("Eagle", false, () -> !mode.is("Telly"));
    public final NumberValue tellyEagleTick = new NumberValue("EagleTick", 1.0F, 1.0F, 5.0F, 1.0F, eagle::getValue);
    public final NumberValue keepEagleSneakTick = new NumberValue("KeepEagleTick", 1.0F, 1.0F, 5.0F, 1.0F, eagle::getValue);
    public final BoolValue safeWalk = new BoolValue("SafeWalk", true, () -> !mode.is("Telly"));
    public final NumberValue edgeDistance = new NumberValue("EdgeDistance", 0.3F, 0.05F, 0.5F, 0.05F, safeWalk::getValue);

    // ========== 通用 ==========
    public final ModeValue blockSlotMode = new ModeValue("BlockSlotMode", "Farthest", "Farthest", "MostBlocks");
    public final NumberValue safeDistance = new NumberValue("ClutchSafeDistance", 4.5F, 1.0F, 5.0F, 0.25F);
    public final BoolValue fixRotation = new BoolValue("FixRotation", true);
    public final BoolValue noSwing = new BoolValue("No Swing", false);

    // ========== 隐藏高级（SSNG 同款） ==========
    private final BoolValue duplicateRotPlace = new BoolValue("DuplicateRotPlace", true);
    private final BoolValue interactItem = new BoolValue("InteractItem", false);

    // ========== SSNG 黑名单 ==========
    public static final List<Block> invalidBlocks = Arrays.asList(
            Blocks.ENCHANTING_TABLE, Blocks.OAK_SIGN, Blocks.CHEST, Blocks.ENDER_CHEST,
            Blocks.TRAPPED_CHEST, Blocks.ANVIL, Blocks.SAND, Blocks.COBWEB, Blocks.TORCH,
            Blocks.CRAFTING_TABLE, Blocks.FURNACE, Blocks.WATER_CAULDRON, Blocks.DISPENSER,
            Blocks.STONE_PRESSURE_PLATE, Blocks.BAMBOO_PRESSURE_PLATE, Blocks.NOTE_BLOCK,
            Blocks.DROPPER, Blocks.TNT, Blocks.REDSTONE_TORCH, Blocks.DAYLIGHT_DETECTOR,
            Blocks.OAK_BUTTON, Blocks.ACACIA_BUTTON, Blocks.BIRCH_BUTTON, Blocks.CRIMSON_BUTTON,
            Blocks.CHERRY_BUTTON, Blocks.DARK_OAK_BUTTON, Blocks.JUNGLE_BUTTON, Blocks.STONE_BUTTON,
            Blocks.WARPED_BUTTON, Blocks.SPRUCE_BUTTON
    );

    // ========== 运行时状态（SSNG） ==========
    private SlotData slot;
    private SlotData blockSlot;
    private int startHotbarCount = 1;
    private boolean canPlace;
    private BlockData blockData;
    private BlockData lastBlockData;
    private int rotateCount = 0;
    private double posY;
    private BlockPos lastPlacePosition = null;
    private float lastPlacedDeltaX = 0.0f; // 上次成功放置时的 yaw 变化量（Grim DuplicateRotPlace 语义）
    private int tellyJumpTicks;
    private boolean waitingForEagleSneak;
    private Rotation lastRotation;
    private Rotation rot;
    private int oldSlot;
    private int placeCount = 0;
    private int ups = 0;
    // SafeWalk sneak 状态（本 tick 是否应按 sneak）
    private boolean shouldSneakThisTick = false;

    // ========== 方块计数数据（渲染由 ScaffoldCounterModule HUD 完成） ==========
    private final Deque<Long> placeTimes = new ArrayDeque<>(); // 1s 滑动窗口 → b/s

    public Scaffold() {
        super("Scaffold", Category.World);
    }

    /** 供 RotationManager 消费：SSNG 语义的"当前设置旋转"（setRotation 即最终值） */
    public Rotation getRot() {
        return rot;
    }

    @Override
    public void onEnable() {
        placeCount = 0;
        ups = 0;
        placeTimes.clear();
        if (mc.player == null) return;

        lastRotation = new Rotation(mc.player.getYaw(), mc.player.getPitch());
        this.slot = new SlotData(mc.player.getInventory().getSelectedSlot(), Hand.MAIN_HAND);
        this.oldSlot = mc.player.getInventory().getSelectedSlot();
        this.blockSlot = null;
        startHotbarCount = Math.max(1, getBlockCountHotbar());
        blockData = null;
        lastBlockData = null;
        canPlace = true;
        lastPlacePosition = null;
        lastPlacedDeltaX = 0.0f;

        tellyJumpTicks = 0;
        waitingForEagleSneak = false;
        shouldSneakThisTick = false;
        rotateCount = 0;

        rot = null;
    }

    @Override
    public void onDisable() {
        if (mc.player == null) return;
        mc.player.getInventory().setSelectedSlot(oldSlot);
        mc.options.sneakKey.setPressed(false);
        MovementUtils.resetMove();
        rotateCount = 0;
        RotationManager.resetRotations();
    }

    // ========== onUpdate：主逻辑（= SSNG onRotation，tick HEAD） ==========
    @EventTarget
    public void onUpdate(UpdateEvent event) {
        if (mc.player == null || mc.world == null) return;
        setSuffix(mode.getValue());

        // 更新射线眼位 + 地面 tick 计数（SSNG 由 Mixin 每 tick 调，Eastern 在此补偿）
        RayTraceSIM.updateEyePos();
        PlayerUtils.updateTicks();

        this.blockSlot = null;

        // 1. 槽位选择（SSNG：副手 → 主手(Farthest) / MostBlocks）
        if (InventoryUtil.isFullBlock(mc.player.getOffHandStack()) && isValid(mc.player.getOffHandStack().getItem())) {
            this.blockSlot = new SlotData(SlotUtils.OFFHAND, Hand.OFF_HAND);
        }
        if (blockSlot == null && !blockSlotMode.is("MostBlocks")) {
            if (InventoryUtil.isFullBlock(mc.player.getMainHandStack()) && isValid(mc.player.getMainHandStack().getItem())) {
                this.blockSlot = new SlotData(mc.player.getInventory().getSelectedSlot(), Hand.MAIN_HAND);
            }
        }
        if (blockSlot == null) {
            int hotbarSlot = getHotbarBlockSlot();
            if (hotbarSlot != -1) {
                this.blockSlot = new SlotData(hotbarSlot, Hand.MAIN_HAND);
            }
        }
        if (this.blockSlot == null || blockSlot.check()) {
            MovementUtils.resetMove();
            return;
        }

        // 2. posY 维护（SSNG：落地/按跳跃时更新基准 Y）
        if (mc.player.isOnGround()) {
            posY = floor(mc.player.getY() - 1);
        }
        if (mc.options.jumpKey.isPressed()) {
            posY = mc.player.getBlockY() - 1;
        }

        // 3. 目标方块搜索（SSNG：脚下方块可放 → getBlockData 同层；否则全向搜索）
        BlockData possible = RayTraceSIM.isIgnoredBlock(mc.world.getBlockState(
                new BlockPos(
                        (int) floor(mc.player.getX()),
                        (int) floor(mc.player.getY()),
                        (int) floor(mc.player.getZ()))
        )) ?
                getBlockData(new BlockPos(
                        (int) floor(mc.player.getX()),
                        (int) posY,
                        (int) floor(mc.player.getZ()))
                ) : null;
        if (possible != null) {
            blockData = possible;
        }
        lastBlockData = possible;

        // 4. canPlace 决策（SSNG：Normal 直通 / Snap 脚下为空 / Telly offGroundTicks）
        if (mode.is("Normal")) {
            canPlace = true;
        } else if (mode.is("Snap")) {
            canPlace = doesNotContainBlock(1);
        } else {
            canPlace = PlayerUtils.offGroundTicks >= placeTick.getValue().intValue();
            if (safeMode.getValue() && testOnGround.getValue() && !canPlace && mc.options.jumpKey.isPressed()) {
                canPlace = PlayerUtils.onGroundTicks == 1;
            }
        }

        // 5. 切换到 blockSlot（SSNG）
        if (this.blockSlot.hand().equals(Hand.MAIN_HAND)) {
            mc.player.getInventory().setSelectedSlot(this.blockSlot.slot());
        }

        // 6. Clutch 预测（SSNG：FallingPlayer 2tick 预测 + 大 KB/普通下落自救）
        FallingPlayerSIM fallingPlayer = new FallingPlayerSIM(mc.player);
        boolean reachable = true;
        fallingPlayer.calculate(1);
        Vec3d nextEyePos = fallingPlayer.getEyePos(); // 1 tick 后眼位
        fallingPlayer.calculate(1); // 再预测 1 tick（共 2）
        BlockData placement = getBlockData(new BlockPos(
                (int) floor(mc.player.getX()),
                (mc.player.getBlockY() - 1),
                (int) floor(mc.player.getZ()))
        );
        boolean forceRotation = false;
        if (placement != null) {
            if (safeMode.getValue() && testOnGround.getValue() && PlayerUtils.onGroundTicks == 1 && mc.options.jumpKey.isPressed()) {
                forceRotation = true;
            }
            double distance = nextEyePos.distanceTo(placement.pos().toCenterPos());
            // 大 KB 自救：1tick 后眼位到目标中心太远 或 方块高于 2tick 预测 Y → 不可达。
            // 【真坠落守卫】placement.Y > 预测Y 必须同时满足"预测 Y 已跌破脚下支撑层"：
            // Telly 跳跃越过桥边缘瞬间，脚下格无支撑 → 全向搜索会拿到前方/附近【同层】方块
            // （前方块 Y == playerBlockY > 下落段预测 Y）→ 无守卫时误判坠落 → cancelMove 清
            // 速度 → 弧线塌 + 空中保留的 W 输入 vs 客户端静止 → Simulation 偏移 → 垂直
            // 下坠掉进目标格才放 → Phase/GroundSpoof 连环爆。正常 Telly 弧线预测 Y 永远
            // 不会跌破支撑层（playerBlockY-1），大 KB 真坠落 2tick 即掉 1+ 格 → 守卫不影响。
            boolean reallyFalling = fallingPlayer.getY() < mc.player.getBlockY() - 1;
            if (distance >= safeDistance.getValue().doubleValue()
                    || (placement.pos().getY() > fallingPlayer.getY() && reallyFalling)) {
                canPlace = true;
                reachable = false;
                blockData = lastBlockData = placement;
            }
        }
        if (blockData != null) {
            var box = new Box(this.blockData.pos())
                    .withMinY(this.blockData.pos().getY() - 1)
                    .withMaxY(this.blockData.pos().getY() + 1);
            // 普通下落自救：方块高于预测 Y 且玩家不在安全盒内（防碰撞箱冲突/Phase）。
            // 【同款真坠落守卫】见上方注释：Telly 越过桥边缘时全向搜索拿到前方同层方块，
            // blockData.Y (同层) > 下落段预测 Y 会误触发 → 清速度毁弧线 + Simulation 偏移。
            // 只有预测 Y 跌破脚下支撑层（真掉桥）才允许自救锁定。
            if (blockData.pos().getY() > fallingPlayer.getY()
                    && fallingPlayer.getY() < mc.player.getBlockY() - 1
                    && !box.contains(new Vec3d(mc.player.getX(), mc.player.getY(), mc.player.getZ()))) {
                canPlace = true;
                reachable = false;
                posY = mc.player.getBlockY() - 1;
                blockData = lastBlockData = getBlockData(new BlockPos(
                        (int) floor(mc.player.getX()),
                        (int) floor(posY),
                        (int) floor(mc.player.getZ()))
                );
            }
        }
        // Clutch 触发锁定：【空中绝不清速度】（Grim 物理演化红线，Simulation 根因）。
        // Grim 可能性树只按物理演化预测（输入/重力/摩擦），没有"速度无中生有消失"分支：
        // 空中清 X/Z 速度 → 客户端垂直下落 vs 服务端按跳跃抛物线预测 → offset 累计
        // 1.5~2.0 格（= 跳跃水平轨迹总位移）→ Simulation 连环 flag + 弧线被毁坠桥。
        // 误触发主路径：Telly 跳跃中脚下格脱离 → 全向搜索抓到 3-5 格外方块 →
        // distance ≥ safeDistance（大KB分支）→ 旧版在此清速度 → 必坠。
        // 空中自救完全依赖"强制提前放置"（canPlace=true + 旋转锁定 + place()），
        // 物理演化不中断则 Grim 预测始终吻合。
        if (!reachable && rotateCount < 8) {
            if (mc.player.isOnGround()) {
                MovementUtils.cancelMove();          // 地面：清速度（配合地面清输入 = 两侧一致静止）
            } else {
                MovementUtils.cancelMove = true;     // 空中：仅设标志（getBRot 旋转锁定），速度保持
            }
            rotateCount++;
        } else {
            rotateCount = 0;
            // 标志必须释放（rotateCount 满 8 或 reachable 恢复）：悬挂的 cancelMove
            // 会让 getBRot 永远走锁定分支 + 地面输入被永久清零 → 失控
            MovementUtils.resetMove();
        }

        // 7. 旋转计算（SSNG getBRot 状态机）+ 同余角归一（覆盖全部 return 路径，防 AimModulo360）
        rot = normalizedRotation(getBRot(forceRotation));

        // 8. DuplicateRotPlace 微 jitter（SSNG：pitch -0.001~0.003 / yaw -0.0001~0.0003）
        if (duplicateRotPlace.getValue() && rot != null) {
            rot.pitch -= RandomUtils.generateRandomFloat(0.001f, 0.003f);
            rot.yaw -= RandomUtils.generateRandomFloat(0.0001f, 0.0003f);
            rot.clampPitch();
        }

        // 9. lastPitchDiff 更新（place() 的 DuplicateRotPlace 检查依赖）
        if (lastRotation != null && rot != null) {
            PlayerUtils.lastPitchDiff = Math.abs(rot.pitch - lastRotation.pitch);
        }

        // 10. 命中检测 → 释放移动锁定（SSNG：didHitBlockFace 为 true = raycast 失败/无目标 → 释放）
        if (didHitBlockFace(blockData, rot)) {
            MovementUtils.resetMove();
            rotateCount = 0;
        }

        // 11. GCD 灵敏度量化（SSNG fixRotation：防 AimDuplicateLook）
        if (fixRotation.getValue() && rot != null) {
            rot.fixedSensitivity(mc.options.getMouseSensitivity().getValue().floatValue());
        }

        // 12. 应用旋转（RotationManager 内部再做同余角 + 平滑，flying 包 yaw 域连续）
        if (rot != null) {
            RotationManager.setRotations(new float[]{rot.yaw, rot.pitch}, 180.0, MovementCorrection.Silent);
        }

        if (blockData == null) return;
        if (mc.player.isSpectator()) {
            setEnabled(false);
            return;
        }

        // 13. Eagle sneak 计时（SSNG：非 Telly 模式，EagleTick 按下 / +KeepEagleTick 释放）
        shouldSneakThisTick = false;
        if (mode.is("Telly")) return;
        if (waitingForEagleSneak) {
            tellyJumpTicks++;
            if (tellyJumpTicks == tellyEagleTick.getValue().intValue() && !mc.options.sneakKey.isPressed()) {
                shouldSneakThisTick = true;
            }
            if (tellyJumpTicks == tellyEagleTick.getValue().intValue() + keepEagleSneakTick.getValue().intValue()) {
                waitingForEagleSneak = false;
                tellyJumpTicks = 0;
            }
        }
    }

    // ========== getBRot：Telly 旋转状态机（SSNG） ==========
    private Rotation getBRot(boolean forceRotation) {
        Rotation rotation = blockData != null
                ? RotationUtils.getClosestToBlockFace(blockData.pos(), blockData.facing(),
                        RotationUtils.getServerRotation().yaw, RotationUtils.getServerRotation().pitch)
                : null;

        if (rotation == null) {
            // fallback：yaw±100 取距服务端旋转更近者（SSNG）
            if (RotationUtils.normalizeYawDiff(mc.player.getYaw() + 100f, RotationUtils.getServerRotation().yaw)
                    < RotationUtils.normalizeYawDiff(mc.player.getYaw() - 100f, RotationUtils.getServerRotation().yaw)) {
                rotation = new Rotation(mc.player.getYaw() + 100f, RotationUtils.getServerRotation().pitch);
            } else {
                rotation = new Rotation(mc.player.getYaw() - 100f, RotationUtils.getServerRotation().pitch);
            }
        }

        if (MovementUtils.cancelMove) {
            // Clutch 锁定中：直接锁方块面（blockData 为空时回退 fallback，防 NPE）
            return blockData != null
                    ? RotationUtils.getClosestToBlockFace(blockData.pos(), blockData.facing(),
                            RotationUtils.getServerRotation().yaw, RotationUtils.getServerRotation().pitch)
                    : rotation;
        }

        double diff = RotationUtils.yawDiffDirectly(rotation.yaw, RotationUtils.getServerRotation().yaw);

        if (mode.is("Telly")) {
            // 按住跳跃 + NoUptelly：直接锁方块（SSNG）
            if (mc.options.jumpKey.isPressed() && noUptelly.getValue()) {
                return rotation;
            }
            if (mc.options.jumpKey.isPressed() && randomSlow.getValue()) {
                ups++;
                if (ups % 2 == 0) {
                    return rotation;
                }
            }
            if (smoothed.getValue() && (PlayerUtils.offGroundTicks < rotTick.getValue().intValue() || safeMode.getValue())) {
                if (PlayerUtils.onGroundTicks > 0) {
                    if (safeMode.getValue() && (!testOnGround.getValue() || mc.options.jumpKey.isPressed())) {
                        switch (PlayerUtils.onGroundTicks) {
                            case 1 -> {
                                if (!forceRotation) {
                                    // 落地第 1 tick：yaw 平滑减半 + pitch 75.5（SSNG）
                                    rotation.yaw = RotationUtils.getServerRotation().getYaw()
                                            + RotationUtils.smooth((float) diff, (float) (diff / 2f));
                                    rotation.pitch = 75.5f;
                                } else {
                                    rotation = RotationUtils.getClosestToBlockFace(blockData.pos(), blockData.facing(),
                                            mc.player.getYaw(), RotationUtils.getServerRotation().pitch);
                                }
                                // SSNG：mc.player.jumpingCooldown = 2（SScaffold 移植时遗漏，此处补回）
                                ((LivingEntityAccessor) mc.player).setJumpingCooldown(2);
                            }
                            case 2 -> {
                                // 落地第 2 tick：锁定玩家 yaw（SSNG）
                                return new Rotation(mc.player.getYaw(), 75.5f);
                            }
                        }
                    } else {
                        return new Rotation(mc.player.getYaw(), 75.5f);
                    }
                } else {
                    // 空中：yaw clamp 平滑（offGround==1 → 80，其余 50，减随机 jitter 防卡顿）（SSNG）
                    float smooth = switch (PlayerUtils.offGroundTicks) {
                        case 1 -> 80f;
                        default -> 50.0f;
                    };
                    smooth -= RandomUtils.generateRandomFloat(0.001f, 0.005f);
                    rotation.yaw = RotationUtils.getServerRotation().getYaw() + RotationUtils.smooth((float) diff, smooth);
                }
            } else {
                // 未平滑路径：空中前 rotTick tick 抬头 85°（SSNG）
                if (snap.getValue() && mc.options.jumpKey.isPressed()) {
                    if (lastBlockData == null || PlayerUtils.offGroundTicks < rotTick.getValue().intValue()) {
                        return new Rotation(mc.player.getYaw(), 85.0F + (float) Math.random());
                    }
                } else {
                    if (PlayerUtils.offGroundTicks < rotTick.getValue().intValue()) {
                        return new Rotation(mc.player.getYaw(), 85.0F + (float) Math.random());
                    }
                }
            }
        }

        // lastRotation 已能命中目标面 → 复用（SSNG：减少旋转更新）
        if (lastRotation != null && blockData != null
                && RayTraceSIM.didHitBlockFace(mc.player, lastRotation.yaw, lastRotation.pitch, blockData.pos(), blockData.facing(), true)) {
            return lastRotation;
        }
        // 空中且新旋转不命中 → 沿用 lastRotation + 微调（SSNG）
        if (blockData != null && !alwaysUpdateRot && PlayerUtils.offGroundTicks >= rotTick.getValue().intValue()) {
            if (!RayTraceSIM.didHitBlockFace(mc.player, rotation.yaw, rotation.pitch, blockData.pos(), blockData.facing(), true)
                    && PlayerUtils.offGroundTicks >= rotTick.getValue().intValue()) {
                lastRotation.yaw += (float) Math.random();
                return lastRotation;
            }
        }
        lastRotation = rotation;
        return rotation;
    }

    /**
     * 【Grim AimModulo360】yaw 同余角归一：Grim 该检查的前提是 yaw∈(-360,360)，
     * flying 包 yaw 保持在累积域（桥接转圈后如 710）时直接豁免。
     * 基准必须用 RotationManager.currentRotations（实际发送域），不可用
     * getServerRotation()（返回玩家 wrap 域视角，会把 rot 拉回 wrap 域 →
     * flying 包落回 (-360,360) 且大跳变 → flag）。
     * 归一到 currentRotations 邻域后整条链路锁定已发送域，原始差恒 ≤180。
     */
    private Rotation normalizedRotation(Rotation r) {
        if (r == null) return null;
        float baseYaw = RotationManager.currentRotations != null
                ? RotationManager.currentRotations[0]
                : mc.player.getYaw();
        r.yaw = baseYaw + net.minecraft.util.math.MathHelper.wrapDegrees(r.yaw - baseYaw);
        return r;
    }

    private static final boolean alwaysUpdateRot = false;

    // ========== onMotion PRE：place()（= SSNG onRotationApplied，flying 之前） ==========
    @EventTarget
    public void onMotion(MotionEvent event) {
        if (mc.player == null || mc.world == null) return;

        if (event.isPre()) {
            // sneak 状态切换（SafeWalk 边缘 / Eagle 计时），保证与移动包同帧
            if (mode.is("Telly")) {
                // Telly：eagle 开启时按 placeCount % 4 sneak（SSNG onMoveInput，vanilla tickMovement 自行发包）
                mc.options.sneakKey.setPressed(eagle.getValue() && placeCount % 4 == 0);
            } else {
                boolean shouldSneak = shouldSneakThisTick;
                // SafeWalk：站在方块边缘时按下 sneak（老 Scaffold，检测在 PRE 保证同帧）
                if (safeWalk.getValue() && mc.player.isOnGround() && isOnBlockEdge(edgeDistance.getValue())) {
                    shouldSneak = true;
                }
                mc.options.sneakKey.setPressed(shouldSneak);
            }

            // 【关键】此处不可 updateEyePos！
            // Grim RotationPlace 校验用上一 flying 的位置做射线起点（player.x/y/z），
            // PRE 阶段玩家已移动到本 tick 新位置，刷新会让射线起点偏移 ~0.3格 → miss → flag。
            // eyePos 保持 onUpdate（tick HEAD = 上一 flying 位置）缓存的值（SSNG 同款时机）。
            place();
        }
    }

    // ========== place：放置方块（SSNG，含 Phase 检查增强） ==========
    private void place() {
        if (blockData == null || rot == null) return;
        if (mc.interactionManager == null) return;
        if (!canPlace) return;

        // 【Grim RotationPlace 对齐】SSNG 原版语义：place() 用"当前设置的旋转"（rot），
        // RotationManager 以 speed=180 单步消费 rot → 实际发送的 R_N ≈ rot（仅 GCD 量化级
        // 偏差 <0.2°，面中心 ±0.3 随机点容差内），Grim 的 (R_N,R_N) 校验组合与本地验证等价。
        // eyePos = tick HEAD 缓存的上一 flying 眼位（与 Grim 校验起点一致）。
        BlockHitResult block = RayTraceSIM.getFacedBlock(rot.yaw, rot.pitch);
        if (!RayTraceSIM.didHitBlockFace(mc.player, rot.yaw, rot.pitch, blockData.pos(), blockData.facing(), true)) {
            return;
        }

        if (this.blockSlot.hand().equals(Hand.MAIN_HAND)) {
            mc.player.getInventory().setSelectedSlot(this.blockSlot.slot());
        }

        // DuplicateRotPlace 检查（Grim 真实语义，对照 DuplicateRotPlace.java）：
        // flag 条件 = deltaX(本 tick yaw 变化量) > 2° 且 |deltaX - 上次放置的 deltaX| < 1e-4
        // （快速转头时 yaw 变化量重复）。yaw 不转（≤2°）时 Grim 直接 reward 永不 flag
        // → 稳定搭路（旋转收敛）根本无需跳过；只有"匀速转头中连续放置"才需跳一次。
        // 【错误修复回顾】之前按"旋转值相同"跳过是打偏的：稳定搭路旋转本来就该相同，
        // 大量跳过导致 Telly 漏块坠落。
        if (duplicateRotPlace.getValue() && RotationManager.currentRotations != null
                && RotationManager.lastRotations != null) {
            float deltaX = Math.abs(net.minecraft.util.math.MathHelper.wrapDegrees(
                    RotationManager.currentRotations[0] - RotationManager.lastRotations[0]));
            if (deltaX > 2.0f && lastPlacedDeltaX > 0.0f
                    && Math.abs(deltaX - lastPlacedDeltaX) < 0.0001f) {
                return; // yaw 变化量与上次放置重复 → 跳过本 tick（下 tick delta 自然变化）
            }
        }

        // Phase 检查（老 Scaffold 增强，带容差）：玩家盒【深度相交】才跳过。
        // Telly 下落踩块时脚底轻擦放置盒顶部是正常节奏（放置成功后玩家被顶到方块上
        // 是合法物理），完全 intersects 判定会大量误杀 → 漏块坠落。
        // 收缩 0.2 容差后仍相交 = 玩家身体深处方块内（真 Phase 风险）→ 跳过。
        BlockPos placePos = blockData.pos().offset(blockData.facing());
        if (mc.player.getBoundingBox().expand(-0.2).intersects(new Box(placePos))) {
            return;
        }

        if (interactItem.getValue()) {
            mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
        }

        // 放置（PLAYER_BLOCK_PLACEMENT 在 flying 之前 = vanilla 包序）
        ActionResult result = mc.interactionManager.interactBlock(mc.player, this.blockSlot.hand(), block);

        // 【Grim DuplicateRotPlace 对齐】lastPlacedDeltaX 必须在包发出后【无条件】更新：
        // Grim 的 onPostFlyingBlockPlace 对每个到达的 USE_ITEM_ON 都记录 delta（无论接受
        // 与否）；只在 SUCCESS 时记录会在 FAIL/CONSUME（包已发出）后与 Grim 状态错位
        // → 下次比较用旧值 → 防护失效 → 重复 delta 放置漏放行。
        if (RotationManager.currentRotations != null && RotationManager.lastRotations != null) {
            lastPlacedDeltaX = Math.abs(net.minecraft.util.math.MathHelper.wrapDegrees(
                    RotationManager.currentRotations[0] - RotationManager.lastRotations[0]));
        }

        if (result == ActionResult.SUCCESS) {
            placeCount++;
            placeTimes.addLast(System.currentTimeMillis());
            lastPlacePosition = placePos;
            if (noSwing.getValue()) {
                PacketUtil.sendPacket(new HandSwingC2SPacket(this.blockSlot.hand()));
            } else {
                mc.player.swingHand(this.blockSlot.hand());
            }
        }
    }

    // ========== onMoveInput：Telly 自动跳跃（input 驱动）+ Clutch 自救清零输入 ==========
    // 【Simulation/GroundSpoof 关键】自动跳跃必须走 input 通道（MoveInputEvent.setJumping）：
    // 直接 mc.player.jump() 绕过输入系统 → PlayerInput 包 jump=false → Grim 预测不到跳跃
    // → Y 速度突变 0.42 与预测严重不符 → Simulation 爆 + GroundSpoof。
    // input 驱动：PlayerInput 包带 jump=true，vanilla tickMovement 自然跳跃，预测精确一致。
    @EventTarget
    public void onMoveInput(MoveInputEvent event) {
        if (mc.player == null) return;

        // Clutch 锁定中的输入清零：仅地面（Normal 贴地防 Simulation 偏移/走停循环）。
        // Ground-only input zeroing (Normal anti-Simulation); NEVER zero airborne (SSNG vanilla):
        // Telly arc relies on airborne horizontal momentum - nearby blocks falsely trigger
        // reachable=false, zeroing input kills air acceleration -> vertical fall, plus blocks
        // block the raycast -> didHitBlockFace fails -> lock never releases -> permanent input
        // zero -> total loss of control crash. SSNG only zeroes velocity (cancelMove) in air.
        if (mc.player.isOnGround() && rotateCount > 0) {
            event.setForward(0);
            event.setStrafe(0);
            event.setJumping(false);
            return;
        }

        if (this.blockSlot == null || blockSlot.check()) return;

        // Telly 自动跳跃（老 Zen Scaffold input 驱动方式，SSNG 条件）
        if (PlayerUtils.onGroundTicks > (smoothed.getValue() && safeMode.getValue() && !testOnGround.getValue() ? 1 : 0)
                && !mc.options.jumpKey.isPressed() && MovementUtil.isMoving() && mode.is("Telly")) {

            switch (jumpMode.getValue()) {
                case "None" -> {
                    return;
                }
                case "Parkour" -> {
                    // 前方 1-2 格为空气才跳（SSNG Parkour）
                    double yaw = toRadians(mc.player.getYaw());
                    double forwardX = -sin(yaw);
                    double forwardZ = cos(yaw);

                    BlockPos frontPos1 = new BlockPos(
                            (int) (mc.player.getX() + forwardX),
                            (int) (mc.player.getY() - 0.1),
                            (int) (mc.player.getZ() + forwardZ)
                    );
                    BlockPos frontPos2 = new BlockPos(
                            (int) (mc.player.getX() + forwardX * 2),
                            (int) (mc.player.getY() - 0.1),
                            (int) (mc.player.getZ() + forwardZ * 2)
                    );

                    if (!(mc.world.getBlockState(frontPos1).getBlock() instanceof AirBlock)
                            && !(mc.world.getBlockState(frontPos2).getBlock() instanceof AirBlock)) {
                        return;
                    }
                }
            }

            event.setJumping(true);

            // 【跳过滴答 / Skip Ticks】SSNG 原版此处直接 mc.player.jump()（绕过 vanilla
            // jumpingCooldown 检查）；input 驱动架构下的等价移植：PlayerInput 包保持
            // jump=true（直接 jump() 会 jump=false → Grim Simulation flag），同时清零
            // 跳跃冷却 —— 否则 Telly 短弧线跳跃被刚放的方块提前截断落地时 cooldown
            // 尚未归零，tickMovement 拒绝起跳 → 漏跳 → 玩家按住 W 走出桥边缘 →
            // 掉路（"搭一段距离后容易掉"的根因）。跳跃节奏仍由上方 onGroundTicks
            // 条件控制（SSNG 同款：safeMode+!testOnGround 时 >1），清零不破坏节奏。
            ((LivingEntityAccessor) mc.player).setJumpingCooldown(0);

            if (eagle.getValue() && mode.is("Telly")) {
                waitingForEagleSneak = true;
                tellyJumpTicks = 0;
            }
        }
    }

    // ========== onSlow：SafeMode 落地减速（SSNG onSlow） ==========
    @EventTarget
    public void onSlow(SlowEvent event) {
        if (PlayerUtils.onGroundTicks == 1 && testOnGround.getValue() && smoothed.getValue()
                && !noUptelly.getValue() && safeMode.getValue() && mc.options.jumpKey.isPressed()) {
            event.setForward(event.getForward() * 0.2f);
            event.setSideways(event.getSideways() * 0.2f);
        }
    }

    // ========== onJump：Clutch 锁定中取消跳跃（SScaffold 补充，保留） ==========
    @EventTarget
    public void onJump(JumpEvent event) {
        if (!canPlace && blockData != null && rotateCount > 0) {
            event.setCancelled(true);
        }
    }

    // ========== 方块计数数据访问器（渲染由 ScaffoldCounterModule HUD 完成） ==========

    /** 搭路速度 b/s：place() 成功时间戳的 1s 滑动窗口 */
    public int getBlocksPerSecond() {
        long now = System.currentTimeMillis();
        while (!placeTimes.isEmpty() && now - placeTimes.peekFirst() > 1000L) {
            placeTimes.pollFirst();
        }
        return placeTimes.size();
    }

    /** 剩余进度 = 当前总方块数 / 启用时的基准数（补货自动抬高基准，[0,1]） */
    public float getCountRate() {
        int count = Math.max(0, getBlockCountHotbar());
        if (count > startHotbarCount) startHotbarCount = count;
        return MathHelper.clamp((float) count / Math.max(1, startHotbarCount), 0f, 1f);
    }

    // ========== 工具方法（SSNG） ==========

    private static boolean didHitBlockFace(BlockData blockData, Rotation rot) {
        return blockData == null || rot == null
                || !RayTraceSIM.didHitBlockFace(rot, blockData.pos(), blockData.facing(), true);
    }

    public boolean doesNotContainBlock(int down) {
        return mc.world.getBlockState(PlayerUtils.blockRelativeToPlayer(0, -down, 0)).isAir();
    }

    private boolean isValid(final Item item) {
        return item instanceof BlockItem
                && !invalidBlocks.contains(((BlockItem) item).getBlock())
                && SlotUtils.isGoodForBridging(item);
    }

    private int getHotbarBlockSlot() {
        if (blockSlotMode.is("MostBlocks")) {
            return getMostBlocksHotbarSlot();
        }

        // Farthest：取最后一个有效槽（SSNG）
        int slot = -1;
        for (int i = 0; i <= 8; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (InventoryUtil.isFullBlock(stack) && isValid(stack.getItem())) {
                slot = i;
            }
        }
        return slot;
    }

    private int getMostBlocksHotbarSlot() {
        int selectedSlot = mc.player.getInventory().getSelectedSlot();
        int bestSlot = -1;
        int bestCount = -1;

        ItemStack selectedStack = mc.player.getInventory().getStack(selectedSlot);
        if (InventoryUtil.isFullBlock(selectedStack) && isValid(selectedStack.getItem())) {
            bestSlot = selectedSlot;
            bestCount = selectedStack.getCount();
        }

        for (int i = 0; i <= 8; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (InventoryUtil.isFullBlock(stack) && isValid(stack.getItem()) && stack.getCount() > bestCount) {
                bestSlot = i;
                bestCount = stack.getCount();
            }
        }
        return bestSlot;
    }

    private BlockData getBlockData(BlockPos pos) {
        BlockData data;

        if (getPos(pos) == null) {
            BlockPos blockPos = getBlockPos();
            if (blockPos == null) return null;

            Direction direction = getPlaceSide(blockPos);
            if (direction == null) return null;

            data = new BlockData(blockPos, direction);
        } else {
            data = getPos(pos);
        }

        if (RayTraceSIM.isIgnoredBlock(mc.world.getBlockState(data.pos().offset(data.facing())))) {
            return data;
        }

        return null;
    }

    private Direction getPlaceSide(BlockPos blockPos) {
        List<BlockData> blockDataList = new ArrayList<>();

        BlockPos pos = new BlockPos(
                (int) floor(mc.player.getX()),
                (int) floor(mc.player.getY()),
                (int) floor(mc.player.getZ())
        );

        if (isAirBlock(blockPos.east()) && !blockPos.east().equals(pos)) {
            blockDataList.add(new BlockData(blockPos.east(), Direction.EAST));
        }
        if (isAirBlock(blockPos.north()) && !blockPos.north().equals(pos)) {
            blockDataList.add(new BlockData(blockPos.north(), Direction.NORTH));
        }
        if (isAirBlock(blockPos.south()) && !blockPos.south().equals(pos)) {
            blockDataList.add(new BlockData(blockPos.south(), Direction.SOUTH));
        }
        if (isAirBlock(blockPos.west()) && !blockPos.west().equals(pos)) {
            blockDataList.add(new BlockData(blockPos.west(), Direction.WEST));
        }

        if (blockDataList.isEmpty()) return null;

        blockDataList.sort(Comparator.comparingDouble(bd -> bd.pos().getSquaredDistance(pos)));
        blockDataList.removeIf(bd -> !RayTraceSIM.isIgnoredBlock(mc.world.getBlockState(bd.pos().offset(bd.facing()))));

        if (blockDataList.isEmpty()) return null;
        return blockDataList.getFirst().facing();
    }

    private BlockPos getBlockPos() {
        BlockPos playerPos = new BlockPos(
                (int) floor(mc.player.getX()),
                (int) floor(mc.player.getY()),
                (int) floor(mc.player.getZ())
        );

        ArrayList<BlockPos> positions = new ArrayList<>();

        Map<BlockPos, Block> searchBlock = searchBlocks(5);
        for (Map.Entry<BlockPos, Block> block : searchBlock.entrySet()) {
            if (isPosSolid(block.getKey())) {
                positions.add(block.getKey());
            }
        }

        positions.removeIf(p -> p.getY() >= playerPos.getY());

        if (positions.isEmpty()) return null;

        positions.sort(Comparator.comparingDouble(p -> p.getSquaredDistance(playerPos)));
        return positions.getFirst();
    }

    public boolean isAirBlock(BlockPos blockPos) {
        return RayTraceSIM.isIgnoredBlock(mc.world.getBlockState(blockPos));
    }

    public Block getBlock(BlockPos pos) {
        return mc.world.getBlockState(pos).getBlock();
    }

    public Map<BlockPos, Block> searchBlocks(int radius) {
        Map<BlockPos, Block> blocks = new HashMap<>();
        if (mc.player == null) return blocks;
        for (int x = radius; x >= -radius + 1; x--) {
            for (int y = radius; y >= -radius + 1; y--) {
                for (int z = radius; z >= -radius + 1; z--) {
                    BlockPos blockPos = new BlockPos(
                            mc.player.getBlockX() + x,
                            mc.player.getBlockY() + y,
                            mc.player.getBlockZ() + z
                    );
                    Block block = getBlock(blockPos);
                    if (block == null) continue;
                    blocks.put(blockPos, block);
                }
            }
        }
        return blocks;
    }

    public BlockData getPos(BlockPos pos) {
        if (isPosSolid(pos.add(-1, 0, 0))) {
            return new BlockData(pos.add(-1, 0, 0), Direction.EAST);
        } else if (isPosSolid(pos.add(1, 0, 0))) {
            return new BlockData(pos.add(1, 0, 0), Direction.WEST);
        } else if (isPosSolid(pos.add(0, 0, 1))) {
            return new BlockData(pos.add(0, 0, 1), Direction.NORTH);
        } else if (isPosSolid(pos.add(0, 0, -1))) {
            return new BlockData(pos.add(0, 0, -1), Direction.SOUTH);
        } else if (isPosSolid(pos.add(0, -1, 0))) {
            return new BlockData(pos.add(0, -1, 0), Direction.UP);
        }
        return null;
    }

    public boolean isPosSolid(BlockPos pos) {
        final Block block = mc.world.getBlockState(pos).getBlock();
        // 排除可交互方块（右键会打开而不是放置）
        if (block instanceof TrapdoorBlock || block instanceof DoorBlock || block instanceof FenceGateBlock) {
            return false;
        }
        return !Arrays.asList(
                Blocks.ANVIL, Blocks.AIR, Blocks.WATER, Blocks.FIRE, Blocks.LAVA,
                Blocks.SKELETON_SKULL, Blocks.OAK_SIGN, Blocks.TRAPPED_CHEST, Blocks.CHEST,
                Blocks.ENCHANTING_TABLE, Blocks.ENDER_CHEST, Blocks.CRAFTING_TABLE,
                Blocks.DAYLIGHT_DETECTOR, Blocks.COBWEB, Blocks.SHORT_GRASS, Blocks.FLOWER_POT,
                Blocks.CHORUS_FLOWER, Blocks.SUNFLOWER, Blocks.CORNFLOWER, Blocks.TORCHFLOWER,
                Blocks.OAK_BUTTON, Blocks.ACACIA_BUTTON, Blocks.BIRCH_BUTTON, Blocks.CRIMSON_BUTTON,
                Blocks.CHERRY_BUTTON, Blocks.DARK_OAK_BUTTON, Blocks.JUNGLE_BUTTON, Blocks.STONE_BUTTON,
                Blocks.WARPED_BUTTON, Blocks.SPRUCE_BUTTON, Blocks.NOTE_BLOCK, Blocks.PLAYER_HEAD
        ).contains(block) && !RayTraceSIM.isIgnoredBlock(mc.world.getBlockState(pos));
    }

    // ========== SafeWalk 边缘检测（老 Scaffold 保留） ==========
    private boolean isOnBlockEdge(float inflate) {
        if (mc.world == null || mc.player == null) return false;
        Box box = mc.player.getBoundingBox()
                .offset(0.0, -0.5, 0.0)
                .expand(-inflate, 0.0, -inflate);
        return !mc.world.getBlockCollisions(mc.player, box).iterator().hasNext();
    }

    // SSNG getHeldBlockStack：显示手持方块（主手优先，副手兜底；ScaffoldCounter HUD 用）
    public ItemStack getHeldBlockStack() {
        if (mc.player == null) {
            return ItemStack.EMPTY;
        }
        ItemStack main = mc.player.getMainHandStack();
        if (isDisplayBlock(main)) {
            return main;
        }
        ItemStack offhand = mc.player.getOffHandStack();
        if (isDisplayBlock(offhand)) {
            return offhand;
        }
        return ItemStack.EMPTY;
    }

    private boolean isDisplayBlock(ItemStack stack) {
        return stack != null && !stack.isEmpty() && isValid(stack.getItem());
    }


    public int getBlockCountHotbar() {
        if (mc.player == null) return 0;
        int count = 0;
        for (int i = 0; i <= 8; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (!stack.isEmpty() && stack.getItem() instanceof BlockItem blockItem) {
                if (isValid(blockItem)) {
                    count += stack.getCount();
                }
            }
        }

        ItemStack offhandStack = mc.player.getOffHandStack();
        if (!offhandStack.isEmpty() && offhandStack.getItem() instanceof BlockItem offhandBlock) {
            if (isValid(offhandBlock)) {
                count += offhandStack.getCount();
            }
        }

        return count;
    }

    // ========== SlotData record（SSNG） ==========
    public record SlotData(int slot, Hand hand) {
        public boolean check() {
            if (mc.player == null) {
                return false;
            }

            if (hand.equals(Hand.OFF_HAND)) {
                var stack = mc.player.getOffHandStack();
                return stack.isEmpty() || !(stack.getItem() instanceof BlockItem);
            }

            return mc.player.getInventory().getStack(slot).isEmpty()
                    || !(mc.player.getInventory().getStack(slot).getItem() instanceof BlockItem);
        }
    }
}
