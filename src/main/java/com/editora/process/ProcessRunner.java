package com.editora.process;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.application.Platform;

import com.editora.base.Os;
import com.editora.perf.BlockingSites;
import com.editora.perf.Looked;
import org.jspecify.annotations.Nullable;

/**
 * Runs an external command on the {@link ExecTarget} of its working directory, capturing stdout, stderr,
 * and the exit code with a hard timeout. Both streams are drained concurrently so a chatty command can't
 * deadlock on a full pipe buffer.
 *
 * <p>This is the single place Editora shells out (used by {@code git} integration and the Mermaid
 * CLI). It does no threading itself beyond the stderr drainer, so callers must run it off the JavaFX
 * thread (see {@code GitService} / {@code MermaidService}).
 *
 * <p><b>Two child environments.</b> {@link #run} sets {@code LC_ALL=C} so output Editora <em>parses</em> (git,
 * ripgrep, {@code gh}, version probes) reads the same in every locale. That is the wrong environment for a
 * tool whose output is <em>shown</em> or whose job involves the user's own paths: under {@code LC_ALL=C} a
 * JVM decodes file names as ASCII, so {@code java año/H.java} fails and a program prints {@code a?o}. Those
 * go through {@link #runInUserLocale} (or {@link #applyUserEnv} for long-lived children), which inherits the
 * user's locale and only adds the augmented PATH. Feature-specific env vars go through the {@code extraEnv}
 * overloads.
 */
public final class ProcessRunner {

    private static final Logger LOG = Logger.getLogger(ProcessRunner.class.getName());

    /** How long to wait for the output pipes' tail after the child has exited. */
    private static final long DRAIN_GRACE_MS = 500;

    /** Cap on captured stdout/stderr per run — enough for any real tool report, bounded against a runaway. */
    private static final int MAX_CAPTURED_BYTES = 10 * 1024 * 1024;

    /** The {@code err} of a {@link Result} whose command was killed at its timeout. */
    static final String TIMED_OUT = "command timed out";

    /** The {@code err} of a {@link Result} whose command the user cancelled ({@link Cancellation}). */
    public static final String CANCELLED = "command cancelled";

    /** Outcome of one command: process {@code exit} code plus its captured {@code out}/{@code err}. */
    public record Result(int exit, String out, String err, boolean outTruncated, boolean errTruncated) {
        public Result(int exit, String out, String err) {
            this(exit, out, err, false, false);
        }

        public boolean ok() {
            return exit == 0;
        }

        /** The command was killed at its timeout: it said nothing about what it was asked, either way. */
        public boolean timedOut() {
            return exit == -1 && TIMED_OUT.equals(err);
        }

        /** The user stopped the command: not a failure to report, and it said nothing either way. */
        public boolean cancelled() {
            return exit == -1 && CANCELLED.equals(err);
        }

        /** A human-readable error: stderr if present, else stdout, trimmed. */
        public String message() {
            String e = err == null ? "" : err.strip();
            return e.isEmpty() ? (out == null ? "" : out.strip()) : e;
        }
    }

    private ProcessRunner() {}

    /**
     * Runs {@code command} in {@code workingDir} (may be {@code null} for the JVM's cwd), waiting at
     * most {@code timeout}. On timeout the process is destroyed and a non-zero {@link Result} returned.
     */
    public static Result run(@Nullable Path workingDir, Duration timeout, List<String> command) {
        return run(workingDir, timeout, command, Map.of());
    }

    /**
     * As {@link #run(Path, Duration, List)} but with {@code extraEnv} merged into the child process's
     * environment (on top of the inherited environment + {@code LC_ALL=C}).
     */
    public static Result run(
            @Nullable Path workingDir, Duration timeout, List<String> command, Map<String, String> extraEnv) {
        return run(workingDir, timeout, command, extraEnv, (String) null);
    }

    /**
     * As {@link #run(Path, Duration, List, Map)} but, when {@code stdin != null}, writes it (UTF-8) to the
     * child's standard input on a daemon thread and then <b>closes</b> stdin so a filter (e.g. {@code jq}/
     * {@code wc}) sees EOF and terminates.
     */
    public static Result run(
            @Nullable Path workingDir,
            Duration timeout,
            List<String> command,
            Map<String, String> extraEnv,
            @Nullable String stdin) {
        return decoded(runRaw(workingDir, timeout, command, extraEnv, utf8(stdin), false, false));
    }

    /**
     * As {@link #run(Path, Duration, List, Map)} — parse-stable output, no stdin — for a read slow enough to
     * be worth stopping (a history search through file contents). {@code cancel} kills the process tree; the
     * result is then {@link Result#cancelled()}.
     */
    public static Result run(
            @Nullable Path workingDir,
            Duration timeout,
            List<String> command,
            Map<String, String> extraEnv,
            @Nullable Cancellation cancel) {
        return decoded(runRaw(workingDir, timeout, command, extraEnv, null, false, false, null, null, cancel));
    }

    /**
     * As {@link #run(Path, Duration, List, Map, String)} but feeds {@code stdin} to the child as <b>raw
     * bytes</b>, for input whose encoding is not the caller's to choose — a git blob body handed to
     * {@code git hash-object --stdin} must arrive byte-for-byte, not re-encoded as UTF-8.
     */
    public static Result runWithInput(
            Path workingDir, Duration timeout, List<String> command, Map<String, String> extraEnv, byte[] stdin) {
        return decoded(runRaw(workingDir, timeout, command, extraEnv, stdin, false, false));
    }

    /**
     * As {@link #run(Path, Duration, List)} but the child <b>inherits the user's locale</b> (no
     * {@code LC_ALL=C}; still the augmented PATH). For a user's own tool whose output is shown or inserted
     * rather than parsed — an External Tools filter, a before-launch step, an installer, a renderer — and for
     * any JVM tool handed the user's paths (Maven, Gradle, {@code javac}), which cannot even open a file whose
     * name is not ASCII when forced into the C locale.
     */
    public static Result runInUserLocale(@Nullable Path workingDir, Duration timeout, @Nullable List<String> command) {
        return runInUserLocale(workingDir, timeout, command, Map.of(), null);
    }

