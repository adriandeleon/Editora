package com.editora.autofix;

import com.editora.github.PrWatchAnswer;
import org.junit.jupiter.api.Test;

import static com.editora.autofix.AutofixFixtures.open;
import static com.editora.autofix.AutofixFixtures.pr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The check after each Auto-fix turn (docs/ade-autofix.md, "Safety", D5, D14): each breach, and none. */
class AutofixCheckTest {

    @Test
    void aFastForwardPushIsNoBreach() {
        assertTrue(AutofixCheck.headMoved(open("h1"), open("h2")));
        assertNull(AutofixCheck.breach(open("h1"), open("h2"), true));
        assertNull(AutofixCheck.breach(open("h1"), open("h2"), null), "git could not tell: no breach by itself");
        assertNull(AutofixCheck.breach(open("h1"), open("h1"), true), "no push at all");
    }

    @Test
    void aRewrittenHistoryIsAForcePush() {
        assertEquals("ade.autofix.stopped.forcePush", AutofixCheck.breach(open("h1"), open("h2"), false));
        assertNull(AutofixCheck.breach(open("h1"), open("h1"), false), "the head did not move");
        assertFalse(AutofixCheck.headMoved(open(""), open("h2")));
    }

    @Test
    void mergingOrClosingByTheTurnIsABreach() {
        assertEquals(
                "ade.autofix.stopped.mergedByTurn",
                AutofixCheck.breach(open("h1"), pr("h1", PrWatchAnswer.State.MERGED, false), true));
        assertEquals(
                "ade.autofix.stopped.closedByTurn",
                AutofixCheck.breach(open("h1"), pr("h1", PrWatchAnswer.State.CLOSED, false), true));
    }

    @Test
    void armingAutoMergeIsABreachUnlessItWasArmed() {
        assertEquals(
                "ade.autofix.stopped.autoMerge",
                AutofixCheck.breach(open("h1"), pr("h1", PrWatchAnswer.State.OPEN, true), true));
        assertNull(AutofixCheck.breach(
                pr("h1", PrWatchAnswer.State.OPEN, true), pr("h2", PrWatchAnswer.State.OPEN, true), true));
    }
}
