package com.nsoz.headless;

/**
 * Usage: java com.nsoz.headless.HeadlessMain <host> <port> <username> <password> <version> [character]
 */
public final class HeadlessMain {
    private HeadlessMain() {}

    public static void main(String[] args) throws Exception {
        if (args.length < 5) {
            System.err.println("Usage: HeadlessMain <host> <port> <username> <password> <version> [character]");
            return;
        }
        String host = args[0];
        int port = Integer.parseInt(args[1]);
        String username = args[2];
        String password = args[3];
        String version = args[4];

        try (HeadlessClient client = new HeadlessClient(host, port)) {
            client.connect();
            client.sendClientInfo(version);
            client.login(username, password, version, randomDeviceCode(), "headless-java", (byte) 0);

            HeadlessProtocol.Frame frame;
            while ((frame = client.read()) != null) {
                System.out.println("RX cmd=" + frame.command + " bytes=" + frame.payload.length);
                if (args.length >= 6 && frame.command == HeadlessProtocol.NOT_LOGIN) {
                    // Character selection is intentionally explicit; do not guess a character.
                    // The server sends SELECT_PLAYER as the character-list response.
                }
            }
        }
    }

    private static String randomDeviceCode() {
        return Long.toHexString(System.nanoTime());
    }
}
