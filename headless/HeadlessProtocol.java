package com.nsoz.headless;

import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Minimal wire-protocol implementation derived from the client/server behavior.
 *  No J2ME dependencies. Client-derived details take precedence when sources disagree.
 */
public final class HeadlessProtocol {
    private HeadlessProtocol() {}

    public static final byte FULL_SIZE = -32;
    public static final byte NOT_LOGIN = -29;
    public static final byte NOT_MAP = -28;
    public static final byte GET_SESSION_ID = -27;
    public static final byte CLIENT_INFO = -125;
    public static final byte LOGIN = -127;
    public static final byte SELECT_PLAYER = -126;

    public static final class Frame {
        public final byte command;
        public final byte[] payload;
        public Frame(byte command, byte[] payload) {
            this.command = command;
            this.payload = payload;
        }
    }

    public static final class Codec {
        private final byte[] key;
        private int readIndex;
        private int writeIndex;

        public Codec(byte[] key) {
            if (key == null || key.length == 0) throw new IllegalArgumentException("empty key");
            this.key = key.clone();
        }

        public byte xorRead(byte b) {
            byte out = (byte) ((key[readIndex] & 0xff) ^ (b & 0xff));
            readIndex = (readIndex + 1) % key.length;
            return out;
        }

        public byte xorWrite(byte b) {
            byte out = (byte) ((key[writeIndex] & 0xff) ^ (b & 0xff));
            writeIndex = (writeIndex + 1) % key.length;
            return out;
        }

        public Frame readFrame(DataInputStream in) throws IOException {
            byte command = xorRead(in.readByte());
            int length;
            if (command == FULL_SIZE) {
                command = xorRead(in.readByte());
                length = ((xorRead(in.readByte()) & 0xff) << 24)
                        | ((xorRead(in.readByte()) & 0xff) << 16)
                        | ((xorRead(in.readByte()) & 0xff) << 8)
                        | (xorRead(in.readByte()) & 0xff);
            } else {
                length = ((xorRead(in.readByte()) & 0xff) << 8)
                        | (xorRead(in.readByte()) & 0xff);
            }
            if (length < 0) throw new IOException("negative packet length");
            byte[] payload = new byte[length];
            in.readFully(payload);
            for (int i = 0; i < payload.length; i++) payload[i] = xorRead(payload[i]);
            return new Frame(command, payload);
        }

        public void writeFrame(DataOutputStream out, byte command, byte[] payload) throws IOException {
            if (payload == null) payload = new byte[0];
            int length = payload.length;
            if (length > 0x7fff) {
                out.writeByte(xorWrite(FULL_SIZE));
                out.writeByte(xorWrite(command));
                out.writeByte(xorWrite((byte)(length >>> 24)));
                out.writeByte(xorWrite((byte)(length >>> 16)));
                out.writeByte(xorWrite((byte)(length >>> 8)));
                out.writeByte(xorWrite((byte)length));
            } else {
                out.writeByte(xorWrite(command));
                out.writeByte(xorWrite((byte)(length >>> 8)));
                out.writeByte(xorWrite((byte)length));
            }
            byte[] encoded = payload.clone();
            for (int i = 0; i < encoded.length; i++) encoded[i] = xorWrite(encoded[i]);
            out.write(encoded);
            out.flush();
        }
    }

    public static byte[] decodeSessionKey(byte[] wireKey) throws IOException {
        if (wireKey.length < 1) throw new IOException("missing session key");
        int length = wireKey[0] & 0xff;
        if (length != wireKey.length - 1) throw new IOException("invalid session key length");
        byte[] key = new byte[length];
        if (length == 0) return key;
        key[0] = wireKey[1];
        for (int i = 1; i < length; i++) key[i] = (byte)(wireKey[i + 1] ^ wireKey[i]);
        return key;
    }

    public static byte[] encodeUtf8Data(WriterAction action) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream dos = new DataOutputStream(baos);
        action.write(dos);
        dos.flush();
        return baos.toByteArray();
    }

    public interface WriterAction { void write(DataOutputStream out) throws IOException; }

    public static byte[] wrap(byte subCommand, byte[] payload) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(baos);
        out.writeByte(subCommand);
        if (payload != null) out.write(payload);
        out.flush();
        return baos.toByteArray();
    }

    public static byte[] utf(String s) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(baos);
        out.writeUTF(s == null ? "" : s);
        out.flush();
        return baos.toByteArray();
    }
}
