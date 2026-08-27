package com.nsoz.headless;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/** Small JDK-only packet container used by the headless client. */
public final class Packet {
    private final byte command;
    private final byte[] payload;

    public Packet(int command) {
        this((byte) command, new byte[0]);
    }

    public Packet(int command, byte[] payload) {
        this.command = (byte) command;
        this.payload = payload == null ? new byte[0] : payload;
    }

    public byte command() { return command; }
    public byte[] payload() { return payload; }

    public DataInputStream reader() {
        return new DataInputStream(new ByteArrayInputStream(payload));
    }

    public static Packet build(int command, PacketWriter writer) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        DataOutputStream data = new DataOutputStream(out);
        writer.write(data);
        data.flush();
        return new Packet(command, out.toByteArray());
    }

    @FunctionalInterface
    public interface PacketWriter {
        void write(DataOutputStream out) throws IOException;
    }
}
