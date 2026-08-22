package com.eastern.module.impl.hud;

import com.eastern.event.EventBus;
import com.eastern.event.impl.RenderSkiaEvent;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.module.value.impl.ModeValue;
import com.eastern.util.IMinecraft;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.render.NitroTheme;
import com.eastern.util.skia.BlurUtil;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.ClipMode;
import io.github.humbleui.skija.Image;
import io.github.humbleui.skija.ImageFilter;
import io.github.humbleui.skija.Surface;
import net.minecraft.client.MinecraftClient;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.scoreboard.Team;
import net.minecraft.scoreboard.number.NumberFormat;
import net.minecraft.scoreboard.number.StyledNumberFormat;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Scoreboard —— Nitro ui/widget/impl/Scoreboard.java 1:1 移植（新模块）。
 * <p>
 * 【Nitro 原版行为】
 * - ScoreboardRenderEvent cancel（Eastern 落地：MixinInGameHud.renderScoreboardSidebar cancel + receiveObjective）
 * - 条目：getScoreboardEntries(objective) 过滤 hidden，排序 limit 15；
 *   text = Team.decorateName(team, name)，score = formatted(numberFormat)
 * - 宽 = max(标题宽, max(名宽 + ": "宽 + 分数宽)) + 20；行高 10；总高 = 条数×10 + 10
 * - squircle r5 BG_COLOR 背景（前置 blur 5）；Shadow = drawSquircle SHADOW_COLOR + DropShadowOnly(0,0,7,7)
 *   （原版 Gradient 分支已被注释，1:1 保留 Dark 实现）
 * - 标题居中 (x + w/2 - tw/2, y+5)；行文字 (x+5, entryY-5)（cap-top 语义）
 * - Red Numbers：分数右对齐 (x + w - sw - 5)
 * <p>
 * Nitro NameProtect.getName —— Eastern 无该模块，直接用原文本（1:1 差异已注释）。
 * 字号 ×0.5（SkiaFontRenderer 语义）；cap-top → baseline = capTop + capHeight。
 */
public class ScoreboardModule extends HUDModule implements IMinecraft {

    // ===== Nitro 设置（Scoreboard.java 1:1）=====
    public final BoolValue redNums = new BoolValue("Red Numbers", false);
    public final BoolValue blurValue = new BoolValue("Blur", true);
    public final BoolValue shadowValue = new BoolValue("Shadow", true);
    /** Nitro Shadow Mode（"Gradient"|"Dark"，默认 Dark；Gradient 分支原版已注释 → 渲染同 Dark） */
    public final ModeValue shadowMode = new ModeValue("Shadow Mode", "Dark", () -> shadowValue.getValue(), "Gradient", "Dark");

    // ===== Nitro 几何 =====
    private static final float LINE_H = 10f;      // Nitro lineHeight = 10
    private static final float PAD_X = 10f;       // Nitro width = maxWidth + 10 + 10
    private static final float TOP_PAD = 10f;     // Nitro totalHeight = entries*10 + 10
    private static final float RADIUS = 5f;       // Nitro squircle r = 5
    private static final float FONT_SIZE = 18f * 0.5f;   // FontSet.MISANS 18 → 9px
    private static final int WHITE = 0xFFFFFFFF;
    private static final float BLUR_R = 5f;   // Nitro blur 5

    /** 行数据（Nitro record ScoreboardEntry 同构） */
    private record Row(String name, String score, float scoreWidth) {}

    /** mixin 转交的当前 objective（Nitro onRenderScoreboard setObjective 语义；500ms 无更新视为失效） */
    private static volatile ScoreboardObjective currentObjective;
    private static volatile long objectiveTime;

    public static void receiveObjective(ScoreboardObjective objective) {
        currentObjective = objective;
        objectiveTime = System.currentTimeMillis();
    }

    private final Consumer<RenderSkiaEvent> renderListener = this::onRender;

    public ScoreboardModule() {
        super("Scoreboard", "Nitro Scoreboard widget: renders the sidebar with Skia.", 0.78f, 0.4f);
        // Nitro 自带 Shadow/Blur 设置 → 隐藏基类通用设置
        baseSettingsVisible = () -> false;
    }

    @Override
    public void onEnable() {
        EventBus.INSTANCE.subscribe(RenderSkiaEvent.class, renderListener);
    }

