package com.editora.lsp;

import java.util.ArrayList;
import java.util.List;

import com.editora.completion.InlineSuggestion;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.eclipse.lsp4j.Command;
import org.eclipse.lsp4j.InlineCompletionContext;
import org.eclipse.lsp4j.InlineCompletionItem;
import org.eclipse.lsp4j.InlineCompletionList;
import org.eclipse.lsp4j.InlineCompletionParams;
import org.eclipse.lsp4j.InlineCompletionTriggerKind;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.SelectedCompletionInfo;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.StringValue;
import org.eclipse.lsp4j.TextDocumentIdentifier;
import org.eclipse.lsp4j.jsonrpc.json.MessageJsonHandler;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.eclipse.lsp4j.jsonrpc.messages.RequestMessage;
import org.eclipse.lsp4j.jsonrpc.messages.ResponseMessage;
import org.eclipse.lsp4j.jsonrpc.services.ServiceEndpoints;
import org.eclipse.lsp4j.services.LanguageServer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code textDocument/inlineCompletion} (LSP 3.18): the answer mapped to the editor's suggestions, and lsp4j's JSON for
 * the request, the answer and the capabilities held to the specification's shapes, field by field.
 */
class InlineCompletionMapperTest {

    private static Range range(int line, int from, int to) {
        return new Range(new Position(line, from), new Position(line, to));
    }

    @Test
    void anArrayAndAListAnswerAlike() {
        var item = new InlineCompletionItem(Either.forLeft("println()"));
        assertEquals(
                List.of("println()"),
                InlineCompletionMapper.map(Either.forLeft(List.of(item)), c -> null).stream()
                        .map(InlineSuggestion::insertText)
                        .toList());
        assertEquals(
                List.of("println()"),
                InlineCompletionMapper.map(Either.forRight(new InlineCompletionList(List.of(item))), c -> null).stream()
                        .map(InlineSuggestion::insertText)
                        .toList());
        assertEquals(List.of(), InlineCompletionMapper.map(null, c -> null), "null: none");
        assertEquals(List.of(), InlineCompletionMapper.map(Either.forRight(new InlineCompletionList()), c -> null));
    }

    @Test
    void eachFieldIsCarried() {
        var item = new InlineCompletionItem();
        item.setInsertText(new StringValue("snippet", "foo(${1:x})"));
        item.setFilterText("foo");
        item.setRange(range(3, 4, 9));
        var command = new Command("Accepted", "github.copilot.didAcceptCompletionItem");
        item.setCommand(command);
        List<Command> ran = new ArrayList<>();
        var mapped = InlineCompletionMapper.map(Either.forLeft(List.of(item)), c -> () -> ran.add(c));
        assertEquals(1, mapped.size());
        InlineSuggestion s = mapped.get(0);
        assertEquals("foo(${1:x})", s.insertText());
        assertTrue(s.snippet());
        assertEquals("foo", s.filterText());
        assertEquals(new InlineSuggestion.Range(3, 4, 3, 9), s.range());
        assertNotNull(s.onAccept());
        s.onAccept().run();
        assertEquals(List.of(command), ran);
    }

    @Test
    void anUnknownStringValueKindIsPlainTextAndABrokenItemIsDroppedAlone() {
        var other = new InlineCompletionItem();
        other.setInsertText(new StringValue("markdown", "a $1"));
        var noText = new InlineCompletionItem();
        var backwards = new InlineCompletionItem(Either.forLeft("x"));
        backwards.setRange(range(2, 5, 1));
        var mapped = InlineCompletionMapper.map(
                Either.forLeft(java.util.Arrays.asList(other, noText, null, backwards)), c -> null);
        assertEquals(1, mapped.size());
        assertFalse(mapped.get(0).snippet());
        assertNull(mapped.get(0).range());
        assertNull(mapped.get(0).onAccept(), "no command: nothing runs");
    }

    // --- the wire, as the specification spells it ------------------------------------------------------------------

    private static final MessageJsonHandler JSON =
            new MessageJsonHandler(ServiceEndpoints.getSupportedMethods(LanguageServer.class));

