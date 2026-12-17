package com.editora.editor.markdown;

import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

import org.jspecify.annotations.Nullable;

/**
 * Which sections of the live Markdown preview are folded. A heading's section is the blocks after it up to the
 * next heading of its level or a higher one (a smaller number), as in an outline; folding the heading hides them
 * and leaves the heading itself showing.
 *
 * <p>A fold is remembered by its heading's anchor (the GitHub slug the preview already gives every heading), not
 * by its index or its line: a re-render after typing keeps every section folded that is still there, wherever it
 * has moved. The algorithms are static and pure, over the blocks' heading levels (0 for a block that is not a
 * heading) and slugs, so they are unit-tested without a scene.
 */
final class PreviewFolds {

    private final Set<String> folded = new HashSet<>();

    /** Whether the heading with anchor {@code slug} is folded. */
    boolean isFolded(@Nullable String slug) {
        return slug != null && folded.contains(slug);
    }

    /** Folds ({@code fold}) or unfolds the heading with anchor {@code slug}; true when that changed anything. */
    boolean set(@Nullable String slug, boolean fold) {
        if (slug == null) {
            return false;
        }
        return fold ? folded.add(slug) : folded.remove(slug);
    }

    /** Folds every heading in {@code slugs}; true when one was not folded yet. */
    boolean foldAll(Collection<String> slugs) {
        return folded.addAll(slugs);
    }

    /** Unfolds everything; true when something was folded. */
    boolean unfoldAll() {
        boolean any = !folded.isEmpty();
        folded.clear();
        return any;
    }

    /** Whether anything is folded. */
    boolean any() {
        return !folded.isEmpty();
    }

    // --- pure -------------------------------------------------------------------------------------------

    /**
     * Which blocks a folded section hides: block {@code i} is hidden when it is after a folded heading and before
     * the next heading of that heading's level or a higher one. A folded heading inside a hidden section changes
     * nothing until the outer one is unfolded (it is still remembered).
     */
    static boolean[] hidden(int[] levels, @Nullable String[] slugs, Set<String> folded) {
        boolean[] out = new boolean[levels.length];
        int hiding = 0; // the level of the folded heading whose section we are in; 0: none
        for (int i = 0; i < levels.length; i++) {
            if (hiding > 0 && levels[i] > 0 && levels[i] <= hiding) {
                hiding = 0;
            }
            out[i] = hiding > 0;
            if (hiding == 0 && levels[i] > 0 && slugs[i] != null && folded.contains(slugs[i])) {
                hiding = levels[i];
            }
        }
        return out;
    }

    /** As {@link #hidden(int[], String[], Set)} with this preview's folds. */
    boolean[] hidden(int[] levels, @Nullable String[] slugs) {
        return folded.isEmpty() ? new boolean[levels.length] : hidden(levels, slugs, folded);
    }

    /** Whether block {@code i} is a heading with something to fold: a next block that is not a heading of its
     *  level or a higher one. */
    static boolean foldable(int[] levels, int i) {
        return i >= 0 && i + 1 < levels.length && levels[i] > 0 && !(levels[i + 1] > 0 && levels[i + 1] <= levels[i]);
    }

    /** The heading whose section block {@code i} is in (the nearest heading at or before it), or -1: none. */
    static int sectionOf(int[] levels, int i) {
        for (int j = Math.min(i, levels.length - 1); j >= 0; j--) {
            if (levels[j] > 0) {
                return j;
            }
        }
        return -1;
    }

    /**
     * The headings whose sections hold block {@code i}, innermost first: the nearest heading before it, then the
     * nearest before that of a higher level, and so on. Unfolding all of them shows block {@code i}.
     */
    static int[] enclosing(int[] levels, int i) {
        int[] out = new int[Math.max(0, Math.min(i, levels.length))];
        int n = 0;
        int limit = i >= 0 && i < levels.length && levels[i] > 0 ? levels[i] : Integer.MAX_VALUE;
        for (int j = Math.min(i, levels.length) - 1; j >= 0 && limit > 1; j--) {
            if (levels[j] > 0 && levels[j] < limit) {
                out[n++] = j;
                limit = levels[j];
            }
        }
        return Arrays.copyOf(out, n);
    }
}
