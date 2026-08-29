package com.eastern.ui.staraingui.components;

import com.eastern.Eastern;
import com.eastern.config.ConfigManager;
import com.eastern.config.impl.ModuleConfig;
import com.eastern.ui.staraingui.GlassmorphismColors;
import com.eastern.ui.staraingui.StarainColors;
import com.eastern.ui.staraingui.StarainDraw;
import com.eastern.ui.staraingui.StarainFonts;
import com.eastern.ui.staraingui.StarainIcon;
import com.eastern.util.IMinecraft;
import io.github.humbleui.skija.Font;
import net.minecraft.text.Text;

import java.awt.*;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

import static com.eastern.ui.staraingui.GlassmorphismColors.BACKGROUND;


public class ConfigPanel extends Card implements IMinecraft {

    private static final float ROW_H = 22.0f;
    private static final float ROW_GAP = 26.0f;

    private final List<String> configs = new ArrayList<>();

    private final float[] rAdd = new float[4];
    private final float[] rCloud = new float[4];
    private final float[] rGear = new float[4];
    private final float[] rRefresh = new float[4];
    private final float[] rSave = new float[4];
    private final float[] rLoad = new float[4];
    private final float[] rDelete = new float[4];
    private final float[] rFolder = new float[4];
    private final float[] rUpload = new float[4];
    private int selectedIndex = -1;
    private float listScroll = 0.0f;
    private float listX, listW, listTop, listBottom;

    public ConfigPanel(float x, float y, float width, float height) {
        super(x, y, width, height);
        setShowTitle(false);
        setShowBackground(false);
        setPadding(0.0f);
        setCornerRadius(0.0f);
        refresh();
    }

    private static void set(float[] r, float x, float y, float w, float h) {
        r[0] = x;
        r[1] = y;
        r[2] = w;
        r[3] = h;
    }

    private static boolean in(float[] r, double mx, double my) {
        return mx >= r[0] && mx <= r[0] + r[2] && my >= r[1] && my <= r[1] + r[3];
    }

    private void layout() {
        listX = x + 12.0f;
        listW = width - 24.0f;
        listTop = y + 42.0f;
        listBottom = y + height - 80.0f;

        float ts = 18.0f;
        float ty = y + 12.0f;
        set(rGear, x + width - 12.0f - ts, ty, ts, ts);
        set(rCloud, x + width - 12.0f - ts * 2 - 8.0f, ty, ts, ts);
        set(rAdd, x + width - 12.0f - ts * 3 - 16.0f, ty, ts, ts);

        float bh = 26.0f;
        float gap = 8.0f;
        float f1y = y + height - 72.0f;
        float bw = (listW - gap * 3) / 4.0f;
        set(rRefresh, listX, f1y, bw, bh);
        set(rSave, listX + (bw + gap), f1y, bw, bh);
        set(rLoad, listX + (bw + gap) * 2, f1y, bw, bh);
        set(rDelete, listX + (bw + gap) * 3, f1y, bw, bh);

        float f2y = y + height - 38.0f;
        float ww = (listW - gap) / 2.0f;
        set(rFolder, listX, f2y, ww, bh);
        set(rUpload, listX + ww + gap, f2y, ww, bh);
    }

