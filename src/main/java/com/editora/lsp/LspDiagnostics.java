package com.editora.lsp;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javafx.application.Platform;

import com.editora.io.PathKeys;
import com.editora.text.LspDiagnostic;
import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.DocumentDiagnosticReport;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.jspecify.annotations.Nullable;

/**
 * Diagnostics on their way from the servers to the editor, for {@link LspManager}: published ones (dropped when they
 * are older than the document, or for a closed file nobody shows) and pulled ones, the HTML markup check merged in,
 * and the raw diagnostics of open documents kept as the context a code-action request sends back. Delivered on the
 * FX thread through the manager's diagnostics callback.
 */
final class LspDiagnostics {

    private final LspManager m;

    LspDiagnostics(LspManager m) {
        this.m = m;
    }

    /** Whether Editora's own markup check joins the HTML server's diagnostics; read off the FX thread. */
    private volatile BooleanSupplier htmlMarkupChecks = () -> true;

    /** Sets what says whether the markup check runs (Settings → Editor → HTML markup checks). */
    public void setHtmlMarkupChecks(BooleanSupplier on) {
        htmlMarkupChecks = on == null ? () -> true : on;
    }

    /** {@code mapped} with the markup check's diagnostics added for an HTML page (D5); null stays null. */
    private @Nullable List<LspDiagnostic> withMarkupChecks(
            LanguageServerSession s, @Nullable String documentUri, Path file, @Nullable List<LspDiagnostic> mapped) {
        String text = documentUri == null || mapped == null
                ? null
                : s.documentSnapshots().get(documentUri);
        return HtmlMarkupLint.merged(
                s.serverId(), file, text, s.root(), mapped, text != null && htmlMarkupChecks.getAsBoolean());
    }

    final Map<String, Long> diagnosticRequestGeneration = new ConcurrentHashMap<>();

    /** Source of {@link #diagnosticRequestGeneration} values. One counter for every document, so a value is
     *  never reused: an entry can then be removed when its document closes without a late reply for the
     *  closed document ever matching the generation of a reopened one. */
    private final AtomicLong diagnosticGenerations = new AtomicLong();

    long nextDiagnosticGeneration(String uri) {
        long generation = diagnosticGenerations.incrementAndGet();
        diagnosticRequestGeneration.put(uri, generation);
        return generation;
    }

    /** Tracked documents — package-private so a test can show closing one releases its entry. */
    int diagnosticGenerationEntries() {
        return diagnosticRequestGeneration.size();
    }

    /**
     * Last raw published diagnostics per <b>managed document URI</b> — the spelling this client opened the
     * document under, never the one the server reported it under (open documents only — see
     * {@link #onPublishDiagnostics}); the context a code-action request sends back to the server.
     *
     * <p>Keying by the server's string lost them whenever the server spelled the URI differently
     * ({@code file:///c%3A/…} for our {@code file:///C:/…}, or a symlink-resolved path): the lookup below
     * missed, the request went out with empty {@code context.diagnostics}, and every quick fix that keys off
     * a diagnostic silently disappeared.
     */
    final Map<String, List<Diagnostic>> rawDiagnostics = new ConcurrentHashMap<>();

    /**
     * The diagnostics last delivered for each <b>managed document URI</b> (an editor's open document or one lent to a
     * server), as the editor was given them; released with {@link #rawDiagnostics}. What a Project Map card shows
     * for its file before the next publish (Map code browser gap 8).
     */
    final Map<String, List<LspDiagnostic>> shownDiagnostics = new ConcurrentHashMap<>();

    /** Who watches a document's diagnostics, by managed document URI (see {@link LspManager#watchDiagnostics}). */
    final Map<String, List<Consumer<List<LspDiagnostic>>>> watchers = new ConcurrentHashMap<>();

    /**
     * Gives {@code mapped} — {@code file}'s diagnostics, under the managed {@code documentUri} or null — to the
     * manager's callback and to whoever watches the document, and keeps them for a watcher still to come. FX thread.
     */
    private void deliver(Path file, @Nullable String documentUri, @Nullable List<LspDiagnostic> given) {
        List<LspDiagnostic> mapped = given == null ? List.of() : given;
        if (documentUri != null) {
            shownDiagnostics.put(documentUri, mapped);
        }
        m.onDiagnostics.accept(file, mapped);
        List<Consumer<List<LspDiagnostic>>> watching =
                watchers.get(documentUri != null ? documentUri : LspManager.uri(file));
        if (watching != null) {
            for (Consumer<List<LspDiagnostic>> watcher : List.copyOf(watching)) {
                watcher.accept(mapped);
            }
        }
    }

