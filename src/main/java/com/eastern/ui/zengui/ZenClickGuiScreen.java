package com.eastern.ui.zengui;

import com.eastern.Eastern;
import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.module.impl.render.ClickGui;
import com.eastern.module.value.Value;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.module.value.impl.ColorValue;
import com.eastern.module.value.impl.ModeValue;
import com.eastern.module.value.impl.MultiBoolValue;
import com.eastern.module.value.impl.NumberValue;
import com.eastern.module.value.impl.StringValue;
import com.eastern.util.IMinecraft;
import com.eastern.util.font.Icon;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.ClipMode;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.Shader;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;


// Zen 风格 ClickGUI 主屏，一个类包揽面板、模块和全部设置控件的绘制与交互
public final class ZenClickGuiScreen extends Screen implements IMinecraft {


    private static final int ACCENT = 0xFF8AB4F8;


    private static final Map<Category, float[]> SAVED_POS = new EnumMap<>(Category.class);

    private final List<CategoryState> panels = new ArrayList<>();
    private final Paint sharedPaint = new Paint().setAntiAlias(true);
    private float mouseX;
    private float mouseY;
    private long lastFrame;
    private NumberValue draggingNumber;
    private float numberX;
    private float numberWidth;
    private ColorValue draggingColor;
    private boolean draggingHue;
    private float colorX;
    private float colorY;
    private StringValue focusedString;

    public ZenClickGuiScreen() {
        super(Text.of("Zen ClickGUI"));
        int index = 0;
        for (Category category : Category.values()) panels.add(new CategoryState(category, index++));
        layoutPanels();
    }

    @Override
    protected void init() {
        ClickGui clickGui = (ClickGui) instance.getModuleManager().getModule(ClickGui.class);
        if (clickGui != null) clickGui.setEnabled(true);
        SkiaRenderer.updateSize(mc.getWindow().getFramebufferWidth(), mc.getWindow().getFramebufferHeight());
        lastFrame = System.nanoTime();
        draggingNumber = null;
        draggingColor = null;
        focusedString = null;
        for (CategoryState panel : panels) {
            panel.scroll = 0.0f;
            panel.dragging = false;
            for (ModuleState state : panel.modules) state.reset();
        }
    }

    @Override
    public void removed() {
        ClickGui clickGui = (ClickGui) instance.getModuleManager().getModule(ClickGui.class);
        if (clickGui != null) clickGui.setEnabled(false);

        if (instance != null && instance.getConfigManager() != null) {
            instance.getConfigManager().saveAll();
        }
        super.removed();
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        if (draggingNumber != null) updateNumber(mouseX);
        if (draggingColor != null) updateColor(mouseX, mouseY);
    }



    public void renderSkia(Canvas canvas) {
        float windowScale = (float) mc.getWindow().getScaleFactor();
        canvas.resetMatrix();
        canvas.scale(windowScale, windowScale);

        long now = System.nanoTime();
        float delta = lastFrame == 0L ? 1.0f / 60.0f : Math.min(0.05f, (now - lastFrame) / 1_000_000_000.0f);
        lastFrame = now;

        for (CategoryState panel : panels) {
            renderPanel(canvas, panel, delta);
        }
    }

    private void renderPanel(Canvas canvas, CategoryState panel, float delta) {
        float width = panelWidth();
        float row = rowHeight();
        float total = totalHeight(panel, delta);
        float maxVisible = Math.max(row, height - panel.y);
        float visible = Math.min(total, maxVisible);
        panel.scroll = clamp(panel.scroll, 0.0f, Math.max(0.0f, total - maxVisible));

        canvas.save();
        canvas.clipRect(Rect.makeXYWH(panel.x, panel.y, width, visible), ClipMode.INTERSECT, true);
        float drawY = panel.y - panel.scroll;
        Paint paint = sharedPaint;
        paint.reset();
        paint.setAntiAlias(true);


        paint.setColor(0xF5101014);
        canvas.drawRect(Rect.makeXYWH(panel.x, drawY, width, row), paint);
        Font iconFont = SkiaFontManager.getFont("zen-icon", 12f);
        float iconBaseline = drawY + row / 2.0f + iconFont.getMetrics().getCapHeight() / 2.0f;
        iconText(canvas, zenCategoryIcon(panel.category), panel.x + 5.0f, iconBaseline, iconFont, 0xFFFFFFFF);
        oldTextCentered(canvas, panel.category.getName(), panel.x + row + 4.0f, drawY + row / 2.0f, 9, 0xFFFFFFFF);

        if (!panel.expanded) {
            canvas.restore();
            return;
        }

        float moduleY = drawY + row;
        for (int i = 0; i < panel.modules.size(); i++) {
            ModuleState state = panel.modules.get(i);
            state.expand = approach(state.expand, state.expanded ? 1.0f : 0.0f, delta, 14.0f);
            float added = valuesHeight(state) * state.expand;
            renderModule(canvas, paint, panel, state, moduleY, row + added);
            moduleY += row + added;
        }
        canvas.restore();
    }

