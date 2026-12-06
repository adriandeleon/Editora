package com.editora.lsp;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import java.util.function.UnaryOperator;

import org.eclipse.lsp4j.CallHierarchyIncomingCall;
import org.eclipse.lsp4j.CallHierarchyIncomingCallsParams;
import org.eclipse.lsp4j.CallHierarchyItem;
import org.eclipse.lsp4j.CallHierarchyOutgoingCall;
import org.eclipse.lsp4j.CallHierarchyOutgoingCallsParams;
import org.eclipse.lsp4j.CallHierarchyPrepareParams;
import org.eclipse.lsp4j.CodeAction;
import org.eclipse.lsp4j.CodeActionParams;
import org.eclipse.lsp4j.CodeLens;
import org.eclipse.lsp4j.CodeLensParams;
import org.eclipse.lsp4j.ColorInformation;
import org.eclipse.lsp4j.ColorPresentation;
import org.eclipse.lsp4j.ColorPresentationParams;
import org.eclipse.lsp4j.Command;
import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionList;
import org.eclipse.lsp4j.CompletionParams;
import org.eclipse.lsp4j.DeclarationParams;
import org.eclipse.lsp4j.DefinitionParams;
import org.eclipse.lsp4j.DidChangeConfigurationParams;
import org.eclipse.lsp4j.DidChangeTextDocumentParams;
import org.eclipse.lsp4j.DidChangeWatchedFilesParams;
import org.eclipse.lsp4j.DidChangeWorkspaceFoldersParams;
import org.eclipse.lsp4j.DidCloseTextDocumentParams;
import org.eclipse.lsp4j.DidOpenTextDocumentParams;
import org.eclipse.lsp4j.DidSaveTextDocumentParams;
import org.eclipse.lsp4j.DocumentColorParams;
import org.eclipse.lsp4j.DocumentDiagnosticParams;
import org.eclipse.lsp4j.DocumentDiagnosticReport;
import org.eclipse.lsp4j.DocumentFormattingParams;
import org.eclipse.lsp4j.DocumentHighlight;
import org.eclipse.lsp4j.DocumentHighlightParams;
import org.eclipse.lsp4j.DocumentLink;
import org.eclipse.lsp4j.DocumentLinkParams;
import org.eclipse.lsp4j.DocumentOnTypeFormattingParams;
import org.eclipse.lsp4j.DocumentRangeFormattingParams;
import org.eclipse.lsp4j.DocumentSymbol;
import org.eclipse.lsp4j.DocumentSymbolParams;
import org.eclipse.lsp4j.ExecuteCommandParams;
import org.eclipse.lsp4j.FoldingRange;
import org.eclipse.lsp4j.FoldingRangeRequestParams;
import org.eclipse.lsp4j.Hover;
import org.eclipse.lsp4j.HoverParams;
import org.eclipse.lsp4j.ImplementationParams;
import org.eclipse.lsp4j.InitializeParams;
import org.eclipse.lsp4j.InitializeResult;
import org.eclipse.lsp4j.InlayHint;
import org.eclipse.lsp4j.InlayHintParams;
import org.eclipse.lsp4j.InlineCompletionItem;
import org.eclipse.lsp4j.InlineCompletionList;
import org.eclipse.lsp4j.InlineCompletionParams;
import org.eclipse.lsp4j.InlineValue;
import org.eclipse.lsp4j.InlineValueParams;
import org.eclipse.lsp4j.LinkedEditingRangeParams;
import org.eclipse.lsp4j.LinkedEditingRanges;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.LocationLink;
import org.eclipse.lsp4j.PrepareRenameDefaultBehavior;
import org.eclipse.lsp4j.PrepareRenameParams;
import org.eclipse.lsp4j.PrepareRenameResult;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.ReferenceParams;
import org.eclipse.lsp4j.RenameFilesParams;
import org.eclipse.lsp4j.RenameParams;
import org.eclipse.lsp4j.SemanticTokens;
import org.eclipse.lsp4j.SemanticTokensDelta;
import org.eclipse.lsp4j.SemanticTokensDeltaParams;
import org.eclipse.lsp4j.SemanticTokensParams;
import org.eclipse.lsp4j.SemanticTokensRangeParams;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.SignatureHelp;
import org.eclipse.lsp4j.SignatureHelpParams;
import org.eclipse.lsp4j.SymbolInformation;
import org.eclipse.lsp4j.TextEdit;
import org.eclipse.lsp4j.TypeDefinitionParams;
import org.eclipse.lsp4j.TypeHierarchyItem;
import org.eclipse.lsp4j.TypeHierarchyPrepareParams;
import org.eclipse.lsp4j.TypeHierarchySubtypesParams;
import org.eclipse.lsp4j.TypeHierarchySupertypesParams;
import org.eclipse.lsp4j.WorkspaceDiagnosticParams;
import org.eclipse.lsp4j.WorkspaceDiagnosticReport;
import org.eclipse.lsp4j.WorkspaceEdit;
import org.eclipse.lsp4j.WorkspaceSymbol;
import org.eclipse.lsp4j.WorkspaceSymbolParams;
import org.eclipse.lsp4j.jsonrpc.ResponseErrorException;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.eclipse.lsp4j.jsonrpc.messages.Either3;
import org.eclipse.lsp4j.jsonrpc.messages.ResponseError;
import org.eclipse.lsp4j.jsonrpc.messages.ResponseErrorCode;
import org.eclipse.lsp4j.services.LanguageServer;
import org.eclipse.lsp4j.services.TextDocumentService;
import org.eclipse.lsp4j.services.WorkspaceService;

