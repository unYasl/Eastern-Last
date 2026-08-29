package com.eastern.module.impl.hud;

import com.eastern.event.EventBus;
import com.eastern.event.impl.Render2DEvent;
import com.eastern.event.impl.RenderSkiaEvent;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.module.value.impl.ModeValue;
import com.eastern.module.value.impl.NumberValue;
import com.eastern.util.MathUtil;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.render.Render2D;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.PaintMode;
import io.github.humbleui.types.RRect;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;

import java.util.function.Consumer;

// ThunderHack-Recode 风格 Hotbar：圆角半透明底板 + 选中槽高亮（平滑滑动）+ 副手槽 + 经验等级
// 底板/高亮走 Skia 管线（每帧），物品走 vanilla DrawContext（Render2DEvent，随 HudFps 节流缓存）
public class HotbarModule extends HUDModule {

    public final ModeValue offhandMode = new ModeValue("Offhand Mode", "Merged", "Merged", "Separately");
    public final NumberValue round = new NumberValue("Round", 3F, 0F, 10F, 1F);
    public final NumberValue bgAlpha = new NumberValue("Background Alpha", 48F, 0F, 100F, 1F);
    public final BoolValue showXpLevel = new BoolValue("Show XP Level", true);
    public final BoolValue highlightSlide = new BoolValue("Highlight Slide", true);

    // ThunderHack 尺寸（scaled 坐标）：主条 180x20，选中框 17x17 步进 19.8，副手槽 20x20
    private static final float BAR_W = 180f;
    private static final float BAR_H = 20f;
    private static final float SLOT_STEP = 19.8f;
    private static final float SLOT_SIZE = 17f;
    private static final float OFF_W = 20f;

    // 选中高亮平滑位置（scaled 单位）
    private float selX = Float.NaN;

    private final Consumer<RenderSkiaEvent> skiaListener = this::onRenderSkia;
    private final Consumer<Render2DEvent> itemListener = this::onRenderItems;

    public HotbarModule() {
        super("Hotbar", "ThunderHack style hotbar.", 0.5f, 0.955f);
    }

    @Override
    public void onEnable() {
        EventBus.INSTANCE.subscribe(RenderSkiaEvent.class, skiaListener);
        EventBus.INSTANCE.subscribe(Render2DEvent.class, itemListener);
        selX = Float.NaN;
    }

    @Override
    public void onDisable() {
        EventBus.INSTANCE.unsubscribe(RenderSkiaEvent.class, skiaListener);
        EventBus.INSTANCE.unsubscribe(Render2DEvent.class, itemListener);
    }

    private boolean hasOffhand(MinecraftClient client) {
        return client.player != null && !client.player.getOffHandStack().isEmpty();
    }

    // 锚点 = 底板中心
    private float centerX(MinecraftClient client) {
        return getX(client.getWindow().getScaledWidth());
    }

    private float centerY(MinecraftClient client) {
        return getY(client.getWindow().getScaledHeight());
    }

    @Override
    public float getHudWidth() {
        MinecraftClient client = MinecraftClient.getInstance();
        float scale = getScale();
        float w = BAR_W;
        if (hasOffhand(client)) {
            w += offhandMode.is("Merged") ? OFF_W + 1f : OFF_W + 2.5f;
        }
        return w * scale;
    }

    @Override
    public float getHudHeight() {
        return BAR_H * getScale();
    }

    private void onRenderSkia(RenderSkiaEvent event) {
        MinecraftClient client = event.client();
        if (client == null || client.getWindow() == null || client.player == null || client.world == null) return;
        if (!isHudVisible(client)) return;

        float windowScale = (float) client.getWindow().getScaleFactor();
        float hudScale = getScale();
        float cx = centerX(client);
        float cy = centerY(client);

        SkiaRenderer.render(canvas -> {
            canvas.save();
            canvas.scale(windowScale, windowScale);
            canvas.translate(cx, cy);
            canvas.scale(hudScale, hudScale);
            drawBase(canvas, client);
            canvas.restore();
        });
    }

