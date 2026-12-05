package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;

import javafx.scene.control.Label;
import javafx.util.Duration;

import com.editora.config.ConfigManager;
import com.editora.editor.EditorBuffer;
import com.editora.git.GitService;
import com.editora.git.GitStatus;
import com.editora.lsp.FakeLanguageServer;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspTestHooks;
import com.editora.testkit.Await;
import org.eclipse.lsp4j.Hover;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.MarkupContent;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.ServerCapabilities;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Show Hover and Go to Definition on a diff's line the file does not have, against a real window, repository and a fake
 * language server: the revision is lent to the server as a temporary document for the one request, asked at the
 * caret's place in the revision, and always closed again.
 */
@Tag("fx")
class DiffCodeIntelRevisionFxTest {

    /** The committed revision: line 2 ({@code two}) is changed in the working tree. */
    private static final String REVISION = "class App {\n  int one() { return 1; }\n  int two() { return one(); }\n}\n";

    private static final String WORKING = "class App {\n  int one() { return 1; }\n  int three() { return 3; }\n}\n";

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private List<FakeLanguageServer> fakes;
    private LspManager lsp;
    private GitTestRepo repo;
    private Path file;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static <T> T onFx(Callable<T> c) {
        try {
            return FxTestSupport.callOnFx(c);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @BeforeEach
    void setUp() throws Exception {
        repo = GitTestRepo.init(dir);
        file = repo.write("App.java", REVISION);
        repo.write("Other.java", "class Other {}\n");
        repo.write("notes.txt", "a\nb\n");
        repo.commitAll("init");
        repo.write("App.java", WORKING);
        repo.write("notes.txt", "a\nB\n");
        Path cfg = Files.createDirectories(dir.resolve("config"));
        String anExecutable = ProcessHandle.current().info().command().orElseThrow();
        ServerCapabilities caps = LspTestHooks.caps();
        caps.setHoverProvider(true);
        caps.setDefinitionProvider(true);
        caps.setDocumentSymbolProvider(true);
        @SuppressWarnings("unchecked")
        List<FakeLanguageServer>[] made = new List[1];
        fx = FxWindowFixture.create(cfg, false, false, false, List.of(), controller -> {
            LspManager manager = FxTestSupport.field(controller, "lspManager");
            made[0] = LspTestHooks.useFakeSessions(manager, caps);
            ConfigManager c = FxTestSupport.field(controller, "config");
            c.getSettings().setLspSupport(true);
            c.getSettings().setJavaLspEnabled(true);
            c.getSettings().setJavaLspCommand(anExecutable);
            LspCoordinator coordinator = FxTestSupport.field(controller, "lspCoordinator");
            coordinator.applySupport();
        });
        fakes = made[0];
        lsp = FxTestSupport.field(fx.controller, "lspManager");
        // The file open in a tab: its server runs, as it does while one reviews a change.
        FxTestSupport.runOnFx(() -> FxTestSupport.call(
                FxTestSupport.field(fx.controller, "fileWorkflows"), "openPath", new Class<?>[] {Path.class}, file));
        Await.until(() -> onFx(() -> lsp.isManaged(file)) && !fakes.isEmpty(), "the file's server to run");
        GitCoordinator git = FxTestSupport.field(fx.controller, "git");
        GitStatus status = new GitStatus(true, "main", null, 0, 0, List.of());
        FxTestSupport.runOnFx(() -> git.applyState(new GitService.RepoState(repo.root, status, Map.of(), Map.of())));
    }

    @AfterEach
    void tearDown() throws Exception {
        if (fx != null) {
            fx.dispose();
        }
    }

    /** The diff of {@code name}, with the caret on the revision side's row of 1-based revision {@code line}. */
    private DiffViewerPane diffOnRevisionLine(String name, int line, int column) throws Exception {
        DiffCoordinator diff = FxTestSupport.field(fx.controller, "diffCoordinator");
        FxTestSupport.runOnFx(() -> diff.diffGitPanelFile(name, false));
        Await.until(
                () -> {
                    DiffViewerPane p = onFx(() -> new DiffOpsHost(fx.controller).activeDiffPane());
                    return p != null && p.localFile() != null && p.localFile().endsWith(name);
                },
                "the diff opened");
        DiffViewerPane pane = onFx(() -> new DiffOpsHost(fx.controller).activeDiffPane());
        Await.until(() -> onFx(() -> FxTestSupport.field(pane, "leftArea") != null), "the sides are built");
        CodeArea left = onFx(() -> FxTestSupport.field(pane, "leftArea"));
        FocusProbe.untilInWindow(left, "the revision side"); // built is not shown: see untilInWindow
        int row = rowOf(pane, line);
        FocusProbe focus = FxTestSupport.callOnFx(() -> {
            FocusProbe asked = FocusProbe.request(left);
            left.moveTo(row, column);
            return asked;
        });
        focus.await(left::isFocused, "the revision side has the keyboard");
        return pane;
    }

    private static int rowOf(DiffViewerPane pane, int line) {
        int[] nos = onFx(() -> FxTestSupport.field(pane, "leftLineNos"));
        for (int r = 0; r < nos.length; r++) {
            if (nos[r] == line) {
                return r;
            }
        }
        throw new AssertionError("no row of line " + line);
    }

    private String status() {
        return onFx(() -> FxTestSupport.<Label>field(FxTestSupport.<StatusBar>field(fx.controller, "statusBar"), "echo")
                .getText());
    }

    private FakeLanguageServer fake() {
        return fakes.getFirst();
    }

    private static long count(List<String> uris, String uri) {
        return uris.stream().filter(uri::equals).count();
    }

    private List<String> opened() {
        return fake().opened.stream().map(p -> p.getTextDocument().getUri()).toList();
    }

    private List<String> closed() {
        return fake().closed.stream().map(p -> p.getTextDocument().getUri()).toList();
    }

    @Test
    void hoverOnAChangedRevisionLineAsksTheServerAboutTheRevisionAndClosesItAgain() throws Exception {
        Path document = RevisionDocument.documentFor(file, REVISION);
        assertNotNull(document);
        String docUri = LspTestHooks.uri(document);
        fake().hoverResponse = new Hover(new MarkupContent("markdown", "**int one()**"));
        DiffViewerPane pane = diffOnRevisionLine("App.java", 3, 22); // "  int two() { return one(); }": on "one"
        assertNull(onFx(() -> fx.controller.diffIntel.at()), "not a line of the file");
        assertTrue(onFx(() -> fx.controller.diffIntel.hover()));

        Await.until(() -> count(closed(), docUri) == 1, "the revision's document closed");
        var open = fake().opened.stream()
                .filter(p -> docUri.equals(p.getTextDocument().getUri()))
                .findFirst()
                .orElseThrow();
        // Review 2026-11-29, real servers: jdtls took the revision's class App for the file's, so the revision's own
        // members had no hover or definition. Its declaration is lent under a name of the same length.
        assertEquals(
                REVISION.replace("class App", "class Ap$"),
                open.getTextDocument().getText(),
                "the whole text");
        assertEquals("java", open.getTextDocument().getLanguageId());
        var asked = FakeLanguageServer.last(fake().hovers);
        assertEquals(docUri, asked.getTextDocument().getUri());
        assertEquals(new Position(2, 22), asked.getPosition(), "the caret's place in the revision");
        LspPopups popups = onFx(() -> fx.controller.lspCoordinator.popups);
        Await.until(() -> onFx(() -> FxTestSupport.field(popups, "hoverPopup") != null), "the hover shows");
        assertEquals(1, count(opened(), docUri));
        assertTrue(onFx(pane::revisionCaret) != null);
    }

    @Test
    void aFailedOrUnansweredHoverStillClosesTheDocument() throws Exception {
        String docUri = LspTestHooks.uri(RevisionDocument.documentFor(file, REVISION));
        fake().failEverything = true;
        diffOnRevisionLine("App.java", 3, 22);
        assertTrue(onFx(() -> fx.controller.diffIntel.hover()));
        Await.until(() -> count(closed(), docUri) == 1, "closed after a failure");

        fake().failEverything = false;
        fake().hoverFuture = new CompletableFuture<>(); // never answered
        FxTestSupport.runOnFx(() -> fx.controller.diffIntel.answerWait = Duration.millis(200));
        assertTrue(onFx(() -> fx.controller.diffIntel.hover()));
        Await.until(() -> count(closed(), docUri) == 2, "closed when no answer came");
        assertEquals(2, count(opened(), docUri), "one document per request");
    }

    @Test
    void aDefinitionInTheRevisionMovesTheDiffsCaretThere() throws Exception {
        String docUri = LspTestHooks.uri(RevisionDocument.documentFor(file, REVISION));
        fake().definitionHandler =
                p -> List.of(new Location(docUri, new Range(new Position(1, 6), new Position(1, 9))));
        DiffViewerPane pane = diffOnRevisionLine("App.java", 3, 22);
        CodeArea left = onFx(() -> FxTestSupport.field(pane, "leftArea"));
        assertTrue(onFx(() -> fx.controller.diffIntel.definition(() -> {
            throw new AssertionError("not from the file");
        })));
        int row = rowOf(pane, 2);
        Await.until(() -> onFx(left::getCurrentParagraph) == row, "the caret on the revision's line 2");
        assertEquals(6, onFx(left::getCaretColumn));
        assertEquals(tr("status.diff.inRevision", 2), status());
        var asked = FakeLanguageServer.last(fake().definitions);
        assertEquals(docUri, asked.getTextDocument().getUri());
        assertEquals(new Position(2, 22), asked.getPosition());
        Await.until(() -> count(closed(), docUri) == 1, "the revision's document closed");
        assertTrue(onFx(() -> new DiffOpsHost(fx.controller).activeDiffPane()) == pane, "the diff stays");
    }

    /**
     * Review 2026-11-29, real servers: jdtls finds the revision's own method but gives no place for it (the revision is
     * not on disk), so Go to Definition said there was none. The revision's outline has it.
     */
    @Test
    void aDefinitionTheServerHasNoPlaceForComesFromTheRevisionsOutline() throws Exception {
        String docUri = LspTestHooks.uri(RevisionDocument.documentFor(file, REVISION));
        fake().definitionHandler = p -> List.of();
        var one = new org.eclipse.lsp4j.DocumentSymbol(
                "one()",
                org.eclipse.lsp4j.SymbolKind.Method,
                new Range(new Position(1, 2), new Position(1, 25)),
                new Range(new Position(1, 6), new Position(1, 9)));
        var app = new org.eclipse.lsp4j.DocumentSymbol(
                "Ap$",
                org.eclipse.lsp4j.SymbolKind.Class,
                new Range(new Position(0, 0), new Position(3, 1)),
                new Range(new Position(0, 6), new Position(0, 9)),
                null,
                List.of(one));
        fake().documentSymbolByUri.put(docUri, List.of(org.eclipse.lsp4j.jsonrpc.messages.Either.forRight(app)));
        DiffViewerPane pane = diffOnRevisionLine("App.java", 3, 22); // on "one" in "return one();"
        CodeArea left = onFx(() -> FxTestSupport.field(pane, "leftArea"));
        assertTrue(onFx(() -> fx.controller.diffIntel.definition(() -> {})));
        int row = rowOf(pane, 2);
        Await.until(() -> onFx(left::getCurrentParagraph) == row, "the caret on the revision's line 2");
        assertEquals(6, onFx(left::getCaretColumn));
        assertEquals(tr("status.diff.inRevision", 2), status());
        assertEquals(
                docUri,
                FakeLanguageServer.last(fake().documentSymbols)
                        .getTextDocument()
                        .getUri());
        Await.until(() -> count(closed(), docUri) == 1, "the revision's document closed after its outline");
    }

    @Test
    void aDefinitionInAnotherFileOpensIt() throws Exception {
        Path other = repo.root.resolve("Other.java");
        String docUri = LspTestHooks.uri(RevisionDocument.documentFor(file, REVISION));
        fake().definitionHandler =
                p -> List.of(new Location(LspTestHooks.uri(other), new Range(new Position(0, 6), new Position(0, 11))));
        diffOnRevisionLine("App.java", 3, 22);
        assertTrue(onFx(() -> fx.controller.diffIntel.definition(() -> {})));
        Await.until(
                () -> {
                    EditorBuffer b = onFx(
                            () -> (EditorBuffer) FxTestSupport.call(fx.controller, "activeBuffer", new Class<?>[] {}));
                    return b != null && other.equals(b.getPath());
                },
                "Other.java opened");
        Await.until(() -> count(closed(), docUri) == 1, "the revision's document closed");
    }

    @Test
    void aFileWithoutALanguageServerSaysTheLineIsNotInTheFile() throws Exception {
        int before = fake().opened.size();
        diffOnRevisionLine("notes.txt", 2, 0); // "b", changed to "B"
        assertNull(onFx(() -> fx.controller.diffIntel.revisionAt()), "plain text has no server to ask");
        assertTrue(onFx(() -> fx.controller.diffIntel.hover()));
        assertEquals(tr("status.diff.lineNotInFile"), status());
        assertTrue(onFx(() -> fx.controller.diffIntel.definition(() -> {})));
        assertEquals(tr("status.diff.lineNotInFile"), status());
        assertEquals(before, fake().opened.size(), "nothing lent");
    }

    @Test
    void aServerThatIsNotRunningIsSaid() throws Exception {
        diffOnRevisionLine("App.java", 3, 22);
        FxTestSupport.runOnFx(() -> lsp.configure(false, Map.of()));
        assertTrue(onFx(() -> fx.controller.diffIntel.hover()));
        assertEquals(tr("status.diff.revisionNoServer", "App.java"), status());
    }

    @Test
    void theUnifiedViewsRemovedLineIsTheRevisionsAndADefinitionLandsOnItsRow() throws Exception {
        String docUri = LspTestHooks.uri(RevisionDocument.documentFor(file, REVISION));
        fake().definitionHandler =
                p -> List.of(new Location(docUri, new Range(new Position(1, 6), new Position(1, 9))));
        DiffViewerPane pane = diffOnRevisionLine("App.java", 3, 0);
        FxTestSupport.runOnFx(pane::toggleViewMode);
        Await.until(() -> onFx(() -> FxTestSupport.field(pane, "unifiedArea") != null), "the unified view is built");
        CodeArea unified = onFx(() -> FxTestSupport.field(pane, "unifiedArea"));
        List<com.editora.diff.DiffModels.UnifiedRow> rows = onFx(() -> FxTestSupport.field(pane, "unifiedRows"));
        int removed = -1;
        int lineTwo = -1;
        for (int r = 0; r < rows.size(); r++) {
            if (rows.get(r).type() == com.editora.diff.DiffModels.UnifiedType.REMOVE) removed = r;
            if (rows.get(r).leftLine() == 2) lineTwo = r;
        }
        int rem = removed;
        FocusProbe focus = FxTestSupport.callOnFx(() -> {
            FocusProbe asked = FocusProbe.request(unified);
            unified.moveTo(rem, 22);
            return asked;
        });
        focus.await(unified::isFocused, "the unified view has the keyboard");
        int[] caret = onFx(pane::revisionCaret);
        assertEquals(List.of(2, 22), List.of(caret[0], caret[1]), "the removed line is the revision's line 3");
        assertTrue(onFx(() -> fx.controller.diffIntel.definition(() -> {})));
        int two = lineTwo;
        Await.until(() -> onFx(unified::getCurrentParagraph) == two, "the caret on the revision's line 2");
        Await.until(() -> count(closed(), docUri) == 1, "the revision's document closed");
    }
    /** Review 2026-11-29 (34): a hover answered after its loan had ended still showed, long after it was asked. */
    @Test
    void aHoverAnsweredAfterItsLoanEndedShowsNothing() throws Exception {
        String docUri = LspTestHooks.uri(RevisionDocument.documentFor(file, REVISION));
        CompletableFuture<Hover> late = new CompletableFuture<>();
        fake().hoverFuture = late;
        FxTestSupport.runOnFx(() -> fx.controller.diffIntel.answerWait = Duration.millis(200));
        diffOnRevisionLine("App.java", 3, 22);
        assertTrue(onFx(() -> fx.controller.diffIntel.hover()));
        Await.until(() -> count(closed(), docUri) == 1, "the loan ended with no answer");
        late.complete(new Hover(new MarkupContent("markdown", "**too late**")));
        FxTestSupport.runOnFx(() -> {});
        FxTestSupport.runOnFx(() -> {});
        LspPopups popups = onFx(() -> fx.controller.lspCoordinator.popups);
        assertNull(onFx(() -> FxTestSupport.field(popups, "hoverPopup")), "no popup for an answer that came too late");
    }

    /** Review 2026-11-29 (31): with LSP off a revision question opened a tab and said the server was not running. */
    @Test
    void withLanguageServersOffItSaysSoAndLendsNothing() throws Exception {
        diffOnRevisionLine("App.java", 3, 22);
        int before = fake().opened.size();
        FxTestSupport.runOnFx(() -> FxTestSupport.<ConfigManager>field(fx.controller, "config")
                .getSettings()
                .setLspSupport(false));
        assertTrue(onFx(() -> fx.controller.diffIntel.hover()));
        assertEquals(tr("status.diff.revisionLspOff"), status());
        assertEquals(before, fake().opened.size());
    }

    /**
     * Review 2026-11-29 (30): only a Git version of the file is lent as a revision of it; compared with another file
     * or the clipboard, the other side resolved its imports against the wrong folder.
     */
    @Test
    void onlyAVersionOfTheFileIsAskedAboutAsARevision() throws Exception {
        DiffViewerPane pane = diffOnRevisionLine("App.java", 3, 22);
        assertNotNull(onFx(pane::revisionText), "a Git diff's other side is a version of the file");
        FxTestSupport.runOnFx(() -> pane.setRevisionOfFile(false));
        assertNull(onFx(pane::revisionText));
        assertNull(onFx(() -> fx.controller.diffIntel.revisionAt()), "nothing to lend");
    }
}
