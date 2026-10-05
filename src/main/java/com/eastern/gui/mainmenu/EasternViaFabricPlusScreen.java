package com.eastern.gui.mainmenu;

import com.eastern.Eastern;
import com.eastern.ui.staraingui.StarainIcon;
import com.eastern.util.ColorUtils;
import com.eastern.util.MathUtil;
import com.eastern.util.skia.SkiaRenderer;
import com.viaversion.viafabricplus.ViaFabricPlus;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.PaintMode;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.eastern.util.UiMathUtil.easeOutCubic;

public class EasternViaFabricPlusScreen extends Screen {

    private final MenuBackground background = MenuBackground.shared();

    private final List<ProtocolVersion> versions = new ArrayList<>();
    private final Map<Integer, Float> rowHover = new HashMap<>();

    private ProtocolVersion current;
    private boolean viaAvailable = true;

    private float scroll = 0f, scrollTarget = 0f;
    private float enterAnim = 0f;
    private long openTime;
    private long lastFrameTime;

    private float backBtnHover;
    private Rect backRect;

    private final List<Hit> hits = new ArrayList<>();

    private record Hit(Rect rect, int id, int index) {
    }

    private static final int HIT_BACK = 1, HIT_ROW = 2;

    public EasternViaFabricPlusScreen() {
        super(Text.of("ViaFabricPlus"));
    }

    @Override
    protected void init() {
        background.init();
        openTime = System.currentTimeMillis();
        lastFrameTime = openTime;
        refreshVersions();
    }

    private void refreshVersions() {
        versions.clear();
        try {
            List<ProtocolVersion> all = ProtocolVersion.getProtocols();
            if (all != null) {
                List<ProtocolVersion> reversed = new ArrayList<>(all);
                Collections.reverse(reversed);
                versions.addAll(reversed);
            }
            current = ViaFabricPlus.getImpl().getTargetVersion();
            viaAvailable = true;
        } catch (Throwable t) {
            viaAvailable = false;
            Eastern.logger.warn("[ViaFabricPlusScreen] ViaFabricPlus API unavailable: {}", t.toString());
        }
    }

    private void select(ProtocolVersion version) {
        if (version == null) return;
        try {
            ViaFabricPlus.getImpl().setTargetVersion(version);
            current = version;
        } catch (Throwable t) {
            Eastern.logger.warn("[ViaFabricPlusScreen] failed to set target version: {}", t.toString());
        }
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
    }

