package com.editora.process;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.jspecify.annotations.Nullable;

/**
 * The pure parsers behind {@link ListeningScan}: {@code /proc/net/tcp}, {@code lsof -F} and {@code netstat -ano}
 * output. Unit-tested with fixtures; no I/O.
 */
public final class ListeningParsers {

    private ListeningParsers() {}

    /** The {@code st} column of a socket that listens ({@code TCP_LISTEN}). */
    static final String PROC_LISTEN = "0A";

    /**
     * The listening sockets of a {@code /proc/net/tcp} or {@code tcp6} table: inode → local port. Only rows of
     * {@code uid} (the {@code uid} column), or of anyone when it is negative. The header and broken rows are skipped.
     */
    public static Map<Long, Integer> procNetTcp(List<String> lines, long uid) {
        Map<Long, Integer> out = new LinkedHashMap<>();
        for (String line : lines) {
            String[] f = line.strip().split("\\s+");
            // sl local rem st tx:rx tr:when retrnsmt uid timeout inode …
            if (f.length < 10 || !f[0].endsWith(":") || !PROC_LISTEN.equals(f[3])) {
                continue;
            }
            int colon = f[1].lastIndexOf(':');
            if (colon < 0) {
                continue;
            }
            try {
                int port = Integer.parseInt(f[1].substring(colon + 1), 16);
                long owner = Long.parseLong(f[7]);
                long inode = Long.parseLong(f[9]);
                if (inode != 0 && port > 0 && (uid < 0 || owner == uid)) {
                    out.put(inode, port);
                }
            } catch (NumberFormatException e) {
                // a row this parser does not know: skipped
            }
        }
        return out;
    }

    /** The inode of a {@code /proc/<pid>/fd} link's target, {@code socket:[12345]}; -1 when it is no socket. */
    public static long socketInode(String target) {
        if (!target.startsWith("socket:[") || !target.endsWith("]")) {
            return -1;
        }
        try {
            return Long.parseLong(target.substring(8, target.length() - 1));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** A {@code /proc/<pid>/cmdline}: the arguments, NUL-separated, with a trailing NUL. */
    public static List<String> procCmdline(byte[] bytes) {
        String text = new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
        if (text.isEmpty()) {
            return List.of();
        }
        if (text.endsWith("\0")) {
            text = text.substring(0, text.length() - 1);
        }
        return List.of(text.split("\0", -1));
    }

    /**
     * The listening ports of each process in {@code lsof -nP -iTCP -sTCP:LISTEN -Fpcn} output: {@code p<pid>} starts a
     * process, {@code n<address>} names a socket ({@code *:8080}, {@code 127.0.0.1:8080}, {@code [::1]:8080}). Other
     * fields are ignored.
     */
    public static Map<Long, Set<Integer>> lsofListening(String output) {
        Map<Long, Set<Integer>> out = new LinkedHashMap<>();
        long pid = -1;
        for (String line : output.split("\\R")) {
            if (line.length() < 2) {
                continue;
            }
            char field = line.charAt(0);
            String value = line.substring(1);
            if (field == 'p') {
                pid = parseLong(value);
            } else if (field == 'n' && pid > 0) {
                int port = portOf(value);
                if (port > 0) {
                    out.computeIfAbsent(pid, k -> new TreeSet<>()).add(port);
                }
            }
        }
        return out;
    }

    /** The working directory of each process in {@code lsof -a -p <pids> -d cwd -Fpn} output. */
    public static Map<Long, Path> lsofCwd(String output) {
        Map<Long, Path> out = new LinkedHashMap<>();
        long pid = -1;
        for (String line : output.split("\\R")) {
            if (line.length() < 2) {
                continue;
            }
            char field = line.charAt(0);
            String value = line.substring(1);
            if (field == 'p') {
                pid = parseLong(value);
            } else if (field == 'n' && pid > 0 && value.startsWith("/")) {
                try {
                    out.putIfAbsent(pid, Path.of(value));
                } catch (InvalidPathException e) {
                    // not a path
                }
            }
        }
        return out;
    }

    /**
     * The listening ports of each process in {@code netstat -ano} output: a {@code TCP} row whose foreign address is
     * {@code 0.0.0.0:0} or {@code [::]:0}, which a listening socket has whatever language Windows names its state in.
     */
    public static Map<Long, Set<Integer>> netstatListening(String output) {
        Map<Long, Set<Integer>> out = new LinkedHashMap<>();
        for (String line : output.split("\\R")) {
            String[] f = line.strip().split("\\s+");
            // Proto  Local Address  Foreign Address  State  PID
            if (f.length != 5 || !f[0].equalsIgnoreCase("TCP")) {
                continue;
            }
            String foreign = f[2];
            if (!foreign.endsWith(":0") || !(foreign.startsWith("0.0.0.0") || foreign.startsWith("["))) {
                continue;
            }
            int port = portOf(f[1]);
            long pid = parseLong(f[4]);
            if (port > 0 && pid > 0) {
                out.computeIfAbsent(pid, k -> new TreeSet<>()).add(port);
            }
        }
        return out;
    }

    /** {@code pid<TAB>command line} lines, as {@link NetstatListeningScan} asks PowerShell for them. */
    public static Map<Long, String> tabbedCommandLines(String output) {
        Map<Long, String> out = new LinkedHashMap<>();
        for (String line : output.split("\\R")) {
            int tab = line.indexOf('\t');
            if (tab <= 0) {
                continue;
            }
            long pid = parseLong(line.substring(0, tab).strip());
            String command = line.substring(tab + 1).strip();
            if (pid > 0 && !command.isEmpty()) {
                out.put(pid, command);
            }
        }
        return out;
    }

    /** The port after an address's last colon ({@code *:8080}, {@code [::1]:8080}); -1 for none. */
    static int portOf(@Nullable String address) {
        if (address == null) {
            return -1;
        }
        int arrow = address.indexOf("->");
        String local = arrow < 0 ? address : address.substring(0, arrow);
        int colon = local.lastIndexOf(':');
        if (colon < 0 || colon == local.length() - 1) {
            return -1;
        }
        try {
            int port = Integer.parseInt(local.substring(colon + 1));
            return port > 0 && port < 65536 ? port : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static long parseLong(String text) {
        try {
            return Long.parseLong(text.strip());
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
