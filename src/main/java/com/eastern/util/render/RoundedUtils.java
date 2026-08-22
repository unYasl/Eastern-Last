package com.eastern.util.render;

import lombok.experimental.UtilityClass;
import net.minecraft.client.gui.DrawContext;

import java.awt.*;

@UtilityClass
public class RoundedUtils {

    public void drawRound(DrawContext context, float x, float y, float width, float height, float radius, Color color) {
        drawRound(context, x, y, width, height, radius, color.getRGB());
    }

    public void drawRound(DrawContext context, float x, float y, float width, float height, float radius, int color) {
        radius = Math.min(radius, Math.min(width, height) / 2.0f);
        if (radius <= 0.5f) {
            Render2D.drawRect(context, x, y, width, height, color);
            return;
        }

        int a = (color >> 24) & 0xFF;
        int rgb = color & 0xFFFFFF;

        // Main rectangle (full width, no horizontal rounding)
        Render2D.drawRect(context, x, y + radius, width, height - 2 * radius, color);

        // Top and bottom rounded strips
        int rows = (int) radius;
        for (int i = 0; i < rows; i++) {
            float inset = getCornerInset(i, radius);
            drawAARoundedScanline(context, x, y + i, width, inset, a, rgb);
            drawAARoundedScanline(context, x, y + height - 1 - i, width, inset, a, rgb);
        }
    }

    private void drawAARoundedScanline(DrawContext context, float x, float y, float width, float inset, int a, int rgb) {
        if (inset <= 0) {
            Render2D.drawRect(context, x, y, width, 1, (a << 24) | rgb);
            return;
        }

        float leftBound = x + inset;
        float rightBound = x + width - inset;
        int leftPixel = (int) Math.floor(leftBound);
        int rightPixel = (int) Math.floor(rightBound);

        // Left anti-aliased edge
        float leftCoverage = leftPixel + 1 - leftBound;
        if (leftCoverage > 0 && leftPixel < rightPixel) {
            int c = (Math.round(a * leftCoverage) << 24) | rgb;
            Render2D.drawRect(context, leftPixel, y, 1, 1, c);
        }

        // Right anti-aliased edge
        float rightCoverage = rightBound - rightPixel;
        if (rightCoverage > 0 && rightPixel > leftPixel) {
            int c = (Math.round(a * rightCoverage) << 24) | rgb;
            Render2D.drawRect(context, rightPixel, y, 1, 1, c);
        }

        // Main bar
        float mainX = leftPixel + 1;
        float mainW = rightPixel - leftPixel - 1;
        if (mainW > 0) {
            Render2D.drawRect(context, mainX, y, mainW, 1, (a << 24) | rgb);
        }
    }

    private float getCornerInset(int row, float radius) {
        float dy = radius - row;
        return radius - (float) Math.sqrt(radius * radius - dy * dy);
    }

    public void drawRoundOutline(DrawContext context, float x, float y, float width, float height, float radius, float thickness, Color fill, Color outline) {
        drawRound(context, x, y, width, height, radius, fill);
        drawOutline(context, x, y, width, height, radius, thickness, outline);
    }

    public void drawGradientRound(DrawContext context, float x, float y, float width, float height, float radius,
                                  Color topLeft, Color topRight, Color bottomLeft, Color bottomRight) {
        radius = Math.min(radius, Math.min(width, height) / 2.0f);
        if (radius <= 0.5f) {
            Render2D.drawHGradientRect(context, x, y, width, height, topLeft.getRGB(), topRight.getRGB());
            return;
        }

        for (int i = 0; i < height; i++) {
            float rowY = y + i;
            float inset = getInset(i, height, radius);
            float ratio = i / height;
            int leftColor = ColorUtil.interpolate(topLeft.getRGB(), bottomLeft.getRGB(), ratio);
            int rightColor = ColorUtil.interpolate(topRight.getRGB(), bottomRight.getRGB(), ratio);

            drawAAScanline(context, x, rowY, width, inset, leftColor, rightColor);
        }
    }

