package com.eastern.ui.navengui;

import com.eastern.Eastern;
import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.module.impl.render.ClickGui;
import com.eastern.module.value.Value;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.module.value.impl.ModeValue;
import com.eastern.module.value.impl.NumberValue;
import com.eastern.util.IMinecraft;
import com.eastern.util.font.Icon;
import com.eastern.util.misc.KeyUtil;
import com.eastern.util.skia.BlurUtil;
import com.eastern.util.skia.SkiaRenderer;
import com.eastern.ui.opalgui.OpalDraw;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Surface;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Naven GUI 主屏：单窗口三连菜单（分类→模块→右侧设置），全靠 NavenTimer 做缓动
public final class NavenClickGuiScreen extends Screen implements IMinecraft {


    private static final int ACCENT = 0xFF3662EC;

    private static final int SCROLLBAR = 0xFF3763EC;
    private static final String CLIENT_NAME = "Naven";

    private static final float ROW_HEIGHT = 25.0F;


    private static float collapsedHeight() {
        return Math.max(140.0F, 40.0F + Category.values().length * ROW_HEIGHT + 5.0F);
    }


    public static float windowX = 100.0F;
    public static float windowY = 100.0F;
    public static float windowWidth = 400.0F;
    public static float windowHeight = 250.0F;


    private final NavenTimer widthAnimation = new NavenTimer(100.0F);
    private final NavenTimer heightAnimation = new NavenTimer(140.0F);
    private final NavenTimer titleAnimation = new NavenTimer(100.0F);
    private final NavenTimer titleHoverAnimation = new NavenTimer(0.0F);
    private final NavenTimer categoryMotionY = new NavenTimer(0.0F);
    private final NavenTimer moduleValuesMotionY = new NavenTimer(0.0F);
    private final NavenTimer moduleSwapAnimation = new NavenTimer(0.0F);
    private final NavenTimer bindingAnimation = new NavenTimer(0.0F);
    private final NavenTimer moduleAlphaAnimation = new NavenTimer(0.0F);
    private final NavenTimer valuesAlphaAnimation = new NavenTimer(0.0F);
    private final Map<Category, NavenTimer> categoryXAnimation = new EnumMap<>(Category.class);
    private final Map<Category, NavenTimer> categoryYAnimation = new EnumMap<>(Category.class);
    private final Map<Module, NavenTimer> modulesAnimation = new HashMap<>();
    private final Map<Module, NavenTimer> modulesToggleAnimation = new HashMap<>();
    private final Map<Value, NavenTimer> valuesAnimation = new HashMap<>();


    private Category selectedCategory;
    private Category hoveringCategory;
    private Module selectedModule;
    private Module hoveringModule;
    private Module bindingModule;
    private List<Value> renderValues;
    private List<Module> categoryModules;
    private BoolValue hoveringBooleanValue;
    private NumberValue hoveringFloatValue;
    private NumberValue draggingFloatValue;
    private ModeValue hoveringModeValue;
    private int targetModeValueIndex;
    private boolean hoveringBack;
    private boolean entranceDone;
    private boolean clickOpenCategoryModules;
    private boolean clickDragWindow;
    private boolean clickResizeWindow;
    private boolean mouseDown;
    private final int[] dragMousePosition = {-1, -1};
    private final long[] moduleAlphaTimer = {0L};
    private final long[] valuesAlphaTimer = {0L};

    private float finalModuleHeight;
    private float finalValueHeight;
    private float minCatY;
    private float minValueY;
    private String titleDisplayName = "";
    private String bindingModuleName = "";

    public NavenClickGuiScreen() {
        super(Text.of("NavenClickGui"));
        for (Category category : Category.values()) {
            categoryXAnimation.put(category, new NavenTimer(0.0F));
            categoryYAnimation.put(category, new NavenTimer(0.0F));
        }
        List<Module> allModules = new ArrayList<>();
        for (Category category : Category.values()) {
            allModules.addAll(Eastern.instance.getModuleManager().getModulesByCategory(category));
        }
        for (Module module : allModules) {
            modulesAnimation.put(module, new NavenTimer(0.0F, 255.0F));
            modulesToggleAnimation.put(module, new NavenTimer(0.0F));
            for (Value value : module.getValues()) {
                valuesAnimation.put(value, new NavenTimer(0.0F));
            }
        }
    }



