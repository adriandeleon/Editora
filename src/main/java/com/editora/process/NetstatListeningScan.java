package com.editora.process;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.LongPredicate;
import java.util.stream.Collectors;

/**
 * {@link ListeningScan} on Windows: {@code netstat -ano} lists the listening sockets and their process ids. Windows has
 * no cheap way to read another process's working directory, so a process counts as in the folder when its command
 * line names the folder or a path in it ({@link ListeningScan#namesFolder}). A server started with a relative path
 * from inside the folder ({@code node server.js}) is missed there: the known limit (docs/ade-side-panes.md).
 *
 * <p>Command lines come from {@code Win32_Process} through PowerShell, asked only for the listening processes of this
 * user whose command line it does not know yet: a process id is kept with its start time, so a reused id is asked
 * again.
 */
final class NetstatListeningScan implements ListeningScan {

    /** How long {@code netstat} may take. */
    static final Duration NETSTAT_LIMIT = Duration.ofSeconds(5);

    /** How long PowerShell may take: its first start on a machine takes seconds. */
    static final Duration POWERSHELL_LIMIT = Duration.ofSeconds(15);

    private final Function<List<String>, String> exec;
    private final LongPredicate mine;
    private final Function<Long, String> startOf;
    private final long self;

    /** Command lines read before, by process id, with the start time they were read for. */
    private final Map<Long, String[]> known = new HashMap<>();

    NetstatListeningScan() {
        this(
                NetstatListeningScan::run,
                NetstatListeningScan::mine,
                NetstatListeningScan::start,
                ProcessHandle.current().pid());
    }

    /**
     * A scan that runs its commands through {@code exec}, knows this user's processes by {@code mine} and a process's
     * start by {@code startOf} (tests).
     */
    NetstatListeningScan(
            Function<List<String>, String> exec, LongPredicate mine, Function<Long, String> startOf, long self) {
        this.exec = exec;
        this.mine = mine;
        this.startOf = startOf;
        this.self = self;
    }

    @Override
    public synchronized List<ListeningProcess> scan(Path folder) {
        Map<Long, Set<Integer>> listening = ListeningParsers.netstatListening(exec.apply(List.of("netstat", "-ano")));
        listening.remove(self);
        listening.keySet().removeIf(pid -> !mine.test(pid));
        known.keySet().retainAll(listening.keySet());
        if (listening.isEmpty()) {
            return List.of();
        }
        List<Long> ask = new ArrayList<>();
        for (Long pid : listening.keySet()) {
            String[] k = known.get(pid);
            if (k == null || !k[0].equals(startOf.apply(pid))) {
                ask.add(pid);
            }
        }
        if (!ask.isEmpty()) {
            Map<Long, String> lines = ListeningParsers.tabbedCommandLines(exec.apply(powershell(ask)));
            for (Long pid : ask) {
                known.put(pid, new String[] {startOf.apply(pid), lines.getOrDefault(pid, "")});
            }
        }
        Path wanted = folder.normalize(); // absolute already: the chat's folder
        List<ListeningProcess> out = new ArrayList<>();
        listening.forEach((pid, ports) -> {
            String[] k = known.get(pid);
            String line = k == null ? "" : k[1];
            if (!line.isEmpty() && ListeningScan.namesFolder(line, wanted)) {
                out.add(new ListeningProcess(pid, List.copyOf(ports), ProgramArgs.tokenize(line), null));
            }
        });
        return out;
    }

    /** The PowerShell run that prints {@code pid<TAB>command line} for each of {@code pids}. */
    static List<String> powershell(List<Long> pids) {
        String filter = pids.stream().map(p -> "ProcessId=" + p).collect(Collectors.joining(" or "));
        String script = "Get-CimInstance Win32_Process -Filter \"" + filter
                + "\" | ForEach-Object { \"$($_.ProcessId)`t$($_.CommandLine)\" }";
        // -EncodedCommand: Java's Windows launcher does not escape quotes inside an argument (dap.LocalProcesses).
        String encoded = Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
        return List.of("powershell.exe", "-NoProfile", "-NonInteractive", "-EncodedCommand", encoded);
    }

    private static String run(List<String> argv) {
        ProcessRunner.Result r = ProcessRunner.run(
                null, argv.getFirst().startsWith("powershell") ? POWERSHELL_LIMIT : NETSTAT_LIMIT, argv);
        return r.out() == null ? "" : r.out();
    }

    /** Whether {@code pid} runs as this user: its owner, without the domain, is the user's name. */
    static boolean mine(long pid) {
        String me = System.getProperty("user.name", "");
        return ProcessHandle.of(pid)
                .flatMap(h -> {
                    try {
                        return h.info().user();
                    } catch (RuntimeException e) {
                        return java.util.Optional.empty();
                    }
                })
                .map(u -> sameUser(u, me))
                .orElse(false);
    }

    /** Whether owner {@code user} ({@code DOMAIN\name} on Windows) is {@code me}, case-blind. */
    static boolean sameUser(String user, String me) {
        if (me.isBlank()) {
            return false;
        }
        int slash = user.lastIndexOf('\\');
        String name = slash < 0 ? user : user.substring(slash + 1);
        return name.equalsIgnoreCase(me);
    }

    private static String start(Long pid) {
        return ProcessHandle.of(pid)
                .flatMap(h -> h.info().startInstant())
                .map(Object::toString)
                .orElse("");
    }
}
