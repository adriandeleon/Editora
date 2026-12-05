package com.editora.ui;

import java.lang.ref.WeakReference;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import javafx.event.Event;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;

import com.editora.command.CommandRegistry;
import com.editora.completion.DictionaryWords;
import com.editora.editor.EditorBuffer;
import com.editora.editor.completion.BufferCompletion;
import com.editora.editor.highlight.HighlightPass;
import com.editora.editor.spell.SpellDictionaries;
import com.editora.testkit.Await;
import com.editora.testkit.HeapPaths;
import org.eclipse.tm4e.core.grammar.IGrammar;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Closing a window must let its {@link MainController} — and with it every buffer, panel and service the
 * window owned — become collectable.
 *
 * <p>Two things used to pin a closed window for the life of the process, each through RichTextFX:
 *
 * <ul>
 *   <li>a read-only console area created with {@code setShowCaret(CaretVisibility.OFF)}: OFF (and ON)
 *       subscribe the caret to a <em>static</em> stream inside {@code CaretNode}, whose observer list then
 *       holds the area, its panel and the window;
 *   <li>an editor area that had focus when the window closed: its caret blink timer is a running JavaFX
 *       animation, which is a GC root, and nothing stopped it because the buffer never disposed its area.
 * </ul>
 *
 * <p>Each retained window cost about 20 MB. In the app that is a leak per closed project window; in the
 * test suite it was enough to exhaust a 4 GB heap. A weak reference keeps both closed (see
 * {@link BufferReleasedOnCloseFxTest} for why a weak reference is the honest measurement).
 */
