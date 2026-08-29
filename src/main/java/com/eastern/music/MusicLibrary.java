package com.eastern.music;

import com.eastern.Eastern;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.humbleui.skija.Image;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;


// 网易云音乐的 API 封装（走第三方代理服务）：搜索/歌单/播放地址/二维码登录/cookie 维护/封面缓存
public final class MusicLibrary {


    public record Song(String id, String title, String artist, String coverUrl, long durationMs) {}

    public enum LoadState { IDLE, LOADING, ERROR }

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private static final Gson GSON = new Gson();


    private static final String REAL_IP = "116.25.146.177";


    private static final Map<String, Image> COVER_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, CompletableFuture<?>> COVER_PENDING = new ConcurrentHashMap<>();

    private MusicLibrary() {}


    public static String resolve(String base, String path) {
        if (base == null || base.isBlank()) return null;
        String b = base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
        return b + (path.startsWith("/") ? path : "/" + path);
    }

    private static HttpRequest get(String url) {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(10))
                .header("User-Agent", "EasternClient");
        if (!cookieJar.isEmpty()) b.header("Cookie", cookieJar);
        return b.GET().build();
    }




    private static volatile String cookieJar = "";

    public static String cookieHeader() { return cookieJar; }

    public static void clearCookie() { cookieJar = ""; }


    public static void mergeCookie(String raw) {
        if (raw == null || raw.isBlank()) return;
        Map<String, String> jar = new LinkedHashMap<>();
        for (String kv : cookieJar.split(";")) {
            int i = kv.indexOf('=');
            if (i > 0) jar.put(kv.substring(0, i).trim(), kv.substring(i + 1));
        }
        for (String part : raw.split(";")) {
            String kv = part.trim();
            int i = kv.indexOf('=');
            if (i > 0 && !kv.substring(0, i).isBlank()) jar.put(kv.substring(0, i), kv.substring(i + 1));
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : jar.entrySet()) {
            if (sb.length() > 0) sb.append("; ");
            sb.append(e.getKey()).append('=').append(e.getValue());
        }
        cookieJar = sb.toString();
    }


    private static void captureCookies(HttpResponse<String> resp) {
        List<String> sets = resp.headers().map().get("set-cookie");
        if (sets == null || sets.isEmpty()) return;
        mergeCookie(String.join("; ", sets));
    }


    public static CompletableFuture<String> qrKey(String baseUrl) {
        String url = resolve(baseUrl, "/login/qr/key?timestamp=" + System.currentTimeMillis() + "&realIP=" + REAL_IP);
        return getString(url).thenApply(body -> {
            JsonObject root = GSON.fromJson(body, JsonObject.class);
            return root.getAsJsonObject("data").get("unikey").getAsString();
        });
    }


    public static CompletableFuture<String> qrImage(String baseUrl, String key) {
        String url = resolve(baseUrl, "/login/qr/create?key=" + key + "&qrimg=true&timestamp="
                + System.currentTimeMillis() + "&realIP=" + REAL_IP);
        return getString(url).thenApply(body -> {
            JsonObject root = GSON.fromJson(body, JsonObject.class);
            JsonObject data = root.getAsJsonObject("data");
            return data != null && data.has("qrimg") ? data.get("qrimg").getAsString() : null;
        });
    }


    public record QrCheck(int code, String cookie) {}

    public static CompletableFuture<QrCheck> qrCheck(String baseUrl, String key) {
        String url = resolve(baseUrl, "/login/qr/check?key=" + key + "&timestamp="
                + System.currentTimeMillis() + "&realIP=" + REAL_IP);
        return getString(url).thenApply(body -> {
            JsonObject root = GSON.fromJson(body, JsonObject.class);
            int code = root.has("code") ? root.get("code").getAsInt() : -1;
            String ck = root.has("cookie") && !root.get("cookie").isJsonNull()
                    ? root.get("cookie").getAsString() : null;
            return new QrCheck(code, ck);
        });
    }


    public record NeteaseUser(String nickname, String avatarUrl) {}

    public static CompletableFuture<NeteaseUser> loginStatus(String baseUrl) {
        String url = resolve(baseUrl, "/login/status?realIP=" + REAL_IP);
        return getString(url).thenApply(body -> {
            try {
                JsonObject root = GSON.fromJson(body, JsonObject.class);
                JsonObject data = root.getAsJsonObject("data");
                if (data == null || !data.has("profile") || data.get("profile").isJsonNull()) return null;
                JsonObject profile = data.getAsJsonObject("profile");
                String nick = profile.has("nickname") ? profile.get("nickname").getAsString() : "User";
                String avatar = profile.has("avatarUrl") && !profile.get("avatarUrl").isJsonNull()
                        ? profile.get("avatarUrl").getAsString() : null;
                return new NeteaseUser(nick, avatar);
            } catch (Throwable t) {
                return null;
            }
        });
    }


    public static void logout(String baseUrl) {
        String url = resolve(baseUrl, "/logout?realIP=" + REAL_IP);
        if (url != null) getString(url).handle((b, e) -> null);
        clearCookie();
    }

    private static CompletableFuture<String> getString(String url) {
        return HTTP.sendAsync(get(url), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .thenApply(resp -> {
                    if (resp.statusCode() / 100 != 2) {
                        throw new IllegalStateException("HTTP " + resp.statusCode());
                    }
                    captureCookies(resp);
                    return resp.body();
                });
    }


    public static CompletableFuture<List<Song>> search(String baseUrl, String keywords, int limit) {
        String kw = URLEncoder.encode(keywords, StandardCharsets.UTF_8);
        String searchUrl = resolve(baseUrl, "/search?keywords=" + kw + "&limit=" + limit + "&realIP=" + REAL_IP);
        if (searchUrl == null) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Server URL is empty"));
        }

        return getString(searchUrl).thenCompose(body -> {
            JsonObject root = GSON.fromJson(body, JsonObject.class);
            JsonObject result = root.getAsJsonObject("result");
            if (result == null || !result.has("songs")) {
                return CompletableFuture.completedFuture(List.<Song>of());
            }
            JsonArray songs = result.getAsJsonArray("songs");
            StringBuilder ids = new StringBuilder();
            for (JsonElement e : songs) {
                JsonObject s = e.getAsJsonObject();
                if (ids.length() > 0) ids.append(',');
                ids.append(s.get("id").getAsString());
            }
            if (ids.isEmpty()) return CompletableFuture.completedFuture(List.<Song>of());

            String detailUrl = resolve(baseUrl, "/song/detail?ids=" + ids + "&realIP=" + REAL_IP);
            return getString(detailUrl).thenApply(detailBody -> {
                JsonObject dRoot = GSON.fromJson(detailBody, JsonObject.class);
                JsonArray dSongs = dRoot.getAsJsonArray("songs");
                return parseSongs(dSongs);
            });
        });
    }


    public static CompletableFuture<List<Song>> playlistTracks(String baseUrl, String playlistId, int limit) {
        String url = resolve(baseUrl, "/playlist/track/all?id=" + playlistId + "&limit=" + limit + "&realIP=" + REAL_IP);
        if (url == null) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Server URL is empty"));
        }
        return getString(url).thenApply(body -> {
            JsonObject root = GSON.fromJson(body, JsonObject.class);
            JsonArray songs = root.getAsJsonArray("songs");
            return songs == null ? List.<Song>of() : parseSongs(songs);
        });
    }


    private static List<Song> parseSongs(JsonArray songs) {
        List<Song> out = new ArrayList<>(songs.size());
        for (JsonElement e : songs) {
            JsonObject s = e.getAsJsonObject();
            String id = s.get("id").getAsString();
            String title = textOr(s, "name", "Unknown");
            String artist = "Unknown Artist";
            if (s.has("ar") && s.get("ar").isJsonArray()) {
                StringBuilder sb = new StringBuilder();
                for (JsonElement a : s.getAsJsonArray("ar")) {
                    if (sb.length() > 0) sb.append('/');
                    sb.append(textOr(a.getAsJsonObject(), "name", ""));
                }
                if (!sb.isEmpty()) artist = sb.toString();
            }
            String cover = null;
            if (s.has("al") && s.getAsJsonObject("al").has("picUrl")) {
                cover = s.getAsJsonObject("al").get("picUrl").getAsString();
            }
            long dur = s.has("dt") ? s.get("dt").getAsLong() : 0L;
            out.add(new Song(id, title, artist, cover, dur));
        }
        return out;
    }


    public static CompletableFuture<String> resolveStreamUrl(String baseUrl, String songId) {
        String v1Url = resolve(baseUrl, "/song/url/v1?id=" + songId + "&level=lossless&realIP=" + REAL_IP);
        if (v1Url == null) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Server URL is empty"));
        }
        return getString(v1Url)
                .handle((body, ex) -> ex == null ? parseSongUrl(body) : null)
                .thenCompose(url -> {
                    if (url != null) return CompletableFuture.completedFuture(url);

                    String legacy = resolve(baseUrl, "/song/url?id=" + songId + "&realIP=" + REAL_IP);
                    if (legacy == null) return CompletableFuture.completedFuture(null);
                    return getString(legacy)
                            .handle((body, ex) -> ex == null ? parseSongUrl(body) : null);
                });
    }


    private static String parseSongUrl(String body) {
        try {
            JsonObject root = GSON.fromJson(body, JsonObject.class);
            JsonArray data = root.getAsJsonArray("data");
            if (data == null || data.isEmpty()) return null;
            JsonObject d = data.get(0).getAsJsonObject();
            if (d.has("freeTrialInfo") && !d.get("freeTrialInfo").isJsonNull()) {
                return null;
            }
            return d.has("url") && !d.get("url").isJsonNull() ? d.get("url").getAsString() : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static String textOr(JsonObject obj, String key, String def) {
        return obj.has(key) && !obj.get(key).isJsonNull() ? obj.get(key).getAsString() : def;
    }


    public static Image cover(String coverUrl) {
        if (coverUrl == null || coverUrl.isEmpty()) return null;
        Image cached = COVER_CACHE.get(coverUrl);
        if (cached != null) return cached;
        if (COVER_CACHE.containsKey(coverUrl)) return null;

        COVER_PENDING.computeIfAbsent(coverUrl, u -> downloadCover(u).whenComplete((img, err) -> {
            COVER_CACHE.put(u, err == null ? img : null);
            COVER_PENDING.remove(u);
        }));
        return null;
    }


    public static void trimCovers() {
        if (COVER_CACHE.size() <= 256) return;
        List<String> keys = new ArrayList<>(COVER_CACHE.keySet());
        for (int i = 0; i < keys.size() - 200; i++) {
            COVER_CACHE.remove(keys.get(i));
        }
    }

    private static CompletableFuture<Image> downloadCover(String url) {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(8))
                    .header("User-Agent", "EasternClient")
                    .GET()
                    .build();
            return HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofByteArray())
                    .thenApply(resp -> {
                        if (resp.statusCode() / 100 != 2 || resp.body().length == 0) return null;
                        try {
                            return Image.makeFromEncoded(resp.body());
                        } catch (Throwable t) {
                            Eastern.logger.debug("Cover decode failed: {}", url);
                            return null;
                        }
                    });
        } catch (Throwable t) {
            return CompletableFuture.completedFuture(null);
        }
    }


    public static final class SearchSession {
        public String keywords = "";
        public List<Song> results = new ArrayList<>();
        public LoadState state = LoadState.IDLE;
        public String error;

        public int currentIndex = -1;

        public Song current() {
            return currentIndex >= 0 && currentIndex < results.size() ? results.get(currentIndex) : null;
        }

        public Song next(boolean shuffle) {
            if (results.isEmpty()) return null;
            if (shuffle) {
                currentIndex = (int) (Math.random() * results.size());
            } else {
                currentIndex = (currentIndex + 1) % results.size();
            }
            return results.get(currentIndex);
        }

        public Song prev() {
            if (results.isEmpty()) return null;
            currentIndex = currentIndex <= 0 ? results.size() - 1 : currentIndex - 1;
            return results.get(currentIndex);
        }
    }
}
