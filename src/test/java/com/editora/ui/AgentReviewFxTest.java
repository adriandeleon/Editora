package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.StackPane;

import com.editora.config.Settings;
import com.editora.editor.EditorBuffer;
import org.junit.jupiter.api.BeforeAll;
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
 * An agent's edit shows as amber marks in the gutter where the file differs from what you last reviewed; Keep takes
 * a change into the review, Undo puts its old lines back as one undoable edit.
 */
@Tag("fx")
@org.junit.jupiter.api.extension.ExtendWith(OffFxInPlace.class)
class AgentReviewFxTest {

    @TempDir
    Path dir;

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static final class Host extends CoordinatorHostStub {
        final Settings settings = new Settings();
        final List<EditorBuffer> buffers = new ArrayList<>();
        final List<String> statuses = new ArrayList<>();
        final OverlayHost overlay = new OverlayHost();
        EditorBuffer active;

        @Override
        public Settings settings() {
            return settings;
        }

        @Override
        public void forEachBuffer(Consumer<EditorBuffer> action) {
            buffers.forEach(action);
        }

        @Override
        public EditorBuffer activeBuffer() {
            return active;
        }

        @Override
        public boolean isLocalBuffer(EditorBuffer buffer) {
            return true;
        }

        @Override
        public void setStatus(String message) {
            statuses.add(message);
        }

        @Override
        public OverlayHost overlayHost() {
            return overlay;
        }

        String lastStatus() {
            return statuses.isEmpty() ? "" : statuses.get(statuses.size() - 1);
        }
    }

    private final Host host = new Host();
    private final AgentChangeSets changes = new AgentChangeSets(System::currentTimeMillis);
    private final List<Path> revealed = new ArrayList<>();
    private final List<Path> opened = new ArrayList<>();
    private final List<java.util.Set<Path>> published = new ArrayList<>();
    private final List<EditorBuffer> flips = new ArrayList<>();
    private int reviews;
    private StackPane overlayRoot;
    private final AgentReviewCoordinator review =
            new AgentReviewCoordinator(host, changes, new AgentReviewCoordinator.Ops() {
                @Override
                public void openReview() {
                    reviews++;
                }

                @Override
                public void revealInProject(Path file) {
                    revealed.add(file);
                }

                @Override
                public void openFile(Path file) {
                    opened.add(file);
                }

                @Override
                public void pendingChanged(java.util.Set<Path> files, List<EditorBuffer> flipped) {
                    published.add(files);
                    flips.addAll(flipped);
                }
            });