/**
 * An in-process {@link LanguageServer} test double that <b>records the params it is given</b>, so tests can
 * assert what Editora actually puts on the wire. Attached via {@code LanguageServerSession.attachForTest}.
 *
 * <p>This is the tier the LSP suite was missing. The pure mappers were already 90-100% covered and produced
 * no bugs this cycle; every defect lived in the request-building code, which needed a forked subprocess to
 * reach and so was asserted by nothing. Recording the params turns "does the server answer?" (a live probe,
 * slow and environment-dependent) into "did we ask correctly?" (a unit test).
 *
 * <p>Responses default to empty/null — a test that cares about a response sets the matching field. Only the
 * requests Editora actually issues are implemented; the rest inherit lsp4j's defaults.
 */
public final class FakeLanguageServer implements LanguageServer, TextDocumentService, WorkspaceService {

    // --- recorded requests -------------------------------------------------------------------------
    public final List<DidOpenTextDocumentParams> opened = new CopyOnWriteArrayList<>();
    public final List<DidChangeTextDocumentParams> changed = new CopyOnWriteArrayList<>();
    public final List<DidSaveTextDocumentParams> saved = new CopyOnWriteArrayList<>();
    public final List<DidCloseTextDocumentParams> closed = new CopyOnWriteArrayList<>();
    public final List<SignatureHelpParams> signatureHelps = new CopyOnWriteArrayList<>();
    public final List<InlayHintParams> inlayHints = new CopyOnWriteArrayList<>();
    public final List<InlineValueParams> inlineValues = new CopyOnWriteArrayList<>();
    public final List<SemanticTokensRangeParams> semanticRanges = new CopyOnWriteArrayList<>();
    public final List<SemanticTokensParams> semanticFulls = new CopyOnWriteArrayList<>();
    public final List<CompletionParams> completions = new CopyOnWriteArrayList<>();
    public final List<HoverParams> hovers = new CopyOnWriteArrayList<>();
    public final List<DocumentHighlightParams> highlights = new CopyOnWriteArrayList<>();
    public final List<LinkedEditingRangeParams> linkedEditingRanges = new CopyOnWriteArrayList<>();
    public final List<CodeActionParams> codeActions = new CopyOnWriteArrayList<>();
    public final List<DocumentFormattingParams> formattings = new CopyOnWriteArrayList<>();
    public final List<DocumentRangeFormattingParams> rangeFormattings = new CopyOnWriteArrayList<>();
    public final List<DocumentOnTypeFormattingParams> onTypeFormattings = new CopyOnWriteArrayList<>();
    public final List<ExecuteCommandParams> executedCommands = new CopyOnWriteArrayList<>();
    public final List<DidChangeConfigurationParams> configurations = new CopyOnWriteArrayList<>();
    public final List<DidChangeWatchedFilesParams> watchedFiles = new CopyOnWriteArrayList<>();
    public final List<DefinitionParams> definitions = new CopyOnWriteArrayList<>();
    public final List<ImplementationParams> implementations = new CopyOnWriteArrayList<>();
    public final List<TypeDefinitionParams> typeDefinitions = new CopyOnWriteArrayList<>();
    public final List<DeclarationParams> declarations = new CopyOnWriteArrayList<>();
    public final List<ReferenceParams> references = new CopyOnWriteArrayList<>();
    public final List<DocumentSymbolParams> documentSymbols = new CopyOnWriteArrayList<>();
    public final List<WorkspaceSymbolParams> workspaceSymbols = new CopyOnWriteArrayList<>();
    public final List<PrepareRenameParams> prepareRenames = new CopyOnWriteArrayList<>();
    public final List<RenameParams> renames = new CopyOnWriteArrayList<>();

    // --- canned responses --------------------------------------------------------------------------
    public SignatureHelp signatureHelpResponse;
    public CompletableFuture<Either<List<CompletionItem>, CompletionList>> completionFuture;
    public CompletableFuture<SignatureHelp> signatureHelpFuture;
    public CompletableFuture<Hover> hoverFuture;
    public List<InlayHint> inlayHintResponse = List.of();
    /** What {@code textDocument/inlineValue} answers (null: the server answered null). */
    public volatile List<InlineValue> inlineValueResponse;
    /** When set, answers each {@code textDocument/inlineValue} itself (a failed future: an error reply). */
    public volatile Function<InlineValueParams, CompletableFuture<List<InlineValue>>> inlineValueHandler;

