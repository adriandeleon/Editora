package com.editora.process;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.LongFunction;
import java.util.stream.Collectors;

/**
 * {@link ListeningScan} on macOS: two runs of {@code lsof}. The first lists this user's listening TCP sockets
 * ({@code -a -u <user> -iTCP -sTCP:LISTEN}); with none, there is no second. The second reads the working directory of
 * just those processes ({@code -a -p <pids> -d cwd}). Command lines come from {@link ProcessHandle.Info}, which macOS
 * gives for this user's processes. The codebase has no libproc binding, so this is the cheap way.
 */
final class LsofListeningScan implements ListeningScan {

    /** How long one {@code lsof} may take. */
    static final Duration LIMIT = Duration.ofSeconds(5);

    private final Function<List<String>, String> exec;
    private final LongFunction<List<String>> argvOf;
    private final String user;
    private final long self;

    LsofListeningScan() {
        this(
                LsofListeningScan::run,
                LsofListeningScan::argv,
                System.getProperty("user.name", ""),
                ProcessHandle.current().pid());
    }

    /** A scan that runs {@code lsof} through {@code exec} and reads command lines through {@code argvOf} (tests). */
    LsofListeningScan(Function<List<String>, String> exec, LongFunction<List<String>> argvOf, String user, long self) {
        this.exec = exec;
        this.argvOf = argvOf;
        this.user = user;
        this.self = self;
    }

    @Override
    public List<ListeningProcess> scan(Path folder) {
        if (user.isBlank()) {
            return List.of();
        }
        Map<Long, Set<Integer>> listening = ListeningParsers.lsofListening(
                exec.apply(List.of("lsof", "-nP", "-a", "-u", user, "-iTCP", "-sTCP:LISTEN", "-Fpcn")));
        listening.remove(self);
        if (listening.isEmpty()) {
            return List.of();
        }
        String pids = listening.keySet().stream().map(String::valueOf).collect(Collectors.joining(","));
        Map<Long, Path> cwds =
                ListeningParsers.lsofCwd(exec.apply(List.of("lsof", "-a", "-p", pids, "-d", "cwd", "-Fpn")));
        Path wanted = folder.toAbsolutePath().normalize();
        Path real = realPath(wanted);
        List<ListeningProcess> out = new ArrayList<>();
        listening.forEach((pid, ports) -> {
            Path cwd = cwds.get(pid);
            if (cwd != null && ListeningScan.inside(cwd, wanted, real)) {
                out.add(new ListeningProcess(pid, List.copyOf(ports), argvOf.apply(pid), cwd));
            }
        });
        return out;
    }

    private static String run(List<String> argv) {
        ProcessRunner.Result r = ProcessRunner.run(null, LIMIT, argv);
        return r.out() == null ? "" : r.out(); // lsof exits 1 when it found nothing: the output still holds
    }

    /** The command line of {@code pid}, the program first; empty when it is not readable. */
    static List<String> argv(long pid) {
        return ProcessHandle.of(pid).map(ListeningScan::argvOf).orElse(List.of());
    }

    private static Path realPath(Path folder) {
        try {
            return folder.toRealPath();
        } catch (java.io.IOException | RuntimeException e) {
            return folder;
        }
    }
}
