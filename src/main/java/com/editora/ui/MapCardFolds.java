package com.editora.ui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import com.editora.fold.FoldRegions;
import org.fxmisc.richtext.CodeArea;
import org.jspecify.annotations.Nullable;

/**
 * Folding in a Project Map card's read-only text (Map gaps round 4, item 6): a block folds to its first line, so more of
 * a class fits in a card. The editor's fold commands typed in a card — Toggle Fold, Fold, Unfold, Fold All, Unfold All
 * — act on the card's text, never on the active editor tab's; the card's gutter has the editor's chevrons; and Fold All
 * folds the bodies (the methods of a class, the functions of a file) and keeps the declarations they sit in open, so
 * what is left is the shape of the code. The regions are the editor's own heuristic ones ({@link FoldRegions}) found in
 * the text the card shows, so a declaration card's paragraph 0 is its first line.
 *
 * <p>Folding is the {@link CodeArea}'s: the hidden paragraphs carry its {@code collapse} paragraph style. A card that
 * puts a style of its own on a paragraph (the debugger's execution line) reveals it first ({@link #reveal}) and keeps
 * {@code collapse} where it clears one ({@link #keepCollapse}).
 */
final class MapCardFolds {

    static final String TOGGLE = "view.toggleFold";
    static final String FOLD = "view.fold";
    static final String UNFOLD = "view.unfold";
    static final String FOLD_ALL = "view.foldAll";
    static final String UNFOLD_ALL = "view.unfoldAll";

    /** The editor's fold commands a focused card runs on its own text, whatever keys the keymap gives them. */
    static final Set<String> COMMANDS = Set.of(TOGGLE, FOLD, UNFOLD, FOLD_ALL, UNFOLD_ALL);

    /** Languages whose file is usually one type: Fold All keeps its body open and folds what is in it. */
    static final Set<String> TYPE_BODY_LANGUAGES = Set.of("java", "kotlin", "scala", "groovy", "csharp");

    /** The paragraph style the {@link CodeArea} hides a folded paragraph with. */
    static final String COLLAPSE = "collapse";

    /** What the folds need to know of their card. */
    interface Card {
        /** The text the card shows now. */
        String text();

        /** The card's language id ({@code LanguageRegistry}), or "plaintext". */
        String language();

        /** Whether the card shows text that can be folded (not an image, a folder or a missing file). */
        boolean textShown();

        /** The folds changed: the gutter's chevrons are drawn again. */
        void foldsChanged();
    }

    private final CodeArea editor;
    private final Card card;

    private List<FoldRegions.Region> regions = List.of();
    private @Nullable String regionsText;
    private String regionsLanguage = "";
    /** The first lines of the regions folded here (inner ones folded with an outer one are dropped from it). */
    private final TreeSet<Integer> folded = new TreeSet<>();

    MapCardFolds(CodeArea editor, Card card) {
        this.editor = editor;
        this.card = card;
    }

    // --- What folds ---------------------------------------------------------------------------------------------

    /** The card's foldable regions, of more than one line, found again when its text or language changes. */
    List<FoldRegions.Region> regions() {
        String text = card.text();
        String language = card.language();
        if (!text.equals(regionsText) || !language.equals(regionsLanguage)) {
            regions = FoldRegions.detect(text, language).stream()
                    .filter(region -> region.endLine() > region.startLine())
                    .toList();
            regionsText = text;
            regionsLanguage = language;
        }
        return regions;
    }

    /** The region that starts on {@code paragraph}, the outermost when several do; null when none does. */
    FoldRegions.@Nullable Region startingAt(int paragraph) {
        FoldRegions.Region found = null;
        for (FoldRegions.Region region : regions()) {
            if (region.startLine() == paragraph && (found == null || region.endLine() > found.endLine())) {
                found = region;
            }
        }
        return found;
    }

    /** Whether the card shows text with a fold in it: its gutter has the chevron column. */
    boolean textShownWithRegions() {
        return card.textShown() && !regions().isEmpty();
    }

    /** Whether a fold starts on {@code paragraph}: its gutter row has a chevron. */
    boolean isHeader(int paragraph) {
        return startingAt(paragraph) != null;
    }

    /** Whether the region starting on {@code paragraph} is folded: the line after it is hidden. */
    boolean isFolded(int paragraph) {
        int next = paragraph + 1;
        return folded.contains(paragraph) && next < editor.getParagraphs().size() && editor.isFolded(next);
    }

    /** The first lines of the folded regions, in order. For tests. */
    List<Integer> foldedHeaders() {
        return folded.stream().filter(this::isFolded).toList();
    }

