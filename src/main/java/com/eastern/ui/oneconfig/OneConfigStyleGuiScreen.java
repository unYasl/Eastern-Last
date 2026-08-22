package com.eastern.ui.oneconfig;

import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.module.impl.hud.HUDModule;
import com.eastern.module.impl.render.ClickGui;
import com.eastern.module.value.Value;
import com.eastern.module.value.impl.*;
import com.eastern.config.impl.ModuleConfig;
import com.eastern.ui.hud.HUDDesignerScreen;
import com.eastern.util.IMinecraft;
import com.eastern.util.animation.anime.Animation;
import com.eastern.util.animation.anime.Easings;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.skia.BlurUtil;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.ClipMode;
import io.github.humbleui.skija.FilterTileMode;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.ImageFilter;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.Shader;
import io.github.humbleui.skija.Surface;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.awt.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * OneConfig 风格 ClickGUI —— 按 Southside 客户端内嵌的 OneConfig 真实源码像素级移植。
 * <p>
 * 规格来源（Southside-sell-source-main / cc.polyfrost.oneconfig，逐行核对）：
 * - OneConfigGui.draw：窗口 1280x800；侧栏 244 圆角20 GRAY_800_95 裁剪到 224 宽；内容面板 GRAY_800；
 *   分隔线 GRAY_700 at y=72 / x=224；Logo 40x40 at (27,18) + 15px Bold 标题 at (67,40)；
 *   搜索框 248x40 at (1020,16)；返回/前进 40x40 图标 20x20 at (250/290,26)；
 *   面包屑 24px SemiBold at (336,38) caret 24x24 at 标题x-28；内容裁剪 (224,72,1056,728)；
 *   页面切换 EaseOutExpo：旧页右出 (0→1904)、新页左入 (-1904→0)
 * - SideBar：Credits y=80；"MOD CONFIG" 基线142；分类按钮 y=152 起步进36（192x36 图标18 pad16 间距8 字号14）；
 *   "PERSONALIZATION" 基线466；Preferences 476；Configs 512；Edit HUD 704；Close 748；
 *   选中条 primary600 圆角12 EaseOutExpo 300ms 滑动
 * - ModsPage（Southside 无分类 chips）：卡片 4 列 x+16 起步进260，行步进135，y+16 起
 * - ModCard：244x119 上段87 GRAY_500→GRAY_400(hover) 圆角(12,12,0,0)；下段32 开关色圆角(0,0,12,12)；
 *   分隔线 2px GRAY_300 at y+86；模块名 Minecraft-Bold 16px 白居中 y+44；下段名 14px Medium at (12,103)
 * - ModConfigPage/OptionSubcategory：选项 x=内容+30；面板 (内容+14, 1024宽) GRAY_900 圆角20；
 *   面板高 16+Σ(32+16)；双列 size1 成对列2=x+512
 * - ConfigSwitch：胶囊 42x24 at (x,y+4) 圆角12，thumb 18 白 at x+3+p*18，EaseInOutQuad 150ms
 * - ConfigSlider：轨道 512x4 GRAY_300 at (x+352,y+13)，填充高6 primary500，thumb 24 白，
 *   NumberInputField 68x32 GRAY_850+1px GRAY_700 边 + 12x28 stepper(ChevronUp/Down)
 * - ConfigDropdown：640x32 圆角12 SECONDARY/展开 PRIMARY，选中文字 at (x+364,y+16)；
 *   atom 24x24 圆角8 primary600→primary500 at (x+964,y+4)；展开 GRAY_700 圆角12 + 1px (204,204,204,77)
 * - ConfigKeyBind：256x32 圆角10 SECONDARY，KEYSTROKE 图标16 at x+12，文字12px 居中，at (x+224,y)
 * - TextInputField：GRAY_850 背景 + 1px GRAY_700 边（focus primary600）圆角12，
 *   图标 20 at (x+10,yc-10)，文字 12px at (x+36,yc)
 * - Page 滚动：EaseOutQuad 150ms，滚动条 4px at 内容x+1048，GRAY_400_60
 * - getScaleFactor：min(w/1920,h/1080)，<1 则 min(1,w/1280,h/800)，向下取整 0.05 步进
 */
public class OneConfigStyleGuiScreen extends Screen implements IMinecraft {

    /* ===== OneConfig Colors.java 原始值（Southside 内嵌版） ===== */
    private static final int GRAY_900 = 0x99232D32;      // PolyGlass 设置面板：60% 悬浮玻璃（v1 chip 同 RGB，透出模糊背景）
    private static final int GRAY_850 = 0xFF151719;      // (21,23,25) 输入框背景
    private static final int GRAY_800 = 0xC411171C;      // PolyGlass 内容面板：77% 深蓝灰（透出模糊背景）
    private static final int GRAY_800_95 = 0xB3151C22;   // PolyGlass 侧栏：70%（比内容面板略薄）
    private static final int GRAY_700 = 0xFF222326;      // (34,35,38) 分隔线/弹层/输入框边
    private static final int GRAY_600 = 0xFF2A2C30;      // (42,44,48)
    private static final int GRAY_500 = 0xFF313338;      // (49,51,56) 按钮 normal
    private static final int GRAY_400 = 0xFF373B45;      // (55,59,69) 按钮 hover
    private static final int GRAY_400_80 = 0xCC373B45;   // 按钮 pressed
    private static final int GRAY_400_60 = 0x99373B45;   // 滚动条 normal
    private static final int GRAY_300 = 0xFF494F5C;      // (73,79,92) 卡片分隔/滑轨
    /* ===== 主题 Accent（v1 ThemeConfig 模式：由 ClickGui 模块 Theme Color 派生色阶） ===== */
    private int primary700 = 0xFF1247B2, primary700_80 = 0xCC1247B2;
    private int primary600 = 0xFF1452CC, primary500 = 0xFF1967FF;

    /** 每帧从 ClickGui 单色主题派生 PRIMARY 色阶：HSB 亮度递减三档（500/600=×0.85/700=×0.68，v1 思路） */
    private void updateTheme() {
        ClickGui cg = (ClickGui) instance.getModuleManager().getModule(ClickGui.class);
        int rgb = cg != null ? cg.getThemeColor() : 0xFF1967FF;
        float[] hsb = Color.RGBtoHSB((rgb >>> 16) & 0xFF, (rgb >>> 8) & 0xFF, rgb & 0xFF, null);
        primary500 = Color.HSBtoRGB(hsb[0], hsb[1], hsb[2]);
        primary600 = Color.HSBtoRGB(hsb[0], hsb[1], hsb[2] * 0.85f);
        primary700 = Color.HSBtoRGB(hsb[0], hsb[1], hsb[2] * 0.68f);
        primary700_80 = (primary700 & 0x00FFFFFF) | 0xCC000000;
    }

    private static final int WHITE_50 = 0x80FFFFFF;
    private static final int WHITE_60 = 0x99FFFFFF;
    private static final int WHITE_80 = 0xCCFFFFFF;
    private static final int WHITE_90 = 0xE5FFFFFF;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int ERROR_600_80 = 0xCCD92020;

    /* ===== 布局常量（OneConfigGui.java 原始值） ===== */
    private static final float WIN_W = 1280f, WIN_H = 800f;
    private static final float SIDEBAR_W = 244f, SPLIT_X = 224f, HEADER_H = 72f;
    private static final float CONTENT_W = 1056f, CONTENT_H = 728f;
    private static final float NAV_BTN_W = 192f, NAV_BTN_H = 36f;
    private static final float CARD_W = 244f, CARD_TOP_H = 87f, CARD_H = 119f;
    private static final float CARD_STEP_X = 260f, CARD_STEP_Y = 135f;
    private static final float OPT_X_OFF = 30f;      // 选项文字 x（相对内容区）
    private static final float PANEL_X_OFF = 14f;    // 面板 x（相对内容区）
    private static final float PANEL_W = 1024f;
    private static final float CTRL_X = 352f;        // 全宽控件区偏移（相对选项 x）
    private static final float SLIDER_W = 512f, DROPDOWN_W = 640f;

    /* ===== 侧栏 Y 布局（SideBar.java calcAndIncrementLn 逐行推导） ===== */
    private static final float SB_CREDITS_Y = 80f;
    private static final float SB_TITLE1_BASE = 142f;   // "MOD CONFIG" 文字中心
    private static final float SB_CAT_Y0 = 152f;        // 分类按钮起始（步进 36）
    private static final float SB_TITLE2_BASE = 456f;   // "PERSONALIZATION" 文字中心
    private static final float SB_PREFS_Y = 466f;
    private static final float SB_CONFIGS_Y = 502f;
    private static final float SB_MUSIC_Y = 538f;
    private static final float SB_HUD_Y = 704f;
    private static final float SB_CLOSE_Y = 748f;

    /* ===== 运行状态 ===== */
    private final Animation openAnimation = new Animation(Easings.EXPO_OUT, 500);
    private final Animation pageAnimation = new Animation(Easings.EXPO_OUT, 300);
    private boolean closing = false;
    private Module prevModule;      // 切换动画中的旧页面
    private NavPage prevNavPage = NavPage.NONE;  // 旧页面的导航状态
    private boolean pageAnimBack;   // 后退方向（新页从右入）

    /** 上次退出前停留的分类（static 跨界面实例保持，重开 GUI 直接回到该分类） */
    private static int selectedCat = 0;    // Category.values() 索引

    /** 侧栏导航页（互斥）：NONE=分类列表，其余为 base 页。static 持久：重开回到上次页面 */
    private enum NavPage { NONE, PREFS, CREDITS, CONFIGS, MUSIC }
    private static NavPage navPage = NavPage.NONE;
    private Module openModule;      // null = 分类列表页
    private String searchQuery = "";
    private boolean searchFocused = false;

    /* 滚动（Southside Page.java：scroll ≤ 0，EaseOutQuad 150ms） */
    private final Animation gridScrollAnim = new Animation(Easings.QUAD_OUT, 150);
    private final Animation settingsScrollAnim = new Animation(Easings.QUAD_OUT, 150);
    private float gridScroll, settingsScroll;
    private float modsContentH = 0f, settingsContentH = 0f;

    /* 侧栏选中条（SideBar.moveAnimation: EaseOutExpo 300ms，从旧按钮 y 滑到新按钮 y） */
    private final Animation sidebarMove = new Animation(Easings.EXPO_OUT, 300);
    private float sidebarCurY = SB_CAT_Y0 + selectedCat * 36f;  // 初始即持久化分类位置

    /* Switch thumb（ConfigSwitch: EaseInOutQuad 150ms） */
    private final Map<Object, Animation> switchAnims = new HashMap<>();

    private NumberValue dragNumber;
    private ColorValue dragColor;
    private int dragColorChannel;
    private boolean dragSV;
    private ModeValue openDropdown;
    private String dropdownQuery = "";   // 展开下拉时的搜索过滤（ConfigDropdown.textInputField）
    private float dropdownScroll;
    private ColorValue openColor;
    private StringValue focusText;
    private Module bindModule;
    /* OneConfigConfig.favoriteMods：收藏的模块名（卡片心形按钮 + 列表置顶排序） */
    private final java.util.Set<String> favoriteMods = new java.util.HashSet<>();

