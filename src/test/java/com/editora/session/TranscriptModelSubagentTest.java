package com.editora.session;

import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import com.editora.agent.AcpJson;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link TranscriptModel}'s subagent runs (docs/ade-side-sessions.md, part A): a run is announced and patched, keeps
 * its own steps apart from the chat's entries, ties to the call that started it, ends, and stays within the model's
 * bounds.
 */
class TranscriptModelSubagentTest {

    private static final class Recorder implements TranscriptView {
        final List<TranscriptEvent> events = new ArrayList<>();

        @Override
        public void apply(TranscriptEvent event) {
            events.add(event);
        }

        long count(Class<?> kind) {
            return events.stream().filter(kind::isInstance).count();
        }
    }

    private final TranscriptModel model = new TranscriptModel(InstantSource.fixed(Instant.ofEpochSecond(1_000)));

    private static AcpJson.SubagentPatch announce(String id, String title) {
        return new AcpJson.SubagentPatch(id, title, "Explore", true, "running", null, null, true, null);
    }

    private static AcpJson.SubagentPatch state(String id, @Nullable String state, @Nullable String stop) {
        return new AcpJson.SubagentPatch(id, null, null, true, state, stop, null, null, null);
    }

    private static TranscriptEvent.ToolCall call(String id, String title, String status) {
        return new TranscriptEvent.ToolCall(new AcpJson.ToolCall(id, title, "read", status, List.of(), "", null));
    }

    /**
     * V8 (ADE UI/UX review 2026-12-11): a run's time is the time it worked, not the time it waited on the user, for a
     * permission of its own or in {@code requires_action}; the views hear a wait begin and end.
     */
    @Test
    void aRunsTimeLeavesOutWhatItWaitedOnTheUser() {
        java.util.concurrent.atomic.AtomicLong seconds = new java.util.concurrent.atomic.AtomicLong(1_000);
        TranscriptModel timed = new TranscriptModel(() -> Instant.ofEpochSecond(seconds.get()));
        Recorder view = new Recorder();
        timed.attach(view);
        timed.add(new TranscriptEvent.UserPrompt("go", null, false));
        timed.subagent(announce("s/a", "Explore"));
        seconds.addAndGet(10); // worked 10 s
        long before = view.count(TranscriptEvent.Subagent.class);
        long asked = timed.askPermission(new AcpJson.PermissionRequest("Run ls?", List.of(), null, "s/a"), a -> {});
        assertEquals(before + 1, view.count(TranscriptEvent.Subagent.class), "the wait began: views told");
        seconds.addAndGet(300); // waited 5 min
        assertEquals(Duration.ofSeconds(10), run(timed).worked(Instant.ofEpochSecond(seconds.get())), "waiting");
        timed.settlePermission(asked, null);
        seconds.addAndGet(5); // worked 5 s more
        assertEquals(Duration.ofSeconds(15), run(timed).worked(Instant.ofEpochSecond(seconds.get())));
        timed.subagent(state("s/a", SubagentRun.REQUIRES_ACTION, null));
        seconds.addAndGet(60);
        timed.subagent(state("s/a", SubagentRun.RUNNING, null));
        seconds.addAndGet(5);
        timed.subagent(state("s/a", SubagentRun.IDLE, "end_turn"));
        seconds.addAndGet(100); // ended: time stops
        assertEquals(Duration.ofSeconds(20), run(timed).worked(Instant.ofEpochSecond(seconds.get())));
        assertEquals(Duration.ofSeconds(360), run(timed).waited());
    }

    private static SubagentRun run(TranscriptModel m) {
        return m.runs().getFirst();
    }