    /** As {@link #runInUserLocale(Path, Duration, List)}, with {@code extraEnv} merged on top. */
    public static Result runInUserLocale(
            @Nullable Path workingDir, Duration timeout, List<String> command, Map<String, String> extraEnv) {
        return runInUserLocale(workingDir, timeout, command, extraEnv, null);
    }

    /**
     * As {@link #runInUserLocale(Path, Duration, List, Map)}, feeding {@code stdin} like
     * {@link #run(Path, Duration, List, Map, String)}. Used by the External Tools feature.
     */
    public static Result runInUserLocale(
            @Nullable Path workingDir,
            Duration timeout,
            @Nullable List<String> command,
            Map<String, String> extraEnv,
            @Nullable String stdin) {
        return decodedInUserLocale(runRaw(workingDir, timeout, command, extraEnv, utf8(stdin), true, false));
    }

    /**
     * {@link #runWithInput} in the user's locale: raw {@code stdin} bytes for a user-initiated command (git
     * applying a patch or hashing a blob through the user's clean filters).
     */
    public static Result runWithInputInUserLocale(
            @Nullable Path workingDir,
            Duration timeout,
            List<String> command,
            Map<String, String> extraEnv,
            byte[] stdin) {
        return decoded(runRaw(workingDir, timeout, command, extraEnv, stdin, true, false));
    }

    /** Receives a live command's output; called on the stream reader threads, so it must be thread-safe. */
    @FunctionalInterface
    public interface LiveOutput {
        /**
         * One line of stdout or stderr. A {@code transientLine} is progress the child overwrites: the next
         * line delivered replaces it.
         */
        void line(String text, boolean transientLine);
    }

    /**
     * The handle that stops one live command. {@link #cancel} may come from any thread, before the child has
     * even started (it is then killed as it starts) or after it has exited (nothing happens).
     */
    public static final class Cancellation {
        private @Nullable Process process;
        private boolean cancelled;

        /** Kills the command's process tree — SIGTERM first, so git removes its lock files and half a clone. */
        public synchronized void cancel() {
            cancelled = true;
            if (process != null && process.isAlive()) {
                ProcessRegistry.killTree(process);
            }
        }

        public synchronized boolean cancelled() {
            return cancelled;
        }

        private synchronized void attach(Process started) {
            process = started;
            if (cancelled) {
                ProcessRegistry.killTree(started);
            }
        }
    }

    /**
     * As {@link #runInUserLocale(Path, Duration, List, Map)}, also handing each output line to {@code live}
     * as it is written. For a user command that runs long enough to need watching ({@code git clone}). The
     * {@link Result} still carries the whole output, with overwritten progress collapsed out of stderr.
     * {@code cancel} (may be null) stops it; the result is then {@link Result#cancelled()}.
     */
    public static Result runLiveInUserLocale(
            @Nullable Path workingDir,
            Duration timeout,
            List<String> command,
            Map<String, String> extraEnv,
            @Nullable LiveOutput live,
            Cancellation cancel) {
        Result r = decodedInUserLocale(
                runRaw(workingDir, timeout, command, extraEnv, null, true, false, null, live, cancel));
        return new Result(r.exit(), r.out(), LiveLines.collapsed(r.err()), r.outTruncated(), r.errTruncated());
    }

    private static byte @Nullable [] utf8(@Nullable String stdin) {
        return stdin == null ? null : stdin.getBytes(StandardCharsets.UTF_8);
    }

    /**
     * As {@link #run(Path, Duration, List, Map)}, for a child that processes <b>untrusted document content</b>
     * — the preview render CLIs (PlantUML, Graphviz, mmdc, Typst). Secret-looking variables
     * ({@link SecretEnv}) are removed from the inherited environment first, so a diagram that can read its
     * environment ({@code %getenv} in PlantUML) or a tool that phones home finds no API keys or tokens there.
     * {@code extraEnv} is applied afterwards and is never scrubbed. The child inherits the user's locale, like
     * {@link #runInUserLocale}: these tools are handed the user's paths and their messages are shown, not parsed.
     */
    public static Result runScrubbed(
            Path workingDir, Duration timeout, List<String> command, Map<String, String> extraEnv) {
        return decoded(runRaw(workingDir, timeout, command, extraEnv, null, true, true));
    }

    /**
     * As {@link #decoded} for a child that ran in the user's locale and so may have written its native
     * encoding rather than UTF-8 ({@link ChildText}) — {@code date +%B} under {@code de_DE} is Latin-1.
     */
    private static Result decodedInUserLocale(BytesResult raw) {
        return new Result(raw.exit(), ChildText.decode(raw.out()), raw.err(), raw.outTruncated(), raw.errTruncated());
    }

    private static Result decoded(BytesResult raw) {
        return new Result(
                raw.exit(),
                new String(raw.out(), StandardCharsets.UTF_8),
                raw.err(),
                raw.outTruncated(),
                raw.errTruncated());
    }

    /** Raw stdout bytes of a command — for output whose encoding is <em>not</em> UTF-8, e.g. a git blob of a
     *  Latin-1/UTF-16 file (decoding it as UTF-8 mojibakes every non-ASCII byte). {@code err} stays a String. */
    public record BytesResult(int exit, byte[] out, String err, boolean outTruncated, boolean errTruncated) {
        public BytesResult(int exit, byte[] out, String err) {
            this(exit, out, err, false, false);
        }

        public boolean ok() {
            return exit == 0;
        }
    }

    /**
     * Runs {@code command}, handing each line of its stdout (UTF-8, without the line break) to
     * {@code stopAfter} as it arrives instead of collecting it; the returned {@link Result#out()} is empty.
     * When the predicate answers {@code true} the process tree is killed there and then — for a caller that
     * takes the first N results and has no use for the hours of output after them. Lines are delivered on a
     * reader thread, in order, never concurrently. More than the capture limit of output also ends the run,
     * flagged {@link Result#outTruncated()}.
     */
    public static Result runLines(
            @Nullable Path workingDir, Duration timeout, List<String> command, Predicate<String> stopAfter) {
        return decoded(runRaw(workingDir, timeout, command, Map.of(), null, false, false, stopAfter));
    }

