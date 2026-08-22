package com.eastern.module.impl.hud;

import com.eastern.Eastern;
import com.eastern.event.EventBus;
import com.eastern.event.impl.RenderSkiaEvent;
import com.eastern.module.impl.render.ClickGui;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.skia.BlurUtil;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.ClipMode;
import io.github.humbleui.skija.Image;
import io.github.humbleui.skija.Surface;
import io.github.humbleui.types.RRect;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;


public class PotionHudModule extends HUDModule {


    public final BoolValue showIcon = new BoolValue("Show Icon", true);


    private static final float ROW_W = 120f;        // Soar targetWidth 120
    private static final float ROW_H = 28f;         // Soar height 28
    private static final float ROW_GAP = 4f;        // Soar 步进 30 - 28
    private static final float RADIUS = 4f;         // Soar r4
    private static final float ICON = 18f;          // Soar baseIconSize 18
    private static final float ICON_PAD = 5f;       // Soar x+5
    private static final float TEXT_X_OFF = ICON_PAD + ICON + 5f;  // Soar textX
    private static final float SLIDE = 40f;         // 入场滑入距离（Soar -120 相对本 HUD 120 宽）
    private static final int BG = 0x50000000;       // Soar (0,0,0,80)
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GRAY_200 = 0xFFC8C8C8; // Soar (200,200,200)
    private static final int SHADOW_COLOR = 0x55000000;
    private static final float SHADOW_SPREAD = 2f;
    private static final int DEFAULT_THEME = 0xFF1967FF;

    private static final class Row {
        final StatusEffect effectType;
        StatusEffectInstance effect;
        float alpha;
        float offsetX = -SLIDE;
        float y, targetY;
        boolean fadingOut;
        int seenMax;      // 进度分母：观测到的最大 duration

        Row(StatusEffectInstance effect, float y) {
            this.effect = effect;
            this.effectType = effect.getEffectType().value();
            this.y = y;
            this.targetY = y;
            this.alpha = 0f;
        }
    }

    private final List<Row> rows = new ArrayList<>();
    private final Consumer<RenderSkiaEvent> renderListener = this::onRender;
    private long lastFrame = System.currentTimeMillis();

    /** MC 原版药水贴图缓存（textures/mob_effect/xxx.png） */
    private static final Map<Identifier, Image> ICON_CACHE = new HashMap<>();
    private static final Set<Identifier> ICON_FAILED = new HashSet<>();