    @Test
    void aRunIsOneEntryAndKeepsItsStepsApartFromTheChats() {
        Recorder view = new Recorder();
        model.attach(view);
        model.add(new TranscriptEvent.UserPrompt("go", null, false));
        model.add(new TranscriptEvent.AgentText("Starting."));
        SubagentRun run = model.subagent(announce("s/a", "Explore the code"));
        assertEquals(SubagentRun.RUNNING, run.state());
        assertTrue(run.cancellable());
        assertTrue(model.hasRun("s/a"));

        assertTrue(model.subagentStep("s/a", new TranscriptEvent.AgentText("Reading ")));
        assertTrue(model.subagentStep("s/a", new TranscriptEvent.AgentText("the code.")));
        assertTrue(model.subagentStep("s/a", call("r1", "Read Foo.java", "in_progress")));
        assertTrue(model.subagentStep("s/a", call("r1", null, "completed")));
        assertTrue(model.subagentStep("s/a", call("r2", "Run mvn", "in_progress")));
        assertTrue(model.subagentStep("s/a", call("r2", null, "failed")));
        assertTrue(model.subagentStep("s/a", new TranscriptEvent.Thought("hmm")));

        // The chat's entries: the prompt, its text and the run; the run's steps are its own.
        List<TranscriptEvent> entries = model.entries();
        assertEquals(3, entries.size(), entries.toString());
        assertTrue(entries.get(2) instanceof TranscriptEvent.Subagent);
        SubagentRun now = model.run("s/a");
        assertEquals(2, now.calls());
        assertEquals(0, now.running());
        assertEquals(1, now.failed());
        assertEquals("Run mvn", now.latestStep());
        assertEquals(2, now.messages(), "one reply, joined from two chunks, and one thought");
        assertEquals("Reading the code.".length() + 3, now.textChars());
        List<AcpJson.ToolCall> calls = model.runCalls("s/a");
        assertEquals(
                List.of("Read Foo.java", "Run mvn"),
                calls.stream().map(AcpJson.ToolCall::title).toList());
        assertEquals("completed", calls.get(0).status(), "updates merged into the call, as top-level calls are");
        List<TranscriptEvent> texts = model.runTexts("s/a");
        assertEquals(new TranscriptEvent.AgentText("Reading the code."), texts.get(0));
        assertEquals(new TranscriptEvent.Thought("hmm"), texts.get(1));

        // A view hears the run once, then each step with the run's state after it; never a step as the chat's.
        assertEquals(1, view.count(TranscriptEvent.Subagent.class));
        assertEquals(7, view.count(TranscriptEvent.SubagentStep.class));
        assertEquals(0, view.count(TranscriptEvent.ToolCall.class));
        assertEquals(1, view.count(TranscriptEvent.AgentText.class), "only the chat's own reply");
    }

    @Test
    void aViewThatAttachesLaterIsGivenTheRunAsItIsNowThenItsSteps() {
        model.subagent(announce("s/a", "Explore"));
        model.subagentStep("s/a", call("r1", "Read A", "in_progress"));
        model.subagentStep("s/a", call("r1", null, "completed"));
        model.subagentStep("s/a", new TranscriptEvent.AgentText("done"));
        model.subagent(state("s/a", "idle", "end_turn"));

        Recorder late = new Recorder();
        model.attach(late);
        TranscriptEvent.Subagent run = (TranscriptEvent.Subagent) late.events.get(0);
        assertEquals(SubagentRun.IDLE, run.run().state(), "the latest state, in the run's place");
        assertEquals("end_turn", run.run().stopReason());
        TranscriptEvent.SubagentStep first = (TranscriptEvent.SubagentStep) late.events.get(1);
        assertEquals(
                "completed", ((TranscriptEvent.ToolCall) first.step()).call().status());
        assertEquals(new TranscriptEvent.AgentText("done"), ((TranscriptEvent.SubagentStep) late.events.get(2)).step());
    }

