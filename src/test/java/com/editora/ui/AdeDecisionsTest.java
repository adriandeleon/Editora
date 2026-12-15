package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.editora.agent.AcpJson;
import com.editora.agent.AcpQuestions;
import com.editora.session.SessionContinuity;
import com.editora.session.TranscriptEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A session's Decisions (H9 of docs/ade-harness-wants.md): what the transcript says the user decided is captured, a
 * pinned message joins it, the list is capped at 2,000 characters, and after a compaction it goes to the agent once,
 * with the next prompt only. Also what is kept beside the log: the queue and the prompts Up recalls, written only when
 * they change, and read back.
 */
class AdeDecisionsTest {

    @TempDir
    Path dir;

    /** A store that reads at once what it last wrote, and counts its writes. */
    private static final class MemoryStore implements AdeDecisions.Store {
        final Map<String, SessionContinuity> files = new HashMap<>();
        final List<String> writes = new ArrayList<>();
        /** Reads held back until {@link #finish}, to change a chat while its file is read. */
        boolean holdReads;

        final List<Runnable> held = new ArrayList<>();

        @Override
        public void read(String id, Consumer<SessionContinuity> then) {
            Runnable r = () -> then.accept(files.getOrDefault(id, SessionContinuity.EMPTY));
            if (holdReads) {
                held.add(r);
            } else {
                r.run();
            }
        }

        @Override
        public void write(String id, SessionContinuity kept) {
            files.put(id, kept);
            writes.add(id);
        }

        void finish() {
            holdReads = false;
            List.copyOf(held).forEach(Runnable::run);
            held.clear();
        }
    }

    private final MemoryStore store = new MemoryStore();
    private final AdeDecisions decisions = new AdeDecisions(store);

    private static AcpJson.PermissionRequest question(String text) {
        AcpQuestions.Question q = new AcpQuestions.Question(
                "DB",
                text,
                List.of(new AcpQuestions.Option("Postgres", "", null), new AcpQuestions.Option("MySQL", "", null)),
                false);
        return new AcpJson.PermissionRequest(
                text,
                List.of(
                        new AcpJson.PermissionOption(AcpQuestions.ANSWER_OPTION, "Answer", "allow_once"),
                        new AcpJson.PermissionOption(AcpQuestions.DECLINE_OPTION, "Decline", "reject_once")),
                null,
                null,
                List.of(q));
    }

    private static AcpJson.PermissionRequest command(String title) {
        return new AcpJson.PermissionRequest(
                title,
                List.of(
                        new AcpJson.PermissionOption("once", "Allow", "allow_once"),
                        new AcpJson.PermissionOption("always", "Always allow", "allow_always"),
                        new AcpJson.PermissionOption("no", "Reject", "reject_once")),
                null);
    }

    private static AcpJson.PermissionRequest planRequest(String plan) {
        AcpJson.ToolCall call = new AcpJson.ToolCall(
                "exit-plan", "Ready to code?", "switch_mode", "pending", List.of(), plan, null, List.of(), null);
        return new AcpJson.PermissionRequest(
                "Ready to code?",
                List.of(
                        new AcpJson.PermissionOption("default", "Yes", "allow_once"),
                        new AcpJson.PermissionOption("plan", "No, keep planning", "reject_once")),
                call);
    }

    private List<SessionContinuity.Decision> of(String id) {
        return decisions.of(id).decisions();
    }

