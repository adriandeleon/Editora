package com.editora.ui;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.objective.Objective;
import com.editora.objective.ReviewGroup;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The objective's review, in the Diff pane's objective part (O8, C1, docs/design/ade/objectives.md): the changes its turns made, grouped by plan step or
 * by criterion, each group with its files, where it stands, and Accept and Request Revision. Accepting is review
 * metadata, recorded with the files' fingerprints: it applies, keeps or undoes nothing. A group whose files changed
 * since is to be reviewed again. Each file opens its change in the Diff pane. Keyboard: every control is a button or a
 * link; Enter in a revision's note sends it, Esc closes it.
 */
final class AdeObjectiveReview extends VBox {

    /** How many of a group's files are named; the rest are counted. */
    static final int FILES_SHOWN = 8;

    private final AdeObjectives objectives;
    private final Label heading = new Label(tr("ade.objective.review.heading"));
    private final Label summary = new Label();
    private final Map<ReviewGroup.By, ToggleButton> byButtons = new EnumMap<>(ReviewGroup.By.class);
    private final VBox rows = new VBox();
    private ReviewGroup.By by = ReviewGroup.By.STEP;
    private @Nullable Objective shown;
    private Map<String, String> now = Map.of();
    private List<ReviewGroup> groups = List.of();
    private @Nullable String asking;
    private final Map<String, Row> shownRows = new HashMap<>();
    private boolean ended;

    /** The lines added and deleted per file since the base, as last counted (C1); empty until counted. */
    private Map<String, com.editora.git.GitNumstat.Counts> lines = Map.of();

    AdeObjectiveReview(AdeObjectives objectives) {
        this.objectives = objectives;
        getStyleClass().add("ade-objective-review");
        heading.getStyleClass().add("ade-objective-heading");
        summary.getStyleClass().add("review-summary");
        ToggleGroup toggles = new ToggleGroup();
        HBox head = new HBox(heading, summary);
        head.setAlignment(Pos.CENTER_LEFT);
        UiZoom.spacing(head, 8);
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        head.getChildren().add(gap);
        heading.setMinWidth(Region.USE_PREF_SIZE); // a narrow card cuts the summary, not these
        for (ReviewGroup.By b : ReviewGroup.By.values()) {
            ToggleButton button = new ToggleButton(tr("ade.objective.review.by." + b.name()));
            button.setMinWidth(Region.USE_PREF_SIZE);
            button.getStyleClass().addAll("flat", "review-by");
            button.setToggleGroup(toggles);
            ControlNames.tip(button, tr("ade.objective.review.by." + b.name() + ".tip"));
            button.setOnAction(e -> {
                button.setSelected(true); // one is always chosen
                if (by != b) {
                    by = b;
                    asking = null;
                    fill();
                }
            });
            byButtons.put(b, button);
            head.getChildren().add(button);
        }
        Objects.requireNonNull(byButtons.get(ReviewGroup.By.STEP)).setSelected(true);
        UiZoom.spacing(rows, 4);
        UiZoom.spacing(this, 4);
        getChildren().addAll(head, rows);
        setVisible(false);
        setManaged(false);
    }

    /**
     * Shows {@code o}'s groups: at once with the fingerprints read last, then again once its files are read afresh.
     * Hidden while no turn changed a file.
     */
    void show(Objective o) {
        boolean other = shown == null || !shown.id().equals(o.id());
        shown = o;
        ended = o.state().terminal();
        if (other) {
            now = Map.of();
            lines = Map.of();
            asking = null;
        }
        boolean any = o.review().exists();
        setVisible(any);
        setManaged(any);
        fill();
        if (any) {
            refresh();
        }
    }

    /** Reads the shown objective's files again: a group whose files changed since it was reviewed says so. */
    void refresh() {
        Objective o = shown;
        if (o == null || !o.review().exists()) {
            return;
        }
        TreeSet<String> files = new TreeSet<>();
        o.review().turns().forEach(t -> files.addAll(t.files()));
        objectives.fingerprints(o, List.copyOf(files), prints -> {
            Objective still = shown;
            if (still != null && still.id().equals(o.id()) && !prints.equals(now)) {
                now = prints;
                fill();
            }
        });
    }

    /** The lines counted per file since the base (C1): each group says its own. */
    void setLines(Map<String, com.editora.git.GitNumstat.Counts> counted) {
        if (!counted.equals(lines)) {
            lines = Map.copyOf(counted);
            fill();
        }
    }

