package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import com.editora.collab.Invite;
import com.editora.collab.net.HostSession;
import com.editora.command.CommandRegistry;
import com.editora.config.ConfigManager;
import com.editora.lsp.FakeLanguageServer;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspTestHooks;
import com.editora.lsp.RemoteDocument;
import com.editora.lsp.SymbolNode;
import com.editora.text.FoldRegions;
import com.editora.text.LspTextEdit;
import com.editora.text.OccurrenceSpan;
import com.editora.text.SemanticToken;
import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.DocumentHighlight;
import org.eclipse.lsp4j.DocumentHighlightKind;
import org.eclipse.lsp4j.DocumentSymbol;
import org.eclipse.lsp4j.InlayHint;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.SemanticTokens;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.SignatureHelp;
import org.eclipse.lsp4j.SignatureHelpOptions;
import org.eclipse.lsp4j.SignatureInformation;
import org.eclipse.lsp4j.SymbolKind;
import org.eclipse.lsp4j.TextEdit;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The rest of a guest's language features, each answered by the host's (scripted) server and carried into the
 * guest's copy: signature help, highlights, the outline, folding, semantic tokens, inlay hints, a completion item's
 * extra edits and documentation, and the other kinds of go-to (implementation, type definition, declaration,
 * references). See {@link CollabLanguageFxTest} for hover, completion, problems and definition.
 */
@Tag("fx")
class CollabLanguageFeaturesFxTest {

    static final String MAIN = "class Main {\n    void run() { helper(); }\n}\n";

    @TempDir
    Path dir;

    private Path root;
    private FxWindowFixture fx;
    private List<FakeLanguageServer> fakes;
    private LspManager lsp;

