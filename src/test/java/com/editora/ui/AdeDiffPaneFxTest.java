package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollBar;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

import com.editora.agent.FakeAcpAgent;
import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import com.editora.command.KeyDispatcher;
import com.editora.command.KeymapManager;
import com.editora.config.AdeWindowState;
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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE's Diff pane (docs/ade-side-panes.md, "The Diff pane"): a chat's agent changes hunk by hunk, Keep and Undo
 * of one hunk with K and U, Alt+↓ / Alt+↑ between hunks, Enter opening the line in the IDE, a worktree's branch
 * against its base, and no reading at all while the pane is hidden.
 */
@Tag("fx")
class AdeDiffPaneFxTest {

    private static final String BEFORE = "one\ntwo\nthree\nfour\nfive\nsix\nseven\neight\n";
    private static final String NOW = "one\nTWO\nthree\nfour\nfive\nsix\nseven\neight\nnine\n";

    @TempDir
    Path dir;

    private AgentCoordinator coordinator;
    private AgentSession session;
    private FakeHost host;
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
        host = new FakeHost();
    }

    @AfterEach
    void end() throws Exception {
        FxTestSupport.runOnFx(coordinator::shutdown);
    }

    private AdePane.Context context(@Nullable SessionRecord record) {
        return new AdePane.Context(session.transcript(), dir, session, record);
    }

    /** A pane on screen (in a scene of its own) following the chat. FX thread. */
    private AdeDiffPane shownPane(@Nullable SessionRecord record) {
        AdeDiffPane pane = new AdeDiffPane(host);
        new Scene(pane.view(), 480, 640);
        pane.followChat(context(record));
        return pane;
    }

    private static void press(AdeDiffPane pane, KeyCode code, boolean alt) {
        pane.list().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, alt, false));
    }

    private static int hunks(AdeDiffPane pane) {
        return (int) pane.rows().stream()
                .filter(r -> r instanceof AdeDiffPane.HunkRow)
                .count();
    }

    /**
     * Round-2 review D3: a Branch-scope hunk at a file end with no final newline had no row and no note, so the file
     * row said +1 −1 over nothing. It now gets a note that sends you to the IDE.
     */
    @Test
    void aGitHunkWithNoFinalNewlineGetsANoteNotNothing() throws Exception {
        Path tree = Files.createDirectories(dir.resolve("tree"));
        Files.writeString(tree.resolve("a.txt"), "b");
        List<GitChanges.FileDiff> files = GitChanges.parse("""
                diff --git a/a.txt b/a.txt
                --- a/a.txt
                +++ b/a.txt
                @@ -1 +1 @@
                -a
                +b
                \\ No newline at end of file
                """);
        GitChanges.Result result = new GitChanges.Result(files, false, "", "main");

        List<AdeDiffPane.Row> rows = AdeDiffPane.gitRows(tree, tree, result, java.util.Set.of(), Map.of(), null);

        assertEquals(2, rows.size(), "the file and a note: " + rows);
        assertInstanceOf(AdeDiffPane.FileRow.class, rows.get(0));
        AdeDiffPane.NoteRow note = assertInstanceOf(AdeDiffPane.NoteRow.class, rows.get(1));
        assertEquals(tr("ade.diff.noLineEnd"), note.text());
    }

    @Test
    void theAgentsChangesAreListedFileByFileAndHunkByHunk() throws Exception {
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(null));
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 2, "the file's two hunks listed");
        FxTestSupport.runOnFx(() -> {
            List<AdeDiffPane.Row> rows = pane.rows();
            AdeDiffPane.FileRow head = assertInstanceOf(AdeDiffPane.FileRow.class, rows.get(0));
            assertEquals("a.txt", head.name());
            assertEquals(2, head.added());
            assertEquals(1, head.removed());
            assertEquals(tr("ade.diff.turn", "1"), head.detail());
            assertEquals(AdeDiffPane.Kind.AGENT, pane.scope().kind());
            assertTrue(pane.scopeBar().segment(ReviewScope.SINCE_REVIEW).isSelected(), "Since review shows");
            assertTrue(!pane.scopeBar().segment(ReviewScope.LAST_TURN).isDisabled(), "Last turn has turn 1");
            assertTrue(
                    !pane.scopeBar().segment(ReviewScope.BRANCH).isVisible()
                            && !pane.scopeBar().segment(ReviewScope.UNCOMMITTED).isVisible(),
                    "no Git: no Git scopes");
            assertTrue(!pane.turnBox().isVisible(), "one turn: nothing to pick");
        });
    }

    /** A second file, b.txt, written by a second turn of the chat: the pane then lists two files. */
    private Path secondFile() throws Exception {
        Path b = Files.writeString(dir.resolve("b.txt"), BEFORE);
        FxTestSupport.runOnFx(session::beginTurn);
        session.readTextFile(b.toString(), null, null);
        session.writeTextFile(b.toString(), NOW);
        assertNotNull(FxTestSupport.callOnFx(session::endTurn));
        return b;
    }

    private static int fileCount(AdeDiffPane pane) {
        return (int) pane.rows().stream()
                .filter(r -> r instanceof AdeDiffPane.FileRow)
                .count();
    }

    private static int fileRowOf(AdeDiffPane pane, Path file) {
        List<AdeDiffPane.Row> rows = pane.rows();
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i) instanceof AdeDiffPane.FileRow f && f.file().equals(file)) {
                return i;
            }
        }
        throw new AssertionError(file + " is not listed: " + rows);
    }

    /** From a hunk, next goes to the next file's head and previous to the hunk's own; both wrap at the ends. */
    @Test
    void fileIndexStepsBetweenFileHeadsAndWraps() {
        AdeDiffPane.FileRow a = new AdeDiffPane.FileRow(dir.resolve("a"), "a", 1, 0, "", "a", "", false);
        AdeDiffPane.FileRow b = new AdeDiffPane.FileRow(dir.resolve("b"), "b", 1, 0, "", "b", "", false);
        AdeDiffPane.NoteRow note = new AdeDiffPane.NoteRow("x");
        List<AdeDiffPane.Row> rows = List.of(a, note, note, b, note);
        assertEquals(0, AdeDiffPane.fileIndex(rows, -1, 1), "none selected: next is the first file");
        assertEquals(3, AdeDiffPane.fileIndex(rows, -1, -1), "none selected: previous is the last file");
        assertEquals(3, AdeDiffPane.fileIndex(rows, 1, 1), "from a's hunk: b");
        assertEquals(0, AdeDiffPane.fileIndex(rows, 2, -1), "from a's hunk, back: a's own head");
        assertEquals(0, AdeDiffPane.fileIndex(rows, 4, 1), "past the last file: wraps to the first");
        assertEquals(3, AdeDiffPane.fileIndex(rows, 0, -1), "before the first file: wraps to the last");
        assertEquals(-1, AdeDiffPane.fileIndex(List.of(note), 0, 1), "no file: none");
    }

    @Test
    void goToFileSaysTheFileNameFirstAndItsFolderAndCountsSecond() {
        AdeDiffPane.FileRow f =
                new AdeDiffPane.FileRow(dir.resolve("x"), "src/main/Place.java", 63, 2, "new", "k", "", true);
        assertEquals("Place.java", AdeDiffPane.fileName(f));
        assertEquals("src/main · +63 \u2212" + "2 · new · " + tr("ade.diff.fileReviewed"), AdeDiffPane.fileDetail(f));
        AdeDiffPane.FileRow top = new AdeDiffPane.FileRow(dir.resolve("y"), "pom.xml", 1, 0, "", "k", "", false);
        assertEquals("pom.xml", AdeDiffPane.fileName(top));
        assertEquals("+1 \u2212" + "0", AdeDiffPane.fileDetail(top), "no folder, no detail");
    }

    /**
     * adl, 2026-12-14: in a long diff the only way to another file was to scroll. Alt+Shift+↓ / Alt+Shift+↑ go from
     * file to file, through the window's key dispatcher under keymaps that bind them (IntelliJ's Move Line, VS Code's
     * Duplicate Line), which would otherwise take them first.
     */
    @Test
    void altShiftDownMovesBetweenFilesUnderKeymapsThatBindIt() throws Exception {
        Path b = secondFile();
        for (String name : List.of("intellij", "vscode")) {
            AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(null));
            FxTestSupport.awaitFxCondition(() -> fileCount(pane) == 2, "both files listed");
            FxTestSupport.runOnFx(() -> {
                List<String> ran = new ArrayList<>();
                KeymapManager keymap = new KeymapManager();
                keymap.loadNamed(name);
                CommandRegistry registry = new CommandRegistry();
                for (String chord : List.of("M-S-down", "M-S-up")) {
                    String id = keymap.commandFor(chord);
                    if (id != null) {
                        registry.register(Command.of(id, id, () -> ran.add(id)));
                    }
                }
                new KeyDispatcher(registry, keymap, text -> {})
                        .install(pane.list().getScene());
                int first = fileRowOf(pane, file);
                int second = fileRowOf(pane, b);
                int top = Math.min(first, second);
                int bottom = Math.max(first, second);
                pane.list().getSelectionModel().clearSelection();

                javafx.event.Event.fireEvent(
                        pane.list(),
                        new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DOWN, true, false, true, false));
                assertEquals(top, pane.list().getSelectionModel().getSelectedIndex(), name + ": the first file");
                javafx.event.Event.fireEvent(
                        pane.list(),
                        new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DOWN, true, false, true, false));
                assertEquals(bottom, pane.list().getSelectionModel().getSelectedIndex(), name + ": then the next");
                pane.list().getSelectionModel().select(bottom + 1); // a hunk of the second file
                javafx.event.Event.fireEvent(
                        pane.list(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.UP, true, false, true, false));
                assertEquals(
                        bottom, pane.list().getSelectionModel().getSelectedIndex(), name + ": up, its own file's head");
                assertEquals(List.of(), ran, name + ": the keymap's own command never ran");
            });
        }
    }

    /**
     * Go to File (F): the files listed in a picker; moving in it shows the file, Esc goes back to where the selection
     * was, Enter stays on the file picked. Its button shows only while there are two files or more.
     */
    @Test
    void goToFileListsTheFilesAndGoesToTheOnePicked() throws Exception {
        AdeDiffPane one = FxTestSupport.callOnFx(() -> shownPane(null));
        FxTestSupport.awaitFxCondition(() -> fileCount(one) == 1, "one file listed");
        FxTestSupport.runOnFx(() -> assertFalse(one.filesButton().isVisible(), "one file: nothing to go to"));
        Path b = secondFile();
        OverlayHost overlay = FxTestSupport.callOnFx(OverlayHost::new);
        host.overlay = overlay;
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> {
            AdeDiffPane p = new AdeDiffPane(host);
            StackPane top = new StackPane(p.view());
            new Scene(top, 640, 640);
            overlay.install(top);
            p.followChat(context(null));
            return p;
        });
        FxTestSupport.awaitFxCondition(() -> fileCount(pane) == 2, "both files listed");
        FxTestSupport.runOnFx(() -> {
            assertTrue(pane.filesButton().isVisible(), "two files: the button shows");
            int start = fileRowOf(pane, file) + 1; // a hunk of a.txt
            pane.list().getSelectionModel().select(start);

            press(pane, KeyCode.F, false);
            Node card = OverlayDriver.card(overlay);
            @SuppressWarnings("unchecked")
            javafx.scene.control.ListView<AdeDiffPane.FileRow> offered =
                    (javafx.scene.control.ListView<AdeDiffPane.FileRow>) card.lookup(".list-view");
            assertEquals(2, offered.getItems().size(), "both files offered: " + offered.getItems());
            assertEquals(file, offered.getSelectionModel().getSelectedItem().file(), "opens on the file shown");
            AdeDiffPane.FileRow bRow = offered.getItems().stream()
                    .filter(f -> f.file().equals(b))
                    .findFirst()
                    .orElseThrow();

            offered.getSelectionModel().select(bRow);
            assertEquals(fileRowOf(pane, b), pane.list().getSelectionModel().getSelectedIndex(), "moving shows b");
            javafx.event.Event.fireEvent(
                    card.lookup(".text-field"),
                    new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
            assertFalse(overlay.isShowing(), "Esc closes the list");
            assertEquals(start, pane.list().getSelectionModel().getSelectedIndex(), "Esc goes back");

            pane.filesButton().fire();
            OverlayDriver.pick(OverlayDriver.card(overlay), bRow);
            assertFalse(overlay.isShowing(), "Enter closes the list");
            assertEquals(fileRowOf(pane, b), pane.list().getSelectionModel().getSelectedIndex(), "Enter stays on b");
        });
    }

    private static int shownHunks(AdeDiffPane pane, Path file) {
        return (int) pane.list().getItems().stream()
                .filter(r -> r instanceof AdeDiffPane.HunkRow h && h.file().equals(file))
                .count();
    }

    @Test
    void aFoldedFileHidesItsHunksAndItsOwnNotesButNotTheListsNote() {
        Path a = dir.resolve("a");
        Set<Path> folded = Set.of(a);
        assertFalse(
                AdeDiffPane.hidden(new AdeDiffPane.FileRow(a, "a", 1, 0, "", "a", "", false), folded),
                "the head stays");
        assertTrue(AdeDiffPane.hidden(new AdeDiffPane.NoteRow("binary", a), folded), "its note folds");
        assertFalse(AdeDiffPane.hidden(new AdeDiffPane.NoteRow("more hunks"), folded), "the list's note stays");
        assertFalse(AdeDiffPane.hidden(new AdeDiffPane.NoteRow("binary", dir.resolve("b")), folded), "another's stays");
    }

    /**
     * adl, 2026-12-14: collapsible file heads. ← on a hunk folds its file under its head (the head then selected), →
     * shows it again; the fold outlasts a reading, the summary still counts every hunk, and Keep on a folded file's
     * head keeps all its hunks.
     */
    @Test
    void leftFoldsAFilesHunksUnderItsHeadAndRightShowsThemAgain() throws Exception {
        Path b = secondFile();
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(null));
        FxTestSupport.awaitFxCondition(() -> fileCount(pane) == 2 && hunks(pane) == 4, "both files' hunks listed");
        String summary = FxTestSupport.callOnFx(() -> AdeDiffPane.summaryOf(pane.rows()));
        FxTestSupport.runOnFx(() -> {
            pane.list().getSelectionModel().select(fileRowOf(pane, file) + 1); // a hunk of a.txt
            press(pane, KeyCode.LEFT, false);
            assertTrue(pane.isCollapsed(file), "a.txt folded");
            assertEquals(0, shownHunks(pane, file), "its hunks are not shown");
            assertEquals(2, shownHunks(pane, b), "b.txt's are");
            assertEquals(4, hunks(pane), "every hunk is still there to keep");
            AdeDiffPane.FileRow head = assertInstanceOf(
                    AdeDiffPane.FileRow.class, pane.list().getSelectionModel().getSelectedItem());
            assertEquals(file, head.file(), "its head is selected");
            pane.load(); // a reading: the fold stays
        });
        FxTestSupport.awaitFxCondition(() -> !pane.busy().get(), "read again");
        FxTestSupport.runOnFx(() -> {
            assertTrue(pane.isCollapsed(file), "still folded after a reading");
            assertEquals(0, shownHunks(pane, file), "its hunks still hidden");
            assertEquals(summary, AdeDiffPane.summaryOf(pane.rows()), "the summary counts them all");
            pane.list().getSelectionModel().select(fileRowOf(pane, file));
            press(pane, KeyCode.RIGHT, false);
            assertFalse(pane.isCollapsed(file), "→ unfolds it");
            assertEquals(2, shownHunks(pane, file), "its hunks show again");

            press(pane, KeyCode.LEFT, false);
            press(pane, KeyCode.K, false); // Keep on the folded head
        });
        FxTestSupport.awaitFxCondition(
                () -> hunks(pane) == 2
                        && pane.rows().stream()
                                .noneMatch(r -> r instanceof AdeDiffPane.HunkRow h
                                        && h.file().equals(file)),
                "Keep on a folded file keeps all its hunks");
    }

    @Test
    void collapseAllLeavesOneRowAFileAndExpandAllBringsTheHunksBack() throws Exception {
        Path b = secondFile();
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(null));
        FxTestSupport.awaitFxCondition(() -> fileCount(pane) == 2 && hunks(pane) == 4, "both files' hunks listed");
        FxTestSupport.runOnFx(() -> {
            assertTrue(pane.foldAllButton().isVisible(), "two files: Collapse All shows");
            assertEquals(
                    tr("command." + AdeDiffPane.COLLAPSE_ALL),
                    pane.foldAllButton().getAccessibleText());
            pane.foldAllButton().fire();
            assertTrue(
                    pane.list().getItems().stream().allMatch(r -> r instanceof AdeDiffPane.FileRow),
                    "only the heads: " + pane.list().getItems());
            assertEquals(
                    tr("command." + AdeDiffPane.EXPAND_ALL),
                    pane.foldAllButton().getAccessibleText());
            pane.foldAllButton().fire();
            assertEquals(2, shownHunks(pane, file));
            assertEquals(2, shownHunks(pane, b));
        });
    }

    @Test
    void goingToAFoldedFileUnfoldsIt() throws Exception {
        Path b = secondFile();
        OverlayHost overlay = FxTestSupport.callOnFx(OverlayHost::new);
        host.overlay = overlay;
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> {
            AdeDiffPane p = new AdeDiffPane(host);
            StackPane top = new StackPane(p.view());
            new Scene(top, 640, 640);
            overlay.install(top);
            p.followChat(context(null));
            return p;
        });
        FxTestSupport.awaitFxCondition(() -> fileCount(pane) == 2 && hunks(pane) == 4, "both files' hunks listed");
        FxTestSupport.runOnFx(() -> {
            pane.collapseAll();
            pane.goToFile();
            Node card = OverlayDriver.card(overlay);
            @SuppressWarnings("unchecked")
            javafx.scene.control.ListView<AdeDiffPane.FileRow> offered =
                    (javafx.scene.control.ListView<AdeDiffPane.FileRow>) card.lookup(".list-view");
            AdeDiffPane.FileRow bRow = offered.getItems().stream()
                    .filter(f -> f.file().equals(b))
                    .findFirst()
                    .orElseThrow();
            OverlayDriver.pick(card, bRow);
            assertFalse(pane.isCollapsed(b), "b.txt, gone to, is shown whole");
            assertTrue(pane.isCollapsed(file), "a.txt stays folded");
            assertEquals(2, shownHunks(pane, b));
        });
    }

    @Test
    void altDownMovesBetweenHunksUnderAKeymapThatBindsItToMoveLine() throws Exception {
        // Through the window's key dispatcher, not straight at the list: these keymaps bind Alt+Down to Move Line
        // Down, and the dispatcher used to take it before the list saw it (ADE screenshot run, 2026-12-09).
        for (String name : List.of("cua", "vscode", "sublime")) {
            AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(null));
            FxTestSupport.awaitFxCondition(() -> hunks(pane) == 2, "the hunks listed");
            FxTestSupport.runOnFx(() -> {
                List<String> ran = new ArrayList<>();
                KeymapManager keymap = new KeymapManager();
                keymap.loadNamed(name);
                CommandRegistry registry = new CommandRegistry();
                for (String chord : List.of("M-down", "M-up")) {
                    String id = keymap.commandFor(chord);
                    assertNotNull(id, name + " binds " + chord);
                    registry.register(Command.of(id, id, () -> ran.add(id)));
                }
                new KeyDispatcher(registry, keymap, text -> {})
                        .install(pane.list().getScene());
                pane.list().getSelectionModel().clearSelection();

                javafx.event.Event.fireEvent(
                        pane.list(),
                        new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DOWN, false, false, true, false));
                assertInstanceOf(
                        AdeDiffPane.HunkRow.class,
                        pane.list().getSelectionModel().getSelectedItem(),
                        name + ": Alt+Down selects the first hunk");
                int first = pane.list().getSelectionModel().getSelectedIndex();
                javafx.event.Event.fireEvent(
                        pane.list(),
                        new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DOWN, false, false, true, false));
                assertTrue(pane.list().getSelectionModel().getSelectedIndex() > first, name + ": then the next");
                javafx.event.Event.fireEvent(
                        pane.list(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.UP, false, false, true, false));
                assertEquals(first, pane.list().getSelectionModel().getSelectedIndex(), name + ": Alt+Up goes back");
                assertEquals(List.of(), ran, name + ": the keymap's Move Line never ran");
            });
        }
    }

    @Test
    void eachRowIsDrawnAndSpokenWithItsCountsAndKeys() throws Exception {
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(null));
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 2, "the hunks listed");
        FxTestSupport.runOnFx(() -> {
            pane.view().applyCss();
            pane.view().layout();
            List<String> spoken = new ArrayList<>();
            for (javafx.scene.Node n : pane.list().lookupAll(".list-cell")) {
                if (n instanceof javafx.scene.control.ListCell<?> cell && !cell.isEmpty()) {
                    spoken.add(cell.getAccessibleText());
                }
            }
            List<AdeDiffPane.Row> rows = pane.rows();
            assertTrue(spoken.contains(AdeDiffPane.spoken((AdeDiffPane.FileRow) rows.get(0))), spoken.toString());
            assertTrue(spoken.contains(AdeDiffPane.spoken((AdeDiffPane.HunkRow) rows.get(1))), spoken.toString());
            assertEquals(
                    tr("ade.diff.hunkSpoken", "a.txt", 2, 1, 1), AdeDiffPane.spoken((AdeDiffPane.HunkRow) rows.get(1)));
            assertTrue(
                    pane.list().lookupAll(".agent-diff-line").size() >= 3, "the hunks' lines, as the panel draws them");
            assertEquals(tr("ade.diff.summary", 1, 2), AdeDiffPane.summaryOf(rows));
        });
    }

    /**
     * ADE UI/UX review 2026-12-11, C4: a file link in the transcript opened the file in the IDE; it now shows the
     * chat's agent changes with that file's row selected, not the hunk that was selected before.
     */
    @Test
    void aTranscriptFileLinkShowsTheAgentChangesWithThatFileSelected() throws Exception {
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(null));
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 2, "the hunks listed");
        FxTestSupport.runOnFx(() -> {
            pane.list().getSelectionModel().select(2);
            pane.reviewFile(file);
            assertEquals(AdeDiffPane.Kind.AGENT, pane.scope().kind());
        });
        FxTestSupport.awaitFxCondition(
                () -> pane.list().getSelectionModel().getSelectedIndex() == 0, "the file's row selected");
        FxTestSupport.runOnFx(() -> assertInstanceOf(
                AdeDiffPane.FileRow.class, pane.list().getSelectionModel().getSelectedItem()));
    }

    /**
     * T8 of docs/ade-ide-tools.md: a Left behind row of the ship track shows the agent changes with the hunk that holds
     * its line selected; a line no hunk holds selects the file's row.
     */
    @Test
    void aLeftBehindRowShowsTheHunkThatHoldsItsLine() throws Exception {
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(null));
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 2, "the hunks listed");
        FxTestSupport.runOnFx(() -> {
            pane.list().getSelectionModel().select(0);
            pane.reviewLine(file, 9); // "nine", which the second hunk added
        });
        FxTestSupport.awaitFxCondition(
                () -> pane.list().getSelectionModel().getSelectedIndex() == 2, "the second hunk selected");
        FxTestSupport.runOnFx(() -> {
            AdeDiffPane.HunkRow hunk = assertInstanceOf(
                    AdeDiffPane.HunkRow.class, pane.list().getSelectionModel().getSelectedItem());
            assertTrue(hunk.hunk().newLines().contains("nine\n"));
            assertEquals(1, AdeDiffPane.hunkAt(pane.rows(), file, 2), "TWO: the first hunk");
            assertEquals(-1, AdeDiffPane.hunkAt(pane.rows(), file, 40), "past every hunk");
            assertEquals(-1, AdeDiffPane.hunkAt(pane.rows(), dir.resolve("other.txt"), 2), "another file");
            pane.list().getSelectionModel().select(1);
            pane.reviewLine(file, 40);
        });
        FxTestSupport.awaitFxCondition(
                () -> pane.list().getSelectionModel().getSelectedIndex() == 0, "no hunk holds it: the file's row");
    }

    /**
     * T2 of docs/ade-ide-tools.md: an added line the coverage report says no test ran gets the coverage-missed mark in
     * the gutter; the other added lines, and every line once there are no untested lines, do not.
     */
    @Test
    void anAddedLineNoTestRanIsMarkedInTheGutter() throws Exception {
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(null));
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 2, "the hunks listed");
        AdeUntestedChanges.Result result = new AdeUntestedChanges.Result(
                dir,
                List.of(new AdeUntestedChanges.FileLines(
                        file.toAbsolutePath().normalize(),
                        List.of(new AdeUntestedChanges.Miss(9, "nine")),
                        false,
                        true)),
                List.of(dir.resolve("coverage/lcov.info")),
                null,
                null,
                true);
        FxTestSupport.runOnFx(() -> {
            pane.untested(result);
            pane.view().applyCss();
            pane.view().layout();
            List<javafx.scene.Node> marked = List.copyOf(pane.list().lookupAll(".agent-diff-line.coverage-missed"));
            assertEquals(1, marked.size(), "line 9, \"nine\", alone: line 2 ran");
            assertTrue(marked.get(0).getStyleClass().contains("added"), "an added line");
            pane.untested(null);
            pane.view().applyCss();
            pane.view().layout();
            assertTrue(pane.list().lookupAll(".agent-diff-line.coverage-missed").isEmpty(), "no report: no marks");
        });
    }

    /** T8: a worktree chat's Left behind row opens the Branch scope, where its lines are read, committed ones too. */
    @Test
    void aWorktreeChatsLeftBehindRowShowsTheBranchHunk() throws Exception {
        host.result = new GitChanges.Result(GitChanges.parse("""
                        diff --git a/a.txt b/a.txt
                        --- a/a.txt
                        +++ b/a.txt
                        @@ -1,3 +1,4 @@
                         one
                         two
                        +// TODO three
                         three
                        """), false, "");
        SessionRecord record =
                SessionRecord.create("claude", dir.toString(), "x", 1L).withWorktree(dir.toString(), "agent/x", "main");
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(record));
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 1, "the branch's hunk listed");
        FxTestSupport.runOnFx(() -> {
            pane.review(null); // the agent's changes shown, as after a turn's Review
            pane.reviewLine(dir.resolve("a.txt"), 3);
        });
        FxTestSupport.awaitFxCondition(
                () -> pane.scope().kind() == AdeDiffPane.Kind.BRANCH
                        && pane.list().getSelectionModel().getSelectedItem() instanceof AdeDiffPane.HunkRow,
                "the Branch scope, at the hunk");
    }

    @Test
    void aTurnsReviewShowsThatTurnAndTheCommandsActOnTheShownPane() throws Exception {
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(null));
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 2, "the hunks listed");
        com.editora.command.CommandRegistry registry = new com.editora.command.CommandRegistry();
        FxTestSupport.runOnFx(() -> {
            AdeDiffPane.register(registry, () -> pane);
            pane.review(1);
            assertEquals(AdeDiffPane.Kind.TURN, pane.scope().kind());
            assertEquals(1, pane.scope().turn());
        });
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 2, "turn 1's hunks");
        FxTestSupport.runOnFx(() -> {
            registry.run(AdeDiffPane.NEXT_HUNK);
            assertEquals(1, pane.list().getSelectionModel().getSelectedIndex());
            registry.run(AdeDiffPane.PREVIOUS_HUNK);
            assertEquals(2, pane.list().getSelectionModel().getSelectedIndex(), "wraps back to the last hunk");
            registry.run(AdeDiffPane.OPEN_IN_IDE);
            assertEquals(List.of(file + ":9"), host.opened);
            pane.list().getSelectionModel().clearSelection();
            registry.run(AdeDiffPane.KEEP_HUNK);
            assertEquals(tr("ade.diff.noHunk"), host.said, "no hunk selected: it says so");
            registry.run(AdeDiffPane.UNDO_HUNK);
            assertEquals(tr("ade.diff.noHunk"), host.said);
            registry.run(AdeDiffPane.REFRESH);
            pane.review(null);
            assertEquals(AdeDiffPane.Kind.AGENT, pane.scope().kind());
            pane.followChat(null);
            assertEquals(tr("ade.diff.noSession"), pane.placeholderText());
            assertTrue(pane.rows().isEmpty());
        });
    }

    @Test
    void altArrowsWalkTheHunksAndEnterOpensTheLineInTheIde() throws Exception {
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(null));
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 2, "the hunks listed");
        FxTestSupport.runOnFx(() -> {
            press(pane, KeyCode.DOWN, true);
            assertEquals(1, pane.list().getSelectionModel().getSelectedIndex(), "the first hunk");
            press(pane, KeyCode.DOWN, true);
            assertEquals(2, pane.list().getSelectionModel().getSelectedIndex(), "the second hunk");
            press(pane, KeyCode.DOWN, true);
            assertEquals(1, pane.list().getSelectionModel().getSelectedIndex(), "wraps past the file's head");
            press(pane, KeyCode.UP, true);
            assertEquals(2, pane.list().getSelectionModel().getSelectedIndex(), "and back");
            press(pane, KeyCode.ENTER, false);
            assertEquals(List.of(file + ":9"), host.opened, "the hunk's first changed line");
            pane.list().getSelectionModel().select(0);
            press(pane, KeyCode.ENTER, false);
            assertEquals(file + ":1", host.opened.get(1), "a file's head opens the file");
        });
    }

    @Test
    void kKeepsOneHunkAndLeavesTheOtherToReview() throws Exception {
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(null));
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 2, "the hunks listed");
        FxTestSupport.runOnFx(() -> {
            pane.list().getSelectionModel().select(1);
            press(pane, KeyCode.K, false);
        });
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 1, "the kept hunk leaves the list");
        FxTestSupport.runOnFx(() -> {
            AdeDiffPane.HunkRow left = (AdeDiffPane.HunkRow) pane.rows().get(1);
            assertEquals(9, left.hunk().firstLine(), "the hunk adding nine is left");
            assertEquals(1, left.hunk().added());
            AgentChangeSets changes = session.changes();
            assertNotNull(changes);
            assertEquals(BEFORE.replace("two", "TWO"), changes.sinceReview().get(file), "kept into the review");
        });
        assertEquals(NOW, Files.readString(file), "Keep changes no file");
        FxTestSupport.runOnFx(() -> {
            pane.list().getSelectionModel().select(1);
            press(pane, KeyCode.K, false);
        });
        FxTestSupport.awaitFxCondition(() -> pane.rows().isEmpty(), "all kept");
        FxTestSupport.runOnFx(() -> assertEquals(tr("ade.diff.allKept"), pane.placeholderText()));
    }

    @Test
    void uUndoesOneHunkInTheFileAndOffersItBack() throws Exception {
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(null));
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 2, "the hunks listed");
        FxTestSupport.runOnFx(() -> {
            pane.list().getSelectionModel().select(2);
            press(pane, KeyCode.U, false);
        });
        FxTestSupport.awaitFxCondition(() -> host.action != null, "the undo to finish");
        assertEquals(BEFORE.replace("two", "TWO"), Files.readString(file), "only that hunk's lines went back");
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 1, "the undone hunk leaves the list");
        FxTestSupport.runOnFx(() -> {
            assertEquals(tr("ade.diff.undone", "a.txt"), host.said);
            assertEquals(tr("ade.undo"), host.actionText);
            host.action.run(); // the echo area's Undo
        });
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 2, "the hunk back in the list");
        assertEquals(NOW, Files.readString(file), "the undo is undone");
    }

    /** The buttons the list draws, by their text, with their tooltips. FX thread. */
    private static Map<String, String> buttonTips(AdeDiffPane pane) {
        pane.view().applyCss();
        pane.view().layout();
        Map<String, String> out = new java.util.HashMap<>();
        for (javafx.scene.Node n : pane.list().lookupAll(".button")) {
            if (n instanceof javafx.scene.control.Button b && b.getTooltip() != null) {
                out.merge(b.getText(), b.getTooltip().getText(), (x, y) -> x + " | " + y);
            }
        }
        return out;
    }

    /**
     * ADE UI/UX review 2026-12-11, W23: K and U on a file row act on the whole file; the file row has its own Keep and
     * Undo; each button's tooltip names its key.
     */
    @Test
    void kOnAFileRowKeepsTheWholeFileAndTheButtonsNameTheirKeys() throws Exception {
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(null));
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 2, "the hunks listed");
        FxTestSupport.runOnFx(() -> {
            Map<String, String> tips = buttonTips(pane);
            assertTrue(
                    tips.getOrDefault(tr("ade.diff.keep"), "").contains(tr("ade.diff.keepFile.tip")), tips.toString());
            assertTrue(tips.get(tr("ade.diff.keep")).contains(tr("ade.diff.keepHunk.tip")), tips.toString());
            assertTrue(tips.get(tr("ade.diff.undo")).contains(tr("ade.diff.undoFile.tip")), tips.toString());
            assertTrue(tips.get(tr("ade.diff.markReviewed")).contains("(R)"), tips.toString());
            assertTrue(tr("ade.diff.keepHunk.tip").contains("(K)")
                    && tr("ade.diff.undoHunk.tip").contains("(U)"));

            pane.list().getSelectionModel().select(0); // the file row
            press(pane, KeyCode.K, false);
        });
        FxTestSupport.awaitFxCondition(() -> pane.rows().isEmpty(), "both hunks kept at once");
        FxTestSupport.runOnFx(() -> {
            AgentChangeSets changes = session.changes();
            assertNotNull(changes);
            assertEquals(NOW, changes.sinceReview().getOrDefault(file, NOW), "the whole file kept into the review");
            assertEquals(tr("ade.diff.allKept"), pane.placeholderText());
        });
        assertEquals(NOW, Files.readString(file), "Keep changes no file");
    }

    /** W23: U on a file row puts back every hunk of the file, with Undo in the echo area. */
    @Test
    void uOnAFileRowPutsTheWholeFileBackAndOffersItBack() throws Exception {
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(null));
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 2, "the hunks listed");
        FxTestSupport.runOnFx(() -> {
            pane.list().getSelectionModel().select(0);
            press(pane, KeyCode.U, false);
        });
        FxTestSupport.awaitFxCondition(() -> host.action != null, "the undo to finish");
        assertEquals(BEFORE, Files.readString(file), "every hunk's lines went back");
        FxTestSupport.runOnFx(() -> {
            assertEquals(tr("ade.diff.undoneFile", "a.txt"), host.said);
            host.action.run();
        });
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 2, "the hunks back in the list");
        assertEquals(NOW, Files.readString(file), "the undo is undone");
    }

    /** W23: Keep All, in the row menu and as a command, keeps every file listed. */
    @Test
    void keepAllKeepsEveryFileListed() throws Exception {
        Path other = Files.writeString(dir.resolve("b.txt"), "x\n");
        FxTestSupport.runOnFx(session::beginTurn);
        session.readTextFile(other.toString(), null, null);
        session.writeTextFile(other.toString(), "x\ny\n");
        assertNotNull(FxTestSupport.callOnFx(session::endTurn));
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(null));
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 3, "both files' hunks listed");
        FxTestSupport.runOnFx(() -> {
            assertTrue(pane.list().getContextMenu().getItems().stream()
                    .anyMatch(i -> AdeDiffPane.KEEP_ALL.equals(com.editora.editor.MenuChords.commandOf(i))));
            com.editora.command.CommandRegistry registry = new com.editora.command.CommandRegistry();
            AdeDiffPane.register(registry, () -> pane);
            registry.run(AdeDiffPane.KEEP_ALL);
            assertEquals(tr("ade.diff.keptFiles", 2), host.said);
        });
        FxTestSupport.awaitFxCondition(() -> pane.rows().isEmpty(), "every file kept");
    }

    /**
     * W22: an agent file is named by its path in the session's folder, as the Branch scope names it, not by its name
     * alone; a deep path gives up its folders first, and the tooltip has the whole path.
     */
    @Test
    void anAgentFileIsNamedByItsPathInTheFolder() throws Exception {
        Path deep = Files.createDirectories(dir.resolve("src/main/deep")).resolve("a.txt");
        Files.writeString(deep, "x\n");
        FxTestSupport.runOnFx(session::beginTurn);
        session.readTextFile(deep.toString(), null, null);
        session.writeTextFile(deep.toString(), "y\n");
        assertNotNull(FxTestSupport.callOnFx(session::endTurn));
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(null));
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 3, "both files listed");
        FxTestSupport.runOnFx(() -> {
            List<String> names = pane.rows().stream()
                    .filter(r -> r instanceof AdeDiffPane.FileRow)
                    .map(r -> ((AdeDiffPane.FileRow) r).name())
                    .toList();
            assertTrue(names.contains("src/main/deep/a.txt"), names.toString());
            assertTrue(names.contains("a.txt"), "two files of one name told apart: " + names);
            pane.view().applyCss();
            pane.view().layout();
            List<javafx.scene.control.Label> labels = pane.list().lookupAll(".ade-diff-file").stream()
                    .filter(n -> n instanceof javafx.scene.control.Label)
                    .map(n -> (javafx.scene.control.Label) n)
                    .toList();
            assertFalse(labels.isEmpty());
            for (javafx.scene.control.Label l : labels) {
                assertEquals(javafx.scene.control.OverrunStyle.LEADING_ELLIPSIS, l.getTextOverrun(), l.getText());
            }
        });
    }

    @Test
    void aHunkTheFileNoLongerHasIsNotUndone() throws Exception {
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(null));
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 2, "the hunks listed");
        Files.writeString(file, "rewritten\n"); // changed under the pane since it read
        FxTestSupport.runOnFx(() -> {
            pane.list().getSelectionModel().select(1);
            press(pane, KeyCode.U, false);
        });
        FxTestSupport.awaitFxCondition(
                () -> tr("ade.diff.changedSince", "a.txt").equals(host.said), "the pane says why");
        assertEquals("rewritten\n", Files.readString(file), "left as it is");
    }

    @Test
    void aWorktreeChatsBranchIsComparedWithItsBaseAndKFoldsAHunk() throws Exception {
        host.result = new GitChanges.Result(GitChanges.parse("""
                        diff --git a/a.txt b/a.txt
                        --- a/a.txt
                        +++ b/a.txt
                        @@ -1,3 +1,3 @@
                         one
                        -two
                        +TWO
                         three
                        """), false, "");
        SessionRecord record =
                SessionRecord.create("claude", dir.toString(), "x", 1L).withWorktree(dir.toString(), "agent/x", "main");
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(record));
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 1, "the branch's hunk listed");
        FxTestSupport.runOnFx(() -> {
            assertEquals(AdeDiffPane.Kind.BRANCH, pane.scope().kind(), "a worktree's branch first");
            assertTrue(pane.scopeBar().segment(ReviewScope.BRANCH).isSelected());
            assertEquals(List.of(dir + "@main"), host.asked);
            // M6 smoke S12: what a squash or cherry-pick took back to main is not listed again
            assertTrue(host.bases.getLast().skipLanded(), "files main already has are left out");
            press(pane, KeyCode.DOWN, true);
            press(pane, KeyCode.K, false);
            AdeDiffPane.HunkRow row = (AdeDiffPane.HunkRow) pane.rows().get(1);
            assertTrue(row.kept(), "folded as kept");
            press(pane, KeyCode.K, false);
            assertTrue(!((AdeDiffPane.HunkRow) pane.rows().get(1)).kept(), "K again unfolds it");
        });
    }

    /** Its place among every row is not its place in the list while a file above it is folded: the next file was selected. */
    @Test
    void aBranchHunkKeptBelowAFoldedFileStaysSelected() throws Exception {
        StringBuilder diff = new StringBuilder();
        for (String name : List.of("a.txt", "b.txt", "c.txt")) {
            diff.append("""
                    diff --git a/%1$s b/%1$s
                    --- a/%1$s
                    +++ b/%1$s
                    @@ -1,3 +1,3 @@
                     one
                    -two
                    +TWO
                     three
                    """.formatted(name));
        }
        host.result = new GitChanges.Result(GitChanges.parse(diff.toString()), false, "");
        SessionRecord record =
                SessionRecord.create("claude", dir.toString(), "x", 1L).withWorktree(dir.toString(), "agent/x", "main");
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(record));
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 3, "the branch's hunks listed");
        FxTestSupport.runOnFx(() -> {
            AdeDiffPane.HunkRow second = (AdeDiffPane.HunkRow) pane.rows().get(3);
            pane.setCollapsed(((AdeDiffPane.FileRow) pane.rows().get(0)).file(), true);
            pane.list().getSelectionModel().select(second);
            press(pane, KeyCode.K, false);
            AdeDiffPane.HunkRow selected = assertInstanceOf(
                    AdeDiffPane.HunkRow.class, pane.list().getSelectionModel().getSelectedItem());
            assertEquals(second.file(), selected.file(), "the hunk kept is still the one selected");
            assertTrue(selected.kept());
        });
    }

    @Test
    void aHiddenDiffPaneReadsNothingAndAShownOneFollowsTheChat() throws Exception {
        AdePanes panes = FxTestSupport.callOnFx(() -> new AdePanes(new KeymapManager(), host));
        FxTestSupport.runOnFx(() -> {
            panes.followChat(context(null));
            assertNull(panes.pane("diff"), "not built while hidden");
            panes.show("diff");
        });
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> (AdeDiffPane) panes.pane("diff"));
        assertNotNull(pane);
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 2, "shown, it reads the chat");
        int read = FxTestSupport.callOnFx(pane::readings);
        FxTestSupport.runOnFx(() -> {
            panes.show(null);
            assertTrue(!pane.listening(), "hidden, it listens to no transcript");
            session.transcript().add(new TranscriptEvent.Busy(false)); // the chat's turn ended
            assertTrue(!pane.settling(), "and so starts no reading");
            assertEquals(read, pane.readings(), "a hidden pane does no work");
        });
        FxTestSupport.runOnFx(() -> {
            panes.show("diff");
            session.transcript().add(new TranscriptEvent.Busy(false));
        });
        FxTestSupport.awaitFxCondition(() -> pane.readings() > read + 1, "shown again, it reads as turns end");
    }

    /**
     * ADE review 2026-12-10, W3: after a chat switch the chat left behind's hunk rows stayed, and K or U on one acted
     * through the new chat's session until the new reading landed. They go at once, and K finds no hunk.
     */
    @Test
    void afterAChatSwitchTheOldChatsHunksGoUntilTheNewReadingLands() throws Exception {
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(null));
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 2, "the first chat's hunks");
        Files.createDirectories(dir.resolve(".git"));
        SessionRecord record =
                SessionRecord.create("claude", dir.toString(), "x", 1L).withWorktree(dir.toString(), "agent/x", "main");
        host.hold = true;
        FxTestSupport.runOnFx(() -> {
            pane.followChat(new AdePane.Context(new com.editora.session.TranscriptModel(), dir, session, record));
            assertNotNull(host.pending, "the new chat's reading waits for Git");
            assertTrue(pane.rows().isEmpty(), "the chat left behind's rows are gone: " + pane.rows());
            assertEquals(tr("ade.diff.reading"), pane.placeholderText());
            pane.list().getSelectionModel().selectFirst();
            press(pane, KeyCode.K, false);
            assertEquals(tr("ade.diff.noHunk"), host.said, "K keeps nothing through the new chat's session");
            press(pane, KeyCode.U, false);
            assertEquals(tr("ade.diff.noHunk"), host.said, "nor does U put anything back");
        });
    }

    /**
     * ADE review 2026-12-10, U11: on first launch the pane was open on nothing with an empty scope switch, an empty box
     * and a disabled Send Comments; with no chat it shows its sentence alone. U14: a chat with no project folder read
     * "This session keeps no agent changes."; it says why there is nothing, and an unopened chat's preview says to
     * open it.
     */
    @Test
    void withNoChatOnlyTheSentenceShowsAndAChatWithNothingSaysWhy() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeDiffPane pane = new AdeDiffPane(host);
            new Scene(pane.view(), 480, 640);
            assertEquals(
                    List.of(),
                    AdeFolderPanesFxTest.visibleControls(pane.view()).stream()
                            .filter(c -> !c.equals("ListView"))
                            .toList(),
                    "no switch, no box, no Send");
            assertEquals(tr("ade.diff.noSession"), pane.placeholderText());

            SessionRecord record = SessionRecord.create("claude", dir.toString(), "x", 1L);
            pane.followChat(new AdePane.Context(new com.editora.session.TranscriptModel(), null, null, record));
            assertTrue(
                    pane.scopeBar().isVisible() && pane.sendButton().getParent().isVisible(), "a chat: its tools");
            assertEquals(tr("ade.diff.noFolder"), pane.placeholderText());

            pane.followChat(new AdePane.Context(new com.editora.session.TranscriptModel(), dir, null, record));
            assertEquals(tr("ade.diff.preview"), pane.placeholderText(), "a preview: open the session");

            pane.followChat(null);
            assertFalse(
                    pane.scopeBar().isVisible() || pane.sendButton().getParent().isVisible());
            assertEquals(tr("ade.diff.noSession"), pane.placeholderText());
        });
    }

    /** Reads the pane's scope again and waits for its rows to land. */
    private static void reload(AdeDiffPane pane) throws Exception {
        java.util.concurrent.atomic.AtomicBoolean landed = new java.util.concurrent.atomic.AtomicBoolean();
        javafx.collections.ListChangeListener<AdeDiffPane.Row> heard = c -> landed.set(true);
        FxTestSupport.runOnFx(() -> {
            pane.list().getItems().addListener(heard);
            pane.load();
        });
        FxTestSupport.awaitFxCondition(landed::get, "the reading landed");
        FxTestSupport.runOnFx(() -> pane.list().getItems().removeListener(heard));
    }

    /**
     * ADE review 2026-12-10, W12: every settle re-read and re-diffed every changed file, each through an FX round trip.
     * A file no window has open is read again only when its size or time moved.
     */
    @Test
    void aReadingReadsOnlyTheFilesThatChangedSinceTheLastOne() throws Exception {
        Path b = secondTurn();
        java.nio.file.attribute.FileTime old =
                java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis() - 60_000);
        Files.setLastModifiedTime(file, old);
        Files.setLastModifiedTime(b, old);
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(null));
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 3, "both files' hunks");
        assertEquals(2, FxTestSupport.callOnFx(pane::fileReads), "each file read once");

        reload(pane);
        assertEquals(2, FxTestSupport.callOnFx(pane::fileReads), "nothing moved: nothing read");
        assertEquals(3, FxTestSupport.callOnFx(() -> hunks(pane)), "and the same rows");

        Files.writeString(file, NOW.replace("one\n", "ONE\n"));
        Files.setLastModifiedTime(file, java.nio.file.attribute.FileTime.fromMillis(old.toMillis() + 1_000));
        reload(pane);
        assertEquals(3, FxTestSupport.callOnFx(pane::fileReads), "only the file that changed is read again");
        assertEquals(3, FxTestSupport.callOnFx(() -> hunks(pane)), "its new text compared");
        FxTestSupport.runOnFx(() -> {
            AdeDiffPane.HunkRow top = (AdeDiffPane.HunkRow) pane.rows().get(1);
            assertTrue(
                    top.hunk().newLines().contains("ONE\n"),
                    "the new text shows: " + top.hunk().newLines());
        });
    }

    /** M6 audit P8 (MENU-12): Undo Hunk, which puts lines back, reads as dangerous in the row menu; Keep does not. */
    @Test
    void undoHunkInTheRowMenuIsStyledAsDangerous() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeDiffPane pane = shownPane(null);
            java.util.Map<Object, Boolean> danger = new java.util.HashMap<>();
            for (javafx.scene.control.MenuItem row :
                    pane.list().getContextMenu().getItems()) {
                danger.put(
                        com.editora.editor.MenuChords.commandOf(row),
                        row.getStyleClass().contains("danger"));
            }
            assertEquals(Boolean.TRUE, danger.get(AdeDiffPane.UNDO_HUNK));
            assertEquals(Boolean.FALSE, danger.get(AdeDiffPane.KEEP_HUNK));
        });
    }

    /**
     * M6 Windows smoke W3 and audit P11 (TABS-22): a Git reading that takes a while (seconds on Windows) left the last
     * reading's "no change against its base" under a turn that had just changed a file. While a reading is under way
     * the empty list says so, and the Diff stripe button badges a spinner; both end when the rows show. A turn's end
     * starts the next reading's wait at once.
     */
    @Test
    void aReadingUnderWaySaysSoAndBadgesTheStripeButton() throws Exception {
        Files.createDirectories(dir.resolve(".git"));
        SessionRecord record =
                SessionRecord.create("claude", dir.toString(), "x", 1L).withWorktree(dir.toString(), "agent/x", "main");
        host.hold = true;
        AdePanes panes = FxTestSupport.callOnFx(() -> new AdePanes(new KeymapManager(), host));
        FxTestSupport.runOnFx(() -> {
            panes.stripe(pane -> {});
            panes.followChat(context(record));
            panes.show("diff");
            AdeDiffPane pane = (AdeDiffPane) panes.pane("diff");
            assertNotNull(pane);
            javafx.scene.control.ProgressIndicator badge = panes.badge("diff");
            assertNotNull(badge);
            assertNotNull(host.pending, "the Branch scope asked Git");
            assertTrue(badge.isVisible(), "the stripe badges the reading");
            assertEquals(tr("ade.diff.reading"), pane.placeholderText(), "not a stale \"no change\"");

            Consumer<GitChanges.Result> answer = host.pending;
            host.pending = null;
            answer.accept(new GitChanges.Result(List.of(), false, ""));
        });
        FxTestSupport.awaitFxCondition(
                () -> tr("ade.diff.branchClean").equals(((AdeDiffPane) panes.pane("diff")).placeholderText()),
                "the reading shows");
        FxTestSupport.runOnFx(() -> {
            AdeDiffPane pane = (AdeDiffPane) panes.pane("diff");
            javafx.scene.control.ProgressIndicator badge = panes.badge("diff");
            assertFalse(badge.isVisible(), "read: no badge");

            session.transcript().add(new TranscriptEvent.Busy(false)); // a turn ended: its files are read next
            assertTrue(badge.isVisible(), "the turn's end starts the wait");
            assertEquals(tr("ade.diff.reading"), pane.placeholderText());

            panes.show(null);
            assertFalse(badge.isVisible(), "a hidden pane has nothing under way");
        });
    }

    private static List<AdeDiffPane.FileRow> files(AdeDiffPane pane) {
        return pane.rows().stream()
                .filter(r -> r instanceof AdeDiffPane.FileRow)
                .map(r -> (AdeDiffPane.FileRow) r)
                .toList();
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

    /** A worktree chat in Git with one branch hunk, in a scene with the app's styles at the default pane width. */
    private AdeDiffPane styledWorktreePane() throws Exception {
        return styledWorktreePane(AdeWindowState.DEFAULT_PANE_WIDTH);
    }

    /** As {@link #styledWorktreePane()}, the pane {@code width} wide. */
    private AdeDiffPane styledWorktreePane(double width) throws Exception {
        return styledWorktreePane(width, "", false);
    }

    /** As {@link #styledWorktreePane(double)}, {@code more} added to the changed line; {@code wide}: review mode's. */
    private AdeDiffPane styledWorktreePane(double width, String more, boolean wide) throws Exception {
        return styledPane(width, wide, """
                        diff --git a/a.txt b/a.txt
                        --- a/a.txt
                        +++ b/a.txt
                        @@ -1,3 +1,3 @@
                         one
                        -two
                        +TWO%s
                         three
                        """.formatted(more), 1);
    }

    /** As {@link #styledWorktreePane(double)}, the branch's changes being {@code diff}, which has {@code count} hunks. */
    private AdeDiffPane styledPane(double width, boolean wide, String diff, int count) throws Exception {
        Files.createDirectories(dir.resolve(".git")); // every scope offered
        host.result = new GitChanges.Result(GitChanges.parse(diff), false, "");
        SessionRecord record =
                SessionRecord.create("claude", dir.toString(), "x", 1L).withWorktree(dir.toString(), "agent/x", "main");
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> {
            AdeDiffPane p = new AdeDiffPane(host, wide);
            Scene scene = new Scene(p.view(), width, 640);
            scene.getStylesheets()
                    .addAll(
                            AdeDiffPane.class
                                    .getResource("/com/editora/styles/ui-font.css")
                                    .toExternalForm(),
                            AdeDiffPane.class
                                    .getResource("/com/editora/styles/app.css")
                                    .toExternalForm(),
                            AdeDiffPane.class.getResource(AdeChrome.ADE_CSS).toExternalForm());
            p.followChat(context(record));
            return p;
        });
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == count, "the branch's hunks listed");
        return pane;
    }

    /** M6 smoke S4: at the default pane width the toolbar read "Last t…", "Since rev…", "Bra…", "Send Com…". */
    @Test
    void theToolbarIsDrawnWholeAtTheDefaultPaneWidth() throws Exception {
        AdeDiffPane pane = styledWorktreePane();
        FxTestSupport.runOnFx(() -> {
            pane.view().applyCss();
            pane.view().layout();
            List<Labeled> shown = new ArrayList<>();
            for (ReviewScope s : ReviewScope.values()) {
                shown.add(pane.scopeBar().segment(s));
            }
            shown.add(pane.sendButton());
            for (Labeled l : shown) {
                assertTrue(l.isVisible(), l.getText() + " shown");
                assertTrue(
                        l.getWidth() >= l.prefWidth(-1) - 0.5,
                        l.getText() + " is cut short: " + l.getWidth() + " < " + l.prefWidth(-1));
                Node at = l;
                double right = at.localToScene(at.getLayoutBounds()).getMaxX();
                assertTrue(right <= AdeWindowState.DEFAULT_PANE_WIDTH, l.getText() + " inside the pane: " + right);
            }
        });
    }

    /**
     * Linux re-check 2026-12-10 (N3): the split view holds the Diff pane at its minimum width, where the four scope
     * segments read "Last t…", "Since rev…", "Uncommit…", "Bra…" again. There the switch is one menu button that says
     * the scope shown and offers the others; at the default width the segments are back.
     */
    @Test
    void theScopeSwitchIsOneMenuButtonAtTheMinimumPaneWidth() throws Exception {
        AdeDiffPane pane = styledWorktreePane(AdeWindowState.MIN_PANE_WIDTH);
        FxTestSupport.runOnFx(() -> {
            pane.view().applyCss();
            pane.view().layout();
            ReviewScopeBar bar = pane.scopeBar();
            List<Labeled> shown = new ArrayList<>();
            for (Node n : bar.lookupAll(".review-scope-segment")) {
                if (n instanceof Labeled l && l.isVisible() && l.getParent().isVisible()) {
                    shown.add(l);
                }
            }
            shown.add(pane.sendButton());
            assertFalse(shown.isEmpty());
            for (Labeled l : shown) {
                assertTrue(
                        l.getWidth() >= l.prefWidth(-1) - 0.5,
                        l.getText() + " is cut short: " + l.getWidth() + " < " + l.prefWidth(-1));
                double right = l.localToScene(l.getLayoutBounds()).getMaxX();
                assertTrue(right <= AdeWindowState.MIN_PANE_WIDTH, l.getText() + " inside the pane: " + right);
            }
            assertTrue(bar.compact(), "one menu button in place of the segments");
            assertEquals(tr("review.scope.branch"), bar.narrowButton().getText(), "it says the scope shown");
            assertEquals(4, bar.narrowButton().getItems().size(), "and offers every scope");
            bar.narrowButton().getItems().get(2).fire(); // Uncommitted
            assertEquals(AdeDiffPane.Kind.UNCOMMITTED, pane.scope().kind());
            assertEquals(tr("review.scope.uncommitted"), bar.narrowButton().getText());
            assertEquals(ReviewScope.UNCOMMITTED, bar.selected());

            pane.view().resize(AdeWindowState.DEFAULT_PANE_WIDTH, 640);
            pane.view().layout();
            assertFalse(bar.compact(), "the segments again once they fit");
        });
    }

    /** M6 Pauta P3 (ACC-01): the sweep reaches the Diff pane's scope switch, Send, Refresh and its row marks. */
    @Test
    void everyControlOfTheDiffPaneHasAName() throws Exception {
        AdeDiffPane pane = styledWorktreePane();
        AccessibleNames names = new AccessibleNames();
        FxTestSupport.runOnFx(() -> names.scene(pane.view().getScene(), "the ADE Diff pane"));
        assertTrue(
                names.controls >= 9,
                "segments, Send, Refresh, the list, Mark as Reviewed, Keep, Undo: " + names.controls);
        assertEquals(Map.of(), names.unnamed(), "every control has an accessible name (ACC-01)");
    }

    @Test
    void theScopeSwitchShowsTheBranchUncommittedChangesEveryTurnOrOneTurn() throws Exception {
        Files.createDirectories(dir.resolve(".git")); // a folder in Git: the Uncommitted scope is offered
        secondTurn();
        SessionRecord record =
                SessionRecord.create("claude", dir.toString(), "x", 1L).withWorktree(dir.toString(), "agent/x", "main");
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(record));
        FxTestSupport.awaitFxCondition(() -> host.asked.contains(dir + "@main"), "the branch read first");
        FxTestSupport.runOnFx(() -> {
            ReviewScopeBar bar = pane.scopeBar();
            for (ReviewScope s : ReviewScope.values()) {
                assertTrue(bar.segment(s).isVisible() && !bar.segment(s).isDisabled(), s + " offered");
            }
            bar.segment(ReviewScope.UNCOMMITTED).fire();
            assertEquals(AdeDiffPane.Kind.UNCOMMITTED, pane.scope().kind());
            assertTrue(bar.segment(ReviewScope.UNCOMMITTED).isSelected(), "the segment stays selected");
            assertTrue(host.asked.contains(dir + "@HEAD!"), "the folder against its last commit");
            bar.segment(ReviewScope.SINCE_REVIEW).fire();
            assertEquals(AdeDiffPane.Kind.AGENT, pane.scope().kind());
            assertTrue(!pane.turnBox().isVisible());
        });
        FxTestSupport.awaitFxCondition(() -> files(pane).size() == 2, "every turn's files");
        FxTestSupport.runOnFx(() -> {
            pane.scopeBar().segment(ReviewScope.LAST_TURN).fire();
            assertEquals(AdeDiffPane.Kind.TURN, pane.scope().kind());
            assertEquals(2, pane.scope().turn(), "the last turn");
            assertTrue(pane.turnBox().isVisible(), "two turns: the box picks one");
            assertEquals(2, pane.turnBox().getItems().size());
        });
        FxTestSupport.awaitFxCondition(
                () -> files(pane).size() == 1 && files(pane).get(0).name().equals("b.txt"), "turn 2 wrote b.txt");
        FxTestSupport.runOnFx(
                () -> pane.turnBox().setValue(pane.turnBox().getItems().get(1)));
        FxTestSupport.awaitFxCondition(
                () -> files(pane).size() == 1 && files(pane).get(0).name().equals("a.txt"), "turn 1 wrote a.txt");
        FxTestSupport.runOnFx(() -> {
            assertEquals(1, pane.scope().turn());
            pane.scopeBar().segment(ReviewScope.LAST_TURN).fire();
            assertEquals(1, pane.scope().turn(), "Last turn again keeps the turn picked");
            pane.review(null);
            assertTrue(pane.scopeBar().segment(ReviewScope.SINCE_REVIEW).isSelected(), "a review moves the switch");
        });
    }

    @Test
    void rMarksAFileReviewedInTheRecordAndAChangeMakesItUnreviewed() throws Exception {
        host.record = SessionRecord.create("claude", dir.toString(), "x", 1L);
        SessionRecord shown = host.record;
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(shown));
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 2, "the hunks listed");
        FxTestSupport.runOnFx(() -> {
            pane.list().getSelectionModel().select(1); // a hunk: R marks its file
            press(pane, KeyCode.R, false);
            AdeDiffPane.FileRow head = files(pane).get(0);
            assertTrue(head.reviewed());
            assertEquals(0, hunks(pane), "its hunks fold away");
            assertEquals(Map.of("a.txt", AdeReviewed.fingerprint(NOW)), host.record.reviewedFiles(), "in the record");
            assertEquals(tr("ade.diff.markedReviewed", "a.txt"), host.said);
            assertEquals(tr("ade.diff.summaryAllReviewed", 1), AdeDiffPane.summaryOf(pane.rows()));
            assertEquals(tr("ade.diff.fileSpokenReviewed", "a.txt", 2, 1), AdeDiffPane.spoken(head));
        });
        FxTestSupport.runOnFx(
                () -> pane.scopeBar().segment(ReviewScope.LAST_TURN).fire());
        FxTestSupport.awaitFxCondition(
                () -> pane.scope().kind() == AdeDiffPane.Kind.TURN && pane.readings() > 2 && hunks(pane) == 0,
                "reviewed in every scope");
        FxTestSupport.runOnFx(() -> assertTrue(files(pane).get(0).reviewed()));

        Files.writeString(file, NOW + "ten\n"); // changed again
        FxTestSupport.runOnFx(pane::load);
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 2, "changed again: its hunks are back");
        FxTestSupport.runOnFx(() -> {
            assertTrue(!files(pane).get(0).reviewed(), "no longer reviewed");
            assertEquals(Map.of(), host.record.reviewedFiles(), "the stale mark is dropped from the record");
            pane.list().getSelectionModel().select(0);
            press(pane, KeyCode.R, false);
            assertTrue(files(pane).get(0).reviewed());
            press(pane, KeyCode.R, false);
            assertTrue(!files(pane).get(0).reviewed(), "R again: to review again");
            assertEquals(Map.of(), host.record.reviewedFiles());
            assertEquals(tr("ade.diff.unmarkedReviewed", "a.txt"), host.said);
            pane.list().getSelectionModel().clearSelection();
            press(pane, KeyCode.R, false);
            assertEquals(tr("ade.diff.noFile"), host.said, "nothing selected: it says so");
        });
    }

    @Test
    void aFileMarkedInTheRecordShowsReviewedWhenTheChatIsShownAgain() throws Exception {
        SessionRecord record = SessionRecord.create("claude", dir.toString(), "x", 1L)
                .withReviewedFiles(Map.of("a.txt", AdeReviewed.fingerprint(NOW)));
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(record));
        FxTestSupport.awaitFxCondition(() -> files(pane).size() == 1, "the file listed");
        FxTestSupport.runOnFx(() -> {
            assertTrue(files(pane).get(0).reviewed());
            assertEquals(0, hunks(pane));
            com.editora.command.CommandRegistry registry = new com.editora.command.CommandRegistry();
            AdeDiffPane.register(registry, () -> pane);
            pane.list().getSelectionModel().select(0);
            registry.run(AdeDiffPane.MARK_REVIEWED);
            assertTrue(!files(pane).get(0).reviewed(), "the command does what R does");
        });
    }

    private long clock = 500;

    private List<ReviewThread> comment(List<ReviewThread> all, int line, String body) {
        return new ReviewThreads(() -> clock++)
                .start(
                        all,
                        ReviewThreads.Start.onFile("a.txt", ReviewAnchors.capture(NOW, line, line)),
                        ReviewAuthor.user(),
                        body,
                        null);
    }

    @Test
    void sSendsEveryOpenCommentAsOnePromptAndMarksThemSentNotResolved() throws Exception {
        host.root = dir;
        List<ReviewThread> two = comment(comment(List.of(), 8, "why nine?"), 1, "TWO is loud");
        host.threads = two;
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(null));
        FxTestSupport.awaitFxCondition(() -> pane.waitingComments() == 2, "two comments wait");
        FxTestSupport.runOnFx(() -> {
            assertEquals(tr("ade.diff.sendCount", 2), pane.sendButton().getText());
            assertEquals(tr("ade.diff.sendSpoken", 2), pane.sendButton().getAccessibleText());
            press(pane, KeyCode.S, false);
        });
        FxTestSupport.awaitFxCondition(() -> host.prompts.size() == 1, "sent as one prompt");
        String prompt = host.prompts.get(0);
        assertTrue(prompt.contains("\n# a.txt\n"), prompt);
        assertTrue(prompt.indexOf("## Line 2 (comment 1 of 2)") < prompt.indexOf("## Line 9 (comment 2 of 2)"), prompt);
        assertTrue(prompt.indexOf("TWO is loud") < prompt.indexOf("why nine?"), "by line");
        FxTestSupport.awaitFxCondition(() -> pane.waitingComments() == 0, "marked sent");
        FxTestSupport.runOnFx(() -> {
            assertEquals(tr("ade.diff.commentsSent", 2), host.said);
            assertTrue(pane.sendButton().isDisabled());
            assertTrue(host.threads.stream().allMatch(ReviewThread::open), "sent, not resolved");
            press(pane, KeyCode.S, false);
            assertEquals(tr("ade.diff.noComments"), host.said, "nothing left to send");
        });

        // A reply makes a thread wait again; a send the window refuses marks nothing.
        host.threads =
                new ReviewThreads(() -> clock++).reply(two, two.get(0).id(), ReviewAuthor.user(), "still?", null);
        host.accept = false;
        FxTestSupport.runOnFx(pane::load);
        FxTestSupport.awaitFxCondition(() -> pane.waitingComments() == 1, "the changed thread waits again");
        FxTestSupport.runOnFx(() -> press(pane, KeyCode.S, false));
        FxTestSupport.awaitFxCondition(() -> host.refused == 1, "the window refused it");
        FxTestSupport.runOnFx(pane::load);
        FxTestSupport.awaitFxCondition(() -> pane.waitingComments() == 1, "still waiting");
        assertEquals(1, host.prompts.size());
    }

    private static final String FINDING =
            "The quantity is parsed twice, and the second reading does not strip the spaces"
                    + " around it, so a padded number still falls back to seven. Parse it once and keep the result.";

    /** An agent's finding on line 2 of a.txt, whose hunk holds a line far wider than the pane. */
    private AdeDiffPane paneWithAFindingUnderALongLine(double width, boolean wide) throws Exception {
        host.root = dir;
        host.threads = new ReviewThreads(() -> clock++)
                .start(
                        List.of(),
                        new ReviewThreads.Start(
                                "a.txt",
                                ReviewThread.Side.NEW,
                                null,
                                ReviewAnchors.capture(NOW, 1, 1),
                                ReviewThread.Severity.IMPORTANT,
                                "correctness"),
                        ReviewAuthor.agent("Claude"),
                        FINDING,
                        null);
        AdeDiffPane pane = styledWorktreePane(width, " and a long tail".repeat(40), wide);
        FxTestSupport.awaitFxCondition(
                () -> {
                    layOut(pane);
                    return pane.list().lookup(".ade-review-comment") != null;
                },
                "the finding is under its line");
        return pane;
    }

    private static void layOut(AdeDiffPane pane) {
        pane.view().applyCss();
        pane.view().layout();
    }

    private static ScrollBar sideways(AdeDiffPane pane) {
        for (Node n : pane.list().lookupAll(".scroll-bar")) {
            if (n instanceof ScrollBar b && b.getOrientation() == javafx.geometry.Orientation.HORIZONTAL) {
                return b;
            }
        }
        throw new AssertionError("no horizontal scroll bar");
    }

    /** {@code n} lies between the list's left and right edges, and is drawn at its whole preferred width. */
    private static void assertInView(AdeDiffPane pane, Node n, String what) {
        javafx.geometry.Bounds at = pane.list().sceneToLocal(n.localToScene(n.getLayoutBounds()));
        assertTrue(
                at.getMinX() >= 0 && at.getMaxX() <= pane.list().getWidth() + 0.5,
                what + " in view: " + at.getMinX() + " to " + at.getMaxX() + " of "
                        + pane.list().getWidth());
    }

    /** The finding's card: its buttons whole and in view, its text wrapped in view, nothing under its foot. */
    private static void assertFindingInView(AdeDiffPane pane, String when) {
        Region card = (Region) pane.list().lookup(".ade-review-comment");
        assertInView(pane, card, when + ": the card");
        for (String style : List.of(".ade-review-comment-fix", ".ade-review-comment-dismiss")) {
            Labeled button = (Labeled) card.lookup(style);
            assertInView(pane, button, when + ": " + button.getText());
            assertTrue(button.getWidth() >= button.prefWidth(-1) - 0.5, when + ": " + button.getText() + " whole");
        }
        Labeled body = (Labeled) card.lookup(".ade-review-comment-body");
        assertInView(pane, body, when + ": the text");
        assertTrue(
                body.getHeight() >= body.prefHeight(body.getWidth()) - 0.5,
                when + ": every line of the text is drawn: " + body.getHeight() + " < "
                        + body.prefHeight(body.getWidth()));
        Region holder = (Region) card.getParent();
        assertEquals(card.getHeight(), holder.getHeight(), 1, when + ": the row is as tall as the card");
    }

    /**
     * 0.32.0 screenshots, 2026-12-25: a finding's Fix and Dismiss sat at the right end of the hunk's longest line, off
     * the pane, and its text ran off with them. The card is the visible width, and stays while the code scrolls.
     */
    @Test
    void aFindingUnderALongLineKeepsItsTextAndButtonsInView() throws Exception {
        for (boolean wide : List.of(false, true)) {
            AdeDiffPane pane = paneWithAFindingUnderALongLine(AdeWindowState.DEFAULT_PANE_WIDTH, wide);
            String which = wide ? "review mode" : "the pane";
            FxTestSupport.runOnFx(() -> {
                layOut(pane);
                assertFindingInView(pane, which);
                ScrollBar bar = sideways(pane);
                assertTrue(bar.isVisible() && bar.getMax() > 0, "the code scrolls sideways");
                bar.setValue(bar.getMax() / 2);
                layOut(pane);
                assertFindingInView(pane, which + ", scrolled half way");
                bar.setValue(bar.getMax());
                layOut(pane);
                assertFindingInView(pane, which + ", scrolled to the end");
                pane.list().refresh(); // a row redrawn while scrolled
                layOut(pane);
                assertFindingInView(pane, which + ", redrawn");
            });
            for (double width : List.of(AdeWindowState.MIN_PANE_WIDTH, 900.0)) {
                FxTestSupport.runOnFx(() -> pane.view().resize(width, 640));
                FxTestSupport.runOnFx(() -> {
                    layOut(pane);
                    assertFindingInView(pane, which + " at " + width);
                });
            }
        }
    }

    /** Review mode's comment field is as wide as what shows, not as the hunk's longest line. */
    @Test
    void theCommentFieldUnderALongLineStaysInView() throws Exception {
        AdeDiffPane pane = paneWithAFindingUnderALongLine(700, true);
        FxTestSupport.runOnFx(() -> {
            pane.openComment(file, 2);
            layOut(pane);
            ScrollBar bar = sideways(pane);
            for (double at : List.of(0.0, bar.getMax())) {
                bar.setValue(at);
                layOut(pane);
                assertInView(pane, pane.list().lookup(".ade-review-comment-field"), "the field at " + at);
                assertInView(pane, pane.list().lookup(".ade-review-comment-add"), "Comment at " + at);
            }
        });
    }

    private static final String LONG_PATH =
            "modules/shelf/src/main/java/com/example/shelf/inventory/reports/Shelf.java";

    /** Two hunks of {@code path}: the first with a line far wider than any pane, the second short. */
    private static String aLongAndAShortHunk(String path) {
        return """
                diff --git a/%1$s b/%1$s
                --- a/%1$s
                +++ b/%1$s
                @@ -1,3 +1,3 @@
                 one
                -two
                +TWO%2$s
                 three
                @@ -6,3 +6,3 @@
                 six
                -seven
                +SEVEN
                 eight
                """.formatted(path, " and a long tail".repeat(40));
    }

    /** The buttons that show in the rows of the kind {@code row}. */
    private static List<Labeled> rowButtons(AdeDiffPane pane, Class<?> row) {
        List<Labeled> out = new ArrayList<>();
        for (Node n : pane.list().lookupAll(".list-cell")) {
            if (n instanceof javafx.scene.control.ListCell<?> cell
                    && cell.isVisible()
                    && row.isInstance(cell.getItem())) {
                for (Node b : cell.lookupAll(".button")) {
                    if (b.isVisible()) {
                        out.add((Labeled) b);
                    }
                }
            }
        }
        return out;
    }

    private static List<String> texts(List<Labeled> labels) {
        return labels.stream().map(Labeled::getText).sorted().toList();
    }

    private static void assertWhole(Labeled l, String what) {
        assertTrue(
                l.getWidth() >= l.prefWidth(-1) - 0.5,
                what + " is cut short: " + l.getWidth() + " < " + l.prefWidth(-1));
    }

    /** Every button of the file rows and hunk heads is in view and whole, and so is where each hunk is. */
    private static void assertHeadsInView(AdeDiffPane pane, List<String> file, List<String> hunk, String when) {
        List<Labeled> ofFile = rowButtons(pane, AdeDiffPane.FileRow.class);
        List<Labeled> ofHunk = rowButtons(pane, AdeDiffPane.HunkRow.class);
        // The arrow that folds the file, before its name: a glyph with no text, on every file row that has hunks.
        List<Labeled> arrows = ofFile.stream()
                .filter(b -> b.getStyleClass().contains("ade-diff-fold"))
                .toList();
        assertEquals(1, arrows.size(), when + ": the arrow that folds the file");
        assertInView(pane, arrows.getFirst(), when + ": the arrow");
        assertWhole(arrows.getFirst(), when + ": the arrow");
        ofFile.removeAll(arrows);
        assertEquals(file, texts(ofFile), when + ": the file row's buttons");
        assertEquals(hunk, texts(ofHunk), when + ": the hunks' buttons");
        List<Labeled> all = new ArrayList<>(ofFile);
        all.addAll(ofHunk);
        for (Labeled b : all) {
            assertInView(pane, b, when + ": " + b.getText());
            // At the least width four buttons do not fit even on a line of their own: the longest is cut, not pushed
            // out.
            if (!b.getText().equals(tr("ade.diff.markReviewed"))
                    || pane.list().getWidth() > AdeWindowState.MIN_PANE_WIDTH) {
                assertWhole(b, when + ": " + b.getText());
            }
        }
        for (Node n : pane.list().lookupAll(".ade-diff-hunk-line")) {
            assertInView(pane, n, when + ": the hunk's line number");
            assertWhole((Labeled) n, when + ": the hunk's line number");
        }
        Labeled name = (Labeled) pane.list().lookup(".ade-diff-file");
        assertInView(pane, name, when + ": the file's name");
        assertTrue(name.getWidth() > 20, when + ": some of the file's name shows: " + name.getWidth());
    }

    private static List<String> sorted(String... keys) {
        return java.util.Arrays.stream(keys)
                .map(com.editora.i18n.Messages::tr)
                .sorted()
                .toList();
    }

    /**
     * 0.32.0 screenshots, 2026-12-25: Keep, Undo and Comment on a hunk's head, and Keep, Undo, History and Mark as
     * Reviewed on a file's row, sat at the right end of the longest line shown, off the pane.
     */
    @Test
    void theButtonsOfHunksAndFilesStayInViewUnderALongLine() throws Exception {
        for (boolean wide : List.of(false, true)) {
            AdeDiffPane pane = styledPane(AdeWindowState.DEFAULT_PANE_WIDTH, wide, aLongAndAShortHunk("a.txt"), 2);
            String which = wide ? "review mode" : "the pane";
            List<String> file = sorted("ade.diff.keep", "ade.diff.undo", "ade.diff.history", "ade.diff.markReviewed");
            List<String> hunk = wide
                    ? sorted(
                            "ade.diff.keep",
                            "ade.diff.undo",
                            "ade.review.comment.button",
                            "ade.diff.keep",
                            "ade.diff.undo",
                            "ade.review.comment.button")
                    : sorted("ade.diff.keep", "ade.diff.undo", "ade.diff.keep", "ade.diff.undo");
            for (double width : List.of(AdeWindowState.DEFAULT_PANE_WIDTH, AdeWindowState.MIN_PANE_WIDTH, 900.0)) {
                FxTestSupport.runOnFx(() -> pane.view().resize(width, 640));
                FxTestSupport.runOnFx(() -> {
                    layOut(pane);
                    ScrollBar bar = sideways(pane);
                    assertTrue(bar.isVisible() && bar.getMax() > 0, "the code scrolls sideways");
                    for (double at : List.of(0.0, bar.getMax() / 2, bar.getMax())) {
                        bar.setValue(at);
                        layOut(pane);
                        assertHeadsInView(pane, file, hunk, which + ", " + width + " wide, scrolled to " + at);
                    }
                    pane.list().refresh(); // rows redrawn while scrolled
                    layOut(pane);
                    assertHeadsInView(pane, file, hunk, which + ", " + width + " wide, redrawn");
                    bar.setValue(0);
                });
            }
        }
    }

    /** A deep path is cut before any of its row's buttons is, with and without a long line below it. */
    @Test
    void aLongFilePathIsCutBeforeItsButtons() throws Exception {
        AdeDiffPane pane = styledPane(AdeWindowState.DEFAULT_PANE_WIDTH, false, aLongAndAShortHunk(LONG_PATH), 2);
        FxTestSupport.runOnFx(() -> {
            layOut(pane);
            Labeled name = (Labeled) pane.list().lookup(".ade-diff-file");
            assertTrue(name.getWidth() < name.prefWidth(-1), "the path does not fit, so it is cut");
            assertHeadsInView(
                    pane,
                    sorted("ade.diff.keep", "ade.diff.undo", "ade.diff.markReviewed"),
                    sorted("ade.diff.keep", "ade.diff.undo", "ade.diff.keep", "ade.diff.undo"),
                    "a long path");
            for (String count : List.of(".agent-diff-added", ".agent-diff-removed")) {
                assertWhole((Labeled) pane.list().lookup(count), count);
            }
        });
    }

    /** A kept hunk, folded to its head, under a long line: Kept, Unkeep and Undo in view; the selected one is ringed. */
    @Test
    void aFoldedHunksHeadStaysInViewUnderALongLine() throws Exception {
        AdeDiffPane pane = styledPane(AdeWindowState.DEFAULT_PANE_WIDTH, false, aLongAndAShortHunk("a.txt"), 2);
        FxTestSupport.runOnFx(() -> {
            pane.list().getSelectionModel().select(2);
            press(pane, KeyCode.K, false);
            layOut(pane);
            assertTrue(((AdeDiffPane.HunkRow) pane.rows().get(2)).kept(), "folded as kept");
            ScrollBar bar = sideways(pane);
            for (double at : List.of(0.0, bar.getMax())) {
                bar.setValue(at);
                layOut(pane);
                assertHeadsInView(
                        pane,
                        sorted("ade.diff.keep", "ade.diff.undo", "ade.diff.history", "ade.diff.markReviewed"),
                        sorted("ade.diff.keep", "ade.diff.undo", "ade.diff.unkeep", "ade.diff.undo"),
                        "folded, scrolled to " + at);
                Labeled kept = (Labeled) pane.list().lookup(".ade-diff-kept");
                assertInView(pane, kept, "Kept at " + at);
                assertWhole(kept, "Kept at " + at);
            }
        });
    }

    /** A commit's rows have no buttons but the arrow that folds a file; its file names and line numbers stay in view while the code scrolls. */
    @Test
    void aCommitsHeadsStayInViewAndHaveNoButtons() throws Exception {
        AdeDiffPane pane = styledPane(900, true, aLongAndAShortHunk("a.txt"), 2);
        FxTestSupport.runOnFx(() -> pane.reviewCommit(dir, "1a2b3c4d", "1a2b3c4", "Shout"));
        FxTestSupport.awaitFxCondition(
                () -> pane.scope().kind() == AdeDiffPane.Kind.COMMIT && hunks(pane) == 2, "the commit's hunks listed");
        FxTestSupport.runOnFx(() -> {
            layOut(pane);
            ScrollBar bar = sideways(pane);
            for (double at : List.of(0.0, bar.getMax())) {
                bar.setValue(at);
                layOut(pane);
                assertHeadsInView(pane, List.of(), List.of(), "a commit, scrolled to " + at);
            }
        });
    }

    /** The window's side, as the pane sees it. FX thread. */
    private static final class FakeHost implements AdeDiffPane.Host, AdeWindow.Echo {
        @Nullable
        OverlayHost overlay;

        @Override
        public @Nullable OverlayHost overlayHost() {
            return overlay;
        }

        @Nullable
        SessionRecord record;

        @Nullable
        Path root;

        List<ReviewThread> threads = List.of();
        final List<String> prompts = new ArrayList<>();
        boolean accept = true;
        int refused;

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
            if (!accept) {
                refused++;
                return false;
            }
            prompts.add(prompt);
            return true;
        }

        final List<String> opened = new ArrayList<>();
        final List<String> asked = new ArrayList<>();
        final List<GitService.ChangesBase> bases = new ArrayList<>();
        GitChanges.Result result = new GitChanges.Result(List.of(), false, "");

        @Nullable
        String said;

        @Nullable
        String actionText;

        @Nullable
        Runnable action;

        @Override
        public void openInIde(Path file, int line) {
            opened.add(file + ":" + line);
        }

        /** Set: a reading waits in {@link #pending} until the test answers it (a slow Git, as on Windows). */
        boolean hold;

        @Nullable
        Consumer<GitChanges.Result> pending;

        @Override
        public void changes(Path folder, GitService.ChangesBase base, Consumer<GitChanges.Result> done) {
            asked.add(folder + "@" + base.ref() + (base.sinceFork() ? "" : "!"));
            bases.add(base);
            if (hold) {
                pending = done;
                return;
            }
            done.accept(result);
        }

        @Override
        public void commitChanges(Path folder, String commit, Consumer<GitChanges.Result> done) {
            done.accept(result);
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
        public void sayWithAction(String text, String actionLabel, Runnable run) {
            said = text;
            actionText = actionLabel;
            action = run;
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
