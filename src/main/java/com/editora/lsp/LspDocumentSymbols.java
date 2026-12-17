package com.editora.lsp;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import javafx.application.Platform;

import com.editora.fold.FoldRegions;
import com.editora.lsp.LspManager.WorkspaceSymbolMatch;
import com.editora.text.ColorChoice;
import com.editora.text.ColorSwatch;
import com.editora.text.LspTextEdit;
import org.eclipse.lsp4j.ColorInformation;
import org.eclipse.lsp4j.ColorPresentation;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.SymbolInformation;
import org.eclipse.lsp4j.SymbolKind;
import org.eclipse.lsp4j.WorkspaceSymbol;
import org.eclipse.lsp4j.WorkspaceSymbolLocation;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.jspecify.annotations.Nullable;

/**
 * A document's structure as its server sees it, for {@link LspManager}: the symbol outline (also of a file no window
 * has open), member extents, folding and selection ranges, colours, and workspace and library symbol search. Results
 * reach their callbacks on the FX thread.
 */
final class LspDocumentSymbols {

    private final LspManager m;

    LspDocumentSymbols(LspManager m) {
        this.m = m;
    }

    /** True if {@code file}'s server is ready and advertises the document-symbol outline (Structure window). */
    public boolean supportsDocumentSymbols(Path file) {
        LanguageServerSession s = m.sessionFor(file);
        return s != null && documentSymbolProvider(s.capabilities());
    }

    /** Pure: whether a server's capabilities include {@code documentSymbolProvider} (null-safe). */
    static boolean documentSymbolProvider(org.eclipse.lsp4j.@Nullable ServerCapabilities caps) {
        if (caps == null) {
            return false;
        }
        var p = caps.getDocumentSymbolProvider();
        return p != null && (p.isRight() || Boolean.TRUE.equals(p.getLeft()));
    }

    /**
     * Requests the document-symbol outline ({@code textDocument/documentSymbol}) for {@code file} and delivers
     * the mapped {@link SymbolNode} tree to {@code cb} on the FX thread (empty when unsupported / on error).
     * Powers the Structure tool window for LSP-served files.
     */
    public void documentSymbols(Path file, Consumer<List<SymbolNode>> cb) {
        LanguageServerSession s = m.sessionFor(file);
        if (s == null) {
            Platform.runLater(() -> cb.accept(List.of()));
            return;
        }
        s.documentSymbol(LspManager.uri(file)).whenComplete((result, error) -> {
            List<SymbolNode> symbols = error == null && result != null ? DocumentSymbolMapper.map(result) : List.of();
            Platform.runLater(() -> cb.accept(symbols));
        });
    }

    /** How long the Project Map waits for a running server's outline of a file with no tab. */
    static final Duration CLOSED_FILE_OUTLINE_TIMEOUT = Duration.ofSeconds(8);

    /**
     * Whether the server that already runs in this window for {@code file} ({@link LspManager#runsFor}) answers the
     * document-symbol outline: the Project Map's Structure columns for a file with no tab (Map explore round, position
     * 10). Never starts a server.
     */
    public boolean outlinesClosedFile(@Nullable Path file) {
        if (m.isClosed() || !m.isEnabled() || file == null || !LspManager.servable(file)) {
            return false;
        }
        LanguageServerSession s = m.runningSessionFor(file);
        return s != null && documentSymbolProvider(s.capabilities());
    }