    public SemanticTokens semanticTokensResponse;
    public List<TextEdit> formattingResponse = List.of();
    /** Run as a formatting request arrives, before it is answered (what the server logs on the way), or null. */
    public volatile Runnable beforeFormattingReply;
    /** The value {@code workspace/executeCommand} answers with (null unless a test sets it). */
    public Object executeCommandResponse;
    /** When set, answers {@code workspace/executeCommand} per request instead of the canned value above. */
    public volatile Function<ExecuteCommandParams, Object> executeCommandHandler;
    /** When set, every {@code workspace/executeCommand} answers with this future (a slow or silent server). */
    public volatile @org.jspecify.annotations.Nullable CompletableFuture<Object> executeCommandPending;

    public List<TextEdit> onTypeFormattingResponse = List.of();
    public List<Location> definitionResponse = List.of();
    /** When set, answers each definition request by its position, ahead of {@link #definitionResponse}. */
    public volatile Function<DefinitionParams, List<Location>> definitionHandler;

    public List<Location> implementationResponse = List.of();
    public List<Location> typeDefinitionResponse = List.of();
    public List<Location> declarationResponse = List.of();
    public List<Location> referenceResponse = List.of();
    public List<Either<SymbolInformation, DocumentSymbol>> documentSymbolResponse = List.of();
    /** Per document URI, ahead of {@link #documentSymbolResponse} (a supertype's outline in another file). */
    public final Map<String, List<Either<SymbolInformation, DocumentSymbol>>> documentSymbolByUri =
            new ConcurrentHashMap<>();

    /** Answers documentSymbol with lemminx's -32603 "Internal error." + NoClassDefFoundError. */
    public boolean documentSymbolFault;

    public List<WorkspaceSymbol> workspaceSymbolResponse = List.of();

    /**
     * When set, {@code workspace/symbol} is answered by it instead: a test streams partial results from here (into
     * the session's {@code notifyProgress}) and returns the reply, or a future it never completes.
     */
    public volatile Function<
                    WorkspaceSymbolParams,
                    CompletableFuture<Either<List<? extends SymbolInformation>, List<? extends WorkspaceSymbol>>>>
            workspaceSymbolHandler;

    /** Every {@code workspaceSymbol/resolve} asked. */
    public final List<WorkspaceSymbol> resolvedWorkspaceSymbols = new CopyOnWriteArrayList<>();

    /** What {@code workspaceSymbol/resolve} answers with; a failure when null. */
    public volatile Function<WorkspaceSymbol, WorkspaceSymbol> workspaceSymbolResolver;

    public Either3<Range, PrepareRenameResult, PrepareRenameDefaultBehavior> prepareRenameResponse;
    public WorkspaceEdit renameResponse;
    /** When set, the next request of that kind completes exceptionally — the error paths must degrade, not throw. */
    public boolean failEverything;

    /**
     * When set, the requests the editor repeats on every typing pause (diagnostics, symbols, folding ranges,
     * semantic tokens, inlay hints, highlights) are recorded but <b>not answered</b>: each gets a future that
     * stays open in {@link #held} — a server too busy to reply. A test then sees how many requests the
     * client leaves unanswered and which of them it cancelled.
     */
    public volatile boolean holdReplies;

    /** As {@link #holdReplies}, for {@code textDocument/definition}: recorded, kept open in {@link #held}. */
    public volatile boolean holdDefinitions;

    public final List<CompletableFuture<?>> held = new CopyOnWriteArrayList<>();

    /** Held requests the client has neither cancelled nor had answered. */
    public long unanswered() {
        return held.stream().filter(f -> !f.isDone()).count();
    }

    public long cancelled() {
        return held.stream().filter(CompletableFuture::isCancelled).count();
    }

    private <T> CompletableFuture<T> answer(T value) {
        if (holdReplies) {
            CompletableFuture<T> open = new CompletableFuture<>();
            held.add(open);
            return open;
        }
        return CompletableFuture.completedFuture(value);
    }

    public final List<FoldingRangeRequestParams> foldingRanges = new CopyOnWriteArrayList<>();
    public final List<SemanticTokensDeltaParams> semanticDeltas = new CopyOnWriteArrayList<>();

    @Override
    public CompletableFuture<List<FoldingRange>> foldingRange(FoldingRangeRequestParams params) {
        foldingRanges.add(params);
        return answer(List.of());
    }

