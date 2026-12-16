package com.editora.dap;

import java.nio.file.Path;
import java.util.List;

import com.editora.config.StopFilters;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The pure decisions {@link SessionEvents} makes about a stop and an output line, at the edges {@code
 * LaunchJsonFixesTest}, {@code DapManagerTest} and {@code StructuredOutputTest} leave: a stack with no frames, a stop
 * with no reason, a breakpoint set in no file or with a stop filter, and a group label that is not said again.
 */
class SessionEventsHelpersTest {

    private static final Path FILE = Path.of("/src/app.js").toAbsolutePath();
    private static final List<DapModels.StackFrameInfo> LOADER =
            List.of(new DapModels.StackFrameInfo(1, "_start", null, 0, 0));

    @Test
    void aDebugServersHoldNeedsAKnownStackAndAReasonThatHolds() {
        assertFalse(SessionEvents.remoteEntryHold("attach", List.of(), 3), "no frames: the stack is not known");
        assertFalse(SessionEvents.remoteEntryHold(null, LOADER, 3), "no reason: not a hold");
        assertTrue(SessionEvents.remoteEntryHold("entry", LOADER, 1), "a stop on entry, with a hold left");
        assertTrue(SessionEvents.remoteEntryHold("signal", LOADER, 2));
    }

    @Test
    void aBreakpointInNoFileOrWithAStopFilterIsNoPlainOne() {
        Path script = Path.of("work", "run.sh").toAbsolutePath();
        DapModels.LineBreakpoint plain = new DapModels.LineBreakpoint(0, null, null);
        assertFalse(
                SessionEvents.plainBreakpointAt(
                        List.of(new DapModels.FileBreakpoints(null, List.of(plain))), script, 0),
                "set in no file");
        DapModels.LineBreakpoint filtered =
                new DapModels.LineBreakpoint(0, null, null, null, 0, false, new StopFilters("main", "", ""));
        assertFalse(
                SessionEvents.plainBreakpointAt(
                        List.of(new DapModels.FileBreakpoints(script, List.of(filtered))), script, 0),
                "a breakpoint for one thread only");
        assertTrue(
                SessionEvents.plainBreakpointAt(
                        List.of(
                                new DapModels.FileBreakpoints(script.resolveSibling("other.sh"), List.of(plain)),
                                new DapModels.FileBreakpoints(script, List.of(filtered, plain))),
                        script,
                        0),
                "the plain one among the others counts");
    }

    @Test
    void aGroupLabelIsSaidAgainOnlyAsPlainTextFromTheSameLine() {
        DapModels.OutputDetail opened = new DapModels.OutputDetail(0, DapModels.OutputGroup.START, FILE, 4, null);
        DapModels.OutputDetail again = new DapModels.OutputDetail(0, null, FILE, 4, null);
        assertTrue(SessionEvents.repeatsGroupLabel(opened, "Group A\n", again, "Group A\n"));

        assertFalse(
                SessionEvents.repeatsGroupLabel(opened, null, again, "Group A\n"), "no group was opened with a label");
        assertFalse(
                SessionEvents.repeatsGroupLabel(
                        opened,
                        "Group A\n",
                        new DapModels.OutputDetail(0, DapModels.OutputGroup.START, FILE, 4, null),
                        "Group A\n"),
                "a group opened again is a new group");
        assertFalse(
                SessionEvents.repeatsGroupLabel(
                        opened, "Group A\n", new DapModels.OutputDetail(7, null, FILE, 4, null), "Group A\n"),
                "a value with children is a value");
        assertFalse(
                SessionEvents.repeatsGroupLabel(
                        new DapModels.OutputDetail(0, DapModels.OutputGroup.START, null, 0, null),
                        "Group A\n",
                        again,
                        "Group A\n"),
                "a group opened from nowhere cannot be matched by its line");
        assertFalse(
                SessionEvents.repeatsGroupLabel(
                        opened,
                        "Group A\n",
                        new DapModels.OutputDetail(0, null, FILE.resolveSibling("other.js"), 4, null),
                        "Group A\n"),
                "the same line of another file");
    }
}
