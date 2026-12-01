package com.editora.testkit;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.util.concurrent.ThreadLocalRandom;

/**
 * A port for a server a test starts later, by its number, in another process (a Phoenix app, a Flask app).
 *
 * <p>{@code new ServerSocket(0)} hands out a port from the system's ephemeral range, the range the system also takes
 * the local port of every outgoing connection from. Closed and then held only as a number while the test fetches
 * dependencies and compiles (minutes, with many connections opened meanwhile), that port can be taken as the local
 * end of one of them: on CI a Phoenix server then failed with "port 34773 already in use". The ports here are below
 * every system's ephemeral range (Linux starts it at 32768, macOS and Windows at 49152), so only another listener
 * could take one, and they are picked at random so two tests are unlikely to pick the same.
 */
public final class ServerPorts {

    /** The lowest port picked: above the well-known and most registered service ports. */
    static final int FIRST = 20_000;

    /** The highest port picked: below every system's ephemeral range. */
    static final int LAST = 32_000;

    private ServerPorts() {}

    /** A port no one listens on now on the loopback address, outside the ephemeral range. */
    public static int free() throws IOException {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < 200; i++) {
            int port = random.nextInt(FIRST, LAST + 1);
            try (ServerSocket socket = new ServerSocket(port, 1, InetAddress.getLoopbackAddress())) {
                return socket.getLocalPort();
            } catch (IOException taken) {
                // someone listens there: another
            }
        }
        throw new IOException("no free port between " + FIRST + " and " + LAST);
    }
}