    @Override
    public CompletableFuture<Either<SemanticTokens, SemanticTokensDelta>> semanticTokensFullDelta(
            SemanticTokensDeltaParams params) {
        semanticDeltas.add(params);
        if (failEverything) {
            return failed();
        }
        if (semanticDeltaResponse != null) {
            return answer(semanticDeltaResponse);
        }
        return answer(semanticTokensResponse == null ? null : Either.forLeft(semanticTokensResponse));
    }

    /** One custom {@code java/…} message, as it went on the wire (#746). */
    public record Raw(String method, Object params) {}

    public final List<Raw> rawRequests = new CopyOnWriteArrayList<>();
    public final List<Raw> rawNotifications = new CopyOnWriteArrayList<>();
    /** The value a raw request answers with (null unless a test sets it). */
    public Object rawResponse;
    /**
     * When set, answers each raw request per method instead of the canned value above. A {@code CompletableFuture} it
     * returns is the answer itself: a test completes it when the server is to answer (a slow server, without a sleep).
     */
    public volatile Function<Raw, Object> rawHandler;

    /** Installs this fake as the session's raw sink, so custom requests/notifications are recorded. */
    public LanguageServerSession.RawSink rawSink() {
        return new LanguageServerSession.RawSink() {
            @Override
            public CompletableFuture<Object> request(String method, Object params) {
                Raw raw = new Raw(method, params);
                rawRequests.add(raw);
                var handler = rawHandler;
                if (handler != null && !failEverything) {
                    Object answer = handler.apply(raw);
                    if (answer instanceof CompletableFuture<?> later) {
                        return later.thenApply(value -> (Object) value);
                    }
                    return CompletableFuture.completedFuture(answer);
                }
                return failEverything ? failed() : CompletableFuture.completedFuture(rawResponse);
            }

            @Override
            public void notification(String method, Object params) {
                rawNotifications.add(new Raw(method, params));
            }
        };
    }

    /** The last recorded element of {@code list}, or null when nothing was recorded. */
    public static <T> T last(List<T> list) {
        return list.isEmpty() ? null : list.get(list.size() - 1);
    }

    // --- LanguageServer ----------------------------------------------------------------------------

    @Override
    public CompletableFuture<InitializeResult> initialize(InitializeParams params) {
        return CompletableFuture.completedFuture(new InitializeResult(new ServerCapabilities()));
    }

    @Override
    public CompletableFuture<Object> shutdown() {
        return CompletableFuture.completedFuture(null);
    }

    @Override
    public void exit() {}

    @Override
    public TextDocumentService getTextDocumentService() {
        return this;
    }

    @Override
    public WorkspaceService getWorkspaceService() {
        return this;
    }

    // --- TextDocumentService -----------------------------------------------------------------------

    @Override
    public void didOpen(DidOpenTextDocumentParams params) {
        opened.add(params);
    }

    @Override
    public void didChange(DidChangeTextDocumentParams params) {
        changed.add(params);
    }

    /** Every {@code workspace/didRenameFiles}, in order. */
    public final List<org.eclipse.lsp4j.RenameFilesParams> renamedFiles = new CopyOnWriteArrayList<>();

    /** Every {@code workspace/didDeleteFiles}, in order. */
    public final List<org.eclipse.lsp4j.DeleteFilesParams> deletedFiles = new CopyOnWriteArrayList<>();

    @Override
    public void didRenameFiles(org.eclipse.lsp4j.RenameFilesParams params) {
        renamedFiles.add(params);
    }

    @Override
    public void didDeleteFiles(org.eclipse.lsp4j.DeleteFilesParams params) {
        deletedFiles.add(params);
    }

    @Override
    public void didClose(DidCloseTextDocumentParams params) {
        closed.add(params);
    }

    @Override
    public void didSave(DidSaveTextDocumentParams params) {
        saved.add(params);
    }

    @Override
    public CompletableFuture<SignatureHelp> signatureHelp(SignatureHelpParams params) {
        signatureHelps.add(params);
        return signatureHelpFuture != null
                ? signatureHelpFuture
                : CompletableFuture.completedFuture(signatureHelpResponse);
    }

    /** The colours {@code textDocument/documentColor} answers with. */
    public List<ColorInformation> documentColorResponse = List.of();

    /** Each {@code textDocument/colorPresentation} asked, in order. */
    public final List<ColorPresentationParams> colorPresentations = new CopyOnWriteArrayList<>();

    /** Answers {@code textDocument/colorPresentation} per request; none by default. */
    public volatile Function<ColorPresentationParams, List<ColorPresentation>> colorPresentationHandler =
            params -> List.of();

    @Override
    public CompletableFuture<List<ColorInformation>> documentColor(DocumentColorParams params) {
        return answer(documentColorResponse);
    }

    @Override
    public CompletableFuture<List<ColorPresentation>> colorPresentation(ColorPresentationParams params) {
        colorPresentations.add(params);
        return CompletableFuture.completedFuture(colorPresentationHandler.apply(params));
    }

