package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import javafx.animation.Animation;
import javafx.animation.PauseTransition;
import javafx.event.ActionEvent;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;

import com.editora.ui.ProjectPanel.FsChange;
import com.editora.ui.ProjectPanel.FsKind;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Any file event in a watched folder used to rebuild the whole project tree on the FX thread — a new
 * {@code TreeItem} per entry of every expanded directory — and Editora's own saves counted as such events.
 * The watcher now re-lists the one directory whose entries changed and keeps the rows that are still right.
 */
@Tag("fx")
@org.junit.jupiter.api.extension.ExtendWith(DisposedPanels.class)
class ProjectPanelIncrementalRefreshFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static ProjectPanel panel(Path root, AtomicInteger external) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            ProjectPanel p = DisposedPanels.track(new ProjectPanel(x -> {}, (a, b) -> {}, x -> {}, x -> false));
            p.setOnExternalChange(external::incrementAndGet);
            p.setRoot(root);
            return p;
        });
    }

    private static <T> T await(Callable<T> probe) throws Exception {
        List<T> value = new ArrayList<>(Collections.singletonList(null));
        PulseChecks.until(
                () -> {
                    value.set(0, FxTestSupport.callOnFx(probe::call));
                    return value.get(0) != null;
                },
                "timed out",
                Duration.ofSeconds(5));
        return value.get(0);
    }

    /** Waits until the watcher has registered {@code dir}: from then on a change there sends an event. */
    private static void awaitWatched(ProjectPanel panel, Path dir) throws Exception {
        java.util.Map<?, Path> keys = FxTestSupport.field(panel, "watchKeys");
        await(() -> keys.containsValue(dir) ? true : null);
    }

    private static TreeItem<Path> child(TreeItem<Path> parent, Path path) {
        return parent.getChildren().stream()
                .filter(item -> path.equals(item.getValue()))
                .findFirst()
                .orElse(null);
    }

    /**
     * Hands the debounce handler one synthetic watcher batch, as the watch loop would, and ends the debounce as its
     * tick does. The real watcher sees the test's own write too: when its batch had already started the debounce,
     * that tick came after this one had drained everything, found nothing recorded and refreshed the whole tree.
     */
    private static void deliver(ProjectPanel panel, Path dir, List<FsChange> batch) {
        ProjectWatchChanges changes = FxTestSupport.field(panel, "watchChanges");
        changes.add(dir, batch, false);
        PauseTransition debounce = FxTestSupport.field(panel, "watchDebounce");
        debounce.stop();
        debounce.getOnFinished().handle(new ActionEvent());
    }

    @Test
    void anExternalCreateRelistsOnlyItsFolderAndKeepsEveryOtherRow(@TempDir Path root) throws Exception {
        Path one = Files.createDirectory(root.resolve("one"));
        Path two = Files.createDirectory(root.resolve("two"));
        Path a = Files.writeString(one.resolve("a.txt"), "a");
        Path z = Files.writeString(one.resolve("z.txt"), "z");
        Path other = Files.writeString(two.resolve("other.txt"), "o");
        AtomicInteger external = new AtomicInteger();
        ProjectPanel panel = panel(root, external);
        try {
            TreeView<Path> tree = FxTestSupport.field(panel, "tree");
            TreeItem<Path> rootItem = FxTestSupport.callOnFx(tree::getRoot);
            TreeItem<Path> oneItem = await(() -> child(rootItem, one));
            TreeItem<Path> twoItem = await(() -> child(rootItem, two));
            FxTestSupport.runOnFx(() -> {
                oneItem.setExpanded(true);
                twoItem.setExpanded(true);
            });
            TreeItem<Path> aItem = await(() -> child(oneItem, a));
            TreeItem<Path> zItem = await(() -> child(oneItem, z));
            TreeItem<Path> otherItem = await(() -> child(twoItem, other));
            FxTestSupport.runOnFx(() -> tree.getSelectionModel().select(zItem));
            int listsBefore = FxTestSupport.callOnFx(() -> panel.directoryListCountForTest);
            int treeBefore = FxTestSupport.callOnFx(() -> panel.treeRefreshCountForTest);

            // The real watcher, end to end: another program drops a file into one/.
            Path fresh = Files.writeString(one.resolve("m.txt"), "m");
            TreeItem<Path> freshItem = await(() -> child(oneItem, fresh));

            assertEquals(
                    List.of(a, fresh, z),
                    FxTestSupport.callOnFx(() -> oneItem.getChildren().stream()
                            .map(TreeItem::getValue)
                            .toList()));
            assertSame(aItem, FxTestSupport.callOnFx(() -> child(oneItem, a)), "an unchanged row is the same node");
            assertSame(zItem, FxTestSupport.callOnFx(() -> child(oneItem, z)));
            assertSame(oneItem, FxTestSupport.callOnFx(() -> child(rootItem, one)));
            assertSame(twoItem, FxTestSupport.callOnFx(() -> child(rootItem, two)));
            assertSame(otherItem, FxTestSupport.callOnFx(() -> child(twoItem, other)));
            assertTrue(FxTestSupport.callOnFx(oneItem::isExpanded));
            assertSame(
                    zItem, FxTestSupport.callOnFx(() -> tree.getSelectionModel().getSelectedItem()));
            assertEquals(0, FxTestSupport.callOnFx(() -> panel.treeRefreshCountForTest) - treeBefore);
            assertEquals(
                    1,
                    FxTestSupport.callOnFx(() -> panel.directoryListCountForTest) - listsBefore,
                    "only one/ was listed again — not the root, not two/");
            assertTrue(freshItem.isLeaf());
            assertEquals(1, external.get(), "and it is still an external change (#529)");
        } finally {
            FxTestSupport.runOnFx(panel::dispose);
        }
    }

    @Test
    void aSaveEditoraMadeItselfRebuildsNothingAndIsNotAnExternalChange(@TempDir Path root) throws Exception {
        Path file = Files.writeString(root.resolve("open.txt"), "v1");
        AtomicInteger external = new AtomicInteger();
        ProjectPanel panel = panel(root, external);
        try {
            TreeView<Path> tree = FxTestSupport.field(panel, "tree");
            TreeItem<Path> rootItem = FxTestSupport.callOnFx(tree::getRoot);
            TreeItem<Path> fileItem = await(() -> child(rootItem, file));
            PauseTransition debounce = FxTestSupport.field(panel, "watchDebounce");
            // Each tick that came and went, seen as it ends: a status read now and then can miss a whole tick.
            AtomicInteger ticks = new AtomicInteger();
            FxTestSupport.runOnFx(() -> debounce.statusProperty().addListener((o, was, now) -> {
                if (was == Animation.Status.RUNNING && now == Animation.Status.STOPPED) {
                    ticks.incrementAndGet();
                }
            }));
            // The tree lists the folder before the watch on it is registered (off the FX thread): a write before
            // that sends no event at all.
            awaitWatched(panel, root);

            // What a save does on disk: a sibling temporary file renamed over the target.
            FxTestSupport.runOnFx(() -> panel.noteLocalWrite(file));
            Path tmp = Files.writeString(root.resolve(".open.txt.123.editora-tmp"), "v2");
            Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            // The watcher reports the rename as open.txt being created; wait for that tick to come and go.
            await(() -> ticks.get() > 0 && debounce.getStatus() == Animation.Status.STOPPED ? true : null);

            assertEquals(0, FxTestSupport.callOnFx(() -> panel.treeRefreshCountForTest));
            assertEquals(0, FxTestSupport.callOnFx(() -> panel.directoryListCountForTest));
            assertEquals(0, external.get(), "Git, diffs and the index are not told an outsider changed the project");
            assertSame(fileItem, FxTestSupport.callOnFx(() -> child(rootItem, file)));
        } finally {
            FxTestSupport.runOnFx(panel::dispose);
        }
    }

    /**
     * macOS has no native watcher in the JDK: the polling one reports a save up to two seconds later, as the
     * file having been modified. The window in which a watch event is taken for Editora's own save was
     * shorter than that, so there every save came back as somebody else's change.
     */
    @Test
    void aSaveAPollingWatcherReportsSecondsLaterIsStillEditorasOwn(@TempDir Path root) throws Exception {
        Path file = Files.writeString(root.resolve("open.txt"), "v1");
        AtomicInteger external = new AtomicInteger();
        ProjectPanel panel = panel(root, external);
        try {
            TreeView<Path> tree = FxTestSupport.field(panel, "tree");
            TreeItem<Path> rootItem = FxTestSupport.callOnFx(tree::getRoot);
            await(() -> child(rootItem, file));
            AtomicLong clock = new AtomicLong(1_000_000);
            long debounce = (long) FxTestSupport.<PauseTransition>field(panel, "watchDebounce")
                    .getDuration()
                    .toMillis();
            long latest = ProjectPanel.POLLING_WATCH_INTERVAL_MS + debounce;
            assertTrue(ProjectPanel.localWriteWindowMs(true) > latest, "the window outlasts a whole poll");

            FxTestSupport.runOnFx(() -> {
                panel.localWriteClockForTest = clock::get;
                panel.localWriteWindowMs = ProjectPanel.localWriteWindowMs(true);
                panel.noteLocalWrite(file);
                clock.addAndGet(latest);
                deliver(panel, root, List.of(new FsChange(file, FsKind.CHANGED)));
            });
            assertEquals(0, external.get(), "the save's own event, however late the poll made it");
            assertEquals(0, FxTestSupport.callOnFx(() -> panel.directoryListCountForTest));

            FxTestSupport.runOnFx(() -> {
                clock.addAndGet(ProjectPanel.localWriteWindowMs(true));
                deliver(panel, root, List.of(new FsChange(file, FsKind.CHANGED)));
            });
            assertEquals(1, external.get(), "a change after the window is somebody else's");
        } finally {
            FxTestSupport.runOnFx(panel::dispose);
        }
    }

    @Test
    void thePollingWatcherIsToldFromANativeOne() {
        assertTrue(ProjectPanel.isPollingWatcher(new PollingWatchService()));
        assertFalse(ProjectPanel.isPollingWatcher(new NativeWatcher()));
        assertFalse(ProjectPanel.isPollingWatcher(null));
        assertTrue(ProjectPanel.localWriteWindowMs(false) < ProjectPanel.localWriteWindowMs(true));
    }

    /** Named as the JDK's own is ({@code sun.nio.fs.PollingWatchService}); it is not on every platform's JDK. */
    private static class PollingWatchService implements WatchService {
        @Override
        public void close() {}

        @Override
        public WatchKey poll() {
            return null;
        }

        @Override
        public WatchKey poll(long timeout, TimeUnit unit) {
            return null;
        }

        @Override
        public WatchKey take() {
            return null;
        }
    }

    private static final class NativeWatcher extends PollingWatchService {}

    @Test
    void aFirstSaveOfANewFileStillAppearsInTheTree(@TempDir Path root) throws Exception {
        Files.writeString(root.resolve("old.txt"), "old");
        AtomicInteger external = new AtomicInteger();
        ProjectPanel panel = panel(root, external);
        try {
            TreeView<Path> tree = FxTestSupport.field(panel, "tree");
            TreeItem<Path> rootItem = FxTestSupport.callOnFx(tree::getRoot);
            TreeItem<Path> oldItem = await(() -> child(rootItem, root.resolve("old.txt")));
            Path fresh = root.resolve("new.txt");
            Files.writeString(fresh, "new");
            FxTestSupport.runOnFx(() -> {
                panel.noteLocalWrite(fresh);
                deliver(panel, root, List.of(new FsChange(fresh, FsKind.CREATED)));
            });

            await(() -> child(rootItem, fresh));
            assertSame(oldItem, FxTestSupport.callOnFx(() -> child(rootItem, root.resolve("old.txt"))));
            assertEquals(0, FxTestSupport.callOnFx(() -> panel.treeRefreshCountForTest));
        } finally {
            FxTestSupport.runOnFx(panel::dispose);
        }
    }

    /**
     * A folder is listed, then watched off the FX thread; a file made in between sends no event, so what the folder
     * holds once watched is compared with its rows. That difference used to be recorded as an overflow, and the tick
     * rebuilt the whole tree: on a slow runner the registration landed after the test's first save, and
     * {@link #aFirstSaveOfANewFileStillAppearsInTheTree} and
     * {@link #anExternalCreateRelistsOnlyItsFolderAndKeepsEveryOtherRow} saw one whole-tree refresh. The registration is
     * held here until the file is written.
     */
    @Test
    void aFileMadeBeforeItsFolderWasWatchedRelistsThatFolderAlone(@TempDir Path root) throws Exception {
        Path old = Files.writeString(root.resolve("old.txt"), "old");
        List<Runnable> held = new ArrayList<>();
        boolean[] released = {false};
        ProjectPanel panel = FxTestSupport.callOnFx(() -> {
            ProjectPanel p = DisposedPanels.track(new ProjectPanel(x -> {}, (a, b) -> {}, x -> {}, x -> false));
            Executor pool = FxTestSupport.field(p, "watchPool");
            p.watchWork = task -> {
                synchronized (held) {
                    if (!released[0]) {
                        held.add(task);
                        return;
                    }
                }
                pool.execute(task);
            };
            p.setRoot(root);
            return p;
        });
        try {
            TreeView<Path> tree = FxTestSupport.field(panel, "tree");
            TreeItem<Path> rootItem = FxTestSupport.callOnFx(tree::getRoot);
            TreeItem<Path> oldItem = await(() -> child(rootItem, old));
            PauseTransition debounce = FxTestSupport.field(panel, "watchDebounce");
            AtomicInteger ticks = new AtomicInteger();
            FxTestSupport.runOnFx(() -> debounce.statusProperty().addListener((o, was, now) -> {
                if (was == Animation.Status.RUNNING && now == Animation.Status.STOPPED) {
                    ticks.incrementAndGet();
                }
            }));
            int listsBefore = FxTestSupport.callOnFx(() -> panel.directoryListCountForTest);

            Path fresh = Files.writeString(root.resolve("new.txt"), "new");
            List<Runnable> registrations;
            synchronized (held) {
                released[0] = true;
                registrations = List.copyOf(held);
            }
            assertFalse(registrations.isEmpty(), "precondition: the watch on the root was held");
            registrations.forEach(Runnable::run); // off the FX thread, as the watch pool does

            await(() -> ticks.get() > 0 && debounce.getStatus() == Animation.Status.STOPPED ? true : null);
            await(() -> child(rootItem, fresh));
            assertEquals(0, FxTestSupport.callOnFx(() -> panel.treeRefreshCountForTest), "not the whole tree");
            assertEquals(
                    1,
                    FxTestSupport.callOnFx(() -> panel.directoryListCountForTest) - listsBefore,
                    "the root listed again, once");
            assertSame(oldItem, FxTestSupport.callOnFx(() -> child(rootItem, old)));
        } finally {
            FxTestSupport.runOnFx(panel::dispose);
        }
    }

    @Test
    void aFileThatIsOnlyModifiedRebuildsNothingButStillReachesGitAndDiffs(@TempDir Path root) throws Exception {
        Path log = Files.writeString(root.resolve("build.log"), "1");
        AtomicInteger external = new AtomicInteger();
        ProjectPanel panel = panel(root, external);
        try {
            TreeView<Path> tree = FxTestSupport.field(panel, "tree");
            TreeItem<Path> rootItem = FxTestSupport.callOnFx(tree::getRoot);
            await(() -> child(rootItem, log));

            FxTestSupport.runOnFx(() -> deliver(panel, root, List.of(new FsChange(log, FsKind.CHANGED))));
            assertEquals(1, external.get());
            // A writer that keeps going is coalesced: the second notice waits for the throttle.
            FxTestSupport.runOnFx(() -> deliver(panel, root, List.of(new FsChange(log, FsKind.CHANGED))));
            FxTestSupport.runOnFx(() -> deliver(panel, root, List.of(new FsChange(log, FsKind.CHANGED))));
            assertEquals(1, external.get());
            PauseTransition throttle = FxTestSupport.field(panel, "externalThrottle");
            assertEquals(Animation.Status.RUNNING, FxTestSupport.callOnFx(throttle::getStatus));
            FxTestSupport.runOnFx(() -> throttle.getOnFinished().handle(new ActionEvent()));
            assertEquals(2, external.get(), "the held-back notice is delivered once, not dropped");

            assertEquals(0, FxTestSupport.callOnFx(() -> panel.treeRefreshCountForTest));
            assertEquals(0, FxTestSupport.callOnFx(() -> panel.directoryListCountForTest));
        } finally {
            FxTestSupport.runOnFx(panel::dispose);
        }
    }

    @Test
    void aWholeTreeRefreshKeepsTheRowsToo(@TempDir Path root) throws Exception {
        Path sub = Files.createDirectory(root.resolve("sub"));
        Path kept = Files.writeString(sub.resolve("kept.txt"), "k");
        ProjectPanel panel = panel(root, new AtomicInteger());
        try {
            TreeView<Path> tree = FxTestSupport.field(panel, "tree");
            TreeItem<Path> rootItem = FxTestSupport.callOnFx(tree::getRoot);
            TreeItem<Path> subItem = await(() -> child(rootItem, sub));
            FxTestSupport.runOnFx(() -> subItem.setExpanded(true));
            TreeItem<Path> keptItem = await(() -> child(subItem, kept));
            // Remove the watch so only the explicit refresh (the focus-regain path) can pick the change up.
            FxTestSupport.runOnFx(() -> FxTestSupport.invoke(panel, "cancelAllWatches"));
            Path added = Files.writeString(sub.resolve("added.txt"), "a");

            FxTestSupport.runOnFx(panel::refreshTree);

            await(() -> child(subItem, added));
            assertSame(rootItem, FxTestSupport.callOnFx(tree::getRoot));
            assertSame(subItem, FxTestSupport.callOnFx(() -> child(rootItem, sub)));
            assertSame(keptItem, FxTestSupport.callOnFx(() -> child(subItem, kept)));
        } finally {
            FxTestSupport.runOnFx(panel::dispose);
        }
    }
}
