package com.eastern.module.impl.hud;

import com.eastern.event.EventBus;
import com.eastern.event.impl.RenderSkiaEvent;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.module.value.impl.NumberValue;
import com.eastern.music.MusicController;
import com.eastern.music.MusicLibrary;
import com.eastern.music.MusicPlayerEngine;
import com.eastern.ui.oneconfig.OneConfigIcon;
import com.eastern.util.font.SkiaFontManager;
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

import java.util.function.Consumer;


public class MusicHudModule extends HUDModule {


    public final BoolValue showCover = new BoolValue("Show Cover", true);
    public final BoolValue showArtist = new BoolValue("Show Artist", true);
    public final BoolValue showTime = new BoolValue("Show Time", true);
    public final BoolValue hideWhenInactive = new BoolValue("Hide When Inactive", false);
    public final NumberValue radius = new NumberValue("Corner Radius", 0F, 0F, 16F, 1F);
    public final NumberValue scalePct = new NumberValue("Scale", 100F, 50F, 200F, 5F);


    private static final float H = 44f;
    private static final float PAD = 8f;
    private static final float COVER = 28f;
    private static final float GAP = 9f;
    private static final float BAR_H = 2.5f;
    private static final float MIN_TEXT_W = 110f;
    private static final float MIN_W = 150f;

    private static final int BG = 0x64202020;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int WHITE_60 = 0x99FFFFFF;
    private static final int WHITE_25 = 0x40FFFFFF;
    private static final int TRACK = 0x33FFFFFF;
    private static final float SHADOW_SPREAD = 2f;

    private final Consumer<RenderSkiaEvent> renderListener = this::onRender;

