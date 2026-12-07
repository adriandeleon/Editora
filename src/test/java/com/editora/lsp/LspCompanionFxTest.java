package com.editora.lsp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

import javafx.application.Platform;

import com.editora.completion.CompletionResult;
import com.editora.testkit.Await;
import com.editora.text.LspDiagnostic;
import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.Hover;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.MarkupContent;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.SymbolKind;
import org.eclipse.lsp4j.WorkspaceSymbol;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A document's companion server ({@link LspCompanions}) through {@link LspManager}, both servers fakes: it is sent the
 * document's open (under the protocol id), changes, saves and close; its completion items follow the primary's and
 * are resolved by it; its hover follows the primary's; its diagnostics are shown with the primary's, each server's
 * latest, and go when it closes; its workspace symbols join the primary's.
 */
@Tag("fx")
class LspCompanionFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @TempDir
    Path root;

    private LspManager manager;
    private List<FakeLanguageServer> fakes;
    private final List<List<LspDiagnostic>> shown = new CopyOnWriteArrayList<>();
    private Path file;

    private static ServerCapabilities caps() {
        var caps = new ServerCapabilities();
        caps.setCompletionProvider(new org.eclipse.lsp4j.CompletionOptions(true, List.of(".")));
        caps.setHoverProvider(true);
        caps.setWorkspaceSymbolProvider(true);
        caps.setTextDocumentSync(org.eclipse.lsp4j.TextDocumentSyncKind.Full);
        return caps;
    }

    @BeforeEach
    void setUp() throws Exception {
        manager = new LspManager((f, d) -> shown.add(d), (t, m) -> {});
        fakes = LspTestHooks.useFakeSessions(manager, caps());
        manager.configure(true, Map.of("java", "jdtls", SpringBootServer.SERVER_ID, "java -jar spring.jar"));
        file = root.resolve("Shop.java");
        Files.writeString(file, "class Shop {}\n");
        fx(() -> {
            manager.openDocument(file, root, "java", "class Shop {}\n");
            manager.openCompanion(file, root, SpringBootServer.JAVA_LANGUAGE_ID, "class Shop {}\n");
        });
        Await.until(() -> fakes.size() == 2 && !fakes.get(1).opened.isEmpty(), "both servers opened the file");
    }

    @AfterEach
    void tearDown() {
        if (manager != null) {
            manager.shutdownAll();
        }
    }

    private FakeLanguageServer primary() {
        return fakes.get(0);
    }

    private FakeLanguageServer companion() {
        return fakes.get(1);
    }

    private static void fx(Runnable r) throws Exception {
        var done = new CompletableFuture<Void>();
        Platform.runLater(() -> {
            try {
                r.run();
                done.complete(null);
            } catch (Throwable t) {
                done.completeExceptionally(t);
            }
        });
        done.get();
    }

    @Test
    void theCompanionIsSentTheDocumentUnderItsProtocolIdAndEveryChangeAndSave() throws Exception {
        assertEquals("java", companion().opened.get(0).getTextDocument().getLanguageId(), "it is sent java");
        assertTrue(manager.hasCompanion(file));

        fx(() -> manager.changeDocument(file, "class Shop { int n; }\n"));
        Await.until(() -> !primary().changed.isEmpty() && !companion().changed.isEmpty(), "both told of the change");
        fx(() -> manager.saveDocument(file, "class Shop { int n; }\n"));
        Await.until(() -> !primary().saved.isEmpty() && !companion().saved.isEmpty(), "both told of the save");

        fx(() -> manager.closeDocument(file));
        Await.until(() -> !companion().closed.isEmpty(), "the companion is told of the close");
        assertFalse(manager.hasCompanion(file));
    }

    @Test
    void completionOffersBothServersItemsAndTheCompanionResolvesItsOwn() throws Exception {
        primary().completionFuture =
                CompletableFuture.completedFuture(Either.forLeft(List.of(new CompletionItem("toString"))));
        companion().completionFuture =
                CompletableFuture.completedFuture(Either.forLeft(List.of(new CompletionItem("server.port"))));
        var result = new AtomicReference<CompletionResult>();
        fx(() -> manager.completion(file, 0, 6, 1, null, item -> null, result::set));
        Await.until(() -> result.get() != null, "the completion answered");

        List<String> labels = new ArrayList<>();
        result.get().items().forEach(c -> labels.add(c.label()));
        assertTrue(labels.contains("toString") && labels.contains("server.port"), labels.toString());

        var companionItem = (CompletionItem) result.get().items().stream()
                .filter(c -> c.label().equals("server.port"))
                .findFirst()
                .orElseThrow()
                .resolveToken();
        fx(() -> manager.resolveCompletion(file, companionItem, edits -> {}));
        Await.until(() -> !companion().resolvedCompletions.isEmpty(), "resolved by the companion");
        assertTrue(primary().resolvedCompletions.isEmpty(), "not by the primary");
    }

    @Test
    void aSilentCompanionDoesNotHoldThePrimarysItemsBack() throws Exception {
        primary().completionFuture =
                CompletableFuture.completedFuture(Either.forLeft(List.of(new CompletionItem("toString"))));
        companion().completionFuture = new CompletableFuture<>(); // never answers
        var result = new AtomicReference<CompletionResult>();
        fx(() -> manager.completion(file, 0, 6, 1, null, item -> null, result::set));
        Await.until(() -> result.get() != null, "the primary's items, after the companion's short wait");
        assertEquals("toString", result.get().items().get(0).label());
    }

    @Test
    void aCompanionThatRunsOutOfTimeIsCancelledOnTheServerAndWaitedForLessUntilItRecovers() throws Exception {
        primary().completionFuture =
                CompletableFuture.completedFuture(Either.forLeft(List.of(new CompletionItem("toString"))));
        var silent = new CompletableFuture<Either<List<CompletionItem>, org.eclipse.lsp4j.CompletionList>>();
        companion().completionFuture = silent; // indexing: never answers in time
        var session = manager.companions.of(LspTestHooks.uri(file));
        assertEquals(LspAssists.COMPANION_COMPLETION_MILLIS, manager.assists.companionWaitMillis(session));

        var result = new AtomicReference<CompletionResult>();
        fx(() -> manager.completion(file, 0, 6, 1, null, item -> null, result::set));
        Await.until(() -> result.get() != null, "the primary's items, after the companion's wait");
        assertTrue(silent.isCancelled(), "the abandoned request was cancelled, so the server is told");
        assertEquals(
                LspAssists.SLOW_COMPANION_COMPLETION_MILLIS,
                manager.assists.companionWaitMillis(session),
                "the next keystrokes wait for it only briefly");

        companion().completionFuture =
                CompletableFuture.completedFuture(Either.forLeft(List.of(new CompletionItem("server.port"))));
        result.set(null);
        fx(() -> manager.completion(file, 0, 6, 1, null, item -> null, result::set));
        Await.until(() -> result.get() != null, "answered");
        assertEquals(LspAssists.COMPANION_COMPLETION_MILLIS, manager.assists.companionWaitMillis(session), "recovered");
    }

    @Test
    void cancellingACompletionCancelsTheCompanionsRequestToo() throws Exception {
        primary().completionFuture = new CompletableFuture<>();
        var pending = new CompletableFuture<Either<List<CompletionItem>, org.eclipse.lsp4j.CompletionList>>();
        companion().completionFuture = pending;
        var cancel = new AtomicReference<Runnable>();
        fx(() -> cancel.set(manager.completion(file, 0, 6, 1, null, item -> null, r -> {})));
        cancel.get().run();
        assertTrue(pending.isCancelled(), "the companion's request on the wire was cancelled");
    }

    @Test
    void theCompanionsHoverFollowsThePrimarys() throws Exception {
        primary().hoverFuture =
                CompletableFuture.completedFuture(new Hover(new MarkupContent("markdown", "class Shop")));
        companion().hoverFuture =
                CompletableFuture.completedFuture(new Hover(new MarkupContent("markdown", "Bean `shop`")));
        var text = new AtomicReference<String>();
        fx(() -> manager.hover(file, 0, 7, text::set));
        Await.until(() -> text.get() != null, "the hover answered");
        assertEquals("class Shop\n\n---\n\nBean `shop`", text.get());
    }

    private static Diagnostic problem(String message) {
        return new Diagnostic(new Range(new Position(0, 0), new Position(0, 5)), message);
    }

    private List<String> lastShown() {
        List<String> out = new ArrayList<>();
        shown.get(shown.size() - 1).forEach(d -> out.add(d.message()));
        return out;
    }

    @Test
    void bothServersDiagnosticsAreShownEachServersLatestAndTheCompanionsGoWithIt() throws Exception {
        String uri = LspTestHooks.uri(file);
        fx(() -> manager.sessionForTest(file)
                .publishDiagnostics(new PublishDiagnosticsParams(uri, List.of(problem("java problem")))));
        Await.until(() -> !shown.isEmpty() && lastShown().equals(List.of("java problem")), "the primary's");
        fx(() -> manager.companions
                .of(uri)
                .publishDiagnostics(new PublishDiagnosticsParams(uri, List.of(problem("spring problem")))));
        Await.until(() -> lastShown().equals(List.of("java problem", "spring problem")), "both, the primary's first");
        fx(() -> manager.sessionForTest(file).publishDiagnostics(new PublishDiagnosticsParams(uri, List.of())));
        Await.until(() -> lastShown().equals(List.of("spring problem")), "the primary cleared its own only");

        fx(() -> manager.closeCompanion(file));
        Await.until(() -> lastShown().isEmpty(), "the companion's go with it");
        assertTrue(companion().closed.size() == 1 && primary().closed.isEmpty(), "only the companion closed");
    }

    @Test
    void aCompanionOpenedAfterThePrimaryPublishedKeepsThePrimarysDiagnostics() throws Exception {
        String uri = LspTestHooks.uri(file);
        fx(() -> manager.closeCompanion(file));
        fx(() -> manager.sessionForTest(file)
                .publishDiagnostics(new PublishDiagnosticsParams(uri, List.of(problem("java problem")))));
        Await.until(() -> !shown.isEmpty() && lastShown().equals(List.of("java problem")), "the primary's, alone");

        // Trust given late, the server installed or restarted: the companion opens on a file already reported.
        fx(() -> manager.openCompanion(file, root, SpringBootServer.JAVA_LANGUAGE_ID, "class Shop {}\n"));
        assertTrue(manager.hasCompanion(file), "the companion is back");
        int before = shown.size();
        fx(() -> manager.companions.of(uri).publishDiagnostics(new PublishDiagnosticsParams(uri, List.of())));
        Await.until(() -> shown.size() > before, "the companion's first report was shown");
        assertEquals(List.of("java problem"), lastShown(), "the primary's problem is still shown");
    }

    @Test
    void aCompanionThatCrashesTakesItsDiagnosticsAndLiveNotesWithIt() throws Exception {
        String uri = LspTestHooks.uri(file);
        var gone = new CopyOnWriteArrayList<Path>();
        fx(() -> manager.setOnCompanionGone(gone::add));
        fx(() -> manager.sessionForTest(file)
                .publishDiagnostics(new PublishDiagnosticsParams(uri, List.of(problem("java problem")))));
        fx(() -> manager.companions
                .of(uri)
                .publishDiagnostics(new PublishDiagnosticsParams(uri, List.of(problem("spring problem")))));
        Await.until(() -> lastShown().equals(List.of("java problem", "spring problem")), "both");

        manager.companions.of(uri).simulateServerDeathForTest();

        Await.until(() -> lastShown().equals(List.of("java problem")), "the primary's alone, at once");
        Await.until(() -> gone.contains(file), "the window is told, so the crashed app's live notes go");
        assertFalse(manager.hasCompanion(file));
        assertTrue(manager.isManaged(file), "the file stays on its own server");
    }

    @Test
    void theCompanionsWorkspaceSymbolsJoinThePrimarys() throws Exception {
        primary().workspaceSymbolResponse = List.of(new WorkspaceSymbol(
                "Shop",
                SymbolKind.Class,
                Either.forLeft(
                        new Location(LspTestHooks.uri(file), new Range(new Position(0, 6), new Position(0, 10))))));
        companion().workspaceSymbolResponse = List.of(new WorkspaceSymbol(
                "@/orders -- GET",
                SymbolKind.Method,
                Either.forLeft(
                        new Location(LspTestHooks.uri(file), new Range(new Position(0, 6), new Position(0, 10))))));
        var names = new AtomicReference<List<String>>();
        fx(() -> manager.streamWorkspaceSymbols(
                file,
                "",
                partial -> {},
                all -> names.set(all.stream().map(m -> m.name()).toList())));
        Await.until(() -> names.get() != null, "the search finished");
        assertEquals(List.of("Shop", "@/orders -- GET"), names.get());
    }
}
