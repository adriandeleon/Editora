package com.editora.ui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.editora.diff.BoundedDiff;
import com.editora.editor.git.GitHunk;
import com.github.difflib.patch.AbstractDelta;
import com.github.difflib.patch.Patch;

/**
 * The line arithmetic of reviewing agent changes, on texts with {@code \n} between lines (a final newline is a last,
 * empty line, so splitting and joining give the text back exactly). Pure; unit-tested.
 *
 * <p>The changes are a diff of the text you last reviewed (the baseline) against the text now. <b>Keep</b> one puts
 * its new lines into the baseline; <b>Undo</b> one puts its old lines back into the text. Both are
 * {@link #replaceLines}, on one side or the other.
 */
final class AgentHunks {

    private AgentHunks() {}

    /**
     * One change: lines {@code [oldStart, oldStart + oldLines.size())} of the baseline became lines
     * {@code [newStart, newStart + newLines.size())} of the text now.
     */
    record Hunk(int oldStart, List<String> oldLines, int newStart, List<String> newLines) {

        Hunk {
            oldLines = List.copyOf(oldLines);
            newLines = List.copyOf(newLines);
        }

        /** As the gutter and the change card take it: by line of the text now. */
        GitHunk toGitHunk() {
            return new GitHunk(newStart, newLines.size(), oldLines, newLines, false);
        }
    }

    /** A replacement of {@code [start, end)} by {@code text}. */
    record Edit(int start, int end, String text) {}

    /** The text's lines: split at each {@code \n}, an empty last line when it ends with one. */
    static List<String> lines(String text) {
        return Arrays.asList(text.split("\n", -1));
    }

    /** {@code \r\n} and lone {@code \r} as {@code \n}: a file read from disk, compared as a buffer holds it. */
    static String normalized(String text) {
        return text.indexOf('\r') < 0 ? text : text.replace("\r\n", "\n").replace('\r', '\n');
    }

    /** The changes from {@code baseline} to {@code now}, in order (a bounded Myers diff, coarser past its budget). */
    static List<Hunk> diff(String baseline, String now) {
        List<String> before = lines(normalized(baseline));
        List<String> after = lines(now);
        Patch<String> patch = BoundedDiff.orChangedMiddle(before, after);
        List<Hunk> out = new ArrayList<>();
        for (AbstractDelta<String> d : patch.getDeltas()) {
            out.add(new Hunk(
                    d.getSource().getPosition(),
                    d.getSource().getLines(),
                    d.getTarget().getPosition(),
                    d.getTarget().getLines()));
        }
        return out;
    }

    /** {@code text} with its lines {@code [start, start + count)} replaced by {@code with}. */
    static String replaceLines(String text, int start, int count, List<String> with) {
        List<String> lines = lines(text);
        int from = Math.clamp(start, 0, lines.size());
        int to = Math.clamp((long) start + count, from, lines.size());
        List<String> out = new ArrayList<>(lines.size() - (to - from) + with.size());
        out.addAll(lines.subList(0, from));
        out.addAll(with);
        out.addAll(lines.subList(to, lines.size()));
        if (out.isEmpty()) {
            return "";
        }
        return String.join("\n", out);
    }

    /** The baseline once {@code h} is kept: its old lines replaced by its new ones. */
    static String keep(String baseline, Hunk h) {
        return replaceLines(normalized(baseline), h.oldStart(), h.oldLines().size(), h.newLines());
    }

    /**
     * The smallest replacement that turns {@code text} into {@code wanted}: what differs between their common start
     * and their common end.
     */
    static Edit edit(String text, String wanted) {
        int max = Math.min(text.length(), wanted.length());
        int prefix = 0;
        while (prefix < max && text.charAt(prefix) == wanted.charAt(prefix)) {
            prefix++;
        }
        int suffix = 0;
        while (suffix < max - prefix
                && text.charAt(text.length() - 1 - suffix) == wanted.charAt(wanted.length() - 1 - suffix)) {
            suffix++;
        }
        return new Edit(prefix, text.length() - suffix, wanted.substring(prefix, wanted.length() - suffix));
    }

    /**
     * Whether {@code text}, whose first line is line {@code firstLine} of the document, still holds {@code h}'s new
     * lines where the hunk says (AGENTUI-5, AGENTUI-6). False when the hunk starts above the text or runs past its end
     * (a narrowed region that cuts it), or when typing since it was worked out moved or changed those lines.
     */
    static boolean holds(String text, int firstLine, Hunk h) {
        List<String> lines = lines(text);
        int start = h.newStart() - firstLine;
        int end = start + h.newLines().size();
        if (start < 0 || end > lines.size()) {
            return false;
        }
        return lines.subList(start, end).equals(h.newLines());
    }

    /**
     * The edit that undoes {@code h} in {@code text}, whose first line is line {@code firstLine} of the document (the
     * region of a narrowed buffer): the hunk's new lines replaced by its old ones.
     */
    static Edit undo(String text, int firstLine, Hunk h) {
        String wanted =
                replaceLines(text, h.newStart() - firstLine, h.newLines().size(), h.oldLines());
        return edit(text, wanted);
    }
}
