package com.eastern.netease.proxy;

import com.eastern.Eastern;
import com.eastern.netease.proxy.FrameCodec.Reader;
import com.eastern.netease.proxy.FrameCodec.Writer;

import javax.crypto.Cipher;
import javax.crypto.CipherInputStream;
import javax.crypto.CipherOutputStream;
import javax.crypto.KeyGenerator;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.function.Consumer;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * 网易 MITM 连接（Nirvana GameConnection + ClientHandler/ServerHandler 1:1 移植）。
 * <p>
 * 拦截规则：
 * - CHandshake(SB/Handshake/0)：改写地址为 ForwardAddress+FML 标记、端口为 ForwardPort
 * - CPacketLoginStart(SB/Login/0)：用户名替换为网易角色名
 * - SPacketEncryptionRequest(CB/Login/1)：生成 secretKey → certification=sha1(serverId+secret+pubkey)
 *   → onJoinServer 回调（Yggdrasil 认证）→ 代理伪装客户端完成加密握手 → 服务器侧启用 AES/CFB8 → 拦截
 * - SPacketEnableCompression(CB/Login/3)：服务器侧启用 zlib → 拦截（客户端侧永远明文不压缩）
 * - SPacketLoginSuccess(CB/Login/2)：转发 + 状态推进（Configuration/Play）
 * <p>
 * 客户端↔代理：明文无压缩；代理↔服务器：AES/CFB8 加密 + zlib 压缩。
 */
public class GameConnection {

    private final NeteaseProxy proxy;
    private final Socket clientSocket;
    private volatile Socket serverSocket;

    private volatile InputStream clientIn;
    private volatile OutputStream clientOut;
    private volatile InputStream serverIn;
    private volatile OutputStream serverOut;

    private volatile boolean serverEncrypted = false;
    private volatile boolean serverCompressed = false;
    private volatile int compressionThreshold = -1;

    private volatile int protocolVersion = -1;
    // 0=Handshake 1=Status 2=Login 3=Configuration 4=Play。
    // 握手 intent=3（Transfer，1.20.5+，ViaFabricPlus 重连/服务器转移用）归入 2=Login。
    private volatile int state = 0;

    private volatile boolean closed = false;
    private final Object serverWriteLock = new Object();

    public GameConnection(NeteaseProxy proxy, Socket clientSocket) {
        this.proxy = proxy;
        this.clientSocket = clientSocket;
    }

