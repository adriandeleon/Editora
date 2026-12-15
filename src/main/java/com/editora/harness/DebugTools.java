package com.editora.harness;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.editora.mcp.DebugCalls;
import com.editora.mcp.McpBridge;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;

/**
 * The Editora Agent's debugger: run a test under the debugger with breakpoints and read the frame it stopped in, then
 * look further (evaluate an expression), step, continue, or stop. In an IDE window everything goes through the
 * window's own debugger, so the session is the one the Debug window shows and the user can take it over; in an ADE
 * chat on a folder no window has, through the folder's own debugger ({@code docs/ade-debugger.md} §2g). Starting a
 * session asks the user (Plan mode leaves these tools out); evaluating asks too, as it can run code. The calls
 * themselves are {@link DebugCalls}, which the MCP catalog's debug tools share. Milestone 6 of {@code
 * docs/agent-harness-plan.md}.
 */
final class DebugTools {

    private DebugTools() {}

    static List<Tool> all() {
        return List.of(debugTest(), debugState(), evaluate(), debugStep(), debugStop(), breakpointsTool());
    }

    /** How long a debug run may take to stop or end when the model names no timeout, in seconds. */
    static final int DEFAULT_TIMEOUT_SECONDS = DebugCalls.DEFAULT_TIMEOUT_SECONDS;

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
                    List<DebugCalls.Breakpoint> breakpoints =
                            breakpoints(ctx, a.path("breakpoints").asText(""));
                    DebugCalls.Caller caller = caller(ctx);
                    try {
                        DebugCalls.checkCanStart(b);
                        boolean whole = a.path("whole_class").asBoolean(false);
                        String what = (whole ? "the tests in the class at " : "the test at ") + ReadTools.rel(ctx, file)
                                + ":" + line;
                        ctx.allowAction("Debug " + what, "debug", "execute");
                        String saved = ctx.saveEdits();
                        String notes = (saved.isEmpty() ? "" : saved + "\n")
                                + DebugCalls.setBreakpoints(b, breakpoints, caller);
                        int timeout = a.path("timeout").asInt(DEFAULT_TIMEOUT_SECONDS);
                        return notes + DebugCalls.runTest(b, file, line, whole, timeout, caller);
                    } catch (DebugCalls.Refused e) {
                        throw new Tool.Failure(e.why());
                    }
                });
    }

    static Tool debugState() {
        return ReadTools.tool(
                "debug_state",
                "read",
                "Where the debugged program is: its state, call stack and the paused frame's variables.",
                List.of(),
                a -> "Debug state",
                (a, ctx) -> DebugCalls.state(bridge(ctx), caller(ctx)));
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
                        return DebugCalls.evaluate(b, expression);
                    } catch (DebugCalls.Refused e) {
                        throw new Tool.Failure(e.why());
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
                    try {
                        return DebugCalls.step(bridge(ctx), action, caller(ctx));
                    } catch (DebugCalls.Refused e) {
                        throw new Tool.Failure(e.why());
                    }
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
                (a, ctx) -> DebugCalls.stop(bridge(ctx)));
    }

    /**
     * Lists, sets and removes line breakpoints in the store the user's editors share, so the agent can leave one for
     * the user or clear its own after a run. It asks nothing (it only marks lines); Plan mode leaves it out, as it
     * changes what the user sees.
     */
    static Tool breakpointsTool() {
        return ReadTools.tool(
                "breakpoints",
                "edit",
                "List, set or remove line breakpoints. They are the user's own breakpoints: the editor shows them,"
                        + " and every debug run stops at them. Set one to leave it for the user; remove the ones you"
                        + " set for a debug_test run once you are done.",
                List.of(
                        Tool.Param.string("action", true, "list, set or remove."),
                        Tool.Param.string(
                                "at",
                                false,
                                "For set and remove: path:line (src/Foo.java:42). For list: a file to list only its"
                                        + " breakpoints (every file's without).")),
                a -> "Breakpoints: " + a.path("action").asText() + " "
                        + a.path("at").asText(""),
                (a, ctx) -> {
                    McpBridge b = bridge(ctx);
                    String action = a.path("action").asText("").strip().toLowerCase(Locale.ROOT);
                    String at = a.path("at").asText("").strip();
                    DebugCalls.Caller caller = caller(ctx);
                    try {
                        return switch (action) {
                            case "list" ->
                                DebugCalls.listBreakpoints(
                                        b,
                                        at.isEmpty()
                                                ? null
                                                : ReadTools.path(
                                                        ctx,
                                                        JsonNodeFactory.instance
                                                                .objectNode()
                                                                .put("path", at),
                                                        "path"),
                                        caller);
                            case "set" -> DebugCalls.setBreakpoint(b, one(ctx, at), caller);
                            case "remove" -> DebugCalls.removeBreakpoint(b, one(ctx, at), caller);
                            default -> throw new Tool.Failure("\"action\" is list, set or remove.");
                        };
                    } catch (DebugCalls.Refused e) {
                        throw new Tool.Failure(e.why());
                    }
                });
    }

    private static DebugCalls.Breakpoint one(Tool.Context ctx, String at) throws Tool.Failure {
        List<DebugCalls.Breakpoint> parsed = breakpoints(ctx, at);
        if (parsed.size() != 1) {
            throw new Tool.Failure("Give \"at\" as one path:line (src/Foo.java:42).");
        }
        return parsed.get(0);
    }

    /** The calls' view of this chat: paths relative to its folder, its Stop, its test-run text. */
    private static DebugCalls.Caller caller(Tool.Context ctx) {
        Path root = ctx.root();
        return new DebugCalls.Caller() {
            @Override
            public boolean stopped() {
                return ctx.stopped();
            }

            @Override
            public String relative(String path) {
                return ProjectPaths.relativeOr(root, path);
            }

            @Override
            public String testRun(McpBridge.TestSummary run) {
                return RunTools.describe(run, root);
            }
        };
    }

    // --- pure parts ---------------------------------------------------------------------------------------

    /** Parses {@code path:line, path:line}; each path is resolved inside the project. */
    static List<DebugCalls.Breakpoint> breakpoints(Tool.Context ctx, String spec) throws Tool.Failure {
        List<DebugCalls.Breakpoint> out = new ArrayList<>();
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
                    JsonNodeFactory.instance
                            .objectNode()
                            .put("path", item.substring(0, colon).strip()),
                    "path");
            out.add(new DebugCalls.Breakpoint(file, line));
        }
        return out;
    }

    /** The debugger's state as the model reads it: where it stopped, the stack, the frame's variables. Pure. */
    static String describe(McpBridge.DebugState s, Path root) {
        return DebugCalls.describe(s, new DebugCalls.Caller() {
            @Override
            public boolean stopped() {
                return false;
            }

            @Override
            public String relative(String path) {
                return ProjectPaths.relativeOr(root, path);
            }

            @Override
            public String testRun(McpBridge.TestSummary run) {
                return RunTools.describe(run, root);
            }
        });
    }

    private static McpBridge bridge(Tool.Context ctx) throws Tool.Failure {
        McpBridge b = ctx.bridge();
        if (b == null) {
            throw new Tool.Failure("The editor is not reachable from here.");
        }
        return b;
    }
}
