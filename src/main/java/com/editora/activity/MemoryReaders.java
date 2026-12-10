package com.editora.activity;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.editora.base.Os;
import com.editora.process.ProcessRunner;

/**
 * The {@link MemoryReader} for each OS, with no new dependency and no program started per sample: {@code /proc} on
 * Linux, and a native call on macOS ({@link MacMemory}) and Windows ({@link WindowsMemory}), with one {@code ps} or
 * {@code tasklist} per sample behind each for when the call cannot be bound.
 */
public final class MemoryReaders {

    private static final Logger LOG = Logger.getLogger(MemoryReaders.class.getName());

    /** Longest one {@code ps} or {@code tasklist} may take; a sample with no memory column beats a stuck one. */
    private static final Duration COMMAND_TIMEOUT = Duration.ofSeconds(3);

    private MemoryReaders() {}

    /** The reader for the OS Editora runs on. */
    public static MemoryReader forThisOs() {
        if (Os.isLinux()) {
            return MemoryReaders::fromProc;
        }
        if (Os.isMac()) {
            return MacMemory.reader(MemoryReaders::fromPs);
        }
        if (Os.isWindows()) {
            return WindowsMemory.reader();
        }
        return pids -> Map.of();
    }

    // --- Linux ---

    private static Map<Long, Long> fromProc(Collection<Long> pids) {
        Map<Long, Long> out = new HashMap<>();
        for (long pid : pids) {
            try {
                long rss = vmRss(Files.readString(Path.of("/proc", Long.toString(pid), "status")));
                if (rss >= 0) {
                    out.put(pid, rss);
                }
            } catch (IOException | RuntimeException e) {
                // Gone since the sample listed it, or not ours to read: no memory for that row.
            }
        }
        return out;
    }

    /** The {@code VmRSS} line of a {@code /proc/<pid>/status} file, in bytes; -1 when it has none (a zombie). */
    static long vmRss(String status) {
        for (String line : status.split("\n")) {
            if (line.startsWith("VmRSS:")) {
                return kib(line.substring("VmRSS:".length()));
            }
        }
        return -1;
    }

    // --- macOS ---

    private static Map<Long, Long> fromPs(Collection<Long> pids) {
        if (pids.isEmpty()) {
            return Map.of();
        }
        List<String> command = new ArrayList<>(List.of("ps", "-o", "pid=,rss=", "-p"));
        StringBuilder list = new StringBuilder();
        for (long pid : pids) {
            list.append(list.isEmpty() ? "" : ",").append(pid);
        }
        command.add(list.toString());
        ProcessRunner.Result result = ProcessRunner.run(null, COMMAND_TIMEOUT, command);
        // ps exits 1 when one of the pids has gone, and still prints the rest.
        return psRss(result.out());
    }

    /** {@code ps -o pid=,rss=} output (rss in KiB) as bytes by pid. */
    static Map<Long, Long> psRss(String out) {
        Map<Long, Long> rss = new HashMap<>();
        for (String line : out.split("\n")) {
            String[] parts = line.trim().split("\\s+");
            if (parts.length >= 2) {
                try {
                    rss.put(Long.parseLong(parts[0]), Long.parseLong(parts[1]) * 1024);
                } catch (NumberFormatException e) {
                    // a header or a partial line
                }
            }
        }
        return rss;
    }

    // --- Windows fallback ---

    /** Every process's working set from one {@code tasklist}, for the pids asked for. */
    static Map<Long, Long> fromTasklist(Collection<Long> pids) {
        if (pids.isEmpty()) {
            return Map.of();
        }
        try {
            ProcessRunner.Result result =
                    ProcessRunner.run(null, COMMAND_TIMEOUT, List.of("tasklist", "/fo", "csv", "/nh"));
            Map<Long, Long> all = tasklistRss(result.out());
            Map<Long, Long> out = new HashMap<>();
            for (long pid : pids) {
                Long bytes = all.get(pid);
                if (bytes != null) {
                    out.put(pid, bytes);
                }
            }
            return out;
        } catch (RuntimeException e) {
            LOG.log(Level.FINE, "tasklist failed", e);
            return Map.of();
        }
    }

    /**
     * {@code tasklist /fo csv /nh} output as bytes by pid. Each line is {@code "name","pid","session","#","12,345 K"};
     * the memory column's separators follow the user's locale, so only its digits are read.
     */
    static Map<Long, Long> tasklistRss(String out) {
        Map<Long, Long> rss = new HashMap<>();
        for (String line : out.split("\r?\n")) {
            List<String> cells = csvCells(line);
            if (cells.size() >= 5) {
                try {
                    long pid = Long.parseLong(cells.get(1).trim());
                    long bytes = kib(cells.get(4));
                    if (bytes >= 0) {
                        rss.put(pid, bytes);
                    }
                } catch (NumberFormatException e) {
                    // not a process line
                }
            }
        }
        return rss;
    }

    private static List<String> csvCells(String line) {
        List<String> cells = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                quoted = !quoted;
            } else if (c == ',' && !quoted) {
                cells.add(cell.toString());
                cell.setLength(0);
            } else {
                cell.append(c);
            }
        }
        cells.add(cell.toString());
        return cells;
    }

    /** The digits of a KiB figure ("  123456 kB", "12.345 K") as bytes; -1 with no digits. */
    private static long kib(String text) {
        long value = 0;
        boolean any = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '0' && c <= '9') {
                value = value * 10 + (c - '0');
                any = true;
            }
        }
        return any ? value * 1024 : -1;
    }
}
