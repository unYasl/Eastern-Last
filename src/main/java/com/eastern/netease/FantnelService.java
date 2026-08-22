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

/**
 * Fantnel 本地服务客户端（借助 Fantnel 做内置进服的桥梁）。
 * <p>
 * Fantnel 是一个本地 HTTP 服务（ASP.NET，默认端口 13521，被占用时自动 +1），
 * 它内部封装了：4399 登录（能过 ptlogin 风控）、网易 X19 API、模组下载、
 * Yggdrasil 认证、本地 MITM 拦截代理（Interceptor）。
 * <p>
 * Eastern 只需要：
 * 1. 检测 Fantnel 服务是否在运行（端口扫描）
 * 2. 登录：验证码 → verify → select?id=（Fantnel 内部完成 N4399 密码登录）
 * 3. 进服：GET /api/gameserver/launch?id=&name= → 返回本地代理端口
 * 4. ConnectScreen 直连 {local_address}:{local_port}（认证由 Fantnel 的代理完成）
 * <p>
 * 响应包装（EntityResponse）：{code: 0=成功, msg: 文本, data: 载荷}。
 */
public final class FantnelService {

    /** 默认端口 + 扫描范围（Program.cs: Tools.GetUnusedPort(fantnel_port, 默认 13521)） */
    public static final int DEFAULT_PORT = 13521;
    private static final int PORT_SCAN_RANGE = 25;

    private static final Gson GSON = new Gson();

    /** 长超时客户端（launch 要下载模组，可能很慢） */
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    private static final ExecutorService EXECUTOR = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "Eastern-Fantnel");
        t.setDaemon(true);
        return t;
    });

    /** 当前检测到的 Fantnel 端口（0=未检测到） */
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

    // ===== 检测 =====

    /**
     * 扫描本地端口找 Fantnel 服务（验证 /api/gameaccount/current 返回含 code 字段的 JSON）。
     * 优先用上次的端口。返回端口（失败返回 0）。
     */
    public static CompletableFuture<Integer> detect() {
        return CompletableFuture.supplyAsync(() -> {
            // 先试上次成功的端口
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

    /** 探测端口是否是 Fantnel（GET /api/gameaccount/current，3 秒超时，响应含 "code" 字段）。 */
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

    // ===== 基础请求 =====

    /** GET → 解析 EntityResponse。code!=0 时抛异常（msg 带原因）。 */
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

    /** GET → 原始字节（验证码图片）。 */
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

    /** POST JSON → 解析 EntityResponse。 */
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

    // ===== 账号 =====

    /** EntityAccount（账号列表条目） */
    public static class FantnelAccount {
        public int id;
        public String name;     // 备注/显示名
        public String account;  // 登录账号
        public String type;     // 4399 / 4399com / cookie / 163Email
        public String userId;   // 网易 EntityId（已登录时）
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

    /** 全部账号：GET /api/gameaccount/get → data: [EntityAccount] */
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

    /** 当前登录账号：GET /api/gameaccount/current → data: EntityAccount（可能为 null） */
    public static CompletableFuture<FantnelAccount> getCurrentAccount() {
        return get("/api/gameaccount/current", Duration.ofSeconds(10)).thenApply(obj -> {
            if (obj.has("data") && obj.get("data").isJsonObject()) {
                return GSON.fromJson(obj.get("data"), FantnelAccount.class);
            }
            return null;
        });
    }

    /** 拉取验证码图片：GET /api/gameaccount/captcha4399 → PNG 字节 */
    public static CompletableFuture<byte[]> fetchCaptchaImage() {
        return getBytes("/api/gameaccount/captcha4399");
    }

    /**
     * 验证码 OCR 内容：GET /api/gameaccount/captcha4399/content → data: 识别文本。
     * Fantnel 内置 OCR，用于预填输入框（用户可改）。
     */
    public static CompletableFuture<String> fetchCaptchaContent() {
        return get("/api/gameaccount/captcha4399/content", Duration.ofSeconds(10)).thenApply(obj -> {
            if (obj.has("data") && !obj.get("data").isJsonNull()) {
                return obj.get("data").getAsString();
            }
            return "";
        });
    }

    /** 提交验证码：POST /api/gameaccount/captcha4399/verify {"captcha": code} */
    public static CompletableFuture<Void> verifyCaptcha(String captcha) {
        JsonObject body = new JsonObject();
        body.addProperty("captcha", captcha);
        return post("/api/gameaccount/captcha4399/verify", GSON.toJson(body), Duration.ofSeconds(10))
                .thenApply(obj -> null);
    }

    /**
     * 登录账号：GET /api/gameaccount/select?id=
     * <p>
     * 4399 账号需要先提交验证码（verifyCaptcha），Fantnel 内部会完成
     * N4399 密码登录（能过风控）并更新该账号的 userId/token。
     */
    public static CompletableFuture<Void> selectAccount(int id) {
        return get("/api/gameaccount/select?id=" + id, Duration.ofSeconds(60)).thenApply(obj -> null);
    }

    /** 添加账号：POST /api/gameaccount/save {name, account, type, password} */
    public static CompletableFuture<Void> saveAccount(String account, String password, String type, String name) {
        JsonObject body = new JsonObject();
        body.addProperty("name", name == null || name.isEmpty() ? account : name);
        body.addProperty("account", account);
        body.addProperty("type", type);
        body.addProperty("password", password);
        return post("/api/gameaccount/save", GSON.toJson(body), Duration.ofSeconds(30))
                .thenApply(obj -> null);
    }

    // ===== 服务器 =====

    /** 服务器条目（EntityNetGameItem） */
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

    /** 服务器列表：GET /api/gameserver/get?offset=&pageSize= → data: [EntityNetGameItem] */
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

    /** 游戏角色（getlaunch 返回的 games 条目，只用 name 字段） */
    public static class FantnelCharacter {
        public String name;
    }

    /**
     * 服务器的角色列表 + 可用账号：GET /api/gameserver/getlaunch?id= → data: {accounts, games}
     */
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

    /** 运行中的代理（RunningProxy 序列化） */
    public static class RunningProxy {
        public int id;
        public boolean is_rental;
        public String local_address;
        public int local_port;
        public String nick_name;     // 进服角色名
        public String server_name;   // 服务器名
    }

    /**
     * 进服（核心）：GET /api/gameserver/launch?id=&name=&mode=net
     * <p>
     * Fantnel 内部完成：服务器详情/地址 → 模组安装 → 角色校验 → InterConn.GameStart
     * → 启动本地 MITM 拦截代理（含 Yggdrasil 认证回调）。
     * 返回 {local_address, local_port, nick_name, server_name}，MC 客户端直连即可。
     * <p>
     * 注意：首次进服要下载模组，耗时可能较长（长超时 5 分钟）。
     */
    public static CompletableFuture<RunningProxy> launchProxy(String serverId, String roleName) {
        return get("/api/gameserver/launch?id=" + serverId
                        + "&name=" + java.net.URLEncoder.encode(roleName, StandardCharsets.UTF_8)
                        + "&mode=net",
                Duration.ofSeconds(300)).thenApply(obj ->
                GSON.fromJson(obj.get("data"), RunningProxy.class));
    }

    /** 关闭代理：GET /api/server/close?id= */
    public static CompletableFuture<Void> closeProxy(int id) {
        return get("/api/server/close?id=" + id, Duration.ofSeconds(10)).thenApply(obj -> null);
    }
}
