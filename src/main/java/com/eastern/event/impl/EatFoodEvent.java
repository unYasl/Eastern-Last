package com.eastern.event.impl;

import com.eastern.event.base.Event;
import lombok.AllArgsConstructor;
import lombok.Getter;
import net.minecraft.item.ItemStack;


@Getter
@AllArgsConstructor
public class EatFoodEvent extends Event {
    private final ItemStack food;
}
