package com.eastern.ui.staraingui;

import com.eastern.Eastern;
import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.module.impl.render.ClickGui;
import com.eastern.module.value.Value;
import com.eastern.ui.staraingui.components.Card;
import com.eastern.ui.staraingui.components.ConfigPanel;
import com.eastern.ui.staraingui.components.Dropdown;
import com.eastern.ui.staraingui.components.ModuleGrid;
import com.eastern.ui.staraingui.components.NavItem;
import com.eastern.ui.staraingui.components.Sidebar;
import com.eastern.util.IMinecraft;
import com.eastern.util.skia.BlurUtil;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.Surface;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;


// 整个 Starain ClickGUI 的主屏：左边侧栏选分类，中间卡片列模块，Skia 画
// Tanks Starain,JiuxianBaka
//// Skid by Yasl
public final class StarainClickGuiScreen extends Screen implements IMinecraft {
    private static final HashMap<Category, Float> categoryScrolls = new HashMap<>();
    private static final float SEARCH_BOX_HEIGHT = 22.0f;
    public static float windowX = 50.0f;
    public static float windowY = 50.0f;
    public static float windowWidth = 440.0f;
    public static float windowHeight = 310.0f;
    private static Category selectedCategory = null;
    private final List<Card> contentCards = new ArrayList<>();
    private final HashMap<Category, List<Module>> modulesByCategory = new HashMap<>();
    private final HashMap<Module, List<Value>> valuesByModule = new HashMap<>();
    private Sidebar sidebar;
    private boolean configSelected = false;
    private boolean dragging = false;
    private float dragStartX, dragStartY;
    private String searchText = "";
    private boolean searchFocused = false;

    public StarainClickGuiScreen() {
        super(Text.of("Starain"));
    }

