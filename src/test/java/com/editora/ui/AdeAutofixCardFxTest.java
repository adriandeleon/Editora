package com.editora.ui;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.stage.Stage;

import com.editora.editor.PressableBox;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptLog;
import com.editora.session.TranscriptModel;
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
 * Auto-fix's card in the transcript (docs/ade-autofix.md, "The transcript card", AF4): the prompt Auto-fix sent is
 * not drawn as the user's message but under what it was about, folded; it has no Edit and keeps Rewind to here; the
 * turn's result follows it; and the log keeps the origin in a shape an older build reads as a plain prompt.
 */
@Tag("fx")
@ExtendWith(OffFxInPlace.class)
class AdeAutofixCardFxTest {

    private static final String ABOUT = "PR #12 · checks failed (build)";
    private static final String SENT = "[Editora Auto-fix] Pull request #12 needs work.\nLOG LINE 1";

    private final List<Stage> stages = new ArrayList<>();

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void closeStages() throws Exception {
        FxTestSupport.runOnFx(() -> stages.forEach(Stage::close));
    }

    private AdeTranscript shown(TranscriptModel model) throws Exception {
        AdeTranscript view = FxTestSupport.callOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, location -> {});
            Stage stage = new Stage();
            stage.setScene(new Scene(new StackPane(t), 900, 700));
            stage.show();
            stages.add(stage);
            t.attach();
            return t;
        });
        awaitBuilt(view);
        return view;
    }

    private static void awaitBuilt(AdeTranscript view) throws InterruptedException {
        FxTestSupport.awaitFxCondition(
                () -> view.entries().stream().allMatch(e -> e.node != null), "a cell for every entry");
    }

    private static boolean showsText(Node root, String text) {
        if (root instanceof Labeled l && l.getText() != null && l.getText().contains(text)
                || root instanceof Text t && t.getText() != null && t.getText().contains(text)) {
            return true;
        }
        if (root instanceof Parent p) {
            for (Node n : p.getChildrenUnmodifiable()) {
                if (showsText(n, text)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static List<String> buttonNames(Node bar) {
        List<String> out = new ArrayList<>();
        for (Node n : ((Parent) bar).getChildrenUnmodifiable()) {
            if (n instanceof Button b) {
                out.add(b.getAccessibleText());
            }
        }
        return out;
    }

    @Test
    void theCardSaysWhatItWasAboutFoldsThePromptHasNoEditAndRewinds() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTranscript view = shown(model);
        List<Integer> rewound = new ArrayList<>();
        List<String> edited = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            view.setOnRewind(rewound::add);
            view.setOnEditPrompt(edited::add);
            model.add(new TranscriptEvent.UserPrompt(SENT, null, false).byAutofix(ABOUT));
            model.add(new TranscriptEvent.AgentText("Fixed the parser and pushed."));
            model.add(new TranscriptEvent.AutofixResult("pushed 4c1d2e0 · 1 of 3 fixes this hour", false));
        });
        awaitBuilt(view);
        FxTestSupport.runOnFx(() -> {
            view.applyCss();
            view.layout();
            AdeTranscriptEntry.Prompt card = assertInstanceOf(
                    AdeTranscriptEntry.Prompt.class, view.entries().get(0));
            Node node = card.node;
            VBox turnCard = AdeTranscriptEntry.Prompt.card(node);
            assertNotNull(turnCard);
            assertTrue(turnCard.getStyleClass().contains("ade-autofix-card"));
            assertTrue(showsText(node, tr("ade.autofix.card.title", ABOUT)), "headed by what it was about");
            assertEquals(tr("ade.autofix.card.accessible", ABOUT), turnCard.getAccessibleText());
            assertFalse(showsText(node, "LOG LINE 1"), "what it sent is folded: not in a label");
            assertFalse(card.showsSent());

            Node bar = node.lookup("." + ChatMessageBar.STYLE);
            assertEquals(
                    List.of(tr("agent.copyMessage"), tr("ade.rewind.button")),
                    buttonNames(bar),
                    "Copy and Rewind, no Edit: it is not the user's prompt");

            PressableBox toggle = (PressableBox) node.lookup(".ade-autofix-sent-head");
            assertEquals(tr("ade.autofix.card.sent.folded"), toggle.getAccessibleText());
            toggle.fire();
            assertTrue(card.showsSent());
            assertEquals(tr("ade.autofix.card.sent.open"), toggle.getAccessibleText());
            assertTrue(showsText(node, "LOG LINE 1"), "opened, the prompt shows");
            toggle.fire();
            assertFalse(showsText(node, "LOG LINE 1"), "folded again");

            AdeTranscriptEntry.Prompt.rewindButton(node).fire();
            assertEquals(List.of(1), rewound, "Rewind to here works on it as on any prompt");
            assertTrue(edited.isEmpty());

            Node result = view.entries().get(2).node;
            assertInstanceOf(Label.class, result);
            assertEquals(
                    tr("ade.autofix.card.result", "pushed 4c1d2e0 · 1 of 3 fixes this hour"),
                    ((Label) result).getText());
            assertFalse(result.getStyleClass().contains("ade-autofix-stopped"));
        });
    }

    @Test
    void aStopIsTheResultLineInBold() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTranscript view = shown(model);
        FxTestSupport.runOnFx(() -> model.add(new TranscriptEvent.AutofixResult("Auto-fix stopped: why", true)));
        awaitBuilt(view);
        FxTestSupport.runOnFx(() -> {
            Node result = view.entries().get(0).node;
            assertTrue(result.getStyleClass().contains("ade-autofix-stopped"));
            assertEquals("Auto-fix stopped: why", view.entries().get(0).copyText());
        });
    }

    @Test
    void theLogKeepsTheOriginInAShapeAnOlderBuildReadsAsAPrompt() {
        TranscriptEvent.UserPrompt sent = new TranscriptEvent.UserPrompt(SENT + " token=hunter2", null, false)
                .byAutofix(ABOUT + " hunter2")
                .stamped(1_765_459_200_000L);
        String line = TranscriptLog.line(sent, s -> s.replace("hunter2", "***"));
        assertNotNull(line);
        assertTrue(line.contains("\"type\":\"prompt\""), "an older build reads it as a prompt: " + line);
        assertTrue(line.contains("\"origin\":\"autofix\""), line);
        assertFalse(line.contains("hunter2"), "redacted, what it was about too: " + line);
        TranscriptEvent.UserPrompt back = assertInstanceOf(TranscriptEvent.UserPrompt.class, TranscriptLog.parse(line));
        assertTrue(back.fromAutofix());
        assertEquals(ABOUT + " ***", back.autofix());
        assertEquals(1_765_459_200_000L, back.at());

        TranscriptEvent.UserPrompt mine = new TranscriptEvent.UserPrompt("my prompt", null, false);
        String plain = TranscriptLog.line(mine, s -> s);
        assertNotNull(plain);
        assertFalse(plain.contains("origin"));
        assertFalse(assertInstanceOf(TranscriptEvent.UserPrompt.class, TranscriptLog.parse(plain))
                .fromAutofix());

        String result = TranscriptLog.line(new TranscriptEvent.AutofixResult("no push", true), s -> s);
        assertNotNull(result);
        TranscriptEvent.AutofixResult r =
                assertInstanceOf(TranscriptEvent.AutofixResult.class, TranscriptLog.parse(result));
        assertEquals("no push", r.text());
        assertTrue(r.stopped());
    }

    @Test
    void aResumesReplayKeepsTheCard() {
        ArrayDeque<TranscriptEvent.UserPrompt> kept = new ArrayDeque<>();
        kept.add(new TranscriptEvent.UserPrompt("fix the parser", null, false).stamped(10));
        kept.add(new TranscriptEvent.UserPrompt(SENT, null, false)
                .byAutofix(ABOUT)
                .stamped(20));
        assertNull(AgentSession.replayedPrompt(new ArrayDeque<>(kept), "never sent"));
        TranscriptEvent.UserPrompt matched = AgentSession.replayedPrompt(kept, SENT);
        assertNotNull(matched);
        assertEquals(ABOUT, matched.autofix());
        assertEquals(20, matched.at());
        assertTrue(kept.isEmpty(), "used up with the one before it");
        assertEquals(TranscriptEvent.UNKNOWN_TIME, AgentSession.replayedPromptTime(kept, SENT));
    }
}
