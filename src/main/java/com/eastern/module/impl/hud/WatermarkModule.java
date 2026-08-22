package com.eastern.module.impl.hud;

import com.eastern.Eastern;
import com.eastern.event.EventBus;
import com.eastern.event.impl.RenderSkiaEvent;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.module.value.impl.ColorValue;
import com.eastern.module.value.impl.ModeValue;
import com.eastern.module.value.impl.NumberValue;
import com.eastern.module.value.impl.StringValue;
import com.eastern.ui.oneconfig.OneConfigIcon;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.render.NitroTheme;
import com.eastern.util.skia.BlurUtil;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.ClipMode;
import io.github.humbleui.skija.Image;
import io.github.humbleui.skija.ImageFilter;
import io.github.humbleui.skija.FilterTileMode;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.Surface;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.PlayerListEntry;

import java.awt.Color;
import java.util.List;
import java.util.function.Consumer;

/**
 * Watermark HUD —— 纯色背景版（用户定制规格）。
 * <p>
 * - 无竖条、无 shadow（Shadow 默认关，可在 EditHUD 设置中开启）
 * - 纯色背景：颜色 / 透明度可调；Blur 半径可调（0 = 完全纯色）
 * - 大小：Scale 50%~200% 滑条（与 EditHUD 滚轮双向同步）
 * - 布局：logo + EASTERN SemiBold + 可选 version/fps/ping 段
 * - 坐标：bottom-anchor（基类约定 originY = 框底，内容 [-H,0] 向上画）
 */
public class WatermarkModule extends HUDModule {

    // ========== 设置 ==========
    public final ModeValue style = new ModeValue("Style", "Eastern", "Eastern", "Southside", "Nitro");
    // Eastern 样式设置（Southside 无额外设置，几何照抄原版）
    public final BoolValue showVersion = new BoolValue("Show Version", true, () -> style.is("Eastern"));
    public final BoolValue showFps = new BoolValue("Show FPS", true, () -> style.is("Eastern"));
    public final BoolValue showPing = new BoolValue("Show Ping", true, () -> style.is("Eastern"));
    public final ColorValue bgColor = new ColorValue("Background Color", new Color(0x18, 0x1B, 0x21), () -> style.is("Eastern"));
    public final NumberValue opacity = new NumberValue("Opacity", 80F, 0F, 100F, 1F, () -> style.is("Eastern"));
    public final NumberValue scalePct = new NumberValue("Scale", 100F, 50F, 200F, 5F);
    /**
     * Nitro 设置项（Nitro Watermark.java 1:1）：Mode 默认 "Icon"（Nitro defaultValue("Icon")）。
     * Test 模式 = Lottie 动画（skija skottie 模块，hello.json 500×500@120fps 自包含无外部引用）。
     */
    public final ModeValue nitroMode = new ModeValue("Mode", "Icon",
            () -> style.is("Nitro"), "Icon", "Text", "Russian", "Anby", "Test", "Adjust");
    public final BoolValue nitroShadow = new BoolValue("Shadow", false,
            () -> style.is("Nitro") && nitroMode.is("Russian"));
    /** Russian 段开关（logo 条 Version；info 条 FPS/Time/User，U 图标 = icons.ttf NICO 用户图标） */
    public final BoolValue nitroShowVersion = new BoolValue("Show Version", true,
            () -> style.is("Nitro") && nitroMode.is("Russian"));
    public final BoolValue nitroShowFps = new BoolValue("Show FPS", true,
            () -> style.is("Nitro") && nitroMode.is("Russian"));
    public final BoolValue nitroShowTime = new BoolValue("Show Time", true,
            () -> style.is("Nitro") && nitroMode.is("Russian"));
    public final BoolValue nitroShowUser = new BoolValue("Show User", true,
            () -> style.is("Nitro") && nitroMode.is("Russian"));
    public final StringValue clientName = new StringValue("Client Name", "Nitro",
            () -> style.is("Nitro") && nitroMode.is("Text"));

    // ========== 比例常量（Eastern） ==========
    private static final float FONT_SIZE = 12f;
    private static final float H = 30f;             // 胶囊高
    private static final float PAD_X = 10f;         // 水平 padding
    private static final float LOGO = 20f;          // logo 20x20
    private static final float LOGO_GAP = 7f;       // logo-名字间距
    private static final float SEG_GAP = 6f;        // 分隔符两侧间距
    private static final float RADIUS = 8f;

    // ========== Southside WatermarkHud 照抄规格 ==========
    // 原版几何（scale=1，height = 10px 字高 ≈13，胶囊无圆角，logo 悬浮胶囊左外）：
    //   drawDropShadow(x, y, w, h, blur=10, spread=5, Color(0,0,0,127))     外投影
    //   drawRoundedRect(x, y, w, h, Color(0,0,0,100), 5)                    黑底（实际视觉方角）
    //   drawRoundedRect(x+5, y+2.5, 1, h-5, WHITE) + drawDropShadow(白, blur=3, spread=0.5)
    //   drawSvg(20x20, logoX = x + (w-tw)/2 + 3 - 17.5 → x-14.5)            logo 突出条外
    //   drawRawText(name, x + (w-tw)/2 + 3 + 2.5, y+1, 10px, WHITE)
    // 框内平移（+14.5, +4.5）让 EditHUD 框圈住溢出的 logo：logo 在框原点，胶囊在 (14.5, 4.5)
    private static final float SS_H = 20f;            // 框高 = logo 20x20（原版 logo 上下溢出胶囊）
    private static final float SS_FONT = 10f;         // Southside 10px
    private static final float SS_LOGO_OVERHANG = 14.5f;  // logo 悬浮胶囊左侧量（原版公式 x-14.5）
    private static final float SS_SHADOW_SIGMA = 5f;  // OneConfig blur 10 → sigma 10/2
    private static final float SS_SHADOW_SPREAD = 5f;
    private static final int SS_SHADOW_COLOR = 0x7F000000;   // (0,0,0,127)
    private static final int SS_BG = 0x64000000;            // (0,0,0,100)
    private static final float SS_GLOW_SIGMA = 1.5f;  // 竖条辉光 blur 3 → sigma 3/2
    private static final float SS_GLOW_SPREAD = 0.5f;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int WHITE_60 = 0x99FFFFFF;
    private static final int WHITE_40 = 0x66FFFFFF;
    private static final float SHADOW_SPREAD = 2f;

