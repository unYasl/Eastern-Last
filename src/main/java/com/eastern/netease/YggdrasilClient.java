package com.eastern.netease;

import com.eastern.Eastern;
import com.eastern.netease.crypto.ChaCha8;
import com.eastern.netease.crypto.NeteaseBinary;
import com.eastern.netease.crypto.Skip32Cipher;
import com.google.gson.JsonArray;
import com.google.gson.JsonParser;

import javax.crypto.Cipher;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.concurrent.CompletableFuture;
import java.util.zip.CRC32;

/**
 * 网易 Yggdrasil join server 认证（Nirvana StandardYggdrasil + YggdrasilGenerator 1:1 移植）。
 * <p>
 * 流程：
 * 1. GET https://x19.update.netease.com/authserver.list → [{ip, port}]
 * 2. TCP 连接：读 16B loginSeed + 256B RSA 块（2B 小端长度帧，共 272B）
 * 3. InitializeMessage：authId + AES-ECB(loginSeed, authToken) + SHA256(sign) + RSA 签名
 * 4. JoinMessage(type=9)：gameId/serverId/版本/time/hash/modInfo，ChaCha8 加密
 *    包格式（PackMessage）：[2B LE len][enc: 4B CRC32 + 1B type + 3×0x88 + data]
 * <p>
 * 真实 salt 值来自 fantnel-master 开源源码（Nirvana.Cipher）：
 * - YggdrasilGenerator.TcpSalt / McVersionSalt
 * - UserProfile.TokenKey
 */
public final class YggdrasilClient {

    /** "163 NetEase\n"（12 字节 nonce，StandardYggdrasil.ChaChaNonce） */
    private static final byte[] CHACHA_NONCE = "163 NetEase\n".getBytes(StandardCharsets.UTF_8);

    /** YggdrasilGenerator.TcpSalt（fantnel-master 开源值） */
    private static final byte[] TCP_SALT = {
            0x2F, (byte) 0x84, (byte) 0xAE, (byte) 0xA3, (byte) 0x99, 0x21, 0x29, 0x26,
            (byte) 0xDA, (byte) 0xBF, (byte) 0x95, (byte) 0xA3, (byte) 0xAB, (byte) 0xAF, 0x37, (byte) 0xE0
    };

    /** YggdrasilGenerator.McVersionSalt（fantnel-master 开源值） */
    private static final byte[] MC_VERSION_SALT = {
            0x01, 0x00, 0x04, (byte) 0x80, (byte) 0xD2, 0x3E, (byte) 0xF7, 0x11, 0x01
    };

    /** UserProfile.TokenKey（fantnel-master 开源值，与 token 等长 XOR） */
    private static final byte[] TOKEN_KEY = {
            (byte) 0xAC, 0x24, (byte) 0x9C, 0x69, (byte) 0xC7, 0x2C, (byte) 0xB3, (byte) 0xB4,
            0x4E, (byte) 0xC0, (byte) 0xCC, 0x6C, 0x54, 0x3A, (byte) 0x81, (byte) 0x95
    };

    private static final int CLIENT_KEY_LENGTH = 19;
    private static final int CHECK_SUM_LENGTH = 32;
    private static final byte[] PRC_CHECK = {'[', ']'};

    /** X19.Channel */
    private static final String CHANNEL = "netease";

