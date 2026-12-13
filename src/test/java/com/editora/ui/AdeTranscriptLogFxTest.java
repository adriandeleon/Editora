package com.editora.ui;

import java.nio.file.Path;
import java.time.Instant;
import java.time.InstantSource;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import javafx.stage.Window;

import com.editora.agent.AcpJson;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptLog;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What an ADE chat writes to its transcript log and how a log is shown again (ADE review 2026-12-10, U17), and Search
 * Chats over the logs (U16): the writer joins chunks, merges a call's updates, leaves out what the model held before
 * it and what it is muted for, writes a replay only into an empty log, and nothing for a deleted chat.
 */
@Tag("fx")
@ExtendWith(OffFxInPlace.class) // the logs' reads land in place
class AdeTranscriptLogFxTest {

    @TempDir
    Path dir;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    /** What a writer handed over, as (replay, live) pairs. */
    private final List<List<String>> replays = new ArrayList<>();

    private final List<List<String>> lives = new ArrayList<>();

    private AdeTranscriptLog writer(TranscriptModel model) {
        return new AdeTranscriptLog(model, s -> s.replace("sk-secret", "[hidden]"), batch -> {
            replays.add(batch.replayLines());
            lives.add(batch.liveLines());
        });
    }

    /** The fixed time the tests' models stamp prompts and replies with. */
    private static final long T0 = 1_797_000_000_000L;

    private static List<Object> parsed(List<String> lines) {
        return lines.stream().map(TranscriptLog::parse).toList();
    }

    @Test
    void aTurnIsWrittenAsItsEntriesWhenItEnds() throws Exception {
        FxTestSupport.runOnFx(() -> {
            TranscriptModel model = new TranscriptModel(InstantSource.fixed(Instant.ofEpochMilli(T0)));
            model.add(new TranscriptEvent.Line("before the writer"));
            AdeTranscriptLog log = writer(model);
            model.add(new TranscriptEvent.Busy(true));
            model.add(new TranscriptEvent.UserPrompt("go sk-secret", null, false));
            model.add(new TranscriptEvent.Thought("th"));
            model.add(new TranscriptEvent.Thought("ink"));
            model.add(new TranscriptEvent.AgentText("Hel"));
            model.add(new TranscriptEvent.AgentText("lo"));
            model.add(new TranscriptEvent.ToolCall(
                    new AcpJson.ToolCall("t1", "Run", "execute", "pending", List.of(), "", "ls")));
            model.add(new TranscriptEvent.ToolCall(
                    new AcpJson.ToolCall("t1", null, null, "completed", List.of(), "a.txt", null)));
            model.add(new TranscriptEvent.Usage("1k")); // state: not the log's
            model.add(new TranscriptEvent.AgentText("Bye"));
            assertTrue(lives.isEmpty(), "nothing is written mid-turn before the flush delay");
            model.add(new TranscriptEvent.Busy(false));
            assertEquals(1, lives.size());
            assertEquals(List.of(), replays.getFirst());
            assertEquals(
                    List.of(
                            TranscriptEvent.UserPrompt.sentAt("go [hidden]", null, true, T0),
                            new TranscriptEvent.Thought("think"),
                            new TranscriptEvent.AgentText("Hello", T0),
                            new TranscriptEvent.ToolCall(new AcpJson.ToolCall(
                                    "t1", "Run", "execute", "completed", List.of(), "a.txt", "ls")),
                            new TranscriptEvent.AgentText("Bye", T0)),
                    parsed(lives.getFirst()));
            assertSame(model, log.model());
            log.flush();
            assertEquals(1, lives.size(), "nothing more to hand over");
        });
    }

    @Test
    void whatItIsMutedForIsNotWrittenAndAClosedWriterHearsNothing() throws Exception {
        FxTestSupport.runOnFx(() -> {
            TranscriptModel model = new TranscriptModel();
            AdeTranscriptLog log = writer(model);
            log.muted(() -> {
                assertTrue(log.muted());
                model.add(new TranscriptEvent.AgentText("from the log"));
            });
            assertFalse(log.muted());
            model.add(new TranscriptEvent.Line("new"));
            log.close();
            assertEquals(
                    List.of(List.of(new TranscriptEvent.Line("new"))),
                    lives.stream().map(l -> parsed(l)).toList());
            model.add(new TranscriptEvent.Line("after close"));
            log.flush();
            log.close();
            assertEquals(1, lives.size(), "closed: the model is not heard");
        });
    }

