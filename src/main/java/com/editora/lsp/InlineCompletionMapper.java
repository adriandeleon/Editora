package com.editora.lsp;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import com.editora.completion.InlineSuggestion;
import org.eclipse.lsp4j.Command;
import org.eclipse.lsp4j.InlineCompletionItem;
import org.eclipse.lsp4j.InlineCompletionList;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.StringValue;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.jspecify.annotations.Nullable;

/**
 * Maps a {@code textDocument/inlineCompletion} answer (LSP 3.18) to the editor's {@link InlineSuggestion}s: the only
 * place that reads lsp4j's inline-completion types. An item without insert text, or with a malformed range, is
 * dropped on its own; the server's order is kept (the first is the one shown).
 */
final class InlineCompletionMapper {

    private InlineCompletionMapper() {}

    /** The {@code StringValue.kind} of a snippet insert text — the only kind the specification defines. */
    static final String SNIPPET_KIND = "snippet";

    /**
     * The suggestions in {@code answer} (an array or a list, or null for none), each item's {@code command} turned
     * into what runs after its accept by {@code onAccept} (which may answer null: nothing to run). Pure.
     */
    static List<InlineSuggestion> map(
            @Nullable Either<List<InlineCompletionItem>, InlineCompletionList> answer,
            Function<Command, @Nullable Runnable> onAccept) {
        if (answer == null) {
            return List.of();
        }
        List<InlineCompletionItem> items = answer.isLeft()
                ? answer.getLeft()
                : answer.getRight() == null ? null : answer.getRight().getItems();
        if (items == null) {
            return List.of();
        }
        List<InlineSuggestion> out = new ArrayList<>(items.size());
        for (InlineCompletionItem item : items) {
            InlineSuggestion mapped = item == null ? null : map(item, onAccept);
            if (mapped != null) {
                out.add(mapped);
            }
        }
        return out;
    }

    private static @Nullable InlineSuggestion map(
            InlineCompletionItem item, Function<Command, @Nullable Runnable> onAccept) {
        Either<String, StringValue> insert = item.getInsertText();
        if (insert == null) {
            return null;
        }
        String text;
        boolean snippet;
        if (insert.isLeft()) {
            text = insert.getLeft();
            snippet = false;
        } else {
            StringValue value = insert.getRight();
            if (value == null || value.getValue() == null) {
                return null;
            }
            text = value.getValue();
            // An unknown kind is read as plain text: its $ and } are then inserted as they are, never lost.
            snippet = SNIPPET_KIND.equals(value.getKind());
        }
        if (text == null) {
            return null;
        }
        InlineSuggestion.Range range = null;
        Range r = item.getRange();
        if (r != null) {
            if (r.getStart() == null || r.getEnd() == null) {
                return null;
            }
            range = new InlineSuggestion.Range(
                    r.getStart().getLine(),
                    r.getStart().getCharacter(),
                    r.getEnd().getLine(),
                    r.getEnd().getCharacter());
            if (range.startLine() < 0
                    || range.startCharacter() < 0
                    || range.endLine() < range.startLine()
                    || (range.endLine() == range.startLine() && range.endCharacter() < range.startCharacter())) {
                return null;
            }
        }
        Command command = item.getCommand();
        Runnable after = command == null || command.getCommand() == null ? null : onAccept.apply(command);
        return new InlineSuggestion(text, snippet, range, item.getFilterText(), after);
    }
}
