package com.editora.harness;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.editora.mcp.McpBridge;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * One tool the Editora Agent offers the model: its name, what it is for, its JSON-schema parameters, how its row
 * in the panel is titled, and what it does. Results are plain text for the model; a {@link Failure} is reported to
 * the model as the tool's answer (it can try again differently), never as a failed turn.
 */
public interface Tool {

    String name();

    /** The ACP kind of its panel row: {@code read}, {@code search} or {@code other}. */
    String kind();

    /** What the model is told the tool does and when to prefer it. */
    String description();

    /** The parameters, as {@code {name: Param}} in order. */
    List<Param> params();

    /** The panel row's title for one call ("Outline src/Foo.java"). */
    String title(JsonNode args);

    String run(JsonNode args, Context ctx) throws Failure;

    /**
     * The tools that act on an IDE window's tabs, caret, commands, proposal pane, debugger, Project Map or Spring Boot
     * index: hidden from a chat whose folder no window has (ADE M2 §4), because a cheap model retries a tool that
     * fails. {@code open_project} is not one: it opens a window.
     */
    Set<String> NEEDS_WINDOW = Set.of(
            "show_file",
            "list_commands",
            "run_command",
            "propose_edit",
            "show_on_map",
            "debug_test",
            "debug_state",
            "evaluate",
            "debug_step",
            "debug_stop",
            "spring_beans",
            "spring_mappings",
            "spring_live");

    /** Whether this tool needs an IDE window (see {@link #NEEDS_WINDOW}). */
    default boolean needsWindow() {
        return NEEDS_WINDOW.contains(name());
    }

    /** One parameter: its JSON type ({@code string}, {@code integer}, {@code boolean}), whether it is required. */
    record Param(String name, String type, boolean required, String description) {

        static Param string(String name, boolean required, String description) {
            return new Param(name, "string", required, description);
        }

        static Param integer(String name, boolean required, String description) {
            return new Param(name, "integer", required, description);
        }

        static Param bool(String name, String description) {
            return new Param(name, "boolean", false, description);
        }
    }

    /** What a tool may reach while it runs. */
    interface Context {

        /** The chat's folder: every path is resolved against it and must stay inside it. */
        Path root();

        /** The chat's session id ({@code ""} when there is none): Auto-fix's guard is kept by it. */
        default String sessionId() {
            return "";
        }

        /** The window, for language-server, search, diagnostics and Git lookups; null outside a window. */
        @Nullable
        McpBridge bridge();

        /** A file's live text (an open buffer's unsaved text wins), read through the client's guarded file access. */
        String readFile(Path file) throws Failure;

        /**
         * Writes {@code content} as the file's whole text through the client: an open buffer gets an undoable edit
         * that stays unsaved, a file without one is written with a Local History copy first.
         */
        default void writeFile(Path file, String content) throws Failure {
            throw new Failure("Changing files is not available here.");
        }

        /**
         * Whether the change {@code title} may go ahead: in Edit mode it may; in Ask mode the user is asked; in Plan
         * mode it may not. Throws, with what to tell the model, when it may not.
         */
        default void allowChange(String title) throws Failure {
            throw new Failure("Changing files is not available here.");
        }

        /**
         * As {@link #allowChange(String)}, for a change to {@code file} from {@code before} (null: a new file) to
         * {@code after}, which the user sees when asked.
         */
        default void allowChange(String title, Path file, @Nullable String before, String after) throws Failure {
            allowChange(title);
        }

        /**
         * Whether the IDE action {@code title} may go ahead: an action on the editor rather than a file (a command, a
         * project window). The user is asked in every mode but Plan, which refuses; "Allow for this chat" covers
         * later actions with the same {@code key}. {@code kind} is the ACP kind the request shows ({@code execute},
         * {@code other}). Throws, with what to tell the model, when it may not.
         */
        default void allowAction(String title, String key, String kind) throws Failure {
            throw new Failure("Acting on the editor is not available here.");
        }

        /**
         * As {@link #allowAction(String, String, String)} for a shell {@code command}, which the request names in its
         * {@code rawInput} so the approval card can offer a rule for it (commands starting with {@code git status}).
         */
        default void allowAction(String title, String key, String kind, @Nullable String command) throws Failure {
            allowAction(title, key, kind);
        }

        /**
         * Whether shell {@code command}, an outward one (H5 of docs/ade-harness-wants.md: a push of another branch, a
         * pull request, a publish, a deploy, a mail), may run: the user is asked every time, whatever the mode and
         * whatever "Allow for this chat" kept. Throws, with what to tell the model, when it may not. The default asks
         * as {@link #allowAction(String, String, String, String)} does.
         */
        default void allowOutward(String title, String command) throws Failure {
            allowAction(title, "outward", "execute", command);
        }

        /**
         * Saves the open buffers this chat's edits left unsaved, so a command or a test run started next sees them
         * on disk. Returns a sentence naming what was saved ("" when nothing was).
         */
        default String saveEdits() {
            return "";
        }

        /** Whether the user pressed Stop: a tool that waits (a command, a test run) checks it and gives up. */
        default boolean stopped() {
            return false;
        }

        /** Notes the errors and warnings the language server reports in a file the call changed. */
        default void problems(int errors, int warnings) {}

        /** What the call that just ran changed and found, for its panel row; taking it starts the next one empty. */
        default Report takeReport() {
            return Report.EMPTY;
        }
    }

    /** A file a call changed: its text before (null: the call created it) and after. */
    record Change(Path file, @Nullable String before, String after) {}

    /**
     * What one call changed, and the problems in the files it changed ({@code errors} and {@code warnings} are -1
     * when no language server said).
     */
    record Report(List<Change> changes, int errors, int warnings) {
        static final Report EMPTY = new Report(List.of(), -1, -1);
    }

    /** Why a call did not work, said to the model so it can do something else. */
    final class Failure extends Exception {
        public Failure(String message) {
            super(message);
        }
    }

    /** The OpenAI {@code tools} entry for this tool. */
    default ObjectNode definition(ObjectMapper m) {
        ObjectNode t = m.createObjectNode().put("type", "function");
        ObjectNode fn = t.putObject("function").put("name", name()).put("description", description());
        ObjectNode schema = fn.putObject("parameters").put("type", "object");
        ObjectNode props = schema.putObject("properties");
        List<String> required = new ArrayList<>();
        for (Param p : params()) {
            props.putObject(p.name()).put("type", p.type()).put("description", p.description());
            if (p.required()) {
                required.add(p.name());
            }
        }
        var req = schema.putArray("required");
        required.forEach(req::add);
        schema.put("additionalProperties", false);
        return t;
    }
}
