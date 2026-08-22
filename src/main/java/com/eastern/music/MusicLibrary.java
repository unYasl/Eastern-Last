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

/**
 * 网易云音乐曲库客户端 —— 对接自部署 NeteaseCloudMusicApi（主人服务器）。
 * <p>
 * 用到的接口（NcmApi 标准，零改动部署即可用）：
 * <ul>
 *   <li>{@code GET /search?keywords=&limit=} — 搜索，返回歌曲 id 列表</li>
 *   <li>{@code GET /song/detail?ids=a,b,c} — 批量详情：标题 / 艺人 / 封面(al.picUrl) / 时长(dt)</li>
 *   <li>{@code GET /song/url/v1?id=&level=lossless} — 播放地址（mp3/flac 按可版权，直链 CDN）</li>
 * </ul>
 * 播放直链交给 {@link MusicPlayerEngine}（FFmpeg 全格式流式解码）。
 * <p>
 * 服务器部署（三选一）：
 * <pre>
 * docker run -d -p 3000:3000 binaryify/netease_cloud_music_api
 * # 或 npx NeteaseCloudMusicApi
 * # 或 git clone https://github.com/Binaryify/NeteaseCloudMusicApi && node app.js
 * </pre>
 * 客户端 Server URL 填 http://你的服务器:3000
 */
public final class MusicLibrary {

    /** 一首歌（网易云元数据，播放直链按需解析——CDN 链接有时效） */
    public record Song(String id, String title, String artist, String coverUrl, long durationMs) {}

    public enum LoadState { IDLE, LOADING, ERROR }

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private static final Gson GSON = new Gson();

    /** 伪装国内 IP：服务器在海外，网易云对海外匿名请求一律返回 url=null，必须带 realIP */
    private static final String REAL_IP = "116.25.146.177";

    /** 封面缓存：url → Image（null=失败，防重复请求） */
    private static final Map<String, Image> COVER_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, CompletableFuture<?>> COVER_PENDING = new ConcurrentHashMap<>();

    private MusicLibrary() {}

    /** 相对路径 → 绝对 URL（base 去尾斜杠） */
    public static String resolve(String base, String path) {
        if (base == null || base.isBlank()) return null;
        String b = base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
        return b + (path.startsWith("/") ? path : "/" + path);
    }

