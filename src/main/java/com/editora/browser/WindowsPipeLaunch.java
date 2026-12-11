package com.editora.browser;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.StructLayout;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.VarHandle;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;

import org.jspecify.annotations.Nullable;

/**
 * Starts the browser on Windows with its DevTools pipe ({@code --remote-debugging-pipe}). The browser reads fds 3 and 4
 * as the C runtime's inherited handles, which a parent passes in {@code STARTUPINFO.lpReserved2}, as Node and Puppeteer
 * do; Java's {@link ProcessBuilder} cannot, so this calls kernel32's {@code CreateProcessW} through the JDK's
 * foreign-function API. Only the child's three pipe ends are inherited ({@code PROC_THREAD_ATTRIBUTE_HANDLE_LIST}), and
 * Editora's ends are not inheritable, so no other program ever holds the pipe.
 *
 * <p>The layouts ({@link #crtHandles}, {@link #commandLine}, {@link #environmentBlock}) are pure and tested on every
 * system; the calls run on Windows only.
 */
final class WindowsPipeLaunch {

    /** The C runtime's flags for an inherited fd: open, and a pipe. */
    static final byte FOPEN = 0x01;

    static final byte FPIPE = 0x08;

    private static final int HANDLE_FLAG_INHERIT = 0x1;
    private static final int STARTF_USESTDHANDLES = 0x100;
    private static final int EXTENDED_STARTUPINFO_PRESENT = 0x00080000;
    private static final int CREATE_UNICODE_ENVIRONMENT = 0x00000400;
    private static final int CREATE_NO_WINDOW = 0x08000000;
    private static final long PROC_THREAD_ATTRIBUTE_HANDLE_LIST = 0x20002;
    private static final int ERROR_BROKEN_PIPE = 109;
    private static final int STILL_ACTIVE = 259;
    private static final long INVALID_HANDLE_VALUE = -1;

    /** {@code STARTUPINFOEXW} on x64: {@code STARTUPINFOW} (104 bytes) and the attribute list. */
    private static final int STARTUPINFOEX_SIZE = 112;

    private static final int SI_FLAGS = 60;
    private static final int SI_CB_RESERVED2 = 66;
    private static final int SI_RESERVED2 = 72;
    private static final int SI_STD_INPUT = 80;
    private static final int SI_STD_OUTPUT = 88;
    private static final int SI_STD_ERROR = 96;
    private static final int SI_ATTRIBUTE_LIST = 104;

    /** {@code PROCESS_INFORMATION} on x64. */
    private static final int PI_SIZE = 24;

    private static final int PI_PROCESS = 0;
    private static final int PI_THREAD = 8;
    private static final int PI_PROCESS_ID = 16;

    private WindowsPipeLaunch() {}

    // --- layouts (pure) ----------------------------------------------------------------------------------------------

    /**
     * The C runtime's inherited-handle block ({@code lpReserved2}) for fds 0 to 4: an {@code int} count, a flag byte per
     * fd, then a handle per fd, unaligned. Fd 0 is not passed (the browser reads no input); 1 and 2 are {@code output},
     * 3 is {@code toBrowser}'s other end and 4 {@code fromBrowser}'s.
     */
    static byte[] crtHandles(long output, long browserReads, long browserWrites) {
        long[] handles = {INVALID_HANDLE_VALUE, output, output, browserReads, browserWrites};
        int count = handles.length;
        byte[] out = new byte[Integer.BYTES + count + count * Long.BYTES];
        java.nio.ByteBuffer b = java.nio.ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(count);
        b.put((byte) 0);
        for (int fd = 1; fd < count; fd++) {
            b.put((byte) (FOPEN | FPIPE));
        }
        for (long h : handles) {
            b.putLong(h);
        }
        return out;
    }

    /**
     * The command line {@code CreateProcessW} gets: each argument quoted the way the C runtime's {@code
     * CommandLineToArgvW} reads it back, so a profile path with spaces or quotes stays one argument.
     */
    static String commandLine(List<String> argv) {
        List<String> quoted = new ArrayList<>();
        for (String arg : argv) {
            quoted.add(quote(arg));
        }
        return String.join(" ", quoted);
    }

    static String quote(String arg) {
        if (!arg.isEmpty() && arg.chars().noneMatch(c -> c == ' ' || c == '\t' || c == '\n' || c == 0x0B || c == '"')) {
            return arg;
        }
        StringBuilder b = new StringBuilder("\"");
        int slashes = 0;
        for (int i = 0; i < arg.length(); i++) {
            char c = arg.charAt(i);
            if (c == '\\') {
                slashes++;
            } else if (c == '"') {
                b.append("\\".repeat(slashes * 2 + 1)).append('"');
                slashes = 0;
            } else {
                b.append("\\".repeat(slashes)).append(c);
                slashes = 0;
            }
        }
        return b.append("\\".repeat(slashes * 2)).append('"').toString();
    }

