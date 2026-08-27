package com.nsoz.headless;

import java.io.IOException;
import java.util.Comparator;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Auto50 state machine. The task/character state comes from server packets;
 * action selection mirrors the recovered client flow. No GUI or J2ME runtime is used.
 */
public final class Auto50Controller implements HeadlessClient.Listener, AutoCloseable {
    private static final int START_FARM_MAP = 26;
    private static final int TARGET_LEVEL = 50;
    private static final long TICK_MS = 250L;
    private static final long ATTACK_INTERVAL_MS = 900L;
    private static final long SCHOOL_MENU_RETRY_MS = 2_000L;

    private final HeadlessClient client;
    private final Auto50Config config;
    private final AtomicBoolean running = new AtomicBoolean();
    private Thread loop;
    private long lastAttack;
    private long lastSchoolMenu;
    private int lastLevel = -1;

    public Auto50Controller(HeadlessClient client, Auto50Config config) {
        this.client = client;
        this.config = config;
        client.setListener(this);
    }

    public void start() {
        if (!running.compareAndSet(false, true)) return;
        loop = new Thread(this::runLoop, "auto50");
        loop.setDaemon(true);
        loop.start();
    }

    private void runLoop() {
        while (running.get()) {
            try {
                tick();
                Thread.sleep(TICK_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception e) {
                onError(e);
                try { Thread.sleep(500L); } catch (InterruptedException ignored) { return; }
            }
        }
    }

    private void tick() throws IOException {
        GameState s = client.state();
        if (!s.inGame) return;
        if (s.level >= TARGET_LEVEL) { stop(); return; }
        if (s.hp <= 0) { client.returnTown(); return; }

        if (lastLevel >= 0 && s.level > lastLevel) {
            int skill = config.skillAt(s.level);
            if (skill >= 0 && skill != s.selectedSkill) client.selectSkill(skill);
        }
        lastLevel = s.level;

        // Task 9 is the first hard Auto50 boundary where the recovered client
        // gives us exact school map/NPC/branch constants. Do not invent any
        // later quest option indices here; wait for the server to advance taskId.
        if (s.taskId == 9) {
            handleSchoolJoin(s);
            return;
        }

        int targetMap = targetMapForTask(s.taskId, s.level);
        if (targetMap >= 0 && s.mapId != targetMap) {
            client.changeMap();
            return;
        }

        if (s.taskId == 24) {
            GameState.HeadlessDrop treasure = s.drops.stream()
                    .filter(d -> d.templateId == 233 || d.templateId == 234 || d.templateId == 235)
                    .findFirst().orElse(null);
            if (treasure != null) {
                moveToward(treasure.x, treasure.y);
                if (distance(s.x, s.y, treasure.x, treasure.y) < 150) client.pick(treasure.id);
                return;
            }
        }

        GameState.HeadlessDrop drop = s.drops.stream()
                .filter(d -> distance(s.x, s.y, d.x, d.y) < 150)
                .min(Comparator.comparingInt(d -> distance(s.x, s.y, d.x, d.y)))
                .orElse(null);
        if (drop != null) {
            moveToward(drop.x, drop.y);
            if (distance(s.x, s.y, drop.x, drop.y) < 150) client.pick(drop.id);
            return;
        }
        farmCurrentMap();
    }

    private void handleSchoolJoin(GameState s) throws IOException {
        if (s.level < 10) {
            if (s.mapId != START_FARM_MAP) {
                client.changeMap();
            } else {
                farmCurrentMap();
            }
            return;
        }

        int schoolMap = config.schoolMap();
        if (s.mapId != schoolMap) {
            client.changeMap();
            return;
        }

        // Recovered from o.java:
        //   h = [0,1,1,72,72,27,27]  school map
        //   i = [0,9,9,10,10,11,11]  school NPC
        //   j = [0,0,1,0,1,0,1]      school branch/menu index
        // bO.v(npcId, menuIndex) is the exact outgoing packet for this step.
        long now = System.currentTimeMillis();
        if (now - lastSchoolMenu >= SCHOOL_MENU_RETRY_MS) {
            client.npcMenu(config.schoolNpc(), config.schoolBranch());
            lastSchoolMenu = now;
        }
        // The server/client state must advance taskId after successful school
        // joining. We deliberately do not guess the following option packet.
    }

    private void farmCurrentMap() throws IOException {
        GameState s = client.state();
        GameState.HeadlessMob mob = s.mobs.stream()
                .filter(GameState.HeadlessMob::alive)
                .min(Comparator.comparingInt(m -> distance(s.x, s.y, m.x, m.y)))
                .orElse(null);
        if (mob == null) return;

        int skill = config.skillAt(s.level);
        if (skill >= 0 && skill != s.selectedSkill) client.selectSkill(skill);
        if (distance(s.x, s.y, mob.x, mob.y) > 100) {
            moveToward(mob.x, mob.y);
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastAttack >= ATTACK_INTERVAL_MS) {
            if (skill >= 0) client.attack(skill, mob.id);
            lastAttack = now;
        }
    }

    private void moveToward(int tx, int ty) throws IOException {
        GameState s = client.state();
        int dx = tx - s.x;
        int dy = ty - s.y;
        double len = Math.sqrt((double) dx * dx + (double) dy * dy);
        if (len < 1) return;
        int step = (int) Math.min(40, Math.ceil(len));
        int nx = s.x + (int) Math.round(dx * step / len);
        int ny = s.y + (int) Math.round(dy * step / len);
        client.move(nx, ny);
    }

    private static int targetMapForTask(int task, int level) {
        switch (task) {
            case 17: case 18: case 19: return 33;
            case 20: case 21: case 22: case 23: return 34;
            case 24: case 25: return 52;
            case 26: case 27: return 64;
            case 28: case 29: case 30: return 15;
            case 31: case 32: return 16;
            case 33: return 41;
            case 34: case 35: return 42;
            case 36: return 62;
            case 37: return 44;
            case 38: return 18;
            case 39: return 59;
            case 40: case 41: return 45;
            case 42: return 53;
            default: return level < 10 ? START_FARM_MAP : -1;
        }
    }

    private static int distance(int x1, int y1, int x2, int y2) {
        return (int) Math.sqrt((long) (x1 - x2) * (x1 - x2) + (long) (y1 - y2) * (y1 - y2));
    }

    @Override public void onCharacterList(HeadlessClient.CharacterEntry first) {
        if (first == null) { onError(new IOException("Login succeeded but no character was returned")); return; }
        try { client.selectCharacter(first.name); } catch (IOException e) { onError(e); }
    }

    @Override public void onGameReady() {
        try {
            int skill = config.skillAt(client.state().level);
            if (skill >= 0) client.selectSkill(skill);
        } catch (IOException e) { onError(e); }
    }

    @Override public void onError(Exception error) { System.err.println("[Auto50] " + error.getMessage()); }
    @Override public void onClosed() { running.set(false); }
    public boolean isRunning() { return running.get(); }
    public void stop() { running.set(false); if (loop != null) loop.interrupt(); }
    @Override public void close() { stop(); }
}
