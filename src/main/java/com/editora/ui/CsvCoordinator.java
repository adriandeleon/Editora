package com.editora.ui;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import javafx.application.Platform;
import javafx.scene.Node;

import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import com.editora.csv.CsvCellEdit;
import com.editora.csv.CsvParser;
import com.editora.editor.EditorBuffer;
import com.editora.i18n.Messages;
import com.editora.perf.OffFx;
import org.jspecify.annotations.Nullable;

/**
 * CSV/TSV grid preview: an IntelliJ-style Editor/Split/Preview view of a {@code .csv}/{@code .tsv} buffer,
 * mirroring the Markdown preview. The grid is embedded <em>in the editor</em> (via
 * {@link EditorBuffer#setCsvPreviewNode}) rather than a bottom tool window — the floating Editor/Split/Preview
 * toggle ({@link MarkdownViewToggle}) attaches automatically once the buffer reports {@link
 * EditorBuffer#hasPreview()}. Each CSV buffer gets its <b>own</b> {@link CsvGridPanel} (a Node can't live in
 * two tabs); the buffer's debounced preview subscription drives {@link #rebuild} on edits while split/preview
 * is showing. Cells are editable when the buffer is writable and its rows map 1:1 to physical lines (see
 * {@link #commitCell}); otherwise the grid is read-only with click-to-jump. Extracted from
 * {@link MainController} via the {@link CoordinatorHost} pattern.
 */
final class CsvCoordinator {

    /** Window hooks beyond {@link CoordinatorHost} (the caret jump + the CSV export pipelines). */
    interface Ops {
        /** Moves the active buffer's caret to {@code line} (0-based paragraph) / {@code col} (char offset). */
        void jumpTo(int line, int col);

        /** Exports the CSV as a PDF table (a FileChooser picks the file). */
        void exportPdf(String csvText, String baseName);

        /** Opens the print preview for the CSV as a table. */
        void printCsv(String csvText);

        /** Exports the CSV to Excel ({@code .xlsx}, {@code xlsx} true) or an OpenDocument {@code .ods}. */
        void exportSpreadsheet(String csvText, String baseName, boolean xlsx);
    }

    /** Above this size the whole-file parse + TableView build is skipped (the huge-file guard idiom). */
    private static final int MAX_PREVIEW_CHARS = 2_000_000;

    private final CoordinatorHost host;
    private final Ops ops;

    /** One grid per open CSV buffer (a Node can't be shared across tabs); cleared on close / feature-off. */
    private final Map<EditorBuffer, CsvGridPanel> panels = new IdentityHashMap<>();
    /** Delimiter last used to build each buffer's grid — maps a clicked field back to a caret offset. */
    private final Map<EditorBuffer, Character> delimiters = new IdentityHashMap<>();
    /**
     * The {@link EditorBuffer#docVersion() document version} each buffer's grid was last built from — what a
     * cell edit is checked against. The version, not the text: a copy of every open CSV's whole text per grid
     * was the price of the equality check, and an unchanged version means an unchanged text.
     */
    private final Map<EditorBuffer, Long> builtVersion = new IdentityHashMap<>();
    /** Each buffer's latest re-parse: an older one that lands later is dropped. */
    private final Map<EditorBuffer, Long> generations = new IdentityHashMap<>();

    /** Where a grid's re-parse runs ({@link com.editora.perf.OffFx}). */
    static final String PARSE_SITE = "CsvCoordinator.parse";

    /** A parse that came back after the text moved on is started again this many times, then shown anyway. */
    private static final int MAX_REPARSE = 2;

    /** One parse of a CSV's text, everything the grid needs, worked out off the FX thread. */
    private record Parsed(char delimiter, boolean multiline, CsvGridPanel.Prepared prepared) {

        static Parsed of(String text, boolean header) {
            char delimiter = CsvParser.detectDelimiter(text);
            List<List<String>> rows = CsvParser.parse(text, delimiter);
            return new Parsed(delimiter, CsvParser.hasMultilineField(rows), CsvGridPanel.prepare(rows, header));
        }
    }

