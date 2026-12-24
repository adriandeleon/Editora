package com.editora.tray;

import java.io.IOException;
import java.lang.foreign.AddressLayout;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.util.ArrayDeque;
import java.util.Deque;

import org.jspecify.annotations.Nullable;

/**
 * A connection to a D-Bus bus through libsystemd's sd-bus, called with the JDK's foreign-function API (no D-Bus
 * library added, as {@code badge.LinuxLauncherEntry} and {@code power.LinuxSleepLock} reach the bus). Only what the
 * tray needs: own a name, serve two objects, send signals and calls, read a call's arguments. sd-bus objects belong to
 * one thread: every method here runs on the tray's bus thread.
 */
final class SdBus {

    static final AddressLayout PTR = ValueLayout.ADDRESS;
    static final ValueLayout.OfInt INT = ValueLayout.JAVA_INT;
    static final ValueLayout.OfLong LONG = ValueLayout.JAVA_LONG;
    static final ValueLayout.OfByte CHAR = ValueLayout.JAVA_BYTE;

    /** {@code sd_bus_error}: name, message, {@code _need_free}. */
    static final MemoryLayout ERROR = MemoryLayout.structLayout(PTR, PTR, INT, MemoryLayout.paddingLayout(4));

    /** {@code sd_bus_message_handler_t}: {@code int (sd_bus_message *m, void *userdata, sd_bus_error *ret_error)}. */
    static final FunctionDescriptor HANDLER = FunctionDescriptor.of(INT, PTR, PTR, PTR);

    private static final Linker LINKER = Linker.nativeLinker();

    /** The bound functions, once per process. */
    private static @Nullable Functions functions;

    /** libsystemd's functions. */
    private record Functions(
            MethodHandle openUser,
            MethodHandle newBus,
            MethodHandle setAddress,
            MethodHandle setBusClient,
            MethodHandle start,
            MethodHandle requestName,
            MethodHandle addObject,
            MethodHandle addMatch,
            MethodHandle newSignal,
            MethodHandle newMethodCall,
            MethodHandle newMethodReturn,
            MethodHandle appendBasic,
            MethodHandle appendArray,
            MethodHandle openContainer,
            MethodHandle closeContainer,
            MethodHandle readBasic,
            MethodHandle readArray,
            MethodHandle enterContainer,
            MethodHandle exitContainer,
            MethodHandle skip,
            MethodHandle getInterface,
            MethodHandle getMember,
            MethodHandle isMethodCall,
            MethodHandle isMethodError,
            MethodHandle getError,
            MethodHandle unref,
            MethodHandle send,
            MethodHandle call,
            MethodHandle callAsync,
            MethodHandle process,
            MethodHandle await,
            MethodHandle getFd,
            MethodHandle getEvents,
            MethodHandle getTimeout,
            MethodHandle flush,
            MethodHandle flushCloseUnref,
            MethodHandle errorSet,
            MethodHandle errorFree) {}

