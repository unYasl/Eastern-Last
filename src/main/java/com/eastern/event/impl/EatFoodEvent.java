package com.eastern.event.impl;

import com.eastern.event.base.Event;
import lombok.AllArgsConstructor;
import lombok.Getter;
import net.minecraft.item.ItemStack;

/**
 * 吃食物事件（Nitro EatFoodEvent 语义：本地玩家吃下食物时触发）。
 * GappleIndicator 用它检测金苹果食用以启动旋转/红光动画。
 */
@Getter
@AllArgsConstructor
public class EatFoodEvent extends Event {
    private final ItemStack food;
}
