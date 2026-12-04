package com.editora.collab;

import java.util.ArrayList;
import java.util.List;

/**
 * Where one participant's carets are: every caret with its selection, the primary first. Sent as presence and
 * carried through edits so a remote caret never drifts.
 *
 * <p>Through an edit, a caret with no selection moves past text inserted exactly at it, as it would if its owner
 * typed there. A selection keeps out text inserted at either edge and takes in text inserted inside it. Text
 * deleted around a position pulls it to where the deletion was.
 */
public record Selection(List<Range> ranges) {

    /** The most carets one selection may hold (a decoded message beyond this is refused). */
    public static final int MAX_RANGES = 10_000;

    /** One caret: where its selection is anchored and where the caret is. Equal when nothing is selected. */
    public record Range(int anchor, int head) {
        public Range {
            if (anchor < 0 || head < 0) {
                throw new IllegalArgumentException("range " + anchor + ".." + head);
            }
        }

        public int start() {
            return Math.min(anchor, head);
        }

        public int end() {
            return Math.max(anchor, head);
        }

        public boolean isCollapsed() {
            return anchor == head;
        }
    }

    public Selection {
        if (ranges.isEmpty() || ranges.size() > MAX_RANGES) {
            throw new IllegalArgumentException("a selection holds 1.." + MAX_RANGES + " ranges, not " + ranges.size());
        }
        ranges = List.copyOf(ranges);
    }

    /** One caret at {@code pos}, nothing selected. */
    public static Selection caret(int pos) {
        return new Selection(List.of(new Range(pos, pos)));
    }

    /** One selection from {@code anchor} to {@code head}. */
    public static Selection of(int anchor, int head) {
        return new Selection(List.of(new Range(anchor, head)));
    }

    /** This selection after {@code op}, which applies to the document it was taken in. */
    public Selection transform(TextOp op) {
        List<Range> out = new ArrayList<>(ranges.size());
        for (Range r : ranges) {
            if (r.isCollapsed()) {
                int p = op.transformPosition(r.anchor(), true);
                out.add(new Range(p, p));
                continue;
            }
            int start = op.transformPosition(r.start(), true);
            int end = Math.max(start, op.transformPosition(r.end(), false));
            out.add(r.anchor() <= r.head() ? new Range(start, end) : new Range(end, start));
        }
        return new Selection(out);
    }

    /** Whether every position is inside a document of {@code length} characters. */
    public boolean fits(int length) {
        for (Range r : ranges) {
            if (r.end() > length) {
                return false;
            }
        }
        return true;
    }
}
