package com.editora.editor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableSet;
import java.util.TreeSet;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import java.util.function.Predicate;

import javafx.css.PseudoClass;
import javafx.geometry.Point2D;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;

import com.editora.text.ColorSwatch;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.Inlay;
import org.fxmisc.richtext.model.PlainTextChange;
import org.fxmisc.richtext.model.TwoDimensional;
import org.jspecify.annotations.Nullable;

/**
 * What a buffer draws inline between its characters without it being text: the language server's inlay hints and
 * colour swatches, the code lenses after their lines (kept on their declarations through edits, clickable, lit on
 * hover), and a {@code .http} request's last result. One inlay factory per view reads the current maps, so a new
 * set is a map swap plus a refresh.
 */
final class BufferInlays {

    private final EditorBuffer b;

    BufferInlays(EditorBuffer b) {
        this.b = b;
    }

    /** The document version the hints were set at. */
    private long hintsVersion = -1;

    /**
     * 0-based line → its hints that say something when hovered, go somewhere when Ctrl/Cmd-clicked, or are written
     * into the code on a double-click.
     */
    private Map<Integer, List<EditorBuffer.InlayHint>> richHintsByLine = Map.of();

    private EditorBuffer.@Nullable InlayHintNavigator hintNavigator;

    void setInlayHintNavigator(EditorBuffer.@Nullable InlayHintNavigator navigator) {
        this.hintNavigator = navigator;
    }

    private static final String INLAY_HINT_STYLE = "inlay-hint";

    /** The tooltip of the hint under the pointer, shown while it is there. */
    private javafx.scene.control.@Nullable Tooltip hintTip;

    private EditorBuffer.@Nullable InlayHint hoveredHint;

    /**
     * The hint the pointer is over, of those with a tooltip or a target, or null: the node under the point styled
     * as a hint, matched on its line by its label (the drawn nodes are the labels). Pure but for the scene lookup.
     */
    private EditorBuffer.@Nullable InlayHint hintAt(CodeArea a, MouseEvent e) {
        if (richHintsByLine.isEmpty()) {
            return null;
        }
        List<EditorBuffer.InlayHint> onLine = richHintsByLine.get(lensLineAt(a, e));
        if (onLine == null) {
            return null;
        }
        Node node = labelAt(a, e.getSceneX(), e.getSceneY(), INLAY_HINT_STYLE);
        String text = node instanceof javafx.scene.text.Text t
                ? t.getText()
                : node instanceof javafx.scene.control.Labeled l ? l.getText() : null;
        if (text == null) {
            return null;
        }
        return hintLabelled(onLine, text);
    }

    /** The hint of {@code onLine} drawn as {@code text} (its label, padding and all), or null. Pure. */
    static EditorBuffer.@Nullable InlayHint hintLabelled(List<EditorBuffer.InlayHint> onLine, String text) {
        for (EditorBuffer.InlayHint h : onLine) {
            if (h.label().equals(text) || h.label().strip().equals(text.strip())) {
                return h;
            }
        }
        return null;
    }

    private void hoverHint(CodeArea a, MouseEvent e, EditorBuffer.@Nullable InlayHint hint) {
        if (hint == hoveredHint) {
            return;
        }
        hoveredHint = hint;
        if (hintTip != null) {
            hintTip.hide();
        }
        String text = hint == null ? null : hintTipText(hint);
        if (text == null) {
            return;
        }
        if (hintTip == null) {
            hintTip = ControlNames.tooltip(); // the app's tooltip, its delays and look
            hintTip.setWrapText(true);
            hintTip.setMaxWidth(560);
        }
        hintTip.setText(text);
        hintTip.show(a, e.getScreenX() + 12, e.getScreenY() + 16);
    }

    /**
     * What hovering {@code hint} says: its tooltip, then what Ctrl/Cmd-click and a double-click on it do, where they
     * do anything; null when it says nothing (no tooltip and no edits). Pure.
     */
    static @Nullable String hintTipText(EditorBuffer.InlayHint hint) {
        if (hint.tooltip() == null && hint.edits().isEmpty()) {
            return null;
        }
        StringBuilder text = new StringBuilder(hint.tooltip() == null ? "" : hint.tooltip());
        if (hint.target() != null) {
            text.append(text.isEmpty() ? "" : "\n").append(com.editora.i18n.Messages.tr("inlay.hint.goTo"));
        }
        if (!hint.edits().isEmpty()) {
            text.append(text.isEmpty() ? "" : "\n").append(com.editora.i18n.Messages.tr("inlay.hint.accept"));
        }
        return text.toString();
    }