    public PotionHudModule() {
        super("PotionEffects", "Displays active potion effects.", 0.01f, 0.10f);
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

    // ========== 工具 ==========

    private static int themeColor() {
        try {
            ClickGui cg = Eastern.instance.getModuleManager().getModule(ClickGui.class);
            return cg != null ? cg.getThemeColor() : DEFAULT_THEME;
        } catch (Throwable t) {
            return DEFAULT_THEME;
        }
    }

    /** Soar formatDuration：m:ss；-1 → ∞ */
    private static String formatDuration(StatusEffectInstance effect) {
        int duration = effect.getDuration();
        if (duration == -1 || effect.isInfinite()) return "∞";
        int minutes = duration / 1200;
        int seconds = (duration % 1200) / 20;
        if (minutes >= 60) return String.format("%d:%02d:%02d", minutes / 60, minutes % 60, seconds);
        return String.format("%d:%02d", minutes, seconds);
    }

    /** Soar 名称：I18n 翻译 + 罗马等级（I 级省略） */
    private static String effectName(StatusEffectInstance effect) {
        String name = I18n.translate(effect.getEffectType().value().getTranslationKey());
        if (effect.getAmplifier() > 0) {
            name += " " + I18n.translate("enchantment.level." + (effect.getAmplifier() + 1));
        }
        return name;
    }

    /** MC 原版药水图标（ResourceManager → skija Image，缓存；缺失返回 null） */
    private static Image mobEffectIcon(StatusEffect effect) {
        Identifier texId = null;
        try {
            Identifier effectId = Registries.STATUS_EFFECT.getId(effect);
            if (effectId == null) return null;
            texId = Identifier.of("minecraft", "textures/mob_effect/" + effectId.getPath() + ".png");
        } catch (Throwable t) {
            return null;
        }
        Image cached = ICON_CACHE.get(texId);
        if (cached != null) return cached;
        if (ICON_FAILED.contains(texId)) return null;
        try (var is = MinecraftClient.getInstance().getResourceManager().getResourceOrThrow(texId).getInputStream()) {
            Image img = Image.makeFromEncoded(is.readAllBytes());
            ICON_CACHE.put(texId, img);
            return img;
        } catch (Throwable t) {
            ICON_FAILED.add(texId);
            return null;
        }
    }

    // ========== 尺寸（Soar：120 × 30n + 6 → 本实现无边距版） ==========

    private int visibleCount() {
        int n = 0;
        for (Row r : rows) if (!r.fadingOut || r.alpha > 0.01f) n++;
        return n;
    }

    @Override
    public float getHudWidth() {
        return Math.max(40f, ROW_W * getScale());
    }

    @Override
    public float getHudHeight() {
        int n = visibleCount();
        // EditHUD 预览画 2 行 demo —— 无药水时框高按 demo 行数，否则框只有 10px 预览溢出
        if (n == 0 && mc.currentScreen instanceof com.eastern.ui.hud.HUDDesignerScreen) n = 2;
        return Math.max(10f, n * (ROW_H + ROW_GAP) * getScale());
    }

    // ========== 渲染 ==========

    private void onRender(RenderSkiaEvent event) {
        MinecraftClient client = event.client();
        if (client == null || client.getWindow() == null || client.player == null) return;
        if (client.currentScreen != null) {
            if (client.currentScreen instanceof com.eastern.ui.hud.HUDDesignerScreen) return;
            if (!(client.currentScreen instanceof net.minecraft.client.gui.screen.ChatScreen)
                    && !(client.currentScreen instanceof com.eastern.ui.clickgui.ClickGuiScreen)
                    && !(client.currentScreen instanceof com.eastern.ui.oneconfig.OneConfigStyleGuiScreen)) return;
        }

        // ===== Soar onClientTick：同步列表（FadeOut 标记 / 新行入场 / maxDuration 记录） =====
        List<StatusEffectInstance> effects = new ArrayList<>(client.player.getStatusEffects());
        for (Row row : rows) {
            boolean found = false;
            for (StatusEffectInstance e : effects) {
                if (e.getEffectType().value() == row.effectType) { found = true; break; }
            }
            if (!found) row.fadingOut = true;
        }
        float targetY = 0f;
        for (StatusEffectInstance e : effects) {
            Row row = null;
            for (Row r : rows) {
                if (r.effectType == e.getEffectType().value()) { row = r; break; }
            }
            if (row == null) {
                row = new Row(e, rows.size() * (ROW_H + ROW_GAP));
                rows.add(row);
            }
            row.effect = e;
            row.fadingOut = false;
            int dur = e.getDuration();
            if (dur > row.seenMax) row.seenMax = dur;
            row.targetY = targetY;
            targetY += ROW_H + ROW_GAP;
        }
        // 名称排序稳定（Soar 按 I18n 名排序，重排 y 平滑追踪）
        rows.sort(Comparator.comparing(r -> effectName(r.effect)));
        float reflow = 0f;
        for (Row r : rows) {
            if (!r.fadingOut) { r.targetY = reflow; reflow += ROW_H + ROW_GAP; }
        }
        rows.removeIf(r -> r.fadingOut && r.alpha <= 0.01f);
        if (rows.isEmpty()) return;

        // ===== Soar update：帧率无关指数衰减（Soar 0.15/帧 → dt 归一 ~140ms 收敛） =====
        long now = System.currentTimeMillis();
        float dt = Math.min(50f, now - lastFrame);
        lastFrame = now;
        float k = dt <= 0f ? 0f : 1f - (float) Math.pow(0.001f, dt / 140f);

        float windowScale = (float) client.getWindow().getScaleFactor();
        float hudScale = getScale();
        float originX = getX(client.getWindow().getScaledWidth());
        float originY = getY(client.getWindow().getScaledHeight());   // bottom-anchor（基类约定）：originY = 框底
        int theme = themeColor();
        float totalH = visibleCount() * (ROW_H + ROW_GAP);            // 内容整体画在 anchor 上方 [-totalH, 0]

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
            canvas.translate(0f, -totalH);

            for (Row row : rows) {
                // Soar update()：alpha / offsetX / y 三通道追踪
                row.alpha += ((row.fadingOut ? 0f : 1f) - row.alpha) * k;
                row.offsetX += ((row.fadingOut ? -SLIDE : 0f) - row.offsetX) * k;
                row.y += (row.targetY - row.y) * k;

                drawRow(canvas, row, theme, backdrop, fbW, fbH);
            }

            canvas.restore();
        });

