package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.stage.Window;

import com.editora.agent.AcpJson;
import com.editora.command.KeymapManager;
import com.editora.session.ChatHistory;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptLog;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The History pane and the transcript's prompt jumps (docs/ade-history.md): a listed prompt scrolls its card to the
 * top and marks it, Previous and Next Prompt step through the prompts (Ctrl+Shift+↑/↓ too); the pane lists a session's
 * prompts and artifacts from its log, newest first, or every session's, filters them, goes to a prompt as a row is
 * selected, opens an artifact on Enter, drafts a prompt, reads again as a prompt is sent, and a closed session's
 * transcript is jumped once its log is read.
 */
@Tag("fx")
@ExtendWith(OffFxInPlace.class)
class AdeHistoryPaneFxTest {

    @TempDir
    Path dir;

    private @Nullable Stage stage;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void close() throws Exception {
        Stage s = stage;
        if (s != null) {
            FxTestSupport.runOnFx(s::close);
        }
    }

    private void showInStage(javafx.scene.Parent root) throws Exception {
        FxTestSupport.runOnFx(() -> {
            Stage s = new Stage();
            s.setScene(new Scene(root, 900, 700));
            s.show();
            stage = s;
        });
    }

    // --- the transcript ---------------------------------------------------------------------------------------------

    /** A turn tall enough that a 700 px window shows about one: its prompt, eight tool calls and its reply. */
    private static void turn(TranscriptModel model, int i) {
        model.add(new TranscriptEvent.UserPrompt("Question " + i, null, false));
        for (int s = 0; s < 8; s++) {
            model.add(new TranscriptEvent.ToolCall(new AcpJson.ToolCall(
                    i + "-" + s, "Read F" + s + ".java", "read", "completed", List.of(), "", null)));
        }
        model.add(new TranscriptEvent.AgentText("Answer " + i + "\n\n" + "line\n".repeat(20)));
    }