    @BeforeEach
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        root = Files.createDirectories(dir.resolve("proj"));
        Files.createDirectories(root.resolve("src"));
        Files.writeString(root.resolve("src/Main.java"), MAIN);
        Path cfg = Files.createDirectories(dir.resolve("config"));
        String anExecutable = ProcessHandle.current().info().command().orElseThrow();
        ServerCapabilities caps = LspTestHooks.refreshableCaps();
        caps.setSignatureHelpProvider(new SignatureHelpOptions(List.of("(", ",")));
        caps.setCompletionProvider(new org.eclipse.lsp4j.CompletionOptions(true, List.of(".")));
        caps.setImplementationProvider(true);
        caps.setTypeDefinitionProvider(true);
        caps.setDeclarationProvider(true);
        caps.setReferencesProvider(true);
        List<List<FakeLanguageServer>> made = new ArrayList<>();
        fx = FxWindowFixture.create(cfg, false, false, false, List.of(), controller -> {
            LspManager manager = FxTestSupport.field(controller, "lspManager");
            made.add(LspTestHooks.useFakeSessionsWithRawRequests(manager, caps));
            ConfigManager c = FxTestSupport.field(controller, "config");
            c.getSettings().setLspSupport(true);
            c.getSettings().setJavaLspEnabled(true);
            c.getSettings().setJavaLspCommand(anExecutable);
            LspCoordinator coordinator = FxTestSupport.field(controller, "lspCoordinator");
            coordinator.applySupport();
        });
        fakes = made.getFirst();
        lsp = fx.controller.lspManager;
        fx.shared.getTrustStore().trust(root);
        System.setProperty("editora.collab.bind", "127.0.0.1");
        CollabCoordinator.admitForTest = r -> CompletableFuture.completedFuture(HostSession.Answer.EDITOR);
        FxTestSupport.runOnFx(
                () -> FxTestSupport.call(fx.controller, "setProjectRoot", new Class<?>[] {Path.class}, root));
    }

    @AfterEach
    void tearDown() throws Exception {
        CollabCoordinator.admitForTest = null;
        System.clearProperty("editora.collab.bind");
        if (fx != null) {
            FxTestSupport.runOnFx(() -> fx.controller.collab.closeAll());
            fx.dispose();
        }
    }

    private static Range range(int l1, int c1, int l2, int c2) {
        return new Range(new Position(l1, c1), new Position(l2, c2));
    }

    /** Shares the project, joins as Ana and opens src/Main.java: the made-up path the guest's copy is known by. */
    private Path guestMain() throws Exception {
        CommandRegistry registry = FxTestSupport.field(fx.controller, "registry");
        FxTestSupport.runOnFx(() -> registry.run("collab.shareProject"));
        CollabHosting h = FxTestSupport.callOnFx(() -> fx.controller.collab.projectHosting());
        Invite invite = FxTestSupport.callOnFx(() -> h.session().invite("127.0.0.1"));
        CollabNetworkFxTest.Ed25519Key key = new CollabNetworkFxTest.Ed25519Key();
        FxTestSupport.runOnFx(() -> fx.controller.collab.joinWith(invite, "Ana", key));
        OnFx.until(() -> !fx.controller.collab.joins().isEmpty(), "joined");
        CollabJoined j =
                FxTestSupport.callOnFx(() -> fx.controller.collab.joins().getFirst());
        FxTestSupport.runOnFx(() -> j.open("src/Main.java", true));
        OnFx.until(() -> lsp.isManaged(root.resolve("src/Main.java")), "the host's server has the file");
        OnFx.until(
                () -> j.copyOf("src/Main.java") != null
                        && j.copyOf("src/Main.java").isLspActive(),
                "the guest's copy has the host's language features");
        return FxTestSupport.callOnFx(() -> j.lspPathOf("src/Main.java"));
    }

    /** Asks on the FX thread and waits for the one answer. */
    private static <T> T answer(java.util.function.Consumer<java.util.function.Consumer<T>> ask, String what)
            throws Exception {
        List<T> got = new ArrayList<>();
        FxTestSupport.runOnFx(() -> ask.accept(got::add));
        OnFx.until(() -> !got.isEmpty(), what);
        return got.getFirst();
    }

    @Test
    void everyReadingFeatureIsAnsweredByTheHostsServer() throws Exception {
        Path guest = guestMain();
        Path host = root.resolve("src/Main.java");
        String hostUri = lsp.serverUri(host);
        FakeLanguageServer s = fakes.getLast();

        // What the host's server answers, as the guest is told it.
        for (RemoteDocument.Feature f : List.of(
                RemoteDocument.Feature.SIGNATURE_HELP,
                RemoteDocument.Feature.IMPLEMENTATION,
                RemoteDocument.Feature.TYPE_DEFINITION,
                RemoteDocument.Feature.DECLARATION,
                RemoteDocument.Feature.REFERENCES,
                RemoteDocument.Feature.HIGHLIGHTS,
                RemoteDocument.Feature.SYMBOLS)) {
            assertTrue(FxTestSupport.callOnFx(() -> lsp.remote(guest).supports(f)), f.name());
        }
        assertTrue(FxTestSupport.callOnFx(() -> lsp.signatureTriggerCharacters(guest))
                .contains('('));
        assertEquals("java", FxTestSupport.callOnFx(() -> lsp.managedServerId(guest)));

        s.signatureHelpResponse = new SignatureHelp(List.of(new SignatureInformation("helper(int count)")), 0, 0);
        SignatureHelp help = answer(cb -> lsp.signatureHelp(guest, 1, 24, "(", false, null, cb::accept), "help");
        assertNotNull(help);
        assertEquals("helper(int count)", help.getSignatures().getFirst().getLabel());

        s.highlightResponse = List.of(new DocumentHighlight(range(1, 17, 1, 23), DocumentHighlightKind.Write));
        List<OccurrenceSpan> spans = answer(cb -> lsp.documentHighlights(guest, 1, 19, cb), "highlights");
        assertEquals(List.of(new OccurrenceSpan(1, 17, 1, 23, true)), spans);

        DocumentSymbol run = new DocumentSymbol("run", SymbolKind.Method, range(1, 4, 1, 28), range(1, 9, 1, 12));
        DocumentSymbol main =
                new DocumentSymbol("Main", SymbolKind.Class, range(0, 0, 2, 1), range(0, 6, 0, 10), null, List.of(run));
        s.documentSymbolResponse = List.of(Either.forRight(main));
        List<SymbolNode> symbols = answer(cb -> lsp.documentSymbols(guest, cb), "the outline");
        assertEquals("Main", symbols.getFirst().name());
        assertEquals(2, symbols.getFirst().endLine());
        assertEquals("run", symbols.getFirst().children().getFirst().name());
        assertEquals(1, symbols.getFirst().children().getFirst().line());

        List<FoldRegions.Region> folds = answer(cb -> lsp.foldingRanges(guest, cb), "folding");
        assertNotNull(folds, "the server folds nothing here; the answer still comes");

        s.semanticTokensResponse = new SemanticTokens(List.of(1, 17, 6, 0, 0));
        List<SemanticToken> tokens = answer(cb -> lsp.requestSemanticTokens(guest, 0, 2, 3, 1, cb), "tokens");
        assertFalse(tokens.isEmpty(), "the host's token, carried to the guest");
        assertEquals(1, tokens.getFirst().line());
        assertEquals(17, tokens.getFirst().startChar());
        assertEquals(6, tokens.getFirst().length());

        InlayHint hint = new InlayHint(new Position(1, 24), Either.forLeft("count:"));
        s.inlayHintResponse = List.of(hint);
        List<LspManager.InlayHintSpan> hints = answer(cb -> lsp.requestInlayHints(guest, 0, 2, 3, 1, cb), "hints");
        assertEquals(1, hints.size());
        assertEquals("count:", hints.getFirst().label());
        assertEquals(1, hints.getFirst().line());

        // A completion item's extra edit (an import) and its documentation, resolved by the host.
        s.completionResolver = item -> {
            item.setAdditionalTextEdits(List.of(new TextEdit(range(0, 0, 0, 0), "import java.util.List;\n")));
            item.setDocumentation("Does the helping.");
            return item;
        };
        CompletionItem item = new CompletionItem("helper");
        List<LspTextEdit> edits = answer(cb -> lsp.resolveCompletion(guest, item, cb), "the extra edits");
        assertEquals(List.of(new LspTextEdit(0, 0, 0, 0, "import java.util.List;\n")), edits);
        @Nullable String doc = answer(cb -> lsp.resolveCompletionDoc(guest, item, cb::accept), "the documentation");
        assertNotNull(doc);
        assertTrue(doc.contains("Does the helping."), doc);

        // The other go-tos land in the guest's own copy.
        Location here = new Location(hostUri, range(1, 9, 1, 12));
        s.implementationResponse = List.of(here);
        s.typeDefinitionResponse = List.of(here);
        s.declarationResponse = List.of(here);
        s.referenceResponse = List.of(here, new Location(hostUri, range(1, 17, 1, 23)));
        List<LspManager.Target> impl = answer(cb -> lsp.implementation(guest, 1, 19, cb), "implementation");
        assertEquals(List.of(new LspManager.Target(guest, 1, 9)), impl);
        assertEquals(
                List.of(new LspManager.Target(guest, 1, 9)),
                CollabLanguageFeaturesFxTest.<List<LspManager.Target>>answer(
                        cb -> lsp.typeDefinition(guest, 1, 19, cb), "type definition"));
        assertEquals(
                List.of(new LspManager.Target(guest, 1, 9)),
                CollabLanguageFeaturesFxTest.<List<LspManager.Target>>answer(
                        cb -> lsp.declaration(guest, 1, 19, cb), "declaration"));
        List<LspManager.Target> refs = answer(cb -> lsp.references(guest, 1, 19, cb), "references");
        assertEquals(2, refs.size());
        assertEquals(new LspManager.Target(guest, 1, 17), refs.get(1));
    }
}
