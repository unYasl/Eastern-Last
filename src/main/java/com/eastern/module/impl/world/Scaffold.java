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

///Tanks SSNG
/// Skid By Yasl
public class Scaffold extends Module {


    public final ModeValue mode = new ModeValue("Mode", "Telly", "Telly", "Snap", "Normal");


    public final NumberValue placeTick = new NumberValue("PlaceTick", 1.0F, 1.0F, 5.0F, 1.0F, () -> mode.is("Telly"));
    public final NumberValue rotTick = new NumberValue("RotationTick", 1.0F, 1.0F, 5.0F, 1.0F, () -> mode.is("Telly"));
    public final BoolValue smoothed = new BoolValue("Smoothed", true, () -> mode.is("Telly"));
    public final BoolValue safeMode = new BoolValue("SafeMode", false, () -> mode.is("Telly") && smoothed.getValue());
    public final BoolValue testOnGround = new BoolValue("TestOnGround", false, () -> mode.is("Telly") && smoothed.getValue() && safeMode.getValue());
    public final BoolValue noUptelly = new BoolValue("NoUptelly", true, () -> mode.is("Telly"));
    public final BoolValue randomSlow = new BoolValue("SlowUpTelly", false, () -> mode.is("Telly"));
    public final BoolValue snap = new BoolValue("Snap", false, () -> mode.is("Telly"));
    public final ModeValue jumpMode = new ModeValue("JumpMode", "Normal", "Normal", "Parkour", "None");


    public final BoolValue eagle = new BoolValue("Eagle", false, () -> !mode.is("Telly"));
    public final NumberValue tellyEagleTick = new NumberValue("EagleTick", 1.0F, 1.0F, 5.0F, 1.0F, eagle::getValue);
    public final NumberValue keepEagleSneakTick = new NumberValue("KeepEagleTick", 1.0F, 1.0F, 5.0F, 1.0F, eagle::getValue);
    public final BoolValue safeWalk = new BoolValue("SafeWalk", true, () -> !mode.is("Telly"));
    public final NumberValue edgeDistance = new NumberValue("EdgeDistance", 0.3F, 0.05F, 0.5F, 0.05F, safeWalk::getValue);


    public final ModeValue blockSlotMode = new ModeValue("BlockSlotMode", "Farthest", "Farthest", "MostBlocks");
    public final NumberValue safeDistance = new NumberValue("ClutchSafeDistance", 4.5F, 1.0F, 5.0F, 0.25F);
    public final BoolValue fixRotation = new BoolValue("FixRotation", true);
    public final BoolValue noSwing = new BoolValue("No Swing", false);


    private final BoolValue duplicateRotPlace = new BoolValue("DuplicateRotPlace", true);
    private final BoolValue interactItem = new BoolValue("InteractItem", false);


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


    private SlotData slot;
    private SlotData blockSlot;
    private int startHotbarCount = 1;
    private boolean canPlace;
    private BlockData blockData;
    private BlockData lastBlockData;
    private int rotateCount = 0;
    private double posY;
    private BlockPos lastPlacePosition = null;
    private float lastPlacedDeltaX = 0.0f;
    private int tellyJumpTicks;
    private boolean waitingForEagleSneak;
    private Rotation lastRotation;
    private Rotation rot;
    private int oldSlot;
    private int placeCount = 0;
    private int ups = 0;

    private boolean shouldSneakThisTick = false;


    private final Deque<Long> placeTimes = new ArrayDeque<>();

    public Scaffold() {
        super("Scaffold", Category.World);
    }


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


