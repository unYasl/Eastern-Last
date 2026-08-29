package com.eastern.ui.nitrogui;

import com.eastern.module.Category;
import com.eastern.module.impl.render.ClickGui;
import com.eastern.util.IMinecraft;
import com.eastern.util.animation.anime.Animation;
import com.eastern.util.animation.anime.Easings;
import com.eastern.util.render.NitroTheme;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Image;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.Shader;
import io.github.humbleui.types.Point;
import io.github.humbleui.types.Rect;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

// Nitro GUI 主屏，Skia 全画：背景毛玻璃、整体入场动画、右下角随机动漫图
public class NitroClickGuiScreen extends Screen implements IMinecraft {


    private static final String[][] IMAGES = {
            {"alice1.png", "239", "340"},
            {"alice2.png", "220", "340"},
            {"alice3.png", "227", "340"},
    };


    private static final int ISLAND_GLASS_BG = 0x50090909;

    private static final int TINT_ALPHA = 46;

    private final Animation openAnim = new Animation(Easings.LINEAR, 300);
    private final Animation animeImageAni = new Animation(Easings.CIRC_OUT, 360);
    private final List<NitroPanel> components = new ArrayList<>();
    private final Random random = new Random();

    private Image animeImage;
    private float animeImageW, animeImageH;
    private boolean closing = false;

    public NitroClickGuiScreen() {
        super(Text.of("ClickGui"));
        for (Category category : Category.values()) {
            components.add(new NitroPanel(category));
        }
        openAnim.setValue(0f);
        animeImageAni.setValue(0f);


        int index = 1 + random.nextInt(4);
        String[] img = IMAGES[index <= 2 ? index - 1 : 2];
        animeImage = NitroGuiUtil.image("clickgui/" + img[0]);
        animeImageW = Float.parseFloat(img[1]);
        animeImageH = Float.parseFloat(img[2]);
    }

    @Override
    protected void init() {

        openAnim.animate(1f);
        animeImageAni.animate(1f);
        closing = false;

        layoutPanels();

        ClickGui clickGui = (ClickGui) instance.getModuleManager().getModule(ClickGui.class);
        if (clickGui != null) clickGui.setEnabled(true);
        SkiaRenderer.updateSize(mc.getWindow().getFramebufferWidth(), mc.getWindow().getFramebufferHeight());
    }


    private void layoutPanels() {
        float spacing = 20;
        float screenW = mc.getWindow().getScaledWidth();
        float offsetX = 0f;
        float rowY = spacing + 10;
        float rowHeight = 0f;

        for (NitroPanel component : components) {

            if (offsetX > 0 && spacing + offsetX + component.getWidth() > screenW) {
                offsetX = 0;
                rowY += rowHeight + spacing;
                rowHeight = 0;
            }

            if (!component.isDragged()) {
                component.setX(spacing + offsetX);
                component.setBaseY(rowY);
                component.setY(rowY);
            }

            offsetX += component.getWidth() + spacing;
            rowHeight = Math.max(rowHeight, estimatePanelHeight(component));
        }
    }


    private static float estimatePanelHeight(NitroPanel panel) {
        return Math.min(28f + panel.getModuleCount() * 20f, 260f);
    }