    /** The links {@code textDocument/documentLink} answers with; resolve fills a missing target from data. */
    public List<DocumentLink> documentLinkResponse = List.of();

    @Override
    public CompletableFuture<List<DocumentLink>> documentLink(DocumentLinkParams params) {
        return answer(documentLinkResponse);
    }

    @Override
    public CompletableFuture<DocumentLink> documentLinkResolve(DocumentLink link) {
        var resolved = new DocumentLink(link.getRange(), String.valueOf(link.getData()));
        return CompletableFuture.completedFuture(resolved);
    }

    public final List<CodeLensParams> codeLenses = new CopyOnWriteArrayList<>();
    /** The lenses {@code codeLens/resolve} was asked about, in order. */
    public final List<CodeLens> resolvedCodeLenses = new CopyOnWriteArrayList<>();
    /** Unresolved lenses; resolve gives each one "N references" from the number in its {@code data}. */
    public List<CodeLens> codeLensResponse = List.of();

    @Override
    public CompletableFuture<List<? extends CodeLens>> codeLens(CodeLensParams params) {
        codeLenses.add(params);
        return answer(codeLensResponse);
    }

    @Override
    public CompletableFuture<CodeLens> resolveCodeLens(CodeLens unresolved) {
        resolvedCodeLenses.add(unresolved);
        var resolved = new CodeLens(unresolved.getRange(), null, unresolved.getData());
        resolved.setCommand(new Command(unresolved.getData() + " references", "java.show.references"));
        return answer(resolved);
    }

    @Override
    public CompletableFuture<List<InlineValue>> inlineValue(InlineValueParams params) {
        inlineValues.add(params);
        var handler = inlineValueHandler;
        return handler != null ? handler.apply(params) : answer(inlineValueResponse);
    }

    @Override
    public CompletableFuture<List<InlayHint>> inlayHint(InlayHintParams params) {
        inlayHints.add(params);
        return answer(inlayHintResponse);
    }

    @Override
    public CompletableFuture<SemanticTokens> semanticTokensRange(SemanticTokensRangeParams params) {
        semanticRanges.add(params);
        return answer(semanticTokensResponse);
    }

    @Override
    public CompletableFuture<SemanticTokens> semanticTokensFull(SemanticTokensParams params) {
        semanticFulls.add(params);
        return answer(semanticTokensResponse);
    }

    @Override
    public CompletableFuture<Either<List<CompletionItem>, CompletionList>> completion(CompletionParams params) {
        completions.add(params);
        return completionFuture != null
                ? completionFuture
                : CompletableFuture.completedFuture(Either.forLeft(List.of()));
    }

    @Override
    public CompletableFuture<Hover> hover(HoverParams params) {
        hovers.add(params);
        if (hoverFuture != null) {
            return hoverFuture;
        }
        return failEverything ? failed() : CompletableFuture.completedFuture(hoverResponse);
    }

    @Override
    public CompletableFuture<LinkedEditingRanges> linkedEditingRange(LinkedEditingRangeParams params) {
        linkedEditingRanges.add(params);
        return failEverything ? failed() : answer(linkedEditingResponse);
    }

    @Override
    public CompletableFuture<List<? extends DocumentHighlight>> documentHighlight(DocumentHighlightParams params) {
        highlights.add(params);
        return failEverything ? failed() : answer(highlightResponse);
    }

    // --- textDocument/inlineCompletion (LSP 3.18) --------------------------------------------------------------

    /** Every inline-completion request, in arrival order (thread-safe: a wired fake hears it on LSP4J's thread). */
    public final List<InlineCompletionParams> inlineCompletions = new CopyOnWriteArrayList<>();

    /** What {@code textDocument/inlineCompletion} answers with: an array (left) or a list (right); null for none. */
    public volatile Either<List<InlineCompletionItem>, InlineCompletionList> inlineCompletionResponse;

    /** When set, inline-completion requests are recorded and kept open in {@link #heldInline} (a slow AI server). */
    public volatile boolean holdInlineCompletions;

    public final List<CompletableFuture<Either<List<InlineCompletionItem>, InlineCompletionList>>> heldInline =
            new CopyOnWriteArrayList<>();

    @Override
    public CompletableFuture<Either<List<InlineCompletionItem>, InlineCompletionList>> inlineCompletion(
            InlineCompletionParams params) {
        inlineCompletions.add(params);
        if (holdInlineCompletions) {
            var open = new CompletableFuture<Either<List<InlineCompletionItem>, InlineCompletionList>>();
            heldInline.add(open);
            return open;
        }
        return failEverything ? failed() : CompletableFuture.completedFuture(inlineCompletionResponse);
    }

    @Override
    public CompletableFuture<List<Either<Command, CodeAction>>> codeAction(CodeActionParams params) {
        codeActions.add(params);
        return failEverything ? failed() : CompletableFuture.completedFuture(codeActionResponse);
    }

