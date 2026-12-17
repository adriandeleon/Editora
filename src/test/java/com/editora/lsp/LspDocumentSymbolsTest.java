package com.editora.lsp;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.editora.text.ColorChoice;
import com.editora.text.ColorSwatch;
import com.editora.text.LspTextEdit;
import org.eclipse.lsp4j.Color;
import org.eclipse.lsp4j.ColorInformation;
import org.eclipse.lsp4j.ColorPresentation;
import org.eclipse.lsp4j.DocumentSymbolOptions;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.SelectionRangeRegistrationOptions;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.SymbolInformation;
import org.eclipse.lsp4j.SymbolKind;
import org.eclipse.lsp4j.TextEdit;
import org.eclipse.lsp4j.WorkspaceSymbol;
import org.eclipse.lsp4j.WorkspaceSymbolLocation;
import org.eclipse.lsp4j.WorkspaceSymbolOptions;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The pure halves of {@link LspDocumentSymbols}: what a server's capabilities offer, colour answers with parts left
 * out, both shapes of a {@code workspace/symbol} reply (a file, a JDK class, a document that is neither), and placing
 * a resolved symbol. No server runs: a session that was never started stands for the one that answered.
 */
class LspDocumentSymbolsTest {

    private static final Path FILE = Path.of("/p/src/Shelf.java").toAbsolutePath();
    private static final String URI = FILE.toUri().toString();

    /** A session that never starts: what the mapping reads of it is its URI mapping and capabilities (none). */
    private static LanguageServerSession session() {
        var spec = new LspServerRegistry.ServerSpec("java", List.of("jdtls"), List.of());
        return new LanguageServerSession(spec, Path.of("/p"), d -> {}, (type, message) -> {});
    }

    private static Range range(int line, int from, int to) {
        return new Range(new Position(line, from), new Position(line, to));
    }

    /** An lsp4j value as it comes off the wire, where a field the specification requires may be missing. */
    private static <T> T wire(String json, Class<T> type) {
        return LanguageServerSession.LSP_GSON.fromJson(json, type);
    }

    // --- capabilities ----------------------------------------------------------------------------------------

    @Test
    void theOutlineIsOfferedByOptionsOrByTrueButNotByFalse() {
        var caps = new ServerCapabilities();
        caps.setDocumentSymbolProvider(false);
        assertFalse(LspDocumentSymbols.documentSymbolProvider(caps));
        caps.setDocumentSymbolProvider(new DocumentSymbolOptions());
        assertTrue(LspDocumentSymbols.documentSymbolProvider(caps), "the options form offers it");
    }

    @Test
    void selectionAndFoldingRangesNeedCapabilities() {
        assertFalse(LspDocumentSymbols.selectionRangeProvider(null));
        assertFalse(LspDocumentSymbols.foldingRangeProvider(null));
        assertFalse(LspDocumentSymbols.workspaceSymbolProvider(null));
        var caps = new ServerCapabilities();
        assertFalse(LspDocumentSymbols.selectionRangeProvider(caps));
        caps.setSelectionRangeProvider(new SelectionRangeRegistrationOptions());
        assertTrue(LspDocumentSymbols.selectionRangeProvider(caps));
        caps.setWorkspaceSymbolProvider(new WorkspaceSymbolOptions());
        assertTrue(LspDocumentSymbols.workspaceSymbolProvider(caps));
    }

    // --- colours ---------------------------------------------------------------------------------------------

    @Test
    void aPresentationWithAnUnplaceableEditWritesItsLabelOverTheLiteral() {
        ColorSwatch literal = new ColorSwatch(2, 4, 1, 0, 0, 1, 2, 11);
        TextEdit noRange = wire("{\"newText\":\"red\"}", TextEdit.class);
        TextEdit noStart =
                wire("{\"range\":{\"end\":{\"line\":2,\"character\":11}},\"newText\":\"x\"}", TextEdit.class);
        TextEdit noEnd = wire("{\"range\":{\"start\":{\"line\":2,\"character\":4}},\"newText\":\"y\"}", TextEdit.class);
        TextEdit noText = wire("{\"range\":" + rangeJson(0, 0, 0) + "}", TextEdit.class);
        TextEdit placed = new TextEdit(range(2, 4, 11), "rgb(255, 0, 0)");

        var labelOnly = new ColorPresentation("red");
        labelOnly.setTextEdit(noRange);
        labelOnly.setAdditionalTextEdits(List.of(noStart, noEnd, noText));
        var empty = new ColorPresentation("");
        var withEdit = new ColorPresentation("rgb(255, 0, 0)");
        withEdit.setTextEdit(placed);
        var noLabel = wire("{}", ColorPresentation.class);

        List<ColorChoice> got = LspDocumentSymbols.choices(Arrays.asList(labelOnly, empty, noLabel, withEdit), literal);

        assertEquals(2, got.size(), "a presentation without a label is no choice");
        assertEquals(
                List.of(new LspTextEdit(2, 4, 2, 11, "red"), new LspTextEdit(0, 0, 0, 0, "")),
                got.get(0).edits(),
                "the label over the literal; of the extras only the one with a whole range, its missing text empty");
        assertEquals(
                List.of(new LspTextEdit(2, 4, 2, 11, "rgb(255, 0, 0)")),
                got.get(1).edits());
        assertEquals(List.of(), LspDocumentSymbols.choices(List.of(), literal));
    }