    private void renderModule(Canvas canvas, Paint paint, CategoryState panel, ModuleState state,
                              float y, float height) {
        float width = panelWidth();
        float row = rowHeight();
        boolean hovered = inside(mouseX, mouseY, panel.x, y, width, row);

        paint.setColor(new java.awt.Color(21, 21, 21, hovered ? 200 : 160).getRGB());
        canvas.drawRect(Rect.makeXYWH(panel.x, y - 1.0f, width, row + 1.0f), paint);
        String name = state.module.getName();
        float nameWidth = oldFont(8).measureTextWidth(name);
        oldTextCentered(canvas, name, panel.x + (width - nameWidth) / 2.0f, y + row / 2.0f, 8,
                state.module.isEnabled() ? ACCENT : 0xFFFFFFFF);
        if (hasVisibleValues(state.module)) {

            drawArrow(canvas, panel.x + width - 11.0f, y + row / 2.0f, state.expanded, 1.0f);
        }

        if (state.expand > 0.01f) {
            canvas.save();
            canvas.clipRect(Rect.makeXYWH(panel.x, y + row, width, Math.max(0.0f, height - row)), ClipMode.INTERSECT, true);
            float valueY = y + row;
            for (Value value : state.module.getValues()) {
                if (!value.isVisible()) continue;
                float valueHeight = valueHeight(state, value);
                renderValue(canvas, paint, panel, state, value, valueY, state.expand);
                valueY += valueHeight;
            }
            canvas.restore();
        }
    }

    private void renderValue(Canvas canvas, Paint paint, CategoryState panel, ModuleState state, Value value, float y, float alpha) {
        float x = panel.x;
        float width = panelWidth();
        float h = baseValueHeight(value);
        paint.setColor(withAlpha(0x960B0B0B, alpha));
        canvas.drawRect(Rect.makeXYWH(x, y, width, valueHeight(state, value)), paint);

        float labelCy = value instanceof NumberValue ? y + 9.0f : y + h / 2.0f;
        oldTextCentered(canvas, value.getName(), x + 8.0f, labelCy, 8, withAlpha(0xFFFFFFFF, alpha));

        if (value instanceof BoolValue bool) {
            drawOldToggle(canvas, paint, x + width - 26.0f, y + 6.0f, bool.getValue(), alpha);
        } else if (value instanceof ModeValue mode) {

            oldTextCentered(canvas, mode.getValue(), x + width - 12.0f - oldFont(8).measureTextWidth(mode.getValue()), labelCy, 8, withAlpha(ACCENT, alpha));
            if (state.openModes.contains(mode)) {
                float itemY = y + h;
                for (String option : mode.getModes()) {
                    drawOption(canvas, paint, option, x, itemY, width, option.equals(mode.getValue()), alpha);
                    itemY += optionHeight();
                }
            }
        } else if (value instanceof NumberValue number) {
            float sliderX = x + 6.0f;
            float sliderWidth = width - 12.0f;
            float sliderY = y + 18.0f;
            float range = number.getMax() - number.getMin();
            float progress = range == 0 ? 0 : clamp((number.getValue() - number.getMin()) / range, 0, 1);
            String shown = number.getInc() % 1.0f == 0.0f
                    ? Integer.toString(number.getValue().intValue())
                    : String.format(Locale.US, "%.2f", number.getValue());
            drawRightText(canvas, shown, x + width - 6.0f, y + 9.0f, alpha);
            paint.setColor(withAlpha(0xFF373737, alpha));
            canvas.drawRRect(RRect.makeXYWH(sliderX, sliderY, sliderWidth, 2.5f, 1.25f), paint);
            paint.setColor(withAlpha(ACCENT, alpha));
            canvas.drawRRect(RRect.makeXYWH(sliderX, sliderY, sliderWidth * progress, 2.5f, 1.25f), paint);
            paint.setColor(withAlpha(0xFFFFFFFF, alpha));
            canvas.drawRect(Rect.makeXYWH(sliderX + sliderWidth * progress - 1.0f, sliderY - 1.3f, 2.0f, 5.0f), paint);
        } else if (value instanceof MultiBoolValue multi) {
            drawArrow(canvas, x + width - 11.0f, y + h / 2.0f, state.openMulti.contains(multi), alpha);
            if (state.openMulti.contains(multi)) {
                float itemY = y + h;
                for (BoolValue option : multi.getValues()) {
                    drawOption(canvas, paint, option.getName(), x, itemY, width, option.getValue(), alpha);
                    itemY += optionHeight();
                }
            }
        } else if (value instanceof ColorValue color) {
            paint.setColor(color.getValue().getRGB());
            canvas.drawRRect(RRect.makeXYWH(x + width - 22.0f, y + 3.5f, 18.0f, 10.0f, 3.0f), paint);
            if (state.openColors.contains(color)) renderColorPicker(canvas, paint, color, x + 5.0f, y + h, alpha);
        } else if (value instanceof StringValue string) {
            float boxY = y + 13.0f;
            paint.setColor(withAlpha(0xFF191919, alpha));
            canvas.drawRRect(RRect.makeXYWH(x + 5.0f, boxY, width - 10.0f, 10.0f, 2.5f), paint);
            String shown = string.getValue();
            while (!shown.isEmpty() && oldFont(8).measureTextWidth(shown) > width - 18.0f) shown = shown.substring(1);

            oldTextCentered(canvas, shown, x + 7.0f, boxY + 5.0f, 8, withAlpha(focusedString == string ? 0xFFFFFFFF : 0xFF999999, alpha));
        }
    }

