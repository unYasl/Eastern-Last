package com.eastern.ui.opalgui.component;

import com.eastern.Eastern;
import com.eastern.config.Config;
import com.eastern.config.ConfigManager;
import com.eastern.config.impl.ModuleConfig;
import com.eastern.ui.opalgui.OpalDraw;
import com.eastern.ui.opalgui.OpalTheme;
import com.eastern.util.Util;
import com.eastern.util.animation.anime.Animation;
import com.eastern.util.animation.anime.Easings;
import com.eastern.util.font.Icon;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Formatting;

import java.awt.*;
import java.io.File;
import java.util.ArrayList;
import java.util.List;


public final class ConfigCategoryPanel extends OpalComponent {

    private final Scroller scroller = new Scroller();
    private final int panelIndex;
    private final boolean lastPanel;

    private final List<String> configs = new ArrayList<>();
    private int selectedIndex = -1;
    private float renderScroll;

    private Animation openAnimation;
    private boolean closing;

    public ConfigCategoryPanel(int panelIndex, int panelCount) {
        this.panelIndex = panelIndex;
        this.lastPanel = panelIndex == panelCount - 1;
    }

    @Override
    public void render(int mouseX, int mouseY, float delta) {
        openAnimation.animate(closing ? 0f : 1f);

        float totalHeight = getTotalHeight();
        float openValue = openAnimation.getValue();
        float scaledHeight = MinecraftClient.getInstance().getWindow().getScaledHeight();
        float scissorHeight = Math.min(scaledHeight - y, totalHeight * openValue);
        float scrollOffset = scroller.getAnimation().getValue();
        this.renderScroll = scrollOffset;

        OpalDraw.alpha(openValue, () -> OpalDraw.scissor(x, y, width, scissorHeight, () -> {

            OpalDraw.drawRoundedRectVarying(x, y + scrollOffset, width, height, OpalTheme.radius(), OpalTheme.radius(), 0, 0,
                    OpalDraw.opacity(OpalTheme.HEADER_BG, OpalTheme.headerBgOpacity()));
            OpalDraw.text("Config", x + 5, y + scrollOffset + 13, OpalTheme.FONT_HEADER, OpalTheme.TEXT, true);
            OpalDraw.icon(Icon.FOLDER_OPEN, x + width - 15.5F, y + scrollOffset + 15, OpalTheme.ICON_HEADER, OpalTheme.TEXT);


            if (!configs.isEmpty()) {
                float listY = y + height + scrollOffset;
                float listH = configs.size() * height;
                OpalDraw.drawRect(x, listY, width, listH, OpalDraw.opacity(OpalTheme.ROW_BG, OpalTheme.rowBgOpacity()));
            }
            for (int i = 0; i < configs.size(); i++) {
                float rowY = y + height + i * height + scrollOffset;
                boolean sel = i == selectedIndex;
                boolean hov = isHovering(x, rowY, width, height, mouseX, mouseY);
                if (sel) {
                    OpalDraw.gradientRect(x, rowY, width, height,
                            OpalDraw.opacity(OpalTheme.accent(i), OpalTheme.toggleTint()),
                            OpalDraw.opacity(OpalTheme.accent(i + 1), OpalTheme.toggleTint()), 0);
                } else if (hov) {
                    OpalDraw.drawRect(x, rowY, width, height, OpalDraw.opacity(OpalTheme.TEXT, OpalTheme.hoverOpacity()));
                }
                int textColor = sel ? OpalTheme.TEXT : OpalTheme.TEXT_MUTED;
                OpalDraw.text(configs.get(i), x + 6, rowY + 12.5F, OpalTheme.FONT_ROW, textColor, sel);
            }


            float actionY = y + height + configs.size() * height + scrollOffset;
            OpalDraw.drawRoundedRectVarying(x, actionY, width, height, 0, 0, OpalTheme.radius(), OpalTheme.radius(),
                    OpalDraw.opacity(OpalTheme.ROW_BG, OpalTheme.rowBgOpacity()));
            String[] icons = {Icon.ADD, Icon.SAVE, Icon.FILE_DOWNLOAD, Icon.DELETE, Icon.FOLDER_OPEN, Icon.REFRESH};
            float slotW = width / icons.length;
            for (int k = 0; k < icons.length; k++) {
                float cx = x + slotW * (k + 0.5F);
                float cy = actionY + height / 2F;
                boolean hov = isHovering(x + slotW * k, actionY, slotW, height, mouseX, mouseY);
                OpalDraw.centeredIcon(icons[k], cx, cy, 11, hov ? OpalTheme.first() : OpalTheme.TEXT_MUTED);
            }
        }));

        scroller.onScroll(getMaxOffset(totalHeight));
    }

