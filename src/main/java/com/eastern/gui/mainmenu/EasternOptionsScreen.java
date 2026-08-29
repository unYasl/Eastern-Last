package com.eastern.gui.mainmenu;

import com.eastern.ui.staraingui.StarainIcon;
import com.eastern.util.ColorUtils;
import com.eastern.util.MathUtil;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Font;
import io.github.humbleui.types.Rect;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.option.AccessibilityOptionsScreen;
import net.minecraft.client.gui.screen.option.ChatOptionsScreen;
import net.minecraft.client.gui.screen.option.ControlsOptionsScreen;
import net.minecraft.client.gui.screen.option.CreditsAndAttributionScreen;
import net.minecraft.client.gui.screen.option.LanguageOptionsScreen;
import net.minecraft.client.gui.screen.option.OnlineOptionsScreen;
import net.minecraft.client.gui.screen.option.SkinOptionsScreen;
import net.minecraft.client.gui.screen.option.SoundOptionsScreen;
import net.minecraft.client.gui.screen.option.VideoOptionsScreen;
import net.minecraft.client.gui.screen.pack.PackScreen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import static com.eastern.util.UiMathUtil.easeOutCubic;

// 设置主界面：Starain 视觉（与主菜单同源），分类卡片网格 → 打开原版子设置界面
// 子界面以本屏为 parent，原版 Done/ESC 会返回这里
public class EasternOptionsScreen extends Screen {

    private final MenuBackground background = MenuBackground.shared();

    private record Category(String label, String icon, Supplier<Screen> screen) {
    }

    private final List<Category> categories = new ArrayList<>();
    private final List<Float> cardHover = new ArrayList<>();

    private long openTime;
    private long lastFrameTime;
    private float enterAnim = 0f;

    private float backBtnHover = 0f;

    private final List<Hit> hits = new ArrayList<>();
    private Rect backRect;

    private record Hit(Rect rect, int id, int index) {
    }

    private static final int HIT_BACK = 1, HIT_CATEGORY = 2;

    public EasternOptionsScreen() {
        super(Text.of("Eastern Settings"));
    }

    @Override
    protected void init() {
        background.init();
        openTime = System.currentTimeMillis();
        lastFrameTime = openTime;

        MinecraftClient client = MinecraftClient.getInstance();
        categories.clear();
        categories.add(new Category("Video", StarainIcon.VIDEO_SETTINGS,
                () -> new VideoOptionsScreen(this, client, client.options)));
        categories.add(new Category("Controls", StarainIcon.KEYBOARD,
                () -> new ControlsOptionsScreen(this, client.options)));
        categories.add(new Category("Sound", StarainIcon.VOLUME_UP,
                () -> new SoundOptionsScreen(this, client.options)));
        categories.add(new Category("Skin", StarainIcon.STYLE,
                () -> new SkinOptionsScreen(this, client.options)));
        categories.add(new Category("Language", StarainIcon.LANGUAGE,
                () -> new LanguageOptionsScreen(this, client.options, client.getLanguageManager())));
        categories.add(new Category("Chat", StarainIcon.CHAT,
                () -> new ChatOptionsScreen(this, client.options)));
        categories.add(new Category("Online", StarainIcon.PUBLIC,
                () -> new OnlineOptionsScreen(this, client.options)));
        categories.add(new Category("Accessibility", StarainIcon.ACCESSIBILITY,
                () -> new AccessibilityOptionsScreen(this, client.options)));
        categories.add(new Category("Resource Packs", StarainIcon.FOLDER,
                () -> new PackScreen(client.getResourcePackManager(),
                        manager -> client.reloadResources(),
                        client.getResourcePackDir(),
                        Text.of("Select Packs"))));
        categories.add(new Category("Credits", StarainIcon.AUTO_AWESOME,
                () -> new CreditsAndAttributionScreen(this)));

        cardHover.clear();
        for (int i = 0; i < categories.size(); i++) cardHover.add(0f);
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
    }

