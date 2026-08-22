package com.eastern.event.impl;

import com.eastern.event.base.Event;
import lombok.AllArgsConstructor;
import lombok.Getter;
import net.minecraft.entity.Entity;

@Getter
@AllArgsConstructor
public class AttackEvent extends Event {
    private final Entity entity;
}
