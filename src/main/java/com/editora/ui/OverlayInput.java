package com.editora.ui;

import java.util.function.Consumer;

import javafx.beans.value.ObservableValue;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Renders a small modal-style input form as an in-scene card in the shared {@link OverlayHost} — the
 * keyboard-friendly replacement for a {@link javafx.scene.control.Dialog} / {@link javafx.scene.control.TextInputDialog}
 * (which open a separate native window that, on Windows, doesn't reliably take OS keyboard focus). The
 * caller builds the form body (labels + fields) and reads the field values inside {@code onAccept}, which
 * runs <em>after</em> the card hides (so focus is already back in the editor) — or, for an action that can
 * fail slowly, {@link #showSubmitting} keeps the card open until the action reports its outcome. {@code Esc} or the keymap's
 * cancel chord cancels (handled by the {@link OverlayHost}, which also keeps Tab inside the card);
 * {@code Enter} (or {@code Ctrl/Cmd+Enter} for a multi-line body) accepts — unless a button has the focus,
 * in which case Enter activates that button (see {@link #onEnter}).
 *
 * <p>Stateless: each {@link #show} builds a fresh card. There's no blocking {@code showAndWait} — flows
 * become callback-driven.
 */
public final class OverlayInput {

    private OverlayInput() {}

    /** What Enter does in a form card. */
    enum Enter {
        /** Run the primary action (the accent button). */
        ACCEPT,
        /** Activate the button that has the focus. */
        FIRE_FOCUSED_BUTTON,
        /** Leave the key to the focused control (a newline in a multi-line field). */
        PASS
    }

    /**
     * Decides what Enter does. A focused button wins over the primary action: the user who Tabs to Cancel —
     * or to a red Delete — and presses Enter has chosen that button, and running Save/OK instead did the
     * opposite of what the focus ring said. The explicit submit chord (Ctrl/Cmd+Enter) always accepts. Pure.
     */
    static Enter onEnter(boolean buttonFocused, boolean ctrlEnterToSubmit, boolean submitChord) {
        return onEnter(buttonFocused, false, ctrlEnterToSubmit, submitChord);
    }

    /**
     * As {@link #onEnter(boolean, boolean, boolean)}, for a control that may {@linkplain #OWNS_ENTER own} plain
     * Enter: then the key is left to it (a search field whose Enter picks the first match). Pure.
     */
    static Enter onEnter(
            boolean buttonFocused, boolean controlOwnsEnter, boolean ctrlEnterToSubmit, boolean submitChord) {
        if (submitChord) {
            return Enter.ACCEPT;
        }
        if (controlOwnsEnter) {
            return Enter.PASS;
        }
        if (buttonFocused) {
            return Enter.FIRE_FOCUSED_BUTTON;
        }
        return ctrlEnterToSubmit ? Enter.PASS : Enter.ACCEPT;
    }

    /**
     * A control's property key: set it to {@link Boolean#TRUE} on a control in a form card and plain Enter is
     * left to that control instead of accepting the form ({@code Ctrl/Cmd+Enter} still accepts). For a field
     * whose Enter means something of its own, as a search over a list whose Enter picks the first match.
     */
    public static final String OWNS_ENTER = "editora.overlayInput.ownsEnter";

    /** A secondary, left-aligned action button (e.g. <em>Delete</em> when editing an existing note). */
    public record Extra(String label, Runnable action) {}

    /**
     * A reusable single-line text prompt, so tool-window panels (which can't see the {@link OverlayHost}
     * or keymap directly) can ask {@code MainController} to show one. {@code onAccept} runs only when the
     * user accepts (Enter / OK); cancelling does nothing.
     */
    @FunctionalInterface
    public interface Prompt {
        void show(String title, String label, String initial, Consumer<String> onAccept);
    }

    /**
     * The outcome of a form shown with {@link #showSubmitting}: the form stays on screen — its fields
     * disabled, a progress indicator beside the buttons — until the caller reports how the work it started
     * ended. Both methods must be called on the FX thread, and one of them exactly once per submit.
     */
    public interface Submission {
        /** The work succeeded: the form closes. */
        void done();

        /**
         * The work failed: the form is editable again with everything the user typed still in it and
         * {@code message} shown above the buttons. A form the user dismissed while it was busy is shown again,
         * so a failure never costs the text.
         */
        void failed(String message);
    }

    /**
     * Shows an input form card that stays open while its action runs — for an action that can fail after
     * seconds (a network call), where closing first would throw the typed text away. Everything else is as
     * {@link #show(OverlayHost, String, Node, Node, String, ObservableValue, Runnable, Extra, boolean)}.
     *
     * @param onSubmit run when the user accepts; it must eventually call exactly one {@link Submission} method
     */
    public static void showSubmitting(
            OverlayHost host,
            String title,
            Node body,
            Node focus,
            String okLabel,
            @Nullable ObservableValue<? extends Boolean> okEnabled,
            Consumer<Submission> onSubmit,
            boolean ctrlEnterToSubmit) {
        show(host, title, body, focus, okLabel, okEnabled, null, onSubmit, null, ctrlEnterToSubmit, false);
    }

    /**
     * Shows an input form card.
     *
     * @param host               the shared overlay host
     * @param title              card title (shown bold/muted at the top)
     * @param body               the caller-built form body (labels + fields); fills the card width
     * @param focus              the field to focus on show (a {@link TextField} is select-all'd, a
     *                           {@link TextArea} gets the caret at the end); {@code null} for a card with
     *                           no field — a message and its buttons — where the primary button gets it
     * @param okLabel            text for the primary (accept) button
     * @param okEnabled          nullable; when set, the primary button is enabled only while it is true
     * @param onAccept           run when the user accepts (after the card hides)
     * @param extra              nullable secondary action (e.g. Delete)
     * @param ctrlEnterToSubmit  true for a multi-line body — plain Enter inserts a newline and only
     *                           {@code Ctrl/Cmd+Enter} accepts; false — plain Enter accepts
     */
    public static void show(
            OverlayHost host,
            String title,
            Node body,
            @Nullable Node focus,
            String okLabel,
            @Nullable ObservableValue<? extends Boolean> okEnabled,
            Runnable onAccept,
            @Nullable Extra extra,
            boolean ctrlEnterToSubmit) {
        show(host, title, body, focus, okLabel, okEnabled, onAccept, extra, ctrlEnterToSubmit, false);
    }

    /** As {@link #show} but {@code centered} places the card in the vertical middle of the overlay
     *  (instead of near the top). */
    public static void show(
            OverlayHost host,
            String title,
            Node body,
            @Nullable Node focus,
            String okLabel,
            @Nullable ObservableValue<? extends Boolean> okEnabled,
            Runnable onAccept,
            @Nullable Extra extra,
            boolean ctrlEnterToSubmit,
            boolean centered) {
        show(host, title, body, focus, okLabel, okEnabled, onAccept, null, extra, ctrlEnterToSubmit, centered);
    }

    /** The one builder: {@code onSubmit} non-null selects the stay-open mode of {@link #showSubmitting}. */
    private static void show(
            OverlayHost host,
            String title,
            Node body,
            @Nullable Node focus,
            String okLabel,
            @Nullable ObservableValue<? extends Boolean> okEnabled,
            @Nullable Runnable onAccept,
            java.util.function.@Nullable Consumer<Submission> onSubmit,
            @Nullable Extra extra,
            boolean ctrlEnterToSubmit,
            boolean centered) {
        if (host == null) {
            return;
        }
        Label titleLabel = new Label(title);
        titleLabel.getStyleClass().add("palette-title");
        FormLabels.link(body); // each field reads as its caption (ACC-01, Pauta 6.2.0)
        FormLabels.nameAfterTitle(body, focus, title);

        Button ok = new Button(okLabel);
        ok.getStyleClass().add(okLabel.equals(tr("dialog.save")) ? "success" : "accent");
        Button cancel = new Button(tr("dialog.cancel"));

        // Stay-open mode only: whether the action is running, whether the card is on screen, and the nodes
        // that show either. (Declared for both modes; the plain mode never touches them.)
        boolean[] busy = {false};
        boolean[] onScreen = {false};
        Label error = new Label();
        error.getStyleClass().add("overlay-form-error");
        error.setWrapText(true);
        error.setMaxWidth(Double.MAX_VALUE);
        error.setVisible(false);
        error.setManaged(false);
        ProgressIndicator progress = new ProgressIndicator();
        UiZoom.prefSize(progress, 16, 16);
        UiZoom.maxSize(progress, 16, 16);
        progress.setVisible(false);
        progress.setManaged(false);
        Runnable syncOk =
                () -> ok.setDisable(busy[0] || (okEnabled != null && !Boolean.TRUE.equals(okEnabled.getValue())));
        Runnable[] reshow = new Runnable[1];

        Runnable accept = () -> {
            if (busy[0] || (okEnabled != null && !Boolean.TRUE.equals(okEnabled.getValue()))) {
                return;
            }
            if (onSubmit == null) {
                host.hide();
                if (onAccept != null) { // every caller passes exactly one of onAccept / onSubmit
                    onAccept.run();
                }
                return;
            }
            busy[0] = true;
            body.setDisable(true);
            error.setVisible(false);
            error.setManaged(false);
            progress.setVisible(true);
            progress.setManaged(true);
            syncOk.run();
            boolean[] reported = {false};
            onSubmit.accept(new Submission() {
                private boolean end() {
                    if (reported[0]) {
                        return false;
                    }
                    reported[0] = true;
                    busy[0] = false;
                    body.setDisable(false);
                    progress.setVisible(false);
                    progress.setManaged(false);
                    syncOk.run();
                    return true;
                }

                @Override
                public void done() {
                    if (end() && onScreen[0]) {
                        host.hide();
                    }
                }

                @Override
                public void failed(String message) {
                    if (!end()) {
                        return;
                    }
                    error.setText(message == null ? "" : message.strip());
                    error.setVisible(!error.getText().isEmpty());
                    error.setManaged(error.isVisible());
                    if (onScreen[0]) {
                        (focus == null ? ok : focus).requestFocus();
                    } else {
                        reshow[0].run(); // dismissed while busy: bring the typed text back with the reason
                    }
                }
            });
        };
        ok.setOnAction(e -> accept.run());
        cancel.setOnAction(e -> host.hide());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox footer = UiZoom.spacing(new HBox(), 8);
        footer.setAlignment(Pos.CENTER_RIGHT);
        if (extra != null) {
            Button extraButton = new Button(extra.label());
            extraButton.getStyleClass().add("danger");
            extraButton.setOnAction(e -> {
                host.hide();
                extra.action().run();
            });
            footer.getChildren().add(extraButton);
        }
        footer.getChildren().addAll(spacer, cancel, ok);

        // Enable/disable the primary button as the form's validity changes (no binding so nothing is left
        // attached to a discarded card).
        if (okEnabled != null) {
            okEnabled.addListener((o, a, b) -> syncOk.run());
            syncOk.run();
        }

        VBox card = UiZoom.spacing(new VBox(titleLabel, body, footer), 10);
        if (onSubmit != null) {
            footer.getChildren().add(footer.getChildren().indexOf(cancel), progress);
            card.getChildren().add(2, error);
        }
        card.getStyleClass().addAll("command-palette", "overlay-form");
        UiZoom.padding(card, 14);
        UiZoom.minWidth(card, 380);
        card.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE); // hug content; don't fill the overlay
        // Keep the form's own keys (typing, caret nav) from being hijacked by the global KeyDispatcher.
        card.getProperties().put("editora.ownsKeys", Boolean.TRUE);
        card.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() != KeyCode.ENTER) {
                return;
            }
            boolean submitChord = e.isShortcutDown() || e.isControlDown();
            boolean ownsEnter = e.getTarget() instanceof Node n
                    && Boolean.TRUE.equals(n.getProperties().get(OWNS_ENTER));
            switch (onEnter(e.getTarget() instanceof Button, ownsEnter, ctrlEnterToSubmit, submitChord)) {
                // Fired explicitly rather than left to the button: JavaFX only maps Enter to a focused
                // button outside macOS, and the choice the user tabbed to must win on every platform.
                case FIRE_FOCUSED_BUTTON -> ((Button) e.getTarget()).fire();
                case ACCEPT -> accept.run();
                case PASS -> {
                    return; // a multi-line field's own newline, or a control that owns Enter
                }
            }
            e.consume();
        });

        Runnable display = () -> {
            host.show(
                    card,
                    centered,
                    () -> {
                        (focus == null ? ok : focus).requestFocus();
                        if (focus instanceof TextField tf) {
                            tf.selectAll();
                        } else if (focus instanceof TextArea ta) {
                            ta.positionCaret(ta.getLength());
                        }
                    },
                    () -> onScreen[0] = false);
            onScreen[0] = true;
        };
        reshow[0] = display;
        display.run();
    }
}