    @Override
    protected void init() {
        ClickGui clickGui = (ClickGui) instance.getModuleManager().getModule(ClickGui.class);
        if (clickGui != null) clickGui.setEnabled(true);
        SkiaRenderer.updateSize(mc.getWindow().getFramebufferWidth(), mc.getWindow().getFramebufferHeight());

        valuesAnimation.forEach((value, animation) -> {
            if (value instanceof ModeValue) {
                animation.value = 0.0F;
                animation.target = 255.0F;
            }
        });

        widthAnimation.value = 0.0F;
        heightAnimation.value = 0.0F;
        this.entranceDone = false;
    }

    @Override
    public void removed() {
        ClickGui clickGui = (ClickGui) instance.getModuleManager().getModule(ClickGui.class);
        if (clickGui != null) clickGui.setEnabled(false);

        if (instance != null && instance.getConfigManager() != null) {
            instance.getConfigManager().saveAll();
        }
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
    }



    public void renderSkia(Canvas canvas) {
        OpalDraw.begin(canvas);
        NavenTimer.updateDelta();

        float scale = (float) mc.getWindow().getScaleFactor();
        int mouseX = (int) (mc.mouse.getX() / scale);
        int mouseY = (int) (mc.mouse.getY() / scale);


        ClickGui clickGui = (ClickGui) instance.getModuleManager().getModule(ClickGui.class);
        if (clickGui != null && clickGui.isBlurEnabled()) {
            Surface surface = SkiaRenderer.getSurface();
            if (surface != null) {
                float normalized = Math.min(1f, Math.max(0f, (clickGui.getBlurRadius() - 1f) / 129f));
                float sigma = 0.9f + (float) (Math.pow(normalized, 1.28f) * 14f);
                canvas.save();
                canvas.resetMatrix();
                BlurUtil.drawBlurredBackbuffer(canvas, surface.getWidth(), surface.getHeight(), sigma, 1f);
                canvas.restore();
            }
        }

        canvas.resetMatrix();
        canvas.scale(scale, scale);

        this.hoveringModule = null;
        this.clickOpenCategoryModules = false;

        if (this.selectedCategory == null) {
            this.widthAnimation.target = 100.0F;
            this.heightAnimation.target = collapsedHeight();
        } else {
            this.widthAnimation.target = windowWidth;
            this.heightAnimation.target = windowHeight;
        }
        this.widthAnimation.update(true);
        this.heightAnimation.update(true);



        if (!this.entranceDone && this.widthAnimation.value >= this.widthAnimation.target - 0.5F) {
            this.entranceDone = true;
        }
        float bgAlpha = this.entranceDone
                ? 100 / 255.0F
                : 100 / 255.0F * clamp(this.widthAnimation.value / 100.0F, 0.0F, 1.0F);


        OpalDraw.drawRoundedRect(windowX, windowY, this.widthAnimation.value, this.heightAnimation.value, 5.0F,
                OpalDraw.opacity(0xFF000000, bgAlpha));

        renderCategories(mouseX, mouseY);
        renderTitle(mouseX, mouseY);


        OpalDraw.scissor(windowX, windowY + 20.0F,
                this.widthAnimation.value, this.heightAnimation.value - 25.0F,
                () -> {
                    renderModules(mouseX, mouseY);
                    renderValues(mouseX, mouseY);
                });

        handleFloatDragging(mouseX);
        handleWindowDragResize(mouseX, mouseY);
        renderBindingOverlay();
        renderResizeHandle();
    }




    private static void textCentered(String str, float x, float cy, float size, int argb, boolean bold) {
        OpalDraw.navenText(str, x, cy + OpalDraw.navenTextCapHeight(size) / 2.0F, size, argb);
    }

    private static void iconCentered(String glyph, float x, float cy, float size, int argb) {
        OpalDraw.icon(glyph, x, cy + OpalDraw.iconCapHeight(glyph, size) / 2.0F, size, argb);
    }

