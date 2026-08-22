package com.eastern.netease.crypto;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * 网易 Yggdrasil 二进制序列化（Nirvana.Cipher YggdrasilExtensions/StreamExtensions 1:1 移植）。
 * <p>
 * ⚠️ .NET BitConverter / MemoryStream 扩展默认是小端（littleEndian: true），
 * 且 WriteString 是 1 字节长度前缀（不是 MC 风格 VarInt，也不是 int 长度）。
 * <p>
 * 格式（全部小端，与 C# 原版逐字节一致）：
 * - WriteInt：4 字节 LE
 * - WriteLong：8 字节 LE
 * - WriteShort：2 字节 LE
 * - WriteString：1 字节长度 + UTF-8 字节（长度必须 ≤255）
 * - WriteShortString：2 字节 LE 长度 + UTF-8 字节
 * - WriteByteLengthString：1 字节长度 + UTF-8 字节（与 WriteString 相同）
 * - WriteBytes：裸字节
 * - WriteShortBytes：2 字节 LE 长度 + 字节
 * - 帧（toFramed/readFramed）：2 字节 LE 长度前缀 + 载荷
 */
public final class NeteaseBinary {

    private final ByteArrayOutputStream bos = new ByteArrayOutputStream(256);

    public NeteaseBinary writeInt(int v) {
        bos.write(v & 0xFF);
        bos.write((v >>> 8) & 0xFF);
        bos.write((v >>> 16) & 0xFF);
        bos.write((v >>> 24) & 0xFF);
        return this;
    }

    public NeteaseBinary writeLong(long v) {
        writeInt((int) v);
        writeInt((int) (v >>> 32));
        return this;
    }

    public NeteaseBinary writeShort(int v) {
        bos.write(v & 0xFF);
        bos.write((v >>> 8) & 0xFF);
        return this;
    }

    public NeteaseBinary writeBytes(byte[] data) {
        bos.writeBytes(data);
        return this;
    }

    /** 1 字节长度前缀（C# WriteString / WriteByteLengthString）。 */
    public NeteaseBinary writeString(String s) {
        byte[] data = s.getBytes(StandardCharsets.UTF_8);
        if (data.length > 255) {
            throw new IllegalArgumentException("string too long for byte prefix: " + data.length);
        }
        bos.write(data.length & 0xFF);
        bos.writeBytes(data);
        return this;
    }

    /** 2 字节 LE 长度前缀（C# WriteShortString，默认 littleEndian=true）。 */
    public NeteaseBinary writeShortString(String s) {
        byte[] data = s.getBytes(StandardCharsets.UTF_8);
        writeShort(data.length);
        bos.writeBytes(data);
        return this;
    }

    /** 2 字节 BE 长度前缀（C# WriteShortString(v, false)——InitializeMessage 的版本字段专用）。 */
    public NeteaseBinary writeShortStringBE(String s) {
        byte[] data = s.getBytes(StandardCharsets.UTF_8);
        bos.write((data.length >>> 8) & 0xFF);
        bos.write(data.length & 0xFF);
        bos.writeBytes(data);
        return this;
    }

    /** 1 字节长度前缀（与 C# WriteString 相同，仅语义区分）。 */
    public NeteaseBinary writeByteLengthString(String s) {
        return writeString(s);
    }

    /** 2 字节 LE 长度前缀 + 字节（C# WriteShortBytes）。 */
    public NeteaseBinary writeShortBytes(byte[] data) {
        writeShort(data.length);
        bos.writeBytes(data);
        return this;
    }

    /** 2 字节 LE 长度前缀包装（C# message.WriteShort(len) + payload）。 */
    public byte[] toFramed() {
        byte[] payload = bos.toByteArray();
        ByteArrayOutputStream out = new ByteArrayOutputStream(payload.length + 2);
        out.write(payload.length & 0xFF);
        out.write((payload.length >>> 8) & 0xFF);
        out.writeBytes(payload);
        return out.toByteArray();
    }

    public byte[] toBytes() {
        return bos.toByteArray();
    }

    // ===== 读侧 =====

    /** 读 2 字节 LE 长度前缀 + 载荷（C# ReadSteamWithInt16Async：BitConverter.ToInt16 小端）。 */
    public static byte[] readFramed(InputStream in) throws IOException {
        int lo = readByte(in);
        int hi = readByte(in);
        int len = ((hi & 0xFF) << 8) | (lo & 0xFF);
        if (len < 0) throw new IOException("negative length");
        byte[] data = new byte[len];
        readFully(in, data);
        return data;
    }

    public static void readFully(InputStream in, byte[] buf) throws IOException {
        int off = 0;
        while (off < buf.length) {
            int n = in.read(buf, off, buf.length - off);
            if (n < 0) throw new EOFException();
            off += n;
        }
    }

    private static int readByte(InputStream in) throws IOException {
        int b = in.read();
        if (b < 0) throw new EOFException();
        return b;
    }
}
