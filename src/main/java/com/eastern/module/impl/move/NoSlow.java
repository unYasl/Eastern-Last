package com.eastern.module.impl.move;

import com.eastern.event.base.annotation.EventTarget;
import com.eastern.event.impl.PacketEvent;
import com.eastern.event.impl.UpdateEvent;
import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.module.value.impl.ModeValue;
import com.eastern.util.network.PacketUtil;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.BlockItem;
import net.minecraft.item.EnderPearlItem;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.CommonPongC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.EntityAttributesS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityEquipmentUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityStatusEffectS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityStatusS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityTrackerUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ExplosionS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerAbilitiesS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerRespawnS2CPacket;
import net.minecraft.network.packet.s2c.play.RemoveEntityStatusEffectS2CPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * NoSlow - 使用物品免减速模块（grimnoslow SwapTransaction 移植，1.21.11 Fabric）
 *
 * 移植自 D:\Project2\Eastern-Beta\grimnoslow\GrimNoslowTest.java 的 SwapTransaction 模式
 * （对照 Grim-2.0 源码验证时序）。
 *
 * 【使用姿势】食物放【副手】，主手放非使用物品（工具/空手）。
 *
 * 【核心原理（三重解耦）】
 * 1. 客户端：拦截副手 USE_ITEM → 下个 flying 边界发 [SWAP + USE_ITEM(MAIN_HAND, 原sequence)]，
 *    之后每 tick stopUsingItem() → 客户端【本地从不进入使用状态】→ 不减速（全速）
 * 2. 服务端：收到 USE_ITEM(MAIN_HAND)（换手后主手=食物）→ 认为玩家在吃
 *    → 32 tick 后【真吃完】：食物真消耗、buff 真给（不是白吃！）
 * 3. Grim：扣押客户端 PONG（transaction 确认包）→ Grim 的 slowedByUsingItem 确认悬空
 *    → prediction 可能性树保留"未使用"分支 → 客户端全速移动 offset 合法
 *
 * 【Grim 检查规避验证】
 * - PacketOrderG（swap + rightClicking 同 tick）：原 USE_ITEM 被拦截取消；
 *   SWAP 在 flying 边界先发、USE_ITEM 后发 → SWAP 到达时 rightClicking=false ✓
 * - BadPacketsJ（USE_ITEM 旋转一致性）：补发的 USE_ITEM 用当前 movement 包的
 *   实时 yaw/pitch → 与同 tick flying 旋转一致 ✓
 * - NoSlow（使用中不减速）：客户端本地 isUsingItem()=false → SlowEvent 不触发；
 *   服务端 slowed 状态被 PONG 扣押悬空 → prediction 允许全速 ✓
 *
 * 【交易窗口扣押清单（窗口期间）】
 * 出站：PONG（Grim transaction 确认）
 * 入站：自己的 velocity/explosion（KB）、metadata（use 状态）、equipment、
 *       entityEvent(9)（使用完成动画）、effect/attributes/abilities
 * 不扣押：inventory 包（观察食物完成）、远程实体包（视觉平滑）、poslook（触发紧急释放）
 *
 * 【释放】食物数量减少（服务端吃完）/ 超时 100 tick / 紧急（teleport/respawn/开箱）
 * → flush PONG（出站）+ flush 入站扣押包 → 下 tick SWAP 换回
 */
public class NoSlow extends Module {

    // ========== 模式 ==========
    public final ModeValue mode = new ModeValue("Mode", "Grim", "Grim", "Vanilla");

    // ========== 常量（grimnoslow 同款） ==========
    private static final int ESTIMATED_USE_TICKS = 32;      // 一口食物 32 tick
    private static final int MAX_COMPLETION_WAIT_TICKS = 100; // 完成等待超时
    private static final int MAX_HELD_PONGS = 256;          // PONG 扣押上限

