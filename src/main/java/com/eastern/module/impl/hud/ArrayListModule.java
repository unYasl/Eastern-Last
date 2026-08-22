package com.eastern.module.impl.hud;

import com.eastern.event.EventBus;
import com.eastern.event.impl.RenderSkiaEvent;
import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.module.impl.render.HUD;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.module.value.impl.ColorValue;
import com.eastern.module.value.impl.ModeValue;
import com.eastern.module.value.impl.MultiBoolValue;
import com.eastern.module.value.impl.NumberValue;
import com.eastern.module.value.impl.StringValue;
import com.eastern.util.animation.anime.Animation;
import com.eastern.util.animation.anime.Easings;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.render.ColorUtil;
import com.eastern.util.render.NitroTheme;
import com.eastern.util.skia.BlurUtil;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.ClipMode;
import io.github.humbleui.skija.FilterBlurMode;
import io.github.humbleui.skija.FilterTileMode;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.GradientStyle;
import io.github.humbleui.skija.Image;
import io.github.humbleui.skija.ImageFilter;
import io.github.humbleui.skija.MaskFilter;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.PaintMode;
import io.github.humbleui.skija.Path;
import io.github.humbleui.skija.PathBuilder;
import io.github.humbleui.skija.Shader;
import io.github.humbleui.skija.Surface;
import io.github.humbleui.types.Rect;
import net.minecraft.client.MinecraftClient;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;


public class ArrayListModule extends HUDModule {

    /** 样式：Eastern = 原有实现；Nitro = Nitro ModuleList 移植（各自独立设置项） */
    public final ModeValue style = new ModeValue("Style", "Eastern", "Eastern", "Nitro");

    // ===== Eastern 样式设置 =====
    public final BoolValue noRender = new BoolValue("No Render Modules", true, () -> style.is("Eastern"));
    public final BoolValue background = new BoolValue("Background", true, () -> style.is("Eastern"));
    public final BoolValue hLine = new BoolValue("Side Line", true, () -> style.is("Eastern"));
    public final ModeValue fontValue = new ModeValue("Font", "Inter", () -> style.is("Eastern"),
            "Inter", "Tenacity", "Raleway", "Roboto Black", "Roboto",
            "Museo", "Geologica", "AX", "PingFang", "PingFang Light", "PingFang HK");
    public final ModeValue colorValue = new ModeValue("Color", "Rainbow", () -> style.is("Eastern"),
            "Custom", "Rainbow", "LightRainbow", "Astolfo", "Weird", "Valentine");
    public final ColorValue customColor1 = new ColorValue("Custom Color A", new Color(Color.WHITE.getRGB()), () -> style.is("Eastern"));
    public final ColorValue customColor2 = new ColorValue("Custom Color B", new Color(Color.WHITE.getRGB()), () -> style.is("Eastern"));
    public final NumberValue customSpeed = new NumberValue("Custom Speed", 10F, 5F, 20F, 1F, () -> style.is("Eastern"));

    // ===== Nitro 样式设置（Nitro ui/widget/impl/ModuleList.java 1:1）=====
    /** Nitro BooleanListValue("Addon", ...) → Eastern MultiBoolValue 同构（isEnabled(name) API 一致） */
    public final MultiBoolValue nitroAddon = new MultiBoolValue("Addon",
            () -> style.is("Nitro"),
            new BoolValue("Minecraft Font", false),
            new BoolValue("Background", true),
            new BoolValue("Right Bar", true),
            new BoolValue("Break Name", true),
            new BoolValue("Font Shadow", true),
            new BoolValue("Blur", true),
            /** Nitro addon 定义了 Outline 开关但原版 render 未实现 —— 本喵按 Nitro 描边惯例补全：
             *  Spotify/RoundedTargetHUD 的 drawRoundRectOutlineWithGradient = 矩形描边 → 行主题色 1px 描边 */
            new BoolValue("Outline", false),
            new BoolValue("Glow", false));
    public final ModeValue nitroTagStyles = new ModeValue("Tag Styles", "%s", () -> style.is("Nitro"),
            "None", "Custom", "(%s)", "[%s]", "%s", "- %s");
    public final StringValue nitroTagStyle = new StringValue("Custom Tag Style", "%s",
            () -> style.is("Nitro") && nitroTagStyles.is("Custom"));
    public final NumberValue nitroSpacing = new NumberValue("Rect Spacing", 10F, 10F, 15F, 0.5F, () -> style.is("Nitro"));
    /** Nitro 显示条件 font instanceof SkiaFontRenderer = 非 MC 字体时显示 */
    public final NumberValue nitroFontSize = new NumberValue("Font Size", 18F, 16F, 26F, 1F,
            () -> style.is("Nitro") && !nitroAddon.isEnabled("Minecraft Font"));


