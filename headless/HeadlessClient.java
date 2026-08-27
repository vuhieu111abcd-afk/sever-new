package com.nsoz.headless;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/** JDK-only TCP client for the headless Auto50 flow. */
public final class HeadlessClient implements AutoCloseable {
    public static final int CMD_GET_SESSION_ID = -27;
    public static final int CMD_NOT_LOGIN = -29;
    public static final int CMD_NOT_MAP = -28;
    public static final int CMD_SUB_COMMAND = -30;
    public static final int CMD_FULL_SIZE = -32;
    public static final int CMD_CLIENT_INFO = -125;
    public static final int CMD_LOGIN = -127;
    public static final int CMD_SELECT_PLAYER = -126;
    public static final int CMD_CLIENT_OK = -101;
    public static final int CMD_ME_LOAD_ALL = -127;
    public static final int CMD_MAP_INFO = -18;
    public static final int CMD_MAP_CLEAR = -16;
    public static final int CMD_PLAYER_MOVE = 1;
    public static final int CMD_PLAYER_ATTACK = 60;
    // These outbound values are taken from the recovered J2ME client (bO),
    // which is authoritative when it disagrees with the server-side constants.
    public static final int CMD_ITEM_USE = 15;
    public static final int CMD_ITEMMAP_PICK = 34;
    public static final int CMD_MAP_CHANGE = -17;
    public static final int CMD_SKILL_SELECT = 41;
    public static final int CMD_ME_BACK = -9;
    public static final int CMD_NPC_MENU = 47;
    public static final int CMD_NPC_OPTION = 13;

    private final String host;
    private final int port;
    private final GameState state = new GameState();
    private final AtomicBoolean running = new AtomicBoolean();
    private Socket socket;
    private DataInputStream in;
    private DataOutputStream out;
    private byte[] key;
    private int readIndex;
    private int writeIndex;
    private Thread readerThread;
    private Listener listener;
    private String version = "2.1.1";
    private boolean clientOkSent;

    public HeadlessClient(String host, int port) { this.host = host; this.port = port; }
    public GameState state() { return state; }
    public void setListener(Listener listener) { this.listener = listener; }
    public void setVersion(String version) { this.version = version; }

    public void connect() throws IOException {
        socket = new Socket();
        socket.setKeepAlive(true);
        socket.setTcpNoDelay(true);
        socket.connect(new InetSocketAddress(host, port), 10_000);
        in = new DataInputStream(socket.getInputStream());
        out = new DataOutputStream(socket.getOutputStream());

        Packet sessionKey = readRawPacket();
        if (sessionKey.command() != (byte) CMD_GET_SESSION_ID) {
            throw new IOException("Expected session-key packet, got command=" + sessionKey.command());
        }
        installSessionKey(sessionKey.payload());

        running.set(true);
        readerThread = new Thread(this::readLoop, "headless-reader");
        readerThread.setDaemon(true);
        readerThread.start();
        sendClientInfo();
    }

    private void installSessionKey(byte[] payload) throws IOException {
        if (payload.length < 2) throw new IOException("Invalid session key payload");
        int n = payload[0] & 0xFF;
        if (n <= 0 || payload.length < n + 1) throw new IOException("Invalid session key length=" + n);
        key = new byte[n];
        key[0] = payload[1];
        for (int i = 1; i < n; i++) {
            key[i] = (byte) ((payload[i + 1] & 0xFF) ^ (key[i - 1] & 0xFF));
        }
        readIndex = 0;
        writeIndex = 0;
    }

    private byte xorRead(byte b) {
        byte result = (byte) ((b & 0xFF) ^ (key[readIndex] & 0xFF));
        readIndex = (readIndex + 1) % key.length;
        return result;
    }

    private byte xorWrite(byte b) {
        byte result = (byte) ((b & 0xFF) ^ (key[writeIndex] & 0xFF));
        writeIndex = (writeIndex + 1) % key.length;
        return result;
    }

    private Packet readRawPacket() throws IOException {
        byte command = in.readByte();
        int length = in.readUnsignedShort();
        byte[] payload = new byte[length];
        in.readFully(payload);
        return new Packet(command, payload);
    }

