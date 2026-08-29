package com.eastern.ui.clickgui;

import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.module.impl.render.ClickGui;
import com.eastern.ui.hud.HUDDesignerScreen;
import com.eastern.util.IMinecraft;
import com.eastern.util.animation.anime.Animation;
import com.eastern.util.animation.anime.Easings;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.font.Icon;
import com.eastern.util.skia.BlurUtil;
import com.eastern.util.skia.SkiaRenderer;
import com.eastern.util.ColorUtils;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.Surface;
import io.github.humbleui.types.Rect;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

///Tanks Makise Client
/// Skid by Yasl

// 经典 Makise 风 ClickGUI 主屏：面板可拖拽并记忆位置，右下角是 HUD 编辑入口
public class ClickGuiScreen extends Screen implements IMinecraft {
    private static final float DESIGN_BTN_SIZE = 40f;
    private static final float DESIGN_BTN_MARGIN = 8f;

    private final List<Panel> panels = new ArrayList<>();
    private final Animation openAnimation = new Animation(Easings.CUBIC_OUT, 300);
    private boolean closing = false;

    private final Paint layerPaint = new Paint();
    private float designBtnX, designBtnY;

    public ClickGuiScreen() {
        super(Text.of("ClickGui"));
        ClickGui clickGui = (ClickGui) instance.getModuleManager().getModule(ClickGui.class);
        Map<String, float[]> savedLayout = parseLayout(clickGui != null ? clickGui.getLayoutData() : "");

        float screenW = mc.getWindow().getScaledWidth();
        float screenH = mc.getWindow().getScaledHeight();

        int x = 20;
        for (Category category : Category.values()) {
            float panelX = x;
            float panelY = 20f;

            float[] saved = savedLayout.get(category.name());
            if (saved != null) {
                panelX = saved[0];
                panelY = saved[1];
            }

            if (screenW > 0f && screenH > 0f) {
                panelX = Math.max(0f, Math.min(panelX, screenW - 114f));
                panelY = Math.max(0f, Math.min(panelY, screenH - 24f));
            }

            panels.add(new Panel(category, panelX, panelY, 114));
            x += 124;
        }
    }

    @Override
    protected void init() {
        if (openAnimation.getValue() < 0.01f && !closing) {
            openAnimation.setValue(0f);
            openAnimation.animate(1.0f);
        }

        ClickGui clickGui = (ClickGui) instance.getModuleManager().getModule(ClickGui.class);
        if (clickGui != null) clickGui.setEnabled(true);

        SkiaRenderer.updateSize(mc.getWindow().getFramebufferWidth(), mc.getWindow().getFramebufferHeight());
    }

    @Override
    public void removed() {
        savePanelLayout();
        ClickGui clickGui = (ClickGui) instance.getModuleManager().getModule(ClickGui.class);
        if (clickGui != null) clickGui.setEnabled(false);

        instance.getConfigManager().saveAll();
    }

    public boolean isClosing() {
        return closing;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        if (closing && !openAnimation.isRunning() && openAnimation.getValue() <= 0.01f) {
            super.close();
        }
    }

    public void renderSkia(Canvas canvas) {
        float progress = openAnimation.getValue();
        if (progress <= 0.001f && closing) return;

        float scale = (float) mc.getWindow().getScaleFactor();
        float sw = (float) mc.getWindow().getScaledWidth();
        float sh = (float) mc.getWindow().getScaledHeight();

        ClickGui clickGui = (ClickGui) instance.getModuleManager().getModule(ClickGui.class);
        int themeColor = clickGui != null ? clickGui.getThemeColor() : 0xFFBB86FC;

        if (clickGui != null && clickGui.isBlurEnabled()) {
            drawBlurBackground(canvas, clickGui.getBlurRadius());
        }

        canvas.resetMatrix();
        canvas.scale(scale, scale);

        layerPaint.setAlphaf(progress);
        canvas.saveLayer(Rect.makeXYWH(0, 0, sw, sh), layerPaint);

        canvas.translate(sw / 2f, sh / 2f);
        float currentScale = 0.8f + 0.2f * progress;
        canvas.scale(currentScale, currentScale);
        canvas.translate(-sw / 2f, -sh / 2f);

        for (Panel panel : panels) {
            panel.render(canvas, mc.mouse.getX() / scale, mc.mouse.getY() / scale, themeColor);
        }

        drawDesignButton(canvas, sw, sh, scale, progress);

        canvas.restore();
    }

