package com.editora.harness;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import com.editora.Os;
import com.editora.mcp.McpBridge;
import com.editora.process.ExecSpec;
import com.editora.process.ExecTarget;
import com.editora.process.ExecTargets;
import com.editora.process.RemoteProcess;
import org.jspecify.annotations.Nullable;

/**
 * The Editora Agent's tools that run things: a shell command in the project folder, the project's tests through
 * Editora's own test runner (so the run shows in the Tests tool window), and the last run's results. Running asks
 * the user first in every mode but Plan, which leaves these tools out; before anything runs, the buffers the chat
 * edited are saved, so the command sees the agent's changes. Milestone 5 of {@code docs/agent-harness-plan.md}.
 */
final class RunTools {

    private RunTools() {}

    static List<Tool> all() {
        return List.of(runShell(), runTests(), testResults());
    }

    /** How long a command may run when the model names no timeout, and the most it may name, in seconds. */
    static final int DEFAULT_TIMEOUT_SECONDS = 120;

    static final int MAX_TIMEOUT_SECONDS = 600;

    /** How long a test run may take, in seconds, when the model names no timeout. */
    static final int DEFAULT_TEST_TIMEOUT_SECONDS = 600;

    /** How long a test command may take to start a run in the Tests window before the tool gives up, in ms. */
    static final long TEST_START_MILLIS = 30_000;

    /** Most failures a test answer lists, and most characters of one failure's message and stack trace. */
    static final int MAX_FAILURES = 30;

    static final int MAX_FAILURE_CHARS = 2_000;

    static Tool runShell() {
        return ReadTools.tool(
                "run_shell",
                "execute",
                "Run a shell command in the project folder (on its host, for an SSH, WSL or container project) and get"
                        + " its exit code and output (stdout and stderr"
                        + " together; long output keeps its start and end). For builds, scripts, git and anything"
                        + " else with a command line. To run tests prefer run_tests, which shows the run in the"
                        + " editor. The user is asked first. No input can be typed: avoid interactive commands."
                        + " Your unsaved edits are saved first.",
                List.of(
                        Tool.Param.string("command", true, "The command line, as typed in a terminal."),
                        Tool.Param.integer(
                                "timeout",
                                false,
                                "Seconds before it is stopped (default " + DEFAULT_TIMEOUT_SECONDS + ", at most "
                                        + MAX_TIMEOUT_SECONDS + ").")),
                a -> "Run: " + shorten(a.path("command").asText("").strip(), 80),
                (a, ctx) -> {
                    String command = a.path("command").asText("").strip();
                    if (command.isEmpty()) {
                        throw new Tool.Failure("\"command\" is empty.");
                    }
                    int timeout = Math.clamp(a.path("timeout").asInt(DEFAULT_TIMEOUT_SECONDS), 1, MAX_TIMEOUT_SECONDS);
                    ctx.allowAction("Run: " + shorten(command, 200), permissionKey(command), "execute");
                    String saved = ctx.saveEdits();
                    String result = run(command, ctx.root(), timeout, ctx::stopped);
                    return saved.isEmpty() ? result : saved + "\n" + result;
                });
    }

