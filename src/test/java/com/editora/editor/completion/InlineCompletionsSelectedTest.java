package com.editora.editor.completion;

import com.editora.completion.Completion;
import com.editora.completion.InlineSuggestion;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The completion-list row as an inline-completion request's {@code selectedCompletionInfo}. */
class InlineCompletionsSelectedTest {

    private static final int[] START = {2, 8};
    private static final int[] END = {2, 11};

    @Test
    void withoutAServerRangeTheTypedWordIsReplaced() {
        var row = Completion.lsp("System", "System", "class");
        assertEquals(
                new InlineSuggestion.Selected(new InlineSuggestion.Range(2, 8, 2, 11), "System"),
                InlineCompletions.selected(row, START, END, null));
    }

    @Test
    void theServersRangeWinsAndItsEndDefaultsToTheCaret() {
        var row = Completion.lsp("out", "out", "field");
        assertEquals(
                new InlineSuggestion.Selected(new InlineSuggestion.Range(2, 4, 2, 9), "out"),
                InlineCompletions.selected(row, START, END, new Completion.ReplaceRange(2, 4, 2, 9)));
        assertEquals(
                new InlineSuggestion.Selected(new InlineSuggestion.Range(2, 4, 2, 11), "out"),
                InlineCompletions.selected(row, START, END, Completion.ReplaceRange.startingAt(2, 4)));
    }
}
