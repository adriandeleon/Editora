package com.editora.editor;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

import com.editora.editops.CaretPlans;
import com.editora.editops.CompleteStatement;
import com.editora.editops.IndentWindow;
import com.editora.editops.Indenter;
import com.editora.editops.LineBlocks;
import com.editora.editops.LineCommands;
import com.editora.editops.MultiTab;
import com.editora.editops.SelectOccurrences;
import com.editora.text.SearchMatcher;
import org.fxmisc.richtext.CodeArea;
import org.jspecify.annotations.Nullable;

/**
 * Multiple cursors and column selection in a buffer's views (the RichTextFX fork's {@link MultiCarets}, installed on
 * each view while enabled): adding carets, selecting occurrences, splitting a selection into lines, line commands
 * and edits applied at every caret as one undo step, multi-caret movement, clipboard and undo. With one caret each
 * operation takes the single-caret path.
 */
final class BufferCarets {

    private final EditorBuffer b;

    BufferCarets(EditorBuffer b) {
        this.b = b;
    }

    /** Multiple cursors + Alt+drag column/box selection (RichTextFX fork add-on). Installed on {@link EditorBuffer#area}
     *  (and {@link EditorBuffer#area2} when split) while {@link #multiCaretEnabled}; transparent with one caret. */
    boolean multiCaretEnabled;

    @Nullable
    MultiCarets multiCaret;

    @Nullable
    MultiCarets multiCaret2;

    /**
     * Enables/disables the multi-caret add-on. When on, installs {@link MultiCarets} on the
     * primary area (and the secondary split view if present); when off, removes it (collapsing to one
     * caret). Skipped for huge files (editing is already inert there). Idempotent.
     */
    void setMultiCaretEnabled(boolean enabled) {
        this.multiCaretEnabled = enabled;
        if (enabled && !b.hugeFile) {
            if (multiCaret == null) {
                multiCaret = MultiCarets.install(b.area, b.typingAids::tabEdit);
            }
            if (b.area2 != null && multiCaret2 == null) {
                multiCaret2 = MultiCarets.install(b.area2, b.typingAids::tabEdit);
            }
        } else {
            disposeMultiCaret();
        }
    }

    void disposeMultiCaret() {
        if (multiCaret != null) {
            multiCaret.dispose();
            multiCaret = null;
        }
        if (multiCaret2 != null) {
            multiCaret2.dispose();
            multiCaret2 = null;
        }
    }

    /** The multi-caret add-on of the area that has focus (secondary split view, else primary), or null. */
    private @Nullable MultiCarets activeCarets() {
        return multiCaret2 != null && b.area2 != null && b.area2.isFocused() ? multiCaret2 : multiCaret;
    }

    /** Runs {@code op} on {@link #activeCarets()} when it has extra carets; false → the single-caret path. */
    private boolean withExtras(Consumer<MultiCarets> op) {
        MultiCarets m = activeCarets();
        if (m == null || !m.hasExtras()) {
            return false;
        }
        op.accept(m);
        return true;
    }

    /** True while any area of this buffer has more than the primary caret (extra carets / box selection). */
    boolean hasMultipleCarets() {
        return (multiCaret != null && multiCaret.hasExtras()) || (multiCaret2 != null && multiCaret2.hasExtras());
    }

    /** Whether any caret of the focused area, primary or extra, has text selected. */
    boolean anyCaretSelection() {
        MultiCarets m = activeCarets();
        return m != null ? m.anySelection() : b.getFocusedArea().getSelection().getLength() > 0;
    }

    /** Undo ({@code redo == false}) or Redo on {@code a}; extra carets keep their places and stay usable. */
    void undoOrRedo(CodeArea a, boolean redo) {
        MultiCarets m = a == b.area2 ? multiCaret2 : multiCaret;
        Runnable op = redo ? a::redo : a::undo;
        if (m == null) {
            op.run();
        } else {
            m.keepingPrimary(op);
        }
    }

    /** Selects the next occurrence of the current selection as an additional caret (VS Code Cmd/Ctrl+D). */
    void addCaretNextOccurrence() {
        MultiCarets m = activeCarets();
        if (m != null) {
            m.addNextOccurrence();
        }
    }

