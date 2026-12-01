package com.editora.editor;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.regex.Pattern;

import javafx.animation.PauseTransition;
import javafx.util.Duration;

import com.editora.editops.DoubleClickWord;
import com.editora.editops.IdentifierChars;
import com.editora.editops.LinkedEdit;
import com.editora.editops.TagRename;
import com.editora.editor.undo.CompletionUndoManager;
import com.editora.perf.OffFx;
import com.editora.text.HtmlElements;
import com.editora.text.LanguageRegistry;
import com.editora.text.LinkedEditRanges;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.model.EditableStyledDocument;
import org.fxmisc.richtext.model.PlainTextChange;
import org.fxmisc.richtext.model.StyledDocument;
import org.fxmisc.richtext.model.TwoDimensional;
import org.jspecify.annotations.Nullable;

/**
 * Auto-rename-tag: editing an HTML/XML tag name mirrors the rename onto the paired open/close tag (the
 * pure decision is {@link TagRename}; this is the live glue over the editor's areas).
 *
 * <p><b>The mirror runs after the triggering edit has committed, never inside its change event.</b>
 * RichTextFX's {@code replace} changes the text, notifies subscribers, and only then puts the caret after
 * the replacement — at an offset computed <em>before</em> the subscribers ran. A mirror applied from the
 * change event that lands <em>before</em> the caret (typing in a closing tag renames the opener above it)
 * therefore left the caret one position short: {@code </div|} + {@code xy} became {@code </divyx>}, and the
 * opener was renamed to the same scrambled name. {@link Area} reports each single-range replace once both
 * text and caret have settled, which is the first moment the mirror can be applied and the caret shifted
 * with it.
 *
 * <p>Only a single-range replace is mirrored. A multi-change (several carets typing at once, a rectangle
 * edit) never reaches {@link Area#replace}, and the host's {@code eligible} check refuses while extra carets
 * exist: one tag pair per keystroke is the feature; renaming a different pair under every caret is not.
 *
 * <p><b>Server-driven linked editing.</b> Where the buffer's language server offers
 * {@code textDocument/linkedEditingRange} (the HTML and TypeScript servers: HTML, JSX/TSX, and the template languages
 * whose servers have it), a caret resting in a tag name asks it for the linked ranges ({@link LinkedRequester}), and
 * an edit inside one of them is repeated in the others at once, from the committed edit, with no lex of the
 * document. The ranges follow the edits made through them; an edit outside them, or one that leaves their text no
 * longer matching the server's word pattern, ends the link. The heuristic above stays the fallback: it runs for an
 * HTML/XML edit the server has not answered about (no server, or an answer still on its way). Both obey the one
 * auto-rename-tag setting ({@link #setEnabled}).
 */
final class TagRenameMirror {

    /**
     * Asks the buffer's language server for the ranges linked with the one at a position; set by the LSP coordinator.
     * The answer comes on the FX thread, possibly never (a newer ask cancels an older one).
     */
    interface LinkedRequester {

        /** Whether the buffer's server is running and offers linked editing ranges. */
        boolean available();

        /** Asks about the 0-based {@code line}/{@code column}, the document as it is now (pending changes sent). */
        void ask(int line, int column, Consumer<LinkedEditRanges> answer);
    }

    /** How long the caret rests in a tag name before the server is asked. */
    static final Duration LINK_ASK_DELAY = Duration.millis(120);

    /**
     * Left/right context the local tag-name pre-check needs around an edit: at least {@code MAX_NAME + 2}
     * (the longest name plus its {@code </}) so the window reproduces {@link TagRename}'s own region decision
     * without a false negative.
     */
    private static final int LOOKBACK = TagRename.MAX_NAME + 2;

    private final Supplier<String> language;
    private final BooleanSupplier eligible;
    private boolean enabled;
    /** Re-entrancy guard: the mirrored {@code replaceText} must not itself trigger another mirror. */
    private boolean applying;
    /** The buffer's areas (the split view's second one shares the document; each records its own undo). */
    private @Nullable CodeArea primary;

    /** Weak: a closed split view's area must not be kept alive by its buffer's mirror. */
    private WeakReference<CodeArea> secondary = new WeakReference<>(null);

    /**
     * @param language the buffer's current language id
     * @param eligible whether the buffer may be mirrored into right now (editable, not a large file, a
     *                 single caret)
     */
    TagRenameMirror(Supplier<String> language, BooleanSupplier eligible, LongSupplier docVersion) {
        this.language = language;
        this.eligible = eligible;
        this.docVersion = docVersion;
    }

    void setEnabled(boolean on) {
        enabled = on;
        if (!on) {
            linked = null;
            stopAsk();
        }
    }

