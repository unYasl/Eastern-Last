package com.eastern.ui.clickgui;

import com.eastern.module.Module;
import com.eastern.module.impl.render.ClickGui;
import com.eastern.module.value.Value;
import com.eastern.module.value.impl.*;
import com.eastern.ui.clickgui.impl.*;
import com.eastern.util.ColorUtils;
import com.eastern.util.IMinecraft;
import com.eastern.util.animation.anime.Animation;
import com.eastern.util.animation.anime.Easings;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Font;
import io.github.humbleui.types.Rect;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ModuleButton implements IMinecraft {
    private static final float SETTINGS_SPACING = 2f;
    private static final float KEYBIND_HEIGHT = 14f;
    private static final float KEYBIND_BUTTON_HEIGHT = 11f;
    private static final float KEYBIND_BUTTON_MIN_WIDTH = 20f;

    private final Module module;
    private final Animation toggleAnimation = new Animation(Easings.EXPO_OUT, 250);
    private final Animation hoverAnimation = new Animation(Easings.CUBIC_OUT, 200);
    private final Animation settingsAnimation = new Animation(Easings.EXPO_OUT, 300);
    private boolean settingsExpanded = false;
    private boolean awaitingBind = false;
    private float bindButtonX, bindButtonY, bindButtonW, bindButtonH;
    private boolean bindButtonVisible = false;
    private final List<SettingComponent<?>> components = new ArrayList<>();

    private Font moduleNameFont;
    private Font keybindFont;
    private float keybindCapHeight;
    private boolean fontsLoaded = false;

    public ModuleButton(Module module) {
        this.module = module;
        toggleAnimation.setValue(module.isEnabled() ? 1.0f : 0f);

        for (Value value : module.getValues()) {
            if (value instanceof MultiBoolValue mbv) {
                // 多选布尔组（Nitro BooleanListValue 同构）：子项展开为独立 Bool 行
                for (BoolValue b : mbv.getValues()) components.add(new BooleanComponent(b));
            } else if (value instanceof BoolValue bv) components.add(new BooleanComponent(bv));
            else if (value instanceof ModeValue mv) components.add(new ModeComponent(mv));
            else if (value instanceof NumberValue nv) components.add(new NumberComponent(nv));
            else if (value instanceof ColorValue cv) components.add(new ColorComponent(cv));
        }
    }

    private void ensureFonts() {
        if (fontsLoaded) return;
        moduleNameFont = SkiaFontManager.getRegular(10.5f);
        keybindFont = SkiaFontManager.getRegular(8.8f);
        if (keybindFont != null) keybindCapHeight = keybindFont.getMetrics().getCapHeight();
        fontsLoaded = true;
    }

    public void render(Canvas canvas, float x, float y, float w, float h,
                       double mouseX, double mouseY,
                       float parentProgress, boolean isLast,
                       int themeColor) {
        ensureFonts();

        boolean hovered = mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
        hoverAnimation.animate(hovered ? 1.0f : 0f);

        if (!settingsExpanded && settingsAnimation.getValue() <= 0.001f) {
            bindButtonVisible = false;
            awaitingBind = false;
        }

        float target = module.isEnabled() ? 1.0f : 0f;
        if (toggleAnimation.getValue() != target && !toggleAnimation.isRunning()) {
            toggleAnimation.animate(target);
        }

        int baseColor = 0xBF181818;
        int hoverOverlay = ColorUtils.applyAlpha(0xFF2A2A2A, 0.5f * hoverAnimation.getValue());

        int bgColor = SkiaRenderer.multiplyAlpha(baseColor, parentProgress);
        int finalBgColor = ColorUtils.blend(bgColor, hoverOverlay);

        int highlightColor = ColorUtils.interpolate(0x00000000, ColorUtils.applyAlpha(themeColor, 0.4f), toggleAnimation.getValue());
        highlightColor = SkiaRenderer.multiplyAlpha(highlightColor, parentProgress);

        int normalTextColor = 0xFFCCCCCC;
        int activeTextColor = 0xFFFFFFFF;
        int textColor = ColorUtils.interpolate(normalTextColor, activeTextColor, toggleAnimation.getValue());
        textColor = SkiaRenderer.multiplyAlpha(textColor, parentProgress);

        boolean settingsVisible = settingsAnimation.getValue() > 0.001f;
        boolean reallyLast = isLast && !settingsVisible;

        if (reallyLast) {
            SkiaRenderer.drawBottomRoundedSquircle(canvas, x, y, w, h, 5f, finalBgColor);
        } else {
            SkiaRenderer.drawRect(canvas, x, y, w, h, finalBgColor);
        }

        float progress = toggleAnimation.getValue();
        if (progress > 0.01f) {
            if (reallyLast) {
                SkiaRenderer.drawBottomRoundedSquircle(canvas, x, y, w, h, 5f, highlightColor);
            } else {
                SkiaRenderer.drawRect(canvas, x, y, w, h, highlightColor);
            }
        }

        if (moduleNameFont != null) {
            float textOffsetX = 8f + (2f * toggleAnimation.getValue());
            SkiaRenderer.drawString(canvas, module.getName(), x + textOffsetX, y + 11.5f + (h - 16f) / 2f, moduleNameFont, textColor);
        }

        float settingsProgress = settingsAnimation.getValue();
        if (settingsVisible) {
            float totalSettingsHeight = getSettingsContentHeight();
            float currentSettingsHeight = totalSettingsHeight * settingsProgress;

            int settingsBgColor = SkiaRenderer.multiplyAlpha(0xBF0F0F0F, parentProgress * settingsProgress);

            canvas.save();
            if (isLast) {
                SkiaRenderer.drawBottomRoundedSquircle(canvas, x, y + h, w, currentSettingsHeight, 5f, settingsBgColor);
                canvas.clipRect(Rect.makeXYWH(x, y + h, w, currentSettingsHeight));
            } else {
                SkiaRenderer.drawRect(canvas, x, y + h, w, currentSettingsHeight, settingsBgColor);
                canvas.clipRect(Rect.makeXYWH(x, y + h, w, currentSettingsHeight));
            }

            float currentY = y + h;

            for (SettingComponent<?> component : components) {
                if (!component.setting.isVisible()) continue;
                component.render(canvas, x, currentY, w, component.getHeight(), mouseX, mouseY, parentProgress * settingsProgress);
                currentY += component.getHeight() + SETTINGS_SPACING;
            }

            renderKeybindRow(canvas, x, currentY, w, KEYBIND_HEIGHT, parentProgress * settingsProgress);

            canvas.restore();
        } else {
            bindButtonVisible = false;
        }
    }

    public boolean mouseClicked(double mouseX, double mouseY, float x, float y, float w, float h, int button) {
        if (awaitingBind && !isInsideBindButton(mouseX, mouseY)) {
            awaitingBind = false;
            return true;
        }

        if (mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h) {
            if (button == 0) {
                module.toggle();
                toggleAnimation.animate(module.isEnabled() ? 1.0f : 0f);
                return true;
            } else if (button == 1) {
                settingsExpanded = !settingsExpanded;
                settingsAnimation.animate(settingsExpanded ? 1.0f : 0f);
                if (!settingsExpanded) awaitingBind = false;
                return true;
            }
        }

        if (settingsExpanded || settingsAnimation.getValue() > 0.001f) {
            float currentY = y + h;
            float maxVisibleY = y + h + (getSettingsContentHeight() * settingsAnimation.getValue());

            for (SettingComponent<?> component : components) {
                if (!component.setting.isVisible()) continue;

                if (currentY + component.getHeight() <= maxVisibleY) {
                    if (component.mouseClicked(mouseX, mouseY, button)) return true;
                }

                currentY += component.getHeight() + SETTINGS_SPACING;
            }

            if (currentY + KEYBIND_HEIGHT <= maxVisibleY) {
                if (button == 0 && isInsideBindButton(mouseX, mouseY)) {
                    awaitingBind = true;
                    return true;
                }
            }
        }
        return false;
    }

    public boolean keyPressed(KeyInput input) {
        if (!awaitingBind) {
            if (settingsAnimation.getValue() > 0.001f) {
                for (SettingComponent<?> component : components) {
                    if (!component.setting.isVisible()) continue;
                    if (component instanceof StringComponent sc && sc.keyPressed(input)) return true;
                }
            }
            return false;
        }

        int keyCode = input.key();
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            module.setKey(module instanceof ClickGui ? GLFW.GLFW_KEY_RIGHT_SHIFT : -1);
        } else if (keyCode != GLFW.GLFW_KEY_UNKNOWN) {
            module.setKey(keyCode);
        }

        awaitingBind = false;
        return true;
    }

    public boolean charTyped(CharInput input) {
        if (settingsAnimation.getValue() <= 0.001f) return false;
        for (SettingComponent<?> component : components) {
            if (!component.setting.isVisible()) continue;
            if (component instanceof StringComponent sc && sc.charTyped(input)) return true;
        }
        return false;
    }

    public boolean cancelBindByOutsideClick(double mouseX, double mouseY) {
        if (!awaitingBind) return false;
        if (isInsideBindButton(mouseX, mouseY)) return false;
        awaitingBind = false;
        return true;
    }

    public void mouseReleased(double mouseX, double mouseY, int button) {
        for (SettingComponent<?> component : components) {
            component.mouseReleased(mouseX, mouseY, button);
        }
    }

    public float getFullHeight(float baseHeight) {
        float height = baseHeight;
        if (settingsAnimation.getValue() > 0.001f) {
            height += getSettingsContentHeight() * settingsAnimation.getValue();
        }
        return height;
    }

    private float getSettingsContentHeight() {
        float contentHeight = 0f;
        for (SettingComponent<?> component : components) {
            if (!component.setting.isVisible()) continue;
            contentHeight += component.getHeight() + SETTINGS_SPACING;
        }
        contentHeight += KEYBIND_HEIGHT + SETTINGS_SPACING;
        return contentHeight;
    }

    private void renderKeybindRow(Canvas canvas, float x, float y, float w, float h, float alpha) {
        ensureFonts();
        if (keybindFont == null) {
            bindButtonVisible = false;
            return;
        }

        int labelColor = SkiaRenderer.multiplyAlpha(0xFF999999, alpha);
        float textY = y + h / 2f + keybindCapHeight / 2f;
        SkiaRenderer.drawString(canvas, "KeyBind", x + 6f, textY, keybindFont, labelColor);

        String keyText = getKeyText();
        float textWidth = keybindFont.measureTextWidth(keyText);
        float buttonWidth = Math.max(KEYBIND_BUTTON_MIN_WIDTH, textWidth + 8f);
        updateBindButtonBounds(x + w - 6f - buttonWidth, y, buttonWidth, h);

        int buttonColor = awaitingBind ? 0xFF4A3A69 : 0xFF2E2E2E;
        int displayButtonColor = SkiaRenderer.multiplyAlpha(buttonColor, alpha);
        int keyColor = SkiaRenderer.multiplyAlpha(0xFFEDEDED, alpha);

        SkiaRenderer.drawRRect(canvas, bindButtonX, bindButtonY, bindButtonW, bindButtonH, 3f, displayButtonColor);
        float keyY = bindButtonY + bindButtonH / 2f + keybindCapHeight / 2f;
        SkiaRenderer.drawCenteredString(canvas, keyText, bindButtonX + bindButtonW / 2f, keyY - keybindCapHeight / 2f, keybindFont, keyColor);

        bindButtonVisible = alpha > 0.01f;
    }

    private void updateBindButtonBounds(float x, float y, float w, float rowHeight) {
        bindButtonW = w;
        bindButtonH = KEYBIND_BUTTON_HEIGHT;
        bindButtonX = x;
        bindButtonY = y + (rowHeight - bindButtonH) / 2f;
    }

    private boolean isInsideBindButton(double mouseX, double mouseY) {
        return bindButtonVisible
                && mouseX >= bindButtonX && mouseX <= bindButtonX + bindButtonW
                && mouseY >= bindButtonY && mouseY <= bindButtonY + bindButtonH;
    }

    private String getKeyText() {
        if (awaitingBind) return "...";
        int key = module.getKey();
        if (key == -1) return "UNSET";
        return getKeyName(key);
    }

    private String getKeyName(int key) {
        String glfwName = GLFW.glfwGetKeyName(key, GLFW.glfwGetKeyScancode(key));
        if (glfwName != null && !glfwName.isBlank()) return glfwName.toUpperCase(Locale.ROOT);

        return switch (key) {
            case GLFW.GLFW_KEY_RIGHT_SHIFT -> "RSHIFT";
            case GLFW.GLFW_KEY_LEFT_SHIFT -> "LSHIFT";
            case GLFW.GLFW_KEY_RIGHT_CONTROL -> "RCTRL";
            case GLFW.GLFW_KEY_LEFT_CONTROL -> "LCTRL";
            case GLFW.GLFW_KEY_RIGHT_ALT -> "RALT";
            case GLFW.GLFW_KEY_LEFT_ALT -> "LALT";
            case GLFW.GLFW_KEY_ESCAPE -> "ESC";
            case GLFW.GLFW_KEY_ENTER -> "ENTER";
            case GLFW.GLFW_KEY_TAB -> "TAB";
            case GLFW.GLFW_KEY_BACKSPACE -> "BACK";
            case GLFW.GLFW_KEY_INSERT -> "INS";
            case GLFW.GLFW_KEY_DELETE -> "DEL";
            case GLFW.GLFW_KEY_HOME -> "HOME";
            case GLFW.GLFW_KEY_END -> "END";
            case GLFW.GLFW_KEY_PAGE_UP -> "PGUP";
            case GLFW.GLFW_KEY_PAGE_DOWN -> "PGDN";
            case GLFW.GLFW_KEY_UP -> "UP";
            case GLFW.GLFW_KEY_DOWN -> "DOWN";
            case GLFW.GLFW_KEY_LEFT -> "LEFT";
            case GLFW.GLFW_KEY_RIGHT -> "RIGHT";
            case GLFW.GLFW_KEY_SPACE -> "SPACE";
            default -> {
                if (key >= GLFW.GLFW_KEY_F1 && key <= GLFW.GLFW_KEY_F25) yield "F" + (key - GLFW.GLFW_KEY_F1 + 1);
                yield "KEY";
            }
        };
    }
}