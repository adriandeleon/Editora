package com.editora.mcp;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.jspecify.annotations.Nullable;

/**
 * The debug tools' calls on a bridge, shared by the Editora Agent's tools and the MCP catalog's (ADE debugger,
 * {@code docs/ade-debugger.md} §2g), so both say the same. An IDE window's bridge is driven by its commands, as the
 * Debug window is; a bridge with no window (an ADE chat's folder) by {@link McpBridge#startDebugTest} and {@link
 * McpBridge#debugControl}. Asking the user first is the caller's part: the Editora Agent asks, an MCP client asks its
 * own way.
 */
public final class DebugCalls {

    private DebugCalls() {}

    /** How long a debug run may take to stop or end when the model names no timeout, in seconds. */
    public static final int DEFAULT_TIMEOUT_SECONDS = 180;

    /** How long a step or continue waits for the next stop, in seconds. */
    public static final int STEP_TIMEOUT_SECONDS = 60;

    /** Most frames and variable rows an answer lists. */
    public static final int MAX_FRAMES = 15;

    public static final int MAX_VARIABLES = 80;

    /** Most characters of one variable's value. */
    public static final int MAX_VALUE_CHARS = 300;

    /** Most breakpoints the {@code breakpoints} tool lists. */
    public static final int MAX_LISTED = 200;

    /** The states a debug session is live in. */
    public static final Set<String> LIVE = Set.of("STARTING", "RUNNING", "SUSPENDED");

    /** Why a call was not made: the message is the answer. */
    public static final class Refused extends Exception {
        private final String why;

        public Refused(String message) {
            super(message, null, false, false);
            this.why = message;
        }

        /** The answer: why the call was not made. */
        public String why() {
            return why;
        }
    }

    /** The side of the caller a call needs: whether the user stopped it, how a path and a test run read. */
    public interface Caller {
        /** Whether the user stopped the call. */
        boolean stopped();

        /** {@code path} as the caller's answers name it (relative to its folder, for the Editora Agent). */
        String relative(String path);

        /** A finished test run as the caller's answers describe it. */
        String testRun(McpBridge.TestSummary run);
    }

    /** One requested breakpoint: an absolute file and its 1-based line. */
    public record Breakpoint(Path file, int line) {}

    // --- debug_test ---------------------------------------------------------------------------------------------

    /**
     * Refuses a start while a session is live in the window: the window debugs one session at a time for its agent.
     * A bridge with no window answers that itself, for the sessions its own chat started only.
     */
    public static void checkCanStart(McpBridge b) throws Refused {
        if (!b.hasWindow()) {
            return;
        }
        String state = b.debugState().state();
        if (LIVE.contains(state)) {
            throw new Refused("A debug session is already running (" + state.toLowerCase(Locale.ROOT)
                    + "). Read it with debug_state, or end it with debug_stop first.");
        }
    }

    /** Sets {@code breakpoints} and waits until each has landed; returns the notes the answer starts with. */
    public static String setBreakpoints(McpBridge b, List<Breakpoint> breakpoints, Caller caller) throws Refused {
        StringBuilder notes = new StringBuilder();
        List<String> set = new ArrayList<>();
        for (Breakpoint bp : breakpoints) {
            String why = b.setBreakpoint(bp.file().toString(), bp.line());
            if (why != null) {
                notes.append("Breakpoint ")
                        .append(caller.relative(bp.file().toString()))
                        .append(':')
                        .append(bp.line())
                        .append(" not set: ")
                        .append(why)
                        .append('\n');
            } else {
                set.add(caller.relative(bp.file().toString()) + ":" + bp.line());
            }
        }
        for (Breakpoint bp : breakpoints) {
            waitForBreakpoint(b, bp, caller); // a blank or comment line is checked before it lands
        }
        if (!set.isEmpty()) {
            notes.append("Breakpoints: ").append(String.join(", ", set)).append('\n');
        }
        return notes.toString();
    }

    /** Starts the test at {@code line} of {@code file} under the debugger and waits for its first stop or its end. */
    public static String runTest(
            McpBridge b, Path file, int line, boolean wholeClass, int timeoutSeconds, Caller caller) throws Refused {
        long stopsBefore = b.debugStops();
        long startsBefore = b.debugStarts();
        long testsBefore = b.lastTestRunStart();
        if (b.hasWindow()) {
            String failed = b.openFile(file.toString(), line, 1);
            if (failed != null) {
                throw new Refused(failed);
            }
            String command = wholeClass ? "test.debugClassAtCaret" : "test.debugAtCaret";
            if (!b.executeCommand(command)) {
                throw new Refused("The editor did not start the debugger (" + command + ").");
            }
        } else {
            String refused = b.startDebugTest(file, line, wholeClass);
            if (refused != null) {
                throw new Refused(refused);
            }
        }
        return withNote(b, waitForStop(b, stopsBefore, startsBefore, Math.max(1, timeoutSeconds), testsBefore, caller));
    }

