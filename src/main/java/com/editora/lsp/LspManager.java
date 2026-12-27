package com.editora.lsp;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.application.Platform;

import com.editora.completion.CompletionResult;
import com.editora.config.Settings;
import com.editora.editops.HtmlLinks;
import com.editora.fold.FoldRegions;
import com.editora.i18n.Messages;
import com.editora.install.JarSignatures;
import com.editora.install.JvmServerCommand;
import com.editora.install.MavenServerInstall;
import com.editora.install.NpmServerBins;
import com.editora.install.TypeScriptServerInstall;
import com.editora.io.PathKeys;
import com.editora.lsp.WorkspaceEditDrafts.EditBasis;
import com.editora.perf.AfterFirstPaint;
import com.editora.perf.BlockingSites;
import com.editora.process.BlockingTasks;
import com.editora.process.ExecTargets;
import com.editora.process.ProcessRunner;
import com.editora.process.TargetCache;
import com.editora.text.ColorSwatch;
import com.editora.text.HtmlElements;
import com.editora.text.LanguageRegistry;
import com.editora.text.LspDiagnostic;
import com.editora.text.LspTextEdit;
import com.editora.text.OccurrenceSpan;
import com.editora.text.SemanticToken;
import com.editora.text.TemplateMask;
import com.editora.vfs.Vfs;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import org.eclipse.lsp4j.CallHierarchyItem;
import org.eclipse.lsp4j.CodeAction;
import org.eclipse.lsp4j.Command;
import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.SignatureHelp;
import org.eclipse.lsp4j.TextDocumentIdentifier;
import org.eclipse.lsp4j.TypeHierarchyItem;
import org.eclipse.lsp4j.WorkspaceEdit;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.jspecify.annotations.Nullable;

/**
 * UI-facing facade over the LSP layer (mirrors {@code MermaidService}): owns one
 * {@link LanguageServerSession} per workspace root, routes document open/change/save/close from the
 * editor, runs requests (completion/hover/definition/references), and pushes mapped diagnostics back on
 * the JavaFX thread. The controller supplies the workspace root (it knows the active project) and a
 * diagnostics callback. All public methods are safe to call from the FX thread; server I/O happens on
 * LSP4J's threads and results are marshaled via {@link Platform#runLater}.
 */
public final class LspManager {

    /**
     * What the name of a diff revision's temporary document carries ({@code Foo__editora_revision_1a2b3c4d.java}): a
     * document lent for a question, never a file, whose diagnostics are nobody's (see {@code ui/RevisionDocument}).
     */
    public static final String REVISION_DOCUMENT_MARK = "__editora_revision";

    /** Whether {@code file} names a diff revision's temporary document. */
    public static boolean isRevisionDocument(@Nullable Path file) {
        Path name = file == null ? null : file.getFileName();
        return name != null && name.toString().contains(REVISION_DOCUMENT_MARK);
    }

    private static final Logger LOG = Logger.getLogger(LspManager.class.getName());

    /**
     * A resolved navigation target (definition/reference): a file + 0-based line/character. For a definition
     * inside a JDK/dependency class — which jdtls reports under a {@code jdt://contents/...} URI, not a
     * {@code file:} one — {@code file} is null and {@code classFileUri} carries the URI; the coordinator
     * fetches its source via {@link #classFileContents} instead of opening a path (#665).
     */
    public record Target(
            @Nullable Path file,
            int line,
            int character,
            @Nullable String classFileUri) {
        public Target(Path file, int line, int character) {
            this(file, line, character, null);
        }
    }

    /** The scheme jdtls uses for class-file (JDK/dependency) contents — a URI no filesystem can open. */
    static final String JDT_SCHEME = "jdt://";

    final BiConsumer<Path, List<LspDiagnostic>> onDiagnostics;
    /** Server status: {@code accept(type, message)} (e.g. "ServiceReady"/"Ready"), posted to the FX thread. */
    private final BiConsumer<String, String> onStatus;
    /** Fired (on the FX thread) when a session died on its own — crash or failed handshake, never a
     *  deliberate dispose/shutdown — so the coordinator can clear its stale diagnostics and auto-restart
     *  it for the affected open buffers (#666). {@code accept(serverId, root)}. */
    private volatile BiConsumer<String, Path> onSessionCrashed = (id, root) -> {};

    /**
     * The {@link #sessionKey}s of servers that died on their own whose {@link #onSessionCrashed} report has not run
     * yet, each with how many reports are on their way. The report is a hop behind the death ({@code runLater}), and a
     * file opened in between forked the server again unasked: the report then found the file served and left it, so a
     * server the editor gave up on as crash-looping ran on (LspCoordinatorCommandsFxTest,
     * aSyncBetweenAServersDeathAndItsReportDoesNotForkItAgain).
     */
    private final Map<String, Integer> crashesUnreported = new ConcurrentHashMap<>();

    /**
     * Whether {@code serverId} on {@code root} died on its own and the coordinator has not heard yet: the report decides
     * whether it restarts, so nothing should start it again before that.
     */
    public boolean crashUnreported(String serverId, @Nullable Path root) {
        return root != null
                && !crashesUnreported.isEmpty()
                && crashesUnreported.containsKey(sessionKey(serverId, root));
    }

    /**
     * Told (FX thread) that a server wants data re-requested. {@code origin} identifies the asking session:
     * only its documents are affected, and {@link #servedBy} says which those are.
     */
    public interface RefreshHandler {
        void refreshRequested(String kind, Object origin);
    }

    private volatile RefreshHandler onRefreshRequested = (kind, origin) -> {};

    /** Definition, references, hierarchies and the other "where does this lead" requests. */
    private final LspNavigationRequests navigation = new LspNavigationRequests(this);

    /** Completion, signature help, highlights and hover. */
    final LspAssists assists = new LspAssists(this);

    /** Code actions, and every server edit on its way to the editor. */
    final LspCodeActions codeActions = new LspCodeActions(this);

    /** Document, range and on-type formatting. */
    private final LspFormatting formatting = new LspFormatting(this);

    /** Outlines, folding and selection ranges, colours and symbol search. */
    private final LspDocumentSymbols outline = new LspDocumentSymbols(this);

    /** Code lenses and inlay hints. */
    private final LspInlineHints inlineHints = new LspInlineHints(this);

    private final LspInlineValues inlineValues = new LspInlineValues(this);

    /** Semantic tokens and the per-document state their deltas need. */
    final SemanticTokenRequests semanticTokens = new SemanticTokenRequests(this);

    /** Symbol renames, and the edits a file or folder rename takes along. */
    private final LspRename renames = new LspRename(this);

    /** jdtls's own requests: generate, refactorings, paste imports and the rest. */
    private final JdtlsCommands jdtls = new JdtlsCommands(this);

    /** Java project builds through jdtls. */
    final JavaBuilds builds = new JavaBuilds(this);

    /** Organize Imports, per server. */
    private final LspOrganizeImports imports = new LspOrganizeImports(this);

    /** Published and pulled diagnostics, and the raw ones code actions send back. */
    private final LspDiagnostics diagnostics = new LspDiagnostics(this);

    /** Each open document's companion server, if it has one (see {@link LspCompanions}). */
    final LspCompanions companions = new LspCompanions();

    /** {@code workspace/diagnostic} pulls while Problems shows the whole project. */
    private final WorkspaceDiagnostics workspaceDiagnostics = new WorkspaceDiagnostics(diagnostics);

    /** Root watchers and remote scanners, and the file changes they forward to the servers. */
    private final LspFileWatching watching = new LspFileWatching(this);

    /** One unanswered request per document and kind; see {@link LatestRequests}. */
    final LatestRequests latest = new LatestRequests();

