package com.nsoz.headless;

import java.util.ArrayList;
import java.util.List;

/** Runtime state reconstructed from server packets. No J2ME dependencies. */
public final class GameState {
    public volatile boolean loggedIn;
    public volatile boolean inGame;
    public volatile int charId;
    public volatile String charName = "";
    public volatile int level;
    public volatile int classId;
    public volatile int taskId = -1;
    public volatile int x;
    public volatile int y;
    public volatile int mapId = -1;
    public volatile int zoneId = -1;
    public volatile int hp;
    public volatile int maxHp;
    public volatile int mp;
    public volatile int maxMp;
    public volatile int yen;
    public volatile int selectedSkill = -1;
    public final List<HeadlessMob> mobs = new ArrayList<>();
    public final List<HeadlessDrop> drops = new ArrayList<>();

    public synchronized void replaceMobs(List<HeadlessMob> next) {
        mobs.clear();
        mobs.addAll(next);
    }

    public synchronized void replaceDrops(List<HeadlessDrop> next) {
        drops.clear();
        drops.addAll(next);
    }

    public synchronized HeadlessMob mob(int id) {
        for (HeadlessMob mob : mobs) if (mob.id == id) return mob;
        return null;
    }

    public synchronized HeadlessDrop drop(int id) {
        for (HeadlessDrop drop : drops) if (drop.id == id) return drop;
        return null;
    }

    public static final class HeadlessMob {
        public int id;
        public int templateId;
        public int hp;
        public int maxHp;
        public int x;
        public int y;
        public int status;
        public int levelBoss;
        public boolean boss;

        public boolean alive() { return hp > 0 && status != 0; }
    }

    public static final class HeadlessDrop {
        public int id;
        public int templateId;
        public int x;
        public int y;
    }
}