    /** The key a document's publishes are ordered under: its URI, or a key of its own for its companion's. */
    static String generationKey(String documentUri, boolean companion) {
        return companion ? documentUri + "\u0000companion" : documentUri;
    }

    /** Shows {@code shown} as {@code file}'s diagnostics now (its companion's were just taken away). FX thread. */
    void show(Path file, String documentUri, List<LspDiagnostic> shown) {
        deliver(file, documentUri, shown);
    }

    /** Forgets what was kept for {@code documentUri}: its document closed everywhere in this window. */
    void forget(String documentUri) {
        rawDiagnostics.remove(documentUri);
        shownDiagnostics.remove(documentUri);
        diagnosticRequestGeneration.remove(documentUri);
    }

    /** The retained raw diagnostics for {@code file}. */
    List<Diagnostic> rawDiagnosticsFor(Path file) {
        return rawDiagnostics.getOrDefault(LspManager.uri(file), List.of());
    }

    /** Told (FX thread) that a document's diagnostics are confirmed unchanged by its server. */
    private volatile Consumer<Path> onDiagnosticsUnchanged = file -> {};

    public void setOnDiagnosticsUnchanged(Consumer<Path> handler) {
        onDiagnosticsUnchanged = handler == null ? file -> {} : handler;
    }

    /**
     * Requests <em>pull</em> diagnostics ({@code textDocument/diagnostic}) for {@code file} and routes the
     * result through the same diagnostics callback as pushed {@code publishDiagnostics}. A no-op unless the
     * file's server advertises a {@code diagnosticProvider} (so push-only servers like jdtls/pyright/tsserver
     * are untouched). An "unchanged" report leaves the current diagnostics in place.
     */
    public void pullDiagnostics(Path file) {
        if (file == null) {
            return;
        }
        LanguageServerSession s = m.sessionFor(file);
        if (s == null || s.capabilities() == null || s.capabilities().getDiagnosticProvider() == null) {
            return;
        }
        String documentUri = LspManager.uri(file);
        Integer requestedVersion = s.documentVersion(documentUri);
        // The generation is taken when the request is really sent: a call that finds the same pull still
        // unanswered sends nothing and must not outdate the answer it is waiting for along with it.
        long[] sent = new long[1];
        Supplier<CompletableFuture<DocumentDiagnosticReport>> send = () -> {
            sent[0] = nextDiagnosticGeneration(documentUri);
            return s.diagnostic(documentUri);
        };
        m.latest.issue(
                documentUri, "diagnostic", LspManager.stamp(s, documentUri, null), false, send, (report, error) -> {
                    long generation = sent[0];
                    if (error != null) {
                        return;
                    }
                    List<LspDiagnostic> mapped =
                            withMarkupChecks(s, documentUri, file, DiagnosticMapper.mapReport(report));
                    if (mapped == null) {
                        // An "unchanged" report: what was shown before the edit is still right. The editor cleared
                        // its marks on the edit, so say so rather than leave it showing a clean file.
                        Platform.runLater(() -> {
                            if (m.sessionFor(file) == s
                                    && Objects.equals(diagnosticRequestGeneration.get(documentUri), generation)) {
                                onDiagnosticsUnchanged.accept(file);
                            }
                        });
                        return;
                    }
                    var full = report == null ? null : report.getRelatedFullDocumentDiagnosticReport();
                    List<Diagnostic> raw =
                            full == null || full.getItems() == null ? List.of() : List.copyOf(full.getItems());
                    Platform.runLater(() -> {
                        if (m.sessionFor(file) == s
                                && Objects.equals(diagnosticRequestGeneration.get(documentUri), generation)
                                && Objects.equals(s.documentVersion(documentUri), requestedVersion)) {
                            // The code-action context is built from these. A pull-only server (vscode-css, ruby-lsp)
                            // never publishes, so without this it was always asked with an empty context and offered
                            // no quick fix for a diagnostic the editor was showing.
                            rawDiagnostics.put(documentUri, raw);
                            deliver(file, documentUri, m.companions.merge(documentUri, false, mapped));
                        }
                    });
                });
    }

