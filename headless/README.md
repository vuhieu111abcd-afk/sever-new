# Headless client — foundation

This module is intentionally separate from the J2ME client source. It uses only standard Java networking/IO and reproduces the wire behavior needed to establish a session and authenticate.

## Source-of-truth rule

When the server analysis and decompiled client disagree, prefer the observed/decompiled client behavior for client-originated wire details, then verify against the live server implementation before expanding the flow.

The decompiled repository reports 184 original `.class` files and 181 generated `.java` files; anonymous inner classes account for the 3-file difference, and `A.java`/`a.java` plus `aU.java`/`au.java` case distinctions were retained. fileciteturn12file0L2-L2

## Current flow

1. TCP connect.
2. Read the server's unencrypted session-key frame.
3. Decode the delta/XOR session key.
4. Enable independent read/write XOR indices.
5. Send `NOT_LOGIN -> CLIENT_INFO`.
6. Send `NOT_LOGIN -> LOGIN`.
7. Read server frames.
8. Explicitly select a character using `NOT_MAP -> SELECT_PLAYER` when the caller supplies the name.

The server routes `NOT_LOGIN` to login/client-info handlers and `NOT_MAP -> SELECT_PLAYER` to character selection. fileciteturn34file0L2-L2

The server's session implementation confirms that the wire key is generated, sent through `GET_SESSION_ID`, then packet encryption is enabled; read and write key positions are tracked independently. fileciteturn22file0L2-L2

## Important

Do not copy `au`, `aU`, `bp`, `bP`, `aj`, or other J2ME classes into this module. The server repository explicitly requires a clean headless implementation without `javax.microedition.*`, MIDlet, Display, Canvas, or J2ME UI dependencies. fileciteturn13file0L2-L2
