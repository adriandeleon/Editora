package com.editora.dap;

import java.util.List;

import org.eclipse.lsp4j.debug.BreakpointLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Where on a line the adapter says a breakpoint can stop ({@code breakpointLocations}), as Editora reads it. */
class BreakpointLocationsTest {

    private static BreakpointLocation at(int line, Integer column) {
        BreakpointLocation l = new BreakpointLocation();
        l.setLine(line);
        l.setColumn(column);
        return l;
    }

    @Test
    void theColumnsOnTheLineAskedForComeZeroBasedSortedOnce() {
        BreakpointLocation[] answer = {at(4, 12), at(4, 3), at(5, 1), at(4, null), at(4, 12), null, at(4, 0)};
        assertEquals(List.of(2, 11), DapClient.columnsOn(3, answer), "line 4 is 0-based 3; GDB's have no column");
        assertEquals(List.of(), DapClient.columnsOn(3, null));
    }
}
