package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.regex.Pattern;

import javafx.event.ActionEvent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.build.BuildTool;
import com.editora.config.RunConfiguration;
import com.editora.config.Settings;
import com.editora.editor.EditorBuffer;
import com.editora.process.ProcessRunner;
import com.editora.run.JavaLaunchInfo;
import com.editora.run.JavaLaunchPlan;
import com.editora.run.JavaMainClass;
import com.editora.run.RunService;
import com.editora.run.StackTraceLinks;
import com.editora.terminal.ProgramRun;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What {@link RunCoordinator} launches for each way of pressing Run — the active file, a main class through
 * jdtls or through Maven's classpath, a saved configuration — and what it says when it launches nothing.
 * No JDK is started: a {@code /bin/sh} script stands in for {@code java} and prints the command line it was
 * given, which is what the console then shows.
 */
@Tag("fx")
@DisabledOnOs(OS.WINDOWS) // the stand-in java and the script fixtures are /bin/sh scripts
class RunCoordinatorFlowsFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @TempDir
    Path project;

    /** A folder outside the project, for a script that belongs to no project. */
    @TempDir
    Path outside;

    /** Status messages and run-state changes, in order. */
    private final List<String> log = new ArrayList<>();

    private final class Host extends CoordinatorHostStub {
        final Settings settings = new Settings();
        final List<EditorBuffer> buffers = new ArrayList<>();
        volatile EditorBuffer active;
        volatile String promptAnswer;
        volatile String promptInitial;

        /** Where a built program is cached; null (the default) is the temporary folder. */
        volatile Path configDir;

        @Override
        public Settings settings() {
            return settings;
        }

        @Override
        public Path configDir() {
            return configDir;
        }

        @Override
        public EditorBuffer activeBuffer() {
            return active;
        }

        @Override
        public void forEachBuffer(Consumer<EditorBuffer> action) {
            new ArrayList<>(buffers).forEach(action);
        }

        @Override
        public void setStatus(String message) {
            record("status:" + message);
        }

        @Override
        public void promptText(String title, String label, String initial, Consumer<String> onAccept) {
            promptInitial = initial;
            onAccept.accept(promptAnswer);
        }
    }

    private final class Ops implements RunCoordinator.Ops {
        boolean jdtls;
        boolean maven;
        boolean gradle;
        boolean saveOk = true;
        Path javaRoot;
        List<JavaMainClass> mainClasses = List.of();
        JavaLaunchInfo launchInfo;
        List<String> mavenClasspath;
        List<RunConfiguration> configurations = List.of();
        String selected = "";
        final Map<String, String> programArgs = new LinkedHashMap<>();
        final List<String> edited = new ArrayList<>();
        final List<String> gradleRuns = new ArrayList<>();
        final List<String> saved = new ArrayList<>();
        final List<String> mavenJdks = new ArrayList<>();
        final List<String> urls = new ArrayList<>();
        int toolWindowOpened;
        final List<String> terminalRuns = new ArrayList<>();
        IntConsumer terminalExit;

        @Override
        public void openToolWindow() {
            toolWindowOpened++;
        }

        @Override
        public ProgramRun runInTerminal(
                String title, Path dir, List<String> command, Map<String, String> env, IntConsumer onExit) {
            terminalRuns.add(title + " | " + dir.getFileName() + " | " + command.getLast() + " | " + env.keySet());
            terminalRunning = true;
            terminalExit = code -> {
                terminalRunning = false;
                onExit.accept(code);
            };
            return new ProgramRun() {
                @Override
                public long pid() {
                    return 42;
                }

                @Override
                public boolean isRunning() {
                    return terminalRunning;
                }

                @Override
                public void stop() {
                    terminalStops++;
                    terminalExit.accept(-1);
                }
            };
        }

        volatile boolean terminalRunning;
        int terminalStops;

        @Override
        public void onRunStateChanged() {
            record("state");
        }

        @Override
        public void editConfiguration(String name) {
            edited.add(name);
        }

        @Override
        public boolean saveBuffer(EditorBuffer b) {
            saved.add(String.valueOf(b.getPath() == null ? null : b.getPath().getFileName()));
            if (saveOk) {
                b.markClean();
            }
            return saveOk;
        }

        @Override
        public String programArgs(Path path) {
            return programArgs.getOrDefault(path.getFileName().toString(), "");
        }

        @Override
        public void setProgramArgs(Path path, String args) {
            programArgs.put(path.getFileName().toString(), args);
        }

        @Override
        public void openLink(StackTraceLinks.Link link) {}

        @Override
        public void openUrl(String url) {
            urls.add(url);
        }

        @Override
        public Path javaProjectRoot(Path file) {
            return javaRoot;
        }

        @Override
        public Path projectRoot() {
            return project;
        }

        @Override
        public boolean javaLaunchAvailable() {
            return jdtls;
        }

        @Override
        public List<RunConfiguration> runConfigurations() {
            return configurations;
        }

        @Override
        public String selectedRunConfigName() {
            return selected;
        }

        @Override
        public void resolveJavaMainClasses(Path routingFile, Consumer<List<JavaMainClass>> cb) {
            cb.accept(mainClasses);
        }

        @Override
        public void resolveJavaLaunch(Path routingFile, JavaMainClass mainClass, Consumer<JavaLaunchInfo> cb) {
            cb.accept(launchInfo);
        }

        @Override
        public boolean mavenProjectAt(Path r) {
            return maven;
        }

        @Override
        public boolean gradleProjectAt(Path r) {
            return gradle;
        }

        @Override
        public void resolveMavenClasspath(Path r, Consumer<List<String>> cb) {
            cb.accept(mavenClasspath);
        }

        @Override
        public void resolveMavenClasspath(Path r, String jdkHome, Consumer<List<String>> cb) {
            mavenJdks.add(jdkHome);
            cb.accept(mavenClasspath);
        }

        @Override
        public void runGradleRunTask(Path r) {
            gradleRuns.add(r.toString());
        }

        /** Which tool's executable was asked for, from which root ({@code maven@proj}). */
        final List<String> buildExecutables = new ArrayList<>();

        /** The user declined to trust the project's wrapper: the gate answers null and nothing may run. */
        boolean refuseTrust;

        @Override
        public List<String> buildExecutable(BuildTool tool, Path root) {
            buildExecutables.add(tool.id() + "@" + root.getFileName());
            return refuseTrust ? null : List.of(fakeMvn.toString());
        }

        /** What the Maven tasks tree's toggles add to a task (profiles, its reactor switch). */
        List<String> toggles = List.of();

        @Override
        public List<String> mavenToggleArgs() {
            return toggles;
        }

        final List<String> httpRuns = new ArrayList<>();

        @Override
        public boolean runHttpFile(EditorBuffer b) {
            httpRuns.add(String.valueOf(b.getPath().getFileName()));
            return true;
        }
    }

    private Host host;
    private Ops ops;
    private RunCoordinator run;
    private Path jdk;
    private String java;
    /** The stand-in build tool {@link Ops#buildExecutable} hands out: logs its argv, writes a classpath. */
    private Path fakeMvn;
    /** What the stand-in was run with, one line per run; absent when it never ran. */
    private Path mvnLog;

    private static final String PATH_SEP = System.getProperty("path.separator");

    @BeforeEach
    void setUp() throws Exception {
        jdk = project.resolve("jdk-25");
        java = standInJava(jdk, "25.0.1");
        host = new Host();
        ops = new Ops();
        ops.javaRoot = project;
        fakeMvn = standInBuildTool(project);
        mvnLog = project.resolve("mvn.log");
        run = FxTestSupport.callOnFx(() -> new RunCoordinator(host, ops));
        // A Run's plan read in place: these tests read what a command said as soon as it returns.
        // ProcessesOffFxThreadFxTest drives the real planner threads.
        run.planner = (name, task) -> task.run();
    }

    /**
     * A build tool that records its command line (and {@code JAVA_HOME}) in {@code mvn.log}, writes
     * {@code /repo/dep.jar} as the dependency classpath when asked for one, fails with Maven's wording while
     * {@code mvn.fail} exists, and dawdles while {@code mvn.slow} exists.
     */
    private static Path standInBuildTool(Path project) throws Exception {
        Path exe = project.resolve("fake-mvn");
        Files.writeString(
                exe,
                "#!/bin/sh\n"
                        + "echo \"$* JAVA_HOME=$JAVA_HOME\" >> \"" + project.resolve("mvn.log") + "\"\n"
                        + "echo \"build: $*\"\n"
                        + "if [ -f \"" + project.resolve("mvn.slow") + "\" ]; then sleep 20; fi\n"
                        + "if [ -f \"" + project.resolve("mvn.noreactor") + "\" ]; then case \" $* \" in *' -pl '*)\n"
                        + "  echo '[ERROR] Could not find the selected project in the reactor: modules/b' >&2\n"
                        + "  exit 1;; esac; fi\n"
                        + "if [ -f \"" + project.resolve("mvn.fail") + "\" ]; then\n"
                        + "  echo '[ERROR] Failed to execute goal demo:compile: boom' >&2\n"
                        + "  echo '[ERROR] -> [Help 1]' >&2\n"
                        + "  exit 1\n"
                        + "fi\n"
                        + "for a in \"$@\"; do case \"$a\" in -Dmdep.outputFile=*) printf '/repo/dep.jar' > \"${a#-Dmdep.outputFile=}\";; esac; done\n");
        Files.setPosixFilePermissions(exe, PosixFilePermissions.fromString("rwxr-xr-x"));
        return exe;
    }

    /** A {@code java} that only reports the JVM's "no such main class" error, the way an unbuilt project does. */
    private static String standInJavaWithoutClasses(Path home) throws Exception {
        Path bin = Files.createDirectories(home.resolve("bin"));
        Path exe = bin.resolve("java");
        Files.writeString(
                exe,
                "#!/bin/sh\nif [ \"$1\" = \"-version\" ]; then exit 0; fi\n"
                        + "echo 'Error: Could not find or load main class demo.App' >&2\n"
                        + "echo 'Caused by: java.lang.ClassNotFoundException: demo.App' >&2\nexit 1\n");
        Files.setPosixFilePermissions(exe, PosixFilePermissions.fromString("rwxr-xr-x"));
        return exe.toString();
    }

    private List<String> buildRuns() throws Exception {
        return Files.exists(mvnLog) ? Files.readAllLines(mvnLog) : List.of();
    }

    private static RunConfiguration javaConfigWithStep(String name, String mainClass, String beforeLaunch) {
        return new RunConfiguration(name, "java", "", mainClass, "", "", "", "", "", beforeLaunch, "");
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTestSupport.runOnFx(run::shutdown);
    }

    // --- harness --------------------------------------------------------------------------------------

    /** A JDK home whose {@code java} reports {@code version} and otherwise prints what it was asked to run. */
    private static String standInJava(Path home, String version) throws Exception {
        Path bin = Files.createDirectories(home.resolve("bin"));
        Path exe = bin.resolve("java");
        String versionLine = version == null ? "" : "echo 'openjdk version \"" + version + "\" 2099-01-01' >&2; ";
        Files.writeString(
                exe,
                "#!/bin/sh\nif [ \"$1\" = \"-version\" ]; then " + versionLine + "exit 0; fi\n"
                        + "echo \"java $*\"\necho \"JAVA_HOME=$JAVA_HOME GREETING=$GREETING\"\necho \"cwd=$(pwd)\"\n");
        Files.setPosixFilePermissions(exe, PosixFilePermissions.fromString("rwxr-xr-x"));
        return exe.toString();
    }

    private void record(String entry) {
        synchronized (log) {
            log.add(entry);
            log.notifyAll();
        }
    }

    private List<String> statuses() {
        synchronized (log) {
            return log.stream()
                    .filter(e -> e.startsWith("status:"))
                    .map(e -> e.substring("status:".length()))
                    .toList();
        }
    }

    private void clearLog() {
        synchronized (log) {
            log.clear();
        }
    }

    private void await(String what, BooleanSupplier condition) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        synchronized (log) {
            while (!condition.getAsBoolean()) {
                long remaining = deadline - System.nanoTime();
                if (remaining <= 0) {
                    throw new AssertionError(what + " never happened; log=" + log);
                }
                TimeUnit.NANOSECONDS.timedWait(log, Math.min(remaining, TimeUnit.MILLISECONDS.toNanos(50)));
            }
        }
    }

    private void awaitStatus(String message) throws Exception {
        await("status '" + message + "'", () -> log.contains("status:" + message));
        FxTestSupport.drainFx();
    }

    /** The program's output: the console without the muted command line a script run starts it with. */
    private String console() throws Exception {
        CodeArea output = FxTestSupport.field(run.panel(), "output");
        return FxTestSupport.callOnFx(() -> {
            String text = output.getText();
            boolean header = !text.isEmpty() && output.getStyleOfChar(0).contains("run-command");
            return header ? text.substring(text.indexOf('\n') + 1) : text;
        });
    }

    /** The whole console, muted notices included. */
    private String rawConsole() throws Exception {
        CodeArea output = FxTestSupport.field(run.panel(), "output");
        return FxTestSupport.callOnFx(output::getText);
    }

    private String panelStatus() throws Exception {
        Label status = FxTestSupport.field(run.panel(), "status");
        return FxTestSupport.callOnFx(status::getText);
    }

    /** A saved tab in front; waits for the editor's own scan of what is runnable in it. */
    private EditorBuffer open(String name, String source, boolean expectRunnable) throws Exception {
        Path file = project.resolve(name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, source);
        CountDownLatch scanned = new CountDownLatch(1);
        EditorBuffer b = FxTestSupport.callOnFx(() -> {
            EditorBuffer made = new EditorBuffer();
            made.setOnRunnableChanged(scanned::countDown);
            made.setPath(file);
            made.setContent(source);
            made.markClean();
            host.buffers.add(made);
            host.active = made;
            return made;
        });
        if (expectRunnable) {
            assertTrue(scanned.await(20, TimeUnit.SECONDS), "the editor never found " + name + " runnable");
            assertTrue(FxTestSupport.callOnFx(b::isRunnable));
        } else {
            // No runnable change to wait for: land the scan here, or a command waiting on it (whenRunScanned) says
            // its piece after the test has read the statuses.
            FxTestSupport.runOnFx(b::settleRunScanForTest);
        }
        return b;
    }

    private static RunConfiguration javaConfig(String name, String mainClass, String workingDir, String jdkHome) {
        return new RunConfiguration(
                name,
                "java",
                "",
                mainClass,
                "",
                "one 'two three'",
                "-Dmode=test",
                workingDir,
                "GREETING=hi",
                "",
                jdkHome);
    }

    // --- Run File ---------------------------------------------------------------------------------------

    @Test
    void runFileOnAJavaClassWithoutAMainSaysWhatRunsAsOneFile() throws Exception {
        // A library class: Run File does not run it, and says what a .java needs to run on its own rather than
        // listing Java among what it runs (smoke test 2026-11-24).
        open("Lib.java", "public class Lib {\n    int x;\n}\n", false);
        FxTestSupport.runOnFx(run::runActiveFile);

        assertEquals(List.of(tr("status.run.javaNotCompact")), statuses());
        assertFalse(FxTestSupport.callOnFx(run::consoleInUse));
    }

    @Test
    void runFileOnSomethingThatIsNotRunnableSaysSo() throws Exception {
        FxTestSupport.runOnFx(run::runActiveFile);
        open("notes.txt", "just text\n", false);
        FxTestSupport.runOnFx(run::runActiveFile);

        // It says what Run File does run, not only that this is not it.
        assertEquals(List.of(tr("status.run.notRunnable"), tr("status.run.notRunnable")), statuses());
        assertFalse(FxTestSupport.callOnFx(run::consoleInUse));
        assertEquals(tr("run.idle"), panelStatus());
    }

    @Test
    void runFileOnARequestFileSendsItsRequestsInsteadOfLaunchingJava() throws Exception {
        // It used to run `java api.http` ("Could not find or load main class"): the requests make it runnable.
        open("api.http", "### one\nGET http://127.0.0.1:1/\n", false);
        FxTestSupport.runOnFx(run::runActiveFile);
        FxTestSupport.runOnFx(run::runActiveFileWithArgs);

        assertEquals(List.of("api.http", "api.http"), ops.httpRuns);
        assertEquals(0, ops.toolWindowOpened, "nothing was launched in the Run console");
        assertFalse(FxTestSupport.callOnFx(run::consoleInUse));
    }

    @Test
    void aShellScriptRunsWithItsRememberedArgumentsAndRerunRepeatsIt() throws Exception {
        open("hello.sh", "#!/bin/sh\necho \"hello $1 from $(basename \"$(pwd)\")\"\nexit 4\n", true);
        ops.programArgs.put("hello.sh", "world");

        FxTestSupport.runOnFx(run::runActiveFile);
        awaitStatus(tr("status.run.exit", 4));

        assertEquals("hello world from " + project.getFileName() + "\n", console());
        assertEquals(tr("run.exited", 4), panelStatus());
        assertTrue(
                statuses().contains(tr("status.run.started", "hello.sh")),
                statuses().toString());
        assertEquals(project, run.lastRunDir());
        assertTrue(FxTestSupport.callOnFx(run::consoleInUse), "the output stays to be read after the exit");
        assertFalse(FxTestSupport.callOnFx(run::isRunning));

        clearLog();
        host.active = null; // Rerun does not depend on the tab in front
        FxTestSupport.runOnFx(run::rerunLast);
        awaitStatus(tr("status.run.exit", 4));
        assertEquals("hello world from " + project.getFileName() + "\n", console());
    }

    private void awaitConsole(String text) throws Exception {
        await("console containing '" + text + "'", () -> {
            try {
                return console().contains(text);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
    }

    private void type(String line) throws Exception {
        TextField input = FxTestSupport.field(run.panel(), "input");
        FxTestSupport.runOnFx(() -> {
            input.setText(line);
            input.fireEvent(new ActionEvent());
        });
    }

    @Test
    void theShebangsInterpreterAndFlagsAreHonoured() throws Exception {
        // It always ran `bash <file>`: the -e here was dropped and the script went on past `false`.
        open("strict.sh", "#!/usr/bin/env -S bash -e\nfalse\necho AFTER\n", true);

        FxTestSupport.runOnFx(run::runActiveFile);
        awaitStatus(tr("status.run.exit", 1));

        assertEquals("", console());
        assertTrue(panelStatus().contains(tr("run.exited", 1)), panelStatus());
    }

    @Test
    void aShShebangRunsShAndAZshFileRunsZsh() throws Exception {
        // Ask /bin/sh itself: on macOS it is its own binary but runs bash 3.2 in sh mode, so BASH_VERSION is set
        // and there is nothing to tell apart; the file name alone does not show that.
        Process probe = new ProcessBuilder("/bin/sh", "-c", "echo \"${BASH_VERSION:-not bash}\"")
                .redirectErrorStream(true)
                .start();
        String shSays = new String(probe.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        probe.waitFor();
        Assumptions.assumeTrue("not bash\n".equals(shSays), "/bin/sh is bash here: nothing to tell apart");
        open("posix.sh", "#!/bin/sh\necho \"${BASH_VERSION:-not bash}\"\n", true);
        FxTestSupport.runOnFx(run::runActiveFile);
        awaitStatus(tr("status.run.ok"));
        assertEquals("not bash\n", console());

        // No shebang in a .zsh: zsh, whether or not it is installed (then the launch names it).
        clearLog();
        open("prompt.zsh", "echo \"zsh ${ZSH_VERSION:+yes}\"\n", true);
        FxTestSupport.runOnFx(run::runActiveFile);
        await(
                "the run to end",
                () -> statuses().stream()
                        .anyMatch(m -> m.startsWith(tr("status.run.ok"))
                                || m.startsWith(tr("status.run.failed", "").strip())));
        FxTestSupport.drainFx();
        assertTrue(console().equals("zsh yes\n") || panelStatus().contains("zsh"), panelStatus() + " / " + console());
    }

    @Test
    void readPromptsShowAndEndInputFinishesAReadLoop() throws Exception {
        Assumptions.assumeTrue(
                new ProcessBuilder("bash", "-c", "exit 0").start().waitFor() == 0, "needs bash");
        open(
                "ask.sh",
                "#!/usr/bin/env bash\nread -r -p \"Your name: \" n\necho \"hi [$n]\"\n"
                        + "while read -r l; do echo \"got [$l]\"; done\necho \"loop ended\"\n",
                true);

        FxTestSupport.runOnFx(run::runActiveFile);
        awaitConsole("Your name: "); // bash prints nothing for read -p on a pipe: the user saw an empty console
        type("Bob");
        awaitConsole("hi [Bob]");
        type("x");
        awaitConsole("got [x]");
        assertTrue(FxTestSupport.callOnFx(run::isRunning), "the loop waits for more input");

        FxTestSupport.runOnFx(run::endInput); // what End Input and Ctrl+D on an empty line do
        awaitStatus(tr("status.run.ok"));
        assertTrue(console().endsWith("loop ended\n"), console());
        TextField input = FxTestSupport.field(run.panel(), "input");
        assertTrue(FxTestSupport.callOnFx(input::isDisabled));
    }

    @Test
    void theRunWindowSaysWhichRuntimeTheProgramRunsUnder() throws Exception {
        Process ask = new ProcessBuilder(
                        "bash", "-c", "echo \"${BASH_VERSINFO[0]}.${BASH_VERSINFO[1]}.${BASH_VERSINFO[2]}\"")
                .redirectErrorStream(true)
                .start();
        String bashVersion = new String(ask.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
        Assumptions.assumeTrue(ask.waitFor() == 0, "needs bash");
        open("which.sh", "#!/usr/bin/env bash\necho hi\n", true);

        FxTestSupport.runOnFx(run::runActiveFile);
        awaitRuntimeChip("Bash " + bashVersion);
        awaitStatus(tr("status.run.ok"));
        assertEquals("Bash " + bashVersion, runtimeChip(), "the chip stays after the program exits");

        // A runtime it cannot ask (a plain sh) shows no chip — never the previous run's.
        clearLog();
        open("plain.sh", "#!/bin/sh\necho hi\n", true);
        FxTestSupport.runOnFx(run::runActiveFile);
        awaitStatus(tr("status.run.ok"));
        assertEquals("", runtimeChip());
    }

    /** Polls outside the log's lock: the chip is read on the FX thread, which takes that lock to log. */
    private void awaitRuntimeChip(String expected) throws Exception {
        if (!PulseChecks.holdsWithin(() -> expected.equals(runtimeChip()), Duration.ofSeconds(30))) {
            throw new AssertionError("runtime chip never said '" + expected + "', it says '" + runtimeChip() + "'");
        }
    }

    private String runtimeChip() {
        try {
            return FxTestSupport.callOnFx(run.panel()::runtimeText);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void ctrlDOnAnEmptyInputLineEndsTheInput() throws Exception {
        open("cat.sh", "#!/bin/sh\ncat\necho \"cat done\"\n", true);
        FxTestSupport.runOnFx(run::runActiveFile);
        // The program starts off the FX thread (PERF-01): its input opens once it has.
        TextField field = FxTestSupport.field(run.panel(), "input");
        await("the program to start", () -> {
            try {
                return FxTestSupport.callOnFx(() -> run.isRunning() && !field.isDisabled());
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        type("one");
        awaitConsole("one\none\n"); // the echo of what was typed, then cat's copy
        TextField input = FxTestSupport.field(run.panel(), "input");
        FxTestSupport.runOnFx(() ->
                input.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.D, false, true, false, false)));
        awaitStatus(tr("status.run.ok"));
        assertTrue(console().endsWith("cat done\n"), console());
    }

    @Test
    void anUnclosedQuoteInTheArgumentsRunsNothingAndSaysWhy() throws Exception {
        open("args.sh", "#!/bin/sh\nfor a in \"$@\"; do echo \"[$a]\"; done\n", true);
        ops.programArgs.put("args.sh", "O'Brien tail");
        FxTestSupport.runOnFx(run::runActiveFile);
        FxTestSupport.drainFx();
        assertTrue(
                statuses().contains(tr("status.run.argsUnclosedQuote", "'")),
                statuses().toString());
        assertFalse(FxTestSupport.callOnFx(run::isRunning));

        clearLog();
        ops.programArgs.put("args.sh", "O\\'Brien tail\\ x \"say \\\"hi\\\"\"");
        FxTestSupport.runOnFx(run::runActiveFile);
        awaitStatus(tr("status.run.ok"));
        assertEquals("[O'Brien]\n[tail x]\n[say \"hi\"]\n", console());
    }

    @Test
    void aShellConfigurationsInterpreterOverridesTheShebang() throws Exception {
        Files.createDirectories(project.resolve("sub"));
        Files.writeString(project.resolve("sub/cfg.sh"), "#!/bin/sh\nfalse\necho \"AFTER in $(basename \"$PWD\")\"\n");
        RunConfiguration cfg =
                new RunConfiguration("Strict", "shell", "cfg.sh", "", "", "", "", "sub", "", "", "", "bash", "-e");

        FxTestSupport.runOnFx(() -> run.runConfig(cfg));
        awaitStatus(tr("status.run.exit", 1));
        assertEquals("", console(), "bash -e from the configuration stopped at `false`");

        // Without the override the shebang's plain sh runs on; the relative directory is under the project.
        clearLog();
        RunConfiguration plain = new RunConfiguration("Plain", "shell", "cfg.sh", "", "", "", "", "sub", "", "", "");
        FxTestSupport.runOnFx(() -> run.runConfig(plain));
        awaitStatus(tr("status.run.ok"));
        assertEquals("AFTER in sub\n", console());
    }

    /**
     * A {@code go} that, asked to {@code build -o OUT x} (or {@code test -c -o OUT .}), records the request and the
     * folder it was made in and writes a program printing its arguments, its folder and {@code MODE}; it fails as a
     * compiler does while {@code go.fail} exists.
     */
    private Path standInGo() throws Exception {
        Path exe = outside.resolve("fake-go");
        Files.writeString(
                exe,
                "#!/bin/sh\n"
                        + "out=; prev=; last=\n"
                        + "for a in \"$@\"; do [ \"$prev\" = -o ] && out=\"$a\"; prev=\"$a\"; last=\"$a\"; done\n"
                        + "echo \"$1 $last in $(basename \"$PWD\")\" >> \"" + outside.resolve("go.log") + "\"\n"
                        + "if [ -f \"" + outside.resolve("go.fail") + "\" ]; then\n"
                        + "  echo './hello.go:3:1: error: boom' >&2\n  exit 1\nfi\n"
                        + "printf '#!/bin/sh\\necho \"hello $* in $(basename \"$PWD\") MODE=$MODE\"\\n' > \"$out\"\n"
                        + "chmod +x \"$out\"\n");
        Files.setPosixFilePermissions(exe, PosixFilePermissions.fromString("rwxr-xr-x"));
        return exe;
    }

    /**
     * A Go configuration: Run had no way to start a Go file. The file is built first (in its folder, by the
     * {@code go} of Settings), and the program that made runs with the configuration's arguments and variables —
     * in the file's folder, or the configuration's own. Rerun builds again; a build that fails runs nothing.
     */
    @Test
    void aGoConfigurationBuildsItsFileAndRunsTheProgramThatMade() throws Exception {
        host.configDir = outside.resolve("config");
        host.settings.setGoCommand(standInGo().toString());
        Files.createDirectories(project.resolve("cmd"));
        Files.createDirectories(project.resolve("data"));
        Files.writeString(project.resolve("cmd/hello.go"), "package main\n\nfunc main() {}\n");
        Path goLog = outside.resolve("go.log");
        RunConfiguration cfg = new RunConfiguration(
                "Hello", "go", "cmd/hello.go", "", "", "one 'two three'", "", "", "MODE=dev", "", "");

        FxTestSupport.runOnFx(() -> run.runConfig(cfg));
        awaitStatus(tr("status.run.ok"));
        assertEquals("hello one two three in cmd MODE=dev\n", console(), "in the file's folder, as Debug File");
        assertEquals(List.of("build hello.go in cmd"), Files.readAllLines(goLog));
        assertTrue(
                statuses().contains(tr("status.run.compiledBuild", "hello.go")),
                statuses().toString());
        try (var built = Files.list(outside.resolve("config/cache/native-run"))) {
            assertEquals(1, built.count(), "the program is built into the cache, not beside the source");
        }

        // Its own working directory is the program's; the package is still built where it is.
        clearLog();
        RunConfiguration inData =
                new RunConfiguration("Hello", "go", "cmd/hello.go", "", "", "", "", "data", "", "", "");
        FxTestSupport.runOnFx(() -> run.runConfig(inData));
        awaitStatus(tr("status.run.ok"));
        assertEquals("hello  in data MODE=\n", console());
        assertEquals(List.of("build hello.go in cmd", "build hello.go in cmd"), Files.readAllLines(goLog));

        // Rerun builds the file again rather than starting the old program.
        clearLog();
        FxTestSupport.runOnFx(run::rerunLast);
        awaitStatus(tr("status.run.ok"));
        assertEquals(3, Files.readAllLines(goLog).size());
        assertEquals("hello  in data MODE=\n", console());

        // A build that fails says why, and starts nothing.
        Files.createFile(outside.resolve("go.fail"));
        clearLog();
        FxTestSupport.runOnFx(() -> run.runConfig(cfg));
        awaitStatus(tr("status.run.compiledBuildFailed", "hello.go", "./hello.go:3:1: error: boom"));
        assertFalse(FxTestSupport.callOnFx(run::isRunning));
        assertTrue(rawConsole().contains("./hello.go:3:1: error: boom"), rawConsole());
        assertFalse(statuses().contains(tr("status.run.ok")), statuses().toString());
    }

    /**
     * Run File on a Go file: Debug File could start one but Run File said it was not runnable. It is built as a Go
     * configuration is — by the {@code go} of Settings, into the cache — and the program runs in the file's folder
     * with the file's own arguments; Rerun builds it again.
     */
    @Test
    void runFileBuildsAGoFileAndRunsItsProgram() throws Exception {
        host.configDir = outside.resolve("config");
        host.settings.setGoCommand(standInGo().toString());
        ops.programArgs.put("hello.go", "one 'two three'");
        open("cmd/hello.go", "package main\n\nfunc main() {}\n", true);

        FxTestSupport.runOnFx(run::runActiveFile);
        awaitStatus(tr("status.run.ok"));
        assertEquals("hello one two three in cmd MODE=\n", console());
        assertEquals(List.of("build hello.go in cmd"), Files.readAllLines(outside.resolve("go.log")));
        assertTrue(
                statuses().contains(tr("status.run.compiledBuild", "hello.go")),
                statuses().toString());
        assertEquals(List.of(), ops.edited, "no configuration form opens for a file");

        clearLog();
        FxTestSupport.runOnFx(run::rerunLast);
        awaitStatus(tr("status.run.ok"));
        assertEquals(2, Files.readAllLines(outside.resolve("go.log")).size(), "Rerun builds it again");
    }

    /** A stand-in for a Dart SDK tool ({@code dart}, {@code flutter}): says what it was run with, and where. */
    private Path standInDartTool(String name) throws Exception {
        Path exe = outside.resolve(name);
        Files.writeString(exe, "#!/bin/sh\necho \"" + name + " $* in $(basename \"$PWD\")\"\n");
        Files.setPosixFilePermissions(exe, PosixFilePermissions.fromString("rwxr-xr-x"));
        return exe;
    }

    /**
     * Run File on a Dart program runs {@code dart run} in its package's folder with its arguments; on a Flutter app's
     * file, {@code flutter run} on the device Settings names, the file as the app names it.
     */
    @Test
    void runFileRunsADartProgramUnderDartRunAndAFlutterAppUnderFlutterRun() throws Exception {
        Path dart = standInDartTool("dart");
        Path flutter = standInDartTool("flutter");
        host.settings.setDartDebugPath(dart.toString());
        host.settings.setFlutterDebugPath(flutter.toString());
        host.settings.setFlutterDevice("chrome");
        Files.createDirectories(project.resolve("cli"));
        Files.writeString(project.resolve("cli/pubspec.yaml"), "name: cli\n");
        ops.programArgs.put("main.dart", "one 'two three'");
        open("cli/bin/main.dart", "void main(List<String> args) {}\n", true);
        FxTestSupport.runOnFx(run::runActiveFile);
        awaitStatus(tr("status.run.ok"));
        assertEquals(
                "dart run " + project.resolve("cli/bin/main.dart").toAbsolutePath() + " one two three in cli\n",
                console());

        clearLog();
        Files.createDirectories(project.resolve("app"));
        Files.writeString(
                project.resolve("app/pubspec.yaml"), "name: app\ndependencies:\n  flutter:\n    sdk: flutter\n");
        ops.programArgs.put("main.dart", "");
        open("app/lib/main.dart", "void main() {}\n", true);
        FxTestSupport.runOnFx(run::runActiveFile);
        awaitStatus(tr("status.run.ok"));
        assertEquals("flutter run -d chrome -t lib/main.dart in app\n", console());
    }

    /**
     * Run File on a lone C file (adl's {@code samples/debug/c/tally.c}): compiled by {@code cc} as Debug File
     * compiles it, then run in the Run console with its output and exit code. A file without {@code main} is not
     * runnable at all.
     */
    @Test
    void runFileCompilesALoneCFileAndRunsIt() throws Exception {
        Assumptions.assumeTrue(
                ProcessRunner.resolveExecutable(List.of("cc")).get(0).contains("/"), "needs a C compiler");
        host.configDir = outside.resolve("config");
        open(
                "c/tally.c",
                "#include <stdio.h>\n\nint main(int argc, char **argv) {\n"
                        + "    printf(\"tally: %d\\n\", argc - 1);\n    return 3;\n}\n",
                true);
        ops.programArgs.put("tally.c", "a b");

        FxTestSupport.runOnFx(run::runActiveFile);
        awaitStatus(tr("status.run.exit", 3));
        assertEquals("tally: 2\n", console());
        assertTrue(
                statuses().contains(tr("status.run.compiledBuild", "tally.c")),
                statuses().toString());

        EditorBuffer library = open("c/lib.c", "int add(int a, int b) { return a + b; }\n", false);
        FxTestSupport.drainFx();
        assertFalse(FxTestSupport.callOnFx(library::isRunnable), "no main: nothing to run");
    }

    /**
     * A Go file of a package other than {@code main} has no program: {@code go build -o} would write the package's
     * archive and exit 0, and starting that failed with "permission denied". It is said before anything is built,
     * and the form opens at the file to change. A test file of such a package still runs its tests.
     */
    @Test
    void aGoFileThatIsNotInPackageMainIsNotBuilt() throws Exception {
        host.configDir = outside.resolve("config");
        host.settings.setGoCommand(standInGo().toString());
        Files.createDirectories(project.resolve("shelf"));
        Files.writeString(project.resolve("shelf/shelf.go"), "// Package shelf counts.\npackage shelf\n");
        Files.writeString(project.resolve("shelf/shelf_test.go"), "package shelf\n");
        RunConfiguration library =
                new RunConfiguration("Shelf", "go", "shelf/shelf.go", "", "", "", "", "", "", "", "");

        FxTestSupport.runOnFx(() -> run.runConfig(library));
        FxTestSupport.drainFx();
        assertEquals(List.of(tr("status.run.goNotMain", "shelf.go", "shelf")), statuses());
        assertEquals(List.of("Shelf"), ops.edited, "its form opens at the file");
        assertFalse(Files.exists(outside.resolve("go.log")), "nothing was built");
        assertFalse(FxTestSupport.callOnFx(run::consoleInUse), "nothing was launched");

        clearLog();
        RunConfiguration tests =
                new RunConfiguration("Shelf tests", "go", "shelf/shelf_test.go", "", "", "", "", "", "", "", "");
        FxTestSupport.runOnFx(() -> run.runConfig(tests));
        awaitStatus(tr("status.run.ok"));
        assertEquals(
                List.of("test . in shelf"),
                Files.readAllLines(outside.resolve("go.log")),
                "its package's tests are built");
    }

    /** What cannot be built is said, and its form opened where that helps: no file, no Cargo package. */
    @Test
    void aCompiledConfigurationSaysWhatItCannotBuild() throws Exception {
        RunConfiguration noFile = new RunConfiguration("Tally", "c", "", "", "", "", "", "", "", "", "");
        FxTestSupport.runOnFx(() -> run.runConfig(noFile));
        FxTestSupport.drainFx();
        assertEquals(List.of(tr("status.run.configNeedsTarget", "Tally")), statuses());
        assertEquals(List.of("Tally"), ops.edited);

        clearLog();
        RunConfiguration gone = new RunConfiguration("Gone", "cpp", "src/gone.cpp", "", "", "", "", "", "", "", "");
        FxTestSupport.runOnFx(() -> run.runConfig(gone));
        FxTestSupport.drainFx();
        assertEquals(
                List.of(tr(
                        "status.run.scriptMissing",
                        "Gone",
                        project.resolve("src/gone.cpp").toString())),
                statuses());

        clearLog();
        Files.writeString(project.resolve("loose.rs"), "fn main() {}\n");
        RunConfiguration loose = new RunConfiguration("Loose", "rust", "loose.rs", "", "", "", "", "", "", "", "");
        FxTestSupport.runOnFx(() -> run.runConfig(loose));
        FxTestSupport.drainFx();
        assertEquals(List.of(tr("status.run.rustNoPackage", "loose.rs")), statuses());

        // A Cargo package is the repository's code: declining its trust builds nothing.
        clearLog();
        Files.createDirectories(project.resolve("crate/src"));
        Files.writeString(project.resolve("crate/Cargo.toml"), "[package]\nname = \"crate\"\n");
        Files.writeString(project.resolve("crate/src/main.rs"), "fn main() {}\n");
        ops.refuseTrust = true;
        RunConfiguration crate =
                new RunConfiguration("Crate", "rust", "crate/src/main.rs", "", "", "", "", "", "", "", "");
        FxTestSupport.runOnFx(() -> run.runConfig(crate));
        FxTestSupport.drainFx();
        assertEquals(List.of("cargo@crate"), ops.buildExecutables, "Cargo's own trust question, for the package");
        assertEquals(List.of(), buildRuns(), "and nothing built after a no");
        assertFalse(FxTestSupport.callOnFx(run::consoleInUse), "nothing was launched");
    }

    @Test
    void aConfigurationThatRunsInATerminalGoesThereNotToTheConsole() throws Exception {
        Files.createDirectories(project.resolve("sub"));
        Files.writeString(project.resolve("sub/menu.sh"), "#!/bin/bash\nread -p 'Pick: ' x\n");
        RunConfiguration cfg = new RunConfiguration(
                "Menu", "shell", "menu.sh", "", "", "", "", "sub", "MODE=tty", "", "", "", "", true);

        FxTestSupport.runOnFx(() -> run.runConfig(cfg));
        awaitStatus(tr("status.run.inTerminal", "Menu"));

        assertEquals(1, ops.terminalRuns.size(), ops.terminalRuns.toString());
        String launched = ops.terminalRuns.getFirst();
        assertTrue(launched.startsWith("Menu | sub | "), launched);
        assertTrue(launched.contains("menu.sh"), launched);
        assertTrue(launched.contains("MODE"), "the configuration's own variables: " + launched);
        assertFalse(launched.contains("BASH_ENV"), "a terminal needs no read -p shim: " + launched);
        assertTrue(FxTestSupport.callOnFx(run::isRunning), "Run's Stop and its stripe see the terminal's program");
        assertEquals("", console());

        FxTestSupport.runOnFx(() -> ops.terminalExit.accept(2));
        awaitStatus(tr("status.run.exit", 2));
        assertFalse(FxTestSupport.callOnFx(run::isRunning), "and its end");

        // Run's Stop ends a program running in a terminal.
        FxTestSupport.runOnFx(() -> run.runConfig(cfg));
        awaitStatus(tr("status.run.inTerminal", "Menu"));
        FxTestSupport.runOnFx(run::stopRun);
        assertEquals(1, ops.terminalStops);
        awaitStatus(tr("status.run.stopped"));
        assertFalse(FxTestSupport.callOnFx(run::isRunning));

        // The next configuration without the flag runs in the console, as ever.
        RunConfiguration plain = new RunConfiguration("Plain", "shell", "menu.sh", "", "", "", "", "sub", "", "", "");
        Files.writeString(project.resolve("sub/menu.sh"), "#!/bin/sh\necho console\n");
        FxTestSupport.runOnFx(() -> run.runConfig(plain));
        awaitStatus(tr("status.run.ok"));
        assertEquals("console\n", console());
        assertEquals(2, ops.terminalRuns.size());
    }

    @Test
    void aShellConfigurationNamesAMissingDirectoryOrScript() throws Exception {
        RunConfiguration noDir = new RunConfiguration("NoDir", "shell", "x.sh", "", "", "", "", "nope", "", "", "");
        FxTestSupport.runOnFx(() -> run.runConfig(noDir));
        FxTestSupport.drainFx();
        assertEquals(
                List.of(tr(
                        "status.run.workingDirMissing",
                        "NoDir",
                        project.resolve("nope").toString())),
                statuses());
        assertEquals(List.of("NoDir"), ops.edited, "its form opens at what to fix");

        clearLog();
        RunConfiguration noScript =
                new RunConfiguration("NoScript", "shell", "gone.sh", "", "", "", "", "", "", "", "");
        FxTestSupport.runOnFx(() -> run.runConfig(noScript));
        FxTestSupport.drainFx();
        assertEquals(
                List.of(tr(
                        "status.run.scriptMissing",
                        "NoScript",
                        project.resolve("gone.sh").toString())),
                statuses());
        assertFalse(FxTestSupport.callOnFx(run::consoleInUse), "nothing was launched");
    }

    @Test
    void aShellConfigurationsEnvironmentExpandsInheritedVariables() throws Exception {
        Files.writeString(
                project.resolve("env.sh"), "echo \"$FOO|$GREETING\"\ncommand -v sh >/dev/null && echo found\n");
        RunConfiguration cfg = new RunConfiguration(
                "Env",
                "shell",
                "env.sh",
                "",
                "",
                "",
                "",
                "",
                "PATH=/opt/none:$PATH FOO=$HOME GREETING='$HOME'",
                "",
                "");
        FxTestSupport.runOnFx(() -> run.runConfig(cfg));
        awaitStatus(tr("status.run.ok"));
        assertEquals(System.getenv("HOME") + "|$HOME\nfound\n", console(), "PATH kept its real value after /opt/none");
    }

    @Test
    void stopIsReportedAsStoppedNotAsAnExitCode() throws Exception {
        open("wait.sh", "#!/bin/sh\necho started\nsleep 300\n", true);
        FxTestSupport.runOnFx(run::runActiveFile);
        awaitConsole("started\n");
        clearLog();
        FxTestSupport.runOnFx(run::stopRun);
        // Once from Stop itself, once from the exit (which said "Run finished (exit code 143)").
        await(
                "the stopped exit",
                () -> log.stream()
                                .filter(e -> e.equals("status:" + tr("status.run.stopped")))
                                .count()
                        >= 2);
        FxTestSupport.drainFx();
        // It said "Process finished with exit code 143", and the status bar "Run finished (exit code 143)".
        assertEquals(tr("run.stopped"), panelStatus());
        assertEquals(
                tr("status.run.stopped"),
                statuses().get(statuses().size() - 1),
                statuses().toString());
    }

    @Test
    void runWithTraceLinksEveryTracedLineToItsSource() throws Exception {
        Assumptions.assumeTrue(
                new ProcessBuilder("bash", "-c", "exit 0").start().waitFor() == 0, "needs bash");
        EditorBuffer b = open("traced.sh", "#!/usr/bin/env bash\nx=1\necho \"x is $x\"\n", true);
        FxTestSupport.runOnFx(run::runActiveFileWithTrace);
        awaitStatus(tr("status.run.ok"));
        String file = project.resolve("traced.sh").toString();
        // stdout and stderr (where the trace goes) are two pipes: compare the lines, not their interleaving.
        assertEquals(
                Set.of("+" + file + ":2: x=1", "+" + file + ":3: echo 'x is 1'", "x is 1"),
                Set.copyOf(console().lines().toList()),
                console());
        String traced =
                console().lines().filter(l -> l.contains(":3: ")).findFirst().orElseThrow();
        StackTraceLinks.Link link = StackTraceLinks.parse(traced);
        assertEquals(file, link.file());
        assertEquals(3, link.line());
        assertTrue(FxTestSupport.callOnFx(() -> run.editorMenuItems(b)).stream()
                .anyMatch(i -> i.getText().equals(tr("editmenu.runWithTrace"))));
    }

    @Test
    void runWithTraceSaysWhenItCannotTrace() throws Exception {
        open("prompt.zsh", "echo hi\n", true);
        FxTestSupport.runOnFx(run::runActiveFileWithTrace);
        assertEquals(List.of(tr("status.run.traceUnsupported", "prompt.zsh", "zsh")), statuses());
        clearLog();
        EditorBuffer notes = open("notes.txt", "x\n", false);
        FxTestSupport.runOnFx(() -> {
            notes.settleRunScanForTest(); // a scan a settled edit started since: the command would wait for it
            run.runActiveFileWithTrace();
        });
        assertEquals(List.of(tr("status.run.traceNotShell")), statuses());
        assertFalse(FxTestSupport.callOnFx(run::consoleInUse));
    }

    @Test
    void aShellRunGetsAColourTerminalType() throws Exception {
        open("term.sh", "#!/bin/sh\necho \"TERM=$TERM\"\n", true);
        FxTestSupport.runOnFx(run::runActiveFile);
        awaitStatus(tr("status.run.ok"));
        assertEquals("TERM=xterm-256color\n", console());
    }

    @Test
    void aShellConfigurationWithXInItsOptionsTracesWithLinks() throws Exception {
        Assumptions.assumeTrue(
                new ProcessBuilder("bash", "-c", "exit 0").start().waitFor() == 0, "needs bash");
        Files.writeString(project.resolve("cfg.sh"), "echo hi\n");
        RunConfiguration cfg =
                new RunConfiguration("T", "shell", "cfg.sh", "", "", "", "", "", "", "", "", "bash", "-x");
        FxTestSupport.runOnFx(() -> run.runConfig(cfg));
        awaitStatus(tr("status.run.ok"));
        assertEquals(
                Set.of("+cfg.sh:1: echo hi", "hi"), Set.copyOf(console().lines().toList()));
    }

    @Test
    void rerunSavesTheScriptItRerunsAsWellAsTheTabInFront() throws Exception {
        EditorBuffer script = open("again.sh", "#!/bin/sh\necho one\n", true);
        FxTestSupport.runOnFx(run::runActiveFile);
        awaitStatus(tr("status.run.ok"));
        FxTestSupport.runOnFx(() -> script.getFocusedArea().insertText(0, "# edited\n"));
        EditorBuffer readme = open("README.md", "# readme\n", false);
        FxTestSupport.runOnFx(() -> readme.getFocusedArea().insertText(0, "x"));
        ops.saved.clear();
        clearLog();

        FxTestSupport.runOnFx(run::rerunLast);
        awaitStatus(tr("status.run.ok"));
        assertEquals(List.of("again.sh", "README.md"), ops.saved, "it saved only README.md and ran the old again.sh");
    }

    @Test
    void aScriptConfigurationSavesItsOwnScript() throws Exception {
        EditorBuffer script = open("cfg2.sh", "#!/bin/sh\necho one\n", true);
        FxTestSupport.runOnFx(() -> script.getFocusedArea().insertText(0, "# edited\n"));
        EditorBuffer readme = open("README.md", "# readme\n", false);
        FxTestSupport.runOnFx(() -> readme.getFocusedArea().insertText(0, "x"));
        ops.saved.clear();
        RunConfiguration cfg = new RunConfiguration("C", "shell", "cfg2.sh", "", "", "", "", "", "", "", "");
        FxTestSupport.runOnFx(() -> run.runConfig(cfg));
        awaitStatus(tr("status.run.ok"));
        assertEquals(List.of("cfg2.sh", "README.md"), ops.saved, "the script first, then the tab in front");
    }

    @Test
    void theShebangsEnvUnsetAndChdirApply() throws Exception {
        Files.createDirectories(project.resolve("sub"));
        open("envopts.sh", "#!/usr/bin/env -u HOME -C sub sh\necho \"[${HOME-unset}] $(basename \"$PWD\")\"\n", true);
        FxTestSupport.runOnFx(run::runActiveFile);
        awaitStatus(tr("status.run.ok"));
        // `-u HOME` was taken for the interpreter: Run tried to start a program called HOME.
        assertEquals("[unset] sub\n", console());

        clearLog();
        open("nodir.sh", "#!/usr/bin/env -C missing sh\necho hi\n", true);
        FxTestSupport.runOnFx(run::runActiveFile);
        FxTestSupport.drainFx();
        assertEquals(
                List.of(tr(
                        "status.run.shebangDirMissing",
                        project.resolve("missing").toString())),
                statuses());
    }

    @Test
    void rerunWithNothingRunYetSaysSo() throws Exception {
        FxTestSupport.runOnFx(run::rerunLast);

        assertEquals(List.of(tr("status.run.noRerun")), statuses());
        assertEquals(0, ops.toolWindowOpened);
    }

    @Test
    void runWithArgumentsAsksForThemAndRemembersTheAnswer() throws Exception {
        open("hello.sh", "#!/bin/sh\necho \"args: $*\"\n", true);
        ops.programArgs.put("hello.sh", "old");
        host.promptAnswer = "  new 'two words'  ";

        FxTestSupport.runOnFx(run::runActiveFileWithArgs);
        awaitStatus(tr("status.run.ok"));

        assertEquals("old", host.promptInitial, "the prompt starts from the remembered arguments");
        assertEquals("new 'two words'", ops.programArgs.get("hello.sh"));
        assertEquals("args: new two words\n", console());

        clearLog();
        host.promptAnswer = null; // an empty answer clears them
        FxTestSupport.runOnFx(run::runActiveFileWithArgs);
        awaitStatus(tr("status.run.ok"));
        assertEquals("", ops.programArgs.get("hello.sh"));
        assertEquals("args: \n", console());
    }

    @Test
    void anEditedFileIsSavedBeforeItRunsAndACancelledSaveRunsNothing() throws Exception {
        EditorBuffer b = open("hello.sh", "#!/bin/sh\necho ran\n", true);
        ops.saveOk = false;
        FxTestSupport.runOnFx(() -> {
            b.getFocusedArea().insertText(b.getFocusedArea().getLength(), "echo more\n");
            run.runActiveFile();
            run.runMakeTarget(b, "all");
            run.runMakeTarget(null, "all");
        });
        FxTestSupport.drainFx();

        assertEquals(List.of("hello.sh", "hello.sh"), ops.saved);
        assertEquals(List.of(), statuses(), "nothing was started, and nothing claims otherwise");
        assertFalse(FxTestSupport.callOnFx(run::isRunning));
        assertEquals("", console());
    }

    @Test
    void aSecondRunWhileOneIsAliveIsRefusedAndStopEndsTheFirst() throws Exception {
        open("wait.sh", "#!/bin/sh\necho started\nexec sleep 300\n", true);
        Button stop = FxTestSupport.field(run.panel(), "stopButton");

        FxTestSupport.runOnFx(run::runActiveFile);
        await("the first line of output", () -> {
            try {
                return console().contains("started\n");
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        assertTrue(FxTestSupport.callOnFx(run::isRunning));
        assertFalse(FxTestSupport.callOnFx(stop::isDisabled));

        clearLog();
        FxTestSupport.runOnFx(() -> {
            run.runActiveFile();
            run.rerunLast();
            run.runMainClass();
            run.runConfig(new RunConfiguration("S", "shell", "wait.sh", "", "", "", "", "", "", "", ""));
        });
        assertEquals(
                List.of(
                        tr("status.run.busy"),
                        tr("status.run.busy"),
                        tr("status.run.needJavaFile"),
                        tr("status.run.busy")),
                statuses());

        FxTestSupport.runOnFx(stop::fire);
        awaitStatus(tr("status.run.stopped"));
        await("the process to be gone", () -> log.contains("state"));
        FxTestSupport.drainFx();
        assertFalse(FxTestSupport.callOnFx(run::isRunning));
        assertTrue(FxTestSupport.callOnFx(stop::isDisabled));
    }

    @Test
    void aLineTypedIntoTheConsoleReachesTheProgramAndIsEchoed() throws Exception {
        open("ask.sh", "#!/bin/sh\nprintf 'name? '\nread name\necho \"hi $name\"\n", true);
        TextField input = FxTestSupport.field(run.panel(), "input");
        assertTrue(FxTestSupport.callOnFx(input::isDisabled), "nothing is running to type to");

        FxTestSupport.runOnFx(run::runActiveFile);
        await("the prompt", () -> {
            try {
                return console().contains("name? ");
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        FxTestSupport.runOnFx(() -> {
            assertFalse(input.isDisabled());
            input.setText("Ada");
            input.fireEvent(new ActionEvent());
        });
        awaitStatus(tr("status.run.ok"));

        assertEquals("name? Ada\nhi Ada\n", console());
        assertEquals("", FxTestSupport.callOnFx(input::getText));

        FxTestSupport.runOnFx(run::clearConsole);
        assertEquals("", console());
    }

    @Test
    void aMakefileRunsItsDefaultGoalOrANamedTargetThroughMakeWithThatFile() throws Exception {
        // `make` itself is not started: a stand-in on the configured PATH would be needed for that. What is
        // asserted is the command the console announces before the launch succeeds or fails.
        EditorBuffer b = open("build.mk", "all:\n\techo building\n", false);
        FxTestSupport.runOnFx(() -> run.runMakeTarget(b, " "));
        await(
                "the launch to settle",
                () -> log.stream()
                        .anyMatch(e -> e.startsWith("status:")
                                && !e.equals("status:" + tr("status.run.started", "build.mk"))));
        assertTrue(
                statuses().contains(tr("status.run.started", "build.mk")),
                statuses().toString());
        assertEquals(project, run.lastRunDir());
    }

    // --- a compact Java source: the launcher is probed first --------------------------------------------

    @Test
    void aCompactSourceRunsOnTheSelectedJdkAfterItsVersionIsChecked() throws Exception {
        host.settings.setMavenJdkHome(jdk.toString());
        open("Hello.java", "void main() {\n    IO.println(\"hi\");\n}\n", true);
        ops.programArgs.put("Hello.java", "--name Ada");

        FxTestSupport.runOnFx(run::runActiveFile);
        awaitStatus(tr("status.run.ok"));

        String shown = console();
        assertTrue(shown.contains("java " + project.resolve("Hello.java") + " --name Ada\n"), shown);
        assertTrue(shown.contains("JAVA_HOME=" + jdk + " "), "the selected JDK is the program's JAVA_HOME: " + shown);
        assertTrue(shown.contains("cwd=" + project.toRealPath() + "\n"), shown);
    }

    @Test
    void aCompactSourceIsNotRunOnAJdkThatIsTooOldOrSaysNothingAboutItself() throws Exception {
        Path old = project.resolve("jdk-21");
        standInJava(old, "21.0.2");
        host.settings.setMavenJdkHome(old.toString());
        open("Hello.java", "void main() {\n}\n", true);

        FxTestSupport.runOnFx(run::runActiveFile);
        awaitStatus(tr("status.run.needJdk25", 21));
        assertEquals("", console(), "nothing was launched");

        clearLog();
        Path mute = project.resolve("jdk-mute");
        String muteJava = standInJava(mute, null);
        host.settings.setMavenJdkHome(mute.toString());
        FxTestSupport.runOnFx(run::runActiveFile);
        awaitStatus(tr("status.run.javaVersionUnreadable", muteJava));
        assertEquals("", console());
        assertFalse(FxTestSupport.callOnFx(run::consoleInUse));
    }

    /**
     * No JDK chosen and no {@code java} on PATH — every Windows machine whose JDKs come from jkit: the run falls back
     * to jkit's default JDK; without one, the status says that nothing was found rather than "could not read the
     * Java version from java. Check the selected JDK.", which named no JDK the user had chosen.
     */
    @Test
    void withNothingChosenAndNoJavaOnPathTheRunUsesJkitsDefaultOrSaysSo() throws Exception {
        var path = RunCoordinator.processPathForFallback;
        var jkit = RunCoordinator.jkitDefaultJdk;
        try {
            RunCoordinator.processPathForFallback =
                    () -> project.resolve("no-java-here").toString();
            RunCoordinator.jkitDefaultJdk = () -> jdk; // its java reports 25
            host.settings.setMavenJdkHome("");
            open("Hello.java", "void main() {\n}\n", true);

            FxTestSupport.runOnFx(run::runActiveFile);
            awaitStatus(tr("status.run.ok"));
            String shown = console();
            assertTrue(shown.contains("JAVA_HOME=" + jdk + " "), "jkit's default ran the program: " + shown);

            // No jkit default either: PATH's java is tried, as before, and here it answers nothing (the probe's
            // answer for "java" stands in for a PATH without one: this machine's own PATH has a java).
            clearLog();
            RunCoordinator.jkitDefaultJdk = () -> null;
            RunService service = FxTestSupport.field(run, "service");
            Map<String, Integer> majors = FxTestSupport.field(service, "javaMajors");
            majors.put("java", -1);
            int before = console().length();
            FxTestSupport.runOnFx(run::runActiveFile);
            awaitStatus(tr("status.run.noJava"));
            assertEquals(before, console().length(), "nothing more was launched");
        } finally {
            RunCoordinator.processPathForFallback = path;
            RunCoordinator.jkitDefaultJdk = jkit;
        }
    }

    // --- a classic single-file Java program: java Hello.java ---------------------------------------------

    @Test
    void aClassicSingleFileProgramRunsWithTheSourceLauncher() throws Exception {
        host.settings.setMavenJdkHome(jdk.toString());
        open(
                "Hello.java",
                "public class Hello {\n    public static void main(String[] args) {\n        System.out.println(1);\n    }\n}\n",
                true);
        ops.programArgs.put("Hello.java", "--name Ada");

        FxTestSupport.runOnFx(run::runActiveFile);
        awaitStatus(tr("status.run.ok"));

        String shown = console();
        assertTrue(shown.contains("java " + project.resolve("Hello.java") + " --name Ada\n"), shown);
    }

    @Test
    void aClassicSingleFileProgramRunsOnJdk11ButNotOnAnOlderOne() throws Exception {
        String hello = "public class Hello {\n    public static void main(String[] args) {}\n}\n";
        Path eleven = project.resolve("jdk-11");
        standInJava(eleven, "11.0.2");
        host.settings.setMavenJdkHome(eleven.toString());
        open("Hello.java", hello, true);
        FxTestSupport.runOnFx(run::runActiveFile);
        awaitStatus(tr("status.run.ok"));

        clearLog();
        Path eight = project.resolve("jdk-8");
        standInJava(eight, "1.8.0_402");
        host.settings.setMavenJdkHome(eight.toString());
        FxTestSupport.runOnFx(run::runActiveFile);
        awaitStatus(tr("status.run.needJdkSingleFile", 11, 8));
    }

    // --- Run Main Class ---------------------------------------------------------------------------------

    @Test
    void runMainClassNeedsAJavaFileInAProject() throws Exception {
        open("notes.txt", "text\n", false);
        FxTestSupport.runOnFx(run::runMainClass);
        assertEquals(List.of(tr("status.run.needJavaFile")), statuses());

        clearLog();
        open("src/main/java/demo/App.java", "package demo;\npublic class App {}\n", false);
        ops.javaRoot = null;
        FxTestSupport.runOnFx(run::runMainClass);
        assertEquals(List.of(tr("status.run.noProject")), statuses());

        clearLog();
        ops.javaRoot = project; // a project, but no jdtls, no pom and no Gradle build to ask
        FxTestSupport.runOnFx(run::runMainClass);
        assertEquals(List.of(tr("status.run.javaUnavailable")), statuses());
    }

    @Test
    void throughJdtlsTheNamedMainClassRunsWithItsFilesArguments() throws Exception {
        open("src/main/java/demo/Helper.java", "package demo;\nclass Helper {}\n", false);
        ops.jdtls = true;
        Path appFile = project.resolve("src/main/java/demo/App.java");
        ops.mainClasses = List.of(
                new JavaMainClass("demo.App", "proj", appFile.toString()), new JavaMainClass("demo.Tool", "proj", ""));
        ops.launchInfo = new JavaLaunchInfo(java, List.of("/m/mod.jar"), List.of("/c/classes"), null, true);
        ops.programArgs.put("App.java", "--port 8080");

        FxTestSupport.runOnFx(() -> run.runMainClassNamed("demo.App"));
        awaitStatus(tr("status.run.ok"));

        String shown = console();
        assertTrue(
                shown.contains("java --enable-preview -cp /m/mod.jar" + PATH_SEP + "/c/classes demo.App --port 8080\n"),
                shown);
        assertTrue(shown.contains("cwd=" + project.toRealPath() + "\n"), "a main class runs in the project root");
        assertTrue(
                statuses().contains(tr("status.run.started", "App")), statuses().toString());

        clearLog();
        FxTestSupport.runOnFx(() -> run.runMainClassNamed("demo.Tool")); // no file of its own: no arguments
        awaitStatus(tr("status.run.ok"));
        assertTrue(console().contains("/c/classes demo.Tool\n"), console());
    }

    @Test
    void throughJdtlsAMissingClassOrAFailedResolutionIsReported() throws Exception {
        open("src/main/java/demo/App.java", "package demo;\npublic class App {}\n", false);
        ops.jdtls = true;

        FxTestSupport.runOnFx(run::runMainClass); // jdtls lists none
        ops.mainClasses = List.of(new JavaMainClass("demo.App", "proj", ""));
        FxTestSupport.runOnFx(() -> run.runMainClassNamed("demo.Missing"));
        FxTestSupport.runOnFx(run::runMainClass); // the only one: resolved, and jdtls has nothing to say
        ops.launchInfo = new JavaLaunchInfo(null, List.of(), List.of(), "The project is still importing", false);
        FxTestSupport.runOnFx(run::runMainClass);

        assertEquals(
                List.of(
                        tr("status.run.noMainClass"),
                        tr("status.run.noMainClass"),
                        tr("status.run.resolveFailed"),
                        "The project is still importing"),
                statuses());
        assertEquals("", console());
    }

    @Test
    void withoutJdtlsAMavenProjectRunsTheFilesOwnMainOnTheResolvedClasspath() throws Exception {
        host.settings.setMavenJdkHome(jdk.toString());
        EditorBuffer b = open(
                "src/main/java/demo/App.java",
                "package demo;\npublic class App {\n  public static void main(String[] args) {}\n}\n",
                false);
        ops.maven = true;
        ops.programArgs.put("App.java", "x y");

        FxTestSupport.runOnFx(() -> {
            b.getFocusedArea().insertText(0, "// edited\n");
            run.runMainClass();
        });
        awaitStatus(tr("status.run.ok"));

        assertEquals(List.of("App.java"), ops.saved, "the edited file is saved before Maven compiles it");
        // The resolution runs in the Run console with the tasks tree's Maven, the selected JDK as
        // its JAVA_HOME, the runtime scope only, and its own status while it runs.
        assertEquals(List.of("maven@" + project.getFileName()), ops.buildExecutables);
        List<String> builds = buildRuns();
        assertEquals(1, builds.size(), builds.toString());
        assertTrue(
                builds.get(0).startsWith("-q compile dependency:build-classpath -Dmdep.includeScope=runtime "),
                builds.get(0));
        assertTrue(builds.get(0).endsWith(" JAVA_HOME=" + jdk), builds.get(0));
        String shown = console();
        String classes = project.resolve("target").resolve("classes").toString();
        assertTrue(shown.contains("java -cp " + classes + PATH_SEP + "/repo/dep.jar demo.App x y\n"), shown);
        assertTrue(
                statuses().contains(tr("status.run.resolveClasspath", "App")),
                statuses().toString());

        // A failure keeps Maven's first [ERROR] line in the status and its whole output in the console.
        clearLog();
        Files.writeString(project.resolve("mvn.fail"), "");
        FxTestSupport.runOnFx(() -> run.runMainClassNamed("demo.App"));
        awaitStatus(
                tr("status.run.resolveClasspathFailed", "App", "[ERROR] Failed to execute goal demo:compile: boom"));
        assertTrue(console().contains("[ERROR] -> [Help 1]\n"), console());
        assertFalse(console().contains("java -cp"), "nothing was launched: " + console());
        Files.delete(project.resolve("mvn.fail"));

        clearLog();
        FxTestSupport.runOnFx(() -> run.runMainClassNamed("demo.Elsewhere")); // not a main of this file
        assertEquals(List.of(tr("status.run.noMainInFile")), statuses());
    }

    /** The reactor's root pom, listing {@code modules/b}; the folder {@code modules} has no pom of its own. */
    private Path reactorModule() throws Exception {
        Files.writeString(
                project.resolve("pom.xml"),
                "<project><artifactId>root</artifactId><packaging>pom</packaging>"
                        + "<modules><module>modules/b</module></modules></project>");
        Path b = Files.createDirectories(project.resolve("modules").resolve("b"));
        Files.writeString(b.resolve("pom.xml"), "<project><artifactId>b</artifactId></project>");
        return b;
    }

    /**
     * A module its reactor lists builds from the root with {@code -pl -am}, with the tasks tree's profiles
     * but not its reactor switch (reviews D5, D13); when Maven's reactor disagrees, the module builds alone.
     */
    @Test
    void withoutJdtlsAModuleBuildsFromItsReactorAndAloneWhenMavenRefusesTheSelection() throws Exception {
        host.settings.setMavenJdkHome(jdk.toString());
        Path b = reactorModule();
        ops.javaRoot = b;
        ops.maven = true;
        ops.toggles = List.of("-f", project.resolve("pom.xml").toString(), "-pl", "app", "-am", "-Pdev");
        open(
                "modules/b/src/main/java/demo/App.java",
                "package demo;\npublic class App {\n  public static void main(String[] a) {}\n}\n",
                false);

        FxTestSupport.runOnFx(() -> run.runMainClassNamed("demo.App"));
        awaitStatus(tr("status.run.ok"));
        List<String> builds = buildRuns();
        assertEquals(1, builds.size(), builds.toString());
        assertTrue(builds.get(0).startsWith("-q -pl modules/b -am compile dependency:build-classpath "), builds.get(0));
        assertTrue(
                builds.get(0).contains(" -Pdev JAVA_HOME="),
                "the tree's profile, not its reactor switch: " + builds.get(0));
        assertFalse(builds.get(0).contains("-pl app"), builds.get(0));
        String classes = b.resolve("target").resolve("classes").toString();
        assertTrue(console().contains("java -cp " + classes + PATH_SEP + "/repo/dep.jar demo.App"), console());

        // Maven's reactor does not hold the module: built alone, and the program still runs.
        Files.writeString(project.resolve("mvn.noreactor"), "");
        clearLog();
        FxTestSupport.runOnFx(() -> run.runMainClassNamed("demo.App"));
        awaitStatus(tr("status.run.ok"));
        builds = buildRuns();
        assertEquals(3, builds.size(), builds.toString());
        assertTrue(builds.get(1).contains("-pl modules/b"), builds.get(1));
        assertTrue(builds.get(2).startsWith("-q compile dependency:build-classpath "), "alone: " + builds.get(2));
        assertTrue(builds.get(2).contains(" -Pdev "), "the profile stays: " + builds.get(2));
        assertTrue(console().contains("java -cp " + classes), console());

        // The retry's console says what happened; a failing retry keeps its output.
        Files.writeString(project.resolve("mvn.fail"), "");
        clearLog();
        FxTestSupport.runOnFx(() -> run.runMainClassNamed("demo.App"));
        awaitStatus(
                tr("status.run.resolveClasspathFailed", "App", "[ERROR] Failed to execute goal demo:compile: boom"));
        String shown = rawConsole(); // the retry's notice is the console's first (muted) line
        assertTrue(shown.contains(tr("run.console.mavenReactorRetry", "b")), shown);
        assertTrue(shown.contains(tr("run.console.mavenSingleModule")), shown);
        assertFalse(shown.contains("java -cp"), shown);
        assertEquals(5, buildRuns().size(), "the reactor attempt, then the module alone");
    }

    /** A saved configuration resolves its own module — by projectName — not the routing file's. */
    @Test
    void withoutJdtlsAConfigurationResolvesTheModuleItNamesNotTheRoutingFiles() throws Exception {
        host.settings.setMavenJdkHome(jdk.toString());
        Path b = reactorModule();
        Files.createDirectories(b.resolve("src/main/java/demo"));
        Files.writeString(b.resolve("src/main/java/demo/BMain.java"), "package demo;\npublic class BMain {}\n");
        ops.javaRoot = project; // the active file is the root module's
        ops.maven = true;
        open("src/main/java/demo/Other.java", "package demo;\npublic class Other {}\n", false);

        FxTestSupport.runOnFx(
                () -> run.runConfig(new RunConfiguration("B", "java", "", "demo.BMain", "b", "", "", "", "", "", "")));
        awaitStatus(tr("status.run.ok"));
        List<String> builds = buildRuns();
        assertEquals(1, builds.size(), builds.toString());
        assertTrue(builds.get(0).startsWith("-q -pl modules/b -am compile "), "b's reactor plan: " + builds.get(0));
        String classes = b.resolve("target").resolve("classes").toString();
        assertTrue(console().contains("java -cp " + classes + PATH_SEP + "/repo/dep.jar demo.BMain\n"), console());
        assertTrue(console().contains("cwd=" + b.toRealPath()), "blank working directory = the module: " + console());

        // By the main class's source file when the name matches nothing.
        clearLog();
        FxTestSupport.runOnFx(
                () -> run.runConfig(new RunConfiguration("B2", "java", "", "demo.BMain", "", "", "", "", "", "", "")));
        awaitStatus(tr("status.run.ok"));
        assertTrue(
                buildRuns().get(1).startsWith("-q -pl modules/b -am compile "),
                buildRuns().get(1));
    }

    /** A second ▶ during the resolution is refused, and Stop ends it with nothing launched. */
    @Test
    void withoutJdtlsTheResolutionIsBusyAndStoppable() throws Exception {
        host.settings.setMavenJdkHome(jdk.toString());
        open(
                "src/main/java/demo/App.java",
                "package demo;\npublic class App {\n  public static void main(String[] a) {}\n}\n",
                false);
        ops.maven = true;
        Files.writeString(project.resolve("mvn.slow"), "");

        FxTestSupport.runOnFx(() -> run.runMainClassNamed("demo.App"));
        awaitStatus(tr("status.run.resolveClasspath", "App"));
        awaitConsole("build: -q compile");
        assertTrue(FxTestSupport.callOnFx(run::isRunning), "the step counts as running");
        FxTestSupport.runOnFx(() -> run.runMainClassNamed("demo.App"));
        awaitStatus(tr("status.run.busy"));
        assertEquals(1, buildRuns().size(), "one resolution, not two");

        FxTestSupport.runOnFx(run::stopRun);
        awaitStatus(tr("status.run.resolveClasspathStopped", "App"));
        assertFalse(console().contains("java -cp"), console());
        assertFalse(FxTestSupport.callOnFx(run::isRunning));
    }

    /** The trust gate's "no" is final: no wrapper, and no quiet fallback to PATH Maven either. */
    @Test
    void aDeclinedTrustLaunchesNothing() throws Exception {
        open(
                "src/main/java/demo/App.java",
                "package demo;\npublic class App {\n  public static void main(String[] a) {}\n}\n",
                false);
        ops.maven = true;
        ops.refuseTrust = true;

        FxTestSupport.runOnFx(() -> run.runMainClassNamed("demo.App"));
        FxTestSupport.drainFx();
        assertEquals(List.of(), buildRuns());
        assertEquals("", console());
        assertEquals(List.of(), statuses(), "the gate itself says why");

        ops.jdtls = true; // the build before a jdtls launch is gated the same way
        ops.mainClasses = List.of(new JavaMainClass(
                "demo.App",
                "proj",
                project.resolve("src/main/java/demo/App.java").toString()));
        ops.launchInfo = new JavaLaunchInfo(java, List.of(), List.of("/c/classes"), null);
        FxTestSupport.runOnFx(() -> run.runMainClassNamed("demo.App"));
        FxTestSupport.drainFx();
        assertEquals(List.of(), buildRuns());
        assertEquals("", console());
    }

    // --- Run File and configurations that load a project: the build tool's workspace-trust gate ---------

    /**
     * Run on a Clojure file of a Leiningen project starts {@code lein run -m}, which evaluates {@code project.clj}:
     * Leiningen's trust gate asks first, and "no" runs nothing — not even the check for an installed lein.
     */
    @Test
    void aDeclinedTrustRunsNoClojureFileOfALeiningenProject() throws Exception {
        Files.writeString(project.resolve("project.clj"), "(defproject demo \"0.1.0\" :main demo.core)\n");
        open("src/demo/core.clj", "(ns demo.core)\n\n(defn -main [& args]\n  (println \"ran\"))\n", false);
        ops.refuseTrust = true;

        FxTestSupport.runOnFx(run::runActiveFile);
        FxTestSupport.drainFx();

        assertEquals(List.of("lein@" + project.getFileName()), ops.buildExecutables);
        assertEquals("", console());
        assertEquals(List.of(), statuses(), "the gate itself says why");
    }

    /** The Clojure CLI reads {@code deps.edn} (an alias's JVM options), Babashka {@code bb.edn}: each tool's gate. */
    @Test
    void aDeclinedTrustRunsNoClojureFileOfADepsOrBabashkaProject() throws Exception {
        Path deps = Files.createDirectories(project.resolve("deps-app"));
        Files.writeString(deps.resolve("deps.edn"), "{:paths [\"src\"]}\n");
        open("deps-app/src/app/core.clj", "(ns app.core)\n\n(defn -main [& args]\n  (println \"ran\"))\n", false);
        Path bb = Files.createDirectories(project.resolve("bb-app"));
        Files.writeString(bb.resolve("bb.edn"), "{:tasks {}}\n");
        ops.refuseTrust = true;

        FxTestSupport.runOnFx(run::runActiveFile);
        FxTestSupport.drainFx();
        open("bb-app/script.clj", "(println \"ran\")\n", false);
        FxTestSupport.runOnFx(run::runActiveFile);
        FxTestSupport.drainFx();

        assertEquals(List.of("clojure@deps-app", "babashka@bb-app"), ops.buildExecutables);
        assertEquals("", console());
        assertEquals(List.of(), statuses());
    }

    /**
     * A Scala file of a Scala CLI project ({@code project.scala}) runs as the whole folder, every source's macros and
     * compiler plugins included: Scala CLI's gate ({@code RunTrustTest}: a Scala file on its own asks nothing).
     */
    @Test
    void aDeclinedTrustRunsNoFileOfAScalaCliProject() throws Exception {
        Path app = Files.createDirectories(project.resolve("cli-app"));
        Files.writeString(app.resolve("project.scala"), "//> using scala 3\n");
        open("cli-app/Hello.scala", "@main def hello(): Unit = println(\"ran\")\n", false);
        ops.refuseTrust = true;

        FxTestSupport.runOnFx(run::runActiveFile);
        FxTestSupport.drainFx();
        assertEquals(List.of("scalacli@cli-app"), ops.buildExecutables);
        assertEquals("", console());
        assertEquals(List.of(), statuses());
    }

    /** A Clojure configuration runs in its project's folder, or the one it names: the tool's gate for that folder. */
    @Test
    void aDeclinedTrustRunsNoClojureConfiguration() throws Exception {
        Files.writeString(project.resolve("project.clj"), "(defproject demo \"0.1.0\")\n");
        Files.createDirectories(project.resolve("src/demo"));
        Files.writeString(project.resolve("src/demo/core.clj"), "(ns demo.core)\n(defn -main [& a] (println a))\n");
        Path other = Files.createDirectories(project.resolve("other"));
        Files.writeString(other.resolve("deps.edn"), "{}\n");
        ops.refuseTrust = true;

        FxTestSupport.runOnFx(() -> run.runConfig(
                new RunConfiguration("Lein", "clojure", "src/demo/core.clj", "", "", "", "", "", "", "", "")));
        FxTestSupport.drainFx();
        // A standalone script (no project above it) run in a folder that has a deps.edn reads that deps.edn.
        Path script = Files.writeString(outside.resolve("tool.clj"), "(println \"ran\")\n");
        FxTestSupport.runOnFx(() -> run.runConfig(
                new RunConfiguration("Here", "clojure", script.toString(), "", "", "", "", "other", "", "", "")));
        FxTestSupport.drainFx();

        assertEquals(List.of("lein@" + project.getFileName(), "clojure@other"), ops.buildExecutables);
        assertEquals("", console());
        assertEquals(List.of(), statuses());
    }

    /**
     * An npm configuration runs a package script with its pre/post hooks: npm's gate. Trusted, it runs; once trust
     * is taken back, Rerun asks again rather than replaying the command, and "no" runs nothing.
     */
    @Test
    void anNpmConfigurationAsksForTrustAndRerunAsksAgain() throws Exception {
        Path npm = project.resolve("fake-npm");
        Path npmLog = project.resolve("npm.log");
        Files.writeString(npm, "#!/bin/sh\necho \"$*\" >> \"" + npmLog + "\"\necho \"npm: $*\"\n");
        Files.setPosixFilePermissions(npm, PosixFilePermissions.fromString("rwxr-xr-x"));
        Files.writeString(project.resolve("package.json"), "{\"scripts\": {\"hello\": \"echo hi\"}}\n");
        host.settings.setNpmCommand(npm.toString());
        RunConfiguration cfg = new RunConfiguration("Hello", "npm", "hello", "", "", "", "", "", "", "", "");
        ops.refuseTrust = true;

        FxTestSupport.runOnFx(() -> run.runConfig(cfg));
        // npm picks its Node off the FX thread, then asks to trust the project's npm: declined, nothing is launched
        PulseChecks.untilOnFx(() -> ops.buildExecutables.size() == 1, "the trust question", Duration.ofSeconds(10));
        FxTestSupport.drainFx();
        assertEquals(List.of("npm@" + project.getFileName()), ops.buildExecutables);
        assertFalse(Files.exists(npmLog), "declining must not run the script");
        assertEquals("", console());

        ops.refuseTrust = false;
        FxTestSupport.runOnFx(() -> run.runConfig(cfg));
        awaitStatus(tr("status.run.ok"));
        assertEquals("run hello\n", Files.readString(npmLog));

        ops.refuseTrust = true; // revoked in Settings → Workspace since
        clearLog();
        FxTestSupport.runOnFx(run::rerunLast);
        PulseChecks.untilOnFx(() -> ops.buildExecutables.size() == 3, "the trust question", Duration.ofSeconds(10));
        FxTestSupport.drainFx();
        assertEquals("run hello\n", Files.readString(npmLog), "Rerun asked again, and \"no\" ran nothing");
        assertEquals(3, ops.buildExecutables.size(), ops.buildExecutables.toString());
        assertFalse(statuses().contains(tr("status.run.ok")), statuses().toString());
    }

    // --- the build before a jdtls launch ---------------------------------------------------

    @Test
    void throughJdtlsAMavenProjectIsCompiledBeforeTheLaunchUnlessTurnedOff() throws Exception {
        host.settings.setMavenJdkHome(jdk.toString());
        open("src/main/java/demo/App.java", "package demo;\npublic class App {}\n", false);
        ops.jdtls = true;
        ops.maven = true;
        ops.mainClasses = List.of(new JavaMainClass(
                "demo.App",
                "proj",
                project.resolve("src/main/java/demo/App.java").toString()));
        ops.launchInfo = new JavaLaunchInfo(java, List.of(), List.of("/c/classes"), null);

        FxTestSupport.runOnFx(() -> run.runMainClassNamed("demo.App"));
        awaitStatus(tr("status.run.ok"));

        List<String> builds = buildRuns();
        assertEquals(1, builds.size(), builds.toString());
        assertTrue(builds.get(0).startsWith("-q compile JAVA_HOME=" + jdk), "the project's JDK: " + builds.get(0));
        assertEquals(List.of("maven@" + project.getFileName()), ops.buildExecutables, "the tasks tree's Maven");
        List<String> statuses = statuses();
        assertTrue(
                statuses.indexOf(tr("status.run.buildBeforeLaunch", "App"))
                        < statuses.indexOf(tr("status.run.started", "App")),
                "the build precedes the launch: " + statuses);
        assertTrue(console().contains("java -cp /c/classes demo.App\n"), console());

        // A failed build aborts the launch, with Maven's error in the status.
        clearLog();
        Files.writeString(project.resolve("mvn.fail"), "");
        FxTestSupport.runOnFx(() -> run.runMainClassNamed("demo.App"));
        awaitStatus(
                tr("status.run.buildBeforeLaunchFailed", "App", "[ERROR] Failed to execute goal demo:compile: boom"));
        assertFalse(console().contains("java -cp"), "nothing was launched: " + console());
        Files.delete(project.resolve("mvn.fail"));
        Files.delete(mvnLog);

        // Turned off, the launch runs what target/classes holds, as before.
        clearLog();
        host.settings.setBuildBeforeRun(false);
        FxTestSupport.runOnFx(() -> run.runMainClassNamed("demo.App"));
        awaitStatus(tr("status.run.ok"));
        assertEquals(List.of(), buildRuns(), "no build");
        assertTrue(console().contains("java -cp /c/classes demo.App\n"), console());
    }

    /** Without the build, the JVM's "could not find main class" gets the hint to build. */
    @Test
    void throughJdtlsAnUnbuiltProjectsFailureSaysToBuild() throws Exception {
        host.settings.setBuildBeforeRun(false);
        open("src/main/java/demo/App.java", "package demo;\npublic class App {}\n", false);
        ops.jdtls = true;
        ops.maven = true;
        ops.mainClasses = List.of(new JavaMainClass("demo.App", "proj", ""));
        ops.launchInfo = new JavaLaunchInfo(
                standInJavaWithoutClasses(project.resolve("jdk-empty")), List.of(), List.of("/c/classes"), null);

        FxTestSupport.runOnFx(() -> run.runMainClassNamed("demo.App"));
        awaitStatus(tr("status.run.exit", 1));
        String shown = console();
        assertTrue(shown.contains("Error: Could not find or load main class demo.App\n"), shown);
        assertEquals(
                1, shown.split(Pattern.quote(tr("run.console.buildHint")), -1).length - 1, "the hint, once: " + shown);
    }

    @Test
    void throughJdtlsATestClassIsBuiltWithTestCompileAndAGradleProjectWithCompileJava() throws Exception {
        open("src/test/java/demo/Probe.java", "package demo;\npublic class Probe {}\n", false);
        ops.jdtls = true;
        ops.maven = true;
        ops.mainClasses = List.of(new JavaMainClass(
                "demo.Probe",
                "proj",
                project.resolve("src/test/java/demo/Probe.java").toString()));
        ops.launchInfo = new JavaLaunchInfo(java, List.of(), List.of("/c/test-classes"), null);

        FxTestSupport.runOnFx(() -> run.runMainClassNamed("demo.Probe"));
        awaitStatus(tr("status.run.ok"));
        assertTrue(
                buildRuns().get(0).startsWith("-q test-compile "), buildRuns().toString());

        clearLog();
        Files.delete(mvnLog);
        ops.maven = false;
        ops.gradle = true;
        ops.mainClasses = List.of(new JavaMainClass(
                "demo.App",
                "proj",
                project.resolve("src/main/java/demo/App.java").toString()));
        FxTestSupport.runOnFx(() -> run.runMainClassNamed("demo.App"));
        awaitStatus(tr("status.run.ok"));
        assertTrue(buildRuns().get(0).startsWith("-q compileJava "), buildRuns().toString());
        assertEquals("gradle@" + project.getFileName(), ops.buildExecutables.get(ops.buildExecutables.size() - 1));
    }

    /** A configuration's own step is the build: never doubled. A symbolic one runs the tree's Maven. */
    @Test
    void aConfigurationsOwnBeforeLaunchStepReplacesTheAutomaticBuild() throws Exception {
        open("src/main/java/demo/App.java", "package demo;\npublic class App {}\n", false);
        ops.jdtls = true;
        ops.maven = true;
        ops.mainClasses = List.of(new JavaMainClass(
                "demo.App",
                "proj",
                project.resolve("src/main/java/demo/App.java").toString()));
        ops.launchInfo = new JavaLaunchInfo(java, List.of(), List.of("/c/classes"), null);

        FxTestSupport.runOnFx(
                () -> run.runConfig(javaConfigWithStep("App", "demo.App", "maven:compile resources:resources")));
        awaitStatus(tr("status.run.ok"));
        List<String> builds = buildRuns();
        assertEquals(1, builds.size(), "the symbolic step, and no automatic build after it: " + builds);
        assertTrue(builds.get(0).startsWith("-q compile resources:resources "), builds.get(0));
        assertEquals(List.of("maven@" + project.getFileName()), ops.buildExecutables);
        assertTrue(console().contains("java -cp /c/classes demo.App\n"), console());

        clearLog();
        Files.delete(mvnLog);
        FxTestSupport.runOnFx(() -> run.runConfig(javaConfigWithStep("Own", "demo.App", "sh -c \"echo own step\"")));
        awaitStatus(tr("status.run.ok"));
        assertEquals(List.of(), buildRuns(), "a plain command is the user's build; Maven is not run as well");
        assertTrue(
                statuses().contains(tr("status.run.beforeLaunch", "Own")),
                statuses().toString());
    }

    @Test
    void withoutJdtlsAFileWithNoMainHasNothingToRunAndGradleRunsItsOwnTask() throws Exception {
        open("src/main/java/demo/Lib.java", "package demo;\npublic class Lib {}\n", false);
        ops.maven = true;
        FxTestSupport.runOnFx(run::runMainClass);
        assertEquals(List.of(tr("status.run.noMainInFile")), statuses());

        clearLog();
        ops.maven = false;
        ops.gradle = true;
        FxTestSupport.runOnFx(run::runMainClass);
        assertEquals(List.of(tr("status.run.gradleFallback")), statuses());
        assertEquals(List.of(project.toString()), ops.gradleRuns);
    }

    @Test
    void theGutterRunsTheSavedConfigurationForItsClassElseTheSelectedOne() throws Exception {
        open("src/main/java/demo/App.java", "package demo;\npublic class App {}\n", false);
        ops.jdtls = true;
        ops.maven = true;
        ops.mainClasses =
                List.of(new JavaMainClass("demo.App", "proj", ""), new JavaMainClass("demo.Tool", "proj", ""));
        ops.launchInfo = new JavaLaunchInfo(java, List.of(), List.of("/c/classes"), null);
        ops.configurations = List.of(
                new RunConfiguration("Script", "shell", "x.sh", "", "", "", "", "", "", "", ""),
                javaConfig("Tool with args", "demo.Tool", "", ""),
                javaConfig("The app", "demo.App", "", ""));

        FxTestSupport.runOnFx(() -> run.runMainClassNamed("demo.App"));
        awaitStatus(tr("status.run.ok"));
        assertTrue(console().contains("java -Dmode=test -cp /c/classes demo.App one two three\n"), console());

        // A class no configuration names runs the toolbar's selection — as capable as the Run button.
        clearLog();
        ops.selected = "Tool with args";
        FxTestSupport.runOnFx(() -> run.runMainClassNamed("demo.Other"));
        awaitStatus(tr("status.run.ok"));
        assertTrue(console().contains("/c/classes demo.Tool one two three\n"), console());

        // With nothing selected (or a script selected) the plain main-class run is what is left.
        clearLog();
        ops.selected = "Script";
        FxTestSupport.runOnFx(() -> run.runMainClassNamed("demo.Other"));
        assertEquals(List.of(tr("status.run.noMainClass")), statuses());
    }

    // --- a saved configuration --------------------------------------------------------------------------

    @Test
    void aJavaConfigurationRunsWithItsArgumentsEnvironmentWorkingDirectoryAndJdk() throws Exception {
        open("src/main/java/demo/Helper.java", "package demo;\nclass Helper {}\n", false);
        ops.jdtls = true;
        ops.maven = true;
        ops.mainClasses = List.of(new JavaMainClass("demo.App", "proj", ""));
        Path other = project.resolve("jdk-other");
        String otherJava = standInJava(other, "25");
        ops.launchInfo = new JavaLaunchInfo("/never/used/java", List.of(), List.of("/c/classes"), null);
        Path work = Files.createDirectories(project.resolve("work"));

        FxTestSupport.runOnFx(() -> run.runConfig(javaConfig("App", "demo.App", work.toString(), other.toString())));
        awaitStatus(tr("status.run.ok"));

        String shown = console();
        assertTrue(shown.contains("java -Dmode=test -cp /c/classes demo.App one two three\n"), shown);
        assertTrue(shown.contains("JAVA_HOME=" + other + " GREETING=hi\n"), "the configuration's own JDK: " + shown);
        assertTrue(shown.contains("cwd=" + work.toRealPath() + "\n"), shown);
        assertTrue(panelStatus().equals(tr("run.exited", 0)), panelStatus());
        assertTrue(otherJava.startsWith(other.toString()));
    }

    @Test
    void aJavaConfigurationThatCannotRunSaysWhatIsMissing() throws Exception {
        FxTestSupport.runOnFx(() -> {
            run.runConfig(javaConfig("Blank", " ", "", ""));
            run.runConfig(javaConfig("File", "App.java", "", ""));
            run.runConfig(javaConfig("NoTab", "demo.App", "", ""));
        });
        assertEquals(
                List.of(
                        tr("status.run.configNeedsMainClass", "Blank"),
                        tr("status.run.mainClassIsAFile", "App.java"),
                        tr("status.run.configNeedsJavaFile")),
                statuses());
        assertEquals(List.of("Blank", "File"), ops.edited);

        clearLog();
        open("src/main/java/demo/App.java", "package demo;\npublic class App {}\n", false);
        ops.javaRoot = null;
        FxTestSupport.runOnFx(() -> run.runConfig(javaConfig("Loose", "demo.App", "", "")));
        ops.javaRoot = project;
        FxTestSupport.runOnFx(() -> run.runConfig(javaConfig("NoTool", "demo.App", "", "")));
        ops.jdtls = true;
        FxTestSupport.runOnFx(() -> run.runConfig(javaConfig("Unresolved", "demo.App", "", "")));
        ops.launchInfo = new JavaLaunchInfo(null, List.of(), List.of(), "No such class: demo.App", false);
        FxTestSupport.runOnFx(() -> run.runConfig(javaConfig("Refused", "demo.App", "", "")));
        assertEquals(
                List.of(
                        tr("status.run.noProject"),
                        tr("status.run.javaUnavailable"),
                        tr("status.run.resolveFailed"),
                        "No such class: demo.App"),
                statuses());
        assertEquals("", console());
    }

    @Test
    void withoutJdtlsAJavaConfigurationOfAMavenProjectUsesMavensClasspath() throws Exception {
        host.settings.setMavenJdkHome(jdk.toString());
        open("src/main/java/demo/App.java", "package demo;\npublic class App {}\n", false);
        ops.maven = true;

        FxTestSupport.runOnFx(() -> run.runConfig(javaConfig("App", "demo.App", "", "")));
        awaitStatus(tr("status.run.ok"));
        String classes = project.resolve("target").resolve("classes").toString();
        assertTrue(
                console()
                        .contains("java -Dmode=test -cp " + classes + PATH_SEP
                                + "/repo/dep.jar demo.App one two three\n"),
                console());
        assertTrue(
                buildRuns().get(0).endsWith(" JAVA_HOME=" + jdk), "the classpath is resolved under the selected JDK");

        clearLog();
        Files.writeString(project.resolve("mvn.fail"), "");
        FxTestSupport.runOnFx(() -> run.runConfig(javaConfig("App", "demo.App", "", "")));
        awaitStatus(
                tr("status.run.resolveClasspathFailed", "App", "[ERROR] Failed to execute goal demo:compile: boom"));
        assertEquals(
                List.of(
                        tr("status.run.resolveClasspath", "App"),
                        tr(
                                "status.run.resolveClasspathFailed",
                                "App",
                                "[ERROR] Failed to execute goal demo:compile: boom")),
                statuses());
    }

    @Test
    void aScriptConfigurationWithoutATargetOrOfAnUnknownTypeIsNotRun() throws Exception {
        FxTestSupport.runOnFx(() -> {
            run.runConfig(new RunConfiguration("NoScript", "shell", " ", "", "", "", "", "", "", "", ""));
            run.runConfig(new RunConfiguration("Odd", "cobol", "x.cbl", "", "", "", "", "", "", "", ""));
        });

        assertEquals(
                List.of(tr("status.run.configNeedsTarget", "NoScript"), tr("status.run.configBadType", "Odd")),
                statuses());
        assertEquals(List.of("NoScript"), ops.edited, "a form cannot put an unknown type right");
        assertEquals("", console());
    }

    @Test
    void aBeforeLaunchCommandThatCannotStartIsShownAsAFailedRun() throws Exception {
        Files.writeString(project.resolve("x.sh"), "echo ran\n");
        String missing = project.resolve("no-such-tool").toString();

        FxTestSupport.runOnFx(() -> run.runConfig(
                new RunConfiguration("Built", "shell", "x.sh", "", "", "", "", project.toString(), "", missing, "")));
        await(
                "the failure",
                () -> log.stream()
                        .anyMatch(e -> e.startsWith("status:")
                                && !e.equals("status:" + tr("status.run.beforeLaunch", "Built"))));
        FxTestSupport.drainFx();

        assertTrue(panelStatus().startsWith(tr("run.failed", "").trim().split(" ")[0]), panelStatus());
        assertFalse(console().contains("ran"), "the script the step was gating did not run");
        assertFalse(FxTestSupport.callOnFx(run::isRunning));
        assertEquals(project, run.lastRunDir());
    }

    /**
     * A Java configuration's before-launch step is a build: it runs in the project root whatever folder the
     * program runs in — with a working directory of "sub", "mvn compile" found no pom.
     */
    @Test
    @org.junit.jupiter.api.condition.DisabledOnOs(OS.WINDOWS)
    void aJavaConfigurationsBeforeLaunchStepRunsInTheProjectRoot() throws Exception {
        open("src/main/java/demo/App.java", "package demo;\npublic class App {}\n", false);
        Path sub = Files.createDirectories(project.resolve("sub"));
        RunConfiguration cfg = new RunConfiguration(
                "Sub", "java", "", "demo.App", "", "", "", sub.toString(), "", "sh -c 'pwd; exit 3'", "");

        FxTestSupport.runOnFx(() -> run.runConfig(cfg));
        String real = project.toRealPath().toString();
        String plain = project.toString();
        AtomicReference<String> shown = new AtomicReference<>("");
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (!(shown.get().contains(real + "\n") || shown.get().contains(plain + "\n")) && System.nanoTime() < end) {
            shown.set(console());
            Thread.onSpinWait();
        }
        assertTrue(shown.get().contains(real + "\n") || shown.get().contains(plain + "\n"), shown.get());
        assertFalse(shown.get().contains(sub + "\n"), shown.get());
    }

    @Test
    void aPlanProblemNamesTheFieldAndOpensTheConfiguration() throws Exception {
        RunConfiguration cfg = javaConfig("App", "demo.App", "", "");
        FxTestSupport.runOnFx(() -> {
            run.reportPlanProblem(cfg, new JavaLaunchPlan.Problem(JavaLaunchPlan.Field.ARGS, '"'));
            run.reportPlanProblem(cfg, new JavaLaunchPlan.Problem(JavaLaunchPlan.Field.ENV, '\''));
            run.reportPlanProblem(cfg, new JavaLaunchPlan.Problem(JavaLaunchPlan.Field.ENV, '\0', "/nowhere/.env"));
            run.reportPlanProblem(cfg, null);
        });
        assertEquals(
                List.of(
                        tr("status.run.argsUnclosedQuote", "\""),
                        tr("status.run.envUnclosedQuote", "App", "'"),
                        tr("status.run.envFileUnreadable", "App", "/nowhere/.env")),
                statuses());
        assertEquals(List.of("App", "App", "App", "App"), ops.edited, "the form opens every time");
    }

    /** The ADE Run pane's Restart: the program ends, then starts again; a Stop in between leaves it stopped. */
    @Test
    void restartRunsAgainOnceTheProgramEnded() throws Exception {
        Path script = project.resolve("serve.sh");
        Files.writeString(script, "#!/bin/sh\nexec sleep 60\n");
        RunConfiguration cfg =
                new RunConfiguration("Serve", "shell", script.toString(), "", "", "", "", "", "", "", "");
        FxTestSupport.runOnFx(() -> run.runConfig(cfg));
        FxTestSupport.awaitFxCondition(() -> run.runningProcess() != null, "it runs");
        Process first = FxTestSupport.callOnFx(run::runningProcess);

        boolean[] aliveAtRestart = {true};
        FxTestSupport.runOnFx(() -> run.restartRun(() -> {
            aliveAtRestart[0] = first.isAlive();
            run.rerunLast();
        }));
        FxTestSupport.awaitFxCondition(
                () -> run.runningProcess() != null && run.runningProcess() != first, "it runs again");
        assertFalse(aliveAtRestart[0], "the first one ended before");

        int[] again = {0};
        FxTestSupport.runOnFx(() -> {
            run.restartRun(() -> again[0]++);
            run.stopRun();
        });
        FxTestSupport.awaitFxCondition(() -> !run.isRunning(), "stopped");
        assertEquals(0, again[0], "Stop won");
    }
}
