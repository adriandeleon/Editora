package com.editora.agent;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.editora.diff.BoundedDiff;
import com.github.difflib.patch.AbstractDelta;
import com.github.difflib.patch.Patch;
import org.jspecify.annotations.Nullable;

/**
 * What a change to one file looks like in the Agent panel: how many lines it adds and removes, and its first changed
 * lines, each marked. Worked out when the agent's {@code diff} block is read, off the JavaFX thread, so the panel
 * only lays out lines. Pure.
 *
 * @param path the file
 * @param created whether the file is new (the agent sent no old text)
 * @param added lines added
 * @param removed lines removed
 * @param lines the first {@link #MAX_LINES} lines of the change, in order
 * @param more how many changed lines are past them
 */
public record DiffPreview(String path, boolean created, int added, int removed, List<Line> lines, int more) {

    /** Most lines a preview shows. */
    public static final int MAX_LINES = 40;

    /**
     * Past this many characters a side is not diffed: the counts are a coarse changed-middle and no lines are
     * shown (a generated file, a minified bundle).
     */
    static final int MAX_DIFF_CHARS = 1_000_000;

    /** Longest line a preview keeps; the rest is cut with "…". */
    static final int MAX_LINE_CHARS = 300;

    /** One line of a preview: {@code kind} is {@code '+'} added, {@code '-'} removed, {@code '@'} a hunk's start. */
    public record Line(char kind, String text, int number) {}

    /** The preview of {@code path} going from {@code oldText} (null: a new file) to {@code newText}. */
    public static DiffPreview of(String path, @Nullable String oldText, String newText) {
        boolean created = oldText == null;
        String old = oldText == null ? "" : oldText;
        List<String> before = lines(old);
        List<String> after = lines(newText);
        boolean small = old.length() <= MAX_DIFF_CHARS && newText.length() <= MAX_DIFF_CHARS;
        Patch<String> patch =
                small ? BoundedDiff.orChangedMiddle(before, after) : BoundedDiff.changedMiddle(before, after);
        int added = 0;
        int removed = 0;
        int more = 0;
        List<Line> shown = new ArrayList<>();
        for (AbstractDelta<String> delta : patch.getDeltas()) {
            List<String> gone = delta.getSource().getLines();
            List<String> come = delta.getTarget().getLines();
            removed += gone.size();
            added += come.size();
            if (!small) {
                continue;
            }
            int number = delta.getTarget().getPosition() + 1;
            if (shown.size() < MAX_LINES && !created) {
                shown.add(new Line('@', "", number));
            }
            int oldLine = delta.getSource().getPosition() + 1;
            for (String l : gone) {
                if (shown.size() < MAX_LINES) {
                    shown.add(new Line('-', cut(l), oldLine));
                } else {
                    more++;
                }
                oldLine++;
            }
            for (String l : come) {
                if (shown.size() < MAX_LINES) {
                    shown.add(new Line('+', cut(l), number));
                } else {
                    more++;
                }
                number++;
            }
        }
        return new DiffPreview(path, created, added, removed, List.copyOf(shown), more);
    }

    /** A text's lines, without their line ends; an empty text has none, a final newline ends the last. */
    static List<String> lines(String text) {
        if (text.isEmpty()) {
            return List.of();
        }
        String[] split = text.split("\r?\n", -1);
        int n = split.length;
        if (split[n - 1].isEmpty()) {
            n--; // the newline that ends the last line starts no line of its own
        }
        return Arrays.asList(split).subList(0, n);
    }

    private static String cut(String line) {
        return line.length() <= MAX_LINE_CHARS ? line : line.substring(0, MAX_LINE_CHARS) + "…";
    }
}
