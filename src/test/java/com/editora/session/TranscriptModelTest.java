package com.editora.session;

import java.time.Instant;
import java.time.InstantSource;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import com.editora.agent.AcpJson;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** One chat, several views: what a late view is given, and a permission request answered once for all. */
class TranscriptModelTest {

    private static final AcpJson.PermissionRequest EDIT = new AcpJson.PermissionRequest(
            "Edit Main.java",
            List.of(
                    new AcpJson.PermissionOption("allow", "Allow", "allow_once"),
                    new AcpJson.PermissionOption("reject", "Reject", "reject_once")),
            null);

    /** A view that writes down what it is given. */
    private static final class Recorder implements TranscriptView {
        final List<TranscriptEvent> seen = new ArrayList<>();

        @Override
        public void apply(TranscriptEvent event) {
            seen.add(event);
        }
    }

    /** A fixed time the tests' clocks give. */
    private static final long T0 = 1_797_000_000_000L;

    /**
     * The model stamps a prompt and a reply with its clock when they come (the hover row says when a message was
     * sent, docs/agent-message-hover.md); a reply's joined chunks keep the first one's time, and an event that knows
     * its own time (a log read back) or that its time is not known keeps that.
     */
    @Test
    void promptsAndRepliesAreStampedWhenTheyComeAndAJoinedReplyKeepsItsFirstTime() {
        long[] now = {T0};
        TranscriptModel model = new TranscriptModel(() -> Instant.ofEpochMilli(now[0]));
        model.add(new TranscriptEvent.UserPrompt("Why?", null, false));
        now[0] = T0 + 1_000;
        model.add(new TranscriptEvent.AgentText("Because "));
        now[0] = T0 + 5_000;
        model.add(new TranscriptEvent.AgentText("of this."));
        model.add(TranscriptEvent.UserPrompt.sentAt("Old", null, true, T0 - 60_000));
        model.add(new TranscriptEvent.AgentText("replayed", TranscriptEvent.UNKNOWN_TIME));
        assertEquals(
                List.of(
                        new TranscriptEvent.UserPrompt("Why?", null, false, 1).stamped(T0),
                        new TranscriptEvent.AgentText("Because of this.", T0 + 1_000),
                        new TranscriptEvent.UserPrompt("Old", null, true, 2).stamped(T0 - 60_000),
                        new TranscriptEvent.AgentText("replayed", TranscriptEvent.UNKNOWN_TIME)),
                model.entries());
    }

    @Test
    void aLateViewIsGivenTheEntriesJoinedThenTheLatestState() {
        TranscriptModel model = new TranscriptModel(InstantSource.fixed(Instant.ofEpochMilli(T0)));
        Recorder early = new Recorder();
        model.attach(early);
        model.add(new TranscriptEvent.ModelLabel("deepseek-chat"));
        model.add(new TranscriptEvent.UserPrompt("Why?", null, false));
        model.add(new TranscriptEvent.AgentText("Because "));
        model.add(new TranscriptEvent.AgentText("of this."));
        model.add(new TranscriptEvent.ModelLabel("deepseek-reasoner"));
        model.add(new TranscriptEvent.Busy(true));

        assertEquals(6, early.seen.size(), "a live view is given every chunk as it comes");

        Recorder late = new Recorder();
        model.attach(late);
        assertEquals(
                List.of(
                        new TranscriptEvent.UserPrompt("Why?", null, false, 1).stamped(T0), // turn 1, sent at T0
                        new TranscriptEvent.AgentText("Because of this.", T0),
                        new TranscriptEvent.ModelLabel("deepseek-reasoner"),
                        new TranscriptEvent.Busy(true)),
                late.seen);
        assertTrue(model.busy());
        assertEquals(2, model.viewCount());
    }

    @Test
    void chunksKeepJoiningAcrossALateAttachAndStopAtTheNextEntry() {
        TranscriptModel model = new TranscriptModel(InstantSource.fixed(Instant.ofEpochMilli(T0)));
        for (int i = 0; i < 1_000; i++) {
            model.add(new TranscriptEvent.Thought("t"));
        }
        model.attach(new Recorder()); // reads the entries part-way through the thought
        model.add(new TranscriptEvent.Thought("!"));
        model.add(new TranscriptEvent.AgentText("a"));
        model.add(new TranscriptEvent.AgentText("b"));
        model.add(new TranscriptEvent.Line("done"));

        assertEquals(
                List.of(
                        new TranscriptEvent.Thought("t".repeat(1_000) + "!"),
                        new TranscriptEvent.AgentText("ab", T0),
                        new TranscriptEvent.Line("done")),
                model.entries());
    }

