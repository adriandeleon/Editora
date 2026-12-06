package com.editora.lsp;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

import javafx.application.Platform;

import com.editora.i18n.Messages;
import com.editora.install.WebServerInstall;
import com.editora.process.BusyExecutable;
import com.editora.process.ExecSpec;
import com.editora.process.ExecTarget;
import com.editora.process.ExecTargets;
import com.editora.process.ProcessRegistry;
import com.editora.process.ProcessRunner;
import com.editora.vfs.Vfs;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import org.eclipse.lsp4j.ApplyWorkspaceEditParams;
import org.eclipse.lsp4j.ApplyWorkspaceEditResponse;
import org.eclipse.lsp4j.CallHierarchyCapabilities;
import org.eclipse.lsp4j.CallHierarchyIncomingCall;
import org.eclipse.lsp4j.CallHierarchyIncomingCallsParams;
import org.eclipse.lsp4j.CallHierarchyItem;
import org.eclipse.lsp4j.CallHierarchyOutgoingCall;
import org.eclipse.lsp4j.CallHierarchyOutgoingCallsParams;
import org.eclipse.lsp4j.CallHierarchyPrepareParams;
import org.eclipse.lsp4j.ClientCapabilities;
import org.eclipse.lsp4j.CodeAction;
import org.eclipse.lsp4j.CodeActionCapabilities;
import org.eclipse.lsp4j.CodeActionContext;
import org.eclipse.lsp4j.CodeActionKindCapabilities;
import org.eclipse.lsp4j.CodeActionLiteralSupportCapabilities;
import org.eclipse.lsp4j.CodeActionOptions;
import org.eclipse.lsp4j.CodeActionParams;
import org.eclipse.lsp4j.CodeActionResolveSupportCapabilities;
import org.eclipse.lsp4j.CodeLens;
import org.eclipse.lsp4j.CodeLensCapabilities;
import org.eclipse.lsp4j.CodeLensParams;
import org.eclipse.lsp4j.CodeLensWorkspaceCapabilities;
import org.eclipse.lsp4j.ColorInformation;
import org.eclipse.lsp4j.ColorPresentation;
import org.eclipse.lsp4j.ColorPresentationParams;
import org.eclipse.lsp4j.ColorProviderCapabilities;
import org.eclipse.lsp4j.Command;
import org.eclipse.lsp4j.CompletionCapabilities;
import org.eclipse.lsp4j.CompletionContext;
import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionItemCapabilities;
import org.eclipse.lsp4j.CompletionItemInsertTextModeSupportCapabilities;
import org.eclipse.lsp4j.CompletionItemResolveSupportCapabilities;
import org.eclipse.lsp4j.CompletionList;
import org.eclipse.lsp4j.CompletionListCapabilities;
import org.eclipse.lsp4j.CompletionOptions;
import org.eclipse.lsp4j.CompletionParams;
import org.eclipse.lsp4j.CompletionTriggerKind;
import org.eclipse.lsp4j.ConfigurationItem;
import org.eclipse.lsp4j.ConfigurationParams;
import org.eclipse.lsp4j.DeclarationCapabilities;
import org.eclipse.lsp4j.DeclarationParams;
import org.eclipse.lsp4j.DefinitionCapabilities;
import org.eclipse.lsp4j.DefinitionParams;
import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.DiagnosticCapabilities;
import org.eclipse.lsp4j.DiagnosticRegistrationOptions;
import org.eclipse.lsp4j.DiagnosticTag;
import org.eclipse.lsp4j.DiagnosticWorkspaceCapabilities;
import org.eclipse.lsp4j.DiagnosticsTagSupport;
import org.eclipse.lsp4j.DidChangeConfigurationCapabilities;
import org.eclipse.lsp4j.DidChangeConfigurationParams;
import org.eclipse.lsp4j.DidChangeTextDocumentParams;
import org.eclipse.lsp4j.DidChangeWatchedFilesCapabilities;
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
import org.eclipse.lsp4j.DocumentHighlightCapabilities;
import org.eclipse.lsp4j.DocumentHighlightParams;
import org.eclipse.lsp4j.DocumentLink;
import org.eclipse.lsp4j.DocumentLinkCapabilities;
import org.eclipse.lsp4j.DocumentLinkParams;
import org.eclipse.lsp4j.DocumentOnTypeFormattingOptions;
import org.eclipse.lsp4j.DocumentOnTypeFormattingParams;
import org.eclipse.lsp4j.DocumentRangeFormattingParams;
import org.eclipse.lsp4j.DocumentSymbol;
import org.eclipse.lsp4j.DocumentSymbolCapabilities;
import org.eclipse.lsp4j.DocumentSymbolParams;
import org.eclipse.lsp4j.ExecuteCommandCapabilities;
import org.eclipse.lsp4j.ExecuteCommandOptions;
import org.eclipse.lsp4j.ExecuteCommandParams;
import org.eclipse.lsp4j.FileEvent;
import org.eclipse.lsp4j.FileOperationsWorkspaceCapabilities;
import org.eclipse.lsp4j.FileRename;
import org.eclipse.lsp4j.FoldingRange;
import org.eclipse.lsp4j.FoldingRangeCapabilities;
import org.eclipse.lsp4j.FoldingRangeRequestParams;
import org.eclipse.lsp4j.FoldingRangeWorkspaceCapabilities;
import org.eclipse.lsp4j.FormattingCapabilities;
import org.eclipse.lsp4j.FormattingOptions;
import org.eclipse.lsp4j.Hover;
import org.eclipse.lsp4j.HoverCapabilities;
import org.eclipse.lsp4j.HoverParams;
import org.eclipse.lsp4j.ImplementationCapabilities;
import org.eclipse.lsp4j.ImplementationParams;
import org.eclipse.lsp4j.InitializeParams;
import org.eclipse.lsp4j.InitializedParams;
import org.eclipse.lsp4j.InlayHint;
import org.eclipse.lsp4j.InlayHintCapabilities;
import org.eclipse.lsp4j.InlayHintParams;
import org.eclipse.lsp4j.InlayHintWorkspaceCapabilities;
import org.eclipse.lsp4j.InlineCompletionCapabilities;
import org.eclipse.lsp4j.InlineCompletionContext;
import org.eclipse.lsp4j.InlineCompletionItem;
import org.eclipse.lsp4j.InlineCompletionList;
import org.eclipse.lsp4j.InlineCompletionParams;
import org.eclipse.lsp4j.InlineValue;
import org.eclipse.lsp4j.InlineValueCapabilities;
import org.eclipse.lsp4j.InlineValueContext;
import org.eclipse.lsp4j.InlineValueParams;
import org.eclipse.lsp4j.InlineValueWorkspaceCapabilities;
import org.eclipse.lsp4j.InsertTextMode;
import org.eclipse.lsp4j.LinkedEditingRangeCapabilities;
import org.eclipse.lsp4j.LinkedEditingRangeParams;
import org.eclipse.lsp4j.LinkedEditingRanges;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.LocationLink;
import org.eclipse.lsp4j.MessageActionItem;
import org.eclipse.lsp4j.MessageParams;
import org.eclipse.lsp4j.MessageType;
import org.eclipse.lsp4j.OnTypeFormattingCapabilities;
import org.eclipse.lsp4j.ParameterInformationCapabilities;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PrepareRenameDefaultBehavior;
import org.eclipse.lsp4j.PrepareRenameParams;
import org.eclipse.lsp4j.PrepareRenameResult;
import org.eclipse.lsp4j.PreviousResultId;
import org.eclipse.lsp4j.ProgressParams;
import org.eclipse.lsp4j.PublishDiagnosticsCapabilities;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.RangeFormattingCapabilities;
import org.eclipse.lsp4j.ReferenceContext;
import org.eclipse.lsp4j.ReferenceParams;
import org.eclipse.lsp4j.ReferencesCapabilities;
import org.eclipse.lsp4j.Registration;
import org.eclipse.lsp4j.RegistrationParams;
import org.eclipse.lsp4j.RenameCapabilities;
import org.eclipse.lsp4j.RenameFilesParams;
import org.eclipse.lsp4j.RenameOptions;
import org.eclipse.lsp4j.RenameParams;
import org.eclipse.lsp4j.ResourceOperationKind;
import org.eclipse.lsp4j.SelectionRange;
import org.eclipse.lsp4j.SelectionRangeCapabilities;
import org.eclipse.lsp4j.SelectionRangeParams;
import org.eclipse.lsp4j.SemanticTokenModifiers;
import org.eclipse.lsp4j.SemanticTokenTypes;
import org.eclipse.lsp4j.SemanticTokens;
import org.eclipse.lsp4j.SemanticTokensCapabilities;
import org.eclipse.lsp4j.SemanticTokensClientCapabilitiesRequests;
import org.eclipse.lsp4j.SemanticTokensClientCapabilitiesRequestsFull;
import org.eclipse.lsp4j.SemanticTokensDelta;
import org.eclipse.lsp4j.SemanticTokensDeltaParams;
import org.eclipse.lsp4j.SemanticTokensParams;
import org.eclipse.lsp4j.SemanticTokensRangeParams;
import org.eclipse.lsp4j.SemanticTokensWithRegistrationOptions;
import org.eclipse.lsp4j.SemanticTokensWorkspaceCapabilities;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.ShowMessageRequestParams;
import org.eclipse.lsp4j.SignatureHelp;
import org.eclipse.lsp4j.SignatureHelpCapabilities;
import org.eclipse.lsp4j.SignatureHelpContext;
import org.eclipse.lsp4j.SignatureHelpOptions;
import org.eclipse.lsp4j.SignatureHelpParams;
import org.eclipse.lsp4j.SignatureHelpTriggerKind;
import org.eclipse.lsp4j.SignatureInformationCapabilities;
import org.eclipse.lsp4j.SymbolCapabilities;
import org.eclipse.lsp4j.SymbolInformation;
import org.eclipse.lsp4j.SynchronizationCapabilities;
import org.eclipse.lsp4j.TextDocumentClientCapabilities;
import org.eclipse.lsp4j.TextDocumentContentChangeEvent;
import org.eclipse.lsp4j.TextDocumentIdentifier;
import org.eclipse.lsp4j.TextDocumentItem;
import org.eclipse.lsp4j.TextDocumentPositionParams;
import org.eclipse.lsp4j.TextDocumentSyncKind;
import org.eclipse.lsp4j.TextEdit;
import org.eclipse.lsp4j.TypeDefinitionCapabilities;
import org.eclipse.lsp4j.TypeDefinitionParams;
import org.eclipse.lsp4j.TypeHierarchyCapabilities;
import org.eclipse.lsp4j.TypeHierarchyItem;
import org.eclipse.lsp4j.TypeHierarchyPrepareParams;
import org.eclipse.lsp4j.TypeHierarchySubtypesParams;
import org.eclipse.lsp4j.TypeHierarchySupertypesParams;
import org.eclipse.lsp4j.UnregistrationParams;
import org.eclipse.lsp4j.VersionedTextDocumentIdentifier;
import org.eclipse.lsp4j.WindowClientCapabilities;
import org.eclipse.lsp4j.WorkDoneProgressBegin;
import org.eclipse.lsp4j.WorkDoneProgressCreateParams;
import org.eclipse.lsp4j.WorkDoneProgressEnd;
import org.eclipse.lsp4j.WorkDoneProgressReport;
import org.eclipse.lsp4j.WorkspaceClientCapabilities;
import org.eclipse.lsp4j.WorkspaceDiagnosticParams;
import org.eclipse.lsp4j.WorkspaceDiagnosticReport;
import org.eclipse.lsp4j.WorkspaceDiagnosticReportPartialResult;
import org.eclipse.lsp4j.WorkspaceEdit;
import org.eclipse.lsp4j.WorkspaceEditCapabilities;
import org.eclipse.lsp4j.WorkspaceFolder;
import org.eclipse.lsp4j.WorkspaceFoldersChangeEvent;
import org.eclipse.lsp4j.WorkspaceSymbol;
import org.eclipse.lsp4j.WorkspaceSymbolParams;
import org.eclipse.lsp4j.jsonrpc.Launcher;
import org.eclipse.lsp4j.jsonrpc.ResponseErrorException;
import org.eclipse.lsp4j.jsonrpc.json.MessageJsonHandler;
import org.eclipse.lsp4j.jsonrpc.json.StreamMessageConsumer;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.eclipse.lsp4j.jsonrpc.messages.Either3;
import org.eclipse.lsp4j.launch.LSPLauncher;
import org.eclipse.lsp4j.services.LanguageClient;
import org.eclipse.lsp4j.services.LanguageServer;
import org.jspecify.annotations.Nullable;

/**
 * One external language-server process for a single workspace {@code root}, driven over stdio via LSP4J.
 * Handles {@code initialize}/{@code initialized}, document synchronization (full-text), and the request
 * subset Phase 1 needs (completion/hover/definition/references). Implements {@link LanguageClient} so it
 * receives {@code publishDiagnostics}/log/show-message notifications.
 *
 * <p>Pure of JavaFX: callbacks fire on LSP4J's reader thread, so the caller ({@link LspManager}) marshals
 * results to the FX thread. Requests sent before {@code initialize} completes are queued and flushed once
 * the server is ready. Not started in the constructor — call {@link #start()}.
 */
final class LanguageServerSession implements LanguageClient {

    private static final Logger LOG = Logger.getLogger(LanguageServerSession.class.getName());

    private final String serverId;
    private volatile List<String> command;
    /** {@link #command} as configured, before {@code configureStart} resolves it. */
    private final List<String> specCommand;

    private final Path root;
    private final Consumer<PublishDiagnosticsParams> onDiagnostics;
    /** Server status sink: {@code accept(type, message)} — type is a JDT LS {@code language/status} type
     *  (e.g. "Starting"/"ServiceReady"/"Error") or "Message" for {@code window/showMessage}. */
    private final BiConsumer<String, String> onStatus;
    /** Server-specific {@code initialize.initializationOptions} (e.g. jdtls {@code {"bundles":[…]}} to
     *  load the java-debug plugin); null for the default. */
    private volatile Supplier<Object> initializationOptionsSupplier;

