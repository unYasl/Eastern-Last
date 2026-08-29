package com.eastern.gui.startup;

import com.eastern.Eastern;
import com.eastern.gui.mainmenu.MainMenu;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.skia.SkiaRenderer;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Font;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import org.lwjgl.glfw.GLFW;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.CompletableFuture;

import static com.eastern.util.UiMathUtil.*;

public final class StartupOverlayManager {
    private enum Stage {
        SPINNER, SPINNER_FADE, WELCOME, WELCOME_TO_LOGIN, LOGIN, LOGIN_TO_AVATAR, AVATAR_SETUP, INITIALIZING, DONE
    }

    private static final long SPINNER_FADE_DURATION_MS = 500L;
    private static final long WELCOME_DURATION_MS = 1400L;
    private static final long LOGIN_TRANSITION_DURATION_MS = 1600L;
    private static final long SWITCH_ANIMATION_DURATION_MS = 600L;

    private static final String CACHE_DIR = "Eastern/Cache";
    private static final String USER_CONFIG_PATH = CACHE_DIR + "/user.json";
    private static final String AVATAR_DIR_PATH = CACHE_DIR + "/Avatars";
    private static final int MAX_LOGIN_NAME_LENGTH = 16;

    private static final StartupLoginRenderer LOGIN_RENDERER = new StartupLoginRenderer();
    private static final StartupAvatarRenderer AVATAR_RENDERER = new StartupAvatarRenderer();

    private static boolean active;
    private static Stage stage = Stage.DONE;
    private static long stageStartTimeMs;
    private static long overlayStartTimeMs;

    private static int initializingFrames;
    private static CompletableFuture<Void> reloadFuture;

    private static String loginName = "";
    private static String avatarPath = "";
    private static boolean loginInputFocused;

    private static float inputBoxX, inputBoxY, inputBoxW, inputBoxH;
    private static float nextButtonX, nextButtonY, nextButtonW, nextButtonH;

    private StartupOverlayManager() {
    }

    public static void initialize() {
        active = true;
        stage = Stage.SPINNER;
        stageStartTimeMs = System.currentTimeMillis();
        overlayStartTimeMs = stageStartTimeMs;
        initializingFrames = 0;
        reloadFuture = null;
        loginInputFocused = false;

        extractDefaultResources();

        loadUserConfig();

        LOGIN_RENDERER.reset();
        AVATAR_RENDERER.reset();
    }

    private static void extractDefaultResources() {
        try {
            File runDir = MinecraftClient.getInstance().runDirectory;

            File cacheImagesDir = new File(runDir, "Eastern/Cache/Images");
            if (!cacheImagesDir.exists()) {
                cacheImagesDir.mkdirs();
            }
            extractFile(cacheImagesDir, "Login.png", "/assets/eastern/Image/Login.png");
            extractFile(cacheImagesDir, "Login_thumbnail.png", "/assets/eastern/Image/Login_thumbnail.png");
        } catch (Exception e) {
            Eastern.logger.error("Failed to extract resources", e);
        }
    }