    @Override
    public CompletableFuture<List<? extends TextEdit>> formatting(DocumentFormattingParams params) {
        formattings.add(params);
        Runnable before = beforeFormattingReply;
        if (before != null) {
            before.run(); // e.g. bash-language-server logging shfmt's parse error, then answering with nothing
        }
        return failEverything ? failed() : CompletableFuture.completedFuture(formattingResponse);
    }

    @Override
    public CompletableFuture<Either<List<? extends Location>, List<? extends LocationLink>>> definition(
            DefinitionParams params) {
        definitions.add(params);
        if (holdDefinitions) {
            CompletableFuture<Either<List<? extends Location>, List<? extends LocationLink>>> open =
                    new CompletableFuture<>();
            held.add(open);
            return open;
        }
        if (definitionHandler != null && !failEverything) {
            return CompletableFuture.completedFuture(Either.forLeft(definitionHandler.apply(params)));
        }
        if (definitionLinksResponse != null && !failEverything) {
            return CompletableFuture.completedFuture(Either.forRight(definitionLinksResponse));
        }
        return failEverything ? failed() : CompletableFuture.completedFuture(Either.forLeft(definitionResponse));
    }

    @Override
    public CompletableFuture<Either<List<? extends Location>, List<? extends LocationLink>>> implementation(
            ImplementationParams params) {
        implementations.add(params);
        return failEverything ? failed() : CompletableFuture.completedFuture(Either.forLeft(implementationResponse));
    }

    @Override
    public CompletableFuture<Either<List<? extends Location>, List<? extends LocationLink>>> typeDefinition(
            TypeDefinitionParams params) {
        typeDefinitions.add(params);
        return failEverything ? failed() : CompletableFuture.completedFuture(Either.forLeft(typeDefinitionResponse));
    }

    @Override
    public CompletableFuture<Either<List<? extends Location>, List<? extends LocationLink>>> declaration(
            DeclarationParams params) {
        declarations.add(params);
        return failEverything ? failed() : CompletableFuture.completedFuture(Either.forLeft(declarationResponse));
    }

    @Override
    public CompletableFuture<List<? extends TextEdit>> onTypeFormatting(DocumentOnTypeFormattingParams params) {
        onTypeFormattings.add(params);
        return failEverything ? failed() : CompletableFuture.completedFuture(onTypeFormattingResponse);
    }

    @Override
    public CompletableFuture<List<? extends Location>> references(ReferenceParams params) {
        references.add(params);
        return failEverything ? failed() : CompletableFuture.completedFuture(referenceResponse);
    }

    @Override
    public CompletableFuture<List<Either<SymbolInformation, DocumentSymbol>>> documentSymbol(
            DocumentSymbolParams params) {
        documentSymbols.add(params);
        if (documentSymbolFault) {
            return CompletableFuture.failedFuture(new ResponseErrorException(new ResponseError(
                    ResponseErrorCode.InternalError,
                    "Internal error.",
                    "java.lang.NoClassDefFoundError: com/google/common/cache/CacheBuilder")));
        }
        var byUri = params.getTextDocument() == null
                ? null
                : documentSymbolByUri.get(params.getTextDocument().getUri());
        return failEverything ? failed() : answer(byUri != null ? byUri : documentSymbolResponse);
    }

    @Override
    public CompletableFuture<Either3<Range, PrepareRenameResult, PrepareRenameDefaultBehavior>> prepareRename(
            PrepareRenameParams params) {
        prepareRenames.add(params);
        return failEverything ? failed() : CompletableFuture.completedFuture(prepareRenameResponse);
    }

    @Override
    public CompletableFuture<WorkspaceEdit> rename(RenameParams params) {
        renames.add(params);
        return failEverything ? failed() : CompletableFuture.completedFuture(renameResponse);
    }

    /** A future that completes exceptionally, as a real transport failure would. */
    public final List<DocumentDiagnosticParams> diagnosticPulls = new CopyOnWriteArrayList<>();
    /** The report {@code textDocument/diagnostic} answers with (null unless a test sets it). */
    public DocumentDiagnosticReport diagnosticResponse;

    @Override
    public CompletableFuture<DocumentDiagnosticReport> diagnostic(DocumentDiagnosticParams params) {
        diagnosticPulls.add(params);
        return failEverything ? failed() : answer(diagnosticResponse);
    }

    private static <T> CompletableFuture<T> failed() {
        return CompletableFuture.failedFuture(new IllegalStateException("simulated transport failure"));
    }

    @Override
    public CompletableFuture<List<? extends TextEdit>> rangeFormatting(DocumentRangeFormattingParams params) {
        rangeFormattings.add(params);
        return CompletableFuture.completedFuture(formattingResponse);
    }

    // --- hierarchies, resolves and the other answers a coordinator flow needs --------------------------

