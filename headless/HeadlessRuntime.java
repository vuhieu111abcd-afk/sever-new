package com.nsoz.headless;

import com.nsoz.constants.CMD;
import com.nsoz.network.Message;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Minimal real-protocol runtime for one account. It deliberately keeps game
 * automation separate from connection/login state so multiple accounts can run
 * independently in HeadlessManager.
 */
public final class HeadlessRuntime implements HeadlessTransport {
    private final HeadlessAccount account;
    private final Consumer<String> log;
    private Socket socket;
    private DataInputStream in;
    private DataOutputStream out;
    private byte[] key;
    private int readKeyIndex;
    private int writeKeyIndex;

    public HeadlessRuntime(HeadlessAccount account, Consumer<String> log) {
        this.account = Objects.requireNonNull(account);
        this.log = log == null ? s -> {} : log;
    }

    @Override
    public synchronized void connect() throws IOException {
        if (isOpen()) return;
        account.state(HeadlessAccount.State.CONNECTING);
        // Endpoint is intentionally supplied by the caller through connect(host, port).
        throw new IOException("Use connect(host, port)");
    }

    public synchronized void connect(String host, int port) throws IOException {
        if (isOpen()) return;
        account.state(HeadlessAccount.State.CONNECTING);
        socket = new Socket(host, port);
        socket.setKeepAlive(true);
        in = new DataInputStream(socket.getInputStream());
        out = new DataOutputStream(socket.getOutputStream());
        account.transport(this);
        log.accept("Connected " + account.username());

        // Session.MessageCollector uses the first packet only to trigger sendKey().
        sendPlain(new Message(CMD.LOGIN0));
        Message keyMessage = readPlain();
        if (keyMessage.getCommand() != CMD.GET_SESSION_ID) {
            throw new IOException("Expected GET_SESSION_ID, got " + keyMessage.getCommand());
        }
        key = HeadlessProtocol.decodeSessionKey(keyMessage);
        readKeyIndex = 0;
        writeKeyIndex = 0;
        account.state(HeadlessAccount.State.WAITING_KEY);
        log.accept("Session key received for " + account.username());

        sendEncrypted(buildClientInfo());
        account.state(HeadlessAccount.State.LOGGING_IN);
        sendEncrypted(HeadlessProtocol.buildLogin(
                account.username(), account.password(), account.version(),
                "headless", "", account.random(), account.serverId()));
        log.accept("Login sent for " + account.username());
    }

    private Message buildClientInfo() throws IOException {
        Message m = new Message(CMD.CLIENT_INFO);
        DataOutputStream w = m.writer();
        w.writeByte(0);       // client type
        w.writeByte(1);       // zoom
        w.writeBoolean(false);
        w.writeInt(240);
        w.writeInt(320);
        w.writeBoolean(false);
        w.writeBoolean(false);
        w.writeUTF("headless");
        w.writeInt(0);
        w.writeByte(0);
        w.writeByte(0);       // language id
        w.writeInt(0);        // provider
        w.writeUTF("headless");
        w.flush();
        return m;
    }

    public void selectCharacter(String name) throws IOException {
        account.selectedCharacter(name);
        sendEncrypted(HeadlessProtocol.selectCharacter(name));
        log.accept("Character selected: " + name);
    }

    public void createCharacter(String name, byte gender, byte head) throws IOException {
        sendEncrypted(HeadlessProtocol.createCharacter(name, gender, head));
        log.accept("Character creation requested: " + name);
    }

    public void markClientReady() throws IOException {
        sendEncrypted(HeadlessProtocol.clientOk());
    }

    @Override
    public synchronized void send(Message message) throws IOException {
        sendEncrypted(message);
    }

    private void sendPlain(Message message) throws IOException {
        HeadlessProtocol.writeRaw(out, message);
    }

    private Message readPlain() throws IOException {
        return HeadlessProtocol.readRaw(in);
    }

    private void sendEncrypted(Message message) throws IOException {
        if (!isOpen() || key == null) throw new IOException("Session is not ready");
        byte[] payload = message.getData();
        byte command = HeadlessProtocol.xor(message.getCommand(), key, writeKeyIndex++);
        out.writeByte(command);
        if (writeKeyIndex >= key.length) writeKeyIndex = 0;
        if (payload.length > 0xFFFF) throw new IOException("Message too large");
        byte hi = (byte) (payload.length >>> 8);
        byte lo = (byte) payload.length;
        out.writeByte(HeadlessProtocol.xor(hi, key, writeKeyIndex++));
        if (writeKeyIndex >= key.length) writeKeyIndex = 0;
        out.writeByte(HeadlessProtocol.xor(lo, key, writeKeyIndex++));
        if (writeKeyIndex >= key.length) writeKeyIndex = 0;
        for (byte b : payload) {
            out.writeByte(HeadlessProtocol.xor(b, key, writeKeyIndex++));
            if (writeKeyIndex >= key.length) writeKeyIndex = 0;
        }
        out.flush();
    }

    @Override
    public synchronized Message receive() throws IOException {
        if (!isOpen() || key == null) throw new IOException("Session is not ready");
        byte command = readEncryptedByte();
        int size = ((readEncryptedByte() & 0xFF) << 8) | (readEncryptedByte() & 0xFF);
        byte[] payload = new byte[size];
        for (int i = 0; i < size; i++) payload[i] = readEncryptedByte();
        return new Message(command, payload);
    }

    private byte readEncryptedByte() throws IOException {
        byte raw = in.readByte();
        byte decoded = HeadlessProtocol.xor(raw, key, readKeyIndex++);
        if (readKeyIndex >= key.length) readKeyIndex = 0;
        return decoded;
    }

    @Override
    public synchronized boolean isOpen() {
        return socket != null && socket.isConnected() && !socket.isClosed();
    }

    @Override
    public synchronized void close() {
        account.auto50Running(false);
        try { if (socket != null) socket.close(); } catch (IOException ignored) {}
        socket = null;
        in = null;
        out = null;
        key = null;
        account.state(HeadlessAccount.State.DISCONNECTED);
        log.accept("Disconnected " + account.username());
    }
}
