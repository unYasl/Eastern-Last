package com.eastern.ui.hud;

import com.eastern.Eastern;
import com.eastern.module.impl.hud.HUDModule;
import com.eastern.module.Module;
import com.eastern.util.ColorUtils;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.PaintMode;
import io.github.humbleui.types.RRect;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;


public final class HudEditOverlay {

    private static final HudEditOverlay INSTANCE = new HudEditOverlay();


    private static final float ANIM_DURATION = 0.2f;
    private static final float SNAP_THRESHOLD = 10f;
    private static final float WEAK_SNAP_THRESHOLD = 4f;
    private static final float ELEMENT_SNAP_PROXIMITY = 48f;
    private static final float HIT_PAD = 4f;
    private static final float SCALE_STEP = 0.05f;


    private boolean active = false;
    private boolean closing = false;
    private long animStartTime = 0;
    private long animCloseTime = 0;
    private long lastFrameMs = 0;


    private HUDModule dragging = null;
    private float dragOffsetX, dragOffsetY;
    private boolean wasMouseDown = false;
    private boolean configDirty = false;


    private float snapXLine = -1f;
    private float snapYLine = -1f;
    private float snapXAlpha = 0f;
    private float snapYAlpha = 0f;


    private final List<EditItem> items = new ArrayList<>();
    private final Map<HUDModule, Float> hoverAlphas = new LinkedHashMap<>();

    private HudEditOverlay() {}

    public static HudEditOverlay getInstance() { return INSTANCE; }

    public boolean isActive() { return active; }

    public void startOpen() {
        if (active && !closing) return;
        animStartTime = System.currentTimeMillis();
        closing = false;
        active = true;
        lastFrameMs = 0;
    }

    public void startClose() {
        if (!active) return;
        animCloseTime = System.currentTimeMillis();
        closing = true;

        if (dragging != null) {
            dragging = null;
            if (configDirty) {
                saveConfig();
                configDirty = false;
            }
        }
    }


    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        if (!active || Math.abs(amount) <= 0.001) return false;

        MinecraftClient mc = MinecraftClient.getInstance();
        float sw = mc.getWindow().getScaledWidth();
        float sh = mc.getWindow().getScaledHeight();
        float mx = (float) mouseX;
        float my = (float) mouseY;
        float delta = amount > 0 ? SCALE_STEP : -SCALE_STEP;

