package com.eastern.ui.nitrogui;

import com.eastern.module.value.Value;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.module.value.impl.ColorValue;
import com.eastern.module.value.impl.ModeValue;
import com.eastern.module.value.impl.MultiBoolValue;
import com.eastern.module.value.impl.NumberValue;
import com.eastern.module.value.impl.StringValue;
import com.eastern.util.animation.anime.Animation;
import com.eastern.util.animation.anime.Easings;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.FilterBlurMode;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.Image;
import io.github.humbleui.skija.MaskFilter;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.types.Rect;
import net.minecraft.util.math.MathHelper;

import java.awt.Color;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Nitro ui/clickgui/dropdown/component/setting/** 1:1 移植。
 * <p>
 * 基类 ValueComponent + 六个 impl（AddonsValueComponent 未移植：Eastern 无 AddonsValue 类型）。
 * 字号 ×0.5（NitroGuiUtil）；drawString y = cap-top → baseline = y + capHeight。
 */
abstract class NitroSettingComponent {

    protected static final Color FONT_COLOR = new Color(200, 200, 200);
    protected float x, y, width;
    public float expandHeight;
    protected static final float HEIGHT = 12;
    protected static final float PADDING = 10;

    // ========== 颜色 helper（Nitro ColorUtil 语义） ==========

    static int interpolateColorC(Color color1, Color color2, float amount) {
        amount = MathHelper.clamp(amount, 0f, 1f);
        int r = (int) (color1.getRed() + (color2.getRed() - color1.getRed()) * amount);
        int g = (int) (color1.getGreen() + (color2.getGreen() - color1.getGreen()) * amount);
        int b = (int) (color1.getBlue() + (color2.getBlue() - color1.getBlue()) * amount);
        int a = (int) (color1.getAlpha() + (color2.getAlpha() - color1.getAlpha()) * amount);
        return new Color(r, g, b, a).getRGB();
    }

    static Color darker(Color color, float factor) {
        return new Color(Math.max((int) (color.getRed() * factor), 0),
                Math.max((int) (color.getGreen() * factor), 0),
                Math.max((int) (color.getBlue() * factor), 0), color.getAlpha());
    }

    static boolean isHovering(float x, float y, float w, float h, float mouseX, float mouseY) {
        return mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
    }

    /** Nitro drawString(x, yTop)：cap-top → baseline */
    static void drawString(Canvas canvas, String text, float x, float yTop, Font font, int color) {
        SkiaRenderer.drawString(canvas, text, x, yTop + font.getMetrics().getCapHeight(), font, color);
    }

    static float fontHeight(Font font) {
        return (float) font.getMetrics().getHeight();
    }

    // ========== 工厂（ValueComponent.create 语义） ==========

    public static NitroSettingComponent create(Value value) {
        if (value instanceof NumberValue) return new NumberComponent((NumberValue) value);
        if (value instanceof BoolValue) return new BooleanComponent((BoolValue) value);
        if (value instanceof ModeValue) return new ModeComponent((ModeValue) value);
        if (value instanceof ColorValue) return new ColorComponent((ColorValue) value);
        if (value instanceof MultiBoolValue) return new BooleanListComponent((MultiBoolValue) value);
        if (value instanceof StringValue) return new StringComponent((StringValue) value);
        return null;   // Eastern 独有类型（Bind 等）不显示（Nitro create null 同语义）
    }

    // ========== Component 接口 ==========

    public void setX(float x) { this.x = x; }

    public void setY(float y) { this.y = y; }

    public void setWidth(float width) { this.width = width; }

    public float getHeight() { return HEIGHT; }

    public boolean isVisible() {
        try {
            return value().isVisible();
        } catch (Throwable t) {
            return true;
        }
    }

    protected abstract Value value();

    public void drawScreen(Canvas canvas, float mouseX, float mouseY, float partialTicks) {
        Font font16 = NitroGuiUtil.roboto(16);
        if (font16 == null) return;
        drawString(canvas, value().getName(), x + PADDING, y + HEIGHT / 2f - fontHeight(font16) / 2f,
                font16, FONT_COLOR.getRGB());
    }