    private static final int BG = new Color(32, 32, 32, 100).getRGB();
    private static final float PAD_L = 0.25f;
    private static final float PAD_R = 0.25f;
    private static final float PAD_H = 0.5f;
    private static final float SLIDE = 5.5f;
    private static final float GAP = 0f; static final float SHADOW_SPREAD = 2f;
    private static final int SHADOW_COLOR = 0x55000000;
    private static final float SIDE_LINE_W = 1f;

    private static final class Row {
        final Module module;
        final Animation slide = new Animation(Easings.EXPO_OUT, 300L);  // 0=就位 1=滑出
        final Animation alpha = new Animation(Easings.QUAD_OUT, 200L);
        float yCur;
        float yTarget;
        boolean leaving;
        String textCache;
        float widthCache;

        Row(Module module, float y) {
            this.module = module;
            slide.setValue(1f);
            alpha.setValue(0f);
            yCur = y;
            yTarget = y;
        }
    }

    private final Map<Module, Row> rows = new HashMap<>();
    private final Consumer<RenderSkiaEvent> renderListener = this::onRender;
    private long lastFrame = System.currentTimeMillis();

    // ===== Nitro 常量（ModuleList 照抄规格）=====
    private static final int NITRO_BG = 0x5A000000;        // Nitro bgColor = (0,0,0,90)
    private static final int NITRO_TAG_GRAY = 0xFFAAAAAA;  // MC §7 gray（Nitro "§7 " tag 前缀）

    /** Outline 渐变端点 A（Nitro HUD.BEGIN_COLOR 语义 = Eastern HUD mainColor） */
    private static int nitroGradientA(float alpha) {
        HUD hud = instance.getModuleManager().getModule(HUD.class);
        int c = hud != null ? hud.getMainColor().getValue().getRGB() : 0xFF1FA2FF;
        return SkiaRenderer.multiplyAlpha(c, alpha);
    }

    /** Outline 渐变端点 B（Nitro HUD.END_COLOR 语义 = Eastern HUD secondColor） */
    private static int nitroGradientB(float alpha) {
        HUD hud = instance.getModuleManager().getModule(HUD.class);
        int c = hud != null ? hud.getSecondColor().getValue().getRGB() : 0xFFA6FFCB;
        return SkiaRenderer.multiplyAlpha(c, alpha);
    }

    /** Nitro 行（渲染期布局数据） */
    private record NitroRow(String name, String tag, float width, float output, float y) {}

    private record NitroLayout(float maxW, float totalH, List<NitroRow> rows) {}

    /** Nitro Module.scaleAnim 等价：每模块 0.15s LINEAR 出现/消失动画（初始 0，Nitro 行为） */
    private final Map<Module, Animation> nitroAnims = new HashMap<>();

    private Animation nitroAnim(Module m) {
        return nitroAnims.computeIfAbsent(m, k -> {
            Animation a = new Animation(Easings.LINEAR, 150L);
            a.setValue(0f);
            return a;
        });
    }

    /**
     * Nitro 字体：Minecraft Font 开关切换 FontSet.MINECRAFT / FontSet.MISANS。
     * SkiaFontRenderer 实际渲染字号 = 参数 × 0.5（SkiaFontRenderer 源码缺失，
     * 由 Scoreboard lineHeight=10 配 18 号字、ModuleList 行高 10-15 配字号 16-26、
     * Watermark 20px 条配 26 号 icon、MINECRAFT 18→9px=MC 原生字号交叉验证）
     */
    private Font nitroFont() {
        float size = nitroFontSize.getValue() * 0.5f;
        Font font = nitroAddon.isEnabled("Minecraft Font")
                ? SkiaFontManager.getFont("nitro-minecraft", size)
                : SkiaFontManager.getFont("nitro-misans", size);
        return font != null ? font : SkiaFontManager.getMedium(size);
    }

    /** Nitro getRenderName 名字段：Break Name 开启时 CamelCase 断词（"AutoClicker"→"Auto Clicker"） */
    private String nitroNameText(Module m) {
        return nitroAddon.isEnabled("Break Name") ? breakName(m.getName()) : m.getName();
    }

