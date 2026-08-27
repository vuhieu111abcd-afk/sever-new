package com.nsoz.headless;

/**
 * Minimal entry point:
 *   java ... com.nsoz.headless.HeadlessMain host port user password characterVersion school
 *
 * The character argument is optional; when omitted Auto50 selects the first character.
 */
public final class HeadlessMain {
    private HeadlessMain() {}

    public static void main(String[] args) throws Exception {
        if (args.length < 5) {
            System.err.println("Usage: HeadlessMain <host> <port> <username> <password> <version> [school] [serverId] [device]");
            System.exit(2);
        }

        String host = args[0];
        int port = Integer.parseInt(args[1]);
        String username = args[2];
        String password = args[3];
        String version = args[4];
        int school = args.length >= 6 ? Integer.parseInt(args[5]) : 1;
        int serverId = args.length >= 7 ? Integer.parseInt(args[6]) : 1;
        String device = args.length >= 8 ? args[7] : "headless-auto50";

        Auto50Config config = new Auto50Config();
        config.school = school;
        config.potentialRatio = Auto50Config.defaultPotential(school);

        try (HeadlessClient client = new HeadlessClient(host, port);
             Auto50Controller auto50 = new Auto50Controller(client, config)) {
            client.setVersion(version);
            client.connect();
            client.login(username, password, device, serverId);
            auto50.start();

            while (auto50.isRunning()) Thread.sleep(1000L);
        }
    }
}
