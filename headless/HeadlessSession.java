package com.nsoz.headless;

import java.io.*;
import java.net.Socket;

/**
 * Wire-accurate session layer.
 *
 * The server sends GET_SESSION_ID unencrypted first. After that packet,
 * every command/length/payload byte uses the session XOR key, with separate
 * read/write cursors. This mirrors Session.doSendMessage/readKey/writeKey.
 */
public final class HeadlessSession implements Closeable {
    private final String host;
    private final int port;
    private Socket socket;
    private DataInputStream in;
    private DataOutputStream out;
    private HeadlessProtocol.Codec codec;

    public HeadlessSession(String host, int port) {
        this.host = host;
        this.port = port;
    }

    public void connect() throws IOException {
        socket = new Socket(host, port);
        socket.setKeepAlive(true);
        in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
        out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));

        byte command = in.readByte();
        if (command != HeadlessProtocol.GET_SESSION_ID) {
            throw new IOException("expected GET_SESSION_ID (-27), got " + command);
        }

        // Pre-key packet uses the normal 2-byte big-endian length.
        int packetLength = in.readUnsignedShort();
        byte[] encodedKey = new byte[packetLength];
        in.readFully(encodedKey);
        byte[] key = HeadlessProtocol.decodeSessionKey(encodedKey);
        if (key.length == 0) throw new IOException("server returned an empty session key");
        codec = new HeadlessProtocol.Codec(key);
    }

    public void clientInfo(String version) throws IOException {
        ensureConnected();
        byte[] body = HeadlessProtocol.encodeData(out -> {
            // Exact order consumed by Session.setClientType().
            out.writeByte(1);       // clientType
            out.writeByte(1);       // zoomLevel
            out.writeBoolean(false); // GPS
            out.writeInt(240);      // width
            out.writeInt(320);      // height
            out.writeBoolean(false); // qwerty
            out.writeBoolean(false); // touch
            out.writeUTF("headless"); // platform
            out.writeInt(0);        // reserved
            out.writeByte(0);       // reserved
            out.writeByte(0);       // languageId
            out.writeInt(0);        // provider
            out.writeUTF(version == null ? "" : version); // agent
        });
        send(HeadlessProtocol.NOT_LOGIN,
                HeadlessProtocol.wrap(HeadlessProtocol.CLIENT_INFO, body));
    }

    public void login(String username, String password, String version, String random, byte serverId)
            throws IOException {
        ensureConnected();
        byte[] body = HeadlessProtocol.encodeData(out -> {
            // Exact order consumed by Session.login().
            out.writeUTF(username == null ? "" : username);
            out.writeUTF(password == null ? "" : password);
            out.writeUTF(version == null ? "" : version);
            out.writeUTF("");
            out.writeUTF("");
            out.writeUTF(random == null ? "" : random);
            out.writeByte(serverId);
        });
        send(HeadlessProtocol.NOT_LOGIN,
                HeadlessProtocol.wrap(HeadlessProtocol.LOGIN, body));
    }

    public HeadlessProtocol.Frame read() throws IOException {
        ensureConnected();
        return codec.readFrame(in);
    }

    public void clientOk() throws IOException {
        ensureConnected();
        send(HeadlessProtocol.NOT_MAP,
                HeadlessProtocol.wrap(HeadlessProtocol.CLIENT_OK, new byte[0]));
    }

    public void selectCharacter(String name) throws IOException {
        ensureConnected();
        byte[] body = HeadlessProtocol.encodeData(out -> out.writeUTF(name == null ? "" : name));
        send(HeadlessProtocol.NOT_MAP,
                HeadlessProtocol.wrap(HeadlessProtocol.SELECT_PLAYER, body));
    }

    private void send(byte command, byte[] payload) throws IOException {
        codec.writeFrame(out, command, payload);
    }

    private void ensureConnected() throws IOException {
        if (socket == null || socket.isClosed() || codec == null) {
            throw new IOException("headless session is not connected");
        }
    }

    @Override
    public void close() throws IOException {
        if (socket != null) socket.close();
        socket = null;
        in = null;
        out = null;
        codec = null;
    }
}