    private void renderColorPicker(Canvas canvas, Paint paint, ColorValue color, float x, float y, float alpha) {
        float w = 65.0f;
        float h = 50.0f;
        int hue = java.awt.Color.getHSBColor(color.getHue(), 1.0f, 1.0f).getRGB();
        Shader horizontal = Shader.makeLinearGradient(x, y, x + w, y, new int[]{0xFFFFFFFF, hue});
        Shader vertical = Shader.makeLinearGradient(x, y, x, y + h, new int[]{0x00000000, 0xFF000000});
        paint.setShader(horizontal);
        canvas.drawRect(Rect.makeXYWH(x, y, w, h), paint);
        paint.setShader(vertical);
        canvas.drawRect(Rect.makeXYWH(x, y, w, h), paint);
        paint.setShader(null);
        horizontal.close();
        vertical.close();
        Shader rainbow = Shader.makeLinearGradient(x + w + 5.0f, y, x + w + 5.0f, y + h,
                new int[]{0xFFFF0000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF, 0xFF0000FF, 0xFFFF00FF, 0xFFFF0000});
        paint.setShader(rainbow);
        canvas.drawRect(Rect.makeXYWH(x + w + 5.0f, y, 8.0f, h), paint);
        paint.setShader(null);
        rainbow.close();
    }

    private void drawOption(Canvas canvas, Paint paint, String option, float x, float y, float width, boolean selected, float alpha) {
        paint.setColor(withAlpha(0x96212121, alpha));
        canvas.drawRect(Rect.makeXYWH(x + 12.0f, y, width - 24.0f, optionHeight()), paint);
        oldTextCentered(canvas, option, x + (width - oldFont(8).measureTextWidth(option)) / 2.0f, y + optionHeight() / 2.0f, 8,
                withAlpha(selected ? ACCENT : 0xFFFFFFFF, alpha));
    }

    private void drawOldToggle(Canvas canvas, Paint paint, float x, float y, boolean enabled, float alpha) {
        paint.setColor(withAlpha(enabled ? 0xC88AB4F8 : 0xB4646464, alpha));
        canvas.drawRect(Rect.makeXYWH(x, y, 18.0f, 8.0f), paint);
        paint.setColor(withAlpha(0xFFA0C3FF, alpha));
        canvas.drawRect(Rect.makeXYWH(x + (enabled ? 10.0f : 1.0f), y - 2.0f, 7.0f, 12.0f), paint);
    }



