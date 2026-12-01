package com.editora.lsp;

import java.util.List;

import org.eclipse.lsp4j.ClientCapabilities;
import org.eclipse.lsp4j.DiagnosticTag;
import org.eclipse.lsp4j.ResourceOperationKind;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The client capabilities Editora declares at {@code initialize}.
 *
 * <p>This is load-bearing in a way ordinary code is not: a capability decides what the <b>server</b> will
 * agree to do, so dropping one doesn't break a build or fail a test — the feature just quietly stops
 * working, often only on one server. Three separate features have already died exactly that way:
 *
 * <ul>
 *   <li><b>#674</b> — the constructor's second argument is dynamic registration, while context support has
 *       its own setter. The client now handles both static and dynamic capability forms.</li>
 *   <li><b>#676</b> — jdtls's {@code isResourceOperationSupported()} is <b>all-or-nothing</b>: it emits a
 *       {@code RenameFile} only when the client declares Create AND Rename AND Delete. Declaring just Rename
 *       made a class rename silently leave {@code OldName.java} on disk.</li>
 *   <li><b>#445/#410</b> — {@code resolveSupport(additionalTextEdits)} is what makes Pyright emit an
 *       auto-import's {@code import} line at all.</li>
 * </ul>
 *
 * <p>So these assertions are deliberately literal about the shapes that bit us, not a restatement of the
 * code. Each names the failure it guards.
 */
class ClientCapabilitiesTest {

    private static final ClientCapabilities CAPS = LanguageServerSession.clientCapabilities();

    // --- #674: the two-arg ctor trap ---------------------------------------------------------------

    /**
     * Context support and dynamic registration are independent and both supported.
     */
    @Test
    void signatureHelpDeclaresContextAndDynamicRegistration() {
        var sig = CAPS.getTextDocument().getSignatureHelp();
        assertNotNull(sig, "signature help capability missing");
        assertTrue(Boolean.TRUE.equals(sig.getContextSupport()), "contextSupport must be declared (#674)");
        assertTrue(Boolean.TRUE.equals(sig.getDynamicRegistration()), "dynamic registration must be handled");
        assertTrue(
                Boolean.TRUE.equals(sig.getSignatureInformation().getActiveParameterSupport()),
                "per-signature activeParameter is what keeps the highlighted parameter correct");
        assertTrue(
                Boolean.TRUE.equals(
                        sig.getSignatureInformation().getParameterInformation().getLabelOffsetSupport()),
                "label offsets are what let the popup bold the exact parameter span");
    }

    // --- #676: resource operations are all-or-nothing ----------------------------------------------

    /** All three kinds must be declared or jdtls strips the file move from a class rename. */
    @Test
    void workspaceEditDeclaresAllThreeResourceOperations() {
        var wsEdit = CAPS.getWorkspace().getWorkspaceEdit();
        assertNotNull(wsEdit, "workspaceEdit capability missing");
        assertTrue(Boolean.TRUE.equals(wsEdit.getDocumentChanges()), "documentChanges is the modern edit shape");
        var ops = wsEdit.getResourceOperations();
        assertNotNull(ops, "resourceOperations missing — jdtls will strip the RenameFile (#676)");
        assertTrue(ops.contains(ResourceOperationKind.Create), "Create missing — the gate is all-or-nothing");
        assertTrue(ops.contains(ResourceOperationKind.Rename), "Rename missing");
        assertTrue(ops.contains(ResourceOperationKind.Delete), "Delete missing — the gate is all-or-nothing");
    }

    /** We must answer {@code workspace/applyEdit} — it is how a server-side quick fix lands its changes. */
    @Test
    void weAcceptServerInitiatedEdits() {
        assertTrue(Boolean.TRUE.equals(CAPS.getWorkspace().getApplyEdit()), "applyEdit must be declared (#670)");
    }

    // --- completion ---------------------------------------------------------------------------------

    /** Snippet support + resolving additionalTextEdits: the latter is what makes Pyright emit auto-imports. */
    @Test
    void completionDeclaresSnippetAndAdditionalTextEditResolve() {
        var item = CAPS.getTextDocument().getCompletion().getCompletionItem();
        assertTrue(Boolean.TRUE.equals(item.getSnippetSupport()), "snippetSupport missing");
        var resolve = item.getResolveSupport();
        assertNotNull(resolve, "resolveSupport missing — no auto-imports from Pyright (#410/#445)");
        assertTrue(
                resolve.getProperties().contains("additionalTextEdits"),
                "additionalTextEdits must be resolvable — that is the auto-import payload");
        assertTrue(
                resolve.getProperties().contains("documentation"),
                "jdtls computes an item's Javadoc in resolve only when documentation is listed (Java review A1)");
        assertFalse(resolve.getProperties().contains("detail"), "detail stays eager: the rows' type column");
        assertEquals(
                List.of("markdown", "plaintext"),
                item.getDocumentationFormat(),
                "the HTML/CSS servers send plain-text docs (a raw MDN URL) to a client that does not list markdown");
    }

