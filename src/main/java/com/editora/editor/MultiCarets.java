package com.editora.editor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import javafx.application.Platform;
import javafx.event.EventDispatcher;
import javafx.event.EventHandler;
import javafx.geometry.Bounds;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.base.Os;
import com.editora.editops.CaretPlans;
import com.editora.editops.Indenter;
import com.editora.editops.LineBlocks;
import com.editora.editops.MultiTab;
import org.fxmisc.richtext.CaretNode;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.Selection;
import org.fxmisc.richtext.model.TwoDimensional.Bias;
import org.fxmisc.richtext.multi.MultiCaretController;
import org.fxmisc.richtext.multi.MultiCaretManager;
import org.reactfx.Subscription;

/**
 * One area's multiple-cursor add-on: the RichTextFX fork's {@link MultiCaretController} plus the Editora-side
 * guards the fork's manager needs.
 *
 * <p><b>Stale anchors.</b> The manager keeps each extra caret's selection anchor as a plain number that only
 * its own edits rewrite. RichTextFX moves the caret and its selection when the document changes, but not
 * that number, so after <em>any other</em> edit — Undo, a command that edits at the primary caret, a
 * language-server edit, a reload — every extra caret believed it had a selection reaching back to where
 * its anchor used to be, and the next key typed over text nobody selected. The manager offers no way to
 * read or reset an anchor, so this class notices an edit that did not come from the manager and rebuilds
 * the extra carets from the positions RichTextFX did keep right ({@link #syncAnchors}) before the manager
 * is next used.
 *
 * <p><b>Whole characters.</b> The manager steps and deletes one UTF-16 unit at a time, which strands a caret
 * inside a surrogate pair and deletes half of one. Backspace, Delete and the horizontal arrow keys are
 * taken here instead and moved by code point, as the single-caret keys are.
 *
 * <p><b>Add caret above/below</b> starts from the outermost caret in that direction rather than from the
 * primary one, so a second press reaches a third line.
 *
 * <p>All methods run on the FX thread.
 */
final class MultiCarets {

    /** The names the fork gives the carets and selections it creates, numbered alike for a pair. */
    private static final String CARET_PREFIX = "multi-caret-";

    private static final String SELECTION_PREFIX = "multi-selection-";

    private static final boolean MAC = Os.isMac();

    private final CodeArea area;
    private final MultiCaretController<?, ?, ?> controller;
    private final MultiCaretManager<?, ?, ?> manager;
    private final EventDispatcher stockDispatcher;
    private final Subscription changes;
    private final EventHandler<KeyEvent> onPressed = this::keyPressed;
    private final EventHandler<KeyEvent> onTyped = this::keyTyped;
    private final MultiTab.CaretEdits tabEdits;
    /** Alt+drag over wrapped paragraphs, which the fork's box selection treats as one line each. */
    private final WrapBoxSelection wrapBox;

    /** Non-zero while the manager itself is editing: that edit leaves every anchor right. */
    private int managerEdit;

    private boolean anchorsStale;
    private boolean syncQueued;

    private MultiCarets(CodeArea area, MultiTab.CaretEdits tabEdits) {
        this.area = area;
        this.tabEdits = tabEdits;
        this.controller = MultiCaretController.install(area);
        this.manager = controller.getManager();
        this.stockDispatcher = area.getEventDispatcher();
        // The fork edits from its own key bindings, which nothing here can wrap; the dispatcher can, so a
        // change made while one of those keys is being delivered is known to be the manager's own.
        area.setEventDispatcher((event, tail) -> {
            boolean managerKey = event instanceof KeyEvent key && manager.hasExtras() && managerEdits(key);
            if (!managerKey) {
                return stockDispatcher.dispatchEvent(event, tail);
            }
            managerEdit++;
            try {
                return stockDispatcher.dispatchEvent(event, tail);
            } finally {
                managerEdit--;
            }
        });
        this.changes = area.multiPlainChanges().subscribe(c -> textChanged());
        area.addEventFilter(KeyEvent.KEY_PRESSED, onPressed);
        area.addEventFilter(KeyEvent.KEY_TYPED, onTyped);
        this.wrapBox = WrapBoxSelection.install(area, manager);
    }

    /** {@code tabEdits} is the buffer's own Tab for one caret, applied here at every caret. */
    static MultiCarets install(CodeArea area, MultiTab.CaretEdits tabEdits) {
        return new MultiCarets(area, tabEdits);
    }

