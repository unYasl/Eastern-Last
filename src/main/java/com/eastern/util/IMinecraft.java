package com.eastern.util;

import com.eastern.Eastern;
import net.minecraft.client.MinecraftClient;

public interface IMinecraft {
    MinecraftClient mc = MinecraftClient.getInstance();
    Eastern instance = Eastern.instance;
}
