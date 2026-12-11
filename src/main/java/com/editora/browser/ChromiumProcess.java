package com.editora.browser;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

import com.editora.base.Os;
import com.editora.process.ProcessKind;
import com.editora.process.ProcessLabel;
import com.editora.process.ProcessRegistry;
import com.editora.process.ProcessRunner;
import com.editora.web.Browsers;
import com.fasterxml.jackson.databind.JsonNode;
import org.jspecify.annotations.Nullable;

/**
 * The ADE's Chromium process: which program, its flags, its own profile, and the connection Editora drives it through.
 * It starts headless on {@code <config>/ade-browser/profile}, never the user's own profile, with its DevTools protocol
 * on a pipe ({@code --remote-debugging-pipe}, {@link Transport#PIPE}): no port is opened, so no other program or
 * account can reach it, and it ends when Editora's end of the pipe closes, Editora's own end included (decision D7). The
 * port ({@code --remote-debugging-port=0}, {@link Transport#PORT}) is kept for a developer who wants to look at the
 * browser with DevTools, behind the {@value #PORT_PROPERTY} system property. It is tracked by {@link ProcessRegistry},
 * so its tree ends with the app however the app ends, as the terminal's does.
 *
 * <p>The choices (program, flags, the port file, the policy message) are pure and tested on their own.
 */
final class ChromiumProcess {

    private static final Logger LOG = Logger.getLogger(ChromiumProcess.class.getName());

    /** The file the browser writes its port and browser path to, in the profile folder ({@link Transport#PORT}). */
    static final String PORT_FILE = "DevToolsActivePort";

    /**
     * The system property that starts the browser on a debugging port instead of the pipe, so DevTools
     * ({@code chrome://inspect}) can look at it: for developing Editora, never a setting. The port has no password
     * (docs/ade-browser.md, "The debugging port").
     */
    static final String PORT_PROPERTY = "editora.adeBrowser.debuggingPort";

    /** How Editora talks to the browser. */
    enum Transport {
        /** {@code --remote-debugging-pipe}: the browser's fds 3 and 4 ({@link CdpPipe}). The default. */
        PIPE,
        /** {@code --remote-debugging-port=0}: a loopback WebSocket ({@link CdpSocket}), read from the port file. */
        PORT;

        /** The transport of this run: {@link #PORT} when {@value #PORT_PROPERTY} is {@code true}. */
        static Transport current() {
            return Boolean.getBoolean(PORT_PROPERTY) ? PORT : PIPE;
        }
    }

    /** What Chrome prints when an administrator's policy ({@code RemoteDebuggingAllowed}) turned debugging off. */
    private static final String POLICY_MESSAGE = "disallowed by the system admin";

    /** How many of the browser's last output lines are kept, for an error that quotes them. */
    private static final int TAIL_LINES = 20;

    /** How long one wait for the port file or the exit lasts before the next look. */
    private static final long LOOK_MS = 25;

    /**
     * The watchdog's script (Linux, macOS, {@link Transport#PORT} only: a piped browser ends with its pipe): {@code $1} the browser's pid, {@code $2} its profile. It waits for its stdin
     * to end, which happens when Editora ends in any way (a quit, a crash, a SIGKILL: the OS closes the pipe whose only
     * writer is Editora's JVM), then ends the browser: SIGTERM, and SIGKILL two seconds later if it is still there. It
     * signals the pid only while that pid's command line still names this profile, so a pid used again by another
     * program is never signalled.
     */
    static final String WATCHDOG_SCRIPT = """
            read _ignored
            ours() { case "$(ps -ww -p "$1" -o command= 2>/dev/null)" in *"--user-data-dir=$2"*) return 0;; esac; return 1; }
            ours "$1" "$2" || exit 0
            kill -TERM "$1" 2>/dev/null
            i=0
            while [ $i -lt 20 ]; do ours "$1" "$2" || exit 0; sleep 0.1; i=$((i+1)); done
            kill -KILL "$1" 2>/dev/null
            """;

    private final Process process;
    private final Output output;
    private final @Nullable URI browserSocket;
    private final @Nullable CdpConnection pipe;
    private final @Nullable Process watchdog;
    private @Nullable HttpClient http; // the socket's, once connected; guarded by this