    @Test
    void answersPlansAndStandingPermissionsAreCapturedButNotAnAllowOnceOrADecline() {
        String id = "chat-1";
        decisions.heard(id, new TranscriptEvent.Permission(1, question("Which database?")));
        decisions.heard(
                id,
                new TranscriptEvent.PermissionSettled(1, AcpQuestions.answered(Map.of("Which database?", "Postgres"))));
        decisions.heard(id, new TranscriptEvent.Permission(2, question("Which cache?")));
        decisions.heard(id, new TranscriptEvent.PermissionSettled(2, AcpQuestions.DECLINE_OPTION));
        decisions.heard(id, new TranscriptEvent.Permission(3, command("rm -rf build")));
        decisions.heard(id, new TranscriptEvent.PermissionSettled(3, "once"));
        decisions.heard(id, new TranscriptEvent.Permission(4, command("git push")));
        decisions.heard(id, new TranscriptEvent.PermissionSettled(4, "no"));
        decisions.heard(id, new TranscriptEvent.Permission(5, command("npm test")));
        decisions.heard(id, new TranscriptEvent.PermissionSettled(5, "always"));
        decisions.heard(id, new TranscriptEvent.Permission(6, planRequest("1. Read the code\n2. Fix the bug")));
        decisions.heard(id, new TranscriptEvent.PermissionSettled(6, "default"));
        // A turn that ended in plan mode: its plan is the reply above, rejected.
        decisions.heard(id, new TranscriptEvent.AgentText("Plan: drop ", 0));
        decisions.heard(id, new TranscriptEvent.AgentText("the old table", 0));
        decisions.heard(id, new TranscriptEvent.PlanWait(7, new AcpJson.ModeInfo("plan", "Plan", ""), null, ""));
        decisions.heard(id, new TranscriptEvent.PlanAnswered(7, TranscriptEvent.PlanOutcome.REJECT));

        assertEquals(
                List.of(
                        new SessionContinuity.Decision(SessionContinuity.Kind.ANSWER, "Which database? → Postgres", 0),
                        new SessionContinuity.Decision(SessionContinuity.Kind.REFUSED, "git push", 0),
                        new SessionContinuity.Decision(SessionContinuity.Kind.ALLOWED, "npm test", 0),
                        new SessionContinuity.Decision(
                                SessionContinuity.Kind.PLAN_APPROVED, "1. Read the code 2. Fix the bug", 0),
                        new SessionContinuity.Decision(
                                SessionContinuity.Kind.PLAN_REJECTED, "Plan: drop the old table", 0)),
                of(id).stream()
                        .map(d -> new SessionContinuity.Decision(d.kind(), d.text(), 0))
                        .toList());
        assertTrue(of("chat-2").isEmpty(), "each chat its own");
    }

    @Test
    void aPinnedMessageJoinsOnceAndTheListIsCappedAtTwoThousandCharactersOldestFirst() {
        String id = "chat-1";
        assertTrue(decisions.pin(id, "Use Postgres, never MySQL."));
        assertFalse(decisions.pin(id, "Use Postgres, never MySQL."), "pinned already");
        assertFalse(decisions.pin(id, "   "), "nothing to pin");
        assertTrue(decisions.pinned(id, "Use Postgres, never MySQL."));

        String long1 = "x".repeat(5_000);
        assertTrue(decisions.pin(id, long1));
        SessionContinuity.Decision cut = of(id).getLast();
        assertEquals(SessionContinuity.MAX_DECISION_CHARS, cut.text().length(), "one long message is cut");
        assertTrue(cut.text().endsWith("…"));

        for (int i = 0; i < 20; i++) {
            decisions.pin(id, i + " " + "y".repeat(150));
        }
        SessionContinuity kept = decisions.of(id);
        assertTrue(
                kept.lines().length() <= SessionContinuity.MAX_CHARS,
                kept.lines().length() + " characters");
        assertTrue(kept.lines().length() > SessionContinuity.MAX_CHARS - 200, "as many as fit");
        assertFalse(decisions.pinned(id, "Use Postgres, never MySQL."), "the oldest went first");
        assertTrue(of(id).getLast().text().startsWith("19 "), "the newest stays");
    }

    @Test
    void theListGoesToTheAgentOnceAfterEachCompactionAndNeverBefore() {
        String id = "chat-1";
        decisions.pin(id, "Keep the public API as it is.");
        assertNull(decisions.takeNote(id), "no compaction yet: no note");

        decisions.heard(id, new TranscriptEvent.Compacted("auto", 120_000, 1));
        String note = decisions.takeNote(id);
        assertNotNull(note);
        assertTrue(note.startsWith("<decisions>") && note.endsWith("</decisions>"), note);
        assertTrue(note.contains("- [Pinned] Keep the public API as it is."), note);
        assertNull(decisions.takeNote(id), "once: the next prompt carries nothing");

        decisions.pin(id, "Tests before the fix.");
        assertNull(decisions.takeNote(id), "a decision alone sends nothing");
        decisions.heard(id, new TranscriptEvent.Compacted("manual", 0, 2));
        String again = decisions.takeNote(id);
        assertNotNull(again, "the next compaction sends it again");
        assertTrue(again.contains("Tests before the fix."));
    }