    private void drawDesignButton(Canvas canvas, float sw, float sh, float scale, float alpha) {
        designBtnX = DESIGN_BTN_MARGIN;
        designBtnY = sh - DESIGN_BTN_MARGIN - DESIGN_BTN_SIZE;

        double mx = mc.mouse.getX() / scale;
        double my = mc.mouse.getY() / scale;
        boolean hover = mx >= designBtnX && mx <= designBtnX + DESIGN_BTN_SIZE
                && my >= designBtnY && my <= designBtnY + DESIGN_BTN_SIZE;

        float r = DESIGN_BTN_SIZE / 2f;
        io.github.humbleui.types.RRect circle = io.github.humbleui.types.RRect.makeXYWH(designBtnX, designBtnY, DESIGN_BTN_SIZE, DESIGN_BTN_SIZE, r);

        canvas.save();
        canvas.clipRRect(circle, true);

        Surface surface = SkiaRenderer.getSurface();
        if (surface != null) {
            ClickGui clickGui = (ClickGui) instance.getModuleManager().getModule(ClickGui.class);
            if (clickGui != null && clickGui.isBlurEnabled()) {
                float normalized = Math.min(1f, Math.max(0f, (clickGui.getBlurRadius() - 1f) / 129f));
                float sigma = 0.9f + (float) (Math.pow(normalized, 1.28f) * 14f);
                BlurUtil.drawBlurredBackbuffer(canvas, surface.getWidth(), surface.getHeight(), sigma, alpha);
            }
        }

        try (Paint bgPaint = new Paint()) {
            bgPaint.setColor(ColorUtils.applyAlpha(hover ? 0xFF444444 : 0xFF222222, alpha * (hover ? 0.75f : 0.55f)));
            canvas.drawRect(io.github.humbleui.types.Rect.makeXYWH(designBtnX, designBtnY, DESIGN_BTN_SIZE, DESIGN_BTN_SIZE), bgPaint);
        }

        canvas.restore();

        var iconFont = SkiaFontManager.getIcon(20f);
        if (iconFont != null) {
            int iconColor = ColorUtils.applyAlpha(hover ? 0xFFFFFFFF : 0xFFCCCCCC, alpha);
            SkiaRenderer.drawCenteredString(canvas, Icon.DESIGN_SERVICES,
                    designBtnX + DESIGN_BTN_SIZE / 2f, designBtnY + DESIGN_BTN_SIZE / 2f, iconFont, iconColor);
        }
    }

    private void drawBlurBackground(Canvas canvas, int radius) {
        Surface surface = SkiaRenderer.getSurface();
        if (surface == null) return;

        float normalized = Math.min(1f, Math.max(0f, (radius - 1f) / 129f));
        float sigma = 0.9f + (float) (Math.pow(normalized, 1.28f) * 14f);

        BlurUtil.drawBlurredBackbuffer(canvas, surface.getWidth(), surface.getHeight(), sigma, 1f);
    }

    @Override
    public boolean mouseClicked(Click click, boolean bl) {
        if (click.button() == 0 && designBtnX != 0) {
            double mx = click.x();
            double my = click.y();
            if (mx >= designBtnX && mx <= designBtnX + DESIGN_BTN_SIZE
                    && my >= designBtnY && my <= designBtnY + DESIGN_BTN_SIZE) {
                mc.setScreen(new HUDDesignerScreen());
                return true;
            }
        }
        for (Panel panel : panels) {
            if (panel.mouseClicked(click.x(), click.y(), click.button())) return true;
        }
        return super.mouseClicked(click, bl);
    }

    @Override
    public boolean mouseReleased(Click click) {
        for (Panel panel : panels) {
            panel.mouseReleased(click.x(), click.y(), click.button());
        }
        savePanelLayout();
        return super.mouseReleased(click);
    }

    @Override
    public boolean shouldPause() { return false; }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {}

    @Override
    public void close() {
        if (!closing) {
            savePanelLayout();
            closing = true;
            openAnimation.animate(0f);
        }
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        for (Panel panel : panels) {
            if (panel.keyPressed(input)) return true;
        }
        if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
            this.close();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean charTyped(CharInput input) {
        for (Panel panel : panels) {
            if (panel.charTyped(input)) return true;
        }
        return super.charTyped(input);
    }

    private void savePanelLayout() {
        ClickGui clickGui = (ClickGui) instance.getModuleManager().getModule(ClickGui.class);
        if (clickGui == null) return;

        StringBuilder builder = new StringBuilder();
        for (Panel panel : panels) {
            if (builder.length() > 0) builder.append(';');
            builder.append(panel.getCategory().name())
                    .append('=')
                    .append(panel.getX())
                    .append(',')
                    .append(panel.getY());
        }

        clickGui.setLayoutData(builder.toString());
    }

    private static Map<String, float[]> parseLayout(String layoutData) {
        Map<String, float[]> layout = new HashMap<>();
        if (layoutData == null || layoutData.isBlank()) return layout;

        String[] entries = layoutData.split(";");
        for (String entry : entries) {
            String[] kv = entry.split("=", 2);
            if (kv.length != 2 || kv[0].isBlank()) continue;

            String[] xy = kv[1].split(",", 2);
            if (xy.length != 2) continue;

            try {
                float x = Float.parseFloat(xy[0]);
                float y = Float.parseFloat(xy[1]);
                if (Float.isFinite(x) && Float.isFinite(y)) {
                    layout.put(kv[0], new float[]{x, y});
                }
            } catch (NumberFormatException ignored) {}
        }
        return layout;
    }
}