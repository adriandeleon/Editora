package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import javafx.scene.control.TextField;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("fx")
@org.junit.jupiter.api.extension.ExtendWith(DisposedPanels.class)
class ProjectPanelDirectoryLoadingFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @Test
    void blockedDirectoryReadDoesNotBlockFxAndCannotOverwriteANewerRoot(@TempDir Path dir) throws Exception {
        Path oldRoot = Files.createDirectory(dir.resolve("old"));
        Files.writeString(oldRoot.resolve("old.txt"), "old");
        Path newRoot = Files.createDirectory(dir.resolve("new"));
        Files.writeString(newRoot.resolve("new.txt"), "new");

        ProjectPanel panel = FxTestSupport.callOnFx(
                () -> DisposedPanels.track(new ProjectPanel(p -> {}, (a, b) -> {}, p -> {}, p -> false)));
        CountDownLatch readStarted = new CountDownLatch(1);
        CountDownLatch releaseRead = new CountDownLatch(1);
        AtomicBoolean first = new AtomicBoolean(true);
        AtomicBoolean readHeld = new AtomicBoolean();
        panel.beforeDirectoryListForTest = () -> {
            if (first.compareAndSet(true, false)) {
                readHeld.set(true);
                readStarted.countDown();
                try {
                    releaseRead.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    readHeld.set(false);
                }
            }
        };

        try {
            FxTestSupport.runOnFx(() -> panel.setRoot(oldRoot));
            assertTrue(readStarted.await(5, TimeUnit.SECONDS));

            // The witness is the read still held when the FX thread answers, not how fast it answers: a read on
            // the FX thread could only let it answer once the read was over.
            AtomicBoolean answeredWhileHeld = new AtomicBoolean();
            FxTestSupport.runOnFx(() -> answeredWhileHeld.set(readHeld.get()));
            assertTrue(answeredWhileHeld.get(), "directory I/O must not block the FX thread");
            FxTestSupport.runOnFx(() -> panel.setRoot(newRoot));
            releaseRead.countDown();

            TreeView<Path> tree = FxTestSupport.field(panel, "tree");
            PulseChecks.untilOnFx(
                    () -> tree.getRoot().getChildren().stream()
                            .anyMatch(item -> item.getValue().equals(newRoot.resolve("new.txt"))),
                    "the new root's listing");
            assertEquals(newRoot, FxTestSupport.callOnFx(() -> tree.getRoot().getValue()));
            assertEquals(
                    List.of(newRoot.resolve("new.txt")),
                    FxTestSupport.callOnFx(() -> tree.getRoot().getChildren().stream()
                            .map(i -> i.getValue())
                            .toList()));
        } finally {
            releaseRead.countDown();
            FxTestSupport.runOnFx(panel::dispose);
        }
    }

    @Test
    void asynchronousRefreshRestoresExpandedFoldersAndSelection(@TempDir Path root) throws Exception {
        Path sub = Files.createDirectory(root.resolve("sub"));
        Path file = Files.writeString(sub.resolve("file.txt"), "text");
        ProjectPanel panel = FxTestSupport.callOnFx(
                () -> DisposedPanels.track(new ProjectPanel(p -> {}, (a, b) -> {}, p -> {}, p -> false)));
        try {
            FxTestSupport.runOnFx(() -> panel.setRoot(root));
            TreeView<Path> tree = FxTestSupport.field(panel, "tree");
            TreeItem<Path> subItem = awaitChild(tree.getRoot(), sub);
            FxTestSupport.runOnFx(() -> subItem.setExpanded(true));
            TreeItem<Path> fileItem = awaitChild(subItem, file);
            FxTestSupport.runOnFx(() -> tree.getSelectionModel().select(fileItem));

            FxTestSupport.runOnFx(panel::refreshTree);

            PulseChecks.untilOnFx(() -> selected(tree, file), "the selection restored");
            assertEquals(
                    file,
                    FxTestSupport.callOnFx(
                            () -> tree.getSelectionModel().getSelectedItem().getValue()));
            TreeItem<Path> refreshedSub = awaitChild(tree.getRoot(), sub);
            assertTrue(FxTestSupport.callOnFx(refreshedSub::isExpanded));
        } finally {
            FxTestSupport.runOnFx(panel::dispose);
        }
    }

    @Test
    void revealContinuesAcrossAsynchronouslyLoadedDirectories(@TempDir Path root) throws Exception {
        Path sub = Files.createDirectory(root.resolve("sub"));
        Path nested = Files.createDirectory(sub.resolve("nested"));
        Path file = Files.writeString(nested.resolve("file.txt"), "text");
        ProjectPanel panel = FxTestSupport.callOnFx(
                () -> DisposedPanels.track(new ProjectPanel(p -> {}, (a, b) -> {}, p -> {}, p -> false)));
        try {
            FxTestSupport.runOnFx(() -> {
                panel.setRoot(root);
                panel.revealPath(file);
            });
            TreeView<Path> tree = FxTestSupport.field(panel, "tree");
            PulseChecks.untilOnFx(() -> selected(tree, file), "the selection restored");
            assertEquals(
                    file,
                    FxTestSupport.callOnFx(
                            () -> tree.getSelectionModel().getSelectedItem().getValue()));
        } finally {
            FxTestSupport.runOnFx(panel::dispose);
        }
    }

    /**
     * A panel is disposed with its window, but the tree can still be laid out once more as that window closes
     * (or a filter's debounce can still fire): a folder asked for its children then, and a filtered rebuild,
     * submitted to executors that dispose had shut down and threw RejectedExecutionException on the FX thread,
     * where it failed whichever test happened to be running next.
     */
    @Test
    void foldersAndFiltersReachedAfterDisposeAreLeftAloneInsteadOfThrowing(@TempDir Path dir) throws Exception {
        Path folder = Files.createDirectory(dir.resolve("folder"));
        Files.writeString(folder.resolve("inner.txt"), "inner");
        ProjectPanel panel = FxTestSupport.callOnFx(
                () -> DisposedPanels.track(new ProjectPanel(p -> {}, (a, b) -> {}, p -> {}, p -> false)));
        FxTestSupport.runOnFx(() -> panel.setRoot(dir));
        TreeView<Path> tree = FxTestSupport.field(panel, "tree");
        TreeItem<Path> unloaded = awaitChild(FxTestSupport.callOnFx(tree::getRoot), folder);

        FxTestSupport.runOnFx(panel::dispose);
        FxTestSupport.runOnFx(() -> {
            unloaded.getChildren(); // the first ask is what lists a folder
            unloaded.setExpanded(true);
            TextField filter = FxTestSupport.field(panel, "filterField");
            filter.setText("inner");
            FxTestSupport.invoke(panel, "rebuildBody");
        });
        assertTrue(FxTestSupport.callOnFx(() -> unloaded.getChildren().isEmpty()), "nothing is listed any more");
    }

    /** Whether {@code file} is the tree's selection. FX thread. */
    private static boolean selected(TreeView<Path> tree, Path file) {
        TreeItem<Path> item = tree.getSelectionModel().getSelectedItem();
        return item != null && file.equals(item.getValue());
    }

    private static TreeItem<Path> awaitChild(TreeItem<Path> parent, Path path) throws Exception {
        List<TreeItem<Path>> match = new ArrayList<>(Collections.singletonList(null));
        PulseChecks.untilOnFx(
                () -> {
                    match.set(
                            0,
                            parent.getChildren().stream()
                                    .filter(item -> path.equals(item.getValue()))
                                    .findFirst()
                                    .orElse(null));
                    return match.get(0) != null;
                },
                "child did not load: " + path);
        return match.get(0);
    }
}
