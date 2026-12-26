package com.editora.ui;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import javafx.geometry.Pos;
import javafx.scene.Node;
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
import com.editora.objective.PlanStep;
import com.editora.objective.ReviewGroup;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The objective's review, in the Diff pane's objective part (O8, C1, C7, docs/design/ade/objectives.md): the changes its
 * turns made, grouped by intent, plan step, criterion or agent, each group with its agent's reason, its files, where it
 * stands, and Accept and Request Revision. Its changes unfold line by line ({@link AdeReviewHunkList}), read when the
 * first group is unfolded. Accepting is review metadata, recorded with the files' fingerprints: it applies, keeps or
 * undoes nothing. A group whose files changed since is to be reviewed again. Each file opens its change in the Diff
 * pane. Keyboard: every control is a button or a link; Enter in a revision's note sends it, Esc closes it.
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

    /** Whether the developer chose the grouping: kept then, whatever the objective. */
    private boolean chosen;

    private @Nullable Objective shown;
    private Map<String, String> now = Map.of();
    private List<ReviewGroup> groups = List.of();
    private @Nullable String asking;
    private final Map<String, Row> shownRows = new HashMap<>();
    private boolean ended;

    /** The revision's note being typed and its caret, kept as the rows are filled again. */
    private String typed = "";

    private int typedCaret;

    /** The groups whose changes are unfolded (C7), by key. */
    private final Set<String> unfolded = new HashSet<>();

    /** The changes as last read; null until they are. */
    private AdeReviewHunks.@Nullable Changes changes;

    /** Bumped by every reading and every change of objective: an older reading's answer is dropped. */
    private int reading;

    /** What the language servers said of the hunks asked about, by hunk; of the objective shown. */
    private final AdeReviewHunkList.Inspections inspections;

    /** What can have the keyboard in the rows, each by a name that stays as they are filled again. */
    private final Map<String, Node> stops = new LinkedHashMap<>();

    /** The lines added and deleted per file since the base, as last counted (C1); empty until counted. */
    private Map<String, com.editora.git.GitNumstat.Counts> lines = Map.of();

    AdeObjectiveReview(AdeObjectives objectives) {
        this.objectives = objectives;
        inspections = new AdeReviewHunkList.Inspections(objectives, this::fill);
        sceneProperty().addListener((obs, was, scene) -> {
            if (scene == null && inspections.stop()) {
                fill(); // its pane hidden: no language server is waited for unseen
            }
        });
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
        FlowPane bys = new FlowPane(UiZoom.px(2), UiZoom.px(2)); // four of them: a narrow pane wraps them
        bys.getStyleClass().add("review-bys");
        heading.setMinWidth(Region.USE_PREF_SIZE); // a narrow card cuts the summary, not these
        for (ReviewGroup.By b : ReviewGroup.By.values()) {
            ToggleButton button = new ToggleButton(tr("ade.objective.review.by." + b.name()));
            button.setMinWidth(Region.USE_PREF_SIZE);
            button.getStyleClass().addAll("flat", "review-by");
            button.setToggleGroup(toggles);
            ControlNames.tip(button, tr("ade.objective.review.by." + b.name() + ".tip"));
            button.setOnAction(e -> {
                button.setSelected(true); // one is always chosen
                chosen = true;
                if (by != b) {
                    by = b;
                    ask(null);
                    fill();
                }
            });
            byButtons.put(b, button);
            bys.getChildren().add(button);
        }
        Objects.requireNonNull(byButtons.get(ReviewGroup.By.STEP)).setSelected(true);
        UiZoom.spacing(rows, 4);
        UiZoom.spacing(this, 4);
        getChildren().addAll(head, bys, rows);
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
            ask(null);
            unfolded.clear();
            changes = null;
            reading++;
            inspections.clear();
        }
        if (!chosen && (other || by == ReviewGroup.By.STEP && unfolded.isEmpty() && asking == null)) {
            // By intent once its agent says what its steps are for, unless it would move what is being read
            by = ReviewGroup.hasIntents(o) ? ReviewGroup.By.INTENT : ReviewGroup.By.STEP;
            Objects.requireNonNull(byButtons.get(by)).setSelected(true);
        }
        boolean any = o.landed().exists();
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
        if (o == null || !o.landed().exists()) {
            return;
        }
        objectives.fingerprints(o, o.landed().files(), prints -> {
            Objective still = shown;
            if (still != null && still.id().equals(o.id()) && !prints.equals(now)) {
                now = prints;
                fill();
            }
        });
        readChanges();
    }

    /** Reads the changes hunk by hunk again, off the FX thread, while a group's are unfolded (C7). */
    private void readChanges() {
        Objective o = shown;
        if (o == null || unfolded.isEmpty()) {
            return;
        }
        int mine = ++reading;
        objectives.changes(o, o.landed().files(), read -> {
            if (mine == reading && !read.equals(changes)) {
                changes = read;
                inspections.clear(); // what was said was of the files as they were
                fill();
            }
        });
    }

    /** Asks for a revision of group {@code key}, its note empty; null for none. */
    private void ask(@Nullable String key) {
        asking = key;
        typed = "";
        typedCaret = 0;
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
        Node owner = getScene() == null ? null : getScene().getFocusOwner();
        String on = stops.entrySet().stream()
                .filter(e -> e.getValue() == owner)
                .map(Map.Entry::getKey)
                .findFirst()
                .orElse(null);
        TextField writing = noteField();
        if (writing != null) { // what is being typed outlives the rows
            typed = writing.getText();
            typedCaret = writing.getCaretPosition();
        }
        rows.getChildren().clear();
        shownRows.clear();
        stops.clear();
        if (o == null || !o.landed().exists()) {
            return;
        }
        groups = ReviewGroup.of(o, by);
        if (asking != null && groups.stream().noneMatch(g -> g.key().equals(asking))) {
            ask(null);
        }
        Map<ReviewGroup.Status, Integer> counts = new EnumMap<>(ReviewGroup.Status.class);
        for (ReviewGroup g : groups) {
            ReviewGroup.Status status = ReviewGroup.status(o, g, now);
            counts.merge(status, 1, Integer::sum);
            Row row = new Row(o, g, status);
            shownRows.put(g.key(), row);
            rows.getChildren().add(row);
        }
        if (on != null) { // rebuilt: the keyboard stays where it was, or on the same group when that is gone
            Node again = stops.get(on);
            Node to = again != null && !again.isDisabled()
                    ? again
                    : stops.get("revise|" + groupOf(on, shownRows.keySet()));
            if (to instanceof TextField field) {
                applyCss(); // its skin, made after it has the keyboard, would put the caret first
                field.requestFocus();
                field.selectRange(typedCaret, typedCaret);
            } else if (to != null) {
                to.requestFocus();
            }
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

    /**
     * The group a stop is in, {@code <kind>|<group>} or {@code <kind>|<group>|<rest>}: the longest of {@code keys} that
     * fits, as an intent may have a bar in it too. Empty when it has none of them.
     */
    static String groupOf(String stop, java.util.Collection<String> keys) {
        String after = stop.substring(stop.indexOf('|') + 1);
        return keys.stream()
                .filter(k -> after.equals(k) || after.startsWith(k + "|"))
                .max(java.util.Comparator.comparingInt(String::length))
                .orElse("");
    }

    /** One group: where it stands, its name and files, and what can be said of it. */
    private final class Row extends VBox {
        final ReviewGroup group;
        final Label state = new Label();
        final Button accept = new Button(tr("ade.objective.review.accept"));
        final Button revise = new Button(tr("ade.objective.review.revise"));
        final Button explain = new Button(tr("ade.explain"));
        final List<Hyperlink> fileLinks = new ArrayList<>();
        final Label count;
        final Button unfold = new Button();
        final @Nullable Label together;
        final List<Label> whys = new ArrayList<>();
        final @Nullable AdeReviewHunkList hunks;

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
            explain.getStyleClass().addAll("flat", "review-unfold");
            explain.setAccessibleText(tr("ade.explain") + ": " + title.getText());
            explain.setDisable(ended);
            ControlNames.tip(explain, tr("ade.explain.tip"));
            explain.setOnAction(e -> {
                Objective now = shown;
                if (now != null) {
                    AdeReviewHunks.Changes read = changes;
                    objectives.explain(now, group, read == null ? AdeReviewHunks.Changes.NONE : read);
                }
            });
            accept.setDisable(ended || status == ReviewGroup.Status.ACCEPTED);
            revise.setDisable(ended);
            ControlNames.tip(accept, tr("ade.objective.review.accept.tip"));
            ControlNames.tip(revise, tr("ade.objective.review.revise.tip"));
            accept.setOnAction(e -> {
                Objective now = shown;
                if (now != null) {
                    List<String> left = tied().stream()
                            .filter(t -> ReviewGroup.status(now, t, AdeObjectiveReview.this.now)
                                    != ReviewGroup.Status.ACCEPTED)
                            .map(t -> shortTitle(now, t))
                            .toList();
                    objectives.acceptGroup(now, group, left);
                }
            });
            revise.setOnAction(e -> {
                ask(group.key());
                fill();
                Row again = shownRows.get(group.key());
                if (again != null && again.note != null) {
                    again.applyCss(); // its skin, made after the first letters, would put the caret first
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
            boolean open = unfolded.contains(g.key());
            unfold.setText((open ? "▾ " : "▸ ")
                    + tr(open ? "ade.objective.review.changes.hide" : "ade.objective.review.changes.show"));
            unfold.setAccessibleText(
                    tr(open ? "ade.objective.review.changes.hide" : "ade.objective.review.changes.show") + ": "
                            + title.getText());
            unfold.getStyleClass().addAll("flat", "review-unfold");
            unfold.setMinWidth(Region.USE_PREF_SIZE);
            ControlNames.tip(unfold, tr("ade.objective.review.changes.tip"));
            unfold.setOnAction(e -> {
                if (!unfolded.remove(g.key())) {
                    unfolded.add(g.key());
                    readChanges();
                }
                fill();
            });
            if (o.base().known()) { // with no Git there is nothing to compare with
                files.getChildren().add(unfold);
            }
            explain.setMinWidth(Region.USE_PREF_SIZE);
            files.getChildren().add(explain); // C13: on this line, which wraps: the title keeps its room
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
                stops.put("file|" + g.key() + "|" + f, link);
                files.getChildren().add(link);
            }
            if (g.files().size() > named.size()) {
                Label more = new Label(tr("ade.objective.review.more", g.files().size() - named.size()));
                more.getStyleClass().add("review-count");
                files.getChildren().add(more);
            }
            getChildren().add(line);
            stops.put("accept|" + g.key(), accept);
            stops.put("revise|" + g.key(), revise);
            stops.put("explain|" + g.key(), explain);
            stops.put("unfold|" + g.key(), unfold);
            String about = about(o, g);
            if (!about.isEmpty()) {
                getChildren().add(quiet(about, "review-about"));
            }
            List<PlanStep> steps = ReviewGroup.steps(o, g);
            for (PlanStep s : steps) {
                if (!s.why().isEmpty()) {
                    Label why = quiet(
                            tr("ade.objective.review.why", (steps.size() > 1 ? s.id() + ": " : "") + s.why()),
                            "review-why");
                    whys.add(why);
                    getChildren().add(why);
                }
            }
            List<ReviewGroup> tied = tied();
            if (tied.isEmpty()) {
                together = null;
            } else {
                together = quiet(
                        tr(
                                "ade.objective.review.together",
                                String.join(
                                        ", ",
                                        tied.stream().map(t -> shortTitle(o, t)).toList())),
                        "review-together");
                ControlNames.tip(together, tr("ade.objective.review.together.tip"));
                getChildren().add(together);
            }
            getChildren().add(files);
            setAccessibleText(title.getText() + ", " + state.getText() + ", " + count.getText());
            if (group.key().equals(asking) && !ended) {
                TextField field = new TextField(typed);
                field.positionCaret(typedCaret);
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
                        String said = field.getText();
                        AdeReviewHunks.Changes read = changes;
                        ask(null);
                        objectives.askRevision(
                                now, group, said, read == null ? AdeReviewHunks.Changes.NONE : read, tied());
                        close(field);
                    }
                };
                go.setOnAction(e -> sendIt.run());
                cancel.setOnAction(e -> {
                    ask(null);
                    close(field);
                });
                field.setOnKeyPressed(e -> {
                    if (e.getCode() == KeyCode.ENTER) {
                        e.consume();
                        sendIt.run();
                    } else if (e.getCode() == KeyCode.ESCAPE) {
                        e.consume();
                        ask(null);
                        close(field);
                    }
                });
                HBox ask = new HBox(field, go, cancel);
                ask.setAlignment(Pos.CENTER_LEFT);
                UiZoom.spacing(ask, 6);
                note = field;
                send = go;
                stops.put("note|" + g.key(), field);
                stops.put("send|" + g.key(), go);
                stops.put("cancel|" + g.key(), cancel);
                getChildren().add(ask);
            }
            if (open && o.base().known()) {
                hunks = new AdeReviewHunkList(objectives, o, g, groups, changes, inspections);
                hunks.stops().forEach((name, node) -> stops.put(name, node));
                getChildren().add(hunks);
            } else {
                hunks = null;
            }
            UiZoom.spacing(this, 2);
        }

        /** The note closed: the rows filled again without it, the keyboard back on Request Revision. */
        private void close(TextField field) {
            note = null;
            field.clear();
            fill();
        }

        /** The groups to be reviewed with this one, as far as the changes were read. */
        private List<ReviewGroup> tied() {
            AdeReviewHunks.Changes read = changes;
            return read == null ? List.of() : read.together(group, groups);
        }

        private Label quiet(String text, String style) {
            Label label = new Label(text);
            label.getStyleClass().add(style);
            label.setWrapText(true);
            label.setMinHeight(Region.USE_PREF_SIZE);
            return label;
        }
    }

    /** What a group of several steps is made of: its steps, and the criteria that check them. Empty for the others. */
    static String about(Objective o, ReviewGroup g) {
        if (g.kind() != ReviewGroup.Kind.INTENT && g.kind() != ReviewGroup.Kind.AGENT) {
            return "";
        }
        List<PlanStep> steps = ReviewGroup.steps(o, g);
        List<String> parts = new ArrayList<>();
        if (!steps.isEmpty()) {
            parts.add(tr(
                    "ade.objective.review.steps",
                    String.join(", ", steps.stream().map(PlanStep::id).toList())));
        }
        List<String> criteria = steps.stream()
                .map(PlanStep::criterion)
                .filter(c -> !c.isEmpty())
                .distinct()
                .toList();
        if (!criteria.isEmpty()) {
            parts.add(tr("ade.objective.review.criteria", String.join(", ", criteria)));
        }
        return String.join(" · ", parts);
    }

    /** A group named in another's words: its step's or criterion's id, its intent, or its agent. */
    static String shortTitle(Objective o, ReviewGroup g) {
        return switch (g.kind()) {
            case STEP, CRITERION -> g.ref();
            case INTENT, AGENT, OTHER -> title(o, g);
        };
    }

    /** A group's name: its step's or criterion's id and words, or what the rest is. */
    static String title(Objective o, ReviewGroup g) {
        return switch (g.kind()) {
            case STEP ->
                g.ref() + "  " + o.plan().step(g.ref()).map(s -> s.text()).orElse("");
            case CRITERION ->
                g.ref() + "  " + o.criterion(g.ref()).map(c -> c.text()).orElse("");
            case INTENT -> g.ref();
            case AGENT -> AdeObjectivePlan.ownerText(o, g.ref());
            case OTHER -> restTitle(g.key());
        };
    }

    /** What the group of the rest is, by its key: the changes in no intent, step or criterion. */
    static String restTitle(String key) {
        return tr(
                key.startsWith("intent:")
                        ? "ade.objective.review.restIntent"
                        : key.startsWith("step:") ? "ade.objective.review.rest" : "ade.objective.review.restCriterion");
    }

    // ---- for tests ----

    /** Group {@code key}'s Show Changes button. */
    Button unfoldButton(String key) {
        return Objects.requireNonNull(shownRows.get(key)).unfold;
    }

    /** Group {@code key}'s changes, or null while folded. */
    @Nullable
    AdeReviewHunkList hunks(String key) {
        return Objects.requireNonNull(shownRows.get(key)).hunks;
    }

    /** Group {@code key}'s reasons, as shown. */
    List<String> whys(String key) {
        return Objects.requireNonNull(shownRows.get(key)).whys.stream()
                .map(Label::getText)
                .toList();
    }

    /** What group {@code key} says it is to be reviewed with, or null. */
    @Nullable
    String togetherText(String key) {
        Label label = Objects.requireNonNull(shownRows.get(key)).together;
        return label == null ? null : label.getText();
    }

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

    /** Group {@code key}'s Explain button (C13). */
    Button explainButton(String key) {
        return Objects.requireNonNull(shownRows.get(key)).explain;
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
