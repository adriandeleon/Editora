package com.editora.ui;

import java.nio.file.ClosedWatchServiceException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.Watchable;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A watch cancelled while the window's {@link ProjectPanel#dispose} closes the watch service: the JDK's poller answers
 * the cancel with a {@link ClosedWatchServiceException}, which reached the uncaught-exception handler on the
 * "project-watch" worker and failed whichever Fx test ran then (ProjectMapResultsReview3FxTest in a full verify).
 */
@Tag("fx")
@org.junit.jupiter.api.extension.ExtendWith(DisposedPanels.class)
class ProjectPanelWatchCancelFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    /** A key whose service is closing: its cancel throws, as the JDK's does mid-close. */
    private static final class ClosingKey implements WatchKey {
        boolean asked;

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
            return false;
        }

        @Override
        public void cancel() {
            asked = true;
            throw new ClosedWatchServiceException();
        }

        @Override
        public Watchable watchable() {
            return Path.of("gone");
        }
    }

    @Test
    void aWatchCancelledWhileTheServiceClosesIsDroppedQuietly(@TempDir Path root) throws Exception {
        Files.createDirectories(root.resolve("src"));
        ProjectPanel panel = FxTestSupport.callOnFx(() -> {
            ProjectPanel p = DisposedPanels.track(new ProjectPanel(x -> {}, (a, b) -> {}, x -> {}, x -> false));
            p.watchWork = Runnable::run; // the watch worker's tasks in place: what they throw comes back here
            p.setRoot(root);
            return p;
        });
        Map<WatchKey, Path> keys = FxTestSupport.field(panel, "watchKeys");

        // A folder no longer shown: syncWatches cancels its key.
        ClosingKey stale = new ClosingKey();
        FxTestSupport.runOnFx(() -> {
            keys.put(stale, root.resolve("no-longer-expanded"));
            FxTestSupport.invoke(panel, "syncWatches");
        });
        assertTrue(stale.asked, "the stale folder's watch was cancelled");
        assertFalse(keys.containsKey(stale));

        // Every watch at once (the root went remote, or none).
        ClosingKey any = new ClosingKey();
        FxTestSupport.runOnFx(() -> {
            keys.put(any, root.resolve("src"));
            FxTestSupport.invoke(panel, "cancelAllWatches");
        });
        assertTrue(any.asked);
        assertTrue(keys.isEmpty());
    }
}