    static Tool runTests() {
        return ReadTools.tool(
                "run_tests",
                "execute",
                "Run tests with the editor's test runner and get the results: failures with their messages, stack"
                        + " traces and locations. With path and line: the test at that line (whole_class: its whole"
                        + " class); without path: all of the project's tests. The run shows in the Tests window."
                        + " The file is brought to front in the editor. The user is asked first. Your unsaved edits"
                        + " are saved first.",
                List.of(
                        Tool.Param.string("path", false, "The test file, relative to the project folder."),
                        Tool.Param.integer(
                                "line",
                                false,
                                "A 1-based line inside the test method (or the class) to run; outline gives it."),
                        Tool.Param.bool("whole_class", "Run every test in the class at that line."),
                        Tool.Param.integer(
                                "timeout",
                                false,
                                "Seconds before the run is stopped (default " + DEFAULT_TEST_TIMEOUT_SECONDS + ").")),
                a -> a.hasNonNull("path")
                        ? "Run tests: " + a.path("path").asText()
                                + (a.hasNonNull("line") ? ":" + a.get("line").asText() : "")
                        : "Run all tests",
                (a, ctx) -> {
                    McpBridge b = bridge(ctx);
                    String what;
                    String command;
                    @Nullable Path file = null;
                    int line = a.path("line").asInt(0);
                    boolean whole = a.path("whole_class").asBoolean(false);
                    if (a.hasNonNull("path") && !a.path("path").asText("").isBlank()) {
                        file = ReadTools.path(ctx, a, "path");
                        if (line < 1) {
                            throw new Tool.Failure("Give the line of the test method or class to run (outline gives"
                                    + " it), or leave out path to run all tests.");
                        }
                        command = whole ? "test.runClassAtCaret" : "test.runAtCaret";
                        what = (whole ? "the tests in the class at " : "the test at ") + ReadTools.rel(ctx, file) + ":"
                                + line;
                    } else {
                        command = "test.run";
                        what = "all tests";
                    }
                    int timeout = Math.max(1, a.path("timeout").asInt(DEFAULT_TEST_TIMEOUT_SECONDS));
                    ctx.allowAction("Run " + what, "tests", "execute");
                    String saved = ctx.saveEdits();
                    long before = b.lastTestRunStart();
                    if (!b.hasWindow()) {
                        // No window: the folder's own test runs (ADE M2, step 3), with no caret to place.
                        String refused = b.startTests(file, line, whole);
                        if (refused != null) {
                            throw new Tool.Failure(refused);
                        }
                    } else {
                        if (file != null) {
                            String failed = b.openFile(file.toString(), line, 1);
                            if (failed != null) {
                                throw new Tool.Failure(failed);
                            }
                        }
                        if (!b.executeCommand(command)) {
                            throw new Tool.Failure("The editor did not start the tests (" + command + ").");
                        }
                    }
                    long startDeadline = System.currentTimeMillis() + TEST_START_MILLIS;
                    while (b.lastTestRunStart() == before) {
                        if (ctx.stopped()) {
                            throw new Tool.Failure("Stopped by the user.");
                        }
                        if (System.currentTimeMillis() > startDeadline) {
                            throw new Tool.Failure("No test run started in the Tests window within "
                                    + TEST_START_MILLIS / 1000 + " s. There may be no build tool or no test at that"
                                    + " line, or this kind of test runs in the Run console. Run the project's test"
                                    + " command with run_shell instead.");
                        }
                        pause(250);
                    }
                    long deadline = System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(timeout);
                    McpBridge.TestSummary summary = b.testResults(false);
                    while (summary.running()) {
                        if (ctx.stopped() || System.currentTimeMillis() > deadline) {
                            if (b.hasWindow()) {
                                b.executeCommand("test.stop");
                            } else {
                                b.stopTests();
                            }
                            throw new Tool.Failure(
                                    ctx.stopped()
                                            ? "Stopped by the user."
                                            : "The tests ran longer than " + timeout + " s and were stopped.");
                        }
                        pause(500);
                        summary = b.testResults(false);
                    }
                    String text = describe(summary, ctx.root());
                    return saved.isEmpty() ? text : saved + "\n" + text;
                });
    }

    static Tool testResults() {
        return ReadTools.tool(
                "test_results",
                "read",
                "The last test run in this window (by you or the user): counts and each failure with its message,"
                        + " stack trace and location.",
                List.of(),
                a -> "Test results",
                (a, ctx) -> describe(bridge(ctx).testResults(false), ctx.root()));
    }

    // --- pure parts ---------------------------------------------------------------------------------------

    /** Shell syntax that chains or redirects: a command with any of it is allowed one call at a time. */
    private static final Pattern COMPOUND = Pattern.compile("[;&|<>`$()\\n\\\\]");

    private static final Pattern WORD = Pattern.compile("[A-Za-z0-9._:+@/=-]+");

