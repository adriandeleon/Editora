package com.editora.lsp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import javafx.application.Platform;

import com.editora.completion.CompletionResult;
import com.editora.testkit.Await;
import com.editora.text.LspDiagnostic;
import com.editora.text.LspTextEdit;
import com.editora.text.SemanticToken;
import com.google.gson.JsonParser;
import org.eclipse.lsp4j.CodeAction;
import org.eclipse.lsp4j.CodeActionParams;
import org.eclipse.lsp4j.Command;
import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionList;
import org.eclipse.lsp4j.CompletionTriggerKind;
import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.DiagnosticRegistrationOptions;
import org.eclipse.lsp4j.DocumentDiagnosticReport;
import org.eclipse.lsp4j.DocumentOnTypeFormattingOptions;
import org.eclipse.lsp4j.DocumentSymbol;
import org.eclipse.lsp4j.InlayHint;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PrepareRenameResult;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.RelatedFullDocumentDiagnosticReport;
import org.eclipse.lsp4j.SemanticTokens;
import org.eclipse.lsp4j.SemanticTokensLegend;
import org.eclipse.lsp4j.SemanticTokensWithRegistrationOptions;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.SymbolKind;
import org.eclipse.lsp4j.TextEdit;
import org.eclipse.lsp4j.WorkspaceEdit;
import org.eclipse.lsp4j.WorkspaceSymbol;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.eclipse.lsp4j.jsonrpc.messages.Either3;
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
 * {@link LspManager}'s request/response round-trips: the params it sends and the neutral values it hands
 * back. These are the paths that produce everything the user sees — go-to-definition targets, the Structure
 * outline, formatting edits, semantic tokens — and none of them had a test, because reaching them needed a
 * forked server.
 *
 * <p>Two themes get particular attention because they are Java-specific and have bitten before: the
 * {@code jdt://} class-file target that go-to-definition must keep rather than drop (#665), and the
 * <b>degradation contract</b> — every one of these methods swallows a transport failure into an empty result
 * on purpose, so a failing server must never surface as an exception on the FX thread.
 */
@Tag("fx")
class LspManagerRequestsFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @TempDir
    Path root;

    private LspManager manager;
    private final List<FakeLanguageServer> fakes = new CopyOnWriteArrayList<>();
    private Path file;

    @BeforeEach
    void setUp() throws Exception {
        fakes.clear();
        manager = new LspManager((f, d) -> {}, (t, m) -> {});
        manager.setSessionStarterForTest(session -> {
            FakeLanguageServer fake = new FakeLanguageServer();
            fakes.add(fake);
            session.setRawSinkForTest(fake.rawSink()); // custom java/… traffic (#746)
            session.attachForTest(fake, capabilities);
        });
        manager.configure(true, Map.of("java", "jdtls"));
        file = root.resolve("A.java");
        Files.writeString(file, "class A {}\n");
    }

    @AfterEach
    void tearDown() {
        manager.shutdownAll();
    }

    /** Capabilities the next session is attached with; a test sets this before opening. */
    private ServerCapabilities capabilities = new ServerCapabilities();

    private FakeLanguageServer open() {
        manager.openDocument(file, root, "java", "class A {}");
        return fakes.get(0);
    }

    /** Runs a request and blocks for its FX-thread callback, returning what it delivered. */
    private <T> T await(Consumer<Consumer<T>> request) throws Exception {
        var result = new AtomicReference<T>();
        var latch = new CountDownLatch(1);
        request.accept(v -> {
            result.set(v);
            latch.countDown();
        });
        assertTrue(latch.await(10, TimeUnit.SECONDS), "the callback never fired");
        return result.get();
    }

    private static Location location(String uri, int line, int ch) {
        return new Location(uri, new Range(new Position(line, ch), new Position(line, ch + 1)));
    }

    /**
     * A pull-only server (vscode-css, ruby-lsp) never publishes, so the diagnostics it returned from
     * {@code textDocument/diagnostic} are the only ones there are: they must reach the code-action context,
     * or the server is asked for quick fixes about nothing.
     */
    @Test
    void pulledDiagnosticsReachTheCodeActionContext() throws Exception {
        capabilities.setDiagnosticProvider(new DiagnosticRegistrationOptions());
        capabilities.setCodeActionProvider(true);
        FakeLanguageServer fake = open();
        var diagnostic = new Diagnostic(new Range(new Position(0, 0), new Position(0, 5)), "typo");
        fake.diagnosticResponse =
                new DocumentDiagnosticReport(new RelatedFullDocumentDiagnosticReport(List.of(diagnostic)));

        manager.pullDiagnostics(file);
        var drained = new CountDownLatch(1);
        Platform.runLater(drained::countDown);
        assertTrue(drained.await(10, TimeUnit.SECONDS));
        manager.codeActions(file, 0, 0, 0, 1, actions -> {});

        assertEquals(1, fake.diagnosticPulls.size());
        assertEquals(
                List.of(diagnostic), fake.codeActions.getLast().getContext().getDiagnostics());
    }

    @Test
    void staleVersionedPushDiagnosticsAreDropped() throws Exception {
        var delivered = new CopyOnWriteArrayList<List<LspDiagnostic>>();
        var sessionRef = new AtomicReference<LanguageServerSession>();
        LspManager local = new LspManager((path, diagnostics) -> delivered.add(diagnostics), (t, m) -> {});
        local.setSessionStarterForTest(session -> {
            sessionRef.set(session);
            session.attachForTest(new FakeLanguageServer(), new ServerCapabilities());
        });
        local.configure(true, Map.of("java", "jdtls"));
        local.openDocument(file, root, "java", "class A {}");
        local.changeDocument(file, "class A { int n; }");

        var stale = new PublishDiagnosticsParams(
                file.toUri().toString(),
                List.of(new Diagnostic(new Range(new Position(0, 0), new Position(0, 1)), "stale")));
        stale.setVersion(1);
        sessionRef.get().publishDiagnostics(stale);
        var current = new PublishDiagnosticsParams(file.toUri().toString(), List.of());
        current.setVersion(2);
        sessionRef.get().publishDiagnostics(current);

        Await.holdsWithin(() -> !delivered.isEmpty(), Duration.ofSeconds(10));
        assertEquals(1, delivered.size(), "only diagnostics for the current document version should arrive");
        local.shutdownAll();
    }

    @Test
    void queuedPushDiagnosticsCannotReappearAfterDocumentClose() throws Exception {
        var delivered = new CopyOnWriteArrayList<List<LspDiagnostic>>();
        var sessionRef = new AtomicReference<LanguageServerSession>();
        LspManager local = new LspManager((path, diagnostics) -> delivered.add(diagnostics), (t, m) -> {});
        local.setSessionStarterForTest(session -> {
            sessionRef.set(session);
            session.attachForTest(new FakeLanguageServer(), new ServerCapabilities());
        });
        local.configure(true, Map.of("java", "jdtls"));
        local.openDocument(file, root, "java", "class A {}");
        var params = new PublishDiagnosticsParams(
                file.toUri().toString(),
                List.of(new Diagnostic(new Range(new Position(0, 0), new Position(0, 1)), "old")));
        params.setVersion(1);

        CountDownLatch closeQueued = new CountDownLatch(1);
        Platform.runLater(() -> {
            sessionRef.get().publishDiagnostics(params);
            local.closeDocument(file);
            closeQueued.countDown();
        });
        assertTrue(closeQueued.await(10, TimeUnit.SECONDS));
        CountDownLatch fxDrained = new CountDownLatch(1);
        Platform.runLater(fxDrained::countDown);
        assertTrue(fxDrained.await(10, TimeUnit.SECONDS));

        assertTrue(delivered.isEmpty(), "a queued callback from the closed document must be discarded");
        local.shutdownAll();
    }

    // --- definition, incl. the jdt:// library target (#665) ------------------------------------------

    @Test
    void definitionMapsAFileLocationToATarget() throws Exception {
        var fake = open();
        Path other = root.resolve("B.java");
        Files.writeString(other, "class B {}");
        fake.definitionResponse = List.of(location(other.toUri().toString(), 4, 7));

        List<LspManager.Target> targets = await(cb -> manager.definition(file, 1, 2, cb));

        assertEquals(1, targets.size());
        assertEquals(other, targets.get(0).file());
        assertEquals(4, targets.get(0).line());
        assertEquals(7, targets.get(0).character());
        assertNull(targets.get(0).classFileUri(), "a real file target carries no class-file URI");
    }

    /**
     * A definition inside a JDK/dependency class arrives under a {@code jdt://} URI, which no filesystem can
     * open. Dropping it made {@code M-.} on {@code String}/{@code List} report "no definition" — the most
     * common Java navigation there is (#665). It must survive as a path-less target carrying the URI.
     */
    @Test
    void definitionKeepsAJdtClassFileTargetInsteadOfDroppingIt() throws Exception {
        var fake = open();
        String jdt = "jdt://contents/java.base/java.lang/String.class?=demo/foo";
        fake.definitionResponse = List.of(location(jdt, 120, 4));

        List<LspManager.Target> targets = await(cb -> manager.definition(file, 1, 2, cb));

        assertEquals(1, targets.size(), "a jdt:// definition must not be dropped (#665)");
        assertNull(targets.get(0).file(), "it has no filesystem path");
        assertEquals(jdt, targets.get(0).classFileUri());
        assertEquals(120, targets.get(0).line());
    }

    /** References stay file-only — the References panel is file-based, so a jdt:// entry has nowhere to go. */
    @Test
    void referencesDropNonFileUris() throws Exception {
        var fake = open();
        Path other = root.resolve("B.java");
        Files.writeString(other, "class B {}");
        fake.referenceResponse = List.of(
                location(other.toUri().toString(), 1, 1),
                location("jdt://contents/java.base/java.lang/String.class", 2, 2));

        List<LspManager.Target> targets = await(cb -> manager.references(file, 1, 2, cb));

        assertEquals(1, targets.size(), "only the file reference is usable");
        assertEquals(other, targets.get(0).file());
    }

    // --- implementation / type definition / declaration (#735, #736) ---------------------------------

    /**
     * The three navigation siblings share one response walk with definition. What a test has to pin is that
     * each still goes out as <b>its own</b> request — routing two of them to the same server method compiles,
     * runs, and answers plausibly, which is precisely the failure this catches.
     */
    @Test
    void eachNavigationRequestGoesOutAsItsOwnMethod() throws Exception {
        var fake = open();

        List<LspManager.Target> ignoredImpl = await(cb -> manager.implementation(file, 3, 4, cb));
        List<LspManager.Target> ignoredType = await(cb -> manager.typeDefinition(file, 5, 6, cb));
        List<LspManager.Target> ignoredDecl = await(cb -> manager.declaration(file, 7, 8, cb));
        assertNotNull(ignoredImpl);
        assertNotNull(ignoredType);
        assertNotNull(ignoredDecl);

        assertEquals(1, fake.implementations.size(), "textDocument/implementation");
        assertEquals(1, fake.typeDefinitions.size(), "textDocument/typeDefinition");
        assertEquals(1, fake.declarations.size(), "textDocument/declaration");
        assertTrue(fake.definitions.isEmpty(), "none of them may fall through to definition");
        assertEquals(new Position(3, 4), fake.implementations.get(0).getPosition());
        assertEquals(new Position(5, 6), fake.typeDefinitions.get(0).getPosition());
        assertEquals(new Position(7, 8), fake.declarations.get(0).getPosition());
        assertEquals(
                file.toUri().toString(),
                fake.implementations.get(0).getTextDocument().getUri(),
                "the request must name the file it was asked about");
    }

    @Test
    void implementationMapsLocationsToTargets() throws Exception {
        var fake = open();
        Path other = root.resolve("B.java");
        Files.writeString(other, "class B {}");
        fake.implementationResponse = List.of(location(other.toUri().toString(), 4, 7));

        List<LspManager.Target> targets = await(cb -> manager.implementation(file, 1, 2, cb));

        assertEquals(1, targets.size());
        assertEquals(other, targets.get(0).file());
        assertEquals(4, targets.get(0).line());
        assertEquals(7, targets.get(0).character());
    }

    /**
     * Unlike references, an implementation can live inside a dependency — implementing a library interface is
     * ordinary. It shares definition's walk precisely so the {@code jdt://} target survives here too, and the
     * coordinator can open it as read-only source rather than reporting nothing found.
     */
    @Test
    void implementationKeepsAJdtClassFileTarget() throws Exception {
        var fake = open();
        String jdt = "jdt://contents/java.base/java.lang/Comparable.class?=demo/foo";
        fake.implementationResponse = List.of(location(jdt, 12, 4));

        List<LspManager.Target> targets = await(cb -> manager.implementation(file, 1, 2, cb));

        assertEquals(1, targets.size());
        assertNull(targets.get(0).file());
        assertEquals(jdt, targets.get(0).classFileUri());
    }

    @Test
    void typeDefinitionAndDeclarationMapTheirOwnResponses() throws Exception {
        var fake = open();
        Path other = root.resolve("B.java");
        Files.writeString(other, "class B {}");
        fake.typeDefinitionResponse = List.of(location(other.toUri().toString(), 1, 1));
        fake.declarationResponse = List.of(location(other.toUri().toString(), 9, 9));

        List<LspManager.Target> typeTargets = await(cb -> manager.typeDefinition(file, 0, 0, cb));
        List<LspManager.Target> declTargets = await(cb -> manager.declaration(file, 0, 0, cb));

        assertEquals(1, typeTargets.get(0).line());
        assertEquals(9, declTargets.get(0).line());
    }

    /** A transport failure degrades to an empty list — never an exception on the FX thread. */
    @Test
    void theNavigationRequestsDegradeOnServerFailure() throws Exception {
        var fake = open();
        fake.failEverything = true;

        List<LspManager.Target> impl = await(cb -> manager.implementation(file, 1, 1, cb));
        List<LspManager.Target> type = await(cb -> manager.typeDefinition(file, 1, 1, cb));
        List<LspManager.Target> decl = await(cb -> manager.declaration(file, 1, 1, cb));

        assertTrue(impl.isEmpty());
        assertTrue(type.isEmpty());
        assertTrue(decl.isEmpty());
    }

    /**
     * The capability gates decide whether the command runs at all or reports "this server doesn't support
     * it". A server that advertises nothing must read as unsupported, not as "nothing found".
     */
    @Test
    void theCapabilityGatesFollowWhatTheServerAdvertises() {
        capabilities = new ServerCapabilities();
        capabilities.setImplementationProvider(Either.forLeft(true));
        capabilities.setTypeDefinitionProvider(Either.forLeft(false));
        open();

        assertTrue(manager.supportsImplementation(file));
        assertFalse(manager.supportsTypeDefinition(file), "advertised false");
        assertFalse(manager.supportsDeclaration(file), "not advertised at all");
    }

    // --- on-type formatting (#740) -------------------------------------------------------------------

    /**
     * The request must carry the typed character and the caret position, and the formatting options must
     * reflect the buffer's real indent settings — a server that is told "4 spaces" when the file uses tabs
     * answers with the wrong indent, and the result is applied silently.
     */
    @Test
    void onTypeFormattingSendsTheCharacterPositionAndOptions() throws Exception {
        var fake = open();
        capabilitiesWithOnTypeTrigger();

        List<LspTextEdit> edits = await(cb -> manager.onTypeFormatting(file, 7, 3, ';', 2, false, cb));

        assertNotNull(edits);
        var sent = FakeLanguageServer.last(fake.onTypeFormattings);
        assertNotNull(sent, "textDocument/onTypeFormatting was never sent");
        assertEquals(";", sent.getCh());
        assertEquals(new Position(7, 3), sent.getPosition());
        assertEquals(2, sent.getOptions().getTabSize());
        assertEquals(false, sent.getOptions().isInsertSpaces());
    }

    @Test
    void onTypeFormattingMapsTheServersEdits() throws Exception {
        var fake = open();
        capabilitiesWithOnTypeTrigger();
        var edit = new TextEdit(new Range(new Position(3, 0), new Position(3, 4)), "  ");
        fake.onTypeFormattingResponse = List.of(edit);

        List<LspTextEdit> mapped = await(cb -> manager.onTypeFormatting(file, 3, 5, '}', 4, true, cb));

        assertEquals(1, mapped.size());
        assertEquals(3, mapped.get(0).startLine());
        assertEquals(4, mapped.get(0).endCol());
        assertEquals("  ", mapped.get(0).newText());
    }

    /** No provider: the request must not go out at all, so a server without it pays nothing per keystroke. */
    @Test
    void onTypeFormattingIsNotSentWhenTheServerHasNoProvider() throws Exception {
        var fake = open();

        List<LspTextEdit> edits = await(cb -> manager.onTypeFormatting(file, 1, 1, ';', 4, true, cb));

        assertTrue(edits.isEmpty());
        assertTrue(fake.onTypeFormattings.isEmpty(), "an unsupported server must not be asked");
    }

    @Test
    void onTypeFormattingDegradesOnServerFailure() throws Exception {
        var fake = open();
        capabilitiesWithOnTypeTrigger();
        fake.failEverything = true;

        List<LspTextEdit> edits = await(cb -> manager.onTypeFormatting(file, 1, 1, ';', 4, true, cb));

        assertTrue(edits.isEmpty());
    }

    /** Gives the already-open session a provider, the way a server does once it reports ready. */
    private void capabilitiesWithOnTypeTrigger() {
        capabilities.setDocumentOnTypeFormattingProvider(new DocumentOnTypeFormattingOptions(";", List.of("\n", "}")));
    }

    // --- jdtls project commands (#744, #745) ---------------------------------------------------------

    /**
     * {@code isTestFile} answers <b>null</b>, not false, when it can't tell. The caller uses it only to
     * remove the test gutter, so a false here would silently strip the gutter from every test file whenever
     * the server is slow, absent, or errors — the scanner's answer has to survive "don't know".
     */
    @Test
    void isTestFileAnswersNullWhenTheServerCannotTell() throws Exception {
        var fake = open();
        fake.failEverything = true;

        Boolean answer = this.<Boolean>await(cb -> manager.isTestFile(file, cb));

        assertNull(answer, "a failed command must not read as 'not a test'");
    }

    /**
     * An extensionless {@code java --source N} shebang script is held by jdtls but has no compilation unit
     * there, so the question would only come back as an error with a stack trace in the Debug Log.
     */
    @Test
    void isTestFileIsNotAskedAboutAShebangScript() throws Exception {
        Path script = root.resolve("launcher");
        Files.writeString(script, "#!/usr/bin/env -S java --source 25\nvoid main() {}\n");
        manager.openDocument(script, root, "java", Files.readString(script));
        var fake = fakes.get(0);
        fake.executeCommandResponse = Boolean.FALSE;

        Boolean answer = this.<Boolean>await(cb -> manager.isTestFile(script, cb));

        assertNull(answer, "unknown, so the scanner's answer stands");
        assertTrue(fake.executedCommands.isEmpty(), "nothing sent: " + fake.executedCommands);
    }

    @Test
    void isTestFileSendsTheFileUriAndReadsTheBoolean() throws Exception {
        var fake = open();
        fake.executeCommandResponse = Boolean.TRUE;

        Boolean answer = this.<Boolean>await(cb -> manager.isTestFile(file, cb));

        assertEquals(Boolean.TRUE, answer);
        var sent = FakeLanguageServer.last(fake.executedCommands);
        assertNotNull(sent);
        assertEquals("java.project.isTestFile", sent.getCommand());
        assertEquals(List.of(file.toUri().toString()), sent.getArguments());
    }

    /**
     * The <em>whole console line</em> goes to the server, not the file name we parsed out of it — jdtls
     * resolves the frame itself, which is the entire point (#744). The second argument is the project
     * filter; empty means "search them all", since a console line doesn't say which project it came from.
     */
    @Test
    void resolveStackTraceLocationSendsTheWholeLine() throws Exception {
        var fake = open();
        String line = "\tat demo.Person.of(Person.java:12)";

        String ignored = this.<String>await(cb -> manager.resolveStackTraceLocation(file, line, cb));

        var sent = FakeLanguageServer.last(fake.executedCommands);
        assertNotNull(sent);
        assertEquals("java.project.resolveStackTraceLocation", sent.getCommand());
        assertEquals(line, sent.getArguments().get(0));
        assertEquals(List.of(), sent.getArguments().get(1), "no project filter");
        assertNull(ignored, "no canned answer configured");
    }

    /** A blank answer is "couldn't place it" and must read as null, so the caller falls back. */
    @Test
    void resolveStackTraceLocationTreatsABlankAnswerAsUnresolved() throws Exception {
        var fake = open();
        fake.executeCommandResponse = "   ";

        String blank = this.<String>await(cb -> manager.resolveStackTraceLocation(file, "at x(A.java:1)", cb));
        assertNull(blank);
    }

    // --- jdtls editing + project commands (#746) -----------------------------------------------------

    /**
     * Organize-imports takes {@code CodeActionParams} spanning the <b>whole file</b> — signature read off
     * the jdtls jar. Sending a caret position instead compiles and returns an empty edit, i.e. it silently
     * does nothing.
     */
    @Test
    void organizeImportsCoversTheWholeFile() throws Exception {
        var fake = open();

        Boolean applied = this.<Boolean>await(cb -> manager.organizeImports(file, 9, 4, cb));

        assertEquals(Boolean.FALSE, applied, "no canned edit configured");
        var sent = FakeLanguageServer.last(fake.rawRequests);
        assertNotNull(sent);
        assertEquals("java/organizeImports", sent.method());
        var params = (CodeActionParams) sent.params();
        assertEquals(new Position(0, 0), params.getRange().getStart());
        assertEquals(new Position(9, 4), params.getRange().getEnd());
        assertEquals(file.toUri().toString(), params.getTextDocument().getUri());
    }

    @Test
    void copyQualifiedNameSendsThePositionAndReadsTheName() throws Exception {
        var fake = open();
        fake.executeCommandResponse = "demo.Person.name";

        String name = this.<String>await(cb -> manager.fullyQualifiedName(file, 4, 11, cb));

        assertEquals("demo.Person.name", name);
        var sent = FakeLanguageServer.last(fake.executedCommands);
        assertNotNull(sent);
        assertEquals("java.getFullyQualifiedName", sent.getCommand());
    }

    /** Nothing resolvable at the caret must read as null, not as an empty string pushed to the clipboard. */
    @Test
    void copyQualifiedNameTreatsABlankAnswerAsNothing() throws Exception {
        var fake = open();
        fake.executeCommandResponse = "";

        assertNull(this.<String>await(cb -> manager.fullyQualifiedName(file, 0, 0, cb)));
    }

    /**
     * {@code projectConfigurationUpdate} is declared {@code void} by jdtls, so it must go out as a
     * <b>notification</b>. Sent as a request it would hang until the timeout — the server never replies to a
     * method it declares as a notification.
     */
    @Test
    void reloadProjectSendsANotificationNotARequest() throws Exception {
        var fake = open();

        manager.reloadProjectConfiguration(file);

        assertTrue(
                fake.rawNotifications.stream().anyMatch(n -> "java/projectConfigurationUpdate".equals(n.method())),
                "must be a notification");
        assertTrue(
                fake.rawRequests.stream().noneMatch(r -> "java/projectConfigurationUpdate".equals(r.method())),
                "a request would hang until the timeout");
    }

    /** A server that omits the (spec-required) range must not produce a bogus target or an exception. */
    @Test
    void aRangelessLocationIsSkipped() throws Exception {
        var fake = open();
        // Built via setters, not the ctor: lsp4j's constructors reject nulls, but gson bypasses them when
        // decoding the wire — so a non-conforming server really can hand us a range-less Location.
        var rangeless = new Location();
        rangeless.setUri(root.resolve("B.java").toUri().toString());
        fake.definitionResponse = List.of(rangeless);

        List<LspManager.Target> targets = await(cb -> manager.definition(file, 1, 2, cb));

        assertTrue(targets.isEmpty(), "a range-less location cannot be navigated to");
    }

    // --- formatting ----------------------------------------------------------------------------------

    @Test
    void formattingMapsEditsAndSendsTheTabSizeHints() throws Exception {
        var fake = open();
        fake.formattingResponse = List.of(new TextEdit(new Range(new Position(0, 0), new Position(0, 4)), "    "));

        List<LspTextEdit> edits = await(cb -> manager.formatDocument(file, 2, true, cb));

        assertEquals(1, edits.size());
        assertEquals(0, edits.get(0).startLine());
        assertEquals(4, edits.get(0).endCol());
        assertEquals("    ", edits.get(0).newText());
        var sent = FakeLanguageServer.last(fake.formattings);
        assertEquals(2, sent.getOptions().getTabSize(), "the tab-size hint must reach the server");
        assertTrue(sent.getOptions().isInsertSpaces());
    }

    /** A null newText must become "" rather than a null that later NPEs inside the editor. */
    @Test
    void aNullNewTextBecomesEmptyString() throws Exception {
        var fake = open();
        var edit = new TextEdit(); // setters, not the ctor — see aRangelessLocationIsSkipped
        edit.setRange(new Range(new Position(0, 0), new Position(0, 1)));
        fake.formattingResponse = List.of(edit);

        List<LspTextEdit> edits = await(cb -> manager.formatDocument(file, 4, true, cb));

        assertEquals("", edits.get(0).newText());
    }

    // --- semantic tokens: range vs full, chosen by capability ----------------------------------------

    private static ServerCapabilities semanticCaps(boolean range, boolean full) {
        var prov = new SemanticTokensWithRegistrationOptions();
        prov.setLegend(new SemanticTokensLegend(List.of("variable", "parameter"), List.of("declaration")));
        prov.setRange(range ? Either.forLeft(true) : null);
        prov.setFull(full ? Either.forLeft(true) : null);
        var caps = new ServerCapabilities();
        caps.setSemanticTokensProvider(prov);
        return caps;
    }

    @Test
    void aRangeCapableServerGetsARangeRequestClampedToTheDocument() throws Exception {
        capabilities = semanticCaps(true, true);
        var fake = open();
        fake.semanticTokensResponse = new SemanticTokens(List.of(0, 0, 3, 1, 0));

        List<SemanticToken> tokens = await(cb -> manager.requestSemanticTokens(file, 0, 26, 27, 0, cb));

        assertEquals(1, fake.semanticRanges.size(), "a range-capable server must get the range request");
        assertTrue(fake.semanticFulls.isEmpty());
        assertEquals(
                26,
                FakeLanguageServer.last(fake.semanticRanges).getRange().getEnd().getLine(),
                "the range must be clamped to the document, as inlay hints are (#715)");
        assertEquals(1, tokens.size(), "the decoded token should come back");
    }

    /** jdtls advertises range=false, full=true — it must take the whole-document path instead. */
    @Test
    void aRangelessServerFallsBackToAFullRequest() throws Exception {
        capabilities = semanticCaps(false, true);
        var fake = open();
        fake.semanticTokensResponse = new SemanticTokens(List.of(0, 0, 3, 1, 0));

        List<SemanticToken> ignored = await(cb -> manager.requestSemanticTokens(file, 0, 26, 27, 0, cb));
        assertNotNull(ignored);

        assertTrue(fake.semanticRanges.isEmpty(), "a range-less server must not get a range request");
        assertEquals(1, fake.semanticFulls.size(), "it takes the full path (jdtls's shape)");
    }

    /** No legend ⇒ nothing can be decoded, so no request should be made at all. */
    @Test
    void aServerWithoutASemanticLegendIsNotAsked() throws Exception {
        capabilities = new ServerCapabilities();
        var fake = open();

        List<SemanticToken> tokens = await(cb -> manager.requestSemanticTokens(file, 0, 10, 11, 0, cb));

        assertTrue(tokens.isEmpty());
        assertTrue(fake.semanticRanges.isEmpty() && fake.semanticFulls.isEmpty());
    }

    // --- inlay hints ---------------------------------------------------------------------------------

    @Test
    void inlayHintsAreMappedToSpansAndBlankLabelsDropped() throws Exception {
        var fake = open();
        var withLabel = new InlayHint(new Position(6, 38), Either.forLeft("name:"));
        var blank = new InlayHint(new Position(7, 10), Either.forLeft("   "));
        fake.inlayHintResponse = List.of(withLabel, blank);

        List<LspManager.InlayHintSpan> spans = await(cb -> manager.requestInlayHints(file, 0, 26, 27, 0, cb));

        assertEquals(1, spans.size(), "a blank label carries no information and must be dropped");
        assertEquals(6, spans.get(0).line());
        assertEquals(38, spans.get(0).col());
        assertEquals("name:", spans.get(0).label());
    }

    // --- document + workspace symbols ----------------------------------------------------------------

    @Test
    void documentSymbolsAreMappedToTheNeutralTree() throws Exception {
        var fake = open();
        var method = new DocumentSymbol(
                "greet",
                SymbolKind.Method,
                new Range(new Position(3, 0), new Position(5, 1)),
                new Range(new Position(3, 8), new Position(3, 13)));
        var cls = new DocumentSymbol(
                "A",
                SymbolKind.Class,
                new Range(new Position(0, 0), new Position(9, 1)),
                new Range(new Position(0, 6), new Position(0, 7)));
        cls.setChildren(List.of(method));
        fake.documentSymbolResponse = List.of(Either.forRight(cls));

        List<SymbolNode> symbols = await(cb -> manager.documentSymbols(file, cb));

        assertEquals(1, symbols.size());
        assertEquals("A", symbols.get(0).name());
        assertEquals("class", symbols.get(0).kind());
        assertEquals(1, symbols.get(0).children().size(), "a class keeps its members");
        assertEquals("greet", symbols.get(0).children().get(0).name());
    }

    @Test
    void workspaceSymbolsHandleTheModernShape() throws Exception {
        var fake = open();
        Path other = root.resolve("B.java");
        Files.writeString(other, "class B {}");
        var ws = new WorkspaceSymbol(
                "B", SymbolKind.Class, Either.forLeft(location(other.toUri().toString(), 0, 6)));
        fake.workspaceSymbolResponse = List.of(ws);

        List<LspManager.WorkspaceSymbolMatch> matches = await(cb -> manager.workspaceSymbols(file, "B", cb));

        assertEquals(1, matches.size());
        assertEquals("B", matches.get(0).name());
        assertEquals("class", matches.get(0).kind());
        assertEquals(other, matches.get(0).file());
        assertEquals("B", FakeLanguageServer.last(fake.workspaceSymbols).getQuery(), "the query must be sent");
    }

    // --- rename --------------------------------------------------------------------------------------

    @Test
    void prepareRenameMapsThePlaceholderShape() throws Exception {
        var fake = open();
        var prep = new PrepareRenameResult(new Range(new Position(2, 4), new Position(2, 9)), "greet");
        fake.prepareRenameResponse = Either3.forSecond(prep);

        LspManager.RenamePrep result = await(cb -> manager.prepareRename(file, 2, 5, cb));

        assertTrue(result.allowed());
        assertEquals("greet", result.placeholder());
        assertEquals(2, result.startLine());
        assertEquals(9, result.endCol());
    }

    /** A null response means "renaming is not valid here" per the spec — it must refuse, not proceed. */
    @Test
    void prepareRenameRefusesOnANullResponse() throws Exception {
        open();
        LspManager.RenamePrep result = await(cb -> manager.prepareRename(file, 2, 5, cb));
        assertTrue(!result.allowed(), "a null prepareRename means rename is not possible here");
    }

    @Test
    void failedCodeActionEditDoesNotExecuteItsTrailingCommand() throws Exception {
        FakeLanguageServer fake = open();
        manager.setApplyEditHandler((mapped, done) -> done.accept(false));
        var action = new CodeAction("edit then command");
        action.setEdit(new WorkspaceEdit(Map.of(
                file.toUri().toString(),
                List.of(new TextEdit(new Range(new Position(0, 0), new Position(0, 0)), "// edit\n")))));
        action.setCommand(new Command("follow up", "java.followUp", List.of()));

        Boolean applied = await(cb -> manager.applyCodeAction(file, action, cb));

        assertFalse(applied);
        assertTrue(fake.executedCommands.isEmpty(), "a command dependent on a refused edit must not run");
    }

    @Test
    void codeActionRefusesAnUnversionedEditForAnUnverifiedClosedFile() throws Exception {
        open();
        Path closed = root.resolve("Closed.java");
        Files.writeString(closed, "class Closed {}\n");
        var action = new CodeAction("change closed file");
        action.setEdit(new WorkspaceEdit(Map.of(
                closed.toUri().toString(),
                List.of(new TextEdit(new Range(new Position(0, 6), new Position(0, 12)), "Changed")))));
        var applyCalled = new AtomicReference<>(false);
        manager.setApplyEditHandler((mapped, done) -> {
            applyCalled.set(true);
            done.accept(true);
        });

        Boolean applied = await(cb -> manager.applyCodeAction(file, action, cb));

        assertFalse(applied);
        assertFalse(applyCalled.get(), "response-time disk content must not be treated as a request snapshot");
        assertEquals("class Closed {}\n", Files.readString(closed));
    }

    // --- the degradation contract --------------------------------------------------------------------

    /**
     * Every one of these swallows a transport failure into an empty result <em>by design</em>, so a failing
     * or half-dead server degrades instead of throwing on the FX thread. Asserted together because it is a
     * contract of the layer, not of any one method.
     */
    @Test
    void aFailingServerDegradesToEmptyResultsRatherThanThrowing() throws Exception {
        var fake = open();
        fake.failEverything = true;

        List<LspManager.Target> defs = await(cb -> manager.definition(file, 1, 1, cb));
        List<LspManager.Target> refs = await(cb -> manager.references(file, 1, 1, cb));
        List<SymbolNode> docSyms = await(cb -> manager.documentSymbols(file, cb));
        List<LspManager.WorkspaceSymbolMatch> wsSyms = await(cb -> manager.workspaceSymbols(file, "q", cb));
        List<LspTextEdit> fmt = await(cb -> manager.formatDocument(file, 4, true, cb));
        List<LspManager.InlayHintSpan> hints = await(cb -> manager.requestInlayHints(file, 0, 5, 6, 0, cb));
        LspManager.RenamePrep prep = await(cb -> manager.prepareRename(file, 1, 1, cb));

        assertTrue(defs.isEmpty(), "definition");
        assertTrue(refs.isEmpty(), "references");
        assertTrue(docSyms.isEmpty(), "documentSymbols");
        assertTrue(wsSyms.isEmpty(), "workspaceSymbols");
        assertTrue(fmt.isEmpty(), "formatDocument");
        assertTrue(hints.isEmpty(), "inlayHints");
        assertTrue(!prep.allowed(), "prepareRename");
    }

    /** Requests against a file with no session must still call back (empty) rather than hang. */
    @Test
    void requestsForAnUnmanagedFileCallBackEmpty() throws Exception {
        Path unopened = root.resolve("Nope.java");
        Files.writeString(unopened, "class Nope {}");

        List<LspManager.Target> defs = await(cb -> manager.definition(unopened, 0, 0, cb));
        List<SymbolNode> syms = await(cb -> manager.documentSymbols(unopened, cb));
        List<LspManager.InlayHintSpan> hints = await(cb -> manager.requestInlayHints(unopened, 0, 1, 2, 0, cb));
        List<LspTextEdit> fmt = await(cb -> manager.formatDocument(unopened, 4, true, cb));

        assertTrue(defs.isEmpty());
        assertTrue(syms.isEmpty());
        assertTrue(hints.isEmpty());
        assertTrue(fmt.isEmpty());
    }

    /** Callbacks must arrive on the FX thread — they touch the editor directly. */
    @Test
    void callbacksAreDeliveredOnTheFxThread() throws Exception {
        open();
        var onFx = new AtomicReference<Boolean>();
        var latch = new CountDownLatch(1);
        manager.documentSymbols(file, s -> {
            onFx.set(Platform.isFxApplicationThread());
            latch.countDown();
        });
        assertTrue(latch.await(10, TimeUnit.SECONDS));
        assertNotNull(onFx.get());
        assertTrue(onFx.get(), "results are applied to the editor, so they must land on the FX thread");
    }

    @Test
    void completionPreservesIncompleteAndMapsOffFx() throws Exception {
        var fake = open();
        var item = new CompletionItem("String");
        fake.completionFuture =
                CompletableFuture.completedFuture(Either.forRight(new CompletionList(true, List.of(item))));
        var mappedOnFx = new AtomicBoolean(true);
        CompletionResult result = await(cb -> manager.completion(
                file,
                0,
                3,
                3,
                null,
                it -> {
                    mappedOnFx.set(Platform.isFxApplicationThread());
                    return null;
                },
                cb));
        assertTrue(result.incomplete());
        assertEquals("String", result.items().getFirst().label());
        assertFalse(mappedOnFx.get());
        assertEquals(
                CompletionTriggerKind.TriggerForIncompleteCompletions,
                fake.completions.getFirst().getContext().getTriggerKind());
    }

    @Test
    void cancellationReachesWireFutureAndSuppressesCallback() throws Exception {
        var fake = open();
        fake.completionFuture = new CompletableFuture<>();
        var called = new AtomicBoolean();
        Runnable cancel = manager.completion(file, 0, 3, 1, null, null, r -> called.set(true));
        cancel.run();
        assertTrue(fake.completionFuture.isCancelled());
        var barrier = new CountDownLatch(1);
        Platform.runLater(barrier::countDown);
        assertTrue(barrier.await(5, TimeUnit.SECONDS));
        assertFalse(called.get());
    }

    @Test
    void diagnosticsQueuedBeforeANewerEditAreRejectedOnFxDelivery() throws Exception {
        var delivered = new CopyOnWriteArrayList<List<LspDiagnostic>>();
        var fake = new FakeLanguageServer();
        var session = new AtomicReference<LanguageServerSession>();
        var local = new LspManager((path, diagnostics) -> delivered.add(diagnostics), (t, m) -> {});
        var hold = new CountDownLatch(1);
        var entered = new CountDownLatch(1);
        try {
            local.setSessionStarterForTest(s -> {
                session.set(s);
                s.attachForTest(fake, new ServerCapabilities());
            });
            local.configure(true, Map.of("java", "jdtls"));
            local.openDocument(file, root, "java", "class A {}");
            Platform.runLater(() -> {
                entered.countDown();
                try {
                    hold.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            var params = new PublishDiagnosticsParams(
                    file.toUri().toString(),
                    List.of(new Diagnostic(new Range(new Position(0, 0), new Position(0, 1)), "old")));
            params.setVersion(1);
            session.get().publishDiagnostics(params);
            local.changeDocument(file, "class A { int n; }");
            hold.countDown();
            var barrier = new CountDownLatch(1);
            Platform.runLater(barrier::countDown);
            assertTrue(barrier.await(5, TimeUnit.SECONDS));
            assertTrue(delivered.isEmpty());
            local.codeActions(file, 0, 0, 0, 1, actions -> {});
            assertTrue(
                    fake.codeActions.getLast().getContext().getDiagnostics().isEmpty(),
                    "quick fixes must not receive diagnostics rejected by the display freshness guard");
        } finally {
            hold.countDown();
            local.shutdownAll();
        }
    }

    /** Go to Super Method asks jdtls's java/findLinks for the super implementation. */
    @Test
    void goToSuperMethodAsksForTheSuperImplementation() throws Exception {
        FakeLanguageServer fake = open();
        Path parent = root.resolve("Base.java");
        fake.rawResponse = JsonParser.parseString("[{\"uri\":\"" + parent.toUri()
                + "\",\"range\":{\"start\":{\"line\":3,\"character\":9},\"end\":{\"line\":3,\"character\":13}},"
                + "\"displayName\":\"area\",\"kind\":\"method\"}]");
        List<LspManager.Target> targets = await(cb -> manager.superMethodAt(file, null, 0, 6, cb, null));
        assertEquals("java/findLinks", fake.rawRequests.getLast().method());
        assertEquals(1, targets.size());
        assertEquals(3, targets.get(0).line());
    }

    /** An organize whose edit was refused because the file changed under it is STALE, not FAILED (seventh AR1). */
    @Test
    void anOrganizeRefusedAfterTheFileChangedIsStale() throws Exception {
        FakeLanguageServer fake = open();
        String uri = file.toUri().toString();
        fake.rawHandler = raw -> {
            if (raw.method().equals("java/organizeImports")) {
                manager.changeDocument(file, "class A { int typedMeanwhile; }"); // typed while the question was open
                return JsonParser.parseString("{\"changes\":{\"" + uri
                        + "\":[{\"range\":{\"start\":{\"line\":0,\"character\":0},\"end\":{\"line\":0,"
                        + "\"character\":0}},\"newText\":\"import java.util.Date;\\n\"}]}}");
            }
            return null;
        };
        manager.setApplyEditHandler((mapped, done) -> done.accept(false));
        LspManager.OrganizeOutcome outcome =
                this.<LspManager.OrganizeOutcome>await(cb -> manager.organizeImportsAny(file, 0, 10, cb));
        assertEquals(LspManager.OrganizeOutcome.STALE, outcome);
    }
}
