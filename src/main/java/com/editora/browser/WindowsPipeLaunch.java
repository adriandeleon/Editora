package com.editora.browser;

import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * The layouts for starting the browser on Windows with its DevTools pipe ({@code --remote-debugging-pipe}): the C
 * runtime's inherited-handle block, the command line and the environment block. Pure, and tested on every system; the
 * kernel32 calls that use them are {@link WindowsPipeNative}'s, which run on Windows only.
 */
final class WindowsPipeLaunch {

    /** The C runtime's flags for an inherited fd: open, and a pipe. */
    static final byte FOPEN = 0x01;

    static final byte FPIPE = 0x08;

    /** No handle: the block's entry for an fd not passed. */
    static final long INVALID_HANDLE_VALUE = -1;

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
}
