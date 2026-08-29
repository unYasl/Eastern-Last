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
import com.eastern.ui.risegui.RiseThemes;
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
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;
import net.minecraft.client.MinecraftClient;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;


// 模块列表，抄袭了Nitro/Opal/Rise，每个样式独立，不同设置项
public class ArrayListModule extends HUDModule {


    public final ModeValue style = new ModeValue("Style", "Eastern", "Eastern", "Nitro", "Opal", "Rise");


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



    public final MultiBoolValue nitroAddon = new MultiBoolValue("Addon",
            () -> style.is("Nitro"),
            new BoolValue("Minecraft Font", false),
            new BoolValue("Background", true),
            new BoolValue("Right Bar", true),
            new BoolValue("Break Name", true),
            new BoolValue("Font Shadow", true),
            new BoolValue("Blur", true),

            new BoolValue("Outline", false),
            new BoolValue("Glow", false));
    public final ModeValue nitroTagStyles = new ModeValue("Tag Styles", "%s", () -> style.is("Nitro"),
            "None", "Custom", "(%s)", "[%s]", "%s", "- %s");
    public final StringValue nitroTagStyle = new StringValue("Custom Tag Style", "%s",
            () -> style.is("Nitro") && nitroTagStyles.is("Custom"));
    public final NumberValue nitroSpacing = new NumberValue("Rect Spacing", 10F, 10F, 15F, 0.5F, () -> style.is("Nitro"));

    public final NumberValue nitroFontSize = new NumberValue("Font Size", 18F, 16F, 26F, 1F,
            () -> style.is("Nitro") && !nitroAddon.isEnabled("Minecraft Font"));



    public final ModeValue opalBarMode = new ModeValue("Bar mode", "Left", () -> style.is("Opal"),
            "Left", "Right", "None");
    public final BoolValue opalLowercase = new BoolValue("Lowercase", true, () -> style.is("Opal"));
    public final BoolValue opalShowSuffix = new BoolValue("Show suffix", true, () -> style.is("Opal"));

    public final BoolValue opalOffsetScoreboard = new BoolValue("Offset scoreboard", true, () -> style.is("Opal"));

    public final MultiBoolValue opalCategories = new MultiBoolValue("Visible categories", () -> style.is("Opal"),
            new BoolValue("Combat", true),
            new BoolValue("Exploit", true),
            new BoolValue("Move", true),
            new BoolValue("Player", true),
            new BoolValue("World", true),
            new BoolValue("Render", true));

    public final NumberValue opalFontSize = new NumberValue("Font Size", 8F, 6F, 14F, 0.5F, () -> style.is("Opal"));



    public final ModeValue riseTheme = new ModeValue("Theme", "Blend", () -> style.is("Rise"),
            "Aubergine", "Aqua", "Banana", "Blend", "Blossom", "Bubblegum", "Candy Cane", "Cherry",
            "Christmas", "Coral", "Digital Horizon", "Express", "Lime Water", "Lush", "Halogen",
            "Hyper", "Magic", "May", "Orange Juice", "Pastel", "Pumpkin", "Satin", "Snowy Sky",
            "Steel Fade", "Sundae", "Sunkist", "Water", "Legacy", "Winter", "Peony", "Shadow",
            "Wood", "Creida", "Creida Two", "Gothic", "Rue", "Purple", "Rainbow", "Nord");

    public final ModeValue riseColorMode = new ModeValue("ArrayList Color Mode", "Fade", () -> style.is("Rise"),
            "Static", "Fade", "Breathe");

    public final ModeValue riseFontMode = new ModeValue("ArrayList Font", "Apple UI", () -> style.is("Rise"),
            "Apple UI", "Minecraft");

    public final ModeValue riseShaderEffect = new ModeValue("Shader Effect", "Shadow", () -> style.is("Rise"),
            "Shadow", "Glow");

    public final ModeValue riseBackground = new ModeValue("BackGround", "Normal", () -> style.is("Rise"),
            "Off", "Normal");
    public final BoolValue riseDropShadow = new BoolValue("Drop Shadow", true, () -> style.is("Rise"));

    public final BoolValue riseSidebar = new BoolValue("Sidebar", true, () -> style.is("Rise"));
    public final BoolValue riseSuffix = new BoolValue("Suffix", true, () -> style.is("Rise"));
    public final BoolValue riseLowercase = new BoolValue("Lowercase", false, () -> style.is("Rise"));
    public final BoolValue riseRemoveSpaces = new BoolValue("Remove Spaces", false, () -> style.is("Rise"));

    public final ModeValue riseModulesToShow = new ModeValue("Modules to Show", "All", () -> style.is("Rise"),
            "All", "Exclude Render", "Only Bound");

