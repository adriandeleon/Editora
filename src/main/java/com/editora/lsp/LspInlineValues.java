package com.editora.lsp;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import javafx.application.Platform;

import org.eclipse.lsp4j.InlineValue;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.jspecify.annotations.Nullable;

/**
 * The debugger's inline values as a language server computes them ({@code textDocument/inlineValue}, LSP 3.17), for
 * {@link LspManager}: asked for while a debug session is paused, mapped to neutral {@link Span}s and delivered on the
 * FX thread. Where a server offers it, it knows which names are variables of the stopped function, which Editora's
 * own text guess ({@code InlineValueScope}) cannot always tell.
 */
public final class LspInlineValues {

    /** The most values taken from one answer; the rest are dropped (the overlay shows a few per line anyway). */
    public static final int MAX_VALUES = 200;

    /** What a server asks the client to show. */
    public enum Kind {
        /** {@code InlineValueText}: shown as it is. */
        TEXT,
        /** {@code InlineValueVariableLookup}: the variable's value, looked up in the frame's scopes. */
        LOOKUP,
        /** {@code InlineValueEvaluatableExpression}: the expression's value, evaluated in the frame. */
        EXPRESSION
    }

    /**
     * One inline value: where it is (0-based, end exclusive), and its text ({@link Kind#TEXT}), variable name
     * ({@link Kind#LOOKUP}) or expression ({@link Kind#EXPRESSION}) — null for the last two when it is the document's
     * text over the range.
     */
    public record Span(
            Kind kind,
            int line,
            int startColumn,
            int endLine,
            int endColumn,
            @Nullable String text,
            boolean caseSensitive) {}

    private final LspManager m;

    LspInlineValues(LspManager m) {
        this.m = m;
    }

    /** True if {@code file}'s server is ready and offers {@code inlineValueProvider}. */
    boolean supports(Path file) {
        LanguageServerSession s = m.sessionFor(file);
        return s != null && provider(s.capabilities());
    }

    /** Pure: whether a server's capabilities include {@code inlineValueProvider} (null-safe, either form). */
    static boolean provider(org.eclipse.lsp4j.@Nullable ServerCapabilities caps) {
        if (caps == null) {
            return false;
        }
        var p = caps.getInlineValueProvider();
        return p != null && (p.isRight() || Boolean.TRUE.equals(p.getLeft()));
    }

    /**
     * Asks {@code file}'s server for the inline values on lines {@code [startLine..endLine]} of a document of
     * {@code lineCount} lines whose last is {@code lastLineLength} long, for debug frame {@code frameId} stopped at
     * {@code stoppedLine}:{@code stoppedColumn} (0-based). {@code cb} runs on the FX thread with the mapped spans, or
     * null when there is no server, it answered null or the request failed. The returned future cancels the request
     * ({@code $/cancelRequest}); {@code cb} is then not called.
     */
    CompletableFuture<?> request(
            Path file,
            int startLine,
            int endLine,
            int lineCount,
            int lastLineLength,
            int frameId,
            int stoppedLine,
            int stoppedColumn,
            Consumer<@Nullable List<Span>> cb) {
        LanguageServerSession s = m.sessionFor(file);
        if (s == null) {
            Platform.runLater(() -> cb.accept(null));
            return CompletableFuture.completedFuture(null);
        }
        Range range = LspInlineHints.inclusiveLineRange(startLine, endLine, lineCount, lastLineLength);
        Position stop = new Position(Math.max(0, stoppedLine), Math.max(0, stoppedColumn));
        CompletableFuture<@Nullable List<InlineValue>> request =
                s.inlineValue(LspManager.uri(file), range, frameId, new Range(stop, stop));
        request.whenComplete((values, error) -> {
            if (request.isCancelled()) {
                return;
            }
            @Nullable List<Span> out = error != null || values == null ? null : spans(values, MAX_VALUES);
            Platform.runLater(() -> cb.accept(out));
        });
        return request;
    }

    /** Pure: the server's values as spans, in its order, at most {@code max}; malformed ones are skipped. */
    static List<Span> spans(List<InlineValue> values, int max) {
        List<Span> out = new ArrayList<>();
        for (InlineValue v : values) {
            if (out.size() == max) {
                break;
            }
            Span span = span(v);
            if (span != null) {
                out.add(span);
            }
        }
        return out;
    }

    private static @Nullable Span span(@Nullable InlineValue v) {
        if (v == null) {
            return null;
        }
        if (v.isInlineValueText()) {
            var t = v.getInlineValueText();
            return t == null || t.getText() == null || t.getText().isBlank()
                    ? null
                    : at(Kind.TEXT, t.getRange(), t.getText(), true);
        }
        if (v.isInlineValueVariableLookup()) {
            var l = v.getInlineValueVariableLookup();
            return l == null
                    ? null
                    : at(Kind.LOOKUP, l.getRange(), blankToNull(l.getVariableName()), l.isCaseSensitiveLookup());
        }
        if (v.isInlineValueEvaluatableExpression()) {
            var e = v.getInlineValueEvaluatableExpression();
            return e == null ? null : at(Kind.EXPRESSION, e.getRange(), blankToNull(e.getExpression()), true);
        }
        return null;
    }

    private static @Nullable Span at(Kind kind, @Nullable Range range, @Nullable String text, boolean caseSensitive) {
        if (range == null || range.getStart() == null || range.getEnd() == null) {
            return null;
        }
        Position s = range.getStart();
        Position e = range.getEnd();
        if (s.getLine() < 0 || s.getCharacter() < 0 || e.getLine() < s.getLine()) {
            return null;
        }
        return new Span(kind, s.getLine(), s.getCharacter(), e.getLine(), e.getCharacter(), text, caseSensitive);
    }

    private static @Nullable String blankToNull(@Nullable String s) {
        return s == null || s.isBlank() ? null : s;
    }
}
