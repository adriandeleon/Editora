package com.editora.pdf;

import java.util.Collection;

import com.editora.editor.highlight.GrammarRegistry;
import com.editora.editor.highlight.TextMateHighlighter;
import org.eclipse.tm4e.core.grammar.IGrammar;
import org.fxmisc.richtext.model.StyleSpans;
import org.jspecify.annotations.Nullable;

/** The highlighting of part of a file, for printing or exporting an excerpt of it in colour. */
public final class HighlightedExcerpt {

    private HighlightedExcerpt() {}

    /**
     * The highlight spans of {@code text[start, end)}, cut from the spans of the whole text; null when
     * {@code fileName} is null (no highlighting asked for) or has no grammar.
     */
    public static @Nullable StyleSpans<Collection<String>> spans(
            String text, int start, int end, @Nullable String fileName) {
        IGrammar grammar = fileName == null ? null : GrammarRegistry.shared().forFileName(fileName);
        if (grammar == null || end <= start) {
            return null;
        }
        StyleSpans<Collection<String>> all = TextMateHighlighter.compute(text, grammar);
        return all == null || all.length() < end ? null : all.subView(start, end);
    }
}
