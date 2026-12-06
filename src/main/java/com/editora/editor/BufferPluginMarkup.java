package com.editora.editor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.editora.editor.fold.FoldManager;
import org.fxmisc.richtext.Inlay;
import org.jspecify.annotations.Nullable;

/**
 * What plugins' decorators draw on one buffer beside its text colours ({@link PluginMarkup}): the washes overlay,
 * the inline notes the inlay factory adds, and the gutter's plugin-mark column. Costs nothing until a decorator
 * draws something: no overlay, no column, no inlay lookups.
 *
 * <p>Edits move the markup with the text ({@link PluginMarkup#edited}) until the decorators answer again.
 */
final class BufferPluginMarkup {

    /** The style class every plugin note carries, beside its tint's ({@code plugin-note-<tint>}). */
    static final String NOTE_STYLE_PREFIX = "plugin-note-";

    private final EditorBuffer b;
    private PluginMarkup markup = PluginMarkup.NONE;
    private @Nullable PluginHighlightOverlay overlay;
    private PluginMarkup.@Nullable ClickHandler clicks;
    /** Notes as the inlay factory draws them, by line: rebuilt with the markup. */
    private Map<Integer, List<Inlay>> inlays = Map.of();

    BufferPluginMarkup(EditorBuffer b) {
        this.b = b;
    }

    /** Wires the gutter column. */
    void attach(FoldManager folds) {
        folds.setPluginMarkHook(this::marksShown, this::glyphAt, this::clickMark);
    }

    void setClickHandler(PluginMarkup.@Nullable ClickHandler handler) {
        this.clicks = handler;
    }

    PluginMarkup markup() {
        return markup;
    }

    /** Whether the gutter reserves the plugin-mark column. */
    boolean marksShown() {
        return !markup.marks().isEmpty() && !b.largeFile;
    }

    private FoldManager.@Nullable GutterGlyph glyphAt(int line) {
        PluginMarkup.Mark m = markup.marks().get(line);
        return m == null ? null : new FoldManager.GutterGlyph(m.icon(), m.tint(), m.tooltip(), m.key() != null);
    }

    private void clickMark(int line) {
        PluginMarkup.Mark m = markup.marks().get(line);
        PluginMarkup.ClickHandler handler = clicks;
        if (m != null && m.key() != null && handler != null) {
            handler.clicked(m.owner(), m.key(), line);
        }
    }

    /** Draws {@code next} in place of what is drawn. FX thread. */
    void set(PluginMarkup next) {
        PluginMarkup was = markup;
        if (b.largeFile) {
            next = PluginMarkup.NONE;
        }
        if (next.equals(was)) {
            return;
        }
        markup = next;
        apply(was);
    }

    /**
     * The edits of one change: each moves the markup with the text. Several at once (an undo of a multi-part change)
     * reach back into coordinates the document no longer has, so they drop it all until the next answer.
     */
    void edited(List<? extends org.fxmisc.richtext.model.PlainTextChange> changes) {
        if (markup.isEmpty()) {
            return;
        }
        if (changes.size() != 1) {
            set(PluginMarkup.NONE);
            return;
        }
        var change = changes.get(0);
        int line = b.area.offsetToPosition(change.getPosition(), org.fxmisc.richtext.model.TwoDimensional.Bias.Forward)
                .getMajor();
        edited(line, LineMarks.countNewlines(change.getRemoved()), LineMarks.countNewlines(change.getInserted()));
    }

    /** One edit: {@code removedLines} line breaks replaced by {@code insertedLines}, starting on {@code line}. */
    void edited(int line, int removedLines, int insertedLines) {
        PluginMarkup was = markup;
        if (was.isEmpty()) {
            return;
        }
        PluginMarkup next = was.edited(line, removedLines, insertedLines);
        if (next != was) {
            markup = next;
            apply(was);
        }
    }

