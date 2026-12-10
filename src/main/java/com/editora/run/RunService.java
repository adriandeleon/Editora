package com.editora.run;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.IntConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javafx.application.Platform;

import com.editora.process.BlockingTasks;
import com.editora.process.BusyExecutable;
import com.editora.process.ChildText;
import com.editora.process.ExecSpec;
import com.editora.process.ExecTargets;
import com.editora.process.OutputPump;
import com.editora.process.ProcessKind;
import com.editora.process.ProcessLabel;
import com.editora.process.ProcessRegistry;
import com.editora.process.ProcessRunner;
import com.editora.process.RemoteProcess;
import org.jspecify.annotations.Nullable;

/**
 * Runs a single Java source file via the JDK's source-file launcher ({@code java <file.java>}) and streams
 * its stdout/stderr live to a {@link Listener} on the JavaFX thread — the proper UX for a possibly
 * long-running program (versus capture-and-wait). One process at a time; {@link #stop()} kills it. A
 * monotonically increasing generation guards against a stopped/superseded process's late lines leaking to
 * the panel.
 *
 * <p>This reuses {@link ProcessRunner}'s PATH augmentation + bare-command resolution so a GUI-launched
 * {@code .app} finds {@code java} (Homebrew/SDKMAN/etc.) the same way Git/Mermaid do. For a Java 25
 * compact source file the launcher compiles it in memory and runs its top-level {@code main}; no
 * {@code --enable-preview} is needed (JEP 512 is final in 25), the launching {@code java} just has to be
 * JDK 25+.
 */
public final class RunService {

    /** Receives lifecycle + streamed output, always on the FX thread. */
    public interface Listener {
        /** The process started; {@code commandLine} is the resolved command for display. */
        void onStart(String commandLine);

        /** One line of program output ({@code stderr} true for the error stream). */
        void onOutput(String line, boolean stderr);

        /** Output flushed before a newline, such as a prompt waiting for console input. */
        default void onPartialOutput(String text, boolean stderr) {
            onOutput(text, stderr);
        }

        /** The process exited with {@code code} (or {@code -1} if killed). */
        void onExit(int code);

        /** The process could not be launched (e.g. {@code java} not found). */
        void onError(String message);
    }

    private volatile @Nullable Process current;

    /** Whether the running program is a POSIX shell, whose input lines end in {@code \n} on every OS. */
    private volatile boolean posixShell;

    /**
     * Whether Stop interrupts the running program first (Ctrl-C) rather than terminating it: a Python program
     * on this machine, so its {@code finally} blocks, {@code with} exits and {@code atexit} handlers run.
     */
    private volatile boolean interruptOnStop;

    /**
     * Whether the program's stderr goes into the same pipe as its stdout ({@code 2>&1}), so its lines arrive in
     * the order it wrote them. Two pipes are read by two threads, and which one is read first is a race: a
     * script that wrote out, err, out, err showed them reordered in 28 of 30 runs. The price is
     * that stderr is no longer told apart (not red). On this machine only.
     */
    private volatile boolean mergeErrorStream;

    /** Sets {@link #mergeErrorStream} for the next start. */
    public void setMergeErrorStream(boolean merge) {
        this.mergeErrorStream = merge;
    }

    /**
     * The bounded, batched stdout/stderr pump shared with {@code build.BuildService}. A program's console
     * drops its oldest queued lines when the UI cannot keep up (the newest output is what matters, and the
     * program is never slowed down), and flushes a line that stops short of a newline so a prompt shows.
     */
    private final OutputPump pump = new OutputPump("run", OutputPump.Overflow.DROP_OLDEST, true);
    /** Cache by executable: changing the selected JDK must never reuse the old PATH probe. */
    private final ConcurrentHashMap<String, Integer> javaMajors = new ConcurrentHashMap<>();

    /**
     * True from a successful launch until its exit has been <b>delivered</b> to the listener — not merely
     * until the process dies. The exit is reported only after the readers and the queue have drained, and a
     * run started in that gap would {@code pump.begin()} over it: the previous run's remaining output and its
     * {@code onExit} were discarded, leaving whoever waited for that exit (a test run, a before-launch step)
     * "running" forever.
     */
    public boolean isRunning() {
        return current != null || starting;
    }