    @Test
    void theFirstAnswerFromAnyViewWinsAndEveryViewHearsIt() {
        TranscriptModel model = new TranscriptModel();
        Recorder a = new Recorder();
        Recorder b = new Recorder();
        model.attach(a);
        model.attach(b);
        List<String> answers = new ArrayList<>();

        long id = model.askPermission(EDIT, answers::add);
        assertEquals(1, model.pendingPermissions());
        assertTrue(model.settlePermission(id, "allow"));
        assertFalse(model.settlePermission(id, "reject"), "a second answer is too late");

        assertEquals(List.of("allow"), answers);
        assertEquals(0, model.pendingPermissions());
        TranscriptEvent settled = new TranscriptEvent.PermissionSettled(id, "allow");
        assertEquals(settled, a.seen.getLast());
        assertEquals(settled, b.seen.getLast());
    }

    @Test
    void clearingEndsWaitingRequestsUnansweredAndDropsTheTitle() {
        TranscriptModel model = new TranscriptModel();
        List<String> answers = new ArrayList<>();
        model.add(new TranscriptEvent.Title("Fix the build"));
        model.askPermission(EDIT, answers::add);

        model.clear();

        assertEquals(1, answers.size());
        assertNull(answers.getFirst(), "the agent hears it went unanswered");
        assertEquals("", model.title());
        assertTrue(model.entries().isEmpty());
        Recorder late = new Recorder();
        model.attach(late);
        assertEquals(List.of(new TranscriptEvent.Title("")), late.seen);
    }

    @Test
    void aPromptDropsTheLastTurnsPlanFromTheReplay() {
        TranscriptModel model = new TranscriptModel();
        model.add(new TranscriptEvent.Plan(List.of(new AcpJson.PlanEntry("Read the code", "completed"))));
        model.add(new TranscriptEvent.UserPrompt("Next task", null, false));

        Recorder late = new Recorder();
        model.attach(late);
        assertTrue(late.seen.stream().noneMatch(e -> e instanceof TranscriptEvent.Plan));
    }

    private static TranscriptEvent.Plan plan(String... statuses) {
        List<AcpJson.PlanEntry> entries = new ArrayList<>();
        for (int i = 0; i < statuses.length; i++) {
            entries.add(new AcpJson.PlanEntry("task " + i, statuses[i]));
        }
        return new TranscriptEvent.Plan(entries);
    }

    @Test
    void eachTurnsLastPlanIsKeptWithWhenItFirstArrived() {
        AtomicLong now = new AtomicLong(1_000);
        TranscriptModel model = new TranscriptModel(() -> Instant.ofEpochMilli(now.get()));
        assertTrue(model.plans().isEmpty());
        assertNull(model.lastPlan());

        model.add(new TranscriptEvent.UserPrompt("first", null, false));
        model.add(plan("in_progress", "pending"));
        now.set(2_000);
        model.add(plan("completed", "in_progress")); // the same turn's list, updated
        model.add(new TranscriptEvent.Plan(List.of())); // "no plan" is not a task list
        model.add(new TranscriptEvent.UserPrompt("second", null, false));
        now.set(3_000);
        model.add(plan("pending"));

        List<TranscriptModel.PlanRun> runs = model.plans();
        assertEquals(2, runs.size(), "one run per turn: " + runs);
        assertEquals(1, runs.get(0).turn());
        assertEquals(Instant.ofEpochMilli(1_000), runs.get(0).arrived(), "when the turn's list first came");
        assertEquals(Instant.ofEpochMilli(2_000), runs.get(0).updated());
        assertEquals(1, runs.get(0).done());
        assertEquals(2, runs.get(1).turn());
        assertEquals(runs.get(1), model.lastPlan());
        assertEquals(2, model.turn());
    }