    private static void navenIconCentered(String glyph, float x, float cy, float size, int argb) {
        OpalDraw.navenIcon(glyph, x, cy + OpalDraw.navenIconCapHeight(size) / 2.0F, size, argb);
    }



    private void renderCategories(int mouseX, int mouseY) {
        for (Category value : Category.values()) {
            NavenTimer xAnimation = this.categoryXAnimation.get(value);
            NavenTimer yAnimation = this.categoryYAnimation.get(value);
            if (this.selectedCategory == null) {
                yAnimation.target = 255.0F;
            } else {
                yAnimation.target = 0.0F;
            }

            xAnimation.update(true);
            yAnimation.update(true);
            float height = value.ordinal() * ROW_HEIGHT * (yAnimation.value / 255.0F);

            float cy = windowY + 40.0F + height + 10.0F;
            if (yAnimation.target >= 4.0F && yAnimation.value > 4.0F) {
                int textArgb = OpalDraw.opacity(0xFFFFFFFF, yAnimation.value / 255.0F);
                String navenGlyph = navenGlyphOf(value);
                if (navenGlyph != null) {
                    navenIconCentered(navenGlyph, windowX + 8.0F + xAnimation.value, cy, 9.5F, textArgb);
                } else {
                    iconCentered(value.getIcon(), windowX + 8.0F + xAnimation.value, cy, 9.5F, textArgb);
                }
                textCentered(value.getName(), windowX + 25.0F + xAnimation.value, cy, 8.5F, textArgb, true);
            }

            boolean hovering = isHovering(mouseX, mouseY, windowX, windowY + 40.0F + height, windowX + 100.0F, windowY + 40.0F + height + 20.0F);
            xAnimation.target = hovering ? 5.0F : 0.0F;

            if (yAnimation.value >= 250.0F && hovering) {
                this.hoveringCategory = value;
                this.clickOpenCategoryModules = true;
            }
        }
    }


    private static String navenGlyphOf(Category category) {
        return switch (category) {
            case Combat -> Icon.NAVEN_SWORD;
            case Move -> Icon.NAVEN_RUNNING;
            case Render -> Icon.NAVEN_EYE;
            case HUD -> Icon.NAVEN_OTHER;
            default -> null;
        };
    }



    private void renderTitle(int mouseX, int mouseY) {
        this.titleAnimation.update(true);
        this.titleHoverAnimation.update(true);

        float titleCy = windowY + 12.0F;
        if (this.titleAnimation.value > 5.0F) {
            int argb = OpalDraw.opacity(0xFFFFFFFF, this.titleAnimation.value / 255.0F);
            textCentered(this.titleDisplayName, windowX + 6.0F + this.titleHoverAnimation.value, titleCy, 8.5F, argb, true);
        }

        int defaultArgb = OpalDraw.opacity(0xFFFFFFFF, (255.0F - this.titleAnimation.value) / 255.0F);
        float nameWidth = OpalDraw.navenTextWidth(CLIENT_NAME, 10.5F);
        textCentered(CLIENT_NAME, windowX + 50.0F - nameWidth / 2.0F, titleCy, 10.5F, defaultArgb, true);

        if (this.selectedCategory != null) {
            this.titleAnimation.target = 255.0F;
            this.titleDisplayName = "< " + this.selectedCategory.getName()
                    + (this.selectedModule != null ? " / " + this.selectedModule.getName() : "");
            float titleWidth = OpalDraw.textWidth(this.titleDisplayName, 8.5F, true);
            this.hoveringBack = isHovering(mouseX, mouseY,
                    windowX + 8.0F, windowY + 5.0F,
                    windowX + 5.0F + titleWidth, windowY + 25.0F);
            this.titleHoverAnimation.target = this.hoveringBack && !this.clickResizeWindow && !this.clickDragWindow ? -2.0F : 0.0F;

            if (this.categoryMotionY.target < -this.finalModuleHeight) {
                this.categoryMotionY.target = -this.finalModuleHeight;
            }
            if (this.categoryMotionY.target > 0.0F) {
                this.categoryMotionY.target = 0.0F;
            }
            this.categoryMotionY.update(true);
        } else {
            this.titleAnimation.target = 4.0F;
            this.hoveringBack = false;
        }
    }



