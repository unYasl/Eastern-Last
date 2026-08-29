package com.eastern.ui.opalgui;

import com.eastern.Eastern;
import com.eastern.module.Category;
import com.eastern.module.impl.render.ClickGui;
import com.eastern.ui.opalgui.component.CategoryPanel;
import com.eastern.ui.opalgui.component.ConfigCategoryPanel;
import com.eastern.ui.opalgui.component.OpalComponent;
import com.eastern.util.ColorUtils;
import com.eastern.util.IMinecraft;
import com.eastern.util.animation.anime.Animation;
import com.eastern.util.animation.anime.Easings;
import com.eastern.util.font.Icon;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.skia.BlurUtil;
import com.eastern.util.skia.SkiaRenderer;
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
import java.util.List;


// Opal 风格 ClickGUI 主屏：分类面板一列平铺，开合带缩放动画，Ctrl+F 搜索
/// Tanks Opalv2
/// Skid by Yasl
public final class OpalClickGuiScreen extends Screen implements IMinecraft {


    public static boolean displayingBinds;

    private static final float SEARCH_BAR_HEIGHT = 24f;

    private final List<OpalComponent> categoryPanels = new ArrayList<>();
    private final Animation openAnimation = new Animation(Easings.CUBIC_OUT, 300);
    private final Paint layerPaint = new Paint();
    private boolean closing;
    private boolean searchActive;
    private final StringBuilder searchQuery = new StringBuilder();
    private Animation searchAnimation;

    public OpalClickGuiScreen() {
        super(Text.of("OpalClickGui"));
        Category[] categories = Category.values();
        for (int i = 0; i < categories.length; i++) {
            categoryPanels.add(new CategoryPanel(categories[i], i, categories.length + 1));
        }

        categoryPanels.add(new ConfigCategoryPanel(categories.length, categories.length + 1));
    }

    @Override
    protected void init() {
        closing = false;
        openAnimation.setValue(0f);
        openAnimation.animate(1.0f);
        searchAnimation = new Animation(Easings.SINE_OUT, 260);
        searchAnimation.setValue(0f);
        categoryPanels.forEach(OpalComponent::init);

        ClickGui clickGui = (ClickGui) instance.getModuleManager().getModule(ClickGui.class);
        if (clickGui != null) clickGui.setEnabled(true);
        SkiaRenderer.updateSize(mc.getWindow().getFramebufferWidth(), mc.getWindow().getFramebufferHeight());
    }

    @Override
    public void removed() {
        ClickGui clickGui = (ClickGui) instance.getModuleManager().getModule(ClickGui.class);
        if (clickGui != null) clickGui.setEnabled(false);

        if (instance != null && instance.getConfigManager() != null) {
            instance.getConfigManager().saveAll();
        }
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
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

        displayingBinds = GLFW.glfwGetKey(mc.getWindow().getHandle(), GLFW.GLFW_KEY_TAB) == GLFW.GLFW_PRESS;

        OpalDraw.begin(canvas);

        float scale = (float) mc.getWindow().getScaleFactor();
        float sw = mc.getWindow().getScaledWidth();
        float sh = mc.getWindow().getScaledHeight();
        double mx = mc.mouse.getX() / scale;
        double my = mc.mouse.getY() / scale;


        ClickGui clickGui = (ClickGui) instance.getModuleManager().getModule(ClickGui.class);
        if (clickGui != null && clickGui.isBlurEnabled()) {
            Surface surface = SkiaRenderer.getSurface();
            if (surface != null) {
                float normalized = Math.min(1f, Math.max(0f, (clickGui.getBlurRadius() - 1f) / 129f));
                float sigma = 0.9f + (float) (Math.pow(normalized, 1.28f) * 14f);
                canvas.save();
                canvas.resetMatrix();
                BlurUtil.drawBlurredBackbuffer(canvas, surface.getWidth(), surface.getHeight(), sigma, 1f);
                canvas.restore();
            }
        }

        canvas.resetMatrix();
        canvas.scale(scale, scale);


        layerPaint.setAlphaf(progress);
        canvas.saveLayer(Rect.makeXYWH(0, 0, sw, sh), layerPaint);
        canvas.translate(sw / 2f, sh / 2f);
        float currentScale = 0.9f + 0.1f * progress;
        canvas.scale(currentScale, currentScale);
        canvas.translate(-sw / 2f, -sh / 2f);

        searchAnimation.animate(searchActive ? 1f : 0f);
        float searchProgress = searchAnimation.getValue();
        float searchOffset = searchProgress * SEARCH_BAR_HEIGHT;
        String query = searchActive ? searchQuery.toString() : "";

        int count = categoryPanels.size();
        float width = OpalTheme.panelWidth();
        float spacing = OpalTheme.PANEL_SPACING;
        float height = OpalTheme.ROW_HEIGHT;
        float y = OpalTheme.PANEL_TOP + searchOffset;
        float totalWidth = count * width + (count - 1) * spacing;
        float startX = (sw - totalWidth) / 2f;

        for (int i = 0; i < count; i++) {
            OpalComponent panel = categoryPanels.get(i);
            panel.setSearchQuery(query);
            panel.setDimensions(startX + i * (width + spacing), y, width, height);
            panel.render((int) mx, (int) my, 1f);
        }

        if (searchProgress > 0.01f) {
            drawSearchBar(startX, totalWidth, searchProgress);
        }

        String hint = searchActive ? "ESC to exit search" : "Ctrl+F to search";
        float hintW = OpalDraw.textWidth(hint, OpalTheme.FONT_BIND, false);
        OpalDraw.text(hint, sw - hintW - 8f, sh - 7f, OpalTheme.FONT_BIND, OpalTheme.TEXT_MUTED, false);

        canvas.restore();
    }

