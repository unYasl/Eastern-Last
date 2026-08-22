package com.eastern.store;

import com.eastern.Eastern;
import com.eastern.module.Module;
import com.eastern.module.impl.hud.HUDModule;
import com.eastern.module.value.Value;
import com.eastern.module.value.impl.*;
import com.eastern.util.IMinecraft;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.MinecraftClient;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.FileWriter;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * 模块包安装器：下载 → MD5 校验 → 解压 → 按类型安装。
 * <p>
 * ebp 包结构（zip）：
 * - manifest.json —— { id, name, version, type }
 * - bundle.json   —— type=config：ModuleConfig 同格式 { 模块名: { enabled, key, values } }
 * - files/*       —— type=resource：资源文件（安装到 Eastern/Cache/Backgrounds/）
 */
public final class BundleManager implements IMinecraft {

    private static final Gson GSON = new Gson();
    private static final Map<String, String> INSTALLED = new HashMap<>();

    private BundleManager() {
    }

    /** 已安装记录（id → version），启动时懒加载 */
    public static synchronized Map<String, String> installed() {
        if (INSTALLED.isEmpty()) {
            loadInstalled();
        }
        return INSTALLED;
    }

    private static void loadInstalled() {
        File file = new File(StoreApi.storeDir(), "installed.json");
        if (!file.exists()) return;
        try (FileReader reader = new FileReader(file)) {
            JsonObject obj = JsonParser.parseReader(reader).getAsJsonObject();
            for (var entry : obj.entrySet()) {
                INSTALLED.put(entry.getKey(), entry.getValue().getAsString());
            }
        } catch (Exception e) {
            Eastern.logger.debug("Failed to load installed.json: {}", e.getMessage());
        }
    }

    private static synchronized void saveInstalled() {
        try (FileWriter writer = new FileWriter(new File(StoreApi.storeDir(), "installed.json"))) {
            writer.write(GSON.toJson(INSTALLED));
        } catch (Exception e) {
            Eastern.logger.debug("Failed to save installed.json: {}", e.getMessage());
        }
    }

    public static boolean isInstalled(StoreBundle bundle) {
        String ver = installed().get(bundle.getId());
        return ver != null && ver.equals(bundle.getVersion());
    }

    /**
     * 完整安装流程（异步）：下载 → 校验 → 解压 → 安装。
     *
     * @param progress 进度回调（0~1，IO 线程）
     * @param status   状态文本回调（IO 线程）
     */
    public static CompletableFuture<Boolean> install(StoreBundle bundle,
                                                     Consumer<Float> progress,
                                                     Consumer<String> status) {
        return StoreApi.download(bundle, progress)
                .thenApply(file -> {
                    // 1. MD5 校验
                    if (bundle.getMd5() != null && !bundle.getMd5().isEmpty()) {
                        status.accept("校验 MD5...");
                        String actual = md5(file);
                        if (!bundle.getMd5().equalsIgnoreCase(actual)) {
                            file.delete();
                            throw new RuntimeException("MD5 mismatch: " + actual);
                        }
                    }

                    // 2. 解压到临时目录
                    status.accept("解压...");
                    File tempDir = new File(StoreApi.cacheDir(), bundle.getId() + "_tmp");
                    if (tempDir.exists()) deleteDir(tempDir);
                    tempDir.mkdirs();
                    unzip(file, tempDir);

                    // 3. 读取 manifest 决定安装方式
                    File manifest = new File(tempDir, "manifest.json");
                    String type = bundle.isResource() ? "resource" : "config";
                    if (manifest.exists()) {
                        try (FileReader reader = new FileReader(manifest)) {
                            JsonObject obj = JsonParser.parseReader(reader).getAsJsonObject();
                            if (obj.has("type")) type = obj.get("type").getAsString();
                        } catch (Exception ignored) {
                        }
                    }

                    // 4. 安装
                    if ("resource".equalsIgnoreCase(type)) {
                        status.accept("安装资源...");
                        installResource(tempDir);
                    } else {
                        status.accept("应用配置...");
                        installConfig(new File(tempDir, "bundle.json"));
                    }

                    deleteDir(tempDir);
                    progress.accept(1f);

                    // 5. 记录
                    INSTALLED.put(bundle.getId(), bundle.getVersion());
                    saveInstalled();
                    return true;
                });
    }

    /** config 安装：bundle.json 应用到模块（ModuleConfig.deserializeModule 同格式） */
    private static void installConfig(File bundleJson) {
        if (!bundleJson.exists()) {
            throw new RuntimeException("bundle.json missing");
        }
        try (FileReader reader = new FileReader(bundleJson)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();

            for (Module module : instance.getModuleManager().getModuleMap().values()) {
                if (!root.has(module.getName())) continue;
                applyModule(module, root.getAsJsonObject(module.getName()));
            }
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("apply config: " + e.getMessage(), e);
        }
    }