    /** {@link #runLines(Path, Duration, List, java.util.function.Predicate)} with {@code extraEnv} in effect. */
    public static Result runLines(
            @Nullable Path workingDir,
            Duration timeout,
            List<String> command,
            Map<String, String> extraEnv,
            Predicate<String> stopAfter) {
        return decoded(runRaw(workingDir, timeout, command, extraEnv, null, false, false, stopAfter));
    }

    /**
     * Bytes in, bytes out: feeds {@code stdin} (may be null) to the child and returns its raw stdout — for a
     * filter whose output is not text, or is text that must not pass through a String on its way (GnuPG's
     * plaintext and ciphertext). {@code userLocale} keeps the user's locale, so a dialog the child opens (a
     * passphrase prompt) speaks the user's language. {@code cancel} (may be null) kills the process tree.
     * {@link #timedOut(BytesResult)} and {@link #cancelled(BytesResult)} tell a run that did not finish.
     */
    public static BytesResult runBytesWithInput(
            @Nullable Path workingDir,
            Duration timeout,
            List<String> command,
            Map<String, String> extraEnv,
            byte @Nullable [] stdin,
            boolean userLocale,
            @Nullable Cancellation cancel) {
        return runRaw(workingDir, timeout, command, extraEnv, stdin, userLocale, false, null, null, cancel);
    }

    /** Whether {@code result} is a run that was killed at its timeout. */
    public static boolean timedOut(BytesResult result) {
        return result.exit() == -1 && TIMED_OUT.equals(result.err());
    }

    /** Whether {@code result} is a run the user cancelled. */
    public static boolean cancelled(BytesResult result) {
        return result.exit() == -1 && CANCELLED.equals(result.err());
    }

    /** Runs {@code command} and returns its raw stdout bytes (undecoded). No stdin. */
    public static BytesResult runBytes(
            Path workingDir, Duration timeout, List<String> command, Map<String, String> extraEnv) {
        return runRaw(workingDir, timeout, command, extraEnv, null, false, false);
    }

    private static BytesResult runRaw(
            @Nullable Path workingDir,
            Duration timeout,
            @Nullable List<String> command,
            Map<String, String> extraEnv,
            byte @Nullable [] stdin,
            boolean userLocale,
            boolean scrubSecrets) {
        return runRaw(workingDir, timeout, command, extraEnv, stdin, userLocale, scrubSecrets, null);
    }

    private static BytesResult runRaw(
            @Nullable Path workingDir,
            Duration timeout,
            @Nullable List<String> command,
            Map<String, String> extraEnv,
            byte @Nullable [] stdin,
            boolean userLocale,
            boolean scrubSecrets,
            java.util.function.@Nullable Predicate<String> stopAfterLine) {
        return runRaw(
                workingDir, timeout, command, extraEnv, stdin, userLocale, scrubSecrets, stopAfterLine, null, null);
    }

    private static BytesResult runRaw(
            @Nullable Path workingDir,
            Duration timeout,
            @Nullable List<String> command,
            Map<String, String> extraEnv,
            byte @Nullable [] stdin,
            boolean userLocale,
            boolean scrubSecrets,
            java.util.function.@Nullable Predicate<String> stopAfterLine,
            @Nullable LiveOutput live,
            @Nullable Cancellation cancel) {
        return runRaw(
                workingDir,
                timeout,
                command,
                extraEnv,
                stdin,
                userLocale,
                scrubSecrets,
                stopAfterLine,
                live,
                cancel,
                null);
    }

    /**
     * Runs {@code command} with its standard output written to {@code sink} as it comes, whatever its size and
     * whether or not it is text (a download: {@code glab api} printing a job's artifacts archive). None of it is
     * kept: the result's {@link Result#out()} is empty and its {@link Result#err()} is the child's stderr, or why the
     * sink could not be written (the child is then killed). The child runs where {@code workingDir} is, as
     * {@link #run}'s do; {@code cancel} (may be null) kills it. The caller owns {@code sink} and closes it.
     */
    public static Result runToStream(
            @Nullable Path workingDir,
            Duration timeout,
            List<String> command,
            Map<String, String> extraEnv,
            OutputStream sink,
            @Nullable Cancellation cancel) {
        return decoded(runRaw(workingDir, timeout, command, extraEnv, null, false, false, null, null, cancel, sink));
    }

