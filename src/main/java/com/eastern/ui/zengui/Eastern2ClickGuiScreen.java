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
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.skia.BlurUtil;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.ClipMode;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.ImageFilter;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.Shader;
import io.github.humbleui.skija.Surface;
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
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;


// Eastern2 三栏式 ClickGUI：左栏分类、中栏模块列表、右栏设置，全程 Skia 绘制


///狗屎ai创新
public final class Eastern2ClickGuiScreen extends Screen implements IMinecraft {
    private static final float WIDTH = 650.0f;
    private static final float HEIGHT = 390.0f;
    private static final float SIDEBAR = 174.0f;
    private static final float MODULES = 270.0f;
    private static final float SETTINGS = WIDTH - SIDEBAR - MODULES;
    private static final float CATEGORY_TOP = 74.0f;
    private static final float CATEGORY_HEIGHT = 32.0f;
    private static final float ROW_HEIGHT = 36.0f;

    private static final Paint SHARED_PAINT = new Paint().setAntiAlias(true);

    private Category selectedCategory = Category.Combat;
    private Module focusedModule;
    private final Set<MultiBoolValue> expandedMulti = new HashSet<>();
    private float moduleScroll;
    private float settingsScroll;
    private NumberValue draggingNumber;
    private float numberTrackX;
    private float numberTrackWidth;
    private StringValue focusedString;
    private boolean searchFocused;
    private String searchQuery = "";
    private float openProgress;
    private float categoryTransition = 1.0f;
    private float categorySlideDirection = 1.0f;
    private long lastFrame;

    public Eastern2ClickGuiScreen() {
        super(Text.of("Eastern2 ClickGUI"));
    }

    @Override
    protected void init() {
        openProgress = 0.0f;
        moduleScroll = 0.0f;
        settingsScroll = 0.0f;
        searchFocused = false;
        focusedString = null;
        draggingNumber = null;
        ensureFocusedModule();

        ClickGui clickGui = (ClickGui) instance.getModuleManager().getModule(ClickGui.class);
        if (clickGui != null) clickGui.setEnabled(true);
        SkiaRenderer.updateSize(mc.getWindow().getFramebufferWidth(), mc.getWindow().getFramebufferHeight());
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
    }



    public void renderSkia(Canvas canvas) {
        float windowScale = (float) mc.getWindow().getScaleFactor();
        float mx = (float) (mc.mouse.getX() / windowScale);
        float my = (float) (mc.mouse.getY() / windowScale);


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
        canvas.scale(windowScale, windowScale);

        long now = System.nanoTime();
        float delta = lastFrame == 0L ? 1.0f / 60.0f : Math.min(0.05f, (now - lastFrame) / 1_000_000_000.0f);
        lastFrame = now;
        openProgress = approach(openProgress, 1.0f, delta, 9.0f);
        categoryTransition = approach(categoryTransition, 1.0f, delta, 14.0f);
        if (draggingNumber != null) updateNumber(logicalX(mx));

        float alpha = 1.0f - (float) Math.pow(1.0f - openProgress, 3.0f);
        SHARED_PAINT.reset();
        SHARED_PAINT.setAntiAlias(true);
        SHARED_PAINT.setColor(withAlpha(0xB80B0F16, alpha));
        canvas.drawRect(Rect.makeXYWH(0, 0, width, height), SHARED_PAINT);

        float uiScale = uiScale();
        float originX = (width - WIDTH * uiScale) / 2.0f;
        float originY = (height - HEIGHT * uiScale) / 2.0f;
        canvas.save();
        canvas.translate(originX, originY);
        canvas.scale(uiScale, uiScale);
        float scale = 0.97f + 0.03f * alpha;
        canvas.translate(WIDTH / 2.0f, HEIGHT / 2.0f);
        canvas.scale(scale, scale);
        canvas.translate(-WIDTH / 2.0f, -HEIGHT / 2.0f);
        renderGui(canvas, logicalX(mx, originX, uiScale), logicalY(my, originY, uiScale), alpha);
        canvas.restore();
    }