    private void renderModules(int mouseX, int mouseY) {
        List<Module> inList = selectedCategory == null
                ? null
                : Eastern.instance.getModuleManager().getModulesByCategory(selectedCategory);
        if (inList != null) {
            this.categoryModules = inList;
            this.moduleSwapAnimation.target = 255.0F;
        } else {
            this.moduleSwapAnimation.target = 5.0F;
        }

        this.moduleSwapAnimation.update(true);
        if (inList == null && this.moduleSwapAnimation.value < 8.0F) {
            this.categoryModules = null;
        }

        if (this.categoryModules == null) {
            return;
        }

        float renderModuleHeight = 0.0F;
        this.minCatY = windowHeight - 25.0F;

        for (Module categoryModule : this.categoryModules) {
            boolean isHovering = isHoveringBound(mouseX, mouseY, windowX + 5.0F, windowY + 20.0F, 120.0F, windowHeight - 25.0F)
                    && isHoveringBound(mouseX, mouseY, windowX + 5.0F, windowY + 20.0F + renderModuleHeight + this.categoryMotionY.value, 120.0F, 25.0F)
                    && this.moduleSwapAnimation.value > 250.0F
                    && this.bindingModule == null;
            NavenTimer moduleToggleAnimation = this.modulesToggleAnimation.computeIfAbsent(categoryModule, m -> new NavenTimer(0.0F));
            moduleToggleAnimation.target = categoryModule.isEnabled() ? this.moduleSwapAnimation.value : 6.0F;
            moduleToggleAnimation.update(true);
            int alpha = (int) this.moduleSwapAnimation.value;

            float rowY = windowY + 20.0F + renderModuleHeight + this.categoryMotionY.value;
            int disabledColor = OpalDraw.opacity(0xFF191919, alpha / 255.0F);
            int enabledColor = OpalDraw.opacity(ACCENT, moduleToggleAnimation.value / 255.0F);
            OpalDraw.drawRoundedRect(windowX + 5.0F, rowY, 120.0F, 25.0F, 5.0F, disabledColor);
            OpalDraw.drawRoundedRect(windowX + 5.0F, rowY, 120.0F, 25.0F, 5.0F, enabledColor);

            NavenTimer moduleAnimation = this.modulesAnimation.computeIfAbsent(categoryModule, m -> new NavenTimer(0.0F, 255.0F));
            if (isHovering) {
                moduleAnimation.target = 150.0F;
                this.hoveringModule = categoryModule;
            } else {
                moduleAnimation.target = 5.0F;
            }
            moduleAnimation.update(true);
            int hoveringColor = OpalDraw.opacity(0xFFFFFFFF, moduleAnimation.value / 3.0F / 255.0F);
            OpalDraw.drawRoundedRect(windowX + 5.0F, rowY, 120.0F, 25.0F, 5.0F, hoveringColor);


            int textArgb = OpalDraw.opacity(0xFFFFFFFF, alpha / 255.0F);
            textCentered(categoryModule.getName(), windowX + 13.0F, rowY + 12.5F, 8.0F, textArgb, true);
            renderModuleHeight += 30.0F;
        }

        this.finalModuleHeight = renderModuleHeight + 20.0F - windowHeight;
        this.minCatY -= renderModuleHeight - 5.0F;
        float totalHeight = this.finalModuleHeight + windowHeight;
        if (totalHeight > windowHeight - 25.0F) {
            this.moduleAlphaAnimation.update(true);
            if (System.currentTimeMillis() - this.moduleAlphaTimer[0] > 1000L) {
                this.moduleAlphaAnimation.target = 0.0F;
            } else {
                this.moduleAlphaAnimation.target = 255.0F;
            }

            float viewable = windowHeight - 25.0F;
            float progress = clamp(-this.categoryMotionY.value / -this.minCatY, 0.0F, 1.0F);
            float ratio = viewable / totalHeight * viewable;
            float barHeight = Math.max(ratio, 20.0F);
            float position = progress * (viewable - barHeight);
            int barColor = OpalDraw.opacity(SCROLLBAR, this.moduleAlphaAnimation.value / 255.0F);
            OpalDraw.drawRoundedRect(windowX + 127.0F, windowY + 20.0F + position, 3.0F, barHeight, 1.5F, barColor);
        }
    }



