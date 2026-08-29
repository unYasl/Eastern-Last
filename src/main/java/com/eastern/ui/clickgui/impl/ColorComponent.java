package com.eastern.ui.clickgui.impl;

import java.awt.Color;
import com.eastern.module.value.impl.ColorValue;
import com.eastern.ui.clickgui.SettingComponent;
import com.eastern.util.ColorUtils;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.*;
import io.github.humbleui.types.Rect;

public class ColorComponent extends SettingComponent<ColorValue> {
    private boolean draggingSB;
    private boolean draggingHue;

    private final float[] hsv;

    public ColorComponent(ColorValue setting) {
        super(setting);
        this.height = 82f;
        this.hsv = ColorUtils.getHSB(setting.getValue().getRGB());
    }

    @Override
    public void render(Canvas canvas, float x, float y, float w, float h, double mouseX, double mouseY, float parentProgress) {
        this.x = x;
        this.y = y;
        this.width = w;
        this.height = h;

        Font font = SkiaFontManager.getRegular(8.5f);
        if (font != null) {
            int textColor = SkiaRenderer.multiplyAlpha(0xFFCCCCCC, parentProgress);
            SkiaRenderer.drawString(canvas, setting.getName(), x + 6, y + 10f, font, textColor);
        }

        float paletteX = x + 6;
        float paletteY = y + 15;
        float paletteW = w - 12;
        float paletteH = 50;
        float hueY = paletteY + paletteH + 6;
        float hueW = w - 12;
        float hueH = 4;

        if (draggingSB) {
            hsv[1] = (float) Math.min(1.0, Math.max(0.0, (mouseX - paletteX) / paletteW));
            hsv[2] = (float) Math.min(1.0, Math.max(0.0, 1.0 - (mouseY - paletteY) / paletteH));
            updateColor();
        }

        if (draggingHue) {
            hsv[0] = (float) Math.min(1.0, Math.max(0.0, (mouseX - paletteX) / hueW));
            updateColor();
        }

        int baseHueColor = ColorUtils.fromHSB(hsv[0], 1f, 1f);

        try (Paint p = new Paint()) {
            int[] colorsH = {0xFFFFFFFF, baseHueColor};
            try (Shader sH = Shader.makeLinearGradient(paletteX, paletteY, paletteX + paletteW, paletteY, colorsH)) {
                p.setShader(sH);
                p.setAlphaf(parentProgress);
                canvas.drawRect(Rect.makeXYWH(paletteX, paletteY, paletteW, paletteH), p);
            }

            int[] colorsV = {0x00000000, 0xFF000000};
            try (Shader sV = Shader.makeLinearGradient(paletteX, paletteY, paletteX, paletteY + paletteH, colorsV)) {
                p.setShader(sV);
                p.setAlphaf(parentProgress);
                canvas.drawRect(Rect.makeXYWH(paletteX, paletteY, paletteW, paletteH), p);
            }

            p.setShader(null);
            p.setColor(0xFF222222);
            p.setStrokeWidth(1f);
            p.setMode(PaintMode.STROKE);
            canvas.drawRect(Rect.makeXYWH(paletteX - 0.5f, paletteY - 0.5f, paletteW + 1f, paletteH + 1f), p);
        }

        float dotX = paletteX + hsv[1] * paletteW;
        float dotY = paletteY + (1f - hsv[2]) * paletteH;

        SkiaRenderer.drawCircle(canvas, dotX, dotY, 3.5f, SkiaRenderer.multiplyAlpha(0xFF000000, parentProgress));
        SkiaRenderer.drawCircle(canvas, dotX, dotY, 2f, SkiaRenderer.multiplyAlpha(0xFFFFFFFF, parentProgress));

        try (Paint huePaint = new Paint()) {
            int[] hueColors = new int[7];
            for (int i = 0; i < 7; i++) hueColors[i] = ColorUtils.fromHSB(i / 6f, 1f, 1f);

            try (Shader hueShader = Shader.makeLinearGradient(paletteX, hueY, paletteX + hueW, hueY, hueColors)) {
                huePaint.setShader(hueShader);
                huePaint.setAlphaf(parentProgress);
                canvas.drawRect(Rect.makeXYWH(paletteX, hueY, hueW, hueH), huePaint);
            }
        }

        float hueIndicatorX = paletteX + hsv[0] * hueW;
        SkiaRenderer.drawRect(canvas, hueIndicatorX - 1.5f, hueY - 1, 3, hueH + 2, SkiaRenderer.multiplyAlpha(0xFF000000, parentProgress));
        SkiaRenderer.drawRect(canvas, hueIndicatorX - 0.5f, hueY - 1, 1, hueH + 2, SkiaRenderer.multiplyAlpha(0xFFFFFFFF, parentProgress));
    }

    private void updateColor() {
        setting.setValue(new Color(ColorUtils.fromHSB(hsv[0], hsv[1], hsv[2])));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return false;

        float paletteX = x + 6;
        float paletteY = y + 15;
        float paletteW = width - 12;
        float paletteH = 50;

        if (mouseX >= paletteX && mouseX <= paletteX + paletteW && mouseY >= paletteY && mouseY <= paletteY + paletteH) {
            draggingSB = true;
            return true;
        }

        float hueY = paletteY + paletteH + 6;
        if (mouseX >= paletteX && mouseX <= paletteX + width - 12 && mouseY >= hueY && mouseY <= hueY + 10) {
            draggingHue = true;
            return true;
        }

        return false;
    }

    @Override
    public void mouseReleased(double mouseX, double mouseY, int button) {
        draggingSB = false;
        draggingHue = false;
    }
}