    public void mouseClicked(float mouseX, float mouseY, int mouseButton) {}

    public void mouseReleased(float mouseX, float mouseY, int state) {}

    public void keyTyped(char typedChar, int keyCode) {}

    public void keyPressed(int keyCode, int scanCode, int modifiers) {}

    // ========== BooleanValueComponent 1:1 ==========

    static final class BooleanComponent extends NitroSettingComponent {
        private static final Color CIRCLE_COLOR = new Color(0, 0, 0, 130);
        private final Animation hoveringAnim = new Animation(Easings.LINEAR, 220);
        private final Animation stateAnim = new Animation(Easings.LINEAR, 260);
        private boolean hovering;
        private final BoolValue boolValue;

        BooleanComponent(BoolValue value) {
            this.boolValue = value;
            hoveringAnim.setValue(0f);
            stateAnim.setValue(0f);
        }

        @Override
        protected Value value() { return boolValue; }

        @Override
        public void drawScreen(Canvas canvas, float mouseX, float mouseY, float partialTicks) {
            super.drawScreen(canvas, mouseX, mouseY, partialTicks);
            Font icon = NitroGuiUtil.clickguiIcon(18);
            if (icon == null) return;

            float size = 10f;
            float bx = x + width - size - PADDING;
            float by = y + HEIGHT / 2f - size / 2f;

            float output = hoveringAnim.getValue();

            hovering = isHovering(bx, by, size, size, mouseX, mouseY);
            hoveringAnim.animate(hovering ? 1f : 0f);
            stateAnim.animate(boolValue.getValue() ? 1f : 0f);

            // hover 130→210 透明度
            Color color = new Color(0, 0, 0,
                    (int) MathHelper.lerp(130f / 255f, 210f / 255f, output) * 255 / 255);
            color = new Color(0, 0, 0, Math.round(MathHelper.lerp(130f / 255f, 210f / 255f, output) * 255f));

            // OUTER blur6 光晕 + 本体
            drawRRectWithBlur(canvas, bx, by, size, size, 3f, color.getRGB(), 6f);
            SkiaRenderer.drawRRect(canvas, bx, by, size, size, 3f, color.getRGB());

            float stateOutput = stateAnim.getValue();
            Color buttonColor = new Color((int) (255 * stateOutput) << 24 | (NitroGuiUtil.accentColor() & 0x00FFFFFF), true);
            Color accent = new Color(NitroGuiUtil.accentColor());
            buttonColor = new Color(accent.getRed(), accent.getGreen(), accent.getBlue(),
                    (int) (accent.getAlpha() * stateOutput));

            int boxColor = interpolateColorC(buttonColor, darker(buttonColor, 0.8f), output);
            SkiaRenderer.drawRRect(canvas, bx, by, size, size, 3f, boxColor);

            // 勾图标（alpha = stateOutput）
            String ch = "g";
            float w = SkiaRenderer.getStringWidth(ch, icon);
            drawString(canvas, ch, bx + size / 2f - w / 2f, by + size / 2f - fontHeight(icon) / 2f,
                    icon, (int) (255f * stateOutput) << 24 | 0xFFFFFF);
        }

        @Override
        public void mouseClicked(float mouseX, float mouseY, int mouseButton) {
            if (hovering && mouseButton == 0) {
                this.boolValue.setValue(!this.boolValue.getValue());
            }
        }
    }

    static void drawRRectWithBlur(Canvas canvas, float x, float y, float w, float h, float r, int color, float blur) {
        try (Paint paint = new Paint()) {
            paint.setAntiAlias(true);
            paint.setColor(color);
            paint.setMaskFilter(MaskFilter.makeBlur(FilterBlurMode.OUTER, blur, true));
            canvas.drawRRect(io.github.humbleui.types.RRect.makeXYWH(x, y, w, h, r), paint);
        }
    }

    // ========== NumberValueComponent 1:1 ==========