    private final ExecutorService detectExec = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "lsp-detect");
        t.setDaemon(true);
        return t;
    });

    // Server processes are forked here, off the FX thread (#407): a JVM/Node fork+exec + PATH scan + ledger write
    // would otherwise stall the UI on the first open of a language. A (small) daemon pool so several servers can
    // start concurrently rather than one blocking the next.
    private final ExecutorService startExec = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "lsp-start");
        t.setDaemon(true);
        return t;
    });

    /** Tasks handed to {@link #startExec} that have not finished (see {@link #startsIdleForTest}). */
    private final AtomicInteger startsRunning = new AtomicInteger();

    private void onStartExec(Runnable task) {
        startsRunning.incrementAndGet();
        try {
            startExec.execute(() -> {
                try {
                    task.run();
                } finally {
                    startsRunning.decrementAndGet();
                }
            });
        } catch (RuntimeException e) {
            startsRunning.decrementAndGet();
            throw e;
        }
    }

    /**
     * TEST SEAM — whether no server start is under way on this manager's start threads, so a test can tell that a
     * start which was going to happen has happened (QUAL-07, Pauta 6.2.0: tests wait on the thing, not a time).
     */
    public boolean startsIdleForTest() {
        return startsRunning.get() == 0;
    }

    /**
     * This window's sessions, and everything kept about each: one owner, whose operations are atomic, so no two maps
     * can disagree about a session ({@link SessionTable}).
     */
    private final SessionTable table = new SessionTable();

    /** Session key → session (read-only view of {@link #table}). */
    final Map<String, LanguageServerSession> sessionsByRoot = table.roots();

    /** Document key → the session an editor opened it on (read-only view of {@link #table}). */
    final Map<String, LanguageServerSession> sessionByDocUri = table.documents();

    /**
     * Multi-root: the session key of a root that joined another root's server as one more workspace folder →
     * that session (which {@link #sessionsByRoot} holds under its own first root's key, once). Lookups by
     * {@code (server, root)} go through {@link #sessionAt}; an entry whose session left {@link #sessionsByRoot} is
     * stale and dropped there. Read-only view of {@link #table}.
     */
    final Map<String, LanguageServerSession> folderAliases = table.aliases();

    /** Whether a new root may join a running server that takes workspace-folder changes ({@link MultiRootFolders}). */
    private volatile boolean multiRootFolders = MultiRootFolders.enabledByDefault();

    /** Turns multi-root sessions on or off for roots opened from now on (tests; the kill switch is a property). */
    void setMultiRootFolders(boolean on) {
        multiRootFolders = on;
    }

    /** The session serving {@code key}'s root: its own, or the one it joined as a workspace folder; else null. */
    private @Nullable LanguageServerSession sessionAt(String key) {
        return table.sessionAt(key);
    }

    /**
     * The running session of this window that {@code root} would join as one more workspace folder instead of
     * starting a server of its own, or null: multi-root on, a server that may ({@link MultiRootFolders#eligible}),
     * both roots on this machine and neither the loose-files root, the session initialised and taking
     * workspace-folder changes — or still starting a server that took them last time. A Python root nested in one of
     * its roots, or around one, does not join it ({@link MultiRootFolders#mayShare}). A server that runs the
     * folder's build ({@link UntrustedBuilds#gated}) joins only a session started trusted, from a trusted root, so
     * no root's trust check is skipped. Cheap: a scan of this window's sessions; FX thread.
     */
    private @Nullable LanguageServerSession joinableSession(String serverId, Path root) {
        if (!multiRootFolders
                || !MultiRootFolders.eligible(serverId)
                || !ExecTargets.runsHere(root)
                || isLooseRoot(root)) {
            return null;
        }
        boolean gated = UntrustedBuilds.gated(serverId);
        if (gated && !folderTrust.test(root)) {
            return null;
        }
        String prefix = sessionKeyPrefix(serverId);
        for (Map.Entry<String, LanguageServerSession> e : sessionsByRoot.entrySet()) {
            LanguageServerSession s = e.getValue();
            if (!e.getKey().startsWith(prefix)
                    || s.isDisposed()
                    || !ExecTargets.runsHere(s.root())
                    || isLooseRoot(s.root())
                    // the root it started on counts even while it is out of the workspace: it comes back to it
                    || !MultiRootFolders.mayShare(serverId, List.of(s.root()), root)
                    || !MultiRootFolders.mayShare(serverId, s.folderRoots(), root)) {
                continue;
            }
            boolean takesFolders = s.isInitialized()
                    ? s.supportsWorkspaceFolderChanges() && (!gated || s.startedTrusted())
                    : !gated && LanguageServerSession.knownMultiRoot(serverId, s.specCommand());
            if (takesFolders) {
                return s;
            }
        }
        return null;
    }

    private boolean isLooseRoot(Path root) {
        Path loose = looseRoot;
        return loose != null && root.toAbsolutePath().normalize().equals(loose);
    }

    /**
     * Joins {@code root} to {@code session} as one more workspace folder: the server is told
     * ({@code didChangeWorkspaceFolders}), the root gets its file watcher, and a Python root its own interpreter
     * (found off the FX thread; Pyright asks for it per folder).
     */
    private void joinFolder(String key, LanguageServerSession session, Path root) {
        table.join(key, session);
        session.addWorkspaceFolder(root);
        String serverId = session.serverId();
        BlockingTasks.named("lsp-root-watcher").execute(() -> {
            watching.ensureRootWatcher(root, serverId);
            if (PYTHON_SERVER_ID.equals(serverId) && !session.isDisposed()) {
                session.setFolderPythonPath(root, resolvePythonPath(root));
            }
        });
    }

    /**
     * The local servers of every manager in this process, by session key: each window's, and the headless one an ADE
     * agent session's folder services hold ({@code com.editora.project}). A second manager on a root joins the
     * server already running for it instead of starting another: for jdtls that saved another 1.5 GB and a cold
     * import, and since ADE M2 (decision 1, 2026-12-08) every local server is shared the same way, so a window and
     * an agent session on one folder run one pyright or gopls, and two windows on a Spring Boot project run one
     * Spring Boot server, whose live notes go to each window that has the file open (review L8). Tests get a
     * registry of their own ({@link
     * #setSessionStarterForTest}), so no test joins another's server unless it asks to.
     */
    private static final Map<String, LanguageServerSession> SHARED_SERVERS = new ConcurrentHashMap<>();

    /**
     * Whether a server started for {@code root} is shared with the other managers on it ({@link #SHARED_SERVERS}):
     * every server whose tools run on this machine. A remote or container root's server belongs to its window, whose
     * connection it runs over.
     */
    static boolean shareable(Path root) {
        return ExecTargets.runsHere(root);
    }

    /** Every window's manager, so an install can stop a server in all of them. */
    private static final Set<LspManager> MANAGERS =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    /** Servers whose install is being replaced: no window starts one until it is done. */
    private static final Set<String> HELD_FOR_INSTALL = ConcurrentHashMap.newKeySet();

    /** Stops {@code serverId} in every window and holds new starts until {@link #releaseAfterInstall}. FX thread. */
    public static void holdForInstall(String serverId) {
        HELD_FOR_INSTALL.add(serverId);
        List<LspManager> all;
        synchronized (MANAGERS) {
            all = List.copyOf(MANAGERS);
        }
        all.forEach(m -> {
            m.shutdownServer(serverId);
            m.onInstallHold.accept(serverId, true);
        });
    }

    /** Whether an install holds {@code serverId} stopped in every window right now. */
    public static boolean isHeldForInstall(String serverId) {
        return HELD_FOR_INSTALL.contains(serverId);
    }

    /**
     * Lets {@code serverId} start again after its install, and tells every window, whose documents on it were left
     * with no server: only the window that ran the install re-applied its tool support.
     */
    public static void releaseAfterInstall(String serverId) {
        HELD_FOR_INSTALL.remove(serverId);
        List<LspManager> all;
        synchronized (MANAGERS) {
            all = List.copyOf(MANAGERS);
        }
        all.forEach(m -> m.onInstallHold.accept(serverId, false));
    }

    /** Every manager not closed yet, so a test run can close the ones its tests left open. */
    static List<LspManager> openManagersForTest() {
        synchronized (MANAGERS) {
            return List.copyOf(MANAGERS);
        }
    }

    private volatile Map<String, LanguageServerSession> sharedServers = SHARED_SERVERS;

    /** Whether this window has the focus: a question a shared server asks goes to the focused window. */
    volatile BooleanSupplier windowFocused = () -> false;

    public void setWindowFocused(BooleanSupplier focused) {
        windowFocused = focused == null ? () -> false : focused;
    }

    /** Told (on the FX thread) when another window restarted a server this window shared: its documents reopen. */
    private volatile BiConsumer<String, Path> onSharedServerEnded = (serverId, root) -> {};

    public void setOnSharedServerEnded(BiConsumer<String, Path> handler) {
        onSharedServerEnded = handler == null ? (serverId, root) -> {} : handler;
    }

    /**
     * Told (on the FX thread) of the files this manager's own watchers saw change outside Editora, after the servers
     * were: a pom fixed by a git pull re-imports a failed project as a save does (fourteenth check CJ8).
     */
    volatile Consumer<List<WatchedFile>> onWatchedFiles = changes -> {};

    public void setOnWatchedFiles(Consumer<List<WatchedFile>> handler) {
        onWatchedFiles = handler == null ? changes -> {} : handler;
    }

    /** Told (on the FX thread) when an install stops a server in every window ({@code true}) and when it is done. */
    private volatile BiConsumer<String, Boolean> onInstallHold = (serverId, held) -> {};

    public void setOnInstallHold(BiConsumer<String, Boolean> handler) {
        onInstallHold = handler == null ? (serverId, held) -> {} : handler;
    }

    /** Lets {@code other} share this manager's servers, as two windows do (tests only). */
    void shareServersForTest(LspManager other) {
        other.sharedServers = sharedServers;
        other.slotsOverride = slotsOverride;
    }

    private volatile boolean enabled;
    /** Set by {@link #close()}: the owning window is gone, so nothing may start a server here again. */
    private volatile boolean closed;
    /** Mirrors {@code Settings.lspOnTypeFormatting} into jdtls's {@code java.format.onType.enabled}. */
    private volatile boolean javaOnTypeFormatting;
    /** Settings' Default JDK ("" = none): jdtls's default runtime and the JDK it may itself run on. */
    private volatile String javaDefaultJdk = "";
    /** Root → bash-language-server's {@code bashIde} settings there (null = its defaults until the coordinator sets them). */
    private volatile java.util.function.@Nullable Function<Path, BashIdeConfig> bashIde;

    /** Whether the TypeScript server may fetch type definitions from npm (Settings; off by default). */
    private volatile boolean typeScriptTypeAcquisition;

    /** The user's Node.js setting ("" = automatic), whose bin folder goes first on the TypeScript server's PATH. */
    private volatile String nodePathSetting = "";

    /** The TypeScript server's javascript/typescript settings ({@link TypeScriptServer#settings}). */
    private volatile Map<String, Object> typeScriptSettings = TypeScriptServer.settings(false, false);

    /** Open documents' indentation by wire URI, answered to the TypeScript server's formattingOptions question. */
    private final Map<String, FormattingIndent> documentIndents = new ConcurrentHashMap<>();

    /**
     * The one root every loose JavaScript/TypeScript file (no project, no tsconfig/jsconfig/package.json/.git
     * above it) shares, so ten scripts in ten folders run one server instead of ten. A folder
     * of Editora's own that holds none of them: the server then gives each file an inferred project of its own.
     * Every XML file outside the open project shares it too, markers or not: lemminx keeps no project model
     * ({@link XmlServer#sharedRoot}). Null until the coordinator sets it.
     */
    private volatile @Nullable Path looseRoot;

    /**
     * tsserver's heap limit in MiB (Settings; 0 = Node's default), sent as {@code maxTsServerMemory}. Above Node's
     * default a local TypeScript server on a large project counts as heavy, by its heap
     * ({@link LspSlots#heavyWhenRaised}, {@link LspSlots#LARGE_TYPESCRIPT_FILES}).
     */
    private volatile int typeScriptMaxMemory;

    /** Sets what the TypeScript server is started with; a change restarts the running ones. */
    public void setTypeScriptStart(boolean typeAcquisition, String nodePath) {
        setTypeScriptStart(typeAcquisition, nodePath, typeScriptMaxMemory);
    }

    /** As {@link #setTypeScriptStart(boolean, String)}, with tsserver's heap limit in MiB (0 = Node's default). */
    public void setTypeScriptStart(boolean typeAcquisition, String nodePath, int maxMemoryMib) {
        String node = nodePath == null ? "" : nodePath.strip();
        int memory = TypeScriptServer.maxMemory(maxMemoryMib);
        boolean changed = typeAcquisition != typeScriptTypeAcquisition
                || !node.equals(nodePathSetting)
                || memory != typeScriptMaxMemory;
        typeScriptTypeAcquisition = typeAcquisition;
        nodePathSetting = node;
        typeScriptMaxMemory = memory;
        if (changed) {
            availableCache.clear(); // an npm server's program may be in (or gone with) that Node.js's folder (A203)
            shutdownServer(TypeScriptServer.SERVER_ID);
        }
    }

    /** Sets the TypeScript server's inlay-hint and code-lens settings, pushed to the running ones. */
    public void setTypeScriptSettings(boolean inlayHints, boolean codeLens) {
        Map<String, Object> settings = TypeScriptServer.settings(inlayHints, codeLens);
        typeScriptSettings = settings;
        String prefix = sessionKeyPrefix(TypeScriptServer.SERVER_ID);
        sessionsByRoot.forEach((key, session) -> {
            if (key.startsWith(prefix)) {
                session.setTypeScriptSettings(settings);
            }
        });
    }

    /** Records {@code file}'s indentation, for the server's formatting of quick fixes (call before opening it). */
    public void setDocumentIndent(Path file, FormattingIndent indent) {
        if (file != null && indent != null) {
            documentIndents.put(uri(file), indent);
        }
    }

    /** The indentation recorded for {@code file} (see {@link #setDocumentIndent}), or null when none is. */
    public @Nullable FormattingIndent documentIndent(Path file) {
        return documentIndents.get(uri(file));
    }

    /** Sets the shared root of loose JavaScript/TypeScript files (see {@link #looseRoot}). */
    public void setLooseRoot(@Nullable Path root) {
        Path next = root == null ? null : root.toAbsolutePath().normalize();
        wantedLooseRoot = next;
        if (next == null || next.equals(looseRoot) || MADE_LOOSE_ROOTS.contains(next) || !onFxThread()) {
            if (next != null && !next.equals(looseRoot) && !makeLooseRoot(next)) {
                next = null;
            }
            looseRoot = next;
            return;
        }
        // Not made yet (the launch's thread makes it; a failure there, or another config folder): made off the FX
        // thread (PERF-01, Pauta 6.2.0). Until it lands a loose file has no shared root.
        looseRoot = null;
        Path asked = next;
        Thread.ofVirtual().name("loose-root").start(() -> {
            boolean made = makeLooseRoot(asked);
            Platform.runLater(() -> {
                if (made && asked.equals(wantedLooseRoot)) {
                    looseRoot = asked;
                }
            });
        });
    }

    /** The loose root last asked for, so a make that lands late applies only if it is still the one wanted. */
    private volatile @Nullable Path wantedLooseRoot;

    private static boolean onFxThread() {
        try {
            return Platform.isFxApplicationThread();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** The loose-files roots made in this run: each window's manager sets the same one. */
    private static final Set<Path> MADE_LOOSE_ROOTS = ConcurrentHashMap.newKeySet();

    /**
     * Makes the loose-files root {@code root} (absolute, normalized) unless this run already did. Made before any
     * session starts, not at the first start: a session key names a folder with a trailing slash only once it
     * exists, so a root created after its first key was taken would get a second session. The launch makes it on
     * its config-prefetch thread, so a window's set-up on the FX thread finds it made.
     */
    public static boolean makeLooseRoot(Path root) {
        if (MADE_LOOSE_ROOTS.contains(root)) {
            return true;
        }
        BlockingSites.enter("LspManager.makeLooseRoot");
        try {
            Files.createDirectories(root);
            MADE_LOOSE_ROOTS.add(root);
            return true;
        } catch (IOException e) {
            LOG.log(Level.FINE, "Could not create the loose-files root " + root, e);
            return false;
        }
    }

    /** The shared root of loose JavaScript/TypeScript files, or null. */
    public @Nullable Path looseRoot() {
        return looseRoot;
    }

    /** The config dir whose own TypeScript (TypeScriptServerInstall) the TypeScript and Astro servers prefer. */
    private volatile @Nullable Path ownTypeScriptConfigDir;

    /** Sets the config dir Editora's own TypeScript is installed under; null: none. */
    public void setOwnTypeScriptConfigDir(@Nullable Path configDir) {
        ownTypeScriptConfigDir = configDir;
    }
    /** jdtls {@code initializationOptions.bundles} — the java-debug plugin jar(s) that enable debugging.
     *  Applied only to the java server, at {@code initialize}; empty = no debug bundle. */
    private volatile List<String> debugBundles = List.of();
    /** serverId → resolved command (blank-substituted to the default). */
    private final Map<String, String> commands = new ConcurrentHashMap<>();
    /** serverId → last availability probe (invalidated when that server's command changes). */
    private final Map<String, Boolean> availableCache = new ConcurrentHashMap<>();
    /** Base dir for jdtls's per-project {@code -data} workspaces (see {@link #setJdtlsWorkspaceBase}). */
    private volatile @Nullable Path jdtlsWorkspaceBase;

    public LspManager(BiConsumer<Path, List<LspDiagnostic>> onDiagnostics, BiConsumer<String, String> onStatus) {
        MANAGERS.add(this);
        XmlServerSettings.listen(catalogLearned);
        this.onDiagnostics = onDiagnostics == null ? (p, d) -> {} : onDiagnostics;
        this.onStatus = onStatus == null ? (t, m) -> {} : onStatus;
        // The augmented PATH (a login shell, to recover nvm/fnm/asdf dirs) is warmed by configure(): at once
        // when LSP is on, since server detection and the FX-thread session start both read it; otherwise
        // after the first painted frame, for Run/Build/Debug, so a launch with LSP off spawns no shell
        // while the user's file is still loading.
    }

    public void setOnRefreshRequested(RefreshHandler handler) {
        onRefreshRequested = handler == null ? (kind, origin) -> {} : handler;
    }

    /** Whether {@code file} is open on the session a {@link RefreshHandler} was given as {@code origin}. */
    public boolean servedBy(Path file, Object origin) {
        return origin != null && file != null && servable(file) && sessionFor(file) == origin;
    }

    /** Pure: whether a server status announces that the server is ready (jdtls: {@code ServiceReady}). */
    static boolean announcesReady(String statusType) {
        return statusType != null && statusType.toLowerCase(Locale.ROOT).contains("ready");
    }

    /**
     * Drops what is known about {@code file}'s unanswered requests and cached results, so the next request
     * of each kind is really sent. For when the server said its answers changed without the document
     * changing (a refresh request, a capability change, the end of indexing): an answer already on its way
     * may predate that.
     */
    public void invalidateRequests(Path file) {
        if (file != null && servable(file)) {
            String uri = uri(file);
            // Only what a server can ask to have refreshed. A signature-help or highlight request answers
            // the caret, not the server's changed state, and its caller is still waiting for it.
            for (String kind : REFRESHABLE_KINDS) {
                latest.cancel(uri, kind);
            }
            semanticTokens.wholeDocumentTokens.remove(uri);
        }
    }

    private static final List<String> REFRESHABLE_KINDS =
            List.of("diagnostic", "documentSymbol", "foldingRange", "inlayHint", "semanticTokens");

    /**
     * As {@link #invalidateRequests(Path)}, for one {@code workspace/…/refresh} kind only ({@code diagnostics},
     * {@code semanticTokens}, {@code inlayHints}, {@code foldingRanges}; {@code codeLenses} has nothing cached). Only
     * that kind is asked again, so cancelling the others dropped their answers until the next edit.
     */
    public void invalidateRequests(Path file, String refreshKind) {
        String kind = switch (refreshKind) {
            case "diagnostics" -> "diagnostic";
            case "semanticTokens" -> "semanticTokens";
            case "inlayHints" -> "inlayHint";
            case "foldingRanges" -> "foldingRange";
            default -> null;
        };
        if (kind != null && file != null && servable(file)) {
            String uri = uri(file);
            latest.cancel(uri, kind);
            if (kind.equals("semanticTokens")) {
                semanticTokens.wholeDocumentTokens.remove(uri);
            }
        }
    }

    /** Unanswered deduplicated requests — package-private for the bounded-traffic test. */
    int latestRequestsInFlight() {
        return latest.inFlight();
    }

    /** Updates the feature flag + each server's command ({@code serverId → command}); a changed command
     *  invalidates that server's cached probe. */
    public void configure(boolean enabled, Map<String, String> serverCommands) {
        if (closed) {
            return; // a late settings apply for a window that has closed must not re-enable its servers
        }
        if (serverCommands != null) {
            serverCommands.forEach(this::putCommand);
        }
        this.enabled = enabled;
        if (enabled) {
            ProcessRunner.warmAugmentedPathAsync(); // before the first session start reads it on FX
        } else {
            watching.closeRootWatchers(); // no server to tell: a folder watcher left running held an inotify instance
            pythonLibraries.closeAll();
            shutdownAll();
            AfterFirstPaint.run(ProcessRunner::warmAugmentedPathAsync);
        }
    }

    /**
     * The JDK jdtls makes its default ({@link JavaRuntimes#preferredHomeHere}): {@code setting} (the Default JDK),
     * else PATH's java, else {@code JAVA_HOME}, each only when it is a JDK; null for {@code setting} null (a remote
     * or non-Java server). Scans PATH: off the FX thread.
     */
    static @Nullable String javaPreferredHome(@Nullable String setting) {
        return setting == null ? null : JavaRuntimes.preferredHomeHere(setting);
    }

    /**
     * The Java version jdtls builds {@code file}'s folder for when it has no build file: its default runtime's
     * ({@code JavaSE-25} → 25); null when no local Java server serves it or none is known.
     */
    public @Nullable Integer javaDefaultMajor(Path file) {
        LanguageServerSession s = file == null ? null : javaSessionFor(file);
        return s == null ? null : JavaRuntimes.defaultMajor(s.javaRuntimes());
    }

    /** Counts {@link #setJavaDefaultJdk} changes: only the latest one's JDK list reaches the servers (L13). */
    private final AtomicLong javaDefaultJdkGeneration = new AtomicLong();

    /** TEST SEAM: finds the JDK list for a Default JDK in place of the disk scan (null: the scan). */
    private volatile @Nullable Function<String, List<Map<String, Object>>> javaRuntimesForTest;

    void setJavaRuntimesForTest(@Nullable Function<String, List<Map<String, Object>>> discover) {
        javaRuntimesForTest = discover;
    }

    /**
     * The JDK the user chose in Settings (Build Tools ▸ Default JDK, "" for none). A Java server marks it as its
     * default runtime (else PATH's java, {@link #javaPreferredHome}) and runs Gradle on it; one started after this
     * also runs on it itself when the launcher's own Java is older than jdtls needs. A running local server is
     * sent the new default at once, so what it builds and the JDK sources it shows
     * follow the program's JDK; only the JDK it runs on itself waits for a restart.
     */
    public void setJavaDefaultJdk(@Nullable String home) {
        String next = home == null ? "" : home;
        boolean changed = !next.equals(javaDefaultJdk);
        javaDefaultJdk = next;
        if (changed) {
            String prefix = sessionKeyPrefix(LspServerRegistry.JAVA_SERVER_ID);
            List<LanguageServerSession> running = sessionsByRoot.entrySet().stream()
                    .filter(e -> e.getKey().startsWith(prefix))
                    .map(Map.Entry::getValue)
                    .filter(session -> ExecTargets.runsHere(session.root()))
                    .toList();
            long generation = javaDefaultJdkGeneration.incrementAndGet();
            if (!running.isEmpty()) {
                Function<String, List<Map<String, Object>>> discover = javaRuntimesForTest;
                onStartExec(() -> {
                    List<Map<String, Object>> runtimes = discover != null
                            ? discover.apply(next)
                            : JavaRuntimes.runtimes(JavaRuntimes.discover(), javaPreferredHome(next), true);
                    // Two quick changes run side by side: the older one finishing last set the JDK the user had
                    // already changed (LSP/DAP review 2026-12-06, L13). Checked and applied as one step.
                    synchronized (javaDefaultJdkGeneration) {
                        if (generation == javaDefaultJdkGeneration.get()) {
                            running.forEach(session -> session.setJavaRuntimes(runtimes));
                        }
                    }
                });
            }
        }
    }

    /** The clean-ups jdtls's {@code java/cleanup} runs ({@code java.cleanup.actions}); every Java session gets them. */
    private volatile List<String> javaCleanups = List.of();

    /** The types jdtls never offers or imports (Settings → Java); every Java session gets them. */
    private volatile List<String> javaFilteredTypes = LspServerSettings.FILTERED_TYPES;

    public void setJavaFilteredTypes(List<String> types) {
        javaFilteredTypes = types == null ? List.of() : List.copyOf(types);
        for (LanguageServerSession session : sessionsByRoot.values()) {
            if (LspServerRegistry.JAVA_SERVER_ID.equals(session.serverId())) {
                session.setJavaFilteredTypes(javaFilteredTypes);
            }
        }
    }

    /**
     * Forgets the last error the session on {@code root} logged: what an import that starts again or succeeded says
     * next is its own.
     */
    public void forgetServerError(@Nullable String serverId, @Nullable Path root) {
        LanguageServerSession s = root == null ? null : sessionAt(sessionKey(String.valueOf(serverId), root));
        if (s != null) {
            s.forgetLastErrorLog();
        }
    }

    /**
     * What jdtls's import on {@code root} threw before it said it is ready ("artifactId can neither be null…"): its
     * files then have no project, under a ready line. Null when it threw nothing.
     */
    public @Nullable String startupError(@Nullable String serverId, @Nullable Path root) {
        LanguageServerSession s = root == null ? null : sessionAt(sessionKey(String.valueOf(serverId), root));
        return s == null ? null : s.startupError();
    }

    /** As {@link #lastServerError(String)}, from the session on {@code root} only. */
    public @Nullable String lastServerError(@Nullable String serverId, @Nullable Path root) {
        if (root == null) {
            return lastServerError(serverId);
        }
        LanguageServerSession s = sessionAt(sessionKey(String.valueOf(serverId), root));
        return s == null ? null : s.lastErrorLog();
    }

    /** How many errors {@code file}'s server has logged so far: a mark for {@link #errorLoggedSince}. */
    public long loggedErrorCount(Path file) {
        LanguageServerSession s = sessionFor(file);
        return s == null ? 0 : s.loggedErrorCount();
    }

    /**
     * The first line of the last error {@code file}'s server logged after {@code mark} ({@link #loggedErrorCount}),
     * or null when it logged none since: why a request it answered with nothing failed.
     */
    public @Nullable String errorLoggedSince(Path file, long mark) {
        LanguageServerSession s = sessionFor(file);
        return s == null || s.loggedErrorCount() <= mark ? null : s.lastLoggedError();
    }

    /**
     * The last error {@code serverId}'s servers logged (its first line), or null: what a failed import was really
     * about, which jdtls says only in its log.
     */
    public @Nullable String lastServerError(@Nullable String serverId) {
        for (LanguageServerSession s : sessionsByRoot.values()) {
            if (s.serverId().equals(serverId) && s.lastErrorLog() != null) {
                return s.lastErrorLog();
            }
        }
        return null;
    }

    /** {@link #setJavaFilteredTypes}'s list, which library results of symbol searches honour too (EN2). */
    public List<String> javaFilteredTypes() {
        return javaFilteredTypes;
    }

    public void setJavaCleanups(List<String> cleanups) {
        javaCleanups = JavaCleanups.known(cleanups);
        for (LanguageServerSession session : sessionsByRoot.values()) {
            if (LspServerRegistry.JAVA_SERVER_ID.equals(session.serverId())) {
                session.setJavaCleanups(javaCleanups);
            }
        }
    }

    /**
     * Runs the chosen clean-ups on {@code file} ({@code java/cleanup}) and applies the edit; {@code cb} on the FX
     * thread with whether the text changed. Nothing to run, or no Java server, is {@link OrganizeOutcome#UNCHANGED}
     * / {@link OrganizeOutcome#FAILED}.
     */
    public void cleanUpJava(Path file, Consumer<OrganizeOutcome> cb) {
        LanguageServerSession s = javaSessionFor(file);
        if (s == null || file == null || sessionFor(file) != s) {
            Platform.runLater(() -> cb.accept(OrganizeOutcome.FAILED));
            return;
        }
        if (javaCleanups.isEmpty()) {
            Platform.runLater(() -> cb.accept(OrganizeOutcome.UNCHANGED));
            return;
        }
        EditBasis expected = WorkspaceEditDrafts.editBasis(s);
        s.rawRequest("java/cleanup", new TextDocumentIdentifier(serverUri(file)))
                .orTimeout(30, TimeUnit.SECONDS)
                .whenComplete((r, e) -> {
                    WorkspaceEdit edit = e != null ? null : JdtlsCommands.asWorkspaceEdit(r);
                    Platform.runLater(() -> {
                        if (e != null) {
                            cb.accept(OrganizeOutcome.FAILED);
                        } else if (edit == null || !LspOrganizeImports.changesText(edit)) {
                            cb.accept(OrganizeOutcome.UNCHANGED);
                        } else {
                            codeActions.applyWorkspaceEdit(
                                    edit,
                                    expected,
                                    ok -> cb.accept(ok ? OrganizeOutcome.ORGANIZED : OrganizeOutcome.FAILED));
                        }
                    });
                });
    }

    /** Whether jdtls downloads every dependency's sources when it imports a project (Settings → LSP). */
    private volatile boolean javaDownloadSources;

    /** Told (on the FX thread) of the libraries whose sources jdtls attached after their class files were read. */
    private volatile Consumer<Set<String>> onSourceInvalidated = roots -> {};

    public void setOnSourceInvalidated(Consumer<Set<String>> handler) {
        onSourceInvalidated = handler == null ? roots -> {} : handler;
    }

    /** Told (on the FX thread) of the projects, by name, whose Spring bean index changed ({@code spring/index/updated}). */
    private volatile Consumer<Set<String>> onSpringIndexUpdated = projects -> {};

    public void setOnSpringIndexUpdated(Consumer<Set<String>> handler) {
        onSpringIndexUpdated = handler == null ? projects -> {} : handler;
    }

    /**
     * Tells jdtls whether to download every dependency's sources at import ({@code java.maven.downloadSources},
     * {@code java.eclipse.downloadSources}): sent at {@code initialize} and pushed to running Java sessions, which
     * apply it at their next import or project update.
     */
    public void setJavaDownloadSources(boolean enabled) {
        javaDownloadSources = enabled;
        String prefix = sessionKeyPrefix(LspServerRegistry.JAVA_SERVER_ID);
        sessionsByRoot.forEach((key, session) -> {
            if (key.startsWith(prefix)) {
                session.setJavaDownloadSources(enabled);
            }
        });
    }

    /**
     * Tells jdtls whether to format as you type. jdtls registers its on-type formatting provider only while
     * {@code java.format.onType.enabled} is set, so this is sent at {@code initialize}, pushed after it, and
     * re-pushed to running Java sessions when the setting flips.
     */
    public void setJavaOnTypeFormatting(boolean enabled) {
        javaOnTypeFormatting = enabled;
        String prefix = sessionKeyPrefix(LspServerRegistry.JAVA_SERVER_ID);
        sessionsByRoot.forEach((key, session) -> {
            if (key.startsWith(prefix)) {
                session.setJavaOnTypeFormatting(enabled);
            }
        });
    }

    /**
     * Whether lemminx-maven may search Maven Central (search.maven.org) when completing pom.xml coordinates (Settings →
     * LSP; off = the local repository only). Each completion sends what was typed; nothing is downloaded up front.
     */
    private volatile boolean mavenCentralIndex;

    /**
     * Pushes the Settings → LSP "Search Maven Central" choice. It is sent at {@code
     * initialize}, so a running Maven server is shut down when the choice changes; the coordinator's gating
     * reopens the pom buffers on a server started with the new options.
     */
    public void setMavenCentralIndex(boolean enabled) {
        boolean changed = mavenCentralIndex != enabled;
        mavenCentralIndex = enabled;
        if (changed) {
            shutdownServer(LspServerRegistry.MAVEN_POM_SERVER_ID);
        }
    }

    /** See {@link LspDiagnostics#setHtmlMarkupChecks}. */
    public void setHtmlMarkupChecks(BooleanSupplier on) {
        diagnostics.setHtmlMarkupChecks(on);
    }

    /** A relative catalog's look changed its answer: every XML session is given its settings again. */
    private final Runnable catalogLearned = () -> {
        if (!closed) {
            setXmlSettings(this.xmlServerSettings);
        }
    };

    /** The XML servers' settings (Settings → LSP → XML); each session gets them for its own root. */
    private volatile XmlServerSettings xmlServerSettings = XmlServerSettings.defaults();

    /**
     * Sets the XML servers' (lemminx's) settings and hands every running XML and pom server its {@code xml} object,
     * which it gets pushed when that changed. Called on every settings apply and project reload, so
     * a folder trusted since is read again here: with "trusted" schema downloads, trusting a folder turns them on.
     */
    public void setXmlSettings(XmlServerSettings settings) {
        xmlServerSettings = settings == null ? XmlServerSettings.defaults() : settings;
        sessionsByRoot.forEach((key, session) -> {
            for (String id : List.of(XmlServerSettings.SERVER_ID, LspServerRegistry.MAVEN_POM_SERVER_ID)) {
                if (key.startsWith(sessionKeyPrefix(id))) {
                    session.setXmlSettings(xmlSectionFor(id, session.root()));
                }
            }
        });
    }

    /**
     * The {@code xml} object for {@code serverId} on {@code root}: the user's XML settings with that folder's trust,
     * and for the pom server lemminx-maven's own {@code maven} object, which a push must carry too (the extension
     * reads the pushed object whole).
     */
    Map<String, Object> xmlSectionFor(String serverId, Path root) {
        boolean local = ExecTargets.runsHere(root);
        // The loose-files root is a folder Editora made, not the user's: a relative grammar or catalog has nothing to
        // be relative to there, and resolved under it named that internal folder in a false error.
        Path base = root.equals(looseRoot) ? null : root;
        Map<String, Object> xml = new LinkedHashMap<>(xmlServerSettings.section(base, folderTrust.test(root), local));
        if (LspServerRegistry.MAVEN_POM_SERVER_ID.equals(serverId)) {
            xml.put(
                    "maven",
                    ServerInitOptions.mavenSection(
                            mavenCentralIndex, local ? ServerInitOptions.mavenRepoLocal() : null));
            // lemminx-maven says only in its log that a coordinate completion failed on its workspace (E21)
            xml.put("logs", Map.of("client", true));
        }
        return Map.copyOf(xml);
    }

    /** Root → the HTML server's settings there (Settings → LSP → HTML, a project's {@code html} object). */
    private volatile Function<Path, HtmlServerSettings> htmlSettings = root -> HtmlServerSettings.defaults();

    /**
     * Sets the HTML servers' settings, each server given those for its root; a running one gets them pushed when they
     * changed. Called on every settings apply and project reload.
     */
    public void setHtmlSettings(java.util.function.@Nullable Function<Path, HtmlServerSettings> forRoot) {
        htmlSettings = forRoot == null ? root -> HtmlServerSettings.defaults() : forRoot;
        String prefix = sessionKeyPrefix(HtmlServerSettings.SERVER_ID);
        sessionsByRoot.forEach((key, session) -> {
            if (key.startsWith(prefix)) {
                session.setHtmlSettings(htmlSettings.apply(session.root()));
            }
        });
    }

    /**
     * As {@link #setHtmlSettings(java.util.function.Function)}: the user's settings {@code user}, with the project's
     * {@code html} object ({@code projectHtml}) for servers on {@code projectRoot} (null = no project).
     */
    public void setHtmlSettings(
            Settings user, java.util.@Nullable Map<String, Object> projectHtml, @Nullable Path projectRoot) {
        HtmlServerSettings own = HtmlServerSettings.of(user);
        setHtmlSettings(HtmlServerSettings.perRoot(own.withProject(projectHtml), own, projectRoot));
    }

    /**
     * Sets bash-language-server's {@code bashIde} configuration: answered when a Bash server asks for it, and
     * pushed to the running ones when it changed (they re-read it and re-lint).
     */
    public void setBashIde(BashIdeConfig config) {
        setBashIde(root -> config);
    }

    /** As {@link #setBashIde(BashIdeConfig)}, each Bash server given the configuration for its root (A1). */
    public void setBashIde(Function<Path, BashIdeConfig> forRoot) {
        bashIde = forRoot;
        String prefix = sessionKeyPrefix("bash");
        sessionsByRoot.forEach((key, session) -> {
            if (key.startsWith(prefix)) {
                session.setBashIde(bashIdeFor(session.root()));
            }
        });
    }

    /**
     * The {@code bashIde} settings a Bash server at {@code root} is sent (null = never set). The shared root of
     * loose scripts reads nothing in the background: its scripts are wherever the user keeps them.
     */
    public @Nullable BashIdeConfig bashIdeFor(Path root) {
        var forRoot = bashIde;
        BashIdeConfig config = forRoot == null ? null : forRoot.apply(root);
        if (!root.toAbsolutePath().normalize().equals(looseRoot)) {
            return config;
        }
        return (config == null ? BashIdeConfig.defaults() : config).withBackgroundAnalysisMaxFiles(0);
    }

    /** The Python server's id, whose sessions are told which interpreter to analyse with. */
    static final String PYTHON_SERVER_ID = "python";

    /**
     * Root → the Python interpreter a Pyright session there should analyse with (an absolute executable, or
     * null to leave it to the server). Called off the FX thread (it looks at the file system and PATH).
     */
    private volatile Function<Path, @Nullable String> pythonInterpreterResolver = root -> null;

    /** Installs how a Python session's interpreter is found; {@code null} = the server's own. */
    public void setPythonInterpreterResolver(Function<Path, @Nullable String> resolver) {
        pythonInterpreterResolver = resolver == null ? root -> null : resolver;
    }

    private @Nullable String resolvePythonPath(Path root) {
        try {
            return pythonInterpreterResolver.apply(root);
        } catch (RuntimeException e) {
            LOG.log(Level.FINE, "Python interpreter resolution failed for " + root, e);
            return null;
        }
    }

    /** The library folders of each local Python session's environment, watched for installs. */
    private final PythonLibraryWatchers pythonLibraries = new PythonLibraryWatchers();

    /** How many library folders are watched for {@code session} (tests). */
    int pythonLibraryWatchesForTest(LanguageServerSession session) {
        return pythonLibraries.watchedFor(session);
    }

    /** Runs on the FX thread when an environment was created or deleted under a server's root. */
    private volatile Runnable onPythonEnvironmentChanged = () -> {};

    /**
     * Installs what runs (FX thread) when a watched change creates or removes a Python environment: the window
     * re-resolves its interpreter, re-tells its servers ({@link #refreshPythonInterpreters}) and its status item.
     */
    public void setOnPythonEnvironmentChanged(Runnable handler) {
        onPythonEnvironmentChanged = handler == null ? () -> {} : handler;
    }

    /**
     * An environment folder appeared or went: told now and twice more, since {@code python -m venv} writes the
     * folder first and its {@code pyvenv.cfg} and interpreter a moment later, inside a folder no watcher reports.
     */
    void pythonEnvironmentChanged() {
        Platform.runLater(() -> onPythonEnvironmentChanged.run());
        Thread.ofVirtual().name("lsp-python-environment").start(() -> {
            for (long wait : new long[] {2_000, 4_000}) {
                try {
                    Thread.sleep(wait);
                } catch (InterruptedException e) {
                    return;
                }
                if (closed) {
                    return;
                }
                Platform.runLater(() -> {
                    if (!closed) {
                        onPythonEnvironmentChanged.run();
                    }
                });
            }
        });
    }

    /**
     * Re-resolves every running Python session's interpreter off the FX thread — the project's pick changed, or an
     * environment was created or deleted ({@link #setOnPythonEnvironmentChanged}); a session whose answer changed is
     * pushed the new {@code python.pythonPath} and has its library folders watched again.
     */
    public void refreshPythonInterpreters() {
        List<LanguageServerSession> python = new ArrayList<>();
        for (LanguageServerSession s : sessionsByRoot.values()) {
            if (PYTHON_SERVER_ID.equals(s.serverId())) {
                python.add(s);
            }
        }
        if (python.isEmpty()) {
            return;
        }
        Thread.ofVirtual().name("lsp-python-interpreter").start(() -> {
            for (LanguageServerSession s : python) {
                if (!s.isDisposed()) {
                    s.setPythonPath(resolvePythonPath(s.root()));
                    pythonLibraries.update(s);
                    Path first = s.root().toAbsolutePath().normalize();
                    for (Path folder : s.folderRoots()) {
                        if (!folder.toAbsolutePath().normalize().equals(first)) {
                            s.setFolderPythonPath(folder, resolvePythonPath(folder)); // a joined root's own
                        }
                    }
                }
            }
        });
    }

    /** Re-reads shell files changed on disk for the Bash server, which has no watched-files support (B7). */
    final BashReanalysis bashReanalysis = new BashReanalysis(Platform::runLater);

    /** See {@link LspFileWatching#scannedRemoteRoots}. */
    Set<Path> scannedRemoteRoots() {
        return watching.scannedRemoteRoots();
    }

    /** See {@link LspFileWatching#watchesModelFile}. */
    public boolean watchesModelFile(Path file) {
        return watching.watchesModelFile(file);
    }

    /** See {@link LspFileWatching#reportsChangesTo}. */
    public boolean reportsChangesTo(Path file) {
        return watching.reportsChangesTo(file);
    }

    /** What waits for build files to stay unchanged before jdtls updates their projects (tests run it themselves). */
    void setBuildSettleSchedulerForTest(BiConsumer<Long, Runnable> scheduler) {
        watching.setBuildSettleSchedulerForTest(scheduler);
    }

    /** See {@link LspFileWatching#watchedRoots}. */
    Set<Path> watchedRoots() {
        return watching.watchedRoots();
    }

    /**
     * The workspace root of the session serving {@code file}, or null when none does: on a server that serves
     * several roots (multi-root), the workspace folder that holds the file.
     */
    public @Nullable Path sessionRoot(Path file) {
        LanguageServerSession s = sessionFor(file);
        if (s == null) {
            return null;
        }
        if (s.folderCount() == 1) {
            return s.root();
        }
        Path folder = s.folderHolding(file);
        return folder == null ? s.root() : folder;
    }

    /**
     * The workspace root of the jdtls session {@code file} belongs to: its own, else the deepest whose root holds
     * it, as for a {@code build.gradle} no Java server edits. Null when no jdtls serves its folder.
     */
    public @Nullable Path javaSessionRoot(@Nullable Path file) {
        LanguageServerSession s = javaSessionFor(file);
        return s == null ? null : s.root();
    }

    /** The interpreter a local Python session was given ({@code null} = none, or no such session). */
    public @Nullable String pythonPathFor(Path file) {
        LanguageServerSession s = sessionFor(file);
        return s == null ? null : s.pythonPathFor(file); // a joined folder's own (multi-root)
    }

    private void putCommand(String serverId, String command) {
        String def = LspServerRegistry.defaultCommandFor(serverId);
        String cmd = command == null || command.isBlank() ? def : command;
        String prev = commands.put(serverId, cmd);
        if (!cmd.equals(prev)) {
            synchronized (availableCache) {
                probeGeneration.incrementAndGet(); // a probe of the old command already running is not kept (L5)
                availableCache.remove(serverId); // command changed → re-probe on next detect
            }
            if (prev != null) {
                // …and the session running the OLD command must go. The session key is (serverId, root) — the
                // command isn't part of it — so without this the stale session is handed straight back:
                // isManaged() stays true so the buffer is never re-opened, the new command never runs, and the
                // old process leaks. Meanwhile the Settings row re-probes the new command and turns green, so
                // it looks like it applied. Not under a debug session running inside it: that waits (M1).
                stopUnlessDebugged(serverId, null);
            }
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    /** Clears the cached per-server availability so the next {@link #detect} re-probes — used after an
     *  in-app install drops a server onto PATH / into the config dir without changing its command. */
    public void invalidateDetection() {
        detectionGeneration.incrementAndGet();
        synchronized (availableCache) {
            probeGeneration.incrementAndGet(); // a probe already running answers for the state before (L5)
            availableCache.clear();
        }
    }

    /**
     * Bumped by {@link #invalidateDetection} and by a changed command: a {@link #detect} probe started before keeps
     * its answer out of {@link #availableCache} (L5).
     */
    private final AtomicLong probeGeneration = new AtomicLong();

    /** Counts {@link #invalidateDetection} calls (an install ends with one): a server may now be fixed (B112). */
    private final AtomicLong detectionGeneration = new AtomicLong();

    /** See {@link #detectionGeneration}. */
    public long detectionGeneration() {
        return detectionGeneration.get();
    }

    /**
     * Base directory under which jdtls gets a dedicated per-project workspace (via {@code -data}). Without
     * this, jdtls falls back to a single shared default workspace that deadlocks on its {@code .lock} when
     * two project roots — or a leaked previous run — contend for it, so the server never finishes
     * {@code initialize} (loading bar spins forever, no completion). Injected once at startup.
     */
    public void setJdtlsWorkspaceBase(@Nullable Path base) {
        this.jdtlsWorkspaceBase = base;
    }

    /** Where Editora keeps a Lombok it downloaded ({@code <config>/plugins/lsp/lombok}); null: none is offered. */
    private volatile @Nullable Path lombokDir;

    /** Told, on the FX thread, of a Java root whose build declares Lombok when no Lombok jar can be found. */
    private volatile Consumer<Path> onLombokMissing = root -> {};

    public void setLombokDir(@Nullable Path dir) {
        this.lombokDir = dir;
    }

    public void setOnLombokMissing(Consumer<Path> handler) {
        this.onLombokMissing = handler == null ? root -> {} : handler;
    }

    /** Sets the java-debug plugin bundle jar(s) injected into the java server's {@code initialize} so
     *  jdtls can debug. Takes effect on the next java session start — call {@link #restartServer} after
     *  changing it to reload a running jdtls. */
    public void setDebugBundles(List<String> jars) {
        this.debugBundles = jars == null ? List.of() : List.copyOf(jars);
    }

    /**
     * Runs a server-side command ({@code workspace/executeCommand}) on {@code file}'s session — used by the
     * DAP layer to drive jdtls's debug commands. The result (or error) is delivered on the FX thread; a
     * 30 s timeout guards against a server that never answers.
     */
    public void executeCommand(
            @Nullable Path file, String command, List<Object> args, BiConsumer<Object, Throwable> cb) {
        executeCommand(file, command, args, Duration.ofSeconds(30), cb);
    }

    /**
     * As {@link #executeCommand(Path, String, List, BiConsumer)}, waiting up to {@code timeout}: a command that
     * compiles first (Metals' {@code debug-adapter-start} builds the target it debugs) outlasts the usual 30 s.
     */
    public void executeCommand(
            @Nullable Path file,
            String command,
            List<Object> args,
            Duration timeout,
            BiConsumer<Object, Throwable> cb) {
        LanguageServerSession s = sessionFor(file);
        if (s == null) {
            Platform.runLater(() -> cb.accept(null, new IllegalStateException("no language server for file")));
            return;
        }
        s.executeCommand(command, args, timeout) // the session's own bound is the caller's, not the shared 30 s
                .whenComplete((r, e) -> Platform.runLater(() -> cb.accept(r, e)));
    }

    /**
     * Runs {@code command} on the server that serves {@code routeLanguageId} for the project at {@code root}, starting
     * it when it is not running: the Spring Boot tool window asks the Spring Boot server for the project's structure
     * with no file of it open. A server started this way, with no document open on it, goes idle again as one whose
     * last document closed does. The result (or error) is delivered on the FX thread. FX thread.
     */
    public void projectCommand(
            Path root,
            String routeLanguageId,
            String command,
            List<Object> args,
            Duration timeout,
            BiConsumer<@Nullable Object, @Nullable Throwable> cb) {
        onProject(root, routeLanguageId, s -> s.executeCommand(command, args, timeout), cb);
    }

    /**
     * Sends the non-standard request {@code method} to the server that serves {@code routeLanguageId} for the project
     * at {@code root}, starting it as {@link #projectCommand} does: the Spring Boot server's bean index
     * ({@code spring/index/beans}). The result is the decoded JSON. FX thread.
     */
    public void projectRequest(
            Path root,
            String routeLanguageId,
            String method,
            Object params,
            Duration timeout,
            BiConsumer<@Nullable Object, @Nullable Throwable> cb) {
        onProject(root, routeLanguageId, s -> s.rawRequest(method, params, timeout), cb);
    }

    /**
     * Whether the server that serves {@code routeLanguageId} for the project at {@code root} is running (or starting)
     * already: something asked only while the user works with it does not start one. FX thread.
     */
    public boolean projectServerRunning(Path root, String routeLanguageId) {
        String serverId = LspServerRegistry.serverIdFor(routeLanguageId);
        if (closed || !enabled || serverId == null || remote(root) != null) {
            return false;
        }
        String key = sessionKey(serverId, root);
        LanguageServerSession s = sessionsByRoot.get(key);
        if (s == null) {
            s = sessionAt(key);
        }
        return s != null && !s.isDisposed();
    }

    private void onProject(
            Path root,
            String routeLanguageId,
            java.util.function.Function<LanguageServerSession, java.util.concurrent.CompletableFuture<Object>> send,
            BiConsumer<@Nullable Object, @Nullable Throwable> cb) {
        LanguageServerSession s =
                closed || !enabled || remote(root) != null ? null : sessionForRoot(root, routeLanguageId);
        if (s == null) {
            Platform.runLater(() -> cb.accept(null, new IllegalStateException("no language server for " + root)));
            return;
        }
        cancelEviction(sessionKey(s.serverId(), root));
        send.apply(s)
                .whenComplete((r, e) -> Platform.runLater(() -> {
                    if (!s.isDisposed()) {
                        maybeScheduleEviction(
                                s, sessionKey(s.serverId(), root)); // a no-op while a document is open on it
                    }
                    cb.accept(r, e);
                }));
    }

    /**
     * Whether {@code file}'s server is up and lists {@code command} among its {@code executeCommandProvider}
     * commands — Metals' {@code debug-adapter-start}, say.
     */
    public boolean supportsCommand(Path file, String command) {
        LanguageServerSession s = sessionFor(file);
        var caps = s == null ? null : s.capabilities();
        var provider = caps == null ? null : caps.getExecuteCommandProvider();
        return provider != null
                && provider.getCommands() != null
                && provider.getCommands().contains(command);
    }

    /** Where servers' questions are asked (FX thread); null: unanswered, as before a window installs one. */
    volatile @Nullable LspClientUi clientUi;

    /**
     * Installs the window's answers to server questions ({@code window/showMessageRequest}, Metals' input box,
     * quick pick and client commands). Each call reaches {@code ui} on the FX thread.
     */
    public void setClientUi(LspClientUi ui) {
        this.clientUi = ui;
    }

    /** The client UI sessions are given, which answers on the FX thread (tests). */
    LspClientUi clientUiForTest() {
        return fxClientUi;
    }

    /** {@link #clientUi} reached from a session's reader thread: every call is posted to the FX thread. */
    private final LspClientUi fxClientUi = new FxClientUi(this);

    /** Whether {@code file}'s server is waiting on the user's answer to an import question. */
    public boolean questionOpen(Path file) {
        LanguageServerSession s = file == null ? null : sessionFor(file);
        return s != null && s.questionOpen();
    }

    /**
     * The Maven pom server's session for {@code file}: the one it is open on, else the one whose root holds it (a pom
     * that is not open — left out, or changed on disk), the innermost; null when there is none.
     */
    private @Nullable LanguageServerSession mavenSession(@Nullable Path file) {
        LanguageServerSession s = file == null ? null : sessionFor(file);
        if (s != null || file == null) {
            return s != null && LspServerRegistry.MAVEN_POM_SERVER_ID.equals(s.serverId()) ? s : null;
        }
        Path at = file.toAbsolutePath().normalize();
        String prefix = sessionKeyPrefix(LspServerRegistry.MAVEN_POM_SERVER_ID);
        LanguageServerSession best = null;
        for (var e : sessionsByRoot.entrySet()) {
            Path root = e.getValue().root().toAbsolutePath().normalize();
            if (e.getKey().startsWith(prefix)
                    && at.startsWith(root)
                    && (best == null
                            || root.getNameCount()
                                    > best.root().toAbsolutePath().normalize().getNameCount())) {
                best = e.getValue();
            }
        }
        return best;
    }

    /**
     * Takes {@code poms} out of the workspace of the Maven pom server serving {@code file} (review 2, E3: one
     * malformed pom in its workspace empties every coordinate completion), each by the URI lemminx-maven's walk of
     * the root gave it. Returns the poms newly left out; none when {@code file} is not on the Maven server, or that
     * server is not ready to be told.
     */
    public List<Path> leaveOutOfMavenWorkspace(Path file, List<Path> poms) {
        LanguageServerSession s = mavenSession(file);
        if (s == null) {
            return List.of();
        }
        Map<String, Path> byUri = new LinkedHashMap<>();
        poms.forEach(p -> byUri.put(s.uris().toWire(uri(p)), p));
        return s.leaveOutOfWorkspace(byUri);
    }

    /** Whether {@code pom} was left out of its Maven pom server's workspace ({@link #leaveOutOfMavenWorkspace}). */
    public boolean leftOutOfMavenWorkspace(Path pom) {
        LanguageServerSession s = mavenSession(pom);
        return s != null && s.leftOutOfWorkspace(s.uris().toWire(uri(pom)));
    }

    /** Every pom left out of the workspace of the Maven pom server serving {@code file} (none when it is not). */
    public List<Path> mavenLeftOut(Path file) {
        LanguageServerSession s = mavenSession(file);
        return s == null ? List.of() : s.leftOutOfWorkspace();
    }

    /** The root of the Maven pom server serving {@code file}, or null when none does. */
    public @Nullable Path mavenRoot(@Nullable Path file) {
        LanguageServerSession s = mavenSession(file);
        return s == null ? null : s.root();
    }

    /**
     * How many coordinate completions the Maven pom server serving {@code file} failed on its workspace's projects
     * so far: an answer of markup only after this grew is the broken one, not an honest no-match.
     */
    public int mavenCompletionFailures(@Nullable Path file) {
        LanguageServerSession s = mavenSession(file);
        return s == null ? 0 : s.workspaceCompletionFailures();
    }

    /**
     * When the Maven pom server serving {@code file} was launched (epoch millis), or -1 when none serves it: a pom
     * changed on disk after it may be worth a restart, one older is what it already built.
     */
    public long mavenStartedMillis(@Nullable Path file) {
        LanguageServerSession s = mavenSession(file);
        return s == null ? -1 : s.startedMillis();
    }

    /**
     * Whether {@code file}'s server is starting or says it is working (importing, indexing, a progress it began): what
     * the status bar's loading bar shows, for the file in front. It used to be one flag any server's event set or
     * cleared, so a YAML file's diagnostics stopped the bar while jdtls was still importing (LSP/DAP review
     * 2026-12-06, M15).
     */
    public boolean working(@Nullable Path file) {
        if (file == null || remote(file) != null) {
            return false;
        }
        LanguageServerSession s = sessionFor(file);
        return s != null && !s.isDisposed() && (!s.isInitialized() || s.reportsWork());
    }

    /**
     * Whether {@code file}'s server has answered and has no work left that could change its report: not starting, not
     * importing (jdtls before it says it is ready), no progress it began (C4: a check waits for it).
     */
    public boolean settled(Path file) {
        LanguageServerSession s = remote(file) != null ? null : sessionFor(file);
        return s != null && !s.isDisposed() && s.isInitialized() && !s.busy();
    }

    /** What the status bar says of a file's server (U3). */
    public enum ServerState {
        STARTING,
        WORKING,
        /** Working, and the work is indexing: a large repository's first index takes minutes. */
        INDEXING,
        NOT_RESPONDING,
        READY
    }

    /** {@code file}'s server's state, or null when no session serves it. */
    public @Nullable ServerState serverState(@Nullable Path file) {
        if (file == null || remote(file) != null) {
            return null;
        }
        LanguageServerSession s = sessionFor(file);
        if (s == null || s.isDisposed()) {
            return null;
        }
        if (!s.isInitialized()) {
            return ServerState.STARTING;
        }
        if (s.notResponding()) {
            return ServerState.NOT_RESPONDING;
        }
        if (!s.reportsWork()) {
            return ServerState.READY;
        }
        return s.indexing() ? ServerState.INDEXING : ServerState.WORKING;
    }

    /** See {@link LanguageServerSession#forgetUnendedProgress}, for each of this window's {@code serverId} sessions. */
    public void forgetUnendedProgress(String serverId) {
        sessionsByRoot.values().stream()
                .filter(s -> serverId.equals(s.serverId()))
                .forEach(LanguageServerSession::forgetUnendedProgress);
    }

    /** The log of the last session of each server that ended here, by server id: a crash's last words (U2). */
    private final Map<String, String> endedServerLogs = new ConcurrentHashMap<>();

    /**
     * What {@code serverId}'s servers in this window said ({@link LanguageServerSession#serverLog}), each root under a
     * heading; the last ended one's too, when no session runs (it crashed, or was stopped). Empty when there is none.
     */
    public String serverLog(String serverId) {
        StringBuilder out = new StringBuilder();
        java.util.Set<LanguageServerSession> seen =
                java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (LanguageServerSession s : sessionsByRoot.values()) {
            if (serverId.equals(s.serverId()) && seen.add(s)) {
                out.append("── ")
                        .append(serverId)
                        .append(" · ")
                        .append(s.root())
                        .append(" ──\n");
                out.append(s.serverLog.text());
            }
        }
        String ended = endedServerLogs.get(serverId);
        if (out.isEmpty() && ended != null) {
            out.append(ended);
        }
        return out.toString();
    }

    /** The servers {@link #serverLog} has something for: running here, or ended here with a log. */
    public List<String> loggedServerIds() {
        java.util.TreeSet<String> ids = new java.util.TreeSet<>(runningServerIds());
        ids.addAll(endedServerLogs.keySet());
        return List.copyOf(ids);
    }

    /** Keeps the log of a session that ends (see {@link #serverLog}). */
    private void keepEndedLog(LanguageServerSession s) {
        if (!s.serverLog.isEmpty()) {
            endedServerLogs.put(
                    s.serverId(), "── " + s.serverId() + " · " + s.root() + " (ended) ──\n" + s.serverLog.text());
        }
    }

    /** The servers with a session in this window, in a stable order (their ids, each once). */
    public List<String> runningServerIds() {
        return sessionsByRoot.values().stream()
                .filter(s -> !s.isDisposed())
                .map(LanguageServerSession::serverId)
                .distinct()
                .sorted()
                .toList();
    }

    /** Restarts {@code serverId} (dispose + drop its cached sessions) so the next {@code openDocument}
     *  re-initializes it — e.g. to reload jdtls with the java-debug bundle. The controller re-opens the
     *  affected buffers afterwards. */
    public void restartServer(String serverId) {
        shutdownServer(serverId);
    }

    /** Probes whether {@code serverId}'s configured command resolves to an executable; cached, off-thread. */
    public void detect(String serverId, Consumer<Boolean> onResult) {
        if (closed) {
            return; // the window is gone; a probe result would only try to open documents on it
        }
        Boolean hit = availableCache.get(serverId);
        if (hit != null) {
            Platform.runLater(() -> onResult.accept(hit));
            return;
        }
        List<String> command = LspServerRegistry.commandFor(serverId, commands);
        String node = nodePathSetting;
        long generation = probeGeneration.get();
        Runnable probe = detectProbeForTest;
        detectExec.submit(() -> {
            boolean ok = available(serverId, NpmServerBins.resolve(serverId, command, node));
            if (probe != null) {
                probe.run();
            }
            // A probe of the command (or the install state) as it was must not refill the cache once that has
            // changed: the stale answer stuck until the next change (LSP/DAP review 2026-12-06, L5).
            synchronized (availableCache) {
                if (generation == probeGeneration.get()
                        && command.equals(LspServerRegistry.commandFor(serverId, commands))) {
                    availableCache.put(serverId, ok);
                }
            }
            Platform.runLater(() -> {
                if (!closed) {
                    onResult.accept(ok);
                }
            });
        });
    }

    /**
     * Probes whether {@code command} (blank = {@code serverId}'s default) resolves to an executable, off-thread
     * and <b>without touching this manager's configuration</b>. For a status label that describes a command
     * other than the one in force — the Settings page shows the global command while a trusted project may
     * override it; configuring the manager to probe it replaced the override and stopped the running server.
     */
    public void detectCommand(String serverId, String command, Consumer<Boolean> onResult) {
        if (closed) {
            return;
        }
        Map<String, String> one = new HashMap<>();
        one.put(serverId, command);
        List<String> argv = LspServerRegistry.commandFor(serverId, one);
        String node = nodePathSetting;
        detectExec.submit(() -> {
            boolean ok = available(serverId, NpmServerBins.resolve(serverId, argv, node));
            Platform.runLater(() -> {
                if (!closed) {
                    onResult.accept(ok);
                }
            });
        });
    }

    /**
     * Whether {@code file} can be served: its tools run here, or where they run (a remote host, a container,
     * WSL) can run commands now — its server runs there.
     */
    static boolean servable(Path file) {
        return ExecTargets.forPath(file).isAvailable();
    }

    /**
     * The command {@code serverId} is started with on the host of {@code root}: what is configured for that
     * host ({@code lsp.<id>} in its tools), else the global setting when it is a bare command name (a path
     * names a file on this machine), else the server's default.
     */
    List<String> remoteCommand(String serverId, Path root) {
        return LspServerRegistry.remoteCommandFor(
                serverId, commands.get(serverId), ExecTargets.remoteTool(root, "lsp." + serverId));
    }

    /** Per host and server: whether the server's command is on that host. */
    private final Map<String, Boolean> remoteAvailable = new ConcurrentHashMap<>();

    /** Forgets what {@link #detectRemote} found on every host: a server's command there may have changed. */
    public void forgetRemoteDetections() {
        remoteAvailable.clear();
    }

    /** What {@link #detectRemote} last found for {@code serverId} on {@code anchor}'s host, or null. */
    public @Nullable Boolean remoteAvailability(Path anchor, String serverId) {
        return remoteAvailable.get(ExecTargets.forPath(anchor).id() + SESSION_KEY_SEP + serverId);
    }

    /**
     * Asks the host of remote {@code anchor} whether {@code serverId}'s command is there ({@code command -v}),
     * off the FX thread, and posts the answer on it. Cached per host and server; a host that could not be
     * asked is not remembered.
     */
    public void detectRemote(Path anchor, String serverId, Consumer<Boolean> onResult) {
        var target = ExecTargets.forPath(anchor);
        String key = target.id() + SESSION_KEY_SEP + serverId;
        Boolean hit = remoteAvailable.get(key);
        if (closed || hit != null || !target.isAvailable()) {
            boolean answer = hit != null && hit;
            Platform.runLater(() -> onResult.accept(answer));
            return;
        }
        List<String> command = remoteCommand(serverId, anchor);
        detectExec.submit(() -> {
            boolean ok = false;
            if (!command.isEmpty()) {
                ProcessRunner.Result r = ProcessRunner.run(
                        anchor.toAbsolutePath().getRoot(),
                        Duration.ofSeconds(10),
                        List.of("sh", "-c", "command -v \"$1\" >/dev/null", "sh", command.get(0)));
                ok = r.ok();
                if (r.exit() >= 0) {
                    remoteAvailable.put(key, ok);
                }
            }
            boolean answer = ok;
            Platform.runLater(() -> {
                if (!closed) {
                    onResult.accept(answer);
                }
            });
        });
    }

    /**
     * Whether {@code serverId} can be started by {@code command}: its executable resolves, and — for the Maven
     * pom.xml server, whose executable is just {@code java} — the install folder the command names holds every
     * jar the server needs ({@link com.editora.install.MavenServerInstall}). An emptied folder, or the upstream
     * bundle without the jars it leaves out, used to read "found" while the server could not answer a request
     *; now such a pom.xml falls back to the XML server and Settings/Doctor say "incomplete".
     */
    static boolean available(String serverId, List<String> command) {
        if (!available(command)) {
            return false;
        }
        if (LspServerRegistry.MAVEN_POM_SERVER_ID.equals(serverId)) {
            return MavenServerInstall.missingJars(command).isEmpty();
        }
        if (SpringBootServer.SERVER_ID.equals(serverId)) {
            Path jar = SpringBootServer.jarOf(command); // `java` alone says nothing: its jar must be there too
            return jar == null || Files.isRegularFile(jar);
        }
        return true;
    }

    /** True if the command's executable resolves (an absolute path that exists, or found on the PATH). */
    static boolean available(List<String> command) {
        if (command == null || command.isEmpty()) {
            return false;
        }
        String exe = command.get(0);
        if (exe.indexOf('/') >= 0 || exe.indexOf('\\') >= 0) {
            return Files.isExecutable(Path.of(exe));
        }
        // resolveExecutable rewrites a bare name to an absolute path when found on the augmented PATH.
        return !ProcessRunner.resolveExecutable(command).get(0).equals(exe);
    }

    // --- Document lifecycle (called from EditorBuffer hooks via the controller) -----------------

    /**
     * Opens {@code file} on the server that serves {@code routeLanguageId}, starting that server if needed.
     * The {@code routeLanguageId} selects the server + session (e.g. {@code maven-pom} routes a pom.xml to the
     * Maven server); the id actually sent to the server in {@code didOpen} is
     * {@link LspServerRegistry#protocolLanguageId} (so a {@code maven-pom} route opens as {@code xml}).
     */
    public void openDocument(Path file, @Nullable Path root, String routeLanguageId, String text) {
        if (remote(file) != null) {
            return; // its text reaches the server where it runs through the shared session
        }
        if (closed || !enabled || file == null || root == null || !LspServerRegistry.isSupported(routeLanguageId)) {
            return;
        }
        LanguageServerSession session = sessionForRoot(root, routeLanguageId);
        if (session == null) {
            return;
        }
        String folderKey = sessionKey(session.serverId(), root);
        cancelEviction(folderKey); // a reopened document keeps an idle session (or its folder) alive (#669)
        String uri = uri(file);
        if (!table.bindDocument(uri, session, folderKey)) {
            // The session died, or its start was withheld or failed, while this thread was between sessionForRoot
            // and here: dropSession has run, so the document must not be left on it (L7). The crash notice (or the
            // failed start's) reopens it on the next server.
            return;
        }
        String languageId = LspServerRegistry.protocolLanguageId(routeLanguageId, file);
        if (JavaScriptShadow.wanted(file, routeLanguageId) && ExecTargets.runsHere(file)) {
            // The stand-in must be on disk before jdtls hears of the document: it is written off the FX thread
            // (PERF-01, Pauta 6.2.0) and the document opened when it is, with the text it has by then.
            scriptOpens.put(uri, text == null ? "" : text);
            SHADOW_WORK.execute(() -> {
                BlockingSites.enter("LspManager.javaScriptShadow");
                Path shadow = javaScriptShadow(uri, file, text);
                runOnFx(() -> {
                    String latestText = scriptOpens.remove(uri);
                    if (latestText == null || closed || sessionByDocUri.get(uri) != session || session.isDisposed()) {
                        return; // closed, or opened again, meanwhile
                    }
                    if (shadow != null) {
                        session.alias(uri, DocumentUris.of(shadow), JavaScriptShadow::wireText);
                    }
                    session.didOpen(uri, languageId, latestText, this);
                });
            });
            return;
        }
        if (HtmlElements.TEMPLATE_LANGUAGE.equals(routeLanguageId)) {
            session.rewrite(uri, TemplateMask::mask); // the server sees the HTML, its template tags blanked out
        }
        session.didOpen(uri, languageId, text, this);
    }

    /**
     * Opens {@code file}, already open on its own server, on a <b>companion</b> server too: the one that serves
     * {@code routeLanguageId} under {@code root} (the Spring Boot server for a Spring Boot project's Java file). Its
     * changes, saves and close then reach both; see {@link LspCompanions} for what the companion adds. A no-op when it
     * already has that companion, or when the file is not open on a server of its own. FX thread.
     */
    public void openCompanion(Path file, @Nullable Path root, String routeLanguageId, String text) {
        if (closed || !enabled || file == null || root == null || remote(file) != null) {
            return;
        }
        String uri = uri(file);
        LanguageServerSession primary = sessionByDocUri.get(uri);
        if (primary == null || !LspServerRegistry.isSupported(routeLanguageId)) {
            return;
        }
        LanguageServerSession session = sessionForRoot(root, routeLanguageId);
        if (session == null || session == primary || companions.of(uri) == session) {
            return;
        }
        // What the primary has shown so far: kept under the companion's reports. A companion that opens after the
        // primary's publish (trust given late, the server installed or restarted) must not hide it.
        List<LspDiagnostic> primaryShown = companions.primaryDiagnostics(uri);
        if (primaryShown == null) {
            primaryShown = diagnostics.shownDiagnostics.getOrDefault(uri, List.of());
        }
        closeCompanion(uri); // another companion before: this one replaces it
        String folderKey = sessionKey(session.serverId(), root);
        cancelEviction(folderKey);
        companions.put(uri, session, folderKey);
        companions.seedPrimary(uri, primaryShown);
        if (session.ended()) { // died or disposed meanwhile: its drop has run, so this entry would outlive it (L7)
            companions.remove(uri);
            return;
        }
        session.didOpen(uri, LspServerRegistry.protocolLanguageId(routeLanguageId, file), text, this);
    }

    /** Whether {@code file} is open on a companion server too. */
    public boolean hasCompanion(@Nullable Path file) {
        return file != null && companions.of(uri(file)) != null;
    }

    /**
     * Closes {@code file}'s companion while the file stays open on its own server (the companion no longer applies:
     * switched off, or the project no longer uses it). What the companion reported goes with it. FX thread.
     */
    public void closeCompanion(@Nullable Path file) {
        if (file == null) {
            return;
        }
        String uri = uri(file);
        List<LspDiagnostic> primary = companions.primaryDiagnostics(uri);
        closeCompanion(uri);
        if (primary != null) {
            diagnostics.show(file, uri, primary);
            onCompanionGone.accept(file);
        }
    }

    /**
     * Whether {@code origin} (a session, as refreshes name it) is {@code file}'s companion server, or, when it has
     * none, the server it is open on.
     */
    public boolean companionServedBy(@Nullable Path file, @Nullable Object origin) {
        return file != null && origin != null && companionOrOwn(uri(file)) == origin;
    }

    /**
     * {@code uri}'s companion server, else the server it is open on: a pom no XML server serves is open on the
     * Spring Boot server alone, which is then asked what it would have been asked as the companion.
     */
    private @Nullable LanguageServerSession companionOrOwn(String uri) {
        LanguageServerSession companion = companions.of(uri);
        return companion != null ? companion : sessionByDocUri.get(uri);
    }

    /**
     * Sends the request {@code method} to {@code file}'s companion server only (the Spring Boot server's inlay hints
     * on a pom, which lemminx serves), or to its own server when it has no companion. The decoded JSON answer, or
     * the error, arrives on the FX thread. FX thread.
     */
    public void companionRequest(
            Path file,
            String method,
            Object params,
            Duration timeout,
            BiConsumer<@Nullable Object, @Nullable Throwable> cb) {
        LanguageServerSession s = companionOrOwn(uri(file));
        if (closed || s == null || s.isDisposed()) {
            Platform.runLater(() -> cb.accept(null, new IllegalStateException("no companion server for " + file)));
            return;
        }
        s.rawRequest(method, params, timeout).whenComplete((r, e) -> Platform.runLater(() -> cb.accept(r, e)));
    }

    /**
     * What the user is shown of an edit a server sends while one of Editora's commands runs, before it is applied.
     */
    public interface EditReview {
        /**
         * Shows {@code planned}, the edit as it would be applied, and calls {@code apply} with it (or with what of it
         * the user kept) or {@code refuse}, once. FX thread.
         */
        void review(WorkspaceEditMapper.Mapped planned, Consumer<WorkspaceEditMapper.Mapped> apply, Runnable refuse);
    }

    /**
     * Runs {@code command} on {@code file}'s companion server (else its own), the edit it sends back held for {@code
     * review}: the Spring Boot upgrade, which rewrites the pom. A second while one is held is refused. The result, or
     * the error, arrives on the FX thread. FX thread.
     */
    public void companionCommand(
            Path file,
            String command,
            List<Object> args,
            Duration timeout,
            EditReview review,
            BiConsumer<@Nullable Object, @Nullable Throwable> cb) {
        LanguageServerSession s = companionOrOwn(uri(file));
        if (closed || s == null || s.isDisposed()) {
            Platform.runLater(() -> cb.accept(null, new IllegalStateException("no companion server for " + file)));
            return;
        }
        if (codeActions.reviews.putIfAbsent(s, review) != null) {
            Platform.runLater(() -> cb.accept(null, new IllegalStateException("an edit of this server is in review")));
            return;
        }
        s.executeCommand(command, args, timeout)
                .whenComplete((r, e) -> Platform.runLater(() -> {
                    codeActions.reviews.remove(
                            s, review); // the command ended without an edit: nothing is held any more
                    cb.accept(r, e);
                }));
    }

    /** Called with each file a companion server stops serving: its live notes go with it. FX thread. */
    private Consumer<Path> onCompanionGone = file -> {};

    /** Sets what is told of each file a companion server stops serving (see {@link #onCompanionGone}). */
    public void setOnCompanionGone(Consumer<Path> callback) {
        onCompanionGone = callback;
    }

    /**
     * Forgets {@code session} as every document's companion: it crashed, was stopped or this window left it. Each
     * document still open on its primary shows the primary's own diagnostics again (the companion's would otherwise
     * stay until the primary next published), and its live notes go.
     */
    private void dropCompanions(LanguageServerSession session) {
        List<String> uris = companions.documentsOf(session);
        if (uris.isEmpty()) {
            return;
        }
        Map<String, List<LspDiagnostic>> primaries = new HashMap<>();
        for (String uri : uris) {
            List<LspDiagnostic> primary = companions.primaryDiagnostics(uri);
            companions.remove(uri);
            diagnostics.diagnosticRequestGeneration.remove(LspDiagnostics.generationKey(uri, true));
            primaries.put(uri, primary == null ? List.of() : primary);
        }
        runOnFx(() -> {
            for (String uri : uris) {
                Path file = DocumentUris.toPath(uri);
                if (closed || file == null || companions.of(uri) != null) {
                    continue; // a new companion took over meanwhile: what it reports is shown
                }
                if (sessionByDocUri.containsKey(uri)) {
                    diagnostics.show(file, uri, primaries.getOrDefault(uri, List.of()));
                }
                onCompanionGone.accept(file);
            }
        });
    }

    /** Closes {@code uri}'s companion document, if it has one, and lets its server go idle. */
    private void closeCompanion(String uri) {
        String folderKey = companions.folderKey(uri);
        LanguageServerSession s = companions.remove(uri);
        diagnostics.diagnosticRequestGeneration.remove(LspDiagnostics.generationKey(uri, true));
        if (s != null) {
            s.didClose(uri, this);
            maybeScheduleEviction(s, folderKey);
        }
    }

    /** A Java script's document waiting for its stand-in, by key: the text it is to open with. */
    private final Map<String, String> scriptOpens = new ConcurrentHashMap<>();

    /** Writes and deletes the Java scripts' stand-ins, in order. */
    private static final ExecutorService SHADOW_WORK = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().daemon().name("java-script-shadow").factory());

    private static void runOnFx(Runnable r) {
        boolean fx;
        try {
            fx = Platform.isFxApplicationThread();
        } catch (RuntimeException | LinkageError e) {
            fx = false;
        }
        if (fx) {
            r.run();
        } else {
            try {
                Platform.runLater(r);
            } catch (IllegalStateException noToolkit) {
                r.run(); // a unit test without the toolkit
            }
        }
    }

    /** Where the stand-in {@code .java} files for Java scripts live (see {@link JavaScriptShadow}); lazily made. */
    private @Nullable Path javaScriptShadowRoot;

    /** Each open Java script's stand-in file, by document key. */
    private final Map<String, Path> javaScriptShadows = new ConcurrentHashMap<>();

    /**
     * Writes the stand-in jdtls is shown for the Java script {@code file} — outside the project, so nothing
     * appears beside the script — or null when it can't be written, and the script is then shown as itself.
     * jdtls reads the text from the open document; the file only has to exist and be named {@code .java}.
     */
    private @Nullable Path javaScriptShadow(String uri, Path file, String text) {
        try {
            Path shadow = javaScriptShadows.get(uri);
            if (shadow == null) {
                synchronized (javaScriptShadows) {
                    if (javaScriptShadowRoot == null || !Files.isDirectory(javaScriptShadowRoot)) {
                        // Its real path: what jdtls and java-debug report back (macOS's /var is /private/var).
                        javaScriptShadowRoot = Files.createTempDirectory("editora-java-scripts-")
                                .toRealPath();
                    }
                    // A folder each: two scripts of one name, from different folders, are two files here.
                    shadow = Files.createTempDirectory(javaScriptShadowRoot, "s")
                            .resolve(JavaScriptShadow.fileName(file));
                }
            }
            Files.writeString(shadow, JavaScriptShadow.wireText(text == null ? "" : text));
            javaScriptShadows.put(uri, shadow);
            return shadow;
        } catch (IOException | RuntimeException unwritable) {
            LOG.fine(() -> "no stand-in for " + file + ": " + unwritable);
            return null;
        }
    }

    /**
     * The Java script whose stand-in {@code file} is ({@link JavaScriptShadow}), or null when it is none. A
     * debugger's stack frame names the stand-in: java-debug finds the source of a class through jdtls.
     */
    public @Nullable Path scriptForStandIn(@Nullable Path file) {
        if (file == null || javaScriptShadows.isEmpty()) {
            return null;
        }
        for (var entry : javaScriptShadows.entrySet()) {
            if (file.normalize().equals(entry.getValue())) {
                return DocumentUris.toPath(entry.getKey());
            }
        }
        return null;
    }

    /** Deletes a stand-in made by {@link #javaScriptShadow} (best effort). */
    private static void deleteJavaScriptShadow(@Nullable Path shadow) {
        if (shadow == null) {
            return;
        }
        DocumentUris.forget(shadow);
        try {
            Files.deleteIfExists(shadow);
            Files.deleteIfExists(shadow.getParent());
        } catch (IOException | RuntimeException ignored) {
            // a temporary file: the next one gets a folder of its own anyway
        }
    }

    /**
     * Syncs {@code text} to the server. Returns false when the server already holds exactly this text and so
     * was sent nothing: it then has no reason to publish diagnostics again, and the caller must not wait for
     * a publish that will not come.
     */
    public boolean changeDocument(Path file, String text) {
        if (remote(file) != null) {
            return false;
        }
        return changeDocument(file, text, () -> {});
    }

    /**
     * As {@link #changeDocument(Path, String)}; {@code onUnchanged} also runs, on the FX thread, when the server
     * turns out to hold text equal to {@code text}: that compare is made off the FX thread as the change is sent,
     * so it can be learned only later (PERF-01, Pauta 6.2.0). It does not run when this returns false.
     */
    public boolean changeDocument(Path file, String text, Runnable onUnchanged) {
        if (remote(file) != null) {
            return false;
        }
        String key = uri(file);
        if (scriptOpens.computeIfPresent(key, (k, before) -> text == null ? "" : text) != null) {
            return true; // not opened yet (its stand-in is being written): it opens with this text
        }
        LanguageServerSession s = sessionFor(file);
        LanguageServerSession companion = companions.of(key);
        if (companion != null) {
            companion.didChange(key, text, () -> {});
        }
        return s == null || s.didChange(uri(file), text, onUnchanged);
    }

    /**
     * Whether {@code file} is open more than once on its server: in another window sharing it, or lent to the
     * Project Map. The server's text may then be the other opener's, so a buffer's own "already sent this version"
     * says nothing about it (LSP/DAP review 2026-12-06, H1). O(1): no text is compared.
     */
    public boolean openedMoreThanOnce(Path file) {
        if (remote(file) != null) {
            return false;
        }
        LanguageServerSession s = sessionFor(file);
        return s != null && s.openedMoreThanOnce(uri(file));
    }

    public void saveDocument(Path file, @Nullable String savedText) {
        if (remote(file) != null) {
            return;
        }
        LanguageServerSession s = sessionFor(file);
        if (s != null) {
            String uri = uri(file);
            latest.cancel(uri, "diagnostic"); // a server may judge the saved file differently: pull afresh
            s.didSave(uri, savedText);
            LanguageServerSession companion = companions.of(uri);
            if (companion != null) {
                companion.didSave(uri, savedText);
            }
            workspaceDiagnostics.request(s, false, WorkspaceDiagnostics.AFTER_SAVE); // the files that depend on it
        }
    }

    public void saveDocument(Path file) {
        saveDocument(file, null);
    }

    public void closeDocument(Path file) {
        if (remote(file) != null) {
            return;
        }
        if (file == null) {
            return;
        }
        String uri = uri(file);
        closeCompanion(uri);
        SessionTable.Binding binding = table.unbindDocument(uri);
        LanguageServerSession s = binding == null ? null : binding.session();
        String folderKey = binding == null ? null : binding.folderKey();
        documentIndents.remove(uri);
        semanticTokens.semanticTokenState.remove(uri); // the next open starts from a full request (#679)
        semanticTokens.semanticRequestGeneration.remove(uri);
        semanticTokens.wholeDocumentTokens.remove(uri);
        // Removed, not bumped: generations are unique across documents (see nextDiagnosticGeneration), so a
        // reply still on its way finds no entry — or a later one — and is rejected either way.
        diagnostics.diagnosticRequestGeneration.remove(uri);
        latest.cancelAll(uri);
        DocumentUris.forget(file);
        diagnostics.rawDiagnostics.remove(uri); // open-documents-only retention (#670); keyed by this, our own, URI
        diagnostics.shownDiagnostics.remove(uri);
        scriptOpens.remove(uri);
        Path shadow = javaScriptShadows.remove(uri);
        if (shadow != null) {
            SHADOW_WORK.execute(() -> deleteJavaScriptShadow(shadow)); // off the FX thread (PERF-01)
        }
        if (s != null) {
            s.didClose(uri, this);
            resyncLoanFromDisk(file, uri, s);
            maybeScheduleEviction(s, folderKey);
        }
    }

    /**
     * An editor closed a document the Project Map still has on loan: the server keeps it open for the loan, with the
     * editor's last text, which a "Don't save" has just thrown away. References and diagnostics were then computed on
     * text that no longer existed anywhere. The file as it is on disk is sent instead, read off the FX thread
     * (LSP/DAP review 2026-12-06, S8).
     */
    private void resyncLoanFromDisk(Path file, String uri, LanguageServerSession s) {
        SessionTable.Loan loan = table.loan(uri);
        if (loan == null || loan.session() != s || loan.heldElsewhere() || !s.isOpen(uri)) {
            return;
        }
        BlockingTasks.named("lsp-loan-resync").execute(() -> {
            try {
                String disk = Files.readString(file);
                if (!s.isDisposed() && s.isOpen(uri) && table.loan(uri) == loan) {
                    s.didChange(uri, disk);
                }
            } catch (IOException | RuntimeException e) {
                LOG.log(Level.FINE, "could not re-read a lent document", e);
            }
        });
    }

    // --- Idle-session eviction (#669) -----------------------------------------------------------

    /**
     * How long a session with no open documents and no requests is kept alive before being disposed (a request
     * starts the grace again: an ADE agent asks a folder's server with no document open). Closing the last file
     * of a root used to leave its server running until window close — browsing Java files across N unrelated
     * roots accumulated N live jdtls JVMs (hundreds of MB each plus Eclipse indexing). The grace period means
     * tab churn within one project doesn't cold-restart the server (and jdtls's persisted {@code -data} index
     * makes an eventual cold start cheap-ish).
     */
    static final Duration IDLE_EVICTION_GRACE = Duration.ofMinutes(3);

    /** The grace actually used; {@link #IDLE_EVICTION_GRACE} in production, shortened by tests (3 minutes of
     *  real waiting is not a test). */
    private volatile Duration idleEvictionGrace = IDLE_EVICTION_GRACE;

    /** TEST SEAM — shortens the idle-eviction grace so {@link #maybeScheduleEviction} can be observed. */
    void setIdleEvictionGraceForTest(Duration grace) {
        this.idleEvictionGrace = grace;
    }

    /** Shared timer for idle-session eviction (one daemon thread app-wide; the decision runs on FX). */
    private static final ScheduledExecutorService evictExec = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "lsp-evict");
        t.setDaemon(true);
        return t;
    });

    /** The {@code sessionsByRoot} key currently holding {@code session}, or null (it was dropped). */
    private @Nullable String keyOf(LanguageServerSession session) {
        return table.keyOf(session);
    }

    /**
     * Keeps the session serving {@code file} alive until the returned handle is run, even with no document
     * open on it. Open documents are not the only client a server has: a Java debug session runs
     * <em>inside</em> the jdtls process (the adapter is started there by {@code vscode.java.startDebugSession}
     * and the debuggee is its child), so evicting the "idle" server three minutes after the last Java tab
     * closed killed the adapter and the program being debugged. The handle is idempotent; releasing it
     * re-arms the idle timer. A no-op handle is returned when {@code file} has no session.
     */
    public Runnable retain(@Nullable Path file) {
        LanguageServerSession session = sessionFor(file);
        if (session == null) {
            return () -> {};
        }
        table.retain(session);
        session.lease(); // on the session itself, so a window sharing it sees it too
        cancelEviction(session);
        var released = new AtomicBoolean();
        return () -> {
            if (released.compareAndSet(false, true)) {
                table.release(session);
                session.unlease();
                maybeScheduleEviction(session);
            }
        };
    }

    /**
     * Whether a debug session runs inside one of this window's {@code serverId} servers (null: any server), in this
     * or another window sharing it. Stopping that server ends the debug session and the program it debugs.
     */
    public boolean heldByDebug(@Nullable String serverId) {
        for (LanguageServerSession s : sessionsByRoot.values()) {
            if ((serverId == null || serverId.equals(s.serverId())) && s.leased()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Runs {@code action} (a restart of {@code serverId}) once no debug session runs inside any of this window's
     * {@code serverId} servers: at once when none does, else on the FX thread when the last one ends. A restart
     * nobody asked for here (a Lombok install, the debugger bundle changing) killed the debug session and its
     * program (LSP/DAP review 2026-12-06, M1). Returns whether it ran now.
     */
    public boolean afterDebugSessions(String serverId, Runnable action) {
        List<LanguageServerSession> held = new ArrayList<>();
        for (LanguageServerSession s : sessionsByRoot.values()) {
            if (serverId.equals(s.serverId()) && s.leased() && !held.contains(s)) {
                held.add(s);
            }
        }
        if (held.isEmpty()) {
            action.run();
            return true;
        }
        var left = new java.util.concurrent.atomic.AtomicInteger(held.size());
        held.forEach(s -> s.whenUnleased(() -> {
            if (left.decrementAndGet() == 0 && !closed) {
                action.run();
            }
        }));
        return false;
    }

    /** Told (FX thread) of a restart {@link #stopUnlessDebugged} put off, and when it has run. */
    public interface DeferredRestartListener {
        /** {@code serverId}'s restart waits for the debug session running inside it to end. */
        void deferred(String serverId);

        /** The restart that waited has run: the files {@code serverId} served open again. */
        void restarted(String serverId);
    }

    private volatile DeferredRestartListener onDeferredRestart = new DeferredRestartListener() {
        @Override
        public void deferred(String serverId) {}

        @Override
        public void restarted(String serverId) {}
    };

    /** The sessions whose restart waits for their debug sessions to end (one wait each, however often asked). */
    private final Set<LanguageServerSession> restartsAfterDebug =
            Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    public void setOnDeferredRestart(@Nullable DeferredRestartListener listener) {
        if (listener != null) {
            onDeferredRestart = listener;
        }
    }

    /**
     * Stops {@code serverId}'s sessions on {@code root} (null: every root) for a restart: at once, except one a debug
     * session runs inside, which stops when its last debug session ends; the listener hears both. A trust grant or a
     * command change stopped jdtls and the program being debugged with it (LSP/DAP review 2026-12-06, M1). A trust
     * <em>revocation</em> does not come here: it stops the server at once.
     */
    private void stopUnlessDebugged(String serverId, @Nullable Path root) {
        Path only = root == null ? null : root.toAbsolutePath().normalize();
        boolean deferred = false;
        for (LanguageServerSession s : List.copyOf(sessionsByRoot.values())) {
            if (!serverId.equals(s.serverId())
                    || (only != null && !only.equals(s.root().toAbsolutePath().normalize()))) {
                continue;
            }
            if (!s.leased()) {
                shutdownServerAt(serverId, s.root());
                continue;
            }
            deferred = true;
            if (restartsAfterDebug.add(s)) {
                s.whenUnleased(() -> {
                    restartsAfterDebug.remove(s);
                    if (closed || !sessionsByRoot.containsValue(s)) {
                        return; // gone meanwhile: what replaces it starts as things are now
                    }
                    shutdownServerAt(serverId, s.root());
                    onDeferredRestart.restarted(serverId);
                });
            }
        }
        if (deferred) {
            onDeferredRestart.deferred(serverId);
        }
    }

    // --- Documents lent to a running server without an editor (Project Map linked cards) ------------

    /**
     * Lends {@code file}, with {@code text} as its content, to the language server that already runs for it in this
     * window, so a few requests can be asked about a file no editor tab has open — the Project Map's linked cards.
     * Nothing is started and no editor is opened or raised. While lent, the requests that take a file (references,
     * call hierarchy, …) reach that server for it. Returns the handle that ends the loan — the server hears
     * {@code didClose} only once nothing else holds the document — a no-op one when an editor already has the file
     * open on a server, and null when no running server serves the file. An editor opening or closing the file
     * meanwhile keeps its own hold: the session counts who has a document open. FX thread.
     */
    public @Nullable Runnable lendDocument(Path file, String text) {
        if (closed || !enabled || file == null || !servable(file)) {
            return null;
        }
        String key = uri(file);
        if (sessionByDocUri.containsKey(key)) {
            return () -> {};
        }
        LanguageServerSession session = runningSessionFor(file);
        if (session == null) {
            return null;
        }
        cancelEviction(session);
        // Lent already (an outline loan and a question, two quick questions): this loan shares the first one's hold,
        // and the server hears didClose only when the last of them ends — the first to end used to close it while the
        // other still asked about it. Else another window's editor may hold the document on this (shared) session
        // already: its text is the one the server knows, unsaved edits and all. Opening it again would send the disk
        // text over it as a change, so the loan only routes requests to the session and leaves the document as that
        // editor has it.
        SessionTable.Loan loan = table.lend(key, session, session.isOpen(key));
        if (loan == null) {
            return null; // the session ended meanwhile
        }
        if (loan.count() == 1 && !loan.heldElsewhere()) {
            String name = file.getFileName() == null ? "" : file.getFileName().toString();
            String language = LanguageRegistry.forFileName(name);
            session.didOpen(
                    key, LspServerRegistry.protocolLanguageId(language, file), text == null ? "" : text, loan.opener());
        }
        AtomicBoolean ended = new AtomicBoolean();
        return () -> {
            if (ended.compareAndSet(false, true)) {
                SessionTable.Loan last = table.endLoan(key, session);
                if (last != null) {
                    if (!sessionByDocUri.containsKey(key)) {
                        diagnostics.forget(key); // a card's problems were kept while it was lent
                    }
                    if (!last.heldElsewhere()) {
                        session.didClose(key, last.opener());
                    }
                }
                maybeScheduleEviction(session);
            }
        };
    }

    /**
     * Settles loans a drop or a teardown took out of the table: the handles that end them later find nothing. Each
     * loan's problems are forgotten when no editor holds the file, and a server still running (shared with another
     * window, which this one is leaving) is told the loan's document is closed, or it stayed open there under this
     * window's opener for good.
     */
    private void settleLoans(Map<String, SessionTable.Loan> loans) {
        loans.forEach((key, loan) -> {
            if (!sessionByDocUri.containsKey(key)) {
                diagnostics.forget(key);
            }
            if (!loan.heldElsewhere() && !loan.session().ended()) {
                loan.session().didClose(key, loan.opener());
            }
        });
    }

    /** The session {@code key}, a document URI, is lent to now, or null (see {@link #lendDocument}). */
    @Nullable
    LanguageServerSession lentTo(String key) {
        return table.lentTo(key);
    }

    /** Whether {@code key}, a document URI, is open on {@code session} in this window: in an editor, or lent. */
    boolean manages(String key, LanguageServerSession session) {
        return sessionByDocUri.get(key) == session || lentTo(key) == session || companions.is(key, session);
    }

    /**
     * The diagnostics last given for {@code file} while it is open in an editor or lent ({@link #lendDocument}), as
     * the editor shows them; empty for any other file, or before its server has said. FX thread.
     */
    public List<LspDiagnostic> diagnosticsOf(Path file) {
        RemoteDocument r = file == null ? null : remote(file);
        if (r != null) {
            return r.diagnostics();
        }
        return file == null ? List.of() : diagnostics.shownDiagnostics.getOrDefault(uri(file), List.of());
    }

    /**
     * Tells {@code watcher}, on the FX thread, every set of diagnostics given for {@code file} from now on while it is
     * open in an editor or lent — a Project Map card's problems (Map code browser gap 8). Returns the handle that
     * stops it.
     */
    public Runnable watchDiagnostics(Path file, Consumer<List<LspDiagnostic>> watcher) {
        String key = uri(file);
        diagnostics
                .watchers
                .computeIfAbsent(key, k -> new CopyOnWriteArrayList<>())
                .add(watcher);
        AtomicBoolean ended = new AtomicBoolean();
        return () -> {
            if (ended.compareAndSet(false, true)) {
                diagnostics.watchers.computeIfPresent(key, (k, list) -> {
                    list.remove(watcher);
                    return list.isEmpty() ? null : list;
                });
            }
        };
    }

    /** Whether a language server that serves {@code file} runs in this window (or has it open); starts nothing. */
    public boolean runsFor(@Nullable Path file) {
        if (file != null && remote(file) != null) {
            return true;
        }
        return file != null && servable(file) && (sessionFor(file) != null || runningSessionFor(file) != null);
    }

    /**
     * What the started server that holds {@code file} — or would hold it on a {@linkplain #lendDocument loan} — says it
     * answers; null when none runs for it. Starts nothing: what a menu asks before offering a question about the file.
     */
    public org.eclipse.lsp4j.@Nullable ServerCapabilities runningCapabilities(@Nullable Path file) {
        if (closed || !enabled || file == null || !servable(file)) {
            return null;
        }
        LanguageServerSession session = sessionFor(file);
        if (session == null) {
            session = runningSessionFor(file);
        }
        return session == null || !session.isInitialized() ? null : session.capabilities();
    }

    /** See {@link LspNavigationRequests#supportsReferences}. */
    public boolean supportsReferences(Path file) {
        RemoteDocument r = remote(file);
        if (r != null) {
            return r.supports(RemoteDocument.Feature.REFERENCES);
        }
        return navigation.supportsReferences(file);
    }

    /**
     * The session of this window, started and initialised, that would serve {@code file}: its language's server at
     * the deepest root that holds it. Null when there is none; nothing is started.
     */
    @Nullable
    LanguageServerSession runningSessionFor(Path file) {
        String name = file.getFileName() == null ? "" : file.getFileName().toString();
        String serverId = LspServerRegistry.serverIdFor(LanguageRegistry.forFileName(name));
        if (serverId == null) {
            return null;
        }
        String prefix = sessionKeyPrefix(serverId);
        LanguageServerSession best = null;
        Path bestFolder = null;
        for (Map.Entry<String, LanguageServerSession> entry : sessionsByRoot.entrySet()) {
            LanguageServerSession s = entry.getValue();
            if (!entry.getKey().startsWith(prefix) || s.isDisposed() || !s.isInitialized()) {
                continue;
            }
            Path sessionRoot = s.root();
            // a server's folders: the deepest that holds the file (multi-root), else its root as before
            Path folder = s.folderCount() == 1
                    ? (PathKeys.isAtOrUnder(file, sessionRoot) ? sessionRoot : null)
                    : s.folderHolding(file);
            if (folder != null && (bestFolder == null || folder.getNameCount() > bestFolder.getNameCount())) {
                best = s;
                bestFolder = folder;
            }
        }
        return best;
    }

    /** Starts the idle-eviction timer of each of {@code session}'s roots that no longer has an open document. */
    private void maybeScheduleEviction(LanguageServerSession session) {
        maybeScheduleEviction(session, null);
        folderAliases.forEach((key, s) -> {
            if (s == session) {
                maybeScheduleEviction(session, key);
            }
        });
    }

    /**
     * Starts the idle-eviction timer of {@code session}'s root {@code folderKey} (null: its first root's) if no open
     * document is left under it. With no document left at all the session is evicted when it fires; with another
     * root's still open, only this root leaves its workspace (multi-root, {@link #evictIfIdle}).
     */
    private void maybeScheduleEviction(LanguageServerSession session, @Nullable String folderKey) {
        if (table.isRetained(session)) {
            return; // pinned by a debug session
        }
        String primary = keyOf(session);
        if (primary == null) {
            return; // already dropped
        }
        String key = folderKey == null || sessionAt(folderKey) != session ? primary : folderKey;
        if (servesDocumentsUnder(session, key, primary)) {
            return; // still serving other open documents there
        }
        armEviction(key, session, idleEvictionGrace.toNanos());
        if (LspSlots.mayBeHeavy(session.serverId()) && key.equals(primary)) {
            LspSlots s = slots();
            if (s.waitingForSlot()) {
                Platform.runLater(() -> evictIdleHeavy(s)); // a server waits for the slot this one holds
            }
        }
    }

    /** Arms the idle eviction of {@code session}'s root of session key {@code key} to fire in {@code delayNanos}. */
    private void armEviction(String key, LanguageServerSession session, long delayNanos) {
        table.armEviction(
                key,
                session,
                evictExec.schedule(
                        // The decision runs on the FX thread — openDocument/closeDocument are FX-thread calls,
                        // so re-checking there means no eviction can race a concurrent re-open.
                        () -> Platform.runLater(() -> evictIfIdle(key, session)), delayNanos, TimeUnit.NANOSECONDS));
    }

    /**
     * How much longer {@code session} must stay although its grace is over: the rest of a grace counted from its last
     * request, or 0 when that went a whole grace ago (or never). A request is use (ADE: an agent asks a folder's
     * server with no document open), so a session is evicted only after a grace with no document and no request.
     */
    static long requestGraceLeftNanos(LanguageServerSession session, long graceNanos, long nowNanos) {
        long since = session.sinceLastRequestNanos(nowNanos);
        return since >= graceNanos ? 0 : graceNanos - since;
    }

    /**
     * Whether {@code session} has an open document under the root of session key {@code key}: one opened under
     * it (a document with none counts as its first root's, {@code primary}). O(documents).
     */
    private boolean servesDocumentsUnder(LanguageServerSession session, String key, String primary) {
        return table.servesDocumentsUnder(session, key, primary) || companions.servesUnder(session, key, primary);
    }

    /** Cancels every pending idle eviction for {@code session}'s roots (a document was just lent to it). */
    private void cancelEviction(LanguageServerSession session) {
        String key = keyOf(session);
        if (key != null) {
            cancelEviction(key);
        }
        folderAliases.forEach((k, s) -> {
            if (s == session) {
                cancelEviction(k);
            }
        });
    }

    /** Cancels a pending idle eviction for the root of session key {@code key} (a document just [re]opened there). */
    private void cancelEviction(String key) {
        table.cancelEviction(key);
    }

    /**
     * FX thread: once the grace is over and the root of {@code key} still has no open document, takes it away from
     * {@code session}: only from its workspace while another root's documents are open on it (multi-root:
     * {@code didChangeWorkspaceFolders}, removed), else by disposing the session — unless a request went to it within
     * the grace, which arms the eviction again for the rest of a grace counted from that request.
     */
    private void evictIfIdle(String key, LanguageServerSession session) {
        table.evictionFired(key);
        String primary = keyOf(session);
        if (primary == null
                || sessionAt(key) != session
                || table.isRetained(session)
                || servesDocumentsUnder(session, key, primary)) {
            return; // replaced, already dropped, pinned, or a document reopened during the grace period
        }
        if (sessionByDocUri.containsValue(session) || companions.serves(session)) {
            table.leave(key, session);
            for (Path folder : session.folderRoots()) {
                if (sessionKey(session.serverId(), folder).equals(key)) {
                    session.removeWorkspaceFolder(folder); // its server stays for the other roots' documents
                }
            }
            return;
        }
        // A request is not tied to a root, so it keeps the whole session, not one folder of a multi-root one (above).
        long left = requestGraceLeftNanos(session, idleEvictionGrace.toNanos(), System.nanoTime());
        if (left > 0) {
            armEviction(key, session, left); // asked within the grace (an agent, from any window): not idle yet
            return;
        }
        if (!leaveShared(primary, session)) {
            disposeDeliberately(primary, session); // its loans, if any, go with it: none hands back a dead session
        }
    }

    /** How long a restarted session waits for the one it replaces to finish exiting. */
    private static final long PRIOR_EXIT_WAIT_MILLIS = 20_000;

    /**
     * Session key → the exit of a session that was deliberately disposed and has not gone yet, or a Clean Java
     * Workspace still deleting its workspace. Per process: another window sharing the server restarts on the
     * same key, and must wait for both.
     */
    private static final Map<String, CompletableFuture<Void>> exiting = new ConcurrentHashMap<>();

    /**
     * Disposes a session on purpose (restart, disable, idle eviction, window close) and keeps what it held
     * until its process has really gone.
     *
     * <p>{@code dispose()} gives the server a moment to exit by itself, and until it has, a jdtls still
     * holds its Eclipse workspace lock. So the workspace claim is released only when the process exits, and
     * the exit is remembered under the session key: a replacement for the same (server, root) waits for it
     * before starting ({@link #awaitPriorExit}), instead of launching into a locked workspace.
     */
    private void disposeDeliberately(String key, LanguageServerSession session) {
        keepEndedLog(session); // a stopped server's last words stay readable (U2)
        // Every trace of it goes BEFORE it stops: this window's own drop must not read as another's, and nothing
        // (a document, a loan, a lease, an eviction) is left on it (L14).
        settleLoans(table.drop(key, session).loans());
        dropCompanions(session);
        codeActions.pendingApplyExpected.remove(session);
        requestErrors.forget(key);
        workspaceDiagnostics.forget(session);
        sharedServers.remove(key, session);
        // Taken before the death is reported below: the drop that report brings would release the claim at once,
        // while the process still holds the workspace. It is released once the process has gone (L8).
        String workspace = JdtlsWorkspaces.jdtlsWorkspaceBySession.remove(session);
        // Not endHere: dropped already, so the drop its death brings finds nothing of this window's to tell apart.
        session.dispose();
        if (session.wasShared()) {
            session.reportEndedForAll(); // the other windows reopen their documents on a new server
        }
        watching.releaseUnused(liveRoots()); // a stopped or evicted server's root needs its watcher no more (M5)
        CompletableFuture<Void> gone =
                session.exited().whenComplete((done, error) -> JdtlsWorkspaces.releaseJdtlsWorkspaceName(workspace));
        if (!gone.isDone()) {
            exiting.put(key, gone);
            gone.whenComplete((done, error) -> exiting.remove(key, gone));
        }
    }

    /** The roots of every session still in use here, each folder that joined one included (normalized). */
    private Set<Path> liveRoots() {
        Set<Path> roots = new java.util.HashSet<>();
        Set<LanguageServerSession> sessions = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        sessions.addAll(sessionsByRoot.values());
        sessions.addAll(folderAliases.values());
        for (LanguageServerSession s : sessions) {
            if (s.isDisposed()) {
                continue;
            }
            roots.add(s.root().toAbsolutePath().normalize());
            s.folderRoots().forEach(r -> roots.add(r.toAbsolutePath().normalize()));
        }
        return roots;
    }

    /** TEST SEAM — completes once every deliberately disposed session's process has gone and released
     *  what it held. */
    CompletableFuture<Void> pendingExitsForTest() {
        return CompletableFuture.allOf(exiting.values().toArray(CompletableFuture[]::new));
    }

    /** Start thread: waits (bounded) for the session this one replaces to finish exiting. */
    private void awaitPriorExit(String key) {
        CompletableFuture<Void> prior = exiting.get(key);
        if (prior == null) {
            return;
        }
        try {
            prior.get(PRIOR_EXIT_WAIT_MILLIS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException e) {
            LOG.log(Level.FINE, "the previous language server had not exited yet", e);
        }
    }

    /** TEST SEAM — what a start on {@code serverId}/{@code root} waits for first, or null (CN1). */
    static @Nullable CompletableFuture<Void> pendingExitForTest(String serverId, Path root) {
        return exiting.get(sessionKey(serverId, root));
    }

    /** TEST SEAM: run in every {@link #detect} probe once it has its answer (a test holds one there). */
    private volatile @Nullable Runnable detectProbeForTest;

    void setDetectProbeForTest(@Nullable Runnable probe) {
        detectProbeForTest = probe;
    }

    /** TEST SEAM — {@code serverId}'s availability as if probed, so a re-detection answers it without a probe. */
    void cacheAvailabilityForTest(String serverId, boolean available) {
        availableCache.put(serverId, available);
    }

    /** TEST SEAM — the session serving {@code file}, so a test can play the server's side of it. */
    @Nullable
    LanguageServerSession sessionForTest(Path file) {
        return sessionFor(file);
    }

    /** TEST SEAM — the command currently configured for {@code serverId} (what the next launch runs). */
    @Nullable
    String configuredCommandForTest(String serverId) {
        return commands.get(serverId);
    }

    /** TEST SEAM — whether nothing of any session is left in this window's {@link SessionTable}. */
    boolean sessionTableEmptyForTest() {
        return table.isEmptyForTest();
    }

    /** TEST SEAM — whether an idle-eviction timer is pending for {@code (serverId, root)}: with none pending, nothing
     *  can evict the session, so a test sees "not evicted" without waiting out the grace (QUAL-07, Pauta 6.2.0). */
    boolean evictionPendingForTest(String serverId, Path root) {
        return table.evictionPending(sessionKey(serverId, root));
    }

    /** TEST SEAM — runs every pending idle eviction now, as if its timer had fired (FX thread): the 3-minute grace
     *  is not waited out, and what the decision does with a recent request is seen at once. */
    void fireEvictionsForTest() {
        table.pendingEvictions().forEach((key, pending) -> evictIfIdle(key, pending.session()));
    }

    /** TEST SEAM — whether a session is currently cached for {@code (serverId, root)}. Lets a test observe
     *  idle eviction (#669) and crash-drop (#666) without reflecting into the session maps. */
    boolean hasSessionForTest(String serverId, Path root) {
        return sessionsByRoot.containsKey(sessionKey(serverId, root));
    }

    /**
     * Whether a session for {@code (serverId, root)} exists, started or still starting: a second file opened
     * while jdtls starts said "Starting…" again.
     */
    public boolean hasSession(String serverId, Path root) {
        String key = sessionKey(serverId, root);
        return sessionAt(key) != null || sharedServers.containsKey(key);
    }

    /** Whether this window has a live session of {@code serverId} at {@code root}, started or still starting. */
    public boolean hasLiveSession(String serverId, Path root) {
        LanguageServerSession s = sessionAt(sessionKey(serverId, root));
        return s != null && !s.isDisposed();
    }

    /**
     * Whether {@code serverId} already runs for {@code root} and has finished its handshake: a file opened into
     * it starts nothing, so there is no "starting" to announce.
     */
    public boolean isRunning(String serverId, Path root) {
        String key = sessionKey(serverId, root);
        LanguageServerSession s = sessionAt(key);
        if (s == null) {
            s = sharedServers.get(key); // another manager's, which opening a document here joins (C12)
        }
        if (s == null) {
            s = joinableSession(serverId, root); // a running server the root joins as a folder (multi-root)
        }
        return s != null && !s.isDisposed() && s.isInitialized();
    }

    /**
     * Whether a session of {@code serverId} in this window is still starting: made, its {@code initialize} not
     * answered yet. ElixirLS's debug adapter waits for this ({@code ElixirDebugLaunch}).
     */
    public boolean isStarting(String serverId) {
        for (LanguageServerSession s : sessionsByRoot.values()) {
            if (serverId.equals(s.serverId()) && !s.isDisposed() && !s.isInitialized()) {
                return true;
            }
        }
        return false;
    }

    public boolean isManaged(@Nullable Path file) {
        if (file != null && remote(file) != null) {
            return true;
        }
        // A remote (SFTP) file is never LSP-managed; bail before uri(), whose toUri() throws for such paths.
        return file != null && servable(file) && sessionByDocUri.containsKey(uri(file));
    }

    /** The TypeScript {@code file}'s server said it runs ({@code $/typescriptVersion}), or "" (B109). */
    public String typeScriptVersion(@Nullable Path file) {
        LanguageServerSession s = file == null || !isManaged(file) ? null : sessionFor(file);
        return s == null ? "" : s.typeScriptVersion();
    }

    /** Whether {@code file}'s server has answered {@code initialize} (its "ready" status line has been said). */
    public boolean isReady(@Nullable Path file) {
        if (file != null && remote(file) != null) {
            return true;
        }
        LanguageServerSession s = file == null || !isManaged(file) ? null : sessionFor(file);
        return s != null && s.isInitialized();
    }

    /** Current protocol version for an open document, or null when it is not managed. */
    public @Nullable Integer documentVersion(Path file) {
        if (file == null) {
            return null;
        }
        LanguageServerSession s = sessionFor(file);
        if (s != null) {
            return s.documentVersion(uri(file));
        }
        Path wanted = PathKeys.canonical(file);
        for (var entry : sessionByDocUri.entrySet()) {
            Path open = DocumentUris.toPath(entry.getKey());
            if (open != null && wanted.equals(PathKeys.canonical(open))) {
                return entry.getValue().documentVersion(entry.getKey());
            }
        }
        return null;
    }

    /** See {@link LspCodeActions#setOnEditBlocked}. */
    public void setOnEditBlocked(Consumer<List<Path>> handler) {
        codeActions.setOnEditBlocked(handler);
    }

    /** The server id currently managing {@code file}, or null if it is not open on any server. Lets the
     *  coordinator detect a server change (e.g. a pom.xml moving to lemminx-maven) and close+reopen. */
    public @Nullable String managedServerId(Path file) {
        RemoteDocument r = file == null ? null : remote(file);
        if (r != null) {
            return r.serverId();
        }
        if (file == null || !servable(file)) {
            return null;
        }
        LanguageServerSession s = sessionByDocUri.get(uri(file));
        return s == null ? null : s.serverId();
    }

    /**
     * Separator between the two halves of a session key. It must be a character that cannot occur in a server
     * id or a URI, so the {@code startsWith(serverId + SEP)} scan in {@link #shutdownServer} can't match the
     * wrong session.
     *
     * <p>Written as an escape, not as a raw NUL byte in the source: a literal control character made this
     * whole file <b>binary</b> to grep/rg (they skip it silently), which is exactly how the key here and the
     * prefix in {@code shutdownServer} came to disagree — one used the NUL, the other a space, so
     * {@code shutdownServer} never matched a single session and quietly did nothing at all.
     */
    private static final String SESSION_KEY_SEP = "\u0000";

    /** The {@code sessionsByRoot} key: one session per (server, root). The command is deliberately not part
     *  of it — {@link #putCommand} disposes the session when the command changes. */
    static String sessionKey(String serverId, Path root) {
        return serverId + SESSION_KEY_SEP + DocumentUris.ofDirectory(root);
    }

    /** The prefix every {@link #sessionKey} for {@code serverId} starts with — how {@link #shutdownServer}
     *  finds that server's sessions. Must agree with {@link #sessionKey}; unit-tested, because it silently
     *  did not. */
    static String sessionKeyPrefix(String serverId) {
        return serverId + SESSION_KEY_SEP;
    }

    /** Where a session's status reaches this window: its status bar, and a refresh once the server is ready. */
    private BiConsumer<String, String> statusSink(String serverId, Supplier<LanguageServerSession> session) {
        return (type, msg) -> Platform.runLater(() -> {
            if (closed) {
                return;
            }
            ServerStatusListener named = onServerStatus;
            if ("ProjectStatus".equalsIgnoreCase(type) && session.get() != null) {
                session.get().setLastProjectStatus(msg); // what a window joining later is told
            }
            if (named != null) {
                LanguageServerSession said = session.get();
                named.status(serverId, said == null ? null : said.root(), type, msg);
            } else {
                onStatus.accept(type, msg);
            }
            if (announcesReady(type)) {
                // Capabilities are known now (and jdtls says this again when it has finished
                // importing): the gates and data of this session's documents are due a refresh.
                workspaceDiagnostics.request(session.get(), false, WorkspaceDiagnostics.AFTER_REFRESH);
                onRefreshRequested.refreshRequested("capabilities", session.get());
            }
        });
    }

    /** Points this window's {@code client} of {@code session} at this manager. */
    private void configureClient(LanguageServerSession.Client client, String key, LanguageServerSession session) {
        client.onRequestOutcome = (method, error) -> noteRequestOutcome(session, method, error);
        client.indentForUri = documentIndents::get; // TypeScript's formattingOptions, jdtls's java.format.*
        // Drop the session the moment it can no longer serve requests — the process died on its own, or the
        // handshake failed/timed out. Otherwise it stays cached looking alive: isManaged() keeps returning true
        // (so the re-open guard never restarts it), every request fails into an empty result, and LSP is silently
        // dead for the rest of the session while the status bar still names the server.
        client.onDead = () -> dropSession(key, session);
        client.onRefresh = kind -> {
            // A registration that turns workspace diagnostics on (Pyright's workspace mode), or the server's
            // workspace/diagnostic/refresh: off the FX thread, like the request it sends.
            if ("capabilities".equals(kind) || "diagnostics".equals(kind)) {
                workspaceDiagnostics.request(session, "diagnostics".equals(kind), WorkspaceDiagnostics.AFTER_REFRESH);
            }
            Platform.runLater(() -> onRefreshRequested.refreshRequested(kind, session));
        };
        client.onApplyEdit =
                (edit, respond) -> codeActions.onServerApplyEdit(session, edit, respond); // server-side fix (#670)
        client.awaitsApplyEdit = () -> codeActions.pendingApplyExpected.containsKey(session) // M9
                || codeActions.reviews.containsKey(session); // the window that asks for the review gets the edit
        client.ui = fxClientUi; // showMessageRequest and Metals' prompts, answered on the FX thread
        client.focused = () -> windowFocused.getAsBoolean();
        client.onSourceInvalidated = roots -> Platform.runLater(() -> onSourceInvalidated.accept(roots));
        client.onSpringIndexUpdated = projects -> Platform.runLater(() -> onSpringIndexUpdated.accept(projects));
        client.opener = this; // a note for one open file goes to the windows that have it open
    }

    /**
     * Joins the server another window runs for this project, or null when it can no longer
     * take a window (it stopped meanwhile). The documents this window opens on it are counted with the other
     * window's, and it hears the server's diagnostics and status as the other window does.
     */
    private @Nullable LanguageServerSession join(String key, LanguageServerSession session) {
        LanguageServerSession.Client client = new LanguageServerSession.Client(
                params -> diagnostics.onPublishDiagnostics(session, params),
                statusSink(session.serverId(), () -> session));
        configureClient(client, key, session);
        if (!session.attach(client)) {
            sharedServers.remove(key, session);
            return null;
        }
        LanguageServerSession holder = table.register(key, session, client);
        if (holder != session) {
            session.detach(client);
            return holder;
        }
        // The tree walk (a stat and a read of each folder's .gitignore) is off the FX thread this join runs on.
        Path watchRoot = session.root();
        String watchServer = session.serverId();
        BlockingTasks.named("lsp-root-watcher").execute(() -> watching.ensureRootWatcher(watchRoot, watchServer));
        LspSlots.Wait waiting = LspSlots.mayBeHeavy(session.serverId()) ? slots().waiting(session) : LspSlots.Wait.NONE;
        if (waiting != LspSlots.Wait.NONE) {
            // queued for a heavy-server slot by the window that made it: this one is told why nothing starts
            client.status.accept(SLOT_WAIT_STATUS, waitingText(session.serverId(), waiting, slots()));
        }
        if (session.isInitialized()) {
            // the project's own problems first, so its verdict can name them
            session.projectDiagnostics().forEach(client.diagnostics::accept);
        }
        if (session.isInitialized() && session.stillImporting()) {
            // jdtls is still importing: this window waits for its own ready, as the first window does; the
            // handshake's replayed ready said "Loaded and ready" over unchecked files
            client.status.accept("Starting", session.lastStarting());
        } else if (session.isInitialized()) {
            // Ready before this window came: it hears so now — its status bar says "Loaded and ready" instead of
            // a stale progress line, and its documents' gates and data are refreshed. How the
            // project imported goes first: a failed import was "Loaded and ready" here.
            String imported = session.lastProjectStatus();
            if (imported != null) {
                client.status.accept("ProjectStatus", imported);
            }
            client.status.accept("ServiceReady", null);
        }
        return session;
    }

    /**
     * Leaves a session another window still uses: this window's documents on it are closed (the server keeps
     * them while the other window has them open) and its client detached. False when this window is its last
     * user, and the caller stops it.
     *
     * <p>Also false for a heavy server still waiting in line for a slot: its start runs on this window's start thread,
     * which is going, so the other windows would keep a server that never starts. Stopped instead, its death tells them
     * to reopen their documents on a server of their own (ADE review round 2, L1).
     */
    private boolean leaveShared(String key, LanguageServerSession session) {
        LanguageServerSession.Client client = table.clientOf(session);
        if (client == null || session.clientCount() <= 1) {
            return false;
        }
        if (LspSlots.heavy(session.serverId()) && slots().waiting(session) != LspSlots.Wait.NONE) {
            return false;
        }
        for (String uri : table.documentsOf(session)) {
            session.didClose(uri, this);
        }
        for (String uri : companions.documentsOf(session)) {
            session.didClose(uri, this);
        }
        settleLoans(table.drop(key, session).loans()); // the shared server runs on: its loans are closed on it
        dropCompanions(session);
        codeActions.pendingApplyExpected.remove(session);
        requestErrors.forget(key);
        session.detach(client);
        return true; // its workspace claim stays with the session, for the window that stops it to release
    }

    /** Disposes {@code session} as this window's own doing. */
    private void endHere(LanguageServerSession session) {
        table.markEndedHere(session);
        session.dispose();
    }

    private @Nullable LanguageServerSession sessionForRoot(Path root, String languageId) {
        String serverId = LspServerRegistry.serverIdFor(languageId);
        if (serverId == null) {
            return null;
        }
        // Key by (serverId, root) — not languageId — so js/ts/jsx/tsx in one root share one tsserver.
        String key = sessionKey(serverId, root);
        LanguageServerSession cached = sessionsByRoot.get(key);
        if (cached != null) {
            if (!cached.hasFolder(root)) {
                cached.addWorkspaceFolder(root); // its first root left the workspace while another stayed: back
            }
            return cached;
        }
        LanguageServerSession asFolder = sessionAt(key);
        if (asFolder != null) {
            return asFolder; // a root that joined another root's server (multi-root)
        }
        if (HELD_FOR_INSTALL.contains(serverId)) {
            return null; // its folder is being replaced: started again once the install is done (CT6)
        }
        LspServerRegistry.ServerSpec spec = LspServerRegistry.specFor(languageId, commands);
        if (spec == null) {
            return null;
        }
        LanguageServerSession host = joinableSession(serverId, root);
        if (host != null) {
            joinFolder(key, host, root); // one server, one more workspace folder: no second process
            return host;
        }
        boolean shareable = shareable(root);
        if (shareable) {
            LanguageServerSession running = sharedServers.get(key);
            LanguageServerSession joined = running == null ? null : join(key, running);
            if (joined != null) {
                return joined;
            }
        }
        // jdtls: give each project root its own Eclipse workspace (-data) so it never deadlocks on the shared
        // default workspace's .lock. Created on demand; jdtls reuses it across sessions (its index persists).
        // The claim registry (static, spanning windows) suffixes the dir when another window's live session
        // already holds it — see claimJdtlsWorkspaceName (#668).
        Path claimBase = jdtlsWorkspaceBase;
        boolean needsJdtlsWorkspace = LspServerRegistry.JAVA_SERVER_ID.equals(serverId) && claimBase != null;
        String claimedWorkspace = null;
        if (needsJdtlsWorkspace && sessionStarterForTest != null && claimBase != null) {
            claimedWorkspace =
                    JdtlsWorkspaces.claimUsableJdtlsWorkspaceName(claimBase, LspServerRegistry.workspaceDirName(root));
        }
        LanguageServerSession[] diagnosticSource = new LanguageServerSession[1];
        LanguageServerSession session = new LanguageServerSession(
                spec,
                root,
                params -> diagnostics.onPublishDiagnostics(diagnosticSource[0], params),
                statusSink(spec.serverId(), () -> diagnosticSource[0]));
        diagnosticSource[0] = session;
        session.setClientThread(Platform::runLater); // a re-sync must not race the FX thread's own document sync
        configureClient(session.primaryClient(), key, session);
        session.setJavaOnTypeFormatting(javaOnTypeFormatting);
        session.setJavaDownloadSources(javaDownloadSources);
        session.setJavaCleanups(javaCleanups);
        session.setJavaFilteredTypes(javaFilteredTypes);
        session.setBashIde(bashIdeFor(root));
        session.setHtmlSettings(htmlSettings.apply(root));
        if (TypeScriptServer.SERVER_ID.equals(serverId)) {
            session.setTypeScriptSettings(typeScriptSettings);
        }
        if (XmlServerSettings.isLemminx(serverId)) {
            session.setXmlSettings(xmlSectionFor(serverId, root)); // trust read here, where the trust list is edited
        }
        if (claimedWorkspace != null) {
            JdtlsWorkspaces.jdtlsWorkspaceBySession.put(session, claimedWorkspace);
        }
        if (shareable) {
            LanguageServerSession rival = sharedServers.putIfAbsent(key, session);
            if (rival != null) {
                // Another window started one in the same moment: join it, and drop this un-started one.
                LanguageServerSession joined = join(key, rival);
                if (joined != null) {
                    releaseJdtlsWorkspace(session);
                    return joined;
                }
                sharedServers.replace(key, rival, session); // it died in between: this one takes its place
            }
        }
        LanguageServerSession holder = table.register(key, session, session.primaryClient());
        if (holder != session) {
            sharedServers.remove(key, session);
            releaseJdtlsWorkspace(session); // this un-started session's claim must not leak
            return holder; // another open created it first (rare) — use that one; this un-started session is dropped
        }
        if (sessionStarterForTest != null) {
            // The production path below creates the workspace on startExec. The fake starter is deliberately
            // synchronous, so preserve that test seam's observable contract without moving production I/O back
            // onto the FX thread.
            if (claimedWorkspace != null && jdtlsWorkspaceBase != null) {
                try {
                    Files.createDirectories(jdtlsWorkspaceBase.resolve(claimedWorkspace));
                } catch (IOException e) {
                    dropSession(key, session);
                    throw new IllegalStateException("Could not create test jdtls workspace", e);
                }
            }
            if (PYTHON_SERVER_ID.equals(serverId)) {
                session.setPythonPath(resolvePythonPath(root)); // as the production start does, before initialize
                pythonLibraries.update(session);
                session.setPythonWorkspaceDiagnostics(pythonWholeProject);
            }
            // As the production start records it (multi-root joins read it): trusted or not when it started.
            session.setStartTrust(!UntrustedBuilds.gated(serverId) || folderTrust.test(root), false, false);
            watching.ensureRootWatcher(root, serverId);
            Consumer<LanguageServerSession> starter = sessionStarterForTest;
            Runnable fake = () -> starter.accept(session); // TEST SEAM (see the field): attach a fake, never fork
            // As resubmitStart: a start admitted after this window closed is not run here, its slot goes back.
            Runnable resume = () -> {
                if (closed) {
                    slots().released(session);
                } else {
                    fake.run();
                }
            };
            if (admitStart(session, root, typeScriptMaxMemory, resume)) {
                fake.run(); // else it is attached once a slot frees, by whatever freed it
            }
            return session;
        }
        // Fork + connect + initialize OFF the FX thread (#407): the process fork + PATH scan + ledger write would
        // otherwise freeze the UI for the first open of a language. The session is already cached, so the caller's
        // didOpen queues (LanguageServerSession.whenReady) until the async initialize completes; a failed start
        // uncaches it so a later open retries.
        boolean remote = !ExecTargets.runsHere(root);
        // Where the folder's tools run elsewhere (a remote host, a container, WSL): the server there (its own
        // command for it, else the default), and none of the local workspace and SDK discovery below, which
        // reads this machine's disk and names this machine's paths.
        LspServerRegistry.ServerSpec unresolvedSpec = remote
                ? new LspServerRegistry.ServerSpec(serverId, remoteCommand(serverId, root), spec.rootMarkers())
                : spec;
        Path workspaceBase = jdtlsWorkspaceBase;
        String workspaceBaseName = needsJdtlsWorkspace && !remote ? LspServerRegistry.workspaceDirName(root) : null;
        List<String> bundles = List.copyOf(debugBundles);
        boolean onTypeFormatting = javaOnTypeFormatting;
        // a remote host's JDKs are its own; the setting names this machine's. PATH's java is found on the start
        // thread below (a PATH scan stays off the FX thread).
        String javaJdkSetting = remote || !LspServerRegistry.JAVA_SERVER_ID.equals(serverId) ? null : javaDefaultJdk;
        boolean centralIndex = mavenCentralIndex;
        boolean downloadSources = javaDownloadSources;
        // Trust is read here, on the caller's thread, where the trust list is also edited.
        Path sdkCeiling =
                ServerInitOptions.ASTRO_SERVER_ID.equals(serverId) || TypeScriptServer.SERVER_ID.equals(serverId)
                        ? NodeServerPaths.trustedCeiling(root, folderTrust)
                        : null;
        // lemminx-maven resolves and loads what a pom names (parents, plugins, extensions, its repositories): never
        // on a folder that is not trusted. The coordinator routes such a pom to plain lemminx; this is the backstop.
        boolean pomUntrusted = LspServerRegistry.MAVEN_POM_SERVER_ID.equals(serverId) && !folderTrust.test(root);
        // A server that runs the folder's own code to load its build waits for trust (UntrustedBuilds): jdtls starts
        // with its imports off, the others not at all on a folder with their build files.
        boolean folderTrusted = !UntrustedBuilds.gated(serverId) || folderTrust.test(root);
        // Recorded now, not on the start thread: a grant before that ran found the default "started trusted", and
        // restartForTrust left jdtls running with its imports off (LSP/DAP review 2026-12-06, L9). Whether a build
        // was left out reads the disk, so the start thread adds it below.
        session.setStartTrust(folderTrusted, UntrustedBuilds.importsOff(serverId, folderTrusted), false);
        boolean typeAcquisition = typeScriptTypeAcquisition;
        int tsMemory = typeScriptMaxMemory;
        String nodeSetting = nodePathSetting;
        boolean loose = root.toAbsolutePath().normalize().equals(looseRoot);
        Runnable[] startTask = new Runnable[1];
        startTask[0] = () -> startGuarded(key, session, () -> {
            Runnable probe = startProbeForTest;
            if (probe != null) {
                probe.run();
            }
            if (!admitStart(session, root, tsMemory, () -> resubmitStart(session, startTask[0]))) {
                if (session.ended()) {
                    dropSession(key, session); // disposed while it asked: nothing will start it
                }
                return; // waits in line for a heavy-server slot: this task runs again when it has one
            }
            awaitPriorExit(key); // a restart: let the server being replaced release what it holds
            String javaPreferredHome = javaPreferredHome(javaJdkSetting);
            if (closed || session.isDisposed()) {
                dropSession(key, session);
                return;
            }
            LspServerRegistry.ServerSpec resolvedSpec = unresolvedSpec;
            String workspaceName = null;
            if (workspaceBaseName != null && workspaceBase != null) {
                workspaceName = JdtlsWorkspaces.claimUsableJdtlsWorkspaceName(workspaceBase, workspaceBaseName);
                if (!workspaceName.equals(workspaceBaseName)) {
                    // Another window (or an earlier server still exiting) holds this project's workspace: this
                    // one imports it again on a server of its own. Said, not hidden.
                    Platform.runLater(() -> {
                        if (!closed) {
                            onSecondServer.accept(serverId, root);
                        }
                    });
                }
                JdtlsWorkspaces.jdtlsWorkspaceBySession.put(session, workspaceName);
                // shutdown may race the off-thread claim after the session was put in sessionsByRoot.
                // Do not leave a claim behind or start a process that its window no longer owns.
                if (session.isDisposed()) {
                    JdtlsWorkspaces.jdtlsWorkspaceBySession.remove(session, workspaceName);
                    JdtlsWorkspaces.releaseJdtlsWorkspaceName(workspaceName);
                    return;
                }
            }
            if (workspaceName != null && workspaceBase != null) {
                Path ws = workspaceBase.resolve(workspaceName);
                try {
                    Files.createDirectories(ws);
                    resolvedSpec = LspServerRegistry.withDataDir(resolvedSpec, ws.toString());
                } catch (IOException e) {
                    // Couldn't create the workspace dir — fall back to the default (better than not starting).
                    JdtlsWorkspaces.jdtlsWorkspaceBySession.remove(session);
                    JdtlsWorkspaces.releaseJdtlsWorkspaceName(workspaceName);
                }
            }
            List<JavaRuntimes.Jdk> hostJdks = null;
            Map<String, String> remoteEnvironment = new HashMap<>();
            if (remote && LspServerRegistry.JAVA_SERVER_ID.equals(serverId)) {
                resolvedSpec = JdtlsWorkspaces.withRemoteJdtlsWorkspace(resolvedSpec, root);
                hostJdks = RemoteJavaRuntimes.discover(root);
            }
            List<String> startCommand = remote
                    ? JavaServerEnvironment.configure(
                            serverId,
                            resolvedSpec.command(),
                            remoteEnvironment,
                            exe -> JavaServerEnvironment.isRemoteJdtlsLauncher(root, exe))
                    // an npm -g server in the Settings Node.js's own folder, off PATH
                    : NpmServerBins.resolve(serverId, resolvedSpec.command(), nodeSetting);
            if (!remote && XmlServerSettings.isLemminx(serverId)) {
                // A Java lemminx (the pom server's, or XML's fallback) keeps lemminx-maven's artifact store under
                // user.home: Editora's, not the passwd home the JVM would read.
                startCommand = JvmServerCommand.withUserHome(startCommand, System.getProperty("user.home", ""));
                // A bundle installed before review 4 still carries Eclipse's jar signatures, which kept lemminx's
                // RELAX NG plugin from loading (A31): unsigned once, here, before a server runs on it.
                JarSignatures.repairBundleOf(startCommand);
            }
            if (!remote && SpringBootServer.SERVER_ID.equals(serverId)) {
                // The standalone server models the project it is told of, not the workspace folder it is sent.
                startCommand = SpringBootServer.withProjectDir(startCommand, root);
            }
            if (XmlServerSettings.SERVER_ID.equals(serverId)
                    && LemminxMavenGuard.loadsLemminxMaven(startCommand, !remote)) {
                // The plain XML server serves the poms trust keeps off lemminx-maven: with that extension on its
                // classpath it would resolve them and run their plugins anyway. Not a crash.
                LOG.warning("Not starting the XML server on " + root + ": its command loads lemminx-maven");
                endHere(session);
                dropSession(key, session);
                StartRefusal refusal = new StartRefusal(StartRefusal.Kind.XML_LOADS_MAVEN, "");
                Platform.runLater(() -> {
                    if (!closed) {
                        onStartRefused.refused(serverId, root, refusal);
                    }
                });
                return;
            }
            if (LspServerRegistry.JAVA_SERVER_ID.equals(serverId) && !remote && !startCommand.isEmpty()) {
                // the Java this jdtls's bundles need: 25 for 1.63, though its launcher only checks for 21 (DS1)
                int minJava = JavaRuntimes.serverMinMajor(startCommand.get(0));
                JavaRuntimes.ServerJava serverJava = JavaRuntimes.serverJava(
                        JavaRuntimes.launcherJavaMajor(), JavaRuntimes.discover(), javaPreferredHome, minJava);
                if (serverJava.missing() && JavaServerEnvironment.isJdtlsLauncher(startCommand.get(0))) {
                    // jdtls would fail on an older Java, and the user would only see a crash loop: say what is
                    // missing instead, and do not retry.
                    endHere(session);
                    dropSession(key, session);
                    StartRefusal refusal =
                            new StartRefusal(StartRefusal.Kind.NO_JAVA_FOR_SERVER, String.valueOf(minJava));
                    Platform.runLater(() -> {
                        if (!closed) {
                            onStartRefused.refused(serverId, root, refusal);
                        }
                    });
                    return;
                }
                startCommand = JavaServerEnvironment.withJavaExecutable(
                        startCommand, serverJava.executable(), JavaServerEnvironment::isJdtlsLauncher);
                Path lombok = JavaLombok.agentFor(root, Path.of(System.getProperty("user.home")), lombokDir);
                startCommand = JavaLombok.withAgent(startCommand, lombok, JavaServerEnvironment::isJdtlsLauncher);
                if (lombok == null && lombokDir != null && JavaLombok.declaresLombok(root)) {
                    // Declared, but no build has downloaded it yet: the window offers to fetch it.
                    Platform.runLater(() -> onLombokMissing.accept(root));
                }
                // The JDK's and the libraries' indexes, kept once for every local jdtls instead of in each
                // worktree's workspace. Never a remote server's: the folder is on this machine.
                startCommand = JavaServerEnvironment.withSharedIndex(
                        startCommand,
                        JdtlsWorkspaces.sharedIndexFolder(workspaceBase),
                        System.getenv(),
                        JavaServerEnvironment::isJdtlsLauncher);
            }
            if (pomUntrusted || UntrustedBuilds.withholds(serverId, root, folderTrusted)) {
                endHere(session); // deliberate: no crash notice, no restart
                dropSession(key, session);
                Platform.runLater(() -> onStartWithheld.accept(serverId, root));
                return;
            }
            boolean importsOff = UntrustedBuilds.importsOff(serverId, folderTrusted);
            session.setStartTrust(folderTrusted, importsOff, importsOff && UntrustedBuilds.hasBuild(serverId, root));
            if (session.buildNotLoaded()) {
                Platform.runLater(() -> {
                    if (!closed) {
                        onBuildNotLoaded.accept(serverId, root);
                    }
                });
            }
            Path ownTs = ownTypeScriptConfigDir;
            Path astroTsdk = ServerInitOptions.ASTRO_SERVER_ID.equals(serverId) && !remote
                    ? NodeServerPaths.astroTypeScriptSdk(
                            root, sdkCeiling, startCommand, TypeScriptServerInstall.ownSdk(ownTs))
                    : null;
            if (ServerInitOptions.ASTRO_SERVER_ID.equals(serverId) && astroTsdk == null) {
                // astro-ls cannot initialize without a TypeScript SDK, and the only one on offer belongs
                // to a folder that is not trusted to choose code that runs. Disposed first, so the drop
                // reads as deliberate (no crash notice, no auto-restart).
                endHere(session);
                dropSession(key, session);
                Platform.runLater(() -> onStartWithheld.accept(serverId, root));
                return;
            }
            Path tsserver = null;
            if (TypeScriptServer.SERVER_ID.equals(serverId) && !remote) {
                TypeScriptServer.Choice choice = NodeServerPaths.typeScriptChoice(
                        root, sdkCeiling, startCommand, loose, TypeScriptServerInstall.ownTsserver(ownTs));
                if (!choice.starts()) {
                    // Not a crash and not worth retrying: the same start would only fail (or run a folder's code).
                    endHere(session);
                    dropSession(key, session);
                    StartRefusal refusal = choice.outcome() == TypeScriptServer.Outcome.WITHHELD_UNTRUSTED
                            ? new StartRefusal(StartRefusal.Kind.UNTRUSTED_TYPESCRIPT, root.toString())
                            : new StartRefusal(StartRefusal.Kind.NO_TYPESCRIPT, choice.installedVersion());
                    Platform.runLater(() -> {
                        if (!closed) {
                            onStartRefused.refused(serverId, root, refusal);
                        }
                    });
                    return;
                }
                tsserver = choice.tsserver();
                String ignored = TypeScriptServer.ignoredFolderVersion(choice, root, loose);
                Path runningTs = choice.tsserver();
                if (!ignored.isEmpty() && runningTs != null) {
                    String running = TypeScriptServer.sdkVersion(runningTs);
                    Platform.runLater(() -> onFolderTypeScriptIgnored.folderTypeScriptIgnored(root, ignored, running));
                }
            }
            if (!remote
                    && (TypeScriptServer.SERVER_ID.equals(serverId) || NodeServerPaths.nodeScriptServer(serverId))) {
                // the Node.js chosen in Settings runs every npm server's "#!/usr/bin/env node", not only tsserver (A8);
                // a project's .nvmrc picks only tsserver's, since the others are Editora's tools
                session.setPathPrepend(
                        NodeServerPaths.nodeBinDir(root, nodeSetting, TypeScriptServer.SERVER_ID.equals(serverId)));
            }
            Path tsserverPath = tsserver;
            List<JavaRuntimes.Jdk> jdks = hostJdks;
            if (LspServerRegistry.JAVA_SERVER_ID.equals(serverId)) {
                // what the start's settings carry (javaSettings), kept for every later push of them
                session.setJavaRuntimes(JavaRuntimes.runtimes(
                        jdks == null ? JavaRuntimes.discover() : jdks, javaPreferredHome, jdks == null));
            }
            // A remote jdtls is told about the host's JDKs, and gets the debug bundles as files on the host.
            List<String> startBundles = remote && LspServerRegistry.JAVA_SERVER_ID.equals(serverId)
                    ? remoteDebugBundles(root, bundles)
                    : remote ? List.of() : bundles;
            if (PYTHON_SERVER_ID.equals(serverId)) {
                // Before initialize: the first answer counts. A remote server is told the path as its host names it.
                session.setPythonPath(resolvePythonPath(root));
                pythonLibraries.update(session);
                session.setPythonWorkspaceDiagnostics(pythonWholeProject);
            }
            if (!remote) {
                watching.ensureRootWatcher(root, serverId); // file changes nobody else reports reach this server (B7)
            } else {
                watching.ensureRemoteScanner(
                        root); // no watcher here can follow it: listed when the window returns (2, B108)
            }
            session.configureStart(startCommand, remoteEnvironment, () -> {
                Object options = ServerInitOptions.startOptions(
                        serverId,
                        remote,
                        root,
                        session,
                        tsserverPath,
                        typeAcquisition,
                        tsMemory,
                        loose,
                        startBundles,
                        astroTsdk,
                        onTypeFormatting,
                        jdks,
                        centralIndex,
                        javaPreferredHome,
                        downloadSources);
                return importsOff ? UntrustedBuilds.initOptionsWithImportsOff(options) : options;
            });
            if (!session.start()) {
                dropSession(key, session);
                if (session.startFailed()) {
                    // Disposed by start() itself, so dropSession raised no crash: say so separately, or the
                    // buffers it was meant to serve keep looking served by a server that never came up.
                    List<Path> roots = crashedRoots(session); // and each root that joined it meanwhile
                    Platform.runLater(() -> {
                        if (!closed) {
                            roots.forEach(r -> onStartFailed.accept(serverId, r));
                        }
                    });
                }
            }
        });
        onStartExec(startTask[0]);
        return session;
    }

    /** The status type of a {@code window/showMessage} a server sent as an error (M16). */
    public static final String MESSAGE_ERROR = "MessageError";

    /** TEST SEAM: run first on the start thread of every production start (a test makes it throw). */
    private volatile @Nullable Runnable startProbeForTest;

    void setStartProbeForTest(@Nullable Runnable probe) {
        startProbeForTest = probe;
    }

    /**
     * Runs a server's start task. One that threw left its session cached but never started: every
     * {@code didOpen} queued behind it, every command waited for good, the file read as served, and nothing was
     * said. Now the session goes and the start reads as failed (LSP/DAP review 2026-12-06, M6).
     */
    private void startGuarded(String key, LanguageServerSession session, Runnable task) {
        try {
            task.run();
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, session.serverId() + ": starting the server failed", e);
            List<Path> roots = crashedRoots(session);
            endHere(session); // deliberate: no crash notice and no restart, the failed start is said instead
            dropSession(key, session);
            String serverId = session.serverId();
            Platform.runLater(() -> {
                if (!closed) {
                    roots.forEach(r -> onStartFailed.accept(serverId, r));
                }
            });
        }
    }

    /**
     * The java-debug bundle(s) for a jdtls on the host of remote {@code root}, as paths there: the host's
     * {@code dap.java} tool when set, else this machine's jars copied into the host's cache
     * ({@code <cache>/java-debug/<jar name>}, sent again only when the size differs — the name carries the
     * version). Empty when there is nothing to offer; debugging then reports the plugin missing.
     */
    static List<String> remoteDebugBundles(Path root, List<String> localJars) {
        String configured = ExecTargets.remoteTool(root, "dap.java");
        if (configured != null && !configured.isBlank()) {
            return List.of(configured.strip());
        }
        if (localJars == null || localJars.isEmpty()) {
            return List.of();
        }
        try {
            TargetCache cache = ExecTargets.forPath(root).cache();
            if (cache == null) {
                return List.of();
            }
            List<String> out = new ArrayList<>();
            for (String jar : localJars) {
                Path source = Path.of(jar);
                out.add(cache.putFile("java-debug/" + source.getFileName(), source));
            }
            return List.copyOf(out);
        } catch (IOException | RuntimeException e) {
            return List.of();
        }
    }

    /**
     * TEST SEAM — when set, a newly created session is handed here <b>instead of being forked</b>, so the
     * routing/lifecycle layer (open→managed→close, idle eviction, crash-vs-dispose, per-server shutdown,
     * diagnostics retention) is reachable without a subprocess. Mirrors
     * {@code LanguageServerSession.attachForTest}; null in production, so the fork path is untouched.
     *
     * <p>This layer sat at 17% coverage while holding the map bookkeeping that several fixes turn on — #669
     * (evict an idle session), #666 (a crashed session must be dropped, a disposed one must not re-fork),
     * #670 (retain raw diagnostics for open documents only). All of that was verifiable only by hand.
     */
    private volatile @Nullable Consumer<LanguageServerSession> sessionStarterForTest;

    void setSessionStarterForTest(Consumer<LanguageServerSession> starter) {
        this.sessionStarterForTest = starter;
        sharedServers = new ConcurrentHashMap<>(); // no joining another test's server (see shareServersForTest)
        slotsOverride = LspSlots.unlimited(); // nor waiting behind one (setSlotsForTest puts a test's caps in)
    }

    // --- Heavy-server slots (ADE, docs/ade-lsp-memory-2026-12.md) --------------------------------------------------

    /** The slots this manager's heavy servers take: the machine's ({@link LspSlots#machine()}) unless a test set some. */
    private volatile @Nullable LspSlots slotsOverride;

    private LspSlots slots() {
        LspSlots s = slotsOverride;
        return s != null ? s : LspSlots.machine();
    }

    /** TEST SEAM — the slots this manager's heavy servers take (share one instance between a test's managers). */
    void setSlotsForTest(LspSlots slots) {
        slotsOverride = slots;
    }

    /** How many Python files make pyright heavy here ({@link LspSlots#LARGE_PYTHON_FILES}; tests set a few). */
    private volatile int largePythonFiles = LspSlots.LARGE_PYTHON_FILES;

    /** TEST SEAM — how many Python files make pyright heavy, so a test's project need not hold two thousand. */
    void setLargePythonFilesForTest(int files) {
        largePythonFiles = files;
    }

    /** How many TypeScript files make a raised tsserver heavy ({@link LspSlots#LARGE_TYPESCRIPT_FILES}; tests set a few). */
    private volatile int largeTypeScriptFiles = LspSlots.LARGE_TYPESCRIPT_FILES;

    /** TEST SEAM — how many TypeScript files make a raised tsserver heavy. */
    void setLargeTypeScriptFilesForTest(int files) {
        largeTypeScriptFiles = files;
    }

    /**
     * Whether {@code session}'s start may go on now. A light server, a pyright on a project below
     * {@link LspSlots#LARGE_PYTHON_FILES} Python files, or a server whose tools run on another machine, always may. A
     * heavy one takes a slot ({@link LspSlots}); when none is free it waits in line, its status bar says so, and
     * {@code resume} runs once it has one (on the thread that freed it). Any thread but the FX thread: a pyright start
     * counts the project's Python files. A TypeScript server is heavy only with {@code tsMemory} (its heap limit in MiB,
     * 0 = Node's default) above Node's default on a project of {@link LspSlots#LARGE_TYPESCRIPT_FILES} files or more,
     * and then takes as many slots as that heap fills of the budget.
     */
    private boolean admitStart(LanguageServerSession session, Path root, int tsMemory, Runnable resume) {
        String serverId = session.serverId();
        if (!LspSlots.mayBeHeavy(serverId) || !shareable(root)) {
            return true;
        }
        if (LspSlots.heavyWhenRaised(serverId)
                && TypeScriptServer.heapMib(tsMemory) <= TypeScriptServer.NODE_DEFAULT_HEAP_MIB) {
            return true; // tsserver on Node's heap: 1.15 GB on a 1,400-file monorepo, and a larger project aborts
        }
        if (LspSlots.heavyWhenRaised(serverId) && !TypeScriptProjectSize.large(root, largeTypeScriptFiles)) {
            return true; // a small program never fills the heap it was given (1.15 GB on Playwright's 1,422 files)
        }
        if (LspSlots.heavyWhenLarge(serverId) && !PythonProjectSize.large(root, largePythonFiles)) {
            return true; // a pyright on a small project: it stays near half a gigabyte whatever it is asked
        }
        LspSlots s = slots();
        int weight = LspSlots.heavyWhenRaised(serverId) ? s.weightFor(TypeScriptServer.heapMib(tsMemory)) : 1;
        session.setSlotTap(new LanguageServerSession.SlotTap() {
            @Override
            public void status() {
                s.activity(session, session.isInitialized(), session.busy());
            }

            @Override
            public void ended() {
                s.released(session);
            }
        });
        LspSlots.Wait wait = s.admit(session, serverId, coldStart(serverId, root), weight, resume);
        if (session.ended()) {
            s.released(session); // disposed while it asked: the tap may have spoken before the ticket existed
            return false;
        }
        if (wait == LspSlots.Wait.NONE) {
            return true;
        }
        session.status(SLOT_WAIT_STATUS, waitingText(serverId, wait, s));
        if (wait == LspSlots.Wait.SLOT) {
            Platform.runLater(() -> evictIdleHeavy(s)); // an idle server need not keep its slot from this one
        }
        return false;
    }

    /** The status type of a heavy server waiting for a slot: shown as the server's own line ("jdtls: Java is …"). */
    static final String SLOT_WAIT_STATUS = "Waiting";

    /** The status-bar line of a {@code serverId} server waiting for {@code wait}. */
    static String waitingText(String serverId, LspSlots.Wait wait, LspSlots s) {
        String language = LspSlots.languageName(serverId);
        return wait == LspSlots.Wait.INDEX
                ? Messages.tr("lsp.status.waitingForIndex", language)
                : Messages.tr("lsp.status.waitingForSlot", language, s.live(), s.liveCap());
    }

    /** A start that waited for a slot runs again on this manager's start thread (unless the window has gone). */
    private void resubmitStart(LanguageServerSession session, Runnable task) {
        try {
            onStartExec(task);
        } catch (java.util.concurrent.RejectedExecutionException e) {
            slots().released(session); // the window closed: nothing will start it
        }
    }

    /**
     * Whether a {@code serverId} server on {@code root} indexes from scratch: a jdtls with no saved index in its
     * {@code -data} workspace, and any other heavy server (whose caches are not known here) except pyright. A jdtls
     * restarted on a warm workspace is ready in about 4 s, so it does not wait behind another project's 67 s cold
     * index. pyright has no index to wait for: its first diagnostics come in 2–3 s even five at once, and its
     * workspace-wide parse happens on the first request that needs it. Reads the disk: start thread.
     */
    private boolean coldStart(String serverId, Path root) {
        if (LspSlots.heavyWhenLarge(serverId) || LspSlots.heavyWhenRaised(serverId)) {
            return false; // pyright and tsserver: no index another project's waits behind
        }
        Path base = jdtlsWorkspaceBase;
        if (!LspServerRegistry.JAVA_SERVER_ID.equals(serverId) || base == null) {
            return true;
        }
        return !Files.isRegularFile(base.resolve(LspServerRegistry.workspaceDirName(root))
                .resolve(".metadata/.plugins/org.eclipse.jdt.core/savedIndexNames.txt"));
    }

    /**
     * FX thread: when a heavy server waits for a slot, stops the least recently used heavy server that every window
     * holding it has let go of (its idle-eviction timer runs in each) and no one has sent a request within the grace,
     * at once instead of after the rest of the grace.
     * It costs that folder about 3 s when it is next needed (a warm restart); the waiting one saves up to 3 minutes.
     */
    static void evictIdleHeavy(LspSlots s) {
        if (!s.waitingForSlot()) {
            return;
        }
        List<LspManager> all;
        synchronized (MANAGERS) {
            all = List.copyOf(MANAGERS);
        }
        record Vote(LspManager manager, String key, long delayNanos) {}
        Map<LanguageServerSession, List<Vote>> votes = new java.util.IdentityHashMap<>();
        long now = System.nanoTime();
        for (LspManager m : all) {
            if (m.closed || m.slots() != s) {
                continue;
            }
            long grace = m.idleEvictionGrace.toNanos();
            m.table.pendingEvictions().forEach((key, pending) -> {
                LanguageServerSession session = pending.session();
                if (LspSlots.mayBeHeavy(session.serverId())
                        && key.equals(m.keyOf(session))
                        && s.admitted(session)
                        && requestGraceLeftNanos(session, grace, now) == 0) { // asked within the grace: in use
                    votes.computeIfAbsent(session, k -> new ArrayList<>()).add(new Vote(m, key, pending.delayNanos()));
                }
            });
        }
        List<Vote> oldest = null;
        LanguageServerSession oldestSession = null;
        long oldestDelay = Long.MAX_VALUE;
        for (var e : votes.entrySet()) {
            if (e.getValue().size() < e.getKey().clientCount()) {
                continue; // another window still has documents on it
            }
            // idle since the last holder let go: the latest of its timers
            long delay = e.getValue().stream().mapToLong(Vote::delayNanos).max().orElse(Long.MAX_VALUE);
            if (delay < oldestDelay) {
                oldest = e.getValue();
                oldestSession = e.getKey();
                oldestDelay = delay;
            }
        }
        if (oldest != null && oldestSession != null) {
            for (Vote v : oldest) {
                v.manager().evictIfIdle(v.key(), oldestSession); // each window leaves it; the last one stops it
            }
        }
    }

    /** A server's status, with the id of the server it came from. */
    @FunctionalInterface
    public interface ServerStatusListener {
        void status(String serverId, String type, String message);

        /** As above, with the project folder of the session that said it (null when unknown). */
        default void status(String serverId, @Nullable Path root, String type, String message) {
            status(serverId, type, message);
        }
    }

    /** When set, receives every server status instead of the constructor's callback, naming the server. */
    private volatile @Nullable ServerStatusListener onServerStatus;

    /**
     * Routes server statuses to {@code listener} with the server's id, so a message can say which server it
     * is from — the constructor's callback has no way to (every one was shown as "Java LSP: …").
     */
    public void setOnServerStatus(ServerStatusListener listener) {
        this.onServerStatus = listener;
    }

    /** Per server: what its last session that died before answering {@code initialize} wrote to stderr first. */
    private final Map<String, String> crashReasons = new ConcurrentHashMap<>();

    /**
     * Why {@code serverId}'s last session died, when it died before it was ever ready and said something on
     * stderr ("version `GLIBC_2.34' not found"); else null. A crash after it served is not explained here: its
     * stderr is a log by then, not a reason.
     */
    public @Nullable String crashReason(String serverId) {
        return crashReasons.get(serverId);
    }

    /** Sets the session-crashed callback (see {@link #onSessionCrashed}); marshaled to the FX thread. */
    public void setOnSessionCrashed(BiConsumer<String, Path> callback) {
        this.onSessionCrashed = callback == null ? (id, root) -> {} : callback;
    }

    /** Releases the workspace claim held by {@code session}, if any. */
    private void releaseJdtlsWorkspace(LanguageServerSession session) {
        JdtlsWorkspaces.releaseJdtlsWorkspaceName(JdtlsWorkspaces.jdtlsWorkspaceBySession.remove(session));
    }

    /** TEST SEAM: run in {@link #dropSession} once the table has dropped the session, before it is disposed. */
    private volatile @Nullable Runnable dropProbeForTest;

    void setDropProbeForTest(@Nullable Runnable probe) {
        dropProbeForTest = probe;
    }

    /** Removes a session that can no longer serve requests, so the next open starts a fresh one. */
    private void dropSession(String key, LanguageServerSession session) {
        keepEndedLog(session); // a crash's last words stay readable (U2)
        requestErrors.forget(key);
        workspaceDiagnostics.forget(session);
        // Every trace at once: the roots that joined it, its documents, loans, leases and evictions (L7, L14).
        SessionTable.Dropped dropped = table.drop(key, session);
        settleLoans(dropped.loans());
        boolean wasMine = dropped.heldAtKey();
        boolean endedByThisWindow = dropped.endedHere();
        Runnable probe = dropProbeForTest;
        if (probe != null) {
            probe.run();
        }
        sharedServers.remove(key, session);
        dropCompanions(session);
        codeActions.pendingApplyExpected.remove(session);
        String workspaceName = JdtlsWorkspaces.jdtlsWorkspaceBySession.remove(session);
        // Distinguish a crash from a deliberate teardown: dispose() sets its flag BEFORE killing the
        // process, so a session that is dead but never disposed died on its own (process crash, failed/
        // timed-out handshake). Only that case notifies the coordinator to auto-restart — a shutdownServer/
        // shutdownAll/putCommand teardown, or a start() whose fork failed (dispose()d in its catch), must
        // not re-fork in a loop (#666). A failed start is reported on its own, through onStartFailed.
        String refused = session.initializeRefusal();
        if (!session.isDisposed() && refused != null && !LspServerRegistry.JAVA_SERVER_ID.equals(session.serverId())) {
            // The server answered initialize with an error and exited: the same start would only be refused
            // again, so say why instead of restarting it into the crash-loop cap.
            session.dispose(); // dropped already: nothing to mark as this window's doing
            JdtlsWorkspaces.releaseJdtlsWorkspaceName(workspaceName);
            StartRefusal refusal = new StartRefusal(StartRefusal.Kind.SERVER_REFUSED, refused);
            Platform.runLater(() -> {
                if (!closed) {
                    onStartRefused.refused(session.serverId(), session.root(), refusal);
                }
            });
            return;
        }
        if (!session.isDisposed() && session.outOfMemory()) {
            // tsserver filled its heap: a restart would fill it again (three 4.6 GB bursts on VS Code's repository
            // before the crash-loop cap). Said once, with what would help, and not restarted.
            session.dispose(); // dropped already: nothing to mark as this window's doing
            JdtlsWorkspaces.releaseJdtlsWorkspaceName(workspaceName);
            List<Path> roots = crashedRoots(session);
            Platform.runLater(() -> {
                if (!closed) {
                    roots.forEach(r -> onOutOfMemory.accept(session.serverId(), r));
                }
            });
            return;
        }
        if (!session.isDisposed()) {
            boolean failedJdtlsInitialization = workspaceName != null
                    && LspServerRegistry.JAVA_SERVER_ID.equals(session.serverId())
                    && !session.initializedOnce();
            session.dispose(); // hygiene: stop its executor + untrack the dead process (dropped already)
            if (failedJdtlsInitialization) {
                repairAfterExit(key, session.exited(), workspaceName);
            } else {
                JdtlsWorkspaces.releaseJdtlsWorkspaceName(workspaceName);
            }
            String said = session.initializedOnce() ? null : session.firstStderrLine();
            if (said == null) {
                crashReasons.remove(session.serverId());
            } else {
                crashReasons.put(session.serverId(), said);
            }
            List<Path> crashedRoots = crashedRoots(session);
            List<String> unreported = crashedRoots.stream()
                    .map(r -> sessionKey(session.serverId(), r))
                    .toList();
            unreported.forEach(k -> crashesUnreported.merge(k, 1, Integer::sum));
            Platform.runLater(() -> {
                unreported.forEach(k -> crashesUnreported.computeIfPresent(k, (unused, n) -> n == 1 ? null : n - 1));
                crashedRoots.forEach(r -> onSessionCrashed.accept(session.serverId(), r));
            });
        } else {
            JdtlsWorkspaces.releaseJdtlsWorkspaceName(workspaceName);
            if (wasMine && session.wasShared() && !endedByThisWindow) {
                // Another window restarted the server this one shared, or saw it crash first: reopen quietly.
                Platform.runLater(() -> {
                    if (!closed) {
                        onSharedServerEnded.accept(session.serverId(), session.root());
                    }
                });
            }
        }
    }

    /**
     * The roots whose documents a crashed {@code session} served: its first root, then each that joined it as a
     * workspace folder (multi-root), so every root's files are reopened on the server that replaces it.
     */
    static List<Path> crashedRoots(LanguageServerSession session) {
        List<Path> out = new ArrayList<>();
        out.add(session.root());
        Path first = session.root().toAbsolutePath().normalize();
        for (Path folder : session.folderRoots()) {
            if (!folder.toAbsolutePath().normalize().equals(first)) {
                out.add(folder);
            }
        }
        return List.copyOf(out);
    }

    /**
     * Repairs a failed jdtls workspace once its process has really gone, then releases the claim.
     *
     * <p>{@code dispose()} only signals the process (the kill is non-blocking), and a JVM that has not exited
     * yet still holds the Eclipse lock. Probing the lock in the same breath therefore always found the
     * session's <em>own</em> dying server, kept the cache and marked it failed. The wait is bounded, and is
     * remembered under the session key so the auto-restart waits for it ({@link #awaitPriorExit}) and gets the
     * canonical name back instead of a fresh suffix.
     */
    void repairAfterExit(String key, CompletableFuture<Void> exited, @Nullable String workspaceName) {
        Runnable repair = () -> {
            JdtlsWorkspaces.repairFailedJdtlsWorkspace(jdtlsWorkspaceBase, workspaceName);
            JdtlsWorkspaces.releaseJdtlsWorkspaceName(workspaceName);
        };
        if (exited.isDone()) {
            repair.run();
            return;
        }
        CompletableFuture<Void> repaired = exited.copy()
                .orTimeout(PRIOR_EXIT_WAIT_MILLIS / 2, TimeUnit.MILLISECONDS)
                .handleAsync((done, error) -> {
                    repair.run();
                    return null;
                });
        exiting.put(key, repaired);
        repaired.whenComplete((done, error) -> exiting.remove(key, repaired));
    }

    /** What {@link #clearJdtlsWorkspaces} did: the caches it deleted, the bytes they held, and the ones it kept
     *  because a server still uses them (or a file in them could not be deleted). */
    public record JdtlsCacheClearResult(int deleted, long bytesFreed, int kept) {}

    /** See {@link JdtlsWorkspaces#clearJdtlsWorkspaces}. */
    public static JdtlsCacheClearResult clearJdtlsWorkspaces(Path base) {
        return JdtlsWorkspaces.clearJdtlsWorkspaces(base);
    }

    @Nullable
    LanguageServerSession sessionFor(@Nullable Path file) {
        if (file == null) {
            return null;
        }
        // open in an editor, else lent for a request with no editor (see lendDocument); never a dead session
        return table.sessionFor(uri(file));
    }

    // --- Request errors (a broken server must not look like a quiet one) ---------

    /** Told, on the FX thread, when a server answers a request with a fault inside itself. */
    @FunctionalInterface
    public interface RequestErrorHandler {
        /**
         * {@code method} on {@code serverId} (session root {@code root}) failed with {@code summary} (the server's
         * message and the first line of its data). {@code failing}: this was the {@value RequestErrorTracker#CONSECUTIVE_LIMIT}th
         * fault in a row with no successful answer in between — the server should be given up on.
         * {@code announce}: the first fault of this method on this server since it started.
         */
        void onRequestError(
                String serverId, Path root, String method, String summary, boolean announce, boolean failing);
    }

    private final RequestErrorTracker requestErrors = new RequestErrorTracker();

    private volatile RequestErrorHandler onRequestError = (id, root, method, summary, announce, failing) -> {};

    public void setOnRequestError(RequestErrorHandler handler) {
        this.onRequestError = handler == null ? (id, root, method, summary, announce, failing) -> {} : handler;
    }

    /**
     * Records how {@code method} on {@code s} ended. A server fault ({@link RequestErrorTracker#serverFault}) is
     * logged at WARNING with the server's {@code data} — lemminx's is the stack trace that names the missing
     * class — and reported to {@link #setOnRequestError}; any other error (a cancellation, a transport failure,
     * a refusal) is the caller's business as before. A success ends the server's run of faults.
     */
    void noteRequestOutcome(LanguageServerSession s, String method, Throwable error) {
        if (s == null) {
            return;
        }
        String key = sessionKey(s.serverId(), s.root());
        if (error == null) {
            requestErrors.onSuccess(key);
            return;
        }
        var response = RequestErrorTracker.responseError(error);
        if (response == null || !RequestErrorTracker.serverFault(response.getCode())) {
            return;
        }
        String summary = RequestErrorTracker.describe(response);
        LOG.warning(() -> s.serverId() + ": " + method + " failed inside the server with " + response.getCode() + " "
                + summary + (response.getData() == null ? "" : "\n" + response.getData()));
        RequestErrorTracker.Verdict verdict = requestErrors.onError(key, method, response.getCode());
        if (verdict.announce() || verdict.markFailing()) {
            String serverId = s.serverId();
            Path root = s.root();
            Platform.runLater(() -> {
                if (!closed) {
                    onRequestError.onRequestError(
                            serverId, root, method, summary, verdict.announce(), verdict.markFailing());
                }
            });
        }
    }

    // --- Documents served elsewhere (a guest's copy of a shared file) ---------------------------------

    /** Made-up path → the document a server in another Editora answers for. FX thread. */
    private final Map<Path, RemoteDocument> remotes = new ConcurrentHashMap<>();

    /**
     * Serves {@code file} — a made-up path that names nothing on disk — through {@code document}: the questions it
     * answers go to it, and every other one is answered as for a file no server holds. Returns what stops it.
     */
    public Runnable serveRemotely(Path file, RemoteDocument document) {
        remotes.put(file, document);
        return () -> remotes.remove(file, document);
    }

    /** The document {@code file} is served through elsewhere, or null for a file of this machine. */
    public @Nullable RemoteDocument remote(@Nullable Path file) {
        return file == null || remotes.isEmpty() ? null : remotes.get(file);
    }

    /**
     * Tells the window {@code diagnostics} were found in {@code file}, a document served elsewhere, as a server here
     * says it of a file of its own. FX thread.
     */
    public void remoteDiagnostics(Path file, List<LspDiagnostic> diagnostics) {
        if (remote(file) != null) {
            onDiagnostics.accept(file, diagnostics);
        }
    }

    private static void remoteTargets(
            RemoteDocument r,
            @Nullable String documentUri,
            RemoteDocument.Feature kind,
            int line,
            int character,
            Consumer<List<Target>> cb) {
        if (documentUri == null) {
            r.targets(kind, line, character, cb);
        } else {
            Platform.runLater(() -> cb.accept(List.of())); // inside a library text sent from elsewhere: not asked
        }
    }

    // --- Requests (results marshaled to the FX thread) -----------------------------------------

    /** See {@link LspAssists#completion}. */
    public void completion(Path file, int line, int character, Consumer<List<CompletionItem>> cb) {
        RemoteDocument r = remote(file);
        if (r != null) {
            r.completion(line, character, 1, null, (items, incomplete) -> cb.accept(items));
            return;
        }
        assists.completion(file, line, character, cb);
    }

    /** See {@link LspAssists#completion}. */
    public Runnable completion(
            Path file,
            int line,
            int character,
            int triggerKind,
            @Nullable String triggerCharacter,
            Function<CompletionItem, @Nullable Runnable> onAccept,
            Consumer<CompletionResult> cb) {
        RemoteDocument r = remote(file);
        if (r != null) {
            return r.completion(
                    line,
                    character,
                    triggerKind,
                    triggerCharacter,
                    (items, incomplete) -> cb.accept(new CompletionResult(
                            com.editora.completion.CompletionEngine.sortLspByRelevance(
                                    CompletionMapper.map(items, onAccept)),
                            incomplete)));
        }
        return assists.completion(file, line, character, triggerKind, triggerCharacter, onAccept, cb);
    }

    /** See {@link LspAssists#completionItems}. */
    public Runnable completionItems(
            Path file,
            int line,
            int character,
            int triggerKind,
            @Nullable String triggerCharacter,
            BiConsumer<List<CompletionItem>, Boolean> cb) {
        return assists.completionItems(file, line, character, triggerKind, triggerCharacter, cb);
    }

    /** See {@link LspAssists#resolveCompletion}. */
    public void resolveCompletion(Path file, CompletionItem item, Consumer<List<LspTextEdit>> cb) {
        RemoteDocument r = remote(file);
        if (r != null) {
            r.resolveCompletion(item, cb);
            return;
        }
        assists.resolveCompletion(file, item, cb);
    }

    /** See {@link LspAssists#resolveCompletionDoc}. */
    public void resolveCompletionDoc(Path file, Object token, Consumer<String> cb) {
        RemoteDocument r = remote(file);
        if (r != null) {
            if (token instanceof CompletionItem item) {
                r.resolveCompletionDoc(item, cb::accept);
            } else {
                Platform.runLater(() -> cb.accept(null));
            }
            return;
        }
        assists.resolveCompletionDoc(file, token, cb);
    }

    /** See {@link LspFormatting#supportsFormatting}. */
    public boolean supportsFormatting(Path file) {
        return formatting.supportsFormatting(file);
    }

    /** See {@link LspAssists#supportsSignatureHelp}. */
    public boolean supportsSignatureHelp(Path file) {
        RemoteDocument r = remote(file);
        if (r != null) {
            return r.supports(RemoteDocument.Feature.SIGNATURE_HELP);
        }
        return assists.supportsSignatureHelp(file);
    }

    /**
     * Whether <b>any</b> running Java server advertises the java-debug commands — true when jdtls already has
     * the plugin (some distributions, e.g. Homebrew's jdtls, ship and auto-load it), so debugging works
     * without Editora injecting a bundle jar of its own. See {@link #providesJavaDebug}.
     */
    public boolean javaDebugCommandsAvailable() {
        String prefix = sessionKeyPrefix("java");
        for (Map.Entry<String, LanguageServerSession> e : sessionsByRoot.entrySet()) {
            if (e.getKey().startsWith(prefix) && providesJavaDebug(e.getValue().capabilities())) {
                return true;
            }
        }
        return false;
    }

    /** The jdtls command that starts a debug session; its presence means the java-debug plugin is loaded. */
    public static final String JAVA_DEBUG_COMMAND = "vscode.java.startDebugSession";

    /** Pure: whether {@code caps} advertises the java-debug {@code startDebugSession} command (null-safe). */
    static boolean providesJavaDebug(org.eclipse.lsp4j.@Nullable ServerCapabilities caps) {
        if (caps == null || caps.getExecuteCommandProvider() == null) {
            return false;
        }
        List<String> commands = caps.getExecuteCommandProvider().getCommands();
        return commands != null && commands.contains(JAVA_DEBUG_COMMAND);
    }

    /** See {@link LspAssists#signatureTriggerCharacters}. */
    public Set<Character> signatureTriggerCharacters(Path file) {
        RemoteDocument r = remote(file);
        if (r != null) {
            return r.signatureTriggerCharacters();
        }
        return assists.signatureTriggerCharacters(file);
    }

    /** See {@link LspAssists#signatureHelp}. */
    public void signatureHelp(
            Path file, int line, int character, String triggerChar, boolean retrigger, Consumer<SignatureHelp> cb) {
        RemoteDocument r = remote(file);
        if (r != null) {
            r.signatureHelp(line, character, triggerChar, retrigger, null, cb::accept);
            return;
        }
        assists.signatureHelp(file, line, character, triggerChar, retrigger, cb);
    }

    /** See {@link LspAssists#signatureHelp}. */
    public void signatureHelp(
            Path file,
            int line,
            int character,
            @Nullable String triggerChar,
            boolean retrigger,
            org.eclipse.lsp4j.@Nullable SignatureHelp activeHelp,
            Consumer<SignatureHelp> cb) {
        RemoteDocument r = remote(file);
        if (r != null) {
            r.signatureHelp(line, character, triggerChar, retrigger, activeHelp, cb::accept);
            return;
        }
        assists.signatureHelp(file, line, character, triggerChar, retrigger, activeHelp, cb);
    }

    /** See {@link LspAssists#supportsInlineCompletion}. */
    public boolean supportsInlineCompletion(Path file) {
        return assists.supportsInlineCompletion(file);
    }

    /** See {@link LspAssists#inlineCompletion}. */
    public Runnable inlineCompletion(
            Path file,
            int line,
            int character,
            boolean invoked,
            com.editora.completion.InlineSuggestion.@Nullable Selected selected,
            Consumer<String> editorCommand,
            Consumer<List<com.editora.completion.InlineSuggestion>> cb) {
        return assists.inlineCompletion(file, line, character, invoked, selected, editorCommand, cb);
    }

    /** See {@link LspAssists#supportsDocumentHighlight}. */
    public boolean supportsDocumentHighlight(Path file) {
        RemoteDocument r = remote(file);
        if (r != null) {
            return r.supports(RemoteDocument.Feature.HIGHLIGHTS);
        }
        return assists.supportsDocumentHighlight(file);
    }

    /** See {@link LspAssists#documentHighlights}. */
    public void documentHighlights(Path file, int line, int character, Consumer<List<OccurrenceSpan>> cb) {
        RemoteDocument r = remote(file);
        if (r != null) {
            r.highlights(line, character, cb);
            return;
        }
        assists.documentHighlights(file, line, character, cb);
    }

    /** See {@link LspAssists#supportsLinkedEditing}. */
    public boolean supportsLinkedEditing(Path file) {
        return assists.supportsLinkedEditing(file);
    }

    /** See {@link LspAssists#linkedEditingRanges}. */
    public void linkedEditingRanges(
            Path file, int line, int character, Consumer<com.editora.text.LinkedEditRanges> cb) {
        assists.linkedEditingRanges(file, line, character, cb);
    }

    // --- Watched files (#677) ------------------------------------------------------------------

    /** An external file change to forward to the language servers. */
    public enum WatchedKind {
        CREATED,
        CHANGED,
        DELETED
    }

    /** One changed file + what happened to it. */
    public record WatchedFile(Path file, WatchedKind kind) {}

    /**
     * Folds two events for one path inside a coalescing window into what the server should hear, or null for
     * nothing at all. Pure. A file written fresh is created then modified: still {@code CREATED}. Created then
     * deleted never existed for the server. Deleted then created (an atomic save) is a change.
     */
    public static @Nullable WatchedKind mergeWatched(@Nullable WatchedKind earlier, WatchedKind later) {
        if (earlier == null || later == null) {
            return later == null ? earlier : later;
        }
        return switch (earlier) {
            case CREATED -> later == WatchedKind.DELETED ? null : WatchedKind.CREATED;
            case DELETED -> later == WatchedKind.DELETED ? WatchedKind.DELETED : WatchedKind.CHANGED;
            case CHANGED -> later == WatchedKind.DELETED ? WatchedKind.DELETED : WatchedKind.CHANGED;
        };
    }

    /** See {@link LspFileWatching#notifyWatchedFiles}. */
    public void notifyWatchedFiles(List<WatchedFile> changes) {
        watching.notifyWatchedFiles(changes);
    }

    /** See {@link LspFileWatching#projectStyleChanged}. */
    public void projectStyleChanged(Path file) {
        watching.projectStyleChanged(file);
    }

    /**
     * A single inlay hint: 0-based position + the rendered label ({@code x:} for a parameter name) +
     * whether it is a <b>parameter</b> hint rather than a type hint.
     *
     * <p>The kind is carried because filtering (#823) applies only to parameter hints: suppressing an
     * uninformative name, or one labelling a non-literal argument, is about how an <em>argument</em> is
     * named — whereas a {@code : String} type hint is information the source does not otherwise carry and
     * must survive every mode.
     */
    public record InlayHintSpan(
            int line,
            int col,
            String label,
            boolean parameter,
            boolean paddingLeft,
            boolean paddingRight,
            @Nullable String tooltip,
            @Nullable Path target,
            int targetLine,
            int targetCol,
            List<LspTextEdit> edits) {

        public InlayHintSpan {
            edits = List.copyOf(edits);
        }

        public InlayHintSpan(
                int line,
                int col,
                String label,
                boolean parameter,
                boolean paddingLeft,
                boolean paddingRight,
                @Nullable String tooltip,
                @Nullable Path target,
                int targetLine,
                int targetCol) {
            this(
                    line,
                    col,
                    label,
                    parameter,
                    paddingLeft,
                    paddingRight,
                    tooltip,
                    target,
                    targetLine,
                    targetCol,
                    List.of());
        }

        public InlayHintSpan(
                int line, int col, String label, boolean parameter, boolean paddingLeft, boolean paddingRight) {
            this(line, col, label, parameter, paddingLeft, paddingRight, null, null, 0, 0);
        }

        /** A parameter hint — the dominant kind, and what a server omitting the kind is assumed to mean. */
        public InlayHintSpan(int line, int col, String label) {
            this(line, col, label, true);
        }

        public InlayHintSpan(int line, int col, String label, boolean parameter) {
            this(line, col, label, parameter, false, false);
        }

        /**
         * The label as drawn, with the space the server asked for on either side: jdtls's lambda type hint
         * ({@code paddingRight}) read "Strings -> …" without it.
         */
        public String paddedLabel() {
            return (paddingLeft ? " " : "") + label + (paddingRight ? " " : "");
        }
    }

    /** What a code lens counts — which decides what a click on it opens. */
    public enum CodeLensKind {
        REFERENCES,
        IMPLEMENTATIONS
    }

    /** One code lens: where its declaration's name starts, what it says, and what it counts. */
    public record CodeLensSpan(int line, int col, String title, CodeLensKind kind) {}

    /** See {@link LspInlineHints#supportsCodeLens}. */
    public boolean supportsCodeLens(Path file) {
        return inlineHints.supportsCodeLens(file);
    }

    /** See {@link LspInlineHints#requestCodeLens}. */
    public void requestCodeLens(Path file, int startLine, int endLine, Consumer<List<CodeLensSpan>> cb) {
        inlineHints.requestCodeLens(file, startLine, endLine, cb);
    }

    /** See {@link LspInlineHints#supportsInlayHints}. */
    public boolean supportsInlayHints(Path file) {
        RemoteDocument r = remote(file);
        if (r != null) {
            return r.supports(RemoteDocument.Feature.INLAY_HINTS);
        }
        return inlineHints.supportsInlayHints(file);
    }

    /** See {@link LspInlineHints#requestInlayHints}. */
    public void requestInlayHints(
            Path file,
            int startLine,
            int endLine,
            int lineCount,
            int lastLineLength,
            Consumer<List<InlayHintSpan>> cb) {
        RemoteDocument r = remote(file);
        if (r != null) {
            r.inlayHints(startLine, endLine, cb);
            return;
        }
        inlineHints.requestInlayHints(file, startLine, endLine, lineCount, lastLineLength, cb);
    }

    /** See {@link LspInlineValues#supports}. */
    public boolean supportsInlineValues(Path file) {
        return inlineValues.supports(file);
    }

    /** See {@link LspInlineValues#request}; the returned future cancels the request. */
    public CompletableFuture<?> requestInlineValues(
            Path file,
            int startLine,
            int endLine,
            int lineCount,
            int lastLineLength,
            int frameId,
            int stoppedLine,
            int stoppedColumn,
            Consumer<@Nullable List<LspInlineValues.Span>> cb) {
        return inlineValues.request(
                file, startLine, endLine, lineCount, lastLineLength, frameId, stoppedLine, stoppedColumn, cb);
    }

    // --- Call / type hierarchy (#682) ----------------------------------------------------------

    /** One hierarchy row: display fields + a navigable position ({@code file} null for a non-file URI,
     *  e.g. a JDK class) + the opaque lsp4j item ({@code raw}) used to expand its children; {@code calls} is how
     *  many call sites the row stands for (a callee called twice is one row). */
    public record HierarchyNode(
            String name,
            String detail,
            String kindName,
            @Nullable Path file,
            int line,
            int col,
            Object raw,
            int calls) {

        public HierarchyNode(
                String name, String detail, String kindName, @Nullable Path file, int line, int col, Object raw) {
            this(name, detail, kindName, file, line, col, raw, 1);
        }

        HierarchyNode withCalls(int calls) {
            return new HierarchyNode(name, detail, kindName, file, line, col, raw, calls);
        }

        /** The {@code jdt://} class-file URI of a JDK or library node (no file), opened as library source. */
        public @Nullable String libraryUri() {
            String uri = raw instanceof CallHierarchyItem c
                    ? c.getUri()
                    : raw instanceof TypeHierarchyItem t ? t.getUri() : null;
            return file == null && uri != null && uri.startsWith("jdt:") ? uri : null;
        }
    }

    /** See {@link LspNavigationRequests#supportsCallHierarchy}. */
    public boolean supportsCallHierarchy(Path file) {
        return navigation.supportsCallHierarchy(file);
    }

    /** See {@link LspNavigationRequests#supportsTypeHierarchy}. */
    public boolean supportsTypeHierarchy(Path file) {
        return navigation.supportsTypeHierarchy(file);
    }

    /** See {@link LspNavigationRequests#prepareCallHierarchy}. */
    public void prepareCallHierarchy(Path file, int line, int character, Consumer<List<HierarchyNode>> cb) {
        navigation.prepareCallHierarchy(file, line, character, cb);
    }

    /** See {@link LspNavigationRequests#prepareCallHierarchy}. */
    public void prepareCallHierarchy(
            Path file, int line, int character, Consumer<List<HierarchyNode>> cb, @Nullable Consumer<String> onError) {
        navigation.prepareCallHierarchy(file, line, character, cb, onError);
    }

    /** See {@link LspNavigationRequests#prepareCallHierarchyAt}. */
    public void prepareCallHierarchyAt(
            Path anchor, @Nullable String documentUri, int line, int character, Consumer<List<HierarchyNode>> cb) {
        navigation.prepareCallHierarchyAt(anchor, documentUri, line, character, cb);
    }

    /** See {@link LspNavigationRequests#callHierarchyChildren}. */
    public void callHierarchyChildren(Path anchor, Object raw, boolean incoming, Consumer<List<HierarchyNode>> cb) {
        navigation.callHierarchyChildren(anchor, raw, incoming, cb);
    }

    /** See {@link LspNavigationRequests#callHierarchyChildren}. */
    public void callHierarchyChildren(
            Path anchor,
            Object raw,
            boolean incoming,
            Consumer<List<HierarchyNode>> cb,
            @Nullable Consumer<String> onError) {
        navigation.callHierarchyChildren(anchor, raw, incoming, cb, onError);
    }

    /** See {@link LspNavigationRequests#prepareTypeHierarchy}. */
    public void prepareTypeHierarchy(Path file, int line, int character, Consumer<List<HierarchyNode>> cb) {
        navigation.prepareTypeHierarchy(file, line, character, cb);
    }

    /** See {@link LspNavigationRequests#prepareTypeHierarchyAt}. */
    public void prepareTypeHierarchyAt(
            Path anchor, @Nullable String documentUri, int line, int character, Consumer<List<HierarchyNode>> cb) {
        navigation.prepareTypeHierarchyAt(anchor, documentUri, line, character, cb);
    }

    /** See {@link LspNavigationRequests#prepareTypeHierarchyAt}. */
    public void prepareTypeHierarchyAt(
            Path anchor,
            @Nullable Path file,
            @Nullable String libraryUri,
            int line,
            int character,
            Consumer<List<HierarchyNode>> cb) {
        navigation.prepareTypeHierarchyAt(anchor, file, libraryUri, line, character, cb);
    }

    /** See {@link LspNavigationRequests#typeHierarchyChildren}. */
    public void typeHierarchyChildren(Path anchor, Object raw, boolean supertypes, Consumer<List<HierarchyNode>> cb) {
        navigation.typeHierarchyChildren(anchor, raw, supertypes, cb);
    }

    /** See {@link LspRename#supportsRename}. */
    public boolean supportsRename(Path file) {
        return renames.supportsRename(file);
    }

    /** See {@link LspRename#supportsPrepareRename}. */
    public boolean supportsPrepareRename(Path file) {
        return renames.supportsPrepareRename(file);
    }

    /** The outcome of {@code prepareRename}: whether renaming here is possible, and the placeholder (the
     *  current name) when the server supplied one — blank means "derive it from the document range". */
    public record RenamePrep(
            boolean allowed, String placeholder, int startLine, int startCol, int endLine, int endCol) {
        static final RenamePrep REFUSED = new RenamePrep(false, "", 0, 0, 0, 0);
    }

    /** See {@link LspRename#prepareRename}. */
    public void prepareRename(Path file, int line, int character, Consumer<RenamePrep> cb) {
        renames.prepareRename(file, line, character, cb);
    }

    /** See {@link LspRename#previewRename}. */
    public void previewRename(
            Path file, int line, int character, String newName, Consumer<WorkspaceEditMapper.Mapped> cb) {
        renames.previewRename(file, line, character, newName, cb);
    }

    /** See {@link LspRename#previewRename}. */
    public void previewRename(
            Path file,
            int line,
            int character,
            String newName,
            BiConsumer<WorkspaceEditMapper.@Nullable Mapped, @Nullable String> cb) {
        renames.previewRename(file, line, character, newName, cb);
    }

    /** See {@link LspRename#rename}. */
    public void rename(Path file, int line, int character, String newName, Consumer<Boolean> cb) {
        renames.rename(file, line, character, newName, cb);
    }

    /** True if {@code file}'s server is ready and advertises code actions (quick fixes — #670). */
    public boolean supportsCodeActions(Path file) {
        LanguageServerSession s = sessionFor(file);
        return s != null && codeActionProvider(s.capabilities());
    }

    /** Pure: whether a server's capabilities include {@code codeActionProvider} (null-safe). */
    static boolean codeActionProvider(org.eclipse.lsp4j.@Nullable ServerCapabilities caps) {
        if (caps == null) {
            return false;
        }
        var p = caps.getCodeActionProvider();
        return p != null && (p.isRight() || Boolean.TRUE.equals(p.getLeft()));
    }

    /** See {@link LspFormatting#supportsRangeFormatting}. */
    public boolean supportsRangeFormatting(Path file) {
        return formatting.supportsRangeFormatting(file);
    }

    /** See {@link LspFormatting#onTypeTriggerCharacters}. */
    public Set<Character> onTypeTriggerCharacters(Path file) {
        return formatting.onTypeTriggerCharacters(file);
    }

    /** See {@link LspFormatting#onTypeFormatting}. */
    public void onTypeFormatting(
            Path file,
            int line,
            int character,
            char ch,
            int tabSize,
            boolean insertSpaces,
            Consumer<List<LspTextEdit>> cb) {
        formatting.onTypeFormatting(file, line, character, ch, tabSize, insertSpaces, cb);
    }

    /** See {@link LspFormatting#rangeFormatting}. */
    public void rangeFormatting(
            Path file,
            int startLine,
            int startChar,
            int endLine,
            int endChar,
            int tabSize,
            boolean insertSpaces,
            Consumer<List<LspTextEdit>> cb) {
        formatting.rangeFormatting(file, startLine, startChar, endLine, endChar, tabSize, insertSpaces, cb);
    }

    /** See {@link LspFormatting#rangeFormatting}. */
    public void rangeFormatting(
            Path file,
            int startLine,
            int startChar,
            int endLine,
            int endChar,
            FormattingIndent indent,
            Consumer<List<LspTextEdit>> cb) {
        formatting.rangeFormatting(file, startLine, startChar, endLine, endChar, indent, cb);
    }

    /** See {@link LspFormatting#formatFailure}. */
    public @Nullable FormatFailure formatFailure(Path file) {
        return formatting.formatFailure(file);
    }

    /** See {@link LspFormatting#formatDocument}. */
    public void formatDocument(Path file, int tabSize, boolean insertSpaces, Consumer<List<LspTextEdit>> cb) {
        formatting.formatDocument(file, tabSize, insertSpaces, cb);
    }

    /** See {@link LspFormatting#formatDocument}. */
    public void formatDocument(Path file, FormattingIndent indent, Consumer<List<LspTextEdit>> cb) {
        formatting.formatDocument(file, indent, cb);
    }

    /** See {@link LspDocumentSymbols#supportsDocumentSymbols}. */
    public boolean supportsDocumentSymbols(Path file) {
        RemoteDocument r = remote(file);
        if (r != null) {
            return r.supports(RemoteDocument.Feature.SYMBOLS);
        }
        return outline.supportsDocumentSymbols(file);
    }

    /** See {@link LspDocumentSymbols#documentSymbols}. */
    public void documentSymbols(Path file, Consumer<List<SymbolNode>> cb) {
        RemoteDocument r = remote(file);
        if (r != null) {
            r.symbols(cb);
            return;
        }
        outline.documentSymbols(file, cb);
    }

    /** See {@link LspDocumentSymbols#outlinesClosedFile}. */
    public boolean outlinesClosedFile(@Nullable Path file) {
        return outline.outlinesClosedFile(file);
    }

    /** See {@link LspDocumentSymbols#closedFileSymbols}. */
    public void closedFileSymbols(Path file, String text, Consumer<@Nullable List<SymbolNode>> cb) {
        outline.closedFileSymbols(file, text, cb);
    }

    /** See {@link LspDocumentSymbols#memberSpans}. */
    public void memberSpans(
            Path anchor, @Nullable Path file, @Nullable String libraryUri, Consumer<List<MemberSpan>> cb) {
        outline.memberSpans(anchor, file, libraryUri, cb);
    }

    /** See {@link LspDocumentSymbols#jdkClassFile}. */
    public static boolean jdkClassFile(String libraryUri) {
        return LspDocumentSymbols.jdkClassFile(libraryUri);
    }

    /** See {@link LspDocumentSymbols#latestDocumentSymbols}. */
    public void latestDocumentSymbols(Path file, Consumer<List<SymbolNode>> cb) {
        RemoteDocument r = remote(file);
        if (r != null) {
            r.symbols(cb);
            return;
        }
        outline.latestDocumentSymbols(file, cb);
    }

    /** What a deduplicated request's answer depends on: equal stamps mean the server is asked the same thing. */
    record RequestStamp(
            @Nullable LanguageServerSession session,
            @Nullable Integer version,
            @Nullable Object arguments) {}

    static RequestStamp stamp(LanguageServerSession session, String uri, @Nullable Object arguments) {
        return new RequestStamp(session, session.documentVersion(uri), arguments);
    }

    // --- folding ranges (#738) / selection ranges (#739) ---------------------------------------------

    /** See {@link LspDocumentSymbols#supportsFoldingRanges}. */
    public boolean supportsFoldingRanges(Path file) {
        RemoteDocument r = remote(file);
        if (r != null) {
            return r.supports(RemoteDocument.Feature.FOLDING);
        }
        return outline.supportsFoldingRanges(file);
    }

    /** See {@link LspDocumentSymbols#supportsSelectionRanges}. */
    public boolean supportsSelectionRanges(Path file) {
        return outline.supportsSelectionRanges(file);
    }

    /** See {@link LspDocumentSymbols#foldingRanges}. */
    public void foldingRanges(Path file, Consumer<List<FoldRegions.Region>> cb) {
        RemoteDocument r = remote(file);
        if (r != null) {
            r.folding(cb);
            return;
        }
        outline.foldingRanges(file, cb);
    }

    /** See {@link LspDocumentSymbols#supportsDocumentColor}. */
    public boolean supportsDocumentColor(Path file) {
        return outline.supportsDocumentColor(file);
    }

    /** See {@link LspDocumentSymbols#documentColors}. */
    public void documentColors(Path file, Consumer<List<ColorSwatch>> cb) {
        outline.documentColors(file, cb);
    }

    /** See {@link LspDocumentSymbols#colorPresentations}. */
    public void colorPresentations(Path file, ColorSwatch picked, Consumer<List<com.editora.text.ColorChoice>> cb) {
        outline.colorPresentations(file, picked, cb);
    }

    /** See {@link LspDocumentSymbols#selectionRanges}. */
    public void selectionRanges(Path file, int line, int character, int[] lineStarts, Consumer<List<int[]>> cb) {
        outline.selectionRanges(file, line, character, lineStarts, cb);
    }

    /**
     * A project-wide symbol match ({@code workspace/symbol}): name + container + lowercased kind + location. A
     * symbol inside a JDK or dependency class (jdtls answers those under {@code jdt://}) has no {@code file};
     * {@code libraryUri} carries its URI and it opens as library source.
     *
     * <p>A symbol the server sent with a URI-only location ({@code workspaceSymbol/resolve} on offer) is at line 0
     * until resolved: {@code unresolved} carries what resolving needs, and {@link LspManager#resolveWorkspaceSymbol}
     * turns it into one with its real position when the user picks it.
     */
    public record WorkspaceSymbolMatch(
            String name,
            String container,
            String kind,
            @Nullable Path file,
            int line,
            int character,
            @Nullable String libraryUri,
            @Nullable Unresolved unresolved) {

        public WorkspaceSymbolMatch(String name, String container, String kind, Path file, int line, int character) {
            this(name, container, kind, file, line, character, null, null);
        }

        public WorkspaceSymbolMatch(
                String name,
                String container,
                String kind,
                @Nullable Path file,
                int line,
                int character,
                @Nullable String libraryUri) {
            this(name, container, kind, file, line, character, libraryUri, null);
        }

        /** Whether its position is still to be asked of the server ({@code workspaceSymbol/resolve}). */
        public boolean needsResolve() {
            return unresolved != null;
        }

        /** This match at {@code line}:{@code character}, resolved. */
        WorkspaceSymbolMatch at(int line, int character) {
            return new WorkspaceSymbolMatch(name, container, kind, file, line, character, libraryUri, null);
        }

        /** Whether this is a library symbol (no file of its own). */
        public boolean isLibrary() {
            return file == null;
        }

        /**
         * Where it is, for a picker row: the file name, or the JDK module / jar of a library symbol
         * ({@code jdt://contents/java.base/java.util/ArrayList.class} → {@code java.base}).
         */
        public String locationLabel() {
            if (file != null) {
                return String.valueOf(file.getFileName());
            }
            String uri = libraryUri == null ? "" : libraryUri;
            String rest =
                    uri.startsWith(JDT_SCHEME + "contents/") ? uri.substring((JDT_SCHEME + "contents/").length()) : "";
            int slash = rest.indexOf('/');
            String head = slash > 0 ? rest.substring(0, slash) : classFileTitle(uri);
            return URLDecoder.decode(head, StandardCharsets.UTF_8);
        }
    }

    /** See {@link LspDocumentSymbols#supportsWorkspaceSymbols}. */
    public boolean supportsWorkspaceSymbols(Path file) {
        return outline.supportsWorkspaceSymbols(file);
    }

    /**
     * What resolving a range-less workspace symbol needs: the server's own symbol (its {@code data} included) and
     * the session that sent it. Opaque outside this package.
     */
    public static final class Unresolved {
        final org.eclipse.lsp4j.WorkspaceSymbol symbol;
        final LanguageServerSession session;

        Unresolved(org.eclipse.lsp4j.WorkspaceSymbol symbol, LanguageServerSession session) {
            this.symbol = symbol;
            this.session = session;
        }
    }

    /** See {@link LspDocumentSymbols#workspaceSymbols}. */
    public void workspaceSymbols(Path anchorFile, String query, Consumer<List<WorkspaceSymbolMatch>> cb) {
        outline.workspaceSymbols(anchorFile, query, cb);
    }

    /** See {@link LspDocumentSymbols#streamWorkspaceSymbols}. */
    public Runnable streamWorkspaceSymbols(
            Path anchorFile,
            String query,
            Consumer<List<WorkspaceSymbolMatch>> partial,
            Consumer<List<WorkspaceSymbolMatch>> done) {
        return outline.streamWorkspaceSymbols(anchorFile, query, partial, done);
    }

    /** See {@link LspDocumentSymbols#resolveWorkspaceSymbol}. */
    public void resolveWorkspaceSymbol(WorkspaceSymbolMatch match, Consumer<WorkspaceSymbolMatch> cb) {
        LspDocumentSymbols.resolveWorkspaceSymbol(match, cb);
    }

    /** See {@link LspDocumentSymbols#resolveWorkspaceSymbols}. */
    public void resolveWorkspaceSymbols(List<WorkspaceSymbolMatch> matches, Consumer<List<WorkspaceSymbolMatch>> cb) {
        LspDocumentSymbols.resolveWorkspaceSymbols(matches, cb);
    }

    /** See {@link LspDocumentSymbols#javaLibraryTypes}. */
    public void javaLibraryTypes(@Nullable Path underRoot, String query, Consumer<List<WorkspaceSymbolMatch>> cb) {
        outline.javaLibraryTypes(underRoot, query, cb);
    }

    /** See {@link SemanticTokenRequests#supportsSemanticTokens}. */
    public boolean supportsSemanticTokens(Path file) {
        RemoteDocument r = remote(file);
        if (r != null) {
            return r.supports(RemoteDocument.Feature.SEMANTIC_TOKENS);
        }
        return semanticTokens.supportsSemanticTokens(file);
    }

    /** True if an LSP {@code Either<Boolean, ?>} capability is present (right form) or explicitly true. */
    static boolean eitherTrue(Either<Boolean, ?> e) {
        return e != null && (e.isRight() || Boolean.TRUE.equals(e.getLeft()));
    }

    /** See {@link LspDiagnostics#diagnosticGenerationEntries}. */
    int diagnosticGenerationEntries() {
        return diagnostics.diagnosticGenerationEntries();
    }

    /** See {@link SemanticTokenRequests#wholeDocumentTokensCurrent}. */
    public boolean wholeDocumentTokensCurrent(Path file) {
        if (remote(file) != null) {
            return false; // asked again over each range: nothing is cached for the whole document
        }
        return semanticTokens.wholeDocumentTokensCurrent(file);
    }

    /** See {@link SemanticTokenRequests#requestSemanticTokens}. */
    public void requestSemanticTokens(
            Path file,
            int startLine,
            int endLine,
            int lineCount,
            int lastLineLength,
            Consumer<List<SemanticToken>> cb) {
        RemoteDocument r = remote(file);
        if (r != null) {
            r.semanticTokens(startLine, endLine, cb);
            return;
        }
        semanticTokens.requestSemanticTokens(file, startLine, endLine, lineCount, lastLineLength, cb);
    }

    /** See {@link LspAssists#hover}. */
    public void hover(Path file, int line, int character, Consumer<String> cb) {
        RemoteDocument r = remote(file);
        if (r != null) {
            r.hover(line, character, cb, failure -> cb.accept(""));
            return;
        }
        assists.hover(file, line, character, cb);
    }

    /** See {@link LspAssists#hover}. */
    public void hover(Path file, int line, int character, Consumer<String> cb, Consumer<String> onFailure) {
        RemoteDocument r = remote(file);
        if (r != null) {
            r.hover(line, character, cb, onFailure);
            return;
        }
        assists.hover(file, line, character, cb, onFailure);
    }

    /** See {@link LspAssists#hoverAt}. */
    public void hoverAt(
            Path anchor,
            @Nullable String documentUri,
            int line,
            int character,
            Consumer<String> cb,
            Consumer<String> onFailure) {
        RemoteDocument r = remote(anchor);
        if (r != null) {
            if (documentUri == null) {
                r.hover(line, character, cb, onFailure);
            } else {
                Platform.runLater(() -> cb.accept(""));
            }
            return;
        }
        assists.hoverAt(anchor, documentUri, line, character, cb, onFailure);
    }

    /** See {@link LspNavigationRequests#definition}. */
    public void definition(Path file, int line, int character, Consumer<List<Target>> cb) {
        RemoteDocument r = remote(file);
        if (r != null) {
            r.targets(RemoteDocument.Feature.DEFINITION, line, character, cb);
            return;
        }
        navigation.definition(file, line, character, cb);
    }

    /** See {@link LspNavigationRequests#definition}. */
    public void definition(
            Path file, int line, int character, Consumer<List<Target>> cb, @Nullable Consumer<String> onError) {
        RemoteDocument r = remote(file);
        if (r != null) {
            r.targets(RemoteDocument.Feature.DEFINITION, line, character, cb);
            return;
        }
        navigation.definition(file, line, character, cb, onError);
    }

    /** See {@link LspNavigationRequests#definitionProbe}. */
    public void definitionProbe(Path file, int line, int character, Consumer<Boolean> found) {
        RemoteDocument r = remote(file);
        if (r != null) {
            r.targets(RemoteDocument.Feature.DEFINITION, line, character, t -> found.accept(!t.isEmpty()));
            return;
        }
        navigation.definitionProbe(file, line, character, found);
    }

    /** See {@link LspNavigationRequests#definitionAt}. */
    public void definitionAt(
            Path anchorFile, @Nullable String documentUri, int line, int character, Consumer<List<Target>> cb) {
        navigation.definitionAt(anchorFile, documentUri, line, character, cb);
    }

    /** See {@link LspNavigationRequests#implementation}. */
    public void implementation(Path file, int line, int character, Consumer<List<Target>> cb) {
        RemoteDocument r = remote(file);
        if (r != null) {
            r.targets(RemoteDocument.Feature.IMPLEMENTATION, line, character, cb);
            return;
        }
        navigation.implementation(file, line, character, cb);
    }

    /** See {@link LspNavigationRequests#implementationAt}. */
    public void implementationAt(
            Path anchor, @Nullable String documentUri, int line, int character, Consumer<List<Target>> cb) {
        RemoteDocument r = remote(anchor);
        if (r != null) {
            remoteTargets(r, documentUri, RemoteDocument.Feature.IMPLEMENTATION, line, character, cb);
            return;
        }
        navigation.implementationAt(anchor, documentUri, line, character, cb);
    }

    /** See {@link LspNavigationRequests#implementationAt}. */
    public void implementationAt(
            Path anchor,
            @Nullable String documentUri,
            int line,
            int character,
            Consumer<List<Target>> cb,
            @Nullable Consumer<String> onError) {
        RemoteDocument r = remote(anchor);
        if (r != null) {
            remoteTargets(r, documentUri, RemoteDocument.Feature.IMPLEMENTATION, line, character, cb);
            return;
        }
        navigation.implementationAt(anchor, documentUri, line, character, cb, onError);
    }

    /** See {@link LspNavigationRequests#typeDefinition}. */
    public void typeDefinition(Path file, int line, int character, Consumer<List<Target>> cb) {
        RemoteDocument r = remote(file);
        if (r != null) {
            r.targets(RemoteDocument.Feature.TYPE_DEFINITION, line, character, cb);
            return;
        }
        navigation.typeDefinition(file, line, character, cb);
    }

    /** See {@link LspNavigationRequests#typeDefinitionAt}. */
    public void typeDefinitionAt(
            Path anchor, @Nullable String documentUri, int line, int character, Consumer<List<Target>> cb) {
        RemoteDocument r = remote(anchor);
        if (r != null) {
            remoteTargets(r, documentUri, RemoteDocument.Feature.TYPE_DEFINITION, line, character, cb);
            return;
        }
        navigation.typeDefinitionAt(anchor, documentUri, line, character, cb);
    }

    /** See {@link LspNavigationRequests#typeDefinitionAt}. */
    public void typeDefinitionAt(
            Path anchor,
            @Nullable String documentUri,
            int line,
            int character,
            Consumer<List<Target>> cb,
            @Nullable Consumer<String> onError) {
        RemoteDocument r = remote(anchor);
        if (r != null) {
            remoteTargets(r, documentUri, RemoteDocument.Feature.TYPE_DEFINITION, line, character, cb);
            return;
        }
        navigation.typeDefinitionAt(anchor, documentUri, line, character, cb, onError);
    }

    /** See {@link LspNavigationRequests#superMethodAt}. */
    public void superMethodAt(
            Path anchor,
            @Nullable String documentUri,
            int line,
            int character,
            Consumer<List<Target>> cb,
            @Nullable Consumer<String> onError) {
        navigation.superMethodAt(anchor, documentUri, line, character, cb, onError);
    }

    /** See {@link LspNavigationRequests#supportsSuperMethod}. */
    public boolean supportsSuperMethod(Path file) {
        return navigation.supportsSuperMethod(file);
    }

    /** See {@link LspNavigationRequests#declaration}. */
    public void declaration(Path file, int line, int character, Consumer<List<Target>> cb) {
        RemoteDocument r = remote(file);
        if (r != null) {
            r.targets(RemoteDocument.Feature.DECLARATION, line, character, cb);
            return;
        }
        navigation.declaration(file, line, character, cb);
    }

    /** See {@link LspNavigationRequests#declarationAt}. */
    public void declarationAt(
            Path anchor, @Nullable String documentUri, int line, int character, Consumer<List<Target>> cb) {
        RemoteDocument r = remote(anchor);
        if (r != null) {
            remoteTargets(r, documentUri, RemoteDocument.Feature.DECLARATION, line, character, cb);
            return;
        }
        navigation.declarationAt(anchor, documentUri, line, character, cb);
    }

    /** See {@link LspNavigationRequests#declarationAt}. */
    public void declarationAt(
            Path anchor,
            @Nullable String documentUri,
            int line,
            int character,
            Consumer<List<Target>> cb,
            @Nullable Consumer<String> onError) {
        RemoteDocument r = remote(anchor);
        if (r != null) {
            remoteTargets(r, documentUri, RemoteDocument.Feature.DECLARATION, line, character, cb);
            return;
        }
        navigation.declarationAt(anchor, documentUri, line, character, cb, onError);
    }

    /** See {@link LspNavigationRequests#supportsImplementation}. */
    public boolean supportsImplementation(Path file) {
        RemoteDocument r = remote(file);
        if (r != null) {
            return r.supports(RemoteDocument.Feature.IMPLEMENTATION);
        }
        return navigation.supportsImplementation(file);
    }

    /** See {@link LspNavigationRequests#supportsTypeDefinition}. */
    public boolean supportsTypeDefinition(Path file) {
        RemoteDocument r = remote(file);
        if (r != null) {
            return r.supports(RemoteDocument.Feature.TYPE_DEFINITION);
        }
        return navigation.supportsTypeDefinition(file);
    }

    /** See {@link LspNavigationRequests#supportsDeclaration}. */
    public boolean supportsDeclaration(Path file) {
        RemoteDocument r = remote(file);
        if (r != null) {
            return r.supports(RemoteDocument.Feature.DECLARATION);
        }
        return navigation.supportsDeclaration(file);
    }

    /** See {@link LspNavigationRequests#documentLinkTarget}. */
    public void documentLinkTarget(Path file, int line, int character, Consumer<HtmlLinks.@Nullable Target> cb) {
        navigation.documentLinkTarget(file, line, character, cb);
    }

    /** See {@link LspNavigationRequests#lastMissingInclude}. */
    public @Nullable String lastMissingInclude() {
        return navigation.lastMissingInclude();
    }

    // --- Code actions / quick fixes (#670) ------------------------------------------------------

    /**
     * A code action resolved for a preview and not applied (an agent's {@code apply_code_action} with {@code dry_run},
     * or before the user is asked): the action as resolved, to apply without asking the server again; its edit drafted
     * against the documents as the server had them (null when it has none); the title of the command it also runs
     * (null for none: what a command changes is known only once it runs); and why it could not be resolved (null when
     * it was).
     */
    public record ResolvedAction(
            CodeActionItem item,
            WorkspaceEditMapper.@Nullable Mapped mapped,
            @Nullable String commandTitle,
            @Nullable String failure) {}

    /** See {@link LspCodeActions#resolveForPreview}. */
    public void resolveCodeActionForPreview(Path file, CodeActionItem item, Consumer<ResolvedAction> cb) {
        codeActions.resolveForPreview(file, item, cb);
    }

    /** A code action offered by the server: display fields + the opaque lsp4j payload ({@code raw}) handed
     *  back to {@link #applyCodeAction}. {@code kind} is the LSP kind ({@code quickfix}, {@code source.…})
     *  or empty; {@code preferred} marks the server's recommended fix (listed first). */
    public record CodeActionItem(
            String title,
            String kind,
            boolean preferred,
            Object raw,
            Map<Path, String> expectedDocuments,
            long requestedAtMillis) {
        public CodeActionItem(String title, String kind, boolean preferred, Object raw) {
            this(title, kind, preferred, raw, Map.of(), 0);
        }

        /** What an edit this action carries (or resolves to) was computed against. */
        EditBasis basis(WireUris uris) {
            return new EditBasis(expectedDocuments, requestedAtMillis, uris);
        }
    }

    /** The command id an opaque code-action payload carries, or null (#741). */
    public static @Nullable String commandIdOf(Object raw) {
        Command cmd = commandOf(raw);
        return cmd == null ? null : cmd.getCommand();
    }

    /** The single argument a {@code java.action.*Prompt} command carries — the original
     *  {@code CodeActionParams}, which the follow-up {@code java/…} requests are addressed with (#741). */
    public static @Nullable Object commandArgument(Object raw) {
        Command cmd = commandOf(raw);
        List<Object> args = cmd == null ? null : cmd.getArguments();
        return args == null || args.isEmpty() ? null : args.get(0);
    }

    /** Every argument of the command an opaque code-action payload carries, as JSON; empty without one. */
    public static List<JsonElement> commandArguments(Object raw) {
        Command cmd = commandOf(raw);
        List<Object> args = cmd == null ? null : cmd.getArguments();
        if (args == null) {
            return List.of();
        }
        List<JsonElement> out = new ArrayList<>();
        for (Object arg : args) {
            out.add(arg == null ? JsonNull.INSTANCE : asJson(arg));
        }
        return out;
    }

    private static org.eclipse.lsp4j.@Nullable Command commandOf(Object raw) {
        if (raw instanceof Command cmd) {
            return cmd;
        }
        if (raw instanceof CodeAction action) {
            return action.getCommand();
        }
        return null;
    }

    /** See {@link LspDiagnostics#rawDiagnosticsFor}. */
    List<Diagnostic> rawDiagnosticsFor(Path file) {
        return diagnostics.rawDiagnosticsFor(file);
    }

    /** See {@link LspCodeActions#codeActions}. */
    public void codeActions(
            Path file, int startLine, int startChar, int endLine, int endChar, Consumer<List<CodeActionItem>> cb) {
        codeActions.codeActions(file, startLine, startChar, endLine, endChar, cb);
    }

    /** See {@link LspCodeActions#codeActions}. */
    public void codeActions(
            Path file,
            int startLine,
            int startChar,
            int endLine,
            int endChar,
            @Nullable List<String> only,
            Consumer<List<CodeActionItem>> cb) {
        codeActions.codeActions(file, startLine, startChar, endLine, endChar, only, cb);
    }

    /** See {@link LspCodeActions#codeActionsFor}. */
    public void codeActionsFor(Path file, Diagnostic diagnostic, Consumer<List<CodeActionItem>> cb) {
        codeActions.codeActionsFor(file, diagnostic, cb);
    }

    /** See {@link LspCodeActions#applyCodeAction}. */
    public void applyCodeAction(Path file, Object raw, Consumer<Boolean> cb) {
        codeActions.applyCodeAction(file, raw, cb);
    }

    /** See {@link LspCodeActions#lastCodeActionFailure}. */
    public @Nullable String lastCodeActionFailure() {
        return codeActions.lastCodeActionFailure();
    }

    /** See {@link LspCodeActions#lastEditUnresolvedUri}. */
    public @Nullable String lastEditUnresolvedUri() {
        return codeActions.lastEditUnresolvedUri();
    }

    /** See {@link LspCodeActions#lastCodeActionEmpty}. */
    public boolean lastCodeActionEmpty() {
        return codeActions.lastCodeActionEmpty();
    }

    /** See {@link LspCodeActions#applyCodeAction}. */
    public void applyCodeAction(Path file, CodeActionItem item, Consumer<Boolean> cb) {
        codeActions.applyCodeAction(file, item, cb);
    }

    /** See {@link LspCodeActions#setApplyEditHandler}. */
    public void setApplyEditHandler(BiConsumer<WorkspaceEditMapper.Mapped, Consumer<Boolean>> handler) {
        codeActions.setApplyEditHandler(handler);
    }

    /** Why a request failed, as {@code onError} callbacks hear it: {@code "timeout"}, or the server's message. */
    public static String failureReason(Throwable error) {
        Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
        return cause instanceof TimeoutException ? "timeout" : String.valueOf(cause.getMessage());
    }

    /** See {@link LspNavigationRequests#references}. */
    public void references(Path file, int line, int character, Consumer<List<Target>> cb) {
        RemoteDocument r = remote(file);
        if (r != null) {
            r.targets(RemoteDocument.Feature.REFERENCES, line, character, cb);
            return;
        }
        navigation.references(file, line, character, cb);
    }

    /** See {@link LspNavigationRequests#references}. */
    public void references(
            Path file, int line, int character, Consumer<List<Target>> cb, @Nullable Consumer<String> onError) {
        RemoteDocument r = remote(file);
        if (r != null) {
            r.targets(RemoteDocument.Feature.REFERENCES, line, character, cb);
            return;
        }
        navigation.references(file, line, character, cb, onError);
    }

    /** See {@link LspNavigationRequests#referencesAt}. */
    public void referencesAt(
            Path anchor,
            @Nullable String documentUri,
            int line,
            int character,
            Consumer<List<Target>> cb,
            @Nullable Consumer<String> onError) {
        RemoteDocument r = remote(anchor);
        if (r != null) {
            remoteTargets(r, documentUri, RemoteDocument.Feature.REFERENCES, line, character, cb);
            return;
        }
        navigation.referencesAt(anchor, documentUri, line, character, cb, onError);
    }

    /** See {@link LspAssists#triggerCharacters}. */
    public Set<Character> triggerCharacters(Path file) {
        RemoteDocument r = remote(file);
        if (r != null) {
            return r.triggerCharacters();
        }
        return assists.triggerCharacters(file);
    }

    /**
     * Whether a folder is trusted to supply code a language server loads — today the project-local
     * TypeScript SDK handed to astro-ls. The same per-folder record that gates project LSP commands; nothing
     * is trusted until the coordinator installs the real check.
     */
    private volatile Predicate<Path> folderTrust = folder -> false;

    public void setFolderTrust(Predicate<Path> trust) {
        this.folderTrust = trust == null ? folder -> false : trust;
    }

    /**
     * Told (on the FX thread) when jdtls starts on a folder that is not trusted and has a Maven or Gradle build it
     * therefore did not load (see {@link UntrustedBuilds}).
     */
    private volatile BiConsumer<String, Path> onBuildNotLoaded = (id, root) -> {};

    public void setOnBuildNotLoaded(BiConsumer<String, Path> callback) {
        this.onBuildNotLoaded = callback == null ? (id, root) -> {} : callback;
    }

    /** Whether the server serving {@code file} started without the folder's build because it is not trusted. */
    public boolean buildNotLoaded(@Nullable Path file) {
        LanguageServerSession s = file == null || !servable(file) ? null : sessionByDocUri.get(uri(file));
        return s != null && s.buildNotLoaded();
    }

    /**
     * After a trust decision (here or in another window): stops each server that loads a project's build
     * ({@link UntrustedBuilds#gated}) whose folder's trust no longer matches the one it started with — a jdtls that
     * started without its build on a folder now trusted, and any of them on a folder no longer trusted. True when
     * one stopped; the caller opens their files again, which starts them as the trust now says. A server that
     * started untrusted with no build to load (a loose file's) has nothing to gain and keeps running. A grant waits
     * for a debug session running inside the server ({@link #setOnDeferredRestart} hears when it has run); a revoke
     * does not.
     */
    public boolean restartForTrust() {
        List<Map.Entry<String, Path>> stale = new ArrayList<>();
        List<Map.Entry<String, Path>> granted = new ArrayList<>();
        sessionsByRoot.forEach((key, session) -> {
            String id = session.serverId();
            if (!UntrustedBuilds.gated(id)) {
                return;
            }
            boolean trusted = folderTrust.test(session.root());
            if (trusted && session.folderCount() > 1) {
                // every root that joined it was trusted then (joinableSession): one revoked stops it, too
                trusted = session.folderRoots().stream().allMatch(folderTrust);
            }
            boolean wasTrusted = session.startedTrusted();
            if (wasTrusted && !trusted) {
                stale.add(Map.entry(id, session.root())); // the Path itself: a remote root is not on this disk
            } else if (!wasTrusted && trusted && session.buildImportsOff()) {
                granted.add(Map.entry(id, session.root()));
            }
        });
        // A revoke stops the server at once, a debug session inside it or not: trust beats a debug session. A grant
        // only adds what the server may load, so it waits for one to end (M1).
        stale.forEach(e -> shutdownServerAt(e.getKey(), e.getValue()));
        granted.forEach(e -> stopUnlessDebugged(e.getKey(), e.getValue()));
        return !stale.isEmpty() || !granted.isEmpty();
    }

    /** Told when a Java server starts on a second workspace for a project another window already serves. */
    private volatile BiConsumer<String, Path> onSecondServer = (id, root) -> {};

    public void setOnSecondServer(BiConsumer<String, Path> callback) {
        this.onSecondServer = callback == null ? (id, root) -> {} : callback;
    }

    /** Told (on the FX thread) that a server was <b>not started</b> because it would need untrusted code. */
    private volatile BiConsumer<String, Path> onStartWithheld = (id, root) -> {};

    /** Notified (FX thread) with the root, the folder's own TypeScript version and the running one. */
    public interface TypeScriptVersionListener {
        void folderTypeScriptIgnored(Path root, String folderVersion, String runningVersion);
    }

    private volatile TypeScriptVersionListener onFolderTypeScriptIgnored = (r, f, v) -> {};

    /** See {@link TypeScriptVersionListener}: an untrusted folder's own TypeScript of another major is not run. */
    public void setOnFolderTypeScriptIgnored(TypeScriptVersionListener callback) {
        this.onFolderTypeScriptIgnored = callback == null ? (r, f, v) -> {} : callback;
    }

    public void setOnStartWithheld(BiConsumer<String, Path> callback) {
        this.onStartWithheld = callback == null ? (id, root) -> {} : callback;
    }

    /**
     * Told (on the FX thread) that a server's start failed — its command could not be run, or a remote
     * host's connection broke mid-start. Not a crash, so nothing restarts it. {@code accept(serverId, root)}.
     */
    private volatile BiConsumer<String, Path> onStartFailed = (id, root) -> {};

    public void setOnStartFailed(BiConsumer<String, Path> callback) {
        this.onStartFailed = callback == null ? (id, root) -> {} : callback;
    }

    /** Told (on the FX thread) why a server whose command exists is not running; see {@link StartRefusal}. */
    public interface StartRefusedListener {
        void refused(String serverId, Path root, StartRefusal refusal);
    }

    private volatile StartRefusedListener onStartRefused = (id, root, why) -> {};

    /** Told (FX thread) of a server that ran out of memory: it was ended and is not restarted. */
    private volatile BiConsumer<String, Path> onOutOfMemory = (id, root) -> {};

    /**
     * Sets the callback for a server that ran out of memory (tsserver at its heap limit): the session has ended, is not
     * restarted, and no crash notice follows. Called once per root it served, on the FX thread.
     */
    public void setOnOutOfMemory(BiConsumer<String, Path> callback) {
        this.onOutOfMemory = callback == null ? (id, root) -> {} : callback;
    }

    /** tsserver's heap limit as set, in MiB (0 = Node's default). */
    public int typeScriptMaxMemory() {
        return typeScriptMaxMemory;
    }

    public void setOnStartRefused(StartRefusedListener callback) {
        this.onStartRefused = callback == null ? (id, root, why) -> {} : callback;
    }

    /** See {@link NodeServerPaths#typeScriptServerExecutable}. */
    public static @Nullable Path typeScriptServerExecutable(List<String> command) {
        return NodeServerPaths.typeScriptServerExecutable(command);
    }

    /** See {@link NodeServerPaths#findTypeScriptSdk}. */
    public static @Nullable Path findTypeScriptSdk(@Nullable Path start, @Nullable Path ceiling) {
        return NodeServerPaths.findTypeScriptSdk(start, ceiling);
    }

    /** See {@link LspDiagnostics#setOnDiagnosticsUnchanged}. */
    public void setOnDiagnosticsUnchanged(Consumer<Path> handler) {
        diagnostics.setOnDiagnosticsUnchanged(handler);
    }

    /** See {@link LspDiagnostics#pullDiagnostics}. */
    public void pullDiagnostics(Path file) {
        if (remote(file) != null) {
            return;
        }
        diagnostics.pullDiagnostics(file);
    }

    /**
     * Final shutdown for a window that is closing: stops every server and makes the manager terminal.
     *
     * <p>{@link #shutdownAll} alone is not enough for that. It is also the restart/disable primitive, so it
     * leaves the manager usable — and a callback that lands after the window closed (a detection probe, a
     * settings apply, a crash-restart) would then open a document and fork a server nothing owns or will
     * ever stop. After this, {@link #openDocument}, {@link #configure} and {@link #detect} do nothing.
     */
    public void close() {
        MANAGERS.remove(this);
        closed = true;
        enabled = false;
        XmlServerSettings.unlisten(catalogLearned);
        watching.closeRootWatchers();
        pythonLibraries.close();
        shutdownAll(); // clears the table, pending evictions included
        detectExec.shutdown();
        startExec.shutdown();
        SHADOW_WORK.execute(
                () -> { // after the stand-ins' own deletes, off the FX thread (PERF-01)
                    synchronized (javaScriptShadows) {
                        if (javaScriptShadowRoot != null) {
                            try {
                                Files.deleteIfExists(javaScriptShadowRoot);
                            } catch (IOException | RuntimeException ignored) {
                                // a temporary folder
                            }
                        }
                    }
                });
    }

    /** Whether {@link #close()} ran. */
    public boolean isClosed() {
        return closed;
    }

    /**
     * Stops this window's servers (best-effort) and clears all routing state. A Java server another window
     * still uses keeps running for it; this window only leaves it.
     */
    public void shutdownAll() {
        endAll(false);
    }

    /** Restarts every server this window uses: one it shares with another window is stopped for both. */
    public void restartAll() {
        endAll(true);
    }

    private void endAll(boolean everywhere) {
        Map<String, LanguageServerSession> sessions = new HashMap<>(sessionsByRoot);
        if (!everywhere) {
            sessions.entrySet().removeIf(e -> leaveShared(e.getKey(), e.getValue()));
        }
        // Before they stop: this window's own drop must not read as another's. Every trace goes, the loans, leases
        // and pending evictions too (L14).
        settleLoans(table.takeLoans());
        table.clear();
        companions.clear();
        workspaceDiagnostics.stopAll();
        diagnostics.rawDiagnostics.clear();
        diagnostics.shownDiagnostics.clear();
        semanticTokens.semanticTokenState.clear();
        semanticTokens.semanticRequestGeneration.clear();
        semanticTokens.wholeDocumentTokens.clear();
        latest.clear();
        diagnostics.diagnosticRequestGeneration.clear();
        codeActions.pendingApplyExpected.clear();
        List<Path> shadows = List.copyOf(javaScriptShadows.values());
        javaScriptShadows.clear();
        scriptOpens.clear();
        SHADOW_WORK.execute(() -> shadows.forEach(LspManager::deleteJavaScriptShadow));
        sessions.forEach(this::disposeDeliberately);
    }

    /**
     * Shuts down every started session whose folder's tools now run somewhere else than where it was started:
     * a folder bound to a container, or released from one, or a host whose agreement was withdrawn. Its
     * documents are reopened on the right server by the next sync. Deliberate: no crash notice. Returns
     * whether any was.
     */
    public boolean shutdownSessionsOnAnotherTarget() {
        boolean any = false;
        for (var e : List.copyOf(sessionsByRoot.entrySet())) {
            LanguageServerSession s = e.getValue();
            String started = s.targetId();
            if (started != null && !started.equals(ExecTargets.forPath(s.root()).id())) {
                disposeDeliberately(e.getKey(), s); // dropped from the table before it stops
                any = true;
            }
        }
        return any;
    }

    /**
     * Stops {@code serverId}'s sessions on folders that are no longer trusted (a revoke, here or in another window):
     * the pom server must not keep resolving a folder's poms once its trust is gone. At once, a debug session inside
     * it or not: a revoke never waits (M1).
     */
    public void shutdownUntrusted(String serverId) {
        String prefix = sessionKeyPrefix(serverId);
        List<Path> untrusted = new ArrayList<>();
        sessionsByRoot.forEach((key, session) -> {
            if (key.startsWith(prefix) && !folderTrust.test(session.root())) {
                untrusted.add(session.root());
            }
        });
        untrusted.forEach(root -> shutdownServerAt(serverId, root));
    }

    /** Shuts down every session for {@code serverId} (e.g. when that server's per-server toggle goes off). */
    public void shutdownServer(String serverId) {
        shutdownServerAt(serverId, null);
    }

    /**
     * Stops {@code serverId}'s session on {@code root} only (null: on every root). Re-importing one project that did
     * not import restarted every Java server in the window, the healthy projects' too.
     */
    public void shutdownServerAt(String serverId, @Nullable Path root) {
        String prefix = sessionKeyPrefix(serverId);
        Path only = root == null ? null : root.toAbsolutePath().normalize();
        for (var e : List.copyOf(sessionsByRoot.entrySet())) {
            if (e.getKey().startsWith(prefix)
                    && (only == null
                            || only.equals(e.getValue().root().toAbsolutePath().normalize()))) {
                disposeDeliberately(e.getKey(), e.getValue()); // dropped from the table before it stops
            }
        }
    }

    // --- Internals -----------------------------------------------------------------------------

    /** Whether Problems shows the whole project, which Pyright then checks file by file. */
    private volatile boolean pythonWholeProject;

    /**
     * Says whether the consumer only shows diagnostics for open documents (the Problems window's default
     * scope). It then never sees a publish for any other file. Off by default: everything is delivered.
     */
    public void setOpenDocumentDiagnosticsOnly(boolean openDocumentsOnly) {
        diagnostics.openDocumentDiagnosticsOnly = openDocumentsOnly;
        pythonWholeProject = !openDocumentsOnly;
        if (openDocumentsOnly) {
            workspaceDiagnostics.stopAll(); // a server holding the request open is told to stop
        }
        for (LanguageServerSession s : sessionsByRoot.values()) {
            if (PYTHON_SERVER_ID.equals(s.serverId())) {
                // Pyright checks the closed files too (B105): it then registers workspace diagnostics, and that
                // registration asks for them.
                s.setPythonWorkspaceDiagnostics(!openDocumentsOnly);
            }
            if (!openDocumentsOnly) {
                workspaceDiagnostics.request(s, false, Duration.ZERO);
            }
        }
    }

    /** Whether the server of {@code file} reports the whole workspace's diagnostics on request ({@code workspace/diagnostic}). */
    public boolean workspaceDiagnosticsFor(@Nullable Path file) {
        LanguageServerSession s = file == null ? null : sessionFor(file);
        return s != null && !s.isDisposed() && WorkspaceDiagnosticReports.supported(s.capabilities());
    }

    /**
     * Asks the server of {@code file} for the whole workspace's diagnostics afresh, cancelling a request it holds
     * open (Build Workspace on a pull server). A no-op unless {@link #workspaceDiagnosticsFor} says yes.
     */
    public void refreshWorkspaceDiagnostics(@Nullable Path file) {
        if (file != null) {
            workspaceDiagnostics.request(sessionFor(file), true, Duration.ZERO);
        }
    }

    /** Test seam: the workspace-diagnostics state of the server of {@code file}, or null when it is not asked. */
    WorkspaceDiagnostics.@Nullable State workspaceDiagnosticsStateForTest(Path file) {
        LanguageServerSession s = sessionFor(file);
        return s == null ? null : workspaceDiagnostics.stateForTest(s);
    }

    /**
     * Whether diagnostics on {@code file} are the project's rather than one file's: on its folder (jdtls: the
     * expected JDK is missing, the compliance level does not match) or its build file. They are listed whatever
     * Problems shows, so they must not be dropped with the closed files'.
     */
    public static boolean projectLevel(@Nullable Path file) {
        if (file == null || Vfs.isRemote(file)) {
            return false;
        }
        String name = file.getFileName() == null ? "" : file.getFileName().toString();
        return name.equals("pom.xml")
                || name.equals("build.gradle")
                || name.equals("build.gradle.kts")
                || name.equals("settings.gradle")
                || name.equals("settings.gradle.kts")
                || isFolder(file);
    }

    /** Whether each path diagnostics arrived on is a folder: looked at on the reader thread, kept for the FX one. */
    private static final Map<Path, Boolean> FOLDERS = new ConcurrentHashMap<>();

    /**
     * Whether {@code file} is a folder. Off the FX thread it looks and keeps the answer; on it it answers what was
     * kept, and "not a folder" for a path no reader thread looked at (a file's diagnostics, which is what a path
     * the server published for usually is) (PERF-01, Pauta 6.2.0). Every publish is looked at on its reader thread
     * before it reaches the FX thread ({@code LspDiagnostics}).
     */
    public static boolean isFolder(Path file) {
        Path key = file.toAbsolutePath().normalize();
        Boolean kept = FOLDERS.get(key);
        if (kept != null) {
            return kept;
        }
        if (Platform.isFxApplicationThread()) {
            return false;
        }
        BlockingSites.enter("LspManager.projectLevel");
        boolean folder = Files.isDirectory(key);
        if (FOLDERS.size() > 4096) {
            FOLDERS.clear();
        }
        FOLDERS.put(key, folder);
        return folder;
    }

    /** See {@link JdtlsCommands#jdtlsGenerateCandidates}. */
    public void jdtlsGenerateCandidates(
            Path file, JdtlsGenerate.Kind kind, Object actionParams, Consumer<JdtlsGenerate.Plan> cb) {
        jdtls.jdtlsGenerateCandidates(file, kind, actionParams, cb);
    }

    /** See {@link JdtlsCommands#jdtlsGenerateApply}. */
    public void jdtlsGenerateApply(
            Path file,
            JdtlsGenerate.Kind kind,
            Object actionParams,
            JsonElement checkResponse,
            Map<Path, String> expectedAtAction,
            List<JdtlsGenerate.Candidate> chosen,
            Consumer<Boolean> cb) {
        jdtls.jdtlsGenerateApply(file, kind, actionParams, checkResponse, expectedAtAction, chosen, cb);
    }

    /** See {@link JdtlsCommands#jdtlsGenerateApply}. */
    public void jdtlsGenerateApply(
            Path file,
            JdtlsGenerate.Kind kind,
            Object actionParams,
            JsonElement checkResponse,
            Map<Path, String> expectedAtAction,
            List<JdtlsGenerate.Candidate> chosen,
            @Nullable List<JdtlsGenerate.Candidate> chosenConstructors,
            Consumer<Boolean> cb) {
        jdtls.jdtlsGenerateApply(
                file, kind, actionParams, checkResponse, expectedAtAction, chosen, chosenConstructors, cb);
    }

    /** See {@link JdtlsCommands#jdtlsRequest}. */
    public void jdtlsRequest(Path file, String method, Object params, Consumer<JsonElement> cb) {
        jdtls.jdtlsRequest(file, method, params, cb);
    }

    /** See {@link JdtlsCommands#jdtlsApplyEdit}. */
    public void jdtlsApplyEdit(
            Path file,
            String method,
            Object params,
            Map<Path, String> expectedAtAction,
            BiConsumer<Boolean, String> cb) {
        jdtls.jdtlsApplyEdit(file, method, params, expectedAtAction, cb);
    }

    /** See {@link JdtlsCommands#jdtlsApplyEdit}. */
    public void jdtlsApplyEdit(
            Path file,
            String method,
            Object params,
            Map<Path, String> expectedAtAction,
            java.util.function.@Nullable BiConsumer<String, Runnable> confirm,
            BiConsumer<Boolean, String> cb) {
        jdtls.jdtlsApplyEdit(file, method, params, expectedAtAction, confirm, cb);
    }

    /** See {@link JdtlsCommands#jdtlsApplyEdit}. */
    public void jdtlsApplyEdit(
            Path file,
            String method,
            Object params,
            Map<Path, String> expectedAtAction,
            java.util.function.@Nullable BiConsumer<String, Runnable> confirm,
            java.util.function.@Nullable Consumer<JdtlsRefactor.RenameAt> onRename,
            BiConsumer<Boolean, String> cb) {
        jdtls.jdtlsApplyEdit(file, method, params, expectedAtAction, confirm, onRename, cb);
    }

    /** See {@link JdtlsCommands#jdtlsApplyEdit}. */
    public void jdtlsApplyEdit(
            Path file,
            String method,
            Object params,
            Map<Path, String> expectedAtAction,
            java.util.function.@Nullable BiConsumer<String, Runnable> confirm,
            java.util.function.@Nullable Consumer<JdtlsRefactor.RenameAt> onRename,
            java.util.function.@Nullable BiConsumer<WorkspaceEditMapper.Mapped, Consumer<WorkspaceEditMapper.Mapped>>
                    preview,
            BiConsumer<Boolean, String> cb) {
        jdtls.jdtlsApplyEdit(file, method, params, expectedAtAction, confirm, onRename, preview, cb);
    }

    /** The raw result as gson, or null — the custom {@code java/…} requests answer as untyped JSON. */
    public static com.google.gson.@Nullable JsonElement asJson(@Nullable Object raw) {
        if (raw instanceof JsonElement json) {
            return json;
        }
        return raw == null ? null : LanguageServerSession.LSP_GSON.toJsonTree(raw);
    }

    /** See {@link JdtlsCommands#handlePasteEvent}. */
    public void handlePasteEvent(
            Path file,
            int startLine,
            int startChar,
            int endLine,
            int endChar,
            String pastedText,
            int tabSize,
            boolean insertSpaces,
            BooleanSupplier stillValid,
            Consumer<Boolean> cb) {
        jdtls.handlePasteEvent(
                file, startLine, startChar, endLine, endChar, pastedText, tabSize, insertSpaces, stillValid, cb);
    }

    /** See {@link JdtlsCommands#handlePasteEvent}. */
    public void handlePasteEvent(
            Path file,
            int startLine,
            int startChar,
            int endLine,
            int endChar,
            String pastedText,
            int tabSize,
            boolean insertSpaces,
            @Nullable Path copiedFrom,
            BooleanSupplier stillValid,
            java.util.function.@Nullable Supplier<String> current,
            boolean retry,
            Consumer<Boolean> cb) {
        jdtls.handlePasteEvent(
                file,
                startLine,
                startChar,
                endLine,
                endChar,
                pastedText,
                tabSize,
                insertSpaces,
                copiedFrom,
                stillValid,
                current,
                retry,
                cb);
    }

    /** See {@link JdtlsCommands#smartSemicolonPosition}. */
    public void smartSemicolonPosition(Path file, int line, int character, Consumer<int[]> cb) {
        jdtls.smartSemicolonPosition(file, line, character, cb);
    }

    /** See {@link JdtlsCommands#isTestFile}. */
    public void isTestFile(Path file, Consumer<Boolean> cb) {
        jdtls.isTestFile(file, cb);
    }

    /** See {@link JdtlsCommands#resolveStackTraceLocation}. */
    public void resolveStackTraceLocation(Path anchorFile, String traceLine, Consumer<String> cb) {
        jdtls.resolveStackTraceLocation(anchorFile, traceLine, cb);
    }

    /** See {@link JavaBuilds#refreshProjectDiagnostics}. */
    public void refreshProjectDiagnostics(Path file, Consumer<BuildOutcome> cb) {
        builds.refreshProjectDiagnostics(file, cb);
    }

    /**
     * The jdtls session serving {@code file}: its own when jdtls manages it, else the one whose root holds it
     * (the deepest) — a pom.xml or build.gradle belongs to the Java project beside it although another server, or
     * none, edits it. Before this, Reload and Build Project run from a pom.xml tab went to lemminx-maven (Java
     * review C2). Null when no jdtls serves the file's folder.
     */
    @Nullable
    LanguageServerSession javaSessionFor(@Nullable Path file) {
        return serverSessionFor(LspServerRegistry.JAVA_SERVER_ID, file);
    }

    /** {@code serverId}'s session serving {@code file}: its own, else the live one whose root holds it most closely. */
    @Nullable
    LanguageServerSession serverSessionFor(String serverId, @Nullable Path file) {
        LanguageServerSession own = sessionFor(file);
        if (own != null && serverId.equals(own.serverId())) {
            return own;
        }
        if (file == null) {
            return null;
        }
        Path at = file.toAbsolutePath().normalize();
        String prefix = sessionKeyPrefix(serverId);
        LanguageServerSession best = null;
        Path bestRoot = null;
        for (var entry : sessionsByRoot.entrySet()) {
            LanguageServerSession s = entry.getValue();
            if (!entry.getKey().startsWith(prefix) || s.isDisposed()) {
                continue;
            }
            Path root = s.folderCount() == 1 ? s.root().toAbsolutePath().normalize() : s.folderHolding(at);
            if (root != null
                    && at.startsWith(root)
                    && (bestRoot == null || root.getNameCount() > bestRoot.getNameCount())) {
                best = s;
                bestRoot = root;
            }
        }
        return best;
    }

    /** See {@link LspRename#willRenameFile}. */
    public void willRenameFile(Path from, Path to, Consumer<Boolean> proceed) {
        renames.willRenameFile(from, to, proceed);
    }

    /**
     * What a rename does when jdtls has no edit for it. {@code answered} false: it could not say (still importing,
     * or the request failed), so the package line and imports would silently stay as they were; true: it answered
     * with nothing for a {@code .java} file moved to another folder. Returns whether to rename the file anyway.
     */
    public interface RenameFallback {
        boolean renameWithoutEdits(Path from, Path to, boolean answered);
    }

    /** See {@link LspRename#mayHoldJava}. */
    public static boolean mayHoldJava(Path dir) {
        return LspRename.mayHoldJava(dir);
    }

    /** See {@link LspRename#willRenameFile}. */
    public void willRenameFile(Path from, Path to, Consumer<Boolean> proceed, RenameFallback fallback) {
        renames.willRenameFile(from, to, proceed, fallback);
    }

    /**
     * Clean Java Workspace: stops the Java server of {@code file}'s project and deletes its
     * jdtls workspace — the index, the source folders and classpath it worked out — so the next open imports the
     * project afresh. Restart Language Servers kept that workspace, and Clear Java Index Caches skips the ones in
     * use, so a wrong source folder or a corrupt index survived both. {@code done} (FX thread) is told whether
     * the workspace was deleted; the caller re-opens the project's files.
     */
    public void cleanJavaWorkspace(Path file, Consumer<Boolean> done) {
        LanguageServerSession s = javaSessionFor(file);
        Path base = jdtlsWorkspaceBase;
        String name = s == null ? null : JdtlsWorkspaces.jdtlsWorkspaceBySession.get(s);
        String key = null;
        for (var e : sessionsByRoot.entrySet()) {
            if (e.getValue() == s) {
                key = e.getKey();
            }
        }
        if (s == null || base == null || name == null || key == null) {
            Platform.runLater(() -> done.accept(false));
            return;
        }
        disposeDeliberately(key, s); // dropped from the table before it stops
        String exitedKey = key;
        Path workspace = base.resolve(name);
        // Every start on this key — this window's reopen, and another window's that shared the server — waits
        // for the clean, not only for the process: the other window restarted at once and took the workspace
        // before it could be deleted, so the clean became a plain restart.
        CompletableFuture<Void> priorExit = exiting.getOrDefault(key, CompletableFuture.completedFuture(null));
        CompletableFuture<Void> cleaned = new CompletableFuture<>();
        exiting.put(key, cleaned);
        Thread.ofVirtual().name("jdtls-clean").start(() -> {
            try {
                priorExit.get(PRIOR_EXIT_WAIT_MILLIS, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (ExecutionException | TimeoutException e) {
                LOG.log(Level.FINE, "the Java server had not exited yet", e);
            }
            boolean deleted = false;
            for (int attempt = 0; attempt < 50 && !deleted; attempt++) {
                if (JdtlsWorkspaces.claimedJdtlsWorkspaces.add(name)) {
                    try {
                        deleted = JdtlsWorkspaces.deleteUnlockedJdtlsWorkspace(workspace);
                    } finally {
                        JdtlsWorkspaces.claimedJdtlsWorkspaces.remove(name);
                    }
                }
                if (!deleted) {
                    try {
                        Thread.sleep(100); // the process is still letting go of its lock
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
            boolean result = deleted;
            cleaned.complete(null);
            exiting.remove(exitedKey, cleaned);
            Platform.runLater(() -> done.accept(result));
        });
    }

    /** Whether a jdtls serves {@code file}'s project, whichever server edits the file itself. */
    public boolean hasJavaSession(@Nullable Path file) {
        return javaSessionFor(file) != null;
    }

    /**
     * Whether another Java file is open on {@code saved}'s jdtls, in this window or another sharing it: a save there
     * can break it, and nothing else rechecks it.
     */
    public boolean otherJavaDocumentOpen(@Nullable Path saved) {
        LanguageServerSession s = javaSessionFor(saved);
        return s != null && saved != null && s.otherJavaDocumentOpen(uri(saved));
    }

    /**
     * Has jdtls recheck the other Java files open on {@code saved}'s server against what was just saved, without a
     * build.
     */
    public void revalidateOtherJavaDocuments(@Nullable Path saved) {
        LanguageServerSession s = javaSessionFor(saved);
        if (s != null && saved != null) {
            s.revalidateOtherJavaDocuments(uri(saved));
        }
    }

    /** Whether {@code a} and {@code b} are served by one running jdtls (a save in one can break the other). */
    public boolean sameJavaSession(@Nullable Path a, @Nullable Path b) {
        LanguageServerSession s = javaSessionFor(a);
        return s != null && s == javaSessionFor(b);
    }

    /** What a jdtls {@code java/buildWorkspace} reported ({@code BuildWorkspaceStatus}), or {@link #UNAVAILABLE}. */
    public enum BuildOutcome {
        FAILED,
        SUCCEEDED,
        WITH_ERRORS,
        CANCELLED,
        /** No Java server for the file, or the request itself failed. */
        UNAVAILABLE
    }

    /** See {@link JavaBuilds#sourceWritten}. */
    public void javaSourceWritten(Path file, String text, Runnable then) {
        builds.sourceWritten(file, text, then);
    }

    /** See {@link JavaBuilds#buildJavaWorkspace}. */
    public void buildJavaWorkspace(Path file, boolean full, Consumer<BuildOutcome> cb) {
        builds.buildJavaWorkspace(file, full, cb);
    }

    /**
     * A build's outcome and the compile errors jdtls published while it ran, by file (only files with errors;
     * every file, open or not — the Problems window's open-files filter does not apply).
     */
    public record BuildResult(BuildOutcome outcome, Map<Path, List<LspDiagnostic>> errors) {}

    /** See {@link JavaBuilds#buildJavaWorkspaceForLaunch}. */
    public void buildJavaWorkspaceForLaunch(Path file, Consumer<BuildResult> cb) {
        builds.buildJavaWorkspaceForLaunch(file, cb);
    }

    /** What an Organize Imports did. */
    public enum OrganizeOutcome {
        ORGANIZED,
        UNCHANGED,
        /** The file's server has no way to organize imports. */
        UNSUPPORTED,
        /** The server failed or gave up (jdtls cancels the whole operation when it cannot ask about a name). */
        FAILED,
        /** The file changed while the server worked (an import question was open): its edit no longer applies. */
        STALE
    }

    /** See {@link LspOrganizeImports#organizeImportsAny}. */
    public void organizeImportsAny(Path file, int lastLine, int lastChar, Consumer<OrganizeOutcome> cb) {
        imports.organizeImportsAny(file, lastLine, lastChar, cb);
    }

    /** See {@link LspOrganizeImports#organizeImportsQuietly}. */
    public void organizeImportsQuietly(Path file, int lastLine, int lastChar, Consumer<OrganizeOutcome> cb) {
        imports.organizeImportsQuietly(file, lastLine, lastChar, cb);
    }

    /** See {@link LspOrganizeImports#organizeImports}. */
    public void organizeImports(Path file, int lastLine, int lastChar, Consumer<Boolean> cb) {
        imports.organizeImports(file, lastLine, lastChar, cb);
    }

    /** See {@link JdtlsCommands#fullyQualifiedName}. */
    public void fullyQualifiedName(Path file, int line, int character, Consumer<String> cb) {
        jdtls.fullyQualifiedName(file, line, character, cb);
    }

    /** See {@link JdtlsCommands#reloadProjectConfiguration}. */
    public boolean reloadProjectConfiguration(Path file) {
        return jdtls.reloadProjectConfiguration(file);
    }

    /**
     * The text {@code anchorFile}'s server holds for {@code file}, open in any window sharing that server; null when
     * it is not open there. Its outline positions follow this text, not the file on disk.
     */
    public @Nullable String sentText(Path anchorFile, Path file) {
        LanguageServerSession s = sessionFor(anchorFile);
        return s == null ? null : s.documentSnapshot(uri(file));
    }

    /** See {@link JdtlsCommands#classFileContents}. */
    public void classFileContents(Path anchorFile, @Nullable String jdtUri, Consumer<String> cb) {
        RemoteDocument r = remote(anchorFile);
        if (r != null) {
            if (jdtUri == null) {
                Platform.runLater(() -> cb.accept(null));
            } else {
                r.libraryText(jdtUri, cb::accept);
            }
            return;
        }
        jdtls.classFileContents(anchorFile, jdtUri, cb);
    }

    /** The language of a library text by its URI: Java for jdtls's {@code jdt://}, else by its name. */
    public static String classFileLanguage(@Nullable String uri) {
        return uri == null || uri.startsWith(JDT_SCHEME)
                ? "java"
                : com.editora.text.LanguageRegistry.forFileName(classFileTitle(uri));
    }

    /**
     * A display title for a {@code jdt://contents/...} URI — its last path segment ({@code String.class}),
     * query dropped. Falls back to the whole URI when it has no path segment.
     */
    public static String classFileTitle(@Nullable String jdtUri) {
        if (jdtUri == null) {
            return "";
        }
        String noQuery = jdtUri;
        int q = noQuery.indexOf('?');
        if (q >= 0) {
            noQuery = noQuery.substring(0, q);
        }
        int slash = noQuery.lastIndexOf('/');
        String name = slash >= 0 && slash < noQuery.length() - 1 ? noQuery.substring(slash + 1) : noQuery;
        return name.isBlank() ? jdtUri : name;
    }

    /**
     * The Project tree renamed or moved {@code from} to {@code to}: every server whose project holds either is told
     * ({@code workspace/didRenameFiles}, where it asked for it). FX thread.
     */
    public void didRenameFile(Path from, Path to) {
        for (LanguageServerSession s : sessionsByRoot.values()) {
            if (holds(s, from) || holds(s, to)) {
                s.didRenameFile(from, to);
            }
        }
    }

    /** The Project tree deleted {@code file}: its servers are told ({@code workspace/didDeleteFiles}). FX thread. */
    public void didDeleteFile(Path file) {
        for (LanguageServerSession s : sessionsByRoot.values()) {
            if (holds(s, file)) {
                s.didDeleteFile(file);
            }
        }
    }

    /**
     * The Project tree created {@code files} ({@code folders}: New Folder; else files: New ▸, a template's files):
     * every server whose project holds one is told ({@code workspace/didCreateFiles}, where it asked for it), once
     * with its own, before the new file is opened. FX thread.
     */
    public void didCreateFiles(List<Path> files, boolean folders) {
        for (LanguageServerSession s : sessionsByRoot.values()) {
            List<Path> own = files.stream().filter(f -> holds(s, f)).toList();
            if (!own.isEmpty()) {
                s.didCreateFiles(own, folders);
            }
        }
    }

    /**
     * Whether {@code file} lies in {@code s}'s workspace: under its root, or (multi-root) under any of its folders.
     * A single-root session compares as it always did, by the paths as given.
     */
    static boolean holds(LanguageServerSession s, Path file) {
        Path root = s.root();
        return s.folderCount() == 1 ? root != null && file.startsWith(root) : s.holds(file);
    }

    /** The URI {@code file} is opened under on a server: what a server command naming the file is given. */
    public static String documentUri(Path file) {
        return uri(file);
    }

    /** The document URI for {@code file}; remembered, because computing one stats the file. */
    static String uri(Path file) {
        return DocumentUris.of(file);
    }

    /**
     * {@code file}'s URI as its language server knows it — what a server command takes as an argument. The
     * same string as the document's key for a server on this machine.
     */
    public String serverUri(Path file) {
        LanguageServerSession s = sessionFor(file);
        return (s == null ? WireUris.LOCAL : s.uris()).toWire(uri(file));
    }

    /**
     * Binds the XML document {@code file} to {@code grammar} with lemminx's {@link XmlServer#ASSOCIATE_GRAMMAR}
     * ({@code bindingType} one of {@link XmlServer#bindingTypes}) and applies the edit it answers — the
     * {@code xsi:noNamespaceSchemaLocation}, DOCTYPE or {@code xml-model} lemminx writes, with a path relative to
     * the document. {@code cb} hears on the FX thread whether the edit landed.
     */
    public void xmlAssociateGrammar(Path file, Path grammar, String bindingType, Consumer<Boolean> cb) {
        LanguageServerSession s = sessionFor(file);
        if (s == null || !XmlServerSettings.isLemminx(s.serverId())) {
            Platform.runLater(() -> cb.accept(false));
            return;
        }
        List<Object> args =
                List.of(Map.of("uri", s.uris().toWire(uri(file))), s.uris().toWire(uri(grammar)), bindingType);
        s.executeCommand(XmlServer.ASSOCIATE_GRAMMAR, args).whenComplete((result, error) -> {
            WorkspaceEdit edit = error == null ? XmlServer.associateEdit(result) : null;
            if (error != null) {
                codeActions.lastCodeActionFailure = failureReason(error);
            }
            Platform.runLater(() -> {
                if (edit == null) {
                    cb.accept(false);
                } else {
                    codeActions.applyWorkspaceEdit(edit, WorkspaceEditDrafts.versionedBasis(s, edit), cb);
                }
            });
        });
    }

    /**
     * The file a URI answered by {@code anchorFile}'s server names, or {@code null} when it is not a file
     * (a {@code jdt:} class file, say).
     */
    public @Nullable Path pathForServerUri(Path anchorFile, String uri) {
        LanguageServerSession s = sessionFor(anchorFile);
        return (s == null ? WireUris.LOCAL : s.uris()).toPath(uri);
    }
}
