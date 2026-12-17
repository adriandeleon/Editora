package com.editora.harness;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import com.editora.mcp.McpBridge;
import com.fasterxml.jackson.databind.JsonNode;
import org.jspecify.annotations.Nullable;

/**
 * The Editora Agent's structure and refactoring tools (docs/mcp-refactor-tools.md, R7): implementations, call and
 * type hierarchy, code actions and formatting, through the same bridge methods as Editora's MCP tools. A symbol is
 * named as it is written on its line, as the other lookups take it; a change asks the harness's own permission
 * ({@link Tool.Context#allowChange}) before it is applied.
 */
final class StructureTools {

    private StructureTools() {}

    /** The tools, in the order the model sees them. */
    static List<Tool> all() {
        return List.of(implementations(), callHierarchy(), typeHierarchy(), codeActions(), applyCodeAction(), format());
    }

    /** The most hierarchy nodes one answer lists. */
    static final int HIERARCHY_CAP = 50;

    static Tool implementations() {
        return ReadTools.lookup(
                "implementations",
                "Where a symbol on a line is implemented, from the language server: the classes that implement an"
                        + " interface, the methods that override a method, each with its line of source.",
                "Implementations of ",
                (ctx, at) -> {
                    try {
                        return ReadTools.locationsText(
                                ctx,
                                ReadTools.bridge(ctx)
                                        .implementations(at.file().toString(), at.line(), at.column(), false),
                                "No implementations found.");
                    } catch (IllegalStateException e) {
                        throw new Tool.Failure(String.valueOf(e.getMessage()));
                    }
                });
    }

    static Tool callHierarchy() {
        return hierarchyTool(
                "call_hierarchy",
                "Who calls a method or function on a line (direction incoming, the default) or what it calls"
                        + " (outgoing), from the language server, as an indented tree: what a change to it would"
                        + " reach, which a text search cannot tell.",
                "incoming or outgoing (default incoming).",
                "Levels to follow, 1 to 3 (default 1).",
                true);
    }

    static Tool typeHierarchy() {
        return hierarchyTool(
                "type_hierarchy",
                "The supertypes or subtypes of a type on a line, from the language server, as an indented tree.",
                "supertypes or subtypes (default: subtypes of an interface, supertypes of anything else).",
                "Levels to follow, 1 to 5 (default 2).",
                false);
    }

    private static Tool hierarchyTool(String name, String description, String direction, String depth, boolean calls) {
        return ReadTools.tool(
                name,
                "read",
                description,
                List.of(
                        Tool.Param.string("path", true, "The file, relative to the project folder."),
                        Tool.Param.integer("line", true, "The 1-based line the symbol is on."),
                        Tool.Param.string("symbol", true, "The symbol as written on that line."),
                        Tool.Param.string("direction", false, direction),
                        Tool.Param.integer("depth", false, depth)),
                a -> (calls ? "Call hierarchy of " : "Type hierarchy of ")
                        + a.path("symbol").asText(),
                (a, ctx) -> {
                    ReadTools.At at = at(ctx, a);
                    Boolean up = direction(a.path("direction").asText(""), calls);
                    int levels = a.path("depth").asInt(0);
                    List<McpBridge.HierarchyItem> items;
                    try {
                        items = ReadTools.bridge(ctx)
                                .hierarchy(
                                        at.file().toString(),
                                        at.line(),
                                        at.column(),
                                        calls,
                                        up,
                                        levels <= 0 ? (calls ? 1 : 2) : levels,
                                        HIERARCHY_CAP);
                    } catch (IllegalStateException e) {
                        throw new Tool.Failure(String.valueOf(e.getMessage()));
                    }
                    return tree(ctx, items);
                });
    }

    /** A direction argument: true up (callers, supertypes), false down, null the default. */
    static @Nullable Boolean direction(String given, boolean calls) throws Tool.Failure {
        String d = given.strip().toLowerCase(Locale.ROOT);
        if (d.isEmpty()) {
            return calls ? Boolean.TRUE : null;
        }
        return switch (d) {
            case "incoming", "callers", "supertypes", "up" -> true;
            case "outgoing", "callees", "subtypes", "down" -> false;
            default ->
                throw new Tool.Failure("direction is " + (calls ? "incoming or outgoing" : "supertypes or subtypes")
                        + ", not \"" + given + "\".");
        };
    }

    /** The walk as an indented tree, paths relative to the project folder. */
    static String tree(Tool.Context ctx, List<McpBridge.HierarchyItem> items) {
        if (items.isEmpty()) {
            return "Nothing found.";
        }
        StringBuilder sb = new StringBuilder();
        for (McpBridge.HierarchyItem i : items) {
            sb.append("  ".repeat(i.depth())).append(i.name());
            if (!i.detail().isBlank()) {
                sb.append(' ').append(i.detail());
            }
            sb.append(" (").append(i.kind()).append(") — ").append(ReadTools.relString(ctx, i.path()));
            sb.append(':').append(i.line());
            if (i.more() > 0) {
                sb.append("  …and ").append(i.more()).append(" more");
            }
            sb.append('\n');
        }
        if (items.size() >= HIERARCHY_CAP) {
            sb.append("(cut at ").append(HIERARCHY_CAP).append(" nodes)\n");
        }
        return sb.toString().strip();
    }