    static final class NumberComponent extends NitroSettingComponent {
        private static final Color SLIDER_COLOR = new Color(0, 0, 0);
        private final Animation hoveringAnim = new Animation(Easings.LINEAR, 150);
        private final Animation clickingAnim = new Animation(Easings.LINEAR, 220);
        /** ContinualAnimation（speed 30）：每帧 lerp */
        private float movingValue;
        private boolean hovering, clicking;
        private final NumberValue numberValue;

        NumberComponent(NumberValue value) {
            this.numberValue = value;
            hoveringAnim.setValue(0f);
            clickingAnim.setValue(0f);
        }

        @Override
        protected Value value() { return numberValue; }

        @Override
        public void drawScreen(Canvas canvas, float mouseX, float mouseY, float partialTicks) {
            Font font16 = NitroGuiUtil.roboto(16);
            Font font12 = NitroGuiUtil.roboto(12);
            if (font16 == null || font12 == null) return;

            drawString(canvas, numberValue.getName(), x + PADDING, y + HEIGHT / 2f - fontHeight(font16) / 2f,
                    font16, FONT_COLOR.getRGB());

            // slider
            float sliderPadding = 2f;
            float sliderX = x + PADDING;
            float sliderY = y + HEIGHT + sliderPadding;
            float sliderHeight = 2f;
            float sliderWidth = width - PADDING * 2;
            float sliderRadius = 1f;

            clickingAnim.animate(clicking ? 1f : 0f);

            float output = hoveringAnim.getValue();

            if (clicking) {
                float progress = (mouseX - sliderX) / sliderWidth;
                double resultValue = numberValue.getMin() +
                        (numberValue.getMax() - numberValue.getMin()) * progress;

                double stepValue = numberValue.getInc();

                double roundedValue = Math.round(MathHelper.clamp((float) resultValue,
                        numberValue.getMin(), numberValue.getMax()) / stepValue) * stepValue;

                numberValue.setValue(Math.round(roundedValue * 1000.0) / 1000.0);
            }

            float progress = (numberValue.getValue() - numberValue.getMin()) /
                    Math.max(0.0001f, numberValue.getMax() - numberValue.getMin());

            // ContinualAnimation.animate(sliderWidth * progress, 30)
            movingValue += (sliderWidth * progress - movingValue) / 30f;

            this.expandHeight = sliderPadding * 2 + sliderHeight;

            // background
            NitroGuiUtil.renderShadow(canvas, sliderX, sliderY, sliderWidth, sliderHeight, sliderRadius, 6);
            SkiaRenderer.drawRRect(canvas, sliderX, sliderY, sliderWidth, sliderHeight, sliderRadius,
                    SLIDER_COLOR.getRGB());

            // fill
            Color accent = new Color(NitroGuiUtil.accentColor());
            int fillColor = interpolateColorC(accent, darker(accent, 0.8f), output);
            if (movingValue > 0.01f) {
                SkiaRenderer.drawRRect(canvas, sliderX, sliderY, movingValue, sliderHeight, sliderRadius, fillColor);
            }

            // circle
            float circleRadius = 2.7f;
            float circleX = sliderX + movingValue - circleRadius;
            float circleY = sliderY + sliderHeight / 2f - circleRadius;

            hovering = isHovering(sliderX, sliderY, sliderWidth, sliderHeight, mouseX, mouseY) ||
                    isHovering(circleX, circleY, circleRadius * 2, circleRadius * 2, mouseX, mouseY);

            hoveringAnim.animate(hovering ? 1f : 0f);

            NitroGuiUtil.renderShadow(canvas, circleX, circleY, circleRadius * 2, circleRadius * 2, circleRadius, 5);
            int circleColor = interpolateColorC(Color.WHITE, darker(Color.WHITE, 0.8f), output);
            SkiaRenderer.drawRRect(canvas, circleX, circleY, circleRadius * 2, circleRadius * 2, circleRadius, circleColor);

            float textPadding = 4f;

            // display current value
            if (clicking || clickingAnim.isRunning()) {
                String currentValue = String.format("%.1f", numberValue.getValue().doubleValue());

                float tw = SkiaRenderer.getStringWidth(currentValue, font12);
                drawString(canvas, currentValue, sliderX + sliderWidth - tw,
                        sliderY - (fontHeight(font12) + textPadding) * clickingAnim.getValue(),
                        font12, (int) (FONT_COLOR.getAlpha() * clickingAnim.getValue()) << 24
                                | (FONT_COLOR.getRGB() & 0x00FFFFFF));
            }

            // display min and max
            String min = String.format("%.1f", numberValue.getMin());
            String max = String.format("%.1f", numberValue.getMax());

            this.expandHeight += textPadding + fontHeight(font12);

            drawString(canvas, min, sliderX, sliderY + sliderHeight + textPadding, font12, FONT_COLOR.getRGB());
            float maxW = SkiaRenderer.getStringWidth(max, font12);
            drawString(canvas, max, sliderX + sliderWidth - maxW, sliderY + sliderHeight + textPadding,
                    font12, FONT_COLOR.getRGB());
        }

