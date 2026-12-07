package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import com.editora.editor.EditorBuffer;
import com.editora.editor.TabContent;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An agent's changes against a real window: an MCP edit is kept in a turn, Agent: Review Changes opens the turn as a
 * review tab, and Revert Turn puts the files back as one undoable edit each, after asking.
 */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AgentChangesFxTest {

    private static final String TEXT = "int a = 1;\nint b = 2;\n";

    @TempDir
    static Path work;

    private FxWindowFixture fx;

    @BeforeAll
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        fx = FxWindowFixture.create();
    }

    @AfterAll
    void tearDown() throws Exception {
        if (fx != null) {
            fx.dispose();
        }
    }

    @AfterEach
    void dialogsAgain() {
        Confirm.answerWith(null);
    }

    private EditorBuffer open(String name) throws Exception {
        Path file = work.toRealPath().resolve(name);
        Files.writeString(file, TEXT);
        FxTestSupport.runOnFx(() -> fx.controller.openAndNavigate(file, 0));
        Await.until(
                () -> {
                    EditorBuffer b = active();
                    return b != null && file.equals(b.getPath()) && !b.isLoading() && TEXT.equals(text(b));
                },
                "the file opened");
        return active();
    }

    /** The newest turn that changed {@code file} (the tests share one window, so not always the newest turn). */
    private AgentChangeSets.Turn turnWith(Path file) {
        return fx.controller.agentChanges.turns().stream()
                .filter(t -> t.before().containsKey(file))
                .findFirst()
                .orElseThrow();
    }

    private EditorBuffer active() {
        try {
            return FxTestSupport.callOnFx(
                    () -> (EditorBuffer) FxTestSupport.call(fx.controller, "activeBuffer", new Class<?>[] {}));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String text(EditorBuffer b) {
        try {
            return FxTestSupport.callOnFx(b::getContent);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private PatchReviewPane awaitReviewTab(String titlePart) throws Exception {
        Await.until(
                () -> {
                    try {
                        return FxTestSupport.callOnFx(
                                () -> fx.controller.editorArea.selectedTab().getUserData() instanceof PatchReviewPane r
                                        && r.title().contains(titlePart));
                    } catch (Exception e) {
                        return false;
                    }
                },
                "the review tab opened");
        return FxTestSupport.callOnFx(
                () -> (PatchReviewPane) fx.controller.editorArea.selectedTab().getUserData());
    }

    @Test
    void sinceLastReviewShowsOnlyWhatChangedAfterYouLooked() throws Exception {
        EditorBuffer b = open("Since.java");
        EditorBuffer other = open("Untouched.java");
        String path = b.getPath().toString();
        assertNull(fx.controller.editBuffer(path, "int a = 1;", "int a = 10;", false));
        assertNull(fx.controller.editBuffer(other.getPath().toString(), "int a = 1;", "int a = 7;", false));
        FxTestSupport.runOnFx(() -> fx.controller.diffCoordinator.openAgentChanges(turnWith(b.getPath())));
        awaitReviewTab("changes");

        assertNull(fx.controller.editBuffer(path, "int b = 2;", "int b = 20;", false)); // after you looked
        FxTestSupport.runOnFx(() -> fx.controller.registry.run("agent.reviewSinceLastReview"));
        PatchReviewPane since = awaitReviewTab("since your last review");
        List<String> files =
                since.entries().stream().map(PatchReviewPane.Entry::label).toList();
        assertTrue(files.contains(path), files.toString());
        assertTrue(!files.contains(other.getPath().toString()), "nothing new in it since you looked: " + files);
        DiffViewerPane pane = since.entries().stream()
                .filter(e -> e.label().equals(path))
                .findFirst()
                .orElseThrow()
                .pane();
        assertEquals("int a = 10;\nint b = 2;\n", FxTestSupport.callOnFx(pane::shownLeftText), "as you saw it");
        assertEquals("int a = 10;\nint b = 20;\n", FxTestSupport.callOnFx(pane::shownRightText));
    }

    @Test
    void anMcpEditIsReviewedAndRevertedAsATurn() throws Exception {
        EditorBuffer b = open("Turn.java");
        assertNull(fx.controller.editBuffer(b.getPath().toString(), "int b = 2;", "int b = 20;", false));
        assertNull(fx.controller.editBuffer(b.getPath().toString(), "int a = 1;", "int a = 10;", false));
        AgentChangeSets.Turn turn = turnWith(b.getPath());
        assertTrue(turn.fileCount() >= 1, "this file, and another test's within the same quiet time");
        assertEquals(TEXT, turn.before().get(b.getPath()), "before the turn's first edit");

        FxTestSupport.runOnFx(() -> fx.controller.diffCoordinator.openAgentChanges(turn));
        Await.until(
                () -> {
                    try {
                        return FxTestSupport.callOnFx(
                                () -> fx.controller.editorArea.selectedTab().getUserData() instanceof PatchReviewPane);
                    } catch (Exception e) {
                        return false;
                    }
                },
                "the review tab opened");
        PatchReviewPane review = FxTestSupport.callOnFx(
                () -> (PatchReviewPane) fx.controller.editorArea.selectedTab().getUserData());
        assertEquals(turn.fileCount(), review.panes().size());

        List<Confirm.Question> asked = new ArrayList<>();
        Confirm.answerWith(q -> {
            asked.add(q);
            return true;
        });
        FxTestSupport.runOnFx(() -> fx.controller.diffCoordinator.revertTurn(turnWith(b.getPath())));
        assertEquals(1, asked.size(), "asked first");
        assertEquals(TEXT, text(b), "as before the turn");
        FxTestSupport.runOnFx(() -> b.getArea().undo());
        assertEquals("int a = 10;\nint b = 20;\n", text(b), "one undo takes the revert back");
    }

    @Test
    void anAcceptedProposalIsPartOfTheTurn() throws Exception {
        EditorBuffer b = open("Proposed.java");
        String path = b.getPath().toString();
        var answer = CompletableFuture.supplyAsync(
                () -> fx.controller.proposeEdit(path, "int a = 1;", "int a = 5;", false, false, null, "Claude Code"));
        Await.until(
                () -> {
                    try {
                        return FxTestSupport.callOnFx(
                                () -> fx.controller.editorArea.selectedTab().getUserData() instanceof ProposalPane);
                    } catch (Exception e) {
                        return false;
                    }
                },
                "the proposal opened");
        FxTestSupport.runOnFx(
                () -> ((ProposalPane) fx.controller.editorArea.selectedTab().getUserData()).accept());
        assertEquals("accepted", answer.get(10, TimeUnit.SECONDS).outcome());
        assertEquals(TEXT, turnWith(b.getPath()).before().get(b.getPath()), "before the accepted edit");
    }

    @Test
    void eachTurnLeavesALabelledRevisionAndSeveralTurnsAskWhichOne() throws Exception {
        EditorBuffer b = open("Labelled.java");
        String path = b.getPath().toString();
        assertNull(fx.controller.editBuffer(path, "int b = 2;", "int b = 7;", false));
        AgentChangeSets.Turn turn = turnWith(b.getPath());
        String label = "Before " + AgentChangeSets.name(turn);
        Await.until(
                () -> fx.controller.localHistory(path).stream().anyMatch(h -> label.equals(h.label())),
                "File History has the turn's restore point");
        int at = fx.controller.localHistory(path).stream()
                .filter(h -> label.equals(h.label()))
                .findFirst()
                .orElseThrow()
                .index();
        assertEquals(TEXT, fx.controller.localHistoryText(path, at), "the file before the turn");

        FxTestSupport.runOnFx(() -> fx.controller.agentChanges.beginTurn("Claude Code"));
        FxTestSupport.runOnFx(() -> fx.controller.agentChanges.beforeAgentWrite(b.getPath(), TEXT, false));
        FxTestSupport.runOnFx(() -> fx.controller.agentChanges.endTurn());
        assertTrue(fx.controller.agentChanges.turns().size() >= 2);
        FxTestSupport.runOnFx(() -> fx.controller.registry.run("agent.reviewChanges"));
        assertTrue(FxTestSupport.callOnFx(fx.controller.overlayHost::isShowing), "a picker asks which turn");
        FxTestSupport.runOnFx(fx.controller.overlayHost::hide);
    }

    @Test
    void aTerminalClaudeCodesHooksMakeATurnOfTheFilesAsTheyWere() throws Exception {
        Path file = Files.writeString(work.toRealPath().resolve("Terminal.java"), "before\n");
        Path created = work.toRealPath().resolve("Created.java");
        fx.controller.agentHookEvent("pre", "session-1", file.toString());
        fx.controller.agentHookEvent("pre", "session-1", created.toString());
        Files.writeString(file, "after\n"); // Claude Code writes it, outside Editora
        fx.controller.agentHookEvent("stop", "session-1", null);
        AgentChangeSets.Turn turn = turnWith(file);
        assertEquals("before\n", turn.before().get(file));
        assertTrue(turn.before().containsKey(created));
        assertNull(turn.before().get(created), "created by the turn");
        assertEquals(tr("agent.changes.terminalAgent"), turn.agent());
    }

    /**
     * MCP review 2026-11-29, finding 28: Revert's status counted every file of the turn it did not create, the ones it
     * could not or did not put back too (read-only, unchanged, deleted since). It counts the files put back.
     */
    @Test
    void revertSaysHowManyFilesItPutBackNotHowManyTheTurnHad() throws Exception {
        Path dir = work.toRealPath();
        Path changed = dir.resolve("Changed.java");
        Path same = dir.resolve("Same.java");
        Path readOnly = dir.resolve("ReadOnly.java");
        Path closed = dir.resolve("Closed.java");
        Path deleted = dir.resolve("Deleted.java");
        Path created = dir.resolve("Created.java");
        Map<Path, EditorBuffer> open = new HashMap<>();
        Map<Path, EditorBuffer> onDisk = new HashMap<>();
        FxTestSupport.runOnFx(() -> {
            open.put(changed, buffer(changed, "now\n"));
            open.put(same, buffer(same, "before\n"));
            EditorBuffer locked = buffer(readOnly, "now\n");
            locked.setViewMode(true);
            open.put(readOnly, locked);
            onDisk.put(closed, buffer(closed, "now\n"));
        });
        Map<Path, String> before = new LinkedHashMap<>();
        for (Path p : List.of(changed, same, readOnly, closed, deleted)) {
            before.put(p, "before\n");
        }
        before.put(created, null);
        AgentChangeSets.Turn turn = new AgentChangeSets.Turn(1, "Claude Code", 0, before);
        List<String> statuses = new CopyOnWriteArrayList<>();
        CoordinatorHostStub host = new CoordinatorHostStub() {
            @Override
            public void setStatus(String message) {
                statuses.add(message);
            }
        };
        DiffCoordinator diff = new DiffCoordinator(host, null, new RevertOps(open, onDisk));
        Confirm.answerWith(q -> true);

        FxTestSupport.runOnFx(() -> diff.revertTurn(turn));

        assertEquals("before\n", text(open.get(changed)));
        assertEquals("before\n", text(onDisk.get(closed)));
        assertEquals("now\n", text(open.get(readOnly)));
        assertEquals(List.of(tr("status.agent.revertedCreated", 2, 1)), statuses, "the changed and the closed file");
    }

    private static EditorBuffer buffer(Path file, String content) {
        EditorBuffer b = new EditorBuffer();
        b.setPath(file);
        b.setContent(content);
        b.markClean();
        return b;
    }

    /** Buffers open in the window, and files a background open finds; any other file is gone. */
    private record RevertOps(Map<Path, EditorBuffer> open, Map<Path, EditorBuffer> onDisk)
            implements DiffCoordinator.Ops {
        @Override
        public void addDiffTab(TabContent pane) {}

        @Override
        public EditorBuffer openBufferFor(Path target) {
            return open.get(target);
        }

        @Override
        public EditorBuffer openBackgroundBuffer(Path target) {
            return onDisk.get(target);
        }

        @Override
        public boolean saveBuffer(EditorBuffer buffer) {
            return false;
        }

        @Override
        public List<DiffViewerPane> openDiffPanes() {
            return List.of();
        }

        @Override
        public DiffViewerPane activeDiffPane() {
            return null;
        }

        @Override
        public Path finderStartDir() {
            return null;
        }

        @Override
        public String editorConfigCharset(Path file) {
            return null;
        }

        @Override
        public void openAt(Path file, int line) {}
    }

    @Test
    void sayingNoChangesNothing() throws Exception {
        EditorBuffer b = open("Keep.java");
        assertNull(fx.controller.editBuffer(b.getPath().toString(), "int b = 2;", "int b = 3;", false));
        Confirm.answerWith(q -> false);
        FxTestSupport.runOnFx(() -> fx.controller.diffCoordinator.revertTurn(turnWith(b.getPath())));
        assertEquals("int a = 1;\nint b = 3;\n", text(b));
    }

    @Test
    void theScopeSwitchOpensTheScopePickedInPlaceOfTheReviewItIsOn() throws Exception {
        EditorBuffer b = open("Scoped.java");
        assertNull(fx.controller.editBuffer(b.getPath().toString(), "int a = 1;", "int a = 5;", false));
        FxTestSupport.runOnFx(() -> fx.controller.registry.run("agent.reviewSinceLastReview"));
        PatchReviewPane since = awaitReviewTab("since your last review");
        ReviewScopeBar bar = FxTestSupport.callOnFx(since::scopeBar);
        assertEquals(ReviewScope.SINCE_REVIEW, FxTestSupport.callOnFx(bar::selected));
        int tabs = FxTestSupport.callOnFx(() -> fx.controller.editorArea.tabs().size());

        FxTestSupport.runOnFx(() -> bar.segment(ReviewScope.LAST_TURN).fire());
        Await.until(
                () -> {
                    try {
                        return FxTestSupport.callOnFx(
                                () -> fx.controller.editorArea.selectedTab().getUserData() instanceof PatchReviewPane r
                                        && r != since);
                    } catch (Exception e) {
                        return false;
                    }
                },
                "the last turn's review opened");
        PatchReviewPane last = FxTestSupport.callOnFx(
                () -> (PatchReviewPane) fx.controller.editorArea.selectedTab().getUserData());
        assertEquals(
                ReviewScope.LAST_TURN,
                FxTestSupport.callOnFx(() -> last.scopeBar().selected()));
        assertEquals(
                fx.controller.agentChanges.turns().get(0).before().keySet().stream()
                        .map(Path::toString)
                        .sorted()
                        .toList(),
                last.entries().stream()
                        .map(PatchReviewPane.Entry::label)
                        .sorted()
                        .toList(),
                "the newest turn's files");
        Await.until(
                () -> {
                    try {
                        return FxTestSupport.callOnFx(() ->
                                fx.controller.editorArea.tabs().stream().noneMatch(t -> t.getUserData() == since));
                    } catch (Exception e) {
                        return false;
                    }
                },
                "the review whose switch was used closed");
        assertEquals(
                tabs,
                FxTestSupport.callOnFx(() -> fx.controller.editorArea.tabs().size()),
                "one in its place");
        assertEquals(
                ReviewScope.SINCE_REVIEW,
                FxTestSupport.callOnFx(bar::selected),
                "the old switch is left as it was, not moved by the click");
    }
}
