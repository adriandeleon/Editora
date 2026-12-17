package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import javafx.application.Platform;

import com.editora.editor.EditorBuffer;
import com.editora.perf.AfterFirstPaint;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Two startup rules of a window: the focus it gains by being shown repeats none of the regain work that
 * {@code init} and the restore just did, and the probes a launch holds back run once the first content has
 * painted.
 */
@Tag("fx")
class StartupDeferralFxTest {

    private FxWindowFixture fx;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        AfterFirstPaint.release(); // never leave the process-wide gate held for the next test
        FxTestSupport.runOnFx(StartupFocus::resetStageFocusForTest); // nor this test's focus history
        if (fx != null) {
            fx.dispose();
            fx = null;
        }
    }

    private static Path fileIn(Path dir) throws Exception {
        return Files.writeString(dir.resolve("notes.txt"), "one\ntwo\n");
    }

    /** Polls until the CLI target is loaded into an editable buffer (the load lands off the FX thread). */
    private static void awaitLoaded(MainController controller, Path file) throws Exception {
        Await.until(
                () -> onFx(() -> {
                    EditorBuffer b = (EditorBuffer) FxTestSupport.call(controller, "activeBuffer", new Class<?>[] {});
                    return b != null && file.equals(b.getPath()) && b.isEditable();
                }),
                "the target file to load");
    }

    @Test
    void theFocusGainedByBeingShownIsNotARegain() throws Exception {
        Path dir = Files.createTempDirectory("editora-startup-focus");
        Path file = fileIn(dir);
        fx = FxWindowFixture.create(
                dir, false, false, false, List.of(new MainController.OpenTarget(file, 0, 0)), true, c -> {});
        MainController controller = fx.controller;
        awaitLoaded(controller, file);

        // The external-change check is the first thing a real regain does. It marks the buffer as being verified
        // in the FX turn that starts it, then stats the file off-thread through this hook. Let the check the
        // load's tab switch started come back first, so the marks below are this test's alone.
        FileWorkflowCoordinator workflows = FxTestSupport.field(controller, "fileWorkflows");
        Set<EditorBuffer> verifying = FxTestSupport.field(workflows, "verifyingExternalChange");
        Await.until(() -> onFx(verifying::isEmpty), "the load's own external-change check to come back");
        CountDownLatch statted = new CountDownLatch(1);
        workflows.beforeExternalStatForTest = statted::countDown;

        // As in a full test run: the previous test's window closed and this one took the focus within the
        // transfer window, so the process-wide focus history reads "focus moved between Editora's windows".
        FxTestSupport.runOnFx(() -> {
            StartupFocus.noteStageFocusLost();
            StartupFocus.noteStageFocusGained();
        });

        // As right after show(): the startup focus has not arrived, and no tab switch computed the repo state.
        // Whether the focus started a check is seen in the same FX turn, with no wait: a check marks its buffer.
        boolean started = FxTestSupport.callOnFx(() -> {
            controller.startupFocus.resetForTest();
            controller.onWindowFocusGained();
            return !verifying.isEmpty();
        });
        assertFalse(started, "the show-time focus checks nothing on disk");
        assertFalse(controller.startupFocus.startupFocusPending(), "but it is consumed");
        assertTrue(
                controller.startupFocus.isRepositoryStateComputed(),
                "and it computed the repository state the startup path had not");

        // A real regain: Editora comes back from another program. Said in the process-wide focus history too, or
        // the gain reads as the same one again (the window's real focus never went away in between).
        FxTestSupport.runOnFx(() -> {
            StartupFocus.resetStageFocusForTest();
            controller.onWindowFocusGained();
        });
        assertTrue(statted.await(10, TimeUnit.SECONDS), "the next focus gain re-checks the file on disk");
    }

    @Test
    void heldProbesRunOnceTheFirstContentHasPainted() throws Exception {
        Path dir = Files.createTempDirectory("editora-startup-deferral");
        Path file = fileIn(dir);
        AtomicBoolean probeRan = new AtomicBoolean();
        AtomicBoolean probeOnFx = new AtomicBoolean();
        AfterFirstPaint.hold(); // as App.start does before its first window
        AfterFirstPaint.run(() -> {
            probeOnFx.set(Platform.isFxApplicationThread());
            probeRan.set(true);
        });
        fx = FxWindowFixture.create(
                dir, false, false, false, List.of(new MainController.OpenTarget(file, 0, 0)), true, c -> {});
        assertTrue(AfterFirstPaint.held(), "building the window releases nothing by itself");
        assertFalse(probeRan.get());
        awaitLoaded(fx.controller, file);

        FileWorkflowCoordinator workflows = FxTestSupport.field(fx.controller, "fileWorkflows");
        // The frame after the content landed lets the probes go. The release opens the gate first and runs the
        // held probes after, on the FX thread: wait for the probe itself, not for the gate.
        Await.until(probeRan::get, "the held probe to run once the first content painted");
        assertFalse(AfterFirstPaint.held(), "released after the first content painted");
        assertTrue(workflows.perfPaintTimerStarted, "the content-loaded path armed the first-paint timer");
        assertTrue(probeOnFx.get(), "on the FX thread, where its starters belong");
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