    private void renderGui(Canvas canvas, float mx, float my, float alpha) {
        Paint paint = SHARED_PAINT;
        paint.reset();
        paint.setAntiAlias(true);
        paint.setColor(withAlpha(0xB0000000, alpha));
        paint.setImageFilter(ImageFilter.makeDropShadow(0, 6, 24, 16, withAlpha(0x9A000000, alpha)));
        canvas.drawRRect(RRect.makeXYWH(0, 0, WIDTH, HEIGHT, 16.0f), paint);
        paint.setImageFilter(null);
        paint.setColor(withAlpha(0xFF181D24, alpha));
        canvas.drawRRect(RRect.makeXYWH(0, 0, WIDTH, HEIGHT, 16.0f), paint);

        canvas.save();
        canvas.clipRect(Rect.makeXYWH(0, 0, WIDTH, HEIGHT), ClipMode.INTERSECT, true);
        renderSidebar(canvas, paint, mx, my, alpha);
        renderModuleList(canvas, paint, mx, my, alpha);
        renderSettings(canvas, paint, mx, my, alpha);
        canvas.restore();
    }

    private void renderSidebar(Canvas canvas, Paint paint, float mx, float my, float alpha) {
        paint.setColor(withAlpha(0xFF202832, alpha));
        canvas.drawRect(Rect.makeXYWH(0, 0, SIDEBAR, HEIGHT), paint);
        paint.setColor(withAlpha(0x803A4654, alpha));
        canvas.drawRect(Rect.makeXYWH(SIDEBAR - 1.0f, 16.0f, 1.0f, HEIGHT - 32.0f), paint);

        paint.setColor(withAlpha(0xB8245B6A, alpha));
        canvas.drawRRect(RRect.makeXYWH(13.0f, 13.0f, 30.0f, 30.0f, 10.0f), paint);
        centered(canvas, "E", 28.0f, 22.0f, 13, true, withAlpha(0xFF8BE7FF, alpha));
        text(canvas, "Eastern", 51.0f, 15.0f, 11, true, withAlpha(0xFFF7FAFD, alpha), false);
        paint.setColor(withAlpha(0x84245B6A, alpha));
        canvas.drawRRect(RRect.makeXYWH(51.0f, 29.0f, 28.0f, 13.0f, 6.5f), paint);
        centered(canvas, "Zen", 65.0f, 32.0f, 6, true, withAlpha(0xFF8BE7FF, alpha));

        paint.setColor(withAlpha(0x553A4654, alpha));
        canvas.drawRect(Rect.makeXYWH(14.0f, 61.0f, SIDEBAR - 28.0f, 1.0f), paint);
        for (int i = 0; i < Category.values().length; i++) {
            Category category = Category.values()[i];
            float y = CATEGORY_TOP + i * 37.0f;
            boolean selected = category == selectedCategory && searchQuery.isEmpty();
            boolean hovered = inside(mx, my, 8.0f, y, SIDEBAR - 16.0f, CATEGORY_HEIGHT);
            int accent = categoryColor(category);
            if (selected || hovered) {
                paint.setColor(withAlpha(selected ? mix(0xFF28313C, accent, 0.38f) : 0x66313B48, alpha));
                canvas.drawRRect(RRect.makeXYWH(8.0f, y, SIDEBAR - 16.0f, CATEGORY_HEIGHT, 9.0f), paint);
            }
            if (selected) {
                paint.setColor(withAlpha(accent, alpha));
                canvas.drawRRect(RRect.makeXYWH(12.0f, y + 8.0f, 3.0f, 16.0f, 1.5f), paint);
            }
            material(canvas, categoryIcon(category), 24.0f, y + 8.0f, 17,
                    withAlpha(selected ? accent : 0xFFABB6C2, alpha));
            text(canvas, category.getName(), 48.0f, y + 10.0f, 8, false,
                    withAlpha(selected ? 0xFFF7FAFD : 0xFFD9E1EA, alpha), false);
        }

        String username = mc.player == null ? "Player" : mc.player.getName().getString();
        paint.setColor(withAlpha(0xB028313C, alpha));
        canvas.drawRRect(RRect.makeXYWH(8.0f, HEIGHT - 48.0f, SIDEBAR - 16.0f, 36.0f, 9.0f), paint);
        text(canvas, "User", 18.0f, HEIGHT - 39.0f, 6, false, withAlpha(0xFFABB6C2, alpha), false);
        text(canvas, username, 18.0f, HEIGHT - 26.0f, 8, false, withAlpha(0xFFF7FAFD, alpha), false);
    }

