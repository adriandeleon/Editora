package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import com.editora.i18n.Messages;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link AgentChangeSets}: what each turn keeps, and where an MCP agent's turn ends. */
class AgentChangeSetsTest {

    @org.junit.jupiter.api.BeforeAll
    static void english() {
        Messages.init("en");
    }

    private final AtomicLong now = new AtomicLong(1_000);
    private final AgentChangeSets sets = new AgentChangeSets(now::get);
    private final Path a = Path.of("/r/A.java");
    private final Path b = Path.of("/r/B.java");

    @Test
    void aTurnSummarysButtonLooksTheTurnUpAndSaysWhenItIsGone() {
        // AGENTUI-13: each summary's buttons held its turn, so every file's text before it stayed alive after the
        // change sets dropped the turn, outside their budget.
        AgentChangeSets small = new AgentChangeSets(now::get, 10);
        small.beginTurn("Editora Agent");
        small.beforeAgentWrite(a, "0123456789", false);
        AgentChangeSets.Turn first = small.endTurn();
        List<AgentChangeSets.Turn> done = new ArrayList<>();
        int[] gone = new int[1];
        Runnable undo = AgentCoordinator.turnAction(small, first, done::add, () -> gone[0]++);
        undo.run();
        assertEquals(1, done.size(), "kept: the button works on it");
        assertEquals(first.number(), done.get(0).number());

        small.beginTurn("Editora Agent");
        small.beforeAgentWrite(b, "abcdefghij", false); // past the budget: the first turn is dropped
        small.endTurn();
        assertNull(small.turn(first.number()));
        undo.run();
        assertEquals(1, done.size(), "a dropped turn is not acted on");
        assertEquals(1, gone[0], "it says so");

        List<AgentChangeSets.Turn> plain = new ArrayList<>();
        AgentCoordinator.turnAction(null, first, plain::add, () -> {}).run();
        assertEquals(List.of(first), plain, "without change sets, the turn itself");
    }

    @Test
    void aTurnKeepsEachFileAsItWasBeforeItsFirstWrite() {
        sets.beginTurn("Claude Code");
        sets.beforeAgentWrite(a, "one", false);
        sets.beforeAgentWrite(a, "two", false); // a second write in the turn: still "one" before it
        sets.beforeAgentWrite(b, null, false); // created by the turn
        AgentChangeSets.Turn t = sets.endTurn();
        assertEquals("Claude Code", t.agent());
        assertEquals(2, t.fileCount());
        assertEquals("one", t.before().get(a));
        assertNull(t.before().get(b));
        assertEquals(t.number(), sets.latest().number());
    }

    @Test
    void sinceReviewComparesWithWhatYouLastSawOrWithBeforeTheAgent() {
        sets.beginTurn("Claude Code");
        sets.beforeAgentWrite(a, "a0", false);
        sets.endTurn();
        assertEquals(java.util.Map.of(a, "a0"), sets.sinceReview(), "never reviewed: from before the agent");

        sets.markReviewed(java.util.Map.of(a, "a1")); // you looked at a as "a1"
        sets.beginTurn("Claude Code");
        sets.beforeAgentWrite(a, "a1", false);
        sets.beforeAgentWrite(b, null, false); // created after your review
        sets.endTurn();
        java.util.Map<Path, String> since = sets.sinceReview();
        assertEquals(List.of(a, b), List.copyOf(since.keySet()), "in the order first written");
        assertEquals("a1", since.get(a), "from what you saw");
        assertNull(since.get(b), "created by the agent");
    }

