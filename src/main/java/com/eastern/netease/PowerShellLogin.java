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


// 用 PowerShell 跑内置 login4399.ps1 做 4399 SDK 登录（取验证码/换 token），输出按 GBK 读
public final class PowerShellLogin {


    private static final Charset PS_CHARSET = Charset.forName("GBK");

    private static volatile boolean extracted = false;

    private PowerShellLogin() {
    }


    private static File stateDir() {
        File dir = new File(MinecraftClient.getInstance().runDirectory,
                Eastern.name + "/netease/ps-state");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }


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


    public static class Captcha {
        public final String id;
        public final byte[] image;

        public Captcha(String id, byte[] image) {
            this.id = id;
            this.image = image;
        }
    }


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
