package com.editora.lsp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import javafx.application.Platform;

import com.editora.testkit.Await;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Agent use counts as activity ({@code docs/ade-lsp-memory-2026-12.md}, "Idle timeout"): a request to a server with no
 * open document starts its idle grace again, from any manager that shares it, and keeps it from the evict-at-once a
 * waiting heavy server asks for. A server is evicted once a whole grace passes with no document and no request. Fake
 * sessions, no real server; the grace is fired by hand ({@link LspManager#fireEvictionsForTest}) instead of waited out.
 */
@Tag("fx")
class LspAgentActivityFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @TempDir
    Path dir;

    /** Every session a fake was attached to (every server that "started"), in order. */
    private final List<LanguageServerSession> started = new CopyOnWriteArrayList<>();

    private final List<FakeLanguageServer> fakes = new CopyOnWriteArrayList<>();
    private final List<LspManager> managers = new ArrayList<>();

    private LspManager manager(LspSlots slots) {
        LspManager m = new LspManager((f, d) -> {}, (type, msg) -> {});
        m.setSessionStarterForTest(session -> {
            started.add(session);
            FakeLanguageServer fake = new FakeLanguageServer();
            fakes.add(fake);
            var caps = new ServerCapabilities();
            caps.setWorkspaceSymbolProvider(Either.forLeft(true));
            session.attachForTest(fake, caps);
        });
        m.setSlotsForTest(slots);
        m.configure(true, Map.of("java", "jdtls"));
        managers.add(m);
        return m;
    }

    private LspManager manager() {
        return manager(LspSlots.unlimited());
    }

    @AfterEach
    void tearDown() {
        managers.forEach(LspManager::close);
    }

    private Path project(String name) throws Exception {
        Path root = Files.createDirectories(dir.resolve(name));
        Files.writeString(root.resolve("pom.xml"), "<project/>");
        Path file = root.resolve("A.java");
        Files.writeString(file, "class A {}\n");
        return file;
    }

    private static <T> T onFx(Supplier<T> task) throws Exception {
        var out = new CompletableFuture<T>();
        Platform.runLater(() -> {
            try {
                out.complete(task.get());
            } catch (RuntimeException | Error e) {
                out.completeExceptionally(e);
            }
        });
        return out.get(10, TimeUnit.SECONDS);
    }

    private static void drainFx() throws Exception {
        var latch = new CountDownLatch(1);
        Platform.runLater(latch::countDown);
        assertTrue(latch.await(10, TimeUnit.SECONDS), "FX queue did not drain");
    }

    private static void awaitFx(BooleanSupplier condition, String what) throws Exception {
        drainFx();
        Await.until(condition, what, Duration.ofSeconds(10));
    }

    /** An agent's question with no document open: {@code workspace/symbol} through {@code m}, as the MCP tool asks. */
    private void askSymbols(LspManager m, Path anchor) throws Exception {
        var answered = new CountDownLatch(1);
        int before = fakes.stream().mapToInt(f -> f.workspaceSymbols.size()).sum();
        onFx(() -> {
            m.workspaceSymbols(anchor, "A", matches -> answered.countDown());
            return null;
        });
        assertTrue(answered.await(10, TimeUnit.SECONDS), "the symbols were not answered");
        assertEquals(
                before + 1,
                fakes.stream().mapToInt(f -> f.workspaceSymbols.size()).sum(),
                "sent to the server");
    }

    /** {@code m} opens {@code file} on its folder's server and closes it again: the server's grace starts. */
    private static void openAndClose(LspManager m, Path file) throws Exception {
        onFx(() -> {
            m.openDocument(file, file.getParent(), "java", "class A {}");
            m.closeDocument(file);
            return null;
        });
    }

    /** Whether {@code m} still holds a server for {@code file}'s folder and has its eviction pending. */
    private static boolean heldAndPending(LspManager m, Path file) {
        return m.hasSessionForTest("java", file.getParent()) && m.evictionPendingForTest("java", file.getParent());
    }

    @Test
    void aRequestWithinTheGraceKeepsAServerWithNoOpenDocument() throws Exception {
        LspManager m = manager();
        Path a = project("a");
        openAndClose(m, a);
        assertTrue(onFx(() -> heldAndPending(m, a)), "no document open: the grace runs");

        askSymbols(m, a); // an agent asks the folder's server

        assertTrue(
                onFx(() -> {
                    m.fireEvictionsForTest(); // the grace that began at the close is over
                    return heldAndPending(m, a);
                }),
                "asked within the grace: kept, and its eviction armed again");
        assertFalse(started.get(0).isDisposed());
    }

    @Test
    void aServerIsEvictedOnceAWholeGracePassesWithNoDocumentAndNoRequest() throws Exception {
        LspManager m = manager(); // the 3-minute grace
        Path a = project("a");
        openAndClose(m, a);
        LanguageServerSession session = started.get(0);
        // asked 200 ms short of a whole grace ago: 200 ms are left, not another 3 minutes
        session.lastRequestAgoForTest(
                LspManager.IDLE_EVICTION_GRACE.minusMillis(200).toNanos());

        assertTrue(
                onFx(() -> {
                    m.fireEvictionsForTest();
                    return heldAndPending(m, a);
                }),
                "the rest of a grace from the request");
        awaitFx(() -> !m.hasSessionForTest("java", a.getParent()), "evicted once the rest of the grace is over");
        assertTrue(session.isDisposed());
    }

    @Test
    void aRequestOlderThanTheGraceDoesNotKeepTheServer() throws Exception {
        LspManager m = manager();
        Path a = project("a");
        openAndClose(m, a);
        LanguageServerSession session = started.get(0);
        session.lastRequestAgoForTest(
                LspManager.IDLE_EVICTION_GRACE.plusSeconds(1).toNanos());

        onFx(() -> {
            m.fireEvictionsForTest();
            return null;
        });

        assertFalse(onFx(() -> m.hasSessionForTest("java", a.getParent())), "idle for a whole grace: evicted");
        assertTrue(session.isDisposed());
    }

    @Test
    void anAgentsRequestOnASharedServerKeepsItForTheWindowToo() throws Exception {
        LspManager window = manager();
        LspManager headless = manager(); // an ADE folder's services
        window.shareServersForTest(headless);
        Path a = project("a");
        Path b = a.getParent().resolve("B.java");
        Files.writeString(b, "class B {}\n");
        openAndClose(window, a);
        openAndClose(headless, b);
        assertEquals(1, started.size(), "one server for the folder");
        assertTrue(onFx(() -> heldAndPending(window, a) && heldAndPending(headless, b)), "both have let it go");

        askSymbols(headless, b); // the agent asks through its folder's manager

        assertTrue(
                onFx(() -> {
                    window.fireEvictionsForTest(); // the window's grace is over first
                    headless.fireEvictionsForTest();
                    return heldAndPending(window, a) && heldAndPending(headless, b);
                }),
                "the agent's request keeps the server, in the window as in the folder's manager");
        assertFalse(started.get(0).isDisposed());
    }

    @Test
    void aWaitingHeavyServerDoesNotStopOneAnAgentAskedWithinTheGrace() throws Exception {
        LspSlots slots = new LspSlots(1, 1, System::nanoTime, (task, delay) -> {});
        LspManager m = manager(slots); // the 3-minute grace
        Path a = project("a");
        Path b = project("b");
        openAndClose(m, a);
        askSymbols(m, a);

        onFx(() -> {
            m.openDocument(b, b.getParent(), "java", "class A {}"); // waits for a's slot
            return null;
        });

        drainFx();
        assertFalse(
                Await.holdsWithin(() -> started.size() > 1, Duration.ofMillis(200)),
                "a was asked within the grace: in use, not stopped for b");
        assertTrue(onFx(() -> m.hasSessionForTest("java", a.getParent())));

        // the request ages past the grace: a is idle, and the next evict-at-once stops it for b
        started.get(0)
                .lastRequestAgoForTest(
                        LspManager.IDLE_EVICTION_GRACE.plusSeconds(1).toNanos());
        onFx(() -> {
            LspManager.evictIdleHeavy(slots);
            return null;
        });
        awaitFx(() -> started.size() == 2, "b's server starts in a's slot");
        assertFalse(onFx(() -> m.hasSessionForTest("java", a.getParent())));
    }
}