    @Test
    void keptPlansAreBoundedAndGoWithAClear() {
        TranscriptModel model = new TranscriptModel(InstantSource.fixed(Instant.EPOCH));
        for (int i = 0; i < TranscriptModel.MAX_PLANS + 5; i++) {
            model.add(new TranscriptEvent.UserPrompt("turn " + i, null, false));
            model.add(plan("completed"));
        }
        List<TranscriptModel.PlanRun> runs = model.plans();
        assertEquals(TranscriptModel.MAX_PLANS, runs.size());
        assertEquals(6, runs.getFirst().turn(), "the oldest turns dropped first");

        model.clear();
        assertTrue(model.plans().isEmpty());
        assertNull(model.lastPlan());
    }

    @Test
    void entriesPastTheBoundAreNoLongerReplayed() {
        TranscriptModel model = new TranscriptModel();
        String block = "x".repeat(TranscriptModel.MAX_CHARS / 4);
        for (int i = 0; i < 6; i++) {
            model.add(new TranscriptEvent.Line(i + block));
        }
        List<TranscriptEvent> kept = model.entries();
        assertTrue(kept.size() < 6);
        assertEquals(new TranscriptEvent.Line(5 + block), kept.getLast(), "the newest stays");
    }

    @Test
    void permissionsAndSummariesGoThroughTheModelsOwnMethods() {
        TranscriptModel model = new TranscriptModel();
        assertThrows(IllegalArgumentException.class, () -> model.add(new TranscriptEvent.PermissionSettled(1, null)));
        Runnable none = () -> {};
        long id = model.turnSummary(2, new TranscriptEvent.TurnActions(none, none, none, none));
        model.turnFiles(id, List.of());
        assertEquals(2, model.entries().size());
    }

    @Test
    void eachPromptIsNumberedByTheTurnItStartsAcrossAClear() {
        TranscriptModel model = new TranscriptModel();
        Recorder view = new Recorder();
        model.attach(view);
        model.add(new TranscriptEvent.UserPrompt("one", null, false));
        model.add(new TranscriptEvent.UserPrompt("two", null, false));
        model.clear();
        model.add(new TranscriptEvent.UserPrompt("three", null, false));
        List<Integer> turns = view.seen.stream()
                .filter(e -> e instanceof TranscriptEvent.UserPrompt)
                .map(e -> ((TranscriptEvent.UserPrompt) e).turn())
                .toList();
        assertEquals(List.of(1, 2, 3), turns, "a clear does not restart the count: Rewind names prompts by it");
        assertEquals(3, ((TranscriptEvent.UserPrompt) model.entries().get(0)).turn(), "kept numbered for a replay");
    }

    @Test
    void lastReplyIsTheNewestTurnsLastReplyOnly() {
        TranscriptModel model = new TranscriptModel();
        assertNull(model.lastReply());
        model.add(new TranscriptEvent.UserPrompt("one", null, false));
        model.add(new TranscriptEvent.AgentText("first "));
        model.add(new TranscriptEvent.AgentText("answer"));
        assertEquals("first answer", model.lastReply(), "joined chunks, read while still joining");
        model.add(new TranscriptEvent.Line("a note"));
        assertEquals("first answer", model.lastReply());
        model.add(new TranscriptEvent.UserPrompt("two", null, false));
        assertNull(model.lastReply(), "the newest turn has no reply yet: none from the turn before");
    }

    @Test
    void aRewindIsAnEntryEveryViewGetsAndAReplayKeeps() {
        TranscriptModel model = new TranscriptModel();
        model.add(new TranscriptEvent.UserPrompt("one", null, false));
        model.add(new TranscriptEvent.Rewound(1, 1, "Rewound turn 1"));
        Recorder late = new Recorder();
        model.attach(late);
        assertTrue(late.seen.contains(new TranscriptEvent.Rewound(1, 1, "Rewound turn 1")));
    }

    private static final AcpJson.ModeInfo PLAN = new AcpJson.ModeInfo("plan", "Plan", "");
    private static final AcpJson.ModeInfo CODE = new AcpJson.ModeInfo("code", "Code", "");

