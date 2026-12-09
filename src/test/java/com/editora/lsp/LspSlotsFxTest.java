package com.editora.lsp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import javafx.application.Platform;

import com.editora.i18n.Messages;
import com.editora.testkit.Await;
import org.eclipse.lsp4j.ServerCapabilities;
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
 * The heavy-server caps as the managers apply them ({@link LspSlots}, ADE, {@code docs/ade-lsp-memory-2026-12.md}):
 * a jdtls over the cap is made but not started, its status bar says it waits, and it starts when a slot frees — by
 * shutdown, by idle eviction, or at once when an idle server holds the slot. Fake sessions, no jdtls.
 */
@Tag("fx")
class LspSlotsFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @TempDir
    Path dir;

    /** Every session a fake was attached to (that is, every server that "started"), in order. */
    private final List<LanguageServerSession> started = new CopyOnWriteArrayList<>();

    private final List<String> statuses = new CopyOnWriteArrayList<>();
    private final List<LspManager> managers = new ArrayList<>();

    /** Time that moves only when the test says so, for the index quiet. */
    private long now;

    private final List<Runnable> scheduled = new CopyOnWriteArrayList<>();

    private LspSlots slots(int live, int index) {
        return new LspSlots(live, index, () -> now, (task, delay) -> scheduled.add(task));
    }

    private LspManager manager(LspSlots slots) {
        LspManager m = new LspManager((f, d) -> {}, (type, msg) -> statuses.add(type + ":" + msg));
        m.setSessionStarterForTest(session -> {
            started.add(session);
            session.attachForTest(new FakeLanguageServer(), new ServerCapabilities());
        });
        m.setSlotsForTest(slots);
        m.configure(true, Map.of("java", "jdtls"));
        managers.add(m);
        return m;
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

    private static void drainFx() throws Exception {
        var latch = new CountDownLatch(1);
        Platform.runLater(latch::countDown);
        assertTrue(latch.await(10, TimeUnit.SECONDS), "FX queue did not drain");
    }

    private static void awaitFx(BooleanSupplier condition, String what) throws Exception {
        drainFx();
        Await.until(condition, what, Duration.ofSeconds(10));
    }

    private static boolean startedFor(List<LanguageServerSession> sessions, Path file) {
        return sessions.stream().anyMatch(s -> s.root().equals(file.getParent()));
    }

    /** jdtls says its project is imported: its own ready, which ends its handshake-to-import phase. */
    private static void sayReady(LanguageServerSession session) {
        var status = new LanguageServerSession.LanguageStatus();
        status.type = "ServiceReady";
        status.message = "ServiceReady";
        session.languageStatus(status);
    }

    @Test
    void aJdtlsOverTheCapWaitsSaysSoAndStartsWhenTheFirstShutsDown() throws Exception {
        LspSlots slots = slots(1, 1);
        LspManager first = manager(slots);
        LspManager second = manager(slots);
        Path a = project("a");
        Path b = project("b");

        first.openDocument(a, a.getParent(), "java", "class A {}");
        second.openDocument(b, b.getParent(), "java", "class A {}");

        assertEquals(1, started.size(), "one heavy slot: the second jdtls is made but not started");
        assertTrue(second.hasSession("java", b.getParent()), "made: its documents queue on it");
        assertTrue(second.isManaged(b));
        String waiting = Messages.tr("lsp.status.waitingForSlot", "Java", 1, 1);
        awaitFx(() -> statuses.contains(LspManager.SLOT_WAIT_STATUS + ":" + waiting), "the waiting line: " + statuses);
        assertTrue(waiting.contains("Java") && waiting.contains("waiting for a free slot"), waiting);

        first.shutdownAll(); // the window closes: its jdtls ends and its slot goes to the head of the line

        assertEquals(2, started.size(), "the waiting jdtls starts once the slot is free");
        assertTrue(startedFor(started.subList(1, 2), b));
        assertEquals(1, slots.live());
    }

    @Test
    void aServerSharedBetweenTwoManagersHoldsOneSlot() throws Exception {
        LspSlots slots = slots(1, 1);
        LspManager window = manager(slots);
        LspManager headless = manager(slots);
        window.shareServersForTest(headless); // one process, as a window and an ADE folder's services share it
        Path a = project("a");
        Path other = a.getParent().resolve("B.java");
        Files.writeString(other, "class B {}\n");

        window.openDocument(a, a.getParent(), "java", "class A {}");
        headless.openDocument(other, a.getParent(), "java", "class B {}");

        assertEquals(1, started.size(), "one jdtls for the folder");
        assertEquals(1, slots.live(), "joining a running server takes no second slot");
        assertEquals(List.of(), slots.queued());
        assertTrue(headless.isManaged(other));
    }

    @Test
    void atMostTheColdIndexCapIndexAtOnceTheNextStartsAfterTheFirstIsReady() throws Exception {
        LspSlots slots = slots(3, 1);
        LspManager m = manager(slots);
        Path a = project("a");
        Path b = project("b");

        m.openDocument(a, a.getParent(), "java", "class A {}");
        m.openDocument(b, b.getParent(), "java", "class A {}");

        assertEquals(1, started.size(), "a second cold index waits although a slot is free");
        String waiting = Messages.tr("lsp.status.waitingForIndex", "Java");
        awaitFx(() -> statuses.contains(LspManager.SLOT_WAIT_STATUS + ":" + waiting), "the index wait: " + statuses);

        LanguageServerSession first = started.get(0);
        sayReady(first); // imported; nothing open: quiet from here
        now += LspSlots.INDEX_QUIET.toNanos();
        List.copyOf(scheduled).forEach(Runnable::run);

        assertEquals(2, started.size(), "the first index is done: the second starts");
        assertTrue(startedFor(started.subList(1, 2), b));
        assertEquals(2, slots.live());
        assertEquals(1, slots.indexing());
    }

    @Test
    void idleEvictionFreesTheSlotForTheHeadOfTheLine() throws Exception {
        LspSlots slots = slots(1, 1);
        LspManager m = manager(slots);
        m.setIdleEvictionGraceForTest(Duration.ofMillis(50));
        Path a = project("a");
        Path b = project("b");
        Path c = project("c");

        m.openDocument(a, a.getParent(), "java", "class A {}");
        m.openDocument(b, b.getParent(), "java", "class A {}");
        m.openDocument(c, c.getParent(), "java", "class A {}");
        assertEquals(1, started.size());
        assertEquals(2, slots.queued().size());

        m.closeDocument(a); // a's server goes idle; the grace runs out

        awaitFx(() -> started.size() == 2, "b's jdtls to start once a's is evicted");
        assertTrue(startedFor(started.subList(1, 2), b), "the head of the line, not c");
        assertFalse(m.hasSessionForTest("java", a.getParent()));
        assertEquals(1, slots.queued().size());
    }

    @Test
    void anIdleServerIsStoppedAtOnceWhenAnotherWaitsForItsSlot() throws Exception {
        LspSlots slots = slots(1, 1);
        LspManager m = manager(slots); // the 3-minute grace: only "at once" can free the slot within the test
        Path a = project("a");
        Path b = project("b");

        m.openDocument(a, a.getParent(), "java", "class A {}");
        m.closeDocument(a);
        assertTrue(m.evictionPendingForTest("java", a.getParent()), "a's server is idle, its eviction pending");

        m.openDocument(b, b.getParent(), "java", "class A {}");

        awaitFx(() -> started.size() == 2, "b's jdtls to start in a's slot, without waiting out the grace");
        assertFalse(m.hasSessionForTest("java", a.getParent()), "the idle server went");
    }

    @Test
    void aServerWithOpenDocumentsIsNotStoppedForAWaiter() throws Exception {
        LspSlots slots = slots(1, 1);
        LspManager m = manager(slots);
        Path a = project("a");
        Path b = project("b");

        m.openDocument(a, a.getParent(), "java", "class A {}");
        m.openDocument(b, b.getParent(), "java", "class A {}");

        drainFx();
        assertFalse(Await.holdsWithin(() -> started.size() > 1, Duration.ofMillis(200)), "a is in use: b waits");
        assertTrue(m.hasSessionForTest("java", a.getParent()));
    }

    /** A Python project of {@code files} modules, with one of them open; returns that one. */
    private Path pythonProject(String name, int files) throws Exception {
        Path root = Files.createDirectories(dir.resolve(name));
        Files.writeString(root.resolve("pyproject.toml"), "[project]\nname = \"" + name + "\"\n");
        for (int i = 1; i < files; i++) {
            Files.writeString(root.resolve("m" + i + ".py"), "x = " + i + "\n");
        }
        return Files.writeString(root.resolve("main.py"), "x = 0\n");
    }

    private LspManager pythonManager(LspSlots slots) {
        LspManager m = manager(slots);
        m.configure(true, Map.of("java", "jdtls", "python", "pyright-langserver --stdio"));
        m.setLargePythonFilesForTest(3);
        return m;
    }

    @Test
    void aPyrightOnALargeProjectWaitsForASlotAndSaysPython() throws Exception {
        LspSlots slots = slots(1, 1);
        LspManager first = pythonManager(slots);
        LspManager second = pythonManager(slots);
        Path a = project("a");
        first.openDocument(a, a.getParent(), "java", "class A {}");

        Path small = pythonProject("small", 2);
        second.openDocument(small, small.getParent(), "python", "x = 0\n");
        assertEquals(2, started.size(), "a small project's pyright never waits");

        Path large = pythonProject("large", 3);
        second.openDocument(large, large.getParent(), "python", "x = 0\n");
        assertEquals(2, started.size(), "a large project's pyright waits for the jdtls's slot");
        String waiting = Messages.tr("lsp.status.waitingForSlot", "Python", 1, 1);
        awaitFx(() -> statuses.contains(LspManager.SLOT_WAIT_STATUS + ":" + waiting), "the waiting line: " + statuses);

        first.shutdownAll();

        assertEquals(3, started.size(), "it starts once the slot is free");
        assertTrue(startedFor(started.subList(2, 3), large));
        assertEquals(1, slots.live());
    }

    @Test
    void aPyrightOnALargeProjectTakesNoIndexPermit() throws Exception {
        LspSlots slots = slots(2, 1);
        LspManager m = pythonManager(slots);
        Path a = project("a");
        m.openDocument(a, a.getParent(), "java", "class A {}");
        assertEquals(1, slots.indexing(), "the jdtls indexes from cold");

        Path large = pythonProject("large", 3);
        m.openDocument(large, large.getParent(), "python", "x = 0\n");

        assertEquals(2, started.size(), "pyright has no index to queue behind another project's");
        assertEquals(2, slots.live());
        assertEquals(1, slots.indexing());
    }

    @Test
    void lightServersNeverWait() throws Exception {
        LspSlots slots = slots(1, 1);
        LspManager m = manager(slots);
        m.configure(true, Map.of("java", "jdtls", "python", "pyright-langserver --stdio"));
        Path a = project("a");
        m.openDocument(a, a.getParent(), "java", "class A {}");
        for (String name : List.of("p", "q", "r")) {
            Path root = Files.createDirectories(dir.resolve(name));
            Path py = Files.writeString(root.resolve("m.py"), "x = 1\n");
            m.openDocument(py, root, "python", "x = 1\n");
        }
        assertEquals(4, started.size(), "pyright on a small project stays outside the heavy cap");
        assertEquals(1, slots.live());
    }
}