    // ========== Nitro Watermark 照抄规格（Nitro render/Watermark.java） ==========
    private static final float NITRO_H = 20f;          // Russian 条高（Nitro height = 20）
    private static final float NITRO_LOGO_R = 6f;      // logo squircle 圆角
    private static final float NITRO_INFO_R = 4f;      // info squircle 圆角
    private static final float NITRO_GAP = 10f;        // logo 条→info 条间距（Nitro typeWidth + 10f）
    private static final float NITRO_MAIN_SIZE = 18f;  // FontSet.MISANS 18
    private static final float NITRO_LOGO_SIZE = 26f;  // FontSet.NITRO_ICON 26（nitro-icon.ttf "N" logo 字形）
    private static final float NITRO_INFO_ICON_SIZE = 18f; // FontSet.NICO 18（icons.ttf：F=FPS图标 O=时钟图标）
    private static final float NITRO_ICON_SIZE = 80f;  // Icon 模式 NITRO_ICON 80px 大 logo
    private static final float NITRO_TEXT_SIZE = 30f;  // Text 模式 FontSet.BOREL 30
    private static final float NITRO_ADJUST_SIZE = 22f;// Adjust 模式 FontSet.VERDANA 22
    private static final float NITRO_ANBY_SIZE = 64f;  // Anby 模式头像 64×64（Nitro drawSquircle(8,8,64,64,12)）
    private static final float NITRO_ANBY_R = 12f;     // Anby squircle 圆角
    private static final int NITRO_GRAY = 0xFF808080;  // Color.GRAY（" | " 分隔符）

    /**
     * Nitro SkiaFontRenderer 等价字体获取：实际渲染字号 = 参数 × 0.5。
     * <p>
     * 依据（SkiaFontRenderer 源码缺失，几何交叉验证）：
     * - Scoreboard lineHeight=10 配 18 号字（真实 18px 的 MiSans 行高≈25px 必重叠 → 9px 才放得下）
     * - ModuleList 行高 10-15 配字号 16-26（26 真实 px capHeight≈18px > 行高 10 → ×0.5=13px 合理）
     * - Watermark 条高 20 配 NITRO_ICON 26（×0.5=13px 在 20px 条内居中）
     * - MINECRAFT 18 → 9px = MC 原生字号
     */
    private static io.github.humbleui.skija.Font nitroFont(String name, float size) {
        return SkiaFontManager.getFont(name, size * 0.5f);
    }

    private final Consumer<RenderSkiaEvent> renderListener = this::onRender;

    public WatermarkModule() {
        super("Watermark", "Displays client name, version and stats.", 0.01f, 0.04f);
        // Nitro 样式：设置项完全用 Nitro 的，隐藏基类 Eastern 通用设置；
        // 例外：Russian 模式开放基类 Blur/Blur Radius（用户要求的 backdrop blur 开关与调节）
        baseSettingsVisible = () -> !style.is("Nitro") || nitroMode.is("Russian");
    }

    @Override
    public float getScale() {
        return Math.max(0.5f, Math.min(2f, scalePct.getValue() / 100f));
    }

    @Override
    public void setScale(float scale) {
        super.setScale(scale);
        scalePct.setValue(scale * 100f);
    }

    @Override
    public void onEnable() {
        EventBus.INSTANCE.subscribe(RenderSkiaEvent.class, renderListener);
    }

    @Override
    public void onDisable() {
        EventBus.INSTANCE.unsubscribe(RenderSkiaEvent.class, renderListener);
    }

    // ========== 数据段 ==========

    private static String fpsText() {
        return MinecraftClient.getInstance().getCurrentFps() + " FPS";
    }

    private static String pingText(MinecraftClient client) {
        try {
            ClientPlayNetworkHandler handler = client.getNetworkHandler();
            if (handler != null && client.player != null) {
                PlayerListEntry entry = handler.getPlayerListEntry(client.player.getUuid());
                if (entry != null) return entry.getLatency() + "ms";
            }
        } catch (Throwable ignored) {
        }
        return "--ms";
    }

    // ========== 尺寸（实际渲染 / EditHUD 框一致） ==========

    private boolean isSouthside() {
        return style.is("Southside");
    }

    private boolean isNitro() {
        return style.is("Nitro");
    }

    // ========== Nitro 尺寸（Nitro 布局公式） ==========

    /** Russian 段文本（info 条动态段：图标字符 + 文本） */
    private record NitroInfoSegment(String iconChar, String text) {}