    // ========== 状态机 ==========
    private enum State {
        IDLE,                    // 未启用流程
        READY,                   // 等待副手 use 触发
        WAITING_NEXT_TICK,       // 已拦截原 USE_ITEM，等下个 flying 边界
        SERVER_USING,            // 服务端 lead 时间（延迟估计）
        CLIENT_FREE,             // 服务端在吃，客户端自由（窗口开着）
        WAITING_SERVER_COMPLETION, // 使用计时结束，等食物数量减少
        RECOVERING               // 释放中（swapBack 排队）
    }

    private State state = State.IDLE;
    private boolean suppressRelease;      // 拦截 RELEASE_USE_ITEM（本地 stopUsingItem 触发的）
    private boolean swapBackRequired;     // 需要 SWAP 换回
    private boolean pendingSwapBack;      // swapBack 待下 tick 执行
    private int useStartFoodCount;        // 开始时双手食物总数（完成判定）
    private int serverLeadTicks;          // 服务端 lead（延迟估计）
    private int estimatedUseTimer;        // 使用倒计时（32）
    private int completionWaitTicks;      // 完成等待计时
    private String emergencyReleaseReason; // 紧急释放原因（netty 线程标记）
    private volatile PendingSwap pendingSwap; // 武装的 swap 事务（等 flying 边界）

    // ========== 交易窗口扣押队列 ==========
    private final ConcurrentLinkedQueue<CommonPongC2SPacket> heldPongs = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<Packet<?>> heldInbound = new ConcurrentLinkedQueue<>();

    private record PendingSwap(int sequence) {
    }

    public NoSlow() {
        super("NoSlow", Category.Move);
    }

    /** Velocity 判定用：交易流程进行中（避免状态机互相干扰） */
    public boolean isWorking() {
        return state != State.IDLE && state != State.READY;
    }

    @Override
    public void onEnable() {
        resetState();
    }

    @Override
    public void onDisable() {
        // 安全释放：flush 全部扣押 + 立即 swapBack（不能等下 tick —— resetState 会清掉排队）
        if (isWorking() && mc.player != null && mc.getNetworkHandler() != null) {
            finishUseCycle("module disabled");
            if (pendingSwapBack || swapBackRequired) {
                PacketUtil.sendPacketNoEvent(new PlayerActionC2SPacket(
                        PlayerActionC2SPacket.Action.SWAP_ITEM_WITH_OFFHAND,
                        BlockPos.ORIGIN, Direction.DOWN));
            }
        }
        resetState();
    }

    private void resetState() {
        state = State.IDLE;
        suppressRelease = false;
        swapBackRequired = false;
        pendingSwapBack = false;
        useStartFoodCount = 0;
        serverLeadTicks = 0;
        estimatedUseTimer = 0;
        completionWaitTicks = 0;
        emergencyReleaseReason = null;
        pendingSwap = null;
        heldPongs.clear();
        heldInbound.clear();
    }

    // ========== 出站拦截（MixinClientConnection.send HEAD → PacketEvent Send） ==========
    @EventTarget
    public void onPacketSend(PacketEvent event) {
        if (mc.player == null) return;
        Packet<?> packet = event.getPacket();

        // ---- flying 边界：dispatch 武装的 swap（movement 本身放行，SWAP/USE_ITEM 随后发出） ----
        if (packet instanceof PlayerMoveC2SPacket movement) {
            if (pendingSwap != null) {
                dispatchPendingSwap(movement);
            }
            return;
        }

        // ---- USE_ITEM 拦截 ----
        if (packet instanceof PlayerInteractItemC2SPacket useItem) {
            if (isUseCycleBusy()) {
                // 使用周期忙碌：拦截额外 use（防重复 sequence / 状态污染）
                event.setCancelled(true);
                return;
            }

            if (useItem.getHand() == Hand.OFF_HAND && state == State.READY
                    && canEatFood(mc.player.getOffHandStack())
                    && isNonUseCandidate(mc.player.getMainHandStack())) {
                // 副手开始吃：拦截原包，武装 swap 事务（下个 flying 边界补发）
                pendingSwap = new PendingSwap(useItem.getSequence());
                suppressRelease = true;
                state = State.WAITING_NEXT_TICK;
                event.setCancelled(true);
            }
            return;
        }

        // ---- RELEASE_USE_ITEM 拦截（本地 stopUsingItem 触发的，服务端视角不该收到） ----
        if (packet instanceof PlayerActionC2SPacket action
                && action.getAction() == PlayerActionC2SPacket.Action.RELEASE_USE_ITEM
                && suppressRelease) {
            event.setCancelled(true);
            return;
        }

        // ---- PONG 扣押（窗口开着时） ----
        if (packet instanceof CommonPongC2SPacket pong && isWindowOpen()) {
            heldPongs.add(pong);
            event.setCancelled(true);
        }
    }