    /**
     * ADE full review 2026-12-10, T5 and L3: a plan that waits is the model's, so every view, a late one too, offers
     * it until it is answered, and once answered it never waits again.
     */
    @Test
    void aPlanWaitsOnceUntilAnsweredAndALateViewIsToldBoth() {
        TranscriptModel model = new TranscriptModel();
        model.add(new TranscriptEvent.UserPrompt("plan it", null, false));
        long id = model.planWait(PLAN, CODE, "1. Read");
        assertTrue(id > 0);
        assertTrue(model.planWaits());
        assertEquals(id, model.waitingPlan());
        assertEquals(-1, model.planWait(PLAN, CODE, "again"), "one plan waits at a time");

        Recorder late = new Recorder();
        model.attach(late);
        assertTrue(late.seen.contains(new TranscriptEvent.PlanWait(id, PLAN, CODE, "1. Read")));

        assertTrue(model.answerPlan(id, TranscriptEvent.PlanOutcome.REJECT));
        assertFalse(model.answerPlan(id, TranscriptEvent.PlanOutcome.IMPLEMENT), "the first answer wins");
        assertFalse(model.planWaits());
        assertEquals(-1, model.waitingPlan());
        assertTrue(late.seen.contains(new TranscriptEvent.PlanAnswered(id, TranscriptEvent.PlanOutcome.REJECT)));
        assertEquals(-1, model.planWait(PLAN, CODE, "1. Read"), "the turn's plan was answered: not offered again");

        Recorder later = new Recorder();
        model.attach(later);
        assertTrue(later.seen.contains(new TranscriptEvent.PlanAnswered(id, TranscriptEvent.PlanOutcome.REJECT)));

        // The next turn may wait again; a prompt ends the wait unanswered.
        model.add(new TranscriptEvent.UserPrompt("plan again", null, false));
        long next = model.planWait(PLAN, CODE, "1. Fix");
        assertTrue(next > id);
        model.add(new TranscriptEvent.UserPrompt("never mind", null, false));
        assertFalse(model.planWaits());
        assertFalse(model.answerPlan(0, TranscriptEvent.PlanOutcome.LEFT));
        assertThrows(IllegalArgumentException.class, () -> model.add(new TranscriptEvent.PlanWait(9, PLAN, null, "")));
        assertThrows(
                IllegalArgumentException.class,
                () -> model.add(new TranscriptEvent.PlanAnswered(9, TranscriptEvent.PlanOutcome.LEFT)));
    }

    /** A failed turn has no plan to approve: its wait is dropped, before or after the failure, and the clear resets. */
    @Test
    void aFailedTurnLeavesNoPlanWaiting() {
        TranscriptModel model = new TranscriptModel();
        model.add(new TranscriptEvent.UserPrompt("plan it", null, false));
        model.add(new TranscriptEvent.Failure("boom", null));
        assertEquals(-1, model.planWait(PLAN, CODE, ""));

        model.add(new TranscriptEvent.UserPrompt("plan it", null, false));
        assertTrue(model.planWait(PLAN, CODE, "") > 0);
        model.add(new TranscriptEvent.Failure("boom", null));
        assertFalse(model.planWaits());

        model.add(new TranscriptEvent.UserPrompt("plan it", null, false));
        assertTrue(model.planWait(PLAN, null, "") > 0);
        model.clear();
        assertFalse(model.planWaits());
        model.add(new TranscriptEvent.UserPrompt("plan it", null, false));
        assertTrue(model.planWait(PLAN, null, "") > 0, "a cleared chat starts afresh");
        assertEquals(7, new TranscriptEvent.PlanWait(1, PLAN, null, "1. Read").chars());
    }