    /** Mirrors Session.doSendMessage(): FULL_SIZE uses a 4-byte payload length. */
    private Packet readEncryptedPacket() throws IOException {
        int first = xorRead(in.readByte());
        if (first == CMD_FULL_SIZE) {
            byte command = xorRead(in.readByte());
            int length = ((xorRead(in.readByte()) & 0xFF) << 24)
                    | ((xorRead(in.readByte()) & 0xFF) << 16)
                    | ((xorRead(in.readByte()) & 0xFF) << 8)
                    | (xorRead(in.readByte()) & 0xFF);
            if (length < 0 || length > 16_000_000) throw new IOException("Invalid full packet length=" + length);
            byte[] payload = new byte[length];
            for (int i = 0; i < length; i++) payload[i] = xorRead(in.readByte());
            return new Packet(command, payload);
        }

        byte command = (byte) first;
        int length = ((xorRead(in.readByte()) & 0xFF) << 8) | (xorRead(in.readByte()) & 0xFF);
        if (length < 0 || length > 1_000_000) throw new IOException("Invalid packet length=" + length);
        byte[] payload = new byte[length];
        for (int i = 0; i < length; i++) payload[i] = xorRead(in.readByte());
        return new Packet(command, payload);
    }

    public synchronized void send(Packet packet) throws IOException {
        if (out == null || key == null) throw new IOException("Client is not connected");
        byte[] data = packet.payload();
        if (data.length > 0x7FFF) throw new IOException("Packet too large for normal frame: " + data.length);
        out.writeByte(xorWrite(packet.command()));
        out.writeByte(xorWrite((byte) (data.length >>> 8)));
        out.writeByte(xorWrite((byte) data.length));
        for (byte b : data) out.writeByte(xorWrite(b));
        out.flush();
    }

    private void sendClientInfo() throws IOException {
        send(Packet.build(CMD_NOT_LOGIN, w -> {
            w.writeByte(CMD_CLIENT_INFO);
            w.writeByte(1); // clientType
            w.writeByte(1); // zoomLevel
            w.writeBoolean(false); // GPS
            w.writeInt(240);
            w.writeInt(320);
            w.writeBoolean(false); // QWERTY
            w.writeBoolean(false); // touch
            w.writeUTF("headless-java"); // platform
            w.writeInt(0); // reserved
            w.writeByte(0); // reserved
            w.writeByte(0); // languageId
            w.writeInt(1); // provider
            w.writeUTF("headless-auto50"); // agent
        }));
    }

    public void login(String username, String password, String randomDevice, int serverId) throws IOException {
        send(Packet.build(CMD_NOT_LOGIN, w -> {
            w.writeByte(CMD_LOGIN);
            w.writeUTF(username == null ? "" : username);
            w.writeUTF(password == null ? "" : password);
            w.writeUTF(version);
            w.writeUTF("");
            w.writeUTF("");
            w.writeUTF(randomDevice == null ? "headless" : randomDevice);
            w.writeByte(serverId);
        }));
    }

    public void selectCharacter(String name) throws IOException {
        send(Packet.build(CMD_NOT_MAP, w -> {
            w.writeByte(CMD_SELECT_PLAYER);
            w.writeUTF(name);
        }));
    }

    public void sendClientOk() throws IOException {
        if (clientOkSent) return;
        send(Packet.build(CMD_NOT_MAP, w -> w.writeByte(CMD_CLIENT_OK)));
        clientOkSent = true;
    }

    /** Client-side recovered Auto50 helper; opcode 47 is TASK_GET in server CMD. */
    public void npcMenu(int npcId, int menuIndex) throws IOException {
        send(Packet.build(CMD_NPC_MENU, w -> {
            w.writeByte(npcId);
            w.writeByte(menuIndex);
        }));
    }

    /** Recovered bO.c(int,int,int): opcode 13; optionId is a short on the wire. */
    public void npcOption(int typeClose, int npcId, int menuIndex, int optionIndex) throws IOException {
        send(Packet.build(CMD_NPC_OPTION, w -> {
            w.writeByte(typeClose);
            w.writeByte(npcId);
            w.writeByte(menuIndex);
            w.writeShort(optionIndex);
        }));
    }