    /** Sets (or, with null, removes) the language server's linked-editing source. */
    void setLinkedRequester(@Nullable LinkedRequester requester) {
        this.requester = requester;
        linked = null;
        stopAsk();
    }

    // ---- server-driven linked editing ----

    private final LongSupplier docVersion;
    private @Nullable LinkedRequester requester;
    /** The debounce of a caret resting in a tag name; one per buffer, both views. */
    private final PauseTransition linkAsk = new PauseTransition(LINK_ASK_DELAY);
    /** The last answer that still describes the document, or null. */
    private @Nullable Linked linked;
    /** The latest ask: an answer to an earlier one is dropped. */
    private long linkAsks;

    /**
     * A server answer: at {@code asked}, with the document at {@code version}, the linked {@code ranges} (empty: the
     * server has none there). Ranges kept through the edits made in them carry the version those edits left.
     */
    private record Linked(long version, int asked, List<LinkedEdit.Range> ranges, Pattern word) {}

    /**
     * The caret moved: arm the ask when it rests in a tag name of a buffer whose server links ranges. Two field
     * checks when no server is wired; otherwise a read of at most {@link LinkedEdit#LOOKBACK} characters.
     */
    private void caretMoved(CodeArea a) {
        LinkedRequester r = requester;
        if (r == null || !enabled) {
            return;
        }
        int caret = a.getCaretPosition();
        if (!eligible.getAsBoolean()
                || !LinkedEdit.inTagName(a.getText(Math.max(0, caret - LinkedEdit.LOOKBACK), caret))
                || !r.available()) {
            stopAsk();
            return;
        }
        linkAsk.setOnFinished(e -> askLinked(a));
        linkAsk.playFromStart();
    }

    /** Stops the debounce and lets go of the area it would ask about (a closed split view's, say). */
    private void stopAsk() {
        linkAsk.stop();
        linkAsk.setOnFinished(null);
    }

    private void askLinked(CodeArea a) {
        linkAsk.setOnFinished(null);
        LinkedRequester r = requester;
        if (r == null || !enabled || !eligible.getAsBoolean()) {
            return;
        }
        long version = docVersion.getAsLong();
        int caret = a.getCaretPosition();
        long mine = ++linkAsks;
        r.ask(a.getCurrentParagraph(), a.getCaretColumn(), answer -> {
            if (mine == linkAsks && docVersion.getAsLong() == version && enabled) {
                linked = linkedOf(a, version, caret, answer);
            }
        });
    }

    /** The server's answer, checked against the document: no ranges when it names nothing usable. */
    private static Linked linkedOf(CodeArea a, long version, int caret, LinkedEditRanges answer) {
        Pattern word = LinkedEdit.wordPattern(answer.wordPattern());
        List<LinkedEdit.Range> ranges = new ArrayList<>(answer.ranges().size());
        int paragraphs = a.getParagraphs().size();
        for (LinkedEditRanges.Span s : answer.ranges()) {
            if (s.startLine() < 0
                    || s.startLine() >= paragraphs
                    || s.endLine() < 0
                    || s.endLine() >= paragraphs
                    || s.startCol() < 0
                    || s.endCol() < 0
                    || s.startCol() > a.getParagraphLength(s.startLine())
                    || s.endCol() > a.getParagraphLength(s.endLine())) {
                return new Linked(version, caret, List.of(), word);
            }
            ranges.add(new LinkedEdit.Range(
                    a.getAbsolutePosition(s.startLine(), s.startCol()),
                    a.getAbsolutePosition(s.endLine(), s.endCol())));
        }
        List<LinkedEdit.Range> valid =
                LinkedEdit.validate(ranges, caret, a.getLength(), r -> a.getText(r.start(), r.end()));
        return new Linked(version, caret, valid == null ? List.of() : valid, word);
    }