    /**
     * Programs whose arguments are code, or that run another command: allowing one call of them for the chat
     * must not allow the next, so they are keyed by their whole command text.
     */
    private static final Pattern RUNS_CODE = Pattern.compile(
            "(?:[a-z]*sh|python[0-9.]*|py|pypy[0-9.]*|node(?:js)?|deno|bun|bunx|npx|pnpx|uvx|ruby|irb|perl[0-9.]*"
                    + "|php[0-9.]*|lua[0-9.]*|tclsh|rscript|osascript|pwsh|powershell|cmd|env|xargs|sudo|doas|su"
                    + "|nohup|time|timeout|nice|ionice|exec|eval|command|builtin|busybox|watch|parallel|find"
                    + "|awk|gawk|sed|jshell|groovy|kotlinc|scala|java|jbang|sqlite3|psql|mysql)",
            Pattern.CASE_INSENSITIVE);

    /**
     * The key "Allow for this chat" remembers for {@code command}: its program and its plain subcommand
     * ({@code git status}, {@code mvn test}), so allowing {@code git status} does not allow {@code git push}.
     * The key is never broader than that. A command whose second word is not a plain subcommand (a flag such
     * as {@code git --no-pager push} or {@code bash -c}, a path, or nothing), a program that runs code or other
     * commands (a shell, {@code python}, {@code node}, {@code env}, {@code sudo}, …), and a command that chains,
     * pipes, redirects or substitutes all get a key of their whole text, so allowing one allows only it again.
     * Pure.
     */
    static String permissionKey(String command) {
        String c = command.strip();
        String whole = "shell=" + c;
        if (COMPOUND.matcher(c).find()) {
            return whole;
        }
        String[] words = c.split("\\s+");
        if (words.length < 2 || runsCode(words[0])) {
            return whole;
        }
        String sub = words[1];
        if (sub.startsWith("-") || !WORD.matcher(sub).matches() || sub.contains("/") || sub.contains("=")) {
            return whole;
        }
        return "shell:" + words[0] + " " + sub;
    }

    /** Whether {@code program} (a name or path, maybe with a Windows extension) runs code or other commands. */
    private static boolean runsCode(String program) {
        String name = program.substring(Math.max(program.lastIndexOf('/'), program.lastIndexOf('\\')) + 1);
        name = name.replaceFirst("(?i)\\.(exe|cmd|bat|com|ps1)$", "");
        return RUNS_CODE.matcher(name).matches();
    }

    /** {@code s} cut to {@code max} characters, ending with "…" when cut. Pure. */
    static String shorten(String s, int max) {
        String one = s.replaceAll("\\s+", " ");
        return one.length() <= max ? one : one.substring(0, max - 1) + "…";
    }

    /** A test summary as the model reads it: the counts, then each failure. Paths are made project-relative. */
    static String describe(McpBridge.TestSummary s, Path root) {
        if (!s.ran()) {
            return "No tests have run in this window yet.";
        }
        StringBuilder sb = new StringBuilder();
        sb.append(s.running() ? "Tests still running: " : "Tests: ")
                .append(s.total())
                .append(" run, ")
                .append(s.passed())
                .append(" passed, ")
                .append(s.failed())
                .append(" failed, ")
                .append(s.errored())
                .append(" errored, ")
                .append(s.skipped())
                .append(" skipped");
        if (!s.running()) {
            sb.append(" (exit code ").append(s.exitCode()).append(')');
        }
        sb.append(".\n");
        int listed = 0;
        int problems = 0;
        for (McpBridge.TestCase t : s.tests()) {
            String status = t.status().toUpperCase(Locale.ROOT);
            if (!status.equals("FAILED") && !status.equals("ERROR") && !status.equals("ERRORED")) {
                continue;
            }
            problems++;
            if (listed >= MAX_FAILURES) {
                continue;
            }
            listed++;
            sb.append('\n').append(status).append(": ");
            if (!t.suite().isBlank()) {
                sb.append(t.suite()).append(" > ");
            }
            sb.append(t.name());
            if (!t.file().isBlank()) {
                sb.append(" (").append(relative(root, t.file()));
                if (t.line() > 0) {
                    sb.append(':').append(t.line());
                }
                sb.append(')');
            }
            sb.append('\n');
            String detail = (t.message().strip() + "\n" + t.stackTrace().strip()).strip();
            if (!detail.isEmpty()) {
                sb.append(indent(clip(detail, MAX_FAILURE_CHARS))).append('\n');
            }
        }
        if (problems > listed) {
            sb.append("\n…and ").append(problems - listed).append(" more failures.\n");
        }
        if (problems == 0 && s.failed() + s.errored() > 0 && !s.running()) {
            sb.append("The failures carry no detail here; see the Tests window or rerun one test.\n");
        }
        return sb.toString().strip();
    }