    private ChromiumProcess(
            Process process,
            Output output,
            @Nullable URI browserSocket,
            @Nullable CdpConnection pipe,
            @Nullable Process watchdog) {
        this.process = process;
        this.output = output;
        this.browserSocket = browserSocket;
        this.pipe = pipe;
        this.watchdog = watchdog;
    }

    /** How Editora talks to this browser. */
    Transport transport() {
        return pipe != null ? Transport.PIPE : Transport.PORT;
    }

    /** The browser-level DevTools WebSocket ({@link Transport#PORT}); null on the pipe. */
    @Nullable
    URI browserSocket() {
        return browserSocket;
    }

    /**
     * The browser's DevTools connection, whose calls time out after {@code timeout}: the pipe's, open since the start,
     * or a new WebSocket to the port. Blocks; not on the FX thread.
     */
    CdpConnection connect(Duration timeout) throws BrowserException {
        if (pipe != null) {
            return pipe;
        }
        URI uri = Objects.requireNonNull(browserSocket);
        HttpClient client = HttpClient.newBuilder().connectTimeout(timeout).build();
        synchronized (this) {
            http = client;
        }
        try {
            return CdpSocket.connect(client, uri, timeout);
        } catch (InterruptedException | ExecutionException | TimeoutException | RuntimeException e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new BrowserException(
                    BrowserException.Reason.EXITED, "could not connect to " + uri + ": " + e + "\n" + outputTail(), e);
        }
    }

    Process process() {
        return process;
    }

    /** The browser and its descendants now: its helpers (renderers, GPU, network), which share its profile. */
    List<ProcessHandle> tree() {
        ProcessHandle root = process.toHandle();
        return Stream.concat(Stream.of(root), root.descendants()).toList();
    }

    /** The browser's last lines of output, for a report of why it exited. */
    String outputTail() {
        return output.tail();
    }

    /**
     * The watchdog that ends the browser when Editora ends ({@link Transport#PORT}); null on the pipe, on Windows, or
     * when it could not start.
     */
    @Nullable
    Process watchdog() {
        return watchdog;
    }

    /**
     * Ends the process tree: the pipe closed (the browser ends on its own when it reads that), the escalating kill every
     * managed process gets, and the watchdog first, so it never acts after. Non-blocking.
     */
    void kill() {
        if (watchdog != null) {
            watchdog.destroy();
        }
        if (pipe != null) {
            pipe.close();
        }
        ProcessRegistry.killTree(process);
        HttpClient client;
        synchronized (this) {
            client = http;
        }
        if (client != null) {
            client.shutdownNow();
        }
    }

    // --- choices (pure) ----------------------------------------------------------------------------------------------

    /** The profile folder under the config folder: Editora's own, never the user's. */
    static Path profileDir(Path configDir) {
        return configDir.resolve("ade-browser").resolve("profile");
    }

    /**
     * The program to start: the one named in Settings when there is one (it must be there), else the first
     * Chromium-family browser found ({@link Browsers#chromiumPrograms()}). {@link BrowserException.Reason#NOT_FOUND}
     * when neither is.
     */
    static String program(String setting, Supplier<List<Browsers.Program>> found, Predicate<Path> isProgram)
            throws BrowserException {
        String named = setting.strip();
        if (!named.isEmpty()) {
            Path p;
            try {
                p = Path.of(named);
            } catch (RuntimeException bad) {
                throw new BrowserException(BrowserException.Reason.NOT_FOUND, named, bad);
            }
            if (!isProgram.test(p)) {
                throw new BrowserException(BrowserException.Reason.NOT_FOUND, named);
            }
            return p.toString();
        }
        List<Browsers.Program> programs = found.get();
        if (programs.isEmpty()) {
            throw new BrowserException(
                    BrowserException.Reason.NOT_FOUND, "no Chrome, Edge, Chromium, Brave or Vivaldi program found");
        }
        return programs.get(0).path();
    }