    @Override
    public void render(int mouseX, int mouseY, float partialTick) {
        if (!isVisible()) {
            return;
        }
        layout();

        StarainDraw.drawRoundedRect(x, y, width, height, 10.0f, BACKGROUND);
        StarainDraw.drawShadow(x, y, width, height, 10.0f);

        Font titleFont = StarainFonts.getMedium(9.0f);
        float titleH = StarainDraw.getTextBounds("Configurations", titleFont).getHeight();
        StarainDraw.drawText("Configurations", x + 12.0f, y + 21.0f - titleH / 2.0f,
                GlassmorphismColors.TEXT_PRIMARY, titleFont);

        drawIconButton(rAdd, StarainIcon.ADD, mouseX, mouseY);
        drawIconButton(rCloud, StarainIcon.CLOUD_DOWNLOAD, mouseX, mouseY);
        drawIconButton(rGear, StarainIcon.SETTINGS, mouseX, mouseY);

        StarainDraw.drawRect(x + 12.0f, listTop - 6.0f, listW, 1.0f, GlassmorphismColors.BORDER_COLOR);

        float listH = listBottom - listTop;
        float total = configs.size() * ROW_GAP;
        float maxScroll = Math.max(0.0f, total - listH);
        listScroll = Math.max(0.0f, Math.min(listScroll, maxScroll));

        StarainDraw.save();
        StarainDraw.clipRect(listX - 2.0f, listTop, listW + 4.0f, listH);
        Font rowFont = StarainFonts.getRegular(7.5f);
        if (configs.isEmpty()) {
            StarainDraw.drawText("No configs", listX + 4.0f, listTop + 8.0f,
                    GlassmorphismColors.TEXT_TERTIARY, rowFont);
        } else {
            for (int i = 0; i < configs.size(); i++) {
                float rowY = listTop - listScroll + i * ROW_GAP;
                if (rowY + ROW_H < listTop || rowY > listBottom) {
                    continue;
                }
                boolean sel = i == selectedIndex;
                boolean hov = mouseX >= listX && mouseX <= listX + listW
                        && mouseY >= rowY && mouseY <= rowY + ROW_H;
                if (sel) {
                    StarainDraw.drawRoundedRect(listX, rowY, listW, ROW_H, 6.0f,
                            StarainColors.withAlpha(GlassmorphismColors.accent(), 0.85f));
                } else if (hov) {
                    StarainDraw.drawRoundedRect(listX, rowY, listW, ROW_H, 6.0f, new Color(255, 255, 255, 18));
                }
                Color textColor = sel ? GlassmorphismColors.TEXT_PRIMARY : GlassmorphismColors.TEXT_SECONDARY;
                String label = configs.get(i) + ".json";
                float labelH = StarainDraw.getTextBounds(label, rowFont).getHeight();
                StarainDraw.drawText(label, listX + 12.0f, rowY + ROW_H / 2.0f - labelH / 2.0f, textColor, rowFont);
            }
        }
        StarainDraw.restore();

        StarainDraw.drawRect(x + 12.0f, listBottom + 6.0f, listW, 1.0f, GlassmorphismColors.BORDER_COLOR);

        drawPillButton(rRefresh, StarainIcon.REFRESH, null, mouseX, mouseY);
        drawPillButton(rSave, StarainIcon.SAVE, null, mouseX, mouseY);
        drawPillButton(rLoad, StarainIcon.FILE_DOWNLOAD, null, mouseX, mouseY);
        drawPillButton(rDelete, StarainIcon.DELETE, null, mouseX, mouseY);
        drawPillButton(rFolder, StarainIcon.FOLDER, "Folder", mouseX, mouseY);
        drawPillButton(rUpload, StarainIcon.SHARE, "Upload", mouseX, mouseY);
    }

    private void drawIconButton(float[] r, String icon, int mouseX, int mouseY) {
        boolean hov = in(r, mouseX, mouseY);
        StarainDraw.drawRoundedRect(r[0], r[1], r[2], r[3], 6.0f,
                StarainColors.withAlpha(GlassmorphismColors.TEXT_PRIMARY, hov ? 0.12f : 0.05f));
        Font f = StarainFonts.getIcon(10.0f);
        float iw = StarainDraw.getTextBounds(icon, f).getWidth();
        float ih = StarainDraw.getTextBounds(icon, f).getHeight();
        StarainDraw.drawText(icon, r[0] + r[2] / 2.0f - iw / 2.0f, r[1] + r[3] / 2.0f - ih / 2.0f,
                GlassmorphismColors.TEXT_SECONDARY, f);
    }

    private void drawPillButton(float[] r, String icon, String text, int mouseX, int mouseY) {
        boolean hov = in(r, mouseX, mouseY);
        StarainDraw.drawRoundedRect(r[0], r[1], r[2], r[3], 8.0f,
                StarainColors.withAlpha(GlassmorphismColors.TEXT_PRIMARY, hov ? 0.14f : 0.07f));
        Font iconFont = StarainFonts.getIcon(11.0f);
        float cx = r[0] + r[2] / 2.0f;
        float cy = r[1] + r[3] / 2.0f;
        if (text == null) {
            float iw = StarainDraw.getTextBounds(icon, iconFont).getWidth();
            float ih = StarainDraw.getTextBounds(icon, iconFont).getHeight();
            StarainDraw.drawText(icon, cx - iw / 2.0f, cy - ih / 2.0f, GlassmorphismColors.TEXT_PRIMARY, iconFont);
        } else {
            Font textFont = StarainFonts.getRegular(7.0f);
            float iw = StarainDraw.getTextBounds(icon, iconFont).getWidth();
            float ih = StarainDraw.getTextBounds(icon, iconFont).getHeight();
            float tw = StarainDraw.getTextBounds(text, textFont).getWidth();
            float th = StarainDraw.getTextBounds(text, textFont).getHeight();
            float gap = 5.0f;
            float startX = cx - (iw + gap + tw) / 2.0f;
            StarainDraw.drawText(icon, startX, cy - ih / 2.0f, GlassmorphismColors.TEXT_PRIMARY, iconFont);
            StarainDraw.drawText(text, startX + iw + gap, cy - th / 2.0f, GlassmorphismColors.TEXT_PRIMARY, textFont);
        }
    }

