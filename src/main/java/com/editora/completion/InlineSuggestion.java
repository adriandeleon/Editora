package com.editora.completion;

import java.util.List;
import java.util.function.Consumer;

import com.editora.snippet.SnippetParser;
import org.jspecify.annotations.Nullable;

/**
 * One ghost-text suggestion a language server offered at the caret ({@code textDocument/inlineCompletion}, LSP 3.18),
 * kept free of lsp4j: the text to insert (a snippet when {@code snippet}), the range it replaces (null: the caret),
 * the text that decides whether it still applies ({@code filterText}, null: the insert text), and what runs once it
 * is accepted (the item's {@code command}, null for none).
 */
public record InlineSuggestion(
        String insertText,
        boolean snippet,
        @Nullable Range range,
        @Nullable String filterText,
        @Nullable Runnable onAccept) {

    /** A 0-based range in protocol units (lines, UTF-16 characters — a Java {@code char} each). */
    public record Range(int startLine, int startCharacter, int endLine, int endCharacter) {}

    /** The completion-list row selected while the list is open, as the request's {@code selectedCompletionInfo}. */
    public record Selected(Range range, String text) {}

    /** Asks the buffer's server; the answer arrives on the FX thread. The returned action cancels the request. */
    @FunctionalInterface
    public interface Source {
        Runnable request(
                int line,
                int character,
                boolean invoked,
                @Nullable Selected selected,
                Consumer<List<InlineSuggestion>> answer);
    }

    /** What the suggestion reads as on screen: a snippet's placeholders show their default text. Pure. */
    public String displayText() {
        if (!snippet) {
            return insertText;
        }
        try {
            return SnippetParser.parse(insertText, name -> null).text();
        } catch (RuntimeException e) {
            return insertText;
        }
    }

    /**
     * What the ghost shows after the caret, and how much of the line after the caret it hides: the part of the
     * suggestion the user has not typed yet. Null when the suggestion no longer applies or cannot be drawn.
     *
     * @param text the ghost text; a line break in it starts the lines drawn below the caret's
     * @param coveredChars how many characters after the caret the accept replaces (drawn over, so they are hidden)
     */
    public record Ghost(String text, int coveredChars) {}

    /**
     * Plans the ghost for a suggestion that replaces the text from its range's start (the anchor) to its end. Pure.
     *
     * @param display the suggestion as it reads ({@link #displayText()})
     * @param filterText the server's {@code filterText}, or null
     * @param typed the document from the anchor to the caret: what the user typed of the suggestion so far
     * @param covered the document from the caret to the range's end: what the accept replaces after the caret
     * @param afterEnd the rest of the line after the range's end: it stays, so it must be blank (the ghost is
     *     drawn after the caret and cannot push it along)
     */
    public static @Nullable Ghost plan(
            String display, @Nullable String filterText, String typed, String covered, String afterEnd) {
        if (!afterEnd.isBlank() || covered.indexOf('\n') >= 0) {
            return null;
        }
        String filter = filterText == null || filterText.isEmpty() ? display : filterText;
        if (!display.startsWith(typed) || !(filter.startsWith(typed) || typed.startsWith(filter))) {
            return null;
        }
        String rest = display.substring(typed.length());
        if (rest.isBlank()) {
            return null; // nothing left to suggest: typed through
        }
        int firstBreak = rest.indexOf('\n');
        String firstLine = firstBreak < 0 ? rest : rest.substring(0, firstBreak);
        String coveredKept = covered.strip();
        if (!coveredKept.isEmpty() && !firstLine.contains(coveredKept)) {
            // The text after the caret is replaced by a first line that does not even mention it: the server is
            // rewriting the line, which a ghost drawn after the caret cannot show honestly.
            return null;
        }
        return new Ghost(rest, covered.length());
    }

    /**
     * The next word of {@code ghost} for an accept-word: leading spaces, then an identifier or a run of other
     * non-space characters. A ghost that starts with a line break takes the break and the next line's indent. Pure.
     */
    public static String nextWord(String ghost) {
        int i = 0;
        int n = ghost.length();
        if (n == 0) {
            return "";
        }
        if (ghost.charAt(0) == '\n') {
            i = 1;
            while (i < n && (ghost.charAt(i) == ' ' || ghost.charAt(i) == '\t')) {
                i++;
            }
            return ghost.substring(0, i);
        }
        while (i < n && (ghost.charAt(i) == ' ' || ghost.charAt(i) == '\t')) {
            i++;
        }
        if (i < n && Character.isJavaIdentifierPart(ghost.charAt(i))) {
            while (i < n && Character.isJavaIdentifierPart(ghost.charAt(i))) {
                i++;
            }
        } else {
            while (i < n
                    && !Character.isWhitespace(ghost.charAt(i))
                    && !Character.isJavaIdentifierPart(ghost.charAt(i))) {
                i++;
            }
        }
        return ghost.substring(0, i);
    }
}
