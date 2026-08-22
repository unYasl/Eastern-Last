package com.eastern.netease.crypto;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;

/**
 * X19 HTTP 加密层（Nirvana.WPFLauncher.Http.HttpUtil 1:1 移植）。
 * <p>
 * 用于 /authentication-otp 等接口的请求体加密与响应解密：
 * - 16 组 AES-128 密钥，请求方随机选一组，密钥索引放在报文末字节
 * - IV 固定 "szkgpbyimxavqjcn"，同时也是填充标记
 * - 自定义填充：明文补齐到 16 倍数（最少 +16），尾部填 IV 字节 + 0x00
 * - 解密后从尾部数 16 个非零字节（IV 标记）定位原始数据边界
 * <p>
 * 报文结构：[16B IV][AES-CBC 密文（含 PKCS7）][1B 密钥标记]
 */
public final class HttpCipher {

    private static final String[] HTTP_KEYS = {
            "MK6mipwmOUedplb6", "OtEylfId6dyhrfdn", "VNbhn5mvUaQaeOo9", "bIEoQGQYjKd02U0J",
            "fuaJrPwaH2cfXXLP", "LEkdyiroouKQ4XN1", "jM1h27H4UROu427W", "DhReQada7gZybTDk",
            "ZGXfpSTYUvcdKqdY", "AZwKf7MWZrJpGR5W", "amuvbcHw38TcSyPU", "SI4QotspbjhyFdT0",
            "VP4dhjKnDGlSJtbB", "UXDZx4KhZywQ2tcn", "NIK73ZNvNqzva4kd", "WeiW7qU766Q1YQZI"
    };

    private static final byte[] IV = "szkgpbyimxavqjcn".getBytes(StandardCharsets.US_ASCII);
    private static final SecureRandom RANDOM = new SecureRandom();

    private HttpCipher() {
    }

    /** HttpEncrypt：body → [16B IV][密文][1B key 标记]。 */
    public static byte[] encrypt(byte[] body) {
        try {
            // 补齐到 16 倍数（最少 +16），尾部填 IV 字节，剩余填 0
            int total = (int) Math.ceil((body.length + 16) / 16.0) * 16;
            byte[] padded = new byte[total];
            System.arraycopy(body, 0, padded, 0, body.length);
            int ivFill = Math.min(16, total - body.length);
            System.arraycopy(IV, 0, padded, body.length, ivFill);

            // 随机密钥（0..14，与 C# Random.Next(0, len-1) 一致）
            int keyIdx = RANDOM.nextInt(HTTP_KEYS.length - 1);
            byte marker = (byte) ((keyIdx << 4) | 2);

            // C# Aes.Padding = PaddingMode.None：数据已手动补齐到 16 倍数，绝不能再加 PKCS7
            // （多一块填充会导致服务器侧 body 边界错位，认证必失败）
            Cipher cipher = Cipher.getInstance("AES/CBC/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE,
                    new SecretKeySpec(HTTP_KEYS[keyIdx].getBytes(StandardCharsets.US_ASCII), "AES"),
                    new IvParameterSpec(IV));
            byte[] encrypted = cipher.doFinal(padded);

            byte[] out = new byte[16 + encrypted.length + 1];
            System.arraycopy(IV, 0, out, 0, 16);
            System.arraycopy(encrypted, 0, out, 16, encrypted.length);
            out[out.length - 1] = marker;
            return out;
        } catch (Exception e) {
            throw new RuntimeException("HttpEncrypt failed: " + e.getMessage(), e);
        }
    }

    /** HttpDecrypt：[16B IV][密文][1B key 标记] → body。 */
    public static byte[] decrypt(byte[] data) {
        if (data.length < 18) return null;
        try {
            int keyIdx = (data[data.length - 1] >> 4) & 0xF;
            byte[] iv = new byte[16];
            System.arraycopy(data, 0, iv, 0, 16);
            byte[] cipherText = new byte[data.length - 17];
            System.arraycopy(data, 16, cipherText, 0, cipherText.length);

            // C# Aes.Padding = PaddingMode.None：服务器密文无 PKCS7 填充，
            // 用 PKCS5Padding 解密必抛 BadPadding（之前"认证响应解密失败"的根因）
            Cipher cipher = Cipher.getInstance("AES/CBC/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE,
                    new SecretKeySpec(HTTP_KEYS[keyIdx].getBytes(StandardCharsets.US_ASCII), "AES"),
                    new IvParameterSpec(iv));
            byte[] padded = cipher.doFinal(cipherText);

            // 从尾部数 16 个非零字节（IV 标记），跳过 0 填充
            int found = 0;
            int pos = padded.length - 1;
            while (found < 16 && pos >= 0) {
                if (padded[pos--] != 0) found++;
            }
            if (found < 16) return null; // 标记不完整，数据异常
            int bodyLen = pos + 1;
            byte[] out = new byte[bodyLen];
            System.arraycopy(padded, 0, out, 0, bodyLen);
            return out;
        } catch (Exception e) {
            return null;
        }
    }
}