    CsvCoordinator(CoordinatorHost host, Ops ops) {
        this.host = host;
        this.ops = ops;
    }

    boolean isEnabled() {
        return host.settings().isCsvPreview() && !host.simpleModeActive();
    }

    void registerCommands(CommandRegistry registry) {
        registry.register(Command.of("csv.exportPdf", this::exportPdf));
        registry.register(Command.of("csv.print", this::printCsv));
        registry.register(Command.of("csv.exportExcel", this::exportExcel));
        registry.register(Command.of("csv.exportOds", this::exportOds));
    }

    // --- preview lifecycle -----------------------------------------------------------------------------

    /** Init + every settings apply: (de)attach the grid preview on every open buffer per the feature gate. */
    void applySupport() {
        host.forEachBuffer(this::ensureCsvPreview);
    }

    /** Re-target on tab switch: just (re)evaluate the active buffer's preview attachment. */
    void refreshFor(@Nullable EditorBuffer active) {
        if (active != null) {
            ensureCsvPreview(active);
        }
    }

    /**
     * Attaches or removes the in-editor grid to match the CSV-preview gate, mirroring {@code
     * ensurePreviewControls}. When attaching, injects a per-buffer {@link CsvGridPanel} (wired to this
     * buffer's jump/commit/exports) plus the refresh callback the buffer fires on its debounced pulse.
     */
    void ensureCsvPreview(EditorBuffer buffer) {
        if (buffer == null) {
            return;
        }
        boolean want = buffer.isCsv() && isEnabled();
        boolean has = buffer.hasCsvPreview();
        if (want && !has) {
            CsvGridPanel panel = createPanelFor(buffer);
            panels.put(buffer, panel);
            buffer.setCsvPreviewRefresh(() -> rebuild(buffer));
            buffer.setCsvPreviewNode(panel); // makes hasPreview() true → the toggle attaches (controller)
        } else if (!want && has) {
            buffer.setCsvPreviewNode(null); // resets the buffer to EDITOR
            buffer.setCsvPreviewRefresh(() -> {});
            panels.remove(buffer);
            delimiters.remove(buffer);
            builtVersion.remove(buffer);
            generations.remove(buffer);
        }
    }

    private CsvGridPanel createPanelFor(EditorBuffer buffer) {
        CsvGridPanel panel = new CsvGridPanel((line, col) -> jumpToField(buffer, line, col));
        panel.setExportActions(new CsvGridPanel.ExportActions() {
            @Override
            public void exportPdf() {
                CsvCoordinator.this.exportPdf();
            }

            @Override
            public void printPreview() {
                CsvCoordinator.this.printCsv();
            }

            @Override
            public void exportExcel() {
                CsvCoordinator.this.exportExcel();
            }

            @Override
            public void exportOds() {
                CsvCoordinator.this.exportOds();
            }
        });
        return panel;
    }

    /** Called when a buffer's tab is closed — drop its grid + injected callbacks. */
    void onBufferClosed(EditorBuffer closed) {
        if (closed != null && panels.remove(closed) != null) {
            delimiters.remove(closed);
            builtVersion.remove(closed);
            generations.remove(closed);
        }
    }

    // --- populate / edit / jump ------------------------------------------------------------------------

    /**
     * Re-parses {@code buffer}'s text into its grid (fired by the buffer's debounced preview subscription). The
     * parse, the column types and the widths are worked out off the FX thread (perf review P3: up to 2 MB at
     * every typing pause was parsed on it); the FX thread only takes the text, which the buffer shares by
     * version, and sets the grid. A newer re-parse supersedes this one.
     */
    private void rebuild(EditorBuffer buffer) {
        rebuild(buffer, 0);
    }

