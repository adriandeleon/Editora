package com.editora.editor;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

import com.editora.editor.fold.FoldManager;
import com.editora.editor.git.GitHunk;
import org.jspecify.annotations.Nullable;

/**
 * One buffer's agent changes not reviewed yet: where an agent's edits differ from the text you last reviewed, as
 * {@link GitHunk}s by <em>document</em> line (the window works them out against the whole document and sets them
 * here). The gutter's agent slot is reserved while there are any; each changed line gets an amber stripe, a pure
 * deletion a wedge on the line below it. While the buffer is narrowed, an area line is the document line minus the
 * lines hidden above the region. FX thread only.
 */
final class BufferAgentChanges {

    static final String CHANGED = "agent-change";
    static final String DELETED = "agent-change-deleted";

    private final EditorBuffer b;
    private List<GitHunk> hunks = List.of();
    /** {@code {line, count, kind}} per hunk, in document lines, for the minimap and the navigation. */
    private int[] marks = new int[0];

    private String tooltip = "";
    private IntConsumer onClick = line -> {};

    BufferAgentChanges(EditorBuffer b) {
        this.b = b;
    }

    void attach(FoldManager folds) {
        folds.setAgentHook(
                this::shown,
                this::classAt,
                line -> classAt(line) == null ? null : tooltip,
                line -> onClick.accept(line));
        b.minimap.setAgentMarks(this::areaMarks);
    }

    /** Whether the slot shows: there are changes, and the file is not one the gutter keeps minimal. */
    boolean shown() {
        return !hunks.isEmpty() && !b.largeFile;
    }

    /** Sets the changes ({@code null} or empty: none, and no slot) and the tooltip their marks share. */
    void set(@Nullable List<GitHunk> changes, String tip) {
        List<GitHunk> now = changes == null ? List.of() : List.copyOf(changes);
        if (now.equals(hunks) && tip.equals(tooltip)) {
            return;
        }
        hunks = now;
        tooltip = tip;
        int[] m = new int[now.size() * 3];
        for (int i = 0; i < now.size(); i++) {
            GitHunk h = now.get(i);
            m[i * 3] = h.line();
            m[i * 3 + 1] = h.markerCount();
            m[i * 3 + 2] = h.kind().ordinal();
        }
        marks = m;
        b.minimap.agentMarksChanged();
        b.refreshGutter();
    }

    /** The marks by area line (the minimap draws the region shown while narrowed). */
    private int[] areaMarks() {
        int first = b.narrowFirstLine();
        if (first == 0) {
            return marks;
        }
        int[] out = marks.clone();
        for (int i = 0; i < out.length; i += 3) {
            out[i] -= first;
        }
        return out;
    }

    List<GitHunk> hunks() {
        return hunks;
    }

    void setOnClick(IntConsumer handler) {
        onClick = handler == null ? line -> {} : handler;
    }

    /** The document line of area {@code line}. */
    private int docLine(int line) {
        return line + b.narrowFirstLine();
    }

    /** The mark on area {@code line}: {@link #CHANGED}, {@link #DELETED} or {@code null}. */
    @Nullable
    String classAt(int line) {
        GitHunk h = hunkAt(line);
        if (h == null) {
            return null;
        }
        return h.kind() == GitHunk.Kind.DELETED ? DELETED : CHANGED;
    }

    /** The change marked on area {@code line}, or {@code null}. */
    @Nullable
    GitHunk hunkAt(int line) {
        int doc = docLine(line);
        int lastLine = Math.max(0, b.area.getParagraphs().size() - 1 + b.narrowFirstLine());
        for (GitHunk h : hunks) {
            int start = Math.min(h.line(), lastLine); // a deletion at the very end is marked on the last line
            if (doc >= start && doc < start + h.markerCount()) {
                return h;
            }
        }
        return null;
    }

    /**
     * The area line of the first change after (or before, {@code forward} false) area {@code line}, wrapping round;
     * -1 when there is none in the region shown.
     */
    int step(int line, boolean forward) {
        List<Integer> starts = new ArrayList<>();
        int first = b.narrowFirstLine();
        int lines = b.area.getParagraphs().size();
        for (GitHunk h : hunks) {
            int at = Math.min(h.line(), first + lines - 1) - first;
            if (at >= 0 && at < lines) {
                starts.add(at);
            }
        }
        if (starts.isEmpty()) {
            return -1;
        }
        if (forward) {
            for (int s : starts) {
                if (s > line) {
                    return s;
                }
            }
            return starts.get(0);
        }
        for (int i = starts.size() - 1; i >= 0; i--) {
            if (starts.get(i) < line) {
                return starts.get(i);
            }
        }
        return starts.get(starts.size() - 1);
    }

    /** The index (0-based) of {@code h} among the changes, and how many there are, for "change 2 of 5". */
    int indexOf(GitHunk h) {
        return hunks.indexOf(h);
    }
}
