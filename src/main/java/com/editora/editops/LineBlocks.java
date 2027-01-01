package com.editora.editops;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * The commands that act on whole lines, at several carets. Each caret (or selection) stands for the lines it
 * touches; carets whose lines meet are one {@link Block}, acted on once, so a line is never deleted, moved or
 * indented twice and none that only the second of two carets touches is left out.
 *
 * <p>{@link MultiTab#plan} cannot do this on its own: it sees the edits, not the lines, and of two that overlap it
 * can only keep one. Each method answers a {@link MultiTab.Plan}. Pure.
 */
public final class LineBlocks {

    private LineBlocks() {}

    /** Whole lines {@code [start, end)} of the text (end before the last line's break), and the carets on them. */
    record Block(int start, int end, List<Integer> carets) {}

    /** What a command does to one selection's lines, given the text; null when it leaves them alone. */
    @FunctionalInterface
    public interface BlockEdit {
        Indenter.@Nullable TabEdit edit(int selStart, int selEnd);
    }

    /**
     * The blocks of {@code carets} (each {@code {anchor, caret}}), in document order. Carets that share a line share
     * a block; with {@code joinNeighbours}, so do carets on lines next to each other.
     */
    static List<Block> of(String text, List<int[]> carets, boolean joinNeighbours) {
        int n = carets.size();
        int[][] spans = new int[n][];
        for (int i = 0; i < n; i++) {
            int lo = Math.min(carets.get(i)[0], carets.get(i)[1]);
            int hi = Math.max(carets.get(i)[0], carets.get(i)[1]);
            // A selection that stops at the very start of a line does not take that line in.
            int last = hi > lo && text.charAt(hi - 1) == '\n' ? hi - 1 : hi;
            spans[i] = new int[] {LineCommands.lineStart(text, lo), LineCommands.lineEnd(text, last), i};
        }
        Arrays.sort(spans, Comparator.comparingInt((int[] s) -> s[0]).thenComparingInt(s -> s[1]));
        List<Block> blocks = new ArrayList<>(n);
        int reach = joinNeighbours ? 1 : 0;
        for (int[] s : spans) {
            Block last = blocks.isEmpty() ? null : blocks.getLast();
            if (last != null && s[0] <= last.end() + reach) {
                last.carets().add(s[2]);
                blocks.set(blocks.size() - 1, new Block(last.start(), Math.max(last.end(), s[1]), last.carets()));
            } else {
                blocks.add(new Block(s[0], s[1], new ArrayList<>(List.of(s[2]))));
            }
        }
        return blocks;
    }

    /**
     * Deletes every line a caret touches, with its break (a block that ends the document takes the break before it).
     * Each caret keeps its column on the line that moves up; carets of one block end on one spot, the first's.
     */
    public static MultiTab.Plan delete(String text, List<int[]> carets) {
        Indenter.TabEdit[] wanted = new Indenter.TabEdit[carets.size()];
        List<MultiTab.Change> changes = new ArrayList<>();
        int[] changeIndex = new int[carets.size()];
        Arrays.fill(changeIndex, -1);
        for (Block b : of(text, carets, true)) {
            int[] first = carets.get(b.carets().getFirst());
            Indenter.TabEdit e = LineCommands.deleteLinesTo(text, Math.min(first[0], first[1]), b.end());
            for (int i : b.carets()) {
                wanted[i] = e;
                changeIndex[i] = e.from() == e.to() ? -1 : changes.size();
            }
            if (e.from() != e.to()) {
                changes.add(new MultiTab.Change(e.from(), e.to(), ""));
            }
        }
        return new MultiTab.Plan(changes, collapsed(MultiTab.ranges(carets, wanted, changes, changeIndex)));
    }

    private static List<MultiTab.Range> collapsed(List<MultiTab.Range> ranges) {
        return ranges.stream()
                .map(r -> new MultiTab.Range(r.caret(), r.caret()))
                .toList();
    }

    /** Copies each block below itself; the carets follow onto the copies. */
    public static MultiTab.Plan duplicate(String text, List<int[]> carets) {
        return shifted(text, carets, of(text, carets, false), b -> {
            String lines = text.substring(b.start(), b.end());
            return new Shift(new MultiTab.Change(b.end(), b.end(), "\n" + lines), lines.length() + 1);
        });
    }

    /**
     * Moves each block over the line above it, or below it when {@code down}. Blocks next to each other move as one;
     * a block already at that end of the document stays, and the others still move.
     */
    public static MultiTab.Plan move(String text, List<int[]> carets, boolean down) {
        return shifted(text, carets, of(text, carets, true), b -> {
            String lines = text.substring(b.start(), b.end());
            if (down) {
                if (b.end() >= text.length()) {
                    return null;
                }
                int nextEnd = LineCommands.lineEnd(text, b.end() + 1);
                String next = text.substring(b.end() + 1, nextEnd);
                return new Shift(new MultiTab.Change(b.start(), nextEnd, next + "\n" + lines), next.length() + 1);
            }
            if (b.start() == 0) {
                return null;
            }
            int prevStart = LineCommands.lineStart(text, b.start() - 1);
            String prev = text.substring(prevStart, b.start() - 1);
            return new Shift(new MultiTab.Change(prevStart, b.end(), lines + "\n" + prev), -(prev.length() + 1));
        });
    }

    /** A block's change, and how far the carets on it move with it. */
    private record Shift(MultiTab.Change change, int by) {}

    @FunctionalInterface
    private interface BlockShift {
        @Nullable
        Shift of(Block b);
    }

    private static MultiTab.Plan shifted(String text, List<int[]> carets, List<Block> blocks, BlockShift op) {
        Indenter.@Nullable TabEdit[] wanted = new Indenter.TabEdit[carets.size()];
        int[] changeIndex = new int[carets.size()];
        Arrays.fill(changeIndex, -1);
        List<MultiTab.Change> changes = new ArrayList<>();
        for (Block b : blocks) {
            Shift s = op.of(b);
            if (s == null) {
                continue;
            }
            MultiTab.Change c = s.change();
            int length = text.length() + c.replacement().length() - (c.to() - c.from());
            for (int i : b.carets()) {
                int[] sel = carets.get(i);
                // A selection that took the block's last break has none to take once the block ends the text.
                int lo = Math.min(Math.min(sel[0], sel[1]) + s.by(), length);
                int hi = Math.min(Math.max(sel[0], sel[1]) + s.by(), length);
                wanted[i] = new Indenter.TabEdit(c.from(), c.to(), c.replacement(), lo, hi);
                changeIndex[i] = changes.size();
            }
            changes.add(c);
        }
        return new MultiTab.Plan(changes, MultiTab.ranges(carets, wanted, changes, changeIndex));
    }

    /**
     * Runs {@code edit}, a rewrite of lines in place (indent, comment), once per block: on the caret's own selection
     * when it is alone on its lines, else on the block's whole lines (or on its first caret, when nothing is
     * selected in it), each caret staying with its text.
     */
    public static MultiTab.Plan rewrite(String text, List<int[]> carets, BlockEdit edit) {
        Indenter.@Nullable TabEdit[] wanted = new Indenter.TabEdit[carets.size()];
        int[] changeIndex = new int[carets.size()];
        Arrays.fill(changeIndex, -1);
        List<MultiTab.Change> changes = new ArrayList<>();
        for (Block b : of(text, carets, false)) {
            if (b.carets().size() == 1) {
                int i = b.carets().getFirst();
                int[] sel = carets.get(i);
                Indenter.TabEdit e = edit.edit(Math.min(sel[0], sel[1]), Math.max(sel[0], sel[1]));
                wanted[i] = e;
                if (e != null && (e.from() != e.to() || !e.replacement().isEmpty())) {
                    changeIndex[i] = changes.size();
                    changes.add(new MultiTab.Change(e.from(), e.to(), e.replacement()));
                }
            } else {
                boolean bare = b.carets().stream().allMatch(i -> carets.get(i)[0] == carets.get(i)[1]);
                int at = carets.get(b.carets().getFirst())[0];
                Indenter.TabEdit e = bare ? edit.edit(at, at) : edit.edit(b.start(), b.end());
                if (e != null) {
                    addByLine(changes, text, e);
                }
            }
        }
        return new MultiTab.Plan(changes, MultiTab.ranges(carets, wanted, changes, changeIndex));
    }

    /**
     * Adds {@code e} as one change for each line it alters, down to the characters that differ, so a caret on any of
     * the lines stays on its own text. An edit that changes the number of lines is added whole.
     */
    private static void addByLine(List<MultiTab.Change> changes, String text, Indenter.TabEdit e) {
        String[] before = text.substring(e.from(), e.to()).split("\n", -1);
        String[] after = e.replacement().split("\n", -1);
        if (before.length != after.length) {
            changes.add(new MultiTab.Change(e.from(), e.to(), e.replacement()));
            return;
        }
        int at = e.from();
        for (int k = 0; k < before.length; k++) {
            String was = before[k];
            String is = after[k];
            int limit = Math.min(was.length(), is.length());
            int tail = 0;
            while (tail < limit && was.charAt(was.length() - 1 - tail) == is.charAt(is.length() - 1 - tail)) {
                tail++;
            }
            int head = 0;
            while (head < limit - tail && was.charAt(head) == is.charAt(head)) {
                head++;
            }
            if (!was.equals(is)) {
                changes.add(new MultiTab.Change(
                        at + head, at + was.length() - tail, is.substring(head, is.length() - tail)));
            }
            at += was.length() + 1;
        }
    }
}
