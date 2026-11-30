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
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import com.editora.testkit.Await;
import com.google.gson.JsonParser;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.ProgressParams;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.SymbolInformation;
import org.eclipse.lsp4j.SymbolKind;
import org.eclipse.lsp4j.WorkspaceSymbol;
import org.eclipse.lsp4j.WorkspaceSymbolLocation;
import org.eclipse.lsp4j.WorkspaceSymbolOptions;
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
 * Go to Symbol through the real {@link LspManager} → {@link LanguageServerSession} wiring, against the fake
 * server: a {@code workspace/symbol} answer streamed as partial results ({@code $/progress} under the request's
 * {@code partialResultToken}), a streamed request cancelled by a newer one, and a URI-only symbol resolved
 * ({@code workspaceSymbol/resolve}) only when it is asked for.
 */
@Tag("fx")
class WorkspaceSymbolStreamingFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @TempDir
    Path root;

    private LspManager manager;
    private final List<FakeLanguageServer> fakes = new CopyOnWriteArrayList<>();
    private Path file;
    private Path target;
    private ServerCapabilities capabilities = new ServerCapabilities();

    @BeforeEach
    void setUp() throws Exception {
        manager = new LspManager((f, d) -> {}, (t, m) -> {});
        manager.setSessionStarterForTest(session -> {
            FakeLanguageServer fake = new FakeLanguageServer();
            fakes.add(fake);
            session.setRawSinkForTest(fake.rawSink());
            session.attachForTest(fake, capabilities);
        });
        manager.configure(true, Map.of("java", "jdtls"));
        file = root.resolve("A.java");
        Files.writeString(file, "class A {}\n");
        target = root.resolve("B.java");
    }

    @AfterEach
    void tearDown() {
        manager.shutdownAll();
    }

    private FakeLanguageServer open() {
        manager.openDocument(file, root, "java", "class A {}\n");
        return fakes.get(0);
    }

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

    /** Long enough for a batch that wrongly got through to reach the UI (several flush windows). */
    private static final Duration QUIET = Duration.ofMillis(LspDocumentSymbols.PARTIAL_FLUSH_MILLIS * 4);

    /** A batch of SymbolInformation as Pyright sends it, under {@code token}. */
    private ProgressParams batch(String token, String name, int line) {
        String json = "[{\"name\":\"" + name + "\",\"kind\":5,\"containerName\":\"demo\",\"location\":{\"uri\":\""
                + target.toUri() + "\",\"range\":{\"start\":{\"line\":" + line + ",\"character\":6},"
                + "\"end\":{\"line\":" + line + ",\"character\":7}}}}]";
        return new ProgressParams(Either.forLeft(token), Either.forRight(JsonParser.parseString(json)));
    }

    @Test
    void aStreamedAnswerReachesTheUiAsItArrivesAndAllOfItAtTheEnd() throws Exception {
        capabilities.setWorkspaceSymbolProvider(true);
        var fake = open();
        var reply = new CompletableFuture<Either<List<? extends SymbolInformation>, List<? extends WorkspaceSymbol>>>();
        fake.workspaceSymbolHandler = params -> reply;
        List<List<LspManager.WorkspaceSymbolMatch>> partials = new CopyOnWriteArrayList<>();
        var done = new CompletableFuture<List<LspManager.WorkspaceSymbolMatch>>();

        manager.streamWorkspaceSymbols(file, "B", partials::add, done::complete);

        var sent = FakeLanguageServer.last(fake.workspaceSymbols);
        assertEquals("B", sent.getQuery());
        String token = sent.getPartialResultToken().getLeft();
        assertTrue(token.startsWith(LanguageServerSession.PARTIAL_TOKEN_PREFIX), token);
        LanguageServerSession session = manager.sessionForTest(file);
        session.notifyProgress(batch(token, "B", 3));
        session.notifyProgress(batch(token, "Bee", 5));
        session.notifyProgress(batch("someone-else", "Nope", 9)); // another request's: not ours
        Await.until(() -> !partials.isEmpty() && partials.getLast().size() == 2, "both batches reach the UI");

        assertFalse(partials.isEmpty(), "the batches reach the UI before the reply");
        assertTrue(partials.size() <= 2, "batches are coalesced, never one update per symbol");
        assertEquals(
                List.of(
                        new LspManager.WorkspaceSymbolMatch("B", "demo", "class", target, 3, 6),
                        new LspManager.WorkspaceSymbolMatch("Bee", "demo", "class", target, 5, 6)),
                partials.getLast());
        assertFalse(done.isDone());

        reply.complete(Either.forRight(List.of())); // Pyright replies empty once it has streamed everything
        assertEquals(partials.getLast(), done.get(10, TimeUnit.SECONDS), "done carries every streamed match");
        assertEquals(0, session.partialResultSinks(), "the token is forgotten with the reply");

        int before = partials.size();
        session.notifyProgress(batch(token, "Late", 7));
        assertFalse(Await.holdsWithin(() -> partials.size() != before, QUIET), "a batch after the reply goes nowhere");
    }

    @Test
    void aServerThatDoesNotStreamAnswersInTheReplyAlone() throws Exception {
        capabilities.setWorkspaceSymbolProvider(true);
        var fake = open();
        fake.workspaceSymbolResponse = List.of(new WorkspaceSymbol(
                "B",
                SymbolKind.Class,
                Either.forLeft(
                        new Location(target.toUri().toString(), new Range(new Position(2, 6), new Position(2, 7)))),
                "demo"));
        List<List<LspManager.WorkspaceSymbolMatch>> partials = new CopyOnWriteArrayList<>();

        List<LspManager.WorkspaceSymbolMatch> all =
                await(done -> manager.streamWorkspaceSymbols(file, "B", partials::add, done));

        assertEquals(List.of(new LspManager.WorkspaceSymbolMatch("B", "demo", "class", target, 2, 6)), all);
        assertTrue(partials.isEmpty());
    }

    @Test
    void cancellingAStreamedRequestCancelsItOnTheWireAndSilencesIt() throws Exception {
        capabilities.setWorkspaceSymbolProvider(true);
        var fake = open();
        var reply = new CompletableFuture<Either<List<? extends SymbolInformation>, List<? extends WorkspaceSymbol>>>();
        fake.workspaceSymbolHandler = params -> reply;
        List<List<LspManager.WorkspaceSymbolMatch>> partials = new CopyOnWriteArrayList<>();
        var done = new CompletableFuture<List<LspManager.WorkspaceSymbolMatch>>();

        Runnable cancel = manager.streamWorkspaceSymbols(file, "Pa", partials::add, done::complete);
        String token = FakeLanguageServer.last(fake.workspaceSymbols)
                .getPartialResultToken()
                .getLeft();
        cancel.run();
        LanguageServerSession session = manager.sessionForTest(file);
        session.notifyProgress(batch(token, "Pad", 1));
        assertFalse(Await.holdsWithin(() -> !partials.isEmpty(), QUIET), "a cancelled request's batch goes nowhere");

        assertTrue(reply.isCancelled(), "the request itself is cancelled ($/cancelRequest on the wire)");
        assertEquals(0, session.partialResultSinks());
        assertTrue(partials.isEmpty());
        assertFalse(done.isDone(), "a cancelled request answers no one");
    }

    @Test
    void aUriOnlySymbolIsResolvedOnlyWhenAskedFor() throws Exception {
        var options = new WorkspaceSymbolOptions();
        options.setResolveProvider(true);
        capabilities.setWorkspaceSymbolProvider(options);
        var fake = open();
        var uriOnly = new WorkspaceSymbol(
                "C",
                SymbolKind.Method,
                Either.forRight(new WorkspaceSymbolLocation(target.toUri().toString())),
                "B");
        uriOnly.setData(JsonParser.parseString("{\"id\":7}"));
        fake.workspaceSymbolResponse = List.of(uriOnly);
        fake.workspaceSymbolResolver = ws -> new WorkspaceSymbol(
                ws.getName(),
                ws.getKind(),
                Either.forLeft(
                        new Location(target.toUri().toString(), new Range(new Position(12, 4), new Position(12, 5)))),
                ws.getContainerName());

        List<LspManager.WorkspaceSymbolMatch> listed = await(cb -> manager.workspaceSymbols(file, "C", cb));
        var c = listed.get(0);
        assertTrue(c.needsResolve());
        assertEquals(0, c.line(), "listed without its line");
        assertTrue(fake.resolvedWorkspaceSymbols.isEmpty(), "listing resolves nothing");

        LspManager.WorkspaceSymbolMatch picked = await(cb -> manager.resolveWorkspaceSymbol(c, cb));
        assertEquals(new LspManager.WorkspaceSymbolMatch("C", "B", "method", target, 12, 4), picked);
        assertEquals(1, fake.resolvedWorkspaceSymbols.size());
        assertEquals(
                JsonParser.parseString("{\"id\":7}"),
                fake.resolvedWorkspaceSymbols.get(0).getData(),
                "the server's own symbol, data and all, goes back to it");

        var sameAgain = new AtomicReference<LspManager.WorkspaceSymbolMatch>();
        manager.resolveWorkspaceSymbol(picked, sameAgain::set);
        assertEquals(picked, sameAgain.get(), "a resolved symbol is handed back at once");
        assertEquals(1, fake.resolvedWorkspaceSymbols.size());

        List<LspManager.WorkspaceSymbolMatch> all = await(cb -> manager.resolveWorkspaceSymbols(listed, cb));
        assertEquals(List.of(picked), all);

        fake.workspaceSymbolResolver = null; // the resolve fails
        LspManager.WorkspaceSymbolMatch failed = await(cb -> manager.resolveWorkspaceSymbol(c, cb));
        assertEquals(new LspManager.WorkspaceSymbolMatch("C", "B", "method", target, 0, 0), failed);
        assertFalse(failed.needsResolve(), "the file still opens, at its top");
    }
}
