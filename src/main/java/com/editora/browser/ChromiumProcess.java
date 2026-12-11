package com.editora.browser;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Predicate;
import java.util.function.Supplier;

import com.editora.process.ProcessKind;
import com.editora.process.ProcessLabel;
import com.editora.process.ProcessRegistry;
import com.editora.process.ProcessRunner;
import com.editora.web.Browsers;
import org.jspecify.annotations.Nullable;

/**
 * The ADE's Chromium process: which program, its flags, its own profile, and the DevTools port it chose. It starts
 * headless with {@code --remote-debugging-port=0} on {@code <config>/ade-browser/profile}, never the user's own
 * profile, and writes the port it listens on (loopback only) to the profile's {@code DevToolsActivePort} file. It is
 * tracked by {@link ProcessRegistry}, so its tree ends with the app however the app ends, as the terminal's does.
 *
 * <p>The choices (program, flags, the port file, the policy message) are pure and tested on their own.
 */
final class ChromiumProcess {

    /** The file the browser writes its port and browser path to, in the profile folder. */
    static final String PORT_FILE = "DevToolsActivePort";

    /** What Chrome prints when an administrator's policy ({@code RemoteDebuggingAllowed}) turned debugging off. */
    private static final String POLICY_MESSAGE = "disallowed by the system admin";

    /** How many of the browser's last output lines are kept, for an error that quotes them. */
    private static final int TAIL_LINES = 20;

    /** How long one wait for the port file or the exit lasts before the next look. */
    private static final long LOOK_MS = 25;

    private final Process process;
    private final URI browserSocket;
    private final Output output;

    private ChromiumProcess(Process process, URI browserSocket, Output output) {
        this.process = process;
        this.browserSocket = browserSocket;
        this.output = output;
    }

    /** The browser-level DevTools WebSocket. */
    URI browserSocket() {
        return browserSocket;
    }

    Process process() {
        return process;
    }

    /** The browser's last lines of output, for a report of why it exited. */
    String outputTail() {
        return output.tail();
    }

    /** Ends the process tree: the escalating kill every managed process gets. Non-blocking. */
    void kill() {
        ProcessRegistry.killTree(process);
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
     * The command line: headless, a port the browser picks, Editora's profile, and nothing that shows first-run UI,
     * asks for a keyring, or talks to the network on its own (sync, updates, metrics, translation). Pure.
     */
    static List<String> argv(String program, Path profile) {
        List<String> out = new ArrayList<>();
        out.add(program);
        out.add("--headless=new");
        out.add("--remote-debugging-port=0");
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
     * Starts {@code program} on {@code profile} and waits up to {@code portWait} for its port file. Throws {@link
     * BrowserException.Reason#NOT_FOUND} when the program does not start, {@code EXITED} when it ends first, {@code
     * BLOCKED_BY_POLICY} when it says remote debugging is off, {@code NO_PORT_FILE} when the file never comes (the
     * process is ended then). Blocks; not on the FX thread.
     */
    static ChromiumProcess start(String program, Path profile, Duration portWait)
            throws BrowserException, InterruptedException {
        Path portFile = profile.resolve(PORT_FILE);
        try {
            Files.createDirectories(profile);
            Files.deleteIfExists(portFile); // a crashed run's: its port is gone
        } catch (IOException e) {
            throw new BrowserException(BrowserException.Reason.EXITED, "the profile folder " + profile + ": " + e, e);
        }
        Process process;
        try {
            ProcessBuilder pb = new ProcessBuilder(argv(program, profile)).redirectErrorStream(true);
            ProcessRunner.applyUserEnv(pb); // the user's locale: the pages' language is theirs
            process = pb.start();
        } catch (IOException | RuntimeException e) {
            throw new BrowserException(BrowserException.Reason.NOT_FOUND, program + ": " + e.getMessage(), e);
        }
        ProcessRegistry.track(process, ProcessLabel.of(ProcessKind.OTHER, "Browser (ADE preview)", null));
        Output output = new Output();
        Thread reader = Thread.ofVirtual().name("ade-browser-output").start(() -> output.drain(process));
        long deadline = System.nanoTime() + portWait.toNanos();
        try {
            while (true) {
                PortFile port = readPortFile(portFile);
                if (port != null) {
                    return new ChromiumProcess(process, port.browserSocket(), output);
                }
                if (blockedByPolicy(output.tail())) {
                    throw new BrowserException(BrowserException.Reason.BLOCKED_BY_POLICY, output.tail());
                }
                if (!process.isAlive()) {
                    reader.join(Duration.ofSeconds(2)); // its last words, if any
                    String tail = output.tail();
                    throw new BrowserException(
                            blockedByPolicy(tail)
                                    ? BrowserException.Reason.BLOCKED_BY_POLICY
                                    : BrowserException.Reason.EXITED,
                            program + " exited with " + process.exitValue() + (tail.isEmpty() ? "" : ":\n" + tail));
                }
                if (System.nanoTime() - deadline > 0) {
                    throw new BrowserException(
                            BrowserException.Reason.NO_PORT_FILE,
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
            ProcessRegistry.killTree(process);
            throw e;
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
    private static final class Output {
        private final ArrayDeque<String> lines = new ArrayDeque<>();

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
