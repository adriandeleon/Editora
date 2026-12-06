package com.editora.editor;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import com.editora.editor.completion.CompletionEditTracker;
import com.editora.editor.lsp.LspEditPlacement;
import com.editora.editor.lsp.LspEditShift;
import com.editora.editor.undo.CompletionUndoManager;
import com.editora.text.HtmlElements;
import com.editora.text.LspDiagnostic;
import com.editora.text.LspTextEdit;
import org.fxmisc.richtext.model.TwoDimensional;
import org.jspecify.annotations.Nullable;

/**
 * A buffer's side of the language-server integration: turning the editor surface on and off for a server,
 * showing its diagnostics, sending the text when it changed, and applying the edits a server returns (completion
 * additional edits, formatting, code actions). The controller drives the server; this only gates and paints the
 * editor, so {@code editor} stays free of lsp4j.
 *
 * <p>Moved out of {@code EditorBuffer} for size.
 */
final class BufferLsp {

    private final EditorBuffer b;

    BufferLsp(EditorBuffer b) {
        this.b = b;
    }

    private java.util.function.@Nullable Consumer<String> lspChangeListener;
    /** {@link EditorBuffer#docVersion} of the document text last sent to the server, so a send whose content hasn't changed
     *  since (the completion flush and the debounced pulse both fire for one edit) skips the whole-document
     *  {@code getText()} + {@code didChange}. Reset to -1 on LSP (de)activation so a re-attach always re-sends. */
    private long lastLspSentVersion = -1;
    /** Language ids that have a language server (Java, JS/TS/JSX/TSX, Python, XML, JSON, shell, YAML, Go,
     *  Rust, PHP, Ruby, C/C++, HTML, CSS, Kotlin, Lua, Dockerfile, SQL, Terraform, TOML, Typst, Astro). Hardcoded here
     *  so {@code editor} need not depend on the {@code lsp} package (kept in sync with
     *  {@code LspServerRegistry}). */
    private static final Set<String> LSP_LANGUAGES = Set.of(
            "java",
            "javascript",
            "javascriptreact",
            "typescript",
            "typescriptreact",
            "python",
            "xml",
            "json",
            "shell",
            "yaml",
            "go",
            "rust",
            "php",
            "ruby",
            "c",
            "cpp",
            "html",
            "css",
            "kotlin",
            "groovy",
            "scala",
            "clojure",
            "lua",
            "dockerfile",
            "sql",
            "terraform",
            "toml",
            "csharp",
            "typst",
            "astro",
            "dart",
            "elixir",
            // only a Spring Boot project's application*.properties has a server (Spring Boot's, routed by name);
            // any other .properties file has none, so the coordinator never opens it
            "properties");
    /** The languages the user's own servers serve ({@code language-servers.json}), set by the window side. */
    static volatile Set<String> userServerLanguages = Set.of();

    /** Whether this buffer's language has a language server. */
    boolean isLspLanguage() {
        return LSP_LANGUAGES.contains(b.language)
                || HtmlElements.HANDLEBARS_LANGUAGE.equals(b.language)
                || userServerLanguages.contains(b.language);
    }
    /** Injects the debounced didChange sink (text → controller → server); null disables change notices. */
    void setLspChangeListener(Consumer<String> listener) {
        this.lspChangeListener = listener;
    }
    /**
     * Sends the current document text to the language server — unless it already has this version (the same
     * {@link EditorBuffer#docVersion} as the last send). Both the completion flush and the debounced edit pulse call this for
     * one edit; the guard drops the second, avoiding a redundant whole-document {@code getText()} + {@code
     * didChange}. Split views share the document, so {@code area.getText()} is the canonical full text.
     */
    void sendLspChange() {
        if (lspChangeListener == null || b.docVersion == lastLspSentVersion) {
            return;
        }
        lastLspSentVersion = b.docVersion;
        lspChangeListener.accept(b.documentTextSnapshot());
    }
    /**
     * Sends the current text even when this version went out already: the server's copy may since have been
     * replaced by another window sharing it. The server drops a change equal to what it holds.
     */
    void resendLspChange() {
        lastLspSentVersion = -1;
        sendLspChange();
    }

