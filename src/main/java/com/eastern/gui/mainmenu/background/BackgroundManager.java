package com.eastern.gui.mainmenu.background;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.eastern.Eastern;
import net.minecraft.client.MinecraftClient;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class BackgroundManager {
    private static final String CACHE_DIR = "Eastern/Cache";
    private static final String BG_DIR = CACHE_DIR + "/Backgrounds";
    private static final String CONFIG_FILE = CACHE_DIR + "/background.json";

    public static final File DEFAULT_BG = new File(MinecraftClient.getInstance().runDirectory, "Eastern/Background.png");

    private static String currentBackgroundPath = null;

    public static void init() {
        File bgDir = new File(MinecraftClient.getInstance().runDirectory, BG_DIR);
        if (!bgDir.exists()) bgDir.mkdirs();
        loadConfig();
    }

    public static File getCurrentBackground() {
        if (currentBackgroundPath != null && !currentBackgroundPath.isEmpty()) {
            File f = new File(currentBackgroundPath);
            if (f.exists()) return f;
        }
        return DEFAULT_BG;
    }

    public static void setCurrentBackground(File file) {
        if (file != null && file.exists()) {
            currentBackgroundPath = file.getAbsolutePath();
        } else {
            currentBackgroundPath = null;
        }
        saveConfig();
    }

    public static List<File> getAvailableBackgrounds() {
        List<File> files = new ArrayList<>();
        File dir = new File(MinecraftClient.getInstance().runDirectory, BG_DIR);
        if (dir.exists() && dir.isDirectory()) {
            File[] list = dir.listFiles((d, name) -> {
                String low = name.toLowerCase();
                return low.endsWith(".png")
                        || low.endsWith(".jpg")
                        || low.endsWith(".jpeg")
                        || low.endsWith(".mp4");
            });
            if (list != null) {
                files.addAll(Arrays.asList(list));
            }
        }
        return files;
    }

    private static void loadConfig() {
        File cfg = new File(MinecraftClient.getInstance().runDirectory, CONFIG_FILE);
        if (!cfg.exists()) return;
        try (FileReader reader = new FileReader(cfg)) {
            JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
            if (json.has("background")) {
                currentBackgroundPath = json.get("background").getAsString();
            }
        } catch (Exception e) {
            Eastern.logger.error("Failed to load background config", e);
        }
    }

    private static void saveConfig() {
        File cfg = new File(MinecraftClient.getInstance().runDirectory, CONFIG_FILE);
        JsonObject json = new JsonObject();
        json.addProperty("background", currentBackgroundPath == null ? "" : currentBackgroundPath);
        try (FileWriter writer = new FileWriter(cfg)) {
            writer.write(json.toString());
        } catch (Exception e) {
            Eastern.logger.error("Failed to save background config", e);
        }
    }

    public static File getBackgroundsDir() {
        return new File(MinecraftClient.getInstance().runDirectory, BG_DIR);
    }
}