    @Test
    void theRequestIsTheSpecificationsShape() {
        var context = new InlineCompletionContext(
                InlineCompletionTriggerKind.Automatic, new SelectedCompletionInfo(range(1, 4, 7), "println"));
        var params =
                new InlineCompletionParams(new TextDocumentIdentifier("file:///w/A.java"), new Position(1, 7), context);
        var message = new RequestMessage();
        message.setId(7);
        message.setMethod("textDocument/inlineCompletion");
        message.setParams(params);
        JsonObject json = JsonParser.parseString(JSON.serialize(message)).getAsJsonObject();
        JsonObject p = json.getAsJsonObject("params");
        assertEquals(
                "file:///w/A.java", p.getAsJsonObject("textDocument").get("uri").getAsString());
        assertEquals(1, p.getAsJsonObject("position").get("line").getAsInt());
        assertEquals(7, p.getAsJsonObject("position").get("character").getAsInt());
        JsonObject c = p.getAsJsonObject("context");
        assertEquals(2, c.get("triggerKind").getAsInt(), "Automatic = 2");
        JsonObject selected = c.getAsJsonObject("selectedCompletionInfo");
        assertEquals("println", selected.get("text").getAsString());
        assertEquals(
                4,
                selected.getAsJsonObject("range")
                        .getAsJsonObject("start")
                        .get("character")
                        .getAsInt());
        assertEquals(1, InlineCompletionTriggerKind.Invoked.getValue(), "Invoked = 1");
        assertEquals(
                java.util.Set.of("textDocument", "position", "context"),
                p.keySet(),
                "no other fields (workDoneToken only when set)");
    }

    @Test
    void bothAnswerShapesAndBothInsertTextShapesAreRead() {
        String array = "{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":[{\"insertText\":\"a()\"},"
                + "{\"insertText\":{\"kind\":\"snippet\",\"value\":\"b(${1:x})\"},\"filterText\":\"b\","
                + "\"range\":{\"start\":{\"line\":0,\"character\":1},\"end\":{\"line\":0,\"character\":2}},"
                + "\"command\":{\"title\":\"t\",\"command\":\"c.accepted\",\"arguments\":[1]}}]}";
        String list = "{\"jsonrpc\":\"2.0\",\"id\":2,\"result\":{\"items\":[{\"insertText\":\"z\"}]}}";
        String none = "{\"jsonrpc\":\"2.0\",\"id\":3,\"result\":null}";
        List<InlineSuggestion> fromArray = InlineCompletionMapper.map(answer(array, "1"), c -> () -> {});
        assertEquals(2, fromArray.size());
        assertEquals("a()", fromArray.get(0).insertText());
        assertFalse(fromArray.get(0).snippet());
        assertEquals("b(${1:x})", fromArray.get(1).insertText());
        assertTrue(fromArray.get(1).snippet());
        assertEquals("b", fromArray.get(1).filterText());
        assertEquals(new InlineSuggestion.Range(0, 1, 0, 2), fromArray.get(1).range());
        assertNotNull(fromArray.get(1).onAccept());
        assertEquals(
                List.of("z"),
                InlineCompletionMapper.map(answer(list, "2"), c -> null).stream()
                        .map(InlineSuggestion::insertText)
                        .toList());
        assertEquals(List.of(), InlineCompletionMapper.map(answer(none, "3"), c -> null));
    }

    @SuppressWarnings("unchecked")
    private static Either<List<InlineCompletionItem>, InlineCompletionList> answer(String json, String id) {
        // The response type comes from the method of the request it answers, as on the wire.
        var handler = new MessageJsonHandler(ServiceEndpoints.getSupportedMethods(LanguageServer.class));
        handler.setMethodProvider(requestId -> requestId.equals(id) ? "textDocument/inlineCompletion" : null);
        var message = (ResponseMessage) handler.parseMessage(json);
        return (Either<List<InlineCompletionItem>, InlineCompletionList>) message.getResult();
    }

    @Test
    void theClientDeclaresItAndAServerOffersItEitherWay() {
        var declared =
                LanguageServerSession.clientCapabilities().getTextDocument().getInlineCompletion();
        assertNotNull(declared, "declared");
        assertTrue(declared.getDynamicRegistration(), "a server may register it later");
        JsonObject caps = JsonParser.parseString(JSON.getGson().toJson(LanguageServerSession.clientCapabilities()))
                .getAsJsonObject();
        assertTrue(caps.getAsJsonObject("textDocument")
                .getAsJsonObject("inlineCompletion")
                .get("dynamicRegistration")
                .getAsBoolean());

        ServerCapabilities bool =
                JSON.getGson().fromJson("{\"inlineCompletionProvider\":true}", ServerCapabilities.class);
        ServerCapabilities options = JSON.getGson()
                .fromJson("{\"inlineCompletionProvider\":{\"workDoneProgress\":false}}", ServerCapabilities.class);
        ServerCapabilities off =
                JSON.getGson().fromJson("{\"inlineCompletionProvider\":false}", ServerCapabilities.class);
        assertTrue(LspAssists.inlineCompletionProvider(bool));
        assertTrue(LspAssists.inlineCompletionProvider(options));
        assertFalse(LspAssists.inlineCompletionProvider(off));
        assertFalse(LspAssists.inlineCompletionProvider(new ServerCapabilities()));
        assertFalse(LspAssists.inlineCompletionProvider(null));
    }
}
