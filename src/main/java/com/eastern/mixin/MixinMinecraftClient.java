package com.eastern.mixin;

import com.eastern.Eastern;
import com.eastern.event.impl.TickEvent;
import com.eastern.event.impl.WorldEvent;
import com.eastern.gui.mainmenu.MainMenu;
import com.eastern.gui.startup.StartupOverlayManager;
import com.eastern.util.IMinecraft;
import com.eastern.util.Util;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.NoticeScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerWarningScreen;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.InactivityFpsLimiter;
import net.minecraft.client.realms.gui.screen.RealmsNotificationsScreen;
import net.minecraft.client.world.ClientWorld;
import org.apache.logging.log4j.LogManager;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftClient.class)
public abstract class MixinMinecraftClient implements IMinecraft {
    @Final
    @Shadow
    public GameOptions options;

    // 在 MinecraftClient 构造中途初始化 Eastern，FIELD 注入点跟版本走，升级容易断
    @Inject(method = "<init>", at = @At(value = "FIELD", target = "Lnet/minecraft/client/MinecraftClient;instance:Lnet/minecraft/client/MinecraftClient;", shift = At.Shift.AFTER, opcode = Opcodes.PUTSTATIC))
    private void preInit(CallbackInfo ci) {
        Eastern.instance = new Eastern();
        Eastern.logger = LogManager.getLogger(Eastern.name);
    }

    @Inject(method = "<init>", at = @At(value = "FIELD", target = "Lnet/minecraft/client/MinecraftClient;inGameHud:Lnet/minecraft/client/gui/hud/InGameHud;", shift = At.Shift.AFTER, opcode = Opcodes.PUTFIELD))
    private void postInit(CallbackInfo ci) {
        Eastern.instance.init();
    }

    @Inject(method = "stop", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/MinecraftClient;close()V", shift = At.Shift.AFTER))
    private void stop(CallbackInfo ci) {
        instance.shutdown();
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void tick(CallbackInfo ci) {
        if (mc.player == null || mc.world == null) return;

        if (mc.player.isOnGround()) {
            Util.offGroundTicks = 0;
            Util.onGroundTicks++;
        } else {
            Util.onGroundTicks = 0;
            Util.offGroundTicks++;
        }

        instance.getEventManager().call(new TickEvent());
    }

    @Inject(method = "setWorld(Lnet/minecraft/client/world/ClientWorld;)V", at = @At("HEAD"))
    private void setWorld(ClientWorld world, CallbackInfo ci) {
        instance.getEventManager().call(new WorldEvent(world));
    }

    @Redirect(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/option/InactivityFpsLimiter;update()I"))
    private int render(InactivityFpsLimiter instance) {
        return options.getMaxFps().getValue();
    }

    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void onSetScreen(Screen screen, CallbackInfo ci) {
        if (StartupOverlayManager.shouldBlockTitleScreen(screen)) {
            ci.cancel();
            return;
        }

        if (!StartupOverlayManager.isActive() && shouldRedirectToCustomTitle(screen)) {
            MinecraftClient client = (MinecraftClient) (Object) this;
            client.setScreen(new MainMenu());
            ci.cancel();
            return;
        }

        // 原版世界/多人选择界面（退世界回来的路径等）重定向到 Eastern 自定义界面
        if (screen instanceof net.minecraft.client.gui.screen.world.SelectWorldScreen) {
            MinecraftClient client = (MinecraftClient) (Object) this;
            client.setScreen(new com.eastern.gui.mainmenu.EasternWorldScreen());
            ci.cancel();
            return;
        }
        if (screen instanceof net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen) {
            MinecraftClient client = (MinecraftClient) (Object) this;
            client.setScreen(new com.eastern.gui.mainmenu.EasternMultiplayerScreen());
            ci.cancel();
        }
    }

    private static boolean shouldRedirectToCustomTitle(Screen screen) {
        if (screen == null || screen instanceof MainMenu) {
            return false;
        }
        return screen instanceof TitleScreen
                || screen instanceof RealmsNotificationsScreen
                || screen instanceof MultiplayerWarningScreen
                || screen instanceof NoticeScreen;
    }
}