    private void apply(PluginMarkup was) {
        if (!markup.washes().equals(was.washes())) {
            if (overlay != null || !markup.washes().isEmpty()) {
                overlay().setWashes(markup.washes());
            }
        }
        if (!markup.notes().equals(was.notes())) {
            inlays = inlaysOf(markup.notes());
            b.inlayDecor.ensureInlayFactory();
            b.inlayDecor.refreshInlayAreas();
        }
        if (!markup.marks().equals(was.marks())) {
            boolean slotWas = !was.marks().isEmpty();
            boolean slotNow = !markup.marks().isEmpty();
            if (slotWas != slotNow) {
                b.refreshGutter(); // the column came or went on every row
            } else {
                Set<Integer> lines = new HashSet<>(was.marks().keySet());
                lines.addAll(markup.marks().keySet());
                for (int line : lines) {
                    if (!Objects.equals(was.marks().get(line), markup.marks().get(line))) {
                        b.refreshGutterLine(line);
                    }
                }
            }
        }
    }

    private PluginHighlightOverlay overlay() {
        if (overlay == null) {
            overlay = b.overlays.attachLazyOverlay(new PluginHighlightOverlay(b.area), OverlayLayer.PLUGIN);
        }
        return overlay;
    }

    /** The washes overlay, or null until a wash was drawn (tests). */
    @Nullable
    PluginHighlightOverlay overlayForTest() {
        return overlay;
    }

    private static Map<Integer, List<Inlay>> inlaysOf(Map<Integer, List<PluginMarkup.Note>> notes) {
        if (notes.isEmpty()) {
            return Map.of();
        }
        Map<Integer, List<Inlay>> out = new java.util.HashMap<>();
        notes.forEach((line, list) -> {
            List<Inlay> drawn = new ArrayList<>(list.size());
            for (PluginMarkup.Note n : list) {
                drawn.add(new Inlay(n.col(), n.text(), NOTE_STYLE_PREFIX + n.tint()));
            }
            out.put(line, drawn);
        });
        return out;
    }

    /**
     * {@code line}'s notes added to {@code others} (the language server's inlays): those at a column among them,
     * those at the line's end after them. Null when there is nothing.
     */
    @Nullable
    List<Inlay> withNotes(int line, @Nullable List<Inlay> others) {
        List<Inlay> mine = inlays.get(line);
        if (mine == null) {
            return others;
        }
        int end = line >= 0 && line < b.area.getParagraphs().size() ? b.area.getParagraphLength(line) : 0;
        List<Inlay> all = new ArrayList<>(others == null ? List.of() : others);
        List<Inlay> atEnd = new ArrayList<>();
        for (Inlay i : mine) {
            if (i.getColumn() < 0) {
                atEnd.add(new Inlay(end, i.getText(), i.getStyleClass()));
            } else {
                all.add(new Inlay(Math.min(i.getColumn(), end), i.getText(), i.getStyleClass()));
            }
        }
        all.sort(java.util.Comparator.comparingInt(Inlay::getColumn)); // stable: the server's first at a column
        all.addAll(atEnd);
        return all;
    }

    /** The note of {@code line} drawn as {@code text}, or null. */
    PluginMarkup.@Nullable Note noteLabelled(int line, String text) {
        List<PluginMarkup.Note> onLine = markup.notes().get(line);
        if (onLine == null) {
            return null;
        }
        for (PluginMarkup.Note n : onLine) {
            if (n.text().equals(text) || n.text().strip().equals(text.strip())) {
                return n;
            }
        }
        return null;
    }

    /** Whether any line has a note: the inlay mouse handlers look for one only then. */
    boolean hasNotes() {
        return !markup.notes().isEmpty();
    }

    /** A clickable note was clicked on {@code line}. */
    void clickNote(PluginMarkup.Note note, int line) {
        PluginMarkup.ClickHandler handler = clicks;
        if (note.key() != null && handler != null) {
            handler.clicked(note.owner(), note.key(), line);
        }
    }
}