        if (backdrop != null) backdrop.close();
    }

    /** Soar drawModernPotionEffect 逐行对照 */
    private void drawRow(Canvas canvas, Row row, int theme, Image backdrop, int fbW, int fbH) {
        float alpha = row.alpha;
        if (alpha <= 0.01f) return;
        StatusEffectInstance e = row.effect;
        StatusEffect effect = row.effectType;

        float x = row.offsetX;
        float y = row.y;
        float w = ROW_W;
        float h = ROW_H;

        // 1. 柔影（可开关，HUDModule.Shadow）
        if (isShadowEnabled()) {
            float sr = getShadowRadius();
            try (io.github.humbleui.skija.Paint sp = new io.github.humbleui.skija.Paint()) {
                sp.setColor(SkiaRenderer.multiplyAlpha(SHADOW_COLOR, alpha));
                sp.setImageFilter(io.github.humbleui.skija.ImageFilter.makeBlur(
                        sr, sr, io.github.humbleui.skija.FilterTileMode.DECAL));
                canvas.save();
                SkiaRenderer.clipRRect(canvas, x - SHADOW_SPREAD, y - SHADOW_SPREAD,
                        w + 2f * SHADOW_SPREAD, h + 2f * SHADOW_SPREAD, RADIUS + SHADOW_SPREAD, ClipMode.DIFFERENCE);
                canvas.drawRRect(RRect.makeXYWH(x - SHADOW_SPREAD, y - SHADOW_SPREAD,
                        w + 2f * SHADOW_SPREAD, h + 2f * SHADOW_SPREAD, RADIUS + SHADOW_SPREAD), sp);
                canvas.restore();
            }
        }

        canvas.save();
        SkiaRenderer.clipRRect(canvas, x, y, w, h, RADIUS, ClipMode.INTERSECT);

        // 2. backdrop blur（可调半径）+ Soar 黑底 (0,0,0,80)
        if (backdrop != null && fbW > 0 && fbH > 0 && alpha > 0.06f) {
            BlurUtil.drawCapturedBackbuffer(canvas, backdrop, fbW, fbH, getBlurRadius(), alpha);
        }
        SkiaRenderer.drawRRect(canvas, x, y, w, h, RADIUS, SkiaRenderer.multiplyAlpha(BG, alpha));

        // 3. Soar 药水本色进度条：整行填充（duration/maxDuration，alpha 120）
        int dur = e.getDuration();
        float progress = dur == -1 || e.isInfinite() ? 1f
                : row.seenMax <= 0 ? 1f : Math.min(1f, Math.max(0f, dur / (float) row.seenMax));
        int potionColor = 0xFF000000 | (effect.getColor() & 0xFFFFFF);
        int fill = (int) (120 * alpha) << 24 | (potionColor & 0x00FFFFFF);
        if (progress > 0.005f) {
            SkiaRenderer.drawRRect(canvas, x, y, w * progress, h, RADIUS, fill);
        }

        // 4. Soar 原版图标：±5% 正弦脉冲（相位 per-row）
        if (showIcon.getValue()) {
            float pulse = 1f + 0.05f * (float) Math.sin(System.currentTimeMillis() / 300.0 + row.hashCode() / 10.0);
            float iconSize = ICON * pulse;
            float iconX = x + ICON_PAD + (ICON - iconSize) / 2f;
            float iconY = y + h / 2f - iconSize / 2f;
            Image icon = mobEffectIcon(effect);
            if (icon != null) {
                canvas.save();
                canvas.translate(iconX, iconY);
                canvas.scale(iconSize / icon.getWidth(), iconSize / icon.getHeight());
                canvas.drawImage(icon, 0f, 0f);
                canvas.restore();
            } else {
                // Soar fallback：药水色圆角占位
                SkiaRenderer.drawRRect(canvas, iconX, iconY, iconSize, iconSize, 2f,
                        SkiaRenderer.multiplyAlpha(0xFF494F5C, alpha));
            }
        }

        // 5. Soar 双行文字：名称 9 白 / 时间 8 灰
        float textX = x + (showIcon.getValue() ? TEXT_X_OFF : ICON_PAD);
        var nameF = SkiaFontManager.getInterRegular(9.5f);
        var timeF = SkiaFontManager.getInterRegular(9f);
        if (nameF != null) {
            SkiaRenderer.drawString(canvas, effectName(e), textX, y + 11f,
                    nameF, SkiaRenderer.multiplyAlpha(WHITE, alpha));
        }
        if (timeF != null) {
            SkiaRenderer.drawString(canvas, formatDuration(e), textX, y + 22f,
                    timeF, SkiaRenderer.multiplyAlpha(GRAY_200, alpha));
        }

        canvas.restore();
    }

    // ========== EditHUD 预览（Soar demo：Speed 1:00 + Regeneration II 0:30） ==========

    @Override
    public boolean renderDesignerPreview(Canvas canvas, float slotX, float slotY, float slotW, float slotH, float alpha) {
        canvas.save();
        canvas.translate(slotX, slotY);
        canvas.scale(getScale(), getScale());

        String[][] demo = {{"Speed", "1:00", "7CAFC6"}, {"Regeneration II", "0:30", "CD5CAB"}};
        float[] demoProg = {1f, 0.5f};
        float y = 0f;
        for (int di = 0; di < demo.length; di++) {
            String[] d = demo[di];
            float w = ROW_W;
            // 柔影（可开关，与实际渲染同款）
            if (isShadowEnabled()) {
                float sr = getShadowRadius();
                try (io.github.humbleui.skija.Paint sp = new io.github.humbleui.skija.Paint()) {
                    sp.setColor(SkiaRenderer.multiplyAlpha(SHADOW_COLOR, alpha));
                    sp.setImageFilter(io.github.humbleui.skija.ImageFilter.makeBlur(
                            sr, sr, io.github.humbleui.skija.FilterTileMode.DECAL));
                    canvas.save();
                    SkiaRenderer.clipRRect(canvas, -SHADOW_SPREAD, y - SHADOW_SPREAD,
                            w + 2f * SHADOW_SPREAD, ROW_H + 2f * SHADOW_SPREAD, RADIUS + SHADOW_SPREAD, ClipMode.DIFFERENCE);
                    canvas.drawRRect(RRect.makeXYWH(-SHADOW_SPREAD, y - SHADOW_SPREAD,
                            w + 2f * SHADOW_SPREAD, ROW_H + 2f * SHADOW_SPREAD, RADIUS + SHADOW_SPREAD), sp);
                    canvas.restore();
                }
            }
            canvas.save();
            SkiaRenderer.clipRRect(canvas, 0f, y, w, ROW_H, RADIUS, ClipMode.INTERSECT);
            SkiaRenderer.drawRRect(canvas, 0f, y, w, ROW_H, RADIUS, SkiaRenderer.multiplyAlpha(BG, alpha));
            int rgb = Integer.parseInt(d[2], 16);
            int fill = (int) (120 * alpha) << 24 | rgb;
            SkiaRenderer.drawRRect(canvas, 0f, y, w * demoProg[di], ROW_H, RADIUS, fill);
            // 占位图标（demo 不读贴图，画药水色块）
            if (showIcon.getValue()) {
                SkiaRenderer.drawRRect(canvas, ICON_PAD, y + (ROW_H - ICON) / 2f, ICON, ICON, 2f,
                        SkiaRenderer.multiplyAlpha(0xFF000000 | rgb, alpha));
            }
            var nameF = SkiaFontManager.getInterRegular(9.5f);
            var timeF = SkiaFontManager.getInterRegular(9f);
            float textX = showIcon.getValue() ? TEXT_X_OFF : ICON_PAD;
            if (nameF != null) {
                SkiaRenderer.drawString(canvas, d[0], textX, y + 11f, nameF, SkiaRenderer.multiplyAlpha(WHITE, alpha));
            }
            if (timeF != null) {
                SkiaRenderer.drawString(canvas, d[1], textX, y + 22f, timeF, SkiaRenderer.multiplyAlpha(GRAY_200, alpha));
            }
            canvas.restore();
            y += ROW_H + ROW_GAP;
        }

        canvas.restore();
        return true;
    }
}
