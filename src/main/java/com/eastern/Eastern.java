package com.eastern;

import com.eastern.command.CommandManager;
import com.eastern.config.ConfigManager;
import com.eastern.event.EventBus;
import com.eastern.event.base.EventManager;
import com.eastern.event.impl.RenderSkiaEvent;
import com.eastern.gui.mainmenu.MainMenu;
import com.eastern.gui.startup.StartupOverlayManager;
import com.eastern.management.FriendManager;
import com.eastern.management.PacketManager;
import com.eastern.management.RotationManager;
import com.eastern.management.TargetManager;
import com.eastern.module.ModuleManager;
import com.eastern.ui.font.FontManager;
import com.eastern.ui.clickgui.ClickGuiScreen;
import com.eastern.ui.hud.HUDDesignerScreen;
import com.eastern.util.IMinecraft;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.skia.BlurUtil;
import com.eastern.util.skia.SkiaRenderer;
import com.eastern.util.system.SMTCManager;
import lombok.Getter;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.MinecraftClient;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

import javax.imageio.ImageIO;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWImage;
import org.lwjgl.system.MemoryStack;


/// Base dev:DSJ
/// Eastern dev: Yasl,yy130202,moro
/// rename by Yasl
/// Organize by yy130202 and Claude
/// Tanks :Moro,Deepseek,Claude,ChatGPT


@Getter
public class Eastern implements IMinecraft, ClientModInitializer {
    public static Eastern instance;
    /// 调试日志
    public static Logger logger = LogManager.getLogger("Eastern");
    public static String name = "Eastern";
    public static String version = "Release";

    private EventManager eventManager;
    private ModuleManager moduleManager;
    private CommandManager commandManager;
    private ConfigManager configManager;
    private RotationManager rotationManager;
    private TargetManager targetManager;
    private FriendManager friendManager;
    private FontManager fontManager;
    private PacketManager packetManager;

    private boolean iconSet = false;

    // 创建所有Manager的实例
    public void init() {
        EventBus.INSTANCE.clear();
        eventManager = new EventManager();
        moduleManager = new ModuleManager();
        commandManager = new CommandManager();
        configManager = new ConfigManager();
        rotationManager = new RotationManager();
        targetManager = new TargetManager();
        friendManager = new FriendManager();
        fontManager = new FontManager();
        packetManager = new PacketManager();

        extractDefaultResources();


        com.eastern.netease.NeteaseSession.load();
        com.eastern.netease.X19ApiClient.setSessionProvider(
                new com.eastern.netease.X19ApiClient.SessionProvider() {
                    @Override
                    public String userId() {
                        var st = com.eastern.netease.NeteaseSession.get();
                        return st.userId == null ? "" : st.userId;
                    }

                    @Override
                    public String userToken() {
                        var st = com.eastern.netease.NeteaseSession.get();
                        return st.token == null ? "" : st.token;
                    }
                });
        eventManager.register(com.eastern.netease.JoinGameFlow.WORLD_LISTENER);

        SkiaFontManager.init();

        SMTCManager.INSTANCE.start();

        StartupOverlayManager.initialize();
    }

    private void extractDefaultResources() {
        try {
            File easternDir = new File(MinecraftClient.getInstance().runDirectory, "Eastern");
            if (!easternDir.exists()) {
                easternDir.mkdirs();
            }
///大小写不用管
            File bgFile = new File(easternDir, "Background.png");
            if (!bgFile.exists()) {
                try (InputStream is = Eastern.class.getResourceAsStream("/assets/eastern/Image/Background.png")) {
                    if (is != null) {
                        Files.copy(is, bgFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                        logger.info("Extracted default background");
                    }
                }
            }
        } catch (Exception e) {
            logger.error("Failed to extract default resources", e);
        }
    }

    public void shutdown() {
        SMTCManager.INSTANCE.shutdown();
        configManager.saveAll();
    }

    @Override
    public void onInitializeClient() {
        instance = this;
        init();
    }

    public static void onRenderSkia() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) return;

        BlurUtil.beginFrame();

        instance.ensureWindowIconSet(client);

        if (StartupOverlayManager.isActive()) {
            SkiaRenderer.render(canvas -> StartupOverlayManager.render(canvas, client));
            return;
        }

        EventBus.INSTANCE.post(new RenderSkiaEvent(client));

