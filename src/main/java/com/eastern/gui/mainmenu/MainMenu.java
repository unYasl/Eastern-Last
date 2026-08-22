package com.eastern.gui.mainmenu;

import com.eastern.gui.mainmenu.background.BackgroundSelectionOverlay;
import com.eastern.gui.splash.SplashOverlay;
import com.eastern.gui.startup.StartupOverlayManager;
import com.eastern.util.MathUtil;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Image;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.text.Text;

public class MainMenu extends Screen {
    private final TitleRenderer renderer = new TitleRenderer();
    private final BackgroundSelectionOverlay backgroundOverlay = new BackgroundSelectionOverlay(renderer);
    private final SplashOverlay splashOverlay = new SplashOverlay();

    private long startTime;
    private long lastTime;
    private float animProgress = 0f;
    private float uiAlpha = 1f;

    private boolean isExiting = false;
    private Screen pendingScreen = null;
    private long exitStartTime;
    private int lastMouseX, lastMouseY;

    private static boolean firstInit = true;

    public MainMenu() {
        super(Text.of("Eastern Main Menu"));
    }

    public TitleRenderer getTitleRenderer() {
        return renderer;
    }

    @Override
    protected void init() {
        renderer.init();
        this.startTime = System.currentTimeMillis();
        this.lastTime = System.currentTimeMillis();
        this.isExiting = false;
        this.pendingScreen = null;
        this.uiAlpha = 1f;
        if (firstInit) {
            firstInit = false;
            splashOverlay.activate();
        }
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        long now = System.currentTimeMillis();
        float dt = (now - lastTime) / 1000f;
        lastTime = now;

        this.lastMouseX = mouseX;
        this.lastMouseY = mouseY;

        if (!isExiting) {
            animProgress = Math.min(1.0f, (now - startTime) / 1000f);
        } else {
            animProgress = Math.max(0.0f, 1.0f - (now - exitStartTime) / 1000f);
            if (animProgress <= 0 && pendingScreen != null) {
                this.client.setScreen(pendingScreen);
                return;
            }
        }

        float targetUiAlpha = backgroundOverlay.isActive() ? 0f : 1f;
        float speed = backgroundOverlay.isActive() ? 8f : 6f;
        uiAlpha = MathUtil.lerp(dt * speed, uiAlpha, targetUiAlpha);

    }

    public void renderSkia(Canvas canvas) {
        MinecraftClient client = this.client;
        if (client == null || client.getWindow() == null) return;

        float scale = (float) client.getWindow().getScaleFactor();
        float fbW = (float) client.getWindow().getFramebufferWidth();
        float fbH = (float) client.getWindow().getFramebufferHeight();
        double mx = lastMouseX * scale;
        double my = lastMouseY * scale;

        renderer.draw(canvas, fbW, fbH, animProgress, mx, my, uiAlpha);

        float animDelta = (System.currentTimeMillis() - lastTime) / 1000f;
        backgroundOverlay.render(canvas, fbW, fbH, mx, my, animDelta);

        if (splashOverlay.isVisible()) {
            Image bgSnapshot = SkiaRenderer.getSurface() != null
                    ? SkiaRenderer.getSurface().makeImageSnapshot()
                    : null;
            splashOverlay.render(canvas, bgSnapshot, fbW, fbH, animProgress, mx, my);
            if (bgSnapshot != null) bgSnapshot.close();
        }
    }

    @Override
    public boolean mouseClicked(Click click, boolean bl) {
        double scale = this.client.getWindow().getScaleFactor();
        double mx = click.x() * scale, my = click.y() * scale;

        if (splashOverlay.isActive()) {
            splashOverlay.onClick();
            return true;
        }

        if (backgroundOverlay.isActive()) {
            if (backgroundOverlay.mouseClicked(mx, my, click.button())) {
                return true;
            }
            return super.mouseClicked(click, bl);
        }

        if (!isExiting && uiAlpha > 0.9f) {

            if (renderer.isBackgroundButtonClicked(mx, my)) {
                backgroundOverlay.open();
                return true;
            }

            TitleRenderer.ButtonType clicked = renderer.getClickedButton(mx, my);
            if (clicked != null) {
                switch (clicked) {
                    case SINGLEPLAYER -> navigateTo(new SelectWorldScreen(this));
                    case MULTIPLAYER -> navigateTo(new MultiplayerScreen(this));
                    case STORE -> navigateTo(new com.eastern.ui.store.EasternStoreScreen());
                    case OPTIONS -> navigateTo(new OptionsScreen(this, this.client.options));
                    case QUIT -> this.client.scheduleStop();
                }
                return true;
            }

            if (renderer.isUserCardClicked(mx, my)) {
                StartupOverlayManager.logout();
                return true;
            }
        }
        return super.mouseClicked(click, bl);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (backgroundOverlay.isActive()) {
            return backgroundOverlay.mouseScrolled(verticalAmount);
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public void removed() {
        if (!isExiting) {
            renderer.dispose();
        }
        super.removed();
    }

    @Override
    public boolean shouldCloseOnEsc() {
        if (backgroundOverlay.isActive()) {
            backgroundOverlay.close();
            return true;
        }
        return false;
    }

    private void navigateTo(Screen target) {
        this.isExiting = true;
        this.exitStartTime = System.currentTimeMillis();
        this.pendingScreen = target;
    }
}