    @Override
    public void mouseClicked(double mouseX, double mouseY, int button) {
        float scroll = renderScroll;


        if (isHovering(x + width - 24, y + scroll, 24, height, mouseX, mouseY)) {
            openFolder();
            return;
        }


        for (int i = 0; i < configs.size(); i++) {
            float rowY = y + height + i * height + scroll;
            if (isHovering(x, rowY, width, height, mouseX, mouseY)) {
                selectedIndex = i;
                return;
            }
        }


        float actionY = y + height + configs.size() * height + scroll;
        if (isHovering(x, actionY, width, height, mouseX, mouseY)) {
            int slot = (int) ((mouseX - x) / (width / 6F));
            switch (slot) {
                case 0 -> newConfig();
                case 1 -> saveSelected();
                case 2 -> loadSelected();
                case 3 -> deleteSelected();
                case 4 -> openFolder();
                case 5 -> {
                    refresh();
                    Util.log("[Config] Refreshed");
                }
                default -> {
                }
            }
        }
    }

    @Override
    public void mouseScrolled(double mouseX, double mouseY, double verticalAmount) {
        float totalHeight = getTotalHeight();
        if (isHovering(x, y, width, totalHeight, mouseX, mouseY)) {
            scroller.addScroll(verticalAmount, getMaxOffset(totalHeight));
        }
    }

    @Override
    public void init() {
        this.openAnimation = new Animation(Easings.SINE_OUT, 100 + (panelIndex * 80L));
        this.openAnimation.setValue(0f);
        this.closing = false;
        refresh();
    }

    @Override
    public void close() {
        this.closing = true;
    }

    private float getTotalHeight() {
        return height * (configs.size() + 2);
    }

    private float getMaxOffset(float totalHeight) {
        float relativeScreenHeight = MinecraftClient.getInstance().getWindow().getScaledHeight() - y;
        float scissorHeight = Math.min(relativeScreenHeight, totalHeight * openAnimation.getValue());
        float overflowPadding = scissorHeight == relativeScreenHeight ? y : 0;
        return Math.max(0, totalHeight - scissorHeight + overflowPadding);
    }

    private void refresh() {
        configs.clear();
        configs.addAll(ConfigManager.listConfigFiles());
        Config current = Eastern.instance.getConfigManager().getCurrentProfile();
        selectedIndex = current != null ? configs.indexOf(current.getName()) : -1;
    }

    private String selectedName() {
        if (selectedIndex < 0 || selectedIndex >= configs.size()) {
            return null;
        }
        return configs.get(selectedIndex);
    }

    private void newConfig() {
        String name = "config";
        int i = 1;
        while (new File(configDir(), name + ".json").exists()) {
            name = "config-" + i++;
        }
        saveConfigAs(name);
        refresh();
        selectedIndex = configs.indexOf(name);
    }

    private void saveSelected() {
        String name = selectedName();
        if (name == null) {
            Util.log(Formatting.RED + "[Config] No config selected");
            return;
        }
        saveConfigAs(name);
    }

    private void saveConfigAs(String name) {
        Config target = Eastern.instance.getConfigManager().getConfig(name);
        if (target == null) {
            target = new ModuleConfig(name);
            Eastern.instance.getConfigManager().addConfigs(target);
        }
        target.save();
        Util.log("[Config] Saved " + Formatting.GREEN + name);
    }

    private void loadSelected() {
        String name = selectedName();
        if (name == null) {
            Util.log(Formatting.RED + "[Config] No config selected");
            return;
        }
        Config target = Eastern.instance.getConfigManager().getConfig(name);
        if (target == null) {
            target = new ModuleConfig(name);
            if (!target.getFile().isFile()) {
                Util.log(Formatting.RED + "[Config] Not found: " + name);
                return;
            }
            Eastern.instance.getConfigManager().addConfigs(target);
        }
        target.load();

        Eastern.instance.getConfigManager().setCurrentProfile(target);
        Util.log("[Config] Loaded " + Formatting.AQUA + name);
    }

    private void deleteSelected() {
        String name = selectedName();
        if (name == null) {
            Util.log(Formatting.RED + "[Config] No config selected");
            return;
        }
        if (ConfigManager.DEFAULT_CONFIG_NAME.equalsIgnoreCase(name)) {
            Util.log(Formatting.RED + "[Config] Cannot delete the default config.");
            return;
        }
        Config target = Eastern.instance.getConfigManager().getConfig(name);
        File file = target != null ? target.getFile()
                : new File(configDir(), Config.normalizeConfigName(name).toLowerCase() + ".json");
        if (file.exists() && !file.delete()) {
            Util.log(Formatting.RED + "[Config] Failed to delete " + name);
            return;
        }
        if (target != null) {
            Eastern.instance.getConfigManager().getConfigs().remove(target);
        }
        Util.log("[Config] Deleted " + Formatting.RED + name);
        refresh();
    }

    private void openFolder() {
        try {
            File dir = configDir();
            if (!dir.exists()) {
                dir.mkdirs();
            }
            Desktop.getDesktop().open(dir);
        } catch (Exception e) {
            Util.log(Formatting.RED + "[Config] Failed to open folder: " + e.getMessage());
        }
    }

    private static File configDir() {
        return new File(Eastern.name, "configs");
    }
}