    @Override
    public boolean mouseClicked(Click click, boolean bl) {
        float mx = (float) click.x();
        float my = (float) click.y();
        int button = click.button();
        for (int p = panels.size() - 1; p >= 0; p--) {
            CategoryState panel = panels.get(p);
            float width = panelWidth();
            float row = rowHeight();
            float y = panel.y - panel.scroll;
            if (inside(mx, my, panel.x, y, width, row)) {
                if (button == 0) {
                    panel.dragging = true;
                    panel.dragX = mx - panel.x;
                    panel.dragY = my - panel.y;
                } else if (button == 1) {
                    panel.expanded = !panel.expanded;
                }
                return true;
            }
            if (!panel.expanded) continue;
            float moduleY = y + row;
            for (ModuleState state : panel.modules) {
                float added = valuesHeight(state) * state.expand;
                if (inside(mx, my, panel.x, moduleY, width, row)) {
                    if (button == 0) state.module.toggle();
                    else if (button == 1 && hasVisibleValues(state.module)) state.expanded = !state.expanded;
                    return true;
                }
                if (state.expand > 0.01f && inside(mx, my, panel.x, moduleY + row, width, added)) {
                    clickValues(panel, state, mx, my, button, moduleY + row);
                    return true;
                }
                moduleY += row + added;
            }
        }
        focusedString = null;
        return super.mouseClicked(click, bl);
    }

    private void clickValues(CategoryState panel, ModuleState state, float mx, float my, int button, float startY) {
        float y = startY;
        for (Value value : state.module.getValues()) {
            if (!value.isVisible()) continue;
            float h = valueHeight(state, value);
            if (!inside(mx, my, panel.x, y, panelWidth(), h)) { y += h; continue; }
            float base = baseValueHeight(value);
            if (value instanceof BoolValue bool) {
                if (button == 0) bool.toggle();
            } else if (value instanceof ModeValue mode) {
                if (my < y + base && (button == 0 || button == 1)) {
                    if (!state.openModes.remove(mode)) state.openModes.add(mode);
                } else if (state.openModes.contains(mode)) {
                    int option = (int) ((my - y - base) / optionHeight());
                    if (option >= 0 && option < mode.getModes().length) {
                        mode.setValue(mode.getModes()[option]);
                        state.openModes.remove(mode);
                    }
                }
            } else if (value instanceof NumberValue number && button == 0) {
                draggingNumber = number;
                numberX = panel.x + 6.0f;
                numberWidth = panelWidth() - 12.0f;
                updateNumber(mx);
            } else if (value instanceof MultiBoolValue multi) {
                if (my < y + base && button == 1) {
                    if (!state.openMulti.remove(multi)) state.openMulti.add(multi);
                } else if (state.openMulti.contains(multi)) {
                    int option = (int) ((my - y - base) / optionHeight());
                    if (option >= 0 && option < multi.getValues().size()) multi.getValues().get(option).toggle();
                }
            } else if (value instanceof ColorValue color) {
                if (my < y + base && button == 1) {
                    if (!state.openColors.remove(color)) state.openColors.add(color);
                } else if (state.openColors.contains(color) && button == 0) {
                    float pickerX = panel.x + 5.0f;
                    float pickerY = y + base;
                    draggingColor = color;
                    draggingHue = mx >= pickerX + 70.0f;
                    colorX = pickerX;
                    colorY = pickerY;
                    updateColor(mx, my);
                }
            } else if (value instanceof StringValue string && button == 0) {
                focusedString = string;
            }
            return;
        }
    }

