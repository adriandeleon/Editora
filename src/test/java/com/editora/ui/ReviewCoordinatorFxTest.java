package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.TreeView;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import com.editora.config.ProjectReviewFile;
import com.editora.config.ReviewAuthor;
import com.editora.config.ReviewThread;
import com.editora.config.Settings;
import com.editora.config.SharedConfig;
import com.editora.config.TextAnchor;
import com.editora.diff.DiffEngine;
import com.editora.editor.EditorBuffer;
import com.editora.review.ReviewAnchors;
import com.editora.review.ReviewKeys;
import com.editora.review.ReviewThreads;
import com.editora.testkit.Await;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ReviewCoordinator} in a window of its own with a real overlay and a real {@code reviews.json}: a comment
 * started from the editor, its marker after its line, its card, a reply, a suggestion applied, moving between
 * threads, threads following a saved file, and the tool window's rows. The repository is the test folder, as the
 * window's Git lookup would answer.
 */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@org.junit.jupiter.api.extension.ExtendWith(OffFxInPlace.class)
class ReviewCoordinatorFxTest {

    private static final String TEXT = "class A {\n    int a = 1;\n    int b = 2;\n    int c = 3;\n}\n";

    @TempDir
    Path dir;

    private Path repo;
    private Stage stage;
    private StackPane root;
    private OverlayHost overlay;
    private SharedConfig shared;
    private ReviewCoordinator coordinator;
    private EditorBuffer active;
    private DiffViewerPane activeDiff;
    private boolean agentOn = true;
    private final List<String> sent = new ArrayList<>();
    private final List<String> copied = new ArrayList<>();
    private final List<EditorBuffer> created = new ArrayList<>();
    private final List<String> events = new ArrayList<>();
    private String promptAnswer = "";

    private final Settings settings = new Settings();

    private final CoordinatorHostStub host = new CoordinatorHostStub() {
        @Override
        public Settings settings() {
            return settings;
        }

        @Override
        public EditorBuffer activeBuffer() {
            return active;
        }

        @Override
        public void forEachBuffer(Consumer<EditorBuffer> action) {
            List.copyOf(created).forEach(action);
        }

        @Override
        public void setStatus(String message) {
            events.add("status: " + message);
        }

        @Override
        public void promptText(String title, String label, String initial, Consumer<String> onAccept) {
            events.add("prompt: " + title);
            onAccept.accept(promptAnswer);
        }

        @Override
        public OverlayHost overlayHost() {
            return overlay;
        }
    };

    private final ReviewCoordinator.Ops ops = new ReviewCoordinator.Ops() {
        @Override
        public void inRepositoryOf(Path file, Consumer<Path> withRoot) {
            withRoot.accept(repo);
        }

        @Override
        public void openAndNavigate(Path file, int line) {
            events.add("open " + file.getFileName() + ":" + line);
        }

        @Override
        public EditorBuffer bufferForPath(Path file) {
            return created.stream()
                    .filter(b -> file.equals(b.getPath()))
                    .findFirst()
                    .orElse(null);
        }

        @Override
        public void installEmacsKeys(TextInputControl control) {}

        @Override
        public DiffViewerPane activeDiffPane() {
            return activeDiff;
        }

        @Override
        public boolean agentEnabled() {
            return agentOn;
        }

        @Override
        public void sendToAgent(String prompt) {
            sent.add(prompt);
        }

        @Override
        public void copyText(String text) {
            copied.add(text);
        }
    };

    @BeforeAll
    void boot() throws Exception {
        FxTestSupport.bootToolkit();
        FxTestSupport.runOnFx(() -> {
            root = new StackPane();
            stage = new Stage();
            stage.setScene(new Scene(root, 900, 700));
            stage.show();
            overlay = new OverlayHost();
            overlay.install(root);
        });
    }

    @AfterAll
    void closeStage() throws Exception {
        FxTestSupport.runOnFx(stage::close);
    }

    @BeforeEach
    void setUp() throws Exception {
        repo = Files.createDirectories(dir.resolve("repo"));
        Files.createDirectories(repo.resolve("src"));
        shared = new SharedConfig(Files.createDirectories(dir.resolve("config")), false);
        shared.load();
        events.clear();
        settings.setReviewsInProject(false);
        agentOn = true;
        sent.clear();
        copied.clear();
        coordinator = FxTestSupport.callOnFx(() -> new ReviewCoordinator(host, shared, ops));
    }

    @AfterEach
    void tidy() throws Exception {
        FxTestSupport.runOnFx(() -> {
            if (overlay.isShowing()) {
                overlay.hide();
            }
            created.forEach(b -> {
                root.getChildren().remove(b.getArea());
                b.dispose();
            });
            created.clear();
        });
        shared.shutdown();
    }