        @Override
        public void mouseClicked(float mouseX, float mouseY, int mouseButton) {
            clicking = hovering && mouseButton == 0;
        }

        @Override
        public void mouseReleased(float mouseX, float mouseY, int state) {
            clicking = false;
        }
    }

    // ========== ModeValueComponent 1:1 ==========

    static final class ModeComponent extends NitroSettingComponent {
        private final Map<String, Animation> modifyAnimations = new HashMap<>();
        private final Map<String, Animation> hoveringAnimations = new HashMap<>();
        private static final int LINE_MAX_COUNT = 3;
        private final ModeValue modeValue;

        ModeComponent(ModeValue value) {
            this.modeValue = value;
            for (String mode : value.getModes()) {
                Animation m = new Animation(Easings.LINEAR, 260);
                m.setValue(0f);
                Animation h = new Animation(Easings.LINEAR, 220);
                h.setValue(0f);
                modifyAnimations.put(mode, m);
                hoveringAnimations.put(mode, h);
            }
        }

        @Override
        protected Value value() { return modeValue; }

        @Override
        public void drawScreen(Canvas canvas, float mouseX, float mouseY, float partialTicks) {
            super.drawScreen(canvas, mouseX, mouseY, partialTicks);
            Font font14 = NitroGuiUtil.roboto(14);
            if (font14 == null) return;

            // background
            float textPadding = 8f;
            float rectPadding = 4f;
            float rectX = x + PADDING;
            float rectY = y + HEIGHT + rectPadding;
            float rectWidth = width - PADDING * 2;
            float lineHeight = textPadding + fontHeight(font14);
            int lineCount = MathHelper.ceil((float) modeValue.getModes().length / LINE_MAX_COUNT);
            float rectHeight = textPadding + lineCount * lineHeight;

            NitroGuiUtil.renderShadow(canvas, rectX, rectY, rectWidth, rectHeight, 5f, 6);
            SkiaRenderer.drawRRect(canvas, rectX, rectY, rectWidth, rectHeight, 5f, new Color(0, 0, 0, 130).getRGB());

            float startX = rectX + textPadding;
            float startY = rectY + textPadding;

            for (int i = 0; i < modeValue.getModes().length; i++) {
                String mode = modeValue.getModes()[i];
                float modeW = SkiaRenderer.getStringWidth(mode, font14);
                boolean hovering = isHovering(startX, startY, modeW, fontHeight(font14), mouseX, mouseY);

                Animation modifyAnimation = modifyAnimations.get(mode);
                Animation hoveringAnimation = hoveringAnimations.get(mode);
                modifyAnimation.animate(modeValue.is(mode) ? 1f : 0f);
                hoveringAnimation.animate(hovering ? 1f : 0f);

                Color accent = new Color(NitroGuiUtil.accentColor());
                Color color = new Color(interpolateColorC(FONT_COLOR, accent, modifyAnimation.getValue()));

                int c = interpolateColorC(color, darker(color, 0.8f), hoveringAnimation.getValue());
                drawString(canvas, mode, startX, startY, font14, c);

                if (i % LINE_MAX_COUNT == LINE_MAX_COUNT - 1) {
                    startX = rectX + textPadding;
                    startY += fontHeight(font14) + textPadding;
                } else {
                    startX += modeW + textPadding;
                }
            }

            expandHeight = rectHeight + rectPadding * 2;
        }

