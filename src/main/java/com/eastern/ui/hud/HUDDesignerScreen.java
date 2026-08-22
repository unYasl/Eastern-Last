package com.eastern.ui.hud;

import com.eastern.module.impl.hud.HUDModule;
import com.eastern.module.Module;
import com.eastern.util.IMinecraft;
import com.eastern.util.animation.anime.Animation;
import com.eastern.util.animation.anime.Easings;
import com.eastern.util.ColorUtils;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.skia.BlurUtil;
import com.eastern.util.skia.SkiaRenderer;
import com.eastern.ui.oneconfig.OneConfigIcon;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Image;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.PaintMode;
import io.github.humbleui.skija.Surface;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public class HUDDesignerScreen extends Screen implements IMinecraft {
    private static final float SNAP_THRESHOLD = 8f;

    private final Animation openAnimation = new Animation(Easings.CUBIC_OUT, 320);
    private boolean closing = false;

    private final List<HUDSlot> slots = new ArrayList<>();
    private HUDSlot dragging = null;
    private float dragOffsetX, dragOffsetY;

    /** 右键/点 cog 打开的模块设置面板（OneConfig 风格，HUD 专属设置入口） */
    private HUDSettingsPanel settingsPanel;

    private final Paint strokePaint = new Paint();
    private final Paint fillPaint = new Paint();

    public HUDDesignerScreen() {
        super(Text.of("HUD Designer"));
        strokePaint.setAntiAlias(true);
        strokePaint.setMode(PaintMode.STROKE);
        strokePaint.setStrokeWidth(1.5f);
        fillPaint.setAntiAlias(true);
    }

    @Override
    protected void init() {
        openAnimation.setValue(0f);
        openAnimation.animate(1f);

        slots.clear();
        settingsPanel = null;
        for (Module module : instance.getModuleManager().getModuleMap().values()) {
            if (module instanceof HUDModule hudModule && hudModule.isEnabled()) {
                slots.add(new HUDSlot(hudModule));
            }
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        if (closing && !openAnimation.isRunning() && openAnimation.getValue() <= 0.01f) {
            instance.getConfigManager().saveAll();
            // 按当前 GUI 风格返回对应的 ClickGUI
            com.eastern.module.impl.render.ClickGui clickGui =
                    (com.eastern.module.impl.render.ClickGui) instance.getModuleManager().getModule(com.eastern.module.impl.render.ClickGui.class);
            mc.setScreen(clickGui != null && clickGui.isOneConfigStyle()
                    ? new com.eastern.ui.oneconfig.OneConfigStyleGuiScreen()
                    : new com.eastern.ui.clickgui.ClickGuiScreen());
        }
    }

    public void renderSkia(Canvas canvas) {
        float progress = openAnimation.getValue();
        if (progress <= 0.001f && closing) return;

        float scale = (float) mc.getWindow().getScaleFactor();
        float sw = (float) mc.getWindow().getScaledWidth();
        float sh = (float) mc.getWindow().getScaledHeight();

        double rawMouseX = mc.mouse.getX() / scale;
        double rawMouseY = mc.mouse.getY() / scale;

        canvas.resetMatrix();
        canvas.scale(scale, scale);

        float easedProgress = easeOutCubic(progress);

        try (Paint overlayPaint = new Paint()) {
            overlayPaint.setColor(ColorUtils.applyAlpha(0xFF000000, 0.45f * easedProgress));
            canvas.drawRect(Rect.makeXYWH(0, 0, sw, sh), overlayPaint);
        }

        canvas.save();
        float scaleAnim = 0.94f + 0.06f * easedProgress;
        canvas.translate(sw / 2f, sh / 2f);
        canvas.scale(scaleAnim, scaleAnim);
        canvas.translate(-sw / 2f, -sh / 2f);

        renderHeader(canvas, sw, sh, easedProgress);
        renderHUDSlots(canvas, sw, sh, rawMouseX, rawMouseY, easedProgress);

        // 模块设置面板（右键/cog 打开）：拖拽中的滑条/取色每帧追踪鼠标
        if (settingsPanel != null) {
            if (settingsPanel.isFullyClosed()) {
                settingsPanel = null;
            } else {
                Surface surface = SkiaRenderer.getSurface();
                Image backdrop = surface != null
                        ? BlurUtil.captureBackbuffer(surface.getWidth(), surface.getHeight()) : null;
                settingsPanel.mouseDragged(rawMouseX, rawMouseY);
                settingsPanel.render(canvas, sw, sh, rawMouseX, rawMouseY, backdrop,
                        surface != null ? surface.getWidth() : 0, surface != null ? surface.getHeight() : 0);
                if (backdrop != null) backdrop.close();
            }
        }

        canvas.restore();
    }

    private void renderHeader(Canvas canvas, float sw, float sh, float alpha) {
        var titleFont = SkiaFontManager.getMedium(14f);
        if (titleFont != null) {
            int titleColor = ColorUtils.applyAlpha(0xFFFFFFFF, alpha);
            SkiaRenderer.drawString(canvas, "HUD Designer", 20f, 28f, titleFont, titleColor);
        }

        float subAlpha = alpha * 0.45f;
        var subFont = SkiaFontManager.getRegular(10f);
        if (subFont != null) {
            SkiaRenderer.drawString(canvas, "Drag to reposition  |  Scroll to scale  |  Right-click to configure  |  Esc to exit", 20f, 44f, subFont,
                    ColorUtils.applyAlpha(0xFFFFFFFF, subAlpha));
        }
    }

    private void renderHUDSlots(Canvas canvas, float sw, float sh, double mx, double my, float alpha) {
        List<SnapLine> snapLines = new ArrayList<>();

        for (HUDSlot slot : slots) {
            float x = slot.hudModule.getDesignerLeft(sw);
            float y = slot.hudModule.getDesignerTop(sh);
            float w = slot.hudModule.getHudWidth();
            float h = slot.hudModule.getHudHeight();

            boolean hovered = dragging == null
                    && mx >= x && mx <= x + w && my >= y && my <= y + h;
            slot.hoverAnim.animate(hovered ? 1f : 0f);

            if (dragging == slot) {
                float newX = (float) mx - dragOffsetX;
                float newY = (float) my - dragOffsetY;
                newX = Math.max(0, Math.min(newX, sw - w));
                newY = Math.max(0, Math.min(newY, sh - h));

                float[] snapped = snap(newX, newY, w, h, sw, sh, slot, snapLines);
                newX = snapped[0];
                newY = snapped[1];

                slot.hudModule.setPositionInScreen(newX, newY + h, sw, sh);
                x = newX;
                y = newY;

                // 设置面板跟随所属框移动
                if (settingsPanel != null && settingsPanel.module == slot.hudModule) {
                    settingsPanel.layout(x, y, w, sw, sh);
                }

                drawSnapLines(canvas, snapLines, sw, sh, alpha);
            }

            float hoverProg = slot.hoverAnim.getValue();
            int fillColor = ColorUtils.applyAlpha(0x18FFFFFF, alpha * (0.4f + hoverProg * 0.3f));
            fillPaint.setColor(fillColor);
            canvas.drawRRect(RRect.makeXYWH(x, y, w, h, 6f), fillPaint);

            if (hoverProg > 0.001f || dragging == slot) {
                float strokeAlpha = dragging == slot ? 0.9f : hoverProg * 0.75f;
                strokePaint.setColor(ColorUtils.applyAlpha(0xFFFFFFFF, alpha * strokeAlpha));
                canvas.drawRRect(RRect.makeXYWH(x, y, w, h, 6f), strokePaint);
            }

            boolean hasPreview = slot.hudModule.renderDesignerPreview(canvas, x, y, w, h, alpha);

            if (!hasPreview) {
                var labelFont = SkiaFontManager.getMedium(10f);
                if (labelFont != null) {
                    float capH = labelFont.getMetrics().getCapHeight();
                    String label = slot.hudModule.getName();
                    float labelX = x + w / 2f - labelFont.measureTextWidth(label) / 2f;
                    float labelY = y + h / 2f + capH / 2f;
                    int labelColor = ColorUtils.applyAlpha(0xFFFFFFFF, alpha * (0.5f + hoverProg * 0.35f));
                    SkiaRenderer.drawString(canvas, label, labelX, labelY, labelFont, labelColor);
                }
            }

            var scaleFont = SkiaFontManager.getRegular(8.5f);
            if (scaleFont != null) {
                String scaleText = String.format("%.0f%%", slot.hudModule.getScale() * 100f);
                float capH = scaleFont.getMetrics().getCapHeight();
                int scaleColor = ColorUtils.applyAlpha(0xFFAAAAAA, alpha * (0.4f + hoverProg * 0.4f));
                SkiaRenderer.drawString(canvas, scaleText, x + 5f, y + h - 5f + capH / 2f, scaleFont, scaleColor);
            }

            if (dragging == slot) {
                drawCrosshair(canvas, x + w / 2f, y + h / 2f, alpha);
            }

            // cog：hover 框时右上角浮现设置入口（oc1/cog，与面板打开状态联动高亮）
            float cogAlpha = Math.max(hoverProg, settingsPanel != null && settingsPanel.module == slot.hudModule ? 1f : 0f);
            if (cogAlpha > 0.02f) {
                float cogX = x + w - 26f, cogY = y + 5f;
                boolean cogHover = dragging == null && mx >= cogX && mx <= cogX + 20f && my >= cogY && my <= cogY + 20f;
                if (cogHover) {
                    SkiaRenderer.drawRRect(canvas, cogX - 3f, cogY - 3f, 26f, 26f, 8f,
                            ColorUtils.applyAlpha(0xFF2A2C30, alpha * cogAlpha));
                }
                OneConfigIcon.draw(canvas, OneConfigIcon.COG, cogX, cogY, 20f, 20f,
                        ColorUtils.applyAlpha(0xFFFFFFFF, alpha * (0.45f + 0.55f * cogAlpha) * (cogHover ? 1f : 0.9f)));
            }
        }
    }

    private float[] snap(float x, float y, float w, float h,
                         float sw, float sh, HUDSlot self, List<SnapLine> outLines) {
        List<Float> xTargets = new ArrayList<>();
        List<Float> yTargets = new ArrayList<>();

        xTargets.add(0f);
        xTargets.add(sw / 2f - w / 2f);
        xTargets.add(sw - w);
        yTargets.add(0f);
        yTargets.add(sh / 2f - h / 2f);
        yTargets.add(sh - h);

        for (HUDSlot other : slots) {
            if (other == self) continue;
            float ox = other.hudModule.getDesignerLeft(sw);
            float oy = other.hudModule.getDesignerTop(sh);
            float ow = other.hudModule.getHudWidth();
            float oh = other.hudModule.getHudHeight();
            xTargets.add(ox);
            xTargets.add(ox + ow / 2f - w / 2f);
            xTargets.add(ox + ow - w);
            yTargets.add(oy);
            yTargets.add(oy + oh / 2f - h / 2f);
            yTargets.add(oy + oh - h);
        }

        float snappedX = x;
        float snappedY = y;
        float bestDX = SNAP_THRESHOLD;
        float bestDY = SNAP_THRESHOLD;

        for (float tx : xTargets) {
            float d = Math.abs(x - tx);
            if (d < bestDX) { bestDX = d; snappedX = tx; }
        }
        for (float ty : yTargets) {
            float d = Math.abs(y - ty);
            if (d < bestDY) { bestDY = d; snappedY = ty; }
        }

        if (bestDX < SNAP_THRESHOLD) outLines.add(new SnapLine(true, snappedX + w / 2f));
        if (bestDY < SNAP_THRESHOLD) outLines.add(new SnapLine(false, snappedY + h / 2f));

        return new float[]{snappedX, snappedY};
    }

    private void drawSnapLines(Canvas canvas, List<SnapLine> lines, float sw, float sh, float alpha) {
        try (Paint linePaint = new Paint()) {
            linePaint.setAntiAlias(true);
            linePaint.setMode(PaintMode.STROKE);
            linePaint.setStrokeWidth(1f);
            linePaint.setColor(ColorUtils.applyAlpha(0xFFBB86FC, alpha * 0.7f));
            for (SnapLine line : lines) {
                if (line.vertical) {
                    canvas.drawLine(line.pos, 0, line.pos, sh, linePaint);
                } else {
                    canvas.drawLine(0, line.pos, sw, line.pos, linePaint);
                }
            }
        }
    }

    private void drawCrosshair(Canvas canvas, float cx, float cy, float alpha) {
        float arm = 8f;
        try (Paint crossPaint = new Paint()) {
            crossPaint.setAntiAlias(true);
            crossPaint.setMode(PaintMode.STROKE);
            crossPaint.setStrokeWidth(1f);
            crossPaint.setColor(ColorUtils.applyAlpha(0xFFFFFFFF, alpha * 0.8f));
            canvas.drawLine(cx - arm, cy, cx + arm, cy, crossPaint);
            canvas.drawLine(cx, cy - arm, cx, cy + arm, crossPaint);
        }
    }

    @Override
    public boolean mouseClicked(Click click, boolean bl) {
        double mx = click.x();
        double my = click.y();
        float sw = (float) mc.getWindow().getScaledWidth();
        float sh = (float) mc.getWindow().getScaledHeight();

        // 1. 设置面板优先消费（开关/滑条/下拉/取色/close）
        if (settingsPanel != null && settingsPanel.mouseClicked(mx, my, click.button())) {
            return true;
        }

        if (click.button() == 0) {
            // 2. cog：打开对应模块设置面板
            for (HUDSlot slot : slots) {
                float x = slot.hudModule.getDesignerLeft(sw);
                float y = slot.hudModule.getDesignerTop(sh);
                float w = slot.hudModule.getHudWidth();
                float h = slot.hudModule.getHudHeight();
                if (settingsPanel == null || settingsPanel.module != slot.hudModule) {
                    float cogX = x + w - 26f, cogY = y + 5f;
                    if (mx >= cogX - 3f && mx <= cogX + 23f && my >= cogY - 3f && my <= cogY + 23f) {
                        openSettingsPanel(slot, x, y, w, sw, sh);
                        return true;
                    }
                }
            }

            // 3. 框拖拽
            for (HUDSlot slot : slots) {
                float x = slot.hudModule.getDesignerLeft(sw);
                float y = slot.hudModule.getDesignerTop(sh);
                float w = slot.hudModule.getHudWidth();
                float h = slot.hudModule.getHudHeight();
                if (mx >= x && mx <= x + w && my >= y && my <= y + h) {
                    dragging = slot;
                    dragOffsetX = (float) mx - x;
                    dragOffsetY = (float) my - y;
                    return true;
                }
            }
        } else if (click.button() == 1) {
            // 右键框：打开对应模块设置面板
            for (HUDSlot slot : slots) {
                float x = slot.hudModule.getDesignerLeft(sw);
                float y = slot.hudModule.getDesignerTop(sh);
                float w = slot.hudModule.getHudWidth();
                float h = slot.hudModule.getHudHeight();
                if (mx >= x && mx <= x + w && my >= y && my <= y + h) {
                    if (settingsPanel != null && settingsPanel.module == slot.hudModule) {
                        settingsPanel.close();
                    } else {
                        openSettingsPanel(slot, x, y, w, sw, sh);
                    }
                    return true;
                }
            }
        }

        return super.mouseClicked(click, bl);
    }

    /** 打开/切换设置面板（右键或 cog 入口；面板出现在框旁） */
    private void openSettingsPanel(HUDSlot slot, float x, float y, float w, float sw, float sh) {
        if (settingsPanel != null) settingsPanel.close();
        settingsPanel = new HUDSettingsPanel(slot.hudModule);
        settingsPanel.layout(x, y, w, sw, sh);
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (settingsPanel != null) settingsPanel.mouseReleased();
        if (click.button() == 0 && dragging != null) {
            dragging = null;
            instance.getConfigManager().saveAll();
            return true;
        }
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        // 设置面板 hover 时滚轮归面板（滚动设置列表）
        if (settingsPanel != null && settingsPanel.mouseScrolled(mouseX, mouseY, verticalAmount)) {
            return true;
        }

        float sw = (float) mc.getWindow().getScaledWidth();
        float sh = (float) mc.getWindow().getScaledHeight();

        for (HUDSlot slot : slots) {
            float x = slot.hudModule.getDesignerLeft(sw);
            float y = slot.hudModule.getDesignerTop(sh);
            float w = slot.hudModule.getHudWidth();
            float h = slot.hudModule.getHudHeight();
            if (mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h) {
                float delta = (float) verticalAmount * 0.1f;
                float newScale = slot.hudModule.getScale() + delta;
                float cx = x + w / 2f;
                float cy = y + h / 2f;
                slot.hudModule.setScale(newScale);
                float nw = slot.hudModule.getHudWidth();
                float nh = slot.hudModule.getHudHeight();
                float newLeft = cx - nw / 2f;
                float newBottom = cy + nh / 2f;
                newLeft = Math.max(0, Math.min(newLeft, sw - nw));
                newBottom = Math.min(sh, Math.max(nh, newBottom));
                slot.hudModule.setPositionInScreen(newLeft, newBottom, sw, sh);
                instance.getConfigManager().saveAll();
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
            // 设置面板开着先关面板，再退出 EditHUD
            if (settingsPanel != null) {
                settingsPanel.close();
                return true;
            }
            close();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public void close() {
        if (!closing) {
            closing = true;
            openAnimation.animate(0f);
        }
    }

    @Override
    public boolean shouldPause() { return false; }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {}

    private static float easeOutCubic(float t) {
        return 1f - (float) Math.pow(1f - t, 3f);
    }

    private record SnapLine(boolean vertical, float pos) {}

    private static class HUDSlot {
        final HUDModule hudModule;
        final Animation hoverAnim = new Animation(Easings.CUBIC_OUT, 180);

        HUDSlot(HUDModule hudModule) {
            this.hudModule = hudModule;
        }
    }
}