    /** Every caret's selection as {@code {anchor, caret}}, the primary's first; one row without extra carets. */
    List<int[]> caretSelections() {
        CodeArea a = b.getFocusedArea();
        MultiCarets carets = activeCarets();
        return carets != null && carets.hasExtras()
                ? carets.selections()
                : List.of(new int[] {a.getAnchor(), a.getCaretPosition()});
    }

    /**
     * Places a caret with selection at each of {@code ranges} (the one containing {@code anchorStart} stays
     * primary), for "select all occurrences" / "select all matches". Capped at
     * {@link EditorBuffer#MAX_OCCURRENCE_CARETS}. Returns the number of carets placed; 0 when {@code ranges} is empty.
     */
    int placeOccurrenceCarets(List<int[]> ranges, int anchorStart) {
        if (ranges == null || ranges.isEmpty()) {
            return 0;
        }
        CodeArea a = b.focusedArea != null ? b.focusedArea : b.area;
        int primaryIdx = SelectOccurrences.primaryIndex(ranges, anchorStart);
        int[] primary = ranges.get(primaryIdx);
        MultiCarets carets = activeCarets();
        if (carets == null) { // multi-caret unavailable → just select the primary occurrence
            a.selectRange(primary[0], primary[1]);
            a.requestFollowCaret();
            return 1;
        }
        carets.collapse();
        a.selectRange(primary[0], primary[1]);
        int placed = 1;
        for (int i = 0; i < ranges.size() && placed < EditorBuffer.MAX_OCCURRENCE_CARETS; i++) {
            if (i == primaryIdx) {
                continue;
            }
            int[] r = ranges.get(i);
            carets.getManager().addCaretWithSelection(r[0], r[1]);
            placed++;
        }
        a.requestFollowCaret();
        return placed;
    }

    /** {@link com.editora.perf.BlockingSites} name of Select All Occurrences' search, made off the FX thread. */
    static final String OCCURRENCES_SITE = "BufferCarets.selectAllOccurrences";

    /** An occurrence search's answer: the matches and the start of the one the caret is in. */
    private record Occurrences(List<int[]> matches, int anchor) {}

    /**
     * Selects every occurrence of the current selection (or, with none, the word under the caret) as a
     * multi-caret selection — VS Code's {@code selectHighlights} (Ctrl+Shift+L). Case-sensitive literal
     * matching (whole-word when seeded from the caret's word). The document is searched off the FX thread
     * (PERF-01, Pauta 6.2.0) and the carets placed when that lands, if the text, the caret and the selection are
     * unchanged; {@code placed} then hears the number of carets placed (0 when there's nothing to match). A press
     * while one search is out does nothing.
     */
    void selectAllOccurrences(IntConsumer placed) {
        CodeArea a = b.focusedArea != null ? b.focusedArea : b.area;
        String language = b.language;
        CaretLook.then(
                OCCURRENCES_SITE,
                a,
                at -> {
                    String text = at.text();
                    int start = Math.min(at.caret(), at.anchor());
                    int end = Math.max(at.caret(), at.anchor());
                    String query;
                    int anchor;
                    boolean wholeWord = start == end;
                    if (!wholeWord) {
                        query = text.substring(start, end);
                        anchor = start;
                    } else {
                        int[] w = SelectOccurrences.wordAt(text, at.caret(), language);
                        if (w == null) {
                            return new Occurrences(List.of(), 0);
                        }
                        query = text.substring(w[0], w[1]);
                        anchor = w[0];
                    }
                    // A query seeded from the word under a bare caret matches whole words only (id, not valid / width).
                    return new Occurrences(SearchMatcher.matches(text, query, true, false, wholeWord), anchor);
                },
                found -> placed.accept(placeOccurrenceCarets(found.matches(), found.anchor()))); // refused while out
    }

