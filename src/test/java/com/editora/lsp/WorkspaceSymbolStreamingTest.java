package com.editora.lsp;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonParser;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.ProgressParams;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.SymbolKind;
import org.eclipse.lsp4j.WorkspaceSymbol;
import org.eclipse.lsp4j.WorkspaceSymbolLocation;
import org.eclipse.lsp4j.WorkspaceSymbolOptions;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The pure halves of a streamed, lazily resolved Go to Symbol: reading a {@code workspace/symbol} partial result
 * the way LSP4J hands it over, telling a server that resolves symbols, and placing a resolved one.
 */
class WorkspaceSymbolStreamingTest {

    /** A {@code $/progress} as it comes off the wire, decoded the way LSP4J decodes every notification. */
    private static ProgressParams wire(String json) {
        return LanguageServerSession.LSP_GSON.fromJson(json, ProgressParams.class);
    }

    /** Pyright's batch shape (SymbolInformation), a URI-only WorkspaceSymbol, and what is neither. */
    @Test
    void aPartialResultReadsBothShapesAsLsp4jHandsItOver() {
        ProgressParams p = wire("{\"token\":\"editora/partial/1\",\"value\":["
                + "{\"name\":\"Item\",\"kind\":5,\"location\":{\"uri\":\"file:///p/shelf.py\","
                + "\"range\":{\"start\":{\"line\":15,\"character\":6},\"end\":{\"line\":15,\"character\":10}}}},"
                + "{\"name\":\"checkout\",\"kind\":12,\"containerName\":\"shelf\","
                + "\"location\":{\"uri\":\"file:///p/shelf.py\"},\"data\":{\"id\":7}},"
                + "{\"kind\":12,\"location\":{\"uri\":\"file:///p/x.py\"}},"
                + "42,"
                + "{\"name\":\"nowhere\",\"kind\":12}]}");
        assertTrue(p.getValue().isRight(), "a partial result is not a work-done notification");

        List<WorkspaceSymbol> batch =
                LanguageServerSession.partialSymbols(p.getValue().getRight());

        assertEquals(
                List.of("Item", "checkout"),
                batch.stream().map(WorkspaceSymbol::getName).toList());
        Location ranged = batch.get(0).getLocation().getLeft();
        assertEquals(new Position(15, 6), ranged.getRange().getStart());
        assertEquals("file:///p/shelf.py", batch.get(1).getLocation().getRight().getUri());
        assertEquals("shelf", batch.get(1).getContainerName());
        assertEquals(
                JsonParser.parseString("{\"id\":7}"),
                batch.get(1).getData(),
                "data is what the server needs back to resolve it");
    }

    @Test
    void aPartialResultThatIsNoArrayIsNothing() {
        assertEquals(List.of(), LanguageServerSession.partialSymbols(null));
        assertEquals(List.of(), LanguageServerSession.partialSymbols(JsonParser.parseString("{\"kind\":\"x\"}")));
        assertEquals(List.of(), LanguageServerSession.partialSymbols("text"));
    }

    @Test
    void aServerResolvesSymbolsOnlyWhenItsOptionsSaySo() {
        assertFalse(LanguageServerSession.workspaceSymbolResolveProvider(null));
        var caps = new ServerCapabilities();
        assertFalse(LanguageServerSession.workspaceSymbolResolveProvider(caps));
        caps.setWorkspaceSymbolProvider(true);
        assertFalse(LanguageServerSession.workspaceSymbolResolveProvider(caps), "plain true: no resolve");
        var options = new WorkspaceSymbolOptions();
        caps.setWorkspaceSymbolProvider(options);
        assertFalse(LanguageServerSession.workspaceSymbolResolveProvider(caps));
        options.setResolveProvider(true);
        assertTrue(LanguageServerSession.workspaceSymbolResolveProvider(caps));
    }

    @Test
    void aResolvedSymbolLandsAtItsRangeAndOneThatStaysRangeLessAtItsTop() {
        Path file = Path.of("/p/shelf.py").toAbsolutePath();
        var match = new LspManager.WorkspaceSymbolMatch("checkout", "shelf", "function", file, 0, 0, null, null);
        WireUris uris = WireUris.LOCAL;

        var ws = new WorkspaceSymbol(
                "checkout",
                SymbolKind.Function,
                Either.forLeft(
                        new Location(file.toUri().toString(), new Range(new Position(36, 4), new Position(36, 12)))));
        var resolved = LspDocumentSymbols.resolved(match, ws, uris);
        assertEquals(36, resolved.line());
        assertEquals(4, resolved.character());
        assertEquals(file, resolved.file());
        assertFalse(resolved.needsResolve());

        var stillUriOnly = new WorkspaceSymbol(
                "checkout",
                SymbolKind.Function,
                Either.forRight(new WorkspaceSymbolLocation(file.toUri().toString())));
        for (WorkspaceSymbol answer : new ArrayList<>(java.util.Arrays.asList(stillUriOnly, null))) {
            var top = LspDocumentSymbols.resolved(match, answer, uris);
            assertEquals(0, top.line(), "no range: the file still opens, at its top");
            assertFalse(top.needsResolve(), "asked once: not asked again");
            assertNull(top.unresolved());
        }
    }
}
