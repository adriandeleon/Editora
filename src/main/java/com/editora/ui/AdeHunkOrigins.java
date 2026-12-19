package com.editora.ui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import com.editora.diff.BoundedDiff;
import com.github.difflib.patch.AbstractDelta;
import org.jspecify.annotations.Nullable;

/**
 * Which turns made each hunk of a file (C7, docs/design/ade/objectives.md): the file's text is followed from the
 * objective's base through the files as each turn found and left them to the text now, and each line keeps the turns
 * that wrote it or what it replaced. A line written over another turn's line is both turns': the later one rests on the
 * earlier. What changed while no turn ran is nobody's: the developer's, or another session's. Two turns that ran at the
 * same time share what changed while both did. Pure.
 */
final class AdeHunkOrigins {

    private AdeHunkOrigins() {}

    /** Stands for what changed while no turn ran. */
    private static final String OUTSIDE = "";

    /**
     * The file as a turn found or left it.
     *
     * @param at when (epoch ms)
     * @param start whether the turn began then; it ended otherwise
     * @param turn the turn's key
     * @param text its text then; empty when there was no such file
     */
    record Snapshot(long at, boolean start, String turn, String text) {}

    /**
     * One hunk and who made it.
     *
     * @param hunk the hunk, from the base to now
     * @param turns the turns that made it, sorted; empty when none did, or it cannot be told
     * @param outside whether something other than the objective's turns had a part in it
     */
    record Made(AdeHunks.Hunk hunk, Set<String> turns, boolean outside) {
        Made {
            turns = Set.copyOf(turns);
        }
    }

    /** A line of the text followed: who wrote it, and the lines of the base it stands in place of. */
    private record Line(int base, Set<String> by, Set<Integer> over) {}

    /** The hunks from {@code base} (null: no such file) to {@code now}, with who made each by {@code snapshots}. */
    static List<Made> of(@Nullable String base, List<Snapshot> snapshots, String now) {
        List<Snapshot> inOrder = new ArrayList<>(snapshots);
        // A turn that ended as another began: the end first, so that they do not count as running together.
        inOrder.sort(java.util.Comparator.comparingLong(Snapshot::at).thenComparing(Snapshot::start));
        List<String> text = AdeHunks.lines(base == null ? "" : base);
        Follow follow = new Follow(text);
        Set<String> running = new LinkedHashSet<>();
        for (Snapshot s : inOrder) {
            follow.to(AdeHunks.lines(s.text()), running);
            if (s.start()) {
                running.add(s.turn());
            } else {
                running.remove(s.turn());
            }
        }
        follow.to(AdeHunks.lines(now), running);
        List<Made> out = new ArrayList<>();
        for (AdeHunks.Hunk h : AdeHunks.hunks(base, now)) {
            out.add(made(h, follow));
        }
        return out;
    }

    /** The hunks with nobody named: the file's turns are not known line by line. */
    static List<Made> unknown(@Nullable String base, String now) {
        return AdeHunks.hunks(base, now).stream()
                .map(h -> new Made(h, Set.of(), false))
                .toList();
    }

    private static Made made(AdeHunks.Hunk h, Follow follow) {
        Core core = Core.of(h);
        Set<String> by = new TreeSet<>();
        for (int i = core.head(); i < h.newLines().size() - core.tail(); i++) {
            by.addAll(follow.lines.get(h.newStart() + i).by());
        }
        for (int i = core.head(); i < h.oldLines().size() - core.tail(); i++) {
            Set<String> gone = follow.removedBy.get(h.oldStart() + i);
            if (gone != null) {
                by.addAll(gone);
            }
        }
        boolean outside = by.remove(OUTSIDE);
        return new Made(h, by, outside);
    }

    /** How many lines of context a hunk has before and after its change. */
    record Core(int head, int tail) {
        static Core of(AdeHunks.Hunk h) {
            List<String> old = h.oldLines();
            List<String> next = h.newLines();
            int max = Math.min(old.size(), next.size());
            int head = 0;
            while (head < max && old.get(head).equals(next.get(head))) {
                head++;
            }
            int tail = 0;
            while (tail < max - head && old.get(old.size() - 1 - tail).equals(next.get(next.size() - 1 - tail))) {
                tail++;
            }
            return new Core(head, tail);
        }
    }

    /** The text as it goes, each line with its {@link Line}, and who took each line of the base away. */
    private static final class Follow {
        private List<String> text;
        private List<Line> lines;
        private final List<@Nullable Set<String>> removedBy;

        Follow(List<String> base) {
            text = base;
            lines = new ArrayList<>(base.size());
            for (int i = 0; i < base.size(); i++) {
                lines.add(new Line(i, Set.of(), Set.of()));
            }
            @Nullable Set<String>[] none = emptySets(base.size());
            removedBy = Arrays.asList(none);
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        private static @Nullable Set<String>[] emptySets(int size) {
            return new Set[size];
        }

        /** The text became {@code next} while {@code running} ran. */
        void to(List<String> next, Set<String> running) {
            if (next.equals(text)) {
                return;
            }
            List<Line> after = new ArrayList<>(next.size());
            int at = 0;
            for (AbstractDelta<String> d :
                    BoundedDiff.orChangedMiddle(text, next).getDeltas()) {
                int from = d.getSource().getPosition();
                int to = from + d.getSource().size();
                after.addAll(lines.subList(at, from));
                Set<String> by = new LinkedHashSet<>(running.isEmpty() ? Set.of(OUTSIDE) : running);
                Set<Integer> over = new LinkedHashSet<>();
                for (Line gone : lines.subList(from, to)) {
                    by.addAll(gone.by());
                    over.addAll(gone.over());
                    if (gone.base() >= 0) {
                        over.add(gone.base());
                    }
                }
                for (int b : over) {
                    Set<String> was = removedBy.get(b);
                    Set<String> both = new LinkedHashSet<>(by);
                    if (was != null) {
                        both.addAll(was);
                    }
                    removedBy.set(b, both);
                }
                Line written = new Line(-1, by, over); // shared by the delta's lines
                for (int i = 0; i < d.getTarget().size(); i++) {
                    after.add(written);
                }
                at = to;
            }
            after.addAll(lines.subList(at, lines.size()));
            text = next;
            lines = after;
        }
    }
}
