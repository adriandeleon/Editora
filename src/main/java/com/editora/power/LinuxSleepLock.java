package com.editora.power;

import java.io.IOException;
import java.lang.foreign.AddressLayout;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;

/**
 * A logind inhibitor lock: {@code org.freedesktop.login1.Manager.Inhibit("sleep:idle", "Editora", "An agent is
 * working", "block")} on the system bus, through libsystemd's sd-bus called with the JDK's foreign-function API (no
 * D-Bus library added). logind answers with a file descriptor and holds the lock while it is open, so
 * {@link #acquire} keeps a close-on-exec copy (a program Editora starts must not inherit the lock) and
 * {@link #release} closes it. A bus is opened for each call and closed after it: holds are rare, and the lock lives
 * in the descriptor, not the connection.
 *
 * <p>Without libsystemd {@link #bind} throws; without logind or a system bus (some containers, WSL) {@link #acquire}
 * does. Called on the inhibitor's thread only.
 */
final class LinuxSleepLock implements SleepInhibitor.Lock {

    /** {@code F_DUPFD_CLOEXEC} in {@code <fcntl.h>} on Linux. */
    static final int F_DUPFD_CLOEXEC = 1030;

    /** {@code sizeof(sd_bus_error)}: two pointers and an int, padded. */
    private static final long ERROR_SIZE = 24;

    private static final AddressLayout PTR = ValueLayout.ADDRESS;
    private static final ValueLayout.OfInt INT = ValueLayout.JAVA_INT;

    private final MethodHandle openSystem;
    private final MethodHandle callMethod;
    private final MethodHandle readBasic;
    private final MethodHandle messageUnref;
    private final MethodHandle flushCloseUnref;
    private final MethodHandle errorFree;
    private final MethodHandle fcntl;
    private final MethodHandle close;

    /** The lock's descriptor while held, else -1. */
    private int fd = -1;

    private LinuxSleepLock(MethodHandle[] h) {
        openSystem = h[0];
        callMethod = h[1];
        readBasic = h[2];
        messageUnref = h[3];
        flushCloseUnref = h[4];
        errorFree = h[5];
        fcntl = h[6];
        close = h[7];
    }

    /** Binds libsystemd's sd-bus and libc's {@code fcntl}/{@code close}; throws when they are missing. */
    static LinuxSleepLock bind() {
        Linker linker = Linker.nativeLinker();
        SymbolLookup systemd = SymbolLookup.libraryLookup("libsystemd.so.0", Arena.global());
        SymbolLookup libc = linker.defaultLookup();
        return new LinuxSleepLock(new MethodHandle[] {
            linker.downcallHandle(systemd.findOrThrow("sd_bus_open_system"), FunctionDescriptor.of(INT, PTR)),
            // int sd_bus_call_method(bus, destination, path, interface, member, error, reply, types, ...): the four
            // strings of "ssss" are its variadic arguments.
            linker.downcallHandle(
                    systemd.findOrThrow("sd_bus_call_method"),
                    FunctionDescriptor.of(INT, PTR, PTR, PTR, PTR, PTR, PTR, PTR, PTR, PTR, PTR, PTR, PTR),
                    Linker.Option.firstVariadicArg(8)),
            linker.downcallHandle(
                    systemd.findOrThrow("sd_bus_message_read_basic"),
                    FunctionDescriptor.of(INT, PTR, ValueLayout.JAVA_BYTE, PTR)),
            linker.downcallHandle(systemd.findOrThrow("sd_bus_message_unref"), FunctionDescriptor.of(PTR, PTR)),
            linker.downcallHandle(systemd.findOrThrow("sd_bus_flush_close_unref"), FunctionDescriptor.of(PTR, PTR)),
            linker.downcallHandle(systemd.findOrThrow("sd_bus_error_free"), FunctionDescriptor.ofVoid(PTR)),
            // int fcntl(int fd, int cmd, ...): the lowest descriptor to use is variadic.
            linker.downcallHandle(
                    libc.findOrThrow("fcntl"),
                    FunctionDescriptor.of(INT, INT, INT, INT),
                    Linker.Option.firstVariadicArg(2)),
            linker.downcallHandle(libc.findOrThrow("close"), FunctionDescriptor.of(INT, INT)),
        });
    }

    @Override
    public void acquire() throws IOException {
        if (fd >= 0) {
            return;
        }
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment busOut = arena.allocate(PTR);
            int r = (int) openSystem.invokeExact(busOut);
            if (r < 0) {
                throw new IOException("no system bus (errno " + -r + ")");
            }
            MemorySegment bus = busOut.get(PTR, 0);
            try {
                fd = inhibit(arena, bus);
            } finally {
                flushCloseUnref.invoke(bus);
            }
        } catch (IOException e) {
            throw e;
        } catch (Throwable t) {
            throw new IOException("sd-bus call failed", t);
        }
    }

    private int inhibit(Arena arena, MemorySegment bus) throws Throwable {
        MemorySegment error = arena.allocate(ERROR_SIZE, 8); // zeroed: SD_BUS_ERROR_NULL
        MemorySegment replyOut = arena.allocate(PTR);
        int r = (int) callMethod.invokeExact(
                bus,
                arena.allocateFrom("org.freedesktop.login1"),
                arena.allocateFrom("/org/freedesktop/login1"),
                arena.allocateFrom("org.freedesktop.login1.Manager"),
                arena.allocateFrom("Inhibit"),
                error,
                replyOut,
                arena.allocateFrom("ssss"),
                arena.allocateFrom("sleep:idle"),
                arena.allocateFrom("Editora"),
                arena.allocateFrom("An agent is working"),
                arena.allocateFrom("block"));
        if (r < 0) {
            String name = string(error.get(PTR, 0));
            String message = string(error.get(PTR, PTR.byteSize()));
            errorFree.invokeExact(error);
            throw new IOException("logind Inhibit failed: " + (name.isEmpty() ? "errno " + -r : name + ": " + message));
        }
        MemorySegment reply = replyOut.get(PTR, 0);
        try {
            MemorySegment fdOut = arena.allocate(INT);
            r = (int) readBasic.invokeExact(reply, (byte) 'h', fdOut);
            if (r <= 0) {
                throw new IOException("logind Inhibit replied without a descriptor (" + r + ")");
            }
            // The reply owns its descriptor and closes it with the reply: keep a copy, closed on exec.
            int copy = (int) fcntl.invokeExact(fdOut.get(INT, 0), F_DUPFD_CLOEXEC, 3);
            if (copy < 0) {
                throw new IOException("could not keep the lock's descriptor");
            }
            return copy;
        } finally {
            messageUnref.invoke(reply);
        }
    }

    @Override
    public void release() throws IOException {
        int held = fd;
        if (held < 0) {
            return;
        }
        fd = -1;
        int r;
        try {
            r = (int) close.invokeExact(held);
        } catch (Throwable t) {
            throw new IOException("close failed", t);
        }
        if (r != 0) {
            throw new IOException("close(" + held + ") failed");
        }
    }

    /** The lock's descriptor while held, else -1. For tests. */
    int descriptor() {
        return fd;
    }

    private static String string(MemorySegment p) {
        return p.equals(MemorySegment.NULL) ? "" : p.reinterpret(Long.MAX_VALUE).getString(0);
    }
}
