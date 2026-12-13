package com.editora.ui;

import java.util.ArrayList;
import java.util.List;

import com.editora.diff.BoundedDiff;
import com.editora.editops.LineEndings;
import com.editora.git.GitChanges;
import com.github.difflib.patch.AbstractDelta;
import com.github.difflib.patch.Patch;
import org.jspecify.annotations.Nullable;

/**
 * The hunks of a change to one file, and what Keep and Undo of one hunk make of the file's text (the ADE's Diff pane,
 * docs/ade-side-panes.md). Texts are compared with their line ends as {@code \n}; a text's lines keep their own
 * {@code \n}, so a last line with no line end is told from one with. Pure.
 */
final class AdeHunks {

    private AdeHunks() {}

    /**
     * One hunk: at line {@code oldStart} of the old text (0-based) its {@code oldLines} became {@code newLines} at
     * line {@code newStart} of the new text. A hunk from Git also holds the context lines around the change, on both
     * sides alike.
     */
    record Hunk(int oldStart, List<String> oldLines, int newStart, List<String> newLines, boolean whole) {
        Hunk {
            oldLines = List.copyOf(oldLines);
            newLines = List.copyOf(newLines);
        }

        /** A hunk with no {@link #whole} claim: Git's, whose lines are found by their place alone. */
        Hunk(int oldStart, List<String> oldLines, int newStart, List<String> newLines) {
            this(oldStart, oldLines, newStart, newLines, false);
        }

        /** The 1-based line of the new text the hunk shows first: its first changed line, at least 1. */
        int firstLine() {
            int common = 0;
            while (common < oldLines.size()
                    && common < newLines.size()
                    && oldLines.get(common).equals(newLines.get(common))) {
                common++;
            }
            return Math.max(1, newStart + common + 1);
        }

        /** Lines the hunk adds and removes, its context left out. */
        int added() {
            return newLines.size() - common();
        }

        int removed() {
            return oldLines.size() - common();
        }

        /** How many lines the two sides share (the context at the hunk's two ends). */
        private int common() {
            int head = 0;
            int max = Math.min(oldLines.size(), newLines.size());
            while (head < max && oldLines.get(head).equals(newLines.get(head))) {
                head++;
            }
            int tail = 0;
            while (tail < max - head
                    && oldLines.get(oldLines.size() - 1 - tail).equals(newLines.get(newLines.size() - 1 - tail))) {
                tail++;
            }
            return head + tail;
        }
    }

    /** Unchanged lines a hunk from {@link #hunks(String, String)} keeps on each side of its change, as Git's do. */
    static final int CONTEXT = 3;

    /**
     * The hunks from {@code before} (null: the file did not exist) to {@code now}, in order. Each keeps up to
     * {@link #CONTEXT} unchanged lines on each side (never another hunk's changed lines), so its Undo or Keep finds the
     * change by its neighbours as well as its place: a pure deletion, or a one-line change such as a lone
     * {@code "}"}, would otherwise match wherever the file now has the same lines (ADE review round 2, D1). A hunk with
     * no unchanged line on either side holds the whole text and says so ({@link Hunk#whole}).
     */
    static List<Hunk> hunks(@Nullable String before, String now) {
        List<String> old = lines(before == null ? "" : before);
        List<String> next = lines(now);
        Patch<String> patch = BoundedDiff.orChangedMiddle(old, next);
        List<AbstractDelta<String>> deltas = patch.getDeltas();
        List<Hunk> out = new ArrayList<>();
        for (int i = 0; i < deltas.size(); i++) {
            AbstractDelta<String> d = deltas.get(i);
            int oldAt = d.getSource().getPosition();
            int oldEnd = oldAt + d.getSource().size();
            int newAt = d.getTarget().getPosition();
            int newEnd = newAt + d.getTarget().size();
            int gapBefore = i == 0 ? oldAt : oldAt - end(deltas.get(i - 1));
            int gapAfter =
                    (i + 1 < deltas.size() ? deltas.get(i + 1).getSource().getPosition() : old.size()) - oldEnd;
            int lead = Math.min(CONTEXT, gapBefore);
            int trail = Math.min(CONTEXT, gapAfter);
            out.add(new Hunk(
                    oldAt - lead,
                    old.subList(oldAt - lead, oldEnd + trail),
                    newAt - lead,
                    next.subList(newAt - lead, newEnd + trail),
                    lead == 0 && trail == 0));
        }
        return out;
    }

    /** The old-text line just past {@code d}'s change. */
    private static int end(AbstractDelta<String> d) {
        return d.getSource().getPosition() + d.getSource().size();
    }

