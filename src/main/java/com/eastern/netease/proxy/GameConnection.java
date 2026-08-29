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


// 代理转发主循环：客户端↔服务器双向帧转发，顺手改握手地址、换角色 UUID、forge brand 伪装、压缩和 MITM 加密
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


    private volatile int state = 0;

    private volatile boolean closed = false;
    private final Object serverWriteLock = new Object();

    public GameConnection(NeteaseProxy proxy, Socket clientSocket) {
        this.proxy = proxy;
        this.clientSocket = clientSocket;
    }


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


        if (state == 0 && packetId == 0) {
            try {
                protocolVersion = r.readVarInt();
                String address = r.readString();
                int port = r.readUnsignedShort();
                int nextState = r.readVarInt();




                this.state = nextState == 3 ? 2 : nextState;




                int forwardIntent = nextState == 3 ? 2 : nextState;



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



    private void serverLoop() {
        try {
            while (!closed) {
                byte[] frame = FrameCodec.readFrame(serverIn);
                if (frame == null) break;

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


        if (state == 2) {
            Eastern.logger.info("[NeteaseProxy] S2C login packet id={} len={}", packetId, payload.length);
        }


        if (state == 2 && packetId == 3) {
            try {
                compressionThreshold = r.readVarInt();
                serverCompressed = true;
                Eastern.logger.info("[NeteaseProxy] compression enabled (threshold={})", compressionThreshold);
                return;
            } catch (Exception e) {
                Eastern.logger.warn("[NeteaseProxy] compression parse failed: {}", e.getMessage());
            }
        }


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


        if (state == 2 && packetId == 2) {

            state = 3;
        }


        try {
            FrameCodec.writeFrame(clientOut, payload);
        } catch (Exception e) {
            Eastern.logger.debug("[NeteaseProxy] write client failed: {}", e.getMessage());
            shutdown();
        }
    }


    private void handleEncryptionRequest(byte[] payload, Reader r) throws Exception {
        String serverId = r.readString();
        byte[] publicKeyData = r.readByteArray();
        byte[] verifyToken = r.readByteArray();


        KeyGenerator keyGen = KeyGenerator.getInstance("AES");
        keyGen.init(128);
        byte[] secretKey = keyGen.generateKey().getEncoded();




        java.io.ByteArrayOutputStream hashInput = new java.io.ByteArrayOutputStream();
        hashInput.write(serverId.getBytes("ISO-8859-1"));
        hashInput.write(secretKey);
        hashInput.write(publicKeyData);
        byte[] digest = MessageDigest.getInstance("SHA-1").digest(hashInput.toByteArray());
        String certification = new java.math.BigInteger(digest).toString(16);


        Consumer<String> onJoin = proxy.getConfig().getOnJoinServer();
        // MITM 核心：自己定 AES 密钥跟服务器加密，再把 serverId+密钥摘要交给 yggdrasil 认证
        if (onJoin != null) {
            try {
                onJoin.accept(certification);
                Eastern.logger.info("[NeteaseProxy] join server authenticated");
            } catch (Exception e) {
                Eastern.logger.warn("[NeteaseProxy] join server callback failed: {}", e.getMessage());
            }
        }


        PublicKey publicKey = KeyFactory.getInstance("RSA")
                .generatePublic(new X509EncodedKeySpec(publicKeyData));
        Cipher rsa = Cipher.getInstance("RSA/ECB/PKCS1Padding");
        rsa.init(Cipher.ENCRYPT_MODE, publicKey);
        byte[] secretEncrypted = rsa.doFinal(secretKey);
        byte[] tokenEncrypted = rsa.doFinal(verifyToken);


        Writer w = new Writer();
        w.writeByteArray(secretEncrypted).writeByteArray(tokenEncrypted);
        byte[] resp = w.toPayload(1);


        writeServerRaw(FrameCodec.buildFrame(resp));
        enableServerEncryption(secretKey);
        Eastern.logger.info("[NeteaseProxy] encryption established (MITM)");
    }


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

        byte[] out = new byte[1 + payload.length];
        out[0] = 0;
        System.arraycopy(payload, 0, out, 1, payload.length);
        return out;
    }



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
