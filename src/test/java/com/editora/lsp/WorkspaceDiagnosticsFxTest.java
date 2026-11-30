package com.editora.lsp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import javafx.application.Platform;

import com.editora.testkit.Await;
import com.editora.text.LspDiagnostic;
import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.DiagnosticRegistrationOptions;
import org.eclipse.lsp4j.DiagnosticServerCancellationData;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.ProgressParams;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.WorkspaceDiagnosticReport;
import org.eclipse.lsp4j.WorkspaceDiagnosticReportPartialResult;
import org.eclipse.lsp4j.WorkspaceDocumentDiagnosticReport;
import org.eclipse.lsp4j.WorkspaceFullDocumentDiagnosticReport;
import org.eclipse.lsp4j.WorkspaceUnchangedDocumentDiagnosticReport;
import org.eclipse.lsp4j.jsonrpc.ResponseErrorException;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.eclipse.lsp4j.jsonrpc.messages.ResponseError;
import org.eclipse.lsp4j.jsonrpc.messages.ResponseErrorCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code workspace/diagnostic} through the manager, against a fake server that holds the request open as Pyright does
 * and streams its reports as partial results: when it is asked, where the reports go, and how a held request is
 * cancelled, replaced and retried.
 */
@Tag("fx")
class WorkspaceDiagnosticsFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @TempDir
    Path root;

    private LspManager manager;
    private final List<FakeLanguageServer> fakes = new CopyOnWriteArrayList<>();
    private final Map<Path, List<LspDiagnostic>> delivered = new java.util.concurrent.ConcurrentHashMap<>();
    private final List<Path> deliveries = new CopyOnWriteArrayList<>();
    private ServerCapabilities capabilities = capabilities(true);
    private Path file;
    private Path closed;

    private static ServerCapabilities capabilities(boolean workspace) {
        var caps = new ServerCapabilities();
        var provider = new DiagnosticRegistrationOptions(true, workspace);
        provider.setIdentifier("fake");
        caps.setDiagnosticProvider(provider);
        return caps;
    }

    @BeforeEach
    void setUp() throws Exception {
        manager = new LspManager(
                (path, diagnostics) -> {
                    delivered.put(path, diagnostics);
                    deliveries.add(path);
                },
                (type, message) -> {});
        manager.setOpenDocumentDiagnosticsOnly(true); // the Problems window's default scope
        manager.setSessionStarterForTest(session -> {
            FakeLanguageServer fake = new FakeLanguageServer();
            fakes.add(fake);
            session.attachForTest(fake, capabilities);
        });
        manager.configure(true, Map.of("java", "jdtls"));
        file = root.resolve("A.java");
        Files.writeString(file, "class A {}\n");
        closed = root.resolve("B.java");
        Files.writeString(closed, "class B {}\n");
    }

    @AfterEach
    void tearDown() {
        manager.shutdownAll();
    }

    private FakeLanguageServer open() {
        manager.openDocument(file, root, "java", "class A {}");
        return fakes.get(0);
    }

    private LanguageServerSession session() {
        return manager.sessionForTest(file);
    }

    private static void drainFx() throws Exception {
        var barrier = new CountDownLatch(1);
        Platform.runLater(barrier::countDown);
        assertTrue(barrier.await(10, TimeUnit.SECONDS));
    }

    private static void waitFor(BooleanSupplier condition, String what) throws Exception {
        Await.until(condition, what);
    }

    /** How many scheduled asks of the server of {@code file} have run: the witness that a debounce has passed. */
    private long fired() {
        var state = manager.workspaceDiagnosticsStateForTest(file);
        assertNotNull(state);
        synchronized (state) {
            return state.fired;
        }
    }

    private static Diagnostic problem(String message) {
        return new Diagnostic(new Range(new Position(0, 0), new Position(0, 5)), message);
    }

    private static WorkspaceDocumentDiagnosticReport full(
            Path path, Integer version, String resultId, Diagnostic... items) {
        var report = new WorkspaceFullDocumentDiagnosticReport(List.of(items), LspManager.uri(path), version);
        report.setResultId(resultId);
        return new WorkspaceDocumentDiagnosticReport(report);
    }

    private static WorkspaceDocumentDiagnosticReport unchanged(Path path, String resultId) {
        return new WorkspaceDocumentDiagnosticReport(
                new WorkspaceUnchangedDocumentDiagnosticReport(resultId, LspManager.uri(path), null));
    }

    /** Plays the server streaming {@code items} as a partial result of its {@code n}-th workspace request. */
    private void stream(FakeLanguageServer fake, int n, WorkspaceDocumentDiagnosticReport... items) {
        var token = fake.workspaceDiagnosticPulls.get(n).getPartialResultToken();
        var json =
                LanguageServerSession.LSP_GSON.toJsonTree(new WorkspaceDiagnosticReportPartialResult(List.of(items)));
        session().notifyProgress(new ProgressParams(token, Either.forRight(json)));
    }

    private FakeLanguageServer openInProjectScope() throws Exception {
        FakeLanguageServer fake = open();
        manager.setOpenDocumentDiagnosticsOnly(false);
        waitFor(() -> fake.workspaceDiagnosticPulls.size() == 1, "the workspace request");
        return fake;
    }

    @Test
    void askedOnlyWhileProblemsShowsTheWholeProject() throws Exception {
        FakeLanguageServer fake = open();
        manager.saveDocument(file);
        assertNull(manager.workspaceDiagnosticsStateForTest(file), "open-files scope schedules nothing");
        assertEquals(0, fake.workspaceDiagnosticPulls.size(), "open-files scope asks nothing of the workspace");

        manager.setOpenDocumentDiagnosticsOnly(false);
        waitFor(() -> fake.workspaceDiagnosticPulls.size() == 1, "the workspace request");
        var params = fake.workspaceDiagnosticPulls.get(0);
        assertEquals("fake", params.getIdentifier());
        assertNotNull(params.getPartialResultToken(), "results are asked for in parts");
        assertEquals(List.of(), params.getPreviousResultIds());
    }

    @Test
    void aServerWithoutWorkspaceDiagnosticsIsNotAsked() throws Exception {
        capabilities = capabilities(false);
        FakeLanguageServer fake = open();
        manager.setOpenDocumentDiagnosticsOnly(false);
        manager.refreshWorkspaceDiagnostics(file);
        assertNull(manager.workspaceDiagnosticsStateForTest(file), "nothing is scheduled for it");
        assertEquals(0, fake.workspaceDiagnosticPulls.size());
        assertFalse(manager.workspaceDiagnosticsFor(file));
    }

    @Test
    void streamedReportsForClosedFilesReachTheProblemsStore() throws Exception {
        FakeLanguageServer fake = openInProjectScope();
        Path clean = root.resolve("C.java");

        stream(fake, 0, full(closed, null, "r1", problem("boom")), full(clean, null, "r2"));
        drainFx();

        assertEquals(List.of(closed), deliveries, "a clean file that showed nothing costs the FX thread nothing");
        assertEquals("boom", delivered.get(closed).get(0).message());
        assertFalse(fake.workspaceDiagnosticReplies.get(0).isDone(), "the request is still held open");

        stream(fake, 0, unchanged(closed, "r1"));
        stream(fake, 0, full(closed, null, "r3")); // fixed on disk
        drainFx();
        assertEquals(List.of(closed, closed), deliveries, "an unchanged report leaves it; a clean one clears it");
        assertEquals(List.of(), delivered.get(closed));
    }

    @Test
    void anOpenDocumentKeepsItsOwnReportOverAStaleWorkspaceOne() throws Exception {
        FakeLanguageServer fake = openInProjectScope();
        Integer current = session().documentVersion(LspManager.uri(file));
        assertNotNull(current);

        stream(fake, 0, full(file, null, "x1", problem("unversioned")));
        stream(fake, 0, full(file, current - 1, "x2", problem("older")));
        drainFx();
        assertEquals(List.of(), deliveries, "a report not on the version the editor holds never replaces its own");

        stream(fake, 0, full(file, current, "x3", problem("current")));
        drainFx();
        assertEquals("current", delivered.get(file).get(0).message());
    }

    @Test
    void aHeldRequestIsNotRepeatedOnSaveButIsAfterItAnswers() throws Exception {
        FakeLanguageServer fake = openInProjectScope();
        stream(fake, 0, full(closed, null, "r1", problem("boom")));
        long before = fired();
        manager.saveDocument(file);
        waitFor(() -> fired() > before, "the save's debounced ask");
        assertEquals(1, fake.workspaceDiagnosticPulls.size(), "the held request reports what the save changed");

        fake.workspaceDiagnosticReplies.get(0).complete(new WorkspaceDiagnosticReport(List.of()));
        manager.saveDocument(file);
        waitFor(() -> fake.workspaceDiagnosticPulls.size() == 2, "a request after the save");
        var previous = fake.workspaceDiagnosticPulls.get(1).getPreviousResultIds();
        assertEquals(1, previous.size(), "the shown file's result id is sent back");
        assertEquals(LspManager.uri(closed), previous.get(0).getUri());
        assertEquals("r1", previous.get(0).getValue());
        assertEquals(1, session().partialResultTokens(), "the answered request's token is dropped");
    }

    @Test
    void theServersRefreshCancelsTheHeldRequestAndAsksAfresh() throws Exception {
        FakeLanguageServer fake = openInProjectScope();
        session().refreshDiagnostics(); // workspace/diagnostic/refresh
        waitFor(() -> fake.workspaceDiagnosticPulls.size() == 2, "a fresh request");
        assertTrue(fake.workspaceDiagnosticReplies.get(0).isCancelled(), "the held one is cancelled");
        assertEquals(1, session().partialResultTokens(), "only the new request listens for parts");

        // a late part of the cancelled request is not taken for the new one's
        stream(fake, 0, full(closed, null, "late", problem("late")));
        drainFx();
        assertEquals(List.of(), deliveries);
    }

    @Test
    void buildWorkspaceAsksAfreshWhileOneIsHeld() throws Exception {
        FakeLanguageServer fake = openInProjectScope();
        manager.refreshWorkspaceDiagnostics(file);
        waitFor(() -> fake.workspaceDiagnosticPulls.size() == 2, "a fresh request");
        assertTrue(fake.workspaceDiagnosticReplies.get(0).isCancelled());
    }

    @Test
    void aServerCancelledRequestIsRetried() throws Exception {
        FakeLanguageServer fake = openInProjectScope();
        fake.workspaceDiagnosticReplies
                .get(0)
                .completeExceptionally(new ResponseErrorException(new ResponseError(
                        ResponseErrorCode.ServerCancelled, "busy", new DiagnosticServerCancellationData(true))));
        waitFor(() -> fake.workspaceDiagnosticPulls.size() == 2, "the retry");
    }

    @Test
    void aServerCancelledRequestThatSaysNotToRetriggerIsLeft() throws Exception {
        FakeLanguageServer fake = openInProjectScope();
        fake.workspaceDiagnosticReplies
                .get(0)
                .completeExceptionally(new ResponseErrorException(new ResponseError(
                        ResponseErrorCode.ServerCancelled, "no", new DiagnosticServerCancellationData(false))));
        var state = manager.workspaceDiagnosticsStateForTest(file);
        assertNotNull(state);
        synchronized (state) { // the failure was handled as it completed, on this thread
            assertNull(state.scheduled, "no retry is scheduled");
            assertNull(state.inFlight);
            assertEquals(1, state.retries);
        }
        assertEquals(1, fake.workspaceDiagnosticPulls.size());
    }

    @Test
    void narrowingTheScopeCancelsTheRequestAndForgetsItsResultIds() throws Exception {
        FakeLanguageServer fake = openInProjectScope();
        stream(fake, 0, full(closed, null, "r1", problem("boom")));
        manager.setOpenDocumentDiagnosticsOnly(true);
        assertTrue(fake.workspaceDiagnosticReplies.get(0).isCancelled(), "the server is told to stop");
        assertNull(manager.workspaceDiagnosticsStateForTest(file));
        assertEquals(0, session().partialResultTokens());

        manager.setOpenDocumentDiagnosticsOnly(false);
        waitFor(() -> fake.workspaceDiagnosticPulls.size() == 2, "asked again");
        assertEquals(
                List.of(),
                fake.workspaceDiagnosticPulls.get(1).getPreviousResultIds(),
                "Problems dropped the closed files' entries: an \"unchanged\" answer would leave them missing");
    }

    @Test
    void stoppingTheServerEndsTheHeldRequest() throws Exception {
        FakeLanguageServer fake = openInProjectScope();
        LanguageServerSession s = session();
        manager.shutdownAll();
        waitFor(() -> fake.workspaceDiagnosticReplies.get(0).isDone(), "the held request ends");
        assertEquals(0, s.partialResultTokens());
    }
}
