# Headless Runtime

Narrow headless runtime for the recovered client flow:

**TCP login → character selection → game-state reconstruction → Auto50 state machine.**

The implementation deliberately stops at Auto50. Unrelated quest/combat/NPC branches are not implemented unless they are a direct dependency of this flow.

## Source-of-truth rule

When the server-side source and recovered/decompiled client disagree, the recovered client behavior is authoritative for the headless client. Server code is used to validate framing and handler expectations, not to override a client-derived wire contract.

## Current protocol findings

- `GET_SESSION_ID` establishes the per-connection rolling XOR key.
- Subsequent command, length and payload bytes use that rolling key.
- `CLIENT_INFO` (`-125`) is sent through the `NOT_LOGIN` envelope.
- `LOGIN` (`-127`) is sent through the `NOT_LOGIN` envelope and contains username, password, version, two unused UTF fields, random/device and server id.
- `CLIENT_OK` (`-101`) is sent through the `NOT_MAP` envelope after the account is accepted; the character list is then parsed.
- `SELECT_PLAYER` (`-126`) is sent through the `NOT_MAP` envelope with the selected character name.
- Recovered outbound Auto50-related commands currently wired from the client are: skill select `41`, attack `60`, move `1`, map change `-17`, return `-9`, item use `15`, item-map pick `34`, NPC menu `47`, and NPC option `13`.

## Auto50 runtime currently wired

`Auto50Controller` owns the lifecycle after `HeadlessClient` reaches `inGame` and follows the recovered narrow flow:

- level milestones / skill selection
- task-driven map routing
- school-join handling
- nearest-mob targeting and attack timing
- nearby drop pickup
- task-specific treasure pickup
- return-to-town when HP reaches zero
- stop at level 50

`Auto50Config` contains the recovered school/map/NPC/skill mappings used by the controller.

## Regression coverage

`Auto50RegressionTest` currently verifies the client-derived outbound opcode contract, six school map/NPC/menu mappings, and skill milestones at levels 10/15/25.

`HeadlessProtocolTest` covers the lower-level protocol framing/encoding contract.

## What is still not proven

The remaining blocker is **real end-to-end validation against the actual game server**. Static code and regression checks cannot prove that the reconstructed character-list/game-state packet layout and every Auto50 action payload match the live server byte-for-byte.

The next test should therefore be a real login with a test account and packet/log observation through:

`connect → session key → CLIENT_INFO → LOGIN → CLIENT_OK → character list → SELECT_PLAYER → LOAD_ALL/MAP_INFO → Auto50 first action`.

If the live server rejects or desynchronizes at any point, fix that packet/state boundary from the recovered client first; do not compensate by guessing from server-side code.

## Scope exclusions

- No GUI/J2ME runtime.
- No unrelated quest automation.
- No invented packet formats.
- No requirement to implement branches after Auto50 merely for completeness.