    /**
     * The environment block ({@code CREATE_UNICODE_ENVIRONMENT}): {@code name=value} strings, each ended by a NUL, sorted
     * by name without regard to case as Windows asks, and a NUL after the last.
     */
    static String environmentBlock(Map<String, String> env) {
        TreeMap<String, String> sorted = new TreeMap<>((a, b) -> {
            int c = a.toUpperCase(Locale.ROOT).compareTo(b.toUpperCase(Locale.ROOT));
            return c != 0 ? c : a.compareTo(b);
        });
        sorted.putAll(env);
        StringBuilder b = new StringBuilder();
        sorted.forEach((k, v) -> b.append(k).append('=').append(v).append('\0'));
        if (sorted.isEmpty()) {
            b.append('\0');
        }
        return b.append('\0').toString();
    }

    // --- the calls (Windows) -----------------------------------------------------------------------------------------

    /** Starts {@code argv} with {@code env}, its output (both streams) to one pipe Editora reads, and the DevTools pipe. */
    static PipedProcess start(List<String> argv, Map<String, String> env) throws IOException {
        Kernel32 k = Kernel32.get();
        try (Arena arena = Arena.ofConfined()) {
            long[] output = k.pipe(arena); // [read, write]: the browser's stdout and stderr
            long[] toBrowser = k.pipe(arena); // the browser reads [0] as fd 3
            long[] fromBrowser = k.pipe(arena); // the browser writes [1] as fd 4
            long[] childs = {output[1], toBrowser[0], fromBrowser[1]};
            long[] ours = {output[0], toBrowser[1], fromBrowser[0]};
            boolean started = false;
            try {
                for (long h : childs) {
                    k.inherit(h);
                }
                byte[] crt = crtHandles(output[1], toBrowser[0], fromBrowser[1]);
                MemorySegment reserved2 = arena.allocate(crt.length);
                reserved2.copyFrom(MemorySegment.ofArray(crt));

                MemorySegment handleList = arena.allocate(ValueLayout.JAVA_LONG, childs.length);
                for (int i = 0; i < childs.length; i++) {
                    handleList.setAtIndex(ValueLayout.JAVA_LONG, i, childs[i]);
                }
                MemorySegment attributes = k.attributeList(arena, handleList, childs.length);

                MemorySegment si = arena.allocate(STARTUPINFOEX_SIZE, 8);
                si.set(ValueLayout.JAVA_INT, 0, STARTUPINFOEX_SIZE);
                si.set(ValueLayout.JAVA_INT, SI_FLAGS, STARTF_USESTDHANDLES);
                si.set(ValueLayout.JAVA_SHORT, SI_CB_RESERVED2, (short) crt.length);
                si.set(ValueLayout.ADDRESS, SI_RESERVED2, reserved2);
                si.set(ValueLayout.JAVA_LONG, SI_STD_INPUT, 0L);
                si.set(ValueLayout.JAVA_LONG, SI_STD_OUTPUT, output[1]);
                si.set(ValueLayout.JAVA_LONG, SI_STD_ERROR, output[1]);
                si.set(ValueLayout.ADDRESS, SI_ATTRIBUTE_LIST, attributes);

                MemorySegment pi = arena.allocate(PI_SIZE, 8);
                try {
                    k.createProcess(
                            arena,
                            argv.get(0),
                            commandLine(argv),
                            environmentBlock(env),
                            EXTENDED_STARTUPINFO_PRESENT | CREATE_UNICODE_ENVIRONMENT | CREATE_NO_WINDOW,
                            si,
                            pi);
                } finally {
                    k.deleteAttributeList(attributes);
                }
                long process = pi.get(ValueLayout.JAVA_LONG, PI_PROCESS);
                k.close(pi.get(ValueLayout.JAVA_LONG, PI_THREAD));
                long pid = Integer.toUnsignedLong(pi.get(ValueLayout.JAVA_INT, PI_PROCESS_ID));
                started = true;
                WindowsProcess p = new WindowsProcess(k, process, pid, new HandleInput(k, output[0]));
                return new PipedProcess(p, new HandleOutput(k, toBrowser[1]), new HandleInput(k, fromBrowser[0]));
            } finally {
                for (long h : childs) {
                    k.close(h); // the browser has its own now; its end closes ours
                }
                if (!started) {
                    for (long h : ours) {
                        k.close(h);
                    }
                }
            }
        }
    }

