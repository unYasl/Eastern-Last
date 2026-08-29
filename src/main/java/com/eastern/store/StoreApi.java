package com.eastern.store;

import com.eastern.Eastern;
import com.google.gson.Gson;
import net.minecraft.client.MinecraftClient;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;


// 商店 HTTP 客户端：拉 bundle 列表、下载 .ebp 包到缓存目录，服务器地址存 settings.json
public final class StoreApi {

    private static final Gson GSON = new Gson();
    private static volatile String serverUrl;
    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private StoreApi() {
    }


    public static File storeDir() {
        File dir = new File(MinecraftClient.getInstance().runDirectory, Eastern.name + "/store");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }


    public static File cacheDir() {
        File dir = new File(storeDir(), "cache");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    public static synchronized String getServerUrl() {
        if (serverUrl == null) {
            serverUrl = loadServerUrl();
        }
        return serverUrl;
    }

    public static synchronized void setServerUrl(String url) {

        serverUrl = url == null ? "" : url.trim();
        if (serverUrl.endsWith("/")) {
            serverUrl = serverUrl.substring(0, serverUrl.length() - 1);
        }
        saveServerUrl(serverUrl);
    }

    private static String loadServerUrl() {
        File file = new File(storeDir(), "settings.json");
        if (file.exists()) {
            try (FileReader reader = new FileReader(file)) {
                Settings s = GSON.fromJson(reader, Settings.class);
                if (s != null && s.server != null && !s.server.isEmpty()) {
                    return s.server;
                }
            } catch (Exception ignored) {
            }
        }
        return "http://127.0.0.1:33555";
    }

    private static void saveServerUrl(String url) {
        try (FileWriter writer = new FileWriter(new File(storeDir(), "settings.json"))) {
            writer.write(GSON.toJson(new Settings(url)));
        } catch (Exception e) {
            Eastern.logger.debug("Failed to save store settings: {}", e.getMessage());
        }
    }

    private static class Settings {
        String server;

        Settings(String server) {
            this.server = server;
        }
    }




    public static CompletableFuture<List<StoreBundle>> fetchList() {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(getServerUrl() + "/api/store/list"))
                .timeout(Duration.ofSeconds(8))
                .GET()
                .build();

        return CLIENT.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    if (response.statusCode() != 200) {
                        throw new RuntimeException("HTTP " + response.statusCode());
                    }
                    StoreBundle.ListResponse parsed = GSON.fromJson(response.body(), StoreBundle.ListResponse.class);
                    if (parsed == null || parsed.data == null || parsed.data.bundles == null) {
                        throw new RuntimeException("bad response");
                    }
                    return parsed.data.bundles;
                });
    }


    public static CompletableFuture<File> download(StoreBundle bundle, Consumer<Float> progress) {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(getServerUrl() + "/api/store/download?id=" + bundle.getId()))
                .timeout(Duration.ofSeconds(60))
                .GET()
                .build();

        return CLIENT.sendAsync(request, HttpResponse.BodyHandlers.ofFile(
                        Path.of(new File(cacheDir(), bundle.getId() + ".ebp").getPath())))
                .thenApply(response -> {
                    if (response.statusCode() != 200) {
                        throw new RuntimeException("HTTP " + response.statusCode());
                    }

                    if (progress != null) progress.accept(1f);
                    return new File(cacheDir(), bundle.getId() + ".ebp");
                });
    }
}
