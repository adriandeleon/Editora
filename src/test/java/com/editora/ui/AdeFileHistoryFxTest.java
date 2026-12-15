package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.history.HistoryRevision;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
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
 * A file's history by turn in the ADE's Diff pane (T3 of docs/ade-ide-tools.md), with a real ADE window, session and
 * Local History: the strip of a file a turn changed and then someone changed outside, the diff of two points, Restore
 * This File to Here with its Local History copy, the one line the agent's next prompt carries (D3), and that History
 * reads nothing once it is closed.
 */
@Tag("fx")
class AdeFileHistoryFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        if (fx != null) {
            FxTestSupport.runOnFx(() -> {
                AdeController ade = fx.ade();
                if (ade != null) {
                    ade.saveForQuit();
                    ade.stage().close();
                }
            });
            fx.dispose();
        }
    }

    /**
     * Opens the ADE on a Git project holding a.txt as "v0", so each turn's start and end are checkpointed (H4) as in a
     * real project: History takes the text a turn left from its end checkpoint.
     */
    private AdeSessions openAde() throws Exception {
        project = Files.createDirectories(dir.resolve("project")).toRealPath();
        git(project, "init", "-q");
        git(project, "config", "user.email", "t@example.com");
        git(project, "config", "user.name", "T");
        git(project, "config", "commit.gpgsign", "false");
        Files.writeString(project.resolve("a.txt"), "v0\n", StandardCharsets.UTF_8);
        git(project, "add", "-A");
        git(project, "commit", "-q", "-m", "init");
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            shared.getTrustStore().trust(project);
        });
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> fx.ade() != null
                        && fx.ade().isBuilt()
                        && fx.ade().content() instanceof AdeSessions s
                        && s.catalog() != null),
                "the ADE window built");
        return FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean holds(Path file, String text) {
        try {
            return Files.readString(file, StandardCharsets.UTF_8).equals(text);
        } catch (Exception e) {
            return false;
        }
    }

    private static void awaitDone(AdeSessions sessions, String id, int turns) throws InterruptedException {
        Await.until(
                () -> onFx(() -> {
                    SessionCatalog catalog = sessions.catalog();
                    AdeChat chat = sessions.chat(id);
                    return catalog != null
                            && chat != null
                            && catalog.find(id).orElseThrow().status() == SessionRecord.Status.DONE
                            && chat.transcript().turn() == turns
                            && !chat.transcript().busy();
                }),
                "turn " + turns + " done");
    }

    /** Starts a session whose first prompt has the agent write {@code file}, and waits for the turn to end. */
    private String firstTurnWrites(AdeSessions sessions, Path file) throws Exception {
        String first = "#write " + file;
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, first));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        Await.until(() -> holds(file, "written by the agent\n"), "turn 1 wrote the file");
        awaitDone(sessions, id, 1);
        return id;
    }

    /** Files {@code text} as a Local History copy of {@code file} saved in the IDE, as a save after the turn makes. */
    private void savedInTheIde(AdeSessions sessions, Path file, String text) throws Exception {
        CompletableFuture<Boolean> kept = new CompletableFuture<>();
        FxTestSupport.runOnFx(() -> sessions.chatOwner()
                .history()
                .recordDurably(file, text, project, HistoryRevision.REASON_SAVE, kept::complete));
        assertTrue(kept.get(10, TimeUnit.SECONDS), "the copy is kept");
    }

    /** Shows the Diff pane on every turn's changes, selects {@code file}'s row once listed, and opens its History. */
    private AdeDiffPane openHistory(AdeSessions sessions, Path file) throws Exception {
        FxTestSupport.runOnFx(() -> sessions.sidePanes().review(null));
        AdeDiffPane diff =
                FxTestSupport.callOnFx(() -> (AdeDiffPane) sessions.sidePanes().pane("diff"));
        assertNotNull(diff);
        Await.until(
                () -> onFx(() -> diff.rows().stream()
                        .anyMatch(r ->
                                r instanceof AdeDiffPane.FileRow f && f.file().equals(file))),
                "the file's row listed");
        FxTestSupport.runOnFx(() -> {
            assertTrue(diff.historyOffered(file), "its row offers History: a turn changed it");
            assertFalse(diff.historyOffered(project.resolve("other.txt")), "a file no turn changed does not");
            AdeDiffPane.Row row = diff.rows().stream()
                    .filter(r -> r instanceof AdeDiffPane.FileRow f && f.file().equals(file))
                    .findFirst()
                    .orElseThrow();
            diff.list().getSelectionModel().select(row);
            diff.historyOfSelected();
            assertTrue(diff.history().isOpen());
            assertTrue(diff.history().view().isVisible(), "shown in the list's place");
            assertFalse(diff.list().isVisible());
        });
        return diff;
    }

    @Test
    void theStripShowsTheTurnAndTheVersionsChangedOutsideAndRestorePutsTheFileBackAndTellsTheAgent() throws Exception {
        AdeSessions sessions = openAde();
        Path a = project.resolve("a.txt");
        String id = firstTurnWrites(sessions, a);
        // Changed outside the session: saved once in the IDE (a Local History copy), then again on disk.
        savedInTheIde(sessions, a, "outside one\n");
        Files.writeString(a, "outside two\n", StandardCharsets.UTF_8);
        // The IDE window opened the file the agent wrote as a background tab: History reads its text, so the change
        // on disk must have reached the tab first.
        AgentSession session = FxTestSupport.callOnFx(() -> sessions.chat(id).agentSession());
        Await.until(() -> "outside two\n".equals(textNow(session, a)), "the open tab reloaded the change on disk");

        AdeDiffPane diff = openHistory(sessions, a);
        AdeFileHistoryPanel history = FxTestSupport.callOnFx(diff::history);
        Await.until(() -> onFx(() -> history.labels().size() == 4), "the strip read");
        FxTestSupport.runOnFx(() -> {
            assertEquals(
                    List.of(
                            tr("ade.fileHistory.before"),
                            tr("ade.fileHistory.turn", 1),
                            tr("ade.fileHistory.outside"),
                            tr("ade.fileHistory.now")),
                    history.labels());
            assertEquals("outside one\n", history.points().get(2).text(), "from Local History");
            // At first: all the session did, and since, to the file: before the session against now.
            assertEquals(0, history.here());
            assertEquals(3, history.other());
            assertEquals(List.of("- v0", "+ outside two"), history.diffLines());
            // Two points chosen show their diff: before the session, then the turn.
            history.choose(1);
            assertEquals(List.of("- v0", "+ written by the agent"), history.diffLines());
            assertTrue(history.summaryText()
                    .startsWith(tr(
                            "ade.fileHistory.compare", tr("ade.fileHistory.before"), tr("ade.fileHistory.turn", 1))));
            // The turn against the version changed outside after it.
            history.choose(2);
            assertEquals(List.of("- written by the agent", "+ outside one"), history.diffLines());
            // Now is not a point to restore to.
            history.choose(3);
            assertTrue(history.restoreButton().isDisable());
            // Back to the turn: Restore This File to Here.
            history.choose(1);
            assertFalse(history.restoreButton().isDisable());
            history.restoreButton().fire();
        });
        Await.until(() -> holds(a, "written by the agent\n"), "the file is back as the turn left it");

        // Local History kept the text the restore replaced, filed as a restore's copy.
        Await.until(() -> onFx(() -> !restoreCopies(sessions, a).isEmpty()), "the restore's Local History copy filed");
        List<HistoryRevision> copies = FxTestSupport.callOnFx(() -> restoreCopies(sessions, a));
        assertEquals(1, copies.size());
        String copied = FxTestSupport.callOnFx(
                        () -> sessions.chatOwner().fileHistory().text(copies.getFirst()))
                .get(10, TimeUnit.SECONDS);
        assertEquals("outside two\n", copied);

        // The strip read again: the restore's copy is a version changed outside, and now is the turn's text.
        Await.until(() -> onFx(() -> history.labels().size() == 5), "the strip read again");
        FxTestSupport.runOnFx(() -> {
            assertEquals("outside two\n", history.points().get(3).text());
            assertEquals("written by the agent\n", history.points().getLast().text());
            AdeChat chat = sessions.chat(id);
            assertNotNull(chat.rewindNote, "the agent is told with the next prompt");
            assertEquals(tr("ade.fileHistory.agent.turn", "a.txt", 1), chat.rewindNote);
        });

        // The chat was not rewound: the next prompt goes on from turn 1, carrying the one line (D3).
        FxTestSupport.runOnFx(() -> sessions.send("go on #echo"));
        awaitDone(sessions, id, 2);
        FxTestSupport.runOnFx(() -> {
            TranscriptModel model = sessions.chat(id).transcript();
            TranscriptEvent.UserPrompt second = model.entries().stream()
                    .filter(e -> e instanceof TranscriptEvent.UserPrompt p && p.turn() == 2)
                    .map(e -> (TranscriptEvent.UserPrompt) e)
                    .findFirst()
                    .orElseThrow();
            assertEquals("go on #echo", second.text());
            assertNotNull(second.context());
            assertTrue(
                    second.context().contains(tr("ade.fileHistory.agent.turn", "a.txt", 1)),
                    "shown under the prompt: " + second.context());
            assertTrue(model.lastReply().contains("Note from Editora"), "and sent: " + model.lastReply());
            assertNull(sessions.chat(id).rewindNote, "said once");
            assertTrue(sessions.view().rewoundTurns().isEmpty(), "no turn was rewound");
        });
    }

    /**
     * The Local History copy a restore files answers on the FX thread, where the restore goes on: once a copy was
     * written, it answered on the config writer's thread, and the file was put back from there.
     */
    @Test
    void theCopyBeforeARestoreAnswersOnTheFxThread() throws Exception {
        AdeSessions sessions = openAde();
        Path a = project.resolve("a.txt");
        CompletableFuture<Boolean> answered = new CompletableFuture<>();
        FxTestSupport.runOnFx(() -> sessions.chatOwner()
                .fileHistory()
                .copy(
                        project,
                        a,
                        "a text no copy holds\n",
                        kept -> answered.complete(kept && javafx.application.Platform.isFxApplicationThread())));
        assertTrue(answered.get(10, TimeUnit.SECONDS), "kept, and answered on the FX thread");
        assertEquals(1, FxTestSupport.callOnFx(() -> restoreCopies(sessions, a)).size(), "the copy was written");
    }

    @Test
    void historyClosesWhenThePaneHidesAndReadsNothingOnceClosed() throws Exception {
        AdeSessions sessions = openAde();
        Path a = project.resolve("a.txt");
        String id = firstTurnWrites(sessions, a);
        AdeDiffPane diff = openHistory(sessions, a);
        AdeFileHistoryPanel history = FxTestSupport.callOnFx(diff::history);
        Await.until(() -> onFx(() -> history.labels().size() == 3), "the strip read");
        // Nothing to restore over itself: the turn's text is the file now.
        FxTestSupport.runOnFx(() -> {
            history.choose(1);
            history.restore();
            assertTrue(holds(a, "written by the agent\n"));
        });

        // Another pane shown: the Diff pane hides, and History closes with it.
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeWindow.paneCommand("files")));
        int read = FxTestSupport.callOnFx(() -> {
            assertFalse(history.isOpen(), "closed when the pane hides");
            assertTrue(history.points().isEmpty(), "it holds nothing");
            return history.readings();
        });
        FxTestSupport.runOnFx(() -> sessions.send("again #echo"));
        awaitDone(sessions, id, 2);
        FxTestSupport.runOnFx(() -> assertEquals(read, history.readings(), "a turn's end reads nothing"));

        // Shown again, the pane lists its changes; History waits to be opened (Esc closes it).
        diff = openHistory(sessions, a);
        AdeDiffPane shown = diff;
        Await.until(() -> onFx(() -> history.labels().size() == 3), "read again on opening");
        FxTestSupport.runOnFx(() -> {
            javafx.event.Event.fireEvent(
                    history.view(),
                    new javafx.scene.input.KeyEvent(
                            javafx.scene.input.KeyEvent.KEY_PRESSED,
                            "",
                            "",
                            javafx.scene.input.KeyCode.ESCAPE,
                            false,
                            false,
                            false,
                            false));
            assertFalse(history.isOpen(), "Esc closes it");
            assertTrue(shown.list().isVisible(), "the list is back");
        });
    }

    private static void git(Path dir, String... args) throws Exception {
        List<String> command = new java.util.ArrayList<>(List.of("git"));
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command)
                .directory(dir.toFile())
                .redirectErrorStream(true)
                .start();
        String out = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (process.waitFor() != 0) {
            throw new AssertionError("git " + String.join(" ", args) + " failed: " + out);
        }
    }

    /** {@code file}'s text as the session reads it (its open tab's, else the disk's); null when unreadable. */
    private static String textNow(AgentSession session, Path file) {
        try {
            return session.textNow(file);
        } catch (Exception e) {
            return null;
        }
    }

    /** The Local History copies of {@code file} a restore filed. FX thread. */
    private List<HistoryRevision> restoreCopies(AdeSessions sessions, Path file) {
        return sessions.chatOwner().fileHistory().revisions(project, file).stream()
                .filter(r -> r.reason().equals(HistoryRevision.REASON_RESTORE))
                .toList();
    }
}
