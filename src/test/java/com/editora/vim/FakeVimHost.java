package com.editora.vim;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * A {@link VimHost} over a string, standing in for the editor in the engine's tests. It types what insert mode leaves
 * to the editor (as RichTextFX would, without its typing assists), keeps an undo history of the engine's change spans,
 * and records the commands the engine runs.
 */
final class FakeVimHost implements VimHost {

    final VimTextBuffer buffer;
    int caret;
    int selectionStart = -1;
    int selectionEnd = -1;
    int[] carets = new int[0];
    final List<String> commands = new ArrayList<>();

    @Nullable
    String lastMessage;

    boolean lastMessageError;

    @Nullable
    Pattern highlight;

    boolean editable = true;
    String indentUnit = "    ";

    @Nullable
    String opened;

    private record Snapshot(String text, int caret) {}

    private final Deque<Snapshot> undo = new ArrayDeque<>();
    private final Deque<Snapshot> redo = new ArrayDeque<>();
    private int depth;
    private @Nullable Snapshot spanStart;

    FakeVimHost(String marked) {
        int at = marked.indexOf('|');
        this.buffer = new VimTextBuffer(at < 0 ? marked : marked.substring(0, at) + marked.substring(at + 1));
        this.caret = Math.max(at, 0);
    }

    /** The text with {@code |} at the caret. */
    String marked() {
        String text = buffer.toString();
        return text.substring(0, caret) + "|" + text.substring(caret);
    }

    @Override
    public VimBuffer buffer() {
        return buffer;
    }

    @Override
    public int caret() {
        return caret;
    }

    @Override
    public void setCaret(int offset) {
        caret = Math.clamp(offset, 0, buffer.length());
        selectionStart = selectionEnd = -1;
        carets = new int[0];
    }

    @Override
    public void setSelection(int start, int end, int caret) {
        selectionStart = start;
        selectionEnd = end;
        this.caret = caret;
    }

    @Override
    public void setBlockSelection(List<int[]> ranges, int caret) {
        selectionStart = ranges.getFirst()[0];
        selectionEnd = ranges.getLast()[1];
        this.caret = caret;
    }

    @Override
    public void setCarets(int[] offsets) {
        carets = offsets.clone();
        caret = offsets[0];
    }

    @Override
    public boolean editable() {
        return editable;
    }

    @Override
    public boolean run(String commandId) {
        commands.add(commandId);
        switch (commandId) {
            case "edit.undo" -> {
                if (!undo.isEmpty()) {
                    Snapshot s = undo.pop();
                    redo.push(new Snapshot(buffer.toString(), caret));
                    restore(s);
                }
            }
            case "edit.redo" -> {
                if (!redo.isEmpty()) {
                    Snapshot s = redo.pop();
                    undo.push(new Snapshot(buffer.toString(), caret));
                    restore(s);
                }
            }
            case "edit.collapseCarets" -> carets = new int[0];
            case "edit.indentRegion" -> {
                return false;
            }
            default -> {}
        }
        return true;
    }

    private void restore(Snapshot s) {
        String now = buffer.toString();
        buffer.replace(0, buffer.length(), s.text());
        int first = 0;
        while (first < now.length()
                && first < s.text().length()
                && now.charAt(first) == s.text().charAt(first)) {
            first++;
        }
        caret = Math.min(first, buffer.length());
    }

    @Override
    public Runnable beginChange() {
        if (depth++ == 0) {
            spanStart = new Snapshot(buffer.toString(), caret);
        }
        boolean[] closed = {false};
        return () -> {
            if (closed[0]) {
                return;
            }
            closed[0] = true;
            if (--depth == 0) {
                Snapshot start = spanStart;
                if (start != null && !start.text().equals(buffer.toString())) {
                    undo.push(start);
                    redo.clear();
                }
                spanStart = null;
            }
        };
    }

    int undoDepth() {
        return undo.size();
    }

    private String clipboard = "";

    @Override
    public String clipboard() {
        return clipboard;
    }

    @Override
    public void setClipboard(String text) {
        clipboard = text;
    }

    @Override
    public int firstVisibleLine() {
        return 0;
    }