    /**
     * {@code result}, then what the last hot code replace of the agent's edits did when there is news of it (§2h,
     * decision 10), so the agent knows whether the running program has its edit.
     */
    static String withNote(McpBridge b, String result) {
        String note = b.takeCodeReplaceNote();
        return note == null || note.isBlank() ? result : result + "\n" + note;
    }

    // --- debug_step, debug_stop, evaluate -------------------------------------------------------------------------

    /** Moves the paused program on ({@code continue}, {@code over}, {@code into}, {@code out}) and waits. */
    public static String step(McpBridge b, String action, Caller caller) throws Refused {
        String command = switch (action) {
            case "continue" -> "debug.continue";
            case "over" -> "debug.stepOver";
            case "into" -> "debug.stepInto";
            case "out" -> "debug.stepOut";
            default -> throw new Refused("\"action\" is continue, over, into or out.");
        };
        if (!"SUSPENDED".equals(b.debugState().state())) {
            throw new Refused("The program is not paused. debug_state says where it is.");
        }
        long stopsBefore = b.debugStops();
        long startsBefore = b.debugStarts();
        if (b.hasWindow()) {
            if (!b.executeCommand(command)) {
                throw new Refused("The debugger did not take " + action + ".");
            }
        } else {
            String refused = b.debugControl(action);
            if (refused != null) {
                throw new Refused(refused);
            }
        }
        return withNote(
                b, waitForStop(b, stopsBefore, startsBefore - 1, STEP_TIMEOUT_SECONDS, b.lastTestRunStart(), caller));
    }

    /** Ends the debug session. */
    public static String stop(McpBridge b) {
        if (!LIVE.contains(b.debugState().state())) {
            return "No debug session is running.";
        }
        endSession(b);
        return "Stopped the debug session.";
    }

    /** Evaluates {@code expression} in the paused frame: "expression = value". */
    public static String evaluate(McpBridge b, String expression) throws Refused {
        try {
            return expression + " = " + clip(b.evaluate(expression), 4_000);
        } catch (IllegalStateException e) {
            throw new Refused(String.valueOf(e.getMessage()));
        }
    }

    /** The debugger's state, as {@link #describe} writes it. */
    public static String state(McpBridge b, Caller caller) {
        return withNote(b, describe(b.debugState(), caller));
    }

    // --- breakpoints ----------------------------------------------------------------------------------------------

    /** Lists the breakpoints of {@code file}, or every file's with null. */
    public static String listBreakpoints(McpBridge b, @Nullable Path file, Caller caller) {
        List<McpBridge.BreakpointInfo> all = b.breakpoints(file);
        if (all.isEmpty()) {
            return file == null ? "No breakpoints." : "No breakpoints in " + caller.relative(file.toString()) + ".";
        }
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (McpBridge.BreakpointInfo bp : all) {
            if (n++ >= MAX_LISTED) {
                sb.append("…(").append(all.size() - MAX_LISTED).append(" more)\n");
                break;
            }
            sb.append(caller.relative(bp.path())).append(':').append(bp.line());
            if (!bp.enabled()) {
                sb.append(" (disabled)");
            }
            if (!bp.condition().isBlank()) {
                sb.append(" when ").append(bp.condition());
            }
            sb.append('\n');
        }
        return sb.toString().strip();
    }

    /** Sets a line breakpoint, which the user's editors show too. */
    public static String setBreakpoint(McpBridge b, Breakpoint bp, Caller caller) throws Refused {
        String why = b.setBreakpoint(bp.file().toString(), bp.line());
        if (why != null) {
            throw new Refused(why);
        }
        return "Breakpoint set at " + caller.relative(bp.file().toString()) + ":" + bp.line() + ".";
    }

    /** Removes a line breakpoint. */
    public static String removeBreakpoint(McpBridge b, Breakpoint bp, Caller caller) {
        String at = caller.relative(bp.file().toString()) + ":" + bp.line();
        if (!b.hasBreakpoint(bp.file().toString(), bp.line())) {
            return "No breakpoint at " + at + ".";
        }
        b.removeBreakpoint(bp.file().toString(), bp.line());
        return "Breakpoint removed at " + at + ".";
    }

    // --- waiting ------------------------------------------------------------------------------------------------