    private void fill() {
        Objective o = shown;
        String focusKey = null;
        int focusAt = -1; // 0 Accept, 1 Request Revision, 2+ a file link
        javafx.scene.Node owner = getScene() == null ? null : getScene().getFocusOwner();
        for (Row r : shownRows.values()) {
            List<javafx.scene.Node> parts = new ArrayList<>(List.of(r.accept, r.revise));
            parts.addAll(r.fileLinks);
            int i = parts.indexOf(owner);
            if (i >= 0) {
                focusKey = r.group.key();
                focusAt = i;
            }
        }
        rows.getChildren().clear();
        shownRows.clear();
        if (o == null || !o.review().exists()) {
            return;
        }
        groups = ReviewGroup.of(o, by);
        Map<ReviewGroup.Status, Integer> counts = new EnumMap<>(ReviewGroup.Status.class);
        for (ReviewGroup g : groups) {
            ReviewGroup.Status status = ReviewGroup.status(o, g, now);
            counts.merge(status, 1, Integer::sum);
            Row row = new Row(o, g, status);
            shownRows.put(g.key(), row);
            rows.getChildren().add(row);
        }
        Row again = focusKey == null ? null : shownRows.get(focusKey);
        if (again != null) { // rebuilt: the keyboard stays on the same group, on what it was on when it still can be
            List<javafx.scene.Node> parts = new ArrayList<>(List.of(again.accept, again.revise));
            parts.addAll(again.fileLinks);
            javafx.scene.Node to = focusAt < parts.size() ? parts.get(focusAt) : again.revise;
            (to.isDisabled() ? again.revise : to).requestFocus();
        }
        int open = counts.getOrDefault(ReviewGroup.Status.TO_REVIEW, 0)
                + counts.getOrDefault(ReviewGroup.Status.CHANGED, 0)
                + counts.getOrDefault(ReviewGroup.Status.REVISED, 0);
        summary.setText(tr(
                "ade.objective.review.summary",
                open,
                counts.getOrDefault(ReviewGroup.Status.ACCEPTED, 0),
                counts.getOrDefault(ReviewGroup.Status.REVISION_ASKED, 0)));
    }

    /** One group: where it stands, its name and files, and what can be said of it. */
    private final class Row extends VBox {
        final ReviewGroup group;
        final Label state = new Label();
        final Button accept = new Button(tr("ade.objective.review.accept"));
        final Button revise = new Button(tr("ade.objective.review.revise"));
        final List<Hyperlink> fileLinks = new ArrayList<>();
        final Label count;

        @Nullable
        TextField note;

        @Nullable
        Button send;