    @Override
    public int lastVisibleLine() {
        return Math.min(buffer.lineCount() - 1, 19);
    }

    @Override
    public void scrollTo(int line, Scroll where) {}

    @Override
    public void scrollBy(int lines) {}

    @Override
    public int tabWidth() {
        return 4;
    }

    @Override
    public String indentUnit() {
        return indentUnit;
    }

    @Override
    public void openLine(boolean below) {
        int line = buffer.lineOf(caret);
        String indent = VimEdits.indentOf(buffer.line(line));
        if (below) {
            int end = buffer.lineEnd(line);
            buffer.replace(end, end, "\n" + indent);
            caret = end + 1 + indent.length();
        } else {
            int start = buffer.lineStart(line);
            buffer.replace(start, start, indent + "\n");
            caret = start + indent.length();
        }
    }

    @Override
    public void message(String key, boolean error, Object... args) {
        lastMessage = key;
        lastMessageError = error;
    }

    @Override
    public void highlight(@Nullable Pattern pattern) {
        highlight = pattern;
    }

    @Override
    public void recordJump(int offset) {}

    @Override
    public void stateChanged() {}

    final List<String> windows = new ArrayList<>();
    final List<List<String[]>> picks = new ArrayList<>();
    /** The row a {@link #pick} chooses, or -1 to choose none. */
    int pickRow = -1;
    /** Whether {@link #window} can do what it is asked. */
    boolean windowsWork = true;

    @Override
    public boolean window(String key) {
        windows.add(key);
        return windowsWork;
    }

    @Override
    public void pick(String titleKey, List<String[]> rows, java.util.function.IntConsumer chosen) {
        picks.add(rows);
        if (pickRow >= 0) {
            chosen.accept(pickRow);
        }
    }

    final List<Runnable> timers = new ArrayList<>();
    final java.util.Map<String, String> files = new java.util.HashMap<>();

    @Override
    public void later(int millis, Runnable action) {
        timers.add(action);
    }

    /** Lets every pending timeout run, as if a second went by. */
    void fireTimers() {
        List<Runnable> due = new ArrayList<>(timers);
        timers.clear();
        due.forEach(Runnable::run);
    }

    @Override
    public @Nullable String readFile(String path) {
        return files.get(path);
    }

    /** The file this buffer is, for {@code expand('%')}; null for an unsaved buffer. */
    @Nullable
    String fileName;

    @Override
    public @Nullable String fileName() {
        return fileName;
    }

    /** Whether {@link #open} finds the file. */
    boolean opens = true;

    @Override
    public boolean open(String path) {
        opened = path;
        return opens;
    }

    /** Types {@code key} as the editor does in insert mode: at every caret when there are several. */
    void editorTypes(String key) {
        if (carets.length > 1) {
            int shift = 0;
            int[] moved = new int[carets.length];
            for (int i = 0; i < carets.length; i++) {
                int at = carets[i] + shift;
                buffer.replace(at, at, key);
                shift += key.length();
                moved[i] = at + key.length();
            }
            carets = moved;
            caret = moved[0];
            return;
        }
        switch (key) {
            case VimKeys.CR -> {
                // Editora's Enter keeps the line's indentation, as Vim's autoindent does.
                String indent = VimEdits.indentOf(buffer.line(buffer.lineOf(caret)));
                buffer.replace(caret, caret, "\n" + indent);
                caret += 1 + indent.length();
            }
            case VimKeys.BS -> {
                if (caret > 0) {
                    buffer.replace(caret - 1, caret, "");
                    caret--;
                }
            }
            case VimKeys.TAB -> {
                // Spaces to the next tab stop, as Editora's Tab does with spaces for indentation.
                int line = buffer.lineOf(caret);
                int col = Motions.displayCol(buffer.line(line), caret - buffer.lineStart(line), 4);
                String spaces = " ".repeat(4 - col % 4);
                buffer.replace(caret, caret, spaces);
                caret += spaces.length();
            }
            case VimKeys.LEFT -> caret = Math.max(0, caret - 1);
            case VimKeys.RIGHT -> caret = Math.min(buffer.length(), caret + 1);
            default -> {
                buffer.replace(caret, caret, key);
                caret += key.length();
            }
        }
    }
}