    public void renderSkia(Canvas canvas) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getWindow() == null) return;

        float w = client.getWindow().getFramebufferWidth();
        float h = client.getWindow().getFramebufferHeight();
        double mx = client.mouse.getX();
        double my = client.mouse.getY();

        long now = System.currentTimeMillis();
        float dt = Math.min((now - lastFrameTime) / 1000f, 0.1f);
        lastFrameTime = now;

        float anim = Math.min(1f, (now - openTime) / 260f);
        float ease = easeOutCubic(anim);
        float alpha = ease;
        enterAnim = anim;

        background.draw(canvas, w, h, mx, my, alpha);

        float ui = Math.max(0.65f, Math.min(1.8f, h / 1080f));
        float pw = Math.min(760f * ui, w - 64f * ui);
        float ph = Math.min(520f * ui, h - 64f * ui);
        float px = (w - pw) / 2f;
        float py = (h - ph) / 2f;

        hits.clear();

        // 入场缩放
        float panelScale = 1f + 0.05f * (1f - ease);
        canvas.save();
        canvas.translate(w / 2f, h / 2f);
        canvas.scale(panelScale, panelScale);
        canvas.translate(-w / 2f, -h / 2f);

        MenuUi.drawPanel(canvas, background, px, py, pw, ph, 16f);

        // ===== 头部 =====
        float pad = 18f * ui;
        float headerH = 56f * ui;
        float iconBtnSize = 36f * ui;
        backRect = Rect.makeXYWH(px + pad, py + (headerH - iconBtnSize) / 2f, iconBtnSize, iconBtnSize);
        backBtnHover = MathUtil.lerp(dt * 12f, backBtnHover,
                MenuUi.hit(backRect, mx, my) ? 1f : 0f);
        MenuUi.drawIconButton(canvas, background, backRect.getLeft(), backRect.getTop(), iconBtnSize,
                backBtnHover, StarainIcon.ARROW_BACK, alpha);
        hits.add(new Hit(backRect, HIT_BACK, 0));

        Font titleFont = MenuUi.medium(20f);
        if (titleFont != null) {
            float cap = titleFont.getMetrics().getCapHeight();
            SkiaRenderer.drawString(canvas, "Settings",
                    backRect.getRight() + 16f * ui, py + headerH / 2f + cap / 2f,
                    titleFont, ColorUtils.applyAlpha(MenuUi.TEXT_PRIMARY, alpha));
        }

        // ===== 分类卡片网格（2 列 × 5 行）=====
        float gridTop = py + headerH + 8f * ui;
        float gridBottom = py + ph - 20f * ui;
        float gridX = px + pad;
        float gridW = pw - pad * 2f;
        drawCategories(canvas, gridX, gridTop, gridW, gridBottom - gridTop, mx, my, ui, alpha, dt);

        canvas.restore();
    }

    private void drawCategories(Canvas canvas, float x, float top, float w, float h,
                                double mx, double my, float ui, float alpha, float dt) {
        int cols = 2;
        int rows = (categories.size() + cols - 1) / cols;
        float gap = 10f * ui;
        float cardW = (w - gap * (cols - 1)) / cols;
        float cardH = Math.min(74f * ui, (h - gap * (rows - 1)) / rows);

        for (int i = 0; i < categories.size(); i++) {
            Category cat = categories.get(i);
            int col = i % cols;
            int row = i / cols;
            float cx = x + col * (cardW + gap);
            float cy = top + row * (cardH + gap);

            // 入场 stagger
            float stagger = Math.max(0f, Math.min(1f, (enterAnim - 0.05f - i * 0.03f) / 0.35f));
            float sEase = easeOutCubic(stagger);
            float yOff = (1f - sEase) * 18f * ui;
            float cAlpha = alpha * sEase;

            Rect rect = Rect.makeXYWH(cx, cy + yOff, cardW, cardH);
            boolean hover = MenuUi.hit(rect, mx, my) && alpha > 0.9f;
            float hp = cardHover.get(i);
            hp = MathUtil.lerp(dt * 15f, hp, hover ? 1f : 0f);
            cardHover.set(i, hp);

            MenuUi.drawButton(canvas, background, cx, cy + yOff, cardW, cardH,
                    hp, false, false, cat.icon(), cat.label(), cAlpha);

            hits.add(new Hit(rect, HIT_CATEGORY, i));
        }
    }

    @Override
    public boolean mouseClicked(Click click, boolean bl) {
        // 入场动画期间不响应点击
        if (enterAnim < 0.95f) return super.mouseClicked(click, bl);

        double scale = MinecraftClient.getInstance().getWindow().getScaleFactor();
        double mx = click.x() * scale, my = click.y() * scale;

        if (click.button() == 0) {
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit hit = hits.get(i);
                if (!MenuUi.hit(hit.rect(), mx, my)) continue;

                if (hit.id() == HIT_BACK) {
                    backToMenu();
                    return true;
                }
                if (hit.id() == HIT_CATEGORY) {
                    openCategory(hit.index());
                    return true;
                }
            }
        }
        return super.mouseClicked(click, bl);
    }

    private void openCategory(int index) {
        if (index < 0 || index >= categories.size()) return;
        MinecraftClient client = MinecraftClient.getInstance();
        try {
            Screen screen = categories.get(index).screen().get();
            client.setScreen(screen);
        } catch (Exception e) {
            com.eastern.Eastern.logger.error("[OptionsScreen] failed to open category {}", index, e);
        }
    }

    private void backToMenu() {
        MinecraftClient.getInstance().setScreen(new MainMenu());
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
            backToMenu();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void removed() {
        // 共享背景不在此释放（由 MainMenu 统一 release）
        super.removed();
    }
}