    @Override
    public void onDisable() {
        EventBus.INSTANCE.unsubscribe(RenderSkiaEvent.class, renderListener);
    }

    // ========== 行数据（Nitro render 数据流 1:1）==========

    private List<Row> buildRows() {
        ScoreboardObjective objective = currentObjective;
        if (objective == null || System.currentTimeMillis() - objectiveTime > 500L) return List.of();
        try {
            io.github.humbleui.skija.Font font = SkiaFontManager.getFont("nitro-misans", FONT_SIZE);
            if (font == null) return List.of();

            net.minecraft.scoreboard.Scoreboard scoreboard = objective.getScoreboard();
            NumberFormat numberFormat = objective.getNumberFormatOr(StyledNumberFormat.RED);

            List<Row> out = new ArrayList<>();
            objective.getScoreboard().getScoreboardEntries(objective).stream()
                    .filter(entry -> !entry.hidden())
                    .sorted((a, b) -> Integer.compare(b.value(), a.value()))   // MC SCOREBOARD_ENTRY_COMPARATOR（value 降序）
                    .limit(15L)
                    .forEach(entry -> {
                        // Nitro: text = ClientInstance.textToString(Team.decorateName(team, name)) + NameProtect
                        Team team = scoreboard.getScoreHolderTeam(entry.owner());
                        String text = (team != null
                                ? Team.decorateName(team, entry.name())
                                : entry.name()).getString();
                        String score = entry.formatted(numberFormat).getString();
                        out.add(new Row(text, score,
                                SkiaRenderer.getStringWidth(score, font)));
                    });
            return out;
        } catch (Throwable t) {
            return List.of();
        }
    }

    /** 标题（Nitro displayName，NameProtect 跳过） */
    private String displayName() {
        ScoreboardObjective objective = currentObjective;
        return objective != null ? objective.getDisplayName().getString() : "";
    }

    /** 布局（宽/高） */
    private float computeWidth(List<Row> rows, io.github.humbleui.skija.Font font) {
        float displayNameWidth = SkiaRenderer.getStringWidth(displayName(), font);
        float maxWidth = displayNameWidth;
        float colonWidth = SkiaRenderer.getStringWidth(": ", font);
        for (Row row : rows) {
            maxWidth = Math.max(maxWidth, SkiaRenderer.getStringWidth(row.name(), font)
                    + (row.scoreWidth() > 0 ? colonWidth + row.scoreWidth() : 0f));
        }
        return maxWidth + PAD_X + PAD_X;
    }

    @Override
    public float getHudWidth() {
        List<Row> rows = buildRows();
        if (rows.isEmpty()) return 80f * getScale();
        io.github.humbleui.skija.Font font = SkiaFontManager.getFont("nitro-misans", FONT_SIZE);
        return font != null ? computeWidth(rows, font) * getScale() : 80f;
    }

    @Override
    public float getHudHeight() {
        List<Row> rows = buildRows();
        if (rows.isEmpty()) return 40f * getScale();
        return (rows.size() * LINE_H + TOP_PAD) * getScale();
    }

    // ========== 渲染 ==========

    private void onRender(RenderSkiaEvent event) {
        MinecraftClient client = event.client();
        if (client == null || client.getWindow() == null || client.player == null || client.world == null) return;
        if (client.currentScreen instanceof com.eastern.ui.hud.HUDDesignerScreen) return;
        if (client.currentScreen != null) {
            if (!(client.currentScreen instanceof net.minecraft.client.gui.screen.ChatScreen)
                    && !(client.currentScreen instanceof com.eastern.ui.clickgui.ClickGuiScreen)
                    && !(client.currentScreen instanceof com.eastern.ui.oneconfig.OneConfigStyleGuiScreen)) return;
        }

        List<Row> rows = buildRows();
        if (rows.isEmpty()) return;
        io.github.humbleui.skija.Font font = SkiaFontManager.getFont("nitro-misans", FONT_SIZE);
        if (font == null) return;

        float width = computeWidth(rows, font);
        float totalH = rows.size() * LINE_H + TOP_PAD;

        float windowScale = (float) client.getWindow().getScaleFactor();
        float hudScale = getScale();
        float originX = getX(client.getWindow().getScaledWidth());
        float originY = getY(client.getWindow().getScaledHeight());

        // backdrop blur 快照（Skia 回调外做 GL；Nitro blur 5）
        Surface surface = SkiaRenderer.getSurface();
        Image backdrop = blurValue.getValue() && surface != null
                ? BlurUtil.captureBackbuffer(surface.getWidth(), surface.getHeight()) : null;

        SkiaRenderer.render(canvas -> {
            canvas.save();
            canvas.scale(windowScale, windowScale);
            canvas.translate(originX, originY);
            canvas.scale(hudScale, hudScale);
            // bottom-anchor：内容画 [-totalH, 0]（Nitro posY = 卡片顶 yTop）
            draw(canvas, -totalH, width, totalH, rows, font,
                    backdrop, surface != null ? surface.getWidth() : 0,
                    surface != null ? surface.getHeight() : 0);
            canvas.restore();
        });

        if (backdrop != null) backdrop.close();
    }