    /** 0-based line → the hints on it. Read live by the areas' inlay factory. */
    private Map<Integer, List<Inlay>> inlayHintsByLine = Map.of();

    boolean inlayFactoryInstalled;
    private final ColorSwatchInlays swatchInlays = new ColorSwatchInlays(); // colour literals' swatches (D9)

    /**
     * Sets the LSP inlay hints, rendered <b>inline at their own column</b> — each hint displaces the glyphs
     * after it instead of being parked at the end of the line (#824).
     *
     * <p>Hints are <em>decorations, not text</em>: they never enter the document, never shift an offset, and
     * never appear in a selection or a copy. See {@code org.fxmisc.richtext.Inlay}.
     */
    void setInlayHints(java.util.@Nullable List<EditorBuffer.InlayHint> hints) {
        if (b.largeFile || hints == null || hints.isEmpty()) {
            richHintsByLine = Map.of();
            if (!inlayHintsByLine.isEmpty()) {
                inlayHintsByLine = Map.of();
                refreshInlayAreas();
            }
            return;
        }
        Map<Integer, List<Inlay>> byLine = new HashMap<>();
        Map<Integer, List<EditorBuffer.InlayHint>> rich = new HashMap<>();
        for (EditorBuffer.InlayHint h : hints) {
            byLine.computeIfAbsent(h.line(), k -> new ArrayList<>()).add(new Inlay(h.col(), h.label(), "inlay-hint"));
            if (h.tooltip() != null || h.target() != null || !h.edits().isEmpty()) {
                rich.computeIfAbsent(h.line(), k -> new ArrayList<>()).add(h);
            }
        }
        richHintsByLine = rich.isEmpty() ? Map.of() : rich;
        hintsVersion = b.docVersion(); // the hints' edits address this text (the coordinator drops older answers)
        if (byLine.equals(inlayHintsByLine)) {
            return; // the server answered what is shown (each typing pause asks again): re-laying the lines out is
            // waste
        }
        inlayHintsByLine = byLine;
        ensureInlayFactory();
        refreshInlayAreas();
    }

    /**
     * Installs the inlay factory on both views, once. The factory closes over the field rather than the
     * value, so pushing new hints is a map swap plus a refresh — no rebinding, and the split view stays in
     * step for free.
     */
    void ensureInlayFactory() {
        if (inlayFactoryInstalled) {
            return;
        }
        inlayFactoryInstalled = true;
        IntFunction<List<Inlay>> factory = this::inlaysOn;
        b.area.setInlayFactory(factory);
        if (b.area2 != null) {
            b.area2.setInlayFactory(factory);
        }
    }

    /** The inlays of one line: its hints, its code lens, then a {@code .http} request's last result. */
    java.util.@Nullable List<Inlay> inlaysOn(int line) {
        List<Inlay> lsp = b.pluginMarkup.withNotes(line, lspInlaysOn(line));
        return b.httpResults.isEmpty()
                        || line < 0
                        || line >= b.area.getParagraphs().size()
                ? lsp
                : b.httpResults.inlays(line, lsp, b.area.getParagraphLength(line));
    }

    /**
     * The LSP inlays of one line: its colour swatches and hints, then — after the last character — its code lens,
     * then its review threads.
     */
    private java.util.@Nullable List<Inlay> lspInlaysOn(int line) {
        List<Inlay> hints = swatchInlays.merged(line, inlayHintsByLine.get(line));
        List<Inlay> inline = inlineBreakpointsByLine.get(line);
        if (inline != null) {
            List<Inlay> all = new ArrayList<>(inline);
            if (hints != null) {
                all.addAll(hints);
            }
            hints = all;
        }
        if (line < 0 || line >= b.area.getParagraphs().size()) {
            return hints;
        }
        List<EditorBuffer.CodeLens> lenses = codeLensByLine.get(line);
        if (lenses != null) {
            hints = CodeLensShift.withLens(
                    hints, lenses, EditorBuffer.CodeLens::label, b.area.getParagraphLength(line), CODE_LENS_STYLE);
        }
        List<EditorBuffer.ReviewLens> reviews = reviewLensByLine.get(line);
        if (reviews != null) {
            hints = CodeLensShift.withLens(
                    hints, reviews, EditorBuffer.ReviewLens::label, b.area.getParagraphLength(line), REVIEW_LENS_STYLE);
        }
        return hints;
    }