    @Test
    void aPatchChangesOnlyWhatItGivesAndAnIdleRunEndsItsUnfinishedCalls() {
        model.subagent(announce("s/a", "Explore"));
        model.subagentStep("s/a", call("r1", "Read A", "in_progress"));
        assertEquals(1, model.run("s/a").running());
        assertEquals(1, model.activeRuns());

        model.subagent(new AcpJson.SubagentPatch("s/a", "Explore more", null, false, null, null, null, null, null));
        assertEquals("Explore more", model.run("s/a").title());
        assertEquals("Explore", model.run("s/a").description());
        assertEquals(SubagentRun.RUNNING, model.run("s/a").state(), "no state given: unchanged");

        model.subagent(new AcpJson.SubagentPatch(
                "s/a", null, null, true, "idle", "error", "Authentication required", false, null));
        SubagentRun ended = model.run("s/a");
        assertTrue(ended.failedRun());
        assertEquals("Authentication required", ended.error());
        assertFalse(ended.cancellable());
        assertEquals(Instant.ofEpochSecond(1_000), ended.ended());
        assertEquals(0, ended.running());
        assertEquals(1, ended.failed(), "its unfinished call can no longer finish");
        assertEquals("failed", model.runCalls("s/a").get(0).status());
        assertEquals(0, model.activeRuns());

        model.subagent(state("s/a", null, null));
        assertEquals(SubagentRun.UNKNOWN, model.run("s/a").state(), "a cleared state is unknown, not idle");
    }

    @Test
    void aRunIsTiedToTheCallThatNamesItBeforeOrAfterItIsAnnounced() {
        model.subagent(announce("s/a", "A"));
        model.linkSubagent("s/a", "task-a");
        assertEquals("task-a", model.run("s/a").toolCallId());

        model.linkSubagent("s/b", "task-b"); // the call names it first
        model.subagent(announce("s/b", "B"));
        assertEquals("task-b", model.run("s/b").toolCallId());
        assertEquals(
                List.of("s/a", "s/b"),
                model.runs().stream().map(SubagentRun::id).toList());
    }

    @Test
    void aStepOfAnUnknownRunOrOfAnotherKindIsRefused() {
        assertFalse(model.subagentStep("nope", new TranscriptEvent.AgentText("x")));
        model.subagent(announce("s/a", "A"));
        assertFalse(model.subagentStep("s/a", new TranscriptEvent.Line("x")));
        assertNull(model.run("nope"));
        assertEquals(List.of(), model.runCalls("nope"));
        assertEquals(List.of(), model.runTexts("nope"));
        assertThrows(IllegalArgumentException.class, () -> model.add(new TranscriptEvent.Subagent(model.run("s/a"))));
        assertThrows(
                IllegalArgumentException.class,
                () -> model.add(new TranscriptEvent.SubagentStep(model.run("s/a"), new TranscriptEvent.AgentText(""))));
    }

    @Test
    void aStoppedRunsWaitingRequestEndsUnansweredTheChatsStaysAsked() {
        model.subagent(announce("s/b", "B"));
        AtomicReference<String> child = new AtomicReference<>("waiting");
        AtomicReference<String> own = new AtomicReference<>("waiting");
        AcpJson.PermissionRequest fromChild = new AcpJson.PermissionRequest("Run mvn", List.of(), null, "s/b");
        AcpJson.PermissionRequest fromChat = new AcpJson.PermissionRequest("Edit", List.of(), null, "s");
        model.askPermission(fromChild, child::set);
        model.askPermission(fromChat, own::set);
        model.subagent(state("s/b", "idle", "cancelled"));
        assertNull(child.get(), "the cancelled outcome");
        assertEquals("waiting", own.get());
        assertEquals(1, model.pendingPermissions());
    }

    @Test
    void aRunsTextIsKeptUpToItsCapAndCountedPastIt() {
        model.subagent(announce("s/a", "A"));
        String big = "x".repeat(TranscriptModel.SUBAGENT_TEXT_CHARS - 10);
        model.subagentStep("s/a", new TranscriptEvent.AgentText(big));
        model.subagentStep("s/a", new TranscriptEvent.AgentText("y".repeat(100)));
        model.subagentStep("s/a", new TranscriptEvent.Thought("z".repeat(100)));
        SubagentRun run = model.run("s/a");
        assertEquals(big.length() + 200, run.textChars(), "every character counted");
        assertEquals(2, run.messages());
        int kept =
                model.runTexts("s/a").stream().mapToInt(TranscriptEvent::chars).sum();
        assertEquals(TranscriptModel.SUBAGENT_TEXT_CHARS, kept, "kept to the cap");
    }