    private void renderModuleList(Canvas canvas, Paint paint, float mx, float my, float alpha) {
        float x = SIDEBAR;
        paint.setColor(withAlpha(0xFF1E242C, alpha));
        canvas.drawRect(Rect.makeXYWH(x, 0, MODULES, HEIGHT), paint);
        float contentAlpha = alpha * categoryTransition;
        float contentSlide = (1.0f - categoryTransition) * 18.0f * categorySlideDirection;
        canvas.save();
        canvas.translate(contentSlide, 0.0f);
        int accent = categoryColor(selectedCategory);
        material(canvas, categoryIcon(selectedCategory), x + 14.0f, 15.0f, 17, withAlpha(accent, contentAlpha));
        text(canvas, searchQuery.isEmpty() ? selectedCategory.getName() : "Search", x + 38.0f, 16.0f, 11, true,
                withAlpha(0xFFF7FAFD, contentAlpha), false);
        String count = modulesForView().size() + " modules";
        text(canvas, count, x + MODULES - 16.0f - font(6, false).measureTextWidth(count), 20.0f, 6, false,
                withAlpha(0xFFAAB4C0, contentAlpha), false);
        paint.setColor(withAlpha(0x553A4654, contentAlpha));
        canvas.drawRect(Rect.makeXYWH(x + 12.0f, 42.0f, MODULES - 24.0f, 1.0f), paint);

        float searchY = 56.0f;
        paint.setColor(withAlpha(0xFF28313C, contentAlpha));
        canvas.drawRRect(RRect.makeXYWH(x + 12.0f, searchY, MODULES - 24.0f, 28.0f, 8.0f), paint);
        if (searchFocused) {
            paint.setColor(withAlpha(accent, contentAlpha * 0.26f));
            canvas.drawRRect(RRect.makeXYWH(x + 11.5f, searchY - .5f, MODULES - 23.0f, 29.0f, 8.5f), paint);
        }
        String query = searchQuery.isEmpty() && !searchFocused ? "Search modules" : searchQuery;
        material(canvas, "\uE8B6", x + 21.0f, searchY + 7.0f, 16, withAlpha(0xFFAAB4C0, contentAlpha));
        text(canvas, query, x + 40.0f, searchY + 9.0f, 8, false,
                withAlpha(searchQuery.isEmpty() ? 0xFF747F8C : 0xFFF7FAFD, contentAlpha), false);

        float top = 104.0f;
        float visible = HEIGHT - top - 12.0f;
        List<Module> modules = modulesForView();
        moduleScroll = clamp(moduleScroll, 0.0f, Math.max(0.0f, modules.size() * 41.0f - visible));
        canvas.save();
        canvas.clipRect(Rect.makeXYWH(x, top, MODULES, visible), ClipMode.INTERSECT, true);
        for (int i = 0; i < modules.size(); i++) {
            Module module = modules.get(i);
            float y = top + i * 41.0f - moduleScroll;
            boolean hovered = inside(mx, my, x + 12.0f, y, MODULES - 24.0f, ROW_HEIGHT);
            boolean focused = module == focusedModule;
            int fill = module.isEnabled() ? mix(0xFF28313C, accent, 0.34f) : 0xFF28313C;
            paint.setColor(withAlpha(hovered || focused ? mix(fill, 0xFF3B4654, .3f) : fill,
                    contentAlpha * (module.isEnabled() ? .88f : .62f)));
            canvas.drawRRect(RRect.makeXYWH(x + 12.0f, y, MODULES - 24.0f, ROW_HEIGHT, 8.0f), paint);
            paint.setColor(withAlpha(module.isEnabled() ? accent : 0xFF747F8C, contentAlpha));
            canvas.drawRRect(RRect.makeXYWH(x + 20.0f, y + 15.0f, 6.0f, 6.0f, 3.0f), paint);
            text(canvas, module.getName(), x + 36.0f, y + 12.0f, 8, module.isEnabled(),
                    withAlpha(module.isEnabled() ? 0xFFF7FAFD : 0xFFD9E1EA, contentAlpha), false);
            text(canvas, module.isEnabled() ? "ON" : "OFF", x + MODULES - 42.0f, y + 12.0f, 6, true,
                    withAlpha(module.isEnabled() ? accent : 0xFF747F8C, contentAlpha), false);
        }
        canvas.restore();
        drawScrollbar(canvas, paint, x + MODULES - 5.0f, top, visible, modules.size() * 41.0f, moduleScroll, contentAlpha, accent);
        canvas.restore();
    }

