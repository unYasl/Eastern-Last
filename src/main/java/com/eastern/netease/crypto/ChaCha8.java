package com.eastern.netease.crypto;

/**
 * ChaCha 流密码（Nirvana.Cipher ChaChaPacker 1:1 移植：8 轮、无 Poly1305）。
 * <p>
 * 用途：网易 Yggdrasil join server 消息加解密，nonce = "163 NetEase\n"（12 字节）。
 * BouncyCastle ChaCha7539Engine 等价实现。
 */
public final class ChaCha8 {

    private static final int STATE_WORDS = 16;

    private final int[] keyWords = new int[8];
    private final int[] counterAndNonce = new int[4]; // counter(1) + nonce(3)
    private final byte[] keystream = new byte[64];
    private int position = 64;

    public ChaCha8(byte[] key, byte[] nonce) {
        if (key == null || key.length != 32) {
            throw new IllegalArgumentException("ChaCha key must be 32 bytes");
        }
        if (nonce == null || nonce.length != 12) {
            throw new IllegalArgumentException("ChaCha nonce must be 12 bytes");
        }
        java.nio.ByteBuffer kb = java.nio.ByteBuffer.wrap(key);
        for (int i = 0; i < 8; i++) keyWords[i] = kb.getInt();
        counterAndNonce[0] = 0;
        java.nio.ByteBuffer nb = java.nio.ByteBuffer.wrap(nonce);
        for (int i = 1; i < 4; i++) counterAndNonce[i] = nb.getInt();
    }

    /** 与 ChaCha7539Engine 同名 API：连续处理数据（流式） */
    public byte[] processBytes(byte[] in) {
        byte[] out = new byte[in.length];
        for (int i = 0; i < in.length; i++) {
            if (position >= 64) {
                generateBlock();
                counterAndNonce[0]++;
                position = 0;
            }
            out[i] = (byte) (in[i] ^ keystream[position]);
            position++;
        }
        return out;
    }

    private void generateBlock() {
        int[] state = new int[STATE_WORDS];
        state[0] = 0x61707865; // "expa"
        state[1] = 0x3320646e; // "nd 3"
        state[2] = 0x79622d32; // "2-by"
        state[3] = 0x6b206574; // "te k"
        System.arraycopy(keyWords, 0, state, 4, 8);
        System.arraycopy(counterAndNonce, 0, state, 12, 4);

        int[] x = state.clone();
        for (int i = 0; i < 8; i += 2) { // 8 轮 = 4 次双轮
            // 列四分之一轮
            quarterRound(x, 0, 4, 8, 12);
            quarterRound(x, 1, 5, 9, 13);
            quarterRound(x, 2, 6, 10, 14);
            quarterRound(x, 3, 7, 11, 15);
            // 对角四分之一轮
            quarterRound(x, 0, 5, 10, 15);
            quarterRound(x, 1, 6, 11, 12);
            quarterRound(x, 2, 7, 8, 13);
            quarterRound(x, 3, 4, 9, 14);
        }
        java.nio.ByteBuffer buf = java.nio.ByteBuffer.wrap(keystream).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < STATE_WORDS; i++) {
            buf.putInt(x[i] + state[i]);
        }
    }

    private static void quarterRound(int[] x, int a, int b, int c, int d) {
        x[a] += x[b];
        x[d] = Integer.rotateLeft(x[d] ^ x[a], 16);
        x[c] += x[d];
        x[b] = Integer.rotateLeft(x[b] ^ x[c], 12);
        x[a] += x[b];
        x[d] = Integer.rotateLeft(x[d] ^ x[a], 8);
        x[c] += x[d];
        x[b] = Integer.rotateLeft(x[b] ^ x[c], 7);
    }
}
