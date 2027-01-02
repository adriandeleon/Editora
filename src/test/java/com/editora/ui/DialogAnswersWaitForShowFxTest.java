package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.stream.Stream;

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.stage.Window;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * A test that answers a dialog from a frame does not answer it while it is still being shown. macOS and Windows
 * repaint inside a resize, so a frame can run within {@code show()}; a dialog closed there leaves {@code showAndWait}
 * waiting for good ({@link FxDialogs#afterThisFrame}). {@code CloseCoordinatorFxTest} hung that way on every macOS run.
 */
@Tag("fx")
class DialogAnswersWaitForShowFxTest {

    private static final String HEADER = "Answered while it is being shown?";

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    /** Shows an alert and runs a frame inside its {@code show()}, as a live resize does; its answer. */
    private static ButtonType askWithAFrameInsideShow() {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setHeaderText(HEADER);
        Window window = alert.getDialogPane().getScene().getWindow();
        // Told inside show(), once the window counts as showing: where JavaFX sizes it to its scene.
        window.showingProperty().addListener((showing, before, now) -> {
            if (now) {
                runAFrame();
            }
        });
        return alert.showAndWait().orElse(null);
    }

    /** One whole frame, now: what JavaFX runs when a window is resized on macOS and Windows. */
    private static void runAFrame() {
        try {
            Object toolkit = Class.forName("com.sun.javafx.tk.Toolkit")
                    .getMethod("getToolkit")
                    .invoke(null);
            FxTestSupport.call(toolkit, "pulse", new Class<?>[] {boolean.class}, false);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void theRigAnswersOnceTheDialogWaits() throws Exception {
        try (WindowRig w = new WindowRig()) {
            CountDownLatch pressed = w.answer(HEADER, ButtonType.OK.getText());
            assertSame(ButtonType.OK, FxTestSupport.callOnFx(DialogAnswersWaitForShowFxTest::askWithAFrameInsideShow));
            w.async.await(pressed, "the question");
        }
    }

    @Test
    void fxDialogsAnswersOnceTheDialogWaits() throws Exception {
        ButtonType[] answer = new ButtonType[1];
        FxDialogs.duringHeader(() -> answer[0] = askWithAFrameInsideShow(), HEADER, ButtonType.CANCEL.getButtonData());
        assertSame(ButtonType.CANCEL, answer[0]);
    }

    /** The timers in {@code source} that close a dialog within the frame, as {@code name:line}. */
    static List<String> answersWithinTheFrame(String name, String source) {
        List<String> found = new ArrayList<>();
        for (int at = source.indexOf("new AnimationTimer()");
                at >= 0;
                at = source.indexOf("new AnimationTimer()", at + 1)) {
            String body = block(source, at);
            boolean closes = body.contains(".fire()")
                    || body.contains("::fire")
                    || body.contains("fireEvent(")
                    || body.contains(".hide()");
            if (body.contains("DialogPane") && closes && !body.contains("afterThisFrame(")) {
                found.add(name + ":"
                        + (1
                                + source.substring(0, at)
                                        .chars()
                                        .filter(c -> c == '\n')
                                        .count()));
            }
        }
        return found;
    }

    /** From {@code at} to the brace that closes the first one opened after it. */
    private static String block(String source, int at) {
        int depth = 0;
        for (int i = source.indexOf('{', at); i < source.length(); i++) {
            char c = source.charAt(i);
            if (c == '{') {
                depth++;
            } else if (c == '}' && --depth == 0) {
                return source.substring(at, i);
            }
        }
        return source.substring(at);
    }

    @Test
    void everyTimerThatAnswersADialogWaitsForTheFrameToEnd() throws IOException {
        String bad = "new AnimationTimer() { void handle() { if (root instanceof DialogPane p) { button.fire(); } } };";
        assertEquals(List.of("T:1"), answersWithinTheFrame("T", bad), "the check sees one");
        List<String> found = new ArrayList<>();
        try (Stream<Path> files = Files.walk(Path.of("src/test/java"))) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                if (!file.endsWith("DialogAnswersWaitForShowFxTest.java")) {
                    found.addAll(answersWithinTheFrame(file.toString(), Files.readString(file)));
                }
            }
        }
        assertEquals(List.of(), found, "answer the dialog through FxDialogs.afterThisFrame");
    }
}
