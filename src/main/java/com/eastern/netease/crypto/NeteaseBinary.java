package com.eastern.netease.crypto;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;


// 网易私有二进制协议的读写工具：小端 int/long、带长度前缀的字符串，readFramed 按 2 字节长度读帧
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


    public NeteaseBinary writeString(String s) {
        byte[] data = s.getBytes(StandardCharsets.UTF_8);
        if (data.length > 255) {
            throw new IllegalArgumentException("string too long for byte prefix: " + data.length);
        }
        bos.write(data.length & 0xFF);
        bos.writeBytes(data);
        return this;
    }


    public NeteaseBinary writeShortString(String s) {
        byte[] data = s.getBytes(StandardCharsets.UTF_8);
        writeShort(data.length);
        bos.writeBytes(data);
        return this;
    }


    public NeteaseBinary writeShortStringBE(String s) {
        byte[] data = s.getBytes(StandardCharsets.UTF_8);
        bos.write((data.length >>> 8) & 0xFF);
        bos.write(data.length & 0xFF);
        bos.writeBytes(data);
        return this;
    }


    public NeteaseBinary writeByteLengthString(String s) {
        return writeString(s);
    }


    public NeteaseBinary writeShortBytes(byte[] data) {
        writeShort(data.length);
        bos.writeBytes(data);
        return this;
    }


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
