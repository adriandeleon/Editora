package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import com.editora.agent.AcpAgentRegistry;
import com.editora.process.ProcessRunner;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptLog;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The pure parts of side sessions (docs/ade-side-sessions.md, milestone S2): what New Side Session is filled with,
 * why it is refused, the notes block a parent's agent reads, the note card and its log line, the header's summary,
 * the archive question, and a side session's diff size. {@link AdeSideSessionsFxTest} drives them in a window.
 */
@Tag("fx") // the note card is built from controls
class AdeSideSessionsTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static SessionRecord chat(String title) {
        return SessionRecord.create("claude", "/work/editora", title, 1_000L);
    }

    private static TranscriptEvent.SideNote note(SessionRecord.Status status, String quote, String branch) {
        return new TranscriptEvent.SideNote("child-1", "Port the test", status, quote, branch, 84, 3, 5_000L);
    }

    @Test
    void newSideSessionIsFilledFromTheParentItsBaseTheParentsBranchWhenItHasAWorktree() {
        SessionRecord inTree = chat("plan")
                .withWorktree("/work/trees/plan", "agent/plan", "master")
                .withModelAndMode("opus", "default");
        AdeSideSessions.Offer offer = AdeSideSessions.Offer.of(inTree);
        assertEquals(Path.of("/work/editora"), offer.folder());
        assertEquals("agent/plan", offer.base(), "cut from the parent's branch, at its last commit");
        assertEquals(Path.of("/work/trees/plan"), offer.parentTree());
        assertEquals("opus", offer.model());
        assertEquals("default", offer.mode(), "the parent's mode: no child starts more permissive (D5)");
        assertEquals(AcpAgentRegistry.AgentDef.CLAUDE, offer.agent());

        AdeSideSessions.Offer inProject = AdeSideSessions.Offer.of(chat("in project"));
        assertEquals("", inProject.base(), "no worktree, no base: the branch the project has checked out");
        assertNull(inProject.parentTree());
        AdeSideSessions.Offer kept = AdeSideSessions.Offer.of(chat("kept").withWorktree(null, "agent/x", "dev"));
        assertEquals("dev", kept.base(), "a worktree removed: the parent's own base");
    }

    @Test
    void aRefusalNamesTheParentAndWhy() {
        SessionRecord parent = chat("plan");
        assertEquals(
                tr("ade.newSideSession.refused.archived", "plan"),
                AdeSideSessions.refusal(parent, SessionCatalog.Refusal.PARENT_ARCHIVED));
        assertEquals(
                tr("ade.newSideSession.refused.tooDeep", "plan"),
                AdeSideSessions.refusal(parent, SessionCatalog.Refusal.TOO_DEEP));
        assertEquals(
                tr("ade.newSideSession.refused.missing", "plan"),
                AdeSideSessions.refusal(parent, SessionCatalog.Refusal.PARENT_MISSING));
    }

    @Test
    void theNotesBlockIsMarkedAsReportsAndQuotesUpToItsLimit() {
        String longReply = "x".repeat(AdeSideSessions.QUOTE_SENT + 50);
        String quote = AdeSideSessions.quote(longReply);
        assertEquals(AdeSideSessions.QUOTE_SENT + 1, quote.length(), "cut, with …");
        assertEquals("", AdeSideSessions.quote(null));
        assertEquals("ok", AdeSideSessions.quote("  ok \n"));

        String block = AdeSideSessions.block(List.of(
                note(SessionRecord.Status.DONE, "Added the test.", "agent/port"),
                new TranscriptEvent.SideNote(
                        "child-2", "Check ACP", SessionRecord.Status.NEEDS_YOU, "", null, -1, -1, 6_000L)));
        assertTrue(block.startsWith("<side-session-reports>"));
        assertTrue(block.endsWith("</side-session-reports>"));
        assertTrue(block.contains("not the user's words"), "marked as data (Risks: prompt injection)");
        assertTrue(block.contains("Side session \"Port the test\" (child-1): its turn ended."));
        assertTrue(block.contains("Branch agent/port, +84 -3 lines."));
        assertTrue(block.contains("\"\"\"\nAdded the test.\n\"\"\""));
        assertTrue(block.contains("\"Check ACP\" (child-2): it waits on the user."));
        assertTrue(block.contains("who alone can answer it"), "the parent cannot answer for it (D8)");
    }

    @Test
    void notesGoInFrontOfARewindsNote() {
        AdeSideSessions.Notes notes = new AdeSideSessions.Notes("<reports>", 1, 5L);
        assertEquals("<reports>\n\nrewound", AdeChatLifecycle.withSideNotes("rewound", notes));
        assertEquals("<reports>", AdeChatLifecycle.withSideNotes(null, notes));
        assertEquals("rewound", AdeChatLifecycle.withSideNotes("rewound", null));
        assertNull(AdeChatLifecycle.withSideNotes(null, null));
    }

    @Test
    void theNoteCardSaysWhoseTurnEndedAndOffersItsActions() {
        List<String> pressed = new ArrayList<>();
        AdeSideNoteCard.Actions actions = new AdeSideNoteCard.Actions() {
            @Override
            public void open(String childId) {
                pressed.add("open " + childId);
            }

            @Override
            public void openBeside(String childId) {
                pressed.add("beside " + childId);
            }

            @Override
            public void review(String childId) {
                pressed.add("review " + childId);
            }
        };
        TranscriptEvent.SideNote done = note(SessionRecord.Status.DONE, "Added the test.", "agent/port");
        VBox card = AdeSideNoteCard.build(done, actions, () -> 5_000L + 180_000L);
        assertTrue(card.getStyleClass().contains("ade-side-note-ended"));
        assertEquals(
                tr("ade.sideNote.ended", "Port the test", tr("ade.status.done")) + ", ⎇ agent/port · +84 −3",
                card.getAccessibleText());
        HBox buttons = (HBox) card.getChildren().getLast();
        assertEquals(3, buttons.getChildren().size(), "Open, Open beside, Review changes");
        for (var b : buttons.getChildren()) {
            ((Button) b).fire();
        }
        assertEquals(List.of("open child-1", "beside child-1", "review child-1"), pressed);
        assertEquals(
                tr("ade.sideNote.review.named", "Port the test"),
                ((Button) buttons.getChildren().getLast()).getAccessibleText(),
                "each button names the side session");
        assertTrue(((Label) card.getChildren().get(1)).getText().contains("Added the test."));

        VBox waiting =
                AdeSideNoteCard.build(note(SessionRecord.Status.NEEDS_YOU, "", "agent/port"), actions, () -> 5_000L);
        HBox open = (HBox) waiting.getChildren().getLast();
        assertEquals(1, open.getChildren().size(), "a waiting side session: Open alone (D8)");
        assertTrue(waiting.getStyleClass().contains("ade-side-note-needs-you"));

        VBox bare = AdeSideNoteCard.build(
                new TranscriptEvent.SideNote("c", "t", SessionRecord.Status.FAILED, "", null, -1, -1, 0),
                null,
                () -> 0);
        assertEquals(1, bare.getChildren().size(), "no quote, no branch, no buttons: the head alone");
        assertTrue(
                bare.getStyleClass().contains("ade-side-note-failed"), "a failed note is drawn in the danger colour");
        assertEquals("×", AdeSideNoteCard.glyph(SessionRecord.Status.FAILED));
        assertEquals(
                "",
                AdeSideNoteCard.detail(
                        new TranscriptEvent.SideNote("c", "t", SessionRecord.Status.IDLE, "", null, -1, -1, 0)));
        assertEquals(
                "a".repeat(AdeSideNoteCard.QUOTE_SHOWN) + "…",
                AdeSideNoteCard.shownQuote("a".repeat(AdeSideNoteCard.QUOTE_SHOWN + 9)));
    }

    @Test
    void aNoteIsKeptInTheTranscriptLogAndReadBack() {
        TranscriptEvent.SideNote n = note(SessionRecord.Status.FAILED, "It broke.", "agent/port");
        String line = TranscriptLog.line(n, s -> s.replace("broke", "[redacted]"));
        Object back = TranscriptLog.parse(line);
        assertEquals(
                new TranscriptEvent.SideNote(
                        "child-1",
                        "Port the test",
                        SessionRecord.Status.FAILED,
                        "It [redacted].",
                        "agent/port",
                        84,
                        3,
                        5_000L),
                back,
                "its texts through the redactor, its numbers as they were");
        TranscriptEvent.SideNote none =
                new TranscriptEvent.SideNote("child-1", "t", SessionRecord.Status.DONE, "", null, -1, -1, 0);
        assertEquals(none, TranscriptLog.parse(TranscriptLog.line(none, s -> s)));
        assertNull(TranscriptLog.parse("{\"v\":1,\"type\":\"sideNote\",\"child\":\"../x\"}"), "no chat, no note");
        Object later = TranscriptLog.parse("{\"v\":1,\"type\":\"sideNote\",\"child\":\"c1\",\"status\":\"MERGED\"}");
        assertEquals(SessionRecord.Status.DONE, ((TranscriptEvent.SideNote) later).status(), "a later build's status");
    }

    @Test
    void theHeaderSaysHowManySideSessionsWorkWaitEndedAndFailed() {
        List<SessionRecord> children = List.of(
                chat("a").withStatus(SessionRecord.Status.WORKING),
                chat("b").withStatus(SessionRecord.Status.WORKING),
                chat("c").withStatus(SessionRecord.Status.DONE),
                chat("d").withStatus(SessionRecord.Status.IDLE),
                chat("e").withStatus(SessionRecord.Status.NEEDS_YOU),
                chat("f").withStatus(SessionRecord.Status.FAILED));
        assertEquals(
                tr(
                        "ade.header.sideSessions",
                        String.join(
                                ", ",
                                tr("ade.header.sideSessions.working", 2),
                                tr("ade.header.sideSessions.waiting", 1),
                                tr("ade.header.sideSessions.done", 2),
                                tr("ade.header.sideSessions.failed", 1))),
                AdeSessionHeader.summary(children));
    }

    @Test
    void theArchiveQuestionNamesTheSideSessionsStillWorking() {
        SessionRecord parent = chat("plan");
        Confirm.Choice idle = AdeSideSessions.archiveQuestion(parent, List.of(chat("a")), true);
        assertEquals(tr("ade.archiveFamily.message", "plan", 1), idle.message());
        assertEquals(List.of(tr("ade.archiveFamily.all"), tr("ade.archiveFamily.only")), idle.answers());
        Confirm.Choice busy = AdeSideSessions.archiveQuestion(
                parent, List.of(chat("a").withStatus(SessionRecord.Status.WORKING), chat("b")), true);
        assertTrue(busy.message().endsWith(tr("ade.archiveFamily.working", "a")));
        assertEquals(tr("ade.archiveFamily.allAndStop"), busy.answer(0), "Archive and stop, as today");
        Confirm.Choice back = AdeSideSessions.archiveQuestion(parent, List.of(chat("a"), chat("b")), false);
        assertEquals(tr("ade.unarchiveFamily.message", "plan", 2), back.message());
        assertEquals(tr("ade.unarchiveFamily.all"), back.answer(0));
    }

    @Test
    void aSideSessionsDiffIsCountedAgainstItsBaseWithBinaryFilesAsNoLines() {
        List<List<String>> asked = new ArrayList<>();
        AdeWorktrees.Git git = (dir, slow, env, args) -> {
            asked.add(List.of(args));
            return new ProcessRunner.Result(0, "10\t2\tA.java\n-\t-\timage.png\n5\t0\tB.java\n", "");
        };
        SessionRecord child = chat("c").withWorktree("/work/trees/c", "agent/c", "agent/plan");
        int[] lines = AdeSideSessions.diffStat(git, child);
        assertEquals(15, lines[0]);
        assertEquals(2, lines[1]);
        assertEquals(List.of(List.of("diff", "--numstat", "agent/plan")), asked);
        assertNull(AdeSideSessions.diffStat(git, chat("no tree")), "no worktree: not known");
        AdeWorktrees.Git failing = (dir, slow, env, args) -> new ProcessRunner.Result(128, "", "bad revision");
        assertNull(AdeSideSessions.diffStat(failing, child));
    }
}
