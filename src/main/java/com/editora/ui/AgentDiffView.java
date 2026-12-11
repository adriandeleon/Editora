package com.editora.ui;

import java.util.ArrayList;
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
     * As {@link #of(DiffPreview, Consumer)}, its rows wrapped rather than cut with "…": a permission request, where the
     * change is read before it is allowed and every character of it counts (AGENTUI-9).
     */
    static Node wrapped(DiffPreview diff, Consumer<AcpJson.Location> onOpen) {
        return of(diff, onOpen, null, Integer.MAX_VALUE, true);
    }

    /** As {@link #wrapped(DiffPreview, Consumer)}, showing at most {@code maxLines} of its lines. */
    static Node wrapped(DiffPreview diff, Consumer<AcpJson.Location> onOpen, int maxLines) {
        return of(diff, onOpen, null, maxLines, true);
    }

    /**
     * As {@link #of(DiffPreview, Consumer)}, showing at most {@code maxLines} of its lines (the rest counted in "N more
     * lines"), and, when {@code onReview} is given, a link that opens the file's change in the diff viewer.
     */
    static Node of(
            DiffPreview diff, Consumer<AcpJson.Location> onOpen, @Nullable Consumer<String> onReview, int maxLines) {
        return of(diff, onOpen, onReview, maxLines, false);
    }

    private static Node of(
            DiffPreview diff,
            Consumer<AcpJson.Location> onOpen,
            @Nullable Consumer<String> onReview,
            int maxLines,
            boolean wrap) {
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
        List<DiffPreview.Line> rows = lines.subList(0, shown);
        // The file's own indentation, common to every row shown, is left out: in a dock it pushed the change itself
        // past the edge (AGENTUI-9). The hunk heads say which lines they are.
        int indent = commonIndent(rows);
        List<CodeSnippets.Row> code = new ArrayList<>(rows.size());
        for (DiffPreview.Line line : rows) {
            if (line.kind() == '@') {
                Label row = new Label(text(line, indent));
                row.getStyleClass().addAll("agent-diff-line", styleOf(line.kind()));
                row.setWrapText(wrap);
                row.setMaxWidth(Double.MAX_VALUE);
                row.setMinHeight(Region.USE_PREF_SIZE);
                box.getChildren().add(row);
                continue;
            }
            CodeSnippets.CodeLine row = codeLine(line.kind(), cut(line.text(), indent), wrap);
            box.getChildren().add(row);
            code.add(new CodeSnippets.Row(line.kind(), line.text(), indent, row));
        }
        // The file's own language colours its lines, removed ones too, over the row's ground (off the FX thread).
        CodeSnippets.colour(diff.path(), code);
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

    /**
     * A code row of a change: the gutter ("+ ", "- ", "  ") and {@code body}, on the ground of its kind
     * ({@code agent-diff-line added}), plain until {@link CodeSnippets#colour} colours it.
     */
    static CodeSnippets.CodeLine codeLine(char kind, String body, boolean wrap) {
        String gutter = kind == '+' ? "+ " : kind == '-' ? "- " : "  ";
        CodeSnippets.CodeLine row = new CodeSnippets.CodeLine(gutter, body, wrap);
        row.getStyleClass().addAll("agent-diff-line", styleOf(kind));
        return row;
    }

    /** Pure: {@code text} without its first {@code indent} characters ("" when it is shorter). */
    private static String cut(String text, int indent) {
        return text.length() >= indent ? text.substring(indent) : "";
    }

    /** Pure: a preview line as shown ("+ text", "- text", "@@ line 12"). */
    static String text(DiffPreview.Line line) {
        return text(line, 0);
    }

    /** Pure: as {@link #text(DiffPreview.Line)}, its first {@code indent} characters (indentation) left out. */
    static String text(DiffPreview.Line line, int indent) {
        String body = line.text().length() >= indent ? line.text().substring(indent) : "";
        return switch (line.kind()) {
            case '@' -> tr("agent.diff.hunk", line.number());
            case '+' -> "+ " + body;
            case '-' -> "- " + body;
            default -> "  " + body;
        };
    }

    /**
     * Pure: how many leading characters of indentation (spaces and tabs, the same ones) every non-blank code row of
     * {@code lines} starts with; hunk heads and blank rows do not count.
     */
    static int commonIndent(List<DiffPreview.Line> lines) {
        String common = null;
        for (DiffPreview.Line line : lines) {
            String t = line.text();
            if (line.kind() == '@' || t.isBlank()) {
                continue;
            }
            int n = 0;
            while (n < t.length() && (t.charAt(n) == ' ' || t.charAt(n) == '\t')) {
                n++;
            }
            String lead = t.substring(0, n);
            if (common == null) {
                common = lead;
            } else {
                int k = 0;
                while (k < common.length() && k < lead.length() && common.charAt(k) == lead.charAt(k)) {
                    k++;
                }
                common = common.substring(0, k);
            }
            if (common.isEmpty()) {
                return 0;
            }
        }
        return common == null ? 0 : common.length();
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
