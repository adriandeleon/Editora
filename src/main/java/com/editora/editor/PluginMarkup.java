package com.editora.editor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

/**
 * What plugins' decorators draw on a buffer beside its text colours: washes behind ranges, notes inline and marks in
 * the gutter, and problems, all decorators' answers together (the {@code ui} layer joins them). Line-anchored and immutable: an edit
 * gives a new set through {@link #edited}, so what is drawn follows the text until the decorators answer again.
 *
 * <p>Tints and icons are names here ({@code accent}, {@code warning}, {@code flag}…): the editor turns them into the
 * theme's colours and its shapes, and never sees the plugin API.
 *
 * @param washes ranges washed behind the text
 * @param notes inline notes, by 0-based line
 * @param marks the gutter mark of each 0-based line (one per line)
 * @param problems problems, shown with the language server's (the {@code ui} layer joins them)
 */
public record PluginMarkup(
        List<Wash> washes,
        Map<Integer, List<Note>> notes,
        Map<Integer, Mark> marks,
        List<com.editora.text.LspDiagnostic> problems) {

    public static final PluginMarkup NONE = new PluginMarkup(List.of(), Map.of(), Map.of(), List.of());

    public PluginMarkup {
        washes = List.copyOf(washes);
        notes = Map.copyOf(notes);
        marks = Map.copyOf(marks);
        problems = List.copyOf(problems);
    }

    public boolean isEmpty() {
        return washes.isEmpty() && notes.isEmpty() && marks.isEmpty() && problems.isEmpty();
    }

    /** A range {@code [start, end)} washed in {@code tint}, 0-based lines and columns. */
    public record Wash(int startLine, int startCol, int endLine, int endCol, String tint) {}

    /**
     * A note drawn on {@code line} before column {@code col}, or after the line's end ({@code col} -1).
     *
     * @param owner the decorator that drew it, told when it is clicked
     * @param key what the decorator is told on a click; null: not clickable
     */
    public record Note(
            int line,
            int col,
            String text,
            String tint,
            @Nullable String tooltip,
            String owner,
            @Nullable String key) {}

    /**
     * A gutter mark on {@code line}.
     *
     * @param icon the shape: {@code dot}, {@code bar}, {@code arrow}, {@code check}, {@code cross}, {@code flag},
     *     {@code star} or {@code diamond}
     * @param owner the decorator that drew it, told when it is clicked
     * @param key what the decorator is told on a click; null: not clickable
     */
    public record Mark(
            int line,
            String icon,
            String tint,
            @Nullable String tooltip,
            String owner,
            @Nullable String key) {}

    /** Told when a clickable note or mark is clicked: its owner, its key, and its line as the text is now. */
    @FunctionalInterface
    public interface ClickHandler {
        void clicked(String owner, String key, int line);
    }

    /**
     * This markup after one edit that replaced {@code removedLines} line breaks with {@code insertedLines} of them,
     * starting on {@code line} (0-based), or this same object when nothing moves or goes. What lies wholly above the
     * edit stays; what lies wholly below moves with its lines; washes and notes on the lines the edit touched are
     * dropped, so nothing is drawn on text that shifted under it (the next answer draws them again). A gutter mark on
     * the edit's first line stays (its line is still there); one on a line the edit removed goes. Pure.
     */
    public PluginMarkup edited(int line, int removedLines, int insertedLines) {
        if (isEmpty()) {
            return this;
        }
        int lastTouched = line + removedLines; // the old lines the edit reached
        int delta = insertedLines - removedLines;
        boolean changed = false;
        List<Wash> w = new ArrayList<>(washes.size());
        for (Wash x : washes) {
            if (x.endLine() < line || (x.endLine() == line && x.endCol() == 0 && x.endLine() > x.startLine())) {
                w.add(x); // above the edit (or ending at the very start of its line)
            } else if (x.startLine() > lastTouched) {
                w.add(
                        delta == 0
                                ? x
                                : new Wash(
                                        x.startLine() + delta,
                                        x.startCol(),
                                        x.endLine() + delta,
                                        x.endCol(),
                                        x.tint()));
                changed |= delta != 0;
            } else {
                changed = true; // on the edited lines: dropped
            }
        }
        Map<Integer, List<Note>> n = new HashMap<>();
        for (Map.Entry<Integer, List<Note>> e : notes.entrySet()) {
            int at = e.getKey();
            if (at < line) {
                n.put(at, e.getValue());
            } else if (at > lastTouched) {
                if (delta == 0) {
                    n.put(at, e.getValue());
                } else {
                    changed = true;
                    List<Note> moved = new ArrayList<>(e.getValue().size());
                    for (Note x : e.getValue()) {
                        moved.add(new Note(at + delta, x.col(), x.text(), x.tint(), x.tooltip(), x.owner(), x.key()));
                    }
                    n.put(at + delta, moved);
                }
            } else {
                changed = true;
            }
        }
        Map<Integer, Mark> m = new HashMap<>();
        for (Map.Entry<Integer, Mark> e : marks.entrySet()) {
            int at = e.getKey();
            Mark x = e.getValue();
            if (at <= line) {
                m.put(at, x);
            } else if (at > lastTouched) {
                if (delta == 0) {
                    m.put(at, x);
                } else {
                    changed = true;
                    m.put(at + delta, new Mark(at + delta, x.icon(), x.tint(), x.tooltip(), x.owner(), x.key()));
                }
            } else {
                changed = true; // its line was removed
            }
        }
        List<com.editora.text.LspDiagnostic> p = new ArrayList<>(problems.size());
        for (com.editora.text.LspDiagnostic d : problems) {
            if (d.endLine() < line) {
                p.add(d);
            } else if (d.startLine() > lastTouched) {
                p.add(delta == 0 ? d : d.shifted(delta));
                changed |= delta != 0;
            } else {
                changed = true;
            }
        }
        return changed ? new PluginMarkup(w, n, m, p) : this;
    }
}