    /**
     * The document-symbol outline of {@code text}, the content of {@code file}, from the server {@link
     * #outlinesClosedFile} names. A file no window has open is lent to it for this request ({@link LspManager#lendDocument}) and
     * the loan ends when the answer is in; a file another window has open on that session is asked about as it is, so
     * its unsaved text is never replaced by the disk's. {@code cb} gets the symbols on the FX thread, or null for no
     * outline: no such server runs, it fails (which {@link LanguageServerSession#documentSymbol} reports as no
     * symbols), it answers with none or it takes longer than {@link #CLOSED_FILE_OUTLINE_TIMEOUT}. Never an empty
     * list. Never starts a server. FX thread.
     */
    public void closedFileSymbols(Path file, String text, Consumer<@Nullable List<SymbolNode>> cb) {
        LanguageServerSession s = outlinesClosedFile(file) ? m.runningSessionFor(file) : null;
        if (s == null) {
            Platform.runLater(() -> cb.accept(null));
            return;
        }
        String uri = LspManager.uri(file);
        Runnable loan = s.isOpen(uri) ? () -> {} : m.lendDocument(file, text);
        if (loan == null) {
            Platform.runLater(() -> cb.accept(null));
            return;
        }
        s.documentSymbol(uri)
                .orTimeout(CLOSED_FILE_OUTLINE_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS)
                .whenComplete((result, error) -> {
                    List<SymbolNode> mapped = error == null && result != null ? DocumentSymbolMapper.map(result) : null;
                    List<SymbolNode> symbols = mapped == null || mapped.isEmpty() ? null : mapped;
                    Platform.runLater(() -> {
                        loan.run(); // didClose once nothing else holds the document
                        cb.accept(symbols);
                    });
                });
    }

    /**
     * The members of {@code libraryUri} (a {@code jdt://} class file), else of {@code file}, else of {@code anchor},
     * with their whole extents, asked on {@code anchor}'s session (Go to Super Method).
     */
    public void memberSpans(
            Path anchor, @Nullable Path file, @Nullable String libraryUri, Consumer<List<MemberSpan>> cb) {
        LanguageServerSession s = m.sessionFor(anchor);
        if (s == null) {
            Platform.runLater(() -> cb.accept(List.of()));
            return;
        }
        String document = libraryUri != null ? libraryUri : LspManager.uri(file != null ? file : anchor);
        Map<String, List<MemberSpan>> cache = libraryUri == null || !jdkClassFile(libraryUri)
                ? null
                : libraryOutlines.computeIfAbsent(s, k -> new ConcurrentHashMap<>());
        List<MemberSpan> cached = cache == null ? null : cache.get(libraryUri);
        if (cached != null) {
            Platform.runLater(() -> cb.accept(cached));
            return;
        }
        s.documentSymbol(document).whenComplete((result, error) -> {
            List<MemberSpan> members =
                    error == null && result != null ? DocumentSymbolMapper.members(result) : List.of();
            if (cache != null && !members.isEmpty()) {
                cache.put(libraryUri, members); // a JDK class does not change while its server runs (BP5)
            }
            Platform.runLater(() -> cb.accept(members));
        });
    }

    /**
     * Whether {@code libraryUri} is a JDK class ({@code jdt://contents/java.base/…jrt-fs.jar…}): a dependency's jar can
     * be rebuilt in place ({@code mvn install} of a SNAPSHOT) under the same URI.
     */
    public static boolean jdkClassFile(String libraryUri) {
        return libraryUri.contains("jrt-fs.jar");
    }

    /** JDK class files' outlines per session, read once: a Go to Super Method walk reads many. */
    private final Map<LanguageServerSession, Map<String, List<MemberSpan>>> libraryOutlines =
            Collections.synchronizedMap(new WeakHashMap<>());

    /**
     * {@link #documentSymbols} for a caller that only ever wants the latest outline (the Structure window,
     * re-asked on every typing pause): a request for an older document version is cancelled, one already
     * running for this version is not repeated, and a superseded request never calls {@code cb}. A caller
     * that waits for its own answer must use {@link #documentSymbols}.
     */
    public void latestDocumentSymbols(Path file, Consumer<List<SymbolNode>> cb) {
        LanguageServerSession s = m.sessionFor(file);
        if (s == null) {
            Platform.runLater(() -> cb.accept(List.of()));
            return;
        }
        String uri = LspManager.uri(file);
        m.latest.issue(
                uri,
                "documentSymbol",
                LspManager.stamp(s, uri, null),
                true,
                () -> s.documentSymbol(uri),
                (result, error) -> {
                    List<SymbolNode> symbols =
                            error == null && result != null ? DocumentSymbolMapper.map(result) : List.of();
                    Platform.runLater(() -> cb.accept(symbols));
                });
    }

