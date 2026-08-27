package com.nsoz.headless;

import com.nsoz.network.Message;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Runtime boundary for the Auto50 feature. The actual options/actions must be
 * mapped from the decompiled client menu and its packet handlers; this class
 * intentionally does not invent a second Auto50 implementation.
 */
public final class Auto50Controller {
    private final HeadlessAccount account;
    private final Consumer<String> log;
    private final Map<String, Object> options = new ConcurrentHashMap<>();

    public Auto50Controller(HeadlessAccount account, Consumer<String> log) {
        this.account = account;
        this.log = log == null ? s -> {} : log;
    }

    public void setOption(String key, Object value) {
        options.put(key, value);
    }

    public Object option(String key) {
        return options.get(key);
    }

    public Map<String, Object> options() {
        return Map.copyOf(options);
    }

    public void start() {
        if (account.state() != HeadlessAccount.State.IN_GAME) {
            throw new IllegalStateException("Auto50 requires an in-game character");
        }
        account.auto50Running(true);
        log.accept("Auto50 started");
    }

    public void stop() {
        account.auto50Running(false);
        log.accept("Auto50 stopped");
    }

    /** Called by the packet dispatcher after client/server protocol mapping is complete. */
    public void onMessage(Message message) {
        if (message != null && account.auto50Running()) {
            log.accept("Auto50 packet cmd=" + message.getCommand());
        }
    }
}