    /** The browser as a {@link Process}: its pid's handle for the exit, its exit code, and its output. */
    private static final class WindowsProcess extends Process {
        private final Kernel32 k;
        private final long pid;
        private final ProcessHandle handle;
        private final InputStream output;
        private long process; // closed once the exit code is known; guarded by this
        private int exitCode = STILL_ACTIVE; // guarded by this

        WindowsProcess(Kernel32 k, long process, long pid, InputStream output) {
            this.k = k;
            this.process = process;
            this.pid = pid;
            this.output = output;
            // Our handle keeps the pid from being used again, so the handle found by it is this process.
            this.handle = ProcessHandle.of(pid).orElseThrow(() -> new IllegalStateException("pid " + pid + " ended"));
        }

        @Override
        public OutputStream getOutputStream() {
            return OutputStream.nullOutputStream();
        }

        @Override
        public InputStream getInputStream() {
            return output;
        }

        @Override
        public InputStream getErrorStream() {
            return InputStream.nullInputStream(); // merged into the output
        }

        @Override
        public int waitFor() {
            handle.onExit().join(); // never fails: it completes when the process ends
            return exitValue();
        }

        @Override
        public synchronized int exitValue() {
            if (process != 0) {
                int code = k.exitCode(process);
                if (code == STILL_ACTIVE && handle.isAlive()) {
                    throw new IllegalThreadStateException("process " + pid + " has not exited");
                }
                exitCode = code;
                k.close(process);
                process = 0;
            }
            return exitCode;
        }

        @Override
        public boolean isAlive() {
            return handle.isAlive();
        }

        @Override
        public CompletableFuture<Process> onExit() {
            return handle.onExit().thenApply(h -> this);
        }

        @Override
        public long pid() {
            return pid;
        }

        @Override
        public ProcessHandle toHandle() {
            return handle;
        }

        @Override
        public void destroy() {
            handle.destroy();
        }

        @Override
        public Process destroyForcibly() {
            handle.destroyForcibly();
            return this;
        }
    }

    /** A pipe's reading end, closed when it ends. */
    private static final class HandleInput extends InputStream {
        private final Kernel32 k;
        private final Arena arena = Arena.ofShared();
        private final MemorySegment buffer = arena.allocate(64 * 1024);
        private final MemorySegment count = arena.allocate(ValueLayout.JAVA_INT);
        private long handle; // guarded by this

        HandleInput(Kernel32 k, long handle) {
            this.k = k;
            this.handle = handle;
        }

        @Override
        public int read() throws IOException {
            byte[] one = new byte[1];
            return read(one, 0, 1) < 0 ? -1 : one[0] & 0xff;
        }

        @Override
        public synchronized int read(byte[] b, int off, int len) throws IOException {
            if (handle == 0) {
                return -1;
            }
            if (len == 0) {
                return 0;
            }
            int n = k.read(handle, buffer, (int) Math.min(len, buffer.byteSize()), count);
            if (n <= 0) {
                close();
                return -1;
            }
            MemorySegment.copy(buffer, ValueLayout.JAVA_BYTE, 0, b, off, n);
            return n;
        }

        @Override
        public synchronized void close() {
            if (handle != 0) {
                k.close(handle);
                handle = 0;
                arena.close();
            }
        }
    }

    /** A pipe's writing end. */
    private static final class HandleOutput extends OutputStream {
        private final Kernel32 k;
        private long handle; // guarded by this

        HandleOutput(Kernel32 k, long handle) {
            this.k = k;
            this.handle = handle;
        }

        @Override
        public void write(int b) throws IOException {
            write(new byte[] {(byte) b}, 0, 1);
        }

        @Override
        public synchronized void write(byte[] b, int off, int len) throws IOException {
            if (handle == 0) {
                throw new IOException("the pipe is closed");
            }
            try (Arena arena = Arena.ofConfined()) {
                MemorySegment data = arena.allocate(Math.max(1, len));
                MemorySegment.copy(b, off, data, ValueLayout.JAVA_BYTE, 0, len);
                MemorySegment written = arena.allocate(ValueLayout.JAVA_INT);
                long done = 0;
                while (done < len) {
                    k.write(handle, data.asSlice(done), (int) (len - done), written);
                    done += Integer.toUnsignedLong(written.get(ValueLayout.JAVA_INT, 0));
                }
            }
        }

        @Override
        public synchronized void close() {
            if (handle != 0) {
                k.close(handle);
                handle = 0;
            }
        }
    }

    /** kernel32's calls, bound once. */
    private static final class Kernel32 {
        private static @Nullable Kernel32 bound;