    /** An open buffer of {@code name} that an agent turn changed from {@code before} to {@code after}. */
    private EditorBuffer agentEdited(String name, String before, String after) throws Exception {
        Path file = Files.writeString(dir.resolve(name), after);
        EditorBuffer[] out = new EditorBuffer[1];
        FxTestSupport.runOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setContent(after);
            b.setPath(file);
            StackPane root = new StackPane(b.getNode());
            new Scene(root, 600, 400);
            host.overlay.install(root);
            overlayRoot = root;
            host.buffers.add(b);
            host.active = b;
            out[0] = b;
        });
        changes.beginTurn("Editora Agent");
        changes.beforeAgentWrite(file, before, false);
        changes.endTurn();
        FxTestSupport.drainFx(); // the change sets' listener asks for a refresh on the FX thread
        return out[0];
    }

    @Test
    void anAgentEditIsMarkedWhereTheFileDiffersFromWhatYouReviewed() throws Exception {
        EditorBuffer b = agentEdited("A.java", "a\nb\nc\nd\n", "a\nB\nc\nd\ne\n");
        FxTestSupport.runOnFx(() -> {
            assertEquals(2, b.agentChanges().size(), b.agentChanges().toString());
            assertNull(b.agentChangeClassAt(0));
            assertEquals("agent-change", b.agentChangeClassAt(1));
            assertEquals("agent-change", b.agentChangeClassAt(4));
            Node row = b.getArea().getParagraphGraphicFactory().apply(1);
            assertNotNull(((Parent) row).lookup(".agent-change-bar.agent-change"), "the gutter shows it");
            Node plain = b.getArea().getParagraphGraphicFactory().apply(0);
            assertNotNull(((Parent) plain).lookup(".agent-change-bar"), "the slot is reserved on every row");
        });
    }

    @Test
    void keepTakesAChangeIntoTheReviewAndLeavesTheText() throws Exception {
        EditorBuffer b = agentEdited("B.java", "a\nb\nc\n", "a\nB\nc\nD\n");
        FxTestSupport.runOnFx(() -> review.keep(b, 1));
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> {
            assertEquals("a\nB\nc\nD\n", b.getContent(), "the text stays");
            assertEquals(1, b.agentChanges().size(), "the other change is still to review");
            assertNull(b.agentChangeClassAt(1));
            assertEquals(tr("status.agent.review.kept"), host.lastStatus());
            review.keepFile();
        });
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> {
            assertTrue(b.agentChanges().isEmpty());
            Node row = b.getArea().getParagraphGraphicFactory().apply(0);
            assertNull(((Parent) row).lookup(".agent-change-bar"), "nothing left to review: no slot");
        });
    }

    @Test
    void undoPutsTheOldLinesBackAsOneUndoableEdit() throws Exception {
        EditorBuffer b = agentEdited("C.java", "x\ny\nz\n", "x\nY1\nY2\nz\n");
        FxTestSupport.runOnFx(() -> {
            review.undo(b, 2);
            assertEquals("x\ny\nz\n", b.getContent());
            review.refreshAll();
            assertTrue(b.agentChanges().isEmpty(), "back as reviewed: no marks");
            b.getArea().undo();
            assertEquals("x\nY1\nY2\nz\n", b.getContent(), "Undo brings the agent's lines back");
            review.refreshAll();
            assertEquals(1, b.agentChanges().size());
        });
    }

    @Test
    void undoRightAfterTypingAboveAChangeLeavesTheTextAndAsksAgain() throws Exception {
        // AGENTUI-6: the marks are worked out 150 ms after typing; Undo before then replaced the lines the change had
        // been on, not the change.
        EditorBuffer b = agentEdited("S.java", "x\ny\nz\n", "x\nY1\nY2\nz\n");
        FxTestSupport.runOnFx(() -> {
            b.getArea().insertText(0, "a\n"); // the first edit after a pause is worked out at once: lines 2-3
            assertEquals(2, b.agentChanges().getLast().line());
            b.getArea().insertText(0, "b\n"); // the next waits for the throttle: now on 3-4, still marked on 2-3
            review.undo(b, 2);
            assertEquals("b\na\nx\nY1\nY2\nz\n", b.getContent(), "nothing replaced while the marks are stale");
            assertEquals(tr("status.agent.review.stale"), host.lastStatus());
            assertEquals(3, b.agentChanges().getLast().line(), "worked out again where it is now");
            b.getArea().insertText(0, "c\n"); // stale again: on 4-5, marked on 3-4
            int marks = b.agentChanges().size();
            review.keep(b, 3);
            assertEquals(tr("status.agent.review.stale"), host.lastStatus(), "Keep waits for the marks too");
            assertEquals(marks, b.agentChanges().size(), "nothing was kept");
            assertEquals(4, b.agentChanges().getLast().line());
            review.undo(b, 4);
            assertEquals("c\nb\na\nx\ny\nz\n", b.getContent());
        });
    }

    @Test
    void undoOfAChangeStartingAboveANarrowedRegionAsksToWiden() throws Exception {
        // AGENTUI-5: the change on lines 1-3, the region from line 2: Undo put all three old lines in place of the
        // region's first line, and left line 1 as the agent wrote it.
        EditorBuffer b = agentEdited("N.java", "a\nb\nc\nd\ne\nf\n", "a\nB\nC\nD\ne\nf\n");
        FxTestSupport.runOnFx(() -> {
            assertTrue(b.narrowTo(4, b.getContent().length()));
            assertEquals(2, b.narrowFirstLine());
            review.refreshAll();
        });
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> {
            assertNotNull(b.agentChangeAt(0), "the region's first line is marked");
            review.undo(b, 0);
            assertEquals("a\nB\nC\nD\ne\nf\n", b.getContent(), "nothing replaced");
            assertEquals(tr("status.agent.review.widenFirstOne"), host.lastStatus());
            b.widen();
            review.undo(b, 2);
            assertEquals("a\nb\nc\nd\ne\nf\n", b.getContent(), "widened, the whole change is undone");
        });
    }

    @Test
    void undoAllPutsTheFileBackAndACreatedFileIsShownForItsDelete() throws Exception {
        EditorBuffer b = agentEdited("D.java", "keep\nme\n", "changed\nme\nmore\n");
        FxTestSupport.runOnFx(() -> {
            review.undoFile();
            assertEquals("keep\nme\n", b.getContent());
        });
        EditorBuffer created = agentEdited("New.java", null, "class New {}\n");
        FxTestSupport.runOnFx(() -> {
            assertEquals(1, created.agentChanges().size());
            review.undoFile();
            assertEquals("class New {}\n", created.getContent(), "a created file is not emptied");
            assertEquals(List.of(created.getPath()), revealed);
            assertEquals(tr("status.agent.review.createdFile", created.getTitle()), host.lastStatus());
        });
    }

    @Test
    void theCaretStepsThroughTheChangesAndTheCardKeepsOrUndoes() throws Exception {
        EditorBuffer b = agentEdited("E.java", "1\n2\n3\n4\n5\n", "1\nTWO\n3\n4\nFIVE\n");
        FxTestSupport.runOnFx(() -> {
            b.getArea().moveTo(0, 0);
            review.stepChange(true);
            assertEquals(1, b.getArea().getCurrentParagraph());
            review.stepChange(true);
            assertEquals(4, b.getArea().getCurrentParagraph());
            review.stepChange(true);
            assertEquals(1, b.getArea().getCurrentParagraph(), "wraps round");
            review.stepChange(false);
            assertEquals(4, b.getArea().getCurrentParagraph());
            review.peekChange();
            GitHunkPopupProbe card = GitHunkPopupProbe.of(overlayRoot);
            assertNotNull(card.keep(), "the card shows, Keep first");
            assertEquals(tr("agent.review.keep"), card.keep().getText());
            card.keep().fire();
        });
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> assertEquals(1, b.agentChanges().size(), "FIVE kept, TWO left"));
    }

    @Test
    void withNothingToReviewTheCommandsSaySo() throws Exception {
        FxTestSupport.runOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setContent("plain\n");
            host.active = b;
            review.stepChange(true);
            assertEquals(tr("status.agent.review.none"), host.lastStatus());
            review.keepFile();
            assertEquals(tr("status.agent.review.none"), host.lastStatus());
            review.keepChange();
            assertEquals(tr("status.agent.review.noneHere"), host.lastStatus());
            review.undoChange();
            assertEquals(tr("status.agent.review.noneHere"), host.lastStatus());
            review.peekChange();
            assertEquals(tr("status.agent.review.noneHere"), host.lastStatus());
            assertFalse(review.tracks(b));
        });
    }

    @Test
    void theFilesToReviewArePublishedAsTheyComeAndGo() throws Exception {
        EditorBuffer b = agentEdited("F.java", "a\n", "A\n");
        FxTestSupport.runOnFx(() -> {
            assertEquals(java.util.Set.of(b.getPath()), published.get(published.size() - 1));
            assertTrue(flips.contains(b), "its tab is redrawn");
            review.keepFile();
        });
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> assertEquals(java.util.Set.of(), published.get(published.size() - 1)));
    }

    @Test
    void aClosedFileCountsWhenItsTextOnDiskIsNotTheReviewedOne() throws Exception {
        Path changed = Files.writeString(dir.resolve("Changed.java"), "new\r\n");
        Path same = Files.writeString(dir.resolve("Same.java"), "same\r\n");
        Path created = Files.writeString(dir.resolve("Created.java"), "x\n");
        Path gone = dir.resolve("Gone.java");
        java.util.Map<Path, String> baselines = new java.util.LinkedHashMap<>();
        baselines.put(changed, "old\n");
        baselines.put(same, "same\n");
        baselines.put(created, null);
        baselines.put(gone, "was here\n");
        assertEquals(java.util.Set.of(changed, created, gone), AgentReviewCoordinator.changedOnDisk(baselines));
    }

    @Test
    void reviewNextStepsInTheFileThenOpensTheNextFileWithChanges() throws Exception {
        EditorBuffer b = agentEdited("G.java", "1\n2\n", "1\nTWO\n");
        Path closed = Files.writeString(dir.resolve("Closed.java"), "after\n");
        changes.beginTurn("Editora Agent");
        changes.beforeAgentWrite(closed, "before\n", false);
        changes.endTurn();
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> {
            b.getArea().moveTo(0, 0);
            review.reviewNext();
            assertEquals(1, b.getArea().getCurrentParagraph(), "a change in this file first");
            assertTrue(opened.isEmpty());
            review.keepFile();
        });
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> {
            review.reviewNext();
            assertEquals(List.of(closed), opened, "then the next file that has some");
        });
        FxTestSupport.runOnFx(() -> review.keepFiles(List.of(closed)));
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> {
            assertEquals(tr("status.agent.review.keptFiles", 1), host.lastStatus());
            review.refreshAll();
        });
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> {
            review.reviewNext();
            assertEquals(tr("status.agent.review.nothing"), host.lastStatus());
        });
    }

    /**
     * Closes {@code b}'s tab: out of the open buffers and disposed. (The window also reports it to
     * {@link AgentReviewCoordinator#onBufferClosed}; the coordinator must not depend on that.)
     */
    private void close(EditorBuffer b) throws Exception {
        FxTestSupport.runOnFx(() -> {
            host.buffers.remove(b);
            if (host.active == b) {
                host.active = null;
            }
            overlayRoot.getChildren().clear();
            b.dispose();
        });
        FxTestSupport.drainFx();
    }

    /** Keep All of the turn summary on {@code file}, then the refresh it triggers. */
    private void keepAll(Path file) throws Exception {
        FxTestSupport.runOnFx(() -> review.keepFiles(List.of(file)));
        FxTestSupport.drainFx();
        FxTestSupport.drainFx();
    }

    @Test
    void aClosedBufferIsNoLongerCountedAfterKeepAll() throws Exception {
        // AGENTUI-1: save, close the tab, Keep All: the status bar kept saying "1 file with agent changes to review".
        EditorBuffer b = agentEdited("Pricing.java", "a\n", "A\n");
        Path file = b.getPath();
        FxTestSupport.runOnFx(() -> assertEquals(java.util.Set.of(file), review.pendingFiles()));
        close(b);
        keepAll(file);
        FxTestSupport.runOnFx(() -> {
            assertEquals(java.util.Set.of(), review.pendingFiles(), "nothing left to review");
            assertEquals(java.util.Set.of(), published.get(published.size() - 1), "the status bar clears");
            assertFalse(review.tracks(b), "the closed buffer is not followed any more");
        });
    }

    @Test
    void aClosedBufferIsNotKeptAlive() throws Exception {
        // AGENTUI-1: the settle action held the buffer, the WeakHashMap's key, so no closed buffer was ever freed.
        java.lang.ref.ReferenceQueue<EditorBuffer> queue = new java.lang.ref.ReferenceQueue<>();
        java.lang.ref.WeakReference<EditorBuffer> ref = closedAgentBuffer(queue);
        // GC pressure until the reference is enqueued, waking as soon as it is (as BufferReleasedOnCloseFxTest).
        for (int attempt = 0; attempt < 40 && ref.get() != null; attempt++) {
            FxTestSupport.drainFx(); // a pending event can hold the last edge
            System.gc();
            queue.remove(150);
        }
        assertNull(ref.get(), "the closed buffer is garbage");
    }

    private java.lang.ref.WeakReference<EditorBuffer> closedAgentBuffer(
            java.lang.ref.ReferenceQueue<EditorBuffer> queue) throws Exception {
        EditorBuffer b = agentEdited("Leak.java", "a\n", "A\n");
        close(b);
        overlayRoot = null;
        keepAll(b.getPath());
        FxTestSupport.runOnFx(flips::clear); // the test's own record of redrawn tabs
        return new java.lang.ref.WeakReference<>(b, queue);
    }

    @Test
    void theTabHeaderAndTheStatusBarShowThem() throws Exception {
        EditorBuffer b = agentEdited("H.java", "a\n", "A\n");
        FxTestSupport.runOnFx(() -> {
            javafx.scene.control.Tab tab = new javafx.scene.control.Tab();
            new TabHeaders(() -> null, t -> false, t -> null).bufferHeader(tab, b, false);
            assertNotNull(tab.getGraphic().lookup(".tab-agent-change"), "an amber dot on the tab");
            assertEquals(tr("tab.agentChangesA11y", 1), tab.getGraphic().getAccessibleHelp());
            StatusBar bar = new StatusBar(() -> b, new com.editora.command.CommandRegistry(), () -> host.settings);
            assertEquals("", bar.agentReviewText());
            bar.setAgentReview(tr("statusbar.agent.review", 2));
            assertEquals(tr("statusbar.agent.review", 2), bar.agentReviewText());
            bar.setAgentReview(null);
            assertEquals("", bar.agentReviewText());
            int[] kept = {0};
            AgentTurnSummary summary = new AgentTurnSummary(1, () -> kept[0]++, () -> {}, () -> {}, l -> {});
            Button keepAll = (Button) summary.lookupAll(".button").iterator().next();
            assertEquals(tr("agent.summary.keepAll"), keepAll.getText());
            keepAll.fire();
            keepAll.fire();
            assertEquals(1, kept[0], "once");
        });
    }

    /** Finds the change card's buttons in the overlay. */
    private record GitHunkPopupProbe(Button keep) {
        static GitHunkPopupProbe of(Node root) {
            for (Node n : root.lookupAll(".button")) {
                if (n instanceof Button b && tr("agent.review.keep").equals(b.getText())) {
                    return new GitHunkPopupProbe(b);
                }
            }
            return new GitHunkPopupProbe(null);
        }
    }
}