    private static final String REVIEW_LENS_STYLE = "review-lens";

    /** The marker drawn before an inline breakpoint's position. */
    static final String INLINE_BREAKPOINT = "●";

    /** 0-based line → the markers of its breakpoint's inline positions. Read live by the areas' inlay factory. */
    private Map<Integer, List<Inlay>> inlineBreakpointsByLine = Map.of();

    /**
     * Draws a marker before each inline position of {@code byLine}'s breakpoints (0-based line → its breakpoint),
     * greyed when the breakpoint is off. Empty clears them; the same markers again refresh nothing.
     */
    void setInlineBreakpoints(Map<Integer, com.editora.config.Breakpoint> byLine) {
        Map<Integer, List<Inlay>> next = new HashMap<>();
        if (!b.largeFile) {
            byLine.forEach((line, bp) -> next.put(
                    line,
                    bp.columns().stream()
                            .map(c -> new Inlay(
                                    c,
                                    INLINE_BREAKPOINT,
                                    bp.enabled() ? "inline-breakpoint" : "inline-breakpoint-disabled"))
                            .toList()));
        }
        if (next.equals(inlineBreakpointsByLine)) {
            return;
        }
        inlineBreakpointsByLine = next;
        ensureInlayFactory();
        refreshInlayAreas();
    }

    /** 0-based line → the review threads whose last line it is. Read live by the areas' inlay factory. */
    private Map<Integer, List<EditorBuffer.ReviewLens>> reviewLensByLine = Map.of();

    private BiConsumer<Integer, List<EditorBuffer.ReviewLens>> reviewLensHandler = (line, lenses) -> {};

    /** Sets the review threads' markers, each drawn after its thread's last line. Null or empty clears them. */
    void setReviewLenses(java.util.@Nullable List<EditorBuffer.ReviewLens> lenses) {
        Map<Integer, List<EditorBuffer.ReviewLens>> byLine =
                CodeLensShift.byLine(lenses, EditorBuffer.ReviewLens::line);
        if (byLine.equals(reviewLensByLine)) {
            return;
        }
        reviewLensByLine = byLine.isEmpty() ? Map.of() : byLine;
        ensureInlayFactory();
        refreshInlayAreas();
    }

    /** What a click on a review marker does: gets the line as it is now, and the threads ending on it. */
    void setReviewLensHandler(BiConsumer<Integer, List<EditorBuffer.ReviewLens>> handler) {
        this.reviewLensHandler = handler == null ? (line, lenses) -> {} : handler;
    }

    /** The review markers on {@code line} (0-based), empty when it has none. */
    List<EditorBuffer.ReviewLens> reviewLensesOn(int line) {
        return reviewLensByLine.getOrDefault(line, List.of());
    }

    /** Every line with a review marker, in order. */
    NavigableSet<Integer> reviewLensLines() {
        return new TreeSet<>(reviewLensByLine.keySet());
    }

    /** Runs the click action of the review markers on {@code line}, as a click on them does. */
    void activateReviewLens(int line) {
        List<EditorBuffer.ReviewLens> lenses = reviewLensByLine.get(line);
        if (lenses != null) {
            reviewLensHandler.accept(line, lenses);
        }
    }

    /** Draws the server's colour swatches before their literals; null or empty clears them. */
    void setColorSwatches(java.util.@Nullable List<ColorSwatch> swatches) {
        List<Parent> hosts = b.area2 == null ? List.of(b.area) : List.of(b.area, b.area2);
        if (swatchInlays.set(b.largeFile ? null : swatches, hosts)) {
            ensureInlayFactory();
            refreshInlayAreas();
        }
    }

    /** What a click on a colour swatch does: opens the colour picker for its literal. */
    private Consumer<ColorSwatch> swatchHandler = swatch -> {};

    void setColorSwatchHandler(@Nullable Consumer<ColorSwatch> handler) {
        this.swatchHandler = handler == null ? swatch -> {} : handler;
    }

    /** The drawn swatch whose literal holds {@code line}:{@code column}, or null. */
    @Nullable
    ColorSwatch colorSwatchAt(int line, int column) {
        return swatchInlays.containing(line, column);
    }