    /**
     * The committed edit against the server's last answer. True when the answer covers the edit, which then needs
     * nothing from the heuristic: the edit was mirrored, or the server says there is nothing to link there.
     */
    private boolean serverLinked(CodeArea a, PlainTextChange c) {
        Linked l = linked;
        if (l == null) {
            return false;
        }
        linked = null;
        if (docVersion.getAsLong() != l.version() + 1) {
            return false; // the document changed in between: the answer no longer describes it
        }
        int pos = c.getPosition();
        int removed = c.getRemoved().length();
        int inserted = c.getInserted().length();
        if (l.ranges().isEmpty()) {
            return pos <= l.asked() && l.asked() <= pos + removed; // nothing linked where the caret was
        }
        int edited = LinkedEdit.editedRange(l.ranges(), pos, removed);
        if (edited < 0) {
            return false; // outside the ranges: the link ends
        }
        List<LinkedEdit.Range> after = LinkedEdit.afterEdit(l.ranges(), edited, removed, inserted);
        LinkedEdit.Range own = after.get(edited);
        LinkedEdit.Plan plan = LinkedEdit.mirror(after, edited, a.getText(own.start(), own.end()), l.word());
        if (plan == null) {
            return true; // the name left the word pattern (a space after it): the link ends, nothing to mirror
        }
        asks++; // a heuristic answer still on its way is for an older keystroke
        pending = null;
        int anchor = a.getAnchor();
        int caret = a.getCaretPosition();
        applying = true;
        try {
            // One undo step with the keystroke, as the heuristic's rename.
            CompletionUndoManager.joinLastEdit(primary, secondary.get(), () -> {
                for (LinkedEdit.Mirror m : plan.mirrors()) {
                    a.replaceText(m.from(), m.to(), m.text());
                }
            });
            a.selectRange(anchor + plan.shiftCaret(), caret + plan.shiftCaret());
        } finally {
            applying = false;
        }
        linked = new Linked(docVersion.getAsLong(), caret + plan.shiftCaret(), plan.ranges(), l.word());
        return true;
    }

    /** A new editor area wired to this mirror: over {@code document}, or over a fresh one when it is null. */
    CodeArea newArea(@Nullable EditableStyledDocument<Collection<String>, String, Collection<String>> document) {
        Area area = document == null ? new Area() : new Area(document);
        area.onCommitted = this::committed;
        area.language = language;
        area.caretPositionProperty().addListener((o, was, now) -> caretMoved(area));
        EditorMouse.installSelectionDrop(area);
        if (document == null) {
            primary = area;
        } else {
            secondary = new WeakReference<>(area);
        }
        return area;
    }

    private void committed(CodeArea a, PlainTextChange c) {
        if (!enabled || applying) {
            return;
        }
        if (!eligible.getAsBoolean() || a.getUndoManager().isPerformingAction()) {
            linked = null; // undo/redo replays both the edit and its mirror; mirroring again would loop
            return;
        }
        if (serverLinked(a, c)) {
            return;
        }
        String lang = language.get();
        boolean html = HtmlElements.isHtmlLanguage(lang); // templates too
        if (!html && !"xml".equals(lang)) {
            return;
        }
        // TagRename.mirror only has work when the edit lands inside a tag name — a fully-local test that reads
        // just a bounded neighborhood of the change. Run it on a small window first so the vast majority of
        // keystrokes (in text, attributes, anywhere but a tag name) skip materializing the whole document — an
        // O(n) String this runs per keystroke. Only a confirmed tag-name edit pays the full getText + lex.
        int changePos = c.getPosition();
        int changeEnd = changePos + c.getInserted().length();
        int winStart = Math.max(0, changePos - LOOKBACK);
        int winEnd = Math.min(a.getLength(), changeEnd + LOOKBACK);
        if (changeEnd > winEnd || a.getLength() > TagRename.MAX_DOC) { // mirror() declines such a document
            return;
        }
        TagRename.Rename rename =
                TagRename.renameAt(a.getText(winStart, winEnd), changePos - winStart, c.getRemoved(), c.getInserted());
        if (rename == null) {
            return;
        }
        // The pair is found by a lex of the whole document, off the FX thread (PERF-01, Pauta 6.2.0), and renamed
        // when that lands if nothing was typed meanwhile. A name typed faster than that is one rename: the next
        // keystroke in the same tag asks again with the name the tag had before the first.
        int nameStart = winStart + rename.nameStart();
        Pending before = pending;
        String oldName = before != null && before.area() == a && before.nameStart() == nameStart
                ? before.oldName()
                : rename.oldName();
        String newName = rename.newName();
        long edits = CaretLook.edits(a);
        // The document is taken in O(1) and its text built off the FX thread with the lex (perf review
        // 2026-11-23 E3): a letter typed in a tag name used to copy the whole document on the FX thread.
        DocumentText text = DocumentText.of(a);
        long mine = ++asks;
        pending = new Pending(a, nameStart, oldName);
        OffFx.then(
                MIRROR_SITE,
                () -> TagRename.pairFor(text.text(), nameStart, rename.closing(), oldName, newName, html),
                answer -> {
                    if (mine != asks) {
                        return; // a later keystroke asked again
                    }
                    pending = null;
                    TagRename.Mirror m = answer.value();
                    if (m != null && enabled && !applying && CaretLook.edits(a) == edits) {
                        apply(a, m);
                    }
                });
    }

