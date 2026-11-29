package com.editora.dap;

import java.util.List;
import java.util.Map;

import org.eclipse.lsp4j.debug.Capabilities;
import org.eclipse.lsp4j.debug.ExceptionBreakpointsFilter;
import org.eclipse.lsp4j.debug.SetExceptionBreakpointsArguments;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A condition on one of the adapter's own exception filters goes as a {@code filterOptions} entry, where the adapter
 * takes one ({@code supportsExceptionFilterOptions}, the filter's {@code supportsCondition}); else the filter goes
 * as it did.
 */
class ExceptionFilterConditionsTest {

    private static ExceptionBreakpointsFilter filter(String id, boolean condition) {
        ExceptionBreakpointsFilter f = new ExceptionBreakpointsFilter();
        f.setFilter(id);
        f.setLabel(id);
        f.setSupportsCondition(condition);
        f.setConditionDescription(condition ? "Use error to name the exception" : null);
        return f;
    }

    private static Capabilities jsDebug(boolean filterOptions) {
        Capabilities caps = new Capabilities();
        caps.setExceptionBreakpointFilters(new ExceptionBreakpointsFilter[] {filter("all", true), filter("x", false)});
        caps.setSupportsExceptionFilterOptions(filterOptions);
        return caps;
    }

    private static SetExceptionBreakpointsArguments args(String... filters) {
        SetExceptionBreakpointsArguments a = new SetExceptionBreakpointsArguments();
        a.setFilters(filters);
        return a;
    }

    @Test
    void aConditionedFilterGoesAsFilterOptionsAndTheOthersAsFilters() {
        SetExceptionBreakpointsArguments out = DapClient.withFilterConditions(
                args("all", "x"), jsDebug(true), Map.of("all", " error.name == 'TypeError' ", "x", "ignored"));
        assertArrayEquals(new String[] {"x"}, out.getFilters(), "x takes no condition: a plain filter");
        assertEquals(1, out.getFilterOptions().length);
        assertEquals("all", out.getFilterOptions()[0].getFilterId());
        assertEquals("error.name == 'TypeError'", out.getFilterOptions()[0].getCondition());
    }

    @Test
    void anAdapterWithoutFilterOptionsOrAFilterNotOnGetsTheFiltersAsTheyWere() {
        SetExceptionBreakpointsArguments none =
                DapClient.withFilterConditions(args("all"), jsDebug(false), Map.of("all", "error.name == 'TypeError'"));
        assertArrayEquals(new String[] {"all"}, none.getFilters());
        assertNull(none.getFilterOptions());
        SetExceptionBreakpointsArguments off =
                DapClient.withFilterConditions(args("x"), jsDebug(true), Map.of("all", "cond"));
        assertArrayEquals(new String[] {"x"}, off.getFilters(), "a condition on a filter that is off sends nothing");
        assertNull(off.getFilterOptions());
        SetExceptionBreakpointsArguments blank =
                DapClient.withFilterConditions(args("all"), jsDebug(true), Map.of("all", "  "));
        assertNull(blank.getFilterOptions());
    }

    /**
     * With every filter that is on carrying a condition, {@code filters} is empty: the request still stops on
     * something and is sent at the start. It was not, so a session whose only filter had a condition never stopped.
     */
    @Test
    void aRequestWhoseFiltersAllHaveConditionsStillStops() {
        SetExceptionBreakpointsArguments out =
                DapClient.withFilterConditions(args("all"), jsDebug(true), Map.of("all", "true"));
        assertEquals(0, out.getFilters().length);
        assertTrue(DapClient.stopsOnAny(out));
    }

    @Test
    void theOptionsSayWhichFiltersTakeACondition() {
        List<DapModels.ExceptionFilterOption> options = DapClient.exceptionFilterOptions(jsDebug(true));
        assertTrue(options.get(0).supportsCondition());
        assertEquals("Use error to name the exception", options.get(0).conditionDescription());
        assertEquals("", options.get(1).conditionDescription());
    }
}
