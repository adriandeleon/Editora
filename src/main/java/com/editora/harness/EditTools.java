package com.editora.harness;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.editora.mcp.McpBridge;

/**
 * The Editora Agent's tools that change files (milestone 4). Each change goes through the client, so it is the same
 * change any agent makes in Editora: an undoable, unsaved edit of an open buffer, or a write with a Local History
 * copy first, refused when the file changed since the agent read it. Each asks {@link Tool.Context#allowChange}
 * first (Ask mode asks the user; Plan mode refuses).
 *
 * <p>After an edit the result carries the edited lines and the language server's fresh errors and warnings for
 * the file, so the model sees at once what it broke, without a build.
 */
public final class EditTools {

    /** How long an edit waits for the language server's next diagnostics of the file. */
    static final long DIAGNOSTICS_WAIT_MILLIS = 3_000;

    /** A whole-file write of an existing file longer than this is refused: edit_file changes only what it must. */
    static final int MAX_REWRITE_LINES = 400;

    /** At most this many diagnostics are listed after an edit. */
    static final int MAX_DIAGNOSTICS = 20;

    private EditTools() {}

    public static List<Tool> all() {
        return List.of(editFile(), writeFile(), renameSymbol(), saveFile());
    }

    static Tool editFile() {
        return ReadTools.tool(
                "edit_file",
                "edit",
                "Replace text in a file. old_text must match the file exactly (whitespace included) and only once,"
                        + " unless replace_all is true; copy it from read_file or read_symbol, without the line"
                        + " numbers. The result shows the edited lines and the file's new errors and warnings.",
                List.of(
                        Tool.Param.string("path", true, "The file, relative to the project folder."),
                        Tool.Param.string("old_text", true, "The exact text to replace."),
                        Tool.Param.string("new_text", true, "What to put in its place."),
                        Tool.Param.bool("replace_all", "Replace every occurrence instead of exactly one.")),
                a -> "Edit " + a.path("path").asText(),
                (a, ctx) -> {
                    Path file = ReadTools.path(ctx, a, "path");
                    String text = ctx.readFile(file);
                    boolean crlf = text.contains("\r\n");
                    String oldText = eol(a.path("old_text").asText(), crlf);
                    String newText = eol(a.path("new_text").asText(), crlf);
                    if (oldText.isEmpty()) {
                        throw new Tool.Failure("old_text is empty. To add text, include a line next to it in"
                                + " old_text and in new_text.");
                    }
                    List<Integer> at = occurrences(text, oldText);
                    if (at.isEmpty()) {
                        throw new Tool.Failure("old_text is not in " + ReadTools.rel(ctx, file) + "."
                                + closest(text, oldText) + " Read the lines again and copy them exactly.");
                    }
                    boolean all = a.path("replace_all").asBoolean(false);
                    if (at.size() > 1 && !all) {
                        List<String> lines = new ArrayList<>();
                        for (int i : at.subList(0, Math.min(at.size(), 10))) {
                            lines.add(Integer.toString(lineOf(text, i)));
                        }
                        throw new Tool.Failure("old_text matches " + at.size() + " places (lines "
                                + String.join(", ", lines) + "). Include more of the surrounding text, or set"
                                + " replace_all.");
                    }
                    String updated = all
                            ? text.replace(oldText, newText)
                            : text.substring(0, at.get(0)) + newText + text.substring(at.get(0) + oldText.length());
                    if (updated.equals(text)) {
                        throw new Tool.Failure("new_text is the same as old_text: nothing to change.");
                    }
                    long before = version(ctx, file);
                    ctx.allowChange("Edit " + ReadTools.rel(ctx, file), file, text, updated);
                    ctx.writeFile(file, updated);
                    int first = lineOf(updated, at.get(0));
                    int last = first + lineCount(newText) - 1;
                    StringBuilder sb = new StringBuilder("Edited ")
                            .append(ReadTools.rel(ctx, file))
                            .append(": ")
                            .append(all ? at.size() + " replacements" : "1 replacement")
                            .append(".\n");
                    sb.append(ReadTools.numbered(updated, Math.max(1, first - 2), last + 2))
                            .append('\n');
                    return sb.append(diagnosticsAfter(ctx, file, before))
                            .toString()
                            .strip();
                });
    }