    /**
     * What Fold All folds in {@code regions} (each of more than one line) of a text of {@code paragraphs} lines, in
     * {@code language}: every region in a region kept open, and every outermost region not kept open. An outermost
     * region is kept open when it holds others and is a type's body ({@link #TYPE_BODY_LANGUAGES}) or spans the text
     * (a declaration card's own declaration): its methods fold, it does not. Pure.
     */
    static List<FoldRegions.Region> bodies(List<FoldRegions.Region> regions, String language, int paragraphs) {
        List<FoldRegions.Region> out = new ArrayList<>();
        for (FoldRegions.Region region : regions) {
            FoldRegions.Region parent = parent(regions, region);
            if (parent == null
                    ? !keptOpen(regions, region, language, paragraphs)
                    : isTop(regions, parent) && keptOpen(regions, parent, language, paragraphs)) {
                out.add(region);
            }
        }
        out.sort(Comparator.comparingInt(FoldRegions.Region::startLine));
        return out;
    }

    private static boolean keptOpen(
            List<FoldRegions.Region> regions, FoldRegions.Region region, String language, int paragraphs) {
        boolean holds = regions.stream().anyMatch(other -> other != region && contains(region, other));
        boolean spans = region.startLine() == 0 && region.endLine() >= paragraphs - 2;
        return holds && (TYPE_BODY_LANGUAGES.contains(language) || spans);
    }

    private static boolean isTop(List<FoldRegions.Region> regions, FoldRegions.Region region) {
        return parent(regions, region) == null;
    }

    /** The smallest region of {@code regions} that holds {@code region} and is not it, or null. */
    private static FoldRegions.@Nullable Region parent(List<FoldRegions.Region> regions, FoldRegions.Region region) {
        FoldRegions.Region best = null;
        for (FoldRegions.Region other : regions) {
            if (other != region
                    && !other.equals(region)
                    && contains(other, region)
                    && (best == null || other.endLine() - other.startLine() < best.endLine() - best.startLine())) {
                best = other;
            }
        }
        return best;
    }

    private static boolean contains(FoldRegions.Region outer, FoldRegions.Region inner) {
        return outer.startLine() <= inner.startLine()
                && inner.endLine() <= outer.endLine()
                && !(outer.startLine() == inner.startLine() && outer.endLine() == inner.endLine());
    }

    /** The innermost region holding {@code paragraph} (its first line included), or null. */
    private FoldRegions.@Nullable Region around(int paragraph) {
        FoldRegions.Region best = null;
        for (FoldRegions.Region region : regions()) {
            if (region.startLine() <= paragraph
                    && paragraph <= region.endLine()
                    && (best == null || region.endLine() - region.startLine() < best.endLine() - best.startLine())) {
                best = region;
            }
        }
        return best;
    }

    // --- Folding ------------------------------------------------------------------------------------------------

    /** Runs one of the editor's fold {@link #COMMANDS} at the card's caret; false for any other command. */
    boolean run(String commandId) {
        if (!COMMANDS.contains(commandId)) {
            return false;
        }
        if (!card.textShown() || editor.getLength() == 0) {
            return true; // taken all the same: never the active editor tab's
        }
        int paragraph = editor.getCurrentParagraph();
        switch (commandId) {
            case TOGGLE -> toggleAt(paragraph);
            case FOLD -> {
                FoldRegions.Region region = isFolded(paragraph) ? null : regionAt(paragraph);
                if (region != null) {
                    foldAll(List.of(region));
                }
            }
            case UNFOLD -> {
                if (isFolded(paragraph)) {
                    unfold(paragraph);
                }
            }
            case FOLD_ALL -> foldBodies();
            default -> unfoldAll();
        }
        return true;
    }

    /** The region Fold and Toggle Fold act on at {@code paragraph}: the one starting there, else the innermost around it. */
    private FoldRegions.@Nullable Region regionAt(int paragraph) {
        FoldRegions.Region starting = startingAt(paragraph);
        return starting != null ? starting : around(paragraph);
    }

    /** Toggle Fold at {@code paragraph}: a folded header unfolds, else the region there folds. */
    void toggleAt(int paragraph) {
        if (isFolded(paragraph)) {
            unfold(paragraph);
            return;
        }
        FoldRegions.Region region = regionAt(paragraph);
        if (region != null) {
            foldAll(List.of(region));
        }
    }

    /** A click on the chevron of the region starting on {@code header}: it folds, or unfolds. */
    void toggleHeader(int header) {
        if (isFolded(header)) {
            unfold(header);
            return;
        }
        FoldRegions.Region region = startingAt(header);
        if (region != null) {
            foldAll(List.of(region));
        }
    }

    /** Fold All in a card: the bodies fold, the declarations around them stay open ({@link #bodies}). */
    void foldBodies() {
        foldAll(bodies(regions(), card.language(), editor.getParagraphs().size()));
    }