    @Override
    public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        float mx = (float) click.x();
        float my = (float) click.y();
        int button = click.button();
        for (CategoryState panel : panels) {
            if (panel.dragging && button == 0) {
                panel.x = mx - panel.dragX;
                panel.y = my - panel.dragY;

                panel.x = Math.max(0, Math.min(panel.x, width - panelWidth()));
                panel.y = Math.max(0, Math.min(panel.y, height - rowHeight()));
                SAVED_POS.put(panel.category, new float[]{panel.x, panel.y});
                return true;
            }
        }
        if (draggingNumber != null) { updateNumber(mx); return true; }
        if (draggingColor != null) { updateColor(mx, my); return true; }
        return super.mouseDragged(click, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(Click click) {
        for (CategoryState panel : panels) panel.dragging = false;
        if (click.button() == 0) {
            draggingNumber = null;
            draggingColor = null;
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        for (CategoryState panel : panels) {
            if (inside((float) mouseX, (float) mouseY, panel.x, panel.y, panelWidth(), height - panel.y)) {
                panel.scroll -= (float) verticalAmount * 12.0f;
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int keyCode = input.key();
        if (focusedString != null) {
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !focusedString.getValue().isEmpty()) {
                focusedString.setValue(focusedString.getValue().substring(0, focusedString.getValue().length() - 1));
            } else if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_ENTER) {
                focusedString = null;
            }
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean charTyped(CharInput input) {
        int codepoint = input.codepoint();
        if (focusedString != null && codepoint >= 32 && codepoint != 127) {
            focusedString.setValue(focusedString.getValue() + new String(Character.toChars(codepoint)));
            return true;
        }
        return super.charTyped(input);
    }



    private void updateNumber(double mouseX) {
        if (draggingNumber == null || numberWidth <= 0.0f) return;
        float ratio = clamp(((float) mouseX - numberX) / numberWidth, 0.0f, 1.0f);
        float raw = draggingNumber.getMin() + (draggingNumber.getMax() - draggingNumber.getMin()) * ratio;
        float inc = draggingNumber.getInc();
        draggingNumber.setValue(inc == 0 ? raw : Math.round(raw / inc) * inc);
    }

    private void updateColor(double mouseX, double mouseY) {
        if (draggingColor == null) return;
        if (draggingHue) {
            float hue = clamp(((float) mouseY - colorY) / 50.0f, 0, 1);
            draggingColor.setHSB(hue, draggingColor.getSaturation(), draggingColor.getBrightness());
        } else {
            float saturation = clamp(((float) mouseX - colorX) / 65.0f, 0, 1);
            float brightness = 1.0f - clamp(((float) mouseY - colorY) / 50.0f, 0, 1);
            draggingColor.setHSB(draggingColor.getHue(), saturation, brightness);
        }
    }

    private void layoutPanels() {


        float startX = 20.0f;
        float startY = 20.0f;
        float stepX = 160.0f;
        float stepY = 150.0f;
        float x = startX;
        float y = startY;
        for (CategoryState panel : panels) {
            float[] saved = SAVED_POS.get(panel.category);
            if (saved != null) {

                panel.x = Math.max(0, Math.min(saved[0], Math.max(0, width - panelWidth())));
                panel.y = Math.max(0, Math.min(saved[1], Math.max(0, height - rowHeight())));
            } else {
                if (width > 0 && x + panelWidth() > width - startX) {
                    x = startX;
                    y += stepY;
                }
                panel.x = x;
                panel.y = y;
            }
            panel.expanded = true;
            x += stepX;
        }
    }

    private float totalHeight(CategoryState panel, float delta) {
        float total = rowHeight();
        if (!panel.expanded) return total;
        for (ModuleState state : panel.modules) {
            state.expand = approach(state.expand, state.expanded ? 1.0f : 0.0f, delta, 14.0f);
            total += rowHeight() + valuesHeight(state) * state.expand;
        }
        return total;
    }

    private float valuesHeight(ModuleState state) {
        float height = 0.0f;
        for (Value value : state.module.getValues()) if (value.isVisible()) height += valueHeight(state, value);
        return height;
    }

    private float valueHeight(ModuleState state, Value value) {
        float h = baseValueHeight(value);
        if (value instanceof ModeValue mode && state.openModes.contains(mode)) h += mode.getModes().length * optionHeight();
        if (value instanceof MultiBoolValue multi && state.openMulti.contains(multi)) h += multi.getValues().size() * optionHeight();
        if (value instanceof ColorValue color && state.openColors.contains(color)) h += 50.0f;
        return h;
    }

    private float baseValueHeight(Value value) {
        return value instanceof NumberValue ? 26.0f : 20.0f;
    }

    private float panelWidth() { return 140.0f; }
    private float rowHeight() { return 20.0f; }
    private float optionHeight() { return 12.0f; }

    private static boolean hasVisibleValues(Module module) {
        return module.getValues().stream().anyMatch(Value::isVisible);
    }


    private static String zenCategoryIcon(Category category) {
        return switch (category) {
            case Combat -> Icon.SWORDS;
            case Exploits -> Icon.BUG_REPORT;
            case Move -> Icon.DIRECTIONS_RUN;
            case Player -> Icon.PERSON;
            case World -> Icon.PUBLIC;
            case Render -> Icon.PALETTE;
            case HUD -> Icon.DASHBOARD;
        };
    }



    private static Font oldFont(int size) {
        return SkiaFontManager.getFont("zen-opensans", size);
    }


    private static void oldText(Canvas canvas, String text, float x, float y, int size, int color) {
        if (text == null || text.isEmpty()) return;
        int alpha = (color >>> 24) & 0xFF;
        if (alpha <= 1) return;
        Font font = oldFont(size);
        Paint paint = new Paint();
        paint.setAntiAlias(true);
        paint.setColor((int) (alpha * 0.6f) << 24);
        canvas.drawString(text, x + 0.5f, y + 0.5f, font, paint);
        paint.setColor(color);
        canvas.drawString(text, x, y, font, paint);
        paint.close();
    }


    private static void oldTextCentered(Canvas canvas, String text, float x, float cy, int size, int color) {
        if (text == null || text.isEmpty()) return;
        Font font = oldFont(size);
        oldText(canvas, text, x, cy + font.getMetrics().getCapHeight() / 2.0f, size, color);
    }


    private static void iconText(Canvas canvas, String glyph, float x, float baseline, Font font, int color) {
        if (glyph == null || glyph.isEmpty()) return;
        int alpha = (color >>> 24) & 0xFF;
        if (alpha <= 1) return;
        Paint paint = new Paint();
        paint.setAntiAlias(true);
        paint.setColor((int) (alpha * 0.6f) << 24);
        canvas.drawString(glyph, x + 0.5f, baseline + 0.5f, font, paint);
        paint.setColor(color);
        canvas.drawString(glyph, x, baseline, font, paint);
        paint.close();
    }


    private static void drawArrow(Canvas canvas, float cx, float cy, boolean expanded, float alpha) {
        Font arrowFont = SkiaFontManager.getFont("zen-icon", 8f);
        String glyph = Icon.KEYBOARD_ARROW_DOWN;
        float glyphWidth = arrowFont.measureTextWidth(glyph);
        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(expanded ? 180f : 0f);
        iconText(canvas, glyph, -glyphWidth / 2.0f, arrowFont.getMetrics().getCapHeight() / 2.0f, arrowFont,
                withAlpha(0xFF888888, alpha));
        canvas.restore();
    }

    private void drawRightText(Canvas canvas, String text, float right, float cy, float alpha) {
        oldTextCentered(canvas, text, right - oldFont(8).measureTextWidth(text), cy, 8, withAlpha(0xFFFFFFFF, alpha));
    }



    private static float approach(float value, float target, float delta, float speed) { return target + (value - target) * (float) Math.exp(-speed * delta); }
    private static float clamp(float value, float min, float max) { return Math.max(min, Math.min(max, value)); }
    private static int withAlpha(int color, float alpha) { return (color & 0xFFFFFF) | (Math.round(((color >>> 24) & 0xFF) * clamp(alpha, 0, 1)) << 24); }
    private static boolean inside(double px, double py, float x, float y, float w, float h) { return px >= x && px <= x + w && py >= y && py <= y + h; }

    @Override
    public boolean shouldPause() {
        return false;
    }



    private final class CategoryState {
        private final Category category;
        private final int index;
        private final List<ModuleState> modules = new ArrayList<>();
        private float x;
        private float y;
        private float scroll;
        private boolean expanded = true;
        private boolean dragging;
        private float dragX;
        private float dragY;

        private CategoryState(Category category, int index) {
            this.category = category;
            this.index = index;
            for (Module module : Eastern.instance.getModuleManager().getModuleMap().values()) {
                if (module.getCategory() == category) modules.add(new ModuleState(module));
            }
        }
    }

    private static final class ModuleState {
        private final Module module;
        private final Set<ModeValue> openModes = new HashSet<>();
        private final Set<MultiBoolValue> openMulti = new HashSet<>();
        private final Set<ColorValue> openColors = new HashSet<>();
        private boolean expanded;
        private float expand;

        private ModuleState(Module module) { this.module = module; }
        private void reset() { expanded = false; expand = 0.0f; openModes.clear(); openMulti.clear(); openColors.clear(); }
    }
}
