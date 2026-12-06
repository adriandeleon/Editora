package com.editora.dap;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Loopback ports for a debugger to listen on, picked here and passed to the program that binds them. A port is free
 * only when it is picked: two sessions that start together (a compound launch, two windows) were handed the same one,
 * and the second connected to the first's debugger (LSP/DAP review 2026-12-06, D10). A port handed out is not handed
 * out again for {@link #HELD_NANOS}, long enough for its program to have bound it.
 */
public final class FreePorts {

    /** How long a port handed out is held back from the next pick. */
    static final long HELD_NANOS = TimeUnit.SECONDS.toNanos(60);

    /** Port → when it was handed out. */
    private static final Map<Integer, Long> HANDED_OUT = new ConcurrentHashMap<>();

    private FreePorts() {}

    /** A port free on the loopback address now and not handed out lately. */
    public static int pick() throws IOException {
        long now = System.nanoTime();
        HANDED_OUT.values().removeIf(at -> now - at > HELD_NANOS);
        for (int attempt = 0; attempt < 20; attempt++) {
            int port;
            try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
                port = socket.getLocalPort();
            }
            if (HANDED_OUT.putIfAbsent(port, now) == null) {
                return port;
            }
        }
        throw new IOException("no free loopback port");
    }

    /** {@link #pick}, or {@code fallback} when none can be had. */
    public static int pickOr(int fallback) {
        try {
            return pick();
        } catch (IOException e) {
            return fallback;
        }
    }

    /** TEST SEAM: marks {@code port} handed out now, as a pick does. */
    static void handOutForTest(int port) {
        HANDED_OUT.put(port, System.nanoTime());
    }

    /** TEST SEAM: whether {@code port} is held back from the next pick. */
    static boolean heldForTest(int port) {
        return HANDED_OUT.containsKey(port);
    }
}
