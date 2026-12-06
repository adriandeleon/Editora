package com.editora.ui;

import java.util.List;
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
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * A change to one file as the Agent panel shows it, in a tool card or a permission request: the file (a link to it at
 * the first changed line), its "+3 −1", and its first changed lines, added ones green and removed ones red, each
 * hunk headed by the line it starts on.
 */
final class AgentDiffView {

    private AgentDiffView() {}

    static Node of(DiffPreview diff, Consumer<AcpJson.Location> onOpen) {
        return of(diff, onOpen, null, Integer.MAX_VALUE);
    }

    /**
     * As {@link #of(DiffPreview, Consumer)}, showing at most {@code maxLines} of its lines (the rest counted in "N more
     * lines"), and, when {@code onReview} is given, a link that opens the file's change in the diff viewer.
     */
    static Node of(
            DiffPreview diff, Consumer<AcpJson.Location> onOpen, @Nullable Consumer<String> onReview, int maxLines) {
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
        List<DiffPreview.Line> lines = diff.lines();
        int shown = Math.min(lines.size(), Math.max(0, maxLines));
        for (DiffPreview.Line line : lines.subList(0, shown)) {
            Label row = new Label(text(line));
            row.getStyleClass().addAll("agent-diff-line", styleOf(line.kind()));
            row.setMaxWidth(Double.MAX_VALUE);
            row.setMinHeight(Region.USE_PREF_SIZE);
            box.getChildren().add(row);
        }
        int more = diff.more() + (lines.size() - shown);
        if (more > 0) {
            Label rest = new Label(tr("agent.diff.more", more));
            rest.getStyleClass().add("agent-diff-more");
            box.getChildren().add(rest);
        }
        if (onReview != null) {
            PressableLabel review = new PressableLabel(() -> onReview.accept(diff.path()));
            review.setText(tr("agent.diff.openDiff"));
            review.getStyleClass().addAll("agent-tool-location", "agent-diff-review");
            box.getChildren().add(review);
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
