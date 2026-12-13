package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

import javafx.scene.control.ButtonBar;
import javafx.scene.control.CheckBox;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Side sessions started by the user, in a real ADE window against a real ACP agent ({@link FakeAcpAgent})
 * (docs/ade-side-sessions.md, milestone S2): New Side Session on a parent starts a child; the child's turn ends and
 * the parent shows the note and its next prompt carries it; a folded parent with a waiting child shows ! and the child
 * is in Needs you; the headers link the two; archive and delete ask about the family.
 */
@Tag("fx")
class AdeSideSessionsFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;
    private Function<SessionRecord, int[]> realDiffStat;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        Dialogs.answerWith(null);
        if (realDiffStat != null) {
            AdeSideSessions.diffStat = realDiffStat;
        }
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
        realDiffStat = AdeSideSessions.diffStat;
        AdeSideSessions.diffStat = r -> new int[] {84, 3}; // no Git here: the note's +84 −3
        project = Files.createDirectories(dir.resolve("project"));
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
                () -> onFx(() -> {
                    AdeController ade = fx.ade();
                    return ade != null
                            && ade.isBuilt()
                            && ade.content() instanceof AdeSessions s
                            && s.catalog() != null;
                }),
                "the ADE window built and its session list read");
        FxTestSupport.runOnFx(
                () -> { // wide enough for the header to show its side sessions' parts beside the title's whole
                    // text (P9: the title keeps its due before the parts that give way)
                    fx.ade().stage().setWidth(1600);
                    fx.ade().stage().setHeight(900);
                });
        return FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
    }

    /** {@code header} laid out at the window's width, as the next pulse would. FX thread. */
    private static AdeSessionHeader laidOut(AdeSessionHeader header) {
        header.getScene().getRoot().applyCss();
        header.getScene().getRoot().layout();
        return header;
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

    /** New Side Session on the chat shown, answered with {@code prompt}; the offer it was filled with, and the child. */
    private String startSide(AdeSessions sessions, String prompt, AtomicReference<AdeSideSessions.Offer> offered)
            throws Exception {
        String before = FxTestSupport.callOnFx(sessions::shownId);
        FxTestSupport.runOnFx(() -> {
            sessions.askSideSession = offer -> {
                offered.set(offer);
                return Optional.of(new AdeNewSessionDialog.Request(project, offer.agent(), prompt));
            };
            fx.ade().registry().run(AdeSessions.NEW_SIDE_SESSION);
        });
        String child = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(child);
        assertFalse(child.equals(before), "the side session is shown");
        return child;
    }

    private static SessionRecord record(AdeSessions sessions, String id) throws Exception {
        return FxTestSupport.callOnFx(() -> sessions.catalog().find(id).orElseThrow());
    }

    private static void awaitStatus(AdeSessions sessions, String id, SessionRecord.Status want) throws Exception {
        Await.until(
                () -> onFx(() ->
                        sessions.catalog().find(id).map(r -> r.status() == want).orElse(false)),
                id + " is " + want);
    }

    private static List<TranscriptEvent.SideNote> notesIn(AdeSessions sessions, String id) throws Exception {
        return FxTestSupport.callOnFx(() -> sessions.chat(id).transcript().entries().stream()
                .filter(e -> e instanceof TranscriptEvent.SideNote)
                .map(e -> (TranscriptEvent.SideNote) e)
                .toList());
    }

    @Test
    void aSideSessionStartsFromItsParentAndItsNoteReachesTheParentAndItsNextPrompt() throws Exception {
        AdeSessions sessions = openAde();
        String parent = startChat(sessions, "parent work #echo");
        awaitStatus(sessions, parent, SessionRecord.Status.DONE);

        AtomicReference<AdeSideSessions.Offer> offered = new AtomicReference<>();
        String child = startSide(sessions, "child task #echo", offered);
        assertEquals(parent, offered.get().parent().id(), "New Side Session is filled from the chat shown");
        assertEquals(AcpAgentRegistry.AgentDef.CLAUDE, offered.get().agent());
        Await.until(
                () -> onFx(() -> parent.equals(
                        sessions.catalog().find(child).orElseThrow().parentId())),
                "the child is linked to its parent");
        assertEquals(SessionRecord.StartedBy.USER, record(sessions, child).startedBy());
        // The parent's transcript shows where the side session started, with a card that follows its state.
        List<TranscriptEvent.SideStarted> started =
                FxTestSupport.callOnFx(() -> sessions.chat(parent).transcript().entries().stream()
                        .filter(e -> e instanceof TranscriptEvent.SideStarted)
                        .map(e -> (TranscriptEvent.SideStarted) e)
                        .toList());
        assertEquals(1, started.size(), "one card where it started");
        assertEquals(child, started.getFirst().childId());

        // The child's turn ends: the parent, not shown, gets the note card and is marked unread.
        awaitStatus(sessions, child, SessionRecord.Status.DONE);
        Await.until(() -> onFx(() -> !notesIn(sessions, parent).isEmpty()), "the parent got the note");
        TranscriptEvent.SideNote note = notesIn(sessions, parent).getFirst();
        assertEquals(child, note.childId());
        assertEquals(SessionRecord.Status.DONE, note.status());
        assertEquals(84, note.added());
        assertEquals(3, note.removed());
        assertTrue(note.quote().contains("child task"), "the note quotes the child's last message: " + note.quote());
        Await.until(
                () -> onFx(() -> sessions.catalog().find(parent).orElseThrow().unread()), "the parent is unread");

        // The parent was idle and has no other side session working: the note starts a turn on it (D7, S3), the
        // reports first, then Editora's line that no user wrote it.
        Await.until(
                () -> onFx(() -> sessions.sideSessions.autoTurns(parent) == 1
                        && !sessions.chat(parent).transcript().busy()
                        && String.valueOf(sessions.chat(parent).transcript().lastReply())
                                .contains(AdeChatLifecycle.WAKE_TEXT.substring(0, 40))),
                "the parent's agent was woken with the reports");
        String woken =
                FxTestSupport.callOnFx(() -> sessions.chat(parent).transcript().lastReply());
        assertTrue(woken.contains("side-session-reports"), woken);
        assertTrue(woken.contains("child task #echo"), "the report names the side session: " + woken);
        assertTrue(
                woken.indexOf("side-session-reports") < woken.indexOf(AdeChatLifecycle.WAKE_TEXT.substring(0, 40)),
                "the reports go first");
        Await.until(
                () -> onFx(() -> sessions.catalog().find(parent).orElseThrow().notesSeenAt() > 0),
                "notesSeenAt moved on");

        // The child's header links back; the sidebar nests the child under its parent.
        FxTestSupport.runOnFx(() -> {
            AdeSessionHeader header = laidOut(sessions.header());
            assertTrue(header.parentLink().isVisible(), "a side session's header names its parent");
            assertEquals(
                    tr("ade.header.sideSessionOf", "parent work #echo"),
                    header.parentLink().getText());
            AdeSessionList.Item row = sessions.list().rows().stream()
                    .filter(r -> r instanceof AdeSessionList.Item i
                            && i.record().id().equals(child))
                    .map(r -> (AdeSessionList.Item) r)
                    .findFirst()
                    .orElseThrow();
            assertEquals(1, row.nest().depth(), "the child is one indent under its parent");
            header.parentLink().fire(); // back to the parent
            assertEquals(parent, sessions.shownId());
            AdeTranscriptEntry.SideLink link = sessions.view().sideLinks().getFirst();
            assertEquals(
                    AdeSideLinkCard.State.DONE,
                    AdeSideLinkCard.shown((javafx.scene.layout.VBox) link.node(sessions.view())),
                    "the parent's card shows the side session's state now");
        });

        // The parent's header lists its side session; its next prompt carries the note, once.
        FxTestSupport.runOnFx(() -> {
            AdeSessionHeader header = laidOut(sessions.header());
            assertTrue(header.sideSessionsMenu().isVisible());
            assertEquals(1, header.sideSessionsMenu().getItems().size());
            assertTrue(header.sideSessionsMenu().getText().contains(tr("ade.header.sideSessions.done", 1)));
            assertEquals( // a pattern, not "⑂ " glued in code (UI/UX review 2026-12-11, W15)
                    tr(
                            "ade.header.sideSessions.button",
                            header.sideSessionsMenu().getAccessibleText()),
                    header.sideSessionsMenu().getText());
            sessions.send("and now? #echo");
        });
        Await.until(
                () -> onFx(
                        () -> String.valueOf(sessions.chat(parent).transcript().lastReply())
                                .contains("and now?")),
                "the user's prompt was answered");
        String reply =
                FxTestSupport.callOnFx(() -> sessions.chat(parent).transcript().lastReply());
        assertFalse(reply.contains("side-session-reports"), "heard once, in the woken turn: " + reply);
        assertTrue(FxTestSupport.callOnFx(
                () -> sessions.sideSessions.unheard(parent).isEmpty()));
        assertNull(FxTestSupport.callOnFx(() -> sessions.sideSessions.notesFor(parent)), "not sent again");
    }

    @Test
    void aFoldedParentWithAWaitingChildShowsItAndTheChildIsInNeedsYou() throws Exception {
        AdeSessions sessions = openAde();
        String parent = startChat(sessions, "parent #echo");
        awaitStatus(sessions, parent, SessionRecord.Status.DONE);
        String child = startSide(sessions, "Ask #planask", new AtomicReference<>());
        awaitStatus(sessions, child, SessionRecord.Status.NEEDS_YOU);
        Await.until(
                () -> onFx(() -> notesIn(sessions, parent).stream().anyMatch(TranscriptEvent.SideNote::needsYou)),
                "the parent heard the child waits on you");

        FxTestSupport.runOnFx(() -> {
            sessions.list().setFamilyFolded(parent, true);
            List<AdeSessionList.Row> rows = sessions.list().rows();
            assertTrue(rows.getFirst() instanceof AdeSessionList.Group g && g.kind() == AdeSessionList.Kind.NEEDS_YOU);
            AdeSessionList.Item lifted = (AdeSessionList.Item) rows.get(1);
            assertEquals(child, lifted.record().id(), "a folded parent never hides a waiting child");
            assertTrue(lifted.nest().lifted());
            AdeSessionList.Item top = rows.stream()
                    .filter(r -> r instanceof AdeSessionList.Item i
                            && i.record().id().equals(parent))
                    .map(r -> (AdeSessionList.Item) r)
                    .findFirst()
                    .orElseThrow();
            assertTrue(top.nest().folded());
            assertEquals(AdeRowMarks.Dot.NEEDS_YOU, top.nest().urgent(), "the folded parent shows !");
            assertTrue(sessions.list().collapsedKeys().contains(AdeSessionList.familyKey(parent)), "kept folded");
        });
    }

    @Test
    void archivingAParentAsksAboutItsSideSessionsAndDeletingKeepsThemUnlessTicked() throws Exception {
        AdeSessions sessions = openAde();
        String parent = startChat(sessions, "parent #echo");
        awaitStatus(sessions, parent, SessionRecord.Status.DONE);
        String child = startSide(sessions, "child #echo", new AtomicReference<>());
        awaitStatus(sessions, child, SessionRecord.Status.DONE);

        // Archive All takes the child too; Only This Chat (on unarchive) brings back the parent alone.
        Dialogs.answerWith(asked -> asked.answer(tr("ade.archiveFamily.all")));
        FxTestSupport.runOnFx(() -> {
            sessions.list().select(parent);
            fx.ade().registry().run(AdeSessions.ARCHIVE_SESSION);
        });
        Await.until(
                () -> onFx(() -> sessions.catalog().find(parent).orElseThrow().archived()
                        && sessions.catalog().find(child).orElseThrow().archived()),
                "both archived");
        Dialogs.answerWith(asked -> asked.answer(tr("ade.archiveFamily.only")));
        FxTestSupport.runOnFx(
                () -> sessions.archive(sessions.catalog().find(parent).orElseThrow(), false));
        Await.until(
                () -> onFx(() -> !sessions.catalog().find(parent).orElseThrow().archived()), "parent back");
        assertTrue(record(sessions, child).archived(), "the child stays archived");
        // Archived again alone (its child is archived already, so nothing is asked); Unarchive All brings both back.
        FxTestSupport.runOnFx(
                () -> sessions.archive(sessions.catalog().find(parent).orElseThrow(), true));
        Await.until(
                () -> onFx(() -> sessions.catalog().find(parent).orElseThrow().archived()), "parent archived");
        Dialogs.answerWith(asked -> asked.answer(tr("ade.unarchiveFamily.all")));
        FxTestSupport.runOnFx(
                () -> sessions.archive(sessions.catalog().find(parent).orElseThrow(), false));
        Await.until(
                () -> onFx(() -> !sessions.catalog().find(parent).orElseThrow().archived()
                        && !sessions.catalog().find(child).orElseThrow().archived()),
                "both back");

        // Delete asks with a box, off by default: the child stays, now a top chat (D9).
        AtomicReference<Boolean> boxWasOff = new AtomicReference<>();
        Dialogs.answerWith(asked -> {
            CheckBox also = (CheckBox) asked.dialog().getDialogPane().lookup("#ade-delete-family-children");
            boxWasOff.set(!also.isSelected());
            return asked.answer(tr("ade.session.delete.action"));
        });
        FxTestSupport.runOnFx(
                () -> sessions.delete(sessions.catalog().find(parent).orElseThrow()));
        Await.until(() -> onFx(() -> sessions.catalog().find(parent).isEmpty()), "parent deleted");
        assertTrue(boxWasOff.get(), "Also delete its side sessions is off by default");
        assertNull(record(sessions, child).parentId(), "the child kept is a top chat");
    }

    @Test
    void deletingAParentWithTheBoxTickedDeletesItsSideSessionsInOneWrite() throws Exception {
        AdeSessions sessions = openAde();
        String parent = startChat(sessions, "parent #echo");
        awaitStatus(sessions, parent, SessionRecord.Status.DONE);
        String child = startSide(sessions, "child #echo", new AtomicReference<>());
        awaitStatus(sessions, child, SessionRecord.Status.DONE);
        Dialogs.answerWith(asked -> {
            ((CheckBox) asked.dialog().getDialogPane().lookup("#ade-delete-family-children")).setSelected(true);
            return asked.answers().stream()
                    .filter(a -> a.role() != ButtonBar.ButtonData.CANCEL_CLOSE)
                    .findFirst()
                    .orElseThrow();
        });
        FxTestSupport.runOnFx(
                () -> sessions.delete(sessions.catalog().find(parent).orElseThrow()));
        Await.until(
                () -> onFx(() -> sessions.catalog().find(parent).isEmpty()
                        && sessions.catalog().find(child).isEmpty()),
                "both deleted");
        assertNull(FxTestSupport.callOnFx(() -> sessions.chat(child)), "the child's agent went with it");
    }

    @Test
    void anArchivedChatStartsNoSideSessionAndSaysWhy() throws Exception {
        AdeSessions sessions = openAde();
        String parent = startChat(sessions, "parent #echo");
        awaitStatus(sessions, parent, SessionRecord.Status.DONE);
        FxTestSupport.runOnFx(
                () -> sessions.archive(sessions.catalog().find(parent).orElseThrow(), true));
        Await.until(
                () -> onFx(() -> sessions.catalog().find(parent).orElseThrow().archived()), "archived");
        AtomicReference<AdeSideSessions.Offer> offered = new AtomicReference<>();
        FxTestSupport.runOnFx(() -> {
            sessions.askSideSession = offer -> {
                offered.set(offer);
                return Optional.empty();
            };
            sessions.sideSessions.newSideSession(sessions.catalog().find(parent).orElseThrow());
        });
        assertNull(offered.get(), "no dialog for an archived chat");
        String said = tr("ade.newSideSession.refused.archived", "parent #echo");
        assertTrue(
                onFx(() -> fx.ade().messages().stream().anyMatch(e -> e.text().equals(said))), said);
    }

    /**
     * The window's own paths: New Side Session from a row's menu opens the real dialog, which names the parent and
     * counts the uncommitted files its worktree keeps; the note's buttons show the side session, beside, and its
     * changes; a note for a parent not live here goes into its log.
     */
    @Test
    void theRowMenuOpensTheRealDialogAndTheNotesButtonsShowTheSideSession() throws Exception {
        AdeSessions sessions = openAde();
        String parent = startChat(sessions, "parent #echo");
        awaitStatus(sessions, parent, SessionRecord.Status.DONE);
        String child = startSide(sessions, "child #echo", new AtomicReference<>());
        awaitStatus(sessions, child, SessionRecord.Status.DONE);

        java.util.function.Function<Path, Integer> realCount = AdeNewSessionDialog.uncommitted;
        AdeNewSessionDialog.uncommitted = tree -> 3;
        AtomicReference<javafx.scene.control.DialogPane> pane = new AtomicReference<>();
        try {
            Dialogs.answerWith(asked -> {
                pane.set(asked.dialog().getDialogPane());
                return asked.answers().stream()
                        .filter(a -> a.role() == ButtonBar.ButtonData.CANCEL_CLOSE)
                        .findFirst()
                        .orElseThrow();
            });
            FxTestSupport.runOnFx(() -> {
                sessions.askSideSession = null; // the real dialog
                // A parent in a worktree: its uncommitted files are counted.
                SessionRecord inTree = sessions.catalog()
                        .find(parent)
                        .orElseThrow()
                        .withWorktree(dir.resolve("tree").toString(), "agent/parent", "main");
                sessions.sideSessions.newSideSession(inTree);
            });
            assertNotNull(pane.get(), "New Side Session opened");
            javafx.scene.control.Label of =
                    (javafx.scene.control.Label) pane.get().lookup(".ade-new-side-of");
            assertEquals(tr("ade.newSideSession.of", "parent #echo"), of.getText());
            Await.until(
                    () -> onFx(() -> pane.get().getContent().lookupAll(".ade-placeholder").stream()
                            .anyMatch(n -> n.isVisible()
                                    && n instanceof javafx.scene.control.Label l
                                    && l.getText().equals(tr("ade.newSideSession.uncommitted", 3)))),
                    "the parent's uncommitted files counted");
            assertEquals(
                    1,
                    FxTestSupport.callOnFx(
                            () -> sessions.catalog().children(parent).size()),
                    "cancelled");

            // From the row's menu too (with the seam, so it starts nothing here).
            AtomicReference<AdeSideSessions.Offer> offered = new AtomicReference<>();
            FxTestSupport.runOnFx(() -> {
                sessions.askSideSession = offer -> {
                    offered.set(offer);
                    return Optional.empty();
                };
                sessions.list().select(parent);
                sessions.list().menu().getOnShowing().handle(null);
                sessions.list().menu().getItems().stream()
                        .filter(i -> tr("ade.session.newSideSession").equals(i.getText()))
                        .findFirst()
                        .orElseThrow()
                        .fire();
            });
            assertEquals(parent, offered.get().parent().id());
        } finally {
            AdeNewSessionDialog.uncommitted = realCount;
        }

        // The note's buttons: Open, Open Beside (the split opens), Review Changes; a chat gone says so.
        FxTestSupport.runOnFx(() -> {
            AdeSideNoteCard.Actions actions = sessions.sideNoteActions();
            sessions.list().select(parent);
            actions.open(child);
            assertEquals(child, sessions.shownId());
            sessions.list().select(parent);
            actions.openBeside(child);
            assertTrue(((AdeSplitView) sessions.center()).isOpen(), "the split opened for it");
            actions.review(child);
            assertFalse(sessions.openSide("no-such-chat", false));
        });
        String gone = tr("ade.sideNote.gone");
        assertTrue(
                onFx(() -> fx.ade().messages().stream().anyMatch(e -> e.text().equals(gone))), gone);

        // A parent not live here: the note goes to its log, read again when it is shown.
        TranscriptEvent.SideNote late =
                new TranscriptEvent.SideNote(child, "child #echo", SessionRecord.Status.DONE, "late", null, -1, -1, 9);
        FxTestSupport.runOnFx(() -> sessions.sideSessionsHost().appendToLog(parent, late));
        Path log = FxTestSupport.callOnFx(() -> sessions.catalog().transcriptFile(parent));
        Await.until(
                () -> {
                    try {
                        return Files.exists(log) && Files.readString(log).contains("\"sideNote\"");
                    } catch (java.io.IOException e) {
                        return false;
                    }
                },
                "the note in the parent's log");
    }
}