    @Test
    void aReviewedTextIsForgottenWithTheLastTurnThatWroteTheFile() {
        sets.beginTurn("Claude Code");
        sets.beforeAgentWrite(a, "a0", false);
        sets.endTurn();
        sets.markReviewed(java.util.Map.of(a, "a1"));
        for (int i = 0; i < AgentChangeSets.KEPT; i++) {
            sets.beginTurn("Claude Code");
            sets.beforeAgentWrite(b, "b" + i, false);
            sets.endTurn();
        }
        assertEquals(List.of(b), List.copyOf(sets.sinceReview().keySet()), "a's turn was dropped");
        sets.beginTurn("Claude Code");
        sets.beforeAgentWrite(a, "a5", false);
        sets.endTurn();
        assertEquals("a5", sets.sinceReview().get(a), "a is new again: from before this turn");
    }

    @Test
    void aTurnThatWroteNothingIsNotAChangeSet() {
        sets.beginTurn("Claude Code");
        assertNull(sets.endTurn());
        assertNull(sets.latest());
    }

    @Test
    void mcpEditsAreOneTurnUntilTheAgentIsQuiet() {
        sets.beforeMcpEdit("MCP agent", a, "a0");
        now.addAndGet(AgentChangeSets.MCP_QUIET_MILLIS - 1);
        sets.beforeMcpEdit("MCP agent", b, "b0");
        assertEquals(2, sets.latest().fileCount(), "one turn");
        now.addAndGet(AgentChangeSets.MCP_QUIET_MILLIS + 1);
        sets.beforeMcpEdit("MCP agent", a, "a1");
        assertEquals("a1", sets.latest().before().get(a), "a new turn after the quiet time");
        assertEquals(2, sets.turns().size());
    }

    @Test
    void theFirstWriteOfEachFileInATurnIsHeardOnce() {
        List<String> heard = new ArrayList<>();
        sets.setOnFirstWrite((turn, file, text) -> heard.add(AgentChangeSets.name(turn) + " " + file + " " + text));
        sets.beginTurn("Claude Code");
        sets.beforeAgentWrite(a, "one", true);
        sets.beforeAgentWrite(a, "two", true); // not the first write of a
        sets.beforeAgentWrite(b, "closed", false); // a closed file keeps its own Local History row
        sets.endTurn();
        sets.beforeMcpEdit("MCP agent", b, "b0");
        assertEquals(2, heard.size(), heard.toString());
        assertEquals("Turn 1 · Claude Code " + a + " one", heard.get(0)); // the path as this OS writes it
        assertEquals("Turn 2 · MCP agent " + b + " b0", heard.get(1));
    }

    @Test
    void aTerminalSessionsWritesAreOneTurnUntilItStops() {
        java.util.List<String> heard = new java.util.ArrayList<>();
        sets.setOnFirstWrite((turn, file, text) -> heard.add(file + " " + text));
        sets.beforeTerminalWrite("Claude Code (terminal)", "s1", a, "a0");
        sets.beforeTerminalWrite("Claude Code (terminal)", "s2", b, "b0"); // another session: its own turn
        sets.beforeTerminalWrite("Claude Code (terminal)", "s1", b, null); // created by s1
        AgentChangeSets.Turn s1 = sets.endTerminalTurn("s1");
        assertEquals(2, s1.fileCount());
        assertEquals("a0", s1.before().get(a));
        assertNull(s1.before().get(b));
        assertEquals(1, sets.endTerminalTurn("s2").fileCount());
        assertNull(sets.endTerminalTurn("s1"), "already ended");
        assertEquals(java.util.List.of(a + " a0", b + " b0"), heard, "a created file has no text to keep");
        sets.beforeTerminalWrite("Claude Code (terminal)", "s1", a, "a1");
        assertEquals("a1", sets.endTerminalTurn("s1").before().get(a), "after a stop, a new turn");
    }

