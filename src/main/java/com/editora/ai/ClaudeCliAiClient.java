package com.editora.ai;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import com.editora.claudecli.ClaudeCli;
import com.editora.claudecli.ClaudeCodeAgent;
import com.editora.claudecli.ClaudePlanUsage;
import com.editora.claudecli.ClaudeStream;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * One-shot text generation through the Claude Code CLI ({@code claude -p}), signed in as the user, so an AI action
 * bills their Claude plan. Each request is its own process in a private empty folder, with every tool and MCP server
 * off ({@link ClaudeCli#actionCommand}): the CLI only answers, and the coordinator applies the text. Runs on
 * AiService's worker.
 */
final class ClaudeCliAiClient {
    static final Duration REQUEST_TIMEOUT = Duration.ofMinutes(5);

    /** The name of the system prompt file in the request's folder. */
    static final String SYSTEM_FILE = "system-prompt.txt";

    private final Supplier<@Nullable Path> binary;
    private final List<String> extraArgs;
    private final ClaudeCodeAgent.Starter starter;
    private final boolean windows;
    private final ObjectMapper m = new ObjectMapper();

    /**
     * {@code binary} finds {@code claude} (called here, off the FX thread); {@code extraArgs} are the rest of the
     * user's command setting; {@code starter} runs a command in a folder (the real one scrubs the environment).
     */
    ClaudeCliAiClient(
            Supplier<@Nullable Path> binary, List<String> extraArgs, ClaudeCodeAgent.Starter starter, boolean windows) {
        this.binary = binary;
        this.extraArgs = List.copyOf(extraArgs);
        this.starter = starter;
        this.windows = windows;
    }

    /**
     * Streams the answer to {@code prompt}. A null prompt is the health check: it finds the program and asks whether
     * it is signed in ({@code claude auth status}), spending nothing.
     */
    void run(
            String model,
            String system,
            @Nullable String prompt,
            Duration timeout,
            BooleanSupplier cancelled,
            AiClient.Listener listener) {
        Path cwd = null;
        Process p = null;
        try {
            if (cancelled.getAsBoolean()) {
                throw new CancellationException();
            }
            Path exe = binary.get();
            if (exe == null) {
                throw new IOException(tr("ai.claudeCli.notFound"));
            }
            // The supplied text is the whole task; no editor project is the working folder.
            cwd = Files.createTempDirectory("editora-ai-");
            long deadline = System.nanoTime() + timeout.toNanos();
            if (prompt == null) {
                check(exe, cwd, deadline, cancelled, listener);
                return;
            }
            Path systemFile = cwd.resolve(SYSTEM_FILE);
            Files.writeString(systemFile, system, StandardCharsets.UTF_8);
            // relative to the working folder: a temp path can have a space (C:\Users\John Smith\...), which
            // would add quotes to the Windows command line that `cmd /c` mangles
            p = starter.start(ClaudeCli.actionCommand(exe, extraArgs, model, SYSTEM_FILE, windows), cwd);
            Process proc = p;
            StringBuilder stderr = new StringBuilder();
            Thread errors = drain(proc.getErrorStream(), stderr);
            try (Writer in = new OutputStreamWriter(proc.getOutputStream(), StandardCharsets.UTF_8)) {
                in.write(prompt);
            }
            String[] stop = {""};
            ClaudeStream.Result result = read(proc, deadline, cancelled, listener, stop);
            if (result == null) {
                proc.waitFor(1, TimeUnit.SECONDS);
                errors.join(1000);
                String why;
                synchronized (stderr) {
                    why = stderr.toString().strip();
                }
                throw new IOException(
                        ClaudeStream.looksSignedOut(why)
                                ? tr("ai.claudeCli.signedOut")
                                : tr("agent.claudeCli.startFailed", why.isBlank() ? tr("ai.claudeCli.noAnswer") : why));
            }
            if (result.signedOut()) {
                listener.onError(tr("ai.claudeCli.signedOut"));
            } else if (result.isError()) {
                listener.onError(errorText(result));
            } else {
                listener.onDone(stopReason(stop[0]));
            }
        } catch (CancellationException e) {
            listener.onDone("cancelled");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            listener.onDone("cancelled");
        } catch (Exception e) {
            listener.onError(
                    e instanceof IOException && e.getMessage() != null ? e.getMessage() : AiErrors.describe(e));
        } finally {
            if (p != null) {
                stop(p);
            }
            if (cwd != null) {
                deleteWorkingDirectory(cwd);
            }
        }
    }

    /**
     * What a successful turn reports as its stop reason: the model's own when it says the answer is not whole (cut
     * off at the output limit, or declined), so the caller does not apply it as one; else {@link AiStop#END_TURN}.
     * {@code lastStop} is the stop reason of the turn's last API message, empty when the CLI sent none.
     */
    static String stopReason(String lastStop) {
        return switch (AiStop.classify(lastStop)) {
            case TRUNCATED, REFUSED -> lastStop;
            default -> AiStop.END_TURN;
        };
    }

    /**
     * Reads the CLI's stream-json until its {@code result}: the model it uses, then the answer's text as it streams.
     * Null when the output ends without a result (the program failed to start or died). {@code stop[0]} receives
     * the stop reason of the last top-level API message.
     */
    private ClaudeStream.@Nullable Result read(
            Process p, long deadline, BooleanSupplier cancelled, AiClient.Listener listener, String[] stop)
            throws Exception {
        ClaudeStream.Result[] result = new ClaudeStream.Result[1];
        Exception[] failure = new Exception[1];
        Thread reader = new Thread(
                () -> {
                    try (BufferedReader out =
                            new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = out.readLine()) != null) {
                            if (cancelled.getAsBoolean()) {
                                return;
                            }
                            ClaudeStream.Event e = ClaudeStream.parse(m, line);
                            if (e instanceof ClaudeStream.Init init
                                    && !init.model().isBlank()) {
                                listener.onModel(init.model());
                            } else if (e instanceof ClaudeStream.Delta d
                                    && !d.thinking()
                                    && d.parentToolUseId() == null
                                    && !d.text().isEmpty()) {
                                listener.onText(d.text());
                            } else if (e instanceof ClaudeStream.MessageUsage u
                                    && !u.stopReason().isEmpty()) {
                                stop[0] = u.stopReason();
                            } else if (e instanceof ClaudeStream.RateLimit r) {
                                ClaudePlanUsage.global().observe(r); // an action bills the same plan
                            } else if (e instanceof ClaudeStream.Result r) {
                                result[0] = r;
                                return;
                            }
                        }
                    } catch (IOException ex) {
                        failure[0] = ex;
                    }
                },
                "claude-cli-ai-out");
        reader.setDaemon(true);
        reader.start();
        while (reader.isAlive()) {
            if (cancelled.getAsBoolean()) {
                throw new CancellationException();
            }
            long remaining = deadline - System.nanoTime();
            if (remaining <= 0) {
                throw new TimeoutException();
            }
            reader.join(Math.max(1, Math.min(TimeUnit.NANOSECONDS.toMillis(remaining), 100)));
        }
        if (cancelled.getAsBoolean()) {
            throw new CancellationException();
        }
        if (failure[0] != null && result[0] == null) {
            throw failure[0];
        }
        return result[0];
    }

    /** The health check: {@code claude auth status} says signed in (or cannot say, on an older CLI). */
    private void check(Path exe, Path cwd, long deadline, BooleanSupplier cancelled, AiClient.Listener listener)
            throws Exception {
        Process p = starter.start(ClaudeCli.authStatusCommand(exe, windows), cwd);
        try {
            p.getOutputStream().close();
            StringBuilder out = new StringBuilder();
            Thread reader = drain(p.getInputStream(), out);
            Thread errors = drain(p.getErrorStream(), new StringBuilder());
            while (!p.waitFor(100, TimeUnit.MILLISECONDS)) {
                if (cancelled.getAsBoolean()) {
                    throw new CancellationException();
                }
                if (System.nanoTime() >= deadline) {
                    throw new TimeoutException();
                }
            }
            reader.join(1000);
            errors.join(1000);
            String json;
            synchronized (out) {
                json = out.toString();
            }
            if (Boolean.FALSE.equals(signedIn(json))) {
                listener.onError(tr("ai.claudeCli.signedOut"));
            } else {
                listener.onDone("end_turn");
            }
        } finally {
            stop(p);
        }
    }

    /**
     * Ends {@code p} and every program it started, children first: on Windows {@code p} is {@code cmd.exe} running
     * {@code claude.cmd}, and killing it alone leaves the CLI's node process generating on the user's plan after a
     * cancel or a timeout. The reader thread then sees the end of the output. A {@link Process} with no handle
     * (a test's fake) has no descendants to end.
     */
    static void stop(Process p) {
        try {
            p.descendants().forEach(ProcessHandle::destroyForcibly);
        } catch (UnsupportedOperationException e) {
            // not an operating-system process
        }
        p.destroyForcibly();
    }

    /** {@code loggedIn} from {@code claude auth status}'s JSON; null when it is not that JSON. */
    @Nullable
    Boolean signedIn(String json) {
        try {
            JsonNode n = m.readTree(json.strip());
            JsonNode v = n == null ? null : n.get("loggedIn");
            return v != null && v.isBoolean() ? v.asBoolean() : null;
        } catch (IOException e) {
            return null;
        }
    }

    /** What a failed turn says: its result text, else its errors, else its kind. */
    static String errorText(ClaudeStream.Result r) {
        if (!r.text().isBlank()) {
            return r.text().strip();
        }
        if (!r.errors().isEmpty()) {
            return String.join("; ", r.errors());
        }
        return r.subtype().isBlank() ? "error" : r.subtype();
    }

    /** Copies a stream into {@code sink} (guarded by itself) on a daemon thread, keeping its last 8 KB. */
    private static Thread drain(InputStream s, StringBuilder sink) {
        Thread t = new Thread(
                () -> {
                    try (InputStream in = s) {
                        byte[] buf = new byte[4096];
                        int n;
                        while ((n = in.read(buf)) >= 0) {
                            synchronized (sink) {
                                sink.append(new String(buf, 0, n, StandardCharsets.UTF_8));
                                if (sink.length() > 8192) {
                                    sink.delete(0, sink.length() - 8192);
                                }
                            }
                        }
                    } catch (IOException e) {
                        // the process is gone
                    }
                },
                "claude-cli-ai-drain");
        t.setDaemon(true);
        t.start();
        return t;
    }

    /**
     * Removes the request's folder: the system prompt file, then the folder if it is empty (what the CLI may have
     * left there is never deleted recursively). On Windows the folder cannot go while the dying process still has
     * it as its working directory, so a refusal is retried for a moment.
     */
    private static void deleteWorkingDirectory(Path cwd) {
        for (int attempt = 0; attempt < 20; attempt++) {
            try {
                Files.deleteIfExists(cwd.resolve(SYSTEM_FILE));
                Files.deleteIfExists(cwd);
                return;
            } catch (DirectoryNotEmptyException e) {
                return;
            } catch (IOException e) {
                try {
                    Thread.sleep(100);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
    }
}
