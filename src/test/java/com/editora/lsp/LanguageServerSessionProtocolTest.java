package com.editora.lsp;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.eclipse.lsp4j.CompletionContext;
import org.eclipse.lsp4j.CompletionTriggerKind;
import org.eclipse.lsp4j.FileChangeType;
import org.eclipse.lsp4j.FileEvent;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.Registration;
import org.eclipse.lsp4j.RegistrationParams;
import org.eclipse.lsp4j.SaveOptions;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.SignatureHelp;
import org.eclipse.lsp4j.SignatureHelpRegistrationOptions;
import org.eclipse.lsp4j.SignatureHelpTriggerKind;
import org.eclipse.lsp4j.SignatureInformation;
import org.eclipse.lsp4j.TextDocumentSyncKind;
import org.eclipse.lsp4j.TextDocumentSyncOptions;
import org.eclipse.lsp4j.Unregistration;
import org.eclipse.lsp4j.UnregistrationParams;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What {@code LanguageServerSession} actually puts on the wire, asserted against a recording
 * {@link FakeLanguageServer} attached through {@code attachForTest} — no subprocess.
 *
 * <p>This class was 3.2%-covered before these tests, and it is where the request-shape bugs live: nothing
 * checked the params, only that the code compiled. Two of this cycle's four defects are pinned here as
 * regressions (#725 signature-help trigger kind, #715 out-of-range inlay range); the rest cover the document
 * lifecycle and the incremental-sync contract (#678), whose invariant — "the shadow always equals what the
 * server holds" — is otherwise only checked end-to-end by hand.
 */
class LanguageServerSessionProtocolTest {

    private static final String URI = "file:///tmp/Demo.java";

    private FakeLanguageServer fake;

    /** A session wired to a fresh fake, as if {@code initialize} had completed with {@code caps}. */
    private LanguageServerSession session(ServerCapabilities caps) {
        fake = new FakeLanguageServer();
        var spec = new LspServerRegistry.ServerSpec("java", List.of("jdtls"), List.of("pom.xml"));
        var s = new LanguageServerSession(spec, Path.of("/tmp"), d -> {}, (t, m) -> {}, null);
        s.attachForTest(fake, caps);
        return s;
    }

    private static ServerCapabilities caps() {
        return new ServerCapabilities();
    }

    private static ServerCapabilities incrementalSyncCaps() {
        var c = new ServerCapabilities();
        var sync = new TextDocumentSyncOptions();
        sync.setChange(TextDocumentSyncKind.Incremental);
        c.setTextDocumentSync(sync);
        return c;
    }

    @Test
    void jdtProgressReportsDriveAndFinishTheProgressStatus() {
        List<String> statuses = new ArrayList<>();
        var spec = new LspServerRegistry.ServerSpec("java", List.of("jdtls"), List.of());
        var s = new LanguageServerSession(spec, Path.of("/tmp"), d -> {}, (type, message) -> {
            statuses.add(type + ":" + message);
        });
        var report = new LanguageServerSession.LanguageProgressReport();
        report.task = "Importing";
        report.subTask = "Maven project";
        report.totalWork = 4;
        report.workDone = 1;
        s.languageProgressReport(report);
        report.complete = true;
        report.status = "Ready";
        s.languageProgressReport(report);

        assertEquals(List.of("Progress:Importing — Maven project (25%)", "ProgressEnd:Ready"), statuses);
    }

    @Test
    void aJdtProgressEndCarryingOnlyAPercentageStopsTheBarWithoutText() {
        List<String> statuses = new ArrayList<>();
        var spec = new LspServerRegistry.ServerSpec("java", List.of("jdtls"), List.of());
        var s = new LanguageServerSession(spec, Path.of("/tmp"), d -> {}, (type, message) -> {
            statuses.add(type + ":" + message);
        });
        var report = new LanguageServerSession.LanguageProgressReport();
        report.task = "Building";
        report.totalWork = 2;
        report.workDone = 1;
        s.languageProgressReport(report);
        report.complete = true;
        report.status = "50% "; // jdtls: "%.0f%% %s" with no subtask
        s.languageProgressReport(report);

        assertEquals(List.of("Progress:Building (50%)", "ProgressEnd:null"), statuses);
    }

    @Test
    void dynamicRegistrationUpdatesAndRemovesEffectiveCapabilities() {
        var s = session(caps());
        List<String> refreshed = new ArrayList<>();
        s.setOnRefresh(refreshed::add);
        var options = new SignatureHelpRegistrationOptions(List.of("("), List.of(","));
        s.registerCapability(
                new RegistrationParams(List.of(new Registration("sig", "textDocument/signatureHelp", options))));

        assertNotNull(s.capabilities().getSignatureHelpProvider());
        assertEquals(List.of("("), s.capabilities().getSignatureHelpProvider().getTriggerCharacters());

        s.unregisterCapability(
                new UnregistrationParams(List.of(new Unregistration("sig", "textDocument/signatureHelp"))));
        assertNull(s.capabilities().getSignatureHelpProvider());
        assertEquals(List.of("capabilities", "capabilities"), refreshed);
    }

    @Test
    void disposingBeforeInitializeCompletesFailsQueuedRequestFutures() {
        var spec = new LspServerRegistry.ServerSpec("java", List.of("jdtls"), List.of());
        var s = new LanguageServerSession(spec, Path.of("/tmp"), d -> {}, (t, m) -> {});

        var command = s.executeCommand("java.test", List.of());
        var raw = s.rawRequest("java/test", null);
        s.dispose();

        assertTrue(command.isCompletedExceptionally());
        assertTrue(raw.isCompletedExceptionally());
    }

    @Test
    void serverRefreshRequestsReachTheManagerHook() {
        var s = session(caps());
        List<String> refreshed = new ArrayList<>();
        s.setOnRefresh(refreshed::add);

        s.refreshDiagnostics();
        s.refreshSemanticTokens();
        s.refreshInlayHints();
        s.refreshFoldingRanges();
        var lenses = s.refreshCodeLenses(); // lsp4j's default threw: an "Internal error" reply

        assertEquals(List.of("diagnostics", "semanticTokens", "inlayHints", "foldingRanges", "codeLenses"), refreshed);
        assertTrue(lenses.isDone() && !lenses.isCompletedExceptionally());
    }

    // --- #725: signature help must report the trigger character ------------------------------------

    /**
     * The auto-trigger path passes the typed character, so the server sees {@code TriggerCharacter} with it.
     * Before #725 the {@code TriggerCharacter} branch was unreachable — every request said {@code Invoked}.
     */
    @Test
    void signatureHelpReportsTheTriggerCharacter() {
        var s = session(caps());
        s.signatureHelp(URI, new Position(3, 10), "(", false);

        var p = FakeLanguageServer.last(fake.signatureHelps);
        assertNotNull(p, "no signatureHelp request was sent");
        assertEquals(SignatureHelpTriggerKind.TriggerCharacter, p.getContext().getTriggerKind());
        assertEquals("(", p.getContext().getTriggerCharacter());
        assertFalse(p.getContext().isRetrigger());
    }

    @Test
    void signatureRetriggerIncludesTheClientSelectedOverload() {
        var s = session(caps());
        var active = new SignatureHelp(List.of(new SignatureInformation("foo(String)")), 0, 0);
        s.signatureHelp(URI, new Position(3, 12), null, true, active);
        assertSame(
                active,
                FakeLanguageServer.last(fake.signatureHelps).getContext().getActiveSignatureHelp());
    }

    /** The explicit command (no character) stays {@code Invoked} and carries no trigger character. */
    @Test
    void manualSignatureHelpIsInvoked() {
        var s = session(caps());
        s.signatureHelp(URI, new Position(3, 10), null, false);

        var p = FakeLanguageServer.last(fake.signatureHelps);
        assertEquals(SignatureHelpTriggerKind.Invoked, p.getContext().getTriggerKind());
        assertNull(p.getContext().getTriggerCharacter());
        assertFalse(p.getContext().isRetrigger());
    }

    /** Refreshing an open popup is a re-trigger from a content change, not a fresh invocation — that is
     *  what lets a server keep the active overload stable while arguments are typed. */
    @Test
    void refreshingAnOpenPopupIsAContentChangeRetrigger() {
        var s = session(caps());
        s.signatureHelp(URI, new Position(3, 12), null, true);

        var p = FakeLanguageServer.last(fake.signatureHelps);
        assertEquals(SignatureHelpTriggerKind.ContentChange, p.getContext().getTriggerKind());
        assertTrue(p.getContext().isRetrigger());
    }

    // --- #715: the inlay-hint range must stay inside the document ----------------------------------

    /**
     * The whole-document window of a 27-line file must end at line 26, not 27. jdtls answers an out-of-range
     * range with an empty list rather than an error, so this off-by-one silently disabled inlay hints
     * entirely — and an empty response is indistinguishable from "this file has no hints".
     */
    @Test
    void inlayHintRangeNeverLeavesTheDocument() {
        var s = session(caps());
        s.inlayHint(URI, LspInlineHints.inclusiveLineRange(0, 26, 27, 0));

        var p = FakeLanguageServer.last(fake.inlayHints);
        assertNotNull(p, "no inlayHint request was sent");
        assertEquals(26, p.getRange().getEnd().getLine(), "asked past the last line — the server returns nothing");
        assertEquals(0, p.getRange().getEnd().getCharacter());
    }

    /** A last line with content must still be covered to its end. */
    @Test
    void inlayHintRangeCoversALastLineWithContent() {
        var s = session(caps());
        s.inlayHint(URI, LspInlineHints.inclusiveLineRange(0, 9, 10, 42));

        var p = FakeLanguageServer.last(fake.inlayHints);
        assertEquals(9, p.getRange().getEnd().getLine());
        assertEquals(42, p.getRange().getEnd().getCharacter());
    }

    // --- document lifecycle ------------------------------------------------------------------------

    @Test
    void didOpenCarriesTheLanguageIdVersionAndText() {
        var s = session(caps());
        s.didOpen(URI, "java", "class A {}");

        var p = FakeLanguageServer.last(fake.opened);
        assertEquals(URI, p.getTextDocument().getUri());
        assertEquals("java", p.getTextDocument().getLanguageId());
        assertEquals(1, p.getTextDocument().getVersion());
        assertEquals("class A {}", p.getTextDocument().getText());
    }

    @Test
    void didSaveAndDidCloseAddressTheDocument() {
        var s = session(caps());
        s.didOpen(URI, "java", "class A {}");
        s.didSave(URI);
        s.didClose(URI);

        assertEquals(URI, FakeLanguageServer.last(fake.saved).getTextDocument().getUri());
        assertEquals(URI, FakeLanguageServer.last(fake.closed).getTextDocument().getUri());
    }

    @Test
    void didSaveIncludesTheCommittedSnapshotOnlyWhenTheServerRequestsIt() {
        var capabilities = caps();
        var sync = new TextDocumentSyncOptions();
        sync.setChange(TextDocumentSyncKind.Full);
        sync.setSave(new SaveOptions(true));
        capabilities.setTextDocumentSync(sync);
        var s = session(capabilities);
        s.didOpen(URI, "java", "before");

        s.didSave(URI, "committed snapshot");

        assertEquals("committed snapshot", FakeLanguageServer.last(fake.saved).getText());
    }

    @Test
    void reopenDuringInitializationKeepsShadowAndWireOrderAligned() {
        var spec = new LspServerRegistry.ServerSpec("java", List.of("jdtls"), List.of());
        var s = new LanguageServerSession(spec, Path.of("/tmp"), d -> {}, (t, m) -> {});
        s.didOpen(URI, "java", "class A {}");
        s.didChange(URI, "class B {}");
        s.didClose(URI);
        s.didOpen(URI, "java", "class A {}");
        fake = new FakeLanguageServer();
        s.attachForTest(fake, incrementalSyncCaps());

        s.didChange(URI, "class B {}");

        assertEquals(2, fake.changed.size(), "the reopened A-to-B edit must reach the server");
        assertEquals("B", fake.changed.get(1).getContentChanges().get(0).getText());
    }

    /** Document versions must increase — a server that sees a stale/repeated version may ignore the change. */
    @Test
    void documentVersionsIncreaseMonotonically() {
        var s = session(caps());
        s.didOpen(URI, "java", "a");
        s.didChange(URI, "ab");
        s.didChange(URI, "abc");

        assertEquals(2, fake.changed.size());
        int first = fake.changed.get(0).getTextDocument().getVersion();
        int second = fake.changed.get(1).getTextDocument().getVersion();
        assertTrue(second > first, "version went " + first + " → " + second);
        assertTrue(first > 1, "the didOpen version (1) must be superseded");
    }

    // --- #678: incremental sync --------------------------------------------------------------------

    /** Without an Incremental capability the whole text is sent (the conservative default). */
    @Test
    void fullSyncSendsTheWholeText() {
        var s = session(caps());
        s.didOpen(URI, "java", "hello");
        s.didChange(URI, "hello world");

        var events = FakeLanguageServer.last(fake.changed).getContentChanges();
        assertEquals(1, events.size());
        assertNull(events.get(0).getRange(), "full sync must not carry a range");
        assertEquals("hello world", events.get(0).getText());
    }

    /** Under Incremental sync only the minimal splice goes out, with the range in OLD-text coordinates. */
    @Test
    void incrementalSyncSendsOnlyTheSplice() {
        var s = session(incrementalSyncCaps());
        s.didOpen(URI, "java", "line one\nline two\n");
        s.didChange(URI, "line one\nline TWO\n");

        var events = FakeLanguageServer.last(fake.changed).getContentChanges();
        assertEquals(1, events.size());
        Range r = events.get(0).getRange();
        assertNotNull(r, "incremental sync must carry a range");
        assertEquals(1, r.getStart().getLine(), "the edit is on line 1");
        assertEquals("TWO", events.get(0).getText());
        assertTrue(
                events.get(0).getText().length() < "line one\nline TWO\n".length(),
                "a splice must be smaller than the whole document");
    }

    /** Re-sending identical text is skipped entirely — the server already holds it. */
    @Test
    void anIdenticalResyncSendsNothing() {
        var s = session(incrementalSyncCaps());
        s.didOpen(URI, "java", "same");
        int before = s.documentVersion(URI);
        s.didChange(URI, "same");

        assertTrue(fake.changed.isEmpty(), "no change event should be sent for identical content");
        assertEquals(before, s.documentVersion(URI), "a skipped notification must not consume a protocol version");
    }

    /** A server declaring sync kind None gets no didChange traffic at all. */
    @Test
    void syncKindNoneSuppressesChangeNotifications() {
        var c = new ServerCapabilities();
        var sync = new TextDocumentSyncOptions();
        sync.setChange(TextDocumentSyncKind.None);
        c.setTextDocumentSync(sync);

        var s = session(c);
        s.didOpen(URI, "java", "a");
        s.didChange(URI, "ab");

        assertTrue(fake.changed.isEmpty(), "sync kind None must suppress didChange");
    }

    // --- queue-until-ready -------------------------------------------------------------------------

    /**
     * Calls made before the handshake completes are queued and flushed in order once the server is attached
     * — and a queued {@code didChange} is collapsed to the latest text, so a long-initializing server does
     * not retain one full copy of the document per typing pause.
     */
    @Test
    void callsBeforeReadyAreQueuedAndTheLatestChangeWins() {
        fake = new FakeLanguageServer();
        var spec = new LspServerRegistry.ServerSpec("java", List.of("jdtls"), List.of("pom.xml"));
        var s = new LanguageServerSession(spec, Path.of("/tmp"), d -> {}, (t, m) -> {}, null);

        s.didOpen(URI, "java", "v1");
        s.didChange(URI, "v2");
        s.didChange(URI, "v3");
        assertTrue(fake.opened.isEmpty(), "nothing may reach the server before it is ready");

        s.attachForTest(fake, caps());

        assertEquals(1, fake.opened.size(), "the queued didOpen must be flushed");
        assertEquals(1, fake.changed.size(), "superseded changes must collapse to one");
        assertEquals(
                "v3",
                FakeLanguageServer.last(fake.changed).getContentChanges().get(0).getText(),
                "the latest text must win");
    }

    /** A disposed session is inert: no traffic reaches the server. */
    @Test
    void aDisposedSessionSendsNothing() {
        var s = session(caps());
        s.dispose();
        s.didOpen(URI, "java", "a");
        s.didChange(URI, "b");
        s.didSave(URI);

        assertTrue(fake.opened.isEmpty() && fake.changed.isEmpty() && fake.saved.isEmpty());
    }

    // --- watched files (#677) ----------------------------------------------------------------------

    @Test
    void watchedFileEventsAreForwarded() {
        var s = session(caps());
        s.didChangeWatchedFiles(List.of(new FileEvent("file:///tmp/Other.java", FileChangeType.Changed)));

        var p = FakeLanguageServer.last(fake.watchedFiles);
        assertNotNull(p);
        assertEquals(1, p.getChanges().size());
        assertEquals("file:///tmp/Other.java", p.getChanges().get(0).getUri());
    }

    @Test
    void duplicateFlushDoesNotAdvanceTheWireVersion() {
        for (var caps : List.of(caps(), incrementalSyncCaps())) {
            var session = session(caps);
            session.didOpen(URI, "java", "System.");
            session.didChange(URI, "System.");
            assertEquals(1, session.documentVersion(URI));
            session.didChange(URI, "System.out.");
            session.didChange(URI, "System.out.");
            assertEquals(2, session.documentVersion(URI));
            assertEquals(1, fake.changed.size());
        }
    }

    @Test
    void completionTriggerContextAndCancellationReachTheTransport() {
        var session = session(caps());
        fake.completionFuture = new CompletableFuture<>();
        var context = new CompletionContext(CompletionTriggerKind.TriggerCharacter);
        context.setTriggerCharacter(".");
        var request = session.completion(URI, new Position(1, 17), context);
        assertEquals(context, fake.completions.getFirst().getContext());
        request.cancel(true);
        assertTrue(fake.completionFuture.isCancelled());
    }

    @Test
    void queuedLifecycleDoesNotReopenAClosedDocumentOrIgnoreNegotiatedNone() {
        var spec = new LspServerRegistry.ServerSpec("java", List.of("jdtls"), List.of("pom.xml"));
        var session = new LanguageServerSession(spec, Path.of("/tmp"), d -> {}, (t, m) -> {}, null);
        session.didOpen(URI, "java", "a");
        session.didChange(URI, "ab");
        session.didClose(URI);
        session.attachForTest(new FakeLanguageServer(), incrementalSyncCaps());
        assertFalse(session.isOpen(URI));
        var none = new ServerCapabilities();
        none.setTextDocumentSync(TextDocumentSyncKind.None);
        var delayed = new LanguageServerSession(spec, Path.of("/tmp"), d -> {}, (t, m) -> {}, null);
        delayed.didOpen(URI, "java", "a");
        delayed.didChange(URI, "ab");
        var server = new FakeLanguageServer();
        delayed.attachForTest(server, none);
        assertTrue(server.changed.isEmpty());
        assertEquals(1, delayed.documentVersion(URI));
    }

    // --- request bounds: the timer must not outlive the request ------------------------------------

    /**
     * {@code bounded()} used to leave its timer scheduled after the reply had arrived, and the timer held
     * the request future — so every completion list and semantic-token array stayed reachable for the full
     * timeout. Completing the request must drop the timer.
     */
    @Test
    void completingABoundedRequestReleasesItsTimer() {
        int before = LanguageServerSession.pendingRequestTimeouts();
        var request = new CompletableFuture<String>();

        LanguageServerSession.bounded(request, Duration.ofMinutes(5));
        assertEquals(before + 1, LanguageServerSession.pendingRequestTimeouts(), "the request is bounded");

        request.complete("reply");
        assertEquals(before, LanguageServerSession.pendingRequestTimeouts(), "a finished request keeps no timer");
    }

    /** The bound is the caller's: a short one cancels, while a long one (a workspace build) is left alone. */
    @Test
    void aBoundedRequestIsCancelledAtItsOwnTimeoutOnly() throws Exception {
        var slow = new CompletableFuture<String>();
        var build = new CompletableFuture<String>();
        LanguageServerSession.bounded(build, Duration.ofMinutes(10));
        LanguageServerSession.bounded(slow, Duration.ofMillis(20));

        Assertions.assertThrows(CancellationException.class, () -> slow.get(10, TimeUnit.SECONDS));
        assertFalse(build.isDone(), "a request with a long budget must outlive the ordinary bound");
        build.complete("built");
    }

    // --- a lost session settles what it still owes ------------------------------------------------

    /**
     * A request already on the wire used to be left to its own timer when the server died: 30 s for a hover,
     * ten minutes for a workspace build — whose stale callback then reported a failure against whatever the
     * window was doing by then.
     */
    @Test
    void aServerDeathFailsTheRequestsStillOnTheWire() {
        var spec = new LspServerRegistry.ServerSpec("java", List.of("jdtls"), List.of());
        var session = new LanguageServerSession(spec, Path.of("/tmp"), d -> {}, (t, m) -> {}, null);
        var server = new FakeLanguageServer();
        server.hoverFuture = new CompletableFuture<>(); // never answered
        session.attachForTest(server, new ServerCapabilities());
        int timers = LanguageServerSession.pendingRequestTimeouts();

        var hover = session.hover(URI, new Position(0, 0));
        assertFalse(hover.isDone());
        assertEquals(1, session.inFlightRequests());

        session.simulateServerDeathForTest();

        assertTrue(hover.isCompletedExceptionally(), "the request must settle when the server is lost");
        assertEquals(0, session.inFlightRequests());
        assertEquals(timers, LanguageServerSession.pendingRequestTimeouts(), "and release its timer");
        // A request made after the death must not be queued for an initialize that will never come.
        assertTrue(session.executeCommand("x", List.of()).isCompletedExceptionally());
    }

    /** The same for a deliberate dispose (Restart Servers while a request is out). */
    @Test
    void disposingASessionFailsTheRequestsStillOnTheWire() {
        var spec = new LspServerRegistry.ServerSpec("java", List.of("jdtls"), List.of());
        var session = new LanguageServerSession(spec, Path.of("/tmp"), d -> {}, (t, m) -> {}, null);
        var server = new FakeLanguageServer();
        server.hoverFuture = new CompletableFuture<>();
        session.attachForTest(server, new ServerCapabilities());

        var hover = session.hover(URI, new Position(0, 0));
        session.dispose();

        assertTrue(hover.isCompletedExceptionally());
        assertEquals(0, session.inFlightRequests());
    }

    // --- initialize: a filesystem root has no file name --------------------------------------------

    /** {@code Path.getFileName()} is null for {@code /} or a drive root; the handshake used to NPE on it. */
    @Test
    void theWorkspaceFolderNameOfAFilesystemRootIsItsPath() {
        Path root = Path.of("").toAbsolutePath().getRoot();
        assertNull(root.getFileName(), "precondition: a root has no file name");
        assertEquals(root.toString(), LanguageServerSession.workspaceFolderName(root));
        assertEquals(
                "project",
                LanguageServerSession.workspaceFolderName(root.resolve("work").resolve("project")));
    }
}
