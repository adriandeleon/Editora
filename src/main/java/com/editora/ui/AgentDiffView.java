package com.editora.ui;

import java.util.function.Consumer;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.agent.AcpJson;
import com.editora.agent.DiffPreview;
import com.editora.editor.LazyTooltip;
import com.editora.editor.PressableLabel;
import com.editora.editor.UiZoom;

import static com.editora.i18n.Messages.tr;

/**
 * A change to one file as the Agent panel shows it, in a tool card or a permission request: the file (a link to it at
 * the first changed line), its "+3 −1", and its first changed lines, added ones green and removed ones red, each
 * hunk headed by the line it starts on.
 */
final class AgentDiffView {

    private AgentDiffView() {}

    static Node of(DiffPreview diff, Consumer<AcpJson.Location> onOpen) {
        VBox box = UiZoom.spacing(new VBox(), 0);
        box.getStyleClass().add("agent-diff");
        Integer first = diff.lines().isEmpty() ? null : diff.lines().get(0).number();
        AcpJson.Location where = new AcpJson.Location(diff.path(), first);
        PressableLabel file = new PressableLabel(() -> onOpen.accept(where));
        file.setText(AgentToolCard.locationText(new AcpJson.Location(diff.path(), null)));
        file.getStyleClass().add("agent-tool-location");
        file.setAccessibleHelp(tr("agent.openFileTooltip"));
        LazyTooltip.install(file, diff::path);
        HBox head = UiZoom.spacing(new HBox(file), 6);
        head.setAlignment(Pos.CENTER_LEFT);
        head.getStyleClass().add("agent-diff-head");
        if (diff.created()) {
            Label created = new Label(tr("agent.diff.new"));
            created.getStyleClass().add("agent-diff-file-added");
            head.getChildren().add(created);
        }
        head.getChildren().addAll(counts(diff.added(), diff.removed()));
        box.getChildren().add(head);
        for (DiffPreview.Line line : diff.lines()) {
            Label row = new Label(text(line));
            row.getStyleClass().addAll("agent-diff-line", styleOf(line.kind()));
            row.setMaxWidth(Double.MAX_VALUE);
            row.setMinHeight(Region.USE_PREF_SIZE);
            box.getChildren().add(row);
        }
        if (diff.more() > 0) {
            Label more = new Label(tr("agent.diff.more", diff.more()));
            more.getStyleClass().add("agent-diff-more");
            box.getChildren().add(more);
        }
        return box;
    }

    /** "+3" and "−1" as two labels (green, red); a zero is left out, both zero shows nothing. */
    static Node[] counts(int added, int removed) {
        Label plus = new Label("+" + added);
        plus.getStyleClass().add("agent-diff-added");
        Label minus = new Label("−" + removed);
        minus.getStyleClass().add("agent-diff-removed");
        if (added > 0 && removed > 0) {
            return new Node[] {plus, minus};
        }
        if (added > 0) {
            return new Node[] {plus};
        }
        return removed > 0 ? new Node[] {minus} : new Node[0];
    }

    /** Pure: a preview line as shown ("+ text", "- text", "@@ line 12"). */
    static String text(DiffPreview.Line line) {
        return switch (line.kind()) {
            case '@' -> tr("agent.diff.hunk", line.number());
            case '+' -> "+ " + line.text();
            case '-' -> "- " + line.text();
            default -> "  " + line.text();
        };
    }

    private static String styleOf(char kind) {
        return switch (kind) {
            case '+' -> "added";
            case '-' -> "removed";
            case '@' -> "hunk";
            default -> "context";
        };
    }
}