    /** 连接真实服务器并启动双向转发线程。 */
    public void prepare() {
        Thread serverConnect = new Thread(() -> {
            try {
                Socket sock = new Socket();
                sock.connect(new java.net.InetSocketAddress(
                        proxy.getConfig().getForwardAddress(), proxy.getConfig().getForwardPort()), 30000);
                sock.setTcpNoDelay(true);
                sock.setKeepAlive(true);
                this.serverSocket = sock;
                this.serverIn = sock.getInputStream();
                this.serverOut = sock.getOutputStream();
            } catch (Exception e) {
                Eastern.logger.warn("[NeteaseProxy] connect remote failed: {}", e.getMessage());
                shutdown();
            }
        }, "Netease-Connect");
        serverConnect.start();
        try {
            serverConnect.join(31000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (serverSocket == null || serverSocket.isClosed()) {
            shutdown();
            return;
        }

        try {
            this.clientIn = clientSocket.getInputStream();
            this.clientOut = clientSocket.getOutputStream();
        } catch (Exception e) {
            shutdown();
            return;
        }

        Thread clientThread = new Thread(this::clientLoop, "Netease-Client-" + clientSocket.getPort());
        Thread serverThread = new Thread(this::serverLoop, "Netease-Server-" + clientSocket.getPort());
        clientThread.setDaemon(true);
        serverThread.setDaemon(true);
        serverThread.start();
        clientThread.start();
    }

    /* ===== 客户端 → 服务器 ===== */

    private void clientLoop() {
        try {
            while (!closed) {
                byte[] frame = FrameCodec.readFrame(clientIn);
                if (frame == null) break;
                handleClientPacket(frame);
            }
        } catch (Exception e) {
            Eastern.logger.debug("[NeteaseProxy] client loop end: {}", e.getMessage());
        } finally {
            shutdown();
        }
    }

    private void handleClientPacket(byte[] payload) {
        Reader r = new Reader(payload);
        int packetId = r.readVarInt();

        // CHandshake：ServerBound/Handshake/0
        if (state == 0 && packetId == 0) {
            try {
                protocolVersion = r.readVarInt();
                String address = r.readString();
                int port = r.readUnsignedShort();
                int nextState = r.readVarInt();
                // 1.20.5+ ConnectionIntent：1=Status 2=Login 3=Transfer。
                // ViaFabricPlus 跨版本连接会用 intent=3（Transfer）连本地代理，其后续包流程
                // 与 Login 完全一致（LoginStart→Hello→…→LoginSuccess）。若不归入 Login 拦截，
                // EncryptionRequest 会漏给客户端触发正版验证（"身份验证服务器目前处于宕机状态"）。
                this.state = nextState == 3 ? 2 : nextState;

                // 转发给服务器时 intent 归一化为 2（LOGIN）：网易服不认 Transfer intent，
                // 原样转发会被服务器当转移连接处理（直接断开→"转移到服务器时连接失败"）。
                // 客户端在 Login 状态的收发流程与 intent 无关，服务器按普通登录处理完全兼容。
                int forwardIntent = nextState == 3 ? 2 : nextState;

                // FML 标记（Nirvana CHandshake 1:1：>V1180&&<=V1206 → FML3；>V1206 → FORGE；
                // <=V1122 → FML；其余(341..757) → FML2）
                String marker;
                if (protocolVersion > 757 && protocolVersion <= 766) {
                    marker = "\0FML3\0";
                } else if (protocolVersion > 766) {
                    marker = "\0FORGE";
                } else if (protocolVersion <= 340) {
                    marker = "\0FML\0";
                } else {
                    marker = "\0FML2\0";
                }
                String newAddress = proxy.getConfig().getForwardAddress() + marker;
                int newPort = proxy.getConfig().getForwardPort();

                Writer w = new Writer();
                w.writeVarInt(protocolVersion).writeString(newAddress).writeShort(newPort).writeVarInt(forwardIntent);
                writeServer(w.toPayload(0));
                Eastern.logger.info("[NeteaseProxy] handshake proto={} state={} addr={}>{}",
                        protocolVersion, nextState, address, newAddress.replace("\0", "|"));
                return;
            } catch (Exception e) {
                Eastern.logger.warn("[NeteaseProxy] handshake parse failed: {}", e.getMessage());
            }
        }


        if (state == 2 && packetId == 0) {
            try {
                String userName = r.readString();
                byte[] rest = r.readRemaining();

                Writer w = new Writer();
                w.writeString(proxy.getConfig().getNickName());
                String roleUuid = proxy.getConfig().getRoleUuid();
                if (roleUuid != null && roleUuid.length() == 32 && rest.length >= 16) {
                    w.writeBytes(uuidBytes(roleUuid));
                    w.writeBytes(java.util.Arrays.copyOfRange(rest, 16, rest.length));
                    Eastern.logger.info("[NeteaseProxy] login {} > {} (uuid replaced)",
                            userName, proxy.getConfig().getNickName());
                } else {
                    w.writeBytes(rest);
                    Eastern.logger.info("[NeteaseProxy] login {} > {}", userName, proxy.getConfig().getNickName());
                }
                writeServer(w.toPayload(0));
                return;
            } catch (Exception e) {
                Eastern.logger.warn("[NeteaseProxy] loginStart parse failed: {}", e.getMessage());
            }
        }

        if (state == 3) {
            byte[] rewritten = rewriteBrand(payload, r, packetId);
            if (rewritten != null) {
                writeServer(rewritten);
                return;
            }
        }

        // 其他：原样转发（服务器侧压缩）
        writeServer(payload);
    }


    private static byte[] uuidBytes(String hex) {
        byte[] out = new byte[16];
        for (int i = 0; i < 16; i++) {
            out[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }


    private static final byte[] FORGE_BRAND = {0x05, 'f', 'o', 'r', 'g', 'e'};


    private byte[] rewriteBrand(byte[] payload, Reader r, int packetId) {
        try {
            int posBefore = r.position();
            String channel = r.readString();
            if (!"minecraft:brand".equals(channel)) {
                r.position(posBefore);
                return null;
            }
            Writer w = new Writer();
            w.writeString("minecraft:brand");
            w.writeBytes(FORGE_BRAND);
            Eastern.logger.info("[NeteaseProxy] brand disguised as forge");
            return w.toPayload(packetId);
        } catch (Exception e) {
            return null;
        }
    }

    /* ===== 服务器 → 客户端 ===== */

    private void serverLoop() {
        try {
            while (!closed) {
                byte[] frame = FrameCodec.readFrame(serverIn);
                if (frame == null) break;
                // 服务器侧压缩：解压
                byte[] payload = frame;
                if (serverCompressed) {
                    payload = decompressFrame(frame);
                }
                handleServerPacket(payload);
            }
        } catch (Exception e) {
            Eastern.logger.debug("[NeteaseProxy] server loop end: {}", e.getMessage());
        } finally {
            shutdown();
        }
    }

    private void handleServerPacket(byte[] payload) {
        Reader r = new Reader(payload);
        int packetId = r.readVarInt();

        // Login 阶段诊断：每个 S2C 包都记录（排查 Hello 泄漏/断连问题的关键证据）
        if (state == 2) {
            Eastern.logger.info("[NeteaseProxy] S2C login packet id={} len={}", packetId, payload.length);
        }

        // SPacketEnableCompression：ClientBound/Login/3 → 服务器侧启用压缩，拦截
        if (state == 2 && packetId == 3) {
            try {
                compressionThreshold = r.readVarInt();
                serverCompressed = true;
                Eastern.logger.info("[NeteaseProxy] compression enabled (threshold={})", compressionThreshold);
                return; // 拦截：客户端侧不压缩
            } catch (Exception e) {
                Eastern.logger.warn("[NeteaseProxy] compression parse failed: {}", e.getMessage());
            }
        }

        // SPacketEncryptionRequest：ClientBound/Login/1 → MITM 加密握手
        if (state == 2 && packetId == 1) {
            try {
                handleEncryptionRequest(payload, r);
                return;
            } catch (Exception e) {
                Eastern.logger.warn("[NeteaseProxy] encryption request failed: {}", e.getMessage());
                shutdown();
                return;
            }
        }

        // SPacketLoginSuccess：ClientBound/Login/2 → 转发 + 状态推进
        if (state == 2 && packetId == 2) {
            // 1.20.2+：login ack 后进 Configuration(3)，再进 Play(4)
            state = 3;
        }

        // Configuration/Play 阶段全部转发
        try {
            FrameCodec.writeFrame(clientOut, payload);
        } catch (Exception e) {
            Eastern.logger.debug("[NeteaseProxy] write client failed: {}", e.getMessage());
            shutdown();
        }
    }

    /**
     * MITM 加密握手（SPacketEncryptionRequest.HandlePacket 1:1）：
     * 1. 读 serverId/publicKey/verifyToken（1.20.5+ 的 shouldAuthenticate 等尾部字节保留但不参与）
     * 2. 生成 128 位 secretKey
     * 3. certification = sha1(serverId ISO-8859-1 + secret + publicKey)
     * 4. 触发 onJoinServer（Yggdrasil 认证）
     * 5. 用服务器公钥加密 secret+token → CPacketEncryptionResponse 发给服务器
     * 6. 服务器侧启用 AES/CFB8；拦截原包（客户端全程明文）
     */
    private void handleEncryptionRequest(byte[] payload, Reader r) throws Exception {
        String serverId = r.readString();
        byte[] publicKeyData = r.readByteArray();
        byte[] verifyToken = r.readByteArray();

        // 生成 secretKey（128bit）
        KeyGenerator keyGen = KeyGenerator.getInstance("AES");
        keyGen.init(128);
        byte[] secretKey = keyGen.generateKey().getEncoded();

        // certification = sha1(serverId + secret + publicKey)（ISO-8859-1）
        // 格式：MC 标准有符号 BigInteger hex（= CryptExtensions.ToSha1：反转+有符号+去前导零，
        // 等价 Java new BigInteger(digest).toString(16)），负数带负号
        java.io.ByteArrayOutputStream hashInput = new java.io.ByteArrayOutputStream();
        hashInput.write(serverId.getBytes("ISO-8859-1"));
        hashInput.write(secretKey);
        hashInput.write(publicKeyData);
        byte[] digest = MessageDigest.getInstance("SHA-1").digest(hashInput.toByteArray());
        String certification = new java.math.BigInteger(digest).toString(16);

        // 触发 join 认证回调
        Consumer<String> onJoin = proxy.getConfig().getOnJoinServer();
        if (onJoin != null) {
            try {
                onJoin.accept(certification);
                Eastern.logger.info("[NeteaseProxy] join server authenticated");
            } catch (Exception e) {
                Eastern.logger.warn("[NeteaseProxy] join server callback failed: {}", e.getMessage());
            }
        }

        // RSA 加密 secret + token（伪装客户端）
        PublicKey publicKey = KeyFactory.getInstance("RSA")
                .generatePublic(new X509EncodedKeySpec(publicKeyData));
        Cipher rsa = Cipher.getInstance("RSA/ECB/PKCS1Padding");
        rsa.init(Cipher.ENCRYPT_MODE, publicKey);
        byte[] secretEncrypted = rsa.doFinal(secretKey);
        byte[] tokenEncrypted = rsa.doFinal(verifyToken);

        // CPacketEncryptionResponse（ServerBound/Login/1）
        Writer w = new Writer();
        w.writeByteArray(secretEncrypted).writeByteArray(tokenEncrypted);
        byte[] resp = w.toPayload(1);

        // 同步写响应 + 启用加密（同一线程保证顺序）
        writeServerRaw(FrameCodec.buildFrame(resp));
        enableServerEncryption(secretKey);
        Eastern.logger.info("[NeteaseProxy] encryption established (MITM)");
    }

    /** 服务器侧启用 AES/CFB8 流加密（替换 in/out 流）。 */
    private void enableServerEncryption(byte[] secretKey) throws Exception {
        byte[] iv = new byte[16];
        System.arraycopy(secretKey, 0, iv, 0, 16);
        SecretKeySpec keySpec = new SecretKeySpec(secretKey, "AES");
        IvParameterSpec ivSpec = new IvParameterSpec(iv);

        Cipher encrypt = Cipher.getInstance("AES/CFB8/NoPadding");
        encrypt.init(Cipher.ENCRYPT_MODE, keySpec, ivSpec);
        Cipher decrypt = Cipher.getInstance("AES/CFB8/NoPadding");
        decrypt.init(Cipher.DECRYPT_MODE, keySpec, ivSpec);

        serverIn = new CipherInputStream(serverSocket.getInputStream(), decrypt);
        serverOut = new CipherOutputStream(serverSocket.getOutputStream(), encrypt);
        serverEncrypted = true;
    }

    /* ===== 压缩 ===== */

    /** 解压帧：[uncompressedLen VarInt][zlib data]（len=0 表示未压缩）。 */
    private byte[] decompressFrame(byte[] frame) throws DataFormatException {
        Reader r = new Reader(frame);
        int uncompressedLen = r.readVarInt();
        byte[] data = r.readRemaining();
        if (uncompressedLen == 0) return data;

        Inflater inflater = new Inflater();
        inflater.setInput(data);
        byte[] out = new byte[uncompressedLen];
        int pos = 0;
        while (!inflater.finished() && pos < uncompressedLen) {
            int n = inflater.inflate(out, pos, uncompressedLen - pos);
            if (n == 0 && inflater.needsInput()) break;
            pos += n;
        }
        inflater.end();
        return out;
    }

    /** 压缩 payload（threshold 以下不压缩，uncompressedLen=0）。 */
    private byte[] compressPayload(byte[] payload) {
        if (compressionThreshold >= 0 && payload.length >= compressionThreshold) {
            Deflater deflater = new Deflater();
            deflater.setInput(payload);
            deflater.finish();
            byte[] buf = new byte[payload.length + 256];
            int compressed = deflater.deflate(buf);
            deflater.end();
            if (compressed > 0 && compressed < payload.length) {
                byte[] zlibData = new byte[compressed];
                System.arraycopy(buf, 0, zlibData, 0, compressed);
                byte[] prefix = FrameCodec.encodeVarInt(payload.length);
                byte[] out = new byte[prefix.length + zlibData.length];
                System.arraycopy(prefix, 0, out, 0, prefix.length);
                System.arraycopy(zlibData, 0, out, prefix.length, zlibData.length);
                return out;
            }
        }
        // 未压缩：前缀 0
        byte[] out = new byte[1 + payload.length];
        out[0] = 0;
        System.arraycopy(payload, 0, out, 1, payload.length);
        return out;
    }

    /* ===== 写入 ===== */

    private void writeServer(byte[] payload) {
        byte[] data = payload;
        if (serverCompressed) {
            data = compressPayload(payload);
        }
        writeServerRaw(FrameCodec.buildFrame(data));
    }

    private void writeServerRaw(byte[] frame) {
        try {
            OutputStream out = this.serverOut;
            if (out == null) return;
            synchronized (serverWriteLock) {
                out.write(frame);
                out.flush();
            }
        } catch (Exception e) {
            Eastern.logger.debug("[NeteaseProxy] write server failed: {}", e.getMessage());
            shutdown();
        }
    }

    /* ===== 生命周期 ===== */

    public void shutdown() {
        if (closed) return;
        closed = true;
        try {
            if (clientSocket != null && !clientSocket.isClosed()) clientSocket.close();
        } catch (Exception ignored) {
        }
        try {
            if (serverSocket != null && !serverSocket.isClosed()) serverSocket.close();
        } catch (Exception ignored) {
        }
        proxy.removeConnection(this);
    }
}