    @Test
    void aReplayAfterAClearIsHandedOverAsTheReplay() throws Exception {
        FxTestSupport.runOnFx(() -> {
            TranscriptModel model = new TranscriptModel(InstantSource.fixed(Instant.ofEpochMilli(T0)));
            writer(model);
            model.add(new TranscriptEvent.Line("kept"));
            model.clear(); // a resume that replays
            assertEquals(
                    List.of(List.of(new TranscriptEvent.Line("kept"))),
                    lives.stream().map(l -> parsed(l)).toList());
            model.add(new TranscriptEvent.Busy(true));
            model.add(new TranscriptEvent.UserPrompt("old", null, false));
            model.add(new TranscriptEvent.AgentText("old reply"));
            model.add(new TranscriptEvent.Busy(false));
            model.add(new TranscriptEvent.UserPrompt("new", null, false));
            model.add(new TranscriptEvent.Busy(false));
            assertEquals(3, lives.size());
            assertEquals(
                    List.of(
                            TranscriptEvent.UserPrompt.sentAt("old", null, true, T0),
                            new TranscriptEvent.AgentText("old reply", T0)),
                    parsed(replays.get(1)));
            assertEquals(List.of(), lives.get(1));
            assertEquals(List.of(TranscriptEvent.UserPrompt.sentAt("new", null, true, T0)), parsed(lives.get(2)));
        });
    }

    @Test
    void theLogIsWrittenOnlyForAChatTheCatalogHasAndAReplayOnlyIntoAnEmptyLog() throws Exception {
        SessionCatalog catalog = SessionCatalog.open(dir);
        SessionRecord r = SessionRecord.create("claude", dir.toString(), "chat", 1);
        catalog.add(r);
        String a = TranscriptLog.line(new TranscriptEvent.Line("a"), s -> s);
        String b = TranscriptLog.line(new TranscriptEvent.Line("b"), s -> s);
        String c = TranscriptLog.line(new TranscriptEvent.Line("c"), s -> s);
        assertNotNull(a);
        assertNotNull(b);
        assertNotNull(c);
        Path file = catalog.transcriptFile(r.id());
        AdeChatLogs.write(catalog, r.id(), List.of(a), List.of(b));
        AdeChatLogs.write(catalog, r.id(), List.of(a), List.of(c));
        assertEquals(
                List.of(new TranscriptEvent.Line("a"), new TranscriptEvent.Line("b"), new TranscriptEvent.Line("c")),
                TranscriptLog.read(file),
                "the second replay is not written: the log has the chat already");
        catalog.delete(r.id());
        AdeChatLogs.write(catalog, r.id(), List.of(), List.of(a));
        assertEquals(List.of(), TranscriptLog.read(file), "a late write does not bring a deleted chat's log back");
        AdeChatLogs.write(catalog, "../nope", List.of(), List.of(a)); // no such chat: nothing, no failure

        SessionRecord blocked = SessionRecord.create("claude", dir.toString(), "blocked", 2);
        catalog.add(blocked);
        java.nio.file.Files.createDirectories(catalog.transcriptFile(blocked.id())); // the log cannot be written
        AdeChatLogs.write(catalog, blocked.id(), List.of(), List.of(a)); // logged, not thrown
    }