    // --- plumbing ----------------------------------------------------------------------------------

    private void fx(Runnable r) throws Exception {
        FxTestSupport.runOnFx(r);
    }

    /** An open buffer of {@code repo/src/A.java}, shown in the stage so its lines have bounds on screen. */
    private EditorBuffer open(String text) throws Exception {
        Path file = repo.resolve("src/A.java");
        Files.writeString(file, text);
        return FxTestSupport.callOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setPath(file);
            b.setContent(text);
            created.add(b);
            coordinator.wire(b);
            root.getChildren().add(0, b.getArea());
            active = b;
            return b;
        });
    }

    private String repoKey() {
        return ReviewKeys.repoKey(repo);
    }

    private List<ReviewThread> stored() {
        return shared.reviewThreads(repoKey());
    }

    private boolean onFxShowing() {
        try {
            return FxTestSupport.callOnFx(overlay::isShowing);
        } catch (Exception e) {
            return false;
        }
    }

    private Node card() {
        assertTrue(overlay.isShowing(), "a card is showing");
        StackPane overlayRoot = FxTestSupport.field(overlay, "overlayRoot");
        return overlayRoot.getChildren().get(1);
    }

    private Button button(String label) {
        return (Button) card().lookupAll(".button").stream()
                .filter(n -> n instanceof Button b && label.equals(b.getText()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no '" + label + "' button"));
    }

    /** Types {@code text} into the shown dialog or card's text area and presses {@code label}. */
    private void answer(String text, String label) throws Exception {
        fx(() -> {
            ((TextArea) card().lookup(".text-area")).setText(text);
            button(label).fire();
        });
    }

    private String dialogText() throws Exception {
        return FxTestSupport.callOnFx(() -> ((TextArea) card().lookup(".text-area")).getText());
    }

    private List<String> labelsOn(EditorBuffer b, int line) throws Exception {
        return FxTestSupport.callOnFx(() -> b.reviewLensesOn(line).stream()
                .map(EditorBuffer.ReviewLens::label)
                .toList());
    }

    private void select(EditorBuffer b, int fromLine, int toLine) throws Exception {
        fx(() -> {
            var a = b.getArea();
            a.selectRange(
                    a.getAbsolutePosition(fromLine, 0), a.getAbsolutePosition(toLine, a.getParagraphLength(toLine)));
        });
    }

    // --- tests -------------------------------------------------------------------------------------

    @Test
    void aCommentStartedOnTheCaretsLineIsStoredAndMarkedAfterIt() throws Exception {
        EditorBuffer b = open(TEXT);
        fx(() -> b.getArea().moveTo(2, 3));
        fx(coordinator::addComment);
        assertEquals("", dialogText());
        answer("Why b?", tr("review.dialog.save"));
        List<ReviewThread> threads = stored();
        assertEquals(1, threads.size());
        ReviewThread t = threads.get(0);
        assertEquals("src/A.java", t.path());
        assertEquals(2, t.anchor().line());
        assertEquals("    int b = 2;", t.anchor().selectedText());
        assertEquals(List.of("💬 1 · Why b?"), labelsOn(b, 2));
        assertTrue(events.contains("status: " + tr("status.review.added")));
    }

    @Test
    void aSuggestionStartsWithTheSelectedLinesAndApplyingItEditsAndResolves() throws Exception {
        EditorBuffer b = open(TEXT);
        select(b, 1, 2);
        fx(coordinator::suggestChange);
        assertEquals("```suggestion\n    int a = 1;\n    int b = 2;\n```", dialogText());
        answer("Merge these.\n\n```suggestion\n    int ab = 12;\n```", tr("review.dialog.save"));
        ReviewThread t = stored().get(0);
        assertEquals("Merge these.", t.root().body());
        assertEquals("    int ab = 12;", t.root().suggestion());
        assertEquals(2, t.anchor().endLine(), "the marker goes after the last line");
        assertEquals(1, labelsOn(b, 2).size());

        fx(() -> coordinator.applySuggestion(
                b, coordinator.placeOf(b), t, t.root().suggestion()));
        assertEquals("class A {\n    int ab = 12;\n    int c = 3;\n}\n", FxTestSupport.callOnFx(b::getContent));
        assertEquals(ReviewThread.State.RESOLVED, stored().get(0).state());
        assertEquals(List.of(), labelsOn(b, 1), "a resolved thread has no marker");
        fx(() -> b.getArea().undo());
        assertEquals(TEXT, FxTestSupport.callOnFx(b::getContent), "one undo takes it back");
    }

    @Test
    void aSuggestionWhoseLinesChangedIsNotApplied() throws Exception {
        EditorBuffer b = open(TEXT);
        select(b, 2, 2);
        fx(coordinator::suggestChange);
        answer("```suggestion\n    int b = 20;\n```", tr("review.dialog.save"));
        ReviewThread t = stored().get(0);
        fx(() -> b.getArea().replaceText(b.getContent().replace("int b = 2;", "int b = 3;")));
        fx(() -> coordinator.applySuggestion(
                b, coordinator.placeOf(b), t, t.root().suggestion()));
        assertTrue(events.contains("status: " + tr("status.review.outdated")), events.toString());
        assertTrue(FxTestSupport.callOnFx(b::getContent).contains("int b = 3;"));
        assertEquals(ReviewThread.State.OPEN, stored().get(0).state());
    }

    @Test
    void theCardShowsTheThreadAndTakesAReply() throws Exception {
        EditorBuffer b = open(TEXT);
        fx(() -> b.getArea().moveTo(1, 0));
        fx(coordinator::addComment);
        answer("Rename a.", tr("review.dialog.save"));
        fx(() -> b.getArea().layout());
        fx(() -> coordinator.showThread(b, stored().get(0).id()));
        // A line not laid out yet: scrolled to, and the card opens once it is (a few pulses at most).
        Await.until(() -> onFxShowing(), "the card opened");
        assertTrue(FxTestSupport.callOnFx(overlay::isShowing), "the card opened at the line: " + events);
        assertTrue(FxTestSupport.callOnFx(() -> card().lookupAll(".label").stream()
                .anyMatch(n -> n instanceof Label l && "Rename a.".equals(l.getText()))));
        answer("Done in the next commit.", tr("review.card.reply"));
        assertEquals(2, stored().get(0).comments().size());
        assertEquals(List.of("💬 2 · Rename a."), labelsOn(b, 1));

        fx(() -> coordinator.showThread(b, stored().get(0).id()));
        Await.until(() -> onFxShowing(), "the card opened");
        fx(() -> button(tr("review.card.resolve")).fire());
        assertEquals(ReviewThread.State.RESOLVED, stored().get(0).state());
    }

    @Test
    void dismissingKeepsTheReason() throws Exception {
        EditorBuffer b = open(TEXT);
        fx(coordinator::addComment);
        answer("Nit: spacing.", tr("review.dialog.save"));
        fx(() -> b.getArea().layout());
        fx(() -> coordinator.showThread(b, stored().get(0).id()));
        Await.until(() -> onFxShowing(), "the card opened");
        promptAnswer = "house style";
        fx(() -> button(tr("review.card.dismiss")).fire());
        assertEquals(ReviewThread.State.DISMISSED, stored().get(0).state());
        assertEquals("house style", stored().get(0).stateNote());
    }

    @Test
    void nextAndPreviousMoveBetweenMarkersAndWrapAround() throws Exception {
        EditorBuffer b = open(TEXT);
        for (int line : new int[] {1, 3}) {
            fx(() -> b.getArea().moveTo(line, 0));
            fx(coordinator::addComment);
            answer("on " + line, tr("review.dialog.save"));
        }
        fx(() -> b.getArea().moveTo(0, 0));
        fx(() -> coordinator.jump(true));
        assertEquals(1, (int) FxTestSupport.callOnFx(() -> b.getArea().getCurrentParagraph()));
        fx(() -> coordinator.jump(true));
        assertEquals(3, (int) FxTestSupport.callOnFx(() -> b.getArea().getCurrentParagraph()));
        fx(() -> coordinator.jump(true));
        assertEquals(1, (int) FxTestSupport.callOnFx(() -> b.getArea().getCurrentParagraph()), "wraps to the first");
        fx(() -> coordinator.jump(false));
        assertEquals(3, (int) FxTestSupport.callOnFx(() -> b.getArea().getCurrentParagraph()), "and back");
    }

    @Test
    void aSavedFileKeepsItsThreadsOnTheirMovedLines() throws Exception {
        EditorBuffer b = open(TEXT);
        fx(() -> b.getArea().moveTo(3, 0));
        fx(coordinator::addComment);
        answer("c?", tr("review.dialog.save"));
        fx(() -> b.getArea().insertText(0, "// header\n// two\n"));
        assertEquals(List.of("💬 1 · c?"), labelsOn(b, 5), "the marker followed the edit at once");
        assertEquals(3, stored().get(0).anchor().line(), "the store waits for a save");
        fx(() -> coordinator.saved(b));
        assertEquals(5, stored().get(0).anchor().line());
    }

    @Test
    void aFileOpenedLaterShowsItsThreads() throws Exception {
        EditorBuffer first = open(TEXT);
        fx(() -> first.getArea().moveTo(2, 0));
        fx(coordinator::addComment);
        answer("Why b?", tr("review.dialog.save"));
        fx(() -> {
            root.getChildren().remove(first.getArea());
            first.dispose();
            created.remove(first);
        });
        EditorBuffer again = open("// added while it was closed\n" + TEXT);
        fx(() -> coordinator.restore(again));
        assertEquals(List.of("💬 1 · Why b?"), labelsOn(again, 3), "found again where its text is now");
        assertNull(ReviewCoordinator.placeAmong(dir.resolve("elsewhere/A.java"), List.of(repoKey())));
    }

    @Test
    void theToolWindowListsTheRepositorysThreadsAndActsOnTheSelectedOne() throws Exception {
        EditorBuffer b = open(TEXT);
        fx(() -> b.getArea().moveTo(1, 0));
        fx(coordinator::addComment);
        answer("Rename a.", tr("review.dialog.save"));
        ReviewsPanel panel = FxTestSupport.callOnFx(coordinator::panel);
        fx(panel::refresh);
        @SuppressWarnings({"unchecked", "rawtypes"})
        TreeView<Object> tree = (TreeView) panel.tree();
        assertEquals(
                1,
                (int) FxTestSupport.callOnFx(() -> tree.getRoot().getChildren().size()),
                "one file");
        fx(() -> tree.getSelectionModel()
                .select(tree.getRoot().getChildren().get(0).getChildren().get(0)));
        assertTrue(FxTestSupport.callOnFx(() -> panel.runMenuRow("review.toggleSelectedResolved")));
        assertEquals(ReviewThread.State.RESOLVED, stored().get(0).state());
        assertEquals(
                0,
                (int) FxTestSupport.callOnFx(() -> tree.getRoot().getChildren().size()),
                "resolved: hidden");
        fx(panel::toggleShowClosed);
        assertEquals(
                1,
                (int) FxTestSupport.callOnFx(() -> tree.getRoot().getChildren().size()),
                "shown on request");
        assertFalse(ReviewsPanel.matches(stored().get(0), "nothing like it"));
        assertTrue(ReviewsPanel.matches(stored().get(0), "rename"));
        assertNotNull(ReviewCoordinator.deleteQuestion());
    }

    @Test
    void aCommentInADiffGoesOnTheLocalFilesLinesAndIsMarkedInItsGutter() throws Exception {
        Path file = repo.resolve("src/A.java");
        Files.writeString(file, TEXT);
        String base = TEXT.replace("int b = 2;", "int b = 1;");
        var model = DiffEngine.compute(base, TEXT, DiffEngine.DiffOptions.DEFAULT);
        DiffViewerPane pane = FxTestSupport.callOnFx(() -> new DiffViewerPane(
                "A.java",
                "HEAD",
                "Working tree",
                "A.java",
                "A.java",
                base,
                TEXT,
                model,
                "Monospaced",
                13,
                true,
                "A.java"));
        fx(() -> {
            pane.setEditable(DiffViewerPane.EditableSide.RIGHT, text -> {}, () -> {}, () -> {});
            coordinator.prepareDiff(pane, file);
            root.getChildren().add(0, pane.node());
            root.applyCss();
            root.layout();
        });
        active = null;
        activeDiff = pane;
        CodeArea right = FxTestSupport.field(pane, "rightArea");
        fx(() -> {
            right.requestFocus();
            right.moveTo(2, 0);
        });
        assertEquals(List.of(2, 2), FxTestSupport.callOnFx(() -> {
            int[] lines = pane.localSelectionLines();
            return lines == null ? List.<Integer>of() : List.of(lines[0], lines[1]);
        }));
        fx(coordinator::addComment);
        answer("Why 2 now?", tr("review.dialog.save"));
        ReviewThread t = stored().get(0);
        assertEquals("src/A.java", t.path());
        assertEquals(2, t.anchor().line());
        DiffViewerPane.ReviewHook hook = FxTestSupport.field(pane, "reviewHook");
        assertEquals(Set.of(2), FxTestSupport.callOnFx(hook::commentedLines), "marked in the gutter");
        fx(() -> hook.open(2));
        assertTrue(events.contains("open A.java:2"), "a mark opens the thread in the editor: " + events);
        fx(() -> root.getChildren().remove(pane.node()));
    }

    @Test
    void aDiffRowRangeMapsToTheFilesLinesSkippingFillers() {
        int[] nos = {1, 2, -1, -1, 3, 4};
        assertEquals(List.of(1, 2), toList(DiffViewerPane.sourceLines(nos, 1, 4)));
        assertNull(DiffViewerPane.sourceLines(nos, 2, 3), "only filler rows");
        assertEquals(List.of(0, 0), toList(DiffViewerPane.sourceLines(nos, 0, 0)));
    }

    private static List<Integer> toList(int[] a) {
        return a == null ? null : List.of(a[0], a[1]);
    }

    @Test
    void keptInTheProjectAThreadIsWrittenToTheRepositoryAndReadBackByAnotherWindow() throws Exception {
        settings.setReviewsInProject(true);
        EditorBuffer b = open(TEXT);
        fx(() -> b.getArea().moveTo(2, 0));
        fx(coordinator::addComment);
        answer("Shared with the team.", tr("review.dialog.save"));
        coordinator.awaitWritesForTest();
        Path file = ProjectReviewFile.file(repo);
        assertTrue(Files.readString(file).contains("Shared with the team."), "in the repository");
        assertTrue(shared.allReviewThreads().isEmpty(), "and not in the config folder");

        ReviewCoordinator other = FxTestSupport.callOnFx(() -> new ReviewCoordinator(host, shared, ops));
        EditorBuffer again = open(TEXT);
        fx(() -> other.restore(again));
        assertEquals(List.of("💬 1 · Shared with the team."), labelsOn(again, 2), "a new window reads it");
    }

    /**
     * Regression (macOS CI): a thread whose lines never got a place on screen left the card closed after its few
     * pulses of waiting, so a click on the thread showed nothing. The card now opens at the editor's top.
     */
    @Test
    void aThreadWhoseLinesAreNeverLaidOutStillOpensItsCard() throws Exception {
        EditorBuffer b = open(TEXT);
        fx(coordinator::addComment);
        answer("Laid out?", tr("review.dialog.save"));
        fx(() -> coordinator.setLineAnchorForTest((area, first, last) -> null));
        fx(() -> coordinator.showThread(b, stored().get(0).id()));
        Await.until(() -> onFxShowing(), "the card opened at the editor's top");
        assertTrue(FxTestSupport.callOnFx(() -> card().lookupAll(".label").stream()
                .anyMatch(n -> n instanceof Label l && "Laid out?".equals(l.getText()))));
    }

    @Test
    void fixWithAgentSendsTheThreadAndItsLinesAsTheyAreNow() throws Exception {
        EditorBuffer b = open(TEXT);
        fx(() -> b.getArea().moveTo(2, 0));
        fx(coordinator::addComment);
        answer("Use a constant.", tr("review.dialog.save"));
        fx(() -> b.getArea().insertText(0, "// moved\n"));
        fx(() -> b.getArea().moveTo(3, 0));
        fx(() -> coordinator.fixAtCaret(false));
        assertEquals(1, sent.size(), events.toString());
        String prompt = sent.get(0);
        assertTrue(prompt.contains("src/A.java, line 4"), prompt);
        assertTrue(prompt.contains("    int b = 2;"), "the line as it is now: " + prompt);
        assertTrue(prompt.contains("Use a constant."));
        assertTrue(prompt.contains(stored().get(0).id()), "so an agent with MCP can resolve it");
        assertTrue(events.contains("status: " + tr("status.review.sentToAgent")));

        fx(() -> coordinator.fixAtCaret(true));
        assertEquals(prompt, copied.get(0), "the same prompt, for Claude Code in a terminal");
        agentOn = false;
        fx(() -> coordinator.fixAtCaret(false));
        assertEquals(1, sent.size(), "the agent is off: nothing sent");
        assertTrue(events.contains("status: " + tr("status.review.agentOff")));
    }

    /**
     * Send Review Comments to Agent (docs/harness-ui-comparison-2026-12-06.md, item 1): every open thread whose last
     * word is yours goes in one message, file by file and line by line, once; the panel's button counts them.
     */
    @Test
    void sendingWaitingCommentsSendsEveryOpenOneOnceInOneMessage() throws Exception {
        EditorBuffer b = open(TEXT);
        fx(() -> b.getArea().moveTo(3, 0));
        fx(coordinator::addComment);
        answer("Name c better.", tr("review.dialog.save"));
        fx(() -> b.getArea().moveTo(1, 0));
        fx(coordinator::addComment);
        answer("Why a?", tr("review.dialog.save"));
        assertEquals(
                tr("review.panel.sendWaitingCount", 2),
                FxTestSupport.callOnFx(
                        () -> coordinator.panel().sendWaitingButton().getText()));

        fx(() -> coordinator.panel().sendWaitingButton().fire());
        assertEquals(1, sent.size(), events.toString());
        String prompt = sent.get(0);
        assertTrue(prompt.startsWith("Address these 2 code review comments"), prompt);
        assertTrue(prompt.indexOf("Why a?") < prompt.indexOf("Name c better."), "by line: " + prompt);
        assertTrue(prompt.contains("## Comment 2 of 2"), prompt);
        assertTrue(events.contains("status: " + tr("status.review.sentAllToAgent", 2)), events.toString());
        assertTrue(FxTestSupport.callOnFx(
                () -> coordinator.panel().sendWaitingButton().isDisabled()));

        fx(coordinator::sendWaitingToAgent);
        assertEquals(1, sent.size(), "each is sent once");
        assertTrue(events.contains("status: " + tr("status.review.noneWaiting")));

        agentOn = false;
        fx(() -> b.getArea().moveTo(2, 0));
        fx(coordinator::addComment);
        answer("And b?", tr("review.dialog.save"));
        fx(coordinator::sendWaitingToAgent);
        assertEquals(1, sent.size(), "the agent is off: nothing sent");
        assertTrue(events.contains("status: " + tr("status.review.agentOff")));
    }

    @Test
    void theFindingsListPutsTheMostSevereFirstAndADismissedOneIsNotRaisedAgain() throws Exception {
        EditorBuffer b = open(TEXT);
        fx(() -> b.getArea().moveTo(0, 0));
        fx(coordinator::addComment);
        answer("A person's comment.", tr("review.dialog.save"));
        ReviewCoordinator.Place place = coordinator.placeOf(b);
        TextAnchor nitLines = ReviewAnchors.capture(TEXT, 1, 1);
        TextAnchor blockerLines = ReviewAnchors.capture(TEXT, 3, 3);
        fx(() -> coordinator.agentStart(
                place, nitLines, "Spacing.", null, ReviewThread.Severity.NIT, "style", "Claude Code"));
        fx(() -> coordinator.agentStart(
                place, blockerLines, "Crashes.", null, ReviewThread.Severity.BLOCKER, "correctness", "Claude Code"));
        ReviewsPanel panel = FxTestSupport.callOnFx(coordinator::panel);
        fx(panel::toggleFindings);
        @SuppressWarnings({"unchecked", "rawtypes"})
        TreeView<Object> tree = (TreeView) panel.tree();
        assertEquals(
                2,
                (int) FxTestSupport.callOnFx(() -> tree.getRoot().getChildren().size()),
                "findings only");
        fx(() -> tree.getSelectionModel().select(tree.getRoot().getChildren().get(0)));
        assertTrue(FxTestSupport.callOnFx(() -> panel.runMenuRow("review.copySelectedFixPrompt")));
        assertTrue(copied.get(0).contains("Crashes."), "the blocker comes first: " + copied);
        assertTrue(copied.get(0).contains("Severity: blocker (correctness)"));

        fx(() -> tree.getSelectionModel().select(tree.getRoot().getChildren().get(1)));
        promptAnswer = "our style allows it";
        assertTrue(FxTestSupport.callOnFx(() -> panel.runMenuRow("review.dismissSelected")));
        assertEquals(
                "The user dismissed a finding on these lines (our style allows it); do not raise it again.",
                FxTestSupport.callOnFx(() -> coordinator.dismissedOn(place, nitLines)));
        assertNull(FxTestSupport.callOnFx(() -> coordinator.dismissedOn(place, blockerLines)), "not dismissed");
        assertTrue(ReviewsPanel.findingOrder()
                        .compare(
                                stored().stream()
                                        .filter(t -> t.severity() == ReviewThread.Severity.BLOCKER)
                                        .findFirst()
                                        .orElseThrow(),
                                stored().stream()
                                        .filter(t -> t.severity() == ReviewThread.Severity.NIT)
                                        .findFirst()
                                        .orElseThrow())
                < 0);
    }

    @Test
    void theCardsFixButtonSendsItsThread() throws Exception {
        EditorBuffer b = open(TEXT);
        fx(coordinator::addComment);
        answer("Fix me.", tr("review.dialog.save"));
        fx(() -> coordinator.showThread(b, stored().get(0).id()));
        Await.until(() -> onFxShowing(), "the card opened");
        fx(() -> button(tr("review.card.fix")).fire());
        assertEquals(1, sent.size());
        assertTrue(sent.get(0).contains("Fix me."));
    }

    @Test
    void addReviewCommentInAPullRequestsDiffDraftsALineComment() throws Exception {
        String base = "a\nb\n";
        String head = "a\nB\n";
        var model = DiffEngine.compute(base, head, DiffEngine.DiffOptions.DEFAULT);
        DiffViewerPane pane = FxTestSupport.callOnFx(() ->
                new DiffViewerPane("A", "Base", "Head", "A", "A", base, head, model, "Monospaced", 13, true, "A"));
        List<String> asked = new ArrayList<>();
        fx(() -> {
            pane.setLineHook(new DiffViewerPane.LineHook() {
                @Override
                public Set<Integer> marked(boolean left) {
                    return Set.of();
                }

                @Override
                public void open(boolean left, int line) {}

                @Override
                public void comment(boolean left, int first, int last) {
                    asked.add((left ? "base " : "head ") + first + "-" + last);
                }
            });
            root.getChildren().add(0, pane.node());
            root.applyCss();
            root.layout();
        });
        active = null;
        activeDiff = pane;
        CodeArea right = FxTestSupport.field(pane, "rightArea");
        fx(() -> {
            right.requestFocus();
            right.moveTo(1, 0);
        });
        fx(coordinator::addComment);
        assertEquals(List.of("head 2-2"), asked, "the pull request's own draft, on the head side");
        fx(() -> root.getChildren().remove(pane.node()));
    }
    // --- review 2026-11-29 -------------------------------------------------------------------------

    /** A thread from someone else, as a teammate's pull of the project file brings it. */
    private static List<ReviewThread> withTheirs(List<ReviewThread> threads, String body) {
        return ReviewThreads.now()
                .start(
                        threads,
                        ReviewThreads.Start.onFile("src/B.java", ReviewAnchors.capture("x\n", 0, 0)),
                        ReviewAuthor.user(),
                        body,
                        null);
    }

    private void comment(ReviewCoordinator in, EditorBuffer b, int line, String body) throws Exception {
        active = b;
        fx(() -> b.getArea().moveTo(line, 0));
        fx(in::addComment);
        answer(body, tr("review.dialog.save"));
        in.awaitWritesForTest();
        fx(() -> {}); // what the writer hands back to the FX thread
    }

    /** Review 2026-11-29: each window kept its own copy of a project file's threads, and its next write won. */
    @Test
    void twoWindowsKeepingThreadsInTheProjectKeepEachOthersThreads() throws Exception {
        settings.setReviewsInProject(true);
        EditorBuffer b = open(TEXT);
        comment(coordinator, b, 1, "From window one.");
        ReviewCoordinator other = FxTestSupport.callOnFx(() -> new ReviewCoordinator(host, shared, ops));
        EditorBuffer second = open(TEXT);
        comment(other, second, 2, "From window two.");
        comment(coordinator, b, 3, "Window one again.");
        String json = Files.readString(ProjectReviewFile.file(repo));
        assertTrue(
                json.contains("From window one.")
                        && json.contains("From window two.")
                        && json.contains("Window one again."),
                json);
        assertEquals(List.of("💬 1 · From window two."), labelsOn(b, 2), "window one was told and shows it");
    }

    /**
     * Review 2026-11-29: a project file changed on disk since it was read (a pull, a branch switch) was written over
     * with the threads in memory, so the teammate's threads were gone.
     */
    @Test
    void aProjectFileChangedOnDiskIsMergedWithNotWrittenOver() throws Exception {
        settings.setReviewsInProject(true);
        EditorBuffer b = open(TEXT);
        comment(coordinator, b, 1, "Mine.");
        ProjectReviewFile.write(repo, withTheirs(ProjectReviewFile.read(repo), "Theirs, pulled."));
        comment(coordinator, b, 2, "Mine again.");
        String json = Files.readString(ProjectReviewFile.file(repo));
        assertTrue(json.contains("Mine.") && json.contains("Theirs, pulled.") && json.contains("Mine again."), json);
        assertEquals(
                3,
                FxTestSupport.callOnFx(() -> coordinator.threadsOf(repoKey())).size(),
                "merged into memory");
    }

    /**
     * Review 2026-11-29: a project file that could not be read (a merge left conflict markers in it) read as no
     * threads, and the next comment wrote that over it: every thread in the file was gone.
     */
    @Test
    void anUnreadableProjectFileIsNeverWrittenOverAndGetsTheCommentsOnceItIsFixed() throws Exception {
        settings.setReviewsInProject(true);
        Path file = ProjectReviewFile.file(repo);
        Files.createDirectories(file.getParent());
        String conflict = "<<<<<<< HEAD\n{\"byRepo\":{}}\n=======\n{}\n>>>>>>> theirs\n";
        Files.writeString(file, conflict);
        EditorBuffer b = open(TEXT);
        comment(coordinator, b, 1, "Kept in memory.");
        assertEquals(conflict, Files.readString(file), "the file as it was");
        assertTrue(
                events.stream().anyMatch(e -> e.startsWith("status: ") && e.contains(file.toString())),
                "said why it is not saved: " + events);

        ProjectReviewFile.write(repo, withTheirs(List.of(), "Resolved by hand."));
        fx(() -> coordinator.restore(b)); // the file is read again when one of its files opens
        coordinator.awaitWritesForTest();
        fx(() -> {});
        String json = Files.readString(file);
        assertTrue(json.contains("Resolved by hand.") && json.contains("Kept in memory."), json);
    }

    /**
     * Review 2026-11-29: Save As left the buffer on its old file's threads, so the copy showed them and its next save
     * moved them to where the copy's text has them.
     */
    @Test
    void saveAsLeavesTheOriginalsThreadsWithTheOriginal() throws Exception {
        EditorBuffer b = open(TEXT);
        comment(coordinator, b, 2, "On A.");
        Path copy = repo.resolve("src/Copy.java");
        Files.writeString(copy, TEXT);
        fx(() -> {
            b.setPath(copy);
            coordinator.bufferPathChanged(b);
        });
        assertEquals(List.of(), labelsOn(b, 2), "the copy has no threads of its own");
        fx(() -> b.getArea().insertText(0, "// the copy\n"));
        fx(() -> coordinator.saved(b));
        assertEquals("src/A.java", stored().get(0).path());
        assertEquals(2, stored().get(0).anchor().line(), "the original's thread did not move with the copy's text");
    }

    /** Review 2026-11-29: a file renamed in the Project tree kept its threads under the old path, out of sight. */
    @Test
    void aRenamedFilesThreadsFollowIt() throws Exception {
        EditorBuffer b = open(TEXT);
        comment(coordinator, b, 2, "Follows the file.");
        Path old = repo.resolve("src/A.java");
        Path renamed = repo.resolve("src/Renamed.java");
        Files.move(old, renamed);
        fx(() -> {
            b.setPath(renamed);
            coordinator.pathRenamed(old, renamed);
        });
        fx(() -> {});
        assertEquals("src/Renamed.java", stored().get(0).path());
        assertEquals(List.of("💬 1 · Follows the file."), labelsOn(b, 2), "the renamed file shows it");
    }

    /**
     * Review 2026-11-29: while narrowed, the area's paragraphs are the region's lines but the text a thread is
     * anchored in is the whole file's, so a comment went on the file's first lines and a suggestion replaced them.
     */
    @Test
    void whileNarrowedACommentIsOnTheCaretsLineAndASuggestionEditsIt() throws Exception {
        EditorBuffer b = open(TEXT);
        fx(() -> {
            var a = b.getArea();
            assertTrue(b.narrowTo(a.getAbsolutePosition(2, 0), a.getAbsolutePosition(3, a.getParagraphLength(3))));
        });
        fx(() -> b.getArea().moveTo(0, 0)); // the region's first line: the file's line 2
        fx(coordinator::suggestChange);
        assertEquals("```suggestion\n    int b = 2;\n```", dialogText(), "the caret's line, not the file's first");
        answer("```suggestion\n    int b = 20;\n```", tr("review.dialog.save"));
        ReviewThread t = stored().get(0);
        assertEquals(2, t.anchor().line());
        assertEquals(1, labelsOn(b, 0).size(), "its marker on the region's line");
        fx(() -> coordinator.applySuggestion(
                b, coordinator.placeOf(b), t, t.root().suggestion()));
        fx(b::widen);
        assertEquals(TEXT.replace("int b = 2;", "int b = 20;"), FxTestSupport.callOnFx(b::getContent));
    }
    /** Review 2026-11-29 (40): the project file came out owner-only (0600), the atomic writer's temp file's mode. */
    @Test
    void theProjectFileKeepsTheUsualPermissions() throws Exception {
        org.junit.jupiter.api.Assumptions.assumeTrue(
                repo.getFileSystem().supportedFileAttributeViews().contains("posix"));
        settings.setReviewsInProject(true);
        EditorBuffer b = open(TEXT);
        comment(coordinator, b, 1, "Shared.");
        Path file = ProjectReviewFile.file(repo);
        assertEquals(
                "rw-r--r--",
                java.nio.file.attribute.PosixFilePermissions.toString(Files.getPosixFilePermissions(file)));
        Files.setPosixFilePermissions(file, java.nio.file.attribute.PosixFilePermissions.fromString("rw-rw-r--"));
        comment(coordinator, b, 2, "Again.");
        assertEquals(
                "rw-rw-r--",
                java.nio.file.attribute.PosixFilePermissions.toString(Files.getPosixFilePermissions(file)),
                "a mode set by hand stays");
    }
}
