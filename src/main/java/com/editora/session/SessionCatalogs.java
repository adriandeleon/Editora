package com.editora.session;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import com.editora.config.AgentSessionHistory;
import com.editora.config.SharedConfig;
import com.editora.process.BlockingTasks;
import org.jspecify.annotations.Nullable;

/**
 * The app's one session catalog ({@code sessions/index.json}, docs/ade-sessions.md) and what is kept with it: the
 * ordered chain every change goes through, and the AI Agent panel's Chats rows. One per {@link SharedConfig}, kept
 * with it ({@link SharedConfig#kept}) and reached through {@link #of}: {@code config} does not name this package, which
 * depends on {@code agent} and {@code io} (ArchitectureTest's package-cycle guard). The config's {@link
 * SharedConfig#shutdown} still waits for the catalog writes still queued, at the same point as before: this registers
 * that wait with {@link SharedConfig#awaitAtQuit} as it is made.
 *
 * <p>Nothing on an IDE-only start makes one: it is made when the ADE opens or a chat is first remembered.
 */
public final class SessionCatalogs {

    private static final Logger LOG = Logger.getLogger(SessionCatalogs.class.getName());

    private final Path configDir;
    private final SharedConfig shared;

    /** The session catalog once opened, else {@code null}; guarded by {@code this}. */
    private @Nullable SessionCatalog catalog;

    /** Its first open, on a thread of its own; guarded by {@code this}. */
    private @Nullable CompletableFuture<SessionCatalog> opening;

    /** The last task on the catalog chain; guarded by {@code this}. */
    private CompletableFuture<?> tail = CompletableFuture.completedFuture(null);

    /** The AI Agent panel's Chats rows, kept as the catalog changes; null until first listed. FX thread only. */
    private @Nullable ObservableList<AgentSessionHistory.Entry> chats;

    /** What waits on the FX thread for {@link #chats} to be listed, in the order it asked. FX thread only. */
    private final List<Consumer<ObservableList<AgentSessionHistory.Entry>>> waitingForChats = new ArrayList<>();

    private SessionCatalogs(SharedConfig shared) {
        this.shared = shared;
        this.configDir = shared.getConfigDir();
        shared.awaitAtQuit(this::awaitWrites); // it writes its own index, not through the config writer
    }

    /** {@code shared}'s session catalog, made the first time it is asked for (the catalog itself opens lazily). */
    public static SessionCatalogs of(SharedConfig shared) {
        return shared.kept(SessionCatalogs.class, SessionCatalogs::new);
    }

    /**
     * The catalog, opened (with its one-time import of {@code agent-sessions.json}) on a thread of its own the first
     * time it is asked for. An open that failed is tried again the next time it is asked for, not kept (ADE full review
     * 2026-12-10, L8).
     */
    public synchronized CompletableFuture<SessionCatalog> open() {
        CompletableFuture<SessionCatalog> open = opening;
        if (open == null || open.isCompletedExceptionally()) {
            Path dir = configDir;
            open = CompletableFuture.supplyAsync(
                    () -> {
                        SessionCatalog opened = SessionCatalog.open(dir);
                        synchronized (this) {
                            catalog = opened;
                        }
                        return opened;
                    },
                    BlockingTasks.named("session-catalog-open"));
            opening = open;
        }
        return open;
    }

    /** The catalog when it is open, else {@code null} (nothing asked for it yet, or it is opening). */
    public synchronized @Nullable SessionCatalog ifOpen() {
        return catalog;
    }

    /**
     * Runs {@code task} on the catalog, off the FX thread and after every task given before it: the one way the IDE
     * and the ADE change the catalog. Each change rewrites the index, and a find-then-add must not race another, so
     * the tasks run one at a time in order. A task that fails is logged and the next one runs; the config's {@link
     * SharedConfig#shutdown} waits (a little) for those still queued. The future completes when this task has run.
     */
    public synchronized CompletableFuture<Void> run(Consumer<SessionCatalog> task) {
        CompletableFuture<SessionCatalog> open = open();
        CompletableFuture<Void> next = tail.handle(
                        (done, failure) -> Boolean.TRUE) // a failed task does not stop the ones after it
                .thenCombine(open, (ignored, opened) -> opened)
                .thenAcceptAsync(task, BlockingTasks.named("session-catalog"));
        tail = next.exceptionally(failure -> {
            LOG.log(Level.WARNING, "A session catalog task failed", failure);
            return null;
        });
        return next;
    }

    /** The Chats rows once listed by {@link #chats(Consumer)}, else {@code null}. FX thread. */
    public @Nullable ObservableList<AgentSessionHistory.Entry> chatsIfListed() {
        return chats;
    }

    /**
     * Hands {@code then}, on the FX thread, the chats the AI Agent panel lists: the catalog's chats that are not
     * archived ({@link CatalogChats#entriesOf}), one list for every window, kept current as the catalog changes —
     * here, in another window or in the ADE. At once when it is listed; else the catalog opens (if nothing opened it
     * yet) and is listed off the FX thread first, as the old history's first read was (PERF-01, Pauta 6.2.0). Calls
     * made meanwhile run in the order they were made. A catalog that cannot be opened lists nothing.
     */
    public void chats(Consumer<ObservableList<AgentSessionHistory.Entry>> then) {
        ObservableList<AgentSessionHistory.Entry> listed = chats;
        if (listed != null && waitingForChats.isEmpty()) {
            then.accept(listed);
            return;
        }
        waitingForChats.add(then);
        if (waitingForChats.size() > 1) {
            return; // the listing is under way
        }
        // A task on the catalog chain: every change made through the chain lands either before the first list is
        // taken or after the observer is in place, and each one's rows reach the FX thread after the first list.
        run(opened -> {
                    opened.observe(all -> {
                        List<AgentSessionHistory.Entry> rows = CatalogChats.entriesOf(all);
                        shared.fxThread().execute(() -> {
                            ObservableList<AgentSessionHistory.Entry> shown = chats;
                            // A chat's status or unread mark changes often and is not in its row: no change, no
                            // event (each window's Chats list relists its worktrees on one).
                            if (shown != null && !shown.equals(rows)) {
                                shown.setAll(rows);
                            }
                        });
                    });
                    List<AgentSessionHistory.Entry> first = CatalogChats.entriesOf(opened.list());
                    shared.fxThread().execute(() -> listChats(first));
                })
                .whenComplete((done, failure) -> {
                    if (failure != null) {
                        LOG.log(Level.WARNING, "The session catalog could not be listed", failure);
                        shared.fxThread().execute(() -> listChats(List.of()));
                    }
                });
    }

    /** The Chats rows are listed: kept from now on, and handed to everything that waited. FX thread. */
    private void listChats(List<AgentSessionHistory.Entry> first) {
        ObservableList<AgentSessionHistory.Entry> list = chats;
        if (list == null) {
            list = FXCollections.observableArrayList(first);
            chats = list;
        }
        List<Consumer<ObservableList<AgentSessionHistory.Entry>>> waiting = new ArrayList<>(waitingForChats);
        waitingForChats.clear();
        for (Consumer<ObservableList<AgentSessionHistory.Entry>> w : waiting) {
            w.accept(list);
        }
    }

    /** Waits, for two seconds at most, for the catalog tasks still queued: each is a write of the index. */
    private void awaitWrites() {
        CompletableFuture<?> last;
        synchronized (this) {
            last = tail;
        }
        try {
            last.get(2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException e) {
            LOG.log(Level.WARNING, "The session catalog's last writes did not finish before the quit", e);
        }
    }
}