    /** {@link com.editora.perf.BlockingSites} name of the paired tag's search, made off the FX thread. */
    static final String MIRROR_SITE = "TagRenameMirror.pair";

    /** A rename asked and not answered yet: the tag's name start and the name it had before it was typed into. */
    private record Pending(CodeArea area, int nameStart, String oldName) {}

    private @Nullable Pending pending;

    /** The latest ask: an answer to an earlier one is dropped. */
    private long asks;

    private void apply(CodeArea a, TagRename.Mirror m) {
        // The edit has committed, so these are the user's real anchor and caret (after the typed character,
        // or where Backspace left it). Carry them across the mirror: it shifts them only when it sits above.
        int anchor = a.getAnchor();
        int caret = a.getCaretPosition();
        int delta = m.name().length() - (m.to() - m.from());
        applying = true;
        try {
            // One undo step with the keystroke: undoing only the mirror would leave the tags mismatched.
            CompletionUndoManager.joinLastEdit(
                    primary, secondary.get(), () -> a.replaceText(m.from(), m.to(), m.name()));
            a.selectRange(anchor >= m.to() ? anchor + delta : anchor, caret >= m.to() ? caret + delta : caret);
        } finally {
            applying = false;
        }
    }

    /**
     * A {@link CodeArea} that reports each single-range replace <em>after</em> it has fully committed — text
     * changed, subscribers notified, caret placed. Every single edit (typing, Backspace/Delete, paste,
     * {@code replaceText}, {@code insertText}, {@code deleteText}) funnels through
     * {@link #replace(int, int, StyledDocument)}; multi-changes do not, and are deliberately not reported.
     * A replace during which another replace ran on this area (a subscriber editing from the change event)
     * is not reported either: the recorded change's offsets may no longer describe the document.
     */
    static final class Area extends CodeArea {

        private BiConsumer<CodeArea, PlainTextChange> onCommitted = (area, change) -> {};
        private Supplier<String> language = () -> null;
        private @Nullable PlainTextChange inFlight;
        private int depth;
        private boolean nested;

        /** The buffer's tag typing, once a close-tag join started in this area: asked before each edit (C32). */
        @Nullable
        TagTyping joins;

        Area() {
            track();
        }

        Area(EditableStyledDocument<Collection<String>, String, Collection<String>> document) {
            super(document);
            track();
        }

        private void track() {
            // The document may be shared with a second view: only the area whose replace is running records.
            plainTextChanges().subscribe(change -> {
                if (depth == 1) {
                    inFlight = change;
                }
            });
        }

        /** Double-click: the word under the caret by {@link DoubleClickWord}'s rules for this language. */
        @Override
        public void selectWord() {
            String lang = language.get();
            boolean prose = LanguageRegistry.plaintext().equals(lang) || "markdown".equals(lang);
            int paragraph = getCurrentParagraph();
            int[] word = DoubleClickWord.at(
                    getText(paragraph),
                    getCaretColumn(),
                    prose,
                    DoubleClickWord.hyphenated(lang),
                    IdentifierChars.dollarIdentifiers(lang));
            if (word != null) {
                selectRange(paragraph, word[0], paragraph, word[1]);
            }
        }

        /**
         * Tolerates an offset past the end of the document. While a multi-caret change is being notified,
         * the extra carets still hold their pre-edit offsets; the current-line highlighter (subscribed
         * before them) re-creates the caret line's cell in that window, which resolves every caret's
         * paragraph — and for a caret near the end of a document that just got shorter, the stale offset
         * is out of range. RichTextFX threw from the change notification, the multi-caret commit never
         * re-asserted its carets, and every later key in the buffer failed. The carets correct themselves
         * as soon as their own change handlers run, so clamping the transient lookup is all that is needed.
         */
        @Override
        public TwoDimensional.Position offsetToPosition(int offset, TwoDimensional.Bias bias) {
            return super.offsetToPosition(Math.min(offset, getLength()), bias);
        }

        @Override
        public void replace(
                int start, int end, StyledDocument<Collection<String>, String, Collection<String>> replacement) {
            TagTyping typing = joins;
            if (depth == 0 && typing != null) {
                typing.beforeEdit(this, start, end); // a pending close-tag join goes back to the user's text first
            }
            if (depth == 0) {
                inFlight = null;
                nested = false;
            } else {
                nested = true;
            }
            depth++;
            try {
                super.replace(start, end, replacement);
            } finally {
                depth--;
            }
            if (depth == 0) {
                PlainTextChange change = nested ? null : inFlight;
                inFlight = null;
                if (change != null) {
                    onCommitted.accept(this, change);
                }
            }
        }
    }
}
