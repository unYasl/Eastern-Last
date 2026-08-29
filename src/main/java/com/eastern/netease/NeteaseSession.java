package com.eastern.netease;

import com.eastern.Eastern;
import com.eastern.netease.crypto.Skip32Cipher;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.MinecraftClient;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;


public final class NeteaseSession {

    private static final Gson GSON = new Gson();




    private static final String X19_CORE = "https://x19obtcore.nie.netease.com:8443";

    private static final String MGBSDK = "https://mgbsdk.matrix.netease.com";


    private static volatile String cachedGameVersion;

    private static volatile State state = new State();
    private static final File SESSION_FILE = new File(
            MinecraftClient.getInstance().runDirectory, Eastern.name + "/netease/session.json");


    private static final java.util.concurrent.ExecutorService LOGIN_EXECUTOR =
            java.util.concurrent.Executors.newCachedThreadPool(r -> {
                Thread t = new Thread(r, "Eastern-Netease-Login");
                t.setDaemon(true);
                return t;
            });


    static java.util.concurrent.ExecutorService loginExecutor() {
        return LOGIN_EXECUTOR;
    }

    public static class State {
        public String userId;
        public String token;
        public String username;
        public long loginAt;
    }

    private NeteaseSession() {
    }

    public static synchronized State get() {
        return state;
    }

    public static boolean isLoggedIn() {
        return state.userId != null && !state.userId.isEmpty()
                && state.token != null && !state.token.isEmpty();
    }

    public static synchronized void load() {
        if (!SESSION_FILE.exists()) return;
        try (FileReader reader = new FileReader(SESSION_FILE)) {
            State s = GSON.fromJson(reader, State.class);
            if (s != null && s.userId != null && s.token != null) {
                state = s;
            }
        } catch (Exception e) {
            Eastern.logger.debug("[NeteaseSession] load failed: {}", e.getMessage());
        }
    }

    public static synchronized void save() {
        try {
            File parent = SESSION_FILE.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            try (FileWriter writer = new FileWriter(SESSION_FILE)) {
                writer.write(GSON.toJson(state));
            }
        } catch (Exception e) {
            Eastern.logger.debug("[NeteaseSession] save failed: {}", e.getMessage());
        }
    }

    public static synchronized void logout() {
        state = new State();
        if (SESSION_FILE.exists()) SESSION_FILE.delete();
    }


    public static synchronized void importToken(String userId, String token, String username) {
        state.userId = userId.trim();
        state.token = token.trim();
        state.username = username == null ? "" : username.trim();
        state.loginAt = System.currentTimeMillis();
        save();
    }