    /* Configs 页：新建配置名输入 + profiles 目录（Eastern/configs/*.json，ModuleConfig 格式） */
    private String configsInput = "";
    private boolean configsInputFocus = false;
    private static java.io.File profilesDir() {
        return new java.io.File(com.eastern.Eastern.name, "configs");
    }
    private static List<String> listProfiles() {
        List<String> names = new ArrayList<>();
        java.io.File[] files = profilesDir().listFiles((dir, n) -> n.toLowerCase(Locale.ROOT).endsWith(".json"));
        if (files != null) {
            for (java.io.File f : files) {
                String n = f.getName();
                names.add(n.substring(0, n.length() - 5));
            }
        }
        names.sort(String::compareToIgnoreCase);
        return names;
    }
    private void saveProfileFromInput() {
        String name = configsInput.trim().replaceAll("[\\\\/:*?\"<>|]", "");
        if (name.isEmpty()) return;
        new ModuleConfig(name).save();
        configsInput = "";
    }
    private void deleteProfile(String name) {
        java.io.File f = new java.io.File(profilesDir(), name.toLowerCase(Locale.ROOT) + ".json");
        if (f.exists() && !f.delete()) {
            com.eastern.Eastern.logger.debug("Failed to delete profile: {}", name);
        }
    }

    /* 命中区（设计坐标系） */
    private final List<HitZone> hits = new ArrayList<>();

    private sealed interface Hit {
        record CatButton(int index) implements Hit {}
        record NavPreferences() implements Hit {}
        record NavCredits() implements Hit {}
        record NavConfigs() implements Hit {}
        record NavMusic() implements Hit {}
        record ConfigInput() implements Hit {}
        record ConfigSave() implements Hit {}
        record ConfigLoad(String name) implements Hit {}
        record ConfigDelete(String name) implements Hit {}
        record EditHud() implements Hit {}
        record Close() implements Hit {}
        record Back() implements Hit {}
        record SearchBox() implements Hit {}
        record Card(Module module) implements Hit {}
        record CardToggle(Module module) implements Hit {}
        record Favorite(Module module) implements Hit {}
        record Keybind(Module module) implements Hit {}
        record Switch(BoolValue value) implements Hit {}
        record ModuleSwitch(Module module) implements Hit {}
        record Slider(NumberValue value) implements Hit {}
        record StepperUp(NumberValue value) implements Hit {}
        record StepperDown(NumberValue value) implements Hit {}
        record Dropdown(ModeValue value) implements Hit {}
        record DropdownItem(ModeValue value, String option) implements Hit {}
        record ColorWell(ColorValue value) implements Hit {}
        record ColorSV(ColorValue value) implements Hit {}
        record ColorSlider(ColorValue value, int channel) implements Hit {}
        record TextField(StringValue value) implements Hit {}
    }

    private record HitZone(Hit hit, float x, float y, float w, float h) {
        boolean contains(double mx, double my) {
            return mx >= x && mx <= x + w && my >= y && my <= y + h;
        }
    }

    public OneConfigStyleGuiScreen() {
        super(Text.of("OneConfig"));
        // Animation 构造后 targetValue=0：页面动画必须初始为完成态(1)，
        // 否则当前页 offset=-1904 整页画在屏幕外（右侧全黑）
        pageAnimation.setValue(1f);

        // navPage 持久：PREFS 页需要 openModule 指向 ClickGui 模块（设置页渲染依赖），
        // 无法恢复则退回分类列表
        if (navPage == NavPage.PREFS) {
            ClickGui cg = (ClickGui) instance.getModuleManager().getModule(ClickGui.class);
            if (cg != null) openModule = cg;
            else navPage = NavPage.NONE;
        }

        // 打开即静止在持久页面的选中条位置（无滑动动画）
        float initY = switch (navPage) {
            case PREFS -> SB_PREFS_Y;
            case CREDITS -> SB_CREDITS_Y;
            case CONFIGS -> SB_CONFIGS_Y;
            case MUSIC -> SB_MUSIC_Y;
            case NONE -> SB_CAT_Y0 + selectedCat * 36f;
        };
        sidebarCurY = initY;
        sidebarMove.setValue(initY);
    }

