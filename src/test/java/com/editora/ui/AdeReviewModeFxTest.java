package com.editora.ui;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;

import com.editora.agent.FakeAcpAgent;
import com.editora.command.CommandRegistry;
import com.editora.config.ReviewAuthor;
import com.editora.config.ReviewThread;
import com.editora.git.GitChanges;
import com.editora.git.GitService;
import com.editora.review.ReviewAnchors;
import com.editora.review.ReviewThreads;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Review mode (P8 of docs/ade-redesign-proposals-2026-12-12.md; docs/ade-side-panes.md, "Review mode") over a host of
 * the test's own: the file list picks the file shown, Keep and Undo per hunk act as in the Diff pane, a line comment
 * is added and "Send N comments to the agent" sends it, Mark all reviewed marks every file, the commit message is
 * drafted and stays as you edit it, Commit, Push and Open PR run the window's flows and gray with their reasons, and
 * Esc goes back (but first closes a comment being written). The window's half is {@link AdeReviewModeWindowFxTest}.
 */
@Tag("fx")
class AdeReviewModeFxTest {

    private static final String BEFORE = "one\ntwo\nthree\nfour\nfive\nsix\nseven\neight\n";
    private static final String NOW = "one\nTWO\nthree\nfour\nfive\nsix\nseven\neight\nnine\n";

    @TempDir
    Path dir;

    private AgentCoordinator coordinator;
    private AgentSession session;
    private DiffHost host;
    private ModeHost modeHost;
    private Path file;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @BeforeEach
    void chatThatChangedAFile() throws Exception {
        Host stub = new Host();
        stub.settings.setAgentCommand(FakeAcpAgent.commandLine("ok"));
        coordinator = new AgentCoordinator(stub, new AgentPermissionFxTest.Ops());
        session = FxTestSupport.callOnFx(coordinator::startSession);
        file = Files.writeString(dir.resolve("a.txt"), BEFORE);
        FxTestSupport.runOnFx(session::beginTurn);
        session.readTextFile(file.toString(), null, null);
        session.writeTextFile(file.toString(), NOW);
        assertNotNull(FxTestSupport.callOnFx(session::endTurn));
        host = new DiffHost();
        modeHost = new ModeHost();
    }

    @AfterEach
    void end() throws Exception {
        FxTestSupport.runOnFx(coordinator::shutdown);
    }

    /** Review mode on screen, following the chat with {@code record}. FX thread. */
    private AdeReviewMode shown(@Nullable SessionRecord record) {
        host.record = record;
        AdeReviewMode mode = new AdeReviewMode(modeHost, host);
        Scene scene = new Scene(mode.view(), 1280, 760);
        for (String sheet : AdeChrome.sheets()) {
            scene.getStylesheets().add(sheet);
        }
        mode.followChat(new AdePane.Context(session.transcript(), dir, session, record));
        return mode;
    }

    private static void layout(AdeReviewMode mode) {
        mode.view().applyCss();
        mode.view().layout();
    }

    private static int hunks(AdeReviewMode mode) {
        return (int) mode.diff().rows().stream()
                .filter(r -> r instanceof AdeDiffPane.HunkRow)
                .count();
    }

