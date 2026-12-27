package com.editora.ui;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

import com.editora.process.ListeningProcess;
import com.editora.process.ListeningScan;
import org.jspecify.annotations.Nullable;

/**
 * What the Run pane's Running section lists (docs/ade-side-panes.md): the apps that run from the chat's folder, from
 * two sources deduplicated by process id. One is the processes that listen on a TCP port and work in the folder
 * ({@link com.editora.process.ListeningScan}); the other is the IDE windows' own runs there. Each app says where it
 * came from: the agent, the IDE, or outside the ADE. Pure, but {@link #probe}, which reads the process table.
 */
final class AdeRunningApps {

    private AdeRunningApps() {}

    /** Where an app came from. */
    enum Source {
        /** The chat's agent started it: its process descends from an agent, or a shell command of the chat matches it. */
        AGENT,
        /** An IDE window's Run console runs it; Editora owns its output and its Stop. */
        IDE,
        /** Neither: a terminal, another tool. */
        OUTSIDE,
        /** The Run pane's Start started it, from one of the project's run configurations (G13). */
        ADE
    }

    /**
     * A program an IDE window's Run console runs in the folder: its process, where it runs, and that window's own Stop
     * and log (the Run tool window). Equal by process and folder, so a scan that finds it again changes no row. One
     * the Run pane's Start started ({@link AdeConfigRuns}) names its configuration ({@code ade}); null for the IDE's.
     * {@code restart} stops it and starts it again, null when it cannot be; {@code started} is when the ADE started it,
     * null for the IDE's and for a run whose sources the Run pane does not watch (a debugged one takes edits by itself).
     */
    record IdeRun(
            long pid,
            @Nullable Path dir,
            Runnable stop,
            Runnable showLog,
            @Nullable String ade,
            @Nullable Restart restart,
            @Nullable Instant started) {

        IdeRun(long pid, @Nullable Path dir, Runnable stop, Runnable showLog) {
            this(pid, dir, stop, showLog, null, null, null);
        }

        @Override
        public boolean equals(@Nullable Object o) {
            return o instanceof IdeRun r && r.pid == pid && Objects.equals(r.dir, dir);
        }

        @Override
        public int hashCode() {
            return Long.hashCode(pid) * 31 + Objects.hashCode(dir);
        }
    }

    /** Stops a run and starts it again; {@code done} hears null once it was started, else why not. FX thread. */
    interface Restart {
        void run(java.util.function.Consumer<@Nullable String> done);
    }

    /** An ancestor of a process: its id and command line. */
    record Parent(long pid, List<String> argv) {}

    /**
     * One row of the section: the app's process, its short name, the program it runs ({@code java}), the ports it
     * listens on, where it came from, the file its output goes to when a shell command of the chat said so, and the
     * IDE run it is, and when the process started, as the scan saw it: a Stop ends that process, never a later one
     * given the same id (null when the system does not say). {@code reloads} says it takes changed sources by itself
     * ({@link AdeReloaders}); {@code changes} are the source files changed since it started ({@link AdeSourceChanges}),
     * null when none did or nothing looked.
     */
    record App(
            long pid,
            String name,
            String program,
            List<Integer> ports,
            Source source,
            @Nullable Path log,
            @Nullable IdeRun ide,
            @Nullable Instant started,
            boolean reloads,
            AdeSourceChanges.@Nullable Changes changes) {

        App {
            ports = List.copyOf(ports);
        }

        App(
                long pid,
                String name,
                String program,
                List<Integer> ports,
                Source source,
                @Nullable Path log,
                @Nullable IdeRun ide) {
            this(pid, name, program, ports, source, log, ide, null, false, null);
        }

        App withPorts(List<Integer> more) {
            TreeSet<Integer> all = new TreeSet<>(ports);
            all.addAll(more);
            return new App(pid, name, program, List.copyOf(all), source, log, ide, started, reloads, changes);
        }

        App withLog(@Nullable Path file) {
            return new App(pid, name, program, ports, source, file, ide, started, reloads, changes);
        }

        App withStarted(@Nullable Instant when) {
            return new App(pid, name, program, ports, source, log, ide, when, reloads, changes);
        }

        App withReloads(boolean does) {
            return does == reloads
                    ? this
                    : new App(pid, name, program, ports, source, log, ide, started, does, changes);
        }

        App withChanges(AdeSourceChanges.@Nullable Changes since) {
            return new App(pid, name, program, ports, source, log, ide, started, reloads, since);
        }
    }