    private void renderSettings(Canvas canvas, Paint paint, float mx, float my, float alpha) {
        float x = SIDEBAR + MODULES;
        paint.setColor(withAlpha(0xFF28313C, alpha));
        canvas.drawRect(Rect.makeXYWH(x, 0, SETTINGS, HEIGHT), paint);
        paint.setColor(withAlpha(0x803A4654, alpha));
        canvas.drawRect(Rect.makeXYWH(x, 12.0f, 1.0f, HEIGHT - 24.0f), paint);
        if (focusedModule == null) {
            centered(canvas, "Select a module", x + SETTINGS / 2.0f, HEIGHT / 2.0f, 8, false,
                    withAlpha(0xFFAAB4C0, alpha));
            return;
        }

        int accent = categoryColor(selectedCategory);
        paint.setColor(withAlpha(focusedModule.isEnabled() ? mix(0xFF313B48, accent, .32f) : 0xFF313B48, alpha));
        canvas.drawRRect(RRect.makeXYWH(x + 12.0f, 12.0f, SETTINGS - 24.0f, 50.0f, 12.0f), paint);
        text(canvas, focusedModule.getName(), x + 22.0f, 22.0f, 9, true, withAlpha(0xFFF7FAFD, alpha), false);
        text(canvas, focusedModule.isEnabled() ? "Enabled" : "Disabled", x + 22.0f, 39.0f, 7, false,
                withAlpha(focusedModule.isEnabled() ? accent : 0xFFAAB4C0, alpha), false);
        drawToggle(canvas, paint, x + SETTINGS - 48.0f, 29.0f, focusedModule.isEnabled(), alpha, accent);

        float top = 76.0f;
        float visible = HEIGHT - top - 12.0f;
        float content = settingsContentHeight();
        settingsScroll = clamp(settingsScroll, 0.0f, Math.max(0.0f, content - visible));
        canvas.save();
        canvas.clipRect(Rect.makeXYWH(x, top, SETTINGS, visible), ClipMode.INTERSECT, true);
        float y = top - settingsScroll;
        for (Value value : focusedModule.getValues()) {
            if (!value.isVisible()) continue;
            renderValue(canvas, paint, value, x + 14.0f, y, SETTINGS - 28.0f, alpha, accent);
            y += valueHeight(value);
        }
        canvas.restore();
        drawScrollbar(canvas, paint, x + SETTINGS - 5.0f, top, visible, content, settingsScroll, alpha, accent);
    }