    public final NumberValue riseBackgroundAlpha = new NumberValue("Background Alpha", 110F, 0F, 255F, 1F,
            () -> style.is("Rise") && riseBackground.is("Normal"));


    private static final int OPAL_BG = 0x80090909;
    private static final float OPAL_BG_PAD = 6.5f;
    private static final int OPAL_SUFFIX_GRAY = 0xFFAAAAAA;


    private float opalOffset() {
        return opalFontSize.getValue() * 1.5f;
    }


    private static final class OpalRow {
        final Module module;
        final Animation x = new Animation(Easings.EXPO_OUT, 400L);
        final Animation y = new Animation(Easings.EXPO_OUT, 600L);
        final Animation h = new Animation(Easings.CUBIC_BOTH, 200L);
        boolean yInit;
        String nameText;
        String suffixText;
        float width;

        OpalRow(Module module) {
            this.module = module;
            x.setValue(1f);
            h.setValue(0f);
        }
    }

    private final Map<Module, OpalRow> opalRows = new HashMap<>();


    private Font opalFont() {
        float size = opalFontSize.getValue();
        Font font = SkiaFontManager.getFont("opal-productsans", size);
        return font != null ? font : SkiaFontManager.getInterMedium(size);
    }


    private void opalUpdateText(OpalRow row) {
        String name = row.module.getName();
        String suffix = row.module.getSuffix();
        row.suffixText = (suffix == null || suffix.isEmpty() || !opalShowSuffix.getValue())
                ? null : " " + suffix;
        String full = row.suffixText != null ? name + row.suffixText : name;
        if (opalLowercase.getValue()) {
            full = full.toLowerCase();
            if (row.suffixText != null) row.suffixText = row.suffixText.toLowerCase();
        }
        row.nameText = row.suffixText != null ? full.substring(0, full.length() - row.suffixText.length()) : full;
        Font font = opalFont();
        row.width = font != null ? SkiaRenderer.getStringWidth(full, font) : 0f;
    }


    private static int opalThemeFirst() {
        HUD hud = instance.getModuleManager().getModule(HUD.class);
        return hud != null ? hud.getMainColor().getValue().getRGB() : new Color(45, 191, 254).getRGB();
    }

    private static int opalThemeSecond() {
        HUD hud = instance.getModuleManager().getModule(HUD.class);
        return hud != null ? hud.getSecondColor().getValue().getRGB() : new Color(36, 153, 203).getRGB();
    }


    private static int opalWaveColor(int index) {
        long raw = System.currentTimeMillis() / 6L - index * 20L;
        int angle = (int) (((raw % 360L) + 360L) % 360L);
        angle = (angle >= 180 ? 360 - angle : angle) * 2;
        float amount = Math.min(1f, Math.max(0f, angle / 360f));
        return ColorUtil.interpolate(opalThemeFirst(), opalThemeSecond(), amount);
    }


    private static int opalShadowColor(int color) {
        return (color & 0xFCFCFC) >> 2 | (color & 0xFF000000);
    }


    private boolean opalCategoryVisible(Module m) {
        if (m.getCategory() == Category.HUD) return false;
        return opalCategories.isEnabled(m.getCategory().getName());
    }


    private static final int RISE_TAG_GRAY = 0xFFCCCCCC;
    private static final float RISE_EDGE_OFFSET = 10f;
    private static final float RISE_SLIDE_FACTOR = 0.015f;


    private static final class RiseEntry {
        final Module module;
        float x = 5000f, y = 0f;
        float tx, ty;
        float animationTime;
        String displayName = "";
        String displayTag = "";
        boolean hasTag;
        float nameWidth, tagWidth;

        RiseEntry(Module module) {
            this.module = module;
        }
    }

    private final Map<Module, RiseEntry> riseEntries = new HashMap<>();
    private long riseLastFrame = System.currentTimeMillis();


    private Font riseFont() {
        Font font = riseFontMode.is("Minecraft")
                ? SkiaFontManager.getFont("nitro-minecraft", 9f)
                : SkiaFontManager.getFont("rise-productsans-regular", 9f);
        return font != null ? font : SkiaFontManager.getInterMedium(9f);
    }


    private float riseSpacing(Font font) {
        return font.getMetrics().getHeight() + (riseFontMode.is("Minecraft") ? 2f : 0f);
    }


    private float riseD2() {
        return riseFontMode.is("Minecraft") ? 3.5f : 2f;
    }


    private RiseThemes.Theme riseThemeValue() {
        String name = riseTheme.getValue();
        for (RiseThemes.Theme t : RiseThemes.Theme.values()) {
            if (t.getThemeName().equals(name)) return t;
        }
        return RiseThemes.Theme.BLEND;
    }


