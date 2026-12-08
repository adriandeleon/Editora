package com.editora.ui;

import java.util.function.LongSupplier;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

import com.editora.editor.PressableBox;
import com.editora.editor.UiZoom;

import static com.editora.i18n.Messages.tr;

/**
 * What the agent thought before it answered ({@code agent_thought_chunk}), closed to one line: "Thinking…" while it
 * comes, "Thought for 4 s" once it ends. Opening it shows the text. The text is set on the label only while it is
 * open, so a long chain of thought costs no layout while closed.
 */
final class AgentThoughtBlock extends VBox {

    private final LongSupplier nanoClock;
    private final long startedAt;
    private final StringBuilder text = new StringBuilder();
    private final PressableBox head = new PressableBox(() -> {});
    private final Label chevron = new Label();
    private final Label title = new Label();
    private final Label body = new Label();
    private long elapsedNanos = -1;
    private long cut;
    private int appends;
    private boolean expanded;
    /** Every step is shown (Agent: Show Every Step): the thought shows, whatever its own open state. */
    private boolean detail;

    AgentThoughtBlock(LongSupplier nanoClock) {
        this.nanoClock = nanoClock;
        this.startedAt = nanoClock.getAsLong();
        getStyleClass().add("agent-thought");
        chevron.getStyleClass().add("agent-tool-chevron");
        title.getStyleClass().add("agent-thought-title");
        head.getChildren().addAll(chevron, title);
        head.getStyleClass().add("agent-thought-head");
        head.setAlignment(Pos.CENTER_LEFT);
        UiZoom.spacing(head, 6);
        head.setAction(() -> setExpanded(!(expanded || detail)));
        body.getStyleClass().add("agent-thought-body");
        body.setWrapText(true);
        body.setManaged(false);
        body.setVisible(false);
        getChildren().addAll(head, body);
        refresh();
    }

    /** Adds a chunk; past {@link AgentPanel#MAX_ENTRY_CHARS} the rest is counted, not kept. */
    void append(String chunk) {
        int room = AgentPanel.MAX_ENTRY_CHARS - text.length();
        if (chunk.length() > room) {
            cut += chunk.length() - Math.max(0, room);
            chunk = chunk.substring(0, Math.max(0, room));
        }
        text.append(chunk);
        appends++;
        if (expanded || detail) {
            body.setText(shownText());
        }
    }

    /** Ends it: the head says how long the agent thought. */
    void finish() {
        if (elapsedNanos < 0) {
            elapsedNanos = nanoClock.getAsLong() - startedAt;
            refresh();
        }
    }

    boolean finished() {
        return elapsedNanos >= 0;
    }

    /** How many times text was added (tests: a burst of chunks is added once). */
    int appends() {
        return appends;
    }

    int chars() {
        return text.length();
    }

    String text() {
        return text.toString();
    }

    String titleText() {
        return title.getText();
    }

    void setExpanded(boolean open) {
        expanded = open;
        refresh();
    }

    private String shownText() {
        return cut > 0 ? text + "\n" + tr("output.charactersCut", cut) : text.toString();
    }

    /** Agent: Show Every Step: on, the thought shows; off, it is as it was. */
    void setDetail(boolean on) {
        if (detail != on) {
            detail = on;
            refresh();
        }
    }

    /** Whether its text shows (tests). */
    boolean shown() {
        return expanded || detail;
    }

    private void refresh() {
        boolean open = expanded || detail;
        chevron.setText(open ? "▾" : "▸");
        // A thought that arrived ended (a replay, a view that came later) took no time this block saw: no "0.0 s".
        title.setText(
                elapsedNanos < 0
                        ? tr("agent.thinking")
                        : elapsedNanos == 0
                                ? tr("agent.thought")
                                : tr("agent.thoughtFor", AgentToolCard.duration(elapsedNanos)));
        head.setAccessibleText(title.getText());
        body.setManaged(open);
        body.setVisible(open);
        body.setText(open ? shownText() : "");
    }
}
