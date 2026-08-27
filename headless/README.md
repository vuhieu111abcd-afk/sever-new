# Headless Runtime

Headless runtime for authenticated client sessions.

## Current protocol findings

The server `Session` establishes a per-connection XOR key before processing the real login flow. The first packet is only used to trigger `sendKey()`. The key is sent with `GET_SESSION_ID`; subsequent command, 2-byte length, and payload bytes are XOR encoded with the rolling key.

After the key exchange, the server expects:

1. `CLIENT_INFO` (`-125`) containing client type, zoom, GPS, dimensions, input flags, platform, language/provider and agent.
2. `LOGIN` (`-127`) containing six UTF strings followed by the server id. The server reads username, password, version, two currently-unused UTF fields, random and server id.
3. `CLIENT_OK` after the account is accepted; the server then loads the character list.
4. `SELECT_PLAYER` (`-126`) with the character name, or `CREATE_PLAYER` (`-125`) with name/gender/head when there is no character.

The exact character-list response format and Auto50 menu/action packet mapping still need to be extracted from the decompiled client before those parts are hard-coded.

## Scope

- Multiple independent account sessions.
- Login and character selection/creation based on the real server protocol.
- Client-compatible Auto50 integration point.
- Per-account logs.
- Start/stop/exit lifecycle.

## Files

- `HeadlessAccount.java` — isolated credentials, state, selected character and Auto50 state.
- `HeadlessManager.java` — concurrent account registry and independent start/stop.
- `HeadlessRuntime.java` — socket transport, session-key exchange, login, character select/create.
- `HeadlessProtocol.java` — packet construction and wire helpers.
- `Auto50Controller.java` — lifecycle boundary; action mapping must come from the original client.

The runtime must not invent packet formats. Protocol details are derived by cross-referencing the server handlers with the decompiled client.