    /** Whether diagnostics published for a file that is not open on the publishing server are dropped. */
    volatile boolean openDocumentDiagnosticsOnly;

    void onPublishDiagnostics(LanguageServerSession source, PublishDiagnosticsParams params) {
        if (source == null || source.isDisposed()) {
            return;
        }
        String reported = source.uris().toKey(params.getUri());
        Path file = DocumentUris.toPath(reported);
        if (file == null) {
            return;
        }
        params.setDiagnostics(BashLsp.diagnostics(source.serverId(), file, params.getDiagnostics())); // D2, A15
        String sourceUri = managedDocumentUri(source, file, reported);
        if (params.getVersion() != null
                && (sourceUri == null || !Objects.equals(params.getVersion(), source.documentVersion(sourceUri)))) {
            return; // ranges from an older server snapshot must never replace current diagnostics
        }
        if (!m.builds.buildCaptures.isEmpty() && !LspManager.isRevisionDocument(file)) {
            // A diff revision lent for a question: its "already defined" is no build's error.
            m.builds.captureBuildErrors(source, file, DiagnosticMapper.map(params.getDiagnostics()));
        }
        if (sourceUri == null && checkedByAnInnerRoot(source, file)) {
            return;
        }
        // Looked at here, on the reader thread, for every file not open: the FX thread then answers from memory.
        boolean projectLevel = sourceUri == null && LspManager.projectLevel(file);
        if (sourceUri == null && openDocumentDiagnosticsOnly && !projectLevel) {
            // Nobody shows a file that is not open here, and a server publishes for its whole project
            // (jdtls: once per file on import). Dropped on this, the reader, thread: each one used to
            // cost the FX thread a queued task, a search of the tabs and a path resolution to learn that.
            return;
        }
        // The FX side keys the file by its canonical path: resolved here, off the FX thread, so that ask is answered
        // from memory. Asked first on the FX thread, each file a build publishes started a resolving thread of its
        // own and a hop back.
        PathKeys.canonical(file);
        // Only an open document is tracked: successive publishes for any other file are applied in the
        // order they were queued, and one entry per file a server ever mentioned was never released.
        // A companion's publishes are ordered apart from its primary's: one must not outdate the other's.
        boolean fromCompanion = sourceUri != null && m.companions.is(sourceUri, source);
        long generation = sourceUri == null ? 0 : nextDiagnosticGeneration(generationKey(sourceUri, fromCompanion));
        // Retain the RAW lsp4j diagnostics for open documents: a code-action request must send the
        // originals as context (their code/source/data are what a quick fix keys off — the mapped neutral
        // LspDiagnostic loses them). Open-documents-only, so a server's project-wide publishes don't
        // accumulate (#670).
        Integer acceptedVersion = params.getVersion();
        List<Diagnostic> raw = params.getDiagnostics() == null ? List.of() : List.copyOf(params.getDiagnostics());
        List<LspDiagnostic> mapped = withMarkupChecks(
                source,
                sourceUri,
                file,
                MavenPomServer.adjustDiagnostics(
                        serverDisplayName(source.serverId()), DiagnosticMapper.map(params.getDiagnostics())));
        Platform.runLater(() -> {
            if (source.isDisposed()
                    || !m.sessionsByRoot.containsValue(source)
                    || sourceUri != null
                            && !Objects.equals(
                                    diagnosticRequestGeneration.get(generationKey(sourceUri, fromCompanion)),
                                    generation)
                    || sourceUri != null && !m.manages(sourceUri, source)
                    || acceptedVersion != null && !Objects.equals(acceptedVersion, source.documentVersion(sourceUri))) {
                return;
            }
            if (sourceUri != null && !fromCompanion) {
                rawDiagnostics.put(sourceUri, raw); // a code action goes to the primary: its own diagnostics only
            }
            deliver(
                    file,
                    sourceUri,
                    sourceUri == null || mapped == null
                            ? mapped
                            : m.companions.merge(sourceUri, fromCompanion, mapped));
        });
    }