    private void drawSearchBar(float fullX, float fullW, float progress) {
        float w = Math.max(120f, fullW * 0.5f);
        float x = fullX + (fullW - w) / 2f;
        float h = SEARCH_BAR_HEIGHT - 6f;
        float top = OpalTheme.PANEL_TOP - (1f - progress) * 6f;
        float r = OpalTheme.radius();
        OpalDraw.alpha(progress, () -> {
            OpalDraw.drawRoundedRect(x, top, w, h, r,
                    OpalDraw.opacity(OpalTheme.ROW_BG, OpalTheme.rowBgOpacity()));

            OpalDraw.centeredIcon(Icon.SEARCH, x + 9.5f, top + h / 2f, OpalTheme.FONT_ROW + 2f, OpalTheme.TEXT_MUTED);

            float textX = x + 18f;
            float textY = top + h / 2f + 3f;
            String q = searchQuery.toString();
            if (q.isEmpty()) {
                OpalDraw.text("Search modules...", textX, textY, OpalTheme.FONT_ROW, OpalTheme.TEXT_MUTED, false);
            } else {
                OpalDraw.text(q, textX, textY, OpalTheme.FONT_ROW, OpalTheme.TEXT, false);
                float caretX = textX + OpalDraw.textWidth(q, OpalTheme.FONT_ROW, false) + 1f;
                float caretAlpha = (float) (0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 220.0));
                int caretArgb = ((int) (caretAlpha * 255f) << 24) | 0xFFFFFF;
                OpalDraw.text("|", caretX, textY, OpalTheme.FONT_ROW, caretArgb, false);
            }

            int accent = OpalTheme.accent(0);
            OpalDraw.drawRect(x + r, top + h - 1.3f, w - r * 2f, 1.3f, OpalDraw.opacity(accent, 0.9f));
        });
    }

    @Override
    public boolean mouseClicked(Click click, boolean bl) {
        categoryPanels.forEach(panel -> panel.mouseClicked(click.x(), click.y(), click.button()));
        return true;
    }

    @Override
    public boolean mouseReleased(Click click) {
        categoryPanels.forEach(panel -> panel.mouseReleased(click.x(), click.y(), click.button()));
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        categoryPanels.forEach(panel -> panel.mouseScrolled(mouseX, mouseY, verticalAmount));
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();
        if (key == GLFW.GLFW_KEY_F && isControlDown()) {
            searchActive = !searchActive;
            if (!searchActive) {
                searchQuery.setLength(0);
            }
            return true;
        }
        if (searchActive) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                searchActive = false;
                searchQuery.setLength(0);
                return true;
            }
            if (key == GLFW.GLFW_KEY_BACKSPACE) {
                if (searchQuery.length() > 0) {
                    searchQuery.setLength(searchQuery.length() - 1);
                }
                return true;
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }
        categoryPanels.forEach(panel -> panel.keyPressed(key));
        return super.keyPressed(input);
    }

    private static boolean isControlDown() {
        long handle = mc.getWindow().getHandle();
        return GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_LEFT_CONTROL) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_RIGHT_CONTROL) == GLFW.GLFW_PRESS;
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (searchActive) {
            int cp = input.codepoint();
            if (cp >= 32 && cp != 127) {
                searchQuery.appendCodePoint(cp);
            }
            return true;
        }
        categoryPanels.forEach(panel -> panel.charTyped(input.codepoint()));
        return true;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void close() {
        if (closing) {
            return;
        }
        closing = true;
        openAnimation.animate(0f);
    }
}