    @Override
    protected boolean onMouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return false;
        }
        layout();
        if (in(rAdd, mouseX, mouseY)) {
            newConfig();
            return true;
        }
        if (in(rCloud, mouseX, mouseY) || in(rGear, mouseX, mouseY) || in(rUpload, mouseX, mouseY)) {
            chat("[Config] Cloud feature is not available yet");
            return true;
        }
        if (in(rRefresh, mouseX, mouseY)) {
            refresh();
            chat("[Config] Refreshed");
            return true;
        }
        if (in(rSave, mouseX, mouseY)) {
            saveSelected();
            return true;
        }
        if (in(rLoad, mouseX, mouseY)) {
            loadSelected();
            return true;
        }
        if (in(rDelete, mouseX, mouseY)) {
            deleteSelected();
            return true;
        }
        if (in(rFolder, mouseX, mouseY)) {
            openFolder();
            return true;
        }
        if (mouseX >= listX && mouseX <= listX + listW && mouseY >= listTop && mouseY <= listBottom) {
            int idx = (int) Math.floor((mouseY - (listTop - listScroll)) / ROW_GAP);
            if (idx >= 0 && idx < configs.size()) {
                selectedIndex = idx;
            }
            return true;
        }
        return false;
    }

    @Override
    protected boolean onMouseScrolled(double mouseX, double mouseY, double delta) {
        layout();
        if (mouseX >= listX && mouseX <= listX + listW && mouseY >= listTop && mouseY <= listBottom) {
            listScroll -= (float) delta * 20.0f;
            return true;
        }
        return false;
    }

    private void refresh() {
        configs.clear();
        configs.addAll(ConfigManager.listConfigFiles());
        ConfigManager manager = Eastern.instance.getConfigManager();
        String current = manager.getCurrentProfile() != null ? manager.getCurrentProfile().getName() : null;
        selectedIndex = current != null ? configs.indexOf(current) : -1;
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
        ConfigManager manager = Eastern.instance.getConfigManager();
        ModuleConfig config = new ModuleConfig(name);
        manager.addConfigs(config);
        config.save();
        refresh();
        selectedIndex = configs.indexOf(name);
        chat("[Config] Created " + name);
    }

    private void saveSelected() {
        String name = selectedName();
        if (name == null) {
            chat("[Config] No config selected");
            return;
        }
        ConfigManager manager = Eastern.instance.getConfigManager();
        ModuleConfig config = (ModuleConfig) manager.getConfig(name);
        if (config == null) {
            config = new ModuleConfig(name);
            manager.addConfigs(config);
        }
        config.save();
        chat("[Config] Saved " + name);
    }

    private void loadSelected() {
        String name = selectedName();
        if (name == null) {
            chat("[Config] No config selected");
            return;
        }
        ConfigManager manager = Eastern.instance.getConfigManager();
        ModuleConfig config = (ModuleConfig) manager.getConfig(name);
        if (config == null) {
            config = new ModuleConfig(name);
            if (!config.getFile().isFile()) {
                chat("[Config] Not found: " + name);
                return;
            }
            manager.addConfigs(config);
        }
        config.load();
        manager.setCurrentProfile(config);
        chat("[Config] Loaded " + name);
    }

    private void deleteSelected() {
        String name = selectedName();
        if (name == null) {
            chat("[Config] No config selected");
            return;
        }
        if (name.equalsIgnoreCase(ConfigManager.DEFAULT_CONFIG_NAME)) {
            chat("[Config] Cannot delete Default");
            return;
        }
        ConfigManager manager = Eastern.instance.getConfigManager();
        if (manager.getCurrentProfile() != null && manager.getCurrentProfile().getName().equalsIgnoreCase(name)) {
            chat("[Config] Cannot delete the active profile");
            return;
        }
        File f = new File(configDir(), name + ".json");
        if (f.delete()) {
            chat("[Config] Deleted " + name);
        } else {
            chat("[Config] Failed to delete " + name);
        }
        refresh();
    }

    private static File configDir() {
        return new File(Eastern.name, "configs");
    }

    private void openFolder() {
        try {
            File dir = configDir();
            if (!dir.exists()) {
                dir.mkdirs();
            }
            Desktop.getDesktop().open(dir);
        } catch (Exception e) {
            chat("[Config] Failed to open folder: " + e.getMessage());
        }
    }

    private void chat(String message) {
        if (mc.player != null) {
            mc.player.sendMessage(Text.of(message), false);
        }
    }
}