    private static String rangeJson(int line, int from, int to) {
        return "{\"start\":{\"line\":" + line + ",\"character\":" + from + "},\"end\":{\"line\":" + line
                + ",\"character\":" + to + "}}";
    }

    @Test
    void aColourWithoutARangeStartOrColourIsSkippedAndOneWithoutAnEndIsEmpty() {
        var noRange = wire("{\"color\":{\"red\":1,\"green\":0,\"blue\":0,\"alpha\":1}}", ColorInformation.class);
        var noStart = wire(
                "{\"range\":{\"end\":{\"line\":1,\"character\":2}},\"color\":{\"red\":1,\"green\":0,\"blue\":0,\"alpha\":1}}",
                ColorInformation.class);
        var noColour = wire("{\"range\":" + rangeJson(1, 0, 4) + "}", ColorInformation.class);
        var noEnd = wire(
                "{\"range\":{\"start\":{\"line\":5,\"character\":3}},\"color\":{\"red\":0,\"green\":0,\"blue\":1,\"alpha\":0.5}}",
                ColorInformation.class);
        var first = new ColorInformation(range(0, 2, 9), new Color(0, 1, 0, 1));

        List<ColorSwatch> got =
                LspDocumentSymbols.swatches(Arrays.asList(noRange, null, noStart, noColour, noEnd, first));

        assertEquals(2, got.size());
        assertEquals(0, got.get(0).line(), "in document order");
        ColorSwatch open = got.get(1);
        assertEquals(5, open.line());
        assertEquals(5, open.endLine(), "no end: an empty range at its start");
        assertEquals(3, open.endColumn());
        assertEquals(0.5, open.alpha());
        assertEquals(List.of(), LspDocumentSymbols.swatches(List.of()));
    }

    // --- workspace symbols -----------------------------------------------------------------------------------

    @Test
    void noReplyOrAnEmptySideIsNoMatch() {
        LanguageServerSession s = session();
        Either<List<? extends SymbolInformation>, List<? extends WorkspaceSymbol>> none = null;
        assertEquals(List.of(), LspDocumentSymbols.toMatches(none, s));
        assertEquals(List.of(), LspDocumentSymbols.toMatches(Either.forLeft(null), s));
        assertEquals(List.of(), LspDocumentSymbols.toMatches(Either.forRight(null), s));
    }

    @Test
    void theOlderShapeKeepsFilesAndJdkClassesAndDropsTheRest() {
        LanguageServerSession s = session();
        var inFile = new SymbolInformation("Shelf", SymbolKind.Class, new Location(URI, range(3, 13, 18)), "demo");
        String jdt = "jdt://contents/java.base/java/util/List.class";
        var library = new SymbolInformation("List", SymbolKind.Interface, new Location(jdt, range(9, 2, 6)));
        var noRange =
                wire("{\"name\":\"Bare\",\"kind\":5,\"location\":{\"uri\":\"" + jdt + "\"}}", SymbolInformation.class);
        var elsewhere =
                new SymbolInformation("Ghost", SymbolKind.Class, new Location("untitled:Ghost", range(0, 0, 5)));
        var nowhere = wire("{\"name\":\"Lost\",\"kind\":5}", SymbolInformation.class);
        var noKind = wire(
                "{\"name\":\"what\",\"location\":{\"uri\":\"" + URI + "\",\"range\":" + rangeJson(1, 2, 3) + "}}",
                SymbolInformation.class);

        List<LspManager.WorkspaceSymbolMatch> got = LspDocumentSymbols.toMatches(
                Either.forLeft(List.of(inFile, library, noRange, elsewhere, nowhere, noKind)), s);

        assertEquals(
                List.of("Shelf", "List", "Bare", "what"),
                got.stream().map(m -> m.name()).toList());
        assertEquals(FILE, got.get(0).file());
        assertEquals("class", got.get(0).kind());
        assertEquals(3, got.get(0).line());
        assertNull(got.get(1).file(), "a JDK class has no file: it opens as library source");
        assertEquals(jdt, got.get(1).libraryUri());
        assertEquals("interface", got.get(1).kind());
        assertEquals(0, got.get(2).line(), "no range: its top");
        assertEquals("", got.get(3).kind(), "no kind: none named");
    }