    private void renderValue(Canvas canvas, Paint paint, Value value, float x, float y, float width, float alpha, int accent) {
        paint.setColor(withAlpha(0x80313B48, alpha));
        canvas.drawRRect(RRect.makeXYWH(x, y + 2.0f, width, valueHeight(value) - 4.0f, 8.0f), paint);
        text(canvas, value.getName(), x + 9.0f, y + 11.0f, 7, false, withAlpha(0xFFD9E1EA, alpha), false);
        if (value instanceof BoolValue bool) {
            drawToggle(canvas, paint, x + width - 37.0f, y + 9.0f, bool.getValue(), alpha, accent);
        } else if (value instanceof ModeValue mode) {
            paint.setColor(withAlpha(0xFF3B4654, alpha));
            canvas.drawRRect(RRect.makeXYWH(x + 8.0f, y + 23.0f, width - 16.0f, 18.0f, 6.0f), paint);
            text(canvas, mode.getValue(), x + 14.0f, y + 28.0f, 7, false, withAlpha(0xFFF7FAFD, alpha), false);
        } else if (value instanceof NumberValue number) {
            String display = String.format(Locale.US, "%.2f", number.getValue());
            text(canvas, display, x + width - 9.0f - font(7, true).measureTextWidth(display), y + 11.0f, 7, true,
                    withAlpha(0xFFF7FAFD, alpha), false);
            float trackY = y + 28.0f;
            float progress = (number.getValue() - number.getMin()) / (number.getMax() - number.getMin());
            paint.setColor(withAlpha(0xFF3B4654, alpha));
            canvas.drawRRect(RRect.makeXYWH(x + 9.0f, trackY, width - 18.0f, 4.0f, 2.0f), paint);
            paint.setColor(withAlpha(accent, alpha));
            canvas.drawRRect(RRect.makeXYWH(x + 9.0f, trackY, (width - 18.0f) * progress, 4.0f, 2.0f), paint);
            canvas.drawCircle(x + 9.0f + (width - 18.0f) * progress, trackY + 2.0f, 3.5f, paint);
        } else if (value instanceof MultiBoolValue multi) {
            boolean expanded = expandedMulti.contains(multi);
            text(canvas, expanded ? "-" : "+", x + width - 18.0f, y + 10.0f, 9, true, withAlpha(0xFFAAB4C0, alpha), false);
            if (expanded) {
                float childY = y + 28.0f;
                for (BoolValue child : multi.getValues()) {
                    text(canvas, child.getName(), x + 16.0f, childY + 6.0f, 7, false, withAlpha(0xFFAAB4C0, alpha), false);
                    drawToggle(canvas, paint, x + width - 37.0f, childY + 3.0f, child.getValue(), alpha, accent);
                    childY += 24.0f;
                }
            }
        } else if (value instanceof ColorValue color) {
            float barX = x + 9.0f;
            Shader shader = Shader.makeLinearGradient(barX, y + 25.0f, barX + width - 44.0f, y + 25.0f,
                    new int[]{0xFFFF0000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF, 0xFF0000FF, 0xFFFF00FF, 0xFFFF0000});
            paint.setShader(shader);
            canvas.drawRRect(RRect.makeXYWH(barX, y + 22.0f, width - 44.0f, 10.0f, 5.0f), paint);
            paint.setShader(null);
            shader.close();
            paint.setColor(withAlpha(color.getValue().getRGB(), alpha));
            canvas.drawRRect(RRect.makeXYWH(x + width - 26.0f, y + 19.0f, 17.0f, 16.0f, 5.0f), paint);
        } else if (value instanceof StringValue string) {
            paint.setColor(withAlpha(focusedString == string ? 0xFF3B4654 : 0xFF28313C, alpha));
            canvas.drawRRect(RRect.makeXYWH(x + 9.0f, y + 23.0f, width - 18.0f, 18.0f, 6.0f), paint);
            String display = string.getValue();
            while (!display.isEmpty() && font(7, false).measureTextWidth(display) > width - 32.0f)
                display = display.substring(1);
            text(canvas, display, x + 14.0f, y + 28.0f, 7, false, withAlpha(0xFFF7FAFD, alpha), false);
        }
    }