    @Override
    public void removed() {
        ClickGui clickGui = (ClickGui) instance.getModuleManager().getModule(ClickGui.class);
        if (clickGui != null) clickGui.setEnabled(false);

        instance.getConfigManager().saveAll();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {

        if (closing && !openAnim.isRunning() && openAnim.getValue() <= 0.001f) {
            super.close();
        }
    }


    public void renderSkia(Canvas canvas) {
        float output = openAnim.getValue();
        if (output <= 0.001f && closing) return;

        float scale = (float) mc.getWindow().getScaleFactor();
        float sw = (float) mc.getWindow().getScaledWidth();
        float sh = (float) mc.getWindow().getScaledHeight();
        float mx = (float) (mc.mouse.getX() / scale);
        float my = (float) (mc.mouse.getY() / scale);



        ClickGui clickGui = (ClickGui) instance.getModuleManager().getModule(ClickGui.class);
        if (clickGui != null && clickGui.isBlurEnabled()) {
            drawBlurBackground(canvas, clickGui.getBlurRadius());
        } else {
            com.eastern.util.skia.BlurUtil.drawBlurredBackbuffer(canvas,
                    mc.getWindow().getFramebufferWidth(), mc.getWindow().getFramebufferHeight(), 4f, 1f);
        }

        canvas.resetMatrix();
        canvas.scale(scale, scale);


        canvas.saveLayer(Rect.makeXYWH(0, 0, sw, sh), alphaPaint(output));



        SkiaRenderer.drawRect(canvas, 0f, 0f, sw, sh, ISLAND_GLASS_BG);
        Color top = new Color(NitroTheme.getClientColor(1));
        Color tint = new Color(top.getRed(), top.getGreen(), top.getBlue(), TINT_ALPHA);
        try (Paint paint = new Paint()) {
            paint.setAntiAlias(true);
            try (Shader shader = Shader.makeLinearGradient(
                    new Point(0, 0), new Point(0, sh * 0.6f),
                    new int[]{tint.getRGB(), 0x00000000},
                    new float[]{0f, 1f})) {
                paint.setShader(shader);
                canvas.drawRect(Rect.makeXYWH(0, 0, sw, sh * 0.6f), paint);
            }
        }


        if (animeImage != null && !animeImage.isClosed()) {
            float imgX = sw - animeImageW * animeImageAni.getValue();
            float imgY = sh - animeImageH;
            try (Paint paint = new Paint()) {
                paint.setAntiAlias(true);
                paint.setAlphaf(output);
                canvas.drawImageRect(animeImage,
                        Rect.makeXYWH(imgX, imgY, animeImageW, animeImageH), paint);
            }
        }


        for (NitroPanel component : components) {
            if (!closing && openAnim.isRunning() && !component.isDragged()) {
                component.setY(component.getBaseY() + output * 8);
            }
            component.drawScreen(canvas, mx, my, 0f);
        }

        canvas.restore();
    }

    private static Paint alphaPaint(float alpha) {
        Paint paint = new Paint();
        paint.setAlphaf(alpha);
        return paint;
    }


    private void drawBlurBackground(Canvas canvas, int radius) {
        io.github.humbleui.skija.Surface surface = SkiaRenderer.getSurface();
        if (surface == null) return;

        float normalized = Math.min(1f, Math.max(0f, (radius - 1f) / 129f));
        float sigma = (0.9f + (float) (Math.pow(normalized, 1.28f) * 14f)) * 1.6f;

        com.eastern.util.skia.BlurUtil.drawBlurredBackbuffer(canvas,
                surface.getWidth(), surface.getHeight(), sigma, 1f);
    }

    @Override
    public boolean mouseClicked(Click click, boolean bl) {
        for (NitroPanel component : components) {
            component.mouseClicked((float) click.x(), (float) click.y(), click.button());
        }
        return super.mouseClicked(click, bl);
    }

    @Override
    public boolean mouseReleased(Click click) {
        for (NitroPanel component : components) {
            component.mouseReleased((float) click.x(), (float) click.y(), click.button());
        }
        return super.mouseReleased(click);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_ESCAPE) {

            close();
            return true;
        }
        for (NitroPanel component : components) {
            component.keyPressed(input.key(), 0, input.modifiers());
        }
        return true;
    }

    @Override
    public boolean charTyped(CharInput input) {
        int codepoint = input.codepoint();
        if (codepoint == 0 || !input.isValidChar()) return super.charTyped(input);
        char c = (char) codepoint;
        for (NitroPanel component : components) {
            component.keyTyped(c, codepoint);
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        for (NitroPanel component : components) {
            component.mouseScrolled((float) mouseX, (float) mouseY,
                    (int) horizontalAmount, (int) verticalAmount);
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public void close() {
        if (!closing) {
            closing = true;
            openAnim.animate(0f);
            animeImageAni.animate(0f);
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {}
}
