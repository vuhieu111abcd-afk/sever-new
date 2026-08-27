package com.nsoz.headless;

import com.nsoz.network.Message;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.util.Arrays;

/**
 * Lightweight protocol regression tests. Run with assertions enabled:
 *   java -ea com.nsoz.headless.HeadlessProtocolTest
 */
public final class HeadlessProtocolTest {
    private HeadlessProtocolTest() {}

    public static void main(String[] args) throws Exception {
        testSessionKeyDecode();
        testLoginPayload();
        testSelectCharacterPayload();
        System.out.println("HeadlessProtocolTest: OK");
    }

    private static void testSessionKeyDecode() throws Exception {
        // Encoded key bytes are chained XOR values. The decoded key is deterministic here.
        byte[] decoded = {0x11, 0x22, 0x33, 0x44};
        byte[] encoded = new byte[decoded.length + 1];
        encoded[0] = (byte) decoded.length;
        encoded[1] = decoded[0];
        for (int i = 1; i < decoded.length; i++) {
            encoded[i + 1] = (byte) (decoded[i] ^ decoded[i - 1]);
        }

        Message message = new Message((byte) -27, encoded);
        assert Arrays.equals(decoded, HeadlessProtocol.decodeSessionKey(message))
                : "session key decode mismatch";
    }

    private static void testLoginPayload() throws Exception {
        Message login = HeadlessProtocol.buildLogin(
                "user", "pass", "2.1.1", "headless", "", "device", (byte) 1);
        DataInputStream in = login.reader();
        assert in.readUTF().equals("user");
        assert in.readUTF().equals("pass");
        assert in.readUTF().equals("2.1.1");
        assert in.readUTF().equals("headless");
        assert in.readUTF().equals("");
        assert in.readUTF().equals("device");
        assert in.readByte() == 1;
        assert in.available() == 0 : "login payload has trailing bytes";
    }

    private static void testSelectCharacterPayload() throws Exception {
        Message select = HeadlessProtocol.selectCharacter("Ninja");
        DataInputStream in = select.reader();
        assert in.readUTF().equals("Ninja");
        assert in.available() == 0 : "select-character payload has trailing bytes";
    }
}