    @Test
    void onlyTheNewestTurnsAreKept() {
        for (int i = 0; i < AgentChangeSets.KEPT + 5; i++) {
            sets.beginTurn("A");
            sets.beforeAgentWrite(a, "v" + i, false);
            sets.endTurn();
        }
        assertEquals(AgentChangeSets.KEPT, sets.turns().size());
        assertEquals("v" + (AgentChangeSets.KEPT + 4), sets.latest().before().get(a));
    }
    /**
     * MCP review 2026-11-29, finding 37: the turns could hold up to 16 MB of before-text per file per turn, times 20
     * turns. They now hold at most a budget of text, the reviewed texts included; past it the oldest turns go first,
     * and the turn being written is kept whole.
     */
    @Test
    void theTurnsHoldAtMostTheBudgetTheOldestGoingFirst() {
        AgentChangeSets small = new AgentChangeSets(now::get, 100);
        Path c = Path.of("/r/C.java");
        String forty = "x".repeat(40);
        small.beginTurn("A");
        small.beforeAgentWrite(a, forty, false);
        int first = small.endTurn().number();
        small.beginTurn("A");
        small.beforeAgentWrite(b, forty, false);
        int second = small.endTurn().number();
        assertEquals(List.of(second, first), numbers(small), "80 chars: both kept");

        small.beginTurn("A");
        small.beforeAgentWrite(c, forty, false); // 120 chars: the oldest goes
        int third = small.endTurn().number();
        assertEquals(List.of(third, second), numbers(small));

        small.markReviewed(java.util.Map.of(b, "y".repeat(30))); // what you reviewed counts too: 110 chars
        assertEquals(List.of(third), numbers(small));

        small.beginTurn("A");
        small.beforeAgentWrite(a, "z".repeat(150), false); // more than the budget on its own: kept whole
        AgentChangeSets.Turn big = small.endTurn();
        assertEquals(List.of(big.number()), numbers(small));
        assertEquals(150, big.before().get(a).length());
    }

    private static List<Integer> numbers(AgentChangeSets sets) {
        return sets.turns().stream().map(AgentChangeSets.Turn::number).toList();
    }

    /**
     * MCP review 2026-11-29, finding 11: reverting an older turn puts its files back as they were before it, so it
     * takes later turns' changes to them too, and the question did not say so.
     */
    @Test
    void revertingAnOlderTurnSaysWhichLaterTurnsGoWithIt() {
        sets.beginTurn("Claude Code");
        sets.beforeAgentWrite(a, "a0", false);
        AgentChangeSets.Turn first = sets.endTurn();
        sets.beginTurn("Claude Code");
        sets.beforeAgentWrite(b, "b0", false); // another file: not taken back
        AgentChangeSets.Turn second = sets.endTurn();
        sets.beginTurn("Claude Code");
        sets.beforeAgentWrite(a, "a1", false);
        AgentChangeSets.Turn third = sets.endTurn();

        assertEquals(List.of(third.number()), sets.laterTurnsTouching(first));
        assertEquals(List.of(), sets.laterTurnsTouching(second));
        assertEquals(List.of(), sets.laterTurnsTouching(third), "the latest: nothing after it");

        String asked = DiffCoordinator.revertQuestion(first, sets.laterTurnsTouching(first))
                .message();
        assertTrue(asked.contains("1 later turn (" + third.number() + ")"), asked);
        assertTrue(
                !DiffCoordinator.revertQuestion(third, List.of()).message().contains("later turn"),
                "said only when there are some");
    }

    @Test
    void keepingAChangeMovesWhatYouReviewedAndTellsTheListener() {
        Path a = Path.of("/p/A.java");
        int[] heard = {0};
        sets.setOnChanged(() -> heard[0]++);
        sets.beginTurn("Editora Agent");
        sets.beforeAgentWrite(a, "old\n", false);
        sets.endTurn();
        assertEquals(1, heard[0], "a write");
        assertEquals("old\n", sets.sinceReview().get(a));

        sets.keep(a, "half kept\n");
        assertEquals("half kept\n", sets.sinceReview().get(a), "the baseline moved");
        assertEquals(2, heard[0], "a keep");

        sets.keep(Path.of("/p/Other.java"), "x");
        assertEquals(2, heard[0], "no agent wrote it: nothing to keep, nothing heard");
        assertNull(sets.sinceReview().get(Path.of("/p/Other.java")));
    }
}