    /**
     * True from {@link #runInDir} until the program has started (or failed to) on the {@code run-start} thread
     * (PERF-01, Pauta 6.2.0: the PATH lookup, the start and the ledger write never run on the FX thread). A second
     * press meanwhile finds the service running and starts nothing.
     */
    private volatile boolean starting;

    /** Stop was pressed while the program was being started: it is ended as soon as it has started. */
    private volatile boolean stopWhileStarting;

    /** {@link #shutdown} came while a start was under way: the program is ended and nothing is reported. */
    private volatile boolean shutDown;

    /** {@link #closeInput} came while the program was being started. */
    private volatile boolean closeInputWhenStarted;

    /** Where a program is started: a virtual thread per start. TEST SEAM — a test may hold the starts. */
    Executor starter = BlockingTasks.named("run-start");

    /** The running process's id, or {@code -1} when nothing is running. */
    public long pid() {
        Process p = current;
        if (p instanceof RemoteProcess remote) {
            return remote.remotePid(); // its id on the host it runs on
        }
        return p == null ? -1 : p.pid();
    }

    /**
     * Writes to the child's stdin, off the FX thread (a full pipe buffer must never block the UI) and
     * <b>one at a time, in the order asked</b>: a thread per line let two lines sent in quick succession —
     * a paste, a script — reach the program swapped, and let end-of-input overtake the last line.
     * The single worker goes away when idle.
     */
    private final ExecutorService stdinWriter = stdinWriter();

