package com.eastern.netease.proxy;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * MC 协议帧编解码（Nirvana MessageDeserializer21Bit/MessageSerializer21Bit 1:1 移植）。
 * <p>
 * 帧结构：[长度 VarInt（≤3字节）][payload]。
 * payload 内含 [packetId VarInt][data]。
 * 压缩启用后：[长度][解压后长度 VarInt][zlib 数据]，解压后长度=0 表示本帧未压缩。
 */
public final class FrameCodec {

    private FrameCodec() {
    }

    /* ===== VarInt ===== */

    /** 从流中读取 VarInt（最多 5 字节）。 */
    public static int readVarInt(InputStream in) throws IOException {
        int value = 0;
        int length = 0;
        int b;
        while (((b = in.read()) & 0x80) != 0) {
            if (b < 0) throw new EOFException("VarInt EOF");
            value |= (b & 0x7F) << (length * 7);
            if (++length > 5) throw new IOException("VarInt too long");
        }
        if (b < 0) throw new EOFException("VarInt EOF");
        return value | (b << (length * 7));
    }

    /** VarInt 字节数。 */
    public static int varIntSize(int value) {
        int size = 1;
        while ((value & ~0x7F) != 0) {
            value >>>= 7;
            size++;
        }
        return size;
    }

    public static void writeVarInt(OutputStream out, int value) throws IOException {
        out.write(encodeVarInt(value));
    }

    public static byte[] encodeVarInt(int value) {
        int size = varIntSize(value);
        byte[] out = new byte[size];
        int i = 0;
        while ((value & ~0x7F) != 0) {
            out[i++] = (byte) ((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        out[i] = (byte) value;
        return out;
    }

    /* ===== 帧 ===== */

    /**
     * 读一帧（21Bit 长度限制版：长度前缀最多 3 字节）。
     * 返回 payload（含 packetId），流关闭/EOF 返回 null。
     */
    public static byte[] readFrame(InputStream in) throws IOException {
        int length = 0;
        int shift = 0;
        int prefix = 0;
        while (prefix < 3) {
            int b = in.read();
            if (b < 0) {
                if (prefix == 0) return null; // 干净的流结束
                throw new EOFException("Frame prefix EOF");
            }
            length |= (b & 0x7F) << shift;
            shift += 7;
            prefix++;
            if ((b & 0x80) == 0) {
                // 前缀结束
                if (length < 0 || length > 0x1FFFFF) throw new IOException("Frame too large: " + length);
                byte[] payload = new byte[length];
                readFully(in, payload);
                return payload;
            }
        }
        throw new IOException("Frame prefix > 3 bytes");
    }

    private static void readFully(InputStream in, byte[] buf) throws IOException {
        int off = 0;
        while (off < buf.length) {
            int n = in.read(buf, off, buf.length - off);
            if (n < 0) throw new EOFException("Frame payload EOF");
            off += n;
        }
    }

    /** 写一帧（含长度前缀）。 */
    public static void writeFrame(OutputStream out, byte[] payload) throws IOException {
        writeVarInt(out, payload.length);
        out.write(payload);
        out.flush();
    }

    /** 组装一帧（长度+payload）。 */
    public static byte[] buildFrame(byte[] payload) {
        byte[] prefix = encodeVarInt(payload.length);
        byte[] out = new byte[prefix.length + payload.length];
        System.arraycopy(prefix, 0, out, 0, prefix.length);
        System.arraycopy(payload, 0, out, prefix.length, payload.length);
        return out;
    }

    /* ===== payload 内部读取（packetId + 字段） ===== */

    /** 简易游标读缓冲。 */
    public static final class Reader {
        private final byte[] buf;
        private int pos;

        public Reader(byte[] buf) {
            this.buf = buf;
            this.pos = 0;
        }

        public int position() {
            return pos;
        }

        public void position(int pos) {
            this.pos = pos;
        }

        public boolean hasRemaining() {
            return pos < buf.length;
        }

        public int readVarInt() {
            int value = 0;
            int length = 0;
            int b;
            do {
                b = buf[pos++];
                value |= (b & 0x7F) << (length * 7);
                length++;
                if (length > 5) throw new IllegalStateException("VarInt too long");
            } while ((b & 0x80) != 0);
            return value;
        }

        public int readUnsignedShort() {
            return ((buf[pos++] & 0xFF) << 8) | (buf[pos++] & 0xFF);
        }

        public byte[] readBytes(int len) {
            byte[] out = new byte[len];
            System.arraycopy(buf, pos, out, 0, len);
            pos += len;
            return out;
        }

        public byte[] readRemaining() {
            return readBytes(buf.length - pos);
        }

        /** MC 字符串：[len VarInt][UTF-8 bytes]。 */
        public String readString() {
            int len = readVarInt();
            return new String(readBytes(len), StandardCharsets.UTF_8);
        }

        /** MC byte[]：[len VarInt][bytes]。 */
        public byte[] readByteArray() {
            int len = readVarInt();
            return readBytes(len);
        }
    }

    /** 简易写入缓冲。 */
    public static final class Writer {
        private java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream(64);

        public Writer writeVarInt(int value) {
            try {
                bos.write(encodeVarInt(value));
            } catch (IOException ignored) {
            }
            return this;
        }

        public Writer writeShort(int value) {
            bos.write((value >>> 8) & 0xFF);
            bos.write(value & 0xFF);
            return this;
        }

        public Writer writeBytes(byte[] data) {
            try {
                bos.write(data);
            } catch (IOException ignored) {
            }
            return this;
        }

        public Writer writeString(String s) {
            byte[] data = s.getBytes(StandardCharsets.UTF_8);
            writeVarInt(data.length);
            return writeBytes(data);
        }

        public Writer writeByteArray(byte[] data) {
            writeVarInt(data.length);
            return writeBytes(data);
        }

        public byte[] toBytes() {
            return bos.toByteArray();
        }

        /** 直接作为 payload（前面补 packetId）。 */
        public byte[] toPayload(int packetId) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream(bos.size() + 5);
            try {
                out.write(encodeVarInt(packetId));
                bos.writeTo(out);
            } catch (IOException ignored) {
            }
            return out.toByteArray();
        }
    }
}
