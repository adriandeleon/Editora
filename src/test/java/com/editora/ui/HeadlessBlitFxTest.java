package com.editora.ui;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;

import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.scene.paint.Color;
import javafx.scene.robot.Robot;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

import com.editora.testkit.Await;
import com.editora.testkit.HeadlessBlit;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * The test JVMs' agent ({@link HeadlessBlit}) applies, and a frame still lands where JavaFX puts it.
 *
 * <p>Without the agent a painted frame could cost some 60 MB of garbage, and CommandSweepFxTest took from 60 s to
 * 195 s on the same code. A JavaFX update that renames or changes {@code HeadlessWindow.blit} leaves the class
 * alone, and this test fails: check whether JavaFX still copies a pixel at a time, then update or remove the agent.
 */
@Tag("fx")
class HeadlessBlitFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @Test
    void theAgentReplacedTheHeadlessFrameCopy() {
        assumeTrue("on".equals(System.getProperty("editora.testAgent")), "run without the build's test agent");
        assertTrue(
                HeadlessBlit.installed(),
                "HeadlessWindow.blit(Pixels) was not replaced: JavaFX's headless window changed (see HeadlessBlit)");
    }

    @Test
    void aPaintedFrameLandsAtItsWindowsPlaceOnTheScreen() throws Exception {
        assumeTrue(HeadlessBlit.installed(), "the agent is not in this JVM");
        Color fill = Color.rgb(200, 40, 90);
        Stage stage = FxTestSupport.callOnFx(() -> {
            Stage s = new Stage(StageStyle.UNDECORATED);
            s.setScene(new Scene(new Group(new Rectangle(60, 40, fill)), 60, 40, fill));
            s.setX(130);
            s.setY(170);
            s.show();
            return s;
        });
        try {
            long before = HeadlessBlit.frames();
            AtomicReference<Color> inside = new AtomicReference<>();
            AtomicReference<Color> outside = new AtomicReference<>();
            boolean landed = Await.holdsWithin(
                    () -> {
                        try {
                            FxTestSupport.runOnFx(() -> {
                                Robot robot = new Robot();
                                inside.set(robot.getPixelColor(130 + 30, 170 + 20));
                                outside.set(robot.getPixelColor(130 + 30, 170 + 60));
                            });
                        } catch (Exception e) {
                            throw new IllegalStateException(e);
                        }
                        return HeadlessBlit.frames() > before && close(fill, inside.get());
                    },
                    Duration.ofSeconds(10));
            assertTrue(landed, "the window's frame at (160, 190): " + inside.get() + ", expected " + fill);
            assertTrue(!close(fill, outside.get()), "below the window, the frame's colour too: " + outside.get());
        } finally {
            FxTestSupport.runOnFx(stage::close);
        }
    }

    private static boolean close(Color want, Color got) {
        return got != null
                && Math.abs(want.getRed() - got.getRed()) < 0.02
                && Math.abs(want.getGreen() - got.getGreen()) < 0.02
                && Math.abs(want.getBlue() - got.getBlue()) < 0.02;
    }
}
