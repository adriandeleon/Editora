package com.editora.ui;

import java.lang.reflect.Method;

import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import com.editora.testkit.Await;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Bringing a window forward for an externally-delivered launch pins it above other windows briefly — and
 * must always let go again.
 *
 * <p>The pin exists because GNOME/Mutter refuses a background application's focus request (it raises
 * {@code _NET_WM_STATE_DEMANDS_ATTENTION} instead, which is the "click to bring it forward" notification),
 * while {@code alwaysOnTop} maps to a window <em>state</em> the compositor does not arbitrate. Whether that
 * actually beats a given compositor's focus-stealing prevention cannot be asserted headlessly — it is a
 * property of the desktop, not of this code.
 *
 * <p>What <em>can</em> be pinned down is the half that would be a worse bug than the one it fixes: a window
 * left permanently above every other application. So this asserts the pin is taken and, without any further
 * help, released again.
 */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ExternalLaunchRaiseFxTest {

    @BeforeAll
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @Test
    void presentingForAnExternalLaunchPinsTheWindowAndThenReleasesIt() throws Exception {
        Stage stage = FxTestSupport.callOnFx(() -> {
            Stage s = new Stage();
            s.setScene(new Scene(new StackPane(), 300, 200));
            s.show();
            return s;
        });
        try {
            assertFalse(FxTestSupport.callOnFx(stage::isAlwaysOnTop), "precondition: not pinned");

            Method present = WindowManager.class.getDeclaredMethod("presentForExternalLaunch", Stage.class);
            present.setAccessible(true);
            // Taken synchronously: the raise has to happen the moment the launch is delivered, not a frame
            // later, or the window sits behind the file manager for exactly as long as it takes to notice. Read in
            // the same FX turn: the 300 ms release timer would otherwise win on a slow machine.
            boolean pinned = FxTestSupport.callOnFx(() -> {
                try {
                    present.invoke(null, stage);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
                return stage.isAlwaysOnTop();
            });
            assertTrue(pinned, "the window should be pinned to raise it");

            EventuallyFx.untilOnFx(
                    "the pin to be released — the window would stay above every other application",
                    Await.DEFAULT_TIMEOUT,
                    () -> !stage.isAlwaysOnTop());
        } finally {
            FxTestSupport.runOnFx(stage::close);
        }
    }
}
