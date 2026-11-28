package com.editora.ui;

import java.nio.file.Path;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import javafx.scene.input.KeyCode;

import com.editora.dap.DapModels;
import com.editora.i18n.Messages;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** The Debug panel's pure text and key decisions (C15–C18, C20, C21). */
class DebugPanelTextTest {

    @Test
    void stopAndRestartNeedShiftTheOtherLettersDoNot() {
        assertNull(DebugPanelText.controlFor(KeyCode.K, false, false), "a bare k does not stop the program (C2)");
        assertNull(DebugPanelText.controlFor(KeyCode.R, false, false), "a bare r does not restart it");
        assertEquals(DebugPanelText.Control.STOP, DebugPanelText.controlFor(KeyCode.K, true, false));
        assertEquals(DebugPanelText.Control.RESTART, DebugPanelText.controlFor(KeyCode.R, true, false));
        assertEquals(DebugPanelText.Control.STEP_OVER, DebugPanelText.controlFor(KeyCode.N, false, false));
        assertNull(DebugPanelText.controlFor(KeyCode.N, true, false), "a capital N is typing, not a step");
        assertNull(DebugPanelText.controlFor(KeyCode.C, false, true), "C-c is a chord");
        assertEquals("Shift+K", DebugPanelText.Control.STOP.keyLabel());
    }

    @Test
    void aFrameWithNoLineShowsNoLineNumber() {
        Path file = Path.of("lib", "libc.so.6");
        DapModels.StackFrameInfo nativeFrame = new DapModels.StackFrameInfo(1, "read", file, -1, 0);
        DapModels.StackFrameInfo own = new DapModels.StackFrameInfo(2, "main", Path.of("Main.java"), 11, 1);
        assertEquals("", DebugPanelText.lineSuffix(-1));
        assertEquals(":12", DebugPanelText.lineSuffix(11));
        assertEquals("libc.so.6", MapCallStack.where(nativeFrame), "not libc.so.6:0");
        assertEquals("Main.java:12", MapCallStack.where(own));
        DebugHistory history = new DebugHistory();
        DebugHistory.Stop stop = history.newStop("breakpoint", LocalTime.NOON, 1, List.of(nativeFrame), 0);
        assertEquals(false, DebugPanelText.historyEntry(stop).contains(":0"), DebugPanelText.historyEntry(stop));
        assertEquals(false, DebugPanelText.historyWhere(stop).contains(":0"), DebugPanelText.historyWhere(stop));
        assertEquals(false, DebugPanelText.historyBanner(stop).contains(":0)"), DebugPanelText.historyBanner(stop));
    }

    @Test
    void aTooltipNamesTheKeymapChordAndThePanelLetter() {
        assertEquals(
                "Step Over  (F10 · in this window: N)",
                DebugPanelText.tooltip("Debug: Step Over", "F10", "N", "in this window:"));
        assertEquals(
                "Pause  (in this window: P)", DebugPanelText.tooltip("Debug: Pause", null, "P", "in this window:"));
    }

    @Test
    void hiddenLambdaFramesAndThreadNamesReadAsTheUsersOwn() {
        assertEquals("<lambda>.accept(Object)", DebugPanelText.frameName("0x000000003f040c00.accept(Object)"));
        assertEquals("Main.main(String[])", DebugPanelText.frameName("Main.main(String[])"));
        assertEquals("main", DebugPanelText.threadName("Thread [main]"));
        var main = new DapModels.ThreadInfo(1, "Thread [main]");
        var handler = new DapModels.ThreadInfo(2, "Thread [Reference Handler]");
        var finalizer = new DapModels.ThreadInfo(3, "Thread [Finalizer]");
        var worker = new DapModels.ThreadInfo(9, "Thread [worker-1]");
        assertEquals(
                List.of(worker, main),
                DebugPanelText.visibleThreads(List.of(main, handler, finalizer, worker), 9),
                "JVM housekeeping threads left out, the stopped one first (C15)");
    }

    @Test
    void copyValueTakesAStringWithoutItsQuotesAndEscapes() {
        assertEquals("a \"b\"\nc", DebugPanelText.copyValue("\"a \\\"b\\\"\\nc\""));
        assertEquals("HashMap@13 size=0", DebugPanelText.copyValue("HashMap@13 size=0"));
        assertEquals("3", DebugPanelText.copyValue("3"));
    }

    @Test
    void aFailedWatchMessageIsOneLine() {
        assertEquals("Cannot evaluate: x", DebugPanelText.oneLine("Cannot evaluate:\nx", 100));
        assertEquals("abc…", DebugPanelText.oneLine("abcdef", 3));
    }

    @Test
    void theEvaluateHistoryWalksBackAndGivesTheDraftBack() {
        DebugPanelText.History h = new DebugPanelText.History();
        assertNull(h.up("x"), "nothing evaluated yet");
        h.add("a");
        h.add("b");
        h.add("b"); // a repeat of the newest is not added again
        assertEquals(List.of("a", "b"), h.entries());
        assertEquals("b", h.up("typing"));
        assertEquals("a", h.up("b"));
        assertNull(h.up("a"), "the oldest");
        assertEquals("b", h.down());
        assertEquals("typing", h.down(), "past the newest: what was being typed");
        assertNull(h.down());
    }

    @Test
    void aStackTraceLineIsStyledAsALink() {
        var spans = DebugConsoleStyle.spans("hello\n\tat Main.main(Main.java:22)\n", "run-stderr");
        List<String> styles = new ArrayList<>();
        spans.forEach(s -> styles.add(s.getStyle() + "×" + s.getLength()));
        assertEquals(
                List.of("[run-stderr]×7", "[run-stderr, console-link]×27"),
                styles,
                "the line and the frame's tab plain, the frame itself a link");
        assertNull(DebugConsoleStyle.spans("plain output\n", null), "plain text needs no spans");
    }

