package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Edit and rerun (H10, docs/ade-transcript.md): the rewind it runs ({@link AdeRewind#rerun}), and the inline editor a
 * prompt opens for it.
 */
@Tag("fx")
@ExtendWith(OffFxInPlace.class)
class AdeEditRerunFxTest {

    private static final Path P = Path.of("/p").toAbsolutePath();
    private static final Path A = P.resolve("A.java");
    private static final Path B = P.resolve("B.java");

    private final List<Stage> stages = new ArrayList<>();

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void closeStages() throws Exception {
        FxTestSupport.runOnFx(() -> stages.forEach(Stage::close));
    }

    /** A chat whose rerun is recorded; its agent rewinds its conversation when {@code conversation} is set. */
    static final class RerunChat extends AdeRewindFxTest.Chat {
        final boolean conversation;
        final List<Integer> conversationRewinds = new ArrayList<>();
        final List<Confirm.Choice> scopes = new ArrayList<>();
        CompletableFuture<Boolean> rewound = CompletableFuture.completedFuture(true);

        @Nullable
        String reran;

        @Nullable
        String reranNote;

        RerunChat(boolean conversation) {
            this.conversation = conversation;
            files.put(A, "a0");
            files.put(B, "b0");
        }

        @Override
        public boolean rewindsConversation() {
            return conversation;
        }

        @Override
        public AdeRewind.@Nullable Scope askScope(Confirm.Choice question) {
            scopes.add(question);
            return AdeRewind.Scope.FILES;
        }

        @Override
        public CompletableFuture<Boolean> rewindConversation(int turn) {
            conversationRewinds.add(turn);
            return rewound;
        }

        @Override
        public void rerun(String text, @Nullable String agentNote) {
            reran = text;
            reranNote = agentNote;
        }
    }

    @Test
    void itRewindsFilesAndConversationWithoutAskingWhichThenSendsTheEditedPrompt() throws Exception {
        RerunChat c = new RerunChat(true);
        c.turn("Fix A", Map.of(A, "a1"));
        c.turn("Fix B", Map.of(B, "b1"));
        FxTestSupport.runOnFx(() -> AdeRewind.rerun(c, 2, "Fix B, and keep its tests"));
        FxTestSupport.awaitFxCondition(() -> c.reran != null, "the edited prompt is sent");

        assertTrue(c.scopes.isEmpty(), "rerunning means the conversation goes back too: no scope question");
        assertEquals(1, c.asked.size(), "a file is put back: the files are listed first");
        Confirm.Question q = c.asked.getFirst();
        assertTrue(q.message().contains(tr("ade.rerun.explain")), q.message());
        assertEquals(tr("ade.rerun.action"), q.action());
        assertEquals("b0", c.files.get(B));
        assertEquals("a1", c.files.get(A), "turn 1 is kept");
        assertEquals(List.of(2), c.conversationRewinds);
        assertEquals("Fix B, and keep its tests", c.reran);
        assertNull(c.reranNote, "the agent forgot the turn: no note");
        assertNull(c.refilled, "nothing goes to the composer: it was sent");
        assertTrue(c.book.mark(2).rewound());
    }

    @Test
    void aTurnThatChangedNoFileIsRerunWithoutAQuestion() throws Exception {
        RerunChat c = new RerunChat(true);
        c.turn("Explain A", Map.of());
        FxTestSupport.runOnFx(() -> AdeRewind.rerun(c, 1, "Explain A briefly"));
        FxTestSupport.awaitFxCondition(() -> c.reran != null, "sent");

        assertTrue(c.asked.isEmpty(), "nothing to put back: nothing to ask");
        assertEquals("Explain A briefly", c.reran);
    }

    @Test
    void anAgentThatKeepsItsConversationIsToldWhatWasPutBackWithTheEditedPrompt() throws Exception {
        RerunChat c = new RerunChat(false);
        c.turn("Fix A", Map.of(A, "a1"));
        FxTestSupport.runOnFx(() -> AdeRewind.rerun(c, 1, "Fix A differently"));
        FxTestSupport.awaitFxCondition(() -> c.reran != null, "sent");

        assertEquals("a0", c.files.get(A));
        assertTrue(c.conversationRewinds.isEmpty());
        assertEquals(tr("ade.rewind.agent.put", tr("ade.rewind.agent.turn", 1), 1, A.toString()), c.reranNote);
    }

    @Test
    void noToTheQuestionRerunsNothing() throws Exception {
        RerunChat c = new RerunChat(true);
        c.answer = false;
        c.turn("Fix A", Map.of(A, "a1"));
        FxTestSupport.runOnFx(() -> AdeRewind.rerun(c, 1, "Fix A differently"));
        FxTestSupport.drainFx();

        assertEquals("a1", c.files.get(A));
        assertNull(c.reran);
        assertEquals("Fix A differently", c.refilled, "the edited prompt is kept in the composer");
        assertTrue(c.conversationRewinds.isEmpty());
        assertFalse(c.book.mark(1).rewound());
    }

    @Test
    void aConversationThatDoesNotGoBackStillSendsWithTheNote() throws Exception {
        RerunChat c = new RerunChat(true);
        c.rewound = CompletableFuture.failedFuture(new java.io.IOException("the CLI did not start"));
        c.turn("Fix A", Map.of(A, "a1"));
        FxTestSupport.runOnFx(() -> AdeRewind.rerun(c, 1, "Fix A differently"));
        FxTestSupport.awaitFxCondition(() -> c.reran != null, "sent");

        assertEquals(tr("ade.rewind.agent.put", tr("ade.rewind.agent.turn", 1), 1, A.toString()), c.reranNote);
    }

    @Test
    void aFileThatWouldNotGoBackKeepsTheEditedPromptInTheComposerUnsent() throws Exception {
        RerunChat c = new RerunChat(true);
        c.turn("Fix A", Map.of(A, "a1"));
        c.whileAsking = () -> c.files.put(A, "edited by hand");
        FxTestSupport.runOnFx(() -> AdeRewind.rerun(c, 1, "Fix A differently"));
        FxTestSupport.drainFx();

        assertNull(c.reran, "not sent: the files are not as the rerun needs them");
        assertEquals("Fix A differently", c.refilled, "kept in the composer");
    }

    // --- the inline editor ------------------------------------------------------------------------------------

    /** A steering that records what it was asked. */
    static final class Steered implements AdeTranscript.Steering {
        final List<String> reruns = new ArrayList<>();
        final List<Integer> forks = new ArrayList<>();
        boolean forkable = true;

        @Override
        public void rerun(int turn, String text) {
            reruns.add(turn + ":" + text);
        }

        @Override
        public String rerunHint() {
            return "hint";
        }

        @Override
        public boolean canFork(int turn) {
            return forkable;
        }

        @Override
        public void fork(int turn) {
            forks.add(turn);
        }
    }

    private AdeTranscript shown(TranscriptModel model, Steered steering) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, location -> {});
            t.setOnRewind(turn -> {});
            t.setSteering(steering);
            Stage stage = new Stage();
            stage.setScene(new Scene(new StackPane(t), 900, 500));
            stage.show();
            stages.add(stage);
            t.attach();
            return t;
        });
    }

    private static AdeTranscriptEntry.Prompt prompt(AdeTranscript view) throws Exception {
        OnFx.pulses(1);
        return FxTestSupport.callOnFx(() -> {
            view.flow().layout();
            AdeTranscriptEntry.Prompt p = view.shownEntries().stream()
                    .filter(AdeTranscriptEntry.Prompt.class::isInstance)
                    .map(AdeTranscriptEntry.Prompt.class::cast)
                    .findFirst()
                    .orElseThrow();
            view.flow().show(view.shownEntries().indexOf(p));
            view.flow().layout();
            return p;
        });
    }

    private static void key(TextArea area, KeyCode code, boolean shift) {
        area.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, shift, false, false, false));
    }

    @Test
    void editAndRerunOpensAnEditorInPlaceOfTheCardAndEnterSendsTheEditedText() throws Exception {
        TranscriptModel model = new TranscriptModel();
        Steered steering = new Steered();
        AdeTranscript view = shown(model, steering);
        FxTestSupport.runOnFx(() -> model.add(new TranscriptEvent.UserPrompt("Fix A", null, false)));
        AdeTranscriptEntry.Prompt p = prompt(view);
        FxTestSupport.runOnFx(() -> {
            Button rerun = assertInstanceOf(
                    Button.class, p.node.lookup("." + AdeTranscriptEntry.Prompt.RERUN_STYLE), "Edit and rerun");
            assertTrue(rerun.isVisible());
            rerun.fire();
            TextArea area = assertInstanceOf(TextArea.class, AdeTranscriptEntry.Prompt.rerunEditor(p.node));
            assertEquals("Fix A", area.getText(), "the prompt, to edit");
            assertFalse(
                    AdeTranscriptEntry.Prompt.card(p.node).getParent().isVisible(),
                    "the editor is in the card's place");
            area.setText("Fix A and B");
            key(area, KeyCode.ENTER, true);
            assertTrue(steering.reruns.isEmpty(), "Shift+Enter is a new line, not a send");
            key(area, KeyCode.ENTER, false);
            assertEquals(List.of("1:Fix A and B"), steering.reruns);
            assertNull(AdeTranscriptEntry.Prompt.rerunEditor(p.node), "sent: the card is back");
            assertTrue(AdeTranscriptEntry.Prompt.card(p.node).getParent().isVisible());
        });
    }

    @Test
    void escapePutsTheCardBackAndSendsNothing() throws Exception {
        TranscriptModel model = new TranscriptModel();
        Steered steering = new Steered();
        AdeTranscript view = shown(model, steering);
        FxTestSupport.runOnFx(() -> model.add(new TranscriptEvent.UserPrompt("Fix A", null, false)));
        AdeTranscriptEntry.Prompt p = prompt(view);
        FxTestSupport.runOnFx(() -> {
            ((Button) p.node.lookup("." + AdeTranscriptEntry.Prompt.RERUN_STYLE)).fire();
            TextArea area = assertInstanceOf(TextArea.class, AdeTranscriptEntry.Prompt.rerunEditor(p.node));
            key(area, KeyCode.ESCAPE, false);
            assertNull(AdeTranscriptEntry.Prompt.rerunEditor(p.node));
            assertTrue(steering.reruns.isEmpty());
        });
    }

    @Test
    void whileATurnRunsTheEditorKeepsTheTextAndSaysWhy() throws Exception {
        TranscriptModel model = new TranscriptModel();
        Steered steering = new Steered();
        AdeTranscript view = shown(model, steering);
        FxTestSupport.runOnFx(() -> model.add(new TranscriptEvent.UserPrompt("Fix A", null, false)));
        AdeTranscriptEntry.Prompt p = prompt(view);
        FxTestSupport.runOnFx(() -> {
            ((Button) p.node.lookup("." + AdeTranscriptEntry.Prompt.RERUN_STYLE)).fire();
            model.add(new TranscriptEvent.Busy(true));
            TextArea area = assertInstanceOf(TextArea.class, AdeTranscriptEntry.Prompt.rerunEditor(p.node));
            key(area, KeyCode.ENTER, false);
            assertTrue(steering.reruns.isEmpty(), "not while a turn runs");
            assertNotNull(AdeTranscriptEntry.Prompt.rerunEditor(p.node), "the text stays");
            model.add(new TranscriptEvent.Busy(false));
        });
    }

    @Test
    void forkFromHereShowsOnceTheTurnCanBeForkedAndForksThatTurn() throws Exception {
        TranscriptModel model = new TranscriptModel();
        Steered steering = new Steered();
        steering.forkable = false;
        AdeTranscript view = shown(model, steering);
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.UserPrompt("Fix A", null, false));
            model.add(new TranscriptEvent.Busy(true));
        });
        AdeTranscriptEntry.Prompt p = prompt(view);
        FxTestSupport.runOnFx(() -> {
            Button fork = assertInstanceOf(
                    Button.class, p.node.lookup("." + AdeTranscriptEntry.Prompt.FORK_STYLE), "Fork from here");
            assertFalse(fork.isVisible(), "not while its turn runs");
            steering.forkable = true;
            model.add(new TranscriptEvent.Busy(false)); // the turn ends: the row is shown again
            assertTrue(fork.isVisible());
            fork.fire();
            assertEquals(List.of(1), steering.forks);
        });
    }
}