    /**
     * Sublime's Split into Lines ({@code atLineEnds} false: each line's selected part becomes a selection) or
     * VS Code's Add Cursors to Line Ends (true: a bare caret at the end of each selected line), for every
     * selection there is. Returns the number of carets placed; 0 when nothing is selected.
     */
    void splitSelectionIntoLines(boolean atLineEnds, IntConsumer placed) {
        MultiCarets carets = activeCarets();
        CodeArea a = b.getFocusedArea();
        if (carets == null) {
            placed.accept(0);
            return;
        }
        List<int[]> selections = carets.selections();
        int anchorStart = a.getSelection().getStart();
        // A selection can be the whole document (Select All): its lines are split off the FX thread, and the
        // carets placed when that lands if nothing moved (PERF-01, Pauta 6.2.0).
        CaretLook.then(
                SPLIT_SITE,
                a,
                at -> {
                    TreeMap<Long, int[]> ranges = new TreeMap<>(); // in document order, none twice
                    for (int[] sel : selections) {
                        List<int[]> parts = atLineEnds
                                ? CaretPlans.caretsAtLineEnds(at.text(), sel[0], sel[1])
                                : CaretPlans.splitIntoLines(at.text(), sel[0], sel[1]);
                        for (int[] r : parts) {
                            ranges.put(((long) r[0] << 32) | r[1], r);
                        }
                    }
                    return new ArrayList<>(ranges.values());
                },
                ranges -> placed.accept(ranges.isEmpty() ? 0 : placeOccurrenceCarets(ranges, anchorStart)));
    }

    /** {@link com.editora.perf.BlockingSites} name of Split into Lines / Add Cursors to Line Ends, made off FX. */
    static final String SPLIT_SITE = "BufferCarets.splitIntoLines";

    /** Moves the newest selection to the next occurrence (VS Code Ctrl+K Ctrl+D); false when it cannot. */
    void skipOccurrence(Consumer<Boolean> moved) {
        MultiCarets carets = activeCarets();
        if (carets == null) {
            moved.accept(false);
        } else {
            carets.skipOccurrence(moved);
        }
    }

    /** Removes the extra caret added last (VS Code Ctrl+U); false when there is only one caret. */
    boolean undoLastCaret() {
        MultiCarets carets = activeCarets();
        return carets != null && carets.undoLastCaret();
    }

    /**
     * Runs a line command at every caret of the focused area — the primary and the extras — as one undoable
     * edit. Collapsed folds on the lines it changes are opened first, so no hidden line is edited unseen.
     * False when the area cannot take it (read-only, a huge file for the indent commands).
     */
    boolean lineCommand(EditorBuffer.LineCommand command) {
        CodeArea a = b.getFocusedArea();
        if (command != EditorBuffer.LineCommand.SELECT && !a.isEditable()) {
            return false;
        }
        MultiCarets carets = activeCarets();
        if (command != EditorBuffer.LineCommand.SELECT && a == b.area) {
            for (int[] sel :
                    carets != null ? carets.selections() : List.of(new int[] {a.getAnchor(), a.getCaretPosition()})) {
                b.folds.expandHeaderAt(Math.min(sel[0], sel[1]));
                b.folds.expandHeaderAt(Math.max(sel[0], sel[1]));
            }
        }
        if (command == EditorBuffer.LineCommand.DELETE) {
            return applyPlan(LineBlocks.delete(a.getText(), caretSelections()));
        }
        if (command == EditorBuffer.LineCommand.INDENT || command == EditorBuffer.LineCommand.OUTDENT) {
            return indentLines(a, command == EditorBuffer.LineCommand.OUTDENT);
        }
        return atEachCaret((text, s, e) -> switch (command) {
            case INSERT_BELOW ->
                LineCommands.insertBelow(
                        text, s, e, at -> IndentWindow.enterEdit(IndentKeys.doc(a), at, b.language, b.indentUnit()));
            case INSERT_ABOVE -> LineCommands.insertAbove(text, s, e);
            default -> LineCommands.selectLine(text, s, e);
        });
    }

