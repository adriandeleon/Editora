package com.editora.macro;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MacroCounterTest {

    private static String three(String written) {
        MacroCounter counter = new MacroCounter();
        assertTrue(counter.set(written), written);
        return counter.take() + "," + counter.take() + "," + counter.take();
    }

    @Test
    void startsAtOneAndCountsByOne() {
        MacroCounter counter = new MacroCounter();
        assertEquals("1", counter.written());
        assertEquals("1", counter.take());
        assertEquals("2", counter.take());
    }

    @Test
    void readsTheStartTheStepAndThePadding() {
        assertEquals("0,1,2", three("0"));
        assertEquals("008,009,010", three("008"));
        assertEquals("10,20,30", three(" 10  +10 "));
        assertEquals("1,0,-1", three("1 -1"));
        assertEquals("-001,000,001", three("-001"));
    }

    @Test
    void refusesWhatIsNotANumberAndKeepsCounting() {
        MacroCounter counter = new MacroCounter();
        counter.take();
        for (String bad : new String[] {"", "x", "1.5", "1 2", "1 +", "9999999999999999", null}) {
            assertFalse(counter.set(bad), String.valueOf(bad));
        }
        assertEquals("2", counter.take());
    }

    @Test
    void restartGoesBackToTheStartItWasSetTo() {
        MacroCounter counter = new MacroCounter();
        counter.set("05 +5");
        counter.take();
        assertEquals("10 +5", counter.written());
        counter.restart();
        assertEquals("05 +5", counter.written());
        assertEquals("05", counter.take());
    }
}