    private void renderValues(int mouseX, int mouseY) {
        if (this.renderValues == null || this.selectedCategory == null) {
            return;
        }

        boolean isValueInBound = isHoveringBound(mouseX, mouseY, windowX + 140.0F, windowY + 20.0F, windowWidth - 155.0F, windowHeight - 25.0F);
        float motion = this.moduleValuesMotionY.value;
        if (this.moduleValuesMotionY.target < -this.finalValueHeight) {
            this.moduleValuesMotionY.target = -this.finalValueHeight;
        }
        if (this.moduleValuesMotionY.target > 0.0F) {
            this.moduleValuesMotionY.target = 0.0F;
        }
        this.moduleValuesMotionY.update(true);

        float x = 0.0F;
        float valueHeight = 0.0F;
        this.minValueY = windowHeight - 25.0F;
        this.hoveringBooleanValue = null;


        for (Value value : this.renderValues) {
            if (!(value instanceof BoolValue boolValue) || !value.isVisible()) {
                continue;
            }
            NavenTimer animation = this.valuesAnimation.computeIfAbsent(value, v -> new NavenTimer(0.0F));
            animation.target = boolValue.getValue() ? 255.0F : 0.0F;
            animation.update(true);

            float currentLength = OpalDraw.navenTextWidth(value.getName(), 8.0F) + 23.0F;
            if (x + currentLength + 20.0F > windowWidth - 155.0F) {
                x = 0.0F;
                valueHeight += 20.0F;
            }

            float chipY = windowY + valueHeight + motion + 20.0F;
            if (isValueInBound && isHoveringBound(mouseX, mouseY, windowX + 130.0F + x, chipY, currentLength, 13.0F)) {
                this.hoveringBooleanValue = boolValue;
            }

            int enabledColor = OpalDraw.opacity(ACCENT, animation.value / 255.0F);
            OpalDraw.drawRoundedRect(windowX + 140.0F + x, chipY, 12.0F, 12.0F, 2.0F, OpalDraw.opacity(0xFF000000, 150 / 255.0F));
            OpalDraw.drawRoundedRect(windowX + 142.0F + x, chipY + 2.0F, 8.0F, 8.0F, 2.0F, enabledColor);

            textCentered(value.getName(), windowX + 155.0F + x, chipY + 6.0F, 8.0F, 0xFFFFFFFF, false);
            x += currentLength;
        }

        valueHeight += 10.0F;
        this.hoveringFloatValue = null;


        for (Value value : this.renderValues) {
            if (!(value instanceof NumberValue floatValue) || !value.isVisible()) {
                continue;
            }
            NavenTimer animation = this.valuesAnimation.computeIfAbsent(value, v -> new NavenTimer(0.0F));

            float trackWidth = windowWidth - 155.0F;
            float sliderY = windowY + valueHeight + motion + 42.0F;
            if (isValueInBound && isHoveringBound(mouseX, mouseY, windowX + 140.0F, sliderY - 2.5F, trackWidth, 10.0F)) {
                this.hoveringFloatValue = floatValue;
            }


            float labelCy = windowY + valueHeight + motion + 30.0F;
            textCentered(value.getName(), windowX + 140.0F, labelCy, 8.0F, 0xFFFFFFFF, true);
            String currentValue = round2(floatValue.getValue().floatValue()) + " / " + floatValue.getMax();
            float curWidth = OpalDraw.textWidth(currentValue, 8.0F, true);
            textCentered(currentValue, windowX + windowWidth - curWidth - 15.0F, labelCy, 8.0F, 0xFFFFFFFF, true);

            float stage = (floatValue.getValue().floatValue() - floatValue.getMin()) / (floatValue.getMax() - floatValue.getMin());
            OpalDraw.drawRoundedRect(windowX + 140.0F, sliderY, trackWidth, 5.0F, 3.0F, OpalDraw.opacity(0xFF000000, 150 / 255.0F));
            animation.target = trackWidth * stage;
            animation.update(true);
            OpalDraw.drawRoundedRect(windowX + 140.0F, sliderY, animation.value, 5.0F, 3.0F, ACCENT);
            OpalDraw.drawRoundedRect(windowX + 135.0F + animation.value, sliderY - 2.5F, 10.0F, 10.0F, 5.0F, 0xFFFFFFFF);
            valueHeight += 25.0F;
        }

        this.hoveringModeValue = null;


        for (Value value : this.renderValues) {
            if (!(value instanceof ModeValue modeValue) || !value.isVisible()) {
                continue;
            }
            NavenTimer animation = this.valuesAnimation.computeIfAbsent(value, v -> new NavenTimer(0.0F));
            animation.update(true);
            textCentered(value.getName(), windowX + 140.0F, windowY + valueHeight + motion + 30.0F, 8.0F, 0xFFFFFFFF, true);
            x = 0.0F;
            valueHeight += 15.0F;

            String[] modes = modeValue.getModes();
            for (int modeIndex = 0; modeIndex < modes.length; modeIndex++) {
                String mode = modes[modeIndex];
                float currentLength = OpalDraw.navenTextWidth(mode, 8.0F) + 20.0F;
                if (x + currentLength + 20.0F > windowWidth - 155.0F) {
                    x = 0.0F;
                    valueHeight += 20.0F;
                }

                float dotY = windowY + valueHeight + motion + 27.0F;
                if (isValueInBound && isHoveringBound(mouseX, mouseY, windowX + 140.0F + x, dotY - 2.0F, currentLength, 13.0F)) {
                    this.hoveringModeValue = modeValue;
                    this.targetModeValueIndex = modeIndex;
                }

                int enabledColor = OpalDraw.opacity(ACCENT, (modeValue.is(mode) ? animation.value : 10.0F) / 255.0F);
                OpalDraw.drawRoundedRect(windowX + 140.0F + x, dotY, 10.0F, 10.0F, 5.0F, OpalDraw.opacity(0xFF000000, 150 / 255.0F));
                OpalDraw.drawRoundedRect(windowX + 141.0F + x, dotY + 1.0F, 8.0F, 8.0F, 4.0F, enabledColor);

                textCentered(mode, windowX + 152.0F + x, dotY + 5.0F, 8.0F, 0xFFFFFFFF, true);
                x += currentLength;
            }

            valueHeight += 20.0F;
        }

        this.finalValueHeight = valueHeight - windowHeight + 25.0F;
        this.minValueY -= valueHeight;
        float valTotalHeight = this.finalValueHeight + windowHeight;
        if (valTotalHeight > windowHeight - 25.0F) {
            this.valuesAlphaAnimation.update(true);
            if (System.currentTimeMillis() - this.valuesAlphaTimer[0] > 1000L) {
                this.valuesAlphaAnimation.target = 0.0F;
            } else {
                this.valuesAlphaAnimation.target = 255.0F;
            }

            float viewable = windowHeight - 25.0F;
            float progress = clamp(-this.moduleValuesMotionY.value / -this.minValueY, 0.0F, 1.0F);
            float ratio = viewable / valTotalHeight * viewable;
            float barHeight = Math.max(ratio, 20.0F);
            float position = progress * (viewable - barHeight);
            int barColor = OpalDraw.opacity(SCROLLBAR, this.valuesAlphaAnimation.value / 255.0F);
            OpalDraw.drawRoundedRect(windowX + windowWidth - 8.0F, windowY + 20.0F + position, 3.0F, barHeight, 1.5F, barColor);
        }
    }