    private static Color riseThemeFirst(RiseThemes.Theme t) {
        return t.getFirst() != null ? t.getFirst() : t.getAccentColor(0, 0);
    }

    private static Color riseThemeSecond(RiseThemes.Theme t) {
        return t.getSecond() != null ? t.getSecond() : t.getAccentColor(0, 0);
    }


    private int riseEntryColor(RiseThemes.Theme theme, float y) {
        if (riseColorMode.is("Static")) {
            return riseThemeFirst(theme).getRGB();
        }
        if (riseColorMode.is("Breathe")) {
            return RiseThemes.blend(riseThemeFirst(theme), riseThemeSecond(theme),
                    RiseThemes.breatheFactor()).getRGB();
        }
        return theme.getAccentColor(0, y).getRGB();
    }


    private boolean riseShouldShow(Module m) {
        if (riseModulesToShow.is("Exclude Render")) return m.getCategory() != Category.Render;
        if (riseModulesToShow.is("Only Bound")) return m.getKey() > 0;
        return true;
    }


    private void riseUpdateText(RiseEntry e, Font font) {
        String tag = e.module.getSuffix();
        e.hasTag = tag != null && !tag.isEmpty() && riseSuffix.getValue();
        String name = e.module.getName();
        if (riseLowercase.getValue()) {
            name = name.toLowerCase();
            if (e.hasTag) tag = tag.toLowerCase();
        }
        if (riseRemoveSpaces.getValue()) {
            name = name.replace(" ", "");
            if (e.hasTag) tag = tag.replace(" ", "");
        }
        e.displayName = name;
        e.displayTag = e.hasTag ? tag : "";
        e.nameWidth = SkiaRenderer.getStringWidth(name, font);
        e.tagWidth = e.hasTag ? SkiaRenderer.getStringWidth(e.displayTag, font) + 3f : 0f;
    }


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
        final Animation slide = new Animation(Easings.EXPO_OUT, 300L);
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


    private static final int NITRO_BG = 0x5A000000;
    private static final int NITRO_TAG_GRAY = 0xFFAAAAAA;


    private static int nitroGradientA(float alpha) {
        HUD hud = instance.getModuleManager().getModule(HUD.class);
        int c = hud != null ? hud.getMainColor().getValue().getRGB() : 0xFF1FA2FF;
        return SkiaRenderer.multiplyAlpha(c, alpha);
    }


    private static int nitroGradientB(float alpha) {
        HUD hud = instance.getModuleManager().getModule(HUD.class);
        int c = hud != null ? hud.getSecondColor().getValue().getRGB() : 0xFFA6FFCB;
        return SkiaRenderer.multiplyAlpha(c, alpha);
    }


    private record NitroRow(String name, String tag, float width, float output, float y) {}

    private record NitroLayout(float maxW, float totalH, List<NitroRow> rows) {}


    private final Map<Module, Animation> nitroAnims = new HashMap<>();

    private Animation nitroAnim(Module m) {
        return nitroAnims.computeIfAbsent(m, k -> {
            Animation a = new Animation(Easings.LINEAR, 150L);
            a.setValue(0f);
            return a;
        });
    }


    private Font nitroFont() {
        float size = nitroFontSize.getValue() * 0.5f;
        Font font = nitroAddon.isEnabled("Minecraft Font")
                ? SkiaFontManager.getFont("nitro-minecraft", size)
                : SkiaFontManager.getFont("nitro-misans", size);
        return font != null ? font : SkiaFontManager.getMedium(size);
    }


    private String nitroNameText(Module m) {
        return nitroAddon.isEnabled("Break Name") ? breakName(m.getName()) : m.getName();
    }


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


    private String nitroTagText(Module m) {
        String tag = m.getSuffix();
        if (tag == null || tag.isEmpty() || nitroTagStyles.is("None")) return null;
        String style = nitroTagStyles.getValue();
        String formatted = String.format(
                style.equals("Custom") ? nitroTagStyle.getValue() + " " : style, tag);
        return " " + formatted;
    }


    private float nitroTextWidth(Module m, Font font) {
        float w = SkiaRenderer.getStringWidth(nitroNameText(m), font);
        String tag = nitroTagText(m);
        if (tag != null) w += SkiaRenderer.getStringWidth(tag, font);
        return w;
    }

