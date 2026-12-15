package com.editora.agent;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Looks stuck rule (H7): the same call, the same failure, and calls that change and read nothing new. */
class LoopWatchTest {

    private static final String LS = LoopWatch.callKey("execute Run ls", "ls -la");

    @Test
    void theSameCallThreeTimesLooksStuck() {
        LoopWatch w = new LoopWatch();
        assertNull(w.ended(LS, true, false, List.of()));
        assertNull(w.ended(LoopWatch.callKey("execute Run ls", "ls"), true, false, List.of()), "other arguments");
        assertNull(w.ended(LS, true, false, List.of()));
        assertEquals(LoopWatch.Rule.SAME_CALL, w.ended(LS, true, false, List.of()), "the third time");
    }

    @Test
    void spacingAndCaseDoNotMakeACallAnother() {
        assertEquals(
                LoopWatch.callKey("read", "{\"path\": \"A.java\"}"),
                LoopWatch.callKey("read", " {\"PATH\":  \"a.java\"} "));
    }

    @Test
    void theSameFailingCallThreeTimesLooksStuck() {
        LoopWatch w = new LoopWatch();
        String test = LoopWatch.callKey("execute Run mvn test", "mvn test");
        assertNull(w.ended(test, false, false, List.of()));
        assertNull(w.ended(test, true, false, List.of()), "a success between does not count as a failure");
        assertNull(w.ended(test, false, false, List.of()));
        assertEquals(LoopWatch.Rule.SAME_FAILURE, w.ended(test, false, false, List.of()), "the third failure");
    }

    @Test
    void twentyCallsThatChangeAndReadNothingNewLookStuck() {
        LoopWatch w = new LoopWatch();
        for (int i = 1; i < LoopWatch.NO_PROGRESS; i++) {
            assertNull(w.ended("search " + i, true, false, List.of()), "call " + i);
        }
        assertEquals(LoopWatch.Rule.NO_PROGRESS, w.ended("search last", true, false, List.of()));
    }

    @Test
    void aChangedFileStartsTheTwentyCallCountAgain() {
        LoopWatch w = new LoopWatch();
        for (int i = 0; i < LoopWatch.NO_PROGRESS - 1; i++) {
            assertNull(w.ended("search " + i, true, false, List.of()));
        }
        assertNull(w.ended("edit A.java", true, true, List.of()), "a change is progress");
        assertEquals(0, w.sinceProgress());
        for (int i = 0; i < LoopWatch.NO_PROGRESS - 1; i++) {
            assertNull(w.ended("grep " + i, true, false, List.of()), "counted from the change: " + i);
        }
        assertEquals(LoopWatch.Rule.NO_PROGRESS, w.ended("grep last", true, false, List.of()));
    }

    @Test
    void aNewFileReadIsProgressAndTheSameFileAgainIsNot() {
        LoopWatch w = new LoopWatch();
        w.ended("read A", true, false, List.of("/p/A.java"));
        assertEquals(0, w.sinceProgress(), "a file not read before");
        w.ended("read A again", true, false, List.of("/p/A.java"));
        assertEquals(1, w.sinceProgress(), "the same file again is not");
        w.ended("read B", false, false, List.of("/p/B.java"));
        assertEquals(2, w.sinceProgress(), "a read that failed read nothing");
    }

    @Test
    void editingOneFileAgainAndAgainIsWorkNotALoop() {
        LoopWatch w = new LoopWatch();
        String edit = LoopWatch.callKey("edit Edit A.java", "/p/A.java");
        for (int i = 0; i < 10; i++) {
            assertNull(w.ended(edit, true, true, List.of()), "edit " + i);
        }
    }

    @Test
    void letItRunStartsAgainFromNothing() {
        LoopWatch w = new LoopWatch();
        w.ended(LS, true, false, List.of());
        w.ended(LS, true, false, List.of());
        assertEquals(LoopWatch.Rule.SAME_CALL, w.ended(LS, true, false, List.of()));
        w.reset();
        assertEquals(0, w.sinceProgress());
        assertNull(w.ended(LS, true, false, List.of()), "the earlier calls are forgotten");
        assertNull(w.ended(LS, true, false, List.of()));
        assertEquals(LoopWatch.Rule.SAME_CALL, w.ended(LS, true, false, List.of()), "three more trip it again");
    }

    @Test
    void onlyTheRecentCallsCountAsRepeats() {
        LoopWatch w = new LoopWatch();
        w.ended(LS, true, false, List.of());
        w.ended(LS, true, false, List.of());
        for (int i = 0; i < LoopWatch.RING; i++) {
            w.ended("edit " + i, true, true, List.of()); // work between pushes the old calls out of the ring
        }
        assertNull(w.ended(LS, true, false, List.of()), "the first two fell out of the ring");
    }

    @Test
    void aToolCallsArgumentsAreAFingerprintTheSameForTheSameArguments() throws Exception {
        com.fasterxml.jackson.databind.ObjectMapper m = new com.fasterxml.jackson.databind.ObjectMapper();
        String a = AcpJson.inputOf(m.readTree("{\"rawInput\":{\"command\":\"ls\",\"timeout\":5}}"));
        String b = AcpJson.inputOf(m.readTree("{\"rawInput\":{\"command\":\"ls\",\"timeout\":5}}"));
        String c = AcpJson.inputOf(m.readTree("{\"rawInput\":{\"command\":\"ls -la\",\"timeout\":5}}"));
        assertEquals(a, b);
        assertTrue(!a.equals(c), "other arguments, another fingerprint");
        assertNull(AcpJson.inputOf(m.readTree("{\"rawInput\":{}}")), "arguments still to come");
        assertNull(AcpJson.inputOf(m.readTree("{}")));
    }

    @Test
    void eachRuleHasANoteInBrackets() {
        for (LoopWatch.Rule rule : LoopWatch.Rule.values()) {
            String note = LoopWatch.note(rule);
            assertTrue(note.startsWith("[") && note.endsWith("]"), note);
        }
        assertTrue(LoopWatch.note(LoopWatch.Rule.SAME_CALL).contains("same call 3 times"));
    }
}
