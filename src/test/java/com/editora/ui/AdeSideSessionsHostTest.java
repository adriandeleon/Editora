package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;

import com.editora.agent.AcpAgentRegistry;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import com.editora.session.SessionRecord.StartedBy;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link AdeSideSessions} against a real catalog and a recorded window (docs/ade-side-sessions.md, S2): a parent not
 * live here gets its note in its log; after a relaunch its next prompt still hears every side session that ended a
 * turn since its {@code notesSeenAt}; New Side Session with no chat, or before the catalog is read, says so.
 */
@Tag("fx") // the notes are delivered on the FX thread
class AdeSideSessionsHostTest {

    @TempDir
    Path config;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private java.util.function.Function<SessionRecord, int @Nullable []> realStat;

    @AfterEach
    void restore() {
        if (realStat != null) {
            AdeSideSessions.diffStat = realStat;
        }
    }

    /** The window as AdeSideSessions sees it, recording what it is asked to do. */
    private static final class Recorded implements AdeSideSessions.Host {
        @Nullable
        SessionCatalog catalog;

        final Map<String, TranscriptModel> live = new HashMap<>();
        final List<String> logged = new ArrayList<>();
        final List<String> said = new ArrayList<>();
        final List<String> started = new ArrayList<>();

        AdeNewSessionDialog.@Nullable Request answer;

        Recorded(@Nullable SessionCatalog catalog) {
            this.catalog = catalog;
        }

        @Override
        public Optional<SessionRecord> record(String id) {
            return catalog == null ? Optional.empty() : catalog.find(id);
        }

        @Override
        public @Nullable SessionCatalog catalog() {
            return catalog;
        }

        /** Changes held back, as the real catalog writes them later on its own thread; null: written at once. */
        @Nullable
        List<Runnable> held;

        @Override
        public void update(String id, UnaryOperator<SessionRecord> change) {
            SessionCatalog open = catalog;
            if (open == null) {
                return;
            }
            List<Runnable> later = held;
            if (later != null) {
                later.add(() -> open.update(id, change));
            } else {
                open.update(id, change);
            }
        }

        @Override
        public @Nullable TranscriptModel liveTranscript(String id) {
            return live.get(id);
        }

        @Override
        public boolean showing(String id) {
            return false;
        }

        @Override
        public void appendToLog(String id, TranscriptEvent event) {
            logged.add(id + " " + ((TranscriptEvent.SideNote) event).status());
        }

        @Override
        public AdeWindow.Echo echo() {
            return new AdeWindow.Echo() {
                @Override
                public void say(@Nullable String text) {
                    said.add(String.valueOf(text));
                }

                @Override
                public void sayWithAction(String text, String action, Runnable run) {
                    said.add(text);
                }
            };
        }

        @Override
        public Optional<AdeNewSessionDialog.Request> ask(AdeSideSessions.Offer offer) {
            return Optional.ofNullable(answer);
        }

        @Override
        public void start(AdeNewSessionDialog.Request request, String parentId) {
            started.add(parentId + " " + request.prompt());
        }

        @Override
        public javafx.stage.@Nullable Window window() {
            return null;
        }
    }

    private static SessionRecord chat(String title, long at) {
        return SessionRecord.create("claude", "/work/p", title, at);
    }

    @Test
    void aParentNotLiveHereGetsItsNoteInItsLogAndIsMarkedUnread() throws Exception {
        realStat = AdeSideSessions.diffStat;
        AdeSideSessions.diffStat = r -> null; // no worktree: the size is not known
        SessionCatalog catalog = new SessionCatalog(config);
        SessionRecord parent = chat("plan", 1_000);
        SessionRecord child = chat("port", 2_000).withParent(parent.id(), StartedBy.USER);
        catalog.add(parent);
        catalog.add(child);
        Recorded window = new Recorded(catalog);
        AdeSideSessions sides = FxTestSupport.callOnFx(() -> new AdeSideSessions(window));

        FxTestSupport.runOnFx(() -> sides.turnEnded(child.id(), SessionRecord.Status.DONE, "All green."));
        Await.until(() -> !window.logged.isEmpty(), "the note written to the parent's log");
        assertEquals(List.of(parent.id() + " DONE"), window.logged);
        // deliver() writes the log line and then marks the parent unread, in one FX runnable: the log line is seen from
        // this thread before the mark is made, so reading the mark at once raced it (failed in a full verify,
        // 2026-12-11). Wait for the mark itself.
        Await.until(() -> catalog.find(parent.id()).orElseThrow().unread(), "a parent not shown is marked unread");
        TranscriptEvent.SideNote note =
                FxTestSupport.callOnFx(() -> sides.unheard(parent.id())).getFirst();
        assertEquals(-1, note.added(), "no size known, none said");

        // A top chat's turn, or a deleted child's, gives no note.
        FxTestSupport.runOnFx(() -> {
            sides.turnEnded(parent.id(), SessionRecord.Status.DONE, "x");
            sides.turnEnded("gone", SessionRecord.Status.DONE, "x");
            sides.needsYou(parent.id());
            sides.needsYou("gone");
        });
        assertEquals(1, window.logged.size());

        // Waiting on you: a note too, to the live transcript when the parent is live here.
        TranscriptModel live = new TranscriptModel();
        window.live.put(parent.id(), live);
        FxTestSupport.runOnFx(() -> sides.needsYou(child.id()));
        assertTrue(live.entries().stream().anyMatch(e -> e instanceof TranscriptEvent.SideNote n && n.needsYou()));

        // An archived parent hears nothing more; forgetting it drops what was kept for it.
        catalog.archive(parent.id(), true);
        FxTestSupport.runOnFx(() -> sides.needsYou(child.id()));
        assertEquals(1, live.entries().size());
        FxTestSupport.runOnFx(() -> sides.forget(parent.id()));
        assertTrue(FxTestSupport.callOnFx(() -> sides.unheard(parent.id())).isEmpty());
    }