    /**
     * Saves files whose edits are still unsaved in the editor. Only when the user asked for it: edits stay unsaved for
     * them to review by default. Governed as an edit (Edit mode saves, Ask mode asks, Plan mode refuses).
     */
    static Tool saveFile() {
        return ReadTools.tool(
                "save_file",
                "edit",
                "Save files your edits left unsaved in the editor, to disk. Only when the user asks you to save:"
                        + " otherwise your edits stay unsaved for them to review. Several paths: separate them with"
                        + " commas.",
                List.of(Tool.Param.string(
                        "paths", true, "The files, relative to the project folder, comma-separated.")),
                a -> "Save " + a.path("paths").asText(),
                (a, ctx) -> {
                    McpBridge b = ctx.bridge();
                    if (b == null) {
                        throw new Tool.Failure("The editor is not reachable from here.");
                    }
                    List<Path> files = new ArrayList<>();
                    for (String raw : a.path("paths").asText("").split(",")) {
                        if (!raw.isBlank()) {
                            files.add(ReadTools.path(
                                    ctx,
                                    com.fasterxml.jackson.databind.node.JsonNodeFactory.instance
                                            .objectNode()
                                            .put("path", raw.strip()),
                                    "path"));
                        }
                    }
                    if (files.isEmpty()) {
                        throw new Tool.Failure("\"paths\" names no file.");
                    }
                    StringBuilder names = new StringBuilder();
                    for (Path f : files) {
                        names.append(names.length() == 0 ? "" : ", ").append(ReadTools.rel(ctx, f));
                    }
                    ctx.allowChange("Save " + names);
                    StringBuilder out = new StringBuilder();
                    for (Path f : files) {
                        String failed = b.saveBuffer(f.toString());
                        String rel = ReadTools.rel(ctx, f);
                        if (failed == null) {
                            out.append("Saved ").append(rel).append(".\n");
                        } else if (failed.startsWith("No open buffer")) {
                            out.append(rel)
                                    .append(" is not open in the editor: your writes to it are on disk"
                                            + " already.\n");
                        } else {
                            out.append(rel).append(": ").append(failed).append('\n');
                        }
                    }
                    return out.toString().strip();
                });
    }

    static Tool writeFile() {
        return ReadTools.tool(
                "write_file",
                "edit",
                "Create a file with the given text, or replace a short file whole (up to " + MAX_REWRITE_LINES
                        + " lines). For changes to an existing file, use edit_file.",
                List.of(
                        Tool.Param.string("path", true, "The file, relative to the project folder."),
                        Tool.Param.string("content", true, "The file's whole text.")),
                a -> "Write " + a.path("path").asText(),
                (a, ctx) -> {
                    Path file = ReadTools.path(ctx, a, "path");
                    boolean exists = Files.exists(file);
                    if (exists && Files.isDirectory(file)) {
                        throw new Tool.Failure(ReadTools.rel(ctx, file) + " is a folder.");
                    }
                    if (exists) {
                        int lines = ReadTools.lineCount(ctx.readFile(file));
                        if (lines > MAX_REWRITE_LINES) {
                            throw new Tool.Failure(ReadTools.rel(ctx, file) + " has " + lines
                                    + " lines: change it with edit_file instead of writing it whole.");
                        }
                    }
                    long before = exists ? version(ctx, file) : -1;
                    ctx.allowChange(
                            (exists ? "Rewrite " : "Create ") + ReadTools.rel(ctx, file),
                            file,
                            exists ? ctx.readFile(file) : null,
                            a.path("content").asText());
                    ctx.writeFile(file, a.path("content").asText());
                    String done = (exists ? "Rewrote " : "Created ") + ReadTools.rel(ctx, file) + " ("
                            + ReadTools.lineCount(a.path("content").asText()) + " lines).";
                    return (done + "\n" + diagnosticsAfter(ctx, file, before)).strip();
                });
    }

    static Tool renameSymbol() {
        return ReadTools.tool(
                "rename_symbol",
                "edit",
                "Rename a symbol everywhere it is used, through the language server: safer than editing each use."
                        + " Give the line it is on and the symbol as written there.",
                List.of(
                        Tool.Param.string("path", true, "The file, relative to the project folder."),
                        Tool.Param.integer("line", true, "The 1-based line the symbol is on."),
                        Tool.Param.string("symbol", true, "The symbol as written on that line."),
                        Tool.Param.string("new_name", true, "Its new name.")),
                a -> "Rename " + a.path("symbol").asText() + " to "
                        + a.path("new_name").asText(),
                (a, ctx) -> {
                    Path file = ReadTools.path(ctx, a, "path");
                    int line = a.path("line").asInt();
                    String symbol = a.path("symbol").asText().strip();
                    String newName = a.path("new_name").asText().strip();
                    if (newName.isEmpty()) {
                        throw new Tool.Failure("new_name is empty.");
                    }
                    String lineText = ReadTools.line(ctx.readFile(file), line);
                    int column = lineText == null ? -1 : ReadTools.column(lineText, symbol);
                    if (column < 0) {
                        throw new Tool.Failure(
                                "\"" + symbol + "\" is not on line " + line + " of " + ReadTools.rel(ctx, file) + ".");
                    }
                    McpBridge bridge = ReadTools.bridge(ctx);
                    ctx.allowChange("Rename " + symbol + " to " + newName);
                    try {
                        return bridge.renameSymbol(file.toString(), line, column + 1, newName);
                    } catch (IllegalStateException e) {
                        throw new Tool.Failure(String.valueOf(e.getMessage()));
                    }
                });
    }