        for (EditItem item : items) {
            if (contains(item, mx, my, HIT_PAD)) {
                HUDModule mod = item.module;

                float cx = item.x + item.w * 0.5f;
                float cy = item.y + item.h * 0.5f;
                mod.setScale(mod.getScale() + delta);
                float nw = mod.getHudWidth();
                float nh = mod.getHudHeight();
                float newLeft = Math.max(0, Math.min(cx - nw * 0.5f, sw - nw));
                float newBottom = Math.min(sh, Math.max(nh, cy + nh * 0.5f));
                mod.setPositionInScreen(newLeft, newBottom, sw, sh);
                saveConfig();
                return true;
            }
        }
        return false;
    }


    public void render(Canvas canvas) {
        if (!active) return;

        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.getWindow() == null) return;

        float sw = mc.getWindow().getScaledWidth();
        float sh = mc.getWindow().getScaledHeight();
        float guiScale = mc.getWindow().getScaleFactor();
        long windowHandle = mc.getWindow().getHandle();

        long now = System.currentTimeMillis();
        float dt = lastFrameMs == 0 ? 0.016f : Math.min((now - lastFrameMs) / 1000f, 0.05f);
        lastFrameMs = now;


        float progress;
        if (closing) {
            progress = 1f - Math.min(1f, (now - animCloseTime) / (ANIM_DURATION * 1000f));
            if (progress <= 0f) {
                active = false;
                return;
            }
        } else {
            progress = Math.min(1f, (now - animStartTime) / (ANIM_DURATION * 1000f));
        }


        double[] rawX = new double[1];
        double[] rawY = new double[1];
        GLFW.glfwGetCursorPos(windowHandle, rawX, rawY);
        float mx = (float) (rawX[0] / guiScale);
        float my = (float) (rawY[0] / guiScale);
        boolean mouseDown = GLFW.glfwGetMouseButton(windowHandle, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        boolean weakSnap = GLFW.glfwGetKey(windowHandle, GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(windowHandle, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS;


        buildItems(sw, sh);


        updateDrag(mx, my, mouseDown, weakSnap, sw, sh);
        updateHover(mx, my, dt);


        snapXAlpha += (((snapXLine >= 0f && dragging != null) ? 1f : 0f) - snapXAlpha) * Math.min(1f, dt * 18f);
        snapYAlpha += (((snapYLine >= 0f && dragging != null) ? 1f : 0f) - snapYAlpha) * Math.min(1f, dt * 18f);


        canvas.save();
        canvas.scale(guiScale, guiScale);
        drawOverlay(canvas, sw, sh, progress);
        canvas.restore();
    }



    private void buildItems(float sw, float sh) {
        items.clear();
        Set<HUDModule> seen = new HashSet<>();
        for (Module module : Eastern.instance.getModuleManager().getModuleMap().values()) {
            if (module instanceof HUDModule hud && hud.isEnabled()) {
                seen.add(hud);
                float x = hud.getDesignerLeft(sw);
                float y = hud.getDesignerTop(sh);
                float w = hud.getHudWidth();
                float h = hud.getHudHeight();
                if (w <= 0 || h <= 0) continue;
                float hover = hoverAlphas.getOrDefault(hud, 0f);
                items.add(new EditItem(hud, x, y, w, h, hover));
            }
        }
        hoverAlphas.keySet().retainAll(seen);
    }

    private void updateDrag(float mx, float my, boolean mouseDown, boolean weakSnap, float sw, float sh) {

        if (mouseDown && !wasMouseDown) {
            dragging = null;
            for (EditItem item : items) {
                if (contains(item, mx, my, HIT_PAD)) {
                    dragging = item.module;
                    dragOffsetX = mx - item.x;
                    dragOffsetY = my - item.y;
                    break;
                }
            }
        }

        if (!mouseDown) {
            if (configDirty) {
                saveConfig();
                configDirty = false;
            }
            dragging = null;
        }
        wasMouseDown = mouseDown;

        if (dragging == null) {
            snapXLine = -1f;
            snapYLine = -1f;
            return;
        }


        EditItem dragged = null;
        for (EditItem item : items) {
            if (item.module == dragging) { dragged = item; break; }
        }
        if (dragged == null) return;

        float newX = mx - dragOffsetX;
        float newY = my - dragOffsetY;


        float[] snapped = snapRect(newX, newY, dragged.w, dragged.h, sw, sh, dragged, weakSnap);
        snapped = clampRect(snapped[0], snapped[1], dragged.w, dragged.h, sw, sh);


        dragged.module.setPositionInScreen(snapped[0], snapped[1] + dragged.h, sw, sh);
        dragged.x = snapped[0];
        dragged.y = snapped[1];
        configDirty = true;
    }

    private void updateHover(float mx, float my, float dt) {
        for (EditItem item : items) {
            boolean hovered = contains(item, mx, my, HIT_PAD) || dragging == item.module;
            item.hoverAlpha += ((hovered ? 1f : 0f) - item.hoverAlpha) * Math.min(1f, dt * 14f);
            hoverAlphas.put(item.module, item.hoverAlpha);
        }
    }


    private float[] snapRect(float x, float y, float w, float h,
                             float sw, float sh, EditItem self, boolean weakSnap) {
        snapXLine = -1f;
        snapYLine = -1f;

        float[] xLines = {0f, sw * 0.25f, sw * 0.5f, sw * 0.75f, sw - w};
        float[] yLines = {0f, sh * 0.25f, sh * 0.5f, sh * 0.75f, sh - h};


        List<Float> elemXLines = new ArrayList<>();
        List<Float> elemYLines = new ArrayList<>();
        for (EditItem other : items) {
            if (other == self) continue;
            if (!isNearForSnap(x, y, w, h, other, true)) continue;
            elemXLines.add(other.x);
            elemXLines.add(other.x + other.w * 0.5f - w * 0.5f);
            elemXLines.add(other.x + other.w - w);
        }
        for (EditItem other : items) {
            if (other == self) continue;
            if (!isNearForSnap(x, y, w, h, other, false)) continue;
            elemYLines.add(other.y);
            elemYLines.add(other.y + other.h * 0.5f - h * 0.5f);
            elemYLines.add(other.y + other.h - h);
        }

        float threshold = weakSnap ? WEAK_SNAP_THRESHOLD : SNAP_THRESHOLD;
        float[] sx = snapAxis(x, w, xLines, elemXLines, threshold);
        float[] sy = snapAxis(y, h, yLines, elemYLines, threshold);
        snapXLine = sx[1];
        snapYLine = sy[1];
        return new float[]{sx[0], sy[0]};
    }

    private float[] snapAxis(float pos, float size, float[] gridLines, List<Float> elemLines, float threshold) {
        float snappedPos = pos;
        float snappedLine = -1f;
        float bestDist = threshold + 1f;
        float[] offsets = {0f, size * 0.5f, size};

        for (float line : gridLines) {
            for (float off : offsets) {
                float d = Math.abs(pos + off - line);
                if (d <= threshold && d < bestDist) {
                    bestDist = d;
                    snappedPos = line - off;
                    snappedLine = line;
                }
            }
        }
        for (float line : elemLines) {
            for (float off : offsets) {
                float d = Math.abs(pos + off - line);
                if (d <= threshold && d < bestDist) {
                    bestDist = d;
                    snappedPos = line - off;
                    snappedLine = line;
                }
            }
        }
        return new float[]{snappedPos, snappedLine};
    }

    private boolean isNearForSnap(float x, float y, float w, float h, EditItem ref, boolean horizontal) {
        if (horizontal) {
            return rangeDistance(y, y + h, ref.y, ref.y + ref.h) <= ELEMENT_SNAP_PROXIMITY;
        }
        return rangeDistance(x, x + w, ref.x, ref.x + ref.w) <= ELEMENT_SNAP_PROXIMITY;
    }

    private float rangeDistance(float a0, float a1, float b0, float b1) {
        if (a1 < b0) return b0 - a1;
        if (b1 < a0) return a0 - b1;
        return 0f;
    }

    private float[] clampRect(float x, float y, float w, float h, float sw, float sh) {
        float cx = Math.max(0, Math.min(x, sw - w));
        float cy = Math.max(0, Math.min(y, sh - h));
        return new float[]{cx, cy};
    }

    private boolean contains(EditItem item, float mx, float my, float pad) {
        return mx >= item.x - pad && mx <= item.x + item.w + pad
                && my >= item.y - pad && my <= item.y + item.h + pad;
    }

    private void saveConfig() {
        try {
            Eastern.instance.getConfigManager().saveAll();
        } catch (Throwable ignored) {}
    }



    private void drawOverlay(Canvas canvas, float sw, float sh, float progress) {

        drawSnapLines(canvas, sw, sh, progress);


        for (EditItem item : items) {
            drawItemSlot(canvas, item, progress);
        }


        if (dragging != null) {
            for (EditItem item : items) {
                if (item.module == dragging) {
                    drawCrosshair(canvas, item.x + item.w * 0.5f, item.y + item.h * 0.5f, progress);
                    break;
                }
            }
        }


        drawHeader(canvas, sw, sh, progress);
    }

    private void drawSnapLines(Canvas canvas, float sw, float sh, float alpha) {
        if (snapXLine >= 0f && snapXAlpha > 0.01f) {
            try (Paint p = new Paint()) {
                p.setColor(ColorUtils.applyAlpha(0xFFBB86FC, alpha * snapXAlpha * 0.7f));
                p.setAntiAlias(true);
                p.setStrokeWidth(1f);
                p.setMode(PaintMode.STROKE);
                canvas.drawLine(snapXLine, 0, snapXLine, sh, p);
            }
        }
        if (snapYLine >= 0f && snapYAlpha > 0.01f) {
            try (Paint p = new Paint()) {
                p.setColor(ColorUtils.applyAlpha(0xFFBB86FC, alpha * snapYAlpha * 0.7f));
                p.setAntiAlias(true);
                p.setStrokeWidth(1f);
                p.setMode(PaintMode.STROKE);
                canvas.drawLine(0, snapYLine, sw, snapYLine, p);
            }
        }
    }

    private void drawItemSlot(Canvas canvas, EditItem item, float alpha) {
        float hoverProg = item.hoverAlpha;
        float x = item.x;
        float y = item.y;
        float w = item.w;
        float h = item.h;


        int fillColor = ColorUtils.applyAlpha(0x18FFFFFF, alpha * (0.4f + hoverProg * 0.3f));
        try (Paint fill = new Paint()) {
            fill.setColor(fillColor);
            fill.setAntiAlias(true);
            canvas.drawRRect(RRect.makeXYWH(x, y, w, h, 6f), fill);
        }


        if (hoverProg > 0.001f || dragging == item.module) {
            float strokeAlpha = dragging == item.module ? 0.9f : hoverProg * 0.75f;
            try (Paint stroke = new Paint()) {
                stroke.setColor(ColorUtils.applyAlpha(0xFFFFFFFF, alpha * strokeAlpha));
                stroke.setAntiAlias(true);
                stroke.setMode(PaintMode.STROKE);
                stroke.setStrokeWidth(1.5f);
                canvas.drawRRect(RRect.makeXYWH(x, y, w, h, 6f), stroke);
            }
        }


        Font labelFont = SkiaFontManager.getMedium(10f);
        if (labelFont != null) {
            float capH = labelFont.getMetrics().getCapHeight();
            String label = item.module.getName();
            float labelX = x + w * 0.5f - labelFont.measureTextWidth(label) * 0.5f;
            float labelY = y + h * 0.5f + capH * 0.5f;
            int labelColor = ColorUtils.applyAlpha(0xFFFFFFFF, alpha * (0.5f + hoverProg * 0.35f));
            SkiaRenderer.drawString(canvas, label, labelX, labelY, labelFont, labelColor);
        }


        Font scaleFont = SkiaFontManager.getRegular(8.5f);
        if (scaleFont != null) {
            String scaleText = String.format("%.0f%%", item.module.getScale() * 100f);
            float capH = scaleFont.getMetrics().getCapHeight();
            int scaleColor = ColorUtils.applyAlpha(0xFFAAAAAA, alpha * (0.4f + hoverProg * 0.4f));
            SkiaRenderer.drawString(canvas, scaleText, x + 5f, y + h - 5f + capH * 0.5f, scaleFont, scaleColor);
        }
    }

    private void drawCrosshair(Canvas canvas, float cx, float cy, float alpha) {
        float arm = 8f;
        try (Paint p = new Paint()) {
            p.setColor(ColorUtils.applyAlpha(0xFFFFFFFF, alpha * 0.8f));
            p.setAntiAlias(true);
            p.setMode(PaintMode.STROKE);
            p.setStrokeWidth(1f);
            canvas.drawLine(cx - arm, cy, cx + arm, cy, p);
            canvas.drawLine(cx, cy - arm, cx, cy + arm, p);
        }
    }

    private void drawHeader(Canvas canvas, float sw, float sh, float alpha) {
        Font titleFont = SkiaFontManager.getMedium(14f);
        if (titleFont != null) {
            int titleColor = ColorUtils.applyAlpha(0xFFFFFFFF, alpha);
            SkiaRenderer.drawString(canvas, "Quick HUD Edit", 20f, 28f, titleFont, titleColor);
        }

        Font subFont = SkiaFontManager.getRegular(10f);
        if (subFont != null) {
            int subColor = ColorUtils.applyAlpha(0xFFFFFFFF, alpha * 0.45f);
            SkiaRenderer.drawString(canvas,
                    "Drag to reposition  |  Scroll to scale  |  Hold Shift for weak snap",
                    20f, 44f, subFont, subColor);
        }
    }



    private static final class EditItem {
        final HUDModule module;
        float x, y, w, h;
        float hoverAlpha;

        EditItem(HUDModule module, float x, float y, float w, float h, float hoverAlpha) {
            this.module = module;
            this.x = x; this.y = y; this.w = w; this.h = h;
            this.hoverAlpha = hoverAlpha;
        }
    }
}