        @Override
        public void mouseClicked(float mouseX, float mouseY, int mouseButton) {
            if (mouseButton != 0) return;
            Font font14 = NitroGuiUtil.roboto(14);
            if (font14 == null) return;

            float textPadding = 8f;
            float rectPadding = 4f;
            float rectX = x + PADDING;
            float rectY = y + HEIGHT + rectPadding;
            float lineHeight = textPadding + fontHeight(font14);

            float startX = rectX + textPadding;
            float startY = rectY + textPadding;

            for (int i = 0; i < modeValue.getModes().length; i++) {
                String mode = modeValue.getModes()[i];
                float modeW = SkiaRenderer.getStringWidth(mode, font14);
                boolean hovering = isHovering(startX, startY, modeW, fontHeight(font14), mouseX, mouseY);
                if (hovering) {
                    modeValue.setValue(mode);
                    return;
                }
                if (i % LINE_MAX_COUNT == LINE_MAX_COUNT - 1) {
                    startX = rectX + textPadding;
                    startY += fontHeight(font14) + textPadding;
                } else {
                    startX += modeW + textPadding;
                }
            }
        }
    }

    // ========== ColorValueComponent 1:1 ==========

    static final class ColorComponent extends NitroSettingComponent {
        private final Animation openAnim = new Animation(Easings.LINEAR, 250);
        private final Animation hoveringAnim = new Animation(Easings.LINEAR, 220);
        private boolean isOpen, hovering, clicking;
        /** 上帧展开态（Eastern animate(0) 每帧调用会自重启导致 isRunning 永真，必须只在切换时触发） */
        private boolean lastOpenState;
        private final ColorValue colorValue;

        ColorComponent(ColorValue value) {
            this.colorValue = value;
            openAnim.setValue(0f);
            hoveringAnim.setValue(0f);
        }

        @Override
        protected Value value() { return colorValue; }

