package com.editora.editor;

import java.util.Map;

import com.editora.editor.fold.FoldManager;
import org.jspecify.annotations.Nullable;

/**
 * One buffer's coverage marks, by line of the file on disk: the window gives each counted line a CSS class
 * ({@code coverage-covered}, {@code coverage-partial}, {@code coverage-missed}). They are looked up through the same
 * disk-line map that carries the Git change bars through unsaved edits, so an inserted line shifts the marks below
 * it, and a line typed since has none. FX thread only.
 */
final class BufferCoverage {

    static final String COVERED = "coverage-covered";

    private final EditorBuffer b;
    /** Disk line (0-based) → mark class; {@code null} when no report speaks of the file. */
    private @Nullable Map<Integer, String> marks;
    /** Mark class → its tooltip. */
    private Map<String, String> tips = Map.of();

    private boolean stale;

    BufferCoverage(EditorBuffer b) {
        this.b = b;
    }

    void attach(FoldManager folds) {
        folds.setCoverageHook(this::shown, this::classAt, this::tooltipAt, () -> stale);
        b.gitLines.setAlsoFollowed(this::shown);
    }

    boolean shown() {
        return marks != null && !b.largeFile;
    }

    /** The mark on area {@code line}, or {@code null}. */
    @Nullable
    String classAt(int line) {
        Map<Integer, String> m = marks;
        if (m == null) {
            return null;
        }
        int disk = b.gitLines.diskLineAt(line);
        return disk < 0 ? null : m.get(disk);
    }

    private @Nullable String tooltipAt(int line) {
        String cls = classAt(line);
        return cls == null ? null : tips.get(cls);
    }

    /** Sets the marks ({@code null}: none, and no slot); rebuilds the gutter when anything changed. */
    void set(@Nullable Map<Integer, String> marks, Map<String, String> tips, boolean stale) {
        if (java.util.Objects.equals(this.marks, marks) && this.stale == stale && this.tips.equals(tips)) {
            return;
        }
        this.marks = marks == null ? null : Map.copyOf(marks);
        this.tips = Map.copyOf(tips);
        this.stale = stale;
        b.refreshGutter();
    }

    /**
     * The first area line after {@code from} whose mark is not {@link #COVERED} (missed or partial), wrapping round
     * to the top; -1 when there is none.
     */
    int nextUncovered(int from) {
        if (marks == null) {
            return -1;
        }
        int lines = b.area.getParagraphs().size();
        for (int i = 1; i <= lines; i++) {
            int line = (from + i) % lines;
            String cls = classAt(line);
            if (cls != null && !cls.equals(COVERED)) {
                return line;
            }
        }
        return -1;
    }
}