    public void renderSkia(Canvas canvas) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getWindow() == null) return;
        float w = client.getWindow().getFramebufferWidth();
        float h = client.getWindow().getFramebufferHeight();
        double mx = client.mouse.getX();
        double my = client.mouse.getY();
        long now = System.currentTimeMillis();
        float dt = Math.min((now - lastFrameTime) / 1000f, 0.1f);
        lastFrameTime = now;
        float anim = Math.min(1f, (now - openTime) / 260f);
        float ease = easeOutCubic(anim);
        enterAnim = anim;
        background.draw(canvas, w, h, mx, my, ease);
        float ui = Math.max(0.65f, Math.min(1.8f, h / 1080f));
        float pw = Math.min(680f * ui, w - 64f * ui);
        float ph = Math.min(560f * ui, h - 64f * ui);
        float px = (w - pw) / 2f;
        float py = (h - ph) / 2f;
        hits.clear();
        float panelScale = 1f + 0.05f * (1f - ease);
        canvas.save();
        canvas.translate(w / 2f, h / 2f);
        canvas.scale(panelScale, panelScale);
        canvas.translate(-w / 2f, -h / 2f);
        MenuUi.drawPanel(canvas, background, px, py, pw, ph, 16f);
        float pad = 18f * ui;
        float headerH = 56f * ui;
        float iconBtnSize = 36f * ui;
        backRect = Rect.makeXYWH(px + pad, py + (headerH - iconBtnSize) / 2f, iconBtnSize, iconBtnSize);
        backBtnHover = MathUtil.lerp(dt * 12f, backBtnHover, MenuUi.hit(backRect, mx, my) ? 1f : 0f);
        MenuUi.drawIconButton(canvas, background, backRect.getLeft(), backRect.getTop(), iconBtnSize, backBtnHover, StarainIcon.ARROW_BACK, ease);
        hits.add(new Hit(backRect, HIT_BACK, 0));
        Font titleFont = MenuUi.medium(20f);
        Font subtitleFont = MenuUi.regular(12f);
        if (titleFont != null) {
            float cap = titleFont.getMetrics().getCapHeight();
            SkiaRenderer.drawString(canvas, "ViaFabricPlus", backRect.getRight() + 16f * ui, py + headerH / 2f + cap / 2f - 8f * ui, titleFont, ColorUtils.applyAlpha(MenuUi.TEXT_PRIMARY, ease));
        }
        if (subtitleFont != null) {
            float cap = subtitleFont.getMetrics().getCapHeight();
            String currentName = current != null ? current.getName() : "—";
            String subtitle = viaAvailable ? "Target version: " + currentName : "ViaFabricPlus is not available";
            SkiaRenderer.drawString(canvas, subtitle, backRect.getRight() + 16f * ui, py + headerH / 2f + cap / 2f + 12f * ui, subtitleFont, ColorUtils.applyAlpha(viaAvailable ? MenuUi.TEXT_TERTIARY : MenuUi.DANGER, ease));
        }
        float listTop = py + headerH;
        float listX = px + pad;
        float listW = pw - pad * 2f;
        float listBottom = py + ph - pad;
        canvas.save();
        canvas.clipRect(Rect.makeXYWH(listX, listTop, listW, listBottom - listTop));
        Font nameFont = MenuUi.medium(14f);
        Font numberFont = MenuUi.regular(11f);
        if (nameFont != null && numberFont != null && !versions.isEmpty()) {
            drawList(canvas, listX, listTop, listW, listBottom - listTop, mx, my, ui, ease, dt, nameFont, numberFont);
        } else if (nameFont != null) {
            String msg = viaAvailable ? "No versions available" : "ViaFabricPlus is not available";
            float cap = nameFont.getMetrics().getCapHeight();
            SkiaRenderer.drawString(canvas, msg, listX + listW / 2f - nameFont.measureTextWidth(msg) / 2f, listTop + (listBottom - listTop) / 2f + cap / 2f, nameFont, ColorUtils.applyAlpha(MenuUi.TEXT_TERTIARY, ease));
        }
        canvas.restore();
        canvas.restore();
        scroll = MathUtil.lerp(dt * 14f, scroll, scrollTarget);
    }

    private void drawList(Canvas canvas, float x, float top, float w, float h, double mx, double my, float ui, float alpha, float dt, Font nameFont, Font numberFont) {
        float rowH = 46f * ui;
        float gap = 5f * ui;
        float contentH = versions.size() * rowH + (versions.size() - 1) * gap;
        float maxScroll = Math.max(0f, contentH - h);
        scrollTarget = Math.min(scrollTarget, maxScroll);
        int accent = MenuUi.accent();
        float nameCap = nameFont.getMetrics().getCapHeight();
        float numberCap = numberFont.getMetrics().getCapHeight();
        Font iconFont = com.eastern.ui.staraingui.StarainFonts.getIcon(16f);
        for (int i = 0; i < versions.size(); i++) {
            ProtocolVersion version = versions.get(i);
            float ry = top + i * (rowH + gap) - scroll;
            if (ry > top + h || ry + rowH < top) {
                rowHover.remove(i);
                continue;
            }
            Rect rect = Rect.makeXYWH(x, ry, w, rowH);
            boolean isCurrent = version.equals(current);
            boolean hover = MenuUi.hit(rect, mx, my) && alpha > 0.9f;
            float hp = rowHover.getOrDefault(i, 0f);
            hp = MathUtil.lerp(dt * 15f, hp, hover ? 1f : 0f);
            rowHover.put(i, hp);
            int bg;
            if (isCurrent) {
                bg = ColorUtils.interpolate(ColorUtils.applyAlpha(accent, 0.12f), ColorUtils.applyAlpha(accent, 0.20f), hp);
            } else {
                bg = ColorUtils.interpolate(0x33000000, ColorUtils.applyAlpha(accent, 0.13f), hp);
            }
            SkiaRenderer.drawRRect(canvas, x, ry, w, rowH, 9f, ColorUtils.applyAlpha(bg, alpha));
            float borderP = isCurrent ? 0.55f + 0.15f * hp : hp * 0.5f;
            if (borderP > 0.01f) {
                try (Paint stroke = new Paint()) {
                    stroke.setAntiAlias(true);
                    stroke.setMode(PaintMode.STROKE);
                    stroke.setStrokeWidth(1.2f);
                    stroke.setColor(ColorUtils.applyAlpha(isCurrent ? accent : 0xFFFFFFFF, Math.min(1f, borderP * alpha)));
                    canvas.drawRRect(RRect.makeXYWH(x + 0.6f, ry + 0.6f, w - 1.2f, rowH - 1.2f, 8.4f), stroke);
                }
            }
            String name = version.getName() != null ? version.getName() : "Unknown";
            SkiaRenderer.drawString(canvas, name, x + 14f * ui, ry + rowH / 2f + nameCap / 2f, nameFont, ColorUtils.applyAlpha(isCurrent ? accent : MenuUi.TEXT_PRIMARY, alpha));
            String number = String.valueOf(version.getVersion());
            float numberW = numberFont.measureTextWidth(number);
            float numberRight = x + w - 14f * ui;
            if (isCurrent && iconFont != null) {
                numberRight -= 22f * ui;
                SkiaRenderer.drawCenteredString(canvas, StarainIcon.CHECK, x + w - 22f * ui, ry + rowH / 2f, iconFont, ColorUtils.applyAlpha(accent, alpha));
            }
            SkiaRenderer.drawString(canvas, number, numberRight - numberW, ry + rowH / 2f + numberCap / 2f, numberFont, ColorUtils.applyAlpha(MenuUi.TEXT_TERTIARY, alpha));
            hits.add(new Hit(rect, HIT_ROW, i));
        }
    }

    @Override
    public boolean mouseClicked(Click click, boolean bl) {
        double scale = MinecraftClient.getInstance().getWindow().getScaleFactor();
        double mx = click.x() * scale, my = click.y() * scale;
        if (click.button() == 0) {
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit hit = hits.get(i);
                if (!MenuUi.hit(hit.rect(), mx, my)) continue;
                switch (hit.id()) {
                    case HIT_BACK -> {
                        backToMultiplayer();
                        return true;
                    }
                    case HIT_ROW -> {
                        select(versions.get(hit.index()));
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(click, bl);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        MinecraftClient client = MinecraftClient.getInstance();
        float ui = 1f;
        if (client != null && client.getWindow() != null) {
            ui = Math.max(0.65f, Math.min(1.8f, client.getWindow().getFramebufferHeight() / 1080f));
        }
        float rowH = 46f * ui + 5f * ui;
        scrollTarget = Math.max(0f, scrollTarget - (float) verticalAmount * rowH * 2f);
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    private void backToMultiplayer() {
        MinecraftClient.getInstance().setScreen(new EasternMultiplayerScreen());
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
            backToMultiplayer();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}