    /** Whether {@link #sendLspChange} has a sink: the buffer was wired to the language servers. */
    boolean sendsLspChanges() {
        return lspChangeListener != null;
    }
    /**
     * The document offset each line starts at, for translating an LSP line/character position to an offset
     * (#739). Index {@code i} is line {@code i}'s start; the array has one entry per paragraph.
     */
    int[] lineStartOffsets() {
        int count = b.area.getParagraphs().size();
        int[] starts = new int[count];
        int offset = 0;
        for (int i = 0; i < count; i++) {
            starts[i] = offset;
            offset += b.area.getParagraph(i).length() + 1; // + the newline
        }
        return starts;
    }
    /** A language whose server copes with this file despite the large-source tier (Python). */
    private boolean heavyFileLspAllowed;

    void setHeavyFileLspAllowed(boolean allowed) {
        heavyFileLspAllowed = allowed;
    }
    /** Turns LSP rendering (diagnostics overlay + hover) on/off for this buffer. The controller drives
     *  document open/close + requests; this only gates the editor surface. */
    void setLspActive(boolean on) {
        boolean was = b.lspActive;
        // Large-file mode disables LSP just like syntax highlighting and the minimap: a document of hundreds of
        // thousands of lines
        // would flood the FX thread with a full-text didOpen and tens/hundreds of thousands of diagnostics
        // to map + render (the Problems tree, minimap + scrollbar stripes), freezing the editor. largeFile
        // is implied by hugeFile (see setReadOnly), so this single guard covers both.
        b.lspActive = on && isLspLanguage() && !b.largeFile && (!b.heavyFile || heavyFileLspAllowed);
        lastLspSentVersion = -1; // an (de)activation re-syncs via didOpen; force the next change-send to fire
        boolean shown = b.diagnosticsShown(); // a plugin's problems are drawn without a server too
        if (shown || b.lspOverlay != null) {
            b.lspOverlay().setActive(shown);
        }
        // The minimap stripes only draw while LSP is active for this file, regardless of any stale list.
        b.minimap.setDiagnosticsEnabled(shown);
        if (!shown) {
            if (b.lspOverlay != null) {
                b.lspOverlay.setDiagnostics(List.of());
            }
            b.minimap.setDiagnostics(List.of());
            if (b.diagnosticStripe != null) {
                b.diagnosticStripe.setDiagnostics(List.of());
            }
        }
        b.updateDiagnosticStripe();
        b.problemCounter.update(was != b.lspActive); // on or off a server: nothing checked yet
        b.bulb.schedule();
        b.httpVariableMarks.update(); // an HTML page's own markup marks yield to its server's diagnostics (D5)
        if (!b.lspActive) b.setColorSwatches(null); // they came from the server
    }
    /** Pushes the latest diagnostics for this buffer into the overlay + minimap/scrollbar stripes. */
    void setLspDiagnostics(List<LspDiagnostic> diagnostics) {
        // A plugin's problems are drawn where no server runs too (plugin API level 2): then the overlay, the minimap
        // and the stripe are switched on here, as setLspActive switches them on for a server.
        boolean shown = b.diagnosticsShown();
        boolean serverless = shown && !b.lspActive;
        if (shown || b.lspOverlay != null) {
            if (serverless) {
                b.lspOverlay().setActive(true);
            }
            b.lspOverlay().setDiagnostics(diagnostics);
        }
        if (shown) {
            b.problemCounter.show(diagnostics);
        }
        b.bulb.schedule(); // a problem that arrived on the caret line may bring a fix
        if (serverless) {
            b.minimap.setDiagnosticsEnabled(true);
        }
        b.minimap.setDiagnostics(diagnostics);
        if (shown || b.diagnosticStripe != null) {
            if (serverless) {
                b.updateDiagnosticStripe();
            }
            b.diagnosticStripe().setDiagnostics(diagnostics);
        }
    }
    /** Clears the diagnostic overlay/stripe/minimap on an edit so their line/col-anchored marks don't paint on
     *  shifted lines until the server re-pushes (#417). A no-op cost beyond the repaint the edit already does. */
    void suppressStaleDiagnostics() {
        if (b.lspOverlay != null) {
            b.lspOverlay.setDiagnostics(List.of());
        }
        b.minimap.setDiagnostics(List.of());
        if (b.diagnosticStripe != null) {
            b.diagnosticStripe.setDiagnostics(List.of());
        }
    }
    /** The inclusive 0-based line range currently visible in the editor (for a viewport semantic-tokens
     *  request). Falls back to the whole document if the viewport indices aren't available yet. */
    int[] visibleLineWindow() {
        int paragraphs = b.area.getParagraphs().size();
        try {
            int first = b.area.firstVisibleParToAllParIndex();
            int last = b.area.lastVisibleParToAllParIndex();
            if (last >= first && first >= 0) {
                return new int[] {first, Math.min(last, Math.max(0, paragraphs - 1))};
            }
        } catch (RuntimeException ignore) {
            // viewport not laid out yet — fall through to the whole-document window
        }
        return new int[] {0, Math.max(0, paragraphs - 1)};
    }
    /** Injects the LSP actions surfaced in the right-click menu while {@link EditorBuffer#isLspActive()} (Format and
     *  Code Actions are shown only when the server advertises them — see {@link BufferContextMenu#setLspFormatAvailable}/
     *  {@link #setLspCodeActionsAvailable}). */
    void setLspNavActions(
            Runnable gotoDefinition,
            Runnable findReferences,
            Runnable hover,
            Runnable format,
            Runnable codeActions,
            Runnable rename,
            Runnable gotoImplementation,
            Runnable gotoTypeDefinition) {
        b.lspGotoDefinitionAction = gotoDefinition == null ? () -> {} : gotoDefinition;
        b.editorMenu.lspFindReferencesAction = findReferences == null ? () -> {} : findReferences;
        b.editorMenu.lspHoverAction = hover == null ? () -> {} : hover;
        b.editorMenu.lspFormatAction = format == null ? () -> {} : format;
        b.lspCodeActionsAction = codeActions == null ? () -> {} : codeActions;
        b.editorMenu.lspRenameAction = rename == null ? () -> {} : rename;
        b.editorMenu.lspGotoImplementationAction = gotoImplementation == null ? () -> {} : gotoImplementation;
        b.editorMenu.lspGotoTypeDefinitionAction = gotoTypeDefinition == null ? () -> {} : gotoTypeDefinition;
    }
    /** Whether to offer "Code Actions" in the right-click menu (the server's codeAction capability, #670). */
    void setLspCodeActionsAvailable(boolean available) {
        b.lspCodeActionsAvailable = available;
        b.bulb.schedule();
    }
    /** Capture the acceptance independently of future completions and track safe typing until resolve lands. */
    Consumer<List<LspTextEdit>> trackCompletionAdditionalEdits() {
        var shift = b.completionActions.pendingCompletionShift();
        int start = shift == null
                ? b.area.getCaretPosition()
                : LspEditPlacement.offset(b.area, shift.startLine(), shift.startCol());
        int end = start;
        String line = b.area.getParagraph(b.area.offsetToPosition(start, TwoDimensional.Bias.Forward)
                        .getMajor())
                .getText();
        int column = LspEditPlacement.position(b.area, start)[1];
        while (column < line.length() && Character.isJavaIdentifierPart(line.charAt(column++))) end++;
        var tracker = new CompletionEditTracker(shift, start, end);
        if (b.completionEditTrackers.size() >= 8) b.completionEditTrackers.removeFirst();
        b.completionEditTrackers.add(tracker);
        var undo = CompletionUndoManager.captureAdditionalEdits(b.area, b.area2);
        return edits -> {
            boolean tracked = b.completionEditTrackers.remove(tracker);
            if (tracked && !b.disposed) {
                undo.accept(() -> applyLspEdits(tracker.translate(edits), true));
                b.completionActions.suppressCompletionAt(b.docVersion);
            }
        };
    }
    /**
     * Applies the {@code additionalTextEdits} a {@code completionItem/resolve} returned for the completion this
     * buffer last accepted (an auto-import line). Unlike {@link #applyLspEdits}, the positions are first
     * translated across the accept's own insertion, which moved everything below the caret after the server
     * computed them — see {@link LspEditShift}.
     */
    void applyCompletionAdditionalEdits(List<LspTextEdit> edits) {
        // Keep the caret where the accept left it. The import lands *above* the caret, and both apply paths
        // (replaceText, and MultiChangeBuilder.commit) leave the caret at the end of what they inserted — so
        // without this, accepting `List<Item` threw the caret onto the newly inserted `import` line (#834).
        applyLspEdits(LspEditShift.shift(edits, b.completionActions.pendingCompletionShift()), true);
    }
    /**
     * Applies language-server text edits (e.g. Format Document's whole-file edit set, or a completion's
     * {@code additionalTextEdits} — the {@code import} line an auto-import adds). Edits apply as one undoable
     * commit. Column positions beyond a line's length are clamped (the LSP spec's rule), and the position one
     * past the last line, column 0, is the document end. An edit that <em>starts</em> further out than that
     * is skipped, not clamped — no valid edit begins there, so the server computed against a stale
     * revision, and clamping would apply the edit at a wrong place (#667). Inert when not editable, or narrowed
     * (the positions address the whole document, the area only the region).
     */
    void applyLspEdits(List<LspTextEdit> edits) {
        applyLspEdits(edits, false);
    }
    /**
     * As {@link #applyLspEdits(java.util.List)}, but all-or-nothing: when any edit cannot be placed — it
     * overlaps another, starts or ends outside the document, or carries a negative position — <b>nothing</b>
     * is applied and {@code false} is returned. A workspace edit spans files the user is not looking at, so
     * an edit dropped there is a half-applied refactoring reported as done; the lenient variant stays for
     * the single-buffer paths that have always skipped a stale edit.
     */
    boolean applyLspEditsAtomically(List<LspTextEdit> edits) {
        if (edits == null || edits.isEmpty()) {
            return true;
        }
        return b.isEditable() && !b.isNarrowed() && applyLspEditsNow(edits, false, true);
    }
    /** How many of {@code edits} {@link #applyLspEdits} would skip; all of them when it would apply none. */
    int unplaceableLspEdits(List<LspTextEdit> edits) {
        if (edits == null || edits.isEmpty()) {
            return 0;
        }
        if (!b.isEditable() || b.isNarrowed()) {
            return edits.size();
        }
        return LspEditPlacement.unplaceable(b.focusedArea != null ? b.focusedArea : b.area, edits);
    }
    /** Whether {@link #applyLspEditsAtomically} would apply {@code edits}; changes nothing. */
    boolean canPlaceLspEdits(List<LspTextEdit> edits) {
        if (edits == null || edits.isEmpty()) {
            return true;
        }
        return b.isEditable()
                && !b.isNarrowed()
                && LspEditPlacement.place(b.focusedArea != null ? b.focusedArea : b.area, edits, true) != null;
    }
    /**
     * As {@link #applyLspEdits(java.util.List)}, but optionally restoring the caret to the position it
     * addressed <em>before</em> the edits. Used by the auto-import path, where the inserted line sits above
     * the caret and would otherwise drag it away from what the user was typing (#834).
     */
    private void applyLspEdits(List<LspTextEdit> edits, boolean preserveCaret) {
        if (preserveCaret) b.snippetSession.withExternalEdits(() -> applyLspEditsNow(edits, true, false));
        else applyLspEditsNow(edits, false, false);
    }
    /** Returns whether the edits were placed; lenient mode answers true unless the buffer is narrowed. */
    private boolean applyLspEditsNow(List<LspTextEdit> edits, boolean preserveCaret, boolean strict) {
        if (edits == null || edits.isEmpty() || !b.isEditable()) {
            return !strict;
        }
        if (b.isNarrowed()) {
            // A server's positions address the whole document; the area holds only the region. A format reply
            // that lands after Narrow wrote them into the region (workspace edits already refused it).
            return false;
        }
        return LspEditPlacement.apply(b.focusedArea != null ? b.focusedArea : b.area, edits, preserveCaret, strict);
    }
}
