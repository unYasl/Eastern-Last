package com.eastern.netease;

import com.eastern.Eastern;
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
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;


// 4399 启动器的本地 HTTP 服务（Fantnel）客户端：扫端口探测、取账号/角色/服务器、启停代理都在这
public final class FantnelService {


    public static final int DEFAULT_PORT = 13521;
    private static final int PORT_SCAN_RANGE = 25;

    private static final Gson GSON = new Gson();


    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    private static final ExecutorService EXECUTOR = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "Eastern-Fantnel");
        t.setDaemon(true);
        return t;
    });


    private static volatile int detectedPort = 0;

    private FantnelService() {
    }

    public static int port() {
        return detectedPort;
    }

    public static boolean isRunning() {
        return detectedPort > 0;
    }

    public static String baseUrl() {
        return "http://127.0.0.1:" + detectedPort;
    }




    public static CompletableFuture<Integer> detect() {
        return CompletableFuture.supplyAsync(() -> {

            if (detectedPort > 0 && probe(detectedPort)) {
                return detectedPort;
            }
            for (int port = DEFAULT_PORT; port < DEFAULT_PORT + PORT_SCAN_RANGE; port++) {
                if (probe(port)) {
                    detectedPort = port;
                    Eastern.logger.info("[Fantnel] service detected on port {}", port);
                    return port;
                }
            }
            detectedPort = 0;
            return 0;
        }, EXECUTOR);
    }


    private static boolean probe(int port) {
        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create("http://127.0.0.1:" + port + "/api/gameaccount/current"))
                    .timeout(Duration.ofSeconds(2))
                    .GET()
                    .build();
            HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200 || resp.body() == null) return false;
            String body = resp.body().trim();
            if (!body.startsWith("{")) return false;
            return JsonParser.parseString(body).getAsJsonObject().has("code");
        } catch (Exception e) {
            return false;
        }
    }




    private static CompletableFuture<JsonObject> get(String path, Duration timeout) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(baseUrl() + path))
                        .timeout(timeout)
                        .header("User-Agent", "Eastern/" + Eastern.version)
                        .GET()
                        .build();
                HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
                if (resp.statusCode() != 200) {
                    throw new RuntimeException("Fantnel HTTP " + resp.statusCode() + " @ " + path);
                }
                JsonObject obj = JsonParser.parseString(resp.body()).getAsJsonObject();
                int code = obj.has("code") && !obj.get("code").isJsonNull() ? obj.get("code").getAsInt() : -1;
                if (code != 0) {
                    String msg = obj.has("msg") && !obj.get("msg").isJsonNull() ? obj.get("msg").getAsString() : "未知错误";
                    throw new RuntimeException(msg);
                }
                return obj;
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw new RuntimeException("Fantnel 连接失败: " + e.getMessage(), e);
            }
        }, EXECUTOR);
    }


    private static CompletableFuture<byte[]> getBytes(String path) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(baseUrl() + path))
                        .timeout(Duration.ofSeconds(10))
                        .GET()
                        .build();
                HttpResponse<byte[]> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofByteArray());
                if (resp.statusCode() != 200 || resp.body() == null) {
                    throw new RuntimeException("Fantnel HTTP " + resp.statusCode() + " @ " + path);
                }
                return resp.body();
            } catch (Exception e) {
                throw new RuntimeException("Fantnel 连接失败: " + e.getMessage(), e);
            }
        }, EXECUTOR);
    }


    private static CompletableFuture<JsonObject> post(String path, String json, Duration timeout) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(baseUrl() + path))
                        .timeout(timeout)
                        .header("Content-Type", "application/json")
                        .header("User-Agent", "Eastern/" + Eastern.version)
                        .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
                        .build();
                HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
                if (resp.statusCode() != 200) {
                    throw new RuntimeException("Fantnel HTTP " + resp.statusCode() + " @ " + path);
                }
                JsonObject obj = JsonParser.parseString(resp.body()).getAsJsonObject();
                int code = obj.has("code") && !obj.get("code").isJsonNull() ? obj.get("code").getAsInt() : -1;
                if (code != 0) {
                    String msg = obj.has("msg") && !obj.get("msg").isJsonNull() ? obj.get("msg").getAsString() : "未知错误";
                    throw new RuntimeException(msg);
                }
                return obj;
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw new RuntimeException("Fantnel 连接失败: " + e.getMessage(), e);
            }
        }, EXECUTOR);
    }

    private static String msg(JsonObject resp, String fallback) {
        return resp.has("msg") && !resp.get("msg").isJsonNull() ? resp.get("msg").getAsString() : fallback;
    }




    public static class FantnelAccount {
        public int id;
        public String name;
        public String account;
        public String type;
        public String userId;
        public String token;

        public String display() {
            if (name != null && !name.isEmpty()) return name;
            if (account != null && !account.isEmpty()) return account;
            return type == null ? "账号" : type;
        }

        public boolean loggedIn() {
            return userId != null && !userId.isEmpty() && token != null && !token.isEmpty();
        }
    }


    public static CompletableFuture<List<FantnelAccount>> getAccounts() {
        return get("/api/gameaccount/get", Duration.ofSeconds(10)).thenApply(obj -> {
            List<FantnelAccount> out = new ArrayList<>();
            if (obj.has("data") && obj.get("data").isJsonArray()) {
                for (var e : obj.getAsJsonArray("data")) {
                    out.add(GSON.fromJson(e, FantnelAccount.class));
                }
            }
            return out;
        });
    }


    public static CompletableFuture<FantnelAccount> getCurrentAccount() {
        return get("/api/gameaccount/current", Duration.ofSeconds(10)).thenApply(obj -> {
            if (obj.has("data") && obj.get("data").isJsonObject()) {
                return GSON.fromJson(obj.get("data"), FantnelAccount.class);
            }
            return null;
        });
    }


    public static CompletableFuture<byte[]> fetchCaptchaImage() {
        return getBytes("/api/gameaccount/captcha4399");
    }


    public static CompletableFuture<String> fetchCaptchaContent() {
        return get("/api/gameaccount/captcha4399/content", Duration.ofSeconds(10)).thenApply(obj -> {
            if (obj.has("data") && !obj.get("data").isJsonNull()) {
                return obj.get("data").getAsString();
            }
            return "";
        });
    }


    public static CompletableFuture<Void> verifyCaptcha(String captcha) {
        JsonObject body = new JsonObject();
        body.addProperty("captcha", captcha);
        return post("/api/gameaccount/captcha4399/verify", GSON.toJson(body), Duration.ofSeconds(10))
                .thenApply(obj -> null);
    }


    public static CompletableFuture<Void> selectAccount(int id) {
        return get("/api/gameaccount/select?id=" + id, Duration.ofSeconds(60)).thenApply(obj -> null);
    }


    public static CompletableFuture<Void> saveAccount(String account, String password, String type, String name) {
        JsonObject body = new JsonObject();
        body.addProperty("name", name == null || name.isEmpty() ? account : name);
        body.addProperty("account", account);
        body.addProperty("type", type);
        body.addProperty("password", password);
        return post("/api/gameaccount/save", GSON.toJson(body), Duration.ofSeconds(30))
                .thenApply(obj -> null);
    }




    public static class FantnelServer {
        public String entity_id;
        public String name;
        public String online_count;
        public String version;
        public String title_image_url;

        public String displayName() {
            return name == null || name.isEmpty() ? entity_id : name;
        }

        public String online() {
            return online_count == null || online_count.isEmpty() ? "-" : online_count;
        }
    }


    public static CompletableFuture<List<FantnelServer>> getServers(int offset, int pageSize) {
        return get("/api/gameserver/get?offset=" + offset + "&pageSize=" + pageSize, Duration.ofSeconds(60))
                .thenApply(obj -> {
                    List<FantnelServer> out = new ArrayList<>();
                    if (obj.has("data") && obj.get("data").isJsonArray()) {
                        for (var e : obj.getAsJsonArray("data")) {
                            out.add(GSON.fromJson(e, FantnelServer.class));
                        }
                    }
                    return out;
                });
    }


    public static class FantnelCharacter {
        public String name;
    }


    public static CompletableFuture<List<FantnelCharacter>> getCharacters(String serverId) {
        return get("/api/gameserver/getlaunch?id=" + serverId, Duration.ofSeconds(30)).thenApply(obj -> {
            List<FantnelCharacter> out = new ArrayList<>();
            if (obj.has("data") && obj.get("data").isJsonObject()) {
                JsonObject data = obj.getAsJsonObject("data");
                if (data.has("games") && data.get("games").isJsonArray()) {
                    JsonArray games = data.getAsJsonArray("games");
                    for (var e : games) {
                        JsonObject o = e.getAsJsonObject();
                        FantnelCharacter c = new FantnelCharacter();
                        c.name = o.has("name") && !o.get("name").isJsonNull() ? o.get("name").getAsString() : null;
                        if (c.name != null && !c.name.isEmpty()) out.add(c);
                    }
                }
            }
            return out;
        });
    }


    public static class RunningProxy {
        public int id;
        public boolean is_rental;
        public String local_address;
        public int local_port;
        public String nick_name;
        public String server_name;
    }


    public static CompletableFuture<RunningProxy> launchProxy(String serverId, String roleName) {
        return get("/api/gameserver/launch?id=" + serverId
                        + "&name=" + java.net.URLEncoder.encode(roleName, StandardCharsets.UTF_8)
                        + "&mode=net",
                Duration.ofSeconds(300)).thenApply(obj ->
                GSON.fromJson(obj.get("data"), RunningProxy.class));
    }


    public static CompletableFuture<Void> closeProxy(int id) {
        return get("/api/server/close?id=" + id, Duration.ofSeconds(10)).thenApply(obj -> null);
    }
}