    /** Binds libsystemd's sd-bus; throws when it is missing. Once per process. */
    static synchronized Functions functions() throws IOException {
        Functions f = functions;
        if (f != null) {
            return f;
        }
        SymbolLookup lib;
        try {
            lib = SymbolLookup.libraryLookup("libsystemd.so.0", Arena.global());
        } catch (IllegalArgumentException e) {
            throw new IOException("libsystemd.so.0 is not installed", e);
        }
        f = new Functions(
                bind(lib, "sd_bus_open_user", FunctionDescriptor.of(INT, PTR)),
                bind(lib, "sd_bus_new", FunctionDescriptor.of(INT, PTR)),
                bind(lib, "sd_bus_set_address", FunctionDescriptor.of(INT, PTR, PTR)),
                bind(lib, "sd_bus_set_bus_client", FunctionDescriptor.of(INT, PTR, INT)),
                bind(lib, "sd_bus_start", FunctionDescriptor.of(INT, PTR)),
                bind(lib, "sd_bus_request_name", FunctionDescriptor.of(INT, PTR, PTR, LONG)),
                bind(lib, "sd_bus_add_object", FunctionDescriptor.of(INT, PTR, PTR, PTR, PTR, PTR)),
                bind(lib, "sd_bus_add_match", FunctionDescriptor.of(INT, PTR, PTR, PTR, PTR, PTR)),
                bind(lib, "sd_bus_message_new_signal", FunctionDescriptor.of(INT, PTR, PTR, PTR, PTR, PTR)),
                bind(lib, "sd_bus_message_new_method_call", FunctionDescriptor.of(INT, PTR, PTR, PTR, PTR, PTR, PTR)),
                bind(lib, "sd_bus_message_new_method_return", FunctionDescriptor.of(INT, PTR, PTR)),
                bind(lib, "sd_bus_message_append_basic", FunctionDescriptor.of(INT, PTR, CHAR, PTR)),
                bind(lib, "sd_bus_message_append_array", FunctionDescriptor.of(INT, PTR, CHAR, PTR, LONG)),
                bind(lib, "sd_bus_message_open_container", FunctionDescriptor.of(INT, PTR, CHAR, PTR)),
                bind(lib, "sd_bus_message_close_container", FunctionDescriptor.of(INT, PTR)),
                bind(lib, "sd_bus_message_read_basic", FunctionDescriptor.of(INT, PTR, CHAR, PTR)),
                bind(lib, "sd_bus_message_read_array", FunctionDescriptor.of(INT, PTR, CHAR, PTR, PTR)),
                bind(lib, "sd_bus_message_enter_container", FunctionDescriptor.of(INT, PTR, CHAR, PTR)),
                bind(lib, "sd_bus_message_exit_container", FunctionDescriptor.of(INT, PTR)),
                bind(lib, "sd_bus_message_skip", FunctionDescriptor.of(INT, PTR, PTR)),
                bind(lib, "sd_bus_message_get_interface", FunctionDescriptor.of(PTR, PTR)),
                bind(lib, "sd_bus_message_get_member", FunctionDescriptor.of(PTR, PTR)),
                bind(lib, "sd_bus_message_is_method_call", FunctionDescriptor.of(INT, PTR, PTR, PTR)),
                bind(lib, "sd_bus_message_is_method_error", FunctionDescriptor.of(INT, PTR, PTR)),
                bind(lib, "sd_bus_message_get_error", FunctionDescriptor.of(PTR, PTR)),
                bind(lib, "sd_bus_message_unref", FunctionDescriptor.of(PTR, PTR)),
                bind(lib, "sd_bus_send", FunctionDescriptor.of(INT, PTR, PTR, PTR)),
                bind(lib, "sd_bus_call", FunctionDescriptor.of(INT, PTR, PTR, LONG, PTR, PTR)),
                bind(lib, "sd_bus_call_async", FunctionDescriptor.of(INT, PTR, PTR, PTR, PTR, PTR, LONG)),
                bind(lib, "sd_bus_process", FunctionDescriptor.of(INT, PTR, PTR)),
                bind(lib, "sd_bus_wait", FunctionDescriptor.of(INT, PTR, LONG)),
                bind(lib, "sd_bus_get_fd", FunctionDescriptor.of(INT, PTR)),
                bind(lib, "sd_bus_get_events", FunctionDescriptor.of(INT, PTR)),
                bind(lib, "sd_bus_get_timeout", FunctionDescriptor.of(INT, PTR, PTR)),
                bind(lib, "sd_bus_flush", FunctionDescriptor.of(INT, PTR)),
                bind(lib, "sd_bus_flush_close_unref", FunctionDescriptor.of(PTR, PTR)),
                bind(lib, "sd_bus_error_set", FunctionDescriptor.of(INT, PTR, PTR, PTR)),
                bind(lib, "sd_bus_error_free", FunctionDescriptor.ofVoid(PTR)));
        functions = f;
        return f;
    }

    private static MethodHandle bind(SymbolLookup lib, String name, FunctionDescriptor descriptor) {
        return LINKER.downcallHandle(lib.findOrThrow(name), descriptor);
    }

    /** A handler's upcall stub: {@code target} must be {@code int (MemorySegment, MemorySegment, MemorySegment)}. */
    static MemorySegment handler(MethodHandle target, Arena arena) {
        return LINKER.upcallStub(target, HANDLER, arena);
    }

    private final Functions f;

    /** The bus ({@code sd_bus *}). */
    private final MemorySegment bus;

    private SdBus(Functions f, MemorySegment bus) {
        this.f = f;
        this.bus = bus;
    }

