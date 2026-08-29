package com.eastern.netease.crypto;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;


// X19 HTTP 登录接口的 AES-CBC 加密：16 把 key 随机挑一把，key 索引藏在最后一个字节的高 4 位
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


    public static byte[] encrypt(byte[] body) {
        try {

            int total = (int) Math.ceil((body.length + 16) / 16.0) * 16;
            byte[] padded = new byte[total];
            System.arraycopy(body, 0, padded, 0, body.length);
            int ivFill = Math.min(16, total - body.length);
            System.arraycopy(IV, 0, padded, body.length, ivFill);


            int keyIdx = RANDOM.nextInt(HTTP_KEYS.length - 1);
            byte marker = (byte) ((keyIdx << 4) | 2);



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


    public static byte[] decrypt(byte[] data) {
        if (data.length < 18) return null;
        try {
            int keyIdx = (data[data.length - 1] >> 4) & 0xF;
            byte[] iv = new byte[16];
            System.arraycopy(data, 0, iv, 0, 16);
            byte[] cipherText = new byte[data.length - 17];
            System.arraycopy(data, 16, cipherText, 0, cipherText.length);



            Cipher cipher = Cipher.getInstance("AES/CBC/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE,
                    new SecretKeySpec(HTTP_KEYS[keyIdx].getBytes(StandardCharsets.US_ASCII), "AES"),
                    new IvParameterSpec(iv));
            byte[] padded = cipher.doFinal(cipherText);


            int found = 0;
            int pos = padded.length - 1;
            while (found < 16 && pos >= 0) {
                if (padded[pos--] != 0) found++;
            }
            if (found < 16) return null;
            int bodyLen = pos + 1;
            byte[] out = new byte[bodyLen];
            System.arraycopy(padded, 0, out, 0, bodyLen);
            return out;
        } catch (Exception e) {
            return null;
        }
    }
}
