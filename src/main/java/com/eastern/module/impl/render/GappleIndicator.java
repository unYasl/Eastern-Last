package com.eastern.module.impl.render;

import com.eastern.event.EventBus;
import com.eastern.event.base.annotation.EventTarget;
import com.eastern.event.impl.EatFoodEvent;
import com.eastern.event.impl.RenderSkiaEvent;
import com.eastern.event.impl.TickEvent;
import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.util.IMinecraft;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.ColorFilter;
import io.github.humbleui.skija.ColorMatrix;
import io.github.humbleui.skija.FilterBlurMode;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.Image;
import io.github.humbleui.skija.ImageInfo;
import io.github.humbleui.skija.MaskFilter;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.SamplingMode;
import io.github.humbleui.types.Rect;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.GlTextureView;
import net.minecraft.client.texture.Sprite;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.opengl.GL11;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.function.Consumer;

/**
 * GappleIndicator —— Nitro render/GappleIndicator.java 1:1 移植（作者 AquaVase）。
 * <p>
 * 准心右侧金苹果数量指示器：
 * - 目标物品 Crapple=true → GOLDEN_APPLE，否则 ENCHANTED_GOLDEN_APPLE（缓存一次，Nitro 原版行为）
 * - 吃金苹果（EatFoodEvent）→ angle=15；每 tick angle--，形成旋转摆动 + 红光淡出动画
 * - 正在吃目标苹果时主图标按 itemUseTime/40 缩小（factor2）
 * - 背景物品灰色 0.3 染色，主物品按 factor 变红 (1, 1-factor, 1-factor)
 * - 数量统计每秒刷新一次（COUNT_UPDATE_INTERVAL 缓存）
 * <p>
 * Eastern 适配：
 * - 渲染管线 GL(drawItem+shaderColor) + Skia 混合 → 统一 Skia（物品 sprite atlas readback，
 *   TargetHudModule 同款模式；RenderSystem.setShaderColor 染色 → Skia ColorFilter 矩阵）
 * - Nitro 依赖 Crosshair.getAnimatedPosX/Y（准心动态位置）；Eastern 无 Crosshair 模块，
 *   使用屏幕中心（等价 Nitro Crosshair xAnim==0 时的 fallback 语义）
 * - Nitro 红光 applyOpacity(0xFF1500, (int)(255*factor)) 存在 alpha 溢出 bug
 *   （255*factor 作为 opacity 再乘 255 → IllegalArgumentException），按作者意图修正为 alpha=255*factor
 * - 字号语义：Nitro FontSet.SF_BOLD 18 → nitro-sf-bold 9px（×0.5 惯例）
 */
public class GappleIndicator extends Module implements IMinecraft {

    private float angle, prevAngle;
    private final BoolValue crapple = new BoolValue("Crapple", true);

    // ===== Nitro 计数缓存（1:1）=====
    private int cachedItemCount = -1;
    private long lastCountUpdateTime = 0;
    private static final long COUNT_UPDATE_INTERVAL = 1000;

    private Item cachedTargetItem = null;
    private float cachedXPos = 0;
    private float cachedYPos = 0;

    // ===== 物品图标缓存（sprite + atlas readback，TargetHudModule 同款）=====
    private Sprite cachedSprite;
    private Item cachedSpriteItem;
    private Image cachedAtlas;
    private int cachedAtlasGlId = -1;

    private final Consumer<RenderSkiaEvent> renderListener = this::onRenderSkia;

    public GappleIndicator() {
        super("GappleIndicator", Category.Render);
    }

    @Override
    public void onEnable() {
        EventBus.INSTANCE.subscribe(RenderSkiaEvent.class, renderListener);
    }

    @Override
    public void onDisable() {
        EventBus.INSTANCE.unsubscribe(RenderSkiaEvent.class, renderListener);
    }

    // ========== Nitro 事件逻辑（1:1）==========

    @EventTarget
    public void onEatFood(EatFoodEvent e) {
        if (e.getFood().getItem() == Items.GOLDEN_APPLE || e.getFood().getItem() == Items.ENCHANTED_GOLDEN_APPLE) {
            angle = 15;
        }
    }

    @EventTarget
    public void onTick(TickEvent event) {
        prevAngle = angle;
        if (angle > 0) {
            angle--;
        }
    }

    // ========== 渲染 ==========

