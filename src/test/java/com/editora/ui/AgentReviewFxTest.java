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
