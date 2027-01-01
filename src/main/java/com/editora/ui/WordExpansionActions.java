package com.editora.ui;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import com.editora.editops.IdentifierChars;
import com.editora.editops.Indenter;
import com.editora.editops.WordExpansion;
import com.editora.editor.EditorBuffer;
import com.editora.perf.OffFx;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Complete Word from Open Files: completes the word before the caret with one that is already in the file or in
 * another open one. Pressed again at once, it puts the next word there instead, and after the last one what was typed.
 * The text is searched off the FX thread (PERF-01, Pauta 6.2.0).
 */
final class WordExpansionActions {

    /** {@link com.editora.perf.BlockingSites} name of the search for words. */
    static final String SITE = "WordExpansionActions.words";

    /** Other files are read for words up to this many characters in all. */
    static final int MAX_OTHER_TEXT = 4_000_000;

    private final Supplier<@Nullable EditorBuffer> editable;
    private final Consumer<Consumer<EditorBuffer>> buffers;
    private final Consumer<String> status;

    /** The words offered now and the one in the text; null when the next press starts afresh. */
    private @Nullable Offer offer;
    /** The search whose answer is waited for; presses made meanwhile are counted in it. */
    private @Nullable Search search;

    WordExpansionActions(
            Supplier<@Nullable EditorBuffer> editable,
            Consumer<Consumer<EditorBuffer>> buffers,
            Consumer<String> status) {
        this.editable = editable;
        this.buffers = buffers;
        this.status = status;
    }

    /** Where a command left the text: it goes on only from exactly there. */
    private record Place(WeakReference<EditorBuffer> buffer, long version, int caret) {
        static Place of(EditorBuffer b) {
            return new Place(
                    new WeakReference<>(b), b.docVersion(), b.getFocusedArea().getCaretPosition());
        }

        boolean isNow(EditorBuffer b) {
            return buffer.get() == b
                    && version == b.docVersion()
                    && caret == b.getFocusedArea().getCaretPosition();
        }
    }

    /** {@code words}, the typed one first; {@code index} is the one in the text. */
    private record Offer(List<String> words, int index, Place place) {}

    private static final class Search {
        final Place place;
        int presses = 1;

        Search(Place place) {
            this.place = place;
        }
    }

    void completeWord() {
        EditorBuffer b = editable.get();
        if (b == null) {
            return;
        }
        Search running = search;
        if (running != null && running.place.isNow(b)) {
            running.presses++;
            return;
        }
        Offer now = offer;
        if (now != null && now.place().isNow(b)) {
            show(b, now.words(), (now.index() + 1) % now.words().size(), now.index());
            return;
        }
        start(b);
    }

    private void start(EditorBuffer b) {
        offer = null;
        String text = b.getContent();
        int caret = b.getFocusedArea().getCaretPosition();
        boolean dollar = IdentifierChars.dollarIdentifiers(b.getLanguage());
        int start = WordExpansion.prefixStart(text, caret, dollar);
        if (start == caret || b.getFocusedArea().getSelection().getLength() > 0) {
            status.accept(tr("status.completeWord.noWord"));
            return;
        }
        List<String> others = otherTexts(b);
        Search asked = new Search(Place.of(b));
        search = asked;
        OffFx.then(SITE, () -> WordExpansion.candidates(text, start, caret, dollar, others), answer -> {
            if (search != asked) {
                return; // a newer one was started elsewhere
            }
            search = null;
            if (b.isDisposed() || !asked.place.isNow(b)) {
                return;
            }
            String typed = text.substring(start, caret);
            List<String> found = answer.value();
            if (found == null || found.isEmpty()) {
                status.accept(tr("status.completeWord.none", typed));
                return;
            }
            List<String> words = new ArrayList<>(found.size() + 1);
            words.add(typed);
            words.addAll(found);
            show(b, words, asked.presses % words.size(), 0);
        });
    }

    private List<String> otherTexts(EditorBuffer b) {
        List<String> others = new ArrayList<>();
        int[] room = {MAX_OTHER_TEXT};
        buffers.accept(other -> {
            int length = other == b ? Integer.MAX_VALUE : other.getArea().getLength();
            if (length <= room[0]) {
                room[0] -= length;
                others.add(other.getContent());
            }
        });
        return others;
    }

    /** Puts word {@code index} in place of word {@code shown}, at every caret that has that one before it. */
    private void show(EditorBuffer b, List<String> words, int index, int shown) {
        String old = words.get(shown);
        String word = words.get(index);
        if (index != shown) {
            b.atEachCaret((text, s, e) -> {
                int from = s - old.length();
                if (s != e || from < 0 || !text.startsWith(old, from)) {
                    return new Indenter.TabEdit(s, s, "", s, e);
                }
                int caret = from + word.length();
                return new Indenter.TabEdit(from, s, word, caret, caret);
            });
        }
        offer = new Offer(words, index, Place.of(b));
        status.accept(
                index == 0
                        ? tr("status.completeWord.typed", words.size() - 1)
                        : tr("status.completeWord.shown", index, words.size() - 1));
    }
}
