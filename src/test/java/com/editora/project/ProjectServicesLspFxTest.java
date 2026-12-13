package com.editora.project;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import com.editora.git.GitService;
import com.editora.lsp.FakeLanguageServer;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspTestHooks;
import com.editora.testkit.Await;
import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.Range;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ADE M2 step 2: a folder's services hold a headless language-server manager, built only when a tool first asks
 * for it ("LSP starts only when a tool asks"), whose diagnostics land in {@link ProjectDiagnostics}, and which the
 * set's close stops.
 */
@Tag("fx")
class ProjectServicesLspFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @TempDir
    Path root;

    private final List<FakeLanguageServer> servers = new CopyOnWriteArrayList<>();
    private final AtomicInteger built = new AtomicInteger();
    private final List<LspManager> closed = new CopyOnWriteArrayList<>();

    private final HeadlessLsp fake = new HeadlessLsp() {
        @Override
        public LspManager build(Path folder, ProjectDiagnostics diagnostics) {
            built.incrementAndGet();
            LspManager m = new LspManager(diagnostics::accept, (t, msg) -> {});
            servers.addAll(LspTestHooks.useFakeSessions(m));
            m.configure(true, Map.of("go", "gopls"));
            return m;
        }

        @Override
        public void close(LspManager manager) {
            closed.add(manager);
            manager.close();
        }
    };

    @Test
    void theManagerIsBuiltOnFirstAskAndFeedsTheFoldersDiagnostics() throws Exception {
        ProjectServices services = new ProjectServices(root, GitService::new, fake);
        assertNull(services.lspIfBuilt(), "nothing built by a lease");
        assertEquals(0, built.get());

        LspManager lsp = services.lsp();
        assertSame(lsp, services.lsp(), "one manager per set");
        assertEquals(1, built.get());

        Path file = Files.writeString(root.resolve("a.go"), "package main\n");
        long before = services.diagnostics().version();
        onFx(() -> lsp.openDocument(file, root, "go", "package main"));
        Diagnostic d = new Diagnostic(new Range(new Position(0, 0), new Position(0, 1)), "boom");
        LspTestHooks.publishDiagnostics(lsp, file, new PublishDiagnosticsParams(LspTestHooks.uri(file), List.of(d)));
        Await.until(
                () -> services.diagnostics().of(file).size() == 1,
                "the server's diagnostics in the folder's store",
                Duration.ofSeconds(10));
        assertTrue(services.diagnostics().version() > before);
        assertEquals("boom", services.diagnostics().of(file).get(0).message());

        services.close();
        assertEquals(List.of(lsp), closed, "the set's close stops its manager");
        assertTrue(services.diagnostics().all().isEmpty());
        assertThrows(IllegalStateException.class, services::lsp);
    }

    private static void onFx(Runnable r) throws Exception {
        java.util.concurrent.CompletableFuture<Void> done = new java.util.concurrent.CompletableFuture<>();
        javafx.application.Platform.runLater(() -> {
            try {
                r.run();
                done.complete(null);
            } catch (RuntimeException e) {
                done.completeExceptionally(e);
            }
        });
        done.get(10, java.util.concurrent.TimeUnit.SECONDS);
    }

    @Test
    void aSetWithoutLanguageServersRefusesPlainly() {
        ProjectServices services = new ProjectServices(root, GitService::new, null);
        IllegalStateException e = assertThrows(IllegalStateException.class, services::lsp);
        assertTrue(e.getMessage().contains("No language servers"), e.getMessage());
        services.close();
    }
}