    /** Pure: whether a server's capabilities include {@code foldingRangeProvider} (null-safe). */
    static boolean foldingRangeProvider(org.eclipse.lsp4j.@Nullable ServerCapabilities caps) {
        return caps != null && LspManager.eitherTrue(caps.getFoldingRangeProvider());
    }

    /** Pure: whether a server's capabilities include {@code selectionRangeProvider} (null-safe). */
    static boolean selectionRangeProvider(org.eclipse.lsp4j.@Nullable ServerCapabilities caps) {
        return caps != null && LspManager.eitherTrue(caps.getSelectionRangeProvider());
    }

    /** True if {@code file}'s server is ready and advertises folding ranges (#738). */
    public boolean supportsFoldingRanges(Path file) {
        LanguageServerSession s = m.sessionFor(file);
        return s != null && foldingRangeProvider(s.capabilities());
    }

    /** True if {@code file}'s server is ready and advertises selection ranges (#739). */
    public boolean supportsSelectionRanges(Path file) {
        LanguageServerSession s = m.sessionFor(file);
        return s != null && selectionRangeProvider(s.capabilities());
    }

    /**
     * Requests the document's foldable regions and delivers them on the FX thread as editor
     * {@link com.editora.fold.FoldRegions.Region}s, ordered the way the built-in detector emits them
     * (see {@link LspFolding#toRegions}). Empty when the server has no folding provider — the caller then
     * keeps the heuristic regions rather than un-folding the file.
     */
    public void foldingRanges(Path file, Consumer<List<FoldRegions.Region>> cb) {
        LanguageServerSession s = m.sessionFor(file);
        if (s == null || !foldingRangeProvider(s.capabilities())) {
            Platform.runLater(() -> cb.accept(List.of()));
            return;
        }
        String uri = LspManager.uri(file);
        m.latest.issue(
                uri,
                "foldingRange",
                LspManager.stamp(s, uri, null),
                true,
                () -> s.foldingRange(uri),
                (ranges, error) -> {
                    List<FoldRegions.Region> regions = error == null ? LspFolding.toRegions(ranges) : List.of();
                    Platform.runLater(() -> cb.accept(regions));
                });
    }

    /** True if {@code file}'s server is ready and advertises {@code colorProvider}. */
    public boolean supportsDocumentColor(Path file) {
        LanguageServerSession s = m.sessionFor(file);
        var caps = s == null ? null : s.capabilities();
        return caps != null && LspManager.eitherTrue(caps.getColorProvider());
    }

    /**
     * Requests the document's colour literals and delivers them on the FX thread, in document order (D9). Empty
     * when the server has none or no colour provider.
     */
    public void documentColors(Path file, Consumer<List<ColorSwatch>> cb) {
        LanguageServerSession s = m.sessionFor(file);
        if (s == null || !supportsDocumentColor(file)) {
            Platform.runLater(() -> cb.accept(List.of()));
            return;
        }
        String uri = LspManager.uri(file);
        m.latest.issue(
                uri,
                "documentColor",
                LspManager.stamp(s, uri, null),
                true,
                () -> s.documentColor(uri),
                (colors, error) -> {
                    List<ColorSwatch> out = error == null ? swatches(colors) : List.of();
                    Platform.runLater(() -> cb.accept(out));
                });
    }

