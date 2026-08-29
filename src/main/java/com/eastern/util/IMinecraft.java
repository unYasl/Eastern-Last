package com.eastern.util;

import com.eastern.Eastern;
import net.minecraft.client.MinecraftClient;

// 工具类实现这个接口就能直接拿 mc 和主实例，省得每个类都取一次
public interface IMinecraft {
    MinecraftClient mc = MinecraftClient.getInstance();
    Eastern instance = Eastern.instance;
}