    /**
     * The command line: headless, the pipe (or a port the browser picks), Editora's profile, and nothing that shows
     * first-run UI, asks for a keyring, or talks to the network on its own (sync, updates, metrics, translation). Pure.
     */
    static List<String> argv(String program, Path profile, Transport transport) {
        List<String> out = new ArrayList<>();
        out.add(program);
        out.add("--headless=new");
        out.add(transport == Transport.PIPE ? "--remote-debugging-pipe" : "--remote-debugging-port=0");
        out.add("--user-data-dir=" + profile);
        out.add("--no-first-run");
        out.add("--no-default-browser-check");
        out.add("--no-service-autorun");
        out.add("--disable-background-networking");
        out.add("--disable-component-update");
        out.add("--disable-default-apps");
        out.add("--disable-extensions");
        out.add("--disable-sync");
        out.add("--disable-breakpad");
        out.add("--disable-client-side-phishing-detection");
        out.add("--disable-domain-reliability");
        out.add("--disable-search-engine-choice-screen");
        out.add("--disable-features=Translate,MediaRouter,OptimizationHints,AutofillServerCommunication");
        out.add("--metrics-recording-only");
        out.add("--password-store=basic"); // Linux: no keyring prompt
        out.add("--use-mock-keychain"); // macOS: no keychain prompt
        out.add("--mute-audio");
        out.add("about:blank");
        return out;
    }

    /** The port and browser path in a {@code DevToolsActivePort} file. */
    record PortFile(int port, String path) {
        URI browserSocket() {
            return URI.create("ws://127.0.0.1:" + port + path);
        }
    }

    /**
     * Reads a {@code DevToolsActivePort} file: the port on its first line, the browser's WebSocket path ({@code
     * /devtools/browser/<id>}) on its second. Null while it is not whole yet (the browser writes it as it starts).
     */
    static @Nullable PortFile parsePortFile(String content) {
        String[] lines = content.strip().split("\\R");
        if (lines.length < 2) {
            return null;
        }
        int port;
        try {
            port = Integer.parseInt(lines[0].strip());
        } catch (NumberFormatException e) {
            return null;
        }
        String path = lines[1].strip();
        if (port < 1 || port > 65535 || !path.startsWith("/devtools/browser/")) {
            return null;
        }
        return new PortFile(port, path);
    }

    /** Whether the browser's output says a policy turned remote debugging off. */
    static boolean blockedByPolicy(String output) {
        return output.toLowerCase(Locale.ROOT).contains(POLICY_MESSAGE);
    }

    // --- the process -------------------------------------------------------------------------------------------------

    /**
     * Starts {@code program} on {@code profile} on this run's transport ({@link Transport#current()}) and waits up to
     * {@code wait} for it to answer. Throws {@link BrowserException.Reason#NOT_FOUND} when the program does not start,
     * {@code EXITED} when it ends first, {@code BLOCKED_BY_POLICY} when it says remote debugging is off, {@code
     * NO_ANSWER} when it never answers (the process is ended then). Blocks; not on the FX thread.
     */
    static ChromiumProcess start(String program, Path profile, Duration wait)
            throws BrowserException, InterruptedException {
        return start(program, profile, wait, Transport.current());
    }

    /** As {@link #start(String, Path, Duration)}, on {@code transport}. */
    static ChromiumProcess start(String program, Path profile, Duration wait, Transport transport)
            throws BrowserException, InterruptedException {
        try {
            Files.createDirectories(profile);
            ownerOnly(profile);
        } catch (IOException e) {
            throw new BrowserException(BrowserException.Reason.EXITED, "the profile folder " + profile + ": " + e, e);
        }
        return transport == Transport.PIPE ? startOnPipe(program, profile, wait) : startOnPort(program, profile, wait);
    }

    /**
     * {@link Transport#PIPE}: started with its fds 3 and 4 on a pipe ({@link PosixPipeLaunch}, {@link
     * WindowsPipeNative}), then asked for its version until it answers.
     */
    private static ChromiumProcess startOnPipe(String program, Path profile, Duration wait)
            throws BrowserException, InterruptedException {
        List<String> argv = argv(program, profile, Transport.PIPE);
        PipedProcess piped;
        try {
            if (Os.isWindows()) {
                Map<String, String> env = new HashMap<>(System.getenv());
                ProcessRunner.applyUserEnv(env); // the user's locale: the pages' language is theirs
                piped = WindowsPipeNative.start(argv, env);
            } else {
                piped = PosixPipeLaunch.start(argv, wait);
            }
        } catch (IOException | RuntimeException e) {
            throw new BrowserException(BrowserException.Reason.NOT_FOUND, program + ": " + e.getMessage(), e);
        }
        Process process = piped.process();
        track(process);
        Output output = new Output();
        Thread reader = output.drainOf(process);
        CdpConnection cdp = CdpPipe.connect(piped.toBrowser(), piped.fromBrowser(), CdpEngine.CALL_TIMEOUT);
        CompletableFuture<JsonNode> version = cdp.call(null, "Browser.getVersion", null, wait);
        try {
            awaitAnswer(program, version, process, reader, output, wait);
            return new ChromiumProcess(process, output, null, cdp, null);
        } catch (BrowserException | InterruptedException | RuntimeException e) {
            cdp.close();
            ProcessRegistry.killTree(process);
            throw e;
        }
    }

