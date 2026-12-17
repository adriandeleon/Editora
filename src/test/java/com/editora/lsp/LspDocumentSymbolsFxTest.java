package com.editora.lsp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import javafx.application.Platform;

import com.editora.fold.FoldRegions;
import com.editora.text.ColorChoice;
import com.editora.text.ColorSwatch;
import org.eclipse.lsp4j.DocumentSymbol;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.Position;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link LspDocumentSymbols} against a running (fake) server: the outline when the server fails or says nothing, the
 * outline of a file with no tab (lent to the server for the request), Go to Super Method's member extents and the
 * JDK classes it remembers, the features a server does not offer, and how a streamed Go to Symbol hands its batches
 * to the UI.
 */
@Tag("fx")
class LspDocumentSymbolsFxTest {

    private static final long WAIT_SECONDS = 10;

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @TempDir
    Path root;

    private LspManager manager;
    private final List<FakeLanguageServer> fakes = new CopyOnWriteArrayList<>();
    private Path file;

    /** Capabilities the next session is attached with; a test sets this before opening. */
    private ServerCapabilities capabilities = new ServerCapabilities();

    @BeforeEach
    void setUp() throws Exception {
        manager = new LspManager((f, d) -> {}, (t, m) -> {});
        manager.setSessionStarterForTest(session -> {
            FakeLanguageServer fake = new FakeLanguageServer();
            fakes.add(fake);
            session.attachForTest(fake, capabilities);
        });
        manager.configure(true, Map.of("java", "jdtls"));
        file = Files.writeString(root.resolve("A.java"), "class A {}\n");
    }

    @AfterEach
    void tearDown() {
        manager.shutdownAll();
    }

    private FakeLanguageServer open() {
        manager.openDocument(file, root, "java", "class A {}\n");
        return fakes.get(0);
    }

    /** Runs a request and blocks for its FX-thread callback, returning what it delivered (which may be null). */
    private static <T> T await(Consumer<Consumer<T>> request) throws Exception {
        var result = new AtomicReference<T>();
        var latch = new CountDownLatch(1);
        request.accept(v -> {
            result.set(v);
            latch.countDown();
        });
        assertTrue(latch.await(WAIT_SECONDS, TimeUnit.SECONDS), "the callback never fired");
        return result.get();
    }

