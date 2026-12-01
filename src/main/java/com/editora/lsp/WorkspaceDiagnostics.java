package com.editora.lsp;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.PreviousResultId;
import org.eclipse.lsp4j.WorkspaceDiagnosticReport;
import org.eclipse.lsp4j.WorkspaceDocumentDiagnosticReport;
import org.eclipse.lsp4j.WorkspaceFullDocumentDiagnosticReport;
import org.eclipse.lsp4j.WorkspaceUnchangedDocumentDiagnosticReport;
import org.jspecify.annotations.Nullable;

/**
 * Pull diagnostics for the whole workspace ({@code workspace/diagnostic}, LSP 3.17), for {@link LspManager}: what makes
 * the Problems window's project scope real on a server that pulls rather than publishes (Pyright in its workspace mode,
 * basedpyright, vtsls, eslint, Roslyn).
 *
 * <p>Asked only while Problems shows the whole project, and only of a server whose diagnostic provider says
 * {@code workspaceDiagnostics}. One request per server at a time: it is asked when the project scope is chosen, when
 * the server's capabilities change or it is ready, after a save (debounced), and again at once on the server's
 * {@code workspace/diagnostic/refresh}. A server may hold the request open until something changes (a long poll) and
 * Pyright never answers it at all: it streams every change as a partial result instead. So while one is open a save
 * asks nothing more; a refresh, or the user's Build Workspace, cancels it and asks afresh.
 *
 * <p>Each file's result id is kept and sent back, so an unchanged file comes back as {@code unchanged} and nothing is
 * redone. Reports for files that are not open go where a closed file's published diagnostics go; an open document's
 * own pull or push stays the authority ({@link LspDiagnostics#onWorkspaceReport}). Memory is capped: at most
 * {@link #MAX_FILES_SHOWN} files with problems and {@link #MAX_DIAGNOSTICS_PER_FILE} problems each per server, and
 * {@link #MAX_RESULT_IDS} result ids.
 *
 * <p>Nothing here runs on the FX thread: requests are sent from a timer thread, and batches are read on the session's
 * reader thread; the results reach the FX thread the way published diagnostics do, one task per file that changed.
 */
final class WorkspaceDiagnostics {

    private static final Logger LOG = Logger.getLogger(WorkspaceDiagnostics.class.getName());

    /** How long after the last save the workspace is asked again: a "save all" asks once. */
    static final Duration AFTER_SAVE = Duration.ofSeconds(1);

    /** How long after a refresh, a capability change or the server's ready the workspace is asked. */
    static final Duration AFTER_REFRESH = Duration.ofMillis(300);

    /**
     * An answer that took at least this long was a long poll that the server ended because something changed: it is
     * asked again at once, or later changes would wait for the next save.
     */
    static final Duration LONG_POLL = Duration.ofSeconds(3);

    /** Files with problems a server's workspace reports may show at once; the rest wait for a later answer. */
    static final int MAX_FILES_SHOWN = 5_000;

    /** Problems kept per file from a workspace report: the Problems window cannot usefully list more. */
    static final int MAX_DIAGNOSTICS_PER_FILE = 1_000;

    /** Result ids kept per server: beyond this a file is simply reported in full again. */
    static final int MAX_RESULT_IDS = 50_000;

    private static final ScheduledThreadPoolExecutor TIMER = timer();

    private static ScheduledThreadPoolExecutor timer() {
        var timer = new ScheduledThreadPoolExecutor(1, r -> {
            Thread t = new Thread(r, "lsp-workspace-diagnostics");
            t.setDaemon(true);
            return t;
        });
        timer.setRemoveOnCancelPolicy(true);
        return timer;
    }

    private final LspDiagnostics diagnostics;

    WorkspaceDiagnostics(LspDiagnostics diagnostics) {
        this.diagnostics = diagnostics;
    }

    /** One server's workspace requests. Guarded by itself. */
    static final class State {
        /** The result id of each file last reported, by the server's URI: what the next request sends back. */
        final Map<String, String> resultIds = new HashMap<>();
        /** Files this server's workspace reports showed problems for, by the server's URI. */
        final Set<String> shown = new HashSet<>();

        @Nullable
        CompletableFuture<WorkspaceDiagnosticReport> inFlight;
        /** Bumped by each request sent: a batch or an answer of an older one is ignored. */
        long generation;

        long sentNanos;
        /** Failures in a row the server asked to be retried. */
        int retries;

        @Nullable
        ScheduledFuture<?> scheduled;

