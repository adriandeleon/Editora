package com.editora.dap;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

import javafx.application.Platform;

import com.editora.i18n.Messages;
import com.editora.lsp.FakeLanguageServer;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspTestHooks;
import com.editora.run.StackTraceLinks;
import com.editora.testkit.Await;
import org.eclipse.lsp4j.ExecuteCommandParams;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Java files outside any Maven/Gradle project, launched the way the real jdtls answers for them (shapes
 * recorded from jdtls 1.61 + java-debug 0.53.2): what the adapter is asked to run, what jdtls is told about
 * the source folder, and what the user is shown when the file does not compile.
 */
@Tag("fx")
class JavaLooseLaunchFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
        Messages.init("en");
    }

    @TempDir
    Path dir;

    private LspManager lsp;
    private DapManager dap;
    private FakeDebugAdapter adapter;
    private List<FakeLanguageServer> fakes;
    private final List<String> errors = new CopyOnWriteArrayList<>();
    private final List<String> console = new CopyOnWriteArrayList<>();
    private final List<ExecuteCommandParams> commands = new CopyOnWriteArrayList<>();
    private final Map<String, Function<ExecuteCommandParams, Object>> replies = new HashMap<>();

    private final DapManager.MainClassPicker noPicker = (options, chosen) -> {
        errors.add("the main-class picker was shown with " + options.size() + " options");
        chosen.accept(null);
    };

    @BeforeEach
    void setUp() throws Exception {
        adapter = new FakeDebugAdapter(false);
        lsp = new LspManager((f, d) -> {}, (t, m) -> {});
        fakes = LspTestHooks.useFakeSessions(lsp);
        lsp.configure(true, Map.of("java", "jdtls"));
        dap = new DapManager(lsp);
        onFx(() -> {
            dap.configure(true, dir.resolve("no-plugin-here").toString());
            dap.setServerProvidesJavaDebug(true);
            dap.setListener(new DapManager.Listener() {
                @Override
                public void onState(DapManager.State state) {}

                @Override
                public void onStopped(int threadId, String reason, List<DapModels.StackFrameInfo> frames) {}

                @Override
                public void onOutput(String text, String category) {
                    console.add(category + ":" + text);
                }

                @Override
                public void onError(String message) {
                    errors.add(message);
                }

                @Override
                public void onProgramExit(int code) {
                    console.add("exit:" + code);
                }

                @Override
                public void onDebuggeeRuntime(List<String> runtime, Path where, Map<String, String> env) {
                    runtimes.add(runtime);
                }
            });
        });
        replies.put("vscode.java.startDebugSession", p -> adapter.port());
        replies.put("vscode.java.resolveJavaExecutable", p -> javaExec());
    }

    @AfterEach
    void tearDown() throws Exception {
        onFx(dap::shutdown);
        lsp.shutdownAll();
        adapter.close();
    }

    private static void onFx(Runnable action) throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                action.run();
            } finally {
                done.countDown();
            }
        });
        assertTrue(done.await(30, TimeUnit.SECONDS), "the FX thread ran the action");
    }

    private void open(Path file, Path root, String source) throws Exception {
        Files.createDirectories(file.getParent());
        Files.writeString(file, source);
        lsp.openDocument(file, root, "java", source);
        for (FakeLanguageServer fake : fakes) {
            fake.executeCommandHandler = params -> {
                commands.add(params);
                Function<ExecuteCommandParams, Object> reply = replies.get(params.getCommand());
                return reply == null ? null : reply.apply(params);
            };
        }
    }

    private Map<String, Object> launch() throws Exception {
        FakeDebugAdapter.Session session;
        try {
            session = adapter.awaitSession();
        } catch (AssertionError e) {
            throw new AssertionError("no debug session was started; errors=" + errors + " commands=" + names(), e);
        }
        session.awaitRequest("launch");
        assertEquals(List.of(), errors);
        lastSession = session;
        return session.launchArgs;
    }

    private FakeDebugAdapter.Session lastSession;

    private List<String> names() {
        return commands.stream().map(ExecuteCommandParams::getCommand).toList();
    }

    private List<Object> args(String command) {
        return commands.stream()
                .filter(c -> command.equals(c.getCommand()))
                .findFirst()
                .orElseThrow(() -> new AssertionError(command + " was never sent; sent " + names()))
                .getArguments();
    }

    private static String arg(Object o) {
        return String.valueOf(o).replace("\"", "");
    }

    private static Map<String, Object> mainClass(String mainClass, String project, Path file) {
        return Map.of("mainClass", mainClass, "projectName", project, "filePath", file.toString());
    }

    private static String javaExec() {
        boolean windows = System.getProperty("os.name", "").toLowerCase().contains("win");
        return Path.of(System.getProperty("java.home"), "bin", windows ? "java.exe" : "java")
                .toString();
    }

    private static void awaitTrue(BooleanSupplier condition, String what) throws Exception {
        Await.until(condition, "until " + what, Duration.ofSeconds(30));
    }

    /** The session's class folder holds the class file of {@code fqn}. */
    private static boolean holdsClass(Map<String, Object> launch, String fqn) {
        List<?> classPaths = (List<?>) launch.get("classPaths");
        return classPaths.stream()
                .anyMatch(
                        p -> Files.isRegularFile(Path.of(String.valueOf(p)).resolve(fqn.replace('.', '/') + ".class")));
    }

    // --- A1: a packaged class in a plain folder ------------------------------------------------------

    /**
     * jdtls guessed {@code src/demo} as the source folder of {@code src/demo/Main.java} (package {@code demo})
     * and named the class {@code Main}: the launch asked for a class that does not exist. Now jdtls is told the
     * right folder, and the class is launched by the package the file declares.
     */
    @Test
    void aPackagedClassInAPlainFolderLaunchesByItsPackageAndFixesJdtlsSourceFolder() throws Exception {
        Path project = Files.createDirectories(dir.resolve("project"));
        Path file = project.resolve("src/demo/Main.java");
        Path helper = project.resolve("src/demo/Helper.java");
        Files.createDirectories(helper.getParent());
        Files.writeString(helper, "package demo;\nclass Helper { static int one() { return 1; } }\n");
        open(
                file,
                project,
                "package demo;\n\npublic class Main {\n    public static void main(String[] args) {\n"
                        + "        System.out.println(Helper.one());\n    }\n}\n");
        Path emptyBin = Files.createDirectories(dir.resolve("ws/project_1/bin"));
        replies.put(
                "java.project.listSourcePaths",
                p -> Map.of(
                        "status",
                        true,
                        "data",
                        List.of(Map.of("path", file.getParent().toString()))));
        replies.put("java.project.addToSourcePath", p -> Map.of("status", true));
        replies.put("java.project.removeFromSourcePath", p -> Map.of("status", true));
        replies.put("vscode.java.resolveMainClass", p -> List.of(mainClass("Main", "project_1", file)));
        replies.put("vscode.java.resolveClasspath", p -> List.of(List.of(), List.of(emptyBin.toString())));

        onFx(() -> dap.startLaunch(file, "java", noPicker, javaExec(), null));

        Map<String, Object> launch = launch();
        assertEquals("demo.Main", launch.get("mainClass"), "the class the file declares, not jdtls's guess");
        assertTrue(holdsClass(launch, "demo.Main"), "compiled with its package's other classes: " + launch);
        assertEquals( // the folder's real path, as jdtls reports its own (macOS: /var is /private/var)
                project.resolve("src").toRealPath().toUri().toString(),
                arg(args("java.project.addToSourcePath").get(0)));
        assertEquals(
                file.getParent().toUri().toString(),
                arg(args("java.project.removeFromSourcePath").get(0)));
        List<String> order = names();
        assertTrue(
                order.indexOf("java.project.removeFromSourcePath") < order.indexOf("vscode.java.resolveMainClass"),
                "jdtls knows the right folder before it is asked for the main class: " + order);
    }

    /**
     * In a No Project window jdtls's workspace is the file's own folder: the right source folder is outside it
     * and cannot be added. The wrong one must then stay (removing it left jdtls with no folder at all), and the
     * launch still runs the declared class.
     */
    @Test
    void aSourceFolderJdtlsCannotTakeLeavesItsGuessAlone() throws Exception {
        Path file = dir.resolve("loose/src/demo/Main.java");
        open(
                file,
                file.getParent(),
                "package demo;\npublic class Main {\n    public static void main(String[] a) {}\n}\n");
        Path emptyBin = Files.createDirectories(dir.resolve("ws/demo_1/bin"));
        replies.put(
                "java.project.listSourcePaths",
                p -> Map.of(
                        "status",
                        true,
                        "data",
                        List.of(Map.of("path", file.getParent().toString()))));
        replies.put("java.project.addToSourcePath", p -> Map.of("status", false, "message", "not in a workspace"));
        replies.put("vscode.java.resolveMainClass", p -> List.of(mainClass("Main", "demo_1", file)));
        replies.put("vscode.java.resolveClasspath", p -> List.of(List.of(), List.of(emptyBin.toString())));

        onFx(() -> dap.startLaunch(file, "java", noPicker, javaExec(), null));

        Map<String, Object> launch = launch();
        assertEquals("demo.Main", launch.get("mainClass"));
        assertFalse(names().contains("java.project.removeFromSourcePath"), names().toString());
    }

    // --- A3: the file's own main ------------------------------------------------------------------------

    /** A script beside a Maven project, with its own main: the project's only main class used to run instead. */
    @Test
    void aFileWithItsOwnMainOutsideTheSourceFoldersDebugsThatFile() throws Exception {
        Path project = Files.createDirectories(dir.resolve("proj"));
        Path tool = project.resolve("scripts/Tool.java");
        open(tool, project, "public class Tool {\n    public static void main(String[] args) {}\n}\n");
        Path appMain = project.resolve("src/main/java/app/Main.java");
        Path classes = Files.createDirectories(project.resolve("target/classes"));
        replies.put("vscode.java.resolveMainClass", p -> List.of(mainClass("app.Main", "app", appMain)));
        replies.put("vscode.java.resolveClasspath", p -> List.of(List.of(), List.of(classes.toString())));

        onFx(() -> dap.startLaunch(tool, "java", noPicker, javaExec(), project));

        Map<String, Object> launch = launch();
        assertEquals("Tool", launch.get("mainClass"));
        assertTrue(holdsClass(launch, "Tool"));
        assertEquals(project.toString(), launch.get("cwd"), "a project's program runs in the project root");
    }

    /**
     * Debug from a plain-folder file with no main: the folder's only main class is debugged — compiled first
     * (jdtls never builds it), and said so — where it used to end in ClassNotFoundException.
     */
    @Test
    void aFileWithoutMainDebugsTheFoldersOnlyMainCompiledAndSaysSo() throws Exception {
        Path folder = Files.createDirectories(dir.resolve("plain"));
        Path main = folder.resolve("Main.java");
        Files.writeString(main, "public class Main {\n    public static void main(String[] args) {}\n}\n");
        Path util = folder.resolve("Util.java");
        open(util, folder, "public class Util {\n    static int one() { return 1; }\n}\n");
        Path emptyBin = Files.createDirectories(dir.resolve("ws/plain_1/bin"));
        replies.put("vscode.java.resolveMainClass", p -> List.of(mainClass("Main", "plain_1", main)));
        replies.put("vscode.java.resolveClasspath", p -> List.of(List.of(), List.of(emptyBin.toString())));

        onFx(() -> dap.startLaunch(util, "java", noPicker, javaExec(), null));

        Map<String, Object> launch = launch();
        assertEquals("Main", launch.get("mainClass"));
        assertTrue(holdsClass(launch, "Main"), "Main was compiled: " + launch);
        assertTrue(
                console.stream()
                        .anyMatch(l -> l.startsWith("console:") && l.contains("Util.java") && l.contains("Main")),
                "the console says which program runs: " + console);
    }

    // --- review 2, A101: never an old class of jdtls's ---------------------------------------------------

    /** jdtls's output already holds Main.class (jdtls builds it at import), as stale as it may be. */
    private Path staleBin(Path folder, Path main) throws Exception {
        Path bin = Files.createDirectories(dir.resolve("ws/old_1/bin"));
        Files.writeString(bin.resolve("Main.class"), "old bytes, built before the last edit");
        replies.put("vscode.java.resolveMainClass", p -> List.of(mainClass("Main", "old_1", main)));
        replies.put("vscode.java.resolveClasspath", p -> List.of(List.of(), List.of(bin.toString())));
        return bin;
    }

    /**
     * A class file in jdtls's output is no reason to launch it: jdtls built that output once, at import, and every
     * later launch ran the code as it was then. With no build for this launch, the file is compiled.
     */
    @Test
    void anOldClassInJdtlsOutputIsNeverLaunchedWithoutABuild() throws Exception {
        Path folder = Files.createDirectories(dir.resolve("old"));
        Path main = folder.resolve("Main.java");
        open(main, folder, "public class Main {\n    public static void main(String[] args) {}\n}\n");
        Path bin = staleBin(folder, main);

        onFx(() -> dap.startLaunch(main, "java", noPicker, javaExec(), null));

        Map<String, Object> launch = launch();
        List<?> classPaths = (List<?>) launch.get("classPaths");
        assertFalse(classPaths.contains(bin.toString()), "jdtls's old output is not launched: " + classPaths);
        assertTrue(holdsClass(launch, "Main"), "the file was compiled for this launch: " + launch);
    }

    /** Right after jdtls's build for this launch succeeded, its output is current and is what runs. */
    @Test
    void jdtlsOutputIsLaunchedRightAfterItsBuild() throws Exception {
        Path folder = Files.createDirectories(dir.resolve("built"));
        Path main = folder.resolve("Main.java");
        open(main, folder, "public class Main {\n    public static void main(String[] args) {}\n}\n");
        Path bin = staleBin(folder, main);

        onFx(() -> {
            dap.setLooseClassesBuilt(true);
            dap.startLaunch(main, "java", noPicker, javaExec(), null);
        });

        assertEquals(List.of(bin.toString()), launch().get("classPaths"));
    }

    // --- A5: compile errors ---------------------------------------------------------------------------

    /** javac's report goes to the Debug console, where its file:line opens the file; the status says where. */
    @Test
    void aCompileErrorIsShownInTheConsole() throws Exception {
        Path folder = Files.createDirectories(dir.resolve("broken"));
        Path file = folder.resolve("Broken.java");
        open(
                file,
                folder,
                "public class Broken {\n    public static void main(String[] args) {\n        int x = \"no\";\n    }\n}\n");

        onFx(() -> dap.startLaunch(file, "java", noPicker, javaExec(), null));

        awaitTrue(() -> !errors.isEmpty(), "the launch failed");
        String report = String.join("", console);
        assertTrue(report.contains("stderr:"), "as error output: " + console);
        assertTrue(report.contains(file + ":3: error"), "javac's file:line is in the console: " + report);
        assertTrue(StackTraceLinks.parse(file + ":3: error: incompatible types") != null, "and is a link");
        assertTrue(errors.get(0).contains("Broken.java"), errors.toString());
        assertFalse(errors.get(0).contains("incompatible"), "the status line says where, not the whole report");
    }

    // --- D6: overlapping launches ---------------------------------------------------------------------

    /**
     * A launch that already compiled its classes, but has no adapter yet, is replaced by another: its folder
     * used to be forgotten and left behind in the temp folder.
     */
    @Test
    void aSecondLaunchReleasesTheFirstLaunchsCompiledClasses() throws Exception {
        Path folder = Files.createDirectories(dir.resolve("two"));
        Path first = folder.resolve("FirstOne.java");
        Path second = folder.resolve("SecondOne.java");
        Files.writeString(second, "public class SecondOne {\n    public static void main(String[] a) {}\n}\n");
        open(first, folder, "public class FirstOne {\n    public static void main(String[] a) {}\n}\n");
        Path tmp = Path.of(System.getProperty("java.io.tmpdir"));
        lsp.openDocument(second, folder, "java", Files.readString(second));

        // The first launch compiles (no main class from jdtls: the compile path). It is then held where it has kept
        // its folder, so the second launch starts before the first one reaches its adapter.
        CountDownLatch compiled = new CountDownLatch(1);
        CountDownLatch secondStarted = new CountDownLatch(1);
        dap.compiledForTest = () -> {
            compiled.countDown();
            try {
                secondStarted.await(60, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        };
        try {
            onFx(() -> dap.startLaunch(first, "java", noPicker, javaExec(), null));
            awaitTrue(() -> names().contains("vscode.java.resolveMainClass"), "the first launch asked jdtls");
            assertTrue(compiled.await(60, TimeUnit.SECONDS), "the first launch compiled");
            onFx(() -> {
                Path kept = FxlessAccess.compilationDirectory(dap);
                assertTrue(kept != null && Files.isRegularFile(kept.resolve("FirstOne.class")), "first compiled");
                firstDir[0] = kept;
                dap.startLaunch(second, "java", noPicker, javaExec(), null);
            });
        } finally {
            dap.compiledForTest = null;
            secondStarted.countDown();
        }

        assertEquals("SecondOne", launch().get("mainClass"));
        awaitTrue(() -> !Files.exists(firstDir[0]), "the first launch's classes are removed: " + firstDir[0]);
        assertTrue(firstDir[0].startsWith(tmp) || Files.notExists(firstDir[0]));
    }

    private final Path[] firstDir = new Path[1];

    private final List<List<String>> runtimes = new CopyOnWriteArrayList<>();

    /**
     * With the program console off java-debug starts the program, and its {@code exited} event says 0 whatever
     * the program exited with: the console says the program ended, not a code that is not the program's (A10).
     */
    @Test
    void javaDebugsExitCodeIsNotPassedOffAsTheProgramsOwn() throws Exception {
        Path folder = Files.createDirectories(dir.resolve("exit"));
        Path file = folder.resolve("Quit.java");
        open(file, folder, "public class Quit {\n    public static void main(String[] a) { System.exit(3); }\n}\n");

        onFx(() -> dap.startLaunch(file, "java", noPicker, javaExec(), null));
        launch();
        FakeDebugAdapter.Session session = lastSession;
        session.exited(0);
        session.terminate();

        awaitTrue(() -> console.contains("console:The program ended.\n"), "the end is said: " + console);
        assertFalse(console.stream().anyMatch(l -> l.startsWith("exit:")), console.toString());
    }

    /**
     * java-debug's {@code exited} carries 0 whatever the program exited with, and the program is a child of
     * jdtls. With the program console off it is now started through a wrapper that records its real code: the
     * console says "exited with 3" for {@code System.exit(3)}. The arguments reach the
     * program untouched, and the runtime version is read from the real java, never through the wrapper.
     */
    @Test
    @org.junit.jupiter.api.condition.DisabledOnOs(OS.WINDOWS)
    void theRealExitCodeIsReportedWhenTheAdapterStartsTheProgram() throws Exception {
        Path folder = Files.createDirectories(dir.resolve("wrapped"));
        Path file = folder.resolve("Quit.java");
        open(
                file,
                folder,
                "public class Quit {\n    public static void main(String[] a) {\n"
                        + "        System.out.println(String.join(\"|\", a));\n        System.exit(3);\n    }\n}\n");

        onFx(() -> dap.startLaunch(file, "java", noPicker, javaExec(), null));
        Map<String, Object> launch = launch();
        String wrapper = String.valueOf(launch.get("javaExec"));
        assertFalse(wrapper.equals(javaExec()), "the program is started through the wrapper: " + wrapper);
        assertTrue(
                Path.of(wrapper).getParent().getFileName().toString().equals("bin"),
                "java-debug runs <home>/bin/<name>");
        awaitTrue(() -> !runtimes.isEmpty(), "the runtime chip asked");
        assertEquals(List.of(javaExec()), runtimes.get(0), "the version comes from the real java");

        // What java-debug does: run javaExec with the JVM and program arguments.
        String classes = String.valueOf(((List<?>) launch.get("classPaths")).get(0));
        Process p = new ProcessBuilder(wrapper, "-cp", classes, "Quit", "a b", "\"q\"", "$HOME", "ünï", "")
                .redirectErrorStream(true)
                .start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(3, p.waitFor(), "the wrapper exits as the program did");
        assertEquals("a b|\"q\"|$HOME|ünï|\n", out, "every argument as it was given");
        lastSession.exited(0);
        lastSession.terminate();

        awaitTrue(() -> console.contains("exit:3"), "the real exit code is reported: " + console);
        assertFalse(console.contains("console:The program ended.\n"), console.toString());
        awaitTrue(() -> !Files.exists(Path.of(wrapper).getParent().getParent()), "the wrapper's folder is removed");
    }
}
