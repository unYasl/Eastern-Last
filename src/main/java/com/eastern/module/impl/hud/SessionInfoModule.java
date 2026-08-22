package com.eastern.module.impl.hud;

import com.eastern.Eastern;
import com.eastern.event.EventBus;
import com.eastern.event.base.annotation.EventTarget;
import com.eastern.event.impl.RenderSkiaEvent;
import com.eastern.event.impl.WorldEvent;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.module.value.impl.NumberValue;
import com.eastern.util.IMinecraft;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.render.NitroTheme;
import com.eastern.util.skia.BlurUtil;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.ClipMode;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.Image;
import io.github.humbleui.skija.ImageFilter;
import io.github.humbleui.skija.ImageInfo;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.SamplingMode;
import io.github.humbleui.skija.Surface;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.GlTextureView;
import net.minecraft.util.Identifier;
import org.lwjgl.opengl.GL11;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * SessionInfo —— Nitro ui/widget/impl/SessionInfo.java 1:1 移植。
 * <p>
 * Nit原绘制序列：
 * - 180×80 squircle(r=8) BG_COLOR 背景（可选 Blur 半径 6，画在背景前）
 * - 可选柔影：drawSquircle(SHADOW_COLOR, DropShadowOnly(0,0,7,7))（Nitro 画在背景之上，1:1 保留）
 * - 32×32 圆角(r=8) 玩家头 at (x+6, y+24)
 * - "Nitro &lt;version&gt;" 居中 BALOO 24，alpha 2%（Nitro applyOpacity(-1, 0.02f) 原版隐藏水印，1:1 保留）
 * - 玩家名 BALOO 24 白 + 阴影 at (x+44, y+26)
 * - "Hurt: X / FPS: Y" BALOO 16 灰 + 阴影（capTop = y + 26 + capH24 + 6）
 * <p>
 * 字号语义：Nitro FontSet.BALOO 24/16 → 实际渲染 ×0.5 = 12/8px；
 * y 为 cap-top 语义（getHeight()=capHeight，与 ModuleList 居中公式互证），baseline = capTop + capHeight。
 */
public class SessionInfoModule extends HUDModule implements IMinecraft {

    // ===== Nitro 设置（SessionInfo.java 1:1）+ Eastern 大小调整 =====
    public final BoolValue blurValue = new BoolValue("Blur (Low FPS)", false);
    public final BoolValue shadowValue = new BoolValue("Shadow", true);
    /** 大小调整（Eastern EditHUD 滚轮缩放双向同步，Watermark 同款模式） */
    public final NumberValue scalePct = new NumberValue("Scale", 100F, 50F, 200F, 5F);

    // ===== Nitro 几何（SessionInfo.render 1:1）=====
    private static final float W = 180f;             // Nitro width = 180
    private static final float H = 80f;              // Nitro height = 80
    private static final float R = 8f;               // squircle 圆角
    private static final float BLUR_R = 6f;          // Nitro SkiaRenderEngine.blur(..., 6)
    private static final float HEAD = 32f;           // 头像 32×32
    private static final float HEAD_X = 6f;          // Nitro posX + 6
    private static final float HEAD_Y = 24f;         // Nitro posY + 20f + 4f
    private static final float HEAD_R = 8f;          // drawRoundedHead 圆角
    private static final float TEXT_X = 44f;         // Nitro posX + 6 + 32 + 6
    private static final float VERSION_Y = 6f;       // Nitro posY + 6（cap-top）
    private static final float NAME_Y = 26f;         // Nitro posY + 26（cap-top）
    private static final float FONT24 = 24f * 0.5f;  // FontSet.BALOO 24 → 12px
    private static final float FONT16 = 16f * 0.5f;  // FontSet.BALOO 16 → 8px
    private static final int GRAY = 0xFF808080;      // Color.GRAY
    private static final int WHITE = 0xFFFFFFFF;
    private static final int VERSION_COLOR = 0x05FFFFFF;  // applyOpacity(-1, 0.02f)

    // 皮肤贴图缓存（Identifier → readback 出的 Skia Image；WorldEvent 时统一释放）
    private final Map<Identifier, Image> skinCache = new HashMap<>();
    private final Consumer<RenderSkiaEvent> renderListener = this::onRender;

