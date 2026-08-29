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


public class GappleIndicator extends Module implements IMinecraft {

    private float angle, prevAngle;
    private final BoolValue crapple = new BoolValue("Crapple", true);


    private int cachedItemCount = -1;
    private long lastCountUpdateTime = 0;
    private static final long COUNT_UPDATE_INTERVAL = 1000;

    private Item cachedTargetItem = null;
    private float cachedXPos = 0;
    private float cachedYPos = 0;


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


    private void renderIndicator(Canvas canvas, Image atlas, Sprite sprite,
                                 Item targetItem, float factor, float factor2, float animatedAngle) {

        if (atlas != null && sprite != null && !atlas.isClosed()) {
            canvas.save();

            canvas.translate(cachedXPos, cachedYPos);
            canvas.rotate(animatedAngle);
            canvas.translate(-cachedXPos, -cachedYPos);


            drawItemSprite(canvas, atlas, sprite, cachedXPos + 20f, cachedYPos - 9f, 16f,
                    0.3f, 0.3f, 0.3f);


            canvas.save();
            canvas.translate(cachedXPos + 28f, cachedYPos - 1f);
            canvas.scale(factor2, factor2);
            drawItemSprite(canvas, atlas, sprite, -8f, -8f, 16f,
                    1f, 1f - factor, 1f - factor);
            canvas.restore();

            canvas.restore();
        }


        canvas.save();
        canvas.translate(cachedXPos, cachedYPos);
        canvas.rotate(-animatedAngle);
        canvas.translate(-cachedXPos, -cachedYPos);


        if (factor > 0) {
            try (Paint paint = new Paint()) {
                int alpha = (int) (255 * factor);
                paint.setColor((alpha << 24) | 0xFF1500);
                paint.setMaskFilter(MaskFilter.makeBlur(FilterBlurMode.NORMAL, 6f, true));
                canvas.drawCircle(cachedXPos + 30f, cachedYPos - 2f, 5f, paint);
            }
        }


        Font font = SkiaFontManager.getFont("nitro-sf-bold", 18f * 0.5f);
        if (font != null) {
            SkiaRenderer.drawCenteredString(canvas, getItemCount(targetItem) + "",
                    cachedXPos + 28.5f, cachedYPos + 8f, font, -1);
        }

        canvas.restore();
    }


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