    void dispose() {
        changes.unsubscribe();
        wrapBox.dispose();
        area.removeEventFilter(KeyEvent.KEY_PRESSED, onPressed);
        area.removeEventFilter(KeyEvent.KEY_TYPED, onTyped);
        area.setEventDispatcher(stockDispatcher);
        controller.dispose();
    }

    /** The fork's manager. Used directly only to place carets; edits and moves go through this class. */
    MultiCaretManager<?, ?, ?> getManager() {
        return manager;
    }

    boolean hasExtras() {
        return manager.hasExtras();
    }

    /** Ctrl/Cmd+D: selects the next occurrence of the primary selection as another caret. */
    void addNextOccurrence() {
        syncAnchors(); // it searches from the furthest selection end, anchors included
        if (area.getSelection().getLength() == 0 && !manager.hasExtras()) {
            manager.addNextOccurrence(); // selects the word at the caret: a look at its own line, no search
            return;
        }
        String term = area.getSelectedText();
        if (term.isEmpty()) {
            return;
        }
        List<int[]> all = new ArrayList<>();
        int from = 0;
        for (int[] sel : selections()) {
            int start = Math.min(sel[0], sel[1]);
            int end = Math.max(sel[0], sel[1]);
            all.add(new int[] {start, end});
            from = Math.max(from, end);
        }
        int searchFrom = from;
        // The document is searched off the FX thread, the caret added when that lands if nothing moved (PERF-01).
        CaretLook.then(
                OCCURRENCE_SITE,
                area,
                // Wraps round past every occurrence that has a caret: after the wrap only the first was looked at,
                // so the ones between the document start and the first selection were never reached.
                at -> CaretPlans.nextOccurrence(at.text(), term, searchFrom, all),
                next -> {
                    manager.addCaretWithSelection(next[0], next[1]);
                    area.showParagraphInViewport(
                            area.offsetToPosition(next[1], Bias.Forward).getMajor());
                });
    }

    /** {@link com.editora.perf.BlockingSites} name of Add Caret at Next Occurrence and Skip Occurrence's search. */
    static final String OCCURRENCE_SITE = "MultiCarets.nextOccurrence";

    void collapse() {
        manager.collapseToPrimary();
        anchorsStale = false;
    }

    /** Every caret as {@code {anchor, caret}}: the primary first, then the extras in the order they were added. */
    List<int[]> selections() {
        syncAnchors();
        List<int[]> out = new ArrayList<>();
        out.add(new int[] {area.getAnchor(), area.getCaretPosition()});
        for (Extra x : extras()) {
            out.add(new int[] {x.anchor(), x.caret()});
        }
        return out;
    }

    /**
     * VS Code's Ctrl+K Ctrl+D: moves the most recently added selection on to the next occurrence of the
     * primary selection's text, leaving the one it was on unselected. With no extra carets the primary
     * selection moves. False when there is nothing selected or no other occurrence to move to.
     */
    void skipOccurrence(Consumer<Boolean> moved) {
        syncAnchors();
        String term = area.getSelectedText();
        if (term.isEmpty()) {
            moved.accept(false);
            return;
        }
        List<Extra> extras = extras();
        List<int[]> taken = new ArrayList<>();
        int[] newest;
        if (extras.isEmpty()) {
            newest = new int[] {
                area.getSelection().getStart(), area.getSelection().getEnd()
            };
        } else {
            Extra last = extras.getLast();
            newest = new int[] {Math.min(last.anchor(), last.caret()), Math.max(last.anchor(), last.caret())};
            taken.add(new int[] {
                area.getSelection().getStart(), area.getSelection().getEnd()
            });
            for (Extra x : extras.subList(0, extras.size() - 1)) {
                taken.add(new int[] {x.anchor(), x.caret()});
            }
        }
        // The document is searched off the FX thread; the selection moves when that lands if nothing moved (PERF-01).
        boolean asked = CaretLook.then(
                OCCURRENCE_SITE,
                area,
                at -> {
                    int[] next = CaretPlans.nextOccurrence(at.text(), term, newest[1], taken);
                    return next == null || (next[0] == newest[0] && next[1] == newest[1]) ? new int[0] : next;
                },
                next -> {
                    if (next.length == 0) {
                        moved.accept(false);
                        return;
                    }
                    if (extras.isEmpty()) {
                        area.selectRange(next[0], next[1]);
                    } else {
                        List<Extra> kept = new ArrayList<>(extras.subList(0, extras.size() - 1));
                        kept.add(new Extra(Integer.MAX_VALUE, next[0], next[1]));
                        rebuild(kept);
                    }
                    area.showParagraphInViewport(
                            area.offsetToPosition(next[1], Bias.Forward).getMajor());
                    moved.accept(true);
                });
        if (!asked) {
            moved.accept(true); // the previous press is still searching: nothing to say yet
        }
    }