    @Override
    public boolean mouseClicked(Click click, boolean bl) {
        float mx = logicalX(click.x());
        float my = logicalY(click.y());
        int button = click.button();
        if (inside(mx, my, SIDEBAR + 12.0f, 56.0f, MODULES - 24.0f, 28.0f)) {
            searchFocused = true;
            focusedString = null;
            return true;
        }
        searchFocused = false;
        for (int i = 0; i < Category.values().length; i++) {
            if (inside(mx, my, 8.0f, CATEGORY_TOP + i * 37.0f, SIDEBAR - 16.0f, CATEGORY_HEIGHT)) {
                Category nextCategory = Category.values()[i];
                categorySlideDirection = nextCategory.ordinal() >= selectedCategory.ordinal() ? 1.0f : -1.0f;
                selectedCategory = nextCategory;
                categoryTransition = 0.0f;
                searchQuery = "";
                moduleScroll = 0.0f;
                settingsScroll = 0.0f;
                ensureFocusedModule();
                return true;
            }
        }
        if (inside(mx, my, SIDEBAR + 12.0f, 104.0f, MODULES - 24.0f, HEIGHT - 116.0f)) {
            float y = 104.0f - moduleScroll;
            for (Module module : modulesForView()) {
                if (inside(mx, my, SIDEBAR + 12.0f, y, MODULES - 24.0f, ROW_HEIGHT)) {
                    if (button == 0) module.toggle();
                    else {
                        focusedModule = module;
                        settingsScroll = 0.0f;
                        focusedString = null;
                    }
                    return true;
                }
                y += 41.0f;
            }
        }
        if (focusedModule != null && inside(mx, my, SIDEBAR + MODULES, 0, SETTINGS, HEIGHT)) {
            if (inside(mx, my, WIDTH - 52.0f, 23.0f, 30.0f, 28.0f)) {
                focusedModule.toggle();
                return true;
            }
            clickSetting(mx, my, button);
            return true;
        }
        focusedString = null;
        return super.mouseClicked(click, bl);
    }

    private void clickSetting(float mx, float my, int button) {
        float y = 76.0f - settingsScroll;
        float x = SIDEBAR + MODULES + 14.0f;
        float width = SETTINGS - 28.0f;
        for (Value value : focusedModule.getValues()) {
            if (!value.isVisible()) continue;
            float height = valueHeight(value);
            if (inside(mx, my, x, y, width, height)) {
                if (value instanceof BoolValue bool && button == 0) bool.toggle();
                else if (value instanceof ModeValue mode) cycleMode(mode, button == 1);
                else if (value instanceof NumberValue number && button == 0) {
                    draggingNumber = number;
                    numberTrackX = x + 9.0f;
                    numberTrackWidth = width - 18.0f;
                    updateNumber(mx);
                } else if (value instanceof MultiBoolValue multi) {
                    if (my < y + 28.0f) {
                        if (!expandedMulti.remove(multi)) expandedMulti.add(multi);
                    } else if (expandedMulti.contains(multi)) {
                        int child = (int) ((my - y - 28.0f) / 24.0f);
                        if (child >= 0 && child < multi.getValues().size()) multi.getValues().get(child).toggle();
                    }
                } else if (value instanceof ColorValue color && button == 0 && my >= y + 18.0f) {
                    color.setHSB(clamp((mx - (x + 9.0f)) / (width - 44.0f), 0, 1), color.getSaturation(), color.getBrightness());
                } else if (value instanceof StringValue string && button == 0) {
                    focusedString = string;
                }
                return;
            }
            y += height;
        }
    }

    private void cycleMode(ModeValue mode, boolean backwards) {
        String[] modes = mode.getModes();
        if (modes.length == 0) return;
        int index = 0;
        for (int i = 0; i < modes.length; i++) if (modes[i].equals(mode.getValue())) index = i;
        mode.setValue(modes[(index + (backwards ? modes.length - 1 : 1)) % modes.length]);
    }

