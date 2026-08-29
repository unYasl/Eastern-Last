package com.eastern.util.player;

import com.eastern.util.player.BlockUtil;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;

// 物品栏小工具：判断手上的方块能不能当整块放
public class InventoryUtil {
    public static boolean isFullBlock(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (!(stack.getItem() instanceof BlockItem blockItem)) return false;
        return BlockUtil.isPlaceable(blockItem.getBlock());
    }
}