    /** VS Code's Ctrl+U: removes the extra caret added last. False when there is only the primary caret. */
    boolean undoLastCaret() {
        syncAnchors();
        List<Extra> extras = extras();
        if (extras.isEmpty()) {
            return false;
        }
        rebuild(new ArrayList<>(extras.subList(0, extras.size() - 1)));
        return true;
    }

    // --- Anchors ---------------------------------------------------------------------------------

    private void textChanged() {
        if (managerEdit > 0 || !manager.hasExtras()) {
            return;
        }
        anchorsStale = true;
        if (!syncQueued) { // also tidy up soon, so carets a big edit piled onto one spot merge without a key
            syncQueued = true;
            Platform.runLater(() -> {
                syncQueued = false;
                syncAnchors();
            });
        }
    }

    /**
     * Whether the fork's own bindings edit on this key while extra carets exist — the bindings of its
     * {@code MultiCaretInputMap}, modifier for modifier. Anything else that changes the text during the key
     * (the stock handler for Shift+Enter, say) edits at the primary caret only and must count as foreign.
     */
    static boolean managerEdits(KeyEvent e) {
        if (e.getEventType() == KeyEvent.KEY_TYPED) {
            String ch = e.getCharacter();
            return ch != null
                    && !ch.isEmpty()
                    && ch.charAt(0) >= 0x20
                    && ch.charAt(0) != 0x7F
                    && !e.isControlDown()
                    && !e.isMetaDown();
        }
        if (e.getEventType() != KeyEvent.KEY_PRESSED) {
            return false;
        }
        boolean none = !e.isShiftDown() && !e.isControlDown() && !e.isAltDown() && !e.isMetaDown();
        // The fork's word-delete modifier: Option on macOS, the shortcut key elsewhere.
        boolean wordOnly = !e.isShiftDown()
                && (MAC
                        ? e.isAltDown() && !e.isControlDown() && !e.isMetaDown()
                        : e.isShortcutDown() && !e.isAltDown());
        return switch (e.getCode()) {
            case ENTER, TAB -> none;
            case BACK_SPACE, DELETE -> none || wordOnly;
            case V, X -> e.isShortcutDown() && !e.isShiftDown();
            default -> false;
        };
    }

    /** One extra caret: where its selection is anchored and where the caret is. */
    private record Extra(int id, int anchor, int caret) {}

    /** The extra carets as RichTextFX tracks them, in the order they were created. */
    private List<Extra> extras() {
        List<Extra> out = new ArrayList<>(manager.extraCount());
        Map<String, Selection<?, ?, ?>> selections = new HashMap<>();
        for (Selection<?, ?, ?> s : area.getSelectionSet()) {
            String name = s.getSelectionName();
            if (name != null && name.startsWith(SELECTION_PREFIX)) {
                selections.put(name.substring(SELECTION_PREFIX.length()), s);
            }
        }
        for (CaretNode c : area.getCaretSet()) {
            String name = c.getCaretName();
            if (name == null || !name.startsWith(CARET_PREFIX)) {
                continue;
            }
            String id = name.substring(CARET_PREFIX.length());
            int caret = c.getPosition();
            int anchor = caret;
            Selection<?, ?, ?> s = selections.get(id);
            if (s != null && s.getLength() > 0) {
                // The caret sits at one end of its selection; the anchor is the other. A caret an edit
                // pushed off both ends has no meaningful selection left.
                if (caret == s.getEndPosition()) {
                    anchor = s.getStartPosition();
                } else if (caret == s.getStartPosition()) {
                    anchor = s.getEndPosition();
                }
            }
            out.add(new Extra(parseId(id), anchor, caret));
        }
        out.sort(Comparator.comparingInt(Extra::id));
        return out;
    }