    /* ===== 生命周期 ===== */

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
        ClickGui clickGui = (ClickGui) instance.getModuleManager().getModule(ClickGui.class);
        if (clickGui != null) clickGui.setEnabled(false);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        if (closing && !openAnimation.isRunning() && openAnimation.getValue() <= 0.01f) {
            super.close();
        }
    }

    @Override
    public void close() {
        if (!closing) {
            closing = true;
            openAnimation.animate(0f);
        }
    }

    @Override
    public boolean shouldPause() { return false; }

    /** 禁用 vanilla 固定 blur/暗化——由 renderSkia 按 ClickGui Blur / Blur Radius 设置真实渲染 */
    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
    }

    /** 真实背景模糊：ClickGui.Blur Radius(1~130) → sigma 0.9~14.9（与 Eastern 风格 ClickGuiScreen 同一映射） */
    private void drawBlurBackground(Canvas canvas, int radius) {
        Surface surface = SkiaRenderer.getSurface();
        if (surface == null) return;

        float normalized = Math.min(1f, Math.max(0f, (radius - 1f) / 129f));
        float sigma = 0.9f + (float) (Math.pow(normalized, 1.28f) * 14f);

        BlurUtil.drawBlurredBackbuffer(canvas, surface.getWidth(), surface.getHeight(), sigma, 1f);
    }

    /**
     * OneConfig NanoVGHelperImpl.drawDropShadow 复刻：
     * boxGradient(r + spread, blur, color→alpha0) 羽化 + NVG_HOLE 挖洞只留外扩环带。
     * skija 用 ImageFilter.makeBlur（sigma ≈ nanovg blur / 2）+ DIFFERENCE clip 等价实现。
     * 强度（ClickGui.Shadow Strength 0~100）映射浓度与扩散：50 = OneConfig 原版规格。
     */
    private static void drawDropShadow(Canvas canvas, float x, float y, float w, float h, float r, int strength) {
        float t = Math.min(1f, Math.max(0f, strength / 100f));
        float blur = 32f * (0.25f + 0.75f * t);           // 8~32：强度推高扩散
        int alpha = (int) (255 * t * 0.7f) & 0xFF;         // 0~178：浓度随强度
        final float spread = 8f;
        try (Paint paint = new Paint()) {
            paint.setColor((alpha << 24) | 0x000000);
            paint.setImageFilter(ImageFilter.makeBlur(blur, blur, FilterTileMode.DECAL));
            canvas.save();
            SkiaRenderer.clipRRect(canvas, x - spread, y - spread,
                    w + 2f * spread, h + 2f * spread, r + spread, ClipMode.DIFFERENCE);
            canvas.drawRRect(RRect.makeXYWH(x - spread, y - spread,
                    w + 2f * spread, h + 2f * spread, r + spread), paint);
            canvas.restore();
        }
    }

    /* ===== 渲染主入口 ===== */

    public void renderSkia(Canvas canvas) {
        float progress = openAnimation.getValue();
        if (progress <= 0.001f && closing) return;

        updateTheme();

        // Skia Surface 直接包裹 framebuffer（物理像素），坐标必须用物理像素，
        // 与 OneConfig 原版 UResolution.getWindowWidth()（Display 物理像素）一致
        float sw = mc.getWindow().getFramebufferWidth();
        float sh = mc.getWindow().getFramebufferHeight();
        float mcScale = (float) mc.getWindow().getScaleFactor();
        double mx = mc.mouse.getX() / mcScale;   // scaled 坐标（toDesignX 内部转物理）
        double my = mc.mouse.getY() / mcScale;

        // 真实背景模糊：消费 ClickGui Blur / Blur Radius（原走 vanilla 固定 blur，设置形同虚设）
        canvas.save();
        canvas.resetMatrix();
        ClickGui blurCfg = (ClickGui) instance.getModuleManager().getModule(ClickGui.class);
        if (blurCfg != null && blurCfg.isBlurEnabled()) {
            drawBlurBackground(canvas, blurCfg.getBlurRadius());
        }
        // 轻微暗化（替代原 vanilla darkening），保证半透明面板下的内容可读性
        SkiaRenderer.drawRect(canvas, 0f, 0f, sw, sh, 0x30000000);
        canvas.restore();

        // OneConfigGui.getScaleFactor：min(w/1920,h/1080)，<1 则 min(1,w/1280,h/800)，0.05 步进
        uiScale = Math.min(sw / 1920f, sh / 1080f);
        if (uiScale < 1f) uiScale = Math.min(Math.min(1f, sw / WIN_W), Math.min(1f, sh / WIN_H));
        uiScale = (float) (Math.floor(uiScale / 0.05f) * 0.05f);

        // 打开动画：scale 0.9→1 + alpha（EaseOutExpo）
        float alpha = Math.min(1f, progress * 10f);
        float winScale = 0.9f + 0.1f * progress;
        float total = uiScale * winScale;

        winX = sw / 2f;
        winY = sh / 2f;

        canvas.save();
        canvas.translate(winX, winY);
        canvas.scale(total, total);
        canvas.translate(-WIN_W / 2f, -WIN_H / 2f);
        if (alpha < 1f) {
            try (Paint alphaPaint = new Paint().setAlphaf(alpha)) {
                canvas.saveLayer(Rect.makeWH(WIN_W, WIN_H), alphaPaint);
            }
        }

        double dmx = toDesignX(mx);
        double dmy = toDesignY(my);
        mouseXDesign = dmx;
        mouseYDesign = dmy;
        boolean lmb = GLFW.glfwGetMouseButton(mc.getWindow().getHandle(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;

        hits.clear();

        // 窗口投影：ClickGui.Shadow 开关 + Shadow Strength（50 = OneConfig drawDropShadow 原版规格）
        if (blurCfg != null && blurCfg.isShadowEnabled()) {
            drawDropShadow(canvas, 0f, 0f, WIN_W, WIN_H, 20f, blurCfg.getShadowStrength());
        }

        // 侧栏面板：裁剪 224 宽画 244（去掉右圆角）；内容面板裁剪 224 起（去掉左圆角）
        // 两块半透明材质必须无缝对接 —— 任何像素重叠都会 alpha 叠加出现深色补丁
        canvas.save();
        canvas.clipRect(Rect.makeXYWH(0, 0, SPLIT_X, WIN_H));
        SkiaRenderer.drawRRect(canvas, 0, 0, SIDEBAR_W, WIN_H, 20f, GRAY_800_95);
        canvas.restore();
        canvas.save();
        canvas.clipRect(Rect.makeXYWH(SPLIT_X, 0, WIN_W - SPLIT_X, WIN_H));
        SkiaRenderer.drawRRect(canvas, SPLIT_X - 20f, 0, CONTENT_W + 20f, WIN_H, 20f, GRAY_800);
        canvas.restore();
        // 分隔线 GRAY_700 1px
        SkiaRenderer.drawRect(canvas, SPLIT_X - 0.5f, 0, 1f, WIN_H, GRAY_700);
        SkiaRenderer.drawRect(canvas, SPLIT_X, HEADER_H - 0.5f, WIN_W - SPLIT_X, 1f, GRAY_700);

        // 客户端 logo + 名称（原 OneConfig logo 位置：icon 40x40 at (27,18) + 15px Bold）
        OneConfigIcon.drawPng(canvas, "icon.png", 27f, 18f, 40f, 40f);
        Font logoF = SkiaFontManager.getInterBold(15f);
        if (logoF != null) drawStringVC(canvas, "EASTERN", 75f, 40f, logoF, WHITE);

        // 搜索框（TextInputField 样式）
        drawSearchBar(canvas, dmx, dmy);

        // 返回/前进
        drawNavArrows(canvas, dmx, dmy);

        // 侧栏
        drawSideBar(canvas, dmx, dmy);

        // 内容区：裁剪 + 页面滑动动画（EaseOutExpo 300ms，progress 224→2128 即 offset 0→1904）
        // 前进：旧页 offset 0→+1904 右滑出，新页 -1904→0 左滑入；后退相反（OneConfigGui.draw）
        canvas.save();
        canvas.clipRect(Rect.makeXYWH(SPLIT_X, HEADER_H, CONTENT_W, CONTENT_H));
        float p = pageAnimation.getValue();
        float out = p * 1904f;
        float in = (1f - p) * 1904f;
        if (p < 1f && prevModule != null) {
            drawPage(canvas, prevModule, pageAnimBack ? -out : out, dmx, dmy, true);
        }
        drawPage(canvas, openModule, pageAnimBack ? in : -in, dmx, dmy, false);
        canvas.restore();

        // 面包屑
        drawBreadcrumb(canvas, dmx, dmy);

        // 弹出层
        drawPopups(canvas, dmx, dmy);

        if (alpha < 1f) canvas.restore();
        canvas.restore();
    }

    /* ===== 头部 ===== */

    /** TextInputField：GRAY_850 背景 + 1px GRAY_700 边（focus primary600）圆角12；图标 20 at (x+10,yc-10)；文字 12px at (x+36,yc) */
    private void drawSearchBar(Canvas canvas, double dmx, double dmy) {
        float x = 1020f, y = 16f, w = 248f, h = 40f;
        boolean focus = searchFocused;
        SkiaRenderer.drawRRect(canvas, x + 1f, y + 1f, w - 2f, h - 2f, 12f, GRAY_850);
        strokeRRect(canvas, x, y, w - 0.5f, h - 0.5f, 12f, focus ? primary600 : GRAY_700, 1f);
        hits.add(new HitZone(new Hit.SearchBox(), x, y, w, h));

        int iconColor = focus ? WHITE : WHITE_60;
        OneConfigIcon.draw(canvas, OneConfigIcon.SEARCH, x + 10f, y + h / 2f - 10f, 20f, 20f, iconColor);

        Font f = SkiaFontManager.getInterRegular(12f);
        if (f == null) return;
        float tx = x + 36f, ty = y + h / 2f;
        String shown = searchQuery;
        int color = WHITE;
        if (shown.isEmpty()) {
            shown = "Search...";
            color = WHITE_60;
        }
        float maxW = w - 36f - 12f;
        while (SkiaRenderer.getStringWidth(shown, f) > maxW && shown.length() > 1) {
            shown = shown.substring(0, shown.length() - 1);
        }
        drawStringVC(canvas, shown, tx, ty, f, color);
        // caret：竖线 at 文字末尾（高 20，闪烁 500ms）
        if (focus && !searchQuery.isEmpty() && (System.currentTimeMillis() / 500L) % 2 == 0) {
            float cw = SkiaRenderer.getStringWidth(searchQuery, f);
            SkiaRenderer.drawRect(canvas, tx + cw + 1f, ty - 10f, 1f, 20f, WHITE);
        }
    }

    /** 返回/前进 40x40 at (240/280,16)，图标 20x20 at (250/290,26)；hover 区域为整个 40x40（BasicElement） */
    private void drawNavArrows(Canvas canvas, double dmx, double dmy) {
        boolean canBack = openModule != null || navPage != NavPage.NONE;
        boolean backHover = canBack && dmx >= 240f && dmx <= 280f && dmy >= 16f && dmy <= 56f;
        if (canBack) hits.add(new HitZone(new Hit.Back(), 240f, 16f, 40f, 40f));
        OneConfigIcon.draw(canvas, OneConfigIcon.ARROW_LEFT, 250f, 26f, 20f, 20f,
                withAlpha(backHover ? WHITE : WHITE_80, canBack ? 1f : 0.5f));
        OneConfigIcon.draw(canvas, OneConfigIcon.ARROW_RIGHT, 290f, 26f, 20f, 20f, withAlpha(WHITE_80, 0.5f));
    }

    /** 面包屑 24px SemiBold at (336,38)，caret 24x24 at 下一标题x-28，间距 +32 */
    private void drawBreadcrumb(Canvas canvas, double dmx, double dmy) {
        Font f = SkiaFontManager.getInterSemiBold(24f);
        if (f == null) return;
        float bx = 336f;

        List<String> crumbs = new ArrayList<>();
        crumbs.add(switch (navPage) {
            case PREFS -> "Preferences";
            case CREDITS -> "Credits";
            case CONFIGS -> "Configs";
            case MUSIC -> "Music";
            case NONE -> Category.values()[selectedCat].getName();
        });
        if (openModule != null) crumbs.add(openModule.getName());

        float[] widths = new float[crumbs.size()];
        for (int i = 0; i < crumbs.size(); i++) {
            widths[i] = SkiaRenderer.getStringWidth(crumbs.get(i), f);
        }
        for (int i = 0; i < crumbs.size(); i++) {
            String title = crumbs.get(i);
            boolean last = i == crumbs.size() - 1;
            boolean hovered = !last && dmx >= bx && dmx <= bx + widths[i] && dmy >= 24f && dmy <= 60f;
            int color = last ? WHITE : (hovered ? WHITE_80 : WHITE_60);
            if (i != 0) {
                OneConfigIcon.draw(canvas, OneConfigIcon.CARET_RIGHT, bx - 28f, 25f, 24f, 24f, color);
            }
            if (!last) hits.add(new HitZone(new Hit.Back(), bx, 24f, widths[i], 36f));
            drawStringVC(canvas, title, bx, 38f, f, color);
            bx += widths[i] + 32f;
        }
    }

    /* ===== 侧栏（SideBar.java 布局） ===== */

    private static String catIcon(Category cat) {
        return switch (cat) {
            case Combat -> OneConfigIcon.CAT_COMBAT;
            case Exploits -> OneConfigIcon.CAT_MISC;
            case Move -> OneConfigIcon.CAT_MOVEMENT;
            case Player -> OneConfigIcon.CAT_PLAYER;
            case World -> OneConfigIcon.CAT_WORLD;
            case Render -> OneConfigIcon.CAT_RENDER;
            case HUD -> OneConfigIcon.FADERS;
        };
    }

    private void drawSideBar(Canvas canvas, double dmx, double dmy) {
        Font nf = SkiaFontManager.getInterMedium(14f);
        Font gf = SkiaFontManager.getInterSemiBold(12f);
        Category[] cats = Category.values();

        // 选中条：192x36 圆角12 primary600，EaseOutExpo 300ms 从旧 y 滑到新 y
        float targetY = switch (navPage) {
            case PREFS -> SB_PREFS_Y;
            case CREDITS -> SB_CREDITS_Y;
            case CONFIGS -> SB_CONFIGS_Y;
            case MUSIC -> SB_MUSIC_Y;
            case NONE -> SB_CAT_Y0 + selectedCat * 36f;
        };
        if (!sidebarMove.isRunning() && Math.abs(sidebarCurY - targetY) > 0.5f) {
            sidebarMove.setValue(sidebarCurY);
            sidebarMove.animate(targetY);
        }
        sidebarCurY = sidebarMove.getValue();
        SkiaRenderer.drawRRect(canvas, 16f, sidebarCurY, NAV_BTN_W, NAV_BTN_H, 12f, primary600);

        // Credits（base 页）
        navButton(canvas, nf, OneConfigIcon.COPYRIGHT_FILL, "Credits", SB_CREDITS_Y, true, dmx, dmy);
        // 组标题 12px SemiBold WHITE_50
        drawStringVC(canvas, "MOD CONFIG", 16f, SB_TITLE1_BASE, gf, WHITE_50);
        // 分类按钮（Eastern Category 顺序）
        for (int i = 0; i < cats.length; i++) {
            navButton(canvas, nf, catIcon(cats[i]), cats[i].getName(), SB_CAT_Y0 + i * 36f, true, dmx, dmy);
        }
        drawStringVC(canvas, "PERSONALIZATION", 16f, SB_TITLE2_BASE, gf, WHITE_50);
        navButton(canvas, nf, OneConfigIcon.SETTINGS, "Preferences", SB_PREFS_Y, true, dmx, dmy);
        navButton(canvas, nf, OneConfigIcon.CONFIGS, "Configs", SB_CONFIGS_Y, true, dmx, dmy);
        navButton(canvas, nf, OneConfigIcon.MUSIC, "Music", SB_MUSIC_Y, true, dmx, dmy);
        navButton(canvas, nf, OneConfigIcon.LAYOUT, "Edit HUD", SB_HUD_Y, true, dmx, dmy);
        navButton(canvas, nf, OneConfigIcon.X_CLOSE, "Close", SB_CLOSE_Y, true, dmx, dmy);
    }

    /** TERTIARY 按钮（BasicButton ALIGNMENT_LEFT）：图标18 at 按钮x+16，
     *  文字14 Medium at 按钮x+16+18+8=58（xPadding16+icon18+xSpacing8），垂直 y+h/2+fontSize/8 */
    private void navButton(Canvas canvas, Font f, String icon, String text, float y,
                           boolean enabled, double dmx, double dmy) {
        boolean hover = enabled && dmx >= 16f && dmx <= 16f + NAV_BTN_W && dmy >= y && dmy <= y + NAV_BTN_H;
        int textColor;
        if (text.equals("Close")) {
            textColor = hover ? ERROR_600_80 : WHITE_90;   // TERTIARY_DESTRUCTIVE
        } else {
            textColor = hover ? WHITE : WHITE_80;          // TERTIARY
        }
        if (!enabled) textColor = withAlpha(WHITE_80, 0.5f);

        OneConfigIcon.draw(canvas, icon, 32f, y + 9f, 18f, 18f, textColor);
        drawStringVC(canvas, text, 58f, y + NAV_BTN_H / 2f + 1.75f, f, textColor);

        if (!enabled) return;
        Hit hit = switch (text) {
            case "Preferences" -> new Hit.NavPreferences();
            case "Credits" -> new Hit.NavCredits();
            case "Configs" -> new Hit.NavConfigs();
            case "Music" -> new Hit.NavMusic();
            case "Edit HUD" -> new Hit.EditHud();
            case "Close" -> new Hit.Close();
            default -> {
                Category[] cats = Category.values();
                for (int i = 0; i < cats.length; i++) {
                    if (cats[i].getName().equals(text)) yield new Hit.CatButton(i);
                }
                yield null;
            }
        };
        if (hit != null) hits.add(new HitZone(hit, 16f, y, NAV_BTN_W, NAV_BTN_H));
    }

    /* ===== 页面 ===== */

    private void drawPage(Canvas canvas, Module module, float offsetX, double dmx, double dmy, boolean isPrev) {
        canvas.save();
        canvas.translate(offsetX, 0);
        NavPage pn = isPrev ? prevNavPage : navPage;
        if (module == null && pn == NavPage.CREDITS) {
            drawCreditsPage(canvas, dmx, dmy, isPrev);
        } else if (module == null && pn == NavPage.CONFIGS) {
            drawConfigsPage(canvas, dmx, dmy, isPrev);
        } else if (module == null && pn == NavPage.MUSIC) {
            com.eastern.ui.oneconfig.music.MusicPlayerPage.render(canvas, dmx, dmy, primary600, primary700);
        } else if (module == null && pn == NavPage.NONE) {
            drawModsPage(canvas, dmx, dmy, isPrev);
        } else {
            drawConfigPage(canvas, module, dmx, dmy, isPrev);
        }
        canvas.restore();
    }

    /** ModsPage：无 chips，4 列网格 x+16 起，y+16 起，步进 260/135 */
    private void drawModsPage(Canvas canvas, double dmx, double dmy, boolean isPrev) {
        // 滚动（scroll ≤ 0）
        gridScroll = gridScrollAnim.getValue();
        float pageY = HEADER_H + gridScroll;

        List<Module> modules = visibleModules(searchQuery.trim().toLowerCase(Locale.ROOT));
        Font mf = SkiaFontManager.getFont("minecraft-bold", 16f);
        Font tf = SkiaFontManager.getInterMedium(14f);

        float iX = SPLIT_X + 16f;
        float iY = pageY + 16f;
        boolean lmb = GLFW.glfwGetMouseButton(mc.getWindow().getHandle(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        for (Module module : modules) {
            if (iY + CARD_H >= HEADER_H && iY <= HEADER_H + CONTENT_H) {
                drawModCard(canvas, module, iX, iY, mf, tf, dmx, dmy, lmb, isPrev);
            }
            iX += CARD_STEP_X;
            if (iX > SPLIT_X + 796f) {
                iX = SPLIT_X + 16f;
                iY += CARD_STEP_Y;
            }
        }
        modsContentH = modules.isEmpty() ? 0f : 16f + ((modules.size() + 3) / 4) * CARD_STEP_Y;

        // 空状态
        if (modules.isEmpty()) {
            drawStringVC(canvas, "Looks like there is nothing here. Try another category?",
                    SPLIT_X + 16f, pageY + 72f, tf, WHITE_60);
        }

        // 滚动条 4px at 内容x+1048（Page.java）
        drawScrollBar(canvas, gridScroll, modsContentH);
    }

    /** ModCard：上段87（SECONDARY palette）+ 下段32（PRIMARY/SECONDARY）+ 2px GRAY_300 分隔线 */
    private void drawModCard(Canvas canvas, Module module, float x, float y, Font mf, Font tf,
                             double dmx, double dmy, boolean lmb, boolean isPrev) {
        boolean enabled = module.isEnabled();
        boolean hoverTop = dmx >= x && dmx <= x + CARD_W && dmy >= y && dmy <= y + CARD_TOP_H;
        boolean hoverBottom = dmx >= x && dmx <= x + CARD_W - 32f && dmy >= y + CARD_TOP_H && dmy <= y + CARD_H;

        // 上段：GRAY_500 → GRAY_400(hover) → GRAY_400_80(press)
        int topColor = hoverTop ? (lmb ? GRAY_400_80 : GRAY_400) : GRAY_500;
        SkiaRenderer.drawTopRoundedSquircle(canvas, x, y, CARD_W, CARD_TOP_H, 12f, topColor);
        // 模块名 Minecraft-Bold 16px 白居中 at y+44（alpha 跟随 palette）
        if (mf != null) {
            String name = module.getName();
            while (SkiaRenderer.getStringWidth(name, mf) > CARD_W - 16f && name.length() > 2) {
                name = name.substring(0, name.length() - 2) + "…";
            }
            SkiaRenderer.drawCenteredString(canvas, name, x + CARD_W / 2f, y + 44f, mf,
                    withAlpha(WHITE, hoverTop && lmb ? 0.8f : 1f));
        }
        // 分隔线 2px GRAY_300 at y+86
        SkiaRenderer.drawRect(canvas, x, y + 86f, CARD_W, 2f, GRAY_300);
        // 下段：启用 PRIMARY palette / 未启用 SECONDARY
        int botColor = enabled
                ? (hoverBottom ? (lmb ? primary700_80 : primary700) : primary600)
                : (hoverBottom ? (lmb ? GRAY_400_80 : GRAY_400) : GRAY_500);
        SkiaRenderer.drawBottomRoundedSquircle(canvas, x, y + CARD_TOP_H, CARD_W, 32f, 12f, botColor);
        if (tf != null) {
            String name = module.getName();
            while (SkiaRenderer.getStringWidth(name, tf) > CARD_W - 32f - 12f && name.length() > 2) {
                name = name.substring(0, name.length() - 2) + "…";
            }
            drawStringVC(canvas, name, x + 12f, y + 103f, tf,
                    withAlpha(WHITE, hoverBottom && lmb ? 0.8f : 1f));
        }

        // favoriteButton（ModCard）：BasicButton 32x32 TERTIARY at (x+212, y+87)，图标 16x16 居中
        boolean favorite = favoriteMods.contains(module.getName());
        boolean favHover = dmx >= x + 212f && dmx <= x + CARD_W && dmy >= y + CARD_TOP_H && dmy <= y + CARD_H;
        OneConfigIcon.draw(canvas, favorite ? OneConfigIcon.HEART_FILL : OneConfigIcon.HEART_OUTLINE,
                x + 216f, y + 95f, 16f, 16f, favHover ? WHITE : WHITE_80);

        if (isPrev) return;
        hits.add(new HitZone(new Hit.Card(module), x, y, CARD_W, CARD_TOP_H));
        hits.add(new HitZone(new Hit.CardToggle(module), x, y + CARD_TOP_H, CARD_W - 32f, 32f));
        hits.add(new HitZone(new Hit.Favorite(module), x + 212f, y + CARD_TOP_H, 32f, 32f));
    }

    /* ===== Credits 页（CreditsPage.java 布局：24px SemiBold 段标题 + 12px Regular 行距15） ===== */
    /* 中英混排：CJK 字符用 HarmonyOS Sans SC（Inter 无中文字形，否则渲染为豆腐方块），其余用 Inter */

    private void drawCreditsPage(Canvas canvas, double dmx, double dmy, boolean isPrev) {
        settingsScroll = settingsScrollAnim.getValue();
        float x = SPLIT_X + OPT_X_OFF;
        float y = HEADER_H + settingsScroll + 28f;
        float maxW = PANEL_W - OPT_X_OFF - PANEL_X_OFF - 16f; // 文本最大宽度（面板内）

        Font h = SkiaFontManager.getInterSemiBold(24f);
        Font hc = SkiaFontManager.getMedium(24f);

        drawH(canvas, "EASTERN", x, y, h);
        y += 15f;
        drawB(canvas, "Eastern Client - OneConfig 风格 ClickGUI 移植", x, y, maxW, WHITE_60);
        y += 45f;

        drawH(canvas, "OneConfig Development Team", x, y, h);
        y += 15f;
        String[] team = {
                " - Wyvest - OG Team - Gradle, NanoVGHelper, VCAL, Utilities, GUI Frontend",
                " - Caledonian - Designer",
                " - nextdaydelivery - OG Team - GUI Frontend, NanoVGHelper, Utilities",
                " - Pauline - Utilities",
                " - DeDiamondPro - OG Team - Config Backend, GUI Frontend, HUD",
                " - xtrm - Multiversion support, GUI Frontend",
                " - MoonTidez - OG Team - Designer",
        };
        for (String line : team) { drawB(canvas, line, x, y, maxW, WHITE_60); y += 15f; }
        y += 30f;

        drawH(canvas, "版权说明", x, y, hc != null ? hc : h);
        y += 15f;
        drawB(canvas, "OneConfig 以 LGPL 协议开源于：", x, y, maxW, WHITE_60); y += 15f;
        drawB(canvas, "https://github.com/Polyfrost/OneConfig", x, y, maxW, WHITE_60); y += 15f;
        drawB(canvas, "本客户端仅按 LGPL 标准使用了 OneConfig 的界面设计规格，界面为独立实现（Skia 渲染）。", x, y, maxW, WHITE_60); y += 30f;

        drawH(canvas, "Libraries", x, y, h);
        y += 15f;
        String[] libs = {
                " - Skija (HumbleUI) - Skia bindings for Java",
                " - Gson (Google) - JSON serialization",
                " - LWJGL (lwjgl.org) - OpenGL / GLFW",
                " - https://easings.net/ - Easing functions",
                " - Inter (rsms.me/inter) - UI font, SIL OFL",
                " - Phosphor Icons (phosphoricons.com) - Icon set, MIT",
        };
        for (String line : libs) { drawB(canvas, line, x, y, maxW, WHITE_60); y += 15f; }

        settingsContentH = (y - HEADER_H - settingsScroll) + 40f;
        drawScrollBar(canvas, settingsScroll, settingsContentH);
    }

    /** 段标题（24px SemiBold；CJK 标题用 HarmonyOS Medium 混排兜底） */
    private void drawH(Canvas canvas, String text, float x, float cy, Font latin) {
        if (latin == null) return;
        if (text.codePoints().anyMatch(OneConfigStyleGuiScreen::isCJK)) {
            drawMixed(canvas, text, x, cy, 24f, latin, SkiaFontManager.getMedium(24f), WHITE);
        } else {
            drawStringVC(canvas, text, x, cy, latin, WHITE);
        }
    }

    /** 正文行（12px，中英混排 + 超宽截断） */
    private void drawB(Canvas canvas, String text, float x, float cy, float maxW, int color) {
        drawMixed(canvas, ellipsizeMixed(text, maxW), x, cy, 12f,
                SkiaFontManager.getInterRegular(12f), SkiaFontManager.getRegular(12f), color);
    }

    /** 中英混排绘制：CJK 段用 HarmonyOS Sans SC，其余用 Inter，逐段推进 x */
    private static void drawMixed(Canvas canvas, String text, float x, float cy, float size,
                                  Font latin, Font cjk, int color) {
        if (latin == null && cjk == null) return;
        float cx = x;
        int i = 0, n = text.length();
        while (i < n) {
            boolean cjkRun = isCJK(text.codePointAt(i));
            int j = i;
            while (j < n && isCJK(text.codePointAt(j)) == cjkRun) {
                j += Character.charCount(text.codePointAt(j));
            }
            String seg = text.substring(i, j);
            Font f = cjkRun ? (cjk != null ? cjk : latin) : (latin != null ? latin : cjk);
            if (f != null) {
                drawStringVC(canvas, seg, cx, cy, f, color);
                cx += SkiaRenderer.getStringWidth(seg, f);
            }
            i = j;
        }
    }

    private static boolean isCJK(int cp) {
        return cp >= 0x2E80 && cp <= 0x9FFF    // CJK 部首/标点/汉字/假名
                || cp >= 0xF900 && cp <= 0xFAFF  // 兼容汉字
                || cp >= 0xFF00 && cp <= 0xFFEF; // 全角标点
    }

    /** 混排测宽 */
    private static float widthMixed(String text, Font latin, Font cjk) {
        float w = 0f;
        int i = 0, n = text.length();
        while (i < n) {
            boolean cjkRun = isCJK(text.codePointAt(i));
            int j = i;
            while (j < n && isCJK(text.codePointAt(j)) == cjkRun) {
                j += Character.charCount(text.codePointAt(j));
            }
            String seg = text.substring(i, j);
            Font f = cjkRun ? (cjk != null ? cjk : latin) : (latin != null ? latin : cjk);
            if (f != null) w += SkiaRenderer.getStringWidth(seg, f);
            i = j;
        }
        return w;
    }

    /** 超宽截断（混排测宽，追加省略号） */
    private static String ellipsizeMixed(String s, float maxW) {
        Font latin = SkiaFontManager.getInterRegular(12f);
        Font cjk = SkiaFontManager.getRegular(12f);
        if (latin == null && cjk == null) return s;
        if (widthMixed(s, latin, cjk) <= maxW) return s;
        while (s.length() > 1 && widthMixed(s + "...", latin, cjk) > maxW) {
            s = s.substring(0, s.length() - 1);
        }
        return s + "...";
    }

    /* ===== Configs 页（配置方案管理：Eastern/configs/*.json） ===== */

    private void drawConfigsPage(Canvas canvas, double dmx, double dmy, boolean isPrev) {
        settingsScroll = settingsScrollAnim.getValue();
        float pageY = HEADER_H + settingsScroll;
        float panelX = SPLIT_X + PANEL_X_OFF;
        float optX = SPLIT_X + OPT_X_OFF;

        List<String> profiles = listProfiles();

        // 标题 "Configs" 24px SemiBold at (optX, pageY+28)
        Font h = SkiaFontManager.getInterSemiBold(24f);
        if (h != null) drawStringVC(canvas, "Configs", optX, pageY + 28f, h, WHITE);

        // 面板：输入行 48 + 列表行 48/条
        float py = pageY + 52f;
        float panelH = 16f + 48f + Math.max(1, profiles.size()) * 48f;
        SkiaRenderer.drawRRect(canvas, panelX, py, PANEL_W, panelH, 20f, GRAY_900);

        // 新建行：输入框 640x32（TextInputField 样式）+ Save 按钮 84x32 PRIMARY
        float iy = py + 16f;
        boolean focus = configsInputFocus;
        SkiaRenderer.drawRRect(canvas, optX + 1f, iy + 1f, 640f - 2f, 30f, 12f, GRAY_850);
        strokeRRect(canvas, optX, iy, 639.5f, 31.5f, 12f, focus ? primary600 : GRAY_700, 1f);
        Font sf = SkiaFontManager.getInterRegular(12f);
        if (sf != null) {
            String shown = configsInput.isEmpty() ? "New config name..." : configsInput;
            drawStringVC(canvas, shown, optX + 12f, iy + 17f, sf, configsInput.isEmpty() ? WHITE_60 : WHITE);
            if (focus && !configsInput.isEmpty() && (System.currentTimeMillis() / 500L) % 2 == 0) {
                float cw = SkiaRenderer.getStringWidth(configsInput, sf);
                SkiaRenderer.drawRect(canvas, optX + 13f + cw, iy + 7f, 1f, 18f, WHITE);
            }
        }
        boolean saveHover = dmx >= optX + 656f && dmx <= optX + 740f && dmy >= iy && dmy <= iy + 32f;
        SkiaRenderer.drawRRect(canvas, optX + 656f, iy, 84f, 32f, 12f, saveHover ? primary700 : primary600);
        Font bf = SkiaFontManager.getInterMedium(12f);
        if (bf != null) {
            float tw = SkiaRenderer.getStringWidth("Save", bf);
            drawStringVC(canvas, "Save", optX + 656f + 42f - tw / 2f, iy + 17.5f, bf, WHITE);
        }
        if (!isPrev) {
            hits.add(new HitZone(new Hit.ConfigInput(), optX, iy, 640f, 32f));
            hits.add(new HitZone(new Hit.ConfigSave(), optX + 656f, iy, 84f, 32f));
        }

        // 配置列表：每行 48；名字 14 Medium + Load 84x32 SECONDARY + Delete 84x32 TERTIARY_DESTRUCTIVE
        float ly = py + 16f + 48f;
        Font nf = SkiaFontManager.getInterMedium(14f);
        for (String name : profiles) {
            if (nf != null) drawStringVC(canvas, name, optX, ly + 17f, nf, WHITE_90);
            float loadX = panelX + PANEL_W - 16f - 84f - 8f - 84f;
            float delX = panelX + PANEL_W - 16f - 84f;
            boolean loadHover = dmx >= loadX && dmx <= loadX + 84f && dmy >= ly && dmy <= ly + 32f;
            SkiaRenderer.drawRRect(canvas, loadX, ly, 84f, 32f, 12f, loadHover ? GRAY_400 : GRAY_500);
            boolean delHover = dmx >= delX && dmx <= delX + 84f && dmy >= ly && dmy <= ly + 32f;
            if (bf != null) {
                float ltw = SkiaRenderer.getStringWidth("Load", bf);
                drawStringVC(canvas, "Load", loadX + 42f - ltw / 2f, ly + 17.5f, bf, loadHover ? WHITE : WHITE_80);
                float dtw = SkiaRenderer.getStringWidth("Delete", bf);
                drawStringVC(canvas, "Delete", delX + 42f - dtw / 2f, ly + 17.5f, bf,
                        delHover ? ERROR_600_80 : WHITE_90);
            }
            if (!isPrev) {
                hits.add(new HitZone(new Hit.ConfigLoad(name), loadX, ly, 84f, 32f));
                hits.add(new HitZone(new Hit.ConfigDelete(name), delX, ly, 84f, 32f));
            }
            ly += 48f;
        }
        if (profiles.isEmpty()) {
            Font ef = SkiaFontManager.getInterRegular(12f);
            if (ef != null) {
                drawStringVC(canvas, "No configs yet. Type a name and press Save.", optX, ly + 17f, ef, WHITE_60);
            }
        }

        settingsContentH = 52f + panelH;
        drawScrollBar(canvas, settingsScroll, settingsContentH);
    }

    /** 模块/Preferences 设置页（ModConfigPage + OptionSubcategory） */
    private void drawConfigPage(Canvas canvas, Module module, double dmx, double dmy, boolean isPrev) {
        settingsScroll = settingsScrollAnim.getValue();
        float pageY = HEADER_H + settingsScroll;

        float panelX = SPLIT_X + PANEL_X_OFF;
        float optX = SPLIT_X + OPT_X_OFF;
        float col2 = optX + 512f;
        Font nameF = SkiaFontManager.getInterMedium(14f);

        // 设置页显示全部可见设置项（visible 过滤：样式切换时隐藏其他样式的设置组；
        // 搜索过滤只作用于卡片列表，不裁剪设置页）
        List<Value> values = new ArrayList<>();
        for (Value v : module.getValues()) {
            if (v.isVisible()) values.add(v);
        }

        // 分组标题（OptionSubcategory："General" 24px Medium WHITE_90 at 内容+30, pageY+28；然后 +36）
        Font groupF = SkiaFontManager.getInterMedium(24f);
        drawStringVC(canvas, "General", optX, pageY + 28f, groupF, WHITE_90);

        // 面板：GRAY_900 圆角20 at (内容+14, pageY+52)，高 = 16 + Σ(32+16)（OptionSubcategory.backgroundSize，
        // size==1 成对行合并为一行 48px）
        List<Row> rows = buildRows(module, values);
        int lineCount = 0;
        for (Row row : rows) if (!row.second) lineCount++;
        float panelH = 16f + lineCount * 48f;
        float py = pageY + 52f;
        SkiaRenderer.drawRRect(canvas, panelX, py, PANEL_W, panelH, 20f, GRAY_900);

        float ry = py + 16f;
        boolean lmb = GLFW.glfwGetMouseButton(mc.getWindow().getHandle(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        // OptionSubcategory 配对逻辑：second(列2) 与上一个 first(列1) 同行同 y，
        // 只有 first 行推进 ry（48 = 32 高 + 16 间距）
        float lastFirstY = ry;
        for (Row row : rows) {
            float bx = row.second ? col2 : optX;
            float dy = row.second ? lastFirstY : ry;
            switch (row.value) {
                case BoolValue bv -> {
                    drawSwitch(canvas, bx, dy, bv.getValue(), bv);
                    if (nameF != null) drawOptionName(canvas, bv.getName(), bx + 50f, dy, nameF);
                    if (!isPrev) hits.add(new HitZone(new Hit.Switch(bv), bx, dy, 42f, 32f));
                }
                case ModuleSwitchValue ignored -> {
                    drawSwitch(canvas, bx, dy, module.isEnabled(), module);
                    if (nameF != null) drawOptionName(canvas, "Enabled", bx + 50f, dy, nameF);
                    if (!isPrev) hits.add(new HitZone(new Hit.ModuleSwitch(module), bx, dy, 42f, 32f));
                }
                case NumberValue nv -> {
                    drawSliderRow(canvas, bx, dy, nv, nameF, dmx, isPrev);
                }
                case ModeValue mv -> {
                    drawDropdownRow(canvas, bx, dy, mv, nameF, isPrev);
                }
                case ColorValue cv -> {
                    if (nameF != null) drawOptionName(canvas, cv.getName(), bx, dy, nameF);
                    float wellX = bx + CTRL_X;
                    int rgb = cv.getValue().getRGB() | 0xFF000000;
                    SkiaRenderer.drawRRect(canvas, wellX, dy, 512f, 32f, 12f, GRAY_500);
                    SkiaRenderer.drawRRect(canvas, wellX + 4f, dy + 4f, 32f, 24f, 8f, rgb);
                    if (!isPrev) hits.add(new HitZone(new Hit.ColorWell(cv), wellX, dy, 512f, 32f));
                }
                case StringValue sv -> {
                    drawTextRow(canvas, bx, dy, sv, nameF, isPrev);
                }
                case KeybindValue ignored -> {
                    if (nameF != null) drawOptionName(canvas, "Keybind", bx, dy, nameF);
                    drawKeybind(canvas, bx + 224f, dy, module, lmb, isPrev);
                }
                case MultiBoolValue mbv -> {
                    // 组标题行 + 子开关（半宽两列，由 buildRows 展开）
                }
                default -> {}
            }
            if (!row.second) { lastFirstY = ry; ry += 32f + 16f; }
        }

        settingsContentH = 52f + panelH;
        drawScrollBar(canvas, settingsScroll, settingsContentH);
    }

    /** 行模型：BoolValue 半宽两两配对（OptionSubcategory 配对逻辑），MultiBool 展开为标题 + 子 Bool */
    private static final class Row {
        final Value value; final boolean second;
        Row(Value value, boolean second) { this.value = value; this.second = second; }
    }

    private List<Row> buildRows(Module module, List<Value> values) {
        List<Row> rows = new ArrayList<>();
        rows.add(new Row(new ModuleSwitchValue(), false));   // Enabled（列1）
        rows.add(new Row(new KeybindValue(), true));         // Keybind（列2）
        boolean halfOpen = false;
        for (Value v : values) {
            if (v instanceof MultiBoolValue mbv) {
                // 多选布尔组：子开关展开为普通 Bool 行（两两配对半宽列）
                for (BoolValue b : mbv.getValues()) {
                    rows.add(new Row(b, halfOpen));
                    halfOpen = !halfOpen;
                }
                continue;
            }
            if (v instanceof BoolValue) {
                rows.add(new Row(v, halfOpen));
                halfOpen = !halfOpen;
            } else {
                if (halfOpen) { /* 断行：全宽行独占 */ }
                rows.add(new Row(v, false));
                halfOpen = false;
            }
        }
        return rows;
    }

    private static final class ModuleSwitchValue extends Value {
        ModuleSwitchValue() { super("Enabled", () -> true); }
    }

    private static final class KeybindValue extends Value {
        KeybindValue() { super("Keybind", () -> true); }
    }

    private void drawOptionName(Canvas canvas, String name, float x, float y, Font f) {
        String n = name;
        while (SkiaRenderer.getStringWidth(n, f) > 340f && n.length() > 2) n = n.substring(0, n.length() - 2) + "…";
        drawStringVC(canvas, n, x, y + 17f, f, WHITE_90);
    }

    /* ===== 控件 ===== */

    /** ConfigSwitch：胶囊 42x24 at (x,y+4) 圆角12，thumb 18 白 at (x+3+p*18, y+7)，EaseInOutQuad 150ms；
     *  hover 色：primary600→primary700 / GRAY_500→GRAY_400（ColorPalette PRIMARY/SECONDARY） */
    private void drawSwitch(Canvas canvas, float x, float y, boolean on, Object animKey) {
        float t = on ? 1f : 0f;
        if (animKey != null) {
            Animation anim = switchAnims.get(animKey);
            if (anim == null) {
                anim = new Animation(Easings.IN_OUT_QUAD, 150);
                anim.setValue(t);
                switchAnims.put(animKey, anim);
            }
            anim.animate(on ? 1f : 0f);
            t = anim.getValue();
        }
        boolean hover = mouseXDesign >= x && mouseXDesign <= x + 42f
                && mouseYDesign >= y && mouseYDesign <= y + 32f;
        int bg = on ? (hover ? primary700 : primary600) : (hover ? GRAY_400 : GRAY_500);
        SkiaRenderer.drawRRect(canvas, x, y + 4f, 42f, 24f, 12f, bg);
        SkiaRenderer.drawRRect(canvas, x + 3f + t * 18f, y + 7f, 18f, 18f, 9f, WHITE);
    }

    /** ConfigSlider + NumberInputField（68x32 输入框 + 12x28 stepper 上下两段 squircle） */
    private void drawSliderRow(Canvas canvas, float x, float y, NumberValue value, Font nameF,
                               double dmx, boolean isPrev) {
        float min = value.getMin(), max = value.getMax();
        float ratio = (value.getValue() - min) / Math.max(1e-6f, max - min);
        ratio = Math.min(1f, Math.max(0f, ratio));

        if (nameF != null) drawOptionName(canvas, value.getName(), x, y, nameF);

        float sx = x + CTRL_X;
        float xc = sx + ratio * SLIDER_W;
        // 扁平滑条：轨道 + 主题色填充 + 贴轨小圆点（14px，中心对齐轨道中线，可抓取指示）
        SkiaRenderer.drawRRect(canvas, sx, y + 13f, SLIDER_W, 6f, 3f, GRAY_300);
        SkiaRenderer.drawRRect(canvas, sx, y + 13f, Math.max(6f, xc - sx), 6f, 3f, primary500);
        SkiaRenderer.drawRRect(canvas, xc - 7f, y + 9f, 14f, 14f, 7f, WHITE);

        // NumberInputField：68x32 GRAY_850 + 1px GRAY_700 边，文字 12px 居中；stepper 12x28 at 右侧
        float nbX = x + 892f;
        SkiaRenderer.drawRRect(canvas, nbX + 1f, y + 1f, 68f - 2f, 32f - 2f, 12f, GRAY_850);
        strokeRRect(canvas, nbX, y, 68f - 0.5f, 32f - 0.5f, 12f, GRAY_700, 1f);
        Font vf = SkiaFontManager.getInterRegular(12f);
        if (vf != null) {
            SkiaRenderer.drawCenteredString(canvas, formatNumber(value.getValue()), nbX + 34f, y + 17f, vf, WHITE);
        }
        // stepper：上/下 12x14 两段 squircle（圆角 6,6,0,0 / 0,0,6,6），Chevron 10x10；到界 alpha 0.3（NumberInputField）
        boolean atMax = value.getValue() >= max - 1e-6f;
        boolean atMin = value.getValue() <= min + 1e-6f;
        boolean upHover = dmx >= nbX + 72f && dmx <= nbX + 84f && mouseYDesign >= y && mouseYDesign <= y + 14f;
        boolean dnHover = dmx >= nbX + 72f && dmx <= nbX + 84f && mouseYDesign >= y + 14f && mouseYDesign <= y + 28f;
        SkiaRenderer.drawTopRoundedSquircle(canvas, nbX + 72f, y, 12f, 14f, 6f, upHover ? GRAY_400 : GRAY_500);
        SkiaRenderer.drawBottomRoundedSquircle(canvas, nbX + 72f, y + 14f, 12f, 14f, 6f, dnHover ? GRAY_400 : GRAY_500);
        OneConfigIcon.draw(canvas, OneConfigIcon.CHEVRON_UP, nbX + 73f, y + 2f, 10f, 10f,
                atMax ? withAlpha(WHITE_80, 0.3f) : WHITE_80);
        OneConfigIcon.draw(canvas, OneConfigIcon.CHEVRON_DOWN, nbX + 73f, y + 16f, 10f, 10f,
                atMin ? withAlpha(WHITE_80, 0.3f) : WHITE_80);

        if (isPrev) return;
        hits.add(new HitZone(new Hit.Slider(value), sx, y, SLIDER_W, 32f));
        hits.add(new HitZone(new Hit.StepperUp(value), nbX + 72f, y, 12f, 14f));
        hits.add(new HitZone(new Hit.StepperDown(value), nbX + 72f, y + 14f, 12f, 14f));
    }

    /** ConfigDropdown：640x32 圆角12 SECONDARY(hover GRAY_400)/展开 PRIMARY；文字 at (x+12,y+16)；
     *  atom 24 r8（hover primary500 else primary600）at (右-28,y+4)；展开时框变为搜索输入框 */
    private void drawDropdownRow(Canvas canvas, float x, float y, ModeValue value, Font nameF, boolean isPrev) {
        if (nameF != null) drawOptionName(canvas, value.getName(), x, y, nameF);
        float dx = x + CTRL_X;
        boolean open = openDropdown == value;
        boolean hover = !open && mouseXDesign >= dx && mouseXDesign <= dx + DROPDOWN_W
                && mouseYDesign >= y && mouseYDesign <= y + 32f;

        if (open) {
            // 展开时：框变搜索框（GRAY_850 + primary600 边 + SEARCH 图标 + 查询文字，TextInputField）
            SkiaRenderer.drawRRect(canvas, dx + 1f, y + 1f, DROPDOWN_W - 2f, 30f, 12f, GRAY_850);
            strokeRRect(canvas, dx, y, DROPDOWN_W - 0.5f, 31.5f, 12f, primary600, 1f);
            OneConfigIcon.draw(canvas, OneConfigIcon.SEARCH, dx + 10f, y + 6f, 20f, 20f, WHITE);
            Font sf = SkiaFontManager.getInterRegular(12f);
            if (sf != null) {
                String shown = dropdownQuery.isEmpty() ? "Search..." : dropdownQuery;
                drawStringVC(canvas, shown, dx + 46f, y + 17f, sf,
                        dropdownQuery.isEmpty() ? WHITE_60 : WHITE);
            }
        } else {
            SkiaRenderer.drawRRect(canvas, dx, y, DROPDOWN_W, 32f, 12f, hover ? GRAY_400 : GRAY_500);
            Font vf = SkiaFontManager.getInterMedium(14f);
            if (vf != null) {
                String text = value.getValue();
                while (SkiaRenderer.getStringWidth(text, vf) > DROPDOWN_W - 72f && text.length() > 2) {
                    text = text.substring(0, text.length() - 2) + "…";
                }
                drawStringVC(canvas, text, dx + 12f, y + 17f, vf, WHITE_80);
            }
        }
        // atom：24x24 圆角8，primary600 → hover primary500（atomColor，与 open 无关），DROPDOWN_LIST 图标
        float ax = dx + DROPDOWN_W - 28f;
        boolean atomHover = mouseXDesign >= dx && mouseXDesign <= dx + DROPDOWN_W
                && mouseYDesign >= y && mouseYDesign <= y + 32f;
        SkiaRenderer.drawRRect(canvas, ax, y + 4f, 24f, 24f, 8f, atomHover ? primary500 : primary600);
        OneConfigIcon.draw(canvas, OneConfigIcon.DROPDOWN, ax, y + 4f, 24f, 24f, WHITE);

        if (!isPrev) hits.add(new HitZone(new Hit.Dropdown(value), dx, y, DROPDOWN_W, 32f));
    }

    /** TextInputField：640x32 GRAY_850 + 1px GRAY_700 边（focus primary600），文字 12px at (x+12,yc) */
    private void drawTextRow(Canvas canvas, float x, float y, StringValue value, Font nameF, boolean isPrev) {
        if (nameF != null) drawOptionName(canvas, value.getName(), x, y, nameF);
        float tx = x + CTRL_X;
        boolean focus = focusText == value;
        SkiaRenderer.drawRRect(canvas, tx + 1f, y + 1f, 640f - 2f, 32f - 2f, 12f, GRAY_850);
        strokeRRect(canvas, tx, y, 640f - 0.5f, 32f - 0.5f, 12f, focus ? primary600 : GRAY_700, 1f);
        Font vf = SkiaFontManager.getInterRegular(12f);
        if (vf != null) {
            String shown = value.getValue();
            if (shown.isEmpty() && !focus) shown = "...";
            while (SkiaRenderer.getStringWidth(shown, vf) > 640f - 24f && shown.length() > 1) {
                shown = shown.substring(0, shown.length() - 1);
            }
            drawStringVC(canvas, shown, tx + 12f, y + 17f, vf, shown.equals("...") ? WHITE_60 : WHITE);
            if (focus && (System.currentTimeMillis() / 500L) % 2 == 0) {
                float cw = SkiaRenderer.getStringWidth(value.getValue(), vf);
                SkiaRenderer.drawRect(canvas, tx + 12f + cw + 1f, y + 7f, 1f, 18f, WHITE);
            }
        }
        if (!isPrev) hits.add(new HitZone(new Hit.TextField(value), tx, y, 640f, 32f));
    }

    /** ConfigKeyBind：256x32 圆角10 SECONDARY，KEYSTROKE 16 at x+12，文字 12px 居中 */
    private void drawKeybind(Canvas canvas, float x, float y, Module module, boolean lmb, boolean isPrev) {
        boolean hover = dmx0(x, y);
        boolean binding = bindModule == module;
        int bg = binding ? primary600 : (hover && !lmb ? GRAY_400 : (hover ? GRAY_400_80 : GRAY_500));
        SkiaRenderer.drawRRect(canvas, x, y, 256f, 32f, 10f, bg);
        Font vf = SkiaFontManager.getInterMedium(12f);
        String label = binding ? "Recording..." : keyName(module);
        if (vf != null) {
            float tw = SkiaRenderer.getStringWidth(label, vf);
            // BasicButton JUSTIFIED：文字居中于按钮 middle - tw/2，图标 at x+12（fontSize12 icon16 spacing8 padding12）
            drawStringVC(canvas, label, x + 128f - tw / 2f, y + 17.5f, vf, WHITE_80);
        }
        OneConfigIcon.draw(canvas, OneConfigIcon.KEYSTROKE, x + 12f, y + 8f, 16f, 16f, WHITE_80);
        if (!isPrev) hits.add(new HitZone(new Hit.Keybind(module), x, y, 256f, 32f));
    }

    private double mouseXDesign = -1, mouseYDesign = -1;

    private boolean dmx0(float x, float y) {
        return mouseXDesign >= x && mouseXDesign <= x + 256f && mouseYDesign >= y && mouseYDesign <= y + 32f;
    }

    /* ===== 弹出层 ===== */

    private void drawPopups(Canvas canvas, double dmx, double dmy) {
        mouseXDesign = dmx;
        mouseYDesign = dmy;
        Font vf = SkiaFontManager.getInterMedium(14f);

        if (openDropdown != null) {
            HitZone zone = findZone(new Hit.Dropdown(openDropdown));
            if (zone != null) {
                // 按查询过滤选项（ConfigDropdown：option.contains(query)）
                List<String> filtered = new ArrayList<>();
                String q = dropdownQuery.toLowerCase(Locale.ROOT);
                for (String mode : openDropdown.getModes()) {
                    if (q.isEmpty() || mode.toLowerCase(Locale.ROOT).contains(q)) filtered.add(mode);
                }
                String[] modes = filtered.toArray(new String[0]);
                float listH = Math.min(modes.length, 10) * 32f + 8f;
                float px = zone.x(), py = zone.y() + 40f, pw = zone.w();
                // GRAY_700 圆角12 + 1px (204,204,204,77) 边
                SkiaRenderer.drawRRect(canvas, px, py, pw, listH, 12f, GRAY_700);
                strokeRRect(canvas, px - 1f, py - 1f, pw + 2f, listH + 2f, 12f, 0x4DCCCCCC, 1f);
                float maxScroll = Math.max(0f, modes.length * 32f + 8f - 328f);
                dropdownScroll = Math.min(dropdownScroll, maxScroll);
                float oy = py + 4f - dropdownScroll;
                boolean lmb = GLFW.glfwGetMouseButton(mc.getWindow().getHandle(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
                for (String option : modes) {
                    boolean hover = dmx >= px && dmx <= px + pw && dmy >= oy && dmy <= oy + 32f;
                    if (hover) {
                        SkiaRenderer.drawRRect(canvas, px + 4f, oy + 2f, pw - 8f, 28f, 8f,
                                lmb ? primary700_80 : primary700);
                    }
                    drawStringVC(canvas, option, px + 16f, oy + 18f, vf, hover ? WHITE : WHITE_80);
                    hits.add(new HitZone(new Hit.DropdownItem(openDropdown, option), px, oy, pw, 32f));
                    oy += 32f;
                }
                if (modes.length > 10) {
                    drawMiniScrollBar(canvas, px + pw - 8f, py + 4f, 328f, dropdownScroll, maxScroll);
                }
            }
        }

        if (openColor != null) {
            HitZone zone = findZone(new Hit.ColorWell(openColor));
            if (zone != null) {
                float px = Math.min(zone.x(), WIN_W - 292f);
                float py = zone.y() + 40f;
                float pw = 284f, ph = 250f;
                SkiaRenderer.drawRRect(canvas, px, py, pw, ph, 12f, GRAY_700);
                strokeRRect(canvas, px - 1f, py - 1f, pw + 2f, ph + 2f, 12f, 0x4DCCCCCC, 1f);

                float pad = 20f;
                float svW = pw - pad * 2f, svH = 140f;
                float svX = px + pad, svY = py + pad;
                float[] hsb = {openColor.getHue(), openColor.getSaturation(), openColor.getBrightness()};
                int hueRGB = java.awt.Color.HSBtoRGB(hsb[0], 1f, 1f);
                SkiaRenderer.drawRRect(canvas, svX, svY, svW, svH, 8f, hueRGB | 0xFF000000);
                fillGradientRect(canvas, svX, svY, svW, svH, 0xFFFFFFFF, 0x00FFFFFF, true, 8f);
                fillGradientRect(canvas, svX, svY, svW, svH, 0x00000000, 0xFF000000, false, 8f);
                float stx = svX + hsb[1] * svW, sty = svY + (1f - hsb[2]) * svH;
                SkiaRenderer.drawCircle(canvas, stx, sty, 6f, WHITE);
                hits.add(new HitZone(new Hit.ColorSV(openColor), svX, svY, svW, svH));

                float hy = svY + svH + 16f;
                drawHueBar(canvas, px + pad, hy, svW, 12f);
                float hx = px + pad + hsb[0] * svW;
                SkiaRenderer.drawRect(canvas, hx - 2f, hy - 2f, 4f, 16f, WHITE);
                hits.add(new HitZone(new Hit.ColorSlider(openColor, 0), px + pad, hy - 4f, svW, 20f));
            }
        }
    }

    /** hue 条：7 段渐变 */
    private void drawHueBar(Canvas canvas, float x, float y, float w, float h) {
        try (Shader shader = Shader.makeLinearGradient(x, y, x + w, y, new int[]{
                0xFFFF0000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF, 0xFF0000FF, 0xFFFF00FF, 0xFFFF0000});
             Paint p = new Paint()) {
            p.setAntiAlias(true);
            p.setShader(shader);
            canvas.drawRRect(io.github.humbleui.types.RRect.makeXYWH(x, y, w, h, 6f), p);
        }
    }

    /** 半透明渐变矩形（SV 选择器叠加层） */
    private static void fillGradientRect(Canvas canvas, float x, float y, float w, float h,
                                         int from, int to, boolean horizontal, float r) {
        try (Shader shader = horizontal
                ? Shader.makeLinearGradient(x, y, x + w, y, new int[]{from, to})
                : Shader.makeLinearGradient(x, y, x, y + h, new int[]{from, to});
             Paint p = new Paint()) {
            p.setAntiAlias(true);
            p.setShader(shader);
            canvas.drawRRect(io.github.humbleui.types.RRect.makeXYWH(x, y, w, h, r), p);
        }
    }

    /* ===== 滚动条（Page.java：4px at 内容x+1048，GRAY_400_60） ===== */

    private void drawScrollBar(Canvas canvas, float scroll, float contentH) {
        if (contentH <= CONTENT_H) return;
        float maxScroll = contentH - CONTENT_H;
        float sc = Math.min(0f, Math.max(-maxScroll, scroll));
        float thumbLen = (CONTENT_H / contentH) * CONTENT_H;
        float thumbY = HEADER_H + (sc / maxScroll) * (CONTENT_H - 10f);
        SkiaRenderer.drawRRect(canvas, SPLIT_X + 1048f, thumbY - 5f, 4f, thumbLen, 2f, GRAY_400_60);
    }

    private void drawMiniScrollBar(Canvas canvas, float x, float y, float h, float scroll, float maxScroll) {
        if (maxScroll <= 0f) return;
        float thumbLen = Math.max(24f, (328f / (maxScroll + 328f)) * 328f);
        float thumbY = y + (scroll / maxScroll) * (h - thumbLen);
        SkiaRenderer.drawRRect(canvas, x, thumbY, 4f, thumbLen, 2f, GRAY_400_60);
    }

    /* ===== 数据 ===== */

    private List<Module> visibleModules(String query) {
        List<Module> result = new ArrayList<>();
        Category cat = Category.values()[selectedCat];
        for (Module module : instance.getModuleManager().getModuleMap().values()) {
            if (module.isHidden()) continue;
            if (!query.isEmpty()) {
                boolean matchModule = module.getName().toLowerCase(Locale.ROOT).contains(query);
                boolean matchValue = module.getValues().stream()
                        .anyMatch(v -> v.getName().toLowerCase(Locale.ROOT).contains(query));
                if (!matchModule && !matchValue) continue;
            } else if (module.getCategory() != cat) {
                continue;
            }
            result.add(module);
        }
        // ConfigCore.sortMods：收藏置顶，再按名称排序
        result.sort((a, b) -> {
            boolean fa = favoriteMods.contains(a.getName());
            boolean fb = favoriteMods.contains(b.getName());
            if (fa != fb) return fa ? -1 : 1;
            return a.getName().compareToIgnoreCase(b.getName());
        });
        return result;
    }

    private static String keyName(Module module) {
        int key = module.getKey();
        if (key <= 0) return "NONE";
        String name = GLFW.glfwGetKeyName(key, 0);
        if (name != null) return name.toUpperCase(Locale.ROOT);
        return switch (key) {
            case GLFW.GLFW_KEY_RIGHT_SHIFT -> "RSHIFT";
            case GLFW.GLFW_KEY_LEFT_SHIFT -> "LSHIFT";
            case GLFW.GLFW_KEY_RIGHT_CONTROL -> "RCTRL";
            case GLFW.GLFW_KEY_LEFT_CONTROL -> "LCTRL";
            case GLFW.GLFW_KEY_SPACE -> "SPACE";
            default -> "KEY_" + key;
        };
    }

    private static String formatNumber(float v) {
        if (Math.abs(v - Math.round(v)) < 0.001f) return String.valueOf(Math.round(v));
        return String.format(Locale.ROOT, "%.1f", v);
    }

    private static int withAlpha(int color, float alpha) {
        return (color & 0x00FFFFFF) | ((int) (Math.min(1f, Math.max(0f, alpha)) * 255f) << 24);
    }

    /** NanoVG drawText 为 NVG_ALIGN_LEFT|MIDDLE（y=垂直中心）；Skia drawString 为 baseline，
     *  按 capHeight 换算：baseline = cy + capHeight/2（与 SkiaRenderer.drawCenteredString 同公式） */
    private static void drawStringVC(Canvas canvas, String text, float x, float cy, Font f, int color) {
        if (f == null) return;
        SkiaRenderer.drawString(canvas, text, x, cy + f.getMetrics().getCapHeight() / 2f, f, color);
    }

    private HitZone findZone(Hit hit) {
        for (HitZone zone : hits) {
            if (zone.hit().equals(hit)) return zone;
        }
        return null;
    }

    /* ===== 描边辅助 ===== */

    private static void strokeRRect(Canvas canvas, float x, float y, float w, float h, float r, int color, float stroke) {
        try (Paint p = new Paint()) {
            p.setAntiAlias(true);
            p.setColor(color);
            p.setMode(io.github.humbleui.skija.PaintMode.STROKE);
            p.setStrokeWidth(stroke);
            canvas.drawRRect(io.github.humbleui.types.RRect.makeXYWH(x, y, w, h, r), p);
        }
    }

    /* ===== 事件 ===== */

    @Override
    public boolean mouseClicked(Click click, boolean bl) {
        double dmx = toDesignX(click.x());
        double dmy = toDesignY(click.y());
        int button = click.button();

        // Music 页内部交互优先（搜索框/歌曲行/控制条）
        if (button == 0 && navPage == NavPage.MUSIC && openModule == null
                && com.eastern.ui.oneconfig.music.MusicPlayerPage.mouseClicked(dmx, dmy, button)) {
            return true;
        }

        if (button == 0) {
            // 弹出层优先
            if (openDropdown != null || openColor != null) {
                for (int i = hits.size() - 1; i >= 0; i--) {
                    HitZone zone = hits.get(i);
                    if (!zone.contains(dmx, dmy)) continue;
                    if (zone.hit() instanceof Hit.DropdownItem di) {
                        di.value().setValue(di.option());
                        openDropdown = null;
                        dropdownScroll = 0f;
                        return true;
                    }
                    if (zone.hit() instanceof Hit.ColorSlider cs) {
                        dragColor = cs.value();
                        dragColorChannel = cs.channel();
                        applyColorSlider(dmx, cs);
                        return true;
                    }
                    if (zone.hit() instanceof Hit.ColorSV sv) {
                        dragColor = sv.value();
                        dragSV = true;
                        applyColorSV(dmx, dmy, sv.value());
                        return true;
                    }
                }
                openDropdown = null;
                openColor = null;
                return true;
            }

            for (int i = hits.size() - 1; i >= 0; i--) {
                HitZone zone = hits.get(i);
                if (!zone.contains(dmx, dmy)) continue;
                Hit hit = zone.hit();

                if (hit instanceof Hit.Close) {
                    close();
                    return true;
                } else if (hit instanceof Hit.Back) {
                    navigateBack();
                    return true;
                } else if (hit instanceof Hit.CatButton cb) {
                    selectedCat = cb.index();
                    if (openModule != null || navPage != NavPage.NONE) {
                        navPage = NavPage.NONE;
                        switchPage(null);
                    }
                    resetGridScroll();
                    return true;
                } else if (hit instanceof Hit.NavPreferences) {
                    ClickGui clickGui = (ClickGui) instance.getModuleManager().getModule(ClickGui.class);
                    if (clickGui != null) {
                        switchPage(clickGui);
                        navPage = NavPage.PREFS;
                        resetSettingsScroll();
                    }
                    return true;
                } else if (hit instanceof Hit.NavCredits) {
                    if (navPage != NavPage.CREDITS) {
                        navPage = NavPage.CREDITS;
                        switchPage(null);
                        resetSettingsScroll();
                    }
                    return true;
                } else if (hit instanceof Hit.NavConfigs) {
                    if (navPage != NavPage.CONFIGS) {
                        navPage = NavPage.CONFIGS;
                        switchPage(null);
                        resetSettingsScroll();
                    }
                    return true;
                } else if (hit instanceof Hit.NavMusic) {
                    if (navPage != NavPage.MUSIC) {
                        navPage = NavPage.MUSIC;
                        switchPage(null);
                        resetSettingsScroll();
                    }
                    return true;
                } else if (hit instanceof Hit.ConfigInput) {
                    configsInputFocus = true;
                    searchFocused = false;
                    focusText = null;
                    return true;
                } else if (hit instanceof Hit.ConfigSave) {
                    saveProfileFromInput();
                    return true;
                } else if (hit instanceof Hit.ConfigLoad cl) {
                    new ModuleConfig(cl.name()).load();
                    return true;
                } else if (hit instanceof Hit.ConfigDelete cd) {
                    deleteProfile(cd.name());
                    return true;
                } else if (hit instanceof Hit.EditHud) {
                    mc.setScreen(new HUDDesignerScreen());
                    return true;
                } else if (hit instanceof Hit.SearchBox) {
                    searchFocused = true;
                    focusText = null;
                    return true;
                } else if (hit instanceof Hit.Card card) {
                    // HUD 模块不在 ClickGUI 内设置：卡片点击直接进 EditHUD（右键框/cog 打开设置面板）
                    if (card.module() instanceof HUDModule) {
                        mc.setScreen(new HUDDesignerScreen());
                        return true;
                    }
                    switchPage(card.module());
                    resetSettingsScroll();
                    return true;
                } else if (hit instanceof Hit.CardToggle mt) {
                    mt.module().toggle();
                    return true;
                } else if (hit instanceof Hit.Favorite fav) {
                    String name = fav.module().getName();
                    if (!favoriteMods.remove(name)) favoriteMods.add(name);
                    return true;
                } else if (hit instanceof Hit.Keybind kb) {
                    bindModule = bindModule == kb.module() ? null : kb.module();
                    return true;
                } else if (hit instanceof Hit.Switch sw) {
                    sw.value().toggle();
                    return true;
                } else if (hit instanceof Hit.ModuleSwitch ms) {
                    ms.module().toggle();
                    return true;
                } else if (hit instanceof Hit.Slider sl) {
                    dragNumber = sl.value();
                    applySlider(dmx, sl.value());
                    return true;
                } else if (hit instanceof Hit.StepperUp su) {
                    su.value().setValue(Math.min(su.value().getMax(), su.value().getValue() + su.value().getInc()));
                    return true;
                } else if (hit instanceof Hit.StepperDown sd) {
                    sd.value().setValue(Math.max(sd.value().getMin(), sd.value().getValue() - sd.value().getInc()));
                    return true;
                } else if (hit instanceof Hit.Dropdown dd) {
                    openDropdown = openDropdown == dd.value() ? null : dd.value();
                    dropdownQuery = "";
                    dropdownScroll = 0f;
                    return true;
                } else if (hit instanceof Hit.ColorWell cw) {
                    openColor = openColor == cw.value() ? null : cw.value();
                    return true;
                } else if (hit instanceof Hit.TextField tf) {
                    focusText = tf.value();
                    searchFocused = false;
                    return true;
                }
            }

            searchFocused = false;
            focusText = null;
            bindModule = null;
            configsInputFocus = false;
        }

        return super.mouseClicked(click, bl);
    }

    private void switchPage(Module target) {
        prevModule = openModule;
        prevNavPage = navPage;
        openModule = target;
        pageAnimBack = target == null && navPage == NavPage.NONE;
        pageAnimation.setValue(0f);
        pageAnimation.animate(1f);
    }

    private void navigateBack() {
        if (openModule != null || navPage != NavPage.NONE) {
            navPage = NavPage.NONE;
            switchPage(null);
        }
    }

    private void resetGridScroll() {
        gridScrollAnim.setValue(0f);
        gridScroll = 0f;
    }

    private void resetSettingsScroll() {
        settingsScrollAnim.setValue(0f);
        settingsScroll = 0f;
    }

    @Override
    public boolean mouseReleased(Click click) {
        dragNumber = null;
        dragColor = null;
        dragSV = false;
        com.eastern.ui.oneconfig.music.MusicPlayerPage.mouseReleased();
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        float delta = (float) verticalAmount * 40f;
        if (openDropdown != null) {
            float max = Math.max(0f, openDropdown.getModes().length * 32f + 8f - 328f);
            dropdownScroll = Math.max(0f, Math.min(max, dropdownScroll - delta));
            return true;
        }
        // Music 页列表滚动（设计坐标换算）
        if (navPage == NavPage.MUSIC && openModule == null) {
            double mdx = toDesignX(mouseX);
            double mdy = toDesignY(mouseY);
            if (com.eastern.ui.oneconfig.music.MusicPlayerPage.mouseScrolled(mdx, mdy, verticalAmount)) {
                return true;
            }
        }
        if (openModule != null) {
            float max = Math.max(0f, settingsContentH - CONTENT_H);
            float target = clampScroll(settingsScrollAnim.getValue() + delta, max);
            settingsScrollAnim.animate(target);
        } else {
            float max = Math.max(0f, modsContentH - CONTENT_H);
            float target = clampScroll(gridScrollAnim.getValue() + delta, max);
            gridScrollAnim.animate(target);
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    /** Page.java：scrollTarget ∈ [728-size, 0] */
    private float clampScroll(float value, float max) {
        if (value > 0f) return 0f;
        if (value < -max) return -max;
        return value;
    }

    @Override
    public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        if (click.button() == 0) {
            double dmx = toDesignX(click.x());
            double dmy = toDesignY(click.y());
            // Music 页进度/音量拖拽
            if (com.eastern.ui.oneconfig.music.MusicPlayerPage.mouseDragged(dmx, dmy)) {
                return true;
            }
            if (dragNumber != null) {
                applySlider(dmx, dragNumber);
                return true;
            }
            if (dragSV && dragColor != null) {
                applyColorSV(dmx, dmy, dragColor);
                return true;
            }
            if (dragColor != null) {
                applyColorSlider(dmx, new Hit.ColorSlider(dragColor, dragColorChannel));
                return true;
            }
        }
        return super.mouseDragged(click, deltaX, deltaY);
    }

    private void applySlider(double dmx, NumberValue value) {
        HitZone zone = findZone(new Hit.Slider(value));
        if (zone == null) return;
        float ratio = (float) ((dmx - zone.x()) / SLIDER_W);
        ratio = Math.min(1f, Math.max(0f, ratio));
        float raw = value.getMin() + ratio * (value.getMax() - value.getMin());
        float snapped = Math.round(raw / value.getInc()) * value.getInc();
        value.setValue(Math.min(value.getMax(), Math.max(value.getMin(), snapped)));
    }

    private void applyColorSlider(double dmx, Hit.ColorSlider cs) {
        HitZone zone = findZone(cs);
        if (zone == null) return;
        float ratio = (float) ((dmx - zone.x()) / Math.max(1f, zone.w()));
        ratio = Math.min(1f, Math.max(0f, ratio));
        float[] hsb = {cs.value().getHue(), cs.value().getSaturation(), cs.value().getBrightness()};
        hsb[cs.channel()] = ratio;
        cs.value().setHSB(hsb[0], hsb[1], hsb[2]);
    }

    private void applyColorSV(double dmx, double dmy, ColorValue value) {
        HitZone zone = findZone(new Hit.ColorSV(value));
        if (zone == null) return;
        float s = (float) ((dmx - zone.x()) / zone.w());
        float b = 1f - (float) ((dmy - zone.y()) / zone.h());
        value.setHSB(value.getHue(), Math.min(1f, Math.max(0f, s)), Math.min(1f, Math.max(0f, b)));
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();

        // Music 页搜索框输入（focus 时吞键）
        if (com.eastern.ui.oneconfig.music.MusicPlayerPage.keyPressed(key)) {
            return true;
        }

        if (bindModule != null) {
            // ESC / DELETE / BACKSPACE 一律解绑为 NONE（绑定中无取消保留原键的行为）
            if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE) {
                bindModule.setKey(-1);
            } else {
                bindModule.setKey(key);
            }
            bindModule = null;
            return true;
        }

        if (searchFocused) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                if (!searchQuery.isEmpty()) {
                    searchQuery = "";
                    return true;
                }
                searchFocused = false;
                return true;
            }
            if (key == GLFW.GLFW_KEY_BACKSPACE) {
                if (!searchQuery.isEmpty()) {
                    searchQuery = searchQuery.substring(0, searchQuery.length() - 1);
                }
                return true;
            }
        } else if (openDropdown != null) {
            // 下拉展开时输入搜索（ConfigDropdown.keyTyped）
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                openDropdown = null;
                return true;
            }
            if (key == GLFW.GLFW_KEY_BACKSPACE) {
                if (!dropdownQuery.isEmpty()) {
                    dropdownQuery = dropdownQuery.substring(0, dropdownQuery.length() - 1);
                }
                return true;
            }
        } else if (focusText != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                focusText = null;
                return true;
            }
            if (key == GLFW.GLFW_KEY_BACKSPACE) {
                String v = focusText.getValue();
                if (!v.isEmpty()) focusText.setValue(v.substring(0, v.length() - 1));
                return true;
            }
        } else if (configsInputFocus) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                configsInputFocus = false;
                return true;
            }
            if (key == GLFW.GLFW_KEY_BACKSPACE) {
                if (!configsInput.isEmpty()) {
                    configsInput = configsInput.substring(0, configsInput.length() - 1);
                }
                return true;
            }
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                saveProfileFromInput();
                return true;
            }
        } else if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (openModule != null || navPage != NavPage.NONE) {
                navigateBack();
                return true;
            }
            close();
            return true;
        }

        return super.keyPressed(input);
    }

    @Override
    public boolean charTyped(CharInput input) {
        int codepoint = input.codepoint();
        if (codepoint == 0 || !input.isValidChar()) return super.charTyped(input);
        if (codepoint >= Character.MIN_SURROGATE && codepoint <= Character.MAX_SURROGATE) return super.charTyped(input);
        String ch = Character.toString(codepoint);

        // Music 页搜索框字符输入
        if (com.eastern.ui.oneconfig.music.MusicPlayerPage.charTyped(codepoint)) {
            return true;
        }

        if (searchFocused) {
            searchQuery += ch;
            return true;
        }
        if (openDropdown != null) {
            dropdownQuery += ch;
            dropdownScroll = 0f;
            return true;
        }
        if (focusText != null) {
            focusText.setValue(focusText.getValue() + ch);
            return true;
        }
        if (configsInputFocus) {
            configsInput += ch;
            return true;
        }
        return super.charTyped(input);
    }

    /* ===== 坐标变换（getScaleFactor + 打开缩放） ===== */

    private float winX, winY, uiScale = 1f;

    /** 输入为 GUI scaled 坐标（click.x() / mouse.getX()/scale），先转 framebuffer 物理像素再反变换到设计坐标 */
    private double toDesignX(double mxScaled) {
        float total = uiScale * (0.9f + 0.1f * openAnimation.getValue());
        double mx = mxScaled * (float) mc.getWindow().getScaleFactor();
        return (mx - winX) / Math.max(0.0001f, total) + WIN_W / 2f;
    }

    private double toDesignY(double myScaled) {
        float total = uiScale * (0.9f + 0.1f * openAnimation.getValue());
        double my = myScaled * (float) mc.getWindow().getScaleFactor();
        return (my - winY) / Math.max(0.0001f, total) + WIN_H / 2f;
    }
}