    private void rebuild(EditorBuffer buffer, int tries) {
        CsvGridPanel panel = panels.get(buffer);
        String text = textToParse(buffer, panel);
        if (panel == null || text == null) {
            return;
        }
        long version = buffer.docVersion();
        long generation = generations.merge(buffer, 1L, Long::sum);
        boolean header = panel.headerRowShown();
        OffFx.then(PARSE_SITE, () -> Parsed.of(text, header), answer -> {
            Long latest = generations.get(buffer);
            if (panels.get(buffer) != panel || latest == null || latest != generation) {
                return; // closed, turned off, or a newer parse is on its way
            }
            Parsed parsed = answer.value();
            if (parsed == null) {
                return; // a parse that threw shows what was there before
            }
            if (buffer.docVersion() != version && tries < MAX_REPARSE) {
                rebuild(buffer, tries + 1); // the text moved on meanwhile: a grid built now could not be edited
                return;
            }
            show(buffer, panel, parsed, version);
        });
    }

    /** As {@link #rebuild(EditorBuffer)}, here and now: a print or an export needs the grid as the text is. */
    private void rebuildNow(EditorBuffer buffer) {
        CsvGridPanel panel = panels.get(buffer);
        String text = textToParse(buffer, panel);
        if (panel == null || text == null) {
            return;
        }
        generations.merge(buffer, 1L, Long::sum); // a parse still on its way is older than this
        show(buffer, panel, Parsed.of(text, panel.headerRowShown()), buffer.docVersion());
    }

    /**
     * The text to build {@code buffer}'s grid from, or null when there is none to build — no grid, the feature
     * off, or a file too large, the grid then emptied — which also drops a parse still on its way.
     */
    private @Nullable String textToParse(EditorBuffer buffer, @Nullable CsvGridPanel panel) {
        if (panel == null) {
            return null;
        }
        if (!buffer.isCsv() || !isEnabled()) {
            generations.merge(buffer, 1L, Long::sum);
            builtVersion.remove(buffer);
            panel.setEditable(false, null);
            panel.setData(List.of());
            return null;
        }
        String text = buffer.getContent();
        if (text.length() > MAX_PREVIEW_CHARS) {
            generations.merge(buffer, 1L, Long::sum);
            builtVersion.remove(buffer);
            panel.setEditable(false, null);
            panel.setData(List.of()); // too large — the placeholder shows the empty message
            host.setStatus(Messages.tr("status.csv.gridTooLarge"));
            return null;
        }
        return text;
    }

    private void show(EditorBuffer buffer, CsvGridPanel panel, Parsed parsed, long version) {
        delimiters.put(buffer, parsed.delimiter());
        builtVersion.put(buffer, version);
        // In-place editing is safe only when each parsed row maps 1:1 to a physical line — i.e. no quoted
        // multi-line field merged two lines — and the buffer is writable. Otherwise the grid stays read-only.
        boolean canEdit = buffer.isEditable() && !parsed.multiline();
        panel.setEditable(canEdit, (dataRow, field, value) -> commitCell(buffer, dataRow, field, value));
        panel.setPrepared(parsed.prepared());
    }

    /**
     * Writes a grid cell edit back to the buffer: splices the new value into that field of the row's
     * physical line — nothing else on the line changes — as one undoable {@code replaceText}. The grid shows
     * the <em>whole file</em> ({@link EditorBuffer#getContent()}), so the row is located in the whole file
     * and mapped into the editor area, which holds only a part of it while the buffer is narrowed. The edit
     * is refused, with a message, when the line is no longer the one the grid was built from or lies outside
     * the narrowed region. The subsequent text-change fires the debounced re-parse, resyncing the grid.
     * {@code dataRow == -1} edits the header row (line 0).
     */
    private void commitCell(EditorBuffer buffer, int dataRow, int field, String value) {
        if (buffer == null || !buffer.isCsv() || !buffer.isEditable()) {
            return;
        }
        CsvGridPanel panel = panels.get(buffer);
        if (panel == null) {
            return;
        }
        char delimiter = delimiters.getOrDefault(buffer, ',');
        int line = dataRow < 0 ? 0 : (panel.isHeaderRow() ? dataRow + 1 : dataRow);
        String content = buffer.getContent();
        int[] span = CsvCellEdit.lineSpan(content, line);
        // The grid shows the document as of the version it was built from; a later edit (or a narrowing, which
        // is itself a change) means its rows may no longer be the document's lines.
        if (span == null || !builtFromCurrent(buffer)) {
            refuseCellEdit(buffer, "status.csv.cannotEditChangedRow");
            return;
        }
        String shown = content.substring(span[0], span[1]);
        String newLine = CsvCellEdit.replaceField(shown, delimiter, field, value);
        if (newLine.equals(shown)) {
            return; // no-op (e.g. re-committing the same value)
        }
        var area = buffer.getArea();
        int start = span[0] - buffer.narrowStart();
        int end = span[1] - buffer.narrowStart();
        if (start < 0 || end > area.getLength()) {
            refuseCellEdit(buffer, "status.csv.cannotEditHiddenRow");
            return;
        }
        area.replaceText(start, end, newLine); // undoable; marks the buffer dirty
        // Until the debounced re-parse runs, the grid's other rows are still the document's other lines.
        builtVersion.put(buffer, buffer.docVersion());
    }