    public MusicHudModule() {
        super("MusicHUD", "Displays current song info with progress bar.", 0.01f, 0.85f);
        setEnabled(true);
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



    private static String demoTitle() { return "Demo Song"; }
    private static String demoArtist() { return "Eastern Client"; }

    private static io.github.humbleui.skija.Font titleFont() { return SkiaFontManager.getMedium(12f); }
    private static io.github.humbleui.skija.Font artistFont() { return SkiaFontManager.getRegular(9.5f); }

    private static boolean hasSong() {
        return MusicController.session.current() != null;
    }

    private String titleText() {
        MusicLibrary.Song s = MusicController.session.current();
        return s != null ? s.title() : demoTitle();
    }

    private String artistText() {
        MusicLibrary.Song s = MusicController.session.current();
        return s != null ? s.artist() : demoArtist();
    }

    private float textStartX() {
        return PAD + (showCover.getValue() ? COVER + GAP : 0f);
    }

    private float computeWidth() {
        var tf = titleFont();
        var af = artistFont();
        if (tf == null || af == null) return 170f;

        float tw = SkiaRenderer.getStringWidth(ellipsize(titleText(), tf), tf);
        float aw = showArtist.getValue()
                ? SkiaRenderer.getStringWidth(ellipsize(artistText(), af), af) : 0f;
        if (showTime.getValue()) {
            var df = SkiaFontManager.getRegular(9.5f);
            if (df != null) {

                aw += 10f + SkiaRenderer.getStringWidth("0:00 / 0:00", df);
            }
        }
        return Math.max(MIN_W, textStartX() + Math.max(Math.max(tw, aw), MIN_TEXT_W) + PAD);
    }

    @Override
    public float getHudWidth() {
        return computeWidth() * getScale();
    }

    @Override
    public float getHudHeight() {
        return H * getScale();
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

        if (hideWhenInactive.getValue() && !hasSong()) return;

        float w = computeWidth();

        float windowScale = (float) client.getWindow().getScaleFactor();
        float hudScale = getScale();
        float originX = getX(client.getWindow().getScaledWidth());
        float originY = getY(client.getWindow().getScaledHeight());

        boolean wantBlur = isBlurEnabled();
        Surface surface = SkiaRenderer.getSurface();
        Image backdrop = wantBlur && surface != null
                ? BlurUtil.captureBackbuffer(surface.getWidth(), surface.getHeight()) : null;

        SkiaRenderer.render(canvas -> {
            canvas.save();
            canvas.scale(windowScale, windowScale);
            canvas.translate(originX, originY);
            canvas.scale(hudScale, hudScale);
            draw(canvas, 0f, -H, w, backdrop,
                    surface != null ? surface.getWidth() : 0, surface != null ? surface.getHeight() : 0, 1f);
            canvas.restore();
        });

        if (backdrop != null) backdrop.close();
    }


    private void draw(Canvas canvas, float x, float yTop, float w,
                      Image backdrop, int fbW, int fbH, float alpha) {
        float r = Math.max(0f, Math.min(H / 2f, radius.getValue()));


        if (isShadowEnabled()) {
            float sr = getShadowRadius();
            try (Paint sp = new Paint()) {
                sp.setColor(SkiaRenderer.multiplyAlpha(0x55000000, alpha));
                sp.setImageFilter(ImageFilter.makeBlur(sr, sr, FilterTileMode.DECAL));
                canvas.save();
                SkiaRenderer.clipRRect(canvas, x - SHADOW_SPREAD, yTop - SHADOW_SPREAD,
                        w + 2f * SHADOW_SPREAD, H + 2f * SHADOW_SPREAD, r + SHADOW_SPREAD, ClipMode.DIFFERENCE);
                canvas.drawRRect(io.github.humbleui.types.RRect.makeXYWH(x - SHADOW_SPREAD, yTop - SHADOW_SPREAD,
                        w + 2f * SHADOW_SPREAD, H + 2f * SHADOW_SPREAD, r + SHADOW_SPREAD), sp);
                canvas.restore();
            }
        }


        canvas.save();
        SkiaRenderer.clipRRect(canvas, x, yTop, w, H, r, ClipMode.INTERSECT);
        if (backdrop != null && fbW > 0 && fbH > 0 && alpha > 0.06f) {
            BlurUtil.drawCapturedBackbuffer(canvas, backdrop, fbW, fbH, getBlurRadius(), alpha);
        }
        SkiaRenderer.drawRRect(canvas, x, yTop, w, H, r, SkiaRenderer.multiplyAlpha(BG, alpha));
        canvas.restore();


        if (showCover.getValue()) {
            float cx = x + PAD, cy = yTop + PAD;
            SkiaRenderer.drawRRect(canvas, cx, cy, COVER, COVER, 6f, SkiaRenderer.multiplyAlpha(0xFF1E222B, alpha));
            MusicLibrary.Song s = MusicController.session.current();
            Image cover = s != null ? MusicLibrary.cover(s.coverUrl()) : null;
            if (cover != null) {
                canvas.save();
                SkiaRenderer.clipRRect(canvas, cx, cy, COVER, COVER, 6f, ClipMode.INTERSECT);
                canvas.drawImageRect(cover,
                        io.github.humbleui.types.Rect.makeWH(cover.getWidth(), cover.getHeight()),
                        io.github.humbleui.types.Rect.makeXYWH(cx, cy, COVER, COVER),
                        io.github.humbleui.skija.SamplingMode.LINEAR, null, true);
                canvas.restore();
            } else {
                OneConfigIcon.draw(canvas, OneConfigIcon.MUSIC, cx + COVER / 2f - 5f, cy + COVER / 2f - 5f,
                        10f, 10f, SkiaRenderer.multiplyAlpha(WHITE_25, alpha));
            }
        }

        var tf = titleFont();
        var af = artistFont();
        if (tf == null || af == null) return;

        float tx = x + textStartX();
        float textW = w - textStartX() - PAD;

        float titleY = yTop + 15f;
        SkiaRenderer.drawString(canvas, ellipsize(titleText(), tf), tx,
                titleY + tf.getMetrics().getCapHeight() / 2f, tf, SkiaRenderer.multiplyAlpha(WHITE, alpha));


        MusicPlayerEngine e = MusicPlayerEngine.INSTANCE;
        boolean playing = e.getState() == MusicPlayerEngine.State.PLAYING;
        long dur = e.getDurationMs();
        long pos = Math.min(e.getPositionMs(), dur > 0 ? dur : e.getPositionMs());

        float artistY = yTop + 27f;
        if (showArtist.getValue()) {
            float timeReserve = showTime.getValue() && dur > 0
                    ? timeWidth(pos, dur) + 10f : 0f;
            String artist = ellipsizeTo(artistText(), af, textW - timeReserve);
            SkiaRenderer.drawString(canvas, artist, tx,
                    artistY + af.getMetrics().getCapHeight() / 2f, af, SkiaRenderer.multiplyAlpha(WHITE_60, alpha));
        }
        if (showTime.getValue() && dur > 0) {
            var df = SkiaFontManager.getRegular(9.5f);
            if (df != null) {
                String t = fmtTime(pos) + " / " + fmtTime(dur);
                SkiaRenderer.drawString(canvas, t, x + w - PAD - SkiaRenderer.getStringWidth(t, df),
                        artistY + df.getMetrics().getCapHeight() / 2f, df,
                        SkiaRenderer.multiplyAlpha(WHITE_60, alpha));
            }
        }


        float barY = yTop + 35.5f;
        float ratio = dur > 0 ? Math.min(1f, pos / (float) dur) : (hasSong() ? 0f : 0.35f);
        SkiaRenderer.drawRRect(canvas, tx, barY, textW, BAR_H, BAR_H / 2f, SkiaRenderer.multiplyAlpha(TRACK, alpha));
        if (ratio > 0.003f) {
            int fill = playing ? accentColor() : WHITE_60;
            SkiaRenderer.drawRRect(canvas, tx, barY, Math.max(BAR_H, textW * ratio), BAR_H, BAR_H / 2f,
                    SkiaRenderer.multiplyAlpha(fill, alpha));
        }
    }


    private static int accentColor() {
        try {
            var hud = EasternHolder.hud();
            return hud != null ? hud.getColor() : 0xFF4F8CFF;
        } catch (Throwable t) {
            return 0xFF4F8CFF;
        }
    }


    private static final class EasternHolder {
        static com.eastern.module.impl.render.HUD hud() {
            try {
                return com.eastern.Eastern.instance.getModuleManager()
                        .getModule(com.eastern.module.impl.render.HUD.class);
            } catch (Throwable t) {
                return null;
            }
        }
    }

    private static float timeWidth(long pos, long dur) {
        var df = SkiaFontManager.getRegular(9.5f);
        if (df == null) return 46f;
        return SkiaRenderer.getStringWidth(fmtTime(pos) + " / " + fmtTime(dur), df);
    }

    private static String fmtTime(long ms) {
        if (ms <= 0) return "0:00";
        long s = ms / 1000;
        return s >= 3600
                ? String.format(java.util.Locale.ROOT, "%d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60)
                : String.format(java.util.Locale.ROOT, "%d:%02d", s / 60, s % 60);
    }

    private static String ellipsize(String text, io.github.humbleui.skija.Font font) {
        return ellipsizeTo(text, font, 160f);
    }

    private static String ellipsizeTo(String text, io.github.humbleui.skija.Font font, float maxW) {
        if (maxW <= 8f || SkiaRenderer.getStringWidth(text, font) <= maxW) return text;
        while (text.length() > 1 && SkiaRenderer.getStringWidth(text + "...", font) > maxW) {
            text = text.substring(0, text.length() - 1);
        }
        return text + "...";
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