        @Override
        public void drawScreen(Canvas canvas, float mouseX, float mouseY, float partialTicks) {
            Font font16 = NitroGuiUtil.roboto(16);
            Font font12 = NitroGuiUtil.roboto(12);
            if (font16 == null || font12 == null) return;

            drawString(canvas, colorValue.getName(), x + PADDING, y + HEIGHT / 2f - fontHeight(font16) / 2f,
                    font16, FONT_COLOR.getRGB());

            float roundWidth = 18;
            float roundHeight = 9;

            float roundX = x + width - roundWidth - PADDING;
            float roundY = y + HEIGHT / 2f - roundHeight / 2f;

            hovering = isHovering(roundX, roundY, roundWidth, roundHeight, mouseX, mouseY);

            // Nitro setState(isOpen)：仅状态切换时重置动画（等价 isEnded() 关闭动画完成语义）
            if (isOpen != lastOpenState) {
                lastOpenState = isOpen;
                openAnim.animate(isOpen ? 1f : 0f);
            }
            hoveringAnim.animate(hovering ? 1f : 0f);

            Color currentValue = colorValue.getValue();

            int color = interpolateColorC(currentValue, darker(currentValue, 0.8f), hoveringAnim.getValue());
            SkiaRenderer.drawRRect(canvas, roundX, roundY, roundWidth, roundHeight, 3.5f, color);

            // 展开区域（scissor + alpha；Nitro startScissor(x, y, w, h + expandHeight)）
            canvas.save();
            canvas.clipRect(Rect.makeXYWH(x, y, width, HEIGHT + expandHeight), true);
            canvas.saveLayer(null, paintWithAlpha(openAnim.getValue()));

            if (isOpen || openAnim.isRunning()) {
                float backgroundPadding = 4;
                float backgroundX = x + PADDING;
                float backgroundY = y + HEIGHT + backgroundPadding;
                float backgroundHeight = 50;
                float backgroundWidth = width - PADDING * 2;
                drawRRectWithBlur(canvas, backgroundX, backgroundY, backgroundWidth, backgroundHeight, 5f,
                        new Color(0, 0, 0, 130).getRGB(), 5f);
                SkiaRenderer.drawRRect(canvas, backgroundX, backgroundY, backgroundWidth, backgroundHeight, 5f,
                        new Color(0, 0, 0, 130).getRGB());

                // display rgb
                List<String> rgb = List.of("R: " + currentValue.getRed(),
                        "G: " + currentValue.getGreen(), "B: " + currentValue.getBlue());

                float textPadding = 5f;
                float textHeight = rgb.size() * fontHeight(font12) + (rgb.size() - 1) * textPadding;

                for (int i = 0; i < rgb.size(); i++) {
                    drawString(canvas, rgb.get(i), backgroundX + 10,
                            backgroundY + backgroundHeight / 2f - textHeight / 2f
                                    + i * (fontHeight(font12) + textPadding),
                            font12, FONT_COLOR.getRGB());
                }

                float circleSize = 40f;
                float circleX = backgroundX + 50f;
                float circleY = backgroundY + backgroundHeight / 2f - circleSize / 2f;

                if (isHovering(circleX, circleY, circleSize, circleSize, mouseX, mouseY) && clicking) {
                    float percentX = (mouseX - circleX) / circleSize;
                    float percentY = (mouseY - circleY) / circleSize;
                    colorValue.setHSBA(colorValue.getHue(),
                            MathHelper.clamp(percentX, 0f, 1f),
                            1 - MathHelper.clamp(percentY, 0f, 1f),
                            colorValue.getAlpha());
                }

                // HSB 圆盘：白→hue 渐变 + 透明→黑
                drawVGradientCircle(canvas, circleX, circleY, circleSize,
                        Color.WHITE, new Color(Color.HSBtoRGB(colorValue.getHue(), 1, 1)), 4f);
                drawVGradientCircle(canvas, circleX, circleY, circleSize,
                        new Color(0, 0, 0, 0), Color.BLACK, 0f);

                // pointer（left_click.png）
                Image pointer = NitroGuiUtil.image("left_click.png");
                float imageSize = 10;
                float pointerX = circleX + colorValue.getSaturation() * circleSize - imageSize / 2;
                float pointerY = circleY + (1 - colorValue.getBrightness()) * circleSize - imageSize / 2;
                drawImage(canvas, pointer, pointerX, pointerY, imageSize, imageSize, 1f);

                // hue slider（300 段）
                float commonSliderX = circleX + circleSize + 10;
                float sliderWidth = 3;

                if (isHovering(commonSliderX, circleY, sliderWidth, circleSize, mouseX, mouseY) && clicking) {
                    float percent = (mouseY - circleY) / circleSize;
                    colorValue.setHSBA(MathHelper.clamp(percent, 0f, 1f),
                            colorValue.getSaturation(), colorValue.getBrightness(), colorValue.getAlpha());
                }

                int count = 300;
                for (int i = 0; i < count; i++) {
                    float hue = (float) i / count;
                    float hueY = circleY + i * circleSize / count;
                    float hueHeight = circleSize / count;
                    SkiaRenderer.drawRect(canvas, commonSliderX, hueY, sliderWidth, hueHeight,
                            Color.getHSBColor(hue, 1, 1).getRGB());
                }

                drawImage(canvas, pointer, commonSliderX - 2.5f,
                        circleY + colorValue.getHue() * circleSize - 3f, 8, 8, 1f);

                // opacity slider（opacity.png）
                float opacitySliderX = commonSliderX + sliderWidth + 10;

                if (isHovering(opacitySliderX, circleY, sliderWidth, circleSize, mouseX, mouseY) && clicking) {
                    float percent = 1 - ((mouseY - circleY) / circleSize);
                    colorValue.setHSBA(colorValue.getHue(), colorValue.getSaturation(),
                            colorValue.getBrightness(), MathHelper.clamp(percent, 0f, 1f));
                }

                Image opacityImg = NitroGuiUtil.image("opacity.png");
                drawImage(canvas, opacityImg, opacitySliderX, circleY, sliderWidth, circleSize, 1f);

                float per = 1 - colorValue.getAlpha();
                drawImage(canvas, pointer, opacitySliderX - 2.5f, circleY + per * circleSize - 3f, 8, 8, 1f);

                expandHeight = (backgroundPadding * 2 + backgroundHeight) * openAnim.getValue();
            }

            canvas.restore();
            canvas.restore();
        }