        if (client.currentScreen instanceof MainMenu screen) {
            SkiaRenderer.render(screen::renderSkia);
        }

        if (client.currentScreen instanceof com.eastern.gui.mainmenu.EasternWorldScreen screen) {
            SkiaRenderer.render(screen::renderSkia);
        }

        if (client.currentScreen instanceof com.eastern.gui.mainmenu.EasternMultiplayerScreen screen) {
            SkiaRenderer.render(screen::renderSkia);
        }

        if (client.currentScreen instanceof com.eastern.gui.mainmenu.EasternViaFabricPlusScreen screen) {
            SkiaRenderer.render(screen::renderSkia);
        }

        if (client.currentScreen instanceof com.eastern.gui.mainmenu.EasternOptionsScreen screen) {
            SkiaRenderer.render(screen::renderSkia);
        }

        if (client.currentScreen instanceof com.eastern.ui.store.EasternStoreScreen screen) {
            SkiaRenderer.render(screen::renderSkia);
        }

        if (client.currentScreen instanceof ClickGuiScreen screen) {
            SkiaRenderer.render(screen::renderSkia);
        }

        if (client.currentScreen instanceof com.eastern.ui.nitrogui.NitroClickGuiScreen screen) {
            SkiaRenderer.render(screen::renderSkia);
        }

        if (client.currentScreen instanceof com.eastern.ui.oneconfig.OneConfigStyleGuiScreen screen) {
            SkiaRenderer.render(screen::renderSkia);
        }

        if (client.currentScreen instanceof com.eastern.ui.opalgui.OpalClickGuiScreen screen) {
            SkiaRenderer.render(screen::renderSkia);
        }

        if (client.currentScreen instanceof com.eastern.ui.navengui.NavenClickGuiScreen screen) {
            SkiaRenderer.render(screen::renderSkia);
        }

        if (client.currentScreen instanceof com.eastern.ui.staraingui.StarainClickGuiScreen screen) {
            SkiaRenderer.render(screen::renderSkia);
        }

        if (client.currentScreen instanceof com.eastern.ui.zengui.ZenClickGuiScreen screen) {
            SkiaRenderer.render(screen::renderSkia);
        }

        if (client.currentScreen instanceof com.eastern.ui.zengui.Eastern2ClickGuiScreen screen) {
            SkiaRenderer.render(screen::renderSkia);
        }

        if (client.currentScreen instanceof HUDDesignerScreen screen) {
            SkiaRenderer.render(screen::renderSkia);
        }


        if (com.eastern.ui.hud.HudEditOverlay.getInstance().isActive()) {
            SkiaRenderer.render(com.eastern.ui.hud.HudEditOverlay.getInstance()::render);
        }
    }

    private void ensureWindowIconSet(MinecraftClient client) {
        if (iconSet) return;
        if (client.getWindow() == null) return;
        long handle = client.getWindow().getHandle();
        if (handle == 0) return;

        try (InputStream is = Eastern.class.getResourceAsStream("/assets/eastern/icon32×32.png")) {
            if (is == null) {
                logger.warn("Window icon resource not found");
                iconSet = true;
                return;
            }

            BufferedImage img = ImageIO.read(is);
            if (img == null) {
                iconSet = true;
                return;
            }

            int w = img.getWidth();
            int h = img.getHeight();
            int[] pixels = new int[w * h];
            img.getRGB(0, 0, w, h, pixels, 0, w);

            ByteBuffer buffer = ByteBuffer.allocateDirect(w * h * 4);
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int pixel = pixels[y * w + x];
                    buffer.put((byte) ((pixel >> 16) & 0xFF));
                    buffer.put((byte) ((pixel >> 8) & 0xFF));
                    buffer.put((byte) (pixel & 0xFF));
                    buffer.put((byte) ((pixel >> 24) & 0xFF));
                }
            }
            buffer.flip();

            try (MemoryStack stack = MemoryStack.stackPush()) {
                GLFWImage image = GLFWImage.malloc(stack);
                image.set(w, h, buffer);

                GLFWImage.Buffer iconBuffer = GLFWImage.malloc(1, stack);
                iconBuffer.put(0, image);

                GLFW.glfwSetWindowIcon(handle, iconBuffer);
            }

            logger.info("Window icon set");
        } catch (Exception e) {
            logger.error("Failed to set window icon", e);
        }

        iconSet = true;
    }
}
