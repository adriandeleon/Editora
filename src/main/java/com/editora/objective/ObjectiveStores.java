package com.editora.objective;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.editora.config.SharedConfig;
import com.editora.process.BlockingTasks;
import org.jspecify.annotations.Nullable;

/**
 * The app's one objective store and the ordered chain every change goes through, as {@code SessionCatalogs} is for
 * the session catalog. One per {@link SharedConfig}, kept with it ({@link SharedConfig#kept}); the config's shutdown
 * waits a little for writes still queued ({@link SharedConfig#awaitAtQuit}).
 *
 * <p>Nothing makes one unless the ADE opens with objectives switched on ({@link #enabled}).
 */
public final class ObjectiveStores {

    /** The system property that switches the experiment on (decision D2). */
    public static final String SWITCH = "editora.adeObjectives";

    private static final Logger LOG = Logger.getLogger(ObjectiveStores.class.getName());

    private final Path configDir;

    /** How the developer left the objectives' views: kept with the store, one per config (C1). */
    private final ObjectiveViewState view;

    /** The store once opened, else {@code null}; guarded by {@code this}. */
    private @Nullable ObjectiveStore store;

    /** Its first open; guarded by {@code this}. */
    private @Nullable CompletableFuture<ObjectiveStore> opening;

    /** The last task on the chain; guarded by {@code this}. */
    private CompletableFuture<?> tail = CompletableFuture.completedFuture(null);

    private ObjectiveStores(SharedConfig shared) {
        this.configDir = shared.getConfigDir();
        this.view = new ObjectiveViewState(configDir);
        shared.awaitAtQuit(this::awaitWrites);
    }

    /** How the developer left the objectives' views (C1): which cards were open, Mission Control's filter. */
    public ObjectiveViewState view() {
        return view;
    }

    /** Whether objectives are switched on: {@code -Deditora.adeObjectives=true}. */
    public static boolean enabled() {
        return Boolean.getBoolean(SWITCH);
    }

    /** {@code shared}'s objective store, made the first time it is asked for (the store itself opens lazily). */
    public static ObjectiveStores of(SharedConfig shared) {
        return shared.kept(ObjectiveStores.class, ObjectiveStores::new);
    }

    /** The store, read off the FX thread the first time it is asked for; a failed open is tried again next time. */
    public synchronized CompletableFuture<ObjectiveStore> open() {
        CompletableFuture<ObjectiveStore> open = opening;
        if (open == null || open.isCompletedExceptionally()) {
            Path dir = configDir;
            open = CompletableFuture.supplyAsync(
                    () -> {
                        ObjectiveStore opened = new ObjectiveStore(dir);
                        synchronized (this) {
                            store = opened;
                        }
                        return opened;
                    },
                    BlockingTasks.named("objective-store-open"));
            opening = open;
        }
        return open;
    }

    /** The store when it is open, else {@code null}. */
    public synchronized @Nullable ObjectiveStore ifOpen() {
        return store;
    }

    /**
     * Runs {@code task} on the store, off the FX thread and after every task given before it. A task that fails is
     * logged and the next one runs. The future completes when this task has run.
     */
    public synchronized CompletableFuture<Void> run(Consumer<ObjectiveStore> task) {
        CompletableFuture<ObjectiveStore> open = open();
        CompletableFuture<Void> next = tail.handle((done, failure) -> Boolean.TRUE)
                .thenCombine(open, (ignored, opened) -> opened)
                .thenAcceptAsync(task, BlockingTasks.named("objective-store"));
        tail = next.exceptionally(failure -> {
            LOG.log(Level.WARNING, "An objective store task failed", failure);
            return null;
        });
        return next;
    }

    /** Waits, for two seconds at most, for the tasks still queued. */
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
            LOG.log(Level.WARNING, "The objective store's last writes did not finish before the quit", e);
        }
    }
}
