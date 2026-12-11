package com.editora.ui;

import java.util.ArrayList;
import java.util.List;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.editor.LazyTooltip;
import com.editora.editor.PressableBox;
import com.editora.editor.UiZoom;

import static com.editora.i18n.Messages.tr;

/**
 * Consecutive tool calls that only looked (a read, a search, a fetch: {@link AgentToolCard#quiet()}), as one quiet
 * line in the transcript: "Read Foo.java · Find references to Bar · Read FooTest.java ✓", which opens to the calls
 * themselves. One call alone is that call's own quiet line. A call that fails stops being quiet: the group opens, so
 * the failure shows. Edits, commands and permission requests keep their cards between groups, where the eye goes.
 */
final class AgentStepGroup extends VBox {

    /** The one-line head: a button (click, Enter or Space) that opens and closes the group. */
    private final PressableBox head = new PressableBox(() -> {});

    private final Label chevron = new Label();
    private final Label summary = new Label();
    private final Label statusLabel = new Label();
    private final VBox members = UiZoom.spacing(new VBox(), 2);
    private final List<AgentToolCard> cards = new ArrayList<>();
    private boolean expanded;
    private boolean userToggled;
    /** Every step is shown (Agent: Show Every Step): the group is open, whatever its own open state. */
    private boolean detail;

    AgentStepGroup() {
        getStyleClass().add("agent-step-group");
        chevron.getStyleClass().add("agent-tool-chevron");
        chevron.setMinWidth(Region.USE_PREF_SIZE);
        summary.getStyleClass().add("agent-step-summary");
        summary.setTextOverrun(OverrunStyle.ELLIPSIS);
        summary.setMinWidth(0);
        summary.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(summary, Priority.ALWAYS);
        LazyTooltip.install(summary, summary::getText);
        statusLabel.getStyleClass().add("agent-tool-status");
        statusLabel.setMinWidth(Region.USE_PREF_SIZE);
        head.getChildren().addAll(chevron, summary, statusLabel);
        head.getStyleClass().add("agent-step-head");
        head.setAlignment(Pos.CENTER_LEFT);
        UiZoom.spacing(head, 6);
        head.setAction(() -> {
            userToggled = true;
            expanded = !expanded();
            refresh();
        });
        members.getStyleClass().add("agent-step-members");
        getChildren().addAll(head, members);
    }

    /** Takes {@code card} as its newest step. */
    void add(AgentToolCard card) {
        card.setDetail(detail);
        cards.add(card);
        members.getChildren().add(card);
        refresh();
    }

    /** Lets {@code card} go (a subagent's card takes its place); true when no step is left. */
    boolean remove(AgentToolCard card) {
        cards.remove(card);
        members.getChildren().remove(card);
        refresh();
        return cards.isEmpty();
    }

    List<AgentToolCard> cards() {
        return List.copyOf(cards);
    }

    /** Whether the next quiet call joins this group: every call in it is still quiet. */
    boolean takesMore() {
        return cards.stream().allMatch(AgentToolCard::quiet);
    }

    /** Whether its steps show: opened, or every step shown. */
    boolean expanded() {
        return expanded || detail;
    }

    /** Agent: Show Every Step: on, the group and each of its steps open; off, they are as they were. */
    void setDetail(boolean on) {
        detail = on;
        for (AgentToolCard c : cards) {
            c.setDetail(on);
        }
        refresh();
    }

    /** The head's text (tests). */
    String summaryText() {
        return summary.getText();
    }

    /** A step changed: the head says it again, and a step that is no longer quiet (it failed) shows. */
    void refresh() {
        boolean one = cards.size() == 1;
        boolean loud = !takesMore();
        if (loud && !userToggled) {
            expanded = true;
        }
        head.setVisible(!one);
        head.setManaged(!one);
        boolean open = one || expanded();
        members.setVisible(open);
        members.setManaged(open);
        chevron.setText(expanded() ? "▾" : "▸");
        List<String> titles = new ArrayList<>();
        for (AgentToolCard c : cards) {
            titles.add(c.titleText());
        }
        summary.setText(String.join(" · ", titles));
        String glyph = glyph(cards.stream().map(AgentToolCard::status).toList());
        statusLabel.setText(glyph);
        getStyleClass().removeAll("running", "completed", "failed", "cancelled");
        getStyleClass()
                .add(AgentToolCard.styleOf(
                        statusOf(cards.stream().map(AgentToolCard::status).toList())));
        head.setAccessibleText(tr(
                expanded() ? "agent.tool.accessibleOpen" : "agent.tool.accessibleClosed",
                summary.getText(),
                tr("agent.tool.status."
                        + AgentToolCard.styleOf(statusOf(
                                cards.stream().map(AgentToolCard::status).toList())))));
    }

    /** Pure: the group's status: failed if any failed, running while any runs, cancelled if any stopped, else done. */
    static String statusOf(List<String> statuses) {
        if (statuses.contains("failed")) {
            return "failed";
        }
        if (statuses.stream().anyMatch(st -> !AgentToolCard.finished(st))) {
            return "in_progress";
        }
        return statuses.contains("cancelled") ? "cancelled" : "completed";
    }

    /** Pure: the glyph at the end of the head. */
    static String glyph(List<String> statuses) {
        return AgentToolCard.glyphFor(statusOf(statuses));
    }
}