    private static BytesResult runRaw(
            @Nullable Path workingDir,
            Duration timeout,
            @Nullable List<String> command,
            Map<String, String> extraEnv,
            byte @Nullable [] stdin,
            boolean userLocale,
            boolean scrubSecrets,
            java.util.function.@Nullable Predicate<String> stopAfterLine,
            @Nullable LiveOutput live,
            @Nullable Cancellation cancel,
            @Nullable OutputStream outSink) {
        // The directory decides where the command runs: here, or on the host a remote folder lives on. No
        // directory means here, so a version probe never leaves this machine.
        ExecSpec spec = ExecSpec.of(
                        command, workingDir, extraEnv, userLocale ? ExecSpec.Locale.USER : ExecSpec.Locale.PARSE_STABLE)
                .withScrubbedSecrets(scrubSecrets);
        Process process;
        try {
            process = ExecTargets.forPath(workingDir).start(spec);
        } catch (IOException e) {
            return new BytesResult(-1, new byte[0], e.getMessage() == null ? "failed to start" : e.getMessage());
        }
        if (cancel != null) {
            cancel.attach(process);
        }
        // Feed stdin (if any) on a daemon thread, closing it so the child sees EOF; broken-pipe is ignored
        // (the child may exit before reading everything). A large buffer can't stall the caller this way.
        if (stdin != null) {
            Thread stdinWriter = new Thread(
                    () -> {
                        try (OutputStream os = process.getOutputStream()) {
                            os.write(stdin);
                        } catch (IOException ignored) {
                            // child closed stdin early / exited — nothing to do
                        }
                    },
                    "proc-stdin");
            stdinWriter.setDaemon(true);
            stdinWriter.start();
        } else {
            // No stdin to feed: close the child's immediately so anything that reads it sees EOF instead of
            // waiting for input that can never come. Leaving it open wedged the caller forever — a child
            // blocked on stdin never exits, so it never closes stdout, so the drain below never ended (and
            // the timeout, which only runs after the drain, never got a chance to fire).
            try {
                process.getOutputStream().close();
            } catch (IOException ignored) {
                // already gone
            }
        }
        // Drain both pipes on side threads: neither can fill and stall the child, and — crucially — the
        // caller stays free to enforce the timeout. Draining stdout HERE, inline, made the timeout
        // unreachable: a child that outlives it (or never exits at all) blocked this thread indefinitely,
        // and `waitFor(timeout)` was only reached once the child had already finished.
        ByteArrayOutputStream errBuf = new ByteArrayOutputStream();
        AtomicBoolean errTruncated = new AtomicBoolean();
        Thread errReader = new Thread(() -> drain(process.getErrorStream(), errBuf, errTruncated, live), "proc-stderr");
        errReader.setDaemon(true);
        errReader.start();
        ByteArrayOutputStream outBuf = new ByteArrayOutputStream();
        AtomicBoolean outTruncated = new AtomicBoolean();
        AtomicReference<@Nullable String> sinkFailed = new AtomicReference<>();
        Thread outReader = new Thread(
                outSink != null
                        ? () -> drainTo(process, outSink, sinkFailed)
                        : stopAfterLine == null
                                ? () -> drain(process.getInputStream(), outBuf, outTruncated, live)
                                : () -> drainLines(process, stopAfterLine, outTruncated),
                "proc-stdout");
        outReader.setDaemon(true);
        outReader.start();

        try {
            BlockingSites.enter("process wait");
            if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                ProcessRegistry.killTree(process); // children first — a wrapper script's real work is a child
                return new BytesResult(-1, outBuf.toByteArray(), TIMED_OUT, outTruncated.get(), errTruncated.get());
            }
            // The child is gone; give the readers a moment to finish the pipe's tail. A bounded join (rather
            // than an open-ended read) so a grandchild holding the pipe open can't hang us.
            outReader.join(DRAIN_GRACE_MS);
            errReader.join(DRAIN_GRACE_MS);
            if (outReader.isAlive()) {
                outTruncated.set(true);
            }
            if (errReader.isAlive()) {
                errTruncated.set(true);
            }
            if (cancel != null && cancel.cancelled()) {
                return new BytesResult(-1, outBuf.toByteArray(), CANCELLED, outTruncated.get(), errTruncated.get());
            }
            String unwritten = sinkFailed.get();
            if (unwritten != null) {
                return new BytesResult(-1, new byte[0], unwritten, false, errTruncated.get());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            ProcessRegistry.killTree(process);
            return new BytesResult(-1, new byte[0], "interrupted");
        }
        return new BytesResult(
                process.exitValue(),
                outBuf.toByteArray(),
                userLocale ? ChildText.decode(errBuf.toByteArray()) : text(errBuf),
                outTruncated.get(),
                errTruncated.get());
    }

    /**
     * Applies the <b>parse-stable</b> child environment to {@code pb}: {@code LC_ALL=C} plus the
     * {@link #augmentedPath() augmented PATH}. Only for a process whose output Editora parses (a probe). A
     * long-lived or user-facing child — a language server, a debug adapter, a run, a build, a terminal, a
     * browser — must use {@link #applyUserEnv(ProcessBuilder)} instead: see the class comment.
     */
    public static void applyStandardEnv(ProcessBuilder pb) {
        applyStandardEnv(pb.environment());
    }

    /** {@link #applyStandardEnv(ProcessBuilder)} on a bare environment map (the form the unit tests drive). */
    static void applyStandardEnv(Map<String, String> env) {
        applyUserEnv(env);
        env.put("LC_ALL", "C");
    }

    /**
     * Applies the <b>user-facing</b> child environment to {@code pb}: only the {@link #augmentedPath()
     * augmented PATH} (so a GUI-launched app, whose inherited PATH omits Homebrew/Node/user-local dirs, can
     * still find tools). The locale is left exactly as the user has it, so the child reads and prints
     * non-ASCII paths and text the way it does in their terminal.
     */
    public static void applyUserEnv(ProcessBuilder pb) {
        applyUserEnv(pb.environment());
    }

    /** {@link #applyUserEnv(ProcessBuilder)} on a bare environment map. */
    public static void applyUserEnv(Map<String, String> env) {
        env.put(pathKey(env), augmentedPath());
        TELEMETRY_OPT_OUTS.forEach(env::putIfAbsent);
    }

    /**
     * The opt-outs of the tools Editora drives whose usage telemetry is on unless told otherwise: the .NET SDK
     * (csharp-ls, debugging and tests through {@code dotnet}) and PowerShell (PowerShell Editor Services, Run). Editora
     * sends no telemetry, and the tools it starts for you should not either; set the variable yourself to keep a
     * tool's own (a value already set is left alone). HN dry run, 2026-11-27.
     */
    static final Map<String, String> TELEMETRY_OPT_OUTS =
            Map.of("DOTNET_CLI_TELEMETRY_OPTOUT", "1", "POWERSHELL_TELEMETRY_OPTOUT", "1");

    /**
     * {@link #applyUserEnv(Map)} followed by a launcher's own {@code overrides} (a run configuration's
     * variables, a selected JDK), which therefore win — including over PATH. Returns {@code env}.
     */
    public static Map<String, String> applyUserEnv(Map<String, String> env, Map<String, String> overrides) {
        return childEnvironment(env, true, overrides);
    }

