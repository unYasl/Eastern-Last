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

///抄袭失败
public class NoSlow extends Module {

    public final ModeValue mode = new ModeValue("Mode", "Grim", "Grim", "Vanilla");
    private static final int ESTIMATED_USE_TICKS = 32;
    private static final int MAX_COMPLETION_WAIT_TICKS = 100;
    private static final int MAX_HELD_PONGS = 256;


    private enum State {
        IDLE,
        READY,
        WAITING_NEXT_TICK,
        SERVER_USING,
        CLIENT_FREE,
        WAITING_SERVER_COMPLETION,
        RECOVERING
    }

    private State state = State.IDLE;
    private boolean suppressRelease;
    private boolean swapBackRequired;
    private boolean pendingSwapBack;
    private int useStartFoodCount;
    private int serverLeadTicks;
    private int estimatedUseTimer;
    private int completionWaitTicks;
    private String emergencyReleaseReason;
    private volatile PendingSwap pendingSwap;


    private final ConcurrentLinkedQueue<CommonPongC2SPacket> heldPongs = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<Packet<?>> heldInbound = new ConcurrentLinkedQueue<>();

    private record PendingSwap(int sequence) {
    }

    public NoSlow() {
        super("NoSlow", Category.Move);
    }


    public boolean isWorking() {
        return state != State.IDLE && state != State.READY;
    }

    @Override
    public void onEnable() {
        resetState();
    }

