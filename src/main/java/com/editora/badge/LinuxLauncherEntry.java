package com.editora.badge;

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
 * The Linux badge: the {@code com.canonical.Unity.LauncherEntry.Update(s app_uri, a{sv} properties)} signal with
 * {@code count} and {@code count-visible}, which Ubuntu's dock, Dash to Dock, KDE's task manager and Plank draw on the
 * app's icon. Sent through libsystemd's sd-bus with the JDK's foreign-function API (no D-Bus library added), as
 * {@code power.LinuxSleepLock} calls logind.
 *
 * <p>The connection to the session bus is opened once and kept: a dock files each badge under its sender's bus name
 * and drops it when that name goes, so a one-off sender (a {@code gdbus emit}) would be gone before the badge showed.
 * Kept, it also takes the badge with it when the app ends, however it ends. Called on the badge's thread only.
 */
final class LinuxLauncherEntry implements AppBadge.Badge {

    /** The object path the signal comes from: the dock reads only the interface and the app's URI. */
    static final String PATH = "/io/github/adriandeleon/Editora/LauncherEntry";

    static final String INTERFACE = "com.canonical.Unity.LauncherEntry";

    static final String MEMBER = "Update";

    /** The most incoming messages read off the connection after a send: it is only drained, never answered. */
    private static final int DRAIN_MAX = 64;

    private static final AddressLayout PTR = ValueLayout.ADDRESS;
    private static final ValueLayout.OfInt INT = ValueLayout.JAVA_INT;
    private static final ValueLayout.OfByte CHAR = ValueLayout.JAVA_BYTE;

    private final String appUri;
    private final MethodHandle newSignal;
    private final MethodHandle appendBasic;
    private final MethodHandle openContainer;
    private final MethodHandle closeContainer;
    private final MethodHandle send;
    private final MethodHandle flush;
    private final MethodHandle process;
    private final MethodHandle messageUnref;
    /** The session bus, open for the app's life ({@code sd_bus *}). */
    private final MemorySegment bus;

    private LinuxLauncherEntry(String appUri, MethodHandle[] h, MemorySegment bus) {
        this.appUri = appUri;
        newSignal = h[1];
        appendBasic = h[2];
        openContainer = h[3];
        closeContainer = h[4];
        send = h[5];
        flush = h[6];
        process = h[7];
        messageUnref = h[8];
        this.bus = bus;
    }