    /**
     * Whether another Pyright of this window serves a root inside {@code source}'s that holds {@code file}
     * ({@link MultiRootFolders#mayShare} keeps the two apart): with Problems on the whole project the outer one checks
     * the inner root's files as well, with the wrong interpreter. A look at this window's few sessions, any thread.
     */
    private boolean checkedByAnInnerRoot(LanguageServerSession source, Path file) {
        if (!LspManager.PYTHON_SERVER_ID.equals(source.serverId())) {
            return false;
        }
        Path own = source.folderHolding(file);
        int depth = own == null ? -1 : own.toAbsolutePath().normalize().getNameCount();
        for (LanguageServerSession s : m.sessionsByRoot.values()) {
            if (s == source || s.isDisposed() || !source.serverId().equals(s.serverId())) {
                continue;
            }
            Path inner = s.folderHolding(file);
            if (inner != null && inner.toAbsolutePath().normalize().getNameCount() > depth) {
                return true;
            }
        }
        return false;
    }

    /** What became of one file's report from a {@code workspace/diagnostic} answer. */
    enum WorkspaceOutcome {
        /** Passed on to be shown (or to clear what was shown). */
        DELIVERED,
        /** A closed file that has no problems and showed none: nothing to do, and nothing out of date. */
        CLEAN,
        /** Not shown: an open document the report is older than, or a closed file Problems does not list. */
        DROPPED
    }

    /**
     * One file of a {@code workspace/diagnostic} report ({@link WorkspaceDiagnostics}), on the reader thread. For a file
     * that is not open it goes the way of a publish for a closed file: Problems lists it in its project scope. An open
     * document keeps its own pull or push as the authority: a workspace report counts for it only when it names the very
     * version the editor holds, so one computed before the last edit never replaces a fresher document report.
     *
     * @param shown whether diagnostics were delivered for this file from an earlier workspace report
     */
    WorkspaceOutcome onWorkspaceReport(
            LanguageServerSession source,
            String reportedUri,
            @Nullable Integer version,
            List<Diagnostic> items,
            boolean shown) {
        if (source == null || source.isDisposed() || reportedUri == null) {
            return WorkspaceOutcome.DROPPED;
        }
        String reported = source.uris().toKey(reportedUri);
        Path file = DocumentUris.toPath(reported);
        if (file == null) {
            return WorkspaceOutcome.DROPPED;
        }
        String open = managedDocumentUri(source, file, reported);
        if (open != null) {
            if (version == null || !version.equals(source.documentVersion(open))) {
                return WorkspaceOutcome.DROPPED;
            }
        } else if (openDocumentDiagnosticsOnly && !LspManager.projectLevel(file)) {
            return WorkspaceOutcome.DROPPED;
        } else if (items.isEmpty() && !shown) {
            return WorkspaceOutcome.CLEAN; // most of a project: no FX-thread work for a file that has nothing to clear
        }
        onPublishDiagnostics(source, new PublishDiagnosticsParams(reportedUri, items, open == null ? null : version));
        return WorkspaceOutcome.DELIVERED;
    }

    /** The name a diagnostic without a {@code source} is attributed to: the server's display name, else its id. */
    private static String serverDisplayName(String serverId) {
        String name = LspServerRegistry.displayNameFor(serverId);
        return name != null ? name : serverId;
    }

    private @Nullable String managedDocumentUri(LanguageServerSession source, Path file, String reportedUri) {
        if (m.manages(reportedUri, source)) {
            return reportedUri;
        }
        String own = LspManager.uri(file);
        if (m.lentTo(own) == source) {
            return own; // lent to the server for a Project Map card, which shows its problems (Map gap 8)
        }
        Path canonical = null;
        for (var entry : m.sessionByDocUri.entrySet()) {
            if (entry.getValue() == source) {
                Path openPath = DocumentUris.toPath(entry.getKey());
                if (openPath == null) {
                    continue;
                }
                if (PathKeys.sameNormalized(openPath, file)) {
                    return entry.getKey();
                }
                // A server may report the symlink-resolved path (/private/tmp for /tmp). Off the FX thread
                // (the reader thread), and the resolution is cached.
                if (canonical == null) {
                    canonical = PathKeys.canonical(file);
                }
                if (canonical.equals(PathKeys.canonical(openPath))) {
                    return entry.getKey();
                }
            }
        }
        return null;
    }
}