    /** What a scan reads on the FX thread before it goes off it: the folder, the IDE's runs, the chat's commands. */
    record Ask(Path folder, List<IdeRun> ide, List<String> commands) {}

    /**
     * The apps of {@code ask}: the scan of {@code host}, each found process's ancestors and the IDE runs' command
     * lines, merged, then each log kept only when its file is there. Blocking: off the FX thread.
     */
    static List<App> probe(AdePaneHost host, Ask ask) {
        List<ListeningProcess> found = new ArrayList<>();
        for (ListeningProcess p : host.listening().scan(ask.folder())) {
            Path cwd = p.cwd();
            if (cwd == null || !inOtherWorktree(cwd, ask.folder())) {
                found.add(p);
            }
        }
        Set<Long> agents = host.agentPids(ask.folder());
        Set<Long> internal = host.internalPids();
        Map<Long, List<Parent>> parents = new HashMap<>();
        for (ListeningProcess p : found) {
            parents.put(p.pid(), host.parents(p.pid()));
        }
        Map<Long, List<String>> ideArgv = new HashMap<>();
        for (IdeRun run : ask.ide()) {
            ideArgv.put(run.pid(), host.argv(run.pid()));
        }
        List<App> apps = merge(ask.folder(), found, parents, ask.ide(), ideArgv, agents, internal, ask.commands());
        List<App> out = new ArrayList<>(apps.size());
        for (App a : apps) {
            Path log = a.log();
            App kept = log == null || Files.isRegularFile(log) ? a : a.withLog(null);
            IdeRun run = kept.ide();
            out.add(kept.withStarted(
                    run != null && kept.source() == Source.ADE ? run.started() : host.startOf(a.pid())));
        }
        return out;
    }

    /**
     * The section's rows. The IDE's runs come first in the merge, and a listening process that is one of them, or
     * descends from one, adds its ports to that row; any other process is a row of its own, once per process id. The
     * agents and Editora's own helpers ({@code internal}: language servers, debug adapters) are left out, and so is
     * any agent program or Editora helper some other process runs ({@link #notAnApp}). Sorted by
     * first port, the rows without one last.
     */
    static List<App> merge(
            Path folder,
            List<ListeningProcess> found,
            Map<Long, List<Parent>> parents,
            List<IdeRun> ide,
            Map<Long, List<String>> ideArgv,
            Set<Long> agents,
            Set<Long> internal,
            List<String> commands) {
        Map<Long, App> byPid = new LinkedHashMap<>();
        for (IdeRun run : ide) {
            List<String> argv = ideArgv.getOrDefault(run.pid(), List.of());
            String ade = run.ade();
            byPid.putIfAbsent(
                    run.pid(),
                    new App(
                                    run.pid(),
                                    ade != null ? ade : AdeAppLabels.label(argv),
                                    program(argv),
                                    List.of(),
                                    ade != null ? Source.ADE : Source.IDE,
                                    null,
                                    run)
                            .withReloads(AdeReloaders.reloads(argv)));
        }
        for (ListeningProcess p : found) {
            if (internal.contains(p.pid()) || agents.contains(p.pid()) || notAnApp(p.argv())) {
                continue;
            }
            List<Parent> chain = parents.getOrDefault(p.pid(), List.of());
            boolean reloads = reloads(p, chain, agents, internal);
            App owner = byPid.get(p.pid());
            if (owner == null) {
                for (Parent parent : chain) {
                    App above = byPid.get(parent.pid());
                    if (above != null && (above.source() == Source.IDE || above.source() == Source.ADE)) {
                        owner = above;
                        break;
                    }
                }
            }
            if (owner != null) {
                byPid.put(owner.pid(), owner.withPorts(p.ports()).withReloads(owner.reloads() || reloads));
                continue;
            }
            List<List<String>> argvChain = new ArrayList<>();
            argvChain.add(p.argv());
            List<List<String>> above = new ArrayList<>();
            for (Parent parent : chain) {
                argvChain.add(parent.argv());
                above.add(parent.argv());
            }
            AdeAppLabels.Match match = AdeAppLabels.match(commands, argvChain);
            boolean byAgent = match != null || chain.stream().anyMatch(parent -> agents.contains(parent.pid()));
            String log = match == null ? null : match.log();
            byPid.put(
                    p.pid(),
                    new App(
                                    p.pid(),
                                    AdeAppLabels.label(p.argv(), above),
                                    program(p.argv()),
                                    p.ports(),
                                    byAgent ? Source.AGENT : Source.OUTSIDE,
                                    log == null ? null : resolve(folder, log),
                                    null)
                            .withReloads(reloads));
        }
        List<App> out = new ArrayList<>(byPid.values());
        out.sort(Comparator.comparingInt((App a) ->
                        a.ports().isEmpty() ? Integer.MAX_VALUE : a.ports().getFirst())
                .thenComparingLong(App::pid));
        return out;
    }

