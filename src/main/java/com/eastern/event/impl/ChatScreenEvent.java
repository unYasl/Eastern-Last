package com.eastern.event.impl;

import com.eastern.event.base.Event;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;
import net.minecraft.client.gui.DrawContext;

@Getter
@Setter
@AllArgsConstructor
public class ChatScreenEvent extends Event {
    private DrawContext context;
    private int mouseX, mouseY;
}