    private void handleFloatDragging(int mouseX) {
        if (this.draggingFloatValue == null) {
            return;
        }
        float stage = (mouseX - windowX - 140.0F) / (windowWidth - 160.0F);
        float valuex = this.draggingFloatValue.getMin()
                + (this.draggingFloatValue.getMax() - this.draggingFloatValue.getMin()) * stage;
        valuex = clamp(valuex, this.draggingFloatValue.getMin(), this.draggingFloatValue.getMax());
        this.draggingFloatValue.setValue(valuex);
    }

    private void handleWindowDragResize(int mouseX, int mouseY) {
        if (this.clickDragWindow && this.mouseDown) {
            windowX += mouseX - this.dragMousePosition[0];
            windowY += mouseY - this.dragMousePosition[1];
            setDragPosition(mouseX, mouseY);
        }

        if (this.categoryModules != null && !this.hoveringBack && this.clickResizeWindow && this.mouseDown) {
            windowWidth += mouseX - this.dragMousePosition[0];
            windowHeight += mouseY - this.dragMousePosition[1];
            if (windowWidth < 500.0F) {
                windowWidth = 500.0F;
            }
            if (windowHeight < 300.0F) {
                windowHeight = 300.0F;
            }
            setDragPosition(mouseX, mouseY);

            this.widthAnimation.value = this.widthAnimation.target = windowWidth;
            this.heightAnimation.value = this.heightAnimation.target = windowHeight;
        }
    }