@Tag("fx")
class WindowReleasedOnCloseFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @Test
    void aClosedWindowIsReleased(@TempDir Path dir) throws Exception {
        assertTrue(collected(openAndClose(dir, false)), "a closed window is still reachable");
    }

    @Test
    void aWindowClosedWhileItsEditorHadFocusIsReleased(@TempDir Path dir) throws Exception {
        assertTrue(
                collected(openAndClose(dir, true)),
                "a window closed while its editor had focus is still reachable (caret blink timer?)");
    }

    /**
     * One of two windows closed — the app keeps running. The WindowManager-wide Settings Sync kept every closed
     * window's Settings listener, and through it the whole window (about 21 MB, with its plugins' panes and
     * command closures), for the life of the process. Disposing the whole fixture, as the
     * tests above do, could not see it: the WindowManager went too.
     */
    @Test
    void oneOfTwoWindowsClosedIsReleasedWhileTheOtherRuns() throws Exception {
        FxWindowFixture fx = FxWindowFixture.create();
        try {
            WeakReference<MainController> closed = openSecondAndClose(fx);
            assertTrue(collected(closed), "the closed window is still reachable from the running one");
            assertTrue(FxTestSupport.callOnFx(
                    () -> FxTestSupport.<Stage>field(fx.controller, "stage").isShowing()));
        } finally {
            fx.dispose();
        }
    }

    /**
     * The Project Map reads the project's imports and metrics on workers of their own ({@link MapFileReader}), started
     * as soon as the Map is given a folder: at once in a project window, and when the Map is first opened in the No
     * Project window. Each worker's thread factory read the thread's name off the reader, so it held the reader; the
     * JDK keeps the factory of a single-thread executor until the executor is collected (its cleaner, which {@code
     * shutdownNow} leaves registered), and the reader holds that executor. Nothing in that ring could be collected,
     * and the reader's file source is the Project panel, which holds the window. Every project window stayed in
     * memory after it was closed, whether or not it had shown the Map.
     */
    @Test
    void aClosedProjectWindowIsReleased(@TempDir Path dir) throws Exception {
        assertTrue(
                collected(openAndClose(dir, false, FxWindowFixture::useProject)),
                "a closed project window is still reachable (a Map reader's worker?)");
    }

    /**
     * A buffer asks for its spell dictionary when it opens, and the first build of a session takes seconds; the
     * buffer's callback waited in a static list until then. A window closed meanwhile stayed in memory through it
     * — on a loaded CI runner past this test's wait, so the first window of a test JVM failed here and passed on
     * the rerun, the dictionary built by then.
     */
    @Test
    void aWindowClosedWhileItsSpellDictionaryBuildsIsReleased(@TempDir Path dir) throws Exception {
        try (SpellDictionaries.BuildHold hold = SpellDictionaries.holdBuildForTest(SpellDictionaries.DEFAULT)) {
            WeakReference<MainController> closed = openAndClose(dir, false);
            assertTrue(hold.waiting() > 0, "the window's buffer is waiting for its dictionary");
            assertTrue(collected(closed), "a window closed while its spell dictionary built is still reachable");
        }
    }

    /**
     * Prose completion asks for the dictionary's word list when a word is typed before it is loaded, and the retry
     * waited in a static list until the load landed: a window closed meanwhile stayed in memory through it.
     */
    @Test
    void aWindowClosedWhileItsCompletionWordsLoadIsReleased(@TempDir Path dir) throws Exception {
        try (DictionaryWords.LoadHold hold = DictionaryWords.holdLoadForTest(SpellDictionaries.DEFAULT)) {
            WeakReference<MainController> closed =
                    openAndClose(dir, false, fx -> completeAWordIn(fx, dir.resolve("notes.txt")));
            assertTrue(hold.waiting() > 0, "the prose buffer is waiting for the word list");
            assertTrue(collected(closed), "a window closed while its completion words loaded is still reachable");
        }
    }

    /**
     * A buffer's highlight pass waits in its grammar's lane, one pass per language at a time, and the waiting pass
     * held the buffer. A window closed while a long file of the same language was being tokenized (another tab's,
     * another window's) stayed in memory until that file was done: on CI, behind the Java files earlier test classes
     * left highlighting, the first project window of this class was still held after its 6 s.
     */
    @Test
    void aWindowClosedWhileItsHighlightWaitsIsReleased(@TempDir Path dir) throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        try {
            WeakReference<MainController> closed =
                    openAndClose(dir, false, fx -> queueAHighlightBehindABusyLane(fx, release));
            assertTrue(collected(closed), "a window closed while its highlight pass waited is still reachable");
        } finally {
            release.countDown();
        }
    }

    /**
     * Holds the Java grammar's lane with a pass that runs until {@code release}, then has the window's Java file
     * dispatch a pass of its own, which waits behind it.
     */
    private static void queueAHighlightBehindABusyLane(FxWindowFixture fx, CountDownLatch release) throws Exception {
        Await.until(
                () -> onFx(() -> FxTestSupport.field(activeBuffer(fx), "grammar") != null),
                "the Java file's grammar to load");
        IGrammar grammar = FxTestSupport.callOnFx(() -> FxTestSupport.field(activeBuffer(fx), "grammar"));
        CountDownLatch started = new CountDownLatch(1);
        HighlightPass.submit(
                task -> Thread.ofPlatform().daemon().name("test-java-lane").start(task), grammar, () -> {
                    started.countDown();
                    try {
                        release.await();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                });
        assertTrue(started.await(30, TimeUnit.SECONDS), "the Java lane is busy");
        boolean dispatched = FxTestSupport.callOnFx(() -> {
            Object highlighter = FxTestSupport.field(activeBuffer(fx), "highlighter");
            int before = FxTestSupport.field(highlighter, "passesInFlight");
            FxTestSupport.call(highlighter, "applyHighlighting", new Class<?>[] {});
            return FxTestSupport.<Integer>field(highlighter, "passesInFlight") == before + 1;
        });
        assertTrue(dispatched, "the file's pass was dispatched, and waits behind the busy lane");
    }

    private static EditorBuffer activeBuffer(FxWindowFixture fx) {
        return (EditorBuffer) FxTestSupport.call(fx.controller, "activeBuffer", new Class<?>[] {});
    }

    /** Opens {@code file}, a prose file ending in a word, and asks for completion at its end. */
    private static void completeAWordIn(FxWindowFixture fx, Path file) throws Exception {
        Files.writeString(file, "qzx");
        FxTestSupport.runOnFx(() -> fx.controller.openAndNavigate(file, 0));
        Await.until(
                () -> onFx(() -> {
                    EditorBuffer b =
                            (EditorBuffer) FxTestSupport.call(fx.controller, "activeBuffer", new Class<?>[] {});
                    return b != null && file.equals(b.getPath()) && !b.isLoading();
                }),
                "notes.txt in front and loaded");
        FxTestSupport.runOnFx(() -> {
            EditorBuffer b = (EditorBuffer) FxTestSupport.call(fx.controller, "activeBuffer", new Class<?>[] {});
            var area = b.getArea();
            area.moveTo(area.getLength());
            BufferCompletion completion = FxTestSupport.field(b, "completionActions");
            completion.updateCompletion(area, true);
        });
    }

    /**
     * A test that never shut its SharedConfig down left its {@code config-writer} thread running, and the thread held
     * the writer (its thread factory captured it), the writer its write-error handler's WindowManager, and that its
     * windows: about 20 MB for the rest of the test JVM, the same ring the Map reader had. In the app the
     * SharedConfig lives as long as the WindowManager, so no window was held this way there; the writer still holds
     * nothing now.
     */
    @Test
    void aWindowIsReleasedEvenWhileItsConfigWriterThreadRuns(@TempDir Path dir) throws Exception {
        Thread[] writer = new Thread[1];
        WeakReference<MainController> closed = openAndClose(dir, false, fx -> {
            fx.keepSharedConfigRunning = true;
            writer[0] = fx.shared.callWithWrites(Thread::currentThread);
        });
        assertTrue(writer[0].getName().startsWith("config-writer"), writer[0].getName());
        assertTrue(writer[0].isAlive(), "the SharedConfig was not shut down: its writer thread runs");
        assertTrue(collected(closed), "a window is still reachable through its running config writer thread");
    }

    @Test
    void aWindowThatShowedTheProjectMapIsReleased(@TempDir Path dir) throws Exception {
        assertTrue(
                collected(openAndClose(dir, false, WindowReleasedOnCloseFxTest::showTheMap)),
                "a window that showed the Project Map is still reachable after it closed");
    }

    private static void showTheMap(FxWindowFixture fx) throws Exception {
        FxTestSupport.runOnFx(() ->
                FxTestSupport.<CommandRegistry>field(fx.controller, "registry").run("project.toggleMapView"));
        FxTestSupport.drainFx();
        boolean showing = FxTestSupport.callOnFx(() ->
                FxTestSupport.<ProjectPanel>field(fx.controller, "projectPanel").isMapShowing());
        assertTrue(showing, "the Map opened, so its readers have a folder and a worker each");
    }

    /**
     * Import Configuration kept its "Restart now" action, which runs a command of the window it was started from, in
     * a static field: the last window to run the command stayed in memory after it was closed.
     */
    @Test
    void aWindowThatRanImportConfigurationIsReleased(@TempDir Path dir) throws Exception {
        ConfigImportFlow.chooser = (owner, start) -> null; // no native chooser here: the import is cancelled at once
        try {
            assertTrue(
                    collected(openAndClose(dir, false, WindowReleasedOnCloseFxTest::importConfiguration)),
                    "the window Import Configuration was last run from is still reachable after it closed");
        } finally {
            ConfigImportFlow.resetSeams();
        }
    }

    private static void importConfiguration(FxWindowFixture fx) throws Exception {
        FxTestSupport.runOnFx(() ->
                FxTestSupport.<CommandRegistry>field(fx.controller, "registry").run("config.import"));
        FxTestSupport.drainFx();
    }

    /** Something done in a window before it closes. */
    private interface Use {
        void in(FxWindowFixture fx) throws Exception;
    }

    private static WeakReference<MainController> openSecondAndClose(FxWindowFixture fx) throws Exception {
        MainController second = FxTestSupport.callOnFx(() -> fx.windowManager.buildWindowForTest());
        FxTestSupport.runOnFx(() -> {
            Stage stage = FxTestSupport.field(second, "stage");
            Event.fireEvent(stage, new WindowEvent(stage, WindowEvent.WINDOW_CLOSE_REQUEST));
            stage.hide();
        });
        FxTestSupport.drainFx();
        return new WeakReference<>(second);
    }

    /**
     * Builds a window, opens a file in it, optionally gives the editor real focus, and disposes the window.
     * The controller is only ever referenced inside this call: a live local slot on the test's own frame
     * would itself root it and make the assertion meaningless.
     */
    private static WeakReference<MainController> openAndClose(Path dir, boolean focusEditor) throws Exception {
        return openAndClose(dir, focusEditor, fx -> {});
    }

    /** As above, and {@code use} the window once its file is open. */
    private static WeakReference<MainController> openAndClose(Path dir, boolean focusEditor, Use use) throws Exception {
        Path file = Files.writeString(dir.resolve("A.java"), "class A {\n    void m() {}\n}\n");
        FxWindowFixture fx = FxWindowFixture.create();
        try {
            FxTestSupport.runOnFx(() -> fx.controller.openAndNavigate(file, 0));
            awaitBuffer(fx.controller);
            if (focusEditor) {
                boolean focused = FxTestSupport.callOnFx(() -> {
                    Stage stage = FxTestSupport.field(fx.controller, "stage");
                    stage.requestFocus();
                    EditorBuffer buffer =
                            (EditorBuffer) FxTestSupport.call(fx.controller, "activeBuffer", new Class<?>[] {});
                    buffer.getArea().requestFocus();
                    return buffer.getArea().isFocused();
                });
                assertTrue(focused, "the editor area took focus, so its caret blink timer is running");
                FxTestSupport.drainFx();
            }
            use.in(fx);
            return new WeakReference<>(fx.controller);
        } finally {
            fx.dispose();
        }
    }

    private static void awaitBuffer(MainController controller) throws Exception {
        // the file loads off the FX thread; this waits for that hand-back, however long a loaded machine takes
        Await.until(
                () -> onFx(() ->
                        FxTestSupport.call(controller, "activeBuffer", new Class<?>[] {}) instanceof EditorBuffer b
                                && !b.isLoading()),
                "the window's file to load");
    }

    /** How many failures here may still print what held their window: each is a heap dump, read in a JVM of its own. */
    private static int explanationsLeft = 3;

    /** Waits, with GC pressure, for the referent to be cleared. Generous: this is a liveness assertion. */
    private static boolean collected(WeakReference<?> ref) throws Exception {
        // A collection after each FX pulse (the drain first: a pending event can hold the last edge).
        boolean cleared = Await.holdsWithin(
                () -> {
                    FxTestSupport.runOnFxUnchecked(() -> {});
                    System.gc();
                    return ref.get() == null;
                },
                Duration.ofSeconds(6));
        if (!cleared && explanationsLeft-- > 0) {
            // On CI these failed for the first half minute of a class and then passed: the GitHub availability probe,
            // still running gh, held the closed window through its console sink (GitHubServiceShutdownTest). Should
            // something else hold one, the reference chain from a GC root names it: to this window, not to the first
            // MainController the walk meets, which may be another test's.
            System.err.println("WindowReleasedOnCloseFxTest: a closed window is still reachable. "
                    + HeapPaths.explainReferent(ref));
        }
        return cleared;
    }

    /** {@code probe}'s answer, read on the FX thread, for a condition {@link Await} checks. */
    private static <T> T onFx(Callable<T> probe) {
        try {
            return FxTestSupport.callOnFx(probe);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
