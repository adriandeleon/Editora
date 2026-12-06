package com.editora.lsp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import com.editora.testkit.Await;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * A server's start task that throws before the server is forked must not leave its session cached and never
 * started: the file read as served, every request waited for good, and nothing was said (LSP/DAP review
 * 2026-12-06, M6). The session goes, the start reads as failed, and a later open tries again.
 */
@Tag("fx")
class LspStartTaskFailureFxTest {

    @TempDir
    Path root;

    @Test
    void aStartThatThrowsLeavesNoSessionBehindAndSaysTheStartFailed() throws Exception {
        FxToolkit.registerPrimaryStage();
        LspManager m = new LspManager((f, d) -> {}, (t, msg) -> {});
        List<String> failed = new CopyOnWriteArrayList<>();
        m.setOnStartFailed((serverId, r) -> failed.add(serverId));
        m.setStartProbeForTest(() -> {
            throw new IllegalStateException("discovery blew up");
        });
        m.configure(true, Map.of());
        try {
            Path file = Files.writeString(root.resolve("a.py"), "x = 1\n");
            m.openDocument(file, root, "python", "x = 1\n");

            Await.until(() -> failed.contains("python"), "the failed start is said", Duration.ofSeconds(10));
            Await.until(m::startsIdleForTest, "the start task ended", Duration.ofSeconds(10));
            assertFalse(m.hasSessionForTest("python", root), "no session left cached as starting");
            assertFalse(m.isManaged(file), "the file no longer reads as served");
            assertEquals(List.of("python"), failed);
        } finally {
            m.shutdownAll();
        }
    }
}
