package com.editora.ui;

import java.util.function.Consumer;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE's composer, under the transcript: what the user asks the open chat. Enter sends, Shift+Enter adds a new
 * line, Esc stops the turn that runs (docs/ade-ui-design.md, "Fixed keys"). While a turn runs, Send becomes Stop. The
 * line above the field names the chat's agent. FX thread.
 */
final class AdeComposer extends VBox {

    private final TextArea input = new TextArea();
    private final Button action = new Button();
    private final Label agent = new Label();
    private final Consumer<String> send;
    private final Runnable stop;
    private boolean busy;

    AdeComposer(Consumer<String> send, Runnable stop) {
        this.send = send;
        this.stop = stop;
        getStyleClass().add("ade-composer");
        input.getStyleClass().add("ade-composer-input");
        input.setWrapText(true);
        input.setPrefRowCount(3);
        input.setPromptText(tr("ade.composer.prompt"));
        input.setAccessibleText(tr("ade.composer.accessible"));
        input.addEventFilter(KeyEvent.KEY_PRESSED, this::onKey);
        agent.getStyleClass().add("ade-composer-agent");
        agent.setMinWidth(0);
        action.getStyleClass().add("ade-composer-send");
        action.setOnAction(e -> {
            if (busy) {
                stop.run();
            } else {
                submit();
            }
        });
        action.setDefaultButton(false);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox bar = UiZoom.spacing(new HBox(agent, spacer, action), 8);
        bar.setAlignment(Pos.CENTER_LEFT);
        VBox.setVgrow(input, Priority.NEVER);
        getChildren().addAll(input, bar);
        UiZoom.spacing(this, 6);
        UiZoom.padding(this, 8, 12, 10, 12);
        setBusy(false);
    }

    /** A turn runs ({@code true}: the button stops it) or not (it sends). */
    void setBusy(boolean on) {
        busy = on;
        action.setText(tr(on ? "ade.composer.stop" : "ade.composer.send"));
        String tip = tr(on ? "ade.composer.stop.tooltip" : "ade.composer.send.tooltip");
        ControlNames.tip(action, tip);
        action.setAccessibleText(tip);
    }

    /** Whether a turn runs, as the composer shows it. */
    boolean busy() {
        return busy;
    }

    /** Names the agent the chat talks to. */
    void setAgent(String name) {
        agent.setText(name);
    }

    /** What the agent's label says: its name, or that it is resuming (tests). */
    String agentText() {
        return agent.getText();
    }

    /** The text being written. */
    String text() {
        return input.getText();
    }

    /** Puts {@code text} back in the field (a prompt that could not be sent). */
    void setText(String text) {
        input.setText(text);
        input.positionCaret(text.length());
    }

    /**
     * Puts a drafted prompt in the field for the user to read and send (Fix checks): after what is written already,
     * never in its place, and never sent from here.
     */
    void draft(String text) {
        String now = input.getText() == null ? "" : input.getText().strip();
        setText(now.isEmpty() ? text : now + "\n\n" + text);
    }

    void focusInput() {
        input.requestFocus();
    }

    /** Sends what is written, unless it is blank; the field empties. */
    void submit() {
        String text = input.getText();
        if (text == null || text.isBlank() || busy) {
            return;
        }
        input.clear();
        send.accept(text.strip());
    }

    private void onKey(KeyEvent e) {
        if (e.getCode() == KeyCode.ENTER) {
            if (e.isShiftDown()) {
                input.insertText(input.getCaretPosition(), "\n");
            } else if (!e.isControlDown() && !e.isAltDown() && !e.isMetaDown()) {
                submit();
            } else {
                return;
            }
            e.consume();
        } else if (e.getCode() == KeyCode.ESCAPE && busy) {
            stop.run();
            e.consume();
        }
    }
}