    // ========== flying 边界 dispatch：SWAP 先发 + USE_ITEM(MAIN_HAND) 后发（grimnoslow 时序） ==========
    private void dispatchPendingSwap(PlayerMoveC2SPacket movement) {
        PendingSwap pending = pendingSwap;
        pendingSwap = null;
        if (pending == null) return;

        // 复核条件（一 tick 内可能已变化）
        if (state != State.WAITING_NEXT_TICK || mc.player == null
                || !canEatFood(mc.player.getOffHandStack())
                || !isNonUseCandidate(mc.player.getMainHandStack())) {
            suppressRelease = false;
            state = State.READY;
            return;
        }

        // 开交易窗口
        openWindow();

        // SWAP 先发（到达时 rightClicking=false，PacketOrderG 安全）
        PacketUtil.sendPacketNoEvent(new PlayerActionC2SPacket(
                PlayerActionC2SPacket.Action.SWAP_ITEM_WITH_OFFHAND,
                BlockPos.ORIGIN, Direction.DOWN));
        swapBackRequired = true;

        // USE_ITEM(MAIN_HAND) 后发（换手后服务端主手=食物；复用原 sequence；
        // 用 movement 实时 yaw/pitch → BadPacketsJ 旋转一致）
        PacketUtil.sendPacketNoEvent(new PlayerInteractItemC2SPacket(
                Hand.MAIN_HAND, pending.sequence(), movement.getYaw(0), movement.getPitch(0)));

        // 启动使用周期
        serverLeadTicks = estimateServerLeadTicks();
        estimatedUseTimer = ESTIMATED_USE_TICKS;
        completionWaitTicks = 0;
        useStartFoodCount = countFoodItemsInHands();
        state = State.SERVER_USING;
    }

    // ========== 入站拦截（netty 线程：扣押 + 紧急标记） ==========
    @EventTarget
    public void onPacketReceive(PacketEvent event) {
        if (!isWorking() || mc.player == null) return;
        Packet<?> packet = event.getPacket();

        // 紧急释放信号（不扣押，正常放行让 vanilla 处理）
        if (packet instanceof PlayerPositionLookS2CPacket) {
            emergencyReleaseReason = "teleport/setback";
            return;
        }
        if (packet instanceof PlayerRespawnS2CPacket) {
            emergencyReleaseReason = "respawn";
            return;
        }

        // 窗口未开（WAITING_NEXT_TICK 阶段）不扣押
        if (!isWindowOpen()) return;

        // ---- 自身状态包扣押（release 时统一应用） ----
        boolean hold = false;

        if (packet instanceof EntityVelocityUpdateS2CPacket velocity
                && velocity.getEntityId() == mc.player.getId()) {
            hold = true; // KB：扣押防 Grim 可能性树提前收敛
        } else if (packet instanceof ExplosionS2CPacket explosion
                && explosion.playerKnockback().isPresent()) {
            hold = true; // 爆炸 KB
        } else if (packet instanceof EntityTrackerUpdateS2CPacket metadata
                && metadata.id() == mc.player.getId()) {
            hold = true; // use 状态 metadata
        } else if (packet instanceof EntityEquipmentUpdateS2CPacket equipment
                && equipment.getEntityId() == mc.player.getId()) {
            hold = true; // 装备（换手后主手物品变化）
        } else if (packet instanceof EntityStatusS2CPacket status
                && status.getStatus() == 9
                && status.getEntity(mc.world) == mc.player) {
            hold = true; // 使用完成动画（event 9）
        } else if (packet instanceof EntityStatusEffectS2CPacket effect
                && effect.getEntityId() == mc.player.getId()) {
            hold = true; // buff 添加（吃完给的）
        } else if (packet instanceof RemoveEntityStatusEffectS2CPacket remove
                && remove.entityId() == mc.player.getId()) {
            hold = true; // buff 移除
        } else if (packet instanceof EntityAttributesS2CPacket attributes
                && attributes.getEntityId() == mc.player.getId()) {
            hold = true; // 属性更新
        } else if (packet instanceof PlayerAbilitiesS2CPacket) {
            hold = true; // 能力更新
        }

        // inventory 包（ScreenHandlerSlotUpdate/Inventory）【不扣押】——观察食物完成的信号源

        if (hold) {
            heldInbound.add(packet);
            event.setCancelled(true);
        }
    }