    public List<Either<Command, CodeAction>> codeActionResponse = List.of();
    public List<DocumentHighlight> highlightResponse = List.of();
    public LinkedEditingRanges linkedEditingResponse;
    public Hover hoverResponse;
    /** When set, {@code textDocument/definition} answers in the {@code LocationLink} shape instead. */
    public List<LocationLink> definitionLinksResponse;
    /** When set, {@code workspace/symbol} answers in the older {@code SymbolInformation} shape instead. */
    public List<SymbolInformation> symbolInformationResponse;
    /** When set, {@code semanticTokens/full/delta} answers with it rather than with a full set. */
    public Either<SemanticTokens, SemanticTokensDelta> semanticDeltaResponse;

    public final List<CodeAction> resolvedCodeActions = new CopyOnWriteArrayList<>();
    /** What {@code codeAction/resolve} answers with; identity (the unresolved action) when null. */
    public volatile UnaryOperator<CodeAction> codeActionResolver;

    @Override
    public CompletableFuture<CodeAction> resolveCodeAction(CodeAction unresolved) {
        resolvedCodeActions.add(unresolved);
        if (failEverything) {
            return failed();
        }
        var resolver = codeActionResolver;
        try { // a resolver that throws is a server answering with an error
            return CompletableFuture.completedFuture(resolver == null ? unresolved : resolver.apply(unresolved));
        } catch (RuntimeException e) {
            return CompletableFuture.failedFuture(e);
        }
    }

    public final List<CompletionItem> resolvedCompletions = new CopyOnWriteArrayList<>();
    /** What {@code completionItem/resolve} answers with; identity (the unresolved item) when null. */
    public volatile UnaryOperator<CompletionItem> completionResolver;

    @Override
    public CompletableFuture<CompletionItem> resolveCompletionItem(CompletionItem unresolved) {
        resolvedCompletions.add(unresolved);
        if (failEverything) {
            return failed();
        }
        var resolver = completionResolver;
        return CompletableFuture.completedFuture(resolver == null ? unresolved : resolver.apply(unresolved));
    }

    public final List<CallHierarchyPrepareParams> callHierarchyPrepares = new CopyOnWriteArrayList<>();
    public final List<CallHierarchyItem> incomingCallRequests = new CopyOnWriteArrayList<>();
    public final List<CallHierarchyItem> outgoingCallRequests = new CopyOnWriteArrayList<>();
    public List<CallHierarchyItem> callHierarchyResponse = List.of();
    public List<CallHierarchyIncomingCall> incomingCallsResponse = List.of();
    public List<CallHierarchyOutgoingCall> outgoingCallsResponse = List.of();

    @Override
    public CompletableFuture<List<CallHierarchyItem>> prepareCallHierarchy(CallHierarchyPrepareParams params) {
        callHierarchyPrepares.add(params);
        return failEverything ? failed() : CompletableFuture.completedFuture(callHierarchyResponse);
    }

    @Override
    public CompletableFuture<List<CallHierarchyIncomingCall>> callHierarchyIncomingCalls(
            CallHierarchyIncomingCallsParams params) {
        incomingCallRequests.add(params.getItem());
        return failEverything ? failed() : CompletableFuture.completedFuture(incomingCallsResponse);
    }

    @Override
    public CompletableFuture<List<CallHierarchyOutgoingCall>> callHierarchyOutgoingCalls(
            CallHierarchyOutgoingCallsParams params) {
        outgoingCallRequests.add(params.getItem());
        return failEverything ? failed() : CompletableFuture.completedFuture(outgoingCallsResponse);
    }

    public final List<TypeHierarchyPrepareParams> typeHierarchyPrepares = new CopyOnWriteArrayList<>();
    public final List<TypeHierarchyItem> supertypeRequests = new CopyOnWriteArrayList<>();
    public final List<TypeHierarchyItem> subtypeRequests = new CopyOnWriteArrayList<>();
    public List<TypeHierarchyItem> typeHierarchyResponse = List.of();
    /** When set, answers each prepare by its document and position, ahead of {@link #typeHierarchyResponse}. */
    public volatile java.util.function.@org.jspecify.annotations.Nullable Function<
                    TypeHierarchyPrepareParams, List<TypeHierarchyItem>>
            typeHierarchyHandler;

    public List<TypeHierarchyItem> supertypesResponse = List.of();
    /** Per type name, ahead of {@link #supertypesResponse}: a hierarchy several levels deep. */
    public final Map<String, List<TypeHierarchyItem>> supertypesByName = new ConcurrentHashMap<>();

    public List<TypeHierarchyItem> subtypesResponse = List.of();

    @Override
    public CompletableFuture<List<TypeHierarchyItem>> prepareTypeHierarchy(TypeHierarchyPrepareParams params) {
        typeHierarchyPrepares.add(params);
        var handler = typeHierarchyHandler;
        return failEverything
                ? failed()
                : CompletableFuture.completedFuture(handler != null ? handler.apply(params) : typeHierarchyResponse);
    }

