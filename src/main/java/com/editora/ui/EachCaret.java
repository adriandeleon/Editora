package com.editora.ui;

import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

import com.editora.editops.Indenter;
import com.editora.editops.MultiTab;
import com.editora.editops.SmartSelectStack;
import com.editora.editor.CaretLook;
import com.editora.editor.EditorBuffer;
import org.fxmisc.richtext.CodeArea;
import org.jspecify.annotations.Nullable;

/**
 * Runs the commands written for one caret at every caret of a buffer that has several: {@link EditingCoordinator}
 * asks here first and keeps its single-caret way for one caret. An edit is one plan ({@link MultiTab}), so one undo
 * step; a motion or a selection is a new place for each caret, and carets that meet become one.
 */
final class EachCaret {

    /** One caret's edit, from the text and its {@code anchor} and {@code caret}; null leaves that caret alone. */
    @FunctionalInterface
    interface Edit {
        Indenter.@Nullable TabEdit at(String text, int anchor, int caret);
    }

    /** One caret's new {@code {anchor, caret}}; null leaves it where it is. */
    @FunctionalInterface
    interface Place {
        int @Nullable [] at(String text, int anchor, int caret);
    }

    private EachCaret() {}

    /** The plan of {@code edit} at every one of {@code carets}; null when it changes nothing at any. Pure. */
    static MultiTab.@Nullable Plan plan(String text, List<int[]> carets, Edit edit) {
        Indenter.TabEdit[] wanted = new Indenter.TabEdit[carets.size()];
        boolean any = false;
        for (int i = 0; i < wanted.length; i++) {
            int anchor = carets.get(i)[0];
            int caret = carets.get(i)[1];
            Indenter.TabEdit e = edit.at(text, anchor, caret);
            any |= e != null;
            int lo = Math.min(anchor, caret);
            wanted[i] = e != null ? e : new Indenter.TabEdit(lo, lo, "", lo, Math.max(anchor, caret));
        }
        return any ? MultiTab.plan(carets, wanted) : null;
    }

    /** Runs {@code edit} at every caret as one undoable edit; false when it changed nothing at any. */
    static boolean edit(EditorBuffer buffer, Edit edit) {
        MultiTab.Plan plan = plan(buffer.getFocusedArea().getText(), buffer.caretSelections(), edit);
        return plan != null && buffer.applyPlan(plan);
    }

    /** Every caret's new place. Pure. */
    static List<int[]> places(String text, List<int[]> carets, Place place) {
        List<int[]> out = new ArrayList<>(carets.size());
        for (int[] c : carets) {
            out.add(Objects.requireNonNullElse(place.at(text, c[0], c[1]), c));
        }
        return out;
    }

    /** Puts the carets at {@code places}, one for each and in their order; selections that overlap become one. */
    static void put(EditorBuffer buffer, List<int[]> places) {
        buffer.applyPlan(new MultiTab.Plan(
                List.of(),
                places.stream().map(p -> new MultiTab.Range(p[0], p[1])).toList()));
    }

    /**
     * Works {@code search} out from the text and the carets off the FX thread, and hands a non-null answer to {@code
     * then} if neither moved meanwhile ({@link CaretLook}, which sees only the first caret).
     */
    static <T> void look(String site, EditorBuffer buffer, Search<T> search, Consumer<T> then) {
        CodeArea area = buffer.getFocusedArea();
        List<int[]> carets = buffer.caretSelections();
        CaretLook.then(site, area, at -> search.find(at.text(), carets), found -> {
            if (same(carets, buffer.caretSelections())) {
                then.accept(found);
            }
        });
    }

    /** What {@link #look} looks for; null when there is nothing. */
    @FunctionalInterface
    interface Search<T> {
        @Nullable
        T find(String text, List<int[]> carets);
    }

    static boolean same(List<int[]> a, List<int[]> b) {
        return Arrays.deepEquals(a.toArray(), b.toArray());
    }

    /**
     * {@code pieces}, one for each caret, as one text: a line each, as Copy at several carets makes it. A piece that
     * ends its own line brings no second break.
     */
    static String joined(List<String> pieces) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < pieces.size(); i++) {
            sb.append(pieces.get(i));
            if (i < pieces.size() - 1 && !pieces.get(i).endsWith("\n")) {
                sb.append('\n');
            }
        }
        return sb.toString();
    }

    /** What the last kill at several carets took from each, so a yank at as many gives each its own back. */
    static final class Pieces {
        private List<String> pieces = List.of();
        private String text = "";

        /** Records a kill; {@code onto} adds it to the last one's pieces, before them when {@code backward}. */
        String record(List<String> killed, boolean onto, boolean backward) {
            if (onto && killed.size() == pieces.size()) {
                List<String> longer = new ArrayList<>(killed.size());
                for (int i = 0; i < killed.size(); i++) {
                    longer.add(backward ? killed.get(i) + pieces.get(i) : pieces.get(i) + killed.get(i));
                }
                pieces = longer;
            } else {
                pieces = List.copyOf(killed);
            }
            text = joined(pieces);
            return text;
        }

        /** Whether a kill of {@code count} pieces can be added to the last one, which is {@code newest}. */
        boolean continues(int count, @Nullable String newest) {
            return count == pieces.size() && text.equals(newest);
        }

        /** Each caret's piece of {@code clipboard}, in document order; null when it is not that kill. */
        @Nullable
        List<String> of(String clipboard, int carets) {
            return carets == pieces.size() && clipboard.equals(text) ? pieces : null;
        }
    }

    /** Expand and Shrink Selection at several carets: the steps taken, so Shrink goes back through them. */
    static final class Ladder {
        private final Deque<List<int[]>> steps = new ArrayDeque<>();
        private List<int[]> last = List.of();
        private WeakReference<@Nullable EditorBuffer> buffer = new WeakReference<>(null);
        private long version;

        /** Each caret's next larger range; null when none has one. Pure. */
        static @Nullable List<int[]> wider(String text, List<int[]> carets) {
            List<int[]> next =
                    places(text, carets, (t, a, c) -> SmartSelectStack.next(t, Math.min(a, c), Math.max(a, c), null));
            return same(next, carets) ? null : next;
        }

        /** Whether {@code b}'s carets and text are as the last step left them: the steps are offsets into that text. */
        private boolean continues(EditorBuffer b, List<int[]> carets) {
            return buffer.get() == b && version == b.docVersion() && same(carets, last);
        }

        /** Records that {@code from} was widened to the carets {@code b} has now. */
        void record(EditorBuffer b, List<int[]> from) {
            if (!continues(b, from)) {
                steps.clear(); // moved or edited in between: a new ladder
            }
            steps.push(from);
            last = b.caretSelections();
            buffer = new WeakReference<>(b);
            version = b.docVersion();
        }

        /** The carets before the last step, or null when {@code b} is not as it left it. */
        @Nullable
        List<int[]> narrower(EditorBuffer b) {
            if (steps.isEmpty() || !continues(b, b.caretSelections())) {
                return null;
            }
            last = steps.pop();
            return last;
        }
    }
}