    /** YggdrasilGenerator 内置 RSA 密钥对（fantnel-master 开源值） */
    private static final String PUBLIC_KEY_B64 =
            "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEA4HJFrYdVTeoSvH6qsnJElfXuf7FnxxFQdz3gRCs66LDrZfaoGoWt2e/aGIOv8uGHliBWnZP42Ike9Qf5aiYVtQ4mlj2bXZjifHG35LlS1Bq6yCA6k1WevWcrGWOuLzny3jo8Wbdi0lIFMTT2hN98sF2k4YcvyE9zhqxfRNFGVI5kLyxm9CeTKAXGBU5mw3yQWJ8cPRR4866jpGGOhBWlJdilWt2NES9bid8SbhTT55wqumnVO5J5/DaMyTgKIQngH7NyZQljAhdK5I23dzpGop322n2eQ+mTNLuquwU453o1cbyQobgC6vh5/F1QT2INBR2qYCnRzzJ6hrhE5kIMZwIDAQAB";
    private static final String PRIVATE_KEY_B64 =
            "MIIEvAIBADANBgkqhkiG9w0BAQEFAASCBKYwggSiAgEAAoIBAQDobJGIddxcs08xzTIVFanc4/84J1DbxiW7wLokIrap3txzyyMXj+AcDa8jLopLJkMg9rZLzL50Dwp+hmTTgiIcjkM1DVREsRBltzqjVNyiYPL2VGHLn+/eEivjhLNWUMcWrlAoJ5JJBi22oGPLlKDVJpg33JPI5nPZpwufdB0ecn2V0CAeeGyswQyAaqIjoiYOoP3HipjEYGQHp1RsADf4ozGRgv+2HGiSOyhlv00ixnF0nRUTzVh18ka0N3LdLMpAN/YAPkO8tmoWp0asyU3X+nyZFd29povvrRy4rL1lYmo8jdpfpSL+Yk+9+RybjBAhXRx6uDoBxaa2kwE4fyrrAgMBAAECggEAWT42szruHfoLkofDjyz+R/6TZLBT788pdeoOjwl1McyMwTlihA2Oc7cdZFjeaPSMGgAhBwHarx2HXgWkeUIibuyBCcHQdX+3WBb+wPA4t3CaWdMUqecDZzV6/KVbZu0lRKQxyvlGxhtFOjZjmyu6hZ2IHQrpA97Y5N2rLNKcy69W+QYJZappmBfbVgWM0NRmgmpg6siQ0Cm6Ryil3SBAPBVv+EUPiD9jdXbtVq7VwN4YmwUGScp2Fib1oUnqEAja1hfihVnRFQ246nKXhIc/YVrNmwBrxAVwaaPFRka6XjKkSF0WVbpqQLXhbY1fS8FoXGpVhiF6o4rTQJbpQxhQgQKBgQD7XysfPNt9G63gTrkZvjvEk5LKsRG42MAYEkuzxEal9E/AQv0jJrk0f1WO09hCcYQeaOQXhM9mezNQv5jXEnmepXqM3NTw1Di5yh3uvjSXQjdUt+7haNw+QjggBqZxyQZjtadYairSzfmWe7OwJIkCmdgaJKxm4qMExk9kUgApGwKBgQDstBdJHU/KEBqVpsIlu185vFFuaAvxiHjXHqGwytJMQ/5aVqaphIiQCAxaEogPSzPSm28UHVQiZeFO059EKOpSJscW4pV95Dr5BAbHuYecacqnZKbQqb69//Cfpne9tGYXlmP6QnYfPoc4wYfTfPyU2x3KtDhVxtEDutpSNU1ycQKBgBabWn92s66uvJZ9vfvotetZ8ku0XQmoxK3lh1Vlg40NSdbar3Vn2CQ2h3VO7BYdq2oouMq8sQJgdh7+/DnreXChJUJh4ey+yVM8MDD5fjhURjGiUSOIkLYwsmd+8Z0uHRr+jUxQUAWhbJ7yBRkEUCYhu+OuBKtEGrElPKKjFUydAoGAQLj9pQBe0OGWY1U1wRt67k6P9aB9o42tfSTjEXRkDHaLFiibab7TmI6a0gY/Le9iPDREKzvZxY4WDXfYFNMbP1tbFObf+Yxuk6iGMhaI/jvvLdZXxrajcVCKex0JoNWzFMAKlmOV6PUwBFTmzu1eI1XGz6Z3wPycKmjtSY1JoAECgYBBOfaUDMaG1xLzv+q1jPPs2U4lXPK2BXFE5RaliUGC+LIQREXPishII2LYFW3gtXj5QWfIGq6x0d6ca6Bja2vYRDDe5tlT/2VbZahiHpb2PYL/2WgeoHl7sT9Bb/nsKyo85Sv+doop6huy4+aeTiQHgrGR9JYMVBSIx6Q8Tt5phA==";

    public record GameProfile(String gameId, String gameVersion, String bootstrapMd5,
                              String datFileMd5, String modInfo, int userId, String userToken) {
    }

    public record AuthServer(String ip, int port) {
    }

    public record JoinResult(boolean success, String message) {
    }

    private YggdrasilClient() {
    }

