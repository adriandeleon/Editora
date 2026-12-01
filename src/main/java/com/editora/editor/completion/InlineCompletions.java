package com.editora.editor.completion;

import java.util.ArrayList;
import java.util.List;

import javafx.application.Platform;
import javafx.css.PseudoClass;

import com.editora.completion.Completion;
import com.editora.completion.InlineSuggestion;
import com.editora.snippet.Snippet;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.model.PlainTextChange;
import org.jspecify.annotations.Nullable;

/**
 * A language server's ghost-text suggestions ({@code textDocument/inlineCompletion}, LSP 3.18) in one buffer: asked
 * after a typing pause or on the explicit command, drawn by {@link BufferCompletion}'s ghost (the same one prose and
 * AI suggestions use), accepted with Tab, a word at a time, or cycled through.
 *
 * <p>Nothing here touches the document until an accept: the ghost is a label over the editor. A request is cancelled
 * on every keystroke and caret move, and an answer is shown only for the document version and caret it was asked
 * at. Once shown, the suggestions are kept against their anchor (the start of the text they replace) so text typed
 * that matches the ghost, an accepted word, or an accepted completion-list row that the suggestion extends, keeps the
 * rest showing without a new round trip.
 */
final class InlineCompletions {

    /** Vim's normal mode, as {@code ui.VimSupport} marks the area: no ghost while it is on. */
    static final PseudoClass VIM_NORMAL = PseudoClass.getPseudoClass("vim-normal");

    /** Longest stretch typed after the anchor that is still compared with a suggestion (a guard, not a limit). */
    static final int MAX_TYPED = 4096;

    private final BufferCompletion owner;
    private final BufferCompletion.Host host;

    private InlineSuggestion.@Nullable Source source;
    /** The buffer's server offers suggestions ({@code inlineCompletionProvider}). */
    private boolean available;
    /** The setting ({@code lspInlineCompletion}). */
    private boolean enabled = true;

    private Runnable cancel = () -> {};
    private long ask;
    /** A request was made since the last edit: the completion list's selection then asks again with it. */
    private boolean askedSinceEdit;

    /** One suggestion with where it stands: the anchor and end offsets of the text it replaces. */
    private static final class Item {
        final InlineSuggestion suggestion;
        final String display;
        int anchor;
        int end;

        Item(InlineSuggestion suggestion, int anchor, int end) {
            this.suggestion = suggestion;
            this.display = suggestion.displayText();
            this.anchor = anchor;
            this.end = end;
        }
    }

    /** The suggestions of the last answer, while they still apply; null when none. */
    private @Nullable List<Item> items;

    private int index;
    private @Nullable CodeArea itemsArea;
    private boolean reapplyQueued;

    InlineCompletions(BufferCompletion owner, BufferCompletion.Host host) {
        this.owner = owner;
        this.host = host;
    }

    void setSource(InlineSuggestion.@Nullable Source source) {
        this.source = source;
    }

    void setAvailable(boolean available) {
        this.available = available;
        if (!active()) {
            dismiss();
        }
    }

    void setEnabled(boolean enabled) {
        this.enabled = enabled;
        if (!active()) {
            dismiss();
        }
    }

    /** Whether suggestions are asked for in this buffer: a source, a server that offers them, the setting on. */
    boolean active() {
        return source != null && available && enabled;
    }

    /** Whether the ghost on screen is one of these suggestions. */
    boolean showing() {
        return owner.ghostInline && owner.ghostVisible();
    }

    /** How many suggestions the last answer left (for the status line and tests). */
    int count() {
        List<Item> list = items;
        return list == null ? 0 : list.size();
    }

    int index() {
        return index;
    }

    // --- asking ---------------------------------------------------------------------------------------------------

    /** After a typing pause (the settled-edit milestone): an automatic request. */
    void afterPause(@Nullable CodeArea a) {
        if (a != null && a.isFocused()) {
            request(a, false);
        }
    }

    /** The explicit command: an invoked request, even right after an edit. */
    void trigger(@Nullable CodeArea a) {
        if (a != null) {
            request(a, true);
        }
    }

    /** The completion list's selection moved: asked again with the new row, once the typing has paused. */
    void selectionChanged() {
        CodeArea a = owner.completionArea;
        if (askedSinceEdit && a != null && a.isFocused()) {
            request(a, false);
        }
    }

