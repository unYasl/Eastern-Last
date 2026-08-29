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
import java.util.Map;
import java.util.function.Consumer;


// 侧边栏 HUD，计分板数据由 Mixin 喂进来，支持 § 颜色码和 hex 颜色
public class ScoreboardModule extends HUDModule implements IMinecraft {


    public final BoolValue redNums = new BoolValue("Red Numbers", false);
    public final BoolValue blurValue = new BoolValue("Blur", true);
    public final BoolValue shadowValue = new BoolValue("Shadow", true);

    public final ModeValue shadowMode = new ModeValue("Shadow Mode", "Dark", () -> shadowValue.getValue(), "Gradient", "Dark");


    private static final float LINE_H = 10f;
    private static final float PAD_X = 10f;
    private static final float TOP_PAD = 10f;
    private static final float RADIUS = 5f;
    private static final float FONT_SIZE = 18f * 0.5f;
    private static final int WHITE = 0xFFFFFFFF;
    private static final float BLUR_R = 5f;


    private record Row(String name, String score, float scoreWidth) {}


    private static final Map<Character, Integer> MC_COLORS = Map.ofEntries(
            Map.entry('0', 0xFF000000), Map.entry('1', 0xFF0000AA), Map.entry('2', 0xFF00AA00),
            Map.entry('3', 0xFF00AAAA), Map.entry('4', 0xFFAA0000), Map.entry('5', 0xFFAA00AA),
            Map.entry('6', 0xFFFFAA00), Map.entry('7', 0xFFAAAAAA), Map.entry('8', 0xFF555555),
            Map.entry('9', 0xFF5555FF), Map.entry('a', 0xFF55FF55), Map.entry('b', 0xFF55FFFF),
            Map.entry('c', 0xFFFF5555), Map.entry('d', 0xFFFF55FF), Map.entry('e', 0xFFFFFF55),
            Map.entry('f', 0xFFFFFFFF));