        @Override
        public void mouseClicked(float mouseX, float mouseY, int mouseButton) {
            clicking = mouseButton == 0;

            if (hovering && mouseButton == 1) {
                isOpen = !isOpen;
            }
        }

        @Override
        public void mouseReleased(float mouseX, float mouseY, int state) {
            clicking = false;
        }

        private static Paint paintWithAlpha(float alpha) {
            Paint paint = new Paint();
            paint.setAlphaf(alpha);
            return paint;
        }

        /** 圆形+垂直渐变（r = size/2，可带 OUTER blur） */
        private static void drawVGradientCircle(Canvas canvas, float x, float y, float size,
                                                Color c1, Color c2, float blur) {
            try (Paint paint = new Paint()) {
                paint.setAntiAlias(true);
                if (blur > 0) {
                    paint.setMaskFilter(MaskFilter.makeBlur(FilterBlurMode.OUTER, blur, true));
                }
                try (io.github.humbleui.skija.Shader sh = io.github.humbleui.skija.Shader.makeLinearGradient(
                        new io.github.humbleui.types.Point(x, y), new io.github.humbleui.types.Point(x, y + size),
                        new int[]{c1.getRGB(), c2.getRGB()},
                        new float[]{0f, 1f}, io.github.humbleui.skija.GradientStyle.DEFAULT)) {
                    paint.setShader(sh);
                    canvas.drawRRect(io.github.humbleui.types.RRect.makeXYWH(x, y, size, size, size / 2f), paint);
                }
            }
        }

        private static void drawImage(Canvas canvas, Image image, float x, float y, float w, float h, float alpha) {
            if (image == null || image.isClosed()) return;
            try (Paint paint = new Paint()) {
                paint.setAntiAlias(true);
                paint.setAlphaf(alpha);
                canvas.drawImageRect(image, Rect.makeXYWH(x, y, w, h), paint);
            }
        }
    }

    // ========== BooleanListValueComponent 1:1（Eastern MultiBoolValue） ==========

    static final class BooleanListComponent extends NitroSettingComponent {
        private final Map<BoolValue, Animation> modifyAnimations = new HashMap<>();
        private final Map<BoolValue, Animation> hoveringAnimations = new HashMap<>();
        private final MultiBoolValue listValue;

        BooleanListComponent(MultiBoolValue value) {
            this.listValue = value;
            for (BoolValue booleanValue : value.getValues()) {
                Animation m = new Animation(Easings.LINEAR, 260);
                m.setValue(0f);
                Animation h = new Animation(Easings.LINEAR, 260);
                h.setValue(0f);
                modifyAnimations.put(booleanValue, m);
                hoveringAnimations.put(booleanValue, h);
            }
        }

        @Override
        protected Value value() { return listValue; }