    @EventTarget
    public void onUpdate(UpdateEvent event) {
        if (mc.player == null || mc.world == null) return;
        setSuffix(mode.getValue());


        RayTraceSIM.updateEyePos();
        PlayerUtils.updateTicks();

        this.blockSlot = null;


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


        if (mc.player.isOnGround()) {
            posY = floor(mc.player.getY() - 1);
        }
        if (mc.options.jumpKey.isPressed()) {
            posY = mc.player.getBlockY() - 1;
        }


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


        if (this.blockSlot.hand().equals(Hand.MAIN_HAND)) {
            mc.player.getInventory().setSelectedSlot(this.blockSlot.slot());
        }


        FallingPlayerSIM fallingPlayer = new FallingPlayerSIM(mc.player);
        boolean reachable = true;
        fallingPlayer.calculate(1);
        Vec3d nextEyePos = fallingPlayer.getEyePos();
        fallingPlayer.calculate(1);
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








        if (!reachable && rotateCount < 8) {
            if (mc.player.isOnGround()) {
                MovementUtils.cancelMove();
            } else {
                MovementUtils.cancelMove = true;
            }
            rotateCount++;
        } else {
            rotateCount = 0;


            MovementUtils.resetMove();
        }


        rot = normalizedRotation(getBRot(forceRotation));


        if (duplicateRotPlace.getValue() && rot != null) {
            rot.pitch -= RandomUtils.generateRandomFloat(0.001f, 0.003f);
            rot.yaw -= RandomUtils.generateRandomFloat(0.0001f, 0.0003f);
            rot.clampPitch();
        }


        if (lastRotation != null && rot != null) {
            PlayerUtils.lastPitchDiff = Math.abs(rot.pitch - lastRotation.pitch);
        }


        if (didHitBlockFace(blockData, rot)) {
            MovementUtils.resetMove();
            rotateCount = 0;
        }


        if (fixRotation.getValue() && rot != null) {
            rot.fixedSensitivity(mc.options.getMouseSensitivity().getValue().floatValue());
        }


        if (rot != null) {
            RotationManager.setRotations(new float[]{rot.yaw, rot.pitch}, 180.0, MovementCorrection.Silent);
        }

        if (blockData == null) return;
        if (mc.player.isSpectator()) {
            setEnabled(false);
            return;
        }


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


    private Rotation getBRot(boolean forceRotation) {
        Rotation rotation = blockData != null
                ? RotationUtils.getClosestToBlockFace(blockData.pos(), blockData.facing(),
                        RotationUtils.getServerRotation().yaw, RotationUtils.getServerRotation().pitch)
                : null;

        if (rotation == null) {

            if (RotationUtils.normalizeYawDiff(mc.player.getYaw() + 100f, RotationUtils.getServerRotation().yaw)
                    < RotationUtils.normalizeYawDiff(mc.player.getYaw() - 100f, RotationUtils.getServerRotation().yaw)) {
                rotation = new Rotation(mc.player.getYaw() + 100f, RotationUtils.getServerRotation().pitch);
            } else {
                rotation = new Rotation(mc.player.getYaw() - 100f, RotationUtils.getServerRotation().pitch);
            }
        }

        if (MovementUtils.cancelMove) {

            return blockData != null
                    ? RotationUtils.getClosestToBlockFace(blockData.pos(), blockData.facing(),
                            RotationUtils.getServerRotation().yaw, RotationUtils.getServerRotation().pitch)
                    : rotation;
        }

        double diff = RotationUtils.yawDiffDirectly(rotation.yaw, RotationUtils.getServerRotation().yaw);

        if (mode.is("Telly")) {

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

                                    rotation.yaw = RotationUtils.getServerRotation().getYaw()
                                            + RotationUtils.smooth((float) diff, (float) (diff / 2f));
                                    rotation.pitch = 75.5f;
                                } else {
                                    rotation = RotationUtils.getClosestToBlockFace(blockData.pos(), blockData.facing(),
                                            mc.player.getYaw(), RotationUtils.getServerRotation().pitch);
                                }

                                ((LivingEntityAccessor) mc.player).setJumpingCooldown(2);
                            }
                            case 2 -> {

                                return new Rotation(mc.player.getYaw(), 75.5f);
                            }
                        }
                    } else {
                        return new Rotation(mc.player.getYaw(), 75.5f);
                    }
                } else {

                    float smooth = switch (PlayerUtils.offGroundTicks) {
                        case 1 -> 80f;
                        default -> 50.0f;
                    };
                    smooth -= RandomUtils.generateRandomFloat(0.001f, 0.005f);
                    rotation.yaw = RotationUtils.getServerRotation().getYaw() + RotationUtils.smooth((float) diff, smooth);
                }
            } else {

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


        if (lastRotation != null && blockData != null
                && RayTraceSIM.didHitBlockFace(mc.player, lastRotation.yaw, lastRotation.pitch, blockData.pos(), blockData.facing(), true)) {
            return lastRotation;
        }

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


    private Rotation normalizedRotation(Rotation r) {
        if (r == null) return null;
        float baseYaw = RotationManager.currentRotations != null
                ? RotationManager.currentRotations[0]
                : mc.player.getYaw();
        r.yaw = baseYaw + net.minecraft.util.math.MathHelper.wrapDegrees(r.yaw - baseYaw);
        return r;
    }

    private static final boolean alwaysUpdateRot = false;


    @EventTarget
    public void onMotion(MotionEvent event) {
        if (mc.player == null || mc.world == null) return;

        if (event.isPre()) {

            if (mode.is("Telly")) {

                mc.options.sneakKey.setPressed(eagle.getValue() && placeCount % 4 == 0);
            } else {
                boolean shouldSneak = shouldSneakThisTick;

                if (safeWalk.getValue() && mc.player.isOnGround() && isOnBlockEdge(edgeDistance.getValue())) {
                    shouldSneak = true;
                }
                mc.options.sneakKey.setPressed(shouldSneak);
            }





            place();
        }
    }


    private void place() {
        if (blockData == null || rot == null) return;
        if (mc.interactionManager == null) return;
        if (!canPlace) return;





        BlockHitResult block = RayTraceSIM.getFacedBlock(rot.yaw, rot.pitch);
        if (!RayTraceSIM.didHitBlockFace(mc.player, rot.yaw, rot.pitch, blockData.pos(), blockData.facing(), true)) {
            return;
        }

        if (this.blockSlot.hand().equals(Hand.MAIN_HAND)) {
            mc.player.getInventory().setSelectedSlot(this.blockSlot.slot());
        }







        if (duplicateRotPlace.getValue() && RotationManager.currentRotations != null
                && RotationManager.lastRotations != null) {
            float deltaX = Math.abs(net.minecraft.util.math.MathHelper.wrapDegrees(
                    RotationManager.currentRotations[0] - RotationManager.lastRotations[0]));
            if (deltaX > 2.0f && lastPlacedDeltaX > 0.0f
                    && Math.abs(deltaX - lastPlacedDeltaX) < 0.0001f) {
                return;
            }
        }





        BlockPos placePos = blockData.pos().offset(blockData.facing());
        if (mc.player.getBoundingBox().expand(-0.2).intersects(new Box(placePos))) {
            return;
        }

        if (interactItem.getValue()) {
            mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
        }


        ActionResult result = mc.interactionManager.interactBlock(mc.player, this.blockSlot.hand(), block);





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






    @EventTarget
    public void onMoveInput(MoveInputEvent event) {
        if (mc.player == null) return;







        if (mc.player.isOnGround() && rotateCount > 0) {
            event.setForward(0);
            event.setStrafe(0);
            event.setJumping(false);
            return;
        }

        if (this.blockSlot == null || blockSlot.check()) return;


        if (PlayerUtils.onGroundTicks > (smoothed.getValue() && safeMode.getValue() && !testOnGround.getValue() ? 1 : 0)
                && !mc.options.jumpKey.isPressed() && MovementUtil.isMoving() && mode.is("Telly")) {

            switch (jumpMode.getValue()) {
                case "None" -> {
                    return;
                }
                case "Parkour" -> {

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








            ((LivingEntityAccessor) mc.player).setJumpingCooldown(0);

            if (eagle.getValue() && mode.is("Telly")) {
                waitingForEagleSneak = true;
                tellyJumpTicks = 0;
            }
        }
    }


    @EventTarget
    public void onSlow(SlowEvent event) {
        if (PlayerUtils.onGroundTicks == 1 && testOnGround.getValue() && smoothed.getValue()
                && !noUptelly.getValue() && safeMode.getValue() && mc.options.jumpKey.isPressed()) {
            event.setForward(event.getForward() * 0.2f);
            event.setSideways(event.getSideways() * 0.2f);
        }
    }


    @EventTarget
    public void onJump(JumpEvent event) {
        if (!canPlace && blockData != null && rotateCount > 0) {
            event.setCancelled(true);
        }
    }




    public int getBlocksPerSecond() {
        long now = System.currentTimeMillis();
        while (!placeTimes.isEmpty() && now - placeTimes.peekFirst() > 1000L) {
            placeTimes.pollFirst();
        }
        return placeTimes.size();
    }


    public float getCountRate() {
        int count = Math.max(0, getBlockCountHotbar());
        if (count > startHotbarCount) startHotbarCount = count;
        return MathHelper.clamp((float) count / Math.max(1, startHotbarCount), 0f, 1f);
    }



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


    private boolean isOnBlockEdge(float inflate) {
        if (mc.world == null || mc.player == null) return false;
        Box box = mc.player.getBoundingBox()
                .offset(0.0, -0.5, 0.0)
                .expand(-inflate, 0.0, -inflate);
        return !mc.world.getBlockCollisions(mc.player, box).iterator().hasNext();
    }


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