    private AdeTranscript transcript(TranscriptModel model) throws Exception {
        AdeTranscript view = FxTestSupport.callOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, location -> {});
            t.setAlwaysExpandWork(true);
            return t;
        });
        showInStage(new StackPane(view));
        FxTestSupport.runOnFx(view::attach);
        FxTestSupport.awaitFxCondition(() -> view.nodesBuilt() > 0, "the flow's first layout");
        return view;
    }

    private static int indexOfPrompt(AdeTranscript view, String text) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            List<AdeTranscriptEntry> shown = view.shownEntries();
            for (int i = 0; i < shown.size(); i++) {
                if (shown.get(i) instanceof AdeTranscriptEntry.Prompt p && p.text.equals(text)) {
                    return i;
                }
            }
            return -1;
        });
    }

    private static int top(AdeTranscript view) throws Exception {
        return FxTestSupport.callOnFx(() -> view.flow().getFirstVisibleIndex());
    }

    @Test
    void aListedPromptScrollsItsCardToTheTopAndMarksIt() throws Exception {
        TranscriptModel model = new TranscriptModel();
        FxTestSupport.runOnFx(() -> {
            for (int i = 1; i <= 12; i++) {
                turn(model, i);
            }
        });
        AdeTranscript view = transcript(model);
        int third = indexOfPrompt(view, "Question 3");
        assertTrue(third > 0);
        // By its time: the model stamped each prompt; the log keeps that time.
        long at = FxTestSupport.callOnFx(
                () -> ((AdeTranscriptEntry.Prompt) view.shownEntries().get(third)).at);
        assertTrue(FxTestSupport.callOnFx(() -> view.jumpToPrompt("Question 3", at, 9)));
        assertEquals(third, top(view), "its card on top");
        assertSame(view.shownEntries().get(third), FxTestSupport.callOnFx(view::cursor), "and marked");
        assertFalse(FxTestSupport.callOnFx(view::following), "the end is no longer followed");

        // No time known (a chat its agent played again): by its place from the end, then by its words.
        int fifth = indexOfPrompt(view, "Question 5");
        assertTrue(FxTestSupport.callOnFx(() -> view.jumpToPrompt("Question 5", 0, 7)));
        assertEquals(fifth, top(view));
        int ninth = indexOfPrompt(view, "Question 9");
        assertTrue(FxTestSupport.callOnFx(() -> view.jumpToPrompt("Question 9", 0, 99)), "a place it does not have");
        assertEquals(ninth, top(view));
        assertFalse(
                FxTestSupport.callOnFx(() -> view.jumpToPrompt("Never sent", 0, 0)),
                "a prompt it does not show: the caller finds its words instead");
    }

    @Test
    void previousAndNextPromptStepThroughThePromptsAndTheTerminalsKeysDoToo() throws Exception {
        TranscriptModel model = new TranscriptModel();
        FxTestSupport.runOnFx(() -> {
            for (int i = 1; i <= 6; i++) {
                turn(model, i);
            }
        });
        AdeTranscript view = transcript(model);
        assertTrue(FxTestSupport.callOnFx(() -> view.jumpToPrompt("Question 3", 0, 3)));
        assertTrue(FxTestSupport.callOnFx(() -> view.stepPrompt(true)));
        assertEquals(indexOfPrompt(view, "Question 4"), top(view));
        assertTrue(FxTestSupport.callOnFx(() -> view.stepPrompt(false)));
        assertTrue(FxTestSupport.callOnFx(() -> view.stepPrompt(false)));
        assertEquals(indexOfPrompt(view, "Question 2"), top(view));

        boolean mac = KeymapManager.isMac();
        FxTestSupport.runOnFx(() -> Event.fireEvent(view.scrollPane(), key(KeyCode.UP, mac)));
        assertEquals(indexOfPrompt(view, "Question 1"), top(view), "Ctrl+Shift+↑ (⌘↑): the prompt before");
        assertFalse(FxTestSupport.callOnFx(() -> view.stepPrompt(false)), "none before the first");
        FxTestSupport.runOnFx(() -> Event.fireEvent(view.scrollPane(), key(KeyCode.DOWN, mac)));
        assertEquals(indexOfPrompt(view, "Question 2"), top(view), "Ctrl+Shift+↓ (⌘↓): the prompt after");
    }

    private static KeyEvent key(KeyCode code, boolean mac) {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, !mac, !mac, false, mac);
    }

    @Test
    void aClosedSessionIsJumpedOnceItsLogIsRead() throws Exception {
        SessionRecord r = SessionRecord.create("claude-cli", dir.toString(), "Fix the parser", 1);
        AtomicReference<@Nullable AdeTranscript> ran = new AtomicReference<>();
        AdePastChat past = FxTestSupport.callOnFx(() -> new AdePastChat(r, "Fix the parser", () -> {}, l -> {}));
        FxTestSupport.runOnFx(() -> past.whenShown(ran::set));
        assertEquals(null, ran.get(), "nothing to jump in until its log is read");
        FxTestSupport.runOnFx(() -> past.show(List.of(
                TranscriptEvent.UserPrompt.sentAt("first", null, true, 10), new TranscriptEvent.AgentText("ok", 11))));
        assertSame(FxTestSupport.callOnFx(past::transcript), ran.get());
        AtomicReference<@Nullable AdeTranscript> again = new AtomicReference<>();
        FxTestSupport.runOnFx(() -> past.whenShown(again::set));
        assertNotNull(again.get(), "once shown, at once");
    }

    // --- the pane ---------------------------------------------------------------------------------------------------

    /** The window's side of the pane, recorded. */
    private static final class Host implements AdeHistoryPane.Host {
        final List<SessionRecord> records = new ArrayList<>();
        final Map<String, Path> logs = new LinkedHashMap<>();
        final List<String> shown = new ArrayList<>();
        final List<String> drafts = new ArrayList<>();
        final List<Path> opened = new ArrayList<>();
        final List<String> urls = new ArrayList<>();
        int flushes;

        @Override
        public List<SessionRecord> records() {
            return records;
        }

        @Override
        public String titleOf(SessionRecord record) {
            return record.title();
        }

        @Override
        public @Nullable Path logOf(String id) {
            return logs.get(id);
        }

        @Override
        public void flushThen(Runnable then) {
            flushes++;
            then.run();
        }

        @Override
        public void showPrompt(SessionRecord record, ChatHistory.Prompt prompt, int fromEnd) {
            shown.add(record.title() + ": " + prompt.text() + " @" + fromEnd);
        }

        @Override
        public void draft(String text) {
            drafts.add(text);
        }

        @Override
        public void openFile(Path file) {
            opened.add(file);
        }

        @Override
        public void openUrl(String url) {
            urls.add(url);
        }

        @Override
        public @Nullable Window window() {
            return null;
        }
    }

    private SessionRecord session(Host host, String title, Object... events) throws Exception {
        SessionRecord r = SessionRecord.create("claude-cli", dir.toString(), title, 1);
        Path log = dir.resolve(r.id() + ".jsonl");
        append(log, events);
        host.records.add(r);
        host.logs.put(r.id(), log);
        return r;
    }

    private static void append(Path log, Object... entries) throws Exception {
        StringBuilder sb = new StringBuilder();
        for (Object e : entries) {
            String line = e instanceof TranscriptEvent t ? TranscriptLog.line(t, s -> s) : (String) e;
            assertNotNull(line);
            sb.append(line).append('\n');
        }
        Files.writeString(log, sb, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    private static TranscriptEvent.UserPrompt prompt(String text, long at) {
        return TranscriptEvent.UserPrompt.sentAt(text, null, true, at);
    }

    /**
     * The rows' headlines, once the list has drawn them as the next pulse would: whether a pulse came before a test
     * read its rows decided whether the rows' cells ran at all, so CI covered them in some runs only (as #2015 found
     * for the pickers).
     */
    private static List<String> rows(AdeHistoryPane pane) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            OverlayDriver.layOut(pane.list());
            return pane.shownItems().stream().map(AdeHistoryPane::headline).toList();
        });
    }

    private AdeHistoryPane pane(Host host) throws Exception {
        AdeHistoryPane pane = FxTestSupport.callOnFx(() -> new AdeHistoryPane(host));
        showInStage(new StackPane(pane.view()));
        return pane;
    }

    /** A preview of {@code r}: its record, no session; the pane lists its log. */
    private static AdePane.Context preview(SessionRecord r) {
        return new AdePane.Context(new TranscriptModel(), null, null, r);
    }

    @Test
    void theSessionsPromptsListNewestFirstAndSelectingOneGoesThere() throws Exception {
        Host host = new Host();
        SessionRecord parser = session(
                host,
                "Fix the parser",
                prompt("Read the parser", 100),
                new TranscriptEvent.AgentText("It reads tokens.", 101),
                prompt("Now fix   the\nbug", 200),
                new TranscriptEvent.AgentText("Fixed; see https://github.com/o/r/pull/3.", 201));
        AdeHistoryPane pane = pane(host);
        assertEquals(
                tr("ade.history.noSession"),
                FxTestSupport.callOnFx(() -> pane.placeholder().getText()));

        FxTestSupport.runOnFx(() -> pane.followChat(preview(parser)));
        assertEquals(List.of("Now fix the bug", "Read the parser"), rows(pane), "newest first, on one line");
        String meta = FxTestSupport.callOnFx(() -> pane.meta(pane.shownItems().getFirst()));
        assertTrue(meta.startsWith(tr("ade.history.turn", 2)), meta);

        FxTestSupport.runOnFx(() -> pane.list().getSelectionModel().select(1));
        assertEquals(List.of("Fix the parser: Read the parser @1"), host.shown, "the transcript follows the row");

        FxTestSupport.runOnFx(pane::draftSelected);
        assertEquals(List.of("Read the parser"), host.drafts);

        // Artifacts: the link the agent gave; Enter opens it.
        FxTestSupport.runOnFx(() -> pane.setTab(AdeHistoryPane.Tab.ARTIFACTS));
        assertEquals(List.of("https://github.com/o/r/pull/3"), rows(pane));
        FxTestSupport.runOnFx(() -> {
            pane.list().getSelectionModel().select(0);
            pane.openSelected();
        });
        assertEquals(List.of("https://github.com/o/r/pull/3"), host.urls);
    }

    @Test
    void allSessionsListsEverySessionAndTheFilterReadsTitlesAndWords() throws Exception {
        Host host = new Host();
        Path a = dir.resolve("src/A.java");
        SessionRecord parser = session(
                host,
                "Fix the parser",
                prompt("Read the parser", 100),
                "{\"v\":1,\"type\":\"files\",\"files\":[{\"path\":\""
                        + a.toString().replace("\\", "\\\\") + "\",\"created\":true,\"added\":4,\"removed\":0}]}");
        session(host, "Write docs", prompt("Write the guide", 300), prompt("Add screenshots", 400));
        AdeHistoryPane pane = pane(host);
        FxTestSupport.runOnFx(() -> {
            pane.followChat(preview(parser));
            pane.setScope(AdeHistoryPane.Scope.ALL);
        });
        assertEquals(List.of("Add screenshots", "Write the guide", "Read the parser"), rows(pane), "by time, all");
        String meta = FxTestSupport.callOnFx(() -> pane.meta(pane.shownItems().getFirst()));
        assertTrue(meta.endsWith(" · Write docs"), "a row names its session, last: " + meta);

        FxTestSupport.runOnFx(() -> pane.filter().setText("PARSER"));
        assertEquals(List.of("Read the parser"), rows(pane), "case ignored");
        FxTestSupport.runOnFx(() -> pane.filter().setText("write docs"));
        assertEquals(List.of("Add screenshots", "Write the guide"), rows(pane), "its session's title matches");
        FxTestSupport.runOnFx(() -> pane.filter().setText("nothing like it"));
        assertEquals(List.of(), rows(pane));
        assertEquals(
                tr("ade.history.noMatch", "nothing like it"),
                FxTestSupport.callOnFx(() -> pane.placeholder().getText()));
        FxTestSupport.runOnFx(() -> pane.filter().clear());

        // In All Sessions a selection goes nowhere until Enter; Enter shows the session at that prompt.
        FxTestSupport.runOnFx(() -> pane.list().getSelectionModel().select(0));
        assertEquals(List.of(), host.shown);
        FxTestSupport.runOnFx(() -> {
            pane.list().requestFocus();
            Event.fireEvent(
                    pane.list(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
        });
        assertEquals(List.of("Write docs: Add screenshots @0"), host.shown);

        // Its artifacts: the file, opened in the IDE on Enter.
        FxTestSupport.runOnFx(() -> pane.setTab(AdeHistoryPane.Tab.ARTIFACTS));
        assertEquals(List.of("A.java"), rows(pane));
        ChatHistory.Artifact file = FxTestSupport.callOnFx(
                () -> ((AdeHistoryPane.ArtifactItem) pane.shownItems().getFirst()).artifact());
        assertTrue(file.created());
        assertEquals(4, file.added());
        FxTestSupport.runOnFx(() -> {
            pane.list().getSelectionModel().select(0);
            pane.openSelected();
        });
        assertEquals(List.of(a), host.opened);
    }

    @Test
    void itReadsAgainAsAPromptIsSentAndOnlyWhatTheLogGained() throws Exception {
        Host host = new Host();
        SessionRecord parser = session(host, "Fix the parser", prompt("one", 100));
        AdeHistoryPane pane = pane(host);
        TranscriptModel live = new TranscriptModel();
        // A live chat: it has a session, so the pane listens to its transcript (none is needed for the test).
        FxTestSupport.runOnFx(() -> pane.followChat(new AdePane.Context(live, null, null, parser)));
        assertEquals(List.of("one"), rows(pane));
        append(host.logs.get(parser.id()), prompt("two", 200));
        FxTestSupport.runOnFx(() -> pane.apply(new TranscriptEvent.UserPrompt("two", null, false)));
        FxTestSupport.awaitFxCondition(() -> pane.shownItems().size() == 2, "read again after the prompt");
        assertEquals(List.of("two", "one"), rows(pane));

        // Off screen it reads nothing; back on screen it reads again.
        FxTestSupport.runOnFx(() -> pane.follow(null));
        int flushes = host.flushes;
        append(host.logs.get(parser.id()), prompt("three", 300));
        FxTestSupport.runOnFx(pane::refresh); // what the throttle would run
        assertEquals(flushes, FxTestSupport.callOnFx(() -> host.flushes), "no read while off screen");
        FxTestSupport.runOnFx(() -> pane.followChat(new AdePane.Context(live, null, null, parser)));
        assertEquals(List.of("three", "two", "one"), rows(pane));
    }

    @Test
    void aPromptsWordsAreFoundWhenItsCardIsGone() {
        assertEquals("Fix the parser", AdeHistoryPane.findPhrase("\n  Fix   the parser\nand more"));
        String longLine = "word ".repeat(30);
        String phrase = AdeHistoryPane.findPhrase(longLine);
        assertTrue(phrase.length() <= AdeHistoryPane.FIND_CHARS, phrase);
        assertFalse(phrase.endsWith(" "));
        assertInstanceOf(String.class, AdeHistoryPane.findPhrase(""));
    }
}