    @Override
    public void onDisable() {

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


    @EventTarget
    public void onPacketSend(PacketEvent event) {
        if (mc.player == null) return;
        Packet<?> packet = event.getPacket();


        if (packet instanceof PlayerMoveC2SPacket movement) {
            if (pendingSwap != null) {
                dispatchPendingSwap(movement);
            }
            return;
        }


        if (packet instanceof PlayerInteractItemC2SPacket useItem) {
            if (isUseCycleBusy()) {

                event.setCancelled(true);
                return;
            }

            if (useItem.getHand() == Hand.OFF_HAND && state == State.READY
                    && canEatFood(mc.player.getOffHandStack())
                    && isNonUseCandidate(mc.player.getMainHandStack())) {

                pendingSwap = new PendingSwap(useItem.getSequence());
                suppressRelease = true;
                state = State.WAITING_NEXT_TICK;
                event.setCancelled(true);
            }
            return;
        }


        if (packet instanceof PlayerActionC2SPacket action
                && action.getAction() == PlayerActionC2SPacket.Action.RELEASE_USE_ITEM
                && suppressRelease) {
            event.setCancelled(true);
            return;
        }


        if (packet instanceof CommonPongC2SPacket pong && isWindowOpen()) {
            heldPongs.add(pong);
            event.setCancelled(true);
        }
    }


    private void dispatchPendingSwap(PlayerMoveC2SPacket movement) {
        PendingSwap pending = pendingSwap;
        pendingSwap = null;
        if (pending == null) return;


        if (state != State.WAITING_NEXT_TICK || mc.player == null
                || !canEatFood(mc.player.getOffHandStack())
                || !isNonUseCandidate(mc.player.getMainHandStack())) {
            suppressRelease = false;
            state = State.READY;
            return;
        }


        openWindow();


        PacketUtil.sendPacketNoEvent(new PlayerActionC2SPacket(
                PlayerActionC2SPacket.Action.SWAP_ITEM_WITH_OFFHAND,
                BlockPos.ORIGIN, Direction.DOWN));
        swapBackRequired = true;



        PacketUtil.sendPacketNoEvent(new PlayerInteractItemC2SPacket(
                Hand.MAIN_HAND, pending.sequence(), movement.getYaw(0), movement.getPitch(0)));


        serverLeadTicks = estimateServerLeadTicks();
        estimatedUseTimer = ESTIMATED_USE_TICKS;
        completionWaitTicks = 0;
        useStartFoodCount = countFoodItemsInHands();
        state = State.SERVER_USING;
    }


    @EventTarget
    public void onPacketReceive(PacketEvent event) {
        if (!isWorking() || mc.player == null) return;
        Packet<?> packet = event.getPacket();


        if (packet instanceof PlayerPositionLookS2CPacket) {
            emergencyReleaseReason = "teleport/setback";
            return;
        }
        if (packet instanceof PlayerRespawnS2CPacket) {
            emergencyReleaseReason = "respawn";
            return;
        }


        if (!isWindowOpen()) return;


        boolean hold = false;

        if (packet instanceof EntityVelocityUpdateS2CPacket velocity
                && velocity.getEntityId() == mc.player.getId()) {
            hold = true;
        } else if (packet instanceof ExplosionS2CPacket explosion
                && explosion.playerKnockback().isPresent()) {
            hold = true;
        } else if (packet instanceof EntityTrackerUpdateS2CPacket metadata
                && metadata.id() == mc.player.getId()) {
            hold = true;
        } else if (packet instanceof EntityEquipmentUpdateS2CPacket equipment
                && equipment.getEntityId() == mc.player.getId()) {
            hold = true;
        } else if (packet instanceof EntityStatusS2CPacket status
                && status.getStatus() == 9
                && status.getEntity(mc.world) == mc.player) {
            hold = true;
        } else if (packet instanceof EntityStatusEffectS2CPacket effect
                && effect.getEntityId() == mc.player.getId()) {
            hold = true;
        } else if (packet instanceof RemoveEntityStatusEffectS2CPacket remove
                && remove.entityId() == mc.player.getId()) {
            hold = true;
        } else if (packet instanceof EntityAttributesS2CPacket attributes
                && attributes.getEntityId() == mc.player.getId()) {
            hold = true;
        } else if (packet instanceof PlayerAbilitiesS2CPacket) {
            hold = true;
        }



        if (hold) {
            // 窗口期里跟玩家有关的包全扣下，吃完再补发，免得服务器发现主手被换过
            heldInbound.add(packet);
            event.setCancelled(true);
        }
    }


    @EventTarget
    public void onUpdate(UpdateEvent event) {
        if (mc.player == null || mc.world == null) return;
        if (mc.player.isSpectator()) {
            if (isWorking()) finishUseCycle("spectator");
            return;
        }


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


        if (mc.player.isUsingItem()) {
            mc.player.stopUsingItem();
        }


        String emergency = emergencyReleaseReason;
        if (emergency != null) {
            finishUseCycle(emergency);
            return;
        }


        if (heldPongs.size() > MAX_HELD_PONGS) {
            finishUseCycle("held PONG limit reached");
            return;
        }


        if (state == State.WAITING_NEXT_TICK) {

            return;
        }


        if (serverLeadTicks > 0) {
            serverLeadTicks--;
            state = State.SERVER_USING;
            return;
        }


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


    @EventTarget
    public void onSlow(com.eastern.event.impl.SlowEvent slowEvent) {
        if (mc.player == null || !mc.player.isUsingItem()) return;
        if (mode.is("Grim") && isWorking()) {

            slowEvent.setCancelled(true);
            return;
        }
        if (mode.is("Vanilla")) {
            slowEvent.setCancelled(true);
        }
    }


    private void finishUseCycle(String reason) {
        state = State.RECOVERING;
        pendingSwap = null;
        emergencyReleaseReason = null;


        CommonPongC2SPacket pong;
        while ((pong = heldPongs.poll()) != null) {
            PacketUtil.sendPacketNoEvent(pong);
        }


        Packet<?> packet;
        while ((packet = heldInbound.poll()) != null) {
            PacketUtil.receivePacketNoEvent(packet);
        }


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




    private boolean canEatFood(ItemStack stack) {
        if (mc.player == null || stack.isEmpty()) return false;
        var food = stack.get(DataComponentTypes.FOOD);
        return food != null && mc.player.canConsume(food.canAlwaysEat());
    }


    private boolean isNonUseCandidate(ItemStack stack) {
        if (mc.player == null) return false;
        if (stack.isEmpty()) return true;
        if (stack.contains(DataComponentTypes.FOOD)) return false;
        if (stack.getItem() instanceof BlockItem) return false;
        if (stack.getItem() instanceof EnderPearlItem) return false;
        return stack.getMaxUseTime(mc.player) <= 0;
    }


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


    private int estimateServerLeadTicks() {
        if (mc.player == null || mc.getNetworkHandler() == null) return 1;
        var entry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        int latencyMillis = entry == null ? 0 : Math.max(entry.getLatency(), 0);
        return Math.max(1, (latencyMillis + 99) / 100 + 1);
    }
}