    private static int parseId(String id) {
        try {
            return Integer.parseInt(id);
        } catch (NumberFormatException e) {
            return Integer.MAX_VALUE;
        }
    }

    /** Replaces the extra carets with {@code extras}, which gives every one a fresh, correct anchor. */
    private void rebuild(List<Extra> extras) {
        int length = area.getLength();
        manager.collapseToPrimary();
        for (Extra x : extras) {
            manager.addCaretWithSelection(Math.clamp(x.anchor(), 0, length), Math.clamp(x.caret(), 0, length));
        }
        manager.mergeCoincident();
        anchorsStale = false;
    }

    /** Makes the manager's anchors match the document again after an edit it did not make. Cheap otherwise. */
    void syncAnchors() {
        if (!anchorsStale) {
            return;
        }
        if (manager.hasExtras()) {
            rebuild(extras());
        }
        anchorsStale = false;
    }

    /** Runs a manager edit: anchors are made right first, and the change it makes is not taken as foreign. */
    private void edit(Runnable op) {
        syncAnchors();
        managerEdit++;
        try {
            op.run();
        } finally {
            managerEdit--;
        }
    }

    /**
     * Runs {@code op} — Undo or Redo — keeping the primary caret with its text. RichTextFX puts the primary
     * caret at the end of the last change it replays, which with several carets is some other caret's place:
     * two carets then sat on one spot and the primary's own was lost.
     */
    void keepingPrimary(Runnable op) {
        if (!manager.hasExtras()) {
            op.run();
            return;
        }
        // Not added to the area: a caret follows the document's edits from the moment it is created.
        CaretNode marker = new CaretNode("editora-primary-marker", area, area.getCaretPosition());
        int at;
        try {
            op.run();
        } finally {
            at = marker.getPosition();
            marker.dispose();
        }
        area.moveTo(Math.clamp(at, 0, area.getLength()));
        anchorsStale = true;
        syncAnchors();
    }

    // --- Clipboard ---------------------------------------------------------------------------------

    /** Whether any caret, primary or extra, has text selected. */
    boolean anySelection() {
        if (area.getSelection().getLength() > 0) {
            return true;
        }
        for (Selection<?, ?, ?> s : area.getSelectionSet()) {
            String name = s.getSelectionName();
            if (name != null && name.startsWith(SELECTION_PREFIX) && s.getLength() > 0) {
                return true;
            }
        }
        return false;
    }

    void copy() {
        syncAnchors();
        manager.copy();
    }

    void cut() {
        edit(manager::cut);
    }

    void paste() {
        edit(manager::paste);
    }

    // --- Movement and deletion by whole character ---------------------------------------------------

    void moveHorizontal(int amount, boolean byWord, boolean select) {
        syncAnchors();
        manager.moveHorizontal(amount, byWord, select);
        if (!byWord) {
            leaveSurrogatePairs(amount > 0);
        }
        if (select) {
            mergeOverlapping();
        }
    }

    void moveVertical(boolean down, boolean select) {
        syncAnchors();
        manager.moveVertical(down, select);
        if (select) {
            mergeOverlapping();
        }
    }

    void moveLineBoundary(boolean toEnd, boolean select) {
        syncAnchors();
        manager.moveLineBoundary(toEnd, select);
        if (select) {
            mergeOverlapping();
        }
    }