        private final MethodHandle createPipe;
        private final MethodHandle setHandleInformation;
        private final MethodHandle initializeAttributeList;
        private final MethodHandle updateAttribute;
        private final MethodHandle deleteAttributeList;
        private final MethodHandle createProcess;
        private final MethodHandle closeHandle;
        private final MethodHandle readFile;
        private final MethodHandle writeFile;
        private final MethodHandle getExitCodeProcess;
        private final StructLayout callState;
        private final VarHandle lastError;

        static synchronized Kernel32 get() {
            Kernel32 k = bound;
            if (k == null) {
                k = new Kernel32();
                bound = k;
            }
            return k;
        }

        private Kernel32() {
            Linker linker = Linker.nativeLinker();
            SymbolLookup lib = SymbolLookup.libraryLookup("kernel32", Arena.global());
            callState = (StructLayout) Linker.Option.captureStateLayout();
            lastError = callState.varHandle(MemoryLayout.PathElement.groupElement("GetLastError"));
            Linker.Option capture = Linker.Option.captureCallState("GetLastError");
            ValueLayout ptr = ValueLayout.ADDRESS;
            ValueLayout h = ValueLayout.JAVA_LONG; // HANDLE, as a number
            ValueLayout dword = ValueLayout.JAVA_INT;
            ValueLayout bool = ValueLayout.JAVA_INT;
            ValueLayout size = ValueLayout.JAVA_LONG;
            createPipe = linker.downcallHandle(
                    lib.findOrThrow("CreatePipe"), FunctionDescriptor.of(bool, ptr, ptr, ptr, dword), capture);
            setHandleInformation = linker.downcallHandle(
                    lib.findOrThrow("SetHandleInformation"), FunctionDescriptor.of(bool, h, dword, dword), capture);
            initializeAttributeList = linker.downcallHandle(
                    lib.findOrThrow("InitializeProcThreadAttributeList"),
                    FunctionDescriptor.of(bool, ptr, dword, dword, ptr),
                    capture);
            updateAttribute = linker.downcallHandle(
                    lib.findOrThrow("UpdateProcThreadAttribute"),
                    FunctionDescriptor.of(bool, ptr, dword, size, ptr, size, ptr, ptr),
                    capture);
            deleteAttributeList = linker.downcallHandle(
                    lib.findOrThrow("DeleteProcThreadAttributeList"), FunctionDescriptor.ofVoid(ptr));
            createProcess = linker.downcallHandle(
                    lib.findOrThrow("CreateProcessW"),
                    FunctionDescriptor.of(bool, ptr, ptr, ptr, ptr, bool, dword, ptr, ptr, ptr, ptr),
                    capture);
            closeHandle = linker.downcallHandle(lib.findOrThrow("CloseHandle"), FunctionDescriptor.of(bool, h));
            readFile = linker.downcallHandle(
                    lib.findOrThrow("ReadFile"), FunctionDescriptor.of(bool, h, ptr, dword, ptr, ptr), capture);
            writeFile = linker.downcallHandle(
                    lib.findOrThrow("WriteFile"), FunctionDescriptor.of(bool, h, ptr, dword, ptr, ptr), capture);
            getExitCodeProcess =
                    linker.downcallHandle(lib.findOrThrow("GetExitCodeProcess"), FunctionDescriptor.of(bool, h, ptr));
        }

        /** A new anonymous pipe, neither end inheritable: {@code [read, write]}. */
        long[] pipe(Arena arena) throws IOException {
            MemorySegment read = arena.allocate(ValueLayout.JAVA_LONG);
            MemorySegment write = arena.allocate(ValueLayout.JAVA_LONG);
            succeed(arena, "CreatePipe", createPipe, read, write, MemorySegment.NULL, 0);
            return new long[] {read.get(ValueLayout.JAVA_LONG, 0), write.get(ValueLayout.JAVA_LONG, 0)};
        }

        void inherit(long handle) throws IOException {
            try (Arena arena = Arena.ofConfined()) {
                succeed(
                        arena,
                        "SetHandleInformation",
                        setHandleInformation,
                        handle,
                        HANDLE_FLAG_INHERIT,
                        HANDLE_FLAG_INHERIT);
            }
        }