    /**
     * Asks how the server would write {@code picked} (the literal's range with the colour the user chose) in place of
     * the literal, and delivers its choices on the FX thread, in the server's order. Empty when it has none or no
     * colour provider. A newer request for the same document supersedes an unanswered one, whose answer is dropped.
     */
    public void colorPresentations(Path file, ColorSwatch picked, Consumer<List<ColorChoice>> cb) {
        LanguageServerSession s = m.sessionFor(file);
        if (s == null || !supportsDocumentColor(file)) {
            Platform.runLater(() -> cb.accept(List.of()));
            return;
        }
        String uri = LspManager.uri(file);
        var range = new org.eclipse.lsp4j.Range(
                new Position(picked.line(), picked.column()), new Position(picked.endLine(), picked.endColumn()));
        var color = new org.eclipse.lsp4j.Color(picked.red(), picked.green(), picked.blue(), picked.alpha());
        m.latest.issue(
                uri,
                "colorPresentation",
                LspManager.stamp(s, uri, picked),
                true,
                () -> s.colorPresentation(uri, color, range),
                (presentations, error) -> {
                    List<ColorChoice> out = error == null ? choices(presentations, picked) : List.of();
                    Platform.runLater(() -> cb.accept(out));
                });
    }

    /**
     * Pure: the server's presentations as choices (null-safe). A presentation without a text edit writes its label
     * over the literal, as the protocol says; its additional edits follow the main one.
     */
    static List<ColorChoice> choices(@Nullable List<ColorPresentation> presentations, ColorSwatch literal) {
        if (presentations == null || presentations.isEmpty()) {
            return List.of();
        }
        List<ColorChoice> out = new ArrayList<>(presentations.size());
        for (ColorPresentation p : presentations) {
            if (p == null || p.getLabel() == null || p.getLabel().isEmpty()) {
                continue;
            }
            List<LspTextEdit> edits = new ArrayList<>(1);
            var main = p.getTextEdit();
            if (placeable(main)) {
                edits.add(edit(main));
            } else {
                edits.add(new LspTextEdit(
                        literal.line(), literal.column(), literal.endLine(), literal.endColumn(), p.getLabel()));
            }
            if (p.getAdditionalTextEdits() != null) {
                for (var extra : p.getAdditionalTextEdits()) {
                    if (placeable(extra)) {
                        edits.add(edit(extra));
                    }
                }
            }
            out.add(new ColorChoice(p.getLabel(), edits));
        }
        return List.copyOf(out);
    }

    private static boolean placeable(org.eclipse.lsp4j.@Nullable TextEdit e) {
        return e != null
                && e.getRange() != null
                && e.getRange().getStart() != null
                && e.getRange().getEnd() != null;
    }

    private static LspTextEdit edit(org.eclipse.lsp4j.TextEdit e) {
        return new LspTextEdit(
                e.getRange().getStart().getLine(),
                e.getRange().getStart().getCharacter(),
                e.getRange().getEnd().getLine(),
                e.getRange().getEnd().getCharacter(),
                e.getNewText() == null ? "" : e.getNewText());
    }

    /** Pure: the server's colour informations as swatches, in document order (null-safe). */
    static List<ColorSwatch> swatches(@Nullable List<ColorInformation> colors) {
        if (colors == null || colors.isEmpty()) {
            return List.of();
        }
        List<ColorSwatch> out = new ArrayList<>(colors.size());
        for (ColorInformation c : colors) {
            if (c == null || c.getRange() == null || c.getRange().getStart() == null || c.getColor() == null) {
                continue;
            }
            Position at = c.getRange().getStart();
            Position end = c.getRange().getEnd() == null ? at : c.getRange().getEnd();
            var color = c.getColor();
            out.add(new ColorSwatch(
                    at.getLine(),
                    at.getCharacter(),
                    color.getRed(),
                    color.getGreen(),
                    color.getBlue(),
                    color.getAlpha(),
                    end.getLine(),
                    end.getCharacter()));
        }
        out.sort(Comparator.comparingInt(ColorSwatch::line).thenComparingInt(ColorSwatch::column));
        return List.copyOf(out);
    }