    @Test
    void aRunOfVeryManyStepsKeepsTheModelWithinItsBounds() {
        model.add(new TranscriptEvent.UserPrompt("go", null, false));
        model.subagent(announce("s/a", "A"));
        int steps = TranscriptModel.MAX_ENTRIES + 500;
        for (int i = 0; i < steps; i++) {
            model.subagentStep("s/a", call("c" + i, "Read " + i, "completed"));
        }
        assertTrue(model.entries().size() + model.runEntries() <= TranscriptModel.MAX_ENTRIES);
        assertEquals(steps, model.run("s/a").calls(), "every call counted, the oldest no longer kept");
        assertEquals("Read " + (steps - 1), model.run("s/a").latestStep());
        List<AcpJson.ToolCall> kept = model.runCalls("s/a");
        assertEquals("c" + (steps - 1), kept.getLast().id(), "the newest kept");
        assertTrue(model.entryChars() <= TranscriptModel.MAX_CHARS);
    }

    @Test
    void anOldRunDroppedByTheBoundTakesItsStepsWithItAndANewOneIsAnnouncedAgain() {
        model.subagent(announce("s/old", "Old"));
        for (int i = 0; i < 50; i++) {
            model.subagentStep("s/old", call("o" + i, "Read", "completed"));
        }
        String big = "w".repeat(10_000);
        for (int i = 0; i < TranscriptModel.MAX_CHARS / big.length() + 2; i++) {
            model.add(new TranscriptEvent.Line(big));
        }
        assertFalse(model.hasRun("s/old"), "the oldest entry went, and the run with it");
        assertEquals(0, model.runEntries());
        assertFalse(model.subagentStep("s/old", call("o99", "Read", "completed")));
        assertTrue(model.entryChars() <= TranscriptModel.MAX_CHARS);
    }

    @Test
    void aClearForgetsTheRuns() {
        model.subagent(announce("s/a", "A"));
        model.subagentStep("s/a", call("c", "Read", "in_progress"));
        model.linkSubagent("s/z", "t");
        model.clear();
        assertTrue(model.runs().isEmpty());
        assertEquals(0, model.activeRuns());
        assertEquals(0, model.runEntries());
        model.subagent(announce("s/z", "Z"));
        assertNull(model.run("s/z").toolCallId(), "a link from before the clear is not kept");
    }

    @Test
    void endRunsEndsTheActiveOnesCancelledAndTheirRequests() {
        TranscriptModel model = new TranscriptModel();
        model.subagent(new AcpJson.SubagentPatch("s/a", "A", "", true, "running", null, null, true, null));
        model.subagent(new AcpJson.SubagentPatch("s/b", "B", "", true, "idle", "end_turn", null, null, null));
        String[] answer = {"unset"};
        model.askPermission(new AcpJson.PermissionRequest("Run it", List.of(), null, "s/a"), a -> answer[0] = a);
        model.endRuns();
        assertEquals(0, model.activeRuns());
        assertEquals("cancelled", model.run("s/a").stopReason());
        assertEquals("end_turn", model.run("s/b").stopReason(), "an ended run is left as it ended");
        assertNull(answer[0], "its request settled unanswered");
    }

    @Test
    void aRunTheBoundsDroppedIsKnownAsDroppedAndNotLinkedAgain() {
        TranscriptModel model = new TranscriptModel();
        model.subagent(new AcpJson.SubagentPatch("s/a", "A", "", true, "running", null, null, true, null));
        for (int i = 0; i < TranscriptModel.MAX_ENTRIES; i++) {
            model.add(new TranscriptEvent.Line("line " + i));
        }
        assertFalse(model.hasRun("s/a"));
        assertTrue(model.droppedRun("s/a"));
        assertFalse(model.droppedRun("s/b"));
        model.linkSubagent("s/a", "call-1");
        assertFalse(model.hasRun("s/a"), "its link did not bring it back");
        model.clear();
        assertFalse(model.droppedRun("s/a"), "a cleared chat forgets it");
    }
}
