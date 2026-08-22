package com.eastern.netease.crypto;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;

/**
 * X19 网关请求签名（Nirvana.WPFLauncher.Utils TokenUtil 1:1 移植）。
 * <p>
 * 算法（盐 "0eGsBkhl"）：
 * 1. md5 = MD5( md5hex(userToken) + body + "0eGsBkhl" + path )
 * 2. bin = md5hex 每字符转 8 位二进制串
 * 3. rotated = bin[6:] + bin[:6]
 * 4. 对 md5 的 ASCII 字节：每 8 位一组按位组装成 byte，与 md5 字节 XOR（最多前 16 组）
 * 5. token = base64(前 12 字节) + "1"，'+'→'m'，'/'→'o'
 * 请求头：user-id / user-token
 */
public final class X19TokenSigner {

    private static final byte[] SALT = "0eGsBkhl".getBytes(StandardCharsets.UTF_8);
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private X19TokenSigner() {
    }

    /** 生成请求头（TokenUtil.Compute(path, body, userId, userToken)） */
    public static Map<String, String> sign(String requestPath, String body, String userId, String userToken) {
        String path = requestPath.startsWith("/") ? requestPath : "/" + requestPath;

        byte[] tokenMd5 = md5Hex(userToken).toLowerCase().getBytes(StandardCharsets.UTF_8);
        byte[] bodyBytes = body == null ? new byte[0] : body.getBytes(StandardCharsets.UTF_8);
        byte[] pathBytes = path.getBytes(StandardCharsets.UTF_8);

        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream(
                tokenMd5.length + bodyBytes.length + SALT.length + pathBytes.length);
        bos.writeBytes(tokenMd5);
        bos.writeBytes(bodyBytes);
        bos.writeBytes(SALT);
        bos.writeBytes(pathBytes);

        String md5 = md5HexBytes(bos.toByteArray()).toLowerCase();
        String bin = hexToBinary(md5);
        String rotated = bin.substring(6) + bin.substring(0, 6);
        byte[] md5Bytes = md5.getBytes(StandardCharsets.UTF_8);
        xorBinaryBlock(rotated, md5Bytes);

        String token = java.util.Base64.getEncoder().encodeToString(
                java.util.Arrays.copyOfRange(md5Bytes, 0, 12)) + "1";
        token = token.replace('+', 'm').replace('/', 'o');

        Map<String, String> headers = new HashMap<>();
        headers.put("user-id", userId);
        headers.put("user-token", token);
        return headers;
    }

    /** 无登录态签名（token: false 的接口） */
    public static Map<String, String> signAnonymous(String requestPath, String body) {
        return sign(requestPath, body, "", "");
    }

    private static void xorBinaryBlock(String secretBin, byte[] data) {
        int blocks = secretBin.length() / 8;
        for (int i = 0; i < blocks && i < data.length; i++) {
            int segEnd = Math.min(8, secretBin.length() - i * 8);
            int b = 0;
            for (int j = 0; j < segEnd; j++) {
                char c = secretBin.charAt(i * 8 + (segEnd - 1 - j));
                if (c == '1') {
                    b |= (1 << j);
                }
            }
            data[i] ^= (byte) b;
        }
    }

    private static String hexToBinary(String hex) {
        StringBuilder sb = new StringBuilder(hex.length() * 8);
        for (int i = 0; i < hex.length(); i++) {
            sb.append(String.format("%8s", Integer.toBinaryString(hex.charAt(i))).replace(' ', '0'));
        }
        return sb.toString();
    }

    public static String md5Hex(String s) {
        return md5HexBytes(s.getBytes(StandardCharsets.UTF_8));
    }

    private static String md5HexBytes(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(data);
            StringBuilder sb = new StringBuilder(32);
            for (byte b : digest) {
                sb.append(HEX[(b >> 4) & 0xF]).append(HEX[b & 0xF]);
            }
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
