package com.editora.ui;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToIntBiFunction;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;

import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.event.EventHandler;
import javafx.scene.Node;
import javafx.scene.image.Image;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.PixelReader;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import com.editora.command.CommandRegistry;
import com.editora.config.Abbreviation;
import com.editora.config.ConfigManager;
import com.editora.editops.Abbrev;
import com.editora.editops.AlignRegexp;
import com.editora.editops.BraceMatcher;
import com.editora.editops.CaretEditTracker;
import com.editora.editops.Commenter;
import com.editora.editops.EmacsEdits;
import com.editora.editops.Filler;
import com.editora.editops.Indenter;
import com.editora.editops.JavaStringPaste;
import com.editora.editops.KillRing;
import com.editora.editops.LineBlocks;
import com.editora.editops.LineEndings;
import com.editora.editops.LineOps;
import com.editora.editops.LineTransforms;
import com.editora.editops.MultiTab;
import com.editora.editops.NumberAtCaret;
import com.editora.editops.PythonDefun;
import com.editora.editops.Rectangle;
import com.editora.editops.Reindent;
import com.editora.editops.SexpNav;
import com.editora.editops.SmartSelectStack;
import com.editora.editops.StringCase;
import com.editora.editops.TabConvert;
import com.editora.editops.TextNav;
import com.editora.editops.Transposer;
import com.editora.editops.WordChars;
import com.editora.editor.CaretLook;
import com.editora.editor.EditorBuffer;
import com.editora.editor.PendingTagJoin;
import com.editora.editor.fold.FoldManager;
import com.editora.editor.fold.NarrowLines;
import com.editora.editor.markdown.PreviewImageLoader;
import com.editora.editor.search.QueryReplace;
import com.editora.fold.FoldRegions;
import com.editora.lsp.JdtlsPaste;
import com.editora.markdown.MarkdownImagePaste;
import com.editora.pdf.CodeHtml;
import com.editora.perf.BlockingSites;
import com.editora.perf.OffFx;
import com.editora.search.LineMatch;
import com.editora.search.MultiFileSearch;
import com.editora.search.SearchQuery;
import com.editora.text.SearchMatcher;
import com.editora.text.SearchMatches;
import com.editora.typst.TypstMarkup;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.NavigationActions.SelectionPolicy;
import org.fxmisc.richtext.model.TwoDimensional;
import org.jspecify.annotations.Nullable;
import org.reactfx.Subscription;

import static com.editora.i18n.Messages.tr;

/** Owns editing commands and per-window mark, kill/yank, rectangle and query-replace state. */
final class EditingCoordinator {

    /** An empty buffer slot. */
    private static final WeakReference<EditorBuffer> NO_BUFFER = new WeakReference<>(null);

    interface Host {
        EditorSettingsCoordinator editorSettings();

        Stage stage();

        ConfigManager config();

        CommandRegistry registry();

        FindReplaceBar findBar();

        StatusBar statusBar();

        SettingsWindow settingsWindow();

        OverlayHost overlayHost();

        void updateWindowTitle();

        void navigateToLine(int line);

        GitCoordinator git();

        LspCoordinator lspCoordinator();

        boolean isLocalBuffer(EditorBuffer b);

        void refreshPasteState();

        void setStatus(String message);

        /** Every open editor buffer of the window. */
        void forEachBuffer(Consumer<EditorBuffer> action);

        @Nullable
        EditorBuffer activeBuffer();

        @Nullable
        CodeArea activeArea();

        void promptText(String title, String label, String initial, Consumer<String> onAccept);

        SelectionPolicy selPolicy();
    }

    private final Host host;

    EditingCoordinator(Host host) {
        this.host = host;
        this.words = new WordExpansionActions(
                () -> activeEditable() ? host.activeBuffer() : null, host::forEachBuffer, host::setStatus);
    }

    private final WordExpansionActions words;

    /** Completes the word at the caret with one from the open files; again for the next one. */
    void completeWord() {
        words.completeWord();
    }

    /**
     * Emacs mark: while active (C-SPC), caret movement extends the selection from the mark. The state is
     * <b>per buffer</b>, as in Emacs, and is stamped with the document version it was activated at: any
     * modification of that buffer — typing, Backspace, undo, a paste, an external reload — moves the version
     * and so deactivates the mark without every editing path having to remember to. One window-wide flag
     * instead made {@code C-SPC}, type, {@code C-n} select text the next key then replaced, and carried the
     * mark into whichever tab was selected next.
     */
    private final Map<EditorBuffer, Long> activeMarks = new WeakHashMap<>();

    /** Whether the active buffer's mark is active (set there, and the buffer not modified since). */
    boolean markActive() {
        EditorBuffer buffer = host.activeBuffer();
        Long version = buffer == null ? null : activeMarks.get(buffer);
        if (buffer == null || version == null) {
            return false;
        }
        if (version != buffer.docVersion()) {
            activeMarks.remove(buffer); // modified since: the mark is gone until it is set again
            return false;
        }
        return true;
    }

    /** Activates the active buffer's mark; a later modification of that buffer deactivates it. */
    void activateMark() {
        EditorBuffer buffer = host.activeBuffer();
        if (buffer != null) {
            activeMarks.put(buffer, buffer.docVersion());
        }
    }