    /**
     * Requests the nested selection-range chain at one position and delivers it on the FX thread as
     * {@code [start, end]} offset pairs, innermost first (see {@link LspSelection#toOffsetChain}). Empty when
     * the server has no provider or answers nothing, so the caller falls back to the local ladder.
     *
     * <p>{@code lineLengths} maps the document's lines to their lengths — the response is in LSP
     * line/character coordinates and the caller works in offsets, and doing the conversion here keeps the
     * editor free of {@code lsp4j}.
     */
    public void selectionRanges(Path file, int line, int character, int[] lineStarts, Consumer<List<int[]>> cb) {
        LanguageServerSession s = m.sessionFor(file);
        if (s == null || !selectionRangeProvider(s.capabilities())) {
            Platform.runLater(() -> cb.accept(List.of()));
            return;
        }
        s.selectionRange(LspManager.uri(file), List.of(new Position(line, character)))
                .whenComplete((ranges, error) -> {
                    List<int[]> chain = error == null ? LspSelection.toOffsetChain(ranges, lineStarts) : List.of();
                    Platform.runLater(() -> cb.accept(chain));
                });
    }

    /** True if {@code file}'s server is ready and advertises {@code workspace/symbol} (Go to Symbol). */
    public boolean supportsWorkspaceSymbols(Path file) {
        LanguageServerSession s = workspaceSession(file);
        return s != null && workspaceSymbolProvider(s.capabilities());
    }

    /**
     * The session {@code workspace/symbol} goes to for {@code file}: the one serving it, else — {@code file} in no
     * editor, a Project Map card's — the running one that would serve it, since the request names no document.
     */
    private @Nullable LanguageServerSession workspaceSession(Path file) {
        LanguageServerSession s = m.sessionFor(file);
        return s != null ? s : m.runningSessionFor(file);
    }

    /** Pure: whether the server advertises {@code workspace/symbol} (Boolean or options form). Null-safe. */
    static boolean workspaceSymbolProvider(org.eclipse.lsp4j.@Nullable ServerCapabilities caps) {
        return caps != null && LspManager.eitherTrue(caps.getWorkspaceSymbolProvider());
    }

    /**
     * Runs {@code workspace/symbol} on {@code anchorFile}'s server for {@code query} and delivers the matches
     * on the FX thread. Empty when no server serves the file (see {@link #workspaceSession}). Handles both the
     * legacy flat {@code SymbolInformation} and the modern {@code WorkspaceSymbol} response shapes (the latter may
     * carry a range-less URI-only location, mapped to line 0).
     */
    public void workspaceSymbols(Path anchorFile, String query, Consumer<List<WorkspaceSymbolMatch>> cb) {
        workspaceSymbols(workspaceSession(anchorFile), query, cb);
    }

    private static void workspaceSymbols(
            @Nullable LanguageServerSession s, String query, Consumer<List<WorkspaceSymbolMatch>> cb) {
        if (s == null) {
            Platform.runLater(() -> cb.accept(List.of()));
            return;
        }
        s.workspaceSymbol(query).whenComplete((result, error) -> {
            List<WorkspaceSymbolMatch> out = error == null ? toMatches(result, s) : List.of();
            Platform.runLater(() -> cb.accept(out));
        });
    }