    /**
     * Waits for {@code version}, the browser's answer to its first call on the pipe, looking every {@link #LOOK_MS} at
     * whether it said remote debugging is off or ended. Returns once it answered. Only the call itself ends the wait
     * without an answer: its own timeout ({@code wait}, {@link CdpConnection#call}), or its pipe closing.
     *
     * <p>An answer that comes just after a look timed out is taken by the next look. Before, a look's timeout was
     * followed by {@code version.isDone()}, which an answer that came in between made true: a browser that answered
     * was ended with "did not answer in 20000 ms" a moment after it started, mostly on a loaded machine, where the
     * thread is held longer between the two.
     */
    static void awaitAnswer(
            String program, Future<?> version, Process process, Thread reader, Output output, Duration wait)
            throws BrowserException, InterruptedException {
        while (true) {
            @Nullable Throwable failed = null; // the call's own end: it will never answer now
            try {
                version.get(LOOK_MS, TimeUnit.MILLISECONDS);
                return;
            } catch (TimeoutException stillStarting) {
                // look again; an answer that comes now is the next look's
            } catch (ExecutionException e) {
                failed = e.getCause();
                if (failed instanceof CdpConnection.Closed) {
                    process.waitFor(2, TimeUnit.SECONDS); // its pipe closed: it is ending
                } else if (!(failed instanceof TimeoutException)) { // the wait's end: below
                    throw new BrowserException(
                            BrowserException.Reason.NO_ANSWER,
                            program + " did not answer: " + failed + tailOf(output),
                            failed);
                }
            }
            if (blockedByPolicy(output.tail())) {
                throw new BrowserException(BrowserException.Reason.BLOCKED_BY_POLICY, output.tail());
            }
            if (!process.isAlive()) {
                throw exited(program, process, reader, output, !Os.isWindows());
            }
            if (failed instanceof CdpConnection.Closed) {
                throw new BrowserException(
                        BrowserException.Reason.NO_ANSWER,
                        program + " closed its pipe before it answered: " + failed.getMessage() + tailOf(output),
                        failed);
            }
            if (failed != null) {
                throw new BrowserException(
                        BrowserException.Reason.NO_ANSWER,
                        program + " did not answer on its pipe in " + wait.toMillis() + " ms" + tailOf(output));
            }
        }
    }

    /**
     * The process ended before it answered: why, with its last words. Through the shell ({@code throughShell}), {@code
     * exec}'s 127 and 126 mean the program is not there or not a program.
     */
    private static BrowserException exited(
            String program, Process process, Thread reader, Output output, boolean throughShell)
            throws InterruptedException {
        reader.join(Duration.ofSeconds(2)); // its last words, if any
        String tail = output.tail();
        int code = process.exitValue();
        BrowserException.Reason reason;
        if (blockedByPolicy(tail)) {
            reason = BrowserException.Reason.BLOCKED_BY_POLICY;
        } else if (throughShell && (code == PosixPipeLaunch.NOT_FOUND || code == PosixPipeLaunch.NOT_EXECUTABLE)) {
            reason = BrowserException.Reason.NOT_FOUND;
        } else {
            reason = BrowserException.Reason.EXITED;
        }
        return new BrowserException(reason, program + " exited with " + code + (tail.isEmpty() ? "" : ":\n" + tail));
    }

    private static String tailOf(Output output) {
        String tail = output.tail();
        return tail.isEmpty() ? "" : ":\n" + tail;
    }

    private static void track(Process process) {
        ProcessRegistry.track(process, ProcessLabel.of(ProcessKind.OTHER, "Browser (ADE preview)", null));
    }

