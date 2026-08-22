package com.eastern.module.impl.hud;

import com.eastern.event.EventBus;
import com.eastern.event.impl.RenderSkiaEvent;
import com.eastern.module.value.impl.NumberValue;
import com.eastern.util.IMinecraft;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.network.SpotifyAPI;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.ClipMode;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.Image;
import io.github.humbleui.skija.ImageFilter;
import io.github.humbleui.skija.FilterTileMode;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.PaintMode;
import io.github.humbleui.skija.SamplingModeAnisotropic;
import io.github.humbleui.types.Rect;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.URL;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Spotify —— Nitro ui/widget/impl/Spotify.java 1:1 移植（作者 Hoshimi Miyabi）。
 * <p>
 * Nitro 原绘制序列（width=150 height=20）：
 * - 首次渲染 lazy init SpotifyAPI（clientID 硬编码 + PKCE 授权 + 4030 回调）
 * - 黑色圆角矩形 (x+5, y, 150, 20, r12) + 白 50% 1px 描边
 * - 专辑封面 12×12 squircle clip（r12）+ blur 0.25 drawImageRect at (x+13, y+4)
 * - 歌名 ROBOTO 16 居中 at (x+77.5, y+6)
 * - 进度环（drawArc shader）：中心 (x+136, y+3.5) 直径 14，band 半径 [0.2, 0.62]，
 *   背景环 360° color2.darker() + 进度环 [0, progress] color2.brighter()（起点左侧顺时针）
 * - progress = 360 × progress_ms / duration_ms
 * - color2 = 封面平均色 imageColor 的 darker(0.65)（HSB 亮度 &lt; 0.5 时用 brighter(0.65)）
 * <p>
 * Eastern 适配：
 * - Widget 体系 → HUDModule（EditHUD 拖动 + Scale 缩放，SessionInfo 同款惯例）
 * - 封面加载：NativeImage/TextureManager → 直接 Skia Image 缓存（Map&lt;albumId, Image&gt;），
 *   平均色算法 1:1（全像素步长 1 平均 RGB）；下载改异步（Nitro 同步 ImageIO.read 会卡渲染帧）
 * - 进度环 GL ArcShader → Skia stroke arc（同几何：oval 半径 (0.2+0.42)×7=4.34，
 *   strokeWidth 0.42×7=2.94；shader 角度起点左侧顺时针 ↔ Skia drawArc(180, sweep)）
 * - 字号语义：Nitro FontSet.ROBOTO 16 → nitro-roboto 8px（×0.5 惯例）
 */
public class SpotifyModule extends HUDModule implements IMinecraft {

    // ===== Nitro 几何（Spotify.render 1:1）=====
    public static final float HEIGHT = 20f;
    public static final float ALBUM_COVER_SIZE = HEIGHT;
    private static final float PLAYER_WIDTH = 135f;
    private static final float WIDTH = ALBUM_COVER_SIZE + PLAYER_WIDTH;   // 155
    private static final float BG_W = PLAYER_WIDTH + 15f;                 // 150（Nitro setWidth）
    private static final float BG_X_OFF = ALBUM_COVER_SIZE - 15f;         // 5
    private static final float RADIUS = 12f;
    private static final float COVER = 12f;
    private static final float COVER_X = BG_X_OFF + 8f;                   // 13
    private static final float COVER_Y = 4f;

    private static final Color WHITE_50 = new Color(255, 255, 255, 128);  // ColorUtil.applyOpacity(WHITE, 0.5f)

    // ===== Eastern 设置（Nitro 原版无设置项；Scale 为 EditHUD 惯例）=====
    public final NumberValue scalePct = new NumberValue("Scale", 100F, 50F, 200F, 5F);

    // ===== Nitro 状态（1:1）=====
    public SpotifyAPI api;
    private se.michaelthelin.spotify.model_objects.specification.Track currentTrack;
    private se.michaelthelin.spotify.model_objects.miscellaneous.CurrentlyPlayingContext currentPlayingContext;
    public boolean playingMusic;
    private boolean downloadedCover;

    private volatile Color imageColor = Color.WHITE;

    // 封面缓存（Nitro TEXTURE_MAP 等价：albumId → Skia Image）
    private final Map<String, Image> coverCache = new HashMap<>();
    private final Set<String> requestedAlbums = new HashSet<>();

    private final java.util.function.Consumer<RenderSkiaEvent> renderListener = this::onRender;