    // ========== 主线程 tick（UpdateEvent = tick HEAD） ==========
    @EventTarget
    public void onUpdate(UpdateEvent event) {
        if (mc.player == null || mc.world == null) return;
        if (mc.player.isSpectator()) {
            if (isWorking()) finishUseCycle("spectator");
            return;
        }

        // swapBack：上 tick 排队的换回（finishUseCycle 后的下一 tick PRE 语义）
        if (pendingSwapBack) {
            pendingSwapBack = false;
            if (swapBackRequired && mc.getNetworkHandler() != null) {
                PacketUtil.sendPacketNoEvent(new PlayerActionC2SPacket(
                        PlayerActionC2SPacket.Action.SWAP_ITEM_WITH_OFFHAND,
                        BlockPos.ORIGIN, Direction.DOWN));
            }
            swapBackRequired = false;
            suppressRelease = false;
            state = State.READY;
            return;
        }

        if (!isWorking()) return;

        // 客户端本地使用状态：立即停止（防减速核心 —— isUsingItem()=false → SlowEvent 不触发）
        if (mc.player.isUsingItem()) {
            mc.player.stopUsingItem(); // 触发的 RELEASE_USE_ITEM 被 suppressRelease 拦截
        }

        // 紧急释放（netty 线程标记的）
        String emergency = emergencyReleaseReason;
        if (emergency != null) {
            finishUseCycle(emergency);
            return;
        }

        // PONG 扣押超限保护
        if (heldPongs.size() > MAX_HELD_PONGS) {
            finishUseCycle("held PONG limit reached");
            return;
        }

        // WAITING_NEXT_TICK 卡死保护：20 tick 内没等到 flying（不可能，防御性）
        if (state == State.WAITING_NEXT_TICK) {
            // pendingSwap 在 dispatch 前一直等待（flying 每 tick 必发）
            return;
        }

        // ---- 使用周期推进（SERVER_USING → CLIENT_FREE → WAITING_SERVER_COMPLETION） ----
        if (serverLeadTicks > 0) {
            serverLeadTicks--;
            state = State.SERVER_USING;
            return;
        }

        // 服务端完成判定：双手食物总数减少（inventory 包不扣押，数量可见）
        if (useStartFoodCount > 0 && countFoodItemsInHands() < useStartFoodCount) {
            finishUseCycle("server item completion observed");
            return;
        }

        if (estimatedUseTimer > 0) {
            estimatedUseTimer--;
            state = estimatedUseTimer == 0
                    ? State.WAITING_SERVER_COMPLETION
                    : State.CLIENT_FREE;
            return;
        }

        completionWaitTicks++;
        if (completionWaitTicks >= MAX_COMPLETION_WAIT_TICKS) {
            finishUseCycle("server completion timed out");
        }
    }