    /**
     * {@link #workspaceSymbols} streamed: the server is asked for partial results, and {@code partial} gets every
     * match so far as batches arrive — coalesced, at most one FX update per {@link #PARTIAL_FLUSH_MILLIS}, so a
     * server that sends one batch per file does not flood the FX thread. {@code done} then gets them all (a server
     * that does not stream answers there alone). Both run on the FX thread. The returned {@code Runnable}
     * cancels: the request gets {@code $/cancelRequest} and neither callback runs after it.
     */
    public Runnable streamWorkspaceSymbols(
            Path anchorFile,
            String query,
            Consumer<List<WorkspaceSymbolMatch>> partial,
            Consumer<List<WorkspaceSymbolMatch>> done) {
        LanguageServerSession s = workspaceSession(anchorFile);
        if (s == null) {
            Platform.runLater(() -> done.accept(List.of()));
            return () -> {};
        }
        var stream = new SymbolStream(partial, done);
        var request = s.workspaceSymbol(query, batch -> stream.add(toMatches(batch, s)));
        // The anchor's companion server (LspCompanions) is asked too: its matches join the stream as they come,
        // and the reply waits for it, a short while at most. Spring Boot's symbols are its beans and mappings.
        LanguageServerSession companion = m.companions.of(LspManager.uri(anchorFile));
        CompletableFuture<List<WorkspaceSymbolMatch>> extra = companion == null || companion == s
                ? CompletableFuture.completedFuture(List.of())
                : companion
                        .workspaceSymbol(query)
                        .handle((result, error) ->
                                error == null ? toMatches(result, companion) : List.<WorkspaceSymbolMatch>of())
                        .completeOnTimeout(List.of(), COMPANION_SYMBOL_MILLIS, TimeUnit.MILLISECONDS);
        request.handle((result, error) -> error == null ? toMatches(result, s) : List.<WorkspaceSymbolMatch>of())
                .thenCombine(extra, (own, more) -> {
                    if (more.isEmpty()) {
                        return own;
                    }
                    List<WorkspaceSymbolMatch> both = new ArrayList<>(own);
                    both.addAll(more);
                    return both;
                })
                .exceptionally(failed -> List.of()) // a reply that cannot be read still ends the search
                .thenAccept(stream::finish);
        return () -> {
            stream.cancel();
            request.cancel(true);
            extra.cancel(true);
        };
    }

    /** How long a workspace-symbol search waits for the anchor's companion server. */
    static final long COMPANION_SYMBOL_MILLIS = 2_000;

    /** At most one partial-result update of the UI in this long. */
    static final long PARTIAL_FLUSH_MILLIS = 80;

    /**
     * One streamed {@code workspace/symbol}: gathers the batches on the reader thread and hands the UI the
     * matches so far, coalesced. A flush that lands after the reply is skipped: {@code done} carries everything.
     */
    static final class SymbolStream {
        private final Consumer<List<WorkspaceSymbolMatch>> partial;
        private final Consumer<List<WorkspaceSymbolMatch>> done;
        private final List<WorkspaceSymbolMatch> all = new ArrayList<>();
        private boolean flushScheduled;
        private boolean finished;
        private long lastFlushNanos;
        private volatile boolean cancelled;

        SymbolStream(Consumer<List<WorkspaceSymbolMatch>> partial, Consumer<List<WorkspaceSymbolMatch>> done) {
            this.partial = partial;
            this.done = done;
        }

        /** Reader thread: a batch arrived. Schedules one flush, unless one is already waiting. */
        void add(List<WorkspaceSymbolMatch> batch) {
            long delay;
            synchronized (this) {
                if (finished || cancelled || batch.isEmpty()) {
                    return;
                }
                all.addAll(batch);
                if (flushScheduled) {
                    return;
                }
                flushScheduled = true;
                long since = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - lastFlushNanos);
                delay = lastFlushNanos == 0 ? 0 : Math.max(0, PARTIAL_FLUSH_MILLIS - since);
            }
            if (delay == 0) {
                Platform.runLater(this::flush);
            } else {
                CompletableFuture.delayedExecutor(delay, TimeUnit.MILLISECONDS)
                        .execute(() -> Platform.runLater(this::flush));
            }
        }

        /** FX thread: the matches so far, to the UI. */
        private void flush() {
            List<WorkspaceSymbolMatch> snapshot;
            synchronized (this) {
                flushScheduled = false;
                lastFlushNanos = System.nanoTime();
                if (finished || cancelled) {
                    return;
                }
                snapshot = List.copyOf(all);
            }
            partial.accept(snapshot);
        }

        /** Reader thread: the reply. Everything gathered, plus what the reply itself carried, to {@code done}. */
        void finish(List<WorkspaceSymbolMatch> rest) {
            List<WorkspaceSymbolMatch> everything;
            synchronized (this) {
                if (cancelled) {
                    return;
                }
                finished = true;
                all.addAll(rest);
                everything = List.copyOf(all);
            }
            Platform.runLater(() -> {
                if (!cancelled) {
                    done.accept(everything);
                }
            });
        }