    /** {@code s} cut to {@code max} characters, line breaks kept. */
    private static String clip(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max) + "\n…";
    }

    /** {@code path} relative to {@code root} when inside it, else as given. */
    private static String relative(Path root, String path) {
        return ProjectPaths.relativeOr(root, path);
    }

    private static String indent(String s) {
        return "  " + s.replace("\n", "\n  ");
    }

    // --- running a command --------------------------------------------------------------------------------

    /** Most characters of a command's output kept from its start, and from its end. */
    static final int HEAD_CHARS = 4_000;

    static final int TAIL_CHARS = 16_000;

    /** A command's output, bounded: its start and its end, with a note of how much was cut between. */
    static final class CappedOutput {
        private final int head;
        private final int tail;
        private final StringBuilder start = new StringBuilder();
        private final StringBuilder end = new StringBuilder();
        private long cut;

        CappedOutput(int head, int tail) {
            this.head = head;
            this.tail = tail;
        }

        synchronized void append(CharSequence s) {
            int i = 0;
            if (start.length() < head) {
                int take = Math.min(head - start.length(), s.length());
                start.append(s, 0, take);
                i = take;
            }
            if (i < s.length()) {
                end.append(s, i, s.length());
                if (end.length() > tail) {
                    int drop = end.length() - tail;
                    cut += drop;
                    end.delete(0, drop);
                }
            }
        }

        @Override
        public synchronized String toString() {
            if (cut == 0) {
                return start.toString() + end;
            }
            return start + "\n…[" + cut + " characters cut]…\n" + end;
        }
    }

    /** Whether to give up waiting (the user pressed Stop). */
    interface Stop {
        boolean now();
    }

    /**
     * Runs {@code command} through the platform's shell in {@code folder}, input closed, until it ends, {@code
     * timeout} seconds pass or {@code stop} says so (then its whole process tree is killed). Returns its exit code
     * and bounded output.
     */
    static String run(String command, Path folder, int timeoutSeconds, Stop stop) throws Tool.Failure {
        return run(command, folder, timeoutSeconds, stop, ExecTargets.forPath(folder));
    }

    /** What every command gets on top of the user's environment: no colours, no pager, no password prompt. */
    static final Map<String, String> PLAIN_OUTPUT =
            Map.of("TERM", "dumb", "NO_COLOR", "1", "PAGER", "cat", "GIT_PAGER", "cat", "GIT_TERMINAL_PROMPT", "0");

    /**
     * As {@link #run(String, Path, int, Stop)} on {@code target}: this machine (bash, sh or cmd, the user's own
     * environment), or the host, WSL distribution or container that owns the folder ({@code sh -c} there, its
     * standard error joined to its output). Stop or the timeout ends the whole process tree, on the target too.
     */
    static String run(String command, Path folder, int timeoutSeconds, Stop stop, ExecTarget target)
            throws Tool.Failure {
        long started = System.nanoTime();
        Process p;
        try {
            p = target.isLocal() ? startHere(command, folder) : startOn(target, command, folder);
            p.getOutputStream().close();
        } catch (IOException e) {
            throw new Tool.Failure("Could not start the command" + (target.isLocal() ? "" : " on " + target.id()) + ": "
                    + e.getMessage());
        }
        CappedOutput output = new CappedOutput(HEAD_CHARS, TAIL_CHARS);
        Thread reader =
                Thread.ofVirtual().name("editora-agent-shell-output").start(() -> drain(p.getInputStream(), output));
        String ending = null;
        try {
            long deadline = started + TimeUnit.SECONDS.toNanos(timeoutSeconds);
            while (!p.waitFor(200, TimeUnit.MILLISECONDS)) {
                if (stop.now()) {
                    ending = "Stopped by the user.";
                    break;
                }
                if (System.nanoTime() > deadline) {
                    ending = "Stopped after " + timeoutSeconds + " s (the timeout).";
                    break;
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            ending = "Stopped by the user.";
        }
        if (ending != null) {
            kill(p);
        }
        try {
            reader.join(2_000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        double seconds = (System.nanoTime() - started) / 1e9;
        String out = output.toString().strip();
        StringBuilder sb = new StringBuilder();
        if (ending != null) {
            sb.append(ending);
        } else if (p instanceof RemoteProcess remote && remote.connectionLost()) {
            sb.append("The connection to ")
                    .append(remote.targetId())
                    .append(" was lost; the command may not have" + " finished");
        } else {
            sb.append("Exit code ").append(p.exitValue());
        }
        if (!target.isLocal()) {
            sb.append(" on ").append(target.id());
        }
        sb.append(String.format(Locale.ROOT, " (%.1f s)", seconds));
        sb.append(out.isEmpty() ? "\n(no output)" : "\n" + out);
        return sb.toString();
    }

    private static Process startHere(String command, Path folder) throws IOException {
        ProcessBuilder pb = new ProcessBuilder(shellArgv(command))
                .directory(folder.toFile())
                .redirectErrorStream(true);
        // The user's own environment, as their terminal has it: the augmented PATH, their locale.
        com.editora.process.ProcessRunner.applyUserEnv(pb);
        pb.environment().putAll(PLAIN_OUTPUT);
        return pb.start();
    }

    private static Process startOn(ExecTarget target, String command, Path folder) throws IOException {
        if (!target.isAvailable()) {
            throw new IOException("not connected");
        }
        return target.start(ExecSpec.of(remoteArgv(command), folder, PLAIN_OUTPUT, ExecSpec.Locale.USER));
    }

    /**
     * The argv that runs {@code command} on a remote target: its POSIX {@code sh}, standard error joined to standard
     * output first (a remote process has two streams, and the model reads them as one, in order). Pure.
     */
    static List<String> remoteArgv(String command) {
        return List.of("sh", "-c", "exec 2>&1\n" + command);
    }

    /** The argv that runs {@code command} through the platform's shell: cmd on Windows, else bash or sh. */
    static List<String> shellArgv(String command) {
        List<String> argv = new ArrayList<>();
        if (Os.isWindows()) {
            argv.add("cmd.exe");
            argv.add("/d");
            argv.add("/s");
            argv.add("/c");
        } else {
            argv.add(Files.isExecutable(Path.of("/bin/bash")) ? "/bin/bash" : "/bin/sh");
            argv.add("-c");
        }
        argv.add(command);
        return argv;
    }

    private static void drain(InputStream in, CappedOutput out) {
        char[] buf = new char[8192];
        try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            int n;
            while ((n = r.read(buf)) > 0) {
                out.append(java.nio.CharBuffer.wrap(buf, 0, n));
            }
        } catch (IOException e) {
            // the process was killed, or its output closed: what was read is kept
        }
    }

    private static void kill(Process p) {
        if (p instanceof RemoteProcess remote) {
            remote.signalTree(true); // its process group on the target: a remote pid means nothing here
        } else {
            p.descendants().forEach(ProcessHandle::destroyForcibly);
        }
        p.destroyForcibly();
        try {
            p.waitFor(2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void pause(long millis) throws Tool.Failure {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Tool.Failure("Stopped by the user.");
        }
    }

    private static McpBridge bridge(Tool.Context ctx) throws Tool.Failure {
        McpBridge b = ctx.bridge();
        if (b == null) {
            throw new Tool.Failure("The editor is not reachable from here.");
        }
        return b;
    }
}
