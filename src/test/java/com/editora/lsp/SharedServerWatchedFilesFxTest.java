package com.editora.lsp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import com.editora.lsp.LspManager.WatchedFile;
import com.editora.lsp.LspManager.WatchedKind;
import org.eclipse.lsp4j.ServerCapabilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Two windows on one Java project share one jdtls, and each watches its root: a change on disk reaches the server
 * once, not once per window, and so does the forced {@code java/projectConfigurationsUpdate} after a pom changes
 * (LSP/DAP review 2026-12-06, S11).
 */
@Tag("fx")
class SharedServerWatchedFilesFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @TempDir
    Path root;

    private LspManager a;
    private LspManager b;
    private List<FakeLanguageServer> fakes;
    private final List<Runnable> scheduled = new CopyOnWriteArrayList<>();

    @BeforeEach
    void setUp() throws Exception {
        a = new LspManager((f, d) -> {}, (t, s) -> {});
        b = new LspManager((f, d) -> {}, (t, s) -> {});
        fakes = LspTestHooks.useFakeSessionsWithRawRequests(a, new ServerCapabilities());
        LspTestHooks.useFakeSessionsWithRawRequests(b, new ServerCapabilities());
        a.shareServersForTest(b); // two windows of one process
        a.setBuildSettleSchedulerForTest((ms, task) -> scheduled.add(task));
        b.setBuildSettleSchedulerForTest((ms, task) -> scheduled.add(task));
        a.configure(true, Map.of("java", "jdtls"));
        b.configure(true, Map.of("java", "jdtls"));
        Files.writeString(root.resolve("pom.xml"), "<project/>");
        Path one = Files.writeString(root.resolve("A.java"), "class A {}\n");
        Path two = Files.writeString(root.resolve("B.java"), "class B {}\n");
        a.openDocument(one, root, "java", "class A {}\n");
        b.openDocument(two, root, "java", "class B {}\n");
        assertEquals(1, fakes.size(), "one jdtls for both windows");
    }

    @AfterEach
    void tearDown() {
        a.shutdownAll();
        b.shutdownAll();
    }

    @Test
    void aChangeBothWindowsHearReachesTheSharedServerOnce() {
        List<WatchedFile> batch = List.of(
                new WatchedFile(root.resolve("pom.xml"), WatchedKind.CHANGED),
                new WatchedFile(root.resolve("C.java"), WatchedKind.CREATED));
        a.notifyWatchedFiles(batch);
        b.notifyWatchedFiles(batch); // window B's own watcher heard the same changes

        FakeLanguageServer jdtls = fakes.get(0);
        assertEquals(1, jdtls.watchedFiles.size(), jdtls.watchedFiles.toString());
        assertEquals(2, jdtls.watchedFiles.get(0).getChanges().size());

        assertEquals(1, scheduled.size(), "one wait for the pom, not one per window");
        scheduled.forEach(Runnable::run);
        long updates = jdtls.rawNotifications.stream()
                .filter(r -> "java/projectConfigurationsUpdate".equals(r.method()))
                .count();
        assertEquals(1, updates);
    }
}