    private static void drawColoredString(Canvas canvas, String text, float x, float baseline,
                                          io.github.humbleui.skija.Font font, int defaultColor) {

        io.github.humbleui.skija.Font symbolFont = SkiaFontManager.getFont("segoe-symbol", font.getSize());
        io.github.humbleui.skija.Typeface mainTf = SkiaFontManager.get("nitro-misans");
        io.github.humbleui.skija.Typeface symTf = SkiaFontManager.get("segoe-symbol");
        boolean canFallback = symbolFont != null && symTf != null && mainTf != null;

        int color = defaultColor;
        float cx = x;
        StringBuilder seg = new StringBuilder();
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == '§' && i + 1 < text.length()) {
                char code = Character.toLowerCase(text.charAt(i + 1));


                if (code == 'x' && i + 13 < text.length()) {
                    StringBuilder hex = new StringBuilder();
                    boolean valid = true;
                    for (int k = 0; k < 6; k++) {
                        char a = text.charAt(i + 2 + k * 2);
                        char b = text.charAt(i + 3 + k * 2);
                        if (a != '§' || !isHexDigit(b)) {
                            valid = false;
                            break;
                        }
                        hex.append(b);
                    }
                    if (valid) {
                        flushSegment(canvas, seg, cx, baseline, font, symbolFont, mainTf, symTf, canFallback, color);
                        cx += segmentWidth(seg, font, symbolFont, mainTf, symTf, canFallback);
                        seg.setLength(0);
                        try {
                            color = 0xFF000000 | Integer.parseInt(hex.toString(), 16);
                        } catch (NumberFormatException ignored) {
                        }
                        i += 14;
                        continue;
                    }
                }


                if (!seg.isEmpty()) {
                    flushSegment(canvas, seg, cx, baseline, font, symbolFont, mainTf, symTf, canFallback, color);
                    cx += segmentWidth(seg, font, symbolFont, mainTf, symTf, canFallback);
                    seg.setLength(0);
                }
                Integer newColor = MC_COLORS.get(code);
                if (newColor != null) color = newColor;
                else if (code == 'r') color = defaultColor;

                i += 2;
            } else {
                seg.append(c);
                i++;
            }
        }
        if (!seg.isEmpty()) {
            flushSegment(canvas, seg, cx, baseline, font, symbolFont, mainTf, symTf, canFallback, color);
        }
    }

    private static boolean isHexDigit(char c) {
        return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
    }


    private static void flushSegment(Canvas canvas, StringBuilder seg, float x, float baseline,
                                     io.github.humbleui.skija.Font font, io.github.humbleui.skija.Font symbolFont,
                                     io.github.humbleui.skija.Typeface mainTf, io.github.humbleui.skija.Typeface symTf,
                                     boolean canFallback, int color) {
        if (seg.isEmpty()) return;
        if (!canFallback) {
            SkiaRenderer.drawString(canvas, seg.toString(), x, baseline, font, color);
            return;
        }
        int i = 0;
        float cx = x;
        while (i < seg.length()) {
            int cp = seg.codePointAt(i);
            int charCount = Character.charCount(cp);
            String ch = new String(Character.toChars(cp));
            io.github.humbleui.skija.Font useFont = mainTf.getUTF32Glyph(cp) != 0
                    ? font : symbolFont;
            SkiaRenderer.drawString(canvas, ch, cx, baseline, useFont, color);
            cx += SkiaRenderer.getStringWidth(ch, useFont);
            i += charCount;
        }
    }


    private static float segmentWidth(StringBuilder seg, io.github.humbleui.skija.Font font,
                                      io.github.humbleui.skija.Font symbolFont,
                                      io.github.humbleui.skija.Typeface mainTf,
                                      io.github.humbleui.skija.Typeface symTf, boolean canFallback) {
        if (seg.isEmpty()) return 0f;
        if (!canFallback) return SkiaRenderer.getStringWidth(seg.toString(), font);
        float w = 0f;
        int i = 0;
        while (i < seg.length()) {
            int cp = seg.codePointAt(i);
            String ch = new String(Character.toChars(cp));
            io.github.humbleui.skija.Font useFont = mainTf.getUTF32Glyph(cp) != 0
                    ? font : symbolFont;
            w += SkiaRenderer.getStringWidth(ch, useFont);
            i += Character.charCount(cp);
        }
        return w;
    }


    private static String stripCodes(String text) {
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == '§' && i + 1 < text.length()) {
                char code = Character.toLowerCase(text.charAt(i + 1));
                if (code == 'x' && i + 13 < text.length()) {

                    boolean valid = true;
                    for (int k = 0; k < 6; k++) {
                        char a = text.charAt(i + 2 + k * 2);
                        char b = text.charAt(i + 3 + k * 2);
                        if (a != '§' || !isHexDigit(b)) {
                            valid = false;
                            break;
                        }
                    }
                    if (valid) {
                        i += 14;
                        continue;
                    }
                }
                i += 2;
            } else {
                out.append(c);
                i++;
            }
        }
        return out.toString();
    }


    private static float measureText(String text, io.github.humbleui.skija.Font font) {
        String plain = stripCodes(text);
        io.github.humbleui.skija.Font symbolFont = SkiaFontManager.getFont("segoe-symbol", font.getSize());
        io.github.humbleui.skija.Typeface mainTf = SkiaFontManager.get("nitro-misans");
        io.github.humbleui.skija.Typeface symTf = SkiaFontManager.get("segoe-symbol");
        if (symbolFont == null || symTf == null || mainTf == null) {
            return SkiaRenderer.getStringWidth(plain, font);
        }
        float w = 0f;
        int i = 0;
        while (i < plain.length()) {
            int cp = plain.codePointAt(i);
            String ch = new String(Character.toChars(cp));
            io.github.humbleui.skija.Font useFont = mainTf.getUTF32Glyph(cp) != 0
                    ? font : symbolFont;
            w += SkiaRenderer.getStringWidth(ch, useFont);
            i += Character.charCount(cp);
        }
        return w;
    }


    private static volatile ScoreboardObjective currentObjective;
    private static volatile long objectiveTime;

    public static void receiveObjective(ScoreboardObjective objective) {
        currentObjective = objective;
        objectiveTime = System.currentTimeMillis();
    }

    private final Consumer<RenderSkiaEvent> renderListener = this::onRender;

    public ScoreboardModule() {
        super("Scoreboard", "Nitro Scoreboard widget: renders the sidebar with Skia.", 0.78f, 0.4f);

        baseSettingsVisible = () -> false;
    }


    private float opalAvoidOffset() {
        ArrayListModule arrayList = instance.getModuleManager().getModule(ArrayListModule.class);
        if (arrayList == null || !arrayList.isEnabled()
                || !arrayList.style.is("Opal") || !arrayList.opalOffsetScoreboard.getValue()) {
            return 0f;
        }
        if (mc.player == null || mc.getWindow() == null) return 0f;
        float sw = mc.getWindow().getScaledWidth();
        float sh = mc.getWindow().getScaledHeight();
        boolean arrayRight = arrayList.getX(sw) >= sw / 2f;
        boolean scoreRight = getX(sw) >= sw / 2f;
        float arrayH = arrayList.getHudHeight();
        if (arrayRight && scoreRight && arrayH > 1f
                && getY(sh) >= arrayList.getY(sh) - arrayH) {
            return arrayH;
        }
        return 0f;
    }

    @Override
    public void onEnable() {
        EventBus.INSTANCE.subscribe(RenderSkiaEvent.class, renderListener);
    }

    @Override
    public void onDisable() {
        EventBus.INSTANCE.unsubscribe(RenderSkiaEvent.class, renderListener);
    }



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
                    .sorted((a, b) -> Integer.compare(b.value(), a.value()))
                    .limit(15L)
                    .forEach(entry -> {

                        Team team = scoreboard.getScoreHolderTeam(entry.owner());
                        String text = (team != null
                                ? Team.decorateName(team, entry.name())
                                : entry.name()).getString();
                        String score = entry.formatted(numberFormat).getString();
                        out.add(new Row(text, score,
                                measureText(score, font)));
                    });
            return out;
        } catch (Throwable t) {
            return List.of();
        }
    }


    private String displayName() {
        ScoreboardObjective objective = currentObjective;
        return objective != null ? objective.getDisplayName().getString() : "";
    }


    private float computeWidth(List<Row> rows, io.github.humbleui.skija.Font font) {
        float displayNameWidth = measureText(displayName(), font);
        float maxWidth = displayNameWidth;
        float colonWidth = SkiaRenderer.getStringWidth(": ", font);
        for (Row row : rows) {
            maxWidth = Math.max(maxWidth, measureText(row.name(), font)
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


    @Override
    public float getDesignerTop(float screenH) {
        return super.getDesignerTop(screenH) + opalAvoidOffset();
    }


    @Override
    public void setPositionInScreen(float anchorX, float anchorY, float screenW, float screenH) {
        float yNoOffset = anchorY - opalAvoidOffset();
        setPositionRatio(
                Math.max(0f, Math.min(1f, anchorX / screenW)),
                Math.max(0f, Math.min(1f, (yNoOffset + getHudHeight()) / screenH)));
    }



    private void onRender(RenderSkiaEvent event) {
        MinecraftClient client = event.client();
        if (client == null || client.getWindow() == null || client.player == null || client.world == null) return;
        if (!isHudVisible(client)) return;

        List<Row> rows = buildRows();
        if (rows.isEmpty()) return;
        io.github.humbleui.skija.Font font = SkiaFontManager.getFont("nitro-misans", FONT_SIZE);
        if (font == null) return;

        float width = computeWidth(rows, font);
        float totalH = rows.size() * LINE_H + TOP_PAD;

        float windowScale = (float) client.getWindow().getScaleFactor();
        float hudScale = getScale();
        float originX = getX(client.getWindow().getScaledWidth());


        final float originY = getY(client.getWindow().getScaledHeight()) + opalAvoidOffset();


        Surface surface = SkiaRenderer.getSurface();
        Image backdrop = blurValue.getValue() && surface != null
                ? BlurUtil.captureBackbuffer(surface.getWidth(), surface.getHeight()) : null;

        SkiaRenderer.render(canvas -> {
            canvas.save();
            canvas.scale(windowScale, windowScale);
            canvas.translate(originX, originY);
            canvas.scale(hudScale, hudScale);

            draw(canvas, -totalH, width, totalH, rows, font,
                    backdrop, surface != null ? surface.getWidth() : 0,
                    surface != null ? surface.getHeight() : 0);
            canvas.restore();
        });

        if (backdrop != null) backdrop.close();
    }

    private void draw(Canvas canvas, float yTop, float width, float totalH, List<Row> rows,
                      io.github.humbleui.skija.Font font, Image backdrop, int fbW, int fbH) {

        canvas.save();
        SkiaRenderer.clipSquircle(canvas, 0f, yTop, width, totalH, RADIUS, ClipMode.INTERSECT);
        if (backdrop != null && fbW > 0 && fbH > 0) {
            BlurUtil.drawCapturedBackbuffer(canvas, backdrop, fbW, fbH, BLUR_R, 1f);
        }
        SkiaRenderer.drawSquircle(canvas, 0f, yTop, width, totalH, RADIUS, NitroTheme.BG_COLOR);
        canvas.restore();


        if (shadowValue.getValue()) {
            SkiaRenderer.drawSquircle(canvas, 0f, yTop, width, totalH, RADIUS, NitroTheme.SHADOW_COLOR,
                    paint -> paint.setImageFilter(ImageFilter.makeDropShadowOnly(0, 0, 7, 7, NitroTheme.SHADOW_COLOR)));
        }

        float capH = font.getMetrics().getCapHeight();


        String display = displayName();
        float displayNameWidth = measureText(display, font);
        drawColoredString(canvas, display, 0f + width / 2f - displayNameWidth / 2f,
                yTop + 5f + capH, font, WHITE);


        for (int index = 0; index < rows.size(); index++) {
            Row row = rows.get(index);
            float entryY = yTop + totalH - (rows.size() - index) * 9f;
            drawColoredString(canvas, row.name(), 5f, entryY - 5f + capH, font, WHITE);

            if (redNums.getValue()) {
                drawColoredString(canvas, row.score(),
                        width - row.scoreWidth() - 5f, entryY - 5f + capH, font, WHITE);
            }
        }
    }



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
