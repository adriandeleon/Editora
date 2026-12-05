package com.editora.harness;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.editora.mcp.McpBridge;
import org.jspecify.annotations.Nullable;

/**
 * The Editora Agent's tools that act on the editor rather than on a file: show the user a file at a line, find and
 * run one of Editora's own commands, and open a folder as a project in a window of its own. Each goes through the
 * window's {@link McpBridge}, as an MCP client's would. Running a command or opening a project asks the user first
 * (Plan mode refuses), and a command that would end this chat or touch a safety setting is refused outright.
 */
final class IdeTools {

    private IdeTools() {}

    static List<Tool> all() {
        return List.of(showFile(), listCommands(), runCommand(), openProject());
    }

    /** Most commands {@code list_commands} answers with. */
    static final int MAX_COMMANDS = 60;

    /**
     * Commands the agent may not run, beyond those no agent may ({@link McpBridge#commandRefusal}): the ones that end
     * or replace this chat or its window (quit, restart, close or switch the project), and the agent's and AI's own
     * switches and panel. Pure.
     */
    static @Nullable String agentRefusal(String id) {
        String lower = id.toLowerCase(Locale.ROOT);
        if (id.startsWith("agent.") || id.startsWith("view.toggleAgent") || id.startsWith("view.toggleAi")) {
            return "Refused: " + id + " drives the AI Agent or the AI switches themselves. Ask the user to run it.";
        }
        if (ENDS_THIS_CHAT.contains(id) || lower.contains("quit")) {
            return "Refused: " + id + " would close this window, its project or Editora, and end this chat. Ask the"
                    + " user to run it.";
        }
        return null;
    }

    private static final Set<String> ENDS_THIS_CHAT =
            Set.of("app.quit", "app.restart", "project.switch", "project.close");

    static Tool showFile() {
        return ReadTools.tool(
                "show_file",
                "read",
                "Bring a file to front in the editor, at a line: to show the user something you are talking about."
                        + " Not needed to read a file (use read_file).",
                List.of(
                        Tool.Param.string("path", true, "The file, relative to the project folder."),
                        Tool.Param.integer("line", false, "The 1-based line to put the caret on.")),
                a -> "Show " + a.path("path").asText()
                        + (a.hasNonNull("line") ? ":" + a.get("line").asText() : ""),
                (a, ctx) -> {
                    Path file = ReadTools.path(ctx, a, "path");
                    McpBridge b = bridge(ctx);
                    int line = Math.max(0, a.path("line").asInt(0));
                    String failed = b.openFile(file.toString(), line, 1);
                    if (failed != null) {
                        throw new Tool.Failure(failed);
                    }
                    return "Showing " + ReadTools.rel(ctx, file) + (line > 0 ? " at line " + line : "") + ".";
                });
    }

    static Tool listCommands() {
        return ReadTools.tool(
                "list_commands",
                "search",
                "Find Editora commands by words in their id, title or description (\"maven\", \"format\", \"test\")."
                        + " Each is listed as id: title — description; run one with run_command.",
                List.of(Tool.Param.string("query", true, "Words to look for.")),
                a -> "Commands: " + a.path("query").asText(),
                (a, ctx) -> {
                    String[] words = a.path("query")
                            .asText("")
                            .toLowerCase(Locale.ROOT)
                            .strip()
                            .split("\\s+");
                    StringBuilder sb = new StringBuilder();
                    int found = 0;
                    for (McpBridge.CommandInfo c : bridge(ctx).listCommands()) {
                        if (agentRefusal(c.id()) != null) {
                            continue;
                        }
                        String hay = (c.id() + " " + c.title() + " " + c.description()).toLowerCase(Locale.ROOT);
                        boolean all = true;
                        for (String w : words) {
                            all &= w.isEmpty() || hay.contains(w);
                        }
                        if (!all) {
                            continue;
                        }
                        if (++found > MAX_COMMANDS) {
                            continue;
                        }
                        sb.append(c.id()).append(": ").append(c.title());
                        if (!c.description().isBlank()) {
                            sb.append(" — ").append(c.description().strip());
                        }
                        sb.append('\n');
                    }
                    if (found == 0) {
                        return "No command matches. Try fewer or other words.";
                    }
                    if (found > MAX_COMMANDS) {
                        sb.append("…(").append(found - MAX_COMMANDS).append(" more: narrow the query)\n");
                    }
                    return sb.toString().strip();
                });
    }

    static Tool runCommand() {
        return ReadTools.tool(
                "run_command",
                "execute",
                "Run one of Editora's commands by id (find it with list_commands), as the user would from the"
                        + " palette: build, run, test, format, open a tool window. The user is asked first. Commands"
                        + " act on the active editor and project, like the user's own.",
                List.of(Tool.Param.string("id", true, "The command id, as list_commands gives it.")),
                a -> "Run " + a.path("id").asText(),
                (a, ctx) -> {
                    String id = a.path("id").asText("").strip();
                    McpBridge b = bridge(ctx);
                    String refused = agentRefusal(id);
                    if (refused == null) {
                        refused = b.commandRefusal(id);
                    }
                    if (refused != null) {
                        throw new Tool.Failure(refused);
                    }
                    String title = id;
                    boolean known = false;
                    for (McpBridge.CommandInfo c : b.listCommands()) {
                        if (c.id().equals(id)) {
                            title = c.title();
                            known = true;
                        }
                    }
                    if (!known) {
                        throw new Tool.Failure("No command " + id + ". Find one with list_commands.");
                    }
                    ctx.allowAction("Run command: " + title, "command:" + id, "execute");
                    if (!b.executeCommand(id)) {
                        throw new Tool.Failure("The command " + id + " did not run.");
                    }
                    return "Ran " + title + " (" + id + "). It acts in the editor; check its result with diagnostics,"
                            + " git_status or by reading the files it changed.";
                });
    }

    static Tool openProject() {
        return ReadTools.tool(
                "open_project",
                "execute",
                "Open a folder as an Editora project in a window of its own (this chat stays in this window). Use it"
                        + " when the user asks to open, or work on, a project in another folder. The user is asked"
                        + " first.",
                List.of(Tool.Param.string("folder", true, "The folder: absolute, or relative to the project folder.")),
                a -> "Open project " + a.path("folder").asText(),
                (a, ctx) -> {
                    String raw = a.path("folder").asText("").strip();
                    if (raw.isEmpty()) {
                        throw new Tool.Failure("\"folder\" is empty.");
                    }
                    Path folder;
                    try {
                        Path p = Path.of(raw);
                        folder = (p.isAbsolute() ? p : ctx.root().resolve(p))
                                .toAbsolutePath()
                                .normalize();
                    } catch (RuntimeException e) {
                        throw new Tool.Failure("Not a folder path: " + raw);
                    }
                    McpBridge b = bridge(ctx);
                    ctx.allowAction("Open " + folder + " as a project in a new window", "project:" + folder, "execute");
                    String failed = b.openProject(folder.toString());
                    if (failed != null) {
                        throw new Tool.Failure(failed);
                    }
                    return "Opened " + folder + " as a project in its own window. This chat stays with " + ctx.root()
                            + "; the user works there, or starts a chat in that window.";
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
