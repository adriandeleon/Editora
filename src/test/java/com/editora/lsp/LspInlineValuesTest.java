package com.editora.lsp;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.eclipse.lsp4j.InlineValue;
import org.eclipse.lsp4j.InlineValueEvaluatableExpression;
import org.eclipse.lsp4j.InlineValueRegistrationOptions;
import org.eclipse.lsp4j.InlineValueText;
import org.eclipse.lsp4j.InlineValueVariableLookup;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.jsonrpc.ResponseErrorException;
import org.eclipse.lsp4j.jsonrpc.messages.ResponseError;
import org.eclipse.lsp4j.jsonrpc.messages.ResponseErrorCode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** LSP {@code textDocument/inlineValue}: what is asked, and how the three kinds of answer map to neutral spans. */
class LspInlineValuesTest {

    private static Range range(int line, int from, int to) {
        return new Range(new Position(line, from), new Position(line, to));
    }

    @Test
    void theProviderIsReadInEitherForm() {
        assertFalse(LspInlineValues.provider(null));
        var caps = new ServerCapabilities();
        assertFalse(LspInlineValues.provider(caps));
        caps.setInlineValueProvider(false);
        assertFalse(LspInlineValues.provider(caps));
        caps.setInlineValueProvider(true);
        assertTrue(LspInlineValues.provider(caps));
        caps.setInlineValueProvider(new InlineValueRegistrationOptions());
        assertTrue(LspInlineValues.provider(caps));
    }

    @Test
    void eachKindMapsToItsSpan() {
        List<LspInlineValues.Span> spans = LspInlineValues.spans(
                List.of(
                        new InlineValue(new InlineValueText(range(1, 0, 4), "n = 3")),
                        new InlineValue(new InlineValueVariableLookup(range(2, 4, 9), false, "Count")),
                        new InlineValue(new InlineValueVariableLookup(range(2, 12, 15), true)),
                        new InlineValue(new InlineValueEvaluatableExpression(range(3, 4, 13), "a.b")),
                        new InlineValue(new InlineValueEvaluatableExpression(range(4, 4, 13)))),
                100);
        assertEquals(
                List.of(
                        new LspInlineValues.Span(LspInlineValues.Kind.TEXT, 1, 0, 1, 4, "n = 3", true),
                        new LspInlineValues.Span(LspInlineValues.Kind.LOOKUP, 2, 4, 2, 9, "Count", false),
                        new LspInlineValues.Span(LspInlineValues.Kind.LOOKUP, 2, 12, 2, 15, null, true),
                        new LspInlineValues.Span(LspInlineValues.Kind.EXPRESSION, 3, 4, 3, 13, "a.b", true),
                        new LspInlineValues.Span(LspInlineValues.Kind.EXPRESSION, 4, 4, 4, 13, null, true)),
                spans);
    }

    @Test
    void malformedValuesAreSkippedAndTheCountIsBounded() {
        List<InlineValue> values = new ArrayList<>();
        var noRange = new InlineValueText(); // as a careless server's JSON decodes: no range
        noRange.setText("no range");
        values.add(new InlineValue(noRange));
        values.add(new InlineValue(new InlineValueText(range(0, 0, 1), " ")));
        values.add(new InlineValue(
                new InlineValueVariableLookup(new Range(new Position(5, 0), new Position(4, 0)), true, "backwards")));
        for (int i = 0; i < 10; i++) {
            values.add(new InlineValue(new InlineValueText(range(i, 0, 1), "v" + i)));
        }
        List<LspInlineValues.Span> spans = LspInlineValues.spans(values, 4);
        assertEquals(4, spans.size());
        assertEquals("v0", spans.get(0).text());
    }

    // --- the request on the wire -------------------------------------------------------------------------------

    private FakeLanguageServer fake;

    private LanguageServerSession session() {
        fake = new FakeLanguageServer();
        var spec = new LspServerRegistry.ServerSpec("python", List.of("pyright"), List.of("pyproject.toml"));
        var s = new LanguageServerSession(spec, Path.of("/tmp"), d -> {}, (t, m) -> {}, null);
        var caps = new ServerCapabilities();
        caps.setInlineValueProvider(true);
        s.attachForTest(fake, caps);
        return s;
    }

    @Test
    void theRequestCarriesTheFrameAndWhereItStopped() throws Exception {
        var s = session();
        fake.inlineValueResponse = List.of(new InlineValue(new InlineValueText(range(2, 0, 1), "x")));
        var answer = s.inlineValue("file:///tmp/a.py", range(0, 0, 9), 7, range(2, 4, 4))
                .get(5, TimeUnit.SECONDS);
        assertEquals(1, answer.size());
        var params = fake.inlineValues.get(0);
        assertEquals("file:///tmp/a.py", params.getTextDocument().getUri());
        assertEquals(range(0, 0, 9), params.getRange());
        assertEquals(7, params.getContext().getFrameId());
        assertEquals(range(2, 4, 4), params.getContext().getStoppedLocation());
    }

    @Test
    void aNullAnswerOrAnErrorIsNullSoTheGuessStays() throws Exception {
        var s = session();
        fake.inlineValueResponse = null;
        assertNull(s.inlineValue("file:///tmp/a.py", range(0, 0, 9), 1, range(0, 0, 0))
                .get(5, TimeUnit.SECONDS));
        fake.inlineValueHandler = p -> CompletableFuture.failedFuture(
                new ResponseErrorException(new ResponseError(ResponseErrorCode.InternalError, "no", null)));
        assertNull(s.inlineValue("file:///tmp/a.py", range(0, 0, 9), 1, range(0, 0, 0))
                .get(5, TimeUnit.SECONDS));
    }

    @Test
    void cancellingTheAnswerCancelsTheRequest() {
        var s = session();
        CompletableFuture<List<InlineValue>> open = new CompletableFuture<>();
        fake.inlineValueHandler = p -> open;
        var answer = s.inlineValue("file:///tmp/a.py", range(0, 0, 9), 1, range(0, 0, 0));
        answer.cancel(true);
        assertTrue(open.isCancelled(), "the server is told to stop ($/cancelRequest)");
    }

    @Test
    void aRefreshIsPassedOnAsItsOwnKind() {
        var s = session();
        List<String> kinds = new ArrayList<>();
        s.setOnRefresh(kinds::add);
        s.refreshInlineValues();
        assertEquals(List.of("inlineValues"), kinds);
    }
}