    // --- the features whose absence is invisible ----------------------------------------------------

    @Test
    void theOptInFeatureCapabilitiesAreAllDeclared() {
        var td = CAPS.getTextDocument();
        assertNotNull(td.getInlayHint(), "inlay hints (#681)");
        assertNotNull(td.getInlineValue(), "the debugger's inline values from the server");
        assertTrue(Boolean.TRUE.equals(td.getInlineValue().getDynamicRegistration()));
        assertNotNull(td.getColorProvider(), "colour swatches (HTML review D9)");
        assertNotNull(td.getDocumentLink(), "document links: XML, and HTML href/src (HTML review B6)");
        assertNotNull(td.getDocumentHighlight(), "occurrences (#675)");
        assertNotNull(td.getLinkedEditingRange(), "paired tag-name edits from the server");
        assertNotNull(td.getCallHierarchy(), "call hierarchy (#682)");
        assertNotNull(td.getTypeHierarchy(), "type hierarchy (#682)");
        assertNotNull(td.getDiagnostic(), "pull diagnostics — html/css/json deliver diagnostics only this way");
        assertNotNull(td.getCodeAction(), "code actions (#670)");
        assertNotNull(td.getImplementation(), "Go to Implementation (#735)");
        assertNotNull(td.getTypeDefinition(), "Go to Type Definition (#736)");
        assertNotNull(td.getDeclaration(), "Go to Declaration (#736)");
        assertNotNull(td.getSelectionRange(), "expand/shrink selection (#739)");
        assertNotNull(td.getFoldingRange(), "server-provided folding (#738)");
        assertTrue(
                Boolean.TRUE.equals(td.getFoldingRange().getLineFoldingOnly()),
                "the gutter folds whole lines — without this a server may answer character-precise ranges (#738)");
        assertTrue(
                Boolean.TRUE.equals(td.getRename().getPrepareSupport()),
                "prepareRename is what validates the position and supplies the placeholder (#676)");
    }

    /** Literal + resolve + data support are jointly what make jdtls quick fixes work. */
    @Test
    void codeActionDeclaresLiteralResolveAndDataSupport() {
        var ca = CAPS.getTextDocument().getCodeAction();
        assertNotNull(ca.getCodeActionLiteralSupport(), "without literal support servers return bare Commands");
        assertTrue(
                ca.getCodeActionLiteralSupport()
                        .getCodeActionKind()
                        .getValueSet()
                        .contains("quickfix"),
                "quickfix kind missing");
        assertNotNull(ca.getResolveSupport(), "resolveSupport lets a server defer the expensive edit");
        assertTrue(Boolean.TRUE.equals(ca.getDataSupport()), "dataSupport carries the server's opaque payload");
        assertTrue(Boolean.TRUE.equals(ca.getIsPreferredSupport()), "isPreferred drives the picker's ordering");
    }

    /** Semantic tokens: a legend we understand, and both request forms (jdtls has range=false, full=true). */
    @Test
    void semanticTokensDeclareALegendAndBothRequestForms() {
        var st = CAPS.getTextDocument().getSemanticTokens();
        assertNotNull(st, "semantic tokens capability missing");
        assertFalse(st.getTokenTypes().isEmpty(), "an empty legend means nothing can ever be decoded");
        assertFalse(st.getTokenModifiers().isEmpty(), "modifiers carry deprecated/static/readonly");
        assertTrue(st.getTokenTypes().contains("parameter"), "parameter is the distinction TextMate cannot make");
        assertNotNull(st.getRequests().getFull(), "full requests — the only form jdtls offers");
        assertNotNull(st.getRequests().getRange(), "range requests bound cost on large files");
    }

    /** Workspace-side: configuration answers (Pyright auto-import), watched files (#677), symbol search. */
    @Test
    void workspaceCapabilitiesCoverConfigurationWatchedFilesAndSymbols() {
        var ws = CAPS.getWorkspace();
        assertTrue(
                Boolean.TRUE.equals(ws.getConfiguration()),
                "without this Pyright never asks for autoImportCompletions and keeps its off default");
        assertNotNull(ws.getDidChangeWatchedFiles(), "external changes leave the project model stale (#677)");
        assertNotNull(ws.getSymbol(), "workspace/symbol backs Go to Symbol");
        assertEquals(
                List.of("location.range"),
                ws.getSymbol().getResolveSupport().getProperties(),
                "a server may send a symbol's range later, through workspaceSymbol/resolve, when it is picked");
        assertNotNull(ws.getDidChangeConfiguration(), "we push settings after initialize");
    }

