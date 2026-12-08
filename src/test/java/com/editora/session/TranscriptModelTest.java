package com.editora.session;

import java.util.ArrayList;
import java.util.List;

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

    @Test
    void aLateViewIsGivenTheEntriesJoinedThenTheLatestState() {
        TranscriptModel model = new TranscriptModel();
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
                        new TranscriptEvent.UserPrompt("Why?", null, false),
                        new TranscriptEvent.AgentText("Because of this."),
                        new TranscriptEvent.ModelLabel("deepseek-reasoner"),
                        new TranscriptEvent.Busy(true)),
                late.seen);
        assertTrue(model.busy());
        assertEquals(2, model.viewCount());
    }

    @Test
    void chunksKeepJoiningAcrossALateAttachAndStopAtTheNextEntry() {
        TranscriptModel model = new TranscriptModel();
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
                        new TranscriptEvent.AgentText("ab"),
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
}