        void cancel() {
            cancelled = true;
        }
    }

    /**
     * The JDK and dependency types ({@code jdt://}) matching {@code query}, from the Java server of the project
     * holding {@code underRoot} — the classes the server-free index cannot see. Empty without
     * one. Delivered on the FX thread.
     */
    public void javaLibraryTypes(@Nullable Path underRoot, String query, Consumer<List<WorkspaceSymbolMatch>> cb) {
        LanguageServerSession s = m.javaSessionFor(underRoot);
        if (s == null || s.capabilities() == null) { // none, or not initialized yet
            Platform.runLater(() -> cb.accept(List.of()));
            return;
        }
        workspaceSymbols(s, query, all -> {
            List<WorkspaceSymbolMatch> types = new ArrayList<>();
            for (WorkspaceSymbolMatch m : all) {
                if (m.libraryUri() != null && LIBRARY_TYPE_KINDS.contains(m.kind())) {
                    types.add(m);
                }
            }
            cb.accept(types);
        });
    }

    /** Adds a {@code SymbolInformation} match (its location always carries a range). */
    private static void addSymbol(
            List<WorkspaceSymbolMatch> out,
            String name,
            String container,
            SymbolKind kind,
            Location loc,
            WireUris uris) {
        if (loc == null) {
            return;
        }
        Path p = uris.toPath(loc.getUri());
        Position start = loc.getRange() != null ? loc.getRange().getStart() : new Position(0, 0);
        if (p == null) {
            // A JDK or dependency symbol (jdtls's jdt:// class-file URI): kept, opened as library source.
            if (loc.getUri() != null && loc.getUri().startsWith(LspManager.JDT_SCHEME)) {
                out.add(new WorkspaceSymbolMatch(
                        name, container, kindName(kind), null, start.getLine(), start.getCharacter(), loc.getUri()));
            }
            return;
        }
        out.add(new WorkspaceSymbolMatch(name, container, kindName(kind), p, start.getLine(), start.getCharacter()));
    }

    /** A {@code workspace/symbol} reply, either shape, as matches. Empty for none. */
    static List<WorkspaceSymbolMatch> toMatches(
            @Nullable Either<List<? extends SymbolInformation>, List<? extends WorkspaceSymbol>> result,
            LanguageServerSession s) {
        List<WorkspaceSymbolMatch> out = new ArrayList<>();
        if (result == null) {
            return out;
        }
        if (result.isLeft()) {
            if (result.getLeft() != null) {
                for (SymbolInformation si : result.getLeft()) {
                    addSymbol(out, si.getName(), si.getContainerName(), si.getKind(), si.getLocation(), s.uris());
                }
            }
        } else if (result.getRight() != null) {
            out.addAll(toMatches(result.getRight(), s));
        }
        return out;
    }

    /**
     * {@code WorkspaceSymbol}s (a reply, or a partial-result batch) as matches. One with a URI-only location is
     * at line 0, and carries what {@link #resolveWorkspaceSymbol} needs when the server resolves symbols.
     */
    static List<WorkspaceSymbolMatch> toMatches(List<? extends WorkspaceSymbol> symbols, LanguageServerSession s) {
        List<WorkspaceSymbolMatch> out = new ArrayList<>(symbols.size());
        boolean resolves = LanguageServerSession.workspaceSymbolResolveProvider(s.capabilities());
        for (WorkspaceSymbol ws : symbols) {
            Either<Location, WorkspaceSymbolLocation> loc = ws.getLocation();
            if (loc == null) {
                continue;
            }
            if (loc.isLeft()) {
                addSymbol(out, ws.getName(), ws.getContainerName(), ws.getKind(), loc.getLeft(), s.uris());
            } else if (loc.getRight() != null) {
                Path p = s.uris().toPath(loc.getRight().getUri());
                if (p != null) {
                    out.add(new WorkspaceSymbolMatch(
                            ws.getName(),
                            ws.getContainerName(),
                            kindName(ws.getKind()),
                            p,
                            0,
                            0,
                            null,
                            resolves ? new LspManager.Unresolved(ws, s) : null));
                }
            }
        }
        return out;
    }

    /**
     * {@code match} with its real position: asked of its server ({@code workspaceSymbol/resolve}) when it came
     * without one, else {@code match} itself, at once. A failed or range-less answer leaves it at line 0 — the file
     * still opens. A resolved one is delivered on the FX thread.
     */
    static void resolveWorkspaceSymbol(WorkspaceSymbolMatch match, Consumer<WorkspaceSymbolMatch> cb) {
        LspManager.Unresolved u = match.unresolved();
        if (u == null) {
            cb.accept(match);
            return;
        }
        resolving(match, u).thenAccept(r -> Platform.runLater(() -> cb.accept(r)));
    }

    /**
     * {@code matches} with every unresolved one resolved ({@link #resolveWorkspaceSymbol}), in order, for a caller
     * that reads their lines. At once when none needs it; on the FX thread otherwise.
     */
    static void resolveWorkspaceSymbols(List<WorkspaceSymbolMatch> matches, Consumer<List<WorkspaceSymbolMatch>> cb) {
        if (matches.stream().noneMatch(WorkspaceSymbolMatch::needsResolve)) {
            cb.accept(matches);
            return;
        }
        List<CompletableFuture<WorkspaceSymbolMatch>> each = new ArrayList<>(matches.size());
        for (WorkspaceSymbolMatch match : matches) {
            LspManager.Unresolved u = match.unresolved();
            each.add(u == null ? CompletableFuture.completedFuture(match) : resolving(match, u));
        }
        CompletableFuture.allOf(each.toArray(CompletableFuture[]::new)).thenRun(() -> {
            List<WorkspaceSymbolMatch> out =
                    each.stream().map(CompletableFuture::join).toList();
            Platform.runLater(() -> cb.accept(out));
        });
    }

    /** The resolve request for one match; never fails (a failure is the match at its line 0, resolved). */
    private static CompletableFuture<WorkspaceSymbolMatch> resolving(
            WorkspaceSymbolMatch match, LspManager.Unresolved u) {
        return u.session
                .resolveWorkspaceSymbol(u.symbol)
                .handle((ws, error) -> error == null ? resolved(match, ws, u.session.uris()) : unresolvedAt0(match));
    }

    /** Pure: {@code match} at the start of the range {@code ws} now carries (in its file, if it names another). */
    static WorkspaceSymbolMatch resolved(WorkspaceSymbolMatch match, @Nullable WorkspaceSymbol ws, WireUris uris) {
        Either<Location, WorkspaceSymbolLocation> loc = ws == null ? null : ws.getLocation();
        if (loc == null
                || !loc.isLeft()
                || loc.getLeft() == null
                || loc.getLeft().getRange() == null) {
            return unresolvedAt0(match);
        }
        Position start = loc.getLeft().getRange().getStart();
        Path p = loc.getLeft().getUri() == null
                ? null
                : uris.toPath(loc.getLeft().getUri());
        return new WorkspaceSymbolMatch(
                match.name(),
                match.container(),
                match.kind(),
                p != null ? p : match.file(),
                start.getLine(),
                start.getCharacter(),
                match.libraryUri(),
                null);
    }

    private static WorkspaceSymbolMatch unresolvedAt0(WorkspaceSymbolMatch match) {
        return match.at(match.line(), match.character());
    }

    private static String kindName(SymbolKind k) {
        return k == null ? "" : k.toString().toLowerCase(Locale.ROOT);
    }

    private static final Set<String> LIBRARY_TYPE_KINDS = Set.of("class", "interface", "enum", "struct");
}
