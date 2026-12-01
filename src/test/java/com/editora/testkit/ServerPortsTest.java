package com.editora.testkit;

import java.net.InetAddress;
import java.net.ServerSocket;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ServerPorts#free()} is a port a server can listen on, outside the ephemeral range: a Phoenix probe that
 * held an ephemeral port as a number while it fetched and compiled found it "already in use".
 */
class ServerPortsTest {

    @Test
    void aFreePortIsBelowTheEphemeralRangeAndCanBeListenedOn() throws Exception {
        for (int i = 0; i < 20; i++) {
            int port = ServerPorts.free();
            assertTrue(port >= ServerPorts.FIRST && port < 32_768, "below every system's ephemeral range: " + port);
            try (ServerSocket socket = new ServerSocket(port, 1, InetAddress.getLoopbackAddress())) {
                assertTrue(socket.isBound(), "listened on: " + port);
            }
        }
    }
}
