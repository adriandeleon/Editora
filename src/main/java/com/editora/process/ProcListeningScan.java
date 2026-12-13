package com.editora.process;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import com.editora.perf.BlockingSites;
import org.jspecify.annotations.Nullable;

/**
 * {@link ListeningScan} on Linux, from {@code /proc}. The listening sockets of this user come first, from
 * {@code net/tcp} and {@code net/tcp6} (their {@code uid} column); with none, nothing else is read. Then each process
 * directory is skipped on its owner (one {@code stat}) unless it is this user's, and on its {@code cwd} link unless that
 * is in the folder. Only the processes left have their {@code fd} links read, at most {@link #MAX_FDS} each, and their
 * {@code cmdline}. Another user's process table is never read.
 */
final class ProcListeningScan implements ListeningScan {

    /** Most {@code fd} links read of one process: a JVM has a few hundred, a server under load may have many more. */
    static final int MAX_FDS = 4096;

    private final Path proc;
    private final long uid;
    private final long self;

    ProcListeningScan() {
        this(Path.of("/proc"), ownUid(), ProcessHandle.current().pid());
    }

    /** A scan of the {@code /proc} at {@code proc} (tests build one) for user {@code uid}, never listing {@code self}. */
    ProcListeningScan(Path proc, long uid, long self) {
        this.proc = proc;
        this.uid = uid;
        this.self = self;
    }

    private static long ownUid() {
        try {
            return ((Number) Files.getAttribute(Path.of("/proc/self"), "unix:uid")).longValue();
        } catch (IOException | RuntimeException e) {
            return -2; // matches no row and no process: the scan finds nothing rather than other users' processes
        }
    }

    @Override
    public List<ListeningProcess> scan(Path folder) {
        BlockingSites.enter("ProcListeningScan.scan");
        if (uid < 0) {
            return List.of();
        }
        Map<Long, Integer> sockets = new java.util.HashMap<>();
        sockets.putAll(ListeningParsers.procNetTcp(lines(proc.resolve("net/tcp")), uid));
        sockets.putAll(ListeningParsers.procNetTcp(lines(proc.resolve("net/tcp6")), uid));
        if (sockets.isEmpty()) {
            return List.of();
        }
        Path wanted = folder.toAbsolutePath().normalize();
        Path real = realPath(wanted);
        List<ListeningProcess> out = new ArrayList<>();
        try (DirectoryStream<Path> dirs = Files.newDirectoryStream(proc)) {
            for (Path dir : dirs) {
                long pid = pidOf(dir);
                if (pid <= 0 || pid == self) {
                    continue;
                }
                ListeningProcess found = read(dir, pid, wanted, real, sockets);
                if (found != null) {
                    out.add(found);
                }
            }
        } catch (IOException | RuntimeException e) {
            return out;
        }
        return out;
    }

    /** The process in {@code dir} when it is this user's, works in the folder and listens; else null. */
    private @Nullable ListeningProcess read(Path dir, long pid, Path folder, Path real, Map<Long, Integer> sockets) {
        try {
            Object owner = Files.getAttribute(dir, "unix:uid", LinkOption.NOFOLLOW_LINKS);
            if (!(owner instanceof Number n) || n.longValue() != uid) {
                return null;
            }
            Path cwd = Files.readSymbolicLink(dir.resolve("cwd"));
            if (!cwd.isAbsolute() || !ListeningScan.inside(cwd, folder, real)) {
                return null;
            }
            Set<Integer> ports = new TreeSet<>();
            int seen = 0;
            try (DirectoryStream<Path> fds = Files.newDirectoryStream(dir.resolve("fd"))) {
                for (Path fd : fds) {
                    if (++seen > MAX_FDS) {
                        break;
                    }
                    Integer port = portOf(fd, sockets);
                    if (port != null) {
                        ports.add(port);
                    }
                }
            }
            if (ports.isEmpty()) {
                return null;
            }
            List<String> argv = ListeningParsers.procCmdline(Files.readAllBytes(dir.resolve("cmdline")));
            return new ListeningProcess(pid, List.copyOf(ports), argv, cwd.normalize());
        } catch (IOException | RuntimeException e) {
            return null; // it ended while it was read, or it is not ours to read
        }
    }

    private static @Nullable Integer portOf(Path fd, Map<Long, Integer> sockets) {
        try {
            long inode = ListeningParsers.socketInode(Files.readSymbolicLink(fd).toString());
            return inode < 0 ? null : sockets.get(inode);
        } catch (IOException | RuntimeException e) {
            return null; // closed while it was read
        }
    }

    private static long pidOf(Path dir) {
        Path name = dir.getFileName();
        String n = name == null ? "" : name.toString();
        if (n.isEmpty() || n.length() > 10) {
            return -1;
        }
        for (int i = 0; i < n.length(); i++) {
            if (!Character.isDigit(n.charAt(i))) {
                return -1;
            }
        }
        return Long.parseLong(n);
    }

    private static List<String> lines(Path file) {
        try {
            return Files.readAllLines(file);
        } catch (NoSuchFileException e) {
            return List.of(); // no IPv6
        } catch (IOException | RuntimeException e) {
            return List.of();
        }
    }

    private static Path realPath(Path folder) {
        try {
            return folder.toRealPath();
        } catch (IOException | RuntimeException e) {
            return folder;
        }
    }
}