    /**
     * Turns the inherited environment {@code env} into the one a child is started with, in place, and returns
     * it: the augmented PATH, {@code LC_ALL=C} unless {@code userLocale}, then {@code overrides}. An override
     * whose value is {@code null} <em>removes</em> that variable from the inherited environment.
     */
    static Map<String, String> childEnvironment(
            Map<String, String> env, boolean userLocale, Map<String, String> overrides) {
        if (userLocale) {
            applyUserEnv(env);
        } else {
            applyStandardEnv(env);
        }
        if (overrides != null) {
            // A null value removes the variable: git's children must not inherit GIT_DIR and its relatives.
            overrides.forEach((key, value) -> {
                if (value == null) {
                    env.remove(key);
                } else {
                    env.put(key, value);
                }
            });
        }
        return env;
    }

    /** Common bin dirs a GUI-launched app's PATH usually lacks (Homebrew, Node installers, user-local). */
    private static final List<String> EXTRA_PATH_DIRS = List.of(
            "/opt/homebrew/bin",
            "/opt/homebrew/sbin", // Apple Silicon Homebrew
            "/usr/local/bin",
            "/usr/local/sbin", // Intel Homebrew / general
            "/opt/local/bin", // MacPorts
            System.getProperty("user.home") + "/.local/bin",
            System.getProperty("user.home") + "/bin",
            System.getProperty("user.home") + "/.volta/bin",
            System.getProperty("user.home") + "/.npm-global/bin",
            System.getProperty("user.home") + "/go/bin", // Go (gopls and other `go install` bins)
            System.getProperty("user.home") + "/.cargo/bin", // Rust (rust-analyzer, cargo-installed bins)
            System.getProperty("user.home") + "/.dotnet/tools", // .NET global tools (csharp-ls, etc.)
            System.getProperty("user.home") + "/.dotnet", // the SDK where Microsoft's dotnet-install script puts it
            // Editora-managed language servers dropped by scripts/install-*.sh (e.g. jdtls -> bin/jdtls).
            System.getProperty("user.home") + "/.editora/plugins/lsp/java/bin",
            System.getProperty("user.home") + "/.editora-dev/plugins/lsp/java/bin");

    private static volatile @Nullable String cachedPath;

    /**
     * A test's PATH ({@link #useAugmentedPathForTest}), answered before the cache. Kept apart from {@link #cachedPath}
     * so a build already under way when a test sets it (a warm-up a previous test started) cannot overwrite it.
     */
    private static volatile @Nullable String pathForTest;

    /**
     * The user's <em>login-shell</em> PATH (so a GUI-launched {@code .app} picks up version-manager dirs
     * like sdkman/nvm/fnm/asdf/volta and Homebrew that the profile sets — see {@link #loginShellPath()}),
     * then the inherited PATH, then any {@link #EXTRA_PATH_DIRS} that exist — de-duplicated, in that
     * priority order. Cached after the first call. Best warmed off the FX thread (see the warm-up in
     * {@code LspManager}) since the login-shell probe spawns a short-lived process.
     *
     * <p>The login-shell PATH is added <em>first</em>, on purpose: when a tool exists in both a
     * version-manager dir and a stock system dir (e.g. sdkman's {@code java/current/bin/java} is JDK 25
     * while {@code /usr/bin/java} is JDK 21), the user's shell resolves it to the version-manager copy, and
     * the app must match — otherwise the stripped inherited PATH a menu/desktop launcher hands the app
     * (which has {@code /usr/bin} but not the version-manager dir) would shadow it with the older system
     * copy, and a compact-source run would report the wrong Java version.
     */
    public static String augmentedPath() {
        String forTest = pathForTest;
        if (forTest != null) {
            return forTest;
        }
        String cached = cachedPath;
        if (cached != null) {
            return cached;
        }
        boolean[] noWait = NO_LOGIN_SHELL_WAIT.get();
        if (onFxThread() || noWait != null) {
            // Cold on the FX thread (PERF-01, Pauta 6.2.0): the login shell may take seconds. Answer with what is
            // known without it, start the warm-up, and let the next caller have the full PATH. The same inside
            // withoutLoginShellWait, which also hears that the answer was the provisional one.
            warmAugmentedPathAsync();
            if (noWait != null) {
                noWait[0] = true;
            }
            return provisionalPath();
        }
        BlockingSites.enter("ProcessRunner.augmentedPath");
        LinkedHashSet<String> dirs = new LinkedHashSet<>();
        // An environment Editora was started from (`source .venv/bin/activate && editora`) leads: the login
        // shell rebuilds PATH from the profile and loses the activation, and putting that first sent every
        // python3 lookup (Pyright's, Run's) to the system Python.
        dirs.addAll(activatedEnvironmentBins(System.getenv(), Os.isWindows()));
        addPathEntries(dirs, loginShellPath());
        addPathEntries(dirs, System.getenv("PATH"));
        for (String d : EXTRA_PATH_DIRS) {
            if (!dirs.contains(d) && Files.isDirectory(Path.of(d))) {
                dirs.add(d);
            }
        }
        String built = String.join(File.pathSeparator, dirs);
        cachedPath = built;
        runWhenPathReady();
        return built;
    }

    /** Set while {@link #withoutLoginShellWait} runs on this thread: whether the provisional PATH was answered. */
    private static final ThreadLocal<boolean @Nullable []> NO_LOGIN_SHELL_WAIT = new ThreadLocal<>();

    /**
     * Runs {@code work} on this thread with {@link #augmentedPath()} never waiting for the login shell: while the
     * PATH is not built, it answers {@link #provisionalPath()} (and starts the build), as it does on the FX thread.
     * True when it did, so the caller knows an answer it kept may change once {@link #whenAugmentedPathReady} runs.
     *
     * <p>For the launch's warm-up, which the first window waits for: an interactive login shell takes from tens of
     * milliseconds to seconds, depending on the user's profile (sdkman, nvm, conda...), and the window must not wait
     * for that to look up a server it may never start.
     */
    public static boolean withoutLoginShellWait(Runnable work) {
        boolean[] before = NO_LOGIN_SHELL_WAIT.get();
        boolean[] provisional = {false};
        NO_LOGIN_SHELL_WAIT.set(provisional);
        try {
            work.run();
        } finally {
            if (before == null) {
                NO_LOGIN_SHELL_WAIT.remove();
            } else {
                NO_LOGIN_SHELL_WAIT.set(before);
                before[0] |= provisional[0];
            }
        }
        return provisional[0];
    }