    private static HttpRequest get(String url) {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(10))
                .header("User-Agent", "EasternClient");
        if (!cookieJar.isEmpty()) b.header("Cookie", cookieJar);   // 登录态（VIP 歌曲直链必需）
        return b.GET().build();
    }

    /* ===== 账号登录（二维码扫码，cookie 由客户端持有并随请求回传） ===== */

    /** 本地 cookie jar："k=v; k2=v2"，qr 登录成功后含 MUSIC_U（VIP 凭证） */
    private static volatile String cookieJar = "";

    public static String cookieHeader() { return cookieJar; }

    public static void clearCookie() { cookieJar = ""; }

    /** 把 "k=v; k2=v2"（Set-Cookie 或 body cookie 字段）合并进 jar（同名覆盖） */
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

    /** 响应 Set-Cookie 头 → jar */
    private static void captureCookies(HttpResponse<String> resp) {
        List<String> sets = resp.headers().map().get("set-cookie");
        if (sets == null || sets.isEmpty()) return;
        mergeCookie(String.join("; ", sets));
    }

    /** 生成二维码登录 key */
    public static CompletableFuture<String> qrKey(String baseUrl) {
        String url = resolve(baseUrl, "/login/qr/key?timestamp=" + System.currentTimeMillis() + "&realIP=" + REAL_IP);
        return getString(url).thenApply(body -> {
            JsonObject root = GSON.fromJson(body, JsonObject.class);
            return root.getAsJsonObject("data").get("unikey").getAsString();
        });
    }

    /** 生成二维码图片（data URL：data:image/png;base64,xxx） */
    public static CompletableFuture<String> qrImage(String baseUrl, String key) {
        String url = resolve(baseUrl, "/login/qr/create?key=" + key + "&qrimg=true&timestamp="
                + System.currentTimeMillis() + "&realIP=" + REAL_IP);
        return getString(url).thenApply(body -> {
            JsonObject root = GSON.fromJson(body, JsonObject.class);
            JsonObject data = root.getAsJsonObject("data");
            return data != null && data.has("qrimg") ? data.get("qrimg").getAsString() : null;
        });
    }

    /** 扫码状态：800 过期 / 801 待扫码 / 802 已扫待确认 / 803 成功（cookie 为 VIP 凭证） */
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

    /** 已登录用户（昵称/头像），未登录返回 null */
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

    /** 退出登录：清服务器 session + 本地 cookie */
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
                    captureCookies(resp);   // qr/check 等接口经 Set-Cookie 下发凭证
                    return resp.body();
                });
    }

    /** 搜索：/search 取 ids → /song/detail 批量详情（封面/艺人/时长一次拿全） */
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

    /** 歌单曲目：/playlist/track/all?id=&limit= — 打开 Music 页自动填充默认列表（结构与 song/detail 一致） */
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

    /** song/detail 与 playlist/track/all 共用的 songs[] 解析（ar/al/dt 字段同构） */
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

    /**
     * 解析播放直链：优先 /song/url/v1（无损档位），失败/为空回退旧版 /song/url?id=。
     * 返回 null 表示版权不可播（VIP/试听由 freeTrialInfo 判定，需服务器带 cookie 登录才有链接）。
     */
    public static CompletableFuture<String> resolveStreamUrl(String baseUrl, String songId) {
        String v1Url = resolve(baseUrl, "/song/url/v1?id=" + songId + "&level=lossless&realIP=" + REAL_IP);
        if (v1Url == null) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Server URL is empty"));
        }
        return getString(v1Url)
                .handle((body, ex) -> ex == null ? parseSongUrl(body) : null)
                .thenCompose(url -> {
                    if (url != null) return CompletableFuture.completedFuture(url);
                    // 旧版 NcmApi 无 /song/url/v1（404/500）→ 回退旧端点
                    String legacy = resolve(baseUrl, "/song/url?id=" + songId + "&realIP=" + REAL_IP);
                    if (legacy == null) return CompletableFuture.completedFuture(null);
                    return getString(legacy)
                            .handle((body, ex) -> ex == null ? parseSongUrl(body) : null);
                });
    }

    /** data[0].url 解析 + 试听片段判定（v1 与旧端点返回结构一致） */
    private static String parseSongUrl(String body) {
        try {
            JsonObject root = GSON.fromJson(body, JsonObject.class);
            JsonArray data = root.getAsJsonArray("data");
            if (data == null || data.isEmpty()) return null;
            JsonObject d = data.get(0).getAsJsonObject();
            if (d.has("freeTrialInfo") && !d.get("freeTrialInfo").isJsonNull()) {
                return null;   // 试听片段不播
            }
            return d.has("url") && !d.get("url").isJsonNull() ? d.get("url").getAsString() : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static String textOr(JsonObject obj, String key, String def) {
        return obj.has(key) && !obj.get(key).isJsonNull() ? obj.get(key).getAsString() : def;
    }

    /** 封面：缓存命中直接返回；未加载返回 null 并触发异步下载（下一帧就有） */
    public static Image cover(String coverUrl) {
        if (coverUrl == null || coverUrl.isEmpty()) return null;
        Image cached = COVER_CACHE.get(coverUrl);
        if (cached != null) return cached;
        if (COVER_CACHE.containsKey(coverUrl)) return null;   // 失败缓存

        COVER_PENDING.computeIfAbsent(coverUrl, u -> downloadCover(u).whenComplete((img, err) -> {
            COVER_CACHE.put(u, err == null ? img : null);
            COVER_PENDING.remove(u);
        }));
        return null;
    }

    /** 封面 LRU 上限：超过 200 张清最旧（Image 须 close，但 skija GC 兜底，这里显式不 close 防 UI 正在画） */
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

    /** 搜索结果会话：保存上次搜索的关键词与结果（页面切走再回来不丢） */
    public static final class SearchSession {
        public String keywords = "";
        public List<Song> results = new ArrayList<>();
        public LoadState state = LoadState.IDLE;
        public String error;
        /** 播放队列（搜索结果即队列），currentIndex 指向当前曲目 */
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