    /** Nitro Module.getBreakName（源码缺失，客户端通用惯例：小写→大写边界插空格） */
    private static String breakName(String name) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (i > 0 && Character.isUpperCase(c) && Character.isLowerCase(name.charAt(i - 1))) {
                sb.append(' ');
            }
            sb.append(c);
        }
        return sb.toString();
    }

    /**
     * Nitro tag 字段（ModuleList.getRenderName 1:1）：
     * 非 None 时 append "§7 " + String.format(style, tag)；Custom 模板附尾空格。
     * §7 颜色码渲染不可见 → 返回可见文本 " " + formatted（绘制时 tag 段用 §7 灰色）。
     */
    private String nitroTagText(Module m) {
        String tag = m.getSuffix();
        if (tag == null || tag.isEmpty() || nitroTagStyles.is("None")) return null;
        String style = nitroTagStyles.getValue();
        String formatted = String.format(
                style.equals("Custom") ? nitroTagStyle.getValue() + " " : style, tag);
        return " " + formatted;
    }

    /** Nitro 渲染名总宽（名字 + tag，排序与行宽共用） */
    private float nitroTextWidth(Module m, Font font) {
        float w = SkiaRenderer.getStringWidth(nitroNameText(m), font);
        String tag = nitroTagText(m);
        if (tag != null) w += SkiaRenderer.getStringWidth(tag, font);
        return w;
    }

    public ArrayListModule() {
        super("ArrayList", "Shows enabled modules.", 0.985f, 0.15f);
        // Nitro 样式：设置项完全用 Nitro 的，隐藏基类 Eastern 通用设置
        baseSettingsVisible = () -> !style.is("Nitro");
    }

    @Override
    public void onEnable() {
        EventBus.INSTANCE.subscribe(RenderSkiaEvent.class, renderListener);
    }

    @Override
    public void onDisable() {
        EventBus.INSTANCE.unsubscribe(RenderSkiaEvent.class, renderListener);
        rows.clear();
    }



    private Font getArrayListFont(float size) {
        String name;
        if (fontValue.is("Tenacity")) name = "tenacity-bold";
        else if (fontValue.is("Raleway")) name = "raleway-extrabold";
        else if (fontValue.is("Roboto Black")) name = "roboto-black";
        else if (fontValue.is("Roboto")) name = "roboto-regular";
        else if (fontValue.is("Museo")) name = "museo500";
        else if (fontValue.is("Geologica")) name = "geologica";
        else if (fontValue.is("AX")) name = "ax-bold";
        else if (fontValue.is("PingFang")) name = "pingfang";
        else if (fontValue.is("PingFang Light")) name = "pingfang-light";
        else if (fontValue.is("PingFang HK")) name = "pingfang-hk";
        else name = "inter-medium";
        Font font = SkiaFontManager.getFont(name, size);
        return font != null ? font : SkiaFontManager.getInterMedium(size);
    }

    private static String displayText(Module m) {
        String suffix = m.getSuffix();
        return suffix == null || suffix.isEmpty() ? m.getName() : m.getName() + " " + suffix;
    }

    private void onRender(RenderSkiaEvent event) {
        MinecraftClient client = event.client();
        if (client == null || client.getWindow() == null || client.player == null || client.world == null) return;
        if (client.currentScreen != null) {
            if (client.currentScreen instanceof com.eastern.ui.hud.HUDDesignerScreen) return;
            if (!(client.currentScreen instanceof net.minecraft.client.gui.screen.ChatScreen)
                    && !(client.currentScreen instanceof com.eastern.ui.clickgui.ClickGuiScreen)
                    && !(client.currentScreen instanceof com.eastern.ui.oneconfig.OneConfigStyleGuiScreen)) return;
        }

        if (style.is("Nitro")) {
            renderNitro(client);
            return;
        }

        float fontSize = 12f;
        Font font = getArrayListFont(fontSize);
        if (font == null) return;

        float screenW = client.getWindow().getScaledWidth();
        boolean right = getX(screenW) >= screenW / 2f;

        float textH = font.getMetrics().getCapHeight();
        float rowH = textH + PAD_H * fontSize;

        List<Module> enabled = new ArrayList<>();
        for (Module m : instance.getModuleManager().getModuleMap().values()) {
            if (m == this || !m.isEnabled()) continue;
            if (m.getCategory() == Category.HUD) continue; // HUD 模块不显示（含本模块）
            if (noRender.getValue() && m.getCategory() == Category.Render) continue;
            enabled.add(m);
        }
        enabled.sort((a, b) -> Float.compare(
                SkiaRenderer.getStringWidth(displayText(b), font),
                SkiaRenderer.getStringWidth(displayText(a), font)));

        long now = System.currentTimeMillis();
        float dt = Math.min(50f, now - lastFrame);
        lastFrame = now;

        float yTarget = 0f;
        for (Module m : enabled) {
            Row row = rows.get(m);
            if (row == null) {
                row = new Row(m, yTarget);
                rows.put(m, row);
            }
            row.leaving = false;
            row.slide.animate(0f);
            row.alpha.animate(1f);
            row.yTarget = yTarget;
            yTarget += (rowH + GAP) * row.alpha.getValue();
        }
        for (Row row : rows.values()) {
            if (!enabled.contains(row.module) && !row.leaving) {
                row.leaving = true;
                row.slide.animate(1f);
                row.alpha.animate(0f);

            }
        }
        rows.values().removeIf(r -> r.leaving && !r.alpha.isRunning() && r.alpha.getValue() <= 0.01f);
        if (rows.isEmpty()) return;

        float k = dt <= 0f ? 0f : 1f - (float) Math.pow(0.001f, dt / 220f);
        for (Row row : rows.values()) {
            if (!row.leaving) row.yCur += (row.yTarget - row.yCur) * k;
        }

        List<Row> draw = new ArrayList<>(rows.values());
        draw.sort(Comparator.comparingDouble(r -> r.yCur));

        for (Row row : draw) {
            row.textCache = displayText(row.module);
            row.widthCache = SkiaRenderer.getStringWidth(row.textCache, font)
                    + (PAD_L + PAD_R) * fontSize;
        }

        float originX = getX(screenW);
        float originY = getY(client.getWindow().getScaledHeight());
        float windowScale = (float) client.getWindow().getScaleFactor();
        float hudScale = getScale();

        Surface surface = SkiaRenderer.getSurface();
        Image backdrop = background.getValue() && isBlurEnabled() && surface != null
                ? BlurUtil.captureBackbuffer(surface.getWidth(), surface.getHeight()) : null;
        int fbW = surface != null ? surface.getWidth() : 0;
        int fbH = surface != null ? surface.getHeight() : 0;

        SkiaRenderer.render(canvas -> {
            canvas.save();
            canvas.scale(windowScale, windowScale);
            canvas.translate(originX, originY);
            canvas.scale(hudScale, hudScale);

            if (background.getValue()) {
                try (PathBuilder pb = new PathBuilder()) {
                    boolean anyVisible = false;
                    for (Row row : draw) {
                        float alpha = row.alpha.getValue();
                        if (alpha <= 0.01f) continue;
                        float w = row.widthCache * alpha;   // 背景随 alpha 生长/收缩
                        float rx = right ? -w : 0f;
                        float ry = row.yCur;
                        pb.addRect(Rect.makeXYWH(rx, ry, w, rowH + 1f));
                        anyVisible = true;
                    }
                    if (!anyVisible) { canvas.restore(); return; }

                    try (Path union = pb.build()) {

                        if (isShadowEnabled()) {
                            float sr = getShadowRadius();
                            try (Paint sp = new Paint()) {
                                sp.setColor(SHADOW_COLOR);
                                sp.setImageFilter(ImageFilter.makeBlur(sr, sr, FilterTileMode.DECAL));
                                canvas.save();
                                canvas.clipPath(union, ClipMode.DIFFERENCE, true);
                                canvas.drawPath(union, sp);
                                canvas.restore();
                            }
                        }
                        if (backdrop != null) {
                            canvas.save();
                            canvas.clipPath(union, ClipMode.INTERSECT, true);
                            BlurUtil.drawCapturedBackbuffer(canvas, backdrop, fbW, fbH, getBlurRadius(), 1f);
                            canvas.restore();
                        }
                        try (Paint bp = new Paint()) {
                            bp.setColor(BG);
                            canvas.drawPath(union, bp);
                        }
                    }
                }
            }

            int index = 0;
            for (Row row : draw) {
                float alpha = row.alpha.getValue();
                if (alpha <= 0.01f) continue;

                float y = row.yCur;
                float slideOff = row.slide.getValue() * SLIDE * fontSize * (right ? 1f : -1f);
                float textLeft = (right ? -row.widthCache + PAD_L * fontSize : PAD_L * fontSize) + slideOff;
                float maybeY = y + rowH / 2f + textH / 2f;   // 基线 = 行中心 + capHeight/2

                int colour = SkiaRenderer.multiplyAlpha(rowColor(maybeY, index), alpha);
                SkiaRenderer.drawString(canvas, row.textCache, textLeft, maybeY, font, colour);
                if (hLine.getValue()) {
                    float lx = (right ? -SIDE_LINE_W : 0f) + slideOff;
                    SkiaRenderer.drawRect(canvas, lx, y, SIDE_LINE_W, rowH, colour);
                }
                index++;
            }

            canvas.restore();
        });

        if (backdrop != null) backdrop.close();
    }

    // ========== Nitro 样式渲染（Nitro ui/widget/impl/ModuleList.java 1:1）==========

    private void renderNitro(MinecraftClient client) {
        Font font = nitroFont();
        if (font == null) return;

        float screenW = client.getWindow().getScaledWidth();
        boolean right = getX(screenW) >= screenW / 2f;
        float spacing = nitroSpacing.getValue();

        // Nitro onTick 过滤：enabled 或消失动画未完成的模块（!(instanceof Widget) = 排除 HUD 类）
        List<Module> modules = new ArrayList<>();
        for (Module m : instance.getModuleManager().getModuleMap().values()) {
            if (m == this || m.getCategory() == Category.HUD) continue;
            Animation anim = nitroAnim(m);
            if (m.isEnabled() || anim.isRunning()) modules.add(m);
        }
        modules.sort(Comparator.comparingDouble(m -> -nitroTextWidth(m, font)));

        // 布局（Nitro render：output 驱动行高生长，行 y 用累进前的 offsetY）
        List<NitroRow> draw = new ArrayList<>();
        float offsetY = 0f;
        for (Module m : modules) {
            Animation anim = nitroAnims.get(m);
            anim.animate(m.isEnabled() ? 1f : 0f);   // Nitro: animate(enabled?1:0, 0.15, LINEAR)
            float output = anim.getValue();
            float width = nitroTextWidth(m, font) + 5f;   // Nitro: getStringWidth(renderName) + 5
            if (output > 0.01f) {
                draw.add(new NitroRow(nitroNameText(m), nitroTagText(m), width, output, offsetY));
            }
            offsetY += spacing * output;            // Nitro: offsetY += height * output
        }
        // 清理：已禁用且动画收敛的条目（Nitro 靠 isDone 过滤，map 挂 Module 上无泄漏）
        nitroAnims.keySet().removeIf(m -> !m.isEnabled() && !nitroAnims.get(m).isRunning());
        if (draw.isEmpty()) return;

        float originX = getX(screenW);
        float originY = getY(client.getWindow().getScaledHeight());
        float windowScale = (float) client.getWindow().getScaleFactor();
        float hudScale = getScale();

        // Nitro RenderUtil.blur(matrices, x, y, w, h, 0f, 5f, output) → Eastern backdrop blur 等价（半径 5 = Nitro 规格）
        Surface surface = SkiaRenderer.getSurface();
        Image backdrop = nitroAddon.isEnabled("Blur") && surface != null
                ? BlurUtil.captureBackbuffer(surface.getWidth(), surface.getHeight()) : null;
        int fbW = surface != null ? surface.getWidth() : 0;
        int fbH = surface != null ? surface.getHeight() : 0;

        SkiaRenderer.render(canvas -> {
            canvas.save();
            canvas.scale(windowScale, windowScale);
            canvas.translate(originX, originY);
            canvas.scale(hudScale, hudScale);

            // ---- 背景/blur 合并单次绘制（union path）----
            // 逐行调用 drawCapturedBackbuffer（resetMatrix 全屏铺满 + ImageFilter blur）时，
            // filter 的 saveLayer bounds 会向四周扩展 blur 半径，相邻行的淡出边缘互相叠透 →
            // 重叠处两层半透明（bg+blur）叠加变深。合并为一次 clip + 一次 blur + 一次 bg，
            // 每像素只画一次（Eastern 原有 style 的成熟模式）。
            if (nitroAddon.isEnabled("Background") || backdrop != null) {
                try (PathBuilder pb = new PathBuilder()) {
                    for (NitroRow row : draw) {
                        float w = row.width() * row.output();   // 中心水平锚点：宽度随动画收缩
                        float cx = (right ? -row.width() : 0f) + row.width() / 2f;
                        pb.addRect(Rect.makeXYWH(cx - w / 2f, row.y(), w, spacing * row.output()));
                    }
                    try (Path union = pb.build()) {
                        canvas.save();
                        canvas.clipPath(union, ClipMode.INTERSECT, true);
                        if (backdrop != null && fbW > 0 && fbH > 0) {
                            BlurUtil.drawCapturedBackbuffer(canvas, backdrop, fbW, fbH, 5f, 1f);
                        }
                        if (nitroAddon.isEnabled("Background")) {
                            SkiaRenderer.drawRect(canvas, -4096f, -4096f, 8192f, 8192f, NITRO_BG);
                        }
                        canvas.restore();
                        // Outline：整个阶梯形背景外围一圈（union path 描边——相邻行的公共边在 union 后消失，
                        // 只留阶梯外轮廓；Nitro 描边惯例 = 垂直渐变 1px，Spotify/RoundedTargetHUD 同款）
                        if (nitroAddon.isEnabled("Outline")) {
                            io.github.humbleui.types.Rect bounds = union.getBounds();
                            try (Paint op = new Paint();
                                 Shader sh = Shader.makeLinearGradient(
                                         new io.github.humbleui.types.Point(bounds.getLeft(), bounds.getTop()),
                                         new io.github.humbleui.types.Point(bounds.getLeft(), bounds.getBottom()),
                                         new int[]{nitroGradientA(1f), nitroGradientB(1f)},
                                         new float[]{0f, 1f}, GradientStyle.DEFAULT)) {
                                op.setAntiAlias(true);
                                op.setMode(PaintMode.STROKE);
                                op.setStrokeWidth(1f);
                                op.setShader(sh);
                                canvas.drawPath(union, op);
                            }
                        }
                    }
                }
            }

            // ---- 文字/右栏逐行绘制（各自 scale 动画；右屏 x=-width 左屏 x=0，锚点=行对齐缘）----
            int index = 0;
            for (NitroRow row : draw) {
                drawNitroRow(canvas, row, right ? -row.width() : 0f, spacing, font, index, 1f);
                index++;
            }
            canvas.restore();
        });

        if (backdrop != null) backdrop.close();
    }

    /**
     * Nitro 行绘制（ModuleList.render 逐行照抄）。
     * <p>
     * Nitro 对齐：widget 在左半屏 x=getX()（左对齐）；右半屏 x=getX()-width+getWidth()（右缘对齐）。
     * Eastern 局部坐标：右对齐右缘=0 → x=-width。
     * Nitro 文字 y 为 top 语义（getHalfHeight=height/2）→ baseline = top - ascent。
     */
    private void drawNitroRow(Canvas canvas, NitroRow row, float x, float height,
                              Font font, int index, float alpha) {
        float output = row.output();
        float width = row.width();
        float y = row.y();

        // Nitro skiaContext.startScale 等价缩放（顶边中心锚点：水平 Q 弹、垂直从顶生长；
        // 背景/blur 已合并 union 单次绘制，见 renderNitro）
        canvas.save();
        float cx = x + width / 2f;
        canvas.translate(cx * (1f - output), y * (1f - output));
        canvas.scale(output, output);

        // 文字颜色（Nitro: Theme.getClientColor(modules.indexOf(module)) = 循环 index）
        int color = ColorUtil.applyOpacity(NitroTheme.getClientColor(index), output * alpha);

        // Right Bar（Nitro: drawRect(x+width, y, 1, height, applyOpacity(color, output))）
        if (nitroAddon.isEnabled("Right Bar")) {
            SkiaRenderer.drawRect(canvas, x + width, y, 1f, height, color);
        }

        // 文字水平居中（Nitro: x + width/2 - strW/2）
        String name = row.name();
        float nameW = SkiaRenderer.getStringWidth(name, font);
        String tag = row.tag();
        float totalW = nameW + (tag != null ? SkiaRenderer.getStringWidth(tag, font) : 0f);
        float textLeft = x + width / 2f - totalW / 2f;
        // 垂直居中（Nitro: y + height/2 - getHalfHeight()；halfHeight=紧凑半字高 → capHeight 居中）
        float baseline = y + height / 2f + font.getMetrics().getCapHeight() / 2f;
        int tagColor = ColorUtil.applyOpacity(NITRO_TAG_GRAY, output * alpha);

        if (nitroAddon.isEnabled("Glow")) {
            // Nitro Glow：MaskFilter SOLID blur 5（发光+实心一体，单次绘制）
            try (Paint paint = new Paint()) {
                paint.setAntiAlias(true);
                paint.setColor(color);
                paint.setMaskFilter(MaskFilter.makeBlur(FilterBlurMode.SOLID, 5f));
                canvas.drawString(name, textLeft, baseline, font, paint);
                if (tag != null) {
                    paint.setColor(tagColor);
                    canvas.drawString(tag, textLeft + nameW, baseline, font, paint);
                }
            }
        } else {
            boolean fontShadow = nitroAddon.isEnabled("Font Shadow");
            if (fontShadow) {
                // Nitro IFontRenderer.drawStringWithFade shadow 分支：(+0.5, +0.5) 偏移
                SkiaRenderer.drawString(canvas, name, textLeft + 0.5f, baseline + 0.5f, font,
                        SkiaRenderer.multiplyAlpha(0xFF000000, output * alpha));
            }
            SkiaRenderer.drawString(canvas, name, textLeft, baseline, font, color);
            if (tag != null) {
                if (fontShadow) {
                    SkiaRenderer.drawString(canvas, tag, textLeft + nameW + 0.5f, baseline + 0.5f, font,
                            SkiaRenderer.multiplyAlpha(0xFF000000, output * alpha));
                }
                SkiaRenderer.drawString(canvas, tag, textLeft + nameW, baseline, font, tagColor);
            }
        }

        canvas.restore();
    }



    private int getRainbow(int speed, int offset, float s) {
        float hue = (float) ((System.currentTimeMillis() / 10D * customSpeed.getValue().doubleValue() + offset) % speed);
        hue /= speed;
        return Color.getHSBColor(hue, s, 1f).getRGB();
    }

    private int getGradientOffset(Color color1, Color color2, double offset) {
        if (offset > 1) {
            double left = offset % 1;
            long off = (long) offset;
            offset = off % 2 == 0 ? left : 1 - left;
        }
        double inverse = 1 - offset;
        int r = (int) (color1.getRed() * inverse + color2.getRed() * offset);
        int g = (int) (color1.getGreen() * inverse + color2.getGreen() * offset);
        int b = (int) (color1.getBlue() * inverse + color2.getBlue() * offset);
        return new Color(r, g, b).getRGB();
    }


    private int getCustomOffset(double offset) {
        if (offset > 1) {
            double left = offset % 1;
            long off = (long) offset;
            offset = off % 2 == 0 ? left : 1 - left;
        }
        Color c1 = new Color(customColor1.getValue().getRGB() | 0xFF000000, true);
        Color c2 = new Color(customColor2.getValue().getRGB() | 0xFF000000, true);
        return getGradientOffset(c1, c2, offset);
    }

    private int rowColor(float maybeY, int index) {
        double base = Math.abs((System.currentTimeMillis() / 100D * customSpeed.getValue().doubleValue())) / 100D
                + (maybeY / 50D);
        if (colorValue.is("Custom")) return getCustomOffset(base);
        if (colorValue.is("Rainbow")) return getRainbow(6000, (int) (maybeY * 30), 0.85f);
        if (colorValue.is("LightRainbow")) return getRainbow(6000, (int) (maybeY * 30), 0.55f);
        if (colorValue.is("Astolfo")) return getGradientOffset(new Color(255, 60, 234), new Color(27, 179, 255), base);
        if (colorValue.is("Weird")) return getGradientOffset(new Color(128, 171, 255), new Color(160, 72, 255), base);
        return getGradientOffset(new Color(255, 129, 202), new Color(255, 15, 0), base);  // Valentine
    }



    private record LayoutRow(String text, float width, float y) {}
    private record Layout(float maxW, float totalH, List<LayoutRow> rows) {}

    /** Nitro EditHUD 布局（稳定态：output=1，无动画） */
    private NitroLayout computeNitroLayout() {
        Font font = nitroFont();
        if (font == null) return new NitroLayout(0f, 0f, List.of());
        float spacing = nitroSpacing.getValue();

        List<Module> modules = new ArrayList<>();
        for (Module m : instance.getModuleManager().getModuleMap().values()) {
            if (m == this || m.getCategory() == Category.HUD) continue;
            if (m.isEnabled()) modules.add(m);
        }
        modules.sort(Comparator.comparingDouble(m -> -nitroTextWidth(m, font)));

        List<NitroRow> out = new ArrayList<>();
        float maxW = 0f, y = 0f;
        for (Module m : modules) {
            float w = nitroTextWidth(m, font) + 5f;
            maxW = Math.max(maxW, w);
            out.add(new NitroRow(nitroNameText(m), nitroTagText(m), w, 1f, y));
            y += spacing;
        }
        return new NitroLayout(maxW, y, out);
    }

    private Layout computeLayout() {
        float fontSize = 12f;
        Font font = getArrayListFont(fontSize);
        if (font == null) return new Layout(0f, 0f, List.of());

        float textH = font.getMetrics().getCapHeight();
        float rowH = textH + PAD_H * fontSize;

        List<Module> enabled = new ArrayList<>();
        for (Module m : instance.getModuleManager().getModuleMap().values()) {
            if (m == this || !m.isEnabled()) continue;
            if (m.getCategory() == Category.HUD) continue; // HUD 模块不显示（含本模块）
            if (noRender.getValue() && m.getCategory() == Category.Render) continue;
            enabled.add(m);
        }
        enabled.sort((a, b) -> Float.compare(
                SkiaRenderer.getStringWidth(displayText(b), font),
                SkiaRenderer.getStringWidth(displayText(a), font)));

        List<LayoutRow> out = new ArrayList<>();
        float maxW = 0f;
        float y = 0f;
        for (Module m : enabled) {
            String text = displayText(m);
            float w = SkiaRenderer.getStringWidth(text, font) + (PAD_L + PAD_R) * fontSize;
            if (w > maxW) maxW = w;
            out.add(new LayoutRow(text, w, y));
            y += rowH + GAP;
        }
        return new Layout(maxW, out.isEmpty() ? 0f : Math.max(0f, y - (out.size() > 1 ? GAP : 0f)), out);
    }

    @Override
    public float getHudWidth() {
        if (style.is("Nitro")) {
            return Math.max(10f, computeNitroLayout().maxW * getScale());
        }
        return Math.max(10f, computeLayout().maxW * getScale());
    }

    @Override
    public float getHudHeight() {
        if (style.is("Nitro")) {
            return Math.max(10f, computeNitroLayout().totalH * getScale());
        }
        return Math.max(10f, (computeLayout().totalH + 1f) * getScale());
    }

    @Override
    public float getDesignerLeft(float screenW) {
        float left = getX(screenW);
        return right(screenW) ? left - getHudWidth() : left;
    }

    private boolean right(float screenW) {
        return getX(screenW) >= screenW / 2f;
    }

    @Override
    public float getDesignerTop(float screenH) {
        return getY(screenH);
    }

    @Override
    public void setPositionInScreen(float anchorX, float anchorY, float screenW, float screenH) {
        float h = getHudHeight();
        float x = right(screenW) ? anchorX + getHudWidth() : anchorX;
        setPositionRatio(
                Math.max(0f, Math.min(1f, x / screenW)),
                Math.max(0f, Math.min(1f, (anchorY - h) / screenH)));
    }

    @Override
    public boolean renderDesignerPreview(Canvas canvas, float slotX, float slotY, float slotW, float slotH, float alpha) {
        if (style.is("Nitro")) {
            return renderNitroPreview(canvas, slotX, slotY, alpha);
        }
        float fontSize = 12f;
        Font font = getArrayListFont(fontSize);
        if (font == null) return false;

        Layout layout = computeLayout();
        if (layout.rows().isEmpty()) return false;

        float screenW = mc.getWindow().getScaledWidth();
        boolean right = getX(screenW) >= screenW / 2f;
        float textH = font.getMetrics().getCapHeight();
        float rowH = textH + PAD_H * fontSize;
        float maxW = layout.maxW();

        canvas.save();
        canvas.translate(slotX, slotY);
        canvas.scale(getScale(), getScale());

        if (background.getValue()) {
            int bgAlpha = SkiaRenderer.multiplyAlpha(BG, alpha);
            for (LayoutRow row : layout.rows()) {
                float bgX = right ? maxW - row.width() : 0f;
                SkiaRenderer.drawRect(canvas, bgX, row.y(), row.width(), rowH + 1f, bgAlpha);
            }
        }

        int index = 0;
        for (LayoutRow row : layout.rows()) {
            float textLeft = right ? maxW - row.width() + PAD_L * fontSize : PAD_L * fontSize;
            float maybeY = row.y() + rowH / 2f + textH / 2f;
            int colour = SkiaRenderer.multiplyAlpha(rowColor(maybeY, index), alpha);
            SkiaRenderer.drawString(canvas, row.text(), textLeft, maybeY, font, colour);

            if (hLine.getValue()) {
                float lx = right ? maxW - SIDE_LINE_W : 0f;
                SkiaRenderer.drawRect(canvas, lx, row.y(), SIDE_LINE_W, rowH, colour);
            }
            index++;
        }

        canvas.restore();
        return true;
    }

    /**
     * Nitro EditHUD 预览（稳定态 output=1，无 backdrop blur）。
     * 镜像语义（与 Eastern 原 style 预览同款）：slot 是拖拽框左上角坐标系，
     * 实际渲染的 right 用负坐标（x=-width 锚右缘）属于屏幕锚点系，直接混用会跑出框外；
     * 预览改为框内右对齐（x = maxW - width）—— 视觉镜像（行贴框右缘、右栏在最右）且内容完整在框内。
     */
    private boolean renderNitroPreview(Canvas canvas, float slotX, float slotY, float alpha) {
        Font font = nitroFont();
        if (font == null) return false;
        NitroLayout layout = computeNitroLayout();
        if (layout.rows().isEmpty()) return false;

        float spacing = nitroSpacing.getValue();
        float screenW = mc.getWindow().getScaledWidth();
        boolean right = getX(screenW) >= screenW / 2f;
        float maxW = layout.maxW();

        canvas.save();
        canvas.translate(slotX, slotY);
        canvas.scale(getScale(), getScale());
        // 背景（预览无 blur；右屏镜像 = 框内右对齐）
        if (nitroAddon.isEnabled("Background")) {
            for (NitroRow row : layout.rows()) {
                float bx = right ? maxW - row.width() : 0f;
                SkiaRenderer.drawRect(canvas, bx, row.y(), row.width(), spacing,
                        SkiaRenderer.multiplyAlpha(NITRO_BG, alpha));
            }
        }
        int index = 0;
        for (NitroRow row : layout.rows()) {
            drawNitroRow(canvas, row, right ? maxW - row.width() : 0f, spacing, font, index, alpha);
            index++;
        }
        canvas.restore();
        return true;
    }
}