    @Test
    void theNewerShapeKeepsUriOnlyFilesAtTheirTopAndAsksToResolveOnlyWhereTheServerCan() {
        LanguageServerSession s = session();
        var ranged = new WorkspaceSymbol(
                "Shelf", SymbolKind.Class, Either.forLeft(new Location(URI, range(3, 13, 18))), "demo");
        var uriOnly =
                new WorkspaceSymbol("checkout", SymbolKind.Method, Either.forRight(new WorkspaceSymbolLocation(URI)));
        var uriOnlyElsewhere = new WorkspaceSymbol(
                "ghost", SymbolKind.Method, Either.forRight(new WorkspaceSymbolLocation("untitled:Ghost")));
        var noLocation = wire("{\"name\":\"lost\",\"kind\":12}", WorkspaceSymbol.class);
        var emptyRight = new WorkspaceSymbol("empty", SymbolKind.Method, Either.forRight(null));

        List<LspManager.WorkspaceSymbolMatch> got = LspDocumentSymbols.toMatches(
                Either.forRight(List.of(ranged, uriOnly, uriOnlyElsewhere, noLocation, emptyRight)), s);

        assertEquals(
                List.of("Shelf", "checkout"), got.stream().map(m -> m.name()).toList());
        LspManager.WorkspaceSymbolMatch top = got.get(1);
        assertEquals(FILE, top.file());
        assertEquals(0, top.line());
        assertNull(top.unresolved(), "a server that cannot resolve symbols is not asked to");
        assertFalse(top.needsResolve());
    }

    @Test
    void aMatchWithNothingToResolveIsDeliveredAtOnce() {
        var match = new LspManager.WorkspaceSymbolMatch("Shelf", "demo", "class", FILE, 3, 13);
        List<LspManager.WorkspaceSymbolMatch> got = new ArrayList<>();
        LspDocumentSymbols.resolveWorkspaceSymbol(match, got::add);
        assertEquals(List.of(match), got, "on the calling thread, unchanged");

        List<List<LspManager.WorkspaceSymbolMatch>> all = new ArrayList<>();
        List<LspManager.WorkspaceSymbolMatch> none = List.of(match);
        LspDocumentSymbols.resolveWorkspaceSymbols(none, all::add);
        assertSame(none, all.getFirst());
    }

    @Test
    void aResolvedSymbolWithoutAUsableLocationStaysAtItsTop() {
        var match = new LspManager.WorkspaceSymbolMatch("checkout", "shelf", "method", FILE, 0, 0, null, null);
        WireUris uris = WireUris.LOCAL;

        var noLocation = wire("{\"name\":\"checkout\",\"kind\":6}", WorkspaceSymbol.class);
        var emptyLeft = new WorkspaceSymbol("checkout", SymbolKind.Method, Either.forLeft(null));
        var rangeLess = new Location();
        rangeLess.setUri(URI);
        var noRange = new WorkspaceSymbol("checkout", SymbolKind.Method, Either.forLeft(rangeLess));
        for (WorkspaceSymbol answer : List.of(noLocation, emptyLeft, noRange)) {
            var at = LspDocumentSymbols.resolved(match, answer, uris);
            assertEquals(0, at.line());
            assertEquals(FILE, at.file());
            assertNull(at.unresolved());
        }
    }

    @Test
    void aResolvedSymbolInADocumentThatIsNoFileKeepsTheMatchsFile() {
        var match = new LspManager.WorkspaceSymbolMatch("checkout", "shelf", "method", FILE, 0, 0, null, null);
        var elsewhere = new WorkspaceSymbol(
                "checkout", SymbolKind.Method, Either.forLeft(new Location("untitled:Ghost", range(7, 2, 9))));
        var at = LspDocumentSymbols.resolved(match, elsewhere, WireUris.LOCAL);
        assertEquals(FILE, at.file(), "the answer names no file: the match's own");
        assertEquals(7, at.line());
        assertEquals(2, at.character());

        var uriLess = new Location();
        uriLess.setRange(range(4, 1, 2));
        var noUri = new WorkspaceSymbol("checkout", SymbolKind.Method, Either.forLeft(uriLess));
        var atNoUri = LspDocumentSymbols.resolved(match, noUri, WireUris.LOCAL);
        assertNotNull(atNoUri);
        assertEquals(FILE, atNoUri.file());
        assertEquals(4, atNoUri.line());
    }
}
