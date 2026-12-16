package com.bruno.controletv.devices.samsung;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** Codificação/decodificação de frames WebSocket (RFC 6455), lógica pura. */
public final class WsFrames {
    private WsFrames() {}

    public static final int OP_CONTINUATION = 0x0;
    public static final int OP_TEXT = 0x1;
    public static final int OP_BINARY = 0x2;
    public static final int OP_CLOSE = 0x8;
    public static final int OP_PING = 0x9;
    public static final int OP_PONG = 0xA;

    /** Frame de cliente: sempre mascarado, como manda a RFC. */
    public static byte[] encodeClientFrame(int opcode, byte[] payload, byte[] mask) {
        if (mask == null || mask.length != 4)
            throw new IllegalArgumentException("máscara precisa de 4 bytes");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0x80 | (opcode & 0x0f)); // FIN + opcode
        int len = payload.length;
        if (len < 126) {
            out.write(0x80 | len);
        } else if (len <= 0xffff) {
            out.write(0x80 | 126);
            out.write((len >> 8) & 0xff);
            out.write(len & 0xff);
        } else {
            out.write(0x80 | 127);
            for (int i = 7; i >= 0; i--) out.write((int) (((long) len >> (8 * i)) & 0xff));
        }
        out.write(mask, 0, 4);
        for (int i = 0; i < len; i++) out.write(payload[i] ^ mask[i % 4]);
        return out.toByteArray();
    }

    public static final class Frame {
        public final boolean fin;
        public final int opcode;
        public final byte[] payload;
        Frame(boolean fin, int opcode, byte[] payload) {
            this.fin = fin; this.opcode = opcode; this.payload = payload;
        }
    }

    /** Lê um frame do servidor (sem máscara, mas aceita mascarado também). */
    public static Frame readFrame(InputStream in) throws IOException {
        int b0 = in.read();
        if (b0 < 0) throw new IOException("conexão encerrada pela TV");
        int b1 = readOrThrow(in);
        boolean fin = (b0 & 0x80) != 0;
        int opcode = b0 & 0x0f;
        boolean masked = (b1 & 0x80) != 0;
        long len = b1 & 0x7f;
        if (len == 126) {
            len = ((long) readOrThrow(in) << 8) | readOrThrow(in);
        } else if (len == 127) {
            len = 0;
            for (int i = 0; i < 8; i++) len = (len << 8) | readOrThrow(in);
        }
        // len negativo (bit alto ligado no tamanho de 64 bits) passava no
        // teste abaixo e estourava NegativeArraySizeException.
        if (len < 0 || len > 1_000_000L)
            throw new IOException("frame com tamanho inválido: " + len);
        byte[] mask = new byte[4];
        if (masked) readFully(in, mask);
        byte[] payload = new byte[(int) len];
        readFully(in, payload);
        if (masked) for (int i = 0; i < payload.length; i++) payload[i] ^= mask[i % 4];
        return new Frame(fin, opcode, payload);
    }

    private static int readOrThrow(InputStream in) throws IOException {
        int b = in.read();
        if (b < 0) throw new IOException("conexão encerrada no meio do frame");
        return b;
    }

    private static void readFully(InputStream in, byte[] buf) throws IOException {
        int off = 0;
        while (off < buf.length) {
            int n = in.read(buf, off, buf.length - off);
            if (n < 0) throw new IOException("conexão encerrada no meio do frame");
            off += n;
        }
    }
}