    /** Connects to the user's session bus, or to the bus at {@code address} (a test's own) when given. */
    static SdBus connect(@Nullable String address) throws IOException {
        Functions f = functions();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment out = arena.allocate(PTR);
            if (address == null) {
                check((int) f.openUser().invokeExact(out), "sd_bus_open_user");
                return new SdBus(f, out.get(PTR, 0));
            }
            check((int) f.newBus().invokeExact(out), "sd_bus_new");
            MemorySegment bus = out.get(PTR, 0);
            try {
                check((int) f.setAddress().invokeExact(bus, arena.allocateFrom(address)), "sd_bus_set_address");
                check((int) f.setBusClient().invokeExact(bus, 1), "sd_bus_set_bus_client");
                check((int) f.start().invokeExact(bus), "sd_bus_start");
            } catch (IOException e) {
                MemorySegment ignored = (MemorySegment) f.flushCloseUnref().invokeExact(bus);
                throw e;
            }
            return new SdBus(f, bus);
        } catch (IOException e) {
            throw e;
        } catch (Throwable t) {
            throw new IOException("sd-bus call failed", t);
        }
    }

    /** Takes well-known name {@code name} on the bus. */
    void requestName(String name) throws IOException {
        try (Arena arena = Arena.ofConfined()) {
            check((int) f.requestName().invokeExact(bus, arena.allocateFrom(name), 0L), "sd_bus_request_name");
        } catch (IOException e) {
            throw e;
        } catch (Throwable t) {
            throw new IOException("sd-bus call failed", t);
        }
    }

    /** Serves object {@code path}: every method call to it reaches {@code handler} (from {@link #handler}). */
    void addObject(String path, MemorySegment handler) throws IOException {
        try (Arena arena = Arena.ofConfined()) {
            // A floating slot (NULL): the object lives as long as the bus.
            check(
                    (int) f.addObject()
                            .invokeExact(
                                    bus, MemorySegment.NULL, arena.allocateFrom(path), handler, MemorySegment.NULL),
                    "sd_bus_add_object");
        } catch (IOException e) {
            throw e;
        } catch (Throwable t) {
            throw new IOException("sd-bus call failed", t);
        }
    }

    /** Hands every message matching {@code rule} (a D-Bus match rule) to {@code handler}. */
    void addMatch(String rule, MemorySegment handler) throws IOException {
        try (Arena arena = Arena.ofConfined()) {
            check(
                    (int) f.addMatch()
                            .invokeExact(
                                    bus, MemorySegment.NULL, arena.allocateFrom(rule), handler, MemorySegment.NULL),
                    "sd_bus_add_match");
        } catch (IOException e) {
            throw e;
        } catch (Throwable t) {
            throw new IOException("sd-bus call failed", t);
        }
    }

    /** A new signal message; the caller writes its body and {@link #sendAndUnref sends} it. */
    MemorySegment newSignal(String path, String iface, String member) throws IOException {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment out = arena.allocate(PTR);
            check(
                    (int) f.newSignal()
                            .invokeExact(
                                    bus,
                                    out,
                                    arena.allocateFrom(path),
                                    arena.allocateFrom(iface),
                                    arena.allocateFrom(member)),
                    "sd_bus_message_new_signal");
            return out.get(PTR, 0);
        } catch (IOException e) {
            throw e;
        } catch (Throwable t) {
            throw new IOException("sd-bus call failed", t);
        }
    }

    /** A new method call to {@code destination}; the caller writes its arguments. */
    MemorySegment newMethodCall(String destination, String path, String iface, String member) throws IOException {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment out = arena.allocate(PTR);
            check(
                    (int) f.newMethodCall()
                            .invokeExact(
                                    bus,
                                    out,
                                    arena.allocateFrom(destination),
                                    arena.allocateFrom(path),
                                    arena.allocateFrom(iface),
                                    arena.allocateFrom(member)),
                    "sd_bus_message_new_method_call");
            return out.get(PTR, 0);
        } catch (IOException e) {
            throw e;
        } catch (Throwable t) {
            throw new IOException("sd-bus call failed", t);
        }
    }

    /** The reply to method call {@code call}; the caller writes its body. */
    MemorySegment newMethodReturn(MemorySegment call) throws IOException {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment out = arena.allocate(PTR);
            check((int) f.newMethodReturn().invokeExact(call, out), "sd_bus_message_new_method_return");
            return out.get(PTR, 0);
        } catch (IOException e) {
            throw e;
        } catch (Throwable t) {
            throw new IOException("sd-bus call failed", t);
        }
    }

    /** Sends {@code message} and lets it go. */
    void sendAndUnref(MemorySegment message) throws IOException {
        try {
            check((int) f.send().invokeExact(bus, message, MemorySegment.NULL), "sd_bus_send");
        } catch (IOException e) {
            throw e;
        } catch (Throwable t) {
            throw new IOException("sd-bus call failed", t);
        } finally {
            unref(message);
        }
    }

    /**
     * Sends method call {@code message} and waits up to {@code timeoutMicros} for its reply, which the caller reads
     * and {@link #unref}s; the call is let go. Throws with the bus's error when the call fails.
     */
    MemorySegment call(MemorySegment message, long timeoutMicros) throws IOException {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment error = arena.allocate(ERROR);
            MemorySegment reply = arena.allocate(PTR);
            int r = (int) f.call().invokeExact(bus, message, timeoutMicros, error, reply);
            try {
                if (r < 0) {
                    throw new IOException(errorText(error, r));
                }
            } finally {
                f.errorFree().invokeExact(error);
            }
            return reply.get(PTR, 0);
        } catch (IOException e) {
            throw e;
        } catch (Throwable t) {
            throw new IOException("sd-bus call failed", t);
        } finally {
            unref(message);
        }
    }

    /**
     * Sends method call {@code message}; its reply, or the error that stands for one, reaches {@code handler} later on
     * this thread. The call is let go.
     */
    void callAsync(MemorySegment message, MemorySegment handler) throws IOException {
        try {
            check(
                    (int) f.callAsync().invokeExact(bus, MemorySegment.NULL, message, handler, MemorySegment.NULL, 0L),
                    "sd_bus_call_async");
        } catch (IOException e) {
            throw e;
        } catch (Throwable t) {
            throw new IOException("sd-bus call failed", t);
        } finally {
            unref(message);
        }
    }

    /** Lets {@code message} go (null is fine). */
    void unref(MemorySegment message) {
        try {
            MemorySegment ignored = (MemorySegment) f.unref().invokeExact(message);
        } catch (Throwable t) {
            // Nothing to do: the message leaks.
        }
    }

    /**
     * Handles what the bus has for this connection: one message (a call to a served object, a reply, a signal), or
     * none. Positive when one was handled, 0 when none waits, negative when the connection is gone.
     */
    int process() throws IOException {
        try {
            return (int) f.process().invokeExact(bus, MemorySegment.NULL);
        } catch (Throwable t) {
            throw new IOException("sd-bus call failed", t);
        }
    }

    /**
     * Waits up to {@code timeoutMicros} for something to {@link #process}. The tray's own thread waits on the bus and its
     * wake-up together instead; this is for a connection with nothing else to wait on (the tests' watcher).
     */
    void await(long timeoutMicros) throws IOException {
        try {
            check((int) f.await().invokeExact(bus, timeoutMicros), "sd_bus_wait");
        } catch (IOException e) {
            throw e;
        } catch (Throwable t) {
            throw new IOException("sd-bus call failed", t);
        }
    }

    /** The connection's file descriptor, to wait on. */
    int fd() throws IOException {
        try {
            int fd = (int) f.getFd().invokeExact(bus);
            check(fd, "sd_bus_get_fd");
            return fd;
        } catch (IOException e) {
            throw e;
        } catch (Throwable t) {
            throw new IOException("sd-bus call failed", t);
        }
    }

    /** The {@code poll} events to wait for on {@link #fd}. */
    int events() throws IOException {
        try {
            int events = (int) f.getEvents().invokeExact(bus);
            check(events, "sd_bus_get_events");
            return events;
        } catch (IOException e) {
            throw e;
        } catch (Throwable t) {
            throw new IOException("sd-bus call failed", t);
        }
    }

    /**
     * When the bus next needs {@link #process} without input, in {@code CLOCK_MONOTONIC} microseconds; -1 (as unsigned,
     * {@code UINT64_MAX}) for never.
     */
    long timeout() throws IOException {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment out = arena.allocate(LONG);
            check((int) f.getTimeout().invokeExact(bus, out), "sd_bus_get_timeout");
            return out.get(LONG, 0);
        } catch (IOException e) {
            throw e;
        } catch (Throwable t) {
            throw new IOException("sd-bus call failed", t);
        }
    }

    /** Writes what is queued to the bus. */
    void flush() throws IOException {
        try {
            check((int) f.flush().invokeExact(bus), "sd_bus_flush");
        } catch (IOException e) {
            throw e;
        } catch (Throwable t) {
            throw new IOException("sd-bus call failed", t);
        }
    }

    /** Flushes and closes the connection; the bus is dead afterwards, and so are its objects and names. */
    void close() {
        try {
            MemorySegment ignored = (MemorySegment) f.flushCloseUnref().invokeExact(bus);
        } catch (Throwable t) {
            // Nothing to do: the process's end closes it.
        }
    }

    /** Sets {@code error} (a handler's {@code ret_error}) and returns what the handler returns for it. */
    int fail(MemorySegment error, String name, String message) {
        try (Arena arena = Arena.ofConfined()) {
            return (int) f.errorSet().invokeExact(error, arena.allocateFrom(name), arena.allocateFrom(message));
        } catch (Throwable t) {
            return -5; // EIO
        }
    }

    /** Whether {@code message} is a method call (to any interface and member). */
    boolean isMethodCall(MemorySegment message) {
        try {
            return (int) f.isMethodCall().invokeExact(message, MemorySegment.NULL, MemorySegment.NULL) > 0;
        } catch (Throwable t) {
            return false;
        }
    }

    /** The error {@code message} carries, as "name: text", or null when it is not an error. */
    @Nullable
    String errorOf(MemorySegment message) {
        try {
            if ((int) f.isMethodError().invokeExact(message, MemorySegment.NULL) <= 0) {
                return null;
            }
            MemorySegment error = (MemorySegment) f.getError().invokeExact(message);
            return error.equals(MemorySegment.NULL) ? "error" : errorText(error.reinterpret(ERROR.byteSize()), -1);
        } catch (Throwable t) {
            return "error";
        }
    }

    /** {@code message}'s interface, or "" when it names none. */
    String interfaceOf(MemorySegment message) {
        try {
            return text((MemorySegment) f.getInterface().invokeExact(message));
        } catch (Throwable t) {
            return "";
        }
    }

    /** {@code message}'s member (the method or signal), or "". */
    String memberOf(MemorySegment message) {
        try {
            return text((MemorySegment) f.getMember().invokeExact(message));
        } catch (Throwable t) {
            return "";
        }
    }

    /** Reads the next argument, a string ({@code s}, {@code o}). */
    String readString(MemorySegment message) throws IOException {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment out = arena.allocate(PTR);
            check((int) f.readBasic().invokeExact(message, (byte) 's', out), "sd_bus_message_read_basic");
            return text(out.get(PTR, 0));
        } catch (IOException e) {
            throw e;
        } catch (Throwable t) {
            throw new IOException("sd-bus call failed", t);
        }
    }

    /** Reads the next argument, an {@code i} (or {@code u}, as {@code type} says). */
    int readInt(MemorySegment message, char type) throws IOException {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment out = arena.allocate(INT);
            check((int) f.readBasic().invokeExact(message, (byte) type, out), "sd_bus_message_read_basic");
            return out.get(INT, 0);
        } catch (IOException e) {
            throw e;
        } catch (Throwable t) {
            throw new IOException("sd-bus call failed", t);
        }
    }

    /** Reads the next argument, a boolean. */
    boolean readBool(MemorySegment message) throws IOException {
        return readInt(message, 'b') != 0;
    }

    /** Reads the next argument, an {@code ai}. */
    int[] readInts(MemorySegment message) throws IOException {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment ptr = arena.allocate(PTR);
            MemorySegment size = arena.allocate(LONG);
            check((int) f.readArray().invokeExact(message, (byte) 'i', ptr, size), "sd_bus_message_read_array");
            long bytes = size.get(LONG, 0);
            if (bytes <= 0) {
                return new int[0];
            }
            return ptr.get(PTR, 0).reinterpret(bytes).toArray(INT);
        } catch (IOException e) {
            throw e;
        } catch (Throwable t) {
            throw new IOException("sd-bus call failed", t);
        }
    }

    /** Skips the next arguments, of D-Bus types {@code types}. */
    void skip(MemorySegment message, String types) throws IOException {
        try (Arena arena = Arena.ofConfined()) {
            check((int) f.skip().invokeExact(message, arena.allocateFrom(types)), "sd_bus_message_skip");
        } catch (IOException e) {
            throw e;
        } catch (Throwable t) {
            throw new IOException("sd-bus call failed", t);
        }
    }

    /** Enters the next argument, a container; false at the end of the enclosing array. */
    boolean enter(MemorySegment message, char type, String contents) throws IOException {
        try (Arena arena = Arena.ofConfined()) {
            int r = (int) f.enterContainer().invokeExact(message, (byte) type, arena.allocateFrom(contents));
            check(r, "sd_bus_message_enter_container");
            return r > 0;
        } catch (IOException e) {
            throw e;
        } catch (Throwable t) {
            throw new IOException("sd-bus call failed", t);
        }
    }

    /** Leaves the container entered last. */
    void exit(MemorySegment message) throws IOException {
        try {
            check((int) f.exitContainer().invokeExact(message), "sd_bus_message_exit_container");
        } catch (IOException e) {
            throw e;
        } catch (Throwable t) {
            throw new IOException("sd-bus call failed", t);
        }
    }

    /** A writer of {@code message}'s body. Its values live until {@link Out#release}: send the message before. */
    Out out(MemorySegment message) {
        return new Out(message);
    }

    /** {@link BusOut} over an sd-bus message. */
    final class Out implements BusOut {

        private final MemorySegment message;
        private final Arena arena = Arena.ofConfined();
        /** The containers open, for a failure's message. */
        private final Deque<Character> open = new ArrayDeque<>();

        private Out(MemorySegment message) {
            this.message = message;
        }

        @Override
        public void open(char type, String contents) throws IOException {
            try {
                check(
                        (int) f.openContainer().invokeExact(message, (byte) type, arena.allocateFrom(contents)),
                        "sd_bus_message_open_container " + type + contents);
                open.push(type);
            } catch (IOException e) {
                throw e;
            } catch (Throwable t) {
                throw new IOException("sd-bus call failed", t);
            }
        }

        @Override
        public void close() throws IOException {
            if (open.isEmpty()) {
                throw new IOException("no container is open");
            }
            open.pop();
            try {
                check((int) f.closeContainer().invokeExact(message), "sd_bus_message_close_container");
            } catch (IOException e) {
                throw e;
            } catch (Throwable t) {
                throw new IOException("sd-bus call failed", t);
            }
        }

        /** Lets the writer's values go: after the message was sent. */
        void release() {
            arena.close();
        }

        @Override
        public void string(String value) throws IOException {
            basic('s', arena.allocateFrom(value));
        }

        @Override
        public void objectPath(String value) throws IOException {
            basic('o', arena.allocateFrom(value));
        }

        @Override
        public void int32(int value) throws IOException {
            basic('i', arena.allocateFrom(INT, value));
        }

        @Override
        public void uint32(int value) throws IOException {
            basic('u', arena.allocateFrom(INT, value));
        }

        @Override
        public void bool(boolean value) throws IOException {
            basic('b', arena.allocateFrom(INT, value ? 1 : 0));
        }

        @Override
        public void bytes(byte[] value) throws IOException {
            MemorySegment data = value.length == 0 ? MemorySegment.NULL : arena.allocateFrom(CHAR, value);
            try {
                check(
                        (int) f.appendArray().invokeExact(message, (byte) 'y', data, (long) value.length),
                        "sd_bus_message_append_array");
            } catch (IOException e) {
                throw e;
            } catch (Throwable t) {
                throw new IOException("sd-bus call failed", t);
            }
        }

        private void basic(char type, MemorySegment value) throws IOException {
            try {
                check(
                        (int) f.appendBasic().invokeExact(message, (byte) type, value),
                        "sd_bus_message_append_basic " + type);
            } catch (IOException e) {
                throw e;
            } catch (Throwable t) {
                throw new IOException("sd-bus call failed", t);
            }
        }
    }

    /** A C string at {@code ptr}, or "" at NULL. */
    static String text(MemorySegment ptr) {
        return ptr.equals(MemorySegment.NULL)
                ? ""
                : ptr.reinterpret(Integer.MAX_VALUE).getString(0);
    }

    private static String errorText(MemorySegment error, int r) {
        String name = text(error.get(PTR, 0));
        String message = text(error.get(PTR, PTR.byteSize()));
        if (name.isEmpty() && message.isEmpty()) {
            return "errno " + -r;
        }
        return message.isEmpty() ? name : name + ": " + message;
    }

    static void check(int r, String call) throws IOException {
        if (r < 0) {
            throw new IOException(call + " failed: errno " + -r);
        }
    }
}