    /** {@code file}'s hunks as Git gave them: each hunk with its context, numbered as Git numbered it. */
    static List<Hunk> hunks(GitChanges.FileDiff file) {
        List<Hunk> out = new ArrayList<>();
        List<GitChanges.Line> lines = file.lines();
        for (int h = 0; h < file.hunks().size(); h++) {
            int at = file.hunks().get(h);
            int end = h + 1 < file.hunks().size() ? file.hunks().get(h + 1) : lines.size();
            GitChanges.Line head = lines.get(at);
            List<String> old = new ArrayList<>();
            List<String> next = new ArrayList<>();
            boolean noEnd = false;
            for (int i = at + 1; i < end; i++) {
                GitChanges.Line line = lines.get(i);
                switch (line.kind()) {
                    case CONTEXT -> {
                        old.add(line.text() + "\n");
                        next.add(line.text() + "\n");
                    }
                    case REMOVED -> old.add(line.text() + "\n");
                    case ADDED -> next.add(line.text() + "\n");
                    case NOTE -> noEnd = true;
                    case HUNK -> {}
                }
            }
            if (noEnd) {
                continue; // "\ No newline at end of file": which side lacks it is not kept; such a hunk is shown only
            }
            int oldStart = Math.max(0, head.oldLine() - (old.isEmpty() ? 0 : 1));
            int newStart = Math.max(0, head.newLine() - (next.isEmpty() ? 0 : 1));
            out.add(new Hunk(oldStart, old, newStart, next));
        }
        return out;
    }

    /**
     * Undo of {@code hunk}: {@code now} with the hunk's new lines put back to its old ones; null when {@code now} no
     * longer has the new lines where the hunk says (the file changed since the hunk was worked out).
     */
    static @Nullable String revert(String now, Hunk hunk) {
        return swap(now, hunk.newStart(), hunk.newLines(), hunk.oldLines(), hunk.whole());
    }

    /**
     * Keep of {@code hunk}: {@code base} (the text the change is compared with) with the hunk taken into it; null when
     * {@code base} no longer has the hunk's old lines where the hunk says.
     */
    static @Nullable String apply(@Nullable String base, Hunk hunk) {
        return swap(base == null ? "" : base, hunk.oldStart(), hunk.oldLines(), hunk.newLines(), hunk.whole());
    }

    /**
     * Keep of a whole file (ADE UI/UX review 2026-12-11, W23): {@code base} with every one of {@code hunks} taken into
     * it, the last first so the places of the ones before it hold; null when {@code base} no longer has one of them.
     */
    static @Nullable String applyAll(@Nullable String base, List<Hunk> hunks) {
        String text = base == null ? "" : base;
        List<Hunk> lastFirst = new ArrayList<>(hunks);
        lastFirst.sort(java.util.Comparator.comparingInt(Hunk::oldStart).reversed());
        for (Hunk h : lastFirst) {
            String next = apply(text, h);
            if (next == null) {
                return null;
            }
            text = next;
        }
        return text;
    }

    /**
     * Undo of a whole file (W23): {@code now} with every one of {@code hunks} put back, the last first so the places of
     * the ones before it hold; null when {@code now} no longer has one of them.
     */
    static @Nullable String revertAll(String now, List<Hunk> hunks) {
        String text = now;
        List<Hunk> lastFirst = new ArrayList<>(hunks);
        lastFirst.sort(java.util.Comparator.comparingInt(Hunk::newStart).reversed());
        for (Hunk h : lastFirst) {
            String next = revert(text, h);
            if (next == null) {
                return null;
            }
            text = next;
        }
        return text;
    }

    /**
     * {@code text} with {@code expected} at line {@code at} replaced by {@code replacement}; null when it does not have
     * {@code expected} there, or (for a {@code whole} hunk) when it has anything else besides.
     */
    private static @Nullable String swap(
            String text, int at, List<String> expected, List<String> replacement, boolean whole) {
        List<String> lines = lines(text);
        if (at < 0 || at + expected.size() > lines.size()) {
            return null;
        }
        if (whole && lines.size() != expected.size()) {
            return null; // the hunk was the whole text: lines added around it since are not its to move
        }
        if (!lines.subList(at, at + expected.size()).equals(expected)) {
            return null;
        }
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < at; i++) {
            out.append(lines.get(i));
        }
        replacement.forEach(out::append);
        for (int i = at + expected.size(); i < lines.size(); i++) {
            out.append(lines.get(i));
        }
        return out.toString();
    }

    /** {@code text}'s lines, each with its {@code \n} (the last one may have none); line ends as {@code \n}. */
    static List<String> lines(String text) {
        String lf = LineEndings.toLf(text);
        List<String> out = new ArrayList<>();
        int start = 0;
        for (int i = 0; i < lf.length(); i++) {
            if (lf.charAt(i) == '\n') {
                out.add(lf.substring(start, i + 1));
                start = i + 1;
            }
        }
        if (start < lf.length()) {
            out.add(lf.substring(start));
        }
        return out;
    }
}
