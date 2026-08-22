package com.eastern.netease;

import com.eastern.Eastern;
import net.minecraft.client.MinecraftClient;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * 4399 ptlogin 的 PowerShell 桥接（内置 NEL 过 202 风控的关键）。
 * <p>
 * 实测结论（2026-08 诊断）：4399 ptlogin 的 202「请稍后再试」风控按 HTTP 客户端指纹拦截——
 * Java JSSE、curl(Schannel) 直发 login.do 均被拦，唯 .NET HttpWebRequest（Windows PowerShell
 * Invoke-WebRequest）稳定通过。因此登录请求委托 powershell.exe（Windows 自带，零依赖）执行。
 * <p>
 * 脚本 assets/eastern/netease/login4399.ps1（首次运行释放到运行目录）：
 * - init：GET loginFrame.do（拿 USESSIONID/phlogact cookie）→ 拉验证码图 → 输出 OK|<cid>
 * - login：POST login.do（明文 popup 表单）→ checkKid → sdk/info → 输出 OK|<uid>|<token>|<username>
 * <p>
 * 关键参数（实测校准）：sdk/info 的 rand_time 必须用 checkKid 返回 URL 里的数字值，
 * 用 "$randTime" 字面量会 10003（Fantnel 源码与线上行为不一致处）。
 */
public final class PowerShellLogin {

    /** PS 5.1 控制台输出编码（中文 Windows 默认 GBK）。 */
    private static final Charset PS_CHARSET = Charset.forName("GBK");

    private static volatile boolean extracted = false;

    private PowerShellLogin() {
    }

    /** 状态目录（cookie/cid/验证码图都放这）。 */
    private static File stateDir() {
        File dir = new File(MinecraftClient.getInstance().runDirectory,
                Eastern.name + "/netease/ps-state");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    /** 脚本文件路径（首次调用从 resources 释放）。 */
    private static synchronized File scriptFile() throws Exception {
        File out = new File(MinecraftClient.getInstance().runDirectory,
                Eastern.name + "/netease/login4399.ps1");
        if (out.exists() && extracted) return out;
        File parent = out.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        try (InputStream in = PowerShellLogin.class.getResourceAsStream(
                "/assets/eastern/netease/login4399.ps1")) {
            if (in == null) {
                throw new IllegalStateException("login4399.ps1 not found in resources");
            }
            Files.copy(in, out.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
        extracted = true;
        return out;
    }

    /** 验证码（cid 与图片字节成对）。 */
    public static class Captcha {
        public final String id;
        public final byte[] image;

        public Captcha(String id, byte[] image) {
            this.id = id;
            this.image = image;
        }
    }

    /** 登录结果（4399 侧凭证，供 SAuth/X19 换真实网易 token）。 */
    public static class Credential {
        public final String uid;
        public final String token;
        public final String username;
        public final String time;

        public Credential(String uid, String token, String username, String time) {
            this.uid = uid;
            this.token = token;
            this.username = username;
            this.time = time;
        }
    }

    /**
     * init：拉验证码（PS 内完成 loginFrame cookie + 验证码图下载）。
     * 验证码图在 stateDir/captcha.png，返回 Captcha。
     */
    public static CompletableFuture<Captcha> fetchCaptcha() {
        return CompletableFuture.supplyAsync(() -> {
            try {
                String out = exec("init", null, null, null, 45);
                if (!out.startsWith("OK|")) {
                    throw new RuntimeException(out.length() > 3 ? out.substring(4) : "init 失败");
                }
                String cid = out.substring(3).trim();
                byte[] img = Files.readAllBytes(Path.of(
                        new File(stateDir(), "captcha.png").getPath()));
                if (img.length == 0) throw new RuntimeException("验证码图为空");
                return new Captcha(cid, img);
            } catch (Exception e) {
                throw new RuntimeException("验证码获取失败: " + e.getMessage(), e);
            }
        }, com.eastern.netease.NeteaseSession.loginExecutor());
    }

    /**
     * login：提交账号密码验证码（PS 内完成 login.do → checkKid → sdk/info）。
     * 返回 4399 uid/token/username。
     */
    public static CompletableFuture<Credential> login(String user, String pass, String captcha) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                String out = exec("login", user, pass, captcha, 90);
                if (!out.startsWith("OK|")) {
                    throw new RuntimeException(out.length() > 3 ? out.substring(4) : "登录失败");
                }
                String[] parts = out.substring(3).trim().split("\\|");
                if (parts.length < 4) throw new RuntimeException("登录结果格式错误");
                return new Credential(parts[0], parts[1], parts[2], parts[3]);
            } catch (Exception e) {
                throw new RuntimeException(e.getMessage() == null ? "登录失败" : e.getMessage(), e);
            }
        }, com.eastern.netease.NeteaseSession.loginExecutor());
    }

    /** 执行 PS 脚本并取 stdout 首行（OK|.../ERR|...）。 */
    private static String exec(String mode, String user, String pass, String captcha,
                               int timeoutSec) throws Exception {
        File script = scriptFile();
        File dir = stateDir();

        ProcessBuilder pb = new ProcessBuilder(
                "C:\\Windows\\System32\\WindowsPowerShell\\v1.0\\powershell.exe",
                "-NoProfile", "-ExecutionPolicy", "Bypass",
                "-File", script.getAbsolutePath(),
                "-Mode", mode,
                "-StateDir", dir.getAbsolutePath());
        if (user != null) {
            pb.command().add("-User");
            pb.command().add(user);
        }
        if (pass != null) {
            pb.command().add("-Pass");
            pb.command().add(pass);
        }
        if (captcha != null) {
            pb.command().add("-Captcha");
            pb.command().add(captcha);
        }
        pb.redirectErrorStream(false);
        pb.directory(dir);

        Eastern.logger.info("[PS4399] mode={} dir={}", mode, dir);
        Process proc = pb.start();

        StringBuilder stdout = new StringBuilder();
        try (java.io.BufferedReader reader = new java.io.BufferedReader(
                new java.io.InputStreamReader(proc.getInputStream(), PS_CHARSET))) {
            String line;
            String result = null;
            while ((line = reader.readLine()) != null) {
                if (result == null && (line.startsWith("OK|") || line.startsWith("ERR|"))) {
                    result = line;
                } else {
                    Eastern.logger.debug("[PS4399] {}", line);
                }
            }
            stdout.append(result == null ? "ERR|无输出" : result);
        }

        if (!proc.waitFor(timeoutSec, TimeUnit.SECONDS)) {
            proc.destroyForcibly();
            throw new RuntimeException("PowerShell 超时");
        }
        String out = stdout.toString().trim();
        Eastern.logger.info("[PS4399] result: {}", out);
        return out;
    }
}
