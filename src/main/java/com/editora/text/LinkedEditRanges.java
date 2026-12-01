package com.editora.text;

import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * A language server's {@code textDocument/linkedEditingRange} answer: the ranges that are edited together (an
 * opening and a closing tag's names), as 0-based LSP line/columns, and the server's optional {@code wordPattern}
 * (a JavaScript regular expression the ranges' text must keep matching for the link to hold). Neutral so
 * {@code editor} stays lsp4j-free (the {@link OccurrenceSpan} idiom).
 *
 * @param ranges      the linked ranges, at least two; never empty in a delivered answer ({@link #NONE} aside)
 * @param wordPattern the server's word pattern, or null when it sent none
 */
public record LinkedEditRanges(List<Span> ranges, @Nullable String wordPattern) {

    /** No linked ranges at the position: the server answered null, an error, or fewer than two ranges. */
    public static final LinkedEditRanges NONE = new LinkedEditRanges(List.of(), null);

    public LinkedEditRanges {
        ranges = List.copyOf(ranges);
    }

    /** Whether there is anything to link. */
    public boolean isEmpty() {
        return ranges.size() < 2;
    }

    /** One linked range, 0-based LSP line/columns, end exclusive. */
    public record Span(int startLine, int startCol, int endLine, int endCol) {}
}