    public void move(int x, int y) throws IOException {
        send(Packet.build(CMD_PLAYER_MOVE, w -> { w.writeShort(x); w.writeShort(y); }));
    }

    public void selectSkill(int skillId) throws IOException {
        send(Packet.build(CMD_SKILL_SELECT, w -> w.writeShort(skillId)));
        state.selectedSkill = skillId;
    }

    public void attack(int skillType, int... mobIds) throws IOException {
        send(Packet.build(CMD_PLAYER_ATTACK, w -> {
            w.writeByte(skillType);
            w.writeByte(mobIds.length);
            for (int id : mobIds) w.writeInt(id);
            w.writeByte(0);
        }));
    }

    public void pick(int itemMapId) throws IOException {
        send(Packet.build(CMD_ITEMMAP_PICK, w -> w.writeShort(itemMapId)));
    }

    public void useItem(int bagIndex) throws IOException {
        send(Packet.build(CMD_ITEM_USE, w -> w.writeByte(bagIndex)));
    }

    public void changeMap() throws IOException { send(new Packet(CMD_MAP_CHANGE)); }
    public void returnTown() throws IOException { send(new Packet(CMD_ME_BACK)); }

    private void readLoop() {
        try {
            while (running.get()) dispatch(readEncryptedPacket());
        } catch (EOFException ignored) {
        } catch (Exception e) {
            if (running.get() && listener != null) listener.onError(e);
        } finally {
            running.set(false);
            if (listener != null) listener.onClosed();
        }
    }

    private void dispatch(Packet packet) throws IOException {
        int command = packet.command();
        DataInputStream r = packet.reader();

        // The server only sends the character list after NOT_MAP -> CLIENT_OK.
        // Login creates the User asynchronously, so respond to the first post-login
        // packet rather than racing CLIENT_OK immediately after the LOGIN write.
        if (!clientOkSent && command != CMD_NOT_LOGIN) {
            try { sendClientOk(); } catch (IOException ignored) { }
        }

        if (command == CMD_NOT_LOGIN) {
            int sub = r.readByte();
            if (sub == CMD_SELECT_PLAYER) {
                int count = r.readUnsignedByte();
                CharacterEntry first = null;
                for (int i = 0; i < count; i++) {
                    CharacterEntry c = new CharacterEntry();
                    c.gender = r.readByte();
                    c.name = r.readUTF();
                    c.school = r.readUTF();
                    c.level = r.readByte();
                    c.head = r.readShort();
                    c.weapon = r.readShort();
                    c.body = r.readShort();
                    c.leg = r.readShort();
                    if (first == null) first = c;
                }
                state.loggedIn = true;
                if (listener != null) listener.onCharacterList(first);
            }
            return;
        }

        if (command == CMD_SUB_COMMAND) {
            int sub = r.readByte();
            if (sub == CMD_ME_LOAD_ALL) parseLoadAll(r);
            return;
        }
        if (command == CMD_MAP_INFO) { parseMapInfo(r); return; }
        if (command == CMD_MAP_CLEAR) { state.inGame = false; return; }
        if (command == CMD_PLAYER_MOVE) {
            state.charId = r.readInt();
            state.x = r.readShort();
            state.y = r.readShort();
            return;
        }
        if (command == -1) {
            int mobId = r.readByte() & 0xFF;
            GameState.HeadlessMob mob = state.mob(mobId);
            if (mob != null) {
                mob.hp = r.readInt();
                r.readInt();
                r.readBoolean();
                r.readByte();
                mob.maxHp = r.readInt();
            }
            return;
        }
        if (command == -4) {
            int mobId = r.readByte() & 0xFF;
            GameState.HeadlessMob mob = state.mob(mobId);
            if (mob != null) mob.hp = 0;
            return;
        }
        if (command == 6) {
            GameState.HeadlessDrop drop = new GameState.HeadlessDrop();
            drop.id = r.readShort() & 0xFFFF;
            drop.templateId = r.readShort();
            drop.x = r.readShort();
            drop.y = r.readShort();
            synchronized (state) {
                state.drops.removeIf(x -> x.id == drop.id);
                state.drops.add(drop);
            }
            return;
        }
        if (command == -15) {
            int id = r.readShort() & 0xFFFF;
            synchronized (state) { state.drops.removeIf(x -> x.id == id); }
            return;
        }
        if (command == -122) { state.hp = r.readInt(); return; }
        if (command == -121) { state.mp = r.readInt(); return; }
        if (command == -124) { state.level = r.readByte() & 0xFF; return; }
        if (command == 0) { state.hp = 0; return; }
        if (listener != null) listener.onPacket(packet);
    }

