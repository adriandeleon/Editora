package com.editora.process;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import com.editora.base.Os;

/**
 * Finds the processes of this user that listen on a TCP port and work in a folder: the programs an agent or a terminal
 * started there (the ADE's Run pane, docs/ade-side-panes.md). One implementation per OS, each a thin reader around a
 * pure parser ({@link ListeningParsers}):
 *
 * <ul>
 *   <li>Linux ({@link ProcListeningScan}): the listening sockets of {@code /proc/net/tcp} and {@code tcp6}, then each
 *       of this user's processes whose {@code cwd} is in the folder, and only those, has its {@code fd} links read.
 *   <li>macOS ({@link LsofListeningScan}): {@code lsof} lists this user's listening sockets, then the working
 *       directories of their processes, in two runs.
 *   <li>Windows ({@link NetstatListeningScan}): {@code netstat -ano} lists the listening sockets. Another process's
 *       working directory is not cheaply readable there, so a process counts as in the folder when its command line
 *       names the folder.
 * </ul>
 *
 * <p>Blocking: never on the FX thread. Never lists this JVM.
 */
public interface ListeningScan {

    /** The processes of this user listening on a TCP port whose working directory is {@code folder} or inside it. */
    List<ListeningProcess> scan(Path folder);

    /** A scan that finds nothing: hosts with no processes to show (tests of other panes). */
    ListeningScan NONE = folder -> List.of();

    /** The scan of this OS; {@link #NONE} on one it does not know. */
    static ListeningScan forThisOs() {
        if (Os.isLinux()) {
            return new ProcListeningScan();
        }
        if (Os.isMac()) {
            return new LsofListeningScan();
        }
        if (Os.isWindows()) {
            return new NetstatListeningScan();
        }
        return NONE;
    }

    /** The command line of {@code process}, the program first; empty when it is not readable. Blocking. */
    static List<String> argvOf(ProcessHandle process) {
        try {
            ProcessHandle.Info info = process.info();
            java.util.Optional<String> command = info.command();
            if (command.isEmpty()) {
                return List.of();
            }
            List<String> out = new java.util.ArrayList<>();
            out.add(command.get());
            info.arguments().ifPresent(a -> out.addAll(List.of(a)));
            return out;
        } catch (RuntimeException e) {
            return List.of();
        }
    }

    /**
     * Whether {@code process} runs as this user (its owner, without a Windows domain, is {@code user.name}); false when
     * its owner cannot be read. What the Run pane's Stop checks before it ends a process Editora did not start.
     */
    static boolean ownedByMe(ProcessHandle process) {
        try {
            return process.info()
                    .user()
                    .map(u -> NetstatListeningScan.sameUser(u, System.getProperty("user.name", "")))
                    .orElse(false);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * Whether {@code dir} is {@code folder} or a folder inside it, by path (both absolute). {@code folder} is also
     * compared as {@code realFolder} (its real path), since the OS reports a working directory with its links resolved.
     */
    static boolean inside(Path dir, Path folder, Path realFolder) {
        Path d = dir.normalize();
        return d.startsWith(folder) || d.startsWith(realFolder);
    }

    /**
     * Whether a command line names {@code folder}, or a path inside it, case-blind and with either slash: how
     * {@link NetstatListeningScan} places a process on Windows.
     */
    static boolean namesFolder(String commandLine, Path folder) {
        String f = folder.toString().replace('\\', '/').toLowerCase(Locale.ROOT);
        while (f.endsWith("/") && f.length() > 1) {
            f = f.substring(0, f.length() - 1);
        }
        if (f.length() <= 3) { // a root ("/", "c:/") names every path
            return false;
        }
        String line = commandLine.replace('\\', '/').toLowerCase(Locale.ROOT);
        int at = line.indexOf(f);
        while (at >= 0) {
            int end = at + f.length();
            if (end == line.length() || "/\"' ;=".indexOf(line.charAt(end)) >= 0) {
                return true;
            }
            at = line.indexOf(f, at + 1);
        }
        return false;
    }
}
