package com.editora.agent;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Logger;

import com.editora.process.BusyExecutable;
import com.editora.process.ProcessKind;
import com.editora.process.ProcessLabel;
import com.editora.process.ProcessRegistry;
import com.editora.process.ProcessRunner;
import org.jspecify.annotations.Nullable;

/**
 * An external ACP agent: a child process spoken to over its stdio. Spawned against the augmented PATH so a
 * Finder-launched app finds an npm-installed agent, tracked by {@link ProcessRegistry} so it is reaped if the
 * editor dies, and killed as a whole process tree (an npx wrapper must not orphan the real agent). Its stderr is
 * drained into the log, never parsed.
 */
final class ProcessAcpTransport implements AcpTransport {

    private static final Logger LOG = Logger.getLogger(ProcessAcpTransport.class.getName());
    private static final int STDERR_LOG_CAP = 200;

    private final List<String> command;
    private final Map<String, String> environment;
    /** The ADE session the agent runs for, on its process's label (T6 of docs/ade-ide-tools.md); null: none. */
    private final @Nullable String sessionId;

    ProcessAcpTransport(List<String> command, Map<String, String> environment) {
        this(command, environment, null);
    }

    ProcessAcpTransport(List<String> command, Map<String, String> environment, @Nullable String sessionId) {
        this.command = List.copyOf(command);
        this.environment = Map.copyOf(environment);
        this.sessionId = sessionId;
    }

    @Override
    public String describe() {
        return String.valueOf(command);
    }

    /**
     * The agent process, before it is started: the user's own environment (locale included) plus the
     * augmented PATH, then {@code environment}. The agent is an interactive CLI that reads and writes the
     * user's files and prose — the parse-stable {@code LC_ALL=C} would make it treat their paths as ASCII.
     */
    static ProcessBuilder processBuilder(List<String> command, Path cwd, Map<String, String> environment) {
        ProcessBuilder pb = new ProcessBuilder(ProcessRunner.resolveExecutable(command));
        if (cwd != null) {
            pb.directory(cwd.toFile());
        }
        ProcessRunner.applyUserEnv(pb.environment(), environment);
        return pb;
    }

    @Override
    public Connection open(Path cwd) throws IOException {
        Process started = BusyExecutable.start(processBuilder(command, cwd, environment));
        // reaped on JVM exit / next-run startup if we die without a kill
        ProcessRegistry.track(
                started,
                ProcessLabel.of(ProcessKind.AGENT, ProcessLabel.commandName(command), cwd)
                        .withSession(sessionId));
        drainStderr(started);
        CompletableFuture<Void> ended = new CompletableFuture<>();
        started.onExit().whenComplete((p, error) -> ended.complete(null));
        return new Connection() {
            @Override
            public InputStream input() {
                return started.getInputStream();
            }

            @Override
            public OutputStream output() {
                return started.getOutputStream();
            }

            @Override
            public boolean isAlive() {
                return started.isAlive();
            }

            @Override
            public int exitCode() {
                return started.isAlive() ? -1 : started.exitValue();
            }

            @Override
            public void kill() {
                ProcessRegistry.killTree(started);
            }

            @Override
            public CompletableFuture<Void> ended() {
                return ended;
            }
        };
    }

    private static void drainStderr(Process p) {
        Thread t = new Thread(
                () -> {
                    int logged = 0;
                    try (BufferedReader r =
                            new BufferedReader(new InputStreamReader(p.getErrorStream(), StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = r.readLine()) != null) {
                            if (logged < STDERR_LOG_CAP) {
                                LOG.info("[acp-agent stderr] " + line);
                                if (++logged == STDERR_LOG_CAP) {
                                    LOG.info("[acp-agent stderr] …(further output suppressed)");
                                }
                            }
                            // keep draining past the cap so the pipe never fills and blocks the agent.
                        }
                    } catch (IOException ignored) {
                        // stream closed (agent exited) — nothing more to drain.
                    }
                },
                "acp-agent-stderr");
        t.setDaemon(true);
        t.start();
    }
}