    @Test
    void withNoCatalogYetALogReadsAsEmpty() throws Exception {
        Host host = new Host() {
            @Override
            public @Nullable SessionCatalog catalog() {
                return null;
            }
        };
        AdeChatLogs logs = new AdeChatLogs(host, s -> s);
        List<List<Object>> loaded = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            assertTrue(logs.fileOf("any") == null);
            logs.load("any", loaded::add);
            TranscriptModel model = new TranscriptModel();
            SessionRecord r = SessionRecord.create("claude", dir.toString(), "r", 1);
            assertFalse(logs.fill(r, model), "nothing was read");
        });
        assertEquals(List.of(List.of()), loaded);
    }

    @Test
    void aLogIsFedWithItsNotesAsLines() throws Exception {
        FxTestSupport.runOnFx(() -> {
            TranscriptModel model = new TranscriptModel();
            AdeChatLogs.feed(
                    model,
                    "Title",
                    List.of(
                            new TranscriptEvent.UserPrompt("p", null, true),
                            new TranscriptLog.Note("permission", "Run ls?"),
                            new TranscriptLog.Note("summary", "2"),
                            new TranscriptLog.Note("files", "A.java, b.txt"),
                            new TranscriptLog.Note("summary", "x"),
                            new TranscriptLog.Note("other", "plain"),
                            "not an entry",
                            new TranscriptLog.Note("summary", "1")));
            assertEquals("Title", model.title());
            List<String> lines = model.entries().stream()
                    .filter(e -> e instanceof TranscriptEvent.Line)
                    .map(e -> ((TranscriptEvent.Line) e).text())
                    .toList();
            assertEquals(
                    List.of(
                            tr("ade.log.asked", "Run ls?"),
                            tr("agent.summary.files", 2) + " · A.java, b.txt",
                            tr("agent.summary.files", 0),
                            "plain",
                            tr("agent.summary.files", 1)),
                    lines);
            assertInstanceOf(TranscriptEvent.UserPrompt.class, model.entries().getFirst());
        });
    }

    /**
     * C12 (ADE UI/UX review 2026-12-11): a plan asked for and how it was answered are written as their own lines, and a
     * closed session's preview shows them as the answered plan card, its turn's files as links, never "Asked for
     * permission".
     */
    @Test
    void aPlanAndItsAnswerAreLoggedAndAPreviewShowsTheAnsweredCardAndFileLinks() throws Exception {
        List<String> all = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            TranscriptModel model = new TranscriptModel(InstantSource.fixed(Instant.ofEpochMilli(T0)));
            AdeTranscriptLog log = writer(model);
            model.add(new TranscriptEvent.Busy(true));
            model.add(new TranscriptEvent.UserPrompt("Plan it", null, false));
            AcpJson.ToolCall exit = new AcpJson.ToolCall(
                    "exit-1", "Ready to code?", "switch_mode", "pending", List.of(), "1. Read\n2. Fix", null);
            long asked = model.askPermission(
                    new AcpJson.PermissionRequest("Ready to code?", AdeTranscriptFxTest.OPTIONS, exit), a -> {});
            model.settlePermission(asked, "allow");
            long summary = model.turnSummary(1, AdeTranscriptFxTest.actions(() -> {}));
            model.turnFiles(summary, List.of(new TranscriptEvent.FileChange(Path.of("/p/src/A.java"), false, 3, 1)));
            model.add(new TranscriptEvent.Busy(false));
            model.add(new TranscriptEvent.Busy(true));
            model.add(new TranscriptEvent.UserPrompt("Plan again", null, false));
            model.add(new TranscriptEvent.AgentText("1. Other plan"));
            long waited = model.planWait(new AcpJson.ModeInfo("plan", "Plan", ""), null, "1. Other plan");
            model.answerPlan(waited, TranscriptEvent.PlanOutcome.REJECT);
            model.add(new TranscriptEvent.Busy(false));
            log.close();
            lives.forEach(all::addAll);
        });
        assertTrue(all.stream().noneMatch(l -> l.contains("\"permission\"")), "a plan is no permission line: " + all);
        assertEquals(
                2, all.stream().filter(l -> l.contains("\"type\":\"plan\"")).count(), all.toString());
        assertEquals(2, all.stream().filter(l -> l.contains("\"planAnswered\"")).count(), all.toString());

        List<Object> shown = parsed(all);
        AtomicReference<AdeTranscript> view = new AtomicReference<>();
        FxTestSupport.runOnFx(() -> {
            TranscriptModel preview = new TranscriptModel();
            AdeChatLogs.feed(preview, "Past", shown, true);
            assertTrue(
                    preview.entries().stream()
                            .noneMatch(e -> e instanceof TranscriptEvent.Line l
                                    && l.text().startsWith(tr("ade.log.asked", ""))),
                    "no \"Asked for permission\"");
            assertFalse(preview.planWaits(), "nothing waits in a preview");
            AdeTranscript t = new AdeTranscript(preview, loc -> {});
            t.attach();
            view.set(t);
            List<AdeTranscriptEntry.Permission> plans = t.entries().stream()
                    .filter(e -> e instanceof AdeTranscriptEntry.Permission)
                    .map(e -> (AdeTranscriptEntry.Permission) e)
                    .toList();
            assertEquals(2, plans.size());
            assertTrue(plans.stream().allMatch(p -> p.plan && p.settled), "answered plan cards");
            assertEquals(TranscriptEvent.PlanOutcome.IMPLEMENT, plans.get(0).planOutcome());
            assertEquals(TranscriptEvent.PlanOutcome.REJECT, plans.get(1).planOutcome());
            AdeTranscriptEntry.Summary turn = t.entries().stream()
                    .filter(e -> e instanceof AdeTranscriptEntry.Summary)
                    .map(e -> (AdeTranscriptEntry.Summary) e)
                    .findFirst()
                    .orElseThrow();
            assertEquals(
                    List.of(Path.of("/p/src/A.java")),
                    java.util.Objects.requireNonNull(turn.files).stream()
                            .map(TranscriptEvent.FileChange::file)
                            .toList(),
                    "its files, linked");
            assertNull(t.turnCards().turnActions(), "a closed session's turn offers no Review or Undo");
        });
        assertNotNull(view.get());
    }

    /** A window with no FX parts: the catalog in {@link #dir}, its records, and what it was told. */
    private class Host implements AdeChatLogs.Host {
        final SessionCatalog catalog = SessionCatalog.open(dir);
        final List<String> said = new ArrayList<>();

        @Nullable
        String typed;

        final List<String> found = new ArrayList<>();

        @Override
        public void onCatalog(Consumer<SessionCatalog> task) {
            task.accept(catalog);
        }

        @Override
        public SessionCatalog catalog() {
            return catalog;
        }

        @Override
        public List<SessionRecord> records() {
            return catalog.list();
        }

        @Override
        public String titleOf(SessionRecord record) {
            return record.title();
        }

        @Override
        public void say(@Nullable String text) {
            said.add(String.valueOf(text));
        }

        @Override
        public void promptText(String title, String label, String initial, Consumer<String> onAccept) {
            String t = typed;
            if (t != null) {
                onAccept.accept(t);
            }
        }

        @Override
        public @Nullable Window window() {
            return null;
        }

        @Override
        public @Nullable OverlayHost overlay() {
            return null;
        }

        @Override
        public void showFound(SessionRecord record, String query) {
            found.add(record.id() + ":" + query);
        }

        @Override
        public void openLocation(AcpJson.Location location) {}
    }

    @Test
    void aChatWrittenHereIsReadFilledAndSearched() throws Exception {
        Host host = new Host();
        SessionRecord one = SessionRecord.create("claude", dir.toString(), "one", 1);
        SessionRecord two = SessionRecord.create("claude", dir.toString(), "two", 2);
        host.catalog.add(one);
        host.catalog.add(two);
        AdeChatLogs logs = new AdeChatLogs(host, s -> s);
        FxTestSupport.runOnFx(() -> {
            TranscriptModel model = new TranscriptModel();
            logs.track(one.id(), model);
            logs.track(one.id(), model); // once per model
            model.add(new TranscriptEvent.UserPrompt("find the needle", null, false));
            model.add(new TranscriptEvent.AgentText("a NEEDLE here"));
            logs.flushAll();
        });
        assertEquals(
                2, TranscriptLog.read(host.catalog.transcriptFile(one.id())).size(), "written once");

        List<List<Object>> loaded = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            logs.load(one.id(), loaded::add);
            logs.load(two.id(), loaded::add);
        });
        assertEquals(2, loaded.getFirst().size());
        assertEquals(List.of(), loaded.get(1), "no log yet");

        FxTestSupport.runOnFx(() -> {
            TranscriptModel reopened = new TranscriptModel();
            logs.track(one.id(), reopened);
            assertTrue(logs.fill(one, reopened), "the log read for the closed view fills the chat");
            assertEquals("one", reopened.title());
            assertEquals(
                    2,
                    reopened.entries().stream()
                            .filter(e -> !(e instanceof TranscriptEvent.Title))
                            .count());
            assertFalse(logs.fill(one, reopened), "once");
            logs.load(one.id(), shown -> {});
            TranscriptModel untracked = new TranscriptModel();
            assertTrue(logs.fill(one, untracked), "a model with no writer is filled too");
            assertEquals("one", untracked.title());
            assertFalse(logs.fill(two, new TranscriptModel()), "nothing read for it");
            logs.flushAll();
        });
        assertEquals(
                2, TranscriptLog.read(host.catalog.transcriptFile(one.id())).size(), "the fill is not written");

        List<AdeChatLogs.Found> found = new ArrayList<>();
        FxTestSupport.runOnFx(() -> logs.search("needle", found::addAll));
        assertEquals(2, found.size());
        assertEquals(one.id(), found.getFirst().record().id());
        assertEquals("prompt", found.getFirst().hit().kind());

        host.typed = "nothing like it";
        FxTestSupport.runOnFx(logs::searchSessions);
        assertEquals(List.of(tr("ade.search.none", "nothing like it")), host.said);
        host.typed = " ";
        FxTestSupport.runOnFx(logs::searchSessions);
        assertEquals(1, host.said.size(), "no words: no search");
        host.typed = "needle";
        FxTestSupport.runOnFx(logs::searchSessions); // found, but no window to list them in
        assertEquals(1, host.said.size());
    }

    /**
     * The writers are kept by model in a weak map: a writer holding its model strongly kept every chat's transcript
     * for the window's life.
     */
    @Test
    void aTrackedModelIsCollectedOnceItsChatIsLetGo() throws Exception {
        AdeChatLogs logs = new AdeChatLogs(new Host(), s -> s);
        java.lang.ref.ReferenceQueue<TranscriptModel> gone = new java.lang.ref.ReferenceQueue<>();
        java.lang.ref.WeakReference<TranscriptModel> ref = FxTestSupport.callOnFx(() -> {
            TranscriptModel model = new TranscriptModel();
            logs.track("let-go", model);
            model.add(new TranscriptEvent.Line("a"));
            logs.flushAll();
            return new java.lang.ref.WeakReference<>(model, gone);
        });
        boolean collected = false;
        for (int attempt = 0; attempt < 40 && !collected; attempt++) {
            FxTestSupport.runOnFx(() -> {}); // drain the FX queue: a pending flush can hold the last edge
            System.gc();
            collected = gone.remove(50) != null; // waits for the reference itself to be cleared
        }
        assertTrue(collected && ref.get() == null, "the chat's transcript is not kept by its log writer");
    }

    @Test
    void theRedactorHidesTheKeysThisEditorKnows() {
        com.editora.config.Settings settings = new com.editora.config.Settings();
        settings.setApiKeyFor(com.editora.ai.AiProvider.ANTHROPIC, "zz-known-key-123456");
        String out = AdeChatLogs.redactor(settings).apply("key zz-known-key-123456 here");
        assertFalse(out.contains("zz-known-key-123456"), out);
    }

    /** G6: of the agent's named messages only the last of a turn is written: where a rewind of the next prompt resumes. */
    @Test
    void onlyTheLastMessageMarkOfATurnIsWritten() throws Exception {
        FxTestSupport.runOnFx(() -> {
            TranscriptModel model = new TranscriptModel(InstantSource.fixed(Instant.ofEpochMilli(T0)));
            writer(model);
            model.add(new TranscriptEvent.Busy(true));
            model.add(new TranscriptEvent.UserPrompt("go", null, false).sentAs("p-1", false));
            model.add(new TranscriptEvent.AgentText("a"));
            model.add(new TranscriptEvent.MessageMark("m-1"));
            model.add(new TranscriptEvent.AgentText("b"));
            model.add(new TranscriptEvent.MessageMark("m-2"));
            model.add(new TranscriptEvent.UserPrompt("also", null, false).sentAs("p-1b", true));
            model.add(new TranscriptEvent.MessageMark("m-3"));
            model.add(new TranscriptEvent.MessageMark("m-4"));
            model.add(new TranscriptEvent.Busy(false));
            List<Object> written = parsed(lives.getLast());
            assertEquals(
                    List.of(new TranscriptEvent.MessageMark("m-2"), new TranscriptEvent.MessageMark("m-4")),
                    written.stream()
                            .filter(e -> e instanceof TranscriptEvent.MessageMark)
                            .toList(),
                    "the last before the prompt sent during the turn, and the turn's last: " + written);
            TranscriptEvent.UserPrompt during = (TranscriptEvent.UserPrompt) written.stream()
                    .filter(e -> e instanceof TranscriptEvent.UserPrompt p && p.duringTurn())
                    .findFirst()
                    .orElseThrow();
            assertEquals("p-1b", during.messageId());
        });
    }
}