    @Override
    public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        if (click.button() == 0 && draggingNumber != null) {
            updateNumber(logicalX(click.x()));
            return true;
        }
        return super.mouseDragged(click, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (click.button() == 0) draggingNumber = null;
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        float mx = logicalX(mouseX);
        float my = logicalY(mouseY);
        if (inside(mx, my, SIDEBAR, 0, MODULES, HEIGHT)) {
            moduleScroll -= (float) verticalAmount * 18.0f;
            return true;
        }
        if (inside(mx, my, SIDEBAR + MODULES, 0, SETTINGS, HEIGHT)) {
            settingsScroll -= (float) verticalAmount * 18.0f;
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int keyCode = input.key();
        if (searchFocused) {
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !searchQuery.isEmpty())
                searchQuery = searchQuery.substring(0, searchQuery.length() - 1);
            else if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_ENTER) searchFocused = false;
            ensureFocusedModule();
            return true;
        }
        if (focusedString != null) {
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !focusedString.getValue().isEmpty()) {
                focusedString.setValue(focusedString.getValue().substring(0, focusedString.getValue().length() - 1));
            } else if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_ENTER) focusedString = null;
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean charTyped(CharInput input) {
        int codepoint = input.codepoint();
        if (codepoint < 32 || codepoint == 127) return super.charTyped(input);
        String chr = new String(Character.toChars(codepoint));
        if (searchFocused) {
            searchQuery += chr;
            moduleScroll = 0.0f;
            ensureFocusedModule();
            return true;
        }
        if (focusedString != null) {
            focusedString.setValue(focusedString.getValue() + chr);
            return true;
        }
        return super.charTyped(input);
    }



    private void ensureFocusedModule() {
        List<Module> modules = modulesForView();
        if (focusedModule == null || !modules.contains(focusedModule))
            focusedModule = modules.stream().findFirst().orElse(null);
    }

    private List<Module> modulesForView() {
        List<Module> modules = new ArrayList<>();
        String query = searchQuery.toLowerCase(Locale.ROOT);
        for (Module module : Eastern.instance.getModuleManager().getModuleMap().values()) {
            if (query.isEmpty() ? module.getCategory() == selectedCategory
                    : module.getName().toLowerCase(Locale.ROOT).contains(query)) {
                modules.add(module);
            }
        }
        return modules;
    }

    private float settingsContentHeight() {
        if (focusedModule == null) return 0.0f;
        float height = 0.0f;
        for (Value value : focusedModule.getValues()) if (value.isVisible()) height += valueHeight(value);
        return height;
    }

    private float valueHeight(Value value) {
        if (value instanceof NumberValue || value instanceof ModeValue || value instanceof ColorValue || value instanceof StringValue)
            return 48.0f;
        if (value instanceof MultiBoolValue multi)
            return 32.0f + (expandedMulti.contains(multi) ? multi.getValues().size() * 24.0f : 0.0f);
        return 32.0f;
    }

    private void updateNumber(float mouseX) {
        if (draggingNumber == null) return;
        float ratio = clamp((mouseX - numberTrackX) / numberTrackWidth, 0, 1);
        float raw = draggingNumber.getMin() + (draggingNumber.getMax() - draggingNumber.getMin()) * ratio;
        float increment = draggingNumber.getInc();
        draggingNumber.setValue(increment == 0 ? raw : Math.round(raw / increment) * increment);
    }



    private void drawToggle(Canvas canvas, Paint paint, float x, float y, boolean enabled, float alpha, int accent) {
        paint.setColor(withAlpha(enabled ? accent : 0xFF4B5968, alpha));
        canvas.drawRRect(RRect.makeXYWH(x, y, 28.0f, 15.0f, 7.5f), paint);
        paint.setColor(withAlpha(enabled ? 0xFF071521 : 0xFFD9E1EA, alpha));
        canvas.drawCircle(x + (enabled ? 20.0f : 8.0f), y + 7.5f, enabled ? 5.0f : 4.5f, paint);
    }

    private void drawScrollbar(Canvas canvas, Paint paint, float x, float y, float visible, float content, float scroll, float alpha, int accent) {
        if (content <= visible || content <= 0) return;
        float thumb = Math.max(18.0f, visible * visible / content);
        float thumbY = y + (visible - thumb) * scroll / (content - visible);
        paint.setColor(withAlpha(0x333B4654, alpha));
        canvas.drawRRect(RRect.makeXYWH(x, y, 3.0f, visible, 1.5f), paint);
        paint.setColor(withAlpha(accent, alpha * .7f));
        canvas.drawRRect(RRect.makeXYWH(x, thumbY, 3.0f, thumb, 1.5f), paint);
    }



    private float uiScale() {
        float maxWidth = Math.max(.5f, (width - 24.0f) / WIDTH);
        float maxHeight = Math.max(.5f, (height - 24.0f) / HEIGHT);
        return Math.min(1.0f, Math.min(maxWidth, maxHeight));
    }

    private float logicalX(double x) {
        float uiScale = uiScale();
        float originX = (width - WIDTH * uiScale) / 2.0f;
        return ((float) x - originX) / uiScale;
    }

    private float logicalY(double y) {
        float uiScale = uiScale();
        float originY = (height - HEIGHT * uiScale) / 2.0f;
        return ((float) y - originY) / uiScale;
    }

    private static float logicalX(float x, float originX, float uiScale) { return (x - originX) / uiScale; }
    private static float logicalY(float y, float originY, float uiScale) { return (y - originY) / uiScale; }


    private static int categoryColor(Category category) {
        return switch (category) {
            case Combat -> 0xFFFF8A96;
            case Exploits -> 0xFFFFD875;
            case Move -> 0xFF8BE7FF;
            case Player -> 0xFF96F0B7;
            case World -> 0xFF77EAD8;
            case Render -> 0xFFD4B5FF;
            case HUD -> 0xFFFFB38A;
        };
    }


    private static String categoryIcon(Category category) {
        return switch (category) {
            case Combat -> "\uE074";
            case Exploits -> "\uE868";
            case Move -> "\uE511";
            case Player -> "\uE7FD";
            case World -> "\uE80B";
            case Render -> "\uE8F4";
            case HUD -> "\uE871";
        };
    }



    private static boolean inside(float px, float py, float x, float y, float width, float height) { return px >= x && px <= x + width && py >= y && py <= y + height; }
    private static float clamp(float value, float min, float max) { return Math.max(min, Math.min(max, value)); }
    private static float approach(float value, float target, float delta, float speed) { return target + (value - target) * (float) Math.exp(-speed * delta); }
    private static int withAlpha(int color, float alpha) { return (color & 0xFFFFFF) | (Math.round(((color >>> 24) & 0xFF) * clamp(alpha, 0, 1)) << 24); }
    private static int mix(int from, int to, float amount) { return ((int) (((from >>> 24) & 0xFF) * (1 - amount) + ((to >>> 24) & 0xFF) * amount) << 24) | ((int) (((from >>> 16) & 0xFF) * (1 - amount) + ((to >>> 16) & 0xFF) * amount) << 16) | ((int) (((from >>> 8) & 0xFF) * (1 - amount) + ((to >>> 8) & 0xFF) * amount) << 8) | (int) ((from & 0xFF) * (1 - amount) + (to & 0xFF) * amount); }



    private static Font font(int size, boolean bold) {
        return SkiaFontManager.getFont(bold ? "eastern2-misans-bold" : "eastern2-misans", size);
    }

    private static void material(Canvas canvas, String icon, float x, float y, int size, int color) {
        Font font = SkiaFontManager.getFont("eastern2-material", size);

        try {
            short[] glyphs = font.getStringGlyphs(icon);
            if (glyphs == null || glyphs.length == 0 || glyphs[0] == 0) {
                font = SkiaFontManager.getFont("opalIcon", size);
            }
        } catch (Exception ignored) {
            font = SkiaFontManager.getFont("opalIcon", size);
        }
        Paint paint = new Paint();
        paint.setAntiAlias(true);
        paint.setColor(color);
        canvas.drawString(icon, x, y, font, paint);
        paint.close();
    }

    private static void text(Canvas canvas, String text, float x, float y, int size, boolean bold, int color, boolean shadow) {
        if (text == null || text.isEmpty()) return;
        Font font = font(size, bold);
        Paint paint = new Paint();
        paint.setAntiAlias(true);
        if (shadow) {
            paint.setColor((int) (((color >>> 24) & 0xFF) * 0.6f) << 24);
            canvas.drawString(text, x + 0.5f, y + 0.5f, font, paint);
        }
        paint.setColor(color);
        canvas.drawString(text, x, y, font, paint);
        paint.close();
    }

    private static void centered(Canvas canvas, String text, float x, float y, int size, boolean bold, int color) {
        text(canvas, text, x - font(size, bold).measureTextWidth(text) / 2.0f, y, size, bold, color, false);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
