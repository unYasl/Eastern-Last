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

///Skid by Yasl
// 水印，Eastern/Southside/Nitro 三套Styles，Nitro 还能换图标/文字/Lottie 模式,eastern风格其实仿的ssng，并不好看，建议只用nitro的
public class WatermarkModule extends HUDModule {


    public final ModeValue style = new ModeValue("Style", "Eastern", "Eastern", "Southside", "Nitro");

    public final BoolValue showVersion = new BoolValue("Show Version", true, () -> style.is("Eastern"));
    public final BoolValue showFps = new BoolValue("Show FPS", true, () -> style.is("Eastern"));
    public final BoolValue showPing = new BoolValue("Show Ping", true, () -> style.is("Eastern"));
    public final ColorValue bgColor = new ColorValue("Background Color", new Color(0x18, 0x1B, 0x21), () -> style.is("Eastern"));
    public final NumberValue opacity = new NumberValue("Opacity", 80F, 0F, 100F, 1F, () -> style.is("Eastern"));
    public final NumberValue scalePct = new NumberValue("Scale", 100F, 50F, 200F, 5F);

    public final ModeValue nitroMode = new ModeValue("Mode", "Icon",
            () -> style.is("Nitro"), "Icon", "Text", "Russian", "Anby", "Test", "Adjust");
    public final BoolValue nitroShadow = new BoolValue("Shadow", false,
            () -> style.is("Nitro") && nitroMode.is("Russian"));

    public final BoolValue nitroBlur = new BoolValue("Blur", true,
            () -> style.is("Nitro") && nitroMode.is("Russian"));
    public final NumberValue nitroBlurRadius = new NumberValue("Blur Radius", 14F, 0F, 40F, 1F,
            () -> style.is("Nitro") && nitroMode.is("Russian"));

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


    private static final float FONT_SIZE = 12f;
    private static final float H = 30f;
    private static final float PAD_X = 10f;
    private static final float LOGO = 20f;
    private static final float LOGO_GAP = 7f;
    private static final float SEG_GAP = 6f;
    private static final float RADIUS = 8f;









    private static final float SS_H = 20f;
    private static final float SS_FONT = 10f;
    private static final float SS_LOGO_OVERHANG = 14.5f;
    private static final float SS_SHADOW_SIGMA = 5f;
    private static final float SS_SHADOW_SPREAD = 5f;
    private static final int SS_SHADOW_COLOR = 0x7F000000;
    private static final int SS_BG = 0x64000000;
    private static final float SS_GLOW_SIGMA = 1.5f;
    private static final float SS_GLOW_SPREAD = 0.5f;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int WHITE_60 = 0x99FFFFFF;
    private static final int WHITE_40 = 0x66FFFFFF;
    private static final float SHADOW_SPREAD = 2f;


    private static final float NITRO_H = 20f;
    private static final float NITRO_LOGO_R = 6f;
    private static final float NITRO_INFO_R = 4f;
    private static final float NITRO_GAP = 10f;
    private static final float NITRO_MAIN_SIZE = 18f;
    private static final float NITRO_LOGO_SIZE = 26f;
    private static final float NITRO_INFO_ICON_SIZE = 18f;
    private static final float NITRO_ICON_SIZE = 80f;
    private static final float NITRO_TEXT_SIZE = 30f;
    private static final float NITRO_ADJUST_SIZE = 22f;
    private static final float NITRO_ANBY_SIZE = 64f;
    private static final float NITRO_ANBY_R = 12f;
    private static final int NITRO_GRAY = 0xFF808080;


    private static io.github.humbleui.skija.Font nitroFont(String name, float size) {
        return SkiaFontManager.getFont(name, size * 0.5f);
    }

    private final Consumer<RenderSkiaEvent> renderListener = this::onRender;

