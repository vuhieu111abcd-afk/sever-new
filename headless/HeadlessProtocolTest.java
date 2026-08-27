package com.nsoz.headless;

import java.io.*;
import java.util.Arrays;

public final class HeadlessProtocolTest {
    public static void main(String[] args) throws Exception {
        byte[] key = "nsoz_test_key".getBytes("UTF-8");
        byte[] payload = new byte[256];
        for (int i = 0; i < payload.length; i++) payload[i] = (byte) i;

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(baos);
        HeadlessProtocol.Codec writer = new HeadlessProtocol.Codec(key);
        writer.writeFrame(out, HeadlessProtocol.NOT_LOGIN,
                HeadlessProtocol.wrap(HeadlessProtocol.CLIENT_INFO, payload));

        DataInputStream in = new DataInputStream(new ByteArrayInputStream(baos.toByteArray()));
        HeadlessProtocol.Codec reader = new HeadlessProtocol.Codec(key);
        HeadlessProtocol.Frame frame = reader.readFrame(in);

        if (frame.command != HeadlessProtocol.NOT_LOGIN) throw new AssertionError("command");
        if (frame.payload[0] != HeadlessProtocol.CLIENT_INFO) throw new AssertionError("subcommand");
        if (!Arrays.equals(Arrays.copyOfRange(frame.payload, 1, frame.payload.length), payload)) {
            throw new AssertionError("payload");
        }

        byte[] keyWire = new byte[key.length + 1];
        keyWire[0] = (byte) key.length;
        keyWire[1] = key[0];
        for (int i = 1; i < key.length; i++) keyWire[i + 1] = (byte) (key[i] ^ key[i - 1]);
        if (!Arrays.equals(key, HeadlessProtocol.decodeSessionKey(keyWire))) {
            throw new AssertionError("session key decode");
        }
        System.out.println("HeadlessProtocolTest: PASS");
    }
}