    /**
     * ADE review 2026-12-10, T4: a tool call's output (up to 20 KB) did not count toward the bound, and every update
     * of a call was kept: a day-long chat of build output kept tens of MB past the documented million characters.
     * Output counts, and a call is kept once, as its updates merged.
     */
    @Test
    void toolOutputCountsTowardTheBoundAndACallIsKeptAsItsUpdatesMerged() {
        TranscriptModel model = new TranscriptModel();
        String output = "o".repeat(20_000);
        for (int i = 0; i < 80; i++) { // 1.6 million characters of output
            String id = "call-" + i;
            model.add(new TranscriptEvent.ToolCall(
                    new AcpJson.ToolCall(id, "mvn test " + i, "execute", "pending", List.of(), "", null)));
            model.add(new TranscriptEvent.ToolCall(
                    new AcpJson.ToolCall(id, null, null, "in_progress", List.of(), output, null)));
            model.add(new TranscriptEvent.ToolCall(
                    new AcpJson.ToolCall(id, null, null, "completed", List.of(), "", null)));
        }
        assertTrue(model.entryChars() <= TranscriptModel.MAX_CHARS, "within the bound: " + model.entryChars());
        List<TranscriptEvent> kept = model.entries();
        assertTrue(kept.size() < 80, "the oldest calls went: " + kept.size());
        assertEquals(
                kept.size(),
                kept.stream()
                        .map(e -> ((TranscriptEvent.ToolCall) e).call().id())
                        .distinct()
                        .count(),
                "one entry per call, not one per update");

        Recorder late = new Recorder();
        model.attach(late);
        TranscriptEvent.ToolCall last = (TranscriptEvent.ToolCall) late.seen.stream()
                .filter(e -> e instanceof TranscriptEvent.ToolCall)
                .reduce((a, b) -> b)
                .orElseThrow();
        assertEquals("call-79", last.call().id());
        assertEquals("mvn test 79", last.call().title(), "the first update's title stays");
        assertEquals("completed", last.call().status(), "the last update's status");
        assertEquals(output, last.call().output(), "the output an update gave stays");
        assertEquals("execute", last.call().kind());
    }

    @Test
    void aToolCallCountsItsCommandAndDiffLines() {
        AcpJson.ToolCall call = new AcpJson.ToolCall(
                "c",
                "Edit",
                "edit",
                "completed",
                List.of(),
                "out",
                "sed",
                List.of(new com.editora.agent.DiffPreview(
                        "A.java", false, 1, 1, List.of(new com.editora.agent.DiffPreview.Line('+', "abc", 1)), 0)),
                null);
        assertEquals(
                "Edit".length() + "out".length() + "sed".length() + "A.java".length() + 4,
                new TranscriptEvent.ToolCall(call).chars());
    }

    @Test
    void aPromptSentDuringATurnJoinsItAndARewindResumesAtTheLastMessageBeforeAPrompt() {
        TranscriptModel model = new TranscriptModel(InstantSource.fixed(Instant.ofEpochMilli(T0)));
        model.add(new TranscriptEvent.UserPrompt("one", null, false).sentAs("p-1", false));
        model.add(new TranscriptEvent.AgentText("A"));
        model.add(new TranscriptEvent.MessageMark("m-1"));
        model.add(new TranscriptEvent.UserPrompt("also", null, false).sentAs("p-1b", true));
        model.add(new TranscriptEvent.MessageMark("m-2"));
        model.add(new TranscriptEvent.UserPrompt("two", null, false).sentAs("p-2", false));
        model.add(new TranscriptEvent.AgentText("B"));
        model.add(new TranscriptEvent.MessageMark("m-3"));

        assertEquals(2, model.turn(), "the prompt sent during turn 1 started none");
        List<Integer> turns = model.entries().stream()
                .filter(e -> e instanceof TranscriptEvent.UserPrompt)
                .map(e -> ((TranscriptEvent.UserPrompt) e).turn())
                .toList();
        assertEquals(List.of(1, 1, 2), turns);
        assertEquals(
                TranscriptModel.CONVERSATION_START,
                model.resumePoint(1),
                "nothing before it: a rewind to the first prompt starts the conversation again");
        assertEquals("m-2", model.resumePoint(2), "after the message that answered the prompt sent during turn 1");
        assertEquals("p-2", model.promptMessageId(2));
        assertNull(model.resumePoint(3), "no such turn");
        assertTrue(
                model.entries().stream().noneMatch(e -> e instanceof TranscriptEvent.MessageMark),
                "marks take no room from what the chat shows");
        model.restartTurns();
        assertNull(model.resumePoint(2), "a replay numbers its prompts again, and names their points again");
    }

    @Test
    void aRewindPointIsNotKnownWhenAnEarlierTurnLeftNoMark() {
        TranscriptModel model = new TranscriptModel(InstantSource.fixed(Instant.ofEpochMilli(T0)));
        model.add(new TranscriptEvent.UserPrompt("one", null, false)); // from a log written before marks were kept
        model.add(new TranscriptEvent.AgentText("A"));
        model.add(new TranscriptEvent.UserPrompt("two", null, false).sentAs("p-2", false));
        assertNull(model.resumePoint(2));
    }
}