    // --- helpers -------------------------------------------------------------------------------------------

    /** Every start index of {@code needle} in {@code text}, without overlaps. Pure. */
    static List<Integer> occurrences(String text, String needle) {
        List<Integer> out = new ArrayList<>();
        int from = 0;
        while (true) {
            int i = text.indexOf(needle, from);
            if (i < 0) {
                return out;
            }
            out.add(i);
            from = i + needle.length();
        }
    }

    /**
     * A hint for text that did not match: the line that matches {@code wanted}'s first line once whitespace is
     * ignored, or empty. Cheap models most often get the indentation wrong. Pure.
     */
    static String closest(String text, String wanted) {
        String first = wanted.strip().lines().findFirst().orElse("").strip();
        if (first.isEmpty()) {
            return "";
        }
        String key = first.replaceAll("\\s+", "");
        String[] lines = text.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].replaceAll("\\s+", "").equals(key)) {
                return " Line " + (i + 1) + " has the same text with other whitespace: \"" + lines[i].replace("\r", "")
                        + "\".";
            }
        }
        return "";
    }

    /** 1-based line of character {@code index}. Pure. */
    static int lineOf(String text, int index) {
        int line = 1;
        for (int i = 0; i < index && i < text.length(); i++) {
            if (text.charAt(i) == '\n') {
                line++;
            }
        }
        return line;
    }

    private static int lineCount(String text) {
        return Math.max(1, text.split("\n", -1).length);
    }

    private static String eol(String s, boolean crlf) {
        return crlf ? s.replace("\r\n", "\n").replace("\n", "\r\n") : s;
    }

    private static long version(Tool.Context ctx, Path file) {
        McpBridge b = ctx.bridge();
        try {
            return b == null ? -1 : b.diagnosticsVersion(file.toString());
        } catch (RuntimeException e) {
            return -1;
        }
    }

    /**
     * The file's errors and warnings once the language server has looked at the change: it is opened on its
     * server (a background tab), then the next diagnostics publish is waited for, up to
     * {@link #DIAGNOSTICS_WAIT_MILLIS}. Says so when there is no server or it did not answer in time.
     */
    static String diagnosticsAfter(Tool.Context ctx, Path file, long before) {
        McpBridge b = ctx.bridge();
        if (b == null) {
            return "";
        }
        try {
            if (b.openForLanguageServer(file.toString()) != null) {
                return "(No language server checks this file.)";
            }
            long deadline = System.nanoTime() + DIAGNOSTICS_WAIT_MILLIS * 1_000_000;
            boolean fresh = before < 0;
            while (!fresh && System.nanoTime() < deadline) {
                if (b.diagnosticsVersion(file.toString()) > before) {
                    fresh = true;
                    break;
                }
                Thread.sleep(50);
            }
            List<McpBridge.Diagnostic> found = new ArrayList<>();
            for (McpBridge.Diagnostic d : b.getDiagnostics(file.toString())) {
                String sev = d.severity().toUpperCase(Locale.ROOT);
                if (sev.equals("ERROR") || sev.equals("WARNING")) {
                    found.add(d);
                }
            }
            if (fresh) {
                int errors = 0;
                for (McpBridge.Diagnostic d : found) {
                    errors += d.severity().equalsIgnoreCase("ERROR") ? 1 : 0;
                }
                ctx.problems(errors, found.size() - errors);
            }
            if (found.isEmpty()) {
                return fresh ? "Diagnostics: no errors or warnings." : "(The language server has not reported yet.)";
            }
            StringBuilder sb =
                    new StringBuilder(fresh ? "Diagnostics now:\n" : "Diagnostics (may be from before the change):\n");
            for (McpBridge.Diagnostic d : found.subList(0, Math.min(found.size(), MAX_DIAGNOSTICS))) {
                sb.append(d.line())
                        .append(':')
                        .append(d.col())
                        .append(' ')
                        .append(d.severity().toLowerCase(Locale.ROOT))
                        .append(": ")
                        .append(d.message().strip())
                        .append('\n');
            }
            if (found.size() > MAX_DIAGNOSTICS) {
                sb.append("…(").append(found.size() - MAX_DIAGNOSTICS).append(" more)\n");
            }
            return sb.toString().strip();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "";
        } catch (RuntimeException e) {
            return "";
        }
    }
}