    /**
     * Waits until the session shows a new stop (its stamp moves past {@code stopsBefore}), or ends. The session counts
     * as started once its start stamp differs from {@code startsBefore} (a step passes one it cannot equal, the
     * session being under way already), so a run that starts and ends between two looks is still told.
     */
    public static String waitForStop(
            McpBridge b, long stopsBefore, long startsBefore, int timeoutSeconds, long testsBefore, Caller caller)
            throws Refused {
        long deadline = System.currentTimeMillis() + timeoutSeconds * 1000L;
        while (true) {
            if (caller.stopped()) {
                endSession(b);
                throw new Refused("Stopped by the user; the debug session was ended.");
            }
            McpBridge.DebugState s = b.debugState();
            boolean started = b.debugStarts() != startsBefore;
            if (started && "SUSPENDED".equals(s.state()) && b.debugStops() != stopsBefore) {
                return describe(waitForVariables(b, s), caller);
            }
            if (started && !LIVE.contains(s.state())) {
                StringBuilder sb = new StringBuilder("The program ran to the end without stopping.");
                if (b.lastTestRunStart() != testsBefore) {
                    sb.append('\n').append(caller.testRun(b.testResults(false)));
                }
                return sb.toString();
            }
            if (System.currentTimeMillis() > deadline) {
                if (!started) {
                    throw new Refused("No debug session started within " + timeoutSeconds + " s. There may be"
                            + " no test at that line, or no debugger for this language; the status bar may say"
                            + " which.");
                }
                return "Still running after " + timeoutSeconds + " s without stopping; the session goes on."
                        + " debug_state reads it later, debug_stop ends it.";
            }
            pause(200);
        }
    }

    /** Ends the session: the window's Stop command, or the folder's debugger. */
    private static void endSession(McpBridge b) {
        if (b.hasWindow()) {
            b.executeCommand("debug.stop");
        } else {
            b.debugControl("stop");
        }
    }

    /** {@code s}, or once its variables have arrived (they load after the stack), within a second. */
    private static McpBridge.DebugState waitForVariables(McpBridge b, McpBridge.DebugState s) throws Refused {
        McpBridge.DebugState now = s;
        for (int i = 0; i < 10 && now.variables().isEmpty() && "SUSPENDED".equals(now.state()); i++) {
            pause(100);
            now = b.debugState();
        }
        return now;
    }

    private static void waitForBreakpoint(McpBridge b, Breakpoint bp, Caller caller) throws Refused {
        for (int i = 0; i < 20 && !b.hasBreakpoint(bp.file().toString(), bp.line()); i++) {
            if (caller.stopped()) {
                throw new Refused("Stopped by the user.");
            }
            pause(50);
        }
    }

    // --- pure parts -----------------------------------------------------------------------------------------------

    /** The debugger's state as the model reads it: where it stopped, the stack, the frame's variables. Pure. */
    public static String describe(McpBridge.DebugState s, Caller caller) {
        String state = s.state();
        if (!LIVE.contains(state)) {
            return "No debug session is running.";
        }
        if (!"SUSPENDED".equals(state)) {
            return "The program is " + state.toLowerCase(Locale.ROOT) + ", not paused.";
        }
        StringBuilder sb = new StringBuilder();
        McpBridge.Frame top = null;
        for (McpBridge.Frame f : s.frames()) {
            if (f.id() == s.selectedFrame()) {
                top = f;
            }
        }
        if (top == null && !s.frames().isEmpty()) {
            top = s.frames().get(0);
        }
        sb.append("Paused");
        if (top != null) {
            sb.append(" in ").append(top.name()).append(" at ").append(where(top, caller));
        }
        sb.append(".\n\nCall stack:\n");
        int n = 0;
        for (McpBridge.Frame f : s.frames()) {
            if (n++ >= MAX_FRAMES) {
                sb.append("  …(").append(s.frames().size() - MAX_FRAMES).append(" more frames)\n");
                break;
            }
            sb.append(f == top ? "> " : "  ").append(f.name());
            String at = where(f, caller);
            if (!at.isEmpty()) {
                sb.append(" (").append(at).append(')');
            }
            sb.append('\n');
        }
        sb.append("\nVariables:\n");
        if (s.variables().isEmpty()) {
            sb.append("  (none shown)\n");
        }
        int v = 0;
        for (McpBridge.Variable var : s.variables()) {
            if (v++ >= MAX_VARIABLES) {
                sb.append("  …(more; evaluate an expression for one)\n");
                break;
            }
            sb.append("  ".repeat(var.depth() + 1)).append(var.name());
            if (!var.type().isBlank()) {
                sb.append(": ").append(var.type());
            }
            sb.append(" = ")
                    .append(clip(var.value().replace('\n', ' '), MAX_VALUE_CHARS))
                    .append('\n');
        }
        return sb.toString().strip();
    }

    private static String where(McpBridge.Frame f, Caller caller) {
        if (f.path().isBlank()) {
            return "";
        }
        String path = caller.relative(f.path());
        return f.line() > 0 ? path + ":" + f.line() : path;
    }

    /** {@code s}, cut to {@code max} characters with an ellipsis. Pure. */
    public static String clip(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }

    private static void pause(long millis) throws Refused {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Refused("Stopped by the user.");
        }
    }
}
