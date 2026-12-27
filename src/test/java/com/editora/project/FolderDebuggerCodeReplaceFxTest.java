package com.editora.project;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import javafx.application.Platform;

import com.editora.dap.DapManager;
import com.editora.dap.FakeDebugAdapter;
import com.editora.i18n.Messages;
import com.editora.lsp.FakeLanguageServer;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspTestHooks;
import com.editora.testkit.Await;
import org.eclipse.lsp4j.ExecuteCommandParams;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Hot code replace of the agent's writes (docs/ade-debugger.md §2h, decision 10): a Java file written through the
 * folder's writer reaches the folder's running Java session as Settings say: {@code AUTO} has jdtls build and
 * java-debug load it at once, {@code MANUAL} waits for Apply Code Changes, {@code OFF} keeps the old code. Each outcome
 * is a console line, and the next debug tool result carries it once. jdtls is a fake, the adapter {@link
 * FakeDebugAdapter}.
 */
@Tag("fx")
class FolderDebuggerCodeReplaceFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        Messages.init("en");
        FxToolkit.registerPrimaryStage();
    }

    @TempDir
    Path dir;

    private FakeDebugAdapter adapter;
    private LspManager lsp;
    private FolderDebugger debugger;
    private List<FakeLanguageServer> fakes;
    private final Map<String, Function<ExecuteCommandParams, Object>> replies = new HashMap<>();
    private Path root;
    private Path file;

    @BeforeEach
    void setUp() throws Exception {
        adapter = new FakeDebugAdapter(false);
        lsp = new LspManager((f, d) -> {}, (t, m) -> {});
        fakes = LspTestHooks.useFakeSessionsWithRawRequests(lsp, LspTestHooks.caps());
        lsp.configure(true, Map.of("java", "jdtls"));
        replies.put("vscode.java.startDebugSession", p -> adapter.port());
        root = dir.resolve("proj");
        file = root.resolve("src/main/java/App.java");
        Files.createDirectories(file.getParent());
        String source = "public class App {\n  public static void main(String[] a) {\n    int x = 1;\n  }\n}\n";
        Files.writeString(file, source);
        lsp.openDocument(file, root, "java", source);
        for (FakeLanguageServer fake : fakes) {
            fake.executeCommandHandler = params -> {
                Function<ExecuteCommandParams, Object> reply = replies.get(params.getCommand());
                return reply == null ? null : reply.apply(params);
            };
            fake.rawHandler = raw -> "java/buildWorkspace".equals(raw.method()) ? 1 : null;
        }
        Path classes = Files.createDirectories(root.resolve("target/classes"));
        Files.writeString(classes.resolve("App.class"), "compiled");
        replies.put(
                "vscode.java.resolveMainClass",
                p -> List.of(Map.of("mainClass", "App", "projectName", "proj", "filePath", file.toString())));
        replies.put("vscode.java.resolveClasspath", p -> List.of(List.of(), List.of(classes.toString())));
        replies.put("vscode.java.resolveJavaExecutable", p -> "/opt/jdk/bin/java");
        debugger = new FolderDebugger(root, new FolderDebugger.Setup() {
            private @Nullable DapManager template;

            @Override
            public DapManager manager() {
                DapManager first = template;
                if (first == null) {
                    first = new DapManager(lsp);
                    first.configure(true, dir.resolve("no-plugin-here").toString());
                    first.setServerProvidesJavaDebug(true);
                    template = first;
                }
                return first.newSession();
            }

            @Override
            public FolderBreakpoints breakpoints() {
                return new FolderDebuggerTest.FakeBreakpoints();
            }

            @Override
            public AutoCloseable keepAlive() {
                return () -> {};
            }
        });
    }

    @AfterEach
    void tearDown() throws Exception {
        onFx(() -> {
            debugger.stopAll();
            return null;
        });
        lsp.shutdownAll();
        adapter.close();
    }

    @Test
    void automaticallyTheWrittenEditIsLoadedAndTheNextToolResultSaysSo() throws Exception {
        FakeDebugAdapter.Session session = launch();
        session.redefineAnswer = Map.of("changedClasses", List.of("App"));
        DebugModel model = onFx(() -> debugger.sessions().get(0));

        onFx(() -> {
            debugger.sourceWritten(file, DapManager.CodeReplaceMode.AUTO);
            return null;
        });
        session.awaitRequest("redefineClasses");
        await("the console says it", () -> model.console().stream().anyMatch(l -> l.contains("now has the edits")));
        String note = onFx(model::takeCodeReplaceNote);
        assertNotNull(note, "the next debug tool result tells the agent");
        assertTrue(note.contains("App.java"), note);
        assertNull(onFx(model::takeCodeReplaceNote), "once");
        assertFalse(onFx(model::codeChangesWaiting));
    }

    @Test
    void manuallyTheEditWaitsForApplyCodeChangesAndOffKeepsTheOldCode() throws Exception {
        FakeDebugAdapter.Session session = launch();
        session.redefineAnswer = Map.of("changedClasses", List.of("App"));
        DebugModel model = onFx(() -> debugger.sessions().get(0));

        onFx(() -> {
            debugger.sourceWritten(file, DapManager.CodeReplaceMode.OFF);
            debugger.sourceWritten(root.resolve("README.md"), DapManager.CodeReplaceMode.AUTO);
            return null;
        });
        assertFalse(onFx(model::codeChangesWaiting), "off, and a file that is not Java: nothing waits");
        assertNull(onFx(model::takeCodeReplaceNote));

        onFx(() -> {
            debugger.sourceWritten(file, DapManager.CodeReplaceMode.MANUAL);
            return null;
        });
        assertTrue(onFx(model::codeChangesWaiting), "the pane offers Apply Code Changes");
        String waiting = onFx(model::takeCodeReplaceNote);
        assertNotNull(waiting);
        assertTrue(waiting.contains("not in the running program yet"), waiting);
        assertFalse(session.requests.contains("redefineClasses"), "nothing loaded until the user applies it");

        assertTrue(onFx(model::applyCodeChanges));
        session.awaitRequest("redefineClasses");
        await("applied", () -> model.console().stream().anyMatch(l -> l.contains("now has the edits")));
        assertFalse(onFx(model::codeChangesWaiting));
        assertFalse(onFx(model::applyCodeChanges), "nothing left to apply");
    }

    /** An edit made while the one before it was being built was kept as waiting, and nothing ever loaded it. */
    @Test
    void anEditMadeWhileAReplaceRunsIsLoadedAfterIt() throws Exception {
        FakeDebugAdapter.Session session = launch();
        session.redefineAnswer = Map.of("changedClasses", List.of("App"));
        DebugModel model = onFx(() -> debugger.sessions().get(0));
        CompletableFuture<Object> slowBuild = new CompletableFuture<>();
        for (FakeLanguageServer fake : fakes) {
            fake.rawHandler = raw -> "java/buildWorkspace".equals(raw.method()) ? slowBuild : null;
        }

        onFx(() -> {
            debugger.sourceWritten(file, DapManager.CodeReplaceMode.AUTO);
            debugger.sourceWritten(root.resolve("src/main/java/Second.java"), DapManager.CodeReplaceMode.AUTO);
            return null;
        });
        slowBuild.complete(1);

        session.awaitRequests("redefineClasses", 2);
        await(
                "the second edit's outcome is said",
                () -> model.console().stream()
                        .anyMatch(l -> l.contains("now has the edits") && l.contains("Second.java")));
        String note = onFx(model::takeCodeReplaceNote);
        assertNotNull(note);
        assertTrue(note.contains("App.java, Second.java"), "the agent hears of both edits: " + note);
        assertFalse(onFx(model::codeChangesWaiting), "nothing is left waiting");
    }

    /** Several edits go by before the agent asks: it must not read "now has the edits" alone after a refusal. */
    @Test
    void aRefusedEditIsStillToldAfterALaterOneWasLoaded() throws Exception {
        FakeDebugAdapter.Session session = launch();
        DebugModel model = onFx(() -> debugger.sessions().get(0));
        session.redefineAnswer = Map.of("changedClasses", List.of("App"));
        write(file);
        awaitLine(model, "now has the edits to App.java"); // an earlier edit of the file, loaded and not yet told
        session.redefineAnswer = Map.of("changedClasses", List.of(), "errorMessage", "add method not implemented");
        write(file);
        await(
                "refused",
                () -> model.console().stream().anyMatch(l -> l.contains("could not take the edits to App.java")));

        session.redefineAnswer = Map.of("changedClasses", List.of("Second"));
        write(root.resolve("src/main/java/Second.java"));
        await(
                "loaded",
                () -> model.console().stream()
                        .anyMatch(l -> l.contains("now has the edits") && l.contains("Second.java")));

        String note = onFx(model::takeCodeReplaceNote);
        assertNotNull(note);
        assertTrue(note.contains("could not take the edits to App.java"), note);
        assertTrue(note.contains("now has the edits to Second.java"), note);

        session.redefineAnswer = Map.of("changedClasses", List.of("App"));
        write(file);
        String[] next = {null};
        await("the later outcome kept for the agent", () -> (next[0] = model.takeCodeReplaceNote()) != null);
        assertFalse(next[0].contains("could not take"), "a refusal is told once: " + next[0]);
    }

    /** The first replace's build has both files, so the second finds nothing new: the program has both all the same. */
    @Test
    void twoEditsLoadedByOneBuildAreBothTold() throws Exception {
        FakeDebugAdapter.Session session = launch();
        DebugModel model = onFx(() -> debugger.sessions().get(0));
        session.redefineAnswer = Map.of("changedClasses", List.of("App", "Second"));
        write(file);
        awaitLine(model, "now has the edits");
        session.redefineAnswer = Map.of("changedClasses", List.of());
        write(root.resolve("src/main/java/Second.java"));
        awaitLine(model, "nothing the running program");

        String note = onFx(model::takeCodeReplaceNote);
        assertNotNull(note);
        assertTrue(note.contains("now has the edits to App.java, Second.java"), note);
    }

    /** A file that did not compile is loaded with the one that mends it, and that replace speaks for both. */
    @Test
    void anEditThatDidNotCompileIsToldOnceAnotherMendsIt() throws Exception {
        FakeDebugAdapter.Session session = launch();
        DebugModel model = onFx(() -> debugger.sessions().get(0));
        session.redefineAnswer = Map.of("changedClasses", List.of("App", "Second"));
        fakes.forEach(fake -> fake.rawHandler = raw -> "java/buildWorkspace".equals(raw.method()) ? 2 : null);
        write(file);
        awaitLine(model, "does not compile");
        assertFalse(session.requests.contains("redefineClasses"));

        fakes.forEach(fake -> fake.rawHandler = raw -> "java/buildWorkspace".equals(raw.method()) ? 1 : null);
        write(root.resolve("src/main/java/Second.java"));
        session.awaitRequest("redefineClasses");
        awaitLine(model, "now has the edits to App.java, Second.java");
    }

    private static void awaitLine(DebugModel model, String text) throws InterruptedException {
        await(text, () -> model.console().stream().anyMatch(l -> l.contains(text)));
    }

    private void write(Path source) throws Exception {
        onFx(() -> {
            debugger.sourceWritten(source, DapManager.CodeReplaceMode.AUTO);
            return null;
        });
    }

    @Test
    void eachOutcomeIsSaidInALine() {
        List<Path> files = List.of(Path.of("App.java"));
        assertTrue(DebugModel.codeReplaceLine(
                        new DapManager.CodeReplaceOutcome(DapManager.CodeReplaceResult.COMPILE_ERRORS, List.of(), null),
                        files)
                .contains("does not compile"));
        assertTrue(DebugModel.codeReplaceLine(
                        new DapManager.CodeReplaceOutcome(
                                DapManager.CodeReplaceResult.FAILED, List.of(), "Add method not implemented"),
                        files)
                .contains("Add method not implemented"));
        assertTrue(DebugModel.codeReplaceLine(
                        new DapManager.CodeReplaceOutcome(DapManager.CodeReplaceResult.NO_SESSION, List.of(), null),
                        files)
                .contains("ended"));
    }

    // --- harness --------------------------------------------------------------------------------------

    /** Starts the folder's Java session on {@link #file}, as a launch through jdtls, and waits for it to run. */
    private FakeDebugAdapter.Session launch() throws Exception {
        DebugModel model = onFx(() -> debugger.start(
                new DebugLaunch() {
                    @Override
                    public String label() {
                        return "App";
                    }

                    @Override
                    public @Nullable Runnable start(DapManager dap, Consumer<String> failed) {
                        dap.startLaunch(file, "java", (o, c) -> c.accept(null), "", root);
                        return null;
                    }
                },
                FolderDebugger.USER));
        FakeDebugAdapter.Session session = adapter.awaitSession();
        session.awaitRequest("launch");
        await("running", () -> "RUNNING".equals(model.state()));
        return session;
    }

    private static void await(String what, BooleanSupplier condition) throws InterruptedException {
        Await.until(
                () -> {
                    try {
                        return onFx(condition::getAsBoolean);
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                },
                what,
                Duration.ofSeconds(20));
    }

    private static <T> T onFx(Supplier<T> task) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(task.get());
            } catch (Throwable t) {
                result.completeExceptionally(t);
            }
        });
        return result.get(20, TimeUnit.SECONDS);
    }
}
