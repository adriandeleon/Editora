package com.editora.harness;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.editora.mcp.McpBridge;

/**
 * The Editora Agent's debugger: run a test under the debugger with breakpoints and read the frame it stopped in, then
 * look further (evaluate an expression), step, continue, or stop. Everything goes through the window's own debugger,
 * so the session is the one the Debug window shows and the user can take it over. Starting a session asks the user
 * (Plan mode leaves these tools out); evaluating asks too, as it can run code. Milestone 6 of {@code
 * docs/agent-harness-plan.md}.
 */
final class DebugTools {

    private DebugTools() {}

    static List<Tool> all() {
        return List.of(debugTest(), debugState(), evaluate(), debugStep(), debugStop());
    }

    /** How long a debug run may take to stop or end when the model names no timeout, in seconds. */
    static final int DEFAULT_TIMEOUT_SECONDS = 180;

    /** How long a step or continue waits for the next stop, in seconds. */
    static final int STEP_TIMEOUT_SECONDS = 60;

    /** Most frames and variable rows an answer lists. */
    static final int MAX_FRAMES = 15;

    static final int MAX_VARIABLES = 80;

    /** Most characters of one variable's value. */
    static final int MAX_VALUE_CHARS = 300;

    /** The states a debug session is live in. */
    private static final Set<String> LIVE = Set.of("STARTING", "RUNNING", "SUSPENDED");

    static Tool debugTest() {
        return ReadTools.tool(
                "debug_test",
                "execute",
                "Run one test (or its whole class) under the debugger with breakpoints, and get where it stopped:"
                        + " the call stack and the paused frame's variables. Use it to see why a test fails: put"
                        + " breakpoints where the wrong value is made, not only at the assertion. Then evaluate,"
                        + " debug_step, debug_stop. The run shows in the Debug window. The user is asked first;"
                        + " your unsaved edits are saved first.",
                List.of(
                        Tool.Param.string("path", true, "The test file, relative to the project folder."),
                        Tool.Param.integer(
                                "line", true, "A 1-based line inside the test method (or the class) to run."),
                        Tool.Param.string(
                                "breakpoints",
                                false,
                                "Where to stop: path:line pairs separated by commas (src/Foo.java:42,"
                                        + " src/FooTest.java:17). Without any, it stops only on an exception the"
                                        + " debugger is set to stop on."),
                        Tool.Param.bool("whole_class", "Debug every test in the class at that line."),
                        Tool.Param.integer(
                                "timeout",
                                false,
                                "Seconds to wait for a stop or the end (default " + DEFAULT_TIMEOUT_SECONDS + ").")),
                a -> "Debug test: " + a.path("path").asText() + ":"
                        + a.path("line").asText(),
                (a, ctx) -> {
                    McpBridge b = bridge(ctx);
                    Path file = ReadTools.path(ctx, a, "path");
                    int line = a.path("line").asInt(0);
                    if (line < 1) {
                        throw new Tool.Failure("Give the line of the test method or class (outline gives it).");
                    }
                    List<Breakpoint> breakpoints =
                            breakpoints(ctx, a.path("breakpoints").asText(""));
                    String state = b.debugState().state();
                    if (LIVE.contains(state)) {
                        throw new Tool.Failure("A debug session is already running (" + state.toLowerCase(Locale.ROOT)
                                + "). Read it with debug_state, or end it with debug_stop first.");
                    }
                    boolean whole = a.path("whole_class").asBoolean(false);
                    String what = (whole ? "the tests in the class at " : "the test at ") + ReadTools.rel(ctx, file)
                            + ":" + line;
                    ctx.allowAction("Debug " + what, "debug", "execute");
                    String saved = ctx.saveEdits();
                    StringBuilder notes = new StringBuilder(saved.isEmpty() ? "" : saved + "\n");
                    List<String> set = new ArrayList<>();
                    for (Breakpoint bp : breakpoints) {
                        String why = b.setBreakpoint(bp.file().toString(), bp.line());
                        if (why != null) {
                            notes.append("Breakpoint ")
                                    .append(ReadTools.rel(ctx, bp.file()))
                                    .append(':')
                                    .append(bp.line())
                                    .append(" not set: ")
                                    .append(why)
                                    .append('\n');
                        } else {
                            set.add(ReadTools.rel(ctx, bp.file()) + ":" + bp.line());
                        }
                    }
                    for (Breakpoint bp : breakpoints) {
                        waitForBreakpoint(b, bp, ctx); // a blank or comment line is checked before it lands
                    }
                    if (!set.isEmpty()) {
                        notes.append("Breakpoints: ")
                                .append(String.join(", ", set))
                                .append('\n');
                    }
                    long stopsBefore = b.debugStops();
                    long startsBefore = b.debugStarts();
                    long testsBefore = b.lastTestRunStart();
                    String failed = b.openFile(file.toString(), line, 1);
                    if (failed != null) {
                        throw new Tool.Failure(failed);
                    }
                    String command = whole ? "test.debugClassAtCaret" : "test.debugAtCaret";
                    if (!b.executeCommand(command)) {
                        throw new Tool.Failure("The editor did not start the debugger (" + command + ").");
                    }
                    int timeout = Math.max(1, a.path("timeout").asInt(DEFAULT_TIMEOUT_SECONDS));
                    return notes + waitForStop(b, stopsBefore, startsBefore, timeout, testsBefore, ctx);
                });
    }

