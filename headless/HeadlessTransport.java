package com.nsoz.headless;

import com.nsoz.network.Message;

import java.io.Closeable;
import java.io.IOException;

/** Transport boundary for a real game-server connection. */
public interface HeadlessTransport extends Closeable {
    void connect() throws IOException;
    void send(Message message) throws IOException;
    Message receive() throws IOException;
    boolean isOpen();

    @Override
    void close();
}
