package com.nsoz.headless;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

/** One independent headless client session. */
public final class HeadlessAccount {
    public enum State { DISCONNECTED, CONNECTING, WAITING_KEY, LOGGING_IN, CHARACTER_SELECT, IN_GAME, STOPPING, ERROR }

    private final String username;
    private final String password;
    private final String version;
    private final String random;
    private final byte serverId;
    private final AtomicReference<State> state = new AtomicReference<>(State.DISCONNECTED);
    private volatile String selectedCharacter;
    private volatile boolean auto50Running;
    private volatile HeadlessTransport transport;

    public HeadlessAccount(String username, String password, String version, String random, byte serverId) {
        this.username = Objects.requireNonNull(username);
        this.password = Objects.requireNonNull(password);
        this.version = Objects.requireNonNull(version);
        this.random = random == null ? "" : random;
        this.serverId = serverId;
    }

    public String username() { return username; }
    public String password() { return password; }
    public String version() { return version; }
    public String random() { return random; }
    public byte serverId() { return serverId; }
    public State state() { return state.get(); }
    public void state(State value) { state.set(value); }
    public String selectedCharacter() { return selectedCharacter; }
    public void selectedCharacter(String value) { selectedCharacter = value; }
    public boolean auto50Running() { return auto50Running; }
    public void auto50Running(boolean value) { auto50Running = value; }
    public HeadlessTransport transport() { return transport; }
    public void transport(HeadlessTransport value) { transport = value; }

    public void stop() {
        state.set(State.STOPPING);
        auto50Running = false;
        HeadlessTransport t = transport;
        if (t != null) t.close();
        state.set(State.DISCONNECTED);
    }
}
