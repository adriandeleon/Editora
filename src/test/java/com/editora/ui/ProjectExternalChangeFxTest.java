package com.editora.ui;

import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import javafx.animation.Animation;
import javafx.animation.PauseTransition;
import javafx.event.ActionEvent;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Regression for #529: when an external program changes files under the repo while Editora already has focus,
 * the filesystem watcher's coalesced refresh must also fire the {@code onExternalChange} hook (which the window
 * wires to a Git / Commit-stripe / build-marker / diff refresh) — but a change the app made itself (guarded by
 * the self-change window) must not.
 */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@org.junit.jupiter.api.extension.ExtendWith(DisposedPanels.class)
class ProjectExternalChangeFxTest {

    @BeforeAll
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
    }

    /** Fire the watcher's coalesced-refresh handler (the {@code watchDebounce} {@code onFinished}) directly. */
    private static void fireWatchDebounce(ProjectPanel panel) {
        PauseTransition pt = FxTestSupport.field(panel, "watchDebounce");
        pt.getOnFinished().handle(new ActionEvent());
    }

    /** What the watcher records for a file created in {@code file}'s folder. */
    private static void queue(ProjectPanel panel, Path file) {
        ProjectWatchChanges changes = FxTestSupport.field(panel, "watchChanges");
        changes.add(file.getParent(), List.of(new ProjectPanel.FsChange(file, ProjectPanel.FsKind.CREATED)), false);
    }

    @Test
    void anExternalChangeFiresTheHookButASelfChangeDoesNot(@TempDir Path root) throws Exception {
        AtomicInteger fired = new AtomicInteger();
        ProjectPanel panel = FxTestSupport.callOnFx(() -> {
            ProjectPanel p = DisposedPanels.track(new ProjectPanel(x -> {}, (a, b) -> {}, x -> {}, x -> false));
            p.setOnExternalChange(fired::incrementAndGet);
            // The throttle's clock stands still: every flush below is "within two seconds" of the last, however
            // long this machine takes between the steps.
            p.externalThrottleClockForTest = () -> 1_000_000L;
            p.setRoot(root);
            return p;
        });

        // An external filesystem change → the hook fires (Git/Commit/build/diffs re-evaluate).
        FxTestSupport.runOnFx(() -> fireWatchDebounce(panel));
        assertEquals(1, fired.get(), "an external change fires the hook");

        // A change the app just made itself (within the self-change window) must NOT fire the hook: the watcher's
        // event for that path is the app's own echo.
        Path made = root.resolve("made-by-editora.txt");
        FxTestSupport.runOnFx(() -> {
            FxTestSupport.call(panel, "markLocalChange", new Class<?>[] {Collection.class}, List.of(made));
            queue(panel, made);
            fireWatchDebounce(panel);
        });
        assertEquals(1, fired.get(), "a self-change does not fire the hook");

        // ...but an outside change landing in that same window still does — once the throttle
        // that holds back a second external flush within two seconds ends (F2: a build's bursts of created and
        // deleted files no longer run git status four times a second); never dropped.
        // One FX turn: the throttle is a real timer, and it must not end on its own between the checks.
        PauseTransition throttle = FxTestSupport.field(panel, "externalThrottle");
        FxTestSupport.runOnFx(() -> {
            queue(panel, root.resolve("made-by-a-build.txt"));
            fireWatchDebounce(panel);
            assertEquals(1, fired.get(), "held back by the throttle");
            assertEquals(Animation.Status.RUNNING, throttle.getStatus(), "with a flush at the end of the throttle");
            throttle.getOnFinished().handle(new ActionEvent());
        });
        assertEquals(2, fired.get(), "an outside change right after a self-change fires the hook");

        FxTestSupport.runOnFx(panel::dispose);
    }
}