    @Override
    public CompletableFuture<List<TypeHierarchyItem>> typeHierarchySupertypes(TypeHierarchySupertypesParams params) {
        supertypeRequests.add(params.getItem());
        List<TypeHierarchyItem> byName = supertypesByName.get(params.getItem().getName());
        return failEverything
                ? failed()
                : CompletableFuture.completedFuture(byName != null ? byName : supertypesResponse);
    }

    @Override
    public CompletableFuture<List<TypeHierarchyItem>> typeHierarchySubtypes(TypeHierarchySubtypesParams params) {
        subtypeRequests.add(params.getItem());
        return failEverything ? failed() : CompletableFuture.completedFuture(subtypesResponse);
    }

    // --- WorkspaceService --------------------------------------------------------------------------

    @Override
    public void didChangeConfiguration(DidChangeConfigurationParams params) {
        configurations.add(params);
    }

    /** Every {@code workspace/didChangeWorkspaceFolders} received. */
    public final List<DidChangeWorkspaceFoldersParams> workspaceFolderChanges = new CopyOnWriteArrayList<>();

    @Override
    public void didChangeWorkspaceFolders(DidChangeWorkspaceFoldersParams params) {
        workspaceFolderChanges.add(params);
    }

    /** What {@code workspace/willRenameFiles} answers (null: no edit). */
    public volatile WorkspaceEdit willRenameResponse;

    /** Whether {@code workspace/willRenameFiles} fails, as a timed-out or refused request does. */
    public volatile boolean willRenameFails;

    @Override
    public CompletableFuture<WorkspaceEdit> willRenameFiles(RenameFilesParams params) {
        if (willRenameFails) {
            return CompletableFuture.failedFuture(new IllegalStateException("no answer"));
        }
        return CompletableFuture.completedFuture(willRenameResponse);
    }

    /** Every file event the client sent, as "Type uri". */
    public List<String> fileEvents() {
        List<String> out = new ArrayList<>();
        for (DidChangeWatchedFilesParams p : new ArrayList<>(watchedFiles)) {
            p.getChanges().forEach(e -> out.add(e.getType() + " " + e.getUri()));
        }
        return out;
    }

    @Override
    public void didChangeWatchedFiles(DidChangeWatchedFilesParams params) {
        watchedFiles.add(params);
    }

    @Override
    public CompletableFuture<Either<List<? extends SymbolInformation>, List<? extends WorkspaceSymbol>>> symbol(
            WorkspaceSymbolParams params) {
        workspaceSymbols.add(params);
        var handler = workspaceSymbolHandler;
        if (handler != null) {
            return handler.apply(params);
        }
        if (symbolInformationResponse != null && !failEverything) {
            return CompletableFuture.completedFuture(Either.forLeft(symbolInformationResponse));
        }
        return failEverything ? failed() : CompletableFuture.completedFuture(Either.forRight(workspaceSymbolResponse));
    }

    @Override
    public CompletableFuture<WorkspaceSymbol> resolveWorkspaceSymbol(WorkspaceSymbol unresolved) {
        resolvedWorkspaceSymbols.add(unresolved);
        var resolver = workspaceSymbolResolver;
        return resolver == null ? failed() : CompletableFuture.completedFuture(resolver.apply(unresolved));
    }

    @Override
    public CompletableFuture<Object> executeCommand(ExecuteCommandParams params) {
        executedCommands.add(params);
        var pendingAnswer = executeCommandPending;
        if (pendingAnswer != null) {
            return pendingAnswer;
        }
        var handler = executeCommandHandler;
        if (handler != null && !failEverything) {
            return CompletableFuture.completedFuture(handler.apply(params));
        }
        return failEverything ? failed() : CompletableFuture.completedFuture(executeCommandResponse);
    }

    /** Every {@code workspace/diagnostic} request, in order. */
    public final List<WorkspaceDiagnosticParams> workspaceDiagnosticPulls =
            new java.util.concurrent.CopyOnWriteArrayList<>();

    /** The futures handed back for them, in the same order: a test answers, fails or checks the cancel of each. */
    public final List<CompletableFuture<WorkspaceDiagnosticReport>> workspaceDiagnosticReplies =
            new java.util.concurrent.CopyOnWriteArrayList<>();

    /** {@code workspace/diagnostic}: held open (a long poll) until the test completes its future. */
    @Override
    public CompletableFuture<WorkspaceDiagnosticReport> diagnostic(WorkspaceDiagnosticParams params) {
        workspaceDiagnosticPulls.add(params);
        var reply = new CompletableFuture<WorkspaceDiagnosticReport>();
        workspaceDiagnosticReplies.add(reply);
        return reply;
    }
}
