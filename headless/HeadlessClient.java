package com.nsoz.headless;

import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Minimal non-rendering client. Credentials are supplied by the caller. */
public final class HeadlessClient implements Closeable {
    private final String host;
    private final int port;
    private Socket socket;
    private DataInputStream in;
    private DataOutputStream out;
    private HeadlessProtocol.Codec codec;

    public HeadlessClient(String host, int port) {
        this.host = host;
        this.port = port;
    }

    public void connect() throws IOException {
        socket = new Socket(host, port);
        socket.setKeepAlive(true);
        in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
        out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));

        // Session-key packet is the only packet sent before XOR is enabled.
        byte command = in.readByte();
        if (command != HeadlessProtocol.GET_SESSION_ID) {
            throw new IOException("expected session-key packet, got " + command);
        }
        int length = in.readUnsignedShort();
        byte[] sessionPayload = new byte[length];
        in.readFully(sessionPayload);
        codec = new HeadlessProtocol.Codec(HeadlessProtocol.decodeSessionKey(sessionPayload));
    }

    public void sendClientInfo(String version) throws IOException {
        requireConnected();
        byte[] payload = HeadlessProtocol.encodeUtf8Data(out -> {
            out.writeByte(1);          // J2ME platform, per client protocol
            out.writeByte(1);          // zoom level
            out.writeBoolean(false);   // GPS/fullscreen-compatible flag
            out.writeInt(240);
            out.writeInt(320);
            out.writeBoolean(false);
            out.writeBoolean(false);
            out.writeUTF("headless-java");
            out.writeInt(0);
            out.writeByte(0);
            out.writeByte(0);
            out.writeInt(0);
            out.writeUTF(version == null ? "" : version);
        });
        codec.writeFrame(out, HeadlessProtocol.NOT_LOGIN,
                HeadlessProtocol.wrap(HeadlessProtocol.CLIENT_INFO, payload));
    }

    public void login(String username, String password, String version,
                      String randomString, String device, byte serverId) throws IOException {
        requireConnected();
        byte[] payload = HeadlessProtocol.encodeUtf8Data(out -> {
            out.writeUTF(username == null ? "" : username);
            out.writeUTF(password == null ? "" : password);
            out.writeUTF(version == null ? "" : version);
            out.writeUTF("");
            out.writeUTF("");
            out.writeUTF(randomString == null ? "" : randomString);
            out.writeByte(serverId);
        });
        codec.writeFrame(out, HeadlessProtocol.NOT_LOGIN,
                HeadlessProtocol.wrap(HeadlessProtocol.LOGIN, payload));
    }

    public HeadlessProtocol.Frame read() throws IOException {
        requireConnected();
        return codec.readFrame(in);
    }

    public void selectCharacter(String name) throws IOException {
        requireConnected();
        byte[] payload = HeadlessProtocol.encodeUtf8Data(out -> out.writeUTF(name == null ? "" : name));
        codec.writeFrame(out, HeadlessProtocol.NOT_MAP,
                HeadlessProtocol.wrap(HeadlessProtocol.SELECT_PLAYER, payload));
    }

    private void requireConnected() throws IOException {
        if (socket == null || socket.isClosed() || codec == null) throw new IOException("not connected");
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