    /** The swatch node under the pointer, or null. Looks only on a line that has swatches. */
    private @Nullable Node swatchNodeAt(CodeArea a, MouseEvent e) {
        if (swatchInlays.isEmpty() || !swatchInlays.hasLine(lensLineAt(a, e))) {
            return null;
        }
        return labelAt(
                a,
                e.getSceneX(),
                e.getSceneY(),
                classes -> classes.stream().anyMatch(c -> c.startsWith(ColorSwatchInlays.CLASS_PREFIX)));
    }

    /** The swatch the pointer is over, or null: the one on its line nearest the insertion point under it. */
    private @Nullable ColorSwatch swatchAt(CodeArea a, MouseEvent e) {
        if (swatchNodeAt(a, e) == null) {
            return null;
        }
        var at = a.offsetToPosition(a.hit(e.getX(), e.getY()).getInsertionIndex(), TwoDimensional.Bias.Forward);
        return swatchInlays.nearest(lensLineAt(a, e), at.getMinor());
    }

    /** The split view's area opened: it paints the swatches the first area does. */
    void attachSwatches(Parent area2) {
        swatchInlays.attach(area2);
    }

    private static final String CODE_LENS_STYLE = "code-lens";

    /** 0-based line → the lenses drawn after it, joined. Read live by the areas' inlay factory. */
    private Map<Integer, List<EditorBuffer.CodeLens>> codeLensByLine = Map.of();

    private BiConsumer<Integer, List<EditorBuffer.CodeLens>> codeLensHandler = (line, lenses) -> {};

    /**
     * Sets the code lenses, each drawn after the end of its line through the same inlay mechanism as the
     * hints (so it is not part of the document either). Several lenses on one line are joined. Null or
     * empty clears them.
     */
    void setCodeLenses(java.util.@Nullable List<EditorBuffer.CodeLens> lenses) {
        Map<Integer, List<EditorBuffer.CodeLens>> byLine = CodeLensShift.byLine(lenses, EditorBuffer.CodeLens::line);
        if (byLine.equals(codeLensByLine)) {
            return;
        }
        codeLensByLine = byLine.isEmpty() ? Map.of() : byLine;
        ensureInlayFactory();
        refreshInlayAreas();
    }

    /** What a click on a line's code lens does: gets the line as it is now, and the lenses on it. */
    void setCodeLensHandler(BiConsumer<Integer, List<EditorBuffer.CodeLens>> handler) {
        this.codeLensHandler = handler == null ? (line, lenses) -> {} : handler;
    }

    /** The lenses on {@code line} (0-based) — empty when it has none. */
    List<EditorBuffer.CodeLens> codeLensesOn(int line) {
        return codeLensByLine.getOrDefault(line, List.of());
    }

    /** Runs the click action of the lenses on {@code line}, as a click on them does. */
    void activateCodeLens(int line) {
        List<EditorBuffer.CodeLens> lenses = codeLensByLine.get(line);
        if (lenses != null) {
            codeLensHandler.accept(line, lenses);
        }
    }

    /** Keeps the lenses on their declarations until the next answer arrives ({@link CodeLensShift}). */
    void shiftCodeLenses(List<PlainTextChange> changes) {
        var moved = CodeLensShift.afterChanges(codeLensByLine, changes, b.area);
        var movedReviews = CodeLensShift.afterChanges(reviewLensByLine, changes, b.area);
        if (moved != null) {
            codeLensByLine = moved;
        }
        if (movedReviews != null) {
            reviewLensByLine = movedReviews; // a thread's marker stays on its line until the next save re-anchors it
        }
        if (moved != null || movedReviews != null) {
            refreshInlayAreas();
        }
    }

    private static final PseudoClass LENS_HOVER = PseudoClass.getPseudoClass("lens-hover");

    /** The lens label under the pointer, lit and given the hand cursor; null when there is none. */
    private @Nullable Node hoveredLens;

    private javafx.scene.@Nullable Cursor cursorBeforeLens;

