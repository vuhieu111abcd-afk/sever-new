package com.nsoz.headless;

import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** Owns independent account runtimes; stopping one account never stops another. */
public final class HeadlessManager {
    private final Map<String, HeadlessAccount> accounts = new ConcurrentHashMap<>();
    private final Consumer<String> log;

    public HeadlessManager(Consumer<String> log) {
        this.log = log == null ? System.out::println : log;
    }

    public HeadlessAccount add(String username, String password, String version,
                               String random, byte serverId) {
        HeadlessAccount account = new HeadlessAccount(username, password, version, random, serverId);
        HeadlessAccount previous = accounts.putIfAbsent(username, account);
        if (previous != null) throw new IllegalArgumentException("Account already exists: " + username);
        return account;
    }

    public HeadlessAccount get(String username) {
        return accounts.get(username);
    }

    public Collection<HeadlessAccount> all() {
        return accounts.values();
    }

    public void start(String username, String host, int port) throws Exception {
        HeadlessAccount account = get(username);
        if (account == null) throw new IllegalArgumentException("Unknown account: " + username);
        HeadlessRuntime runtime = new HeadlessRuntime(account, msg -> log.accept("[" + username + "] " + msg));
        account.transport(runtime);
        runtime.connect(host, port);
    }

    public void stop(String username) {
        HeadlessAccount account = get(username);
        if (account != null) account.stop();
    }

    public void stopAll() {
        for (HeadlessAccount account : accounts.values()) account.stop();
    }
}