    public static CompletableFuture<State> login4399(String username, String password,
                                                     String captchaId, String captcha) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return doLogin4399(username, password, captchaId, captcha);
            } catch (Exception e) {
                Eastern.logger.warn("[4399] login failed: {}", e.getMessage());
                throw e instanceof RuntimeException ? (RuntimeException) e
                        : new RuntimeException("登录失败: " + e.getMessage(), e);
            }
        }, LOGIN_EXECUTOR);
    }


    private static State doLogin4399(String username, String password,
                                     String captchaId, String captcha) throws Exception {

        PowerShellLogin.Credential cred = PowerShellLogin.login(username, password, captcha).join();
        String sdkUid = cred.uid;
        String sdkToken = cred.token;
        String sdkUsername = cred.username;
        String sdkTime = cred.time == null || cred.time.isEmpty()
                ? String.valueOf(System.currentTimeMillis()) : cred.time;
        Eastern.logger.info("[4399] ptlogin ok: uid={} username={}", sdkUid, sdkUsername);


        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();


        String guid = java.util.UUID.randomUUID().toString().replace("-", "");
        JsonObject sauth = new JsonObject();
        sauth.addProperty("aim_info", "{\"aim\":\"127.0.0.1\",\"tz\":\"+0800\",\"tzid\":\"\",\"country\":\"CN\"}");
        sauth.addProperty("app_channel", "4399pc");
        sauth.addProperty("client_login_sn", guid);
        sauth.addProperty("deviceid", guid);
        sauth.addProperty("gameid", "x19");
        sauth.addProperty("gas_token", "");
        sauth.addProperty("ip", "127.0.0.1");
        sauth.addProperty("login_channel", "4399pc");
        sauth.addProperty("platform", "pc");
        sauth.addProperty("realname", "{\"realname_type\":\"0\"}");
        sauth.addProperty("sdk_version", "1.0.0");
        sauth.addProperty("sdkuid", sdkUid);
        sauth.addProperty("sessionid", sdkToken);
        sauth.addProperty("source_platform", "pc");
        sauth.addProperty("timestamp", sdkTime);
        sauth.addProperty("udid", guid);
        sauth.addProperty("userid", sdkUsername);
        String sauthJson = GSON.toJson(sauth);


        HttpRequest sauthReq = HttpRequest.newBuilder()
                .uri(URI.create(MGBSDK + "/x19/sdk/uni_sauth"))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(sauthJson, StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> sauthResp = client.send(sauthReq, HttpResponse.BodyHandlers.ofString());
        JsonObject sauthResult = JsonParser.parseString(sauthResp.body()).getAsJsonObject();
        String sauthCode = sauthResult.has("code") ? sauthResult.get("code").getAsString() : "";
        if (!"200".equals(sauthCode)) {
            String msg = sauthResult.has("msg") ? sauthResult.get("msg").getAsString() : sauthResp.body();
            throw new RuntimeException("网易会话注册失败: " + msg);
        }


        JsonObject otpReqObj = new JsonObject();
        otpReqObj.addProperty("sauth_json", sauthJson);
        JsonObject loginOtp = x19CorePost(client, "/login-otp", otpReqObj.toString().getBytes(StandardCharsets.UTF_8));
        JsonObject otpEntity = loginOtp.getAsJsonObject("entity");
        String aid = otpEntity.get("aid").getAsString();
        String otpToken = otpEntity.get("otp_token").getAsString();


        String gameVersion = getGameVersion();
        String disk = String.format("%04X", (int) (Math.random() * 0xFFFF));
        JsonObject saData = new JsonObject();
        saData.addProperty("os_name", "windows");
        saData.addProperty("os_ver", "Microsoft Windows 11 专业版");
        saData.addProperty("mac_addr", randomMacAddress());
        saData.addProperty("udid", "0000000000000000" + disk);
        saData.addProperty("app_ver", gameVersion);
        saData.addProperty("sdk_ver", "");
        saData.addProperty("network", "");
        saData.addProperty("disk", disk);
        saData.addProperty("is64bit", "1");
        saData.addProperty("video_card1", "Microsoft Hyper-V 视频");
        saData.addProperty("video_card2", "Microsoft Remote Display Adapter");
        saData.addProperty("video_card3", "");
        saData.addProperty("video_card4", "");
        saData.addProperty("launcher_type", "PC_java");
        saData.addProperty("pay_channel", "4399pc");
        saData.addProperty("dotnet_ver", "4.8.0");
        saData.addProperty("cpu_type", randomCpuType());
        saData.addProperty("ram_size", randomRamSize());
        saData.addProperty("device_width", "1920");
        saData.addProperty("device_height", "1080");
        saData.addProperty("os_detail", "10.0.26100");

        JsonObject version = new JsonObject();
        version.addProperty("version", gameVersion);
        version.addProperty("launcher_md5", "");
        version.addProperty("updater_md5", "");

        JsonObject authData = new JsonObject();
        authData.addProperty("sa_data", GSON.toJson(saData));
        authData.addProperty("sauth_json", sauthJson);
        authData.add("version", version);
        authData.add("sdkuid", com.google.gson.JsonNull.INSTANCE);
        authData.addProperty("aid", aid);
        authData.addProperty("hasMessage", false);
        authData.addProperty("hasGmail", false);
        authData.addProperty("otp_token", otpToken);
        authData.add("otp_pwd", com.google.gson.JsonNull.INSTANCE);
        authData.addProperty("lock_time", 0);
        authData.add("env", com.google.gson.JsonNull.INSTANCE);
        authData.add("min_engine_version", com.google.gson.JsonNull.INSTANCE);
        authData.add("min_patch_version", com.google.gson.JsonNull.INSTANCE);
        authData.addProperty("verify_status", 0);
        authData.add("unisdk_login_json", com.google.gson.JsonNull.INSTANCE);
        authData.add("token", com.google.gson.JsonNull.INSTANCE);
        authData.addProperty("is_register", true);
        authData.add("entity_id", com.google.gson.JsonNull.INSTANCE);

        byte[] encrypted = com.eastern.netease.crypto.HttpCipher.encrypt(
                authData.toString().getBytes(StandardCharsets.UTF_8));
        byte[] respBytes = x19CorePostRaw(client, "/authentication-otp", encrypted);
        // 认证响应是 HttpCipher 加密的；解密失败多半是钥匙对不上
        byte[] decrypted = com.eastern.netease.crypto.HttpCipher.decrypt(respBytes);
        if (decrypted == null) {

            String raw = new String(respBytes, StandardCharsets.UTF_8);
            Eastern.logger.error("[X19] auth decrypt failed: len={} head-hex={} text={}",
                    respBytes.length, bytesHex(respBytes, 48),
                    raw.substring(0, Math.min(300, raw.length())));
            if (raw.trim().startsWith("{")) {
                try {
                    JsonObject plain = JsonParser.parseString(raw).getAsJsonObject();
                    if (plain.has("message")) {
                        throw new RuntimeException("网易认证失败: " + plain.get("message").getAsString());
                    }
                } catch (RuntimeException re) {
                    if (re.getMessage() != null && re.getMessage().startsWith("网易认证失败")) throw re;
                }
            }
            throw new RuntimeException("认证响应解密失败");
        }
        JsonObject authResult = JsonParser.parseString(new String(decrypted, StandardCharsets.UTF_8))
                .getAsJsonObject();
        if (!authResult.has("entity")) {
            String msg = authResult.has("message") ? authResult.get("message").getAsString() : "未知错误";
            throw new RuntimeException("网易认证失败: " + msg);
        }
        JsonObject authEntity = authResult.getAsJsonObject("entity");
        String realUserId = authEntity.get("entity_id").getAsString();
        String realToken = authEntity.get("token").getAsString();
        String realAccount = authEntity.has("account") && !authEntity.get("account").isJsonNull()
                ? authEntity.get("account").getAsString() : sdkUsername;
        if (realUserId == null || realUserId.isEmpty() || realToken == null || realToken.isEmpty()) {
            throw new RuntimeException("网易认证返回无效凭证");
        }


        synchronized (NeteaseSession.class) {
            state.userId = realUserId;
            state.token = realToken;
            state.username = realAccount;
            state.loginAt = System.currentTimeMillis();
            save();
        }
        Eastern.logger.info("[4399] login success: userId={} username={}", realUserId, realAccount);
        return state;
    }


    private static String randomMacAddress() {
        java.security.SecureRandom random = new java.security.SecureRandom();
        byte[] mac = new byte[6];
        random.nextBytes(mac);
        mac[0] = (byte) ((mac[0] & 0xFE) | 0x02);
        StringBuilder sb = new StringBuilder(17);
        for (int i = 0; i < 6; i++) {
            if (i > 0) sb.append(':');
            sb.append(String.format("%02X", mac[i]));
        }
        return sb.toString();
    }


    private static String randomCpuType() {
        String[] modes = {"", "H", "F", "K", "KF"};
        String[] cpus = {
                "Intel(R) Core(TM) i3-10100", "Intel(R) Core(TM) i3-12100", "Intel(R) Core(TM) i3-13100",
                "Intel(R) Core(TM) i5-10400", "Intel(R) Core(TM) i5-11400", "Intel(R) Core(TM) i5-12400",
                "Intel(R) Core(TM) i5-13400", "Intel(R) Core(TM) i7-10700", "Intel(R) Core(TM) i7-11700",
                "Intel(R) Core(TM) i7-12700", "Intel(R) Core(TM) i9-9900", "Intel(R) Core(TM) i9-10900",
                "Intel(R) Core(TM) i9-12900", "Intel(R) Core(TM) i9-13900", "Intel(R) Core(TM) i9-14900"
        };
        java.util.Random random = new java.util.Random();
        return cpus[random.nextInt(cpus.length)] + modes[random.nextInt(modes.length)];
    }


    private static String randomRamSize() {
        int[] sizes = {4, 6, 8, 16};
        long ram = 1024L * 1024L * 1024L;
        return String.valueOf(sizes[new java.util.Random().nextInt(sizes.length)] * ram);
    }


    private static JsonObject x19CorePost(HttpClient client, String path, byte[] body) throws Exception {
        byte[] raw = x19CorePostRaw(client, path, body);
        JsonObject obj = JsonParser.parseString(new String(raw, StandardCharsets.UTF_8)).getAsJsonObject();
        int code = obj.has("code") ? obj.get("code").getAsInt() : -1;
        if (code != 0) {
            String msg = obj.has("message") ? obj.get("message").getAsString() : "unknown";
            throw new RuntimeException("X19 " + path + " 失败: " + msg);
        }
        return obj;
    }

    private static byte[] x19CorePostRaw(HttpClient client, String path, byte[] body) throws Exception {

        HttpRequest.Builder rb = HttpRequest.newBuilder()
                .uri(URI.create(X19_CORE + path))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json")
                .header("User-Agent", "WPFLauncher/0.0.0.0")
                .POST(HttpRequest.BodyPublishers.ofByteArray(body));
        HttpResponse<byte[]> resp = client.send(rb.build(), HttpResponse.BodyHandlers.ofByteArray());
        if (resp.statusCode() != 200 || resp.body() == null) {
            throw new RuntimeException("X19 HTTP " + resp.statusCode() + " @ " + path);
        }
        return resp.body();
    }


    private static String getGameVersion() {
        String v = cachedGameVersion;
        if (v != null) return v;
        try {
            v = X19ApiClient.fetchLatestGameVersion().join();
        } catch (Exception e) {
            v = "0.0.0";
        }
        cachedGameVersion = v;
        return v;
    }


    private static String bytesHex(byte[] data, int max) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(max, data.length); i++) {
            sb.append(String.format("%02x", data[i]));
        }
        return sb.toString();
    }


    public static int authId() {
        return Skip32Cipher.computeAuthId(Integer.parseInt(state.userId));
    }
}