    private static void extractFile(File dir, String fileName, String resourcePath) {
        File target = new File(dir, fileName);
        if (target.exists()) return;

        try (InputStream is = StartupOverlayManager.class.getResourceAsStream(resourcePath)) {
            if (is != null) {
                Files.copy(is, target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Exception e) {
            Eastern.logger.error("Error extracting file: " + fileName, e);
        }
    }

    private static void loadUserConfig() {
        try {
            File configFile = new File(MinecraftClient.getInstance().runDirectory, USER_CONFIG_PATH);
            if (configFile.exists()) {
                try (FileReader reader = new FileReader(configFile)) {
                    JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                    loginName = json.get("username").getAsString();
                    if (json.has("avatar")) {
                        avatarPath = json.get("avatar").getAsString();
                    }
                }
                Eastern.logger.info("Logged in as user: {}", loginName);
            } else {
                resetUserConfigValues();
            }
        } catch (Exception e) {
            resetUserConfigValues();
        }
    }

    public static void saveUserConfig() {
        try {
            File dir = new File(MinecraftClient.getInstance().runDirectory, CACHE_DIR);
            if (!dir.exists()) {
                dir.mkdirs();
            }

            JsonObject json = new JsonObject();
            json.addProperty("username", loginName);
            json.addProperty("avatar", avatarPath);

            try (FileWriter writer = new FileWriter(new File(dir, "user.json"))) {
                writer.write(json.toString());
            }
        } catch (Exception e) {
            Eastern.logger.error("Failed to save user config", e);
        }
    }

    public static void logout() {
        try {
            File configFile = new File(MinecraftClient.getInstance().runDirectory, USER_CONFIG_PATH);
            Files.deleteIfExists(configFile.toPath());
            initialize();
            MinecraftClient.getInstance().setScreen(new TitleScreen());
        } catch (Exception e) {
            Eastern.logger.error("Logout failed", e);
        }
    }

    public static boolean isActive() {
        return active;
    }

    public static boolean shouldCaptureInput() {
        return active && (stage == Stage.LOGIN || stage == Stage.AVATAR_SETUP);
    }

    public static void render(Canvas canvas, MinecraftClient client) {
        if (!active || client == null || client.getWindow() == null) return;

        long now = System.currentTimeMillis();
        tickState(now);
        if (!active) return;

        float width = client.getWindow().getFramebufferWidth();
        float height = client.getWindow().getFramebufferHeight();
        int accentColor = StartupLoadingRenderer.getAccentColor();

        float bgAlpha = (stage == Stage.WELCOME_TO_LOGIN) ? clamp01((now - stageStartTimeMs) / (float) LOGIN_TRANSITION_DURATION_MS) : 1f;
        if (stage == Stage.SPINNER || stage == Stage.WELCOME || stage == Stage.SPINNER_FADE) bgAlpha = 0f;
        LOGIN_RENDERER.drawBackground(canvas, width, height, bgAlpha);

        if (stage == Stage.LOGIN) {
            drawLogin(canvas, client, now, 1f, 0f, accentColor);
        } else if (stage == Stage.WELCOME_TO_LOGIN) {
            float progress = clamp01((now - stageStartTimeMs) / (float) LOGIN_TRANSITION_DURATION_MS);
            drawLoginInsideTransition(canvas, client, now, progress, accentColor);
        } else if (stage == Stage.LOGIN_TO_AVATAR) {
            float t = clamp01((now - stageStartTimeMs) / (float) SWITCH_ANIMATION_DURATION_MS);
            float eased = easeOutCubic(t);
            drawLogin(canvas, client, now, 1f - eased, -150f * eased, accentColor);
            AVATAR_RENDERER.render(canvas, width, height, eased, 150f * (1f - eased), loginName, client.mouse.getX(), client.mouse.getY());
        } else if (stage == Stage.AVATAR_SETUP) {
            AVATAR_RENDERER.render(canvas, width, height, 1f, 0f, loginName, client.mouse.getX(), client.mouse.getY());
        } else if (stage == Stage.INITIALIZING) {
            renderInitializing(canvas, width, height, now);
        }

        renderTopOverlays(canvas, width, height, now, accentColor);
    }

    private static void drawLoginInsideTransition(Canvas canvas, MinecraftClient client, long now, float progress, int accentColor) {
        float width = client.getWindow().getFramebufferWidth();
        float height = client.getWindow().getFramebufferHeight();
        LOGIN_RENDERER.drawLoginCard(canvas, width, height, now, progress, false, accentColor, loginName, loginInputFocused, client.mouse.getX(), client.mouse.getY(), 1f, 0f);
    }

    private static void drawLogin(Canvas canvas, MinecraftClient client, long now, float alpha, float xOffset, int accentColor) {
        float width = client.getWindow().getFramebufferWidth();
        float height = client.getWindow().getFramebufferHeight();
        StartupLoginRenderer.RenderResult result = LOGIN_RENDERER.drawLoginCard(canvas, width, height, now, 1f, true, accentColor, loginName, loginInputFocused, client.mouse.getX(), client.mouse.getY(), alpha, xOffset);
        if (alpha > 0.1f) {
            inputBoxX = result.inputBoxX();
            inputBoxY = result.inputBoxY();
            inputBoxW = result.inputBoxW();
            inputBoxH = result.inputBoxH();
            nextButtonX = result.nextButtonX();
            nextButtonY = result.nextButtonY();
            nextButtonW = result.nextButtonW();
            nextButtonH = result.nextButtonH();
        }
    }

    private static void tickState(long now) {
        if (stage == Stage.SPINNER && now - stageStartTimeMs >= SPINNER_FADE_DURATION_MS) {
            stage = Stage.SPINNER_FADE;
            stageStartTimeMs = now;
        } else if (stage == Stage.SPINNER_FADE && now - stageStartTimeMs >= SPINNER_FADE_DURATION_MS) {
            stage = Stage.WELCOME;
            stageStartTimeMs = now;
        } else if (stage == Stage.WELCOME && now - stageStartTimeMs >= WELCOME_DURATION_MS) {
            if (!loginName.isEmpty()) stage = Stage.INITIALIZING;
            else stage = Stage.WELCOME_TO_LOGIN;
            stageStartTimeMs = now;
        } else if (stage == Stage.WELCOME_TO_LOGIN && now - stageStartTimeMs >= LOGIN_TRANSITION_DURATION_MS) {
            stage = Stage.LOGIN;
            stageStartTimeMs = now;
        } else if (stage == Stage.LOGIN_TO_AVATAR && now - stageStartTimeMs >= SWITCH_ANIMATION_DURATION_MS) {
            stage = Stage.AVATAR_SETUP;
            stageStartTimeMs = now;
        }
    }

    private static void renderTopOverlays(Canvas canvas, float width, float height, long now, int accentColor) {
        float spinnerAlpha = getSpinnerAlpha(now);
        if (spinnerAlpha > 0.01f) {
            float radius = Math.max(18f, Math.min(width, height) * 0.045f) + 9f;
            StartupLoadingRenderer.drawSpinner(canvas, width * 0.5f, height * 0.5f, radius, radius * 0.16f, accentColor, spinnerAlpha, now, overlayStartTimeMs);
        }
        float welcomeAlpha = getWelcomeAlpha(now);
        if (welcomeAlpha > 0.01f) StartupLoadingRenderer.drawWelcome(canvas, width * 0.5f, height * 0.5f, welcomeAlpha);
    }

    private static void renderInitializing(Canvas canvas, float width, float height, long now) {
        LOGIN_RENDERER.drawBackground(canvas, width, height, 1f);
        float cx = width * 0.5f, cy = height * 0.5f;
        StartupLoadingRenderer.drawSpinner(canvas, cx, cy, 30f, 4f, StartupLoadingRenderer.getAccentColor(), 1f, now, overlayStartTimeMs);
        Font font = SkiaFontManager.getMedium(32f);
        if (font != null)
            SkiaRenderer.drawCenteredString(canvas, "Initializing resources...", cx, cy + 80f, font, 0xFFFFFFFF);
        // 进入 INITIALIZING 当帧立刻发起资源重载，与 spinner 展示并行
        if (reloadFuture == null)
            reloadFuture = MinecraftClient.getInstance().reloadResources();
        // 保留最少 30 帧 spinner 展示，避免闪屏；资源就绪后进入主菜单
        if (++initializingFrames > 30 && reloadFuture != null && reloadFuture.isDone()) finish();
    }

    public static boolean handleMouseClick(double mx, double my, int button, int action) {
        if (!active) return false;

        if (stage == Stage.LOGIN) {
            if (action == GLFW.GLFW_PRESS && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                if (isInside(mx, my, nextButtonX, nextButtonY, nextButtonW, nextButtonH)) {
                    if (!loginName.isEmpty()) {
                        enterLoginToAvatarTransition();
                    }
                    return true;
                }
                loginInputFocused = isInside(mx, my, inputBoxX, inputBoxY, inputBoxW, inputBoxH);
            }
        } else if (stage == Stage.AVATAR_SETUP) {
            if (action == GLFW.GLFW_PRESS) {
                if (AVATAR_RENDERER.handleMouseClick(mx, my, button, loginName)) {
                    avatarPath = MinecraftClient.getInstance().runDirectory.getAbsolutePath() + "/" + AVATAR_DIR_PATH + "/" + loginName + ".png";
                    startInitialization();
                }
            } else if (action == GLFW.GLFW_RELEASE) {
                AVATAR_RENDERER.handleMouseRelease(button);
            }
        }

        return shouldCaptureInput();
    }

    private static void startInitialization() {
        saveUserConfig();
        stage = Stage.INITIALIZING;
        initializingFrames = 0;
        stageStartTimeMs = System.currentTimeMillis();
    }

    private static void finish() {
        active = false;
        stage = Stage.DONE;
        MinecraftClient.getInstance().setScreen(new MainMenu());
    }

    public static void handleMouseScroll(double amount) {
        if (stage == Stage.AVATAR_SETUP) {
            AVATAR_RENDERER.handleScroll(amount);
        }
    }

    public static boolean handleKeyInput(int action, KeyInput input) {
        if (!shouldCaptureInput() || input == null || action != GLFW.GLFW_PRESS) {
            return false;
        }

        if (stage == Stage.LOGIN) {
            if (input.key() == GLFW.GLFW_KEY_ENTER) {
                if (!loginName.isEmpty()) {
                    enterLoginToAvatarTransition();
                }
                return true;
            }

            if (loginInputFocused && input.key() == GLFW.GLFW_KEY_BACKSPACE && !loginName.isEmpty()) {
                loginName = loginName.substring(0, loginName.length() - 1);
            }
        }

        return true;
    }

    public static boolean handleCharInput(CharInput input) {
        if (stage == Stage.LOGIN && loginInputFocused && input.isValidChar()) {
            if (loginName.length() < MAX_LOGIN_NAME_LENGTH) {
                loginName += input.asString();
            }
            return true;
        }

        return false;
    }

    public static String getUserName() {
        return loginName.isEmpty() ? "null" : loginName;
    }

    public static String getUserAvatarPath() {
        return avatarPath;
    }

    private static float getSpinnerAlpha(long now) {
        if (stage == Stage.SPINNER) return 1f;
        if (stage == Stage.SPINNER_FADE) {
            return 1f - clamp01((now - stageStartTimeMs) / (float) SPINNER_FADE_DURATION_MS);
        }
        return 0f;
    }

    private static float getWelcomeAlpha(long now) {
        if (stage == Stage.WELCOME) {
            return clamp01((now - stageStartTimeMs) / 400f);
        }
        if (stage == Stage.WELCOME_TO_LOGIN) {
            return 1f - easeOutCubic(clamp01((now - stageStartTimeMs) / (float) LOGIN_TRANSITION_DURATION_MS));
        }
        return 0f;
    }

    public static boolean shouldBlockTitleScreen(net.minecraft.client.gui.screen.Screen screen) {
        if (!active) {
            return false;
        }
        return screen instanceof TitleScreen;
    }

    private static void resetUserConfigValues() {
        loginName = "";
        avatarPath = "";
    }

    private static void enterLoginToAvatarTransition() {
        stage = Stage.LOGIN_TO_AVATAR;
        stageStartTimeMs = System.currentTimeMillis();
        loginInputFocused = false;
    }
}