        boolean forcePending;
        /** Whether a file with problems was left out for {@link #MAX_FILES_SHOWN}: said once in the log. */
        boolean capped;

        /** Times a scheduled ask has run (sent or found one open): a test's witness that a debounce has passed. */
        long fired;
    }

    private final Map<LanguageServerSession, State> states = new ConcurrentHashMap<>();

    /** Whether Problems shows the whole project, the only time a workspace is asked. */
    private boolean active() {
        return !diagnostics.openDocumentDiagnosticsOnly;
    }

    /**
     * Asks {@code s} for its workspace's diagnostics after {@code delay}, coalescing with a request already waiting.
     * {@code force} cancels one the server is holding open and asks afresh; otherwise an open one is left to report.
     * Any thread.
     */
    void request(@Nullable LanguageServerSession s, boolean force, Duration delay) {
        if (s == null || s.isDisposed() || !active()) {
            return;
        }
        if (!WorkspaceDiagnosticReports.supported(s.capabilities())) {
            State state = states.get(s);
            if (state != null) {
                stop(s, state); // the server withdrew the capability: its open request answers nothing more
            }
            return;
        }
        State state = states.computeIfAbsent(s, k -> new State());
        synchronized (state) {
            boolean forced = force || state.forcePending;
            if (state.scheduled != null) {
                state.scheduled.cancel(false);
            }
            state.forcePending = forced;
            state.scheduled = TIMER.schedule(() -> fire(s, state), delay.toMillis(), TimeUnit.MILLISECONDS);
        }
    }

    private void fire(LanguageServerSession s, State state) {
        boolean force;
        synchronized (state) {
            state.scheduled = null;
            force = state.forcePending;
            state.forcePending = false;
        }
        send(s, state, force);
        synchronized (state) {
            state.fired++;
        }
    }

    /** Sends the request now (any thread but FX: the timer's). Package-private for tests. */
    void send(LanguageServerSession s, State state, boolean force) {
        if (states.get(s) != state) {
            return; // stopped while it waited
        }
        if (s.isDisposed() || !active()) {
            stop(s, state);
            return;
        }
        if (!WorkspaceDiagnosticReports.supported(s.capabilities())) {
            stop(s, state);
            return;
        }
        synchronized (state) {
            CompletableFuture<WorkspaceDiagnosticReport> open = state.inFlight;
            if (open != null && !open.isDone()) {
                if (!force) {
                    return; // the server holds it open and reports what changes on it
                }
                state.generation++; // before the cancel: its completion must not read as the new request's
                open.cancel(true); // sends $/cancelRequest
            }
            long generation = ++state.generation;
            List<PreviousResultId> previous = new ArrayList<>(state.resultIds.size());
            state.resultIds.forEach((uri, id) -> previous.add(new PreviousResultId(uri, id)));
            state.inFlight = null;
            state.sentNanos = System.nanoTime(); // before: an answer may come back on this very call
            CompletableFuture<WorkspaceDiagnosticReport> request = s.workspaceDiagnostic(
                    previous,
                    WorkspaceDiagnosticReports.identifier(s.capabilities()),
                    batch -> apply(s, state, generation, batch.getItems()));
            if (request == null) {
                return; // not ready: its ready (a capabilities refresh) asks again
            }
            state.inFlight = request;
            request.whenComplete((report, error) -> finished(s, state, generation, report, error));
        }
    }

    private void finished(
            LanguageServerSession s,
            State state,
            long generation,
            @Nullable WorkspaceDiagnosticReport report,
            @Nullable Throwable error) {
        long heldNanos;
        synchronized (state) {
            if (generation != state.generation) {
                return; // replaced, or stopped
            }
            state.inFlight = null;
            heldNanos = System.nanoTime() - state.sentNanos;
        }
        if (error == null) {
            boolean changed = report != null && apply(s, state, generation, report.getItems());
            synchronized (state) {
                state.retries = 0;
            }
            if (changed && heldNanos >= LONG_POLL.toNanos()) {
                request(s, false, AFTER_REFRESH); // a long poll ended by a change: listen again
            }
            return;
        }
        Throwable cause = WorkspaceDiagnosticReports.unwrap(error);
        if (cause instanceof CancellationException) {
            return;
        }
        if (s.isDisposed()) {
            forget(s);
            return;
        }
        int attempt;
        synchronized (state) {
            attempt = ++state.retries;
        }
        Duration retry = WorkspaceDiagnosticReports.retryDelay(cause, attempt);
        if (retry != null) {
            request(s, false, retry);
        } else {
            LOG.log(Level.FINE, "workspace/diagnostic failed on " + s.serverId(), cause);
        }
    }