    private static void press(Node target, KeyCode code, boolean shortcut) {
        target.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, shortcut, false, shortcut));
    }

    /** A second turn that writes {@code b.txt}. */
    private Path secondTurn() throws Exception {
        Path b = Files.writeString(dir.resolve("b.txt"), "b\n");
        FxTestSupport.runOnFx(session::beginTurn);
        session.readTextFile(b.toString(), null, null);
        session.writeTextFile(b.toString(), "B\n");
        assertNotNull(FxTestSupport.callOnFx(session::endTurn));
        return b;
    }

    @Test
    void escGoesBackToTheTranscript() throws Exception {
        AdeReviewMode mode = FxTestSupport.callOnFx(() -> shown(null));
        FxTestSupport.runOnFx(() -> {
            press(mode.view(), KeyCode.ESCAPE, false);
            assertEquals(1, modeHost.closed, "Esc closes review mode");
        });
    }

    @Test
    void theFileListShowsEachFileAndSelectingOneShowsItInTheDiff() throws Exception {
        Path b = secondTurn();
        AdeReviewMode mode = FxTestSupport.callOnFx(() -> shown(null));
        FxTestSupport.awaitFxCondition(() -> mode.files().getItems().size() == 2, "both files listed");
        FxTestSupport.runOnFx(() -> {
            assertEquals(tr("ade.review.filesCount", 2, 0), filesCount(mode));
            assertEquals(
                    "changed", AdeReviewMode.stateOf(mode.files().getItems().get(0)));
            assertEquals("●", AdeReviewMode.glyph("changed"));
            mode.files().getSelectionModel().select(1);
            Object picked = mode.diff().list().getSelectionModel().getSelectedItem();
            assertTrue(
                    picked instanceof AdeDiffPane.FileRow f && f.file().equals(b),
                    "the diff shows b.txt's row: " + picked);
            mode.filter().setText("a.t");
            assertEquals(1, mode.files().getItems().size(), "the filter keeps a.txt alone");
            assertEquals(file, mode.files().getItems().get(0).file());
            press(mode.filter(), KeyCode.ESCAPE, false);
            assertEquals("", mode.filter().getText(), "Esc empties the filter first");
            assertEquals(0, modeHost.closed, "and does not leave review mode");
            assertEquals(2, mode.files().getItems().size());
        });
    }

    /**
     * A long path ellipsizes from its start and its +/− counts stay in the column: the cell sized to its text, the list
     * scrolled sideways and the counts were off its right edge (seen in the P8 screenshot run).
     */
    @Test
    void aLongPathKeepsItsCountsInTheColumn() throws Exception {
        Path deep =
                Files.createDirectories(dir.resolve("samples/debug/java/src/main/java/com/example/shelf/inventory"));
        Path b = Files.writeString(deep.resolve("ShelfInventory.java"), "b\n");
        FxTestSupport.runOnFx(session::beginTurn);
        session.readTextFile(b.toString(), null, null);
        session.writeTextFile(b.toString(), "B\n");
        assertNotNull(FxTestSupport.callOnFx(session::endTurn));
        AdeReviewMode mode = FxTestSupport.callOnFx(() -> shown(null));
        FxTestSupport.awaitFxCondition(() -> mode.files().getItems().size() == 2, "both files listed");
        FxTestSupport.runOnFx(() -> {
            layout(mode);
            double right =
                    mode.files().localToScene(mode.files().getBoundsInLocal()).getMaxX();
            List<Node> counts = new java.util.ArrayList<>(mode.files().lookupAll(".agent-diff-added"));
            assertFalse(counts.isEmpty(), "the counts are drawn");
            for (Node count : counts) {
                double end = count.localToScene(count.getBoundsInLocal()).getMaxX();
                assertTrue(end <= right, "a file's counts inside the column: " + end + " > " + right);
            }
        });
    }

    /**
     * The file list kept following the diff only until a garbage collection: it listened to an unmodifiable view of the
     * rows made per call, which listens to the rows weakly, so the view and the listener went at the next collection
     * and the files column froze (a CI-only flake of the test above).
     */
    @Test
    void theFileListKeepsFollowingTheDiffAfterACollection() throws Exception {
        AdeReviewMode mode = FxTestSupport.callOnFx(() -> shown(null));
        FxTestSupport.awaitFxCondition(() -> mode.files().getItems().size() == 1, "a.txt listed");
        java.lang.ref.WeakReference<Object> sentinel = new java.lang.ref.WeakReference<>(new Object());
        com.editora.testkit.Await.until(
                () -> {
                    System.gc();
                    return sentinel.get() == null;
                },
                "a collection ran");
        secondTurn(); // the turn's end reads again
        FxTestSupport.awaitFxCondition(() -> mode.files().getItems().size() == 2, "b.txt joins the file list");
    }

    private static String filesCount(AdeReviewMode mode) {
        return mode.view().lookupAll(".ade-review-count").stream()
                .map(n -> ((javafx.scene.control.Label) n).getText())
                .findFirst()
                .orElse("");
    }

    @Test
    void keepAndUndoActOnOneHunkAsInTheDiffPane() throws Exception {
        AdeReviewMode mode = FxTestSupport.callOnFx(() -> shown(null));
        FxTestSupport.awaitFxCondition(() -> hunks(mode) == 2, "the hunks listed");
        CommandRegistry registry = new CommandRegistry();
        FxTestSupport.runOnFx(() -> {
            AdeDiffPane.register(registry, mode::diff);
            mode.diff().list().getSelectionModel().select(1);
            registry.run(AdeDiffPane.KEEP_HUNK);
        });
        FxTestSupport.awaitFxCondition(() -> hunks(mode) == 1, "the kept hunk leaves the list");
        assertEquals(NOW, Files.readString(file), "Keep changes no file");
        FxTestSupport.runOnFx(() -> {
            mode.diff().list().getSelectionModel().select(1);
            registry.run(AdeDiffPane.UNDO_HUNK);
        });
        FxTestSupport.awaitFxCondition(() -> host.action != null, "the undo to finish");
        assertEquals(BEFORE.replace("two", "TWO"), Files.readString(file), "only that hunk's lines went back");
        FxTestSupport.awaitFxCondition(() -> hunks(mode) == 0, "the undone hunk leaves the list");
    }

    @Test
    void aLineCommentIsAddedShownUnderItsLineAndSendNCommentsSendsIt() throws Exception {
        host.root = dir;
        AdeReviewMode mode = FxTestSupport.callOnFx(() -> shown(null));
        FxTestSupport.awaitFxCondition(() -> hunks(mode) == 2, "the hunks listed");
        FxTestSupport.runOnFx(() -> {
            assertTrue(mode.sendButton().isDisabled(), "nothing to send yet");
            assertEquals(tr("ade.review.sendNone"), mode.sendButton().getText());
            mode.diff().list().getSelectionModel().select(1);
            press(mode.diff().list(), KeyCode.C, false); // C: the hunk's first changed line
            TextArea field = mode.diff().commentField();
            assertNotNull(field, "the comment field opens");
            assertEquals(2, mode.diff().commentLine(), "on the hunk's first changed line");
            field.setText("Say why it shouts");
            press(field, KeyCode.ENTER, true); // Ctrl+Enter (⌘↩) comments
        });
        FxTestSupport.awaitFxCondition(() -> mode.diff().waiting().get() == 1, "one comment waits");
        FxTestSupport.runOnFx(() -> {
            assertNull(mode.diff().commentField(), "the field closes once stored");
            assertEquals(List.of("a.txt:2:Say why it shouts"), host.added);
            assertEquals(tr("ade.review.comment.added", "a.txt", 2), host.said);
            assertFalse(mode.sendButton().isDisabled());
            assertEquals(tr("ade.review.send", 1), mode.sendButton().getText());
            layout(mode);
            assertTrue(
                    mode.view().lookupAll(".ade-review-comment").stream().anyMatch(Node::isVisible),
                    "the comment shows under its line");

            // A double-click on a line comments on that line; Esc in the field closes it, not review mode.
            Node line = mode.view().lookupAll(".ade-diff-wide-line").iterator().next();
            line.fireEvent(new MouseEvent(
                    MouseEvent.MOUSE_CLICKED,
                    0,
                    0,
                    0,
                    0,
                    MouseButton.PRIMARY,
                    2,
                    false,
                    false,
                    false,
                    false,
                    true,
                    false,
                    false,
                    true,
                    false,
                    true,
                    null));
            TextArea field = mode.diff().commentField();
            assertNotNull(field, "a double-click opens the field on the line");
            press(field, KeyCode.ESCAPE, false);
            assertNull(mode.diff().commentField(), "Esc closes the field");
            assertEquals(0, modeHost.closed, "and stays in review mode");

            mode.sendButton().fire();
        });
        FxTestSupport.awaitFxCondition(() -> host.prompts.size() == 1, "sent to the agent");
        assertTrue(host.prompts.get(0).contains("Say why it shouts"), host.prompts.get(0));
        FxTestSupport.awaitFxCondition(() -> mode.diff().waiting().get() == 0, "marked sent");
        FxTestSupport.runOnFx(() -> {
            assertTrue(mode.sendButton().isDisabled());
            assertTrue(host.threads.stream().allMatch(ReviewThread::open), "sent, not resolved");
        });
    }

    @Test
    void markAllReviewedMarksEveryFileInTheRecord() throws Exception {
        secondTurn();
        SessionRecord record = SessionRecord.create("claude", dir.toString(), "x", 1L);
        AdeReviewMode mode = FxTestSupport.callOnFx(() -> shown(record));
        FxTestSupport.awaitFxCondition(() -> mode.files().getItems().size() == 2, "both files listed");
        FxTestSupport.runOnFx(() -> {
            assertFalse(mode.markAllButton().isDisabled());
            mode.markAllButton().fire();
            assertTrue(mode.diff().rows().stream()
                    .filter(r -> r instanceof AdeDiffPane.FileRow)
                    .allMatch(r -> ((AdeDiffPane.FileRow) r).reviewed()));
            assertEquals(0, hunks(mode), "every hunk folds away");
            assertEquals(2, host.record.reviewedFiles().size(), "both marks in the record");
            assertEquals(tr("ade.review.markedAll", 2), host.said);
        });
        FxTestSupport.awaitFxCondition(
                () -> mode.files().getItems().stream().allMatch(AdeDiffPane.FileRow::reviewed)
                        && mode.markAllButton().isDisabled(),
                "the list says so and Mark all reviewed has nothing left");
        FxTestSupport.runOnFx(() -> assertEquals(tr("ade.review.filesCount", 2, 2), filesCount(mode)));
    }

    @Test
    void theCommitMessageIsDraftedEditableAndCommitHandsItOn() throws Exception {
        SessionRecord record = SessionRecord.create("claude", dir.toString(), "Quiet the numbers", 1L)
                .withLastRecap("Made **two** loud and added nine.");
        AdeReviewMode mode = FxTestSupport.callOnFx(() -> shown(record));
        FxTestSupport.awaitFxCondition(() -> hunks(mode) == 2, "the hunks listed");
        String drafted = AdeCommit.draft("Quiet the numbers", "Made **two** loud and added nine.");
        FxTestSupport.runOnFx(() -> {
            assertEquals(drafted, mode.message().getText(), "drafted from the title and the recap");
            assertEquals(AdeCommit.plain("Made **two** loud and added nine."), mode.summaryShown());
            mode.message().setText("Quiet two\n\nBy hand.");
        });
        Files.writeString(file, NOW + "ten\n"); // the session goes on: read again
        FxTestSupport.runOnFx(mode.diff()::load);
        FxTestSupport.awaitFxCondition(() -> hunks(mode) == 2, "read again");
        FxTestSupport.runOnFx(() -> {
            assertEquals("Quiet two\n\nBy hand.", mode.message().getText(), "an edited message is kept");
            mode.commitButton().fire();
            assertEquals(List.of("Quiet two\n\nBy hand."), modeHost.committed, "Commit… hands the message on");
            mode.message().setText("  ");
            assertTrue(mode.commitButton().isDisabled(), "no message, no commit");
            assertEquals(tr("ade.review.noMessage"), mode.whyShown());
            mode.redraftButton().fire();
            assertEquals(drafted, mode.message().getText(), "Draft again");
            assertFalse(mode.commitButton().isDisabled());
        });
    }

    @Test
    void pushAndOpenPrRunTheWindowsFlowsAndGrayWithTheirReasons() throws Exception {
        AdeReviewMode mode = FxTestSupport.callOnFx(() -> shown(SessionRecord.create("claude", "/p", "x", 1L)));
        FxTestSupport.runOnFx(() -> {
            mode.pushButton().fire();
            mode.openPrButton().fire();
            assertEquals(List.of(AdeSessions.PUSH, AdeSessions.OPEN_PR), modeHost.ran);
            assertEquals("", mode.whyShown());

            // A turn starts: the window's reasons change, and the actions follow at once.
            modeHost.reasons.put(AdeSessions.PUSH, tr("ade.back.turnRunning"));
            modeHost.reasons.put(AdeSessions.COMMIT, tr("ade.back.turnRunning"));
            session.transcript().add(new TranscriptEvent.Busy(true));
            assertTrue(mode.pushButton().isDisabled(), "no push while a turn runs");
            assertTrue(mode.commitButton().isDisabled(), "no commit while a turn runs");
            assertEquals(tr("ade.back.turnRunning"), mode.whyShown());
            mode.pushButton().fire();
            assertEquals(2, modeHost.ran.size(), "a grayed Push runs nothing");

            modeHost.reasons.clear();
            modeHost.reasons.put(AdeSessions.OPEN_PR, "PR #12 is open already.");
            session.transcript().add(new TranscriptEvent.Busy(false));
            assertFalse(mode.pushButton().isDisabled());
            assertTrue(mode.openPrButton().isDisabled());
            assertEquals("PR #12 is open already.", mode.whyShown());
        });
    }

    // --- hosts --------------------------------------------------------------------------------------------------

    /** Review mode's window: what it ran, committed and closed, and the reasons its commands cannot act. */
    private static final class ModeHost implements AdeReviewMode.Host, AdeWindow.Echo {
        final List<String> ran = new ArrayList<>();
        final List<String> committed = new ArrayList<>();
        final Map<String, String> reasons = new HashMap<>();
        int closed;

        @Nullable
        String said;

        @Override
        public void close() {
            closed++;
        }

        @Override
        public void run(String id) {
            ran.add(id);
        }

        @Override
        public @Nullable String unavailable(String id) {
            return reasons.get(id);
        }

        @Override
        public void commit(String message) {
            committed.add(message);
        }

        @Override
        public AdeWindow.Echo echo() {
            return this;
        }

        @Override
        public void say(@Nullable String text) {
            said = text;
        }

        @Override
        public void sayWithAction(String text, String action, Runnable run) {
            said = text;
        }

        @Override
        public void error(String text) {
            said = text;
        }
    }

    /** The diff's window: no git, review threads in memory, the echo area as a field. */
    private final class DiffHost implements AdeDiffPane.Host, AdeWindow.Echo {
        @Nullable
        SessionRecord record;

        @Nullable
        Path root;

        List<ReviewThread> threads = List.of();
        final List<String> prompts = new ArrayList<>();
        final List<String> added = new ArrayList<>();
        private long clock = 500;

        @Nullable
        String said;

        @Nullable
        Runnable action;

        @Override
        public void openInIde(Path file, int line) {}

        @Override
        public void changes(Path folder, GitService.ChangesBase base, Consumer<GitChanges.Result> done) {
            done.accept(new GitChanges.Result(List.of(), false, ""));
        }

        @Override
        public AdeWindow.Echo echo() {
            return this;
        }

        @Override
        public void update(String recordId, UnaryOperator<SessionRecord> change) {
            SessionRecord r = record;
            if (r != null && r.id().equals(recordId)) {
                record = change.apply(r);
            }
        }

        @Override
        public void reviewThreads(Path folder, BiConsumer<@Nullable Path, List<ReviewThread>> done) {
            done.accept(root, threads);
        }

        @Override
        public boolean send(String prompt) {
            prompts.add(prompt);
            return true;
        }

        @Override
        public void addComment(Path folder, Path at, int line, String body, Consumer<@Nullable String> done) {
            added.add(at.getFileName() + ":" + line + ":" + body);
            String text;
            try {
                text = Files.readString(at);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            threads = new ReviewThreads(() -> clock++)
                    .start(
                            threads,
                            ReviewThreads.Start.onFile(
                                    dir.relativize(at).toString(), ReviewAnchors.capture(text, line - 1, line - 1)),
                            ReviewAuthor.user(),
                            body,
                            null);
            done.accept(null);
        }

        @Override
        public void say(@Nullable String text) {
            said = text;
        }

        @Override
        public void sayWithAction(String text, String actionText, Runnable run) {
            said = text;
            action = run;
        }

        @Override
        public void error(String text) {
            said = text;
        }
    }

    private static final class Host extends CoordinatorHostStub {
        final com.editora.config.Settings settings = new com.editora.config.Settings();

        @Override
        public com.editora.config.Settings settings() {
            return settings;
        }
    }
}