    static Tool debugState() {
        return ReadTools.tool(
                "debug_state",
                "read",
                "Where the debugged program is: its state, call stack and the paused frame's variables.",
                List.of(),
                a -> "Debug state",
                (a, ctx) -> describe(bridge(ctx).debugState(), ctx.root()));
    }

    static Tool evaluate() {
        return ReadTools.tool(
                "evaluate",
                "execute",
                "Evaluate an expression in the paused frame (a variable's field, a method call, a comparison), as"
                        + " the Debug window's evaluate field does. It can run code in the program, so the user is"
                        + " asked first.",
                List.of(Tool.Param.string("expression", true, "The expression, in the program's language.")),
                a -> "Evaluate " + RunTools.shorten(a.path("expression").asText(""), 80),
                (a, ctx) -> {
                    String expression = a.path("expression").asText("").strip();
                    if (expression.isEmpty()) {
                        throw new Tool.Failure("\"expression\" is empty.");
                    }
                    McpBridge b = bridge(ctx);
                    // Keyed by the whole expression: allowing one expression for the chat must not allow the
                    // next one, which can run any code in the program.
                    ctx.allowAction(
                            "Evaluate in the debugger: " + RunTools.shorten(expression, 200),
                            evaluateKey(expression),
                            "execute");
                    try {
                        return expression + " = " + clip(b.evaluate(expression), 4_000);
                    } catch (IllegalStateException e) {
                        throw new Tool.Failure(String.valueOf(e.getMessage()));
                    }
                });
    }

    /** The key "Allow for this chat" remembers for evaluating {@code expression}: its whole text. Pure. */
    static String evaluateKey(String expression) {
        return "evaluate=" + expression.strip();
    }

    static Tool debugStep() {
        return ReadTools.tool(
                "debug_step",
                "execute",
                "Move the paused program on and get where it stops next: continue (to the next breakpoint or the"
                        + " end), over (the next line), into (the call on this line) or out (back to the caller).",
                List.of(Tool.Param.string("action", true, "continue, over, into or out.")),
                a -> "Debug: " + a.path("action").asText(),
                (a, ctx) -> {
                    String action = a.path("action").asText("").strip().toLowerCase(Locale.ROOT);
                    String command = switch (action) {
                        case "continue" -> "debug.continue";
                        case "over" -> "debug.stepOver";
                        case "into" -> "debug.stepInto";
                        case "out" -> "debug.stepOut";
                        default -> throw new Tool.Failure("\"action\" is continue, over, into or out.");
                    };
                    McpBridge b = bridge(ctx);
                    if (!"SUSPENDED".equals(b.debugState().state())) {
                        throw new Tool.Failure("The program is not paused. debug_state says where it is.");
                    }
                    long stopsBefore = b.debugStops();
                    long startsBefore = b.debugStarts();
                    if (!b.executeCommand(command)) {
                        throw new Tool.Failure("The debugger did not take " + action + ".");
                    }
                    return waitForStop(
                            b, stopsBefore, startsBefore - 1, STEP_TIMEOUT_SECONDS, b.lastTestRunStart(), ctx);
                });
    }

    static Tool debugStop() {
        return ReadTools.tool(
                "debug_stop",
                "execute",
                "End the debug session. Do it once you know what you needed, before you change code and run the"
                        + " tests again.",
                List.of(),
                a -> "Stop debugging",
                (a, ctx) -> {
                    McpBridge b = bridge(ctx);
                    if (!LIVE.contains(b.debugState().state())) {
                        return "No debug session is running.";
                    }
                    b.executeCommand("debug.stop");
                    return "Stopped the debug session.";
                });
    }

    // --- waiting ------------------------------------------------------------------------------------------