    /**
     * Passes on the reports of one batch or answer; whether any file was reported in full (something changed).
     * Reader thread.
     */
    private boolean apply(
            LanguageServerSession s,
            State state,
            long generation,
            @Nullable List<WorkspaceDocumentDiagnosticReport> items) {
        if (items == null || items.isEmpty()) {
            return false;
        }
        boolean changed = false;
        synchronized (state) {
            if (generation != state.generation || !active() || s.isDisposed()) {
                return false;
            }
            for (WorkspaceDocumentDiagnosticReport item : items) {
                if (item == null) {
                    continue;
                }
                if (item.isWorkspaceUnchangedDocumentDiagnosticReport()) {
                    WorkspaceUnchangedDocumentDiagnosticReport same =
                            item.getWorkspaceUnchangedDocumentDiagnosticReport();
                    if (same != null && same.getUri() != null && state.resultIds.containsKey(same.getUri())) {
                        state.resultIds.put(same.getUri(), same.getResultId()); // what is shown is still right
                    }
                    continue;
                }
                WorkspaceFullDocumentDiagnosticReport full = item.getWorkspaceFullDocumentDiagnosticReport();
                if (full == null || full.getUri() == null) {
                    continue;
                }
                changed = true;
                applyFull(s, state, full);
            }
        }
        return changed;
    }

    private void applyFull(LanguageServerSession s, State state, WorkspaceFullDocumentDiagnosticReport full) {
        String uri = full.getUri();
        List<Diagnostic> items = full.getItems() == null ? List.of() : full.getItems();
        if (items.size() > MAX_DIAGNOSTICS_PER_FILE) {
            items = List.copyOf(items.subList(0, MAX_DIAGNOSTICS_PER_FILE));
        }
        boolean wasShown = state.shown.contains(uri);
        if (!items.isEmpty() && !wasShown && state.shown.size() >= MAX_FILES_SHOWN) {
            state.resultIds.remove(uri); // not shown: it must come back in full, not as "unchanged"
            if (!state.capped) {
                state.capped = true;
                LOG.info(() -> s.serverId() + ": workspace diagnostics capped at " + MAX_FILES_SHOWN + " files");
            }
            return;
        }
        var outcome = diagnostics.onWorkspaceReport(s, uri, full.getVersion(), items, wasShown);
        switch (outcome) {
            case DELIVERED -> {
                if (items.isEmpty()) {
                    state.shown.remove(uri);
                } else {
                    state.shown.add(uri);
                }
                keepResultId(state, uri, full.getResultId());
            }
            case CLEAN -> keepResultId(state, uri, full.getResultId());
            case DROPPED -> state.resultIds.remove(uri); // what is shown is not this report: never "unchanged" on it
        }
    }

    private static void keepResultId(State state, String uri, @Nullable String resultId) {
        if (resultId == null) {
            state.resultIds.remove(uri);
        } else if (state.resultIds.containsKey(uri) || state.resultIds.size() < MAX_RESULT_IDS) {
            state.resultIds.put(uri, resultId);
        }
    }

    /** Cancels {@code s}'s request and forgets what it reported (the scope narrowed, or the server is gone). */
    private void stop(LanguageServerSession s, State state) {
        states.remove(s, state);
        synchronized (state) {
            state.generation++;
            if (state.scheduled != null) {
                state.scheduled.cancel(false);
                state.scheduled = null;
            }
            CompletableFuture<WorkspaceDiagnosticReport> open = state.inFlight;
            state.inFlight = null;
            if (open != null) {
                open.cancel(true);
            }
            state.resultIds.clear();
            state.shown.clear();
        }
    }

    /** Stops asking {@code s}: it has gone. */
    void forget(@Nullable LanguageServerSession s) {
        if (s == null) {
            return;
        }
        State state = states.get(s);
        if (state != null) {
            stop(s, state);
        }
    }

    /** Stops every request: Problems no longer shows the whole project, and drops what closed files it listed. */
    void stopAll() {
        for (var e : List.copyOf(states.entrySet())) {
            stop(e.getKey(), e.getValue());
        }
    }

    /** Test seam: the state of {@code s}, or null when it is not asked. */
    @Nullable
    State stateForTest(LanguageServerSession s) {
        return states.get(s);
    }
}