    private final ExecutorService executor = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "lsp-session");
        t.setDaemon(true);
        return t;
    });
    /**
     * How this server names documents. Every {@code String uri} parameter below is a document <em>key</em>
     * (what {@code LspManager} routes by); it becomes the server's URI only where a request is built.
     */
    private volatile WireUris uris = WireUris.LOCAL;

    /**
     * Documents the server is shown as another file, with their text rewritten on the wire (key → that
     * file's URI, key → the rewrite) — see {@link #alias}. Kept apart from {@link #shadows}, which holds the
     * editor's own text: that is what an edit the server sends back is checked against.
     */
    private final Map<String, String> aliasUris = new ConcurrentHashMap<>();

    private final Map<String, UnaryOperator<String>> aliasTexts = new ConcurrentHashMap<>();
    /** {@link #uris} with the {@link #aliasUris} on top; what every request and reply goes through. */
    private final WireUris named = WireUris.aliasing(() -> uris, aliasUris);

    private final Map<String, Integer> versions = new ConcurrentHashMap<>();
    /** Per-document shadow of the text the server last received — the diff base for incremental sync
     *  (#678). Invariant: after every send, {@code shadows.get(uri)} equals the server's document. */
    private final Map<String, String> shadows = new ConcurrentHashMap<>();
    /** Incremental sends since the last full resync, per document (the divergence safety net, #678). */
    private final Map<String, Integer> sendsSinceResync = new ConcurrentHashMap<>();
    /** Active JDT legacy progress ids; intermediate reports are intentionally coalesced like standard
     *  {@code $/progress} reports so a cold import cannot flood the FX queue. */
    private final Set<String> jdtProgressIds = ConcurrentHashMap.newKeySet();

    /** Every {@code RESYNC_EVERY}-th change goes out as a full-text event even under incremental sync — a
     *  cheap safety net: if shadow and server ever diverged, every later delta would corrupt the server's
     *  copy silently and forever; a periodic full write re-converges them (#678). */
    private static final int RESYNC_EVERY = 256;

    private final List<Pending> pending = new ArrayList<>();

    // volatile: start() runs off the FX thread (#407) and must NOT hold the `this` monitor during the fork (that
    // would block whenReady()'s synchronized check on the FX thread, re-introducing the stall). volatile safely
    // publishes these to the FX reader (ready()) and the launcher's drain thread instead of the monitor.
    private volatile @Nullable Process process;
    private volatile @Nullable LanguageServer server;

    /** The server proxy; set by {@link #start()} before anything is sent and never cleared. */
    private LanguageServer server() {
        LanguageServer s = server;
        if (s == null) {
            throw new IllegalStateException("language server not started");
        }
        return s;
    }

    /** The LSP4J launcher, kept for {@link #rawRequest} (custom, non-standard requests like jdtls's
     *  {@code java/classFileContents}, which the typed {@link LanguageServer} proxy can't express). */
    private volatile @Nullable Launcher<LanguageServer> launcher;
    /** The ordered writer between LSP4J and the server's stdin; null for an in-process test server. */
    private volatile @Nullable AsyncPipeWriter writer;

    private volatile boolean initialized;
    /** Set only after a complete initialize response. Distinguishes a corrupt-startup failure from a
     *  later crash so the manager can safely discard only an unusable jdtls cache. */
    private volatile boolean initializedOnce;

    /** Whether the clients have been told this session died ({@link #markDead} runs their callbacks once). */
    private final AtomicBoolean deadReported = new AtomicBoolean();

    /**
     * Where a session is in its life. It only moves forward ({@code STARTING → READY → DEAD → DISPOSED}, steps may be
     * skipped), and only in {@link #moveTo}: whether a session is dead or disposed is decided there and nowhere else.
     * {@link #isInitialized()} stays the handshake's own flag (a disposed session that was ready still reads
     * initialized, which {@link #dispose()} needs to shut it down the way the protocol asks).
     */
    enum Phase {
        /** Made, its {@code initialize} not answered yet. */
        STARTING,
        /** Answered {@code initialize}: serves requests. */
        READY,
        /** Died on its own (crash, failed handshake) and was not disposed first. */
        DEAD,
        /** Torn down by {@link #dispose()}; final. */
        DISPOSED
    }

    private final AtomicReference<Phase> phase = new AtomicReference<>(Phase.STARTING);

    /**
     * The one transition of {@link #phase}: moves to {@code next} when that is forward of where the session is,
     * atomically; a move back or sideways is ignored. Returns whether it moved.
     */
    private boolean moveTo(Phase next) {
        while (true) {
            Phase now = phase.get();
            if (now.ordinal() >= next.ordinal()) {
                return false;
            }
            if (phase.compareAndSet(now, next)) {
                return true;
            }
        }
    }

    /** Where this session is in its life (see {@link Phase}). */
    Phase phase() {
        return phase.get();
    }

    /** Whether this session can never serve again: it died, or it was disposed. */
    boolean ended() {
        return phase.get().ordinal() >= Phase.DEAD.ordinal();
    }

    /**
     * Completes once this session's server process has gone, or once it is certain none will be forked: start()
     * returned without one, or the session was disposed before start() began. Never while a fork may still come,
     * so a replacement waiting on it cannot start on a workspace that process is about to lock (L8).
     */
    private final CompletableFuture<Void> exited = new CompletableFuture<>();

    /** Set (under {@code this}) when {@link #start()} has begun: from then on, start() completes {@link #exited}. */
    private boolean startBegun;

    /** Set when {@link #start()} threw before the server was up (not when it was disposed meanwhile). */
    private volatile boolean startFailed;

    // Written on the LSP4J init thread (initialize().whenComplete), read on the FX thread (capabilities()).
    // volatile gives the FX reader the happens-before edge so it can't transiently see null after init completed.
    private volatile @Nullable ServerCapabilities capabilities;
    /** Dynamic registrations keyed by registration id. Capability reads use the same effective
     *  {@link #capabilities} object as static initialize results, so all existing feature gates update. */
    private final Map<String, Registration> dynamicRegistrations = new ConcurrentHashMap<>();

    private final Set<String> staticCapabilityMethods = ConcurrentHashMap.newKeySet();

    LanguageServerSession(
            LspServerRegistry.ServerSpec spec,
            Path root,
            Consumer<PublishDiagnosticsParams> onDiagnostics,
            BiConsumer<String, String> onStatus) {
        this(spec, root, onDiagnostics, onStatus, null);
    }

    /** How long to wait for the {@code initialize} handshake before giving up on the server. */
    private static final Duration INITIALIZE_TIMEOUT = Duration.ofSeconds(60);

    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);

    /** How long {@link #dispose()} waits for the server to answer {@code shutdown} before killing it. */
    private static final Duration SHUTDOWN_REPLY_WAIT = Duration.ofSeconds(2);

    /** How long a server that acknowledged {@code shutdown} gets to act on {@code exit} by itself. */
    private static final Duration EXIT_WAIT = Duration.ofSeconds(1);

    /**
     * One daemon timer for every session's request timeouts. {@code removeOnCancel} matters: a cancelled
     * timer otherwise stays in the queue until it would have fired, and its task holds the request future —
     * so every completion list and semantic-token array stayed reachable for the full timeout after the
     * reply had long been delivered.
     */
    private static final ScheduledThreadPoolExecutor REQUEST_TIMER = requestTimer();

    private static ScheduledThreadPoolExecutor requestTimer() {
        var timer = new ScheduledThreadPoolExecutor(1, r -> {
            Thread t = new Thread(r, "lsp-request-timeout");
            t.setDaemon(true);
            return t;
        });
        timer.setRemoveOnCancelPolicy(true);
        return timer;
    }

    /** Request timers still scheduled — package-private so a test can show a reply releases its timer. */
    static int pendingRequestTimeouts() {
        return REQUEST_TIMER.getQueue().size();
    }

    /** Bounds an ordinary server request with the shared {@link #REQUEST_TIMEOUT}. */
    private <T> CompletableFuture<T> bounded(CompletableFuture<T> request) {
        return track(bounded(request, REQUEST_TIMEOUT, this));
    }

    /**
     * The questions the server asked the user ({@link #CHOOSE_IMPORTS}) that are still open. While one is, the
     * server is waiting on the user, so no request on this session times out.
     */
    private final Set<CompletableFuture<?>> openQuestions = ConcurrentHashMap.newKeySet();

    /** When the last question was answered: a request's time runs again from then. */
    private volatile long questionAnsweredAt;

    /** Asks the user {@code question}, holding back request timeouts until it is answered. */
    // The set holds these very futures: identity is the equality meant, and CompletableFuture's is identity.
    @SuppressWarnings("UndefinedEquals")
    private <T> CompletableFuture<T> asking(CompletableFuture<T> question) {
        openQuestions.add(question);
        question.whenComplete((answer, error) -> {
            questionAnsweredAt = System.nanoTime();
            openQuestions.remove(question);
        });
        if (isDisposed()) {
            closeQuestions();
        }
        return question;
    }

    /** Tests: a question the server asked, open until {@code question} completes. */
    <T> CompletableFuture<T> askForTest(CompletableFuture<T> question) {
        return asking(question);
    }

    /** Whether the server is waiting on the user's answer to a question it asked. */
    boolean questionOpen() {
        return !openQuestions.isEmpty();
    }

    /** Takes down every open question: what it asked for is gone (the request ended, or the server did). */
    private void closeQuestions() {
        for (CompletableFuture<?> question : List.copyOf(openQuestions)) {
            question.cancel(false);
        }
    }

    /** How much longer a request that has run out of {@code timeout} may wait: the user may be answering. */
    private long holdMillis(Duration timeout) {
        if (!openQuestions.isEmpty() || editsBeingApplied.get() > 0) {
            return timeout.toMillis();
        }
        long since = (System.nanoTime() - questionAnsweredAt) / 1_000_000;
        return questionAnsweredAt != 0 && since < timeout.toMillis() ? timeout.toMillis() - since : 0;
    }

    /**
     * Told how each observed request ended: {@code (method, null)} on an answer, {@code (method, error)} on a
     * failure — before any mapping of the failure to "nothing" that the request's caller does. How the manager
     * notices a server that fails every request inside itself.
     */
    void setOnRequestOutcome(BiConsumer<String, Throwable> listener) {
        primary.onRequestOutcome = listener == null ? (method, error) -> {} : listener;
    }

    /** {@link #bounded(CompletableFuture)} whose outcome is reported to {@link #setOnRequestOutcome} as {@code method}. */
    private <T> CompletableFuture<T> observed(String method, CompletableFuture<T> request) {
        CompletableFuture<T> bounded = bounded(request);
        bounded.whenComplete((value, error) -> {
            if (!(error instanceof CancellationException)) {
                for (Client c : clients) { // a cancellation is the client's doing, not an outcome
                    c.onRequestOutcome.accept(method, error);
                }
            }
        });
        return bounded;
    }

    /**
     * Requests on the wire that the server has not answered. A session that dies or is disposed settles
     * them at once: left alone, each would wait for its own timer — 30 s for an ordinary request, ten
     * minutes for a workspace build — and then report a failure against whatever the window was doing by
     * then, while the timer queue kept the request, its callbacks and the dead session reachable.
     */
    private final Set<CompletableFuture<?>> inFlight = ConcurrentHashMap.newKeySet();

    /** Registers {@code request} so a lost session fails it immediately instead of at its timeout. */
    // The set holds these very futures: identity is the equality meant, and CompletableFuture's is identity.
    @SuppressWarnings("UndefinedEquals")
    private <T> CompletableFuture<T> track(CompletableFuture<T> request) {
        if (request.isDone()) {
            return request;
        }
        inFlight.add(request);
        request.whenComplete((result, error) -> inFlight.remove(request));
        if (ended()) {
            failInFlight(); // lost the race with markDead()/dispose(): nobody else will settle it
        }
        return request;
    }

    /**
     * Completes every unanswered request exceptionally. Not {@code cancel}: LSP4J's cancel writes a
     * {@code $/cancelRequest} to a pipe nobody reads any more. Completing the future also drops its timer.
     */
    private void failInFlight() {
        closeQuestions();
        var failure = new IllegalStateException("language server not available");
        for (CompletableFuture<?> request : List.copyOf(inFlight)) {
            request.completeExceptionally(failure);
        }
    }

    /** Unanswered requests still tracked — package-private for the lost-session test. */
    int inFlightRequests() {
        return inFlight.size();
    }

    /**
     * Bounds {@code request}: its JSON-RPC future is cancelled if the server has not replied within
     * {@code timeout}, and the timer is dropped as soon as the request completes on its own.
     */
    static <T> CompletableFuture<T> bounded(CompletableFuture<T> request, Duration timeout) {
        return bounded(request, timeout, null);
    }

    /**
     * {@link #bounded(CompletableFuture, java.time.Duration)} that waits on while {@code owner} has a question
     * open to the user, and for the whole {@code timeout} again once it is answered.
     */
    static <T> CompletableFuture<T> bounded(
            CompletableFuture<T> request, Duration timeout, @Nullable LanguageServerSession owner) {
        if (request.isDone()) {
            return request;
        }
        var timer = new AtomicReference<ScheduledFuture<?>>();
        // One sent before the handshake finished waits behind it: its timeout says nothing of a hang (HTML 2 A104).
        boolean sentReady = owner == null || owner.initialized;
        Runnable expire = new Runnable() {
            @Override
            public void run() {
                if (request.isDone()) {
                    return;
                }
                long hold = owner == null ? 0 : owner.holdMillis(timeout);
                if (hold > 0) {
                    if (owner != null) {
                        owner.timeoutsHeld.incrementAndGet();
                    }
                    timer.set(REQUEST_TIMER.schedule(this, hold, TimeUnit.MILLISECONDS));
                    if (request.isDone()) {
                        timer.get().cancel(false);
                    }
                } else {
                    if (owner != null && sentReady) {
                        owner.requestTimedOut(); // before the cancel: whoever sees it done sees it counted
                    }
                    request.cancel(true);
                }
            }
        };
        timer.set(REQUEST_TIMER.schedule(expire, Math.max(1, timeout.toMillis()), TimeUnit.MILLISECONDS));
        request.whenComplete((result, error) -> {
            timer.get().cancel(false);
            if (owner != null
                    && !(error instanceof CancellationException)
                    && !(error instanceof IllegalStateException)) {
                owner.requestAnswered(); // an answer, an error answer included: the server is responding
            }
        });
        return request;
    }

    /** How often a request's time ran out while a question was open and was held for it. */
    private final AtomicInteger timeoutsHeld = new AtomicInteger();

    /**
     * TEST SEAM — how often a request's time ran out and was held for an open question: a test sees the hold happen
     * instead of waiting past the timeout (QUAL-07, Pauta 6.2.0).
     */
    int timeoutsHeldForTest() {
        return timeoutsHeld.get();
    }

    /** Requests in a row that ran out of time; an answer resets it. */
    private final AtomicInteger timeoutsInARow = new AtomicInteger();

    /** Whether "not responding" has been said and not yet taken back. */
    private final AtomicBoolean saidNotResponding = new AtomicBoolean();

    /** How many requests in a row must time out before the server is called not responding. */
    static final int NOT_RESPONDING_AFTER = 2;

    /**
     * A request ran out of time. The second in a row with no answer between says, once, that the server is not
     * responding and that Restart Language Servers brings it back: a hung server used to leave every request waiting
     * 30 s while the status still read "Loaded and ready". A server that says it is busy (see
     * {@link #busy}) is not counted: jdtls holds requests until its import is done, and Restart would only start
     * the import over.
     */
    void requestTimedOut() {
        if (busy()) {
            return;
        }
        if (timeoutsInARow.incrementAndGet() >= NOT_RESPONDING_AFTER
                && !isDisposed()
                && saidNotResponding.compareAndSet(false, true)) {
            LOG.warning(
                    () -> serverId + " is not responding: " + NOT_RESPONDING_AFTER + " requests in a row timed out");
            onStatus.accept("Message", Messages.tr("lsp.status.notResponding"));
        }
    }

    /** The server answered a request: a "not responding" said before is taken back. */
    void requestAnswered() {
        timeoutsInARow.set(0);
        if (saidNotResponding.compareAndSet(true, false) && !isDisposed()) {
            onStatus.accept("Message", Messages.tr("lsp.status.respondingAgain"));
        }
    }

    /**
     * Whether the server says it is still working: jdtls before it said it is ready, or a work-done progress (or
     * jdtls's progress report) it began and has not ended — gopls loading, rust-analyzer indexing, Metals importing.
     */
    boolean busy() {
        return stillImporting() || !openProgress.isEmpty() || !jdtProgressIds.isEmpty() || metalsSpinning;
    }

    /** The {@code $/progress} tokens begun and not yet ended. */
    private final Set<String> openProgress = ConcurrentHashMap.newKeySet();

    /**
     * Partial-result tokens of requests still on the wire, and who takes each batch: a {@code $/progress} under one
     * of them is a part of that request's answer, not work-done progress (see {@link #workspaceDiagnostic}).
     */
    private final Map<String, Consumer<Object>> partialResults = new ConcurrentHashMap<>();

    /** Source of partial-result tokens: unique per session, so a late batch of a cancelled request never matches. */
    private final AtomicLong partialTokens = new AtomicLong();

    /** Test seam: the handshake is done, so a request's timeout counts toward "not responding". */
    void initializedForTest() {
        initialized = true;
        moveTo(Phase.READY);
    }

    /** Whether this session has been reported as not responding (Doctor, tests). */
    boolean notResponding() {
        return saidNotResponding.get();
    }

    /**
     * Invoked (once) when this session can no longer serve requests — the process exited on its own, or the
     * handshake failed/timed out. The manager drops the session so the next request starts a fresh one; the
     * default is a no-op so the extra constructors need no change.
     */
    void setOnDead(Runnable onDead) {
        primary.onDead = onDead == null ? () -> {} : onDead;
    }

    void setOnRefresh(Consumer<String> onRefresh) {
        primary.onRefresh = onRefresh == null ? kind -> {} : onRefresh;
    }

    // --- Windows sharing this server ------------------------------------------

    /**
     * One window's ends of this session: where its diagnostics, status, refreshes and death go, and how it
     * answers what the server asks. A Java server is shared by every window on its project: each window
     * attaches a client of its own, notifications reach them all, a question the server asks goes to the
     * focused one, and the server is stopped only once the last one has left. The window that started the
     * session holds {@link #primaryClient()}, which the setters above configure.
     */
    static final class Client {
        final Consumer<PublishDiagnosticsParams> diagnostics;
        final BiConsumer<String, String> status;
        volatile Runnable onDead = () -> {};
        volatile Consumer<String> onRefresh = kind -> {};
        volatile BiConsumer<String, Throwable> onRequestOutcome = (method, error) -> {};
        volatile BiConsumer<WorkspaceEdit, Consumer<Boolean>> onApplyEdit = (edit, respond) -> respond.accept(false);
        volatile @Nullable LspClientUi ui;
        volatile Function<String, @Nullable FormattingIndent> indentForUri = uri -> null;
        volatile BooleanSupplier focused = () -> false;
        /** Whether this window ran a command whose {@code workspace/applyEdit} is awaited (see {@link #applyEdit}). */
        volatile BooleanSupplier awaitsApplyEdit = () -> false;
        /** Told (on the reader's thread) of the libraries whose sources jdtls attached: every window's tabs reload. */
        volatile Consumer<Set<String>> onSourceInvalidated = roots -> {};

        Client(
                @Nullable Consumer<PublishDiagnosticsParams> diagnostics,
                java.util.function.@Nullable BiConsumer<String, String> status) {
            this.diagnostics = diagnostics == null ? params -> {} : diagnostics;
            this.status = status == null ? (type, message) -> {} : status;
        }
    }

    private final Client primary;
    private final List<Client> clients = new CopyOnWriteArrayList<>();
    private volatile boolean shared;

    /** The client of the window that started this session. */
    Client primaryClient() {
        return primary;
    }

    /** Adds another window's client; false when this session can no longer serve one (disposed or dead). */
    boolean attach(Client client) {
        synchronized (clients) {
            if (ended()) {
                return false;
            }
            clients.add(client);
            shared = true;
            return true;
        }
    }

    /** Removes a window's client; returns how many are left. */
    int detach(Client client) {
        synchronized (clients) {
            clients.remove(client);
            return clients.size();
        }
    }

    int clientCount() {
        return clients.size();
    }

    /**
     * After a deliberate {@link #dispose()} of a server other windows used: tells every window it has gone now,
     * not when the process exits (an in-process server has none), so theirs reopen on a new one.
     */
    void reportEndedForAll() {
        if (isDisposed()) {
            markDead();
        }
    }

    /** Whether a second window ever attached. */
    boolean wasShared() {
        return shared;
    }

    /** Where a question from the server goes: the focused window's client, else the longest-attached one. */
    private Client routed() {
        Client first = null;
        for (Client c : clients) {
            if (first == null) {
                first = c;
            }
            if (c.focused.getAsBoolean()) {
                return c;
            }
        }
        return first == null ? primary : first;
    }

    private void refresh(String kind) {
        for (Client c : clients) {
            c.onRefresh.accept(kind);
        }
    }

    /** The window UI a question goes to: the routed client's, else any client's. */
    private @Nullable LspClientUi clientUi() {
        LspClientUi ui = routed().ui;
        if (ui != null) {
            return ui;
        }
        for (Client c : clients) {
            if (c.ui != null) {
                return c.ui;
            }
        }
        return null;
    }

    /** The argv this session launches (or launched) — package-private so a test can see which command won. */
    List<String> command() {
        return command;
    }

    /** The server id this session runs (from its {@link LspServerRegistry.ServerSpec}); used to detect when a
     *  document's desired server has changed (e.g. a pom.xml moving from the plain XML server to lemminx-maven). */
    String serverId() {
        return serverId;
    }

    LanguageServerSession(
            LspServerRegistry.ServerSpec spec,
            Path root,
            Consumer<PublishDiagnosticsParams> onDiagnostics,
            BiConsumer<String, String> onStatus,
            @Nullable Object initializationOptions) {
        this.serverId = spec.serverId();
        this.command = spec.command();
        this.specCommand = spec.command();
        this.root = root;
        this.folders.add(root);
        this.primary = new Client(onDiagnostics, onStatus);
        clients.add(primary);
        this.onDiagnostics = params -> {
            keepProjectDiagnostics(params);
            for (Client c : clients) {
                c.diagnostics.accept(params);
            }
        };
        // A disposed session keeps reading for a moment while its server exits gracefully; nothing the
        // server says in that time (progress, "shutting down") may reach the status bar of a session that
        // is already gone — a progress Begin would start a loading bar no End will ever stop.
        BiConsumer<String, String> sink = (t, m) -> {
            for (Client c : clients) {
                c.status.accept(t, m);
            }
        };
        this.onStatus = (type, message) -> {
            if (!isDisposed()) {
                sink.accept(type, message);
            } else if ("Error".equals(type) || "ProgressEnd".equals(type)) {
                sink.accept(type, null); // still allowed to stop a loading bar, never to start one or speak
            }
        };
        this.initializationOptionsSupplier = () -> initializationOptions;
    }

    private volatile Map<String, String> remoteEnvironment = Map.of();

    /** Configures work that is deliberately resolved by the manager's start executor, immediately before
     *  {@link #start()}. This keeps filesystem/JDK discovery out of the FX-thread session-routing path. */
    void configureStart(List<String> command, Supplier<Object> initializationOptionsSupplier) {
        configureStart(command, Map.of(), initializationOptionsSupplier);
    }

    /** As above, with variables a remote server is started with (a local one gets them from its command). */
    void configureStart(
            List<String> command,
            Map<String, String> remoteEnvironment,
            Supplier<Object> initializationOptionsSupplier) {
        this.remoteEnvironment = Map.copyOf(remoteEnvironment);
        this.command = List.copyOf(command);
        this.initializationOptionsSupplier =
                initializationOptionsSupplier == null ? () -> null : initializationOptionsSupplier;
    }

    /**
     * Launches the server process + LSP4J client and sends {@code initialize}. Returns false on failure. Called
     * once, off the FX thread (see {@code LspManager.sessionForRoot}); deliberately <b>not</b> {@code synchronized}
     * — the fork/exec below blocks for the JVM/Node startup, and holding the {@code this} monitor across it would
     * block {@link #whenReady}'s {@code synchronized} check on the FX thread, re-introducing the very stall #407
     * fixes. Fields it publishes ({@code process}/{@code server}) are {@code volatile}; {@code dispose()} stays
     * {@code synchronized} and a post-fork {@link #disposed} guard covers a dispose that races the fork.
     */
    boolean start() {
        synchronized (this) {
            if (isDisposed()) {
                exited.complete(null); // disposed before the fork: none will come
                return false;
            }
            startBegun = true;
        }
        boolean forked = false;
        startedMillis = System.currentTimeMillis();
        try {
            Runnable beforeFork = beforeForkForTest;
            if (beforeFork != null) {
                beforeFork.run();
            }
            ExecTarget target = ExecTargets.forPath(root);
            targetId = target.id();
            if (!target.isLocal()) {
                // Where the folder's tools run (a remote host, a container, WSL): its own server, its own PATH
                // and locale. It is told about documents by its own paths for them.
                uris = Vfs.isRemote(root) ? WireUris.remote(Vfs.authorityOf(root)) : WireUris.mapped(target);
                process = target.start(ExecSpec.of(command, root, remoteEnvironment, ExecSpec.Locale.USER)
                        .withLongLived(true));
            } else {
                ProcessBuilder pb = new ProcessBuilder(ProcessRunner.resolveExecutable(command));
                pb.directory(launchDirectory(root).toFile());
                ProcessRunner.applyUserEnv(pb); // the user's locale: under LC_ALL=C jdtls cannot index non-ASCII paths
                Path prepend = pathPrepend;
                if (prepend != null) {
                    // The Node.js the user chose runs a Node server's "#!/usr/bin/env node" (and its tsserver).
                    String key = pathKey(pb.environment());
                    pb.environment()
                            .put(key, prependedPath(pb.environment().get(key), prepend.toString(), File.pathSeparator));
                }
                pb.command(JavaServerEnvironment.configure(serverId, pb.command(), pb.environment()));
                process = BusyExecutable.start(pb);
            }
            Process forkedProcess = process;
            if (forkedProcess != null) {
                forked = true;
                forkedProcess.onExit().whenComplete((done, error) -> exited.complete(null));
            }
            if (isDisposed()) {
                // The session was disposed while we were forking (e.g. the window closed) — kill the just-forked
                // process and bail rather than leave it running orphaned.
                ProcessRegistry.killTree(process);
                return false;
            }
            ProcessRegistry.track(process); // reaped on JVM exit / next-run startup if we die without dispose()
            // A server that dies on its own (crash, OOM-kill) otherwise stays cached as a live session:
            // ready()/isManaged() keep returning true, every request fails into an empty result, and the
            // re-open guard (which tests isManaged) never restarts it — so LSP is silently dead for the
            // session, while the status bar still names the server.
            // The exit is reported once LSP4J has read everything the server wrote before it went: a server that
            // refuses initialize and exits ("Could not find a valid TypeScript installation") must be heard as a
            // refusal, not as a crash that a restart would repeat.
            process.onExit().thenRunAsync(() -> {
                awaitReaderDrained();
                awaitStderrDrained(); // what it said on the way out is the reason a crash notice gives
                markDead();
            });
            // Drain the server's stderr on a daemon thread (LSP traffic is on stdout). It MUST be drained —
            // an undrained PIPE fills its ~64 KB OS buffer on a chatty server (jdtls logs heavily) and the
            // server blocks writing, deadlocking mid-startup. Capturing it to the Debug Log (instead of the
            // old Redirect.DISCARD) surfaces *why* a server fails to come up (missing JDK, lock, bad command)
            // — otherwise that's invisible. Capped so a chatty server can't flood the log.
            drainStderr(process);
            connect(process.getInputStream(), process.getOutputStream(), "lsp-writer-" + command.get(0));
            openProgress.clear(); // the last process's work ended with it
            jdtProgressIds.clear();
            metalsSpinning = false;
            onStatus.accept("Launching", null); // a new process: the UI forgets what the last one said
            sendInitialize();
            return true;
        } catch (Exception e) {
            LOG.log(Level.WARNING, "Failed to start language server " + command, e);
            onStatus.accept("Error", "Failed to start language server: " + e.getMessage());
            startFailed = !isDisposed(); // a dispose during the fork is a teardown, not a failure
            dispose();
            return false;
        } finally {
            if (!forked) {
                exited.complete(null); // start() is over and forked nothing
            }
        }
    }

    /** TEST SEAM — run by {@link #start()} once it has begun, just before the fork (null in production). */
    volatile @Nullable Runnable beforeForkForTest;

    /**
     * Reads {@code p}'s stderr to EOF on a daemon thread so the OS pipe never fills (which would block the
     * server mid-startup), logging the first {@value #STDERR_LOG_CAP} lines to the Debug Log so a failed
     * launch is diagnosable. Past the cap it keeps draining but stops logging.
     */
    private void drainStderr(Process p) {
        Thread t = new Thread(
                () -> {
                    int logged = 0;
                    try (BufferedReader r =
                            new BufferedReader(new InputStreamReader(p.getErrorStream(), StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = r.readLine()) != null) {
                            if (firstStderrLine == null && !line.isBlank()) {
                                String first = line.strip();
                                firstStderrLine = first.length() > 240 ? first.substring(0, 240) + "…" : first;
                            }
                            if (logged < STDERR_LOG_CAP) {
                                LOG.info("[" + command.get(0) + " stderr] " + line);
                                if (++logged == STDERR_LOG_CAP) {
                                    LOG.info("[" + command.get(0) + " stderr] …(further output suppressed)");
                                }
                            }
                            // keep reading past the cap so the pipe drains and the server never blocks.
                        }
                    } catch (IOException ignored) {
                        // stream closed (server exited) — nothing more to drain.
                    }
                },
                "lsp-stderr-" + command.get(0));
        t.setDaemon(true);
        stderrDrain = t;
        t.start();
    }

    /** The thread reading the server's stderr, once started. */
    private volatile @Nullable Thread stderrDrain;

    /** The first non-blank line the server wrote to stderr, or null while it has written none. */
    private volatile @Nullable String firstStderrLine;

    /**
     * The first non-blank line the server wrote to stderr (cut to 240 characters), or null. For a server that
     * exits before it answers {@code initialize} this is the reason: a native build on too old a C library says
     * "version `GLIBC_2.34' not found" there and nowhere else.
     */
    @Nullable
    String firstStderrLine() {
        return firstStderrLine;
    }

    /** Waits briefly for the stderr reader to reach the end of a process that has exited. */
    private void awaitStderrDrained() {
        Thread t = stderrDrain;
        if (t == null) {
            return;
        }
        try {
            t.join(500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static final int STDERR_LOG_CAP = 200;

    /**
     * The server stopped reading its stdin and the outgoing backlog reached its limit. It cannot serve
     * requests in that state and will not recover by being sent more, so end it: the process exit then takes
     * the ordinary died-on-its-own path ({@link #markDead}), which lets the manager restart it.
     */
    private void onInputStalled() {
        LOG.warning("Language server " + command.get(0) + " stopped reading its input; ending it");
        Process p = process;
        if (p != null) {
            ProcessRegistry.killTree(p);
        } else {
            markDead();
        }
    }

    /** LSP4J's reader, done when the server's output has been read to its end (null before the start). */
    private volatile java.util.concurrent.@Nullable Future<Void> listening;

    /** Why the server refused {@code initialize}, in its own words (null: it did not refuse). */
    private volatile @Nullable String initializeRefusal;

    /** The server's own reason for refusing {@code initialize}, or null. Such a session is not a crash. */
    @Nullable
    String initializeRefusal() {
        return initializeRefusal;
    }

    /** Waits (briefly) until everything the exited server wrote has been read. */
    private void awaitReaderDrained() {
        Future<Void> reader = listening;
        if (reader == null) {
            return;
        }
        try {
            reader.get(2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException | CancellationException e) {
            // Read as far as it got; the exit is reported either way.
        }
    }

    /**
     * The message of a server's error answer somewhere in {@code t}'s causes — what it said when it refused a
     * request — or null when {@code t} is not such an answer (a timeout, a lost connection). Pure.
     */
    static @Nullable String responseErrorMessage(Throwable t) {
        for (Throwable c = t; c != null; c = c.getCause() == c ? null : c.getCause()) {
            if (c instanceof ResponseErrorException ree) {
                String message = ree.getResponseError() == null
                        ? null
                        : ree.getResponseError().getMessage();
                return message == null || message.isBlank() ? ree.getMessage() : message.strip();
            }
        }
        return null;
    }

    private void sendInitialize() {
        InitializeParams ip = new InitializeParams();
        // Our pid means nothing on another machine; a server that watches its parent would exit at once.
        ip.setProcessId(
                ExecTargets.runsHere(root) ? (int) ProcessHandle.current().pid() : null);
        String uri = uris.toWire(DocumentUris.ofDirectory(root));
        ip.setRootUri(uri);
        synchronized (this) {
            // Every folder a root that joined while this server was starting brought, too (multi-root).
            ip.setWorkspaceFolders(wireFolders(folders));
            foldersAnnounced = true;
        }
        ip.setCapabilities(clientCapabilities(serverId));
        Object initializationOptions = initializationOptionsSupplier.get();
        if (initializationOptions != null) {
            ip.setInitializationOptions(initializationOptions); // jdtls: {"bundles":[<java-debug jar>]}
        }
        server().initialize(ip)
                // A server that never answers leaves this future — and every queued call — hanging forever:
                // the status bar's loading bar spins with no error, the session is cached as if it were live,
                // and the queue grows with each edit. That is exactly the jdtls workspace-lock wedge. Time it
                // out so the handshake either completes or fails, like executeCommand already does.
                .orTimeout(INITIALIZE_TIMEOUT.toSeconds(), TimeUnit.SECONDS)
                .thenAccept(result -> {
                    capabilities = result.getCapabilities();
                    rememberStaticCapabilities();
                    rememberMultiRoot();
                    server().initialized(new InitializedParams());
                    pushConfiguration(); // this server's own settings only (also answered via configuration())
                    List<Pending> toRun;
                    synchronized (this) {
                        toRun = new ArrayList<>(pending);
                        pending.clear();
                        // Preserve the wire order across the initialization boundary. A didChange arriving
                        // while this queue flushes must wait until every earlier open/change/close has been
                        // emitted, or its shadow can advance ahead of the server.
                        toRun.forEach(p -> p.action().run());
                        initialized = true;
                        initializedOnce = true;
                        moveTo(Phase.READY);
                    }
                    // Signal the UI that the handshake completed so the status-bar loading bar stops. The
                    // jdtls-specific language/status notification (handled below) only fires for JDT LS and only
                    // once a project is ready; this universal signal covers every server — and a clean file that
                    // never publishes a diagnostic — with a null message so it doesn't write to the echo area.
                    onStatus.accept("ServiceReady", null);
                    // A launcher that spawns its server rather than exec'ing it (jdtls's Python script, a shell
                    // shim): what it started is ended with it even once the launcher itself has died (M2, L10).
                    ProcessRegistry.rememberDescendants(process);
                })
                .exceptionally(t -> {
                    LOG.log(Level.WARNING, "initialize failed", t);
                    initializeRefusal = responseErrorMessage(t);
                    failPending(new IllegalStateException("language server initialization failed", t));
                    onStatus.accept("Error", null); // also stop the loading bar on a failed handshake
                    markDead(); // drop the session: it is cached but can never serve a request
                    return null;
                });
    }

    /**
     * The folder the server process starts in: {@code root} when it exists, else its nearest existing parent. A
     * new file under a folder not made yet (Find File on {@code new/dir/A.java}) is rooted at that folder, and a
     * process cannot start in a directory that does not exist (smoke test 2026-11-24: jdtls failed with "Exec
     * failed, error: 2"). The workspace the server is told about stays {@code root}.
     */
    static Path launchDirectory(Path root) {
        Path dir = root.toAbsolutePath();
        while (dir != null && !Files.isDirectory(dir)) {
            dir = dir.getParent();
        }
        return dir != null ? dir : root;
    }

    /**
     * The display name sent for the workspace folder: the root's last path element. A filesystem or drive
     * root ({@code /}, {@code C:\}) has none — {@code getFileName()} is null there — so it is named by its
     * whole path instead of failing the handshake with a NullPointerException.
     */
    static String workspaceFolderName(Path root) {
        Path name = root.getFileName();
        return name == null ? root.toString() : name.toString();
    }

    /**
     * The semantic token types/modifiers we understand (the standard LSP 3.16 legend). The server
     * intersects these with its own and reports the <em>effective</em> legend in its capabilities, which
     * {@code LspManager} reads to decode responses — so this list only bounds what a server may send.
     */
    private static final List<String> SEMANTIC_TOKEN_TYPES = List.of(
            SemanticTokenTypes.Namespace,
            SemanticTokenTypes.Type,
            SemanticTokenTypes.Class,
            SemanticTokenTypes.Enum,
            SemanticTokenTypes.Interface,
            SemanticTokenTypes.Struct,
            SemanticTokenTypes.TypeParameter,
            SemanticTokenTypes.Parameter,
            SemanticTokenTypes.Variable,
            SemanticTokenTypes.Property,
            SemanticTokenTypes.EnumMember,
            SemanticTokenTypes.Event,
            SemanticTokenTypes.Function,
            SemanticTokenTypes.Method,
            SemanticTokenTypes.Macro,
            SemanticTokenTypes.Keyword,
            SemanticTokenTypes.Modifier,
            SemanticTokenTypes.Comment,
            SemanticTokenTypes.String,
            SemanticTokenTypes.Number,
            SemanticTokenTypes.Regexp,
            SemanticTokenTypes.Operator,
            SemanticTokenTypes.Decorator);

    private static final List<String> SEMANTIC_TOKEN_MODIFIERS = List.of(
            SemanticTokenModifiers.Declaration,
            SemanticTokenModifiers.Definition,
            SemanticTokenModifiers.Readonly,
            SemanticTokenModifiers.Static,
            SemanticTokenModifiers.Deprecated,
            SemanticTokenModifiers.Abstract,
            SemanticTokenModifiers.Async,
            SemanticTokenModifiers.Modification,
            SemanticTokenModifiers.Documentation,
            SemanticTokenModifiers.DefaultLibrary);

    /**
     * {@link #clientCapabilities()} as {@code serverId} is told them. lemminx registers its commands
     * ({@code xml.validation.current.file}, {@code xml.associate.grammar.insert}, …) only with a client that declares
     * dynamic {@code workspace/executeCommand} registration, and has no static {@code executeCommandProvider}, so
     * without it none could run. The Spring Boot server needs the capability declared at all (see below). The other
     * servers keep their static command lists.
     */
    static ClientCapabilities clientCapabilities(@Nullable String serverId) {
        ClientCapabilities cc = clientCapabilities();
        if (XmlServerSettings.isLemminx(serverId)) { // the pom server is lemminx too
            cc.getWorkspace().setExecuteCommand(new ExecuteCommandCapabilities(true));
        } else if (SpringBootServer.SERVER_ID.equals(serverId)) {
            // The Spring Boot server installs its command handlers (the project's structure, the .properties ⇄ YAML
            // conversions) only for a client that declares workspace/executeCommand; without it each one fails as
            // unsupported. Static: it lists them in its executeCommandProvider.
            cc.getWorkspace().setExecuteCommand(new ExecuteCommandCapabilities(false));
        }
        return cc;
    }

    /** Package-private for {@code ClientCapabilitiesTest}: what we declare here decides what servers will
     *  do for us, and three separate features have died from a silent change to it (#468, #674, #676). */
    static ClientCapabilities clientCapabilities() {
        TextDocumentClientCapabilities td = new TextDocumentClientCapabilities();
        td.setSynchronization(new SynchronizationCapabilities(false, false, true));
        // tagSupport: Pyright (and others) send "x is not accessed" / "f is deprecated" only to a client that
        // can show them — faded or struck through. Without it unused imports never looked unused.
        td.setPublishDiagnostics(new PublishDiagnosticsCapabilities(
                true, new DiagnosticsTagSupport(List.of(DiagnosticTag.Unnecessary, DiagnosticTag.Deprecated))));
        CompletionItemCapabilities completionItem = new CompletionItemCapabilities(true); // snippetSupport
        // Advertise that we can resolve additionalTextEdits — Pyright (and others) only emit an
        // auto-import's `import` edit when the client says it can resolve it. We resolve on accept
        // (see MainController.autoImportAccept). `documentation` too: the doc popup resolves the selected
        // item, and jdtls computes an item's Javadoc in completionItem/resolve only for a client that lists
        // it here — without it the popup never showed Javadoc for Java. `detail` stays eager so
        // every row keeps its type column.
        completionItem.setResolveSupport(
                new CompletionItemResolveSupportCapabilities(List.of("additionalTextEdits", "documentation")));
        completionItem.setPreselectSupport(true);
        // The doc popup renders Markdown. Without this the HTML and CSS servers (and jdtls, Pyright) send their
        // docs as plain text: a bare "MDN Reference: https://…" line instead of a link.
        completionItem.setDocumentationFormat(List.of("markdown", "plaintext"));
        completionItem.setDeprecatedSupport(true);
        completionItem.setInsertReplaceSupport(true);
        completionItem.setCommitCharactersSupport(true);
        completionItem.setLabelDetailsSupport(true);
        completionItem.setInsertTextModeSupport(new CompletionItemInsertTextModeSupportCapabilities(
                List.of(InsertTextMode.AsIs, InsertTextMode.AdjustIndentation)));
        td.setCompletion(new CompletionCapabilities(completionItem));
        td.getCompletion().setContextSupport(true);
        td.getCompletion().setInsertTextMode(InsertTextMode.AdjustIndentation);
        td.getCompletion()
                .setCompletionList(new CompletionListCapabilities(
                        List.of("editRange", "insertTextFormat", "insertTextMode", "data", "commitCharacters")));
        // contentFormat: without it a conforming server (pyright, rust-analyzer, clangd) answers in
        // plaintext, which the hover popup then had to guess its way through as Markdown.
        td.setHover(new HoverCapabilities(List.of("markdown", "plaintext"), true));
        td.setDefinition(new DefinitionCapabilities());
        td.setReferences(new ReferencesCapabilities());
        // Implementation / type definition / declaration (#735, #736) — the three navigation requests
        // beside definition. A server only advertises its provider when the client declares the
        // capability, so dropping one of these silently removes that menu entry for every language.
        td.setImplementation(new ImplementationCapabilities());
        td.setTypeDefinition(new TypeDefinitionCapabilities());
        td.setDeclaration(new DeclarationCapabilities());
        // Folding (#738): lineFoldingOnly is not optional for us — the gutter folds whole lines, and without
        // it a server may answer with character-precise ranges we cannot render.
        var folding = new FoldingRangeCapabilities();
        folding.setLineFoldingOnly(true);
        td.setFoldingRange(folding);
        td.setSelectionRange(new SelectionRangeCapabilities()); // expand/shrink (#739)
        td.setDocumentHighlight(new DocumentHighlightCapabilities()); // occurrences (#675)
        td.setLinkedEditingRange(new LinkedEditingRangeCapabilities()); // paired tag-name edits (item 9)
        td.setInlayHint(new InlayHintCapabilities()); // parameter/type hints (#681)
        // Ghost text after a typing pause (LSP 3.18): the Copilot language server and other AI servers.
        td.setInlineCompletion(new InlineCompletionCapabilities(true));
        td.setCodeLens(new CodeLensCapabilities()); // reference/implementation counts
        td.setInlineValue(new InlineValueCapabilities(true)); // debugger inline values (ServerInlineValues)
        td.setCallHierarchy(new CallHierarchyCapabilities()); // who-calls-this (#682)
        td.setTypeHierarchy(new TypeHierarchyCapabilities()); // super/subtypes (#682)
        // Rename (#676): prepareSupport lets the server validate the position + hand us the placeholder.
        var rename = new RenameCapabilities();
        rename.setPrepareSupport(true);
        td.setRename(rename);
        // Signature help (#674): declare markdown docs + label offsets (servers send precise active-parameter
        // ranges only when the client says it can render them) + per-signature activeParameter.
        var sigInfo = new SignatureInformationCapabilities(List.of("markdown", "plaintext"));
        sigInfo.setParameterInformation(new ParameterInformationCapabilities(true));
        sigInfo.setActiveParameterSupport(true);
        var sigCaps = new SignatureHelpCapabilities(sigInfo, true);
        sigCaps.setContextSupport(true);
        td.setSignatureHelp(sigCaps);
        // Code actions (#670): literal support is what makes servers return CodeAction objects (kind,
        // isPreferred, an inline edit) instead of bare Commands; resolveSupport("edit") lets a server defer
        // the expensive edit to codeAction/resolve; dataSupport lets its opaque data ride the round-trip
        // (jdtls quick fixes need all three).
        var codeAction = new CodeActionCapabilities();
        codeAction.setCodeActionLiteralSupport(
                new CodeActionLiteralSupportCapabilities(new CodeActionKindCapabilities(List.of(
                        "",
                        "quickfix",
                        "refactor",
                        "refactor.extract",
                        "refactor.inline",
                        "refactor.rewrite",
                        "source",
                        "source.organizeImports"))));
        codeAction.setResolveSupport(new CodeActionResolveSupportCapabilities(List.of("edit")));
        codeAction.setDataSupport(true);
        codeAction.setIsPreferredSupport(true);
        td.setCodeAction(codeAction);
        // Pull diagnostics (LSP 3.17): many modern servers — vscode-html/css/json, etc. — deliver
        // diagnostics only on a textDocument/diagnostic *request* (a diagnosticProvider) instead of
        // pushing publishDiagnostics. Declaring this lets us pull them (see LspManager.pullDiagnostics).
        td.setDiagnostic(new DiagnosticCapabilities(false));
        // Semantic tokens (LSP 3.16): a server-resolved classification we overlay onto TextMate — it
        // distinguishes a parameter from a field from a type and flags deprecated/static/readonly. We
        // advertise both encodings (the decoder handles either); LspManager prefers range and falls back to
        // a full request for range-less servers (e.g. jdtls, which advertises range=false, full=true).
        // full (with delta — #679) + range: a range-less server (jdtls) otherwise re-sends the whole
        // document's tokens on every 300 ms edit pulse; with delta it sends only the changed splice.
        var stRequests = new SemanticTokensClientCapabilitiesRequests(
                new SemanticTokensClientCapabilitiesRequestsFull(true), (Boolean) true);
        td.setSemanticTokens(new SemanticTokensCapabilities(
                stRequests, SEMANTIC_TOKEN_TYPES, SEMANTIC_TOKEN_MODIFIERS, List.of("relative")));
        // Every feature below is handled through the same effective-capabilities object when a server
        // registers it after initialize. Advertising dynamic registration is therefore truthful and lets
        // servers such as tinymist and jdtls enable features conditionally.
        td.getCompletion().setDynamicRegistration(true);
        td.getHover().setDynamicRegistration(true);
        td.getDefinition().setDynamicRegistration(true);
        td.getReferences().setDynamicRegistration(true);
        td.getImplementation().setDynamicRegistration(true);
        td.getTypeDefinition().setDynamicRegistration(true);
        td.getDeclaration().setDynamicRegistration(true);
        td.getFoldingRange().setDynamicRegistration(true);
        td.getSelectionRange().setDynamicRegistration(true);
        td.getDocumentHighlight().setDynamicRegistration(true);
        td.getInlayHint().setDynamicRegistration(true);
        td.getCallHierarchy().setDynamicRegistration(true);
        td.getTypeHierarchy().setDynamicRegistration(true);
        td.getRename().setDynamicRegistration(true);
        td.getSignatureHelp().setDynamicRegistration(true);
        td.getCodeAction().setDynamicRegistration(true);
        td.getDiagnostic().setDynamicRegistration(true);
        td.getSemanticTokens().setDynamicRegistration(true);
        // The one-argument constructor is dynamicRegistration. hierarchicalDocumentSymbolSupport is what
        // makes jdtls, pyright, clangd, lemminx and the JSON/YAML servers answer with a DocumentSymbol tree
        // instead of the legacy flat SymbolInformation list (every member a top-level outline row).
        var documentSymbol = new DocumentSymbolCapabilities(true);
        documentSymbol.setHierarchicalDocumentSymbolSupport(true);
        td.setDocumentSymbol(documentSymbol);
        // Document links: lemminx names the schema a schemaLocation, DOCTYPE or xml-model refers
        // to; Go to Definition falls back to them for XML. Requested only where that fallback asks.
        td.setDocumentLink(new DocumentLinkCapabilities(false, false));
        // Colours: the HTML and CSS servers name each colour literal; the editor draws a swatch.
        td.setColorProvider(new ColorProviderCapabilities(false));
        td.setFormatting(new FormattingCapabilities(true));
        td.setRangeFormatting(new RangeFormattingCapabilities(true));
        td.setOnTypeFormatting(new OnTypeFormattingCapabilities(true));
        ClientCapabilities cc = new ClientCapabilities();
        cc.setTextDocument(td);
        // $/progress (#683): the standard progress channel every server speaks (jdtls indexing, gopls
        // setup, rust-analyzer's cargo check) — drives the status-bar loading bar + echo, replacing the
        // guessed indeterminate spinner for servers that report real progress.
        var window = new WindowClientCapabilities();
        window.setWorkDoneProgress(true);
        // window/showDocument: a server opens a file at a range (gopls' gc details, typescript's Go to Source
        // Definition) or a web page (rust-analyzer's Open Docs).
        window.setShowDocument(new org.eclipse.lsp4j.ShowDocumentCapabilities(true));
        cc.setWindow(window);
        // Declare we answer workspace/configuration (Pyright reads python.analysis that way). Servers that
        // ask because of it must get an answer they can live with — see LspServerSettings.
        WorkspaceClientCapabilities ws = new WorkspaceClientCapabilities();
        ws.setConfiguration(true);
        // Multi-root: we answer workspace/workspaceFolders and send didChangeWorkspaceFolders as roots come and go.
        ws.setWorkspaceFolders(true);
        ws.setDidChangeConfiguration(new DidChangeConfigurationCapabilities());
        // We ask workspace/symbol (Go to Symbol). A server may send a symbol without its range and fill it in
        // through workspaceSymbol/resolve when the user picks it: the cheap way to answer in a big repo.
        var symbol = new SymbolCapabilities();
        symbol.setResolveSupport(
                new org.eclipse.lsp4j.WorkspaceSymbolResolveSupportCapabilities(List.of("location.range")));
        ws.setSymbol(symbol);
        // We push watched-file events (#677) — without them a git checkout / CLI build leaves the server's
        // project model stale until restart. Static push only (no dynamic watcher registration).
        ws.setDidChangeWatchedFiles(new DidChangeWatchedFilesCapabilities(false));
        // A file or folder renamed in the Project tree is offered to the server first: jdtls renames the class
        // with its .java file, or updates the package declarations and imports of a moved folder.
        var fileOperations = new FileOperationsWorkspaceCapabilities();
        fileOperations.setWillRename(true);
        // ...and told once it is done, as a file deleted or created there is, where the server registers for it.
        // Probed 2026-11-29: jdtls, typescript-language-server, dart and pyright register willRename only; these
        // notices go to the servers that do register them, ahead of the watcher's events, which say less.
        fileOperations.setDidRename(true);
        fileOperations.setDidDelete(true);
        fileOperations.setDidCreate(true);
        ws.setFileOperations(fileOperations);
        // We answer workspace/applyEdit (#670) — how a server-side command (a jdtls quick fix routed
        // through executeCommand) actually lands its edits in the editor. documentChanges=true because
        // jdtls emits the modern TextDocumentEdit[] shape when the client accepts it.
        ws.setApplyEdit(true);
        var wsEdit = new WorkspaceEditCapabilities();
        wsEdit.setDocumentChanges(true);
        // Renaming a public Java class makes jdtls move the .java file too — but jdtls's
        // isResourceOperationSupported() gate is ALL-OR-NOTHING: it emits a resource operation (the
        // RenameFile) only when the client declares Create AND Rename AND Delete. Declaring just Rename
        // made jdtls strip the file move, so a class rename renamed the symbols but left OldName.java on
        // disk (#676). We still only *apply* renames — a Create/Delete op refuses the whole edit in
        // WorkspaceEditMapper (safe: nothing half-applied), which is why the far-less-common create/delete
        // refactorings degrade to a "failed" status rather than corrupting the workspace. (jdtls's own
        // gate mirrors VS Code / eglot, which likewise declare all three.)
        wsEdit.setResourceOperations(
                List.of(ResourceOperationKind.Create, ResourceOperationKind.Rename, ResourceOperationKind.Delete));
        ws.setWorkspaceEdit(wsEdit);
        // The four workspace/*/refresh requests are implemented below (refreshSemanticTokens & co.), but a
        // server only sends one to a client that declares refreshSupport: clangd, rust-analyzer, jdtls and
        // typescript-language-server all gate on it, so a header edit left dependent tabs on stale tokens.
        ws.setSemanticTokens(new SemanticTokensWorkspaceCapabilities(true));
        ws.setInlayHint(new InlayHintWorkspaceCapabilities(true));
        ws.setDiagnostics(new DiagnosticWorkspaceCapabilities(true));
        ws.setFoldingRange(new FoldingRangeWorkspaceCapabilities(true));
        ws.setCodeLens(new CodeLensWorkspaceCapabilities(true)); // jdtls asks too (B2)
        ws.setInlineValue(new InlineValueWorkspaceCapabilities(true)); // refreshInlineValues below
        cc.setWorkspace(ws);
        return cc;
    }

    /**
     * Whether jdtls should format as you type ({@code java.format.onType.enabled}), mirroring
     * {@code Settings.lspOnTypeFormatting}. jdtls registers its on-type formatting provider dynamically and
     * only while this preference is on, so without it the feature is dead for Java however the editor's own
     * gate is set.
     */
    private volatile boolean javaOnTypeFormatting;

    /** bash-language-server's {@code bashIde} section for this session (null until the manager sets it). */
    private volatile @Nullable BashIdeConfig bashIde;

    /**
     * Sets the {@code bashIde} section this session answers and pushes. A server that runs elsewhere — another
     * host, a container, WSL — is told to look ShellCheck and shfmt up on that side's PATH
     * ({@link BashIdeConfig#forRemote}): a container or WSL folder is a local path, but this machine's tool paths
     * mean nothing there. A running Bash server gets the change pushed; it re-reads its
     * configuration, and every open document is sent again: 5.6 re-lints only the one it heard of last (B8).
     */
    void setBashIde(@Nullable BashIdeConfig config) {
        BashIdeConfig next = config == null || ExecTargets.runsHere(root) ? config : config.forRemote();
        boolean changed = !Objects.equals(bashIde, next);
        bashIde = next;
        if (changed && "bash".equals(serverId) && ready()) {
            pushConfiguration();
            // 5.6 re-lints only the document it heard of last; every other tab kept what the old settings said (B8)
            resyncOpenDocuments();
        }
    }

    /** Where the open documents are re-sent from: the thread every other document sync comes from. */
    private volatile Executor clientThread = Runnable::run;

    /** Sets {@link #clientThread} ({@link LspManager}: the FX thread, so a re-sync never races an edit's). */
    void setClientThread(Executor thread) {
        clientThread = thread;
    }

    /** Whether the Bash server's first {@code workspace/configuration} has been answered. */
    private final AtomicBoolean configuredOnce = new AtomicBoolean();

    /**
     * The server's {@code workspace/configuration} request has been answered (on the reader thread, the answer
     * already queued for the writer). bash-language-server lints nothing that arrives before it has that answer
     * and then only the document it heard of last, so every tab opened while it started — a restored session,
     * several files opened at once, a restart — showed no problems until it was edited. Each
     * open document is sent again, unchanged, which the server lints like any change.
     */
    void configurationAnswered() {
        if (BashShims.isBash(serverId) && configuredOnce.compareAndSet(false, true)) {
            clientThread.execute(this::resyncOpenDocuments);
        }
    }

    /** Re-sends every open document's text, unchanged, under a new version: the server analyses it again. */
    void resyncOpenDocuments() {
        for (var e : openers.entrySet()) {
            if (!e.getValue().isEmpty()) {
                resend(e.getKey());
            }
        }
    }

    /**
     * Opens {@code uri}, a file no window has open, and closes it again at once, sending {@code text}: the Bash
     * server reads a workspace file once and has no watched-files handler, so a library changed on disk kept its
     * old functions and lines until a restart. Not sent while the server starts: it reads the
     * disk then anyway. The close clears what it publishes for the file; a late, versioned publish for a document
     * that is not open is dropped by the manager.
     */
    void reanalyze(String uri, String text) {
        if (!ready() || isOpen(uri)) {
            return;
        }
        String wire = named.toWire(uri);
        server().getTextDocumentService()
                .didOpen(new DidOpenTextDocumentParams(
                        new TextDocumentItem(wire, LspServerRegistry.protocolLanguageId("shell"), 1, text)));
        server().getTextDocumentService().didClose(new DidCloseTextDocumentParams(new TextDocumentIdentifier(wire)));
    }

    /** The explainshell endpoint this Bash session's server is sent (blank = none: hover asks no one else). */
    String explainshellEndpoint() {
        return effectiveBashIde().sentExplainshellEndpoint();
    }

    /**
     * The {@code bashIde} section this session sends: what it was given (else the server's defaults), with
     * background analysis off when the workspace is a folder nobody should walk — home, the temp folder or a
     * filesystem root, which is what a loose {@code ~/.bashrc} or {@code /tmp/x.sh} gets as its root.
     */
    private BashIdeConfig effectiveBashIde() {
        BashIdeConfig base = bashIde == null ? BashIdeConfig.defaults() : bashIde;
        return RootResolver.isBroadRoot(root) ? base.withBackgroundAnalysisMaxFiles(0) : base;
    }

    /** The Python interpreter this session's Pyright analyses with (null = the server's own choice). */
    private volatile @Nullable String pythonPath;

    /**
     * Sets the interpreter a Python server is told about ({@code python.pythonPath}); a running server gets the
     * change pushed, re-reads its configuration and re-resolves every import against the new environment.
     */
    void setPythonPath(@Nullable String path) {
        String next = path == null || path.isBlank() ? null : path;
        boolean changed = !Objects.equals(pythonPath, next);
        pythonPath = next;
        if (changed && "python".equals(serverId) && ready()) {
            pushConfiguration();
        }
    }

    /** Whether this Python session checks its whole project, not only the open files. */
    private volatile boolean pythonWorkspaceDiagnostics;

    /** Sets {@link #pythonWorkspaceDiagnostics}; a running Python server is pushed the change. */
    void setPythonWorkspaceDiagnostics(boolean workspace) {
        boolean changed = pythonWorkspaceDiagnostics != workspace;
        pythonWorkspaceDiagnostics = workspace;
        if (changed && "python".equals(serverId) && ready()) {
            pushConfiguration();
        }
    }

    /** The interpreter last given to this session (null = none). */
    @Nullable
    String pythonPath() {
        return pythonPath;
    }

    /** jdtls's {@code java.cleanup.actions}: the clean-ups {@code java/cleanup} runs (Settings → Java clean-ups). */
    private volatile List<String> javaCleanups = List.of();

    /** jdtls's {@code java.completion.filteredTypes}: types never offered or imported (Settings → Java). */
    private volatile List<String> javaFilteredTypes = LspServerSettings.FILTERED_TYPES;

    /** Sets {@link #javaFilteredTypes} and, for a running Java server, pushes them. */
    void setJavaFilteredTypes(List<String> types) {
        List<String> next = types == null ? List.of() : List.copyOf(types);
        boolean changed = !next.equals(javaFilteredTypes);
        javaFilteredTypes = next;
        if (changed && LspServerRegistry.JAVA_SERVER_ID.equals(serverId) && ready()) {
            pushConfiguration();
        }
    }

    /** Sets {@link #javaCleanups} and, for a running Java server, pushes them. */
    void setJavaCleanups(List<String> cleanups) {
        List<String> next = cleanups == null ? List.of() : List.copyOf(cleanups);
        boolean changed = !next.equals(javaCleanups);
        javaCleanups = next;
        if (changed && LspServerRegistry.JAVA_SERVER_ID.equals(serverId) && ready()) {
            pushConfiguration();
        }
    }

    /**
     * Pushes the project's style again — its {@code .editorconfig}, formatter profile or build file changed — so
     * Organize Imports and Format follow it without a restart.
     */
    void refreshProjectSettings() {
        if (LspServerRegistry.JAVA_SERVER_ID.equals(serverId) && ready()) {
            pushConfiguration();
        }
    }

    /**
     * jdtls's {@code java.configuration.runtimes} (with its default JDK), sent in every settings push: a push
     * without them left the start's, so a changed Default JDK never reached a running jdtls (Java debug review 2,
     * B102). Empty: none known (not a Java server).
     */
    private volatile List<Map<String, Object>> javaRuntimes = List.of();

    /**
     * Whether this jdtls started on a folder that is not trusted, so its Maven and Gradle imports are off (see
     * {@link UntrustedBuilds}); every settings push keeps them off. Set before the start and never changed: trusting
     * the folder restarts the server instead.
     */
    private volatile boolean buildImportsOff;

    /**
     * Whether this jdtls's folder has a Maven or Gradle build it did not load ({@link #buildImportsOff} on a folder
     * that holds one): what the Trust Folder notice on its files says.
     */
    private volatile boolean buildNotLoaded;

    /** Whether this session's folder was trusted when it started (see {@link UntrustedBuilds}); true until told. */
    private volatile boolean startedTrusted = true;

    /** Records how the folder's trust shaped this start: trusted or not, and for jdtls whether a build was left out. */
    void setStartTrust(boolean trusted, boolean importsOff, boolean buildPresent) {
        startedTrusted = trusted;
        buildImportsOff = importsOff;
        buildNotLoaded = importsOff && buildPresent;
    }

    /** See {@link #startedTrusted}. */
    boolean startedTrusted() {
        return startedTrusted;
    }

    /** See {@link #buildImportsOff}. */
    public boolean buildImportsOff() {
        return buildImportsOff;
    }

    /** See {@link #buildNotLoaded}. */
    public boolean buildNotLoaded() {
        return buildNotLoaded;
    }

    /** {@link #javaRuntimes}: the JDKs jdtls was told about, the default one marked. */
    List<Map<String, Object>> javaRuntimes() {
        return javaRuntimes;
    }

    /** Sets {@link #javaRuntimes} and, for a running Java server, pushes them when they changed. */
    void setJavaRuntimes(List<Map<String, Object>> runtimes) {
        List<Map<String, Object>> next = runtimes == null ? List.of() : List.copyOf(runtimes);
        boolean changed = !next.equals(javaRuntimes);
        javaRuntimes = next;
        if (changed && LspServerRegistry.JAVA_SERVER_ID.equals(serverId) && ready()) {
            pushConfiguration();
        }
    }

    /** Whether jdtls downloads every dependency's sources at import (Maven and Gradle). */
    private volatile boolean javaDownloadSources;

    /** Sets {@link #javaDownloadSources} and, for a running Java server, pushes it. */
    void setJavaDownloadSources(boolean enabled) {
        boolean changed = javaDownloadSources != enabled;
        javaDownloadSources = enabled;
        if (changed && LspServerRegistry.JAVA_SERVER_ID.equals(serverId) && ready()) {
            pushConfiguration();
        }
    }

    /** Sets {@link #javaOnTypeFormatting} and, for a running Java server, pushes the changed preference. */
    void setJavaOnTypeFormatting(boolean enabled) {
        boolean changed = javaOnTypeFormatting != enabled;
        javaOnTypeFormatting = enabled;
        if (changed && LspServerRegistry.JAVA_SERVER_ID.equals(serverId) && ready()) {
            pushConfiguration();
        }
    }

    /**
     * Pushes this server's own settings via workspace/didChangeConfiguration. A server Editora has no
     * settings for is sent nothing — see {@link LspServerSettings}.
     */
    private void pushConfiguration() {
        if (LspServerRegistry.JAVA_SERVER_ID.equals(serverId) && onFxThread()) {
            // jdtls's settings carry the project's style, read from its build file, formatter profile and
            // .editorconfig: read and pushed on a thread of its own, in order (PERF-01, Pauta 6.2.0).
            JAVA_STYLE.execute(this::pushConfiguration);
            return;
        }
        Map<String, Object> settings = TypeScriptServer.SERVER_ID.equals(serverId)
                ? typeScriptSettings
                : LspServerSettings.push(
                        serverId, javaOnTypeFormatting, effectiveBashIde(), pythonPath, pythonWorkspaceDiagnostics);
        Map<String, Object> xml = xmlSettings;
        if (xml != null && XmlServerSettings.isLemminx(serverId)) {
            settings = Map.of(XmlServerSettings.SECTION, xml); // lemminx's own; for a pom, with lemminx-maven's
        }
        if (HtmlServerSettings.SERVER_ID.equals(serverId)) {
            settings = htmlSettings.push(); // VS Code's defaults and the user's; the server re-asks per document
        }
        if (settings == null) {
            return;
        }
        if (LspServerRegistry.JAVA_SERVER_ID.equals(serverId) && settings.get("java") instanceof Map<?, ?> javaMap) {
            @SuppressWarnings("unchecked")
            Map<String, Object> own = (Map<String, Object>) javaMap;
            Map<String, Object> merged = JavaProjectSettings.merge(
                    own,
                    JavaProjectSettings.withJdtlsDefaults(
                            JavaProjectSettings.forRoot(root, uris == WireUris.LOCAL ? null : uris::toWire)));
            // The clean-ups java/cleanup runs; never jdtls's own on-save switch (Editora runs them after a save).
            merged.put("cleanup", Map.of("actions", javaCleanups));
            Map<String, Object> completion = new HashMap<>();
            if (merged.get("completion") instanceof Map<?, ?> c) {
                c.forEach((k, v) -> completion.put(String.valueOf(k), v));
            }
            completion.put("filteredTypes", javaFilteredTypes);
            merged.put("completion", completion);
            JavaLibrarySources.into(merged, javaDownloadSources);
            merged = ServerInitOptions.withRuntimes(merged, javaRuntimes); // the JDKs, and which one is the default
            if (buildImportsOff) {
                merged = UntrustedBuilds.withImportsOff(merged); // an untrusted folder's build stays unloaded
            }
            settings = Map.of("java", merged); // the project's own style, and the chosen clean-ups
        }
        try {
            server().getWorkspaceService()
                    .didChangeConfiguration(new DidChangeConfigurationParams(Objects.requireNonNull(frozen(settings))));
        } catch (RuntimeException e) {
            LOG.log(Level.FINE, "didChangeConfiguration failed", e);
        }
    }

    /** Where a Java server's settings push reads the project's style: one thread, so pushes stay in order. */
    private static final ExecutorService JAVA_STYLE = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().daemon().name("java-style").factory());

    private static boolean onFxThread() {
        try {
            return Platform.isFxApplicationThread();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** The poms this session's lemminx-maven was told to leave out of its workspace, by wire URI. */
    private final Map<String, Path> leftOutOfWorkspace = new ConcurrentHashMap<>();

    /**
     * Takes {@code poms} (pom files by wire URI) out of the server's workspace: a
     * {@code workspace/didChangeWorkspaceFolders} that removes each file, which lemminx-maven applies to every
     * workspace pom under the removed path — so to that one pom. Returns the ones newly left out: none while the
     * server is not ready, when nothing can be sent (E Gaps). They stay out for this session: lemminx-maven
     * never rebuilds a closed pom, so one put back would bring its failed build back with it.
     */
    List<Path> leaveOutOfWorkspace(Map<String, Path> poms) {
        if (!ready()) {
            return List.of();
        }
        Map<String, Path> fresh = new LinkedHashMap<>();
        poms.forEach((uri, pom) -> {
            if (!leftOutOfWorkspace.containsKey(uri)) {
                fresh.put(uri, pom);
            }
        });
        if (fresh.isEmpty()) {
            return List.of();
        }
        try {
            server().getWorkspaceService()
                    .didChangeWorkspaceFolders(new DidChangeWorkspaceFoldersParams(new WorkspaceFoldersChangeEvent(
                            List.of(),
                            fresh.keySet().stream()
                                    .map(u -> new WorkspaceFolder(u, u.substring(u.lastIndexOf('/') + 1)))
                                    .toList())));
        } catch (RuntimeException e) {
            LOG.log(Level.FINE, "didChangeWorkspaceFolders failed", e);
            return List.of();
        }
        leftOutOfWorkspace.putAll(fresh);
        return List.copyOf(fresh.values());
    }

    /** Whether {@code uri} (a wire URI) was left out of this session's workspace ({@link #leaveOutOfWorkspace}). */
    boolean leftOutOfWorkspace(String uri) {
        return leftOutOfWorkspace.containsKey(uri);
    }

    /** Every pom left out of this session's workspace ({@link #leaveOutOfWorkspace}). */
    List<Path> leftOutOfWorkspace() {
        return List.copyOf(leftOutOfWorkspace.values());
    }

    /**
     * How many coordinate completions lemminx-maven failed on its workspace list: with
     * {@code xml.logs.client} on it logs the participant's exception (a null project in
     * {@code internalCollectWorkspaceArtifacts}) before it answers with markup only. The proof that an empty answer
     * is the broken one and not an honest no-match.
     */
    private final AtomicInteger workspaceCompletionFailures = new AtomicInteger();

    /** See {@link #workspaceCompletionFailures}. */
    int workspaceCompletionFailures() {
        return workspaceCompletionFailures.get();
    }

    /**
     * When {@link #start} launched this session's server (epoch millis; 0 before): a pom changed on disk after it is
     * one the server may not have built yet.
     */
    private volatile long startedMillis;

    /** See {@link #startedMillis}. */
    long startedMillis() {
        return startedMillis;
    }

    /**
     * The line of a logged failure that says what went wrong: the first naming an exception (lemminx's log record
     * starts with a timestamp and the logger's method), else its first line. Pure.
     */
    static String failureLine(@Nullable String message) {
        String m = withoutStack(message);
        return m.lines()
                .map(String::strip)
                .filter(l -> l.contains("Exception") || l.contains("Error:"))
                .findFirst()
                .orElseGet(() -> firstLine(m));
    }

    /** {@code message} up to its first stack frame ({@code "\tat …"}). Pure. */
    static String withoutStack(@Nullable String message) {
        String m = message == null ? "" : message;
        int at = m.indexOf("\n\tat ");
        return at < 0 ? m : m.substring(0, at);
    }

    /** Whether {@code message} is lemminx-maven's coordinate completion failing on its workspace's projects. Pure. */
    static boolean mavenWorkspaceCompletionFailed(@Nullable String message) {
        return message != null
                && message.contains("MavenCompletionParticipant")
                && message.contains("internalCollectWorkspaceArtifacts");
    }

    /** lemminx's {@code xml} object for this session's root ({@link XmlServerSettings#section}; null: none yet). */
    private volatile java.util.@Nullable Map<String, Object> xmlSettings;

    /** Sets lemminx's {@code xml} object; a running XML server gets it pushed when it changed. */
    void setXmlSettings(Map<String, Object> settings) {
        boolean changed = !Objects.equals(xmlSettings, settings);
        xmlSettings = settings;
        if (changed && XmlServerSettings.isLemminx(serverId) && ready()) {
            pushConfiguration();
        }
    }

    /** The {@code xml} object this session was last given (null: none). */
    java.util.@Nullable Map<String, Object> xmlSettings() {
        return xmlSettings;
    }

    /** The HTML server's settings for this session's root ({@link HtmlServerSettings}). */
    private volatile HtmlServerSettings htmlSettings = HtmlServerSettings.defaults();

    /**
     * Sets the HTML server's settings; a running HTML server gets them pushed when they changed, which makes it drop
     * every document's cached answer and ask again (D3: the auto-close switch takes effect at once).
     */
    void setHtmlSettings(@Nullable HtmlServerSettings settings) {
        HtmlServerSettings next = settings == null ? HtmlServerSettings.defaults() : settings;
        boolean changed = !next.equals(htmlSettings);
        htmlSettings = next;
        if (changed && HtmlServerSettings.SERVER_ID.equals(serverId) && ready()) {
            pushConfiguration();
        }
    }

    /** The HTML server's settings this session was last given (the defaults until then). */
    HtmlServerSettings htmlSettings() {
        return htmlSettings;
    }

    /** typescript-language-server's {@code javascript}/{@code typescript} settings (null: none to send). */
    private volatile java.util.@Nullable Map<String, Object> typeScriptSettings;

    /** Sets the TypeScript settings ({@link TypeScriptServer#settings}); a running server gets them pushed. */
    void setTypeScriptSettings(Map<String, Object> settings) {
        boolean changed = !Objects.equals(typeScriptSettings, settings);
        typeScriptSettings = settings;
        if (changed && TypeScriptServer.SERVER_ID.equals(serverId) && ready()) {
            pushConfiguration();
        }
    }

    /**
     * A document's indentation by its wire URI, for the TypeScript server's {@code formattingOptions} question
     * and jdtls's {@code java.format.tabSize} / {@code insertSpaces}.
     */
    void setIndentForUri(Function<String, @Nullable FormattingIndent> lookup) {
        primary.indentForUri = lookup == null ? uri -> null : lookup;
    }

    /** The first answer any window gives for a document's indentation. */
    private @Nullable FormattingIndent indentForUri(@Nullable String uri) {
        if (uri == null) {
            return null;
        }
        for (Client c : clients) {
            FormattingIndent indent = c.indentForUri.apply(uri);
            if (indent != null) {
                return indent;
            }
        }
        return null;
    }

    /** A folder put first on the local server's PATH (the resolved Node.js's bin folder), or null. */
    private volatile @Nullable Path pathPrepend;

    void setPathPrepend(@Nullable Path dir) {
        pathPrepend = dir;
    }

    /** {@code dir} put in front of the PATH value {@code existing} (null/blank: just {@code dir}). Pure. */
    static @Nullable String prependedPath(@Nullable String existing, String dir, String separator) {
        if (dir == null || dir.isBlank()) {
            return existing;
        }
        return existing == null || existing.isBlank() ? dir : dir + separator + existing;
    }

    /** The environment key PATH is stored under (Windows spells it {@code Path}). Pure. */
    static String pathKey(Map<String, String> env) {
        for (String key : env.keySet()) {
            if (key.equalsIgnoreCase("PATH")) {
                return key;
            }
        }
        return "PATH";
    }

    boolean isInitialized() {
        return initialized;
    }

    /**
     * TEST SEAM — attaches an in-process {@link LanguageServer} as if {@code initialize} had just completed,
     * instead of forking a real one ({@link #start()}). Mirrors {@code WindowManager.buildWindowForTest}.
     *
     * <p>This exists because the two classes that build every request Editora puts on the wire —
     * {@code LanguageServerSession} and {@link LspManager} — were only reachable through a forked subprocess,
     * so nothing asserted <em>what we actually send</em>. That is not a hypothetical gap: #725 (the
     * {@code TriggerCharacter} branch of {@link #signatureHelp} was unreachable, so every request claimed
     * {@code Invoked}) and #715 (an inlay-hint range one line past the end of the document, which jdtls
     * answers with an empty list rather than an error) both lived here and were invisible to the suite, while
     * the pure mappers beside them — at 90-100% coverage — had none.
     *
     * <p>Flushes the pending queue exactly as the real handshake does, so a test can also exercise the
     * queue-until-ready path by calling document methods before attaching.
     */
    WireUris uris() {
        return named;
    }

    /**
     * Shows the server document {@code key} as the file {@code wireUri}, its text passed through
     * {@code wireText} on the way out ({@link JavaScriptShadow}). Call before {@link #didOpen}; the alias
     * lasts until {@link #didClose} has been sent. Such a document always syncs in full, since an
     * incremental splice is computed on the editor's text, not the rewritten one.
     */
    void alias(String key, String wireUri, UnaryOperator<String> wireText) {
        aliasUris.put(key, wireUri);
        aliasTexts.put(key, wireText);
    }

    /**
     * Sends document {@code key} to the server as {@code wireText} makes it, under its own name: an HTML Template
     * with its template tags blanked out ({@link com.editora.text.TemplateMask}). The rewrite keeps every
     * character's offset, so positions need no mapping, and a change still goes out as a splice (of the rewritten
     * texts) where the server takes splices. Call before {@link #didOpen}; lasts until {@link #didClose}.
     */
    void rewrite(String key, UnaryOperator<String> wireText) {
        aliasTexts.put(key, wireText);
    }

    /** Whether {@code key} is sent rewritten under its own name ({@link #rewrite}). */
    boolean isRewritten(String key) {
        return aliasTexts.containsKey(key) && !aliasUris.containsKey(key);
    }

    /** Whether {@code key} is shown to the server as another file ({@link #alias}). */
    boolean isAliased(String key) {
        return aliasUris.containsKey(key);
    }

    /** {@code text} of document {@code key} as the server is to receive it. */
    private String wireText(String key, String text) {
        var rewrite = aliasTexts.get(key);
        return rewrite == null ? text : rewrite.apply(text);
    }

    /** TEST SEAM: a server that names documents differently from their keys, as a remote one will. */
    void setUrisForTest(WireUris testUris) {
        uris = testUris;
    }

    private TextDocumentIdentifier doc(String key) {
        return new TextDocumentIdentifier(named.toWire(key));
    }

    /**
     * Connects LSP4J to the server's streams: everything it sends goes through one ordered writer thread, so no
     * caller — least of all the FX thread — ever blocks in a pipe write when the server stops reading its stdin,
     * and the messages are encoded there too ({@link DeferredSyncConsumer}).
     */
    private void connect(InputStream in, OutputStream rawOut, String writerName) {
        AsyncPipeWriter out = new AsyncPipeWriter(rawOut, writerName, this::onInputStalled);
        out.setEndOnEncodeFailure(true); // a dropped document change leaves the server's copy behind for good (S9)
        writer = out;
        // The builder keeps its JSON handler to itself; the deferred encoding needs the same one LSP4J encodes
        // every other message with.
        var json = new AtomicReference<MessageJsonHandler>();
        Launcher<LanguageServer> launcher = new Launcher.Builder<LanguageServer>() {
            @Override
            protected MessageJsonHandler createJsonHandler() {
                json.set(super.createJsonHandler());
                return json.get();
            }
        }.setLocalService(this)
                .setRemoteInterface(JdtLanguageServer.class)
                .setInput(in)
                .setOutput(out)
                .setExecutorService(executor)
                // LSP4J wraps both directions with this; only its stream writer is the outgoing end.
                .wrapMessages(consumer -> consumer instanceof StreamMessageConsumer
                        ? new IntegerRequestIds(new DeferredSyncConsumer(consumer, out, json::get)) // ElixirLS
                        : new AfterRequestConsumer(consumer, "workspace/configuration", this::configurationAnswered))
                .create();
        this.launcher = launcher;
        server = launcher.getRemoteProxy();
        listening = launcher.startListening();
    }

    /**
     * TEST SEAM — {@link #attachForTest} with the messages going over a wire as with a real server: {@code
     * testServer} is served by LSP4J at the other end of a pair of pipes, so what this session sends is encoded and
     * written on its writer thread and decoded on LSP4J's.
     */
    void attachWiredForTest(LanguageServer testServer, ServerCapabilities caps) throws IOException {
        TestPipe up = new TestPipe();
        TestPipe down = new TestPipe();
        LSPLauncher.createServerLauncher(testServer, up.in, down.out).startListening();
        connect(down.in, up.out, "lsp-writer-test");
        LanguageServer wired = Objects.requireNonNull(server, "connected");
        attachForTest(wired, caps);
    }

    /** A pipe for {@link #attachWiredForTest}: chunks handed over a queue, whichever threads read and write. */
    private static final class TestPipe {
        private final BlockingQueue<byte[]> chunks = new LinkedBlockingQueue<>();

        final OutputStream out = new OutputStream() {
            @Override
            public void write(int b) {
                chunks.add(new byte[] {(byte) b});
            }

            @Override
            public void write(byte[] b, int off, int len) {
                chunks.add(Arrays.copyOfRange(b, off, off + len));
            }
        };

        final InputStream in = new InputStream() {
            private byte[] current = new byte[0];
            private int at;

            @Override
            public int read() throws IOException {
                byte[] one = new byte[1];
                return read(one, 0, 1) < 0 ? -1 : one[0] & 0xff;
            }

            @Override
            public int read(byte[] b, int off, int len) throws IOException {
                if (len == 0) {
                    return 0;
                }
                while (at >= current.length) {
                    try {
                        current = chunks.take();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new InterruptedIOException();
                    }
                    at = 0;
                }
                int n = Math.min(len, current.length - at);
                System.arraycopy(current, at, b, off, n);
                at += n;
                return n;
            }
        };
    }

    void attachForTest(LanguageServer testServer, ServerCapabilities caps) {
        this.server = testServer;
        this.capabilities = caps;
        rememberStaticCapabilities();
        rememberMultiRoot();
        List<Pending> toRun;
        synchronized (this) {
            foldersAnnounced = true; // as initialize would have
            toRun = new ArrayList<>(pending);
            pending.clear();
            toRun.forEach(p -> p.action().run());
            initialized = true;
            initializedOnce = true;
            moveTo(Phase.READY);
        }
    }

    @Nullable
    ServerCapabilities capabilities() {
        return capabilities;
    }

    /** The id of the target the server was started on ({@code local}, a host, a container), or null before. */
    private volatile @Nullable String targetId;

    @Nullable
    String targetId() {
        return targetId;
    }

    Path root() {
        return root;
    }

    // --- Workspace folders (multi-root) ------------------------------------------------------------

    /**
     * The roots this server serves as workspace folders: {@link #root} first, then each root that joined it
     * ({@link #addWorkspaceFolder}). Guarded by {@code this}. The root the process started on can leave the list
     * too, when its last document closed and another folder's are still open; {@link #root} stays where it was.
     */
    private final List<Path> folders = new ArrayList<>();

    /** Whether {@code initialize} has gone out with {@link #folders}: a later change is a notification. Guarded. */
    private boolean foldersAnnounced;

    /** The interpreter each joined Python folder analyses with ("" = none found), by normalized folder. */
    private final Map<Path, String> folderPythonPaths = new ConcurrentHashMap<>();

    /** Per server and command: whether its last session took workspace-folder changes (see {@link #knownMultiRoot}). */
    private static final Map<String, Boolean> MULTI_ROOT_SEEN = new ConcurrentHashMap<>();

    /** The roots this session serves now ({@link #folders}), a copy. */
    synchronized List<Path> folderRoots() {
        return List.copyOf(folders);
    }

    /** How many workspace folders this session serves (1 unless roots joined it). */
    synchronized int folderCount() {
        return folders.size();
    }

    /** Whether {@code folder} is one of this session's workspace folders. */
    synchronized boolean hasFolder(Path folder) {
        return indexOfFolder(folder) >= 0;
    }

    /** Whether {@code file} lies in one of this session's workspace folders (path-component containment). */
    boolean holds(@Nullable Path file) {
        return file != null && MultiRootFolders.deepestHolding(folderRoots(), file) != null;
    }

    /** The deepest workspace folder of this session that holds {@code file}, or null. */
    @Nullable
    Path folderHolding(@Nullable Path file) {
        return MultiRootFolders.deepestHolding(folderRoots(), file);
    }

    private int indexOfFolder(Path folder) {
        Path wanted = folder.toAbsolutePath().normalize();
        for (int i = 0; i < folders.size(); i++) {
            if (folders.get(i).toAbsolutePath().normalize().equals(wanted)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Makes {@code folder} one more workspace folder of this server. Before {@code initialize} has gone out it
     * rides along in it; after, the server is sent {@code workspace/didChangeWorkspaceFolders} (queued behind the
     * handshake, so ahead of the folder's first {@code didOpen}). False when it was one already.
     */
    boolean addWorkspaceFolder(Path folder) {
        synchronized (this) {
            if (indexOfFolder(folder) >= 0) {
                return false;
            }
            folders.add(folder);
            if (!foldersAnnounced) {
                return true;
            }
        }
        whenReady(() -> sendFolderChange(List.of(folder), List.of()));
        return true;
    }

    /** Takes {@code folder} out of this server's workspace ({@code didChangeWorkspaceFolders}, removed). */
    boolean removeWorkspaceFolder(Path folder) {
        synchronized (this) {
            int at = indexOfFolder(folder);
            if (at < 0) {
                return false;
            }
            folders.remove(at);
            folderPythonPaths.remove(folder.toAbsolutePath().normalize());
            if (!foldersAnnounced) {
                return true;
            }
        }
        whenReady(() -> sendFolderChange(List.of(), List.of(folder)));
        return true;
    }

    private void sendFolderChange(List<Path> added, List<Path> removed) {
        if (isDisposed()) {
            return;
        }
        try {
            server().getWorkspaceService()
                    .didChangeWorkspaceFolders(new DidChangeWorkspaceFoldersParams(
                            new WorkspaceFoldersChangeEvent(wireFolders(added), wireFolders(removed))));
        } catch (RuntimeException e) {
            LOG.log(Level.FINE, "didChangeWorkspaceFolders failed", e);
        }
    }

    /** {@code roots} as the server names them. */
    private List<WorkspaceFolder> wireFolders(List<Path> roots) {
        List<WorkspaceFolder> out = new ArrayList<>(roots.size());
        for (Path r : roots) {
            out.add(new WorkspaceFolder(uris.toWire(DocumentUris.ofDirectory(r)), workspaceFolderName(r)));
        }
        return out;
    }

    /** {@code workspace/workspaceFolders}: the folders this session serves now. */
    @Override
    public CompletableFuture<List<WorkspaceFolder>> workspaceFolders() {
        return CompletableFuture.completedFuture(wireFolders(folderRoots()));
    }

    /**
     * Whether this running server takes workspace-folder changes: said at {@code initialize}
     * ({@link MultiRootFolders#supportsChanges}) or registered since ({@link MultiRootFolders#DID_CHANGE_FOLDERS}).
     */
    boolean supportsWorkspaceFolderChanges() {
        if (MultiRootFolders.supportsChanges(capabilities)) {
            return true;
        }
        for (var r : dynamicRegistrations.values()) {
            if (MultiRootFolders.DID_CHANGE_FOLDERS.equals(r.getMethod())) {
                return true;
            }
        }
        return false;
    }

    private void rememberMultiRoot() {
        MULTI_ROOT_SEEN.put(multiRootKey(serverId, specCommand), supportsWorkspaceFolderChanges());
    }

    private static String multiRootKey(String serverId, List<String> command) {
        return serverId + '\u0000' + String.join("\u0000", command);
    }

    /**
     * Whether the last session of {@code serverId} on {@code command} in this process took workspace-folder
     * changes: a root may then join a session of it that is still starting, instead of starting another.
     */
    static boolean knownMultiRoot(String serverId, List<String> command) {
        return Boolean.TRUE.equals(MULTI_ROOT_SEEN.get(multiRootKey(serverId, command)));
    }

    /** TEST SEAM — forgets what {@link #knownMultiRoot} learned. */
    static void forgetMultiRootForTest() {
        MULTI_ROOT_SEEN.clear();
    }

    /** The command this session was made with (its server's configured command, before it is resolved). */
    List<String> specCommand() {
        return specCommand;
    }

    /**
     * Sets the interpreter a joined Python {@code folder} analyses with; Pyright reads it per folder
     * ({@code workspace/configuration} with that folder's {@code scopeUri}), and a running one is pushed the change
     * so it asks again.
     */
    void setFolderPythonPath(Path folder, @Nullable String path) {
        Path key = folder.toAbsolutePath().normalize();
        String next = path == null || path.isBlank() ? "" : path;
        String prev = folderPythonPaths.put(key, next);
        if (!next.equals(prev) && "python".equals(serverId) && ready()) {
            pushConfiguration();
        }
    }

    /**
     * The interpreter for the folder that holds {@code file}: a joined folder's own, else {@link #pythonPath}
     * (this session's first root's, and what a file in no folder gets).
     */
    @Nullable
    String pythonPathFor(@Nullable Path file) {
        Path folder = folderHolding(file);
        if (folder == null || folder.equals(root.toAbsolutePath().normalize())) {
            return pythonPath;
        }
        String own = folderPythonPaths.get(folder);
        return own == null || own.isEmpty() ? null : own;
    }

    /** TEST SEAM — simulates the server dying on its own (a crash / OOM-kill), which in production arrives
     *  via {@code process.onExit()}. Distinct from {@link #dispose()}: a session that died but was never
     *  disposed is what the auto-restart keys on (#666), and that distinction had no test. */
    void simulateServerDeathForTest() {
        markDead();
    }

    /** TEST SEAM — {@link #simulateServerDeathForTest} for a server that died before it ever answered
     *  {@code initialize}, having said {@code stderr} first (a native build on too old a glibc). */
    void simulateStartupDeathForTest(String stderr) {
        initializedOnce = false;
        firstStderrLine = stderr;
        markDead();
    }

    private void markDead() {
        moveTo(Phase.DEAD); // ignored on a disposed session, which stays DISPOSED
        if (deadReported.compareAndSet(false, true)) {
            initialized = false;
            failPending(new IllegalStateException("language server stopped"));
            failInFlight();
            if (!isDisposed()) {
                // The server died on its own (crash, OOM-kill, instant startup death) — not a deliberate
                // dispose(). Stop the status-bar loading bar NOW: for a process that dies before initialize
                // resolves, the only other exit used to be the 60 s handshake timeout, so the bar spun for a
                // minute over a corpse (#666). A null message stops the bar without writing to the echo area.
                onStatus.accept("Error", null);
            }
            for (Client c : clients) {
                c.onDead.run();
            }
        }
    }

    /** Whether {@link #dispose()} ran — i.e. this session was torn down deliberately. A dead session that was
     *  never disposed died on its own (crash / failed handshake), which is what the auto-restart keys on. */
    boolean isDisposed() {
        return phase.get() == Phase.DISPOSED;
    }

    /** Whether {@link #start()} failed on its own — the command could not be run, or a remote host's
     *  connection broke while it was being started. Such a session is disposed, so it is not a crash. */
    boolean startFailed() {
        return startFailed;
    }

    /** Whether this session ever completed its initialize handshake. */
    boolean initializedOnce() {
        return initializedOnce;
    }

    /** True while the session can actually serve a request — initialized AND its process still alive. */
    boolean isLive() {
        return initialized && !isDisposed() && process != null && process.isAlive();
    }

    private void whenReady(Runnable action) {
        whenReady(null, action);
    }

    /**
     * Runs {@code action} now, or queues it until {@code initialize} completes.
     *
     * <p>A non-null {@code collapseKey} makes this <b>replace</b> any queued action with the same key. That
     * matters for {@code didChange}, whose lambda captures the whole document text: while a server is still
     * initializing (jdtls takes seconds — or forever, if it wedges) the 300 ms debounce queued one entry per
     * typing pause, each pinning a full copy of the file. A 1 MB file and five minutes of typing retained
     * ~1 GB, against the packaged app's {@code -Xmx2g}. Only the latest text per document is worth keeping.
     */
    private void whenReady(@Nullable String collapseKey, Runnable action) {
        whenReady(collapseKey, action, () -> {});
    }

    private void whenReady(@Nullable String collapseKey, Runnable action, Runnable onUnavailable) {
        if (ended()) { // a dead session never initializes again: do not queue for it
            onUnavailable.run();
            return;
        }
        synchronized (this) {
            if (isDisposed()) {
                onUnavailable.run();
                return;
            }
            if (!initialized) {
                Pending next = new Pending(collapseKey, action, onUnavailable);
                int superseded = collapseKey == null ? -1 : supersededIndex(collapseKey);
                if (superseded >= 0) {
                    pending.set(superseded, next);
                } else {
                    pending.add(next);
                }
                return;
            }
        }
        action.run();
    }

    /**
     * The queued entry with {@code key} that a new one may take the place of, or -1. Only when nothing but other keyed
     * entries (other documents' changes) follows it: a request, {@code didSave} or close queued after it was meant for
     * the text it carries. Removing it and appending the new one put that request before the change it followed
     * (LSP/DAP review 2026-12-06, S10). Under the lock.
     */
    private int supersededIndex(String key) {
        for (int i = pending.size() - 1; i >= 0; i--) {
            Pending p = pending.get(i);
            if (p.key() == null) {
                return -1; // a barrier: the new one goes after it
            }
            if (key.equals(p.key())) {
                return i;
            }
        }
        return -1;
    }

    /** A queued call, with an optional key identifying entries a later one supersedes. */
    private record Pending(@Nullable String key, Runnable action, Runnable onUnavailable) {}

    /** Completes request futures whose queued wire action can no longer run, and releases notification data. */
    private void failPending(Throwable failure) {
        List<Pending> abandoned;
        synchronized (this) {
            abandoned = new ArrayList<>(pending);
            pending.clear();
        }
        abandoned.forEach(p -> p.onUnavailable().run());
    }

    // --- Document synchronization (full-text) ---------------------------------------------------

    /** Which windows have each document open: the server is told of the first open and the last close. */
    private final Map<String, Set<Object>> openers = new ConcurrentHashMap<>();

    void didOpen(String uri, String languageId, String text) {
        didOpen(uri, languageId, text, primary);
    }

    /** Leases on this process that are not documents: a debug session running inside it (see LspManager.retain). */
    private int leases;
    /** Run (on the FX thread) once the last lease is released; see {@link #whenUnleased}. */
    private final List<Runnable> onUnleased = new ArrayList<>();

    /** Takes a lease: something other than an open document runs inside this server. */
    synchronized void lease() {
        leases++;
    }

    /** Releases a lease; the last one runs what {@link #whenUnleased} queued, on the FX thread. */
    void unlease() {
        List<Runnable> run;
        synchronized (this) {
            leases = Math.max(0, leases - 1);
            if (leases > 0 || onUnleased.isEmpty()) {
                return;
            }
            run = List.copyOf(onUnleased);
            onUnleased.clear();
        }
        javafx.application.Platform.runLater(() -> run.forEach(Runnable::run));
    }

    /** Whether something other than an open document (a debug session) runs inside this server, in any window. */
    synchronized boolean leased() {
        return leases > 0;
    }

    /** Runs {@code action} once no lease is held, now (on the caller's thread) when none is. */
    void whenUnleased(Runnable action) {
        synchronized (this) {
            if (leases > 0) {
                onUnleased.add(action);
                return;
            }
        }
        action.run();
    }

    /**
     * Whether more than one opener has {@code uri} open: another window sharing this server, or a loan. Then the
     * text the server holds may be another opener's, and a window must send its own before it asks (H1).
     */
    boolean openedMoreThanOnce(String uri) {
        Set<Object> by = openers.get(uri);
        return by != null && by.size() > 1;
    }

    /** Whether a Java document other than {@code uri} is open on this session, in any window. */
    boolean otherJavaDocumentOpen(String uri) {
        for (var e : openers.entrySet()) {
            if (!e.getKey().equals(uri)
                    && e.getKey().endsWith(".java")
                    && !e.getValue().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Opens {@code uri} for {@code opener} (a window). A document another window already has open is not opened
     * again: the server gets this window's text as a change, so it holds what the window it last heard from
     * sees, and each window sends its text before it asks about the document.
     */
    void didOpen(String uri, String languageId, String text, Object opener) {
        Set<Object> by = openers.computeIfAbsent(uri, u -> ConcurrentHashMap.newKeySet());
        boolean first;
        synchronized (by) {
            first = by.isEmpty();
            by.add(opener);
        }
        if (!first && versions.containsKey(uri)) {
            didChange(uri, text);
            return;
        }
        versions.put(uri, 1);
        whenReady(() -> {
            versions.put(uri, 1);
            shadows.put(uri, text); // update in the same order as the wire notification
            sendsSinceResync.remove(uri);
            server().getTextDocumentService()
                    .didOpen(new DidOpenTextDocumentParams(
                            new TextDocumentItem(named.toWire(uri), languageId, 1, wireText(uri, text))));
        });
    }

    /**
     * Syncs {@code text}. Returns false only when the server is known to hold exactly this text already (the very
     * string last sent), so nothing was (or will be) sent — and therefore nothing will make it publish diagnostics
     * again.
     */
    boolean didChange(String uri, String text) {
        return didChange(uri, text, () -> {});
    }

    /**
     * As {@link #didChange(String, String)}; {@code onIdentical} runs on the FX thread when the text turns out to
     * be equal to what the server holds (an edit and its undo). That compare, the diff and the JSON are worked out
     * on the writer thread, in wire order ({@link LazyChangeEvents}, PERF-01, Pauta 6.2.0): such a change still
     * goes out, changing nothing, so the server's version is the one counted here.
     */
    boolean didChange(String uri, String text, Runnable onIdentical) {
        if (changeSyncDisabled()) {
            return true; // server negotiated TextDocumentSyncKind.None — it doesn't track content changes
        }
        boolean[] identical = {false};
        // Collapse: a queued didChange for this uri is superseded by this one (only the latest content
        // matters) — otherwise every typing pause before initialize pins another copy of the document.
        // The full-vs-incremental decision happens INSIDE the queued action (#678): capabilities are only
        // known post-initialize, and the shadow must be read in send order.
        whenReady("didChange:" + uri, () -> {
            if (changeSyncDisabled()) return;
            LazyChangeEvents events = changeEventsFor(uri, text, onIdentical);
            if (events == null) {
                identical[0] = true;
                return; // the very text the server already holds — nothing to sync
            }
            int version = versions.merge(uri, 1, Integer::sum);
            server().getTextDocumentService()
                    .didChange(new DidChangeTextDocumentParams(
                            new VersionedTextDocumentIdentifier(named.toWire(uri), version), events));
            if (writer == null) {
                events.events(); // an in-process server (a test's): no writer thread to work them out on
            }
        });
        return !identical[0]; // a send still queued for initialize has compared nothing yet: reported as sent
    }

    /**
     * Re-sends each other open Java document's text, unchanged, so jdtls reconciles it against the file just saved:
     * an error that save caused or fixed shows in those files without a workspace build, which would compile a Gradle
     * project into Buildship's {@code bin/}.
     */
    void revalidateOtherJavaDocuments(String saved) {
        for (var e : openers.entrySet()) {
            String uri = e.getKey();
            if (uri.equals(saved) || !uri.endsWith(".java") || e.getValue().isEmpty()) {
                continue;
            }
            resend(uri);
        }
    }

    /** Sends {@code uri}'s last-sent text again as a full change with the next version. */
    private void resend(String uri) {
        whenReady("revalidate:" + uri, () -> {
            String text = shadows.get(uri);
            if (text == null || changeSyncDisabled()) return;
            int version = versions.merge(uri, 1, Integer::sum);
            server().getTextDocumentService()
                    .didChange(new DidChangeTextDocumentParams(
                            new VersionedTextDocumentIdentifier(named.toWire(uri), version),
                            List.of(new TextDocumentContentChangeEvent(wireText(uri, text)))));
        });
    }

    /**
     * The change events for syncing {@code text}: under {@code TextDocumentSyncKind.Incremental} (and with
     * a shadow held), the minimal splice vs. the server's last-known content — a fraction of the transport
     * and lets the server process incrementally (#678); otherwise (Full/unspecified/no shadow) the whole
     * text, exactly the previous behavior. Every {@link #RESYNC_EVERY}-th incremental send goes out full as
     * a divergence safety net. The shadow updates unconditionally — it must always equal what the server
     * holds after this send. Null when {@code text} is the very string last sent. Only the bookkeeping is done
     * here; the compare and the splice are worked out by whoever reads the events first, the writer thread.
     */
    private @Nullable LazyChangeEvents changeEventsFor(String uri, String text, Runnable onIdentical) {
        String old = shadows.put(uri, text);
        if (text == old) return null;
        var rewrite = aliasTexts.get(uri);
        if (rewrite != null && aliasUris.containsKey(uri)) {
            return new LazyChangeEvents(old, text, false, rewrite, onIdentical); // see alias()
        }
        if (old == null || changeSyncKind(capabilities) != TextDocumentSyncKind.Incremental) {
            return new LazyChangeEvents(old, text, false, rewrite, onIdentical);
        }
        int count = sendsSinceResync.merge(uri, 1, Integer::sum);
        if (count >= RESYNC_EVERY) {
            sendsSinceResync.put(uri, 0);
            return new LazyChangeEvents(old, text, false, rewrite, onIdentical); // periodic full re-convergence
        }
        return new LazyChangeEvents(old, text, true, rewrite, onIdentical); // a rewrite: a splice of both rewrites
    }

    /** Pure: the server's declared change-sync kind, or null when unspecified (either capability form). */
    static @Nullable TextDocumentSyncKind changeSyncKind(@Nullable ServerCapabilities caps) {
        if (caps == null || caps.getTextDocumentSync() == null) {
            return null;
        }
        var sync = caps.getTextDocumentSync();
        if (sync.isLeft()) {
            return sync.getLeft();
        }
        return sync.getRight() == null ? null : sync.getRight().getChange();
    }

    /**
     * Whether the server explicitly declared {@link TextDocumentSyncKind#None} for change sync — in which
     * case we skip the (debounced, per-edit) {@code didChange} entirely instead of pushing the full text
     * it will ignore. Conservative: an <em>unspecified</em> sync capability keeps the current full-text
     * behavior (we still send), since omitting it is rare and a missed update is worse than a wasted one.
     */
    private boolean changeSyncDisabled() {
        // Unspecified (null kind) keeps the current full-text behavior — a missed update is worse than a
        // wasted one; only an explicit None turns change sync off.
        return capabilities != null && changeSyncKind(capabilities) == TextDocumentSyncKind.None;
    }

    void didSave(String uri, @Nullable String savedText) {
        whenReady(() -> {
            String text = saveIncludesText() && savedText != null ? wireText(uri, savedText) : null;
            server().getTextDocumentService().didSave(new DidSaveTextDocumentParams(doc(uri), text));
        });
    }

    /** Backward-compatible protocol-test helper for servers that do not request save text. */
    void didSave(String uri) {
        didSave(uri, null);
    }

    private boolean saveIncludesText() {
        if (capabilities == null || capabilities.getTextDocumentSync() == null) {
            return false;
        }
        var sync = capabilities.getTextDocumentSync();
        if (!sync.isRight() || sync.getRight() == null || sync.getRight().getSave() == null) {
            return false;
        }
        var save = sync.getRight().getSave();
        return save.isRight()
                && save.getRight() != null
                && Boolean.TRUE.equals(save.getRight().getIncludeText());
    }

    void didClose(String uri) {
        didClose(uri, primary);
    }

    /** Closes {@code uri} for {@code opener}; the server hears of it once no window has it open. */
    void didClose(String uri, Object opener) {
        Set<Object> by = openers.get(uri);
        if (by != null) {
            synchronized (by) {
                by.remove(opener);
                if (!by.isEmpty()) {
                    return;
                }
            }
            openers.remove(uri, by);
        }
        versions.remove(uri);
        whenReady(() -> {
            versions.remove(uri);
            shadows.remove(uri); // remove in wire order; queued changes before this still need their base
            sendsSinceResync.remove(uri);
            server().getTextDocumentService().didClose(new DidCloseTextDocumentParams(doc(uri)));
            aliasUris.remove(uri); // only now: the close itself had to name the alias
            aliasTexts.remove(uri);
        });
    }

    boolean isOpen(String uri) {
        return versions.containsKey(uri);
    }

    /** Current client document version, or null when the URI is not open in this session. */
    @Nullable
    Integer documentVersion(@Nullable String uri) {
        return versions.get(uri);
    }

    /** The text last sent for {@code uri}, or null when it is not open in this session (any window's). */
    @Nullable
    String documentSnapshot(String uri) {
        return shadows.get(uri);
    }

    /** The text last sent for the document the server calls {@code wireUri}, or null when it is not open. */
    private @Nullable String shadowOfWire(@Nullable String wireUri) {
        return wireUri == null ? null : shadows.get(named.toKey(wireUri));
    }

    /** Snapshot of the text sent for each open document, used to reject stale unversioned workspace edits. */
    Map<String, String> documentSnapshots() {
        return Map.copyOf(shadows);
    }

    // --- Requests (return raw LSP futures; LspManager marshals to the FX thread) ----------------

    /**
     * An unchanging copy of a message's parameter tree — maps, lists and JSON copied, other values (strings,
     * numbers, LSP4J objects the server sent) kept — so the writer thread encodes what was sent even when the
     * caller changes its own maps meanwhile (PERF-01, Pauta 6.2.0: see {@link DeferredSyncConsumer}). A copy of
     * collections, not an encoding.
     */
    static @Nullable Object frozen(@Nullable Object value) {
        if (value instanceof JsonElement json) {
            return json.deepCopy();
        }
        if (value instanceof Map<?, ?> map) {
            Map<Object, @Nullable Object> copy = new LinkedHashMap<>();
            map.forEach((k, v) -> copy.put(k, frozen(v)));
            return Collections.unmodifiableMap(copy);
        }
        if (value instanceof List<?> list) {
            return frozenList(list);
        }
        return value;
    }

    /** {@link #frozen} of a list. */
    static List<Object> frozenList(List<?> list) {
        List<Object> copy = new ArrayList<>(list.size());
        for (Object item : list) {
            Object kept = frozen(item);
            copy.add(kept == null ? JsonNull.INSTANCE : kept); // a null goes out as JSON null
        }
        return Collections.unmodifiableList(copy);
    }

    /** Whether {@code e} is (or wraps) a cancellation, which is how a request bound ends a request. */
    private static boolean cancelled(Throwable e) {
        return e instanceof java.util.concurrent.CancellationException
                || e.getCause() instanceof java.util.concurrent.CancellationException;
    }

    /**
     * Runs a server-side command ({@code workspace/executeCommand}) — used to drive jdtls's debug
     * commands ({@code vscode.java.resolveMainClass}/{@code resolveClasspath}/{@code startDebugSession}/…).
     * Queued until {@code initialize} completes; completes exceptionally if the session is disposed first.
     */
    CompletableFuture<Object> executeCommand(String command, List<Object> args) {
        return executeCommand(command, args, REQUEST_TIMEOUT);
    }

    /**
     * As {@link #executeCommand(String, List)}, bounded by {@code timeout} instead of the shared 30 s: a command
     * that does real work first (Metals' {@code debug-adapter-start} compiles the target) must not be cancelled
     * under a caller that asked to wait longer.
     */
    CompletableFuture<Object> executeCommand(String command, List<Object> args, Duration timeout) {
        CompletableFuture<Object> out = new CompletableFuture<>();
        whenReady(
                null,
                () -> {
                    if (isDisposed() || server == null) {
                        out.completeExceptionally(new IllegalStateException("language server not available"));
                        return;
                    }
                    try {
                        track(bounded(
                                        server().getWorkspaceService()
                                                .executeCommand(new ExecuteCommandParams(
                                                        command, args == null ? List.of() : frozenList(args))),
                                        timeout,
                                        this))
                                .whenComplete((r, e) -> {
                                    if (e != null) {
                                        // The bound cancels the request; its caller is told it ran out of time.
                                        out.completeExceptionally(
                                                cancelled(e) && !isDisposed()
                                                        ? new java.util.concurrent.TimeoutException(
                                                                command + " took longer than " + timeout)
                                                        : e);
                                    } else {
                                        out.complete(r);
                                    }
                                });
                    } catch (RuntimeException ex) {
                        out.completeExceptionally(ex);
                    }
                },
                () -> out.completeExceptionally(new IllegalStateException("language server not available")));
        return out;
    }

    /**
     * TEST SEAM (inert in production, like {@link #attachForTest}): intercepts the custom {@code java/…}
     * traffic, which otherwise goes out through the launcher's raw endpoint and so is invisible to a
     * {@link org.eclipse.lsp4j.services.LanguageServer} test double.
     *
     * <p>It exists because request-vs-notification is a real hazard here: jdtls declares some extensions
     * {@code void}, and sending one of those as a request hangs until the timeout rather than failing.
     */
    interface RawSink {
        CompletableFuture<Object> request(String method, Object params);

        void notification(String method, Object params);
    }

    private volatile @Nullable RawSink rawSinkForTest;

    void setRawSinkForTest(RawSink sink) {
        this.rawSinkForTest = sink;
    }

    /**
     * Sends a <b>non-standard</b> request the typed {@link LanguageServer} proxy can't express — e.g. jdtls's
     * {@code java/classFileContents} (#665) — via the launcher's raw JSON-RPC endpoint. The result is the
     * gson-decoded payload (lsp4j has no registered response type for an unknown method, so expect a
     * {@code JsonElement}/{@code JsonPrimitive}). Queued until {@code initialize} completes.
     */
    CompletableFuture<Object> rawRequest(String method, Object params) {
        return rawRequest(method, params, REQUEST_TIMEOUT);
    }

    /** {@link #rawRequest(String, Object)} with its own budget, for a request that legitimately runs long. */
    CompletableFuture<Object> rawRequest(String method, Object params, Duration timeout) {
        RawSink sink = rawSinkForTest;
        if (sink != null) {
            return sink.request(method, params);
        }
        CompletableFuture<Object> out = new CompletableFuture<>();
        whenReady(
                null,
                () -> {
                    Launcher<LanguageServer> l = launcher;
                    if (isDisposed() || l == null) {
                        out.completeExceptionally(new IllegalStateException("language server not available"));
                        return;
                    }
                    try {
                        track(bounded(l.getRemoteEndpoint().request(method, params), timeout, this))
                                .whenComplete((r, e) -> {
                                    if (e != null) {
                                        out.completeExceptionally(e);
                                    } else {
                                        out.complete(r);
                                    }
                                });
                    } catch (RuntimeException ex) {
                        out.completeExceptionally(ex);
                    }
                },
                () -> out.completeExceptionally(new IllegalStateException("language server not available")));
        return out;
    }

    /**
     * Sends a custom <b>notification</b> (no reply expected) — the counterpart to {@link #rawRequest} for
     * the jdtls extensions declared {@code void}, such as {@code java/projectConfigurationUpdate} (#746).
     *
     * <p>Sending one of those as a request instead would hang until the timeout: the server never answers a
     * method it declares as a notification.
     */
    void rawNotify(String method, Object params) {
        RawSink sink = rawSinkForTest;
        if (sink != null) {
            sink.notification(method, params);
            return;
        }
        whenReady(() -> {
            Launcher<LanguageServer> l = launcher;
            if (isDisposed() || l == null) {
                return;
            }
            try {
                l.getRemoteEndpoint().notify(method, params);
            } catch (RuntimeException ignored) {
                LOG.log(Level.FINE, "notification failed: " + method, ignored);
            }
        });
    }

    /** Code actions ({@code textDocument/codeAction}) for {@code range}, with the client-known diagnostics
     *  overlapping it as context (quick fixes key off them) → the actions, or empty (#670). */
    CompletableFuture<List<Either<Command, CodeAction>>> codeAction(
            String uri, Range range, List<Diagnostic> diagnostics) {
        return codeAction(uri, range, diagnostics, null);
    }

    /** As above, asking only for the {@code only} kinds (null: whatever the server offers). */
    CompletableFuture<List<Either<Command, CodeAction>>> codeAction(
            String uri, Range range, List<Diagnostic> diagnostics, @Nullable List<String> only) {
        if (!ready()) {
            return CompletableFuture.completedFuture(List.of());
        }
        var context = new CodeActionContext(diagnostics == null ? List.of() : diagnostics);
        if (only != null) {
            context.setOnly(only);
        } else if (TypeScriptServer.SERVER_ID.equals(serverId)) {
            // typescript-language-server offers its source actions (fix all, add missing imports, organize)
            // only when they are asked for by kind.
            context.setOnly(TypeScriptServer.CODE_ACTION_KINDS);
        }
        var params = new CodeActionParams(doc(uri), range, context);
        return bounded(server().getTextDocumentService().codeAction(params))
                .<List<Either<Command, CodeAction>>>thenApply(l -> {
                    if (l != null && BashShims.isBash(serverId)) { // ShellCheck's fixes count code points (B2)
                        BashShims.codeActionsToUtf16(l, named.toWire(uri), shadows.get(uri));
                    }
                    return l == null ? List.of() : List.copyOf(l);
                })
                .exceptionally(t -> List.of());
    }

    /** Resolves a code action ({@code codeAction/resolve}) to fill in its deferred {@code edit}; the action
     *  unchanged before the server is ready. A refusal fails the future, so the caller can say why (BN9). */
    CompletableFuture<CodeAction> resolveCodeAction(CodeAction action) {
        if (!ready()) {
            return CompletableFuture.completedFuture(action);
        }
        return bounded(server().getTextDocumentService().resolveCodeAction(action));
    }

    /** Handler for a server-initiated {@code workspace/applyEdit}: {@code accept(edit, respond)} — the
     *  handler applies (on whatever thread it marshals to) and answers via {@code respond}. Default: refuse. */
    void setOnApplyEdit(BiConsumer<WorkspaceEdit, Consumer<Boolean>> handler) {
        primary.onApplyEdit = handler == null ? (edit, respond) -> respond.accept(false) : handler;
    }

    /** {@code window/workDoneProgress/create} — the server allocates a progress token. Accepted (we key
     *  nothing off tokens; begin/report/end arrive via {@code $/progress}). lsp4j's default throws. */
    @Override
    public CompletableFuture<Void> createProgress(WorkDoneProgressCreateParams params) {
        return CompletableFuture.completedFuture(null);
    }

    /**
     * {@code $/progress} (#683): a server's long-running work — jdtls project import/indexing, gopls
     * loading, rust-analyzer's initial check. Begin starts the status-bar loading bar (with the title in
     * the echo area); End stops it. Per-step Report notifications are deliberately NOT echoed — jdtls
     * emits hundreds and the echo area is one line — the bar alone signals "still working"; they only tell the
     * UI the work is alive ({@link #reportActivity}). Each token is said begun once and ended once: a repeated
     * Begin, or an End of work never begun, made the UI's count of open work wrong, and it never said "ready".
     */
    @Override
    public void notifyProgress(ProgressParams params) {
        if (params == null || params.getValue() == null) {
            return;
        }
        String token = params.getToken() == null
                ? ""
                : String.valueOf(params.getToken().get());
        Consumer<Object> partial = partialResults.get(token);
        if (partial != null) {
            var value = params.getValue();
            partial.accept(value.isRight() ? value.getRight() : value.getLeft());
            return;
        }
        if (!params.getValue().isLeft()) {
            return;
        }
        var n = params.getValue().getLeft();
        if (n instanceof WorkDoneProgressBegin begin) {
            if (openProgress.add(token)) {
                onStatus.accept("Progress", progressText(begin.getTitle(), begin.getMessage(), begin.getPercentage()));
            }
        } else if (n instanceof WorkDoneProgressEnd end) {
            if (openProgress.remove(token)) {
                onStatus.accept("ProgressEnd", endText(end.getMessage())); // null message ⇒ just stop the bar
            }
        } else if (n instanceof WorkDoneProgressReport && openProgress.contains(token)) {
            reportActivity();
        }
    }

    /** At most one {@code ProgressReport} status in this long: the UI only needs to know the work is alive. */
    private static final long REPORT_EVERY_NANOS = TimeUnit.SECONDS.toNanos(1);

    private volatile long lastReportNanos = System.nanoTime() - REPORT_EVERY_NANOS;

    /**
     * Tells the UI that work begun earlier is still going, so a long job that only reports steps is not taken for
     * one whose End was lost ({@link ServerStatusNarrator#STALL_MILLIS}). Throttled: jdtls reports hundreds.
     */
    private void reportActivity() {
        long now = System.nanoTime();
        if (now - lastReportNanos >= REPORT_EVERY_NANOS) {
            lastReportNanos = now;
            onStatus.accept("ProgressReport", null);
        }
    }

    /** Pure: the echo-area text for a progress End, or null to just stop the bar. A bare percentage is
     *  dropped: jdtls formats every status as {@code "N% subtask"}, so a job that ends without a subtask
     *  (and without using up its work) would leave e.g. "50%" in the echo area with nothing to replace it. */
    static @Nullable String endText(@Nullable String message) {
        return message == null || message.isBlank() || message.strip().matches("\\d+%") ? null : message.strip();
    }

    /**
     * Pure: the echo-area text for a progress Begin — title, plus the message and/or percentage — or null when
     * there is nothing to say: Pyright begins every analysis with an empty title, and "…" then sat in the status
     * bar long after the work had ended. The loading bar still spins either way. A 0% is
     * left out: every jdtls job begins at it, and the log then read as if each one had stalled.
     */
    static @Nullable String progressText(
            @Nullable String title, @Nullable String message, @Nullable Integer percentage) {
        StringBuilder sb = new StringBuilder(title == null || title.isBlank() ? "" : title.strip());
        if (message != null && !message.isBlank()) {
            sb.append(sb.isEmpty() ? "" : " — ").append(message.strip());
        }
        if (sb.isEmpty()) {
            return null;
        }
        if (percentage != null && percentage > 0) { // "(0%)" on a Begin only made the work look stalled
            sb.append(" (").append(percentage).append("%)");
        }
        return sb.toString();
    }

    /** {@code workspace/applyEdit}s being applied, perhaps behind a confirmation: request timeouts wait (M8). */
    private final java.util.concurrent.atomic.AtomicInteger editsBeingApplied =
            new java.util.concurrent.atomic.AtomicInteger();

    /**
     * The window a {@code workspace/applyEdit} goes to: the one that ran the command it comes from, which holds what
     * the edit was computed against; else the focused one. Routed by focus alone, a user who had switched windows
     * during a slow refactor had the edit refused there while the other window reported success (M9).
     */
    private Client applyEditClient() {
        for (Client c : clients) {
            if (c.awaitsApplyEdit.getAsBoolean()) {
                return c;
            }
        }
        return routed();
    }

    /**
     * {@code workspace/applyEdit} — the server asks <b>us</b> to apply a workspace edit (how a jdtls
     * quick-fix command lands its changes). lsp4j's default implementation throws, so before this existed
     * any server-initiated edit errored (#670). Arrives on the reader thread; the handler marshals to FX
     * and answers the future when done.
     */
    @Override
    public CompletableFuture<ApplyWorkspaceEditResponse> applyEdit(ApplyWorkspaceEditParams params) {
        CompletableFuture<ApplyWorkspaceEditResponse> out = new CompletableFuture<>();
        if (isDisposed()) {
            out.complete(new ApplyWorkspaceEditResponse(false));
            return out; // a server that is being shut down must not edit the workspace on its way out
        }
        // While the edit is applied — a confirmation it asks for may stay open a while — the command that sent it is
        // waiting on the user, not on the server: it must not time out under the dialog and say it failed, only for
        // the edit to land when the dialog is answered (LSP/DAP review 2026-12-06, M8).
        editsBeingApplied.incrementAndGet();
        out.whenComplete((r, e) -> {
            questionAnsweredAt = System.nanoTime(); // the command's time runs again from the edit's end
            editsBeingApplied.decrementAndGet();
        });
        try {
            applyEditClient()
                    .onApplyEdit
                    .accept(
                            params == null ? null : params.getEdit(),
                            applied -> out.complete(new ApplyWorkspaceEditResponse(Boolean.TRUE.equals(applied))));
        } catch (RuntimeException e) {
            out.complete(new ApplyWorkspaceEditResponse(false));
        }
        return out;
    }

    /**
     * Signature help ({@code textDocument/signatureHelp}) at a position → the overloads + active parameter,
     * or null when unavailable/failed (#674).
     *
     * <p>{@code triggerChar} non-null ⇒ {@code triggerKind=TriggerCharacter} carrying that character; null ⇒
     * {@code Invoked} (the explicit command) or {@code ContentChange} when this is a refresh of an already-open
     * popup. {@code retrigger} tells the server the popup is already up, which is what lets it keep the active
     * overload stable while arguments are typed. Both were previously hardcoded to "Invoked, not a retrigger"
     * even on the auto-trigger path, so the {@code TriggerCharacter} branch was unreachable (#725).
     */
    CompletableFuture<SignatureHelp> signatureHelp(String uri, Position pos, String triggerChar, boolean retrigger) {
        return signatureHelp(uri, pos, triggerChar, retrigger, null);
    }

    CompletableFuture<SignatureHelp> signatureHelp(
            String uri,
            Position pos,
            @Nullable String triggerChar,
            boolean retrigger,
            org.eclipse.lsp4j.@Nullable SignatureHelp activeHelp) {
        if (!ready()) {
            return CompletableFuture.completedFuture(null);
        }
        var params = new SignatureHelpParams(doc(uri), pos);
        var context = new SignatureHelpContext();
        if (triggerChar == null) {
            context.setTriggerKind(
                    retrigger ? SignatureHelpTriggerKind.ContentChange : SignatureHelpTriggerKind.Invoked);
        } else {
            context.setTriggerKind(SignatureHelpTriggerKind.TriggerCharacter);
            context.setTriggerCharacter(triggerChar);
        }
        context.setIsRetrigger(retrigger);
        context.setActiveSignatureHelp(activeHelp);
        params.setContext(context);
        var request = bounded(server().getTextDocumentService().signatureHelp(params));
        return cancelling(request, request.exceptionally(t -> null));
    }

    /** Occurrences of the symbol at a position ({@code textDocument/documentHighlight}) → highlights with
     *  their Read/Write kind, or empty (#675). */
    CompletableFuture<List<? extends DocumentHighlight>> documentHighlight(String uri, Position pos) {
        if (!ready()) {
            return CompletableFuture.completedFuture(List.of());
        }
        var params = new DocumentHighlightParams(doc(uri), pos);
        var request = bounded(server().getTextDocumentService().documentHighlight(params));
        return cancelling(request, request.exceptionally(t -> List.of()));
    }

    /**
     * Ghost-text suggestions at a position ({@code textDocument/inlineCompletion}, LSP 3.18) → the server's items
     * (a bare array or a list), or null when it has none or fails. Cancelling the returned future cancels the
     * request on the server ({@code $/cancelRequest}): the editor does so on every keystroke.
     */
    CompletableFuture<Either<List<InlineCompletionItem>, InlineCompletionList>> inlineCompletion(
            String uri, Position pos, InlineCompletionContext context) {
        if (!ready()) {
            return CompletableFuture.completedFuture(null);
        }
        var params = new InlineCompletionParams(doc(uri), pos, context);
        var request = bounded(server().getTextDocumentService().inlineCompletion(params));
        return cancelling(request, request.exceptionally(t -> null));
    }

    /** The ranges edited together with the one at a position ({@code textDocument/linkedEditingRange}): an opening
     *  and closing tag's names, with the server's word pattern; null when there are none or the request failed. */
    CompletableFuture<LinkedEditingRanges> linkedEditingRange(String uri, Position pos) {
        if (!ready()) {
            return CompletableFuture.completedFuture(null);
        }
        var params = new LinkedEditingRangeParams(doc(uri), pos);
        var request = bounded(server().getTextDocumentService().linkedEditingRange(params));
        return cancelling(request, request.exceptionally(t -> null));
    }

    /** Validates a rename at a position ({@code textDocument/prepareRename}) → the symbol range and/or
     *  placeholder, or null when renaming here is not possible (#676). */
    CompletableFuture<Either3<Range, PrepareRenameResult, PrepareRenameDefaultBehavior>> prepareRename(
            String uri, Position pos) {
        if (!ready()) {
            return CompletableFuture.completedFuture(null);
        }
        var params = new PrepareRenameParams(doc(uri), pos);
        return bounded(server().getTextDocumentService().prepareRename(params)).exceptionally(t -> null);
    }

    /** Renames the symbol at a position ({@code textDocument/rename}) → the workspace edit, or null (#676). */
    CompletableFuture<WorkspaceEdit> rename(String uri, Position pos, String newName) {
        if (!ready()) {
            return CompletableFuture.completedFuture(null);
        }
        var params = new RenameParams(doc(uri), pos, newName);
        // A refusal fails the future: its message is the reason the user is shown.
        return bounded(server().getTextDocumentService().rename(params));
    }

    /** Notifies the server of external file changes ({@code workspace/didChangeWatchedFiles}) so its
     *  project model tracks a git checkout / CLI build / external editor (#677). Held while the server starts
     *  and sent once it is ready: dropped, a change made while a restarted server was still in its handshake
     *  never reached it, and its model stayed stale (LSP/DAP review 2026-12-06, S12). */
    void didChangeWatchedFiles(List<FileEvent> events) {
        if (events == null || events.isEmpty() || isDisposed()) {
            return;
        }
        if (!ready()) {
            boolean first;
            synchronized (this) {
                first = heldWatchedFiles.isEmpty();
                if (heldWatchedFiles.size() + events.size() <= MAX_HELD_WATCHED_FILES) {
                    heldWatchedFiles.addAll(events);
                } // past that many (a branch switch), the server's own rescan on start is what catches it up
            }
            if (first) {
                whenReady(null, this::sendHeldWatchedFiles);
            }
            return;
        }
        sendWatchedFiles(events);
    }

    /** External changes heard while the server started, sent once it is ready ({@link #didChangeWatchedFiles}). */
    private final List<FileEvent> heldWatchedFiles = new ArrayList<>();

    /** At most this many changes are held for a starting server. */
    static final int MAX_HELD_WATCHED_FILES = 10_000;

    private void sendHeldWatchedFiles() {
        List<FileEvent> held;
        synchronized (this) {
            held = List.copyOf(heldWatchedFiles);
            heldWatchedFiles.clear();
        }
        if (!held.isEmpty()) {
            sendWatchedFiles(held);
        }
    }

    /** Sends {@code events}; also from the handshake's flush of the queue, which runs before {@link #ready}. */
    private void sendWatchedFiles(List<FileEvent> events) {
        if (server == null || isDisposed()) {
            return;
        }
        try {
            server().getWorkspaceService().didChangeWatchedFiles(new DidChangeWatchedFilesParams(events));
        } catch (RuntimeException ignored) {
            // best effort — an advisory notification
        }
    }

    /** Inlay hints ({@code textDocument/inlayHint}) over {@code range} — parameter names / inferred
     *  types — or empty (#681). */
    CompletableFuture<List<InlayHint>> inlayHint(String uri, Range range) {
        if (!ready()) {
            return CompletableFuture.completedFuture(List.of());
        }
        var params = new InlayHintParams(doc(uri), range);
        var request = bounded(server().getTextDocumentService().inlayHint(params));
        return cancelling(
                request,
                request.<List<InlayHint>>thenApply(l -> l == null ? List.of() : List.copyOf(l))
                        .exceptionally(t -> List.of()));
    }

    /**
     * The inline values ({@code textDocument/inlineValue}) the server computes over {@code range} for debug frame
     * {@code frameId}, stopped at {@code stopped}: what to show beside the code while the debugger is paused. Null
     * when the server answered null or the request failed, so the caller keeps its own guess.
     */
    CompletableFuture<@Nullable List<InlineValue>> inlineValue(String uri, Range range, int frameId, Range stopped) {
        if (!ready()) {
            return CompletableFuture.completedFuture(null);
        }
        var params = new InlineValueParams(doc(uri), range, new InlineValueContext(frameId, stopped));
        var request = bounded(server().getTextDocumentService().inlineValue(params));
        return cancelling(
                request,
                request.<@Nullable List<InlineValue>>thenApply(l -> l == null
                                ? null
                                : l.stream().filter(Objects::nonNull).toList())
                        .exceptionally(t -> null));
    }

    /** The most lenses resolved for one window; each resolve is a search on the server. */
    static final int MAX_RESOLVED_CODE_LENSES = 80;

    /**
     * The code lenses on lines {@code [startLine..endLine]} ({@code textDocument/codeLens}), each resolved
     * to its command ({@code codeLens/resolve}) when the server left that for later — or empty. A lens
     * outside the window is not resolved: jdtls counts references per lens, so resolving a whole file
     * costs a search per declaration for text nobody is looking at.
     */
    CompletableFuture<List<CodeLens>> codeLens(String uri, int startLine, int endLine) {
        if (!ready()) {
            return CompletableFuture.completedFuture(List.of());
        }
        var request = bounded(server().getTextDocumentService().codeLens(new CodeLensParams(doc(uri))));
        var options = capabilities() == null ? null : capabilities().getCodeLensProvider();
        boolean resolves = options != null && Boolean.TRUE.equals(options.getResolveProvider());
        List<CompletableFuture<CodeLens>> resolving = new CopyOnWriteArrayList<>();
        CompletableFuture<List<CodeLens>> result = request.thenCompose(lenses -> {
            List<CompletableFuture<CodeLens>> each = new ArrayList<>();
            for (CodeLens lens : lenses == null ? List.<CodeLens>of() : lenses) {
                if (lens == null || lens.getRange() == null || each.size() >= MAX_RESOLVED_CODE_LENSES) {
                    continue;
                }
                int line = lens.getRange().getStart().getLine();
                if (line < startLine || line > endLine) {
                    continue;
                }
                if (lens.getCommand() != null || !resolves) {
                    each.add(CompletableFuture.completedFuture(lens));
                } else {
                    var resolve = bounded(server().getTextDocumentService().resolveCodeLens(lens));
                    resolving.add(resolve);
                    each.add(resolve.exceptionally(t -> null));
                }
            }
            return CompletableFuture.allOf(each.toArray(CompletableFuture[]::new))
                    .thenApply(done -> each.stream()
                            .map(f -> f.getNow(null))
                            .filter(l -> l != null && l.getCommand() != null)
                            .toList());
        });
        // The caller holds (and cancels) the stage returned below, not `result`, and cancelling a dependent
        // stage does not cancel what it was derived from: the check has to be on the returned one, or a
        // superseded request leaves every resolve it started running on the server.
        CompletableFuture<List<CodeLens>> answer = cancelling(request, result.exceptionally(t -> List.of()));
        answer.whenComplete((value, error) -> {
            if (answer.isCancelled()) {
                resolving.forEach(f -> f.cancel(true));
            }
        });
        return answer;
    }

    /**
     * Call-hierarchy anchor at a position ({@code textDocument/prepareCallHierarchy}) → items or empty; a failed or
     * timed-out request completes exceptionally, so a caller can tell it from "nothing there".
     */
    CompletableFuture<List<CallHierarchyItem>> prepareCallHierarchy(String uri, Position pos) {
        if (!ready()) {
            return CompletableFuture.completedFuture(List.of());
        }
        var params = new CallHierarchyPrepareParams(doc(uri), pos);
        return bounded(server().getTextDocumentService().prepareCallHierarchy(params))
                .<List<CallHierarchyItem>>thenApply(l -> l == null ? List.of() : List.copyOf(l));
    }

    /** Incoming calls (callers) of a call-hierarchy item (#682); a failure completes exceptionally, as above. */
    CompletableFuture<List<CallHierarchyIncomingCall>> incomingCalls(CallHierarchyItem item) {
        if (!ready()) {
            return CompletableFuture.completedFuture(List.of());
        }
        return bounded(server().getTextDocumentService()
                        .callHierarchyIncomingCalls(new CallHierarchyIncomingCallsParams(item)))
                .<List<CallHierarchyIncomingCall>>thenApply(l -> l == null ? List.of() : List.copyOf(l));
    }

    /** Outgoing calls (callees) of a call-hierarchy item (#682). */
    CompletableFuture<List<CallHierarchyOutgoingCall>> outgoingCalls(CallHierarchyItem item) {
        if (!ready()) {
            return CompletableFuture.completedFuture(List.of());
        }
        return bounded(server().getTextDocumentService()
                        .callHierarchyOutgoingCalls(new CallHierarchyOutgoingCallsParams(item)))
                .<List<CallHierarchyOutgoingCall>>thenApply(l -> l == null ? List.of() : List.copyOf(l))
                .exceptionally(t -> List.of());
    }

    /** Type-hierarchy anchor at a position ({@code textDocument/prepareTypeHierarchy}) → items or empty. */
    CompletableFuture<List<TypeHierarchyItem>> prepareTypeHierarchy(String uri, Position pos) {
        if (!ready()) {
            return CompletableFuture.completedFuture(List.of());
        }
        var params = new TypeHierarchyPrepareParams(doc(uri), pos);
        return bounded(server().getTextDocumentService().prepareTypeHierarchy(params))
                .<List<TypeHierarchyItem>>thenApply(l -> l == null ? List.of() : List.copyOf(l))
                .exceptionally(t -> List.of());
    }

    /** Supertypes of a type-hierarchy item (#682). */
    CompletableFuture<List<TypeHierarchyItem>> supertypes(TypeHierarchyItem item) {
        if (!ready()) {
            return CompletableFuture.completedFuture(List.of());
        }
        return bounded(server().getTextDocumentService()
                        .typeHierarchySupertypes(new TypeHierarchySupertypesParams(item)))
                .<List<TypeHierarchyItem>>thenApply(l -> l == null ? List.of() : List.copyOf(l))
                .exceptionally(t -> List.of());
    }

    /** Subtypes of a type-hierarchy item (#682). */
    CompletableFuture<List<TypeHierarchyItem>> subtypes(TypeHierarchyItem item) {
        if (!ready()) {
            return CompletableFuture.completedFuture(List.of());
        }
        return bounded(server().getTextDocumentService().typeHierarchySubtypes(new TypeHierarchySubtypesParams(item)))
                .<List<TypeHierarchyItem>>thenApply(l -> l == null ? List.of() : List.copyOf(l))
                .exceptionally(t -> List.of());
    }

    CompletableFuture<Either<List<CompletionItem>, CompletionList>> completion(String uri, Position pos) {
        return completion(uri, pos, new CompletionContext(CompletionTriggerKind.Invoked));
    }

    CompletableFuture<Either<List<CompletionItem>, CompletionList>> completion(
            String uri, Position pos, CompletionContext context) {
        if (!ready()) return CompletableFuture.completedFuture(Either.forLeft(List.of()));
        var params = new CompletionParams(doc(uri), pos);
        params.setContext(context);
        return observed("completion", server().getTextDocumentService().completion(params));
    }

    /** Whole-document formatting ({@code textDocument/formatting}) → the edits to apply, or empty. */
    CompletableFuture<List<? extends TextEdit>> formatting(String uri, FormattingOptions options) {
        if (!ready()) {
            return CompletableFuture.completedFuture(List.of());
        }
        DocumentFormattingParams params = new DocumentFormattingParams(doc(uri), options);
        return bounded(server().getTextDocumentService().formatting(params)); // a failure is not "no edits" (A5)
    }

    /** Range formatting ({@code textDocument/rangeFormatting}) over {@code range} → the edits; fails as the request does. */
    CompletableFuture<List<? extends TextEdit>> rangeFormatting(String uri, Range range, FormattingOptions options) {
        if (!ready()) {
            return CompletableFuture.completedFuture(List.of());
        }
        DocumentRangeFormattingParams params = new DocumentRangeFormattingParams(doc(uri), options, range);
        return bounded(server().getTextDocumentService().rangeFormatting(params));
    }

    /** Resolves a completion item ({@code completionItem/resolve}) to fill in its {@code additionalTextEdits}
     *  (e.g. a TypeScript auto-import); returns the item unchanged if the server can't resolve. */
    CompletableFuture<CompletionItem> resolveCompletion(CompletionItem item) {
        if (!ready()
                || item == null
                || capabilities == null
                || capabilities.getCompletionProvider() == null
                || !Boolean.TRUE.equals(capabilities.getCompletionProvider().getResolveProvider())) {
            return CompletableFuture.completedFuture(item);
        }
        return bounded(server().getTextDocumentService().resolveCompletionItem(item))
                .exceptionally(t -> item);
    }

    CompletableFuture<Hover> hover(String uri, Position pos) {
        if (!ready()) {
            return CompletableFuture.completedFuture(null);
        }
        return observed("hover", server().getTextDocumentService().hover(new HoverParams(doc(uri), pos)));
    }

    CompletableFuture<Either<List<? extends Location>, List<? extends LocationLink>>> definition(
            String uri, Position pos) {
        if (!ready()) {
            return CompletableFuture.completedFuture(Either.forLeft(List.of()));
        }
        return observed(
                "definition", server().getTextDocumentService().definition(new DefinitionParams(doc(uri), pos)));
    }

    /**
     * On-type formatting ({@code textDocument/onTypeFormatting}, #740) — the edits the server would apply
     * having just seen {@code ch} typed at {@code pos}. Empty when not ready or on error.
     */
    CompletableFuture<List<TextEdit>> onTypeFormatting(String uri, Position pos, String ch, FormattingOptions options) {
        if (!ready()) {
            return CompletableFuture.completedFuture(List.of());
        }
        var params = new DocumentOnTypeFormattingParams(doc(uri), options, pos, ch);
        return bounded(server().getTextDocumentService().onTypeFormatting(params))
                .<List<TextEdit>>thenApply(l -> l == null ? List.of() : List.copyOf(l))
                .exceptionally(t -> List.of());
    }

    /** Implementations of the symbol at a position ({@code textDocument/implementation}) — the concrete
     *  overrides of an interface/abstract member, or the implementors of a type (#735). */
    CompletableFuture<Either<List<? extends Location>, List<? extends LocationLink>>> implementation(
            String uri, Position pos) {
        if (!ready()) {
            return CompletableFuture.completedFuture(Either.forLeft(List.of()));
        }
        return observed(
                "implementation",
                server().getTextDocumentService().implementation(new ImplementationParams(doc(uri), pos)));
    }

    /**
     * jdtls's {@code java/findLinks} of {@code type} ({@code superImplementation}: the method or type the one at
     * {@code pos} overrides or extends), as locations. Empty from a server without it.
     */
    CompletableFuture<Either<List<? extends Location>, List<? extends LocationLink>>> findLinks(
            String type, String uri, Position pos) {
        if (!ready()) {
            return CompletableFuture.completedFuture(Either.forLeft(List.of()));
        }
        Map<String, Object> params = Map.of("type", type, "position", new TextDocumentPositionParams(doc(uri), pos));
        return rawRequest("java/findLinks", params).thenApply(result -> {
            List<Location> out = new ArrayList<>();
            JsonElement json = LspManager.asJson(result);
            if (json != null && json.isJsonArray()) {
                for (JsonElement e : json.getAsJsonArray()) {
                    Location l = new Gson().fromJson(e, Location.class);
                    if (l != null && l.getUri() != null && l.getRange() != null) {
                        out.add(l);
                    }
                }
            }
            return Either.forLeft(out);
        });
    }

    /** The declaration of the <em>type</em> of the symbol at a position ({@code textDocument/typeDefinition})
     *  — from a variable to its type, as opposed to definition's "to the variable" (#736). */
    CompletableFuture<Either<List<? extends Location>, List<? extends LocationLink>>> typeDefinition(
            String uri, Position pos) {
        if (!ready()) {
            return CompletableFuture.completedFuture(Either.forLeft(List.of()));
        }
        return observed(
                "typeDefinition",
                server().getTextDocumentService().typeDefinition(new TypeDefinitionParams(doc(uri), pos)));
    }

    /**
     * The document's links ({@code textDocument/documentLink}) — lemminx's schema, DTD and {@code xml-model}
     * references (it has none for {@code xsl:include}). Empty when not ready, unsupported or on error.
     */
    CompletableFuture<List<DocumentLink>> documentLinks(String uri) {
        ServerCapabilities c = capabilities;
        if (!ready() || c == null || c.getDocumentLinkProvider() == null) {
            return CompletableFuture.completedFuture(List.of());
        }
        return bounded(server().getTextDocumentService().documentLink(new DocumentLinkParams(doc(uri))))
                .<List<DocumentLink>>thenApply(l -> l == null ? List.of() : List.copyOf(l))
                .exceptionally(t -> List.of());
    }

    /** A link with its target filled in ({@code documentLink/resolve}); the link itself when that fails. */
    CompletableFuture<DocumentLink> resolveDocumentLink(DocumentLink link) {
        ServerCapabilities c = capabilities;
        if (!ready()
                || c == null
                || c.getDocumentLinkProvider() == null
                || !Boolean.TRUE.equals(c.getDocumentLinkProvider().getResolveProvider())) {
            return CompletableFuture.completedFuture(link);
        }
        return bounded(server().getTextDocumentService().documentLinkResolve(link))
                .handle((resolved, error) -> error == null && resolved != null ? resolved : link);
    }

    /** The declaration of the symbol at a position ({@code textDocument/declaration}); most servers alias
     *  this to definition, but they differ for Java module directives and some forward declarations (#736). */
    CompletableFuture<Either<List<? extends Location>, List<? extends LocationLink>>> declaration(
            String uri, Position pos) {
        if (!ready()) {
            return CompletableFuture.completedFuture(Either.forLeft(List.of()));
        }
        return observed(
                "declaration", server().getTextDocumentService().declaration(new DeclarationParams(doc(uri), pos)));
    }

    /** Foldable regions for the whole document ({@code textDocument/foldingRange}, #738); empty on error. */
    CompletableFuture<List<FoldingRange>> foldingRange(String uri) {
        if (!ready()) {
            return CompletableFuture.completedFuture(List.of());
        }
        var request = bounded(server().getTextDocumentService().foldingRange(new FoldingRangeRequestParams(doc(uri))));
        return cancelling(
                request,
                request.<List<FoldingRange>>thenApply(l -> l == null ? List.of() : List.copyOf(l))
                        .exceptionally(t -> List.of()));
    }

    /** The document's colour literals ({@code textDocument/documentColor}); empty when unsupported. */
    CompletableFuture<List<ColorInformation>> documentColor(String uri) {
        ServerCapabilities c = capabilities;
        if (!ready() || c == null || c.getColorProvider() == null) {
            return CompletableFuture.completedFuture(List.of());
        }
        var request = bounded(server().getTextDocumentService().documentColor(new DocumentColorParams(doc(uri))));
        return cancelling(
                request,
                request.<List<ColorInformation>>thenApply(l -> l == null ? List.of() : List.copyOf(l))
                        .exceptionally(t -> List.of()));
    }

    /**
     * The ways the server would write {@code color} in place of the literal at {@code range} ({@code
     * textDocument/colorPresentation}): {@code rgb()}, {@code hsl()}, hex and so on. Empty when unsupported.
     */
    CompletableFuture<List<ColorPresentation>> colorPresentation(
            String uri, org.eclipse.lsp4j.Color color, org.eclipse.lsp4j.Range range) {
        ServerCapabilities c = capabilities;
        if (!ready() || c == null || c.getColorProvider() == null) {
            return CompletableFuture.completedFuture(List.of());
        }
        var request = bounded(server().getTextDocumentService()
                .colorPresentation(new ColorPresentationParams(doc(uri), color, range)));
        return cancelling(
                request,
                request.<List<ColorPresentation>>thenApply(l -> l == null ? List.of() : List.copyOf(l))
                        .exceptionally(t -> List.of()));
    }

    /** The nested selection-range chain at {@code positions} ({@code textDocument/selectionRange}, #739). */
    CompletableFuture<List<SelectionRange>> selectionRange(String uri, List<Position> positions) {
        if (!ready()) {
            return CompletableFuture.completedFuture(List.of());
        }
        return bounded(server().getTextDocumentService().selectionRange(new SelectionRangeParams(doc(uri), positions)))
                .<List<SelectionRange>>thenApply(l -> l == null ? List.of() : List.copyOf(l))
                .exceptionally(t -> List.of());
    }

    CompletableFuture<List<? extends Location>> references(String uri, Position pos) {
        if (!ready()) {
            return CompletableFuture.completedFuture(List.of());
        }
        // Usages only: with the declaration included, Find References on an unused symbol answered with the
        // declaration alone, and the lone result was "jumped to" — the caret stayed put.
        if (BashShims.dropsRequestedOccurrence(serverId)) {
            return bashReferences(uri, pos);
        }
        ReferenceParams params = new ReferenceParams(doc(uri), pos, new ReferenceContext(false));
        return bounded(server().getTextDocumentService().references(params));
    }

    /**
     * bash-language-server and Pyright read {@code includeDeclaration: false} as "without the occurrence at the request
     * position": from a call the list held the definition and not the call (Python 2 C102). Asked with
     * the declaration included, and the declaration — where {@code textDocument/definition} says it is — is left
     * out here. Should the definition request fail, the whole list is shown.
     */
    private CompletableFuture<List<? extends Location>> bashReferences(String uri, Position pos) {
        var refs = bounded(server().getTextDocumentService()
                .references(new ReferenceParams(doc(uri), pos, new ReferenceContext(true))));
        var defs = bounded(server().getTextDocumentService().definition(new DefinitionParams(doc(uri), pos)))
                .exceptionally(t -> null);
        return refs.thenCombine(defs, (r, d) -> BashShims.withoutDeclarations(r, BashShims.locations(d)));
    }

    /**
     * {@code workspace/willRenameFiles} for {@code from} → {@code to} (wire URIs): the edit the server wants made
     * before the move — an empty one when it has none or does not take the request, and null when it could not
     * say: still starting, or the request failed or timed out.
     */
    CompletableFuture<org.eclipse.lsp4j.@Nullable WorkspaceEdit> willRenameFiles(String from, String to) {
        ServerCapabilities c = capabilities;
        if (!ready()) {
            return CompletableFuture.completedFuture(null);
        }
        if (c == null
                || c.getWorkspace() == null
                || c.getWorkspace().getFileOperations() == null
                || c.getWorkspace().getFileOperations().getWillRename() == null) {
            return CompletableFuture.completedFuture(new WorkspaceEdit());
        }
        var params = new RenameFilesParams(List.of(new FileRename(from, to)));
        return bounded(server().getWorkspaceService().willRenameFiles(params))
                .<org.eclipse.lsp4j.@Nullable WorkspaceEdit>thenApply(edit -> edit == null ? new WorkspaceEdit() : edit)
                .exceptionally(t -> null);
    }

    /**
     * {@code workspace/didRenameFiles}: {@code from} (file or folder, a path of this session's machine) was renamed
     * or moved to {@code to} in the Project tree. Sent only to a server that asked for it, for a path its filters
     * take.
     */
    void didRenameFile(Path from, Path to) {
        if (!ready()) {
            whenReady(null, () -> sendRename(from, to)); // not lost in a restart's handshake (S12)
            return;
        }
        sendRename(from, to);
    }

    /** {@link #didRenameFile}'s notification; also from the handshake's flush, which runs before {@link #ready}. */
    private void sendRename(Path from, Path to) {
        ServerCapabilities c = capabilities;
        var ops =
                c == null || c.getWorkspace() == null ? null : c.getWorkspace().getFileOperations();
        if (server == null || isDisposed() || ops == null || !fileOperationTakes(ops.getDidRename(), from)) {
            return;
        }
        server().getWorkspaceService()
                .didRenameFiles(new RenameFilesParams(List.of(
                        new FileRename(uris().toWire(LspManager.uri(from)), uris().toWire(LspManager.uri(to))))));
    }

    /** {@code workspace/didDeleteFiles}: {@code file} was deleted (or moved to the trash) in the Project tree. */
    void didDeleteFile(Path file) {
        if (!ready()) {
            whenReady(null, () -> sendDelete(file)); // not lost in a restart's handshake (S12)
            return;
        }
        sendDelete(file);
    }

    /** {@link #didDeleteFile}'s notification; also from the handshake's flush, which runs before {@link #ready}. */
    private void sendDelete(Path file) {
        ServerCapabilities c = capabilities;
        var ops =
                c == null || c.getWorkspace() == null ? null : c.getWorkspace().getFileOperations();
        if (server == null || isDisposed() || ops == null || !fileOperationTakes(ops.getDidDelete(), file)) {
            return;
        }
        server().getWorkspaceService()
                .didDeleteFiles(new org.eclipse.lsp4j.DeleteFilesParams(
                        List.of(new org.eclipse.lsp4j.FileDelete(uris().toWire(LspManager.uri(file))))));
    }

    /**
     * {@code workspace/didCreateFiles}: {@code files} ({@code folders}, or files; paths of this session's machine)
     * were created in the Project tree. Sent once, with the ones the server's filters take, only to a server that
     * asked for it.
     */
    void didCreateFiles(List<Path> files, boolean folders) {
        ServerCapabilities c = capabilities;
        var ops =
                c == null || c.getWorkspace() == null ? null : c.getWorkspace().getFileOperations();
        if (!ready() || ops == null || ops.getDidCreate() == null) {
            return;
        }
        List<Path> taken = takenBy(ops.getDidCreate(), files, folders);
        if (!taken.isEmpty()) {
            server().getWorkspaceService()
                    .didCreateFiles(new org.eclipse.lsp4j.CreateFilesParams(taken.stream()
                            .map(f -> new org.eclipse.lsp4j.FileCreate(uris().toWire(LspManager.uri(f))))
                            .toList()));
        }
    }

    /** The ones of {@code files} ({@code folders}, or files) a registration's filters take, in order. Pure. */
    static List<Path> takenBy(
            org.eclipse.lsp4j.@Nullable FileOperationOptions options, List<Path> files, boolean folders) {
        return files.stream()
                .filter(f -> fileOperationTakes(options, f, folders))
                .toList();
    }

    /** As {@link #fileOperationTakes(org.eclipse.lsp4j.FileOperationOptions, Path, Boolean)}, the kind unknown. */
    static boolean fileOperationTakes(org.eclipse.lsp4j.@Nullable FileOperationOptions options, Path path) {
        return fileOperationTakes(options, path, null);
    }

    /**
     * Whether a server's registration for a file operation ({@code options}; null: none) takes {@code path}: one of
     * its filters' globs matches the path (with {@code /} separators), or it names none. A filter for another scheme
     * than {@code file} does not, nor one for files only ({@code matches: "file"}) when {@code folder} says the path
     * is a folder, or the other way round; a null {@code folder} (the path is gone) passes either. Pure.
     */
    static boolean fileOperationTakes(
            org.eclipse.lsp4j.@Nullable FileOperationOptions options, Path path, @Nullable Boolean folder) {
        if (options == null) {
            return false;
        }
        List<org.eclipse.lsp4j.FileOperationFilter> filters = options.getFilters();
        if (filters == null || filters.isEmpty()) {
            return true;
        }
        String unixPath = path.toAbsolutePath().normalize().toString().replace('\\', '/');
        for (org.eclipse.lsp4j.FileOperationFilter f : filters) {
            if (f == null || f.getPattern() == null || f.getPattern().getGlob() == null) {
                continue;
            }
            if (f.getScheme() != null && !"file".equals(f.getScheme())) {
                continue;
            }
            String kind = f.getPattern().getMatches();
            if (folder != null && kind != null && !kind.equals(folder ? "folder" : "file")) {
                continue;
            }
            boolean ignoreCase = f.getPattern().getOptions() != null
                    && Boolean.TRUE.equals(f.getPattern().getOptions().getIgnoreCase());
            String glob = f.getPattern().getGlob();
            String subject = ignoreCase ? unixPath.toLowerCase(java.util.Locale.ROOT) : unixPath;
            String pattern = ignoreCase ? glob.toLowerCase(java.util.Locale.ROOT) : glob;
            try {
                // LSP globs are matched against the whole path: "**/*.ts" anywhere; "{a,b}" and "[x]" as in Java's
                if (java.nio.file.FileSystems.getDefault()
                        .getPathMatcher("glob:"
                                + (pattern.startsWith("**/") || pattern.startsWith("/") ? pattern : "**/" + pattern))
                        .matches(Path.of(subject))) {
                    return true;
                }
            } catch (IllegalArgumentException e) { // InvalidPathException too
                // a glob Java cannot read: not this one
            }
        }
        return false;
    }

    /** Project-wide symbol search ({@code workspace/symbol}) for {@code query}; empty when not ready/on error. */
    CompletableFuture<Either<List<? extends SymbolInformation>, List<? extends WorkspaceSymbol>>> workspaceSymbol(
            String query) {
        return workspaceSymbol(query, null).exceptionally(t -> Either.forLeft(List.of()));
    }

    /**
     * {@code workspace/symbol} for {@code query} that, given {@code partial}, asks the server to stream its answer:
     * the request carries a {@code partialResultToken}, and each {@code $/progress} batch under it reaches
     * {@code partial} on the reader thread, before the reply (Pyright sends every match that way and replies
     * empty). The returned future is the request itself: cancelling it sends {@code $/cancelRequest}, and it
     * fails on an error. Completed empty when not ready.
     */
    CompletableFuture<Either<List<? extends SymbolInformation>, List<? extends WorkspaceSymbol>>> workspaceSymbol(
            String query, @Nullable Consumer<List<WorkspaceSymbol>> partial) {
        if (!ready()) {
            return CompletableFuture.completedFuture(Either.forLeft(List.of()));
        }
        var params = new WorkspaceSymbolParams(query);
        String token = null;
        if (partial != null) {
            token = PARTIAL_TOKEN_PREFIX + PARTIAL_TOKENS.incrementAndGet();
            params.setPartialResultToken(Either.forLeft(token));
            partialResults.put(token, value -> {
                List<WorkspaceSymbol> batch = partialSymbols(value);
                if (!batch.isEmpty()) {
                    partial.accept(batch);
                }
            });
        }
        var request = bounded(server().getWorkspaceService().symbol(params));
        if (token != null) {
            String sent = token;
            request.whenComplete((result, error) -> partialResults.remove(sent)); // a late batch is dropped
        }
        return request;
    }

    /** Partial-result tokens Editora made: none is a work-done progress token, so none drives the loading bar. */
    static final String PARTIAL_TOKEN_PREFIX = "editora/partial/";

    private static final AtomicLong PARTIAL_TOKENS = new AtomicLong();

    /** Streamed requests still waiting on their reply — package-private for tests. */
    int partialResultSinks() {
        return partialResults.size();
    }

    /**
     * Pure: a {@code workspace/symbol} partial result — an array of {@code SymbolInformation} or
     * {@code WorkspaceSymbol}, which LSP4J hands over undecoded — as {@code WorkspaceSymbol}s (a
     * {@code SymbolInformation} reads as one whose location has a range). An element that is neither is skipped.
     */
    static List<WorkspaceSymbol> partialSymbols(@Nullable Object value) {
        JsonElement json = value instanceof JsonElement e ? e : value == null ? null : LSP_GSON.toJsonTree(value);
        if (json == null || !json.isJsonArray()) {
            return List.of();
        }
        List<WorkspaceSymbol> out = new ArrayList<>(json.getAsJsonArray().size());
        for (JsonElement e : json.getAsJsonArray()) {
            try {
                WorkspaceSymbol s = e.isJsonObject() ? LSP_GSON.fromJson(e, WorkspaceSymbol.class) : null;
                if (s != null && s.getName() != null && s.getLocation() != null) {
                    out.add(s);
                }
            } catch (RuntimeException malformed) { // JsonParseException, or an Either neither side reads
                // not a symbol: skipped, the rest of the batch still counts
            }
        }
        return out;
    }

    /** Whether the server resolves a range-less {@code WorkspaceSymbol} ({@code workspaceSymbol/resolve}). */
    static boolean workspaceSymbolResolveProvider(org.eclipse.lsp4j.@Nullable ServerCapabilities caps) {
        var provider = caps == null ? null : caps.getWorkspaceSymbolProvider();
        return provider != null
                && provider.isRight()
                && provider.getRight() != null
                && Boolean.TRUE.equals(provider.getRight().getResolveProvider());
    }

    /**
     * {@code workspaceSymbol/resolve}: fills in the range of a symbol the server sent with a URI-only location.
     * The symbol unchanged when not ready; the request's failure otherwise.
     */
    CompletableFuture<WorkspaceSymbol> resolveWorkspaceSymbol(WorkspaceSymbol symbol) {
        if (!ready()) {
            return CompletableFuture.completedFuture(symbol);
        }
        return bounded(server().getWorkspaceService().resolveWorkspaceSymbol(symbol));
    }

    /** Document symbols ({@code textDocument/documentSymbol}) for {@code uri} — empty when not ready/on error. */
    CompletableFuture<List<Either<SymbolInformation, DocumentSymbol>>> documentSymbol(String uri) {
        if (!ready()) {
            return CompletableFuture.completedFuture(List.of());
        }
        var request = observed(
                "documentSymbol", server().getTextDocumentService().documentSymbol(new DocumentSymbolParams(doc(uri))));
        return cancelling(request, request.exceptionally(t -> List.of()));
    }

    /** Pull diagnostics ({@code textDocument/diagnostic}) for {@code uri}; null when the session isn't ready. */
    CompletableFuture<DocumentDiagnosticReport> diagnostic(String uri) {
        if (!ready()) {
            return CompletableFuture.completedFuture(null);
        }
        return bounded(server().getTextDocumentService().diagnostic(new DocumentDiagnosticParams(doc(uri))));
    }

    /**
     * Pull diagnostics for the whole workspace ({@code workspace/diagnostic}), each batch the server streams under a
     * partial-result token handed to {@code partial} (on the reader thread) as it comes. Null when the session isn't
     * ready.
     *
     * <p>Not bounded by the request timeout: a server may hold the request open until something changes (a long poll;
     * Pyright keeps it open for good and streams every change as a batch). It ends when the caller cancels it (which
     * sends {@code $/cancelRequest}), when the server answers, or when the session goes ({@link #track}).
     */
    @Nullable
    CompletableFuture<WorkspaceDiagnosticReport> workspaceDiagnostic(
            List<PreviousResultId> previousResultIds,
            @Nullable String identifier,
            Consumer<WorkspaceDiagnosticReportPartialResult> partial) {
        if (!ready()) {
            return null;
        }
        String token = "editora/workspaceDiagnostic/" + partialTokens.incrementAndGet();
        var params = new WorkspaceDiagnosticParams(previousResultIds);
        params.setIdentifier(identifier);
        params.setPartialResultToken(token);
        partialResults.put(token, value -> {
            WorkspaceDiagnosticReportPartialResult batch = WorkspaceDiagnosticReports.partial(value);
            if (batch != null) {
                partial.accept(batch);
            }
        });
        CompletableFuture<WorkspaceDiagnosticReport> request;
        try {
            request = server().getWorkspaceService().diagnostic(params);
        } catch (RuntimeException e) {
            partialResults.remove(token);
            return CompletableFuture.failedFuture(e);
        }
        request.whenComplete((report, error) -> partialResults.remove(token));
        return track(request);
    }

    /** Partial-result tokens still listened for — package-private so a test can show an ended request drops its own. */
    int partialResultTokens() {
        return partialResults.size();
    }

    /** Semantic tokens over {@code range} ({@code textDocument/semanticTokens/range}); null when not ready. */
    CompletableFuture<SemanticTokens> semanticTokensRange(String uri, Range range) {
        if (!ready()) {
            return CompletableFuture.completedFuture(null);
        }
        var request = bounded(
                server().getTextDocumentService().semanticTokensRange(new SemanticTokensRangeParams(doc(uri), range)));
        return cancelling(request, request.exceptionally(t -> null));
    }

    /** Whole-document semantic-token <b>delta</b> ({@code semanticTokens/full/delta}) against a previous
     *  {@code resultId} — the changed splices instead of the whole array (#679); null when not ready. */
    CompletableFuture<Either<SemanticTokens, SemanticTokensDelta>> semanticTokensFullDelta(
            String uri, String previousResultId) {
        if (!ready()) {
            return CompletableFuture.completedFuture(null);
        }
        var params = new SemanticTokensDeltaParams(doc(uri), previousResultId);
        var request = bounded(server().getTextDocumentService().semanticTokensFullDelta(params));
        return cancelling(request, request.exceptionally(t -> null));
    }

    /** Whole-document semantic tokens ({@code textDocument/semanticTokens/full}), for servers that don't
     *  advertise range requests; null when the session isn't ready. */
    CompletableFuture<SemanticTokens> semanticTokensFull(String uri) {
        if (!ready()) {
            return CompletableFuture.completedFuture(null);
        }
        var request = bounded(server().getTextDocumentService().semanticTokensFull(new SemanticTokensParams(doc(uri))));
        return cancelling(request, request.exceptionally(t -> null));
    }

    private boolean ready() {
        return initialized && server != null && !isDisposed();
    }

    /**
     * {@code result}, with its cancellation passed on to {@code request}. A dependent stage does not cancel
     * the future it was derived from, and it is the JSON-RPC future's {@code cancel} that sends
     * {@code $/cancelRequest} — so without this a caller that abandons a request (it has a newer one) leaves
     * the server computing an answer nobody will read.
     */
    private static <T> CompletableFuture<T> cancelling(CompletableFuture<?> request, CompletableFuture<T> result) {
        result.whenComplete((value, error) -> {
            if (result.isCancelled()) {
                request.cancel(true);
            }
        });
        return result;
    }

    /**
     * Ends the session. Returns at once on every path — it is called on the FX thread during a window close.
     *
     * <p>A live, initialized server is shut down the way the protocol asks: {@code shutdown}, a short bounded
     * wait for its reply, {@code exit}, a short bounded wait for the process to leave by itself, and only
     * then the tree kill. That sequence runs on its own daemon thread. Killing in the same call as
     * {@code shutdown} (what this used to do) meant {@code exit} was never sent and the server never got to
     * close its state — jdtls's Eclipse workspace was torn down uncleanly on every quit.
     *
     * <p>Nothing here writes to the pipe on the calling thread or closes a stream a blocked writer holds, so
     * a server that has stopped reading its input cannot hang the caller: the bounded waits expire and the
     * kill releases the writer thread.
     */
    synchronized void dispose() {
        if (!moveTo(Phase.DISPOSED)) {
            return;
        }
        if (!startBegun) {
            exited.complete(null); // no start will fork a process now (start() checks under this lock)
        }
        failPending(new IllegalStateException("language server disposed"));
        failInFlight();
        LanguageServer live = server;
        Process p = process;
        if (live != null && initialized) {
            if (p != null && p.isAlive()) {
                ProcessRegistry.expectExit(p); // a JVM shutdown racing this waits briefly instead of force-killing
                Thread t = new Thread(() -> exitGracefully(live, p), "lsp-shutdown-" + command.get(0));
                t.setDaemon(true);
                t.start();
                return;
            }
            if (p == null) {
                // An in-process server (tests): no pipe to block on and no process to wait for.
                try {
                    live.shutdown().whenComplete((r, t) -> {
                        try {
                            live.exit();
                        } catch (Exception ignored) {
                            // best effort
                        }
                    });
                } catch (Exception ignored) {
                    // best effort
                }
            }
        }
        tearDown(p);
    }

    /**
     * Completes when this session's server process has gone — at once when it never had one. A deliberate
     * {@link #dispose()} lets the server leave by itself for a moment, and until it has, it still holds
     * whatever it locked (jdtls: its Eclipse workspace).
     */
    CompletableFuture<Void> exited() {
        return exited.copy();
    }

    /** Off the FX thread: {@code shutdown} → bounded wait → {@code exit} → bounded wait → kill. */
    private void exitGracefully(LanguageServer live, Process p) {
        try {
            live.shutdown().get(SHUTDOWN_REPLY_WAIT.toMillis(), TimeUnit.MILLISECONDS);
            live.exit();
            AsyncPipeWriter out = writer;
            if (out != null) {
                out.awaitDrained(EXIT_WAIT.toMillis(), TimeUnit.MILLISECONDS);
            }
            p.waitFor(EXIT_WAIT.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            LOG.log(Level.FINE, "language server did not shut down cleanly", e);
        } finally {
            tearDown(p);
        }
    }

    private void tearDown(@Nullable Process p) {
        if (p != null) {
            // The launcher is often a wrapper (Homebrew jdtls → python → java); destroying only the
            // wrapper orphans the real server JVM, which keeps running and holds its workspace `.lock`
            // so the next session for the same root can't start. ProcessRegistry.killTree kills the whole
            // descendant tree (children first), escalates to a force-kill if SIGTERM is ignored, and
            // untracks it so the shutdown hook / next-run reaper won't chase a dead pid.
            ProcessRegistry.killTree(p);
        }
        AsyncPipeWriter out = writer;
        if (out != null) {
            out.close();
        }
        executor.shutdownNow();
    }

    // --- LanguageClient callbacks (on LSP4J's reader thread) ------------------------------------

    @Override
    public void publishDiagnostics(PublishDiagnosticsParams diagnostics) {
        if (BashShims.isBash(serverId) && diagnostics != null) { // ShellCheck's columns are code points (B2)
            BashShims.diagnosticsToUtf16(diagnostics.getDiagnostics(), shadowOfWire(diagnostics.getUri()));
        }
        if (JdtlsNullNoise.isJdtls(serverId) && diagnostics != null) {
            JdtlsNullNoise.drop(diagnostics.getDiagnostics());
        }
        if (!isDisposed()) {
            onDiagnostics.accept(diagnostics);
        }
    }

    @Override
    public void telemetryEvent(Object object) {
        // ignored
    }

    /**
     * Acknowledges {@code workspace/diagnostic/refresh}. Servers that support pull diagnostics
     * (vscode-html/css/json) send this request to ask the client to re-request diagnostics for its
     * open documents. lsp4j's default {@link LanguageClient#refreshDiagnostics()} throws
     * {@code UnsupportedOperationException}, which lsp4j then logs as a SEVERE "Internal error";
     * overriding it to complete normally silences that noise. The refresh hook asks the manager/coordinator
     * to re-pull diagnostics for every managed open document immediately.
     */
    @Override
    public CompletableFuture<Void> refreshDiagnostics() {
        refresh("diagnostics");
        return CompletableFuture.completedFuture(null);
    }

    @Override
    public CompletableFuture<Void> refreshSemanticTokens() {
        refresh("semanticTokens");
        return CompletableFuture.completedFuture(null);
    }

    @Override
    public CompletableFuture<Void> refreshInlayHints() {
        refresh("inlayHints");
        return CompletableFuture.completedFuture(null);
    }

    /** {@code workspace/inlineValue/refresh}: the debugger's inline values are asked again. */
    @Override
    public CompletableFuture<Void> refreshInlineValues() {
        refresh("inlineValues");
        return CompletableFuture.completedFuture(null);
    }

    @Override
    public CompletableFuture<Void> refreshFoldingRanges() {
        refresh("foldingRanges");
        return CompletableFuture.completedFuture(null);
    }

    /**
     * lemminx sends {@code workspace/codeLens/refresh} after every settings push; lsp4j's default threw, so it got
     * an "Internal error" reply, a SEVERE log line, and its lenses went stale.
     */
    @Override
    public CompletableFuture<Void> refreshCodeLenses() {
        refresh("codeLenses");
        return CompletableFuture.completedFuture(null);
    }

    /**
     * Applies {@code client/registerCapability} / {@code client/unregisterCapability}. Servers
     * that use dynamic capability registration (e.g. tinymist, whose init reports
     * {@code cfg_change_registration: true}) send these requests after initialize. lsp4j's default
     * {@link LanguageClient#registerCapability}/{@link LanguageClient#unregisterCapability} throw
     * {@code UnsupportedOperationException}, which lsp4j logs as a SEVERE "Internal error" and the
     * server then reports back as a failed registration. Registrations are folded into the effective
     * capability object so existing manager gates and trigger-character lookups see them immediately.
     */
    @Override
    public CompletableFuture<Void> registerCapability(RegistrationParams params) {
        boolean changed = false;
        if (params != null && params.getRegistrations() != null) {
            for (var registration : params.getRegistrations()) {
                if (registration != null && registration.getId() != null && registration.getMethod() != null) {
                    dynamicRegistrations.put(registration.getId(), registration);
                    if (MultiRootFolders.DID_CHANGE_FOLDERS.equals(registration.getMethod())) {
                        rememberMultiRoot(); // Pyright and the other vscode-languageserver servers register it
                    }
                    changed |= applyDynamicCapabilitySafely(
                            registration.getMethod(), registration.getRegisterOptions(), true);
                }
            }
        }
        if (changed && !isDisposed()) {
            refresh("capabilities");
        }
        return CompletableFuture.completedFuture(null);
    }

    @Override
    public CompletableFuture<Void> unregisterCapability(UnregistrationParams params) {
        boolean changed = false;
        if (params != null && params.getUnregisterations() != null) {
            for (var removal : params.getUnregisterations()) {
                if (removal == null) {
                    continue;
                }
                var removed = dynamicRegistrations.remove(removal.getId());
                String method = removed != null ? removed.getMethod() : removal.getMethod();
                if (method == null) {
                    continue; // names neither a registration we hold nor a method: nothing to undo
                }
                if ("workspace/executeCommand".equals(method)) {
                    changed |= reregisterCommands(); // the union of what is still registered (withCommands)
                    continue;
                }
                var replacement = dynamicRegistrations.values().stream()
                        .filter(r -> Objects.equals(method, r.getMethod()))
                        .findFirst();
                if (replacement.isPresent()) {
                    changed |= applyDynamicCapabilitySafely(
                            method, replacement.get().getRegisterOptions(), true);
                } else if (!staticCapabilityMethods.contains(method)) {
                    changed |= applyDynamicCapabilitySafely(method, null, false);
                }
            }
        }
        if (changed) {
            refresh("capabilities");
        }
        return CompletableFuture.completedFuture(null);
    }

    /**
     * Rebuilds the command list from the registrations left after one was withdrawn: none when every one is gone.
     * A server that listed commands at initialize keeps its list as it stands.
     */
    private boolean reregisterCommands() {
        if (staticCapabilityMethods.contains("workspace/executeCommand")) {
            return false;
        }
        applyDynamicCapabilitySafely("workspace/executeCommand", null, false);
        for (var r : List.copyOf(dynamicRegistrations.values())) {
            if ("workspace/executeCommand".equals(r.getMethod())) {
                applyDynamicCapabilitySafely(r.getMethod(), r.getRegisterOptions(), true);
            }
        }
        return true;
    }

    private void rememberStaticCapabilities() {
        if (capabilities == null) {
            return;
        }
        for (String method : DYNAMIC_METHODS) {
            if (capabilityEnabled(method)) {
                staticCapabilityMethods.add(method);
            }
        }
    }

    private static final List<String> DYNAMIC_METHODS = List.of(
            "textDocument/completion",
            "textDocument/signatureHelp",
            "textDocument/hover",
            "textDocument/definition",
            "textDocument/implementation",
            "textDocument/typeDefinition",
            "textDocument/declaration",
            "textDocument/references",
            "textDocument/documentHighlight",
            "textDocument/documentSymbol",
            "textDocument/codeAction",
            "textDocument/formatting",
            "textDocument/rangeFormatting",
            "textDocument/onTypeFormatting",
            "textDocument/rename",
            "textDocument/foldingRange",
            "textDocument/selectionRange",
            "textDocument/prepareCallHierarchy",
            "textDocument/prepareTypeHierarchy",
            "textDocument/inlayHint",
            "textDocument/inlineCompletion",
            "textDocument/inlineValue",
            "textDocument/semanticTokens",
            "textDocument/diagnostic",
            "workspace/symbol",
            "workspace/executeCommand");

    private boolean capabilityEnabled(String method) {
        ServerCapabilities c = capabilities;
        if (c == null) {
            return false;
        }
        return switch (method) {
            case "textDocument/completion" -> c.getCompletionProvider() != null;
            case "textDocument/signatureHelp" -> c.getSignatureHelpProvider() != null;
            case "textDocument/hover" -> enabled(c.getHoverProvider());
            case "textDocument/definition" -> enabled(c.getDefinitionProvider());
            case "textDocument/implementation" -> enabled(c.getImplementationProvider());
            case "textDocument/typeDefinition" -> enabled(c.getTypeDefinitionProvider());
            case "textDocument/declaration" -> enabled(c.getDeclarationProvider());
            case "textDocument/references" -> enabled(c.getReferencesProvider());
            case "textDocument/documentHighlight" -> enabled(c.getDocumentHighlightProvider());
            case "textDocument/documentSymbol" -> enabled(c.getDocumentSymbolProvider());
            case "textDocument/codeAction" -> enabled(c.getCodeActionProvider());
            case "textDocument/formatting" -> enabled(c.getDocumentFormattingProvider());
            case "textDocument/rangeFormatting" -> enabled(c.getDocumentRangeFormattingProvider());
            case "textDocument/onTypeFormatting" -> c.getDocumentOnTypeFormattingProvider() != null;
            case "textDocument/rename" -> enabled(c.getRenameProvider());
            case "textDocument/foldingRange" -> enabled(c.getFoldingRangeProvider());
            case "textDocument/selectionRange" -> enabled(c.getSelectionRangeProvider());
            case "textDocument/prepareCallHierarchy" -> enabled(c.getCallHierarchyProvider());
            case "textDocument/prepareTypeHierarchy" -> enabled(c.getTypeHierarchyProvider());
            case "textDocument/inlayHint" -> enabled(c.getInlayHintProvider());
            case "textDocument/inlineCompletion" -> enabled(c.getInlineCompletionProvider());
            case "textDocument/inlineValue" -> enabled(c.getInlineValueProvider());
            case "textDocument/semanticTokens" -> c.getSemanticTokensProvider() != null;
            case "textDocument/diagnostic" -> c.getDiagnosticProvider() != null;
            case "workspace/symbol" -> enabled(c.getWorkspaceSymbolProvider());
            case "workspace/executeCommand" -> c.getExecuteCommandProvider() != null;
            default -> false;
        };
    }

    private static boolean enabled(Either<Boolean, ?> capability) {
        return capability != null && (capability.isRight() || Boolean.TRUE.equals(capability.getLeft()));
    }

    /**
     * Applies one registration and reports whether a feature gate may have changed. A registration whose
     * options cannot be decoded is logged and skipped on its own: a server sends several in one request, and
     * one malformed entry must not abort the rest (nor fail the whole request back to the server).
     */
    private boolean applyDynamicCapabilitySafely(String method, @Nullable Object options, boolean enabled) {
        if (method == null || !DYNAMIC_METHODS.contains(method)) {
            return false;
        }
        try {
            applyDynamicCapability(method, options, enabled);
            return true;
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Ignoring unusable dynamic registration for " + method, e);
            return false;
        }
    }

    private synchronized void applyDynamicCapability(String method, @Nullable Object options, boolean enabled) {
        ServerCapabilities c = capabilities;
        if (c == null) {
            return;
        }
        switch (method) {
            case "textDocument/completion" ->
                c.setCompletionProvider(enabled ? dynamicOptions(options, CompletionOptions.class) : null);
            case "textDocument/signatureHelp" ->
                c.setSignatureHelpProvider(enabled ? dynamicOptions(options, SignatureHelpOptions.class) : null);
            case "textDocument/hover" -> c.setHoverProvider(enabled);
            case "textDocument/definition" -> c.setDefinitionProvider(enabled);
            case "textDocument/implementation" -> c.setImplementationProvider(enabled);
            case "textDocument/typeDefinition" -> c.setTypeDefinitionProvider(enabled);
            case "textDocument/declaration" -> c.setDeclarationProvider(enabled);
            case "textDocument/references" -> c.setReferencesProvider(enabled);
            case "textDocument/documentHighlight" -> c.setDocumentHighlightProvider(enabled);
            case "textDocument/documentSymbol" -> c.setDocumentSymbolProvider(enabled);
            case "textDocument/codeAction" -> {
                // Keep the options object: a Boolean would drop codeActionKinds/resolveProvider.
                if (enabled && options != null) {
                    c.setCodeActionProvider(dynamicOptions(options, CodeActionOptions.class));
                } else {
                    c.setCodeActionProvider(enabled);
                }
            }
            case "textDocument/formatting" -> c.setDocumentFormattingProvider(enabled);
            case "textDocument/rangeFormatting" -> c.setDocumentRangeFormattingProvider(enabled);
            case "textDocument/onTypeFormatting" ->
                c.setDocumentOnTypeFormattingProvider(
                        enabled ? dynamicOptions(options, DocumentOnTypeFormattingOptions.class) : null);
            case "textDocument/rename" -> {
                // Keep the options object: a Boolean would drop prepareProvider, and with it the
                // validate-and-placeholder step before the rename prompt.
                if (enabled && options != null) {
                    c.setRenameProvider(dynamicOptions(options, RenameOptions.class));
                } else {
                    c.setRenameProvider(enabled);
                }
            }
            case "textDocument/foldingRange" -> c.setFoldingRangeProvider(enabled);
            case "textDocument/selectionRange" -> c.setSelectionRangeProvider(enabled);
            case "textDocument/prepareCallHierarchy" -> c.setCallHierarchyProvider(enabled);
            case "textDocument/prepareTypeHierarchy" -> c.setTypeHierarchyProvider(enabled);
            case "textDocument/inlayHint" -> c.setInlayHintProvider(enabled);
            case "textDocument/inlineCompletion" -> c.setInlineCompletionProvider(enabled);
            case "textDocument/inlineValue" -> c.setInlineValueProvider(enabled);
            case "textDocument/semanticTokens" ->
                c.setSemanticTokensProvider(
                        enabled ? dynamicOptions(options, SemanticTokensWithRegistrationOptions.class) : null);
            case "textDocument/diagnostic" ->
                c.setDiagnosticProvider(enabled ? dynamicOptions(options, DiagnosticRegistrationOptions.class) : null);
            case "workspace/symbol" -> c.setWorkspaceSymbolProvider(enabled);
            case "workspace/executeCommand" ->
                c.setExecuteCommandProvider(
                        enabled
                                ? withCommands(
                                        c.getExecuteCommandProvider(),
                                        dynamicOptions(options, ExecuteCommandOptions.class))
                                : null);
            default -> {
                return;
            }
        }
        capabilities = c; // volatile write publishes the mutation to FX-thread feature gates
    }

    /**
     * The commands of {@code added} together with those already registered: a server may register its commands in
     * several registrations (one per extension), and the last one replacing the rest left the others unrunnable.
     */
    static ExecuteCommandOptions withCommands(
            org.eclipse.lsp4j.@Nullable ExecuteCommandOptions current, ExecuteCommandOptions added) {
        if (current == null
                || current.getCommands() == null
                || current.getCommands().isEmpty()) {
            return added;
        }
        LinkedHashSet<String> all = new LinkedHashSet<>(current.getCommands());
        if (added.getCommands() != null) {
            all.addAll(added.getCommands());
        }
        return new ExecuteCommandOptions(List.copyOf(all));
    }

    /**
     * LSP4J's own gson. Registration options arrive as raw JSON and must be decoded the way LSP4J decodes
     * every other message: its type-adapter factories are what make an {@code Either} field readable. A
     * plain {@code new Gson()} decodes those empty or throws — {@code SemanticTokensWithRegistrationOptions}
     * ({@code range}/{@code full}) lost both, which switched semantic tokens off for servers that register
     * them dynamically (tinymist).
     */
    static final Gson LSP_GSON = new MessageJsonHandler(Map.of()).getGson();

    private static <T> T dynamicOptions(@Nullable Object options, Class<T> type) {
        T converted = options == null ? null : LSP_GSON.fromJson(LSP_GSON.toJsonTree(options), type);
        if (converted != null) {
            return converted;
        }
        try {
            return type.getConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalArgumentException("Cannot create dynamic capability options for " + type.getName(), e);
        }
    }

    /**
     * Answers {@code workspace/configuration} per server and section from {@link LspServerSettings}: Pyright's
     * {@code python} / {@code python.analysis} objects, bash-language-server's {@code bashIde} section, an empty
     * object for the CSS server's own sections (it throws on {@code null}), and the HTML server's from
     * {@link HtmlServerSettings}. Any other section returns null so the server keeps its own default.
     */
    @Override
    public CompletableFuture<List<Object>> configuration(ConfigurationParams params) {
        List<Object> out = new ArrayList<>();
        if (params != null && params.getItems() != null) {
            for (ConfigurationItem item : params.getItems()) {
                out.add(
                        TypeScriptServer.SERVER_ID.equals(serverId)
                                ? TypeScriptServer.answer(
                                        item.getSection(),
                                        item.getScopeUri() == null ? null : indentForUri(item.getScopeUri()))
                                : answerFor(item));
            }
        }
        return CompletableFuture.completedFuture(out);
    }

    /** A non-TypeScript server's answer for one {@code workspace/configuration} item. */
    private @Nullable Object answerFor(ConfigurationItem item) {
        if (HtmlServerSettings.SERVER_ID.equals(serverId)) { // per document: its wrap column and final newline
            return htmlSettings.answer(item.getSection(), indentForUri(item.getScopeUri()));
        }
        Object answer = LspServerSettings.answer(
                serverId,
                item.getSection(),
                effectiveBashIde(),
                pythonPathForScope(item.getScopeUri()),
                pythonWorkspaceDiagnostics);
        if (answer == null && LspServerRegistry.JAVA_SERVER_ID.equals(serverId) && item.getScopeUri() != null) {
            answer = LspServerSettings.javaFormatAnswer(item.getSection(), indentForUri(item.getScopeUri()));
        }
        if (answer == null && XmlServerSettings.isLemminx(serverId)) {
            answer = XmlServerSettings.answer(
                    xmlSettings,
                    item.getSection(),
                    item.getScopeUri() == null ? null : indentForUri(item.getScopeUri()));
        }
        return answer;
    }

    /** The interpreter for a {@code workspace/configuration} item's {@code scopeUri}: its folder's (multi-root). */
    private @Nullable String pythonPathForScope(@Nullable String scopeUri) {
        Path scope = scopeUri == null || uris != WireUris.LOCAL ? null : MultiRootFolders.pathOf(scopeUri);
        return scope == null ? pythonPath : pythonPathFor(scope);
    }

    /**
     * {@code window/showDocument}: a {@code file:} document is opened at its selection's start; a web address
     * ({@code http}/{@code https}) in the browser. Anything else (another scheme, nobody to show it) is answered as not
     * shown.
     */
    @Override
    public CompletableFuture<org.eclipse.lsp4j.ShowDocumentResult> showDocument(
            org.eclipse.lsp4j.ShowDocumentParams params) {
        LspClientUi ui = clientUi();
        boolean shown = ui != null && !isDisposed() && params != null && showDocument(ui, params);
        return CompletableFuture.completedFuture(new org.eclipse.lsp4j.ShowDocumentResult(shown));
    }

    private boolean showDocument(LspClientUi ui, org.eclipse.lsp4j.ShowDocumentParams params) {
        ShownDocument target = shownDocument(params.getUri(), Boolean.TRUE.equals(params.getExternal()), uris());
        if (target == null) {
            return false;
        }
        String url = target.url();
        if (url != null) {
            return ui.openExternal(serverId, url);
        }
        Path file = target.file();
        if (file == null) {
            return false;
        }
        org.eclipse.lsp4j.Range selection = params.getSelection();
        int line = selection == null ? 0 : selection.getStart().getLine();
        int column = selection == null ? 0 : selection.getStart().getCharacter();
        ui.openLocation(serverId, file, line, column);
        return true;
    }

    /** Where {@code window/showDocument} goes: a local file, or a web address; null for neither. */
    record ShownDocument(@Nullable Path file, @Nullable String url) {}

    /** {@code uri} as a {@link ShownDocument} from a server on this machine. Pure. */
    static @Nullable ShownDocument shownDocument(@Nullable String uri, boolean external) {
        return shownDocument(uri, external, WireUris.LOCAL);
    }

    /**
     * {@code uri} as a {@link ShownDocument}: http(s) to the browser, a file: URI to a tab; else null. A file: URI
     * names a file where the server runs, so it is read through the session's {@code uris}: on an SSH host, in a
     * container or WSL it is that file, not the local file of the same path (LSP/DAP review 2026-12-06, M11). Pure.
     */
    static @Nullable ShownDocument shownDocument(@Nullable String uri, boolean external, WireUris uris) {
        if (uri == null || uri.isBlank()) {
            return null;
        }
        java.net.URI parsed;
        try {
            parsed = java.net.URI.create(uri);
        } catch (IllegalArgumentException e) {
            return null;
        }
        String scheme = parsed.getScheme() == null ? "" : parsed.getScheme().toLowerCase(java.util.Locale.ROOT);
        if (scheme.equals("http") || scheme.equals("https")) {
            return new ShownDocument(null, uri);
        }
        if (scheme.equals("file") && !external) {
            try {
                Path file = uris.toPath(uri);
                return file == null ? null : new ShownDocument(file, null);
            } catch (IllegalArgumentException | java.nio.file.FileSystemNotFoundException e) {
                return null;
            }
        }
        return null; // another scheme, or a file the server wants shown "externally": not opened from here
    }

    @Override
    public void showMessage(MessageParams messageParams) {
        // An error ("Failed to load workspace") is said as one, not as a progress line the next status replaces (M16).
        boolean error = messageParams.getType() == org.eclipse.lsp4j.MessageType.Error;
        onStatus.accept(error ? LspManager.MESSAGE_ERROR : "Message", messageParams.getMessage());
    }

    /** Sets where this server's questions go ({@link LspManager} hands a wrapper that runs on the FX thread);
     *  none (a test, a headless session) answers none. */
    void setClientUi(LspClientUi ui) {
        primary.ui = ui;
    }

    /**
     * Asks the user the server's question and answers with the action they chose, or null when they closed it
     * (or nobody can ask). The dialog runs on the FX thread and this future completes from there, so the
     * reader thread is free meanwhile: a server that asks "Import build?" and keeps talking still gets its
     * other replies. Metals asks this way before importing an sbt or Mill build; it used to wait forever.
     */
    @Override
    public CompletableFuture<MessageActionItem> showMessageRequest(ShowMessageRequestParams params) {
        LspClientUi ui = clientUi();
        if (ui == null || isDisposed() || params == null || params.getMessage() == null) {
            return CompletableFuture.completedFuture(null);
        }
        List<String> titles = new ArrayList<>();
        if (params.getActions() != null) {
            for (MessageActionItem action : params.getActions()) {
                if (action != null && action.getTitle() != null) {
                    titles.add(action.getTitle());
                }
            }
        }
        return ui.chooseAction(serverId, params.getType(), params.getMessage(), List.copyOf(titles))
                .handle((chosen, error) ->
                        chosen == null || error != null || isDisposed() ? null : new MessageActionItem(chosen));
    }

    // --- Metals' client extensions (scalameta.org/metals/docs/integrations/new-editor) ------------------

    /**
     * {@code $/typescriptVersion}: the TypeScript typescript-language-server runs ({@code {"version":"5.9.3",
     * "source":"user-setting"}}). It was dropped as an unsupported notification, so nothing showed which TypeScript a
     * file ran on; the status bar's LSP segment now names it.
     */
    @org.eclipse.lsp4j.jsonrpc.services.JsonNotification("$/typescriptVersion")
    public void typescriptVersion(JsonObject params) {
        var version = params == null ? null : params.get("version");
        typeScriptVersion = version == null || !version.isJsonPrimitive() ? "" : version.getAsString();
    }

    private volatile String typeScriptVersion = "";

    /** The TypeScript the server said it runs ({@code $/typescriptVersion}), or "" before it has. */
    String typeScriptVersion() {
        return typeScriptVersion;
    }

    /**
     * {@code metals/status}: Metals' status-bar text. A spinning item (an import, a compile) is progress — the
     * loading bar runs until Metals hides it or replaces it with text that does not spin; any other text is a
     * status message. Metals updates one item, so its work is one progress however often the spinning text
     * changes: each change was a new Begin, ended by one hide, and the ready line never came.
     */
    @org.eclipse.lsp4j.jsonrpc.services.JsonNotification("metals/status")
    public void metalsStatus(MetalsStatus status) {
        MetalsStatusView view = MetalsStatusView.of(status);
        if (view == null) {
            return;
        }
        switch (view.type()) {
            case "Progress" -> {
                if (metalsSpinning) {
                    onStatus.accept("ProgressReport", view.text()); // the same work, a new step
                } else {
                    metalsSpinning = true;
                    onStatus.accept("Progress", view.text());
                }
            }
            case "ProgressEnd" -> {
                if (metalsSpinning) {
                    metalsSpinning = false;
                    onStatus.accept("ProgressEnd", null);
                }
            }
            default -> {
                onStatus.accept(view.type(), view.text()); // "Build imported": said, then the work it ends is over
                if (metalsSpinning) {
                    metalsSpinning = false;
                    onStatus.accept("ProgressEnd", null);
                }
            }
        }
    }

    /** Whether Metals' status item is spinning: its work began and has not ended. */
    private volatile boolean metalsSpinning;

    /**
     * {@code metals/executeClientCommand}: an action Metals asks the editor for. Opening a location is carried
     * out; every other command (its tree views, doctor page, run lenses, focusing diagnostics) is ignored, as the
     * protocol allows a client that does not know one.
     */
    @org.eclipse.lsp4j.jsonrpc.services.JsonNotification("metals/executeClientCommand")
    public void metalsExecuteClientCommand(ExecuteCommandParams params) {
        LspClientUi ui = clientUi();
        if (ui == null || isDisposed() || params == null || params.getCommand() == null) {
            return;
        }
        switch (params.getCommand()) {
            case "metals-goto-location" -> {
                Location at = firstArgument(params, Location.class);
                if (at != null && at.getUri() != null && at.getRange() != null) {
                    Path file = DocumentUris.toPath(named.toKey(at.getUri()));
                    if (file != null) {
                        ui.openLocation(
                                serverId,
                                file,
                                at.getRange().getStart().getLine(),
                                at.getRange().getStart().getCharacter());
                    }
                }
            }
            default -> LOG.fine(() -> "[" + serverId + "] client command not handled: " + params.getCommand());
        }
    }

    /** {@code metals/inputBox}: a line of text from the user, or {@code cancelled}. */
    @org.eclipse.lsp4j.jsonrpc.services.JsonRequest("metals/inputBox")
    public CompletableFuture<MetalsInputBoxResult> metalsInputBox(MetalsInputBoxParams params) {
        LspClientUi ui = clientUi();
        if (ui == null || isDisposed() || params == null) {
            return CompletableFuture.completedFuture(MetalsInputBoxResult.cancel());
        }
        return ui.inputBox(serverId, params.prompt, params.value, params.placeHolder)
                .handle((value, error) -> value == null || error != null
                        ? MetalsInputBoxResult.cancel()
                        : MetalsInputBoxResult.of(value));
    }

    /** {@code metals/quickPick}: one of the offered items, by id, or {@code cancelled}. */
    @org.eclipse.lsp4j.jsonrpc.services.JsonRequest("metals/quickPick")
    public CompletableFuture<MetalsQuickPickResult> metalsQuickPick(MetalsQuickPickParams params) {
        LspClientUi ui = clientUi();
        if (ui == null || isDisposed() || params == null || params.items == null || params.items.isEmpty()) {
            return CompletableFuture.completedFuture(MetalsQuickPickResult.cancel());
        }
        List<LspClientUi.PickItem> items = new ArrayList<>();
        for (MetalsQuickPickItem item : params.items) {
            if (item != null && item.id != null) {
                items.add(new LspClientUi.PickItem(
                        item.id, item.label == null ? item.id : item.label, item.description, item.detail));
            }
        }
        return ui.quickPick(serverId, params.placeHolder, List.copyOf(items))
                .handle((id, error) ->
                        id == null || error != null ? MetalsQuickPickResult.cancel() : MetalsQuickPickResult.of(id));
    }

    /** The first argument of a client command read as {@code type} (lsp4j hands it over as raw JSON), or null. */
    private static <T> @Nullable T firstArgument(ExecuteCommandParams params, Class<T> type) {
        if (params.getArguments() == null || params.getArguments().isEmpty()) {
            return null;
        }
        try {
            return LSP_GSON.fromJson(LSP_GSON.toJsonTree(params.getArguments().get(0)), type);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Payload of {@code metals/status}. */
    public static final class MetalsStatus {
        public @Nullable String text;
        public @Nullable Boolean show;
        public @Nullable Boolean hide;
        public @Nullable String tooltip;
        public @Nullable String command;
    }

    /** Payload of {@code metals/inputBox}. */
    public static final class MetalsInputBoxParams {
        public @Nullable String prompt;
        public @Nullable String value;
        public @Nullable String placeHolder;
        public @Nullable Boolean password;
        public @Nullable Boolean ignoreFocusOut;
    }

    /** Reply to {@code metals/inputBox}. */
    public static final class MetalsInputBoxResult {
        public @Nullable String value;
        public @Nullable Boolean cancelled;

        static MetalsInputBoxResult of(String value) {
            MetalsInputBoxResult r = new MetalsInputBoxResult();
            r.value = value;
            return r;
        }

        static MetalsInputBoxResult cancel() {
            MetalsInputBoxResult r = new MetalsInputBoxResult();
            r.cancelled = true;
            return r;
        }
    }

    /** One item of {@code metals/quickPick}. */
    public static final class MetalsQuickPickItem {
        public @Nullable String id;
        public @Nullable String label;
        public @Nullable String description;
        public @Nullable String detail;
        public @Nullable Boolean alwaysShow;
    }

    /** Payload of {@code metals/quickPick}. */
    public static final class MetalsQuickPickParams {
        public @Nullable List<MetalsQuickPickItem> items;
        public @Nullable Boolean matchOnDescription;
        public @Nullable Boolean matchOnDetail;
        public @Nullable String placeHolder;
        public @Nullable Boolean ignoreFocusOut;
    }

    /** Reply to {@code metals/quickPick}. */
    public static final class MetalsQuickPickResult {
        public @Nullable String itemId;
        public @Nullable Boolean cancelled;

        static MetalsQuickPickResult of(String id) {
            MetalsQuickPickResult r = new MetalsQuickPickResult();
            r.itemId = id;
            return r;
        }

        static MetalsQuickPickResult cancel() {
            MetalsQuickPickResult r = new MetalsQuickPickResult();
            r.cancelled = true;
            return r;
        }
    }

    /**
     * Whether an Error jdtls logs may be an import's failure: not a build that found a compile error (eleventh review
     * CM1), nor a request about a file outside the source folders, which jdtls logs as a Java Model Exception
     * ("scripts [in shelf] does not exist") for each request on it. Only that element shape is
     * skipped: Gradle's own "Included build '…' does not exist" is a failed import.
     */
    static boolean importError(@Nullable String message) {
        return message != null
                && !message.contains("while building workspace")
                && !message.contains("Java Model Exception")
                && !JAVA_MODEL_MISSING.matcher(firstLine(message)).find()
                && !message.contains("Error in calling delegate command handler");
    }

    /** A Java element jdtls cannot find, "scripts [in shelf] does not exist": no import's failure. */
    private static final Pattern JAVA_MODEL_MISSING = Pattern.compile("\\[in [^\\]]+\\] does not exist");

    @Override
    public void logMessage(MessageParams message) {
        if (message == null) {
            return;
        }
        // A server's warnings and errors reach the Debug Log (the root logger drops FINE): bash-language-server
        // says only here that it found no ShellCheck ("disabling linting as no executable was found") or that
        // a format failed, and the user otherwise saw a script with no diagnostics and no hint why.
        MessageType type = message.getType();
        if (mavenWorkspaceCompletionFailed(message.getMessage())) {
            // seen by the completion's answer (E21); no stack logged. The first one per server reaches the Debug Log,
            // which the "Maven completion is off" status points to; the rest repeat it.
            boolean first = workspaceCompletionFailures.incrementAndGet() == 1;
            LOG.log(
                    first ? Level.INFO : Level.FINE,
                    () -> "[" + serverId + "] coordinate completion failed on a workspace pom lemminx-maven could not"
                            + " build: " + failureLine(message.getMessage()));
            return;
        }
        if (WebServerInstall.unableToLoadLibrary(message.getMessage()) && !saidNoTsLibs) {
            // a Log-level line, which the Debug Log never showed: <script> gets no DOM or standard library (HTML A2)
            saidNoTsLibs = true;
            LOG.warning("[" + serverId + "] " + message.getMessage() + " (Doctor's HTML row says how to fix it)");
        }
        if (TypeScriptServer.SERVER_ID.equals(serverId)
                && !isDisposed()
                && TypeScriptServer.tsserverDied(message.getMessage())) {
            // typescript-language-server outlives its tsserver and then answers everything empty: no diagnostics,
            // hover, outline or colours, and nothing said so. Ending it makes this the crash it is:
            // restarted (within the crash-loop cap) and said in the status line.
            LOG.warning("[" + serverId + "] " + message.getMessage() + " — restarting the server");
            Process p = process;
            if (p != null) {
                p.destroy();
            }
        }
        if (type == MessageType.Error && importError(message.getMessage())) {
            lastErrorLog = firstLine(message.getMessage());
        }
        if (type == MessageType.Error) {
            lastLoggedError = firstLine(message.getMessage());
            loggedErrors.incrementAndGet(); // after the text: a reader that sees the count sees its message
        }
        if (type == MessageType.Error || type == MessageType.Warning) {
            LOG.info("[" + serverId + "] "
                    + (LspServerRegistry.MAVEN_POM_SERVER_ID.equals(serverId)
                            ? withoutStack(message.getMessage()) // its log reaches us since E21: no stack per start
                            : message.getMessage()));
        } else if (LOG.isLoggable(Level.FINE)) {
            LOG.fine(message.getMessage());
        }
    }

    /** Whether the HTML server's "Unable to load library" has been put in the Debug Log (once per session). */
    private volatile boolean saidNoTsLibs;

    /** The first line of the last error this server logged: a failed Gradle import's reason is only there. */
    private volatile @Nullable String lastErrorLog;

    /**
     * The first line of the last Error this server logged, whatever it was about, and how many it has logged: how a
     * request can tell that the server failed it and said why only in its log (bash-language-server answers a
     * Format Document that shfmt could not parse with no edits, Bash review B3).
     */
    private volatile @Nullable String lastLoggedError;

    private final AtomicLong loggedErrors = new AtomicLong();

    long loggedErrorCount() {
        return loggedErrors.get();
    }

    @Nullable
    String lastLoggedError() {
        return lastLoggedError;
    }

    /** Forgets the last logged error: an import starts again, or one succeeded. */
    void forgetLastErrorLog() {
        lastErrorLog = null;
    }

    @Nullable
    String lastErrorLog() {
        return lastErrorLog;
    }

    /**
     * The latest diagnostics of the project itself (its folder, its build files), by URI, for a window that joins
     * later: it heard the import's verdict but not the problems behind it.
     */
    private final Map<String, PublishDiagnosticsParams> projectDiagnostics = new ConcurrentHashMap<>();

    private void keepProjectDiagnostics(PublishDiagnosticsParams params) {
        String uri = params == null ? null : params.getUri();
        if (uri == null || !uri.startsWith("file:")) {
            return;
        }
        Path file;
        try {
            file = Path.of(URI.create(uri));
        } catch (RuntimeException e) {
            return;
        }
        if (!LspManager.projectLevel(file)) {
            return;
        }
        if (params.getDiagnostics() == null || params.getDiagnostics().isEmpty()) {
            projectDiagnostics.remove(uri);
        } else {
            projectDiagnostics.put(uri, params);
        }
    }

    /** What {@link #keepProjectDiagnostics} kept, to replay to a window that joins. */
    List<PublishDiagnosticsParams> projectDiagnostics() {
        return List.copyOf(projectDiagnostics.values());
    }

    /** jdtls's last {@code ProjectStatus} ("OK", "WARNING"), for a window that joins the session later (CS2). */
    private volatile @Nullable String lastProjectStatus;

    void setLastProjectStatus(@Nullable String status) {
        lastProjectStatus = status;
    }

    @Nullable
    String lastProjectStatus() {
        return lastProjectStatus;
    }

    /** {@code text}'s first non-blank line (jdtls's log lines carry a date prefix, kept off), at most 300 chars. */
    static String firstLine(String text) {
        String line = text.strip()
                .lines()
                .filter(l -> !l.isBlank())
                .findFirst()
                .orElse("")
                .strip();
        // JDK 20+ puts a narrow no-break space (U+202F) before AM/PM, which \\s does not match
        line = line.replaceFirst(
                "^[A-Z][a-z]{2} \\d{1,2}, \\d{4},? \\d{1,2}:\\d{2}:\\d{2}[\\s\\u202F]*(?:[AP]M)?[\\s\\u202F]*", "");
        return line.length() > 300 ? line.substring(0, 300) + "…" : line;
    }

    /** JDT LS sends a non-standard {@code language/status} notification with start/ready/progress text
     *  (e.g. "Ready", "X% Starting Java Language Server"). Surface its message so the UI can show the
     *  server's loading/ready state; also stops LSP4J logging it as an "unsupported notification". */
    @org.eclipse.lsp4j.jsonrpc.services.JsonNotification("language/status")
    public void languageStatus(LanguageStatus status) {
        if (status != null) {
            String message = status.message == null ? "" : status.message.strip();
            String type = status.type == null ? "" : status.type;
            if (type.equalsIgnoreCase("Starting")) {
                lastStarting = message;
            } else if (type.toLowerCase(Locale.ROOT).contains("ready")) {
                saidReady = true;
            } else if (type.equalsIgnoreCase("Error") && !saidReady && !message.isEmpty()) {
                startupError = firstLine(message); // an import that threw, then "ready"
            }
            onStatus.accept(type, message);
        }
    }

    /** jdtls's last "Starting" line, and whether it has said itself that it is ready (its import done). */
    private volatile @Nullable String lastStarting;

    private volatile boolean saidReady;

    private volatile @Nullable String startupError;

    /** The first line of a {@code language/status} Error jdtls sent before it said it is ready, or null. */
    @Nullable
    String startupError() {
        return startupError;
    }

    /**
     * Whether jdtls is still importing: its handshake is done, but it has not said it is ready. A window that joins
     * now is told it is starting, not ready.
     */
    boolean stillImporting() {
        return LspServerRegistry.JAVA_SERVER_ID.equals(serverId()) && !saidReady;
    }

    @Nullable
    String lastStarting() {
        return lastStarting;
    }

    /** JDT LS's legacy progress channel, enabled by {@code progressReportProvider}. Recent servers still
     *  emit it alongside standard work-done progress for project import and builds. */
    @org.eclipse.lsp4j.jsonrpc.services.JsonNotification("language/progressReport")
    public void languageProgressReport(LanguageProgressReport report) {
        if (report == null) {
            return;
        }
        String id = report.id == null ? String.valueOf(report.task) : report.id;
        if (report.complete) {
            if (jdtProgressIds.remove(id)) {
                onStatus.accept("ProgressEnd", endText(report.status));
            }
            return;
        }
        if (!jdtProgressIds.add(id)) {
            reportActivity(); // a step of work already begun
            return;
        }
        Integer percentage = report.totalWork > 0
                ? Math.max(0, Math.min(100, (int) Math.round(report.workDone * 100.0 / report.totalWork)))
                : null;
        String detail = report.subTask == null || report.subTask.isBlank() ? report.status : report.subTask;
        if (detail != null && detail.strip().matches("\\d+%")) {
            detail = null; // percentage already appears in the structured suffix
        }
        onStatus.accept("Progress", progressText(report.task, detail, percentage));
    }

    /**
     * A JDT project-model event. Editora refreshes the project from diagnostics and watched files; the one it acts on
     * is SourceInvalidated, a library that got sources after its class file was read, whose open tabs then show them.
     */
    @org.eclipse.lsp4j.jsonrpc.services.JsonNotification("language/eventNotification")
    public void languageEventNotification(LanguageEventNotification event) {
        Set<String> roots = event == null ? Set.of() : JavaLibrarySources.invalidatedRoots(event.eventType, event.data);
        if (!roots.isEmpty()) {
            for (Client c : clients) { // every window sharing the server has the library's tabs (fifteenth lows)
                c.onSourceInvalidated.accept(roots);
            }
        }
    }

    /**
     * JDT's actionable message: its commands become the buttons of a non-modal question, and the one chosen is
     * run through {@code workspace/executeCommand}. Only commands the server itself executes are offered — some
     * name client commands of VS Code's extension ("learn more" pages, settings editors) that mean nothing
     * here. Without a command to offer, or without a window to ask in, the message is echoed as before. Before
     * this, "A build file was modified. Do you want to synchronize the Java classpath/configuration?" could not
     * be answered.
     */
    @org.eclipse.lsp4j.jsonrpc.services.JsonNotification("language/actionableNotification")
    public void languageActionableNotification(LanguageActionableNotification notification) {
        if (notification == null || notification.message == null || notification.message.isBlank()) {
            return;
        }
        String message = notification.message.strip();
        List<Command> runnable = new ArrayList<>();
        Set<String> executable = executableCommands();
        if (notification.commands != null) {
            for (Command c : notification.commands) {
                if (c != null
                        && c.getTitle() != null
                        && c.getCommand() != null
                        && (executable.contains(c.getCommand()) || clientRuns(c.getCommand()))) {
                    runnable.add(c);
                }
            }
        }
        LspClientUi ui = clientUi();
        if (ui == null || runnable.isEmpty() || isDisposed()) {
            onStatus.accept("Message", message);
            return;
        }
        List<String> titles = runnable.stream().map(Command::getTitle).toList();
        ui.chooseAction(
                        serverId,
                        notification.severity == null ? MessageType.Info : notification.severity,
                        message,
                        titles)
                .thenAccept(chosen -> {
                    if (chosen == null || isDisposed()) {
                        return;
                    }
                    for (Command c : runnable) {
                        if (chosen.equals(c.getTitle())) {
                            List<Object> args = c.getArguments() == null ? List.of() : c.getArguments();
                            if (clientRuns(c.getCommand())) {
                                ui.clientCommand(serverId, c.getCommand(), args);
                            } else {
                                executeCommand(c.getCommand(), args);
                            }
                            return;
                        }
                    }
                });
    }

    /**
     * lemminx's {@code xml/actionableNotification} (declared by {@code actionableNotificationSupport}): a message
     * with commands to offer as buttons — the same shape as jdtls's, answered the same way.
     */
    @org.eclipse.lsp4j.jsonrpc.services.JsonNotification("xml/actionableNotification")
    public void xmlActionableNotification(LanguageActionableNotification notification) {
        languageActionableNotification(notification);
    }

    /**
     * lemminx's {@code xml/executeClientCommand}: an editor action the server (or one of its extensions) asks for,
     * carried out by the window when it is one of {@link XmlServer#CLIENT_COMMANDS}; any other is answered null, as
     * the protocol allows a client that does not know it. Before this the request failed with
     * "method not found".
     */
    @org.eclipse.lsp4j.jsonrpc.services.JsonRequest("xml/executeClientCommand")
    public CompletableFuture<Object> xmlExecuteClientCommand(ExecuteCommandParams params) {
        LspClientUi ui = clientUi();
        if (ui == null || isDisposed() || params == null || params.getCommand() == null) {
            return CompletableFuture.completedFuture(null);
        }
        return ui.clientCommand(
                        serverId,
                        params.getCommand(),
                        params.getArguments() == null ? List.of() : List.copyOf(params.getArguments()))
                .exceptionally(t -> null);
    }

    /** Whether {@code command} is one the window carries out for this server (an XML client command). */
    private boolean clientRuns(@Nullable String command) {
        return XmlServerSettings.isLemminx(serverId) && command != null && XmlServer.CLIENT_COMMANDS.contains(command);
    }

    /** The commands the server says it executes ({@code executeCommandProvider}). */
    private Set<String> executableCommands() {
        ServerCapabilities c = capabilities;
        if (c == null
                || c.getExecuteCommandProvider() == null
                || c.getExecuteCommandProvider().getCommands() == null) {
            return Set.of();
        }
        return Set.copyOf(c.getExecuteCommandProvider().getCommands());
    }

    /** jdtls's {@code java.action.organizeImports.chooseImports}: which class each ambiguous name means. */
    static final String CHOOSE_IMPORTS = "java.action.organizeImports.chooseImports";

    /**
     * The documents (wire URIs) whose {@link #CHOOSE_IMPORTS} is answered with no choice: an Organize Imports run on
     * save. Per document, not per session: another file's explicit Organize Imports in the same moment — in
     * another window, since a Java server is shared — still asks.
     */
    final Set<String> quietImportChoices = ConcurrentHashMap.newKeySet();

    /** jdtls asks this at every start and expects a list of the bundles to reload; it has none to reload here. */
    static final String RELOAD_BUNDLES = "_java.reloadBundles.command";

    /**
     * {@code workspace/executeClientCommand}: a command jdtls asks the client to carry out while it waits for the
     * answer (declared by {@code executeClientCommandSupport}). {@link #CHOOSE_IMPORTS} asks, for each simple name
     * with several candidates, which class is meant; the answer is the chosen candidates, and a name the user
     * skips is left unimported while the rest still applies. Before this the request failed, jdtls cancelled the
     * whole Organize Imports, and nothing was organized. Any other command is answered null.
     */
    @org.eclipse.lsp4j.jsonrpc.services.JsonRequest("workspace/executeClientCommand")
    public CompletableFuture<Object> executeClientCommand(ExecuteCommandParams params) {
        LspClientUi ui = clientUi();
        if (params != null && RELOAD_BUNDLES.equals(params.getCommand())) {
            return CompletableFuture.completedFuture(List.of()); // null logged an error in jdtls's log (CN6)
        }
        if (params == null || !CHOOSE_IMPORTS.equals(params.getCommand()) || ui == null || isDisposed()) {
            return CompletableFuture.completedFuture(null);
        }
        List<Object> args = params.getArguments();
        JsonElement doc = args == null || args.isEmpty() ? null : LspManager.asJson(args.get(0));
        if (doc != null && doc.isJsonPrimitive() && quietImportChoices.contains(doc.getAsString())) {
            return CompletableFuture.completedFuture(List.of()); // on save: an ambiguous name is skipped, not asked
        }
        List<ImportChoice> choices = ImportChoice.of(params.getArguments());
        List<Object> chosen = new CopyOnWriteArrayList<>();
        CompletableFuture<Void> chain = CompletableFuture.completedFuture(null);
        for (ImportChoice choice : choices) {
            chain = chain.thenCompose(ignored -> isDisposed()
                    ? CompletableFuture.completedFuture(null)
                    : asking(ui.chooseImport(serverId, choice.simpleName(), choice.line(), choice.items()))
                            .thenAccept(id -> {
                                Object candidate =
                                        id == null ? null : choice.candidates().get(id);
                                if (candidate != null) {
                                    chosen.add(candidate);
                                }
                            }));
        }
        CompletableFuture<Object> answer = chain.handle((ignored, error) -> List.copyOf(chosen));
        // The server gave up on the request that asked: the picker still open asks for nothing (DV1).
        answer.whenComplete((value, error) -> {
            if (answer.isCancelled()) {
                closeQuestions();
            }
        });
        return answer;
    }

    /**
     * One name {@link #CHOOSE_IMPORTS} asks about, read from jdtls's {@code ImportSelection}
     * ({@code {candidates: [{fullyQualifiedName, id}], range}}): the candidates by id, as the server sent them.
     */
    record ImportChoice(String simpleName, int line, List<LspClientUi.PickItem> items, Map<String, Object> candidates) {

        static List<ImportChoice> of(@Nullable List<Object> arguments) {
            List<ImportChoice> out = new ArrayList<>();
            if (arguments == null || arguments.size() < 2) {
                return out;
            }
            JsonElement selections = LspManager.asJson(arguments.get(1));
            if (selections == null || !selections.isJsonArray()) {
                return out;
            }
            for (JsonElement e : selections.getAsJsonArray()) {
                if (!e.isJsonObject() || !e.getAsJsonObject().has("candidates")) {
                    continue;
                }
                JsonObject selection = e.getAsJsonObject();
                List<LspClientUi.PickItem> items = new ArrayList<>();
                Map<String, Object> byId = new LinkedHashMap<>();
                String simple = "";
                for (JsonElement c : selection.getAsJsonArray("candidates")) {
                    if (!c.isJsonObject() || !c.getAsJsonObject().has("fullyQualifiedName")) {
                        continue;
                    }
                    String fqn = c.getAsJsonObject().get("fullyQualifiedName").getAsString();
                    String id = c.getAsJsonObject().has("id")
                            ? c.getAsJsonObject().get("id").getAsString()
                            : fqn;
                    int dot = fqn.lastIndexOf('.');
                    simple = dot < 0 ? fqn : fqn.substring(dot + 1);
                    items.add(new LspClientUi.PickItem(id, fqn, dot < 0 ? null : fqn.substring(0, dot), null));
                    byId.put(id, c);
                }
                int line = 0;
                JsonElement range = selection.get("range");
                if (range != null
                        && range.isJsonObject()
                        && range.getAsJsonObject().has("start")) {
                    line = range.getAsJsonObject()
                            .getAsJsonObject("start")
                            .get("line")
                            .getAsInt();
                }
                if (!items.isEmpty()) {
                    out.add(new ImportChoice(simple, line, List.copyOf(items), Map.copyOf(byId)));
                }
            }
            return out;
        }
    }

    /** Payload of JDT LS's {@code language/status} notification (deserialized by LSP4J's Gson). */
    public static final class LanguageStatus {
        public @Nullable String type;
        public @Nullable String message;
    }

    /** Payload of JDT LS's {@code language/progressReport} notification. */
    public static final class LanguageProgressReport {
        public @Nullable String id;
        public @Nullable String task;
        public @Nullable String subTask;
        public @Nullable String status;
        public int totalWork;
        public int workDone;
        public boolean complete;
    }

    /** Payload of JDT LS's {@code language/eventNotification}; data remains intentionally opaque. */
    public static final class LanguageEventNotification {
        public @Nullable String type;
        /** jdtls's {@code EventType}, sent as its number ({@code 500}: SourceInvalidated). */
        public @Nullable Object eventType;

        public @Nullable Object data;
    }

    /** Payload of JDT LS's {@code language/actionableNotification}. */
    public static final class LanguageActionableNotification {
        public org.eclipse.lsp4j.@Nullable MessageType severity;
        public @Nullable String message;
        public @Nullable Object data;
        public @Nullable List<Command> commands;
    }
}