    @Override
    protected void init() {
        windowX = 50.0f;
        windowY = 50.0f;

        ClickGui clickGui = (ClickGui) instance.getModuleManager().getModule(ClickGui.class);
        if (clickGui != null && clickGui.getLayoutData() != null && !clickGui.getLayoutData().isBlank()) {
            for (String entry : clickGui.getLayoutData().split(";")) {
                String[] kv = entry.split("=", 2);
                if (kv.length != 2 || !"STARAIN".equals(kv[0])) continue;
                String[] xy = kv[1].split(",", 2);
                if (xy.length != 2) continue;
                try {
                    float x = Float.parseFloat(xy[0].trim());
                    float y = Float.parseFloat(xy[1].trim());
                    if (Float.isFinite(x) && Float.isFinite(y)) {
                        windowX = x;
                        windowY = y;
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
        if (clickGui != null) clickGui.setEnabled(true);
        SkiaRenderer.updateSize(mc.getWindow().getFramebufferWidth(), mc.getWindow().getFramebufferHeight());

        for (Category category : Category.values()) {
            modulesByCategory.put(category, Eastern.instance.getModuleManager().getModulesByCategory(category));
        }
        for (List<Module> modules : modulesByCategory.values()) {
            for (Module module : modules) {
                valuesByModule.put(module, module.getValues());
            }
        }

        sidebar = new Sidebar(windowX, windowY, 98.0f, windowHeight);
        sidebar.setLogoText(StarainIcon.LOGO);
        sidebar.setTitle("Starain");
        sidebar.setSubtitle("打不过Zen");

        List<NavItem> categoryItems = new ArrayList<>();
        Category firstCategory = null;
        for (Category category : Category.values()) {
            if (firstCategory == null) firstCategory = category;
            NavItem item = new NavItem(0, 0, 0, 0, category.getName(), starainGlyphOf(category), (navItem) -> {
                selectedCategory = category;
                configSelected = false;
                updateContentArea();
            });
            categoryItems.add(item);
            if (selectedCategory == null) selectedCategory = firstCategory;
            if (category == selectedCategory && !configSelected) {
                item.setSelected(true);
                sidebar.setSelectedItem(item);
            }
        }

        NavItem configItem = new NavItem(0, 0, 0, 0, "Config", StarainIcon.SETTINGS, (navItem) -> {
            configSelected = true;
            selectedCategory = null;
            updateContentArea();
        });
        if (configSelected) {
            configItem.setSelected(true);
            sidebar.setSelectedItem(configItem);
        }
        categoryItems.add(configItem);
        sidebar.addSection("MODULES", categoryItems);
        updateContentArea();
    }


    private static String starainGlyphOf(Category category) {
        return switch (category) {
            case Combat -> StarainIcon.SWORDS;
            case Exploits -> StarainIcon.BUG_REPORT;
            case Move -> StarainIcon.DIRECTIONS_RUN;
            case Player -> StarainIcon.PERSON;
            case World -> StarainIcon.PUBLIC;
            case Render -> StarainIcon.VISIBILITY;
            case HUD -> StarainIcon.DASHBOARD;
        };
    }

    private void updateContentArea() {
        if (!contentCards.isEmpty() && selectedCategory != null && searchText.isEmpty()) {
            categoryScrolls.put(selectedCategory, contentCards.get(0).getScrollOffset());
        }

        contentCards.clear();

        if (!searchText.isEmpty()) {
            String query = searchText.toLowerCase();
            List<Module> matchingModules = new ArrayList<>();
            for (List<Module> categoryModules : modulesByCategory.values()) {
                for (Module module : categoryModules) {
                    if (module.getName().toLowerCase().contains(query)) {
                        matchingModules.add(module);
                    }
                }
            }
            if (!matchingModules.isEmpty()) {
                float cardWidth = windowWidth - 106.0f;
                Card containerCard = new Card(windowX + 98.0f, windowY + 36.0f, cardWidth, windowHeight - 46.0f, "Search");
                containerCard.setShowTitle(false);
                containerCard.setPadding(0.0f);
                containerCard.setCornerRadius(0.0f);
                containerCard.setShowBackground(false);
                ModuleGrid grid = new ModuleGrid(0.0f, 0.0f, cardWidth, matchingModules,
                        (module) -> valuesByModule.getOrDefault(module, Collections.emptyList()));
                containerCard.addChild(grid);
                contentCards.add(containerCard);
            }
        } else if (configSelected) {
            float cardWidth = windowWidth - 106.0f;
            ConfigPanel configPanel = new ConfigPanel(windowX + 98.0f, windowY + 36.0f, cardWidth, windowHeight - 46.0f);
            contentCards.add(configPanel);
        } else if (selectedCategory != null) {
            List<Module> modules = modulesByCategory.get(selectedCategory);
            if (modules != null && !modules.isEmpty()) {
                float cardWidth = windowWidth - 106.0f;
                Card containerCard = new Card(windowX + 98.0f, windowY + 36.0f, cardWidth, windowHeight - 46.0f, selectedCategory.name());
                containerCard.setShowTitle(false);
                containerCard.setPadding(0.0f);
                containerCard.setCornerRadius(0.0f);
                containerCard.setShowBackground(false);
                ModuleGrid grid = new ModuleGrid(0.0f, 0.0f, cardWidth, modules,
                        (module) -> valuesByModule.getOrDefault(module, Collections.emptyList()));
                containerCard.addChild(grid);

                Float savedScroll = categoryScrolls.get(selectedCategory);
                if (savedScroll != null) {
                    containerCard.setScrollOffset(savedScroll);
                }

                contentCards.add(containerCard);
            }
        }
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {

        if (mc.player != null) {
            StarainDraw.warmPlayerHead(mc.player);
        }
    }

    public void renderSkia(Canvas canvas) {
        StarainDraw.begin(canvas);
        StarainTimer.updateDelta();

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

        StarainDraw.drawShadow(windowX, windowY, windowWidth, windowHeight, 12.0f);


        StarainDraw.drawRoundedRect(windowX, windowY, windowWidth, windowHeight,
                12.0f, new Color(0, 0, 0, 90));


        float searchBoxWidth = 300.0f;
        float searchBoxX = windowX + 98.0f + 12.0f;
        float searchBoxY = windowY + 7.0f;
        StarainDraw.drawRoundedRect(searchBoxX, searchBoxY, searchBoxWidth, SEARCH_BOX_HEIGHT, 6.0f, GlassmorphismColors.BACKGROUND);
        StarainDraw.drawShadow(searchBoxX, searchBoxY, searchBoxWidth, SEARCH_BOX_HEIGHT, 6.0f);
        if (searchFocused) {
            StarainDraw.drawOutline(searchBoxX, searchBoxY, searchBoxWidth, SEARCH_BOX_HEIGHT, 6.0f, 1.0f, GlassmorphismColors.accent());
        }
        Font searchFont = StarainFonts.getRegular(7.0f);
        float textY = searchBoxY + (SEARCH_BOX_HEIGHT - searchFont.getSize()) / 2.0f;
        if (searchText.isEmpty()) {
            StarainDraw.drawText("Search...", searchBoxX + 8.0f, textY, GlassmorphismColors.TEXT_TERTIARY, searchFont);
        } else {
            StarainDraw.drawText(searchText, searchBoxX + 8.0f, textY, GlassmorphismColors.TEXT_PRIMARY, searchFont);
        }
        if (searchFocused && (System.currentTimeMillis() / 500) % 2 == 0) {
            float cursorX = searchBoxX + 8.0f + (searchText.isEmpty() ? 0 : StarainDraw.getTextBounds(searchText, searchFont).getWidth()) + 1.0f;
            StarainDraw.drawRect(cursorX, searchBoxY + 5.0f, 1.0f, SEARCH_BOX_HEIGHT - 10.0f, GlassmorphismColors.TEXT_PRIMARY);
        }


        if (sidebar != null) {
            sidebar.render(mouseX, mouseY, 1.0f);
        }


        for (Card card : contentCards) {
            card.render(mouseX, mouseY, 1.0f);
        }

        Dropdown.renderOpenMenus(mouseX, mouseY, 1.0f);


        if (mc.player != null) {
            Font font = StarainFonts.getRegular(7.0f);
            if (font != null) {

                float iconSize = 18.0f;
                float iconX = windowX + 16.0f;
                float iconY = windowY + windowHeight - iconSize - 16.0f;

                StarainDraw.drawPlayerHead(iconX, iconY, iconSize, iconSize, iconSize * 0.5f);


                String playerName = mc.player.getName().getString();
                float nameTextX = iconX + iconSize + 8.0f;
                float nameTextY = iconY + (iconSize - StarainDraw.getTextBounds(playerName, font).getHeight()) / 2.0f;
                StarainDraw.drawText(playerName, nameTextX, nameTextY,
                        GlassmorphismColors.TEXT_PRIMARY, font);
            }
        }
    }

    @Override
    public boolean mouseClicked(Click click, boolean bl) {
        double mouseX = click.x();
        double mouseY = click.y();
        int button = click.button();


        float searchBoxWidth = 300.0f;
        float searchBoxX = windowX + 98.0f + 12.0f;
        float searchBoxY = windowY + 7.0f;
        if (button == 0 && mouseX >= searchBoxX && mouseX <= searchBoxX + searchBoxWidth
                && mouseY >= searchBoxY && mouseY <= searchBoxY + SEARCH_BOX_HEIGHT) {
            searchFocused = true;
            return true;
        }


        if (button == 0 && mouseX >= windowX && mouseX <= windowX + windowWidth && mouseY >= windowY && mouseY <= windowY + 24.0f) {
            dragging = true;
            dragStartX = (float) (mouseX - windowX);
            dragStartY = (float) (mouseY - windowY);
            searchFocused = false;
            return true;
        }

        searchFocused = false;

        if (Dropdown.interceptGlobalClick(mouseX, mouseY, button)) {
            return true;
        }


        if (sidebar != null && sidebar.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        for (Card card : contentCards) {
            if (card.mouseClicked(mouseX, mouseY, button)) return true;
        }

        return false;
    }

    @Override
    public boolean mouseReleased(Click click) {
        double mouseX = click.x();
        double mouseY = click.y();
        int button = click.button();
        if (button == 0) {
            dragging = false;
        }

        if (sidebar != null) {
            sidebar.mouseReleased(mouseX, mouseY, button);
        }
        for (Card card : contentCards) {
            card.mouseReleased(mouseX, mouseY, button);
        }

        return false;
    }

    @Override
    public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        double mouseX = click.x();
        double mouseY = click.y();
        int button = click.button();
        if (dragging && button == 0) {
            windowX = (float) mouseX - dragStartX;
            windowY = (float) mouseY - dragStartY;


            if (sidebar != null) {
                sidebar.setX(windowX);
                sidebar.setY(windowY);
            }
            for (Card card : contentCards) {
                card.setX(windowX + 98.0f);
                card.setY(windowY + 36.0f);
            }
            return true;
        }

        for (Card card : contentCards) {
            if (card.mouseDragged(mouseX, mouseY, button, deltaX, deltaY)) return true;
        }

        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        for (Card card : contentCards) {
            if (card.mouseScrolled(mouseX, mouseY, verticalAmount)) return true;
        }
        return false;
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (searchFocused && input.codepoint() >= 32) {
            searchText += Character.toString(input.codepoint());
            updateContentArea();
            return true;
        }
        return super.charTyped(input);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();
        if (searchFocused) {
            if (key == GLFW.GLFW_KEY_BACKSPACE && !searchText.isEmpty()) {
                searchText = searchText.substring(0, searchText.length() - 1);
                updateContentArea();
                return true;
            }
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                if (!searchText.isEmpty()) {
                    searchText = "";
                    updateContentArea();
                } else {
                    searchFocused = false;
                }
                return true;
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public void removed() {
        ClickGui clickGui = (ClickGui) instance.getModuleManager().getModule(ClickGui.class);
        if (clickGui != null) {
            clickGui.setEnabled(false);

            String oldData = clickGui.getLayoutData();
            StringBuilder builder = new StringBuilder();
            if (oldData != null && !oldData.isBlank()) {
                for (String entry : oldData.split(";")) {
                    if (entry.isBlank() || entry.startsWith("STARAIN=")) continue;
                    if (builder.length() > 0) builder.append(';');
                    builder.append(entry);
                }
            }
            if (builder.length() > 0) builder.append(';');
            builder.append("STARAIN=").append(Math.round(windowX)).append(',').append(Math.round(windowY));
            clickGui.setLayoutData(builder.toString());
        }
        if (!contentCards.isEmpty() && selectedCategory != null) {
            categoryScrolls.put(selectedCategory, contentCards.get(0).getScrollOffset());
        }

        if (instance != null && instance.getConfigManager() != null) {
            instance.getConfigManager().saveAll();
        }
        super.removed();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
