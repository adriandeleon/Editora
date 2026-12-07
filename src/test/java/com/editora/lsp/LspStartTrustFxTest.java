package com.editora.lsp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import com.editora.testkit.Await;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A folder's trust is recorded on its server's session when the start begins, not late on the start thread: a grant
 * made while jdtls was still starting found the default "started trusted" and left it running with its build's
 * imports off (LSP/DAP review 2026-12-06, L9).
 */
@Tag("fx")
class LspStartTrustFxTest {

    @TempDir
    Path root;

    @Test
    void trustGrantedWhileTheJavaServerStartsRestartsIt() throws Exception {
        FxToolkit.registerPrimaryStage();
        LspManager m = new LspManager((f, d) -> {}, (t, msg) -> {});
        var trusted = new AtomicBoolean();
        m.setFolderTrust(folder -> trusted.get());
        var starting = new CountDownLatch(1);
        var mayGoOn = new CountDownLatch(1);
        m.setStartProbeForTest(() -> {
            starting.countDown();
            try {
                mayGoOn.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        m.configure(true, Map.of("java", root.resolve("no-such-jdtls").toString()));
        try {
            Files.writeString(root.resolve("pom.xml"), "<project/>");
            Path file = Files.writeString(root.resolve("A.java"), "class A {}\n");
            m.openDocument(file, root, "java", "class A {}\n");
            assertTrue(starting.await(10, TimeUnit.SECONDS), "the start is under way");

            trusted.set(true); // the user trusts the folder while jdtls is still starting
            assertTrue(m.restartForTrust(), "the server that started untrusted is restarted");
            assertFalse(m.hasSessionForTest("java", root), "stopped, so its files open again on a trusted start");
        } finally {
            mayGoOn.countDown();
            Await.until(m::startsIdleForTest, "the start task ended", Duration.ofSeconds(10));
            m.shutdownAll();
        }
    }
}
