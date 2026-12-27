package com.editora.ui;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

import com.editora.io.PathKeys;
import com.editora.mcp.McpBridge;
import org.jspecify.annotations.Nullable;

/**
 * A folder's running apps for its agents' {@code apply_changes} (docs/ade-apply-changes.md): the apps the Run pane
 * lists, with the same count of changed files and the same Restart. Called on agent and MCP workers, never on the FX
 * thread: it scans processes and files, and hops to the FX thread for the runs.
 */
final class AdeAppCalls {

    /** How long an app may take to end and be started again. */
    static final long RESTART_SECONDS = 60;

    /** Most characters and lines of output an answer carries. */
    static final int TAIL_CHARS = 4_000;

    static final int TAIL_LINES = 30;

    private final Supplier<AdePaneServices> services;

    /** @param services what knows the runs, asked on the FX thread at each call: the ADE window may open or close */
    AdeAppCalls(Supplier<AdePaneServices> services) {
        this.services = services;
    }

    List<McpBridge.RunningApp> running(Path folder) {
        List<McpBridge.RunningApp> out = new ArrayList<>();
        // A counter of its own: the pane's may rest between two counts, and this answer is about the edit just made.
        for (AdeRunningApps.App a : new AdeSourceChanges().stamp(folder, probe(folder))) {
            AdeRunningApps.IdeRun run = a.ide();
            AdeSourceChanges.Changes changes = a.changes();
            out.add(new McpBridge.RunningApp(
                    a.pid(),
                    a.name(),
                    switch (a.source()) {
                        case ADE -> "started from the Run pane";
                        case IDE -> "run by an IDE window";
                        case AGENT -> "started by an agent";
                        case OUTSIDE -> "started outside Editora";
                    },
                    a.ports(),
                    run != null && run.restart() != null,
                    a.reloads(),
                    changes == null ? 0 : changes.count(),
                    changes == null ? List.of() : changes.latest()));
        }
        return out;
    }

    private List<AdeRunningApps.App> probe(Path folder) {
        AdePaneServices host = WindowMcpBridge.mcpOnFx(services);
        Set<Path> spelled = spellings(folder);
        List<AdeRunningApps.IdeRun> runs = WindowMcpBridge.mcpOnFx(() -> runsIn(host, spelled));
        return AdeRunningApps.probe(host, new AdeRunningApps.Ask(folder, runs, List.of()));
    }

    /**
     * {@code folder} and every other path the runs and windows know the same folder by. An agent's bridge has its real
     * path, while a run has the one its project was opened by, which may lead through a link. Reads the disk.
     */
    private Set<Path> spellings(Path folder) {
        Set<Path> out = new LinkedHashSet<>();
        out.add(folder);
        String same = PathKeys.key(folder);
        for (Path known : WindowMcpBridge.mcpOnFx(() -> services.get().runFolders())) {
            if (PathKeys.key(known).equals(same)) {
                out.add(known);
            }
        }
        return out;
    }

    /** The runs of a folder known by {@code spelled}, each once. FX thread. */
    private static List<AdeRunningApps.IdeRun> runsIn(AdePaneServices host, Set<Path> spelled) {
        Map<Long, AdeRunningApps.IdeRun> byPid = new LinkedHashMap<>();
        for (Path folder : spelled) {
            for (AdeRunningApps.IdeRun run : host.ideRuns(folder)) {
                byPid.putIfAbsent(run.pid(), run);
            }
        }
        return List.copyOf(byPid.values());
    }

    /** What to ask of a run started again: its state, and the end of its output (read on the caller's thread). */
    private record Started(Supplier<AdeRunNotes.State> state, String where, Supplier<String> tail) {}