    /** What waits for the built PATH ({@link #whenAugmentedPathReady}); guarded by itself. */
    private static final List<Runnable> WHEN_PATH_READY = new ArrayList<>();

    /**
     * Runs {@code then} once {@link #augmentedPath()} is built: now, on this thread, when it already is; else on the
     * thread that builds it (never the FX thread), which this starts. One-shot. What it throws is logged and ignored.
     */
    public static void whenAugmentedPathReady(Runnable then) {
        synchronized (WHEN_PATH_READY) {
            if (!augmentedPathReady()) {
                WHEN_PATH_READY.add(then);
                warmAugmentedPathAsync();
                return;
            }
        }
        runQuietly(then);
    }

    /** Runs what was waiting for the PATH: called once {@link #cachedPath} is set. */
    private static void runWhenPathReady() {
        List<Runnable> waiting;
        synchronized (WHEN_PATH_READY) {
            if (WHEN_PATH_READY.isEmpty()) {
                return;
            }
            waiting = List.copyOf(WHEN_PATH_READY);
            WHEN_PATH_READY.clear();
        }
        waiting.forEach(ProcessRunner::runQuietly);
    }

    private static void runQuietly(Runnable work) {
        try {
            work.run();
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Work waiting for the PATH failed", e);
        }
    }

    /**
     * The augmented PATH without the login shell and without looking at the disk: the activated environment, the
     * inherited PATH, then every {@link #EXTRA_PATH_DIRS} folder (one that does not exist finds nothing). What an
     * FX caller gets while the real one is still being built.
     */
    static String provisionalPath() {
        LinkedHashSet<String> dirs = new LinkedHashSet<>(activatedEnvironmentBins(System.getenv(), Os.isWindows()));
        addPathEntries(dirs, System.getenv("PATH"));
        dirs.addAll(EXTRA_PATH_DIRS);
        return String.join(File.pathSeparator, dirs);
    }

    /** Set ({@code "true"}) by a command that runs without a window ({@code editora http}): no JavaFX is touched. */
    public static final String HEADLESS_PROPERTY = "editora.noFx";

