package com.editora.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Add Actuator's edit replaces only the span that changed: one undo step, the rest of the file untouched. */
class SpringBootOpsHostTest {

    @Test
    void theChangedSpanIsWhatLiesBetweenTheCommonStartAndEnd() {
        assertEquals(
                new SpringBootOpsHost.Span(4, 4, "b\n"),
                SpringBootOpsHost.changedSpan("a\nc\nd\n", "a\nc\nb\nd\n"),
                "an inserted line");
        assertEquals(new SpringBootOpsHost.Span(1, 2, ""), SpringBootOpsHost.changedSpan("abc", "ac"), "a removal");
        assertEquals(new SpringBootOpsHost.Span(0, 3, "xyz"), SpringBootOpsHost.changedSpan("abc", "xyz"), "all of it");
        assertEquals(new SpringBootOpsHost.Span(3, 3, ""), SpringBootOpsHost.changedSpan("abc", "abc"), "no change");
        assertEquals(new SpringBootOpsHost.Span(2, 2, "a"), SpringBootOpsHost.changedSpan("aa", "aaa"), "a repeat");
    }
}
