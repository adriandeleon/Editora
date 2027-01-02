package com.editora.ui;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.DialogPane;
import javafx.stage.Window;
import javafx.stage.WindowEvent;

/**
 * Runs an FX action that blocks on a modal dialog ({@code showAndWait}) and answers that dialog from inside
 * its nested event loop. Only a dialog the caller's predicate accepts is answered; any other one is left
 * alone, so a test that gets a different question times out instead of answering it.
 */
final class FxDialogs {

    private FxDialogs() {}

    /**
     * Runs {@code answer}, which closes a dialog, once the frame in progress is over. Every {@link AnimationTimer}
     * that answers a dialog goes through this. Where a resize repaints at once (macOS and Windows) a frame can run
     * inside the dialog's {@code show()}; closed there, before {@code showAndWait} has started waiting, the dialog
     * goes away and {@code showAndWait} waits for good. Posted, the answer arrives once the dialog is up and waiting.
     *
     * <p>Open a latch after this call, not before it: what the test then posts to the FX thread runs after the answer.
     */
    static void afterThisFrame(Runnable answer) {
        Platform.runLater(answer);
    }

    /** Presses the button of kind {@code answer} in {@code pane}'s dialog; null closes its window instead. */
    static void press(DialogPane pane, ButtonBar.ButtonData answer) {
        if (answer == null) {
            Window window = pane.getScene().getWindow();
            Event.fireEvent(window, new WindowEvent(window, WindowEvent.WINDOW_CLOSE_REQUEST));
            return;
        }
        ((Button) pane.lookupButton(pane.getButtonTypes().stream()
                        .filter(type -> type.getButtonData() == answer)
                        .findFirst()
                        .orElseThrow()))
                .fire();
    }

    /**
     * Runs {@code action} on the FX thread; the first showing dialog matching {@code which} gets its button of
     * kind {@code answer} pressed ({@code null} closes the dialog window instead).
     *
     * @return the answered dialog's pane, or null when {@code action} finished without showing one
     */
    static DialogPane during(Runnable action, Predicate<DialogPane> which, ButtonBar.ButtonData answer)
            throws Exception {
        AtomicReference<DialogPane> seen = new AtomicReference<>();
        AnimationTimer timer = new AnimationTimer() {
            @Override
            public void handle(long now) {
                for (Window window : List.copyOf(Window.getWindows())) {
                    if (!window.isShowing()
                            || window.getScene() == null
                            || !(window.getScene().getRoot() instanceof DialogPane pane)
                            || !which.test(pane)) {
                        continue;
                    }
                    stop();
                    seen.set(pane);
                    afterThisFrame(() -> press(pane, answer));
                    return;
                }
            }
        };
        try {
            FxTestSupport.runOnFx(() -> {
                timer.start();
                action.run();
            });
        } finally {
            FxTestSupport.runOnFx(timer::stop);
        }
        return seen.get();
    }

    /**
     * The pane's button of kind {@code role} ({@code CANCEL_CLOSE} for its Cancel, {@code OK_DONE} for its
     * action), or null when it has none. A dialog's buttons are looked up by what they do: the app words its
     * own Cancel and names its actions, so they are not JavaFX's stock {@code ButtonType}s.
     */
    static Button button(DialogPane pane, ButtonBar.ButtonData role) {
        return pane.getButtonTypes().stream()
                .filter(type -> type.getButtonData() == role)
                .findFirst()
                .map(type -> (Button) pane.lookupButton(type))
                .orElse(null);
    }

    /** {@link #during} for a dialog recognised by its content text. */
    static DialogPane duringContent(Runnable action, String content, ButtonBar.ButtonData answer) throws Exception {
        return during(action, pane -> content.equals(pane.getContentText()), answer);
    }

    /** {@link #during} for a dialog recognised by its header text. */
    static DialogPane duringHeader(Runnable action, String header, ButtonBar.ButtonData answer) throws Exception {
        return during(action, pane -> header.equals(pane.getHeaderText()), answer);
    }
}
