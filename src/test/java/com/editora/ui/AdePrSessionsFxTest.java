package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicInteger;

import javafx.scene.layout.BorderPane;
import javafx.scene.layout.VBox;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.github.PrDraft;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE window's pull-request parts with a fake forge (docs/ade-side-panes.md, "The PR pane"): the banner over the
 * shown chat's transcript, Fix checks drafting into the composer without sending, Open PR writing the catalog record,
 * and a merged pull request archiving its chat, undoably, with its worktree left alone.
 */
@Tag("fx")
class AdePrSessionsFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;
    private final FakePrHost host = new FakePrHost();
    private final AtomicInteger questions = new AtomicInteger();

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        AdeSessions.prHostForTest = null;
        Confirm.answerWith(null);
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

    private AdeSessions openAde() throws Exception {
        project = Files.createDirectories(dir.resolve("project"));
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            shared.getTrustStore().trust(project);
        });
        AdeSessions.prHostForTest = w -> host;
        Confirm.answerWith(q -> {
            questions.incrementAndGet(); // a worktree's removal would ask: archiving on merge never does
            return false;
        });
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> fx.ade() != null
                        && fx.ade().isBuilt()
                        && fx.ade().content() instanceof AdeSessions s
                        && s.catalog() != null),
                "the ADE window built and its session list read");
        AdeSessions sessions =
                FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
        FxTestSupport.runOnFx(() -> sessions.prWatch.delayForTest = 60_000); // no poll during a test
        return sessions;
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private String startChat(AdeSessions sessions, String prompt) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, prompt));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        return FxTestSupport.callOnFx(sessions::shownId);
    }

    private static SessionRecord recordOf(AdeSessions sessions, String id) {
        return ListedChats.recordOf(sessions, id);
    }

    private static void awaitDone(AdeSessions sessions, String id) throws InterruptedException {
        Await.until(() -> recordOf(sessions, id).status() == SessionRecord.Status.DONE, "the chat's turn ended");
    }

    /**
     * The witness that no archive was written: catalog writes land in order, so once a later write is in the list,
     * an archive asked for before it would be too.
     */
    private static void landed(AdeSessions sessions, String id, String marker) throws Exception {
        FxTestSupport.runOnFx(() -> sessions.update(id, r -> r.withLastRecap(marker)));
        Await.until(() -> marker.equals(recordOf(sessions, id).lastRecap()), "the later catalog write landed");
    }

    private static long prompts(AdeSessions sessions, String id) throws Exception {
        return FxTestSupport.callOnFx(() -> sessions.chat(id).transcript().entries().stream()
                .filter(e -> e instanceof TranscriptEvent.UserPrompt)
                .count());
    }

    @Test
    void theBannerSitsOverTheTranscriptAndFixChecksDraftsWithoutSending() throws Exception {
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "hello #echo");
        awaitDone(sessions, id);
        FxTestSupport.runOnFx(() -> assertFalse(sessions.prBanner().isVisible(), "no pull request: no banner"));

        host.status = FakePrHost.open(12, FakePrHost.check("build", "fail"), FakePrHost.check("lint", "pass"));
        FxTestSupport.runOnFx(() -> sessions.update(id, r -> r.withPullRequest(12, "github")));
        Await.until(() -> onFx(() -> sessions.prBanner().isVisible()), "the banner shows the pull request");
        FxTestSupport.runOnFx(() -> {
            // Under the session header (#2204), over the shown chat's transcript; found from the banner up, so a
            // split view's side (#2207) needs no other form.
            VBox top = (VBox) sessions.prBanner().getParent();
            assertEquals(
                    List.of(sessions.header(), sessions.prBanner()),
                    List.copyOf(top.getChildren()),
                    "under the session header");
            assertSame(sessions.view(), ((BorderPane) top.getParent()).getCenter(), "over the transcript");
            assertTrue(
                    sessions.prBanner().text().contains("#12"),
                    sessions.prBanner().text());
            assertTrue(sessions.prBanner().fixOffered());
        });

        long before = prompts(sessions, id);
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeSessions.FIX_CHECKS));
        String drafted = FxTestSupport.callOnFx(() -> sessions.composer().text());
        assertTrue(drafted.startsWith(tr("ade.pr.fix.prompt", "#12", "build")), drafted);
        assertTrue(drafted.contains("BUILD FAILURE"), "the log excerpt the forge gave: " + drafted);
        assertTrue(host.calls.contains("log 1"), "only the failing check's log: " + host.calls);
        // The draft landed in the same callback a send would have run from: the composer still holds it.
        assertEquals(drafted, FxTestSupport.callOnFx(() -> sessions.composer().text()), "still in the composer");
        assertEquals(before, prompts(sessions, id), "Fix checks never sends");
        assertEquals(SessionRecord.Status.DONE, recordOf(sessions, id).status(), "no turn started");
    }

    /**
     * Merge rehearsal 2026-12-09, clash 14: Fix checks' draft was dropped when the focus moved to the split view's
     * other side while the log loaded. It goes to the composer of the side that shows the chat.
     */
    @Test
    void fixChecksDraftsIntoItsChatsSideAfterTheFocusMoved() throws Exception {
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "hello #echo");
        awaitDone(sessions, id);
        host.status = FakePrHost.open(12, FakePrHost.check("build", "fail"));
        FxTestSupport.runOnFx(() -> sessions.update(id, r -> r.withPullRequest(12, "github")));
        Await.until(() -> onFx(() -> sessions.prBanner().isVisible()), "the banner shows the pull request");
        host.holdLog = true;
        AdeComposer[] chatSide = new AdeComposer[1];
        FxTestSupport.runOnFx(() -> {
            chatSide[0] = sessions.composer();
            fx.ade().registry().run(AdeSessions.FIX_CHECKS);
            fx.ade().registry().run(AdeSessions.TOGGLE_SPLIT); // the focus moves to a new side
            assertEquals(id, sessions.otherShownId());
            Runnable log = host.heldLog;
            assertNotNull(log, "the log is still loading");
            log.run();
            assertTrue(
                    chatSide[0].text().startsWith(tr("ade.pr.fix.prompt", "#12", "build")),
                    "drafted in its chat's side: " + chatSide[0].text());
            assertEquals("", sessions.composer().text(), "not in the focused side's");
        });
    }

    @Test
    void openPrFromTheCommandWritesTheNumberAndForgeOnTheRecord() throws Exception {
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "hello #echo");
        awaitDone(sessions, id);
        FxTestSupport.runOnFx(() -> {
            sessions.openPr.askForTest =
                    ask -> Optional.of(new PrDraft.Draft(ask.draft().title(), "body"));
            fx.ade().registry().run(AdeSessions.OPEN_PR);
        });
        Await.until(() -> recordOf(sessions, id).prNumber() == 42, "the record names the new pull request");
        assertEquals("github", recordOf(sessions, id).forge());
        assertEquals("hello #echo", host.created.get(0).title(), "drafted from the session's title");
    }

    /**
     * The sidebar row's pull request icon (docs/ade-sessions.md, "The row's indicators") shows what the window's watch
     * read, with no read of its own; a click on it shows the PR pane. A state change reaches the row.
     */
    @Test
    void theSidebarRowShowsTheWatchedPullRequestAndItsIconShowsThePrPane() throws Exception {
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "hello #echo");
        awaitDone(sessions, id);
        host.status = FakePrHost.open(12, FakePrHost.check("build", "pass"));
        FxTestSupport.runOnFx(() -> sessions.update(id, r -> r.withPullRequest(12, "github")));
        Await.until(
                () -> onFx(() -> {
                    AdeRowIndicators m = sessions.list().marksOf(id);
                    return m != null
                            && m.shownPr() != null
                            && m.shownPr().state() == AdeRowMarks.PrState.OPEN
                            && m.shownPr().checks() == AdeRowMarks.Checks.PASSING;
                }),
                "the row shows the open pull request and its checks");
        long calls = host.statusCalls();
        FxTestSupport.runOnFx(() -> {
            AdeRowIndicators m = sessions.list().marksOf(id);
            assertNotNull(m);
            m.pr.fire();
            assertEquals("pr", ((AdePanes) sessions.panes()).shown(), "the PR pane shows");
        });
        assertEquals(calls, host.statusCalls(), "the row asked the forge nothing");

        host.status = FakePrHost.withState(12, "CLOSED");
        FxTestSupport.runOnFx(sessions.prWatch::refresh);
        Await.until(
                () -> onFx(() -> {
                    AdeRowIndicators m = sessions.list().marksOf(id);
                    return m != null && m.shownPr() != null && m.shownPr().state() == AdeRowMarks.PrState.CLOSED;
                }),
                "the row follows the watch: closed");
    }

    @Test
    void aMergedPullRequestArchivesItsChatAndLeavesItsWorktree() throws Exception {
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "hello #echo");
        awaitDone(sessions, id);
        Path worktree = Files.createDirectories(dir.resolve("worktree"));
        host.status = FakePrHost.open(12);
        FxTestSupport.runOnFx(() -> sessions.update(
                id,
                r -> r.withWorktree(worktree.toString(), "agent/fix", "main").withPullRequest(12, "github")));
        Await.until(() -> onFx(() -> sessions.prBanner().isVisible()), "the open pull request is shown");

        host.status = FakePrHost.withState(12, "MERGED");
        FxTestSupport.runOnFx(sessions.prWatch::refresh);
        Await.until(() -> recordOf(sessions, id).archived(), "the chat is archived");
        assertTrue(Files.isDirectory(worktree), "the worktree is left alone");
        assertEquals(0, questions.get(), "removing the worktree is not even offered");
        FxTestSupport.runOnFx(() -> assertFalse(id.equals(sessions.shownId()), "it left the middle column"));

        // Brought back by hand: seeing the merge again does not archive it again.
        FxTestSupport.runOnFx(() -> sessions.archive(recordOf(sessions, id), false));
        Await.until(() -> !recordOf(sessions, id).archived(), "brought back");
        FxTestSupport.runOnFx(() -> sessions.archiveOnMerge(recordOf(sessions, id)));
        landed(sessions, id, "after the second merge");
        assertFalse(recordOf(sessions, id).archived(), "an Undo keeps it out");
    }

    /** G14: with Archive when the pull request merges off, a merged pull request leaves its session where it is. */
    @Test
    void withArchiveOnMergeOffAMergedPullRequestKeepsItsSessionAndSaysSoOnce() throws Exception {
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> fx.shared.getSettings().setAdeArchiveOnMerge(false));
        String id = startChat(sessions, "hello #echo");
        awaitDone(sessions, id);
        host.status = FakePrHost.open(12);
        FxTestSupport.runOnFx(() -> sessions.update(id, r -> r.withPullRequest(12, "github")));
        Await.until(() -> onFx(() -> sessions.prBanner().isVisible()), "the open pull request is shown");

        host.status = FakePrHost.withState(12, "MERGED");
        FxTestSupport.runOnFx(sessions.prWatch::refresh);
        String said = tr("ade.pr.mergedKept", AdeSessionList.titleOf(recordOf(sessions, id)), "#12");
        Await.until(() -> onFx(() -> said.equals(fx.ade().echoText())), "the echo says it merged");
        landed(sessions, id, "after the merge was seen");
        assertFalse(recordOf(sessions, id).archived(), "kept");
        FxTestSupport.runOnFx(() -> {
            assertEquals(id, sessions.shownId(), "still shown");
            fx.ade().registry().run(AdeSessions.CHOOSE_PLACE); // says something else: after the first prompt
            assertEquals(tr("ade.place.onlyFirst"), fx.ade().echoText());
            sessions.archiveOnMerge(recordOf(sessions, id));
            assertEquals(tr("ade.place.onlyFirst"), fx.ade().echoText(), "said once");
        });
        assertEquals(0, questions.get());
    }

    @Test
    void aMergeSeenWhileATurnRunsArchivesTheChatWhenTheTurnEnds() throws Exception {
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "wait #hang");
        // The agent is in its turn: a Stop before that would reach nothing to cancel (as in AdeSessionsFxTest).
        Await.until(
                () -> onFx(() -> recordOf(sessions, id).status() == SessionRecord.Status.WORKING
                        && sessions.chat(id).transcript().entries().stream()
                                .anyMatch(e -> e instanceof TranscriptEvent.AgentText t
                                        && t.text().contains("working"))),
                "the turn runs");
        host.status = FakePrHost.withState(12, "MERGED");
        FxTestSupport.runOnFx(() -> sessions.update(id, r -> r.withPullRequest(12, "github")));
        Await.until(() -> host.statusCalls() > 0, "the pull request was read");
        landed(sessions, id, "after the merge was seen");
        assertFalse(recordOf(sessions, id).archived(), "a running turn is not cut off");

        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeSessions.STOP));
        Await.until(() -> recordOf(sessions, id).archived(), "archived once the turn ended");
    }
}