    private void onRenderSkia(RenderSkiaEvent event) {
        MinecraftClient client = event.client();
        if (client == null || client.getWindow() == null || client.player == null) return;

        Item targetItem = updateTargetItem();
        if (getItemCount(targetItem) == 0) return;

        updatePositions();

        float factor = angle > 0 ? angle / 15f : 0f;
        float factor2 = calculateFactor2(targetItem);

        float tickDelta = client.getRenderTickCounter().getTickProgress(false);
        float animatedAngle = -MathHelper.lerp(tickDelta, prevAngle, angle);

        // GL readback 必须在 Skia render 回调之外（SessionInfoModule 同款约束）
        Sprite sprite = getItemSprite(targetItem);
        Image atlas = sprite != null ? getAtlasImage(sprite) : null;

        float windowScale = (float) client.getWindow().getScaleFactor();

        SkiaRenderer.render(canvas -> {
            canvas.save();
            canvas.scale(windowScale, windowScale);
            renderIndicator(canvas, atlas, sprite, targetItem, factor, factor2, animatedAngle);
            canvas.restore();
        });
    }

    private Item updateTargetItem() {
        if (cachedTargetItem == null) {
            cachedTargetItem = crapple.getValue() ? Items.GOLDEN_APPLE : Items.ENCHANTED_GOLDEN_APPLE;
        }
        return cachedTargetItem;
    }

    /**
     * Nitro: Crosshair.getAnimatedPosX() + 36 / getAnimatedPosY()。
     * Eastern 无 Crosshair 模块 → 屏幕中心（Nitro Crosshair xAnim==0 fallback 语义）。
     */
    private void updatePositions() {
        cachedXPos = mc.getWindow().getScaledWidth() / 2f + 36f;
        cachedYPos = mc.getWindow().getScaledHeight() / 2f;
    }

    private float calculateFactor2(Item targetItem) {
        float factor2 = 1f - mc.player.getItemUseTime() / 40f;
        if (mc.player.getActiveItem().getItem() != targetItem) {
            factor2 = 1f;
        }
        return MathHelper.clamp(factor2, 0.01f, 1f);
    }

    /** Nitro renderIndicator：GL 物品部分（绕准心旋转 + 染色 + factor2 缩放）+ Skia 光效/文字部分 */
    private void renderIndicator(Canvas canvas, Image atlas, Sprite sprite,
                                 Item targetItem, float factor, float factor2, float animatedAngle) {
        // === GL 部分 1:1：translate(x,y) rotate(NEGATIVE_Z, animatedAngle) translate(-x,-y) ===
        if (atlas != null && sprite != null && !atlas.isClosed()) {
            canvas.save();
            // skija rotate 仅绕原点 → translate/rotate/translate（与 Nitro GL 矩阵序列一致）
            canvas.translate(cachedXPos, cachedYPos);
            canvas.rotate(animatedAngle);
            canvas.translate(-cachedXPos, -cachedYPos);

            // 背景物品：setShaderColor(0.3, 0.3, 0.3)，drawItem at (xPos+20, yPos-9)，16×16
            drawItemSprite(canvas, atlas, sprite, cachedXPos + 20f, cachedYPos - 9f, 16f,
                    0.3f, 0.3f, 0.3f);

            // 主物品：setShaderColor(1, 1-factor, 1-factor)；中心 (xPos+28, yPos-1)，scale(factor2)
            canvas.save();
            canvas.translate(cachedXPos + 28f, cachedYPos - 1f);
            canvas.scale(factor2, factor2);
            drawItemSprite(canvas, atlas, sprite, -8f, -8f, 16f,
                    1f, 1f - factor, 1f - factor);
            canvas.restore();

            canvas.restore();
        }

        // === Skia 部分 1:1：startRotate(xPos, yPos, -animatedAngle) ===
        canvas.save();
        canvas.translate(cachedXPos, cachedYPos);
        canvas.rotate(-animatedAngle);
        canvas.translate(-cachedXPos, -cachedYPos);

        // 红光 blur 圆（Nitro: factor>0 时 0xFF1500 blur6 r5 at (xPos+30, yPos-2)）
        if (factor > 0) {
            try (Paint paint = new Paint()) {
                int alpha = (int) (255 * factor);
                paint.setColor((alpha << 24) | 0xFF1500);
                paint.setMaskFilter(MaskFilter.makeBlur(FilterBlurMode.NORMAL, 6f, true));
                canvas.drawCircle(cachedXPos + 30f, cachedYPos - 2f, 5f, paint);
            }
        }

        // 数量文字（Nitro: FontSet.SF_BOLD 18 drawCenteredString at (xPos+28.5, yPos+8)）
        Font font = SkiaFontManager.getFont("nitro-sf-bold", 18f * 0.5f);
        if (font != null) {
            SkiaRenderer.drawCenteredString(canvas, getItemCount(targetItem) + "",
                    cachedXPos + 28.5f, cachedYPos + 8f, font, -1);
        }

        canvas.restore();
    }