    /** Whether this is the JavaFX application thread; false where the toolkit is not loaded (the CLI, tests). */
    private static boolean onFxThread() {
        if (Boolean.getBoolean(HEADLESS_PROPERTY)) {
            return false; // asking JavaFX would load its toolkit and native library, for nothing
        }
        try {
            return Platform.isFxApplicationThread();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /**
     * TEST SEAM — makes {@link #augmentedPath()} answer {@code path} without asking the login shell, whatever a
     * build under way caches meanwhile; null ends that, and the built PATH (cached or built next) is answered again.
     */
    public static void useAugmentedPathForTest(@Nullable String path) {
        pathForTest = path;
    }

    /** TEST SEAM — forgets the built PATH, so the next {@link #augmentedPath()} builds it again. */
    public static void forgetAugmentedPathForTest() {
        cachedPath = null;
        PATH_WARM_STARTED.set(false);
    }

    /**
     * The executable folders of an activated Python environment in {@code env}: {@code $VIRTUAL_ENV} then
     * {@code $CONDA_PREFIX} ({@code bin}, or on Windows {@code Scripts} plus a conda root's own folder). Pure.
     */
    static List<String> activatedEnvironmentBins(Map<String, String> env, boolean windows) {
        List<String> out = new ArrayList<>();
        for (String var : List.of("VIRTUAL_ENV", "CONDA_PREFIX")) {
            String dir = env == null ? null : env.get(var);
            if (dir == null || dir.isBlank()) {
                continue;
            }
            String root = dir.strip();
            String sep = windows ? "\\" : "/";
            if (windows) {
                out.add(root + sep + "Scripts");
                if ("CONDA_PREFIX".equals(var)) {
                    out.add(root);
                }
            } else {
                out.add(root + sep + "bin");
            }
        }
        return List.copyOf(out);
    }

    private static final AtomicBoolean PATH_WARM_STARTED = new AtomicBoolean();

    /** Whether {@link #augmentedPath()} is known, so a lookup on it does not wait for the login shell (FX-safe). */
    public static boolean augmentedPathReady() {
        return pathForTest != null || cachedPath != null;
    }

    /**
     * Resolves and caches the {@link #augmentedPath() augmented PATH} on a virtual thread, once per process,
     * so the first caller on the FX thread (an LSP session start, Run, Build, Debug) does not wait for the
     * login shell. Idempotent and cheap to over-call; nothing is spawned when the PATH is already cached.
     */
    public static void warmAugmentedPathAsync() {
        if (cachedPath != null || !PATH_WARM_STARTED.compareAndSet(false, true)) {
            return;
        }
        Thread.ofVirtual().name("path-warmup").start(ProcessRunner::augmentedPath);
    }

    /** Splits a {@code PATH}-style string and adds each non-blank entry to {@code dirs} (set ⇒ de-dups). */
    private static void addPathEntries(LinkedHashSet<String> dirs, @Nullable String path) {
        if (path == null || path.isBlank()) {
            return;
        }
        for (String d : path.split(File.pathSeparator)) {
            if (!d.isBlank()) {
                dirs.add(d);
            }
        }
    }

    private static volatile boolean loginPathResolved;
    private static volatile @Nullable String loginShellPath;

    /**
     * The {@code PATH} reported by the user's login shell, or {@code null} (Windows, no usable shell, or
     * the probe failed/timed out). A Finder-launched {@code .app} inherits a stripped PATH that omits
     * everything the user's shell profile adds — most importantly Node version managers (nvm/fnm/asdf)
     * whose bin dir is version-specific and so can't be hardcoded in {@link #EXTRA_PATH_DIRS}. Running an
     * interactive login shell once and reading its {@code $PATH} recovers all of them at a stroke (the
     * approach VS Code's {@code resolveShellEnv} uses). Resolved once and cached.
     */
    private static @Nullable String loginShellPath() {
        if (loginPathResolved) {
            return loginShellPath;
        }
        synchronized (ProcessRunner.class) {
            if (loginPathResolved) {
                return loginShellPath;
            }
            loginShellPath = queryLoginShellPath();
            loginPathResolved = true;
            return loginShellPath;
        }
    }

    private static final String PATH_MARK_BEGIN = "__EDITORA_PATH_BEGIN__";
    private static final String PATH_MARK_END = "__EDITORA_PATH_END__";

    private static @Nullable String queryLoginShellPath() {
        if (Os.isWindows()) {
            return null; // Windows has no POSIX login-shell PATH convention
        }
        String shell = System.getenv("SHELL");
        if (shell == null || shell.isBlank()) {
            shell = "/bin/zsh";
        }
        if (!Files.isExecutable(Path.of(shell))) {
            return null;
        }
        // Interactive (-i) + login (-l) so the profile files that init version managers run; markers
        // fence the PATH off from any banner/prompt an interactive rc may print. printf is a shell
        // builtin, so it works even if PATH is empty. stderr is discarded and stdin is /dev/null so a
        // chatty or input-waiting rc can't block or hang us.
        List<String> cmd = List.of(
                shell, "-l", "-i", "-c", "printf '%s%s%s' '" + PATH_MARK_BEGIN + "' \"$PATH\" '" + PATH_MARK_END + "'");
        Process p = null;
        try {
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.redirectInput(ProcessBuilder.Redirect.from(new File("/dev/null")));
            pb.redirectError(ProcessBuilder.Redirect.DISCARD);
            p = BusyExecutable.start(pb);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            Process proc = p;
            Thread reader = new Thread(
                    () -> {
                        try (InputStream in = proc.getInputStream()) {
                            in.transferTo(out);
                        } catch (IOException ignored) {
                            // process killed / pipe closed — partial output is handled by the marker parse
                        }
                    },
                    "login-shell-path-reader");
            reader.setDaemon(true);
            reader.start();
            if (!p.waitFor(5, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return null;
            }
            reader.join(500);
            return extractMarked(out.toString(StandardCharsets.UTF_8), PATH_MARK_BEGIN, PATH_MARK_END);
        } catch (IOException e) {
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } finally {
            if (p != null && p.isAlive()) {
                p.destroyForcibly();
            }
        }
    }

    /** Returns the substring of {@code s} strictly between {@code begin} and {@code end}, or {@code null}
     *  if either marker is missing or the span is empty/blank. Pure — unit-tested. */
    static @Nullable String extractMarked(String s, String begin, String end) {
        if (s == null) {
            return null;
        }
        int i = s.indexOf(begin);
        if (i < 0) {
            return null;
        }
        int from = i + begin.length();
        int j = s.indexOf(end, from);
        if (j < 0) {
            return null;
        }
        String inner = s.substring(from, j);
        return inner.isBlank() ? null : inner;
    }

    /**
     * The absolute path of {@code name} on Editora's augmented PATH (login shell PATH, inherited PATH, the
     * usual install folders), or empty.
     */
    public static Optional<String> onAugmentedPath(String name) {
        List<String> resolved = resolveExecutable(List.of(name));
        String exe = resolved.isEmpty() ? name : resolved.get(0);
        return exe.equals(name) ? Optional.empty() : Optional.of(exe);
    }

    /** Rewrites a bare command name (e.g. {@code mmdc}) to its absolute path on the augmented PATH, so it
     *  resolves even when the JVM's own PATH (a GUI-launched .app) lacks Homebrew/Node dirs. Leaves the
     *  command unchanged if it's already a path or can't be found (ProcessBuilder may still resolve it). */
    public static List<String> resolveExecutable(List<String> command) {
        if (command.isEmpty()) {
            return command;
        }
        String exe = command.get(0);
        if (exe.isEmpty() || exe.indexOf('/') >= 0 || exe.indexOf('\\') >= 0) {
            return command; // already an absolute/relative path
        }
        // On the FX thread a name nothing has looked up yet is left as it is (ProcessBuilder may still find it) and
        // looked up behind, on the full PATH, for the next ask (PERF-01, Pauta 6.2.0).
        String found = ON_PATH.get(exe);
        return found == null || found.equals(exe) ? command : rewriteFirst(command, found);
    }

    /**
     * A bare name's path on the augmented PATH (the name itself when it is not there). Looked up off the FX thread by
     * a launch's plan, answered from memory on it (PERF-01, Pauta 6.2.0).
     */
    private static final Looked<String, String> ON_PATH = new Looked<>(
            "PATH lookup",
            exe -> resolveExecutable(List.of(exe), augmentedPath(), Os.isWindows())
                    .get(0),
            null);

    /** Whether {@code exe}'s place on the PATH is known, so {@link #resolveExecutable(List)} answers it on FX. */
    public static boolean onPathKnown(String exe) {
        return exe.isEmpty() || exe.indexOf('/') >= 0 || exe.indexOf('\\') >= 0 || ON_PATH.knows(exe);
    }

    /**
     * As {@link #resolveExecutable(List)}, against the one folder {@code dir} instead of the augmented PATH: a bare
     * program found there is rewritten to its path there, anything else is left as it is.
     */
    public static List<String> resolveExecutableIn(List<String> command, Path dir) {
        if (command.isEmpty()) {
            return command;
        }
        String exe = command.get(0);
        if (exe.isEmpty() || exe.indexOf('/') >= 0 || exe.indexOf('\\') >= 0) {
            return command;
        }
        boolean windows = Os.isWindows();
        return resolveExecutable(command, dir.toString(), windows);
    }

    private static final List<String> WINDOWS_EXECUTABLE_EXTENSIONS = List.of(".exe", ".cmd", ".bat");

    /**
     * {@link #resolveExecutable(List)} against an explicit {@code path} and platform (the form the unit tests
     * drive).
     *
     * <p>On Windows the {@code .exe}/{@code .cmd}/{@code .bat} forms are tried <em>first</em>, and an
     * extension-less file is never taken: npm, Maven, Gradle, yarn and pnpm all ship a POSIX shell shim
     * ({@code npm}) beside the real launcher ({@code npm.cmd}), {@code Files.isExecutable} is true for any
     * ordinary file there, and {@code CreateProcess} cannot start the shim (error 193).
     */
    static List<String> resolveExecutable(List<String> command, String path, boolean windows) {
        String exe = command.get(0);
        String lower = exe.toLowerCase(Locale.ROOT);
        boolean hasWindowsExtension = WINDOWS_EXECUTABLE_EXTENSIONS.stream().anyMatch(lower::endsWith);
        // A POSIX shell on Windows is Git Bash, never the WSL launcher in System32 (see WindowsShells).
        boolean windowsShell = windows && WindowsShells.isPosixShell(exe);
        if (windowsShell) {
            String found = WindowsShells.find(
                    exe,
                    List.of(path.split(File.pathSeparator)),
                    WindowsShells.installRoots(System::getenv),
                    p -> isRegularFile(p));
            if (found != null) {
                return rewriteFirst(command, found);
            }
        }
        for (String dir : path.split(File.pathSeparator)) {
            if (dir.isBlank() || (windowsShell && WindowsShells.isSystemDir(dir))) {
                continue;
            }
            if (windows && !hasWindowsExtension) {
                for (String ext : WINDOWS_EXECUTABLE_EXTENSIONS) {
                    Path w = Path.of(dir, exe + ext);
                    if (Files.isRegularFile(w)) {
                        return rewriteFirst(command, w.toString());
                    }
                }
                continue;
            }
            Path candidate = Path.of(dir, exe);
            if (Files.isRegularFile(candidate) && Files.isExecutable(candidate)) {
                return rewriteFirst(command, candidate.toString());
            }
        }
        return command;
    }

    private static boolean isRegularFile(String path) {
        try {
            return Files.isRegularFile(Path.of(path));
        } catch (InvalidPathException e) {
            return false;
        }
    }

    private static List<String> rewriteFirst(List<String> command, String resolved) {
        List<String> out = new ArrayList<>(command);
        out.set(0, resolved);
        return out;
    }

    /** The PATH env key — case-insensitive on Windows, so reuse the existing key if the JVM has one. */
    private static String pathKey(Map<String, String> env) {
        for (String key : env.keySet()) {
            if (key.equalsIgnoreCase("PATH")) {
                return key;
            }
        }
        return "PATH";
    }

    /**
     * Reads {@code in} to EOF, keeping at most {@link #MAX_CAPTURED_BYTES}. Reading continues past the cap
     * (discarding) so the child never blocks on a full pipe — but the buffer stops growing, so a runaway
     * {@code find /} can't exhaust the heap (the packaged app runs {@code -Xmx2g}, and an OOM here would be
     * swallowed into the executor's discarded Future, leaving the caller's status spinning forever).
     */
    private static void drain(
            InputStream in, ByteArrayOutputStream out, AtomicBoolean truncated, @Nullable LiveOutput live) {
        byte[] buf = new byte[8192];
        LiveLines lines = live == null ? null : new LiveLines(live);
        try (in) {
            int n;
            while ((n = in.read(buf)) != -1) {
                if (lines != null) {
                    lines.feed(buf, 0, n);
                }
                int room = MAX_CAPTURED_BYTES - out.size();
                if (room > 0) {
                    out.write(buf, 0, Math.min(n, room));
                }
                if (n > room) {
                    truncated.set(true);
                }
            }
        } catch (IOException ignored) {
            // Stream closed early (process exited); whatever we captured is good enough.
        }
        if (lines != null) {
            lines.end();
        }
    }

    /**
     * Copies the child's stdout to {@code sink} until it ends, with no cap: a download the caller asked for whole. A
     * sink that cannot be written (a full disk) ends the run: the child is killed and {@code failed} says why.
     */
    private static void drainTo(Process process, OutputStream sink, AtomicReference<@Nullable String> failed) {
        byte[] buf = new byte[65536];
        try (InputStream in = process.getInputStream()) {
            int n;
            while ((n = in.read(buf)) != -1) {
                try {
                    sink.write(buf, 0, n);
                } catch (IOException e) {
                    failed.set("could not write the output: " + (e.getMessage() == null ? e : e.getMessage()));
                    ProcessRegistry.killTree(process);
                    return;
                }
            }
        } catch (IOException ignored) {
            // Stream closed early (process exited or was killed); what was written stands.
        }
    }

    /**
     * The streaming counterpart of {@link #drain}: delivers stdout line by line and kills the process tree as
     * soon as {@code stopAfter} has what it wants, or the output passes the capture limit.
     */
    private static void drainLines(Process process, Predicate<String> stopAfter, AtomicBoolean truncated) {
        byte[] buf = new byte[8192];
        ByteArrayOutputStream line = new ByteArrayOutputStream();
        long total = 0;
        try (InputStream in = process.getInputStream()) {
            int n;
            while ((n = in.read(buf)) != -1) {
                int from = 0;
                for (int i = 0; i < n; i++) {
                    if (buf[i] != '\n') {
                        continue;
                    }
                    line.write(buf, from, i - from);
                    from = i + 1;
                    String text = line.toString(StandardCharsets.UTF_8);
                    line.reset();
                    if (stopAfter.test(text)) {
                        ProcessRegistry.killTree(process);
                        return;
                    }
                }
                line.write(buf, from, n - from);
                total += n;
                if (total > MAX_CAPTURED_BYTES) {
                    truncated.set(true);
                    ProcessRegistry.killTree(process);
                    return;
                }
            }
            if (line.size() > 0) {
                var _ = stopAfter.test(
                        line.toString(StandardCharsets.UTF_8)); // the last line: nothing after it to stop
            }
        } catch (IOException | RuntimeException ignored) {
            // Stream closed early (process exited or was killed); what was delivered stands.
        }
    }

    private static String text(ByteArrayOutputStream buf) {
        return buf.toString(StandardCharsets.UTF_8); // ByteArrayOutputStream is synchronized — safe mid-drain
    }
}