    public SpotifyModule() {
        super("Spotify", "Nitro Spotify widget: now playing with cover and progress ring.", 0.70f, 0.18f);
        baseSettingsVisible = () -> false;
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

    @Override
    public float getHudWidth() {
        return BG_W * getScale();
    }

    @Override
    public float getHudHeight() {
        return HEIGHT * getScale();
    }

    // ========== 渲染 ==========

    private void onRender(RenderSkiaEvent event) {
        var client = event.client();
        if (client == null || client.getWindow() == null || client.player == null || client.world == null) return;
        if (client.currentScreen != null) {
            if (client.currentScreen instanceof com.eastern.ui.hud.HUDDesignerScreen) return;
            if (!(client.currentScreen instanceof net.minecraft.client.gui.screen.ChatScreen)
                    && !(client.currentScreen instanceof com.eastern.ui.clickgui.ClickGuiScreen)
                    && !(client.currentScreen instanceof com.eastern.ui.oneconfig.OneConfigStyleGuiScreen)) return;
        }

        // Nitro：首次渲染 lazy init（build + startConnection 打开浏览器授权）
        if (api == null) {
            String clientID = "4adb9cbf858d4d559d044d06e90b7b25";
            api = new SpotifyAPI();
            api.build(clientID);
            api.startConnection();
        }

        if (api.currentTrack == null || api.currentPlayingContext == null) return;

        // 歌曲切换检测（Nitro 引用同步 1:1）
        if (currentTrack != api.currentTrack || currentPlayingContext != api.currentPlayingContext) {
            this.currentTrack = api.currentTrack;
            this.currentPlayingContext = api.currentPlayingContext;
        }
        playingMusic = currentPlayingContext.getIs_playing();

        // 封面加载（Nitro：歌变且未下载 → 下载 + 平均色 + convertToSkiaImage）
        String albumId = currentTrack.getAlbum().getId();
        Image cover = coverCache.get(albumId);
        if (cover != null && !cover.isClosed()) {
            downloadedCover = true;
        } else {
            downloadedCover = false;
            requestCoverDownload(albumId);
        }

        float windowScale = (float) client.getWindow().getScaleFactor();
        float hudScale = getScale();
        float originX = getX(client.getWindow().getScaledWidth());
        float originY = getY(client.getWindow().getScaledHeight());

        SkiaRenderer.render(canvas -> {
            canvas.save();
            canvas.scale(windowScale, windowScale);
            canvas.translate(originX, originY);
            canvas.scale(hudScale, hudScale);
            draw(canvas, cover, -HEIGHT);
            canvas.restore();
        });
    }

    /**
     * 绘制（yTop：卡片顶 y；正常渲染 bottom-anchor 传 -HEIGHT，
     * EditHUD 预览传 0f —— MusicHudModule 同款参数化惯例）
     */
    private void draw(Canvas canvas, Image cover, float yTop) {
        float x = 0f, y = yTop;

        // color2 = 封面平均色 darker(0.65)；HSB 亮度 < 0.5 时 brighter(0.65)（Nitro 1:1）
        Color imgColor = imageColor;
        Color color2 = darker(imgColor, 0.65f);
        float[] hsb = Color.RGBtoHSB(imgColor.getRed(), imgColor.getGreen(), imgColor.getBlue(), null);
        if (hsb[2] < 0.5f) {
            color2 = brighter(imgColor, 0.65f);
        }

        float progress = 360f * (currentPlayingContext.getProgress_ms() / (float) currentTrack.getDurationMs());

        // 1. 黑色圆角背景（Nitro: drawRoundRect(x+5, y, 150, 20, 12, BLACK)）
        SkiaRenderer.drawRRect(canvas, x + BG_X_OFF, y, BG_W, HEIGHT, RADIUS, 0xFF000000);

        // 2. 白 50% 1px 描边（Nitro: drawRoundRectOutlineWithGradient）
        try (Paint stroke = new Paint()) {
            stroke.setColor(WHITE_50.getRGB());
            stroke.setMode(PaintMode.STROKE);
            stroke.setStrokeWidth(1f);
            canvas.drawRRect(io.github.humbleui.types.RRect.makeXYWH(
                    x + BG_X_OFF, y, BG_W, HEIGHT, RADIUS), stroke);
        }

        // 3. 专辑封面 12×12 squircle + blur 0.25（Nitro: clipPath(squircle) + drawImageRect + ImageFilter blur）
        if (cover != null && !cover.isClosed() && downloadedCover) {
            try (Paint paint = new Paint()) {
                paint.setAntiAlias(true);
                paint.setAlphaf(1f);
                paint.setImageFilter(ImageFilter.makeBlur(0.25f, 0.25f, FilterTileMode.CLAMP));
                canvas.save();
                SkiaRenderer.clipSquircle(canvas, x + COVER_X, y + COVER_Y, COVER, COVER, RADIUS, ClipMode.INTERSECT);
                canvas.drawImageRect(cover,
                        Rect.makeXYWH(0, 0, cover.getWidth(), cover.getHeight()),
                        Rect.makeXYWH(x + COVER_X, y + COVER_Y, COVER, COVER),
                        new SamplingModeAnisotropic(30), paint, true);
                canvas.restore();
            }
        }

        // 4. 歌名 ROBOTO 16 居中（Nitro: font.drawCenteredString(name, x+10+playerWidth/2, y+6, -1)）
        Font font = SkiaFontManager.getFont("nitro-roboto", 16f * 0.5f);
        if (font != null) {
            SkiaRenderer.drawCenteredString(canvas, currentTrack.getName(),
                    x + (ALBUM_COVER_SIZE - 10f) + PLAYER_WIDTH / 2f, y + 6f, font, -1);
        }

        // 5. 进度环（Nitro: drawArc 中心 (x+136, y+3.5) 直径 14 band [0.2, 0.62]，
        //    背景环 360° color2.darker() + 进度环 [0, progress] color2.brighter()，起点左侧顺时针）
        float cx = x + (ALBUM_COVER_SIZE - 15f) - 4f + PLAYER_WIDTH;
        float cy = y + 3.5f;
        drawArc(canvas, cx, cy, 14f, 0.2f, 0.42f, 360f, darker(color2, 0.7f).getRGB());
        drawArc(canvas, cx, cy, 14f, 0.2f, 0.42f, progress, brighter(color2, 0.7f).getRGB());
    }

    /**
     * Nitro ArcShader.drawArc(x, y, width, height, radius, thickness, start, end) 的 Skia 等价：
     * band 归一化半径 [radius, radius+thickness] × (width/2)，stroke 居中；
     * shader 角度 0=左侧顺时针 ↔ Skia drawArc(180°起点, +sweep)。
     */
    private static void drawArc(Canvas canvas, float cx, float cy, float diameter,
                                 float radiusNorm, float thicknessNorm, float sweepDeg, int color) {
        float half = diameter / 2f;
        float outerR = (radiusNorm + thicknessNorm) * half;
        float strokeWidth = thicknessNorm * half;
        try (Paint paint = new Paint()) {
            paint.setColor(color);
            paint.setMode(PaintMode.STROKE);
            paint.setStrokeWidth(strokeWidth);
            paint.setAntiAlias(true);
            // skija drawArc(float l, t, r, b, startAngle, sweepAngle, useCenter, paint)
            canvas.drawArc(cx - outerR, cy - outerR, cx + outerR, cy + outerR,
                    180f, sweepDeg, false, paint);
        }
    }

    // ========== 封面下载（Nitro downloadImageToTempFile + PlayerSkinTexture.load 语义）==========

    private void requestCoverDownload(String albumId) {
        if (!requestedAlbums.add(albumId)) return;
        var track = this.currentTrack;
        if (track == null) {
            requestedAlbums.remove(albumId);
            return;
        }
        CompletableFuture.runAsync(() -> {
            try {
                // Nitro: currentTrack.getAlbum().getImages()[1].getUrl()
                String imageUrlString = track.getAlbum().getImages()[1].getUrl();
                BufferedImage originalImage = ImageIO.read(new URL(imageUrlString));
                if (originalImage == null) {
                    requestedAlbums.remove(albumId);
                    return;
                }
                // Nitro load() 回调：averageColor(nativeImage, w, h, 1) + convertToSkiaImage
                imageColor = averageColor(originalImage, 1);
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                ImageIO.write(originalImage, "png", baos);
                Image skia = Image.makeFromEncoded(baos.toByteArray());
                synchronized (coverCache) {
                    coverCache.put(albumId, skia);
                }
            } catch (Exception e) {
                requestedAlbums.remove(albumId);
            }
        });
    }

    /** Nitro ColorUtil.averageColor（pixelStep=1 全像素 RGB 平均） */
    private static Color averageColor(BufferedImage image, int pixelStep) {
        long r = 0, g = 0, b = 0;
        long num = 0;
        for (int x = 0; x < image.getWidth(); x += pixelStep) {
            for (int y = 0; y < image.getHeight(); y += pixelStep) {
                int rgb = image.getRGB(x, y);
                r += (rgb >> 16) & 0xFF;
                g += (rgb >> 8) & 0xFF;
                b += rgb & 0xFF;
                num++;
            }
        }
        if (num == 0) return Color.WHITE;
        return new Color((int) (r / num), (int) (g / num), (int) (b / num));
    }

    /** Nitro ColorUtil.darker 1:1 */
    private static Color darker(Color color, float factor) {
        return new Color(Math.max((int) (color.getRed() * factor), 0),
                Math.max((int) (color.getGreen() * factor), 0),
                Math.max((int) (color.getBlue() * factor), 0),
                color.getAlpha());
    }

    /** Nitro ColorUtil.brighter 1:1 */
    private static Color brighter(Color color, float factor) {
        int r = color.getRed();
        int g = color.getGreen();
        int b = color.getBlue();
        int alpha = color.getAlpha();

        int i = (int) (1.0 / (1.0 - factor));
        if (r == 0 && g == 0 && b == 0) {
            return new Color(i, i, i, alpha);
        }
        if (r > 0 && r < i) r = i;
        if (g > 0 && g < i) g = i;
        if (b > 0 && b < i) b = i;

        return new Color(Math.min((int) (r / factor), 255),
                Math.min((int) (g / factor), 255),
                Math.min((int) (b / factor), 255),
                alpha);
    }

    // ========== EditHUD 预览 ==========

    @Override
    public boolean renderDesignerPreview(Canvas canvas, float slotX, float slotY, float slotW, float slotH, float alpha) {
        canvas.save();
        canvas.translate(slotX, slotY);
        canvas.scale(getScale(), getScale());
        if (currentTrack != null && currentPlayingContext != null) {
            draw(canvas, coverCache.get(currentTrack.getAlbum().getId()), 0f);
        } else {
            drawDemo(canvas, alpha);
        }
        canvas.restore();
        return true;
    }

    /** 未授权/未播放时的占位预览（背景 + 假封面 + 假进度环，几何与正式渲染一致；slot 顶边 y=0f） */
    private void drawDemo(Canvas canvas, float alpha) {
        float x = 0f, y = 0f;
        SkiaRenderer.drawRRect(canvas, x + BG_X_OFF, y, BG_W, HEIGHT, RADIUS,
                SkiaRenderer.multiplyAlpha(0xFF000000, alpha));
        try (Paint stroke = new Paint()) {
            stroke.setColor(SkiaRenderer.multiplyAlpha(WHITE_50.getRGB(), alpha));
            stroke.setMode(PaintMode.STROKE);
            stroke.setStrokeWidth(1f);
            canvas.drawRRect(io.github.humbleui.types.RRect.makeXYWH(
                    x + BG_X_OFF, y, BG_W, HEIGHT, RADIUS), stroke);
        }
        SkiaRenderer.drawSquircle(canvas, x + COVER_X, y + COVER_Y, COVER, COVER, RADIUS,
                SkiaRenderer.multiplyAlpha(0xFF32E065, alpha));
        Font font = SkiaFontManager.getFont("nitro-roboto", 16f * 0.5f);
        if (font != null) {
            SkiaRenderer.drawCenteredString(canvas, "Spotify",
                    x + (ALBUM_COVER_SIZE - 10f) + PLAYER_WIDTH / 2f, y + 6f, font,
                    SkiaRenderer.multiplyAlpha(-1, alpha));
        }
        drawArc(canvas, x + (ALBUM_COVER_SIZE - 15f) - 4f + PLAYER_WIDTH, y + 3.5f,
                14f, 0.2f, 0.42f, 360f, SkiaRenderer.multiplyAlpha(0xFF325D46, alpha));
        drawArc(canvas, x + (ALBUM_COVER_SIZE - 15f) - 4f + PLAYER_WIDTH, y + 3.5f,
                14f, 0.2f, 0.42f, 200f, SkiaRenderer.multiplyAlpha(0xFF9DF2B4, alpha));
    }
}