    static Tool codeActions() {
        return ReadTools.tool(
                "code_actions",
                "read",
                "The language server's code actions on a line: quick fixes for its problems (add an import, create a"
                        + " method), refactorings and source actions (organize imports). apply_code_action applies"
                        + " one by its title.",
                List.of(
                        Tool.Param.string("path", true, "The file, relative to the project folder."),
                        Tool.Param.integer("line", true, "The 1-based line."),
                        Tool.Param.string(
                                "kinds", false, "Only these kinds, comma-separated: quickfix, refactor, source…")),
                a -> "Code actions on " + a.path("path").asText() + ":"
                        + a.path("line").asText(),
                (a, ctx) -> {
                    List<McpBridge.CodeActionInfo> found = actionsOn(ctx, a);
                    if (found.isEmpty()) {
                        return "No code actions there.";
                    }
                    StringBuilder sb = new StringBuilder();
                    for (McpBridge.CodeActionInfo c : found) {
                        sb.append("- ").append(c.title());
                        if (!c.kind().isEmpty()) {
                            sb.append(" [").append(c.kind()).append(']');
                        }
                        if (c.preferred()) {
                            sb.append(" (preferred)");
                        }
                        sb.append('\n');
                    }
                    return sb.toString().strip();
                });
    }

    static Tool applyCodeAction() {
        return ReadTools.tool(
                "apply_code_action",
                "edit",
                "Apply the code action with this title on a line (as code_actions lists it), through the language"
                        + " server, as one undoable change.",
                List.of(
                        Tool.Param.string("path", true, "The file, relative to the project folder."),
                        Tool.Param.integer("line", true, "The 1-based line."),
                        Tool.Param.string("title", true, "The action's title, as code_actions lists it.")),
                a -> "Apply " + a.path("title").asText(),
                (a, ctx) -> {
                    String title = a.path("title").asText().strip();
                    Path file = ReadTools.path(ctx, a, "path");
                    McpBridge.CodeActionInfo chosen = null;
                    for (McpBridge.CodeActionInfo c : actionsOn(ctx, a)) {
                        if (c.title().equals(title)) {
                            chosen = c;
                            break;
                        }
                    }
                    if (chosen == null) {
                        throw new Tool.Failure("No code action \"" + title + "\" on line "
                                + a.path("line").asInt() + " now. Call code_actions to see them.");
                    }
                    McpBridge.CodeActionInfo action = chosen;
                    return apply(ctx, () -> ReadTools.bridge(ctx).planCodeAction(file.toString(), action.handle()));
                });
    }

    static Tool format() {
        return ReadTools.tool(
                "format_file",
                "edit",
                "Format a file (or some of its lines) with its language server and the project's indentation, as one"
                        + " undoable edit.",
                List.of(
                        Tool.Param.string("path", true, "The file, relative to the project folder."),
                        Tool.Param.integer("start_line", false, "The first line to format; omit for the whole file."),
                        Tool.Param.integer("end_line", false, "The last line to format (default: start_line).")),
                a -> "Format " + a.path("path").asText(),
                (a, ctx) -> {
                    Path file = ReadTools.path(ctx, a, "path");
                    ReadTools.openForLsp(ctx, file);
                    int start = a.path("start_line").asInt(0);
                    int end = a.path("end_line").asInt(0);
                    return apply(ctx, () -> ReadTools.bridge(ctx).planFormat(file.toString(), start, end));
                });
    }

    /** A planner, as the change tools hand one over. */
    interface Planner {
        McpBridge.PlannedChange plan() throws Tool.Failure;
    }

    /** Plans a change, asks the harness's permission with what it is, applies it, and says what was done. */
    static String apply(Tool.Context ctx, Planner planner) throws Tool.Failure {
        McpBridge.PlannedChange change;
        try {
            change = planner.plan();
        } catch (IllegalStateException e) {
            throw new Tool.Failure(String.valueOf(e.getMessage()));
        }
        if (change.empty()) {
            return "Nothing to change.";
        }
        ctx.allowChange(change.what());
        try {
            return ReadTools.bridge(ctx).applyChange(change, null, "Editora Agent");
        } catch (IllegalStateException e) {
            throw new Tool.Failure(String.valueOf(e.getMessage()));
        }
    }

    /** The code actions over a whole line, of the given kinds. */
    private static List<McpBridge.CodeActionInfo> actionsOn(Tool.Context ctx, JsonNode a) throws Tool.Failure {
        Path file = ReadTools.path(ctx, a, "path");
        int line = a.path("line").asInt();
        String text = ReadTools.line(ctx.readFile(file), line);
        if (text == null) {
            throw new Tool.Failure(ReadTools.rel(ctx, file) + " has no line " + line + ".");
        }
        ReadTools.openForLsp(ctx, file);
        String kinds = a.path("kinds").asText("");
        List<String> only = kinds.isBlank()
                ? null
                : List.of(kinds.split(",")).stream()
                        .map(String::strip)
                        .filter(k -> !k.isEmpty())
                        .toList();
        try {
            return ReadTools.bridge(ctx).codeActions(file.toString(), line, 1, line, text.length() + 1, only);
        } catch (IllegalStateException e) {
            throw new Tool.Failure(String.valueOf(e.getMessage()));
        }
    }

    /** Where a named symbol stands on a line, as {@link ReadTools#lookup} finds it. */
    private static ReadTools.At at(Tool.Context ctx, JsonNode a) throws Tool.Failure {
        Path file = ReadTools.path(ctx, a, "path");
        int line = a.path("line").asInt();
        String symbol = a.path("symbol").asText().strip();
        String lineText = ReadTools.line(ctx.readFile(file), line);
        if (lineText == null) {
            throw new Tool.Failure(ReadTools.rel(ctx, file) + " has no line " + line + ".");
        }
        int column = ReadTools.column(lineText, symbol);
        if (column < 0) {
            throw new Tool.Failure(
                    "\"" + symbol + "\" is not on line " + line + " of " + ReadTools.rel(ctx, file) + ".");
        }
        ReadTools.openForLsp(ctx, file);
        return new ReadTools.At(file, line, column + 1);
    }
}