    /**
     * The follow-up for one command run (see {@link CommandRegistry#setRunScope}): when the command edited
     * the active buffer <em>at the caret</em>, scroll the caret into view. A chord is consumed by the key
     * dispatcher before the text area sees it, so the area's own "follow the caret after a key" never runs,
     * and a programmatic edit does not scroll by itself — paste/yank, undo, redo, duplicate line, move line
     * and the Markdown/Typst formatting commands all left the caret (or the change) off-screen.
     *
     * <p>Decided by what the command did, not by its name ({@link com.editora.editops.CaretEditTracker}): a
     * command that only scrolls, selects or navigates is left alone, as is one that switched tabs, one that
     * changed text somewhere else, and one that rewrote the whole file — none of those may pull a
     * deliberately scrolled view back to the caret. Work a command starts and finishes later (a save, a
     * language-server format) is outside the run and never follows either.
     */
    @Nullable
    Runnable revealCaretAfterEdit(String commandId) {
        if (runChanges != null) {
            runChanges.unsubscribe(); // left behind by a command that threw: its follow-up never ran
            runChanges = null;
        }
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null) {
            return null;
        }
        CodeArea view = buffer.getFocusedArea();
        var selection = view.getSelection();
        var bias = TwoDimensional.Bias.Forward;
        int firstLine = view.offsetToPosition(selection.getStart(), bias).getMajor();
        int lastLine = view.offsetToPosition(selection.getEnd(), bias).getMajor();
        var tracker = new CaretEditTracker(
                view.getAbsolutePosition(firstLine, 0),
                view.getAbsolutePosition(lastLine, view.getParagraphLength(lastLine)),
                selection.getStart(),
                selection.getEnd(),
                view.getLength());
        // The document's own change stream: an edit made through either split view arrives here.
        Subscription changes = view.multiPlainChanges().subscribe(list -> {
            for (var c : list) {
                tracker.change(
                        c.getPosition(),
                        c.getRemoved().length(),
                        c.getInserted().length());
            }
        });
        runChanges = changes;
        return () -> {
            changes.unsubscribe();
            runChanges = null;
            if (host.activeBuffer() == buffer && tracker.changed()) {
                CodeArea now = buffer.getFocusedArea();
                if (tracker.editedAtCaret(now.getCaretPosition())) {
                    now.requestFollowCaret();
                }
            }
        };
    }

    /** The change subscription of the command run in progress (see {@link #revealCaretAfterEdit}). */
    private org.reactfx.@Nullable Subscription runChanges;

    /** Expand/shrink-selection history (the pure stack); see {@link #expandSelection}/{@link #shrinkSelection}. */
    final SmartSelectStack smartSelect = new SmartSelectStack();

    /**
     * The Emacs kill ring. Per window rather than app-global: every kill is also written to the system
     * clipboard, so the most recent kill still crosses windows — only the ring's *history* is per-window.
     */
    final KillRing killRing = new KillRing();

    /**
     * Where the previous kill left off: buffer identity + document version + caret. A kill starting at
     * exactly that point accumulates into the same ring entry (Emacs' consecutive-kill behaviour), and
     * anything the user does in between — typing, moving, switching tabs — moves one of the three and so
     * starts a fresh entry. Keying off {@link EditorBuffer#docVersion()} avoids needing a
     * command-sequencing hook (the single {@code CommandRegistry} execution listener belongs to macro
     * recording).
     *
     * <p>Held weakly, like {@link #lastYankBuffer}: the slot only answers "is this the same buffer", and a
     * strong field kept the last killed-in (or yanked-into) buffer — document, undo history and all — alive
     * after its tab closed, until the next kill somewhere else overwrote it.
     */
    WeakReference<EditorBuffer> lastKillBuffer = NO_BUFFER;

    long lastKillDocVersion = -1;

    int lastKillCaret = -1;

    /** The range the last yank/yank-pop inserted, so {@code M-y} knows what to replace. Same guard shape. */
    WeakReference<EditorBuffer> lastYankBuffer = NO_BUFFER;

    long lastYankDocVersion = -1;

    int lastYankStart = -1;

    int lastYankEnd = -1;

    /** Cycle state for {@code move-to-window-line-top-bottom} (M-r): center → top → bottom. */
    int windowLineCycle = -1;

    /**
     * The active buffer's selection when it is non-empty and on one line, else "". A multi-line selection
     * is never a sensible search term, which is the same rule the find bar and Find in Files apply.
     */
    String singleLineSelection() {
        EditorBuffer b = host.activeBuffer();
        CodeArea a = b == null ? null : b.getFocusedArea();
        if (a == null) {
            return "";
        }
        String selection = a.getSelectedText();
        return selection == null || selection.isBlank() || selection.contains("\n") ? "" : selection.strip();
    }

    void onUndo() {
        if (!undoIsOff() && !previewOnly()) {
            // A file the last refactoring changed: undo it in every file at once, if the user wants.
            if (host.lspCoordinator().offerRefactoringUndo(host.activeBuffer())) {
                return;
            }
            undoOrRedo(false);
        }
    }

    void onRedo() {
        if (!undoIsOff() && !previewOnly()) {
            undoOrRedo(true);
        }
    }

    /** Whether the active buffer shows only its preview — an edit there is refused, with a message. */
    private boolean previewOnly() {
        EditorBuffer buffer = host.activeBuffer();
        if (buffer != null && buffer.isPreviewOnly()) {
            host.setStatus(tr("status.previewCannotEdit"));
            return true;
        }
        return false;
    }

    /** Through the buffer, which keeps multiple carets in place and usable across the replayed edit. */
    private void undoOrRedo(boolean redo) {
        EditorBuffer b = host.activeBuffer();
        withArea(a -> {
            if (b != null) {
                b.undoOrRedo(a, redo);
            } else if (redo) {
                a.redo();
            } else {
                a.undo();
            }
        });
    }

    /**
     * Ends the active buffer's undo group. Run on both sides of every command (see
     * {@code CommandRegistry#setBoundaryHook}) so a command's edit never merges into adjacent typing or
     * into the same command repeated.
     */
    void undoBoundary() {
        EditorBuffer b = host.activeBuffer();
        if (b != null) {
            b.preventUndoMerge();
        }
    }

    /** Collapses the active buffer's extra carets, if any (C-g, Select All, document start/end). */
    void collapseCarets() {
        EditorBuffer b = host.activeBuffer();
        if (b != null) {
            b.collapseCarets();
        }
    }

    /**
     * Large-file mode keeps no undo history, by design (a very large file, or one very long line). Undo was
     * then a silent no-op on a fully editable document; say why nothing happened.
     */
    private boolean undoIsOff() {
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null || !buffer.isLargeFile()) {
            return false;
        }
        host.setStatus(tr("status.undoOffLargeFile"));
        return true;
    }

    /**
     * Multiple carets with nothing selected at any of them, while "copy/cut the line when nothing is
     * selected" is off: Cut and Copy then have nothing to act on, exactly as with one caret. The fork's
     * multi-caret cut/copy fall back to whole lines unconditionally.
     */
    private boolean nothingSelectedAtAnyCaret(@Nullable EditorBuffer b) {
        return b != null
                && b.hasMultipleCarets()
                && !host.config().getSettings().isCopyLineWhenNoSelection()
                && !b.anyCaretSelection();
    }

    void onCut() {
        renumberingList(this::cutNow); // whole items cut from or pasted into an ordered list: numbered again
    }

    private void cutNow() {
        if (!activeEditable()) {
            return;
        }
        EditorBuffer b = host.activeBuffer();
        if (nothingSelectedAtAnyCaret(b)) {
            host.setStatus(tr("status.nothingToCut"));
            return;
        }
        if (b != null && b.multiCaretCut()) { // every caret's selection, one undoable step
            adoptClipboardAsKill();
            deactivateMark();
            host.refreshPasteState();
            host.setStatus(tr("status.cut"));
            return;
        }
        CodeArea area = host.activeArea();
        if (area == null) {
            return;
        }
        boolean had = area.getSelection().getLength() > 0;
        if (!had && host.config().getSettings().isCopyLineWhenNoSelection() && b != null) {
            b.cutCurrentLine(); // empty selection → cut the whole current line (VS Code editor.emptySelectionClipboard)
            adoptClipboardAsKill();
            deactivateMark();
            host.refreshPasteState();
            host.setStatus(tr("status.cutLine"));
            return;
        }
        noteLiteralCopy(b, area);
        area.cut();
        if (had) {
            adoptClipboardAsKill(); // Emacs kill-region: the cut text joins the kill ring
        }
        deactivateMark();
        host.refreshPasteState(); // clipboard now has content
        host.setStatus(tr(had ? "status.cut" : "status.nothingToCut"));
    }

    void onCopy() {
        EditorBuffer b = host.activeBuffer();
        if (b != null && b.previewEditCommand(false)) { // text selected in the rendered preview
            host.setStatus(tr("status.copied"));
            return;
        }
        if (nothingSelectedAtAnyCaret(b)) {
            host.setStatus(tr("status.nothingToCopy"));
            return;
        }
        if (b != null && b.multiCaretCopy()) { // every caret's selection (VS Code one-line-per-caret)
            adoptClipboardAsKill();
            deactivateMark();
            host.refreshPasteState();
            host.setStatus(tr("status.copied"));
            return;
        }
        CodeArea area = host.activeArea();
        if (area == null) {
            return;
        }
        boolean had = area.getSelection().getLength() > 0;
        if (!had && host.config().getSettings().isCopyLineWhenNoSelection() && b != null) {
            b.copyCurrentLine(); // empty selection → copy the whole current line (VS Code
            // editor.emptySelectionClipboard)
            adoptClipboardAsKill();
            deactivateMark();
            host.refreshPasteState();
            host.setStatus(tr("status.copiedLine"));
            return;
        }
        // Copy the selection as plain text plus, when enabled, a syntax-highlighted HTML flavor; fall back
        // to RichTextFX's own copy when there's no selection or no buffer.
        noteLiteralCopy(b, area);
        if (b == null || !copySelectionRich(area, b, false)) {
            area.copy();
        }
        if (had) {
            area.deselect(); // collapse the selection once copied (leaves the caret in place)
        }
        if (had) {
            adoptClipboardAsKill(); // Emacs kill-ring-save (nothing copied → the ring is left alone)
        }
        deactivateMark();
        host.refreshPasteState(); // clipboard now has content
        host.setStatus(tr(had ? "status.copied" : "status.nothingToCopy"));
    }

    /** VS Code cap: above this many chars the auto path skips the (potentially large) HTML flavor. */
    static final int COPY_HTML_CHAR_CAP = 65_536;

    /**
     * Copies {@code area}'s selection to the clipboard as plain text plus — when enabled and within the
     * size cap, or {@code force} — a syntax-highlighted {@code text/html} flavor (VS Code
     * {@code copyWithSyntaxHighlighting}). Returns false when there is no selection (caller falls back).
     */
    boolean copySelectionRich(CodeArea area, EditorBuffer b, boolean force) {
        String sel = area.getSelectedText();
        if (sel.isEmpty()) {
            return false;
        }
        int start = area.getSelection().getStart();
        int end = area.getSelection().getEnd();
        ClipboardContent cc = new ClipboardContent();
        cc.putString(sel);
        boolean wantHtml = force
                || (host.config().getSettings().isCopyWithSyntaxHighlighting() && sel.length() <= COPY_HTML_CHAR_CAP);
        if (wantHtml && b.hasHighlighting()) {
            // Read the already-applied spans (FX-thread-safe); never re-tokenize on the FX thread.
            cc.putHtml(CodeHtml.toHtml(sel, area.getStyleSpans(start, end), b.getTabSize()));
        }
        Clipboard.getSystemClipboard().setContent(cc);
        return true;
    }

    /**
     * Forced copy-with-highlighting (VS Code's {@code clipboardCopyWithSyntaxHighlightingAction}): always
     * attaches the HTML flavor, bypassing both the setting and the size cap. Acts on the selection, else the
     * current line.
     */
    void copyWithHighlighting() {
        EditorBuffer b = host.activeBuffer();
        CodeArea area = host.activeArea();
        if (area == null || b == null) {
            return;
        }
        boolean hasSel = !area.getSelectedText().isEmpty();
        int para = area.getCurrentParagraph();
        int start = hasSel ? area.getSelection().getStart() : area.getAbsolutePosition(para, 0);
        int end = hasSel
                ? area.getSelection().getEnd()
                : start + area.getParagraph(para).length();
        String htmlText = area.getText(start, end); // the line/selection without any trailing newline
        // A whole-line copy includes its newline in the plain-text flavor (like copyCurrentLine); the HTML
        // flavor uses the line itself so it doesn't render a trailing empty line.
        String plainText = hasSel ? htmlText : htmlText + "\n";
        ClipboardContent cc = new ClipboardContent();
        cc.putString(plainText);
        if (b.hasHighlighting()) {
            // Read the already-applied spans (FX-thread-safe); never re-tokenize on the FX thread.
            cc.putHtml(CodeHtml.toHtml(htmlText, area.getStyleSpans(start, end), b.getTabSize()));
        }
        Clipboard.getSystemClipboard().setContent(cc);
        adoptClipboardAsKill();
        deactivateMark();
        host.refreshPasteState();
        host.setStatus(tr("status.copiedHighlighted"));
    }

    void onPaste() {
        renumberingList(this::pasteNow); // whole items cut from or pasted into an ordered list: numbered again
    }

    private void pasteNow() {
        if (!activeEditable()) {
            return;
        }
        EditorBuffer b = host.activeBuffer();
        if (b != null && tryMarkdownImagePaste(b)) { // a clipboard image → save to assets/ + insert ![](…)
            deactivateMark();
            return;
        }
        if (b != null && b.trySmartLinkPaste()) { // a clipboard URL over a selection → [selection](url)
            deactivateMark();
            host.setStatus(tr("status.markdown.linkPasted"));
            return;
        }
        if (b != null && (yankPieces(b) || b.multiCaretPaste())) { // distribute clipboard lines one per caret
            deactivateMark();
            host.setStatus(tr("status.pasted"));
            return;
        }
        if (b != null && b.isMarkdown() && b.markdown().pasteMayConvert(false)) {
            // Structured HTML → Markdown: the clipboard is converted off the FX thread (PERF-01, Pauta 6.2.0), then
            // the paste lands — converted, or as plain text when there was nothing to convert.
            b.markdown().pasteAsMarkdown(false, markdown -> {
                if (host.activeBuffer() != b || b.isDisposed() || !activeEditable()) {
                    return; // the user moved on before the clipboard was read
                }
                renumberingList(() -> {
                    if (markdown != null) {
                        b.insertAtCaret(markdown);
                        deactivateMark();
                        host.setStatus(tr("status.markdown.pastedAsMarkdown"));
                    } else {
                        plainPaste(b);
                    }
                });
            });
            return;
        }
        plainPaste(b);
    }

    /** The paste of the clipboard's text (or the kill ring's latest entry) at the caret. */
    private void plainPaste(@Nullable EditorBuffer b) {
        CodeArea area = host.activeArea();
        if (area == null) {
            return;
        }
        // Capture where the paste will land so the LSP paste auto-import (#742) can name the span: a
        // selection is replaced from its start; otherwise text inserts at the caret.
        int pasteStart =
                area.getSelection().getLength() > 0 ? area.getSelection().getStart() : area.getCaretPosition();
        if (b == null || !yankFromRing(b, area)) {
            area.paste(); // nothing on the ring — fall back to the platform paste
        }
        if (b != null) {
            b.requestLspPasteImports(pasteStart, area.getCaretPosition());
        }
        deactivateMark();
        host.setStatus(tr("status.pasted"));
    }

    /** The image-reference snippet for {@code b}: Typst {@code #image("rel")} or Markdown {@code ![alt](rel)}. */
    static String markupImageSnippet(EditorBuffer b, String rel, String alt) {
        return b.isTypst() ? TypstMarkup.image(rel) : MarkdownImagePaste.snippet(rel, alt);
    }

    /** The Typst "Insert Image" menu action: pick an image file, copy it into the doc's {@code assets/}
     *  dir, and insert {@code #image("assets/…")}. Requires a saved local buffer (so assets/ resolves). */
    void insertImageFromChooser(EditorBuffer b) {
        if (b.getPath() == null || !host.isLocalBuffer(b)) {
            host.setStatus(tr("status.markdown.imageNeedsSave"));
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle(tr(b.isTypst() ? "command.typst.insertImage" : "command.markdown.insertImage"));
        chooser.getExtensionFilters()
                .add(new FileChooser.ExtensionFilter(
                        "Images", "*.png", "*.jpg", "*.jpeg", "*.gif", "*.webp", "*.svg", "*.bmp"));
        File f = chooser.showOpenDialog(host.stage());
        if (f != null) {
            insertDroppedImages(b, List.of(f));
        }
    }

    boolean tryMarkdownImagePaste(EditorBuffer b) {
        if ((!b.isMarkdown() && !b.isTypst()) || !b.isEditable()) {
            return false;
        }
        Clipboard clipboard = Clipboard.getSystemClipboard();
        // A spreadsheet or a word processor puts a picture of the copied cells beside their text: the text
        // is what was copied. Only a clipboard that holds nothing but an image is pasted as one.
        String text = clipboard.hasString() ? clipboard.getString() : null;
        if (!clipboard.hasImage() || (text != null && !text.isBlank())) {
            return false;
        }
        if (!host.isLocalBuffer(b) || b.getPath() == null) {
            host.setStatus(tr("status.markdown.imageNeedsSave"));
            return true; // claim it: a raw image can't be pasted as text anyway
        }
        Image img = Clipboard.getSystemClipboard().getImage();
        if (img == null) {
            return false;
        }
        withAltText(b, null, alt -> savePastedImage(b, img, alt));
        return true;
    }

    /**
     * Runs {@code insert} with the alt text of an image about to be inserted: asked for first when the
     * "prompt for alt text" setting is on (Markdown only — Typst's {@code #image} has none), else
     * {@code fallback} (null: the inserter picks its own, the file's name).
     */
    private void withAltText(EditorBuffer b, @Nullable String fallback, Consumer<String> insert) {
        if (b.isMarkdown() && host.config().getSettings().isMarkdownImageAltPrompt()) {
            host.promptText(
                    tr("image.alt.title"),
                    tr("image.alt.label"),
                    fallback == null ? "" : fallback,
                    alt -> insert.accept(alt == null ? "" : alt.strip()));
        } else {
            insert.accept(fallback);
        }
    }

    /**
     * Writes a pasted image into the assets folder under the configured name pattern and links it. The pixels are
     * copied here; the PNG is encoded and the file written off the FX thread (PERF-01, Pauta 6.2.0), and the link
     * goes where the caret was.
     */
    private void savePastedImage(EditorBuffer b, Image img, String alt) {
        Path file = b.getPath(); // the caller checked: the buffer is saved
        Path baseDir = file == null ? null : file.toAbsolutePath().getParent();
        if (file == null || baseDir == null) {
            host.setStatus(tr("status.markdown.imageNeedsSave"));
            return;
        }
        int w = (int) Math.round(img.getWidth());
        int h = (int) Math.round(img.getHeight());
        int[] argb = new int[Math.max(0, w) * Math.max(0, h)];
        try {
            img.getPixelReader().getPixels(0, 0, w, h, PixelFormat.getIntArgbInstance(), argb, 0, w);
        } catch (RuntimeException ex) {
            host.setStatus(tr("status.markdown.imageFailed", String.valueOf(ex.getMessage())));
            return;
        }
        String assetsSetting = host.config().getSettings().getMarkdownAssetsFolder();
        String base = MarkdownImagePaste.baseName(
                host.config().getSettings().getMarkdownImageNamePattern(),
                file.getFileName().toString(),
                LocalDateTime.now());
        CodeArea view = b.getFocusedArea();
        int at = view.getCaretPosition();
        OffFx.then(
                "markdown-image-write",
                () -> {
                    Path assets = MarkdownImagePaste.assetsDir(baseDir, assetsSetting);
                    Files.createDirectories(assets);
                    String name = MarkdownImagePaste.uniqueFileName(n -> Files.exists(assets.resolve(n)), base, "png");
                    Path target = assets.resolve(name);
                    writePng(argb, w, h, target);
                    return target;
                },
                saved -> {
                    Path target = saved.value();
                    if (target == null) {
                        host.setStatus(tr("status.markdown.imageFailed", saved.why()));
                        return;
                    }
                    b.markdown().sessionImages().add(target); // ours: unused after a save, it may be trashed
                    String rel = MarkdownImagePaste.relativePath(baseDir, target);
                    String name = String.valueOf(target.getFileName());
                    if (insertAtDrop(view, at, markupImageSnippet(b, rel, alt == null ? stripExtension(name) : alt))) {
                        host.setStatus(tr("status.markdown.imagePasted", rel));
                    }
                });
    }

    /** Copies dropped image files into the Markdown file's {@code assets/} dir and inserts a link for each. */
    void insertDroppedImages(EditorBuffer b, List<File> files) {
        if (b.getPath() == null || !host.isLocalBuffer(b)) {
            host.setStatus(tr("status.markdown.imageNeedsSave"));
            return;
        }
        if (files.size() == 1) { // one image: its alt text can be asked for
            withAltText(b, null, alt -> insertDroppedImages(b, files, alt));
        } else {
            insertDroppedImages(b, files, null);
        }
    }

    /**
     * {@code alt}: the alt text for every image; null gives each its file's name. The images are copied off the
     * FX thread (PERF-01, Pauta 6.2.0); the links go where the caret was.
     */
    private void insertDroppedImages(EditorBuffer b, List<File> files, @Nullable String alt) {
        Path file = b.getPath(); // the caller checked: the buffer is saved
        Path baseDir = file == null ? null : file.toAbsolutePath().getParent();
        if (baseDir == null) {
            host.setStatus(tr("status.markdown.imageNeedsSave"));
            return;
        }
        String assetsSetting = host.config().getSettings().getMarkdownAssetsFolder();
        CodeArea view = b.getFocusedArea();
        int at = view.getCaretPosition();
        OffFx.then(
                "markdown-image-write",
                () -> {
                    Path assets = MarkdownImagePaste.assetsDir(baseDir, assetsSetting);
                    Files.createDirectories(assets);
                    List<Path[]> placed = new ArrayList<>(); // {target, copied?}
                    for (File f : files) {
                        String ext = extensionOf(f.getName());
                        String base = stripExtension(f.getName());
                        Path source = f.toPath().toAbsolutePath().normalize();
                        Path target = source;
                        boolean copied = false;
                        if (!source.startsWith(baseDir.normalize())) { // beside the document: link it, no copy
                            String name =
                                    MarkdownImagePaste.uniqueFileName(n -> Files.exists(assets.resolve(n)), base, ext);
                            target = assets.resolve(name);
                            Files.copy(source, target);
                            copied = true;
                        }
                        placed.add(new Path[] {target, copied ? target : null});
                    }
                    return placed;
                },
                done -> {
                    List<Path[]> placed = done.value();
                    if (placed == null) {
                        host.setStatus(tr("status.markdown.imageFailed", done.why()));
                        return;
                    }
                    StringBuilder out = new StringBuilder();
                    for (int i = 0; i < placed.size(); i++) {
                        Path target = placed.get(i)[0];
                        if (placed.get(i)[1] != null) {
                            b.markdown().sessionImages().add(target);
                        }
                        String rel = MarkdownImagePaste.relativePath(baseDir, target);
                        if (out.length() > 0) {
                            out.append('\n');
                        }
                        out.append(markupImageSnippet(
                                b,
                                rel,
                                alt == null ? stripExtension(files.get(i).getName()) : alt));
                    }
                    if (insertAtDrop(view, at, out.toString())) {
                        host.setStatus(tr("status.markdown.imageDropped", files.size()));
                    }
                });
    }

    /**
     * Handles a raw image / image URL dragged from a web browser onto a Markdown buffer: encodes a raw
     * dragged image now (FX thread), then off the FX thread downloads the URL (or uses the encoded bytes)
     * into {@code assets/} and inserts {@code ![](assets/…)}. If everything fails but a URL exists, it
     * falls back to referencing the remote URL directly (the preview loads http(s) images).
     */
    void insertWebImage(EditorBuffer b, Image image, String url) {
        Path file = b.getPath();
        Path baseDir = file == null ? null : file.toAbsolutePath().getParent();
        if (baseDir == null || !host.isLocalBuffer(b)) {
            host.setStatus(tr("status.markdown.imageNeedsSave"));
            return;
        }
        // Encode a raw dragged image now, on the FX thread (PixelReader), before going off-thread.
        byte[] inlinePng = image != null ? PreviewImageLoader.imageToPng(image) : null;
        // The drop moved the caret to where the image goes; the download may end after the caret left.
        CodeArea view = b.getFocusedArea();
        int at = view.getCaretPosition();
        host.setStatus(tr("status.markdown.imageDownloading"));
        Thread.ofPlatform().daemon().name("md-web-image").start(() -> {
            WebImage found = resolveWebImage(url, inlinePng, u -> {
                try {
                    return PreviewImageLoader.fetchBytes(u);
                } catch (Exception e) {
                    return null; // fall back to the encoded image / a remote reference
                }
            });
            String snippet;
            byte[] bytes = found.bytes();
            String ext = found.ext(); // set whenever bytes are
            try {
                if (bytes != null && ext != null) {
                    Path assets = MarkdownImagePaste.assetsDir(
                            baseDir, host.config().getSettings().getMarkdownAssetsFolder());
                    Files.createDirectories(assets);
                    String name = MarkdownImagePaste.uniqueFileName(
                            n -> Files.exists(assets.resolve(n)), webImageBaseName(url), ext);
                    Path target = assets.resolve(name);
                    Files.write(target, bytes);
                    Platform.runLater(() -> b.markdown().sessionImages().add(target));
                    snippet = markupImageSnippet(
                            b, MarkdownImagePaste.relativePath(baseDir, target), stripExtension(name));
                } else if (found.remote()) {
                    snippet = markupImageSnippet(b, url, "");
                } else {
                    snippet = found.link();
                }
            } catch (Exception ex) {
                Platform.runLater(
                        () -> host.setStatus(tr("status.markdown.imageFailed", String.valueOf(ex.getMessage()))));
                return;
            }
            Platform.runLater(() -> {
                if (snippet == null) {
                    host.setStatus(tr("status.markdown.imageFailed", ""));
                } else if (insertAtDrop(view, at, snippet)) {
                    host.setStatus(tr("status.markdown.imageDropped", 1));
                }
            });
        });
    }

    /**
     * What a dropped web image turned out to be: {@code bytes} of an image to save as {@code .ext}; else a
     * {@code remote} image to reference by its address (it could not be fetched now); else a {@code link}
     * to insert because the address did not hold an image; all empty when there is nothing to insert.
     */
    record WebImage(
            byte @Nullable [] bytes,
            @Nullable String ext,
            boolean remote,
            @Nullable String link) {}

    /**
     * Decides what to insert for a web image drop of {@code url} (may be null) and/or an already encoded
     * {@code inlinePng}. The downloaded bytes count only when they <em>are</em> an image
     * ({@link com.editora.markdown.MarkdownImagePaste#sniffImageType}) — a page of HTML is never written into
     * {@code assets/} under an image's name — and their type decides the extension when the address has none.
     */
    static WebImage resolveWebImage(
            String url, byte @Nullable [] inlinePng, Function<String, byte @Nullable []> fetch) {
        boolean hasUrl = url != null && !url.isBlank();
        byte[] fetched = hasUrl ? fetch.apply(url) : null;
        String type = fetched == null ? null : MarkdownImagePaste.sniffImageType(fetched);
        if (type != null) {
            return new WebImage(fetched, MarkdownImagePaste.extensionForUrl(url, type), false, null);
        }
        if (inlinePng != null) {
            return new WebImage(inlinePng, "png", false, null);
        }
        if (!hasUrl) {
            return new WebImage(null, null, false, null);
        }
        boolean unreachable = fetched == null || fetched.length == 0;
        return unreachable
                ? new WebImage(null, null, true, null)
                : new WebImage(null, null, false, MarkdownImagePaste.linkFromDrag(url, null));
    }

    /** Inserts {@code text} at {@code offset} of {@code view} unless its buffer has been closed meanwhile. */
    static boolean insertAtDrop(CodeArea view, int offset, String text) {
        if (view.getScene() == null) {
            return false;
        }
        view.insertText(Math.max(0, Math.min(offset, view.getLength())), text);
        return true;
    }

    /** A file-name base for a dragged web image: the URL's last path segment (sans extension), else "image". */
    static String webImageBaseName(String url) {
        if (url == null || url.startsWith("data:")) {
            return "image";
        }
        String u = url;
        int q = u.indexOf('?');
        if (q >= 0) {
            u = u.substring(0, q);
        }
        int h = u.indexOf('#');
        if (h >= 0) {
            u = u.substring(0, h);
        }
        int slash = u.lastIndexOf('/');
        String seg = slash >= 0 ? u.substring(slash + 1) : u;
        int dot = seg.lastIndexOf('.');
        if (dot > 0) {
            seg = seg.substring(0, dot);
        }
        seg = seg.replaceAll("[^A-Za-z0-9_-]", "");
        return seg.isBlank() ? "image" : seg;
    }

    static String extensionOf(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 && dot < name.length() - 1 ? name.substring(dot + 1).toLowerCase(Locale.ROOT) : "png";
    }

    static String stripExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    /** Encodes {@code argb} ({@code w} by {@code h}) as a PNG at {@code target}. Off the FX thread. */
    static void writePng(int[] argb, int w, int h, Path target) throws IOException {
        BlockingSites.enter("EditingCoordinator.writePng");
        BufferedImage bi = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        bi.setRGB(0, 0, w, h, argb, 0, w);
        if (!ImageIO.write(bi, "png", target.toFile())) {
            throw new IOException("no PNG writer");
        }
    }

    /** Writes a JavaFX {@code Image} to a PNG via headless Java2D (no {@code javafx.swing} dependency). */
    static void writeFxImageToPng(Image img, Path target) throws IOException {
        int w = (int) Math.round(img.getWidth());
        int h = (int) Math.round(img.getHeight());
        BufferedImage bi = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        PixelReader reader = img.getPixelReader();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                bi.setRGB(x, y, reader.getArgb(x, y));
            }
        }
        ImageIO.write(bi, "png", target.toFile());
    }

    void onFind() {
        if (host.findBar().isShown()) {
            host.findBar().hideBar();
        } else {
            host.findBar().show(false);
        }
    }

    /** The prefix argument ({@code C-u}) available while a count-aware command runs, else null. */
    @Nullable
    Integer currentPrefixArg;

    /** Inserts {@code ch} {@code count} times at the caret as one undoable edit ({@code C-u 40 -}). */
    void selfInsertRepeat(char ch, int count) {
        if (count <= 0 || !activeEditable()) {
            return;
        }
        CodeArea area = host.activeArea();
        if (area != null) {
            area.insertText(area.getCaretPosition(), String.valueOf(ch).repeat(count));
            area.requestFollowCaret(); // the key was consumed, so the area's own follow never runs
        }
    }

    void setMark() {
        EditorBuffer buffer = host.activeBuffer();
        CodeArea area = buffer == null ? null : buffer.getFocusedArea();
        if (buffer == null || area == null) {
            return;
        }
        if (currentPrefixArg != null) {
            popMark(); // Emacs C-u C-SPC = pop-to-mark instead of setting a new one
            return;
        }
        int caret = area.getCaretPosition();
        if (buffer.severalCarets()) {
            EachCaret.put(
                    buffer, EachCaret.places("", buffer.caretSelections(), (t, anchor, at) -> new int[] {at, at}));
        }
        area.selectRange(caret, caret); // anchor = caret; ADJUST moves then extend from here
        activateMark();
        buffer.pushMark(caret); // record on the mark ring so pop-mark can return here later
        host.setStatus(tr("status.markSet"));
    }

    /**
     * Emacs {@code pop-to-mark} ({@code C-x C-SPC}): move point to the most recent mark on this buffer's
     * ring, cycling on repeat. The current point rotates to the back of the ring, so repeated pops walk
     * back through every mark and return to where you started.
     */
    void popMark() {
        EditorBuffer buffer = host.activeBuffer();
        CodeArea area = buffer == null ? null : buffer.getFocusedArea();
        if (buffer == null || area == null) {
            return;
        }
        OptionalInt target = buffer.popMark(area.getCaretPosition());
        if (target.isEmpty()) {
            host.setStatus(tr("status.markRing.empty"));
            return;
        }
        deactivateMark();
        area.moveTo(Math.min(target.getAsInt(), area.getLength()));
        area.requestFollowCaret();
        host.setStatus(tr("status.markRing.popped", buffer.markRingSize()));
    }

    /** Emacs {@code C-x C-x}: move the caret to the mark (and the mark to the caret). */
    void exchangePointAndMark() {
        EditorBuffer buffer = host.activeBuffer();
        if (buffer != null && buffer.severalCarets()) {
            if (buffer.anyCaretSelection()) {
                EachCaret.put(buffer, EachCaret.places("", buffer.caretSelections(), (t, anchor, caret) ->
                        new int[] {caret, anchor}));
                activateMark();
            }
            return;
        }
        CodeArea area = host.activeArea();
        if (area == null || area.getSelection().getLength() == 0) {
            return;
        }
        area.selectRange(area.getCaretPosition(), area.getAnchor());
        activateMark();
        area.requestFollowCaret();
    }

    /** Clears the Emacs mark (e.g. after a clipboard action or a mouse click). */
    void deactivateMark() {
        EditorBuffer buffer = host.activeBuffer();
        if (buffer != null) {
            activeMarks.remove(buffer);
        }
    }

    void withArea(Consumer<CodeArea> action) {
        if (!activeEditable()) {
            return;
        }
        CodeArea area = host.activeArea();
        if (area != null) {
            action.accept(area);
        }
    }

    /**
     * Guards mutating commands: returns {@code false} (and echoes a hint) when the active buffer is
     * read-only (huge-file or user View mode), so edits are refused instead of bypassing
     * {@code setEditable(false)} via the app's own commands. Returns {@code true} when there is no
     * buffer or it is editable.
     */
    boolean activeEditable() {
        EditorBuffer buffer = host.activeBuffer();
        if (buffer != null && !buffer.isEditable()) {
            host.setStatus(ChordHint.tr("status.bufferReadOnly", "view.toggleReadOnly"));
            return false;
        }
        if (buffer != null && buffer.isPreviewOnly()) {
            // Only the rendering is on screen: an edit would land at a caret nobody can see.
            host.setStatus(tr("status.previewCannotEdit"));
            return false;
        }
        return true;
    }

    /**
     * A line command — Insert Line Below / Above, Delete Line, Select Line, Indent / Outdent Lines — at every
     * caret of the active buffer. An edit that changes a Markdown list numbered in sequence renumbers it.
     */
    void lineCommand(EditorBuffer.LineCommand command) {
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null) {
            return;
        }
        if (command == EditorBuffer.LineCommand.SELECT) {
            buffer.lineCommand(command);
        } else if (activeEditable()) {
            renumberingList(() -> buffer.lineCommand(command));
        }
    }

    /** Complete Current Statement at every caret (the {@code edit.completeStatement} command). */
    void completeStatement() {
        EditorBuffer buffer = host.activeBuffer();
        if (buffer != null && activeEditable()) {
            buffer.completeStatement();
        }
    }

    /** Manually opens the autocomplete popup for the active buffer (the {@code edit.completion} command). */
    void triggerCompletion() {
        EditorBuffer b = host.activeBuffer();
        if (b != null) {
            b.triggerCompletion();
        }
    }

    /**
     * Asks the active buffer's language server for ghost-text suggestions at the caret (the {@code edit.inlineCompletion}
     * command); says so when no server of the file offers them or the setting is off.
     */
    void triggerInlineCompletion() {
        EditorBuffer b = host.activeBuffer();
        if (b == null) {
            return;
        }
        if (!b.inlineCompletionActive()) {
            host.setStatus(tr("status.inlineCompletion.unavailable"));
            return;
        }
        b.triggerInlineCompletion();
    }

    /** {@code edit.inlineCompletion.next} ({@code step} 1) and {@code .previous} (-1): another suggestion. */
    void cycleInlineCompletion(int step) {
        EditorBuffer b = host.activeBuffer();
        if (b != null) {
            b.cycleInlineCompletion(step);
        }
    }

    /** {@code edit.inlineCompletion.acceptWord}: the next word of the suggestion shown. */
    void acceptInlineCompletionWord() {
        EditorBuffer b = host.activeBuffer();
        if (b != null) {
            b.acceptInlineCompletionWord();
        }
    }

    /** Toggles the completion documentation popup for the open completion list (the {@code edit.completionDoc}
     *  command, Ctrl+Q — IntelliJ "quick documentation"). */
    void toggleCompletionDoc() {
        EditorBuffer b = host.activeBuffer();
        if (b != null) {
            b.toggleCompletionDoc();
        }
    }

    void toggleComment() {
        if (!activeEditable()) {
            return;
        }
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null) {
            return;
        }
        // The comment logic lives on the buffer (so the editor right-click menu can invoke it too). It runs off the
        // FX thread, and so does the reason for a refusal, read from the same text (PERF-01, Pauta 6.2.0).
        CodeArea a = buffer.getFocusedArea() != null ? buffer.getFocusedArea() : buffer.getArea();
        int start = a.getSelection().getStart();
        int end = a.getSelection().getEnd();
        String language = buffer.getLanguage();
        boolean supports = buffer.supportsComments();
        Consumer<@Nullable String> said = why -> {
            if (why != null) {
                host.setStatus(tr(why));
            }
        };
        if (!buffer.toggleComment(said, text -> commentRefusal(text, start, end, language, supports))) {
            host.setStatus(tr("status.noCommentSyntax"));
        }
    }

    /**
     * Why Toggle Comment made no edit, as a message key: with comment syntax available the refusals left are a shebang
     * line, a here-doc, a PHP opener, a selection across languages and a block comment that would nest. Pure.
     */
    static String commentRefusal(String text, int start, int end, String language, boolean supports) {
        if (!supports) {
            return "status.noCommentSyntax";
        }
        if (Commenter.onlyShebang(text, start, end, Commenter.styleFor(language))) {
            return "status.commentShebang";
        }
        if (Commenter.intoHereDoc(text, start, end, language)) {
            return "status.commentHereDoc";
        }
        if (Commenter.onPhpOpener(text, start, end, language)) {
            return "status.commentPhpOpener";
        }
        return Commenter.mixesLanguages(text, start, end, language)
                ? "status.commentMixedLanguages"
                : "status.commentCannotNest";
    }

    /** What the last kill at several carets took from each of them. */
    private final EachCaret.Pieces killPieces = new EachCaret.Pieces();

    private final EachCaret.Ladder caretLadder = new EachCaret.Ladder();

    /** An edit as a {@link Indenter.TabEdit}, its caret bare. */
    private static Indenter.TabEdit bare(int from, int to, String replacement, int caret) {
        return new Indenter.TabEdit(from, to, replacement, caret, caret);
    }

    /** The document as {@link #linesAsUnits} gives it, for the lines of every caret. */
    private static String unitsAtEachCaret(EditorBuffer buffer, CodeArea area) {
        int[] pars = buffer.caretSelections().stream()
                .flatMapToInt(Arrays::stream)
                .map(offset -> paragraphOf(area, offset))
                .distinct()
                .toArray();
        return buffer.getFoldManager().linesAsUnits(area.getText(), pars);
    }

    /** {@code plan}, worked out on {@link #unitsAtEachCaret}, for the real text. */
    private static MultiTab.Plan restored(EditorBuffer buffer, MultiTab.Plan plan) {
        return new MultiTab.Plan(
                plan.changes().stream()
                        .map(c -> new MultiTab.Change(
                                c.from(), c.to(), buffer.getFoldManager().restoreBreaks(c.replacement())))
                        .toList(),
                plan.ranges());
    }

    /**
     * Moves every caret to where {@code nav} takes it, extending its selection while the mark is active; false when
     * there is only one, which the caller moves. The text is read at once, as the single-caret motions read it.
     */
    boolean moveEachCaret(ToIntBiFunction<String, Integer> nav) {
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null || !buffer.severalCarets()) {
            return false;
        }
        EachCaret.put(
                buffer,
                EachCaret.places(
                        buffer.getFocusedArea().getText(), buffer.caretSelections(), motion(nav, markActive())));
        return true;
    }

    private static EachCaret.Place motion(ToIntBiFunction<String, Integer> nav, boolean extend) {
        return (text, anchor, caret) -> {
            int to = nav.applyAsInt(text, caret);
            return new int[] {extend ? anchor : to, to};
        };
    }

    /** As {@link #moveEachCaret}, for what searches the document: off the FX thread. {@code select} sets the mark. */
    private boolean placeEachCaretLater(EachCaret.Place place, boolean select) {
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null || !buffer.severalCarets()) {
            return false;
        }
        EachCaret.look(
                MOTION_SITE,
                buffer,
                (text, carets) -> {
                    List<int[]> places = EachCaret.places(text, carets, place);
                    return EachCaret.same(places, carets) ? null : places;
                },
                places -> {
                    EachCaret.put(buffer, places);
                    if (select) {
                        activateMark();
                    }
                });
        return true;
    }

    /** Moves the caret, or every caret, to where {@code nav} takes it. */
    void moveTo(ToIntBiFunction<String, Integer> nav) {
        if (!moveEachCaret(nav)) {
            moveAndFollow(a -> a.moveTo(nav.applyAsInt(a.getText(), a.getCaretPosition()), host.selPolicy()));
        }
    }

    /** Emacs {@code delete-char} at every caret: the selection there, else the character after it. */
    void deleteChar() {
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null || !activeEditable() || !buffer.multiDeleteNext()) {
            withArea(CodeArea::deleteNextChar);
        }
    }

    /** {@link #emacsKill} at several carets: each caret's text joins the kill ring as one entry, a line for each. */
    private void killAtEachCaret(
            EditorBuffer buffer, CodeArea area, MultiTab.@Nullable Plan plan, KillRing.Direction dir) {
        if (plan == null || plan.changes().isEmpty()) {
            return;
        }
        List<String> killed =
                plan.changes().stream().map(c -> area.getText(c.from(), c.to())).toList();
        boolean onto = continuesPreviousKill(buffer, area.getCaretPosition())
                && killPieces.continues(killed.size(), killRing.current());
        buffer.applyPlan(restored(buffer, plan));
        String text = killPieces.record(killed, onto, dir == KillRing.Direction.BACKWARD);
        if (onto) {
            killRing.replaceNewest(text);
        } else {
            killRing.kill(text, dir, false);
        }
        noteKill(buffer, area, text);
        deactivateMark();
        area.requestFocus();
    }

    /** Applies an Emacs transpose (chars/words/lines) to the active editable buffer at the caret. */
    void transpose(BiFunction<String, Integer, Transposer.Edit> op) {
        if (!activeEditable()) {
            return;
        }
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null) {
            return;
        }
        CodeArea area = buffer.getFocusedArea();
        if (buffer.severalCarets()) {
            PendingTagJoin.settle(area);
            MultiTab.Plan plan =
                    EachCaret.plan(unitsAtEachCaret(buffer, area), buffer.caretSelections(), (text, anchor, caret) -> {
                        Transposer.Edit e = op.apply(text, caret);
                        return e == null ? null : bare(e.from(), e.to(), e.replacement(), e.caret());
                    });
            if (plan != null) {
                buffer.applyPlan(restored(buffer, plan));
                area.requestFocus();
            }
            return;
        }
        Transposer.Edit edit = settled(area, () -> op.apply(linesAsUnits(buffer, area), area.getCaretPosition()));
        if (edit == null) {
            return;
        }
        replaceAndPlace(
                area, edit.from(), edit.to(), buffer.getFoldManager().restoreBreaks(edit.replacement()), edit.caret());
        area.requestFocus();
    }

    /**
     * The edit {@code compute} makes at the caret, computed again once a pending close-tag join is put back as the
     * user's own text: computed on the joined closer, it would edit the closer's name, which
     * auto-rename carries to the start tag.
     */
    private static <E> @Nullable E settled(CodeArea area, Supplier<@Nullable E> compute) {
        E edit = compute.get();
        return edit != null && PendingTagJoin.settle(area) ? compute.get() : edit;
    }

    /**
     * Replaces {@code [from, to)} with {@code text} and puts the caret at {@code caret} as the edit sees it, carried
     * across what moved it meanwhile: auto-rename mirrors a tag-name edit onto the paired tag
     * at once and shifts the caret when that tag is above, so a caret placed at the offset computed before the edit
     * landed in the next element's name (or past the end of the document).
     */
    private static void replaceAndPlace(CodeArea area, int from, int to, String text, int caret) {
        area.replaceText(from, to, text);
        area.moveTo(Math.clamp(area.getCaretPosition() - (from + text.length() - caret), 0, area.getLength()));
    }

    /**
     * The document text as a line command should see it: a collapsed fold's header and its hidden body are
     * one line (see {@link FoldManager#linesAsUnits}), so killing, duplicating or moving "the line" takes
     * the whole folded block instead of stranding its body.
     */
    private static String linesAsUnits(EditorBuffer buffer, CodeArea area) {
        return buffer.getFoldManager().linesAsUnits(area.getText(), area.getCurrentParagraph());
    }

    /** Applies a pure {@link com.editora.editops.LineOps} edit to the active area (duplicate / move line). */
    void lineOp(BiFunction<String, Integer, LineOps.Edit> op) {
        lineOp(op, null, null);
    }

    /** A line command at several carets, given the text and {@link EditorBuffer#caretSelections()}. */
    interface EachLineOp {
        MultiTab.Plan apply(String text, List<int[]> carets);
    }

    /** Move line up/down: the move, then — in an ordered Markdown list — the list numbered in sequence again. */
    void moveLines(BiFunction<String, Integer, LineOps.Edit> op, LineBlockOp blockOp, EachLineOp eachOp) {
        lineOp(op, blockOp, eachOp);
    }

    private static int paragraphOf(CodeArea area, int offset) {
        return area.offsetToPosition(offset, TwoDimensional.Bias.Forward).getMajor();
    }

    /** A block form of a {@link com.editora.editops.LineOps} command: {@code (text, selStart, selEnd)}. */
    interface LineBlockOp {
        LineOps.@Nullable BlockEdit apply(String text, int selStart, int selEnd);
    }

    /**
     * {@link #lineOp(java.util.function.BiFunction)}, acting on every line of a selection as one block
     * (which stays selected) when there is one — a selection used to collapse and only the caret's line
     * moved.
     */
    void lineOp(
            BiFunction<String, Integer, LineOps.Edit> op, @Nullable LineBlockOp blockOp, @Nullable EachLineOp eachOp) {
        renumberingList(() -> applyLineOp(op, blockOp, eachOp));
    }

    /**
     * Runs a line command ({@code edit}: move, duplicate, delete a line) and, when it changed an ordered
     * Markdown list that was numbered in sequence, numbers the list in sequence again as part of the same
     * undo step. A list numbered out of sequence on purpose (or by hand) is left as its author numbered it.
     */
    void renumberingList(Runnable edit) {
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null || !buffer.isMarkdown() || !activeEditable()) {
            edit.run();
            return;
        }
        boolean inOrder = buffer.markdown().listInOrder();
        long version = buffer.docVersion();
        edit.run();
        if (inOrder && buffer.docVersion() != version) {
            buffer.markdown().renumberListAtCaret();
        }
    }

    private void applyLineOp(
            BiFunction<String, Integer, LineOps.Edit> op, @Nullable LineBlockOp blockOp, @Nullable EachLineOp eachOp) {
        if (!activeEditable()) {
            return;
        }
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null) {
            return;
        }
        CodeArea area = buffer.getFocusedArea();
        if (eachOp != null && buffer.severalCarets()) {
            List<int[]> carets = buffer.caretSelections();
            MultiTab.Plan plan = restored(buffer, eachOp.apply(unitsAtEachCaret(buffer, area), carets));
            if (!plan.changes().isEmpty()) {
                for (int[] c : carets) { // opened, as for one caret: a copy must not land in a hidden run
                    buffer.getFoldManager().expandHeaderAt(Math.min(c[0], c[1]));
                    buffer.getFoldManager().expandHeaderAt(Math.max(c[0], c[1]));
                }
                buffer.applyPlan(plan);
                area.requestFocus();
            }
            return;
        }
        if (blockOp != null && area.getSelection().getLength() > 0) {
            int start = area.getSelection().getStart();
            int end = area.getSelection().getEnd();
            // Folds next to either end of the block move (or are moved over) as units.
            String text = area.getText();
            String units = buffer.getFoldManager().linesAsUnits(text, paragraphOf(area, start), paragraphOf(area, end));
            LineOps.BlockEdit edit = blockOp.apply(units, start, end);
            if (edit == null) {
                return;
            }
            boolean caretFirst = area.getCaretPosition() == start;
            buffer.getFoldManager().expandHeaderAt(start);
            buffer.getFoldManager().expandHeaderAt(end);
            area.replaceText(edit.from(), edit.to(), buffer.getFoldManager().restoreBreaks(edit.replacement()));
            area.selectRange(
                    caretFirst ? edit.selEnd() : edit.selStart(), caretFirst ? edit.selStart() : edit.selEnd());
            area.requestFocus();
            return;
        }
        LineOps.Edit edit = op.apply(linesAsUnits(buffer, area), area.getCaretPosition());
        if (edit == null) {
            return;
        }
        // The duplicate/moved block ends up expanded: its copy would otherwise be inserted into the hidden
        // run (and the caret with it).
        buffer.getFoldManager().expandHeaderAt(area.getCaretPosition());
        replaceAndPlace(
                area, edit.from(), edit.to(), buffer.getFoldManager().restoreBreaks(edit.replacement()), edit.caret());
        area.requestFocus();
    }

    /**
     * Applies a pure {@link com.editora.editops.EmacsEdits} caret-based edit (backward-kill-word, the
     * case-word commands, join-line, the whitespace commands, open-line, kill-whole-line, …) to the
     * active editable buffer. Mirrors {@link #transpose} / {@link #lineOp}.
     */
    void emacsEdit(BiFunction<String, Integer, EmacsEdits.Edit> op) {
        if (!activeEditable()) {
            return;
        }
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null) {
            return;
        }
        CodeArea area = buffer.getFocusedArea();
        if (buffer.severalCarets()) {
            PendingTagJoin.settle(area);
            EachCaret.edit(buffer, (text, anchor, caret) -> {
                EmacsEdits.Edit e = op.apply(text, caret);
                return e == null ? null : bare(e.from(), e.to(), e.replacement(), e.caret());
            });
            deactivateMark();
            area.requestFocus();
            return;
        }
        EmacsEdits.Edit edit = settled(area, () -> op.apply(area.getText(), area.getCaretPosition()));
        if (edit == null) {
            return;
        }
        replaceAndPlace(area, edit.from(), edit.to(), edit.replacement(), edit.caret());
        deactivateMark();
        area.requestFocus();
    }

    /**
     * Whether a kill starting here continues the previous one (Emacs: {@code last-command} was a kill),
     * in which case the text accumulates into the newest ring entry instead of pushing a new one.
     */
    boolean continuesPreviousKill(EditorBuffer buffer, int caret) {
        return buffer == lastKillBuffer.get() && buffer.docVersion() == lastKillDocVersion && caret == lastKillCaret;
    }

    /**
     * Records {@code text} as killed and mirrors the resulting ring entry to the system clipboard (Emacs'
     * {@code select-enable-clipboard}), then remembers this position so an immediately following kill
     * accumulates. Call <em>after</em> the deletion has been applied — the caret and document version are
     * read as they now stand — and pass the {@code merge} verdict taken <em>before</em> it, since applying
     * the edit has already bumped {@link EditorBuffer#docVersion()} past the recorded one.
     */
    void pushKill(EditorBuffer buffer, CodeArea area, String text, KillRing.Direction dir, boolean merge) {
        if (text == null || text.isEmpty()) {
            return;
        }
        killRing.kill(text, dir, merge);
        noteKill(buffer, area, text);
    }

    /** The rest of {@link #pushKill}, once the text is on the ring. */
    private void noteKill(EditorBuffer buffer, CodeArea area, String text) {
        setClipboardString(killRing.current()); // the whole accumulated entry, as Emacs does
        // a yank into Java asks jdtls with this file's imports, as a cut's paste does
        JdtlsPaste.copied(Objects.requireNonNullElse(killRing.current(), text), buffer.getPath());
        lastKillBuffer = new WeakReference<>(buffer);
        lastKillDocVersion = buffer.docVersion();
        lastKillCaret = area.getCaretPosition();
        invalidateYank();
        host.refreshPasteState();
    }

    /** Mirrors whatever a cut/copy just placed on the clipboard into the ring as a fresh entry. */
    void adoptClipboardAsKill() {
        Clipboard cb = Clipboard.getSystemClipboard();
        if (cb.hasString()) {
            pushSave(cb.getString());
            EditorBuffer b = host.activeBuffer(); // a paste into Java asks jdtls with this file's imports (A11)
            JdtlsPaste.copied(cb.getString(), b == null ? null : b.getPath());
        }
    }

    /** Records copied (not killed) text: a fresh ring entry, never an accumulation. */
    void pushSave(String text) {
        killRing.save(text);
        invalidateYank();
        resetKillAccumulation();
    }

    /** Breaks any consecutive-kill run, so the next kill starts a new ring entry. */
    void resetKillAccumulation() {
        lastKillBuffer = NO_BUFFER;
        lastKillDocVersion = -1;
        lastKillCaret = -1;
    }

    void invalidateYank() {
        lastYankBuffer = NO_BUFFER;
        lastYankDocVersion = -1;
        lastYankStart = -1;
        lastYankEnd = -1;
        unwatchYank();
    }

    void recordYank(EditorBuffer buffer, int start, int end) {
        lastYankBuffer = new WeakReference<>(buffer);
        lastYankDocVersion = buffer.docVersion();
        lastYankStart = start;
        lastYankEnd = end;
        unwatchYank();
        // a paste's imports landing above the yank move it, and M-y still replaces it; the
        // watch is kept by the area itself, so a closed tab's buffer is not held here
        CodeArea watched = buffer.getArea();
        yankWatched = new WeakReference<>(watched);
        watched.getProperties().put(YANK_WATCH, watched.plainTextChanges().subscribe(c -> {
            if (buffer == lastYankBuffer.get()
                    && lastYankDocVersion == buffer.docVersion() - 1
                    && c.getPosition() + c.getRemoved().length() <= lastYankStart
                    && importsOnly(c.getRemoved())
                    && importsOnly(c.getInserted())) {
                int delta = c.getInserted().length() - c.getRemoved().length();
                lastYankStart += delta;
                lastYankEnd += delta;
                lastYankDocVersion = buffer.docVersion();
            }
        }));
    }

    /** The area {@link #recordYank} watches, its watch kept in its properties under {@link #YANK_WATCH}. */
    private WeakReference<CodeArea> yankWatched = new WeakReference<>(null);

    private static final Object YANK_WATCH = new Object();

    private void unwatchYank() {
        CodeArea area = yankWatched.get();
        if (area != null && area.getProperties().remove(YANK_WATCH) instanceof Subscription s) {
            s.unsubscribe();
        }
        yankWatched = new WeakReference<>(null);
    }

    /** Whether {@code text} is only Java import lines and blanks: a paste-imports edit. */
    static boolean importsOnly(String text) {
        return text.lines().allMatch(l -> l.isBlank() || l.strip().matches("import\\s+(static\\s+)?[\\w.$*]+\\s*;"));
    }

    void setClipboardString(@Nullable String text) {
        if (text == null || text.isEmpty()) {
            return;
        }
        ClipboardContent content = new ClipboardContent();
        content.putString(text);
        Clipboard.getSystemClipboard().setContent(content);
    }

    /**
     * The variant of {@link #emacsEdit} for the commands that <em>kill</em> (the removed text joins the
     * kill ring) rather than merely delete: {@code C-k}, {@code M-d}, {@code M-DEL}, {@code C-M-k},
     * {@code C-S-DEL}. The plain {@code emacsEdit} still backs {@code delete-horizontal-space} and
     * friends, which Emacs likewise keeps off the ring.
     */
    void emacsKill(BiFunction<String, Integer, EmacsEdits.@Nullable Edit> op, KillRing.Direction dir) {
        if (!activeEditable()) {
            return;
        }
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null) {
            return;
        }
        CodeArea area = buffer.getFocusedArea();
        if (buffer.severalCarets()) {
            PendingTagJoin.settle(area);
            killAtEachCaret(
                    buffer,
                    area,
                    EachCaret.plan(unitsAtEachCaret(buffer, area), buffer.caretSelections(), killEdit(op)),
                    dir);
            return;
        }
        EmacsEdits.Edit edit = settled(area, () -> op.apply(linesAsUnits(buffer, area), area.getCaretPosition()));
        if (edit == null) {
            return;
        }
        boolean merge = continuesPreviousKill(buffer, area.getCaretPosition()); // decide before the edit
        String killed = area.getText(edit.from(), edit.to());
        replaceAndPlace(
                area, edit.from(), edit.to(), buffer.getFoldManager().restoreBreaks(edit.replacement()), edit.caret());
        pushKill(buffer, area, killed, dir, merge);
        deactivateMark();
        area.requestFocus();
    }

    private static EachCaret.Edit killEdit(BiFunction<String, Integer, EmacsEdits.@Nullable Edit> op) {
        return (text, anchor, caret) -> {
            EmacsEdits.Edit e = op.apply(text, caret);
            return e == null ? null : bare(e.from(), e.to(), e.replacement(), e.caret());
        };
    }

    /**
     * A yank of the last kill made at as many carets as there are now: each gets its own piece back, line breaks and
     * all. False for anything else, which the buffer pastes by lines.
     */
    private boolean yankPieces(EditorBuffer buffer) {
        Clipboard cb = Clipboard.getSystemClipboard();
        if (!buffer.severalCarets() || !cb.hasString()) {
            return false;
        }
        List<int[]> carets = buffer.caretSelections();
        List<String> pieces = killPieces.of(LineEndings.toLf(cb.getString()), carets.size());
        if (pieces == null) {
            return false;
        }
        List<int[]> order = new ArrayList<>(carets);
        order.sort(Comparator.comparingInt(c -> c[1]));
        Map<Integer, String> byCaret = new HashMap<>();
        for (int i = 0; i < order.size(); i++) {
            byCaret.put(order.get(i)[1], pieces.get(i));
        }
        return EachCaret.edit(buffer, (text, anchor, caret) -> {
            String piece = Objects.requireNonNull(byCaret.get(caret));
            int from = Math.min(anchor, caret);
            return bare(from, Math.max(anchor, caret), piece, from + piece.length());
        });
    }

    /**
     * Emacs {@code yank} ({@code C-y}) for the plain paste path: inserts the current ring entry. The
     * system clipboard wins when it holds something the ring doesn't (i.e. the user copied in another
     * application) — Emacs' {@code interprogram-paste-function}. Returns false when there is nothing to
     * yank, so the caller can fall back to the platform paste.
     */
    boolean yankFromRing(EditorBuffer buffer, CodeArea area) {
        Clipboard cb = Clipboard.getSystemClipboard();
        if (cb.hasString()) {
            killRing.adoptExternal(cb.getString());
        }
        String text = killRing.current();
        if (text == null || text.isEmpty()) {
            return false;
        }
        var sel = area.getSelection();
        int start = sel.getStart();
        text = forJavaLiteral(buffer, area, start, text);
        area.replaceText(start, sel.getEnd(), text);
        area.moveTo(start + text.length());
        recordYank(buffer, start, start + text.length());
        resetKillAccumulation();
        return true;
    }

    /** {@code text} pasted at {@code at} of a Java file: escaped inside a string literal. */
    private static String forJavaLiteral(EditorBuffer buffer, CodeArea area, int at, String text) {
        return buffer.getPath() != null && buffer.getPath().toString().endsWith(".java")
                ? JavaStringPaste.forPaste(area.getText(), at, text)
                : text;
    }

    /** Remembers whether the selection about to be copied is inside one Java string literal: escaped already (AK2). */
    private static void noteLiteralCopy(@Nullable EditorBuffer b, CodeArea area) {
        var sel = area.getSelection();
        JavaStringPaste.copied(
                area.getSelectedText(),
                b != null
                        && b.getPath() != null
                        && b.getPath().toString().endsWith(".java")
                        && JavaStringPaste.withinLiteral(area.getText(), sel.getStart(), sel.getEnd()));
    }

    /**
     * Emacs {@code yank-pop} ({@code M-y}): replaces the text the immediately preceding yank inserted
     * with the next-older ring entry. Only legal directly after a yank — if the document has moved since,
     * there is no known range to replace and we say so rather than guessing.
     */
    void yankPop() {
        if (!activeEditable()) {
            return;
        }
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null) {
            return;
        }
        CodeArea area = buffer.getFocusedArea();
        if (buffer != lastYankBuffer.get() || buffer.docVersion() != lastYankDocVersion || lastYankStart < 0) {
            host.setStatus(tr("status.yankPop.notAfterYank"));
            return;
        }
        if (killRing.size() < 2) {
            host.setStatus(tr("status.yankPop.ringEmpty"));
            return;
        }
        String entry = killRing.rotate();
        if (entry == null) {
            return;
        }
        String text = forJavaLiteral(buffer, area, lastYankStart, entry);
        area.replaceText(lastYankStart, lastYankEnd, text);
        area.moveTo(lastYankStart + text.length());
        recordYank(buffer, lastYankStart, lastYankStart + text.length());
        setClipboardString(entry);
        host.refreshPasteState();
        buffer.requestLspPasteImports(lastYankStart, lastYankStart + text.length()); // as a yank's (twelfth AL4)
        host.setStatus(tr("status.yankPop", killRing.yankIndex() + 1, killRing.size()));
        area.requestFocus();
    }

    /**
     * Palette-only {@code edit.yankFromRing}: pick any past kill from the ring instead of stepping back
     * through it with {@code M-y}.
     */
    void showKillRingPicker() {
        if (!activeEditable()) {
            return;
        }
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null) {
            return;
        }
        if (killRing.isEmpty()) {
            host.setStatus(tr("status.yankPop.ringEmpty"));
            return;
        }
        CodeArea area = buffer.getFocusedArea();
        QuickOpen<String> picker = new QuickOpen<>(
                tr("dialog.killRing.title"),
                tr("dialog.killRing.prompt"),
                killRing::entries,
                EditingCoordinator::killRingLabel,
                entry -> tr("dialog.killRing.detail", entry.length()),
                entry -> {
                    var sel = area.getSelection();
                    int start = sel.getStart();
                    area.replaceText(start, sel.getEnd(), entry);
                    area.moveTo(start + entry.length());
                    recordYank(buffer, start, start + entry.length());
                    resetKillAccumulation();
                    area.requestFocus();
                });
        picker.setOverlayHost(host.overlayHost());
        picker.show(host.stage());
    }

    /** One-line preview of a ring entry for the picker: whitespace flattened, elided when long. */
    static String killRingLabel(String entry) {
        String flat = entry.replace('\n', '⏎').replace('\t', ' ').strip();
        return flat.length() <= KILL_RING_LABEL_MAX ? flat : flat.substring(0, KILL_RING_LABEL_MAX) + "…";
    }

    static final int KILL_RING_LABEL_MAX = 80;

    /** The interactive query-replace in progress, or null. At most one runs at a time per window. */
    @Nullable
    QueryReplaceSession queryReplaceSession;

    /** Emacs {@code query-replace} (`M-%`): prompt for search + replacement, then confirm each match. */
    void queryReplace() {
        startQueryReplace(false);
    }

    /** Emacs {@code query-replace-regexp} (`C-M-%`): as above, the search string is a regular expression. */
    void queryReplaceRegexp() {
        startQueryReplace(true);
    }

    void startQueryReplace(boolean regex) {
        if (!activeEditable()) {
            return;
        }
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null) {
            return;
        }
        if (queryReplaceSession != null) {
            queryReplaceSession.finish(); // a fresh invocation supersedes a dangling one
        }
        String seed = singleLineSelection(buffer.getFocusedArea());
        String title = tr(regex ? "dialog.queryReplaceRegexp.title" : "dialog.queryReplace.title");
        host.promptText(title, tr("dialog.queryReplace.searchLabel"), seed, query -> {
            if (query.isEmpty()) {
                return;
            }
            if (regex) {
                String err = SearchMatcher.regexError(query);
                if (err != null) {
                    host.setStatus(tr("find.badRegex", err));
                    return;
                }
            }
            host.promptText(title, tr("dialog.queryReplace.replaceLabel", query), "", replacement -> {
                var spec = new QueryReplace.Spec(query, replacement, false, regex, false, false);
                beginQueryReplace(buffer, spec);
            });
        });
    }

    /** Starts an interactive query-replace over {@code buffer} with a resolved spec (past the prompts). */
    void beginQueryReplace(EditorBuffer buffer, QueryReplace.Spec spec) {
        if (queryReplaceSession != null) {
            queryReplaceSession.finish();
        }
        new QueryReplaceSession(buffer, spec).start();
    }

    /** The buffer's selection when it lies on a single line (a sensible search seed), else empty. */
    String singleLineSelection(CodeArea area) {
        var sel = area.getSelection();
        if (sel.getLength() == 0) {
            return "";
        }
        String text = area.getSelectedText();
        return text.indexOf('\n') < 0 ? text : "";
    }

    /** {@link com.editora.perf.BlockingSites} name of Query Replace's search and its {@code !} plan, off FX. */
    static final String QUERY_REPLACE_SITE = "EditingCoordinator.queryReplace";

    /** Query Replace's {@code !}: the span from the first remaining match to the last and what it becomes. */
    private record RestPlan(int start, int end, String text, int count) {}

    private final class QueryReplaceSession {
        private final EditorBuffer buffer;
        private final CodeArea area;
        private final Node keyHost;
        private final QueryReplace.Spec spec;
        private final EventHandler<KeyEvent> pressed = this::onPressed;
        private final EventHandler<KeyEvent> typed = this::onTyped;
        private final ChangeListener<Boolean> focusLost = (obs, was, isFocused) -> {
            if (!isFocused) {
                finish();
            }
        };
        private int from;
        private QueryReplace.@Nullable Match current;
        private int replaced;
        private boolean active;

        QueryReplaceSession(EditorBuffer buffer, QueryReplace.Spec spec) {
            this.buffer = buffer;
            this.area = buffer.getFocusedArea();
            this.keyHost = keyHost(area);
            this.spec = spec;
            this.from = area.getCaretPosition();
        }

        /**
         * Takes the keys and looks for the first match. The search runs off the FX thread (PERF-01, Pauta 6.2.0):
         * while it is out the session owns the keys and ignores its commands, so nothing acts on a match not yet
         * found; Escape, Enter and {@code q} still end it.
         */
        void start() {
            active = true;
            queryReplaceSession = this;
            area.getProperties().put("editora.ownsKeys", Boolean.TRUE);
            keyHost.addEventFilter(KeyEvent.KEY_PRESSED, pressed);
            keyHost.addEventFilter(KeyEvent.KEY_TYPED, typed);
            area.focusedProperty().addListener(focusLost);
            showNext(true);
        }

        /** A search is out: the session's commands wait for it. */
        private boolean searching;

        /** What a search of a piece of the document found: a match, none, or that it read past the piece. */
        private record Found(java.util.@Nullable Optional<QueryReplace.Match> match) {}

        /**
         * Finds the next match from {@link #from}, then highlights it and prompts — or, when none remain, ends the
         * session ({@code first}: saying there was none at all). Only a piece of the document from the offset is
         * copied on the FX thread and searched off it (PERF-01, PERF-08, Pauta 6.2.0), a piece twice as long each
         * time the search reads past it; a match found in text that changed meanwhile is looked for again.
         */
        private void showNext(boolean first) {
            showNext(first, QueryReplace.FIRST_PIECE);
        }

        private void showNext(boolean first, int size) {
            int at = from;
            var piece = QueryReplace.piece(QueryReplace.Source.of(area::getLength, area::getText), at, size);
            long version = buffer.docVersion();
            searching = true;
            OffFx.then(
                    QUERY_REPLACE_SITE,
                    () -> {
                        try {
                            return new Found(QueryReplace.nextIn(piece, at, spec));
                        } catch (QueryReplace.NeedMore more) {
                            return new Found(null);
                        }
                    },
                    answer -> {
                        searching = false;
                        if (!active) {
                            return;
                        }
                        if (!answer.ok()) { // a $n the pattern has no group for
                            finish();
                            host.setStatus(tr("find.badReplacement", answer.why()));
                            return;
                        }
                        if (buffer.docVersion() != version) {
                            showNext(first); // changed under the search (a reload): look again
                            return;
                        }
                        Found found = answer.value();
                        var m = found == null ? null : found.match();
                        if (found != null && m == null) {
                            showNext(first, size * 2); // the answer lies past the piece
                            return;
                        }
                        if (m == null || m.isEmpty()) {
                            current = null;
                            finish();
                            if (first) {
                                host.setStatus(tr("status.queryReplace.none"));
                            }
                            return;
                        }
                        current = m.get();
                        buffer.setSearchMatches(SearchMatches.of(current.start(), current.end()), 0);
                        area.moveTo(current.start());
                        area.requestFollowCaret();
                        host.setStatus(tr("status.queryReplace.prompt", replaced));
                    });
        }

        /** Applies the current match's replacement and moves the search anchor past it. */
        private void replaceCurrentOnly() {
            var match = current; // set while the session is active, the only time keys reach here
            if (match == null) {
                return;
            }
            area.replaceText(match.start(), match.end(), match.replacement());
            replaced++;
            from = QueryReplace.afterReplace(match);
        }

        private void replaceCurrentAndAdvance() {
            replaceCurrentOnly();
            showNext(false);
        }

        private void skip() {
            var match = current;
            if (match == null) {
                return;
            }
            from = QueryReplace.afterSkip(match);
            showNext(false);
        }

        /** {@code !}: replace this and every remaining match in one edit, then stop. Planned off the FX thread. */
        private void replaceRest() {
            String text = area.getText();
            long version = buffer.docVersion();
            int at = from;
            searching = true;
            OffFx.then(
                    QUERY_REPLACE_SITE,
                    () -> {
                        var plan = QueryReplace.planRemaining(text, at, spec);
                        if (plan.isEmpty()) {
                            return null;
                        }
                        int start = plan.get(0).start();
                        StringBuilder sb = new StringBuilder();
                        int i = start;
                        for (var m : plan) {
                            sb.append(text, i, m.start()).append(m.replacement());
                            i = m.end();
                        }
                        return new RestPlan(start, plan.get(plan.size() - 1).end(), sb.toString(), plan.size());
                    },
                    answer -> {
                        searching = false;
                        if (!active) {
                            return;
                        }
                        if (answer.ok() && buffer.docVersion() != version) {
                            replaceRest(); // changed under the plan (a reload): plan again
                            return;
                        }
                        RestPlan rest = answer.value();
                        if (rest != null) {
                            area.replaceText(rest.start(), rest.end(), rest.text());
                            replaced += rest.count();
                        }
                        finish();
                    });
        }

        private void onPressed(KeyEvent e) {
            if (!active) {
                return;
            }
            e.consume();
            KeyCode c = e.getCode();
            if (c == KeyCode.BACK_SPACE || c == KeyCode.DELETE) {
                if (!searching) {
                    skip();
                }
            } else if (c == KeyCode.ENTER || c == KeyCode.ESCAPE || (c == KeyCode.G && e.isControlDown())) {
                finish();
            }
            // Every other pressed key is swallowed; the character commands — q included, whose KEY_TYPED
            // would otherwise arrive after the session had gone and be typed into the document — arrive
            // as KEY_TYPED.
        }

        private void onTyped(KeyEvent e) {
            if (!active) {
                return;
            }
            e.consume();
            String ch = e.getCharacter();
            if (ch == null || ch.isEmpty()) {
                return;
            }
            if (searching && ch.charAt(0) != 'q' && ch.charAt(0) != 'Q') {
                return; // the next match is still being looked for: nothing to act on yet
            }
            switch (ch.charAt(0)) {
                case ' ', 'y', 'Y' -> replaceCurrentAndAdvance();
                case 'n', 'N' -> skip();
                case '!' -> replaceRest();
                case '.' -> { // replace this match and stop, leaving the caret on the replacement
                    replaceCurrentOnly();
                    finish();
                }
                case 'q', 'Q' -> finish();
                default -> {
                    /* unknown key: wait, like Emacs */
                }
            }
        }

        /** Ends the session (idempotent): removes the highlight, the key filters and the key ownership. */
        private void finish() {
            if (!active) {
                return;
            }
            active = false;
            keyHost.removeEventFilter(KeyEvent.KEY_PRESSED, pressed);
            keyHost.removeEventFilter(KeyEvent.KEY_TYPED, typed);
            area.focusedProperty().removeListener(focusLost);
            area.getProperties().remove("editora.ownsKeys");
            buffer.clearSearchMatches();
            if (queryReplaceSession == this) {
                queryReplaceSession = null;
            }
            host.setStatus(tr("status.queryReplace.done", replaced));
        }
    }

    /** Emacs {@code narrow-to-region} (`C-x n n`): restrict the buffer to the selection. */
    void narrowToRegion() {
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null) {
            return;
        }
        var sel = buffer.getFocusedArea().getSelection();
        if (sel.getLength() == 0) {
            host.setStatus(tr("status.narrow.noRegion"));
            return;
        }
        applyNarrow(buffer, sel.getStart(), sel.getEnd());
    }

    /** Emacs {@code narrow-to-defun} (`C-x n d`): restrict the buffer to the enclosing function. */
    void narrowToDefun() {
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null) {
            return;
        }
        narrowToDefunAt(buffer, buffer.getFocusedArea().getCaretPosition() + buffer.narrowStart());
    }

    /**
     * Narrows {@code buffer} to the top-level definition around document offset {@code pos}; false when there is
     * none. Looked for in the whole document, as Emacs does ({@code narrow-to-defun} widens before it looks): a
     * narrowed buffer's own text hides the definition enclosing the region, so Defun could only ever shrink it.
     */
    void narrowToDefunAt(EditorBuffer buffer, int pos) {
        narrowToDefunAt(buffer, pos, 3);
    }

    private void narrowToDefunAt(EditorBuffer buffer, int pos, int tries) {
        String text = buffer.getContent();
        long version = buffer.docVersion();
        boolean python = buffer.isPython();
        // Its bounds are looked for off the FX thread, and narrowed to when they land if the text is unchanged
        // (PERF-01, Pauta 6.2.0); text typed meanwhile has them looked for again.
        OffFx.then(DEFUN_SITE, () -> defunBounds(text, pos, python), answer -> {
            if (buffer.isDisposed()) {
                return;
            }
            if (buffer.docVersion() != version) {
                if (tries > 1) {
                    narrowToDefunAt(buffer, pos, tries - 1);
                }
                return;
            }
            int[] defun = answer.value();
            if (defun == null || defun.length == 0) {
                host.setStatus(tr("status.narrow.noDefun"));
                return;
            }
            applyNarrowDocument(buffer, defun[0], defun[1]);
        });
    }

    /** {@link com.editora.perf.BlockingSites} name of Narrow to Defun's bounds, looked for off the FX thread. */
    static final String DEFUN_SITE = "EditingCoordinator.defunBounds";

    /** Off the FX thread: the definition around {@code pos} in the whole text, or an empty array when there is none. */
    static int[] defunBounds(String text, int pos, boolean python) {
        int at = Math.max(0, Math.min(pos, text.length()));
        if (python) { // the innermost def/class with its decorators, not a column-0 line
            int[] defun = PythonDefun.bounds(text, at);
            return defun == null ? new int[0] : defun;
        }
        int start = SexpNav.beginningOfDefun(text, at);
        int end = SexpNav.endOfDefun(text, at);
        return start >= end || !SexpNav.isDefunStart(text, start) ? new int[0] : new int[] {start, end};
    }

    /** Narrow to the innermost foldable region around the caret — the fold machinery already knows it. */
    void narrowToFoldRegion() {
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null) {
            return;
        }
        CodeArea area = buffer.getFocusedArea();
        narrowToFoldRegionAt(buffer, area.getCurrentParagraph() + buffer.narrowFirstLine(), null);
    }

    /**
     * Narrows {@code buffer} to {@code block} when it holds document line {@code line} (a Structure row's own
     * block), else to the innermost foldable region of the whole document holding the line; false when there is
     * none. The whole document's regions: while narrowed the fold manager only knows the region's own.
     */
    boolean narrowToFoldRegionAt(EditorBuffer buffer, int line, FoldRegions.@Nullable Region block) {
        FoldRegions.Region best = block != null && block.startLine() <= line && line <= block.endLine() ? block : null;
        if (best == null) {
            for (var r : documentFoldRegions(buffer)) {
                if (r.startLine() <= line
                        && line <= r.endLine()
                        && (best == null || r.startLine() > best.startLine())) {
                    best = r;
                }
            }
        }
        if (best == null) {
            host.setStatus(tr("status.narrow.noFoldRegion"));
            return false;
        }
        String text = buffer.getContent();
        int start = NarrowLines.offsetOfLine(text, best.startLine());
        int lastLineStart = NarrowLines.offsetOfLine(text, best.endLine());
        int lineEnd = text.indexOf('\n', lastLineStart);
        return applyNarrowDocument(buffer, start, lineEnd < 0 ? text.length() : lineEnd);
    }

    /** The whole document's fold regions: the manager's while the buffer is whole, detected afresh while narrowed. */
    static List<FoldRegions.Region> documentFoldRegions(EditorBuffer buffer) {
        if (!buffer.isNarrowed()) {
            return buffer.getFoldManager().regions();
        }
        return FoldManager.detectRegions(buffer.getContent(), buffer.getLanguage(), null, List.of(), true);
    }

    /**
     * The Structure panel's narrow-to-fold-region toggle. A row names a document line, and the row's own block is
     * taken when the outline knows it. Widening a buffer that is not narrowed is silent: the panel's toggle is a
     * state, not a command that can be wrong.
     */
    StructurePanel.NarrowActions structureNarrowActions() {
        return new StructurePanel.NarrowActions() {
            @Override
            public boolean narrowToFoldRegion(EditorBuffer buffer, int line, FoldRegions.@Nullable Region block) {
                return narrowToFoldRegionAt(buffer, line, block);
            }

            @Override
            public void widen(EditorBuffer buffer) {
                if (buffer.isNarrowed()) {
                    buffer.widen(); // the narrow-changed hook reconciles the UI
                    host.setStatus(tr("status.narrow.widened"));
                }
            }
        };
    }

    /** Emacs {@code widen} (`C-x n w`): restore access to the whole document. */
    void widenBuffer() {
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null) {
            return;
        }
        if (!buffer.isNarrowed()) {
            host.setStatus(tr("status.narrow.notNarrowed"));
            return;
        }
        buffer.widen(); // the narrow-changed hook reconciles the UI
        host.setStatus(tr("status.narrow.widened"));
    }

    /** {@link #applyNarrow} for document offsets: the buffer takes area offsets, which differ while narrowed. */
    boolean applyNarrowDocument(EditorBuffer buffer, int start, int end) {
        int base = buffer.narrowStart();
        return applyNarrow(buffer, start - base, end - base);
    }

    boolean applyNarrow(EditorBuffer buffer, int start, int end) {
        if (!activeEditable() && !buffer.isViewMode()) {
            return false; // a huge read-only buffer cannot be narrowed (the text swap is the mechanism)
        }
        if (!buffer.narrowTo(start, end)) {
            host.setStatus(tr("status.narrow.cannot"));
            return false;
        }
        host.setStatus(tr("status.narrow.narrowed"));
        return true;
    }

    /**
     * Re-derives everything whose coordinates are document-relative after the accessible region changed.
     * The LSP document is suspended/resumed by {@code syncBuffer} (which now refuses a narrowed buffer),
     * and the git change bars are cleared because their line numbers refer to the whole file.
     */
    void afterNarrowChanged(EditorBuffer buffer) {
        buffer.setChangeBars(null, null);
        host.lspCoordinator().syncBuffer(buffer);
        host.statusBar().setNarrowed(buffer.isNarrowed());
        host.updateWindowTitle();
        host.git().refresh();
        // Narrowing and widening start a new undo history (see EditorBuffer.narrowTo). Say so when there was
        // one to lose — deferred, so it is not overwritten by the status of the narrowing command or of the
        // programmatic writer (Replace in Files, a lint fix, an agent edit) that had to widen the buffer first.
        boolean narrowed = buffer.isNarrowed();
        Platform.runLater(() -> {
            if (buffer.takeHistoryDropped()) {
                host.setStatus(
                        tr(narrowed ? "status.narrow.narrowedHistoryCleared" : "status.narrow.widenedHistoryCleared"));
            }
        });
    }

    /**
     * Emacs' {@code killed-rectangle}: the last killed/copied rectangle, one string per line. Deliberately
     * separate from the kill ring — in Emacs {@code C-x r y} yanks this and {@code C-y} the ring, and
     * mixing them would make each corrupt the other's shape.
     */
    List<String> killedRectangle = List.of();

    /**
     * Resolves the current selection to a rectangle and hands it to {@code op}, applying the resulting
     * block replacement as one undoable edit. Rectangle commands read the ordinary mark-based selection;
     * the multi-caret box selection is a different mechanism whose carets we cannot enumerate, so rather
     * than silently acting on the primary caret's line alone we say so.
     */
    void rectangleEdit(BiFunction<String, Rectangle.Bounds, Rectangle.Edit> op) {
        withRectangle((buffer, area, bounds) -> {
            Rectangle.Edit edit = op.apply(area.getText(), bounds);
            if (edit == null) {
                host.setStatus(tr("status.rectangle.noChange"));
                return;
            }
            applyRectangleEdit(area, edit);
        });
    }

    /** Shared preamble for every rectangle command that needs a region: guards, then resolves bounds. */
    void withRectangle(TriConsumer<EditorBuffer, CodeArea, Rectangle.Bounds> body) {
        if (!activeEditable()) {
            return;
        }
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null) {
            return;
        }
        if (buffer.hasMultipleCarets()) {
            host.setStatus(tr("status.rectangle.multiCaret"));
            return;
        }
        CodeArea area = buffer.getFocusedArea();
        var sel = area.getSelection();
        if (sel.getLength() == 0) {
            host.setStatus(tr("status.rectangle.noRegion"));
            return;
        }
        body.accept(buffer, area, Rectangle.bounds(area.getText(), sel.getStart(), sel.getEnd()));
    }

    void applyRectangleEdit(CodeArea area, Rectangle.Edit edit) {
        area.replaceText(edit.from(), edit.to(), edit.replacement());
        area.moveTo(Math.min(edit.caret(), area.getLength()));
        deactivateMark();
        area.requestFocus();
    }

    /** Emacs {@code kill-rectangle} (`C-x r k`): remove the rectangle and remember it for a later yank. */
    void killRectangle() {
        withRectangle((buffer, area, bounds) -> {
            killedRectangle = Rectangle.extract(area.getText(), bounds);
            Rectangle.Edit edit = Rectangle.delete(area.getText(), bounds);
            if (edit != null) {
                applyRectangleEdit(area, edit);
            }
            host.setStatus(tr("status.rectangle.killed", killedRectangle.size()));
        });
    }

    /** Emacs {@code copy-rectangle-as-kill} (`C-x r M-w`): remember the rectangle without removing it. */
    void copyRectangle() {
        withRectangle((buffer, area, bounds) -> {
            killedRectangle = Rectangle.extract(area.getText(), bounds);
            deactivateMark();
            host.setStatus(tr("status.rectangle.copied", killedRectangle.size()));
        });
    }

    /** Emacs {@code yank-rectangle} (`C-x r y`): insert the last killed rectangle at the caret. */
    void yankRectangle() {
        if (!activeEditable()) {
            return;
        }
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null) {
            return;
        }
        if (killedRectangle.isEmpty()) {
            host.setStatus(tr("status.rectangle.empty"));
            return;
        }
        CodeArea area = buffer.getFocusedArea();
        Rectangle.Edit edit = Rectangle.yank(area.getText(), area.getCaretPosition(), killedRectangle);
        if (edit != null) {
            applyRectangleEdit(area, edit);
        }
    }

    /** Emacs {@code string-rectangle} (`C-x r t`): replace each line's segment with a typed string. */
    void stringRectangle() {
        withRectangle((buffer, area, bounds) ->
                host.promptText(tr("dialog.stringRectangle.title"), tr("dialog.stringRectangle.label"), "", value -> {
                    if (value == null) {
                        return;
                    }
                    // The prompt is an overlay, so re-resolve the text; the document cannot have moved
                    // (the overlay owns the keys) but the area reference must be read fresh either way.
                    Rectangle.Edit edit = Rectangle.replace(area.getText(), bounds, value);
                    if (edit == null) {
                        host.setStatus(tr("status.rectangle.noChange"));
                        return;
                    }
                    applyRectangleEdit(area, edit);
                }));
    }

    /** Emacs {@code rectangle-number-lines} (`C-x r N`): number the lines down the rectangle's left edge. */
    void numberRectangle() {
        withRectangle((buffer, area, bounds) ->
                host.promptText(tr("dialog.numberRectangle.title"), tr("dialog.numberRectangle.label"), "1", value -> {
                    int first;
                    try {
                        first = Integer.parseInt(value == null ? "1" : value.trim());
                    } catch (NumberFormatException e) {
                        host.setStatus(tr("status.rectangle.badNumber"));
                        return;
                    }
                    Rectangle.Edit edit = Rectangle.numberLines(area.getText(), bounds, first);
                    if (edit == null) {
                        host.setStatus(tr("status.rectangle.noChange"));
                        return;
                    }
                    applyRectangleEdit(area, edit);
                }));
    }

    private interface TriConsumer<A, B, C> {
        void accept(A a, B b, C c);
    }

    /** Emacs {@code upcase-region} (`C-x C-u`) / {@code downcase-region} (`C-x C-l`): case the selection. */
    void emacsCaseRegion(boolean upper) {
        if (!activeEditable()) {
            return;
        }
        CodeArea area = host.activeArea();
        if (area == null) {
            return;
        }
        EditorBuffer buffer = host.activeBuffer();
        if (buffer != null && buffer.severalCarets()) {
            EachCaret.edit(buffer, (text, anchor, caret) -> {
                int start = Math.min(anchor, caret);
                int end = Math.max(anchor, caret);
                EmacsEdits.Edit e =
                        upper ? EmacsEdits.upcaseRegion(text, start, end) : EmacsEdits.downcaseRegion(text, start, end);
                return e == null ? null : bare(e.from(), e.to(), e.replacement(), e.caret());
            });
            deactivateMark();
            area.requestFocus();
            return;
        }
        var sel = area.getSelection();
        EmacsEdits.Edit edit = upper
                ? EmacsEdits.upcaseRegion(area.getText(), sel.getStart(), sel.getEnd())
                : EmacsEdits.downcaseRegion(area.getText(), sel.getStart(), sel.getEnd());
        if (edit == null) {
            return; // no selection / already the target case
        }
        replaceAndPlace(area, edit.from(), edit.to(), edit.replacement(), edit.caret());
        deactivateMark();
        area.requestFocus();
    }

    /** {@code nav.beginningOfDefun} / {@code nav.endOfDefun}: Python's def/class, else the column-0 rule. */
    void defunMove(boolean end) {
        EditorBuffer b = host.activeBuffer();
        if (b != null && b.isPython()) {
            sexpMove(end ? PythonDefun::end : PythonDefun::beginning);
        } else {
            sexpMove(end ? SexpNav::endOfDefun : SexpNav::beginningOfDefun);
        }
    }

    void sexpMove(BiFunction<String, Integer, Integer> nav) {
        CodeArea area = host.activeArea();
        if (area == null) {
            return;
        }
        if (placeEachCaretLater(motion(nav::apply, markActive()), false)) {
            return;
        }
        // Searched off the FX thread, the caret moved when it lands if nothing moved meanwhile (PERF-01, Pauta 6.2.0).
        CaretLook.then(MOTION_SITE, area, at -> nav.apply(at.text(), at.caret()), target -> {
            area.moveTo(target, host.selPolicy());
            area.requestFollowCaret();
        });
    }

    /** {@link com.editora.perf.BlockingSites} name of the motions that search from the caret, made off FX. */
    static final String MOTION_SITE = "EditingCoordinator.motion";

    /**
     * Go to the bracket matching the one adjacent to the caret (VS Code {@code jumpToBracket},
     * {@code Ctrl+Shift+\}). Repeated presses toggle between the pair; a no-op when no bracket is adjacent.
     * Uses {@code BraceMatcher}, so — like the match highlight — it doesn't exclude a bracket inside a
     * string or comment (that needs the grammar).
     */
    void jumpToMatchingBracket() {
        CodeArea area = host.activeArea();
        if (area == null) {
            return;
        }
        boolean extend = markActive();
        if (placeEachCaretLater(
                (text, anchor, caret) -> {
                    int to = BraceMatcher.jumpTarget(text, caret, BraceMatcher.DEFAULT_MAX_SCAN);
                    return to < 0 ? null : new int[] {extend ? anchor : to, to};
                },
                false)) {
            return;
        }
        CaretLook.then(
                MOTION_SITE,
                area,
                at -> {
                    int target = BraceMatcher.jumpTarget(at.text(), at.caret(), BraceMatcher.DEFAULT_MAX_SCAN);
                    return target < 0 ? null : target;
                },
                target -> {
                    area.moveTo(target, host.selPolicy());
                    area.requestFollowCaret();
                });
    }

    /** Select from the caret's adjacent bracket to its mate, both brackets included (VS Code
     *  {@code selectToBracket}); a no-op when no bracket is adjacent. */
    void selectToBracket() {
        CodeArea area = host.activeArea();
        if (area == null) {
            return;
        }
        if (placeEachCaretLater(
                (text, anchor, caret) -> BraceMatcher.selectSpan(text, caret, BraceMatcher.DEFAULT_MAX_SCAN), true)) {
            return;
        }
        CaretLook.then(
                MOTION_SITE,
                area,
                at -> BraceMatcher.selectSpan(at.text(), at.caret(), BraceMatcher.DEFAULT_MAX_SCAN),
                span -> {
                    area.selectRange(span[0], span[1]);
                    activateMark();
                    area.requestFollowCaret();
                });
    }

    /** Emacs {@code mark-sexp} (`C-M-SPC`): select the balanced expression after the caret. */
    void markSexp() {
        CodeArea area = host.activeArea();
        if (area == null) {
            return;
        }
        if (placeEachCaretLater(
                (text, anchor, caret) -> {
                    int end = SexpNav.forwardBalanced(text, caret);
                    return end <= caret ? null : new int[] {caret, end};
                },
                true)) {
            return;
        }
        CaretLook.then(
                MOTION_SITE,
                area,
                at -> {
                    int end = SexpNav.forwardBalanced(at.text(), at.caret());
                    return end <= at.caret() ? null : new int[] {at.caret(), end};
                },
                span -> {
                    area.selectRange(span[0], span[1]);
                    activateMark();
                    area.requestFollowCaret();
                });
    }

    /** Emacs {@code mark-paragraph} (`M-h`): select the paragraph (blank-line delimited) around the caret. */
    void markParagraph() {
        CodeArea area = host.activeArea();
        if (area == null) {
            return;
        }
        if (placeEachCaretLater(
                (text, anchor, caret) -> {
                    int[] bounds = SexpNav.paragraphBounds(text, caret);
                    return bounds[0] >= bounds[1] ? null : bounds;
                },
                true)) {
            return;
        }
        CaretLook.then(
                MOTION_SITE,
                area,
                at -> {
                    int[] bounds = SexpNav.paragraphBounds(at.text(), at.caret());
                    return bounds[0] >= bounds[1] ? null : bounds;
                },
                bounds -> {
                    area.selectRange(bounds[0], bounds[1]);
                    activateMark();
                    area.requestFollowCaret();
                });
    }

    /**
     * Semantic expand-selection (VS Code {@code Shift+Alt+Right}, IntelliJ {@code Ctrl+W}): grow the
     * selection to the next larger syntactic range — word → bracket/quote → line → defun → paragraph →
     * document — pushing each onto {@link #smartSelectStack} so {@link #shrinkSelection} can retrace it.
     */
    void expandSelection() {
        CodeArea area = host.activeArea();
        if (area == null) {
            return;
        }
        EditorBuffer several = host.activeBuffer();
        if (several != null && several.severalCarets()) {
            List<int[]> from = several.caretSelections();
            EachCaret.look(MOTION_SITE, several, EachCaret.Ladder::wider, wider -> {
                EachCaret.put(several, wider);
                caretLadder.record(several, from);
                activateMark();
            });
            return;
        }
        int start = area.getSelection().getStart();
        int end = area.getSelection().getEnd();
        // Starting a new ladder: re-anchor the server's selection-range chain at this caret (#739). The
        // request is asynchronous by design — this press uses the local ladder, and every press after it
        // uses the grammar-accurate chain, so expand never waits on a round-trip.
        EditorBuffer buffer = host.activeBuffer();
        boolean newLadder = !smartSelect.continues(start, end);
        if (buffer != null && newLadder) {
            host.lspCoordinator().requestSelectionChain(buffer, area.getCurrentParagraph(), area.getCaretColumn());
        }
        // The cached chain still belongs to the previous ladder's origin until that request answers (same
        // buffer, no edit since, so it looks valid): using it on this press selected the smallest old range
        // that happened to contain the new caret — typically the whole class body.
        List<int[]> chain =
                buffer == null || newLadder ? null : host.lspCoordinator().selectionChain(buffer);
        // The next range is looked for off the FX thread, and applied when it lands if the text and the selection
        // are unchanged (PERF-01, Pauta 6.2.0); null: already the whole document.
        CaretLook.then(MOTION_SITE, area, at -> SmartSelectStack.next(at.text(), start, end, chain), next -> {
            smartSelect.record(start, end, next);
            area.selectRange(next[0], next[1]);
            area.requestFollowCaret();
            activateMark();
        });
    }

    /** Semantic shrink-selection (VS Code {@code Shift+Alt+Left}): pop back to the previous expand range. */
    void shrinkSelection() {
        CodeArea area = host.activeArea();
        if (area == null) {
            return;
        }
        EditorBuffer buffer = host.activeBuffer();
        List<int[]> narrower = buffer == null ? null : caretLadder.narrower(buffer);
        if (buffer != null && narrower != null) {
            buffer.placeOccurrenceCarets(narrower, narrower.get(0)[0]);
            if (narrower.stream().anyMatch(c -> c[0] != c[1])) {
                activateMark();
            } else {
                deactivateMark();
            }
            return;
        }
        int[] prev = smartSelect.shrink(
                area.getSelection().getStart(), area.getSelection().getEnd());
        if (prev == null) {
            return; // nothing to shrink back to
        }
        area.selectRange(prev[0], prev[1]);
        area.requestFollowCaret();
        if (prev[0] != prev[1]) {
            activateMark();
        } else {
            deactivateMark();
        }
    }

    /** Emacs {@code kill-sexp} (`C-M-k`): delete the balanced expression after the caret. */
    void killSexp() {
        if (!activeEditable()) {
            return;
        }
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null) {
            return;
        }
        CodeArea area = buffer.getFocusedArea();
        // The end of the expression is looked for off the FX thread (PERF-01, Pauta 6.2.0); the kill happens when it
        // lands, if nothing moved. Folds keep every offset, so the plain text gives the span the folded one would.
        killLater(
                buffer,
                area,
                (text, caret) -> {
                    int end = SexpNav.forwardBalanced(text, caret);
                    return end > caret ? new EmacsEdits.Edit(caret, end, "", caret) : null;
                },
                () -> {});
    }

    /**
     * A forward kill whose span is searched for off the FX thread through {@link com.editora.editor.CaretLook}, then
     * applied as {@link #emacsKill} applies it; {@code none} runs when there is nothing to kill. A pending tag join is
     * settled first, and the span looked for again on the text it leaves.
     */
    private void killLater(
            EditorBuffer buffer,
            CodeArea area,
            BiFunction<String, Integer, EmacsEdits.@Nullable Edit> search,
            Runnable none) {
        // A press while one look is out for this area does nothing (CaretLook refuses it).
        if (buffer.severalCarets()) {
            PendingTagJoin.settle(area);
            EachCaret.look(
                    MOTION_SITE,
                    buffer,
                    (text, carets) -> {
                        MultiTab.Plan plan = EachCaret.plan(text, carets, killEdit(search));
                        return plan == null ? NO_PLAN : plan;
                    },
                    plan -> {
                        if (plan == NO_PLAN) {
                            none.run();
                        } else {
                            buffer.getFoldManager().linesAsUnits(""); // nothing masked in this plan to restore
                            killAtEachCaret(buffer, area, plan, KillRing.Direction.FORWARD);
                        }
                    });
            return;
        }
        CaretLook.then(
                MOTION_SITE,
                area,
                at -> {
                    EmacsEdits.Edit edit = search.apply(at.text(), at.caret());
                    return edit == null ? NO_EDIT : edit;
                },
                edit -> {
                    if (edit == NO_EDIT) {
                        none.run();
                        return;
                    }
                    if (PendingTagJoin.settle(area)) {
                        killLater(buffer, area, search, none); // the join changed the text: look again
                        return;
                    }
                    boolean merge = continuesPreviousKill(buffer, area.getCaretPosition()); // decide before the edit
                    String killed = area.getText(edit.from(), edit.to());
                    replaceAndPlace(area, edit.from(), edit.to(), edit.replacement(), edit.caret());
                    pushKill(buffer, area, killed, KillRing.Direction.FORWARD, merge);
                    deactivateMark();
                    area.requestFocus();
                });
    }

    /** {@link #killLater}'s "nothing to kill" answer (CaretLook drops a null one). */
    private static final EmacsEdits.Edit NO_EDIT = new EmacsEdits.Edit(0, 0, "", 0);

    private static final MultiTab.Plan NO_PLAN = new MultiTab.Plan(List.of(), List.of());

    /**
     * Emacs {@code zap-to-char} (`M-z`): read one more character, then delete from the caret up to and
     * including its next occurrence. The character is captured via a one-shot {@code KEY_TYPED} filter
     * on the focused area (interactive, like AceJump — the span computation is the pure, tested
     * {@link com.editora.editops.EmacsEdits#zapToChar}).
     */
    void zapToChar() {
        if (!activeEditable()) {
            return;
        }
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null) {
            return;
        }
        CodeArea area = buffer.getFocusedArea();
        host.setStatus(tr("status.zapToChar"));
        ReadCharSession.read(area, () -> host.setStatus(""), c -> zapTo(buffer, area, c));
    }

    /** The node a modal key session (query-replace, zap-to-char) listens on; see {@link ReadCharSession}. */
    private static Node keyHost(CodeArea area) {
        return ReadCharSession.keyHost(area);
    }

    /** The second half of {@code zap-to-char}: kill up to and including the next {@code ch}. */
    private void zapTo(EditorBuffer buffer, CodeArea area, char ch) {
        // The character is looked for off the FX thread (PERF-01, Pauta 6.2.0); the kill happens when it lands.
        killLater(
                buffer,
                area,
                (text, caret) -> EmacsEdits.zapToChar(text, caret, ch),
                () -> host.setStatus(tr("status.zapNotFound", String.valueOf(ch))));
    }

    /**
     * Emacs {@code move-to-window-line-top-bottom} (`M-r`): cycle the caret through the center, top,
     * and bottom visible lines of the editor window on successive presses.
     */
    void moveToWindowLine() {
        CodeArea a = host.activeArea();
        if (a == null) {
            return;
        }
        try {
            int first = a.firstVisibleParToAllParIndex();
            int last = a.lastVisibleParToAllParIndex();
            windowLineCycle = (windowLineCycle + 1) % 3;
            int target = switch (windowLineCycle) {
                case 0 -> (first + last) / 2; // center
                case 1 -> first; // top
                default -> last; // bottom
            };
            a.moveTo(a.getAbsolutePosition(target, 0), host.selPolicy());
            a.requestFollowCaret();
        } catch (RuntimeException ignored) {
            // Viewport not laid out yet — nothing to move to.
        }
    }

    /** Emacs {@code fill-paragraph} (`M-q`): re-wrap the paragraph at the caret to the fill column. */
    void fillParagraph() {
        applyFill((text, b, anchor, caret) -> Filler.fillParagraph(
                text,
                caret,
                fillColumn(),
                lineCommentFor(b),
                Filler.Mode.forLanguage(b.getLanguage()),
                b.getTabSize()));
    }

    /** Emacs {@code fill-region}: re-wrap every paragraph in the selection (caret line if no selection). */
    void fillRegion() {
        applyFill((text, b, anchor, caret) -> Filler.fillRegion(
                text,
                Math.min(anchor, caret),
                Math.max(anchor, caret),
                fillColumn(),
                lineCommentFor(b),
                Filler.Mode.forLanguage(b.getLanguage()),
                b.getTabSize()));
    }

    /**
     * Edit: Reindent Lines: the current line, or every line the selection touches, indented as typing them would
     * have indented them ({@link Reindent}; Vim mode's {@code =}). Not for Python or plain text, whose indentation
     * the lines above cannot tell.
     */
    void reindentLines() {
        if (!activeEditable()) {
            return;
        }
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null) {
            return;
        }
        String language = buffer.getLanguage();
        if (!Reindent.supports(language)) {
            host.setStatus(tr("status.reindentNotAvailable", language == null ? "text" : language));
            return;
        }
        CodeArea a = buffer.getFocusedArea();
        buffer.applyPlan(LineBlocks.rewrite(
                a.getText(), buffer.caretSelections(), (start, end) -> reindentEdit(buffer, a, language, start, end)));
    }

    /** Reindent Lines on the lines of {@code [selStart, selEnd]}: they stay selected, a bare caret goes to the text. */
    private static Indenter.TabEdit reindentEdit(
            EditorBuffer buffer, CodeArea a, String language, int selStart, int selEnd) {
        boolean selected = selEnd > selStart;
        int first = paragraphOf(a, selStart);
        int last = paragraphOf(a, selEnd);
        if (selected && last > first && selEnd == a.getAbsolutePosition(last, 0)) {
            last--; // a selection of whole lines ends at the next line's start: that line is not in it
        }
        int start = a.getAbsolutePosition(first, 0);
        int end = a.getAbsolutePosition(last, a.getParagraphLength(last));
        List<String> lines = new ArrayList<>(last - first + 1);
        for (int l = first; l <= last; l++) {
            lines.add(a.getParagraph(l).getText());
        }
        List<String> after = new ArrayList<>();
        for (int l = last + 1; l < a.getParagraphs().size() && after.size() < 40; l++) {
            after.add(a.getParagraph(l).getText());
        }
        String above = a.getText(Math.max(0, start - 32_000), start);
        String out = Reindent.lines(above, lines, after, language, buffer.indentUnit(), buffer.getTabSize());
        int text = start + out.length() - out.stripLeading().length();
        boolean same = out.equals(a.getText(start, end)); // nothing to change: no undo step
        return new Indenter.TabEdit(
                start,
                same ? start : end,
                same ? "" : out,
                selected ? start : text,
                selected ? start + out.length() : text);
    }

    /** A fill command at one caret. */
    @FunctionalInterface
    interface FillOp {
        Filler.@Nullable Edit apply(String text, EditorBuffer buffer, int anchor, int caret);
    }

    /** Shared applier for the fill commands (guarded by {@link #activeEditable()}). */
    void applyFill(FillOp op) {
        if (!activeEditable()) {
            return;
        }
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null) {
            return;
        }
        CodeArea area = buffer.getFocusedArea();
        if (buffer.severalCarets()) { // two carets in one paragraph fill it once
            EachCaret.edit(buffer, (text, anchor, caret) -> {
                Filler.Edit e = op.apply(text, buffer, anchor, caret);
                return e == null ? null : bare(e.from(), e.to(), e.replacement(), e.caret());
            });
            area.requestFocus();
            return;
        }
        Filler.Edit edit = op.apply(area.getText(), buffer, area.getAnchor(), area.getCaretPosition());
        if (edit == null) {
            return; // nothing to fill / already filled
        }
        replaceAndPlace(area, edit.from(), edit.to(), edit.replacement(), edit.caret());
        area.requestFocus();
    }

    /** The active fill column (Settings), clamped to a sane minimum by {@code Settings.getFillColumn}. */
    int fillColumn() {
        return host.config().getSettings().getFillColumn();
    }

    /** The buffer language's line-comment token (e.g. {@code "//"}), or {@code null} — for the fill prefix. */
    static @Nullable String lineCommentFor(EditorBuffer buffer) {
        String line = Commenter.styleFor(buffer.getLanguage()).line();
        return line == null || line.isBlank() ? null : line;
    }

    /** The string-manipulation command ids, in the order the {@code edit.stringOps} picker lists them. */
    static final List<String> STRING_OP_IDS = List.of(
            "edit.case.cycle",
            "edit.case.camel",
            "edit.case.pascal",
            "edit.case.snake",
            "edit.case.screamingSnake",
            "edit.case.kebab",
            "edit.case.dot",
            "edit.case.swap",
            "edit.sortLinesAsc",
            "edit.sortLinesDesc",
            "edit.sortLinesByLength",
            "edit.reverseLines",
            "edit.shuffleLines",
            "edit.removeDuplicateLines",
            "edit.removeEmptyLines",
            "edit.trimTrailingWhitespace",
            "edit.sortLinesCaseSensitive",
            "edit.sortLinesUnique",
            "edit.keepLines",
            "edit.removeLines",
            "edit.encode.base64",
            "edit.decode.base64",
            "edit.encode.url",
            "edit.decode.url",
            "edit.escape.json",
            "edit.unescape.json",
            "edit.escape.html",
            "edit.unescape.html",
            "edit.escape.unicode",
            "edit.unescape.unicode",
            "edit.incrementNumber",
            "edit.decrementNumber");

    /**
     * Applies a pure token transform ({@link com.editora.editops.StringCase} — the case-style
     * commands) to the selection, or to the identifier at the caret when nothing is selected; the
     * result is re-selected so repeated invocations (the {@code edit.case.cycle} gesture) keep
     * acting on the same token. One undoable {@code replaceText}, guarded by {@link #activeEditable()}.
     */
    void caseOp(UnaryOperator<String> op) {
        if (!activeEditable()) {
            return;
        }
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null) {
            return;
        }
        CodeArea area = buffer.getFocusedArea();
        if (buffer.severalCarets()) {
            caseAtEachCaret(buffer, op);
            area.requestFocus();
            return;
        }
        var sel = area.getSelection();
        int from;
        int to;
        if (sel.getLength() > 0) {
            from = sel.getStart();
            to = sel.getEnd();
        } else {
            int[] token = StringCase.tokenAt(
                    area.getText(), area.getCaretPosition(), !StringCase.dashIsOperator(buffer.getLanguage()));
            if (token == null) {
                host.setStatus(tr("status.stringops.noTarget"));
                return;
            }
            from = token[0];
            to = token[1];
        }
        String before = area.getText().substring(from, to);
        // A decode (URL, Base64, JSON unescape) can produce '\r'; the document stores it as '\n'.
        String after = LineEndings.toLf(op.apply(before));
        if (after.equals(before)) {
            host.setStatus(tr("status.stringops.noChange"));
            return;
        }
        area.replaceText(from, to, after);
        area.selectRange(from, from + after.length());
        area.requestFocus();
    }

    /** {@link #caseOp} at several carets: each one's selection, or the identifier it is in. */
    private void caseAtEachCaret(EditorBuffer buffer, UnaryOperator<String> op) {
        boolean dash = !StringCase.dashIsOperator(buffer.getLanguage());
        AtomicBoolean target = new AtomicBoolean();
        AtomicBoolean changed = new AtomicBoolean();
        EachCaret.edit(buffer, (text, anchor, caret) -> {
            int[] token = anchor != caret
                    ? new int[] {Math.min(anchor, caret), Math.max(anchor, caret)}
                    : StringCase.tokenAt(text, caret, dash);
            if (token == null) {
                return null;
            }
            target.set(true);
            String before = text.substring(token[0], token[1]);
            String after = LineEndings.toLf(op.apply(before));
            if (after.equals(before)) {
                return null;
            }
            changed.set(true);
            return new Indenter.TabEdit(token[0], token[1], after, token[0], token[0] + after.length());
        });
        if (!changed.get()) {
            host.setStatus(tr(target.get() ? "status.stringops.noChange" : "status.stringops.noTarget"));
        }
    }

    /**
     * Emacs {@code occur} ({@code M-s o}): prompt for a regexp, then list every line of the active buffer
     * that matches in a keyboard picker; choosing one jumps the caret to that line. A buffer-scoped
     * counterpart to Find in Files (which is project-scoped). Matching reuses the pure
     * {@link com.editora.search.MultiFileSearch#matchesInText}; the picker keeps its own substring filter,
     * so you can narrow the occur list further as you would any picker.
     */
    void occur() {
        EditorBuffer buffer = host.activeBuffer();
        CodeArea area = buffer == null ? null : buffer.getFocusedArea();
        if (area == null) {
            return;
        }
        String seed = singleLineSelection(area);
        host.promptText(tr("dialog.occur.title"), tr("dialog.occur.label"), seed, pattern -> {
            if (pattern.isEmpty()) {
                return;
            }
            String err = SearchMatcher.regexError(pattern);
            if (err != null) {
                host.setStatus(tr("find.badRegex", err));
                return;
            }
            List<LineMatch> matches = occurMatches(area.getText(), pattern);
            if (matches.isEmpty()) {
                host.setStatus(tr("status.occur.none"));
                return;
            }
            QuickOpen<LineMatch> picker = new QuickOpen<>(
                    tr("dialog.occur.pickerTitle", matches.size()),
                    tr("dialog.occur.pickerPrompt"),
                    () -> matches,
                    m -> m.line() + ": " + m.lineText().strip(),
                    m -> "",
                    m -> m.lineText().strip(), // search the line text, not the "N: " prefix
                    m -> host.navigateToLine(m.line() - 1));
            picker.setOverlayHost(host.overlayHost());
            picker.show(host.stage());
        });
    }

    /** The lines of {@code text} matching {@code pattern} (regex, case-insensitive) — the occur match list. */
    List<LineMatch> occurMatches(String text, String pattern) {
        return MultiFileSearch.matchesInText(text, new SearchQuery(pattern, false, true, false));
    }

    /** Emacs {@code untabify}: expand tabs to spaces over the selection (else the whole buffer). */
    void untabifyRegion() {
        int tw = tabWidthForActive();
        lineTransform(before -> TabConvert.untabify(before, tw));
    }

    /** Emacs {@code tabify}: convert runs of spaces back to tabs over the selection (else the buffer). */
    void tabifyRegion() {
        int tw = tabWidthForActive();
        lineTransform(before -> TabConvert.tabify(before, tw));
    }

    /** The active buffer's effective tab width, else the global setting. */
    int tabWidthForActive() {
        EditorBuffer b = host.activeBuffer();
        int tw = b == null ? 0 : b.getTabSize();
        return tw > 0 ? tw : host.config().getSettings().getTabSize();
    }

    /** Emacs {@code align-regexp}: prompt for a regexp and pad the selection's lines to align it. */
    void alignRegexpRegion() {
        if (!activeEditable()) {
            return;
        }
        host.promptText(
                tr("dialog.alignRegexp.title"), tr("dialog.alignRegexp.label"), "", regex -> applyAlignRegexp(regex));
    }

    /** The align-regexp apply past the prompt (the FX-test seam): validate the regexp, then pad the lines. */
    void applyAlignRegexp(String regex) {
        if (regex == null || regex.isEmpty()) {
            return;
        }
        String err = SearchMatcher.regexError(regex);
        if (err != null) {
            host.setStatus(tr("find.badRegex", err));
            return;
        }
        lineTransform(before -> AlignRegexp.align(before, regex));
    }

    /**
     * VS Code {@code indentationToSpaces}/{@code indentationToTabs}: rewrite the whole file's leading
     * indentation between tabs and spaces (one undoable edit). Only leading whitespace is touched.
     */
    void convertIndentation(boolean toSpaces) {
        if (!activeEditable()) {
            return;
        }
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null) {
            return;
        }
        CodeArea area = buffer.getFocusedArea();
        String text = area.getText();
        long version = buffer.docVersion();
        int tabSize = buffer.getTabSize();
        // Rewritten off the FX thread, the span that differs too, and applied only to the same text (PERF-01).
        OffFx.then(
                CONVERT_INDENTATION_SITE,
                () -> {
                    String after = Indenter.convertIndentation(text, toSpaces, tabSize);
                    return after.equals(text) ? null : EditorBuffer.PreparedEdit.between(version, text, after);
                },
                answer -> {
                    EditorBuffer.PreparedEdit edit = answer.value();
                    if (buffer.isDisposed() || !answer.ok()) {
                        return;
                    }
                    if (edit == null) {
                        host.setStatus(tr("status.indent.noChange"));
                        return;
                    }
                    if (buffer.docVersion() != version
                            || !NoUndoGuard.allow(
                                    buffer,
                                    tr(
                                            toSpaces
                                                    ? "command.edit.indentationToSpaces"
                                                    : "command.edit.indentationToTabs"))) {
                        return; // typed into meanwhile: the command is pressed again on the new text
                    }
                    int caret = area.getCaretPosition();
                    buffer.applyPreparedVisibleEdit(area, edit); // one undo step: only the lines whose indent changed
                    area.moveTo(Math.min(caret, area.getLength()));
                    area.requestFollowCaret();
                    host.setStatus(tr(toSpaces ? "status.indent.toSpaces" : "status.indent.toTabs"));
                });
    }

    /** {@link com.editora.perf.BlockingSites} name of Convert Indentation, worked out off the FX thread. */
    static final String CONVERT_INDENTATION_SITE = "EditingCoordinator.convertIndentation";

    /**
     * Encodes, decodes or escapes the text of every selection ({@link com.editora.editops.TextCodecs}), as one
     * undoable edit; a caret with nothing selected is left as it is. Text a decode cannot read changes
     * nothing anywhere.
     */
    void selectionCodec(UnaryOperator<String> codec) {
        if (!activeEditable()) {
            return;
        }
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null) {
            return;
        }
        AtomicBoolean selected = new AtomicBoolean();
        try {
            buffer.atEachCaret((text, s, e) -> {
                if (s == e) {
                    return new Indenter.TabEdit(s, s, "", s, e);
                }
                selected.set(true);
                // A decode can produce '\r'; the document stores it as '\n'.
                String after = LineEndings.toLf(codec.apply(text.substring(s, e)));
                return new Indenter.TabEdit(s, e, after, s, s + after.length());
            });
        } catch (IllegalArgumentException unreadable) {
            host.setStatus(tr("status.stringops.cannotDecode"));
            return;
        }
        if (!selected.get()) {
            host.setStatus(tr("status.stringops.selectFirst"));
        }
    }

    /**
     * Adds {@code delta} to the number at every caret ({@link com.editora.editops.NumberAtCaret}) as one
     * undoable edit; with {@code C-u N} the command runs N times. A caret with no number on its line is left
     * where it is.
     */
    void changeNumber(long delta) {
        if (!activeEditable()) {
            return;
        }
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null) {
            return;
        }
        AtomicBoolean found = new AtomicBoolean();
        buffer.atEachCaret((text, s, e) -> {
            Indenter.TabEdit edit = NumberAtCaret.change(text, s, e, delta);
            if (edit == null) {
                return new Indenter.TabEdit(s, s, "", s, e);
            }
            found.set(true);
            return edit;
        });
        if (!found.get()) {
            host.setStatus(tr("status.stringops.noNumber"));
        }
    }

    /**
     * Keep Lines Matching ({@code keep}) / Remove Lines Matching: prompts for a regular expression, then keeps or
     * removes the matching lines of the selection — or of the whole buffer — like the other line transforms.
     */
    void filterLines(boolean keep) {
        EditorBuffer buffer = host.activeBuffer();
        CodeArea area = buffer == null ? null : buffer.getFocusedArea();
        if (area == null || !activeEditable()) {
            return;
        }
        String title = tr(keep ? "command.edit.keepLines" : "command.edit.removeLines");
        host.promptText(title, tr("dialog.filterLines.label"), singleLineSelection(area), pattern -> {
            if (pattern.isEmpty()) {
                return;
            }
            String err = SearchMatcher.regexError(pattern);
            if (err != null) {
                host.setStatus(tr("find.badRegex", err));
                return;
            }
            Pattern compiled = Pattern.compile(pattern);
            lineTransform(text ->
                    keep ? LineTransforms.keepMatching(text, compiled) : LineTransforms.removeMatching(text, compiled));
        });
    }

    void lineTransform(UnaryOperator<String> op) {
        if (!activeEditable()) {
            return;
        }
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null) {
            return;
        }
        CodeArea area = buffer.getFocusedArea();
        String text = area.getText();
        if (buffer.severalCarets() && buffer.anyCaretSelection()) {
            transformEachSelection(buffer, text, op);
            area.requestFocus();
            return;
        }
        var sel = area.getSelection();
        int from;
        int to;
        if (sel.getLength() > 0) {
            int[] bounds = LineTransforms.lineBounds(text, sel.getStart(), sel.getEnd());
            from = bounds[0];
            to = bounds[1];
        } else {
            from = 0;
            to = text.length();
        }
        String before = text.substring(from, to);
        // A decode (URL, Base64, JSON unescape) can produce '\r'; the document stores it as '\n'.
        String after = LineEndings.toLf(op.apply(before));
        if (after.equals(before)) {
            host.setStatus(tr("status.stringops.noChange"));
            return;
        }
        if (!NoUndoGuard.allow(buffer, tr("noUndo.op.lineTransform"))) {
            return;
        }
        boolean hadSelection = sel.getLength() > 0;
        int line = area.getCurrentParagraph();
        int column = area.getCaretColumn();
        area.replaceText(from, to, after);
        if (hadSelection) {
            area.selectRange(from, from + after.length());
        } else {
            // A whole-buffer transform from a bare caret must not leave the document selected (the next
            // key would replace it) nor throw the view to the end: put the caret back on its line.
            int par = Math.min(line, area.getParagraphs().size() - 1);
            area.moveTo(par, Math.min(column, area.getParagraphLength(par)));
            area.requestFollowCaret();
        }
        area.requestFocus();
    }

    /** {@link #lineTransform} on the lines of every selection, each on its own; a bare caret's line is left alone. */
    private void transformEachSelection(EditorBuffer buffer, String text, UnaryOperator<String> op) {
        MultiTab.Plan plan = LineBlocks.rewrite(text, buffer.caretSelections(), (s, e) -> {
            if (s == e) {
                return null;
            }
            int[] lines = LineTransforms.lineBounds(text, s, e);
            String before = text.substring(lines[0], lines[1]);
            String after = LineEndings.toLf(op.apply(before));
            return after.equals(before)
                    ? null
                    : new Indenter.TabEdit(lines[0], lines[1], after, lines[0], lines[0] + after.length());
        });
        if (plan.changes().isEmpty()) {
            host.setStatus(tr("status.stringops.noChange"));
        } else if (NoUndoGuard.allow(buffer, tr("noUndo.op.lineTransform"))) {
            buffer.applyPlan(plan);
        }
    }

    /** {@code edit.stringOps} (`C-c x`): one picker over all string-manipulation commands (the Alt+M popup). */
    void stringOpsPicker() {
        QuickOpen<String> picker = new QuickOpen<>(
                tr("command.edit.stringOps"),
                tr("palette.stringops.prompt"),
                () -> new ArrayList<>(STRING_OP_IDS),
                id -> tr("command." + id),
                id -> tr("command." + id + ".desc"),
                id -> host.registry().run(id));
        picker.setOverlayHost(host.overlayHost());
        picker.show(host.stage());
    }

    /** Emacs {@code expand-abbrev} ({@code C-x a e}): expand the abbreviation before the caret now. */
    void expandAbbrev() {
        if (!activeEditable()) {
            return;
        }
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null) {
            return;
        }
        host.setStatus(buffer.expandAbbrevAtCaret() ? tr("status.abbrev.expanded") : tr("status.abbrev.noExpansion"));
    }

    /**
     * Emacs {@code add-global-abbrev} ({@code C-x a g}): define a new abbreviation. The word before the caret
     * pre-fills the abbreviation field; prompt for the abbreviation, then its expansion, and add it.
     */
    void defineAbbrev() {
        EditorBuffer buffer = host.activeBuffer();
        CodeArea area = buffer == null ? null : buffer.getFocusedArea();
        String seed = "";
        if (area != null) {
            int caret = area.getCaretPosition();
            seed = area.getText(Abbrev.wordStart(area.getText(), caret), caret);
        }
        host.promptText(tr("dialog.defineAbbrev.title"), tr("dialog.defineAbbrev.abbrevLabel"), seed, abbrev -> {
            if (abbrev.isBlank()) {
                return;
            }
            host.promptText(
                    tr("dialog.defineAbbrev.title"),
                    tr("dialog.defineAbbrev.expansionLabel", abbrev),
                    "",
                    expansion -> addAbbreviation(abbrev.strip(), expansion));
        });
    }

    /** Adds or replaces an abbreviation (case-insensitive on the key), persists, and re-applies to buffers. */
    void addAbbreviation(String abbrev, String expansion) {
        List<Abbreviation> list = new ArrayList<>(host.config().getAbbreviations());
        list.removeIf(a -> a.getAbbreviation().equalsIgnoreCase(abbrev));
        list.add(new Abbreviation(abbrev, expansion));
        host.config().setAbbreviations(list);
        host.config().saveAbbreviations();
        host.editorSettings().applyViewSettingsToAllBuffers(host.config().getSettings());
        if (host.settingsWindow() != null) {
            host.settingsWindow().syncAll();
        }
        host.setStatus(tr("status.abbrev.defined", abbrev));
    }

    void setFillColumn() {
        host.promptText(
                tr("dialog.fillColumn.title"), tr("dialog.fillColumn.label"), Integer.toString(fillColumn()), value -> {
                    try {
                        int col = Integer.parseInt(value.strip());
                        if (col < 1) {
                            host.setStatus(tr("status.fillColumn.invalid"));
                            return;
                        }
                        host.config().getSettings().setFillColumn(col);
                        host.config().save();
                        if (host.settingsWindow() != null) {
                            host.settingsWindow().syncAll(); // an open Settings window shows the new column
                        }
                        host.setStatus(tr("status.fillColumn.set", fillColumn()));
                    } catch (NumberFormatException e) {
                        host.setStatus(tr("status.fillColumn.invalid"));
                    }
                });
    }

    /** Selects the whole document in the active area (no edit, so it works in read-only/view mode too). */
    void selectAll() {
        EditorBuffer b = host.activeBuffer();
        if (b != null && b.previewEditCommand(true)) {
            return; // the rendered preview is where the user is: its text is what is selected
        }
        CodeArea area = host.activeArea();
        if (area != null) {
            collapseCarets(); // a leftover extra caret would type alongside the replaced selection
            area.selectAll();
            area.requestFocus();
        }
    }

    /** Emacs-style vertical caret move (C-n/C-p) preserving the goal column; see {@link EditorBuffer#moveLine}. */
    void moveLine(int delta) {
        if (multiCaretMove(b -> b.multiMoveVertical(delta > 0, markActive()))) {
            return;
        }
        EditorBuffer buffer = host.activeBuffer();
        if (buffer != null) {
            buffer.moveLine(delta, host.selPolicy());
        }
    }

    /**
     * When the active buffer has multiple carets, runs {@code op} (a fork multi-caret movement that fans
     * out to every caret) and follows the primary caret; returns whether it handled the move. The Emacs
     * movement chords are resolved by the scene-level {@code KeyDispatcher} on the primary caret only, so
     * the nav.* commands branch here to reach the fork's fan-out (#635). Each {@code op} returns false when
     * no extra carets exist, so the caller falls through to its normal single-caret motion.
     */
    boolean multiCaretMove(Predicate<EditorBuffer> op) {
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null || !op.test(buffer)) {
            return false;
        }
        CodeArea area = host.activeArea();
        if (area != null) {
            area.requestFollowCaret(); // fork moves all carets; keep the primary in view (best-effort)
        }
        return true;
    }

    /** Run a navigation action and scroll the viewport to follow the caret. */
    void moveAndFollow(Consumer<CodeArea> motion) {
        CodeArea area = host.activeArea();
        if (area == null) {
            return;
        }
        motion.accept(area);
        area.requestFollowCaret();
    }

    /** Scrolls so the caret's line is vertically centered in the viewport (Emacs C-l, center). */
    void recenterCaret() {
        CodeArea a = host.activeArea();
        if (a == null) {
            return;
        }
        try {
            int cur = a.getCurrentParagraph();
            int first = a.firstVisibleParToAllParIndex();
            int last = a.lastVisibleParToAllParIndex();
            int visible = Math.max(1, last - first + 1);
            a.showParagraphAtTop(Math.max(0, cur - visible / 2));
        } catch (RuntimeException ignored) {
            // Viewport not laid out yet — nothing to recenter.
        }
    }

    /**
     * VS Code {@code deleteWordPartLeft}/{@code Right}: delete from the caret to the next/previous subword
     * boundary, at every caret, as one undoable edit. Plain delete (not the kill ring), matching VS Code.
     */
    void deleteSubword(boolean forward) {
        if (!activeEditable()) {
            return;
        }
        EditorBuffer buffer = host.activeBuffer();
        if (buffer != null && buffer.severalCarets()) {
            EachCaret.edit(buffer, (text, anchor, caret) -> {
                int other = anchor != caret
                        ? anchor
                        : forward ? TextNav.nextSubwordBoundary(text, caret) : TextNav.prevSubwordBoundary(text, caret);
                int from = Math.min(caret, other);
                return other == caret ? null : bare(from, Math.max(caret, other), "", from);
            });
            return;
        }
        CodeArea area = host.activeArea();
        if (area == null || area.getSelection().getLength() > 0) {
            if (area != null && area.getSelection().getLength() > 0) {
                area.replaceSelection(""); // a selection deletes normally
            }
            return;
        }
        int caret = area.getCaretPosition();
        String text = area.getText();
        int target = forward ? TextNav.nextSubwordBoundary(text, caret) : TextNav.prevSubwordBoundary(text, caret);
        if (target == caret) {
            return;
        }
        int from = Math.min(caret, target);
        int to = Math.max(caret, target);
        area.deleteText(from, to);
    }

    /** Position of the next word boundary at or after {@code from}: skip non-word chars, then word chars. */
    static int nextWordBoundary(String text, int from) {
        int i = from;
        while (i < text.length() && !WordChars.isLetterDigitOrMark(text.charAt(i))) {
            i++;
        }
        while (i < text.length() && WordChars.isLetterDigitOrMark(text.charAt(i))) {
            i++;
        }
        return i;
    }

    /** Position of the previous word boundary at or before {@code from}. */
    static int prevWordBoundary(String text, int from) {
        int i = from;
        while (i > 0 && !WordChars.isLetterDigitOrMark(text.charAt(i - 1))) {
            i--;
        }
        while (i > 0 && WordChars.isLetterDigitOrMark(text.charAt(i - 1))) {
            i--;
        }
        return i;
    }

    /**
     * Emacs {@code kill-line} (`C-k`) as a pure span: from the caret to the end of the line, or — when the
     * caret is already there — the line break itself, so repeated presses eat successive lines.
     */
    static EmacsEdits.@Nullable Edit killLineEdit(String text, int caret) {
        int eol = caret;
        while (eol < text.length() && text.charAt(eol) != '\n') {
            eol++;
        }
        if (caret < eol) {
            return new EmacsEdits.Edit(caret, eol, "", caret);
        }
        return eol < text.length() ? new EmacsEdits.Edit(caret, caret + 1, "", caret) : null;
    }
}
