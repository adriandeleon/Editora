package com.editora.ui;

import java.nio.file.ClosedWatchServiceException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.Watchable;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A window closed while its project tree was changing which folders it watches. The {@code project-watch} thread
 * was cancelling a folder's watch as {@link ProjectPanel#dispose()} closed the watcher, and the JDK's Linux watcher
 * answers that cancel with a {@link ClosedWatchServiceException} (the key was still valid when asked; its cancel
 * reached the watcher's own thread behind the close). The exception left the thread uncaught: in the app an
 * "uncaught exception" in the log and the echo area, in a full {@code verify} a failed
 * {@code ProjectMapResultsReview3FxTest} whose panel was disposed after its last search.
 */
@Tag("fx")
class ProjectPanelWatchCloseRaceFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @Test
    void cancellingAWatchAsTheWindowClosesTheWatcherIsAStopNotAnUncaughtException(@TempDir Path dir) throws Exception {
        Path root = dir.toRealPath();
        Path gone = Files.createDirectory(root.resolve("gone"));
        List<Runnable> held = new CopyOnWriteArrayList<>();
        AtomicBoolean cancelled = new AtomicBoolean();
        ProjectPanel panel = FxTestSupport.callOnFx(() -> {
            ProjectPanel p = new ProjectPanel(x -> {}, (a, b) -> {}, x -> {}, x -> false);
            p.watchWork = Runnable::run;
            p.setRoot(root); // opens the watcher and watches the root
            return p;
        });
        try {
            // A folder watched before and wanted no more (a collapsed folder, a Map search cleared): its key is
            // cancelled by the next sync, on the watch thread. The window closes as that cancel is under way.
            WatchKey closing = new ClosingKey(gone, () -> {
                cancelled.set(true);
                FxTestSupport.runOnFxUnchecked(panel::dispose);
                // What LinuxWatchKey.cancel() throws when its cancel request lands behind the watcher's close.
                throw new ClosedWatchServiceException();
            });
            FxTestSupport.runOnFx(() -> {
                Map<WatchKey, Path> keys = FxTestSupport.field(panel, "watchKeys");
                keys.put(closing, gone);
                panel.watchWork = held::add; // the sync's work waits, as it would on the project-watch thread
                FxTestSupport.invoke(panel, "syncWatches");
            });
            assertFalse(held.isEmpty(), "the sync handed its work to the watch thread");

            // Run here, off the FX thread, as the project-watch thread runs it: what it throws is uncaught there.
            for (Runnable work : held) {
                assertDoesNotThrow(work::run, "a watcher closed by the window is a stop, not a failure");
            }
            assertTrue(cancelled.get(), "the folder's watch was cancelled as the window closed");
            assertTrue(FxTestSupport.<Boolean>field(panel, "disposed"));
        } finally {
            FxTestSupport.runOnFx(() -> {
                if (!FxTestSupport.<Boolean>field(panel, "disposed")) {
                    panel.dispose();
                }
            });
        }
    }

    /** A watch key whose {@code cancel()} runs {@code onCancel}: the moment the test closes the window. */
    private record ClosingKey(Path dir, Runnable onCancel) implements WatchKey {

        @Override
        public boolean isValid() {
            return true;
        }

        @Override
        public List<WatchEvent<?>> pollEvents() {
            return List.of();
        }

        @Override
        public boolean reset() {
            return true;
        }

        @Override
        public void cancel() {
            onCancel.run();
        }

        @Override
        public Watchable watchable() {
            return dir;
        }
    }
}