    /** Says why a cell edit was not written and puts the grid back in step with the document. */
    private void refuseCellEdit(EditorBuffer buffer, String messageKey) {
        host.setStatus(Messages.tr(messageKey));
        // Not from inside the table's own commit handler: rebuilding replaces its columns and items.
        Platform.runLater(() -> rebuild(buffer));
    }

    /** A grid cell was activated: place the caret at that field's start in the buffer. */
    private void jumpToField(EditorBuffer buffer, int lineIndex, int field) {
        if (buffer == null || !buffer.isCsv()) {
            return;
        }
        char delimiter = delimiters.getOrDefault(buffer, ',');
        int paragraphs = buffer.getArea().getParagraphs().size();
        int line = Math.max(0, Math.min(lineIndex, paragraphs - 1));
        String lineText = buffer.getArea().getText(line);
        int col = CsvParser.fieldStartOffset(lineText, delimiter, field);
        ops.jumpTo(line, col);
    }

    // --- exports (right-click menu + palette commands) -------------------------------------------------

    private void exportPdf() {
        withCsv(b -> ops.exportPdf(b.getContent(), host.bufferBaseName(b)));
    }

    private void printCsv() {
        withCsv(b -> ops.printCsv(b.getContent()));
    }

    private void exportExcel() {
        withCsv(b -> ops.exportSpreadsheet(b.getContent(), host.bufferBaseName(b), true));
    }

    private void exportOds() {
        withCsv(b -> ops.exportSpreadsheet(b.getContent(), host.bufferBaseName(b), false));
    }

    /** Runs {@code action} on the active buffer when it's a CSV/TSV file and the feature is on. */
    private void withCsv(Consumer<EditorBuffer> action) {
        EditorBuffer b = host.activeBuffer();
        if (b != null && b.isCsv() && isEnabled()) {
            action.accept(b);
        }
    }

    /**
     * What a print or an export of {@code b} holds while its grid is on screen (Split or Preview): the
     * grid's visible rows in displayed order and its header setting — the four outputs used to ignore the
     * filter, the sort and (the PDF and the print) the header checkbox, and write the whole file. Null in
     * source mode, where there is no grid state to follow, and for a file too large for the grid; the
     * caller then puts out the whole file. The grid is re-parsed first when the text changed since its
     * last (debounced) build, so an edit made a moment ago is not left out.
     */
    CsvGridPanel.@Nullable Shown shownFor(EditorBuffer b) {
        CsvGridPanel panel = b == null ? null : panels.get(b);
        if (panel == null || !b.isCsv() || b.getMarkdownViewMode() == EditorBuffer.MarkdownViewMode.EDITOR) {
            return null;
        }
        String text = b.getContent();
        if (text.length() > MAX_PREVIEW_CHARS) {
            return null;
        }
        if (!builtFromCurrent(b)) {
            rebuildNow(b);
        }
        return panel.shown();
    }

    /** Whether {@code buffer}'s grid was built from the document as it is now. */
    private boolean builtFromCurrent(EditorBuffer buffer) {
        Long built = builtVersion.get(buffer);
        return built != null && built == buffer.docVersion();
    }

    /** Exposed for the FX test harness (asserting a per-buffer grid was injected). */
    @Nullable
    Node gridNodeFor(EditorBuffer buffer) {
        return panels.get(buffer);
    }
}