    public ArrayListModule() {
        super("ArrayList", "Shows enabled modules.", 0.985f, 0.15f);

        baseSettingsVisible = () -> !style.is("Nitro") && !style.is("Rise");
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
        if (!isHudVisible(client)) return;

        if (style.is("Nitro")) {
            renderNitro(client);
            return;
        }
        if (style.is("Opal")) {
            renderOpal(client);
            return;
        }
        if (style.is("Rise")) {
            renderRise(client);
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
            if (m.getCategory() == Category.HUD) continue;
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
                        float w = row.widthCache * alpha;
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
                float maybeY = y + rowH / 2f + textH / 2f;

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



    private void renderNitro(MinecraftClient client) {
        Font font = nitroFont();
        if (font == null) return;

        float screenW = client.getWindow().getScaledWidth();
        boolean right = getX(screenW) >= screenW / 2f;
        float spacing = nitroSpacing.getValue();


        List<Module> modules = new ArrayList<>();
        for (Module m : instance.getModuleManager().getModuleMap().values()) {
            if (m == this || m.getCategory() == Category.HUD) continue;
            Animation anim = nitroAnim(m);
            if (m.isEnabled() || anim.isRunning()) modules.add(m);
        }
        modules.sort(Comparator.comparingDouble(m -> -nitroTextWidth(m, font)));


        List<NitroRow> draw = new ArrayList<>();
        float offsetY = 0f;
        for (Module m : modules) {
            Animation anim = nitroAnims.get(m);
            anim.animate(m.isEnabled() ? 1f : 0f);
            float output = anim.getValue();
            float width = nitroTextWidth(m, font) + 5f;
            if (output > 0.01f) {
                draw.add(new NitroRow(nitroNameText(m), nitroTagText(m), width, output, offsetY));
            }
            offsetY += spacing * output;
        }

        nitroAnims.keySet().removeIf(m -> !m.isEnabled() && !nitroAnims.get(m).isRunning());
        if (draw.isEmpty()) return;

        float originX = getX(screenW);
        float originY = getY(client.getWindow().getScaledHeight());
        float windowScale = (float) client.getWindow().getScaleFactor();
        float hudScale = getScale();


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






            if (nitroAddon.isEnabled("Background") || backdrop != null) {
                try (PathBuilder pb = new PathBuilder()) {
                    for (NitroRow row : draw) {
                        float w = row.width() * row.output();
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


            int index = 0;
            for (NitroRow row : draw) {
                drawNitroRow(canvas, row, right ? -row.width() : 0f, spacing, font, index, 1f);
                index++;
            }
            canvas.restore();
        });

        if (backdrop != null) backdrop.close();
    }


    private void drawNitroRow(Canvas canvas, NitroRow row, float x, float height,
                              Font font, int index, float alpha) {
        float output = row.output();
        float width = row.width();
        float y = row.y();



        canvas.save();
        float cx = x + width / 2f;
        canvas.translate(cx * (1f - output), y * (1f - output));
        canvas.scale(output, output);


        int color = ColorUtil.applyOpacity(NitroTheme.getClientColor(index), output * alpha);


        if (nitroAddon.isEnabled("Right Bar")) {
            SkiaRenderer.drawRect(canvas, x + width, y, 1f, height, color);
        }


        String name = row.name();
        float nameW = SkiaRenderer.getStringWidth(name, font);
        String tag = row.tag();
        float totalW = nameW + (tag != null ? SkiaRenderer.getStringWidth(tag, font) : 0f);
        float textLeft = x + width / 2f - totalW / 2f;

        float baseline = y + height / 2f + font.getMetrics().getCapHeight() / 2f;
        int tagColor = ColorUtil.applyOpacity(NITRO_TAG_GRAY, output * alpha);

        if (nitroAddon.isEnabled("Glow")) {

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




    private void renderOpal(MinecraftClient client) {
        Font font = opalFont();
        if (font == null) return;

        float screenW = client.getWindow().getScaledWidth();
        boolean right = getX(screenW) >= screenW / 2f;


        List<Module> modules = new ArrayList<>();
        for (Module m : instance.getModuleManager().getModuleMap().values()) {
            if (m == this || m.isHidden()) continue;
            OpalRow row = opalRows.get(m);
            boolean animating = row != null && (row.x.isRunning() || row.y.isRunning() || row.h.isRunning());
            if ((m.isEnabled() || animating) && opalCategoryVisible(m)) modules.add(m);
        }

        for (Module m : modules) {
            OpalRow row = opalRows.computeIfAbsent(m, OpalRow::new);
            opalUpdateText(row);
        }
        modules.sort((a, b) -> Float.compare(
                opalRows.containsKey(b) ? opalRows.get(b).width : 0f,
                opalRows.containsKey(a) ? opalRows.get(a).width : 0f));



        int index = 0;
        for (Module m : modules) {
            OpalRow row = opalRows.get(m);
            boolean visible = m.isEnabled();
            if (visible) {
                float yTarget = index * opalOffset();
                if (!row.yInit) {
                    row.y.setValue(yTarget);
                    row.yInit = true;
                }
                row.y.animate(yTarget);
                index++;
            }
            row.x.animate(visible ? 0f : 1f);
            row.h.animate(visible ? 1f : 0f);
        }

        opalRows.keySet().removeIf(m -> {
            OpalRow row = opalRows.get(m);
            return !m.isEnabled() && !row.x.isRunning() && !row.h.isRunning() && row.x.getValue() >= 0.99f;
        });

        List<OpalRow> draw = new ArrayList<>();
        for (Module m : modules) {
            OpalRow row = opalRows.get(m);
            if (row != null && row.x.getValue() < 0.995f) draw.add(row);
        }
        if (draw.isEmpty()) return;

        float originX = getX(screenW);
        float originY = getY(client.getWindow().getScaledHeight());
        float windowScale = (float) client.getWindow().getScaleFactor();
        float hudScale = getScale();


        Surface surface = SkiaRenderer.getSurface();
        Image backdrop = isBlurEnabled() && surface != null
                ? BlurUtil.captureBackbuffer(surface.getWidth(), surface.getHeight()) : null;
        int fbW = surface != null ? surface.getWidth() : 0;
        int fbH = surface != null ? surface.getHeight() : 0;

        SkiaRenderer.render(canvas -> {
            canvas.save();
            canvas.scale(windowScale, windowScale);
            canvas.translate(originX, originY);
            canvas.scale(hudScale, hudScale);


            try (PathBuilder pb = new PathBuilder()) {
                for (OpalRow row : draw) {
                    float w = row.width + OPAL_BG_PAD;
                    float dx = row.x.getValue() * (row.width + 8f) * (right ? 1f : -1f);
                    float bx = right ? -w + dx : dx;
                    pb.addRect(Rect.makeXYWH(bx, row.y.getValue(), w, opalOffset()));
                }
                try (Path union = pb.build()) {
                    canvas.save();
                    canvas.clipPath(union, ClipMode.INTERSECT, true);
                    if (backdrop != null && fbW > 0 && fbH > 0) {
                        BlurUtil.drawCapturedBackbuffer(canvas, backdrop, fbW, fbH, getBlurRadius(), 1f);
                    }
                    SkiaRenderer.drawRect(canvas, -4096f, -4096f, 8192f, 8192f, OPAL_BG);
                    canvas.restore();
                }
            }


            int colorIndex = 0;
            for (OpalRow row : draw) {
                drawOpalRow(canvas, row, right, font, colorIndex);
                colorIndex++;
            }
            canvas.restore();
        });

        if (backdrop != null) backdrop.close();
    }


    private void drawOpalRow(Canvas canvas, OpalRow row, boolean right, Font font, int index) {
        float fontSize = opalFontSize.getValue();
        float w = row.width + OPAL_BG_PAD;
        float y = row.y.getValue();
        float dx = row.x.getValue() * (row.width + 8f) * (right ? 1f : -1f);
        int color = opalWaveColor(index);

        String barMode = opalBarMode.getValue();

        float baseline = y + fontSize + 1f;

        float textEdge = barMode.equals("Left") ? 2f : barMode.equals("Right") ? 4.25f : 3.5f;

        float textLeft;
        if (right) {

            textLeft = -textEdge - row.width + dx;
        } else {

            textLeft = textEdge + dx;
        }


        if (!barMode.equals("None")) {
            float barX;
            if (right) {
                barX = barMode.equals("Left") ? -w + 2f + dx : -2.5f + dx;
            } else {

                barX = barMode.equals("Left") ? 2f + dx : w - 2.5f + dx;
            }
            SkiaRenderer.drawRRect(canvas, barX + 0.5f, y + 2.5f, 1f, fontSize, 1f, opalShadowColor(color));
            SkiaRenderer.drawRRect(canvas, barX, y + 2f, 1f, fontSize, 1f, color);
        }


        int shadow = 0x40000000;
        SkiaRenderer.drawString(canvas, row.nameText, textLeft + 1f, baseline + 1f, font, shadow);
        SkiaRenderer.drawString(canvas, row.nameText, textLeft, baseline, font, color);
        if (row.suffixText != null) {
            float sx = textLeft + SkiaRenderer.getStringWidth(row.nameText, font);
            SkiaRenderer.drawString(canvas, row.suffixText, sx + 1f, baseline + 1f, font, shadow);
            SkiaRenderer.drawString(canvas, row.suffixText, sx, baseline, font, OPAL_SUFFIX_GRAY);
        }
    }




    private void renderRise(MinecraftClient client) {
        Font font = riseFont();
        if (font == null) return;

        float screenW = client.getWindow().getScaledWidth();
        boolean right = getX(screenW) >= screenW / 2f;
        float moduleSpacing = riseSpacing(font);
        float d2 = riseD2();

        long now = System.currentTimeMillis();
        float dt = Math.min(50f, now - riseLastFrame);
        riseLastFrame = now;


        List<RiseEntry> active = new ArrayList<>();
        for (Module m : instance.getModuleManager().getModuleMap().values()) {
            if (m == this || m.getCategory() == Category.HUD) continue;
            if (!riseShouldShow(m)) continue;
            RiseEntry e = riseEntries.computeIfAbsent(m, RiseEntry::new);
            if (e.animationTime != 0f || m.isEnabled()) active.add(e);
        }
        if (active.isEmpty()) return;


        for (RiseEntry e : active) {
            riseUpdateText(e, font);
        }
        active.sort((a, b) -> Float.compare(b.nameWidth + b.tagWidth, a.nameWidth + a.tagWidth));


        float adv = dt / 100f;
        for (RiseEntry e : riseEntries.values()) {
            e.animationTime = e.module.isEnabled()
                    ? Math.min(e.animationTime + adv, 10f)
                    : Math.max(e.animationTime - adv, 0f);
        }




        float yAcc = 0f;
        float slideK = Math.min(1f, RISE_SLIDE_FACTOR * dt);
        for (RiseEntry e : active) {
            if (e.animationTime == 0f) continue;
            float w = e.nameWidth + e.tagWidth;
            boolean occupying = e.module.isEnabled() || e.animationTime >= 10f;
            e.tx = right ? -(w + 4f) : d2;
            if (!occupying) {
                e.tx += right ? (2f * w + RISE_EDGE_OFFSET) : -(2f * w + RISE_EDGE_OFFSET);
            }
            e.ty = yAcc;
            if (occupying) yAcc += moduleSpacing;

            if (Math.abs(e.x - e.tx) <= 0.5f && Math.abs(e.y - e.ty) <= 0.5f
                    && (e.animationTime == 0f || e.animationTime == 10f)) {
                e.x = e.tx;
                e.y = e.ty;
            } else {
                e.x += (e.tx - e.x) * slideK;
                e.y += (e.ty - e.y) * slideK;
            }
        }

        float originX = getX(screenW);
        float originY = getY(client.getWindow().getScaledHeight());
        float windowScale = (float) client.getWindow().getScaleFactor();
        float hudScale = getScale();
        RiseThemes.Theme theme = riseThemeValue();


        Surface surface = SkiaRenderer.getSurface();
        Image backdrop = riseBackground.is("Normal") && surface != null
                ? BlurUtil.captureBackbuffer(surface.getWidth(), surface.getHeight()) : null;
        int fbW = surface != null ? surface.getWidth() : 0;
        int fbH = surface != null ? surface.getHeight() : 0;

        SkiaRenderer.render(canvas -> {
            canvas.save();
            canvas.scale(windowScale, windowScale);
            canvas.translate(originX, originY);
            canvas.scale(hudScale, hudScale);


            if (riseBackground.is("Normal")) {
                try (PathBuilder pb = new PathBuilder()) {
                    boolean any = false;
                    for (RiseEntry e : active) {
                        if (e.animationTime == 0f) continue;
                        float w = e.nameWidth + e.tagWidth + 3f + d2;
                        float bx = e.x - d2 + (riseFontMode.is("Minecraft") ? 0.5f : 0f);
                        pb.addRect(Rect.makeXYWH(bx, e.y - 3f, w, moduleSpacing));
                        any = true;
                    }
                    if (any) {
                        try (Path union = pb.build()) {
                            canvas.save();
                            canvas.clipPath(union, ClipMode.INTERSECT, true);
                            if (backdrop != null && fbW > 0 && fbH > 0) {
                                BlurUtil.drawCapturedBackbuffer(canvas, backdrop, fbW, fbH, 5f, 1f);
                            }
                            int bgAlpha = (int) Math.max(0f, Math.min(255f, riseBackgroundAlpha.getValue()));
                            SkiaRenderer.drawRect(canvas, -4096f, -4096f, 8192f, 8192f, bgAlpha << 24);
                            canvas.restore();
                        }
                    }
                }
            }


            for (RiseEntry e : active) {
                if (e.animationTime == 0f) continue;
                drawRiseEntry(canvas, e, font, theme, 1f);
            }
            canvas.restore();
        });

        if (backdrop != null) backdrop.close();
    }


    private void drawRiseEntry(Canvas canvas, RiseEntry e, Font font, RiseThemes.Theme theme, float alpha) {
        int color = SkiaRenderer.multiplyAlpha(riseEntryColor(theme, e.y), alpha);
        int tagColor = SkiaRenderer.multiplyAlpha(RISE_TAG_GRAY, alpha);
        float x = e.x;


        float bgCenter = e.y - 3f + riseSpacing(font) / 2f;
        float baseline = bgCenter + font.getMetrics().getCapHeight() / 2f;
        float tagX = x + e.nameWidth + 3f;


        if (riseShaderEffect.is("Glow")) {
            try (Paint glow = new Paint()) {
                glow.setAntiAlias(true);
                glow.setMaskFilter(MaskFilter.makeBlur(FilterBlurMode.NORMAL, 5f));
                glow.setColor(color);
                canvas.drawString(e.displayName, x + 0.5f, baseline, font, glow);
                if (e.hasTag) {
                    glow.setColor(tagColor);
                    canvas.drawString(e.displayTag, tagX + 0.5f, baseline, font, glow);
                }
            }
        } else {
            try (Paint shadow = new Paint()) {
                shadow.setAntiAlias(true);
                shadow.setMaskFilter(MaskFilter.makeBlur(FilterBlurMode.NORMAL, 4f));
                int black = SkiaRenderer.multiplyAlpha(0xFF000000, alpha);
                shadow.setColor(black);
                canvas.drawString(e.displayName, x, baseline, font, shadow);
                if (e.hasTag) {
                    canvas.drawString(e.displayTag, tagX, baseline, font, shadow);
                }
            }
        }


        if (riseDropShadow.getValue()) {
            int ds = SkiaRenderer.multiplyAlpha(0xFF000000, alpha);
            SkiaRenderer.drawString(canvas, e.displayName, x + 0.5f, baseline + 0.5f, font, ds);
            if (e.hasTag) {
                SkiaRenderer.drawString(canvas, e.displayTag, tagX + 0.5f, baseline + 0.5f, font, ds);
            }
        }


        SkiaRenderer.drawString(canvas, e.displayName, x, baseline, font, color);
        if (e.hasTag) {
            SkiaRenderer.drawString(canvas, e.displayTag, tagX, baseline, font, tagColor);
        }


        if (riseSidebar.getValue()) {
            float sbx = x + e.nameWidth + e.tagWidth + 2f;
            float sby = e.y - 1.5f;
            if (riseShaderEffect.is("Glow")) {
                try (Paint sp = new Paint()) {
                    sp.setAntiAlias(true);
                    sp.setColor(color);
                    sp.setMaskFilter(MaskFilter.makeBlur(FilterBlurMode.NORMAL, 5f));
                    canvas.drawRRect(RRect.makeXYWH(sbx, sby, 2f, 9f, 1f), sp);
                }
            } else {
                try (Paint sp = new Paint()) {
                    sp.setAntiAlias(true);
                    sp.setColor(SkiaRenderer.multiplyAlpha(0xFF000000, alpha));
                    sp.setMaskFilter(MaskFilter.makeBlur(FilterBlurMode.NORMAL, 4f));
                    canvas.drawRRect(RRect.makeXYWH(sbx, sby, 2f, 9f, 1f), sp);
                }
            }
            SkiaRenderer.drawRRect(canvas, sbx, sby, 2f, 9f, 1f, color);
        }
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
        return getGradientOffset(new Color(255, 129, 202), new Color(255, 15, 0), base);
    }



    private record LayoutRow(String text, float width, float y) {}
    private record Layout(float maxW, float totalH, List<LayoutRow> rows) {}


    private record OpalLayout(float maxW, float totalH, List<OpalRow> rows) {}

    private OpalLayout computeOpalLayout() {
        Font font = opalFont();
        if (font == null) return new OpalLayout(0f, 0f, List.of());

        List<Module> modules = new ArrayList<>();
        for (Module m : instance.getModuleManager().getModuleMap().values()) {
            if (m == this || m.isHidden()) continue;
            if (m.isEnabled() && opalCategoryVisible(m)) modules.add(m);
        }
        List<OpalRow> out = new ArrayList<>(modules.size());
        float maxW = 0f;
        for (Module m : modules) {
            OpalRow row = new OpalRow(m);
            opalUpdateText(row);
            maxW = Math.max(maxW, row.width + OPAL_BG_PAD);
            out.add(row);
        }
        out.sort((a, b) -> Float.compare(b.width, a.width));
        return new OpalLayout(maxW, out.size() * opalOffset(), out);
    }


    private record RiseLayout(float maxW, float totalH, List<RiseEntry> rows) {}

    private RiseLayout computeRiseLayout() {
        Font font = riseFont();
        if (font == null) return new RiseLayout(0f, 0f, List.of());
        float spacing = riseSpacing(font);
        float d2 = riseD2();

        List<RiseEntry> rows = new ArrayList<>();
        for (Module m : instance.getModuleManager().getModuleMap().values()) {
            if (m == this || m.getCategory() == Category.HUD) continue;
            if (!m.isEnabled() || !riseShouldShow(m)) continue;
            RiseEntry e = new RiseEntry(m);
            riseUpdateText(e, font);
            rows.add(e);
        }
        rows.sort((a, b) -> Float.compare(b.nameWidth + b.tagWidth, a.nameWidth + a.tagWidth));

        float maxTotal = 0f;
        for (RiseEntry e : rows) {
            maxTotal = Math.max(maxTotal, e.nameWidth + e.tagWidth);
        }

        return new RiseLayout(d2 + maxTotal + 4f, rows.size() * spacing, rows);
    }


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
            if (m.getCategory() == Category.HUD) continue;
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
        if (style.is("Opal")) {
            return Math.max(10f, computeOpalLayout().maxW * getScale());
        }
        if (style.is("Rise")) {
            return Math.max(10f, computeRiseLayout().maxW * getScale());
        }
        return Math.max(10f, computeLayout().maxW * getScale());
    }

    @Override
    public float getHudHeight() {
        if (style.is("Nitro")) {
            return Math.max(10f, computeNitroLayout().totalH * getScale());
        }
        if (style.is("Opal")) {
            return Math.max(10f, computeOpalLayout().totalH * getScale());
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
        if (style.is("Opal")) {
            return renderOpalPreview(canvas, slotX, slotY, alpha);
        }
        if (style.is("Rise")) {
            return renderRisePreview(canvas, slotX, slotY, alpha);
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


    private boolean renderOpalPreview(Canvas canvas, float slotX, float slotY, float alpha) {
        Font font = opalFont();
        if (font == null) return false;
        OpalLayout layout = computeOpalLayout();
        if (layout.rows().isEmpty()) return false;

        float screenW = mc.getWindow().getScaledWidth();
        boolean right = getX(screenW) >= screenW / 2f;
        float maxW = layout.maxW();
        float offset = opalOffset();

        canvas.save();
        canvas.translate(slotX, slotY);
        canvas.scale(getScale(), getScale());


        try (PathBuilder pb = new PathBuilder()) {
            for (int i = 0; i < layout.rows().size(); i++) {
                OpalRow row = layout.rows().get(i);
                float y = i * offset;
                float bx = right ? maxW - row.width - OPAL_BG_PAD : 0f;
                pb.addRect(Rect.makeXYWH(bx, y, row.width + OPAL_BG_PAD, offset));
            }
            try (Path union = pb.build()) {
                try (Paint bp = new Paint()) {
                    bp.setColor(SkiaRenderer.multiplyAlpha(OPAL_BG, alpha));
                    canvas.drawPath(union, bp);
                }
            }
        }


        for (int i = 0; i < layout.rows().size(); i++) {
            OpalRow row = layout.rows().get(i);
            row.x.setValue(0f);
            row.y.setValue(i * offset);
            row.h.setValue(1f);


            canvas.save();
            canvas.translate(right ? maxW : 0f, 0f);
            drawOpalRow(canvas, row, right, font, i);
            canvas.restore();
        }
        canvas.restore();
        return true;
    }


    private boolean renderRisePreview(Canvas canvas, float slotX, float slotY, float alpha) {
        Font font = riseFont();
        if (font == null) return false;
        RiseLayout layout = computeRiseLayout();
        if (layout.rows().isEmpty()) return false;

        float screenW = mc.getWindow().getScaledWidth();
        boolean right = getX(screenW) >= screenW / 2f;
        float spacing = riseSpacing(font);
        float d2 = riseD2();
        float maxW = layout.maxW();
        RiseThemes.Theme theme = riseThemeValue();

        canvas.save();
        canvas.translate(slotX, slotY);
        canvas.scale(getScale(), getScale());


        if (riseBackground.is("Normal")) {
            int bgAlpha = (int) Math.max(0f, Math.min(255f, riseBackgroundAlpha.getValue() * alpha));
            for (int i = 0; i < layout.rows().size(); i++) {
                RiseEntry e = layout.rows().get(i);
                float ex = right ? maxW - (e.nameWidth + e.tagWidth) - 4f : d2;
                float w = e.nameWidth + e.tagWidth + 3f + d2;
                SkiaRenderer.drawRect(canvas, ex - d2, i * spacing - 3f, w, spacing, bgAlpha << 24);
            }
        }


        for (int i = 0; i < layout.rows().size(); i++) {
            RiseEntry e = layout.rows().get(i);
            e.animationTime = 10f;
            e.x = right ? maxW - (e.nameWidth + e.tagWidth) - 4f : d2;
            e.y = i * spacing;
            drawRiseEntry(canvas, e, font, theme, alpha);
        }
        canvas.restore();
        return true;
    }
}
