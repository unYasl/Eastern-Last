package com.eastern.netease;

import com.eastern.Eastern;
import com.eastern.netease.crypto.X19TokenSigner;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;


// 网易 x19 系列 HTTP 接口客户端：网关/客户端/更新三个域名，POST 一律带 X19TokenSigner 签名
public final class X19ApiClient {

    public static final String GATEWAY = "https://x19apigatewayobt.nie.netease.com";
    public static final String CLIENT = "https://x19mclobt.nie.netease.com";
    public static final String UPDATE = "https://x19.update.netease.com";

    private static final Gson GSON = new Gson();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private X19ApiClient() {
    }


    public interface SessionProvider {
        String userId();

        String userToken();
    }

    private static volatile SessionProvider sessionProvider;

    public static void setSessionProvider(SessionProvider provider) {
        sessionProvider = provider;
    }



    public static CompletableFuture<String> getRaw(String baseUrl, String path) {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(10))
                .header("User-Agent", "WPFLauncher/0.0.0.0")
                .GET()
                .build();
        return HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    if (response.statusCode() != 200) {
                        throw new RuntimeException("HTTP " + response.statusCode() + " @ " + path);
                    }
                    return response.body();
                });
    }

    public static CompletableFuture<JsonObject> postJson(String baseUrl, String path, JsonObject body) {
        String json = body == null ? "{}" : GSON.toJson(body);
        SessionProvider sp = sessionProvider;
        String userId = sp != null ? sp.userId() : "";
        String userToken = sp != null ? sp.userToken() : "";
        Map<String, String> headers = X19TokenSigner.sign(path, json, userId, userToken);

        HttpRequest.Builder rb = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .header("User-Agent", "WPFLauncher/0.0.0.0")
                .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8));
        headers.forEach(rb::header);

        return HTTP.sendAsync(rb.build(), HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    if (response.statusCode() != 200) {
                        throw new RuntimeException("HTTP " + response.statusCode() + " @ " + path);
                    }
                    JsonObject obj = JsonParser.parseString(response.body()).getAsJsonObject();

                    int code = obj.has("code") ? obj.get("code").getAsInt() : -1;
                    if (code != 0) {
                        String msg = obj.has("message") ? obj.get("message").getAsString() : "unknown";
                        throw new RuntimeException("X19 " + code + ": " + msg + " @ " + path);
                    }
                    return obj;
                });
    }




    public static CompletableFuture<String> fetchLatestGameVersion() {
        return getRaw(UPDATE, "/pl/x19_java_patchlist").thenApply(content -> {
            int idx = content.lastIndexOf("\":{\"size\":");
            if (idx == -1) throw new RuntimeException("patchlist 解析失败");
            String head = content.substring(0, idx);
            int q = head.lastIndexOf('"');
            if (q < 0) throw new RuntimeException("patchlist 解析失败");
            return head.substring(q + 1);
        });
    }


    public static CompletableFuture<List<NetGameItem>> fetchServerList(int offset, int length) {
        JsonObject body = new JsonObject();
        body.add("available_mc_versions", new JsonArray());
        body.addProperty("item_type", 1);
        body.addProperty("length", length);
        body.addProperty("offset", offset);
        body.addProperty("master_type_id", "2");
        body.addProperty("secondary_type_id", "");
        return postJson(GATEWAY, "/item/query/available", body).thenApply(obj -> {
            JsonArray arr = obj.has("entities") ? obj.getAsJsonArray("entities") : new JsonArray();
            List<NetGameItem> out = new ArrayList<>();
            for (var e : arr) {
                out.add(GSON.fromJson(e, NetGameItem.class));
            }
            return out;
        });
    }


    public static CompletableFuture<ServerAddress> fetchServerAddress(String itemId) {
        JsonObject body = new JsonObject();
        body.addProperty("item_id", itemId);
        return postJson(GATEWAY, "/item-address/get", body).thenApply(obj ->
                GSON.fromJson(obj.get("entity"), ServerAddress.class));
    }


    public static CompletableFuture<ServerDetail> fetchServerDetail(String itemId) {
        JsonObject body = new JsonObject();
        body.addProperty("item_id", itemId);
        return postJson(GATEWAY, "/item-details/get_v2", body).thenApply(obj ->
                GSON.fromJson(obj.get("entity"), ServerDetail.class));
    }


    public static CompletableFuture<List<GameCharacter>> fetchCharacters(String gameId, String userId) {
        JsonObject body = new JsonObject();
        body.addProperty("offset", 0);
        body.addProperty("length", 10);
        body.addProperty("user_id", userId);
        body.addProperty("game_id", gameId);
        body.addProperty("game_type", "2");
        return postJson(GATEWAY, "/game-character/query/user-game-characters", body).thenApply(obj -> {
            JsonArray arr = obj.has("entities") ? obj.getAsJsonArray("entities") : new JsonArray();
            List<GameCharacter> out = new ArrayList<>();
            for (var e : arr) {
                out.add(GSON.fromJson(e, GameCharacter.class));
            }
            return out;
        });
    }


    public static CompletableFuture<String> fetchCoreModsJson(String versionName, int gameType) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                int mcVersionId = versionNameToId(versionName);
                JsonObject body = new JsonObject();
                body.addProperty("mc_version_id", mcVersionId);
                body.addProperty("game_type", gameType);
                JsonObject resp = postJson(GATEWAY, "/game-auth-item-list/query/search-by-game", body).join();
                JsonArray iidList = resp.getAsJsonObject("entity").getAsJsonArray("iid_list");

                JsonObject mods = new JsonObject();
                JsonArray list = new JsonArray();
                if (iidList != null && iidList.size() > 0) {
                    JsonObject detailBody = new JsonObject();
                    JsonArray ids = new JsonArray();
                    for (var iid : iidList) ids.add(iid.getAsLong());
                    detailBody.add("item_id_list", ids);
                    JsonObject detail = postJson(GATEWAY, "/user-item-download-v2/get-list", detailBody).join();
                    JsonArray entities = detail.getAsJsonArray("entities");
                    for (var ent : entities) {
                        JsonObject item = ent.getAsJsonObject();
                        String itemId = item.get("item_id").getAsString();
                        long mTypeId = item.get("mtypeid").getAsLong();
                        JsonArray subs = item.getAsJsonArray("sub_entities");
                        if (subs == null) continue;
                        for (var sub : subs) {
                            JsonObject s = sub.getAsJsonObject();
                            String jarMd5 = s.get("jar_md5").getAsString().toUpperCase();
                            String modPath = itemId + "@" + mTypeId + "@0.jar";
                            JsonObject mod = new JsonObject();
                            mod.addProperty("modPath", modPath);
                            mod.addProperty("name", "");
                            mod.addProperty("id", modPath);
                            mod.addProperty("iid", itemId);
                            mod.addProperty("md5", jarMd5);
                            mod.addProperty("version", "");
                            list.add(mod);
                        }
                    }
                }
                mods.add("mods", list);
                return GSON.toJson(mods);
            } catch (Exception e) {
                Eastern.logger.warn("[X19] core mods fetch failed (use empty): {}", e.getMessage());
                return "{\"mods\":[]}";
            }
        });
    }


    public static int versionNameToId(String versionName) {
        try {
            String[] parts = versionName.trim().split("[.\\-]");
            int major = Integer.parseInt(parts[0]);
            int minor = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
            int patch = parts.length > 2 ? Integer.parseInt(parts[2]) : 0;
            return major * 1000000 + minor * 1000 + patch;
        } catch (Exception e) {
            return 0;
        }
    }




    public static class NetGameItem {
        public String entity_id;
        public String brief_summary;
        public String name;
        public String online_count;
        public String title_image_url;
        public String version;

        public String displayName() {
            return name == null || name.isEmpty() ? entity_id : name;
        }

        public String online() {
            return online_count == null || online_count.isEmpty() ? "-" : online_count;
        }
    }


    public static class ServerDetail {
        public String entity_id;
        public String name;
        public String server_address;
        public int server_port;
        public McVersion[] mc_version_list;


        public String firstVersion() {
            if (mc_version_list != null && mc_version_list.length > 0 && mc_version_list[0].name != null) {
                return mc_version_list[0].name;
            }
            return null;
        }
    }


    public static class McVersion {
        public int mcversionid;
        public String name;
    }


    public static class ServerAddress {
        public String ip;
        public String host;
        public int port;

        public String address() {
            return ip != null && !ip.isEmpty() ? ip : host;
        }
    }


    public static class GameCharacter {
        public String name;
        public String uuid;
    }

    static {
        Eastern.logger.info("[X19] API client initialized: gateway={}", GATEWAY);
    }
}