    private static ExecutorService stdinWriter() {
        ThreadPoolExecutor writer =
                new ThreadPoolExecutor(1, 1, 5, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), r -> {
                    Thread t = new Thread(r, "run-stdin");
                    t.setDaemon(true);
                    return t;
                });
        writer.allowCoreThreadTimeOut(true);
        return writer;
    }

    /**
     * Guards the hand-over from {@code starting} to {@link #current} against input sent meanwhile: what is typed
     * (or ended) while the program is being started is kept, and written once it has started, in order.
     */
    private final Object inputLock = new Object();

    /** Lines sent while the program was being started, in order; written as soon as it has started. */
    private final List<String> pendingInput = new ArrayList<>();

    /**
     * Writes one line to the running process's stdin (for programs reading the console, e.g. a compact
     * source file calling {@code IO.readln}). Lines arrive in the order they were sent; one sent while the program
     * is being started is written once it has started. No-op when nothing is running.
     */
    public void sendInput(String line) {
        if (line == null) {
            return;
        }
        Process p;
        synchronized (inputLock) {
            p = current;
            if (p == null && starting) {
                pendingInput.add(line);
                return;
            }
        }
        if (p == null || !p.isAlive()) {
            return;
        }
        write(p, line);
    }

    private void write(Process p, String line) {
        stdinWriter.execute(() -> {
            try {
                byte[] bytes = inputLine(line, p instanceof RemoteProcess, posixShell, System.lineSeparator());
                p.getOutputStream().write(bytes);
                p.getOutputStream().flush();
            } catch (IOException ignored) {
                // Process exited between the check and the write — nothing to report.
            }
        });
    }

    /**
     * Closes the running process's stdin, so anything that reads it sees end of input instead of waiting for
     * text nobody can type — for a child started where there is no console input field (a debug session's
     * before-launch step), or when the user ends the input. Lines already sent are written first; asked while the
     * program is being started, it is done once it has started. No-op when nothing is running.
     */
    public void closeInput() {
        Process p;
        synchronized (inputLock) {
            p = current;
            if (p == null && starting) {
                closeInputWhenStarted = true;
                return;
            }
        }
        if (p != null) {
            close(p);
        }
    }

    private void close(Process p) {
        stdinWriter.execute(() -> {
            try {
                p.getOutputStream().close();
            } catch (IOException ignored) {
                // already gone
            }
        });
    }

    /** Makes {@code process} the running one and writes what was typed, or ended, while it was being started. */
    private void publish(Process process) {
        synchronized (inputLock) {
            current = process; // before starting is cleared: isRunning() never reads false in between
            starting = false;
            for (String line : pendingInput) {
                write(process, line);
            }
            pendingInput.clear();
            if (closeInputWhenStarted) {
                close(process);
            }
        }
    }

    /**
     * Probes the selected {@code java} launcher's major version once (off-thread, cached) and delivers it on the
     * FX thread: e.g. {@code 25}, {@code 21}, {@code 8} for a legacy {@code 1.8.0}; {@code -1} when java
     * is missing or the output is unparseable. Used to preflight compact-source runs (need JDK 25+).
     */
    public void detectJavaMajor(String javaExecutable, IntConsumer cb) {
        detectJavaMajor(javaExecutable, null, cb);
    }

    /**
     * As above, for the {@code java} of the machine {@code where} is on: a folder on a remote host asks the
     * host's. {@code null} is this machine.
     */
    public void detectJavaMajor(String javaExecutable, @Nullable Path where, IntConsumer cb) {
        String executable = javaExecutable == null || javaExecutable.isBlank() ? "java" : javaExecutable;
        boolean remote = where != null && !ExecTargets.runsHere(where);
        String key = remote ? ExecTargets.forPath(where).id() + " " + executable : executable;
        Integer cached = javaMajors.get(key);
        if (cached != null) {
            cb.accept(cached);
            return;
        }
        Thread t = new Thread(
                () -> {
                    ProcessRunner.Result r = ProcessRunner.run(
                            remote ? where : null, Duration.ofSeconds(10), List.of(executable, "-version"));
                    // `java -version` prints to stderr; some distributions use stdout.
                    int major = javaMajorOf(r == null ? "" : r.err() + "\n" + r.out());
                    if (major >= 0 || !remote) {
                        javaMajors.put(key, major); // a host that could not be reached is asked again next time
                    }
                    Platform.runLater(() -> cb.accept(major));
                },
                "run-java-probe");
        t.setDaemon(true);
        t.start();
    }

    /**
     * Parses the major version out of {@code java -version} output (pure — tested): the first quoted
     * version token, e.g. {@code openjdk version "25.0.3"} → 25, {@code "21"} → 21, and the legacy
     * {@code "1.8.0_392"} → 8. Returns -1 when absent/unparseable. Public: the Doctor screen reuses it.
     */
    public static int javaMajorOf(String output) {
        if (output == null) {
            return -1;
        }
        Matcher m = Pattern.compile("version \"(\\d+)(?:\\.(\\d+))?[^\"]*\"").matcher(output);
        if (!m.find()) {
            return -1;
        }
        int first = Integer.parseInt(m.group(1));
        if (first == 1 && m.group(2) != null) {
            return Integer.parseInt(m.group(2)); // legacy 1.x scheme: "1.8.0_392" → 8
        }
        return first;
    }

    /**
     * Launches {@code argv} (e.g. {@code [java, <file>]} or {@code [python3, <file>]}) in {@code file}'s
     * directory and streams output to {@code listener}. Refuses to start if a previous run is still alive
     * (stop it first). All listener callbacks run on the FX thread.
     */
    public void run(Path file, List<String> argv, Listener listener) {
        if (file == null) {
            return;
        }
        runInDir(file.toAbsolutePath().getParent(), argv, listener);
    }

    /**
     * Launches {@code argv} in {@code workingDir} (the project root for a project main class, else a file's
     * folder) and streams output to {@code listener}. Refuses to start if a previous run is still alive.
     * All listener callbacks run on the FX thread.
     */
    public void runInDir(@Nullable Path workingDir, List<String> argv, Listener listener) {
        runInDir(workingDir, argv, Map.of(), listener);
    }

    /**
     * The process a run starts, before it is started: {@code command} in {@code workingDir} with the
     * <em>user's</em> environment — their locale included — plus the augmented PATH, then the run
     * configuration's own variables on top (so a config can still override PATH or a locale variable).
     *
     * <p>Deliberately not the parse-stable environment: forcing {@code LC_ALL=C} on the user's program made a
     * JVM child decode file names as ASCII, so a project under {@code año/} could not be run at all and
     * anything it printed outside ASCII came out as {@code ?}.
     */
    static ProcessBuilder processBuilder(@Nullable Path workingDir, List<String> command, Map<String, String> env) {
        ProcessBuilder pb = new ProcessBuilder(command);
        if (workingDir != null) {
            pb.directory(workingDir.toAbsolutePath().toFile());
        }
        if (env == null || env.values().stream().noneMatch(Objects::isNull)) {
            ProcessRunner.applyUserEnv(pb.environment(), env);
            return pb;
        }
        // A null value removes the variable (the debug protocol's runInTerminal spells "unset" that way).
        Map<String, String> set = new LinkedHashMap<>(env);
        set.values().removeIf(Objects::isNull);
        ProcessRunner.applyUserEnv(pb.environment(), set);
        env.forEach((key, value) -> {
            if (value == null) {
                pb.environment().remove(key);
            }
        });
        return pb;
    }

    /**
     * The program on the host {@code workingDir} is on: in the user's locale (the host's), with {@code env} on
     * top (a null value unsets), long-lived — so Stop, and losing the connection, end it and what it started.
     */
    public static Process startRemote(@Nullable Path workingDir, List<String> command, Map<String, String> env)
            throws IOException {
        Map<String, String> overrides = env == null ? Map.of() : env;
        return ExecTargets.forPath(workingDir)
                .start(ExecSpec.of(command, workingDir, overrides, ExecSpec.Locale.USER)
                        .withLongLived(true));
    }

    /**
     * As {@link #runInDir(Path, List, Listener)}, plus {@code env} — extra environment variables for the
     * child (a saved run configuration's {@code KEY=VALUE} pairs), applied over the inherited environment.
     */
    public void runInDir(@Nullable Path workingDir, List<String> argv, Map<String, String> env, Listener listener) {
        if (argv == null || argv.isEmpty() || listener == null || isRunning()) {
            return;
        }
        synchronized (inputLock) {
            starting = true;
            pendingInput.clear();
            closeInputWhenStarted = false;
        }
        stopWhileStarting = false;
        shutDown = false;
        int gen = pump.begin();
        boolean remote = workingDir != null && !ExecTargets.runsHere(workingDir);
        boolean merge = mergeErrorStream;
        // Copies: the caller may reuse its lists, and the start reads them later on its own thread.
        List<String> program = new ArrayList<>(argv);
        Map<String, String> environment = env == null ? Map.of() : new LinkedHashMap<>(env); // a null value unsets
        starter.execute(() -> start(gen, workingDir, program, environment, remote, merge, listener));
    }

    /**
     * Finds, starts and tracks the program on the {@code run-start} thread, then hands it to the readers. What the
     * listener hears keeps its order: {@code onStart} is queued on the pump before the first line of output, and a
     * start that fails reports {@code onError} on the FX thread as before.
     */
    private void start(
            int gen,
            @Nullable Path workingDir,
            List<String> argv,
            Map<String, String> env,
            boolean remote,
            boolean merge,
            Listener listener) {
        // Elsewhere (a remote host, a container, WSL) the program is found on that PATH, and nothing of this
        // machine's environment goes.
        List<String> command;
        Process process;
        try {
            command = remote ? argv : ProcessRunner.resolveExecutable(argv);
            process = remote
                    ? startRemote(workingDir, command, env)
                    : BusyExecutable.start(
                            processBuilder(workingDir, command, env).redirectErrorStream(merge));
            // Track it: the JVM shutdown hook + the orphan reaper only know about tracked processes, so an
            // untracked long-lived program (a dev server) outlived the app and wasn't reaped on the next launch.
            ProcessRegistry.track(
                    process, ProcessLabel.of(ProcessKind.RUN, ProcessLabel.commandName(argv), workingDir));
        } catch (IOException | RuntimeException e) {
            String message = e.getMessage() == null ? e.toString() : e.getMessage();
            Platform.runLater(() -> {
                synchronized (inputLock) {
                    starting = false;
                    pendingInput.clear();
                }
                if (!shutDown) {
                    listener.onError(message);
                }
            });
            return;
        }
        if (shutDown) {
            synchronized (inputLock) {
                starting = false;
                pendingInput.clear();
            }
            ProcessRegistry.killTree(process);
            return;
        }
        posixShell = isPosixShell(argv.get(0));
        // Python and Node (and the package managers that start it) get SIGINT first, so a KeyboardInterrupt or a
        // process.on('SIGINT') handler runs its cleanup before the grace-period kill.
        interruptOnStop =
                !remote && (PythonLaunch.isPythonProgram(argv.get(0)) || NodeRunPlan.interruptsOnStop(argv.get(0)));
        publish(process);
        if (stopWhileStarting) {
            stop(); // Stop came while it was starting: it starts, is ended, and its exit is reported as usual
        }
        String shown = commandLine(command);
        pump.postStart(gen, () -> listener.onStart(shown));
        OutputPump.Sink sink = new OutputPump.Sink() {
            @Override
            public void line(String text, boolean stderr) {
                listener.onOutput(text, stderr);
            }

            @Override
            public void partial(String text, boolean stderr) {
                listener.onPartialOutput(text, stderr);
            }
        };
        OutputPump.Feed stdout = pump.start(process.getInputStream(), false, gen, sink);
        OutputPump.Feed stderr = pump.start(process.getErrorStream(), true, gen, sink);
        Thread waiter = new Thread(
                () -> {
                    int code;
                    try {
                        code = process.waitFor();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        code = -1;
                    }
                    pump.finish(stdout, stderr);
                    int finalCode = code;
                    pump.post(gen, () -> {
                        if (current == process) {
                            current = null;
                        }
                        listener.onExit(finalCode);
                    });
                },
                "run-wait");
        waiter.setDaemon(true);
        waiter.start();
    }

    /**
     * {@code argv} as one line a user can read and paste back into a shell: a word with spaces or quotes in it
     * is quoted.
     */
    public static String commandLine(List<String> argv) {
        StringBuilder sb = new StringBuilder();
        for (String a : argv) {
            if (!sb.isEmpty()) {
                sb.append(' ');
            }
            if (a.isEmpty() || a.chars().anyMatch(c -> Character.isWhitespace(c) || c == '"' || c == '\'')) {
                sb.append('"').append(a.replace("\"", "\\\"")).append('"');
            } else {
                sb.append(a);
            }
        }
        return sb.toString();
    }

    /**
     * The bytes one console line is sent as. A program on a remote (POSIX) host reads UTF-8 lines ending in
     * {@code \n}, whatever this machine uses. A local POSIX shell also gets {@code \n} on Windows: Git Bash's
     * {@code read} keeps a {@code \r}, so every answer typed into the console came back as {@code y\r} and
     * failed {@code [ "$ans" = y ]}. Anything else gets this machine's line separator in the encoding the
     * child reads stdin in (see {@link ChildText}).
     */
    static byte[] inputLine(String line, boolean remote, boolean posixShell, String lineSeparator) {
        if (remote) {
            return (line + "\n").getBytes(StandardCharsets.UTF_8);
        }
        return ChildText.encodeInput(line + (posixShell ? "\n" : lineSeparator));
    }

    /** Whether {@code program} (a name or a path) is a POSIX shell: bash, sh, zsh, dash, ksh, ash. */
    static boolean isPosixShell(String program) {
        if (program == null) {
            return false;
        }
        int slash = Math.max(program.lastIndexOf('/'), program.lastIndexOf('\\'));
        String base = program.substring(slash + 1).toLowerCase(Locale.ROOT);
        if (base.endsWith(".exe")) {
            base = base.substring(0, base.length() - 4);
        }
        return Set.of("bash", "sh", "zsh", "dash", "ksh", "ash", "mksh", "busybox")
                .contains(base);
    }

    /**
     * Kills the running process <b>and its descendants</b> (best effort); its waiter reports the exit.
     *
     * <p>{@code destroy()} on the root alone orphans the real work: {@code npm run dev}, {@code mvn}, and
     * {@code ./gradlew} all fork a child, so SIGTERM-ing the wrapper leaves a dev server holding its port or a
     * build JVM still running. {@code ProcessRegistry.killTree} kills children first (so a wrapper can't
     * reparent-orphan its child) and escalates to a force-kill after a grace period, instead of the old
     * {@code destroy(); if (isAlive()) destroyForcibly();} — where the {@code isAlive()} check right after an
     * asynchronous SIGTERM is essentially always true, so the child was SIGKILLed with no grace period at all.
     */
    public void stop() {
        Process p = current;
        if (p == null && starting) {
            stopWhileStarting = true; // ended as soon as it has started
            p = current; // unless it started meanwhile, past the start thread's look at the flag
        }
        if (p != null && p.isAlive()) {
            if (interruptOnStop) {
                // Python: SIGINT first (KeyboardInterrupt), so cleanup runs; killed after the grace period.
                ProcessRegistry.interruptThenKillTree(p);
            } else {
                ProcessRegistry.killTree(p);
            }
        }
    }

    /** The program's process while it runs, else null (it has not started, or has ended). */
    public @Nullable Process process() {
        return current;
    }

    /** Final owner shutdown: stop the process and discard callbacks queued for a window that is closing. */
    public void shutdown() {
        shutDown = true;
        pump.cancel();
        Process p = current;
        current = null;
        if (p != null && p.isAlive()) {
            ProcessRegistry.killTree(p);
        }
    }
}