    /** Unfold All: every fold opens. */
    void unfoldAll() {
        if (folded.isEmpty()) {
            return;
        }
        for (int header : List.copyOf(folded.descendingSet())) {
            unfoldQuietly(header);
        }
        card.foldsChanged();
    }

    /** Opens the folds that hide {@code paragraph}, so it shows (the debugger's line, a find's match). */
    void reveal(int paragraph) {
        boolean changed = false;
        for (int header : List.copyOf(folded.descendingSet())) {
            FoldRegions.Region region = startingAt(header);
            if (region != null && header < paragraph && paragraph <= region.endLine() && isFolded(header)) {
                unfoldQuietly(header);
                changed = true;
            }
        }
        if (changed) {
            card.foldsChanged();
        }
    }

    /**
     * The card's text changed: the folds whose first lines still start a region fold again, the rest are forgotten.
     * The paragraphs the change left alone kept their styles, so each is opened first.
     */
    void textChanged() {
        if (folded.isEmpty()) {
            return;
        }
        List<Integer> before = List.copyOf(folded);
        folded.clear();
        int paragraphs = editor.getParagraphs().size();
        for (int header : before) {
            if (header + 1 < paragraphs) {
                editor.unfoldParagraphs(header);
            }
        }
        List<FoldRegions.Region> again = new ArrayList<>();
        for (int header : before) {
            FoldRegions.Region region = startingAt(header);
            if (region != null) {
                again.add(region);
            }
        }
        foldAll(again);
        card.foldsChanged();
    }

    /** {@code style} of a paragraph about to be given a style of its own, with {@link #COLLAPSE} kept if it had it. */
    static List<String> keepCollapse(java.util.@Nullable Collection<String> had, List<String> style) {
        if (had == null || !had.contains(COLLAPSE) || style.contains(COLLAPSE)) {
            return style;
        }
        List<String> kept = new ArrayList<>(style);
        kept.add(COLLAPSE);
        return kept;
    }

    private void foldAll(List<FoldRegions.Region> toFold) {
        if (toFold.isEmpty()) {
            return;
        }
        int anchor = editor.getAnchor();
        int caret = editor.getCaretPosition();
        int top = firstVisible();
        boolean changed = false;
        for (FoldRegions.Region region : toFold) {
            int header = region.startLine();
            if (isFolded(header) || insideFold(header)) {
                continue; // folded already, or hidden by an outer fold
            }
            int last = Math.min(region.endLine(), editor.getParagraphs().size() - 1);
            if (last <= header) {
                continue;
            }
            folded.removeIf(inner -> inner > header && inner <= last); // they open and close with this one now
            editor.foldParagraphs(header, last);
            folded.add(header);
            changed = true;
        }
        if (changed) {
            settle(anchor, caret, top);
            card.foldsChanged();
        }
    }

    private void unfold(int header) {
        int anchor = editor.getAnchor();
        int caret = editor.getCaretPosition();
        int top = firstVisible();
        unfoldQuietly(header);
        settle(anchor, caret, top);
        card.foldsChanged();
    }

    private void unfoldQuietly(int header) {
        if (header + 1 < editor.getParagraphs().size() && editor.isFolded(header + 1)) {
            editor.unfoldParagraphs(header);
        }
        FoldRegions.Region region = startingAt(header);
        int last = region == null ? header : region.endLine();
        folded.removeIf(inner -> inner >= header && inner <= last);
    }

    /** Whether {@code paragraph} is hidden in a fold of this card. */
    private boolean insideFold(int paragraph) {
        return paragraph < editor.getParagraphs().size() && editor.isFolded(paragraph);
    }

    /**
     * After folding or unfolding: the caret goes back where it was — or, hidden now, to the start of the fold's first
     * line — and the card's first visible line stays where it was (folding is a styled replace, which scrolls).
     */
    private void settle(int anchor, int caret, int top) {
        int length = editor.getLength();
        int at = Math.min(caret, length);
        int paragraph = editor.offsetToPosition(at, org.fxmisc.richtext.model.TwoDimensional.Bias.Forward)
                .getMajor();
        if (insideFold(paragraph)) {
            int header = folded.headSet(paragraph, false).isEmpty()
                    ? 0
                    : folded.headSet(paragraph, false).last();
            editor.moveTo(header, 0);
        } else {
            editor.selectRange(Math.min(anchor, length), at);
        }
        if (top >= 0 && top < editor.getParagraphs().size() && !insideFold(top)) {
            editor.showParagraphAtTop(top);
        }
    }

    private int firstVisible() {
        try {
            return editor.firstVisibleParToAllParIndex();
        } catch (RuntimeException notLaidOut) {
            return -1;
        }
    }
}