    /**
     * A click on a code lens runs its action instead of placing the caret. The area's inlay labels are
     * mouse-transparent, so the pointer never picks one: the lens is found by its bounds, and the hover
     * look and hand cursor a pick would have given it are set here.
     */
    void installCodeLensClick(CodeArea a) {
        b.httpResults.install(a); // and on a .http request's result
        a.addEventFilter(MouseEvent.MOUSE_CLICKED, e -> {
            if (e.getButton() != MouseButton.PRIMARY || !e.isStillSincePress()) {
                return;
            }
            if (e.getClickCount() == 2 && !e.isShortcutDown()) {
                EditorBuffer.InlayHint hint = hintAt(a, e);
                if (hint != null && !hint.edits().isEmpty()) {
                    e.consume(); // the hint written into the code, as VS Code does on a double-click
                    acceptHint(a, hint);
                    return;
                }
            }
            EditorBuffer.InlayHintNavigator go = hintNavigator;
            if (e.isShortcutDown() && go != null) {
                EditorBuffer.InlayHint hint = hintAt(a, e);
                java.nio.file.Path target = hint == null ? null : hint.target();
                if (hint != null && target != null) {
                    e.consume(); // the hint's type or parameter, as Ctrl/Cmd-click on a name goes to its definition
                    go.open(target, hint.targetLine(), hint.targetCol());
                    return;
                }
            }
            PluginMarkup.Note note = noteAt(a, e);
            if (note != null && note.key() != null) {
                e.consume(); // a plugin's clickable note: its decorator is told
                b.pluginMarkup.clickNote(note, lensLineAt(a, e));
                return;
            }
            ColorSwatch swatch = e.isShortcutDown() ? null : swatchAt(a, e);
            if (swatch != null) {
                e.consume(); // the colour picker for its literal, as VS Code opens it from the swatch
                swatchHandler.accept(swatch);
                return;
            }
            if (reviewLensAt(a, e) != null) {
                e.consume();
                activateReviewLens(lensLineAt(a, e));
            } else if (lensAt(a, e) != null) {
                e.consume();
                activateCodeLens(lensLineAt(a, e));
            }
        });
        a.addEventFilter(MouseEvent.MOUSE_MOVED, e -> {
            Node review = reviewLensAt(a, e);
            Node lens = review != null ? review : lensAt(a, e);
            hoverLens(a, lens != null ? lens : swatchNodeAt(a, e));
            hoverHint(a, e, hintAt(a, e));
            hoverNote(a, e, noteAt(a, e));
        });
        a.addEventFilter(MouseEvent.MOUSE_EXITED, e -> {
            hoverLens(a, null);
            hoverHint(a, e, null);
            hoverNote(a, e, null);
        });
    }

    /** The plugin note the pointer is over, or null. Looks for one only on a line that has notes. */
    private PluginMarkup.@Nullable Note noteAt(CodeArea a, MouseEvent e) {
        if (!b.pluginMarkup.hasNotes()) {
            return null;
        }
        int line = lensLineAt(a, e);
        if (b.pluginMarkup.markup().notes().get(line) == null) {
            return null;
        }
        Node node = labelAt(
                a,
                e.getSceneX(),
                e.getSceneY(),
                classes -> classes.stream().anyMatch(c -> c.startsWith(BufferPluginMarkup.NOTE_STYLE_PREFIX)));
        String text = node instanceof javafx.scene.text.Text t
                ? t.getText()
                : node instanceof javafx.scene.control.Labeled l ? l.getText() : null;
        return text == null ? null : b.pluginMarkup.noteLabelled(line, text);
    }

    private PluginMarkup.@Nullable Note hoveredNote;

    /** Shows a plugin note's tooltip while the pointer is on it, and the hand cursor on a clickable one. */
    private void hoverNote(CodeArea a, MouseEvent e, PluginMarkup.@Nullable Note note) {
        if (note == hoveredNote) {
            return;
        }
        boolean wasClickable = hoveredNote != null && hoveredNote.key() != null;
        hoveredNote = note;
        if (wasClickable) {
            a.setCursor(null);
        }
        if (note != null && note.key() != null) {
            a.setCursor(javafx.scene.Cursor.HAND);
        }
        if (hoveredHint != null) {
            return; // the hint's own tooltip is showing
        }
        if (hintTip != null) {
            hintTip.hide();
        }
        String text = note == null ? null : note.tooltip();
        if (text == null || text.isBlank()) {
            return;
        }
        if (hintTip == null) {
            hintTip = ControlNames.tooltip();
            hintTip.setWrapText(true);
            hintTip.setMaxWidth(560);
        }
        hintTip.setText(text);
        hintTip.show(a, e.getScreenX() + 12, e.getScreenY() + 16);
    }

