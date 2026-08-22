package com.eastern.ui.nitrogui;

import com.eastern.module.Module;
import com.eastern.module.value.Value;
import com.eastern.util.animation.anime.Animation;
import com.eastern.util.animation.anime.Easings;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.types.Rect;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

/**
 * Nitro ui/clickgui/dropdown/component/ModuleComponent.java 1:1。
 * <p>
 * - 模块名 ROBOTO 18（白→ACCENT stateAnim 插值，hover 再 darker 0.8）
 * - 箭头 CLICKGUI_ICON 25 "f"（-90° × expandAnim 旋转）
 * - 白色 RECT 涟漪（点击反馈）
 * - expand 280ms LINEAR：设置组件展开（scissor + alpha）
 * - 左键 toggle / 右键 expand（mouseReleased 时 hover 且 clicking 才触发）
 */
public class NitroModuleButton {

    private final Module module;
    private float x, y, width, height, expandHeight;
    private boolean clicking, expand;
    private final Animation stateAnim = new Animation(Easings.LINEAR, 220);
    private final Animation hoverAnim = new Animation(Easings.LINEAR, 220);
    private final NitroRipple rippleOverlay = new NitroRipple();
    public final Animation expandAnim = new Animation(Easings.LINEAR, 280);
    private final List<NitroSettingComponent> valueComponents = new ArrayList<>();

    public NitroModuleButton(Module module) {
        this.module = module;
        stateAnim.setValue(0f);
        hoverAnim.setValue(0f);
        expandAnim.setValue(0f);
        for (Value value : module.getValues()) {
            NitroSettingComponent component = NitroSettingComponent.create(value);
            if (component != null) valueComponents.add(component);
        }
    }

    public float getHeight() {
        return height;
    }

    public float getExpandHeight() {
        return expandHeight;
    }

    public void setX(float x) { this.x = x; }

    public void setY(float y) { this.y = y; }

    public void setWidth(float width) { this.width = width; }

    public void setHeight(float height) { this.height = height; }

    public void drawScreen(Canvas canvas, float mouseX, float mouseY, float partialTicks) {
        Font font18 = NitroGuiUtil.roboto(18);
        Font icon = NitroGuiUtil.clickguiIcon(25);
        if (font18 == null || icon == null) return;
        float padding = 5f;

        this.expandHeight = 0;

        stateAnim.animate(module.isEnabled() ? 1f : 0f);
        hoverAnim.animate(isHovering(x, y, width, height, mouseX, mouseY) ? 1f : 0f);
        expandAnim.animate(expand ? 1f : 0f);

        float output = stateAnim.getValue();
        Color accent = new Color(NitroGuiUtil.accentColor());
        Color fontColor = new Color(NitroSettingComponent.interpolateColorC(Color.WHITE, accent, output));

        float halfH = (float) font18.getMetrics().getHeight() / 2f;
        int c = NitroSettingComponent.interpolateColorC(fontColor,
                NitroSettingComponent.darker(fontColor, 0.8f), hoverAnim.getValue());
        NitroSettingComponent.drawString(canvas, module.getName(), x + 10, y + height / 2f - halfH, font18, c);

        // expand arrow
        if (!module.getValues().isEmpty()) {
            float iconW = SkiaRenderer.getStringWidth("f", icon);
            float iconHalfH = (float) icon.getMetrics().getHeight() / 2f;
            float arrowX = x + width - iconW - padding - 2f;
            float arrowY = y + height / 2f - iconHalfH;
            float centerX = arrowX + iconW / 2f;
            float centerY = arrowY + (float) icon.getMetrics().getHeight() / 2f;

            canvas.save();
            canvas.translate(centerX, centerY);
            canvas.rotate(-90f * expandAnim.getValue());
            canvas.translate(-centerX, -centerY);
            NitroSettingComponent.drawString(canvas, "f", arrowX, arrowY, icon, -1);
            canvas.restore();
        }

        this.rippleOverlay.render(canvas, x, y, width, height, height / 3f,
                mouseX, mouseY, partialTicks, Color.WHITE.getRGB());

        float offsetY = 0f;

        if (expand || expandAnim.isRunning()) {
            float sum = 0f;
            for (NitroSettingComponent component : valueComponents) {
                if (!component.isVisible()) continue;
                sum += component.getHeight() + component.expandHeight + padding;
            }
            this.expandHeight = expandAnim.getValue() * sum;

            canvas.save();
            canvas.clipRect(Rect.makeXYWH(x, y + padding, width, height + expandHeight), true);
            canvas.saveLayer(null, alphaPaint(expandAnim.getValue()));

            for (NitroSettingComponent component : valueComponents) {
                if (!component.isVisible()) continue;
                component.setX(x);
                component.setY(y + getHeight() + padding + offsetY);
                component.setWidth(width);

                component.drawScreen(canvas, mouseX, mouseY, partialTicks);

                offsetY += component.getHeight() + component.expandHeight + padding;
            }

            canvas.restore();
            canvas.restore();
        }
    }

    private static Paint alphaPaint(float alpha) {
        Paint paint = new Paint();
        paint.setAlphaf(alpha);
        return paint;
    }

    private static boolean isHovering(float x, float y, float w, float h, float mouseX, float mouseY) {
        return mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
    }

    public void mouseClicked(float mouseX, float mouseY, int mouseButton) {
        clicking = isHovering(x, y, width, height, mouseX, mouseY);
        if (clicking) {
            this.rippleOverlay.handleMouseClick(mouseX, mouseY, true, mouseButton);
        }
        if (expand) {
            for (NitroSettingComponent component : valueComponents) {
                component.mouseClicked(mouseX, mouseY, mouseButton);
            }
        }
    }

    public void mouseReleased(float mouseX, float mouseY, int state) {
        this.rippleOverlay.handleMouseRelease(0);

        if (clicking && isHovering(x, y, width, height, mouseX, mouseY)) {
            if (state == 0) {
                module.toggle();
            } else if (state == 1 && !module.getValues().isEmpty()) {
                expand = !expand;
            }
            clicking = false;
        }

        if (expand) {
            for (NitroSettingComponent component : valueComponents) {
                component.mouseReleased(mouseX, mouseY, state);
            }
        }
    }

    public void keyTyped(char typedChar, int keyCode) {
        if (expand) {
            for (NitroSettingComponent component : valueComponents) {
                component.keyTyped(typedChar, keyCode);
            }
        }
    }

    public void keyPressed(int keyCode, int scanCode, int modifiers) {
        if (expand) {
            for (NitroSettingComponent component : valueComponents) {
                component.keyPressed(keyCode, scanCode, modifiers);
            }
        }
    }
}