    // ========== 使用减速取消（Vanilla 模式直通；Grim 模式客户端本地已不使用，一般不触发） ==========
    @EventTarget
    public void onSlow(com.eastern.event.impl.SlowEvent slowEvent) {
        if (mc.player == null || !mc.player.isUsingItem()) return;
        if (mode.is("Grim") && isWorking()) {
            // 理论上 stopUsingItem 已把本地使用掐灭，此处兜底（使用开始的第一 tick）
            slowEvent.setCancelled(true);
            return;
        }
        if (mode.is("Vanilla")) {
            slowEvent.setCancelled(true);
        }
    }

    // ========== 完成周期：flush 全部扣押 + 排队 swapBack ==========
    private void finishUseCycle(String reason) {
        state = State.RECOVERING;
        pendingSwap = null;
        emergencyReleaseReason = null;

        // flush PONG（出站：服务端确认 transaction）
        CommonPongC2SPacket pong;
        while ((pong = heldPongs.poll()) != null) {
            PacketUtil.sendPacketNoEvent(pong);
        }

        // flush 入站扣押包（主线程 apply）
        Packet<?> packet;
        while ((packet = heldInbound.poll()) != null) {
            PacketUtil.receivePacketNoEvent(packet);
        }

        // swapBack 排队（下 tick 执行）
        pendingSwapBack = swapBackRequired;
        serverLeadTicks = 0;
        estimatedUseTimer = 0;
        completionWaitTicks = 0;
        useStartFoodCount = 0;

        if (!pendingSwapBack) {
            suppressRelease = false;
            swapBackRequired = false;
            state = State.READY;
        }
        // pendingSwapBack=true 时保持 RECOVERING，下 tick PRE 发 SWAP 换回
    }

    private void openWindow() {
        heldPongs.clear();
        heldInbound.clear();
    }

    private boolean isWindowOpen() {
        return state == State.SERVER_USING || state == State.CLIENT_FREE
                || state == State.WAITING_SERVER_COMPLETION || state == State.RECOVERING;
    }

    private boolean isUseCycleBusy() {
        return pendingSwap != null || isWorking() && state != State.READY
                || pendingSwapBack || state == State.RECOVERING;
    }

    // ========== 条件判定（grimnoslow 同款） ==========

    /** 副手：可吃食物（FOOD 组件 + canEat） */
    private boolean canEatFood(ItemStack stack) {
        if (mc.player == null || stack.isEmpty()) return false;
        var food = stack.get(DataComponentTypes.FOOD);
        return food != null && mc.player.canConsume(food.canAlwaysEat());
    }

    /** 主手：非使用候选（空/非食物/非方块/非末影珍珠/useDuration<=0） */
    private boolean isNonUseCandidate(ItemStack stack) {
        if (mc.player == null) return false;
        if (stack.isEmpty()) return true;
        if (stack.contains(DataComponentTypes.FOOD)) return false;
        if (stack.getItem() instanceof BlockItem) return false;
        if (stack.getItem() instanceof EnderPearlItem) return false; // 末影珍珠
        return stack.getMaxUseTime(mc.player) <= 0;
    }

    /** 双手食物总数（完成判定：服务端吃完 → 数量减少） */
    private int countFoodItemsInHands() {
        if (mc.player == null) return 0;
        int count = 0;
        if (mc.player.getMainHandStack().contains(DataComponentTypes.FOOD)) {
            count += mc.player.getMainHandStack().getCount();
        }
        if (mc.player.getOffHandStack().contains(DataComponentTypes.FOOD)) {
            count += mc.player.getOffHandStack().getCount();
        }
        return count;
    }

    /** 服务端 lead tick 估计（延迟 ms → tick，grimnoslow 公式） */
    private int estimateServerLeadTicks() {
        if (mc.player == null || mc.getNetworkHandler() == null) return 1;
        var entry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        int latencyMillis = entry == null ? 0 : Math.max(entry.getLatency(), 0);
        return Math.max(1, (latencyMillis + 99) / 100 + 1);
    }
}