    /** join server（服务器连接认证）。success=false 时 message 带错误。 */
    public static CompletableFuture<JoinResult> joinServer(GameProfile profile, String serverId,
                                                           String x19GameVersion, String crcSalt) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                AuthServer server = randomAuthServer();
                try (Socket socket = new Socket()) {
                    socket.connect(new InetSocketAddress(server.ip(), server.port()), 10000);
                    socket.setSoTimeout(15000);
                    InputStream in = socket.getInputStream();
                    OutputStream out = socket.getOutputStream();

                    // 1. InitializeConnection：读 2B LE 帧 = 16B loginSeed + 256B RSA 块
                    byte[] frame = NeteaseBinary.readFramed(in);
                    if (frame.length < 272) throw new IllegalStateException("Invalid Response Length");
                    byte[] loginSeed = new byte[16];
                    byte[] signContent = new byte[256];
                    System.arraycopy(frame, 0, loginSeed, 0, 16);
                    System.arraycopy(frame, 16, signContent, 0, 256);

                    byte[] initMessage = buildInitializeMessage(profile, loginSeed, signContent,
                            x19GameVersion, crcSalt);
                    out.write(initMessage);
                    out.flush();

                    byte[] statusFrame = NeteaseBinary.readFramed(in);
                    if (statusFrame.length < 1) throw new IllegalStateException("Empty Response");
                    int status = statusFrame[0] & 0xFF;
                    if (status != 0) {
                        return new JoinResult(false, "Initialization failed: 0x"
                                + Integer.toHexString(status));
                    }

                    // 2. MakeRequest：ChaCha8 加密的 type=9 JoinMessage
                    byte[] authToken = authToken(profile.userToken());
                    ChaCha8 packer = new ChaCha8(concat(authToken, loginSeed), CHACHA_NONCE);
                    ChaCha8 unpacker = new ChaCha8(concat(loginSeed, authToken), CHACHA_NONCE);
                    byte[] joinMessage = buildJoinMessage(profile, serverId, loginSeed,
                            x19GameVersion, crcSalt);
                    byte[] packet = packMessage(packer, (byte) 9, joinMessage);
                    out.write(packet);
                    out.flush();

                    // 3. 读响应帧体并解包校验（type=9 且首字节 0x00）
                    byte[] respFrame = NeteaseBinary.readFramed(in);
                    Unpacked unpacked = unpackMessage(unpacker, respFrame);
                    if (unpacked.type() != 9 || unpacked.data().length < 1 || unpacked.data()[0] != 0x00) {
                        return new JoinResult(false, "Join failed: type=" + unpacked.type()
                                + " code=" + toHex(unpacked.data()));
                    }
                    return new JoinResult(true, null);
                }
            } catch (Exception e) {
                Eastern.logger.warn("[Yggdrasil] join failed: {}", e.getMessage());
                return new JoinResult(false, e.getMessage());
            }
        });
    }

    /** authserver.list → 随机一个认证服务器（StandardYggdrasil.RandomAuthServer） */
    private static AuthServer randomAuthServer() throws Exception {
        String body = simpleGet("https://x19.update.netease.com/authserver.list");
        JsonArray arr = JsonParser.parseString(body).getAsJsonArray();
        if (arr.size() == 0) throw new IllegalStateException("Not StandardYggdrasil Servers Found.");
        var e = arr.get((int) (Math.random() * arr.size())).getAsJsonObject();
        return new AuthServer(e.get("ip").getAsString(), e.get("port").getAsInt());
    }

    /** GenerateInitializeMessage（BuildSign + RSA 验签 + 签名回复）。 */
    private static byte[] buildInitializeMessage(GameProfile profile, byte[] loginSeed,
                                                 byte[] signContent, String x19GameVersion,
                                                 String crcSalt) throws Exception {
        int authId = Skip32Cipher.computeAuthId(profile.userId());
        byte[] authToken = authToken(profile.userToken());

        byte[] encryptedSeed = aesNoPadding(loginSeed, authToken);
        byte[] sign = buildSign(profile, authId, encryptedSeed, x19GameVersion, crcSalt);
        byte[] signHash = sha256(sign);

        // RSA 公钥验签 signContent：前 19B = clientKey，后 32B = sha256(loginSeed)
        byte[] decrypted = rsaPublic(signContent);
        if (decrypted.length < CLIENT_KEY_LENGTH + CHECK_SUM_LENGTH) {
            throw new IllegalArgumentException("Invalid sign content length");
        }
        byte[] clientKey = new byte[CLIENT_KEY_LENGTH];
        System.arraycopy(decrypted, 0, clientKey, 0, CLIENT_KEY_LENGTH);
        byte[] checkSum = new byte[CHECK_SUM_LENGTH];
        System.arraycopy(decrypted, CLIENT_KEY_LENGTH, checkSum, 0, CHECK_SUM_LENGTH);
        if (!java.util.Arrays.equals(checkSum, sha256(loginSeed))) {
            throw new IllegalStateException("CheckSum validation failed");
        }
        byte[] signData = rsaPrivate(concat(clientKey, signHash));

        // 注意：X19.GameVersion 这里用大端 ShortString（原版 WriteShortString(v, false)）
        NeteaseBinary body = new NeteaseBinary()
                .writeInt(authId)
                .writeBytes(encryptedSeed)
                .writeShortStringBE(x19GameVersion)
                .writeString(CHANNEL)
                .writeBytes(TCP_SALT)
                .writeShortBytes(signData)
                .writeString(profile.gameVersion())
                .writeBytes(MC_VERSION_SALT);
        return body.toFramed();
    }

    /** BuildSign（InitializeMessage 的签名内容）。 */
    private static byte[] buildSign(GameProfile profile, int authId, byte[] seed,
                                    String x19GameVersion, String crcSalt) {
        return new NeteaseBinary()
                .writeInt(authId)
                .writeBytes(seed)
                .writeBytes(x19GameVersion.getBytes(StandardCharsets.UTF_8))
                .writeBytes(CHANNEL.getBytes(StandardCharsets.UTF_8))
                .writeBytes(crcSalt.getBytes(StandardCharsets.UTF_8))
                .writeBytes(profile.gameVersion().getBytes(StandardCharsets.UTF_8))
                .writeBytes(MC_VERSION_SALT)
                .toBytes();
    }

    /** GenerateJoinMessage（type=9 载荷）。 */
    private static byte[] buildJoinMessage(GameProfile profile, String serverId, byte[] loginSeed,
                                           String x19GameVersion, String crcSalt) throws Exception {
        int time = (int) (System.currentTimeMillis() / 1000);
        // BuildHashData："{X19版本}{游戏版本}{时间}{crcSalt}{modInfo}{bootstrapMd5}{datMd5}[]"
        //   + userId 小端 4 字节 + loginSeed → SHA-256
        String hashSource = x19GameVersion + profile.gameVersion() + time + crcSalt
                + profile.modInfo() + profile.bootstrapMd5() + profile.datFileMd5() + "[]";
        byte[] hashData = sha256(concat(concat(hashSource.getBytes(StandardCharsets.UTF_8),
                intToBytesLE(profile.userId())), loginSeed));

        return new NeteaseBinary()
                .writeLong(Long.parseLong(profile.gameId()))
                .writeString(serverId)
                .writeString(x19GameVersion)
                .writeString(profile.gameVersion())
                .writeInt(time)
                .writeBytes(hashData)
                .writeShortString(profile.modInfo())
                .writeShortString("[]")
                .writeShort(0)
                .writeString(CHANNEL)
                .toBytes();
    }

    /* ===== ChaCha 消息包装（YggdrasilExtensions PackMessage/UnpackMessage 1:1） ===== */

    /**
     * PackMessage：帧 = [2B LE 长度][加密部分: 4B CRC32 + 1B type + 3×0x88 + data]。
     * CRC32 覆盖 type..data（加密前），System.IO.Hashing.Crc32 字节序 = 大端。
     */
    private static byte[] packMessage(ChaCha8 packer, byte type, byte[] data) {
        byte[] message = new byte[data.length + 10];
        int len = message.length - 2;
        message[0] = (byte) (len & 0xFF);
        message[1] = (byte) ((len >> 8) & 0xFF);
        message[6] = type;
        message[7] = (byte) 136;
        message[8] = (byte) 136;
        message[9] = (byte) 136;
        System.arraycopy(data, 0, message, 10, data.length);

        byte[] crc = crc32BigEndian(message, 6, message.length - 6);
        System.arraycopy(crc, 0, message, 2, 4);

        byte[] enc = packer.processBytes(java.util.Arrays.copyOfRange(message, 2, message.length));
        System.arraycopy(enc, 0, message, 2, enc.length);
        return message;
    }

    private record Unpacked(byte type, byte[] data) {
    }

    /**
     * UnpackMessage：输入为去掉 2B 长度头的帧体（从 CRC 开始）。
     * 解密全部 → 校验 CRC32(data[4..]) == data[0..4] → type=data[4]，载荷=data[8..]。
     */
    private static Unpacked unpackMessage(ChaCha8 unpacker, byte[] frame) {
        byte[] data = unpacker.processBytes(frame);

        byte[] crc = crc32BigEndian(data, 4, data.length - 4);
        for (int i = 0; i < 4; i++) {
            if (crc[i] != data[i]) throw new RuntimeException("Unpacking failed");
        }
        byte type = data[4];
        byte[] payload = new byte[data.length - 8];
        System.arraycopy(data, 8, payload, 0, payload.length);
        return new Unpacked(type, payload);
    }

    /** CRC32（zlib 同款）→ 大端 4 字节（对齐 System.IO.Hashing.Crc32）。 */
    private static byte[] crc32BigEndian(byte[] buf, int off, int len) {
        CRC32 crc = new CRC32();
        crc.update(buf, off, len);
        long v = crc.getValue();
        return new byte[]{
                (byte) ((v >>> 24) & 0xFF),
                (byte) ((v >>> 16) & 0xFF),
                (byte) ((v >>> 8) & 0xFF),
                (byte) (v & 0xFF)
        };
    }

    /* ===== 加密原语 ===== */

    /** authToken = ASCII(token) XOR TokenKey（等长，token 必须为 16 字节）。 */
    private static byte[] authToken(String userToken) {
        byte[] ascii = userToken.getBytes(StandardCharsets.US_ASCII);
        if (ascii.length != TOKEN_KEY.length) {
            throw new IllegalArgumentException("token 长度必须为 " + TOKEN_KEY.length
                    + " 字节（当前 " + ascii.length + "）");
        }
        byte[] out = new byte[ascii.length];
        for (int i = 0; i < ascii.length; i++) {
            out[i] = (byte) (ascii[i] ^ TOKEN_KEY[i]);
        }
        return out;
    }

    /** .NET AesNoPadding.Encrypt：AES-ECB-NoPadding。 */
    private static byte[] aesNoPadding(byte[] data, byte[] key) throws Exception {
        javax.crypto.spec.SecretKeySpec spec = new javax.crypto.spec.SecretKeySpec(key, "AES");
        Cipher cipher = Cipher.getInstance("AES/ECB/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, spec);
        return cipher.doFinal(data);
    }

    /** RSA 公钥验签（Pkcs1Encoding Init(false)）。 */
    private static byte[] rsaPublic(byte[] data) throws Exception {
        PublicKey key = KeyFactory.getInstance("RSA")
                .generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(PUBLIC_KEY_B64)));
        Cipher cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding");
        cipher.init(Cipher.DECRYPT_MODE, key);
        return cipher.doFinal(data);
    }

    /** RSA 私钥签名（Pkcs1Encoding Init(true)）。 */
    private static byte[] rsaPrivate(byte[] data) throws Exception {
        PrivateKey key = KeyFactory.getInstance("RSA")
                .generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(PRIVATE_KEY_B64)));
        Cipher cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding");
        cipher.init(Cipher.ENCRYPT_MODE, key);
        return cipher.doFinal(data);
    }

    private static byte[] sha256(byte[] data) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(data);
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] out = new byte[a.length + b.length];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }

    /** .NET BitConverter.GetBytes(int)：小端 */
    private static byte[] intToBytesLE(int v) {
        return new byte[]{(byte) v, (byte) (v >> 8), (byte) (v >> 16), (byte) (v >> 24)};
    }

    private static String toHex(byte[] data) {
        StringBuilder sb = new StringBuilder();
        for (byte b : data) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    private static String simpleGet(String url) throws Exception {
        java.net.http.HttpClient client = java.net.http.HttpClient.newHttpClient();
        java.net.http.HttpResponse<String> resp = client.send(
                java.net.http.HttpRequest.newBuilder(java.net.URI.create(url)).GET().build(),
                java.net.http.HttpResponse.BodyHandlers.ofString());
        return resp.body();
    }
}