    @Test
    void aNoteHeardIsNotHeardAgainWhileTheCatalogStillWritesItsTurnsEnd() throws Exception {
        realStat = AdeSideSessions.diffStat;
        AdeSideSessions.diffStat = r -> null;
        SessionCatalog catalog = new SessionCatalog(config);
        SessionRecord parent = chat("plan", 1_000);
        catalog.add(parent);
        Recorded window = new Recorded(catalog);
        window.live.put(parent.id(), new TranscriptModel());
        AdeSideSessions sides = FxTestSupport.callOnFx(() -> new AdeSideSessions(window));
        // The side session's turn ends: the catalog stamps its record later than the note's time, and the parent's
        // notesSeenAt is written later still.
        SessionRecord child = chat("port", 1_500).withParent(parent.id(), StartedBy.AGENT);
        catalog.add(child);
        FxTestSupport.runOnFx(() -> sides.turnEnded(child.id(), SessionRecord.Status.DONE, "Done."));
        Await.until(() -> onFx(() -> !sides.unheard(parent.id()).isEmpty()), "the note delivered");
        catalog.update(child.id(), r -> r.withStatus(SessionRecord.Status.DONE).withUpdatedAt(Long.MAX_VALUE - 1));

        window.held = new ArrayList<>();
        AdeSideSessions.Notes notes = FxTestSupport.callOnFx(() -> sides.notesFor(parent.id()));
        assertNotNull(notes);
        assertEquals(1, notes.count(), "the note once, not again from the catalog");
        FxTestSupport.runOnFx(() -> sides.heard(parent.id(), notes.upTo()));
        assertNull(FxTestSupport.callOnFx(() -> sides.notesFor(parent.id())), "heard: not sent, nor woken for, again");
        window.held.forEach(Runnable::run);
        assertNull(FxTestSupport.callOnFx(() -> sides.notesFor(parent.id())), "nor once the catalog has it all");
    }

    private static boolean onFx(java.util.concurrent.Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    @Test
    void afterARelaunchTheNextPromptHearsEveryChildThatEndedSinceNotesSeenAt() throws Exception {
        SessionCatalog catalog = new SessionCatalog(config);
        SessionRecord parent = chat("plan", 1_000).withNotesSeenAt(5_000);
        catalog.add(parent);
        catalog.add(chat("heard", 4_000).withParent(parent.id(), StartedBy.USER).withStatus(SessionRecord.Status.DONE));
        catalog.add(chat("ended", 6_000)
                .withParent(parent.id(), StartedBy.USER)
                .withStatus(SessionRecord.Status.FAILED)
                .withLastRecap("It broke."));
        catalog.add(chat("working", 7_000)
                .withParent(parent.id(), StartedBy.USER)
                .withStatus(SessionRecord.Status.WORKING));
        catalog.add(chat("put away", 8_000)
                .withParent(parent.id(), StartedBy.USER)
                .withStatus(SessionRecord.Status.DONE)
                .withArchived(true));
        AdeSideSessions sides = FxTestSupport.callOnFx(() -> new AdeSideSessions(new Recorded(catalog)));

        AdeSideSessions.Notes notes = FxTestSupport.callOnFx(() -> sides.notesFor(parent.id()));
        assertNotNull(notes);
        assertEquals(1, notes.count(), "only the turn that ended since, not archived: " + notes.text());
        assertTrue(notes.text().contains("\"ended\""));
        assertTrue(notes.text().contains("It broke."), "its recap quoted");

        FxTestSupport.runOnFx(() -> sides.heard(parent.id(), notes.upTo()));
        Await.until(
                () -> catalog.find(parent.id()).orElseThrow().notesSeenAt() >= notes.upTo(), "notesSeenAt moved on");
        assertNull(FxTestSupport.callOnFx(() -> sides.notesFor(parent.id())), "not heard twice");
        assertNull(FxTestSupport.callOnFx(() -> sides.notesFor("gone")));
    }

    @Test
    void newSideSessionSaysWhyWhenThereIsNoChatOrNoCatalogAndStartsWhatTheDialogAnswers() throws Exception {
        Recorded none = new Recorded(null);
        AdeSideSessions early = FxTestSupport.callOnFx(() -> new AdeSideSessions(none));
        FxTestSupport.runOnFx(() -> {
            early.newSideSession(null);
            early.newSideSession(chat("plan", 1));
        });
        assertEquals(List.of(tr("ade.session.noneSelected"), tr("ade.catalog.opening")), none.said);

        SessionCatalog catalog = new SessionCatalog(config);
        SessionRecord parent = chat("plan", 1_000);
        catalog.add(parent);
        Recorded window = new Recorded(catalog);
        AdeSideSessions sides = FxTestSupport.callOnFx(() -> new AdeSideSessions(window));
        FxTestSupport.runOnFx(() -> sides.newSideSession(parent)); // cancelled
        assertTrue(window.started.isEmpty());
        window.answer = new AdeNewSessionDialog.Request(Path.of("/work/p"), AcpAgentRegistry.AgentDef.CLAUDE, "go");
        FxTestSupport.runOnFx(() -> sides.newSideSession(parent));
        assertEquals(List.of(parent.id() + " go"), window.started);
    }
}