    private void parseLoadAll(DataInputStream r) throws IOException {
        state.charId = r.readInt();
        String clan = r.readUTF();
        if (!clan.isEmpty()) r.readByte();
        state.taskId = r.readByte() & 0xFF;
        r.readByte();
        r.readShort();
        r.readByte();
        state.charName = r.readUTF();
        r.readByte();
        r.readByte();
        state.maxHp = r.readInt();
        state.hp = r.readInt();
        state.maxMp = r.readInt();
        state.mp = r.readInt();
        r.readLong();
        r.readLong();
        r.readShort();
        r.readShort();
        state.classId = r.readByte() & 0xFF;
        state.inGame = true;
        if (listener != null) listener.onGameReady();
    }

    private void parseMapInfo(DataInputStream r) throws IOException {
        state.mapId = r.readByte() & 0xFF;
        r.readByte(); r.readByte(); r.readByte(); r.readUTF();
        state.zoneId = r.readByte() & 0xFF;
        state.x = r.readShort(); state.y = r.readShort();

        int waypoints = r.readUnsignedByte();
        for (int i = 0; i < waypoints; i++) { r.readShort(); r.readShort(); r.readShort(); r.readShort(); }

        int mobCount = r.readUnsignedByte();
        ArrayList<GameState.HeadlessMob> mobs = new ArrayList<>();
        for (int i = 0; i < mobCount; i++) {
            GameState.HeadlessMob mob = new GameState.HeadlessMob();
            r.readBoolean(); r.readBoolean(); r.readBoolean(); r.readBoolean(); r.readBoolean();
            mob.templateId = versionAtLeast(211) ? r.readShort() : (r.readByte() & 0xFF);
            r.readByte();
            mob.hp = r.readInt();
            r.readByte();
            mob.maxHp = r.readInt();
            mob.x = r.readShort(); mob.y = r.readShort();
            mob.status = r.readByte();
            mob.levelBoss = r.readByte();
            mob.boss = r.readBoolean();
            mob.id = i;
            mobs.add(mob);
        }
        state.replaceMobs(mobs);

        int bunhin = r.readUnsignedByte();
        for (int i = 0; i < bunhin; i++) { r.readUTF(); r.readShort(); r.readShort(); }
        int npcs = r.readUnsignedByte();
        for (int i = 0; i < npcs; i++) { r.readByte(); r.readShort(); r.readShort(); r.readByte(); }
        int items = r.readUnsignedByte();
        ArrayList<GameState.HeadlessDrop> drops = new ArrayList<>();
        for (int i = 0; i < items; i++) {
            GameState.HeadlessDrop drop = new GameState.HeadlessDrop();
            drop.id = r.readShort() & 0xFFFF;
            drop.templateId = r.readShort();
            drop.x = r.readShort(); drop.y = r.readShort();
            drops.add(drop);
        }
        if (r.available() > 0) r.readUTF();
        state.replaceDrops(drops);
        state.inGame = true;
    }

    private int parseVersionInt(String v) {
        try { return Integer.parseInt(v.replace(".", "")); }
        catch (Exception e) { return 211; }
    }
    private boolean versionAtLeast(int n) { return parseVersionInt(version) >= n; }

    @Override public void close() {
        running.set(false);
        try { if (socket != null) socket.close(); } catch (IOException ignored) { }
    }

    public interface Listener {
        default void onCharacterList(CharacterEntry first) { }
        default void onGameReady() { }
        default void onPacket(Packet packet) { }
        default void onError(Exception error) { }
        default void onClosed() { }
    }

    public static final class CharacterEntry {
        public byte gender;
        public String name;
        public String school;
        public int level;
        public short head, weapon, body, leg;
    }
}