        Row(Objective o, ReviewGroup g, ReviewGroup.Status status) {
            this.group = g;
            getStyleClass().add("review-group");
            state.setText(tr("ade.objective.review.status." + status.name()));
            state.getStyleClass()
                    .addAll(
                            "review-status",
                            "review-"
                                    + status.name()
                                            .toLowerCase(java.util.Locale.ROOT)
                                            .replace('_', '-'));
            if (status == ReviewGroup.Status.CHANGED || status == ReviewGroup.Status.REVISED) {
                state.getStyleClass().add("objective-needs-you"); // to review again: amber
            }
            Label title = new Label(title(o, g));
            title.getStyleClass().add("review-title");
            title.setWrapText(true);
            int[] sum = AdeObjectiveSection.sum(g.files(), lines);
            count = new Label(
                    sum == null
                            ? tr("ade.objective.review.files", g.files().size())
                            : tr("ade.objective.review.filesLines", g.files().size(), sum[0], sum[1]));
            count.getStyleClass().add("review-count");
            accept.getStyleClass().add("small");
            revise.getStyleClass().add("small");
            accept.setDisable(ended || status == ReviewGroup.Status.ACCEPTED);
            revise.setDisable(ended);
            ControlNames.tip(accept, tr("ade.objective.review.accept.tip"));
            ControlNames.tip(revise, tr("ade.objective.review.revise.tip"));
            accept.setOnAction(e -> {
                Objective now = shown;
                if (now != null) {
                    objectives.acceptGroup(now, group);
                }
            });
            revise.setOnAction(e -> {
                asking = group.key();
                fill();
                Row again = shownRows.get(group.key());
                if (again != null && again.note != null) {
                    again.note.requestFocus();
                }
            });
            Region gap = new Region();
            HBox.setHgrow(gap, Priority.ALWAYS);
            for (javafx.scene.control.Control c : List.of(state, count, accept, revise)) {
                c.setMinWidth(Region.USE_PREF_SIZE); // a narrow card wraps the title, never cuts these
            }
            title.setMinWidth(0);
            HBox.setHgrow(title, Priority.SOMETIMES);
            HBox line = new HBox(state, title, count, gap, accept, revise);
            line.setAlignment(Pos.CENTER_LEFT);
            UiZoom.spacing(line, 8);
            FlowPane files = new FlowPane(UiZoom.px(6), UiZoom.px(2));
            files.getStyleClass().add("review-files");
            List<String> named =
                    g.files().subList(0, Math.min(FILES_SHOWN, g.files().size()));
            for (String f : named) {
                Hyperlink link = new Hyperlink(f);
                link.getStyleClass().add("review-file");
                ControlNames.tip(link, tr("ade.objective.review.file.tip"));
                link.setOnAction(e -> {
                    Objective now = shown;
                    if (now != null) {
                        objectives.showReviewFile(now, f);
                    }
                });
                fileLinks.add(link);
                files.getChildren().add(link);
            }
            if (g.files().size() > named.size()) {
                Label more = new Label(tr("ade.objective.review.more", g.files().size() - named.size()));
                more.getStyleClass().add("review-count");
                files.getChildren().add(more);
            }
            getChildren().addAll(line, files);
            setAccessibleText(title.getText() + ", " + state.getText() + ", " + count.getText());
            if (group.key().equals(asking) && !ended) {
                TextField field = new TextField();
                field.setPromptText(tr("ade.objective.review.note"));
                ControlNames.tip(field, tr("ade.objective.review.note"));
                HBox.setHgrow(field, Priority.ALWAYS);
                Button go = new Button(tr("ade.objective.review.send"));
                go.getStyleClass().add("small");
                Button cancel = new Button(tr("ade.objective.review.cancel"));
                cancel.getStyleClass().add("small");
                Runnable sendIt = () -> {
                    Objective now = shown;
                    if (now != null) {
                        asking = null;
                        objectives.askRevision(now, group, field.getText());
                        fill();
                    }
                };
                go.setOnAction(e -> sendIt.run());
                cancel.setOnAction(e -> {
                    asking = null;
                    fill();
                });
                field.setOnKeyPressed(e -> {
                    if (e.getCode() == KeyCode.ENTER) {
                        e.consume();
                        sendIt.run();
                    } else if (e.getCode() == KeyCode.ESCAPE) {
                        e.consume();
                        asking = null;
                        fill();
                    }
                });
                HBox ask = new HBox(field, go, cancel);
                ask.setAlignment(Pos.CENTER_LEFT);
                UiZoom.spacing(ask, 6);
                note = field;
                send = go;
                getChildren().add(ask);
            }
            UiZoom.spacing(this, 2);
        }
    }

    /** A group's name: its step's or criterion's id and words, or what the rest is. */
    static String title(Objective o, ReviewGroup g) {
        return switch (g.kind()) {
            case STEP ->
                g.ref() + "  " + o.plan().step(g.ref()).map(s -> s.text()).orElse("");
            case CRITERION ->
                g.ref() + "  " + o.criterion(g.ref()).map(c -> c.text()).orElse("");
            case OTHER ->
                tr(g.key().startsWith("step:") ? "ade.objective.review.rest" : "ade.objective.review.restCriterion");
        };
    }

    // ---- for tests ----

    /** The groups shown, by key, in order. */
    List<String> keys() {
        return groups.stream().map(ReviewGroup::key).toList();
    }

    /** Group {@code key}'s status text. */
    String statusText(String key) {
        return Objects.requireNonNull(shownRows.get(key)).state.getText();
    }

    /** Group {@code key}'s Accept button. */
    Button acceptButton(String key) {
        return Objects.requireNonNull(shownRows.get(key)).accept;
    }

    /** Group {@code key}'s Request Revision button. */
    Button reviseButton(String key) {
        return Objects.requireNonNull(shownRows.get(key)).revise;
    }

    /** Group {@code key}'s file links. */
    List<Hyperlink> fileLinks(String key) {
        return Objects.requireNonNull(shownRows.get(key)).fileLinks;
    }

    /** The open revision note's field, or null. */
    @Nullable
    TextField noteField() {
        String key = asking;
        Row row = key == null ? null : shownRows.get(key);
        return row == null ? null : row.note;
    }

    /** The grouping button for {@code b}. */
    ToggleButton byButton(ReviewGroup.By b) {
        return Objects.requireNonNull(byButtons.get(b));
    }

    /** Group {@code key}'s count of files, and of lines once counted. */
    String countText(String key) {
        return Objects.requireNonNull(shownRows.get(key)).count.getText();
    }

    /** The summary line. */
    String summaryText() {
        return summary.getText();
    }
}