    /**
     * Merges selections that a selecting move made overlap into one, as VS Code does: the fork's manager merges only
     * carets on the same spot, so typing over {@code 0-3} and {@code 2-5} left half of the second behind. The merged
     * selection keeps the primary's direction when the primary is in it (else the first one's), so the caret stays
     * at the end that was moving. Nothing is rebuilt when no two overlap.
     */
    void mergeOverlapping() {
        if (!manager.hasExtras()) {
            return;
        }
        List<Extra> extras = extras();
        int count = extras.size() + 1;
        int[][] spans = new int[count][]; // {start, end, index}: index -1 is the primary
        spans[0] = span(area.getAnchor(), area.getCaretPosition(), -1);
        for (int i = 0; i < extras.size(); i++) {
            spans[i + 1] = span(extras.get(i).anchor(), extras.get(i).caret(), i);
        }
        Arrays.sort(spans, Comparator.comparingInt((int[] a) -> a[0]).thenComparingInt(a -> a[1]));
        boolean overlap = false;
        for (int i = 1; i < count && !overlap; i++) {
            overlap = spans[i][0] < spans[i - 1][1];
        }
        if (!overlap) {
            return;
        }
        List<Extra> kept = new ArrayList<>();
        int i = 0;
        while (i < count) {
            int start = spans[i][0];
            int end = spans[i][1];
            int lead = spans[i][2];
            boolean primary = lead == -1;
            int j = i + 1;
            for (; j < count && spans[j][0] < end; j++) {
                end = Math.max(end, spans[j][1]);
                primary |= spans[j][2] == -1;
            }
            boolean forward = primary
                    ? area.getCaretPosition() >= area.getAnchor()
                    : extras.get(lead).caret() >= extras.get(lead).anchor();
            int anchor = forward ? start : end;
            int caret = forward ? end : start;
            if (primary) {
                area.selectRange(anchor, caret);
            } else {
                kept.add(new Extra(extras.get(lead).id(), anchor, caret));
            }
            i = j;
        }
        kept.sort(Comparator.comparingInt(Extra::id));
        rebuild(kept);
    }

    private static int[] span(int anchor, int caret, int index) {
        return new int[] {Math.min(anchor, caret), Math.max(anchor, caret), index};
    }

    /** True when {@code pos} falls between the two halves of a surrogate pair. */
    private boolean splitsPair(int pos) {
        if (pos <= 0 || pos >= area.getLength()) {
            return false;
        }
        String around = area.getText(pos - 1, pos + 1);
        return Character.isHighSurrogate(around.charAt(0)) && Character.isLowSurrogate(around.charAt(1));
    }

    /** After a one-unit move: carries any caret that stopped inside a surrogate pair on across it. */
    private void leaveSurrogatePairs(boolean forward) {
        int step = forward ? 1 : -1;
        int primary = area.getCaretPosition();
        if (splitsPair(primary)) {
            int anchor = area.getAnchor();
            // A collapsed caret stays collapsed; an extended selection keeps its anchor.
            area.selectRange(anchor == primary ? primary + step : anchor, primary + step);
        }
        List<Extra> extras = null;
        if (manager.hasExtras()) {
            List<Extra> now = extras();
            for (int i = 0; i < now.size(); i++) {
                Extra x = now.get(i);
                if (splitsPair(x.caret())) {
                    if (extras == null) {
                        extras = new ArrayList<>(now);
                    }
                    int moved = x.caret() + step;
                    extras.set(i, new Extra(x.id(), x.anchor() == x.caret() ? moved : x.anchor(), moved));
                }
            }
        }
        if (extras != null) {
            rebuild(extras);
        } else {
            manager.mergeCoincident();
        }
    }

    /**
     * Backspace ({@code forward == false}) or Delete at every caret. A caret with nothing selected first
     * selects the whole code point beside it when that is a surrogate pair, so the manager — which removes a
     * selection whole but otherwise one UTF-16 unit — never leaves half a character behind.
     */
    void deleteChar(boolean forward) {
        syncAnchors();
        int length = area.getLength();
        int primary = area.getCaretPosition();
        if (area.getSelection().getLength() == 0) {
            int other = pairEdge(primary, forward, length);
            if (other != primary) {
                area.selectRange(other, primary);
            }
        }
        List<Extra> extras = null;
        List<Extra> now = extras();
        for (int i = 0; i < now.size(); i++) {
            Extra x = now.get(i);
            int other = x.anchor() == x.caret() ? pairEdge(x.caret(), forward, length) : x.caret();
            if (other != x.caret()) {
                if (extras == null) {
                    extras = new ArrayList<>(now);
                }
                extras.set(i, new Extra(x.id(), other, x.caret()));
            }
        }
        if (extras != null) {
            rebuild(extras);
        }
        edit(forward ? manager::deleteNextChar : manager::deletePrevChar);
    }

    /** The far edge of the surrogate pair next to {@code pos} in the given direction, else {@code pos}. */
    private int pairEdge(int pos, boolean forward, int length) {
        if (forward) {
            return pos + 2 <= length && splitsPair(pos + 1) ? pos + 2 : pos;
        }
        return pos >= 2 && splitsPair(pos - 1) ? pos - 2 : pos;
    }

    private void keyTyped(KeyEvent e) {
        if (manager.hasExtras()) {
            syncAnchors(); // before the fork's binding types at every caret
        }
    }