        /** An attribute list that lets the child inherit only {@code handles}. */
        MemorySegment attributeList(Arena arena, MemorySegment handles, int count) throws IOException {
            MemorySegment size = arena.allocate(ValueLayout.JAVA_LONG);
            call(arena, "InitializeProcThreadAttributeList", initializeAttributeList, MemorySegment.NULL, 1, 0, size);
            MemorySegment list = arena.allocate(size.get(ValueLayout.JAVA_LONG, 0), 8);
            succeed(arena, "InitializeProcThreadAttributeList", initializeAttributeList, list, 1, 0, size);
            try {
                succeed(
                        arena,
                        "UpdateProcThreadAttribute",
                        updateAttribute,
                        list,
                        0,
                        PROC_THREAD_ATTRIBUTE_HANDLE_LIST,
                        handles,
                        (long) count * Long.BYTES,
                        MemorySegment.NULL,
                        MemorySegment.NULL);
            } catch (IOException e) {
                deleteAttributeList(list);
                throw e;
            }
            return list;
        }

        void deleteAttributeList(MemorySegment list) {
            try {
                deleteAttributeList.invokeWithArguments(list);
            } catch (Throwable ignored) {
                // nothing left to undo
            }
        }

        void createProcess(
                Arena arena,
                String program,
                String commandLine,
                String environment,
                int flags,
                MemorySegment startupInfo,
                MemorySegment processInfo)
                throws IOException {
            succeed(
                    arena,
                    "CreateProcessW(" + program + ")",
                    createProcess,
                    wide(arena, program),
                    wide(arena, commandLine), // writable, as CreateProcessW asks
                    MemorySegment.NULL,
                    MemorySegment.NULL,
                    1,
                    flags,
                    wide(arena, environment),
                    MemorySegment.NULL,
                    startupInfo,
                    processInfo);
        }

        /** Reads up to {@code len} bytes into {@code buffer}; 0 at the pipe's end. */
        int read(long handle, MemorySegment buffer, int len, MemorySegment count) throws IOException {
            try (Arena arena = Arena.ofConfined()) {
                MemorySegment state = arena.allocate(callState);
                if (invoke("ReadFile", readFile, state, handle, buffer, len, count, MemorySegment.NULL) == 0) {
                    int error = (int) lastError.get(state, 0L);
                    if (error == ERROR_BROKEN_PIPE) {
                        return 0;
                    }
                    throw new IOException("ReadFile failed with error " + error);
                }
                return count.get(ValueLayout.JAVA_INT, 0);
            }
        }

        void write(long handle, MemorySegment data, int len, MemorySegment written) throws IOException {
            try (Arena arena = Arena.ofConfined()) {
                succeed(arena, "WriteFile", writeFile, handle, data, len, written, MemorySegment.NULL);
            }
        }

        /** The process's exit code, {@link #STILL_ACTIVE} while it runs; -1 when it cannot be read. */
        int exitCode(long process) {
            try (Arena arena = Arena.ofConfined()) {
                MemorySegment code = arena.allocate(ValueLayout.JAVA_INT);
                return invoke("GetExitCodeProcess", getExitCodeProcess, process, code) == 0
                        ? -1
                        : code.get(ValueLayout.JAVA_INT, 0);
            } catch (IOException e) {
                return -1;
            }
        }

        void close(long handle) {
            if (handle == 0 || handle == INVALID_HANDLE_VALUE) {
                return;
            }
            try {
                invoke("CloseHandle", closeHandle, handle);
            } catch (IOException ignored) {
                // nothing to do
            }
        }

        /** Calls {@code call} with a fresh last-error capture first; throws with the error when it returns FALSE. */
        private void succeed(Arena arena, String name, MethodHandle call, Object... args) throws IOException {
            MemorySegment state = arena.allocate(callState);
            Object[] all = new Object[args.length + 1];
            all[0] = state;
            System.arraycopy(args, 0, all, 1, args.length);
            if (invoke(name, call, all) == 0) {
                throw new IOException(name + " failed with error " + (int) lastError.get(state, 0L));
            }
        }

        /** As {@link #succeed}, without the check (a call whose FALSE is expected, as a size query's). */
        private void call(Arena arena, String name, MethodHandle call, Object... args) throws IOException {
            Object[] all = new Object[args.length + 1];
            all[0] = arena.allocate(callState);
            System.arraycopy(args, 0, all, 1, args.length);
            invoke(name, call, all);
        }

        private static int invoke(String name, MethodHandle call, Object... args) throws IOException {
            try {
                return (int) call.invokeWithArguments(args);
            } catch (Throwable t) {
                throw new IOException(name + " could not be called", t);
            }
        }

        private static MemorySegment wide(Arena arena, String s) {
            byte[] bytes = (s + '\0').getBytes(StandardCharsets.UTF_16LE);
            MemorySegment m = arena.allocate(bytes.length, 2);
            m.copyFrom(MemorySegment.ofArray(bytes));
            return m;
        }
    }
}
