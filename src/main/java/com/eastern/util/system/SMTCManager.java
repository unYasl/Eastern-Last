package com.eastern.util.system;

import com.eastern.Eastern;
import lombok.Getter;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Windows SMTC (System Media Transport Controls) 采集器。
 * 通过 PowerShell 调用 Windows Runtime 的 GlobalSystemMediaTransportControlsSessionManager
 * 获取当前系统媒体会话的标题、艺术家、专辑等信息。
 * 仅支持 Windows 10/11。
 */
public class SMTCManager {

    public static final SMTCManager INSTANCE = new SMTCManager();

    private static final long UPDATE_INTERVAL_MS = 1200;
    private static final long PROCESS_TIMEOUT_MS = 4000;

    private final AtomicReference<MediaInfo> info = new AtomicReference<>(MediaInfo.EMPTY);
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "Eastern-SMTC");
        t.setDaemon(true);
        return t;
    });

    private ScheduledFuture<?> future;
    private volatile boolean running;
    private volatile boolean available = true;
    private volatile String lastError;

    private SMTCManager() {
    }

    public void start() {
        if (running) return;
        running = true;
        future = scheduler.scheduleAtFixedRate(this::fetch, 0, UPDATE_INTERVAL_MS, TimeUnit.MILLISECONDS);
    }

    public void stop() {
        running = false;
        if (future != null) {
            future.cancel(false);
            future = null;
        }
    }

    public void shutdown() {
        stop();
        scheduler.shutdownNow();
    }

    public MediaInfo getInfo() {
        return info.get();
    }

    public boolean isAvailable() {
        return available;
    }

    public String getLastError() {
        return lastError;
    }

    private void fetch() {
        if (!running) return;

        try {
            ProcessBuilder pb = new ProcessBuilder(
                    "powershell.exe",
                    "-NoProfile",
                    "-NonInteractive",
                    "-ExecutionPolicy", "Bypass",
                    "-Command",
                    buildCommand()
            );
            pb.redirectErrorStream(true);

            Process process = pb.start();
            StringBuilder output = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    output.append(line).append("\n");
                }
            }

            if (!process.waitFor(PROCESS_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
                process.destroyForcibly();
                lastError = "powershell timeout";
                return;
            }

            String text = output.toString().trim();
            if (text.isEmpty()) {
                info.set(MediaInfo.EMPTY);
                lastError = "empty output";
                return;
            }

            String[] parts = text.split("\t", -1);
            if (parts.length >= 4) {
                info.set(new MediaInfo(parts[0], parts[1], parts[2], parts[3]));
                available = true;
                lastError = null;
            } else {
                info.set(MediaInfo.EMPTY);
                lastError = "unexpected format: " + text;
            }
        } catch (Exception e) {
            available = false;
            lastError = e.getClass().getSimpleName() + ": " + e.getMessage();
            Eastern.logger.debug("SMTC fetch failed: " + lastError);
        }
    }

    private String buildCommand() {
        return "[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager,Windows.Media.Control,ContentType=WindowsRuntime] | Out-Null; " +
                "$manager = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync(); " +
                "while ($manager.Status -eq 0) { Start-Sleep -Milliseconds 50 }; " +
                "$session = $manager.GetResults().GetCurrentSession(); " +
                "if ($session -eq $null) { \"`t`t`t\" | Write-Output; exit }; " +
                "$props = $session.TryGetMediaPropertiesAsync(); " +
                "while ($props.Status -eq 0) { Start-Sleep -Milliseconds 50 }; " +
                "$p = $props.GetResults(); " +
                "$title = if ($p.Title) { $p.Title } else { '' }; " +
                "$artist = if ($p.Artist) { $p.Artist } else { '' }; " +
                "$album = if ($p.AlbumTitle) { $p.AlbumTitle } else { '' }; " +
                "$subtitle = if ($p.Subtitle) { $p.Subtitle } else { '' }; " +
                "\"{0}`t{1}`t{2}`t{3}\" -f $title, $artist, $album, $subtitle | Write-Output";
    }

    @Getter
    public static class MediaInfo {

        public static final MediaInfo EMPTY = new MediaInfo("", "", "", "");

        private final String title;
        private final String artist;
        private final String album;
        private final String subtitle;

        public MediaInfo(String title, String artist, String album, String subtitle) {
            this.title = title != null ? title : "";
            this.artist = artist != null ? artist : "";
            this.album = album != null ? album : "";
            this.subtitle = subtitle != null ? subtitle : "";
        }

        public boolean isEmpty() {
            return title.isEmpty() && artist.isEmpty() && album.isEmpty() && subtitle.isEmpty();
        }

        public String getDisplayTitle() {
            if (!title.isEmpty()) return title;
            if (!subtitle.isEmpty()) return subtitle;
            return "Unknown";
        }

        public String getDisplayArtist() {
            return artist.isEmpty() ? "Unknown Artist" : artist;
        }
    }
}