    // 以 (0,0) 为底板中心绘制（ThunderHack 布局）
    private void drawBase(Canvas canvas, MinecraftClient client) {
        float r = round.getValue();
        int bgColor = applyAlphaF(0xFF151515, bgAlpha.getValue() / 100f * 0.85f + 0.05f);

        boolean off = hasOffhand(client);
        boolean merged = offhandMode.is("Merged");

        // 主条（副手在左侧扩展）
        float barX = -BAR_W / 2f;
        float barY = -BAR_H / 2f;

        if (off && merged) {
            // 合并底板：左侧多 21px 放副手
            SkiaRenderer.drawRRect(canvas, barX - OFF_W - 1f, barY, BAR_W + OFF_W + 1f, BAR_H, r, bgColor);
            // 副手分隔线（ThunderHack Blurry 风格半透明白线）
            SkiaRenderer.drawRect(canvas, barX - 2f, barY + 2.5f, 0.5f, BAR_H - 5f, 0x44FFFFFF);
        } else {
            SkiaRenderer.drawRRect(canvas, barX, barY, BAR_W, BAR_H, r, bgColor);
            if (off) {
                // 分离副手槽
                float gap = 2.5f;
                SkiaRenderer.drawRRect(canvas, barX - OFF_W - gap, barY, OFF_W, OFF_W, r, bgColor);
            }
        }

        // 选中槽高亮（17x17，步进 19.8，平滑滑动）
        int slot = client.player.getInventory().getSelectedSlot();
        float targetX = barX + 2f + slot * SLOT_STEP;
        if (Float.isNaN(selX) || !highlightSlide.getValue()) {
            selX = targetX;
        } else {
            selX = MathUtil.lerp(0.45f, selX, targetX);
        }
        int hlColor = applyAlphaF(0xFF2F2F2F, bgAlpha.getValue() / 100f * 0.9f + 0.1f);
        SkiaRenderer.drawRRect(canvas, selX, barY + 1f, SLOT_SIZE, SLOT_SIZE,
                Math.max(0.5f, r - 1f), hlColor);
        // 选中框描边（accent）
        int accent = com.eastern.util.ThemeColorUtil.getThemeColor();
        try (Paint stroke = new Paint()) {
            stroke.setAntiAlias(true);
            stroke.setMode(PaintMode.STROKE);
            stroke.setStrokeWidth(1f);
            stroke.setColor(applyAlphaF(accent, 0.55f));
            canvas.drawRRect(RRect.makeXYWH(selX + 0.5f, barY + 1.5f,
                    SLOT_SIZE - 1f, SLOT_SIZE - 1f, Math.max(0.5f, r - 1.5f)), stroke);
        }

        // 经验等级（ThunderHack：条不画，只画数字在 hotbar 上方）
        if (showXpLevel.getValue() && client.player.experienceLevel > 0) {
            String level = String.valueOf(client.player.experienceLevel);
            Font font = SkiaFontManager.getMedium(9f);
            if (font != null) {
                float tw = font.measureTextWidth(level);
                SkiaRenderer.drawString(canvas, level, -tw / 2f, barY - 6f + font.getMetrics().getCapHeight() / 2f,
                        font, 0xFF80FF20);
            }
        }
    }

    // 物品渲染：vanilla DrawContext（ThunderHack：0.9 缩放，选中槽上移 2px）
    private void onRenderItems(Render2DEvent event) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getWindow() == null || client.player == null || client.world == null) return;
        if (!isHudVisible(client)) return;

        DrawContext context = event.getContext();
        float hudScale = getScale();
        float cx = centerX(client);
        float cy = centerY(client);

        float barY = cy - BAR_H / 2f * hudScale;

        // 缩放包裹（0.9 物品缩放 × hud 缩放）
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(cx, cy);
        context.getMatrices().scale(0.9f * hudScale, 0.9f * hudScale);
        context.getMatrices().translate(-cx, -cy);

        int slot = client.player.getInventory().getSelectedSlot();

        // 副手
        if (hasOffhand(client)) {
            boolean merged = offhandMode.is("Merged");
            float offX = merged ? (cx + (-BAR_W / 2f - OFF_W + 0.5f) * hudScale)
                    : (cx + (-BAR_W / 2f - OFF_W - 1.5f) * hudScale);
            drawItem(context, client.player.getOffHandStack(), offX, barY + 2.5f * hudScale);
        }

        // 主手 9 格（槽步进 20，选中上移 2px）
        for (int m = 0; m < 9; m++) {
            float n = cx + (-90f + m * 20f + 2f) * hudScale;
            float yOff = (m == slot) ? -2f : 0f;
            ItemStack stack = client.player.getInventory().getStack(m);
            drawItem(context, stack, n, barY + (3f + yOff) * hudScale);
        }

        context.getMatrices().popMatrix();
    }

    private void drawItem(DrawContext context, ItemStack stack, float x, float y) {
        if (stack.isEmpty()) return;
        Render2D.drawItem(context, stack, x, y);
    }

    private static int applyAlphaF(int color, float alpha) {
        alpha = Math.max(0f, Math.min(1f, alpha));
        int a = (int) (((color >> 24) & 0xFF) * alpha);
        return (a << 24) | (color & 0x00FFFFFF);
    }
}