    @Test
    void aCompactionWithNothingDecidedSendsNoNoteAndDoesNotWaitForTheNextDecision() {
        String id = "chat-1";
        decisions.heard(id, new TranscriptEvent.Compacted("auto", 0, 1));
        assertNull(decisions.takeNote(id));
        decisions.pin(id, "Decided after the compaction.");
        assertNull(decisions.takeNote(id), "the note went (empty) with that prompt; the agent saw this one itself");
    }

    @Test
    void aChangeIsWrittenOnlyWhenItChangesSomethingAndAChangeMadeWhileReadingIsKept() {
        store.files.put("chat-1", SessionContinuity.EMPTY.withRecall(List.of("first prompt")));
        store.holdReads = true;
        decisions.pin("chat-1", "Pinned while the file is read.");
        assertTrue(store.writes.isEmpty(), "nothing is written before the file is read");
        store.finish();
        assertEquals(List.of("first prompt"), decisions.of("chat-1").recall(), "what was read is kept");
        assertTrue(decisions.pinned("chat-1", "Pinned while the file is read."), "and what changed meanwhile");
        assertEquals(1, store.writes.size());

        decisions.heard("chat-1", new TranscriptEvent.UserPrompt("second prompt", null, false));
        decisions.heard("chat-1", new TranscriptEvent.UserPrompt("second prompt", null, false));
        decisions.heard("chat-1", new TranscriptEvent.AgentText("a reply", 0));
        assertEquals(
                List.of("first prompt", "second prompt"), decisions.of("chat-1").recall());
        assertEquals(2, store.writes.size(), "one write for the prompt; none for the same again, or a reply");
        decisions.heard("chat-1", new TranscriptEvent.UserPrompt("fix it", null, false, 0, 0).byAutofix("PR #1"));
        assertEquals(2, decisions.of("chat-1").recall().size(), "Auto-fix's prompt is not the user's to recall");
    }

    @Test
    void theQueueIsKeptWithWhatItAttached() {
        AgentPanel.Outgoing prompt = new AgentPanel.Outgoing(
                "and then the docs",
                List.of(new AgentMention(
                        AgentMention.Kind.FILE, "README.md", "docs", dir.resolve("README.md"), 3, null)),
                true);
        decisions.queueChanged("chat-1", List.of(prompt));
        List<SessionContinuity.QueuedPrompt> queue = decisions.of("chat-1").queue();
        assertEquals(1, queue.size());
        assertEquals(prompt, AdeDecisions.outgoingOf(queue.getFirst()), "read back as it was queued");
        decisions.queueChanged("chat-1", List.of());
        assertTrue(decisions.of("chat-1").queue().isEmpty());
    }

    @Test
    void theFileIsWrittenAndReadBackAndAnEmptyOneIsRemoved() throws Exception {
        Path file = dir.resolve("s.continuity.json");
        SessionContinuity kept = SessionContinuity.EMPTY
                .withDecision(new SessionContinuity.Decision(SessionContinuity.Kind.ANSWER, "Q? → A", 5))
                .compacted()
                .withQueue(List.of(new SessionContinuity.QueuedPrompt(
                        "next",
                        false,
                        List.of(new SessionContinuity.Attached("GIT_DIFF", "Git changes", "", null, 0, null)))))
                .withRecall(List.of("one", "two"));
        kept.write(file);
        assertEquals(kept, SessionContinuity.read(file));

        SessionContinuity.EMPTY.write(file);
        assertFalse(Files.exists(file), "nothing kept: no file");
        assertEquals(SessionContinuity.EMPTY, SessionContinuity.read(file), "a missing file is nothing kept");
        Files.writeString(file, "{not json");
        assertEquals(SessionContinuity.EMPTY, SessionContinuity.read(file), "a broken one too");
    }
}
