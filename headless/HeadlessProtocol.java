package com.nsoz.headless;

import com.nsoz.constants.CMD;
import com.nsoz.network.Message;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Wire helpers matching network.Session. The server uses a short payload length
 * and, after GET_SESSION_ID, a rolling XOR key for command, length and payload.
 */
public final class HeadlessProtocol {
    private HeadlessProtocol() {}

    public static byte[] decodeSessionKey(Message message) throws IOException {
        DataInputStream in = message.reader();
        int length = in.readUnsignedByte();
        if (length <= 0 || length > 255) throw new IOException("Invalid session key length: " + length);
        byte[] key = new byte[length];
        key[0] = in.readByte();
        for (int i = 1; i < length; i++) {
            key[i] = (byte) (in.readByte() ^ key[i - 1]);
        }
        return key;
    }

    public static void writeRaw(DataOutputStream out, Message message) throws IOException {
        byte command = message.getCommand();
        byte[] payload = message.getData();
        if (payload.length > 0xFFFF) throw new IOException("Message too large");
        out.writeByte(command);
        out.writeShort(payload.length);
        out.write(payload);
        out.flush();
    }

    public static Message readRaw(DataInputStream in) throws IOException {
        byte command = in.readByte();
        int length = in.readUnsignedShort();
        byte[] payload = in.readNBytes(length);
        if (payload.length != length) throw new IOException("Unexpected EOF");
        return new Message(command, payload);
    }

    public static byte xor(byte value, byte[] key, int index) {
        return (byte) ((value ^ key[index % key.length]) & 0xFF);
    }

    public static byte[] buildClientInfo(byte clientType, byte zoom, boolean gps,
                                         int width, int height, boolean qwerty,
                                         boolean touch, String platform, int unusedInt,
                                         byte unusedByte, byte languageId, int provider,
                                         String agent) throws IOException {
        Message m = new Message(CMD.CLIENT_INFO);
        DataOutputStream out = m.writer();
        out.writeByte(clientType);
        out.writeByte(zoom);
        out.writeBoolean(gps);
        out.writeInt(width);
        out.writeInt(height);
        out.writeBoolean(qwerty);
        out.writeBoolean(touch);
        out.writeUTF(platform == null ? "" : platform);
        out.writeInt(unusedInt);
        out.writeByte(unusedByte);
        out.writeByte(languageId);
        out.writeInt(provider);
        out.writeUTF(agent == null ? "" : agent);
        out.flush();
        return encodePlainMessage(m);
    }

    /** Server Session.login() reads exactly 6 UTF strings followed by one server byte. */
    public static Message buildLogin(String username, String password, String version,
                                     String clientId, String imei, String random, byte server) throws IOException {
        Message m = new Message(CMD.LOGIN);
        DataOutputStream out = m.writer();
        out.writeUTF(username == null ? "" : username);
        out.writeUTF(password == null ? "" : password);
        out.writeUTF(version == null ? "" : version);
        out.writeUTF(clientId == null ? "" : clientId);
        out.writeUTF(imei == null ? "" : imei);
        out.writeUTF(random == null ? "" : random);
        out.writeByte(server);
        out.flush();
        return m;
    }

    public static Message selectCharacter(String name) throws IOException {
        Message m = new Message(CMD.SELECT_PLAYER);
        m.writer().writeUTF(name);
        m.writer().flush();
        return m;
    }

    public static Message createCharacter(String name, byte gender, byte head) throws IOException {
        Message m = new Message(CMD.CREATE_PLAYER);
        m.writer().writeUTF(name);
        m.writer().writeByte(gender);
        m.writer().writeByte(head);
        m.writer().flush();
        return m;
    }

    public static Message clientOk() {
        return new Message(CMD.CLIENT_OK);
    }

    private static byte[] encodePlainMessage(Message message) throws IOException {
        byte[] payload = message.getData();
        byte[] result = new byte[1 + 2 + payload.length];
        result[0] = message.getCommand();
        result[1] = (byte) (payload.length >>> 8);
        result[2] = (byte) payload.length;
        System.arraycopy(payload, 0, result, 3, payload.length);
        return result;
    }
}