    /**
     * Makes {@code hint}'s edits, as one undo step, or none of them when the text changed since the server sent it; the
     * caret then sits after the text written where the hint was (else at the hint). FX thread.
     */
    boolean acceptHint(CodeArea a, EditorBuffer.InlayHint hint) {
        // A position past a line's end is clamped, not refused: once the text changed, the edit would land elsewhere.
        if (b.docVersion() != hintsVersion || !b.applyLspEditsAtomically(hint.edits())) {
            return false;
        }
        int[] at = {hint.line(), hint.col()};
        for (com.editora.text.LspTextEdit edit : hint.edits()) {
            if (edit.startLine() == hint.line() && edit.startCol() == hint.col()) {
                at = com.editora.editor.lsp.LspEditPlacement.endAfter(at, edit.newText());
                break;
            }
        }
        if (at[0] < a.getParagraphs().size()) {
            a.moveTo(at[0], Math.min(at[1], a.getParagraphLength(at[0])));
        }
        return true;
    }

    /**
     * The line whose lens is under the pointer. The character under it, not the insertion point beside
     * it: a lens follows the end of its line, and the insertion point nearest its right half is the start
     * of the next line — that half of the label ran the lenses of the line below, or nothing.
     */
    private static int lensLineAt(CodeArea a, MouseEvent e) {
        var hit = a.hit(e.getX(), e.getY());
        int offset = hit.getCharacterIndex().orElse(hit.getInsertionIndex());
        return a.offsetToPosition(offset, TwoDimensional.Bias.Backward).getMajor();
    }

    /** The review marker the pointer is over, or null. Looks for one only on a line that has markers. */
    private @Nullable Node reviewLensAt(CodeArea a, MouseEvent e) {
        if (reviewLensByLine.isEmpty() || !reviewLensByLine.containsKey(lensLineAt(a, e))) {
            return null;
        }
        return labelAt(a, e.getSceneX(), e.getSceneY(), REVIEW_LENS_STYLE);
    }

    /** The lens label the pointer is over, or null. Looks for one only on a line that has lenses. */
    private @Nullable Node lensAt(CodeArea a, MouseEvent e) {
        if (codeLensByLine.isEmpty() || !codeLensByLine.containsKey(lensLineAt(a, e))) {
            return null;
        }
        return labelAt(a, e.getSceneX(), e.getSceneY(), CODE_LENS_STYLE);
    }

    /**
     * The node of style class {@code styleClass} under the scene point, past its left inset (the gap that sets a
     * lens apart from the code: a click there places the caret), or null. Descends only into nodes whose bounds
     * hold the point: a {@code lookupAll} walked every Text node of every visible line on each mouse move over a
     * lens's line.
     */
    static @Nullable Node labelAt(Node n, double sceneX, double sceneY, String styleClass) {
        return labelAt(n, sceneX, sceneY, classes -> classes.contains(styleClass));
    }

    /** As {@link #labelAt(Node, double, double, String)}, for the node whose style classes pass {@code styled}. */
    static @Nullable Node labelAt(Node n, double sceneX, double sceneY, Predicate<List<String>> styled) {
        Point2D at = n.sceneToLocal(sceneX, sceneY);
        if (at == null || !n.getBoundsInLocal().contains(at)) {
            return null; // a parent's bounds hold its children's, so nothing under it can be at the point
        }
        if (styled.test(n.getStyleClass())) {
            double gap = n instanceof Region r ? r.snappedLeftInset() : 0;
            if (at.getX() >= gap && n.contains(at)) {
                return n;
            }
        }
        if (n instanceof Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) {
                Node found = labelAt(child, sceneX, sceneY, styled);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private void hoverLens(CodeArea a, @Nullable Node lens) {
        if (lens == hoveredLens) {
            return;
        }
        if (hoveredLens != null) {
            hoveredLens.pseudoClassStateChanged(LENS_HOVER, false);
            a.setCursor(cursorBeforeLens);
        }
        if (lens != null) {
            lens.pseudoClassStateChanged(LENS_HOVER, true);
            cursorBeforeLens = a.getCursor();
            a.setCursor(Cursor.HAND);
        }
        hoveredLens = lens;
    }

    /**
     * Has every visible line ask the factory again. A new factory object rather than {@code refreshInlays()}, which
     * sets the factory to null and back: the null clears every hinted line and the real one rebuilds it, two text-run
     * rebuilds per line per answer. With one change each line compares its new list with the old one and only those
     * that differ rebuild.
     */
    void refreshInlayAreas() {
        if (!inlayFactoryInstalled) {
            return;
        }
        b.area.setInlayFactory(line -> inlaysOn(line));
        if (b.area2 != null) {
            b.area2.setInlayFactory(line -> inlaysOn(line));
        }
    }
}