    /** Indent / Outdent Lines: every line a caret touches, once. False in a file too large for it. */
    private boolean indentLines(CodeArea a, boolean outdent) {
        String text = a.getText();
        AtomicBoolean declined = new AtomicBoolean();
        MultiTab.Plan plan = LineBlocks.rewrite(text, caretSelections(), (s, e) -> {
            Indenter.TabEdit edit = LineCommands.indentLines(
                    text, s, e, outdent, (from, to, back) -> b.typingAids.tabEdit(from, to, back));
            declined.compareAndSet(false, edit == null);
            return edit;
        });
        return !declined.get() && applyPlan(plan);
    }

    /**
     * Complete Current Statement ({@link com.editora.editops.CompleteStatement}) at every caret, as one undoable
     * edit; in a language it does not know, Insert Line Below. False when the area is read-only.
     */
    boolean completeStatement() {
        CodeArea a = b.getFocusedArea();
        if (!a.isEditable()) {
            return false;
        }
        CompleteStatement.Style style = CompleteStatement.styleFor(b.language);
        if (style == null) {
            return lineCommand(EditorBuffer.LineCommand.INSERT_BELOW);
        }
        String unit = b.indentUnit();
        return atEachCaret((text, s, e) -> CompleteStatement.edit(
                text, s, e, style, unit, at -> IndentWindow.enterEdit(IndentKeys.doc(a), at, b.language, unit)));
    }

    /**
     * Runs {@code edit} at every caret of the focused area — the primary and the extras, or the one caret when
     * multiple cursors are off — as one undoable edit. False when {@code edit} declines a caret (returns null);
     * an exception it throws propagates before anything changes.
     */
    boolean atEachCaret(EditorBuffer.CaretEdit edit) {
        String text = b.getFocusedArea().getText();
        MultiTab.Plan plan = MultiTab.plan(caretSelections(), false, (s, e, ignored) -> edit.edit(text, s, e));
        return plan != null && applyPlan(plan);
    }

    /**
     * Makes {@code plan}, worked out from {@link #caretSelections()} and the text as they are now, as one undoable
     * edit, and puts every caret where it says. Always true.
     */
    boolean applyPlan(MultiTab.Plan plan) {
        CodeArea a = b.getFocusedArea();
        MultiCarets carets = activeCarets();
        if (carets != null) {
            carets.apply(plan);
        } else { // multiple cursors off: the same plan for the one caret
            for (MultiTab.Change c : plan.changes().reversed()) {
                a.replaceText(c.from(), c.to(), c.replacement());
            }
            a.selectRange(plan.ranges().get(0).anchor(), plan.ranges().get(0).caret());
        }
        a.requestFollowCaret();
        return true;
    }

    /** Whether the focused area has more than one caret. */
    boolean severalCarets() {
        MultiCarets m = activeCarets();
        return m != null && m.hasExtras();
    }

    /** Delete at every caret (a selection there, else the character after it); false with one caret. */
    boolean multiDeleteNext() {
        return withExtras(m -> m.deleteChar(true));
    }

    /** Tab at every caret; false with one caret, or where Tab does not apply. */
    boolean multiTab() {
        MultiCarets m = activeCarets();
        return m != null && m.tab(false);
    }

    /** Types {@code text} at every caret, in place of what is selected there; false with one caret. */
    boolean multiType(String text) {
        return atEachCaretIfSeveral((s, e) -> new Indenter.TabEdit(s, e, text, s + text.length(), s + text.length()));
    }

    /** One caret's edit, which reads what it needs of the document itself; null leaves the caret alone. */
    @FunctionalInterface
    interface BoundedEdit {
        Indenter.@Nullable TabEdit edit(int selStart, int selEnd);
    }

    /**
     * As {@link #atEachCaret}, without building the whole text: for the typing assists, which run on a key press.
     * False, with nothing changed, when there is one caret or no caret has an edit.
     */
    boolean atEachCaretIfSeveral(BoundedEdit edit) {
        if (!severalCarets()) {
            return false;
        }
        List<int[]> carets = caretSelections();
        Indenter.TabEdit[] wanted = new Indenter.TabEdit[carets.size()];
        boolean any = false;
        for (int i = 0; i < wanted.length; i++) {
            int s = Math.min(carets.get(i)[0], carets.get(i)[1]);
            int e = Math.max(carets.get(i)[0], carets.get(i)[1]);
            Indenter.TabEdit own = edit.edit(s, e);
            any |= own != null;
            wanted[i] = own != null ? own : new Indenter.TabEdit(s, s, "", s, e);
        }
        return any && applyPlan(MultiTab.plan(carets, wanted));
    }

