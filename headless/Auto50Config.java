package com.nsoz.headless;

/** Configuration copied as behavior, not as the J2ME UI/RMS implementation. */
public final class Auto50Config {
    public boolean pickAndUpgrade = true;
    public boolean allocatePotential = true;
    public boolean allocateSkills = true;
    public boolean relogOnLevelUp = false;
    public boolean selfDieAfterQuest = false;
    public boolean autoFood = true;
    public boolean useCaveTicket = true;
    public int school = 1; // 1 Sword, 2 Tiêu, 3 Kunai, 4 Bow, 5 Đao, 6 Fan
    public int[] potentialRatio = defaultPotential(1);
    public int keepYen = 0;

    public static int[] defaultPotential(int school) {
        switch (school) {
            case 2: return new int[]{0, 0, 3, 7};
            case 4: return new int[]{0, 0, 4, 6};
            case 6: return new int[]{0, 0, 4, 6};
            case 1:
            case 3:
            case 5:
            default: return new int[]{5, 0, 4, 1};
        }
    }

    public int schoolMap() {
        switch (school) {
            case 1: case 2: return 1;
            case 3: case 4: return 72;
            case 5: case 6: return 27;
            default: return 1;
        }
    }

    public int schoolNpc() {
        switch (school) {
            case 1: case 2: return 9;
            case 3: case 4: return 10;
            case 5: case 6: return 11;
            default: return 9;
        }
    }

    public int schoolBranch() {
        switch (school) {
            case 2: case 4: case 6: return 1;
            default: return 0;
        }
    }

    public int level10Weapon() {
        int[] ids = {0, 94, 114, 99, 109, 105, 119};
        return ids[Math.max(0, Math.min(6, school))];
    }

    public int skillAt(int level) {
        int[] s10 = {0, 40, 49, 58, 67, 76, 85};
        int[] s15 = {0, 41, 50, 59, 68, 77, 86};
        int[] s25 = {0, 42, 51, 60, 69, 78, 87};
        if (school < 1 || school > 6) return -1;
        if (level >= 25) return s25[school];
        if (level >= 15) return s15[school];
        if (level >= 10) return s10[school];
        return -1;
    }
}