    /**
     * Whether {@code p} takes changed sources by itself: its command line says so, or that of what started it
     * ({@code nodemon} runs {@code node}), up to the agent or Editora. Pure.
     */
    private static boolean reloads(ListeningProcess p, List<Parent> chain, Set<Long> agents, Set<Long> internal) {
        if (AdeReloaders.reloads(p.argv())) {
            return true;
        }
        for (Parent parent : chain) {
            if (agents.contains(parent.pid()) || internal.contains(parent.pid()) || notAnApp(parent.argv())) {
                return false;
            }
            if (AdeReloaders.reloads(parent.argv())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether {@code argv} is not an app of the folder though it listens there: an agent's command-line program (each
     * Claude Code session listens on a port of its own), or a language server or debug adapter Editora installed,
     * which another Editora window or process runs. Pure.
     */
    static boolean notAnApp(List<String> argv) {
        return agentCli(argv) || editoraHelper(argv);
    }

    /** The agents' command-line programs, by {@link AdeAppLabels#program} name. */
    static final Set<String> AGENT_CLIS = Set.of(
            "claude",
            "claude-agent-acp",
            "claude-code-acp",
            "codex",
            "codex-acp",
            "gemini",
            "opencode",
            "cursor-agent",
            "aider");

    /** The npm packages of agents a runtime ({@code node}) runs, as their script's path names them. */
    static final List<String> AGENT_PACKAGES = List.of(
            "/@anthropic-ai/claude-code/",
            "/@agentclientprotocol/claude-agent-acp/",
            "/@agentclientprotocol/codex-acp/",
            "/@zed-industries/claude-agent-acp/",
            "/@zed-industries/claude-code-acp/",
            "/@openai/codex/",
            "/@google/gemini-cli/",
            "/opencode-ai/");

    private static final Set<String> SCRIPT_RUNTIMES = Set.of("node", "bun", "deno");

    /** Whether {@code argv} runs an agent's command-line program, itself or as a script of {@code node}. Pure. */
    static boolean agentCli(List<String> argv) {
        if (argv.isEmpty()) {
            return false;
        }
        String program = AdeAppLabels.program(argv.getFirst());
        if (AGENT_CLIS.contains(program)) {
            return true;
        }
        if (!SCRIPT_RUNTIMES.contains(program)) {
            return false;
        }
        for (String arg : argv.subList(1, argv.size())) {
            String a = arg.replace('\\', '/');
            if (AGENT_PACKAGES.stream().anyMatch(a::contains)) {
                return true;
            }
        }
        return false;
    }

    /** A path in an Editora configuration folder's language servers or debug adapters. */
    private static final Pattern EDITORA_HELPER =
            Pattern.compile("(^|[/\\\\])\\.editora[^/\\\\]*[/\\\\]plugins[/\\\\](dap|lsp)[/\\\\]");

    /** Whether {@code argv} names a file of a language server or debug adapter Editora installed. Pure. */
    static boolean editoraHelper(List<String> argv) {
        for (String arg : argv) {
            if (EDITORA_HELPER.matcher(arg).find()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether {@code cwd}, inside {@code folder}, is in a Git worktree of its own below it ({@code .claude/worktrees/x},
     * an agent's branch): what runs there is another session's, not this chat's. Blocking: reads {@code .git} files.
     */
    static boolean inOtherWorktree(Path cwd, Path folder) {
        Path d = cwd.normalize();
        Path top = d.startsWith(folder) ? folder : null;
        if (top == null) {
            try {
                Path real = folder.toRealPath();
                top = d.startsWith(real) ? real : null;
            } catch (IOException | RuntimeException e) {
                return false;
            }
        }
        if (top == null) {
            return false;
        }
        for (Path p = d; p != null && !p.equals(top) && p.startsWith(top); p = p.getParent()) {
            if (worktreeRoot(p)) {
                return true;
            }
        }
        return false;
    }

    /** Whether {@code dir} is a linked worktree's top: its {@code .git} is a file pointing into {@code worktrees/}. */
    private static boolean worktreeRoot(Path dir) {
        Path git = dir.resolve(".git");
        if (!Files.isRegularFile(git)) {
            return false;
        }
        try (BufferedReader r = Files.newBufferedReader(git, StandardCharsets.UTF_8)) {
            return worktreeGitFile(r.readLine());
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /** Whether a {@code .git} file's first line points into a repository's {@code worktrees/}, not its modules. Pure. */
    static boolean worktreeGitFile(@Nullable String firstLine) {
        if (firstLine == null || !firstLine.startsWith("gitdir:")) {
            return false;
        }
        return firstLine.replace('\\', '/').contains("/worktrees/");
    }

    /** The program's name ({@code java}), or {@code ?} for a command line not read. */
    static String program(List<String> argv) {
        return argv.isEmpty() ? "?" : AdeAppLabels.program(argv.getFirst());
    }

    /** A log file a shell command named: {@code ~/} is the home folder, a relative one is in {@code folder}. */
    static @Nullable Path resolve(Path folder, String file) {
        try {
            String home = System.getProperty("user.home", "");
            if (file.startsWith("~/") && !home.isEmpty()) {
                return Path.of(home, file.substring(2)).normalize();
            }
            Path p = Path.of(file);
            return (p.isAbsolute() ? p : folder.resolve(p)).normalize();
        } catch (InvalidPathException e) {
            return null;
        }
    }

    /** The ancestors of {@code pid}, nearest first, up to {@link #MAX_PARENTS} and short of process 1. Blocking. */
    static List<Parent> parentsOf(long pid) {
        List<Parent> out = new ArrayList<>();
        Optional<ProcessHandle> next = ProcessHandle.of(pid).flatMap(AdeRunningApps::parent);
        while (next.isPresent() && out.size() < MAX_PARENTS) {
            ProcessHandle h = next.get();
            if (h.pid() <= 1) {
                break;
            }
            out.add(new Parent(h.pid(), argvOf(h)));
            next = parent(h);
        }
        return out;
    }

    /** How far up {@link #parentsOf} looks: past a shell, the agent and its wrapper. */
    static final int MAX_PARENTS = 24;

    private static Optional<ProcessHandle> parent(ProcessHandle h) {
        try {
            return h.parent();
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    /** The command line of {@code pid}, the program first; empty when it is not readable. Blocking. */
    static List<String> argvOf(long pid) {
        return ProcessHandle.of(pid).map(ListeningScan::argvOf).orElse(List.of());
    }

    private static List<String> argvOf(ProcessHandle h) {
        return ListeningScan.argvOf(h);
    }

    /** The ports as the row says them: {@code :8080, :8081}. */
    static String ports(List<Integer> ports) {
        StringBuilder out = new StringBuilder();
        for (Integer port : ports) {
            if (!out.isEmpty()) {
                out.append(", ");
            }
            out.append(':').append(port);
        }
        return out.toString();
    }
}