    private static void onFx(Runnable r) throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                r.run();
                done.complete(null);
            } catch (Throwable t) {
                done.completeExceptionally(t);
            }
        });
        done.get(WAIT_SECONDS, TimeUnit.SECONDS);
    }

    /** Every runnable posted to the FX thread before this call has run. */
    private static void drainFx() throws Exception {
        onFx(() -> {});
    }

    private static Range range(int line, int from, int to) {
        return new Range(new Position(line, from), new Position(line, to));
    }

    private static Either<SymbolInformation, DocumentSymbol> type(String name, String... methods) {
        List<DocumentSymbol> children = new ArrayList<>();
        int line = 1;
        for (String m : methods) {
            children.add(new DocumentSymbol(m, SymbolKind.Method, range(line, 2, 20), range(line, 6, 6 + m.length())));
            line++;
        }
        var t = new DocumentSymbol(name, SymbolKind.Class, range(0, 0, 40), range(0, 6, 6 + name.length()));
        t.setChildren(children);
        return Either.forRight(t);
    }

    private Path closedFile() throws Exception {
        return Files.writeString(root.resolve("B.java"), "class B { void go() {} }\n");
    }

    // --- the outline --------------------------------------------------------------------------------------------

    @Test
    void theOutlineIsEmptyWhenTheServerFailsOrAnswersNothing() throws Exception {
        capabilities.setDocumentSymbolProvider(true);
        var fake = open();
        fake.documentSymbolResponse = List.of(type("A", "go"));
        assertEquals(
                List.of("A"),
                this.<List<SymbolNode>>await(cb -> manager.documentSymbols(file, cb)).stream()
                        .map(SymbolNode::name)
                        .toList());

        fake.failEverything = true;
        assertEquals(List.of(), this.<List<SymbolNode>>await(cb -> manager.documentSymbols(file, cb)));
        assertEquals(List.of(), this.<List<SymbolNode>>await(cb -> manager.latestDocumentSymbols(file, cb)));

        fake.failEverything = false;
        fake.documentSymbolResponse = null;
        assertEquals(List.of(), this.<List<SymbolNode>>await(cb -> manager.documentSymbols(file, cb)));
        assertEquals(List.of(), this.<List<SymbolNode>>await(cb -> manager.latestDocumentSymbols(file, cb)));
    }

    // --- a file with no tab ----------------------------------------------------------------------------------

    @Test
    void aClosedFileIsOutlinedOnlyByARunningServerThatOutlines() throws Exception {
        assertFalse(manager.outlinesClosedFile(null));
        Path b = closedFile();
        assertFalse(manager.outlinesClosedFile(b), "no server runs");

        open(); // a server runs now, but it was not said to outline
        assertFalse(manager.outlinesClosedFile(b));
        assertNull(this.<List<SymbolNode>>await(cb -> manager.closedFileSymbols(b, "class B {}", cb)));
    }

    @Test
    void aClosedFileIsLentForItsOutlineAndGivenBackAfter() throws Exception {
        capabilities.setDocumentSymbolProvider(true);
        var fake = open();
        Path b = closedFile();
        String uri = LspManager.uri(b);
        fake.documentSymbolByUri.put(uri, List.of(type("B", "go")));
        assertTrue(manager.outlinesClosedFile(b));

        List<SymbolNode> outline = await(cb -> manager.closedFileSymbols(b, "class B { void go() {} }\n", cb));

        assertEquals(List.of("B"), outline.stream().map(SymbolNode::name).toList());
        assertTrue(
                fake.opened.stream().anyMatch(o -> o.getTextDocument().getUri().equals(uri)), "lent");
        assertTrue(
                fake.closed.stream().anyMatch(c -> c.getTextDocument().getUri().equals(uri)), "and given back");
    }

    @Test
    void aFileTheServerHasOpenIsAskedAsItIsAndNoAnswerIsNoOutline() throws Exception {
        capabilities.setDocumentSymbolProvider(true);
        var fake = open();
        fake.documentSymbolResponse = List.of(type("A"));
        int opened = fake.opened.size();

        List<SymbolNode> outline = await(cb -> manager.closedFileSymbols(file, "something else", cb));

        assertEquals(List.of("A"), outline.stream().map(SymbolNode::name).toList());
        assertEquals(opened, fake.opened.size(), "not opened again over the editor's text");
        assertEquals(List.of(), fake.closed, "nor closed under the editor");

        fake.documentSymbolResponse = null; // the server answered, with nothing
        assertNull(this.<List<SymbolNode>>await(cb -> manager.closedFileSymbols(file, "class A {}", cb)));
    }

    @Test
    void aClosedFileWhoseServerFailsOrAnswersAnEmptyOutlineHasNoOutline() throws Exception {
        // The session reports a failed request as an empty list; the Javadoc promised null for a failure, and the
        // Map's ClosedFileSymbols reads null as "none": one value for every way of having no outline.
        capabilities.setDocumentSymbolProvider(true);
        var fake = open();
        Path b = closedFile();
        assertTrue(manager.outlinesClosedFile(b));

        fake.failEverything = true;
        assertNull(this.<List<SymbolNode>>await(cb -> manager.closedFileSymbols(b, "class B {}", cb)), "it failed");

        fake.failEverything = false;
        fake.documentSymbolResponse = List.of();
        assertNull(this.<List<SymbolNode>>await(cb -> manager.closedFileSymbols(b, "class B {}", cb)), "it had none");
    }

    @Test
    void noClosedFileIsOutlinedOnceTheManagerIsOffOrClosed() throws Exception {
        capabilities.setDocumentSymbolProvider(true);
        open();
        Path b = closedFile();
        assertTrue(manager.outlinesClosedFile(b));
        manager.configure(false, Map.of("java", "jdtls"));
        assertFalse(manager.outlinesClosedFile(b), "language servers are off");
        manager.close();
        assertFalse(manager.outlinesClosedFile(b), "the window closed");
    }

    // --- member extents (Go to Super Method) -------------------------------------------------------------------

    @Test
    void aJdkClassesMembersAreAskedOnceAndADependencysEveryTime() throws Exception {
        capabilities.setDocumentSymbolProvider(true);
        var fake = open();
        String jdk = "jdt://contents/java.base/java.util/List.class?=demo/%5C/usr%5C/lib%5C/jrt-fs.jar%60java.base";
        String dependency = "jdt://contents/guava-33.jar/com.google.common.collect/ImmutableList.class";
        fake.documentSymbolByUri.put(jdk, List.of(type("List", "size", "get")));
        fake.documentSymbolByUri.put(dependency, List.of(type("ImmutableList", "of")));

        List<MemberSpan> first = await(cb -> manager.memberSpans(file, null, jdk, cb));
        List<MemberSpan> again = await(cb -> manager.memberSpans(file, null, jdk, cb));
        assertEquals(first, again);
        assertEquals(1, fake.documentSymbols.size(), "a JDK class does not change: asked once");

        for (int i = 0; i < 2; i++) {
            assertEquals(
                    1,
                    this.<List<MemberSpan>>await(cb -> manager.memberSpans(file, null, dependency, cb))
                            .size());
        }
        assertEquals(3, fake.documentSymbols.size(), "a dependency's jar can be rebuilt: asked each time");
    }

    @Test
    void aJdkClassWithNoMembersOrAFailureIsNotRemembered() throws Exception {
        capabilities.setDocumentSymbolProvider(true);
        var fake = open();
        String jdk = "jdt://contents/java.base/java.lang/Object.class?=jrt-fs.jar";
        fake.documentSymbolByUri.put(jdk, List.of());
        assertEquals(List.of(), this.<List<MemberSpan>>await(cb -> manager.memberSpans(file, null, jdk, cb)));
        fake.failEverything = true;
        assertEquals(List.of(), this.<List<MemberSpan>>await(cb -> manager.memberSpans(file, null, jdk, cb)));
        fake.failEverything = false;
        fake.documentSymbolByUri.put(jdk, List.of(type("Object", "hashCode")));
        List<MemberSpan> members = await(cb -> manager.memberSpans(file, null, jdk, cb));
        assertEquals(1, members.size());
        assertEquals(3, fake.documentSymbols.size(), "nothing was remembered until there was something");
    }

    @Test
    void membersWithoutAServerAreNone() throws Exception {
        Path b = closedFile();
        assertEquals(List.of(), this.<List<MemberSpan>>await(cb -> manager.memberSpans(b, null, null, cb)));
    }

    // --- what a server does not offer --------------------------------------------------------------------------

    @Test
    void aServerWithoutTheFeaturesIsNotAskedForThem() throws Exception {
        var fake = open();
        assertFalse(manager.supportsFoldingRanges(file));
        assertFalse(manager.supportsSelectionRanges(file));
        assertFalse(manager.supportsDocumentColor(file));
        assertEquals(List.of(), this.<List<FoldRegions.Region>>await(cb -> manager.foldingRanges(file, cb)));
        assertEquals(List.of(), this.<List<int[]>>await(cb -> manager.selectionRanges(file, 0, 0, new int[] {0}, cb)));
        assertEquals(List.of(), this.<List<ColorSwatch>>await(cb -> manager.documentColors(file, cb)));
        ColorSwatch literal = new ColorSwatch(0, 0, 1, 0, 0, 1, 0, 4);
        assertEquals(List.of(), this.<List<ColorChoice>>await(cb -> manager.colorPresentations(file, literal, cb)));
        assertEquals(List.of(), fake.foldingRanges);
        assertEquals(List.of(), fake.colorPresentations);
    }

    @Test
    void aServerThatOffersThemSaysSo() throws Exception {
        capabilities.setFoldingRangeProvider(true);
        capabilities.setSelectionRangeProvider(true);
        open();
        assertTrue(manager.supportsFoldingRanges(file));
        assertTrue(manager.supportsSelectionRanges(file));
        assertFalse(manager.supportsFoldingRanges(root.resolve("unopened.py")), "no server for that file");
    }

    // --- Go to Symbol ---------------------------------------------------------------------------------------------

    @Test
    void aFailedSymbolSearchIsNoMatches() throws Exception {
        capabilities.setWorkspaceSymbolProvider(true);
        var fake = open();
        fake.failEverything = true;
        assertEquals(
                List.of(),
                this.<List<LspManager.WorkspaceSymbolMatch>>await(cb -> manager.workspaceSymbols(file, "A", cb)));
        assertEquals(1, fake.workspaceSymbols.size(), "it was asked");
    }

    @Test
    void resolvingAListAsksOnlyForTheSymbolsWithoutALine() throws Exception {
        var options = new WorkspaceSymbolOptions();
        options.setResolveProvider(true);
        capabilities.setWorkspaceSymbolProvider(options);
        var fake = open();
        String uri = file.toUri().toString();
        var uriOnly =
                new WorkspaceSymbol("go", SymbolKind.Method, Either.forRight(new WorkspaceSymbolLocation(uri)), "A");
        var ranged = new WorkspaceSymbol("A", SymbolKind.Class, Either.forLeft(new Location(uri, range(0, 6, 7))));
        fake.workspaceSymbolResponse = List.of(uriOnly, ranged);
        fake.workspaceSymbolResolver = ws ->
                new WorkspaceSymbol(ws.getName(), ws.getKind(), Either.forLeft(new Location(uri, range(3, 9, 11))));

        List<LspManager.WorkspaceSymbolMatch> listed = await(cb -> manager.workspaceSymbols(file, "", cb));
        assertEquals(
                List.of(true, false), listed.stream().map(m -> m.needsResolve()).toList());

        List<LspManager.WorkspaceSymbolMatch> all = await(cb -> manager.resolveWorkspaceSymbols(listed, cb));

        assertEquals(List.of(3, 0), all.stream().map(m -> m.line()).toList(), "in order, the listed one as it was");
        assertEquals(listed.get(1), all.get(1));
        assertEquals(1, fake.resolvedWorkspaceSymbols.size(), "only the one without a line was asked about");
    }

    @Test
    void aStreamedSearchWithNoServerEndsAtOnceWithNothing() throws Exception {
        List<List<LspManager.WorkspaceSymbolMatch>> partial = new CopyOnWriteArrayList<>();
        List<LspManager.WorkspaceSymbolMatch> done =
                await(cb -> manager.streamWorkspaceSymbols(root.resolve("x.py"), "A", partial::add, cb));
        assertEquals(List.of(), done);
        assertEquals(List.of(), partial);
    }

    private static LspManager.WorkspaceSymbolMatch match(String name) {
        return new LspManager.WorkspaceSymbolMatch(name, "", "class", Path.of("/p/" + name + ".java"), 0, 0);
    }

    @Test
    void batchesArrivingTogetherReachTheUiAsOneUpdate() throws Exception {
        List<List<LspManager.WorkspaceSymbolMatch>> partial = new CopyOnWriteArrayList<>();
        List<List<LspManager.WorkspaceSymbolMatch>> done = new CopyOnWriteArrayList<>();
        var stream = new LspDocumentSymbols.SymbolStream(partial::add, done::add);

        onFx(() -> {
            stream.add(List.of()); // an empty batch schedules nothing
            stream.add(List.of(match("A")));
            stream.add(List.of(match("B"))); // a flush is already waiting: it carries this one too
        });
        drainFx();

        assertEquals(1, partial.size());
        assertEquals(
                List.of("A", "B"),
                partial.getFirst().stream().map(m -> m.name()).toList());
        assertEquals(List.of(), done);
    }

    @Test
    void aFlushThatLandsAfterTheReplyIsSkippedAndTheReplyCarriesEverything() throws Exception {
        List<List<LspManager.WorkspaceSymbolMatch>> partial = new CopyOnWriteArrayList<>();
        List<List<LspManager.WorkspaceSymbolMatch>> done = new CopyOnWriteArrayList<>();
        var stream = new LspDocumentSymbols.SymbolStream(partial::add, done::add);

        onFx(() -> {
            stream.add(List.of(match("A")));
            stream.finish(List.of(match("B")));
            stream.add(List.of(match("late"))); // after the reply: nothing more
        });
        drainFx();

        assertEquals(List.of(), partial, "the reply came before the flush ran");
        assertEquals(1, done.size());
        assertEquals(
                List.of("A", "B"), done.getFirst().stream().map(m -> m.name()).toList());
    }

    @Test
    void aCancelledSearchTellsTheUiNothingMore() throws Exception {
        List<List<LspManager.WorkspaceSymbolMatch>> partial = new CopyOnWriteArrayList<>();
        List<List<LspManager.WorkspaceSymbolMatch>> done = new CopyOnWriteArrayList<>();
        var flushCancelled = new LspDocumentSymbols.SymbolStream(partial::add, done::add);
        var replyCancelled = new LspDocumentSymbols.SymbolStream(partial::add, done::add);
        var cancelledFirst = new LspDocumentSymbols.SymbolStream(partial::add, done::add);

        onFx(() -> {
            flushCancelled.add(List.of(match("A")));
            flushCancelled.cancel(); // before its flush ran
            replyCancelled.finish(List.of(match("B")));
            replyCancelled.cancel(); // before its reply reached the UI
            cancelledFirst.cancel();
            cancelledFirst.add(List.of(match("C")));
            cancelledFirst.finish(List.of(match("D")));
        });
        drainFx();

        assertEquals(List.of(), partial);
        assertEquals(List.of(), done);
    }
}