    /** 物品 sprite 绘制 + RGB 染色（对应 Nitro RenderSystem.setShaderColor(r,g,b,1) + drawItem） */
    private void drawItemSprite(Canvas canvas, Image atlas, Sprite sprite,
                                float x, float y, float size, float r, float g, float b) {
        Rect src = Rect.makeXYWH(
                sprite.getMinU() * atlas.getWidth(), sprite.getMinV() * atlas.getHeight(),
                (sprite.getMaxU() - sprite.getMinU()) * atlas.getWidth(),
                (sprite.getMaxV() - sprite.getMinV()) * atlas.getHeight());
        try (Paint paint = new Paint()) {
            paint.setAntiAlias(true);
            paint.setColorFilter(ColorFilter.makeMatrix(new ColorMatrix(new float[]{
                    r, 0, 0, 0, 0,
                    0, g, 0, 0, 0,
                    0, 0, b, 0, 0,
                    0, 0, 0, 1, 0
            })));
            canvas.drawImageRect(atlas, src, Rect.makeXYWH(x, y, size, size), SamplingMode.LINEAR, paint, true);
        }
    }

    // ========== Nitro 计数缓存（1:1）==========

    public int getItemCount(Item item) {
        long currentTime = System.currentTimeMillis();
        if (currentTime - lastCountUpdateTime > COUNT_UPDATE_INTERVAL || cachedItemCount == -1) {
            cachedItemCount = calculateItemCount(item);
            lastCountUpdateTime = currentTime;
        }
        return cachedItemCount;
    }

    private int calculateItemCount(Item item) {
        if (mc.player == null) return 0;
        int count = 0;
        for (int i = 0; i <= 44; ++i) {
            ItemStack itemStack = mc.player.getInventory().getStack(i);
            if (itemStack.getItem() == item) {
                count += itemStack.getCount();
            }
        }
        return count;
    }

    // ========== 物品 sprite → Skia Image（TargetHudModule 同款模式）==========

    /**
     * 1.21.11 物品 sprite（ItemModelManager.updateForNonLivingEntity(GUI) → ItemRenderState.getParticleSprite）
     */
    private Sprite getItemSprite(Item item) {
        if (cachedSprite != null && cachedSpriteItem == item) return cachedSprite;
        try {
            ItemRenderState state = new ItemRenderState();
            mc.getItemModelManager().updateForNonLivingEntity(
                    state, item.getDefaultStack(), net.minecraft.item.ItemDisplayContext.GUI, null);
            Sprite sprite = state.getParticleSprite(net.minecraft.util.math.random.Random.create());
            if (sprite != null) {
                cachedSprite = sprite;
                cachedSpriteItem = item;
                return sprite;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** 物品 atlas GL 贴图 → Skia Image（按 glId 缓存） */
    private Image getAtlasImage(Sprite sprite) {
        try {
            AbstractTexture texture = mc.getTextureManager().getTexture(sprite.getAtlasId());
            if (texture == null) return null;
            if (!(texture.getGlTextureView() instanceof GlTextureView glView)) return null;
            int glId = glView.texture().getGlId();
            if (glId == 0) return null;

            if (cachedAtlas != null && cachedAtlasGlId == glId && !cachedAtlas.isClosed()) {
                return cachedAtlas;
            }

            int prevBinding = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, glId);
            try {
                int w = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
                int h = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
                if (w <= 0 || h <= 0 || w > 2048 || h > 2048) return null;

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
                if (cachedAtlas != null && !cachedAtlas.isClosed()) cachedAtlas.close();
                cachedAtlas = Image.makeRasterFromBytes(ImageInfo.makeN32Premul(w, h), pixels, (long) w * 4);
                cachedAtlasGlId = glId;
                return cachedAtlas;
            } finally {
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevBinding);
            }
        } catch (Throwable t) {
            return null;
        }
    }
}