    /** Adds a caret on the line above the topmost caret. */
    void addCaretAbove() {
        addCaretOnNextLine(false);
    }

    /** Adds a caret on the line below the bottommost caret. */
    void addCaretBelow() {
        addCaretOnNextLine(true);
    }

    private void addCaretOnNextLine(boolean down) {
        MultiCarets m = activeCarets();
        if (m != null) {
            m.addCaretOnNextLine(down);
        }
    }

    // --- Multi-caret movement fan-out (#635) ------------------------------------------------------
    // The fork's multi-caret movement lives in its node-level InputMap, which the scene-level
    // KeyDispatcher preempts for the Emacs chords. These expose that movement so MainController's
    // nav.* commands can fan out to every caret when extras exist; each returns whether it handled the
    // move (false → no extra carets, so the caller runs the normal single-caret motion). {@code select}
    // extends the selection (= Emacs mark active), mirroring {@code selPolicy()}.

    /** Moves every caret horizontally by {@code amount} chars (or words); see {@link #addCaretBelow}. */
    boolean multiMoveHorizontal(int amount, boolean byWord, boolean select) {
        return withExtras(m -> m.moveHorizontal(amount, byWord, select));
    }

    /** Moves every caret one line up ({@code down=false}) or down. */
    boolean multiMoveVertical(boolean down, boolean select) {
        return withExtras(m -> m.moveVertical(down, select));
    }

    /** Moves every caret to its line start ({@code toEnd=false}) or line end. */
    boolean multiMoveLineBoundary(boolean toEnd, boolean select) {
        return withExtras(m -> m.moveLineBoundary(toEnd, select));
    }

    /** True when {@code a} currently has extra carets, so this buffer's single-caret KEY filters
     *  (auto-indent/close, snippets, completion, view paging) should stand down and let the fork's
     *  multi-caret input map handle the key for every caret. */
    boolean multiCaretActiveOn(@Nullable CodeArea a) {
        if (a == b.area) {
            return multiCaret != null && multiCaret.hasExtras();
        }
        if (a == b.area2) {
            return multiCaret2 != null && multiCaret2.hasExtras();
        }
        return false;
    }

    /** Copies every caret's selection to the clipboard (VS Code one-line-per-caret) when extra carets
     *  exist; returns whether it handled it (so the caller can fall back to the single-caret copy). */
    boolean multiCaretCopy() {
        return withExtras(m -> m.copy());
    }

    /** Cuts every caret's selection (multi-caret aware); returns whether it handled it. */
    boolean multiCaretCut() {
        return withExtras(m -> m.cut());
    }

    /** Pastes at every caret (distributing clipboard lines one per caret); returns whether it handled it. */
    boolean multiCaretPaste() {
        return withExtras(m -> m.paste());
    }

    /** Puts the whole current line (including a trailing newline) on the clipboard — the empty-selection
     *  Copy of VS Code's {@code editor.emptySelectionClipboard}. Leaves the document untouched. */
    void copyCurrentLine() {
        CodeArea a = b.focusedArea != null ? b.focusedArea : b.area;
        int p = a.getCurrentParagraph();
        LineClipboard.copy(a, p, b.folds.hiddenRunEnd(p)); // a collapsed fold's header takes its body along
    }

    /** Cuts the whole current line — copies it then deletes the line as one undoable edit. */
    void cutCurrentLine() {
        CodeArea a = b.focusedArea != null ? b.focusedArea : b.area;
        int p = a.getCurrentParagraph();
        LineClipboard.cut(a, p, b.folds.hiddenRunEnd(p));
    }

    /** Collapses any extra carets / box selection back to a single caret. */
    void collapseCarets() {
        if (multiCaret != null) {
            multiCaret.collapse();
        }
        if (multiCaret2 != null) {
            multiCaret2.collapse();
        }
    }
}
