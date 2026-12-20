package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.editora.session.SessionRecord;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The cap on a project's session worktrees: when it asks, and which sessions it may offer. */
class AdeWorktreeCapTest {

    private static final Path PROJECT = Path.of("/work/project").toAbsolutePath();

    private static SessionRecord tree(String id, long updated, SessionRecord.Status status) {
        return SessionRecord.create("claude", PROJECT.toString(), id, updated)
                .withWorktree("/work/project-agent-" + id, "agent/" + id, "main")
                .withStatus(status);
    }

    private static List<SessionRecord> fourteen() {
        List<SessionRecord> out = new ArrayList<>();
        for (int i = 0; i < 14; i++) {
            out.add(tree("s" + i, 1000 + i, SessionRecord.Status.DONE));
        }
        return out;
    }

    @Test
    void theFifteenthWorktreeIsUnderTheCapAndTheSixteenthIsOver() {
        List<SessionRecord> records = fourteen();
        records.add(SessionRecord.create("claude", PROJECT.toString(), "no tree", 1)); // in the project folder
        records.add(SessionRecord.create("claude", "/work/other", "x", 1).withWorktree("/w/o", "agent/o", "main"));
        assertNull(AdeWorktreeCap.over(records, PROJECT, Set.of(), AdeWorktreeCap.CAP), "15 with the new one");

        records.add(tree("s14", 5000, SessionRecord.Status.IDLE));
        AdeWorktreeCap.Over over = AdeWorktreeCap.over(records, PROJECT, Set.of(), AdeWorktreeCap.CAP);
        assertNotNull(over);
        assertEquals(16, over.count(), "only this project's worktrees count");
        assertEquals(
                List.of("s0"), over.remove().stream().map(SessionRecord::title).toList(), "the oldest");
        assertEquals(15, AdeWorktreeCap.CAP);
    }

    /** C13: an objective handed to another agent has two sessions in one worktree: one worktree, and not to go. */
    @Test
    void aWorktreeTwoSessionsWorkInCountsOnceAndIsNotOffered() {
        List<SessionRecord> records = fourteen();
        SessionRecord next = SessionRecord.create("codex", PROJECT.toString(), "took s0 over", 9000)
                .withWorktree("/work/project-agent-s0", "agent/s0", "main")
                .withStatus(SessionRecord.Status.DONE);
        records.add(next);
        assertNull(AdeWorktreeCap.over(records, PROJECT, Set.of(), AdeWorktreeCap.CAP), "14 worktrees, 15 sessions");

        records.add(tree("s14", 5000, SessionRecord.Status.IDLE));
        AdeWorktreeCap.Over over = AdeWorktreeCap.over(records, PROJECT, Set.of(), AdeWorktreeCap.CAP);
        assertNotNull(over);
        assertEquals(16, over.count());
        assertEquals(
                List.of("s1"),
                over.remove().stream().map(SessionRecord::title).toList(),
                "not s0: another session works there");

        assertTrue(AdeWorktreeCap.shared(records.getFirst(), records));
        records.set(records.indexOf(next), next.withArchived(true));
        assertFalse(AdeWorktreeCap.shared(records.getFirst(), records), "an archived one works nowhere");
    }

    @Test
    void pinnedRunningAndLiveSessionsAreNeverOffered() {
        List<SessionRecord> records = new ArrayList<>();
        records.add(tree("pinned", 1, SessionRecord.Status.DONE).withPinned(true));
        records.add(tree("working", 2, SessionRecord.Status.WORKING));
        records.add(tree("asks", 3, SessionRecord.Status.NEEDS_YOU));
        records.add(tree("live", 4, SessionRecord.Status.IDLE));
        records.add(tree("failed", 5, SessionRecord.Status.FAILED));
        records.add(tree("archived", 6, SessionRecord.Status.FAILED).withArchived(true));
        records.add(tree("idle", 7, SessionRecord.Status.IDLE));
        records.add(tree("done", 8, SessionRecord.Status.DONE));

        AdeWorktreeCap.Over over =
                AdeWorktreeCap.over(records, PROJECT, Set.of(records.get(3).id()), 4);
        assertNotNull(over);
        assertEquals(9, over.count());
        assertEquals(
                List.of("archived", "idle", "done"),
                over.remove().stream().map(SessionRecord::title).toList(),
                "only the ones done with, oldest first, as many as the cap needs and no more there are");
        assertTrue(AdeWorktreeCap.running(records.get(1), Set.of()));

        records.removeIf(r -> List.of("archived", "idle", "done").contains(r.title()));
        AdeWorktreeCap.Over none =
                AdeWorktreeCap.over(records, PROJECT, Set.of(records.get(3).id()), 4);
        assertNotNull(none);
        assertTrue(none.remove().isEmpty(), "all pinned or running: nothing is offered");
    }

    /**
     * ADE full review 2026-12-10, W4: the cap's question says which of the sessions it offers hold work (all kept in
     * their snapshots), as the archive's removal question does.
     */
    @Test
    void theQuestionSaysWhichWorktreesHoldWork() {
        SessionRecord clean = tree("clean", 1, SessionRecord.Status.DONE);
        SessionRecord busy = tree("busy", 2, SessionRecord.Status.DONE);
        SessionRecord odd = tree("odd", 3, SessionRecord.Status.DONE);
        AdeWorktreeCap.Over over = new AdeWorktreeCap.Over(18, List.of(clean, busy, odd));
        String message = AdeWorktreeFlow.capQuestion(
                        over,
                        java.util.Map.of(
                                clean.id(), new AdeWorktrees.State(true, false, 0, 0),
                                busy.id(), new AdeWorktrees.State(true, false, 2, 1),
                                odd.id(), AdeWorktrees.State.UNKNOWN))
                .message();
        String held = com.editora.i18n.Messages.tr("ade.worktree.cap.holdsUncommitted", 2) + ", "
                + com.editora.i18n.Messages.tr("ade.worktree.cap.holdsUnpushed", 1);
        assertTrue(message.contains("busy (agent/busy) — " + held), message);
        assertTrue(message.contains("clean (agent/clean)\n"), "a clean one says nothing more: " + message);
        assertTrue(
                message.contains("odd (agent/odd) — " + com.editora.i18n.Messages.tr("ade.worktree.cap.holdsUnknown")),
                message);
        assertEquals(AdeWorktreeFlow.capQuestion(over).message().length() < message.length(), true);
    }
}
