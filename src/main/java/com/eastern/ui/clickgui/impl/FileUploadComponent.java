package com.eastern.ui.clickgui.impl;

import com.eastern.module.value.Value;
import com.eastern.ui.clickgui.SettingComponent;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Font;

import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public class FileUploadComponent extends SettingComponent<Value> {
    private float buttonX, buttonY, buttonW, buttonH;
    private String fileName = "";

    public FileUploadComponent(String name) {
        super(new Value(name, () -> true) {
            @Override public String getName() { return name; }
        });
        this.height = 24f;
    }

    @Override
    public void render(Canvas canvas, float x, float y, float w, float h, double mouseX, double mouseY, float parentProgress) {
        this.x = x;
        this.y = y;
        this.width = w;
        this.height = h;

        Font font = SkiaFontManager.getRegular(8.8f);
        if (font == null) return;

        String display = fileName.isEmpty() ? "No file" : ellipsizeMiddle(fileName, 20);
        int labelColor = SkiaRenderer.multiplyAlpha(0xFF999999, parentProgress);
        int textColor = SkiaRenderer.multiplyAlpha(0xFFEAEAEA, parentProgress);
        int fileNameColor = SkiaRenderer.multiplyAlpha(0xFFCCCCCC, parentProgress);
        int buttonColor = SkiaRenderer.multiplyAlpha(0xFF2E2E2E, parentProgress);

        float titleY = y + 8.5f;
        SkiaRenderer.drawString(canvas, setting.getName(), x + 6f, titleY, font, labelColor);

        float uploadTextWidth = font.measureTextWidth("Upload");
        buttonW = Math.max(28f, uploadTextWidth + 10f);
        buttonH = 11f;
        buttonX = x + w - 6f - buttonW;
        buttonY = y + 1.5f;

        SkiaRenderer.drawRRect(canvas, buttonX, buttonY, buttonW, buttonH, 3f, buttonColor);
        float uploadTextY = buttonY + buttonH / 2f + font.getMetrics().getCapHeight() / 2f;
        SkiaRenderer.drawCenteredString(canvas, "Upload", buttonX + buttonW / 2f, uploadTextY - font.getMetrics().getCapHeight() / 2f, font, textColor);

        float fileNameY = y + h - 4.2f;
        SkiaRenderer.drawString(canvas, display, x + 6f, fileNameY, font, fileNameColor);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return false;
        boolean insideButton = mouseX >= buttonX && mouseX <= buttonX + buttonW && mouseY >= buttonY && mouseY <= buttonY + buttonH;
        if (!insideButton) return false;

        JFileChooser chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter("All Files", "*"));
        int result = chooser.showOpenDialog(null);
        if (result == JFileChooser.APPROVE_OPTION) {
            File selected = chooser.getSelectedFile();
            if (selected != null) {
                fileName = selected.getName();
                try {
                    Path dest = new File("Eastern").toPath().resolve("uploads").resolve(selected.getName());
                    Files.createDirectories(dest.getParent());
                    Files.copy(selected.toPath(), dest, StandardCopyOption.REPLACE_EXISTING);
                } catch (Exception ignored) {}
            }
        }
        return true;
    }

    public String getFileName() { return fileName; }
    public void setFileName(String v) { fileName = v != null ? v : ""; }

    private String ellipsizeMiddle(String s, int max) {
        if (s.length() <= max) return s;
        int half = (max - 3) / 2;
        return s.substring(0, half) + "..." + s.substring(s.length() - half);
    }
}