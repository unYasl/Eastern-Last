package com.eastern.util.player;

import com.eastern.util.IMinecraft;
import lombok.Getter;
import lombok.experimental.UtilityClass;
import net.minecraft.item.ItemStack;

// 假手持物品：spoofing 期间渲染时把主手换成指定槽位的物品，骗过服务端和旁观者
@Getter
@UtilityClass
public class ItemSpoofUtil implements IMinecraft {
    private boolean spoofing = false;
    private int spoofedSlot = 0;

    public void startSpoof(int slot) {
        if (!spoofing && slot >= 0 && slot < 36) {
            spoofing = true;
            spoofedSlot = slot;
        }
    }

    public void stopSpoof() {
        spoofing = false;
        spoofedSlot = 0;
    }

    public ItemStack getStack() {
        if (mc.player == null) return ItemStack.EMPTY;

        if (spoofing && spoofedSlot >= 0 && spoofedSlot < 36) {
            return mc.player.getInventory().getStack(spoofedSlot);
        }

        return mc.player.getMainHandStack();
    }
}