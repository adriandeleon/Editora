package com.editora.lsp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A server's availability probe is cached; one of a command (or an install state) that has changed since it started
 * must not fill the cache (LSP/DAP review 2026-12-06, L5).
 */
@Tag("fx")
class LspDetectionCacheFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @TempDir
    Path dir;

    private LspManager manager;

    @BeforeEach
    void setUp() {
        manager = new LspManager((f, d) -> {}, (t, m) -> {});
    }

    @AfterEach
    void tearDown() {
        manager.close();
    }

    private Path executable() throws Exception {
        Path exe = Files.writeString(dir.resolve("pyright-langserver"), "#!/bin/sh\n");
        assertTrue(exe.toFile().setExecutable(true));
        return exe;
    }

    private boolean detect() throws Exception {
        var answer = new CompletableFuture<Boolean>();
        manager.detect("python", answer::complete);
        return answer.get(10, TimeUnit.SECONDS);
    }

    @Test
    void aProbeOfTheOldCommandDoesNotRefillTheCacheAfterTheCommandChanged() throws Exception {
        manager.configure(true, Map.of("python", executable().toString()));
        var held = new CountDownLatch(1);
        var probing = new CountDownLatch(1);
        manager.setDetectProbeForTest(() -> {
            probing.countDown();
            await(held);
        });
        var oldAnswer = new CompletableFuture<Boolean>();
        manager.detect("python", oldAnswer::complete); // the old command exists: found, then held before it is cached
        assertTrue(probing.await(10, TimeUnit.SECONDS));

        manager.configure(true, Map.of("python", dir.resolve("missing").toString()));
        held.countDown();
        assertTrue(oldAnswer.get(10, TimeUnit.SECONDS), "the old command's own answer");
        manager.setDetectProbeForTest(null);

        assertFalse(detect(), "the new command is probed, not answered from the old one's result");
    }

    @Test
    void aProbeStartedBeforeAnInstallDoesNotRefillTheCacheAfterIt() throws Exception {
        Path exe = dir.resolve("pyright-langserver");
        manager.configure(true, Map.of("python", exe.toString()));
        var held = new CountDownLatch(1);
        var probing = new CountDownLatch(1);
        manager.setDetectProbeForTest(() -> {
            probing.countDown();
            await(held);
        });
        var before = new CompletableFuture<Boolean>();
        manager.detect("python", before::complete); // not installed yet: not found, then held before it is cached
        assertTrue(probing.await(10, TimeUnit.SECONDS));

        executable(); // the install lands, and says so
        manager.invalidateDetection();
        held.countDown();
        Await.until(before::isDone, "the earlier probe answered", Duration.ofSeconds(10));
        manager.setDetectProbeForTest(null);

        assertTrue(detect(), "probed again: the install is seen");
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