    private void keyPressed(KeyEvent e) {
        if (e.isConsumed()) {
            return;
        }
        KeyCode code = e.getCode();
        boolean vertical = code == KeyCode.UP || code == KeyCode.DOWN;
        if (vertical && e.isAltDown() && e.isShortcutDown() && !e.isShiftDown()) {
            addCaretOnNextLine(code == KeyCode.DOWN); // the fork's own chord, which starts from the primary caret
            e.consume();
            return;
        }
        if (!manager.hasExtras()) {
            return;
        }
        syncAnchors(); // before any binding of the fork's acts on this key
        if (!manager.hasExtras() || e.isControlDown() || e.isAltDown() || e.isMetaDown()) {
            return;
        }
        switch (code) {
            case LEFT -> moveHorizontal(-1, false, e.isShiftDown());
            case RIGHT -> moveHorizontal(1, false, e.isShiftDown());
            case BACK_SPACE, DELETE -> {
                if (e.isShiftDown() || !area.isEditable()) {
                    return;
                }
                deleteChar(code == KeyCode.DELETE);
            }
            case TAB -> {
                if (!tab(e.isShiftDown())) {
                    return; // read-only or a huge file: the key stays whatever it was
                }
            }
            default -> {
                return;
            }
        }
        e.consume();
    }

    // --- Tab ---------------------------------------------------------------------------------------

    /**
     * Tab ({@code shift == false}) or Shift-Tab at every caret: the buffer's own Tab — indent the selected
     * lines, indent or dedent the caret's line, insert one indent unit — as one undoable edit. The fork types
     * a literal tab character at every caret and ignores Shift-Tab. Returns false when Tab does not apply.
     */
    boolean tab(boolean shift) {
        if (tabEdits == null || !manager.hasExtras() || !area.isEditable()) {
            return false;
        }
        MultiTab.CaretEdits edits = tabEdits;
        List<int[]> carets = selections();
        if (!selectionsShareLines(carets)) {
            return applyAtEachCaret(edits, shift);
        }
        AtomicBoolean declined = new AtomicBoolean();
        MultiTab.Plan plan = LineBlocks.rewrite(area.getText(), carets, (s, e) -> {
            Indenter.TabEdit edit = edits.edit(s, e, shift);
            declined.compareAndSet(false, edit == null);
            return edit;
        });
        if (declined.get()) {
            return false;
        }
        apply(plan);
        return true;
    }

    /**
     * Runs {@code edits} — what one caret's command does to its selection — at every caret, the primary and
     * the extras, as one undoable edit (see {@link MultiTab#plan}). False when {@code edits} declines a caret.
     */
    boolean applyAtEachCaret(MultiTab.CaretEdits edits, boolean shift) {
        syncAnchors();
        List<Extra> extras = extras();
        List<int[]> carets = new ArrayList<>(extras.size() + 1);
        carets.add(new int[] {area.getAnchor(), area.getCaretPosition()});
        for (Extra x : extras) {
            carets.add(new int[] {x.anchor(), x.caret()});
        }
        MultiTab.Plan plan = MultiTab.plan(carets, shift, edits);
        if (plan == null) {
            return false;
        }
        apply(plan);
        return true;
    }

    /**
     * Makes {@code plan}'s changes as one undoable edit and puts every caret where it says: its first range is the
     * primary's, then the extras' in the order of {@link #selections()}, which it was planned from.
     */
    void apply(MultiTab.Plan plan) {
        syncAnchors();
        List<Extra> extras = extras();
        if (!plan.changes().isEmpty()) {
            var change = area.createMultiChange(plan.changes().size());
            for (MultiTab.Change c : plan.changes()) {
                change.replaceText(c.from(), c.to(), c.replacement()); // relative: old-text offsets, ascending
            }
            edit(change::commit);
        }
        MultiTab.Range primary = plan.ranges().get(0);
        area.selectRange(primary.anchor(), primary.caret());
        List<Extra> moved = new ArrayList<>(extras.size());
        for (int i = 0; i < extras.size(); i++) {
            MultiTab.Range r = plan.ranges().get(i + 1);
            moved.add(new Extra(extras.get(i).id(), r.anchor(), r.caret()));
        }
        rebuild(moved);
        mergeOverlapping(); // two carets in one word, cased and selected: one selection
    }

