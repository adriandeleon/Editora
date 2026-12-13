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
    void aSharedJdtlsStillWaitingForASlotStartsForTheOtherWindowAfterTheWindowThatMadeItCloses() throws Exception {
        LspSlots slots = slots(1, 1);
        LspManager holder = manager(slots);
        LspManager maker = manager(slots);
        LspManager other = manager(slots);
        maker.shareServersForTest(other); // two windows on one folder share its jdtls
        Path x = project("x");
        Path p = project("p");
        Path second = p.getParent().resolve("B.java");
        Files.writeString(second, "class B {}\n");
        // As LspCoordinator.sharedServerEnded does: the window reopens its documents on a server of its own.
        other.setOnSharedServerEnded((serverId, root) -> other.openDocument(second, root, "java", "class B {}"));

        holder.openDocument(x, x.getParent(), "java", "class A {}"); // takes the one slot
        maker.openDocument(p, p.getParent(), "java", "class A {}"); // p's jdtls waits in line
        other.openDocument(second, p.getParent(), "java", "class B {}"); // joins it, still waiting
        assertEquals(1, started.size());
        assertEquals(1, slots.queued().size());

        maker.close(); // the window that made p's jdtls goes before it ever started
        holder.shutdownAll(); // the slot frees

        awaitFx(
                () -> started.stream().anyMatch(s -> s.root().equals(p.getParent())),
                "p's jdtls to start for the window still showing B.java");
        assertTrue(other.isManaged(second));
        assertEquals(1, slots.live());
        assertEquals(List.of(), slots.queued());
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

    private LspManager typeScriptManager(LspSlots slots, int maxMemory) {
        LspManager m = manager(slots);
        m.configure(true, Map.of("java", "jdtls", "typescript", "typescript-language-server --stdio"));
        m.setTypeScriptStart(false, "", maxMemory);
        return m;
    }

    private Path typeScriptProject(String name) throws Exception {
        return typeScriptProject(name, 1);
    }

    /** A TypeScript project of {@code files} modules, with one of them open; returns that one. */
    private Path typeScriptProject(String name, int files) throws Exception {
        Path root = Files.createDirectories(dir.resolve(name));
        Files.writeString(root.resolve("package.json"), "{}");
        for (int i = 1; i < files; i++) {
            Files.writeString(root.resolve("m" + i + ".ts"), "export const x" + i + " = " + i + ";\n");
        }
        return Files.writeString(root.resolve("main.ts"), "export const x = 1;\n");
    }

    /**
     * A heap raised for one large project applies to every project, but a small program never fills it (1.15 GB on
     * Playwright's 1,422 files): its tsserver stays outside the cap, as on Node's default heap.
     */
    @Test
    void aTsserverWithARaisedHeapOnASmallProjectNeverWaits() throws Exception {
        LspSlots slots = new LspSlots(3, 1, 3 * 2048, () -> now, (task, delay) -> scheduled.add(task));
        LspManager m = typeScriptManager(slots, 8192); // on a large project: all three slots
        Path a = project("a");
        m.openDocument(a, a.getParent(), "java", "class A {}");

        Path ts = typeScriptProject("small", 2);
        m.openDocument(ts, ts.getParent(), "typescript", "export const x = 1;\n");

        assertEquals(2, started.size(), "a small project's tsserver does not wait for the jdtls's slot");
        assertEquals(1, slots.live(), "and takes none");
    }

    @Test
    void aTsserverOnNodesDefaultHeapNeverWaits() throws Exception {
        LspSlots slots = slots(1, 1);
        LspManager m = typeScriptManager(slots, 0);
        Path a = project("a");
        m.openDocument(a, a.getParent(), "java", "class A {}");
        for (String name : List.of("p", "q")) {
            Path ts = typeScriptProject(name);
            m.openDocument(ts, ts.getParent(), "typescript", "export const x = 1;\n");
        }
        assertEquals(3, started.size(), "tsserver on Node's 4 GB stays outside the heavy cap");
        assertEquals(1, slots.live());
    }

    @Test
    void aTsserverWithARaisedHeapTakesItsHeapsShareOfTheSlotsAndSaysTypeScript() throws Exception {
        LspSlots slots = new LspSlots(3, 1, 3 * 2048, () -> now, (task, delay) -> scheduled.add(task));
        LspManager m = typeScriptManager(slots, 8192); // 8 GiB of a 6 GiB budget: all three slots
        m.setLargeTypeScriptFilesForTest(3);
        Path a = project("a");
        m.openDocument(a, a.getParent(), "java", "class A {}");

        Path ts = typeScriptProject("web", 3);
        m.openDocument(ts, ts.getParent(), "typescript", "export const x = 1;\n");
        assertEquals(1, started.size(), "the raised tsserver needs every slot, and a jdtls holds one");
        String waiting = Messages.tr("lsp.status.waitingForSlot", "TypeScript", 1, 3);
        awaitFx(() -> statuses.contains(LspManager.SLOT_WAIT_STATUS + ":" + waiting), "the waiting line: " + statuses);

        m.closeDocument(a); // idle: stopped at once for the waiter

        awaitFx(() -> started.size() == 2, "the tsserver starts once the jdtls has gone");
        assertTrue(startedFor(started.subList(1, 2), ts));
        assertEquals(3, slots.live(), "it holds all three slots");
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
