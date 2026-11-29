package com.editora.dap;

import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** What the window says of the adapter's progress events, and the areas of an {@code invalidated} event. */
class AdapterProgressTest {

    @Test
    void theLatestOperationUnderWayIsSaidAndNothingOnceAllEnded() {
        AdapterProgress p = new AdapterProgress();
        assertEquals("Building", p.update("a", "Building", null, null, false));
        assertEquals("Loading symbols — libc (10%)", p.update("b", "Loading symbols", "libc", 10, false));
        assertEquals(
                "Loading symbols — libm (60%)", p.update("b", null, "libm", 60, false), "an update keeps the title");
        assertEquals("Building", p.update("b", null, null, null, true), "the other is still under way");
        assertEquals("Building", p.update("zzz", null, "x", 5, false), "an update of one never started is ignored");
        assertNull(p.update("a", null, null, null, true));
    }

    @Test
    void anInvalidatedEventWithoutAreasIsAllOfThem() {
        assertEquals(Set.of("all"), DapClient.invalidatedAreas(null));
        assertEquals(Set.of("all"), DapClient.invalidatedAreas(new String[0]));
        assertEquals(Set.of("variables", "stacks"), DapClient.invalidatedAreas(new String[] {"variables", "stacks"}));
    }
}