        @Override
        public void drawScreen(Canvas canvas, float mouseX, float mouseY, float partialTicks) {
            super.drawScreen(canvas, mouseX, mouseY, partialTicks);
            Font font14 = NitroGuiUtil.roboto(14);
            if (font14 == null) return;

            float textPadding = 8f;
            float lineHeight = textPadding + fontHeight(font14);
            float backgroundPadding = 4;
            float backgroundWidth = width - PADDING * 2;
            int visibleCount = (int) listValue.getValues().stream().filter(BoolValue::isVisible).count();
            float backgroundHeight = lineHeight * visibleCount + textPadding;
            float backgroundX = x + PADDING;
            float backgroundY = y + HEIGHT + backgroundPadding;
            drawRRectWithBlur(canvas, backgroundX, backgroundY, backgroundWidth, backgroundHeight, 5f,
                    new Color(0, 0, 0, 130).getRGB(), 6f);
            SkiaRenderer.drawRRect(canvas, backgroundX, backgroundY, backgroundWidth, backgroundHeight, 5f,
                    new Color(0, 0, 0, 130).getRGB());

            float offsetY = 0f;
            Color accent = new Color(NitroGuiUtil.accentColor());
            for (BoolValue booleanValue : listValue.getValues()) {
                if (!booleanValue.isVisible()) continue;
                float tw = SkiaRenderer.getStringWidth(booleanValue.getName(), font14);
                float bx = backgroundX + backgroundWidth / 2f - tw / 2f;
                float by = backgroundY + lineHeight - fontHeight(font14) + offsetY;

                boolean hovering = isHovering(bx, by, tw, fontHeight(font14), mouseX, mouseY);

                Animation modifyAnimation = modifyAnimations.get(booleanValue);
                Animation hoveringAnimation = hoveringAnimations.get(booleanValue);

                modifyAnimation.animate(booleanValue.getValue() ? 1f : 0f);
                hoveringAnimation.animate(hovering ? 1f : 0f);

                Color color = new Color(interpolateColorC(FONT_COLOR, accent, modifyAnimation.getValue()));
                int c = interpolateColorC(color, darker(color, 0.8f), hoveringAnimation.getValue());
                drawString(canvas, booleanValue.getName(), bx, by, font14, c);

                offsetY += lineHeight;
            }

            expandHeight = backgroundHeight + backgroundPadding * 2;
        }

        @Override
        public void mouseClicked(float mouseX, float mouseY, int mouseButton) {
            if (mouseButton != 0) return;
            Font font14 = NitroGuiUtil.roboto(14);
            if (font14 == null) return;

            float textPadding = 8f;
            float lineHeight = textPadding + fontHeight(font14);
            float backgroundPadding = 4;
            float backgroundWidth = width - PADDING * 2;
            int visibleCount = (int) listValue.getValues().stream().filter(BoolValue::isVisible).count();
            float backgroundHeight = lineHeight * visibleCount + textPadding;
            float backgroundX = x + PADDING;
            float backgroundY = y + HEIGHT + backgroundPadding;

            float offsetY = 0f;
            for (BoolValue booleanValue : listValue.getValues()) {
                if (!booleanValue.isVisible()) continue;
                float tw = SkiaRenderer.getStringWidth(booleanValue.getName(), font14);
                float bx = backgroundX + backgroundWidth / 2f - tw / 2f;
                float by = backgroundY + lineHeight - fontHeight(font14) + offsetY;

                if (isHovering(bx, by, tw, fontHeight(font14), mouseX, mouseY)) {
                    booleanValue.setValue(!booleanValue.getValue());
                    return;
                }
                offsetY += lineHeight;
            }
        }
    }

    // ========== StringValueComponent 1:1 ==========

    static final class StringComponent extends NitroSettingComponent {
        private final NitroTextBox textBox = new NitroTextBox("", 60);
        private final StringValue stringValue;

        StringComponent(StringValue value) {
            this.stringValue = value;
            textBox.text = value.getValue();
        }

        @Override
        protected Value value() { return stringValue; }

        @Override
        public void drawScreen(Canvas canvas, float mouseX, float mouseY, float partialTicks) {
            super.drawScreen(canvas, mouseX, mouseY, partialTicks);
            Font font14 = NitroGuiUtil.roboto(14);
            if (font14 == null) return;

            float width = 60;
            float x = this.x + this.width - width - PADDING;
            float y = this.y + HEIGHT / 2f - (float) font14.getMetrics().getHeight() / 2f;

            textBox.font = font14;
            textBox.color = FONT_COLOR;
            textBox.width = width;
            textBox.posX = x;
            textBox.posY = y;
            textBox.draw(canvas);
        }

        @Override
        public void mouseClicked(float mouseX, float mouseY, int mouseButton) {
            textBox.click((int) mouseX, (int) mouseY, mouseButton);
        }

        @Override
        public void keyTyped(char typedChar, int keyCode) {
            textBox.keyTyped(typedChar, keyCode);
            stringValue.setValue(textBox.text);
        }

        @Override
        public void keyPressed(int keyCode, int scanCode, int modifiers) {
            textBox.keyTyped('☺', keyCode);
            stringValue.setValue(textBox.text);
        }
    }
}
