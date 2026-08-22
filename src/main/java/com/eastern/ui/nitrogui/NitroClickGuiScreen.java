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

/**
 * Nitro ui/clickgui/dropdown/NewClickGui.java 1:1。
 * <p>
 * - 打开动画 300ms LINEAR（alpha），关闭同曲线回落，ESC 触发
 * - 全屏渐变背景：applyOpacity(darker(getClientColor(1)), .5f) → Theme.BG_COLOR(0,0,0,120)
 * - 右下角随机 ZZZ 动漫图（1/2/3.png，EASE_OUT_CIRC 360ms 从右缘滑入，alpha 同 openAnim）
 * - 面板入场：打开动画期间 y = 30 + output×8（Nitro 逐帧下落）；拖拽过的面板不参与自动布局
 * - 事件全转发 PanelComponent（Nitro 全部 return true 语义：不冒泡 vanilla）
 */
public class NitroClickGuiScreen extends Screen implements IMinecraft {

    /**
     * 右下角随机装饰图（Nitro ImageComponent 机制，ZZZ1/ZZZ2/ZZZ3 三选一随机）。
     * 已替换为 Alice 系列（原图 1257×1790 / 1242×1920 / 960×1438，
     * 按高 340px 基准等比缩放，与 Nitro 原版装饰图量级一致）。
     */
    private static final String[][] IMAGES = {
            {"alice1.png", "239", "340"},
            {"alice2.png", "220", "340"},
            {"alice3.png", "227", "340"},
    };

    /** 全屏玻璃基底（比面板淡一档，面板 0x80090909 叠加后形成层次） */
    private static final int ISLAND_GLASS_BG = 0x50090909;
    /** 顶部主题色 tint 强度（保留 Nitro 主题基因，灵动岛玻璃灰为主） */
    private static final int TINT_ALPHA = 46;   // ~18%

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

        // Nitro init()：MathUtil.getRandomNumberUsingNextInt(1, 4) → 1:ZZZ1 2:ZZZ2 3,4:ZZZ3
        int index = 1 + random.nextInt(4);
        String[] img = IMAGES[index <= 2 ? index - 1 : 2];
        animeImage = NitroGuiUtil.image("clickgui/" + img[0]);
        animeImageW = Float.parseFloat(img[1]);
        animeImageH = Float.parseFloat(img[2]);
    }

    @Override
    protected void init() {
        // Nitro init()：openAnim.setState(true) + 面板初始布局
        openAnim.animate(1f);
        animeImageAni.animate(1f);
        closing = false;

        layoutPanels();

        ClickGui clickGui = (ClickGui) instance.getModuleManager().getModule(ClickGui.class);
        if (clickGui != null) clickGui.setEnabled(true);
        SkiaRenderer.updateSize(mc.getWindow().getFramebufferWidth(), mc.getWindow().getFramebufferHeight());
    }

    /**
     * Nitro 原版单行布局（5 分类 × 145 + 4 × 20 = 805px）。Eastern 7 分类在小 GUI scale 下
     * 单行放不下 → 按屏幕宽度自动换行，行距取该行面板的估算最大高度（Nitro maxHeight 260 封顶）。
     */
    private void layoutPanels() {
        float spacing = 20;
        float screenW = mc.getWindow().getScaledWidth();
        float offsetX = 0f;
        float rowY = spacing + 10;
        float rowHeight = 0f;

        for (NitroPanel component : components) {
            // 下一面板右缘超出屏幕 → 换行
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

    /** 面板高度估算：TOP_BAR_HEIGHT(28) + 模块数 × 20，封顶 Nitro maxHeight 260 */
    private static float estimatePanelHeight(NitroPanel panel) {
        return Math.min(28f + panel.getModuleCount() * 20f, 260f);
    }

    @Override
    public void removed() {
        ClickGui clickGui = (ClickGui) instance.getModuleManager().getModule(ClickGui.class);
        if (clickGui != null) clickGui.setEnabled(false);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        // Nitro：openAnim.isEnded() → mc.setScreen(null)（关闭动画结束后才真正退屏）
        if (closing && !openAnim.isRunning() && openAnim.getValue() <= 0.001f) {
            super.close();
        }
    }

    /** Nitro NewClickGui.render() 1:1 */
    public void renderSkia(Canvas canvas) {
        float output = openAnim.getValue();
        if (output <= 0.001f && closing) return;

        float scale = (float) mc.getWindow().getScaleFactor();
        float sw = (float) mc.getWindow().getScaledWidth();
        float sh = (float) mc.getWindow().getScaledHeight();
        float mx = (float) (mc.mouse.getX() / scale);
        float my = (float) (mc.mouse.getY() / scale);

        // blur 背景基底（灵动岛质感核心 = backdrop blur；物理像素，ClickGuiScreen 同款顺序：先 blur 再矩阵变换）
        // Blur 关闭时仍画低强度兜底——Skia 直写 framebuffer 模式下无 blur 会退化为黑屏
        ClickGui clickGui = (ClickGui) instance.getModuleManager().getModule(ClickGui.class);
        if (clickGui != null && clickGui.isBlurEnabled()) {
            drawBlurBackground(canvas, clickGui.getBlurRadius());
        } else {
            com.eastern.util.skia.BlurUtil.drawBlurredBackbuffer(canvas,
                    mc.getWindow().getFramebufferWidth(), mc.getWindow().getFramebufferHeight(), 4f, 1f);
        }

        canvas.resetMatrix();
        canvas.scale(scale, scale);

        // Nitro skiaContext.pushAlpha(output)：全场景透明度层
        canvas.saveLayer(Rect.makeXYWH(0, 0, sw, sh), alphaPaint(output));

        // 灵动岛质感背景（NitroDynamicIsland renderIslandBackground 配方）：
        // backdrop blur（上面已画）+ 全屏 0x80090909 深灰半透明玻璃 + 顶部极淡主题色 tint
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

        // 右下角 ZZZ 动漫图（x = sw - imgW × animeImageAni，alpha = output）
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

        // 面板（打开动画期间逐帧下落 output×8；Nitro !openAnim.finished(true) 语义，基准=所在行 baseY）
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

    /** blur 强度映射 sigma（半径 1-130 → 0.9-14.9）×1.6 玻璃增强 + 全屏 backbuffer 模糊（灵动岛质感基底） */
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
            // Nitro：saveConfig() + openAnim.setState(false) + animeImageAni.setState(false)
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