    /** {@code $/progress} is what replaced the guessed spinner with real server progress (#683). */
    @Test
    void windowDeclaresWorkDoneProgress() {
        assertNotNull(CAPS.getWindow(), "window capabilities missing");
        assertTrue(Boolean.TRUE.equals(CAPS.getWindow().getWorkDoneProgress()), "$/progress (#683)");
    }

    /** didSave must be declared or a save-triggered re-analysis never happens. */
    @Test
    void synchronizationDeclaresDidSave() {
        var sync = CAPS.getTextDocument().getSynchronization();
        assertNotNull(sync);
        assertTrue(Boolean.TRUE.equals(sync.getDidSave()), "didSave drives save-time re-analysis");
    }

    /** Capabilities are rebuilt per session; equal content each time, never a shared mutable instance. */
    @Test
    void capabilitiesAreBuiltFreshPerCall() {
        var a = LanguageServerSession.clientCapabilities();
        var b = LanguageServerSession.clientCapabilities();
        assertEquals(
                a.getTextDocument().getSemanticTokens().getTokenTypes(),
                b.getTextDocument().getSemanticTokens().getTokenTypes());
        assertTrue(a != b, "a shared instance could be mutated by one session and affect another");
    }

    @Test
    void completionNegotiatesOnlyTheListSemanticsTheEditorImplements() {
        var completion = CAPS.getTextDocument().getCompletion();
        assertTrue(completion.getContextSupport());
        assertTrue(completion.getCompletionItem().getInsertReplaceSupport());
        assertTrue(completion.getCompletionItem().getCommitCharactersSupport());
        assertTrue(completion.getCompletionItem().getPreselectSupport());
        assertEquals(
                List.of("editRange", "insertTextFormat", "insertTextMode", "data", "commitCharacters"),
                completion.getCompletionList().getItemDefaults());
    }

    // --- round two: three capabilities that were implemented but never declared ---------------------

    /** Without the flag jdtls, pyright, clangd and lemminx answer with a flat SymbolInformation list. */
    @Test
    void documentSymbolDeclaresHierarchicalSupport() {
        var ds = CAPS.getTextDocument().getDocumentSymbol();
        assertTrue(Boolean.TRUE.equals(ds.getHierarchicalDocumentSymbolSupport()), "the outline needs the tree");
        assertTrue(Boolean.TRUE.equals(ds.getDynamicRegistration()));
    }

    /** Without contentFormat a conforming server sends plaintext, which the popup parsed as Markdown. */
    @Test
    void hoverDeclaresMarkdownThenPlaintext() {
        var hover = CAPS.getTextDocument().getHover();
        assertEquals(List.of("markdown", "plaintext"), hover.getContentFormat());
        assertTrue(Boolean.TRUE.equals(hover.getDynamicRegistration()));
    }

    /** A server sends workspace/…/refresh only to a client that declares refreshSupport. */
    @Test
    void workspaceDeclaresRefreshSupportForEveryRefreshItHandles() {
        var ws = CAPS.getWorkspace();
        assertTrue(Boolean.TRUE.equals(ws.getSemanticTokens().getRefreshSupport()));
        assertTrue(Boolean.TRUE.equals(ws.getInlayHint().getRefreshSupport()));
        assertTrue(Boolean.TRUE.equals(ws.getDiagnostics().getRefreshSupport()));
        assertTrue(Boolean.TRUE.equals(ws.getFoldingRange().getRefreshSupport()));
        assertTrue(Boolean.TRUE.equals(ws.getCodeLens().getRefreshSupport()));
        assertTrue(Boolean.TRUE.equals(ws.getInlineValue().getRefreshSupport()), "the debugger asks again");
    }

    // --- Python review B3: unused / deprecated tags --------------------------------------------------

    /**
     * Pyright sends "x is not accessed" and "f is deprecated" only to a client that declares it can show
     * them; without the tag support an unused import looked like any other line.
     */
    @Test
    void publishDiagnosticsDeclaresTheUnnecessaryAndDeprecatedTags() {
        var publish = CAPS.getTextDocument().getPublishDiagnostics();
        assertNotNull(publish.getTagSupport(), "tagSupport missing (review B3)");
        var tags = publish.getTagSupport().getRight().getValueSet();
        assertTrue(tags.contains(DiagnosticTag.Unnecessary));
        assertTrue(tags.contains(DiagnosticTag.Deprecated));
    }
}