    private void renderBindingOverlay() {
        if (this.bindingModule != null) {
            this.bindingAnimation.target = 250.0F;
            this.bindingModuleName = this.bindingModule.getName();
        } else {
            this.bindingAnimation.target = 5.0F;
        }

        this.bindingAnimation.update(true);
        if (this.bindingAnimation.value > 6.0F) {
            int overlay = OpalDraw.opacity(0xFF000000, this.bindingAnimation.value / 2.0F / 255.0F);
            OpalDraw.drawRect(windowX, windowY, this.widthAnimation.value, this.heightAnimation.value, overlay);
            int textArgb = OpalDraw.opacity(0xFFFFFFFF, this.bindingAnimation.value / 255.0F);

            String line1 = "Press a key to bind " + this.bindingModuleName;
            String line2 = "(Press ESC to remove/cancel key bind)";
            float line1Width = OpalDraw.navenTextWidth(line1, 11.0F);
            float line2Width = OpalDraw.navenTextWidth(line2, 8.0F);
            float centerY = windowY + this.heightAnimation.value / 2.0F;

            textCentered(line1, windowX + this.widthAnimation.value / 2.0F - line1Width / 2.0F, centerY - 9.0F, 11.0F, textArgb, true);
            textCentered(line2, windowX + this.widthAnimation.value / 2.0F - line2Width / 2.0F, centerY + 9.0F, 8.0F, textArgb, true);
        }
    }

    private void renderResizeHandle() {
        if (this.selectedCategory != null) {
            int argb = OpalDraw.opacity(0xFFFFFFFF, 0.5F);

            OpalDraw.navenIcon(Icon.NAVEN_RESIZE,
                    windowX + this.widthAnimation.value - 12.0F,
                    windowY + this.heightAnimation.value - 9.0F,
                    9.0F, argb);
        }
    }