    /**
     * Waits until the session shows a new stop (its stamp moves past {@code stopsBefore}), or ends. The session counts
     * as started once its start stamp differs from {@code startsBefore} (a step passes one it cannot equal, the
     * session being under way already), so a run that starts and ends between two looks is still told.
     */
    static String waitForStop(
            McpBridge b, long stopsBefore, long startsBefore, int timeoutSeconds, long testsBefore, Tool.Context ctx)
            throws Tool.Failure {
        long deadline = System.currentTimeMillis() + timeoutSeconds * 1000L;
        while (true) {
            if (ctx.stopped()) {
                b.executeCommand("debug.stop");
                throw new Tool.Failure("Stopped by the user; the debug session was ended.");
            }
            McpBridge.DebugState s = b.debugState();
            boolean started = b.debugStarts() != startsBefore;
            if (started && "SUSPENDED".equals(s.state()) && b.debugStops() != stopsBefore) {
                return describe(waitForVariables(b, s), ctx.root());
            }
            if (started && !LIVE.contains(s.state())) {
                StringBuilder sb = new StringBuilder("The program ran to the end without stopping.");
                if (b.lastTestRunStart() != testsBefore) {
                    sb.append('\n').append(RunTools.describe(b.testResults(false), ctx.root()));
                }
                return sb.toString();
            }
            if (System.currentTimeMillis() > deadline) {
                if (!started) {
                    throw new Tool.Failure("No debug session started within " + timeoutSeconds + " s. There may be"
                            + " no test at that line, or no debugger for this language; the status bar may say"
                            + " which.");
                }
                return "Still running after " + timeoutSeconds + " s without stopping; the session goes on."
                        + " debug_state reads it later, debug_stop ends it.";
            }
            pause(200);
        }
    }

    /** {@code s}, or once its variables have arrived (they load after the stack), within a second. */
    private static McpBridge.DebugState waitForVariables(McpBridge b, McpBridge.DebugState s) throws Tool.Failure {
        McpBridge.DebugState now = s;
        for (int i = 0; i < 10 && now.variables().isEmpty() && "SUSPENDED".equals(now.state()); i++) {
            pause(100);
            now = b.debugState();
        }
        return now;
    }

    private static void waitForBreakpoint(McpBridge b, Breakpoint bp, Tool.Context ctx) throws Tool.Failure {
        for (int i = 0; i < 20 && !b.hasBreakpoint(bp.file().toString(), bp.line()); i++) {
            if (ctx.stopped()) {
                throw new Tool.Failure("Stopped by the user.");
            }
            pause(50);
        }
    }

    // --- pure parts ---------------------------------------------------------------------------------------

    /** One requested breakpoint: an absolute file inside the project and its 1-based line. */
    record Breakpoint(Path file, int line) {}

    /** Parses {@code path:line, path:line}; each path is resolved inside the project. */
    static List<Breakpoint> breakpoints(Tool.Context ctx, String spec) throws Tool.Failure {
        List<Breakpoint> out = new ArrayList<>();
        for (String raw : spec.split(",")) {
            String item = raw.strip();
            if (item.isEmpty()) {
                continue;
            }
            int colon = item.lastIndexOf(':');
            int line;
            try {
                line = colon < 0
                        ? -1
                        : Integer.parseInt(item.substring(colon + 1).strip());
            } catch (NumberFormatException e) {
                line = -1;
            }
            if (line < 1) {
                throw new Tool.Failure("Breakpoint \"" + item + "\" is not path:line (src/Foo.java:42).");
            }
            Path file = ReadTools.path(
                    ctx,
                    com.fasterxml.jackson.databind.node.JsonNodeFactory.instance
                            .objectNode()
                            .put("path", item.substring(0, colon).strip()),
                    "path");
            out.add(new Breakpoint(file, line));
        }
        return out;
    }

    /** The debugger's state as the model reads it: where it stopped, the stack, the frame's variables. Pure. */
    static String describe(McpBridge.DebugState s, Path root) {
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
            sb.append(" in ").append(top.name()).append(" at ").append(where(top, root));
        }
        sb.append(".\n\nCall stack:\n");
        int n = 0;
        for (McpBridge.Frame f : s.frames()) {
            if (n++ >= MAX_FRAMES) {
                sb.append("  …(").append(s.frames().size() - MAX_FRAMES).append(" more frames)\n");
                break;
            }
            sb.append(f == top ? "> " : "  ").append(f.name());
            String at = where(f, root);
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

    private static String where(McpBridge.Frame f, Path root) {
        if (f.path().isBlank()) {
            return "";
        }
        String path = ProjectPaths.relativeOr(root, f.path());
        return f.line() > 0 ? path + ":" + f.line() : path;
    }

    private static String clip(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }

    private static void pause(long millis) throws Tool.Failure {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Tool.Failure("Stopped by the user.");
        }
    }

    private static McpBridge bridge(Tool.Context ctx) throws Tool.Failure {
        McpBridge b = ctx.bridge();
        if (b == null) {
            throw new Tool.Failure("The editor is not reachable from here.");
        }
        return b;
    }
}
