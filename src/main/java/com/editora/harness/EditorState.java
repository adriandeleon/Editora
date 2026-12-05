package com.editora.harness;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.editora.mcp.McpBridge;
import org.jspecify.annotations.Nullable;

/**
 * What the user is looking at when they send a prompt: the active file, the caret and the symbol around it, the
 * selection, the open files and a paused debugger frame. It goes in front of each prompt as a short block (no file
 * bodies) so "this" and "here" resolve without the user pasting anything. Rendering is pure and unit-tested;
 * {@link #capture} reads it from a window through {@link McpBridge}.
 */
public record EditorState(
        @Nullable String activeFile,
        int caretLine,
        int caretColumn,
        @Nullable String enclosingSymbol,
        int selectionStartLine,
        int selectionEndLine,
        String selectedText,
        List<String> openFiles,
        @Nullable String pausedFrame) {

    /** No editor state (the agent outside a window, or a capture that failed). */
    public static final EditorState NONE = new EditorState(null, 0, 0, null, 0, 0, "", List.of(), null);

    /** Selected text past this many characters is cut, with a note: the agent can read the file. */
    static final int MAX_SELECTION_CHARS = 4_000;

    /** At most this many open files are listed. */
    static final int MAX_OPEN_FILES = 20;

    public boolean isEmpty() {
        return activeFile == null && openFiles.isEmpty() && pausedFrame == null;
    }

    /** The block put in front of a prompt; empty when there is nothing to say. */
    public String render() {
        if (isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder("<editor_state>\n");
        if (activeFile != null) {
            sb.append("Active file: ").append(activeFile);
            if (caretLine > 0) {
                sb.append(", caret at line ")
                        .append(caretLine)
                        .append(", column ")
                        .append(caretColumn);
            }
            if (enclosingSymbol != null && !enclosingSymbol.isBlank()) {
                sb.append(", inside ").append(enclosingSymbol);
            }
            sb.append('\n');
        }
        if (!selectedText.isEmpty()) {
            String text = selectedText.length() > MAX_SELECTION_CHARS
                    ? selectedText.substring(0, MAX_SELECTION_CHARS) + "\n…(selection cut; read the file for the rest)"
                    : selectedText;
            sb.append("Selection (lines ")
                    .append(selectionStartLine)
                    .append('–')
                    .append(selectionEndLine)
                    .append("):\n```\n")
                    .append(text)
                    .append("\n```\n");
        }
        if (!openFiles.isEmpty()) {
            List<String> shown = openFiles.size() > MAX_OPEN_FILES ? openFiles.subList(0, MAX_OPEN_FILES) : openFiles;
            sb.append("Open files: ").append(String.join(", ", shown));
            if (openFiles.size() > shown.size()) {
                sb.append(" (and ").append(openFiles.size() - shown.size()).append(" more)");
            }
            sb.append('\n');
        }
        if (pausedFrame != null) {
            sb.append("Debugger: paused in ").append(pausedFrame).append('\n');
        }
        return sb.append("</editor_state>").toString();
    }

    /**
     * Reads the state of {@code bridge}'s window, with paths shown relative to {@code root} when inside it. Never
     * throws: a part that cannot be read is left out (the debugger may be absent, a language server not ready).
     */
    public static EditorState capture(McpBridge bridge, @Nullable Path root) {
        String active = null;
        int line = 0;
        int col = 0;
        int selStart = 0;
        int selEnd = 0;
        String selected = "";
        String symbol = null;
        try {
            McpBridge.Selection s = bridge.getSelection();
            if (s != null) {
                active = s.path() == null ? s.title() : relative(root, s.path());
                line = s.caretLine();
                col = s.caretCol();
                selected = s.selectedText();
                selStart = s.selStartLine();
                selEnd = s.selEndLine();
                if (s.path() != null) {
                    symbol = enclosing(bridge.documentSymbols(s.path()), line);
                }
            }
        } catch (RuntimeException ignored) {
            // no active buffer, or its outline is not ready
        }
        List<String> open = new ArrayList<>();
        try {
            for (McpBridge.OpenFile f : bridge.listOpenFiles()) {
                open.add((f.path() == null ? f.title() : relative(root, f.path())) + (f.dirty() ? " (unsaved)" : ""));
            }
        } catch (RuntimeException ignored) {
            // leave the list out
        }
        String frame = null;
        try {
            McpBridge.DebugState d = bridge.debugState();
            if (d.state().equalsIgnoreCase("SUSPENDED") && !d.frames().isEmpty()) {
                McpBridge.Frame f = d.frames().get(0);
                for (McpBridge.Frame candidate : d.frames()) {
                    if (candidate.id() == d.selectedFrame()) {
                        f = candidate;
                    }
                }
                frame = f.name() + " (" + relative(root, f.path()) + ":" + f.line() + ")";
            }
        } catch (RuntimeException ignored) {
            // no debugger in this window
        }
        return new EditorState(active, line, col, symbol, selStart, selEnd, selected, List.copyOf(open), frame);
    }

    /**
     * The innermost symbol whose lines hold {@code line}, as "kind name" chained from the outside in
     * ("method bar in class Foo"). Null when none does.
     */
    static @Nullable String enclosing(List<McpBridge.Symbol> symbols, int line) {
        List<String> chain = new ArrayList<>();
        List<McpBridge.Symbol> level = symbols;
        boolean found = true;
        while (found) {
            found = false;
            for (McpBridge.Symbol s : level) {
                if (s.line() <= line && line <= s.endLine()) {
                    chain.add(
                            0,
                            (s.kind().isBlank() ? "" : s.kind().toLowerCase(java.util.Locale.ROOT) + " ") + s.name());
                    level = s.children();
                    found = true;
                    break;
                }
            }
        }
        return chain.isEmpty() ? null : String.join(" in ", chain);
    }

    private static String relative(@Nullable Path root, String path) {
        if (root == null) {
            return path;
        }
        try {
            Path p = Path.of(path);
            return p.startsWith(root) ? root.relativize(p).toString().replace('\\', '/') : path;
        } catch (RuntimeException e) {
            return path;
        }
    }
}