    @Override
    public boolean mouseClicked(Click click, boolean bl) {
        double mouseX = click.x();
        double mouseY = click.y();
        int mouseButton = click.button();
        if (mouseButton == 0) {
            this.mouseDown = true;
        }

        if (this.bindingModule != null && (mouseButton == 3 || mouseButton == 4)) {
            this.bindingModule.setKey(-mouseButton);
            this.bindingModule = null;
            return true;
        }

        if (mouseButton == 2) {
            if (this.hoveringModule != null) {
                this.bindingModule = this.hoveringModule;
            }
            return true;
        }

        if (this.hoveringModule != null) {
            if (mouseButton == 0) {
                this.hoveringModule.toggle();
            } else if (mouseButton == 1) {
                this.selectedModule = this.hoveringModule;
                List<Value> values = new ArrayList<>(this.hoveringModule.getValues());
                this.renderValues = values;
                this.moduleValuesMotionY.target = 0.0F;
                this.moduleValuesMotionY.value = 0.0F;
            }
        }

        if (mouseButton == 0) {
            if (this.hoveringBack && !this.clickResizeWindow && !this.clickDragWindow) {
                this.selectedCategory = null;
                this.selectedModule = null;
                this.renderValues = null;
                this.categoryModules = null;
            }

            if (this.clickOpenCategoryModules && this.hoveringCategory != null) {
                this.selectedCategory = this.hoveringCategory;
                this.categoryMotionY.value = 0.0F;
                this.categoryMotionY.target = 0.0F;
                this.moduleSwapAnimation.value = 5.0F;
                this.moduleSwapAnimation.target = 255.0F;
                this.clickOpenCategoryModules = false;
            }

            boolean doDragWindow = this.selectedCategory != null
                    ? isHovering((int) mouseX, (int) mouseY, windowX, windowY, windowX + windowWidth, windowY + 25.0F)
                    : isHovering((int) mouseX, (int) mouseY, windowX, windowY, windowX + 100.0F, windowY + 40.0F);
            if ((this.selectedCategory == null || !this.hoveringBack) && doDragWindow) {
                setDragPosition(mouseX, mouseY);
                this.clickDragWindow = true;
            }



            if (isHovering((int) mouseX, (int) mouseY,
                    windowX + this.widthAnimation.value - 14.0F, windowY + this.heightAnimation.value - 14.0F,
                    windowX + this.widthAnimation.value, windowY + this.heightAnimation.value)) {
                setDragPosition(mouseX, mouseY);
                this.clickResizeWindow = true;
            }

            if (this.hoveringBooleanValue != null) {
                this.hoveringBooleanValue.toggle();
            }

            if (this.hoveringFloatValue != null) {
                this.draggingFloatValue = this.hoveringFloatValue;
            }

            if (this.hoveringModeValue != null) {
                this.hoveringModeValue.setValue(this.hoveringModeValue.getModes()[this.targetModeValueIndex]);
                NavenTimer animation = this.valuesAnimation.get(this.hoveringModeValue);
                if (animation != null) {
                    animation.value = 0.0F;
                    animation.target = 255.0F;
                }
            }
        }

        return true;
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (click.button() == 0) {
            this.mouseDown = false;
        }

        if (this.clickResizeWindow) {
            this.clickResizeWindow = false;
            setDragPosition(-1, -1);
        }

        if (this.clickDragWindow) {
            this.clickDragWindow = false;
            setDragPosition(-1, -1);
        }

        if (this.draggingFloatValue != null) {
            this.draggingFloatValue = null;
        }

        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int keyCode = input.key();
        if (this.bindingModule != null) {
            this.bindingModule.setKey(keyCode == GLFW.GLFW_KEY_ESCAPE ? -1 : keyCode);
            this.bindingModule = null;
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (this.bindingModule == null
                && isHoveringBound((int) mouseX, (int) mouseY, windowX + 5.0F, windowY + 20.0F, 100.0F, windowHeight - 5.0F)) {
            this.categoryMotionY.target += verticalAmount * 15.0;
            this.moduleAlphaTimer[0] = System.currentTimeMillis();
        }

        if (this.renderValues != null
                && this.bindingModule == null
                && isHoveringBound((int) mouseX, (int) mouseY, windowX + 140.0F, windowY + 20.0F, windowWidth - 155.0F, windowHeight - 25.0F)) {
            this.moduleValuesMotionY.target += verticalAmount * 15.0;
            this.valuesAlphaTimer[0] = System.currentTimeMillis();
        }

        return true;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    private void setDragPosition(double x, double y) {
        setDragPosition((int) x, (int) y);
    }

    private void setDragPosition(int x, int y) {
        this.dragMousePosition[0] = x;
        this.dragMousePosition[1] = y;
    }



    private static boolean isHovering(int mouseX, int mouseY, float x1, float y1, float x2, float y2) {
        return mouseX >= x1 && mouseX < x2 && mouseY >= y1 && mouseY < y2;
    }

    private static boolean isHoveringBound(int mouseX, int mouseY, float x, float y, float width, float height) {
        return isHovering(mouseX, mouseY, x, y, x + width, y + height);
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private static float round2(float value) {
        return Math.round(value * 100.0F) / 100.0F;
    }
}