    private boolean canAsk(CodeArea a) {
        return active()
                && a.getScene() != null
                && !host.largeFile()
                && host.isEditable()
                && !host.hasActiveSnippet() // Tab moves between its fields
                && !host.multiCaretActiveOn(a)
                && a.getSelection().getLength() == 0
                && !a.getPseudoClassStates().contains(VIM_NORMAL);
    }

    private void request(CodeArea a, boolean invoked) {
        cancelRequest();
        InlineSuggestion.Source src = source;
        if (src == null || !canAsk(a)) {
            return;
        }
        host.sendLspChange(); // the server must have the text the caret is in
        int caret = a.getCaretPosition();
        long version = host.docVersion();
        int[] at = host.lspPosition(a, caret);
        InlineSuggestion.Selected selected = owner.selectedForInline(a);
        long asked = ++ask;
        askedSinceEdit = true;
        cancel = src.request(at[0], at[1], invoked, selected, answer -> {
            if (asked != ask || host.docVersion() != version || a.getCaretPosition() != caret) {
                return; // stale: the text or the caret moved on, or a newer request was made
            }
            cancel = () -> {};
            show(a, answer, caret);
        });
    }

    private void cancelRequest() {
        ask++;
        Runnable c = cancel;
        cancel = () -> {};
        c.run();
    }

    // --- showing --------------------------------------------------------------------------------------------------

    private void show(CodeArea a, List<InlineSuggestion> answer, int caret) {
        if (!canAsk(a) || !a.isFocused()) {
            return;
        }
        List<Item> found = new ArrayList<>(answer.size());
        for (InlineSuggestion s : answer) {
            Item item = place(a, s, caret);
            if (item != null && plan(a, item) != null) {
                found.add(item);
            }
        }
        if (found.isEmpty()) {
            return; // nothing applies here; whatever was showing stays
        }
        items = found;
        itemsArea = a;
        index = 0;
        draw(a);
    }

