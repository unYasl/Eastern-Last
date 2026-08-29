package com.eastern.config;

import com.eastern.Eastern;
import com.eastern.util.IMinecraft;
import lombok.Getter;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Locale;

@Getter
// 配置基类：负责名字清洗和 JSON 原子落盘（先写临时文件再改名，防止写一半损坏）
public abstract class Config implements IMinecraft {
    private static final int MAX_NAME_LENGTH = 96;
    private static final long MAX_FILE_BYTES = 4L * 1024L * 1024L;

    private final String name;
    private final File file;

    public Config(final String name) {
        final File directory = new File(Eastern.name, "configs");

        if (!directory.exists() && !directory.mkdirs()) {
            Eastern.logger.debug("Failed to create configs directory: {}", directory.getPath());
        }

        this.name = normalizeConfigName(name);
        this.file = new File(directory, this.name.toLowerCase(Locale.ROOT) + ".json");
    }

    public abstract void save();

    public abstract void load();


    protected void writeJsonUtf8(final String json) {
        Path tempFile = null;
        try {
            final Path target = this.file.toPath();
            final Path parent = target.getParent();
            if (parent == null) return;
            Files.createDirectories(parent);

            tempFile = Files.createTempFile(parent, this.file.getName() + ".", ".tmp");
            final byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            Files.write(tempFile, bytes,
                    StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);

            try {
                Files.move(tempFile, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (final AtomicMoveNotSupportedException ignored) {
                Files.move(tempFile, target, StandardCopyOption.REPLACE_EXISTING);
            }
            tempFile = null;
        } catch (final Exception exception) {
            Eastern.logger.debug("Failed to save config {}: {}", this.getName(), exception.getMessage());
        } finally {
            if (tempFile != null) {
                try {
                    Files.deleteIfExists(tempFile);
                } catch (final IOException ignored) {
                }
            }
        }
    }


    protected String readJsonUtf8() {
        if (!this.file.isFile()) return null;
        try {
            if (Files.size(this.file.toPath()) > MAX_FILE_BYTES) {
                Eastern.logger.debug("Config too large, skipping: {}", this.getName());
                return null;
            }
            return Files.readString(this.file.toPath(), StandardCharsets.UTF_8);
        } catch (final Exception exception) {
            Eastern.logger.debug("Failed to read config {}: {}", this.getName(), exception.getMessage());
            return null;
        }
    }


    public static String normalizeConfigName(final String raw) {
        String stripped = raw == null ? "" : raw.trim();
        if (stripped.length() >= 5 && stripped.regionMatches(true, stripped.length() - 5, ".json", 0, 5)) {
            stripped = stripped.substring(0, stripped.length() - 5);
        }
        if (stripped.isBlank()) return "default";

        final StringBuilder safe = new StringBuilder(Math.min(stripped.length(), MAX_NAME_LENGTH));
        for (int i = 0; i < stripped.length() && safe.length() < MAX_NAME_LENGTH; i++) {
            final char c = stripped.charAt(i);
            if (Character.isISOControl(c) || c == '/' || c == '\\' || c == ':' || c == '*'
                    || c == '?' || c == '"' || c == '<' || c == '>' || c == '|') {
                safe.append('_');
            } else {
                safe.append(c);
            }
        }


        int end = safe.length();
        if (end > 0 && Character.isHighSurrogate(safe.charAt(end - 1))) end--;
        while (end > 0 && (safe.charAt(end - 1) == ' ' || safe.charAt(end - 1) == '.')) end--;

        String result = safe.substring(0, end).trim();
        if (result.isEmpty() || result.equals(".") || result.equals("..")) return "default";


        final int dot = result.indexOf('.');
        final String base = (dot >= 0 ? result.substring(0, dot) : result).toUpperCase(Locale.ROOT);
        if (base.equals("CON") || base.equals("PRN") || base.equals("AUX") || base.equals("NUL")
                || (base.length() == 4 && base.charAt(3) >= '1' && base.charAt(3) <= '9'
                && (base.startsWith("COM") || base.startsWith("LPT")))) {
            result = "_" + result;
        }
        return result;
    }
}