    private void drawAAScanline(DrawContext context, float x, float y, float width, float inset, int leftColor, int rightColor) {
        if (inset <= 0) {
            Render2D.drawHGradientRect(context, x, y, width, 1, leftColor, rightColor);
            return;
        }

        float leftBound = x + inset;
        float rightBound = x + width - inset;
        int leftPixel = (int) Math.floor(leftBound);
        int rightPixel = (int) Math.floor(rightBound);

        // Left edge
        float leftCoverage = leftPixel + 1 - leftBound;
        if (leftCoverage > 0 && leftPixel < rightPixel) {
            int c = ColorUtil.applyOpacity(leftColor, leftCoverage);
            Render2D.drawRect(context, leftPixel, y, 1, 1, c);
        }

        // Right edge
        float rightCoverage = rightBound - rightPixel;
        if (rightCoverage > 0 && rightPixel > leftPixel) {
            int c = ColorUtil.applyOpacity(rightColor, rightCoverage);
            Render2D.drawRect(context, rightPixel, y, 1, 1, c);
        }

        // Main gradient bar
        float mainX = leftPixel + 1;
        float mainW = rightPixel - leftPixel - 1;
        if (mainW > 0) {
            Render2D.drawHGradientRect(context, mainX, y, mainW, 1, leftColor, rightColor);
        }
    }

    public void drawGradientRoundLR(DrawContext context, float x, float y, float width, float height, float radius, Color left, Color right) {
        drawGradientRound(context, x, y, width, height, radius, left, right, left, right);
    }

    public void drawGradientCornerLR(DrawContext context, float x, float y, float width, float height, float radius, Color left, Color right) {
        drawGradientRoundLR(context, x, y, width, height, radius, left, right);
    }

    public void drawOutline(DrawContext context, float x, float y, float width, float height, float radius, float thickness, Color color) {
        drawOutline(context, x, y, width, height, radius, thickness, color.getRGB());
    }

    public void drawOutline(DrawContext context, float x, float y, float width, float height, float radius, float thickness, int color) {
        radius = Math.min(radius, Math.min(width, height) / 2.0f);
        if (radius <= 0.5f || thickness <= 0) {
            Render2D.drawOutline(context, x, y, width, height, thickness, color);
            return;
        }

        float innerR = Math.max(0, radius - thickness);
        for (int i = 0; i < height; i++) {
            float rowY = y + i;
            float outerInset = getInset(i, height, radius);
            float innerInset = getInset(i, height, innerR);
            if (outerInset <= innerInset) continue;

            // Left outline part
            float leftOuter = x + outerInset;
            float leftInner = x + innerInset;
            drawAAEdge(context, leftOuter, leftInner, rowY, color, false);

            // Right outline part
            float rightInner = x + width - innerInset;
            float rightOuter = x + width - outerInset;
            drawAAEdge(context, rightInner, rightOuter, rowY, color, true);
        }
    }

    private void drawAAEdge(DrawContext context, float bound1, float bound2, float y, int color, boolean reverse) {
        if (bound1 >= bound2) return;

        int a = (color >> 24) & 0xFF;
        int rgb = color & 0xFFFFFF;

        int p1 = (int) Math.floor(bound1);
        int p2 = (int) Math.floor(bound2);

        if (p1 == p2) {
            float coverage = bound2 - bound1;
            int c = (Math.round(a * coverage) << 24) | rgb;
            Render2D.drawRect(context, p1, y, 1, 1, c);
            return;
        }

        // First partial pixel
        float firstCoverage = p1 + 1 - bound1;
        int firstC = (Math.round(a * firstCoverage) << 24) | rgb;
        Render2D.drawRect(context, p1, y, 1, 1, firstC);

        // Last partial pixel
        float lastCoverage = bound2 - p2;
        int lastC = (Math.round(a * lastCoverage) << 24) | rgb;
        Render2D.drawRect(context, p2, y, 1, 1, lastC);

        // Middle solid pixels
        float mainX = p1 + 1;
        float mainW = p2 - p1 - 1;
        if (mainW > 0) {
            Render2D.drawRect(context, mainX, y, mainW, 1, color);
        }
    }

    private float getInset(float row, float height, float radius) {
        if (row < radius) {
            return radius - (float) Math.sqrt(radius * radius - (radius - row) * (radius - row));
        } else if (row >= height - radius) {
            float dy = row - (height - radius);
            return radius - (float) Math.sqrt(radius * radius - dy * dy);
        }
        return 0;
    }
}
