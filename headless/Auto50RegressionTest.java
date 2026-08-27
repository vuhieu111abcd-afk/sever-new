package com.nsoz.headless;

/**
 * Regression checks for the client-derived Auto50 wire/config contract.
 * Run with assertions enabled: java -ea com.nsoz.headless.Auto50RegressionTest
 */
public final class Auto50RegressionTest {
    private Auto50RegressionTest() {}

    public static void main(String[] args) {
        testClientOpcodes();
        testSchoolMappings();
        testSkillMilestones();
        System.out.println("Auto50RegressionTest: OK");
    }

    private static void testClientOpcodes() {
        // Values recovered from bO are authoritative over server-side constants.
        assert HeadlessClient.CMD_ITEM_USE == 15 : "ITEM_USE opcode drifted";
        assert HeadlessClient.CMD_ITEMMAP_PICK == 34 : "ITEMMAP_PICK opcode drifted";
        assert HeadlessClient.CMD_NPC_MENU == 47 : "NPC_MENU opcode drifted";
        assert HeadlessClient.CMD_NPC_OPTION == 13 : "NPC_OPTION opcode drifted";
    }

    private static void testSchoolMappings() {
        Auto50Config c = new Auto50Config();
        int[][] expected = {
                {1, 1, 9, 0},
                {2, 1, 9, 1},
                {3, 72, 10, 0},
                {4, 72, 10, 1},
                {5, 27, 11, 0},
                {6, 27, 11, 1}
        };
        for (int[] row : expected) {
            c.school = row[0];
            assert c.schoolMap() == row[1] : "schoolMap mismatch for school=" + row[0];
            assert c.schoolNpc() == row[2] : "schoolNpc mismatch for school=" + row[0];
            assert c.schoolBranch() == row[3] : "schoolBranch mismatch for school=" + row[0];
        }
    }

    private static void testSkillMilestones() {
        Auto50Config c = new Auto50Config();
        c.school = 1;
        assert c.skillAt(9) == -1 : "skill must not be selected before level 10";
        assert c.skillAt(10) == 40 : "level 10 skill mismatch";
        assert c.skillAt(14) == 40 : "level 10 skill should remain active";
        assert c.skillAt(15) == 41 : "level 15 skill mismatch";
        assert c.skillAt(24) == 41 : "level 15 skill should remain active";
        assert c.skillAt(25) == 42 : "level 25 skill mismatch";
    }
}