    public SessionInfoModule() {
        super("SessionInfo", "Nitro SessionInfo: client version, player name, hurt time and FPS.", 0.01f, 0.12f);
        // Nitro 自带 Shadow/Blur 设置 + Eastern Scale；隐藏基类通用设置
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

    @EventTarget
    public void onWorld(WorldEvent event) {
        for (Image image : skinCache.values()) {
            try {
                if (image != null && !image.isClosed()) image.close();
            } catch (Throwable ignored) {
            }
        }
        skinCache.clear();
    }

    @Override
    public float getHudWidth() {
        return W * getScale();
    }

    @Override
    public float getHudHeight() {
        return H * getScale();
    }

    // ========== 渲染 ==========

    private void onRender(RenderSkiaEvent event) {
        MinecraftClient client = event.client();
        if (client == null || client.getWindow() == null || client.player == null || client.world == null) return;

        // EditHUD：只预热皮肤缓存（RenderSkiaEvent 先于 HUDDesignerScreen 渲染，
        // GL readback 必须在 Skia render 回调之外），卡片由 renderDesignerPreview 绘制
        if (client.currentScreen instanceof com.eastern.ui.hud.HUDDesignerScreen) {
            getSkinImage(client.player);
            return;
        }

        if (client.currentScreen != null) {
            if (!(client.currentScreen instanceof net.minecraft.client.gui.screen.ChatScreen)
                    && !(client.currentScreen instanceof com.eastern.ui.clickgui.ClickGuiScreen)
                    && !(client.currentScreen instanceof com.eastern.ui.oneconfig.OneConfigStyleGuiScreen)) return;
        }

        // GL readback + backdrop 捕获都必须在 Skia 回调之外
        Image skin = getSkinImage(client.player);

        float windowScale = (float) client.getWindow().getScaleFactor();
        float hudScale = getScale();
        float originX = getX(client.getWindow().getScaledWidth());
        float originY = getY(client.getWindow().getScaledHeight());

        Surface surface = SkiaRenderer.getSurface();
        Image backdrop = blurValue.getValue() && surface != null
                ? BlurUtil.captureBackbuffer(surface.getWidth(), surface.getHeight()) : null;

        SkiaRenderer.render(canvas -> {
            canvas.save();
            canvas.scale(windowScale, windowScale);
            canvas.translate(originX, originY);
            canvas.scale(hudScale, hudScale);
            draw(canvas, skin, backdrop,
                    surface != null ? surface.getWidth() : 0,
                    surface != null ? surface.getHeight() : 0, 1f);
            canvas.restore();
        });

        if (backdrop != null) backdrop.close();
    }

    /** 绘制（local 坐标系：bottom-anchor → 内容 [-H, 0]，Nitro posY = 卡片顶 yTop） */
    private void draw(Canvas canvas, Image skin, Image backdrop, int fbW, int fbH, float alpha) {
        float x = 0f, yTop = -H;

        // 1. blur（Nitro: SkiaRenderEngine.blur(posX, posY, width, height, 6) —— 方形 rect 区域，画在背景前）
        if (backdrop != null && fbW > 0 && fbH > 0) {
            canvas.save();
            canvas.clipRect(io.github.humbleui.types.Rect.makeXYWH(x, yTop, W, H), ClipMode.INTERSECT);
            BlurUtil.drawCapturedBackbuffer(canvas, backdrop, fbW, fbH, BLUR_R, alpha);
            canvas.restore();
        }

        // 2. 背景 squircle BG_COLOR（Nitro: drawSquircle 叠在 blur 之上）
        SkiaRenderer.drawSquircle(canvas, x, yTop, W, H, R,
                SkiaRenderer.multiplyAlpha(NitroTheme.BG_COLOR, alpha));

        // 3. 柔影（Nitro: drawSquircle(SHADOW_COLOR, DropShadowOnly(0,0,7,7)) 画在背景之上，1:1）
        if (shadowValue.getValue()) {
            SkiaRenderer.drawSquircle(canvas, x, yTop, W, H, R,
                    SkiaRenderer.multiplyAlpha(NitroTheme.SHADOW_COLOR, alpha),
                    paint -> paint.setImageFilter(ImageFilter.makeDropShadowOnly(0, 0, 7, 7,
                            SkiaRenderer.multiplyAlpha(NitroTheme.SHADOW_COLOR, alpha))));
        }

        // 4. 玩家头 32×32 圆角 8（Nitro drawRoundedHead(player, x+6, y+24, 32, 32, 8, 1)）
        drawRoundedHead(canvas, skin, x + HEAD_X, yTop + HEAD_Y, HEAD, HEAD_R);

        Font font24 = SkiaFontManager.getFont("nitro-baloo", FONT24);
        Font font16 = SkiaFontManager.getFont("nitro-baloo", FONT16);
        if (font24 == null || font16 == null) return;

        // 5. "Nitro <version>" 水平居中 alpha 2%（Nitro 隐藏水印，原样保留）
        String version = "Nitro " + Eastern.version;
        float versionW = SkiaRenderer.getStringWidth(version, font24);
        SkiaRenderer.drawString(canvas, version, x + W / 2f - versionW / 2f,
                capTopToBaseline(font24, yTop + VERSION_Y), font24,
                SkiaRenderer.multiplyAlpha(VERSION_COLOR, alpha));

        // 6. 玩家名 白 + 0.5px 黑影（Nitro drawStringWithShadow）
        String name = mc.player != null ? mc.player.getName().getString() : "Player";
        float nameBase = capTopToBaseline(font24, yTop + NAME_Y);
        SkiaRenderer.drawString(canvas, name, x + TEXT_X + 0.5f, nameBase + 0.5f, font24,
                SkiaRenderer.multiplyAlpha(0xFF000000, alpha));
        SkiaRenderer.drawString(canvas, name, x + TEXT_X, nameBase, font24,
                SkiaRenderer.multiplyAlpha(WHITE, alpha));

        // 7. "Hurt: X / FPS: Y" 灰 + 0.5px 黑影（Nitro capTop = posY + 26 + capH24 + 6）
        String hurtLine = "Hurt: " + (mc.player != null ? mc.player.hurtTime : 0)
                + " / FPS: " + MinecraftClient.getInstance().getCurrentFps();
        float hurtBase = capTopToBaseline(font16, yTop + NAME_Y
                + font24.getMetrics().getCapHeight() + 6f);
        SkiaRenderer.drawString(canvas, hurtLine, x + TEXT_X + 0.5f, hurtBase + 0.5f, font16,
                SkiaRenderer.multiplyAlpha(0xFF000000, alpha));
        SkiaRenderer.drawString(canvas, hurtLine, x + TEXT_X, hurtBase, font16,
                SkiaRenderer.multiplyAlpha(GRAY, alpha));
    }

    /** Nitro drawRoundedHead 等价：皮肤头 UV(8,8)-(16,16)/64 圆角绘制（scale=1） */
    private static void drawRoundedHead(Canvas canvas, Image skin, float x, float y, float size, float radius) {
        if (skin != null && !skin.isClosed()) {
            float uw = 8f * skin.getWidth() / 64f;
            float vh = 8f * skin.getHeight() / 64f;
            io.github.humbleui.types.Rect src = io.github.humbleui.types.Rect.makeXYWH(uw, vh, uw, vh);
            io.github.humbleui.types.Rect dst = io.github.humbleui.types.Rect.makeXYWH(x, y, size, size);
            try (Paint paint = new Paint()) {
                paint.setAntiAlias(true);
                canvas.save();
                SkiaRenderer.clipRRect(canvas, x, y, size, size, radius, ClipMode.INTERSECT);
                canvas.drawImageRect(skin, src, dst, SamplingMode.DEFAULT, paint, true);
                canvas.restore();
            }
        } else {
            SkiaRenderer.drawRRect(canvas, x, y, size, size, radius, 0x30FFFFFF);
        }
    }

    /** Nitro cap-top 语义 → Eastern baseline（baseline = capTop + capHeight，同 WatermarkModule） */
    private static float capTopToBaseline(Font font, float top) {
        return top + font.getMetrics().getCapHeight();
    }

    // ========== 皮肤 readback 桥接（GL 贴图 → Skia Image，TargetHudModule 同款模式） ==========

    private Image getSkinImage(AbstractClientPlayerEntity player) {
        if (player == null) return null;
        try {
            Identifier skinId = player.getSkin().body().texturePath();
            Image cached = skinCache.get(skinId);
            if (cached != null) {
                if (!cached.isClosed()) return cached;
                skinCache.remove(skinId);
            }
            AbstractTexture texture = mc.getTextureManager().getTexture(skinId);
            if (texture == null) return null;
            if (!(texture.getGlTextureView() instanceof GlTextureView glView)) return null;
            int glId = glView.texture().getGlId();
            if (glId == 0) return null;

            int prevBinding = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, glId);
            try {
                int w = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
                int h = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
                if (w <= 0 || h <= 0 || w > 1024 || h > 1024) return null;

                ByteBuffer buffer = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.LITTLE_ENDIAN);
                GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer);
                buffer.rewind();
                byte[] pixels = new byte[w * h * 4];
                buffer.get(pixels);
                for (int i = 0; i < pixels.length; i += 4) {
                    byte r = pixels[i];
                    pixels[i] = pixels[i + 2];
                    pixels[i + 2] = r;
                }
                Image image = Image.makeRasterFromBytes(ImageInfo.makeN32Premul(w, h), pixels, (long) w * 4);
                skinCache.put(skinId, image);
                return image;
            } finally {
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevBinding);
            }
        } catch (Throwable t) {
            return null;
        }
    }

    // ========== EditHUD 预览 ==========

    @Override
    public boolean renderDesignerPreview(Canvas canvas, float slotX, float slotY, float slotW, float slotH, float alpha) {
        AbstractClientPlayerEntity demo = mc.player;
        if (demo == null) return false;

        // 只读缓存（onRender 已在 Skia 回调外预热；miss 时占位方块，下一帧即正常）
        Image skin = null;
        try {
            Image cached = skinCache.get(demo.getSkin().body().texturePath());
            if (cached != null && !cached.isClosed()) skin = cached;
        } catch (Throwable ignored) {
        }
        canvas.save();
        canvas.translate(slotX, slotY);
        canvas.scale(getScale(), getScale());
        draw(canvas, skin, null, 0, 0, alpha);
        canvas.restore();
        return true;
    }
}