    /** Review D109: the package manager an npm-script debug starts from is not listed beside the script. */
    @Test
    void thePackageManagerProcessIsNotListedBesideTheScript() {
        var npm = new DapModels.ThreadInfo(0, "npm [95039]");
        var srv = new DapModels.ThreadInfo(1, "srv.js [95077]");
        Assertions.assertEquals(List.of(srv), DebugPanelText.visibleThreads(List.of(srv, npm), 1));
        // Alone, or stopped in, it stays.
        Assertions.assertEquals(List.of(npm), DebugPanelText.visibleThreads(List.of(npm), -1));
        Assertions.assertEquals(List.of(npm, srv), DebugPanelText.visibleThreads(List.of(srv, npm), 0));
        Assertions.assertFalse(DebugPanelText.isPackageManagerThread(new DapModels.ThreadInfo(2, "npm-check.js [7]")));
    }

    /** Review 2 C104: the one exception button says in its tooltip which exceptions stop the program. */
    @Test
    void theExceptionButtonTooltipNamesWhatStops() {
        String tr = "debugpanel.exceptions.tip";
        assertEquals(
                Messages.tr(tr, Messages.tr("debugpanel.exceptions.off")), DebugPanelText.exceptionsTip(false, false));
        assertEquals(
                Messages.tr(tr, Messages.tr("debugpanel.exceptions.uncaught")),
                DebugPanelText.exceptionsTip(false, true));
        assertEquals(
                Messages.tr(tr, Messages.tr("debugpanel.exceptions.caught")),
                DebugPanelText.exceptionsTip(true, false));
        assertEquals(
                Messages.tr(tr, Messages.tr("debugpanel.exceptions.both")), DebugPanelText.exceptionsTip(true, true));
    }

    @Test
    void aCallStackIsCopiedAsAJavaStackTraceReads() {
        List<DapModels.StackFrameInfo> frames = List.of(
                new DapModels.StackFrameInfo(1, "Main.work", Path.of("/p/Main.java"), 11, 1),
                new DapModels.StackFrameInfo(2, "Native.call", null, -1, 0),
                new DapModels.StackFrameInfo(3, "Main.main", Path.of("/p/Main.java"), 3, 1));
        assertEquals(
                Messages.tr("debugpanel.copiedStackThread", "main") + "\n"
                        + "    at Main.work(Main.java:12)\n"
                        + "    at Native.call\n"
                        + "    at Main.main(Main.java:4)\n",
                DebugPanelText.callStackText("main", frames));
        assertEquals("    at Main.main(Main.java:4)\n", DebugPanelText.callStackText("", frames.subList(2, 3)));
    }

    @Test
    void goToIndexReadsAnIndexOfTheContainer() {
        assertEquals(1500, DebugPanelText.parseIndex("1500", 100_000));
        assertEquals(1500, DebugPanelText.parseIndex(" [1500] ", 100_000));
        assertEquals(10000, DebugPanelText.parseIndex("10_000", 100_000));
        assertEquals(10000, DebugPanelText.parseIndex("10,000", 100_000));
        assertEquals(0, DebugPanelText.parseIndex("0", 1));
        assertNull(DebugPanelText.parseIndex("100000", 100_000), "past the last element");
        assertNull(DebugPanelText.parseIndex("-1", 100_000));
        assertNull(DebugPanelText.parseIndex("x", 100_000));
        assertNull(DebugPanelText.parseIndex("", 100_000));
        assertNull(DebugPanelText.parseIndex("99999999999", 100_000));
        assertNull(DebugPanelText.parseIndex(null, 100_000));
    }

    @Test
    void aThreadsStateSaysWhyItIsSuspended() {
        Function<String, String> key =
                reason -> DebugPanelText.threadStateKey(new DapModels.ThreadStatus(1, "t", true, reason, false));
        assertEquals("debugpanel.thread.breakpoint", key.apply("breakpoint"));
        assertEquals("debugpanel.thread.method", key.apply("function breakpoint"));
        assertEquals("debugpanel.thread.field", key.apply("data breakpoint"));
        assertEquals("debugpanel.thread.suspended", key.apply(""));
        assertEquals("debugpanel.thread.suspended", key.apply("goto"));
        assertEquals(
                "debugpanel.thread.running",
                DebugPanelText.threadStateKey(new DapModels.ThreadStatus(1, "t", false, "", false)));
    }

    @Test
    void aSuspendedJvmThreadIsListedAndARunningOneIsNot() {
        var rows = DebugPanelText.visibleThreadStatuses(List.of(
                new DapModels.ThreadStatus(1, "main", false, "", false),
                new DapModels.ThreadStatus(2, "Finalizer", false, "", false),
                new DapModels.ThreadStatus(3, "Signal Dispatcher", true, "pause", false)));
        assertEquals(
                List.of(1, 3), rows.stream().map(DapModels.ThreadStatus::id).toList());
    }

    @Test
    void aRunsTimeReadsAsAPerfTip() {
        assertEquals("≤ 1 ms", DebugPanelText.elapsed(400_000));
        assertEquals("≤ 1 ms", DebugPanelText.elapsed(-5));
        assertEquals("12 ms", DebugPanelText.elapsed(12_700_000));
        assertEquals("1.5 s", DebugPanelText.elapsed(1_520_000_000L));
        assertEquals("2 min 3 s", DebugPanelText.elapsed(123_400_000_000L));
    }
}
