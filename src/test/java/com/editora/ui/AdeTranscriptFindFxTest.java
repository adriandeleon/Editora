package com.editora.ui;

import java.util.ArrayList;
import java.util.List;

import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import com.editora.agent.AcpJson;
import com.editora.command.KeymapManager;
import com.editora.command.TextInputKeymap;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Find in the ADE transcript (ADE review 2026-12-10, U16): the find chord opens the IDE's find bar over it, a match
 * scrolls to its entry and marks it, and the mark comes off as the bar closes; and a chat not open here is shown
 * read-only from its log (U17), with the words Search Sessions chose found once it shows.
 */
@Tag("fx")
@ExtendWith(OffFxInPlace.class)
class AdeTranscriptFindFxTest {

    private final List<Stage> stages = new ArrayList<>();

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
        ConsoleFindBar.typingPauseForTest(0);
    }

    @AfterEach
    void closeStages() throws Exception {
        FxTestSupport.runOnFx(() -> stages.forEach(Stage::close));
    }

    private void show(Node node) {
        Stage stage = new Stage();
        stage.setScene(new Scene(new StackPane(node), 900, 600));
        stage.show();
        stages.add(stage);
    }

    /** A transcript of {@code turns} turns, the needle in the last reply only. */
    private static TranscriptModel model(int turns) {
        TranscriptModel model = new TranscriptModel();
        for (int i = 0; i < turns; i++) {
            model.add(new TranscriptEvent.UserPrompt("prompt " + i, null, false));
            model.add(new TranscriptEvent.ToolCall(
                    new AcpJson.ToolCall("t" + i, "Read file " + i, "read", "completed", List.of(), "", null)));
            model.add(new TranscriptEvent.AgentText(i == turns - 1 ? "the NEEDLE is here" : "reply " + i));
        }
        return model;
    }

    private static boolean onFx(java.util.concurrent.Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private static KeyEvent ctrlF() {
        boolean mac = System.getProperty("os.name", "").toLowerCase().contains("mac");
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.F, false, !mac, false, mac);
    }

    @Test
    void theFindChordOpensTheBarAndAMatchMarksItsEntry() throws Exception {
        TranscriptModel model = model(60);
        AdeTranscript view = FxTestSupport.callOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, l -> {});
            show(t);
            t.attach();
            return t;
        });
        FxTestSupport.runOnFx(() -> {
            assertFalse(view.findBar().isShowing());
            KeymapManager before = TextInputKeymap.sharedKeymap();
            try {
                KeymapManager cua = new KeymapManager();
                cua.loadNamed("cua");
                TextInputKeymap.setShared(cua); // the find chord is the keymap's find.show
                Node scroll = view.lookup(".ade-transcript-scroll");
                assertNotNull(scroll);
                Event.fireEvent(scroll, ctrlF());
            } finally {
                TextInputKeymap.setShared(before);
            }
        });
        Await.until(() -> onFx(() -> view.findBar().isShowing()), "Ctrl+F opened the find bar");
        FxTestSupport.runOnFx(() -> view.findBar().field().setText("needle"));
        Await.until(() -> onFx(() -> view.findHit() != null), "the match is found and its entry marked");
        FxTestSupport.runOnFx(() -> {
            AdeTranscriptEntry hit = view.findHit();
            assertNotNull(hit);
            assertEquals("the NEEDLE is here", hit.copyText());
            assertNotNull(hit.node, "scrolled into view");
            assertTrue(hit.node.getStyleClass().contains(AdeTranscript.FIND_HIT));
            assertEquals("11", view.findBar().countText().replaceAll("[^0-9]", ""), "one match of one");
            view.findBar().close();
            assertNull(view.findHit(), "the mark comes off as the bar closes");
            assertFalse(hit.node.getStyleClass().contains(AdeTranscript.FIND_HIT));
        });
    }

    @Test
    void aMatchInTheLiveTranscriptFollowsWhatArrives() throws Exception {
        TranscriptModel model = model(3);
        AdeTranscript view = FxTestSupport.callOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, l -> {});
            show(t);
            t.attach();
            return t;
        });
        FxTestSupport.runOnFx(() -> view.find("needle"));
        Await.until(() -> onFx(() -> view.findHit() != null), "found");
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.UserPrompt("another needle", null, false));
            model.add(new TranscriptEvent.AgentText("more"));
            model.add(new TranscriptEvent.Thought("thinking"));
            view.openFind(); // open: the next match
        });
        Await.until(
                () -> onFx(() -> {
                    AdeTranscriptEntry hit = view.findHit();
                    return hit != null && "another needle".equals(hit.copyText());
                }),
                "the next match is in what arrived since");
        FxTestSupport.runOnFx(() -> {
            model.clear();
            assertNull(view.findHit(), "a clear takes the mark off");
            view.find("needle"); // asked again while open: starts over
        });
    }

    @Test
    void aClosedChatShowsItsTitleCardUntilItsLogIsReadThenTheLogReadOnly() throws Exception {
        SessionRecord record = SessionRecord.create("claude", "/p", "Old chat", 1);
        int[] opened = {0};
        FxTestSupport.runOnFx(() -> {
            AdePastChat past = new AdePastChat(record, "Old chat", () -> opened[0]++, l -> {});
            show(past);
            assertSame(record, past.record());
            assertNull(past.transcript(), "the title card until the log is read");
            past.find("needle"); // Search Sessions chose it before the log was read
            past.show(List.of()); // no log: the card stays
            assertNull(past.transcript());
            past.show(List.of(
                    new TranscriptEvent.UserPrompt("look for the needle", null, true),
                    new TranscriptEvent.AgentText("found it")));
            AdeTranscript t = past.transcript();
            assertNotNull(t);
            assertTrue(t.getStyleClass().contains("ade-read-only"));
            assertTrue(t.findBar().isShowing(), "the words are found once it shows");
            past.show(List.of(new TranscriptEvent.AgentText("again"))); // shown once
            assertSame(t, past.transcript());
            past.find("found");
            javafx.scene.control.Button open = (javafx.scene.control.Button) past.lookup(".ade-past-header .button");
            assertNotNull(open);
            open.fire();
            assertEquals(1, opened[0], "Open resumes the chat");
            assertInstanceOf(javafx.scene.layout.HBox.class, past.getChildren().getFirst());
        });
    }
}