    /**
     * Whether a selection of several lines shares a line with another caret: Tab then indents each line once, and
     * the carets cannot be taken one by one.
     */
    private boolean selectionsShareLines(List<int[]> carets) {
        boolean several = false;
        int[][] lines = new int[carets.size()][];
        for (int i = 0; i < lines.length; i++) {
            int lo = Math.min(carets.get(i)[0], carets.get(i)[1]);
            int hi = Math.max(carets.get(i)[0], carets.get(i)[1]);
            int first = area.offsetToPosition(lo, Bias.Forward).getMajor();
            var end = area.offsetToPosition(hi, Bias.Forward);
            int last = hi > lo && end.getMinor() == 0 ? end.getMajor() - 1 : end.getMajor();
            lines[i] = new int[] {first, last};
            several |= last > first;
        }
        if (!several) {
            return false;
        }
        Arrays.sort(lines, Comparator.comparingInt((int[] l) -> l[0]).thenComparingInt(l -> l[1]));
        for (int i = 1; i < lines.length; i++) {
            if (lines[i][0] <= lines[i - 1][1]) {
                return true;
            }
        }
        return false;
    }

    // --- Add caret above / below ---------------------------------------------------------------------

    /**
     * Adds a caret one line below ({@code down}) or above the outermost caret in that direction, in the
     * primary caret's column. The fork's own version measures from the primary caret every time, so its
     * second press lands on the caret the first one added and does nothing.
     */
    void addCaretOnNextLine(boolean down) {
        syncAnchors();
        CaretNode primary = area.getCaretSelectionBind().getUnderlyingCaret();
        CaretNode edge = primary;
        for (CaretNode c : area.getCaretSet()) {
            String name = c.getCaretName();
            if (name == null || !name.startsWith(CARET_PREFIX)) {
                continue;
            }
            if (down ? c.getPosition() > edge.getPosition() : c.getPosition() < edge.getPosition()) {
                edge = c;
            }
        }
        int target = hitNextLine(primary, edge, down);
        if (target < 0) { // the edge caret is scrolled out of view: no geometry, so go by paragraph and column
            int paragraph = edge.getParagraphIndex() + (down ? 1 : -1);
            if (paragraph < 0 || paragraph >= area.getParagraphs().size()) {
                return;
            }
            int column = wholeCharacterColumn(area.getText(paragraph), primary.getColumnPosition());
            target = area.getAbsolutePosition(paragraph, column);
            area.showParagraphInViewport(paragraph);
        }
        boolean above = target < edge.getPosition();
        if (target == edge.getPosition() || above == down) {
            return; // no further line that way
        }
        manager.addCaretAt(target);
    }

    /**
     * {@code column} clamped to {@code line} and moved off the middle of a surrogate pair. A column counts
     * UTF-16 chars, so the same column on another line can fall between the two halves of an emoji; a caret
     * there splits the character with whatever is typed, and the halves cannot be saved in any encoding.
     */
    static int wholeCharacterColumn(String line, int column) {
        int clamped = Math.max(0, Math.min(column, line.length()));
        boolean insidePair = clamped > 0
                && clamped < line.length()
                && Character.isHighSurrogate(line.charAt(clamped - 1))
                && Character.isLowSurrogate(line.charAt(clamped));
        return insidePair ? clamped - 1 : clamped;
    }

    /** The offset one visual line beyond {@code edge}, at {@code primary}'s x; -1 when it cannot be measured. */
    private int hitNextLine(CaretNode primary, CaretNode edge, boolean down) {
        Optional<Bounds> edgeScreen = area.getCaretBoundsOnScreen(edge);
        Optional<Bounds> primaryScreen = area.getCaretBoundsOnScreen(primary);
        if (edgeScreen.isEmpty() || primaryScreen.isEmpty()) {
            return -1;
        }
        Bounds at = area.screenToLocal(edgeScreen.get());
        Bounds column = area.screenToLocal(primaryScreen.get());
        if (at == null || column == null) {
            return -1;
        }
        double h = Math.max(1, at.getHeight());
        double y = down ? at.getMaxY() + h * 0.5 : at.getMinY() - h * 0.5;
        if (y < 0 || y > area.getHeight()) {
            return -1; // past the viewport edge: a hit there answers with the last visible line
        }
        return area.hit(column.getMinX(), y).getInsertionIndex();
    }
}
