package com.editora.process;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The bounded log a server or debug adapter keeps of what it said (U2). */
class LineRingTest {

    @Test
    void keepsTheLastLinesStampedWithWhereTheyCameFrom() {
        var ring = new LineRing(3);
        assertTrue(ring.isEmpty());
        ring.add("stderr", "one\ntwo\n"); // a trailing line break makes no empty line
        ring.add("info", "three");
        ring.add("error", "four");
        String text = ring.text();
        assertTrue(text.startsWith("… 1 earlier lines not kept\n"), text);
        assertTrue(text.contains("[stderr] two\n"), text);
        assertTrue(text.contains("[info] three\n"), text);
        assertTrue(text.endsWith("[error] four\n"), text);
        assertEquals(4, text.split("\n").length, "the note and the three kept");
    }

    @Test
    void aVeryLongLineIsCut() {
        var ring = new LineRing();
        ring.add("stderr", "x".repeat(LineRing.MAX_LINE_CHARS + 50));
        assertTrue(ring.text().strip().endsWith("x…"));
    }
}