    /** {@code s} with the offsets of the text it replaces, or null when its range is not on this document. */
    private @Nullable Item place(CodeArea a, InlineSuggestion s, int caret) {
        InlineSuggestion.Range r = s.range();
        if (r == null) {
            return new Item(s, caret, caret);
        }
        try {
            int anchor = host.lspOffset(a, r.startLine(), r.startCharacter());
            int end = host.lspOffset(a, r.endLine(), r.endCharacter());
            if (anchor > caret || end < caret) {
                return null; // the protocol's range must contain the position asked about
            }
            return new Item(s, anchor, end);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The ghost {@code item} draws at the caret now, or null when it no longer applies. */
    private InlineSuggestion.@Nullable Ghost plan(CodeArea a, Item item) {
        int caret = a.getCaretPosition();
        int length = a.getLength();
        if (item.anchor < 0 || item.anchor > caret || item.end < caret || item.end > length) {
            return null;
        }
        if (caret - item.anchor > MAX_TYPED) {
            return null;
        }
        int line = a.offsetToPosition(item.end, org.fxmisc.richtext.model.TwoDimensional.Bias.Forward)
                .getMajor();
        int lineEnd = a.getAbsolutePosition(line, a.getParagraphLength(line));
        return InlineSuggestion.plan(
                item.display,
                item.suggestion.filterText(),
                a.getText(item.anchor, caret),
                a.getText(caret, item.end),
                a.getText(item.end, Math.max(item.end, lineEnd)));
    }

    private void draw(CodeArea a) {
        List<Item> list = items;
        if (list == null || list.isEmpty()) {
            return;
        }
        InlineSuggestion.Ghost ghost = plan(a, list.get(index));
        if (ghost == null) {
            dismiss();
            return;
        }
        owner.showGhost(a, ghost.text(), ghost.coveredChars());
        if (owner.ghostVisible()) {
            owner.ghostInline = true;
        }
    }

    // --- keeping the ghost through edits ----------------------------------------------------------------------------

    /** Every document change: moves the anchors along, and drops the suggestions an edit before them breaks. */
    void textChanged(CodeArea a, List<PlainTextChange> changes) {
        askedSinceEdit = false;
        List<Item> list = items;
        if (list == null || a != itemsArea) { // a split view hears the same change: counted once
            return;
        }
        for (PlainTextChange c : changes) {
            int pos = c.getPosition();
            int removed = c.getRemoved().length();
            int inserted = c.getInserted().length();
            for (Item item : list) {
                if (pos < item.anchor) {
                    items = null; // the text before the suggestion changed: what it was asked about is gone
                    return;
                }
                if (pos <= item.end) {
                    item.end = Math.max(pos, item.end - removed) + inserted;
                }
            }
        }
    }

    /**
     * Every caret move in the focused view: cancels the request in flight (an answer for the old caret is of no
     * use), and once the move has settled shows what of the kept suggestions still applies.
     */
    void caretMoved(CodeArea a) {
        cancelRequest();
        if (items == null || reapplyQueued) {
            return;
        }
        reapplyQueued = true;
        Platform.runLater(() -> {
            reapplyQueued = false;
            if (items == null || itemsArea != a || !a.isFocused() || owner.ghostVisible()) {
                return;
            }
            if (!canAsk(a)) {
                dismiss();
                return;
            }
            List<Item> list = items;
            // The shown one first, then any other that still applies (one the typing has made the only match).
            if (list != null && plan(a, list.get(index)) == null) {
                for (int i = 0; i < list.size(); i++) {
                    if (plan(a, list.get(i)) != null) {
                        index = i;
                        break;
                    }
                }
            }
            if (list != null && plan(a, list.get(index)) != null) {
                draw(a);
            } else {
                items = null;
            }
        });
    }

    /** Vim's normal mode came on: no ghost there. */
    void modeChanged(CodeArea a) {
        if (a.getPseudoClassStates().contains(VIM_NORMAL)) {
            dismiss();
        }
    }

    /** Escape, Cancel, focus lost, the feature off: the ghost goes and the suggestions are forgotten. */
    void dismiss() {
        cancelRequest();
        items = null;
        itemsArea = null;
        if (owner.ghostInline) {
            owner.hideGhost();
        }
    }

    // --- accepting ------------------------------------------------------------------------------------------------

    /** Tab: the whole suggestion replaces its range, as a snippet when it is one; then its command runs. */
    void accept() {
        CodeArea a = itemsArea;
        List<Item> list = items;
        if (a == null || list == null) {
            return;
        }
        Item item = list.get(index);
        if (plan(a, item) == null) {
            dismiss();
            return;
        }
        dismiss();
        InlineSuggestion s = item.suggestion;
        Runnable endUndo = host.beginCompletionUndo();
        try {
            if (s.snippet()) {
                host.startSnippet(a, new Snippet("", "", s.insertText(), null, ""), item.anchor, item.end, false);
            } else {
                a.replaceText(item.anchor, item.end, s.insertText());
            }
        } finally {
            endUndo.run();
        }
        owner.suppressCompletionAt(host.docVersion()); // the accept's own edit opens no completion list
        a.requestFocus();
        Runnable after = s.onAccept();
        if (after != null) {
            after.run();
        }
    }

    /** Accept-word: the next word of the ghost is typed in; the rest keeps showing. */
    void acceptWord() {
        CodeArea a = itemsArea;
        List<Item> list = items;
        if (a == null || list == null) {
            return;
        }
        InlineSuggestion.Ghost ghost = plan(a, list.get(index));
        if (ghost == null) {
            dismiss();
            return;
        }
        String word = InlineSuggestion.nextWord(ghost.text());
        if (word.isEmpty()) {
            return;
        }
        if (word.length() >= ghost.text().length()) {
            accept(); // the last word: the whole suggestion, so its range and command apply
            return;
        }
        a.insertText(a.getCaretPosition(), word);
        owner.suppressCompletionAt(host.docVersion());
    }

    /** Alt+] / Alt+[: the next or previous suggestion of the answer, wrapping. */
    void cycle(int step) {
        CodeArea a = itemsArea;
        List<Item> list = items;
        if (a == null || list == null || list.size() < 2) {
            return;
        }
        int n = list.size();
        for (int tried = 1; tried < n; tried++) {
            int next = Math.floorMod(index + step * tried, n);
            if (plan(a, list.get(next)) != null) {
                index = next;
                draw(a);
                return;
            }
        }
    }

    /** The completion-list row as {@code selectedCompletionInfo}: what accepting it would replace, and with what. */
    static InlineSuggestion.@Nullable Selected selected(
            Completion c, int[] start, int[] end, Completion.@Nullable ReplaceRange server) {
        if (server != null) {
            int[] s = {server.line(), server.character()};
            int[] e = server.hasEnd() ? new int[] {server.endLine(), server.endCharacter()} : end;
            return new InlineSuggestion.Selected(new InlineSuggestion.Range(s[0], s[1], e[0], e[1]), c.insert());
        }
        return new InlineSuggestion.Selected(
                new InlineSuggestion.Range(start[0], start[1], end[0], end[1]), c.insert());
    }
}