    private void draw(Canvas canvas, float yTop, float width, float totalH, List<Row> rows,
                      io.github.humbleui.skija.Font font, Image backdrop, int fbW, int fbH) {
        // 1. blur（Nitro RenderUtil.blur(matrices, x, y, w, h, 5, 5, 1)）+ squircle 背景 r5 BG_COLOR
        canvas.save();
        SkiaRenderer.clipSquircle(canvas, 0f, yTop, width, totalH, RADIUS, ClipMode.INTERSECT);
        if (backdrop != null && fbW > 0 && fbH > 0) {
            BlurUtil.drawCapturedBackbuffer(canvas, backdrop, fbW, fbH, BLUR_R, 1f);
        }
        SkiaRenderer.drawSquircle(canvas, 0f, yTop, width, totalH, RADIUS, NitroTheme.BG_COLOR);
        canvas.restore();

        // 2. Shadow（Nitro Dark 分支：drawSquircle SHADOW_COLOR + DropShadowOnly(0,0,7,7)）
        if (shadowValue.getValue()) {
            SkiaRenderer.drawSquircle(canvas, 0f, yTop, width, totalH, RADIUS, NitroTheme.SHADOW_COLOR,
                    paint -> paint.setImageFilter(ImageFilter.makeDropShadowOnly(0, 0, 7, 7, NitroTheme.SHADOW_COLOR)));
        }

        float capH = font.getMetrics().getCapHeight();

        // 3. 标题居中（Nitro: x + w/2 - tw/2, y + 5；cap-top → baseline）
        String display = displayName();
        float displayNameWidth = SkiaRenderer.getStringWidth(display, font);
        SkiaRenderer.drawString(canvas, display, 0f + width / 2f - displayNameWidth / 2f,
                yTop + 5f + capH, font, WHITE);

        // 4. 行文字（Nitro: entryY = y + totalH - (n-index)*9；字 y = entryY - 5）
        for (int index = 0; index < rows.size(); index++) {
            Row row = rows.get(index);
            float entryY = yTop + totalH - (rows.size() - index) * 9f;
            SkiaRenderer.drawString(canvas, row.name(), 5f, entryY - 5f + capH, font, WHITE);

            if (redNums.getValue()) {
                SkiaRenderer.drawString(canvas, row.score(),
                        width - row.scoreWidth() - 5f, entryY - 5f + capH, font, WHITE);
            }
        }
    }

    // ========== EditHUD 预览（无 objective 时用 demo 数据） ==========

    @Override
    public boolean renderDesignerPreview(Canvas canvas, float slotX, float slotY, float slotW, float slotH, float alpha) {
        io.github.humbleui.skija.Font font = SkiaFontManager.getFont("nitro-misans", FONT_SIZE);
        if (font == null) return false;

        List<Row> rows = buildRows();
        String display = displayName();
        if (rows.isEmpty()) {
            display = "Scoreboard";
            rows = List.of(new Row("Player", "10", SkiaRenderer.getStringWidth("10", font)),
                    new Row("You", "5", SkiaRenderer.getStringWidth("5", font)));
        }

        float width = computeWidth(rows, font);
        float totalH = rows.size() * LINE_H + TOP_PAD;

        canvas.save();
        canvas.translate(slotX, slotY);
        canvas.scale(getScale(), getScale());
        draw(canvas, 0f, width, totalH, rows, font, null, 0, 0);
        canvas.restore();
        return true;
    }
}