    McpBridge.RestartedApp restart(Path folder, long pid) {
        CompletableFuture<Started> started = new CompletableFuture<>();
        Set<Path> spelled = spellings(folder);
        WindowMcpBridge.mcpOnFx(() -> {
            AdePaneServices host = services.get();
            AdeRunningApps.IdeRun run = runsIn(host, spelled).stream()
                    .filter(r -> r.pid() == pid)
                    .findFirst()
                    .orElse(null);
            AdeRunningApps.Restart restart = run == null ? null : run.restart();
            if (run == null || restart == null) {
                started.completeExceptionally(new IllegalStateException(
                        run == null ? "it no longer runs." : "Editora cannot start it again."));
                return true;
            }
            MainController window = host.windowRunning(pid);
            String name = run.ade();
            Path ran = run.dir() == null ? folder : run.dir(); // as the run spells it
            restart.run((@Nullable String why) -> {
                if (why != null) {
                    started.completeExceptionally(new IllegalStateException(why));
                } else {
                    Started again = window != null ? inWindow(host, window) : here(host, ran, name);
                    if (again == null) {
                        started.completeExceptionally(new IllegalStateException("it was not found after its start."));
                    } else {
                        started.complete(again);
                    }
                }
            });
            return true;
        });
        Started again;
        try {
            again = started.get(RESTART_SECONDS, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            Throwable why = e.getCause();
            throw new IllegalStateException(why == null ? e.getMessage() : why.getMessage(), e);
        } catch (TimeoutException e) {
            throw new IllegalStateException("it did not end and start again in time, or the user stopped it.", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("the call was stopped.", e);
        }
        return () -> look(folder, again);
    }

    private McpBridge.AppRun look(Path folder, Started run) {
        AdeRunNotes.State now = WindowMcpBridge.mcpOnFx(run.state());
        List<Integer> ports = List.of();
        if (now.phase() == AdeRunNotes.Phase.RUNNING) {
            for (AdeRunningApps.App a : probe(folder)) {
                if (a.pid() == now.pid()) {
                    ports = a.ports();
                }
            }
        }
        return new McpBridge.AppRun(
                now.phase() == AdeRunNotes.Phase.STARTING,
                now.phase() == AdeRunNotes.Phase.ENDED,
                now.pid(),
                now.exit(),
                ports,
                run.where(),
                lastLines(run.tail().get()));
    }

    /** The run {@code window}'s console starts now. FX thread. */
    private static Started inWindow(AdePaneServices host, MainController window) {
        RunCoordinator runs = window.runCoordinator;
        return new Started(
                AdeRunNotes.ofIdeRun(
                        runs::runningProcess,
                        runs::runsInTerminal,
                        runs::isRunning,
                        () -> !host.open(window),
                        System::nanoTime,
                        AdePaneServices.IDE_START_GRACE_NANOS),
                "the Run console of its IDE window",
                () -> WindowMcpBridge.mcpOnFx(() -> runs.consoleTail(TAIL_CHARS)));
    }

    /** The newest run {@code name} the ADE started in {@code folder}; ended or not. FX thread. */
    private static @Nullable Started here(AdePaneServices host, Path folder, @Nullable String name) {
        AdeConfigRuns.Run newest = host.lastStarted(folder, name);
        return newest == null
                ? null
                : new Started(
                        AdeRunNotes.ofProcess(newest.process()),
                        newest.log().toString(),
                        () -> endOf(newest.log(), TAIL_CHARS));
    }

    /** The last {@code bytes} of {@code file}; "" when it cannot be read. Blocking. */
    static String endOf(Path file, int bytes) {
        try (RandomAccessFile in = new RandomAccessFile(file.toFile(), "r")) {
            long from = Math.max(0, in.length() - bytes);
            in.seek(from);
            byte[] read = new byte[(int) (in.length() - from)];
            in.readFully(read);
            return new String(read, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }

    /** The last {@link #TAIL_LINES} lines of {@code text}. Pure. */
    static String lastLines(String text) {
        List<String> lines = text.stripTrailing().lines().toList();
        return String.join("\n", lines.subList(Math.max(0, lines.size() - TAIL_LINES), lines.size()));
    }
}