    public WatermarkModule() {
        super("Watermark", "Displays client name, version and stats.", 0.01f, 0.04f);

        baseSettingsVisible = () -> !style.is("Nitro");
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



    private boolean isSouthside() {
        return style.is("Southside");
    }

    private boolean isNitro() {
        return style.is("Nitro");
    }




    private record NitroInfoSegment(String iconChar, String text) {}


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
        infoWidth += 2f;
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

            var font = SkiaFontManager.getInterSemiBold(SS_FONT);
            if (font == null) return 90f;
            float capsuleW = 5f + 1f + 2.5f + SkiaRenderer.getStringWidth("EASTERN", font) + 3.5f;
            return SS_LOGO_OVERHANG + capsuleW;
        }
        var font = SkiaFontManager.getInterSemiBold(FONT_SIZE);
        var fontR = SkiaFontManager.getInterRegular(FONT_SIZE - 1.5f);
        if (font == null || fontR == null) return 90f;

        float w = PAD_X;
        w += LOGO + LOGO_GAP;
        w += SkiaRenderer.getStringWidth("EASTERN", font);
        int segs = 0;
        if (showVersion.getValue()) { w += seg(segs++, fontR) + SkiaRenderer.getStringWidth(Eastern.version, fontR); }
        if (showFps.getValue()) { w += seg(segs++, fontR) + SkiaRenderer.getStringWidth(fpsText(), fontR); }
        if (showPing.getValue()) {
            MinecraftClient c = MinecraftClient.getInstance();
            w += seg(segs, fontR) + SkiaRenderer.getStringWidth(pingText(c), fontR);
        }
        return w + PAD_X;
    }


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



    private void onRender(RenderSkiaEvent event) {
        MinecraftClient client = event.client();
        if (client == null || client.getWindow() == null || client.player == null || client.world == null) return;
        if (!isHudVisible(client)) return;

        float w = computeWidth();


        float windowScale = (float) client.getWindow().getScaleFactor();
        float hudScale = getScale();
        float originX = getX(client.getWindow().getScaledWidth());
        float originY = getY(client.getWindow().getScaledHeight());


        boolean russianBlur = isNitro() && nitroMode.is("Russian")
                && nitroBlur.getValue() && nitroBlurRadius.getValue() > 0.05f;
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




        if (backdrop != null && fbW > 0 && fbH > 0 && alpha > 0.06f) {
            float blurSigma = nitroBlurRadius.getValue();
            canvas.save();
            SkiaRenderer.clipSquircle(canvas, x, yTop, logoWidth, height, NITRO_LOGO_R, ClipMode.INTERSECT);
            BlurUtil.drawCapturedBackbuffer(canvas, backdrop, fbW, fbH, blurSigma, alpha);
            canvas.restore();

            canvas.save();
            SkiaRenderer.clipSquircle(canvas, infoX, yTop, infoWidth, height, NITRO_INFO_R, ClipMode.INTERSECT);
            BlurUtil.drawCapturedBackbuffer(canvas, backdrop, fbW, fbH, blurSigma, alpha);
            canvas.restore();
        }


        SkiaRenderer.drawSquircle(canvas, x, yTop, logoWidth, height, NITRO_LOGO_R, bg, shadowFilter);




        float textX = x + 6f;
        SkiaRenderer.drawString(canvas, "N", textX,
                iconBaselineCentered(logo, "N", yTop + height / 2f), logo,
                SkiaRenderer.multiplyAlpha(clientColor, alpha));
        textX += qWidth;
        if (nitroShowVersion.getValue()) {

            float textBase = topToBaseline(main, yTop + 4f + 2.5f);
            SkiaRenderer.drawString(canvas, " | ", textX, textBase, main,
                    SkiaRenderer.multiplyAlpha(NITRO_GRAY, alpha));
            textX += separatorWidth;
            drawNitroFadeText(canvas, Eastern.version, textX, textBase, main, alpha);
        }


        SkiaRenderer.drawSquircle(canvas, infoX, yTop, infoWidth, height, NITRO_INFO_R, bg, shadowFilter);



        float infoBase = yTop + height / 2f + main.getMetrics().getCapHeight() / 2f;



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
                        SkiaRenderer.multiplyAlpha(clientColor, alpha));
                ix += SkiaRenderer.getStringWidth(seg.iconChar(), icon) + 4f;
            }
            SkiaRenderer.drawString(canvas, seg.text(), ix, infoBase, main,
                    SkiaRenderer.multiplyAlpha(WHITE, alpha));
            ix += SkiaRenderer.getStringWidth(seg.text(), main);
            segFirst = false;
        }
    }


    private static void drawNitroFadeText(Canvas canvas, String text, float x, float baseline,
                                          io.github.humbleui.skija.Font font, float alpha) {
        for (int i = 0; i < text.length(); i++) {
            String ch = String.valueOf(text.charAt(i));
            SkiaRenderer.drawString(canvas, ch, x, baseline, font,
                    SkiaRenderer.multiplyAlpha(NitroTheme.getClientColor(i), alpha));
            x += SkiaRenderer.getStringWidth(ch, font);
        }
    }



    private io.github.humbleui.skija.skottie.Animation nitroTestAnimation;
    private final io.github.humbleui.skija.sksg.InvalidationController nitroTestIc =
            new io.github.humbleui.skija.sksg.InvalidationController();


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


    private void drawNitroTest(Canvas canvas, float x, float yTop, float alpha) {
        io.github.humbleui.skija.skottie.Animation animation = nitroTestAnimation();
        if (animation == null) return;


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


        io.github.humbleui.skija.Font main = nitroFont("nitro-misans", NITRO_MAIN_SIZE);
        if (main != null) {
            SkiaRenderer.drawString(canvas, "w: " + w + ", h: " + h,
                    x + 10f, topToBaseline(main, yTop + 10f), main,
                    SkiaRenderer.multiplyAlpha(WHITE, alpha));
        }
    }


    private void drawNitroIcon(Canvas canvas, float x, float yTop, float alpha) {
        io.github.humbleui.skija.Font logo = nitroFont("nitro-icon", NITRO_ICON_SIZE);
        if (logo == null) return;

        int color = NitroTheme.getClientColor(4);
        try (Paint paint = new Paint()) {
            paint.setColor(SkiaRenderer.multiplyAlpha(color, alpha));
            paint.setAntiAlias(true);
            paint.setMaskFilter(io.github.humbleui.skija.MaskFilter.makeBlur(
                    io.github.humbleui.skija.FilterBlurMode.SOLID, 10f));
            canvas.drawString("N", x + 10f, iconTopToBaseline(logo, "N", yTop + 10f), logo, paint);
        }
    }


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


    private void drawNitroAdjust(Canvas canvas, float x, float yTop, float alpha) {
        io.github.humbleui.skija.Font font = nitroFont("nitro-verdana", NITRO_ADJUST_SIZE);
        if (font == null) return;
        String first = "N";
        String rest = "itro";
        float baseline = topToBaseline(font, yTop + 4f);
        int clientColor = NitroTheme.getClientColor(1);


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


    private static float topToBaseline(io.github.humbleui.skija.Font font, float top) {
        return top + font.getMetrics().getCapHeight();
    }


    private static float iconTopToBaseline(io.github.humbleui.skija.Font font, String glyph, float top) {
        io.github.humbleui.types.Rect b = font.measureText(glyph);
        return top - b.getTop();
    }


    private static float iconBaselineCentered(io.github.humbleui.skija.Font font, String glyph, float centerY) {
        io.github.humbleui.types.Rect b = font.measureText(glyph);
        return centerY - (b.getTop() + b.getBottom()) / 2f;
    }


    private void drawSouthside(Canvas canvas, float x, float yTop, float w, float alpha) {
        var font = SkiaFontManager.getInterSemiBold(SS_FONT);
        if (font == null) return;

        float th = font.getMetrics().getHeight();
        float textW = SkiaRenderer.getStringWidth("EASTERN", font);
        float capsuleW = 5f + 1f + 2.5f + textW + 3.5f;


        float cx = x + SS_LOGO_OVERHANG, cy = yTop + 4.5f;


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


        SkiaRenderer.drawRect(canvas, cx, cy, capsuleW, th, SkiaRenderer.multiplyAlpha(SS_BG, alpha));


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


        OneConfigIcon.drawPng(canvas, "icon.png", x, yTop, 20f, 20f);


        float textX = bx + bw + 2.5f;
        float baseline = cy + 1f + (th + font.getMetrics().getCapHeight()) / 2f;
        SkiaRenderer.drawString(canvas, "EASTERN", textX, baseline, font, SkiaRenderer.multiplyAlpha(WHITE, alpha));
    }


    private void drawEastern(Canvas canvas, float x, float yTop, float w,
                             Image backdrop, int fbW, int fbH, float alpha) {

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