    /**
     * Binds sd-bus and opens the session bus, for the badge of desktop entry {@code desktopId}; throws when libsystemd
     * or a session bus is missing.
     */
    static LinuxLauncherEntry bind(String desktopId) throws IOException {
        Linker linker = Linker.nativeLinker();
        SymbolLookup systemd = SymbolLookup.libraryLookup("libsystemd.so.0", Arena.global());
        MethodHandle[] h = {
            // int sd_bus_open_user(sd_bus **ret)
            linker.downcallHandle(systemd.findOrThrow("sd_bus_open_user"), FunctionDescriptor.of(INT, PTR)),
            // int sd_bus_message_new_signal(sd_bus *, sd_bus_message **, const char *path, *interface, *member)
            linker.downcallHandle(
                    systemd.findOrThrow("sd_bus_message_new_signal"),
                    FunctionDescriptor.of(INT, PTR, PTR, PTR, PTR, PTR)),
            // int sd_bus_message_append_basic(sd_bus_message *, char type, const void *p)
            linker.downcallHandle(
                    systemd.findOrThrow("sd_bus_message_append_basic"), FunctionDescriptor.of(INT, PTR, CHAR, PTR)),
            // int sd_bus_message_open_container(sd_bus_message *, char type, const char *contents)
            linker.downcallHandle(
                    systemd.findOrThrow("sd_bus_message_open_container"), FunctionDescriptor.of(INT, PTR, CHAR, PTR)),
            linker.downcallHandle(
                    systemd.findOrThrow("sd_bus_message_close_container"), FunctionDescriptor.of(INT, PTR)),
            // int sd_bus_send(sd_bus *, sd_bus_message *, uint64_t *cookie)
            linker.downcallHandle(systemd.findOrThrow("sd_bus_send"), FunctionDescriptor.of(INT, PTR, PTR, PTR)),
            linker.downcallHandle(systemd.findOrThrow("sd_bus_flush"), FunctionDescriptor.of(INT, PTR)),
            // int sd_bus_process(sd_bus *, sd_bus_message **r)
            linker.downcallHandle(systemd.findOrThrow("sd_bus_process"), FunctionDescriptor.of(INT, PTR, PTR)),
            linker.downcallHandle(systemd.findOrThrow("sd_bus_message_unref"), FunctionDescriptor.of(PTR, PTR)),
        };
        MemorySegment bus;
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment out = arena.allocate(PTR);
            int r = (int) h[0].invokeExact(out);
            check(r, "sd_bus_open_user");
            bus = out.get(PTR, 0);
        } catch (IOException e) {
            throw e;
        } catch (Throwable t) {
            throw new IOException("sd-bus call failed", t);
        }
        return new LinuxLauncherEntry(appUri(desktopId), h, bus);
    }

    /** {@code application://<desktopId>}, the app URI docks match against the app's desktop entry. Pure. */
    static String appUri(String desktopId) {
        return "application://" + desktopId;
    }

    @Override
    public void show(int count) throws IOException {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment out = arena.allocate(PTR);
            check(
                    (int) newSignal.invokeExact(
                            bus,
                            out,
                            arena.allocateFrom(PATH),
                            arena.allocateFrom(INTERFACE),
                            arena.allocateFrom(MEMBER)),
                    "sd_bus_message_new_signal");
            MemorySegment m = out.get(PTR, 0);
            try {
                append(m, 's', arena.allocateFrom(appUri));
                open(arena, m, 'a', "{sv}");
                entry(arena, m, "count", 'x', arena.allocateFrom(ValueLayout.JAVA_LONG, Math.max(0, count)));
                entry(arena, m, "count-visible", 'b', arena.allocateFrom(INT, count > 0 ? 1 : 0));
                close(m);
                check((int) send.invokeExact(bus, m, MemorySegment.NULL), "sd_bus_send");
            } finally {
                MemorySegment ignored = (MemorySegment) messageUnref.invokeExact(m);
            }
            check((int) flush.invokeExact(bus), "sd_bus_flush");
            drain();
        } catch (IOException e) {
            throw e;
        } catch (Throwable t) {
            throw new IOException("sd-bus call failed", t);
        }
    }

    /** One {@code {sv}} of the properties: {@code key} and its value of D-Bus type {@code type} at {@code value}. */
    private void entry(Arena arena, MemorySegment m, String key, char type, MemorySegment value) throws Throwable {
        open(arena, m, 'e', "sv");
        append(m, 's', arena.allocateFrom(key));
        open(arena, m, 'v', String.valueOf(type));
        append(m, type, value);
        close(m);
        close(m);
    }

    /** Appends a basic value: a string's own bytes, or a pointer to a number (sd-bus's {@code append_basic}). */
    private void append(MemorySegment m, char type, MemorySegment value) throws Throwable {
        check((int) appendBasic.invokeExact(m, (byte) type, value), "sd_bus_message_append_basic");
    }

    private void open(Arena arena, MemorySegment m, char type, String contents) throws Throwable {
        check(
                (int) openContainer.invokeExact(m, (byte) type, arena.allocateFrom(contents)),
                "sd_bus_message_open_container");
    }

    private void close(MemorySegment m) throws Throwable {
        check((int) closeContainer.invokeExact(m), "sd_bus_message_close_container");
    }

    /**
     * Reads what the bus sent this connection (its Hello reply, a name acquired), so nothing piles up on a connection
     * that only sends. Nothing is answered: no object is registered on it.
     */
    private void drain() throws Throwable {
        for (int i = 0; i < DRAIN_MAX; i++) {
            int r = (int) process.invokeExact(bus, MemorySegment.NULL);
            if (r <= 0) {
                return;
            }
        }
    }

    private static void check(int r, String call) throws IOException {
        if (r < 0) {
            throw new IOException(call + " failed: errno " + -r);
        }
    }
}