    /** {@link Transport#PORT}: started, then its port file read. */
    private static ChromiumProcess startOnPort(String program, Path profile, Duration portWait)
            throws BrowserException, InterruptedException {
        Path portFile = profile.resolve(PORT_FILE);
        try {
            Files.deleteIfExists(portFile); // a crashed run's: its port is gone
        } catch (IOException e) {
            throw new BrowserException(BrowserException.Reason.EXITED, "the profile folder " + profile + ": " + e, e);
        }
        Process process;
        try {
            ProcessBuilder pb = new ProcessBuilder(argv(program, profile, Transport.PORT)).redirectErrorStream(true);
            ProcessRunner.applyUserEnv(pb); // the user's locale: the pages' language is theirs
            process = pb.start();
        } catch (IOException | RuntimeException e) {
            throw new BrowserException(BrowserException.Reason.NOT_FOUND, program + ": " + e.getMessage(), e);
        }
        track(process);
        Process watchdog = watchdog(process.pid(), profile);
        Output output = new Output();
        Thread reader = output.drainOf(process);
        long deadline = System.nanoTime() + portWait.toNanos();
        try {
            while (true) {
                PortFile port = readPortFile(portFile);
                if (port != null) {
                    return new ChromiumProcess(process, output, port.browserSocket(), null, watchdog);
                }
                if (blockedByPolicy(output.tail())) {
                    throw new BrowserException(BrowserException.Reason.BLOCKED_BY_POLICY, output.tail());
                }
                if (!process.isAlive()) {
                    throw exited(program, process, reader, output, false);
                }
                if (System.nanoTime() - deadline > 0) {
                    throw new BrowserException(
                            BrowserException.Reason.NO_ANSWER,
                            portFile + " did not appear in " + portWait.toSeconds() + " s"
                                    + (output.tail().isEmpty() ? "" : ":\n" + output.tail()));
                }
                try {
                    process.onExit().get(LOOK_MS, TimeUnit.MILLISECONDS); // a wait that ends early on an exit
                } catch (TimeoutException | ExecutionException stillRunning) {
                    // look again
                }
            }
        } catch (BrowserException | InterruptedException | RuntimeException e) {
            if (watchdog != null) {
                watchdog.destroy();
            }
            ProcessRegistry.killTree(process);
            throw e;
        }
    }

    /**
     * The profile is the user's alone (0700 where the file system has POSIX permissions): it holds the port file and the
     * pages' cookies, and the debugging port it names has no password (docs/ade-browser.md, "The debugging port").
     */
    static void ownerOnly(Path dir) throws IOException {
        if (Files.getFileAttributeView(dir, PosixFileAttributeView.class) != null) {
            Files.setPosixFilePermissions(dir, PosixFilePermissions.fromString("rwx------"));
        }
    }

    /**
     * Starts the watchdog ({@link #WATCHDOG_SCRIPT}) for browser {@code pid} on {@code profile}: {@code /bin/sh}, its
     * stdin a pipe only this JVM writes to. Null on Windows (no {@code sh}; the next start's reap of the process ledger
     * ends a browser left behind there) or when it cannot start; the browser runs either way.
     */
    static @Nullable Process watchdog(long pid, Path profile) {
        if (Os.isWindows()) {
            return null;
        }
        try {
            return new ProcessBuilder(
                            "/bin/sh",
                            "-c",
                            WATCHDOG_SCRIPT,
                            "editora-browser-watchdog",
                            Long.toString(pid),
                            profile.toString())
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.FINE, "ADE browser: no watchdog", e);
            return null;
        }
    }

    private static @Nullable PortFile readPortFile(Path file) {
        try {
            return Files.isRegularFile(file) ? parsePortFile(Files.readString(file, StandardCharsets.UTF_8)) : null;
        } catch (IOException e) {
            return null; // being written
        }
    }

    /** The browser's output, read to the end so it never blocks on a full pipe, keeping its last lines. */
    static final class Output {
        private final ArrayDeque<String> lines = new ArrayDeque<>();

        /** Starts reading {@code process}'s output on a thread of its own, which it returns. */
        Thread drainOf(Process process) {
            // A platform thread: on Windows the read is a native call, which would hold a virtual thread's carrier.
            return Thread.ofPlatform().daemon().name("ade-browser-output").start(() -> drain(process));
        }

        void drain(Process process) {
            try (BufferedReader in =
                    new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = in.readLine()) != null) {
                    add(line.length() > 400 ? line.substring(0, 400) + "…" : line);
                }
            } catch (IOException ended) {
                // the process went
            }
        }

        private synchronized void add(String line) {
            if (lines.size() == TAIL_LINES) {
                lines.removeFirst();
            }
            lines.addLast(line);
        }

        synchronized String tail() {
            return String.join("\n", lines);
        }
    }
}