    /**
     * Russian info 条可见段列表（User/FPS/Time 按开关过滤，User 恒第一个）。
     * 图标 = icons.ttf (NICO) 实测字形：M=骷髅头(用户)、F=仪表(FPS)、O=时钟(Time)
     */
    private List<NitroInfoSegment> nitroInfoSegments() {
        List<NitroInfoSegment> segments = new java.util.ArrayList<>();
        if (nitroShowUser.getValue()) {
            String user = mc.player != null ? mc.player.getName().getString() : "Player";
            segments.add(new NitroInfoSegment("M", user));
        }
        if (nitroShowFps.getValue()) {
            segments.add(new NitroInfoSegment("F", MinecraftClient.getInstance().getCurrentFps() + " FPS"));
        }
        if (nitroShowTime.getValue()) {
            segments.add(new NitroInfoSegment("O", java.time.LocalDateTime.now()
                    .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss"))));
        }
        return segments;
    }

    /**
     * Nitro Russian 宽度（Nitro 公式 + 段开关扩展）：
     * logo 条 = 6 + N宽 + [6 + " | "宽 + version宽]（Version 开）+ 6；
     * info 条 = 6 + Σ(图标宽 + 4 + 文字宽) + 段间(" | "宽 + 2) + 2（Nitro 尾部余量）
     */
    private float computeNitroRussianWidth() {
        io.github.humbleui.skija.Font main = nitroFont("nitro-misans", NITRO_MAIN_SIZE);
        io.github.humbleui.skija.Font logo = nitroFont("nitro-icon", NITRO_LOGO_SIZE);
        io.github.humbleui.skija.Font icon = nitroFont("nitro-nico", NITRO_INFO_ICON_SIZE);
        if (main == null || logo == null) return 160f;

        float qWidth = SkiaRenderer.getStringWidth("N", logo);
        float separatorWidth = SkiaRenderer.getStringWidth(" | ", main);
        float logoWidth = nitroShowVersion.getValue()
                ? qWidth + 6f + separatorWidth + SkiaRenderer.getStringWidth(Eastern.version, main) + 6f
                : qWidth + 6f + 6f;

        float infoWidth = 6f;
        boolean first = true;
        for (NitroInfoSegment seg : nitroInfoSegments()) {
            if (!first) infoWidth += separatorWidth + 2f;
            infoWidth += (icon != null ? SkiaRenderer.getStringWidth(seg.iconChar(), icon) : 0f)
                    + 4f + SkiaRenderer.getStringWidth(seg.text(), main);
            first = false;
        }
        infoWidth += 2f;   // Nitro 尾部余量
        return logoWidth + NITRO_GAP + infoWidth;
    }

    private float computeNitroWidth() {
        return switch (nitroMode.getValue()) {
            case "Icon" -> NITRO_ICON_SIZE * 0.5f + 20f;
            case "Text" -> {
                io.github.humbleui.skija.Font f = nitroFont("nitro-borel", NITRO_TEXT_SIZE);
                yield f != null ? SkiaRenderer.getStringWidth(clientName.getValue().toLowerCase(), f) + 20f : 120f;
            }
            case "Anby" -> NITRO_ANBY_SIZE;
            case "Test" -> {
                io.github.humbleui.skija.skottie.Animation a = nitroTestAnimation();
                yield a != null ? a.getWidth() : 100f;
            }
            case "Adjust" -> {
                io.github.humbleui.skija.Font f = nitroFont("nitro-verdana", NITRO_ADJUST_SIZE);
                yield f != null ? SkiaRenderer.getStringWidth("Nitro", f) + 4f : 100f;
            }
            default -> computeNitroRussianWidth();
        };
    }

    private float computeNitroHeight() {
        return switch (nitroMode.getValue()) {
            case "Icon" -> NITRO_ICON_SIZE * 0.5f + 20f;
            case "Text" -> NITRO_TEXT_SIZE * 0.5f + 14f;
            case "Anby" -> NITRO_ANBY_SIZE;
            case "Test" -> {
                io.github.humbleui.skija.skottie.Animation a = nitroTestAnimation();
                yield a != null ? a.getHeight() : 100f;
            }
            case "Adjust" -> NITRO_ADJUST_SIZE * 0.5f + 8f;
            default -> NITRO_H;
        };
    }

    private float computeWidth() {
        if (isNitro()) {
            return computeNitroWidth();
        }
        if (isSouthside()) {
            // 原版：胶囊内 左5 + 竖条1 + 间隙2.5 + 名字 + 右3.5；框宽再 + logo 左侧悬浮 14.5
            var font = SkiaFontManager.getInterSemiBold(SS_FONT);
            if (font == null) return 90f;
            float capsuleW = 5f + 1f + 2.5f + SkiaRenderer.getStringWidth("EASTERN", font) + 3.5f;
            return SS_LOGO_OVERHANG + capsuleW;
        }
        var font = SkiaFontManager.getInterSemiBold(FONT_SIZE);
        var fontR = SkiaFontManager.getInterRegular(FONT_SIZE - 1.5f);
        if (font == null || fontR == null) return 90f;

        float w = PAD_X;                                    // 左 padding
        w += LOGO + LOGO_GAP;                               // logo + 间距
        w += SkiaRenderer.getStringWidth("EASTERN", font);  // 客户端名
        int segs = 0;
        if (showVersion.getValue()) { w += seg(segs++, fontR) + SkiaRenderer.getStringWidth(Eastern.version, fontR); }
        if (showFps.getValue()) { w += seg(segs++, fontR) + SkiaRenderer.getStringWidth(fpsText(), fontR); }
        if (showPing.getValue()) {
            MinecraftClient c = MinecraftClient.getInstance();
            w += seg(segs, fontR) + SkiaRenderer.getStringWidth(pingText(c), fontR);
        }
        return w + PAD_X;
    }

    /** 分隔符段宽（"·" + 两侧 gap）；首段前只留 gap */
    private static float seg(int index, io.github.humbleui.skija.Font fontR) {
        return index == 0 ? SEG_GAP + 3f
                : SEG_GAP + SkiaRenderer.getStringWidth("·", fontR) + SEG_GAP;
    }

    @Override
    public float getHudWidth() {
        return Math.max(50f, computeWidth() * getScale());
    }

    @Override
    public float getHudHeight() {
        if (isNitro()) {
            return computeNitroHeight() * getScale();
        }
        return (isSouthside() ? SS_H : H) * getScale();
    }

    // ========== 渲染 ==========

    private void onRender(RenderSkiaEvent event) {
        MinecraftClient client = event.client();
        if (client == null || client.getWindow() == null || client.player == null || client.world == null) return;
        if (client.currentScreen != null) {
            if (client.currentScreen instanceof com.eastern.ui.hud.HUDDesignerScreen) return;
            if (!(client.currentScreen instanceof net.minecraft.client.gui.screen.ChatScreen)
                    && !(client.currentScreen instanceof com.eastern.ui.clickgui.ClickGuiScreen)
                    && !(client.currentScreen instanceof com.eastern.ui.oneconfig.OneConfigStyleGuiScreen)) return;
        }

        float w = computeWidth();

        // bottom-anchor（基类约定）：originY = 框底，内容画 [-H, 0]
        float windowScale = (float) client.getWindow().getScaleFactor();
        float hudScale = getScale();
        float originX = getX(client.getWindow().getScaledWidth());
        float originY = getY(client.getWindow().getScaledHeight());

        // Southside：纯色背景，无 backdrop blur；Nitro 仅 Russian 开放 blur（基类 Blur 设置）
        boolean russianBlur = isNitro() && nitroMode.is("Russian") && isBlurEnabled();
        boolean wantBlur = (!isSouthside() && !isNitro() && isBlurEnabled()) || russianBlur;
        Surface surface = SkiaRenderer.getSurface();
        Image backdrop = wantBlur && surface != null
                ? BlurUtil.captureBackbuffer(surface.getWidth(), surface.getHeight()) : null;

        float hudH = isNitro() ? computeNitroHeight() : (isSouthside() ? SS_H : H);
        SkiaRenderer.render(canvas -> {
            canvas.save();
            canvas.scale(windowScale, windowScale);
            canvas.translate(originX, originY);
            canvas.scale(hudScale, hudScale);
            draw(canvas, 0f, -hudH, w, backdrop,
                    surface != null ? surface.getWidth() : 0, surface != null ? surface.getHeight() : 0, 1f);
            canvas.restore();
        });

        if (backdrop != null) backdrop.close();
    }

    /** 实际渲染与 EditHUD 预览共用（local 坐标系：yTop = 胶囊顶） */
    private void draw(Canvas canvas, float x, float yTop, float w,
                      Image backdrop, int fbW, int fbH, float alpha) {
        if (isNitro()) {
            drawNitro(canvas, x, yTop, alpha, backdrop, fbW, fbH);
            return;
        }
        if (isSouthside()) {
            drawSouthside(canvas, x, yTop, w, alpha);
            return;
        }
        drawEastern(canvas, x, yTop, w, backdrop, fbW, fbH, alpha);
    }

    /**
     * Nitro Watermark 移植（Nitro render/Watermark.java 布局公式照抄）。
     * <p>
     * 资源与降级说明（有据可依）：
     * - logo "N" 直接用 Nitro 的 nitro-icon.ttf（NITRO_ICON 字形按 logo 比例设计）
     * - Nitro FontSet.NICO 图标字体（F=FPS/O=时钟）源码包缺失 → info 条图标段降级为纯文字
     * - Nitro drawStringWithFade 无 color 参数 → 逐字符 Theme 渐变（getClientColor(字符索引) 流动色）
     * - Test 模式（Lottie 动画）依赖 skottie 模块跳过；Anby 模式（Nitro 作者头像）跳过
     * <p>
     * Nitro 字体 y 为 top 语义（SkiaFontRenderer），Eastern SkiaRenderer y 为 baseline，
     * 转换：baseline = top - font.getMetrics().getAscent()
     */
    private void drawNitro(Canvas canvas, float x, float yTop, float alpha,
                           Image backdrop, int fbW, int fbH) {
        switch (nitroMode.getValue()) {
            case "Icon" -> drawNitroIcon(canvas, x, yTop, alpha);
            case "Text" -> drawNitroText(canvas, x, yTop, alpha);
            case "Anby" -> drawNitroAnby(canvas, x, yTop, alpha);
            case "Test" -> drawNitroTest(canvas, x, yTop, alpha);
            case "Adjust" -> drawNitroAdjust(canvas, x, yTop, alpha);
            default -> drawNitroRussian(canvas, x, yTop, alpha, backdrop, fbW, fbH);
        }
    }

    /**
     * Nitro Russian 模式（Watermark.onRender2D Russian 分支逐行照抄）。
     * 关键位置公式：startY 从 8 开始，画完 "N" 后 +2.5 —— " | " 与 type 的 top 均为 14.5（相对条顶 6.5），
     * 比 "N"（top 12，相对 4）低 2.5px。
     */
    private void drawNitroRussian(Canvas canvas, float x, float yTop, float alpha,
                                  Image backdrop, int fbW, int fbH) {
        io.github.humbleui.skija.Font main = nitroFont("nitro-misans", NITRO_MAIN_SIZE);
        io.github.humbleui.skija.Font logo = nitroFont("nitro-icon", NITRO_LOGO_SIZE);
        io.github.humbleui.skija.Font icon = nitroFont("nitro-nico", NITRO_INFO_ICON_SIZE);
        if (main == null || logo == null) return;

        float qWidth = SkiaRenderer.getStringWidth("N", logo);
        float separatorWidth = SkiaRenderer.getStringWidth(" | ", main);
        float typeWidth = SkiaRenderer.getStringWidth(Eastern.version, main);
        float logoWidth = nitroShowVersion.getValue()
                ? qWidth + 6f + separatorWidth + typeWidth + 6f
                : qWidth + 6f + 6f;
        float height = NITRO_H;
        int clientColor = NitroTheme.getClientColor(1);
        int bg = SkiaRenderer.multiplyAlpha(NitroTheme.BG_COLOR, alpha);
        int shadowColor = SkiaRenderer.multiplyAlpha(NitroTheme.SHADOW_COLOR, alpha);
        java.util.function.Consumer<Paint> shadowFilter = nitroShadow.getValue()
                ? paint -> paint.setImageFilter(ImageFilter.makeDropShadow(0, 0, 6, 6, shadowColor))
                : null;

        // ---- info squircle 宽度预计算（blur 区域需要 logo+gap+info 的总范围）----
        List<NitroInfoSegment> segments = nitroInfoSegments();
        float infoX = x + logoWidth + NITRO_GAP;
        float infoWidth = 6f;
        boolean first = true;
        for (NitroInfoSegment seg : segments) {
            if (!first) infoWidth += separatorWidth + 2f;
            infoWidth += (icon != null ? SkiaRenderer.getStringWidth(seg.iconChar(), icon) : 0f)
                    + 4f + SkiaRenderer.getStringWidth(seg.text(), main);
            first = false;
        }
        infoWidth += 2f;

        // ---- backdrop blur（用户扩展：基类 Blur 开关 + Blur Radius 调节，
        //      画在两个 squircle 背景之下，clip 到各自圆角区域）----
        if (backdrop != null && fbW > 0 && fbH > 0 && alpha > 0.06f) {
            canvas.save();
            SkiaRenderer.clipSquircle(canvas, x, yTop, logoWidth, height, NITRO_LOGO_R, ClipMode.INTERSECT);
            SkiaRenderer.clipSquircle(canvas, infoX, yTop, infoWidth, height, NITRO_INFO_R, ClipMode.INTERSECT);
            BlurUtil.drawCapturedBackbuffer(canvas, backdrop, fbW, fbH, getBlurRadius(), alpha);
            canvas.restore();
        }

        // ---- logo squircle（Nitro: drawSquircle(startX, startY, logoWidth, height, 6, Theme.BG_COLOR)）----
        SkiaRenderer.drawSquircle(canvas, x, yTop, logoWidth, height, NITRO_LOGO_R, bg, shadowFilter);

        // ---- logo 文字（Nitro: startX+=6 画 "N"，startY+=4）----
        // N@13px 实测墨迹 bounds=[-7,0]（高7px）：iconTopToBaseline(yTop+4) → 墨迹[4,11] 中心7.5 vs 条中心10 偏上2.5px
        // → 改用 bounds 居中（与 info 条 F/O/M 图标同款公式），N 与右侧内容垂直中线对齐
        float textX = x + 6f;
        SkiaRenderer.drawString(canvas, "N", textX,
                iconBaselineCentered(logo, "N", yTop + height / 2f), logo,
                SkiaRenderer.multiplyAlpha(clientColor, alpha));
        textX += qWidth;
        if (nitroShowVersion.getValue()) {
            // " | " 和 type 同 top = 条顶+6.5（Nitro startY=14.5）
            float textBase = topToBaseline(main, yTop + 4f + 2.5f);
            SkiaRenderer.drawString(canvas, " | ", textX, textBase, main,
                    SkiaRenderer.multiplyAlpha(NITRO_GRAY, alpha));
            textX += separatorWidth;
            drawNitroFadeText(canvas, Eastern.version, textX, textBase, main, alpha);
        }

        // ---- info squircle（Nitro: startX = logoWidth + 10；宽度已在 blur 预计算段算出）----
        SkiaRenderer.drawSquircle(canvas, infoX, yTop, infoWidth, height, NITRO_INFO_R, bg, shadowFilter);

        // 垂直居中（Nitro: infoStartY = 8 + h/2 - halfHeight；iconStartY 同式按 icon 字体 halfHeight）。
        // 文字用 capHeight 居中；图标字体（icons.ttf 元数据缺失）用实测墨迹 bounds 居中 —— 与文字中线对齐
        float infoBase = yTop + height / 2f + main.getMetrics().getCapHeight() / 2f;

        // Nitro 绘制序列照抄 + 段化：[6]Σ([图标][4][文字][灰色" | "][+2])[2]
        // 段间画灰色 " | "（与 logo 条同款分隔符，Nitro 原版 info 条 fps 后即此写法）
        float ix = infoX + 6f;
        boolean segFirst = true;
        for (NitroInfoSegment seg : segments) {
            if (!segFirst) {
                SkiaRenderer.drawString(canvas, " | ", ix, infoBase, main,
                        SkiaRenderer.multiplyAlpha(NITRO_GRAY, alpha));
                ix += separatorWidth + 2f;
            }
            if (icon != null) {
                float iconBase = iconBaselineCentered(icon, seg.iconChar(), yTop + height / 2f);
                SkiaRenderer.drawString(canvas, seg.iconChar(), ix, iconBase, icon,
                        SkiaRenderer.multiplyAlpha(clientColor, alpha));   // 段图标（主题色）
                ix += SkiaRenderer.getStringWidth(seg.iconChar(), icon) + 4f;
            }
            SkiaRenderer.drawString(canvas, seg.text(), ix, infoBase, main,
                    SkiaRenderer.multiplyAlpha(WHITE, alpha));
            ix += SkiaRenderer.getStringWidth(seg.text(), main);
            segFirst = false;
        }
    }

    /** Nitro drawStringWithFade：无颜色参数 → 逐字符 Theme 流动渐变（getClientColor(字符索引)） */
    private static void drawNitroFadeText(Canvas canvas, String text, float x, float baseline,
                                          io.github.humbleui.skija.Font font, float alpha) {
        for (int i = 0; i < text.length(); i++) {
            String ch = String.valueOf(text.charAt(i));
            SkiaRenderer.drawString(canvas, ch, x, baseline, font,
                    SkiaRenderer.multiplyAlpha(NitroTheme.getClientColor(i), alpha));
            x += SkiaRenderer.getStringWidth(ch, font);
        }
    }

    // ===== Nitro Test 模式（Lottie 动画，Nitro Watermark Test 分支 1:1）=====

    private io.github.humbleui.skija.skottie.Animation nitroTestAnimation;
    private final io.github.humbleui.skija.sksg.InvalidationController nitroTestIc =
            new io.github.humbleui.skija.sksg.InvalidationController();

    /** hello.json 懒加载（classpath → buildFromString；自包含无外部引用，无需 FileResourceProvider） */
    private io.github.humbleui.skija.skottie.Animation nitroTestAnimation() {
        if (nitroTestAnimation != null) return nitroTestAnimation;
        try (java.io.InputStream is = getClass().getResourceAsStream("/assets/eastern/lottie/hello.json")) {
            if (is == null) return null;
            String json = new String(is.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            nitroTestAnimation = new io.github.humbleui.skija.skottie.AnimationBuilder(
                    io.github.humbleui.skija.skottie.AnimationBuilderFlag.DEFER_IMAGE_LOADING,
                    io.github.humbleui.skija.skottie.AnimationBuilderFlag.PREFER_EMBEDDED_FONTS)
                    .buildFromString(json);
            return nitroTestAnimation;
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * Nitro Test 模式：Lottie 循环播放 + 尺寸 debug 文字。
     * <p>
     * Nitro 原版画在屏幕中心（((sw-w)/2, (sh-h)/2) —— 调试代码）；
     * Eastern 适配为 HUD 框内原尺寸绘制（EditHUD 可拖动/缩放）。
     */
    private void drawNitroTest(Canvas canvas, float x, float yTop, float alpha) {
        io.github.humbleui.skija.skottie.Animation animation = nitroTestAnimation();
        if (animation == null) return;

        // Nitro: progress = (now % (1000*duration)) / (1000*duration) 循环
        float duration = animation.getDuration();
        float progress = duration > 0f
                ? (System.currentTimeMillis() % (long) (1000f * duration)) / (1000f * duration) : 0f;
        nitroTestIc.reset();
        animation.seek(progress, nitroTestIc);

        float w = animation.getWidth();
        float h = animation.getHeight();
        io.github.humbleui.types.Rect bounds = io.github.humbleui.types.Rect.makeXYWH(x, yTop, w, h);
        animation.render(canvas, bounds,
                io.github.humbleui.skija.skottie.RenderFlag.SKIP_TOP_LEVEL_ISOLATION);

        // Nitro debug 文字（屏幕 (10,10) → 框内 (x+10, yTop+10)）
        io.github.humbleui.skija.Font main = nitroFont("nitro-misans", NITRO_MAIN_SIZE);
        if (main != null) {
            SkiaRenderer.drawString(canvas, "w: " + w + ", h: " + h,
                    x + 10f, topToBaseline(main, yTop + 10f), main,
                    SkiaRenderer.multiplyAlpha(WHITE, alpha));
        }
    }

    /** Nitro Icon 模式：NITRO_ICON 80（×0.5=40px 实际）大 "N" + 主题流动色 + SOLID blur 10 辉光 */
    private void drawNitroIcon(Canvas canvas, float x, float yTop, float alpha) {
        io.github.humbleui.skija.Font logo = nitroFont("nitro-icon", NITRO_ICON_SIZE);
        if (logo == null) return;
        // Nitro: ColorUtil.fadeBetween(BEGIN, END, 400L) ≈ getClientColor(4)（400ms ≈ 4×110ms 索引偏移）
        int color = NitroTheme.getClientColor(4);
        try (Paint paint = new Paint()) {
            paint.setColor(SkiaRenderer.multiplyAlpha(color, alpha));
            paint.setAntiAlias(true);
            paint.setMaskFilter(io.github.humbleui.skija.MaskFilter.makeBlur(
                    io.github.humbleui.skija.FilterBlurMode.SOLID, 10f));
            canvas.drawString("N", x + 10f, iconTopToBaseline(logo, "N", yTop + 10f), logo, paint);
        }
    }

    /** Nitro Text 模式：BOREL 30（×0.5=15px 实际）小写客户端名 + OUTER blur 5 白色发光 */
    private void drawNitroText(Canvas canvas, float x, float yTop, float alpha) {
        io.github.humbleui.skija.Font font = nitroFont("nitro-borel", NITRO_TEXT_SIZE);
        if (font == null) return;
        String text = clientName.getValue().toLowerCase();
        float baseline = topToBaseline(font, yTop + 10f);
        try (Paint glow = new Paint()) {
            glow.setColor(SkiaRenderer.multiplyAlpha(WHITE, alpha));
            glow.setAntiAlias(true);
            glow.setMaskFilter(io.github.humbleui.skija.MaskFilter.makeBlur(
                    io.github.humbleui.skija.FilterBlurMode.OUTER, 5f));
            canvas.drawString(text, x + 10f, baseline, font, glow);
        }
        SkiaRenderer.drawString(canvas, text, x + 10f, baseline, font,
                SkiaRenderer.multiplyAlpha(WHITE, alpha));
    }

    /**
     * Nitro Anby 模式（Watermark Anby 分支 1:1）：
     * squircle(64×64, r=12) clip + anby.png 绘制（原图 312×312 → 64×64）+ blur 0.25 CLAMP。
     * Nitro 用 MC 贴图系统缓存 → Eastern 直接 Image.makeFromEncoded 解码 PNG（等价，无需注册贴图）。
     */
    private void drawNitroAnby(Canvas canvas, float x, float yTop, float alpha) {
        Image texture = anbyImage();
        if (texture == null) return;
        try (Paint paint = new Paint()) {
            paint.setAntiAlias(true);
            paint.setAlphaf(alpha);
            paint.setImageFilter(ImageFilter.makeBlur(0.25f, 0.25f, FilterTileMode.CLAMP));
            canvas.save();
            SkiaRenderer.clipSquircle(canvas, x, yTop, NITRO_ANBY_SIZE, NITRO_ANBY_SIZE, NITRO_ANBY_R, ClipMode.INTERSECT);
            canvas.drawImageRect(texture,
                    io.github.humbleui.types.Rect.makeXYWH(0f, 0f, 312f, 312f),
                    io.github.humbleui.types.Rect.makeXYWH(x, yTop, NITRO_ANBY_SIZE, NITRO_ANBY_SIZE),
                    new io.github.humbleui.skija.SamplingModeAnisotropic(30), paint, true);
            canvas.restore();
        }
    }

    /** anby.png 缓存（classpath 解码 → Skia Image） */
    private static Image anbyCache;

    private static Image anbyImage() {
        if (anbyCache != null && !anbyCache.isClosed()) return anbyCache;
        try (java.io.InputStream is = WatermarkModule.class
                .getResourceAsStream("/assets/eastern/image/anby.png")) {
            if (is == null) return null;
            anbyCache = Image.makeFromEncoded(is.readAllBytes());
            return anbyCache;
        } catch (Throwable t) {
            return null;
        }
    }

    /** Nitro Adjust 模式：VERDANA 22（×0.5=11px 实际）"N"（主题色）+ "itro"（白）+ 0.5px 阴影（Nitro 硬编码 "Nitro" 拆字） */
    private void drawNitroAdjust(Canvas canvas, float x, float yTop, float alpha) {
        io.github.humbleui.skija.Font font = nitroFont("nitro-verdana", NITRO_ADJUST_SIZE);
        if (font == null) return;
        String first = "N";
        String rest = "itro";
        float baseline = topToBaseline(font, yTop + 4f);
        int clientColor = NitroTheme.getClientColor(1);

        // drawStringWithShadow：(+0.5, +0.5) 偏移黑影 + 本体（Nitro: ("N", 2, 4) + ("itro", 2+N宽, 4)）
        SkiaRenderer.drawString(canvas, first, x + 2f + 0.5f, baseline + 0.5f, font,
                SkiaRenderer.multiplyAlpha(0xFF000000, alpha));
        SkiaRenderer.drawString(canvas, first, x + 2f, baseline, font,
                SkiaRenderer.multiplyAlpha(clientColor, alpha));

        float firstW = SkiaRenderer.getStringWidth(first, font);
        SkiaRenderer.drawString(canvas, rest, x + 2f + firstW + 0.5f, baseline + 0.5f, font,
                SkiaRenderer.multiplyAlpha(0xFF000000, alpha));
        SkiaRenderer.drawString(canvas, rest, x + 2f + firstW, baseline, font,
                SkiaRenderer.multiplyAlpha(WHITE, alpha));
    }

    /**
     * Nitro 字体 y 语义 → Eastern baseline 语义换算：baseline = y + capHeight。
     * <p>
     * 证据链（SkiaFontRenderer 源码缺失，公式反推）：
     * - Nitro ModuleList 垂直居中公式 y + height/2 - getHalfHeight()（halfHeight = getHeight()/2）
     *   ≡ Eastern 铁律 baseline = cy + capHeight/2（项目记忆）
     *   ⟹ Nitro getHeight() = capHeight ⟹ drawString 的 y = 大写字母顶（cap-top）
     * - 佐证：Russian "N"（top+4）与 " | "/type（top+6.5）按 cap-top 换算后共享同一条 baseline
     *   （capH(13px icon)≈9.4 vs capH(9px MiSans)≈6.5，差 2.9≈2.5px 偏移）——N 上探的 logo lockup 排版
     * - 之前误用 -ascent（含 MiSans ~1.06em 行距空白）→ 文字整体下移 ~3px（"字体往下移了"的根源）
     */
    private static float topToBaseline(io.github.humbleui.skija.Font font, float top) {
        return top + font.getMetrics().getCapHeight();
    }

    /**
     * 图标字体专用：Nitro y（字形墨迹顶）→ baseline。
     * icons.ttf / nitro-icon.ttf 的 Ascent/Descent/CapHeight 元数据实测全空（WPF GlyphTypeface 验证），
     * capHeight 换算对图标字体失效 → 用 skija measureText 实际墨迹 bounds：baseline = top - bounds.top（top ≤ 0）。
     */
    private static float iconTopToBaseline(io.github.humbleui.skija.Font font, String glyph, float top) {
        io.github.humbleui.types.Rect b = font.measureText(glyph);
        return top - b.getTop();
    }

    /**
     * 图标字体专用：字形墨迹 bounds 中心对齐 centerY。
     * Nitro iconStartY = center - iconFont.getHalfHeight()（字体级 halfHeight，F/O 共用一次计算）——
     * 图标字体元数据缺失时用 measureText("F") 实测 bounds 等价实现。
     */
    private static float iconBaselineCentered(io.github.humbleui.skija.Font font, String glyph, float centerY) {
        io.github.humbleui.types.Rect b = font.measureText(glyph);
        return centerY - (b.getTop() + b.getBottom()) / 2f;
    }

    /**
     * Southside WatermarkHud.draw 逐行照抄（NanoVG → Skia 映射，方角）：
     * <pre>
     *   height = lastTextHeight（10px 字高，≈13）—— 胶囊高 = 一行字高，logo 20x20 上下溢出
     *   drawDropShadow(x, y, w, h, blur 10, spread 5, (0,0,0,127))   外投影
     *   drawRoundedRect(x, y, w, h, (0,0,0,100))                     黑底胶囊（原版视觉方角）
     *   drawRoundedRect(x+5, y+2.5, 1, h-5, WHITE)                   左白竖条
     *   drawDropShadow(x+5, y+2.5, 1, h-5, blur 3, spread 0.5, WHITE) 竖条白色辉光（四周环绕）
     *   drawSvg(20x20, x + (w-tw)/2 + 3 - 17.5 = x-14.5)             logo 悬浮胶囊左外
     *   drawRawText(name, x + (w-tw)/2 + 3 + 2.5, y+1, 10px, WHITE)   客户端名（竖条右侧）
     * </pre>
     * 框内整体平移（+14.5, +4.5）让 EditHUD 框完整圈住溢出的 logo。
     */
    private void drawSouthside(Canvas canvas, float x, float yTop, float w, float alpha) {
        var font = SkiaFontManager.getInterSemiBold(SS_FONT);
        if (font == null) return;

        float th = font.getMetrics().getHeight();   // 原版 lastTextHeight（10px 行高 ≈13）
        float textW = SkiaRenderer.getStringWidth("EASTERN", font);
        float capsuleW = 5f + 1f + 2.5f + textW + 3.5f;

        // 框内平移：logo 在框原点，胶囊左缘 = 14.5（logo 悬浮量），垂直 4.5 让 logo 居中溢出
        float cx = x + SS_LOGO_OVERHANG, cy = yTop + 4.5f;

        // 1. 外投影：blur 10 / spread 5 / (0,0,0,127)（照抄；受基类 Shadow 开关控制）
        if (isShadowEnabled()) {
            try (Paint sp = new Paint()) {
                sp.setColor(SkiaRenderer.multiplyAlpha(SS_SHADOW_COLOR, alpha));
                sp.setImageFilter(ImageFilter.makeBlur(SS_SHADOW_SIGMA, SS_SHADOW_SIGMA, FilterTileMode.DECAL));
                canvas.save();
                canvas.clipRect(io.github.humbleui.types.Rect.makeXYWH(
                        cx - SS_SHADOW_SPREAD, cy - SS_SHADOW_SPREAD,
                        capsuleW + 2f * SS_SHADOW_SPREAD, th + 2f * SS_SHADOW_SPREAD), ClipMode.DIFFERENCE);
                canvas.drawRect(io.github.humbleui.types.Rect.makeXYWH(
                        cx - SS_SHADOW_SPREAD, cy - SS_SHADOW_SPREAD,
                        capsuleW + 2f * SS_SHADOW_SPREAD, th + 2f * SS_SHADOW_SPREAD), sp);
                canvas.restore();
            }
        }

        // 2. 黑底胶囊 (0,0,0,100) —— 原版视觉方角，drawRect
        SkiaRenderer.drawRect(canvas, cx, cy, capsuleW, th, SkiaRenderer.multiplyAlpha(SS_BG, alpha));

        // 3. 白竖条 (cx+5, cy+2.5, 1, th-5) + 白色辉光（blur 3 / spread 0.5，四周环绕，画在实体下层）
        float bx = cx + 5f, by = cy + 2.5f, bw = 1f, bh = th - 5f;
        try (Paint glow = new Paint()) {
            glow.setColor(SkiaRenderer.multiplyAlpha(WHITE, alpha));
            glow.setImageFilter(ImageFilter.makeBlur(SS_GLOW_SIGMA, SS_GLOW_SIGMA, FilterTileMode.DECAL));
            canvas.save();
            canvas.clipRect(io.github.humbleui.types.Rect.makeXYWH(
                    bx - SS_GLOW_SPREAD, by - SS_GLOW_SPREAD,
                    bw + 2f * SS_GLOW_SPREAD, bh + 2f * SS_GLOW_SPREAD), ClipMode.DIFFERENCE);
            canvas.drawRect(io.github.humbleui.types.Rect.makeXYWH(
                    bx - SS_GLOW_SPREAD, by - SS_GLOW_SPREAD,
                    bw + 2f * SS_GLOW_SPREAD, bh + 2f * SS_GLOW_SPREAD), glow);
            canvas.restore();
        }
        SkiaRenderer.drawRect(canvas, bx, by, bw, bh, SkiaRenderer.multiplyAlpha(WHITE, alpha));

        // 4. logo 20x20：框原点（= 原版胶囊左外 x-14.5, y-4.5 悬浮位）
        OneConfigIcon.drawPng(canvas, "icon.png", x, yTop, 20f, 20f);

        // 5. 客户端名：白色 10px，竖条右侧（原版 x+5.5 → 修正 +2.5 间隙避免压条；y+1 顶部 → baseline）
        float textX = bx + bw + 2.5f;
        float baseline = cy + 1f + (th + font.getMetrics().getCapHeight()) / 2f;
        SkiaRenderer.drawString(canvas, "EASTERN", textX, baseline, font, SkiaRenderer.multiplyAlpha(WHITE, alpha));
    }

    /** Eastern 纯色版（原有实现） */
    private void drawEastern(Canvas canvas, float x, float yTop, float w,
                             Image backdrop, int fbW, int fbH, float alpha) {
        // 1. shadow（可选，默认关）
        if (isShadowEnabled()) {
            float r = getShadowRadius();
            try (Paint sp = new Paint()) {
                sp.setColor(SkiaRenderer.multiplyAlpha(0x55000000, alpha));
                sp.setImageFilter(ImageFilter.makeBlur(r, r, FilterTileMode.DECAL));
                canvas.save();
                SkiaRenderer.clipRRect(canvas, x - SHADOW_SPREAD, yTop - SHADOW_SPREAD,
                        w + 2f * SHADOW_SPREAD, H + 2f * SHADOW_SPREAD, RADIUS + SHADOW_SPREAD, ClipMode.DIFFERENCE);
                canvas.drawRRect(io.github.humbleui.types.RRect.makeXYWH(x - SHADOW_SPREAD, yTop - SHADOW_SPREAD,
                        w + 2f * SHADOW_SPREAD, H + 2f * SHADOW_SPREAD, RADIUS + SHADOW_SPREAD), sp);
                canvas.restore();
            }
        }

        // 2. 背景：blur（可调半径）+ 纯色（可调颜色/透明度）
        float op = Math.max(0f, Math.min(1f, opacity.getValue() / 100f));
        canvas.save();
        SkiaRenderer.clipRRect(canvas, x, yTop, w, H, RADIUS, ClipMode.INTERSECT);
        if (backdrop != null && fbW > 0 && fbH > 0 && alpha > 0.06f && op > 0.01f) {
            BlurUtil.drawCapturedBackbuffer(canvas, backdrop, fbW, fbH, getBlurRadius(), alpha * op);
        }
        Color bc = bgColor.getValue();
        int bg = ((int) (op * alpha * 255f) << 24) | (bc.getRGB() & 0x00FFFFFF);
        SkiaRenderer.drawRRect(canvas, x, yTop, w, H, RADIUS, bg);
        canvas.restore();

        // 3. logo + 客户端名 + 信息段
        float cx = x + PAD_X;
        OneConfigIcon.drawPng(canvas, "icon.png", cx, yTop + (H - LOGO) / 2f, LOGO, LOGO);
        cx += LOGO + LOGO_GAP;

        var font = SkiaFontManager.getInterSemiBold(FONT_SIZE);
        var fontR = SkiaFontManager.getInterRegular(FONT_SIZE - 1.5f);
        if (font == null || fontR == null) return;

        float cy = yTop + H / 2f;
        SkiaRenderer.drawString(canvas, "EASTERN", cx, cy + font.getMetrics().getCapHeight() / 2f,
                font, SkiaRenderer.multiplyAlpha(WHITE, alpha));
        cx += SkiaRenderer.getStringWidth("EASTERN", font);

        int segs = 0;
        if (showVersion.getValue()) {
            cx = drawSegment(canvas, cx, cy, Eastern.version, fontR, segs++, alpha);
        }
        if (showFps.getValue()) {
            cx = drawSegment(canvas, cx, cy, fpsText(), fontR, segs++, alpha);
        }
        if (showPing.getValue()) {
            MinecraftClient c = MinecraftClient.getInstance();
            drawSegment(canvas, cx, cy, pingText(c), fontR, segs, alpha);
        }
    }

    /** 一段：gap [· gap] 文字 */
    private float drawSegment(Canvas canvas, float tx, float cy, String text,
                              io.github.humbleui.skija.Font fontR, int index, float alpha) {
        tx += index == 0 ? SEG_GAP + 3f : SEG_GAP;
        if (index > 0) {
            SkiaRenderer.drawString(canvas, "·", tx, cy + fontR.getMetrics().getCapHeight() / 2f,
                    fontR, SkiaRenderer.multiplyAlpha(WHITE_40, alpha));
            tx += SkiaRenderer.getStringWidth("·", fontR) + SEG_GAP;
        }
        SkiaRenderer.drawString(canvas, text, tx, cy + fontR.getMetrics().getCapHeight() / 2f,
                fontR, SkiaRenderer.multiplyAlpha(WHITE_60, alpha));
        return tx + SkiaRenderer.getStringWidth(text, fontR);
    }

    // ========== EditHUD 预览 ==========

    @Override
    public boolean renderDesignerPreview(Canvas canvas, float slotX, float slotY, float slotW, float slotH, float alpha) {
        canvas.save();
        canvas.translate(slotX, slotY);
        canvas.scale(getScale(), getScale());
        draw(canvas, 0f, 0f, computeWidth(), null, 0, 0, alpha);
        canvas.restore();
        return true;
    }
}