    private static void applyModule(Module module, JsonObject obj) {
        if (obj.has("enabled")) {
            boolean shouldEnable = obj.get("enabled").getAsBoolean();
            if (shouldEnable != module.isEnabled()) {
                // 主线程开关模块（避免事件注册竞态）
                mc.execute(module::toggle);
            }
        }
        if (obj.has("key")) {
            module.setKey(obj.get("key").getAsInt());
        }
        if (module instanceof HUDModule hudMod) {
            if (obj.has("percentX")) {
                hudMod.setPositionRatio(obj.get("percentX").getAsFloat(), hudMod.getYRatio());
            }
            if (obj.has("percentY")) {
                hudMod.setPositionRatio(hudMod.getXRatio(), obj.get("percentY").getAsFloat());
            }
            if (obj.has("scale")) {
                hudMod.setScale(obj.get("scale").getAsFloat());
            }
        }
        if (obj.has("values")) {
            JsonObject values = obj.getAsJsonObject("values");
            for (Value value : module.getValues()) {
                if (!values.has(value.getName())) continue;
                try {
                    switch (value) {
                        case BoolValue bool -> bool.setValue(values.get(value.getName()).getAsBoolean());
                        case NumberValue num -> num.setValue(values.get(value.getName()).getAsFloat());
                        case ModeValue mode -> mode.setValue(values.get(value.getName()).getAsString());
                        case ColorValue color -> color.setValue(
                                new java.awt.Color(values.get(value.getName()).getAsInt()));
                        case MultiBoolValue multi -> {
                            var element = values.get(value.getName());
                            if (element.isJsonObject()) {
                                JsonObject multiObject = element.getAsJsonObject();
                                for (BoolValue child : multi.getValues()) {
                                    if (multiObject.has(child.getName())) {
                                        child.setValue(multiObject.get(child.getName()).getAsBoolean());
                                    }
                                }
                            }
                        }
                        default -> {
                        }
                    }
                } catch (Exception e) {
                    Eastern.logger.debug("Bundle value {} apply failed: {}",
                            value.getName(), e.getMessage());
                }
            }
        }
    }

    /** resource 安装：files/* 复制到背景目录（BackgroundManager 会自动扫描） */
    private static void installResource(File tempDir) {
        File filesDir = new File(tempDir, "files");
        if (!filesDir.exists() || filesDir.listFiles() == null) {
            throw new RuntimeException("files/ missing");
        }
        File bgDir = new File(MinecraftClient.getInstance().runDirectory,
                "Eastern/Cache/Backgrounds");
        if (!bgDir.exists()) bgDir.mkdirs();

        List<File> copied = new ArrayList<>();
        collectFiles(filesDir, copied);
        if (copied.isEmpty()) throw new RuntimeException("files/ empty");

        for (File src : copied) {
            String rel = filesDir.toURI().relativize(src.toURI()).getPath();
            File dst = new File(bgDir, rel);
            if (dst.getParentFile() != null && !dst.getParentFile().exists()) {
                dst.getParentFile().mkdirs();
            }
            try {
                Files.copy(src.toPath(), dst.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } catch (Exception e) {
                throw new RuntimeException("copy " + rel + ": " + e.getMessage(), e);
            }
        }
    }

    private static void collectFiles(File dir, List<File> out) {
        File[] children = dir.listFiles();
        if (children == null) return;
        for (File f : children) {
            if (f.isDirectory()) collectFiles(f, out);
            else out.add(f);
        }
    }

    // ========== 工具 ==========

    private static String md5(File file) {
        try {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("MD5");
            try (FileInputStream in = new FileInputStream(file)) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) digest.update(buf, 0, n);
            }
            StringBuilder sb = new StringBuilder();
            for (byte b : digest.digest()) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException("md5: " + e.getMessage(), e);
        }
    }

    private static void unzip(File zip, File destDir) {
        try (ZipInputStream zis = new ZipInputStream(new FileInputStream(zip))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                File out = new File(destDir, entry.getName());
                // zip slip 防护
                if (!out.toPath().normalize().startsWith(destDir.toPath().normalize())) {
                    continue;
                }
                if (entry.isDirectory()) {
                    out.mkdirs();
                } else {
                    if (out.getParentFile() != null && !out.getParentFile().exists()) {
                        out.getParentFile().mkdirs();
                    }
                    try (FileOutputStream fos = new FileOutputStream(out)) {
                        zis.transferTo(fos);
                    }
                }
                zis.closeEntry();
            }
        } catch (Exception e) {
            throw new RuntimeException("unzip: " + e.getMessage(), e);
        }
    }

    private static void deleteDir(File dir) {
        File[] children = dir.listFiles();
        if (children != null) {
            for (File f : children) {
                if (f.isDirectory()) deleteDir(f);
                else f.delete();
            }
        }
        dir.delete();
    }
}
